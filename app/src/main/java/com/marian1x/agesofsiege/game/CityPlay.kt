package com.marian1x.agesofsiege.game

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.core.CityBattle
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRead
import com.marian1x.agesofsiege.core.CityReport
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.CommandResult
import com.marian1x.agesofsiege.core.Forged
import com.marian1x.agesofsiege.core.Incoming
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.MapRead
import com.marian1x.agesofsiege.core.MapView
import com.marian1x.agesofsiege.core.MarchRules
import com.marian1x.agesofsiege.core.MarketRead
import com.marian1x.agesofsiege.core.MarketRules
import com.marian1x.agesofsiege.core.MarketView
import com.marian1x.agesofsiege.core.Province
import com.marian1x.agesofsiege.core.RulerLine
import com.marian1x.agesofsiege.core.SeasonRead
import com.marian1x.agesofsiege.core.SeasonView
import com.marian1x.agesofsiege.core.SiegeAction
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeEntry
import com.marian1x.agesofsiege.core.SiegeLive
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.TargetsList
import com.marian1x.agesofsiege.core.TargetsRead
import com.marian1x.agesofsiege.core.Trade
import com.marian1x.agesofsiege.core.WatchRead
import com.marian1x.agesofsiege.core.WatchView
import com.marian1x.agesofsiege.core.WatchedSiege
import com.marian1x.agesofsiege.core.WorldInfo
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldsList
import com.marian1x.agesofsiege.core.WorldsRead
import java.util.UUID

/**
 * This phone's visit to its city in the online world.
 *
 * Orders are carried out here at once with the shared rules, so taps feel instant, and sent to the server, whose
 * answer replaces whatever was guessed. Orders without an answer are sent again after a lost connection; the
 * server never carries out the same one twice.
 */
class CityPlay(private val c: GameController, context: android.content.Context, private val session: PartySession) {
    /** The chat and the alliances of this world. */
    val talk = CityTalk(c, context, session) { worldId }
    /** The city as of the last [update], or null until the server has shown it. */
    var city by mutableStateOf<CityState?>(null)
        private set
    /** Jewels, artifacts and skins of this ruler in this world. */
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    /** How the last try with a jewel ended, until the player has seen it. */
    var forged by mutableStateOf<Forged?>(null)
        private set
    /** The server is deciding about a jewel or making a skin. */
    var forging by mutableStateOf(false)
        private set
    /** What is for sale and what became of this ruler's offers, or null until the server has told. */
    var market by mutableStateOf<MarketView?>(null)
        private set
    /** Offers on the market that wait for this ruler's word. */
    var offers by mutableIntStateOf(0)
        private set
    /** The race for the Ark, or null until the server has told. */
    var season by mutableStateOf<SeasonView?>(null)
        private set
    /** Another ruler whose Ark is about to leave. */
    var launch by mutableStateOf<RulerLine?>(null)
        private set
    private var lastTrade: Trade? = null
    /** The jewel that was burned last to lure a beast. */
    private var bait: Jewel? = null
    /** The worlds to choose from, or null until the server has listed them. */
    var worlds by mutableStateOf<List<WorldInfo>?>(null)
        private set
    /** The world being visited, or null while the player chooses. */
    var worldId by mutableStateOf<String?>(null)
        private set
    var worldName by mutableStateOf("")
        private set
    /** Words of the server's keeper to everybody in this world. */
    var message by mutableStateOf("")
        private set
    /** Closed for maintenance: the city can only be looked at. */
    var locked by mutableStateOf(false)
        private set
    /** Why the city can't be shown, or null. */
    var issue by mutableStateOf<String?>(null)
        private set
    /** The raid being fought on this phone. */
    var raid by mutableStateOf<CityBattle?>(null)
        private set
    /** The siege of another ruler's city being fought on this phone, or the one that is watched. */
    var siege by mutableStateOf<SiegeBattle?>(null)
        private set
    /** Whose city that is. */
    var siegeName by mutableStateOf("")
        private set
    /** Somebody else's siege that is on the screen now; [siege] is its battle. */
    var watch by mutableStateOf<WatchedSiege?>(null)
        private set
    /** The watched battle has been fought to its end. */
    var watchOver by mutableStateOf(false)
        private set
    private var watchWanted: String? = null
    private var watchAskedMs = 0L
    /** Moves the server knows already, and when it was told last. */
    private var toldMoves = 0
    private var toldMs = 0L
    /** Who storms this city right now. */
    var assault by mutableStateOf<String?>(null)
        private set
    /** The gate the next soldiers march through. */
    var gate by mutableIntStateOf(0)
    /** The attack list opens at the chronicle. */
    internal var chronicle = false
    /** Whom this ruler could attack, or null until the server has told. */
    var targets by mutableStateOf<TargetsList?>(null)
        private set
    /** The part of the world on the map, or null until the server has shown it. */
    var map by mutableStateOf<MapView?>(null)
        private set
    /** The land of [map]. */
    var land: Province? = null
        private set
    private var mapWanted = -1
    private var mapAskedMs = 0L
    /** Armies on their way to this city. */
    var incoming by mutableStateOf<List<Incoming>>(emptyList())
        private set
    private var warned = emptySet<Long>()
    /** The army whose arrival the player knows about. */
    private var arrivalTold: String? = null
    /** The result of the last siege to show. */
    var siegeReport by mutableStateOf<SiegeEntry?>(null)
        private set
    /** Attacks on this city that the player hasn't seen yet, the latest first. */
    var assaults by mutableStateOf<List<SiegeEntry>>(emptyList())
        private set
    /** A beast has fallen, and this is the player's share. */
    var spoils by mutableStateOf<SiegeEntry?>(null)
        private set
    /** Waiting for the server to open a battle or to check how one went. */
    var waiting by mutableStateOf(false)
        private set
    /** The raid report to show. */
    var report by mutableStateOf<CityReport?>(null)
        private set
    /** Server clock, renewed a few times a second. */
    var nowMs by mutableLongStateOf(0L)
        private set
    var worldStartMs by mutableLongStateOf(0L)
        private set

