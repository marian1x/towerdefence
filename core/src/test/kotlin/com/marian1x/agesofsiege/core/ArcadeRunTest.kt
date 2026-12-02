package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadeRunTest {
    private val ignoreHit: (ArcadeRun.Target, Int) -> Unit = { _, _ -> }

    @Test
    fun artilleryRewardsSplashAndOpensFever() {
        val run = ArcadeRun(ArcadeMode.ARTILLERY)
        var popped = 0
        repeat(24) {
            val a = run.targets[6]
            val b = run.targets[7]
            run.strike((a.x + b.x) / 2f, a.z) { _, _ -> popped++ }
            if (!run.fever) repeat(26) { run.step(ignoreHit) }
        }
        assertTrue(popped >= ArcadeRun.FEVER_HITS)
        assertTrue(run.bestChain >= 2)
        assertTrue(run.fever)
        assertEquals(1f, run.charge, 0f)
        repeat(5 * ArcadeRun.TICKS_PER_SECOND) { run.step(ignoreHit) }
        assertFalse(run.fever)
    }

    @Test
    fun explosiveBarrelReachesBeyondTheOriginalBlastAndAwardsEveryHit() {
        val run = ArcadeRun(ArcadeMode.ARTILLERY)
        val barrel = run.targets[0]
        val awards = mutableListOf<Int>()
        val count = run.strike(barrel.x, barrel.z) { _, points -> awards.add(points) }
        assertEquals(2, count)
        assertFalse(run.targets[5].active)
        assertEquals(listOf(25, 15), awards)
        assertEquals(awards.sum(), run.score)
        assertEquals(-1, run.strike(barrel.x, barrel.z, ignoreHit))
    }

    @Test
    fun goldStreakAcceptsConsecutiveChestsAndSurvivesAMiss() {
        val run = ArcadeRun(ArcadeMode.GOLD)
        val awards = mutableListOf<Int>()
        for (i in 0..1) {
            val chest = run.targets[i]
            assertEquals(1, run.strike(chest.x, chest.z) { _, points -> awards.add(points) })
        }
        assertEquals(listOf(25, 12), awards)
        assertEquals(0, run.strike(0f, 5f, ignoreHit))
        assertEquals(2, run.goldStreak)
        repeat(3 * ArcadeRun.TICKS_PER_SECOND) { run.step(ignoreHit) }
        assertEquals(0, run.goldStreak)
        assertEquals(2, run.bestChain)
        val chest = run.targets[2]
        run.strike(chest.x, chest.z) { _, points -> awards.add(points) }
        assertEquals(10, awards.last())
    }

    @Test
    fun goldRespawnsAndRoundStopsAcceptingInput() {
        val run = ArcadeRun(ArcadeMode.GOLD)
        val target = run.targets.first()
        assertEquals(1, run.strike(target.x, target.z, ignoreHit))
        assertFalse(target.active)
        assertEquals(0, run.strike(target.x, target.z, ignoreHit))
        repeat(ArcadeRun.GOLD_RESPAWN_TICKS) { run.step(ignoreHit) }
        assertTrue(target.active)
        repeat(run.mode.seconds * ArcadeRun.TICKS_PER_SECOND) { run.step(ignoreHit) }
        assertTrue(run.finished)
        assertEquals(0, run.secondsLeft)
        val score = run.score
        assertEquals(-1, run.strike(target.x, target.z, ignoreHit))
        assertEquals(score, run.score)
    }

    @Test
    fun rampageSteeringIsBoundedAndRepeatsWithSameSeed() {
        fun play(): Int {
            val run = ArcadeRun(ArcadeMode.RAMPAGE, seed = 41)
            run.steer(100f)
            repeat(400) { run.step(ignoreHit) }
            assertEquals(6.2f, run.playerX, 0.001f)
            assertTrue(run.score > 0)
            return run.score
        }
        assertEquals(play(), play())
    }

    @Test
    fun runningOverABoostCoreTemporarilySpeedsUpTheTrack() {
        val run = ArcadeRun(ArcadeMode.RAMPAGE)
        run.steer(-6.2f)
        repeat(130) {
            if (!run.boosting) run.step(ignoreHit)
        }
        assertTrue(run.boosting)
        assertEquals(1, run.boostCount)
        val before = run.travelDistance
        run.step(ignoreHit)
        assertEquals(0.13f, run.travelDistance - before, 0.0001f)
    }

    @Test
    fun newRulesKeepLegacyScoresAndShareTheDailyRewardAcrossModes() {
        val original = PlayerProfile.fromJson(
            """{"name":"Veteran","bonusGlory":8,"arcadeBest":{"ARTILLERY":600}}""",
        )
        assertEquals(0, original.recordArcade(ArcadeMode.ARTILLERY, 0, 20).glory)
        assertEquals(1, original.recordArcade(ArcadeMode.ARTILLERY, 50, 20).glory)
        assertEquals(0, original.recordArcade(ArcadeMode.GOLD, 75, 20).glory)

        val restored = PlayerProfile.fromJson(original.toJson())
        assertEquals(9, restored.bonusGlory)
        assertEquals(600, restored.arcadeBest[ArcadeMode.ARTILLERY.name])
        assertEquals(50, restored.arcadeBest[ArcadeMode.ARTILLERY.recordKey])
        assertEquals(75, restored.arcadeBest[ArcadeMode.GOLD.recordKey])
        assertEquals(0, restored.recordArcade(ArcadeMode.RAMPAGE, 40, 19).glory)
        val next = restored.recordArcade(ArcadeMode.ARTILLERY, 25, 21)
        assertEquals(1, next.glory)
        assertEquals(50, next.best)
        assertFalse(next.newBest)
    }
}
