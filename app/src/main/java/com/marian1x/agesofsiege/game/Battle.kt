package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.BattleSetup
import com.marian1x.agesofsiege.core.DamageType
import com.marian1x.agesofsiege.core.LevelMode
import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Outcome
import com.marian1x.agesofsiege.core.RecordOutcome
import com.marian1x.agesofsiege.core.TowerDef
import com.marian1x.agesofsiege.engine.Renderer3D

/** A campaign battle in progress: a level, the Daily Challenge, Endless or a Race against a friend. */
class LevelBattle(val setup: BattleSetup, game: BaseGame, val race: RaceInfo? = null, val coop: CoopInfo? = null) {
    /** Replaced when a co-op battle is rebuilt from the server's turn log. */
    var game: BaseGame = game
        internal set
    /** Seconds left of the opening camera flight (the countdown waits). */
    var intro = if (race == null && coop == null) 3.4f else 2f
    /** Real seconds of slow motion left (last kill, boss death). */
    var slowMo = 0f
    /** Real seconds the simulation freezes for a heavy hit. */
    var hitStop = 0f
    var finished = false
    /** Most raiders felled in one multi-kill. */
    var bestStreak = 0
    val level get() = setup.level
    val mode get() = setup.mode
}

/** Shown on the results screen. */
data class BattleSummary(
    val levelId: String,
    val levelName: String,
    val mode: LevelMode,
    val won: Boolean,
    val stars: Int,
    val leaks: Int,
    val twoStarLeaks: Int,
    val score: Int,
    val wave: Int,
    val totalWaves: Int,
    val kills: Int,
    val record: RecordOutcome?,
    val hasNext: Boolean,
    /** Online board this score was sent to (null = offline). */
    val board: String?,
    val race: RaceResult? = null,
    /** Co-op battles: everyone's kills and gold. */
    val team: List<com.marian1x.agesofsiege.core.PlayerResult>? = null,
    val teamNames: List<String> = emptyList(),
    /** Best-performing tower type or tower in this battle. */
    val mvpTowerName: String? = null,
    val mvpTowerKills: Int = 0,
    /** Endless: Spoils of War taken, with their stacks. */
    val spoils: List<Pair<com.marian1x.agesofsiege.core.Boon, Int>> = emptyList(),
    /** Most raiders felled in one multi-kill (0 = none). */
    val bestStreak: Int = 0,
)

/** One of the player's squads: waiting at home ([hired] = false) or in the field. */
data class SquadInfo(
    val unitId: String,
    val name: String,
    val hired: Boolean,
    val alive: Int,
    val size: Int,
    val level: Int,
    val kills: Int,
    /** Health of the whole squad, 0..1 (fallen soldiers count as 0). */
    val health: Float,
    val hireCost: Int,
    /** Gold for the next level (null = fully trained or not hired). */
    val trainCost: Int?,
    /** Seconds until the next replacement arrives (0 = complete). */
    val replacementIn: Int,
)

/** What makes a tower special, in a word or two (null = nothing). */
fun towerTrait(d: TowerDef): String? = when {
    d.isSupport -> null
    d.trap -> "Ignores armor"
    d.chain > 0 -> "Jumps to ${d.chain} more"
    d.burnDps > 0f -> "Splash · Burns"
    !d.hitsAir && d.damageType == DamageType.ANTI_ARMOR -> "Anti-armor splash · Ground only"
    !d.hitsAir -> "Ground only"
    d.chillSeconds > 0f -> "Slow"
    d.splash > 0f -> "Splash"
    d.damageType == DamageType.ANTI_ARMOR -> "Anti-armor"
    else -> null
}

data class RaceResult(val youWon: Boolean, val opponent: String, val text: String)

/** A co-op battle on the game server: turns arrive from the Pi and are played in order (lockstep). */
class CoopInfo(val battleId: Long, val seed: Long, val slot: Int, val names: List<String>) {
    val turns = ArrayDeque<com.marian1x.agesofsiege.core.NetMsg.Turn>()
    /** Next turn number to play. */
    var nextTurn = 0
    /** Real seconds banked toward the next 100 ms turn. */
    var acc = 0f
    /** Seconds since the last turn arrived (a long gap = someone is away). */
    var quiet = 0f
    /** True while a log replay is being built in the background. */
    var rebuilding = false
    /** The turn being played and its ticks still to run. */
    var current = -1
    var ticksLeft = 0
    var team: List<com.marian1x.agesofsiege.core.PlayerResult>? = null

    companion object {
        val COLORS = intArrayOf(0x4FA3FF, 0xFF6B5A, 0x7CFC9A, 0xFFD34D)
    }
}

/** The other player in a Race: what they report every second. */
class RaceInfo(val opponent: String) {
    var wave = 1
    var keepHp = 0
    var keepMax = 1
    var leaks = 0
    var score = 0
    var outcome: Outcome? = null
    /** Raider squads you can send (earned by kills). */
    var tokens = 0
    var killsBanked = 0
    var sent = 0
    var received = 0
}

