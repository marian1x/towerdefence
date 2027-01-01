package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max

/*
 * The map of an online world.
 *
 * The land is a row of provinces, each with room for [RealmMap.PLOTS] cities and a few camps and ruins. The west
 * gate of a province is the east gate of the one before it. An army needs time for its way: it marches, waits
 * before the walls until its ruler gives the order to attack, and marches home. Everybody can see it on the road.
 */

/** One part of an online world. The server and every phone build the same one from its [seed]. */
class Province(val seed: Long) {
    val world = World(seed)
    /** Cells of the cities, see [World.idx]. */
    val plots: List<Int>
    /** Camps and ruins. */
    val wilds: List<Poi>
    /** Where the beasts settle, see [Bosses]. */
    val lair: Int
    val westGate = world.idx(world.home.first, world.home.second)
    val eastGate = world.idx(world.rivalHome.first, world.rivalHome.second)

    init {
        val rng = Rng(seed * 31 + 7)
        val land = world.reachableFrom(world.home.first, world.home.second)
            .filter { it % World.W in 2..World.W - 3 && it / World.W in 2..World.H - 3 && RealmMap.apart(it, westGate) >= 4 && RealmMap.apart(it, eastGate) >= 4 }
            .toMutableList()
        for (i in land.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            land[i] = land[j].also { land[j] = land[i] }
        }
        val chosen = ArrayList<Int>()
        for (gap in intArrayOf(6, 5, 4, 3, 2)) for (cell in land) {
            if (chosen.size < RealmMap.PLOTS && chosen.all { RealmMap.apart(it, cell) >= gap }) chosen += cell
        }
        plots = chosen
        for (cell in chosen) for (dy in -1..1) for (dx in -1..1) {
            world.terrain[world.idx(cell % World.W + dx, cell / World.W + dy)] = Terrain.GRASS
        }
        world.pois.removeAll { p ->
            val cell = world.idx(p.x, p.y)
            (p.kind != PoiKind.CAMP && p.kind != PoiKind.RUINS) || chosen.any { RealmMap.apart(it, cell) < 2 }
        }
        wilds = world.pois.toList()
        // The lair lies as far away from everybody as possible.
        val others = chosen + wilds.map { world.idx(it.x, it.y) } + listOf(westGate, eastGate)
        lair = land.filter { it !in others }.maxBy { cell -> others.minOf { RealmMap.apart(it, cell) } }
        for (dy in -1..1) for (dx in -1..1) world.terrain[world.idx(lair % World.W + dx, lair / World.W + dy)] = Terrain.GRASS
        world.explored.fill(true)
    }

    /** Cells from [from] to [to], both included. */
    fun way(from: Int, to: Int): List<Int> =
        world.path(from % World.W, from / World.W, to % World.W, to / World.W) ?: listOf(from, to)
}

/** A place in the world: a cell of a province. */
data class Spot(val province: Int, val cell: Int)

object RealmMap {
    const val PLOTS = 16

    /** The seed of province [n] in a world whose land grows from [worldSeed]. */
    fun seed(worldSeed: Long, n: Int): Long = worldSeed * 1_000_003L + n * 7_919L + 17L

    internal fun apart(a: Int, b: Int): Int = max(abs(a % World.W - b % World.W), abs(a / World.W - b / World.W))

    /** One province on the way of an army: it enters at [from] and leaves, or arrives, at [to]. */
    class Leg(val province: Int, val from: Int, val to: Int, val steps: Int)

    /** The whole way from [a] to [b]. */
    fun legs(a: Spot, b: Spot, province: (Int) -> Province): List<Leg> {
        val step = if (b.province >= a.province) 1 else -1
        val out = ArrayList<Leg>()
        var n = a.province
        var cell = a.cell
        while (true) {
            val p = province(n)
            val end = if (n == b.province) b.cell else if (step > 0) p.eastGate else p.westGate
            out += Leg(n, cell, end, p.way(cell, end).size - 1)
            if (n == b.province) return out
            n += step
            cell = province(n).let { if (step > 0) it.westGate else it.eastGate }
        }
    }
}

// ---------------------------------------------------------------------------------- armies on the road

/** The army of a ruler outside their city. Its soldiers can't defend the city meanwhile. */
@Serializable
data class CityMarch(
    val id: String,
    /** Where to, see [SiegeTarget.ref] and [Wilds.ref]. */
    val ref: String,
    val name: String,
    val troops: List<TroopData> = emptyList(),
    val leftMs: Long,
    val arriveMs: Long,
    /** On the way home since [turnMs], there at [homeMs]; 0 = not yet. */
    val turnMs: Long = 0,
    val homeMs: Long = 0,
    /** Strikes back at somebody who attacked this city. */
    val revenge: Boolean = false,
) {
    val returning: Boolean get() = homeMs > 0
    fun arrived(now: Long): Boolean = !returning && now >= arriveMs

    /** The army turns around at [now]; the way home is twice as fast. */
    fun turned(now: Long): CityMarch = if (returning) this else copy(
        turnMs = maxOf(now, leftMs), homeMs = maxOf(now, leftMs) + (minOf(now, arriveMs) - leftMs).coerceAtLeast(0L) / 2,
    )
}

