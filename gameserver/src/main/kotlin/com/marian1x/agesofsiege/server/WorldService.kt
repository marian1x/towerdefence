package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityBattle
import com.marian1x.agesofsiege.core.CityDeeds
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EventRules
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.MarketView
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.RulerLine
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.core.SeasonRules
import com.marian1x.agesofsiege.core.SeasonStory
import com.marian1x.agesofsiege.core.SeasonView
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.SiegeTarget
import com.marian1x.agesofsiege.core.TargetsList
import com.marian1x.agesofsiege.core.WorldInfo
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldRules
import com.marian1x.agesofsiege.core.WorldTime
import com.marian1x.agesofsiege.core.WorldsList
import com.marian1x.agesofsiege.core.heroRecord
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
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
    private val ruler = AiRuler(random)
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(256)) { job ->
        Thread(job, "world-writer").apply { isDaemon = true }
    }

    internal var metrics: Metrics? = null
    /** Tells a phone (by its owner hash) about a change it didn't ask for. */
    internal var push: (String, NetMsg) -> Unit = { _, _ -> }
    /** An Ark has left and its world is over; told to the keeper's log. */
    internal var ended: (String, SeasonFinale) -> Unit = { _, _ -> }

    /** Jewels, artifacts and skins change hands here. */
    private val market = Market(
        ::itemId, tell = { store, a -> store.account(a.owner)?.let { if (it.city.raid == null && it.city.siege == null) push(it.owner, look(store, it)) } },
        traded = { coins, fee -> metrics?.trade(coins, fee) },
    )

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
                id = store.id, name = m.name, phase = m.phase, startMs = m.startMs, players = store.size, ai = store.all.count { it.ai != null },
                open = welcomes(store), myKeep = store.account(owner)?.city?.let { CityRules.at(it, now).keepLevel } ?: 0,
                fastStart = CityRules.isLate(m.rules, m.startMs, now), buildSpeed = m.rules.buildSpeed, message = m.message,
            )
        })
    }

    private fun welcomes(store: WorldStore) = store.meta.let { it.open && it.phase == WorldPhase.OPEN && store.all.count { a -> a.ai == null } < it.maxPlayers }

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
            offers = a?.let { market.waiting(store, it) } ?: 0, trade = a?.trades?.firstOrNull(), launch = launch(store, owner),
        )
        if (meta.phase == WorldPhase.ENDED) return view(known).copy(finale = meta.finale, finaleCity = meta.finaleCity)
        if (now < store.startMs) return view(null, "${meta.name} has not opened its gates yet").copy(gone = true)
        if (known == null && !welcomes(store)) return view(null, "${meta.name} doesn't take new rulers at the moment").copy(gone = true)

        val account = known ?: Account(owner, name, CityRules.newCity(random.nextInt(0x1000000).toLong(), now, meta.rules, store.startMs, knowledge(store)))
        val day = WorldTime.day(store.startMs, now)
        var city = today(store, account.city, now)
        val firstToday = city.deeds.lastDay != day
        if (firstToday) city = city.copy(deeds = city.deeds.copy(lastDay = day, daysActive = city.deeds.daysActive + 1))
        val current = market.tidy(store, account.copy(name = name, city = city), now)
        city = current.city
        // Looking is free, except for the first look of the day, which is remembered.
        if (firstToday || known == null) store.commit(current)
        if (order == null || order.requestId in account.recent) return view(current)
        if (order.requestId.length !in 8..64) return view(current, "Invalid request")
        // A battle that is already running may still be finished during maintenance.
        if (meta.phase == WorldPhase.LOCKED && order.order !is CityOrder.EndRaid && order.order !is CityOrder.BeginSiege && order.order !is CityOrder.EndSiege) {
            return view(current, meta.message.ifBlank { "${meta.name} is being looked after. Please come back a little later." })
        }
        if (order.order.aboutItems) {
            val out = ItemRules.order(city, current.items, order.order, now, ::itemId, random::nextDouble)
            if (out.error != null) return view(current, out.error)
            val changed = current.copy(city = out.city, items = out.items, recent = (account.recent + order.requestId).takeLast(64))
            store.commit(changed)
            out.forged?.let { metrics?.forged(it.held) }
            return view(changed).copy(forged = out.forged)
        }
        if (order.order.aboutMarket) {
            return try {
                view(market.order(store, current.copy(recent = (account.recent + order.requestId).takeLast(64)), order.order, now))
            } catch (e: Refusal) {
                view(current, e.message)
            }
        }
        val siege = order.order
        if (siege is CityOrder.OpenSiege || siege is CityOrder.EndSiege) {
            val asked = current.copy(recent = (account.recent + order.requestId).takeLast(64))
            return try {
                view(if (siege is CityOrder.OpenSiege) openSiege(store, asked, siege, now) else endSiege(store, asked, siege as CityOrder.EndSiege, now))
            } catch (e: Refusal) {
                view(current, e.message)
            }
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
            if (report?.hunt == true) metrics?.hunt() else metrics?.raid(report?.won == true)
            if (report != null && !end.retreat && tooFast(report.ticks, now - (city.raid?.startMs ?: now))) {
                updated = updated.copy(suspicious = updated.suspicious + 1)
            }
            outcome.battle?.let { updated = searched(updated, it, now) }
        }
        updated = rewarded(updated, now)
        store.commit(updated)
        return view(updated)
    }

    // ------------------------------------------------------------ jewels and artifacts

    /** Unique in every world, and small enough for the numbers of a web page. */
    internal fun itemId(): Long = 1 + (random.nextLong() and ((1L shl 52) - 1))

    /** [a] after [battle], with whatever the fallen raiders left on the ground. */
    private fun searched(a: Account, battle: CityBattle, now: Long): Account {
        val finds = ItemRules.finds(battle.fallen, first = battle.won && !battle.hunt, luck = a.city.rules.jewels, event = EventRules.at(a.city, now), roll = random::nextDouble)
        if (finds.isEmpty()) return a
        if (a.ai == null) metrics?.found(finds.size)
        return a.copy(
            items = a.items + finds.map { Item(itemId(), it.kind, ItemSource.FOUND, now, ItemPlace.GROUND, it.x, it.y) },
            city = a.city.copy(report = a.city.report?.copy(finds = finds.map { it.kind })),
        )
    }

    /** [a] with every prize of the weekly event that its points have reached. */
    private fun rewarded(a: Account, now: Long): Account {
        val (city, items) = EventRules.reward(a.city, a.items, now, ::itemId, random::nextDouble)
        return if (city === a.city) a else a.copy(city = city, items = items)
    }

    // ------------------------------------------------------------ the race for the Ark

    /** The city at [now], with everything the world has to tell it. */
    private fun today(store: WorldStore, city: CityState, now: Long): CityState =
        CityRules.at(city, now).copy(rules = store.meta.rules, worldMs = store.startMs, knowledge = maxOf(knowledge(store), city.era.ordinal))

    /** The highest age anybody has reached. */
    private fun knowledge(store: WorldStore): Int = store.all.maxOfOrNull { if (it.hidden) 0 else it.city.era.ordinal } ?: 0

    private fun line(a: Account, now: Long, me: Boolean): RulerLine {
        val c = CityRules.at(a.city, now)
        val last = c.ark == SeasonRules.ARK_STAGES - 1
        return RulerLine(a.name, c.era, c.works, c.ark, c.keepLevel, c.wave, launchMs = c.work?.endsMs?.takeIf { last } ?: 0L, me = me, ai = a.ai != null)
    }

    /** The Ark that leaves first, unless it is that of [owner]. */
    private fun launch(store: WorldStore, owner: String): RulerLine? {
        val a = store.all.filter { it.city.ark == SeasonRules.ARK_STAGES - 1 && it.city.work != null && !it.hidden }.minByOrNull { it.city.work!!.endsMs }
        return a?.takeIf { it.owner != owner }?.let { line(it, clock(), false) }
    }

    internal fun season(owner: String, worldId: String, reply: (NetMsg) -> Unit) = later(reply, { SeasonView(worldId) }) { season(owner, worldId) }

    internal fun season(owner: String, worldId: String): SeasonView {
        val store = stores[worldId] ?: return SeasonView(worldId)
        val now = clock()
        val all = ranking(store).filter { !it.hidden && present(it, now) }
        val rank = all.indexOfFirst { it.owner == owner }
        val shown = all.take(10) + listOfNotNull(all.getOrNull(rank)?.takeIf { rank >= 10 })
        return SeasonView(worldId, shown.map { line(it, now, it.owner == owner) }, rank + 1, all.size)
    }

    /** Ends the world of the first player whose Ark has left. On the worker. */
    private fun launches(store: WorldStore) {
        val now = clock()
        if (!store.meta.rules.autoEnd) return
        val gone = store.all.any { a ->
            a.ai == null && !a.hidden && (a.city.ark >= SeasonRules.ARK_STAGES ||
                a.city.ark == SeasonRules.ARK_STAGES - 1 && a.city.work?.let { it.endsMs <= now } == true && CityRules.at(a.city, now).ark >= SeasonRules.ARK_STAGES)
        }
        if (!gone) return
        val finale = chronicle(store)
        close(store, finale)
        ended(store.id, finale)
    }

    internal fun market(owner: String, worldId: String, reply: (NetMsg) -> Unit) = later(reply, { MarketView(worldId) }) { market(owner, worldId) }

    /** What [owner] sees on the market. */
    internal fun market(owner: String, worldId: String): MarketView = stores[worldId]?.let { market.view(it, owner, clock()) } ?: MarketView(worldId)

    // ------------------------------------------------------------ sieges between rulers

    private val refs = HashMap<String, String>()

    /** What other players call the ruler [owner]: always the same in one world, and no way back to the player. */
    private fun ref(store: WorldStore, owner: String): String = refs.getOrPut("${store.id}:$owner") {
        MessageDigest.getInstance("SHA-256").digest("siege:${store.id}:$owner".toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }

    private fun byRef(store: WorldStore, ref: String): Account? = store.all.firstOrNull { ref(store, it.owner) == ref }

    /** Rulers who are being attacked at the moment. */
    private fun besieged(store: WorldStore, now: Long): Set<String> =
        store.all.mapNotNullTo(HashSet()) { a -> a.city.siege?.takeIf { now < it.startMs + SiegeRules.LIMIT_MS }?.ref }

    /** A new AI that still lives through its head start isn't there yet. */
    private fun present(a: Account, now: Long) = a.ai == null || a.ai.nextMs > now

    internal fun targets(owner: String, worldId: String, reply: (NetMsg) -> Unit) =
        later(reply, { TargetsList(worldId, 0, emptyList()) }) { targets(owner, worldId) }

    /** Whom [owner] could attack now: those whose strength is the closest to their own. */
    internal fun targets(owner: String, worldId: String): TargetsList {
        val store = stores[worldId] ?: return TargetsList(worldId, 0, emptyList())
        val now = clock()
        val me = store.account(owner)?.let { today(store, it.city, now) } ?: return TargetsList(worldId, 0, emptyList())
        val mine = SiegeRules.strength(me)
        if (store.meta.phase != WorldPhase.OPEN || !me.rules.sieges) return TargetsList(worldId, mine, emptyList())
        val busy = besieged(store, now)
        var shielded = 0
        val open = ArrayList<SiegeTarget>()
        // Whoever fights right now may still look at the list.
        val calm = me.copy(siege = null, raid = null)
        for (a in store.all) {
            if (a.owner == owner || !present(a, now)) continue
            val ref = ref(store, a.owner)
            if (ref in busy) continue
            val c = CityRules.at(a.city, now)
            if (SiegeRules.shielded(c, now)) { shielded++; continue }
            if (SiegeRules.refusal(calm, c, ref, now, revenge = false) != null) continue
            open += SiegeTarget(
                ref, a.name, c.keepLevel, c.era, SiegeRules.strength(c),
                towers = c.structures.count { Content.isTower(it.defId) && it.defId != "wall" && c.jobAt(it.x, it.y)?.isSite != true },
                soldiers = c.troops.size, loot = SiegeRules.loot(c), ai = a.ai != null,
            )
        }
        return TargetsList(worldId, mine, open.sortedBy { kotlin.math.abs(it.strength - mine) }.take(12).sortedBy { it.strength }, shielded)
    }

    private fun openSiege(store: WorldStore, me: Account, order: CityOrder.OpenSiege, now: Long): Account {
        if (order.siegeId.length !in 8..64) throw Refusal("Invalid siege")
        val other = byRef(store, order.ref)?.takeIf { it.owner != me.owner && present(it, now) } ?: throw Refusal("This ruler has left the world")
        if (order.ref in besieged(store, now)) throw Refusal("Somebody else is attacking ${other.name} right now")
        val there = CityRules.at(other.city, now)
        SiegeRules.refusal(me.city, there, order.ref, now, order.revenge)?.let { throw Refusal(it) }
        val out = me.copy(city = SiegeRules.open(me.city, there, order.siegeId, order.ref, other.name, other.ai != null, now))
        store.commit(out)
        return out
    }

    private fun endSiege(store: WorldStore, me: Account, order: CityOrder.EndSiege, now: Long): Account {
        val siege = me.city.siege?.takeIf { it.id == order.siegeId } ?: throw Refusal("That siege is already over")
        val battle = SiegeRules.replay(siege, order.moves, order.ticks)
        val fast = battle.marched > 0 && tooFast(battle.game.tick, now - siege.startMs)
        return settle(store, me.copy(suspicious = me.suspicious + if (fast) 1 else 0), battle, now)
    }

    /** Books the end of a siege in both cities with a single line of the journal. */
    private fun settle(store: WorldStore, me: Account, battle: com.marian1x.agesofsiege.core.SiegeBattle, now: Long): Account {
        val siege = me.city.siege ?: throw Refusal("That siege is already over")
        val other = byRef(store, siege.ref)
        val rules = store.meta.rules
        val booty = if (other == null || !battle.won) null else ItemRules.stolen(other.items, battle.damage, rules.theft, random::nextDouble)
        val prize = if (other == null || !battle.won) null else ItemRules.siegePrize(battle.damage, rules.jewels, random::nextDouble)
        val result = other?.let {
            SiegeRules.settle(me.city, CityRules.at(it.city, now), battle, ref(store, me.owner), me.name, me.ai != null, now, booty?.kind, prize?.kind)
        }
        // Nobody marched, or the other city is gone: everybody goes home as if nothing had happened.
        var out = me.copy(city = result?.from ?: if (other == null) me.city.copy(siege = null) else SiegeRules.breakOff(me.city))
        if (result == null) store.commit(out) else {
            var items = me.items
            if (booty != null) items = ItemRules.received(out.city, items, booty)
            if (prize != null) items = ItemRules.received(out.city, items, Item(itemId(), prize.kind, ItemSource.WON, now))
            out = rewarded(out.copy(items = items), now)
            // A stall or an offer that lost its jewel is over.
            val hit = market.tidy(store, other.copy(city = result.to, items = if (booty == null) other.items else other.items.filter { it.id != booty.id }), now)
            store.commit(out, hit)
            if (me.ai == null || hit.ai == null) metrics?.siege(result.entry.won)
            if (hit.city.raid == null && hit.city.siege == null) push(hit.owner, look(store, hit))
        }
        return out
    }

    // ------------------------------------------------------------ rulers played by the server

    /** They think here, so that no player ever waits for them. */
    private val thinker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(1), { job ->
        Thread(job, "ai-rulers").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }, ThreadPoolExecutor.DiscardPolicy())

    /** Lets the AI rulers live for a moment. Called often; does nothing if they are still busy. */
    internal fun liveOn(budgetMs: Long = 900) {
        if (thinker.activeCount == 0) thinker.execute { runCatching { live(budgetMs) }.onFailure { System.err.println("AI rulers: $it") } }
    }

    /**
     * The cities are read and written on the worker, everything between happens on the calling thread. A city that
     * was changed meanwhile (attacked, or edited by the keeper) wins over the visit, which is simply repeated later.
     */
    internal fun live(budgetMs: Long) {
        val until = System.nanoTime() + budgetMs * 1_000_000
        ask { for (s in stores.values.toList()) if (awake(s)) { launches(s); if (awake(s)) populate(s, clock()) } }
        while (System.nanoTime() < until) {
            val (store, due) = ask {
                val now = clock()
                stores.values.filter(::awake).flatMap { s -> s.all.filter { it.ai != null && it.ai.nextMs <= now }.map { s to it } }.minByOrNull { it.second.ai!!.nextMs }
            } ?: return
            visit(store, due)
        }
    }

    private fun awake(s: WorldStore) = s.meta.phase == WorldPhase.OPEN && clock() >= s.meta.startMs && stores[s.id] === s

    /** Writes what an AI has done to [before], unless the world went on in another way. On the worker. */
    private fun put(store: WorldStore, before: Account, after: Account): Boolean {
        if (!awake(store) || store.account(before.owner) !== before) return false
        store.commit(after)
        return true
    }

    /** Brings the number of AI rulers to what the keeper wants, one at a time. */
    private fun populate(store: WorldStore, now: Long) {
        val ais = store.all.filter { it.ai != null }
        val rules = store.meta.ai
        val wanted = (if (rules.makeRoom) rules.count - (store.size - ais.size) else rules.count).coerceIn(0, 50)
        if (ais.size < wanted) {
            val level = rules.level ?: AiLevel.entries[random.nextInt(AiLevel.entries.size)]
            val born = maxOf(store.startMs, now - rules.headStartDays * WorldTime.DAY_MS)
            // Nobody has to wait a week before an AI can be attacked.
            val city = CityRules.newCity(newSeed(), born, store.meta.rules, store.startMs, knowledge(store)).copy(shieldMs = 0)
            store.commit(Account(ruler.id(), ruler.name(store.all.mapTo(HashSet()) { it.name }), city, ai = AiMind(level, born + random.nextInt(600_000))))
        } else if (ais.size > wanted) {
            val busy = besieged(store, now)
            ais.filter { ref(store, it.owner) !in busy }.minByOrNull { SiegeRules.strength(it.city) }?.let { store.commit(emptyList(), removed = listOf(it.owner)) }
        }
    }

    private fun visit(store: WorldStore, a: Account) {
        val mind = a.ai ?: return
        val now = clock()
        val sieges = store.meta.ai.sieges
        // While a new AI catches up, or after the server was off, its clock runs behind.
        val time = maxOf(mind.nextMs, a.city.updatedMs)
        val next = ruler.next(mind.level, a.owner, time)
        try {
            val day = WorldTime.day(store.startMs, time)
            var city = ask { today(store, a.city, time) }
            if (city.deeds.lastDay != day) city = city.copy(deeds = city.deeds.copy(lastDay = day, daysActive = city.deeds.daysActive + 1))
            // What was left of a battle when the server stopped.
            city = city.copy(raid = null, siege = null)
            val visit = ruler.visit(city, mind.level)
            var out = a.copy(city = visit.city)
            for (battle in visit.battles) out = searched(out, battle, time)
            out = ruler.treasures(rewarded(out, time), mind.level, time, ::itemId).copy(ai = mind.copy(nextMs = next))
            val done = ask {
                put(store, a, out).also { if (it && next > now) runCatching { market.visit(store, a.owner, mind.level, clock(), random::nextDouble) }.onFailure { e -> System.err.println("AI ruler ${a.name} on the market: $e") } }
            }
            if (!done) return
            if (next > now && sieges && random.nextDouble() < mind.level.siegeChance) attack(store, out.owner, mind.level)
        } catch (t: Throwable) {
            System.err.println("AI ruler ${a.name}: $t")
            ask { put(store, a, a.copy(ai = mind.copy(nextMs = maxOf(now, time) + CityRules.HOUR_MS))) }
        }
    }

    /** An AI looks for a city it can beat and attacks it. */
    private fun attack(store: WorldStore, owner: String, level: AiLevel) {
        val all = ask { if ((store.account(owner)?.city?.troops?.size ?: 0) < 5) emptyList() else targets(owner, store.id).targets }.ifEmpty { return }
        val best = if (level == AiLevel.EASY) all.shuffled(random).take(1) else all.sortedByDescending { it.loot.total.toDouble() / it.strength }.take(if (level == AiLevel.HARD) 3 else 1)
        for (t in best) {
            // The same order as a player's: from now on nobody else can attack this city.
            val opened = ask {
                val now = clock()
                val me = store.account(owner)?.takeIf { it.ai != null && it.city.siege == null && awake(store) } ?: return@ask null
                runCatching { openSiege(store, me.copy(city = today(store, me.city, now)), CityOrder.OpenSiege(ruler.id(), t.ref), now) }.getOrNull()
            } ?: continue
            val siege = opened.city.siege ?: return
            val battle = ruler.attack(siege.fort, siege.army, level)
            val goes = battle.won || level == AiLevel.EASY
            ask {
                val me = store.account(owner)?.takeIf { it.city.siege?.id == siege.id }
                if (me != null) {
                    if (goes) settle(store, me, battle, maxOf(clock(), siege.startMs)) else store.commit(me.copy(city = me.city.copy(siege = null)))
                }
            }
            if (goes) return
        }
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

    internal class World(val id: String, val meta: WorldMeta, val players: Int, val ai: Int)
    internal class Archived(val key: String, val id: String, val sinceMs: Long)
    internal class Overview(val worlds: List<World>, val damaged: Map<String, String>, val archived: List<Archived>)

    internal fun overview(): Overview = ask {
        Overview(stores.values.map(::world), LinkedHashMap(damaged), archived())
    }

    private fun world(s: WorldStore) = World(s.id, s.meta, s.size, s.all.count { it.ai != null })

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
            compareBy<Account> { it.hidden }.thenByDescending { SeasonRules.progress(it.city) }.thenByDescending { it.city.keepLevel }
                .thenByDescending { it.city.wave }.thenByDescending { a -> a.city.structures.sumOf { it.level } }.thenBy { it.owner },
        )
    }

    /** The cities of one player: world id to account. */
    internal fun citiesOf(owner: String): List<Pair<World, Account>> = ask {
        stores.values.mapNotNull { s -> s.account(owner)?.let { world(s) to it.copy(city = CityRules.at(it.city, clock())) } }
    }

    /** World ids, Keep level and wave of everybody, for the list of players. */
    internal class Brief(val worldId: String, val keep: Int, val wave: Int, val suspicious: Int)

    internal fun briefs(): Map<String, List<Brief>> = ask {
        val out = HashMap<String, MutableList<Brief>>()
        val now = clock()
        for (s in stores.values) for (a in s.all) {
            if (a.ai != null) continue
            out.getOrPut(a.owner) { ArrayList() } += Brief(s.id, CityRules.at(a.city, now).keepLevel, a.city.wave, a.suspicious)
        }
        out
    }

    internal fun refusedOrders(owner: String): Int = ask { refused[owner] ?: 0 }

    private fun store(id: String) = stores[id] ?: throw Refusal("There is no world $id")

    internal fun create(name: String, startMs: Long, message: String, maxPlayers: Int, rules: WorldRules, ai: AiRules = AiRules()): String = ask {
        val taken = stores.keys + damaged.keys + archived().map { it.id }
        val id = (generateSequence(1) { it + 1 }.first { "$it" !in taken && !Files.exists(folder("$it")) }).toString()
        val start = if (startMs > 0) startMs else clock()
        stores[id] = WorldStore(folder(id), id, clock(), fresh = checked(WorldMeta(name, startMs = start, message = message, maxPlayers = maxPlayers, rules = rules, ai = ai)))
        id
    }

    private fun checked(m: WorldMeta): WorldMeta {
        if (m.name.isBlank()) throw Refusal("The world needs a name")
        return m.copy(name = m.name.trim().take(24), message = m.message.trim().take(300), maxPlayers = m.maxPlayers.coerceIn(1, 100_000), rules = m.rules.sane(), ai = m.ai.sane())
    }

    /** Changes the settings of a world. Cities first grow until now by the old rules, then the new ones count. */
    internal fun configure(worldId: String, change: (WorldMeta) -> WorldMeta): WorldMeta = ask {
        val store = store(worldId)
        val old = store.meta
        val new = checked(change(old))
        if (new.startMs != old.startMs && store.size > 0) throw Refusal("The first day can't be moved once rulers have arrived")
        if (new.rules != old.rules) applyRules(store, new.rules)
        if (new != old) store.commit(emptyList(), newMeta = new)
        if (new != old) for (a in store.all) if (a.city.raid == null && a.city.siege == null) push(a.owner, look(store, a))
        new
    }

    private fun applyRules(store: WorldStore, rules: WorldRules) {
        // In portions: a line of the journal should stay readable. A phone corrects a city that was missed.
        val now = clock()
        for (some in store.all.toList().chunked(100)) store.commit(some.map { it.copy(city = CityRules.at(it.city, now).copy(rules = rules, worldMs = store.startMs)) })
    }

    private fun look(store: WorldStore, account: Account): CityView = store.meta.let { m ->
        val now = maxOf(clock(), account.city.updatedMs)
        val a = market.tidy(store, account, now)
        CityView(
            store.id, now, m.startMs, CityRules.at(a.city, now), a.items, worldName = m.name, phase = m.phase, message = m.message,
            finale = m.finale, finaleCity = m.finaleCity, offers = market.waiting(store, a), trade = a.trades.firstOrNull(),
            launch = launch(store, account.owner),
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
        val before = account.copy(city = today(store, account.city, clock()))
        if (calm && before.city.siege != null) throw Refusal("${account.name} is attacking ${before.city.siege?.name} right now. Try again in a few minutes.")
        if (calm && before.city.raid != null) throw Refusal("${account.name} is fighting a raid right now. Try again when it is over, or end the raid first.")
        // An older city may come back (see the log) after its skin was given away.
        val after = change(before).let { a -> a.copy(city = a.city.copy(keepSkin = a.items.firstOrNull { it.place == ItemPlace.WORN }?.kind)) }
            .let { market.tidy(store, it, clock()) }
        store.commit(after)
        push(owner, look(store, after))
        return Edit(before, after)
    }

    /** The same change for everybody in a world; returns how many cities it reached. */
    internal fun editAll(worldId: String, change: (Account) -> Account): List<String> = ask {
        val store = store(worldId)
        val now = clock()
        for (some in store.all.toList().chunked(100)) {
            val changed = some.map { change(it.copy(city = today(store, it.city, now))) }
            store.commit(changed)
            for (a in changed) if (a.city.raid == null && a.city.siege == null) push(a.owner, look(store, a))
        }
        store.all.map { it.owner }
    }

    internal fun newSeed(): Long = random.nextInt(0x1000000).toLong()

    /** An empty city in place of the old one; coins and items are gone too. */
    internal fun fresh(worldId: String, a: Account): Account = store(worldId).let { s ->
        val now = a.city.updatedMs
        a.copy(
            city = CityRules.newCity(newSeed(), now, s.meta.rules, s.startMs, knowledge(s)).copy(deeds = CityDeeds(joinedMs = now)).let { if (a.ai != null) it.copy(shieldMs = 0) else it },
            items = emptyList(), stalls = emptyList(), bids = emptyList(), trades = emptyList(), suspicious = 0,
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

    internal class MarketPage(val stalls: List<Market.Shown>, val deals: List<Market.Deal>)

    internal fun marketPage(worldId: String): MarketPage = ask { store(worldId).let { MarketPage(market.stalls(it, clock()), market.deals(it)) } }

    /** Takes something off the market and gives it back; returns its owner. */
    internal fun takeDown(worldId: String, stall: Long): Account = ask { market.takeDown(store(worldId), stall, clock()) }

    // ------------------------------------------------------------ the end of a season

    /** Who may win the season. The AI rulers only count if nobody else is there. */
    private fun contenders(store: WorldStore): List<Account> = ranking(store).filter { !it.hidden }.let { all -> all.filter { it.ai == null }.ifEmpty { all } }

    /** What the last page would say if the season ended now. */
    internal fun finalePreview(worldId: String): SeasonFinale = ask { chronicle(store(worldId)) }

    private fun chronicle(store: WorldStore): SeasonFinale = store.meta.finale ?: run {
        val best = contenders(store)
        val days = WorldTime.day(store.startMs, clock())
        SeasonFinale(
            store.meta.name, days, store.size,
            SeasonStory.heroes(store.meta.name, days, best.take(3).map { it.city.heroRecord(it.name, store.startMs) }),
            best.drop(3).take(7).map { it.name },
        )
    }

    /** Ends the season: the cities stand still, and every phone shows the launch of the Ark and [finale]. */
    internal fun end(worldId: String, finale: SeasonFinale): Unit = ask { close(store(worldId), finale) }

    private fun close(store: WorldStore, finale: SeasonFinale) {
        if (store.meta.phase == WorldPhase.ENDED) throw Refusal("This season is already over")
        val best = contenders(store).firstOrNull() ?: throw Refusal("Nobody lives in this world yet")
        val now = clock()
        for (some in store.all.toList().chunked(100)) store.commit(some.map { it.copy(city = CityRules.at(it.city, now)) })
        val stage = best.city.copy(era = Era.CYBERPUNK, raid = null, siege = null, log = emptyList(), report = null, jobs = emptyList(), work = null)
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
            a.copy(city = c.copy(updatedMs = maxOf(now, c.updatedMs), raid = null, siege = null, shieldMs = if (c.shieldMs == 0L) 0L else c.shieldMs + away, jobs = c.jobs.map { it.copy(startMs = it.startMs + away, endsMs = it.endsMs + away) },
                work = c.work?.let { it.copy(startMs = it.startMs + away, endsMs = it.endsMs + away) }))
        })
        // An Ark that has already left would end the season again at once.
        val left = store.all.any { it.ai == null && it.city.ark >= SeasonRules.ARK_STAGES }
        val rules = store.meta.rules.let { if (left) it.copy(autoEnd = false) else it }
        store.commit(emptyList(), newMeta = store.meta.copy(phase = WorldPhase.OPEN, endedMs = 0, finale = null, finaleCity = null, rules = rules))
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
