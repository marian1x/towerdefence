package com.marian1x.agesofsiege.core

import kotlin.math.sqrt
import kotlin.math.pow
import kotlin.math.ln
import kotlin.math.ceil
import kotlinx.serialization.Serializable

/**
 * All game content (towers, enemies, buildings, waves) lives here as plain data,
 * so balancing means editing numbers in this file only.
 */

@Serializable
data class Cost(val gold: Int = 0, val wood: Int = 0, val stone: Int = 0) {
    operator fun plus(o: Cost) = Cost(gold + o.gold, wood + o.wood, stone + o.stone)
    operator fun times(f: Float) = Cost((gold * f).toInt(), (wood * f).toInt(), (stone * f).toInt())
    /** Campaign levels only use gold: every resource is worth one gold. */
    fun toGold(mult: Float = 1f) = Cost(gold = ((gold + wood + stone) * mult).toInt())
    val total get() = gold + wood + stone
}

/** Which raider a tower shoots first. */
@Serializable
enum class TargetPriority(val label: String) {
    FIRST("First"), STRONG("Strongest"), FAST("Fastest"), CLOSE("Closest"),
}

/** Commander abilities with a cooldown, cast on the battlefield. */
enum class Ability(
    val label: String,
    val cooldown: Float,
    val radius: Float,
    val description: String,
    /** False when it works on the whole battlefield and needs no target. */
    val targeted: Boolean = true,
) {
    VOLLEY("Volley", 20f, 1.8f, "A rain of arrows hits every raider in the area."),
    REINFORCE("Militia", 38f, 0f, "Three militiamen join the fight for 20 seconds."),
    TAR("Tar Pit", 26f, 1.6f, "Sticky tar slows raiders in the area for 6 seconds."),
    NOVA("Frost Nova", 34f, 2.2f, "Freezes every raider in the area solid for 3 seconds. Fire shatters them."),
    METEOR("Meteor", 48f, 2.1f, "A burning rock falls from the sky and flattens everything below."),
    RALLY("Rally Horn", 45f, 0f, "All towers attack 40% faster for 10 seconds.", targeted = false),
    ;

    companion object {
        /** The abilities of the home base; the others belong to campaign cards. */
        val realm = listOf(VOLLEY, REINFORCE, TAR)
    }
}

enum class DamageType { PIERCE, ANTI_ARMOR, EXPLOSIVE }
enum class Armor { LIGHT, HEAVY }

@Serializable
enum class TowerSpecialization(
    val label: String,
    val benefit: String,
    val damageMultiplier: Float = 1f,
    val rangeBonus: Float = 0f,
    val fireRateMultiplier: Float = 1f,
) {
    POWER("Power", "+25% damage per hit", damageMultiplier = 1.25f),
    REACH("Reach", "+0.9 tiles of range", rangeBonus = 0.9f),
    RAPID("Rapid Fire", "+25% attack speed", fireRateMultiplier = 1.25f),
}

/** Per-tower mechanical identity for each level-3 specialization branch. */
data class SpecProfile(
    val name: String,
    val benefit: String,
    val damageMult: Float = 1f,
    val rangeBonus: Float = 0f,
    val fireRateMult: Float = 1f,
    val splashBonus: Float = 0f,
    val extraTargets: Int = 0,
    val armorPierce: Float = 0f,
    val bossDamageBonus: Float = 0f,
    val chillBonusSec: Float = 0f,
    val deepSlow: Boolean = false,
    val brittleSeconds: Float = 0f,
    val burnDps: Float = 0f,
    val burnSeconds: Float = 0f,
    val shredPerHit: Float = 0f,
)

data class TowerDef(
    val id: String,
    val name: String,
    val description: String,
    val cost: Cost,
    val damage: Float = 0f,
    val range: Float = 0f,
    /** Shots per second. */
    val fireRate: Float = 0f,
    val damageType: DamageType = DamageType.PIERCE,
    val splash: Float = 0f,
    val projectileSpeed: Float = 10f,
    /** Homing projectiles follow their target; others fly to a fixed point (artillery). */
    val homing: Boolean = true,
    val upgradeCosts: List<Cost> = emptyList(),
    val isWall: Boolean = false,
    val chillSeconds: Float = 0f,
    /** False for lobbed artillery that can't hit flying raiders. */
    val hitsAir: Boolean = true,
    /** Support towers: damage bonus for towers in range, per level (0 = not a support tower). */
    val auraDamage: Float = 0f,
    val auraRate: Float = 0f,
    /** Traps lie on the raiders' path, never block it and strike whatever steps on them. */
    val trap: Boolean = false,
    /** Lightning: extra raiders each strike jumps to. */
    val chain: Int = 0,
    val burnDps: Float = 0f,
    val burnSeconds: Float = 0f,
    /** How many may stand in one battle (0 = any number). */
    val maxCount: Int = 0,
) {
    val isSupport get() = auraDamage > 0f
}

