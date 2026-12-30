package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRead
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.NetCodec
import com.marian1x.agesofsiege.core.NetMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class WorldStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 5_000_000L

    private fun open(lines: Int = 2000) = WorldStore(folder.root.toPath(), "test", now = clock, linesPerJournal = lines)
    private fun account(owner: String, vararg items: Item) = Account(owner, owner, CityRules.newCity(owner.hashCode().toLong(), clock), items.toList())
    private fun jewel(id: Long) = Item(id, "jewel", ItemSource.FOUND, clock)
    private fun newestJournal(): File = folder.root.listFiles()!!.filter { it.name.startsWith("journal") }.maxBy { it.name }

    /** A free tile for a small building. */
    private fun build(view: CityView, defId: String = "house"): CityOrder.Build {
        val game = CityRules.plan(view.city!!)
        for (x in 2..12) for (y in 1..14) if (game.canPlace(defId, x, y) == null) return CityOrder.Build(defId, x, y)
        error("no room")
    }

    @Test
    fun everythingSurvivesARestart() {
        open().use { store ->
            store.commit(account("ann", jewel(1)))
            store.commit(account("bob"))
        }
        clock += 99_000
        open().use { store ->
            assertEquals(2, store.size)
            assertEquals(listOf(1L), store.account("ann")!!.items.map { it.id })
            assertEquals("a world keeps its first day", 5_000_000L, store.startMs)
        }
    }

    @Test
    fun aTradeHappensCompletelyOrNotAtAll() {
        val before = open()
        before.commit(account("ann", jewel(1)))
        before.commit(account("bob", jewel(2)))
        val ann = before.account("ann")!!
        val bob = before.account("bob")!!
        before.commit(ann.copy(items = bob.items), bob.copy(items = ann.items))
        before.close()
        open().use { store ->
            assertEquals(listOf(2L), store.account("ann")!!.items.map { it.id })
            assertEquals(listOf(1L), store.account("bob")!!.items.map { it.id })
        }

        // The power fails at every possible byte of the next trade.
        val again = open()
        val a = again.account("ann")!!
        val b = again.account("bob")!!
        again.commit(a.copy(items = b.items), b.copy(items = a.items))
        again.close()
        val file = newestJournal()
        val whole = file.readBytes()
        for (cut in listOf(0, 1, 9, whole.size / 2, whole.size - 2, whole.size - 1)) {
            file.writeBytes(whole.copyOf(cut))
            folder.root.listFiles()!!.filter { it.name > file.name && it.name.startsWith("journal") }.forEach { it.delete() }
            val copy = File(folder.root, "copy-$cut").apply { mkdir() }
            folder.root.listFiles()!!.filter { it.isFile }.forEach { it.copyTo(File(copy, it.name)) }
            WorldStore(copy.toPath(), "test").use { store ->
                val items = listOf("ann", "bob").map { store.account(it)!!.items.single().id }
                assertTrue("cut at $cut gave $items", items == (if (cut == whole.size - 1) listOf(1L, 2L) else listOf(2L, 1L)))
                store.commit(store.account("ann")!!.copy(name = "Ann"))
            }
            WorldStore(copy.toPath(), "test").use { assertEquals("Ann", it.account("ann")!!.name) }
        }
    }

    @Test
    fun anItemCanNeverBeInTwoHands() = open().use { store ->
        store.commit(account("ann", jewel(7)))
        assertThrows(IllegalStateException::class.java) { store.commit(account("bob", jewel(7))) }
        assertThrows(IllegalStateException::class.java) { store.commit(account("eve", jewel(8), jewel(8))) }
        assertNull(store.account("bob"))
        store.commit(store.account("ann")!!.copy(items = emptyList()), account("bob", jewel(7)))
        assertEquals(7L, store.account("bob")!!.items.single().id)
        store.commit(store.account("bob")!!.copy(items = emptyList()))
        store.commit(store.account("ann")!!.copy(items = listOf(jewel(7))))
    }

    @Test
    fun snapshotsReplaceOldJournalsAndASpareIsKept() {
        open(lines = 5).use { store -> repeat(23) { store.commit(account("p$it")) } }
        fun names(kind: String) = folder.root.listFiles()!!.filter { it.name.startsWith(kind) }.sortedBy { it.name }
        assertEquals(2, names("snapshot").size)
        open().use { assertEquals(23, it.size) }

        // The newest snapshot is unreadable: the spare one and its journals still know everybody.
        names("snapshot").last().writeText("garbage")
        open().use { assertEquals(23, it.size) }
    }

    @Test
    fun damageInTheMiddleIsNeverIgnored() {
        open().use { store -> repeat(4) { store.commit(account("p$it")) } }
        val file = newestJournal()
        val text = file.readText()
        file.writeText(text.replaceFirst("\"name\":\"p1\"", "\"name\":\"xx\""))
        assertThrows(IOException::class.java) { open() }
        file.writeText(text)
        open().use { assertEquals(4, it.size) }
        assertThrows(IOException::class.java) { WorldStore(folder.root.toPath(), "other") }
    }

    @Test
    fun aRepeatedRequestIsNeverPaidTwice() {
        val store = open()
        val service = WorldService(store) { clock }
        val first = service.answer("ann", "Ann", null)
        val order = CityDo("request-1", build(first))
        val once = service.answer("ann", "Ann", order)
        assertNull(once.error)
        clock += 10
        val twice = service.answer("ann", "Ann", order)
        assertNull(twice.error)
        assertEquals(once.city!!.structures, twice.city!!.structures)
        assertEquals(once.city!!.resources, twice.city!!.resources)
        store.close()

        // Not even after a restart. A refused order may be sent again and changes nothing.
        open().use { reopened ->
            val later = WorldService(reopened) { clock }
            assertEquals(1, later.answer("ann", "Ann", order).city!!.structures.size)
            assertNotNull(later.answer("ann", "Ann", CityDo("request-2", order.order)).error)
            assertEquals(1, later.answer("ann", "Ann", null).city!!.structures.size)
        }
    }

    @Test
    fun aRaidIsFoughtAgainOnTheServer() = open().use { store ->
        val service = WorldService(store) { clock }
        var view = service.answer("ann", "Ann", null)
        view = service.answer("ann", "Ann", CityDo("request-1", build(view, "archer")))
        clock += 60_000
        view = service.answer("ann", "Ann", CityDo("request-2", CityOrder.StartRaid("raid-0001")))
        assertNull(view.error)
        val expected = CityRules.replay(view.city!!, emptyList())
        clock += 90_000
        view = service.answer("ann", "Ann", CityDo("request-3", CityOrder.EndRaid("raid-0001", emptyList())))
        assertEquals(expected.won, view.city!!.report!!.won)
        assertNull(view.city!!.raid)
    }

    @Test
    fun aPhoneReachesItsCityThroughTheHub() = open().use { store ->
        val hub = Hub(PlayerStore(null), world = WorldService(store))
        val inbox = LinkedBlockingQueue<NetMsg>()
        val phone = object : Client {
            override fun send(msg: NetMsg) {
                inbox.add(NetCodec.decode(NetCodec.encode(msg)))
            }

            override fun close(reason: String) = Unit
        }
        fun next() = inbox.poll(5, TimeUnit.SECONDS)
        hub.connected(phone)
        hub.message(phone, GameHello("Tester", "stable-token-for-world-test"))
        assertEquals(CityRules.VERSION, (next() as GameWelcome).cityRules)
        next() // party status
        hub.message(phone, NetCodec.decode(NetCodec.encode(CityRead())))
        val view = next() as CityView
        assertEquals(1, view.city!!.keepLevel)
        hub.message(phone, NetCodec.decode(NetCodec.encode(CityDo("request-1", build(view)))))
        val built = next() as CityView
        assertNull(built.error)
        assertEquals("request-1", built.requestId)
        assertEquals(1, built.city!!.structures.size)
    }
}
