package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable

/*
 * The great beasts of the online map.
 *
 * Every province has a lair, and now and then a beast settles there that no single army can beat. Its life is
 * counted in points: an army that brings the beast down to nothing in its own battle takes 100 of them, and every
 * ruler has one blow. The first blow makes the beast rage for a few minutes. If all blows of that time together
 * reach its life it falls, and everybody who took part is paid for their own blow. If not, its wounds close again.
 * So allies gather before the lair first and then attack together.
 */

/** The bigger the beast, the more armies it takes and the more it guards. */
@Serializable
enum class BossKind(
    val label: String,
    val text: String,
    /** Points of life; one army takes 100 of them at most. */
    val life: Int,
    /** It only comes to a world with so many rulers. */
    val rulers: Int,
    /** How often it comes, compared with the others. */
    val weight: Int,
    /** How long the lair stays empty after it fell. */
    val restHours: Int,
    /** What it guards, compared with a camp of the same level, and its coins per level. */
    val hoard: Float,
    val coins: Int,
) {
    TROLL("Troll King", "He throws rocks as big as a cart", 150, 0, 5, 20, 2.5f, 15),
    COLOSSUS("Stone Colossus", "A mountain that learned to walk", 400, 6, 3, 36, 5f, 40),
    DRAGON("Elder Dragon", "It has slept here since before the first Keep", 1000, 12, 2, 72, 10f, 100),
    ;

    /** So many armies are needed at the very least. */
    val armies: Int get() = (life + 99) / 100
    /** The look of the place where it stands on the battlefield, see [CityState.keepSkin]. */
    val skin: String get() = "boss-${name.lowercase()}"

    companion object {
        fun ofSkin(skin: String?): BossKind? = skin?.let { s -> entries.firstOrNull { it.skin == s } }
    }
}

object Bosses {
    private const val PREFIX = "boss-"

    /** An army waits this long before the lair for its allies. */
    const val GATHER_MS = 2 * CityRules.HOUR_MS
    /** A beast that nobody can beat moves on after this long. */
    const val STAY_MS = 5 * WorldTime.DAY_MS

    fun ref(province: Int): String = "$PREFIX$province"
    fun isBoss(ref: String): Boolean = ref.startsWith(PREFIX)
    fun parse(ref: String): Int? = ref.takeIf(::isBoss)?.removePrefix(PREFIX)?.toIntOrNull()

    /**
     * The lair as an army finds it: few towers, but the beast itself strikes as hard as the best guns.
     * An army of the same level takes half of its life or a little more, see the test of these numbers. */
    fun fort(kind: BossKind, level: Int, seed: Long): CityState {
        val keep = level.coerceIn(1, CityRules.MAX_KEEP)
        val (towers, guards) = when (kind) {
            BossKind.TROLL -> listOf("catapult", "archer") to listOf("swordsman", "bowman")
            BossKind.COLOSSUS -> listOf("frost", "ballista") to listOf("knight")
            BossKind.DRAGON -> listOf("brazier", "ballista", "brazier") to listOf("knight", "bowman")
        }
        return Wilds.hideout(towers, 2 + keep * 2, List(2 + keep) { guards[it % guards.size] }, level, seed)
            .copy(charges = 1, keepCannons = 1 + kind.ordinal, keepArchers = if (kind == BossKind.DRAGON) 2 else 0, keepSkin = kind.skin, keepGem = 10 + 5 * minOf(keep, 7) / 2)
    }

    /** What a ruler gets whose army took [blow] of 100 points, in percent of the whole share: everybody who dared gets a part. */
    private fun part(blow: Int): Float = 0.3f + 0.7f * blow.coerceIn(0, 100) / 100f

    fun loot(kind: BossKind, level: Int, blow: Int, rules: WorldRules): Cost =
        Cost(140, 90, 70) * (level * kind.hoard * part(blow) * rules.bosses / 100f)

