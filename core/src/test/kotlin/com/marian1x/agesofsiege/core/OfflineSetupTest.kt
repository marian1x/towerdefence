package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSetupTest {
    private fun camp(tempo: RealmPace = RealmPace.FAST, lords: Int = 1, seed: Long = 123L) =
        Campaign(seed, CampaignSettings(tempo = tempo, lords = lords))

    /** Playing hours until a lord's Ark leaves. */
    private fun arkHours(c: Campaign, limit: Int): Float? {
        val dt = 0.5f
        for (i in 1..(limit * 3600 / dt).toInt()) {
            RivalStrategy.step(c, dt * c.settings.speed)
            if (c.rival.arkLaunched) return i * dt / 3600f
        }
        return null
    }

    @Test
    fun aLordNeedsAboutAsLongAsThePaceSays() {
        for (tempo in RealmPace.entries) {
            val hours = arkHours(camp(tempo), tempo.hours * 2)
            println("$tempo: $hours h")
            assertNotNull("$tempo", hours)
            assertTrue("$tempo takes $hours h", hours!! in tempo.hours * 0.6f..tempo.hours * 1.4f)
        }
    }

    @Test
    fun raidersGrowWithTheLengthOfTheGame() {
        fun strengthAt(tempo: RealmPace, wave: Int): Float {
            val c = camp(tempo)
            c.base.loadFrom(c.base.toSave().copy(wave = wave))
            return c.base.waveStrength
        }
        assertEquals(30f, strengthAt(RealmPace.FAST, 30), 0f)
        assertEquals(110f, strengthAt(RealmPace.VERY_SLOW, 110 * 28), 1f)
        for (tempo in RealmPace.entries) {
            assertTrue(strengthAt(tempo, 1) == 1f && strengthAt(tempo, 40) > strengthAt(tempo, 20))
            for (era in Era.entries) assertTrue("$tempo $era", strengthAt(tempo, tempo.waveFor(era.minWave)) >= era.minWave - 0.1f)
        }
        // Every fifth wave has a boss, also while the raiders are still weak.
        assertTrue(Content.waveComposition(5, 2).any { it.first == "warlord" })
    }

    @Test
    fun anAgeOfASlowGameIsBuiltInParts() {
        val c = camp(RealmPace.SLOW)
        c.base.res.add(Cost(1_000_000, 1_000_000, 1_000_000))
        val before = c.base.res.gold
        repeat(4) { assertEquals(CommandResult.Ok, c.advanceEra()) }
        assertEquals(Era.MEDIEVAL, c.evolution.era)
        assertEquals(4, c.evolution.works)
        assertFalse("the last part asks for waves and buildings", c.canAdvanceEra().first)
        assertEquals(450 * 8 * 4 / 5f, before - c.base.res.gold, 30f)
        val loaded = camp(RealmPace.SLOW).also { it.loadFrom(CampaignSave.fromJson(c.toSave().toJson())) }
        assertEquals(4, loaded.evolution.works)

        val free = (2 until 14).flatMap { y -> (2 until 18).map { x -> x to y } }
        for ((x, y) in free) if (c.builtStructureCount() < 4) c.base.execute(Command.Place("house", x, y))
        c.base.loadFrom(c.base.toSave().copy(wave = c.eraWave(Era.GUNPOWDER)))
        assertEquals(CommandResult.Ok, c.advanceEra())
        assertEquals(Era.GUNPOWDER, c.evolution.era)
        assertEquals(0, c.evolution.works)
    }

    @Test
    fun everyLordHasACapitalThatCanBeReached() {
        for (seed in 1L..25L) {
            val c = camp(lords = 5, seed = seed)
            assertEquals(5, c.lords.map { it.name }.toSet().size)
            assertEquals(5, c.lords.map { it.nature }.toSet().size)
            for (lord in c.lords) {
                val poi = c.world.pois.single { it.id == lord.capital }
                assertEquals(PoiKind.RIVAL_CAPITAL, poi.kind)
                assertEquals(lord, c.lordAt(poi.id))
                assertNotNull("seed $seed ${lord.name}", c.world.path(c.world.home.first, c.world.home.second, lord.homeX, lord.homeY))
                assertFalse(c.canFoundColony(lord.homeX, lord.homeY).first)
            }
            assertEquals(c.world.pois.size, c.world.pois.map { it.x to it.y }.toSet().size)
        }
    }

    @Test
    fun lordsFightEachOtherAndSurviveASave() {
        val c = camp(lords = 5)
        val news = ArrayList<String>()
        for (i in c.world.explored.indices) c.world.explored[i] = true
        repeat(3 * 3600) {
            RivalStrategy.step(c, 1f)
            news += c.base.drainEvents().filterIsInstance<GameEvent.Report>().map { it.text }
        }
        println(c.lords.map { "${it.name} ${it.nature} ${it.era} ark ${it.frontier.ark} land ${it.frontier.captured.size}" })
        println("raids ${news.count { "sends a raid" in it }}, wars ${news.count { "beat back" in it || " from " in it && "took" in it || "stormed" in it }}")
        assertTrue(c.lords.all { it.contact })
        assertTrue("wars: $news", news.any { "took a" in it && " from " in it || "stormed the capital of" in it })
        val held = c.lords.flatMap { it.frontier.captured }
        assertEquals("a place has one owner", held.size, held.toSet().size)

        val loaded = camp(lords = 5).also { it.loadFrom(CampaignSave.fromJson(c.toSave().toJson())) }
        assertEquals(c.lords, loaded.lords)
        repeat(300) { RivalStrategy.step(c, 1f); RivalStrategy.step(loaded, 1f) }
        assertEquals(c.lords, loaded.lords)
    }

    @Test
    fun aVassalLeavesTheOthersStanding() {
        val c = camp(lords = 3)
        val lord = c.lords[2]
        repeat(3) {
            c.expeditions += Expedition(it + 1, lord.capital, MutableList(200) { TroopData("knight", 220f, 600) }, listOf(0, 1), progress = 1f)
            c.step()
        }
        assertTrue(lord.vassal)
        assertEquals(1, c.lords.count { it.vassal })
        assertTrue(c.sendExpedition(mapOf("knight" to 1), lord.capital) is CommandResult.Rejected)
    }

    @Test
    fun paceAndLordsStayFixedInARunningRealm() {
        val c = camp(RealmPace.SLOW, lords = 4)
        c.updateSettings(CampaignSettings(difficulty = Difficulty.HARD))
        assertEquals(Difficulty.HARD, c.settings.difficulty)
        assertEquals(RealmPace.SLOW, c.settings.tempo)
        assertEquals(4, c.settings.lords)
        assertEquals(4, c.createNextGalaxy().lords.size)
    }
}
