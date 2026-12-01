package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@Serializable
data class CampaignSettings(
    val lordName: String = "Lord of the Keep",
    val difficulty: Difficulty = Difficulty.NORMAL,
    val pace: Pace = Pace.STANDARD,
)

@Serializable
data class Expedition(
    val id: Int,
    val targetPoi: Int,
    val troops: MutableList<TroopData>,
    var path: List<Int>,
    /** Position along the path in cells (fractional). */
    var progress: Float = 0f,
    var returning: Boolean = false,
    var loot: Cost = Cost(),
    /** Multiplayer: slot of the player who sent it (0 in single-player). */
    val owner: Int = 0,
    /** Multiplayer: slot of the player whose capital is attacked / reinforced, or -1. */
    val targetPlayer: Int = -1,
    /** Multiplayer: waiting at an enemy capital while the assault is fought out in their base. */
    var besieging: Boolean = false,
)

@Serializable
data class Rival(
    val name: String,
    var defense: Float = 160f,
    var army: Float = 40f,
    var gold: Float = 200f,
    /** How far (in world cells) the rival has explored from its capital. */
    var explored: Float = 3f,
    var contact: Boolean = false,
    var raidTimer: Float = 0f,
    var defeats: Int = 0,
    var vassal: Boolean = false,
)

@Serializable
data class PoiState(val id: Int, val cleared: Boolean, val power: Float, val loot: Cost)

@Serializable
data class CampaignSave(
    val version: Int = 4,
    val seed: Long,
    val settings: CampaignSettings,
    val base: SaveData,
    val explored: String,
    val pois: List<PoiState>,
    val expeditions: List<Expedition>,
    val rival: Rival,
    val worldTime: Float,
    val nextId: Int,
    val evolution: EvolutionState = EvolutionState(),
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): CampaignSave = json.decodeFromString(serializer(), text)
    }
}

/**
 * A whole single-player Evolution game: the base (tower defense), the world map with expeditions,
 * multi-era progression (Medieval → Cyberpunk → Orbital Ark), and the rival AI lord.
 * Everything advances in fixed steps from [step]; time is completely paused while the app is closed.
 */
class Campaign(val seed: Long, settings: CampaignSettings, initialGalaxy: Int = 1) {
    var settings = settings
        private set
    val base = BaseGame(seed)
    val world = World(seed xor 0x5DEECE66DL)
    val expeditions = ArrayList<Expedition>()
    var rival = Rival(name = RIVAL_NAMES[((seed ushr 3) % RIVAL_NAMES.size).toInt()])
        private set
    var evolution = EvolutionState(galaxy = initialGalaxy.coerceAtLeast(1))
        private set
    var worldTime = 0f
        private set
    private var nextId = 1
    private val rng = Rng(seed * 31 + 7)

    companion object {
        val RIVAL_NAMES = listOf("Baron Grimwald", "Lady Morwen", "Count Varek", "Duke Halvard", "Queen Sabeth")
        /** World cells per second for marching troops at Standard pace. */
        const val MARCH_SPEED = 0.45f
        /** Seconds of play (Standard pace, Normal difficulty) before the rival's scouts reach your lands. */
        const val CONTACT_SECONDS = 30f * 60f
        const val RIVAL_RAID_INTERVAL = 6f * 60f
        const val TRIBUTE_PER_SEC = 0.35f
    }

    init {
        applyModifiers()
    }

    val distanceToRival: Float
        get() {
            val dx = (world.rivalHome.first - world.home.first).toFloat()
            val dy = (world.rivalHome.second - world.home.second).toFloat()
            return sqrt(dx * dx + dy * dy)
        }

    fun updateSettings(s: CampaignSettings) {
        settings = s
        applyModifiers()
    }

