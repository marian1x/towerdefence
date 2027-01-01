package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The market of an online world: rulers sell jewels, artifacts and skins to each other for coins, for another
 * item, or for both. Everything promised here is taken out of its owner's hands at once and held by the server, so
 * a deal can always be kept. Only the server changes anything; these are the rules and messages both sides know.
 */

/** Something on offer: the item [item] of the account that holds this. It never changes; a new price is a new stall. */
@Serializable
data class Stall(
    val id: Long,
    val item: Long,
    /** The price; with [coins] 0 and nothing wanted, rulers can only make offers. */
    val coins: Long,
    /** Kind of an item that is part of the price. */
    val wants: String? = null,
    val sinceMs: Long,
)

/** An offer for somebody's [stall]. The coins and items already lie on the table: their owner can't use them. */
@Serializable
data class Bid(
    val id: Long,
    val stall: Long,
    /** Kind of the item this is for. */
    val kind: String,
    val coins: Long,
    val items: List<Long> = emptyList(),
    val sinceMs: Long,
    /** The seller would agree to this many coins, together with the same items. */
    val counter: Long? = null,
)

@Serializable
enum class TradeEnd { SOLD, BOUGHT,
    /** The seller didn't want this offer. */
    DECLINED,
}

/** A line in a ruler's trade book. */
@Serializable
data class Trade(
    val ms: Long,
    val end: TradeEnd,
    /** What was on the stall. */
    val kind: String,
    val coins: Long,
    /** What the market kept of the coins. */
    val fee: Long = 0,
    /** Items that were part of the price. */
    val items: List<String> = emptyList(),
    /** The other ruler. */
    val name: String,
    val ai: Boolean = false,
)

object MarketRules {
    const val MAX_STALLS = 10
    const val MAX_BIDS = 10
    /** Items in one offer. */
    const val MAX_PARTS = 4
    const val MAX_COINS = 1_000_000L
    /** A stall closes by itself after this time, and its item comes home. */
    const val LIFE_MS = 14 * WorldTime.DAY_MS
    const val BOOK = 30

    /** What the market keeps of [coins]. */
    /** The fee at this moment: the Grand Market is free. */
    fun fee(city: CityState, coins: Long): Long = if (city.event == EventKind.GRAND_MARKET) 0 else fee(city.rules, coins)
    fun fee(rules: WorldRules, coins: Long): Long =
        if (coins <= 0 || rules.marketFee <= 0) 0 else (coins * rules.marketFee / 100).coerceAtLeast(1)

    /** From when on the ruler of [city] may trade. */
    fun opensMs(city: CityState): Long = city.deeds.joinedMs + city.rules.marketDays * WorldTime.DAY_MS

    /** Why the ruler of [city] can't trade at [now], or null. */
    fun closed(city: CityState, now: Long): String? = when {
        !city.rules.market -> "There is no market in this world"
        now < opensMs(city) -> "The market opens for you later"
        else -> null
    }

    /** Why [item] can't be given away, or null. */
    fun refusal(item: Item): String? = when (item.place) {
        ItemPlace.BAG, ItemPlace.VAULT -> null
        ItemPlace.GROUND -> "Pick it up first"
        ItemPlace.WORN -> "Take the skin off first"
        ItemPlace.MARKET -> "This is already on the market"
    }

    /** A fair price in coins, as a first guess and for the rulers played by the server. */
    fun worth(kind: String): Long {
        Jewel.of(kind)?.let {
            if (it.great) return worth(it.colour.kind) * 7 / 2
            return when (it) {
                Jewel.EMERALD -> 500
                Jewel.RUBY, Jewel.TOPAZ -> 600
                Jewel.SAPPHIRE, Jewel.AMETHYST -> 700
                else -> 6_000
            }
        }
        Artifact.of(kind)?.let {
            return when (it) {
                Artifact.SCALE, Artifact.GEAR, Artifact.RUNE -> 900
                Artifact.SEAL -> 1_100
                Artifact.SHARD -> 3_000
            }
        }
        val skin = KeepSkin.of(kind) ?: return 0
        if (skin.event) return 15_000
        return (skin.coins + skin.parts.entries.sumOf { (a, n) -> worth(a.kind) * n }) * 4 / 5
    }
}

// ---------------------------------------------------------------------------------- what the phone sees

/** A stall as everybody sees it. */
@Serializable
data class StallView(
    val id: Long,
    val kind: String,
    val seller: String,
    val ai: Boolean = false,
    val coins: Long,
    val wants: String? = null,
    val untilMs: Long,
    /** How many rulers have made an offer. */
    val bids: Int = 0,
)

/** An offer as its maker and the seller see it. */
@Serializable
data class BidView(
    val id: Long,
    val stall: Long,
    val kind: String,
    /** The other ruler. */
    val name: String,
    val ai: Boolean = false,
    val coins: Long,
    val items: List<String> = emptyList(),
    val counter: Long? = null,
)

/** Player -> server: what is on the market of world [worldId]? */
@Serializable @SerialName("mRead")
data class MarketRead(val worldId: String) : NetMsg()

@Serializable @SerialName("mList")
data class MarketView(
    val worldId: String,
    /** Everybody else's stalls, the newest first. */
    val stalls: List<StallView> = emptyList(),
    val mine: List<StallView> = emptyList(),
    /** Offers for the player's stalls, and the player's own offers. */
    val got: List<BidView> = emptyList(),
    val sent: List<BidView> = emptyList(),
    val book: List<Trade> = emptyList(),
    /** What the latest buyers paid on average, by kind. */
    val prices: Map<String, Long> = emptyMap(),
) : NetMsg()
