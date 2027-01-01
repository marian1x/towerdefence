package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Several online worlds on one game server: what makes them different, what a phone may know about them, and the
 * messages between the server's keeper (its admin) and the players.
 */

/**
 * The numbers of one world, set by its keeper. A copy travels inside every [CityState], so the phone and the
 * server always count with the same ones. Speeds and amounts are in percent of the normal game.
 */
@Serializable
data class WorldRules(
    val buildSpeed: Int = 100,
    val income: Int = 100,
    val raidCoins: Int = 100,
    val builders: Int = 2,
    /** Room for each resource per Keep level. */
    val storage: Int = 1000,
    /** Percent of the stored resources a lost raid costs. */
    val plunder: Int = 10,
    val startGold: Int = 400,
    val startWood: Int = 300,
    val startStone: Int = 200,
    val startCoins: Int = 0,
    /** Who arrives after this many days builds and earns at [lateSpeed] until the Keep reaches [lateKeep]. 0 = nobody. */
    val lateAfterDays: Int = 7,
    val lateSpeed: Int = 400,
    val lateKeep: Int = 3,
    /** Rulers may attack each other's cities. */
    val sieges: Boolean = true,
    /** Nobody can attack a newcomer for this many days, unless the newcomer attacks somebody. */
    val shieldDays: Int = 7,
    /** After a lost siege a city is safe for this many hours (a quarter of it after one that was repelled). */
    val shieldHours: Int = 12,
    /** Percent of the stored resources that a siege takes if the Keep falls completely. */
    val siegeLoot: Int = 20,
    /** How often jewels and artifacts drop, in percent of the normal game (0 = never). */
    val jewels: Int = 100,
    /** Percent of the sieges that also steal a jewel from outside the vault, if the Keep falls completely. */
    val theft: Int = 5,
    /** Rulers may sell things to each other, see [MarketRules]. */
    val market: Boolean = true,
    /** Percent of the coins that the market keeps. */
    val marketFee: Int = 5,
    /** A new ruler may trade after this many days, so nobody can fill one city from many others. */
    val marketDays: Int = 3,
    /** Speed of the great works and of the Ark, on top of [buildSpeed]. */
    val research: Int = 100,
    /** An event at the end of every week, see [EventRules]. */
    val events: Boolean = true,
    /** The season ends by itself when the Ark of a player leaves. */
    val autoEnd: Boolean = true,
    /** Speed of the armies on the map. */
    val marchSpeed: Int = 100,
    /** What camps and ruins give, in percent of the normal game (0 = they are empty). */
    val wilds: Int = 100,
    /** Everybody may watch a siege while it is fought. */
    val watching: Boolean = true,
    /** Rulers may write to each other. */
    val chat: Boolean = true,
    /** So many rulers fit into an alliance (0 = there are none). */
    val allianceSize: Int = 20,
    /** What the great beasts guard, in percent of the normal game (0 = none come), see [Bosses]. */
    val bosses: Int = 100,
    /** The blows against a beast add up for this many minutes. */
    val bossMinutes: Int = 15,
    /** A burned jewel blesses a city for so many hours (0 = there are no blessings), see [Blessing]. */
    val blessHours: Int = 6,
    /** Charges that a burned jewel gives to the Keep (0 = its weapons need none), see [BurnRules]. */
    val charges: Int = 10,
    /** Jewels the Ark burns, in percent of the normal game (0 = none). */
    val arkFuel: Int = 100,
) {
    /** The same rules with every number inside the range the game can handle. */
    fun sane() = WorldRules(
        buildSpeed.coerceIn(10, 100_000), income.coerceIn(0, 10_000), raidCoins.coerceIn(0, 10_000), builders.coerceIn(1, 5),
        storage.coerceIn(1000, 100_000), plunder.coerceIn(0, 50),
        startGold.coerceIn(0, 100_000), startWood.coerceIn(0, 100_000), startStone.coerceIn(0, 100_000), startCoins.coerceIn(0, 1_000_000),
        lateAfterDays.coerceIn(0, 365), lateSpeed.coerceIn(100, 10_000), lateKeep.coerceIn(1, EvolutionContent.MAX_KEEP_LEVEL),
        sieges, shieldDays.coerceIn(0, 365), shieldHours.coerceIn(0, 720), siegeLoot.coerceIn(0, 50),
        jewels.coerceIn(0, 100_000), theft.coerceIn(0, 100),
        market, marketFee.coerceIn(0, 50), marketDays.coerceIn(0, 365),
        research.coerceIn(10, 100_000), events, autoEnd, marchSpeed.coerceIn(10, 100_000), wilds.coerceIn(0, 10_000), watching,
        chat, allianceSize.coerceIn(0, 50), bosses.coerceIn(0, 10_000), bossMinutes.coerceIn(1, 24 * 60),
        blessHours.coerceIn(0, 72), charges.coerceIn(0, 100), arkFuel.coerceIn(0, 1000),
    )
}

