package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo builds, Treasure Wagons and the Weekly Gauntlet. */
class QuickWinsTest {

    private fun level(id: String = "1-3", seed: Long = 5, mode: LevelMode = LevelMode.NORMAL) =
        BaseGame(seed, BattleSetup(Levels.get(id)!!, mode))

    private fun placeArcher(g: BaseGame): Structure {
        for (y in 0 until BaseGame.HEIGHT) for (x in 0 until BaseGame.WIDTH) {
            if (g.canPlace("archer", x, y) == null) {
                assertEquals(CommandResult.Ok, g.execute(Command.Place("archer", x, y)))
                return g.structureAt(x, y)!!
            }
        }
        error("No free tile")
    }

    private fun clearWave(g: BaseGame) {
        if (g.phase == Phase.PREP) assertEquals(CommandResult.Ok, g.execute(Command.StartWave))
        var guard = 0
        while (g.phase == Phase.ACTIVE && guard++ < 30 * 600) {
            for (e in g.enemies) e.alive = false
            g.step()
        }
    }

    // ------------------------------------------------------------ undo

    @Test
    fun aTowerBuiltDuringTheBreakSellsForItsFullPrice() {
        val g = level()
        val start = g.res.gold
        val s = placeArcher(g)
        assertEquals(CommandResult.Ok, g.execute(Command.Upgrade(s.id)))
        assertTrue(g.fullRefund(s))
        assertEquals(1, g.stats.towersBuilt)
        assertEquals(CommandResult.Ok, g.execute(Command.Sell(s.id)))
        assertEquals(start, g.res.gold, 0.001f)
        assertEquals(0, g.stats.towersBuilt)
        assertTrue(g.drainEvents().filterIsInstance<GameEvent.Sold>().single().full)
    }

    @Test
    fun theUndoEndsWhenTheWaveStarts() {
        val g = level()
        val s = placeArcher(g)
        assertEquals(CommandResult.Ok, g.execute(Command.StartWave))
        assertFalse(g.fullRefund(s))
        val before = g.res.gold
        g.execute(Command.Sell(s.id))
        assertEquals(before + s.invested.gold * Content.SELL_REFUND, g.res.gold, 0.5f)
    }

    @Test
    fun duringAWaveTheUndoLastsThreeSeconds() {
        val g = level()
        assertEquals(CommandResult.Ok, g.execute(Command.StartWave))
        val s = placeArcher(g)
        assertTrue(g.fullRefund(s))
        repeat(BaseGame.UNDO_TICKS) { g.step() }
        assertFalse(g.fullRefund(s))
    }

    // ------------------------------------------------------------ treasure wagons

    private fun wagonWaves(g: BaseGame, waves: Int): List<Int> {
        val seen = ArrayList<Int>()
        repeat(waves) {
            if (g.outcome != null) return seen
            assertEquals(CommandResult.Ok, g.execute(Command.StartWave))
            var guard = 0
            while (g.phase == Phase.ACTIVE && guard++ < 30 * 600) {
                g.step()
                for (ev in g.drainEvents()) if (ev is GameEvent.TreasureSighted) seen += g.wave
                for (e in g.enemies) if (!e.def.treasure) e.alive = false
                for (e in g.enemies) if (e.def.treasure) e.alive = false
            }
        }
        return seen
    }

    @Test
    fun treasureWagonsAreSeededAndSkipTheOpeningWaves() {
        var found = false
        for (seed in 1L..40L) {
            val a = wagonWaves(level("2-1", seed), 9)
            assertEquals(a, wagonWaves(level("2-1", seed), 9))
            assertTrue(a.all { it >= 3 })
            if (a.isNotEmpty()) found = true
        }
        assertTrue(found)
        assertTrue(wagonWaves(level("1-1", 3), 8).isEmpty())
    }

    @Test
    fun anEscapingWagonNeverHurtsTheKeep() {
        val g = level()
        val wagon = Enemy(900, Content.enemy("wagon"), g.keep.x - 0.3f, g.keep.cy, 10f, 0f)
        g.enemies += wagon
        val hp = g.keepHp
        repeat(30 * 4) { g.step() }
        assertFalse(wagon.alive)
        assertEquals(hp, g.keepHp)
        assertEquals(0, g.leaks)
        assertTrue(g.drainEvents().any { it is GameEvent.TreasureEscaped })
    }

    // ------------------------------------------------------------ weekly gauntlet

    @Test
    fun weeksStartOnMonday() {
        // 2026-11-30 was a Monday, 2026-12-06 a Sunday.
        val monday = java.time.LocalDate.of(2026, 11, 30).toEpochDay()
        assertEquals(WeeklyGauntlet.week(monday), WeeklyGauntlet.week(monday + 6))
        assertNotEquals(WeeklyGauntlet.week(monday), WeeklyGauntlet.week(monday - 1))
        assertEquals(monday, WeeklyGauntlet.firstDay(WeeklyGauntlet.week(monday + 3)))
    }

    @Test
    fun theGauntletIsTheSameEndlessRunForEveryone() {
        val week = 2970L
        val a = WeeklyGauntlet.forWeek(week)
        assertEquals(a, WeeklyGauntlet.forWeek(week))
        assertEquals(LevelMode.WEEKLY, a.mode)
        assertTrue(a.perks.isEmpty())
        assertEquals(1, a.modifiers.size)
        assertNotEquals("1-1", a.level.id)
        val g = BaseGame(WeeklyGauntlet.seed(week), a)
        assertTrue(g.spoilsEnabled)
        assertEquals(Int.MAX_VALUE, g.totalWaves)
        repeat(5) { clearWave(g) }
        assertEquals(g.boonOffer, BaseGame(WeeklyGauntlet.seed(week), a).also { h -> repeat(5) { clearWave(h) } }.boonOffer)
        assertTrue(g.boonOffer.isNotEmpty())
    }

    @Test
    fun theProfileKeepsTheBestWeeklyScore() {
        val p = PlayerProfile()
        val day = java.time.LocalDate.of(2026, 12, 4).toEpochDay()
        val week = WeeklyGauntlet.week(day)
        val setup = WeeklyGauntlet.forWeek(week)
        fun play(score: Int) = p.recordBattle(BattleResult(setup.level.id, LevelMode.WEEKLY, false, 0, score, 9, 40, 0, 0, 0, 3, day))
        assertTrue(play(900).newBest)
        assertFalse(play(400).newBest)
        assertEquals(900, p.weekly[week])
        assertTrue(p.modeUnlocked(setup.level, LevelMode.WEEKLY))
    }
}
