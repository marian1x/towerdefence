package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BurningTest {
    private val now = 1_000_000L
    private val hour = CityRules.HOUR_MS
    private var ids = 1L
    private fun item(kind: String, place: ItemPlace = ItemPlace.BAG, source: ItemSource = ItemSource.FOUND) = Item(ids++, kind, source, now, place)

    private fun city(towers: Int = 6): CityState {
        val city = CityRules.newCity(77, now).copy(gold = 100 * hour, wood = 100 * hour, stone = 100 * hour)
        val game = CityRules.plan(city.copy(gold = 9_000 * hour, wood = 9_000 * hour, stone = 9_000 * hour))
        val spots = (13..19).flatMap { x -> (4..11).map { x to it } }.filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }
        return city.copy(structures = spots.take(towers).map { (x, y) -> SavedStructure("archer", x, y, 1, 0, 0) })
    }

    private fun act(city: CityState, items: List<Item>, order: CityOrder) = ItemRules.order(city, items, order, now, { ids++ }) { 0.5 }

    private fun burned(city: CityState, kind: String, order: (Long) -> CityOrder): CityState {
        val jewel = item(kind)
        val out = act(city, listOf(jewel), order(jewel.id))
        assertNull(out.error)
        assertTrue("the jewel is gone", out.items.isEmpty())
        assertEquals(city.deeds.jewelsUsed + 1, out.city.deeds.jewelsUsed)
        return out.city
    }

    @Test
    fun aBlessingWorksForSomeHoursOnly() {
        val c = city()
        val blessed = burned(c, "ruby", CityOrder::Bless)
        assertTrue(blessed.blessed(Blessing.FURY))
        assertEquals(now + 6 * hour, blessed.blessedUntil(Blessing.FURY))
        val at = c.structures.first()
        fun damage(city: CityState) = CityRules.plan(city).structureAt(at.x, at.y)!!.towerDamage
        assertEquals(damage(c) * 1.25f, damage(blessed), 0.01f)
        val later = CityRules.at(blessed, now + 6 * hour)
        assertTrue(later.blessings.isEmpty())
        assertEquals(damage(c), damage(later), 0.001f)

        // Another one of the same kind makes it longer, up to a week; a great one lasts four times as long.
        val longer = burned(blessed, "great-ruby", CityOrder::Bless)
        assertEquals(now + 30 * hour, longer.blessedUntil(Blessing.FURY))
        assertEquals(1, longer.blessings.size)
        var long = longer
        repeat(6) { long = burned(long, "great-ruby", CityOrder::Bless) }
        assertEquals(now + BurnRules.LONGEST_MS, long.blessedUntil(Blessing.FURY))
        val ruby = item("ruby")
        assertNotNull(act(long, listOf(ruby), CityOrder.Bless(ruby.id)).error)

        assertEquals("a diamond gives everything", Blessing.entries.toSet(), burned(c, "diamond", CityOrder::Bless).blessings.map { it.kind }.toSet())
        val scale = item("scale")
        assertNotNull("an artifact doesn't burn", act(c, listOf(scale), CityOrder.Bless(scale.id)).error)
        val none = c.copy(rules = WorldRules(blessHours = 0, charges = 0))
        assertNotNull(act(none, listOf(ruby), CityOrder.Bless(ruby.id)).error)
        assertNotNull(act(none, listOf(ruby), CityOrder.Charge(ruby.id)).error)
        assertNotNull("only the server burns jewels", CityRules.order(c, CityOrder.Bless(ruby.id)).error)
    }

    @Test
    fun theHarvestEndsInTheMiddle() {
        val c = burned(city(), "emerald", CityOrder::Bless)
        val plain = city()
        assertEquals(CityRules.perHour(plain).gold * 2, CityRules.perHour(c).gold)
        val end = now + 10 * hour
        val once = CityRules.at(c, end)
        var steps = c
        var t = now
        while (t < end) { t = minOf(end, t + 777_777L); steps = CityRules.at(steps, t) }
        assertEquals("one step or many", once, steps)
        // Six hours count twice, four hours once.
        assertEquals(plain.gold + CityRules.perHour(plain).gold * 16 * hour, CityRules.at(c.copy(rules = c.rules.copy(storage = 100_000)), end).gold)
    }

    @Test
    fun theOtherBlessings() {
        val c = city().copy(troops = List(3) { TroopData("swordsman", 90f) })
        val strong = burned(c, "sapphire", CityOrder::Bless)
        assertEquals(SiegeRules.army(c).might * 1.25f, SiegeRules.army(strong).might, 0.001f)
        val safe = burned(c, "amethyst", CityOrder::Bless)
        assertEquals(CityRules.plan(c).keepMaxHp * 3 / 2, CityRules.plan(safe).keepMaxHp)
        assertEquals("the attackers meet it too", CityRules.plan(safe).keepMaxHp, CityRules.battlefield(SiegeRules.fort(safe)).keepMaxHp)
        val quick = burned(c, "topaz", CityOrder::Bless)
        assertEquals(MarchRules.travelMs(20, c) / 2, MarchRules.travelMs(20, quick))
        assertEquals(MarchRules.travelMs(20, c), MarchRules.travelMs(20, CityRules.at(quick, now + 7 * hour)))
    }

    @Test
    fun aRaidIsFoughtWithWhatItBeganWith() {
        val blessed = burned(city().copy(wave = 3), "ruby", CityOrder::Bless)
        val open = CityRules.order(CityRules.at(blessed, now + 6 * hour - 60_000), CityOrder.StartRaid("raid-0001")).city
        val live = CityBattle(open)
        while (!live.over) live.step()
        // The blessing is over when the phone reports, and the server still fights the same battle.
        val then = CityRules.at(open, now + 6 * hour + 120_000)
        val replay = CityRules.replay(then, live.commands)
        // The stores have grown meanwhile, so only the battle itself is compared.
        fun told(b: CityBattle) = listOf(b.game.tick, b.game.keepHp, b.game.stats.kills, b.won)
        assertEquals(told(live), told(replay))
        assertTrue("it was fought with the ruby", replay.game.structures.values.first { it.defId == "archer" }.towerDamage > CityRules.plan(city()).structures.values.first { it.defId == "archer" }.towerDamage)
        val done = CityRules.order(then, CityOrder.EndRaid("raid-0001", live.commands)).city
        assertTrue(CityRules.at(done, now + 7 * hour).blessings.isEmpty())
    }

    @Test
    fun threeBecomeABetterOne() {
        val c = city()
        val items = listOf(item("ruby"), item("ruby", ItemPlace.VAULT), item("ruby"), item("ruby", ItemPlace.MARKET), item("topaz"), item("topaz"))
        assertNotNull(act(c, items, CityOrder.Fuse("great-topaz")).error)
        assertNotNull("nobody fuses small ones", act(c, items, CityOrder.Fuse("ruby")).error)
        val out = act(c, items, CityOrder.Fuse("great-ruby"))
        assertNull(out.error)
        assertEquals(1, out.items.count { it.kind == "great-ruby" })
        assertEquals("the one on the market stays there", 1, out.items.count { it.kind == "ruby" })
        assertEquals(ItemSource.MADE, out.items.single { it.kind == "great-ruby" }.source)
        assertEquals(3, out.city.deeds.jewelsUsed)

        val great = listOf(item("great-ruby"), item("great-topaz", source = ItemSource.PURCHASED), item("great-emerald"))
        val diamond = act(c, great, CityOrder.Fuse("diamond")).items.single()
        assertEquals("diamond", diamond.kind)
        assertEquals("what was bought stays marked", ItemSource.PURCHASED, diamond.source)

        // A great jewel never breaks and fits where the small one does.
        val tower = c.structures.first().copy(power = 4)
        val full = c.copy(structures = listOf(tower))
        val ruby = item("great-ruby")
        val forged = ItemRules.order(full, listOf(ruby), CityOrder.Forge(ruby.id, ForgeSpot.STRUCTURE, tower.x, tower.y), now, { ids++ }) { 0.999 }
        assertTrue(forged.forged!!.held)
        assertEquals(5, forged.city.structures.single().power)
        for (j in Jewel.entries) assertEquals(j, Jewel.of(j.kind))
        for (j in Jewel.entries.take(5)) assertEquals(j, Jewel.greatOf(j).colour)
    }

    @Test
    fun theWeaponsOfTheKeepNeedCharges() {
        val c = city(1).copy(keepLevel = 3, wave = 3, keepArchers = 3, keepCannons = 3, charges = 0)
        fun fight(city: CityState, hunt: Boolean = false): Pair<CityBattle, CityState> {
            val open = CityRules.order(city, CityOrder.StartRaid("raid-0001", hunt)).city
            val battle = CityBattle(open)
            while (!battle.over) battle.step()
            return battle to CityRules.order(open, CityOrder.EndRaid("raid-0001", battle.commands)).city
        }
        val loaded = burned(c, "topaz", CityOrder::Charge)
        assertEquals(10, loaded.charges)
        val (silent, _) = fight(c)
        val (firing, after) = fight(loaded)
        assertTrue(firing.game.stats.kills > silent.game.stats.kills || firing.game.keepHp > silent.game.keepHp)
        assertEquals("one for every battle", 9, after.charges)
        assertEquals("a hunt costs nothing", 10, fight(loaded, hunt = true).second.charges)
        assertTrue("they fire for free where nobody needs charges", CityRules.battlefield(c.copy(rules = WorldRules(charges = 0))).keepLoaded)
        assertEquals(40, burned(c, "great-topaz", CityOrder::Charge).charges)
    }

    @Test
    fun helpInBattleIsPaidWithCharges() {
        val c = city(2).copy(keepLevel = 3, wave = 8, charges = 4)
        val open = CityRules.order(c, CityOrder.StartRaid("raid-0001")).city
        val battle = CityBattle(open)
        repeat(60) { battle.step() }
        val before = battle.game.troops.size
        assertEquals("Nothing is broken yet", battle.refusal(Charm.MEND))
        assertTrue(battle.act(Command.UseCharm(Charm.CALL)) is CommandResult.Ok)
        assertEquals(before + BurnRules.knights(3), battle.game.troops.size)
        assertTrue("four charges are enough for one", battle.act(Command.UseCharm(Charm.MEND)) is CommandResult.Rejected)
        while (!battle.over) battle.step()
        val out = CityRules.order(open, CityOrder.EndRaid("raid-0001", battle.commands))
        assertEquals(battle.game.stateHash(), out.battle!!.game.stateHash())
        assertEquals(1, out.city.charges)
        assertTrue("the knights were only guests", out.city.troops.isEmpty())
        assertTrue("not at home without a battle", CityRules.plan(c).execute(Command.UseCharm(Charm.MEND)) is CommandResult.Rejected)
    }

    @Test
    fun fallenWallsStandAgain() {
        val start = city(0).copy(keepLevel = 13, keepGem = 5, wave = 5, charges = 9, gold = 2_000 * hour, wood = 2_000 * hour, stone = 2_000 * hour)
        val game = CityRules.plan(start)
        val way = game.gates.flatMap { game.tracePathFrom(it.first, it.second).drop(3) }.map { it.first.toInt() to it.second.toInt() }
        // Walls beside the road, where the warlord can reach them.
        val spots = way.flatMap { (x, y) -> listOf(x to y - 1, x to y + 1) }.distinct().filter { it !in way && game.canPlace("wall", it.first, it.second) == null }.take(60)
        val open = CityRules.order(start.copy(structures = spots.map { (x, y) -> SavedStructure("wall", x, y, 1, 0, 0) }), CityOrder.StartRaid("raid-0001")).city
        val battle = CityBattle(open)
        val all = battle.game.structures.size
        // The warlord gets angry when he is hurt.
        while (!battle.over && battle.game.structures.size == all) {
            battle.step()
            for (e in battle.game.enemies) if (e.def.boss && !e.enraged) e.hp = minOf(e.hp, e.maxHp * 0.45f)
        }
        assertTrue("a wall was smashed, $all stood, ${spots.size} spots, tick ${battle.game.tick}, ${battle.game.keepHp} left, ${battle.game.stats.kills} killed, won ${battle.won}", battle.game.structures.size < all)
        val keep = battle.game.keepHp
        // He may stand in the gap at this moment: then the wall waits.
        repeat(90) { if (!battle.over) battle.step() }
        val gone = all - battle.game.structures.size
        assertTrue("the raid goes on", !battle.over)
        assertTrue(battle.act(Command.UseCharm(Charm.MEND)) is CommandResult.Ok)
        assertTrue("$gone were gone, ${all - battle.game.structures.size} are", all - battle.game.structures.size < gone)
        assertTrue(battle.game.keepHp >= minOf(keep, battle.game.keepMaxHp / 3))
    }

    @Test
    fun knightsJoinASiege() {
        val from = city(3).copy(troops = List(4) { TroopData("swordsman", 90f) }, charges = 5)
        val to = city(1)
        val open = SiegeRules.open(from, to, "siege-0001", "bob", "Bob", false, now)
        val battle = SiegeBattle(open.siege!!.fort, open.siege!!.army)
        assertEquals(0, battle.left("knight"))
        assertTrue(battle.act(SiegeAction.Call) is CommandResult.Ok)
        assertTrue(battle.act(SiegeAction.Call) is CommandResult.Rejected)
        assertEquals(BurnRules.knights(1), battle.left("knight"))
        assertEquals("nobody has marched yet", 0, battle.marched)
        for (k in battle.kinds) while (battle.left(k) > 0) battle.act(SiegeAction.March(k, 0))
        assertEquals(4 + SiegeRules.levies(1) + BurnRules.knights(1), battle.marched)
        while (!battle.over) battle.step()
        val again = SiegeRules.replay(open.siege!!, battle.moves, battle.game.tick)
        assertEquals(battle.game.stateHash(), again.game.stateHash())
        val done = SiegeRules.settle(open, to.copy(keepArchers = 1, charges = 7), again, "ann", "Ann", false, now)!!
        assertEquals(2, done.from.charges)
        assertEquals("the defender has fired", 6, done.to.charges)
        assertTrue("guests don't come home", done.from.troops.size <= 4)
        val poor = SiegeRules.open(from.copy(charges = 2), to, "siege-0002", "bob", "Bob", false, now).siege!!
        assertTrue(SiegeBattle(poor.fort, poor.army).act(SiegeAction.Call) is CommandResult.Rejected)
    }

    @Test
    fun theArkBurnsJewels() {
        val c = city().copy(era = Era.CYBERPUNK, keepLevel = 13, wave = 99, coins = 99_999, gold = 90_000 * hour, wood = 90_000 * hour, stone = 90_000 * hour)
        val step = SeasonRules.next(c)!!
        assertEquals(3, step.fuel)
        assertEquals("The Ark needs jewels as fuel", CityRules.order(c, CityOrder.BeginWork).error)
        assertEquals(26, BurnRules.fuelWanted(c))
        val full = burned(c, "great-amethyst", CityOrder::Fuel)
        assertEquals(4, full.fuel)
        val begun = CityRules.order(full, CityOrder.BeginWork)
        assertNull(begun.error)
        assertEquals("what is left stays in the tanks", 1, begun.city.fuel)
        assertEquals(22, BurnRules.fuelWanted(begun.city))
        val ruby = item("ruby")
        assertNotNull("too early", act(c.copy(era = Era.MODERN), listOf(ruby), CityOrder.Fuel(ruby.id)).error)
        assertNotNull("full", act(c.copy(fuel = 26), listOf(ruby), CityOrder.Fuel(ruby.id)).error)
        val free = c.copy(rules = WorldRules(arkFuel = 0))
        assertNull(CityRules.order(free, CityOrder.BeginWork).error)
        assertEquals(0, SeasonRules.next(c.copy(era = Era.MODERN))!!.fuel)
    }
}
