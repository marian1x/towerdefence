package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.AllianceRank
import com.marian1x.agesofsiege.core.AllianceRules
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.ChatBlock
import com.marian1x.agesofsiege.core.ChatDone
import com.marian1x.agesofsiege.core.ChatGone
import com.marian1x.agesofsiege.core.ChatNew
import com.marian1x.agesofsiege.core.ChatReport
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.ChatSay
import com.marian1x.agesofsiege.core.ChatVoice
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.TroopData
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

class AllianceServerTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 20_000 * WorldTime.DAY_MS
    private lateinit var worlds: WorldService
    private class Sent(val owners: Set<String>?, val except: Set<String>, val msg: NetMsg) {
        fun reaches(name: String) = name !in except && (owners == null || name in owners)
    }
    private val sent = ArrayList<Sent>()

    @Before
    fun open() {
        start()
        worlds.create("Aurora", 0, "", 100, WorldRules(shieldDays = 0))
    }

    private fun start() {
        worlds = WorldService(folder.root.toPath()) { clock }
        worlds.spread = { _, owners, except, msg -> sent += Sent(owners, except, msg) }
    }

    private fun ruler(name: String, keep: Int = 3, coins: Long = 100) {
        worlds.answer(name, name, null, "1")
        worlds.edit("1", name, calm = true) { it.copy(city = it.city.copy(keepLevel = keep, coins = coins, shieldMs = 0, troops = List(8) { TroopData("swordsman", 90f) })) }
    }

    private fun ally(name: String, order: AllianceOrder? = null): AllianceView = worlds.alliances(name, "1", order)
    private fun refOf(viewer: String, name: String) = worlds.map(viewer, "1", -1).cities.first { it.name == name }.ref
    private fun say(name: String, text: String, room: ChatRoom = ChatRoom.WORLD, to: String = ""): ChatDone {
        clock += 20_000
        return worlds.say(name, ChatSay("1", room, text, to, "r"))
    }
    private fun texts(name: String) = worlds.chat(name, "1").lines.filter { it.voice == ChatVoice.PLAYER }.map { it.text }

    private fun found() {
        for (n in listOf("ann", "bob", "eve", "dan")) ruler(n)
        assertNull(ally("ann", AllianceOrder.Found("Iron  Wolves", "wolf", "Together!", open = false)).error)
    }

    @Test
    fun anAllianceIsFoundedAndGrows() {
        ruler("zed", keep = 1)
        assertNotNull("too small", ally("zed", AllianceOrder.Found("Small Ones", "SML")).error)
        found()
        val mine = ally("ann")
        assertEquals("Iron Wolves", mine.mine!!.name)
        assertEquals("WOLF", mine.mine!!.tag)
        assertEquals(AllianceRank.LEADER, mine.rank)
        assertEquals(100L - AllianceRules.COINS, worlds.answer("ann", "ann", null, "1").city!!.coins)
        assertNotNull("the name is taken", ally("bob", AllianceOrder.Found("iron wolves", "IRN")).error)
        assertNotNull("bad words", ally("bob", AllianceOrder.Found("F u c k you", "FUK")).error)
        assertNotNull("one at a time", ally("ann", AllianceOrder.Found("Others", "OTH")).error)

        // Bob asks and is let in, Eve is invited.
        val id = ally("bob").others.single().id
        assertNotNull(ally("bob", AllianceOrder.Join(id)).note)
        assertNull("only asked", ally("bob").mine)
        assertEquals(1, worlds.answer("ann", "ann", null, "1").calls)
        val asking = ally("ann").asking.single()
        assertEquals("bob", asking.name)
        assertNull(ally("ann", AllianceOrder.Answer(asking.ref, true)).error)
        assertEquals("WOLF", worlds.answer("bob", "bob", null, "1").tag)
        assertNotNull("only officers invite", ally("bob", AllianceOrder.Invite(refOf("bob", "eve"))).error)
        ally("ann", AllianceOrder.Invite(refOf("ann", "eve")))
        assertTrue(ally("eve").others.single().invited)
        assertNotNull(ally("eve", AllianceOrder.Join(id)).mine)
        assertEquals(3, ally("dan").others.single().members)

        // Ranks, and who may send whom away.
        ally("ann", AllianceOrder.Rank(refOf("ann", "bob"), AllianceRank.OFFICER))
        assertNotNull(ally("bob", AllianceOrder.Expel(refOf("bob", "ann"))).error)
        assertNull(ally("bob", AllianceOrder.Expel(refOf("bob", "eve"))).error)
        assertNull(ally("eve").mine)

        // The leader goes, and the officer takes over; after a restart all of it is still there.
        ally("ann", AllianceOrder.Leave)
        start()
        assertEquals(AllianceRank.LEADER, ally("bob").rank)
        ally("bob", AllianceOrder.Leave)
        assertTrue("nobody is left", ally("dan").others.isEmpty())
    }

    @Test
    fun alliesDontAttackEachOther() {
        found()
        ally("ann", AllianceOrder.Invite(refOf("ann", "bob")))
        ally("bob", AllianceOrder.Join(ally("bob").others.single().id))
        val bob = refOf("ann", "bob")
        assertTrue(worlds.targets("ann", "1").targets.none { it.ref == bob })
        val there = worlds.map("ann", "1", -1).cities.first { it.ref == bob }
        assertTrue(there.ally && there.refusal != null && there.tag == "WOLF")
        assertNotNull(worlds.answer("ann", "ann", CityDo("request-1", CityOrder.March("march-0001", bob), "1")).error)
        // Somebody else may, and the alliance hears of it.
        sent.clear()
        assertNull(worlds.answer("eve", "eve", CityDo("request-2", CityOrder.March("march-0002", refOf("eve", "bob")), "1")).error)
        val news = sent.single { it.msg is ChatNew }
        assertTrue(news.reaches("ann") && news.reaches("bob") && !news.reaches("eve"))
        assertEquals("eve marches on bob!", (news.msg as ChatNew).line.text)
    }

    @Test
    fun everyRoomHasItsReaders() {
        found()
        assertNull(say("bob", "Hello world").error)
        assertNull(say("ann", "Only for wolves", ChatRoom.ALLIANCE).error)
        assertNotNull(say("bob", "Me too", ChatRoom.ALLIANCE).error)
        assertNull(say("ann", "A secret", ChatRoom.PRIVATE, refOf("ann", "bob")).error)
        assertEquals(listOf("Hello world", "Only for wolves", "A secret"), texts("ann"))
        assertEquals(listOf("Hello world", "A secret"), texts("bob"))
        assertEquals(listOf("Hello world"), texts("eve"))
        val private = worlds.chat("bob", "1").lines.last()
        assertEquals("ann", private.withName)
        assertEquals(refOf("bob", "ann"), private.with)
        assertEquals("WOLF", private.tag)
        assertTrue("the page of the keeper knows nothing of it", worlds.talkPage("1").lines.none { it.text == "A secret" })

        // It is still there after a restart.
        worlds.saveTalk(wait = true)
        start()
        assertEquals(listOf("Hello world", "A secret"), texts("bob"))
    }

    @Test
    fun rudePeopleAreStopped() {
        found()
        assertNull(say("bob", "you are a b1tch, visit www.evil.example or evil-shop.com now").error)
        assertEquals("you are a *** visit [link] or [link] now", texts("eve").single())
        assertNotNull("empty", say("bob", " \u200b ").error)
        repeat(4) { worlds.say("bob", ChatSay("1", ChatRoom.WORLD, "spam $it")) }
        assertNotNull("too fast", worlds.say("bob", ChatSay("1", ChatRoom.WORLD, "spam again")).error)

        // Eve doesn't want to hear Bob.
        val bob = refOf("eve", "bob")
        assertEquals("bob", worlds.block("eve", ChatBlock("1", bob, true)).blocked.single().name)
        assertTrue(texts("eve").isEmpty())
        sent.clear()
        say("bob", "Do you hear me?")
        assertFalse(sent.single().reaches("eve"))
        assertTrue(sent.single().reaches("ann"))
        assertNotNull(say("bob", "Hey", ChatRoom.PRIVATE, refOf("bob", "eve")).error)
        worlds.block("eve", ChatBlock("1", bob, false))
        assertEquals("Do you hear me?", texts("eve").last())

        // Three reports hide a line until the keeper has decided.
        val line = worlds.chat("ann", "1").lines.last()
        assertNotNull("not your own", worlds.report("bob", ChatReport("1", line.id, "x")).error)
        sent.clear()
        for (n in listOf("ann", "eve")) assertNull(worlds.report(n, ChatReport("1", line.id, "Spam")).error)
        assertTrue(sent.isEmpty() && worlds.openReports() == 1)
        worlds.report("dan", ChatReport("1", line.id, "Spam"))
        assertEquals(line.id, (sent.single().msg as ChatGone).id)
        assertTrue("Do you hear me?" !in texts("ann"))
        val report = worlds.talkPage("").reports.single()
        assertEquals(3, report.by.size)
        worlds.decide(report.id, remove = false)
        assertTrue("Do you hear me?" in texts("ann"))
        assertEquals(0, worlds.openReports())

        assertEquals("You can't write", worlds.say("bob", ChatSay("1", ChatRoom.WORLD, "x"), closed = "You can't write").error)
        worlds.configure("1") { it.copy(rules = it.rules.copy(chat = false)) }
        assertNotNull(say("ann", "Anybody?").error)
        assertTrue(texts("ann").isEmpty())
    }

    @Test
    fun theFilterKnowsItsTricks() {
        val f = WordFilter()
        assertEquals("*** off", f.clean("Fuuuck off"))
        assertEquals("*** you", f.clean("f.u.c.k you"))
        assertEquals("*** you", f.clean("f u c k you"))
        assertEquals("Attack at 10, the walls are weak. Cum facem?", f.clean("Attack at 10, the walls are weak. Cum facem?"))
        assertEquals("I am a class above", f.clean("I am a class above"))
        assertFalse(f.fine("Sh1t Lords"))
        assertTrue(f.fine("Sherwood"))
        f.extra = listOf("noob*")
        assertEquals("***", f.clean("noobs"))
    }

    @Test
    fun anAiRulerJoinsWhoIsWorthIt() {
        worlds.configure("1") { it.copy(ai = AiRules(count = 2, headStartDays = 0, sieges = false, makeRoom = false)) }
        repeat(4) { worlds.live(200) }
        ruler("ann", keep = 4)
        ally("ann", AllianceOrder.Found("Iron Wolves", "WOLF"))
        val ai = worlds.map("ann", "1", -1).cities.filter { it.ai }
        assertEquals(2, ai.size)
        assertNull(ally("ann", AllianceOrder.Invite(ai[0].ref)).error)
        val view = ally("ann")
        assertEquals(2, view.members.size)
        assertNotNull("an AI never leads", ally("ann", AllianceOrder.Rank(ai[0].ref, AllianceRank.LEADER)).error)
        assertNotNull("nor does it answer", say("ann", "Hi", ChatRoom.PRIVATE, ai[1].ref).error)
        ally("ann", AllianceOrder.Leave)
        assertTrue(ally("ann").others.isEmpty())
    }
}
