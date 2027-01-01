package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable
import kotlin.math.pow

/**
 * Historical-to-futuristic eras for Evolution Mode (both Offline vs AI and Online Travian-style seasons).
 * In Campaign battles and Quick Play, era stays [MEDIEVAL] (all multipliers = 1.0f).
 */
@Serializable
enum class Era(
    val index: Int,
    val label: String,
    val shortLabel: String,
    val tagline: String,
    val unlockCost: Cost,
    val minWave: Int,
    val minStructures: Int,
    val towerDmgMult: Float,
    val towerRangeMult: Float,
    val troopPowerMult: Float,
    val productionMult: Float,
    val accentRgb: Int,
) {
    MEDIEVAL(
        index = 0,
        label = "Medieval Age",
        shortLabel = "Medieval",
        tagline = "Stone keeps, longbows & siege trebuchets",
        unlockCost = Cost(),
        minWave = 1,
        minStructures = 0,
        towerDmgMult = 1.0f,
        towerRangeMult = 1.0f,
        troopPowerMult = 1.0f,
        productionMult = 1.0f,
        accentRgb = 0xE6B84C,
    ),
    GUNPOWDER(
        index = 1,
        label = "Gunpowder Age",
        shortLabel = "Gunpowder",
        tagline = "Star forts, musketeers & bronze culverins",
        unlockCost = Cost(gold = 450, wood = 260, stone = 220),
        minWave = 3,
        minStructures = 4,
        towerDmgMult = 1.25f,
        towerRangeMult = 1.05f,
        troopPowerMult = 1.25f,
        productionMult = 1.25f,
        accentRgb = 0xFF8C42,
    ),
    INDUSTRIAL(
        index = 2,
        label = "Industrial Age",
        shortLabel = "Industrial",
        tagline = "Steel bunkers, Gatling guns & heavy artillery",
        unlockCost = Cost(gold = 1100, wood = 650, stone = 600),
        minWave = 6,
        minStructures = 8,
        towerDmgMult = 1.55f,
        towerRangeMult = 1.10f,
        troopPowerMult = 1.55f,
        productionMult = 1.55f,
        accentRgb = 0x7BA7C2,
    ),
    MODERN(
        index = 3,
        label = "Modern Age",
        shortLabel = "Modern",
        tagline = "Reinforced citadels, radar & rocket defense",
        unlockCost = Cost(gold = 2400, wood = 1400, stone = 1350),
        minWave = 10,
        minStructures = 12,
        towerDmgMult = 1.95f,
        towerRangeMult = 1.16f,
        troopPowerMult = 1.95f,
        productionMult = 1.90f,
        accentRgb = 0x4FD1C5,
    ),
    CYBERPUNK(
        index = 4,
        label = "Cyberpunk Age",
        shortLabel = "Cyberpunk",
        tagline = "Neon megacity, plasma grids & the Orbital Ark",
        unlockCost = Cost(gold = 4800, wood = 2800, stone = 2800),
        minWave = 14,
        minStructures = 16,
        towerDmgMult = 2.45f,
        towerRangeMult = 1.22f,
        troopPowerMult = 2.50f,
        productionMult = 2.35f,
        accentRgb = 0xD946EF,
    );

    fun next(): Era? = entries.getOrNull(ordinal + 1)
}

/** One stage of The Orbital Ark — the non-nuclear intergalactic Endgame Megastructure. */
data class OrbitalArkStage(
    val stage: Int,
    val name: String,
    val description: String,
    val cost: Cost,
)

/** Specialization of a founded Colony / Satellite City on the Realm map. */
@Serializable
enum class ColonyFocus(
    val label: String,
    val shortLabel: String,
    val summary: String,
    val accentRgb: Int,
) {
    RESOURCE(
        label = "Resource Hub",
        shortLabel = "Resource",
        summary = "Heavy passive Gold, Wood & Stone output",
        accentRgb = 0xE6B84C,
    ),
    MILITARY(
        label = "War Garrison",
        shortLabel = "Military",
        summary = "+3 Army Cap & +6% Troop Power per level",
        accentRgb = 0xEF4444,
    ),
    RESEARCH(
        label = "Tech Citadel",
        shortLabel = "Research",
        summary = "+8% Empire Income & +4% Tower DMG per level",
        accentRgb = 0x38BDF8,
    ),
}

