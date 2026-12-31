package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Bid
import com.marian1x.agesofsiege.core.BidView
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.MarketRules
import com.marian1x.agesofsiege.core.MarketView
import com.marian1x.agesofsiege.core.Stall
import com.marian1x.agesofsiege.core.StallView
import com.marian1x.agesofsiege.core.Trade
import com.marian1x.agesofsiege.core.TradeEnd
import com.marian1x.agesofsiege.core.WorldPhase

/**
 * The market of the online worlds. Runs on the worker of [WorldService].
 *
 * A stall lives in the account of its seller, an offer in the account of the ruler who made it, and what they
 * promise is marked as [ItemPlace.MARKET] or taken off the purse. So every change touches one account, and a deal
 * touches exactly two, booked with one line of the journal. An offer whose stall is gone (sold, closed, stolen, or
 * its owner left the world) is worth nothing: [tidy] gives everything back the next time its maker is looked at.
 */
internal class Market(
    private val newId: () -> Long,
    /** Shows a ruler that something changed without an order of their own. */
    private val tell: (WorldStore, Account) -> Unit,
    /** Coins and fee of every deal in which a real player took part. */
    private val traded: (Long, Long) -> Unit,
) {
    private class Found(val seller: Account, val stall: Stall)
    private class Offered(val buyer: Account, val bid: Bid)

    private fun alive(a: Account, s: Stall, now: Long) = now < s.sinceMs + MarketRules.LIFE_MS && a.items.any { it.id == s.item && it.place == ItemPlace.MARKET }

    private fun find(store: WorldStore, stall: Long, now: Long): Found? {
        for (a in store.all) for (s in a.stalls) if (s.id == stall) return if (alive(a, s, now)) Found(a, s) else null
        return null
    }

    private fun offers(store: WorldStore, stall: Long): List<Offered> =
        store.all.flatMap { a -> a.bids.filter { it.stall == stall }.map { Offered(a, it) } }

    /** [a] without stalls and offers that mean nothing any more; what they held is back in its owner's hands. */
    fun tidy(store: WorldStore, a: Account, now: Long): Account {
        if (a.stalls.isEmpty() && a.bids.isEmpty() && a.items.none { it.place == ItemPlace.MARKET }) return a
        val stalls = a.stalls.filter { alive(a, it, now) }
        val (good, over) = a.bids.partition { b ->
            b.items.all { id -> a.items.any { it.id == id && it.place == ItemPlace.MARKET } } && find(store, b.stall, now) != null
        }
        val held = stalls.mapTo(HashSet()) { it.item } + good.flatMap { it.items }
        val free = a.items.filter { it.place == ItemPlace.MARKET && it.id !in held }
        if (stalls.size == a.stalls.size && over.isEmpty() && free.isEmpty()) return a
        return a.copy(
            stalls = stalls, bids = good,
            city = a.city.copy(coins = a.city.coins + over.sumOf { it.coins }),
            items = free.fold(a.items) { items, item -> ItemRules.received(a.city, items, item) },
        )
    }

    /** Offers and answers that wait for a word of [a]. */
    fun waiting(store: WorldStore, a: Account): Int {
        if (a.stalls.isEmpty() && a.bids.isEmpty()) return 0
        val mine = a.stalls.mapTo(HashSet()) { it.id }
        return a.bids.count { it.counter != null } + if (mine.isEmpty()) 0 else store.all.sumOf { b -> b.bids.count { it.stall in mine && it.counter == null } }
    }

    // ------------------------------------------------------------ orders

    /** Carries out [order] of [me] (up to date, but not stored yet) and stores everything it changes. */
    fun order(store: WorldStore, me: Account, order: CityOrder, now: Long): Account {
        if (me.city.raid != null) throw Refusal("Finish the raid first")
        if (me.city.siege != null) throw Refusal("Finish the siege first")
        val ends = order is CityOrder.MarketClose || order is CityOrder.MarketUnbid || order is CityOrder.MarketAnswer && !order.yes
        if (!ends) MarketRules.closed(me.city, now)?.let { throw Refusal(it) }
        return when (order) {
            is CityOrder.MarketSell -> sell(store, me, order, now)
            is CityOrder.MarketClose -> close(store, me, order.stall, now)
            is CityOrder.MarketTake -> take(store, me, order.stall, now)
            is CityOrder.MarketBid -> bid(store, me, order, now)
            is CityOrder.MarketUnbid -> {
                val bid = me.bids.firstOrNull { it.id == order.bid } ?: throw Refusal("This offer is already over")
                val seller = find(store, bid.stall, now)?.seller
                drop(me, bid).also { store.commit(it) }.also { seller?.let { s -> tell(store, s) } }
            }
            is CityOrder.MarketAnswer -> answer(store, me, order, now)
            is CityOrder.MarketCounter -> counter(store, me, order, now)
            is CityOrder.MarketAgree -> {
                val bid = me.bids.firstOrNull { it.id == order.bid } ?: throw Refusal("This offer is already over")
                val price = bid.counter ?: throw Refusal("The seller has not answered yet")
                val at = find(store, bid.stall, now) ?: throw Refusal("Somebody else was faster")
                deal(store, at, me, price, bid.items, bid, now, byBuyer = true)
            }
            else -> throw Refusal("Unknown order")
        }
    }

    private fun price(coins: Long) = coins.also { if (it !in 0..MarketRules.MAX_COINS) throw Refusal("Use a price up to ${MarketRules.MAX_COINS} coins") }

    private fun promised(a: Account, id: Long): Item {
        val item = a.items.firstOrNull { it.id == id } ?: throw Refusal("You don't have this any more")
        MarketRules.refusal(item)?.let { throw Refusal(it) }
        return item
    }

    private fun List<Item>.onTable(ids: Collection<Long>) = map { if (it.id in ids) it.copy(place = ItemPlace.MARKET) else it }

    private fun sell(store: WorldStore, me: Account, o: CityOrder.MarketSell, now: Long): Account {
        val item = promised(me, o.item)
        val coins = price(o.coins)
        if (o.wants?.let(ItemRules::known) == false) throw Refusal("Unknown item")
        if (o.wants == item.kind) throw Refusal("Ask for something else in return")
        if (me.stalls.size >= MarketRules.MAX_STALLS) throw Refusal("You can sell ${MarketRules.MAX_STALLS} things at once")
        val out = me.copy(items = me.items.onTable(listOf(item.id)), stalls = me.stalls + Stall(newId(), item.id, coins, o.wants, now))
        store.commit(out)
        return out
    }

    private fun close(store: WorldStore, me: Account, id: Long, now: Long): Account {
        if (me.stalls.none { it.id == id }) throw Refusal("This is already over")
        val out = tidy(store, me.copy(stalls = me.stalls.filter { it.id != id }), now)
        store.commit(out)
        for (o in offers(store, id)) tell(store, o.buyer)
        return out
    }

    private fun take(store: WorldStore, me: Account, id: Long, now: Long): Account {
        val at = find(store, id, now) ?: throw Refusal("Somebody else was faster")
        if (at.stall.coins == 0L && at.stall.wants == null) throw Refusal("Make an offer for this one")
        val part = at.stall.wants?.let { kind ->
            // Loose ones go first: the vault is for what its owner wants to keep.
            me.items.filter { it.kind == kind && MarketRules.refusal(it) == null }.minByOrNull { it.place.ordinal }
                ?: throw Refusal("You need a ${ItemRules.label(kind)} for this")
        }
        // An earlier offer for the same thing pays for it, too.
        val before = me.bids.firstOrNull { it.stall == id }
        return deal(store, at, before?.let { drop(me, it) } ?: me, at.stall.coins, listOfNotNull(part?.id), null, now, byBuyer = true)
    }

    private fun bid(store: WorldStore, me: Account, o: CityOrder.MarketBid, now: Long): Account {
        val at = find(store, o.stall, now) ?: throw Refusal("This is already over")
        if (at.seller.owner == me.owner) throw Refusal("This is your own")
        val coins = price(o.coins)
        // A better offer takes the place of the old one.
        val free = me.bids.firstOrNull { it.stall == o.stall }?.let { drop(me, it) } ?: me
        val items = o.items.distinct().map { promised(free, it) }
        when {
            coins == 0L && items.isEmpty() -> throw Refusal("Offer coins or an item")
            items.size > MarketRules.MAX_PARTS -> throw Refusal("Offer up to ${MarketRules.MAX_PARTS} items")
            free.city.coins < coins -> throw Refusal("Not enough coins")
            free.bids.size >= MarketRules.MAX_BIDS -> throw Refusal("You can make ${MarketRules.MAX_BIDS} offers at once")
        }
        val kind = at.seller.items.first { it.id == at.stall.item }.kind
        val ids = items.map { it.id }
        val out = free.copy(
            city = free.city.copy(coins = free.city.coins - coins), items = free.items.onTable(ids),
            bids = free.bids + Bid(newId(), o.stall, kind, coins, ids, now),
        )
        store.commit(out)
        tell(store, at.seller)
        return out
    }

    /** [a] with everything back that it offered. */
    private fun drop(a: Account, bid: Bid): Account = a.copy(
        bids = a.bids.filter { it.id != bid.id }, city = a.city.copy(coins = a.city.coins + bid.coins),
        items = bid.items.mapNotNull { id -> a.items.firstOrNull { it.id == id } }.fold(a.items) { items, item -> ItemRules.received(a.city, items, item) },
    )

    /** The offer [id] for one of the stalls of [me]. */
    private fun offered(store: WorldStore, me: Account, id: Long, now: Long): Pair<Stall, Offered> {
        val buyer = store.all.firstOrNull { a -> a.bids.any { it.id == id } }?.let { tidy(store, it, now) }
        val bid = buyer?.bids?.firstOrNull { it.id == id } ?: throw Refusal("This offer is already over")
        val stall = me.stalls.firstOrNull { it.id == bid.stall } ?: throw Refusal("This offer is already over")
        return stall to Offered(buyer, bid)
    }

    private fun answer(store: WorldStore, me: Account, o: CityOrder.MarketAnswer, now: Long): Account {
        val (stall, from) = offered(store, me, o.bid, now)
        if (o.yes) return deal(store, Found(me, stall), from.buyer, from.bid.coins, from.bid.items, from.bid, now, byBuyer = false)
        val back = drop(from.buyer, from.bid).let {
            it.copy(trades = book(it, Trade(now, TradeEnd.DECLINED, from.bid.kind, from.bid.coins, name = me.name, ai = me.ai != null)))
        }
        store.commit(me, back)
        tell(store, back)
        return me
    }

    private fun counter(store: WorldStore, me: Account, o: CityOrder.MarketCounter, now: Long): Account {
        val (_, from) = offered(store, me, o.bid, now)
        if (price(o.coins) == from.bid.coins) throw Refusal("That is what was offered. Accept it, or ask for something else.")
        val asked = from.buyer.copy(bids = from.buyer.bids.map { if (it.id == from.bid.id) it.copy(counter = o.coins) else it })
        store.commit(me, asked)
        tell(store, asked)
        return me
    }

    private fun book(a: Account, t: Trade) = (listOf(t) + a.trades).take(MarketRules.BOOK)

    /** The thing on the stall and its price change hands; returns the one who gave the order. */
    private fun deal(store: WorldStore, at: Found, buyer: Account, coins: Long, parts: List<Long>, bid: Bid?, now: Long, byBuyer: Boolean): Account {
        val seller = at.seller
        if (seller.owner == buyer.owner) throw Refusal("This is your own")
        val purse = buyer.city.coins + (bid?.coins ?: 0) - coins
        if (purse < 0) throw Refusal(if (byBuyer) "Not enough coins" else "${buyer.name} can't pay that any more")
        val sold = seller.items.first { it.id == at.stall.item }
        val given = parts.map { id -> buyer.items.first { it.id == id } }
        val fee = MarketRules.fee(CityState(0, now, 0, 0, 0, rules = store.meta.rules, worldMs = store.startMs), coins)
        val line = Trade(now, TradeEnd.SOLD, sold.kind, coins, fee, given.map { it.kind }, buyer.name, buyer.ai != null)
        val from = seller.copy(
            city = seller.city.copy(coins = seller.city.coins + coins - fee), stalls = seller.stalls - at.stall, trades = book(seller, line),
            items = given.fold(seller.items - sold) { items, item -> ItemRules.received(seller.city, items, item) },
        )
        val to = buyer.copy(
            city = buyer.city.copy(coins = purse), bids = buyer.bids.filter { it.stall != at.stall.id },
            trades = book(buyer, line.copy(end = TradeEnd.BOUGHT, fee = 0, name = seller.name, ai = seller.ai != null)),
            items = ItemRules.received(buyer.city, buyer.items.filter { it.id !in parts }, sold),
        )
        store.commit(from, to)
        if (from.ai == null || to.ai == null) traded(coins, fee)
        tell(store, if (byBuyer) from else to)
        for (o in offers(store, at.stall.id)) tell(store, o.buyer)
        return if (byBuyer) to else from
    }

    // ------------------------------------------------------------ looking

    private fun shown(a: Account, s: Stall, bids: Int) =
        StallView(s.id, a.items.first { it.id == s.item }.kind, a.name, a.ai != null, s.coins, s.wants, s.sinceMs + MarketRules.LIFE_MS, bids)

    fun view(store: WorldStore, owner: String, now: Long): MarketView {
        val me = store.account(owner)?.let { tidy(store, it, now) }
        if (me == null || store.meta.phase == WorldPhase.ENDED) return MarketView(store.id)
        val offers = store.all.flatMap { a -> (if (a.owner == owner) me else a).let { b -> b.bids.map { Offered(b, it) } } }.groupBy { it.bid.stall }
        val open = store.all.flatMap { a -> a.stalls.filter { alive(a, it, now) }.map { Found(a, it) } }.associateBy { it.stall.id }
        fun show(f: Found) = shown(f.seller, f.stall, offers[f.stall.id]?.size ?: 0)
        fun show(o: Offered, other: Account) = BidView(
            o.bid.id, o.bid.stall, o.bid.kind, other.name, other.ai != null, o.bid.coins,
            o.bid.items.mapNotNull { id -> o.buyer.items.firstOrNull { it.id == id }?.kind }, o.bid.counter,
        )
        val (mine, others) = open.values.partition { it.seller.owner == owner }
        return MarketView(
            store.id,
            others.sortedByDescending { it.stall.sinceMs }.take(200).map(::show), mine.map(::show),
            mine.flatMap { f -> offers[f.stall.id].orEmpty().map { show(it, it.buyer) } },
            me.bids.mapNotNull { b -> open[b.stall]?.let { show(Offered(me, b), it.seller) } },
            me.trades, prices(store, now),
        )
    }

    /** What was paid in coins alone during the last weeks, on average. */
    private fun prices(store: WorldStore, now: Long): Map<String, Long> =
        store.all.asSequence().flatMap { it.trades }.filter { it.end == TradeEnd.SOLD && it.items.isEmpty() && it.ms > now - 2 * MarketRules.LIFE_MS }
            .groupBy { it.kind }.mapValues { (_, t) -> t.sumOf { it.coins } / t.size }

    // ------------------------------------------------------------ rulers played by the server

    /** What an AI does on the market during one visit: it answers offers, buys what it needs and sells what it doesn't. */
    fun visit(store: WorldStore, owner: String, level: AiLevel, now: Long, chance: () -> Double) {
        fun me() = tidy(store, store.account(owner)!!, now)
        // Something may have happened meanwhile that makes an order impossible: then it simply doesn't happen.
        fun act(order: CityOrder): Boolean = runCatching { order(store, me(), order, now) }.onFailure { if (it !is Refusal) throw it }.isSuccess
        if (MarketRules.closed(me().city, now) != null || me().city.raid != null || me().city.siege != null) return
        val greed = when (level) { AiLevel.EASY -> 0.8; AiLevel.NORMAL -> 1.0; AiLevel.HARD -> 1.15 }

        for (stall in me().stalls) {
            val a = me()
            val kind = a.items.firstOrNull { it.id == stall.item }?.kind ?: continue
            val ask = if (stall.coins > 0) stall.coins.toDouble() else MarketRules.worth(kind) * greed
            for (o in offers(store, stall.id).sortedByDescending { it.bid.coins }) {
                val items = o.bid.items.sumOf { id -> o.buyer.items.firstOrNull { it.id == id }?.let { MarketRules.worth(it.kind) } ?: 0L } * 0.85
                val value = o.bid.coins + items
                when {
                    value >= ask * 0.92 -> if (act(CityOrder.MarketAnswer(o.bid.id, true))) break
                    // The other side has to say something now.
                    o.bid.counter != null -> Unit
                    value >= ask * 0.5 -> act(CityOrder.MarketCounter(o.bid.id, (ask * 0.96 - items).toLong().coerceAtLeast(o.bid.coins + 1)))
                    else -> act(CityOrder.MarketAnswer(o.bid.id, false))
                }
            }
        }
        for (b in me().bids) b.counter?.let { if (it <= MarketRules.worth(b.kind) * 1.1) act(CityOrder.MarketAgree(b.id)) else act(CityOrder.MarketUnbid(b.id)) }

        val a = me()
        fun useful(kind: String) = ItemRules.useful(a.city, kind) && a.items.count { it.kind == kind } < 3
        val wanted = store.all.filter { it.owner != owner }.flatMap { s -> s.stalls.filter { alive(s, it, now) && it.wants == null }.map { Found(s, it) } }
            .mapNotNull { f -> f.seller.items.first { it.id == f.stall.item }.kind.takeIf(::useful)?.let { f to it } }
            .sortedBy { (f, kind) -> f.stall.coins.toDouble() / MarketRules.worth(kind) }
        for ((f, kind) in wanted.take(5)) {
            val worth = MarketRules.worth(kind)
            val price = f.stall.coins
            val purse = me().city.coins
            if (price in 1..(worth * (if (level == AiLevel.EASY) 1.4 else 1.1)).toLong() && purse >= price * 5 / 4) {
                act(CityOrder.MarketTake(f.stall.id))
                break
            }
            val offer = (worth * (0.7 + 0.25 * chance())).toLong()
            if (a.bids.isEmpty() && purse >= offer * 3 / 2 && price < worth * 3 && chance() < 0.4) {
                act(CityOrder.MarketBid(f.stall.id, offer))
                break
            }
        }

        if (a.stalls.size < 3 && chance() < 0.4) {
            val spare = me().items.filter { MarketRules.refusal(it) == null }.groupBy { it.kind }
                .flatMap { (kind, all) -> if (ItemRules.useful(a.city, kind)) all.drop(3) else all }.firstOrNull() ?: return
            act(CityOrder.MarketSell(spare.id, (MarketRules.worth(spare.kind) * greed * (0.85 + 0.4 * chance())).toLong() / 10 * 10))
        }
    }

    // ------------------------------------------------------------ the keeper

    internal class Shown(val owner: String, val seller: String, val ai: Boolean, val stall: StallView, val sinceMs: Long)
    internal class Deal(val seller: String, val owner: String, val trade: Trade)

    fun stalls(store: WorldStore, now: Long): List<Shown> = store.all.flatMap { a ->
        a.stalls.filter { alive(a, it, now) }.map { Shown(a.owner, a.name, a.ai != null, shown(a, it, offers(store, it.id).size), it.sinceMs) }
    }.sortedByDescending { it.sinceMs }

    /** Every deal that is still in somebody's book, the latest first. */
    fun deals(store: WorldStore): List<Deal> =
        store.all.flatMap { a -> a.trades.filter { it.end == TradeEnd.SOLD }.map { Deal(a.name, a.owner, it) } }.sortedByDescending { it.trade.ms }.take(200)

    /** Takes a stall down against its owner's will; returns the owner. */
    fun takeDown(store: WorldStore, id: Long, now: Long): Account {
        val a = find(store, id, now)?.seller ?: throw Refusal("This is not on the market any more")
        return close(store, a, id, now).also { tell(store, it) }
    }
}