data class EnemyDef(
    val id: String,
    val name: String,
    val hp: Float,
    /** Tiles per second. */
    val speed: Float,
    val armor: Armor,
    val bounty: Int,
    val keepDamage: Int,
    val scale: Float,
    /** Melee damage per hit against troops. */
    val damage: Float = 6f,
    val description: String = "",
    /** Flies straight at the Keep over walls; troops can't block it, artillery can't hit it. */
    val flying: Boolean = false,
    /** Heals other raiders in [healRadius] by this much HP per second. */
    val healPerSec: Float = 0f,
    val healRadius: Float = 0f,
    /** When destroyed, [splitCount] of [splitInto] jump out. */
    val splitInto: String? = null,
    val splitCount: Int = 0,
    /** Fraction of splash (area) damage that is blocked. */
    val splashResist: Float = 0f,
    /** Bosses enrage at half HP, call for help and smash walls. */
    val boss: Boolean = false,
    /** Treasure Wagon: never hurts the Keep; it slips away with its gold unless destroyed. */
    val treasure: Boolean = false,
    /** How far it strikes at the soldiers in its way (tiles). */
    val reach: Float = 0.7f,
)

/** Trainable troops (recruited at the Barracks). */
data class UnitDef(
    val id: String,
    val name: String,
    val description: String,
    val hp: Float,
    val damage: Float,
    val range: Float,
    /** Attacks per second. */
    val attackRate: Float,
    /** Tiles per second. */
    val speed: Float,
    val cost: Cost,
    val damageType: DamageType,
    /** Strength used by auto-resolved battles on the world map. */
    val power: Float,
    /** Campaign squads: soldiers per squad, gold to hire it and seconds until a fallen soldier is replaced. */
    val squadSize: Int = 3,
    val squadCost: Int = 0,
    val respawnSeconds: Float = 12f,
    /** Raiders this unit is trained against, and the damage multiplier it deals to them. */
    val bonusVs: Set<String> = emptySet(),
    val bonusMult: Float = 1f,
)

enum class Difficulty(val label: String, val rivalGrowth: Float, val raidHp: Float) {
    EASY("Easy", 0.7f, 0.85f), NORMAL("Normal", 1f, 1f), HARD("Hard", 1.35f, 1.15f)
}

enum class Pace(val label: String, val mult: Float) {
    RELAXED("Relaxed", 0.6f), STANDARD("Standard", 1f), FAST("Fast", 1.8f)
}

/** About the last wave of a fast game. */
private const val LAST_WAVE = 110f

/**
 * How long a game of Offline Evolution lasts. Time only runs while the game is open; [estimate] is the calendar time
 * of somebody who plays most days, [hours] the playing time behind it. Building and fighting feel the same everywhere:
 * what grows is the price of the long goals (ages, Ark, Keep, cities), and raiders get stronger more slowly.
 */
