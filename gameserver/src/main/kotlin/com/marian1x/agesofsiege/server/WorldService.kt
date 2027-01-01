package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.AllianceCard
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.ChatBlock
import com.marian1x.agesofsiege.core.ChatDone
import com.marian1x.agesofsiege.core.ChatGone
import com.marian1x.agesofsiege.core.ChatLine
import com.marian1x.agesofsiege.core.ChatName
import com.marian1x.agesofsiege.core.ChatNew
import com.marian1x.agesofsiege.core.ChatReport
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.ChatRules
import com.marian1x.agesofsiege.core.ChatSay
import com.marian1x.agesofsiege.core.ChatView
import com.marian1x.agesofsiege.core.ChatVoice
import com.marian1x.agesofsiege.core.Burning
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
import com.marian1x.agesofsiege.core.Incoming
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.MapCity
import com.marian1x.agesofsiege.core.MapMarch
import com.marian1x.agesofsiege.core.MapView
import com.marian1x.agesofsiege.core.MapWild
import com.marian1x.agesofsiege.core.MarchRules
import com.marian1x.agesofsiege.core.MarketView
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.Poi
import com.marian1x.agesofsiege.core.Province
import com.marian1x.agesofsiege.core.RealmMap
import com.marian1x.agesofsiege.core.RulerLine
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.core.SeasonRules
import com.marian1x.agesofsiege.core.SeasonStory
import com.marian1x.agesofsiege.core.SeasonView
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeLive
import com.marian1x.agesofsiege.core.SiegeMove
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.SiegeTarget
import com.marian1x.agesofsiege.core.Spot
import com.marian1x.agesofsiege.core.TargetsList
import com.marian1x.agesofsiege.core.WatchRead
import com.marian1x.agesofsiege.core.WatchView
import com.marian1x.agesofsiege.core.WildState
import com.marian1x.agesofsiege.core.Wilds
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Bosses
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
import java.util.concurrent.ConcurrentHashMap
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
        /** An AI stands before the walls for this long, so that others have the time to come and watch. */
        private const val AI_LOOKS_MS = 40_000L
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
        set(value) { field = value; lairs.metrics = value }
    /** Tells a phone (by its owner hash) about a change it didn't ask for. */
    internal var push: (String, NetMsg) -> Unit = { _, _ -> }
    /** Brings a message to the phones that have the chat of a world: to everybody or to some, but not to others. */
    internal var spread: (String, Set<String>?, Set<String>, NetMsg) -> Unit = { _, _, _, _ -> }
    /** Players who are online, and the world they are looking at. Kept by the [Hub]. */
    internal val visiting = ConcurrentHashMap<String, String>()
    /** An Ark has left and its world is over; told to the keeper's log. */
    internal var ended: (String, SeasonFinale) -> Unit = { _, _ -> }

    /** Jewels, artifacts and skins change hands here. */
    private val market = Market(
        ::itemId, tell = { store, a -> store.account(a.owner)?.let { if (it.city.raid == null && it.city.siege == null) push(it.owner, look(store, it)) } },
        traded = { coins, fee -> metrics?.trade(coins, fee) },
    )

    private val talk = Talk(directory?.resolve("chat.json")?.toFile(), clock)
    private val alliances = Alliances(
        ::ref, ::byRef, online = { store, owner -> visiting[owner] == store.id }, fine = { talk.filter.fine(it) }, news = ::news,
        tell = { store, owner -> store.account(owner)?.let { tell(store, it) } }, dissolved = { store, id -> talk.forgetAlliance(store.id, id) },
    )
    private val lairs = Lairs(
        alliances, ::province, ::provinceCount, ::present, ::rewarded, tell = ::tell,
        news = { store, text -> post(store, Talk.Line(0, 0, store.id, ChatRoom.WORLD, text = text, voice = ChatVoice.NEWS)) }, itemId = ::itemId, roll = random::nextDouble,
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
            opened.sortedBy { it.startMs }.forEach { stores[it.id] = it; settled(it) }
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
            incoming = incoming(store, owner, now), assault = assault(store, owner, now),
            alliance = alliances.of(store, a)?.name.orEmpty(), tag = alliances.tag(store, a), calls = a?.let { alliances.calls(store, it) } ?: 0,
        )
        if (meta.phase == WorldPhase.ENDED) return view(known).copy(finale = meta.finale, finaleCity = meta.finaleCity)
        if (now < store.startMs) return view(null, "${meta.name} has not opened its gates yet").copy(gone = true)
        if (known == null && !welcomes(store)) return view(null, "${meta.name} doesn't take new rulers at the moment").copy(gone = true)

        val account = known ?: Account(owner, name, CityRules.newCity(random.nextInt(0x1000000).toLong(), now, meta.rules, store.startMs, knowledge(store)), plot = freePlot(store))
        val day = WorldTime.day(store.startMs, now)
        var city = today(store, account.city, now)
        val firstToday = city.deeds.lastDay != day
        if (firstToday) city = city.copy(deeds = city.deeds.copy(lastDay = day, daysActive = city.deeds.daysActive + 1))
        val current = lairs.collected(market.tidy(store, account.copy(name = name, city = city), now), now)
        city = current.city
        // Looking is free, except for the first look of the day, which is remembered.
        if (firstToday || known == null || account.hoards.size != current.hoards.size) store.commit(current)
        if (order == null || order.requestId in account.recent) return view(current)
        if (order.requestId.length !in 8..64) return view(current, "Invalid request")
        // A battle that is already running may still be finished during maintenance.
        if (meta.phase == WorldPhase.LOCKED && order.order !is CityOrder.EndRaid && order.order !is CityOrder.BeginSiege && order.order !is CityOrder.EndSiege && order.order !is CityOrder.Recall) {
            return view(current, meta.message.ifBlank { "${meta.name} is being looked after. Please come back a little later." })
        }
        if (order.order.aboutItems) {
            val lure = (order.order as? CityOrder.Lure)?.let { l -> current.items.firstOrNull { it.id == l.itemId }?.let { Jewel.of(it.kind) } }
            if (lure != null) lairs.lureRefusal(store, current, lure, now)?.let { return view(current, it) }
            val out = ItemRules.order(city, current.items, order.order, now, ::itemId, random::nextDouble)
            if (out.error != null) return view(current, out.error)
            val changed = current.copy(city = out.city, items = out.items, recent = (account.recent + order.requestId).takeLast(64))
            store.commit(changed)
            out.forged?.let { metrics?.forged(it.held) }
            out.burning?.let { metrics?.burned(it) }
            if (lure != null && out.burning == Burning.LURED) lairs.lure(store, changed, lure, now)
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
        if (siege is CityOrder.March || siege is CityOrder.OpenSiege || siege is CityOrder.EndSiege) {
            val asked = current.copy(recent = (account.recent + order.requestId).takeLast(64))
            return try {
                view(
                    when (siege) {
                        is CityOrder.March -> march(store, asked, siege, now)
                        is CityOrder.OpenSiege -> openSiege(store, asked, siege, now)
                        else -> endSiege(store, asked, siege as CityOrder.EndSiege, now)
                    },
                )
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
            outcome.battle?.let {
                updated = searched(updated, it, now)
                if (it.spent > 0) metrics?.charmed()
            }
        }
        updated = lairs.collected(rewarded(updated, now), now)
        store.commit(updated)
        if (order.order is CityOrder.Recall || order.order is CityOrder.BeginSiege) city.march?.let { m -> byRef(store, m.ref)?.let { tell(store, it) } }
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

    /** A new AI that still lives through its head start isn't there yet. One whose visit is only just due is. */
    private fun present(a: Account, now: Long) = a.ai == null || a.ai.nextMs > now - CityRules.HOUR_MS

    internal fun targets(owner: String, worldId: String, reply: (NetMsg) -> Unit) =
        later(reply, { TargetsList(worldId, 0, emptyList()) }) { targets(owner, worldId) }

    /** Whom [owner] could attack now: those whose strength is the closest to their own. */
    internal fun targets(owner: String, worldId: String): TargetsList {
        val store = stores[worldId] ?: return TargetsList(worldId, 0, emptyList())
        val now = clock()
        val mine0 = store.account(owner) ?: return TargetsList(worldId, 0, emptyList())
        val me = today(store, mine0.city, now)
        val mine = SiegeRules.strength(me)
        if (store.meta.phase != WorldPhase.OPEN || !me.rules.sieges) return TargetsList(worldId, mine, emptyList())
        val busy = besieged(store, now)
        var shielded = 0
        val open = ArrayList<SiegeTarget>()
        // Whoever fights right now may still look at the list.
        val calm = me.copy(siege = null, raid = null, march = null)
        for (a in store.all) {
            if (a.owner == owner || !present(a, now) || alliances.allied(a, mine0)) continue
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

    /** The army of [me] leaves for another city, a camp or a ruin. */
    private fun march(store: WorldStore, me: Account, order: CityOrder.March, now: Long): Account {
        if (order.marchId.length !in 8..64) throw Refusal("Invalid march")
        if (me.city.siege != null || me.city.raid != null) throw Refusal("Finish the battle first")
        if (me.city.march != null) throw Refusal("Your army is already on the road")
        if (Bosses.isBoss(order.ref)) return hunt(store, me, order, now)
        val wild = wild(store, order.ref)
        val other = if (wild != null) null else
            byRef(store, order.ref)?.takeIf { it.owner != me.owner && present(it, now) } ?: throw Refusal("This ruler has left the world")
        if (wild != null) {
            if (store.meta.rules.wilds == 0) throw Refusal("There is nothing to win there")
            if (wild.backMs > now) throw Refusal("Nobody is there at the moment")
        } else if (other != null && alliances.allied(me, other)) throw Refusal("${other.name} is in your alliance")
        else if (other != null) SiegeRules.refusal(me.city, CityRules.at(other.city, now), order.ref, now, order.revenge)?.let { throw Refusal(it) }
        val goal = wild?.spot ?: spot(store, other!!) ?: throw Refusal("No road leads there")
        val home = spot(store, me) ?: throw Refusal("Your city has no place on the map yet")
        val travel = MarchRules.travelMs(RealmMap.legs(home, goal) { province(store, it) }.sumOf { it.steps }, me.city)
        val out = me.copy(city = MarchRules.leave(me.city, order.marchId, order.ref, wild?.name ?: other!!.name, travel, order.revenge, now))
        store.commit(out)
        if (other != null) {
            tell(store, other)
            other.bond?.let { news(store, it.id, "${me.name} marches on ${other.name}!") }
        }
        return out
    }

    /** The army of [me] leaves for the lair of a beast, and the AI rulers of the same alliance come along. */
    private fun hunt(store: WorldStore, me: Account, order: CityOrder.March, now: Long): Account {
        val beast = lairs.beast(store, order.ref) ?: throw Refusal("The beast has left this place")
        lairs.refusal(me, beast, now)?.let { throw Refusal(it) }
        val goal = lairs.spot(store, order.ref) ?: throw Refusal("No road leads there")
        val home = spot(store, me) ?: throw Refusal("Your city has no place on the map yet")
        val travel = MarchRules.travelMs(RealmMap.legs(home, goal) { province(store, it) }.sumOf { it.steps }, me.city)
        val out = me.copy(city = MarchRules.leave(me.city, order.marchId, order.ref, beast.kind.label, travel, false, now))
        store.commit(out)
        val bond = me.bond
        if (me.ai != null || bond == null) return out
        news(store, bond.id, "${me.name} marches on the ${beast.kind.label} in province ${goal.province + 1}. Who comes along?")
        for (a in alliances.members(store, bond.id)) {
            val time = maxOf(now, a.city.updatedMs)
            if (a.ai == null || !present(a, now) || a.city.siege != null || a.city.raid != null) continue
            val city = today(store, a.city, time)
            if (city.march != null || city.troops.size < 5) continue
            val goes = runCatching { hunt(store, a.copy(city = city), CityOrder.March(ruler.id(), order.ref), time) }.getOrNull() ?: continue
            goes.city.march?.let { m -> store.commit(goes.copy(ai = goes.ai?.copy(nextMs = m.arriveMs))) }
        }
        return out
    }

    private fun openSiege(store: WorldStore, me: Account, order: CityOrder.OpenSiege, now: Long): Account {
        if (order.siegeId.length !in 8..64) throw Refusal("Invalid siege")
        if (me.city.siege != null || me.city.raid != null) throw Refusal("Finish the battle first")
        val there = me.city.march?.takeIf { it.ref == order.ref && it.arrived(now) } ?: throw Refusal("Your army isn't there")
        if (Bosses.isBoss(order.ref)) {
            val beast = lairs.beast(store, order.ref) ?: throw Refusal("The beast is not here any more")
            lairs.refusal(me, beast, now)?.let { throw Refusal(it) }
            val out = me.copy(city = SiegeRules.openWild(me.city, lairs.fort(store, Bosses.parse(order.ref)!!, beast), order.siegeId, order.ref, beast.kind.label, com.marian1x.agesofsiege.core.Cost(), now))
            store.commit(out)
            return out
        }
        val wild = wild(store, order.ref)
        val busy = order.ref in besieged(store, now)
        if (wild != null) {
            if (wild.backMs > now) throw Refusal("Somebody else was faster: nobody is left here")
            if (busy) throw Refusal("Somebody else is attacking this place right now")
            val loot = Wilds.loot(wild.poi.kind, wild.level) * (store.meta.rules.wilds / 100f)
            val out = me.copy(city = SiegeRules.openWild(me.city, fort(store, wild), order.siegeId, order.ref, wild.name, loot, now))
            store.commit(out)
            return out
        }
        val other = byRef(store, order.ref)?.takeIf { it.owner != me.owner && present(it, now) } ?: throw Refusal("This ruler has left the world")
        if (busy) throw Refusal("Somebody else is attacking ${other.name} right now")
        if (alliances.allied(me, other)) throw Refusal("${other.name} is in your alliance")
        val city = CityRules.at(other.city, now)
        if (!store.meta.rules.sieges) throw Refusal("Rulers of this world live in peace")
        if (SiegeRules.shielded(city, now) && !(there.revenge && SiegeRules.mayRevenge(me.city, order.ref, now))) throw Refusal("${other.name} is under a shield now")
        return opened(store, me, other, city, order, now)
    }

    private fun opened(store: WorldStore, me: Account, other: Account, there: CityState, order: CityOrder.OpenSiege, now: Long): Account {
        val out = me.copy(city = SiegeRules.open(me.city, there, order.siegeId, order.ref, other.name, other.ai != null, now))
        store.commit(out)
        return out
    }

    private fun endSiege(store: WorldStore, me: Account, order: CityOrder.EndSiege, now: Long): Account {
        val siege = me.city.siege?.takeIf { it.id == order.siegeId } ?: throw Refusal("That siege is already over")
        val battle = SiegeRules.replay(siege, order.moves, order.ticks)
        val fast = battle.marched > 0 && tooFast(battle.game.tick, now - siege.startMs)
        fights[siege.id]?.close(battle.moves, battle.game.tick)
        if (battle.spent > 0) metrics?.charmed()
        return settle(store, me.copy(suspicious = me.suspicious + if (fast) 1 else 0), battle, now)
    }

    // ------------------------------------------------------------ watching

    /** A siege as the watchers see it. It lives in memory only: after a restart they see the next one. */
    private class Fight(val id: String, val owner: String, val attacker: String, val ref: String, val name: String, val startMs: Long, val fort: CityState, val army: com.marian1x.agesofsiege.core.SiegeArmy) {
        val moves = ArrayList<SiegeMove>()
        var tick = 0
        var over = false
        /** An AI has thought its battle through already; it is shown and booked at its real pace. */
        var plan: SiegeBattle? = null
        /** When the AI looks after its city again. */
        var nextMs = 0L
        val watchers = HashMap<String, Long>()

        fun close(all: List<SiegeMove>, end: Int) {
            over = true
            // Somebody who gave up without a word leaves what was seen so far.
            if (all.size < moves.size) return
            moves.clear()
            moves += all
            tick = maxOf(tick, end)
        }

        fun known(now: Long): Int = plan?.let { if (over) it.game.tick else ((now - startMs - AI_LOOKS_MS).coerceAtLeast(0) * TICKS_PER_SECOND / 1000).toInt().coerceAtMost(it.game.tick) } ?: tick
    }

    /** By the number of the siege. On the worker. */
    private val fights = HashMap<String, Fight>()

    private fun fight(a: Account): Fight? = a.city.siege?.let { s ->
        fights.getOrPut(s.id) {
            fights.values.removeIf { it.startMs < clock() - 20 * 60_000 }
            Fight(s.id, a.owner, a.name, s.ref, s.name, s.startMs, s.fort, s.army)
        }
    }

    /** The phone of an attacker tells how far the battle is. */
    internal fun live(owner: String, msg: SiegeLive) {
        runCatching { worker.execute { runCatching { told(owner, msg) } } }
    }

    internal fun told(owner: String, msg: SiegeLive) {
        val a = stores[msg.worldId]?.account(owner)?.takeIf { it.city.siege?.id == msg.siegeId } ?: return
        val f = fight(a) ?: return
        if (f.over || f.plan != null || msg.from !in 0..f.moves.size || msg.from + msg.moves.size > SiegeRules.MAX_MOVES) return
        f.moves += msg.moves.drop(f.moves.size - msg.from)
        f.tick = msg.tick.coerceIn(f.tick, SiegeRules.MAX_TICKS)
    }

    internal fun watch(owner: String, q: WatchRead, reply: (NetMsg) -> Unit) = later(reply, { WatchView(q.worldId, q.ref, q.siegeId, error = it) }) { watch(owner, q) }

    internal fun watch(owner: String, q: WatchRead): WatchView {
        val now = clock()
        val store = stores[q.worldId]
        fun no(why: String) = WatchView(q.worldId, q.ref, q.siegeId, error = why)
        if (store == null || store.account(owner) == null || !store.meta.rules.watching) return no("Sieges of this world can't be watched")
        val first = q.siegeId.isEmpty()
        val target = q.ref.ifEmpty { ref(store, owner) }
        val f = if (first) store.all.firstOrNull { a -> a.owner != owner && a.city.siege?.let { it.ref == target && now < it.startMs + SiegeRules.LIMIT_MS } == true }?.let(::fight)
        else fights[q.siegeId]
        if (f == null) return no("This fight is over")
        if (first) metrics?.watched()
        f.watchers[owner] = now
        // The keeper may have stopped it, or its time has run out.
        if (store.account(f.owner)?.city?.siege?.id != f.id || now >= f.startMs + SiegeRules.LIMIT_MS) f.over = true
        val tick = f.known(now)
        val moves = f.plan?.moves?.filter { it.tick < tick } ?: f.moves
        return WatchView(
            q.worldId, q.ref, f.id, f.attacker, f.name, f.fort.takeIf { first }, f.army.takeIf { first },
            q.have, moves.drop(q.have), tick, f.over, f.watchers.values.count { it > now - 5_000 },
        )
    }

    /** Who storms the city of [owner] right now. */
    private fun assault(store: WorldStore, owner: String, now: Long): String? {
        val me = ref(store, owner)
        return store.all.firstOrNull { a -> a.city.siege?.let { it.begun && it.ref == me && now < it.startMs + SiegeRules.LIMIT_MS } == true }?.name
    }

    // ------------------------------------------------------------ the end of a siege

    /** Books the end of a siege in both cities with a single line of the journal. */
    private fun settle(store: WorldStore, me: Account, battle: com.marian1x.agesofsiege.core.SiegeBattle, now: Long): Account {
        val siege = me.city.siege ?: throw Refusal("That siege is already over")
        if (Bosses.isBoss(siege.ref)) return lairs.settle(store, me, battle, now)
        if (Wilds.isWild(siege.ref)) return settleWild(store, me, siege, battle, now)
        val other = byRef(store, siege.ref)
        val rules = store.meta.rules
        val booty = if (other == null || !battle.won) null else ItemRules.stolen(other.items, battle.damage, rules.theft, random::nextDouble)
        val prize = if (other == null || !battle.won) null else ItemRules.siegePrize(battle.damage, rules.jewels, random::nextDouble)
        val result = other?.let {
            SiegeRules.settle(me.city, CityRules.at(it.city, now), battle, ref(store, me.owner), me.name, me.ai != null, now, booty?.kind, prize?.kind)
        }
        // Nobody marched, or the other city is gone: everybody goes home as if nothing had happened.
        var out = me.copy(city = result?.from ?: SiegeRules.breakOff(if (other == null) me.city.copy(siege = siege.copy(begun = false)) else me.city).let { it.copy(march = me.city.march?.turned(now)) })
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

    private fun settleWild(store: WorldStore, me: Account, siege: com.marian1x.agesofsiege.core.CitySiege, battle: com.marian1x.agesofsiege.core.SiegeBattle, now: Long): Account {
        val wild = wild(store, siege.ref)
        val rules = store.meta.rules
        val won = battle.won && wild != null
        // Old stones hide more than a camp does.
        val prize = if (!won) null else ItemRules.siegePrize(battle.damage, rules.jewels * (if (wild!!.poi.kind == com.marian1x.agesofsiege.core.PoiKind.RUINS) 2 else 1) / 2, random::nextDouble)
        val coins = if (wild == null) 0 else (Wilds.coins(wild.poi.kind, wild.level).toLong() * rules.raidCoins / 100 * rules.wilds / 100).toInt()
        // A jewel that was hidden among the stones.
        val jewel = if (!won) null else ItemRules.wildJewel(wild!!.poi.kind, rules.jewels, random::nextDouble)
        val city = SiegeRules.settleWild(me.city, battle, coins, now, listOfNotNull(prize?.kind, jewel?.kind))
        val out = if (city == null) me.copy(city = SiegeRules.breakOff(me.city).copy(march = me.city.march?.turned(now))) else {
            val items = listOfNotNull(prize?.kind, jewel?.kind).fold(me.items) { all, kind -> ItemRules.received(city, all, Item(itemId(), kind, ItemSource.WON, now)) }
            if (me.ai == null && items.size > me.items.size) metrics?.found(items.size - me.items.size)
            rewarded(me.copy(city = city, items = items), now)
        }
        if (won) {
            // Those who move in next are a match for somebody who lives here.
            val keeps = store.all.filter { it.plot / RealmMap.PLOTS == wild!!.spot.province }.map { it.city.keepLevel }
            val level = ((if (keeps.isEmpty()) wild!!.level else keeps[random.nextInt(keeps.size)]) + random.nextInt(3) - 1).coerceIn(1, CityRules.MAX_KEEP)
            store.commit(listOf(out), newMeta = store.meta.copy(wilds = store.meta.wilds + (siege.ref to WildState(level, now + Wilds.restMs(wild!!.poi.kind)))))
        } else store.commit(out)
        if (me.ai == null && city != null) metrics?.camp(won)
        return out
    }

    /** Shows a player the city again, because something outside has changed. */
    private fun tell(store: WorldStore, a: Account) {
        if (a.ai == null && a.city.raid == null && a.city.siege == null) push(a.owner, look(store, a))
    }

    // ------------------------------------------------------------ the map

    private val provinces = HashMap<Long, Province>()

    private fun landSeed(store: WorldStore) = store.startMs / 1000 * 131 + store.id.hashCode()
    private fun province(store: WorldStore, n: Int): Province = RealmMap.seed(landSeed(store), n).let { seed ->
        if (provinces.size > 200) provinces.clear()
        provinces.getOrPut(seed) { Province(seed) }
    }

    private fun spot(store: WorldStore, a: Account): Spot? =
        if (a.plot < 0) null else Spot(a.plot / RealmMap.PLOTS, province(store, a.plot / RealmMap.PLOTS).plots[a.plot % RealmMap.PLOTS])

    /** A place in the first province that isn't full. */
    private fun freePlot(store: WorldStore, taken: Set<Int> = store.all.mapTo(HashSet()) { it.plot }): Int {
        val n = generateSequence(0) { it + 1 }.first { n -> (0 until RealmMap.PLOTS).any { n * RealmMap.PLOTS + it !in taken } }
        val free = (0 until RealmMap.PLOTS).map { n * RealmMap.PLOTS + it }.filter { it !in taken }
        return free[random.nextInt(free.size)]
    }

    /** Cities from before there was a map get their place. */
    private fun settled(store: WorldStore) {
        val taken = store.all.mapTo(HashSet()) { it.plot }
        val homeless = store.all.filter { it.plot < 0 }.sortedBy { it.city.deeds.joinedMs }.map { a -> a.copy(plot = freePlot(store, taken).also { taken += it }) }
        for (some in homeless.chunked(100)) store.commit(some)
    }

    /** A camp or a ruin as it is now. */
    private class Wild(val ref: String, val spot: Spot, val poi: Poi, val level: Int, val backMs: Long) {
        val name get() = Wilds.name(poi.kind)
    }

    private fun wild(store: WorldStore, ref: String): Wild? {
        val (n, id) = Wilds.parse(ref) ?: return null
        if (n !in 0 until provinceCount(store)) return null
        return province(store, n).let { p -> p.wilds.firstOrNull { it.id == id }?.let { wild(store, n, p, it) } }
    }

    private fun wild(store: WorldStore, n: Int, p: Province, poi: Poi): Wild {
        val ref = Wilds.ref(n, poi.id)
        val state = store.meta.wilds[ref]
        return Wild(ref, Spot(n, p.world.idx(poi.x, poi.y)), poi, state?.level ?: Wilds.firstLevel(p.seed, poi.id), state?.backMs ?: 0L)
    }

    private val forts = HashMap<String, CityState>()

    private fun fort(store: WorldStore, w: Wild): CityState {
        if (forts.size > 300) forts.clear()
        val seed = Math.floorMod(province(store, w.spot.province).seed + w.poi.id, 0x1000000L)
        return forts.getOrPut("$seed ${w.level} ${w.poi.kind}") { Wilds.fort(w.poi.kind, w.level, seed) }
    }

    private fun provinceCount(store: WorldStore): Int = (store.all.maxOfOrNull { it.plot } ?: 0).coerceAtLeast(0) / RealmMap.PLOTS + 1

    /** Armies on their way to the city of [owner]. */
    private fun incoming(store: WorldStore, owner: String, now: Long): List<Incoming> {
        val me = ref(store, owner)
        return store.all.mapNotNull { a ->
            a.city.march?.takeIf { it.ref == me && !it.returning && now < it.arriveMs + MarchRules.WAIT_MS && a.city.siege == null }?.let { Incoming(a.name, it.arriveMs, it.troops.size) }
        }.sortedBy { it.arriveMs }.take(5)
    }

    internal fun map(owner: String, worldId: String, province: Int, reply: (NetMsg) -> Unit) = later(reply, { MapView(worldId, clock()) }) { map(owner, worldId, province) }

    /** What [owner] sees of one province; -1 = their own. */
    internal fun map(owner: String, worldId: String, province: Int): MapView {
        val now = clock()
        val store = stores[worldId] ?: return MapView(worldId, now)
        val account = store.account(owner) ?: return MapView(worldId, now)
        val me = today(store, account.city, now)
        val myRef = ref(store, owner)
        val calm = me.copy(siege = null, raid = null, march = null)
        val count = provinceCount(store)
        val home = account.plot.coerceAtLeast(0) / RealmMap.PLOTS
        val n = (if (province < 0) home else province).coerceIn(0, count - 1)
        val p = province(store, n)
        val attackers = store.all.filter { a -> a.city.siege?.let { now < it.startMs + SiegeRules.LIMIT_MS } == true }.associate { it.city.siege!!.ref to it.name }
        val cities = store.all.filter { it.plot / RealmMap.PLOTS == n && it.plot >= 0 && present(it, now) }.map { a ->
            val c = CityRules.at(a.city, now)
            val ref = ref(store, a.owner)
            val mine = a.owner == owner
            MapCity(
                ref, a.name, a.plot % RealmMap.PLOTS, c.keepLevel, c.era, c.keepSkin, SiegeRules.strength(c),
                towers = c.structures.count { Content.isTower(it.defId) && it.defId != "wall" && c.jobAt(it.x, it.y)?.isSite != true },
                soldiers = c.troops.size, loot = if (mine) com.marian1x.agesofsiege.core.Cost() else SiegeRules.loot(c),
                shieldMs = c.shieldMs, besieger = attackers[ref], ai = a.ai != null, me = mine,
                refusal = if (mine) null else if (alliances.allied(a, account)) "${a.name} is in your alliance" else SiegeRules.refusal(calm, c, ref, now, revenge = true),
                tag = alliances.tag(store, a), ally = !mine && alliances.allied(a, account), bonded = a.bond != null,
            )
        }
        val rules = store.meta.rules
        val wilds = if (rules.wilds == 0) emptyList() else p.wilds.map { poi ->
            val w = wild(store, n, p, poi)
            MapWild(
                w.ref, poi.kind, w.spot.cell, w.level, SiegeRules.strength(fort(store, w)), Wilds.loot(poi.kind, w.level) * (rules.wilds / 100f),
                (Wilds.coins(poi.kind, w.level).toLong() * rules.raidCoins / 100 * rules.wilds / 100).toInt(), w.backMs.takeIf { it > now } ?: 0L, attackers[w.ref],
            )
        }
        val mySpot = spot(store, account)
        val toGate = if (mySpot == null || n == home) 0 else
            RealmMap.legs(mySpot, Spot(n, if (n > home) p.westGate else p.eastGate)) { province(store, it) }.sumOf { it.steps }
        return MapView(worldId, now, p.seed, n, count, home, toGate, cities, wilds, marches(store, n, now, account, myRef), lairs.view(store, n, account, now))
    }

    /** Every army that passes through province [n]. */
    private fun marches(store: WorldStore, n: Int, now: Long, viewer: Account, myRef: String): List<MapMarch> = store.all.mapNotNull { a ->
        if (a.city.march == null || !present(a, now)) return@mapNotNull null
        val c = CityRules.at(a.city, now)
        val m = c.march ?: return@mapNotNull null
        val from = spot(store, a) ?: return@mapNotNull null
        val to = wild(store, m.ref)?.spot ?: lairs.spot(store, m.ref) ?: byRef(store, m.ref)?.let { spot(store, it) } ?: return@mapNotNull null
        if (n !in minOf(from.province, to.province)..maxOf(from.province, to.province)) return@mapNotNull null
        val legs = RealmMap.legs(from, to) { province(store, it) }
        val all = legs.sumOf { it.steps }.coerceAtLeast(1).toFloat()
        val at = legs.indexOfFirst { it.province == n }
        val before = legs.take(at).sumOf { it.steps }
        val leg = legs[at]
        MapMarch(
            m.id, a.name, m.name, leg.from, leg.to, before / all, if (at == legs.lastIndex) 1f else (before + leg.steps) / all,
            m.leftMs, m.arriveMs, m.turnMs, m.homeMs, c.era,
            m.troops.groupingBy { it.defId }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }, m.troops.size,
            me = a.owner == viewer.owner, hostile = m.ref == myRef && !m.returning, besieging = c.siege != null,
            ally = a.owner != viewer.owner && alliances.allied(a, viewer),
        )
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
        ask { for (s in stores.values.toList()) if (awake(s)) { launches(s); if (awake(s)) populate(s, clock()); alliances.heal(s); if (awake(s)) lairs.live(s, clock()) } }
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
            store.commit(Account(ruler.id(), ruler.name(store.all.mapTo(HashSet()) { it.name }), city, ai = AiMind(level, born + random.nextInt(600_000)), plot = freePlot(store)))
        } else if (ais.size > wanted) {
            // Nobody marches to a city that vanishes meanwhile.
            val busy = besieged(store, now) + store.all.mapNotNull { a -> a.city.march?.ref?.takeIf { a.ai == null } }
            ais.filter { ref(store, it.owner) !in busy }.minWithOrNull(compareBy({ it.bond != null }, { SiegeRules.strength(it.city) }))?.let { store.commit(emptyList(), removed = listOf(it.owner)) }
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
            if (city.siege != null && finish(store, a, now)) return
            // What was left of a battle when the server stopped.
            city = city.copy(raid = null, siege = null)
            if (city.march?.arrived(time) == true) return strike(store, a.owner, mind.level, time, next)
            val visit = ruler.visit(city, mind.level)
            var out = a.copy(city = visit.city)
            for (battle in visit.battles) out = searched(out, battle, time)
            out = ruler.treasures(rewarded(out, time), mind.level, time, ::itemId).copy(ai = mind.copy(nextMs = next))
            val done = ask {
                put(store, a, out).also { if (it && next > now) runCatching { market.visit(store, a.owner, mind.level, clock(), random::nextDouble) }.onFailure { e -> System.err.println("AI ruler ${a.name} on the market: $e") } }
            }
            if (!done) return
            if (next > now && random.nextDouble() < mind.level.siegeChance) attack(store, out.owner, mind.level, sieges)
        } catch (t: Throwable) {
            System.err.println("AI ruler ${a.name}: $t")
            ask { put(store, a, a.copy(ai = mind.copy(nextMs = maxOf(now, time) + CityRules.HOUR_MS))) }
        }
    }

    /** An AI looks for a city or a camp it can beat, and its army leaves. */
    private fun attack(store: WorldStore, owner: String, level: AiLevel, sieges: Boolean) {
        ask {
            val now = clock()
            val me = store.account(owner)?.takeIf { it.ai != null && it.city.siege == null && it.city.march == null && it.city.troops.size >= 5 && awake(store) } ?: return@ask
            val city = today(store, me.city, now)
            val busy = besieged(store, now)
            val camps = if (store.meta.rules.wilds == 0 || me.plot < 0) emptyList() else province(store, me.plot / RealmMap.PLOTS).let { p ->
                p.wilds.map { wild(store, me.plot / RealmMap.PLOTS, p, it) }.filter { it.backMs <= now && it.ref !in busy && it.level in city.keepLevel - 2..city.keepLevel }
            }
            val rulers = if (sieges) targets(owner, store.id).targets else emptyList()
            val ref = if (camps.isNotEmpty() && (rulers.isEmpty() || random.nextInt(2) == 0)) camps[random.nextInt(camps.size)].ref else {
                val best = if (level == AiLevel.EASY) rulers else rulers.sortedByDescending { it.loot.total.toDouble() / it.strength }.take(3)
                best.ifEmpty { return@ask }.let { it[random.nextInt(it.size)].ref }
            }
            val out = runCatching { march(store, me.copy(city = city), CityOrder.March(ruler.id(), ref), now) }.getOrNull() ?: return@ask
            // Back at the map when the army arrives.
            val arrives = out.city.march?.arriveMs ?: return@ask
            if (arrives < out.ai!!.nextMs) store.commit(out.copy(ai = out.ai.copy(nextMs = arrives)))
        }
    }

    /** The army of an AI has arrived at [time]: it attacks, or goes home if that would be foolish. */
    private fun strike(store: WorldStore, owner: String, level: AiLevel, time: Long, next: Long) {
        val opened = ask {
            val me = store.account(owner)?.takeIf { it.ai != null && awake(store) } ?: return@ask null
            val ready = me.copy(city = today(store, me.city.copy(raid = null, siege = null), time), ai = me.ai!!.copy(nextMs = next))
            val goal = ready.city.march?.ref ?: return@ask null
            if (Bosses.isBoss(goal) && lairs.advice(store, ready, goal, clock()) == null) {
                // The players give the sign.
                store.commit(ready.copy(ai = ready.ai!!.copy(nextMs = time + 10_000)))
                return@ask null
            }
            if (Bosses.isBoss(goal) && lairs.advice(store, ready, goal, clock()) == false) {
                store.commit(ready.copy(city = ready.city.copy(march = ready.city.march?.turned(time))))
                return@ask null
            }
            runCatching { openSiege(store, ready, CityOrder.OpenSiege(ruler.id(), goal), time) }.getOrElse {
                store.commit(ready.copy(city = ready.city.copy(march = ready.city.march?.turned(time))))
                null
            }
        } ?: return
        val siege = opened.city.siege ?: return
        val battle = ruler.attack(siege.fort, siege.army, level)
        // Before a beast every blow counts.
        val goes = battle.won || level == AiLevel.EASY || Bosses.isBoss(siege.ref)
        ask {
            val me = store.account(owner)?.takeIf { it.city.siege?.id == siege.id } ?: return@ask
            val now = maxOf(clock(), siege.startMs)
            val ends = siege.startMs + AI_LOOKS_MS + battle.game.tick * 1000L / TICKS_PER_SECOND
            if (goes && ends > now && now - siege.startMs < 60_000) {
                // It happens now, so everybody can watch it and nothing is decided before the last blow.
                val begun = me.copy(city = SiegeRules.begin(me.city), ai = me.ai?.copy(nextMs = ends))
                store.commit(begun)
                fight(begun)?.let { it.plan = battle; it.nextMs = next }
                byRef(store, siege.ref)?.let { tell(store, it) }
            } else if (goes) settle(store, me, battle, now) else store.commit(me.copy(city = me.city.copy(siege = null, march = me.city.march?.turned(now))))
        }
    }

    /** Books the battle that the AI [a] has fought before everybody's eyes. */
    private fun finish(store: WorldStore, a: Account, now: Long): Boolean = ask {
        val f = a.city.siege?.let { fights[it.id] }
        val plan = f?.plan
        if (plan == null || store.account(a.owner) !== a || !awake(store)) return@ask false
        f.over = true
        settle(store, a.copy(ai = a.ai?.copy(nextMs = maxOf(f.nextMs, now + 1000))), plan, maxOf(now, a.city.siege!!.startMs))
        true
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
            launch = launch(store, account.owner), incoming = incoming(store, account.owner, now),
            assault = assault(store, account.owner, now),
            alliance = alliances.of(store, a)?.name.orEmpty(), tag = alliances.tag(store, a), calls = alliances.calls(store, a),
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
        talk.forget(owner)
        for (s in stores.values) if (s.account(owner) != null) s.commit(emptyList(), removed = listOf(owner))
        refused.remove(owner)
        Unit
    }

    internal class MarketPage(val stalls: List<Market.Shown>, val deals: List<Market.Deal>)

    internal fun marketPage(worldId: String): MarketPage = ask { store(worldId).let { MarketPage(market.stalls(it, clock()), market.deals(it)) } }

    /** Takes something off the market and gives it back; returns its owner. */
    internal fun takeDown(worldId: String, stall: Long): Account = ask { market.takeDown(store(worldId), stall, clock()) }

    // ------------------------------------------------------------ alliances

    internal fun alliances(owner: String, worldId: String, order: AllianceOrder?, reply: (NetMsg) -> Unit) =
        later(reply, { AllianceView(worldId, error = it) }) { alliances(owner, worldId, order) }

    /** Carries out [order] (null = just look) and shows the alliances afterwards. */
    internal fun alliances(owner: String, worldId: String, order: AllianceOrder?): AllianceView {
        val store = stores[worldId] ?: return AllianceView(worldId, error = "This world is closed")
        val now = maxOf(clock(), store.account(owner)?.city?.updatedMs ?: 0L)
        return try {
            val note = order?.let { alliances.order(store, owner, it, now) }
            alliances.view(store, owner, now, note = note)
        } catch (e: Refusal) {
            alliances.view(store, owner, now, error = e.message)
        }
    }

    internal fun allianceCards(worldId: String): List<AllianceCard> = ask { alliances.cards(store(worldId), clock()) }

    internal fun renameAlliance(worldId: String, id: String, name: String, tag: String, motto: String): String = ask { alliances.rename(store(worldId), id, name, tag, motto).name }

    internal fun dissolveAlliance(worldId: String, id: String): String = ask { alliances.dissolve(store(worldId), id).name }

    // ------------------------------------------------------------ the great beasts

    internal class BeastCard(val province: Int, val beast: Beast, val life: Int, val hunters: List<Pair<String, Int>>)

    /** Every lair of a world, empty ones included. */
    internal fun beasts(worldId: String): List<BeastCard> = ask {
        val store = store(worldId)
        val now = clock()
        (0 until provinceCount(store)).mapNotNull { n ->
            store.meta.beasts[n]?.let { b -> BeastCard(n, b, b.life(now), if (b.raging(now)) b.blows.map { (o, blow) -> (store.account(o)?.name ?: "?") to blow.points } else emptyList()) }
        }
    }

    internal fun sendBeast(worldId: String, province: Int, kind: BossKind, level: Int): Beast = ask {
        val store = store(worldId)
        if (province !in 0 until provinceCount(store)) throw Refusal("This world has ${provinceCount(store)} provinces")
        if (store.meta.rules.bosses == 0) throw Refusal("Great beasts are switched off in the rules of this world")
        if (store.meta.beasts[province]?.raging(clock()) == true) throw Refusal("The beast there is being fought right now")
        lairs.send(store, province, kind, level, clock())
    }

    internal fun removeBeast(worldId: String, province: Int): Beast = ask { lairs.remove(store(worldId), province, clock()) }

    // ------------------------------------------------------------ the chat

    /** News for the chat room of an alliance. */
    private fun news(store: WorldStore, alliance: String, text: String) {
        post(store, Talk.Line(0, 0, store.id, ChatRoom.ALLIANCE, alliance, text = text, voice = ChatVoice.NEWS))
    }

    /** Stores a line and brings it to everybody who can read it. */
    private fun post(store: WorldStore, draft: Talk.Line) {
        val line = talk.add(draft)
        when (line.room) {
            ChatRoom.WORLD -> spread(store.id, null, talk.blockedBy(line.owner), ChatNew(store.id, shown(store, line, "")))
            ChatRoom.ALLIANCE -> spread(store.id, alliances.members(store, line.alliance).mapTo(HashSet()) { it.owner }, talk.blockedBy(line.owner), ChatNew(store.id, shown(store, line, "")))
            ChatRoom.PRIVATE -> for (o in setOf(line.owner, line.to)) spread(store.id, setOf(o), emptySet(), ChatNew(store.id, shown(store, line, o)))
        }
    }

    private fun shown(store: WorldStore, l: Talk.Line, reader: String): ChatLine {
        val mine = l.owner == reader
        val private = l.room == ChatRoom.PRIVATE
        return ChatLine(
            l.id, l.ms, l.room, if (l.owner.isEmpty()) "" else ref(store, l.owner), l.name, l.text, l.tag, l.voice,
            with = if (private) ref(store, if (mine) l.to else l.owner) else "", withName = if (!private) "" else if (mine) l.toName else l.name,
        )
    }

    /** Why [a] can't write here, or null. */
    private fun silence(store: WorldStore, a: Account, room: ChatRoom? = null): String? = when {
        !store.meta.rules.chat -> "The chat of this world is closed"
        room != ChatRoom.ALLIANCE && a.city.keepLevel < ChatRules.KEEP && CityRules.at(a.city, clock()).keepLevel < ChatRules.KEEP -> "You can write as soon as your Keep has level ${ChatRules.KEEP}"
        else -> null
    }

    internal fun chat(owner: String, worldId: String, closed: String?, reply: (NetMsg) -> Unit) = later(reply, { ChatView(worldId, closed = it) }) { chat(owner, worldId, closed) }

    /** Everything [owner] can read. [closed] tells why they can't write, if the keeper has forbidden it. */
    internal fun chat(owner: String, worldId: String, closed: String? = null): ChatView {
        val store = stores[worldId] ?: return ChatView(worldId, closed = "This world is closed")
        val a = store.account(owner) ?: return ChatView(worldId, closed = "You have no city in this world")
        return ChatView(
            worldId, ref(store, owner), if (store.meta.rules.chat) talk.lines(worldId, owner, a.bond?.id.orEmpty()).map { shown(store, it, owner) } else emptyList(),
            talk.blocked(owner).map { (o, name) -> ChatName(ref(store, o), name) }, closed ?: silence(store, a),
        )
    }

    internal fun say(owner: String, msg: ChatSay, closed: String?, reply: (NetMsg) -> Unit) = later(reply, { ChatDone(msg.worldId, msg.requestId, it) }) { say(owner, msg, closed) }

    internal fun say(owner: String, msg: ChatSay, closed: String? = null): ChatDone {
        val store = stores[msg.worldId]
        val a = store?.account(owner) ?: return ChatDone(msg.worldId, msg.requestId, "You have no city in this world")
        val text = WordFilter.tidy(msg.text)
        val other = if (msg.room == ChatRoom.PRIVATE) byRef(store, msg.to) else null
        val error = closed ?: silence(store, a, msg.room) ?: when {
            msg.room == ChatRoom.ALLIANCE && a.bond == null -> "You are in no alliance"
            msg.room != ChatRoom.PRIVATE -> null
            other == null || other.owner == owner -> "This ruler has left the world"
            other.ai != null -> "${other.name} is an AI ruler and doesn't answer letters"
            talk.blocks(owner, other.owner) -> "You have blocked ${other.name}"
            talk.blocks(other.owner, owner) -> "${other.name} doesn't take your messages"
            else -> null
        } ?: talk.refusal(owner, text)
        if (error != null) return ChatDone(msg.worldId, msg.requestId, error)
        post(
            store, Talk.Line(
                0, 0, store.id, msg.room, if (msg.room == ChatRoom.ALLIANCE) a.bond!!.id else "", owner, a.name, alliances.tag(store, a), text,
                to = other?.owner.orEmpty(), toName = other?.name.orEmpty(),
            ),
        )
        metrics?.message()
        return ChatDone(msg.worldId, msg.requestId)
    }

    private val complaints = HashMap<String, ArrayDeque<Long>>()

    internal fun report(owner: String, msg: ChatReport, reply: (NetMsg) -> Unit) = later(reply, { ChatDone(msg.worldId, error = it) }) { report(owner, msg) }

    /** Lays a line, or the name of a ruler or an alliance, before the keeper. */
    internal fun report(owner: String, msg: ChatReport): ChatDone {
        fun no(why: String) = ChatDone(msg.worldId, error = why)
        val store = stores[msg.worldId]
        val a = store?.account(owner) ?: return no("You have no city in this world")
        val now = clock()
        val mine = complaints.getOrPut(owner) { ArrayDeque() }
        while (mine.isNotEmpty() && now - mine.first() > CityRules.HOUR_MS) mine.removeFirst()
        if (mine.size >= 10) return no("You have reported a lot already. The keeper will look at it.")
        val line = if (msg.id != 0L) {
            talk.line(store.id, msg.id)?.takeIf { it.voice == ChatVoice.PLAYER && it.owner != owner && talk.sees(it, owner, a.bond?.id.orEmpty()) } ?: return no("That line is gone")
        } else {
            val alliance = store.meta.alliances[msg.ref]
            val ruler = if (alliance == null) byRef(store, msg.ref) else null
            when {
                alliance != null -> Talk.Line(0, now, store.id, ChatRoom.WORLD, alliance.id, name = alliance.name, tag = alliance.tag, text = "The alliance ${alliance.name} [${alliance.tag}]: ${alliance.motto}")
                ruler != null && ruler.ai == null -> Talk.Line(0, now, store.id, ChatRoom.WORLD, owner = ruler.owner, name = ruler.name, text = "The name ${ruler.name}")
                else -> return no("This ruler has left the world")
            }
        }
        mine += now
        metrics?.reported()
        if (talk.report(line, owner, a.name, WordFilter.tidy(msg.reason))) hide(store, line.id)
        return ChatDone(msg.worldId, note = "Thank you. The keeper of the server will look at it.")
    }

    private fun hide(store: WorldStore, id: Long): Talk.Line? = talk.hide(store.id, id)?.also { spread(store.id, null, emptySet(), ChatGone(store.id, id)) }

    internal fun block(owner: String, msg: ChatBlock, closed: String?, reply: (NetMsg) -> Unit) = later(reply, { ChatView(msg.worldId, closed = it) }) { block(owner, msg, closed) }

    internal fun block(owner: String, msg: ChatBlock, closed: String? = null): ChatView {
        val store = stores[msg.worldId]
        val other = store?.let { s -> byRef(s, msg.ref)?.let { it.owner to it.name } ?: talk.blocked(owner).entries.firstOrNull { ref(s, it.key) == msg.ref }?.toPair() }
        if (other != null && other.first != owner) talk.block(owner, other.first, other.second, msg.on)
        return chat(owner, msg.worldId, closed)
    }

    /** Writes the chat to the disk. */
    internal fun saveTalk(wait: Boolean = false) {
        runCatching { worker.submit { talk.saveIfDirty() }.let { if (wait) it.get(5, TimeUnit.SECONDS) } }
    }

    internal class TalkPage(val lines: List<Talk.Line>, val reports: List<Talk.Report>, val words: List<String>, val alliances: Map<String, String>)

    /** What the keeper may read: the open rooms and what was reported, never a private line that wasn't. */
    internal fun talkPage(worldId: String): TalkPage = ask {
        TalkPage(if (worldId.isEmpty()) emptyList() else talk.open(worldId).takeLast(400), talk.reports(), talk.words, stores[worldId]?.meta?.alliances?.mapValues { it.value.name }.orEmpty())
    }

    internal fun openReports(): Int = ask { talk.reports().count { it.verdict.isEmpty() } }

    /** The keeper takes a line away, or lets it be seen again. */
    internal fun moderate(worldId: String, id: Long, gone: Boolean): Talk.Line = ask {
        val store = store(worldId)
        (if (gone) hide(store, id) else talk.hide(worldId, id, gone = false)) ?: throw Refusal("That line is not there any more")
    }

    internal fun decide(report: Long, remove: Boolean): Talk.Report = ask {
        val r = talk.decide(report, if (remove) "removed" else "kept") ?: throw Refusal("That report is not there any more")
        if (r.line.id != 0L) stores[r.world]?.let { if (remove) hide(it, r.line.id) else talk.hide(r.world, r.line.id, gone = false) }
        r
    }

    internal fun setWords(words: List<String>): Unit = ask { talk.words = words }

    /** Words of the keeper for everybody in a world. */
    internal fun speak(worldId: String, text: String): Unit = ask {
        post(store(worldId), Talk.Line(0, 0, worldId, ChatRoom.WORLD, name = "Server", text = WordFilter.tidy(text), voice = ChatVoice.KEEPER))
    }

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
            a.copy(city = MarchRules.home(c).copy(updatedMs = maxOf(now, c.updatedMs), raid = null, siege = null, shieldMs = if (c.shieldMs == 0L) 0L else c.shieldMs + away, jobs = c.jobs.map { it.copy(startMs = it.startMs + away, endsMs = it.endsMs + away) },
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
        stores[id] = WorldStore(folder(id), id, clock()).also(::settled)
        id
    }
}