/** A player-founded satellite city / outpost on the strategic Realm map (max level 5). */
@Serializable
data class Colony(
    val id: Int,
    val name: String,
    val x: Int,
    val y: Int,
    val focus: ColonyFocus,
    var level: Int = 1,
)

/**
 * Persistent Evolution Mode progression inside a Realm (Offline vs AI or future Online Season).
 * Completing all 5 stages of [OrbitalArkStage] launches your civilization to a new Galaxy ([galaxy] + 1),
 * marking Season / Galaxy victory with a permanent prestige bonus.
 */
@Serializable
data class EvolutionState(
    var era: Era = Era.MEDIEVAL,
    /** Completed Orbital Ark stages: 0 = not started, 1..4 = under construction, 5 = launched! */
    var arkStage: Int = 0,
    /** Current galaxy / season number (1 = first galaxy; launching the Ark unlocks Galaxy 2+). */
    var galaxy: Int = 1,
    /** Conquered frontier outposts (camps/ruins) providing passive resource tribute. */
    var outposts: Int = 0,
    /** Player-founded satellite cities / colonies across the Realm map. */
    var colonies: MutableList<Colony> = ArrayList(),
    var keepLevel: Int = 1,
    /** Long games: finished parts of the next age or Ark stage. */
    var works: Int = 0,
) {
    val arkLaunched: Boolean get() = arkStage >= EvolutionContent.ARK_STAGES.size
    /** Additive era income bonus above baseline 1.0x. */
    val eraIncomeBonus: Float get() = era.productionMult - 1f
    /** Additive prestige + Ark income bonus (+10% per extra galaxy, +8% per Ark stage). */
    val prestigeIncomeBonus: Float get() = 0.10f * (galaxy - 1) + 0.08f * arkStage + 0.01f * works
    /** Additive Research colony income bonus (+8% per Research colony level). */
    val researchIncomeBonus: Float get() = 0.08f * colonies.filter { it.focus == ColonyFocus.RESEARCH }.sumOf { it.level }
    /** Permanent production multiplier from conquered galaxies + built Ark stages. */
    val prestigeProductionMult: Float get() = 1f + prestigeIncomeBonus
    /** Permanent defense/damage multiplier from built Ark stages. */
    val arkDefenseMult: Float get() = 1f + 0.06f * arkStage
    /** Extra army capacity granted by founded colonies. */
    val colonyArmyCapBonus: Int
        get() = colonies.sumOf { if (it.focus == ColonyFocus.MILITARY) it.level * 3 else 1 }
    /** Army combat power multiplier from Military colonies. */
    val colonyTroopPowerMult: Float
        get() = 1f + 0.06f * colonies.filter { it.focus == ColonyFocus.MILITARY }.sumOf { it.level }
    /** Tower damage multiplier from Research colonies. */
    val colonyTowerDmgMult: Float
        get() = 1f + 0.04f * colonies.filter { it.focus == ColonyFocus.RESEARCH }.sumOf { it.level }
    /** Combined additive non-era defense bonus (Ark stages + Research colonies) applied on top of era damage. */
    val extraDefenseMult: Float
        get() = 1f + 0.06f * arkStage + 0.04f * colonies.filter { it.focus == ColonyFocus.RESEARCH }.sumOf { it.level }
    /** Total tower damage multiplier across Era, Ark, and Research colonies. */
    val totalTowerDmgMult: Float get() = era.towerDmgMult * extraDefenseMult
    /** Empire-wide income multiplier contribution from Research colonies. */
    val colonyResearchIncomeMult: Float get() = 1f + researchIncomeBonus
    /** Additive empire income multiplier for base buildings (prevents multiplicative snowball). */
    val totalIncomeMult: Float get() = 1f + eraIncomeBonus + prestigeIncomeBonus + researchIncomeBonus
    /** Additive income multiplier for external colonies/outposts (does not double-dip research bonus). */
    val colonyBaseIncomeMult: Float get() = 1f + eraIncomeBonus + prestigeIncomeBonus
    /** Deep copy for safe save/load snapshots. */
    fun deepCopy(): EvolutionState = copy(colonies = colonies.map { it.copy() }.toMutableList())
}

object EvolutionContent {
    const val MAX_COLONY_LEVEL = 5
    const val MAX_KEEP_LEVEL = 5

