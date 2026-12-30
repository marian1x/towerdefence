package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.SavedStructure
import com.marian1x.agesofsiege.core.SiegeAction
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.TroopData
import com.marian1x.agesofsiege.core.WorldRules
import com.marian1x.agesofsiege.core.WorldTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SiegeServerTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 20_000 * WorldTime.DAY_MS
    private lateinit var worlds: WorldService
    private val pushed = ArrayList<Pair<String, NetMsg>>()
    private var requests = 0

    @Before
    fun open() {
        worlds = WorldService(folder.root.toPath()) { clock }
        worlds.push = { owner, msg -> pushed += owner to msg }
    }

    private fun CityState.grown(towers: Int, soldiers: Int): CityState {
        val game = CityRules.plan(copy(gold = 900 * CityRules.HOUR_MS))
        val spots = (13..19).flatMap { x -> (4..11).map { x to it } }.filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }.take(towers)
        return copy(structures = spots.map { (x, y) -> SavedStructure("archer", x, y, 1, 0, 0) }, troops = List(soldiers) { TroopData("swordsman", 90f) }, shieldMs = 0)
    }

    private fun ruler(name: String, towers: Int = 4, soldiers: Int = 10) {
        worlds.answer(name, name, null, "1")
        worlds.edit("1", name, calm = true) { it.copy(city = it.city.grown(towers, soldiers)) }
    }

    private fun send(name: String, order: CityOrder): CityView = worlds.answer(name, name, CityDo("request-${requests++}", order, "1"))
    private fun city(name: String) = worlds.answer(name, name, null, "1").city!!
    private fun target(from: String, name: String) = worlds.targets(from, "1").targets.first { it.name == name }

    /** Everybody marches at once; returns the battle as the phone saw it. */
    private fun fight(name: String, id: String): Pair<SiegeBattle, CityView> {
        val siege = city(name).siege!!
        val battle = SiegeBattle(siege.fort, siege.army)
        for (k in battle.kinds) while (battle.left(k) > 0) battle.act(SiegeAction.March(k, 0))
        assertNull(send(name, CityOrder.BeginSiege(id)).error)
        while (!battle.over) battle.step()
        clock += 4 * 60_000
        return battle to send(name, CityOrder.EndSiege(id, battle.moves, battle.game.tick))
    }

    @Test
    fun aSiegeIsDecidedOnTheServer() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", towers = 3)
        ruler("bob", towers = 3, soldiers = 0)
        ruler("eve")
        val ref = target("ann", "bob").ref
        assertTrue("nobody learns who is behind a city", "bob" !in ref)
        assertEquals("you can't attack yourself", setOf("bob", "eve"), worlds.targets("ann", "1").targets.mapTo(HashSet()) { it.name })

        assertNotNull(send("ann", CityOrder.OpenSiege("siege-0001", "nobody")).error)
        val view = send("ann", CityOrder.OpenSiege("siege-0001", ref))
        assertNull(view.error)
        assertEquals("the store of the other city stays a secret", 0, view.city!!.siege!!.fort.resources.gold)
        assertNotNull("one siege at a time", send("ann", CityOrder.OpenSiege("siege-0002", target("ann", "eve").ref)).error)
        assertTrue("nobody else may attack Bob now", worlds.targets("eve", "1").targets.none { it.name == "bob" })
        assertNotNull(send("eve", CityOrder.OpenSiege("siege-0003", ref)).error)

        val before = city("bob")
        pushed.clear()
        val (battle, end) = fight("ann", "siege-0001")
        assertNull(end.error)
        val entry = end.city!!.log.single()
        assertEquals(battle.damage, entry.damage)
        assertTrue("damage ${entry.damage}", entry.won)
        val after = city("bob")
        assertEquals(CityRules.at(before, clock).resources.gold - entry.loot.gold, after.resources.gold)
        assertEquals("Bob is told at once", "bob", pushed.last { it.second is CityView }.first)
        assertTrue(worlds.targets("eve", "1").shielded >= 1)

        // The same request again, a siege that is over, and another try right away: nothing more to win.
        assertNotNull(send("ann", CityOrder.EndSiege("siege-0001", battle.moves, battle.game.tick)).error)
        assertNotNull(send("ann", CityOrder.OpenSiege("siege-0004", ref)).error)
        assertEquals(entry, city("ann").log.single())

        // Everything is still there after a restart, and Bob strikes back although Ann is much stronger by now.
        worlds = WorldService(folder.root.toPath()) { clock }
        assertEquals(entry, city("ann").log.single())
        val told = city("bob").log.single()
        assertTrue(told.revenge)
        assertNull(send("bob", CityOrder.OpenSiege("siege-0005", told.ref, revenge = true)).error)
    }

    @Test
    fun inventedMovesWinNothing() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", soldiers = 0)
        ruler("bob", towers = 8)
        send("ann", CityOrder.OpenSiege("siege-0001", target("ann", "bob").ref))
        send("ann", CityOrder.BeginSiege("siege-0001"))
        // Soldiers Ann doesn't have, sent within a moment.
        val moves = List(150) { com.marian1x.agesofsiege.core.SiegeMove(0, SiegeAction.March("knight", it % 3)) }
        val end = send("ann", CityOrder.EndSiege("siege-0001", moves, 7200)).city!!
        assertNull(end.siege)
        assertTrue(end.log.single().let { !it.won && it.loot.total == 0 })
        assertTrue(city("bob").log.isEmpty())
    }

    @Test
    fun aiRulersLiveMakeRoomAndRespectShields() {
        worlds.create("Aurora", clock - 10 * WorldTime.DAY_MS, "", 100, WorldRules(), AiRules(count = 3, level = AiLevel.EASY, headStartDays = 2))
        repeat(4) { worlds.live(60_000) }
        fun ais() = worlds.ranking("1").filter { it.ai != null }
        assertEquals(3, ais().size)
        assertEquals("different names", 3, ais().map { it.name }.toSet().size)
        assertTrue("two days of work", ais().all { it.ai!!.nextMs > clock && it.city.structures.size >= 5 && it.city.wave > 1 })
        assertEquals(3, worlds.list("ann").worlds.single().ai)

        // A real player takes the place of the weakest AI, and is safe behind a shield for a week.
        worlds.answer("ann", "Ann", null, "1")
        worlds.live(60_000)
        assertEquals(2, ais().size)
        assertTrue(worlds.targets("ann", "1").targets.all { it.ai })
        repeat(12) { clock += 7 * CityRules.HOUR_MS; worlds.live(60_000) }
        assertTrue(city("ann").log.isEmpty())
        assertTrue("they go on by themselves", ais().all { it.city.wave > 5 })
        assertTrue("only real players are counted as players", worlds.briefs().keys == setOf("ann"))

        // The keeper sends them away.
        worlds.configure("1") { it.copy(ai = it.ai.copy(count = 0)) }
        repeat(3) { worlds.live(1000) }
        assertEquals(0, ais().size)
    }

    @Test
    fun aiRulersAttackAndAreAttacked() {
        worlds.create("Aurora", clock - 10 * WorldTime.DAY_MS, "", 100, WorldRules(), AiRules(count = 6, level = AiLevel.NORMAL, headStartDays = 4, makeRoom = false))
        repeat(7) { worlds.live(120_000) }
        repeat(30) { clock += 2 * CityRules.HOUR_MS; worlds.live(120_000) }
        val all = worlds.ranking("1")
        assertTrue("somebody attacked somebody", all.any { a -> a.city.log.any { it.attack } })
        assertTrue(all.all { it.city.siege == null })
        assertEquals("every attack is remembered on both sides", all.sumOf { a -> a.city.log.count { it.attack } }, all.sumOf { a -> a.city.log.count { !it.attack } })

        ruler("ann", towers = 12, soldiers = 20)
        val t = worlds.targets("ann", "1").targets.firstOrNull()
        if (t != null) {
            assertNull(send("ann", CityOrder.OpenSiege("siege-0001", t.ref)).error)
            assertNull(fight("ann", "siege-0001").second.error)
            assertTrue(city("ann").log.first().ai)
        }
        assertEquals("the season belongs to real players", "ann", worlds.finalePreview("1").heroes.single().name)
    }
}