    val online get() = session.online
    val status get() = session.status
    val calm get() = city != null && raid == null && siege == null
    /** Server clock of this very moment, for things that move on the map. */
    val clockMs: Long get() = SystemClock.elapsedRealtime() + clockOffset
    val shieldLeft: Long get() = ((city?.shieldMs ?: 0L) - nowMs).coerceAtLeast(0L)

    private val pending = LinkedHashMap<String, CityOrder>()
    /** The event as the server told it last. */
    private var city0: com.marian1x.agesofsiege.core.EventScore? = null
    private var clockOffset = 0L
    private var retryAt = 0L
    private var siegeId: String? = null
    /** The season is over and its last show has started. */
    private var over = false

    init {
        if (session.online) onOnline()
    }

    /** The connection is up (again): ask for the worlds or the city, or repeat what was never answered. */
    fun onOnline() {
        if (over) return
        val rules = session.cityRules
        issue = when {
            rules == 0 -> "This game server has no online world yet."
            rules > CityRules.VERSION -> "The online world was updated. Please update the app."
            rules < CityRules.VERSION -> "Your app is newer than the game server. Please try again later."
            else -> null
        }
        if (issue != null) return c.releaseCurtain()
        toldMoves = 0
        talk.onOnline()
        val world = worldId ?: return session.sendCity(WorldsRead)
        if (pending.isEmpty()) session.sendCity(CityRead(world)) else for ((id, order) in pending) session.sendCity(CityDo(id, order, world))
    }

    fun onWorlds(list: WorldsList) {
        clockOffset = list.nowMs - SystemClock.elapsedRealtime()
        nowMs = list.nowMs
        // The player's own cities first, then what is open, then the past.
        worlds = list.worlds.sortedWith(
            compareBy({ it.phase == WorldPhase.ENDED }, { it.myKeep == 0 }, { it.startMs > list.nowMs }, { -it.startMs }),
        )
    }

    /** Asks for a fresh list of servers. */
    fun refreshWorlds() {
        if (worldId == null && session.online) session.sendCity(WorldsRead)
    }

    fun canEnter(w: WorldInfo): Boolean =
        w.phase == WorldPhase.ENDED || (w.startMs <= nowMs && (w.myKeep > 0 || (w.open && w.phase == WorldPhase.OPEN)))