object Looks {
    private fun f(vararg v: Float) = v

    val MEADOW = Renderer3D.Look.DEFAULT
    // Chapter moods: the painted colors carry the theme; light and grading only nudge them (neutral tone mapper).
    val AUTUMN = Renderer3D.Look(f(1f, 0.86f, 0.68f), 92_000f, f(0.55f, -0.85f, -0.42f), 24_000f, 1.06f, 1.03f, 0.1f, 0.01f, null,
        vibrance = 1.08f)
    val FROST = Renderer3D.Look(f(0.9f, 0.95f, 1f), 68_000f, f(0.45f, -0.9f, -0.5f), 23_000f, 0.98f, 1.06f, -0.14f, 0.0f,
        f(0.82f, 0.88f, 0.96f), fogDensity = 0.022f, exposure = 15.7f, vibrance = 1.12f)
    val NIGHT = Renderer3D.Look(f(0.55f, 0.66f, 1f), 30_000f, f(0.45f, -1f, -0.4f), 11_000f, 1.02f, 1.05f, -0.2f, 0.03f,
        f(0.06f, 0.08f, 0.16f), fogDensity = 0.024f, bloom = 0.13f, exposure = 14.6f, vibrance = 1.12f)
    val MARSH = Renderer3D.Look(f(0.95f, 0.98f, 0.8f), 72_000f, f(0.5f, -0.85f, -0.45f), 20_000f, 1.02f, 1.04f, 0.05f, -0.05f,
        f(0.55f, 0.6f, 0.5f), fogDensity = 0.03f, exposure = 15.6f, vibrance = 1.12f)
    val EMBER = Renderer3D.Look(f(1f, 0.8f, 0.68f), 86_000f, f(0.65f, -0.7f, -0.4f), 21_000f, 1.08f, 1.05f, 0.04f, 0.03f,
        f(0.36f, 0.26f, 0.32f), fogDensity = 0.018f, bloom = 0.11f, exposure = 15.4f, vibrance = 1.08f)

    fun of(theme: LevelTheme) = when (theme) {
        LevelTheme.MEADOW -> MEADOW
        LevelTheme.AUTUMN -> AUTUMN
        LevelTheme.FROST -> FROST
        LevelTheme.NIGHT -> NIGHT
        LevelTheme.MARSH -> MARSH
        LevelTheme.EMBER -> EMBER
    }

    val GUNPOWDER_ERA = Renderer3D.Look(f(1f, 0.88f, 0.72f), 94_000f, f(0.55f, -0.82f, -0.45f), 24_000f, 1.08f, 1.02f, 0.12f, 0.01f, null)
    val INDUSTRIAL_ERA = Renderer3D.Look(f(0.88f, 0.91f, 0.96f), 80_000f, f(0.45f, -0.88f, -0.52f), 24_000f, 0.85f, 1.03f, -0.14f, 0.0f,
        f(0.66f, 0.71f, 0.78f), fogDensity = 0.022f, exposure = 15.5f)
    val MODERN_ERA = Renderer3D.Look(f(0.92f, 0.98f, 1.0f), 88_000f, f(0.42f, -0.92f, -0.5f), 25_000f, 0.96f, 1.03f, -0.08f, 0.02f,
        f(0.62f, 0.76f, 0.84f), fogDensity = 0.015f, exposure = 15.4f)
    /** The evening the Ark leaves: a low sun, long shadows, and every light of the city on. */
    val LAUNCH = Renderer3D.Look(f(1f, 0.6f, 0.46f), 46_000f, f(0.86f, -0.42f, -0.38f), 11_000f, 1.1f, 1.08f, 0f, 0.03f,
        f(0.78f, 0.44f, 0.66f), fogDensity = 0.02f, bloom = 0.2f, exposure = 15.2f, vibrance = 1.1f)
    val CYBERPUNK_ERA = Renderer3D.Look(f(1f, 0.94f, 0.92f), 80_000f, f(0.5f, -0.9f, -0.5f), 25_000f, 1.06f, 1.05f, -0.05f, 0.02f,
        f(0.72f, 0.77f, 0.98f), fogDensity = 0.014f, bloom = 0.12f, exposure = 15.9f, vibrance = 1.1f)

    fun of(era: com.marian1x.agesofsiege.core.Era): Renderer3D.Look = when (era) {
        com.marian1x.agesofsiege.core.Era.MEDIEVAL -> MEADOW
        com.marian1x.agesofsiege.core.Era.GUNPOWDER -> GUNPOWDER_ERA
        com.marian1x.agesofsiege.core.Era.INDUSTRIAL -> INDUSTRIAL_ERA
        com.marian1x.agesofsiege.core.Era.MODERN -> MODERN_ERA
        com.marian1x.agesofsiege.core.Era.CYBERPUNK -> CYBERPUNK_ERA
    }
}
