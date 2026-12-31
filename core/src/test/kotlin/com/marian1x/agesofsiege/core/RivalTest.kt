package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RivalTest {
    private fun camp(d: Difficulty, seed: Long = 123L) = Campaign(seed, CampaignSettings(difficulty = d))

    /** Seconds until [done], or null after [limit]. */
    private fun Campaign.until(limit: Int, done: (Rival) -> Boolean): Int? {
        for (s in 1..limit) {
            RivalStrategy.step(this, 1f)
            if (done(rival)) return s
        }
        return null
    }

    @Test
    fun aBetterRivalIsFasterAndReachesTheStars() {
        val times = Difficulty.entries.map { d ->
            val c = camp(d)
            val last = c.until(4 * 3600) { it.era == Era.CYBERPUNK }!!
            val left = last + c.until(4 * 3600) { it.arkLaunched }!!
            assertTrue("$d raids and settles on the way", c.rival.frontier.bases.size > 2 && c.rival.contact)
            last to left
        }
        assertTrue("$times", times.zipWithNext().all { (slow, fast) -> fast.first < slow.first && fast.second < slow.second })
        assertTrue("a normal game takes an evening: $times", times[1].second in 7200..11_000)
    }

    @Test
    fun aCleverRivalStrikesWhileTheArmyIsAway() {
        fun wait(d: Difficulty, away: Boolean): Int {
            val c = camp(d)
            c.rival.contact = true
            c.rival.raidTimer = 300f
            c.rival.army = 200f
            if (away) c.expeditions += Expedition(1, 0, MutableList(10) { TroopData("knight", 220f) }, listOf(0, 1))
            return c.until(1000) { it.frontier.raid != null }!!
        }
        assertEquals(wait(Difficulty.EASY, false), wait(Difficulty.EASY, true))
        assertTrue(wait(Difficulty.HARD, true) * 2 < wait(Difficulty.HARD, false))
    }

    @Test
    fun outpostsAreFoughtOver() {
        fun lost(d: Difficulty): Boolean {
            val c = camp(d)
            val camp = c.world.pois.first { it.kind == PoiKind.CAMP && c.world.path(c.world.rivalHome.first, c.world.rivalHome.second, it.x, it.y) != null }
            camp.cleared = true
            c.rival.contact = true
            c.rival.army = 500f
            c.rival.frontier.explored += c.world.idx(camp.x, camp.y)
            return c.until(1500) { camp.id in it.frontier.captured } != null
        }
        assertFalse(lost(Difficulty.EASY))
        assertTrue(lost(Difficulty.NORMAL))
        assertTrue(lost(Difficulty.HARD))
    }

    @Test
    fun stormingTheCapitalThrowsTheArkBack() {
        val c = camp(Difficulty.HARD)
        c.rival.frontier.age = Era.CYBERPUNK
        c.rival.frontier.ark = 3
        val capital = c.world.pois.first { it.kind == PoiKind.RIVAL_CAPITAL }
        fun storm() {
            c.expeditions += Expedition(1, capital.id, MutableList(200) { TroopData("knight", 220f, 600) }, listOf(0, 1), progress = 1f)
            c.step()
        }
        storm()
        assertEquals(1, c.rival.defeats)
        assertEquals(2, c.rival.frontier.ark)
        c.rival.frontier.ark = 5
        storm()
        assertEquals("an Ark that has left can't be stopped", 5, c.rival.frontier.ark)
    }

    @Test
    fun anOlderSaveGetsAWorkingRival() {
        val c = camp(Difficulty.NORMAL)
        c.rival.frontier.age = Era.MODERN
        val old = c.toSave().toJson().replaceFirst("\"frontier\":{", "\"frontier\":{\"research\":12.5,")
        val loaded = camp(Difficulty.NORMAL).also { it.loadFrom(CampaignSave.fromJson(old)) }
        assertEquals(6, loaded.rival.frontier.workshops)
        assertNotNull(loaded.until(3600) { it.era == Era.CYBERPUNK })
    }
}
