package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Serializable
enum class RivalMission { SCOUT, CONQUER, RAID }

@Serializable
data class RivalMarch(
    val mission: RivalMission,
    val route: List<Int>,
    val origin: String,
    val targetPoi: Int = 0,
    val units: Int = 0,
    var progress: Float = 0f,
) {
    val cell: Int get() = route[progress.toInt().coerceIn(0, route.lastIndex)]
    fun secondsRemaining(pace: Pace): Int = ((route.lastIndex - progress) / (SPEED * pace.mult)).toInt().coerceAtLeast(0)

    companion object {
        internal const val SPEED = 0.38f
    }
}

@Serializable
data class RivalFrontier(
    var age: Era? = null,
    var research: Float = 0f,
    val explored: MutableSet<Int> = linkedSetOf(),
    val captured: MutableSet<Int> = linkedSetOf(),
    /** The key is the captured camp's or ruins' existing POI ID. */
    val bases: MutableMap<Int, Int> = linkedMapOf(),
    var expedition: RivalMarch? = null,
    var raid: RivalMarch? = null,
    var decisionTimer: Float = 0f,
    var seekContactTimer: Float = 0f,
) {
    fun snapshot() = copy(
        explored = LinkedHashSet(explored), captured = LinkedHashSet(captured), bases = LinkedHashMap(bases),
        expedition = expedition?.copy(), raid = raid?.copy(),
    )
}

internal object RivalStrategy {
    private const val BASE_PRICE = 150f

    fun step(camp: Campaign, dt: Float) {
        val r = camp.rival
        val f = r.frontier
        if (r.vassal) {
            camp.base.res.gold += Campaign.TRIBUTE_PER_SEC * dt
            return
        }
        val world = camp.world
        val growth = camp.settings.difficulty.rivalGrowth
        val bases = f.bases.values.sum()
        val progress = growth * dt
        r.defense += (0.055f + 0.008f * bases) * progress
        r.army += (0.18f + 0.025f * bases) * progress
        r.gold += (0.32f + 0.10f * bases) * progress
        r.era.next()?.let { next ->
            f.research += progress * (1f + 0.08f * bases)
            if (f.research >= 220f + 125f * r.era.index) {
                f.research = 0f
                f.age = next
                r.defense = max(r.defense, EvolutionContent.rivalEraDefenseFloor(next))
                r.army += 15f + 12f * next.index
                if (r.contact) camp.report("${r.name} has reached the ${next.label}.", false)
            }
        }
        world.rivalPoi().power = r.defense

        if (f.explored.isEmpty()) reveal(world, f, world.rivalHome.first, world.rivalHome.second, 4)
        f.seekContactTimer += progress
        f.expedition?.let { mission ->
            if (advance(world, f, mission, dt)) {
                if (mission.mission == RivalMission.CONQUER) capture(camp, mission)
                f.expedition = null
            }
        }
        if (!r.contact && world.idx(world.home.first, world.home.second) in f.explored) {
            r.contact = true
            r.raidTimer = Campaign.RIVAL_RAID_INTERVAL * 0.58f
            world.reveal(world.rivalHome.first, world.rivalHome.second, 2)
            camp.report("${r.name}'s scouts reached your lands. Watch for raiding parties.", false)
        }
        f.raid?.let { raid ->
            if (advance(world, f, raid, dt)) {
                camp.base.pendingRivalUnits = (camp.base.pendingRivalUnits + raid.units).coerceAtMost(26)
                camp.report("The raid from ${raid.origin} will join the next wave.", false)
                f.raid = null
            }
        }
        if (r.contact) {
            r.raidTimer -= progress
            if (r.raidTimer <= 0f && f.raid == null && r.army >= 30f) launchRaid(camp)
        }
        if (f.expedition != null) return
        f.decisionTimer -= dt
        if (f.decisionTimer > 0) return
        f.decisionTimer = 12f
        plan(camp)
    }

    private fun advance(world: World, frontier: RivalFrontier, march: RivalMarch, dt: Float): Boolean {
        val previous = march.cell
        march.progress = min(march.route.lastIndex.toFloat(), march.progress + RivalMarch.SPEED * dt)
        val current = march.cell
        if (current != previous) reveal(world, frontier, current % World.W, current / World.W, 2)
        return march.progress >= march.route.lastIndex
    }

    private fun reveal(world: World, frontier: RivalFrontier, cx: Int, cy: Int, radius: Int) {
        for (y in cy - radius..cy + radius) for (x in cx - radius..cx + radius) {
            if (world.inBounds(x, y) && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius + radius) {
                frontier.explored += world.idx(x, y)
            }
        }
    }

