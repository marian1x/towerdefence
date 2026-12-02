package com.marian1x.agesofsiege.game

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.BattleCmd
import com.marian1x.agesofsiege.core.BattleEnd
import com.marian1x.agesofsiege.core.BattleHash
import com.marian1x.agesofsiege.core.BattleLog
import com.marian1x.agesofsiege.core.BattleReject
import com.marian1x.agesofsiege.core.BattleStart
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameInfo
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.PartyCreate
import com.marian1x.agesofsiege.core.PartyInfo
import com.marian1x.agesofsiege.core.PartyJoin
import com.marian1x.agesofsiege.core.PartyLeave
import com.marian1x.agesofsiege.core.PartyLevel
import com.marian1x.agesofsiege.core.PartyStart
import com.marian1x.agesofsiege.core.PartyState
import com.marian1x.agesofsiege.core.RealmFormat
import com.marian1x.agesofsiege.core.RealmStart
import com.marian1x.agesofsiege.core.SeasonCity
import com.marian1x.agesofsiege.core.SeasonRead
import com.marian1x.agesofsiege.core.SeasonUnavailable
import com.marian1x.agesofsiege.core.SeasonUpgrade
import com.marian1x.agesofsiege.net.Connection
import com.marian1x.agesofsiege.net.GameServerAccess
import java.util.UUID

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

    var seasonAlpha by mutableStateOf(false)
        private set
    var seasonCity by mutableStateOf<SeasonCity?>(null)
        private set
    var seasonIssue by mutableStateOf<String?>(null)
        private set
    private var pendingSeasonUpgrade by mutableStateOf<SeasonUpgrade?>(null)
    val seasonUpgradePending get() = pendingSeasonUpgrade != null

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
        if (state == State.CLOSED) return
        state = State.CONNECTING
        GameServerAccess.connect(context) { result ->
            if (state == State.CLOSED) {
                result.getOrNull()?.let { runCatching { it.close() } }
                return@connect
            }
            result.onSuccess { socket ->
                val conn = Connection(socket, ::onMessage, ::onClosed)
                link = conn
                conn.start()
                conn.send(GameHello(name, GameServerAccess.token(context), partyCode = party?.code ?: pendingJoin, realmSupported = true))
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
                seasonAlpha = msg.seasonAlpha
                if (seasonAlpha) {
                    pendingSeasonUpgrade?.let(conn::send)
                } else {
                    pendingSeasonUpgrade = null
                    seasonCity = null
                }
                retryDelay = 1500L
                if (leaving) conn.send(PartyLeave)
            }
            is SeasonCity -> {
                seasonCity = msg
                seasonIssue = msg.error
                if (msg.requestId == pendingSeasonUpgrade?.requestId) pendingSeasonUpgrade = null
            }
            is SeasonUnavailable -> {
                seasonIssue = msg.reason
                if (msg.requestId == pendingSeasonUpgrade?.requestId) pendingSeasonUpgrade = null
            }
            is PartyState -> {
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
            is RealmStart -> if (!leaving) c.beginServerRealm(this, msg)
            is NetMsg.Snapshot, is NetMsg.Delivery, is NetMsg.Ack, is NetMsg.Bye ->
                c.mp?.onServerRealmMessage(this, msg)
            is BattleStart -> if (!leaving) c.beginCoopBattle(this, msg)
            is NetMsg.Turn -> c.onCoopTurn(msg)
            is BattleLog -> c.onCoopLog(msg)
            is BattleReject -> c.partyMessage(msg.reason, true)
            is BattleEnd -> c.onCoopEnd(msg)
            else -> Unit
        }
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

    fun refreshSeason() {
        if (seasonAlpha && online) link?.send(SeasonRead)
    }

    fun upgradeSeasonWorkshop() {
        val city = seasonCity ?: return
        val conn = link ?: return
        if (!online || !seasonAlpha || pendingSeasonUpgrade != null) return
        val request = SeasonUpgrade(city.seasonId, city.level, UUID.randomUUID().toString())
        pendingSeasonUpgrade = request
        seasonIssue = null
        conn.send(request)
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