enum class RealmPace(
    val label: String, val estimate: String, val hours: Int,
    /** Speed of production and marches. */
    val mult: Float,
    /** Price of an age and of an Ark stage. */
    val length: Float,
    /** Parts in which an age or an Ark stage is paid. */
    val works: Int,
    /** Length of the break between two waves. */
    val breather: Float,
) {
    VERY_FAST("Very fast", "about 1 hour", 1, 1.6f, 0.65f, 1, 0.8f),
    FAST("Fast", "about 1 day", 3, 1f, 1f, 1, 1f),
    MEDIUM("Medium", "about 2 days", 6, 1f, 2.4f, 3, 1.2f),
    SLOW("Slow", "about 1 week", 20, 1f, 8f, 5, 1.6f),
    VERY_SLOW("Very slow", "about 1 month", 70, 1f, 28f, 5, 2f);

    /** Raiders of wave w are as strong as those of wave w^[waveExponent] in a fast game. */
    val waveExponent: Float = if (length <= 1f) 1f else ln(LAST_WAVE) / ln(LAST_WAVE * length)
    /** Smaller goals (Keep levels, cities) grow less than the ages do. */
    val sideLength: Float = sqrt(length)
    /** The same for the AI lords, who earn nothing in waves and lose little. */
    val lordLength: Float = if (length <= 1f) length else length.pow(1.17f)
    /** How much rarer the lords come to visit. */
    val calm: Float = length.pow(0.35f).coerceAtLeast(1f)

    /** The wave at which raiders are as strong as those of [wave] in a fast game. */
    fun waveFor(wave: Int): Int = if (waveExponent == 1f) wave else ceil(wave.toFloat().pow(1f / waveExponent) - 0.01f).toInt()
}

data class BuildingDef(
    val id: String,
    val name: String,
    val description: String,
    val cost: Cost,
    /** Production per minute at level 1. */
    val produces: Cost,
    val upgradeCosts: List<Cost>,
)

data class SpawnEntry(val time: Float, val enemyId: String, val gate: Int)

object Content {
    val towers: List<TowerDef> = listOf(
        TowerDef(
            id = "archer", name = "Archer Tower",
            description = "Fast arrows. Great against light raiders.",
            cost = Cost(gold = 50, wood = 25),
            damage = 8f, range = 3.3f, fireRate = 1.3f, damageType = DamageType.PIERCE,
            projectileSpeed = 12f,
            upgradeCosts = listOf(Cost(60, 30, 0), Cost(110, 40, 25), Cost(175, 65, 45), Cost(260, 90, 70)),
        ),
        TowerDef(
            id = "ballista", name = "Ballista",
            description = "Heavy bolts that punch through armor.",
            cost = Cost(gold = 90, wood = 40, stone = 10),
            damage = 40f, range = 4.3f, fireRate = 0.5f, damageType = DamageType.ANTI_ARMOR,
            projectileSpeed = 15f,
            upgradeCosts = listOf(Cost(90, 40, 20), Cost(160, 50, 50), Cost(235, 80, 80), Cost(330, 110, 120)),
        ),
        TowerDef(
            id = "catapult", name = "Catapult",
            description = "Slow boulders that crush whole groups.",
            cost = Cost(gold = 120, wood = 30, stone = 40),
            damage = 22f, range = 5.2f, fireRate = 0.33f, damageType = DamageType.EXPLOSIVE,
            splash = 1.35f, projectileSpeed = 6.5f, homing = false, hitsAir = false,
            upgradeCosts = listOf(Cost(120, 30, 50), Cost(200, 40, 90), Cost(275, 60, 130), Cost(365, 90, 180)),
        ),
        TowerDef(
            id = "frost", name = "Frost Spire",
            description = "Chills nearby raiders, slowing their movement by 40%.",
            cost = Cost(gold = 75, wood = 30, stone = 20),
            damage = 7f, range = 3.5f, fireRate = 0.8f, damageType = DamageType.EXPLOSIVE,
            splash = 0.8f, projectileSpeed = 9f, chillSeconds = 1.9f,
            upgradeCosts = listOf(Cost(75, 35, 25), Cost(135, 50, 45), Cost(205, 75, 70), Cost(300, 100, 105)),
        ),
        TowerDef(
            id = "brazier", name = "Flame Brazier",
            description = "Short-range fire splashes across groups of raiders.",
            cost = Cost(gold = 105, wood = 25, stone = 30),
            damage = 15f, range = 2.65f, fireRate = 0.9f, damageType = DamageType.EXPLOSIVE,
            splash = 1.05f, projectileSpeed = 10f,
            upgradeCosts = listOf(Cost(100, 35, 35), Cost(165, 50, 60), Cost(235, 65, 95), Cost(330, 90, 135)),
        ),
        TowerDef(
            id = "banner", name = "War Banner",
            description = "Inspires nearby towers: more damage and faster shots.",
            cost = Cost(gold = 70, wood = 40, stone = 10),
            range = 1.75f, damageType = DamageType.PIERCE,
            upgradeCosts = listOf(Cost(80, 40, 20), Cost(140, 60, 40)),
            auraDamage = 0.12f, auraRate = 0.06f,
        ),
        TowerDef(
            id = "repeater", name = "Repeater",
            description = "A rapid volley of steel bolts against armored enemies.",
            cost = Cost(gold = 115, wood = 55, stone = 15),
            damage = 13f, range = 3.15f, fireRate = 1.55f, damageType = DamageType.ANTI_ARMOR,
            projectileSpeed = 16f,
            upgradeCosts = listOf(Cost(105, 50, 20), Cost(170, 70, 40), Cost(245, 95, 65), Cost(340, 125, 95)),
        ),
        TowerDef(
            id = "wall", name = "Stone Wall",
            description = "Blocks the path. Force raiders to take the long way.",
            cost = Cost(stone = 6), isWall = true,
        ),
    )

