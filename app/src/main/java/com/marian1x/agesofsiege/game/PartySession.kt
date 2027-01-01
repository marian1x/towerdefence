package com.marian1x.agesofsiege.game

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.BuildConfig
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.Banned
import com.marian1x.agesofsiege.core.BattleCmd
import com.marian1x.agesofsiege.core.BattleEnd
import com.marian1x.agesofsiege.core.BattleHash
import com.marian1x.agesofsiege.core.BattleLog
import com.marian1x.agesofsiege.core.BattleReject
import com.marian1x.agesofsiege.core.BattleStart
import com.marian1x.agesofsiege.core.ChatDone
import com.marian1x.agesofsiege.core.ChatGone
import com.marian1x.agesofsiege.core.ChatNew
import com.marian1x.agesofsiege.core.ChatView
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameInfo
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.MarketView
import com.marian1x.agesofsiege.core.SeasonView
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.NoticeRead
import com.marian1x.agesofsiege.core.Notices
import com.marian1x.agesofsiege.core.PartyCreate
import com.marian1x.agesofsiege.core.PartyInfo
import com.marian1x.agesofsiege.core.PartyJoin
import com.marian1x.agesofsiege.core.PartyLeave
import com.marian1x.agesofsiege.core.PartyLevel
import com.marian1x.agesofsiege.core.PartyStart
import com.marian1x.agesofsiege.core.PartyState
import com.marian1x.agesofsiege.core.PlayerCard
import com.marian1x.agesofsiege.core.RealmFormat
import com.marian1x.agesofsiege.core.RealmStart
import com.marian1x.agesofsiege.core.TargetsList
import com.marian1x.agesofsiege.core.WorldsList
import com.marian1x.agesofsiege.net.Connection
import com.marian1x.agesofsiege.net.GameServerAccess

/**
 * This phone's link to the game server on the Pi: a party of up to 4 friends and their co-op battles.
 * Reconnects by itself; the server keeps the party (and a running battle) while a phone is away.
 */
class PartySession(private val c: GameController, private val context: Context, private val name: String) {
    enum class State { CONNECTING, ONLINE, OFFLINE, CLOSED }

    var state by mutableStateOf(State.CONNECTING)
        private set
    var status by mutableStateOf("Connecting to the game server…")
        private set
    var party by mutableStateOf<PartyInfo?>(null)
        private set

    var realmSupported by mutableStateOf(false)
        private set

    /** Version of the online city rules the server plays by (0 = it has no online world). */
    var cityRules = 0
        private set

    /** The server's keeper shut this player out; the app stops calling. The reason is in [status]. */
    var banned = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private var link: Connection? = null
    private var pendingJoin: String? = null
    private var leaving = false
    private var pingTimer = 0f
    private var retryDelay = 1500L

    val online get() = state == State.ONLINE
    val mySlot get() = party?.yourSlot ?: 0
    val isHost get() = party?.let { it.hostSlot == it.yourSlot } == true

    init {
        connect()
    }

    private fun connect() {
        if (state == State.CLOSED || banned) return
        state = State.CONNECTING
        GameServerAccess.connect { result ->
            if (state == State.CLOSED) {
                result.getOrNull()?.let { runCatching { it.close() } }
                return@connect
            }
            result.onSuccess { socket ->
                val conn = Connection(socket, ::onMessage, ::onClosed)
                link = conn
                conn.start()
                val p = c.profile
                conn.send(
                    GameHello(
                        name, GameServerAccess.token(context), partyCode = party?.code ?: pendingJoin, realmSupported = true,
                        card = PlayerCard(BuildConfig.VERSION_CODE, p.commanderRank, p.totalStars, p.battlesWon),
                    ),
                )
                pendingJoin = null
            }.onFailure {
                state = State.OFFLINE
                status = it.message ?: "Couldn't reach the game server."
                scheduleRetry()
            }
        }
    }

    private fun scheduleRetry() {
        if (state == State.CLOSED) return
        main.postDelayed({ if (state == State.OFFLINE) connect() }, retryDelay)
        retryDelay = (retryDelay * 2).coerceAtMost(15_000L)
    }

    private fun onClosed(conn: Connection, reason: String) {
        if (conn !== link || state == State.CLOSED) return
        link = null
        state = State.OFFLINE
        status = "Connection lost – reconnecting…"
        c.mp?.updateRealmPresence(this)
        scheduleRetry()
    }

