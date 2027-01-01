package com.marian1x.agesofsiege.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class StructureKind { KEEP, TOWER, WALL, BUILDING }

class Structure(
    val id: Int,
    val kind: StructureKind,
    val defId: String,
    val x: Int,
    val y: Int,
    val w: Int = 1,
    val h: Int = 1,
) {
    var level = 1
    var xp = 0
    var kills = 0
    var cooldown = 0f
    /** Aim direction (radians, world XZ plane) – used by the renderer. */
    var aim = 0f
    /** Seconds since last shot – lets the renderer animate recoil. */
    var sinceShot = 99f
    var invested = Cost()
    /** Selling before this tick gives everything back (undo a misplaced tower). */
    var refundUntil = 0
        internal set
    /** Player slot that built it (co-op battles); 0 otherwise. */
    var owner = 0
        internal set
    var specialization: TowerSpecialization? = null
        internal set
    var priority = TargetPriority.FIRST
        internal set
    /** Bonus from a nearby War Banner (0.12 = +12%). */
    var auraDamage = 0f
        internal set
    var auraRate = 0f
        internal set
    /** Permanent bonus from Glory perks. */
    var perkDamage = 1f
        internal set
    /** Evolution Mode era & Orbital Ark multipliers (1.0f in standard battles). */
    var eraDamageMult = 1f
        internal set
    var eraRangeMult = 1f
        internal set
    /** Spoils of War boons (Endless): damage multiplier, extra attack speed and extra range. */
    var boonDamage = 1f
        internal set
    var boonRate = 0f
        internal set
    var boonRange = 0f
        internal set
    /** Jewels of the online world, see [ItemRules]. */
    var power = 0
        internal set
    var haste = 0
        internal set
    val rank get() = Content.rankFor(xp)
    val cx get() = x + w / 2f
    val cy get() = y + h / 2f
    val towerDef get() = Content.tower(defId)
    val specProfile get() = specialization?.let { Content.specProfile(defId, it) }
    /** What this type learned at mastery 5 and 10 (campaign battles with the player's own cards). */
    var masteryTraits: SpecProfile? = null
        internal set
    /** Everything this tower can do: its specialization and its mastery together. */
    val traits: SpecProfile? get() {
        val learned = masteryTraits ?: return specProfile
        val spec = specialization ?: return learned
        if (mergedFrom != spec) {
            mergedFrom = spec
            merged = Mastery.merge(Content.specProfile(defId, spec), learned)
        }
        return merged
    }
    private var mergedFrom: TowerSpecialization? = null
    private var merged: SpecProfile? = null
    val towerDamage get() = towerDef.damage * Content.levelDamageMult(level) * Content.rankDamageMult(rank) *
        (traits?.damageMult ?: 1f) * (1f + auraDamage) * perkDamage * eraDamageMult * boonDamage * ItemRules.damageMult(power)
    val towerRange get() = (towerDef.range + Content.levelRangeBonus(level) + Content.rankRangeBonus(rank) +
        (traits?.rangeBonus ?: 0f) + boonRange) * eraRangeMult
    val towerFireRate get() = towerDef.fireRate * Content.levelRateMult(level) *
        (traits?.fireRateMult ?: 1f) * (1f + auraRate) * (1f + boonRate) * ItemRules.rateMult(haste)
    val towerSplash get() = if (towerDef.splash > 0f) towerDef.splash + (traits?.splashBonus ?: 0f) else 0f
}

class Enemy(
    val id: Int,
    val def: EnemyDef,
    var x: Float,
    var y: Float,
    val maxHp: Float,
    /** Lateral offset so raiders don't walk in a single file. */
    val lane: Float,
) {
    var hp = maxHp
    var prevX = x
    var prevY = y
    var heading = 0f
    var alive = true
    var lastTile = -1
    var slowTimer = 0f
    /** Permafrost deeper chill duration. */
    var deepSlowTimer = 0f
    /** Frost Nova: frozen solid, neither moves nor fights. */
    var frozenTimer = 0f
    /** Brittle Ice: takes +25% damage from all sources while active. */
    var brittleTimer = 0f
    /** Greek Fire / Greek Pot: burning DoT state. */
    var burnTimer = 0f
    var burnDps = 0f
    internal var burnOwnerId = 0
    internal var burnPayer = 0
    /** Armor Shredder: stacks extra vulnerability (0..MAX_ARMOR_SHRED). */
    var armorShred = 0f
    var attackCd = 0f
    /** True while fighting a troop (stands still). */
    var engaged = false
    /** Non-zero for soldiers of another player's assault (multiplayer). */
    var assaultId = 0
    /** Place in the army of the ruler who besieges this base, or -1. */
    internal var soldier = -1
    /** Bosses: angry below half health (faster, summons, smashes walls). */
    var enraged = false
    internal var summonTimer = 0f
    internal var smashTimer = 0f
    internal var healTimer = 0f
    /** True while standing in a tar pit (renderer shows it). */
    var inTar = false
        internal set
}

/** A recruited soldier defending the base. */
class Troop(
    val id: Int,
    val def: UnitDef,
    var x: Float,
    var y: Float,
    var hp: Float,
    var xp: Int,
    var kills: Int,
) {
    var prevX = x
    var prevY = y
    var heading = 0f
    var cooldown = 0f
    var sinceAttack = 99f
    var alive = true
    /** True when moving (for walk animation). */
    var moving = false
    /** Summoned militia: seconds left (negative = permanent soldier). */
    var ttl = -1f
    /** Where a summoned soldier guards (NaN = the Keep's rally point). */
    var homeX = Float.NaN
    var homeY = Float.NaN
    /** Player slot whose ability summoned it (kill gold goes there). */
    var owner = 0
    /** Campaign squad this soldier belongs to (0 = none), its full health and its damage multiplier. */
    var squadId = 0
    var maxHp = def.hp
    var might = 1f
    val summoned get() = ttl >= 0f
    val rank get() = Content.rankFor(xp)
    fun toData() = TroopData(def.id, hp, xp, kills)
}

class Projectile(
    val id: Int,
    val ownerId: Int,
    val visual: String,
    val type: DamageType,
    val damage: Float,
    val splash: Float,
    val homing: Boolean,
    val targetId: Int,
    var x: Float,
    var y: Float,
    var tx: Float,
    var ty: Float,
    val speed: Float,
    val chillSeconds: Float = 0f,
    /** Lobbed shots can't hit flyers. */
    val groundOnly: Boolean = false,
    val armorPierce: Float = 0f,
    val bossDamageBonus: Float = 0f,
    val deepSlow: Boolean = false,
    val brittleSeconds: Float = 0f,
    val burnDps: Float = 0f,
    val burnSeconds: Float = 0f,
    val shredPerHit: Float = 0f,
) {
    var prevX = x
    var prevY = y
    val startX = x
    val startY = y
    var totalDist = max(0.01f, dist(x, y, tx, ty))
    var alive = true
    /** 0..1 flight progress (for arcs). */
    var progress = 0f
}

/**
 * A campaign squad guarding a post on the battlefield. Hired once with gold; fallen soldiers are replaced after a
 * while, and the squad can be moved for free or trained to a higher level.
 */
class Squad(
    val id: Int, val def: UnitDef, val owner: Int, var x: Float, var y: Float,
    /** Mastery level of this troop card. */
    val mastery: Int = 1,
) {
    /** Soldiers when complete (a mastered squad has one more). */
    val size: Int = def.squadSize + if (mastery >= Mastery.MAX_LEVEL) 1 else 0
    private val seasoned = mastery >= Mastery.FIRST_PERK
    /** Drilled Ranks (Spoils of War). */
    internal var drill = 0f
    var level = 1
        internal set
    var kills = 0
        internal set
    /** Soldier in each place (troop id, or -1 while it waits for a replacement) and the seconds left to wait. */
    internal val soldiers = IntArray(size) { -1 }
    internal val waits = FloatArray(size)
    val alive: Int get() = soldiers.count { it >= 0 }
    /** Seconds until the next replacement arrives (0 = the squad is complete). */
    val nextReplacement: Float get() = soldiers.indices.filter { soldiers[it] < 0 }.minOfOrNull { waits[it] } ?: 0f
    private val strength get() = (1f + Content.SQUAD_LEVEL_BONUS * (level - 1)) * (1f + Mastery.bonus(mastery)) * (1f + drill)
    /** Damage and health multipliers of its soldiers. */
    val might get() = strength * if (seasoned && (def.id == "bowman" || def.id == "pikeman")) 1.25f else 1f
    val toughness get() = strength * if (seasoned && def.id == "swordsman") 1.25f else 1f
    val respawnSeconds get() = def.respawnSeconds * if (seasoned && def.id == "knight") 0.65f else 1f

    fun postX(place: Int) = x + (place - (size - 1) / 2f) * 0.45f
    fun postY(place: Int) = y + if (size == 3 && place == 1 || size == 4 && (place == 1 || place == 2)) 0.35f else 0f
}

class PendingVolley(val x: Float, val y: Float, var timer: Float, val damage: Float, val owner: Int = 0)

/**
 * Deterministic trigonometry: [StrictMath] gives bit-identical results on every JVM and Android device,
 * which lockstep multiplayer needs (kotlin.math may use faster, platform-dependent intrinsics).
 */
internal object Det {
    fun sin(a: Float) = StrictMath.sin(a.toDouble()).toFloat()
    fun cos(a: Float) = StrictMath.cos(a.toDouble()).toFloat()
    fun atan2(y: Float, x: Float) = StrictMath.atan2(y.toDouble(), x.toDouble()).toFloat()
}

class TarPit(val x: Float, val y: Float, var timer: Float)

enum class Phase { PREP, ACTIVE }

enum class Outcome { WON, LOST }

/** Numbers collected during one battle (results screen, achievements, quests). */
class BattleStats {
    var kills = 0
    val killsByType = HashMap<String, Int>()
    val killsByTower = HashMap<String, Int>()
    val killsByTroop = HashMap<String, Int>()
    val castsByAbility = HashMap<Ability, Int>()
    /** Mastery points earned by card id. */
    val masteryPoints = HashMap<String, Int>()
    internal fun learn(cardId: String, points: Int) { masteryPoints[cardId] = (masteryPoints[cardId] ?: 0) + points }
    var killScore = 0
    var shatters = 0
    var bossKills = 0
    var abilitiesUsed = 0
    var goldEarned = 0
    var towersBuilt = 0
    var wallsBuilt = 0
    var earlyCallSeconds = 0
    /** Co-op battles: kills and gold earned per player slot. */
    val killsByPlayer = IntArray(4)
    val goldByPlayer = IntArray(4)
}

sealed class GameEvent {
    data class Shot(val structureId: Int, val visual: String) : GameEvent()
    data class Hit(
        val x: Float, val y: Float, val damage: Int, val type: DamageType, val splash: Float, val visual: String = "",
    ) : GameEvent()
    data class EnemyDied(val enemyId: Int, val defId: String, val x: Float, val y: Float, val bounty: Int) : GameEvent()
    data class RankUp(val structureId: Int, val rank: Int) : GameEvent()
    data class WaveStarted(val wave: Int) : GameEvent()
    data class WaveCleared(val wave: Int, val reward: Int) : GameEvent()
    data class KeepHit(val damage: Int, val x: Float, val y: Float) : GameEvent()
    data class RaidLost(val wave: Int) : GameEvent()
    data class VolleyCast(val x: Float, val y: Float) : GameEvent()
    data class VolleyImpact(val x: Float, val y: Float) : GameEvent()
    data class Built(val structureId: Int) : GameEvent()
    data class Removed(val structureId: Int) : GameEvent()
    data class Upgraded(val structureId: Int, val level: Int) : GameEvent()
    data class Specialized(val structureId: Int, val specialization: TowerSpecialization) : GameEvent()
    data class TroopRecruited(val troopId: Int) : GameEvent()
    data class TroopDied(val troopId: Int, val defId: String, val x: Float, val y: Float) : GameEvent()
    /** Narrative message for the player (expeditions, rival news...). */
    data class Report(val text: String, val good: Boolean) : GameEvent()
    /** Another player's assault arrived at the gates. */
    data class AssaultStarted(val assaultId: Int, val units: Int, val from: String) : GameEvent()
    /** All soldiers of an assault are dead or reached the keep. */
    data class AssaultEnded(val assaultId: Int, val total: Int, val killed: Int, val reached: Int) : GameEvent()
    // Campaign levels and new mechanics.
    data class LevelWon(val stars: Int, val leaks: Int, val score: Int) : GameEvent()
    data class LevelLost(val wave: Int, val score: Int) : GameEvent()
    data class Shatter(val x: Float, val y: Float, val damage: Int) : GameEvent()
    data class Healed(val x: Float, val y: Float) : GameEvent()
    data class BossEnraged(val enemyId: Int, val x: Float, val y: Float) : GameEvent()
    data class BossSummon(val x: Float, val y: Float) : GameEvent()
    data class WallSmashed(val structureId: Int, val x: Float, val y: Float) : GameEvent()
    data class Split(val x: Float, val y: Float, val count: Int) : GameEvent()
    data class TarCast(val x: Float, val y: Float) : GameEvent()
    data class MilitiaArrived(val x: Float, val y: Float) : GameEvent()
    data class CharmUsed(val charm: Charm, val x: Float, val y: Float) : GameEvent()
    data class MilitiaGone(val troopId: Int, val x: Float, val y: Float) : GameEvent()
    /** Endless: wave [wave] was cleared and the player may pick one of [options]. */
    data class SpoilsOffered(val wave: Int, val options: List<Boon>) : GameEvent()
    data class SpoilsChosen(val boon: Boon, val stacks: Int, val gold: Int) : GameEvent()
    /** A structure was sold; [full] when it was an undo (everything refunded). */
    data class Sold(val structureId: Int, val x: Float, val y: Float, val gold: Int, val full: Boolean) : GameEvent()
    /** A Treasure Wagon entered the battlefield. */
    data class TreasureSighted(val enemyId: Int, val x: Float, val y: Float) : GameEvent()
    /** A Treasure Wagon reached the Keep and slipped away with its gold. */
    data class TreasureEscaped(val x: Float, val y: Float) : GameEvent()
    // Campaign cards.
    /** Lightning from a tower through every raider in [points] (x, y pairs). */
    data class Lightning(val structureId: Int, val points: List<Pair<Float, Float>>) : GameEvent()
    data class NovaCast(val x: Float, val y: Float, val frozen: Int) : GameEvent()
    data class MeteorCast(val x: Float, val y: Float) : GameEvent()
    data class MeteorImpact(val x: Float, val y: Float) : GameEvent()
    data object RallyCast : GameEvent()
    data class SquadHired(val squadId: Int, val x: Float, val y: Float) : GameEvent()
    data class SquadMoved(val squadId: Int, val x: Float, val y: Float) : GameEvent()
    data class SquadTrained(val squadId: Int, val level: Int, val x: Float, val y: Float) : GameEvent()
    /** A replacement soldier joined its squad. */
    data class SoldierArrived(val troopId: Int, val x: Float, val y: Float) : GameEvent()
}