/** What a ruler did in this world. It decides nothing in the game; the chronicle at the end is written from it. */
@Serializable
data class CityDeeds(
    /** Server clock of the first visit, 0 = before anybody kept count. */
    val joinedMs: Long = 0,
    /** Day of the world (1 = the first) of the latest visit, and on how many different days there was one. */
    val lastDay: Int = 0,
    val daysActive: Int = 0,
    val raidsWon: Int = 0,
    val raidsLost: Int = 0,
    /** Raids won in a row until now, and the most ever. */
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val kills: Int = 0,
    val built: Int = 0,
    val upgraded: Int = 0,
    val soldiersTrained: Int = 0,
    val soldiersLost: Int = 0,
    val wallsLost: Int = 0,
    val goldLooted: Int = 0,
    /** Percent of the Keep left after the closest raid that was still won. */
    val closestCall: Int? = null,
    /** Attacks on other rulers. */
    val siegesWon: Int = 0,
    val siegesLost: Int = 0,
    /** Attacks of other rulers that were repelled, and those that were not. */
    val defended: Int = 0,
    val sacked: Int = 0,
    /** Old waves fought again, finds picked up from the battlefield, and jewels that were used up. */
    val hunts: Int = 0,
    val finds: Int = 0,
    val jewelsUsed: Int = 0,
    /** Camps and ruins taken. */
    val camps: Int = 0,
    /** Great beasts this ruler helped to bring down. */
    val bosses: Int = 0,
) {
    fun won(kills: Int, gold: Int, keepLeft: Int) = copy(
        raidsWon = raidsWon + 1, streak = streak + 1, bestStreak = maxOf(bestStreak, streak + 1),
        kills = this.kills + kills, goldLooted = goldLooted + gold, closestCall = minOf(closestCall ?: 100, keepLeft),
    )

    fun lost(kills: Int) = copy(raidsLost = raidsLost + 1, streak = 0, kills = this.kills + kills)
}

object WorldTime {
    const val DAY_MS = 86_400_000L

    /** Day of a world that opened at [startMs]: 1 on the first day. */
    fun day(startMs: Long, now: Long): Int = ((now - startMs).coerceAtLeast(0L) / DAY_MS).toInt() + 1
}

/** The ruler as the chronicle remembers them. */
fun CityState.heroRecord(name: String, worldStartMs: Long): HeroRecord {
    val best = structures.filter { Content.isTower(it.defId) }.maxByOrNull { it.kills }
    return HeroRecord(
        name = name,
        // Cities from the first weeks have no records of their own: the raid counter still knows.
        raidsWon = maxOf(deeds.raidsWon, wave - 1), raidsLost = deeds.raidsLost, bestStreak = deeds.bestStreak,
        kills = maxOf(deeds.kills, structures.sumOf { it.kills } + troops.sumOf { it.kills }),
        keepLevel = keepLevel,
        joinedDay = if (deeds.joinedMs == 0L) 1 else WorldTime.day(worldStartMs, deeds.joinedMs),
        daysActive = deeds.daysActive,
        built = maxOf(deeds.built, structures.count { it.defId != "wall" }), upgraded = deeds.upgraded,
        soldiersTrained = maxOf(deeds.soldiersTrained, troops.size), soldiersLost = deeds.soldiersLost,
        wallsLost = deeds.wallsLost, goldLooted = deeds.goldLooted, closestCall = deeds.closestCall,
        champion = best?.let { EvolutionContent.structureName(era, it.defId) }, championKills = best?.kills ?: 0,
        reached = if (ark > 0) "Ark, stage $ark of ${SeasonRules.ARK_STAGES}" else era.label.takeIf { era != Era.MEDIEVAL },
    )
}

// ---------------------------------------------------------------------------------- what the phone sees

@Serializable
enum class WorldPhase {
    OPEN,
    /** Cities can be looked at, but nothing can be ordered (maintenance). */
    LOCKED,
    /** The season is over: only its chronicle is left. */
    ENDED,
}

/** One line in the list of worlds. */
@Serializable
data class WorldInfo(
    val id: String,
    val name: String,
    val phase: WorldPhase = WorldPhase.OPEN,
    /** May lie in the future: the world opens then. */
    val startMs: Long = 0,
    val players: Int = 0,
    /** New rulers are welcome. */
    val open: Boolean = true,
    /** Keep level of the player's own city there, 0 = none yet. */
    val myKeep: Int = 0,
    /** How many of [players] are played by the server. */
    val ai: Int = 0,
    /** Newcomers get a head start, see [WorldRules.lateSpeed]. */
    val fastStart: Boolean = false,
    val buildSpeed: Int = 100,
    val message: String = "",
)

/** Player -> server: which worlds are there? */
@Serializable @SerialName("wRead")
data object WorldsRead : NetMsg()

@Serializable @SerialName("wList")
data class WorldsList(val nowMs: Long, val worlds: List<WorldInfo>) : NetMsg()

@Serializable
enum class NoticeKind { NEWS, GIFT, WARNING, PENALTY }

/** A letter from the keeper of the server. It is shown until the player has read it. */
@Serializable
data class Notice(val id: Long, val kind: NoticeKind, val text: String, val sentMs: Long)

/** Server -> player: unread letters. */
@Serializable @SerialName("notices")
data class Notices(val list: List<Notice>) : NetMsg()

/** Player -> server: I have read letter [id]. */
@Serializable @SerialName("noticeRead")
data class NoticeRead(val id: Long) : NetMsg()

/** Server -> player: you may not play online until [untilMs] (0 = for good). The connection ends after this. */
@Serializable @SerialName("banned")
data class Banned(val reason: String, val untilMs: Long = 0, val nowMs: Long = 0) : NetMsg()

/** What a phone tells about its player, for the statistics of the server. Nothing in the game depends on it. */
@Serializable
data class PlayerCard(
    val appVersion: Int = 0,
    val rank: Int = 0,
    val stars: Int = 0,
    val battlesWon: Int = 0,
)
