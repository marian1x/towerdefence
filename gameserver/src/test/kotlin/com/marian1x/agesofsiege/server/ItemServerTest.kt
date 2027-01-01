package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Blessing
import com.marian1x.agesofsiege.core.CityBattle
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.ForgeSpot
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.SavedStructure
import com.marian1x.agesofsiege.core.SiegeAction
import com.marian1x.agesofsiege.core.SiegeBattle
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

class ItemServerTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 20_000 * WorldTime.DAY_MS
    private lateinit var worlds: WorldService
    private var requests = 0

    @Before
    fun open() {
        worlds = WorldService(folder.root.toPath()) { clock }
    }

    private fun CityState.grown(towers: Int, soldiers: Int): CityState {
        val game = CityRules.plan(copy(gold = 900 * CityRules.HOUR_MS))
        val spots = (13..19).flatMap { x -> (4..11).map { x to it } }.filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }.take(towers)
        return copy(structures = spots.map { (x, y) -> SavedStructure("archer", x, y, 1, 0, 0) }, troops = List(soldiers) { TroopData("swordsman", 90f) }, shieldMs = 0)
    }

    private fun ruler(name: String, towers: Int, soldiers: Int) {
        worlds.answer(name, name, null, "1")
        worlds.edit("1", name, calm = true) { it.copy(city = it.city.grown(towers, soldiers)) }
    }

    private fun give(name: String, vararg kinds: String) =
        worlds.edit("1", name, calm = true) { a -> a.copy(items = a.items + kinds.map { Item(worlds.itemId(), it, ItemSource.EVENT, clock) }) }

    private fun send(name: String, order: CityOrder, id: String = "request-${requests++}"): CityView = worlds.answer(name, name, CityDo(id, order, "1"))
    private fun look(name: String) = worlds.answer(name, name, null, "1")

    @Test
    fun raidersDropItemsThatWaitOnTheBattlefield() {
        worlds.create("Aurora", 0, "", 100, WorldRules(jewels = 100_000))
        ruler("ann", towers = 6, soldiers = 0)
        // Every raider has a chance of one in three here, so now and then a whole raid leaves nothing behind.
        fun raid(n: Int): Pair<CityBattle, CityView> {
            val battle = CityBattle(send("ann", CityOrder.StartRaid("raid-000$n")).city!!)
            while (!battle.over) battle.step()
            clock += 60_000
            return battle to send("ann", CityOrder.EndRaid("raid-000$n", battle.commands), "request-end$n")
        }
        var n = 1
        var (battle, end) = raid(n)
        while (end.items.isEmpty() && n < 9) raid(++n).let { battle = it.first; end = it.second }
        assertNull(end.error)
        assertTrue(end.items.isNotEmpty() && end.items.all { it.place == ItemPlace.GROUND && it.source == ItemSource.FOUND })
        assertEquals(end.items.map { it.kind }, end.city!!.report!!.finds)
        assertEquals("asking again brings nothing new", end.items, send("ann", CityOrder.EndRaid("raid-000$n", battle.commands), "request-end$n").items)
        val picked = send("ann", CityOrder.PickUp(end.items.first().id))
        assertNull(picked.error)
        assertEquals(end.items.size - 1, picked.items.count { it.place == ItemPlace.GROUND })
        // Everything survives a restart.
        worlds = WorldService(folder.root.toPath()) { clock }
        assertEquals(picked.items, look("ann").items)
    }

    @Test
    fun jewelsAreBurnedAndFused() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", towers = 2, soldiers = 0)
        give("ann", "ruby", "ruby", "ruby", "topaz", "emerald")
        fun jewel(kind: String) = look("ann").items.first { it.kind == kind }.id
        val fused = send("ann", CityOrder.Fuse("great-ruby"), "request-fuse")
        assertNull(fused.error)
        assertEquals(setOf("great-ruby", "topaz", "emerald"), fused.items.map { it.kind }.toSet())
        assertEquals("asking again makes no second one", fused.items, send("ann", CityOrder.Fuse("great-ruby"), "request-fuse").items)
        val great = jewel("great-ruby")
        val blessed = send("ann", CityOrder.Bless(great))
        assertEquals(clock + 24 * CityRules.HOUR_MS, blessed.city!!.blessedUntil(Blessing.FURY))
        assertNotNull("it is gone", send("ann", CityOrder.Bless(great)).error)
        assertEquals(10, send("ann", CityOrder.Charge(jewel("topaz"))).city!!.charges)
        assertNotNull("no Ark yet", send("ann", CityOrder.Fuel(jewel("emerald"))).error)
        worlds = WorldService(folder.root.toPath()) { clock }
        val after = look("ann").city!!
        assertEquals(10, after.charges)
        assertTrue(after.blessed(Blessing.FURY))
        clock += 25 * CityRules.HOUR_MS
        assertTrue(look("ann").city!!.blessings.isEmpty())
    }

    @Test
    fun aJewelIsUsedOnce() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", towers = 1, soldiers = 0)
        give("ann", "diamond", "diamond")
        val (a, b) = look("ann").items
        val s = look("ann").city!!.structures.single()
        val first = send("ann", CityOrder.Forge(a.id, ForgeSpot.STRUCTURE, s.x, s.y), "request-forge")
        assertTrue(first.forged!!.held)
        assertEquals(1, first.city!!.structures.single().power)
        val again = send("ann", CityOrder.Forge(a.id, ForgeSpot.STRUCTURE, s.x, s.y), "request-forge")
        assertEquals(1, again.city!!.structures.single().power)
        assertNotNull("the jewel is gone", send("ann", CityOrder.Forge(a.id, ForgeSpot.ARMY)).error)
        assertEquals(listOf(b.id), look("ann").items.map { it.id })
    }

    @Test
    fun victorsStealWhatIsNotInTheVault() {
        worlds.create("Aurora", 0, "", 100, WorldRules(theft = 100, jewels = 100_000))
        ruler("ann", towers = 3, soldiers = 40)
        ruler("bob", towers = 1, soldiers = 0)
        give("bob", "ruby", "scale")
        val ruby = look("bob").items.first { it.kind == "ruby" }
        val ref = worlds.targets("ann", "1").targets.single().ref
        clock = send("ann", CityOrder.March("march-0001", ref)).city!!.march!!.arriveMs
        val siege = send("ann", CityOrder.OpenSiege("siege-0001", ref)).city!!.siege!!
        val battle = SiegeBattle(siege.fort, siege.army)
        for (k in battle.kinds) while (battle.left(k) > 0) battle.act(SiegeAction.March(k, 0))
        while (!battle.over) battle.step()
        assertEquals(100, battle.damage)
        clock += 4 * 60_000
        val end = send("ann", CityOrder.EndSiege("siege-0001", battle.moves, battle.game.tick))
        assertEquals("ruby", end.city!!.log.single().stolen)
        assertTrue("the same ruby", end.items.any { it.id == ruby.id && it.place == ItemPlace.VAULT })
        assertNotNull("and an artifact", end.city!!.log.single().prize)
        assertEquals(2, end.items.size)
        val bob = look("bob")
        assertEquals(listOf("scale"), bob.items.map { it.kind })
        assertEquals("ruby", bob.city!!.log.single().stolen)
        assertNull("the prize is the attacker's secret", bob.city!!.log.single().prize)
    }

    @Test
    fun aiRulersUseTheirJewels() {
        worlds.create("Aurora", clock - 10 * WorldTime.DAY_MS, "", 100, WorldRules(jewels = 3_000), AiRules(count = 2, level = AiLevel.HARD, headStartDays = 3))
        repeat(4) { worlds.live(60_000) }
        val all = worlds.ranking("1")
        assertTrue(all.all { a -> a.items.none { it.place == ItemPlace.GROUND } })
        assertTrue("${all.map { it.city.deeds.jewelsUsed }}", all.sumOf { it.city.deeds.jewelsUsed } > 3)
        assertTrue(all.any { a -> a.city.structures.any { it.power + it.haste > 0 } || a.city.armor > 0 })
    }
}