    fun enter(w: WorldInfo) {
        if (worldId != null) return
        worldId = w.id
        worldName = w.name
        issue = null
        session.sendCity(CityRead(w.id))
    }

    /** Back to the list of worlds, if nothing is going on here. */
    fun chooseAgain(): Boolean {
        if (raid != null || siege != null || waiting || pending.isNotEmpty() || !session.online) return false
        onGone(null)
        return true
    }

    /** This world can't be visited (any more): the list of worlds is shown again, with the [reason]. */
    fun onGone(reason: String?) {
        if (over) return
        val seen = city != null
        city = null
        items = emptyList()
        forged = null
        forging = false
        market = null
        offers = 0
        season = null
        launch = null
        raid = null
        report = null
        map = null
        land = null
        mapWanted = -1
        incoming = emptyList()
        assault = null
        talk.clear()
        dropSiege()
        waiting = false
        pending.clear()
        retryAt = 0L
        worldId = null
        worlds = null
        issue = reason
        if (seen) c.cityLost()
        session.sendCity(WorldsRead)
    }

    fun onView(view: CityView) {
        if (over || view.worldId != worldId) return
        c.releaseCurtain()
        val finale = view.finale
        if (finale != null) {
            over = true
            raid = null
            report = null
            dropSiege()
            waiting = false
            pending.clear()
            forged = null
            forging = false
            items = emptyList()
            city = null
            c.cityFinale(finale, view.finaleCity)
            return
        }
        if (view.gone) return onGone(view.error)
        val order = view.requestId?.let { pending[it] }
        val shown = view.city
        if (shown == null) {
            // The server had a problem: nothing is lost, the order waits for the next try.
            retryAt = SystemClock.elapsedRealtime() + 4_000
            if (city == null) issue = view.error
            return
        }
        issue = null
        view.requestId?.let(pending::remove)
        clockOffset = view.nowMs - SystemClock.elapsedRealtime()
        worldStartMs = view.worldStartMs
        worldName = view.worldName
        message = view.message
        locked = view.phase == WorldPhase.LOCKED
        if (order is CityOrder.StartRaid || order is CityOrder.EndRaid || order is CityOrder.OpenSiege || order is CityOrder.EndSiege || order is CityOrder.March) waiting = false
        if (order is CityOrder.March && view.error != null) refreshTargets()
        if (order?.aboutItems == true || order?.aboutMarket == true) forging = false
        // Somebody bought or answered something, or our own order is done: the open market is out of date.
        if (market != null && (order == null || order.aboutMarket)) refreshMarket()
        view.error?.let { c.cityRefused(it) }
        talk.onCity(view, first = city == null)
        view.forged?.let {
            forged = it
            c.cityForged(it)
        }
        if (view.error == null) when (order) {
            is CityOrder.Fuse -> Jewel.of(order.kind)?.let(c::cityFused)
            is CityOrder.Lure -> c.cityLured(bait)
            else -> Unit
        }
        // Later orders are still on their way: their answer brings the newest city.
        if (pending.isNotEmpty()) return
        val first = city == null
        // Normally the player ends a raid; the server's keeper can do it as well.
        val stopped = order !is CityOrder.EndRaid && raid != null && shown.raid?.id != city?.raid?.id
        if (order is CityOrder.EndRaid || stopped) {
            raid = null
            waiting = false
            if (view.error == null && !stopped) report = shown.report
        }
        // A siege ends when the server has checked it, or when its time ran out there.
        val fight = siegeId
        val besieger = siege != null && watch == null && shown.siege?.id != siegeId
        if (besieger) {
            val fought = shown.log.firstOrNull { it.id == siegeId && it.attack }
            dropSiege()
            waiting = false
            // The last blow: the spoils tell it all.
            siegeReport = fought?.takeIf { !it.won || !Bosses.isBoss(it.ref) }
        }
        city = shown
        incoming = view.incoming
        if (view.assault != null && assault == null) c.cityStormed(view.assault!!)
        assault = view.assault
        val new = view.incoming.filter { it.arriveMs !in warned }
        if (new.isNotEmpty()) c.armyApproaches(new.first(), view.nowMs)
        warned = view.incoming.mapTo(HashSet()) { it.arriveMs }
        if (order is CityOrder.March && view.error == null) shown.march?.let(c::armyLeft)
        if (order is CityOrder.March || order is CityOrder.Recall || order is CityOrder.Lure || order == null) readMap()
        items = view.items
        offers = view.offers
        val rival = view.launch
        if (rival != null && rival.name != launch?.name) c.cityLaunchNear(rival, view.nowMs)
        launch = rival
        val old = city0
        if (!first && old != null && shown.fest.prizes.size > (if (old.week == shown.fest.week) old.prizes.size else 0)) c.cityPrize(shown.fest.prizes.last(), shown.event)
        city0 = shown.fest
        val trade = view.trade
        if (!first && trade != null && trade != lastTrade) c.cityTraded(trade, order != null)
        lastTrade = trade
        nowMs = view.nowMs
        when {
            first -> c.enterCity(shown)
            besieger -> c.citySiegeClosed(shown, shown.log.firstOrNull { it.id == fight && it.attack })
            order is CityOrder.EndRaid -> c.cityRaidClosed(shown, fought = true)
            stopped -> c.cityRaidClosed(shown, fought = false)
            raid == null && siege == null -> c.showCity(shown, announce = true)
        }
        // Our own raid order, or a raid left open when the app was closed: it starts from the beginning.
        if (shown.raid != null && raid == null) {
            val battle = CityBattle(shown)
            raid = battle
            report = null
            c.cityRaidOpened(battle, resumed = order !is CityOrder.StartRaid)
        }
        val open = shown.siege
        if (open != null && siege == null) {
            // Soldiers who marched before the app was closed have lost their leader: the siege is given up.
            if (open.begun) send(CityOrder.EndSiege(open.id, emptyList(), 0)) else {
                val battle = SiegeBattle(open.fort, open.army)
                siegeId = open.id
                siegeName = open.name
                gate = 0
                siege = battle
                siegeReport = null
                report = null
                c.citySiegeOpened(open)
            }
        }
        val world = worldId
        if (world != null) {
            val fallen = shown.log.filter { it.attack && it.won && Bosses.isBoss(it.ref) }
            val known = c.spoilsSeen(world)
            fallen.firstOrNull { it.id !in known }?.let {
                // The first report of this fight is out of date.
                if (siegeReport?.id == it.id) siegeReport = null
                spoils = it
                c.beastFell()
                c.markSpoilsSeen(world, fallen.mapTo(HashSet()) { e -> e.id })
            }
            val seen = c.assaultsSeen(world)
            val new = shown.log.filter { !it.attack && it.ms > seen }
            if (new.isNotEmpty()) {
                assaults = (new + assaults).distinctBy { it.id }
                c.markAssaultsSeen(world, new.maxOf { it.ms })
            }
        }
    }