    private fun applyModifiers() {
        val clearedCamps = world.pois.count { it.kind == PoiKind.CAMP && it.cleared }
        evolution.outposts = world.pois.count { (it.kind == PoiKind.CAMP || it.kind == PoiKind.RUINS) && it.cleared }
        base.hpModifier = settings.difficulty.raidHp * max(0.7f, 1f - 0.03f * clearedCamps)
        base.applyEvolution(evolution.era, evolution.extraDefenseMult)
        base.colonyArmyBonus = evolution.colonyArmyCapBonus
        base.productionMult = settings.pace.mult * evolution.totalIncomeMult
        val mySlot = mp?.mySlot ?: 0
        base.awayTroops = expeditions.sumOf { if (it.owner == mySlot) it.troops.size else 0 }
    }

    // -------------------------------------------------------------- simulation

    fun step() {
        base.step()
        if (mp != null) return // the shared realm is simulated by the match host
        val dt = BaseGame.DT * settings.pace.mult
        worldTime += dt
        // Use the same per-minute unit as BaseGame.produce() so colonies & outposts stay balanced with the Keep.
        val externalMult = (dt / 60f) * evolution.colonyBaseIncomeMult
        if (evolution.outposts > 0) {
            base.res.addScaled(EvolutionContent.OUTPOST_PER_MINUTE, evolution.outposts * externalMult)
        }
        for (col in evolution.colonies) {
            base.res.addScaled(EvolutionContent.colonyPerMinute(col.focus, col.level), externalMult)
        }
        stepExpeditions(dt)
        stepRival(dt)
    }

    // -------------------------------------------------------------- multiplayer

    /** This phone's view of a multiplayer realm (null in single-player). */
    class MpView(val setup: MatchSetup, val mySlot: Int) {
        var players: List<MpPlayer> = setup.players
        val mode get() = setup.mode
        val me get() = players[mySlot]
        val other get() = players.firstOrNull { it.slot != mySlot }
        fun isOpponent(slot: Int) = mode == MatchMode.VERSUS && slot != mySlot && !setup.allied(mySlot, slot)
    }

    var mp: MpView? = null
        private set

    /** Turns this (fresh) campaign into this phone's side of a match. */
    fun setupMultiplayer(setup: MatchSetup, mySlot: Int) {
        val view = MpView(setup, mySlot)
        mp = view
        MatchRules.prepareWorld(world, setup)
        val me = setup.players[mySlot]
        val other = setup.players.first { it.slot != mySlot }
        world.home = me.home
        world.explored.fill(false)
        world.reveal(me.homeX, me.homeY, 5)
        when {
            setup.realmFormat != null -> for (p in setup.players) if (p.slot != mySlot) {
                world.reveal(p.homeX, p.homeY, if (setup.allied(mySlot, p.slot)) 5 else 2)
            }
            setup.mode == MatchMode.VERSUS -> {
                // The rival landmark becomes the opponent's capital in phone-hosted Versus.
                world.rivalHome = other.home
                world.pois.firstOrNull { it.kind == PoiKind.RIVAL_CAPITAL }?.let { it.x = other.homeX; it.y = other.homeY }
                rival = Rival(name = other.name, defense = other.defense, contact = true)
            }
            else -> {
                world.allyHome = other.home
                if (setup.mode == MatchMode.COOP) world.reveal(other.homeX, other.homeY, 3)
            }
        }
        expeditions.clear()
        applyModifiers()
    }

    /** Applies the host's realm snapshot. */
    fun applySnapshot(s: NetMsg.Snapshot) {
        val view = mp ?: return
        view.players = s.players
        for (ps in s.pois) world.pois.firstOrNull { it.id == ps.id }?.let {
            it.cleared = ps.cleared
            it.power = ps.power
            it.loot = ps.loot
        }
        expeditions.clear()
        expeditions += s.expeditions
        worldTime = s.worldTime
        for (e in s.expeditions) {
            if (view.isOpponent(e.owner)) continue
            val cell = e.path[e.progress.toInt().coerceIn(0, e.path.size - 1)]
            world.reveal(cell % World.W, cell / World.W, 2)
        }
        if (view.mode == MatchMode.VERSUS) {
            val o = view.other
            if (o != null) rival = rival.copy(name = o.name, defense = o.defense, contact = true)
            world.pois.firstOrNull { it.kind == PoiKind.RIVAL_CAPITAL }?.power = rival.defense
        } else {
            s.rival?.let { rival = it }
            world.pois.firstOrNull { it.kind == PoiKind.RIVAL_CAPITAL }?.power = rival.defense
        }
        applyModifiers()
    }