object MarchRules {
    /** An army without orders waits this long before the walls and then goes home. */
    const val WAIT_MS = 30 * 60_000L

    /** Before the lair of a beast an army waits longer, until its allies are there. */
    fun waitMs(ref: String): Long = if (Bosses.isBoss(ref)) Bosses.GATHER_MS else WAIT_MS

    private const val STEP_MS = 10_000L

    /** How long an army needs for [steps] cells. */
    fun travelMs(steps: Int, rules: WorldRules): Long = (steps * STEP_MS * 100 / rules.marchSpeed).coerceAtLeast(5_000L)

    /** The same for the army of [city], which may have the wind behind it. */
    fun travelMs(steps: Int, city: CityState): Long = travelMs(steps, city.rules) / (if (city.blessed(Blessing.WIND)) 2 else 1)

    fun leave(city: CityState, id: String, ref: String, name: String, travelMs: Long, revenge: Boolean, now: Long): CityState =
        city.copy(troops = emptyList(), march = CityMarch(id, ref, name, city.troops, now, now + travelMs, revenge = revenge))

    /** The army as it is at [now]: it gives up waiting, and it comes home. */
    internal fun at(city: CityState, now: Long): CityState {
        var m = city.march ?: return city
        if (city.siege != null) return city
        if (!m.returning) {
            val patience = m.arriveMs + waitMs(m.ref)
            if (now < patience) return city
            m = m.turned(patience)
        }
        return if (m.homeMs <= now) home(city) else if (m === city.march) city else city.copy(march = m)
    }

    /** Everybody is at home at once. */
    fun home(city: CityState): CityState = city.march?.let { city.copy(troops = city.troops + it.troops, march = null) } ?: city
}

// ---------------------------------------------------------------------------------- camps and ruins

/** What the server remembers about a camp or a ruin that somebody has taken before. */
@Serializable
data class WildState(val level: Int, /** Empty until then. */ val backMs: Long)

/** Camps of marauders and haunted ruins: every ruler may attack them, and after a while new ones move in. */
object Wilds {
    private const val PREFIX = "wild-"

    fun ref(province: Int, poi: Int): String = "$PREFIX$province-$poi"
    fun isWild(ref: String): Boolean = ref.startsWith(PREFIX)
    /** Province and number of the place, or null. */
    fun parse(ref: String): Pair<Int, Int>? = ref.takeIf(::isWild)?.removePrefix(PREFIX)?.split('-')?.takeIf { it.size == 2 }
        ?.let { (a, b) -> (a.toIntOrNull() ?: return null) to (b.toIntOrNull() ?: return null) }

    fun name(kind: PoiKind): String = if (kind == PoiKind.CAMP) "Marauder Camp" else "Haunted Ruins"

    /** How strong a place is before anybody has been there. */
    fun firstLevel(seed: Long, poi: Int): Int = 1 + Rng(seed + poi * 101L).nextInt(3)

    /** How long a place stays empty. */
    fun restMs(kind: PoiKind): Long = (if (kind == PoiKind.CAMP) 6 else 12) * CityRules.HOUR_MS

    fun loot(kind: PoiKind, level: Int): Cost =
        if (kind == PoiKind.CAMP) Cost(140, 90, 70) * level.toFloat() else Cost(60, 30, 50) * level.toFloat()

    fun coins(kind: PoiKind, level: Int): Int = (if (kind == PoiKind.CAMP) 3 else 7) * level

    /** The place as a ruler with a Keep of about [level] would have built it. */
    fun fort(kind: PoiKind, level: Int, seed: Long, rules: WorldRules = WorldRules()): CityState {
        val keep = level.coerceIn(1, CityRules.MAX_KEEP)
        return hideout(
            if (kind == PoiKind.CAMP) listOf("archer", "archer", "catapult", "ballista") else listOf("frost", "archer", "ballista", "archer"), keep * 4,
            if (kind == PoiKind.CAMP) List(keep * 3) { if (it % 3 == 2) "bowman" else if (keep >= 4 && it % 3 == 1) "knight" else "swordsman" } else emptyList(),
            level, seed, rules,
        )
    }

