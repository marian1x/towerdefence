package com.marian1x.agesofsiege.core

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue

class SeasonStoryTest {
    private val unbroken = HeroRecord("Ana", raidsWon = 180, raidsLost = 2, bestStreak = 96, kills = 12_400, keepLevel = 5, daysActive = 120, built = 40)
    private val phoenix = HeroRecord("Bo", raidsWon = 60, raidsLost = 44, bestStreak = 9, keepLevel = 4, joinedDay = 30, daysActive = 70, built = 30, closestCall = 12)
    private val marshal = HeroRecord("Cy", raidsWon = 70, raidsLost = 10, bestStreak = 14, soldiersTrained = 300, soldiersLost = 210, champion = "Ballista", championKills = 1500)

    @Test
    fun everyRulerGetsAStoryOfTheirOwn() {
        val stories = SeasonStory.heroes("Avalon", 150, listOf(unbroken, phoenix, marshal))
        assertEquals(listOf(1, 2, 3), stories.map { it.rank })
        assertEquals(3, stories.map { it.title }.toSet().size)
        assertTrue(stories[0].title.startsWith("the Unbroken"))
        assertTrue("ashes" in stories[1].title)
        assertTrue("Marshal" in stories[2].title)
        assertTrue(stories.all { s -> s.paragraphs.size >= 4 && s.paragraphs.all { it.length > 60 } })
        assertTrue("a late arrival is told as one", "day 30" in stories[1].paragraphs[0])
        assertTrue(stories[2].paragraphs.any { "1,500" in it })
    }

    @Test
    fun theSameSeasonIsAlwaysToldTheSameWay() {
        assertEquals(SeasonStory.heroes("Avalon", 150, listOf(unbroken, phoenix)), SeasonStory.heroes("Avalon", 150, listOf(unbroken, phoenix)))
        assertNotEquals(SeasonStory.heroes("Avalon", 150, listOf(unbroken)), SeasonStory.heroes("Camelot", 90, listOf(unbroken)))
    }

    @Test
    fun aRulerWithoutAnyRecordStillHasAPage() {
        val s = SeasonStory.heroes("Avalon", 1, listOf(HeroRecord("Newcomer"))).single()
        assertTrue(s.paragraphs.size >= 3)
        assertTrue(s.paragraphs.joinToString("\n"), s.paragraphs.none { "null" in it || " 0 " in it || " -1 " in it })
    }

    @Test
    fun aSoloRealmRemembersTheRivalAndTheBestTower() {
        val pages = SeasonStory.solo("Galaxy I", 40, marshal, Rival("Lady Morwen", defeats = 3, vassal = true))
        assertEquals(listOf("Cy", "Lady Morwen", "The Old Ballista"), pages.map { it.name })
        assertEquals(2, SeasonStory.solo("Galaxy I", 40, unbroken, Rival("Lady Morwen")).size)
    }
}
