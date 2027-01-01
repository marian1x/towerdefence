package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Serializable
enum class RivalMission { SCOUT, CONQUER, RAID }

/** What the rival lord is putting the gold into. */
@Serializable
enum class RivalGoal(val label: String) {
    WORKSHOPS("Building workshops and mines"),
    WALLS("Strengthening the walls"),
    ARMY("Gathering an army"),
    LAND("Settling new land"),
    SCHOLARS("Saving for the next age"),
    ARK("Building an Orbital Ark"),
}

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
    fun secondsRemaining(speed: Float): Int = ((route.lastIndex - progress) / (SPEED * speed)).toInt().coerceAtLeast(0)

    companion object {
        internal const val SPEED = 0.38f
    }
}

@Serializable
data class RivalFrontier(
    var age: Era? = null,
    val explored: MutableSet<Int> = linkedSetOf(),
    val captured: MutableSet<Int> = linkedSetOf(),
    /** The key is the captured camp's or ruins' existing POI ID. */
    val bases: MutableMap<Int, Int> = linkedMapOf(),
    var expedition: RivalMarch? = null,
    var raid: RivalMarch? = null,
    var decisionTimer: Float = 0f,
    var seekContactTimer: Float = 0f,
    /** Workshops and mines at the capital: what the income comes from. */
    var workshops: Int = 0,
    /** Finished stages of the rival's own Orbital Ark. */
    var ark: Int = 0,
    var goal: RivalGoal = RivalGoal.WORKSHOPS,
    /** Decisions taken so far; makes the small mistakes of an easy rival repeatable. */
    var turns: Int = 0,
    /** Seconds until another outpost of the player is attacked. */
    var retakeTimer: Float = 0f,
    /** Raids in a row that did the player's Keep no harm. */
    var harmless: Int = 0,
    /** The wave the last raid joined and the Keep's health at that moment. */
    var raidWave: Int = 0,
    var raidKeepHp: Int = 0,
    /** Seconds until this lord may attack another one. */
    var warTimer: Float = 700f,
) {
    fun snapshot() = copy(
        explored = LinkedHashSet(explored), captured = LinkedHashSet(captured), bases = LinkedHashMap(bases),
        expedition = expedition?.copy(), raid = raid?.copy(),
    )
}

/**
 * The rival lord plays by the player's rules: gold comes in, and every few seconds one thing is chosen to spend it on.
 * The [Difficulty] decides how fast the gold flows, how often the rival thinks, how many mistakes it makes and which
 * of the tricks in [Mind] it knows. Several lords also fight each other; the [LordNature] tells them apart.
 */
internal object RivalStrategy {
    private const val BASE_PRICE = 150f
    private const val WAR_SECONDS = 900f
    private val AGE_PRICE = floatArrayOf(0f, 260f, 520f, 1150f, 2300f)
    private val ARK_PRICE = floatArrayOf(4200f, 5600f, 7200f, 9200f, 12000f)

    private class Mind(
        val thinkSeconds: Float,
        /** Size of the errors when choices are weighed. */
        val error: Float,
        /** Watches the player's army and builds walls against it. */
        val watches: Boolean,
        /** How much faster a raid is prepared while the player's soldiers are away or the Keep is damaged. */
        val opportunity: Float,
        /** Seconds between attacks on the player's outposts, 0 = never. */
        val retakeSeconds: Float,
        /** Sends more soldiers when the last raids did no harm. */
        val learns: Boolean,
        /** Seconds without contact before scouts look for the player. */
        val seekSeconds: Float,
    )

    private fun mind(d: Difficulty) = when (d) {
        Difficulty.EASY -> Mind(18f, 0.45f, watches = false, opportunity = 1f, retakeSeconds = 0f, learns = false, seekSeconds = 390f)
        Difficulty.NORMAL -> Mind(12f, 0.15f, watches = true, opportunity = 1.6f, retakeSeconds = 480f, learns = false, seekSeconds = 390f)
        Difficulty.HARD -> Mind(7f, 0f, watches = true, opportunity = 2.5f, retakeSeconds = 270f, learns = true, seekSeconds = 330f)
    }

    /** Gold per second at Standard pace. */
    internal fun income(r: Rival, growth: Float): Float =
        growth * r.era.productionMult * (0.34f + 0.17f * r.frontier.workshops + 0.11f * r.frontier.bases.values.sum() + 0.03f * r.frontier.captured.size)