    private fun dropSiege() {
        siege = null
        siegeId = null
        watch = null
        watchOver = false
        watchWanted = null
        toldMoves = 0
    }

    /** Called a few times a second: income grows and finished buildings appear without asking the server. */
    fun update() {
        val elapsed = SystemClock.elapsedRealtime()
        if (retryAt in 1..elapsed && session.online) {
            retryAt = 0L
            onOnline()
        }
        if (clockOffset != 0L) nowMs = elapsed + clockOffset
        talk.update()
        val before = city ?: return
        if (raid != null) return
        if (watch != null) return lookOn(elapsed)
        if (siege != null) {
            tellLive(elapsed)
            val since = before.siege?.startMs ?: nowMs
            if (!waiting && nowMs > since + SiegeRules.LIMIT_MS - 5_000) endSiege()
            return
        }
        val after = CityRules.at(before, nowMs)
        city = after
        val home = before.march != null && after.march == null
        if (after.jobs != before.jobs || after.work != before.work || home) c.showCity(after, announce = true)
        val march = after.march
        if (home) c.armyHome() else if (march != null && march.arrived(nowMs) && arrivalTold != march.id) {
            arrivalTold = march.id
            c.armyArrived(march)
        }
        if (incoming.any { nowMs > it.arriveMs + MarchRules.WAIT_MS }) incoming = incoming.filter { nowMs <= it.arriveMs + MarchRules.WAIT_MS }
        if (c.hud.screen == Screen.WORLD && elapsed - mapAskedMs > 4_000) readMap()
    }