    /** Weapons won in the campaign. They are never offered in the home base or in shared-gear modes. */
    val arsenal: List<TowerDef> = listOf(
        TowerDef(
            id = "spikes", name = "Spike Trap",
            description = "Lies on the raiders' path and stabs all who step on it, armor or not.",
            cost = Cost(gold = 75),
            damage = 26f, range = 0.8f, fireRate = 0.75f, damageType = DamageType.PIERCE, hitsAir = false,
            upgradeCosts = listOf(Cost(gold = 85), Cost(gold = 140), Cost(gold = 210), Cost(gold = 300)),
            trap = true,
        ),
        TowerDef(
            id = "storm", name = "Storm Obelisk",
            description = "Lightning strikes one raider and jumps to three more.",
            cost = Cost(gold = 190),
            damage = 24f, range = 3.4f, fireRate = 0.7f, damageType = DamageType.EXPLOSIVE,
            upgradeCosts = listOf(Cost(gold = 170), Cost(gold = 270), Cost(gold = 380), Cost(gold = 510)),
            chain = 3,
        ),
        TowerDef(
            id = "bombard", name = "Bombard",
            description = "A heavy cannon that blows holes in armored columns. Can't hit flyers.",
            cost = Cost(gold = 270),
            damage = 62f, range = 4.6f, fireRate = 0.3f, damageType = DamageType.ANTI_ARMOR,
            splash = 1.1f, projectileSpeed = 12f, homing = false, hitsAir = false,
            upgradeCosts = listOf(Cost(gold = 240), Cost(gold = 360), Cost(gold = 490), Cost(gold = 650)),
        ),
        TowerDef(
            id = "dragon", name = "Dragon Tower",
            description = "Legendary. A living dragon burns raiders on land and in the air. Only one per battle.",
            cost = Cost(gold = 420),
            damage = 44f, range = 4.2f, fireRate = 0.85f, damageType = DamageType.EXPLOSIVE,
            splash = 1.25f, projectileSpeed = 11f,
            upgradeCosts = listOf(Cost(gold = 380), Cost(gold = 540), Cost(gold = 720), Cost(gold = 950)),
            burnDps = 12f, burnSeconds = 3f, maxCount = 1,
        ),
    )