/** Every player action is a command. Co-op battles send them over the network and the server validates them. */
@kotlinx.serialization.Serializable
sealed class Command {
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("place")
    data class Place(val defId: String, val x: Int, val y: Int) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("upgrade")
    data class Upgrade(val structureId: Int) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("specialize")
    data class Specialize(val structureId: Int, val specialization: TowerSpecialization) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("sell")
    data class Sell(val structureId: Int) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("wave")
    data object StartWave : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("volley")
    data class CastVolley(val x: Float, val y: Float) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("cast")
    data class CastAbility(val ability: Ability, val x: Float, val y: Float) : Command()
    /** Online cities only, and paid with charges, see [CityBattle]. */
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("charm")
    data class UseCharm(val charm: Charm) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("priority")
    data class SetPriority(val structureId: Int, val priority: TargetPriority) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("recruit")
    data class Recruit(val unitId: String) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("boon")
    data class ChooseBoon(val boon: Boon) : Command()
    /** Hires the squad of [unitId] and posts it at a point on the raiders' path. */
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("hire")
    data class HireSquad(val unitId: String, val x: Float, val y: Float) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("march")
    data class MoveSquad(val squadId: Int, val x: Float, val y: Float) : Command()
    @kotlinx.serialization.Serializable @kotlinx.serialization.SerialName("train")
    data class TrainSquad(val squadId: Int) : Command()
}

sealed class CommandResult {
    object Ok : CommandResult()
    data class Rejected(val reason: String) : CommandResult()
}

class Obstacle(val x: Int, val y: Int, val kind: Int, val variant: Int)

/**
 * The base defense simulation. Runs at a fixed tick ([DT]) and is fully deterministic for a given seed
 * and command sequence.
 *
 * Without a [setup] it is the endless home base of the realm (sandbox). With a [setup] it is a campaign level:
 * a fixed battlefield, a set number of waves, gold only, and a win/lose [outcome].
 */
class BaseGame(val seed: Long = 1234L, val setup: BattleSetup? = null) {
    companion object {
        const val WIDTH = 26
        const val HEIGHT = 16
        const val DT = 1f / 30f
        const val FIRST_WAVE_DELAY = 40f
        const val WAVE_DELAY = 25f
        const val LEVEL_FIRST_DELAY = 30f
        const val LEVEL_WAVE_DELAY = 18f
        private const val FLYER_REACH = 1.2f
        /** During a wave, a new tower can be sold back for its full price this long (3 s). */
        const val UNDO_TICKS = 90
        /** Chance that a Treasure Wagon joins a level wave (from wave 3, never with a boss). */
        const val TREASURE_CHANCE = 0.3f
        /** Owner of what the weapons on the Keep shoot: no structure, so nobody gains experience. */
        const val KEEP_CREW = 0
        const val KEEP_BOW_RANGE = 5.6f
        const val KEEP_GUN_RANGE = 6.6f
    }

    val width = WIDTH
    val height = HEIGHT
    private val rng = Rng(seed)
    val level: LevelDef? = setup?.level
    val mode: LevelMode? = setup?.mode
    /** Levels only use gold; wood and stone costs are paid in gold. */
    val goldOnly = setup != null
    /** Road levels: raiders stay on the road, towers go on the grass beside it. */
    val roadsOnly = level?.roads == true
    /** Players sharing this battlefield (co-op battles), each with their own gold. */
    val playerCount: Int = (setup?.players ?: 1).coerceIn(1, 4)

    private fun startPurse() = MutableRes(
        if (setup == null) Content.startResources else Cost(gold = setup.startingGold),
    )

    /** Gold (and wood/stone in the realm) of each player. */
    val purses: Array<MutableRes> = Array(playerCount) { startPurse() }
    /** The first (or only) player's resources. */
    val res: MutableRes get() = purses[0]
    fun purse(player: Int): MutableRes = purses[player.coerceIn(0, playerCount - 1)]
    val structures = LinkedHashMap<Int, Structure>()
    val enemies = ArrayList<Enemy>()
    val projectiles = ArrayList<Projectile>()
    val obstacles = ArrayList<Obstacle>()
    val volleys = ArrayList<PendingVolley>()
    val tarPits = ArrayList<TarPit>()
    /** Smoke thrown by besiegers: towers inside can't shoot. */
    val smokes = ArrayList<TarPit>()
    val meteors = ArrayList<PendingVolley>()
    val squads = ArrayList<Squad>()
    /** Rally Horn: seconds of faster attacks left. */
    var rallyTimer = 0f
        private set
    val events = ArrayList<GameEvent>()
    val troops = ArrayList<Troop>()
    val stats = BattleStats()
    /** Spoils of War: Endless battles offer a boon every [Spoils.EVERY] waves (solo only). */
    val spoilsEnabled: Boolean = setup != null && setup.mode.endless && setup.players == 1
    /** Campaign battles with the player's own cards offer one boon halfway (0 = never). The tutorial level stays simple. */
    val halfwayWave: Int = if (setup?.loadout == null || setup.players != 1 || setup.mode.endless || setup.level.id == "1-1") 0
        else setup.level.waveCount / 2
    /** Boons taken so far, with how many times each was taken. */
    val boons = LinkedHashMap<Boon, Int>()
    fun boonStacks(b: Boon): Int = boons[b] ?: 0
    /** Boons waiting for the player's choice (empty when none). The next wave waits until one is picked. */
    var boonOffer: List<Boon> = emptyList()
        private set
    /** Ground of every tile (all grass in the sandbox). */
    val tiles: Array<Tile> = level?.map?.tiles?.copyOf() ?: Array(WIDTH * HEIGHT) { Tile.GRASS }

    /** Raider HP multiplier (difficulty, cleared camps) – set by the campaign. */
    var hpModifier = 1f
    /** Resource production multiplier (game pace & evolution era) – set by the campaign. */
    var productionMult = 1f
    /** Long games: raiders grow as wave^[waveExponent], and breaks are [breather] times as long. Set by the campaign. */
    internal var waveExponent = 1f
    internal var breather = 1f
    /** The wave of a fast game that has raiders as strong as the current ones. */
    val waveStrength: Float get() = if (setup != null || waveExponent == 1f) wave.toFloat() else wave.toFloat().pow(waveExponent)
    /** Current Evolution Mode era (always MEDIEVAL in campaign levels & quick play). */
    var era: Era = Era.MEDIEVAL
        private set
    private var eraDamageMult = 1f
    private var eraRangeMult = 1f

    fun applyEvolution(newEra: Era, arkDefenseMult: Float = 1f) {
        era = newEra
        eraDamageMult = newEra.towerDmgMult * arkDefenseMult
        eraRangeMult = newEra.towerRangeMult
        for (s in structures.values) {
            s.eraDamageMult = eraDamageMult
            s.eraRangeMult = eraRangeMult
        }
        recomputeAuras()
    }
    /** Extra army cap provided by founded Realm colonies. */
    var colonyArmyBonus = 0
    internal var armoryTroopDamage = 1f
    /** Part of every blow the soldiers of this base feel. */
    private var troopHurt = 1f
    /** Weapons on the towers of the Keep, see [KeepWork]. */
    var keepArchers = 0
        private set
    var keepCannons = 0
        private set
    private var keepBowCooldown = 0f
    private var keepGunCooldown = 0f

    /** What jewels and artifacts did for the Keep and the soldiers of an online city. */
    internal fun equip(city: CityState) {
        armoryTroopDamage = ItemRules.armyMult(city.armor) * (if (city.blessed(Blessing.VALOR)) BurnRules.VALOR else 1f)
        troopHurt = ItemRules.armyHurt(city.armor)
        keepArchers = city.keepArchers
        keepCannons = city.keepCannons
        // Hunts are for practice: the big guns are not wasted on them.
        keepLoaded = city.loaded && city.raid?.hunt != true
    }

    /** The weapons of the Keep have charges. */
    var keepLoaded = false
        private set
    /** Walls that were smashed in this battle. */
    private val smashed = ArrayList<SavedStructure>()
    /** There is something that [Charm.MEND] could mend. */
    val hurt: Boolean get() = smashed.isNotEmpty() || keepHp < keepMaxHp

    /** A burned jewel works its wonder, see [Charm]. */
    private fun useCharm(charm: Charm): CommandResult {
        when (charm) {
            Charm.MEND -> {
                for (w in smashed) {
                    val i = idx(w.x, w.y)
                    // Not on top of somebody who stands in the gap.
                    if (occupant[i] >= 0 || enemies.any { it.alive && enemyTile(it) == i } || troops.any { it.alive && it.x.toInt() == w.x && it.y.toInt() == w.y }) continue
                    val s = restore(w) ?: continue
                    if (pathsOk()) events += GameEvent.Built(s.id) else removeStructure(s)
                }
                smashed.clear()
                recomputeFlow()
                keepHp = min(keepMaxHp, keepHp + keepMaxHp / 3)
            }
            Charm.CALL -> {
                val def = Content.unit("knight")
                val (x, y) = rallyPoint()
                repeat(BurnRules.knights(keep.level)) { k ->
                    val t = Troop(nextId++, def, x - 0.4f * (k / 3), y + (k % 3 - 1) * 0.5f, def.hp * (1f + 0.04f * (waveStrength - 1f)), 0, 0)
                    t.maxHp = t.hp
                    // They stay until the battle is over.
                    t.ttl = CityRules.RAID_MAX_TICKS * DT + 60f
                    t.homeX = t.x
                    t.homeY = t.y
                    troops += t
                }
            }
        }
        events += GameEvent.CharmUsed(charm, keep.cx, keep.cy)
        return CommandResult.Ok
    }
    /** Rival soldiers that will join the next wave. */
    var pendingRivalUnits = 0
    /** Permanent soldiers on expeditions, by unit type. */
    var awayRoster: Map<String, Int> = emptyMap()
    val awayTroops: Int get() = awayRoster.values.sum()

    fun addAwayTroops(troops: Iterable<TroopData>) {
        val updated = awayRoster.toMutableMap()
        for (troop in troops) updated[troop.defId] = (updated[troop.defId] ?: 0) + 1
        awayRoster = updated
    }

    // Multiplayer assaults: enemy soldiers sent by another player, spawned outside the wave cycle.
    private class AssaultSpawn(var delay: Float, val gate: Int, val assaultId: Int, val enemyId: String, val hp: Float)
    private class AssaultTrack(val total: Int, var killed: Int = 0, var reached: Int = 0)
    private val assaultQueue = ArrayList<AssaultSpawn>()
    private val assaults = HashMap<Int, AssaultTrack>()

    /** Number of assaults still in progress (spawning or alive). */
    val activeAssaults: Int get() = assaults.size

    /** Another ruler besieges this base: no waves come, and the battle ends when the Keep falls. */
    var besieged = false
        private set
    private val fallen = LinkedHashSet<Int>()
    /** Places of the besiegers who died, see [invade]. */
    val fallenInvaders: Set<Int> get() = fallen

    internal fun besiege() {
        besieged = true
        events.clear()
    }

    /** One besieger marches in through gate [gate] with [might] times the normal health. */
    internal fun invade(def: EnemyDef, gate: Int, might: Float, place: Int) {
        val (sx, sy) = spawnPoint(gates[gate % gates.size])
        enemies += Enemy(nextId++, def, sx, sy, def.hp * might, rng.range(-0.28f, 0.28f)).also { it.soldier = place }
    }