    // ------------------------------------------------------------ watching, and being watched

    /** Tells the server how the siege of this player goes, for everybody who watches. */
    private fun tellLive(elapsed: Long) {
        val battle = siege?.takeIf { it.started } ?: return
        val id = siegeId ?: return
        if (waiting || !session.online || elapsed - toldMs < 1_000 || city?.rules?.watching != true) return
        toldMs = elapsed
        session.sendCity(SiegeLive(worldId ?: return, id, toldMoves, battle.moves.drop(toldMoves), battle.game.tick))
        toldMoves = battle.moves.size
    }

    /** Asks for the fight at [ref], "" = at this city. */
    fun askToWatch(ref: String): Boolean {
        val world = worldId ?: return false
        if (!calm || waiting || !session.online) return false
        watchWanted = ref
        session.sendCity(WatchRead(world, ref))
        return true
    }

    private fun lookOn(elapsed: Long) {
        val w = watch ?: return
        if (w.closed || !session.online || elapsed - watchAskedMs < 1_000) return
        watchAskedMs = elapsed
        session.sendCity(WatchRead(worldId ?: return, w.ref, w.siegeId, w.have))
    }

    fun onWatch(view: WatchView) {
        if (over || view.worldId != worldId) return
        val w = watch
        if (w != null) {
            // A server that has forgotten the siege will not tell any more about it.
            w.take(if (view.error == null) view else view.copy(from = w.have, over = true))
            return
        }
        if (watchWanted == null || view.ref != watchWanted) return
        watchWanted = null
        val fort = view.fort
        val army = view.army
        if (view.error != null || fort == null || army == null || !calm) return c.watchRefused(view.error ?: "This fight is over")
        val seen = WatchedSiege(view, fort, army)
        watch = seen
        watchOver = false
        siege = seen.battle
        siegeName = seen.name
        c.watchOpened(seen, fort)
    }

    internal fun watchFinished() {
        watchOver = true
    }

    /** Back to the own city. */
    internal fun endWatch(): CityState? {
        if (watch == null) return null
        dropSiege()
        return city
    }

    // ------------------------------------------------------------ the map

    /** Shows [province] on the map; -1 = the one with this city. */
    fun showProvince(province: Int) {
        mapWanted = province
        mapAskedMs = 0L
        readMap(always = true)
    }

    private fun readMap(always: Boolean = false) {
        val world = worldId ?: return
        if (!session.online || (!always && c.hud.screen != Screen.WORLD)) return
        mapAskedMs = SystemClock.elapsedRealtime()
        session.sendCity(MapRead(world, mapWanted))
    }

    fun onMap(view: MapView) {
        if (over || view.worldId != worldId || (mapWanted >= 0 && view.province != mapWanted)) return
        // Without a seed the server had nothing to show.
        if (view.seed == 0L) return c.releaseCurtain()
        val moved = land?.seed != view.seed
        if (moved) land = Province(view.seed)
        map = view
        c.mapShown(moved)
    }

    /** Cell of this city on the map, or null while another province is shown. */
    val homeCell: Pair<Int, Int>?
        get() = map?.cities?.firstOrNull { it.me }?.let { land?.plots?.getOrNull(it.plot) }?.let { it % com.marian1x.agesofsiege.core.World.W to it / com.marian1x.agesofsiege.core.World.W }

    /** The whole army leaves for [ref]: a city, a camp or a ruin. */
    fun sendArmy(ref: String, revenge: Boolean): CommandResult {
        val now = city ?: return CommandResult.Rejected("The city isn't here yet")
        busy()?.let { return CommandResult.Rejected(it) }
        if (now.march != null) return CommandResult.Rejected("Your army is already on the road")
        if (pending.isNotEmpty()) return CommandResult.Rejected("One moment, please")
        waiting = true
        send(CityOrder.March(newId(), ref, revenge))
        return CommandResult.Ok
    }

