package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.ChatNew
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.MapBoss
import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.SavedStructure
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.TroopData
import com.marian1x.agesofsiege.core.Wilds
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

class BossServerTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 20_000 * WorldTime.DAY_MS
    private lateinit var worlds: WorldService
    private val news = ArrayList<String>()
    private var n = 0
    private val minute = 60_000L
    private val general = AiRuler(java.util.Random(7))

    @Before
    fun open() {
        start()
        worlds.create("Aurora", 0, "", 100, WorldRules(shieldDays = 0, marchSpeed = 100_000))
    }

    private fun start() {
        worlds = WorldService(folder.root.toPath()) { clock }
        worlds.spread = { _, _, _, msg -> if (msg is ChatNew && msg.line.room == ChatRoom.WORLD) news += msg.line.text }
    }

    /** A ruler with an army that is far too strong for a beast of level 3. */
    private fun ruler(name: String, keep: Int = 9, soldiers: Int = 20) {
        worlds.answer(name, name, null, "1")
        worlds.edit("1", name, calm = true) { it.copy(city = it.city.copy(keepLevel = keep, coins = 100, shieldMs = 0, structures = listOf(SavedStructure("archer", 8, 5, 1, 0, 0)), troops = List(soldiers) { TroopData("knight", 90f) })) }
    }

    private fun order(name: String, order: CityOrder): CityView = worlds.answer(name, name, CityDo("order-${n++}-long", order, "1"))
    private fun boss(name: String): MapBoss = worlds.map(name, "1", 0).boss!!
    private fun goThere(name: String) {
        assertNull(order(name, CityOrder.March("march-$name-$n", Bosses.ref(0))).error)
        clock += minute
    }

    /** Fights before the lair and returns the view after the battle. */
    private fun strike(name: String): CityView {
        val open = order(name, CityOrder.OpenSiege("siege-$name-$n", Bosses.ref(0)))
        assertNull(open.error, open.error)
        return finish(name, open)
    }

    private fun finish(name: String, open: CityView): CityView {
        val siege = open.city!!.siege!!
        assertNull(order(name, CityOrder.BeginSiege(siege.id)).error)
        val battle: SiegeBattle = general.attack(siege.fort, siege.army, AiLevel.HARD)
        clock += 3 * minute
        return order(name, CityOrder.EndSiege(siege.id, battle.moves.toList(), battle.game.tick)).also { assertNull(it.error, it.error) }
    }

    @Test
    fun oneArmyIsNotEnoughButTwoTogetherAre() {
        ruler("ann"); ruler("bob")
        worlds.sendBeast("1", 0, BossKind.TROLL, 3)
        assertTrue(news.last(), "Troll King" in news.last())
        assertEquals(150, boss("ann").life)
        goThere("ann"); goThere("bob")
        assertEquals(2, boss("ann").guests.size)

        val first = strike("ann")
        val blow = first.city!!.log.first()
        assertTrue("blow ${blow.damage}", blow.damage > 75)
        assertEquals(false, blow.won)
        assertEquals(150 - blow.damage, boss("bob").life)
        assertTrue(boss("bob").healMs > clock)
        clock += minute
        assertNotNull("one blow each", order("ann", CityOrder.March("march-again-1", Bosses.ref(0))).error)

        val second = strike("bob")
        val prize = second.city!!.log.first()
        assertTrue("it fell", prize.won)
        assertTrue(prize.loot.gold > 0 && prize.coins > 20)
        assertTrue(news.last(), "has fallen" in news.last() && "ann" in news.last() && "bob" in news.last())
        // Ann was paid as well, and somebody has found a jewel.
        val ann = worlds.answer("ann", "ann", null, "1")
        assertTrue(ann.city!!.log.first { Bosses.isBoss(it.ref) }.won)
        assertEquals(1, ann.city!!.deeds.bosses)
        assertTrue(ann.items.size + second.items.size >= 1)
        assertTrue("the lair is empty", boss("ann").backMs > clock)
        assertNotNull(order("bob", CityOrder.OpenSiege("siege-late-1", Bosses.ref(0))).error)
    }

    @Test
    fun aBurnedJewelLuresABeast() {
        ruler("ann"); ruler("bob")
        fun give(vararg kinds: String) = worlds.edit("1", "ann", calm = true) { a -> a.copy(items = kinds.map { Item(worlds.itemId(), it, ItemSource.EVENT, clock) }) }
        fun jewel(kind: String) = worlds.answer("ann", "ann", null, "1").items.first { it.kind == kind }.id
        // The beast that is there from the beginning, if any, leaves first.
        give("ruby", "ruby", "diamond", "scale")
        clock += 30 * WorldTime.DAY_MS
        worlds.sendBeast("1", 0, BossKind.TROLL, 3)
        assertNotNull("one at a time", order("ann", CityOrder.Lure(jewel("ruby"))).error)
        goThere("ann"); goThere("bob"); strike("ann"); strike("bob")
        assertTrue(boss("ann").backMs > clock)
        give("ruby", "ruby", "diamond", "scale")
        assertNotNull("they still smell the blood", order("ann", CityOrder.Lure(jewel("ruby"))).error)
        clock += BurnRules.LURE_PAUSE_MS
        assertNotNull("no dragon for two rulers", order("ann", CityOrder.Lure(jewel("diamond"))).error)
        assertNotNull("an artifact is no bait", order("ann", CityOrder.Lure(jewel("scale"))).error)
        assertEquals("nothing was burned for nothing", 4, worlds.answer("ann", "ann", null, "1").items.size)

        val request = CityDo("order-lure-long", CityOrder.Lure(jewel("ruby")), "1")
        val out = worlds.answer("ann", "ann", request)
        assertNull(out.error, out.error)
        assertEquals(1, out.items.count { it.kind == "ruby" })
        assertEquals("a request that came twice burns one jewel", out.items, worlds.answer("ann", "ann", request).items)
        val here = boss("bob")
        assertEquals(BossKind.TROLL, here.kind)
        assertEquals("as strong as the Keep of who called it", 9, here.level)
        assertTrue(news.last(), "ann has burned a jewel" in news.last())
    }

    @Test
    fun woundsCloseIfTheAlliesComeTooLate() {
        ruler("ann"); ruler("bob")
        worlds.sendBeast("1", 0, BossKind.TROLL, 3)
        goThere("ann"); goThere("bob")
        strike("ann")
        assertTrue(boss("ann").life < 150)
        clock += 20 * minute
        assertEquals(150, boss("ann").life)
        val late = strike("bob")
        assertEquals("a new rage begins", false, late.city!!.log.first().won)
        assertTrue(boss("bob").life in 1..149)
        // An army waits two hours for its allies.
        assertEquals(1, boss("bob").guests.count { it.blow >= 0 })
    }

    @Test
    fun whoeverStillFightsWhenItFallsIsPaidToo() {
        for (x in listOf("ann", "bob", "eve")) ruler(x)
        worlds.sendBeast("1", 0, BossKind.TROLL, 3)
        for (x in listOf("ann", "bob", "eve")) goThere(x)
        val open = order("eve", CityOrder.OpenSiege("siege-eve-1", Bosses.ref(0)))
        strike("ann"); strike("bob")
        assertTrue(boss("eve").backMs > 0)
        assertTrue(finish("eve", open).city!!.log.first().won)
    }

    @Test
    fun aRaidIsNotDisturbedByThePrize() {
        ruler("ann"); ruler("bob")
        worlds.sendBeast("1", 0, BossKind.TROLL, 3)
        goThere("ann"); goThere("bob")
        strike("ann")
        clock += minute
        val raid = order("ann", CityOrder.StartRaid("raid-ann-1"))
        assertNull(raid.error, raid.error)
        strike("bob")
        val during = worlds.answer("ann", "ann", null, "1")
        assertEquals(0, during.city!!.deeds.bosses)
        // The hoard is not lost if the server stops meanwhile.
        start()
        order("ann", CityOrder.EndRaid("raid-ann-1", emptyList(), retreat = true))
        assertEquals(1, worlds.answer("ann", "ann", null, "1").city!!.deeds.bosses)
    }

    /** An army of the same level is a real help, but never enough; the bigger the beast, the harder it is to hurt. */
    @Test
    fun theStrengthOfABeastFitsItsLevel() {
        for (level in 2..13) {
            val soldiers = minOf(8 + 4 * level, 40)
            val home = Wilds.fort(PoiKind.CAMP, level, 5).let { c -> c.copy(troops = List(soldiers) { TroopData(listOf("swordsman", "bowman", "knight")[it % 3], 90f) }) }
            val blows = BossKind.entries.map { kind -> general.attack(Bosses.fort(kind, level, 99), SiegeRules.army(home), AiLevel.HARD) }
            println("level $level, $soldiers soldiers: " + blows.joinToString { "${it.game.keepMaxHp - it.game.keepHp} hits, ${it.damage}% of ${it.game.keepMaxHp} (${it.game.fallenInvaders.size} fell)" })
            for ((i, limits) in listOf(55..90, 40..85, 35..75).withIndex()) assertTrue("${BossKind.entries[i]} $level: ${blows[i].damage}", blows[i].damage in limits)
        }
    }

    @Test
    fun beastsComeByThemselvesAndMoveOn() {
        ruler("ann", keep = 2)
        worlds.live(50)
        assertNull("nobody is ready for it", worlds.map("ann", "1", 0).boss)
        ruler("bob", keep = 4)
        worlds.live(50)
        assertEquals("only the smallest one comes to a small world", BossKind.TROLL, boss("ann").kind)
        assertEquals(4, boss("ann").level)
        clock += Bosses.STAY_MS + minute
        worlds.live(50)
        assertTrue(boss("ann").backMs > clock)
        clock += 7 * 60 * minute
        worlds.live(50)
        assertEquals(0L, boss("ann").backMs)
        worlds.configure("1") { it.copy(rules = it.rules.copy(bosses = 0)) }
        assertNull(worlds.map("ann", "1", 0).boss)
        assertNotNull(order("bob", CityOrder.March("march-bob-1", Bosses.ref(0))).error)
    }

    @Test
    fun aiAlliesComeAlongAndWaitForTheSign() {
        ruler("ann", keep = 7)
        worlds.configure("1") { it.copy(ai = AiRules(count = 4, level = AiLevel.HARD, headStartDays = 0, sieges = false)) }
        for (turn in 0 until 10) worlds.live(20)
        for (a in worlds.ranking("1").filter { it.ai != null }) worlds.edit("1", a.owner, calm = false) { x ->
            x.copy(city = x.city.copy(keepLevel = 6, march = null, siege = null, troops = List(20) { TroopData("knight", 90f) }), ai = x.ai!!.copy(nextMs = clock + 60 * minute))
        }
        assertNull(worlds.alliances("ann", "1", AllianceOrder.Found("Iron Wolves", "WOLF")).error)
        for (c in worlds.map("ann", "1", 0).cities.filter { it.ai }) worlds.alliances("ann", "1", AllianceOrder.Invite(c.ref))
        val friends = worlds.alliances("ann", "1", null).members.count { it.ai }
        assertTrue("friends $friends", friends >= 2)
        worlds.sendBeast("1", 0, BossKind.TROLL, 3)
        goThere("ann")
        clock += minute
        for (i in 0 until 40) { worlds.live(20); clock += 10_000 }
        val waiting = boss("ann")
        assertTrue("they are there: ${waiting.guests.map { it.name to it.soldiers }}", waiting.guests.count { !it.me && it.ally } >= 2)
        assertEquals("nobody strikes first", 150, waiting.life)
        strike("ann")
        for (i in 0 until 60) { worlds.live(20); clock += 10_000; if (boss("ann").backMs > 0) break }
        assertTrue("brought down together: ${boss("ann")}", boss("ann").backMs > 0)
        assertTrue(worlds.answer("ann", "ann", null, "1").city!!.log.first { Bosses.isBoss(it.ref) }.won)
    }
}