    private fun onMessage(conn: Connection, msg: NetMsg) {
        if (conn !== link || state == State.CLOSED) return
        when (msg) {
            is GameWelcome -> {
                state = State.ONLINE
                status = "Connected"
                realmSupported = msg.realmSupported
                cityRules = msg.cityRules
                retryDelay = 1500L
                if (leaving) conn.send(PartyLeave)
                c.city?.onOnline()
            }
            is CityView -> c.city?.onView(msg)
            is WorldsList -> c.city?.onWorlds(msg)
            is TargetsList -> c.city?.onTargets(msg)
            is com.marian1x.agesofsiege.core.MapView -> c.city?.onMap(msg)
            is com.marian1x.agesofsiege.core.WatchView -> c.city?.onWatch(msg)
            is MarketView -> c.city?.onMarket(msg)
            is SeasonView -> c.city?.onSeason(msg)
            is AllianceView -> c.city?.talk?.onAlliances(msg)
            is ChatView -> c.city?.talk?.onView(msg)
            is ChatNew -> c.city?.talk?.onNew(msg)
            is ChatGone -> c.city?.talk?.onGone(msg.worldId, msg.id)
            is ChatDone -> c.city?.talk?.onDone(msg)
            is Notices -> c.lettersArrived(msg.list)
            is Banned -> onBanned(conn, msg)
            is PartyState -> {
                if (c.city != null) {
                    // Visiting the online city: a party from earlier would pull this phone into its battle.
                    if (msg.party != null) conn.send(PartyLeave) else leaving = false
                    return
                }
                if (leaving && msg.party != null) return
                leaving = false
                val before = party
                party = msg.party
                c.mp?.updateRealmPresence(this)
                if (msg.party == null && before?.realmFormat != null) {
                    c.mp?.onServerRealmMessage(this, NetMsg.Bye("The Realm match is no longer available."))
                }
                if (msg.party == null && before != null && c.battle?.coop != null) c.onCoopPartyGone()
            }
            is GameInfo -> {
                status = msg.text
                c.partyMessage(msg.text, msg.error)
            }
            is RealmStart -> if (!leaving && c.city == null) c.beginServerRealm(this, msg)
            is NetMsg.Snapshot, is NetMsg.Delivery, is NetMsg.Ack, is NetMsg.Bye ->
                c.mp?.onServerRealmMessage(this, msg)
            is BattleStart -> if (!leaving && c.city == null) c.beginCoopBattle(this, msg)
            is NetMsg.Turn -> c.onCoopTurn(msg)
            is BattleLog -> c.onCoopLog(msg)
            is BattleReject -> c.partyMessage(msg.reason, true)
            is BattleEnd -> c.onCoopEnd(msg)
            else -> Unit
        }
    }

    private fun onBanned(conn: Connection, msg: Banned) {
        banned = true
        link = null
        conn.close("banned")
        state = State.OFFLINE
        val hours = (msg.untilMs - msg.nowMs + 3_599_999L) / 3_600_000L
        val end = when {
            msg.untilMs == 0L -> "any more"
            hours <= 1L -> "for another hour"
            hours < 48L -> "for another $hours hours"
            else -> "for another ${(hours + 23) / 24} days"
        }
        status = "You can't play online $end. Reason: ${msg.reason}"
        c.mp?.onServerRealmMessage(this, NetMsg.Bye(status))
        party = null
        if (c.battle?.coop != null) c.onCoopPartyGone()
        c.city?.onGone(status)
    }

    fun tick(dt: Float) {
        val conn = link ?: return
        pingTimer -= dt
        if (pingTimer <= 0f) {
            pingTimer = 2f
            conn.send(NetMsg.Ping)
        }
        if (SystemClock.elapsedRealtime() - conn.lastHeard > 20_000) conn.close("Server timed out")
    }

    private fun send(msg: NetMsg): Boolean {
        val conn = link
        if (conn == null || !online) {
            c.partyMessage("Not connected to the game server", true)
            return false
        }
        conn.send(msg)
        return true
    }

    internal fun letterRead(id: Long) {
        if (online) link?.send(NoticeRead(id))
    }

    internal fun sendCity(msg: NetMsg) {
        if (online) link?.send(msg)
    }

    fun create(levelId: String, format: RealmFormat? = null) = send(PartyCreate(levelId, format))

    internal fun sendRealm(msg: NetMsg) {
        if (online) link?.send(msg)
    }

    fun join(code: String) {
        val clean = code.trim().uppercase()
        if (online) send(PartyJoin(clean)) else pendingJoin = clean
    }

    fun setLevel(levelId: String) = send(PartyLevel(levelId))
    fun start() = send(PartyStart)
    fun command(cmd: Command) = send(BattleCmd(cmd))
    fun hash(turn: Int, value: Long) {
        link?.send(BattleHash(turn, value))
    }

    /** Asks the server to replay the battle to us (after a gap in the turns). */
    fun resync() {
        link?.close("resync")
    }

    fun leaveParty() {
        if (party != null) {
            leaving = true
            if (online) link?.send(PartyLeave)
        }
        pendingJoin = null
        party = null
    }

    fun close() {
        if (state == State.CLOSED) return
        leaveParty()
        state = State.CLOSED
        val conn = link
        link = null
        main.postDelayed({ conn?.close("bye") }, 300)
    }
}