    fun step(camp: Campaign, dt: Float) {
        for (lord in camp.lords) step(camp, lord, dt)
    }

    /** How much of [goal]'s worth comes from the lord's nature. */
    private fun taste(n: LordNature, goal: RivalGoal): Float = when (n) {
        LordNature.STEADY -> 0f
        LordNature.WARLORD -> if (goal == RivalGoal.ARMY) 0.2f else 0f
        LordNature.BUILDER -> if (goal == RivalGoal.WALLS || goal == RivalGoal.WORKSHOPS) 0.12f else 0f
        LordNature.SCHOLAR -> if (goal == RivalGoal.SCHOLARS || goal == RivalGoal.ARK) 0.1f else 0f
        LordNature.SETTLER -> if (goal == RivalGoal.LAND) 0.1f else 0f
    }

    private fun aggression(n: LordNature) = when (n) {
        LordNature.WARLORD -> 1.35f
        LordNature.BUILDER, LordNature.SCHOLAR -> 0.8f
        else -> 1f
    }

    /** Raids become rarer in a long game, and when several lords share the player. */
    private fun rest(camp: Campaign): Float = camp.settings.tempo.calm * (1f + 0.5f * (camp.lords.size - 1))

    private fun step(camp: Campaign, r: Rival, dt: Float) {
        val f = r.frontier
        if (r.vassal) {
            camp.base.res.gold += Campaign.TRIBUTE_PER_SEC * dt
            return
        }
        val world = camp.world
        val mind = mind(camp.settings.difficulty)
        val growth = camp.settings.difficulty.rivalGrowth
        val progress = growth * dt
        r.gold += income(r, growth) * dt
        // Volunteers and repairs, however the gold is spent.
        if (r.army < armyWish(r)) r.army += 0.05f * progress
        if (r.defense < wallLimit(r)) r.defense += 0.02f * progress
        world.pois.firstOrNull { it.id == r.capital }?.power = r.defense

        if (f.explored.isEmpty()) reveal(world, f, r.homeX, r.homeY, 4)
        f.seekContactTimer += progress
        f.retakeTimer = (f.retakeTimer - dt).coerceAtLeast(0f)
        f.warTimer = (f.warTimer - growth * dt * aggression(r.nature)).coerceAtLeast(0f)
        f.expedition?.let { mission ->
            if (advance(world, f, mission, dt)) {
                if (mission.mission == RivalMission.CONQUER) capture(camp, r, mission)
                f.expedition = null
            }
        }
        if (!r.contact && world.idx(world.home.first, world.home.second) in f.explored) {
            r.contact = true
            r.raidTimer = Campaign.RIVAL_RAID_INTERVAL * 0.58f * rest(camp)
            f.retakeTimer = mind.retakeSeconds * rest(camp)
            world.reveal(r.homeX, r.homeY, 2)
            camp.report("${r.name}'s scouts reached your lands. Watch for raiding parties.", false)
        }
        f.raid?.let { raid ->
            if (advance(world, f, raid, dt)) {
                camp.base.pendingRivalUnits = (camp.base.pendingRivalUnits + raid.units).coerceAtMost(26)
                camp.report("The raid from ${raid.origin} will join the next wave.", false)
                f.raid = null
                f.raidWave = camp.base.wave
                f.raidKeepHp = camp.base.keepHp
            }
        }
        if (mind.learns && f.raidWave > 0 && camp.base.wave > f.raidWave + 1) {
            f.harmless = if (camp.base.keepHp < f.raidKeepHp) 0 else f.harmless + 1
            f.raidWave = 0
        }
        if (r.contact) {
            val haste = (if (exposed(camp)) mind.opportunity else 1f) * (if (r.arkLaunched) 0.5f else 1f) * aggression(r.nature)
            r.raidTimer -= progress * haste
            if (r.raidTimer <= 0f && f.raid == null && r.army >= 30f * (1f + 0.35f * min(f.harmless, 3))) launchRaid(camp, r)
        }
        f.decisionTimer -= dt
        if (f.decisionTimer > 0) return
        f.decisionTimer = mind.thinkSeconds
        f.turns++
        spend(camp, r, mind)
        if (f.expedition == null) f.expedition = explore(camp, r, mind)
    }

    // ------------------------------------------------------------------ what the rival knows

