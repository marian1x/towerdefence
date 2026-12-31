package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.MarketRules
import com.marian1x.agesofsiege.core.TradeEnd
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

class MarketTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 20_000 * WorldTime.DAY_MS
    private lateinit var worlds: WorldService
    private var requests = 0
    private val told = ArrayList<String>()

    private fun open() {
        worlds = WorldService(folder.root.toPath()) { clock }
        worlds.push = { owner, _ -> told += owner }
    }

    @Before
    fun world() {
        open()
        worlds.create("Aurora", 0, "", 100, WorldRules(marketDays = 0, jewels = 0))
        for (name in listOf("ann", "bob", "cid")) ruler(name, 1000)
    }

    private fun ruler(name: String, coins: Long, vararg kinds: String) {
        worlds.answer(name, name, null, "1")
        worlds.edit("1", name, calm = true) { a ->
            a.copy(city = a.city.copy(coins = coins), items = a.items + kinds.map { Item(worlds.itemId(), it, ItemSource.EVENT, clock) })
        }
    }

    private fun give(name: String, vararg kinds: String): List<Long> {
        val before = look(name).items.map { it.id }
        worlds.edit("1", name, calm = true) { a -> a.copy(items = a.items + kinds.map { Item(worlds.itemId(), it, ItemSource.EVENT, clock) }) }
        return look(name).items.map { it.id } - before.toSet()
    }

    private fun send(name: String, order: CityOrder, id: String = "request-${requests++}"): CityView = worlds.answer(name, name, CityDo(id, order, "1"))
    private fun ok(name: String, order: CityOrder): CityView = send(name, order).also { assertNull(it.error) }
    private fun look(name: String) = worlds.answer(name, name, null, "1")
    private fun market(name: String) = worlds.market(name, "1")
    private fun coins(name: String) = look(name).city!!.coins
    private fun bag(name: String) = look(name).items.map { it.kind }.sorted()

    /** Every coin and item of the world, wherever it is; only fees may vanish. */
    private fun allCoins() = worlds.ranking("1").sumOf { a -> a.city.coins + a.bids.sumOf { it.coins } }

    @Test
    fun sellingForCoinsCostsAFee() {
        val (ruby) = give("ann", "ruby")
        val sold = ok("ann", CityOrder.MarketSell(ruby, 200))
        assertEquals(ItemPlace.MARKET, sold.items.single().place)
        assertNotNull("not twice", send("ann", CityOrder.MarketSell(ruby, 100)).error)
        assertTrue(market("ann").stalls.isEmpty())
        val stall = market("bob").stalls.single()
        assertEquals("ann", stall.seller)

        told.clear()
        val bought = send("bob", CityOrder.MarketTake(stall.id), "request-buy-1")
        assertNull(bought.error)
        assertEquals(800L, bought.city!!.coins)
        assertEquals("a jewel goes to the vault", ItemPlace.VAULT, bought.items.single().place)
        assertEquals(listOf("ann"), told)
        assertEquals("5 % for the market", 1190L, coins("ann"))
        assertEquals(emptyList<String>(), bag("ann"))
        assertEquals("asking again pays only once", 800L, send("bob", CityOrder.MarketTake(stall.id), "request-buy-1").city!!.coins)
        assertNotNull(send("cid", CityOrder.MarketTake(stall.id)).error)
        assertEquals(TradeEnd.SOLD, market("ann").book.single().end)
        assertEquals(TradeEnd.BOUGHT, market("bob").book.single().end)
        assertEquals(200L, market("cid").prices["ruby"])
    }

    @Test
    fun itemsAndCoinsForAnItem() {
        val (skin) = give("ann", "skin-marble")
        ok("ann", CityOrder.MarketSell(skin, 100, wants = "gear"))
        val stall = market("bob").stalls.single().id
        assertNotNull("no gear", send("bob", CityOrder.MarketTake(stall)).error)
        val (gear) = give("bob", "gear", "gear")
        val after = ok("bob", CityOrder.MarketTake(stall))
        assertEquals(listOf("gear", "skin-marble"), after.items.map { it.kind }.sorted())
        assertTrue(after.items.none { it.place == ItemPlace.MARKET })
        assertEquals(listOf("gear"), bag("ann"))
        assertTrue(gear in (look("ann").items + look("bob").items).map { it.id })
        assertEquals(1095L, coins("ann"))
    }

    @Test
    fun offersCountersAndAnswers() {
        val (ruby) = give("ann", "ruby")
        ok("ann", CityOrder.MarketSell(ruby, 0))
        val stall = market("bob").stalls.single().id
        assertNotNull("offers only", send("bob", CityOrder.MarketTake(stall)).error)
        val (scale) = give("cid", "scale")

        assertEquals(700L, ok("bob", CityOrder.MarketBid(stall, 300)).city!!.coins)
        assertEquals("a better offer replaces the old one", 600L, ok("bob", CityOrder.MarketBid(stall, 400)).city!!.coins)
        assertNotNull("too much", send("bob", CityOrder.MarketBid(stall, 1001)).error)
        assertEquals(600L, coins("bob"))
        ok("cid", CityOrder.MarketBid(stall, 50, listOf(scale)))
        assertNotNull("already on the table", send("cid", CityOrder.MarketSell(scale, 5)).error)
        assertEquals(2, look("ann").offers)
        assertEquals(3000L, allCoins())

        val got = market("ann").got
        assertEquals(listOf("scale"), got.first { it.name == "cid" }.items)
        val bobs = got.first { it.name == "bob" }.id
        ok("ann", CityOrder.MarketCounter(bobs, 500))
        assertEquals(1, look("ann").offers)
        assertEquals(1, look("bob").offers)
        assertEquals(500L, market("bob").sent.single().counter)
        val done = ok("bob", CityOrder.MarketAgree(bobs))
        assertEquals(500L, done.city!!.coins)
        assertEquals(listOf("ruby"), bag("bob"))
        assertEquals(1475L, coins("ann"))
        // The other offer is void: everything is back.
        assertEquals(1000L, coins("cid"))
        assertEquals(ItemPlace.BAG, look("cid").items.single().place)
        assertTrue(market("cid").sent.isEmpty())
        assertEquals("only the fee is gone", 2975L, allCoins())
    }

    @Test
    fun declinedAndTakenBack() {
        val (ruby, topaz) = give("ann", "ruby", "topaz")
        ok("ann", CityOrder.MarketSell(ruby, 900))
        ok("ann", CityOrder.MarketSell(topaz, 900))
        val stalls = market("bob").stalls
        for (s in stalls) ok("bob", CityOrder.MarketBid(s.id, 100))
        assertEquals(800L, coins("bob"))
        ok("ann", CityOrder.MarketAnswer(market("ann").got.first { it.kind == "ruby" }.id, false))
        assertEquals(900L, coins("bob"))
        assertEquals(TradeEnd.DECLINED, market("bob").book.single().end)
        ok("ann", CityOrder.MarketClose(stalls.first { it.kind == "topaz" }.id))
        assertEquals("the stall is gone, so the coins are back", 1000L, coins("bob"))
        ok("bob", CityOrder.MarketBid(stalls.first { it.kind == "ruby" }.id, 250))
        assertEquals(1000L, ok("bob", CityOrder.MarketUnbid(market("bob").sent.single().id)).city!!.coins)
        val bid = ok("bob", CityOrder.MarketBid(stalls.first { it.kind == "ruby" }.id, 250))
        assertEquals(750L, bid.city!!.coins)
        val sold = ok("ann", CityOrder.MarketAnswer(market("ann").got.single().id, true))
        assertEquals(1238L, sold.city!!.coins)
        assertEquals(listOf("ruby"), bag("bob"))
    }

    @Test
    fun nobodyCanTouchWhatIsNotTheirs() {
        val (ruby) = give("ann", "ruby")
        assertNotNull(send("bob", CityOrder.MarketSell(ruby, 1)).error)
        ok("ann", CityOrder.MarketSell(ruby, 100))
        val stall = market("bob").stalls.single().id
        assertNotNull(send("bob", CityOrder.MarketClose(stall)).error)
        assertNotNull(send("ann", CityOrder.MarketTake(stall)).error)
        assertNotNull(send("ann", CityOrder.MarketBid(stall, 5)).error)
        assertNotNull(send("bob", CityOrder.MarketBid(stall, -5)).error)
        ok("bob", CityOrder.MarketBid(stall, 50))
        val bid = market("ann").got.single().id
        assertNotNull(send("cid", CityOrder.MarketAnswer(bid, true)).error)
        assertNotNull(send("bob", CityOrder.MarketAnswer(bid, true)).error)
        assertNotNull(send("bob", CityOrder.MarketAgree(bid)).error)
        assertNotNull(send("cid", CityOrder.MarketCounter(bid, 1)).error)
        assertNotNull(send("ann", CityOrder.MarketSell(ruby, -3)).error)
        assertNotNull(send("ann", CityOrder.MarketSell(ruby, MarketRules.MAX_COINS + 1)).error)
    }

    @Test
    fun newRulersWaitAndTheKeeperCanCloseTheMarket() {
        worlds.configure("1") { it.copy(rules = it.rules.copy(marketDays = 3)) }
        val (ruby) = give("ann", "ruby")
        assertNotNull(send("ann", CityOrder.MarketSell(ruby, 100)).error)
        clock += 3 * WorldTime.DAY_MS
        ok("ann", CityOrder.MarketSell(ruby, 100))
        worlds.configure("1") { it.copy(rules = it.rules.copy(market = false)) }
        val stall = market("bob").stalls.single().id
        assertNotNull(send("bob", CityOrder.MarketTake(stall)).error)
        assertEquals("what is there can always be taken home", ItemPlace.VAULT, ok("ann", CityOrder.MarketClose(stall)).items.single().place)
    }

    @Test
    fun oldStallsCloseAndTheKeeperTakesOneDown() {
        val (ruby, gear) = give("ann", "ruby", "gear")
        ok("ann", CityOrder.MarketSell(ruby, 100))
        ok("bob", CityOrder.MarketBid(market("bob").stalls.single().id, 60))
        clock += MarketRules.LIFE_MS + 1
        assertTrue(market("bob").stalls.isEmpty())
        assertEquals(1000L, coins("bob"))
        assertEquals(ItemPlace.VAULT, look("ann").items.first { it.id == ruby }.place)
        ok("ann", CityOrder.MarketSell(gear, 100))
        worlds.takeDown("1", worlds.marketPage("1").stalls.single().stall.id)
        assertEquals(ItemPlace.BAG, look("ann").items.first { it.id == gear }.place)
    }

    @Test
    fun aRulerWhoLeavesTakesNobodysCoinsAlong() {
        val (ruby) = give("ann", "ruby")
        ok("ann", CityOrder.MarketSell(ruby, 700))
        ok("bob", CityOrder.MarketBid(market("bob").stalls.single().id, 600))
        worlds.remove("1", "ann")
        assertEquals(1000L, coins("bob"))
        assertTrue(market("bob").sent.isEmpty())
    }

    @Test
    fun everythingSurvivesARestart() {
        val (ruby) = give("ann", "ruby")
        ok("ann", CityOrder.MarketSell(ruby, 700))
        ok("bob", CityOrder.MarketBid(market("bob").stalls.single().id, 600))
        open()
        assertEquals(400L, coins("bob"))
        ok("ann", CityOrder.MarketAnswer(market("ann").got.single().id, true))
        assertEquals(1570L, coins("ann"))
        assertEquals(listOf("ruby"), bag("bob"))
    }

    @Test
    fun rulersPlayedByTheServerTrade() {
        worlds.configure("1") { it.copy(ai = AiRules(count = 6, level = AiLevel.HARD, makeRoom = false, sieges = false, headStartDays = 0)) }
        repeat(8) { worlds.live(5_000) }
        worlds.editAll("1") { a -> if (a.ai == null) a else a.copy(city = a.city.copy(coins = 5_000)) }
        val (scale) = give("ann", "scale")
        ok("ann", CityOrder.MarketSell(scale, 500))
        repeat(12) { clock += CityRules.HOUR_MS * 3; worlds.live(5_000) }
        assertEquals("a good price finds a buyer", 1475L, coins("ann"))
        assertTrue(market("ann").book.single().ai)
    }
}
