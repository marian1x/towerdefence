package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Alliances of an online world: rulers who don't attack each other, have a chat room of their own and hear when
 * one of them is attacked. Only the server decides; the phone shows what it is told.
 */

@Serializable
enum class AllianceRank(val label: String) { MEMBER("Member"), OFFICER("Officer"), LEADER("Leader") }

object AllianceRules {
    const val MAX_NAME = 20
    const val MAX_TAG = 4
    const val MAX_MOTTO = 120
    /** What founding an alliance takes. */
    const val COINS = 30
    const val KEEP = 2
    /** So many of an alliance may be AI rulers. */
    const val MAX_AI = 8
    /** How many alliances a ruler can ask at the same time, and how many invitations wait for an answer. */
    const val MAX_ASKS = 5
    const val MAX_INVITES = 10

    fun tidyName(name: String) = name.trim().replace(Regex("\\s+"), " ")

    /** What is wrong with the name of a new alliance, or null. */
    fun nameError(name: String): String? = when {
        tidyName(name).length !in 3..MAX_NAME -> "The name needs 3 to $MAX_NAME letters"
        !tidyName(name).all { it.isLetterOrDigit() || it in " '-." } || tidyName(name).none { it.isLetter() } -> "Use letters and digits for the name"
        else -> null
    }

    fun tagError(tag: String): String? = when {
        tag.trim().length !in 2..MAX_TAG -> "The short name needs 2 to $MAX_TAG letters"
        !tag.trim().all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' } -> "Use plain letters and digits for the short name"
        else -> null
    }
}

/** An alliance as everybody in the world sees it. */
@Serializable
data class AllianceCard(
    val id: String,
    val name: String,
    /** The short name that stands before the names of its members. */
    val tag: String,
    val motto: String = "",
    val members: Int = 0,
    val strength: Long = 0,
    val leader: String = "",
    /** Everybody may join without asking. */
    val open: Boolean = true,
    /** This ruler has asked to join, or was invited. */
    val asked: Boolean = false,
    val invited: Boolean = false,
)

@Serializable
data class AllianceMember(
    /** What other players call this ruler, see [SiegeTarget.ref]. */
    val ref: String,
    val name: String,
    val keep: Int,
    val strength: Int,
    val rank: AllianceRank = AllianceRank.MEMBER,
    val me: Boolean = false,
    val ai: Boolean = false,
    val online: Boolean = false,
    /** Who attacks this member right now. */
    val besieger: String? = null,
)

@Serializable
sealed class AllianceOrder {
    @Serializable @SerialName("found")
    data class Found(val name: String, val tag: String, val motto: String = "", val open: Boolean = true) : AllianceOrder()
    /** The leader changes the motto and who may come in. */
    @Serializable @SerialName("change")
    data class Change(val motto: String, val open: Boolean) : AllianceOrder()
    /** Joins an open alliance or one that has sent an invitation, and asks the others. */
    @Serializable @SerialName("join")
    data class Join(val id: String) : AllianceOrder()
    /** Takes back a request, or declines an invitation. */
    @Serializable @SerialName("forget")
    data class Forget(val id: String) : AllianceOrder()
    /** An officer answers somebody who wants to join. */
    @Serializable @SerialName("answer")
    data class Answer(val ref: String, val yes: Boolean) : AllianceOrder()
    @Serializable @SerialName("invite")
    data class Invite(val ref: String) : AllianceOrder()
    @Serializable @SerialName("expel")
    data class Expel(val ref: String) : AllianceOrder()
    /** The leader gives a rank; giving away the highest one makes an officer of the leader. */
    @Serializable @SerialName("rank")
    data class Rank(val ref: String, val rank: AllianceRank) : AllianceOrder()
    @Serializable @SerialName("leave")
    data object Leave : AllianceOrder()
}

/** Player -> server: show me the alliances of this world. */
@Serializable @SerialName("alRead")
data class AllianceRead(val worldId: String) : NetMsg()

@Serializable @SerialName("alDo")
data class AllianceDo(val worldId: String, val order: AllianceOrder) : NetMsg()

/** Server -> player: the own alliance, if there is one, and all others. */
@Serializable @SerialName("alView")
data class AllianceView(
    val worldId: String,
    val mine: AllianceCard? = null,
    val rank: AllianceRank = AllianceRank.MEMBER,
    val members: List<AllianceMember> = emptyList(),
    /** Who would like to join; only officers are told. */
    val asking: List<AllianceMember> = emptyList(),
    val others: List<AllianceCard> = emptyList(),
    /** Room for so many members; 0 = this world has no alliances. */
    val size: Int = 0,
    val error: String? = null,
    /** What the last order has done. */
    val note: String? = null,
) : NetMsg()