    /** Strength of all soldiers of the player, at home and on the way. */
    private fun playerPower(camp: Campaign, away: Boolean): Float {
        val troops = if (away) camp.expeditions.asSequence().flatMap { it.troops } else null
        val sum = troops?.sumOf { Content.troopPower(it).toDouble() }
            ?: camp.base.troops.sumOf { Content.troopPower(it.toData()).toDouble() }
        return sum.toFloat() * camp.evolution.era.troopPowerMult * camp.evolution.colonyTroopPowerMult
    }

    /** The moment a clever lord waits for: the army is out in the world, or the Keep is badly damaged. */
    private fun exposed(camp: Campaign): Boolean {
        if (camp.base.keepHp * 2 < camp.base.keepMaxHp) return true
        val away = playerPower(camp, away = true)
        return away > 0f && away >= playerPower(camp, away = false) * 0.5f
    }

    // ------------------------------------------------------------------ how the gold is spent

    private fun armyWish(r: Rival) = (80f + 85f * r.era.index) * (if (r.nature == LordNature.WARLORD) 1.25f else 1f)
    private fun wallLimit(r: Rival) = EvolutionContent.rivalEraDefenseFloor(r.era) * 1.5f

    private class Choice(val goal: RivalGoal, val worth: Float, val price: Float, val buy: () -> Unit)

    private fun spend(camp: Campaign, r: Rival, mind: Mind) {
        val tempo = camp.settings.tempo
        val f = r.frontier
        val age = r.era
        val choices = ArrayList<Choice>()
        fun add(goal: RivalGoal, worth: Float, price: Float, buy: () -> Unit) {
            choices += Choice(goal, worth + taste(r.nature, goal) + mind.error * noise(camp.seed + r.capital - 1, f.turns / 4, goal.ordinal), price, buy)
        }

        val halls = 2 + 2 * age.index
        if (f.workshops < halls) add(RivalGoal.WORKSHOPS, 0.95f, 55f * 1.42f.pow(f.workshops)) { f.workshops++ }

        // Walls as high as the age asks for, or as the player's army does.
        val asked = EvolutionContent.rivalEraDefenseFloor(age) * 1.12f
        val threat = if (mind.watches && r.contact) (playerPower(camp, away = false) + playerPower(camp, away = true)) * 1.2f else 0f
        val walls = max(asked, threat).coerceAtMost(wallLimit(r))
        if (r.defense < walls) {
            add(RivalGoal.WALLS, 0.7f + 1.6f * (1f - r.defense / walls), 30f + 22f * age.index) { r.defense = min(walls, r.defense + 10f + 5f * age.index) }
        }
        val army = armyWish(r) * (1f + 0.25f * min(f.harmless, 3))
        if (r.army < army) add(RivalGoal.ARMY, 0.6f + 0.8f * (1f - r.army / army), 26f + 16f * age.index) { r.army += 12f + 5f * age.index }

        landChoice(camp, r)?.let { (price, buy) -> add(RivalGoal.LAND, 0.85f, price, buy) }
        val next = age.next()
        if (next != null) {
            add(RivalGoal.SCHOLARS, 0.72f, AGE_PRICE[next.index] * tempo.lordLength) {
                f.age = next
                r.defense = max(r.defense, EvolutionContent.rivalEraDefenseFloor(next))
                r.army += 15f + 12f * next.index
                if (r.contact) camp.report("${r.name} has reached the ${next.label}.", false)
            }
        } else if (!r.arkLaunched) {
            // Being behind in the race makes the Ark more important than anything but the walls.
            val behind = mind.watches && camp.evolution.arkStage > f.ark
            add(RivalGoal.ARK, if (behind) 1f else 0.72f, ARK_PRICE[f.ark] * tempo.lordLength) {
                f.ark++
                if (r.arkLaunched) camp.report("The Orbital Ark of ${r.name} has left the galaxy before yours! Your own can still follow.", false)
                else camp.report("${r.name} finished stage ${f.ark}/5 of an Orbital Ark. Storm the capital to throw it back.", false)
            }
        }

        val best = choices.maxByOrNull { it.worth } ?: return
        f.goal = best.goal
        if (r.gold < best.price) return
        r.gold -= best.price
        best.buy()
    }

