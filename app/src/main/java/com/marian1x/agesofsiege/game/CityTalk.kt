package com.marian1x.agesofsiege.game

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.AllianceDo
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.AllianceRank
import com.marian1x.agesofsiege.core.AllianceRead
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.ChatBlock
import com.marian1x.agesofsiege.core.ChatDone
import com.marian1x.agesofsiege.core.ChatLine
import com.marian1x.agesofsiege.core.ChatName
import com.marian1x.agesofsiege.core.ChatNew
import com.marian1x.agesofsiege.core.ChatRead
import com.marian1x.agesofsiege.core.ChatReport
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.ChatSay
import com.marian1x.agesofsiege.core.ChatView
import com.marian1x.agesofsiege.core.ChatVoice
import com.marian1x.agesofsiege.core.CityView
import java.util.UUID

/** What a player wants to report: a line of the chat, or with [id] 0 the name of a ruler or an alliance. */
class Complaint(val id: Long, val ref: String, val name: String, val text: String)

/** The chat and the alliances of the online world that is being visited. Belongs to [CityPlay]. */
class CityTalk(private val c: GameController, context: Context, private val session: PartySession, private val world: () -> String?) {
    private val store = context.getSharedPreferences("chat", Context.MODE_PRIVATE)

    /** Everything this player can read, oldest first. */
    val lines = mutableStateListOf<ChatLine>()
    /** What others call this player here. */
    var me by mutableStateOf("")
        private set
    var blocked by mutableStateOf<List<ChatName>>(emptyList())
        private set
    /** Why this player can't write, or null. */
    var closed by mutableStateOf<String?>(null)
        private set
    /** The server has shown the chat. */
    var known by mutableStateOf(false)
        private set
    /** The player has promised to be kind, once for all worlds. */
    var agreed by mutableStateOf(store.getBoolean("agreed", false))
        private set

    var room by mutableStateOf(ChatRoom.WORLD)
        private set
    /** The other one of the private talk that is open. */
    var partner by mutableStateOf<ChatName?>(null)
        private set
    var draft by mutableStateOf("")
    /** Why the last line was refused. */
    var error by mutableStateOf<String?>(null)
        private set
    var sending by mutableStateOf(false)
        private set
    var complaint by mutableStateOf<Complaint?>(null)

    /** The own alliance as the city knows it, "" = none. */
    var alliance by mutableStateOf("")
        private set
    var tag by mutableStateOf("")
        private set
    /** Invitations, or rulers who would like to join. */
    var calls by mutableStateOf(0)
        private set
    /** The alliances of this world, or null until the server has told. */
    var view by mutableStateOf<AllianceView?>(null)
        private set
    /** An order about the alliance is on its way. */
    var busy by mutableStateOf(false)
        private set

    private var asked = false
    /** This ruler has just joined an alliance: what was said there before is not news for them. */
    private var joined = false
    private var sent: String? = null
    private var sentText = ""
    private var waitingSince = 0L
    /** Number of the newest line that was read in each room. */
    private val read = mutableStateMapOf<String, Long>()

    val officer: Boolean get() = view?.mine != null && view!!.rank >= AllianceRank.OFFICER

    fun clear() {
        lines.clear()
        read.clear()
        me = ""
        blocked = emptyList()
        closed = null
        known = false
        room = ChatRoom.WORLD
        partner = null
        draft = ""
        error = null
        complaint = null
        alliance = ""
        tag = ""
        calls = 0
        view = null
        asked = false
        joined = false
        unlock()
    }

    private fun unlock() {
        sending = false
        busy = false
        sent = null
    }

    /** The connection is new: the server doesn't know yet that this phone listens. */
    fun onOnline() {
        asked = false
        unlock()
    }

    /** Called a few times a second: an answer that was lost doesn't lock the buttons for ever. */
    fun update() {
        if ((sending || busy) && SystemClock.elapsedRealtime() - waitingSince > 8_000) unlock()
    }

    fun onCity(v: CityView, first: Boolean) {
        val other = v.alliance != alliance || v.tag != tag
        if (!first && v.calls > calls) c.talkNews(if (v.tag.isEmpty()) "An alliance has invited you!" else "Somebody wants to join ${v.alliance}", 0xFF9FD8FF)
        val news = other || v.calls != calls
        if (!first && v.tag.isNotEmpty() && tag.isEmpty()) joined = true
        alliance = v.alliance
        tag = v.tag
        calls = v.calls
        if (other && room == ChatRoom.ALLIANCE && tag.isEmpty()) room = ChatRoom.WORLD
        if (!asked || other) {
            asked = true
            session.sendCity(ChatRead(v.worldId))
        }
        // The rank decides who may invite from the map, so an own alliance is always known.
        if (news && (tag.isNotEmpty() || view != null)) refreshAlliance()
    }

    // ------------------------------------------------------------ the chat

    fun onView(v: ChatView) {
        if (v.worldId != world()) return
        lines.clear()
        lines += v.lines
        me = v.me
        blocked = v.blocked
        closed = v.closed
        known = true
        if (joined) lines.lastOrNull { it.room == ChatRoom.ALLIANCE }?.let { seen(key(ChatRoom.ALLIANCE, ""), it.id) }
        joined = false
    }