    val enemies: List<EnemyDef> = listOf(
        EnemyDef("raider", "Raider", hp = 36f, speed = 1.45f, armor = Armor.LIGHT, bounty = 3, keepDamage = 1, scale = 1f, damage = 4f,
            description = "Lightly armored. Arrows cut them down."),
        EnemyDef("outrider", "Outrider", hp = 50f, speed = 2.5f, armor = Armor.LIGHT, bounty = 5, keepDamage = 2, scale = 1.1f, damage = 5f,
            description = "Fast runner. Slow it with Frost or tar."),
        EnemyDef("brute", "Axe Brute", hp = 130f, speed = 0.95f, armor = Armor.HEAVY, bounty = 7, keepDamage = 3, scale = 1.35f, damage = 14f,
            description = "Heavy armor. Use Ballistas and Repeaters."),
        EnemyDef("warlord", "Marauder Warlord", hp = 800f, speed = 0.75f, armor = Armor.HEAVY, bounty = 60, keepDamage = 10, scale = 1.9f, damage = 30f,
            description = "Boss. Enrages at half health, calls raiders and smashes walls.", boss = true),
        EnemyDef("rival", "Rival Soldier", hp = 120f, speed = 1.2f, armor = Armor.HEAVY, bounty = 10, keepDamage = 3, scale = 1.1f, damage = 11f,
            description = "A trained soldier of another lord."),
        EnemyDef("shieldbearer", "Shieldbearer", hp = 150f, speed = 1.0f, armor = Armor.HEAVY, bounty = 8, keepDamage = 2, scale = 1.15f, damage = 9f,
            description = "Its tower shield blocks most splash damage. Use bolts.", splashResist = 0.6f),
        EnemyDef("shaman", "War Shaman", hp = 70f, speed = 1.25f, armor = Armor.LIGHT, bounty = 9, keepDamage = 1, scale = 1.0f, damage = 4f,
            description = "Heals nearby raiders. Kill it first!", healPerSec = 7f, healRadius = 1.8f),
        EnemyDef("harpy", "Sky Raider", hp = 55f, speed = 1.9f, armor = Armor.LIGHT, bounty = 6, keepDamage = 2, scale = 0.95f, damage = 5f,
            description = "Glides over walls straight at the Keep. Catapults can't hit it.", flying = true),
        EnemyDef("ram", "Battering Ram", hp = 420f, speed = 0.6f, armor = Armor.HEAVY, bounty = 20, keepDamage = 6, scale = 1.25f, damage = 20f,
            description = "Slow and tough. When smashed, its crew of 3 raiders jumps out.", splitInto = "raider", splitCount = 3),
        EnemyDef("wagon", "Treasure Wagon", hp = 150f, speed = 1.6f, armor = Armor.LIGHT, bounty = 32, keepDamage = 0, scale = 1.05f, damage = 0f,
            description = "Raiders smuggling looted gold past the Keep. Smash it before it slips away for a rich bounty.", treasure = true),
    )

    val units: List<UnitDef> = listOf(
        UnitDef(
            "swordsman", "Swordsman", "Sturdy melee infantry that holds raiders back.",
            hp = 130f, damage = 10f, range = 0.65f, attackRate = 1f, speed = 1.6f,
            cost = Cost(gold = 35, wood = 10), damageType = DamageType.PIERCE, power = 10f,
            squadCost = 110, respawnSeconds = 10f,
        ),
        UnitDef(
            "bowman", "Bowman", "Shoots from range; fragile up close.",
            hp = 70f, damage = 8f, range = 3f, attackRate = 0.9f, speed = 1.5f,
            cost = Cost(gold = 40, wood = 20), damageType = DamageType.PIERCE, power = 9f,
            squadCost = 130,
        ),
        UnitDef(
            "knight", "Knight", "Heavy cavalry. Crushes armored foes.",
            hp = 260f, damage = 20f, range = 0.75f, attackRate = 0.8f, speed = 2.1f,
            cost = Cost(gold = 100, stone = 30), damageType = DamageType.ANTI_ARMOR, power = 26f,
            squadSize = 2, squadCost = 210, respawnSeconds = 16f,
        ),
    )

    /** The soldiers of a ruler who besieges another city, by the kind they are trained as. */
    val invaders: Map<String, EnemyDef> = listOf(
        "levy" to EnemyDef("siege_levy", "Levy", hp = 52f, speed = 1.5f, armor = Armor.LIGHT, bounty = 2, keepDamage = 2, scale = 0.95f, damage = 4f,
            description = "A peasant with a club. Costs nothing, tests the towers."),
        "swordsman" to EnemyDef("siege_swordsman", "Swordsman", hp = 130f, speed = 1.3f, armor = Armor.HEAVY, bounty = 5, keepDamage = 3, scale = 1.05f, damage = 10f,
            description = "Heavy armor: arrows do little to it."),
        "bowman" to EnemyDef("siege_bowman", "Bowman", hp = 85f, speed = 1.6f, armor = Armor.LIGHT, bounty = 5, keepDamage = 3, scale = 1f, damage = 14f,
            description = "Quick, and shoots the Keep's guards from afar.", reach = 2.8f),
        "knight" to EnemyDef("siege_knight", "Knight", hp = 240f, speed = 2.0f, armor = Armor.HEAVY, bounty = 9, keepDamage = 6, scale = 1.1f, damage = 20f,
            description = "Rides through the fire and strikes the Keep hard."),
    ).toMap()
    fun invader(unitId: String) = invaders.getValue(unitId)

