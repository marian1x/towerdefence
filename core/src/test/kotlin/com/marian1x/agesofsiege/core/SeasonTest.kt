package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonTest {
    private val hour = CityRules.HOUR_MS
    private val day = WorldTime.DAY_MS
    private val start = 100 * day

    /** Rich, famous and strong enough for every work. */
    private fun ready(now: Long = start) = CityRules.newCity(7, now, worldStartMs = start).copy(
        gold = 90_000 * hour, wood = 90_000 * hour, stone = 90_000 * hour, coins = 100_000, keepLevel = CityRules.MAX_KEEP, wave = 200, fuel = 26,
    )

    private fun begin(city: CityState) = CityRules.order(city, CityOrder.BeginWork).also { assertNull(it.error) }.city

    @Test
    fun aSeasonTakesAboutHalfAYear() {
        var city = ready()
        val reached = LinkedHashMap<Era, Int>()
        var last = 0
        while (SeasonRules.next(city) != null) {
            city = begin(city.copy(gold = 90_000 * hour, wood = 90_000 * hour, stone = 90_000 * hour))
            assertEquals("Your scholars are still at work", CityRules.order(city, CityOrder.BeginWork).error)
            city = CityRules.at(city, city.work!!.endsMs)
            assertNull(city.work)
            assertTrue("every step is progress", SeasonRules.progress(city) > last)
            last = SeasonRules.progress(city)
            reached.getOrPut(city.era) { WorldTime.day(start, city.updatedMs) }
        }
        assertEquals(SeasonRules.steps, last)
        assertEquals(SeasonRules.ARK_STAGES, city.ark)
        assertTrue("the last age on day ${reached[Era.CYBERPUNK]}", reached.getValue(Era.CYBERPUNK) in 95..125)
        val launch = WorldTime.day(start, city.updatedMs)
        assertTrue("the Ark on day $launch", launch in 145..185)
        assertNotNull(CityRules.order(city, CityOrder.BeginWork).error)
    }

    @Test
    fun aWorkHasItsPriceAndItsReward() {
        val poor = CityRules.newCity(7, start)
        val step = SeasonRules.next(poor)!!
        assertEquals("The Keep must reach level ${step.keepLevel} first", CityRules.order(poor, CityOrder.BeginWork).error)
        assertEquals("Win ${step.raids} raids first", CityRules.order(poor.copy(keepLevel = 3), CityOrder.BeginWork).error)
        assertEquals("Not enough resources", CityRules.order(poor.copy(keepLevel = 3, wave = 99), CityOrder.BeginWork).error)

        val rich = ready().copy(keepLevel = 3)
        val busy = begin(rich)
        assertEquals(rich.resources.gold - step.cost.gold, busy.resources.gold)
        assertEquals(rich.coins - step.coins, busy.coins)
        // One long absence or a visit every hour: the same city.
        val built = CityRules.order(poor.copy(keepLevel = 3, gold = 900 * hour), CityOrder.Build("house", 4, 4)).city.copy(work = busy.work)
        val once = CityRules.at(built, start + 5 * day)
        var often = built
        for (h in 1..120) often = CityRules.at(often, start + h * hour)
        assertEquals(once, often)
        assertEquals(1, once.works)
        assertTrue(CityRules.perHour(once).gold > CityRules.perHour(once.copy(works = 0)).gold)

        val gunpowder = CityRules.at(begin(rich.copy(works = 4, keepLevel = 4)), start + 30 * day)
        assertEquals(Era.GUNPOWDER, gunpowder.era)
        assertEquals(0, gunpowder.works)
        assertTrue(CityRules.storage(gunpowder) > CityRules.storage(rich))
    }

    @Test
    fun latecomersLearnFromTheOthers() {
        val first = SeasonRules.next(ready())!!
        val half = ready().copy(knowledge = 1)
        val quarter = ready().copy(knowledge = 3)
        assertEquals(first.cost.gold / 2, SeasonRules.next(half)!!.cost.gold)
        assertEquals(SeasonRules.workMs(ready(), first) / 4, SeasonRules.workMs(quarter, SeasonRules.next(quarter)!!))
        val late = CityRules.newCity(7, start + 90 * day, worldStartMs = start, knowledge = 3)
        assertEquals(9, late.fastKeep)
        assertTrue(late.hasFastStart)
        assertEquals(0, CityRules.newCity(7, start + day, worldStartMs = start).fastKeep)
    }

    @Test
    fun everyAgeAllowsAHigherKeep() {
        val city = ready().copy(keepLevel = 5)
        assertEquals("The next age allows a higher Keep", CityRules.order(city, CityOrder.UpgradeKeep).error)
        assertNull(CityRules.order(city.copy(era = Era.GUNPOWDER), CityOrder.UpgradeKeep).error)
        assertEquals("The Keep is at its highest level", CityRules.order(ready().copy(era = Era.CYBERPUNK), CityOrder.UpgradeKeep).error)
        for (n in 1 until CityRules.MAX_KEEP) {
            assertTrue(CityRules.maxBuildings(n + 1) > CityRules.maxBuildings(n))
            val here = ready().copy(keepLevel = n, era = Era.CYBERPUNK)
            assertTrue("a Keep of level $n can hold the price of the next", CityRules.keepCost(here)!!.gold <= CityRules.storage(here.copy(era = Era.entries[(n - 4).coerceIn(0, 8) / 2])))
        }
    }

    @Test
    fun everyWorkFitsIntoTheStore() {
        var city = ready()
        while (true) {
            val step = SeasonRules.next(city) ?: break
            assertTrue("${step.name} needs a Keep that this age allows", step.keepLevel <= CityRules.maxKeep(city.era))
            assertTrue(step.name, step.cost.gold <= CityRules.storage(city, step.keepLevel))
            city = SeasonRules.finish(city)
        }
    }

    @Test
    fun aLostSiegeDelaysTheArk() {
        val city = begin(ready().copy(era = Era.CYBERPUNK, ark = 2))
        assertEquals(SeasonRules.ARK_SETBACK_MS, SeasonRules.setback(city, 100))
        assertEquals(SeasonRules.ARK_SETBACK_MS / 2, SeasonRules.setback(city, 50))
        assertEquals(0L, SeasonRules.setback(begin(ready()), 100))
        assertEquals(0L, SeasonRules.setback(city.copy(work = null), 100))
    }

    // ------------------------------------------------------------------ events

    @Test
    fun anEventEndsEveryWeek() {
        val city = ready()
        assertNull(EventRules.at(city, start + 3 * day))
        assertEquals(EventKind.CARAVANS, EventRules.at(city, start + 4 * day))
        assertEquals(EventKind.CARAVANS, EventRules.at(city, start + 7 * day - 1))
        assertNull(EventRules.at(city, start + 7 * day))
        assertEquals(EventKind.BLOOD_MOON, EventRules.at(city, start + 12 * day))
        assertNull(EventRules.at(city.copy(rules = WorldRules(events = false)), start + 12 * day))
        assertEquals("a city from before the events", null, EventRules.at(city.copy(worldMs = 0), start + 12 * day))

        val calm = city.copy(updatedMs = start + day)
        val rich = city.copy(updatedMs = start + 5 * day)
        assertEquals(CityRules.raidCoins(calm) * 2, CityRules.raidCoins(rich))
        val builders = city.copy(updatedMs = start + 19 * day)
        assertEquals(EventKind.BUILDERS, builders.event)
        assertEquals(CityRules.buildMs(calm, "archer", 2) / 2, CityRules.buildMs(builders, "archer", 2))
    }

    @Test
    fun pointsBecomePrizesOnce() {
        val now = start + 12 * day
        var city = ready().copy(updatedMs = now)
        assertEquals(city.copy(updatedMs = start), EventRules.scored(city.copy(updatedMs = start), 50, start))
        city = EventRules.scored(city, 700, now)
        var ids = 1L
        val (after, items) = EventRules.reward(city, emptyList(), now, { ids++ }, { 0.4 })
        assertEquals(4, after.fest.tier)
        assertEquals(4, after.fest.prizes.size)
        assertEquals(city.coins + EventRules.coins(city.era, 1) + EventRules.coins(city.era, 2), after.coins)
        assertTrue(items.any { it.kind == KeepSkin.BLOOD.kind && it.source == ItemSource.EVENT })
        assertTrue(items.any { Artifact.of(it.kind) != null })
        val again = EventRules.reward(after, items, now, { ids++ }, { 0.4 })
        assertEquals(after to items, again)
        // The next event starts from nothing, and whoever has the skin gets a jewel instead.
        val later = now + 42 * day
        val next = EventRules.scored(after.copy(updatedMs = later), 600, later)
        assertEquals(600, next.fest.points)
        assertEquals(0, next.fest.tier)
        assertTrue(EventRules.reward(next, items, later, { ids++ }, { 0.4 }).second.any { Jewel.of(it.kind) != null })
    }

    @Test
    fun warlordsComeToTheHuntUnderTheBloodMoon() {
        val now = start + 12 * day
        val city = CityRules.newCity(7, start).copy(updatedMs = now, wave = 9)
        assertEquals(5, CityBattle(city.copy(raid = CityRaid("hunt-0001", now, hunt = true))).wave)
        assertEquals(8, CityBattle(city.copy(raid = CityRaid("hunt-0001", start, hunt = true))).wave)
        assertEquals(9, CityBattle(city.copy(raid = CityRaid("raid-0001", now))).wave)
    }
}
