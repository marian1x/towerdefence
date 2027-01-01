package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The chat of an online world: one room for everybody, one for each alliance, and private messages. The server
 * keeps the lines, filters words and decides who may write.
 */

@Serializable
enum class ChatRoom { WORLD, ALLIANCE, PRIVATE }

/** Who speaks: a player, the game itself ("Mara has joined"), or the keeper of the server. */
@Serializable
enum class ChatVoice { PLAYER, NEWS, KEEPER }

object ChatRules {
    const val MAX_TEXT = 200
    /** Nobody writes to strangers from a city that was founded a minute ago. */
    const val KEEP = 2
    val reasons = listOf("Insults or hate", "Spam or advertising", "Sexual or violent words", "Cheating or trading for real money", "Something else")
}

@Serializable
data class ChatLine(
    val id: Long,
    val ms: Long,
    val room: ChatRoom,
    /** The writer, as other players call them in this world, see [SiegeTarget.ref]. */
    val ref: String,
    val name: String,
    val text: String,
    /** Short name of the writer's alliance. */
    val tag: String = "",
    val voice: ChatVoice = ChatVoice.PLAYER,
    /** The other one of a private talk. */
    val with: String = "",
    val withName: String = "",
)

@Serializable
data class ChatName(val ref: String, val name: String)

/** Player -> server: show me the chat of this world, and tell me about new lines from now on. */
@Serializable @SerialName("chRead")
data class ChatRead(val worldId: String) : NetMsg()

/** Server -> player: the latest lines of every room this player can read, oldest first. */
@Serializable @SerialName("chView")
data class ChatView(
    val worldId: String,
    val me: String = "",
    val lines: List<ChatLine> = emptyList(),
    /** Rulers whose words this player doesn't want to see. */
    val blocked: List<ChatName> = emptyList(),
    /** Why this player can't write, or null. */
    val closed: String? = null,
) : NetMsg()

/** Player -> server: a line for a room; [to] is the ruler a private one is for. */
@Serializable @SerialName("chSay")
data class ChatSay(val worldId: String, val room: ChatRoom, val text: String, val to: String = "", val requestId: String = "") : NetMsg()

/** Server -> player: the line or the report has arrived, or why it was refused. */
@Serializable @SerialName("chDone")
data class ChatDone(val worldId: String, val requestId: String = "", val error: String? = null, val note: String? = null) : NetMsg()

@Serializable @SerialName("chNew")
data class ChatNew(val worldId: String, val line: ChatLine) : NetMsg()

/** Server -> player: this line was taken away. */
@Serializable @SerialName("chGone")
data class ChatGone(val worldId: String, val id: Long) : NetMsg()

/** Player -> server: the keeper should look at line [id], or with 0 at the name of the ruler or alliance [ref]. */
@Serializable @SerialName("chReport")
data class ChatReport(val worldId: String, val id: Long, val reason: String, val ref: String = "") : NetMsg()

/** Player -> server: I don't want to hear this ruler any more, or again ([on] = false). */
@Serializable @SerialName("chBlock")
data class ChatBlock(val worldId: String, val ref: String, val on: Boolean) : NetMsg()
