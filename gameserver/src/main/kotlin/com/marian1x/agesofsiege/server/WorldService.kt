package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDeeds
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.core.SeasonStory
import com.marian1x.agesofsiege.core.WorldInfo
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldRules
import com.marian1x.agesofsiege.core.WorldTime
import com.marian1x.agesofsiege.core.WorldsList
import com.marian1x.agesofsiege.core.heroRecord
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** A request of the keeper that can't be carried out; [message] is shown on the admin page. */
class Refusal(message: String) : Exception(message)

/**
 * All online worlds of this server: answers phones about their cities and carries out the keeper's changes.
 *
 * One bounded worker thread does everything here, so the disk and battle replays stay off the game loop and no
 * two changes of a world ever meet. Every world lives in its own folder `world-<id>`; an archived one is only
 * moved aside, never deleted.
 */
class WorldService internal constructor(private val directory: Path?, private val clock: () -> Long = System::currentTimeMillis) {
    internal constructor(store: WorldStore, clock: () -> Long = System::currentTimeMillis) : this(null, clock) {
        stores[store.id] = store
    }

    companion object {
        private val FOLDER = Regex("world-([A-Za-z0-9_-]{1,48})")
        private val ARCHIVED = Regex("world-([A-Za-z0-9_-]{1,48})@(\\d+)")
        /** The app plays a raid at most this many times faster than real time. */
        private const val MAX_SPEED = 3
        private const val TICKS_PER_SECOND = 30
    }

