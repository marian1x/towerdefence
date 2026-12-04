package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoilsTest {

    private fun endless(id: String = "1-1", seed: Long = 11) =
        BaseGame(seed, BattleSetup(Levels.get(id)!!, LevelMode.ENDLESS))

    /** Calls the next wave and removes its raiders until it is cleared (no bounty, only the wave reward). */
    private fun clearWave(g: BaseGame) {
        assertEquals(CommandResult.Ok, g.execute(Command.StartWave))
        var guard = 0
        while (g.phase == Phase.ACTIVE && guard++ < 30 * 600) {
            for (e in g.enemies) e.alive = false
            g.step()
        }
        assertEquals(Phase.PREP, g.phase)
    }

    private fun clearWaves(g: BaseGame, n: Int): List<GameEvent> {
        val events = ArrayList<GameEvent>()
        repeat(n) {
            clearWave(g)
            events += g.drainEvents()
        }
        return events
    }

    @Test
    fun endlessOffersSpoilsEveryFiveWaves() {
        val g = endless()
        assertTrue(g.spoilsEnabled)
        val first = clearWaves(g, 4)
        assertTrue(first.none { it is GameEvent.SpoilsOffered })
        assertTrue(g.boonOffer.isEmpty())
        val offered = clearWaves(g, 1).filterIsInstance<GameEvent.SpoilsOffered>().single()
        assertEquals(5, offered.wave)
        assertEquals(Spoils.OFFER_SIZE, offered.options.size)
        assertEquals(offered.options, g.boonOffer)
        assertEquals(offered.options.size, offered.options.toSet().size)
    }

    @Test
    fun theNextWaveWaitsForTheChoice() {
        val g = endless()
        clearWaves(g, 5)
        val countdown = g.countdown
        repeat(30 * 60) { g.step() }
        assertEquals(Phase.PREP, g.phase)
        assertEquals(countdown, g.countdown)
        assertTrue(g.execute(Command.StartWave) is CommandResult.Rejected)

        val pick = g.boonOffer.first()
        val notOffered = Boon.entries.first { it !in g.boonOffer }
        assertTrue(g.execute(Command.ChooseBoon(notOffered)) is CommandResult.Rejected)
        assertEquals(CommandResult.Ok, g.execute(Command.ChooseBoon(pick)))
        assertEquals(1, g.boonStacks(pick))
        assertTrue(g.boonOffer.isEmpty())
        assertTrue(g.drainEvents().any { it is GameEvent.SpoilsChosen && it.boon == pick })
        // Only one pick per offer.
        assertTrue(g.execute(Command.ChooseBoon(pick)) is CommandResult.Rejected)
        g.step()
        assertTrue(g.countdown < countdown)
    }

    @Test
    fun offersAreDeterministicAndFitTheLevel() {
        val a = endless(seed = 42)
        val b = endless(seed = 42)
        clearWaves(a, 5)
        clearWaves(b, 5)
        assertEquals(a.boonOffer, b.boonOffer)
        // Level 1-1 only has Archers and Ballistas: no siege or frost boons.
        for (seed in 1L..40L) {
            val offer = Spoils.offer(seed, 5, Boon.entries.filter { it.towers.isEmpty() || "archer" in it.towers })
            assertFalse(Boon.BLACK_POWDER in offer)
            assertFalse(Boon.FROST_RUNES in offer)
        }
        // Different battles see different offers.
        val offers = (1L..12L).map { Spoils.offer(it, 5, Boon.entries) }.toSet()
        assertTrue(offers.size > 1)
    }

    @Test
    fun otherModesNeverOfferSpoils() {
        for (mode in listOf(LevelMode.NORMAL, LevelMode.HEROIC, LevelMode.DAILY)) {
            val g = BaseGame(3, BattleSetup(Levels.get("1-2")!!, mode))
            assertFalse(g.spoilsEnabled)
            clearWaves(g, 5)
            assertTrue(g.boonOffer.isEmpty())
        }
        assertFalse(BaseGame(3, BattleSetup(Levels.get("1-2")!!, LevelMode.ENDLESS, players = 2)).spoilsEnabled)
    }

    /** Forces a specific boon into the next offer by retrying seeds (offers are seeded). */
    private fun gameOffering(boon: Boon, id: String = "1-1"): BaseGame {
        for (seed in 1L..500L) {
            val g = endless(id, seed)
            clearWaves(g, 5)
            if (boon in g.boonOffer) return g
        }
        error("no seed offers $boon")
    }

    @Test
    fun towerBoonsRaiseDamageSpeedAndRange() {
        val g = gameOffering(Boon.FLETCHERS)
        g.res.gold = 5000f
        val (x, y) = freeTile(g)
        assertEquals(CommandResult.Ok, g.execute(Command.Place("archer", x, y)))
        val archer = g.structureAt(x, y)!!
        val damage = archer.towerDamage
        assertEquals(CommandResult.Ok, g.execute(Command.ChooseBoon(Boon.FLETCHERS)))
        assertEquals(damage * 1.15f, archer.towerDamage, 0.01f)
        // Towers built later get the boon too.
        val (x2, y2) = freeTile(g)
        assertEquals(CommandResult.Ok, g.execute(Command.Place("archer", x2, y2)))
        assertEquals(archer.towerDamage, g.structureAt(x2, y2)!!.towerDamage, 0.01f)

        val drums = gameOffering(Boon.WAR_DRUMS)
        drums.res.gold = 5000f
        val (dx, dy) = freeTile(drums)
        drums.execute(Command.Place("ballista", dx, dy))
        val ballista = drums.structureAt(dx, dy)!!
        val rate = ballista.towerFireRate
        drums.execute(Command.ChooseBoon(Boon.WAR_DRUMS))
        assertEquals(rate * 1.1f, ballista.towerFireRate, 0.001f)
    }

    @Test
    fun economyAndKeepBoons() {
        val chest = gameOffering(Boon.WAR_CHEST)
        val gold = chest.res.gold
        chest.execute(Command.ChooseBoon(Boon.WAR_CHEST))
        assertEquals(gold + Spoils.warChestGold(chest.wave), chest.res.gold, 0.01f)

        val bastion = gameOffering(Boon.BASTION)
        val max = bastion.keepMaxHp
        bastion.execute(Command.ChooseBoon(Boon.BASTION))
        assertEquals(max + 5, bastion.keepMaxHp)
        assertEquals(bastion.keepMaxHp, bastion.keepHp)

        val masons = gameOffering(Boon.MASONS)
        masons.res.gold = 5000f
        val (x, y) = freeTile(masons)
        masons.execute(Command.Place("archer", x, y))
        val tower = masons.structureAt(x, y)!!
        val cost = masons.upgradeCost(tower)!!.gold
        masons.execute(Command.ChooseBoon(Boon.MASONS))
        assertTrue(masons.upgradeCost(tower)!!.gold < cost)

        val taxes = gameOffering(Boon.WAR_TAXES)
        taxes.execute(Command.ChooseBoon(Boon.WAR_TAXES))
        taxes.drainEvents()
        clearWave(taxes)
        val cleared = taxes.drainEvents().filterIsInstance<GameEvent.WaveCleared>().single()
        assertEquals(Levels.get("1-1")!!.waveReward(cleared.wave) * 3 / 2, cleared.reward)
    }

    @Test
    fun maxedBoonsAreNoLongerOffered() {
        val g = endless()
        // A long run: always take the first option and check the caps hold.
        repeat(8) {
            clearWaves(g, Spoils.EVERY)
            assertTrue(g.boonOffer.isNotEmpty())
            for (b in g.boonOffer) assertTrue(g.boonStacks(b) < b.maxStacks)
            assertEquals(CommandResult.Ok, g.execute(Command.ChooseBoon(g.boonOffer.first())))
        }
        for ((b, n) in g.boons) assertTrue("$b over its cap", n <= b.maxStacks)
    }

    private fun freeTile(g: BaseGame): Pair<Int, Int> {
        for (y in 1 until BaseGame.HEIGHT - 1) for (x in 1 until BaseGame.WIDTH - 1) {
            if (g.canPlace("archer", x, y) == null) return x to y
        }
        error("no room")
    }
}