    fun recall(): CommandResult =
        order(CityOrder.Recall(city?.march?.id ?: return CommandResult.Rejected("The army is at home")))

    /** An order for the calm city: checked and shown at once, confirmed by the server a moment later. */
    fun order(order: CityOrder): CommandResult {
        val now = city ?: return CommandResult.Rejected("The city isn't here yet")
        busy()?.let { return CommandResult.Rejected(it) }
        val outcome = CityRules.order(CityRules.at(now, SystemClock.elapsedRealtime() + clockOffset), order)
        outcome.error?.let { return CommandResult.Rejected(it) }
        if (order is CityOrder.StartRaid) waiting = true else {
            city = outcome.city
            c.showCity(outcome.city, announce = true)
        }
        send(order)
        return CommandResult.Ok
    }

    /** Why no order can be given at the moment, or null. */
    private fun busy(): String? = when {
        !session.online -> "No connection to the online world"
        watch != null -> "You are watching a fight"
        raid != null || siege != null || waiting -> "Finish the battle first"
        locked -> message.ifBlank { "$worldName is being looked after. Please come back a little later." }
        pending.size >= 40 || forging -> "One moment, please"
        else -> null
    }

    /**
     * An order about jewels, artifacts or skins. Only the server knows how a try with a jewel ends, so that is
     * shown when its answer comes; everything else is shown at once.
     */
    fun itemOrder(order: CityOrder): CommandResult {
        val now = city ?: return CommandResult.Rejected("The city isn't here yet")
        busy()?.let { return CommandResult.Rejected(it) }
        val ms = SystemClock.elapsedRealtime() + clockOffset
        val outcome = ItemRules.order(CityRules.at(now, ms), items, order, ms, { 0L }, { 1.0 })
        outcome.error?.let { return CommandResult.Rejected(it) }
        if (order is CityOrder.Lure) bait = items.firstOrNull { it.id == order.itemId }?.let { Jewel.of(it.kind) }
        if (order is CityOrder.Forge || order is CityOrder.GetSkin || order is CityOrder.Fuse || order is CityOrder.Lure) forging = true else {
            city = outcome.city
            items = outcome.items
            c.showCity(outcome.city, announce = false)
        }
        send(order)
        return CommandResult.Ok
    }

    /** An order for the market. Its price is checked here, everything else by the server. */
    fun marketOrder(order: CityOrder): CommandResult {
        val now = city ?: return CommandResult.Rejected("The city isn't here yet")
        busy()?.let { return CommandResult.Rejected(it) }
        MarketRules.closed(now, nowMs)?.let { if (order !is CityOrder.MarketClose && order !is CityOrder.MarketUnbid) return CommandResult.Rejected(it) }
        if (order is CityOrder.MarketBid && order.coins == 0L && order.items.isEmpty()) return CommandResult.Rejected("Offer coins or an item")
        forging = true
        send(order)
        return CommandResult.Ok
    }

    fun refreshMarket() {
        val world = worldId ?: return
        if (session.online) session.sendCity(MarketRead(world))
    }

    fun onMarket(view: MarketView) {
        if (view.worldId == worldId) market = view
    }

    fun refreshSeason() {
        val world = worldId ?: return
        if (session.online) session.sendCity(SeasonRead(world))
    }

    fun onSeason(view: SeasonView) {
        if (view.worldId == worldId) season = view
    }

    /** What still lies on the battlefield. */
    val finds: List<Item> get() = if (calm) items.filter { it.place == ItemPlace.GROUND } else emptyList()

    fun dismissForged() {
        forged = null
    }

    fun startRaid(hunt: Boolean = false): CommandResult = order(CityOrder.StartRaid(newId(), hunt))

