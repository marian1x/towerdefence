package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Watching a siege while it is fought.
 *
 * No picture travels: the attacker's phone tells the server its moves and how far the battle is, and the phone of
 * everybody who watches fights the same battle from them, never further than the attacker has come.
 */

/** Attacker -> server, about once a second: the moves from number [from] on, all of those before [tick]. */
@Serializable @SerialName("liveTell")
data class SiegeLive(val worldId: String, val siegeId: String, val from: Int, val moves: List<SiegeMove>, val tick: Int) : NetMsg()

/** Player -> server: show me the fight at [ref] ("" = at my own city), or what is new in the one I watch already. */
@Serializable @SerialName("liveRead")
data class WatchRead(val worldId: String, val ref: String, val siegeId: String = "", /** Moves the phone knows. */ val have: Int = 0) : NetMsg()

@Serializable @SerialName("liveView")
data class WatchView(
    val worldId: String,
    val ref: String,
    val siegeId: String = "",
    val attacker: String = "",
    /** Whose city it is, or what the place is called. */
    val name: String = "",
    /** Only in the first answer. */
    val fort: CityState? = null,
    val army: SiegeArmy? = null,
    val from: Int = 0,
    val moves: List<SiegeMove> = emptyList(),
    /** The battle is known up to here. */
    val tick: Int = 0,
    val over: Boolean = false,
    /** How many players watch. */
    val watchers: Int = 0,
    val error: String? = null,
) : NetMsg()

/** A siege of somebody else, fought again on the phone of a watcher. */
class WatchedSiege(first: WatchView, fort: CityState, army: SiegeArmy) {
    val siegeId = first.siegeId
    val ref = first.ref
    val attacker = first.attacker
    val name = first.name
    val battle = SiegeBattle(fort, army)
    private val moves = ArrayList<SiegeMove>()
    private var next = 0
    var known = 0
        private set
    /** The attacker is done; nothing new will come. */
    var closed = false
        private set
    var watchers = 1
        private set

    init {
        take(first)
    }

    val have: Int get() = moves.size
    /** Ticks that can be fought right away. */
    val behind: Int get() = if (done) 0 else (known - battle.game.tick).coerceAtLeast(0)
    val done: Boolean get() = battle.over || (closed && battle.game.tick >= known) || (closed && moves.isEmpty())

    fun take(v: WatchView) {
        if (v.siegeId != siegeId || v.from > moves.size) return
        moves += v.moves.drop(moves.size - v.from)
        known = maxOf(known, v.tick)
        closed = closed || v.over
        watchers = v.watchers
    }

    /** One step of the battle, or false if the attacker hasn't come further yet. */
    fun step(): Boolean {
        if (behind == 0) return false
        while (next < moves.size && moves[next].tick <= battle.game.tick) battle.act(moves[next++].action)
        if (!battle.started) return false
        battle.step()
        return true
    }
}