    /** In the order they opened. Only the worker thread touches it. */
    private val stores = LinkedHashMap<String, WorldStore>()
    /** Worlds whose files can't be read, and why. The others go on without them. */
    private val damaged = LinkedHashMap<String, String>()
    private val refused = HashMap<String, Int>()
    private val random = SecureRandom()
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(256)) { job ->
        Thread(job, "world-writer").apply { isDaemon = true }
    }

    internal var metrics: Metrics? = null
    /** Tells a phone (by its owner hash) about a change it didn't ask for. */
    internal var push: (String, NetMsg) -> Unit = { _, _ -> }

    init {
        if (directory != null) {
            Files.createDirectories(directory)
            val ids = Files.list(directory).use { files ->
                files.iterator().asSequence().filter { Files.isDirectory(it) }.mapNotNull { FOLDER.matchEntire(it.fileName.toString())?.groupValues?.get(1) }.toList()
            }
            val opened = ids.mapNotNull { id ->
                runCatching { WorldStore(folder(id), id, clock()) }.onFailure {
                    System.err.println("World $id can't be opened: $it")
                    damaged[id] = it.message ?: it.toString()
                }.getOrNull()
            }
            opened.sortedBy { it.startMs }.forEach { stores[it.id] = it }
        }
    }

    private fun folder(id: String): Path = (directory ?: throw Refusal("This server can't manage worlds")).resolve("world-$id")
    private fun archive(): Path = (directory ?: throw Refusal("This server can't manage worlds")).resolve("archive")

    // ------------------------------------------------------------ phones

    private fun later(reply: (NetMsg) -> Unit, unavailable: (String) -> NetMsg, work: () -> NetMsg) {
        val accepted = runCatching {
            worker.execute {
                reply(runCatching(work).getOrElse {
                    System.err.println("Online world: $it")
                    unavailable("The online world can't answer right now")
                })
            }
        }
        if (accepted.isFailure) reply(unavailable("The online world is busy. Please try again."))
    }

    internal fun request(owner: String, name: String, worldId: String, order: CityDo?, reply: (NetMsg) -> Unit) =
        later(reply, { CityView(worldId, clock(), 0, requestId = order?.requestId, error = it) }) { answer(owner, name, order, worldId) }

    internal fun list(owner: String, reply: (NetMsg) -> Unit) = later(reply, { WorldsList(clock(), emptyList()) }) { list(owner) }

    internal fun list(owner: String): WorldsList {
        val now = clock()
        return WorldsList(now, stores.values.map { store ->
            val m = store.meta
            WorldInfo(
                id = store.id, name = m.name, phase = m.phase, startMs = m.startMs, players = store.size,
                open = welcomes(store), myKeep = store.account(owner)?.city?.let { CityRules.at(it, now).keepLevel } ?: 0,
                fastStart = CityRules.isLate(m.rules, m.startMs, now), buildSpeed = m.rules.buildSpeed, message = m.message,
            )
        })
    }

    private fun welcomes(store: WorldStore) = store.meta.let { it.open && it.phase == WorldPhase.OPEN && store.size < it.maxPlayers }

    /** Carries out [order] (null = just look) and describes the city afterwards. */
    internal fun answer(owner: String, name: String, order: CityDo?, worldId: String = order?.worldId.orEmpty()): CityView {
        val store = (if (worldId.isEmpty()) stores.values.firstOrNull { it.meta.phase != WorldPhase.ENDED } ?: stores.values.firstOrNull() else stores[worldId])
            ?: return CityView(worldId, clock(), 0, requestId = order?.requestId, error = "This world is closed", gone = true)
        val meta = store.meta
        val known = store.account(owner)
        // The clock may be set back; a city never goes back in time.
        val now = maxOf(clock(), known?.city?.updatedMs ?: 0L)
        fun view(a: Account?, error: String? = null) = CityView(
            store.id, now, store.startMs, a?.city, a?.items.orEmpty(), order?.requestId, error, meta.name, meta.phase, meta.message,
        )
        if (meta.phase == WorldPhase.ENDED) return view(known).copy(finale = meta.finale, finaleCity = meta.finaleCity)
        if (now < store.startMs) return view(null, "${meta.name} has not opened its gates yet").copy(gone = true)
        if (known == null && !welcomes(store)) return view(null, "${meta.name} doesn't take new rulers at the moment").copy(gone = true)

        val account = known ?: Account(owner, name, CityRules.newCity(random.nextInt(0x1000000).toLong(), now, meta.rules, store.startMs))
        val day = WorldTime.day(store.startMs, now)
        var city = CityRules.at(account.city, now).copy(rules = meta.rules)
        val firstToday = city.deeds.lastDay != day
        if (firstToday) city = city.copy(deeds = city.deeds.copy(lastDay = day, daysActive = city.deeds.daysActive + 1))
        val current = account.copy(name = name, city = city)
        // Looking is free, except for the first look of the day, which is remembered.
        if (firstToday || known == null) store.commit(current)
        if (order == null || order.requestId in account.recent) return view(current)
        if (order.requestId.length !in 8..64) return view(current, "Invalid request")
        // A raid that is already running may still be finished during maintenance.
        if (meta.phase == WorldPhase.LOCKED && order.order !is CityOrder.EndRaid) {
            return view(current, meta.message.ifBlank { "${meta.name} is being looked after. Please come back a little later." })
        }
        val outcome = CityRules.order(city, order.order)
        if (outcome.error != null) {
            refused[owner] = (refused[owner] ?: 0) + 1
            return view(current, outcome.error)
        }
        var updated = current.copy(city = outcome.city, recent = (account.recent + order.requestId).takeLast(64))
        val end = order.order
        if (end is CityOrder.EndRaid) {
            val report = outcome.city.report
            metrics?.raid(report?.won == true)
            if (report != null && !end.retreat && tooFast(report.ticks, now - (city.raid?.startMs ?: now))) {
                updated = updated.copy(suspicious = updated.suspicious + 1)
            }
        }
        store.commit(updated)
        return view(updated)
    }

    /** A battle takes its time even at the highest speed; a fifth is allowed for clocks that differ. */
    private fun tooFast(ticks: Int, tookMs: Long) = tookMs * 5 / 4 < ticks * 1000L / (TICKS_PER_SECOND * MAX_SPEED)

    // ------------------------------------------------------------ the keeper

    /** Runs [block] on the worker, in turn with the phones, and waits for its result. */
    private fun <T> ask(block: () -> T): T = try {
        worker.submit(Callable(block)).get(30, TimeUnit.SECONDS)
    } catch (e: ExecutionException) {
        throw e.cause ?: e
    }

    internal class World(val id: String, val meta: WorldMeta, val players: Int)
    internal class Archived(val key: String, val id: String, val sinceMs: Long)
    internal class Overview(val worlds: List<World>, val damaged: Map<String, String>, val archived: List<Archived>)

    internal fun overview(): Overview = ask {
        Overview(stores.values.map { World(it.id, it.meta, it.size) }, LinkedHashMap(damaged), archived())
    }

    private fun archived(): List<Archived> {
        val folder = directory?.resolve("archive")?.takeIf { Files.isDirectory(it) } ?: return emptyList()
        return Files.list(folder).use { files ->
            files.iterator().asSequence().mapNotNull { ARCHIVED.matchEntire(it.fileName.toString()) }
                .map { Archived(it.value, it.groupValues[1], it.groupValues[2].toLong()) }.toList()
        }.sortedByDescending { it.sinceMs }
    }

    /** Every city as it is now, the best one first. */
    internal fun ranking(worldId: String): List<Account> = ask { ranking(store(worldId)) }

    private fun ranking(store: WorldStore): List<Account> {
        val now = clock()
        return store.all.map { it.copy(city = CityRules.at(it.city, now)) }.sortedWith(
            compareBy<Account> { it.hidden }.thenByDescending { it.city.era.ordinal }.thenByDescending { it.city.keepLevel }
                .thenByDescending { it.city.wave }.thenByDescending { a -> a.city.structures.sumOf { it.level } }.thenBy { it.owner },
        )
    }

    /** The cities of one player: world id to account. */
    internal fun citiesOf(owner: String): List<Pair<World, Account>> = ask {
        stores.values.mapNotNull { s -> s.account(owner)?.let { World(s.id, s.meta, s.size) to it.copy(city = CityRules.at(it.city, clock())) } }
    }

    /** World ids, Keep level and wave of everybody, for the list of players. */
    internal class Brief(val worldId: String, val keep: Int, val wave: Int, val suspicious: Int)

    internal fun briefs(): Map<String, List<Brief>> = ask {
        val out = HashMap<String, MutableList<Brief>>()
        val now = clock()
        for (s in stores.values) for (a in s.all) {
            out.getOrPut(a.owner) { ArrayList() } += Brief(s.id, CityRules.at(a.city, now).keepLevel, a.city.wave, a.suspicious)
        }
        out
    }

    internal fun refusedOrders(owner: String): Int = ask { refused[owner] ?: 0 }

    private fun store(id: String) = stores[id] ?: throw Refusal("There is no world $id")

    internal fun create(name: String, startMs: Long, message: String, maxPlayers: Int, rules: WorldRules): String = ask {
        val taken = stores.keys + damaged.keys + archived().map { it.id }
        val id = (generateSequence(1) { it + 1 }.first { "$it" !in taken && !Files.exists(folder("$it")) }).toString()
        val start = if (startMs > 0) startMs else clock()
        stores[id] = WorldStore(folder(id), id, clock(), fresh = checked(WorldMeta(name, startMs = start, message = message, maxPlayers = maxPlayers, rules = rules)))
        id
    }

    private fun checked(m: WorldMeta): WorldMeta {
        if (m.name.isBlank()) throw Refusal("The world needs a name")
        return m.copy(name = m.name.trim().take(24), message = m.message.trim().take(300), maxPlayers = m.maxPlayers.coerceIn(1, 100_000), rules = m.rules.sane())
    }

    /** Changes the settings of a world. Cities first grow until now by the old rules, then the new ones count. */
    internal fun configure(worldId: String, change: (WorldMeta) -> WorldMeta): WorldMeta = ask {
        val store = store(worldId)
        val old = store.meta
        val new = checked(change(old))
        if (new.startMs != old.startMs && store.size > 0) throw Refusal("The first day can't be moved once rulers have arrived")
        if (new.rules != old.rules) applyRules(store, new.rules)
        if (new != old) store.commit(emptyList(), newMeta = new)
        if (new != old) for (a in store.all) if (a.city.raid == null) push(a.owner, look(store, a))
        new
    }

    private fun applyRules(store: WorldStore, rules: WorldRules) {
        // In portions: a line of the journal should stay readable. A phone corrects a city that was missed.
        val now = clock()
        for (some in store.all.toList().chunked(100)) store.commit(some.map { it.copy(city = CityRules.at(it.city, now).copy(rules = rules)) })
    }

    private fun look(store: WorldStore, a: Account): CityView = store.meta.let { m ->
        val now = maxOf(clock(), a.city.updatedMs)
        CityView(
            store.id, now, m.startMs, CityRules.at(a.city, now), a.items, worldName = m.name, phase = m.phase, message = m.message,
            finale = m.finale, finaleCity = m.finaleCity,
        )
    }

    internal class Edit(val before: Account, val after: Account)

    /**
     * Changes one account. With [calm] the city must not be in a raid: the phone fights with the city it has, and
     * the server's replay has to meet the same one.
     */
    internal fun edit(worldId: String, owner: String, calm: Boolean, change: (Account) -> Account): Edit = ask { edit(store(worldId), owner, calm, change) }

    private fun edit(store: WorldStore, owner: String, calm: Boolean, change: (Account) -> Account): Edit {
        val account = store.account(owner) ?: throw Refusal("This player has no city there")
        val before = account.copy(city = CityRules.at(account.city, clock()).copy(rules = store.meta.rules))
        if (calm && before.city.raid != null) throw Refusal("${account.name} is fighting a raid right now. Try again when it is over, or end the raid first.")
        val after = change(before)
        store.commit(after)
        push(owner, look(store, after))
        return Edit(before, after)
    }

    /** The same change for everybody in a world; returns how many cities it reached. */
    internal fun editAll(worldId: String, change: (Account) -> Account): List<String> = ask {
        val store = store(worldId)
        val now = clock()
        for (some in store.all.toList().chunked(100)) {
            val changed = some.map { change(it.copy(city = CityRules.at(it.city, now).copy(rules = store.meta.rules))) }
            store.commit(changed)
            for (a in changed) if (a.city.raid == null) push(a.owner, look(store, a))
        }
        store.all.map { it.owner }
    }

    internal fun newSeed(): Long = random.nextInt(0x1000000).toLong()

    /** An empty city in place of the old one; coins and items are gone too. */
    internal fun fresh(worldId: String, a: Account): Account = store(worldId).let { s ->
        val now = a.city.updatedMs
        a.copy(
            city = CityRules.newCity(newSeed(), now, s.meta.rules, s.startMs).copy(deeds = CityDeeds(joinedMs = now)),
            items = emptyList(), suspicious = 0,
        )
    }

    internal fun remove(worldId: String, owner: String): Account = ask {
        val store = store(worldId)
        val account = store.account(owner) ?: throw Refusal("This player has no city there")
        store.commit(emptyList(), removed = listOf(owner))
        push(owner, CityView(store.id, clock(), store.startMs, error = "Your city in ${store.meta.name} was removed", worldName = store.meta.name, gone = true))
        account
    }

    /** Deletes everything a player owns in every world. */
    internal fun forget(owner: String) = ask {
        for (s in stores.values) if (s.account(owner) != null) s.commit(emptyList(), removed = listOf(owner))
        refused.remove(owner)
        Unit
    }

    // ------------------------------------------------------------ the end of a season

    /** What the last page would say if the season ended now. */
    internal fun finalePreview(worldId: String): SeasonFinale = ask {
        val store = store(worldId)
        store.meta.finale ?: run {
            val best = ranking(store).filter { !it.hidden }
            val days = WorldTime.day(store.startMs, clock())
            SeasonFinale(
                store.meta.name, days, store.size,
                SeasonStory.heroes(store.meta.name, days, best.take(3).map { it.city.heroRecord(it.name, store.startMs) }),
                best.drop(3).take(7).map { it.name },
            )
        }
    }

    /** Ends the season: the cities stand still, and every phone shows the launch of the Ark and [finale]. */
    internal fun end(worldId: String, finale: SeasonFinale): Unit = ask {
        val store = store(worldId)
        if (store.meta.phase == WorldPhase.ENDED) throw Refusal("This season is already over")
        val best = ranking(store).firstOrNull { !it.hidden } ?: throw Refusal("Nobody lives in this world yet")
        val now = clock()
        for (some in store.all.toList().chunked(100)) store.commit(some.map { it.copy(city = CityRules.at(it.city, now)) })
        val stage = best.city.copy(era = Era.CYBERPUNK, raid = null, report = null, jobs = emptyList())
        store.commit(emptyList(), newMeta = store.meta.copy(phase = WorldPhase.ENDED, endedMs = now, finale = finale, finaleCity = stage))
        for (a in store.all) push(a.owner, look(store, a))
    }

    /** Takes the end back. The time since then doesn't count for the cities. */
    internal fun reopen(worldId: String): Unit = ask {
        val store = store(worldId)
        if (store.meta.phase != WorldPhase.ENDED) throw Refusal("This season is still running")
        val now = clock()
        val away = now - store.meta.endedMs
        for (some in store.all.toList().chunked(100)) store.commit(some.map { a ->
            val c = a.city
            a.copy(city = c.copy(updatedMs = maxOf(now, c.updatedMs), raid = null, jobs = c.jobs.map { it.copy(startMs = it.startMs + away, endsMs = it.endsMs + away) }))
        })
        store.commit(emptyList(), newMeta = store.meta.copy(phase = WorldPhase.OPEN, endedMs = 0, finale = null, finaleCity = null))
    }

    // ------------------------------------------------------------ archive

    internal fun archive(worldId: String): Unit = ask {
        val store = store(worldId)
        val owners = store.all.map { it.owner }
        store.close()
        stores.remove(worldId)
        try {
            Files.createDirectories(archive())
            Files.move(folder(worldId), archive().resolve("world-$worldId@${clock()}"), StandardCopyOption.ATOMIC_MOVE)
        } catch (t: Throwable) {
            stores[worldId] = WorldStore(folder(worldId), worldId, clock())
            throw t
        }
        for (owner in owners) push(owner, CityView(worldId, clock(), 0, error = "${store.meta.name} was closed", worldName = store.meta.name, gone = true))
    }

    internal fun restore(key: String): String = ask {
        val id = ARCHIVED.matchEntire(key)?.groupValues?.get(1) ?: throw Refusal("Unknown archive")
        if (id in stores || Files.exists(folder(id))) throw Refusal("World $id exists already")
        val from = archive().resolve(key)
        if (!Files.isDirectory(from)) throw Refusal("Unknown archive")
        Files.move(from, folder(id), StandardCopyOption.ATOMIC_MOVE)
        stores[id] = WorldStore(folder(id), id, clock())
        id
    }
}