    /** A place with up to [towers] towers of these [kinds] along the ways, and [guards] around its Keep. */
    internal fun hideout(kinds: List<String>, towers: Int, guards: List<String>, level: Int, seed: Long, rules: WorldRules = WorldRules()): CityState {
        val keep = level.coerceIn(1, CityRules.MAX_KEEP)
        val era = Era.entries.first { CityRules.maxKeep(it) >= keep }
        val plenty = 100_000 * CityRules.HOUR_MS
        val empty = CityRules.newCity(seed, 0, rules).copy(gold = plenty, wood = plenty, stone = plenty, keepLevel = keep, era = era, shieldMs = 0)
        val game = CityRules.plan(empty)
        val ways = game.gates.flatMap { (x, y) -> game.tracePathFrom(x, y) }.map { it.first.toInt() to it.second.toInt() }.toSet()
        val rng = Rng(seed + level)
        val near = (0 until game.width * game.height).map { it % game.width to it / game.width }
            .filter { c -> c !in ways && ways.any { max(abs(it.first - c.first), abs(it.second - c.second)) <= 2 } }
            .map { c -> c to ways.count { max(abs(it.first - c.first), abs(it.second - c.second)) <= 3 } + rng.nextFloat() * 8f }
            .sortedByDescending { it.second }.map { it.first }
        val wanted = minOf(towers, CityRules.maxBuildings(keep))
        var built = 0
        for ((x, y) in near) {
            if (built == wanted) break
            if (game.execute(Command.Place(kinds[built % kinds.size], x, y)) is CommandResult.Ok) built++
        }
        val towerLevel = keep.coerceAtMost(5)
        return SiegeRules.fort(
            empty.copy(
                structures = game.toSave().structures.map { it.copy(level = towerLevel) },
                troops = guards.map { TroopData(it, 1f) },
            ),
        )
    }
}

// ---------------------------------------------------------------------------------- what the phone sees

/** A city on the map. */
@Serializable
data class MapCity(
    val ref: String,
    val name: String,
    val plot: Int,
    val keep: Int,
    val era: Era = Era.MEDIEVAL,
    val skin: String? = null,
    val strength: Int = 0,
    val towers: Int = 0,
    val soldiers: Int = 0,
    val loot: Cost = Cost(),
    val shieldMs: Long = 0,
    /** Who attacks this city right now. */
    val besieger: String? = null,
    val ai: Boolean = false,
    val me: Boolean = false,
    /** Why it can't be attacked, or null. */
    val refusal: String? = null,
    /** Short name of this ruler's alliance, and whether it is the player's own. */
    val tag: String = "",
    val ally: Boolean = false,
    val bonded: Boolean = false,
)

/** A camp or a ruin on the map. */
@Serializable
data class MapWild(
    val ref: String,
    val kind: PoiKind,
    val cell: Int,
    val level: Int,
    val strength: Int = 0,
    val loot: Cost = Cost(),
    val coins: Int = 0,
    /** Empty until then. */
    val backMs: Long = 0,
    val besieger: String? = null,
)

/** An army on the map. In this province it walks from [from] to [to], which is the part [a]..[b] of its whole way. */
@Serializable
data class MapMarch(
    val id: String,
    val name: String,
    val goal: String,
    val from: Int,
    val to: Int,
    val a: Float = 0f,
    val b: Float = 1f,
    val leftMs: Long,
    val arriveMs: Long,
    val turnMs: Long = 0,
    val homeMs: Long = 0,
    val era: Era = Era.MEDIEVAL,
    /** Up to three kinds of soldiers, and how many there are in all. */
    val kinds: List<String> = emptyList(),
    val soldiers: Int = 0,
    val me: Boolean = false,
    /** On its way to the city of the player who looks at the map. */
    val hostile: Boolean = false,
    val besieging: Boolean = false,
    /** An army of the player's own alliance. */
    val ally: Boolean = false,
) {
    val returning: Boolean get() = homeMs > 0

    /** How far between [from] (0) and [to] (1) the army is at [now], or null if it isn't in this province. */
    fun place(now: Long): Float? {
        fun part(t: Long, start: Long, end: Long) = if (end <= start) 1f else ((t - start).toDouble() / (end - start)).coerceIn(0.0, 1.0).toFloat()
        val s = if (!returning) part(now, leftMs, arriveMs) else {
            if (now >= homeMs) return null
            part(turnMs, leftMs, arriveMs) * (1f - part(now, turnMs, homeMs))
        }
        if (s < a || s > b) return null
        return if (b <= a) 1f else (s - a) / (b - a)
    }
}

/** Player -> server: show me the map. [province] -1 = where my own city stands. */
@Serializable @SerialName("mapRead")
data class MapRead(val worldId: String, val province: Int = -1) : NetMsg()

@Serializable @SerialName("map")
data class MapView(
    val worldId: String,
    val nowMs: Long,
    val seed: Long = 0,
    val province: Int = 0,
    val provinces: Int = 1,
    /** Where the player's own city stands. */
    val home: Int = 0,
    /** Cells an army of the player walks before it enters this province; 0 in their own. */
    val gateSteps: Int = 0,
    val cities: List<MapCity> = emptyList(),
    val wilds: List<MapWild> = emptyList(),
    val marches: List<MapMarch> = emptyList(),
    val boss: MapBoss? = null,
) : NetMsg()

/** An army that marches toward the city of the player who is told about it. */
@Serializable
data class Incoming(val name: String, val arriveMs: Long, val soldiers: Int = 0)
