package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The long way of an online season: great works lead from age to age and at last to the Orbital Ark, and every
 * week an event gives the rulers a reason to meet. Pure functions, like the rest of [CityRules].
 */

/** A great work or a stage of the Ark that is being worked on. There is only ever one. */
@Serializable
data class CityWork(val startMs: Long, val endsMs: Long)

/** What has to be done next on the way to the stars, and what it takes. */
class WorkStep(
    val name: String,
    val text: String,
    /** The age this work leads to; the last one for the Ark. */
    val age: Era,
    /** 1 to [of]. */
    val number: Int,
    val of: Int,
    val ark: Boolean,
    val cost: Cost,
    val coins: Int,
    val keepLevel: Int,
    /** Raids that must have been won. */
    val raids: Int,
    /** Percent of the normal price and time: what others already know is easier to learn. */
    val share: Int,
    internal val hours: Int,
    /** Jewels that must be in the tanks, counted by [Jewel.worth]. Only the Ark burns any. */
    val fuel: Int = 0,
)

object SeasonRules {
    /** Great works that lead to the next age. */
    const val WORKS = 5
    val ARK_STAGES get() = EvolutionContent.ARK_STAGES.size
    /** A lost siege throws the building of the Ark back by up to this much. */
    const val ARK_SETBACK_MS = 4 * CityRules.HOUR_MS
    private const val WORK_BONUS = 3
    private const val ARK_BONUS = 8

    private class Age(val works: List<Pair<String, String>>, val hours: IntArray, val keep: IntArray, val raids: IntArray, val coins: IntArray)

    /** By the age they lead to. Together about four months of the normal game, and the Ark takes another two. */
    private val ages = mapOf(
        Era.GUNPOWDER to Age(
            listOf(
                "Saltpetre Cellars" to "The first barrels of black powder", "Bell Foundry" to "Who can cast a bell can cast a cannon",
                "Star Fort Plans" to "Walls with no blind corner", "Printing House" to "Knowledge in a hundred copies",
                "Guild of Gunsmiths" to "Every barrel the same width",
            ),
            intArrayOf(50, 60, 72, 84, 96), intArrayOf(2, 2, 3, 3, 4), intArrayOf(5, 8, 12, 16, 20), intArrayOf(40, 60, 80, 100, 120),
        ),
        Era.INDUSTRIAL to Age(
            listOf(
                "Coal Mines" to "Deep shafts under the hills", "Steam Engine" to "Strength that never sleeps", "Steel Mill" to "Harder than any stone",
                "Railway Line" to "The far quarry comes closer", "Telegraph Office" to "Orders faster than a rider",
            ),
            intArrayOf(84, 96, 108, 120, 132), intArrayOf(5, 5, 5, 6, 6), intArrayOf(25, 30, 35, 40, 45), intArrayOf(400, 480, 560, 640, 720),
        ),
        Era.MODERN to Age(
            listOf(
                "Power Station" to "The night belongs to the city", "Assembly Line" to "A tower a day", "Airfield" to "The first eyes in the sky",
                "Radar Station" to "Nobody arrives unannounced", "Research Institute" to "Questions nobody asked before",
            ),
            intArrayOf(120, 132, 144, 156, 168), intArrayOf(7, 7, 8, 8, 9), intArrayOf(48, 51, 54, 57, 60), intArrayOf(1000, 1200, 1400, 1600, 1800),
        ),
        Era.CYBERPUNK to Age(
            listOf(
                "Microchip Plant" to "A brain on a fingernail", "Fusion Reactor" to "A small, tame star", "Neural Network" to "The city begins to think",
                "Nanotech Lab" to "Builders you cannot see", "Orbital Elevator" to "The first step off the ground",
            ),
            intArrayOf(144, 156, 168, 180, 192), intArrayOf(9, 9, 10, 10, 11), intArrayOf(62, 64, 66, 68, 70), intArrayOf(2000, 2400, 2800, 3200, 3600),
        ),
    )
    private val ark = Age(
        EvolutionContent.ARK_STAGES.map { it.name to it.description },
        intArrayOf(192, 216, 240, 264, 288), intArrayOf(11, 12, 12, 13, 13), intArrayOf(72, 74, 76, 78, 80), intArrayOf(3500, 4200, 5000, 6000, 7500),
    )

    private val fuels = intArrayOf(3, 4, 5, 6, 8)

    /** What stage [i] (0 is the first) of the Ark burns. */
    fun fuel(i: Int, rules: WorldRules): Int = (fuels[i.coerceIn(0, fuels.size - 1)] * rules.arkFuel + 99) / 100

    fun works(age: Era): List<String> = ages[age]?.works?.map { it.first } ?: ark.works.map { it.first }