    fun onNew(msg: ChatNew) {
        val l = msg.line
        if (msg.worldId != world() || lines.any { it.id == l.id }) return
        lines += l
        if (lines.size > 400) lines.removeAt(0)
        // Somebody came, left or has a new rank, maybe this player.
        if (l.room == ChatRoom.ALLIANCE && l.voice == ChatVoice.NEWS) refreshAlliance()
        if (l.ref == me || reading(l)) return
        when {
            l.voice == ChatVoice.KEEPER -> c.talkNews(l.text, 0xFFFFD34D)
            l.voice == ChatVoice.NEWS && l.room == ChatRoom.WORLD -> c.talkNews(l.text, 0xFFFFB070)
            l.room == ChatRoom.PRIVATE -> c.talkNews("${l.name}: ${short(l.text)}", 0xFFF0ABFC)
            l.room == ChatRoom.ALLIANCE && l.voice == ChatVoice.NEWS -> c.talkNews(l.text, 0xFF7CFC9A)
            l.room == ChatRoom.ALLIANCE -> c.talkNews("[$tag] ${l.name}: ${short(l.text)}", 0xFF7CFC9A)
            else -> Unit
        }
    }

    private fun short(text: String) = if (text.length > 60) text.take(58) + "…" else text

    fun onGone(worldId: String, id: Long) {
        if (worldId == world()) lines.removeAll { it.id == id }
    }

    fun onDone(msg: ChatDone) {
        if (msg.worldId != world()) return
        if (msg.requestId.isEmpty()) {
            // The answer to a report.
            msg.error?.let { c.cityRefused(it) } ?: msg.note?.let { c.talkNews(it, 0xFF7CFC9A) }
            return
        }
        if (msg.requestId != sent) return
        sending = false
        sent = null
        error = msg.error
        if (msg.error == null && draft.trim() == sentText) draft = ""
    }

    private fun reading(l: ChatLine) = c.hud.overlay == Overlay.CITY_CHAT && l in shown()

    /** The lines of the open room. */
    fun shown(): List<ChatLine> = lines.filter { it.room == room && (room != ChatRoom.PRIVATE || it.with == partner?.ref) }

    /** Everybody this player has written with, the latest first. */
    fun partners(): List<ChatName> = lines.filter { it.room == ChatRoom.PRIVATE }.asReversed().distinctBy { it.with }.map { ChatName(it.with, it.withName) }

    private fun key(room: ChatRoom, with: String) = "${world()}-$room-${if (room == ChatRoom.PRIVATE) with else ""}"
    private fun seen(key: String) = read[key] ?: store.getLong(key, 0L)

    fun unread(of: ChatRoom, with: String? = null): Int =
        lines.count { it.room == of && it.voice == ChatVoice.PLAYER && it.ref != me && (with == null || it.with == with) && it.id > seen(key(of, it.with)) }

    /** What deserves a red number: words for this player or for the alliance, not the talk of the whole world. */
    val unreadForMe: Int get() = unread(ChatRoom.PRIVATE) + unread(ChatRoom.ALLIANCE)

    /** The open room is on the screen: everything in it has been read. */
    fun markRead() {
        if (room == ChatRoom.PRIVATE && partner == null) return
        val last = shown().maxOfOrNull { it.id } ?: return
        seen(key(room, partner?.ref.orEmpty()), last)
    }

    private fun seen(key: String, last: Long) {
        if (last <= seen(key)) return
        read[key] = last
        store.edit().putLong(key, last).apply()
    }

    fun agree() {
        agreed = true
        store.edit().putBoolean("agreed", true).apply()
    }

    fun show(room: ChatRoom, with: ChatName? = null) {
        if (this.room != room || partner?.ref != with?.ref) {
            draft = ""
            error = null
        }
        this.room = room
        partner = with
    }

    fun say() {
        val id = world() ?: return
        val text = draft.trim()
        if (text.isEmpty() || sending || (room == ChatRoom.PRIVATE && partner == null)) return
        if (!session.online) {
            error = "No connection to the online world"
            return
        }
        error = null
        sentText = text
        sending = true
        waitingSince = SystemClock.elapsedRealtime()
        session.sendCity(ChatSay(id, room, text, partner?.ref.orEmpty().takeIf { room == ChatRoom.PRIVATE }.orEmpty(), UUID.randomUUID().toString().also { sent = it }))
    }

    fun block(ref: String, on: Boolean) {
        session.sendCity(ChatBlock(world() ?: return, ref, on))
    }

    fun report(what: Complaint, reason: String) {
        complaint = null
        if (!session.online) return c.cityRefused("No connection to the online world")
        session.sendCity(ChatReport(world() ?: return, what.id, reason, what.ref))
    }

    // ------------------------------------------------------------ alliances

    fun refreshAlliance() {
        session.sendCity(AllianceRead(world() ?: return))
    }

    fun order(order: AllianceOrder) {
        val id = world() ?: return
        if (busy) return
        if (!session.online) return c.cityRefused("No connection to the online world")
        busy = true
        waitingSince = SystemClock.elapsedRealtime()
        session.sendCity(AllianceDo(id, order))
    }

    fun onAlliances(v: AllianceView) {
        if (v.worldId != world()) return
        view = v
        busy = false
        v.error?.let { c.cityRefused(it) }
        v.note?.let { c.talkNews(it, 0xFF7CFC9A) }
    }
}