    internal fun smoke(x: Float, y: Float, seconds: Float) {
        smokes += TarPit(x, y, seconds)
    }

    /** Entry gates on the map edge (tile coordinates). */
    val gates: List<Pair<Int, Int>> = level?.map?.gates ?: listOf(0 to 3, 0 to 12, 12 to 0)

    private var keepHpBonus = 0
    val keepMaxHp: Int get() = when {
        setup == null -> Content.KEEP_MAX_HP + keepHpBonus
        setup.mode == LevelMode.IRON -> 1
        else -> ((setup.level.keepHp + 4 * setup.perk("stonework")) * (if (setup.has(BattleModifier.FRAGILE)) 0.5f else 1f)).toInt().coerceAtLeast(1) +
            5 * boonStacks(Boon.BASTION)
    }

    /** Last wave of a level (endless and the sandbox go on forever). */
    val totalWaves: Int = if (level != null && mode?.endless != true) level.waveCount else Int.MAX_VALUE

    var wave = 1
        private set
    var phase = Phase.PREP
        private set
    var countdown = if (setup == null) FIRST_WAVE_DELAY else LEVEL_FIRST_DELAY
        private set
    var keepHp = keepMaxHp
        private set
    var time = 0f
        private set
    var tick = 0
        private set
    var bestWave = 0
        private set
    /** Raiders that reached the Keep (decides the stars). */
    var leaks = 0
        private set
    var outcome: Outcome? = null
        private set
    val stars: Int get() = if (outcome == Outcome.WON) level?.starsFor(leaks) ?: 0 else 0

    private val cooldowns = Array(playerCount) { HashMap<Ability, Float>() }
    fun cooldown(a: Ability, player: Int = 0) = cooldowns[player.coerceIn(0, playerCount - 1)][a] ?: 0f
    fun cooldownMax(a: Ability): Float {
        var c = a.cooldown
        if (setup != null) {
            c *= 1f - 0.1f * setup.perk("tactics")
            if (setup.has(BattleModifier.STORM)) c *= 0.5f
            c *= 1f - 0.2f * boonStacks(Boon.QUICK_COMMAND)
            if (setup.loadout != null) {
                c *= 1f - Mastery.bonus(mastery(a.name))
                if (carries(Relic.FEATHER)) c *= 0.82f
                if (a == Ability.METEOR && knows(a, Mastery.MAX_LEVEL)) c *= 0.75f
            }
        }
        return c
    }
    val volleyCooldown: Float get() = cooldown(Ability.VOLLEY)

    fun abilityAllowed(a: Ability): Boolean = when {
        setup == null -> a in Ability.realm
        setup.has(BattleModifier.NO_ABILITIES) -> false
        else -> a in setup.abilities
    }

    private val blocked = BooleanArray(WIDTH * HEIGHT)
    private val goal = BooleanArray(WIDTH * HEIGHT)
    private val occupant = IntArray(WIDTH * HEIGHT) { -1 }
    val flow = FlowField(WIDTH, HEIGHT)
    private val scratch = IntArray(WIDTH * HEIGHT)
    private var spawnQueue = ArrayDeque<SpawnEntry>()
    private val pendingEnemies = ArrayList<Enemy>()
    private var waveTime = 0f
    private var nextId = 1

    val keep: Structure

    init {
        for (i in 0 until WIDTH * HEIGHT) blocked[i] = !terrainWalkable(i)
        val kx = level?.map?.keepX ?: 21
        val ky = level?.map?.keepY ?: 7
        keep = Structure(nextId++, StructureKind.KEEP, "keep", kx, ky, 2, 2)
        addStructure(keep)
        if (level == null) generateObstacles() else levelObstacles()
        recomputeFlow()
        // The Twin Crown: a boon before the first wave.
        if (setup?.loadout?.relic == Relic.CROWN && setup.level.id != "1-1") {
            boonOffer = Spoils.offer(seed, 0, eligibleBoons())
            events += GameEvent.SpoilsOffered(0, boonOffer)
        }
    }

    // ---------------------------------------------------------------- map helpers

    fun idx(x: Int, y: Int) = y * WIDTH + x
    fun inBounds(x: Int, y: Int) = x in 0 until WIDTH && y in 0 until HEIGHT
    fun isBlocked(x: Int, y: Int) = blocked[idx(x, y)]
    fun tileAt(x: Int, y: Int) = tiles[idx(x, y)]
    fun structureAt(x: Int, y: Int): Structure? = if (!inBounds(x, y)) null else structures[occupant[idx(x, y)]]
    fun isGateTile(x: Int, y: Int) = gates.any { it.first == x && it.second == y }
    fun activeGates() = if (level == null) Content.gatesFor(wave) else gates.size

    private fun terrainWalkable(i: Int) = LevelMaps.walkable(tiles[i], roadsOnly)

    /** Towers the player may build here. */
    fun availableTowers(): List<String> {
        val s = setup ?: return Content.towers.map { it.id }
        return s.towers.filter { id ->
            !(id == "wall" && (roadsOnly || s.has(BattleModifier.NO_WALLS)))
        }
    }

    /** Mastery level of a card in this battle (1 = nothing special, always so with shared gear). */
    fun mastery(cardId: String): Int = setup?.loadout?.masteryOf(cardId) ?: 1
    private fun knows(a: Ability, level: Int) = mastery(a.name) >= level
    private fun carries(r: Relic) = setup?.loadout?.relic == r
    /** What makes the squads stronger in this battle: drill boons and the Veterans' Horn. */
    private fun squadDrill() = 0.25f * boonStacks(Boon.DRILL) + (if (carries(Relic.HORN)) 0.2f else 0f)
    /** Towers standing now, and how many this battle allows (0 = no limit). */
    val towerCount: Int get() = structures.values.count { it.kind == StructureKind.TOWER }
    val maxTowers: Int = setup?.level?.trial?.maxTowers ?: 0

    /** Troops the player may hire here. */
    fun availableTroops(): List<String> = setup?.loadout?.troops.orEmpty()
    fun squadOf(unitId: String, player: Int = 0): Squad? = squads.firstOrNull { it.def.id == unitId && it.owner == player }
    fun trainCost(s: Squad): Int? = if (s.level >= Content.SQUAD_MAX_LEVEL) null else s.def.squadCost * (s.level + 1) / 2

    /** Why a squad can't guard this point (null = fine). */
    fun canPost(x: Float, y: Float): String? {
        if (!x.isFinite() || !y.isFinite()) return "Invalid target"
        val tx = floor(x).toInt()
        val ty = floor(y).toInt()
        return if (!inBounds(tx, ty) || blocked[idx(tx, ty)]) {
            if (roadsOnly) "Troops guard the road" else "Troops can't stand there"
        } else null
    }

    private fun generateObstacles() {
        // Natural clutter (trees, rocks) – avoid the Keep surroundings, gates and edges.
        val count = 20
        var tries = 0
        while (obstacles.size < count && tries < 500) {
            tries++
            val x = 2 + rng.nextInt(WIDTH - 4)
            val y = 1 + rng.nextInt(HEIGHT - 2)
            if (abs(x - 21.5f) < 4f && abs(y - 7.5f) < 4f) continue
            if (gates.any { abs(it.first - x) + abs(it.second - y) < 3 }) continue
            val i = idx(x, y)
            if (blocked[i]) continue
            blocked[i] = true
            if (!pathsOk()) {
                blocked[i] = false
                continue
            }
            val kind = if (rng.nextFloat() < 0.65f) 0 else 1
            tiles[i] = if (kind == 0) Tile.TREE else Tile.ROCK
            obstacles += Obstacle(x, y, kind, rng.nextInt(1000))
        }
    }

    private fun levelObstacles() {
        for (y in 0 until HEIGHT) for (x in 0 until WIDTH) {
            when (tiles[idx(x, y)]) {
                Tile.TREE -> obstacles += Obstacle(x, y, 0, rng.nextInt(1000))
                Tile.ROCK -> obstacles += Obstacle(x, y, 1, rng.nextInt(1000))
                else -> Unit
            }
        }
    }

    private fun addStructure(s: Structure) {
        s.eraDamageMult = eraDamageMult
        s.eraRangeMult = eraRangeMult
        structures[s.id] = s
        for (yy in s.y until s.y + s.h) for (xx in s.x until s.x + s.w) {
            val i = idx(xx, yy)
            if (s.kind != StructureKind.TOWER || !s.towerDef.trap) blocked[i] = true
            occupant[i] = s.id
            if (s.kind == StructureKind.KEEP) goal[i] = true
        }
        if (s.kind == StructureKind.TOWER) {
            applyBoons(s)
            recomputeAuras()
        }
    }

    private fun applyBoons(s: Structure) {
        var damage = 1f
        for ((b, n) in boons) if (s.defId in b.towers) damage += b.damagePerStack * n
        s.boonDamage = damage
        s.boonRate = 0.10f * boonStacks(Boon.WAR_DRUMS)
        s.boonRange = 0.4f * boonStacks(Boon.EAGLE_EYE)
        if (carries(Relic.LANTERN)) s.boonRange += 0.3f
    }

    /** Boons that can still be offered: not maxed, useful with this level's towers and abilities. */
    private fun eligibleBoons(): List<Boon> {
        val towers = availableTowers()
        return Boon.entries.filter { b ->
            boonStacks(b) < b.maxStacks &&
                (b.towers.isEmpty() || b.towers.any { it in towers }) &&
                (b != Boon.QUICK_COMMAND || Ability.entries.any { abilityAllowed(it) }) &&
                (b != Boon.MENDING || keepHp < keepMaxHp) &&
                (b != Boon.BASTION || mode != LevelMode.IRON) &&
                (b != Boon.DRILL || availableTroops().isNotEmpty())
        }
    }

    private fun chooseBoon(b: Boon): CommandResult {
        if (b !in boonOffer) return CommandResult.Rejected("Those spoils are not on offer")
        boonOffer = emptyList()
        boons[b] = boonStacks(b) + 1
        var gold = 0
        when (b) {
            Boon.BASTION -> keepHp = min(keepMaxHp, keepHp + 5)
            Boon.MENDING -> keepHp = min(keepMaxHp, keepHp + 8)
            Boon.WAR_CHEST -> {
                gold = Spoils.warChestGold(wave)
                res.gold += gold
                stats.goldEarned += gold
                stats.goldByPlayer[0] += gold
            }
            else -> Unit
        }
        for (s in structures.values) if (s.kind == StructureKind.TOWER) applyBoons(s)
        recomputeAuras()
        if (b == Boon.DRILL) for (s in squads) {
            s.drill = squadDrill()
            refit(s)
        }
        events += GameEvent.SpoilsChosen(b, boonStacks(b), gold)
        return CommandResult.Ok
    }

    private fun removeStructure(s: Structure) {
        structures.remove(s.id)
        for (yy in s.y until s.y + s.h) for (xx in s.x until s.x + s.w) {
            val i = idx(xx, yy)
            blocked[i] = !terrainWalkable(i)
            occupant[i] = -1
        }
        if (s.kind == StructureKind.TOWER) recomputeAuras()
    }

    /** War Banners: every tower takes the best bonus of the banners that reach it. */
    private fun recomputeAuras() {
        val banners = structures.values.filter { it.kind == StructureKind.TOWER && it.towerDef.isSupport }
        for (s in structures.values) {
            if (s.kind != StructureKind.TOWER || s.towerDef.isSupport) continue
            var d = 0f
            var r = 0f
            for (b in banners) {
                if (dist(b.cx, b.cy, s.cx, s.cy) > b.towerRange + 0.01f) continue
                val f = 1f + 0.5f * (b.level - 1)
                val learned = if (setup?.loadout == null) 1f else b.perkDamage * (b.masteryTraits?.damageMult ?: 1f)
                d = max(d, b.towerDef.auraDamage * f * learned)
                r = max(r, b.towerDef.auraRate * f * learned)
            }
            s.auraDamage = d
            s.auraRate = r
        }
    }

    private fun recomputeFlow() = flow.compute(blocked, goal)

    private fun pathsOk(): Boolean {
        flow.compute(blocked, goal, scratch)
        for ((gx, gy) in gates) if (scratch[idx(gx, gy)] == FlowField.INF) return false
        for (e in enemies) {
            if (e.def.flying) continue
            val t = enemyTile(e)
            if (t >= 0 && !blocked[t] && scratch[t] == FlowField.INF) return false
        }
        return true
    }

    private fun enemyTile(e: Enemy): Int {
        val tx = floor(e.x).toInt()
        val ty = floor(e.y).toInt()
        return if (inBounds(tx, ty)) idx(tx, ty) else -1
    }

    // ---------------------------------------------------------------- commands

