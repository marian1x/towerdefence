package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.BattleSetup
import com.marian1x.agesofsiege.core.LevelMode
import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Outcome
import com.marian1x.agesofsiege.core.RecordOutcome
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

data class BiomeVisual(
    val groundTint: FloatArray,
    val foliageTint: FloatArray,
    val roadColor: Int,
    val roadDark: Int,
    val curbColor: Int,
    val waterDeep: FloatArray,
    val waterShallow: FloatArray,
    val waterFoam: FloatArray,
    val waterEmissive: Float = 0f,
)

object Looks {
    private fun f(vararg v: Float) = v

    val MEADOW = Renderer3D.Look.DEFAULT
    // Chapter moods: clearer air than before (less fog), more contrast and vibrance so units and towers pop.
    val AUTUMN = Renderer3D.Look(f(1f, 0.86f, 0.68f), 118_000f, f(0.6f, -0.8f, -0.4f), 16_000f, 1.04f, 1.12f, 0.12f, 0.02f, null,
        vibrance = 1.08f)
    val FROST = Renderer3D.Look(f(0.9f, 0.95f, 1f), 108_000f, f(0.35f, -0.9f, -0.6f), 21_000f, 0.84f, 1.13f, -0.28f, 0.0f,
        f(0.82f, 0.88f, 0.96f), fogDensity = 0.022f, exposure = 15.7f, vibrance = 1.12f)
    val NIGHT = Renderer3D.Look(f(0.55f, 0.66f, 1f), 28_000f, f(0.3f, -1f, 0.5f), 6_000f, 0.9f, 1.16f, -0.3f, 0.05f,
        f(0.06f, 0.08f, 0.16f), fogDensity = 0.024f, bloom = 0.13f, exposure = 14.6f, vibrance = 1.12f)
    val MARSH = Renderer3D.Look(f(0.95f, 0.98f, 0.8f), 84_000f, f(0.5f, -0.85f, -0.45f), 14_000f, 0.96f, 1.1f, 0.06f, -0.1f,
        f(0.55f, 0.6f, 0.5f), fogDensity = 0.04f, exposure = 15.4f, vibrance = 1.12f)
    val EMBER = Renderer3D.Look(f(1f, 0.6f, 0.38f), 95_000f, f(0.8f, -0.45f, -0.35f), 11_000f, 1.2f, 1.18f, 0.35f, 0.03f,
        f(0.5f, 0.3f, 0.22f), fogDensity = 0.02f, bloom = 0.11f, exposure = 15.4f, vibrance = 1.08f)

    fun of(theme: LevelTheme) = when (theme) {
        LevelTheme.MEADOW -> MEADOW
        LevelTheme.AUTUMN -> AUTUMN
        LevelTheme.FROST -> FROST
        LevelTheme.NIGHT -> NIGHT
        LevelTheme.MARSH -> MARSH
        LevelTheme.EMBER -> EMBER
    }

    fun biome(theme: LevelTheme): BiomeVisual = when (theme) {
        LevelTheme.MEADOW -> BiomeVisual(
            f(1.0f, 1.0f, 1.0f), f(1.0f, 1.0f, 1.0f), 0xB89058, 0x94703F, 0xCCC8BE,
            f(0.05f, 0.22f, 0.40f), f(0.12f, 0.48f, 0.56f), f(0.84f, 0.93f, 0.97f),
        )
        LevelTheme.AUTUMN -> BiomeVisual(
            f(1.12f, 0.90f, 0.66f), f(1.28f, 0.72f, 0.44f), 0xA87C4B, 0x825A34, 0xC6B79E,
            f(0.07f, 0.22f, 0.34f), f(0.16f, 0.42f, 0.46f), f(0.88f, 0.89f, 0.84f),
        )
        LevelTheme.FROST -> BiomeVisual(
            f(1.38f, 1.46f, 1.56f), f(0.92f, 1.12f, 1.28f), 0x9CA9B8, 0x7A8796, 0xDCE7F2,
            f(0.10f, 0.28f, 0.48f), f(0.42f, 0.72f, 0.88f), f(0.94f, 0.98f, 1.0f),
        )
        LevelTheme.NIGHT -> BiomeVisual(
            f(0.76f, 0.84f, 1.05f), f(0.70f, 0.82f, 1.02f), 0x7E7886, 0x5E5868, 0x9DA4B8,
            f(0.03f, 0.07f, 0.18f), f(0.07f, 0.18f, 0.32f), f(0.55f, 0.68f, 0.85f),
        )
        LevelTheme.MARSH -> BiomeVisual(
            f(0.76f, 0.86f, 0.62f), f(0.68f, 0.78f, 0.56f), 0x7D6A4E, 0x5A4A35, 0x8F8C78,
            f(0.06f, 0.16f, 0.12f), f(0.16f, 0.30f, 0.18f), f(0.58f, 0.70f, 0.52f),
        )
        LevelTheme.EMBER -> BiomeVisual(
            f(0.62f, 0.48f, 0.44f), f(0.68f, 0.42f, 0.32f), 0x5E4B44, 0x3D2E2A, 0x7C6A64,
            f(0.16f, 0.05f, 0.04f), f(0.58f, 0.18f, 0.05f), f(1.0f, 0.52f, 0.14f),
            waterEmissive = 1.6f,
        )
    }