    private fun landChoice(camp: Campaign, r: Rival): Pair<Float, () -> Unit>? {
        val w = camp.world
        val f = r.frontier
        val scale = camp.settings.tempo.sideLength
        if (f.bases.size < EvolutionContent.maxColoniesFor(r.era)) {
            val site = w.pois.filter { it.id in f.captured && it.id !in f.bases }.minByOrNull { w.distanceFromHome(it.x, it.y) }
            if (site != null) return (BASE_PRICE + 65f * f.bases.size) * scale to {
                f.bases[site.id] = 1
                if (w.isExplored(site.x, site.y)) camp.report("${r.name} founded ${camp.rivalBaseName(site.id)}.", false)
            }
        }
        val upgrade = f.bases.minByOrNull { it.value } ?: return null
        if (upgrade.value > r.era.index) return null
        return BASE_PRICE * (upgrade.value + 1) * scale to { f.bases[upgrade.key] = upgrade.value + 1 }
    }

    /** -1 to 1, the same for the same game and moment. */
    private fun noise(seed: Long, turn: Int, salt: Int): Float =
        Rng(seed * 31 + turn * 7919L + salt * 104_729L).let { it.nextFloat(); it.nextFloat() } * 2f - 1f

    // ------------------------------------------------------------------ the world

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

    private fun explore(camp: Campaign, r: Rival, mind: Mind): RivalMarch? {
        val w = camp.world
        val f = r.frontier
        val home = w.idx(r.homeX, r.homeY)
        val origins = listOf(home) + w.pois.filter { it.id in f.bases }.map { w.idx(it.x, it.y) }

        if (!r.contact && f.seekContactTimer >= mind.seekSeconds * camp.settings.tempo.calm * (1f + 0.35f * camp.lords.indexOf(r))) {
            return march(w, origins, w.idx(w.home.first, w.home.second), RivalMission.SCOUT, r.name)
        }

        val power = r.army * r.era.troopPowerMult
        if (mind.retakeSeconds > 0f && r.contact && f.retakeTimer <= 0f && power >= camp.outpostDefense * 1.4f) {
            val target = w.pois.filter { playerOutpost(camp, it) && w.idx(it.x, it.y) in f.explored }
                .minByOrNull { poi -> origins.minOf { distance(it, w.idx(poi.x, poi.y)) } }
            if (target != null) {
                f.retakeTimer = mind.retakeSeconds * rest(camp)
                march(w, origins, w.idx(target.x, target.y), RivalMission.CONQUER, r.name, target.id)?.let {
                    camp.report("${r.name} is marching on your outpost at the ${target.kind.label.lowercase()}.", false)
                    return it
                }
            }
        }

        if (camp.lords.size > 1 && f.warTimer <= 0f) warTarget(camp, r, power)?.let { target ->
            f.warTimer = WAR_SECONDS * camp.settings.tempo.calm
            march(w, origins, w.idx(target.x, target.y), RivalMission.CONQUER, r.name, target.id)?.let { return it }
        }

        val candidate = w.pois.asSequence().filter {
            (it.kind == PoiKind.CAMP || it.kind == PoiKind.RUINS) &&
                !it.cleared && w.idx(it.x, it.y) in f.explored && it.power * 1.15f <= power &&
                (r.contact || w.distanceFromHome(it.x, it.y) >= 15f)
        }.sortedBy { it.power }.firstOrNull()
        if (candidate != null) {
            march(w, origins, w.idx(candidate.x, candidate.y), RivalMission.CONQUER, r.name, candidate.id)?.let { return it }
        }

        // Use the capital's connected land so isolated islands never stall scouting.
        val unknown = camp.rivalReachable.asSequence().filter { target ->
            target !in f.explored && (r.contact || w.distanceFromHome(target % World.W, target / World.W) >= 12f)
        }.minWithOrNull(compareBy<Int> { target -> origins.minOf { distance(it, target) } }
            .thenBy { distance(it, home) }.thenBy { it })
        return unknown?.let { march(w, origins, it, RivalMission.SCOUT, r.name) }
    }

    /** The nearest place of another free lord that looks weak enough: a camp, a city or even the capital. */
    private fun warTarget(camp: Campaign, r: Rival, power: Float): Poi? {
        val w = camp.world
        return w.pois.filter { poi ->
            w.idx(poi.x, poi.y) in r.frontier.explored && camp.lords.any { other ->
                other !== r && !other.vassal && when (poi.id) {
                    in other.frontier.captured -> power >= camp.rivalBaseDefense(poi.id) * 1.2f
                    other.capital -> power >= other.defense * 1.15f
                    else -> false
                }
            }
        }.minByOrNull { abs(it.x - r.homeX) + abs(it.y - r.homeY) }
    }