    /** The next work of [city], or null when its Ark has left. */
    fun next(city: CityState): WorkStep? {
        val target = city.era.next()
        val list = if (target != null) ages.getValue(target) else ark
        val i = if (target != null) city.works else city.ark
        val (name, text) = list.works.getOrNull(i) ?: return null
        val share = when {
            target == null || target.ordinal > city.knowledge -> 100
            target.ordinal == city.knowledge -> 50
            else -> 25
        }
        // The full price is most of what the store of such a Keep holds.
        val store = 1000 * list.keep[i] * percent(city.era) / 100
        fun part(p: Int) = store * p / 100 * share / 100
        return WorkStep(
            name, if (target != null) text else text.substringBefore(". +"), target ?: city.era, i + 1, list.works.size, ark = target == null,
            cost = Cost(part(80), part(50), part(60)), coins = list.coins[i] * share / 100, keepLevel = list.keep[i], raids = list.raids[i],
            share = share, hours = list.hours[i], fuel = if (target == null) fuel(i, city.rules) else 0,
        )
    }

    fun workMs(city: CityState, step: WorkStep): Long {
        val speed = city.rules.buildSpeed.toLong() * city.rules.research
        return (step.hours * CityRules.HOUR_MS / 100 * step.share * 10_000L / speed).coerceAtLeast(1000L)
    }

    /** Why [step] can't begin now, or null. */
    fun refusal(city: CityState, step: WorkStep): String? {
        val have = city.resources
        return when {
            city.work != null -> "Your scholars are still at work"
            city.keepLevel < step.keepLevel -> "The Keep must reach level ${step.keepLevel} first"
            city.wave - 1 < step.raids -> "Win ${step.raids} raids first"
            have.gold < step.cost.gold || have.wood < step.cost.wood || have.stone < step.cost.stone -> "Not enough resources"
            city.coins < step.coins -> "Not enough coins"
            city.fuel < step.fuel -> "The Ark needs jewels as fuel"
            else -> null
        }
    }

    internal fun begin(city: CityState): CityOutcome {
        val step = next(city) ?: return CityOutcome(city, "The Ark has already left")
        refusal(city, step)?.let { return CityOutcome(city, it) }
        val paid = CityRules.grant(city, -step.cost.gold, -step.cost.wood, -step.cost.stone, -step.coins.toLong())
        return CityOutcome(paid.copy(fuel = paid.fuel - step.fuel, work = CityWork(city.updatedMs, city.updatedMs + workMs(city, step))))
    }

    /** The work is done: the last one of an age opens the next. */
    internal fun finish(city: CityState): CityState {
        val next = city.era.next()
        return when {
            next == null -> city.copy(work = null, ark = (city.ark + 1).coerceAtMost(ARK_STAGES))
            city.works + 1 >= WORKS -> city.copy(work = null, works = 0, era = next)
            else -> city.copy(work = null, works = city.works + 1)
        }
    }

    // ------------------------------------------------------------------ what it brings

    private fun percent(era: Era) = (era.productionMult * 100 + 0.5f).toInt()
    /** Income of a city in percent of the first day. */
    fun income(city: CityState): Int = percent(city.era) + WORK_BONUS * city.works + ARK_BONUS * city.ark
    /** Room in the store in percent. */
    fun room(city: CityState): Int = percent(city.era)
    /** Strength of towers and soldiers on top of the age. */
    fun strength(city: CityState): Float = 1f + 0.01f * WORK_BONUS * city.works + 0.06f * city.ark

    /** One number for how far a ruler has come: age, works and Ark. */
    fun progress(city: CityState): Int = city.era.ordinal * WORKS + city.works + city.ark
    /** All steps from the first day to the launch. */
    val steps get() = (Era.entries.size - 1) * WORKS + ARK_STAGES

    /** A lost siege hurts most when an Ark stands on its pad. */
    internal fun setback(city: CityState, damage: Int): Long =
        if (city.work == null || city.era != Era.CYBERPUNK) 0L else ARK_SETBACK_MS * damage / 100
}

// ---------------------------------------------------------------------------------- weekly events

/** What is special about the last days of a week. */
@Serializable
enum class EventKind(val label: String, val text: String, val rgb: Int) {
    CARAVANS("Treasure Caravans", "Raids and hunts bring twice the coins", 0xFFD34D),
    BLOOD_MOON("Blood Moon", "Warlords come to every hunt, and drop far more", 0xFF4D5E),
    BUILDERS("Master Builders", "Everything is built in half the time", 0x7BD88F),
    JEWEL_RAIN("Jewel Rain", "Raiders carry three times as many jewels", 0xC79BFF),
    WAR_GAMES("War Games", "Attacks bring three times the coins and twice the points", 0xFF9A4D),
    GRAND_MARKET("Grand Market", "The market takes no fee, and every raid brings half as many coins again", 0x7ED8FF),
}