    val GUNPOWDER_ERA = Renderer3D.Look(f(1f, 0.88f, 0.72f), 118_000f, f(0.55f, -0.82f, -0.45f), 17_000f, 1.1f, 1.06f, 0.12f, 0.01f, null)
    val INDUSTRIAL_ERA = Renderer3D.Look(f(0.88f, 0.91f, 0.96f), 98_000f, f(0.45f, -0.88f, -0.52f), 18_500f, 0.78f, 1.07f, -0.14f, 0.0f,
        f(0.66f, 0.71f, 0.78f), fogDensity = 0.022f, exposure = 15.5f)
    val MODERN_ERA = Renderer3D.Look(f(0.92f, 0.98f, 1.0f), 112_000f, f(0.42f, -0.92f, -0.5f), 20_000f, 0.92f, 1.08f, -0.08f, 0.02f,
        f(0.62f, 0.76f, 0.84f), fogDensity = 0.015f, exposure = 15.4f)
    val CYBERPUNK_ERA = Renderer3D.Look(f(0.64f, 0.72f, 1.0f), 42_000f, f(0.35f, -0.95f, 0.45f), 9_500f, 1.18f, 1.16f, -0.25f, 0.14f,
        f(0.09f, 0.06f, 0.18f), fogDensity = 0.026f, bloom = 0.14f, exposure = 14.8f)

    fun of(era: com.marian1x.agesofsiege.core.Era): Renderer3D.Look = when (era) {
        com.marian1x.agesofsiege.core.Era.MEDIEVAL -> MEADOW
        com.marian1x.agesofsiege.core.Era.GUNPOWDER -> GUNPOWDER_ERA
        com.marian1x.agesofsiege.core.Era.INDUSTRIAL -> INDUSTRIAL_ERA
        com.marian1x.agesofsiege.core.Era.MODERN -> MODERN_ERA
        com.marian1x.agesofsiege.core.Era.CYBERPUNK -> CYBERPUNK_ERA
    }

    fun biome(era: com.marian1x.agesofsiege.core.Era): BiomeVisual = when (era) {
        com.marian1x.agesofsiege.core.Era.MEDIEVAL -> biome(LevelTheme.MEADOW)
        com.marian1x.agesofsiege.core.Era.GUNPOWDER -> BiomeVisual(
            f(1.06f, 0.96f, 0.82f), f(1.08f, 0.92f, 0.74f), 0xB08652, 0x8A663B, 0xCCC2B2,
            f(0.05f, 0.21f, 0.39f), f(0.14f, 0.46f, 0.54f), f(0.86f, 0.92f, 0.95f),
        )
        com.marian1x.agesofsiege.core.Era.INDUSTRIAL -> BiomeVisual(
            f(0.88f, 0.91f, 0.94f), f(0.80f, 0.85f, 0.86f), 0x868B92, 0x62676E, 0xB8C0C8,
            f(0.06f, 0.18f, 0.30f), f(0.16f, 0.36f, 0.44f), f(0.78f, 0.84f, 0.88f),
        )
        com.marian1x.agesofsiege.core.Era.MODERN -> BiomeVisual(
            f(0.92f, 0.98f, 0.98f), f(0.84f, 0.96f, 0.92f), 0x7A848E, 0x58626B, 0xC6D2DC,
            f(0.04f, 0.22f, 0.36f), f(0.10f, 0.50f, 0.58f), f(0.76f, 0.96f, 0.98f),
        )
        com.marian1x.agesofsiege.core.Era.CYBERPUNK -> BiomeVisual(
            f(0.68f, 0.64f, 0.92f), f(0.62f, 0.76f, 1.05f), 0x58507A, 0x3A3458, 0x9C88D8,
            f(0.06f, 0.05f, 0.22f), f(0.16f, 0.34f, 0.56f), f(0.82f, 0.38f, 0.98f),
            waterEmissive = 1.15f,
        )
    }
}