    private fun plan(camp: Campaign) {
        val w = camp.world
        val r = camp.rival
        val f = r.frontier
        val age = r.era
        val home = w.idx(w.rivalHome.first, w.rivalHome.second)
        val origins = listOf(home) + w.pois.filter { it.id in f.bases }.map { w.idx(it.x, it.y) }

        if (!r.contact && f.seekContactTimer >= 390f) {
            f.expedition = march(w, origins, w.idx(w.home.first, w.home.second), RivalMission.SCOUT, r.name)
            return
        }

        val limit = EvolutionContent.maxColoniesFor(age)
        val candidate = w.pois.asSequence().filter {
            (it.kind == PoiKind.CAMP || it.kind == PoiKind.RUINS) &&
                !it.cleared && w.idx(it.x, it.y) in f.explored && it.power * 1.15f <= r.army * age.troopPowerMult &&
                (r.contact || w.distanceFromHome(it.x, it.y) >= 15f)
        }.sortedBy { it.power }.firstOrNull()
        if (candidate != null) {
            f.expedition = march(w, origins, w.idx(candidate.x, candidate.y), RivalMission.CONQUER, r.name, candidate.id)
            if (f.expedition != null) return
        }

        if (f.bases.size < limit && r.gold >= BASE_PRICE + 65f * f.bases.size) {
            val site = w.pois.filter { it.id in f.captured && it.id !in f.bases }
                .minByOrNull { w.distanceFromHome(it.x, it.y) }
            if (site != null) {
                r.gold -= BASE_PRICE + 65f * f.bases.size
                f.bases[site.id] = 1
                if (w.isExplored(site.x, site.y)) camp.report("${r.name} founded ${camp.rivalBaseName(site.id)}.", false)
                return
            }
        }
        val upgrade = f.bases.minByOrNull { it.value }
        if (upgrade != null && upgrade.value < age.index + 1 && r.gold >= BASE_PRICE * (upgrade.value + 1)) {
            r.gold -= BASE_PRICE * (upgrade.value + 1)
            f.bases[upgrade.key] = upgrade.value + 1
            return
        }

        // Use the capital's connected land so isolated islands never stall scouting.
        val unknown = camp.rivalReachable.asSequence().filter { target ->
            target !in f.explored && (r.contact || w.distanceFromHome(target % World.W, target / World.W) >= 12f)
        }.minWithOrNull(compareBy<Int> { target -> origins.minOf { distance(it, target) } }
            .thenBy { distance(it, home) }.thenBy { it })
        f.expedition = unknown?.let { march(w, origins, it, RivalMission.SCOUT, r.name) }
    }

    private fun capture(camp: Campaign, expedition: RivalMarch) {
        val poi = camp.world.pois.firstOrNull { it.id == expedition.targetPoi } ?: return
        if (poi.cleared) return // A player can arrive before the rival.
        val rival = camp.rival
        val power = rival.army * rival.era.troopPowerMult
        if (power < poi.power) {
            rival.army *= 0.85f
            return
        }
        rival.army = (rival.army - poi.power * 0.42f / rival.era.troopPowerMult).coerceAtLeast(0f)
        rival.gold += poi.loot.gold + poi.loot.wood * 0.4f + poi.loot.stone * 0.4f
        rival.frontier.captured += poi.id
        poi.cleared = true
        if (camp.world.isExplored(poi.x, poi.y)) camp.report("${rival.name} conquered a ${poi.kind.label.lowercase()}.", false)
    }

    private fun launchRaid(camp: Campaign) {
        val w = camp.world
        val r = camp.rival
        val f = r.frontier
        val destination = w.idx(w.home.first, w.home.second)
        val origins = w.pois.asSequence().filter { it.id in f.bases }
            .map { w.idx(it.x, it.y) to camp.rivalBaseName(it.id) }.toList()
            .ifEmpty { listOf(w.idx(w.rivalHome.first, w.rivalHome.second) to "${r.name}'s capital") }
        val units = (r.army / 24f + r.era.index).toInt().coerceIn(3, 10 + 3 * r.era.index)
        for ((origin, name) in origins.sortedBy { distance(it.first, destination) }) {
            val raid = march(w, listOf(origin), destination, RivalMission.RAID, name, units = units) ?: continue
            r.army = (r.army - units * 12f).coerceAtLeast(0f)
            r.raidTimer = (Campaign.RIVAL_RAID_INTERVAL - 20f * r.era.index - 16f * f.bases.size).coerceAtLeast(170f)
            f.raid = raid
            camp.report("An enemy raid of $units is marching from $name.", false)
            return
        }
    }

    private fun march(
        world: World, origins: List<Int>, target: Int, kind: RivalMission, name: String, poi: Int = 0, units: Int = 0,
    ): RivalMarch? {
        val start = origins.minBy { distance(it, target) }
        val route = world.path(start % World.W, start / World.W, target % World.W, target / World.W) ?: return null
        return RivalMarch(kind, route, name, poi, units)
    }

    private fun distance(a: Int, b: Int): Int = abs(a % World.W - b % World.W) + abs(a / World.W - b / World.W)
}