    fun keepUpgradeCost(level: Int): Cost? = if (level in 1 until MAX_KEEP_LEVEL) {
        Cost(180 * level, 100 * level, 120 * level)
    } else null

    /** Passive per-minute tribute generated by each conquered frontier outpost (camp/ruin). */
    val OUTPOST_PER_MINUTE = Cost(gold = 4, wood = 2, stone = 2)

    private val COLONY_NAMES = listOf(
        "Ironhold", "Sunreach", "Oakwatch", "Frosthaven",
        "Nova Spire", "Aegis Port", "Starforge", "Helios Ward",
    )

    /** Maximum number of satellite cities allowed in a given Era (1 in Medieval -> 5 in Cyberpunk). */
    fun maxColoniesFor(era: Era): Int = era.index + 1

    /** Exponential cost to found the next colony given how many are already founded. */
    fun colonyFoundCost(existingCount: Int): Cost {
        val mult = 1.65.pow(existingCount.coerceAtLeast(0))
        return Cost(
            gold = (240 * mult).toInt(),
            wood = (160 * mult).toInt(),
            stone = (140 * mult).toInt(),
        )
    }

    /** Exponential cost to upgrade a colony from [level] to [level]+1, or null if already max level. */
    fun colonyUpgradeCost(level: Int): Cost? {
        if (level >= MAX_COLONY_LEVEL) return null
        val mult = 1.75.pow((level - 1).coerceAtLeast(0))
        return Cost(
            gold = (200 * mult).toInt(),
            wood = (140 * mult).toInt(),
            stone = (130 * mult).toInt(),
        )
    }

    /** Passive per-minute resource output of a colony (same per-minute unit as [Content.keepProduction]). */
    fun colonyPerMinute(focus: ColonyFocus, level: Int): Cost = when (focus) {
        ColonyFocus.RESOURCE -> Cost(gold = 22 * level, wood = 14 * level, stone = 11 * level)
        ColonyFocus.MILITARY, ColonyFocus.RESEARCH -> Cost(gold = 7 * level, wood = 4 * level, stone = 3 * level)
    }

    /** Capital defense floor when the rival advances an era. */
    fun rivalEraDefenseFloor(era: Era): Float = when (era) {
        Era.MEDIEVAL -> 120f
        Era.GUNPOWDER -> 230f
        Era.INDUSTRIAL -> 350f
        Era.MODERN -> 500f
        Era.CYBERPUNK -> 720f
    }

    fun nextColonyName(existingCount: Int, seed: Long = 0L): String {
        val idx = ((existingCount + (seed and 0x7).toInt()) % COLONY_NAMES.size + COLONY_NAMES.size) % COLONY_NAMES.size
        return COLONY_NAMES[idx]
    }
    val ARK_STAGES: List<OrbitalArkStage> = listOf(
        OrbitalArkStage(
            stage = 1,
            name = "Orbital Launchpad",
            description = "Reinforced gravity gantry & fusion foundation. +8% income, +6% tower power.",
            cost = Cost(gold = 2000, wood = 1400, stone = 1800),
        ),
        OrbitalArkStage(
            stage = 2,
            name = "Quantum Core & Hull",
            description = "Zero-point reactor core & titanium starship spine. +16% income, +12% tower power.",
            cost = Cost(gold = 3500, wood = 2200, stone = 3000),
        ),
        OrbitalArkStage(
            stage = 3,
            name = "Biosphere Megadome",
            description = "Self-sustaining colony dome & cryostasis vaults. +24% income, +18% tower power.",
            cost = Cost(gold = 5200, wood = 3400, stone = 4200),
        ),
        OrbitalArkStage(
            stage = 4,
            name = "Hyperdrive Array",
            description = "Deep-space fold-drive & intergalactic nav beacons. +32% income, +24% tower power.",
            cost = Cost(gold = 7500, wood = 4600, stone = 5600),
        ),
        OrbitalArkStage(
            stage = 5,
            name = "Ignition & Galaxy Launch",
            description = "Ignite the Orbital Ark and depart for the next Galaxy to claim Season Victory!",
            cost = Cost(gold = 10000, wood = 6000, stone = 7500),
        ),
    )

    fun nextArkStage(currentStage: Int): OrbitalArkStage? = ARK_STAGES.getOrNull(currentStage)