    /** Validates a march order and takes the soldiers out of the base (multiplayer: the host moves them). */
    fun takeArmy(counts: Map<String, Int>): Pair<List<TroopData>?, String?> {
        if (counts.values.none { it > 0 }) return null to "Choose at least one soldier"
        val garrison = base.garrison()
        if (counts.any { (id, n) -> n !in 0..(garrison[id] ?: 0) }) return null to "Invalid soldier count"
        return base.takeTroops(counts) to null
    }

    private fun report(text: String, good: Boolean) {
        base.events += GameEvent.Report(text, good)
    }

    private fun stepExpeditions(dt: Float) {
        val it = expeditions.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val last = (e.path.size - 1).toFloat()
            e.progress = min(last, e.progress + MARCH_SPEED * dt)
            val cell = e.path[e.progress.toInt().coerceIn(0, e.path.size - 1)]
            world.reveal(cell % World.W, cell / World.W, 2)
            if (e.progress < last) continue
            if (!e.returning) {
                arrive(e)
                if (e.troops.isEmpty()) {
                    it.remove()
                    applyModifiers()
                    continue
                }
                e.returning = true
                e.path = e.path.reversed()
                e.progress = 0f
            } else {
                base.returnTroops(e.troops)
                base.res.add(e.loot)
                val lootText = lootText(e.loot)
                report("Your army is home${if (lootText.isNotEmpty()) " with $lootText" else ""}.", true)
                it.remove()
                applyModifiers()
            }
        }
    }

    private fun arrive(e: Expedition) {
        val poi = world.pois.firstOrNull { it.id == e.targetPoi } ?: return
        if (poi.cleared && poi.kind != PoiKind.RIVAL_CAPITAL) {
            report("${poi.kind.label} was already empty. Marching home.", false)
            return
        }
        when (poi.kind) {
            PoiKind.CACHE -> {
                e.loot = e.loot + poi.loot
                poi.cleared = true
                report("Supplies found: ${lootText(poi.loot)}!", true)
            }
            PoiKind.CAMP, PoiKind.RUINS -> {
                val (won, lost) = battle(e.troops, poi.power)
                if (won) {
                    e.loot = e.loot + poi.loot
                    poi.cleared = true
                    report("${poi.kind.label} conquered! Lost $lost soldiers. Loot: ${lootText(poi.loot)}.", true)
                } else {
                    report("Defeated at the ${poi.kind.label.lowercase()}. Lost $lost soldiers.", false)
                }
            }
            PoiKind.RIVAL_CAPITAL -> {
                val (won, lost) = battle(e.troops, rival.defense)
                if (won) {
                    val plunder = rival.gold * 0.4f
                    rival.gold -= plunder
                    rival.defense *= 0.6f
                    rival.army *= 0.5f
                    rival.defeats++
                    e.loot = e.loot + Cost(plunder.toInt(), 40, 40)
                    if (rival.defeats >= 3 && !rival.vassal) {
                        rival.vassal = true
                        report("${rival.name} bends the knee and becomes your vassal! Tribute will flow to you.", true)
                    } else {
                        report("You stormed ${rival.name}'s capital (victory ${rival.defeats}/3)! Lost $lost soldiers.", true)
                    }
                } else {
                    report("The assault on ${rival.name}'s capital failed. Lost $lost soldiers.", false)
                }
            }
        }
        applyModifiers()
    }

    /** Auto-resolved battle. Mutates [troops] (wounds and deaths). Returns (won, soldiers lost). */
    fun battle(troops: MutableList<TroopData>, defense: Float): Pair<Boolean, Int> {
        val attack = troops.sumOf { Content.troopPower(it).toDouble() }.toFloat() *
            evolution.era.troopPowerMult * evolution.colonyTroopPowerMult
        val ratio = attack / max(1f, defense) * rng.range(0.85f, 1.15f)
        val won = ratio >= 1f
        val lossFraction = if (won) min(0.8f, 0.4f / ratio) else (1f - 0.3f * ratio).coerceIn(0.5f, 1f)
        var damagePool = troops.sumOf { it.hp.toDouble() }.toFloat() * lossFraction
        val before = troops.size
        // Spread damage over the army, weakest soldiers fall first.
        for (t in troops.sortedBy { it.hp }) {
            if (damagePool <= 0f) break
            val hit = min(t.hp, damagePool)
            t.hp -= hit
            damagePool -= hit
        }
        troops.removeAll { it.hp <= 0.5f }
        if (troops.isNotEmpty()) {
            val xpEach = (defense * (if (won) 0.6f else 0.25f) / troops.size).toInt()
            for (t in troops) t.xp += xpEach
        }
        return won to (before - troops.size)
    }

    private fun stepRival(dt: Float) {
        val growth = settings.difficulty.rivalGrowth
        if (rival.vassal) {
            base.res.gold += TRIBUTE_PER_SEC * dt
            return
        }
        rival.defense += 0.07f * growth * dt
        rival.army += 0.05f * growth * dt
        rival.gold += 0.4f * growth * dt
        world.rivalPoi().power = rival.defense
        if (!rival.contact) {
            rival.explored = min(distanceToRival, 3f + (distanceToRival - 3f) * worldTime * growth / CONTACT_SECONDS)
            if (rival.explored >= distanceToRival - 4f) {
                rival.contact = true
                rival.raidTimer = RIVAL_RAID_INTERVAL
                world.reveal(world.rivalHome.first, world.rivalHome.second, 2)
                report("${rival.name}'s scouts have found your lands! Expect attacks.", false)
            }
        } else {
            rival.raidTimer -= dt
            if (rival.raidTimer <= 0f) {
                rival.raidTimer = RIVAL_RAID_INTERVAL
                val units = (rival.army / 22f).toInt().coerceIn(2, 14)
                rival.army *= 0.55f
                base.pendingRivalUnits += units
                report("${rival.name} is sending $units soldiers with the next Marauder wave!", false)
            }
        }
    }

    // -------------------------------------------------------------- commands

    fun sendExpedition(counts: Map<String, Int>, poiId: Int): CommandResult {
        val poi = world.pois.firstOrNull { it.id == poiId } ?: return CommandResult.Rejected("Unknown target")
        if (!world.isExplored(poi.x, poi.y)) return CommandResult.Rejected("Explore the area first")
        val total = counts.values.sum()
        if (total <= 0) return CommandResult.Rejected("Choose at least one soldier")
        val garrison = base.garrison()
        if (counts.any { (id, n) -> n > (garrison[id] ?: 0) }) return CommandResult.Rejected("Not enough soldiers at home")
        val path = world.path(world.home.first, world.home.second, poi.x, poi.y)
            ?: return CommandResult.Rejected("No route to that place")
        val troops = base.takeTroops(counts).toMutableList()
        expeditions += Expedition(nextId++, poi.id, troops, path)
        applyModifiers()
        return CommandResult.Ok
    }

    /** Explore an empty spot of the map (scouting). */
    fun sendScouts(counts: Map<String, Int>, x: Int, y: Int): CommandResult {
        if (!world.inBounds(x, y) || !world.terrain[world.idx(x, y)].passable) return CommandResult.Rejected("Can't march there")
        if (counts.values.sum() <= 0) return CommandResult.Rejected("Choose at least one soldier")
        val path = world.path(world.home.first, world.home.second, x, y) ?: return CommandResult.Rejected("No route")
        val troops = base.takeTroops(counts).toMutableList()
        expeditions += Expedition(nextId++, -1, troops, path)
        applyModifiers()
        return CommandResult.Ok
    }

    fun etaSeconds(poiX: Int, poiY: Int): Int? {
        val p = world.path(world.home.first, world.home.second, poiX, poiY) ?: return null
        return ((p.size - 1) / (MARCH_SPEED * settings.pace.mult)).toInt()
    }

    private fun lootText(c: Cost): String = listOfNotNull(
        c.gold.takeIf { it > 0 }?.let { "$it gold" },
        c.wood.takeIf { it > 0 }?.let { "$it wood" },
        c.stone.takeIf { it > 0 }?.let { "$it stone" },
    ).joinToString(", ")

    // -------------------------------------------------------------- evolution & Orbital Ark

    /** Number of player-built structures in the base (excluding the Keep). */
    fun builtStructureCount(): Int = base.structures.values.count { it.kind != StructureKind.KEEP }

    fun canAdvanceEra(): Pair<Boolean, String?> {
        val next = evolution.era.next() ?: return false to "Maximum era reached"
        if (base.wave < next.minWave) return false to "Reach Wave ${next.minWave} first (now Wave ${base.wave})"
        val built = builtStructureCount()
        if (built < next.minStructures) return false to "Build ${next.minStructures} structures first ($built/${next.minStructures})"
        if (!base.res.canAfford(next.unlockCost)) return false to "Need ${lootText(next.unlockCost)}"
        return true to null
    }

    fun advanceEra(): CommandResult {
        val next = evolution.era.next() ?: return CommandResult.Rejected("Already in ${evolution.era.label}")
        val (ok, reason) = canAdvanceEra()
        if (!ok) return CommandResult.Rejected(reason ?: "Cannot advance era")
        base.res.pay(next.unlockCost)
        evolution.era = next
        // Rival AI rubber-bands into the new Era so late-game competition stays engaging.
        if (mp == null && !rival.vassal) {
            rival.defense = max(rival.defense + 35f, EvolutionContent.rivalEraDefenseFloor(next))
            rival.army += 20f + 15f * next.index
            world.rivalPoi().power = rival.defense
            if (rival.contact) {
                base.pendingRivalUnits += 2 + next.index * 2
            }
        }
        applyModifiers()
        val rivalNote = if (mp == null && !rival.vassal) " ${rival.name} is also arming up!" else ""
        report("Your civilization entered the ${next.label}! Towers, troops & production upgraded.$rivalNote", true)
        return CommandResult.Ok
    }

    fun canBuildArkStage(): Pair<Boolean, String?> {
        if (evolution.era != Era.CYBERPUNK) return false to "Reach the Cyberpunk Age to construct The Orbital Ark"
        val next = EvolutionContent.nextArkStage(evolution.arkStage) ?: return false to "The Orbital Ark has launched!"
        if (!base.res.canAfford(next.cost)) return false to "Need ${lootText(next.cost)}"
        return true to null
    }

    fun buildArkStage(): CommandResult {
        val next = EvolutionContent.nextArkStage(evolution.arkStage)
            ?: return CommandResult.Rejected("The Orbital Ark has already launched")
        val (ok, reason) = canBuildArkStage()
        if (!ok) return CommandResult.Rejected(reason ?: "Cannot build Ark stage")
        base.res.pay(next.cost)
        evolution.arkStage = next.stage
        applyModifiers()
        if (evolution.arkLaunched) {
            report("THE ORBITAL ARK LAUNCHED! Galaxy ${evolution.galaxy} conquered — new galaxies await!", true)
        } else {
            // Rival panics and bolsters forces when you construct an Ark stage.
            if (!rival.vassal && rival.contact) {
                base.pendingRivalUnits += 3 + next.stage
            }
            report("Orbital Ark Stage ${next.stage}/5 complete: ${next.name}!", true)
        }
        return CommandResult.Ok
    }

    // -------------------------------------------------------------- multi-city colonies

    fun colonyAt(x: Int, y: Int): Colony? = evolution.colonies.firstOrNull { it.x == x && it.y == y }

    fun canFoundColony(x: Int, y: Int): Pair<Boolean, String?> {
        if (mp != null) return false to "Colonies are available in Evolution Mode"
        if (!world.inBounds(x, y)) return false to "Outside realm bounds"
        if (!world.isExplored(x, y)) return false to "Explore this land before settling"
        if (!world.terrainAt(x, y).passable) return false to "Cannot settle on water or mountains"
        if (x == world.home.first && y == world.home.second) return false to "Your capital is already here"
        if (x == world.rivalHome.first && y == world.rivalHome.second) return false to "Cannot settle on rival capital"
        if (world.allyHome?.let { it.first == x && it.second == y } == true) return false to "Ally capital is here"
        if (colonyAt(x, y) != null) return false to "A city is already founded here"
        val poi = world.poiAt(x, y)
        if (poi != null && (!poi.cleared || poi.kind == PoiKind.RIVAL_CAPITAL)) {
            return false to "Clear this ${poi.kind.label.lowercase()} first"
        }
        val cap = EvolutionContent.maxColoniesFor(evolution.era)
        if (evolution.colonies.size >= cap) {
            return false to "City limit reached ($cap/$cap) — advance to next Era for more cities"
        }
        val cost = EvolutionContent.colonyFoundCost(evolution.colonies.size)
        if (!base.res.canAfford(cost)) return false to "Need ${lootText(cost)}"
        return true to null
    }

    fun foundColony(x: Int, y: Int, focus: ColonyFocus): CommandResult {
        val (ok, reason) = canFoundColony(x, y)
        if (!ok) return CommandResult.Rejected(reason ?: "Cannot found city here")
        val cost = EvolutionContent.colonyFoundCost(evolution.colonies.size)
        base.res.pay(cost)
        val name = EvolutionContent.nextColonyName(evolution.colonies.size, seed)
        val col = Colony(nextId++, name, x, y, focus, level = 1)
        evolution.colonies += col
        world.reveal(x, y, 3)
        applyModifiers()
        report("Founded $name (${focus.label})! Your empire now spans ${evolution.colonies.size + 1} cities.", true)
        return CommandResult.Ok
    }

    fun canUpgradeColony(colonyId: Int): Pair<Boolean, String?> {
        val col = evolution.colonies.firstOrNull { it.id == colonyId } ?: return false to "City not found"
        val cost = EvolutionContent.colonyUpgradeCost(col.level) ?: return false to "Max city level reached"
        if (!base.res.canAfford(cost)) return false to "Need ${lootText(cost)}"
        return true to null
    }

    fun upgradeColony(colonyId: Int): CommandResult {
        val col = evolution.colonies.firstOrNull { it.id == colonyId } ?: return CommandResult.Rejected("City not found")
        val cost = EvolutionContent.colonyUpgradeCost(col.level) ?: return CommandResult.Rejected("City is already max level")
        if (!base.res.canAfford(cost)) return CommandResult.Rejected("Need ${lootText(cost)}")
        base.res.pay(cost)
        col.level++
        applyModifiers()
        report("${col.name} upgraded to Level ${col.level} (${col.focus.label})!", true)
        return CommandResult.Ok
    }

    /** Creates a fresh Evolution realm in Galaxy N+1 with permanent prestige bonus (+10% income per galaxy). */
    fun createNextGalaxy(): Campaign = Campaign(
        seed = seed xor (0x4F1BBCDCBFA54005L * (evolution.galaxy + 1)),
        settings = settings,
        initialGalaxy = evolution.galaxy + 1,
    )

    // -------------------------------------------------------------- save / load

    fun toSave() = CampaignSave(
        seed = seed,
        settings = settings,
        base = base.toSave(),
        explored = world.explored.joinToString("") { if (it) "1" else "0" },
        pois = world.pois.map { PoiState(it.id, it.cleared, it.power, it.loot) },
        expeditions = expeditions.toList(),
        rival = rival,
        worldTime = worldTime,
        nextId = nextId,
        evolution = evolution.deepCopy(),
    )

    fun loadFrom(s: CampaignSave) {
        base.loadFrom(s.base)
        for (i in world.explored.indices) world.explored[i] = s.explored.getOrNull(i) == '1'
        for (ps in s.pois) world.pois.firstOrNull { it.id == ps.id }?.let {
            it.cleared = ps.cleared
            it.power = ps.power
            it.loot = ps.loot
        }
        expeditions.clear()
        expeditions += s.expeditions
        rival = s.rival
        worldTime = s.worldTime
        nextId = s.nextId
        evolution = s.evolution.deepCopy()
        applyModifiers()
    }
}