    fun canPlace(defId: String, x: Int, y: Int, player: Int = 0): String? {
        val res = purse(player)
        if (!inBounds(x, y)) return "Outside the base"
        val i = idx(x, y)
        if (occupant[i] >= 0) return "Tile is occupied"
        val trap = Content.isTower(defId) && Content.tower(defId).trap
        if (trap && roadsOnly && tiles[i] == Tile.GRASS) return "Traps go on the road"
        when (tiles[i]) {
            Tile.ROAD -> if (!trap) return "Can't build on the road"
            Tile.WATER -> return "Can't build on water"
            Tile.TREE, Tile.ROCK -> return "Tile is occupied"
            Tile.GRASS -> Unit
        }
        if (isGateTile(x, y)) return "Can't build on a gate"
        if (level != null) {
            if (Content.isBuilding(defId)) return "Only towers can be built in battle"
            if (defId !in availableTowers()) {
                return if (defId == "wall") "Walls are useless here – raiders stay on the road" else "Not available in this battle"
            }
        }
        val maxCount = if (Content.isTower(defId)) Content.tower(defId).maxCount else 0
        if (maxCount > 0 && structures.values.count { it.defId == defId && it.owner == player } >= maxCount) {
            return "Only $maxCount ${Content.tower(defId).name} per battle"
        }
        if (maxTowers > 0 && Content.isTower(defId) && !Content.tower(defId).isWall && towerCount >= maxTowers) {
            return "Only $maxTowers towers here. Sell one to move it."
        }
        if (!trap && enemies.any { it.alive && !it.def.flying && enemyTile(it) == i }) return "Enemies in the way"
        val cost = costOf(defId)
        if (!res.canAfford(cost)) return "Not enough ${if (goldOnly) "gold" else "resources"}"
        if (!blocked[i] && !trap) {
            blocked[i] = true
            val ok = pathsOk()
            blocked[i] = false
            if (!ok) return "That would block every path"
        }
        return null
    }

    /** Traces the current flow-field path from a gate tile to the Keep (tile centers) for UI preview. */
    fun tracePathFrom(startX: Int, startY: Int): List<Pair<Float, Float>> {
        if (!inBounds(startX, startY)) return emptyList()
        val path = ArrayList<Pair<Float, Float>>(32)
        var x = startX
        var y = startY
        var steps = 0
        while (steps < 120) {
            path += (x + 0.5f) to (y + 0.5f)
            val d = flow.dist[idx(x, y)]
            if (d == 0 || d == FlowField.INF) break
            var bestX = x
            var bestY = y
            var bestD = d
            for (k in 0 until 8) {
                val nx = x + FlowField.DX[k]
                val ny = y + FlowField.DY[k]
                if (!inBounds(nx, ny)) continue
                val nd = flow.dist[idx(nx, ny)]
                if (nd < bestD) {
                    // Respect no-corner-cutting on diagonals.
                    if (k >= 4) {
                        val b1 = blocked[idx(x + FlowField.DX[k], y)] && !goal[idx(x + FlowField.DX[k], y)]
                        val b2 = blocked[idx(x, y + FlowField.DY[k])] && !goal[idx(x, y + FlowField.DY[k])]
                        if (b1 || b2) continue
                    }
                    bestD = nd
                    bestX = nx
                    bestY = ny
                }
            }
            if (bestX == x && bestY == y) break
            x = bestX
            y = bestY
            steps++
        }
        return path
    }

    private fun price(c: Cost) = if (goldOnly) c.toGold() else c

    fun costOf(defId: String): Cost = when {
        Content.isTower(defId) -> price(Content.tower(defId).cost)
        Content.isBuilding(defId) -> price(Content.building(defId).cost)
        else -> error("Unknown def $defId")
    }

    fun upgradeCost(s: Structure): Cost? {
        val raw = when (s.kind) {
            StructureKind.TOWER -> s.towerDef.upgradeCosts.getOrNull(s.level - 1)
            StructureKind.BUILDING -> Content.building(s.defId).upgradeCosts.getOrNull(s.level - 1)
            else -> null
        } ?: return null
        var discount = (1f - 0.06f * (setup?.perk("masons") ?: 0)) * (1f - 0.15f * boonStacks(Boon.MASONS))
        if (carries(Relic.HAMMER)) discount *= 0.88f
        return if (goldOnly) raw.toGold(discount) else raw
    }

    fun specializationCost(): Cost = price(Content.specializationCost)

    /** True while selling [s] still refunds everything: built in this break between waves, or seconds ago. */
    fun fullRefund(s: Structure): Boolean = s.refundUntil > tick

    fun sellValue(s: Structure): Cost = if (fullRefund(s)) s.invested else s.invested * Content.SELL_REFUND

    /** Rejects actions on another player's structure in co-op battles. */
    private fun notYours(s: Structure?, player: Int): Boolean = s != null && playerCount > 1 && s.kind != StructureKind.KEEP && s.owner != player

    /**
     * Runs a player action. [player] is the slot in a co-op battle (0 otherwise): it pays from that player's
     * purse and may only change that player's own towers.
     */
    fun execute(cmd: Command, player: Int = 0): CommandResult {
        if (outcome != null) return CommandResult.Rejected("The battle is over")
        if (player !in 0 until playerCount) return CommandResult.Rejected("Unknown player")
        val res = purses[player]
        if (cmd is Command.Upgrade || cmd is Command.Sell || cmd is Command.Specialize || cmd is Command.SetPriority) {
            val id = when (cmd) {
                is Command.Upgrade -> cmd.structureId
                is Command.Sell -> cmd.structureId
                is Command.Specialize -> cmd.structureId
                is Command.SetPriority -> cmd.structureId
                else -> -1
            }
            if (notYours(structures[id], player)) return CommandResult.Rejected("That tower belongs to an ally")
        }
        return when (cmd) {
            is Command.Place -> {
                val err = canPlace(cmd.defId, cmd.x, cmd.y, player)
                if (err != null) CommandResult.Rejected(err) else {
                    val kind = when {
                        Content.isBuilding(cmd.defId) -> StructureKind.BUILDING
                        Content.tower(cmd.defId).isWall -> StructureKind.WALL
                        else -> StructureKind.TOWER
                    }
                    val cost = costOf(cmd.defId)
                    res.pay(cost)
                    val s = Structure(nextId++, kind, cmd.defId, cmd.x, cmd.y)
                    s.invested = cost
                    s.refundUntil = if (phase == Phase.PREP) Int.MAX_VALUE else tick + UNDO_TICKS
                    s.owner = player
                    s.perkDamage = perkDamageFor(cmd.defId)
                    if (setup?.loadout != null) {
                        val m = mastery(cmd.defId)
                        s.perkDamage *= 1f + Mastery.bonus(m)
                        s.masteryTraits = Mastery.traits(cmd.defId, m)
                    }
                    addStructure(s)
                    recomputeFlow()
                    if (kind == StructureKind.WALL) stats.wallsBuilt++ else if (kind == StructureKind.TOWER) stats.towersBuilt++
                    events += GameEvent.Built(s.id)
                    CommandResult.Ok
                }
            }
            is Command.Upgrade -> {
                val s = structures[cmd.structureId]
                val cost = s?.let { upgradeCost(it) }
                when {
                    s == null || cost == null -> CommandResult.Rejected("Max level")
                    !res.canAfford(cost) -> CommandResult.Rejected("Not enough ${if (goldOnly) "gold" else "resources"}")
                    else -> {
                        res.pay(cost)
                        s.level++
                        s.invested = s.invested + cost
                        if (s.kind == StructureKind.TOWER) recomputeAuras()
                        events += GameEvent.Upgraded(s.id, s.level)
                        CommandResult.Ok
                    }
                }
            }
            is Command.Specialize -> {
                val s = structures[cmd.structureId]
                val cost = specializationCost()
                when {
                    s == null || s.kind != StructureKind.TOWER || s.towerDef.isSupport -> CommandResult.Rejected("Select a tower first")
                    s.level < Content.SPECIALIZATION_LEVEL -> CommandResult.Rejected("Upgrade this tower to level ${Content.SPECIALIZATION_LEVEL} first")
                    s.specialization != null -> CommandResult.Rejected("This tower already has a specialization")
                    !res.canAfford(cost) -> CommandResult.Rejected("Not enough ${if (goldOnly) "gold" else "resources"}")
                    else -> {
                        res.pay(cost)
                        s.invested += cost
                        s.specialization = cmd.specialization
                        events += GameEvent.Specialized(s.id, cmd.specialization)
                        CommandResult.Ok
                    }
                }
            }
            is Command.SetPriority -> {
                val s = structures[cmd.structureId]
                if (s == null || s.kind != StructureKind.TOWER) CommandResult.Rejected("Select a tower first") else {
                    s.priority = cmd.priority
                    CommandResult.Ok
                }
            }
            is Command.Sell -> {
                val s = structures[cmd.structureId]
                if (s == null || s.kind == StructureKind.KEEP) CommandResult.Rejected("Can't sell that") else {
                    val full = fullRefund(s)
                    val value = sellValue(s)
                    res.add(value)
                    if (full) {
                        // An undo: the tower never really stood (keeps quests honest).
                        if (s.kind == StructureKind.WALL) stats.wallsBuilt = (stats.wallsBuilt - 1).coerceAtLeast(0)
                        else if (s.kind == StructureKind.TOWER) stats.towersBuilt = (stats.towersBuilt - 1).coerceAtLeast(0)
                    }
                    removeStructure(s)
                    recomputeFlow()
                    events += GameEvent.Sold(s.id, s.cx, s.cy, value.gold, full)
                    events += GameEvent.Removed(s.id)
                    CommandResult.Ok
                }
            }
            Command.StartWave -> {
                if (phase != Phase.PREP) CommandResult.Rejected("Wave already running")
                else if (boonOffer.isNotEmpty()) CommandResult.Rejected("Choose your Spoils of War first")
                else {
                    // Calling a wave early pays a bonus for the time skipped.
                    val bonus = countdown.toInt()
                    res.gold += bonus
                    stats.earlyCallSeconds += bonus
                    stats.goldEarned += bonus
                    stats.goldByPlayer[player] += bonus
                    startWave()
                    CommandResult.Ok
                }
            }
            is Command.CastVolley -> execute(Command.CastAbility(Ability.VOLLEY, cmd.x, cmd.y), player)
            is Command.CastAbility -> castAbility(cmd.ability, cmd.x, cmd.y, player)
            is Command.UseCharm -> if (setup == null && phase == Phase.ACTIVE) useCharm(cmd.charm) else CommandResult.Rejected("Not here")
            is Command.ChooseBoon -> chooseBoon(cmd.boon)
            is Command.HireSquad -> hireSquad(cmd.unitId, cmd.x, cmd.y, player)
            is Command.MoveSquad -> {
                val s = squads.firstOrNull { it.id == cmd.squadId && it.owner == player }
                val err = canPost(cmd.x, cmd.y)
                when {
                    s == null -> CommandResult.Rejected("No such squad")
                    err != null -> CommandResult.Rejected(err)
                    else -> {
                        s.x = cmd.x
                        s.y = cmd.y
                        for (t in troops) if (t.squadId == s.id) assignPost(t, s, s.soldiers.indexOf(t.id))
                        events += GameEvent.SquadMoved(s.id, s.x, s.y)
                        CommandResult.Ok
                    }
                }
            }
            is Command.TrainSquad -> {
                val s = squads.firstOrNull { it.id == cmd.squadId && it.owner == player }
                val cost = s?.let { trainCost(it) }
                when {
                    s == null -> CommandResult.Rejected("No such squad")
                    cost == null -> CommandResult.Rejected("Max level")
                    res.gold < cost -> CommandResult.Rejected("Not enough gold")
                    else -> {
                        res.gold -= cost
                        s.level++
                        refit(s)
                        events += GameEvent.SquadTrained(s.id, s.level, s.x, s.y)
                        CommandResult.Ok
                    }
                }
            }
            is Command.Recruit -> {
                val def = Content.unit(cmd.unitId)
                when {
                    structures.values.none { it.defId == "barracks" } -> CommandResult.Rejected("Build a Barracks first")
                    soldierCount() + awayTroops >= armyCap() -> CommandResult.Rejected("Army is full – upgrade or build Barracks")
                    !res.canAfford(def.cost) -> CommandResult.Rejected("Not enough resources")
                    else -> {
                        res.pay(def.cost)
                        val t = Troop(nextId++, def, keep.x - 0.3f, keep.cy, def.hp, 0, 0)
                        troops += t
                        events += GameEvent.TroopRecruited(t.id)
                        CommandResult.Ok
                    }
                }
            }
        }
    }

    private fun perkDamageFor(defId: String): Float {
        val s = setup ?: return 1f
        return when (defId) {
            "archer", "ballista", "repeater" -> 1f + 0.06f * s.perk("fletchers")
            "catapult", "brazier", "bombard", "dragon" -> 1f + 0.06f * s.perk("siege")
            else -> 1f
        }
    }

    private fun hireSquad(unitId: String, x: Float, y: Float, player: Int): CommandResult {
        if (unitId !in availableTroops()) return CommandResult.Rejected("Not available in this battle")
        if (squadOf(unitId, player) != null) return CommandResult.Rejected("This squad is already in the field")
        canPost(x, y)?.let { return CommandResult.Rejected(it) }
        val def = Content.unit(unitId)
        if (purses[player].gold < def.squadCost) return CommandResult.Rejected("Not enough gold")
        purses[player].gold -= def.squadCost
        val s = Squad(nextId++, def, player, x, y, mastery(unitId))
        s.drill = squadDrill()
        squads += s
        for (place in 0 until s.size) addSoldier(s, place)
        events += GameEvent.SquadHired(s.id, x, y)
        return CommandResult.Ok
    }

