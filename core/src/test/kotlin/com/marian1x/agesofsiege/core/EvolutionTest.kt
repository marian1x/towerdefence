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

    @Test
    fun multiCityColoniesScaleWithEraAndPersist() {
        val camp = Campaign(77L, CampaignSettings())
        camp.base.res.add(Cost(100_000, 100_000, 100_000))

        // Find two explored passable empty tiles near home.
        val spots = ArrayList<Pair<Int, Int>>()
        for (y in 0 until World.H) for (x in 0 until World.W) {
            if (camp.canFoundColony(x, y).first) spots += x to y
            if (spots.size >= 3) break
        }
        assertTrue("Should find at least 2 valid colony tiles near capital", spots.size >= 2)

        val baseArmyCap = camp.base.armyCap()
        val (x1, y1) = spots[0]
        assertEquals(CommandResult.Ok, camp.foundColony(x1, y1, ColonyFocus.MILITARY))
        assertEquals(1, camp.evolution.colonies.size)
        assertEquals(baseArmyCap + 3, camp.base.armyCap())

        // Medieval era cap is 1 colony; second colony should be rejected until Gunpowder Era.
        val (x2, y2) = spots[1]
        assertFalse(camp.canFoundColony(x2, y2).first)

        // Upgrade first colony to level 2.
        val colId = camp.evolution.colonies[0].id
        assertTrue(camp.canUpgradeColony(colId).first)
        assertEquals(CommandResult.Ok, camp.upgradeColony(colId))
        assertEquals(2, camp.evolution.colonies[0].level)
        assertEquals(baseArmyCap + 6, camp.base.armyCap())

        // Advance to Gunpowder Era -> city cap rises to 2.
        placeStructures(camp, 5)
        camp.base.loadFrom(camp.base.toSave().copy(wave = 4))
        assertEquals(CommandResult.Ok, camp.advanceEra())
        assertTrue(camp.canFoundColony(x2, y2).first)
        assertEquals(CommandResult.Ok, camp.foundColony(x2, y2, ColonyFocus.RESEARCH))
        assertEquals(2, camp.evolution.colonies.size)
        assertTrue(camp.evolution.colonyResearchIncomeMult > 1.09f)

        // Save/load preserves colonies and bonuses.
        val json = camp.toSave().toJson()
        val restored = Campaign(77L, CampaignSettings())
        restored.loadFrom(CampaignSave.fromJson(json))
        assertEquals(2, restored.evolution.colonies.size)
        assertEquals(2, restored.evolution.colonies[0].level)
        assertEquals(ColonyFocus.RESEARCH, restored.evolution.colonies[1].focus)
        assertEquals(camp.base.armyCap(), restored.base.armyCap())
    }
}
