package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvolutionTest {
    private fun placeStructures(camp: Campaign, count: Int) {
        var placed = 0
        for (y in 2 until 14) {
            for (x in 2 until 18) {
                if (placed >= count) return
                if (camp.base.execute(Command.Place("house", x, y)) == CommandResult.Ok) placed++
            }
        }
        assertEquals(count, placed)
    }

    @Test
    fun advancesThroughAllFiveErasAndScalesTowers() {
        val camp = Campaign(42L, CampaignSettings())
        assertEquals(Era.MEDIEVAL, camp.evolution.era)

        camp.base.res.add(Cost(100_000, 100_000, 100_000))
        assertEquals(CommandResult.Ok, camp.base.execute(Command.Place("archer", 5, 5)))
        val tower = camp.base.structures.values.first { it.defId == "archer" }
        val baseDmg = tower.towerDamage
        val baseRng = tower.towerRange

        // Cannot advance without meeting wave & structure milestones.
        assertFalse(camp.canAdvanceEra().first)

        // Build enough structures and reach late waves.
        placeStructures(camp, 16)
        camp.base.loadFrom(camp.base.toSave().copy(wave = 16))
        val restoredTower = camp.base.structures.values.first { it.defId == "archer" }

        // Advance Medieval -> Gunpowder -> Industrial -> Modern -> Cyberpunk.
        for (expected in listOf(Era.GUNPOWDER, Era.INDUSTRIAL, Era.MODERN, Era.CYBERPUNK)) {
            assertTrue("Should be able to advance to $expected", camp.canAdvanceEra().first)
            assertEquals(CommandResult.Ok, camp.advanceEra())
            assertEquals(expected, camp.evolution.era)
            assertEquals(expected, camp.base.era)
        }
        assertFalse(camp.canAdvanceEra().first)
        assertTrue(restoredTower.towerDamage > baseDmg * 2.4f)
        assertTrue(restoredTower.towerRange > baseRng * 1.2f)
        assertEquals("Pulse Laser Spire", EvolutionContent.structureName(Era.CYBERPUNK, "archer"))
        assertEquals("Hover Mech", EvolutionContent.unitName(Era.CYBERPUNK, "knight"))
    }

    @Test
    fun orbitalArkBuildsToStage5AndLaunchesNextGalaxy() {
        val camp = Campaign(99L, CampaignSettings())
        camp.base.res.add(Cost(500_000, 500_000, 500_000))
        // Cannot build Orbital Ark before Cyberpunk.
        assertFalse(camp.canBuildArkStage().first)

        placeStructures(camp, 16)
        camp.base.loadFrom(camp.base.toSave().copy(wave = 20))
        repeat(4) { assertEquals(CommandResult.Ok, camp.advanceEra()) }
        assertEquals(Era.CYBERPUNK, camp.evolution.era)

        // Construct all 5 stages of The Orbital Ark.
        for (stage in 1..5) {
            assertTrue("Stage $stage should be buildable", camp.canBuildArkStage().first)
            assertEquals(CommandResult.Ok, camp.buildArkStage())
            assertEquals(stage, camp.evolution.arkStage)
        }
        assertTrue(camp.evolution.arkLaunched)
        assertFalse(camp.canBuildArkStage().first)

        // Save/load preserves EvolutionState.
        val json = camp.toSave().toJson()
        val restored = Campaign(99L, CampaignSettings())
        restored.loadFrom(CampaignSave.fromJson(json))
        assertEquals(Era.CYBERPUNK, restored.evolution.era)
        assertEquals(5, restored.evolution.arkStage)
        assertEquals(1, restored.evolution.galaxy)

        // Embark to Galaxy 2 with permanent prestige production boost.
        val galaxy2 = restored.createNextGalaxy()
        assertEquals(2, galaxy2.evolution.galaxy)
        assertEquals(Era.MEDIEVAL, galaxy2.evolution.era)
        assertEquals(0, galaxy2.evolution.arkStage)
        assertTrue(galaxy2.evolution.prestigeProductionMult > 1.09f)
    }
}