    private fun addSoldier(s: Squad, place: Int): Troop {
        val t = Troop(nextId++, s.def, s.postX(place), s.postY(place), s.def.hp * s.toughness, 0, 0)
        t.squadId = s.id
        t.owner = s.owner
        t.maxHp = t.hp
        t.might = s.might
        assignPost(t, s, place)
        s.soldiers[place] = t.id
        troops += t
        return t
    }

    /** Gives a squad's soldiers its current strength, at full health. */
    private fun refit(s: Squad) {
        for (t in troops) if (t.squadId == s.id) {
            t.maxHp = t.def.hp * s.toughness
            t.hp = t.maxHp
            t.might = s.might
        }
    }

    private fun assignPost(t: Troop, s: Squad, place: Int) {
        t.homeX = s.postX(place)
        t.homeY = s.postY(place)
    }

    /** Replaces fallen squad soldiers after their waiting time. */
    private fun updateSquads() {
        for (s in squads) for (place in s.soldiers.indices) {
            val id = s.soldiers[place]
            if (id >= 0) {
                if (troops.any { it.id == id }) continue
                s.soldiers[place] = -1
                s.waits[place] = s.respawnSeconds
            } else {
                s.waits[place] -= DT
                if (s.waits[place] > 0f) continue
                val t = addSoldier(s, place)
                events += GameEvent.SoldierArrived(t.id, t.x, t.y)
            }
        }
    }

    private fun castAbility(a: Ability, x: Float, y: Float, player: Int): CommandResult {
        if (!abilityAllowed(a)) return CommandResult.Rejected("${a.label} is not available here")
        if (cooldown(a, player) > 0f) return CommandResult.Rejected("${a.label} recharging")
        if (!x.isFinite() || !y.isFinite()) return CommandResult.Rejected("Invalid target")
        cooldowns[player][a] = cooldownMax(a)
        stats.abilitiesUsed++
        stats.castsByAbility[a] = (stats.castsByAbility[a] ?: 0) + 1
        stats.learn(a.name, Mastery.POINTS_CAST)
        val seasoned = knows(a, Mastery.FIRST_PERK)
        val mastered = knows(a, Mastery.MAX_LEVEL)
        when (a) {
            Ability.NOVA -> {
                var frozen = 0
                for (e in enemies) if (e.alive && dist(e.x, e.y, x, y) <= a.radius) {
                    e.frozenTimer = max(e.frozenTimer, (if (e.def.boss) Content.NOVA_BOSS_SECONDS else Content.NOVA_SECONDS) + (if (seasoned) 1f else 0f))
                    e.slowTimer = max(e.slowTimer, Content.NOVA_CHILL_SECONDS)
                    frozen++
                }
                if (mastered) for (e in enemies) if (e.alive && dist(e.x, e.y, x, y) <= a.radius) {
                    damage(e, 45f + 7f * waveStrength, DamageType.PIERCE, null, visual = "nova", payer = player)
                }
                events += GameEvent.NovaCast(x, y, frozen)
            }
            Ability.METEOR -> {
                meteors += PendingVolley(x, y, Content.METEOR_DELAY, (130f + 17f * waveStrength) * (if (seasoned) 1.3f else 1f), player)
                events += GameEvent.MeteorCast(x, y)
            }
            Ability.RALLY -> {
                rallyTimer = Content.RALLY_SECONDS + (if (seasoned) 4f else 0f)
                if (mastered) for (t in troops) if (t.alive) t.hp = max(t.hp, t.maxHp)
                events += GameEvent.RallyCast
            }
            Ability.VOLLEY -> {
                val arrows = (40f + 6f * waveStrength) * (if (seasoned) 1.25f else 1f)
                volleys += PendingVolley(x, y, Content.VOLLEY_DELAY, arrows, player)
                if (mastered) volleys += PendingVolley(x, y, Content.VOLLEY_DELAY + 0.7f, arrows, player)
                events += GameEvent.VolleyCast(x, y)
            }
            Ability.TAR -> {
                tarPits += TarPit(x, y, Content.TAR_SECONDS + (if (seasoned) 3f else 0f))
                events += GameEvent.TarCast(x, y)
            }
            Ability.REINFORCE -> {
                val hpMult = 1f + 0.04f * (waveStrength - 1f)
                repeat(Content.MILITIA_COUNT + (if (seasoned) 1 else 0)) { k ->
                    val ox = (k - 1) * 0.45f
                    val t = Troop(nextId++, Content.militia, x + ox, y - 0.3f, Content.militia.hp * hpMult, 0, 0)
                    t.ttl = Content.MILITIA_SECONDS + (if (mastered) 12f else 0f)
                    t.owner = player
                    t.homeX = x + ox
                    t.homeY = y + if (k == 1) 0.35f else 0f
                    troops += t
                }
                events += GameEvent.MilitiaArrived(x, y)
            }
        }
        return CommandResult.Ok
    }

    // ---------------------------------------------------------------- simulation

    fun step() {
        if (outcome != null) return
        time += DT
        tick++
        produce()
        for (cd in cooldowns) for (a in Ability.entries) cd[a]?.let { if (it > 0f) cd[a] = max(0f, it - DT) }
        when (phase) {
            Phase.PREP -> {
                // The countdown waits while the player picks the Spoils of War.
                if (boonOffer.isEmpty() && !besieged) {
                    countdown -= DT
                    if (countdown <= 0f) startWave()
                }
            }
            Phase.ACTIVE -> {
                waveTime += DT
                while (spawnQueue.isNotEmpty() && spawnQueue.first().time <= waveTime) spawn(spawnQueue.removeFirst())
            }
        }
        stepAssaults()
        stepSpecials()
        moveEnemies()
        if (outcome != null) return
        troopsAct()
        towersAct()
        keepAct()
        moveProjectiles()
        updateVolleys()
        updateMeteors()
        updateTar()
        enemies.removeAll { !it.alive }
        troops.removeAll { !it.alive }
        updateSquads()
        projectiles.removeAll { !it.alive }
        if (pendingEnemies.isNotEmpty()) {
            enemies += pendingEnemies
            pendingEnemies.clear()
        }
        if (phase == Phase.ACTIVE && spawnQueue.isEmpty() && enemies.none { it.assaultId == 0 }) waveCleared()
    }

    internal fun upgradeKeep(level: Int, armoryHp: Int) {
        if (setup != null) return
        val previousMax = keepMaxHp
        keep.level = level
        keepHpBonus = (level - 1) * 5 + armoryHp
        if (keepHp > 0) keepHp = (keepHp + keepMaxHp - previousMax).coerceIn(1, keepMaxHp)
    }

    private fun produce() {
        if (goldOnly) return // levels: gold only comes from battle
        val perSec = 1f / 60f * DT * productionMult
        res.addScaled(Content.keepProduction, perSec * (1f + 0.20f * (keep.level - 1)))
        for (s in structures.values) if (s.kind == StructureKind.BUILDING) {
            res.addScaled(Content.building(s.defId).produces, perSec * Content.levelProductionMult(s.level))
        }
    }

    /** Raider groups of wave [w]. */
    fun waveGroups(w: Int): List<WaveGroup>? {
        val l = level ?: return null
        val groups = if (w <= l.waveCount) l.waves[w - 1] else LevelWaves.endless(l, w)
        return LevelWaves.withCampaignPressure(l, w, groups, setup?.campaignPressure ?: 0)
    }

    private fun startWave() {
        phase = Phase.ACTIVE
        waveTime = 0f
        // Towers built during the break can no longer be undone.
        for (s in structures.values) if (s.refundUntil == Int.MAX_VALUE) s.refundUntil = 0
        val groups = waveGroups(wave)
        val spawns = ArrayList(if (groups != null) LevelWaves.spawns(groups) else Content.waveSpawns(wave, waveStrength.toInt()))
        if (groups != null) treasureWagon(spawns, groups)?.let { wagon ->
            spawns += wagon
            spawns.sortBy { it.time }
        }
        if (pendingRivalUnits > 0) {
            var t = (spawns.lastOrNull()?.time ?: 0f) + 2f
            repeat(pendingRivalUnits) {
                spawns += SpawnEntry(t, "rival", it % activeGates())
                t += 1f
            }
            events += GameEvent.Report("The rival lord's soldiers join this attack!", false)
            pendingRivalUnits = 0
        }
        spawnQueue = ArrayDeque(spawns)
        events += GameEvent.WaveStarted(wave)
    }

    /**
     * Sometimes a Treasure Wagon crosses the battlefield mid-wave. Decided from the battle seed and the wave
     * (not the battle's random stream), so the same seed always brings the same wagons.
     */
    private fun treasureWagon(spawns: List<SpawnEntry>, groups: List<WaveGroup>): SpawnEntry? {
        val s = setup ?: return null
        if (s.level.id == "1-1" || wave < 3 || wave >= totalWaves) return null
        if (groups.any { Content.enemy(it.enemyId).boss }) return null
        val r = Rng(seed * 1103515245L + wave * 2654435761L + 0x60D)
        if (r.nextFloat() >= TREASURE_CHANCE) return null
        val last = spawns.maxOfOrNull { it.time } ?: 0f
        return SpawnEntry(1f + last * r.range(0.3f, 0.7f), "wagon", r.nextInt(gates.size))
    }

    /**
     * Another player's army attacks this base right now: [units] soldiers of [enemyId] with [hp] each,
     * marching in through the open gates a second apart. Ends with [GameEvent.AssaultEnded].
     */
    fun launchAssault(assaultId: Int, units: Int, hp: Float, from: String, enemyId: String = "rival") {
        if (units <= 0 || assaultId in assaults || outcome != null) return
        assaults[assaultId] = AssaultTrack(units)
        repeat(units) { assaultQueue += AssaultSpawn(1.5f + it * 0.9f, it % gates.size, assaultId, enemyId, hp) }
        events += GameEvent.AssaultStarted(assaultId, units, from)
    }

    fun cancelAssault(assaultId: Int) {
        assaults.remove(assaultId)
        assaultQueue.removeAll { it.assaultId == assaultId }
        enemies.removeAll { it.assaultId == assaultId }
        events.removeAll { it is GameEvent.AssaultStarted && it.assaultId == assaultId }
    }

    private fun stepAssaults() {
        if (assaultQueue.isEmpty()) return
        val it = assaultQueue.iterator()
        while (it.hasNext()) {
            val a = it.next()
            a.delay -= DT
            if (a.delay > 0f) continue
            it.remove()
            val def = Content.enemy(a.enemyId)
            val (sx, sy) = spawnPoint(gates[a.gate % gates.size])
            val enemy = Enemy(nextId++, def, sx, sy, a.hp, rng.range(-0.28f, 0.28f))
            enemy.assaultId = a.assaultId
            enemies += enemy
        }
    }

    private fun assaultOutcome(assaultId: Int, killed: Boolean) {
        val t = assaults[assaultId] ?: return
        if (killed) t.killed++ else t.reached++
        if (t.killed + t.reached >= t.total) {
            assaults.remove(assaultId)
            events += GameEvent.AssaultEnded(assaultId, t.total, t.killed, t.reached)
        }
    }

    private fun waveCleared() {
        val reward = level?.let {
            val pressure = setup?.campaignPressure ?: 0
            val reduction = if (wave >= 3) (pressure - 1).coerceAtLeast(0) * 8 else 0
            it.waveReward(wave) * (100 - reduction) / 100 * (2 + boonStacks(Boon.WAR_TAXES)) / 2
        } ?: Content.waveReward(waveStrength.toInt())
        for ((p, purse) in purses.withIndex()) {
            purse.gold += reward
            stats.goldByPlayer[p] += reward
        }
        stats.goldEarned += reward
        if (boonStacks(Boon.TREASURY) > 0) {
            val interest = min(Spoils.TREASURY_CAP, (res.gold * 0.10f).toInt())
            res.gold += interest
            stats.goldEarned += interest
            stats.goldByPlayer[0] += interest
        }
        for (id in structures.values.filter { it.kind == StructureKind.TOWER }.map { it.defId }.distinct()) stats.learn(id, Mastery.POINTS_WAVE)
        for (s in squads) stats.learn(s.def.id, Mastery.POINTS_WAVE)
        events += GameEvent.WaveCleared(wave, reward)
        bestWave = max(bestWave, wave)
        if (wave >= totalWaves) {
            outcome = Outcome.WON
            phase = Phase.PREP
            events += GameEvent.LevelWon(stars, leaks, score())
            return
        }
        val cleared = wave
        wave++
        phase = Phase.PREP
        countdown = if (setup == null) WAVE_DELAY * breather else LEVEL_WAVE_DELAY
        if (spoilsEnabled && cleared % Spoils.EVERY == 0 || cleared == halfwayWave) {
            boonOffer = Spoils.offer(seed, cleared, eligibleBoons())
            if (boonOffer.isNotEmpty()) events += GameEvent.SpoilsOffered(cleared, boonOffer)
        }
    }

    /** Points for leaderboards: kills, health left, gold kept, bold early calls and stars. */
    fun score(): Int {
        val cleared = if (outcome == Outcome.WON) wave else wave - 1
        return stats.killScore + 40 * keepHp.coerceAtLeast(0) + res.gold.toInt() + 3 * stats.earlyCallSeconds +
            250 * cleared + 600 * stars
    }

