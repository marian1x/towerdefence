package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretsTest {
    /** A player with [stars] campaign stars. */
    private fun player(stars: Int) = PlayerProfile().also { p ->
        var left = stars
        for (l in Levels.all) {
            p.record(l.id).stars = left.coerceIn(0, 3)
            left -= p.stars(l.id)
        }
    }

    private fun battle(id: String, relic: Relic? = null, gold: Float = 9000f): BaseGame {
        val setup = player(54).campaignSetup(Levels.get(id)!!, LevelMode.NORMAL)
        return BaseGame(7, setup.copy(loadout = setup.loadout!!.copy(relic = relic))).also { it.res.gold = gold }
    }

    private fun BaseGame.spots(id: String) = (0 until BaseGame.WIDTH * BaseGame.HEIGHT).asSequence()
        .map { it % BaseGame.WIDTH to it / BaseGame.WIDTH }.filter { (x, y) -> canPlace(id, x, y) == null }

    @Test
    fun everySecretIsReachableAndComplete() {
        assertEquals(6, Secrets.all.size)
        for (l in Secrets.all) {
            assertEquals(l, Levels.get(l.id))
            assertFalse("secret battles are not part of the campaign list", l in Levels.all)
            assertNotNull(Cards.rewardFor(l.id)!!.relic)
            assertTrue("${l.id} can't be reached", l.trial!!.starGate < Levels.all.size * 3)
            assertTrue("${l.id}: a gate is cut off", LevelMaps.connected(l.map.tiles, l.map.gates, l.map.keepX to l.map.keepY, l.roads))
            assertTrue("${l.id}: the army has a card that doesn't exist",
                l.trial.cards.size == l.trial.weapons.size + l.trial.skills.size + l.trial.troops.size)
            assertNull("nothing follows a secret battle", Levels.next(l.id))
            assertNull(CampaignStory.after(l.id))
            assertTrue(l.boardId(LevelMode.NORMAL), l.boardId(LevelMode.NORMAL).matches(Regex("[a-z0-9-]{3,48}")))
        }
        assertEquals(6, Secrets.all.map { Cards.rewardFor(it.id)!!.id }.toSet().size)
    }

    @Test
    fun campaignStarsOpenThemAndTheirOwnStarsDoNotCount() {
        val s1 = Levels.get("S1")!!
        assertFalse(player(s1.trial!!.starGate - 1).isUnlocked(s1))
        val p = player(s1.trial!!.starGate)
        assertTrue(p.isUnlocked(s1))
        assertFalse(p.isUnlocked(Levels.get("S6")!!))
        val before = p.totalStars
        val glory = p.gloryEarned
        val coins = p.crownCoins
        val r = p.recordBattle(BattleResult("S1", LevelMode.NORMAL, true, 3, 900, 10, 50, 0, 0, 1, 0, day = 1))
        assertEquals("HORN", r.newCard?.id)
        assertEquals(before, p.totalStars)
        assertTrue(p.gloryEarned >= glory + 3)
        assertEquals(coins + 160, p.crownCoins)
        assertFalse(p.modeUnlocked(s1, LevelMode.ENDLESS))
        assertTrue(p.modeUnlocked(s1, LevelMode.HEROIC))
    }

    @Test
    fun oneRelicGoesAlong() {
        val p = player(20)
        for (id in listOf("S1", "S2")) p.record(id).stars = 1
        assertNotNull("a relic is taken by itself", p.loadout().relic)
        val worn = p.equippedCards.first { it.kind == CardKind.RELIC }
        val other = p.ownedCards.first { it.kind == CardKind.RELIC && it.id != worn.id }
        assertNull("another relic takes its place", p.toggleGear(other))
        assertEquals(1, p.equippedCards.count { it.kind == CardKind.RELIC })
        assertEquals(other.relic, PlayerProfile.fromJson(p.toJson()).loadout().relic)
        assertNull("secret battles lend their own army", p.campaignSetup(Levels.get("S1")!!, LevelMode.NORMAL).loadout!!.relic)
    }

    @Test
    fun theirRulesHold() {
        val s1 = battle("S1")
        assertTrue(s1.availableTowers().isEmpty())
        assertEquals(4, s1.availableTroops().size)
        assertEquals(listOf("archer", "wall"), battle("S2").availableTowers())
        val s4 = battle("S4")
        repeat(6) { val (x, y) = s4.spots("archer").first(); assertTrue(s4.execute(Command.Place("archer", x, y)) is CommandResult.Ok) }
        assertEquals(null, s4.spots("archer").firstOrNull())
        s4.execute(Command.Sell(s4.structures.values.last().id))
        assertNotNull("a sold tower makes room", s4.spots("archer").firstOrNull())
        val last = battle("S6").level!!.waves.last()
        assertEquals("both kings come", 2, last.filter { it.enemyId == "warlord" }.sumOf { it.count })
        assertEquals("at different gates", 2, last.filter { it.enemyId == "warlord" }.map { it.gate }.toSet().size)
    }

    @Test
    fun relicsDoWhatTheySay() {
        fun tower(relic: Relic?): Pair<BaseGame, Structure> {
            val g = battle("3-1", relic)
            if (g.boonOffer.isNotEmpty()) g.execute(Command.ChooseBoon(g.boonOffer.first()))
            val (x, y) = g.spots("archer").first()
            g.execute(Command.Place("archer", x, y))
            return g to g.structures.values.last()
        }
        val (plain, t0) = tower(null)
        val (lantern, t1) = tower(Relic.LANTERN)
        assertEquals(t0.towerRange + 0.3f, t1.towerRange, 0.001f)
        assertTrue(lantern.boonOffer.isEmpty())
        val (hammer, t2) = tower(Relic.HAMMER)
        assertTrue(hammer.upgradeCost(t2)!!.gold < plain.upgradeCost(t0)!!.gold)
        assertEquals(plain.cooldownMax(Ability.VOLLEY) * 0.82f, battle("3-1", Relic.FEATHER).cooldownMax(Ability.VOLLEY), 0.01f)

        val crown = battle("3-1", Relic.CROWN)
        assertEquals(Spoils.OFFER_SIZE, crown.boonOffer.size)
        repeat(300) { crown.step() }
        assertEquals("the first wave waits for the choice", Phase.PREP, crown.phase)
        assertTrue(battle("1-1", Relic.CROWN).boonOffer.isEmpty())

        fun squad(relic: Relic?): Float {
            val g = battle("3-1", relic)
            val (x, y) = TestBot.route(g).map { it % BaseGame.WIDTH to it / BaseGame.WIDTH }.first { (x, y) -> g.canPost(x + 0.5f, y + 0.5f) == null }
            val id = g.availableTroops().first()
            g.execute(Command.HireSquad(id, x + 0.5f, y + 0.5f))
            return g.squadOf(id)!!.might
        }
        assertEquals(squad(null) * 1.2f, squad(Relic.HORN), 0.01f)
    }

    @Test
    fun sharedModesKnowNothingOfCardsAndRelics() {
        for (l in Levels.all) {
            val shared = BaseGame(5, BattleSetup(l, LevelMode.COOP, players = 2))
            assertEquals(0, shared.maxTowers)
            assertTrue(shared.boonOffer.isEmpty())
        }
        for (day in 0L..200L) assertFalse(DailyChallenge.forDay(day).level.secret)
        for (week in 0L..60L) assertFalse(WeeklyGauntlet.forWeek(week).level.secret)
    }
}