    /** Two lords fight; the winner takes the place, or a third of the treasure if it is the capital. */
    private fun war(camp: Campaign, r: Rival, other: Rival, poi: Poi) {
        if (other.vassal) return
        val storming = poi.id == other.capital
        val guard = if (storming) other.defense else camp.rivalBaseDefense(poi.id)
        val mult = r.era.troopPowerMult
        val won = r.army * mult >= guard
        r.army = (r.army - guard * (if (won) 0.4f else 0.6f) / mult).coerceAtLeast(0f)
        val seen = camp.world.isExplored(poi.x, poi.y) || (r.contact && other.contact)
        if (!won) {
            if (seen) camp.report("${other.name} beat back an attack by ${r.name}.", true)
            return
        }
        if (storming) {
            val plunder = other.gold * 0.3f
            other.gold -= plunder
            r.gold += plunder
            other.defense *= 0.8f
            other.army *= 0.7f
            if (other.frontier.ark > 0 && !other.arkLaunched) other.frontier.ark--
            if (seen) camp.report("${r.name} stormed the capital of ${other.name}!", true)
        } else {
            other.frontier.captured -= poi.id
            other.frontier.bases -= poi.id
            r.frontier.captured += poi.id
            if (seen) camp.report("${r.name} took a ${poi.kind.label.lowercase()} from ${other.name}.", true)
        }
    }

    /** A place the player has cleared and holds without a city of their own on it. */
    private fun playerOutpost(camp: Campaign, poi: Poi): Boolean =
        (poi.kind == PoiKind.CAMP || poi.kind == PoiKind.RUINS) && poi.cleared && !camp.rivalControls(poi.id) && camp.colonyAt(poi.x, poi.y) == null

    private fun capture(camp: Campaign, rival: Rival, expedition: RivalMarch) {
        val poi = camp.world.pois.firstOrNull { it.id == expedition.targetPoi } ?: return
        if (poi.id in rival.frontier.captured) return
        camp.lords.firstOrNull { it !== rival && (it.capital == poi.id || poi.id in it.frontier.captured) }?.let { return war(camp, rival, it, poi) }
        val power = rival.army * rival.era.troopPowerMult
        if (poi.cleared) {
            // Either the player was faster, or this is an attack on an outpost.
            if (!playerOutpost(camp, poi) || mind(camp.settings.difficulty).retakeSeconds == 0f || !rival.contact) return
            val guard = camp.outpostDefense
            rival.army = (rival.army - guard * 0.4f / rival.era.troopPowerMult).coerceAtLeast(0f)
            if (power < guard) return camp.report("Your outpost held out against ${rival.name}.", true)
            rival.frontier.captured += poi.id
            camp.applyModifiers()
            return camp.report("${rival.name} took your outpost at the ${poi.kind.label.lowercase()}. Send troops to win it back.", false)
        }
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

    private fun launchRaid(camp: Campaign, r: Rival) {
        val w = camp.world
        val f = r.frontier
        val destination = w.idx(w.home.first, w.home.second)
        val origins = w.pois.asSequence().filter { it.id in f.bases }
            .map { w.idx(it.x, it.y) to camp.rivalBaseName(it.id) }.toList()
            .ifEmpty { listOf(w.idx(r.homeX, r.homeY) to "${r.name}'s capital") }
        val most = 10 + 3 * r.era.index
        val units = ((r.army / 24f + r.era.index) * (1f + 0.25f * min(f.harmless, 3))).toInt().coerceIn(3, most)
        for ((origin, name) in origins.sortedBy { distance(it.first, destination) }) {
            val raid = march(w, listOf(origin), destination, RivalMission.RAID, name, units = units) ?: continue
            r.army = (r.army - units * 12f).coerceAtLeast(0f)
            r.raidTimer = (Campaign.RIVAL_RAID_INTERVAL - 20f * r.era.index - 16f * f.bases.size).coerceAtLeast(170f) * rest(camp)
            f.raid = raid
            camp.report("${r.name} sends a raid of $units from $name.", false)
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