    private fun raidLost() {
        // Attacking soldiers still standing when the keep falls count as having broken through.
        for (e in enemies) if (e.alive && e.assaultId != 0) assaultOutcome(e.assaultId, killed = false)
        for (a in assaultQueue) assaultOutcome(a.assaultId, killed = false)
        assaultQueue.clear()
        if (besieged) {
            keepHp = 0
            outcome = Outcome.LOST
            events += GameEvent.RaidLost(wave)
            return
        }
        if (level != null) {
            // A campaign battle is simply lost.
            outcome = Outcome.LOST
            events += GameEvent.LevelLost(wave, score())
            return
        }
        events += GameEvent.RaidLost(wave)
        res.gold *= 0.8f
        res.wood *= 0.8f
        res.stone *= 0.8f
        enemies.clear()
        projectiles.clear()
        spawnQueue.clear()
        keepHp = keepMaxHp
        phase = Phase.PREP
        countdown = WAVE_DELAY * breather
    }

    /** HP of a raider of [def] spawned in wave [w]. */
    private fun spawnHp(def: EnemyDef, w: Int): Float {
        val s = setup ?: return def.hp * Content.waveHpScale(waveStrength) * hpModifier
        var m = s.level.hpFor(w) * (1f + 0.55f * (playerCount - 1))
        if (s.campaignPressure > 0 && w >= 3) {
            if (def.boss) m *= 1f + 0.07f * s.campaignPressure
            else m *= 1f + 0.03f * (s.campaignPressure - 1)
        }
        if (s.mode == LevelMode.HEROIC) m *= 1.3f
        if (s.loadout != null) m *= CardBalance.hp(s.level, w)
        if (s.has(BattleModifier.ARMORED)) m *= 1.25f
        return def.hp * m
    }

    private val speedMult: Float = when {
        setup == null -> 1f
        else -> (if (setup.mode == LevelMode.HEROIC) 1.1f else 1f) * (if (setup.has(BattleModifier.SWIFT)) 1.2f else 1f)
    }

    /** Levels pay more per kill: gold is the only income there. */
    private val bountyMult: Float = if (setup == null) 1f else
        (1.35f - 0.06f * (setup.campaignPressure - 1).coerceAtLeast(0)) *
            (1f + 0.08f * setup.perk("plunder")) * (if (setup.has(BattleModifier.GOLD_RUSH)) 1.5f else 1f) *
            (1f + 0.5f * (setup.players.coerceIn(1, 4) - 1))

    /** Just outside the map edge next to a gate, so raiders "march in". */
    private fun spawnPoint(g: Pair<Int, Int>): Pair<Float, Float> {
        val (gx, gy) = g
        return when {
            gx == 0 -> -0.6f to gy + 0.5f
            gx == WIDTH - 1 -> WIDTH + 0.6f to gy + 0.5f
            gy == 0 -> gx + 0.5f to -0.6f
            gy == HEIGHT - 1 -> gx + 0.5f to HEIGHT + 0.6f
            else -> gx + 0.5f to gy + 0.5f
        }
    }

    private fun spawn(e: SpawnEntry) {
        val def = Content.enemy(e.enemyId)
        val gate = gates[e.gate % gates.size]
        val (sx, sy) = spawnPoint(gate)
        val enemy = Enemy(nextId++, def, sx, sy, spawnHp(def, wave), rng.range(-0.28f, 0.28f))
        val alongX = gate.first != 0 && gate.first != WIDTH - 1
        enemy.x += rng.range(-0.2f, 0.2f) * (if (alongX) 1f else 0f)
        enemy.y += rng.range(-0.2f, 0.2f) * (if (alongX) 0f else 1f)
        enemies += enemy
        if (def.treasure) events += GameEvent.TreasureSighted(enemy.id, enemy.x, enemy.y)
    }

    /** Healers, bosses, and status effects (burn, brittle, deep chill). */
    private fun stepSpecials() {
        for (e in enemies) {
            if (!e.alive) continue
            if (e.brittleTimer > 0f) e.brittleTimer = (e.brittleTimer - DT).coerceAtLeast(0f)
            if (e.deepSlowTimer > 0f) e.deepSlowTimer = (e.deepSlowTimer - DT).coerceAtLeast(0f)
            if (e.burnTimer > 0f) {
                e.burnTimer = (e.burnTimer - DT).coerceAtLeast(0f)
                damage(e, e.burnDps * DT, DamageType.EXPLOSIVE, structures[e.burnOwnerId], visual = "burn", payer = e.burnPayer)
                if (!e.alive) continue
            }
            val d = e.def
            if (d.healPerSec > 0f) {
                var healed = false
                for (o in enemies) {
                    if (o === e || !o.alive || o.hp >= o.maxHp) continue
                    if (dist(o.x, o.y, e.x, e.y) > d.healRadius) continue
                    o.hp = min(o.maxHp, o.hp + d.healPerSec * DT)
                    healed = true
                }
                e.healTimer -= DT
                if (healed && e.healTimer <= 0f) {
                    e.healTimer = 1.2f
                    events += GameEvent.Healed(e.x, e.y)
                }
            }
            if (d.boss) {
                if (!e.enraged && e.hp < e.maxHp * 0.5f) {
                    e.enraged = true
                    events += GameEvent.BossEnraged(e.id, e.x, e.y)
                }
                if (!e.enraged) continue
                e.summonTimer += DT
                if (e.summonTimer >= Content.BOSS_SUMMON_INTERVAL) {
                    e.summonTimer = 0f
                    val raider = Content.enemy("raider")
                    repeat(2) { k ->
                        val r = Enemy(nextId++, raider, e.x + (k - 0.5f) * 0.5f, e.y, spawnHp(raider, wave), rng.range(-0.28f, 0.28f))
                        r.lastTile = e.lastTile
                        pendingEnemies += r
                    }
                    events += GameEvent.BossSummon(e.x, e.y)
                }
                e.smashTimer += DT
                if (e.smashTimer >= Content.BOSS_SMASH_INTERVAL) {
                    val wall = structures.values.firstOrNull { it.kind == StructureKind.WALL && dist(it.cx, it.cy, e.x, e.y) < 1.6f }
                    if (wall != null) {
                        e.smashTimer = 0f
                        removeStructure(wall)
                        if (setup == null) smashed += SavedStructure(wall.defId, wall.x, wall.y, wall.level, wall.xp, wall.kills, wall.invested, wall.specialization, wall.priority, wall.power, wall.haste)
                        recomputeFlow()
                        events += GameEvent.WallSmashed(wall.id, wall.cx, wall.cy)
                    }
                }
            }
        }
    }

    private fun keepReached(e: Enemy) {
        e.alive = false
        if (e.def.treasure) {
            // The wagon slips past the Keep: no damage, no leak, just lost gold.
            events += GameEvent.TreasureEscaped(e.x, e.y)
            return
        }
        if (e.assaultId != 0) assaultOutcome(e.assaultId, killed = false) else leaks++
        keepHp -= e.def.keepDamage
        events += GameEvent.KeepHit(e.def.keepDamage, e.x, e.y)
    }

    private fun moveEnemies() {
        val d = flow.dist
        for (e in enemies) {
            if (!e.alive) continue
            e.prevX = e.x
            e.prevY = e.y
            if (e.frozenTimer > 0f) {
                e.frozenTimer = (e.frozenTimer - DT).coerceAtLeast(0f)
                continue
            }
            var speedMultiplier = when {
                e.deepSlowTimer > 0f -> Content.DEEP_SLOW_MULTIPLIER
                e.slowTimer > 0f -> Content.CHILLED_SPEED_MULTIPLIER
                else -> 1f
            }
            e.slowTimer = (e.slowTimer - DT).coerceAtLeast(0f)
            e.inTar = !e.def.flying && tarPits.any { dist(it.x, it.y, e.x, e.y) <= Ability.TAR.radius }
            if (e.inTar) speedMultiplier = min(speedMultiplier, Content.TAR_SPEED_MULTIPLIER)
            if (e.enraged) speedMultiplier *= 1.35f
            val speed = e.def.speed * speedMultiplier * speedMult * DT
            if (e.def.flying) {
                // Straight over everything at the Keep.
                val dx = keep.cx - e.x
                val dy = keep.cy - e.y
                val len = sqrt(dx * dx + dy * dy)
                if (len < FLYER_REACH) {
                    keepReached(e)
                    if (keepHp <= 0) { raidLost(); return }
                    continue
                }
                e.x += dx / len * speed
                e.y += dy / len * speed
                e.heading = Det.atan2(dx, dy)
                continue
            }
            // Blocked by a soldier: stop and fight.
            val foe = troops.firstOrNull { it.alive && dist(it.x, it.y, e.x, e.y) < e.def.reach }
            if (foe != null) {
                e.engaged = true
                e.heading = Det.atan2(foe.x - e.x, foe.y - e.y)
                if (e.attackCd > 0f) e.attackCd -= DT else {
                    e.attackCd = 1f
                    foe.hp -= e.def.damage * troopHurt
                    if (foe.hp <= 0f) {
                        foe.alive = false
                        events += GameEvent.TroopDied(foe.id, foe.def.id, foe.x, foe.y)
                    }
                }
                continue
            }
            e.engaged = false
            var tx = floor(e.x).toInt()
            var ty = floor(e.y).toInt()
            // Off-map (marching in): clamp to the entry tile.
            tx = tx.coerceIn(0, WIDTH - 1)
            ty = ty.coerceIn(0, HEIGHT - 1)
            var tile = idx(tx, ty)
            if (blocked[tile] && !goal[tile] && e.lastTile >= 0) {
                tile = e.lastTile
                tx = tile % WIDTH
                ty = tile / WIDTH
            } else {
                e.lastTile = tile
            }
            // Pick the best neighbor (lowest distance to the Keep).
            var best = -1
            var bestD = d[tile]
            for (k in 0 until 8) {
                val nx = tx + FlowField.DX[k]
                val ny = ty + FlowField.DY[k]
                if (!inBounds(nx, ny)) continue
                val ni = idx(nx, ny)
                if (k >= 4) {
                    val a = idx(tx + FlowField.DX[k], ty)
                    val b = idx(tx, ty + FlowField.DY[k])
                    if ((blocked[a] && !goal[a]) || (blocked[b] && !goal[b])) continue
                }
                val nd = if (goal[ni]) 0 else d[ni]
                if (nd < bestD) {
                    bestD = nd
                    best = ni
                }
            }
            val targetX: Float
            val targetY: Float
            if (best < 0) {
                // Already on the best tile (or stuck): walk to tile center.
                targetX = tx + 0.5f
                targetY = ty + 0.5f
            } else if (goal[best]) {
                // Next to the Keep: walk up to its wall and strike.
                targetX = e.x.coerceIn(keep.x.toFloat() - 0.1f, (keep.x + keep.w).toFloat() + 0.1f)
                targetY = e.y.coerceIn(keep.y.toFloat() - 0.1f, (keep.y + keep.h).toFloat() + 0.1f)
                if (dist(e.x, e.y, targetX, targetY) < 0.25f) {
                    keepReached(e)
                    if (keepHp <= 0) {
                        raidLost()
                        return
                    }
                    continue
                }
            } else {
                val bx = best % WIDTH
                val by = best / WIDTH
                val dirX = (bx - tx).toFloat()
                val dirY = (by - ty).toFloat()
                val len = sqrt(dirX * dirX + dirY * dirY)
                targetX = bx + 0.5f - dirY / len * e.lane
                targetY = by + 0.5f + dirX / len * e.lane
            }
            val dx = targetX - e.x
            val dy = targetY - e.y
            val len = sqrt(dx * dx + dy * dy)
            if (len > 1e-4f) {
                val m = min(speed, len)
                e.x += dx / len * m
                e.y += dy / len * m
                e.heading = Det.atan2(dx, dy)
            }
        }
    }

    /** Where idle troops gather (in front of the Keep). */
    fun rallyPoint(): Pair<Float, Float> = (keep.x - 1.3f) to keep.cy

    fun armyCap(): Int = Content.ARMY_BASE_CAP + colonyArmyBonus +
        structures.values.filter { it.defId == "barracks" }.sumOf { it.level } * Content.ARMY_CAP_PER_BARRACKS_LEVEL

    /** Permanent soldiers (summoned militia don't count). */
    fun soldierCount() = troops.count { !it.summoned }

    fun garrison(): Map<String, Int> = troops.filter { !it.summoned }.groupingBy { it.def.id }.eachCount()

    /** Removes troops from the base to send them on an expedition (healthiest first). */
    fun takeTroops(counts: Map<String, Int>): List<TroopData> {
        val out = ArrayList<TroopData>()
        for ((id, n) in counts) {
            val pick = troops.filter { it.def.id == id && !it.summoned }.sortedByDescending { it.hp }.take(n)
            for (t in pick) {
                troops.remove(t)
                out += t.toData()
            }
        }
        return out
    }

