package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealmMapTest {
    @Test
    fun everyProvinceHasRoomAndRoads() {
        for (n in 0 until 60) {
            val p = Province(RealmMap.seed(12345L, n))
            assertEquals("province $n", RealmMap.PLOTS, p.plots.toSet().size)
            assertTrue("province $n has ${p.wilds.size} camps and ruins", p.wilds.size >= 5)
            for (cell in p.plots + p.wilds.map { p.world.idx(it.x, it.y) }) {
                assertNotNull("province $n", p.world.path(p.world.home.first, p.world.home.second, cell % World.W, cell / World.W))
            }
            assertNotNull(p.world.path(p.westGate % World.W, p.westGate / World.W, p.eastGate % World.W, p.eastGate / World.W))
        }
        val a = Province(99L)
        val b = Province(99L)
        assertEquals("phone and server see the same land", a.plots, b.plots)
        assertEquals(a.wilds, b.wilds)
        assertTrue(a.world.terrain.contentEquals(b.world.terrain))
    }

    @Test
    fun theArmyIsAwayAndComesBack() {
        val now = 50 * WorldTime.DAY_MS
        val city = CityRules.newCity(5, now).copy(troops = List(6) { TroopData("swordsman", 90f) })
        val away = MarchRules.leave(city, "march-0001", "bob", "Bob", 100_000, false, now)
        assertTrue(away.troops.isEmpty())
        assertEquals("an army on the road is still strength", SiegeRules.strength(city), SiegeRules.strength(away))
        val there = CityRules.at(away, now + 100_000)
        assertTrue(there.march!!.arrived(now + 100_000))
        // In one step or in many: the same.
        val late = now + 100_000 + MarchRules.WAIT_MS + 60_000
        var steps = away
        for (t in now..late step 7_000) steps = CityRules.at(steps, t)
        assertEquals(CityRules.at(away, late), CityRules.at(steps, late))
        assertEquals(6, CityRules.at(away, late).troops.size)
        // Called back half way.
        val back = CityRules.order(CityRules.at(away, now + 50_000), CityOrder.Recall("march-0001"))
        assertNull(back.error)
        assertEquals(now + 75_000, back.city.march!!.homeMs)
        assertNotNull(CityRules.order(back.city, CityOrder.Recall("march-0001")).error)
        assertNull(CityRules.at(back.city, now + 75_000).march)
    }

    @Test
    fun aMarchIsSeenInOneProvinceAtATime() {
        val m = MapMarch("m", "Ann", "Bob", 1, 2, a = 0.5f, b = 1f, leftMs = 1000, arriveMs = 2000)
        assertNull(m.place(1400))
        assertEquals(0.5f, m.place(1750)!!, 0.01f)
        assertEquals(1f, m.place(9000)!!, 0f)
        val home = m.copy(turnMs = 3000, homeMs = 3500)
        assertEquals(0.5f, home.place(3125)!!, 0.01f)
        assertNull(home.place(3400))
        assertNull(home.place(3600))
    }

    @Test
    fun campsGrowWithTheirLevel() {
        var last = 0
        for (level in 1..CityRules.MAX_KEEP) {
            val fort = Wilds.fort(PoiKind.CAMP, level, 77)
            assertEquals(fort, Wilds.fort(PoiKind.CAMP, level, 77))
            val s = SiegeRules.strength(fort)
            println("camp $level: strength $s, ${fort.structures.size} towers; ruins ${SiegeRules.strength(Wilds.fort(PoiKind.RUINS, level, 77))}")
            assertTrue("level $level", s > last)
            last = s
        }
        assertEquals(3 to 12, Wilds.parse(Wilds.ref(3, 12)))
        assertNull(Wilds.parse("wild-x"))
        assertNull(Wilds.parse("3261d421"))
    }
}
