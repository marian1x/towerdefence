package com.marian1x.agesofsiege.game

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.Ability
import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.ArmorySlot
import com.marian1x.agesofsiege.core.ArmoryUpgrade
import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.BattleResult
import com.marian1x.agesofsiege.core.BattleSetup
import com.marian1x.agesofsiege.core.DailyChallenge
import com.marian1x.agesofsiege.core.WeeklyGauntlet
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.LevelMode
import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Levels
import com.marian1x.agesofsiege.core.Outcome
import com.marian1x.agesofsiege.core.PlayerProfile
import com.marian1x.agesofsiege.core.TargetPriority
import com.marian1x.agesofsiege.core.Campaign
import com.marian1x.agesofsiege.core.CampaignSave
import com.marian1x.agesofsiege.core.CampaignSettings
import com.marian1x.agesofsiege.core.Burning
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.Charm
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.ColonyFocus
import com.marian1x.agesofsiege.core.CommandResult
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.EnemyDef
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EvolutionContent
import com.marian1x.agesofsiege.core.GameEvent
import com.marian1x.agesofsiege.core.Phase
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.Forged
import com.marian1x.agesofsiege.core.ForgeSpot
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.core.KeepWork
import com.marian1x.agesofsiege.core.Artifact
import com.marian1x.agesofsiege.core.HeroRecord
import com.marian1x.agesofsiege.core.SaveData
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.core.SeasonStory
import com.marian1x.agesofsiege.core.Structure
import com.marian1x.agesofsiege.core.StructureKind
import com.marian1x.agesofsiege.core.TowerSpecialization
import com.marian1x.agesofsiege.core.Trade
import com.marian1x.agesofsiege.core.TradeEnd
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.engine.BattleArt
import com.marian1x.agesofsiege.engine.TerrainArt
import com.marian1x.agesofsiege.engine.PaintedGround
import com.marian1x.agesofsiege.engine.SceneryArt
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.CyberArt
import com.marian1x.agesofsiege.engine.Skyscrapers
import com.marian1x.agesofsiege.engine.KeepArt
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary
import com.marian1x.agesofsiege.engine.Models
import com.marian1x.agesofsiege.engine.Palette
import com.marian1x.agesofsiege.engine.Renderer3D
import com.marian1x.agesofsiege.engine.TowerArt
import com.marian1x.agesofsiege.engine.model
import com.marian1x.agesofsiege.engine.size
import com.marian1x.agesofsiege.net.Leaderboards
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

sealed class InputMode {
    object Normal : InputMode()
    data class Build(val defId: String) : InputMode()
    /** Waiting for a tap on the battlefield to cast an ability. */
    data class Cast(val ability: Ability) : InputMode()
    /** Waiting for a tap on the road: hires the squad of [unitId] there, or moves it if it is already in the field. */
    data class Post(val unitId: String) : InputMode()
    /** Siege: the next tap throws smoke. */
    object Smoke : InputMode()
}

/** Live tile preview before placing a tower or building (shows 3D ghost + range ring). */
data class BuildPreview(
    val defId: String,
    val tx: Int,
    val ty: Int,
    val valid: Boolean,
    val reason: String?,
    val range: Float,
)

/** Guided onboarding steps shown on Level 1-1 for new players. */
enum class TutorialStep(val index: Int, val title: String, val hint: String) {
    SELECT_ARCHER(1, "Build Your First Tower", "Tap the Archer card at the bottom."),
    PLACE_TOWER(2, "Place Beside the Road", "Tap a green tile to preview range, then tap again or press BUILD."),
    CALL_WAVE(3, "Call the First Wave", "Build another tower or tap CALL at the top for bonus gold."),
    CAST_VOLLEY(4, "Commander Ability", "Tap VOLLEY (bottom-right), then tap raiders to rain arrows!"),
    UPGRADE_TOWER(5, "Upgrade a Tower", "Tap any tower on the field, then press LEVEL 2 to boost it."),
}

data class SelectedInfo(
    val id: Int,
    val defId: String,
    val name: String,
    val kind: StructureKind,
    val level: Int,
    val maxLevel: Int,
    val rank: Int,
    val xp: Int,
    val nextRankXp: Int?,
    val kills: Int,
    val upgradeCost: Cost?,
    val refund: Cost,
    /** Selling now is an undo: the full price comes back. */
    val fullRefund: Boolean = false,
    val stats: String,
    val nextStats: String? = null,
    val nextRange: Float? = null,
    val specialization: TowerSpecialization?,
    val priority: TargetPriority = TargetPriority.FIRST,
    val support: Boolean = false,
    val specCost: Cost = Content.specializationCost,
    /** Co-op: who built it, and whether it is yours to upgrade or sell. */
    val ownerName: String? = null,
    val ownerColor: Int = 0,
    val mine: Boolean = true,
)

data class Toast(val id: Long, val text: String, val color: Long)

/** Short cinematic banner shown when a new wave or boss wave begins. */
data class WaveBannerNotice(val id: Long, val title: String, val subtitle: String, val isBoss: Boolean)

/** A big animated shout in the middle of the battlefield (multi-kills, Treasure Wagons). */
data class Callout(val id: Long, val title: String, val subtitle: String, val color: Long, val level: Int = 0)

/** What covers the screen while the scene changes: castle gates on the way into a battle or a city, clouds on the way up and out. */
enum class CurtainStyle { GATES, CLOUDS }

/** [shut]: the scene has already changed, so the cover is there at once and only opens. */
data class Curtain(
    val id: Long, val title: String, val subtitle: String, val accent: Long,
    val style: CurtainStyle = CurtainStyle.GATES, val shut: Boolean = false,
)

/**
 * Campaign map after a win: the won banner stamps its new stars, the road to the newly opened battle draws
 * itself and its banner drops in. [briefAfter] opens that battle's briefing once the show is over.
 */
data class MapCelebration(
    val id: Long,
    val fromIndex: Int,
    val toIndex: Int?,
    val stars: Int,
    val newStars: Int,
    val chapterOpened: Int?,
    val briefAfter: String? = null,
    /** A secret battle that these stars opened. */
    val secretOpened: LevelDef? = null,
)

enum class Screen { MENU, GAME, WORLD, CAMPAIGN }
enum class Overlay {
    NONE, PAUSE, SETTINGS, NEW_GAME, ARMY, CONFIRM_RESTART, MULTIPLAYER, SPECIALIZATION,
    BRIEFING, RESULTS, PERKS, QUESTS, DAILY, LEADERBOARD, BESTIARY, EVOLUTION, ARMORY, CARDS, LOADOUT, CITY_GATE, CITY_KEEP, CITY_SIEGES,
    CITY_TREASURY, CITY_MARKET, CITY_SEASON, CITY_CHAT, CITY_ALLIANCE,
}

/** A coin flying from a fallen raider to the gold counter (screen pixels). */
class CoinFly(val x: Float, val y: Float) {
    var t = 0f
}

/** Player preferences (device-local, not part of the save). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var highQuality by mutableStateOf(sp.getBoolean("hq", true))
    var damageNumbers by mutableStateOf(sp.getBoolean("dmg", true))
    var cameraShake by mutableStateOf(sp.getBoolean("shake", true))
    var sfxVolume by mutableFloatStateOf(sp.getFloat("sfx", 0.8f))
    var musicVolume by mutableFloatStateOf(sp.getFloat("music", 0.45f))
    var haptics by mutableStateOf(sp.getBoolean("haptics", true))
    var relayEndpoint: String
        get() = sp.getString("relayEndpoint", "").orEmpty()
        set(value) { sp.edit().putString("relayEndpoint", value).apply() }

    fun save() {
        sp.edit().putBoolean("hq", highQuality).putBoolean("dmg", damageNumbers).putBoolean("shake", cameraShake)
            .putFloat("sfx", sfxVolume).putFloat("music", musicVolume).putBoolean("haptics", haptics).apply()
    }
}

/** What the attacker sees of a siege. */
data class SiegeInfo(
    val damage: Int, val seconds: Int, val left: List<Pair<String, Int>>, val fighting: Int, val smokeSeconds: Int, val started: Boolean,
    /** Knights can be called with the charges of the Keep; they have been called. */
    val knights: Boolean, val called: Boolean,
)

/** Observable state for the Compose HUD. */
class HudState {
    /** Help that a raid can get for charges of the Keep, and why it can't at the moment. */
    var charms by mutableStateOf<List<Pair<Charm, String?>>>(emptyList())
    /** The siege this ruler is fighting, or null. */
    var siege by mutableStateOf<SiegeInfo?>(null)
    var gold by mutableIntStateOf(0)
    var wood by mutableIntStateOf(0)
    var stone by mutableIntStateOf(0)
    var wave by mutableIntStateOf(1)
    var bestWave by mutableIntStateOf(0)
    var phase by mutableStateOf(Phase.PREP)
    var countdown by mutableIntStateOf(0)
    var enemiesLeft by mutableIntStateOf(0)
    var keepHp by mutableIntStateOf(Content.KEEP_MAX_HP)
    var volleyReady by mutableFloatStateOf(1f)
    var speed by mutableIntStateOf(1)
    var paused by mutableStateOf(false)
    var mode by mutableStateOf<InputMode>(InputMode.Normal)
    var buildPreview by mutableStateOf<BuildPreview?>(null)
    var selected by mutableStateOf<SelectedInfo?>(null)
    var nearbyStructures by mutableStateOf<List<Int>>(emptyList())
    var preview by mutableStateOf<List<Pair<String, Int>>>(emptyList())
    val toasts = mutableStateListOf<Toast>()

    var screen by mutableStateOf(Screen.MENU)
    var overlay by mutableStateOf(Overlay.NONE)
    var garrison by mutableStateOf<Map<String, Int>>(emptyMap())
    var armyCap by mutableIntStateOf(0)
    var awayRoster by mutableStateOf<Map<String, Int>>(emptyMap())
    val readyTroops get() = garrison.values.sum()
    val away get() = awayRoster.values.sum()
    val armyTotal get() = readyTroops + away
    var hasBarracks by mutableStateOf(false)
    var settings by mutableStateOf(CampaignSettings())
    var expeditionCount by mutableIntStateOf(0)
    val reports = mutableStateListOf<Pair<String, Boolean>>()
    /** Realm cell picked in the 3D realm view. */
    var realmSel by mutableStateOf<Pair<Int, Int>?>(null)
    // Evolution Mode (Offline vs AI & Orbital Ark).
    var era by mutableStateOf(Era.MEDIEVAL)
    var arkStage by mutableIntStateOf(0)
    var galaxy by mutableIntStateOf(1)
    var outposts by mutableIntStateOf(0)
    var colonyCount by mutableIntStateOf(0)
    var evolutionVersion by mutableIntStateOf(0)
    var realmSecond by mutableIntStateOf(0)

    // Campaign battles.
    var inBattle by mutableStateOf(false)
    var battleMode by mutableStateOf(LevelMode.NORMAL)
    var battleName by mutableStateOf("")
    var totalWaves by mutableIntStateOf(0)
    var leaks by mutableIntStateOf(0)
    var twoStarLeaks by mutableIntStateOf(0)
    var keepMax by mutableIntStateOf(Content.KEEP_MAX_HP)
    var towers by mutableStateOf<List<String>>(emptyList())
    /** Secret battles may limit how many towers stand at once (0 = no limit). */
    var towerLimit by mutableIntStateOf(0)
    var towerCount by mutableIntStateOf(0)
    /** Squads the player brought along (hired or not), and the one selected on the battlefield (unit id). */
    var troops by mutableStateOf<List<SquadInfo>>(emptyList())
    var squadSel by mutableStateOf<String?>(null)
    /** Cards being revealed on the campaign map. */
    var newCards by mutableStateOf<List<com.marian1x.agesofsiege.core.Card>>(emptyList())
    var abilities by mutableStateOf<List<Ability>>(listOf(Ability.VOLLEY))
    var abilityReady by mutableStateOf<Map<Ability, Float>>(emptyMap())
    var abilitySeconds by mutableStateOf<Map<Ability, Int>>(emptyMap())
    var goldOnly by mutableStateOf(false)
    var goldPulse by mutableIntStateOf(0)
    var intro by mutableStateOf(false)
    /** Level picked on the campaign map (briefing dialog). */
    var briefing by mutableStateOf<LevelDef?>(null)
    var summary by mutableStateOf<BattleSummary?>(null)
    /** Bumped whenever the profile changes so profile screens recompose. */
    var profileVersion by mutableIntStateOf(0)
    var leaderboardId by mutableStateOf<String?>(null)
    var leaderboardTitle by mutableStateOf("")
    var race by mutableStateOf<RaceInfo?>(null)
    var raceVersion by mutableIntStateOf(0)
    /** Co-op battle on the game server (team, my slot), or null. */
    var coop by mutableStateOf<CoopInfo?>(null)
    /** True when no turns arrived for a while in a co-op battle (someone away or a bad connection). */
    var coopWaiting by mutableStateOf(false)
    /** Enemy currently inspected in the quick bestiary dialog. */
    var bestiaryEnemyId by mutableStateOf<String?>(null)
    /** Active interactive tutorial step on Level 1-1 (null when inactive/complete). */
    var tutorialStep by mutableStateOf<TutorialStep?>(null)
    /** Cinematic wave-start announcement banner (auto-dismissed in UI). */
    var waveNotice by mutableStateOf<WaveBannerNotice?>(null)
    /** Endless: Spoils of War waiting for a choice (empty when none), and the boons taken so far. */
    var spoilsOffer by mutableStateOf<List<com.marian1x.agesofsiege.core.Boon>>(emptyList())
    var spoils by mutableStateOf<Map<com.marian1x.agesofsiege.core.Boon, Int>>(emptyMap())
    /** Multi-kill or treasure shout (auto-dismissed by the UI). */
    var callout by mutableStateOf<Callout?>(null)
    /** The gates stay shut until the server has answered (at most a few seconds). */
    var curtainHold by mutableStateOf(false)
    /** The gates have started to open: the scene behind them may begin its own entrance. */
    var curtainOpening by mutableStateOf(false)
    /** Scene-change gates (null when the screen is open). */
    var curtain by mutableStateOf<Curtain?>(null)
    /** Campaign map progress animation (null when idle). */
    var mapCelebration by mutableStateOf<MapCelebration?>(null)
}

/** Where a camera looks from: orbit target, distance, pitch and yaw. One per view (base / realm). */
class GameController private constructor(private val context: Context, val r3d: Renderer3D, private val models: ModelLibrary) : Choreographer.FrameCallback {
    val hud = HudState()
    /** Bumped every frame so the overlay canvas redraws. */
    val frame = mutableIntStateOf(0)
    val floatingTexts = ArrayList<FloatingText>()

    val prefs = Prefs(context)
    val audio = Audio(context, prefs).also { UiSound.audio = it }
    var campaign: Campaign = loadOrNew()
        private set
    /** Campaign progress (stars, Glory, quests...). */
    val profile: PlayerProfile = loadProfile()
    private var armoryBack = Overlay.NONE
    private var loadoutBack = Overlay.NONE
    /** The level battle being fought, or null for the realm base. */
    var battle: LevelBattle? = null
        private set
    /** The visit to this player's city in the online world, or null. */
    var city by mutableStateOf<CityPlay?>(null)
        private set
    /** The last show of a season, or null. */
    var launch by mutableStateOf<ArkLaunch?>(null)
        private set
    private var viewBeforeLaunch: FloatArray? = null
    /** [campaign] shows the online city right now, so it must not be saved over the player's own realm. */
    private var showingCity = false
    val game: BaseGame get() = battle?.game ?: city?.raid?.game ?: city?.siege?.game ?: campaign.base
    val hasSave: Boolean get() = DiskWriter.exists(saveFile)
    /** Coins flying to the gold counter (drawn by the HUD overlay). */
    val coinFlies = ArrayList<CoinFly>()
    /** A fixed realm used as the illustrated campaign map. */
    val mapCampaign: Campaign by lazy { Campaign(CAMPAIGN_MAP_SEED, CampaignSettings()).also { prepareCampaignMap(it) } }

    private val meshCache = HashMap<String, Mesh>()
    private val meshBounds = HashMap<String, FloatArray>()
    private val ringMeshCached by lazy { mesh("ring") { Models.ringMesh(this) } }
    private val fx = Fx(r3d, mesh("cube") { Models.cube(this) }, mesh("vapor") { Models.vapor(this) }, mesh("spark") { Models.spark(this) }, ringMeshCached)
    private val arsenalFx = ArsenalFx(r3d, models, fx)
    private val lighting = LightingController(r3d)
    private val cam = CameraController(r3d)
    private val eraVisuals = EraVisuals(models)
    val realm = RealmView(r3d, models, eraVisuals, profile) { paintedGround.detail }
    private val villagers = Villagers(r3d, models)
    private var smokeTimer = 0f

    // Static world: glTF ground + obstacles, procedural water.

    private class Piece(val root: Int, val bounds: FloatArray, val model: Model? = null) {
        val top get() = bounds[4]
    }

    private class StructureVisual(
        val base: Piece,
        val head: Piece?,
        val detail: Piece?,
        val aura: Int = 0,
        val level: Int,
        val specialization: TowerSpecialization?,
        val era: Era,
        val headY: Float,
        /** Jewels, or the skin and the weapons of the Keep, see [lookOf]. */
        val look: String = "",
        val extra: Piece? = null,
        /** Marksmen on the towers of the Keep. */
        val guards: List<Piece> = emptyList(),
    ) {
        val crew get() = head?.model?.name?.startsWith("archer_crew") == true
        var animTime = Random.nextFloat() * 3f
        /** 1 -> 0 after being selected: a short squash-and-stretch so the player sees what was picked. */
        var pop = 0f
        /** 1 -> 0 right after being built: the tower rises out of the ground. */
        var rise = 0f
    }

    /** Structures built this frame (their visual rises once created). */
    private val risingIds = HashSet<Int>()

    // Interactive FTUE tutorial state (Level 1-1 for first-time commanders).
    private var tutorialActive = false
    private var tutorialUsedVolley = false
    private var tutorialUpgraded = false

    private var noticeId = 1L
    private var calloutId = 1L
    private var curtainId = 1L
    private var curtainAction: (() -> Unit)? = null
    private var curtainSince = 0L
    /** Level whose briefing opens once the new cards have been collected. */
    private var briefAfterCards: LevelDef? = null
    /** Shown on the next visit to the campaign map (set when a win opens new ground). */
    private var pendingCelebration: MapCelebration? = null
    /** The secret battle the map opens on after it was fought. */
    private var mapFocus: LevelDef? = null
    /** Simulation times of the latest kills (multi-kill announcer) and the biggest streak shouted so far. */
    private val killTimes = ArrayDeque<Float>()
    private var streakShown = 0

    private class EnemyVisual(val model: Model, val def: EnemyDef) {
        var lastHp = Float.MAX_VALUE
        var pop = 0f
        var animTime = Random.nextFloat() * 2f
        var yaw = 0f
        var x = 0f
        var z = 0f
        var tintedEra: Era? = null
        // Base (era) tint and the short white flash when hit.
        var tr = 1f
        var tg = 1f
        var tb = 1f
        var flashing = false
        var frozen = false
    }

    private class TroopVisual(val model: Model, val scale: Float, val era: Era) {
        /** Null until it has been dressed for the first time. */
        var skinOf: String? = null
        val vehicle = !model.hasAnimation("idle")
        var animTime = Random.nextFloat() * 2f
        var yaw = 0f
        var x = 0f
        var z = 0f
    }

    private class Corpse(val model: Model, var x: Float, var z: Float, var yaw: Float, val scale: Float) {
        var t = 0f
        /** Thrown into the air by an explosion. */
        var y = 0f
        var vx = 0f
        var vy = 0f
        var vz = 0f
    }

    /** A building that is falling down: it leans over and sinks into its own dust. */
    private class Ruin(val visual: StructureVisual, val x: Float, val z: Float) {
        var t = 0f
        val lean = (if (Random.nextBoolean()) 1f else -1f) * (0.35f + Random.nextFloat() * 0.3f)
    }

    private val ruins = ArrayList<Ruin>()

    /** Explosions of this step (x, z, reach): whoever dies in them is thrown. */
    private val blasts = ArrayList<FloatArray>()

    /** Seconds since the Keep began to fall; below zero while it stands. */
    private var keepFall = -1f
    private var keepBlastAt = 0f

    /** What happens once the last moment of a battle has been seen, and when. */
    private var afterBattle: (() -> Unit)? = null
    private var afterBattleIn = 0f
    private var shakeClock = 0f

    private val structureVisuals = HashMap<Int, StructureVisual>()
    private val enemyVisuals = HashMap<Int, EnemyVisual>()
    /** Wings, rams, shields and staffs carried by the new raider types. */
    private val enemyExtras = HashMap<Int, Piece>()
    private val troopVisuals = HashMap<Int, TroopVisual>()
    private val troopDiedIds = HashSet<Int>()
    private val corpses = ArrayList<Corpse>()
    private val diedIds = HashSet<Int>()
    private val projectileVisuals = HashMap<Int, Piece>()
    private val towerMaterial = r3d.litInstance(Palette.WHITE)
    private val metalTowerMaterial = r3d.litInstance(Palette.WHITE, r3d.metalMaterial)
    private val crystalTowerMaterial = r3d.litInstance(Palette.WHITE, r3d.crystalMaterial)
    private val bannerAuraMi = r3d.litInstance(0xFFD66B, r3d.ghostMaterial, 0.28f)
    private var selectionModel: Model? = null
    private var selectionFor = -1

    // Overlays: selection range ring (+ next-level upgrade preview ring), build ghost + build range ring, grid, volley marker.
    private val ringMi = r3d.litInstance(0xFFFFFF, r3d.ghostMaterial, 0.5f)
    private val ringEntity = r3d.createRenderable(ringMeshCached, ringMi, shadows = false)
    private val nextRingMi = r3d.litInstance(0xFFD66B, r3d.ghostMaterial, 0.35f)
    private val nextRingEntity = r3d.createRenderable(ringMeshCached, nextRingMi, shadows = false)
    private val buildRangeMi = r3d.litInstance(0x6FE08A, r3d.ghostMaterial, 0.55f)
    private val buildRangeEntity = r3d.createRenderable(ringMeshCached, buildRangeMi, shadows = false)
    private val ghostMi = r3d.litInstance(0x55FF77, r3d.ghostMaterial, 0.45f)
    private val ghostEntity = r3d.createRenderable(mesh("tile") { Models.tileMarker(this) }, ghostMi, shadows = false)
    private val volleyMi = r3d.litInstance(0xFF5533, r3d.ghostMaterial, 0.3f)
    private val volleyEntity = r3d.createRenderable(mesh("disc") { Models.discMesh(this) }, volleyMi, shadows = false)
    private var gridEntity = 0
    private var gridMesh: Mesh? = null
    private val gridMi = r3d.litInstance(0xFFFFFF, r3d.ghostMaterial, 0.24f)
    private var ringShown = false
    private var nextRingShown = false
    private var buildRangeShown = false
    private var ghostShown = false
    private var gridShown = false
    private var volleyShown = false
    /** Where a Volley or Meteor is about to land: x, z, radius, warning time; and the seconds left. */
    private var volleyMarkers = ArrayList<Pair<FloatArray, Float>>()
    private var ghostTimer = 0f
    private var cachedPathsKey = ""
    private var cachedPaths: List<List<Pair<Float, Float>>> = emptyList()

    private var running = false
    private var lastNanos = 0L
    private var acc = 0f
    private var hudTimer = 0f
    private var toastId = 0L
    private var shake = 0f

    // Battlefield extras (roads, ponds, gate flags, Orbital Ark) rebuilt per level/era; tar pits; weather.
    private val levelPieces = ArrayList<Pair<Int, Mesh?>>()
    private val tarEntities = ArrayList<Int>()
    private val tarShown = ArrayList<Boolean>()
    private val tarMi = r3d.litInstance(0x2A1C12, r3d.ghostMaterial, 0.72f)
    private val tarMesh by lazy { mesh("disc") { Models.discMesh(this) } }
    /** Bright shots and flames. */
    private val arkGlowMi = r3d.litInstance(0xFFFFFF, r3d.glowMaterial)
    /** Everything the Cyberpunk age builds. */
    private val neonMi = r3d.litInstance(0xFFFFFF, r3d.neonMaterial)
    private val traffic = SkyTraffic(r3d)
    private val foliageMi = r3d.litInstance(0xFFFFFF, r3d.foliageMaterial).also { it.setParameter("wind", 1f) }
    private val emberMi = r3d.litInstance(0xFFFFFF, r3d.glowMaterial)
    /** Trees of the painted battlefields: the same swaying material as grass, but much stiffer. */
    private val treeMi = r3d.litInstance(0xFFFFFF, r3d.foliageMaterial).also { it.setParameter("wind", 0.3f) }
    private val clothMi = r3d.litInstance(0xFFFFFF, r3d.clothMaterial)
    private val bannerMesh by lazy { r3d.upload(MeshBuilder().apply { BattleArt.bannerCloth(this, 0x2F5FB8, Palette.GOLD) }) }
    private val foeBannerMesh by lazy { r3d.upload(MeshBuilder().apply { BattleArt.bannerCloth(this, FOE_COLOR, Palette.GOLD) }) }
    private val marks = GroundMarks(r3d)
    private val paintedGround by lazy { PaintedGround(r3d, context) }
    private val birds = Birds(r3d)
    /** Dust kicked up by marching raiders (snow on frozen maps). */
    private var dustColor = 0xB89A6E
    private var arkPulseTimer = 0f
    private var weatherTimer = 0f
    private var keepSmokeTimer = 0f

    /** The last step of [create]. */
    private fun settle() {
        buildWorld()
        r3d.camTargetX = 14f
        r3d.camTargetZ = 8.6f
        r3d.setQuality(prefs.highQuality)
        refreshHud()
        r3d.begin(models.shaders)
    }

    /** The simulation only runs while playing (not on menus or open dialogs). */
    private val simulating: Boolean
        get() {
            val b = battle
            if (b != null && (b.intro > 0f || b.finished || hud.screen != Screen.GAME)) return false
            if (b?.coop != null) return true // co-op battles are paced by the server's turns
            if (inMatch) return mp?.running == true
            city?.let { if ((it.raid?.over ?: it.siege?.over) != false || it.waiting) return false }
            return (hud.screen == Screen.GAME || hud.screen == Screen.WORLD) && !hud.paused &&
                (hud.overlay == Overlay.NONE || hud.overlay == Overlay.ARMY)
        }

    // ------------------------------------------------------------ campaign battles

    private val profileFile get() = File(context.filesDir, "profile.json")

    private fun loadProfile(): PlayerProfile = try {
        PlayerProfile.fromJson(AtomicFile(profileFile).readFully().decodeToString())
    } catch (_: FileNotFoundException) {
        PlayerProfile()
    } catch (t: Throwable) {
        Log.w("AgesOfSiege", "Could not load profile", t)
        PlayerProfile()
    }

    fun saveProfile() {
        DiskWriter.write(profileFile, profile.toJson().encodeToByteArray())
        hud.profileVersion++
    }

    /** Today's number for the Daily Challenge and quests (UTC days). */
    fun today(): Long = System.currentTimeMillis() / 86_400_000L

    /** The campaign map: your capital in the west, the Marauder stronghold in the east. */
    private fun prepareCampaignMap(c: Campaign) {
        c.world.explored.fill(false)
        c.rival.contact = true
    }

    /** Unlocked levels lift the clouds around them. */
    private fun revealCampaignMap() {
        val w = mapCampaign.world
        w.reveal(w.home.first, w.home.second, 3)
        for ((i, l) in Levels.all.withIndex()) {
            if (!profile.isUnlocked(l)) continue
            val (x, y) = levelCell(i)
            w.reveal(x, y, if (profile.stars(l.id) > 0) 3 else 2)
        }
        for ((k, l) in com.marian1x.agesofsiege.core.Secrets.all.withIndex()) if (profile.isUnlocked(l)) {
            val (x, y) = secretCells[k]
            w.reveal(x, y, 2)
        }
    }

    private val levelCells: List<Pair<Int, Int>> by lazy {
        val w = mapCampaign.world
        val ww = com.marian1x.agesofsiege.core.World.W
        val wh = com.marian1x.agesofsiege.core.World.H
        val path = w.path(w.home.first, w.home.second, w.rivalHome.first, w.rivalHome.second).orEmpty()
        val n = Levels.all.size
        if (path.size < 3) return@lazy List(n) { (2 + it * 2).coerceAtMost(ww - 2) to wh / 2 }
        List(n) { i ->
            val k = ((i + 1).toFloat() / (n + 1) * (path.size - 1)).toInt().coerceIn(1, path.size - 1)
            val c = path[k]
            // Zig-zag a little off the road so flags don't overlap.
            val x = c % ww
            val y = c / ww + (if (i % 2 == 0) -1 else 1)
            x to y.coerceIn(1, wh - 2)
        }
    }

    /** Realm cell of the campaign map flag for level number [index]. */
    fun levelCell(index: Int): Pair<Int, Int> = levelCells[index]

    /** World position above a level's flag (for screen labels). */
    fun levelAnchor(index: Int): FloatArray {
        val (x, y) = levelCell(index)
        return realm.labelAnchor(x, y, 1.2f)
    }

    /** Secret battles hide well off the road, two per chapter. */
    private val secretCells: List<Pair<Int, Int>> by lazy {
        val w = mapCampaign.world
        val taken = ArrayList(levelCells)
        com.marian1x.agesofsiege.core.Secrets.all.indices.map { k ->
            val (x, y) = levelCells[secretNeighbour(k)]
            val up = k % 2 == 0
            val cell = (-3..3).flatMap { dx -> (3..6).flatMap { dy -> listOf(x + dx to y + dy, x + dx to y - dy) } }
                .filter { (cx, cy) ->
                    cx in 2..com.marian1x.agesofsiege.core.World.W - 3 && cy in 3..com.marian1x.agesofsiege.core.World.H - 4 &&
                        w.terrainAt(cx, cy).passable && taken.none { hypot((it.first - cx).toFloat(), (it.second - cy).toFloat()) < 3f }
                }
                .minByOrNull { (cx, cy) -> kotlin.math.abs(cx - x) + kotlin.math.abs(kotlin.math.abs(cy - y) - 4) * 2 + (if ((cy < y) == up) 0 else 3) }
                ?: (x to (y + 3).coerceAtMost(com.marian1x.agesofsiege.core.World.H - 3))
            taken += cell
            cell
        }
    }

    /** Index of the campaign level a secret battle branches off from. */
    fun secretNeighbour(k: Int): Int = (k / 2) * 6 + if (k % 2 == 0) 2 else 4

    fun secretAnchor(k: Int): FloatArray {
        val (x, y) = secretCells[k]
        return realm.labelAnchor(x, y, 1.2f)
    }

    /** Glides over to a secret battle that has just opened. */
    fun flyToSecret(level: LevelDef) {
        val (x, y) = secretCells[com.marian1x.agesofsiege.core.Secrets.all.indexOf(level).coerceAtLeast(0)]
        cam.flyRealmTo(RealmView.cellCenter(x), RealmView.cellCenter(y), delay = 0f, seconds = 0.9f)
    }

    /** Main menu -> campaign map, through the gates. */
    fun enterCampaign() = withCurtain("The Campaign", Levels.chapters[profile.currentLevel().chapter - 1].first, 0xFFFFD34D) { openCampaign() }

    fun openCampaign() {
        hud.overlay = Overlay.NONE
        hud.briefing = null
        if (battle != null) endBattle()
        profile.refreshQuests(today())
        revealCampaignMap()
        val celebration = pendingCelebration
        pendingCelebration = null
        val i = celebration?.fromIndex ?: Levels.all.indexOf(profile.currentLevel())
        val secret = com.marian1x.agesofsiege.core.Secrets.all.indexOf(mapFocus)
        mapFocus = null
        val (x, y) = if (secret >= 0) secretCells[secret] else levelCell(i)
        cam.setRealmRigForCell(x, y, dist = 30f)
        hud.mapCelebration = celebration
        celebration?.toIndex?.let { to ->
            // Glide along the road while it draws itself toward the new banner.
            val (tx, ty) = levelCell(to)
            cam.flyRealmTo(RealmView.cellCenter(tx), RealmView.cellCenter(ty), delay = 1.1f, seconds = 1.5f)
        }
        hud.screen = Screen.CAMPAIGN
        hud.profileVersion++
        briefAfterCards = null
        hud.newCards = profile.unseenCards
        if (hud.newCards.isNotEmpty()) hud.overlay = Overlay.CARDS
    }

    /** The player has seen the new cards: they join the collection for good. */
    fun collectCards() {
        profile.equipNew(hud.newCards)
        profile.seenCards += hud.newCards.map { it.id }
        saveProfile()
        hud.overlay = Overlay.NONE
        hud.newCards = emptyList()
        briefAfterCards?.let { openBriefing(it) }
        briefAfterCards = null
    }

