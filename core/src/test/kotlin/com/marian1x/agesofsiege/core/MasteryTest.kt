package com.marian1x.agesofsiege.core

import org.junit.Assert.*
import org.junit.Test

class MasteryTest {
    private fun loadout(level: Int, rank: Int = 1, cards: List<Card> = Cards.all) =
        Loadout.of(cards).copy(mastery = cards.associate { it.id to level }, rank = rank, relic = null)

    private fun battle(level: Int, id: String = "3-6", mode: LevelMode = LevelMode.NORMAL, gold: Float = 9000f) =
        BaseGame(7, BattleSetup(Levels.get(id)!!, mode, loadout = loadout(level))).also { it.res.gold = gold }

    private fun BaseGame.freeSpot(id: String): Pair<Int, Int> {
        for (y in 0 until BaseGame.HEIGHT) for (x in 0 until BaseGame.WIDTH) if (canPlace(id, x, y) == null) return x to y
        error("no room for $id")
    }

    private fun BaseGame.build(id: String): Structure {
        val (x, y) = freeSpot(id)
        assertEquals(CommandResult.Ok, execute(Command.Place(id, x, y)))
        return structureAt(x, y)!!
    }

    private fun result(won: Boolean, wave: Int, stars: Int = 0, mode: LevelMode = LevelMode.NORMAL, id: String = "1-1") =
        BattleResult(id, mode, won, stars, 100, wave, 10, 0, 0, 0, 3, 1)

    @Test
    fun levelsNeedMoreAndMorePoints() {
        assertEquals(1, Mastery.level(0))
        assertEquals(1, Mastery.level(24))
        assertEquals(2, Mastery.level(25))
        assertEquals(Mastery.MAX_LEVEL, Mastery.level(1_000_000))
        for (l in 2..Mastery.MAX_LEVEL) assertTrue(Mastery.xpFor(l) > Mastery.xpFor(l - 1))
        assertEquals(0f, Mastery.progress(25), 0.001f)
        assertEquals(1f, Mastery.progress(5000), 0.001f)
        for (r in 2..Commander.MAX_RANK) {
            assertEquals(r, Commander.rank(Commander.xpFor(r)))
            assertEquals(r - 1, Commander.rank(Commander.xpFor(r) - 1))
        }
    }

    @Test
    fun everyCardLearnsSomethingAtFiveAndTen() {
        for (c in Cards.all.filter { it.kind != CardKind.RELIC }) {
            val (five, ten) = Mastery.perksOf(c.id) ?: error("$c has no mastery perks")
            assertTrue(five.benefit.isNotBlank() && ten.benefit.isNotBlank())
            assertEquals("$c", c.kind == CardKind.WEAPON, five.traits != null && ten.traits != null)
            assertEquals(5, Mastery.nextPerk(c.id, 1)!!.first)
            assertEquals(10, Mastery.nextPerk(c.id, 5)!!.first)
            assertNull(Mastery.nextPerk(c.id, 10))
        }
    }

    @Test
    fun masteredWeaponsAreStronger() {
        for (c in Cards.all.filter { it.kind == CardKind.WEAPON && !Content.tower(it.id).isSupport }) {
            val fresh = battle(1).build(c.id)
            val mid = battle(4).build(c.id)
            val top = battle(10).build(c.id)
            assertNull(fresh.traits)
            assertEquals(c.id, fresh.towerDamage * 1.06f, mid.towerDamage, 0.01f)
            assertTrue(c.id, top.towerDamage >= fresh.towerDamage * 1.17f)
            assertNotNull(top.traits)
        }
        assertEquals(battle(1).build("catapult").towerSplash + 0.25f, battle(5).build("catapult").towerSplash, 0.001f)
        assertEquals(4, Content.tower("storm").chain + battle(5).build("storm").traits!!.extraTargets)
    }

    @Test
    fun masteryAddsUpWithTheSpecialization() {
        val g = battle(10)
        val s = g.build("archer")
        repeat(2) { g.execute(Command.Upgrade(s.id)) }
        val before = s.towerFireRate
        assertEquals(CommandResult.Ok, g.execute(Command.Specialize(s.id, TowerSpecialization.RAPID)))
        assertEquals(before * 1.15f, s.towerFireRate, 0.001f)
        assertEquals("Twin Volley", s.specProfile!!.name)
        assertEquals(1, s.traits!!.extraTargets)
        assertEquals(0.20f, s.traits!!.armorPierce, 0.001f)
    }

