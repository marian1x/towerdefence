package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityWork
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EventScore
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.SeasonRules
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldRules
import com.marian1x.agesofsiege.core.WorldTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SeasonServerTest {
    @get:Rule val folder = TemporaryFolder()
    private val day = WorldTime.DAY_MS
    private var clock = 20_000 * day
    private lateinit var worlds: WorldService
    private var requests = 0
    private val ended = ArrayList<String>()

    @Before
    fun open() {
        worlds = WorldService(folder.root.toPath()) { clock }
        worlds.ended = { id, finale -> ended += "$id ${finale.heroes.first().name}" }
        worlds.create("Aurora", 0, "", 100, WorldRules())
    }

    private fun look(name: String) = worlds.answer(name, name, null, "1")
    private fun send(name: String, order: CityOrder) = worlds.answer(name, name, CityDo("request-${requests++}", order, "1"))
    private fun edit(name: String, change: (CityState) -> CityState) {
        look(name)
        worlds.edit("1", name, calm = true) { it.copy(city = change(it.city)) }
    }

    private fun CityState.rich() = copy(
        gold = 90_000 * CityRules.HOUR_MS, wood = 90_000 * CityRules.HOUR_MS, stone = 90_000 * CityRules.HOUR_MS, coins = 50_000, keepLevel = 13, wave = 200, fuel = 26,
    )

    @Test
    fun theSeasonEndsWhenAnArkLeaves() {
        edit("ann") { it.rich().copy(era = Era.CYBERPUNK, ark = 3) }
        edit("bob") { it.rich().copy(era = Era.CYBERPUNK, ark = 4) }
        assertNull(send("bob", CityOrder.BeginWork).error)
        val leaves = look("bob").city!!.work!!.endsMs
        assertEquals("everybody is warned", leaves, look("ann").launch!!.launchMs)
        assertNull("but not of the own Ark", look("bob").launch)

        val race = worlds.season("ann", "1")
        assertEquals(listOf("bob", "ann"), race.rulers.map { it.name })
        assertEquals(2, race.rank)
        assertTrue(race.rulers[1].me)

        clock = leaves - 1000
        worlds.live(50)
        assertEquals(WorldPhase.OPEN, look("ann").phase)
        clock = leaves
        worlds.live(50)
        assertEquals(listOf("1 bob"), ended)
        val end = look("ann")
        assertEquals(WorldPhase.ENDED, end.phase)
        assertEquals("bob", end.finale!!.heroes.first().name)

        // Reopened by the keeper, the season must not end again at once.
        worlds.reopen("1")
        worlds.live(50)
        assertEquals(WorldPhase.OPEN, look("ann").phase)
        assertFalse(worlds.overview().worlds.single().meta.rules.autoEnd)
    }

    @Test
    fun theKeeperCanKeepAWorldOpen() {
        worlds.configure("1") { it.copy(rules = it.rules.copy(autoEnd = false)) }
        edit("ann") { it.rich().copy(era = Era.CYBERPUNK, ark = 5) }
        worlds.live(50)
        assertEquals(WorldPhase.OPEN, look("ann").phase)
        assertTrue(ended.isEmpty())
    }

    @Test
    fun knowledgeSpreads() {
        edit("ann") { it.copy(era = Era.INDUSTRIAL) }
        edit("bob") { it.rich() }
        assertEquals(2, look("bob").city!!.knowledge)
        assertEquals(25, SeasonRules.next(look("bob").city!!)!!.share)
        clock += 20 * day
        val late = look("eve").city!!
        assertEquals(2, late.knowledge)
        assertEquals(7, late.fastKeep)
    }

    @Test
    fun prizesOfAnEventAreHandedOut() {
        look("ann")
        clock += 5 * day
        edit("ann") { it.rich().copy(keepLevel = 3, fest = EventScore(week = 0, points = 595)) }
        // The land of every city is different, and a tree may stand anywhere.
        val (x, y) = (2..13).flatMap { x -> (1..14).map { x to it } }.first { (x, y) -> send("ann", CityOrder.Build("archer", x, y)).error == null }
        clock += 60_000
        val before = look("ann")
        assertEquals("three prizes for the points before", 3, before.city!!.fest.tier)
        assertEquals(1, before.items.size)
        val after = send("ann", CityOrder.Upgrade(x, y))
        assertNull(after.error)
        assertEquals(600, after.city!!.fest.points)
        assertEquals(4, after.city!!.fest.tier)
        assertEquals(2, after.items.size)
        assertTrue(after.items.all { it.source == ItemSource.EVENT })
    }

    @Test
    fun anAiNeverFinishesTheArk() {
        worlds.configure("1") { it.copy(ai = AiRules(count = 1, level = AiLevel.HARD, makeRoom = false, sieges = false, headStartDays = 0)) }
        worlds.live(50)
        val ai = worlds.ranking("1").single()
        worlds.edit("1", ai.owner, calm = true) { it.copy(city = it.city.rich().copy(era = Era.CYBERPUNK, ark = 3, work = CityWork(clock - 1, clock + 1000))) }
        clock += day
        worlds.live(3000)
        val city = worlds.ranking("1").single().city
        assertEquals(4, city.ark)
        assertNull(city.work)
        assertEquals(WorldPhase.OPEN, worlds.overview().worlds.single().meta.phase)
        assertNotNull(ai.ai)
    }
}