/** What a ruler has done in the event of week [week]. */
@Serializable
data class EventScore(
    val week: Int = -1,
    val points: Int = 0,
    /** Prizes already received. */
    val tier: Int = 0,
    /** Kinds of the items among them, and "coins:N". */
    val prizes: List<String> = emptyList(),
)

object EventRules {
    private const val WEEK_MS = 7 * WorldTime.DAY_MS
    /** Four calm days, then three days of event. */
    private const val CALM_MS = 4 * WorldTime.DAY_MS
    /** Points for each prize. */
    val TIERS = intArrayOf(60, 150, 300, 600)
    const val RAID = 15
    const val HUNT = 5
    const val SIEGE = 40
    const val UPGRADE = 5

    fun week(worldMs: Long, now: Long): Int = ((now - worldMs).coerceAtLeast(0L) / WEEK_MS).toInt()
    fun kind(week: Int): EventKind = EventKind.entries[week % EventKind.entries.size]
    fun startsMs(worldMs: Long, week: Int): Long = worldMs + week * WEEK_MS + CALM_MS
    fun endsMs(worldMs: Long, week: Int): Long = worldMs + (week + 1) * WEEK_MS

    /** The event that is on at [now] in the world of [city], or null. */
    fun at(city: CityState, now: Long): EventKind? {
        if (!city.rules.events || city.worldMs <= 0L || now < city.worldMs) return null
        val week = week(city.worldMs, now)
        return if (now >= startsMs(city.worldMs, week)) kind(week) else null
    }

    /** [city] with [points] for something done at [now], if an event is on. */
    internal fun scored(city: CityState, points: Int, now: Long): CityState {
        if (at(city, now) == null) return city
        val week = week(city.worldMs, now)
        val old = city.fest.takeIf { it.week == week } ?: EventScore(week)
        return city.copy(fest = old.copy(points = old.points + points))
    }

    /** Coins for prize [tier] (1 or 2). */
    fun coins(era: Era, tier: Int): Int = (if (tier == 1) 60 else 150) * (1 + era.ordinal)

    /** The skin that only the best of this event can win. */
    fun skin(kind: EventKind): KeepSkin? = when (kind) {
        EventKind.BLOOD_MOON -> KeepSkin.BLOOD
        EventKind.WAR_GAMES -> KeepSkin.GOLDEN
        else -> null
    }

    /** Hands out every prize that was reached but not given yet. [roll] and [newId] as in [ItemRules.order]. */
    fun reward(city: CityState, items: List<Item>, now: Long, newId: () -> Long, roll: () -> Double): Pair<CityState, List<Item>> {
        var c = city
        var all = items
        while (c.fest.tier < TIERS.size && c.fest.points >= TIERS[c.fest.tier]) {
            val tier = c.fest.tier + 1
            val skin = skin(kind(c.fest.week))?.takeIf { s -> all.none { it.kind == s.kind } }
            val prize = when (tier) {
                1, 2 -> null
                3 -> ItemRules.anyArtifact(roll).kind
                else -> skin?.kind ?: ItemRules.anyJewel(roll).kind
            }
            val coins = if (prize == null) coins(c.era, tier) else 0
            if (prize != null) all = ItemRules.received(c, all, Item(newId(), prize, ItemSource.EVENT, now))
            c = c.copy(coins = c.coins + coins, fest = c.fest.copy(tier = tier, prizes = c.fest.prizes + (prize ?: "coins:$coins")))
        }
        return c to all
    }
}

// ---------------------------------------------------------------------------------- messages

/** One ruler in the race for the Ark. */
@Serializable
data class RulerLine(
    val name: String,
    val era: Era = Era.MEDIEVAL,
    val works: Int = 0,
    val ark: Int = 0,
    val keep: Int = 1,
    val wave: Int = 1,
    /** When the Ark of this ruler leaves, 0 = not yet known. */
    val launchMs: Long = 0,
    val me: Boolean = false,
    val ai: Boolean = false,
)

/** Player -> server: how does the race go in world [worldId]? */
@Serializable @SerialName("sRead")
data class SeasonRead(val worldId: String) : NetMsg()

@Serializable @SerialName("sList")
data class SeasonView(
    val worldId: String,
    /** The best ones, and the player who asks if they are not among them. */
    val rulers: List<RulerLine> = emptyList(),
    val rank: Int = 0,
    val size: Int = 0,
) : NetMsg()
