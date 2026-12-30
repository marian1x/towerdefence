package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Co-op battles on the game server: 2–4 friends defend one campaign battlefield together.
 *
 * Lockstep: every phone (and the server) runs the same deterministic BaseGame. Players only send commands.
 * The server groups them into turns of [Lockstep.TURN_TICKS] ticks, checks each command on its own copy of the
 * battle and broadcasts the valid ones. Everyone applies turn N (commands first, then the ticks) in the same order,
 * so every battlefield stays identical. A short state hash is compared every [Lockstep.HASH_EVERY] turns.
 */

object Lockstep {
    /** 3 ticks = 100 ms per turn. */
    const val TURN_TICKS = 3
    const val TURN_MS = 100L
    const val HASH_EVERY = 30
    const val MAX_PLAYERS = 4
    /** Party codes avoid look-alike characters. */
    const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun setup(levelId: String, players: Int): BattleSetup? {
        val level = Levels.get(levelId) ?: return null
        return BattleSetup(level, LevelMode.COOP, players = players.coerceIn(1, MAX_PLAYERS))
    }

    /** Applies one turn: the commands in order, then the ticks. Returns the commands that were rejected. */
    fun apply(game: BaseGame, turn: NetMsg.Turn, onTick: (() -> Unit)? = null): List<Pair<SlotCommand, String>> {
        val rejected = ArrayList<Pair<SlotCommand, String>>()
        for (c in turn.cmds) {
            val r = game.execute(c.cmd, c.slot)
            if (r is CommandResult.Rejected) rejected += c to r.reason
        }
        repeat(TURN_TICKS) {
            game.step()
            onTick?.invoke()
        }
        return rejected
    }
}

@Serializable
data class SlotCommand(val slot: Int, val cmd: Command)

@Serializable
data class PartyMember(val slot: Int, val name: String, val connected: Boolean)

@Serializable
enum class PartyPhase { LOBBY, BATTLE }

@Serializable
enum class RealmFormat(val label: String, val minimum: Int, val maximum: Int) {
    FREE_FOR_ALL("Free-for-all", 2, 4),
    TEAMS("2v2", 4, 4);

    fun team(slot: Int): Int = if (this == TEAMS) slot % 2 else slot
}

@Serializable
data class PartyInfo(
    val code: String,
    val levelId: String,
    val members: List<PartyMember>,
    val hostSlot: Int,
    val phase: PartyPhase,
    val yourSlot: Int,
    val realmFormat: RealmFormat? = null,
)

/** Per-player numbers at the end of a co-op battle. */
@Serializable
data class PlayerResult(val slot: Int, val name: String, val kills: Int, val gold: Int)

// ---------------------------------------------------------------------------------- messages

/** First message to the game server: who you are (a private token kept on the phone). */
@Serializable @SerialName("gHello")
data class GameHello(
    val name: String,
    val token: String,
    val protocol: Int = MatchRules.PROTOCOL,
    val partyCode: String? = null,
    val realmSupported: Boolean = false,
    val card: PlayerCard? = null,
) : NetMsg()

@Serializable @SerialName("gWelcome")
data class GameWelcome(
    val playerId: String,
    val realmSupported: Boolean = false,
    /** Version of the online city rules ([CityRules.VERSION]) this server plays by, 0 without an online world. */
    val cityRules: Int = 0,
) : NetMsg()

@Serializable @SerialName("pCreate")
data class PartyCreate(val levelId: String = "", val realmFormat: RealmFormat? = null) : NetMsg()

@Serializable @SerialName("pJoin")
data class PartyJoin(val code: String) : NetMsg()

@Serializable @SerialName("pLeave")
data object PartyLeave : NetMsg()

@Serializable @SerialName("pLevel")
data class PartyLevel(val levelId: String) : NetMsg()

@Serializable @SerialName("pStart")
data object PartyStart : NetMsg()

/** The party as it is now (sent to every member on every change). */
@Serializable @SerialName("pState")
data class PartyState(val party: PartyInfo?) : NetMsg()

@Serializable @SerialName("gInfo")
data class GameInfo(val text: String, val error: Boolean = false) : NetMsg()

@Serializable @SerialName("realmStart")
data class RealmStart(
    val setup: MatchSetup,
    val yourSlot: Int,
    val receivedThrough: Long,
    val deliveredThrough: Long,
) : NetMsg()

/** Everyone starts the same battle. [names] are indexed by slot. */
@Serializable @SerialName("bStart")
data class BattleStart(val battleId: Long, val seed: Long, val levelId: String, val names: List<String>, val yourSlot: Int) : NetMsg()

/** Player → server: please do this. */
@Serializable @SerialName("bCmd")
data class BattleCmd(val cmd: Command) : NetMsg()

/** Server → player: a command was refused (only to the player who sent it). */
@Serializable @SerialName("bReject")
data class BattleReject(val reason: String) : NetMsg()

/** Turns played so far, for a player who rejoins or desynced: replay from the start. Empty turns are left out. */
@Serializable @SerialName("bLog")
data class BattleLog(val battleId: Long, val lastTurn: Int, val turns: List<NetMsg.Turn>) : NetMsg()

@Serializable @SerialName("bHash")
data class BattleHash(val turn: Int, val hash: Long) : NetMsg()

@Serializable @SerialName("bEnd")
data class BattleEnd(val won: Boolean, val stars: Int, val wave: Int, val score: Int, val players: List<PlayerResult>) : NetMsg()