    /** Campaign troop that can't be recruited at the Barracks. */
    val pikeman = UnitDef(
        "pikeman", "Pikeman", "Long pikes that stop Outriders, Rams and Warlords: triple damage against them.",
        hp = 170f, damage = 13f, range = 1.05f, attackRate = 0.9f, speed = 1.5f,
        cost = Cost(gold = 60, wood = 30), damageType = DamageType.PIERCE, power = 14f,
        squadCost = 180, bonusVs = setOf("outrider", "ram", "warlord"), bonusMult = 3f,
    )

    /** Summoned by the Militia ability (not recruitable). */
    val militia = UnitDef(
        "militia", "Militia", "Peasants with spears, here for a short while.",
        hp = 90f, damage = 8f, range = 0.65f, attackRate = 1.1f, speed = 1.9f,
        cost = Cost(), damageType = DamageType.PIERCE, power = 6f,
    )

    const val ARMY_BASE_CAP = 4
    const val ARMY_CAP_PER_BARRACKS_LEVEL = 4
    const val TROOP_AGGRO_RANGE = 3.6f
    const val MILITIA_SECONDS = 20f
    const val MILITIA_COUNT = 3
    const val TAR_SECONDS = 6f
    const val TAR_SPEED_MULTIPLIER = 0.45f
    /** Fire on a chilled raider shatters the ice: bonus damage. */
    const val SHATTER_MULTIPLIER = 1.6f
    const val BOSS_SUMMON_INTERVAL = 9f
    const val BOSS_SMASH_INTERVAL = 5f
    /** Campaign squads: how far from their post soldiers chase, levels, and the strength each level adds. */
    const val SQUAD_AGGRO_RANGE = 1.9f
    const val SQUAD_MAX_LEVEL = 3
    const val SQUAD_LEVEL_BONUS = 0.5f
    const val NOVA_SECONDS = 3f
    const val NOVA_BOSS_SECONDS = 1.2f
    const val NOVA_CHILL_SECONDS = 2.5f
    const val METEOR_DELAY = 1.1f
    const val RALLY_SECONDS = 10f
    const val RALLY_RATE = 1.4f
    /** Lightning: reach of each jump (tiles) and the share of damage it keeps. */
    const val CHAIN_REACH = 1.9f
    const val CHAIN_FALLOFF = 0.8f
    private val unitMap = (units + militia + pikeman).associateBy { it.id }
    fun unit(id: String) = unitMap.getValue(id)
    fun isUnit(id: String) = id in unitMap

    /** World-map strength of one troop, including veterancy and wounds. */
    fun troopPower(t: TroopData): Float {
        val d = unit(t.defId)
        return d.power * rankDamageMult(rankFor(t.xp)) * (0.35f + 0.65f * (t.hp / d.hp).coerceIn(0f, 1f))
    }

    val buildings: List<BuildingDef> = listOf(
        BuildingDef(
            "house", "House", "Villagers pay taxes in gold.",
            cost = Cost(gold = 40, wood = 30), produces = Cost(gold = 14),
            upgradeCosts = listOf(Cost(60, 40, 10), Cost(100, 60, 30)),
        ),
        BuildingDef(
            "lumber", "Lumber Mill", "Produces wood.",
            cost = Cost(gold = 50, wood = 10), produces = Cost(wood = 18),
            upgradeCosts = listOf(Cost(70, 20, 10), Cost(120, 30, 30)),
        ),
        BuildingDef(
            "quarry", "Quarry", "Produces stone.",
            cost = Cost(gold = 60, wood = 30), produces = Cost(stone = 12),
            upgradeCosts = listOf(Cost(80, 40, 0), Cost(130, 60, 20)),
        ),
        BuildingDef(
            "barracks", "Barracks", "Recruit troops. Each level adds room for 4 more soldiers.",
            cost = Cost(gold = 80, wood = 60, stone = 20), produces = Cost(),
            upgradeCosts = listOf(Cost(120, 60, 40), Cost(200, 80, 80)),
        ),
    )

    /** The Keep itself produces a little of everything. */
    val keepProduction = Cost(gold = 8, wood = 4, stone = 2)

