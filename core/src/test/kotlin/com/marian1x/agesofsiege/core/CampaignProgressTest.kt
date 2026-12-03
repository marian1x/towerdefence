package com.marian1x.agesofsiege.core

import org.junit.Assert.*
import org.junit.Test

class CampaignProgressTest {
    @Test
    fun storyCoversTheCampaignAndLinksEveryBattle() {
        assertTrue(CampaignStory.before("1-1")!!.contains("Border Watch"))
        for ((current, next) in Levels.all.zipWithNext()) {
            val story = CampaignStory.after(current.id)!!
            assertTrue(story.report.isNotBlank())
            assertEquals(story.lead, CampaignStory.before(next.id))
        }
        assertNotNull(CampaignStory.after("3-6"))
    }

    @Test
    fun crownCoinsBackfillExistingStarsAndPurchasesSurviveRestart() {
        val profile = PlayerProfile.fromJson("""{"levels":{"1-1":{"stars":2,"wins":1}}}""")
        fun win(stars: Int, mode: LevelMode = LevelMode.NORMAL) =
            BattleResult("1-1", mode, true, stars, 100, 4, 20, 0, 0, 0, 4, 1)
        assertEquals(140, profile.crownCoins)
        assertEquals(0, profile.recordBattle(win(2)).coinsGained)
        assertEquals(0, profile.recordBattle(win(3, LevelMode.DAILY)).coinsGained)
        assertEquals(20, profile.recordBattle(win(3)).coinsGained)
        assertTrue(profile.selectSkin(ArmorySlot.TOWERS, ArmorySkin.AMBER_TOWERS))
        assertTrue(profile.selectSkin(ArmorySlot.TOWERS, ArmorySkin.AMBER_TOWERS))
        assertFalse(profile.buyArmoryUpgrade(ArmoryUpgrade.MASONRY))
        assertEquals(40, profile.crownCoins)
        val loaded = PlayerProfile.fromJson(profile.toJson())
        assertEquals(40, loaded.crownCoins)
        assertEquals(ArmorySkin.AMBER_TOWERS, loaded.skin(ArmorySlot.TOWERS))
        assertTrue(loaded.selectSkin(ArmorySlot.TOWERS, null))
        assertNull(loaded.skin(ArmorySlot.TOWERS))
        assertTrue(loaded.selectSkin(ArmorySlot.TOWERS, ArmorySkin.AMBER_TOWERS))
        assertEquals(40, loaded.crownCoins)
    }

    @Test
    fun keepUpgradeSpendsResourcesAndPersistsAcrossRealmLoads() {
        val camp = Campaign(42L, CampaignSettings())
        camp.base.res.add(Cost(400, 400, 400))
        val health = camp.base.keepMaxHp
        val gold = camp.base.res.gold
        assertEquals(CommandResult.Ok, camp.upgradeKeep())
        assertEquals(2, camp.base.keep.level)
        assertEquals(health + 5, camp.base.keepMaxHp)
        assertEquals(gold - 180, camp.base.res.gold, 0.01f)
        camp.setArmory(ArmoryBonuses(towerRank = 1, troopRank = 1, keepRank = 1))
        assertEquals(health + 8, camp.base.keepMaxHp)
        assertEquals(1.06f, camp.base.armoryTroopDamage, 0.001f)
        val loaded = Campaign(42L, CampaignSettings()).also { it.loadFrom(CampaignSave.fromJson(camp.toSave().toJson())) }
        assertEquals(2, loaded.evolution.keepLevel)
        assertEquals(health + 5, loaded.base.keepMaxHp)
        loaded.setArmory(camp.armory)
        assertEquals(health + 8, loaded.base.keepMaxHp)
    }

    @Test
    fun rivalExploresConquersAndRaidsWithoutPlayerChangingEra() {
        val camp = Campaign(123L, CampaignSettings())
        var forwardRaid: RivalMarch? = null
        repeat(2100) {
            RivalStrategy.step(camp, 1f)
            if (camp.rival.frontier.raid?.origin in camp.rival.frontier.bases.keys.map(camp::rivalBaseName)) {
                forwardRaid = camp.rival.frontier.raid
            }
        }
        assertEquals(Era.MEDIEVAL, camp.evolution.era)
        assertEquals(Era.CYBERPUNK, camp.rival.era)
        assertTrue(camp.rival.frontier.explored.size > 200)
        assertTrue(camp.rival.contact)
        assertTrue(camp.rival.frontier.captured.isNotEmpty())
        assertTrue(camp.rival.frontier.bases.isNotEmpty())
        assertTrue(camp.rival.frontier.bases.keys.all { id -> camp.world.pois.first { it.id == id }.cleared })
        assertNotNull(forwardRaid)
        assertTrue(camp.base.pendingRivalUnits > 0)
        assertEquals(0, camp.evolution.outposts)
        val snapshot = camp.toSave()
        val loaded = Campaign(123L, CampaignSettings()).also { it.loadFrom(CampaignSave.fromJson(snapshot.toJson())) }
        assertEquals(snapshot.rival.frontier, loaded.rival.frontier)
        assertEquals(camp.base.pendingRivalUnits, loaded.base.pendingRivalUnits)
        repeat(50) {
            RivalStrategy.step(camp, 1f)
            RivalStrategy.step(loaded, 1f)
        }
        assertEquals(camp.rival, loaded.rival)
        assertEquals(camp.base.pendingRivalUnits, loaded.base.pendingRivalUnits)
        val site = camp.world.pois.first { it.id in camp.rival.frontier.bases }
        camp.world.reveal(site.x, site.y, 1)
        camp.base.returnTroops(List(80) { TroopData("knight", 220f, 600) })
        assertFalse(camp.canFoundColony(site.x, site.y).first)
        assertEquals(CommandResult.Ok, camp.sendExpedition(mapOf("knight" to 80), site.id))
        repeat(30 * (camp.etaSeconds(site.x, site.y)!! + 5)) { camp.step() }
        assertFalse(camp.rivalControls(site.id))
        assertTrue(site.cleared)
        assertTrue(camp.evolution.outposts > 0)
    }
}
