package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardsTest {
    private val everything = Loadout.of(Cards.all).copy(relic = null)

    private fun battle(id: String = "1-1", loadout: Loadout? = everything, gold: Float = 5000f) =
        BaseGame(7, BattleSetup(Levels.get(id)!!, loadout = loadout)).also { it.res.gold = gold }

    private fun BaseGame.run(seconds: Float): List<GameEvent> {
        val out = ArrayList<GameEvent>()
        repeat((seconds / BaseGame.DT).toInt()) {
            step()
            out += drainEvents()
        }
        return out
    }

    private fun BaseGame.foe(id: String, x: Float, y: Float, hp: Float = 10_000f): Enemy =
        Enemy(9000 + enemies.size, Content.enemy(id), x, y, hp, 0f).also { enemies += it }

    /** A plain road tile of level 1-1, away from the gate and the Keep. */
    private val roadX = 10
    private val roadY = 11

    // ------------------------------------------------------------ ownership

    @Test
    fun everyLevelOpensOneCard() {
        for (l in Levels.all) assertNotNull("${l.id} has no reward", Cards.rewardFor(l.id))
        assertEquals(Cards.all.size, Cards.all.map { it.id }.toSet().size)
        for (c in Cards.all) {
            assertTrue(c.name.isNotBlank())
            assertTrue(c.description.isNotBlank())
        }
    }

    @Test
    fun winsOpenCardsAndOldSavesGetTheirsRetroactively() {
        val p = PlayerProfile()
        assertEquals(Cards.starters.map { it.id }, p.ownedCards.map { it.id })
        assertTrue(p.unseenCards.isEmpty())
        val lost = p.recordBattle(BattleResult("1-1", LevelMode.NORMAL, false, 0, 10, 2, 4, 0, 0, 0, 2, 1))
        assertNull(lost.newCard)
        val won = p.recordBattle(BattleResult("1-1", LevelMode.NORMAL, true, 1, 10, 6, 4, 0, 0, 0, 2, 1))
        assertEquals("swordsman", won.newCard!!.id)
        assertEquals(listOf("swordsman"), p.unseenCards.map { it.id })
        val again = p.recordBattle(BattleResult("1-1", LevelMode.NORMAL, true, 3, 10, 6, 4, 0, 0, 0, 2, 1))
        assertNull("only the first win opens the card", again.newCard)

        val old = PlayerProfile.fromJson("""{"levels":{"1-1":{"stars":3},"1-2":{"stars":1},"1-3":{"stars":2}}}""")
        assertEquals(setOf("swordsman", "catapult", "frost"), old.unseenCards.map { it.id }.toSet())
        old.seenCards += old.unseenCards.map { it.id }
        assertTrue(PlayerProfile.fromJson(old.toJson()).unseenCards.isEmpty())
    }

    /** A player who wins every level in order always owns at least the gear the level was designed for. */
    @Test
    fun theCampaignPathNeverLosesGear() {
        val p = PlayerProfile()
        for (l in Levels.all) {
            val mine = Loadout.of(p.ownedCards)
            val setup = BattleSetup(l, loadout = mine)
            // Walls arrive with the catapult; the banner and repeater follow their old schedule.
            assertTrue("${l.id}: ${l.towers - setup.towers.toSet()} missing", setup.towers.containsAll(l.towers))
            assertTrue("${l.id}: abilities missing", setup.abilities.containsAll(l.abilities))
            p.record(l.id).stars = 1
        }
    }

    @Test
    fun sharedGearModesAndTheRealmNeverSeeTheCards() {
        val shared = battle(loadout = null)
        for (t in Content.arsenal) {
            assertFalse(t.id in shared.availableTowers())
            assertNotNull(shared.canPlace(t.id, roadX, roadY))
        }
        assertTrue(shared.availableTroops().isEmpty())
        assertTrue(shared.execute(Command.HireSquad("swordsman", roadX + 0.5f, roadY + 0.5f)) is CommandResult.Rejected)
        assertTrue(shared.execute(Command.CastAbility(Ability.METEOR, 5f, 5f)) is CommandResult.Rejected)
        val realm = BaseGame(1)
        assertFalse(realm.abilityAllowed(Ability.NOVA))
        assertTrue(realm.abilityAllowed(Ability.TAR))
        assertTrue(Content.arsenal.none { it.id in realm.availableTowers() })
        assertNull(DailyChallenge.forDay(20_000).loadout)
        assertNull(WeeklyGauntlet.forWeek(2900).loadout)
        assertNull(Lockstep.setup("1-1", 2)!!.loadout)
    }

    // ------------------------------------------------------------ weapons

    @Test
    fun spikesLieOnTheRoadAndNeverBlockIt() {
        val g = battle()
        assertEquals("Traps go on the road", g.canPlace("spikes", 10, 10))
        assertTrue(g.execute(Command.Place("spikes", roadX, roadY)) is CommandResult.Ok)
        assertFalse(g.isBlocked(roadX, roadY))
        val brute = g.foe("brute", roadX + 0.5f, roadY + 0.5f)
        val flyer = g.foe("harpy", roadX + 0.5f, roadY + 0.5f)
        g.step()
        assertEquals("spikes ignore armor", 26f, brute.maxHp - brute.hp, 0.01f)
        assertEquals(flyer.maxHp, flyer.hp, 0f)
        assertTrue(g.execute(Command.Sell(g.structureAt(roadX, roadY)!!.id)) is CommandResult.Ok)
        assertFalse(g.isBlocked(roadX, roadY))
    }

    @Test
    fun spikesWorkOnOpenFieldsWithoutClosingThePath() {
        val g = battle("1-3")
        val (x, y) = (4 until 9).firstNotNullOf { x -> (2 until 14).firstOrNull { g.canPlace("spikes", x, it) == null }?.let { x to it } }
        val before = g.flow.dist.copyOf()
        assertTrue(g.execute(Command.Place("spikes", x, y)) is CommandResult.Ok)
        assertTrue(before.contentEquals(g.flow.dist))
    }

    @Test
    fun lightningJumpsBetweenRaiders() {
        val g = battle()
        assertTrue(g.execute(Command.Place("storm", 10, 10)) is CommandResult.Ok)
        val row = (0 until 6).map { g.foe("raider", 8.5f + it * 0.8f, 11.5f) }
        val events = ArrayList<GameEvent>()
        while (events.none { it is GameEvent.Lightning }) { g.step(); events += g.drainEvents() }
        val bolt = events.filterIsInstance<GameEvent.Lightning>().first()
        assertEquals(4, bolt.points.size)
        val hurt = row.map { it.maxHp - it.hp }.filter { it > 0f }.sortedDescending()
        assertEquals(4, hurt.size)
        assertEquals(24f, hurt[0], 0.1f)
        assertTrue(hurt[3] < hurt[0] * 0.6f)
    }

    @Test
    fun onlyOneDragonAndItsFireShattersIce() {
        val g = battle()
        assertTrue(g.execute(Command.Place("dragon", 10, 10)) is CommandResult.Ok)
        assertEquals("Only 1 Dragon Tower per battle", (11 until 16).map { g.canPlace("dragon", it, 10) }.first { it != "Tile is occupied" })
        g.foe("harpy", 11.5f, 10.5f).slowTimer = 5f
        assertTrue(g.run(2f).any { it is GameEvent.Shatter })
        assertTrue(g.enemies.first().burnDps > 0f)
    }

    @Test
    fun bombardPunchesArmorButNotFlyers() {
        val g = battle()
        assertTrue(g.execute(Command.Place("bombard", 10, 10)) is CommandResult.Ok)
        val flyer = g.foe("harpy", 11.5f, 10.5f)
        assertTrue(g.run(1f).none { it is GameEvent.Shot })
        flyer.alive = false
        val brute = g.foe("brute", 9.5f, 11.5f)
        g.run(2f)
        assertTrue(brute.maxHp - brute.hp > 62f)
    }

    // ------------------------------------------------------------ skills

    @Test
    fun novaFreezesAndFireShatters() {
        val g = battle()
        val e = g.foe("raider", 8.5f, 11.5f)
        val boss = g.foe("warlord", 9f, 11.5f)
        assertTrue(g.execute(Command.CastAbility(Ability.NOVA, 8.5f, 11.5f)) is CommandResult.Ok)
        val x = e.x
        g.run(1f)
        assertEquals(x, e.x, 0f)
        g.run(0.5f)
        assertEquals("bosses thaw sooner", 0f, boss.frozenTimer, 0f)
        assertTrue(e.frozenTimer > 0f)
        g.execute(Command.CastAbility(Ability.METEOR, 8.5f, 11.5f))
        val events = g.run(1.3f)
        assertTrue(events.any { it is GameEvent.MeteorImpact })
        assertTrue(events.any { it is GameEvent.Shatter })
        assertTrue(e.hp < e.maxHp - 200f)
    }

    @Test
    fun rallyHornSpeedsUpEveryTower() {
        fun shots(rally: Boolean): Int {
            val g = battle()
            g.execute(Command.Place("archer", 10, 10))
            g.foe("ram", 9.5f, 11.5f, 100_000f)
            if (rally) g.execute(Command.CastAbility(Ability.RALLY, 0f, 0f))
            return g.run(9f).count { it is GameEvent.Shot }
        }
        assertTrue("${shots(true)} vs ${shots(false)}", shots(true) >= shots(false) * 1.25f)
    }

    // ------------------------------------------------------------ troops

    @Test
    fun squadsHoldTheRoadAndReplaceTheirFallen() {
        val g = battle()
        val hire = Command.HireSquad("swordsman", roadX + 0.5f, roadY + 0.5f)
        assertEquals("Troops guard the road", g.canPost(10.5f, 9.5f))
        val gold = g.res.gold
        assertTrue(g.execute(hire) is CommandResult.Ok)
        assertEquals(gold - Content.unit("swordsman").squadCost, g.res.gold, 0.01f)
        assertTrue("one squad per troop", g.execute(hire) is CommandResult.Rejected)
        val squad = g.squadOf("swordsman")!!
        assertEquals(3, squad.alive)
        val brute = g.foe("brute", 9.2f, 11.5f)
        g.run(3f)
        assertTrue("the brute is held", brute.engaged)
        brute.alive = false
        g.troops.first().alive = false
        g.run(1f)
        assertEquals(2, squad.alive)
        assertTrue(squad.nextReplacement > 0f)
        assertTrue(g.run(squad.def.respawnSeconds + 0.5f).any { it is GameEvent.SoldierArrived })
        assertEquals(3, squad.alive)
    }

    @Test
    fun squadsMoveAndTrain() {
        val g = battle()
        g.execute(Command.HireSquad("pikeman", roadX + 0.5f, roadY + 0.5f))
        val s = g.squadOf("pikeman")!!
        val cost = g.trainCost(s)!!
        val gold = g.res.gold
        assertTrue(g.execute(Command.TrainSquad(s.id)) is CommandResult.Ok)
        assertEquals(gold - cost, g.res.gold, 0.01f)
        assertEquals(s.def.hp * 1.5f, g.troops.first().maxHp, 0.01f)
        assertTrue(g.execute(Command.TrainSquad(s.id)) is CommandResult.Ok)
        assertTrue(g.execute(Command.TrainSquad(s.id)) is CommandResult.Rejected)
        assertTrue(g.execute(Command.MoveSquad(s.id, 6.5f, 11.5f)) is CommandResult.Ok)
        assertTrue(g.execute(Command.MoveSquad(s.id, 6.5f, 1.5f)) is CommandResult.Rejected)
        g.run(5f)
        for (t in g.troops) assertTrue(dist(t.x, t.y, 6.5f, 11.5f) < 1f)
    }

    @Test
    fun pikesStopRams() {
        fun damageTo(enemy: String): Float {
            val g = battle()
            g.execute(Command.HireSquad("pikeman", roadX + 0.5f, roadY + 0.5f))
            val e = g.foe(enemy, 9.6f, 11.5f)
            g.run(3f)
            return e.maxHp - e.hp
        }
        assertEquals(3f, damageTo("ram") / damageTo("brute"), 0.4f)
    }

    // ------------------------------------------------------------ determinism & balance

    @Test
    fun cardBattlesAreDeterministic() {
        val l = Levels.get("2-6")!!
        val a = TestBot.play(l, loadout = everything)
        val b = TestBot.play(l, loadout = everything)
        assertEquals(a.stateHash(), b.stateHash())
        assertEquals(a.outcome, b.outcome)
    }

    /** Prints how the simple bot does along the campaign with the cards a player owns at each point. */
    @Test
    fun cardsHelpButDoNotTrivialiseTheCampaign() {
        val p = PlayerProfile()
        val report = StringBuilder()
        val wins = HashMap<String, BaseGame>()
        for (l in Levels.all) {
            val g = TestBot.play(l, loadout = p.loadout())
            wins[l.id] = g
            report.append("${l.id} ${l.name}: ${g.outcome} wave ${g.wave}/${l.waveCount} leaks ${g.leaks} stars ${g.stars} gold ${g.res.gold.toInt()} troopKills ${g.stats.killsByTroop}\n")
            p.record(l.id).stars = 1
        }
        println(report)
        for (id in listOf("1-1", "1-2", "1-3", "1-4", "1-5")) assertEquals("$id\n$report", Outcome.WON, wins[id]!!.outcome)
        assertTrue(report.toString(), wins["3-6"]!!.stars < 3)
    }

    // ------------------------------------------------------------ choosing the army

    private fun veteran() = PlayerProfile().also { p -> for (l in Levels.all) p.record(l.id).stars = 3 }

    @Test
    fun armiesRespectTheLimitsAndKeepWalls() {
        val l = veteran().loadout()
        assertEquals(Loadout.MAX_WEAPONS, l.weapons.size)
        assertEquals(Loadout.MAX_SKILLS, l.skills.size)
        assertEquals(Loadout.MAX_TROOPS, l.troops.size)
        assertTrue("the first wave needs something cheap", l.weapons.any { Content.tower(it).cost.gold <= 80 })
        assertTrue("walls don't take a place", BattleSetup(Levels.get("3-6")!!, loadout = l).towers.contains("wall"))
    }

    @Test
    fun theChosenArmyIsRememberedAndChecked() {
        val p = veteran()
        assertNotNull(p.toggleGear(Cards.get("spikes")!!), "six weapons are already chosen")
        val out = p.equippedCards.first { it.kind == CardKind.WEAPON }
        assertNull(p.toggleGear(out))
        assertNull(p.toggleGear(Cards.get("spikes")!!))
        val back = PlayerProfile.fromJson(p.toJson())
        assertTrue("spikes" in back.loadout().weapons)
        assertFalse(out.id in back.loadout().weapons)
        // One weapon always stays.
        for (c in p.equippedCards.filter { it.kind == CardKind.WEAPON }.drop(1)) assertNull(p.toggleGear(c))
        assertNotNull(p.toggleGear(p.equippedCards.first { it.kind == CardKind.WEAPON }))
        p.autoGear()
        assertEquals(Loadout.MAX_WEAPONS, p.loadout().weapons.size)
    }

    @Test
    fun cardsThePlayerDoesNotOwnStayHome() {
        val p = PlayerProfile()
        assertNotNull(p.toggleGear(Cards.get("dragon")!!))
        p.gear = listOf("dragon", "archer")
        assertEquals(listOf("archer"), p.loadout().weapons)
    }

    @Test
    fun newCardsFillFreePlaces() {
        val p = PlayerProfile()
        assertNull(p.toggleGear(Cards.get("ballista")!!))
        p.record("1-1").stars = 1
        p.equipNew(p.unseenCards)
        assertEquals(listOf("swordsman"), p.loadout().troops)
        assertFalse("cards left home on purpose stay there", "ballista" in p.loadout().weapons)
    }

    @Test
    fun theBriefingWarnsAboutGaps() {
        val flyers = Levels.all.first { l -> l.enemyIds.any { Content.enemy(it).flying } }
        assertTrue(Loadout(listOf("catapult"), emptyList(), emptyList()).gaps(flyers).isNotEmpty())
        assertTrue(veteran().loadout().gaps(flyers).isEmpty())
    }
}