    /** Translates a tap on the shown base ([Command]) into an order for the city. */
    fun act(cmd: Command): CommandResult {
        raid?.let { return if (waiting) CommandResult.Rejected("The raid is over") else it.act(cmd) }
        if (siege != null) return CommandResult.Rejected("This is not your city")
        fun at(structureId: Int, make: (Int, Int) -> CityOrder): CommandResult {
            val s = c.game.structures[structureId] ?: return CommandResult.Rejected("Nothing stands here")
            return order(make(s.x, s.y))
        }
        return when (cmd) {
            is Command.Place -> order(CityOrder.Build(cmd.defId, cmd.x, cmd.y))
            is Command.Upgrade -> at(cmd.structureId, CityOrder::Upgrade)
            is Command.Sell -> at(cmd.structureId, CityOrder::Sell)
            is Command.Specialize -> at(cmd.structureId) { x, y -> CityOrder.Specialize(x, y, cmd.specialization) }
            is Command.SetPriority -> at(cmd.structureId) { x, y -> CityOrder.Priority(x, y, cmd.priority) }
            is Command.Recruit -> order(CityOrder.Recruit(cmd.unitId))
            else -> CommandResult.Rejected("Not in the city")
        }
    }

    /** The raid is decided, or the player gives up: the server fights it again and tells the result. */
    fun endRaid(retreat: Boolean = false) {
        val battle = raid ?: return
        val id = city?.raid?.id ?: return
        if (waiting) return
        waiting = true
        send(CityOrder.EndRaid(id, battle.commands.toList(), retreat))
    }

    fun dismissReport() {
        report = null
    }

    // ------------------------------------------------------------ sieges of other cities

    fun refreshTargets() {
        targets = null
        val world = worldId ?: return
        if (session.online) session.sendCity(TargetsRead(world))
    }

    fun onTargets(list: TargetsList) {
        if (list.worldId == worldId) targets = list
    }

    /** The army has arrived: asks the server for a look at the place. Nothing counts before the first soldier marches. */
    fun openSiege(): CommandResult {
        val army = city?.march
        if (city == null || !session.online) return CommandResult.Rejected("No connection to the online world")
        if (army == null || !army.arrived(nowMs)) return CommandResult.Rejected("Your army isn't there yet")
        if (!calm || waiting || pending.isNotEmpty()) return CommandResult.Rejected("One moment, please")
        if (locked) return CommandResult.Rejected(message.ifBlank { "$worldName is being looked after. Please come back a little later." })
        waiting = true
        send(CityOrder.OpenSiege(newId(), army.ref, army.revenge))
        return CommandResult.Ok
    }

    /** Sends up to [count] soldiers of one kind through the chosen gate. */
    fun march(unitId: String, count: Int): CommandResult {
        val battle = siege ?: return CommandResult.Rejected("There is no siege")
        if (waiting || watch != null) return CommandResult.Rejected("The siege is over")
        val first = !battle.started
        var sent = 0
        var refused: CommandResult = CommandResult.Rejected("Nobody of them is left")
        while (sent < count) {
            val r = battle.act(SiegeAction.March(unitId, gate))
            if (r !is CommandResult.Ok) {
                refused = r
                break
            }
            sent++
        }
        if (sent == 0) return refused
        if (first) siegeId?.let { send(CityOrder.BeginSiege(it)) }
        return CommandResult.Ok
    }

    fun smoke(x: Float, y: Float): CommandResult =
        if (waiting || watch != null) CommandResult.Rejected("The siege is over") else siege?.act(SiegeAction.Smoke(x, y)) ?: CommandResult.Rejected("There is no siege")

    /** Knights join the siege, see [com.marian1x.agesofsiege.core.Charm.CALL]. */
    fun callKnights(): CommandResult =
        if (waiting || watch != null) CommandResult.Rejected("The siege is over") else siege?.act(SiegeAction.Call) ?: CommandResult.Rejected("There is no siege")

    /** The siege is decided, or the player leaves: the server fights it again and tells the result. */
    fun endSiege() {
        val battle = siege ?: return
        val id = siegeId ?: return
        if (waiting || watch != null) return
        waiting = true
        send(CityOrder.EndSiege(id, battle.moves.toList(), battle.game.tick))
    }

    fun dismissSiegeReport() {
        siegeReport = null
    }

    fun dismissSpoils() {
        spoils = null
    }

    fun dismissAssaults() {
        assaults = emptyList()
    }

    private fun send(order: CityOrder) {
        val id = newId()
        pending[id] = order
        if (session.online) session.sendCity(CityDo(id, order, worldId ?: return))
    }

    private fun newId() = UUID.randomUUID().toString()
}