    /** The army picker, from the campaign map or from a briefing (it goes back where it came from). */
    fun openLoadout() {
        loadoutBack = if (hud.overlay == Overlay.BRIEFING) Overlay.BRIEFING else Overlay.NONE
        hud.overlay = Overlay.LOADOUT
    }

    fun closeLoadout() {
        hud.overlay = loadoutBack
        loadoutBack = Overlay.NONE
    }

    /** Returns why the card can't be changed, or null when it was. */
    fun toggleGear(card: com.marian1x.agesofsiege.core.Card): String? {
        val err = profile.toggleGear(card)
        if (err != null) audio.play("error", 0.5f) else saveProfile()
        return err
    }

    fun autoGear() {
        profile.autoGear()
        saveProfile()
    }

    fun finishMapCelebration(id: Long) {
        val cel = hud.mapCelebration ?: return
        if (cel.id != id) return
        hud.mapCelebration = null
        cel.briefAfter?.let { Levels.get(it) }?.let { if (hud.screen == Screen.CAMPAIGN && hud.overlay == Overlay.NONE) openBriefing(it) }
    }

    /** Closes the gates, runs [action] behind them (the heavy scene swap), then opens on the new scene. */
    fun withCurtain(title: String, subtitle: String, accent: Long = 0xFFFFD34D, hold: Boolean = false, action: () -> Unit) =
        cover(Curtain(curtainId++, title, subtitle, accent), hold, action)

    /** Clouds drift over the screen, [action] changes the scene behind them, and they part again. */
    private fun withClouds(hold: Boolean = false, action: () -> Unit) {
        // A second tap while the clouds are still moving changes nothing.
        if (hud.curtain == null) cover(Curtain(curtainId++, "", "", 0xFFFFFFFF, CurtainStyle.CLOUDS), hold, action)
    }

    private fun cover(curtain: Curtain, hold: Boolean, action: () -> Unit) {
        if (hud.curtain != null || curtainAction != null) {
            action()
            return
        }
        curtainAction = action
        curtainSince = System.nanoTime()
        hud.curtainHold = hold
        hud.curtainOpening = false
        hud.curtain = curtain
        audio.play("whoosh", 0.45f, rate = if (curtain.style == CurtainStyle.GATES) 0.75f else 1f, minGapMs = 0)
    }

    /** The server has changed the scene: waiting gates may open now; without any, they open on the new scene. */
    private fun arrive(title: String, subtitle: String, accent: Long = 0xFFFFD34D, style: CurtainStyle = CurtainStyle.GATES) {
        releaseCurtain()
        if (hud.curtain != null) return
        curtainSince = System.nanoTime()
        hud.curtainOpening = false
        hud.curtain = Curtain(curtainId++, title, subtitle, accent, style, shut = true)
        if (style == CurtainStyle.GATES) audio.play("wall", 0.45f, rate = 0.8f, minGapMs = 0)
    }

    /** The answer the gates were waiting for is here. */
    internal fun releaseCurtain() {
        hud.curtainHold = false
    }

    /** The UI reports the gates are shut: swap the scene now. */
    fun curtainClosed(id: Long) {
        if (hud.curtain?.id != id) return
        val action = curtainAction ?: return
        curtainAction = null
        if (hud.curtain?.style == CurtainStyle.GATES) {
            audio.play("wall", 0.45f, rate = 0.8f, minGapMs = 0)
            audio.haptic(20, 90)
        }
        action()
    }

    fun curtainOpened(id: Long) {
        if (hud.curtain?.id == id) hud.curtain = null
    }

    /** Never leave the player stuck behind the gates (e.g. the UI was not composed). */
    private fun curtainWatchdog() {
        val cur = hud.curtain ?: return
        val age = System.nanoTime() - curtainSince
        if (curtainAction != null && age > 2_500_000_000L) curtainClosed(cur.id)
        if (age > 6_000_000_000L) hud.curtain = null
    }

    private fun chapterAccent(level: LevelDef): Long = when (level.chapter) {
        1 -> 0xFFB8DB91
        2 -> 0xFFA8D8F2
        else -> 0xFFFFAD91
    }

    fun openBriefing(level: LevelDef) {
        audio.play("page", 0.7f)
        hud.briefing = level
        hud.overlay = Overlay.BRIEFING
        // Compile the battlefield shader while the player reads, not when the battle starts.
        r3d.surfaceView.post { paintedGround }
    }

    fun perksFor(mode: LevelMode): Map<String, Int> =
        if (mode == LevelMode.DAILY || mode == LevelMode.RACE || mode == LevelMode.WEEKLY) emptyMap() else HashMap(profile.perks)

    /** Solo campaign battles are fought with the player's own cards; everything else has the same gear for everyone. */
    private fun usesCards(mode: LevelMode): Boolean = when (mode) {
        LevelMode.NORMAL, LevelMode.HEROIC, LevelMode.IRON, LevelMode.ENDLESS -> true
        LevelMode.DAILY, LevelMode.WEEKLY, LevelMode.RACE, LevelMode.COOP -> false
    }

    fun startLevel(level: LevelDef, mode: LevelMode) {
        if (!profile.modeUnlocked(level, mode)) {
            toast("Locked", 0xFFFFB0A0)
            return
        }
        withCurtain(level.name, "${level.id} · ${mode.label}", chapterAccent(level)) {
            startBattle(profile.campaignSetup(level, mode))
        }
    }

    fun startDaily() {
        val setup = DailyChallenge.forDay(today())
        withCurtain("Daily Challenge", "${setup.level.id} · ${setup.level.name}", 0xFFFFD34D) { startBattle(setup) }
    }

    /** This week's Gauntlet: same level, rule and seed for everyone, so the Spoils offers match too. */
    fun startWeekly() {
        val week = WeeklyGauntlet.week(today())
        val setup = WeeklyGauntlet.forWeek(week)
        withCurtain("Weekly Gauntlet", "${setup.level.id} · ${setup.level.name}", 0xFFFF9B5A) {
            startBattle(setup, seed = WeeklyGauntlet.seed(week))
        }
    }

    private fun startBattle(setup: BattleSetup, seed: Long = System.nanoTime() and 0xffffff, race: RaceInfo? = null, coop: CoopInfo? = null) {
        if (battle == null && campaign.mp == null) save() // keep the realm safe
        clearVisuals()
        battle = LevelBattle(setup, BaseGame(seed, setup), race, coop)
        hud.coop = coop
        hud.race = race
        buildWorld()
        hud.selected = null
        hud.squadSel = null
        hud.mode = InputMode.Normal
        hud.paused = false
        hud.speed = 1
        hud.toasts.clear()
        hud.summary = null
        hud.callout = null
        killTimes.clear()
        streakShown = 0
        hud.overlay = Overlay.NONE
        hud.screen = Screen.GAME
        tutorialActive = setup.level.id == "1-1" && setup.mode == LevelMode.NORMAL &&
            coop == null && race == null && profile.needsTutorial
        tutorialUsedVolley = false
        tutorialUpgraded = false
        // Opening flight: from the first gate to the Keep.
        val (gx, gy) = game.gates.first()
        cam.startIntro(gx, gy)
        audio.play("horn", 0.6f, minGapMs = 0)
        toast("${setup.level.name} — ${setup.mode.label}", 0xFFFFD34D)
        refreshHud()
    }

    fun openBestiary(enemyId: String = "raider") {
        hud.bestiaryEnemyId = enemyId
        hud.overlay = Overlay.BESTIARY
    }

    fun skipTutorial() {
        if (!tutorialActive && hud.tutorialStep == null) return
        finishTutorial(completed = false)
    }

    fun replayTutorial() {
        profile.tutorialDone = false
        tutorialUsedVolley = false
        tutorialUpgraded = false
        saveProfile()
        startBattle(profile.campaignSetup(Levels.all.first(), LevelMode.NORMAL))
        tutorialActive = true
        refreshHud()
    }

    fun dismissWaveNotice(id: Long) {
        if (hud.waveNotice?.id == id) hud.waveNotice = null
    }

    private fun finishTutorial(completed: Boolean) {
        tutorialActive = false
        hud.tutorialStep = null
        if (!profile.tutorialDone) {
            profile.tutorialDone = true
            saveProfile()
        }
        if (completed) toast("Training complete — defend the Keep!", 0xFF7CFC9A)
    }

    fun skipIntro() {
        battle?.let { if (it.intro > 0f) it.intro = 0.01f }
    }

    fun retryBattle() {
        val b = battle ?: return
        if (b.race != null) return
        if (b.mode == LevelMode.WEEKLY) return startWeekly()
        withCurtain(b.level.name, "Once more · ${b.mode.label}", chapterAccent(b.level)) {
            startBattle(if (usesCards(b.mode)) profile.campaignSetup(b.level, b.mode) else b.setup.copy(perks = perksFor(b.mode)))
        }
    }

    fun nextLevel() {
        val b = battle ?: return
        val next = Levels.next(b.level.id)
        withCurtain("The Campaign", next?.let { "Onward to ${it.name}" } ?: "Victory", chapterAccent(next ?: b.level)) {
            if (next == null || !profile.isUnlocked(next)) return@withCurtain openCampaign()
            pendingCelebration = pendingCelebration?.copy(briefAfter = next.id)
            openCampaign()
            when {
                hud.mapCelebration != null -> Unit // opens the briefing itself once the show is over
                hud.overlay == Overlay.CARDS -> briefAfterCards = next
                else -> openBriefing(next)
            }
        }
    }

    /** Leaves the battle (to the campaign map, or the menu after a Daily/Race, or back to the party). */
    fun leaveBattle() {
        val b = battle ?: return
        if (b.coop == null && b.race == null) {
            val title = if (b.mode == LevelMode.DAILY || b.mode == LevelMode.WEEKLY) "Challenges" else "The Campaign"
            withCurtain(title, Levels.chapters[b.level.chapter - 1].first, chapterAccent(b.level)) { leaveBattleNow(b) }
        } else leaveBattleNow(b)
    }

    private fun leaveBattleNow(b: LevelBattle) {
        if (battle !== b) return
        endBattle()
        when {
            b.coop != null -> {
                if (!b.finished) party?.leaveParty()
                hud.screen = Screen.MENU
                hud.overlay = Overlay.MULTIPLAYER
            }
            b.race != null -> {
                mp?.close()
                mp = null
                hud.screen = Screen.MENU
            }
            b.mode == LevelMode.DAILY || b.mode == LevelMode.WEEKLY -> {
                hud.screen = Screen.MENU
                hud.overlay = Overlay.DAILY
            }
            else -> {
                if (b.level.secret) mapFocus = b.level
                openCampaign()
            }
        }
    }

    private fun endBattle() {
        clearVisuals()
        battle = null
        tutorialActive = false
        hud.tutorialStep = null
        hud.race = null
        hud.coop = null
        hud.summary = null
        buildWorld()
        r3d.camTargetX = 14f
        r3d.camTargetZ = 8.6f
        refreshHud()
    }

    /** The battle is over: record it, update quests and boards, and show the results. */
    private fun finishBattle(won: Boolean) {
        val b = battle ?: return
        if (b.finished) return
        b.finished = true
        val g = b.game
        val score = g.score()
        val unlockedBefore = Levels.all.filter { profile.isUnlocked(it) }.toSet()
        val secretsBefore = com.marian1x.agesofsiege.core.Secrets.all.filter { profile.isUnlocked(it) }.toSet()
        val record = if (b.mode == LevelMode.RACE) null else profile.recordBattle(
            BattleResult(
                b.level.id, b.mode, won, g.stars, score, g.wave, g.stats.kills, g.stats.shatters, g.stats.bossKills,
                g.stats.abilitiesUsed, g.stats.towersBuilt, today(),
            ),
            HashMap(g.stats.killsByTower),
            HashMap(g.stats.masteryPoints),
        )
        saveProfile()
        pendingCelebration = null
        if (won && b.mode == LevelMode.NORMAL && b.coop == null && record != null && !b.level.secret) {
            val opened = Levels.all.firstOrNull { profile.isUnlocked(it) && it !in unlockedBefore }
            if (opened != null || record.newStars > 0) {
                pendingCelebration = MapCelebration(
                    noticeId++, Levels.all.indexOf(b.level), opened?.let { Levels.all.indexOf(it) },
                    stars = profile.stars(b.level.id), newStars = record.newStars,
                    chapterOpened = opened?.chapter?.takeIf { ch -> unlockedBefore.none { it.chapter == ch } },
                    secretOpened = com.marian1x.agesofsiege.core.Secrets.all.firstOrNull { profile.isUnlocked(it) && it !in secretsBefore },
                )
            }
        }
        val board = when (b.mode) {
            LevelMode.DAILY -> DailyChallenge.boardId(today())
            LevelMode.NORMAL, LevelMode.HEROIC, LevelMode.IRON -> if (won) b.level.boardId(b.mode) else null
            LevelMode.ENDLESS -> b.level.boardId(b.mode)
            LevelMode.WEEKLY -> WeeklyGauntlet.boardId(WeeklyGauntlet.week(today()))
            LevelMode.RACE, LevelMode.COOP -> null
        }
        if (board != null) Leaderboards.submit(context, board, playerName(), score, g.stars, g.wave)
        val mvpStruct = g.structures.values
            .filter { it.kind == StructureKind.TOWER && it.kills > 0 }
            .maxByOrNull { it.kills }
        val mvpType = if (mvpStruct == null) g.stats.killsByTower.maxByOrNull { it.value } else null
        val mvpName = mvpStruct?.let { s ->
            val spec = s.specProfile?.name
            if (spec != null) "${s.towerDef.name} ($spec)" else "${s.towerDef.name} Lv.${s.level}"
        } ?: mvpType?.let { Content.tower(it.key).name }
        val mvpKills = mvpStruct?.kills ?: mvpType?.value ?: 0
        hud.summary = BattleSummary(
            b.level.id, b.level.name, b.mode, won, g.stars, g.leaks, b.level.twoStarLeaks, score, g.wave,
            if (g.totalWaves == Int.MAX_VALUE) 0 else g.totalWaves, g.stats.kills, record,
            hasNext = won && b.mode == LevelMode.NORMAL && Levels.next(b.level.id)?.let { profile.isUnlocked(it) } == true,
            board = board,
            race = b.race?.let { raceResult(it) },
            team = b.coop?.team,
            teamNames = b.coop?.names.orEmpty(),
            mvpTowerName = mvpName,
            mvpTowerKills = mvpKills,
            spoils = g.boons.toList(),
            bestStreak = b.bestStreak,
        )
        if (b.race != null) mp?.raceStatus(g, force = true)
        if (won) {
            audio.play("victory", 0.9f, minGapMs = 0)
            audio.hapticPattern(longArrayOf(0, 40, 80, 40, 80, 90), intArrayOf(0, 120, 0, 160, 0, 220))
        } else {
            audio.play("defeat", 0.9f, minGapMs = 0)
            audio.haptic(220, 200)
        }
        record?.achievements?.forEach { toast("🏆 ${it.name} (+${it.glory} Glory)", 0xFFFFD34D) }
        if (!won && record?.achievements?.isNotEmpty() == true) audio.play("achievement", 0.8f, minGapMs = 0)
        hud.mode = InputMode.Normal
        if (!won) fallKeep()
        afterBattleIn = if (won) 0.9f else KEEP_FALL
        afterBattle = { hud.overlay = Overlay.RESULTS }
    }

    fun playerName(): String = profile.name.ifBlank { hud.settings.lordName.takeIf { it != "Lord of the Keep" } ?: "Commander" }

    fun setPlayerName(name: String) {
        profile.name = name.trim().take(18)
        saveProfile()
    }

    fun buyPerk(id: String) {
        val err = profile.buyPerk(id)
        if (err != null) {
            toast(err, 0xFFFFB0A0)
            audio.play("error")
        } else {
            audio.play("upgrade")
            saveProfile()
        }
    }

    fun openArmory() {
        armoryBack = hud.overlay
        hud.overlay = Overlay.ARMORY
    }

    fun closeArmory() {
        hud.overlay = armoryBack
        armoryBack = Overlay.NONE
    }

    fun buyArmoryUpgrade(upgrade: ArmoryUpgrade) {
        if (!profile.buyArmoryUpgrade(upgrade)) return
        campaign.setArmory(profile.armoryBonuses())
        audio.play("upgrade")
        saveProfile()
        hud.evolutionVersion++
        refreshHud()
    }

    fun equipArmorySkin(slot: ArmorySlot, skin: ArmorySkin?) {
        if (!profile.selectSkin(slot, skin)) return
        audio.play("upgrade")
        if (slot != ArmorySlot.TROOPS) {
            structureVisuals.values.forEach(::releaseStructureVisual)
            structureVisuals.clear()
        }
        saveProfile()
    }

    val canOpenKeep: Boolean get() = battle == null && campaign.mp == null && city == null &&
        (hud.screen == Screen.GAME || hud.screen == Screen.WORLD)

    fun openKeep() {
        if (city != null) {
            if (city?.calm == true) hud.overlay = Overlay.CITY_KEEP
            return
        }
        if (battle == null && (hud.screen == Screen.GAME || hud.screen == Screen.WORLD)) hud.overlay = Overlay.EVOLUTION
    }

    fun upgradeKeep() {
        if (!canOpenKeep) return
        when (val result = campaign.upgradeKeep()) {
            is CommandResult.Rejected -> toastLocked(result.reason)
            CommandResult.Ok -> {
                audio.play("upgrade")
                handleEvents(campaign.base.drainEvents())
                hud.evolutionVersion++
                refreshHud()
                save()
            }
        }
    }

    fun resetPerks() {
        profile.resetPerks()
        audio.play("sell")
        saveProfile()
    }

    fun claimQuest(q: com.marian1x.agesofsiege.core.QuestState) {
        val g = profile.claimQuest(q)
        if (g > 0) {
            audio.play("coins", 0.9f)
            audio.play("star", 0.7f)
            toast("+$g Glory", 0xFFFFD34D)
            saveProfile()
        }
    }

    fun openLeaderboard(board: String, title: String) {
        hud.leaderboardId = board
        hud.leaderboardTitle = title
        hud.overlay = Overlay.LEADERBOARD
    }

    // ------------------------------------------------------------ co-op battles (game server on the Pi)

    /** The link to the game server (party of up to 4), or null. */
    var party by mutableStateOf<PartySession?>(null)
        private set

    fun openParty(): PartySession {
        party?.let { if (it.state != PartySession.State.CLOSED && !it.banned) return it }
        return PartySession(this, context, playerName()).also { party = it }
    }

    fun closeParty() {
        party?.close()
        party = null
        letters.clear() // unread ones come again with the next visit
    }

    /** Unread letters from the keeper of the game server, the oldest first. */
    val letters = androidx.compose.runtime.mutableStateListOf<com.marian1x.agesofsiege.core.Notice>()

    internal fun lettersArrived(list: List<com.marian1x.agesofsiege.core.Notice>) {
        val new = list.filter { n -> letters.none { it.id == n.id } }
        if (new.isEmpty()) return
        letters += new
        audio.play("reveal", 0.6f)
    }

    /** Letters wait until nothing else is going on. */
    val canReadLetters: Boolean get() = launch == null && !inMatch && (battle == null || battle?.finished == true) && city?.raid == null && city?.siege == null

    fun letterRead(letter: com.marian1x.agesofsiege.core.Notice) {
        letters.remove(letter)
        party?.letterRead(letter.id)
    }

    internal fun partyMessage(text: String, error: Boolean) = toast(text, if (error) 0xFFFFB0A0 else 0xFF9FD8FF)

    /** This phone's player slot in a co-op battle (0 otherwise). */
    val mySlot: Int get() = battle?.coop?.slot ?: 0

    internal fun beginCoopBattle(session: PartySession, msg: com.marian1x.agesofsiege.core.BattleStart) {
        party = session
        val current = battle?.coop
        if (current != null && current.battleId == msg.battleId) return // rejoining: the turn log follows
        val setup = com.marian1x.agesofsiege.core.Lockstep.setup(msg.levelId, msg.names.size) ?: return
        startBattle(setup, seed = msg.seed, coop = CoopInfo(msg.battleId, msg.seed, msg.yourSlot, msg.names))
        val others = msg.names.filterIndexed { i, _ -> i != msg.yourSlot }
        toast(if (others.isEmpty()) "Co-op battle (solo)" else "Co-op with ${others.joinToString()} – everyone has their own gold!", 0xFF7CFC9A)
    }

    internal fun onCoopTurn(t: com.marian1x.agesofsiege.core.NetMsg.Turn) {
        val co = battle?.coop ?: return
        if (t.turn < co.nextTurn && !co.rebuilding) return
        co.turns.addLast(t)
        co.quiet = 0f
    }