    @Test
    fun masteredBannersInspireMore() {
        fun aura(level: Int): Float {
            val g = battle(level)
            val a = g.build("archer")
            for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, -1 to 0)) {
                if (g.canPlace("banner", a.x + dx, a.y + dy) == null) {
                    g.execute(Command.Place("banner", a.x + dx, a.y + dy))
                    return a.auraDamage
                }
            }
            error("no room")
        }
        assertEquals(0.12f, aura(1), 0.0001f)
        assertTrue(aura(10) > 0.19f)
    }

    @Test
    fun masteredSkillsAndTroops() {
        val fresh = battle(1)
        val top = battle(10)
        for (a in Ability.entries) assertTrue("$a", top.cooldownMax(a) < fresh.cooldownMax(a) * 0.83f)
        val road = TestBot.route(top).map { it % BaseGame.WIDTH to it / BaseGame.WIDTH }.first { (x, y) -> top.canPost(x + 0.5f, y + 0.5f) == null }
        fun squad(g: BaseGame, id: String): Squad {
            assertEquals(CommandResult.Ok, g.execute(Command.HireSquad(id, road.first + 0.5f, road.second + 0.5f)))
            return g.squadOf(id)!!
        }
        for (u in listOf("swordsman", "bowman", "knight", "pikeman")) {
            val a = squad(fresh, u)
            val b = squad(top, u)
            assertEquals(u, a.size + 1, b.size)
            assertEquals(u, b.size, b.alive)
            assertTrue(u, b.might > a.might && b.toughness > a.toughness)
        }
        assertEquals(CommandResult.Ok, top.execute(Command.CastAbility(Ability.REINFORCE, 10f, 8f)))
        assertEquals(4, top.troops.count { it.summoned })
        assertEquals(CommandResult.Ok, top.execute(Command.CastAbility(Ability.VOLLEY, 10f, 8f)))
        assertEquals(2, top.volleys.size)
    }

    @Test
    fun battlesTeachTheCardsThatWereUsed() {
        val g = TestBot.play(Levels.get("1-2")!!, loadout = Loadout.of(PlayerProfile().ownedCards))
        assertTrue(g.stats.masteryPoints.getValue("archer") > 0)
        assertTrue(g.stats.masteryPoints.getValue(Ability.VOLLEY.name) >= Mastery.POINTS_CAST)
        val p = PlayerProfile()
        val out = p.recordBattle(result(false, 5), masteryPoints = g.stats.masteryPoints + ("dragon" to 50) + ("wall" to 9))
        assertEquals(g.stats.masteryPoints.getValue("archer"), p.masteryXp("archer"))
        assertEquals("cards that aren't owned learn nothing", 0, p.masteryXp("dragon"))
        assertTrue(out.mastery.any { it.card.id == "archer" })
        assertEquals(p.masteryXp("archer"), PlayerProfile.fromJson(p.toJson()).masteryXp("archer"))
    }

    @Test
    fun lostBattlesStillPay() {
        val p = PlayerProfile()
        val lost = p.recordBattle(result(false, 6)).commander!!
        assertEquals(40, lost.points)
        val won = p.recordBattle(result(true, 6, stars = 3)).commander!!
        assertTrue(won.points > 3 * lost.points)
        assertEquals(p.commanderXp, won.xpAfter)
        assertEquals("shared purse, no experience", 0, p.recordBattle(result(true, 6, 3, LevelMode.COOP), masteryPoints = mapOf("archer" to 99)).commander!!.points)
        assertEquals(0, p.masteryXp("archer"))
    }

    @Test
    fun oldSavesGetCreditForThePast() {
        val old = PlayerProfile.fromJson("""{"battlesWon":10,"levels":{"1-1":{"stars":3}},"towerKills":{"archer":90,"ballista":90000,"wall":3}}""")
        assertEquals(30, old.masteryXp("archer"))
        assertEquals("special effects are still earned by playing", 4, old.masteryLevel("ballista"))
        assertTrue(old.commanderRank > 1)
        val xp = old.commanderXp
        assertEquals(xp, PlayerProfile.fromJson(old.toJson()).commanderXp)
    }

    @Test
    fun rankPaysAtTheStartOfABattle() {
        val l = Levels.get("2-3")!!
        val base = BattleSetup(l, loadout = loadout(1)).startingGold
        assertEquals((base * 1.10f).toInt(), BattleSetup(l, loadout = loadout(1, rank = 11)).startingGold)
        assertEquals(l.startGold, BattleSetup(l).startingGold)
    }

    /** One choice halfway in campaign battles with the player's own cards; none in the tutorial or with shared gear. */
    @Test
    fun spoilsComeOnceHalfway() {
        fun offers(setup: BattleSetup): List<Int> {
            val g = BaseGame(3, setup)
            val at = ArrayList<Int>()
            while (g.outcome == null && g.time < 3000f) {
                if (g.phase == Phase.PREP && g.boonOffer.isEmpty()) g.execute(Command.StartWave)
                g.step()
                for (e in g.enemies.toList()) e.hp = 0.01f
                g.enemies.forEach { it.burnTimer = 1f; it.burnDps = 100f }
                for (ev in g.drainEvents()) if (ev is GameEvent.SpoilsOffered) {
                    at += ev.wave
                    assertEquals(3, ev.options.size)
                    assertEquals(CommandResult.Ok, g.execute(Command.ChooseBoon(ev.options.first())))
                }
            }
            assertEquals(Outcome.WON, g.outcome)
            return at
        }
        val l = Levels.get("2-3")!!
        assertEquals(listOf(l.waveCount / 2), offers(BattleSetup(l, loadout = loadout(1))))
        assertEquals(listOf(l.waveCount / 2), offers(BattleSetup(l, LevelMode.IRON, loadout = loadout(1))))
        assertTrue(offers(BattleSetup(l)).isEmpty())
        assertTrue(offers(BattleSetup(Levels.get("1-1")!!, loadout = loadout(1))).isEmpty())
    }

    @Test
    fun drilledSquadsGetTougher() {
        val g = battle(1)
        val road = TestBot.route(g).map { it % BaseGame.WIDTH to it / BaseGame.WIDTH }.first { (x, y) -> g.canPost(x + 0.5f, y + 0.5f) == null }
        g.execute(Command.HireSquad("knight", road.first + 0.5f, road.second + 0.5f))
        val s = g.squadOf("knight")!!
        val before = s.toughness
        s.drill = 0.25f
        assertEquals(before * 1.25f, s.toughness, 0.001f)
    }
}