    fun coins(kind: BossKind, level: Int, blow: Int, rules: WorldRules): Int =
        (kind.coins * level * part(blow) * rules.raidCoins / 100f * rules.bosses / 100f).toInt()

    /** A blow alone is worth a little as well, even if the beast lives on. */
    fun effort(kind: BossKind, level: Int, blow: Int, rules: WorldRules): Int =
        ((2 + kind.ordinal) * level * blow / 100f * rules.raidCoins / 100f).toInt()

    /** Jewels and artifacts for one ruler. The [best] blow always finds something. */
    fun prizes(kind: BossKind, blow: Int, best: Boolean, luck: Int, roll: () -> Double): List<String> {
        if (luck <= 0) return emptyList()
        fun hit(percent: Int) = best || roll() * 10_000 < percent.toLong() * luck * blow / 100
        return buildList {
            when (kind) {
                BossKind.TROLL -> if (hit(40)) add(ItemRules.anyJewel(roll).kind)
                BossKind.COLOSSUS -> {
                    if (hit(80)) add(ItemRules.anyJewel(roll).kind)
                    if (hit(25)) add(ItemRules.anyArtifact(roll).kind)
                }
                BossKind.DRAGON -> {
                    add(ItemRules.anyJewel(roll).kind)
                    if (hit(70)) add(Artifact.SCALE.kind)
                    if (hit(20)) add(Artifact.SHARD.kind)
                }
            }
        }
    }

    /**
     * Books the end of a battle with the beast: the fallen are gone, the others march home, and the blow counts.
     * Null if nobody marched.
     */
    fun settle(from: CityState, battle: SiegeBattle, kind: BossKind, level: Int, now: Long): CityState? {
        val s = from.siege ?: return null
        if (battle.marched == 0) return null
        val coins = effort(kind, level, battle.damage, from.rules)
        return SiegeRules.returned(from, battle, SiegeEntry(s.id, now, s.ref, s.name, attack = true, won = false, damage = battle.damage, coins = coins, ai = true), now)
    }

    /** The beast has fallen, and the ruler of [city] is paid for the blow of the battle [siegeId]. */
    fun paid(city: CityState, siegeId: String, loot: Cost, coins: Int, prizes: List<String>, now: Long): CityState {
        val rich = CityRules.grant(EventRules.scored(city, EventRules.SIEGE, now), loot.gold, loot.wood, loot.stone, coins.toLong())
        return rich.copy(
            log = city.log.map { if (it.id != siegeId) it else it.copy(won = true, loot = loot, coins = it.coins + coins, prize = prizes.firstOrNull(), prizes = prizes) },
            deeds = rich.deeds.copy(bosses = rich.deeds.bosses + 1, goldLooted = rich.deeds.goldLooted + loot.gold),
        )
    }
}

/** An army that fights the beast, waits for it, or is on its way there. */
@Serializable
data class BossGuest(
    val name: String,
    val tag: String = "",
    val soldiers: Int = 0,
    val arriveMs: Long = 0,
    val fighting: Boolean = false,
    /** Points of life this ruler has taken since the beast rages, -1 = no blow yet. */
    val blow: Int = -1,
    val me: Boolean = false,
    val ally: Boolean = false,
)

/** The lair of a province as the phone sees it. */
@Serializable
data class MapBoss(
    val ref: String,
    val kind: BossKind,
    val cell: Int,
    val level: Int,
    val strength: Int = 0,
    /** Points of life that are left, of [BossKind.life]. */
    val life: Int = 0,
    /** Its wounds close at this time, 0 = nobody has struck it. */
    val healMs: Long = 0,
    /** So long the blows add up, in minutes. */
    val rage: Int = 15,
    /** It moves on then. */
    val leavesMs: Long = 0,
    /** The lair is empty until then. */
    val backMs: Long = 0,
    val guests: List<BossGuest> = emptyList(),
    /** The most that one ruler can win here. */
    val loot: Cost = Cost(),
    val coins: Int = 0,
)
