package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable

/*
 * What a jewel is good for when it is burned.
 *
 * Pressed into a tower a jewel stays for ever; burned it gives a lot for a short while, and then it is gone. It can
 * bless the whole city for some hours, load the Keep with charges for its weapons and for two orders in battle, lure
 * a great beast, or fly with the Ark. Three of a kind can also be fused into a better one. Nothing here is left to
 * chance: the phone shows exactly what will happen.
 */

/** A spell over a whole city for some hours. */
@Serializable
enum class Blessing(val label: String, val text: String, val rgb: Int) {
    FURY("Ruby Fury", "Towers hit 25% harder", 0xFF3B4E),
    WIND("Topaz Wind", "Armies march twice as fast", 0xFFB92E),
    VALOR("Sapphire Valor", "Soldiers are 25% stronger, at home and away", 0x3F7BFF),
    HARVEST("Emerald Harvest", "The city earns twice as much", 0x2FD479),
    AEGIS("Amethyst Aegis", "The Keep has 50% more life", 0xB05CFF),
}

/** [kind] lasts until [endsMs]. */
@Serializable
data class CityBlessing(val kind: Blessing, val endsMs: Long)

/** Orders in battle that are paid with charges of the Keep, each only once in a battle. */
@Serializable
enum class Charm(val label: String, val text: String) {
    /** Only at home. */
    MEND("Mend the walls", "Fallen walls stand again, and the Keep regains a third of its life"),
    CALL("Call the knights", "Knights hurry to your side and stay until the battle is over"),
}

/** What was just done with a jewel, for the statistics of the server. */
enum class Burning { BLESSED, CHARGED, FUSED, FUELED, LURED }

object BurnRules {
    /** A blessing can be made longer, up to this. */
    const val LONGEST_MS = 7 * WorldTime.DAY_MS
    const val CHARM_COST = 3
    const val MOST_CHARGES = 999
    /** Jewels that are fused into the next better one. */
    const val FUSE = 3
    /** After a beast has fallen, another one can't be lured to the same province for so long. */
    const val LURE_PAUSE_MS = 6 * CityRules.HOUR_MS

    const val FURY = 1.25f
    const val VALOR = 1.25f

    fun blessings(jewel: Jewel): List<Blessing> = when (jewel.colour) {
        Jewel.RUBY -> listOf(Blessing.FURY)
        Jewel.TOPAZ -> listOf(Blessing.WIND)
        Jewel.SAPPHIRE -> listOf(Blessing.VALOR)
        Jewel.EMERALD -> listOf(Blessing.HARVEST)
        Jewel.AMETHYST -> listOf(Blessing.AEGIS)
        else -> Blessing.entries
    }

    /** How long [jewel] blesses a city. A diamond gives all blessings at once. */
    fun blessMs(jewel: Jewel, rules: WorldRules): Long = rules.blessHours * CityRules.HOUR_MS * (if (jewel == Jewel.DIAMOND) 3 else jewel.worth)
    fun charges(jewel: Jewel, rules: WorldRules): Int = rules.charges * jewel.worth
    /** The beast that comes for [jewel]: the more it is worth, the bigger. */
    fun beast(jewel: Jewel): BossKind = if (jewel == Jewel.DIAMOND) BossKind.DRAGON else if (jewel.great) BossKind.COLOSSUS else BossKind.TROLL

    /** Knights who come when they are called. */
    fun knights(keepLevel: Int): Int = 4 + keepLevel / 2

    /** Jewels (counted by [Jewel.worth]) that the next stages of the Ark still burn, and that are not in its tanks yet. */
    fun fuelWanted(city: CityState): Int =
        if (city.era != Era.CYBERPUNK) 0
        else ((city.ark + (if (city.work != null) 1 else 0)) until SeasonRules.ARK_STAGES).sumOf { SeasonRules.fuel(it, city.rules) } - city.fuel

    // ------------------------------------------------------------------ fusing

    /** The three jewels that would become a [kind], loose ones first, or null if there aren't enough. */
    fun parts(items: List<Item>, kind: Jewel): List<Item>? {
        val own = items.filter { it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT }.sortedBy { it.place != ItemPlace.BAG }
        val fitting = when {
            kind == Jewel.DIAMOND -> {
                // Of the colour that is there most often.
                val great = own.filter { Jewel.of(it.kind)?.great == true }
                great.sortedByDescending { g -> great.count { it.kind == g.kind } }
            }
            kind.great -> own.filter { it.kind == kind.colour.kind }
            else -> return null
        }
        return if (fitting.size < FUSE) null else fitting.take(FUSE)
    }

    // ------------------------------------------------------------------ burning

    /** Why [jewel] can't be burned for this, or null. */
    fun refusal(what: Burning, jewel: Jewel, city: CityState): String? = when (what) {
        Burning.BLESSED -> when {
            city.rules.blessHours == 0 -> "There are no blessings in this world"
            blessings(jewel).all { b -> city.blessedUntil(b) >= city.updatedMs + LONGEST_MS - CityRules.HOUR_MS } -> "No blessing can last longer than a week"
            else -> null
        }
        Burning.CHARGED -> when {
            city.rules.charges == 0 -> "The Keep takes no charges in this world"
            city.charges >= MOST_CHARGES -> "The Keep can't take any more"
            else -> null
        }
        Burning.FUELED -> when {
            city.era != Era.CYBERPUNK -> "Only the Ark needs jewels as fuel"
            fuelWanted(city) <= 0 -> "The tanks of the Ark are full"
            else -> null
        }
        else -> null
    }

    internal fun bless(city: CityState, jewel: Jewel): CityState {
        val now = city.updatedMs
        val new = blessings(jewel).map { b -> CityBlessing(b, minOf(maxOf(now, city.blessedUntil(b)) + blessMs(jewel, city.rules), now + LONGEST_MS)) }
        return city.copy(blessings = (city.blessings.filter { old -> new.none { it.kind == old.kind } } + new).sortedBy { it.kind })
    }

    /** What a battle has used up: the weapons of the Keep take one charge, if there are any. */
    internal fun spent(city: CityState, charms: Int, weapons: Boolean = true): CityState {
        val shots = if (weapons && city.keepArchers + city.keepCannons > 0) 1 else 0
        return if (shots + charms == 0) city else city.copy(charges = (city.charges - shots - charms).coerceAtLeast(0))
    }
}
