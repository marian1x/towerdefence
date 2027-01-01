package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemsTest {
    private val now = 1_000_000L
    private val hour = CityRules.HOUR_MS
    private var ids = 1L
    private fun item(kind: String, place: ItemPlace = ItemPlace.BAG) = Item(ids++, kind, ItemSource.FOUND, now, place)

    private fun city(towers: Int = 6): CityState {
        val city = CityRules.newCity(77, now).copy(gold = 900 * hour, wood = 900 * hour, stone = 900 * hour)
        val game = CityRules.plan(city)
        val spots = (13..19).flatMap { x -> (4..11).map { x to it } }.filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }
        return city.copy(structures = spots.take(towers).map { (x, y) -> SavedStructure("archer", x, y, 1, 0, 0) } +
            spots.drop(towers).take(1).map { (x, y) -> SavedStructure("house", x, y, 2, 0, 0) })
    }

    private fun act(city: CityState, items: List<Item>, order: CityOrder, luck: Double = 0.0) = ItemRules.order(city, items, order, now, { ids++ }) { luck }

    @Test
    fun aJewelHoldsOrBreaksButTheTowerStays() {
        val c = city()
        val tower = c.structures.first()
        val ruby = item("ruby")
        val done = act(c, listOf(ruby), CityOrder.Forge(ruby.id, ForgeSpot.STRUCTURE, tower.x, tower.y))
        assertNull(done.error)
        assertEquals(1, done.city.structures.first().power)
        assertTrue(done.items.isEmpty())
        assertTrue(done.forged!!.held)

        val second = item("ruby")
        val broken = act(done.city, listOf(second), CityOrder.Forge(second.id, ForgeSpot.STRUCTURE, tower.x, tower.y), luck = 0.99)
        assertNull(broken.error)
        assertEquals("the tower keeps what it had", done.city.structures, broken.city.structures)
        assertTrue("only the jewel is gone", broken.items.isEmpty())
        assertFalse(broken.forged!!.held)

        // A diamond never breaks, and goes where the tower has less.
        val diamond = item("diamond")
        val sure = act(done.city, listOf(diamond), CityOrder.Forge(diamond.id, ForgeSpot.STRUCTURE, tower.x, tower.y), luck = 0.99)
        assertEquals(1 to 1, sure.city.structures.first().let { it.power to it.haste })

        val full = c.copy(structures = c.structures.map { it.copy(power = 5) })
        assertNotNull(act(full, listOf(second), CityOrder.Forge(second.id, ForgeSpot.STRUCTURE, tower.x, tower.y)).error)
        val house = c.structures.last()
        assertNotNull(act(c, listOf(second), CityOrder.Forge(second.id, ForgeSpot.STRUCTURE, house.x, house.y)).error)
        assertNotNull("somebody else's jewel", act(c, listOf(second), CityOrder.Forge(999_999, ForgeSpot.ARMY)).error)
        assertNotNull(CityRules.order(c, CityOrder.Forge(second.id, ForgeSpot.ARMY)).error)
    }

    @Test
    fun jewelsCount() {
        val c = city()
        val house = c.structures.last()
        val better = c.copy(structures = c.structures.map { if (it === house) it.copy(power = 5) else it.copy(power = 5, haste = 5) }, armor = 5, keepGem = 5)
        assertTrue(CityRules.perHour(better).gold > CityRules.perHour(c).gold)
        assertEquals(1250, CityRules.storage(better))
        assertTrue(SiegeRules.strength(better) > SiegeRules.strength(c))
        assertTrue(SiegeRules.army(better).might > SiegeRules.army(c).might)
        val a = CityRules.plan(c)
        val b = CityRules.plan(better)
        val at = c.structures.first()
        assertEquals(a.structureAt(at.x, at.y)!!.towerDamage * 1.3f, b.structureAt(at.x, at.y)!!.towerDamage, 0.01f)
        assertEquals(a.keepMaxHp + 20, b.keepMaxHp)
        assertEquals("nothing is lost on the way to the disk", better.structures, b.toSave().structures)
        // Selling and other orders keep the jewels of the other towers.
        val sold = CityRules.order(better, CityOrder.Sell(at.x, at.y))
        assertNull(sold.error)
        assertEquals(5, sold.city.structures.first().power)
    }

    @Test
    fun dropsAreVeryRareAndHuntsRarer() {
        val rng = Rng(9)
        val roll = { rng.nextFloat().toDouble() }
        val raiders = List(3000) { Kill("raider", 5f, 5f) }
        val first = (1..200).sumOf { ItemRules.finds(raiders, true, 100, roll = roll).size }
        assertTrue("about one in 1500, found $first in 200 times 3000", first in 320..480)
        val hunted = (1..200).sumOf { ItemRules.finds(raiders, false, 100, roll = roll).size }
        assertTrue("$hunted", hunted in 90..180)
        val lords = ItemRules.finds(List(3000) { Kill("warlord", -1f, 40f) }, true, 100, roll = roll)
        assertTrue("${lords.size}", lords.size in 750..950)
        assertTrue("they lie on the map", lords.all { it.x in 0f..26f && it.y in 0f..16f })
        assertTrue(lords.any { Artifact.of(it.kind) != null } && lords.any { Jewel.of(it.kind) != null })
        assertTrue("diamonds are the rarest", lords.count { it.kind == "diamond" } < lords.count { it.kind == "ruby" })
        assertTrue(ItemRules.finds(raiders, true, 0, roll = roll).isEmpty())
    }

    @Test
    fun theVaultKeepsThievesOut() {
        val c = city()
        var items = listOf(item("ruby", ItemPlace.GROUND), item("topaz", ItemPlace.GROUND), item("emerald", ItemPlace.GROUND), item("scale"))
        for (i in items.filter { it.place == ItemPlace.GROUND }) items = act(c, items, CityOrder.PickUp(i.id)).also { assertNull(it.error) }.items
        assertEquals("room for two at Keep level 1", 2, items.count { it.place == ItemPlace.VAULT })
        val open = items.single { it.place == ItemPlace.BAG && it.kind != "scale" }
        assertNotNull(act(c, items, CityOrder.Protect(open.id, true)).error)
        assertEquals(open, ItemRules.stolen(items, 100, 5) { 0.01 })
        assertNull("the Keep has to fall", ItemRules.stolen(items, 50, 5) { 0.03 })
        val out = act(c, items, CityOrder.Protect(items.first { it.place == ItemPlace.VAULT }.id, false)).items
        assertNull(act(c, out, CityOrder.Protect(open.id, true)).error)
        assertNull("artifacts can't be stolen", ItemRules.stolen(listOf(item("scale")), 100, 100) { 0.0 })
    }

    @Test
    fun artifactsBecomeWeaponsAndSkins() {
        val rich = city().copy(coins = 50_000, keepLevel = 3)
        val parts = listOf(item("scale"), item("seal"), item("gear"), item("scale"))
        assertNotNull("needs a higher Keep", act(rich.copy(keepLevel = 1), parts, CityOrder.ArmKeep(KeepWork.ARCHERS)).error)
        assertNotNull("needs coins", act(rich.copy(coins = 5), parts, CityOrder.ArmKeep(KeepWork.ARCHERS)).error)
        val archers = act(rich, parts, CityOrder.ArmKeep(KeepWork.ARCHERS))
        assertNull(archers.error)
        assertEquals(1, archers.city.keepArchers)
        assertEquals(47_500L, archers.city.coins)
        assertEquals(2, archers.items.size)
        val both = act(archers.city, archers.items, CityOrder.ArmKeep(KeepWork.CANNONS))
        assertNull(both.error)
        assertTrue(both.items.isEmpty())
        assertNotNull(act(both.city, both.items, CityOrder.GetSkin("skin-golden")).error)
        val skin = act(both.city, both.items, CityOrder.GetSkin("skin-marble"))
        assertNull(skin.error)
        val worn = act(skin.city, skin.items, CityOrder.WearSkin(skin.items.single().id))
        assertEquals("skin-marble", worn.city.keepSkin)
        assertEquals(ItemPlace.WORN, worn.items.single().place)
        val bare = act(worn.city, worn.items, CityOrder.WearSkin(0))
        assertNull(bare.city.keepSkin)
        assertEquals(ItemPlace.BAG, bare.items.single().place)
    }

    private fun raid(city: CityState): CityBattle {
        val battle = CityBattle(city)
        while (!battle.over) battle.step()
        return battle
    }

    @Test
    fun theKeepDefendsItself() {
        val bare = city(1).copy(keepLevel = 3, wave = 3, raid = CityRaid("raid-0001", now))
        val armed = bare.copy(keepArchers = 3, keepCannons = 3, charges = 10)
        val a = raid(bare)
        val b = raid(armed)
        assertTrue("${a.game.keepHp} and ${b.game.keepHp}", b.game.keepHp > a.game.keepHp)
        assertTrue(b.game.stats.kills > a.game.stats.kills || b.won)
        assertEquals("the same battle on the server", b.game.stateHash(), CityRules.replay(armed, b.commands).game.stateHash())
        val fort = SiegeRules.fort(armed)
        assertEquals(3, CityRules.battlefield(fort).keepCannons)
    }

    @Test
    fun aHuntCostsNothingAndPaysLittle() {
        val c = city().copy(wave = 5, troops = List(2) { TroopData("swordsman", Content.unit("swordsman").hp) })
        assertNotNull("nothing to hunt yet", CityRules.order(c.copy(wave = 1), CityOrder.StartRaid("raid-0001", hunt = true)).error)
        val open = CityRules.order(c, CityOrder.StartRaid("raid-0001", hunt = true)).city
        val live = raid(open)
        assertEquals(4, live.wave)
        assertTrue(live.won)
        val out = CityRules.order(open, CityOrder.EndRaid("raid-0001", live.commands))
        assertEquals(live.game.stats.kills, out.battle!!.fallen.size)
        assertEquals(5, out.city.wave)
        assertEquals(c.resources, out.city.resources)
        assertEquals(CityRules.huntCoins(c).toLong(), out.city.coins)
        assertTrue(CityRules.huntCoins(c) < CityRules.raidCoins(c))
        assertEquals(c.troops, out.city.troops)
        assertTrue(out.city.report!!.hunt)
        assertEquals(1, out.city.deeds.hunts)
        val fled = CityRules.order(open, CityOrder.EndRaid("raid-0001", emptyList(), retreat = true)).city
        assertEquals(c.resources, fled.resources)
        val forgotten = CityRules.at(open, open.raid!!.startMs + CityRules.RAID_LIMIT_MS)
        assertNull(forgotten.raid)
        assertTrue("nothing is plundered", forgotten.resources.gold >= c.resources.gold)
    }
}