    const val KEEP_MAX_HP = 30
    const val VOLLEY_COOLDOWN = 20f
    const val VOLLEY_RADIUS = 1.8f
    const val VOLLEY_DELAY = 0.7f
    const val SELL_REFUND = 0.6f
    const val CHILLED_SPEED_MULTIPLIER = 0.6f
    const val DEEP_SLOW_MULTIPLIER = 0.45f
    const val BRITTLE_MULTIPLIER = 1.25f
    const val MAX_ARMOR_SHRED = 0.30f
    const val SPECIALIZATION_LEVEL = 3
    val specializationCost = Cost(gold = 75, wood = 25, stone = 20)
    val startResources = Cost(gold = 170, wood = 90, stone = 40)

    /** Returns the tower-specific level-3 specialization branch and combat mechanics. */
    fun specProfile(defId: String, spec: TowerSpecialization): SpecProfile = when (defId) {
        "archer" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Bodkin Arrows", "+25% damage · pierces heavy armor",
                damageMult = 1.25f, armorPierce = 0.45f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Longbow Watch", "+0.9 range · +15% arrow damage",
                damageMult = 1.15f, rangeBonus = 0.9f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Twin Volley", "Fires 2 arrows at once · +15% speed",
                fireRateMult = 1.15f, extraTargets = 1,
            )
        }
        "ballista" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Siege Bolt", "+25% damage · +35% vs Bosses & Rams",
                damageMult = 1.25f, bossDamageBonus = 0.35f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Eagle Eye", "+0.9 range · +15% bolt damage",
                damageMult = 1.15f, rangeBonus = 0.9f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Quick Winch", "+30% attack speed",
                fireRateMult = 1.30f,
            )
        }
        "catapult" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Heavy Boulder", "+25% damage · +0.45 splash radius",
                damageMult = 1.25f, splashBonus = 0.45f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Trebuchet", "+0.9 range · +0.25 splash radius",
                rangeBonus = 0.9f, splashBonus = 0.25f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Greek Pot", "+25% speed · ignites raiders (burn DoT)",
                fireRateMult = 1.25f, burnDps = 7f, burnSeconds = 3f,
            )
        }
        "frost" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Brittle Ice", "+25% damage · hit foes take +25% dmg from all towers",
                damageMult = 1.25f, brittleSeconds = 2.6f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Blizzard", "+0.9 range · +0.45 frost splash radius",
                rangeBonus = 0.9f, splashBonus = 0.45f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Permafrost", "+25% speed · deeper 55% slow & +1s chill",
                fireRateMult = 1.25f, chillBonusSec = 1.0f, deepSlow = true,
            )
        }
        "brazier" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Greek Fire", "+25% damage · burns raiders for 3.5s",
                damageMult = 1.25f, burnDps = 10f, burnSeconds = 3.5f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Inferno", "+0.9 range · +0.40 fire splash radius",
                rangeBonus = 0.9f, splashBonus = 0.40f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Wildfire", "+30% attack speed · +0.20 splash radius",
                fireRateMult = 1.30f, splashBonus = 0.20f,
            )
        }
        "repeater" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Armor Shredder", "+25% damage · bolts shred armor (up to +30% dmg taken)",
                damageMult = 1.25f, shredPerHit = 0.06f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Marksman Bolts", "+0.9 range · +15% bolt damage",
                damageMult = 1.15f, rangeBonus = 0.9f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Twin Crank", "Fires 2 bolts at once · +15% speed",
                fireRateMult = 1.15f, extraTargets = 1,
            )
        }
        "storm" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Overcharge", "+35% lightning damage",
                damageMult = 1.35f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Thunderhead", "+0.9 range · +10% damage",
                damageMult = 1.10f, rangeBonus = 0.9f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Arc Web", "Jumps to 3 more raiders · +10% speed",
                fireRateMult = 1.10f, extraTargets = 3,
            )
        }
        "bombard" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Siege Gun", "+25% damage · +35% vs Bosses & Rams",
                damageMult = 1.25f, bossDamageBonus = 0.35f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Long Barrel", "+0.9 range · +0.30 blast radius",
                rangeBonus = 0.9f, splashBonus = 0.30f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Drilled Crew", "+30% attack speed",
                fireRateMult = 1.30f,
            )
        }
        "dragon" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Elder Flame", "+25% damage · burns twice as hot",
                damageMult = 1.25f, burnDps = 24f, burnSeconds = 3.5f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Great Wings", "+0.9 range · +0.35 fire radius",
                rangeBonus = 0.9f, splashBonus = 0.35f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Dragon Fury", "+30% attack speed",
                fireRateMult = 1.30f,
            )
        }
        "spikes" -> when (spec) {
            TowerSpecialization.POWER -> SpecProfile(
                "Barbed Spikes", "+25% damage · wounds raiders (up to +30% dmg taken)",
                damageMult = 1.25f, shredPerHit = 0.10f,
            )
            TowerSpecialization.REACH -> SpecProfile(
                "Wide Bed", "+0.4 reach",
                rangeBonus = 0.4f,
            )
            TowerSpecialization.RAPID -> SpecProfile(
                "Spring Plate", "+35% attack speed",
                fireRateMult = 1.35f,
            )
        }
        else -> SpecProfile(
            spec.label, spec.benefit,
            damageMult = spec.damageMultiplier,
            rangeBonus = spec.rangeBonus,
            fireRateMult = spec.fireRateMultiplier,
        )
    }

    private val towerMap = (towers + arsenal).associateBy { it.id }
    private val enemyMap = (enemies + invaders.values).associateBy { it.id }
    private val buildingMap = buildings.associateBy { it.id }
    fun tower(id: String) = towerMap.getValue(id)
    fun enemy(id: String) = enemyMap.getValue(id)
    fun building(id: String) = buildingMap.getValue(id)
    fun isTower(id: String) = id in towerMap
    fun isBuilding(id: String) = id in buildingMap

    fun damageMultiplier(type: DamageType, armor: Armor): Float = when (type) {
        DamageType.PIERCE -> if (armor == Armor.LIGHT) 1f else 0.55f
        DamageType.ANTI_ARMOR -> if (armor == Armor.LIGHT) 0.75f else 1.7f
        DamageType.EXPLOSIVE -> if (armor == Armor.LIGHT) 1f else 0.85f
    }

    /** Veterancy: XP needed for ranks I..V. */
    val rankXp = intArrayOf(0, 40, 120, 280, 560)
    fun rankFor(xp: Int): Int {
        var r = 1
        for (i in rankXp.indices) if (xp >= rankXp[i]) r = i + 1
        return r
    }
    fun rankDamageMult(rank: Int) = 1f + 0.1f * (rank - 1)
    fun rankRangeBonus(rank: Int) = 0.12f * (rank - 1)
    fun levelDamageMult(level: Int) = 1f + 0.45f * (level - 1)
    fun levelRangeBonus(level: Int) = 0.3f * (level - 1)
    fun levelRateMult(level: Int) = 1f + 0.12f * (level - 1)
    fun levelProductionMult(level: Int) = 1f + 0.6f * (level - 1)

    fun waveHpScale(wave: Float): Float {
        val n = wave - 1f
        val crowd = if (wave > BIGGEST_CROWD) wave / BIGGEST_CROWD else 1f
        return (1f + 0.14f * n + 0.012f * n * n) * crowd
    }

    /** From this wave on no more raiders come, but stronger ones: nobody wants to wait ten minutes for a battle. */
    private const val BIGGEST_CROWD = 40

    fun waveReward(wave: Int) = 25 + 6 * wave

    /** Number of entry gates open for a wave. */
    fun gatesFor(wave: Int) = if (wave >= 6) 3 else 2

    /** Deterministic wave composition. In a long game wave [wave] is only as strong as [strength]. */
    fun waveComposition(wave: Int, strength: Int = wave): List<Pair<String, Int>> {
        val list = mutableListOf<Pair<String, Int>>()
        val n = minOf(strength, BIGGEST_CROWD)
        list += "raider" to (5 + 2 * n)
        if (n >= 4) list += "outrider" to (n - 2)
        if (n >= 3) list += "brute" to ((n - 1) / 2)
        if (wave % 5 == 0) list += "warlord" to maxOf(1, n / 5)
        return list
    }

    fun waveSpawns(wave: Int, strength: Int = wave): List<SpawnEntry> {
        val gates = gatesFor(wave)
        val out = mutableListOf<SpawnEntry>()
        var t = 0f
        var g = 0
        for ((id, count) in waveComposition(wave, strength)) {
            val gap = when (id) { "outrider" -> 0.6f; "brute" -> 1.3f; "warlord" -> 3f; else -> 0.8f }
            repeat(count) {
                out += SpawnEntry(t, id, g % gates)
                g++
                t += gap
            }
            t += 1.5f
        }
        return out
    }
}