    /** Troops coming home from an expedition. */
    fun returnTroops(list: List<TroopData>) {
        for (d in list) {
            if (!Content.isUnit(d.defId) || d.hp <= 0f) continue
            troops += Troop(nextId++, Content.unit(d.defId), keep.x - 0.3f, keep.cy, d.hp, d.xp, d.kills)
        }
    }

    private fun troopsAct() {
        val (rx, ry) = rallyPoint()
        var slot = 0
        for (t in troops) {
            if (!t.alive) continue
            t.prevX = t.x
            t.prevY = t.y
            t.moving = false
            t.sinceAttack += DT
            if (t.cooldown > 0f) t.cooldown -= DT
            if (t.summoned) {
                t.ttl -= DT
                if (t.ttl <= 0f) {
                    t.alive = false
                    t.ttl = 0f
                    events += GameEvent.MilitiaGone(t.id, t.x, t.y)
                    continue
                }
            }
            val homeX: Float
            val homeY: Float
            if (t.homeX.isNaN()) {
                homeX = rx - (slot / 4) * 0.75f
                homeY = ry + ((slot % 4) - 1.5f) * 0.75f
                slot++
            } else {
                homeX = t.homeX
                homeY = t.homeY
            }
            var target: Enemy? = null
            var best = Float.MAX_VALUE
            val ranged = t.def.range > 1.5f
            for (e in enemies) {
                if (!e.alive || (e.def.flying && !ranged)) continue
                if (dist(homeX, homeY, e.x, e.y) > (if (t.squadId != 0) Content.SQUAD_AGGRO_RANGE else Content.TROOP_AGGRO_RANGE) + t.def.range) continue
                val d = dist(t.x, t.y, e.x, e.y)
                if (d < best) {
                    best = d
                    target = e
                }
            }
            if (target != null) {
                t.heading = Det.atan2(target.x - t.x, target.y - t.y)
                if (best > t.def.range) {
                    moveToward(t, target.x, target.y)
                } else if (t.cooldown <= 0f) {
                    t.cooldown = 1f / t.def.attackRate
                    t.sinceAttack = 0f
                    val dmg = t.def.damage * Content.rankDamageMult(t.rank) * era.troopPowerMult * armoryTroopDamage *
                        t.might * (if (target.def.id in t.def.bonusVs) t.def.bonusMult else 1f)
                    if (ranged) {
                        projectiles += Projectile(
                            nextId++, t.id, "bowman", t.def.damageType, dmg, 0f, true, target.id,
                            t.x, t.y, target.x, target.y, 11f,
                        )
                    } else {
                        val dealt = damage(target, dmg, t.def.damageType, null, t, payer = t.owner)
                        events += GameEvent.Hit(target.x, target.y, dealt, t.def.damageType, 0f)
                    }
                }
            } else {
                if (dist(t.x, t.y, homeX, homeY) > 0.05f) moveToward(t, homeX, homeY)
                if (!t.summoned) t.hp = min(t.maxHp, t.hp + 6f * DT)
            }
        }
    }

