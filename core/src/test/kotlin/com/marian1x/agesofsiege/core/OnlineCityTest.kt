package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineCityTest {
    private val start = 1_000_000L
    private val minute = 60_000L
    private val hour = CityRules.HOUR_MS

    private fun CityState.done(order: CityOrder): CityState {
        val out = CityRules.order(this, order)
        assertNull("$order: ${out.error}", out.error)
        return out.city
    }

    private fun CityState.refused(order: CityOrder): String {
        val out = CityRules.order(this, order)
        assertNotNull("$order should be refused", out.error)
        assertEquals(this, out.city)
        return out.error!!
    }

    private fun CityState.later(ms: Long) = CityRules.at(this, updatedMs + ms)
    private fun rich(city: CityState = CityRules.newCity(77, start)) = city.copy(gold = 900 * hour, wood = 900 * hour, stone = 900 * hour)

    /** Free tiles where a tower covers the way from the gates to the Keep. */
    private fun spots(city: CityState, n: Int): List<Pair<Int, Int>> {
        val game = CityRules.plan(rich(city))
        return (13..19).flatMap { x -> (4..11).map { x to it } }
            .filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }.take(n)
    }

    private fun defended(towers: Int, level: Int = 1): CityState {
        val city = rich()
        val built = spots(city, towers).map { (x, y) -> SavedStructure("archer", x, y, level, 0, 0) }
        return city.copy(structures = built)
    }

    @Test
    fun buildingTakesTimeMoneyAndABuilder() {
        val city = CityRules.newCity(77, start)
        val (a, b, c) = spots(city, 3)
        val site = city.done(CityOrder.Build("house", a.first, a.second))
        assertEquals(city.resources.gold - Content.building("house").cost.gold, site.resources.gold)
        assertTrue(site.jobAt(a.first, a.second)!!.isSite)
        assertEquals("a building site earns nothing", CityRules.perHour(city), CityRules.perHour(site))
        assertTrue(site.refused(CityOrder.Build("house", a.first, a.second)).isNotEmpty())

        val busy = site.done(CityOrder.Build("archer", b.first, b.second))
        assertEquals("All builders are busy", busy.refused(CityOrder.Build("archer", c.first, c.second)))
        // Walls need no builder.
        assertEquals(3, busy.done(CityOrder.Build("wall", c.first, c.second)).structures.size)

        val done = busy.later(minute)
        assertTrue(done.jobs.isEmpty())
        assertTrue(CityRules.perHour(done).gold > CityRules.perHour(city).gold)

        // Cancelling a site gives everything back, tearing down a finished building only part of it.
        assertEquals(busy.resources + Content.tower("archer").cost, busy.done(CityOrder.Sell(b.first, b.second)).resources)
        val sold = done.done(CityOrder.Sell(b.first, b.second))
        assertEquals(done.resources + Content.tower("archer").cost * Content.SELL_REFUND, sold.resources)
    }

    @Test
    fun upgradesNeedTheKeepToKeepUp() {
        val city = defended(1)
        val s = city.structures.first()
        val up = city.done(CityOrder.Upgrade(s.x, s.y))
        assertEquals(1, up.structures.first().level)
        assertTrue(up.refused(CityOrder.Upgrade(s.x, s.y)).contains("already"))
        assertTrue(up.refused(CityOrder.Sell(s.x, s.y)).contains("builders"))
        val second = rich(up.later(CityRules.buildMs(up, "archer", 2)))
        assertEquals(2, second.structures.first().level)
        assertEquals("Upgrade the Keep to level 2 first", second.refused(CityOrder.Upgrade(s.x, s.y)))

        val stone = second.done(CityOrder.UpgradeKeep)
        assertEquals("The Keep is already being upgraded", stone.refused(CityOrder.UpgradeKeep))
        val keep2 = rich(stone.later(CityRules.keepMs(stone)))
        assertEquals(2, keep2.keepLevel)
        assertEquals(2, CityRules.plan(keep2).keep.level)
        val third = keep2.done(CityOrder.Upgrade(s.x, s.y)).later(CityRules.buildMs(keep2, "archer", 3))
        assertEquals(3, third.structures.first().level)
        val doctrine = rich(third).done(CityOrder.Specialize(s.x, s.y, TowerSpecialization.POWER))
        assertEquals(TowerSpecialization.POWER, doctrine.structures.first().specialization)
        assertEquals(900 - Content.specializationCost.gold, doctrine.resources.gold)
    }

    @Test
    fun everythingCanBePaidFromAFullStore() {
        fun fits(c: Cost, keep: Int, what: String) =
            assertTrue("$what costs $c", maxOf(c.gold, c.wood, c.stone) <= 1000 * keep)
        for (t in Content.towers) {
            fits(t.cost, 1, t.id)
            t.upgradeCosts.forEachIndexed { i, c -> fits(c, i + 1, "${t.id} ${i + 2}") }
        }
        for (b in Content.buildings) {
            fits(b.cost, 1, b.id)
            b.upgradeCosts.forEachIndexed { i, c -> fits(c, i + 1, "${b.id} ${i + 2}") }
        }
        val city = CityRules.newCity(7, 0)
        for (k in 1 until EvolutionContent.MAX_KEEP_LEVEL) fits(CityRules.keepCost(city.copy(keepLevel = k))!!, k, "Keep ${k + 1}")
        assertNull(CityRules.keepCost(city.copy(keepLevel = EvolutionContent.MAX_KEEP_LEVEL)))
    }

    @Test
    fun oneLongAbsenceEqualsManyShortVisits() {
        val rng = Rng(5)
        repeat(20) { round ->
            val base = CityRules.newCity(rng.nextInt(100_000).toLong(), start)
            val (a, b) = spots(base, 2)
            var city = base.done(CityOrder.Build("lumber", a.first, a.second))
            city = if (round % 2 == 0) city.done(CityOrder.Build("house", b.first, b.second)) else rich(city).done(CityOrder.UpgradeKeep)
            if (round % 5 == 0) city = city.copy(raid = CityRaid("raid-$round-x", city.updatedMs))
            val end = city.updatedMs + 9 * hour + rng.nextInt(1_000_000)
            var step = city
            while (step.updatedMs < end) step = CityRules.at(step, minOf(end, step.updatedMs + 1 + rng.nextInt(3_000_000)))
            assertEquals(CityRules.at(city, end), step)
            assertEquals("time never runs backwards", step, CityRules.at(step, start))
        }
    }

    @Test
    fun incomeStopsAtTheStoreButLootMayOverfillIt() {
        val week = CityRules.newCity(3, start).later(7 * 24 * hour)
        assertEquals(CityRules.storage(week), week.resources.gold)
        val loot = week.copy(gold = 1500 * hour)
        assertEquals(1500, loot.later(hour).resources.gold)
    }

    /** Plays a raid like a phone does: commands between ticks, at odd moments. */
    private fun fight(city: CityState): CityBattle {
        val battle = CityBattle(city)
        battle.game.structures.values.first { it.kind == StructureKind.TOWER }.let { battle.act(Command.SetPriority(it.id, TargetPriority.STRONG)) }
        while (!battle.over) {
            if (battle.game.tick % 97 == 0) battle.game.enemies.firstOrNull { it.alive }?.let { battle.act(Command.CastAbility(Ability.VOLLEY, it.x, it.y)) }
            battle.step()
            battle.game.drainEvents()
        }
        return battle
    }

    @Test
    fun theServersReplayIsTheSameBattle() {
        val city = defended(6).copy(troops = List(3) { TroopData("swordsman", Content.unit("swordsman").hp) }, wave = 4)
        val open = city.done(CityOrder.StartRaid("raid-0001"))
        assertEquals("Finish the raid first", open.refused(CityOrder.UpgradeKeep))
        val live = fight(open)
        assertTrue(live.commands.size > 2)
        val replay = CityRules.replay(open, live.commands)
        assertEquals(live.game.stateHash(), replay.game.stateHash())
        assertEquals(live.game.tick, replay.game.tick)

        val after = open.done(CityOrder.EndRaid("raid-0001", live.commands))
        val report = after.report!!
        assertEquals(live.won, report.won)
        assertTrue("six archers hold wave 4", report.won)
        assertEquals(5, after.wave)
        assertEquals(CityRules.raidCoins(open).toLong(), after.coins)
        assertEquals(18, CityRules.raidCoins(open))
        assertEquals(1, after.deeds.raidsWon)
        assertEquals(1, after.deeds.bestStreak)
        assertEquals(report.kills, after.deeds.kills)
        assertTrue(after.deeds.kills > 0 && report.ticks > 0 && after.deeds.closestCall in 1..100)
        assertEquals(1, after.heroRecord("Ann", start).joinedDay)
        assertEquals(open.resources.gold + report.gold, after.resources.gold)
        assertTrue(after.structures.sumOf { it.kills } > 0)
        assertNull(after.raid)
        assertTrue(after.refused(CityOrder.EndRaid("raid-0001", live.commands)).contains("already over"))
    }

    @Test
    fun aRaidCantBeCheated() {
        val open = defended(1).copy(wave = 12).done(CityOrder.StartRaid("raid-0002"))
        // Orders that aren't allowed in a raid, at impossible times, for things that don't exist.
        val forged = (0 until 900).map { RaidCommand(if (it % 3 == 0) -5 else it, if (it % 2 == 0) Command.Place("bombard", 15, 5) else Command.Recruit("knight")) }
        val honest = open.done(CityOrder.EndRaid("raid-0002", emptyList()))
        val cheated = open.done(CityOrder.EndRaid("raid-0002", forged))
        assertEquals(honest, cheated)
        assertFalse(cheated.report!!.won)
        assertEquals("the raid can be tried again", 12, cheated.wave)
        assertEquals(810, cheated.resources.gold)
        assertEquals(0, cheated.coins)
    }

    @Test
    fun runningAwayCountsAsALoss() {
        val open = defended(4).done(CityOrder.StartRaid("raid-0003"))
        val fled = open.done(CityOrder.EndRaid("raid-0003", emptyList(), retreat = true))
        assertFalse(fled.report!!.won)
        assertEquals(810, fled.resources.gold)
        val silent = open.later(CityRules.RAID_LIMIT_MS)
        assertNull(silent.raid)
        assertFalse(silent.report!!.won)
        assertEquals("a raid needs a finished tower", "Finish a tower first",
            CityRules.newCity(1, start).refused(CityOrder.StartRaid("raid-0004")))
    }

    @Test
    fun buildingSitesStayOutOfTheFight() {
        val city = defended(5)
        val spot = spots(city, 1).first()
        val s = city.structures[0]
        val open = city.done(CityOrder.Build("ballista", spot.first, spot.second)).done(CityOrder.Upgrade(s.x, s.y)).done(CityOrder.StartRaid("raid-0005"))
        assertEquals(5, CityBattle(open).game.towerCount)
        // The site is finished only after the raid, even if its time came during the battle.
        val during = open.later(5 * minute)
        assertEquals(2, during.jobs.size)
        val after = during.done(CityOrder.EndRaid("raid-0005", emptyList())).later(20 * minute)
        assertTrue(after.jobs.isEmpty())
        assertEquals(6, after.structures.size)
        assertEquals(2, after.structures.first { it.x == s.x && it.y == s.y }.level)
    }

    @Test
    fun soldiersNeedAFinishedBarracks() {
        val city = rich()
        val (x, y) = spots(city, 1).first()
        val site = city.done(CityOrder.Build("barracks", x, y))
        assertEquals("Build a Barracks first", site.refused(CityOrder.Recruit("swordsman")))
        val ready = site.later(minute).done(CityOrder.Recruit("swordsman"))
        assertEquals(1, ready.troops.size)
        assertEquals("Unknown soldier", ready.refused(CityOrder.Recruit("dragon")))
        assertEquals("Unknown building", ready.refused(CityOrder.Build("casino", 3, 3)))
        assertTrue(ready.refused(CityOrder.Build("archer", -4, 99)).isNotEmpty())
    }

    @Test
    fun everyWorldHasItsOwnNumbers() {
        val rules = WorldRules(buildSpeed = 200, income = 150, raidCoins = 300, builders = 1, storage = 3000, plunder = 50, startGold = 2000, startCoins = 7)
        val city = CityRules.newCity(77, start, rules)
        val normal = CityRules.newCity(77, start)
        assertEquals(2000, city.resources.gold)
        assertEquals(7L, city.coins)
        assertEquals(CityRules.perHour(normal).gold * 3 / 2, CityRules.perHour(city).gold)
        assertEquals(CityRules.buildMs(normal, "archer", 3), 2 * CityRules.buildMs(city, "archer", 3))
        assertEquals(3000, city.later(365 * 24 * hour).resources.gold)
        val (a, b) = spots(city, 2)
        val busy = city.done(CityOrder.Build("archer", a.first, a.second))
        assertEquals("All builders are busy", busy.refused(CityOrder.Build("archer", b.first, b.second)))
        val open = busy.later(minute / 2).done(CityOrder.StartRaid("raid-0006"))
        val fled = open.done(CityOrder.EndRaid("raid-0006", emptyList(), retreat = true))
        assertEquals(open.resources.gold - open.resources.gold / 2, fled.resources.gold)
        assertEquals(1, fled.deeds.raidsLost)
        // Nonsense from a form can't break a world.
        val wild = WorldRules(0, -5, -1, 99, 0, 400, -1, -1, -1, -1, -3, 0, 99).sane()
        assertTrue(wild.buildSpeed > 0 && wild.builders in 1..5 && wild.storage >= 1000 && wild.plunder <= 50 && wild.lateSpeed >= 100)
        assertEquals(WorldRules(), WorldRules().sane())
    }

    @Test
    fun latecomersCatchUpUntilTheirKeepIsStrong() {
        val opened = start - 8 * WorldTime.DAY_MS
        assertEquals(0, CityRules.newCity(77, start, WorldRules(), start - 6 * WorldTime.DAY_MS).fastKeep)
        assertEquals(0, CityRules.newCity(77, start, WorldRules(lateAfterDays = 0), opened).fastKeep)
        val late = CityRules.newCity(77, start, WorldRules(), opened)
        val usual = CityRules.newCity(77, start)
        assertTrue(late.hasFastStart)
        assertEquals(4 * CityRules.perHour(usual).gold, CityRules.perHour(late).gold)
        assertEquals(CityRules.keepMs(usual), 4 * CityRules.keepMs(late))
        assertEquals(9, late.heroRecord("Ann", opened).joinedDay)
        // The head start ends the moment the Keep is ready, however long nobody looks.
        val almost = CityRules.grant(late.copy(keepLevel = 2), 3000, 3000, 3000).done(CityOrder.UpgradeKeep)
        val ready = almost.keepJob!!.endsMs
        assertFalse(CityRules.at(almost, ready).hasFastStart)
        assertEquals(CityRules.at(CityRules.at(almost, ready), ready + hour), CityRules.at(almost, ready + hour))
    }

    @Test
    fun theKeeperOfTheServerCanHelpAndPunish() {
        val city = rich()
        assertEquals(1000, CityRules.grant(city, gold = 100).resources.gold)
        val fined = CityRules.grant(city.copy(coins = 30), gold = -5000, coins = -50)
        assertEquals(0, fined.resources.gold)
        assertEquals(0L, fined.coins)
        val (x, y) = spots(city, 1).first()
        val done = CityRules.finishWork(rich(city.done(CityOrder.Build("house", x, y))).done(CityOrder.UpgradeKeep))
        assertTrue(done.jobs.isEmpty())
        assertEquals(2, done.keepLevel)
    }

    @Test
    fun theShownBaseFollowsTheCityWithoutRebuildingIt() {
        val city = defended(3)
        val campaign = Campaign(city.seed, CampaignSettings())
        campaign.showCity(city, announce = false)
        assertTrue(campaign.base.drainEvents().isEmpty())
        val kept = city.structures[1]
        val id = campaign.base.structureAt(kept.x, kept.y)!!.id
        val changed = city.copy(
            keepLevel = 2, wave = 9,
            structures = listOf(kept.copy(level = 2, kills = 4)) + SavedStructure("house", city.structures[0].x, city.structures[0].y, 1, 0, 0),
            troops = listOf(TroopData("knight", Content.unit("knight").hp)),
        )
        campaign.showCity(changed, announce = true)
        val shown = campaign.base
        assertEquals(id, shown.structureAt(kept.x, kept.y)!!.id)
        assertEquals(2, shown.keep.level)
        assertEquals(changed.structures.toSet(), shown.toSave().structures.toSet())
        assertEquals(9, shown.wave)
        val events = shown.drainEvents()
        assertEquals(1, events.count { it is GameEvent.Built })
        assertEquals(1, events.count { it is GameEvent.Upgraded })
        assertEquals(1, events.count { it is GameEvent.TroopRecruited })
    }
}