    /** Rebuild the battle by replaying the server's log (rejoin or desync), in the background. */
    internal fun onCoopLog(log: com.marian1x.agesofsiege.core.BattleLog) {
        val b = battle ?: return
        val co = b.coop ?: return
        if (log.battleId != co.battleId || co.rebuilding) return
        co.rebuilding = true
        kotlin.concurrent.thread(name = "coop-replay", isDaemon = true) {
            val g = BaseGame(co.seed, b.setup)
            val byTurn = log.turns.associateBy { it.turn }
            for (t in 0..log.lastTurn) com.marian1x.agesofsiege.core.Lockstep.apply(g, byTurn[t] ?: com.marian1x.agesofsiege.core.NetMsg.Turn(t))
            g.drainEvents()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (battle !== b) return@post
                clearVisuals()
                b.game = g
                b.intro = 0f
                co.nextTurn = log.lastTurn + 1
                co.ticksLeft = 0
                co.acc = 0f
                while (co.turns.isNotEmpty() && co.turns.first().turn < co.nextTurn) co.turns.removeFirst()
                co.rebuilding = false
                refreshHud()
            }
        }
    }

    internal fun onCoopEnd(msg: com.marian1x.agesofsiege.core.BattleEnd) {
        val co = battle?.coop ?: return
        co.team = msg.players
        hud.summary?.let { hud.summary = it.copy(team = msg.players) }
    }

    internal fun onCoopPartyGone() {
        if (battle?.coop != null && battle?.finished == false) toast("You left the party", 0xFFFFB0A0)
    }

    /** Plays the server's turns tick by tick (smooth, interpolated), speeding up a little when behind. */
    private fun stepCoop(b: LevelBattle, co: CoopInfo, dt: Float) {
        if (co.rebuilding) return
        co.quiet += dt
        val behind = co.turns.size
        co.acc += dt * (if (behind > 8) 4f else if (behind > 3) 1.5f else 1f)
        var steps = 0
        while (co.acc >= BaseGame.DT && steps < 90) {
            if (co.ticksLeft == 0) {
                var t = co.turns.removeFirstOrNull()
                while (t != null && t.turn < co.nextTurn) t = co.turns.removeFirstOrNull()
                if (t == null) {
                    co.acc = min(co.acc, BaseGame.DT * 0.99f) // wait for the server
                    return
                }
                if (t.turn > co.nextTurn) {
                    // A turn went missing: ask the server for the log.
                    co.turns.clear()
                    party?.resync()
                    return
                }
                for (c in t.cmds) b.game.execute(c.cmd, c.slot)
                handleEvents(b.game.drainEvents())
                co.current = t.turn
                co.ticksLeft = com.marian1x.agesofsiege.core.Lockstep.TURN_TICKS
            }
            b.game.step()
            handleEvents(b.game.drainEvents())
            co.ticksLeft--
            co.acc -= BaseGame.DT
            steps++
            if (co.ticksLeft == 0) {
                if (co.current % com.marian1x.agesofsiege.core.Lockstep.HASH_EVERY == 0) party?.hash(co.current, b.game.stateHash())
                co.nextTurn = co.current + 1
            }
            if (battle !== b) return
        }
    }

    /** Every player action goes through here: local battles apply it, co-op battles send it to the server. */
    private fun act(cmd: Command): CommandResult {
        if (battle == null) city?.let { return it.act(cmd) }
        val co = battle?.coop ?: return game.execute(cmd)
        val g = game
        val err = when (cmd) {
            is Command.Place -> g.canPlace(cmd.defId, cmd.x, cmd.y, co.slot)
            is Command.Upgrade -> g.structures[cmd.structureId]?.let { s ->
                val cost = g.upgradeCost(s)
                when {
                    s.owner != co.slot -> "That tower belongs to an ally"
                    cost == null -> "Max level"
                    !g.purse(co.slot).canAfford(cost) -> "Not enough gold"
                    else -> null
                }
            }
            is Command.Sell -> g.structures[cmd.structureId]?.let { if (it.owner != co.slot) "That tower belongs to an ally" else null }
            is Command.CastAbility -> if (g.cooldown(cmd.ability, co.slot) > 0f) "${cmd.ability.label} recharging" else null
            else -> null
        }
        if (err != null) return CommandResult.Rejected(err)
        if (party?.command(cmd) != true) return CommandResult.Rejected("Not connected")
        return CommandResult.Ok
    }

    // ------------------------------------------------------------ online city (game server on the Pi)

    fun openCity() {
        if (battle != null || inMatch || city != null) return
        hud.overlay = Overlay.CITY_GATE
        val session = openParty()
        session.leaveParty()
        city = CityPlay(this, context, session)
    }

    /** The server showed the city for the first time on this visit. */
    internal fun enterCity(state: com.marian1x.agesofsiege.core.CityState) {
        save()
        showingCity = true
        clearVisuals()
        campaign = Campaign(state.seed, CampaignSettings(playerName()))
        keepLook = state.keepSkin
        campaign.showCity(state, announce = false)
        buildWorld()
        resetHudForNewGame()
        hud.speed = 1
        r3d.camTargetX = 14f
        r3d.camTargetZ = 8.6f
        audio.play("bong", 0.5f)
        arrive(city?.worldName.orEmpty().ifBlank { "Online City" }, state.era.label, 0xFF000000L or state.era.accentRgb.toLong())
    }

    /** Through the gates into an online world; they stay shut until the server has shown the city. */
    fun visitWorld(w: com.marian1x.agesofsiege.core.WorldInfo) {
        if (city?.canEnter(w) != true || hud.curtain != null) return
        withCurtain(w.name, if (w.myKeep > 0) "Your Keep: level ${w.myKeep}" else "A new city", hold = true) { city?.enter(w) ?: releaseCurtain() }
    }

    fun leaveCity() {
        if (showingCity) withClouds(action = ::leaveCityNow) else leaveCityNow()
    }

    private fun leaveCityNow() {
        city = null
        closeParty()
        hud.overlay = Overlay.NONE
        closeCityView()
    }

    private fun closeCityView() {
        if (!showingCity) return
        showingCity = false
        keepLook = null
        clearVisuals()
        campaign = loadOrNew()
        buildWorld()
        resetHudForNewGame()
        hud.screen = Screen.MENU
    }

    /** The visit ended, but the player is still at the gate and may choose another world. */
    internal fun cityLost() {
        closeCityView()
        hud.overlay = Overlay.CITY_GATE
        arrive("", "", style = CurtainStyle.CLOUDS)
    }

    /** The season of an online world is over: the Ark leaves from the city of the [winner]. */
    internal fun cityFinale(finale: SeasonFinale, winner: com.marian1x.agesofsiege.core.CityState?) {
        if (!showingCity) save()
        showingCity = true
        clearVisuals()
        campaign = Campaign(winner?.seed ?: 1L, CampaignSettings(playerName()))
        keepLook = winner?.keepSkin
        winner?.let { campaign.showFinale(it) }
        campaign.base.drainEvents()
        resetHudForNewGame()
        r3d.camTargetX = 14f
        r3d.camTargetZ = 8.6f
        startLaunch(finale)
    }

    /** The city changed: only what is different moves on screen. */
    internal fun showCity(state: com.marian1x.agesofsiege.core.CityState, announce: Boolean) {
        if (!showingCity || city?.raid != null || city?.siege != null) return
        keepLook = state.keepSkin
        val era = campaign.evolution.era
        val ark = campaign.evolution.arkStage
        campaign.showCity(state, announce)
        cachedPathsKey = ""
        handleEvents(campaign.base.drainEvents())
        // Another age changes the whole land, another stage of the Ark its launch pad.
        if (state.era != era || state.ark != ark) {
            buildWorld()
            celebrateAge(state, newAge = state.era != era)
        }
        refreshHud()
    }

    private fun celebrateAge(state: com.marian1x.agesofsiege.core.CityState, newAge: Boolean) {
        val k = campaign.base.keep
        val x = if (newAge) k.cx else ARK_X
        val z = if (newAge) k.cy else ARK_Z
        val accent = if (newAge) state.era.accentRgb else 0xD946EF
        audio.play("victory", 0.9f, minGapMs = 0)
        fx.burst(x, 1.5f, z, 30, accent, glow = true, speed = 3.2f, up = 3.8f, size = 0.095f, life = 1.3f, glowIntensity = 3.4f)
        fx.shockwave(x, z, 5.2f, accent, life = 0.74f, y = 0.07f)
        if (newAge) cam.triggerEraCelebration(k.cx, k.cy)
        val rgb = 0xFF000000L or accent.toLong()
        hud.callout = if (newAge) Callout(calloutId++, state.era.label.uppercase(), state.era.tagline, rgb, level = 8)
        else Callout(calloutId++, "ARK STAGE ${state.ark} OF 5", EvolutionContent.ARK_STAGES.getOrNull(state.ark - 1)?.name.orEmpty() + " is complete", rgb, level = 8)
    }

    internal fun cityRefused(reason: String) {
        toast(reason, 0xFFFFB0A0)
        audio.play("error", 0.6f)
    }

    internal fun cityRaidOpened(raid: com.marian1x.agesofsiege.core.CityBattle, resumed: Boolean) {
        clearVisuals()
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.buildPreview = null
        hud.paused = false
        hud.overlay = Overlay.NONE
        killTimes.clear()
        streakShown = 0
        acc = 0f
        cachedPathsKey = ""
        if (resumed) toast("The raid starts again from the beginning", 0xFF9FD8FF)
        handleEvents(raid.game.drainEvents())
        refreshHud()
    }

    /** Back to the calm city; [fought] = false if the server's keeper stopped the raid. */
    internal fun cityRaidClosed(state: com.marian1x.agesofsiege.core.CityState, fought: Boolean) {
        clearVisuals()
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.speed = 1
        hud.overlay = Overlay.NONE
        campaign.showCity(state, announce = false)
        campaign.base.drainEvents()
        cachedPathsKey = ""
        if (fought) audio.play(if (state.report?.won == true) "victory" else "defeat", 0.8f, minGapMs = 0)
        else toast("The raid was called off", 0xFF9FD8FF)
        refreshHud()
    }

    /** The attacker stands before another city: the whole scene changes to it. */
    internal fun citySiegeOpened(siege: com.marian1x.agesofsiege.core.CitySiege) {
        travelTo(siege.fort, foe = true)
        val monster = beast
        arrive(if (monster != null) "The ${monster.label}" else "Siege of ${siege.name}", monster?.text ?: siege.fort.era.label, 0xFFFFA18F)
        audio.play("warhorn", 0.8f, minGapMs = 0)
        if (monster != null) audio.play("roar", 0.7f, minGapMs = 0)
    }

    internal fun citySiegeClosed(own: com.marian1x.agesofsiege.core.CityState, result: com.marian1x.agesofsiege.core.SiegeEntry?) {
        travelTo(own)
        arrive("Home again", if (result == null) "" else if (Bosses.isBoss(result.ref)) "You struck the ${result.name}" else if (result.won) "Victory over ${result.name}" else "${result.name} held out")
        if (result != null) audio.play(if (result.won) "victory" else "defeat", 0.8f, minGapMs = 0)
    }

    private fun travelTo(state: com.marian1x.agesofsiege.core.CityState, foe: Boolean = false) {
        clearVisuals()
        foeCity = foe
        keepLook = state.keepSkin
        campaign = Campaign(state.seed, CampaignSettings(playerName()))
        campaign.showCity(state, announce = false)
        campaign.base.drainEvents()
        acc = 0f
        cachedPathsKey = ""
        killTimes.clear()
        streakShown = 0
        buildWorld()
        resetHudForNewGame()
        hud.speed = 1
        r3d.camTargetX = 14f
        r3d.camTargetZ = 8.6f
    }

    private val cityPrefs by lazy { context.getSharedPreferences("city", Context.MODE_PRIVATE) }
    /** The fallen beasts whose spoils this player has seen. */
    internal fun spoilsSeen(worldId: String): Set<String> = cityPrefs.getStringSet("spoils-$worldId", null).orEmpty()
    internal fun markSpoilsSeen(worldId: String, battles: Set<String>) = cityPrefs.edit().putStringSet("spoils-$worldId", battles).apply()
    internal fun assaultsSeen(worldId: String): Long = cityPrefs.getLong("assaults-$worldId", 0L)
    internal fun markAssaultsSeen(worldId: String, ms: Long) = cityPrefs.edit().putLong("assaults-$worldId", ms).apply()

    fun openSieges(chronicle: Boolean = false) {
        val play = city?.takeIf { it.calm } ?: return
        play.chronicle = chronicle
        play.refreshTargets()
        hud.selected = null
        hud.overlay = Overlay.CITY_SIEGES
    }

    /** The whole army leaves for another city, a camp or a ruin. */
    fun sendArmy(ref: String, revenge: Boolean = false) {
        val r = city?.sendArmy(ref, revenge) ?: return
        if (r is CommandResult.Rejected) cityRefused(r.reason) else hud.overlay = Overlay.NONE
    }

    fun recallArmy() {
        val r = city?.recall() ?: return
        if (r is CommandResult.Rejected) cityRefused(r.reason) else audio.play("march", 0.6f)
    }

    internal fun armyLeft(march: com.marian1x.agesofsiege.core.CityMarch) {
        audio.play("march", 0.8f, minGapMs = 0)
        toast("Your army is on its way to ${march.name}", 0xFF7CFC9A)
    }

    internal fun armyArrived(march: com.marian1x.agesofsiege.core.CityMarch) {
        audio.play("warhorn", 0.6f, minGapMs = 0)
        toast("Your army stands before ${march.name} and waits for your order", 0xFFFFD34D)
    }

    internal fun armyHome() {
        audio.play("bong", 0.4f)
        toast("Your army is home again", 0xFF7CFC9A)
    }

    internal fun armyApproaches(army: com.marian1x.agesofsiege.core.Incoming, now: Long) {
        audio.play("warhorn", 0.8f, minGapMs = 0)
        val s = ((army.arriveMs - now) / 1000).coerceAtLeast(0)
        toast("${army.name} marches on your city: ${if (s >= 60) "${s / 60}m ${s % 60}s" else "${s}s"}", 0xFFFF8A7A)
    }

    /** The army has arrived and is led against the walls. */
    fun leadAttack() {
        val goal = city?.city?.march ?: return
        if (hud.curtain != null) return
        withCurtain(if (Bosses.isBoss(goal.ref)) "Into the lair!" else "To the walls!", goal.name, 0xFFFFA18F, hold = true) {
            val r = city?.openSiege()
            if (r !is CommandResult.Ok) releaseCurtain()
            if (r is CommandResult.Rejected) cityRefused(r.reason)
        }
    }

    private var watchFromMap = false
    private var watchSpeed = 1f

    /** Goes to the fight at [ref] as a spectator; "" = the one before this player's own walls. */
    fun watchSiege(ref: String, title: String) {
        val play = city ?: return
        if (hud.curtain != null || !play.calm || play.waiting) return
        watchFromMap = hud.screen == Screen.WORLD
        withCurtain("To the battlefield!", title, 0xFFFFA18F, hold = true) {
            if (city?.askToWatch(ref) != true) releaseCurtain()
        }
    }

    internal fun watchRefused(reason: String) {
        releaseCurtain()
        cityRefused(reason)
    }

    internal fun watchOpened(w: com.marian1x.agesofsiege.core.WatchedSiege, fort: com.marian1x.agesofsiege.core.CityState) {
        travelTo(fort, foe = true)
        watchSpeed = 1f
        arrive("${w.attacker} attacks ${w.name}", beast?.text ?: fort.era.label, 0xFFFFA18F)
    }

    /** Back to where the spectator came from. */
    fun leaveWatch() {
        if (city?.watch == null || hud.curtain != null) return
        hud.overlay = Overlay.NONE
        withCurtain("The way home", city?.worldName.orEmpty()) {
            val own = city?.endWatch() ?: return@withCurtain
            travelTo(own)
            if (watchFromMap && city?.map != null) hud.screen = Screen.WORLD
        }
    }

    internal fun cityStormed(attacker: String) {
        audio.play("warhorn", 0.9f, minGapMs = 0)
        toast("$attacker storms your city!", 0xFFFF8A7A)
    }

    /**
     * The battle that is watched stays about a second behind what is known of it, so it runs smoothly although the
     * news comes in portions; who comes late sees the beginning in a hurry. Returns the speed of this moment.
     */
    private fun watchStep(w: com.marian1x.agesofsiege.core.WatchedSiege, dt: Float): Float {
        if (w.behind > 300) {
            repeat(120) { if (w.behind > 60) w.step() }
            game.drainEvents()
            return 1f
        }
        val wanted = if (w.behind == 0) 0f else (w.behind / 40f).coerceIn(0.4f, 4f)
        watchSpeed += (wanted - watchSpeed) * (dt * 1.5f).coerceAtMost(1f)
        acc += dt * watchSpeed
        while (acc >= BaseGame.DT) {
            if (!w.step()) {
                acc = 0f
                break
            }
            handleEvents(game.drainEvents())
            acc -= BaseGame.DT
        }
        return watchSpeed
    }

    fun marchToSiege(unitId: String, count: Int) {
        val r = city?.march(unitId, count) ?: return
        if (r is CommandResult.Rejected) cityRefused(r.reason) else audio.play("march", 0.6f)
        refreshHud()
    }

    fun aimSmoke() {
        hud.selected = null
        hud.mode = if (hud.mode == InputMode.Smoke) InputMode.Normal else InputMode.Smoke
        audio.play("toggle", 0.5f)
    }

    /** Knights hurry to the siege, for charges of the Keep. */
    fun callKnights() {
        val r = city?.callKnights() ?: return
        if (r is CommandResult.Rejected) return cityRefused(r.reason)
        audio.play("warhorn", 0.9f, minGapMs = 0)
        audio.haptic(45L, 180)
        toast("The knights are here. Send them in!", 0xFFFFD34D)
        refreshHud()
    }

    /** The same and the mending of the walls in a raid. */
    fun useCharm(charm: Charm) {
        val r = city?.act(Command.UseCharm(charm)) ?: return
        if (r is CommandResult.Rejected) cityRefused(r.reason)
        refreshHud()
    }

    fun leaveSiege() {
        hud.overlay = Overlay.NONE
        withCurtain("The way home", "The army returns", hold = true) { city?.endSiege() ?: releaseCurtain() }
    }

    // ------------------------------------------------------------ jewels, artifacts and skins

    /** Carries out an order about items and tells the player if it can't be done. */
    private fun itemOrder(order: CityOrder): Boolean {
        val r = city?.itemOrder(order) ?: return false
        if (r is CommandResult.Rejected) cityRefused(r.reason)
        return r is CommandResult.Ok
    }

    fun pickUp(itemId: Long) {
        val play = city ?: return
        val item = play.items.firstOrNull { it.id == itemId } ?: return
        if (!itemOrder(CityOrder.PickUp(itemId))) return
        val rgb = Jewel.of(item.kind)?.rgb ?: Artifact.of(item.kind)?.rgb ?: 0xFFE07A
        fx.ring(item.x, 0.25f, item.y, 22, rgb, speed = 2.4f)
        fx.burst(item.x, 0.5f, item.y, 26, rgb, glow = true, speed = 1.6f, up = 4.6f, size = 0.07f, life = 0.9f, glowIntensity = 3.2f)
        audio.play("treasure", 0.9f, minGapMs = 0)
        audio.haptic(35L, 160)
        val safe = play.items.firstOrNull { it.id == itemId }?.place == ItemPlace.VAULT
        hud.callout = Callout(
            calloutId++, ItemRules.label(item.kind).uppercase() + "!",
            if (Jewel.of(item.kind) == null) "Artifacts are joined into weapons and skins of the Keep" else if (safe) "It is safe in your vault" else "Your vault is full: raiders could steal it",
            0xFF000000 or rgb.toLong(), level = 7,
        )
    }

    /** Tries a jewel of this [kind], those that could be stolen first. */
    fun useJewel(kind: String, spot: ForgeSpot, x: Int = 0, y: Int = 0) {
        val item = city?.items?.filter { it.kind == kind && (it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT) }
            ?.minByOrNull { it.place != ItemPlace.BAG } ?: return
        if (itemOrder(CityOrder.Forge(item.id, spot, x, y))) audio.play("specialize", 0.7f)
    }

    /** Burns a jewel of this [kind] for [what], those that could be stolen first. */
    fun burnJewel(kind: String, what: Burning) {
        val play = city ?: return
        val now = play.city ?: return
        val jewel = Jewel.of(kind) ?: return
        val item = play.items.filter { it.kind == kind && (it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT) }.minByOrNull { it.place != ItemPlace.BAG } ?: return
        val rgb = jewel.rgb
        when (what) {
            Burning.BLESSED -> {
                if (!itemOrder(CityOrder.Bless(item.id))) return
                hud.overlay = Overlay.NONE
                audio.play("nova", 0.9f, minGapMs = 0)
                audio.haptic(45L, 200)
                celebrateKeep(rgb)
                val spells = BurnRules.blessings(jewel)
                val hours = BurnRules.blessMs(jewel, now.rules) / com.marian1x.agesofsiege.core.CityRules.HOUR_MS
                hud.callout = Callout(
                    calloutId++, (spells.singleOrNull()?.label ?: "All blessings").uppercase(), (spells.singleOrNull()?.text ?: "Everything at once") + " for $hours hours",
                    0xFF000000 or rgb.toLong(), level = 7,
                )
            }
            Burning.CHARGED -> if (itemOrder(CityOrder.Charge(item.id))) audio.play("zap", 0.8f, minGapMs = 0)
            Burning.FUELED -> if (itemOrder(CityOrder.Fuel(item.id))) audio.play("launch", 0.7f, minGapMs = 0)
            Burning.LURED -> if (itemOrder(CityOrder.Lure(item.id))) audio.play("fire", 0.8f, minGapMs = 0)
            Burning.FUSED -> Unit
        }
    }

    /** Three jewels become one [kind]. */
    fun fuseJewels(kind: Jewel) {
        if (itemOrder(CityOrder.Fuse(kind.kind))) audio.play("specialize", 0.7f)
    }

    internal fun cityFused(kind: Jewel) {
        hud.overlay = Overlay.NONE
        audio.play("rank_up", 1f, minGapMs = 0)
        audio.haptic(45L, 200)
        celebrateKeep(kind.rgb)
        hud.callout = Callout(calloutId++, kind.label.uppercase() + "!", "Three jewels have become one", 0xFF000000 or kind.rgb.toLong(), level = 7)
    }

    /** The beast has smelled the burning jewel. */
    internal fun cityLured(jewel: Jewel?) {
        hud.overlay = Overlay.NONE
        audio.play("roar", 1f, minGapMs = 0)
        audio.haptic(90L, 220)
        val beast = jewel?.let { BurnRules.beast(it).label } ?: "great beast"
        hud.callout = Callout(calloutId++, "THE ${beast.uppercase()} COMES!", "It waits in the lair of your province", 0xFFFF9A3C, level = 8)
    }

    private var blessTimer = 0f

    /** Sparks in the colours of the blessings rise around the Keep. */
    private fun blessSparks(dt: Float) {
        val now = city?.city ?: return
        if (now.blessings.isEmpty() || !showingCity || foeCity) return
        blessTimer -= dt
        if (blessTimer > 0f) return
        blessTimer = 0.16f
        val kind = now.blessings.filter { now.blessed(it.kind) }.randomOrNull()?.kind ?: return
        if (fx.freeCount(true) < 70) return
        val turn = Random.nextFloat() * 6.283f
        val k = game.keep
        fx.drift(k.cx + 1.9f * cos(turn), 0.1f, k.cy + 1.7f * sin(turn), kind.rgb, true, 0.03f, 1.1f, 0f, 0.11f, 2.6f, 2.6f)
    }

    fun protectJewel(itemId: Long, on: Boolean) {
        if (itemOrder(CityOrder.Protect(itemId, on))) audio.play(if (on) "close" else "open", 0.6f)
    }

    fun armKeep(work: KeepWork) {
        if (!itemOrder(CityOrder.ArmKeep(work))) return
        audio.play("upgrade")
        celebrateKeep(0xFFD34D)
        hud.callout = Callout(calloutId++, work.label.uppercase(), "Your Keep fights back now", 0xFFFFD34D, level = 5)
        hud.overlay = Overlay.NONE
    }

    fun getSkin(skin: KeepSkin) {
        if (itemOrder(CityOrder.GetSkin(skin.kind))) audio.play("coins", 0.8f)
    }

    /** 0 takes the skin off. */
    fun wearSkin(itemId: Long) {
        if (!itemOrder(CityOrder.WearSkin(itemId))) return
        audio.play("reveal", 0.8f)
        celebrateKeep(KeepSkin.of(keepLook.orEmpty())?.trim ?: Palette.GOLD)
        hud.overlay = Overlay.NONE
    }

    private fun celebrateKeep(color: Int) {
        val k = game.keep
        r3d.camTargetX = k.cx
        r3d.camTargetZ = k.cy
        fx.shockwave(k.cx, k.cy, 3f, color, life = 0.7f)
        fx.burst(k.cx, 1.4f, k.cy, 40, color, glow = true, speed = 2.6f, up = 4.2f, size = 0.08f, life = 1f, glowIntensity = 3f)
    }

    /** The server has decided about a jewel. */
    internal fun cityForged(f: Forged) {
        val s = if (f.spot == ForgeSpot.STRUCTURE) game.structureAt(f.x, f.y) else game.keep
        val x = s?.cx ?: game.keep.cx
        val z = s?.cy ?: game.keep.cy
        val rgb = Jewel.of(f.kind)?.rgb ?: 0xFFFFFF
        if (f.held) {
            fx.shockwave(x, z, 1.8f, rgb, life = 0.6f)
            fx.burst(x, 0.8f, z, 34, rgb, glow = true, speed = 1.9f, up = 5f, size = 0.07f, life = 1f, glowIntensity = 3.4f)
            audio.play("rank_up", 1f, minGapMs = 0)
            audio.haptic(45L, 200)
        } else {
            fx.burst(x, 0.8f, z, 26, MeshBuilder.mix(rgb, 0x5A6070, 0.55f), speed = 2.6f, up = 3f, size = 0.06f, life = 0.8f)
            audio.play("shatter", 1f, minGapMs = 0)
            audio.haptic(80L, 90)
        }
        refreshHud()
    }

    fun openTreasury() {
        if (city?.calm != true) return
        hud.selected = null
        hud.overlay = Overlay.CITY_TREASURY
    }

    fun openMarket() {
        val play = city ?: return
        if (!play.calm) return
        hud.selected = null
        hud.overlay = Overlay.CITY_MARKET
        play.refreshMarket()
    }

    /** Opens the chat where it was left, or at a [room] and a private talk [with] somebody. */
    fun openChat(room: com.marian1x.agesofsiege.core.ChatRoom? = null, with: com.marian1x.agesofsiege.core.ChatName? = null) {
        val play = city ?: return
        if (!play.calm) return
        hud.selected = null
        // A red number leads to what it counts.
        val talk = play.talk
        val unread = com.marian1x.agesofsiege.core.ChatRoom.entries.reversed().firstOrNull { it != com.marian1x.agesofsiege.core.ChatRoom.WORLD && talk.unread(it) > 0 }
        if (room != null) talk.show(room, with) else if (unread != null) talk.show(unread, if (unread == com.marian1x.agesofsiege.core.ChatRoom.PRIVATE) talk.partners().firstOrNull { talk.unread(unread, it.ref) > 0 } else null)
        hud.overlay = Overlay.CITY_CHAT
    }

    /** Words for the allies about the beast that is on the map, ready to be sent. */
    fun callAllies(boss: com.marian1x.agesofsiege.core.MapBoss, province: Int) {
        openChat(com.marian1x.agesofsiege.core.ChatRoom.ALLIANCE)
        city?.talk?.draft = "${boss.kind.label}, level ${boss.level}, in province ${province + 1}: meet me at its lair and let us strike together!"
    }

    fun openAlliance() {
        val play = city ?: return
        if (!play.calm) return
        hud.selected = null
        hud.overlay = Overlay.CITY_ALLIANCE
        play.talk.refreshAlliance()
    }

    /** A beast this player has struck is dead. */
    internal fun beastFell() = audio.play("treasure", 0.9f, minGapMs = 0)

    /** A short word about the chat or the alliance. */
    internal fun talkNews(text: String, color: Long) {
        toast(text, color)
        audio.play("select", 0.5f)
    }

    /** The page that the window of the season opens at. */
    internal var seasonTab = 0

    fun openSeason(tab: Int = 0) {
        val play = city ?: return
        if (!play.calm) return
        seasonTab = tab
        hud.selected = null
        hud.overlay = Overlay.CITY_SEASON
        play.refreshSeason()
    }

    fun beginWork() {
        val r = city?.order(CityOrder.BeginWork) ?: return
        if (r is CommandResult.Rejected) return cityRefused(r.reason)
        audio.play("upgrade", 0.9f)
        audio.haptic(30L, 140)
    }

    /** A prize of the weekly event has arrived. */
    internal fun cityPrize(prize: String, event: com.marian1x.agesofsiege.core.EventKind?) {
        audio.play("treasure", 0.9f, minGapMs = 0)
        audio.haptic(35L, 160)
        val name = com.marian1x.agesofsiege.ui.prizeName(prize)
        if (hud.overlay != Overlay.NONE) return toast("Event prize: $name", 0xFFFFD34D)
        hud.callout = Callout(calloutId++, "EVENT PRIZE!", name + (event?.let { " · ${it.label}" } ?: ""), 0xFFFFD34D, level = 6)
    }

    /** The whole world hears it when somebody lights the last stage. */
    internal fun cityLaunchNear(rival: com.marian1x.agesofsiege.core.RulerLine, now: Long) {
        audio.play("warhorn", 0.8f, minGapMs = 0)
        toast("The Ark of ${rival.name} leaves in ${com.marian1x.agesofsiege.ui.duration(rival.launchMs - now)}!", 0xFFF0ABFC)
    }

    fun marketOrder(order: CityOrder): Boolean {
        val result = city?.marketOrder(order) ?: return false
        if (result is CommandResult.Rejected) {
            toast(result.reason, 0xFFFFB0A0)
            audio.play("error", 0.5f)
            return false
        }
        audio.play("select", 0.6f)
        return true
    }

    /** A new line in the trade book; [own] if the player's own order has just closed the deal. */
    internal fun cityTraded(t: Trade, own: Boolean) {
        val name = ItemRules.label(t.kind)
        val paid = listOfNotNull(if (t.coins > 0) "${t.coins} coins" else null, t.items.joinToString(", ") { ItemRules.label(it) }.ifEmpty { null }).joinToString(" and ")
        if (t.end == TradeEnd.DECLINED) return toast("${t.name} declined your offer for the $name", 0xFFFFB0A0)
        audio.play("treasure", 0.8f, minGapMs = 0)
        audio.haptic(30L, 140)
        val sold = t.end == TradeEnd.SOLD
        // The callout would be hidden behind an open window.
        if (hud.overlay != Overlay.NONE) return toast(if (sold) "Sold: $name to ${t.name} for $paid" else "Yours: $name from ${t.name} for $paid", 0xFFFFD34D)
        hud.callout = Callout(calloutId++, if (sold) "SOLD!" else "IT IS YOURS!", if (sold) "$name to ${t.name} for $paid" else "$name from ${t.name} for $paid", 0xFFFFD34D, level = 4)
    }

    /** Looks at something that lies on the battlefield. */
    fun lookAtFind() {
        val item = city?.finds?.firstOrNull() ?: return
        r3d.camTargetX = item.x
        r3d.camTargetZ = item.y
        audio.play("select", 0.5f)
    }

    private class Drop(val gem: Piece, val beam: Int) {
        var time = Random.nextFloat() * 6f
    }

    private val drops = HashMap<Long, Drop>()
    private val beamMis = HashMap<Int, com.google.android.filament.MaterialInstance>()

    /** Everything that waits to be picked up floats over the battlefield in a beam of light. */
    private fun syncDrops(dt: Float) {
        val lying = if (showingCity && !foeCity && battle == null) city?.finds.orEmpty() else emptyList()
        if (drops.isNotEmpty()) {
            val gone = drops.keys.filter { id -> lying.none { it.id == id } }
            for (id in gone) drops.remove(id)?.let(::releaseDrop)
        }
        for (item in lying) {
            val jewel = Jewel.of(item.kind)
            val rgb = jewel?.rgb ?: Artifact.of(item.kind)?.rgb ?: 0xFFE07A
            val d = drops.getOrPut(item.id) {
                val gem = meshPiece("drop-${item.kind}", neonMi) { if (jewel != null) KeepArt.jewel(this, rgb) else KeepArt.artifact(this, rgb) }
                val light = beamMis.getOrPut(rgb) { r3d.litInstance(rgb, r3d.ghostMaterial, 0.34f) }
                val beam = r3d.createRenderable(mesh("drop-beam") {
                    prism(12, 0.2f, 0.13f, 0.02f, 4.6f, 0xFFFFFF)
                    disc(0.46f, 0.045f, 20, 0xFFFFFF)
                }, light, shadows = false)
                r3d.scene.addEntity(beam)
                Drop(gem, beam)
            }
            d.time += dt
            r3d.setTransform(d.gem.root, item.x, 0.45f + 0.1f * sin(d.time * 2.2f), item.y, yaw = d.time * 1.5f, scale = 1.8f)
            r3d.setTransform(d.beam, item.x, 0f, item.y, yaw = d.time * 0.3f, scale = 1f + 0.06f * sin(d.time * 3f))
            if (Random.nextFloat() < dt * 9f && fx.freeCount(true) > 40) {
                fx.mote(
                    item.x + (Random.nextFloat() - 0.5f) * 0.5f, 0.2f + Random.nextFloat() * 1.6f, item.y + (Random.nextFloat() - 0.5f) * 0.5f,
                    rgb, size = 0.045f, life = 1f, glowIntensity = 3f, rise = 1.1f,
                )
            }
        }
    }

    private fun releaseDrop(d: Drop) {
        release(d.gem)
        r3d.destroyEntity(d.beam)
    }

    /** The find under the finger, if any. */
    private fun findAt(sx: Float, sy: Float): Long? {
        var best = 40f * density
        var found: Long? = null
        for (item in city?.finds.orEmpty()) for (h in floatArrayOf(0.3f, 0.9f, 1.6f)) {
            if (!r3d.worldToScreen(item.x, h, item.y, screenPos)) continue
            val d = hypot(sx - screenPos[0], sy - screenPos[1])
            if (d < best) {
                best = d
                found = item.id
            }
        }
        return found
    }

    fun startCityRaid(hunt: Boolean = false) {
        val r = city?.startRaid(hunt) ?: return
        if (r is CommandResult.Rejected) cityRefused(r.reason) else hud.selected = null
    }

    fun retreatFromRaid() {
        hud.overlay = Overlay.NONE
        city?.endRaid(retreat = true)
    }

    fun upgradeCityKeep() {
        val r = city?.order(com.marian1x.agesofsiege.core.CityOrder.UpgradeKeep) ?: return
        if (r is CommandResult.Rejected) cityRefused(r.reason) else {
            audio.play("upgrade")
            hud.overlay = Overlay.NONE
        }
    }

    // ------------------------------------------------------------ race (same level, two phones)

    private fun raceResult(r: RaceInfo): RaceResult {
        val g = game
        val me = g.outcome
        val them = r.outcome
        val youWon = when {
            me == Outcome.WON && them != Outcome.WON -> true
            me != Outcome.WON && them == Outcome.WON -> false
            g.wave != r.wave -> g.wave > r.wave
            else -> g.score() >= r.score
        }
        val text = when {
            them == null && me == Outcome.LOST -> "Your Keep fell first. ${r.opponent} is still fighting (wave ${r.wave})."
            them == null -> "${r.opponent} is still fighting (wave ${r.wave})…"
            youWon -> "You beat ${r.opponent}! Score ${g.score()} vs ${r.score}"
            else -> "${r.opponent} wins this race. Score ${g.score()} vs ${r.score}"
        }
        return RaceResult(youWon && !(them == null && me == Outcome.LOST), r.opponent, text)
    }

    /** Both phones start the same level with the same seed. */
    internal fun beginRace(session: MpSession, setup: com.marian1x.agesofsiege.core.MatchSetup, slot: Int) {
        if (battle?.race != null && raceMatchId == setup.matchId) {
            // Reconnected to the same race: keep this battle.
            mp = session
            hud.overlay = if (battle?.finished == true) Overlay.RESULTS else Overlay.NONE
            toast("Reconnected!", 0xFF7CFC9A)
            return
        }
        raceMatchId = setup.matchId
        mp = session
        val level = Levels.get(setup.level ?: "") ?: Levels.all.first()
        val other = setup.players.first { it.slot != slot }.name
        startBattle(BattleSetup(level, LevelMode.RACE), seed = setup.seed, race = RaceInfo(other))
        toast("Race on ${level.name}! Kills earn raider squads to send to $other.", 0xFF7CFC9A)
    }

    /** Race: the opponent's latest numbers. */
    internal fun onRaceStatus(msg: com.marian1x.agesofsiege.core.NetMsg.RaceStatus) {
        val r = battle?.race ?: return
        r.wave = msg.wave
        r.keepHp = msg.keepHp
        r.keepMax = msg.keepMax
        r.leaks = msg.leaks
        r.score = msg.score
        if (msg.done) r.outcome = if (msg.won) Outcome.WON else Outcome.LOST
        hud.raceVersion++
        val summary = hud.summary
        if (summary?.race != null && battle?.finished == true) hud.summary = summary.copy(race = raceResult(r))
    }

    /** Race: the opponent sent raiders into this battlefield. */
    internal fun onRaceAttack(msg: com.marian1x.agesofsiege.core.NetMsg.RaceSend) {
        val b = battle ?: return
        val r = b.race ?: return
        if (b.finished) return
        r.received += msg.units
        b.game.launchAssault(msg.id, msg.units, msg.hp, r.opponent, msg.enemyId)
        handleEvents(b.game.drainEvents())
    }

    /** Race: spend a token to send a raider squad to the opponent. */
    fun sendRaceSquad() {
        val b = battle ?: return
        val r = b.race ?: return
        if (r.tokens <= 0) {
            toast("Defeat more raiders to earn a squad", 0xFFFFB0A0)
            return
        }
        val session = mp
        val err = if (session == null) "Not connected" else session.sendRaceSquad(b.game)
        if (err != null) {
            toast(err, 0xFFFFB0A0)
            return
        }
        r.tokens--
        r.sent++
        audio.play("squad", 0.6f)
        toast("Raiders march on ${r.opponent}!", 0xFF7CFC9A)
        hud.raceVersion++
    }
    var mp by mutableStateOf<MpSession?>(null)
        private set

    /** A live multiplayer game: a realm match, a co-op battle, or a Race whose opponent is still connected. */
    val inMatch: Boolean get() = campaign.mp != null || battle?.coop != null ||
        (battle?.race != null && mp != null && mp?.phase != MpSession.Phase.ENDED)
    private var raceMatchId = 0L

    fun hostMatch(
        name: String,
        mode: com.marian1x.agesofsiege.core.MatchMode,
        difficulty: com.marian1x.agesofsiege.core.Difficulty,
        pace: com.marian1x.agesofsiege.core.Pace,
        endpoint: com.marian1x.agesofsiege.net.RelayEndpoint? = null,
        hostKey: String = "",
        raceLevel: String? = null,
    ) {
        mp?.close()
        if (endpoint != null) prefs.relayEndpoint = endpoint.toString()
        mp = MpSession.host(this, context, name.ifBlank { "Host" }, mode, difficulty, pace, endpoint, hostKey, raceLevel = raceLevel)
    }

    fun joinMatch(name: String, host: String, port: Int) {
        mp?.close()
        mp = MpSession.join(this, name.ifBlank { "Guest" }, host.trim(), port)
    }

    fun hostLobbyMatch(
        name: String,
        mode: com.marian1x.agesofsiege.core.MatchMode,
        invite: com.marian1x.agesofsiege.net.RelayInvite,
        ticket: String,
    ) {
        mp?.close()
        mp = MpSession.host(
            this, context, name, mode,
            com.marian1x.agesofsiege.core.Difficulty.NORMAL,
            com.marian1x.agesofsiege.core.Pace.STANDARD,
            endpoint = invite.endpoint, hostKey = ticket, lobbyInvite = invite,
        )
    }

    fun joinOnlineMatch(name: String, invite: com.marian1x.agesofsiege.net.RelayInvite) {
        mp?.close()
        mp = MpSession.joinOnline(this, name.ifBlank { "Guest" }, invite)
    }

    /** Guest: dial the host again after a dropped connection (the base is kept). */
    fun reconnectMatch() {
        mp?.reconnect()
    }

    /** Leaves the lobby without playing. */
    fun cancelMatch() {
        mp?.close()
        mp = null
    }

    internal fun beginServerRealm(party: PartySession, start: com.marian1x.agesofsiege.core.RealmStart) {
        val current = mp
        if (current?.enterServerRealm(party, start) == true) return
        val session = MpSession.serverRealm(this, party, start)
        if (session.enterServerRealm(party, start)) beginMatch(session, start.setup, start.yourSlot)
    }

    /** Players enter the match with a fresh base and a shared realm from [setup]. */
    internal fun beginMatch(session: MpSession, setup: com.marian1x.agesofsiege.core.MatchSetup, slot: Int) {
        if (campaign.mp?.setup?.matchId == setup.matchId) {
            // Reconnected to the same match: keep this phone's base as it is.
            mp = session
            hud.overlay = Overlay.NONE
            toast("Reconnected!", 0xFF7CFC9A)
            return
        }
        if (campaign.mp == null) save() // keep the single-player game safe
        mp = session
        clearVisuals()
        campaign = Campaign(setup.seed, CampaignSettings(session.myName, setup.difficulty, setup.pace)).also { it.setupMultiplayer(setup, slot) }
        buildWorld()
        resetHudForNewGame()
        val other = setup.players.first { it.slot != slot }.name
        val format = setup.realmFormat
        val intro = when {
            format != null -> "Realm ${format.label} · Defend your keep and raid enemy capitals!"
            setup.mode == com.marian1x.agesofsiege.core.MatchMode.VERSUS -> "Match on! Defend your keep and raid $other's capital."
            else -> "Co-op with $other: defeat the rival lord together!"
        }
        toast(intro, 0xFF7CFC9A)
    }

    /** Ends the match for this phone and goes back to the single-player game. */
    fun leaveMatch() {
        if (battle?.race != null) {
            leaveBattle()
            return
        }
        withClouds(action = ::leaveMatchNow)
    }

    private fun leaveMatchNow() {
        mp?.close()
        mp = null
        clearVisuals()
        campaign = loadOrNew()
        buildWorld()
        resetHudForNewGame()
        hud.screen = Screen.MENU
        refreshHud()
    }

    private fun resetHudForNewGame() {
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.paused = false
        hud.reports.clear()
        hud.realmSel = null
        cam.resetRealmRig()
        hud.toasts.clear()
        hud.overlay = Overlay.NONE
        hud.screen = Screen.GAME
        refreshHud()
    }

    internal fun mpToast(text: String, good: Boolean) = toast(text, if (good) 0xFF7CFC9A else 0xFFFFB070)

    internal fun mpReport(text: String, good: Boolean) {
        toast(text, if (good) 0xFF7CFC9A else 0xFFFFB070)
        hud.reports.add(0, text to good)
        if (hud.reports.size > 30) hud.reports.removeAt(hud.reports.size - 1)
    }

    /** Co-op: give resources to the ally. */
    fun sendSupplies(amount: Cost) {
        val err = mp?.sendSupplies(amount)
        if (err != null) toast(err, 0xFFFFB0A0) else toast("Supplies are on their way", 0xFF7CFC9A)
        refreshHud()
    }

    // ------------------------------------------------------------ lifecycle

    fun start() {
        if (running) return
        running = true
        lastNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
        audio.resume()
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        audio.pause()
        save()
        // A battle in progress pauses itself so the player comes back to the pause menu.
        if ((battle?.finished == false && !inMatch || (city?.raid?.over ?: city?.siege?.over) == false && city?.watch == null) && hud.overlay == Overlay.NONE) hud.overlay = Overlay.PAUSE
    }

    fun destroy() {
        stop()
        mp?.close()
        audio.release()
        realm.destroy()
        models.destroy()
        r3d.destroy()
    }

    private val saveFile get() = File(context.filesDir, "base_save.json")

    private fun loadOrNew(): Campaign {
        DiskWriter.flush() // the last window of the game may have closed a moment ago
        try {
            val text = AtomicFile(saveFile).readFully().decodeToString()
            return if (text.contains("\"base\"")) {
                val data = CampaignSave.fromJson(text)
                Campaign(data.seed, data.settings).also { it.loadFrom(data) }
            } else {
                // Save from version 0.1 (base only): keep the base, start a fresh world around it.
                val data = SaveData.fromJson(text)
                Campaign(data.seed, CampaignSettings()).also { it.base.loadFrom(data) }
            }
        } catch (_: FileNotFoundException) {
            // No saved realm yet.
        } catch (t: Throwable) {
            Log.w("AgesOfSiege", "Could not load save, starting fresh", t)
        }
        return Campaign(System.currentTimeMillis() and 0xffffff, CampaignSettings())
    }

    fun save() {
        if (campaign.mp != null || showingCity) return // matches and the online city are not saved over the single-player game
        try {
            DiskWriter.write(saveFile, campaign.toSave().toJson().encodeToByteArray())
        } catch (t: Throwable) {
            Log.w("AgesOfSiege", "Save failed", t)
        }
    }

    /** Starts a brand-new campaign (also used by Restart). */
    fun newGame(settings: CampaignSettings) {
        if (hud.curtain == null) withCurtain("A new realm", "${settings.tempo.label} · ${settings.difficulty.label}") { newGameNow(settings) }
    }

    private fun newGameNow(settings: CampaignSettings) {
        clearVisuals()
        campaign = Campaign(System.currentTimeMillis() and 0xffffff, settings)
        buildWorld()
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.paused = false
        hud.reports.clear()
        hud.realmSel = null
        cam.resetRealmRig()
        hud.toasts.clear()
        hud.overlay = Overlay.NONE
        hud.screen = Screen.GAME
        save()
        refreshHud()
    }

    fun continueGame() {
        val era = campaign.evolution.era
        if (hud.curtain == null) withCurtain("Your realm", era.label, 0xFF000000L or era.accentRgb.toLong(), action = ::continueGameNow)
    }

    private fun continueGameNow() {
        hud.overlay = Overlay.NONE
        hud.screen = Screen.GAME
        if (battle == null) buildWorld()
        refreshHud()
    }

    fun advanceEra() {
        val before = campaign.evolution.era
        when (val r = campaign.advanceEra()) {
            is CommandResult.Ok -> {
                if (campaign.evolution.era == before) return greatWorkDone("Great work ${campaign.evolution.works} of ${campaign.worksPerGoal} finished", before.accentRgb)
                audio.play("victory", 0.9f, minGapMs = 0)
                val k = campaign.base.keep
                val accent = campaign.evolution.era.accentRgb
                fx.burst(k.cx, 1.5f, k.cy, 26, accent, glow = true, speed = 3.0f, up = 3.6f, size = 0.095f, life = 1.2f, glowIntensity = 3.4f)
                fx.ring(k.cx, 0.25f, k.cy, 24, accent, speed = 3.2f, size = 0.07f, life = 0.8f, glowIntensity = 3.2f)
                fx.shockwave(k.cx, k.cy, 5.2f, accent, life = 0.72f, y = 0.07f)
                if (battle == null && !r3d.showingRealm) {
                    buildWorld()
                    cam.triggerEraCelebration(k.cx, k.cy)
                }
                toast("Entered ${campaign.evolution.era.label}!", 0xFF000000L or accent.toLong())
                hud.evolutionVersion++
                save()
                refreshHud()
            }
            is CommandResult.Rejected -> toast(r.reason, 0xFFFF8866)
        }
    }

    /** One part of an age or of an Ark stage is paid (long games). */
    private fun greatWorkDone(text: String, accent: Int) {
        audio.play("upgrade", 0.9f, minGapMs = 0)
        handleEvents(campaign.base.drainEvents())
        toast(text, 0xFF000000L or accent.toLong())
        hud.evolutionVersion++
        save()
        refreshHud()
    }

    fun buildArkStage() {
        val before = campaign.evolution.arkStage
        when (val r = campaign.buildArkStage()) {
            is CommandResult.Ok -> {
                if (campaign.evolution.arkStage == before) return greatWorkDone("Ark part ${campaign.evolution.works} of ${campaign.worksPerGoal} is in place", 0xD946EF)
                audio.play("victory", 0.9f, minGapMs = 0)
                val stage = campaign.evolution.arkStage
                hud.evolutionVersion++
                save()
                if (campaign.evolution.arkLaunched) {
                    startLaunch(soloFinale())
                    refreshHud()
                    return
                }
                if (battle == null && !r3d.showingRealm) buildWorld()
                fx.burst(ARK_X, 2.2f, ARK_Z, 34, 0xD946EF, glow = true, speed = 3.6f, up = 4.5f, size = 0.11f, life = 1.4f, glowIntensity = 3.8f)
                fx.shockwave(ARK_X, ARK_Z, 5.5f, 0xD946EF, life = 0.75f, y = 0.07f)
                toast("Orbital Ark Stage $stage/5 Complete!", 0xFFF0ABFC)
                refreshHud()
            }
            is CommandResult.Rejected -> toast(r.reason, 0xFFFF8866)
        }
    }

    // ------------------------------------------------------------ the end of a season

    /** The chronicle of a single-player realm. A wave counts as a day. */
    private fun soloFinale(): SeasonFinale {
        val base = campaign.base
        val built = base.structures.values.filter { it.kind != StructureKind.KEEP && it.kind != StructureKind.WALL }
        val best = built.filter { it.kind == StructureKind.TOWER }.maxByOrNull { it.kills }
        val days = base.wave.coerceAtLeast(1)
        val you = HeroRecord(
            name = playerName(), raidsWon = days - 1, kills = built.sumOf { it.kills } + base.troops.sumOf { it.kills },
            keepLevel = campaign.evolution.keepLevel, built = built.size, upgraded = built.sumOf { it.level - 1 },
            soldiersTrained = hud.armyTotal, champion = best?.let { EvolutionContent.structureName(Era.CYBERPUNK, it.defId) },
            championKills = best?.kills ?: 0,
        )
        val world = "Galaxy ${roman(campaign.evolution.galaxy)}"
        return SeasonFinale(world, days, 2, SeasonStory.solo(world, days, you, campaign.lords.maxBy { (if (it.vassal) 500 else 0) + 100 * it.defeats + 50 * it.frontier.ark + it.era.index }))
    }

    fun replayLaunch() {
        if (campaign.evolution.arkLaunched && launch == null && battle == null && !showingCity) startLaunch(soloFinale())
    }

    /** Shows the Ark leaving the base that stands here now, followed by the pages of [finale]. */
    private fun startLaunch(finale: SeasonFinale) {
        if (launch != null) return
        hud.overlay = Overlay.NONE
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.buildPreview = null
        hud.screen = Screen.GAME
        cam.syncView(Screen.GAME, null, null)
        syncOverlays(0f, 0f)
        hud.toasts.clear()
        buildWorld()
        viewBeforeLaunch = floatArrayOf(r3d.camTargetX, r3d.camTargetZ, cam.zoomTo ?: r3d.camDistance, r3d.camYawDeg)
        cam.zoomTo = null
        launch = ArkLaunch(finale, r3d, fx, audio, ARK_X, ARK_Z, shake = { r3d.shake = if (prefs.cameraShake) it else 0f })
    }

    fun endLaunch() {
        val show = launch ?: return
        launch = null
        show.release()
        r3d.applyLook(Looks.of(campaign.evolution.era))
        fx.clear()
        viewBeforeLaunch?.let {
            r3d.camTargetX = it[0]
            r3d.camTargetZ = it[1]
            r3d.camDistance = it[2]
            r3d.camYawDeg = it[3]
            cam.applyZoomPitch()
        }
        viewBeforeLaunch = null
        if (city != null) return leaveCity() // the world this show was about is no more
        refreshHud()
    }

    /** One frame of the show: the battle stands still, the city goes on living. */
    private fun launchFrame(show: ArkLaunch, dt: Float) {
        audio.music.intensity = if (show.page < 0) 1f else 0f
        audio.music.danger = if (show.page < 0) 0.4f else 0f
        show.update(dt)
        syncStructures(0f, dt)
        fx.update(dt)
        traffic.update(dt, game.width.toFloat(), game.height.toFloat())
        lighting.update(dt, game, prefs.highQuality) { id -> structureVisuals[id]?.headY }
        frame.intValue++
    }

    fun foundColony(x: Int, y: Int, focus: ColonyFocus): Boolean {
        return when (val r = campaign.foundColony(x, y, focus)) {
            is CommandResult.Ok -> {
                audio.play("victory", 0.75f, minGapMs = 0)
                handleEvents(campaign.base.drainEvents())
                hud.evolutionVersion++
                save()
                refreshHud()
                true
            }
            is CommandResult.Rejected -> {
                toast(r.reason, 0xFFFF8866)
                audio.play("error", 0.55f)
                false
            }
        }
    }

    fun upgradeColony(colonyId: Int): Boolean {
        return when (val r = campaign.upgradeColony(colonyId)) {
            is CommandResult.Ok -> {
                audio.play("upgrade", 0.7f, minGapMs = 0)
                handleEvents(campaign.base.drainEvents())
                hud.evolutionVersion++
                save()
                refreshHud()
                true
            }
            is CommandResult.Rejected -> {
                toast(r.reason, 0xFFFF8866)
                audio.play("error", 0.55f)
                false
            }
        }
    }

    fun embarkNextGalaxy() {
        if (!campaign.evolution.arkLaunched || hud.curtain != null) return
        withCurtain("Galaxy ${roman(campaign.evolution.galaxy + 1)}", "A new world awaits", 0xFFF0ABFC, action = ::embarkNow)
    }

    private fun embarkNow() {
        clearVisuals()
        campaign = campaign.createNextGalaxy()
        buildWorld()
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.paused = false
        hud.reports.clear()
        hud.realmSel = null
        cam.resetRealmRig()
        hud.overlay = Overlay.NONE
        hud.screen = Screen.GAME
        hud.evolutionVersion++
        toast("Arrived in Galaxy ${roman(campaign.evolution.galaxy)}! Permanent +${(campaign.evolution.galaxy - 1) * 10}% income active.", 0xFFFFD859)
        save()
        refreshHud()
    }

    fun toMainMenu() = withClouds {
        save()
        hud.overlay = Overlay.NONE
        hud.screen = Screen.MENU
    }

    fun updateCampaignSettings(s: CampaignSettings) {
        campaign.updateSettings(s)
        hud.settings = campaign.settings
    }

    fun applyPrefs() {
        prefs.save()
        r3d.setQuality(prefs.highQuality)
        audio.applyVolumes()
    }

    // ------------------------------------------------------------ models

    private fun mesh(key: String, build: MeshBuilder.() -> Unit): Mesh =
        meshCache.getOrPut(key) { r3d.upload(MeshBuilder().apply(build)) }

    /** Battles are always fought in the Middle Ages; the base wears the age it has reached. */
    private val shownEra: Era get() = if (battle != null) Era.MEDIEVAL else campaign.evolution.era

    private fun baseModelName(s: Structure): String = when (s.defId) {
        "keep" -> eraVisuals.keepModel(shownEra, s.level)
        "wall" -> eraVisuals.ofAge("wall_block", shownEra)
        else -> eraVisuals.ofAge("${s.defId}_${s.level.coerceIn(1, 3)}", shownEra)
    }

    private fun headModelName(s: Structure): String? = when (s.defId) {
        "archer" -> eraVisuals.troopModel("bowman", shownEra)
        "ballista", "catapult", "repeater" -> eraVisuals.ofAge("${s.defId}_head", shownEra)
        "bombard" -> "bombard_head"
        "dragon" -> "dragon_head"
        else -> null
    }

    private fun modelPiece(name: String, batch: Int, paint: ModelLibrary.Paint? = null): Piece {
        val model = models.acquire(name, batch, foe = foeCity, paint = paint)
        return Piece(model.root, checkNotNull(models.bounds(name)), model)
    }

    private fun meshPiece(
        key: String,
        mi: com.google.android.filament.MaterialInstance = towerMaterial,
        build: MeshBuilder.() -> Unit,
    ): Piece {
        val geometry = mesh(key, build)
        val entity = r3d.createRenderable(geometry, mi)
        r3d.scene.addEntity(entity)
        val bounds = meshBounds.getOrPut(key) {
            val center = geometry.box.center
            val extent = geometry.box.halfExtent
            FloatArray(6) { i ->
                if (i < 3) center[i] - extent[i] else center[i - 3] + extent[i - 3]
            }
        }
        return Piece(entity, bounds)
    }

    private fun release(piece: Piece) {
        val model = piece.model
        if (model != null) models.release(model) else r3d.destroyEntity(piece.root)
    }

    /** Skin of the Keep on screen in the online world. */
    private var keepLook: String? = null
    /** The great beast that stands where others have their Keep. */
    private val beast: BossKind? get() = if (showingCity) BossKind.ofSkin(keepLook) else null
    /** Where the marksmen and guns of the Keep aimed last, and how long ago. */
    private var keepAim = 0f
    private var keepShotAge = 9f

    /** Everything about [s] that jewels, skins and weapons add to its look. */
    private fun lookOf(s: Structure): String = when {
        battle != null -> ""
        s.kind == StructureKind.KEEP -> if (!showingCity || keepLook == null && game.keepArchers + game.keepCannons == 0) "" else "$keepLook-${game.keepArchers}-${game.keepCannons}"
        s.power + s.haste > 0 -> "${s.power}-${s.haste}"
        else -> ""
    }

    private fun extraPiece(s: Structure, look: String): Piece? = when {
        look.isEmpty() || s.kind == StructureKind.KEEP && beast != null -> null
        s.kind == StructureKind.KEEP -> meshPiece("keep-look-$look-${s.level}", neonMi) {
            KeepArt.keep(this, KeepSkin.of(keepLook.orEmpty()), s.level, game.keepArchers, shownEra)
            KeepArt.guns(this, game.keepCannons, s.level)
        }
        else -> meshPiece("jewels-$look-${s.kind}-${s.w}-${s.h}", neonMi) {
            KeepArt.settings(this, s.power, s.haste, s.kind == StructureKind.TOWER, s.w, s.h)
        }
    }?.also { r3d.setTransform(it.root, s.cx, 0f, s.cy) }

    private fun guards(s: Structure): List<Piece> =
        if (s.kind != StructureKind.KEEP || !showingCity || beast != null) emptyList() else List(game.keepArchers) { modelPiece(eraVisuals.troopModel("bowman", shownEra), 6) }

    private fun createStructureVisual(s: Structure): StructureVisual {
        val monster = beast
        if (monster != null && s.kind == StructureKind.KEEP) {
            // Trampled earth, and what is left of its meals.
            val ground = meshPiece("beast-ground", towerMaterial) {
                disc(1.35f, 0.012f, 20, 0x6E5A42)
                disc(1.05f, 0.02f, 16, 0x5E4C38)
                for (i in 0 until 9) push {
                    val a = i * 2.4f
                    translate(sin(a) * (0.85f + 0.06f * (i % 4)), 0.05f, cos(a) * (0.85f + 0.06f * (i % 4)))
                    rotateY(a * 1.7f)
                    box(-0.12f, 0f, -0.022f, 0.12f, 0.04f, 0.022f, 0xF2EAD2)
                }
            }
            r3d.setTransform(ground.root, s.cx, 0f, s.cy)
            val base = Piece(ground.root, floatArrayOf(-1f, 0f, -1f, 1f, 2.4f, 1f))
            val body = modelPiece(monster.model, 1)
            return StructureVisual(base, body, null, 0, s.level, s.specialization, shownEra, 0f, lookOf(s), null, emptyList())
        }
        val baseName = baseModelName(s)
        val look = lookOf(s)
        val worn = if (s.kind == StructureKind.KEEP && look.isNotEmpty()) KeepSkin.of(keepLook.orEmpty()) else null
        val base = modelPiece(baseName, if (worn != null) 1 else if (s.kind == StructureKind.WALL) 24 else 6, worn?.let(KeepArt::paint))
        val head = headModelName(s)?.let { modelPiece(it, 6) }
        val headY = models.headY(baseName)
        val trim = if (s.kind == StructureKind.TOWER && battle != null) profile.towerTier(s.defId) else 0
        val visualEra = shownEra
        val isKeep = s.kind == StructureKind.KEEP
        // Another ruler's city doesn't wear one's own colours.
        val skin = if (foeCity || worn != null) null else when (s.kind) {
            StructureKind.KEEP -> profile.skin(ArmorySlot.KEEP)
            StructureKind.TOWER -> profile.skin(ArmorySlot.TOWERS)
            else -> null
        }
        if (s.kind != StructureKind.TOWER && skin != null && worn == null) base.model?.let { eraVisuals.dress(it, skin) }
        // Co-op: a ring in the builder's colour around every tower and wall.
        val ring = if (battle?.coop != null && (s.kind == StructureKind.TOWER || s.kind == StructureKind.WALL)) CoopInfo.COLORS[s.owner.coerceIn(0, 3)] else null
        val towerTrim = s.kind == StructureKind.TOWER && (s.level >= 4 || s.specialization != null || trim > 0)
        // (The Keeps of the later ages bring their own corner works.)
        val keepTrim = isKeep && visualEra == Era.MEDIEVAL && s.level > 1 && worn == null && (!showingCity || game.keepArchers == 0)
        val detail = if (ring != null || skin != null || towerTrim || keepTrim) {
            val detailMi = if (trim > 0 || (s.level >= 4 && !isKeep)) metalTowerMaterial else towerMaterial
            meshPiece("tower-detail-$baseName-${s.level}-${s.specialization}-$trim-$ring-$visualEra-$skin-$foeCity", detailMi) {
                if (s.kind == StructureKind.TOWER) {
                    if (s.towerDef.trap) TowerArt.trapDetail(this, s.level, s.specialization, trim)
                    else {
                        TowerArt.upgradeDetail(this, s.level, s.specialization)
                        if (trim > 0) BattleArt.gildedTrim(this, trim)
                    }
                }
                if (skin != null) {
                    if (isKeep) ring(0.90f, 1.10f, 0.12f, 24, skin.color)
                    else prism(12, 0.46f, 0.44f, 0.12f, 0.24f, skin.color, skin.color)
                }
                if (keepTrim) {
                    for (x in listOf(-0.88f, 0.88f)) for (z in listOf(-0.88f, 0.88f)) push {
                        translate(x, 0f, z)
                        KeepArt.turret(this, 0.4f + 0.18f * s.level.coerceAtMost(5), 0xB4B2AE, skin?.color ?: if (foeCity) FOE_COLOR else visualEra.accentRgb, 0.19f)
                    }
                }
                if (ring != null) ring(0.46f, 0.53f, 0.035f, 24, ring)
            }
        } else null
        val aura = if (s.defId == "banner") {
            r3d.createRenderable(ringMeshCached, bannerAuraMi, shadows = false).also {
                r3d.setTransform(it, s.cx, 0.03f, s.cy, scale = s.towerRange)
                r3d.scene.addEntity(it)
            }
        } else 0
        r3d.setTransform(base.root, s.cx, 0f, s.cy)
        detail?.let { r3d.setTransform(it.root, s.cx, 0f, s.cy) }
        return StructureVisual(base, head, detail, aura, s.level, s.specialization, visualEra, headY, look, extraPiece(s, look), guards(s))
    }

    private fun releaseStructureVisual(visual: StructureVisual) {
        release(visual.base)
        visual.head?.let(::release)
        visual.detail?.let(::release)
        visual.extra?.let(::release)
        visual.guards.forEach(::release)
        if (visual.aura != 0) r3d.destroyEntity(visual.aura)
    }

    private fun enemyModelName(defId: String, era: Era) = when (defId) {
        "outrider", "brute", "warlord" -> defId
        "wagon" -> "raider"
        "shieldbearer" -> "rival"
        "shaman" -> "shaman"
        "harpy" -> "outrider"
        "ram" -> "brute"
        // The soldiers of another ruler look like one's own.
        "siege_levy" -> if (era == Era.MEDIEVAL) "pikeman" else eraVisuals.troopModel("militia", era)
        "siege_swordsman", "siege_bowman", "siege_knight" -> eraVisuals.troopModel(defId.removePrefix("siege_"), era)
        else -> "raider"
    }

    private fun enemyExtra(defId: String): Piece? = when (defId) {
        "harpy" -> meshPiece("enemy-wings") { BattleArt.wings(this) }
        "ram" -> meshPiece("enemy-ram") { BattleArt.ram(this) }
        "wagon" -> meshPiece("enemy-wagon") { BattleArt.wagon(this) }
        "shieldbearer" -> meshPiece("enemy-shield") { BattleArt.shield(this) }
        "shaman" -> meshPiece("enemy-staff") { BattleArt.staff(this) }
        else -> null
    }

    // ------------------------------------------------------------ static world

    private fun buildWorld() {
        if (battle == null) campaign.setArmory(profile.armoryBonuses())
        val g = game

        val theme = g.level?.theme ?: LevelTheme.MEADOW
        val era = campaign.evolution.era

        // Per-battlefield pieces: gate flags, biome gate entrances, roads, ponds.
        for ((e, m) in levelPieces) {
            r3d.destroyEntity(e)
            m?.let { r3d.destroyMesh(it) }
        }
        levelPieces.clear()
        fun addPiece(b: MeshBuilder, mi: com.google.android.filament.MaterialInstance, shadows: Boolean, y: Float = 0f) {
            if (b.vertexCount == 0) return
            val m = r3d.upload(b)
            val e = r3d.createRenderable(m, mi, shadows)
            r3d.setTransform(e, 0f, y, 0f)
            r3d.scene.addEntity(e)
            levelPieces += e to m
        }
        addPiece(MeshBuilder().apply { TowerArt.gates(this, g.gates, allOpen = g.level != null, width = g.width, height = g.height) }, towerMaterial, true)
        val growth = if (g.level != null) theme else PaintedGround.growth(era)
        val wind = TerrainArt.wind(growth)
        foliageMi.setParameter("wind", wind)
        val density = if (prefs.highQuality) 1f else 0.55f
        val terrainSeed = (g.level?.id?.hashCode() ?: g.seed.toInt()) and 0x7fffffff
        // Hand-painted mainland: organic roads, grass, mud and forest floor in one shader, framed by forest.
        val k0 = g.keep
        val palette = if (g.level != null) PaintedGround.palette(theme) else PaintedGround.palette(era)
        val hasArk = g.level == null && (era == Era.CYBERPUNK || campaign.evolution.arkStage > 0)
        // (The Orbital Ark needs the land next to the base for its launch pad.)
        paintedGround.prepare(
            g.tiles, g.width, g.height, g.gates, k0.x, k0.y, k0.w, k0.h, palette, lakeSeed = if (hasArk) null else terrainSeed,
        )
        val groundEntity = r3d.createRenderable(paintedGround.mesh, paintedGround.instance, shadows = false)
        r3d.scene.addEntity(groundEntity)
        levelPieces += groundEntity to null
        val megacity = g.level == null && era == Era.CYBERPUNK
        // Skyscrapers line the horizon of the last age, clear of streets and of the launch pad.
        val skyline = if (!megacity) null else Skyscrapers.city(g.width, g.height, terrainSeed, density) { x, z, gap ->
            hypot(x - ARK_X, z - ARK_Z) > 4.6f && paintedGround.roadDistance(x, z) > gap
        }
        val scenery = SceneryArt.build(
            growth, g.tiles, g.width, g.height, g.obstacles.map { SceneryArt.Obstacle(it.x, it.y, it.kind, it.variant) }, terrainSeed, density,
            // Nothing grows on the launch pad of the Orbital Ark.
            roadDistance = { x, z ->
                val taken = (hasArk && hypot(x - ARK_X, z - ARK_Z) < 3f) || skyline?.lots?.any { hypot(x - it.x, z - it.z) < it.r + 0.35f } == true
                if (taken) -1f else paintedGround.roadDistance(x, z)
            },
            waterDistance = paintedGround::waterDistance,
            city = megacity,
        )
        if (!megacity) TerrainArt.roadside(scenery.solids, g.width, g.height, g.gates, growth, terrainSeed)
        skyline?.blocks?.forEach { addPiece(it, neonMi, true) }
        traffic.enabled = megacity
        paintedGround.bake(scenery.shades)
        treeMi.setParameter("wind", wind * 0.3f)
        for (m in scenery.near.values) addPiece(m, treeMi, true)
        for (m in scenery.far.values) addPiece(m, treeMi, false)
        addPiece(scenery.solids, r3d.defaultLit, true)
        addPiece(scenery.plants, foliageMi, false)
        dustColor = if (theme == LevelTheme.FROST) 0xF2F6FA else MeshBuilder.mix(palette.roadLight, 0xFFFFFF, 0.2f)
        birds.enabled = theme != LevelTheme.NIGHT && (g.level != null || campaign.evolution.era != Era.CYBERPUNK)
        // Banners flying at the Keep's front corners.
        val k = g.keep
        val bannerSpots = if (beast != null) emptyList() else listOf(k.x - 0.14f to k.y + k.h + 0.14f, k.x + k.w + 0.14f to k.y + k.h + 0.14f)
        addPiece(MeshBuilder().apply { BattleArt.keepBannerPoles(this, bannerSpots) }, towerMaterial, true)
        for ((i, spot) in bannerSpots.withIndex()) {
            val e = r3d.createRenderable(if (foeCity) foeBannerMesh else bannerMesh, clothMi, shadows = true)
            r3d.setTransform(e, spot.first, 0f, spot.second, yaw = if (i == 0) Math.PI.toFloat() else 0f)
            r3d.scene.addEntity(e)
            levelPieces += e to null
        }
        if (theme == LevelTheme.EMBER) {
            addPiece(MeshBuilder().apply { TerrainArt.embers(this, g.tiles, g.width, g.height, g.gates, terrainSeed, density) }, emberMi, false)
        }
        if (theme == LevelTheme.FROST) {
            addPiece(MeshBuilder().apply { TerrainArt.ice(this, g.tiles, g.width, g.height, terrainSeed) }, foliageMi, false)
        }
        if (hasArk) {
            val stage = campaign.evolution.arkStage
            fun addArkPiece(b: MeshBuilder, mi: com.google.android.filament.MaterialInstance, shadows: Boolean) {
                if (b.vertexCount == 0) return
                val m = r3d.upload(b)
                val e = r3d.createRenderable(m, mi, shadows)
                r3d.setTransform(e, ARK_X, 0f, ARK_Z)
                r3d.scene.addEntity(e)
                levelPieces += e to m
            }
            addArkPiece(MeshBuilder().apply { CyberArt.arkPad(this, stage) }, neonMi, true)
            // After the launch only the pad is left.
            if (stage in 2 until EvolutionContent.ARK_STAGES.size) {
                addArkPiece(MeshBuilder().apply { CyberArt.arkClamps(this) }, neonMi, true)
                addArkPiece(MeshBuilder().apply { CyberArt.arkShip(this, stage) }, neonMi, true)
            }
        }
        r3d.applyLook(if (g.level != null) Looks.of(theme) else Looks.of(campaign.evolution.era))
        audio.music.setTheme(theme, isMenu = g.level == null)
        cachedPathsKey = ""

        // Faint build grid as clean elevated flat quads (sits above roads at y=0.042 with zero z-fighting).
        val grid = MeshBuilder().apply {
            val gy = 0.042f
            val hw = 0.014f
            for (x in 0..g.width) {
                quad(
                    com.marian1x.agesofsiege.engine.V3(x - hw, gy, g.height.toFloat()),
                    com.marian1x.agesofsiege.engine.V3(x + hw, gy, g.height.toFloat()),
                    com.marian1x.agesofsiege.engine.V3(x + hw, gy, 0f),
                    com.marian1x.agesofsiege.engine.V3(x - hw, gy, 0f),
                    Palette.WHITE,
                )
            }
            for (y in 0..g.height) {
                quad(
                    com.marian1x.agesofsiege.engine.V3(0f, gy + 0.002f, y + hw),
                    com.marian1x.agesofsiege.engine.V3(g.width.toFloat(), gy + 0.002f, y + hw),
                    com.marian1x.agesofsiege.engine.V3(g.width.toFloat(), gy + 0.002f, y - hw),
                    com.marian1x.agesofsiege.engine.V3(0f, gy + 0.002f, y - hw),
                    Palette.WHITE,
                )
            }
        }
        if (gridEntity != 0) r3d.destroyEntity(gridEntity)
        gridMesh?.let { r3d.destroyMesh(it) }
        val lines = r3d.upload(grid)
        gridMesh = lines
        gridEntity = r3d.createRenderable(lines, gridMi, shadows = false)
        r3d.setTransform(gridEntity, 0f, 0f, 0f)
        gridShown = false
    }

    private var conductTimer = 0f
    private var warlordHere = false

    /** Tells the soundtrack what is going on: quiet building, the last seconds, a battle, a warlord. */
    private fun conductMusic(dt: Float) {
        val music = audio.music
        music.hushed = hud.overlay == Overlay.PAUSE || (hud.paused && battle != null && !inMatch)
        conductTimer -= dt
        if (conductTimer > 0f) return
        conductTimer = 0.2f
        val g = game
        val inBattle = hud.screen == Screen.GAME && hud.curtain == null && battle?.finished != true
        val fighting = inBattle && g.phase == Phase.ACTIVE && g.enemies.isNotEmpty()
        music.intensity = when {
            fighting -> 1f
            inBattle && battle != null && g.countdown < 5f -> 0.4f
            else -> 0f
        }
        val warlord = fighting && g.enemies.any { it.alive && it.def.boss }
        val lastStand = fighting && battle != null && g.keepHp * 4 <= g.keepMaxHp
        music.danger = if (warlord) 1f else if (lastStand) 0.65f else 0f
        if (warlord && !warlordHere) audio.play("warhorn", 0.9f, minGapMs = 0)
        warlordHere = warlord
    }

    /** Lazy grey puffs rising from house roofs. */
    private fun chimneySmoke(dt: Float) {
        smokeTimer -= dt
        if (smokeTimer > 0f) return
        smokeTimer = 0.45f
        if (battle == null && campaign.evolution.era == Era.CYBERPUNK) {
            // Sparks of data rise over the city instead.
            if (fx.freeCount(true) > 70) repeat(2) {
                fx.drift(
                    r3d.camTargetX + Random.nextFloat() * 20f - 10f, 0.2f + Random.nextFloat() * 1.5f, r3d.camTargetZ + Random.nextFloat() * 14f - 7f,
                    if (Random.nextInt(3) == 0) CyberArt.MAGENTA else CyberArt.CYAN, true, 0.05f, 0.45f, 0f, 0.026f, 3f, 2.4f,
                )
            }
            return
        }
        for (s in game.structures.values) {
            if (s.defId != "house" || shownEra == Era.MODERN || Random.nextFloat() > 0.5f) continue
            val top = models.bounds(baseModelName(s))?.get(4) ?: 1f
            fx.burst(s.cx + 0.12f, top - 0.05f, s.cy - 0.1f, 1, 0xC9CDD2, speed = 0.12f, up = 0.35f, size = 0.11f, life = 2.6f, gravity = -0.12f, grow = true)
        }
    }

    /** The scene shows the city of the ruler under attack: its soldiers, roofs and flags are crimson. */
    private var foeCity = false

    private fun clearVisuals() {
        foeCity = false
        ruins.forEach { releaseStructureVisual(it.visual) }
        ruins.clear()
        blasts.clear()
        keepFall = -1f
        afterBattle = null
        villagers.clear()
        structureVisuals.values.forEach(::releaseStructureVisual)
        structureVisuals.clear()
        drops.values.forEach(::releaseDrop)
        drops.clear()
        for (v in enemyVisuals.values) models.release(v.model)
        enemyVisuals.clear()
        for (v in troopVisuals.values) {
            models.release(v.model)
        }
        troopVisuals.clear()
        for (c in corpses) models.release(c.model)
        corpses.clear()
        projectileVisuals.values.forEach(::release)
        projectileVisuals.clear()
        for (i in tarEntities.indices) {
            if (tarShown.getOrNull(i) == true) {
                r3d.scene.remove(tarEntities[i])
                tarShown[i] = false
            }
        }
        volleyMarkers.clear()
        setShown(volleyEntity, false, volleyShown)
        volleyShown = false
        coinFlies.clear()
        enemyExtras.values.forEach(::release)
        enemyExtras.clear()
        arsenalFx.clear()
        selectionModel?.let { models.release(it) }
        selectionModel = null
        selectionFor = -1
        fx.clear()
        marks.clear()
        birds.reset()
        floatingTexts.clear()
        lighting.clear()
        hud.waveNotice = null
    }

    // ------------------------------------------------------------ frame loop

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        val dt = if (lastNanos == 0L) 0f else ((frameTimeNanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = frameTimeNanos

        mp?.tick(dt)
        party?.tick(dt)
        launch?.let {
            launchFrame(it, dt)
            r3d.render(frameTimeNanos)
            return
        }
        val b = battle
        val co = b?.coop
        var timeScale = (if (inMatch) 1 else hud.speed).toFloat()
        if (b != null) {
            if (b.intro > 0f && hud.screen == Screen.GAME && hud.curtain == null) {
                val k = game.keep
                cam.introFlight(b, k.cx, k.cy, dt) { audio.play("bong", 0.5f) }
            }
            if (co != null) {
                // Lockstep battles keep the server's pace: no slow motion or hit-stop.
                b.hitStop = 0f
                b.slowMo = 0f
            } else if (b.hitStop > 0f) {
                b.hitStop -= dt
                timeScale = 0f
            } else if (b.slowMo > 0f) {
                b.slowMo -= dt
                timeScale *= 0.3f
            }
        }
        val watched = city?.watch
        if (watched != null && watched.done && city?.watchOver == false && keepFall !in 0f..KEEP_FALL) city?.watchFinished()
        if (simulating && b != null && co != null) {
            stepCoop(b, co, dt)
        } else if (watched != null) {
            if (simulating) timeScale = watchStep(watched, dt)
        } else if (simulating) {
            acc += dt * timeScale
            var steps = 0
            while (acc >= BaseGame.DT && steps < 12) {
                val raid = city?.raid
                val siege = city?.siege
                if (b != null) b.game.step() else if (raid != null) raid.step() else if (siege != null) siege.step() else campaign.step()
                handleEvents(game.drainEvents())
                acc -= BaseGame.DT
                steps++
                if (battle !== b) break
                if (raid?.over == true) {
                    city?.endRaid()
                    break
                }
                if (siege?.over == true) {
                    if (keepFall < 0f) city?.endSiege() else {
                        // The army watches the Keep come down before it goes home.
                        afterBattleIn = KEEP_FALL
                        afterBattle = { city?.endSiege() }
                    }
                    break
                }
            }
            if (steps == 12) acc = 0f
        }
        if (co != null) {
            val waiting = !co.rebuilding && b.intro <= 0f && !b.finished && co.quiet > 1.5f
            if (waiting != hud.coopWaiting) hud.coopWaiting = waiting
        }
        val alpha = ((co?.acc ?: acc) / BaseGame.DT).coerceIn(0f, 1f)
        // A calm online city has no battle running, but its people and flags still move.
        val living = simulating || (city?.calm == true && hud.screen == Screen.GAME)
        // The last moment of a battle plays on, slowly, before the results.
        val aftermath = afterBattle != null || keepFall in 0f..KEEP_FALL + 1f
        if (afterBattle != null && hud.screen == Screen.GAME) {
            afterBattleIn -= dt
            if (afterBattleIn <= 0f) {
                val then = afterBattle
                afterBattle = null
                then?.invoke()
            }
        }
        val simDt = if (living) dt * timeScale else if (aftermath) dt * 0.35f else 0f
        conductMusic(dt)
        cam.syncView(hud.screen, realmHome, hud.realmSel)
        if (hud.screen == Screen.GAME) {
            weather(dt)
            keepDamage(simDt)
            syncTar()
            siegeSmoke(simDt)
        }
        curtainWatchdog()
        cam.flyHold = hud.curtain != null || hud.overlay == Overlay.CARDS
        cam.update(hud.screen, b, game, dt)

        if (r3d.showingRealm) {
            val play = city
            val land = play?.land
            val map = play?.map
            val drawn = if (hud.screen == Screen.CAMPAIGN) realm.update(mapCampaign, dt, null)
            else if (play == null) realm.update(campaign, dt, hud.realmSel)
            else land != null && map != null && realm.updateOnline(land, map, play.clockMs, dt, hud.realmSel)
            // The clouds stay closed until there is something to see.
            if (!drawn) { realmHold = true; hud.curtainHold = true } else if (realmHold) { realmHold = false; releaseCurtain() }
        } else if (hud.screen == Screen.GAME && battle == null && city == null) realm.prepare(campaign)
        villagers.update(game, if (b != null) 0f else simDt, shownEra)
        chimneySmoke(simDt)
        blessSparks(simDt)
        syncStructures(simDt, dt)
        syncRuins(if (living) simDt else if (aftermath) dt else 0f)
        syncDrops(dt)
        marks.beginShadows()
        for (s in game.structures.values) marks.footprint(s.cx, s.cy, max(s.w, s.h).toFloat())
        syncEnemies(alpha, simDt)
        syncTroops(alpha, simDt)
        marks.endShadows()
        syncCorpses(simDt)
        syncProjectiles(alpha)
        arsenalFx.update(game, simDt, dt)
        syncOverlays(dt, simDt)
        if (battle == null && hud.screen == Screen.GAME && !r3d.showingRealm && campaign.evolution.arkStage in 2..4) {
            arkPulseTimer -= dt
            if (arkPulseTimer <= 0f && fx.freeCount(true) > 50) {
                arkPulseTimer = 0.3f
                val col = if (Random.nextBoolean()) CyberArt.MAGENTA else CyberArt.CYAN
                fx.mote(
                    ARK_X + (Random.nextFloat() - 0.5f) * 2.1f,
                    0.5f + Random.nextFloat() * 3.4f,
                    ARK_Z + (Random.nextFloat() - 0.5f) * 2.1f,
                    col,
                    size = 0.06f,
                    life = 1.1f,
                    glowIntensity = 3.2f,
                    rise = 1.2f,
                )
            }
        }
        val fxDt = when {
            living -> simDt
            aftermath -> dt
            b != null && b.intro > 0f -> dt
            else -> 0f
        }
        fx.update(fxDt)
        marks.update(simDt)
        if (hud.screen == Screen.GAME && !r3d.showingRealm) birds.update(dt, game.width.toFloat(), game.height.toFloat())
        if (!r3d.showingRealm) traffic.update(dt, game.width.toFloat(), game.height.toFloat())
        lighting.update(dt, game, prefs.highQuality) { id -> structureVisuals[id]?.headY }
        updateTexts(simDt)
        updateCoins(dt)
        applyShake(dt)
        r3d.shake = shakeOffset()

        hudTimer += dt
        if (hudTimer > 0.1f) {
            hudTimer = 0f
            city?.update()
            refreshHud()
        }
        r3d.render(frameTimeNanos)
        if (r3d.ready) realm.warmUp()
        frame.intValue++
    }

    /** World height just above a structure's top (for HUD markers). */
    fun markerHeight(s: Structure): Float = structureTop(s) + 0.18f

    /** Snow, ash, embers and fireflies drifting over the battlefield. */
    private fun weather(dt: Float) {
        val theme = game.level?.theme ?: return
        weatherTimer -= dt
        if (weatherTimer > 0f) return
        weatherTimer = when (theme) {
            LevelTheme.FROST -> 0.07f
            LevelTheme.EMBER -> 0.12f
            LevelTheme.NIGHT, LevelTheme.MARSH -> 0.3f
            LevelTheme.AUTUMN -> 0.45f
            LevelTheme.MEADOW -> 0.9f
        }
        val glow = theme == LevelTheme.EMBER || theme == LevelTheme.NIGHT || theme == LevelTheme.MARSH
        if (fx.freeCount(glow) < 60) return
        val x = r3d.camTargetX + Random.nextFloat() * 22f - 11f
        val z = r3d.camTargetZ + Random.nextFloat() * 14f - 7f
        when (theme) {
            LevelTheme.FROST -> fx.drift(x, 6f, z, 0xF4F8FF, false, 0.25f, -0.9f, 0.1f, 0.045f, 6f)
            LevelTheme.EMBER -> fx.drift(x, 0.2f, z, if (Random.nextBoolean()) 0xFF7A2A else 0xFFB347, true, 0.1f, 0.6f, -0.05f, 0.035f, 3.5f, 3f)
            LevelTheme.NIGHT -> fx.drift(x, 0.4f + Random.nextFloat(), z, 0xE8FF7A, true, Random.nextFloat() * 0.3f - 0.15f, 0.06f, Random.nextFloat() * 0.3f - 0.15f, 0.03f, 3f, 4f)
            LevelTheme.MARSH -> fx.drift(x, 0.3f + Random.nextFloat() * 0.6f, z, 0xB8FF9A, true, 0.08f, 0.05f, 0.05f, 0.028f, 3f, 2.6f)
            LevelTheme.AUTUMN -> fx.drift(x, 4f, z, if (Random.nextBoolean()) 0xD9822B else 0xB5452A, false, 0.6f, -0.7f, 0.2f, 0.05f, 6f)
            LevelTheme.MEADOW -> fx.drift(x, 0.5f + Random.nextFloat(), z, 0xFFFFFF, true, 0.25f, 0.05f, 0.1f, 0.022f, 2.5f, 1.6f)
        }
    }

    /** A wounded Keep smokes, a badly wounded one burns. */
    private fun keepDamage(dt: Float) {
        if (dt <= 0f) return
        val g = game
        val f = g.keepHp / g.keepMaxHp.toFloat()
        if (f > 0.66f || beast != null) return
        keepSmokeTimer -= dt
        if (keepSmokeTimer > 0f) return
        keepSmokeTimer = if (f < 0.33f) 0.12f else 0.35f
        val k = g.keep
        val x = k.cx + Random.nextFloat() * 1.2f - 0.6f
        val z = k.cy + Random.nextFloat() * 1.2f - 0.6f
        fx.burst(x, 1.6f, z, 1, 0x4A4A4E, speed = 0.15f, up = 0.6f, size = 0.16f, life = 2.4f, gravity = -0.2f, grow = true)
        if (f < 0.33f) fx.burst(x, 1.2f, z, 2, TowerArt.FIRE, glow = true, speed = 0.4f, up = 1.4f, size = 0.07f, life = 0.5f, gravity = -1f, glowIntensity = 3f)
    }

    /** Spawn a subtle transient point light flash (delegated to [LightingController]). */
    private fun flashLight(
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float,
        life: Float, intensity: Float, falloff: Float,
    ) {
        lighting.flash(x, y, z, r, g, b, life, intensity, falloff, prefs.highQuality)
    }

    private var siegeSmokeTimer = 0f

    /** Thick grey clouds over the towers that the besiegers have blinded. */
    private fun siegeSmoke(dt: Float) {
        val smokes = game.smokes
        if (smokes.isEmpty() || dt <= 0f) return
        siegeSmokeTimer -= dt
        if (siegeSmokeTimer > 0f) return
        siegeSmokeTimer = 0.05f
        for (s in smokes) {
            if (s.timer < 0.8f || fx.freeCount(false) < 60) continue
            val a = Random.nextFloat() * 6.283f
            val d = kotlin.math.sqrt(Random.nextFloat()) * com.marian1x.agesofsiege.core.SiegeRules.SMOKE_RADIUS
            fx.burst(
                s.x + cos(a) * d, 0.3f + Random.nextFloat() * 1.1f, s.y + sin(a) * d, 2, if (Random.nextBoolean()) 0xB9BEC8 else 0x8E949F,
                speed = 0.25f, up = 0.35f, size = 0.34f, life = 1.5f, gravity = -0.12f, grow = true,
            )
        }
    }

    /** Dark sticky discs where Tar Pits were cast (guarded so scene add/remove never spams per frame). */
    private fun syncTar() {
        val pits = game.tarPits
        while (tarEntities.size < pits.size) {
            tarEntities += r3d.createRenderable(tarMesh, tarMi, shadows = false)
            tarShown += false
        }
        for ((i, e) in tarEntities.withIndex()) {
            val p = pits.getOrNull(i)
            val show = p != null
            if (p != null) {
                val fade = (p.timer / 0.5f).coerceIn(0f, 1f)
                r3d.setTransform(e, p.x, 0.035f, p.y, scale = Ability.TAR.radius * (0.6f + 0.4f * fade))
                if (Random.nextFloat() < 0.08f) fx.burst(p.x + Random.nextFloat() - 0.5f, 0.08f, p.y + Random.nextFloat() - 0.5f, 1, 0x3A2A1A, speed = 0.1f, up = 0.6f, size = 0.05f, life = 0.6f)
            }
            setShown(e, show, tarShown[i])
            tarShown[i] = show
        }
    }

    private fun updateCoins(dt: Float) {
        if (coinFlies.isEmpty()) return
        val it = coinFlies.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.t += dt * 1.6f
            if (c.t >= 1f) {
                it.remove()
                hud.goldPulse++
            }
        }
    }

    private fun applyShake(dt: Float) {
        if (shake <= 0f) return
        shake = max(0f, shake - dt * 2.6f)
        shakeClock += dt
    }

    /** Hard at first, gone at once. */
    private fun shakeOffset(): Float =
        if (shake > 0f && prefs.cameraShake) sin(shakeClock * 74f) * shake * (0.08f + 0.14f * min(shake, 1f)) else 0f

    private fun syncTroops(alpha: Float, dt: Float) {
        val era = if (battle == null) campaign.evolution.era else Era.MEDIEVAL
        val skin = if (foeCity) null else profile.skin(ArmorySlot.TROOPS)
        val alive = HashSet<Int>()
        for (t in game.troops) {
            if (!t.alive) continue
            alive += t.id
            // A new age brings new soldiers.
            troopVisuals[t.id]?.takeIf { it.era != era }?.let {
                models.release(it.model)
                troopVisuals.remove(t.id)
            }
            val v = troopVisuals.getOrPut(t.id) {
                TroopVisual(models.acquire(eraVisuals.troopModel(t.def.id, era), 8, foe = foeCity), TROOP_SCALE, era).also { it.yaw = t.heading }
            }
            val look = skin?.name.orEmpty()
            if (v.skinOf != look) {
                v.skinOf = look
                eraVisuals.dress(v.model, skin)
            }
            v.x = t.prevX + (t.x - t.prevX) * alpha
            v.z = t.prevY + (t.y - t.prevY) * alpha
            var dy = t.heading - v.yaw
            while (dy > Math.PI) dy -= (2 * Math.PI).toFloat()
            while (dy < -Math.PI) dy += (2 * Math.PI).toFloat()
            v.yaw += dy * min(1f, dt * 10f)
            v.animTime += dt
            // Guns kick, engines shake, hover pads float.
            val guns = v.vehicle || era != Era.MEDIEVAL && t.def.id == "bowman"
            val kick = if (guns && t.sinceAttack < 0.25f) (1f - t.sinceAttack / 0.25f) else 0f
            val lift = when {
                !v.vehicle -> 0f
                era == Era.CYBERPUNK -> 0.05f + 0.035f * sin(v.animTime * 2.6f)
                t.moving -> 0.012f * kotlin.math.abs(sin(v.animTime * 17f))
                else -> 0f
            }
            val back = kick * (if (v.vehicle) 0.09f else 0.05f)
            // Trained squads stand a little taller.
            r3d.setTransform(
                v.model.root, v.x - sin(v.yaw) * back, lift, v.z - cos(v.yaw) * back, yaw = v.yaw,
                scale = v.scale * (1f + 0.1f * (t.might - 1f)), pitch = if (v.vehicle) -0.07f * kick else 0f,
            )
            marks.shadow(v.x, v.z, if (v.vehicle) 0.5f else 0.3f, friend = !foeCity)
            if (v.vehicle) continue
            when {
                guns && !t.moving -> v.model.animate("idle", v.animTime)
                t.sinceAttack < 0.5f && t.def.id == "bowman" -> v.model.animate("holding-both-shoot", t.sinceAttack, loop = false)
                t.sinceAttack < 0.5f -> v.model.animate("attack-melee-right", t.sinceAttack, loop = false)
                t.moving -> v.model.animate(if (t.def.id == "knight") "sprint" else "walk", v.animTime)
                else -> v.model.animate("idle", v.animTime)
            }
        }
        val it = troopVisuals.entries.iterator()
        while (it.hasNext()) {
            val (id, v) = it.next()
            if (id !in alive) {
                if (id in troopDiedIds) {
                    if (v.vehicle) fx.burst(v.x, 0.4f, v.z, 14, 0x4A4A4E, speed = 0.7f, up = 1.4f, size = 0.2f, life = 1.3f, gravity = -0.1f, grow = true)
                    corpses += Corpse(v.model, v.x, v.z, v.yaw, v.scale)
                } else models.release(v.model)
                troopDiedIds.remove(id)
                it.remove()
            }
        }
    }

    private var beastHurt = 9f
    private var beastYaw = 0f

    /** The great beast breathes, turns to whom it strikes, and staggers when it is hit. */
    private fun poseBeast(kind: BossKind, s: Structure, body: Piece, time: Float, dt: Float) {
        keepShotAge += dt
        beastHurt += dt
        val fallen = game.keepHp <= 0
        var turn = (keepAim - beastYaw) % (2 * PI.toFloat())
        if (turn > PI.toFloat()) turn -= 2 * PI.toFloat()
        if (turn < -PI.toFloat()) turn += 2 * PI.toFloat()
        if (!fallen) beastYaw += turn * min(1f, dt * 5f)
        val strike = if (keepShotAge < 0.6f) sin(keepShotAge / 0.6f * PI.toFloat()) else 0f
        val flinch = if (beastHurt < 0.3f) sin(beastHurt / 0.3f * PI.toFloat()) else 0f
        val lunge = strike * (if (kind == BossKind.DRAGON) 0.3f else 0.12f) - flinch * 0.1f
        r3d.setTransform(
            body.root, s.cx + sin(beastYaw) * lunge, 0f, s.cy + cos(beastYaw) * lunge, yaw = beastYaw,
            pitch = (if (kind == BossKind.DRAGON) 0.16f * strike else 0f) - 0.07f * flinch, scale = kind.size,
        )
        val m = body.model ?: return
        when {
            fallen && kind != BossKind.DRAGON -> m.animate("die", 9f, loop = false)
            keepShotAge < 0.6f && kind != BossKind.DRAGON -> m.animate("attack-melee-right", keepShotAge * 0.8f, loop = false)
            else -> m.animate("idle", time * 0.6f)
        }
    }

    private fun syncStructures(dt: Float, realDt: Float) {
        val g = game
        val wantEra = if (battle != null) Era.MEDIEVAL else campaign.evolution.era
        val it = structureVisuals.entries.iterator()
        while (it.hasNext()) {
            val (id, v) = it.next()
            val s = g.structures[id]
            if (s == null || s.level != v.level || s.specialization != v.specialization || v.era != wantEra || v.look != lookOf(s)) {
                releaseStructureVisual(v)
                it.remove()
            }
        }
        for (s in g.structures.values) {
            val v = structureVisuals.getOrPut(s.id) {
                createStructureVisual(s).also { if (risingIds.remove(s.id)) it.rise = 1f }
            }
            var lift = 1f
            if (v.rise > 0f) {
                v.rise = max(0f, v.rise - realDt * 3.2f)
                val k = 1f - v.rise
                // Ease-out-back: overshoots a little, then settles.
                val c = 1.9f
                lift = (1f + (c + 1f) * (k - 1f) * (k - 1f) * (k - 1f) + c * (k - 1f) * (k - 1f)).coerceAtLeast(0.04f)
                r3d.setTransform(v.base.root, s.cx, 0f, s.cy, sy = lift)
                v.detail?.let { r3d.setTransform(it.root, s.cx, 0f, s.cy, sy = lift) }
                v.extra?.let { r3d.setTransform(it.root, s.cx, 0f, s.cy, sy = lift) }
            }
            if (s.kind == StructureKind.KEEP && keepFall >= 0f) {
                poseFallingKeep(s, v, realDt)
                continue
            }
            if (s.kind == StructureKind.TOWER && s.towerDef.trap && v.rise <= 0f) {
                // Spikes rest half sunk, shoot up when they strike and slide back.
                val out = when {
                    s.sinceShot < 0.07f -> s.sinceShot / 0.07f
                    s.sinceShot < 0.5f -> 1f - (s.sinceShot - 0.07f) / 0.43f
                    else -> 0f
                }
                r3d.setTransform(v.base.root, s.cx, 0f, s.cy, sy = 0.42f + 0.75f * out)
            }
            if (v.aura != 0) {
                v.animTime += realDt
                val pulse = 1f + 0.03f * sin(v.animTime * 2.5f)
                r3d.setTransform(v.aura, s.cx, 0.03f, s.cy, scale = s.towerRange * pulse)
            }
            if (simulating && fx.freeCount(true) > 40) {
                if (s.defId == "brazier" && Random.nextFloat() < realDt * 4.5f) {
                    fx.mote(s.cx + (Random.nextFloat() - 0.5f) * 0.35f, v.headY + 0.1f, s.cy + (Random.nextFloat() - 0.5f) * 0.35f, TowerArt.FIRE, size = 0.045f, life = 0.55f, glowIntensity = 2.8f, rise = 0.7f)
                } else if (s.defId == "frost" && Random.nextFloat() < realDt * 2.5f) {
                    fx.mote(s.cx + (Random.nextFloat() - 0.5f) * 0.4f, v.headY + 0.1f, s.cy + (Random.nextFloat() - 0.5f) * 0.4f, TowerArt.ICE, size = 0.038f, life = 0.65f, glowIntensity = 2.4f, rise = 0.35f)
                } else if (s.defId == "storm" && Random.nextFloat() < realDt * 5f) {
                    fx.mote(s.cx + (Random.nextFloat() - 0.5f) * 0.42f, v.headY + (Random.nextFloat() - 0.5f) * 0.42f, s.cy + (Random.nextFloat() - 0.5f) * 0.42f, 0xC9B4FF, size = 0.032f, life = 0.28f, glowIntensity = 3.6f)
                }
            }
            if (v.guards.isNotEmpty()) {
                v.animTime += dt
                keepShotAge += dt
                v.guards.forEachIndexed { i, guard ->
                    val side = if (i == 0) -1f else 1f
                    val row = if (i < 2) 1f else -1f
                    r3d.setTransform(
                        guard.root, s.cx + side * KeepArt.CORNER, (KeepArt.towerTop(s.level) + 0.06f) * lift, s.cy + row * KeepArt.CORNER,
                        yaw = keepAim, scale = 0.46f,
                    )
                    if (keepShotAge < 0.6f && v.era == Era.MEDIEVAL) guard.model?.animate("holding-both-shoot", keepShotAge, loop = false) else guard.model?.animate("idle", v.animTime + i)
                }
            }
            val head = v.head ?: continue
            v.animTime += dt
            if (s.kind == StructureKind.KEEP) {
                poseBeast(beast ?: continue, s, head, v.animTime, dt)
                continue
            }
            if (v.crew) {
                // Archer on the battlements: shoot animation right after firing, idle otherwise.
                r3d.setTransform(head.root, s.cx, v.headY * lift, s.cy, yaw = s.aim, scale = 0.5f)
                if (s.sinceShot < 0.6f && v.era == Era.MEDIEVAL) head.model?.animate("holding-both-shoot", s.sinceShot, loop = false)
                else head.model?.animate("idle", v.animTime)
            } else if (s.defId == "dragon") {
                // The dragon breathes, looks around and lunges when it spits fire.
                val lunge = if (s.sinceShot < 0.4f) sin(s.sinceShot / 0.4f * Math.PI.toFloat()) else 0f
                val sway = if (s.sinceShot > 1.6f) 0.35f * sin(v.animTime * 0.9f) else 0f
                val breath = 0.03f * sin(v.animTime * 2.1f)
                r3d.setTransform(
                    head.root, s.cx + sin(s.aim) * lunge * 0.12f, (v.headY + breath) * lift, s.cy + cos(s.aim) * lunge * 0.12f,
                    yaw = s.aim + sway, pitch = 0.16f * lunge + breath,
                )
            } else if (s.defId == "bombard") {
                val kick = if (s.sinceShot < 0.45f) (1f - s.sinceShot / 0.45f).let { it * it } else 0f
                r3d.setTransform(
                    head.root, s.cx - sin(s.aim) * kick * 0.16f, v.headY * lift, s.cy - cos(s.aim) * kick * 0.16f,
                    yaw = s.aim, pitch = -0.2f * kick,
                )
            } else {
                val recoil = if (s.sinceShot < 0.18f) (1f - s.sinceShot / 0.18f) else 0f
                val kickPitch = if (s.defId == "catapult") -recoil * 0.45f else 0f
                val back = recoil * 0.06f
                r3d.setTransform(head.root, s.cx - sin(s.aim) * back, v.headY * lift, s.cy - cos(s.aim) * back, yaw = s.aim, pitch = kickPitch)
            }
        }
    }

    /** The Keep of a lost battle, or of a ruler who has just been beaten, comes down (the beasts only lie down). */
    private fun fallKeep() {
        if (keepFall >= 0f || beast != null) return
        keepFall = 0f
        keepBlastAt = 0f
        shake = max(shake, 0.9f)
        audio.play("big_die", 0.9f, minGapMs = 0)
        audio.haptic(260, 230)
    }

    private fun poseFallingKeep(s: Structure, v: StructureVisual, dt: Float) {
        val before = keepFall
        keepFall += dt
        val top = KeepArt.towerTop(s.level)
        val k = (keepFall / (KEEP_FALL * 0.8f)).coerceIn(0f, 1f)
        // Explosions run through it, faster and faster, then it goes down all at once.
        if (keepFall >= keepBlastAt && k < 0.9f) {
            keepBlastAt = keepFall + 0.34f - 0.2f * k
            val x = s.cx + (Random.nextFloat() - 0.5f) * 1.7f
            val z = s.cy + (Random.nextFloat() - 0.5f) * 1.7f + 0.5f
            explode(x, z, 0.85f, y = top * (0.25f + Random.nextFloat() * 0.5f) * (1f - k), scorch = false)
            fx.rubble(x, top * 0.5f * (1f - k), z, 6, Palette.STONE_LIGHT, 2.4f, 2.6f, 0.13f, 4f, spread = 0.6f)
            hear("boom", x, z, 0.7f, rate = 0.85f + Random.nextFloat() * 0.3f, minGapMs = 60)
            shake = max(shake, 0.5f)
        }
        if (before < KEEP_FALL * 0.5f && keepFall >= KEEP_FALL * 0.5f) {
            hear("wall_smash", s.cx, s.cy, 1f, minGapMs = 0)
            fx.dustRing(s.cx, s.cy, 2.1f, dustColor, 20, 0.62f, 2.1f)
            fx.burst(s.cx, 0.5f, s.cy, 16, dustColor, speed = 1.5f, up = 1.9f, size = 0.72f, life = 2.5f, gravity = 0.3f, grow = true)
            fx.rubble(s.cx, 0.8f, s.cy, 30, Palette.STONE_LIGHT, 2.2f, 2.2f, 0.17f, 7f, spread = 1.8f)
            marks.scorch(s.cx, s.cy, 2.1f, seconds = 14f)
            shake = max(shake, 1f)
        }
        val down = k * k * k
        val tremble = (1f - k) * 0.03f * sin(keepFall * 70f)
        val y = -down * (models.bounds(baseModelName(s))?.get(4) ?: (top * 1.6f)) * 1.04f
        val lean = 0.16f * down
        for (p in listOfNotNull(v.base, v.detail, v.extra)) r3d.setTransform(p.root, s.cx + tremble, y, s.cy, pitch = lean)
        for (p in v.guards) r3d.setTransform(p.root, s.cx, -50f, s.cy, scale = 0f)
    }

    private fun syncRuins(dt: Float) {
        val it = ruins.iterator()
        while (it.hasNext()) {
            val r = it.next()
            r.t += dt
            val k = (r.t / 0.75f).coerceIn(0f, 1f)
            val v = r.visual
            for (p in listOfNotNull(v.base, v.detail, v.extra)) {
                r3d.setTransform(p.root, r.x + (1f - k) * 0.03f * sin(r.t * 80f), -k * k * 1.1f, r.z, pitch = r.lean * k * k)
            }
            if (k >= 1f) {
                releaseStructureVisual(v)
                it.remove()
            }
        }
    }

    /** The colors of fire: the last age burns magenta. */
    private val blastColor get() = if (shownEra == Era.CYBERPUNK) 0xE85CFF else 0xFF9A35

    private fun explode(x: Float, z: Float, radius: Float, y: Float = 0f, scorch: Boolean = true, fire: Int = blastColor, earth: Int = Palette.DIRT_DARK) {
        fx.explosion(x, y, z, radius, fire, earth, dustColor)
        if (scorch) {
            blasts += floatArrayOf(x, z, radius)
            marks.scorch(x, z, radius * 0.8f, seconds = 9f)
        }
        val c = fire
        flashLight(x, y + 0.9f, z, (c shr 16 and 0xff) / 255f, (c shr 8 and 0xff) / 255f, (c and 0xff) / 255f, 0.22f, 105_000f, 4.2f + radius)
    }

    /** Fire and smoke at the mouth of a gun (everything that shoots after the age of bows). */
    private fun muzzle(s: Structure, hy: Float, big: Boolean) {
        val dx = sin(s.aim)
        val dz = cos(s.aim)
        val reach = if (big) 0.6f else 0.42f
        val x = s.cx + dx * reach
        val z = s.cy + dz * reach
        val y = hy + if (big) 0.3f else 0.26f
        val tech = shownEra == Era.CYBERPUNK
        val color = if (tech) 0x6FD8FF else 0xFFC24A
        fx.flare(x, y, z, if (big) 0.26f else 0.13f, color, if (big) 0.13f else 0.08f, dx * 1.4f, 0.1f, dz * 1.4f)
        if (big) fx.flare(x + dx * 0.16f, y, z + dz * 0.16f, 0.17f, color, 0.1f, dx * 2.6f, 0.1f, dz * 2.6f)
        if (!tech && fx.freeCount(false) > 35) {
            fx.burst(x, y, z, if (big) 4 else 1, 0xC9C4BE, speed = if (big) 0.7f else 0.25f, up = 0.5f, size = if (big) 0.15f else 0.08f, life = if (big) 0.9f else 0.55f, gravity = -0.25f, grow = true)
        }
        if (big) flashLight(x, y + 0.3f, z, 1f, 0.75f, 0.4f, 0.12f, 60_000f, 4.4f)
    }

    private fun syncEnemies(alpha: Float, dt: Float) {
        val g = game
        val visualEra = if (battle != null) Era.MEDIEVAL else campaign.evolution.era
        val alive = HashSet<Int>()
        for (e in g.enemies) {
            if (!e.alive) continue
            alive += e.id
            val v = enemyVisuals.getOrPut(e.id) {
                EnemyVisual(models.acquire(enemyModelName(e.def.id, visualEra), 12), e.def).also {
                    it.lastHp = e.hp
                    it.yaw = e.heading
                }
            }
            // Era-specific enemy tinting so Gunpowder..Cyberpunk raiders visually evolve alongside the base.
            if (v.tintedEra != visualEra) {
                v.tintedEra = visualEra
                val (tr, tg, tb) = if (e.def.id.startsWith("siege_")) Triple(1f, 1f, 1f) else when (visualEra) {
                    Era.MEDIEVAL -> Triple(1.0f, 1.0f, 1.0f)
                    Era.GUNPOWDER -> Triple(1.12f, 0.90f, 0.76f)
                    Era.INDUSTRIAL -> Triple(0.76f, 0.84f, 0.92f)
                    Era.MODERN -> Triple(0.68f, 0.86f, 0.80f)
                    Era.CYBERPUNK -> if (e.def.flying) Triple(0.75f, 1.2f, 1.4f) else Triple(1.2f, 0.78f, 1.2f)
                }
                v.tr = tr
                v.tg = tg
                v.tb = tb
                models.setTint(v.model, tr, tg, tb)
            }
            val frozen = e.frozenTimer > 0f
            if (frozen != v.frozen) {
                v.frozen = frozen
                v.flashing = false
                if (frozen) models.setTint(v.model, v.tr * 0.55f, v.tg * 1.05f, v.tb * 1.7f) else models.setTint(v.model, v.tr, v.tg, v.tb)
            }
            if (e.hp < v.lastHp - 0.01f) {
                v.pop = 1f
                // A real blow (not a burn tick) flashes the raider white.
                if (!v.flashing && !frozen && e.hp < v.lastHp - max(0.6f, e.maxHp * 0.015f)) {
                    v.flashing = true
                    models.setTint(v.model, v.tr * 2.8f, v.tg * 2.6f, v.tb * 2.4f)
                }
            }
            v.lastHp = e.hp
            if (v.pop > 0f) v.pop = max(0f, v.pop - dt * 7f)
            if (v.flashing && v.pop < 0.5f) {
                v.flashing = false
                models.setTint(v.model, v.tr, v.tg, v.tb)
            }
            v.x = e.prevX + (e.x - e.prevX) * alpha
            v.z = e.prevY + (e.y - e.prevY) * alpha
            // Smoothly turn toward the heading.
            var dy = e.heading - v.yaw
            while (dy > Math.PI) dy -= (2 * Math.PI).toFloat()
            while (dy < -Math.PI) dy += (2 * Math.PI).toFloat()
            v.yaw += dy * min(1f, dt * 10f)
            val scale = enemyVisualScale(e.def) * (1f + v.pop * 0.12f) * (if (e.enraged) 1.12f else 1f)
            if (!frozen) v.animTime += dt * (e.def.speed / 1.3f)
            val lift = if (e.def.flying) 1.05f + 0.12f * sin(v.animTime * 4f) else 0f
            r3d.setTransform(v.model.root, v.x, lift, v.z, yaw = v.yaw, scale = scale)
            if (arsenalFx.freeze(e.id, frozen, v.x, lift, v.z, v.yaw, scale * 1.15f)) {
                fx.burst(v.x, 0.4f + lift, v.z, 10, TowerArt.ICE, glow = true, speed = 2f, up = 1.8f, size = 0.05f, life = 0.45f, glowIntensity = 2.6f)
            }
            // Contact shadow (fliers cast a smaller one far below) and dust kicked up by marching feet.
            val big = e.def.id == "ram" || e.def.id == "wagon"
            marks.shadow(
                v.x + (if (big) sin(v.yaw) * 0.3f else 0f), v.z + (if (big) cos(v.yaw) * 0.3f else 0f),
                if (big) 0.62f else if (e.def.flying) 0.22f * e.def.scale else 0.3f * e.def.scale,
                // (In a siege those who march are one's own.)
                friend = foeCity,
            )
            if (simulating && !frozen && !e.def.flying && !e.engaged && fx.freeCount(false) > 45 && Random.nextFloat() < dt * 2.6f * e.def.speed) {
                fx.burst(v.x, 0.06f, v.z, 1, dustColor, speed = 0.3f, up = 0.45f, size = 0.07f, life = 0.55f, gravity = -0.25f, grow = true)
            }
            val anim = when {
                e.def.flying -> "idle"
                e.def.id == "outrider" -> "sprint"
                e.enraged -> "sprint"
                else -> "walk"
            }
            v.model.animate(anim, v.animTime)
            if (!enemyExtras.containsKey(e.id)) enemyExtra(e.def.id)?.let { enemyExtras[e.id] = it }
            enemyExtras[e.id]?.let { piece ->
                val fwd = if (e.def.id == "ram" || e.def.id == "wagon") 0.62f else 0f
                val px = v.x + sin(v.yaw) * fwd
                val pz = v.z + cos(v.yaw) * fwd
                when (e.def.id) {
                    "harpy" -> r3d.setTransform(piece.root, v.x, lift, v.z, yaw = v.yaw, scale = scale, sy = scale * (1f + 0.4f * sin(v.animTime * 13f)))
                    "ram" -> r3d.setTransform(piece.root, px, 0f, pz, yaw = v.yaw, scale = 0.95f)
                    "wagon" -> r3d.setTransform(piece.root, px, 0.03f * kotlin.math.abs(sin(v.animTime * 9f)), pz, yaw = v.yaw, scale = 1f)
                    else -> r3d.setTransform(piece.root, px, lift, pz, yaw = v.yaw, scale = scale)
                }
            }
            if (e.def.treasure && simulating && fx.freeCount(true) > 40 && Random.nextFloat() < dt * 7f) {
                // Coins glitter on the Treasure Wagon.
                val fx0 = v.x + sin(v.yaw) * 0.62f
                val fz0 = v.z + cos(v.yaw) * 0.62f
                fx.mote(fx0 + (Random.nextFloat() - 0.5f) * 0.3f, 0.62f, fz0 + (Random.nextFloat() - 0.5f) * 0.3f, Palette.GOLD, size = 0.04f, life = 0.5f, glowIntensity = 3f, rise = 0.7f)
            } else if (e.enraged && simulating && Random.nextFloat() < 0.15f) {
                fx.burst(v.x, 1.4f, v.z, 1, 0xFF3A2A, glow = true, speed = 0.5f, up = 1.2f, size = 0.05f, life = 0.5f, gravity = -0.5f, glowIntensity = 3f)
            } else if (e.burnTimer > 0f && simulating && fx.freeCount(true) > 45 && Random.nextFloat() < dt * 6f) {
                fx.mote(v.x + (Random.nextFloat() - 0.5f) * 0.35f, 0.5f, v.z + (Random.nextFloat() - 0.5f) * 0.35f, 0xFF6B24, size = 0.044f, life = 0.4f, glowIntensity = 2.6f, rise = 1.1f)
            } else if (e.brittleTimer > 0f && simulating && fx.freeCount(true) > 50 && Random.nextFloat() < dt * 4.5f) {
                fx.mote(v.x + (Random.nextFloat() - 0.5f) * 0.35f, 0.5f, v.z + (Random.nextFloat() - 0.5f) * 0.35f, 0xD2A8FF, size = 0.04f, life = 0.42f, glowIntensity = 2.4f, rise = 0.65f)
            } else if (e.slowTimer > 0f && simulating && fx.freeCount(true) > 50 && Random.nextFloat() < dt * 4f) {
                fx.mote(v.x + (Random.nextFloat() - 0.5f) * 0.35f, 0.45f, v.z + (Random.nextFloat() - 0.5f) * 0.35f, TowerArt.ICE, size = 0.036f, life = 0.4f, glowIntensity = 2.2f, rise = 0.35f)
            }
        }
        arsenalFx.forgetFrozen(alive)
        val extras = enemyExtras.entries.iterator()
        while (extras.hasNext()) {
            val (id, piece) = extras.next()
            if (id !in alive) {
                release(piece)
                extras.remove()
            }
        }
        val it = enemyVisuals.entries.iterator()
        while (it.hasNext()) {
            val (id, v) = it.next()
            if (id !in alive) {
                if (id in diedIds) {
                    if (v.flashing || v.frozen) models.setTint(v.model, v.tr, v.tg, v.tb)
                    val body = Corpse(v.model, v.x, v.z, v.yaw, enemyVisualScale(v.def))
                    // Whoever stood in an explosion is thrown away from it; the heavy ones less far.
                    if (!v.def.boss) blasts.firstOrNull { kotlin.math.hypot(it[0] - v.x, it[1] - v.z) < it[2] + 0.2f }?.let {
                        val a = atan2(v.x - it[0], v.z - it[1]) + (Random.nextFloat() - 0.5f) * 0.8f
                        val push = (1.1f + Random.nextFloat() * 0.9f) / (0.5f + body.scale)
                        body.vx = sin(a) * push
                        body.vz = cos(a) * push
                        body.vy = 2.6f + Random.nextFloat() * 1.2f
                        body.yaw = a + 3.1416f
                    }
                    corpses += body
                } else {
                    models.setTint(v.model, 1f, 1f, 1f)
                    models.release(v.model)
                }
                diedIds.remove(id)
                it.remove()
            }
        }
        blasts.clear()
    }

    /** Fallen raiders play their death animation, then sink into the ground. */
    private fun syncCorpses(dt: Float) {
        val it = corpses.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.t += dt
            val die = c.model.duration("die").coerceAtLeast(0.5f)
            val sink = ((c.t - die - 0.4f) / 0.6f).coerceIn(0f, 1f)
            var tumble = 0f
            if (c.vy != 0f) {
                c.vy -= 10.5f * dt
                c.x += c.vx * dt; c.z += c.vz * dt; c.y += c.vy * dt
                if (c.y <= 0f) {
                    c.y = 0f
                    c.vy = 0f
                    fx.burst(c.x, 0.06f, c.z, 4, dustColor, speed = 0.9f, up = 0.5f, size = 0.1f, life = 0.5f, grow = true)
                }
                tumble = -c.y * 0.7f
            }
            r3d.setTransform(c.model.root, c.x, c.y - sink * 0.6f * c.scale, c.z, yaw = c.yaw, scale = c.scale, pitch = tumble)
            c.model.animate("die", c.t, loop = false)
            if (sink >= 1f) {
                models.setTint(c.model, 1f, 1f, 1f)
                models.release(c.model)
                it.remove()
            }
        }
    }

    private fun projectileHeights(visual: String): Pair<Float, Float> = when (visual) {
        "archer" -> 0.0f to 0.3f
        "ballista" -> 0.0f to 0.3f
        else -> 0.0f to 0.1f
    }

    private fun syncProjectiles(alpha: Float) {
        val g = game
        val visualEra = if (battle != null) Era.MEDIEVAL else campaign.evolution.era
        val alive = HashSet<Int>()
        for (p in g.projectiles) {
            if (!p.alive) continue
            alive += p.id
            val m = projectileVisuals.getOrPut(p.id) {
                if (visualEra == Era.MEDIEVAL) {
                    when (p.visual) {
                        "frost", "brazier" -> meshPiece("shot-${p.visual}") { TowerArt.shot(this, p.visual) }
                        "dragon" -> meshPiece("shot-dragon", arkGlowMi) { TowerArt.dragonFire(this) }
                        "bombard" -> modelPiece("cannonball", 8)
                        "catapult" -> modelPiece("boulder", 16)
                        else -> modelPiece("arrow", 16)
                    }
                } else {
                    val mat = when {
                        visualEra == Era.CYBERPUNK -> arkGlowMi
                        p.visual == "frost" -> crystalTowerMaterial
                        else -> metalTowerMaterial
                    }
                    meshPiece("shot-${visualEra.name}-${p.visual}", mat) { TowerArt.eraShot(this, visualEra, p.visual) }
                }
            }
            val x = p.prevX + (p.x - p.prevX) * alpha
            val z = p.prevY + (p.y - p.prevY) * alpha
            val (_, h1) = projectileHeights(p.visual)
            val owner = g.structures[p.ownerId]
            val h0 = if (p.ownerId == BaseGame.KEEP_CREW && beast != null) 2.1f else if (p.ownerId == BaseGame.KEEP_CREW) KeepArt.towerTop(g.keep.level) * (if (p.visual == "archer") 1.2f else 0.75f) else owner?.let { structureVisuals[it.id]?.headY?.plus(0.25f) } ?: 0.5f
            val arc = when {
                visualEra == Era.CYBERPUNK && p.visual != "catapult" -> 0.08f
                p.visual == "catapult" -> if (visualEra == Era.MODERN) 1.7f else 2.4f
                p.visual == "brazier" -> 0.65f
                p.visual == "bombard" -> 0.9f
                p.visual == "dragon" -> 0.3f
                p.visual == "archer" || p.visual == "frost" -> if (visualEra.index >= Era.INDUSTRIAL.index) 0.18f else 0.5f
                else -> 0.15f
            }
            val t = p.progress.coerceIn(0f, 1f)
            val y = h0 + (h1 - h0) * t + arc * 4f * t * (1f - t)
            val slope = ((h1 - h0) + arc * 4f * (1f - 2f * t)) / max(0.5f, p.totalDist)
            val yaw = atan2(p.tx - p.x, p.ty - p.y) + ARROW_YAW_OFFSET
            val scale = when {
                visualEra != Era.MEDIEVAL && p.visual == "ballista" -> 1.25f
                p.visual == "ballista" -> 1.6f
                p.visual == "repeater" -> 1.18f
                else -> 1f
            }
            r3d.setTransform(m.root, x, y, z, yaw = yaw, pitch = -atan2(slope, 1f), scale = scale)
            // Era-specific projectile trails.
            if (simulating && Random.nextFloat() < (if (visualEra == Era.CYBERPUNK) 0.65f else 0.42f) && fx.freeCount(true) > 40) {
                when (visualEra) {
                    Era.MEDIEVAL -> when (p.visual) {
                        "frost" -> fx.mote(x, y, z, TowerArt.ICE, size = 0.045f, life = 0.3f, glowIntensity = 2.4f)
                        "brazier" -> fx.mote(x, y, z, TowerArt.FIRE, size = 0.05f, life = 0.3f, glowIntensity = 3f, rise = 0.4f)
                        "dragon" -> repeat(2) {
                            fx.mote(
                                x + (Random.nextFloat() - 0.5f) * 0.16f, y + (Random.nextFloat() - 0.5f) * 0.16f, z + (Random.nextFloat() - 0.5f) * 0.16f,
                                if (it == 0) TowerArt.FIRE else 0xFFD34D, size = 0.085f, life = 0.36f, glowIntensity = 3.6f, rise = 0.5f,
                            )
                        }
                        "bombard" -> fx.mote(x, y, z, 0x8A8480, size = 0.06f, life = 0.4f, glowIntensity = 1f, rise = 0.2f)
                        "catapult" -> fx.mote(x, y, z, 0xB8A080, size = 0.05f, life = 0.35f, glowIntensity = 1.1f)
                        "ballista", "repeater" -> fx.mote(x, y, z, 0xDDE6FF, size = 0.025f, life = 0.18f)
                        else -> fx.mote(x, y, z, 0xFFF0C8, size = 0.02f, life = 0.15f, glowIntensity = 1.5f)
                    }
                    Era.GUNPOWDER -> when (p.visual) {
                        "frost" -> fx.mote(x, y, z, TowerArt.ICE, size = 0.045f, life = 0.3f, glowIntensity = 2.4f)
                        "brazier" -> fx.mote(x, y, z, TowerArt.FIRE, size = 0.055f, life = 0.32f, glowIntensity = 3f, rise = 0.5f)
                        else -> fx.mote(x, y, z, 0xD8D4CC, size = if (p.visual == "catapult") 0.065f else 0.035f, life = 0.38f, glowIntensity = 1.2f, rise = 0.3f)
                    }
                    Era.INDUSTRIAL -> when (p.visual) {
                        "frost" -> fx.mote(x, y, z, TowerArt.ICE, size = 0.045f, life = 0.3f, glowIntensity = 2.4f)
                        "brazier" -> fx.mote(x, y, z, 0xFF7B29, size = 0.05f, life = 0.3f, glowIntensity = 3.2f, rise = 0.4f)
                        "catapult", "ballista" -> fx.mote(x, y, z, 0xFFB866, size = 0.05f, life = 0.32f, glowIntensity = 2.2f, rise = 0.2f)
                        else -> fx.mote(x, y, z, 0xFFE69C, size = 0.028f, life = 0.18f, glowIntensity = 2.2f)
                    }
                    Era.MODERN -> when (p.visual) {
                        "frost" -> fx.mote(x, y, z, 0x4FD1C5, size = 0.045f, life = 0.28f, glowIntensity = 2.6f)
                        "catapult", "ballista" -> fx.mote(x, y, z, 0xE8F1F8, size = 0.06f, life = 0.42f, glowIntensity = 1.9f, rise = 0.25f)
                        "brazier" -> fx.mote(x, y, z, 0xFF8C42, size = 0.05f, life = 0.32f, glowIntensity = 3.1f, rise = 0.35f)
                        else -> fx.mote(x, y, z, 0x4FD1C5, size = 0.03f, life = 0.2f, glowIntensity = 2.5f)
                    }
                    Era.CYBERPUNK -> when (p.visual) {
                        "catapult" -> fx.mote(x, y, z, 0xD946EF, size = 0.065f, life = 0.35f, glowIntensity = 3.5f)
                        "brazier" -> fx.mote(x, y, z, 0xFF4D94, size = 0.055f, life = 0.32f, glowIntensity = 3.4f, rise = 0.25f)
                        "frost" -> fx.mote(x, y, z, 0x38BDF8, size = 0.05f, life = 0.3f, glowIntensity = 3.2f)
                        else -> fx.mote(x, y, z, if (p.visual == "ballista") 0xF0ABFC else 0x38BDF8, size = 0.038f, life = 0.22f, glowIntensity = 3.4f)
                    }
                }
            }
        }
        val it = projectileVisuals.entries.iterator()
        while (it.hasNext()) {
            val (id, m) = it.next()
            if (id !in alive) {
                release(m)
                it.remove()
            }
        }
    }

    private fun syncOverlays(dt: Float, simDt: Float) {
        // Range ring + next-level preview ring + selection brackets for the selected structure.
        val sel = hud.selected?.let { game.structures[it.id] }
        val squad = if (sel == null) hud.squadSel?.let { game.squadOf(it, mySlot) } else null
        val showRing = squad != null || (sel != null && sel.kind == StructureKind.TOWER)
        if (squad != null) {
            r3d.setTransform(ringEntity, squad.x, 0f, squad.y, scale = Content.SQUAD_AGGRO_RANGE)
        } else if (showRing && sel != null) {
            r3d.setTransform(ringEntity, sel.cx, 0f, sel.cy, scale = sel.towerRange)
        }
        setShown(ringEntity, showRing, ringShown).also { ringShown = showRing }
        val nextR = if (showRing) hud.selected?.nextRange else null
        val showNextRing = sel != null && nextR != null && nextR > sel.towerRange + 0.01f
        if (showNextRing && sel != null && nextR != null) {
            r3d.setTransform(nextRingEntity, sel.cx, 0.01f, sel.cy, scale = nextR)
        }
        setShown(nextRingEntity, showNextRing, nextRingShown).also { nextRingShown = showNextRing }
        if (sel?.id != selectionFor) {
            selectionModel?.let { models.release(it) }
            selectionModel = null
            selectionFor = sel?.id ?: -1
            if (sel != null) {
                selectionModel = models.acquire("selection", 1).also {
                    r3d.setTransform(it.root, sel.cx, 0.060f, sel.cy, scale = sel.w * 1.04f)
                }
                structureVisuals[sel.id]?.pop = 1f
            }
        }
        for ((id, v) in structureVisuals) {
            if (v.pop <= 0f) continue
            val s = game.structures[id] ?: continue
            v.pop = max(0f, v.pop - dt * 3.5f)
            val k = sin(v.pop * Math.PI.toFloat())
            val scale = 1f + 0.06f * k
            val heightScale = 1f + 0.12f * k
            r3d.setTransform(v.base.root, s.cx, 0f, s.cy, scale = scale, sy = heightScale)
            v.detail?.let { r3d.setTransform(it.root, s.cx, 0f, s.cy, scale = scale, sy = heightScale) }
        }

        val building = hud.mode is InputMode.Build
        setShown(gridEntity, building, gridShown).also { gridShown = building }
        val preview = if (building) hud.buildPreview else null
        if (preview != null) {
            r3d.setTransform(ghostEntity, preview.tx + 0.5f, 0f, preview.ty + 0.5f)
            r3d.setTint(ghostMi, if (preview.valid) 0x55FF77 else 0xFF4444, 0.52f)
            setShown(ghostEntity, true, ghostShown).also { ghostShown = true }
            val showBuildRing = preview.range > 0.1f
            if (showBuildRing) {
                r3d.setTint(buildRangeMi, if (preview.valid) 0x6FE08A else 0xFF5544, 0.55f)
                r3d.setTransform(buildRangeEntity, preview.tx + 0.5f, 0.02f, preview.ty + 0.5f, scale = preview.range)
            }
            setShown(buildRangeEntity, showBuildRing, buildRangeShown).also { buildRangeShown = showBuildRing }
        } else {
            setShown(buildRangeEntity, false, buildRangeShown).also { buildRangeShown = false }
            if (ghostTimer > 0f) ghostTimer -= dt
            val ghost = ghostTimer > 0f
            setShown(ghostEntity, ghost, ghostShown).also { ghostShown = ghost }
        }

        // Volley impact markers (cleanly guarded with volleyShown so scene add/remove never spams per frame).
        for (i in volleyMarkers.indices.reversed()) {
            val m = volleyMarkers[i]
            val rem = m.second - simDt
            if (rem <= 0f) volleyMarkers.removeAt(i) else volleyMarkers[i] = m.first to rem
        }
        val anyVolley = volleyMarkers.isNotEmpty()
        if (anyVolley) {
            val m = volleyMarkers.last()
            val (mx, mz, radius, total) = m.first
            val frac = (1f - m.second / total).coerceIn(0f, 1f)
            r3d.setTint(volleyMi, 0xFF5533, 0.22f + 0.25f * frac)
            r3d.setTransform(volleyEntity, mx, 0.022f, mz, scale = radius * (0.92f + 0.08f * frac))
        }
        setShown(volleyEntity, anyVolley, volleyShown)
        volleyShown = anyVolley
    }

    private fun setShown(e: Int, show: Boolean, was: Boolean) {
        if (show && !was) r3d.scene.addEntity(e)
        if (!show && was) r3d.scene.remove(e)
    }

    private fun updateTexts(dt: Float) {
        val it = floatingTexts.iterator()
        while (it.hasNext()) {
            val t = it.next()
            t.life -= dt
            t.y += dt * (if (t.big) 0.5f else 0.9f)
            if (t.life <= 0f) it.remove()
        }
    }

    // ------------------------------------------------------------ events -> juice

    private val screenPos = FloatArray(2)

    /** Plays a sound from its place on the battlefield: left or right, softer beyond the screen. */
    private fun hear(name: String, x: Float, y: Float, volume: Float, rate: Float = 1f, minGapMs: Long = 45L) {
        var pan = 0f
        var v = volume
        if (r3d.worldToScreen(x, 0.5f, y, screenPos)) {
            pan = screenPos[0] / r3d.width.coerceAtLeast(1) * 2f - 1f
            if (abs(pan) > 1.15f || screenPos[1] < -0.2f * r3d.height || screenPos[1] > 1.2f * r3d.height) v *= 0.45f
        }
        audio.play(name, v, rate, minGapMs, pan)
    }

    /** Sound, vibration and extra effects for every event (on top of the visuals below). */
    private fun juice(ev: GameEvent) {
        val a = audio
        when (ev) {
            is GameEvent.Shot -> {
                val s = game.structures[ev.structureId]
                val x = s?.cx ?: game.keep.cx
                val y = s?.cy ?: game.keep.cy
                when (ev.visual) {
                    "archer" -> hear("bow", x, y, 0.42f, minGapMs = 60)
                    "ballista" -> hear("twang", x, y, 0.6f, minGapMs = 90)
                    "repeater" -> hear("repeater", x, y, 0.4f, minGapMs = 50)
                    "catapult" -> hear("launch", x, y, 0.6f, minGapMs = 120)
                    "frost" -> hear("chime", x, y, 0.5f, minGapMs = 120)
                    "brazier" -> hear("fire", x, y, 0.45f, minGapMs = 110)
                    "spikes" -> hear("spikes", x, y, 0.45f, minGapMs = 110)
                    "bombard" -> hear("cannon", x, y, 0.6f, minGapMs = 110)
                    "dragon" -> hear("dragon", x, y, 0.6f, minGapMs = 140)
                }
            }
            is GameEvent.Lightning -> ev.points.lastOrNull()?.let { (x, y) -> hear("zap", x, y, 0.6f, minGapMs = 90) }
            is GameEvent.NovaCast -> {
                hear("nova", ev.x, ev.y, 0.9f, minGapMs = 0)
                a.haptic(40, 140)
            }
            is GameEvent.MeteorCast -> hear("meteor_fall", ev.x, ev.y, 0.8f, rate = 1.35f, minGapMs = 0)
            is GameEvent.MeteorImpact -> {
                hear("meteor_hit", ev.x, ev.y, 1f, minGapMs = 0)
                a.haptic(110, 230)
            }
            is GameEvent.RallyCast -> {
                a.play("rally", 0.85f, minGapMs = 0)
                a.haptic(40, 140)
            }
            is GameEvent.SquadHired -> {
                hear("squad", ev.x, ev.y, 0.75f, minGapMs = 0)
                a.haptic(18, 90)
            }
            is GameEvent.SquadMoved -> hear("march", ev.x, ev.y, 0.6f)
            is GameEvent.SquadTrained -> hear("upgrade", ev.x, ev.y, 0.7f)
            is GameEvent.Hit -> when {
                ev.visual == "spikes" || ev.visual == "meteor" -> Unit
                ev.visual == "bombard" -> hear("boom", ev.x, ev.y, 0.6f, minGapMs = 90)
                ev.visual == "dragon" -> hear("fire", ev.x, ev.y, 0.45f, rate = 0.85f, minGapMs = 90)
                ev.visual == "catapult" -> hear("boom", ev.x, ev.y, 0.5f, rate = 1.15f, minGapMs = 90)
                ev.visual == "brazier" -> hear("fire", ev.x, ev.y, 0.28f, rate = 1.3f, minGapMs = 90)
                ev.visual == "frost" -> hear("frost_hit", ev.x, ev.y, 0.4f, minGapMs = 80)
                ev.type == com.marian1x.agesofsiege.core.DamageType.ANTI_ARMOR -> hear("bolt_hit", ev.x, ev.y, 0.45f, minGapMs = 60)
                else -> hear("arrow_hit", ev.x, ev.y, 0.36f, minGapMs = 50)
            }
            is GameEvent.EnemyDied -> {
                hear("die", ev.x, ev.y, 0.42f, minGapMs = 70)
                if (city?.siege != null) return
                hear("coins", ev.x, ev.y, 0.3f, minGapMs = 130)
                if (prefs.damageNumbers && coinFlies.size < 24 && r3d.worldToScreen(ev.x, 0.8f, ev.y, screenPos)) {
                    coinFlies += CoinFly(screenPos[0], screenPos[1])
                }
                val b = battle
                if (b != null) {
                    val g = b.game
                    val boss = Content.enemy(ev.defId).boss
                    if (boss) {
                        b.slowMo = 1.1f
                        b.hitStop = 0.08f
                        hear("big_die", ev.x, ev.y, 1f, minGapMs = 0)
                        a.haptic(120, 230)
                    } else if (g.wave >= g.totalWaves && g.enemies.count { it.alive } <= 1) {
                        b.slowMo = 0.8f // the very last raider
                    }
                    b.race?.let { r ->
                        r.killsBanked++
                        if (r.killsBanked >= RACE_KILLS_PER_SQUAD) {
                            r.killsBanked = 0
                            r.tokens++
                            hud.raceVersion++
                        }
                    }
                }
            }
            is GameEvent.KeepHit -> {
                hear("keep_hit", ev.x, ev.y, 0.75f, minGapMs = 90)
                a.haptic(35, 140)
                val g = game
                if (beast != null) beastHurt = 0f else if (g.keepHp in 1..(g.keepMaxHp / 4)) a.play("bell", 0.5f, minGapMs = 3500)
            }
            is GameEvent.WaveStarted -> a.play("horn", 0.75f, minGapMs = 0)
            is GameEvent.WaveCleared -> a.play("wave_clear", 0.75f, minGapMs = 0)
            is GameEvent.SpoilsOffered -> {
                a.play("offer", 0.8f, minGapMs = 0)
            }
            is GameEvent.SpoilsChosen -> {
                a.play("confirm", 0.7f, minGapMs = 0)
                if (ev.gold > 0) a.play("coins", 0.8f, minGapMs = 0)
                a.haptic(30, 120)
            }
            is GameEvent.Built -> {
                risingIds += ev.structureId
                val s = game.structures[ev.structureId]
                val x = s?.cx ?: game.keep.cx
                val y = s?.cy ?: game.keep.cy
                if (s?.kind == StructureKind.WALL) hear("wall", x, y, 0.55f) else hear("build", x, y, 0.75f)
                a.haptic(12, 60)
            }
            is GameEvent.Upgraded -> {
                a.play("upgrade", 0.6f)
                game.structures[ev.structureId]?.let { fx.ring(it.cx, 0.15f, it.cy, 22, 0x9FE3FF) }
            }
            is GameEvent.Specialized -> a.play("specialize", 0.8f, minGapMs = 0)
            is GameEvent.Removed -> a.play("sell", 0.6f)
            is GameEvent.TreasureSighted -> {
                hear("treasure", ev.x, ev.y, 0.8f, minGapMs = 0)
                a.haptic(25, 110)
            }
            is GameEvent.TreasureEscaped -> hear("whoosh", ev.x, ev.y, 0.5f, rate = 0.8f, minGapMs = 0)
            is GameEvent.RankUp -> a.play("rank_up", 0.5f, minGapMs = 400)
            is GameEvent.VolleyCast -> hear("volley", ev.x, ev.y, 0.8f, minGapMs = 0)
            is GameEvent.VolleyImpact -> hear("volley_hit", ev.x, ev.y, 0.8f, minGapMs = 0)
            is GameEvent.TroopRecruited -> a.play("blade", 0.5f)
            is GameEvent.TroopDied -> hear("die", ev.x, ev.y, 0.45f, rate = 1.1f)
            is GameEvent.AssaultStarted -> a.play("warhorn", 0.8f, minGapMs = 0)
            is GameEvent.LevelWon -> {
                if (ev.stars == 3) toast("Flawless! Not a single raider got through.", 0xFFFFD34D)
                finishBattle(true)
            }
            is GameEvent.LevelLost -> {
                shake = 0.9f
                finishBattle(false)
            }
            is GameEvent.Shatter -> {
                hear("shatter", ev.x, ev.y, 0.65f, minGapMs = 60)
                fx.burst(ev.x, 0.5f, ev.y, 16, TowerArt.ICE, glow = true, speed = 3.2f, up = 2.6f, size = 0.06f, life = 0.6f, glowIntensity = 3f)
                fx.shockwave(ev.x, ev.y, 1.55f, 0x9FEFFF, life = 0.36f)
                flashLight(ev.x, 0.9f, ev.y, 0.55f, 0.92f, 1f, 0.28f, 85_000f, 5.2f)
                floatingTexts += FloatingText(ev.x, 1.3f, ev.y, "SHATTER! ${ev.damage}", 0xFF9FEFFF.toInt(), big = true)
                battle?.hitStop = 0.04f
            }
            is GameEvent.Healed -> {
                hear("heal", ev.x, ev.y, 0.5f, minGapMs = 700)
                fx.ring(ev.x, 0.2f, ev.y, 14, 0x7CFF9A, speed = 1.6f, life = 0.5f)
                fx.shockwave(ev.x, ev.y, 1.85f, 0x7CFF9A, life = 0.45f)
            }
            is GameEvent.BossEnraged -> {
                hear("roar", ev.x, ev.y, 1f, minGapMs = 0)
                a.haptic(160, 220)
                shake = max(shake, 0.6f)
                fx.ring(ev.x, 0.2f, ev.y, 30, 0xFF3A2A, speed = 3.4f, life = 0.7f, glowIntensity = 3.5f)
                fx.shockwave(ev.x, ev.y, 3.0f, 0xFF3A2A, life = 0.55f)
                flashLight(ev.x, 1.4f, ev.y, 1f, 0.2f, 0.14f, 0.45f, 120_000f, 7f)
                toast("The Warlord is enraged!", 0xFFFF5A4A)
            }
            is GameEvent.BossSummon -> {
                hear("roar", ev.x, ev.y, 0.5f, rate = 1.25f, minGapMs = 0)
                fx.ring(ev.x, 0.2f, ev.y, 16, 0xFF9A3A, speed = 2f)
            }
            is GameEvent.WallSmashed -> {
                hear("wall_smash", ev.x, ev.y, 0.9f, minGapMs = 0)
                shake = max(shake, 0.5f)
                structureVisuals.remove(ev.structureId)?.let { ruins += Ruin(it, ev.x, ev.y) }
                fx.rubble(ev.x, 0.5f, ev.y, 20, Palette.STONE_LIGHT, 2.8f, 3.4f, 0.13f, 3.2f, spread = 0.5f)
                fx.dustRing(ev.x, ev.y, 1f, dustColor, 10, 0.34f, 1.1f)
                fx.burst(ev.x, 0.3f, ev.y, 4, dustColor, speed = 0.5f, up = 1f, size = 0.32f, life = 1.3f, gravity = 0.1f, grow = true)
                fx.shockwave(ev.x, ev.y, 1.5f, Palette.STONE_LIGHT, life = 0.38f)
            }
            is GameEvent.Split -> {
                hear("chop", ev.x, ev.y, 0.8f, minGapMs = 0)
                hear("creak", ev.x, ev.y, 0.6f, minGapMs = 0)
                fx.burst(ev.x, 0.4f, ev.y, 20, Palette.WOOD, speed = 2.8f, up = 3f, size = 0.08f, life = 0.9f)
                shake = max(shake, 0.3f)
            }
            is GameEvent.TarCast -> {
                hear("tar", ev.x, ev.y, 0.75f, minGapMs = 0)
                fx.burst(ev.x, 0.2f, ev.y, 18, 0x2A1C12, speed = 2f, up = 2f, size = 0.08f, life = 0.7f)
                fx.shockwave(ev.x, ev.y, 1.7f, 0x5A4030, life = 0.42f)
            }
            is GameEvent.CharmUsed -> {
                val color = if (ev.charm == Charm.MEND) 0x5CF29A else 0xFFD34D
                a.play(if (ev.charm == Charm.MEND) "heal" else "warhorn", 1f, minGapMs = 0)
                a.haptic(45L, 180)
                fx.shockwave(ev.x, ev.y, 3.4f, color, life = 0.7f)
                fx.burst(ev.x, 1f, ev.y, 36, color, glow = true, speed = 2.4f, up = 4f, size = 0.08f, life = 1f, glowIntensity = 3f)
                hud.callout = Callout(calloutId++, if (ev.charm == Charm.MEND) "THE WALLS STAND AGAIN!" else "THE KNIGHTS ARE HERE!", if (ev.charm == Charm.MEND) "The Keep has regained a third of its life" else "They stay until the battle is over", 0xFF000000 or color.toLong(), level = 6)
            }
            is GameEvent.MilitiaArrived -> {
                hear("squad", ev.x, ev.y, 0.75f, minGapMs = 0)
                fx.ring(ev.x, 0.15f, ev.y, 20, 0x9FE3FF)
            }
            is GameEvent.MilitiaGone -> fx.burst(ev.x, 0.4f, ev.y, 6, 0x9FE3FF, glow = true, speed = 0.8f, up = 1.5f, size = 0.04f, life = 0.5f, glowIntensity = 2f)
            else -> Unit
        }
    }

    private fun handleEvents(events: List<GameEvent>) {
        for (ev in events) {
        juice(ev)
        when (ev) {
            is GameEvent.Shot -> {
                val s = game.structures[ev.structureId] ?: continue
                if (s.kind == StructureKind.KEEP) {
                    // The crew of the Keep: turn to the target, and smoke from the guns.
                    game.projectiles.lastOrNull { it.ownerId == BaseGame.KEEP_CREW }?.let { keepAim = atan2(it.tx - s.cx, it.ty - s.cy) }
                    val monster = beast
                    if (monster != null) {
                        if (keepShotAge < 0.45f) continue
                        keepShotAge = 0f
                        if (monster == BossKind.DRAGON) {
                            val mx = s.cx + sin(keepAim) * 1.1f
                            val mz = s.cy + cos(keepAim) * 1.1f
                            fx.burst(mx, 2.3f, mz, 12, TowerArt.FIRE, glow = true, speed = 2.2f, up = 0.6f, size = 0.14f, life = 0.35f, glowIntensity = 3.4f)
                            flashLight(mx, 2.4f, mz, 1f, 0.5f, 0.16f, 0.24f, 70_000f, 6f)
                        }
                        hear("roar", s.cx, s.cy, 0.35f, minGapMs = 2600)
                        continue
                    }
                    if (ev.visual == "archer") keepShotAge = 0f else {
                        val y = KeepArt.towerTop(s.level) * 0.75f
                        val mx = s.cx + sin(keepAim) * 1.4f
                        val mz = s.cy + cos(keepAim) * 1.4f
                        fx.burst(mx, y, mz, 7, 0xFFC24A, glow = true, speed = 1.8f, up = 0.8f, size = 0.08f, life = 0.16f, glowIntensity = 3.2f)
                        fx.burst(mx, y, mz, 5, 0xBDB8B4, speed = 0.9f, up = 0.7f, size = 0.13f, life = 0.8f, gravity = -0.3f, grow = true)
                    }
                    continue
                }
                val hy = structureVisuals[s.id]?.headY ?: 1f
                val dx = sin(s.aim)
                val dz = cos(s.aim)
                when (ev.visual) {
                    "bombard" -> {
                        val mx = s.cx + dx * 0.62f
                        val mz = s.cy + dz * 0.62f
                        fx.flare(mx, hy + 0.32f, mz, 0.34f, 0xFFB040, 0.16f, dx * 1.5f, 0.2f, dz * 1.5f)
                        fx.flare(mx + dx * 0.2f, hy + 0.34f, mz + dz * 0.2f, 0.22f, 0xFFB040, 0.13f, dx * 3.4f, 0.2f, dz * 3.4f)
                        fx.burst(mx, hy + 0.32f, mz, 5, 0xFFC24A, glow = true, speed = 2.2f, up = 0.8f, size = 0.07f, life = 0.2f, glowIntensity = 3.4f)
                        fx.burst(mx, hy + 0.32f, mz, 7, 0xBDB8B4, speed = 1.1f, up = 0.7f, size = 0.14f, life = 0.9f, gravity = -0.3f, grow = true)
                        flashLight(mx, hy + 0.6f, mz, 1f, 0.75f, 0.4f, 0.14f, 60_000f, 4.6f)
                        shake = max(shake, 0.12f)
                    }
                    "dragon" -> {
                        val mx = s.cx + dx * 0.7f
                        val mz = s.cy + dz * 0.7f
                        fx.burst(mx, hy + 0.5f, mz, 9, TowerArt.FIRE, glow = true, speed = 1.8f, up = 0.9f, size = 0.1f, life = 0.28f, glowIntensity = 3.4f)
                        flashLight(mx, hy + 0.7f, mz, 1f, 0.5f, 0.16f, 0.22f, 60_000f, 5f)
                    }
                }
                val color = when (ev.visual) {
                    "catapult" -> Palette.DIRT
                    "brazier" -> TowerArt.FIRE
                    "frost" -> TowerArt.ICE
                    else -> null
                }
                if (shownEra != Era.MEDIEVAL && (ev.visual == "archer" || ev.visual == "repeater" || ev.visual == "ballista" || ev.visual == "catapult")) {
                    muzzle(s, hy, big = ev.visual == "catapult" || ev.visual == "ballista")
                } else if (color != null) fx.burst(s.cx, hy + 0.3f, s.cy, 5, color, speed = 1f, up = 1f, size = 0.06f)
            }
            is GameEvent.Hit -> {
                if (ev.visual == "spikes") {
                    fx.burst(ev.x, 0.2f, ev.y, 5, 0xE8EEF6, glow = true, speed = 1.6f, up = 2.2f, size = 0.035f, life = 0.25f, glowIntensity = 1.8f)
                    fx.burst(ev.x, 0.1f, ev.y, 5, dustColor, speed = 1.2f, up = 0.9f, size = 0.07f, life = 0.45f, grow = true)
                } else if (ev.visual == "dragon") {
                    explode(ev.x, ev.y, ev.splash, fire = TowerArt.FIRE)
                    fx.burst(ev.x, 0.3f, ev.y, 8, 0xFFE07A, glow = true, speed = 1.4f, up = 3.4f, size = 0.08f, life = 0.45f, glowIntensity = 3.8f)
                    fx.shockwave(ev.x, ev.y, ev.splash, TowerArt.FIRE, life = 0.3f, y = 0.068f)
                } else if (ev.visual == "bombard") {
                    explode(ev.x, ev.y, ev.splash)
                    fx.shockwave(ev.x, ev.y, ev.splash * 1.1f, 0xFFE2B0, life = 0.24f, y = 0.068f)
                    shake = max(shake, 0.34f)
                } else if (ev.visual == "frost") {
                    fx.burst(ev.x, 0.15f, ev.y, 17, TowerArt.ICE, glow = true, speed = 2.1f, up = 1.9f, size = 0.07f, life = 0.55f, glowIntensity = 2.5f)
                    fx.shockwave(ev.x, ev.y, max(0.85f, ev.splash), TowerArt.ICE, life = 0.36f, y = 0.068f)
                } else if (ev.splash > 0f) {
                    when {
                        ev.visual == "brazier" -> {
                            repeat(3) {
                                fx.flare(
                                    ev.x + (Random.nextFloat() - 0.5f) * 0.4f, 0.2f, ev.y + (Random.nextFloat() - 0.5f) * 0.4f, 0.26f, TowerArt.FIRE, 0.34f,
                                    (Random.nextFloat() - 0.5f) * 1.6f, 1.2f, (Random.nextFloat() - 0.5f) * 1.6f,
                                )
                            }
                            fx.burst(ev.x, 0.25f, ev.y, 8, 0xFFA640, glow = true, speed = 2.2f, up = 2.4f, size = 0.06f, life = 0.4f, glowIntensity = 3f)
                            fx.burst(ev.x, 0.35f, ev.y, 2, 0x5A4A4A, speed = 0.3f, up = 0.9f, size = 0.2f, life = 1f, gravity = -0.25f, grow = true)
                            marks.scorch(ev.x, ev.y, ev.splash * 0.7f, seconds = 5f)
                        }
                        // A boulder doesn't burn: it breaks, and the ground jumps.
                        shownEra == Era.MEDIEVAL -> {
                            blasts += floatArrayOf(ev.x, ev.y, ev.splash)
                            fx.rubble(ev.x, 0.2f, ev.y, 9, Palette.STONE_LIGHT, 2.8f, 4f, 0.1f, 1.5f)
                            fx.rubble(ev.x, 0.15f, ev.y, 8, Palette.DIRT_DARK, 2.4f, 4.6f, 0.08f, 1f)
                            fx.dustRing(ev.x, ev.y, ev.splash, dustColor, 10, 0.2f, 0.9f)
                            fx.burst(ev.x, 0.25f, ev.y, 4, dustColor, speed = 0.5f, up = 1.6f, size = 0.26f, life = 0.9f, gravity = 0.4f, grow = true)
                            marks.scorch(ev.x, ev.y, ev.splash * 0.7f, seconds = 8f, darkness = 0.42f)
                        }
                        else -> explode(ev.x, ev.y, ev.splash)
                    }
                    fx.shockwave(ev.x, ev.y, ev.splash, if (ev.visual == "brazier") TowerArt.FIRE else if (shownEra == Era.MEDIEVAL) 0xE8D6B8 else 0xFFE2B0, life = 0.28f, y = 0.068f)
                    if (ev.visual == "catapult") shake = max(shake, 0.25f)
                } else {
                    // Shells and rockets burst even when they hit only one.
                    if (ev.visual == "ballista" && shownEra != Era.MEDIEVAL) {
                        fx.flare(ev.x, 0.4f, ev.y, 0.3f, blastColor, 0.2f)
                        fx.burst(ev.x, 0.4f, ev.y, 3, 0x7A726E, speed = 0.5f, up = 0.7f, size = 0.16f, life = 0.8f, gravity = -0.2f, grow = true)
                    }
                    fx.burst(ev.x, 0.35f, ev.y, 4, 0xFFE2A0, glow = true, speed = 1.8f, up = 1.5f, size = 0.04f, life = 0.25f, glowIntensity = 2f)
                }
                if (ev.damage > 0 && ev.splash == 0f && prefs.damageNumbers) floatingTexts += FloatingText(ev.x, 0.8f, ev.y, ev.damage.toString(), 0xFFFFFFFF.toInt())
            }
            is GameEvent.EnemyDied -> {
                diedIds += ev.enemyId
                if (city?.siege != null) {
                    fx.burst(ev.x, 0.4f, ev.y, 9, 0x9AA0AE, speed = 1.1f, up = 1.6f, size = 0.09f, life = 0.7f, grow = true)
                    continue
                }
                if (fx.freeCount(false) > 30) fx.burst(ev.x, 0.12f, ev.y, 3, dustColor, speed = 0.8f, up = 0.6f, size = 0.12f, life = 0.6f, grow = true)
                fx.burst(ev.x, 0.4f, ev.y, 5 + ev.bounty.coerceAtMost(12), Palette.GOLD, glow = true, speed = 1.2f, up = 4.5f, size = 0.06f, life = 0.7f, glowIntensity = 2.5f)
                countKill(ev)
                if (Content.enemy(ev.defId).treasure) {
                    fx.burst(ev.x, 0.6f, ev.y, 36, Palette.GOLD, glow = true, speed = 2.6f, up = 5.5f, size = 0.07f, life = 1.1f, gravity = 5f, glowIntensity = 3.2f)
                    fx.shockwave(ev.x, ev.y, 2.2f, Palette.GOLD, life = 0.55f)
                    flashLight(ev.x, 1.2f, ev.y, 1f, 0.82f, 0.32f, 0.4f, 110_000f, 6.5f)
                    floatingTexts += FloatingText(ev.x, 1.5f, ev.y, "TREASURE! +${ev.bounty}", 0xFFFFD34D.toInt(), big = true)
                    hud.goldPulse++
                    toast("Treasure seized! +${ev.bounty} gold", 0xFFFFD34D)
                    battle?.hitStop = 0.05f
                } else floatingTexts += FloatingText(ev.x, 1.0f, ev.y, "+${ev.bounty}", 0xFFFFD34D.toInt())
                if (ev.defId == "warlord") {
                    shake = 0.6f
                    fx.shockwave(ev.x, ev.y, 3.2f, Palette.GOLD, life = 0.65f)
                    toast("Warlord slain!", 0xFFFFD34D)
                }
            }
            is GameEvent.RankUp -> {
                val s = game.structures[ev.structureId] ?: continue
                val hy = structureVisuals[s.id]?.headY ?: 1.5f
                fx.burst(s.cx, hy + 0.5f, s.cy, 18, 0xFFE066, glow = true, speed = 1.5f, up = 2.5f, size = 0.05f, life = 1f, gravity = 2f, glowIntensity = 3f)
                fx.shockwave(s.cx, s.cy, 1.3f, 0xFFE066, life = 0.45f)
                floatingTexts += FloatingText(s.cx, hy + 1.1f, s.cy, "RANK ${roman(ev.rank)}", 0xFFFFE066.toInt(), big = true)
            }
            is GameEvent.WaveStarted -> {
                val preview = game.nextWavePreview()
                val hasBoss = preview.any { Content.enemy(it.first).boss }
                val sub = preview.take(3).joinToString(" · ") { (id, n) -> "${Content.enemy(id).name} ×$n" }
                hud.waveNotice = WaveBannerNotice(
                    noticeId++,
                    if (hasBoss) "BOSS WAVE ${ev.wave}" else "WAVE ${ev.wave}",
                    if (hasBoss) "A Marauder Warlord marches on your Keep!" else sub.ifBlank { "The Marauders attack!" },
                    isBoss = hasBoss,
                )
            }
            is GameEvent.WaveCleared -> {
                // In the online world the server tells what the raid was worth.
                if (city == null) toast("Wave ${ev.wave} repelled! +${ev.reward} gold", 0xFF7CFC9A)
                save()
            }
            is GameEvent.SpoilsOffered -> {
                hud.mode = InputMode.Normal
                hud.selected = null
                cancelBuildPreview()
            }
            is GameEvent.SpoilsChosen -> {
                val k = game.keep
                val color = when (ev.boon.kind) {
                    com.marian1x.agesofsiege.core.BoonKind.OFFENSE -> 0xFF8A5A
                    com.marian1x.agesofsiege.core.BoonKind.ECONOMY -> 0xFFD34D
                    com.marian1x.agesofsiege.core.BoonKind.DEFENSE -> 0x7ED8FF
                    com.marian1x.agesofsiege.core.BoonKind.COMMAND -> 0xC99BFF
                }
                fx.shockwave(k.cx, k.cy, 3.4f, color, life = 0.6f)
                fx.burst(k.cx, 1.6f, k.cy, 24, color, glow = true, speed = 2f, up = 3.5f, size = 0.06f, life = 0.9f, glowIntensity = 3f)
                flashLight(k.cx, 2f, k.cy, 1f, 0.85f, 0.45f, 0.4f, 100_000f, 7f)
                // Towers glow briefly when a tower boon lands.
                if (ev.boon.kind == com.marian1x.agesofsiege.core.BoonKind.OFFENSE) {
                    for (s in game.structures.values) if (s.kind == StructureKind.TOWER) fx.ring(s.cx, 0.15f, s.cy, 12, color, life = 0.5f)
                }
                if (ev.gold > 0) {
                    floatingTexts += FloatingText(k.cx, 2.4f, k.cy, "+${ev.gold}", 0xFFFFD34D.toInt(), big = true)
                    hud.goldPulse++
                }
                val stacks = if (ev.stacks > 1 && !ev.boon.repeatable) " ${roman(ev.stacks)}" else ""
                toast("${ev.boon.title}$stacks claimed", 0xFFFFD34D)
            }
            is GameEvent.KeepHit -> {
                shake = max(shake, 0.35f)
                fx.burst(ev.x, 0.6f, ev.y, 8, Palette.STONE_LIGHT, speed = 2f, up = 2.5f, size = 0.07f)
                floatingTexts += FloatingText(ev.x, 1.3f, ev.y, "-${ev.damage}", (if (city?.siege != null) 0xFFFFD34D else 0xFFFF5A4A).toInt())
            }
            is GameEvent.RaidLost -> {
                if (city?.siege != null) {
                    fallKeep()
                    toast(if (beast != null) "It can't take any more! A perfect blow!" else "The Keep has fallen!", 0xFF7CFC9A)
                    shake = 0.8f
                } else toast(if (city != null) "The Keep fell!" else "The Keep fell! Raiders looted 20% of your resources.", 0xFFFF5A4A)
                shake = 0.8f
            }
            is GameEvent.VolleyCast -> {
                tutorialUsedVolley = true
                volleyMarkers += floatArrayOf(ev.x, ev.y, Content.VOLLEY_RADIUS, Content.VOLLEY_DELAY) to Content.VOLLEY_DELAY
            }
            is GameEvent.VolleyImpact -> {
                fx.burst(ev.x, 0.15f, ev.y, 26, Palette.WOOD, speed = 3.2f, up = 2.5f, size = 0.05f, life = 0.7f)
                fx.burst(ev.x, 0.2f, ev.y, 12, 0xFFE2A0, glow = true, speed = 3f, up = 1.5f, size = 0.04f, life = 0.3f, glowIntensity = 2f)
                fx.shockwave(ev.x, ev.y, Content.VOLLEY_RADIUS, 0xFFD66B, life = 0.45f)
                marks.scorch(ev.x, ev.y, Content.VOLLEY_RADIUS * 0.75f, seconds = 9f, darkness = 0.38f)
                flashLight(ev.x, 1.2f, ev.y, 1f, 0.85f, 0.45f, 0.25f, 95_000f, 6.5f)
                shake = max(shake, 0.2f)
            }
            is GameEvent.Lightning -> {
                val s = game.structures[ev.structureId] ?: continue
                val hy = structureVisuals[s.id]?.headY ?: 1f
                arsenalFx.lightning(s.cx, hy, s.cy, ev.points)
                fx.burst(s.cx, hy, s.cy, 5, 0xE6DAFF, glow = true, speed = 1.4f, up = 0.6f, size = 0.04f, life = 0.22f, glowIntensity = 3.6f)
                for ((x, z) in ev.points) fx.burst(x, 0.42f, z, 5, 0xC9B4FF, glow = true, speed = 2.2f, up = 1.6f, size = 0.045f, life = 0.28f, glowIntensity = 3.6f)
                flashLight(s.cx, hy + 0.3f, s.cy, 0.72f, 0.6f, 1f, 0.16f, 60_000f, 5f)
            }
            is GameEvent.NovaCast -> {
                val r = Ability.NOVA.radius
                fx.burst(ev.x, 0.3f, ev.y, 30, TowerArt.ICE, glow = true, speed = 4.4f, up = 2f, size = 0.075f, life = 0.7f, glowIntensity = 3f)
                fx.burst(ev.x, 0.2f, ev.y, 14, 0xEAFBFF, speed = 2.6f, up = 1f, size = 0.16f, life = 1f, gravity = -0.1f, grow = true)
                fx.shockwave(ev.x, ev.y, r, 0xBDF3FF, life = 0.5f)
                fx.shockwave(ev.x, ev.y, r * 0.65f, TowerArt.ICE, life = 0.36f)
                flashLight(ev.x, 1.2f, ev.y, 0.5f, 0.9f, 1f, 0.45f, 110_000f, 6f)
                if (ev.frozen > 0) floatingTexts += FloatingText(ev.x, 1.6f, ev.y, "FROZEN ×${ev.frozen}", 0xFF9FEFFF.toInt(), big = true)
                shake = max(shake, 0.2f)
            }
            is GameEvent.MeteorCast -> {
                volleyMarkers += floatArrayOf(ev.x, ev.y, Ability.METEOR.radius, Content.METEOR_DELAY) to Content.METEOR_DELAY
                arsenalFx.meteor(ev.x, ev.y)
            }
            is GameEvent.MeteorImpact -> {
                fx.burst(ev.x, 0.2f, ev.y, 34, TowerArt.FIRE, glow = true, speed = 4.6f, up = 4f, size = 0.13f, life = 0.7f, glowIntensity = 3.8f)
                fx.burst(ev.x, 0.4f, ev.y, 14, 0xFFE07A, glow = true, speed = 2.4f, up = 5f, size = 0.1f, life = 0.55f, glowIntensity = 4f)
                fx.burst(ev.x, 0.2f, ev.y, 26, Palette.DIRT_DARK, speed = 4f, up = 5.5f, size = 0.12f, life = 1.1f)
                fx.burst(ev.x, 0.4f, ev.y, 9, 0x4A4040, speed = 1.2f, up = 1.6f, size = 0.3f, life = 1.7f, gravity = -0.3f, grow = true)
                fx.shockwave(ev.x, ev.y, Ability.METEOR.radius * 1.35f, 0xFF9A3A, life = 0.6f)
                fx.shockwave(ev.x, ev.y, Ability.METEOR.radius * 0.8f, 0xFFE07A, life = 0.38f)
                marks.scorch(ev.x, ev.y, Ability.METEOR.radius * 0.95f, seconds = 14f, darkness = 0.7f)
                flashLight(ev.x, 1.4f, ev.y, 1f, 0.6f, 0.2f, 0.5f, 160_000f, 8f)
                shake = max(shake, 0.85f)
                battle?.hitStop = 0.05f
            }
            is GameEvent.RallyCast -> {
                val k = game.keep
                fx.shockwave(k.cx, k.cy, 6f, 0xFFD34D, life = 0.8f)
                for (s in game.structures.values) if (s.kind == StructureKind.TOWER) {
                    fx.ring(s.cx, 0.15f, s.cy, 16, 0xFFD34D, life = 0.55f)
                    fx.burst(s.cx, 1f, s.cy, 6, 0xFFE07A, glow = true, speed = 0.8f, up = 2.4f, size = 0.05f, life = 0.6f, glowIntensity = 3f)
                }
                hud.callout = Callout(calloutId++, "RALLY!", "Towers attack 40% faster", 0xFFFFD34D)
            }
            is GameEvent.SquadHired -> {
                fx.shockwave(ev.x, ev.y, 1.5f, 0x7FB4FF, life = 0.45f)
                fx.burst(ev.x, 0.2f, ev.y, 14, dustColor, speed = 1.6f, up = 1.2f, size = 0.1f, life = 0.7f, grow = true)
                fx.burst(ev.x, 0.4f, ev.y, 12, 0x9FD0FF, glow = true, speed = 1.4f, up = 2.6f, size = 0.05f, life = 0.7f, glowIntensity = 2.6f)
            }
            is GameEvent.SquadMoved -> fx.shockwave(ev.x, ev.y, 1.1f, 0x7FB4FF, life = 0.4f)
            is GameEvent.SquadTrained -> {
                fx.shockwave(ev.x, ev.y, 1.6f, Palette.GOLD, life = 0.5f)
                for (t in game.troops) if (t.squadId == ev.squadId) {
                    fx.burst(t.x, 0.5f, t.y, 10, Palette.GOLD, glow = true, speed = 1f, up = 2.6f, size = 0.05f, life = 0.7f, glowIntensity = 3f)
                }
                floatingTexts += FloatingText(ev.x, 1.5f, ev.y, "LEVEL ${ev.level}", 0xFFFFD34D.toInt(), big = true)
            }
            is GameEvent.SoldierArrived -> fx.burst(ev.x, 0.3f, ev.y, 8, 0x9FD0FF, glow = true, speed = 1f, up = 2f, size = 0.045f, life = 0.55f, glowIntensity = 2.4f)
            is GameEvent.Built -> {
                cachedPathsKey = ""
                val s = game.structures[ev.structureId] ?: continue
                fx.burst(s.cx, 0.1f, s.cy, 14, Palette.DIRT, speed = 1.6f, up = 1.8f, size = 0.07f)
            }
            is GameEvent.Upgraded -> {
                tutorialUpgraded = true
                val s = game.structures[ev.structureId] ?: continue
                fx.burst(s.cx, 1f, s.cy, 16, 0x9FE3FF, glow = true, speed = 1.5f, up = 3f, size = 0.05f, life = 0.8f, gravity = 3f, glowIntensity = 2.5f)
                fx.shockwave(s.cx, s.cy, 1.35f, 0x9FE3FF, life = 0.42f)
                flashLight(s.cx, 1.3f, s.cy, 0.6f, 0.9f, 1f, 0.32f, 75_000f, 5.2f)
            }
            is GameEvent.Specialized -> {
                val s = game.structures[ev.structureId] ?: continue
                fx.shockwave(s.cx, s.cy, 1.6f, 0xFFD66B, life = 0.5f)
                fx.burst(s.cx, 1f, s.cy, 20, Palette.GOLD, glow = true, speed = 1.5f, up = 3f, size = 0.05f, life = 0.65f)
                flashLight(s.cx, 1.5f, s.cy, 1f, 0.84f, 0.35f, 0.4f, 100_000f, 6f)
                val specName = Content.specProfile(s.defId, ev.specialization).name
                toast("${s.towerDef.name} gained $specName", 0xFFFFD34D)
                save()
            }
            is GameEvent.Removed -> Unit
            is GameEvent.Sold -> {
                cachedPathsKey = ""
                fx.burst(ev.x, 0.3f, ev.y, 12, Palette.DIRT, speed = 1.5f, up = 1.6f, size = 0.06f)
                if (ev.gold > 0) {
                    val text = if (ev.full) "UNDO +${ev.gold}" else "+${ev.gold}"
                    floatingTexts += FloatingText(ev.x, 1.2f, ev.y, text, if (ev.full) 0xFF7CFC9A.toInt() else 0xFFFFD34D.toInt())
                }
            }
            is GameEvent.TreasureSighted -> {
                hud.callout = Callout(calloutId++, "TREASURE WAGON!", "Smash it before it slips away", 0xFFFFD34D)
                fx.ring(ev.x.coerceIn(0f, game.width.toFloat()), 0.2f, ev.y.coerceIn(0f, game.height.toFloat()), 18, Palette.GOLD, speed = 2f)
            }
            is GameEvent.TreasureEscaped -> {
                fx.burst(ev.x, 0.3f, ev.y, 14, Palette.DIRT, speed = 2f, up = 1.5f, size = 0.07f)
                toast("The Treasure Wagon slipped away", 0xFFFFB070)
            }
            is GameEvent.TroopRecruited -> {
                val (rx, ry) = game.rallyPoint()
                fx.burst(rx, 0.3f, ry, 12, 0x9FE3FF, glow = true, speed = 1.2f, up = 2.5f, size = 0.05f, life = 0.7f, glowIntensity = 2f)
            }
            is GameEvent.TroopDied -> {
                troopDiedIds += ev.troopId
                // In battle soldiers are replaced on their own; the realm army is not.
                if (battle == null && city?.siege == null) toast("A ${Content.unit(ev.defId).name} has fallen", 0xFFFFB0A0)
            }
            is GameEvent.Report -> {
                toast(ev.text, if (ev.good) 0xFF7CFC9A else 0xFFFFB070)
                hud.reports.add(0, ev.text to ev.good)
                if (hud.reports.size > 30) hud.reports.removeAt(hud.reports.size - 1)
                save()
            }
            is GameEvent.AssaultStarted -> {
                toast("⚔ ${ev.from} attacks with ${ev.units} soldiers!", 0xFFFF7A59)
                shake = max(shake, 0.4f)
            }
            is GameEvent.AssaultEnded -> {
                mp?.onAssaultEnded(ev)
                toast(if (ev.reached == 0) "Assault repelled – all ${ev.total} attackers fell!" else "${ev.reached} attackers broke through!", if (ev.reached == 0) 0xFF7CFC9A else 0xFFFF7A59)
            }
            else -> Unit
        }
        }
    }

    /** Multi-kill announcer: three or more kills within [MULTI_KILL_WINDOW] seconds of battle time. */
    private fun countKill(ev: GameEvent.EnemyDied) {
        val now = game.time
        while (killTimes.isNotEmpty() && now - killTimes.first() > MULTI_KILL_WINDOW) killTimes.removeFirst()
        if (killTimes.isEmpty()) streakShown = 0
        killTimes.addLast(now)
        val n = killTimes.size
        if (n < 3 || n <= streakShown) return
        streakShown = n
        battle?.let { it.bestStreak = max(it.bestStreak, n) }
        val title = when {
            n == 3 -> "TRIPLE KILL!"
            n == 4 -> "QUAD KILL!"
            n == 5 -> "PENTA KILL!"
            n <= 7 -> "RAMPAGE!"
            n <= 11 -> "MASSACRE!"
            else -> "UNSTOPPABLE!"
        }
        val color = when {
            n <= 3 -> 0xFFFFE066
            n <= 5 -> 0xFFFFA640
            else -> 0xFFFF5A4A
        }
        hud.callout = Callout(calloutId++, title, "$n raiders in one blow", color, level = (n - 3).coerceAtMost(5))
        floatingTexts += FloatingText(ev.x, 1.7f, ev.y, "×$n", color.toInt(), big = true)
        audio.play("combo", 0.7f, rate = UiSound.SCALE[(n - 3).coerceIn(0, UiSound.SCALE.size - 1)], minGapMs = 0)
        audio.haptic(18L + 5 * min(n, 10), 110 + 12 * min(n, 10))
    }

    private fun toast(text: String, color: Long) {
        val t = Toast(toastId++, text, color)
        hud.toasts.add(t)
        if (hud.toasts.size > 3) hud.toasts.removeAt(0)
    }

    fun toastLocked(text: String) = toast(text, 0xFFFFB0A0)

    fun dismissToast(t: Toast) {
        hud.toasts.remove(t)
    }

    // ------------------------------------------------------------ HUD

    fun refreshHud() {
        val g = game
        val calmCity = city?.takeIf { it.calm }?.city
        if (calmCity != null) {
            // The income of the last moments, so every price check on this phone sees it.
            val have = calmCity.resources
            g.res.gold = have.gold.toFloat()
            g.res.wood = have.wood.toFloat()
            g.res.stone = have.stone.toFloat()
        }
        if (hud.screen == Screen.WORLD) hud.realmSecond = campaign.worldTime.toInt()
        val purse = g.purse(mySlot)
        // In a raid on the online city the battle counts only what it earned; the store is added for show.
        val stored = city?.takeIf { it.raid != null }?.city?.resources?.gold ?: 0
        hud.gold = purse.gold.toInt() + stored
        hud.wood = purse.wood.toInt()
        hud.stone = purse.stone.toInt()
        hud.wave = g.wave
        hud.bestWave = g.bestWave
        hud.phase = g.phase
        hud.countdown = g.countdown.toInt().coerceAtLeast(0)
        hud.enemiesLeft = g.enemies.size
        hud.keepHp = g.keepHp.coerceAtLeast(0)
        hud.volleyReady = 1f - g.volleyCooldown / g.cooldownMax(Ability.VOLLEY)
        hud.preview = g.nextWavePreview()
        val b = battle
        hud.inBattle = b != null
        hud.goldOnly = g.goldOnly
        hud.keepMax = g.keepMaxHp
        hud.siege = city?.siege?.let { s ->
            SiegeInfo(
                s.damage, s.timeLeft / 30, s.kinds.map { it to s.left(it) }, s.marched - g.fallenInvaders.size,
                (s.smokeReady - g.tick + 29).coerceAtLeast(0) / 30, s.started,
                knights = s.army.knights > 0 && s.army.charges >= BurnRules.CHARM_COST, called = s.called,
            )
        }
        hud.charms = city?.raid?.takeIf { r -> r.spent > 0 || r.refusal(Charm.CALL) == null }?.let { r -> Charm.entries.map { it to r.refusal(it) } }.orEmpty()
        hud.leaks = g.leaks
        hud.intro = b != null && b.intro > 0f
        if (b != null) {
            hud.battleMode = b.mode
            hud.battleName = b.level.name
            hud.totalWaves = if (g.totalWaves == Int.MAX_VALUE) 0 else g.totalWaves
            hud.twoStarLeaks = b.level.twoStarLeaks
        }
        val towers = g.availableTowers()
        if (towers != hud.towers) hud.towers = towers
        hud.towerLimit = g.maxTowers
        hud.towerCount = if (g.maxTowers > 0) g.towerCount else 0
        val troops = g.availableTroops().map { id ->
            val d = Content.unit(id)
            val s = g.squadOf(id, mySlot)
            val hurt = if (s == null) 1f else g.troops.filter { it.squadId == s.id }.sumOf { (it.hp / it.maxHp).toDouble() }.toFloat() / s.size
            SquadInfo(
                id, d.name, hired = s != null, alive = s?.alive ?: 0, size = s?.size ?: d.squadSize, level = s?.level ?: 1, kills = s?.kills ?: 0,
                health = hurt, hireCost = d.squadCost, trainCost = s?.let { g.trainCost(it) },
                replacementIn = kotlin.math.ceil((s?.nextReplacement ?: 0f).toDouble()).toInt(),
            )
        }
        if (troops != hud.troops) hud.troops = troops
        if (hud.squadSel != null && troops.none { it.unitId == hud.squadSel && it.hired }) hud.squadSel = null
        val abilities = if (calmCity != null || city?.siege != null) emptyList() else Ability.entries.filter { g.abilityAllowed(it) && (b != null || it == Ability.VOLLEY || g.structures.values.any { s -> s.defId == "barracks" }) }
        if (abilities != hud.abilities) hud.abilities = abilities
        hud.abilityReady = abilities.associateWith { 1f - g.cooldown(it, mySlot) / g.cooldownMax(it) }
        hud.abilitySeconds = abilities.associateWith { kotlin.math.ceil(g.cooldown(it, mySlot).toDouble()).toInt().coerceAtLeast(0) }
        hud.selected = hud.selected?.let { sel -> g.structures[sel.id]?.let { info(it) } }
        hud.garrison = g.garrison()
        hud.armyCap = g.armyCap()
        hud.awayRoster = g.awayRoster
        hud.hasBarracks = g.structures.values.any { it.defId == "barracks" }
        hud.settings = campaign.settings
        hud.expeditionCount = campaign.expeditions.size
        hud.era = if (b != null) Era.MEDIEVAL else campaign.evolution.era
        hud.arkStage = campaign.evolution.arkStage
        hud.galaxy = campaign.evolution.galaxy
        hud.outposts = campaign.evolution.outposts
        hud.colonyCount = campaign.evolution.colonies.size
        if (hud.spoilsOffer != g.boonOffer) hud.spoilsOffer = g.boonOffer
        if (hud.spoils != g.boons) hud.spoils = LinkedHashMap(g.boons)
        updateTutorialState(g)
    }

    private fun updateTutorialState(g: BaseGame) {
        if (!tutorialActive) {
            if (hud.tutorialStep != null) hud.tutorialStep = null
            return
        }
        if (g.outcome != null || g.wave >= 3 || (tutorialUsedVolley && tutorialUpgraded)) {
            finishTutorial(completed = g.outcome != Outcome.LOST)
            return
        }
        val towers = g.structures.values.filter { it.kind == StructureKind.TOWER }
        val purse = g.purse(mySlot)
        val canUpgradeAny = towers.any { t ->
            val c = g.upgradeCost(t)
            c != null && purse.canAfford(c)
        }
        hud.tutorialStep = when {
            towers.isEmpty() && hud.mode !is InputMode.Build -> TutorialStep.SELECT_ARCHER
            towers.isEmpty() -> TutorialStep.PLACE_TOWER
            g.wave == 1 && g.phase == Phase.PREP -> TutorialStep.CALL_WAVE
            !tutorialUsedVolley && g.phase == Phase.ACTIVE && g.enemies.isNotEmpty() && hud.volleyReady >= 1f -> TutorialStep.CAST_VOLLEY
            !tutorialUpgraded && canUpgradeAny -> TutorialStep.UPGRADE_TOWER
            else -> null
        }
    }

    /** What a building earns: per minute in your own realm, per hour in the online world. */
    private fun income(d: com.marian1x.agesofsiege.core.BuildingDef, level: Int, power: Int = 0): String {
        val online = city?.city
        val normal = d.produces * (Content.levelProductionMult(level) * (1f + 0.1f * power) * (if (online != null) com.marian1x.agesofsiege.core.CityRules.INCOME_PER_HOUR else 1))
        fun earned(n: Int) = if (online != null) com.marian1x.agesofsiege.core.CityRules.earned(online, n) else n
        val p = com.marian1x.agesofsiege.core.Cost(earned(normal.gold), earned(normal.wood), earned(normal.stone))
        val unit = if (online != null) "hour" else "min"
        return listOfNotNull(
            p.gold.takeIf { it > 0 }?.let { "+$it gold/$unit" },
            p.wood.takeIf { it > 0 }?.let { "+$it wood/$unit" },
            p.stone.takeIf { it > 0 }?.let { "+$it stone/$unit" },
        ).joinToString(" · ")
    }

    private fun info(s: Structure): SelectedInfo {
        val name: String
        val maxLevel: Int
        val stats: String
        when (s.kind) {
            StructureKind.KEEP -> {
                name = "The Keep"; maxLevel = city?.city?.let { com.marian1x.agesofsiege.core.CityRules.maxKeep(it.era) } ?: if (canOpenKeep) EvolutionContent.MAX_KEEP_LEVEL else 1
                stats = "HP ${game.keepHp}/${game.keepMaxHp}" + if (game.goldOnly) " · ${game.leaks} raiders got in" else " · produces gold, wood, stone"
            }
            StructureKind.TOWER -> {
                val d = s.towerDef
                name = if (hud.inBattle) d.name else EvolutionContent.structureName(game.era, d.id)
                maxLevel = d.upgradeCosts.size + 1
                val effect = towerTrait(d)?.let { " · $it" }.orEmpty()
                stats = if (d.isSupport) {
                    val f = 1f + 0.5f * (s.level - 1)
                    "+${(d.auraDamage * f * 100).toInt()}% damage · +${(d.auraRate * f * 100).toInt()}% speed\nfor towers within ${"%.1f".format(s.towerRange)} tiles"
                } else {
                    val aura = if (s.auraDamage > 0f) " · Banner +${(s.auraDamage * 100).toInt()}%" else ""
                    "DMG ${"%.${if (s.power > 0) 1 else 0}f".format(s.towerDamage)} · RNG ${"%.1f".format(s.towerRange)}\n${"%.2f".format(s.towerFireRate)} shots/s$effect$aura"
                }
            }
            StructureKind.WALL -> {
                name = if (hud.inBattle) "Stone Wall" else EvolutionContent.structureName(game.era, "wall")
                maxLevel = 1
                stats = "Blocks raider paths"
            }
            StructureKind.BUILDING -> {
                val d = Content.building(s.defId)
                name = if (hud.inBattle) d.name else EvolutionContent.structureName(game.era, d.id)
                maxLevel = d.upgradeCosts.size + 1
                stats = if (s.defId == "barracks") "Army capacity +${s.level * Content.ARMY_CAP_PER_BARRACKS_LEVEL}" else income(d, s.level, s.power)
            }
        }
        val nextStats: String?
        val nextRange: Float?
        val canUp = game.upgradeCost(s) != null
        if (!canUp) {
            nextStats = null
            nextRange = null
        } else {
            val nl = s.level + 1
            when (s.kind) {
                StructureKind.TOWER -> {
                    val d = s.towerDef
                    val curMult = Content.levelDamageMult(s.level)
                    val nxtMult = Content.levelDamageMult(nl)
                    val curRateMult = Content.levelRateMult(s.level)
                    val nxtRateMult = Content.levelRateMult(nl)
                    val nxtRange = s.towerRange + (Content.levelRangeBonus(nl) - Content.levelRangeBonus(s.level))
                    nextRange = nxtRange
                    nextStats = if (d.isSupport) {
                        val f = 1f + 0.5f * (nl - 1)
                        "Next: +${(d.auraDamage * f * 100).toInt()}% dmg · +${(d.auraRate * f * 100).toInt()}% spd · RNG ${"%.1f".format(nxtRange)}"
                    } else {
                        val nxtDmg = s.towerDamage * (nxtMult / curMult)
                        val nxtRate = s.towerFireRate * (nxtRateMult / curRateMult)
                        "Next: DMG ${"%.0f".format(nxtDmg)} · RNG ${"%.1f".format(nxtRange)} · ${"%.2f".format(nxtRate)}/s"
                    }
                }
                StructureKind.BUILDING -> {
                    val d = Content.building(s.defId)
                    nextRange = null
                    nextStats = if (s.defId == "barracks") {
                        "Next: Army cap +${nl * Content.ARMY_CAP_PER_BARRACKS_LEVEL}"
                    } else {
                        "Next: " + income(d, nl, s.power)
                    }
                }
                else -> { nextStats = null; nextRange = null }
            }
        }
        val next = Content.rankXp.firstOrNull { it > s.xp }
        return SelectedInfo(
            s.id, s.defId, name, s.kind, s.level, maxLevel, s.rank, s.xp, next, s.kills,
            game.upgradeCost(s), game.sellValue(s), game.fullRefund(s), stats, nextStats, nextRange, s.specialization,
            priority = s.priority,
            support = s.kind == StructureKind.TOWER && s.towerDef.isSupport,
            specCost = game.specializationCost(),
            ownerName = battle?.coop?.let { co -> if (s.kind == StructureKind.KEEP) null else co.names.getOrNull(s.owner) },
            ownerColor = CoopInfo.COLORS[s.owner.coerceIn(0, 3)],
            mine = battle?.coop == null || s.kind == StructureKind.KEEP || s.owner == mySlot,
        )
    }

    // ------------------------------------------------------------ input

    fun onTap(sx: Float, sy: Float) {
        if (r3d.showingRealm) {
            if (hud.screen == Screen.WORLD) onRealmTap(sx, sy)
            return
        }
        val b = battle
        if (b != null && b.intro > 0f) {
            skipIntro()
            return
        }
        if (hud.mode == InputMode.Normal) {
            val play = city?.takeIf { it.siege != null }
            if (play != null) r3d.screenToGround(sx, sy)?.let { at ->
                // A tap near a gate chooses it for the next soldiers.
                val near = game.gates.indices.minByOrNull { hypot(game.gates[it].first + 0.5f - at[0], game.gates[it].second + 0.5f - at[2]) }
                if (near != null && hypot(game.gates[near].first + 0.5f - at[0], game.gates[near].second + 0.5f - at[2]) < 1.8f) {
                    play.gate = near
                    audio.play("select", 0.5f)
                    return
                }
            }
            findAt(sx, sy)?.let { return pickUp(it) }
            val squad = squadAt(sx, sy)
            hud.squadSel = squad
            if (squad != null) {
                hud.selected = null
                audio.play("select", 0.5f)
            } else selectFromTap(sx, sy)
            refreshHud()
            return
        }
        val p = r3d.screenToGround(sx, sy) ?: return
        val tx = floor(p[0]).toInt()
        val ty = floor(p[2]).toInt()
        when (val mode = hud.mode) {
            is InputMode.Build -> {
                if (!game.inBounds(tx, ty)) return
                // Walls place instantly for snappy mazing; towers & buildings show a live range preview first (tap same tile again or Build button to confirm).
                val cur = hud.buildPreview
                if (mode.defId == "wall" || (cur != null && cur.defId == mode.defId && cur.tx == tx && cur.ty == ty && cur.valid)) {
                    placeAt(mode.defId, tx, ty)
                } else {
                    val err = game.canPlace(mode.defId, tx, ty, mySlot)
                    val range = if (Content.isTower(mode.defId)) Content.tower(mode.defId).range else 0f
                    hud.buildPreview = BuildPreview(mode.defId, tx, ty, err == null, err, range)
                    if (err != null) {
                        toast(err, 0xFFFFB0A0)
                        audio.play("error", 0.5f)
                    } else {
                        audio.play("select", 0.45f)
                    }
                }
            }
            is InputMode.Cast -> {
                val r = act(Command.CastAbility(mode.ability, p[0], p[2]))
                if (r is CommandResult.Rejected) {
                    toast(r.reason, 0xFFFFB0A0)
                    audio.play("error", 0.6f)
                } else handleEvents(game.drainEvents())
                hud.mode = InputMode.Normal
            }
            is InputMode.Post -> postSquad(mode.unitId, p[0], p[2])
            InputMode.Smoke -> {
                val r = city?.smoke(p[0], p[2])
                if (r is CommandResult.Rejected) cityRefused(r.reason) else {
                    audio.play("whoosh", 0.7f, rate = 0.7f, minGapMs = 0)
                    fx.burst(p[0], 0.5f, p[2], 24, 0xB9BEC8, speed = 1.8f, up = 1.2f, size = 0.3f, life = 1.4f, gravity = -0.1f, grow = true)
                }
                hud.mode = InputMode.Normal
            }
            InputMode.Normal -> Unit
        }
        refreshHud()
    }

    /** Hires or moves a squad to the tapped point, or to the nearest open tile if the tap just missed the road. */
    private fun postSquad(unitId: String, x: Float, z: Float) {
        val g = game
        var px = x
        var pz = z
        if (g.canPost(x, z) != null) {
            var best = 1.3f
            for (tx in floor(x).toInt() - 1..floor(x).toInt() + 1) for (ty in floor(z).toInt() - 1..floor(z).toInt() + 1) {
                val cx = tx + 0.5f
                val cz = ty + 0.5f
                val d = hypot(cx - x, cz - z)
                if (d < best && g.canPost(cx, cz) == null) {
                    best = d
                    px = cx
                    pz = cz
                }
            }
        }
        val squad = g.squadOf(unitId, mySlot)
        val r = act(if (squad == null) Command.HireSquad(unitId, px, pz) else Command.MoveSquad(squad.id, px, pz))
        if (r is CommandResult.Rejected) {
            toast(r.reason, 0xFFFFB0A0)
            audio.play("error", 0.6f)
        } else {
            handleEvents(game.drainEvents())
            hud.mode = InputMode.Normal
        }
    }

    /** Build bar: a squad card places the squad if it is still at home, or selects it in the field. */
    fun tapTroop(unitId: String) {
        val g = game
        hud.selected = null
        hud.buildPreview = null
        if (g.squadOf(unitId, mySlot) != null) {
            hud.mode = InputMode.Normal
            hud.squadSel = if (hud.squadSel == unitId) null else unitId
            audio.play("select", 0.5f)
            return
        }
        hud.squadSel = null
        if ((hud.mode as? InputMode.Post)?.unitId == unitId) {
            hud.mode = InputMode.Normal
            return
        }
        if (g.purse(mySlot).gold < Content.unit(unitId).squadCost) {
            toast("Not enough gold", 0xFFFFB0A0)
            audio.play("error", 0.5f)
            return
        }
        hud.mode = InputMode.Post(unitId)
    }

    fun marchSquad() {
        val unitId = hud.squadSel ?: return
        hud.mode = if (hud.mode is InputMode.Post) InputMode.Normal else InputMode.Post(unitId)
        audio.play("toggle", 0.5f)
    }

    fun trainSquad() {
        val squad = hud.squadSel?.let { game.squadOf(it, mySlot) } ?: return
        val r = act(Command.TrainSquad(squad.id))
        if (r is CommandResult.Rejected) {
            toast(r.reason, 0xFFFFB0A0)
            audio.play("error", 0.6f)
        } else handleEvents(game.drainEvents())
        refreshHud()
    }

    /** The squad whose soldier or standard was tapped. */
    private fun squadAt(sx: Float, sy: Float): String? {
        val g = game
        if (g.squads.isEmpty()) return null
        var best = 24f * density
        var found: String? = null
        fun probe(x: Float, z: Float, unitId: String) {
            if (!r3d.worldToScreen(x, 0.4f, z, screenPos)) return
            val d = hypot(sx - screenPos[0], sy - screenPos[1])
            if (d < best) {
                best = d
                found = unitId
            }
        }
        for (s in g.squads) {
            if (s.owner != mySlot) continue
            probe(s.x, s.y, s.def.id)
            for (t in g.troops) if (t.squadId == s.id) probe(t.x, t.y, s.def.id)
        }
        return found
    }

    private val density = context.resources.displayMetrics.density

    /** Tap in the realm: find where the ray meets the terrain and select that region. */
    private fun onRealmTap(sx: Float, sy: Float) {
        var h = 0f
        var p: FloatArray? = null
        repeat(4) {
            val q = r3d.screenToGround(sx, sy, h) ?: return@repeat
            p = q
            h = realm.heightAt(q[0], q[2])
        }
        val hit = p ?: return
        val play = city
        val cell = if (play == null) realm.cellAt(hit[0], hit[2]) else {
            // On the online map only cities, camps, ruins and the lair matter: the nearest one under the finger.
            val w = com.marian1x.agesofsiege.core.World.W
            val places = play.map?.cities.orEmpty().mapNotNull { play.land?.plots?.getOrNull(it.plot) } + play.map?.wilds.orEmpty().map { it.cell } + listOfNotNull(play.map?.boss?.cell)
            places.map { it % w to it / w }
                .map { it to hypot(RealmView.cellCenter(it.first) - hit[0], RealmView.cellCenter(it.second) - hit[2]) }
                .filter { it.second < 3.2f }.minByOrNull { it.second }?.first
        }
        hud.realmSel = if (cell == hud.realmSel) null else cell
        if (play != null && hud.realmSel != null) audio.play("toggle", 0.4f)
    }

    private class TapCandidate(val id: Int, val score: Float, val rank: Float)

    private var lastTapX = 0f
    private var lastTapY = 0f

    /**
     * Takes the building whose middle line is closest to the finger, measured in its own widths: in a crowded city a
     * tall tower in front no longer wins over the house seen beside it. Another tap at the same place takes the next one.
     */
    private fun selectFromTap(sx: Float, sy: Float) {
        val ray = r3d.screenRay(sx, sy)
        val yaw = Math.toRadians(r3d.camYawDeg.toDouble()).toFloat()
        val candidates = ArrayList<TapCandidate>()
        for (s in game.structures.values) {
            val visual = structureVisuals[s.id] ?: continue
            val hit = min(
                rayHitPiece(ray, visual.base, s.cx, 0f, s.cy),
                visual.head?.let { rayHitPiece(ray, it, s.cx, visual.headY, s.cy, s.aim, if (visual.crew) 0.5f else 1f) } ?: Float.POSITIVE_INFINITY,
            )
            if (!r3d.worldToScreen(s.cx, 0.1f, s.cy, screenPos)) continue
            val (x0, y0) = screenPos
            val half = max(s.w, s.h) * 0.5f
            if (!r3d.worldToScreen(s.cx + cos(yaw) * half, 0.1f, s.cy - sin(yaw) * half, screenPos)) continue
            val halfPx = max(1f, hypot(screenPos[0] - x0, screenPos[1] - y0))
            if (!r3d.worldToScreen(s.cx, structureTop(s) * 0.9f, s.cy, screenPos)) continue
            val dx = screenPos[0] - x0
            val dy = screenPos[1] - y0
            val along = (((sx - x0) * dx + (sy - y0) * dy) / max(1f, dx * dx + dy * dy)).coerceIn(0f, 1f)
            val away = hypot(sx - x0 - dx * along, sy - y0 - dy * along)
            var score = away / halfPx
            if (score > 2.4f && away > 34f * density) continue
            if (!hit.isFinite()) score += 0.3f
            if (s.kind == StructureKind.WALL) score += 0.6f
            // Of two that are equally close the one in front wins.
            candidates += TapCandidate(s.id, score, score + 0.04f * hypot(s.cx - ray[0], s.cy - ray[2]))
        }
        candidates.sortBy { it.rank }
        val near = candidates.filter { it.score < 1.6f }.ifEmpty { candidates.take(1) }
        val again = hypot(sx - lastTapX, sy - lastTapY) < 14f * density
        lastTapX = sx
        lastTapY = sy
        val under = near.filter { it.score < 0.9f }
        val now = under.indexOfFirst { it.id == hud.selected?.id }
        val pick = if (again && now >= 0) under[(now + 1) % under.size] else near.firstOrNull()
        hud.nearbyStructures = (near + candidates).distinct().take(5).map { it.id }.let { ids -> if (pick == null || pick.id in ids) ids else ids.take(4) + pick.id }
        hud.selected = pick?.let { game.structures[it.id] }?.let(::info)
        if (pick != null) audio.play("select", 0.5f)
    }

    /** Takes a building from the row of neighbours in the panel. */
    fun select(id: Int) {
        hud.selected = info(game.structures[id] ?: return)
        refreshHud()
    }

    /** Height of the visible base or the crew / weapon mounted above it. */
    private fun structureTop(s: Structure): Float {
        val visual = structureVisuals[s.id] ?: return 1f
        val headTop = visual.head?.let { visual.headY + it.top * if (visual.crew) 0.5f else 1f } ?: 0f
        return max(visual.base.top, headTop).coerceAtLeast(0.3f)
    }

    /** Test one visible piece in local space so a narrow roof or turret leaves room to select its neighbor. */
    private fun rayHitPiece(
        ray: FloatArray,
        piece: Piece,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float = 0f,
        scale: Float = 1f,
    ): Float {
        val ox = ray[0] - x
        val oz = ray[2] - z
        val c = cos(yaw)
        val s = sin(yaw)
        var near = 0f
        var far = Float.POSITIVE_INFINITY
        for (axis in 0..2) {
            val origin = when (axis) {
                0 -> c * ox - s * oz
                1 -> ray[1] - y
                else -> s * ox + c * oz
            }
            val direction = when (axis) {
                0 -> c * ray[3] - s * ray[5]
                1 -> ray[4]
                else -> s * ray[3] + c * ray[5]
            }
            val lower = piece.bounds[axis] * scale
            val upper = piece.bounds[axis + 3] * scale
            if (kotlin.math.abs(direction) < 1e-6f) {
                if (origin < lower || origin > upper) return Float.POSITIVE_INFINITY
                continue
            }
            val a = (lower - origin) / direction
            val b = (upper - origin) / direction
            near = max(near, min(a, b))
            far = min(far, max(a, b))
            if (near > far) return Float.POSITIVE_INFINITY
        }
        return near
    }

    // ------------------------------------------------------------ camera & realm view (delegated to CameraController)

    fun onPan(centroidX: Float, centroidY: Float, dx: Float, dy: Float) =
        cam.onPan(game, centroidX, centroidY, dx, dy)

    /** Rise from the base to the 3D realm. */
    fun openRealm() {
        if (hud.curtain != null) return
        val play = city
        if (play != null) return openOnlineMap(play)
        hud.overlay = Overlay.NONE
        cam.depart(up = true)
        realmHold = true
        withClouds(hold = true) { hud.screen = Screen.WORLD }
    }

    /** Rise over the online world. The clouds part when the server has shown it. */
    private fun openOnlineMap(play: CityPlay) {
        if (!play.calm || play.waiting || !showingCity) return
        hud.overlay = Overlay.NONE
        hud.selected = null
        hud.mode = InputMode.Normal
        hud.realmSel = null
        play.showProvince(-1)
        cam.depart(up = true)
        mapFresh = true
        withClouds(hold = true) {
            hud.screen = Screen.WORLD
            if (!mapFresh && !realmHold) releaseCurtain()
        }
    }

    /** Moves the map camera to an army on the road. */
    fun lookAtArmy(id: String) {
        val a = realm.marchAnchor(id) ?: return
        cam.flyRealmTo(a[0], a[2], delay = 0.01f, seconds = 0.6f)
    }

    /** Moves the map camera to a cell and selects what is there. */
    fun lookAtPlace(x: Int, y: Int) {
        cam.flyRealmTo(RealmView.cellCenter(x), RealmView.cellCenter(y), delay = 0.01f, seconds = 0.6f)
        hud.realmSel = x to y
    }

    /** The map was asked for and isn't here yet. */
    private var mapFresh = false
    /** The clouds wait for the land to be drawn. */
    private var realmHold = false
    val realmDrawn: Boolean get() = !realmHold

    internal fun mapShown(moved: Boolean) {
        val away = city?.homeCell == null
        if (mapFresh) {
            mapFresh = false
            realmHold = true
        }
        if (moved && hud.screen == Screen.WORLD) {
            hud.realmSel = null
            // Another province is entered in its middle, one's own at the city.
            val w = com.marian1x.agesofsiege.core.World
            val (x, y) = city?.homeCell ?: (w.W / 2 to w.H / 2)
            cam.focusRealmCell(x, y)
            if (away) cam.zoomTo = 46f
        }
    }

    fun showProvince(n: Int) {
        val play = city ?: return
        if (n == play.map?.province) return
        withClouds(hold = true) {
            mapFresh = true
            play.showProvince(n)
        }
    }

    /** Drop back down into the base. */
    fun openBase() {
        if (hud.curtain != null) return
        cam.depart(up = false)
        withClouds { hud.screen = Screen.GAME }
    }

    /** The 3D world is on the screen; until then the loading picture covers it. */
    val sceneReady: Boolean get() = r3d.ready && quoteRead

    /** The line on the start screen was there long enough to be read, even on a very fast phone. */
    var quoteRead by mutableStateOf(false)

    /** Moves the realm camera to a cell (e.g. a report or a landmark). */
    fun focusRealmCell(x: Int, y: Int) = cam.focusRealmCell(x, y)

    fun onZoom(factor: Float) = cam.onZoom(factor, hud.screen, realmHome, ::openBase)

    /** Cell of the player's city on the map that is shown, or null if it lies in another province. */
    private val realmHome: Pair<Int, Int>? get() = city.let { if (it == null) campaign.world.home else it.homeCell }

    /** Rotates the map around the camera target using screen-space angles. */
    fun onRotate(clockwiseDegrees: Float) = cam.onRotate(clockwiseDegrees)

    /** Back to the default north-up view. */
    fun resetCameraRotation() = cam.resetRotation()

    val cameraRotated: Boolean get() = cam.isRotated

    private fun placeAt(defId: String, tx: Int, ty: Int) {
        val result = act(Command.Place(defId, tx, ty))
        hud.buildPreview = null
        r3d.setTransform(ghostEntity, tx + 0.5f, 0f, ty + 0.5f)
        ghostTimer = 0.35f
        if (result is CommandResult.Rejected) {
            r3d.setTint(ghostMi, 0xFF4444, 0.5f)
            toast(result.reason, 0xFFFFB0A0)
            audio.play("error", 0.6f)
        } else {
            r3d.setTint(ghostMi, 0x55FF77, 0.45f)
            cachedPathsKey = ""
            handleEvents(game.drainEvents())
            // Keep building; stop automatically when out of resources.
            if (battle?.coop == null && !game.purse(mySlot).canAfford(game.costOf(defId))) hud.mode = InputMode.Normal
        }
    }

    fun confirmBuildPreview() {
        val p = hud.buildPreview ?: return
        if (p.valid) placeAt(p.defId, p.tx, p.ty)
    }

    fun cancelBuildPreview() {
        hud.buildPreview = null
    }

    /** Cached flow-field paths from each active gate to the Keep for animated UI path preview. */
    fun activeGatePaths(): List<List<Pair<Float, Float>>> {
        val g = game
        val gateCount = if (g.level != null || g.besieged) g.gates.size else min(g.gates.size, Content.gatesFor(g.wave))
        val key = "${g.besieged}-${g.level?.id}-${g.wave}-${g.structures.size}-$gateCount"
        if (key != cachedPathsKey) {
            cachedPathsKey = key
            cachedPaths = (0 until gateCount).map { i ->
                val (gx, gy) = g.gates[i]
                g.tracePathFrom(gx, gy)
            }.filter { it.size >= 2 }
        }
        return cachedPaths
    }

    fun selectBuild(defId: String?) {
        hud.selected = null
        hud.squadSel = null
        hud.buildPreview = null
        hud.mode = if (defId == null || (hud.mode as? InputMode.Build)?.defId == defId) InputMode.Normal else InputMode.Build(defId)
    }

    fun armVolley() = armAbility(Ability.VOLLEY)

    fun armAbility(a: Ability) {
        if (game.cooldown(a, mySlot) > 0f) {
            toast("${a.label} recharging", 0xFFFFB0A0)
            audio.play("error", 0.5f)
            return
        }
        hud.selected = null
        hud.squadSel = null
        if (!a.targeted) {
            // Works on the whole battlefield: no need to aim.
            val r = act(Command.CastAbility(a, game.keep.cx, game.keep.cy))
            if (r is CommandResult.Rejected) toast(r.reason, 0xFFFFB0A0) else handleEvents(game.drainEvents())
            hud.mode = InputMode.Normal
            refreshHud()
            return
        }
        val armed = (hud.mode as? InputMode.Cast)?.ability == a
        hud.mode = if (armed) InputMode.Normal else InputMode.Cast(a)
        audio.play("toggle", 0.5f)
    }

    fun setPriority(p: TargetPriority) {
        val sel = hud.selected ?: return
        act(Command.SetPriority(sel.id, p))
        audio.play("toggle", 0.5f)
        refreshHud()
    }

    fun callWave() {
        val r = act(Command.StartWave)
        if (r is CommandResult.Ok) handleEvents(game.drainEvents())
        refreshHud()
    }

    fun upgradeSelected() {
        val sel = hud.selected ?: return
        val r = act(Command.Upgrade(sel.id))
        if (r is CommandResult.Rejected) {
            toast(r.reason, 0xFFFFB0A0)
            audio.play("error", 0.6f)
        } else handleEvents(game.drainEvents())
        refreshHud()
    }

    fun specializeSelected(specialization: TowerSpecialization) {
        val sel = hud.selected ?: return
        val result = act(Command.Specialize(sel.id, specialization))
        if (result is CommandResult.Rejected) {
            toast(result.reason, 0xFFFFB0A0)
        } else {
            hud.overlay = Overlay.NONE
            handleEvents(game.drainEvents())
        }
        refreshHud()
    }

    fun sellSelected() {
        val sel = hud.selected ?: return
        val r = act(Command.Sell(sel.id))
        if (r is CommandResult.Rejected) toast(r.reason, 0xFFFFB0A0)
        hud.selected = null
        refreshHud()
    }

    fun deselect() {
        hud.selected = null
        hud.squadSel = null
    }

    fun toggleSpeed() {
        hud.speed = when (hud.speed) { 1 -> 2; 2 -> 3; else -> 1 }
    }

    /** Endless: takes one of the offered Spoils of War. */
    fun chooseSpoils(boon: com.marian1x.agesofsiege.core.Boon) {
        val r = act(Command.ChooseBoon(boon))
        if (r is CommandResult.Rejected) toast(r.reason, 0xFFFFB0A0) else handleEvents(game.drainEvents())
        refreshHud()
    }

    fun togglePause() {
        hud.paused = !hud.paused
    }

    fun recruit(unitId: String) {
        val r = act(Command.Recruit(unitId))
        if (r is CommandResult.Rejected) toast(r.reason, 0xFFFFB0A0) else handleEvents(game.drainEvents())
        refreshHud()
    }

    /** Sends troops to a world-map point of interest (or to scout an empty cell when poiId < 0). */
    fun sendExpedition(counts: Map<String, Int>, poiId: Int, cellX: Int, cellY: Int): Boolean {
        val view = campaign.mp
        val session = mp
        if (view != null && session != null) {
            val target = view.players.firstOrNull { it.slot != view.mySlot && it.home == (cellX to cellY) }
            val err = session.sendArmy(counts, if (target == null) poiId else -1, cellX, cellY, target?.slot ?: -1)
            if (err != null) {
                toast(err, 0xFFFFB0A0)
                return false
            }
            val reinforcing = target != null && view.setup.allied(view.mySlot, target.slot)
            toast(if (reinforcing) "Reinforcements march to your ally!" else "Your army marches out!", 0xFF7CFC9A)
            refreshHud()
            return true
        }
        val r = if (poiId >= 0) campaign.sendExpedition(counts, poiId) else campaign.sendScouts(counts, cellX, cellY)
        if (r is CommandResult.Rejected) {
            toast(r.reason, 0xFFFFB0A0)
            return false
        }
        toast("Your army marches out!", 0xFF7CFC9A)
        save()
        refreshHud()
        return true
    }

    companion object {
        /**
         * Builds the whole game. Every step takes a moment, so [pause] lets the system and the start screen have
         * their turn in between: an app that leaves a touch unanswered for five seconds "isn't responding".
         */
        suspend fun create(context: Context, pause: suspend () -> Unit): GameController {
            val r3d = Renderer3D(context)
            var models: ModelLibrary? = null
            var game: GameController? = null
            try {
                pause()
                models = ModelLibrary(r3d, context)
                models.warmUp("raider" to 16, "arrow" to 16, "archer_crew" to 8)
                pause()
                game = GameController(context, r3d, models)
                pause()
                game.settle()
                pause()
                return game
            } catch (t: Throwable) {
                // The window was closed in the meantime.
                if (game != null) game.destroy() else {
                    models?.destroy()
                    r3d.destroy()
                }
                throw t
            }
        }

        /** Kenney mini characters are ~1 unit tall; raiders are drawn a bit over half a tile tall. */
        /** Fixed realm seed of the illustrated campaign map. */
        const val CAMPAIGN_MAP_SEED = 0x5E1A6E5L
        /** Race: kills needed to earn one raider squad to send. */
        const val RACE_KILLS_PER_SQUAD = 6
        /** Kills this close together (battle seconds) count as one multi-kill. */
        const val MULTI_KILL_WINDOW = 1.0f
        const val UNIT_VISUAL_SCALE = 0.8f
        const val TROOP_SCALE = 0.72f
        /** Seconds the Keep takes to come down. */
        const val KEEP_FALL = 2.1f
        const val FOE_COLOR = 0xD8403A
        /** Dedicated coastal launchpad position behind the Keep for The Orbital Ark megastructure. */
        const val ARK_X = 27.4f
        const val ARK_Z = 8.0f
        /** The Kenney arrow model points along -Z; projectiles are oriented along +Z. */
        const val ARROW_YAW_OFFSET = 0f

        fun enemyVisualScale(def: EnemyDef) = def.scale * UNIT_VISUAL_SCALE

        fun roman(n: Int) = when (n) { 1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; else -> "V" }
    }
}