    private fun moveToward(t: Troop, x: Float, y: Float) {
        val dx = x - t.x
        val dy = y - t.y
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-4f) return
        val m = min(t.def.speed * DT, len)
        t.x += dx / len * m
        t.y += dy / len * m
        t.heading = Det.atan2(dx, dy)
        t.moving = true
    }

    /** How close a raider is to the Keep (lower = closer), comparable for walkers and flyers. */
    private fun progressScore(e: Enemy, d: IntArray): Int {
        if (e.def.flying) return (dist(e.x, e.y, keep.cx, keep.cy) * FlowField.STRAIGHT).toInt()
        val t = enemyTile(e)
        return if (t < 0) FlowField.INF - 1 else d[t]
    }

    /** A trap strikes every walking raider on it; spikes find the gaps in any armor. */
    private fun trapAct(s: Structure) {
        if (s.cooldown > 0f) return
        val range = s.towerRange
        val spec = s.traits
        var hit = false
        for (e in enemies) {
            if (!e.alive || e.def.flying || dist(s.cx, s.cy, e.x, e.y) > range) continue
            hit = true
            damage(e, s.towerDamage, s.towerDef.damageType, s, visual = s.defId, payer = s.owner, armorPierce = 1f)
            if (spec != null && spec.shredPerHit > 0f) e.armorShred = min(Content.MAX_ARMOR_SHRED, e.armorShred + spec.shredPerHit)
        }
        if (!hit) return
        s.cooldown = attackPause(s)
        s.sinceShot = 0f
        events += GameEvent.Shot(s.id, s.defId)
        events += GameEvent.Hit(s.cx, s.cy, s.towerDamage.toInt(), s.towerDef.damageType, range, s.defId)
    }

    /** Lightning hits [first] and jumps from raider to raider, a little weaker each time. */
    private fun strikeLightning(s: Structure, first: Enemy) {
        val struck = ArrayList<Enemy>()
        val points = ArrayList<Pair<Float, Float>>()
        var next: Enemy? = first
        var dmg = s.towerDamage
        val jumps = s.towerDef.chain + (s.traits?.extraTargets ?: 0)
        while (next != null) {
            val e: Enemy = next
            struck += e
            points += e.x to e.y
            damage(e, dmg, s.towerDef.damageType, s, visual = s.defId, payer = s.owner)
            if (struck.size > jumps) break
            dmg *= Content.CHAIN_FALLOFF
            next = null
            var best = Content.CHAIN_REACH
            for (o in enemies) {
                if (!o.alive || o in struck) continue
                val dd = dist(o.x, o.y, e.x, e.y)
                if (dd <= best) {
                    best = dd
                    next = o
                }
            }
        }
        events += GameEvent.Shot(s.id, s.defId)
        events += GameEvent.Lightning(s.id, points)
    }

    private fun attackPause(s: Structure) = 1f / (if (rallyTimer > 0f) s.towerFireRate * Content.RALLY_RATE else s.towerFireRate)

    private fun towersAct() {
        val d = flow.dist
        if (rallyTimer > 0f) rallyTimer = max(0f, rallyTimer - DT)
        for (s in structures.values) {
            if (s.kind != StructureKind.TOWER) continue
            val def = s.towerDef
            if (def.isSupport) continue
            s.sinceShot += DT
            if (s.cooldown > 0f) s.cooldown -= DT
            if (smokes.isNotEmpty() && smokes.any { dist(it.x, it.y, s.cx, s.cy) <= SiegeRules.SMOKE_RADIUS }) continue
            if (def.trap) {
                trapAct(s)
                continue
            }
            val spec = s.traits
            val range = s.towerRange
            var target: Enemy? = null
            var targetScore = Float.MAX_VALUE
            var secondTarget: Enemy? = null
            var secondScore = Float.MAX_VALUE
            val wantExtra = (spec?.extraTargets ?: 0) > 0
            for (e in enemies) {
                if (!e.alive) continue
                if (e.def.flying && !def.hitsAir) continue
                val dd = dist(s.cx, s.cy, e.x, e.y)
                if (dd > range) continue
                // Lower score = preferred target.
                val score = when (s.priority) {
                    TargetPriority.FIRST -> progressScore(e, d).toFloat()
                    TargetPriority.STRONG -> -e.hp * 1000f + progressScore(e, d) * 0.001f
                    TargetPriority.FAST -> -e.def.speed * 10000f + progressScore(e, d)
                    TargetPriority.CLOSE -> dd
                }
                if (score < targetScore) {
                    if (wantExtra) {
                        secondTarget = target
                        secondScore = targetScore
                    }
                    targetScore = score
                    target = e
                } else if (wantExtra && score < secondScore) {
                    secondScore = score
                    secondTarget = e
                }
            }
            if (target == null) continue
            s.aim = Det.atan2(target.x - s.cx, target.y - s.cy)
            if (s.cooldown > 0f) continue
            s.cooldown = attackPause(s)
            s.sinceShot = 0f
            if (def.chain > 0) {
                strikeLightning(s, target)
                continue
            }
            val baseChill = if (def.chillSeconds > 0f) def.chillSeconds + 0.35f * (setup?.perk("frostcraft") ?: 0) + (spec?.chillBonusSec ?: 0f) +
                0.5f * boonStacks(Boon.FROST_RUNES) else 0f
            val splash = s.towerSplash
            fun launchAt(t: Enemy, dmg: Float) {
                // Artillery leads its target a little.
                val lead = if (def.homing) 0f else dist(s.cx, s.cy, t.x, t.y) / def.projectileSpeed
                val tx = t.x + (t.x - t.prevX) / DT * lead * 0.8f
                val ty = t.y + (t.y - t.prevY) / DT * lead * 0.8f
                projectiles += Projectile(
                    nextId++, s.id, def.id, def.damageType, dmg, splash, def.homing, t.id,
                    s.cx, s.cy, tx, ty, def.projectileSpeed, baseChill, groundOnly = !def.hitsAir,
                    armorPierce = spec?.armorPierce ?: 0f,
                    bossDamageBonus = spec?.bossDamageBonus ?: 0f,
                    deepSlow = spec?.deepSlow == true,
                    brittleSeconds = spec?.brittleSeconds ?: 0f,
                    burnDps = max(def.burnDps, spec?.burnDps ?: 0f),
                    burnSeconds = max(def.burnSeconds, spec?.burnSeconds ?: 0f),
                    shredPerHit = spec?.shredPerHit ?: 0f,
                )
            }
            launchAt(target, s.towerDamage)
            if (wantExtra) {
                val extra = secondTarget
                if (extra != null) launchAt(extra, s.towerDamage)
                else launchAt(target, s.towerDamage * 0.7f)
            }
            events += GameEvent.Shot(s.id, def.id)
        }
    }

    /** The marksmen and guns on the Keep shoot at whoever is closest to it. */
    private fun keepAct() {
        if (!keepLoaded || keepArchers == 0 && keepCannons == 0) return
        if (keepBowCooldown > 0f) keepBowCooldown -= DT
        if (keepGunCooldown > 0f) keepGunCooldown -= DT
        if (smokes.any { dist(it.x, it.y, keep.cx, keep.cy) <= SiegeRules.SMOKE_RADIUS }) return
        val rate = if (rallyTimer > 0f) Content.RALLY_RATE else 1f
        if (keepArchers > 0 && keepBowCooldown <= 0f && keepShot("archer", KEEP_BOW_RANGE)) keepBowCooldown = 1f / (1.1f * keepArchers * rate)
        if (keepCannons > 0 && keepGunCooldown <= 0f && keepShot("bombard", KEEP_GUN_RANGE)) keepGunCooldown = 1f / (0.4f * keepCannons * rate)
    }

    private fun keepShot(defId: String, range: Float): Boolean {
        val def = Content.tower(defId)
        val d = flow.dist
        val target = enemies.filter { it.alive && (def.hitsAir || !it.def.flying) && dist(it.x, it.y, keep.cx, keep.cy) <= range }.minByOrNull { progressScore(it, d) } ?: return false
        val lead = if (def.homing) 0f else dist(keep.cx, keep.cy, target.x, target.y) / def.projectileSpeed * 0.8f / DT
        projectiles += Projectile(
            nextId++, KEEP_CREW, def.id, def.damageType, def.damage * Content.levelDamageMult(keep.level) * eraDamageMult, def.splash, def.homing, target.id,
            keep.cx, keep.cy, target.x + (target.x - target.prevX) * lead, target.y + (target.y - target.prevY) * lead, def.projectileSpeed, groundOnly = !def.hitsAir,
        )
        events += GameEvent.Shot(keep.id, def.id)
        return true
    }

    private fun moveProjectiles() {
        for (p in projectiles) {
            if (!p.alive) continue
            p.prevX = p.x
            p.prevY = p.y
            if (p.homing) {
                val t = enemies.firstOrNull { it.id == p.targetId && it.alive }
                if (t != null) {
                    p.tx = t.x
                    p.ty = t.y
                }
            }
            val dx = p.tx - p.x
            val dy = p.ty - p.y
            val len = sqrt(dx * dx + dy * dy)
            val stepLen = p.speed * DT
            if (len <= stepLen) {
                p.x = p.tx
                p.y = p.ty
                p.alive = false
                impact(p)
            } else {
                p.x += dx / len * stepLen
                p.y += dy / len * stepLen
            }
            val traveled = dist(p.startX, p.startY, p.x, p.y)
            p.progress = min(1f, traveled / p.totalDist)
        }
    }

    private fun applyProjectileStatuses(e: Enemy, p: Projectile, payer: Int) {
        if (!e.alive) return
        if (p.chillSeconds > 0f) {
            e.slowTimer = max(e.slowTimer, p.chillSeconds)
            if (p.deepSlow) e.deepSlowTimer = max(e.deepSlowTimer, p.chillSeconds)
        }
        if (p.brittleSeconds > 0f) e.brittleTimer = max(e.brittleTimer, p.brittleSeconds)
        if (p.burnSeconds > 0f && p.burnDps > 0f) {
            e.burnTimer = max(e.burnTimer, p.burnSeconds)
            e.burnDps = max(e.burnDps, p.burnDps)
            e.burnOwnerId = p.ownerId
            e.burnPayer = payer
        }
        if (p.shredPerHit > 0f) {
            e.armorShred = min(Content.MAX_ARMOR_SHRED, e.armorShred + p.shredPerHit)
        }
    }

    private fun impact(p: Projectile) {
        val owner = structures[p.ownerId]
        val troopOwner = if (owner == null) troops.firstOrNull { it.id == p.ownerId } else null
        val payer = owner?.owner ?: troopOwner?.owner ?: 0
        if (p.splash > 0f) {
            for (e in enemies) if (e.alive && dist(e.x, e.y, p.x, p.y) <= p.splash) {
                if (p.groundOnly && e.def.flying) continue
                val dmg = p.damage * (1f - e.def.splashResist)
                damage(e, dmg, p.type, owner, visual = p.visual, payer = payer, armorPierce = p.armorPierce, bossDamageBonus = p.bossDamageBonus)
                applyProjectileStatuses(e, p, payer)
            }
            events += GameEvent.Hit(p.x, p.y, p.damage.toInt(), p.type, p.splash, p.visual)
        } else {
            val t = enemies.firstOrNull { it.id == p.targetId && it.alive } ?: return
            val dealt = damage(t, p.damage, p.type, owner, troopOwner, p.visual, payer, armorPierce = p.armorPierce, bossDamageBonus = p.bossDamageBonus)
            applyProjectileStatuses(t, p, payer)
            events += GameEvent.Hit(t.x, t.y, dealt, p.type, 0f, p.visual)
        }
    }

    private fun updateVolleys() {
        val it = volleys.iterator()
        while (it.hasNext()) {
            val v = it.next()
            v.timer -= DT
            if (v.timer > 0f) continue
            for (e in enemies) if (e.alive && dist(e.x, e.y, v.x, v.y) <= Content.VOLLEY_RADIUS) damage(e, v.damage, DamageType.PIERCE, null, payer = v.owner)
            events += GameEvent.VolleyImpact(v.x, v.y)
            it.remove()
        }
    }

    private fun updateMeteors() {
        val it = meteors.iterator()
        while (it.hasNext()) {
            val m = it.next()
            m.timer -= DT
            if (m.timer > 0f) continue
            for (e in enemies) if (e.alive && dist(e.x, e.y, m.x, m.y) <= Ability.METEOR.radius) {
                damage(e, m.damage, DamageType.EXPLOSIVE, null, visual = "meteor", payer = m.owner)
                e.burnTimer = max(e.burnTimer, 4f)
                e.burnDps = max(e.burnDps, m.damage * 0.06f)
                e.burnOwnerId = 0
                e.burnPayer = m.owner
            }
            events += GameEvent.MeteorImpact(m.x, m.y)
            it.remove()
        }
    }

    private fun updateTar() {
        val it = tarPits.iterator()
        while (it.hasNext()) {
            val t = it.next()
            t.timer -= DT
            if (t.timer <= 0f) it.remove()
        }
        if (smokes.isNotEmpty()) {
            for (s in smokes) s.timer -= DT
            smokes.removeAll { it.timer <= 0f }
        }
    }

    private fun damage(
        e: Enemy,
        raw: Float,
        type: DamageType,
        owner: Structure?,
        troop: Troop? = null,
        visual: String = "",
        payer: Int = 0,
        armorPierce: Float = 0f,
        bossDamageBonus: Float = 0f,
    ): Int {
        var mult = Content.damageMultiplier(type, e.def.armor)
        if (armorPierce > 0f && e.def.armor == Armor.HEAVY) mult = min(1f, mult + armorPierce)
        var dealt = raw * mult
        if (bossDamageBonus > 0f && (e.def.boss || e.def.splitInto != null)) dealt *= (1f + bossDamageBonus)
        if (e.brittleTimer > 0f) dealt *= Content.BRITTLE_MULTIPLIER
        if (e.armorShred > 0f) dealt *= (1f + e.armorShred)
        if (e.inTar && setup?.loadout != null && knows(Ability.TAR, Mastery.MAX_LEVEL)) dealt *= 1.25f
        if (carries(Relic.WINTER) && (e.slowTimer > 0f || e.frozenTimer > 0f)) dealt *= 1.15f
        // Combo: fire on a chilled raider shatters the ice.
        if ((visual == "brazier" || visual == "dragon" || visual == "meteor") && e.slowTimer > 0f) {
            dealt *= Content.SHATTER_MULTIPLIER
            e.frozenTimer = 0f
            e.slowTimer = 0f
            e.deepSlowTimer = 0f
            stats.shatters++
            events += GameEvent.Shatter(e.x, e.y, dealt.toInt())
        }
        e.hp -= dealt
        if (e.hp <= 0f && e.alive) {
            e.alive = false
            if (e.assaultId != 0) assaultOutcome(e.assaultId, killed = true)
            if (e.soldier >= 0) fallen += e.soldier
            val bounty = (e.def.bounty * bountyMult * (1f + 0.2f * boonStacks(Boon.PLUNDER))).roundToInt()
            val p = payer.coerceIn(0, playerCount - 1)
            purses[p].gold += bounty
            stats.goldEarned += bounty
            stats.goldByPlayer[p] += bounty
            stats.killsByPlayer[p]++
            stats.kills++
            stats.killScore += bounty * 10
            stats.killsByType[e.def.id] = (stats.killsByType[e.def.id] ?: 0) + 1
            if (e.def.boss) stats.bossKills++
            events += GameEvent.EnemyDied(e.id, e.def.id, e.x, e.y, bounty)
            if (owner != null) {
                stats.killsByTower[owner.defId] = (stats.killsByTower[owner.defId] ?: 0) + 1
                stats.learn(owner.defId, if (e.def.boss) Mastery.POINTS_BOSS else Mastery.POINTS_KILL)
                val before = owner.rank
                owner.xp += e.def.bounty * 3
                owner.kills++
                if (owner.rank > before) events += GameEvent.RankUp(owner.id, owner.rank)
            }
            if (troop != null) {
                troop.xp += e.def.bounty * 3
                troop.kills++
                stats.killsByTroop[troop.def.id] = (stats.killsByTroop[troop.def.id] ?: 0) + 1
                if (troop.squadId != 0) stats.learn(troop.def.id, if (e.def.boss) Mastery.POINTS_BOSS else Mastery.POINTS_TROOP_KILL)
                if (troop.squadId != 0) squads.firstOrNull { it.id == troop.squadId }?.let { it.kills++ }
            }
            val child = e.def.splitInto
            if (child != null && e.def.splitCount > 0) {
                val cd = Content.enemy(child)
                repeat(e.def.splitCount) { k ->
                    val a = k * 2.094f
                    val c = Enemy(
                        nextId++, cd, e.x + Det.sin(a) * 0.3f, e.y + Det.cos(a) * 0.3f,
                        spawnHp(cd, wave), rng.range(-0.28f, 0.28f),
                    )
                    c.lastTile = e.lastTile
                    c.assaultId = 0
                    pendingEnemies += c
                }
                events += GameEvent.Split(e.x, e.y, e.def.splitCount)
            }
        }
        return dealt.toInt()
    }

    /** Enemies the player is about to face, by type. */
    fun nextWavePreview(): List<Pair<String, Int>> {
        val groups = waveGroups(wave)
        val base = if (groups != null) {
            val m = LinkedHashMap<String, Int>()
            for (g in groups) m[g.enemyId] = (m[g.enemyId] ?: 0) + g.count
            m.toList()
        } else Content.waveComposition(wave, waveStrength.toInt())
        return base + (if (pendingRivalUnits > 0) listOf("rival" to pendingRivalUnits) else emptyList())
    }

    fun drainEvents(): List<GameEvent> {
        val copy = ArrayList(events)
        events.clear()
        return copy
    }

    /**
     * Fingerprint of the whole battle state. Lockstep players compare it to detect a desync
     * (every phone must compute exactly the same battle).
     */
    fun stateHash(): Long {
        var h = 1125899906842597L
        fun mix(v: Long) { h = 31 * h + v }
        fun mix(f: Float) = mix(f.toRawBits().toLong())
        mix(tick.toLong()); mix(wave.toLong()); mix(keepHp.toLong()); mix(leaks.toLong()); mix(countdown)
        for (p in purses) { mix(p.gold); mix(p.wood); mix(p.stone) }
        for (s in structures.values) { mix(s.id.toLong()); mix(s.level.toLong()); mix(s.xp.toLong()); mix(s.cooldown) }
        for (e in enemies) { mix(e.id.toLong()); mix(e.x); mix(e.y); mix(e.hp) }
        for (t in troops) { mix(t.id.toLong()); mix(t.x); mix(t.y); mix(t.hp) }
        for (p in projectiles) { mix(p.id.toLong()); mix(p.x); mix(p.y) }
        for ((b, n) in boons) { mix(b.ordinal.toLong()); mix(n.toLong()) }
        // Campaign cards only: shared-gear battles must hash exactly like servers that don't know the cards.
        if (setup?.loadout != null) {
            for (s in squads) { mix(s.id.toLong()); mix(s.level.toLong()); mix(s.x); mix(s.y); for (w in s.waits) mix(w) }
            for (e in enemies) mix(e.frozenTimer)
            for (m in meteors) { mix(m.x); mix(m.y); mix(m.timer) }
            mix(rallyTimer)
        }
        return h
    }

    // ---------------------------------------------------------------- save / load

    fun toSave(): SaveData = SaveData(
        seed = seed,
        gold = res.gold, wood = res.wood, stone = res.stone,
        wave = wave, bestWave = bestWave,
        structures = structures.values.filter { it.kind != StructureKind.KEEP }.map {
            SavedStructure(it.defId, it.x, it.y, it.level, it.xp, it.kills, it.invested, it.specialization, it.priority, it.power, it.haste)
        },
        troops = troops.filter { !it.summoned }.map { it.toData() },
    )

    /** Rebuilds the base from a save. Waves restart from the PREP phase (time is paused while offline). */
    fun loadFrom(save: SaveData) {
        require(save.seed == seed) { "Seed mismatch" }
        res.gold = save.gold
        res.wood = save.wood
        res.stone = save.stone
        wave = save.wave
        bestWave = save.bestWave
        for (ss in save.structures) restore(ss)
        returnTroops(save.troops)
        recomputeFlow()
        phase = Phase.PREP
        countdown = WAVE_DELAY * breather
    }

    private fun restore(ss: SavedStructure): Structure? {
        if (!inBounds(ss.x, ss.y)) return null
        val i = idx(ss.x, ss.y)
        if (occupant[i] >= 0 || !tiles[i].buildable || (!Content.isBuilding(ss.defId) && !Content.isTower(ss.defId))) return null
        val kind = when {
            Content.isBuilding(ss.defId) -> StructureKind.BUILDING
            Content.tower(ss.defId).isWall -> StructureKind.WALL
            else -> StructureKind.TOWER
        }
        val s = Structure(nextId++, kind, ss.defId, ss.x, ss.y)
        s.level = ss.level
        s.xp = ss.xp
        s.kills = ss.kills
        s.invested = ss.invested
        s.specialization = ss.specialization
        s.priority = ss.priority
        s.power = ss.power
        s.haste = ss.haste
        addStructure(s)
        return s
    }

    /**
     * Brings an idle base in line with [save] and keeps every structure that is still there, so only real changes
     * show on screen. With [announce] new and improved structures are reported as events.
     */
    fun sync(save: SaveData, announce: Boolean) {
        require(save.seed == seed) { "Seed mismatch" }
        res.gold = save.gold
        res.wood = save.wood
        res.stone = save.stone
        wave = save.wave
        bestWave = save.bestWave
        val wanted = save.structures.associateBy { it.x to it.y }
        for (s in structures.values.toList()) {
            if (s.kind != StructureKind.KEEP && wanted[s.x to s.y]?.defId != s.defId) removeStructure(s)
        }
        for (ss in save.structures) {
            val s = structureAt(ss.x, ss.y)
            if (s == null) {
                restore(ss)?.let { if (announce) events += GameEvent.Built(it.id) }
            } else if (s.kind != StructureKind.KEEP) {
                if (announce && ss.level > s.level) events += GameEvent.Upgraded(s.id, ss.level)
                s.level = ss.level
                s.xp = ss.xp
                s.kills = ss.kills
                s.invested = ss.invested
                s.specialization = ss.specialization
                s.priority = ss.priority
                s.power = ss.power
                s.haste = ss.haste
            }
        }
        val home = troops.filter { !it.summoned }.map { it.toData() }
        if (home != save.troops) {
            troops.clear()
            returnTroops(save.troops)
            if (announce && troops.size > home.size) events += GameEvent.TroopRecruited(troops.last().id)
        }
        recomputeAuras()
        recomputeFlow()
    }
}

class MutableRes(start: Cost) {
    var gold = start.gold.toFloat()
    var wood = start.wood.toFloat()
    var stone = start.stone.toFloat()

    fun canAfford(c: Cost) = gold >= c.gold && wood >= c.wood && stone >= c.stone
    fun pay(c: Cost) {
        gold -= c.gold; wood -= c.wood; stone -= c.stone
    }
    fun add(c: Cost) {
        gold += c.gold; wood += c.wood; stone += c.stone
    }
    fun addScaled(c: Cost, f: Float) {
        gold += c.gold * f; wood += c.wood * f; stone += c.stone * f
    }
}

internal fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = ax - bx
    val dy = ay - by
    return sqrt(dx * dx + dy * dy)
}