    /** Era-adapted display name for towers & town buildings in Evolution Mode. */
    fun structureName(era: Era, defId: String): String = when (era) {
        Era.MEDIEVAL -> if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name
        Era.GUNPOWDER -> when (defId) {
            "archer" -> "Musket Bastion"
            "ballista" -> "Bronze Culverin"
            "catapult" -> "Siege Mortar"
            "frost" -> "Alchemical Coil"
            "brazier" -> "Naphtha Mortar"
            "repeater" -> "Volley Gun"
            "banner" -> "Command Tent"
            "wall" -> "Bastion Wall"
            "barracks" -> "Garrison Hall"
            "house" -> "Guild House"
            "lumber" -> "Sawmill"
            "quarry" -> "Masonry Works"
            else -> if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name
        }
        Era.INDUSTRIAL -> when (defId) {
            "archer" -> "Gatling Bunker"
            "ballista" -> "Field Cannon"
            "catapult" -> "Heavy Howitzer"
            "frost" -> "Cryo Condenser"
            "brazier" -> "Thermite Turret"
            "repeater" -> "Maxim Nest"
            "banner" -> "Signal Tower"
            "wall" -> "Steel Barricade"
            "barracks" -> "Training Depot"
            "house" -> "Treasury Bank"
            "lumber" -> "Timber Factory"
            "quarry" -> "Steel Foundry"
            else -> if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name
        }
        Era.MODERN -> when (defId) {
            "archer" -> "Autocannon Turret"
            "ballista" -> "SAM Battery"
            "catapult" -> "MLRS Rocket Pod"
            "frost" -> "Stasis Radar"
            "brazier" -> "Incendiary Pod"
            "repeater" -> "CIWS Phalanx"
            "banner" -> "Tactical Uplink"
            "wall" -> "Blast Barrier"
            "barracks" -> "Command Base"
            "house" -> "Trade Exchange"
            "lumber" -> "Polymer Plant"
            "quarry" -> "Alloy Refinery"
            else -> if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name
        }
        Era.CYBERPUNK -> when (defId) {
            "archer" -> "Pulse Laser Spire"
            "ballista" -> "Railgun Array"
            "catapult" -> "Plasma Artillery"
            "frost" -> "EMP Node"
            "brazier" -> "Solar Lance"
            "repeater" -> "Nano-Swarm Emitter"
            "banner" -> "Quantum Nexus"
            "wall" -> "Energy Shield Wall"
            "barracks" -> "Cyber-Forge"
            "house" -> "Credit Core"
            "lumber" -> "Synth-Carbon Lab"
            "quarry" -> "Nanite Extractor"
            else -> if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name
        }
    }

    /** Era-adapted display name for army units in Evolution Mode. */
    fun unitName(era: Era, defId: String): String = when (era) {
        Era.MEDIEVAL -> Content.unit(defId).name
        Era.GUNPOWDER -> when (defId) {
            "militia" -> "Musketeer"
            "swordsman" -> "Pike Guard"
            "bowman" -> "Sharpshooter"
            "knight" -> "Dragoon"
            else -> Content.unit(defId).name
        }
        Era.INDUSTRIAL -> when (defId) {
            "militia" -> "Rifleman"
            "swordsman" -> "Trench Infantry"
            "bowman" -> "Marksman"
            "knight" -> "Armored Landship"
            else -> Content.unit(defId).name
        }
        Era.MODERN -> when (defId) {
            "militia" -> "Spec Ops"
            "swordsman" -> "Assault Infantry"
            "bowman" -> "Drone Operator"
            "knight" -> "Battle Tank"
            else -> Content.unit(defId).name
        }
        Era.CYBERPUNK -> when (defId) {
            "militia" -> "Cyber Trooper"
            "swordsman" -> "Cyber Vanguard"
            "bowman" -> "Plasma Sniper"
            "knight" -> "Hover Mech"
            else -> Content.unit(defId).name
        }
    }

    /** Era reached by an AI rival based on their defense power. */
    fun rivalEraFor(defense: Float): Era = when {
        defense >= 700f -> Era.CYBERPUNK
        defense >= 480f -> Era.MODERN
        defense >= 330f -> Era.INDUSTRIAL
        defense >= 220f -> Era.GUNPOWDER
        else -> Era.MEDIEVAL
    }
}
