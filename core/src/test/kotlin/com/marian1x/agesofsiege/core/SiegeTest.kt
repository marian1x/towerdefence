package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiegeTest {
    private val hour = CityRules.HOUR_MS
    private val now = 40 * WorldTime.DAY_MS

    private fun city(seed: Long, towers: Int, level: Int = 1, soldiers: Int = 0, keep: Int = 2): CityState {
        val empty = CityRules.newCity(seed, now).copy(gold = 900 * hour, wood = 700 * hour, stone = 500 * hour, keepLevel = keep, shieldMs = 0)
        val game = CityRules.plan(empty)
        val spots = (13..19).flatMap { x -> (4..11).map { x to it } }.filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }.take(towers)
        return empty.copy(
            structures = spots.map { (x, y) -> SavedStructure("archer", x, y, level, 0, 0) },
            troops = List(soldiers) { TroopData(if (it % 3 == 0) "bowman" else "swordsman", 50f, xp = it) },
        )
    }

    private fun opened(from: CityState, to: CityState) = SiegeRules.open(from, to, "siege-0001", "bob", "Bob", ai = false, now = now)

    private fun play(siege: CitySiege, orders: Map<Int, List<SiegeAction>>): SiegeBattle {
        val battle = SiegeBattle(siege.fort, siege.army)
        for (a in orders[0].orEmpty()) battle.act(a)
        while (!battle.over) {
            battle.step()
            orders[battle.game.tick]?.forEach { battle.act(it) }
        }
        return battle
    }

    private val storm = mapOf(
        0 to List(8) { SiegeAction.March(SiegeRules.LEVY, 0) } + List(4) { SiegeAction.March("swordsman", 0) },
        150 to listOf(SiegeAction.Smoke(17f, 7f)),
        240 to List(9) { SiegeAction.March("swordsman", 2) } + List(6) { SiegeAction.March("bowman", 1) },
    )

    @Test
    fun theServerSeesTheSameBattleAsThePhone() {
        val from = opened(city(5, 4, soldiers = 12), city(6, 6))
        val siege = from.siege!!
        val live = play(siege, storm)
        assertTrue(live.moves.size > 12)
        val again = SiegeRules.replay(siege, live.moves, live.game.tick)
        assertEquals(live.damage, again.damage)
        assertEquals(live.game.tick, again.game.tick)
        assertEquals(live.game.stateHash(), again.game.stateHash())
        assertEquals(live.survivors(), again.survivors())
        assertTrue("somebody reached the Keep", live.damage > 0)

        // Orders beyond the army are simply ignored, and leaving early leaves less damage.
        val greedy = SiegeRules.replay(siege, live.moves + List(100) { SiegeMove(300, SiegeAction.March("knight", 0)) }, live.game.tick)
        assertEquals(live.damage, greedy.damage)
        assertTrue(SiegeRules.replay(siege, live.moves, 60).damage < live.damage)
    }

    @Test
    fun nothingMovesBeforeTheFirstSoldier() {
        val battle = SiegeBattle(SiegeRules.fort(city(6, 6)), SiegeRules.army(city(5, 4, soldiers = 6)))
        repeat(9000) { battle.step() }
        assertEquals(0, battle.game.tick)
        assertFalse(battle.over)
        assertTrue(battle.act(SiegeAction.Smoke(10f, 5f)) is CommandResult.Rejected)
        assertTrue(battle.act(SiegeAction.March("knight", 0)) is CommandResult.Rejected)
        assertTrue(battle.act(SiegeAction.March("swordsman", 7)) is CommandResult.Rejected)
        assertEquals(CommandResult.Ok, battle.act(SiegeAction.March("swordsman", 1)))
        repeat(9000) { battle.step() }
        assertTrue(battle.over)
        assertTrue("four minutes at most", battle.game.tick <= SiegeRules.MAX_TICKS)
        assertTrue("no raiders of the game join in", battle.game.enemies.isEmpty())
    }

    @Test
    fun smokeBlindsTowers() {
        val siege = opened(city(5, 4, soldiers = 12), city(6, 9, level = 3)).siege!!
        val towers = siege.fort.structures.map { it.x + 0.5f to it.y + 0.5f }
        val (x, y) = towers.maxBy { (ax, ay) -> towers.count { (bx, by) -> kotlin.math.hypot(ax - bx, ay - by) <= SiegeRules.SMOKE_RADIUS } }
        val levies = List(8) { SiegeAction.March(SiegeRules.LEVY, 0) }
        /** Shots of the towers within five seconds after the first one. */
        fun shots(smoke: Boolean): Int {
            val b = SiegeBattle(siege.fort, siege.army)
            levies.forEach { b.act(it) }
            while (b.game.events.none { it is GameEvent.Shot }) b.step()
            b.game.events.clear()
            if (smoke) assertEquals(CommandResult.Ok, b.act(SiegeAction.Smoke(x, y)))
            repeat(150) { b.step() }
            return b.game.events.count { it is GameEvent.Shot }
        }
        val clear = shots(smoke = false)
        val blind = shots(smoke = true)
        assertTrue("$blind of $clear shots", blind < clear)
    }

    @Test
    fun bothCitiesAgreeAfterwards() {
        val attacker = city(5, 4, level = 3, soldiers = 12, keep = 3).copy(shieldMs = now + 5 * hour)
        val defender = city(6, 3, soldiers = 3)
        val from = opened(attacker, defender)
        assertEquals("looking gives no shield away", attacker.shieldMs, from.shieldMs)
        val battle = play(from.siege!!, storm)
        assertTrue("damage ${battle.damage}", battle.won)
        val done = SiegeRules.settle(from, defender, battle, "ann", "Ann", fromAi = false, now = now + 60_000)!!

        val loot = done.entry.loot
        assertTrue(loot.gold in 1..defender.resources.gold / 5)
        assertEquals(defender.resources.gold - loot.gold, done.to.resources.gold)
        assertEquals(attacker.resources.gold + loot.gold, done.from.resources.gold)
        assertEquals(defender.resources.stone - loot.stone, done.to.resources.stone)
        assertTrue(done.from.coins > attacker.coins)
        assertEquals("a defender loses no buildings", defender.structures, done.to.structures)
        assertEquals("and no soldiers", defender.troops, done.to.troops)
        assertEquals(attacker.troops.size - done.entry.soldiersLost, done.from.troops.size)
        assertEquals(0L, done.from.shieldMs)
        assertEquals(now + 60_000 + 12 * hour, done.to.shieldMs)
        assertNull(done.from.siege)

        val told = done.to.log.single()
        assertTrue(!told.attack && told.won && told.revenge && told.ref == "ann")
        assertEquals(1, done.to.deeds.sacked)
        assertEquals(1, done.from.deeds.siegesWon)

        // Not again so soon; but the defender may strike back once, whatever the difference in strength.
        val later = now + 13 * hour
        assertNotNull(SiegeRules.refusal(done.from, done.to, "bob", later, revenge = false))
        val giant = done.from.copy(shieldMs = 0)
        assertNull(SiegeRules.refusal(done.to, giant, "ann", later, revenge = true))
        val back = SiegeRules.begin(SiegeRules.open(done.to, giant, "siege-0002", "ann", "Ann", false, later))
        assertFalse(SiegeRules.mayRevenge(back, "ann", later))
    }

    @Test
    fun aRepelledAttackCostsTheDefenderNothingMuch() {
        val attacker = city(5, 0, soldiers = 2, keep = 1)
        val defender = city(6, 12, level = 4, keep = 2)
        val from = opened(attacker, defender)
        val battle = play(from.siege!!, mapOf(0 to listOf(SiegeAction.March("bowman", 0))))
        assertFalse(battle.won)
        val done = SiegeRules.settle(from, defender, battle, "ann", "Ann", fromAi = true, now = now)!!
        assertEquals(1, done.from.troops.size)
        assertEquals(0, done.from.coins - attacker.coins)
        assertTrue("thanks for the defence", done.to.coins > defender.coins)
        assertEquals(1, done.to.deeds.defended)
        assertTrue(done.to.log.single().ai)
    }

    @Test
    fun theWeakAndTheShieldedAreLeftAlone() {
        val strong = city(5, 20, level = 4, soldiers = 20, keep = 5)
        val weak = city(6, 3)
        assertEquals("This ruler is too weak for you", SiegeRules.refusal(strong, weak, "bob", now, revenge = false))
        assertNull("the weak may try", SiegeRules.refusal(weak, strong, "ann", now, revenge = false))
        assertNull(SiegeRules.refusal(weak, city(7, 3), "eve", now, revenge = false))
        assertNotNull(SiegeRules.refusal(weak, city(7, 3).copy(shieldMs = now + 1), "eve", now, revenge = false))
        assertNotNull("a wrong claim of revenge changes nothing", SiegeRules.refusal(strong, weak, "bob", now, revenge = true))
        val peace = weak.copy(rules = weak.rules.copy(sieges = false))
        assertNotNull(SiegeRules.refusal(peace, city(7, 3), "eve", now, revenge = false))
        assertTrue("newcomers are safe for a week", SiegeRules.shielded(CityRules.newCity(9, now), now + 6 * WorldTime.DAY_MS))
        assertFalse(SiegeRules.shielded(CityRules.newCity(9, now), now + 8 * WorldTime.DAY_MS))
    }

    @Test
    fun aSiegeThatIsLeftOpenEndsByItself() {
        val from = opened(city(5, 4, soldiers = 5), city(6, 6))
        val soon = CityRules.at(from, now + 60_000)
        assertNotNull(soon.siege)
        assertNotNull("no building meanwhile", CityRules.order(soon, CityOrder.UpgradeKeep).error)
        val unseen = CityRules.at(from, now + SiegeRules.LIMIT_MS + 1)
        assertNull(unseen.siege)
        assertTrue("nobody marched, nothing happened", unseen.log.isEmpty() && unseen.deeds.siegesLost == 0)
        val begun = CityRules.order(soon, CityOrder.BeginSiege("siege-0001")).city
        val lost = CityRules.at(begun, now + SiegeRules.LIMIT_MS + 1)
        assertNull(lost.siege)
        assertTrue(lost.log.single().broken)
        assertEquals(1, lost.deeds.siegesLost)
        assertEquals("the soldiers come home", 5, lost.troops.size)
        // A phone can't decide such things on its own.
        assertNotNull(CityRules.order(soon, CityOrder.EndSiege("siege-0001", emptyList(), 0)).error)
        assertNotNull(CityRules.order(city(5, 4), CityOrder.OpenSiege("siege-0002", "bob")).error)
    }

    @Test
    fun messagesSurviveTheWire() {
        val from = opened(city(5, 4, soldiers = 5), city(6, 6))
        val list = TargetsList("1", 300, listOf(SiegeTarget("abc", "Bob", 3, ai = true)), shielded = 2)
        assertEquals(list, NetCodec.decode(NetCodec.encode(list)))
        val moves = listOf(SiegeMove(0, SiegeAction.March("levy", 1)), SiegeMove(40, SiegeAction.Smoke(3.5f, 9.25f)))
        val order = CityDo("request-1", CityOrder.EndSiege("siege-0001", moves, 99), "1")
        assertEquals(order, NetCodec.decode(NetCodec.encode(order)))
        val view = CityView("1", now, 0, from)
        assertEquals(view, NetCodec.decode(NetCodec.encode(view)))
    }
}
