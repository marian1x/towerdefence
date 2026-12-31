package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Artifact
import com.marian1x.agesofsiege.core.BidView
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.core.MarketRules
import com.marian1x.agesofsiege.core.MarketView
import com.marian1x.agesofsiege.core.StallView
import com.marian1x.agesofsiege.core.TradeEnd
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.UiSound
import java.util.Locale

private val Warm = Color(0xFFFFB070)

private fun coins(n: Long): String = String.format(Locale.US, "%,d", n)

/** What buyers paid lately, or a first guess. */
private fun MarketView.usual(kind: String): Long = prices[kind] ?: MarketRules.worth(kind)

/** Rulers sell jewels, artifacts and skins to each other. */
@Composable
internal fun MarketDialog(c: GameController) {
    val play = c.city ?: return
    val city = play.city ?: return
    var tab by remember { mutableIntStateOf(if (play.offers > 0) 1 else 0) }
    GameDialog("Market", width = 660, onClose = { c.hud.overlay = Overlay.NONE }) {
        val market = play.market
        val got = market?.got?.count { it.counter == null } ?: 0
        val answered = market?.sent?.count { it.counter != null } ?: 0
        // Always as high as the screen allows, so the buttons don't move from page to page.
        Column(Modifier.fillMaxWidth().heightIn(min = 340.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipRow(listOf("Buy", if (got > 0) "Sell · $got" else "Sell", if (answered > 0) "My offers · $answered" else "My offers", "Trade book"), tab) { tab = it }
            Spacer(Modifier.weight(1f))
            VectorIcon(GameIcon.CROWN, color = GoldLight, size = 16.dp)
            Spacer(Modifier.width(4.dp))
            GameText(coins(city.coins), fontFamily = GameFont, fontSize = 16.sp, color = GoldLight)
        }
        Spacer(Modifier.height(8.dp))
        val opens = MarketRules.opensMs(city)
        if (!city.rules.market) GameText("There is no market in this world.", color = TextDim, fontSize = 13.sp)
        else if (play.nowMs < opens) GameText(
            "New rulers may trade after ${city.rules.marketDays} days. The market opens for you in ${span(opens - play.nowMs)}. Until then you can look around.",
            color = Warm, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 6.dp),
        )
        if (market == null) GameText("Asking the server…", color = TextDim, fontSize = 13.sp) else when (tab) {
            0 -> Buy(c, play, city, market)
            1 -> Sell(c, play, city, market)
            2 -> Sent(c, play, city, market)
            else -> Book(play, market)
        }
        }
    }
}

private fun span(ms: Long): String = (ms / 60_000L).coerceAtLeast(1L).let { m ->
    if (m >= 1440) "${m / 1440} d ${m / 60 % 24} h" else if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

/** Coins and the kinds of items that belong to a price. */
@Composable
private fun PriceTag(amount: Long, items: List<String>, enough: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (amount > 0) {
            VectorIcon(GameIcon.CROWN, color = GoldLight, size = 14.dp)
            GameText(coins(amount), fontFamily = GameFont, fontSize = 15.sp, color = if (enough) Color.White else Warm)
        }
        for ((kind, all) in items.groupBy { it }) {
            ItemIcon(kind, 16.dp)
            GameText((if (all.size > 1) "${all.size}× " else "") + ItemRules.label(kind), fontSize = 12.sp)
        }
    }
}

@Composable
private fun Line(kind: String, title: String, text: String, rim: Color = kindColor(kind).copy(alpha = 0.55f), below: (@Composable () -> Unit)? = null, end: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 10.dp, rim = rim).padding(horizontal = 11.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(kind, 26.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                GameText(title, fontFamily = GameFont, fontSize = 15.sp, color = kindColor(kind), maxLines = 1)
                GameText(text, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { end() }
        }
        below?.invoke()
    }
}

/** Sets a number of coins with taps, without a keyboard over the game. */
@Composable
private fun CoinPicker(value: Long, max: Long, onChange: (Long) -> Unit) {
    var step by remember { mutableLongStateOf(100L) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable
        fun turn(sign: Int) = Box(
            Modifier.raised(Face.Blue, 9.dp, 3.dp).clickable { UiSound.click(); onChange((value + sign * step).coerceIn(0L, max)) }.padding(start = 13.dp, end = 13.dp, top = 5.dp, bottom = 8.dp),
        ) { GameText(if (sign < 0) "−" else "+", fontFamily = GameFont, fontSize = 17.sp) }
        turn(-1)
        Row(Modifier.widthIn(min = 92.dp).tray(PanelCardBg, 8.dp).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            VectorIcon(GameIcon.CROWN, color = GoldLight, size = 14.dp)
            Spacer(Modifier.width(5.dp))
            GameText(coins(value), fontFamily = GameFont, fontSize = 16.sp)
        }
        turn(1)
        Spacer(Modifier.width(4.dp))
        for (s in listOf(1L, 10L, 100L, 1000L)) {
            val on = s == step
            GameText(
                coins(s), fontSize = 12.sp, fontFamily = GameFont, color = if (on) GoldLight else TextDim,
                modifier = Modifier.tray(if (on) Color(0xFF3B3F78) else PanelCardBg, 7.dp, rim = if (on) Gold else PanelBorderSoft)
                    .clickable { UiSound.click(); step = s }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------- buying

@Composable
private fun Buy(c: GameController, play: CityPlay, city: CityState, m: MarketView) {
    var show by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Long?>(null) }
    ChipRow(listOf("Everything", "Jewels", "Artifacts", "Skins"), show) { show = it }
    Spacer(Modifier.height(5.dp))
    val list = m.stalls.filter {
        when (show) {
            1 -> Jewel.of(it.kind) != null
            2 -> Artifact.of(it.kind) != null
            3 -> KeepSkin.of(it.kind) != null
            else -> true
        }
    }
    if (list.isEmpty()) GameText(
        if (m.stalls.isEmpty()) "Nobody sells anything at the moment. Be the first: raiders and warlords drop what others need." else "Nothing of this kind is for sale.",
        color = TextDim, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 10.dp),
    )
    val free = play.online && !play.forging && MarketRules.closed(city, play.nowMs) == null
    for (s in list) {
        val offered = m.sent.any { it.stall == s.id }
        val priced = s.coins > 0 || s.wants != null
        val able = city.coins >= s.coins && (s.wants == null || play.items.any { it.kind == s.wants && MarketRules.refusal(it) == null })
        Line(
            s.kind, ItemRules.label(s.kind), seller(s) + " · " + (Jewel.of(s.kind)?.effect ?: Artifact.of(s.kind)?.text ?: KeepSkin.of(s.kind)?.text.orEmpty()),
            below = if (open != s.id) null else ({ Offer(c, play, city, m, s) { open = null } }),
        ) {
            if (priced) PriceTag(s.coins, listOfNotNull(s.wants), able) else GameText("Make an offer", color = GoldLight, fontSize = 12.sp)
            NavButton(if (offered) "OFFERED" else "OFFER", highlight = open == s.id) { open = if (open == s.id) null else s.id }
            if (priced) MenuButton("BUY", success = true, enabled = free && able) { c.marketOrder(CityOrder.MarketTake(s.id)) }
        }
    }
}

private fun seller(s: StallView) = s.seller + (if (s.ai) " (AI)" else "")

@Composable
private fun Offer(c: GameController, play: CityPlay, city: CityState, m: MarketView, s: StallView, done: () -> Unit) {
    val old = m.sent.firstOrNull { it.stall == s.id }
    val purse = city.coins + (old?.coins ?: 0)
    var amount by remember { mutableLongStateOf((if (s.coins > 0) s.coins * 8 / 10 else m.usual(s.kind) * 8 / 10).coerceAtMost(purse)) }
    var parts by remember { mutableStateOf<List<Long>>(emptyList()) }
    val mine = play.items.filter { MarketRules.refusal(it) == null }
    Column(Modifier.padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { CoinPicker(amount, purse) { amount = it } }
            MenuButton("SEND OFFER", primary = true, enabled = play.online && !play.forging && (amount > 0 || parts.isNotEmpty())) {
                if (c.marketOrder(CityOrder.MarketBid(s.id, amount, parts))) done()
            }
        }
        GameText(
            "What you offer is set aside until ${s.seller} answers. You can take it back at any time." + (if (old != null) " It replaces your earlier offer." else ""),
            color = TextDim, fontSize = 11.sp, lineHeight = 14.sp,
        )
        if (mine.isNotEmpty()) {
            GameText("Add up to ${MarketRules.MAX_PARTS} of your own things:", color = GoldLight, fontSize = 11.sp)
            Things(mine, parts) { all ->
                val on = all.count { it in parts }
                // Every tap adds one more; after the last one it starts again.
                parts = if (on < all.size && parts.size < MarketRules.MAX_PARTS) parts + all.first { it !in parts } else parts - all.toSet()
            }
        }
    }
}

/** The player's things to choose from, equal ones in one stack. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Things(items: List<Item>, chosen: List<Long>, onTap: (List<Long>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (kind in ItemRules.kinds) {
            val all = items.filter { it.kind == kind }.sortedBy { it.place.ordinal }.map { it.id }.ifEmpty { continue }
            val n = all.count { it in chosen }
            val on = n > 0
            Row(
                Modifier.tray(if (on) Color(0xFF3B3F78) else PanelCardBg, 8.dp, rim = if (on) Gold else kindColor(kind).copy(alpha = 0.5f))
                    .clickable { UiSound.click(); onTap(all) }.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ItemIcon(kind, 17.dp)
                Spacer(Modifier.width(5.dp))
                GameText(ItemRules.label(kind) + (if (all.size > 1) (if (on) "  $n/${all.size}" else "  ×${all.size}") else ""), fontSize = 12.sp, color = if (on) GoldLight else Color.White)
            }
        }
    }
}

// ---------------------------------------------------------------------------- selling

@Composable
private fun Sell(c: GameController, play: CityPlay, city: CityState, m: MarketView) {
    val free = play.online && !play.forging
    for (s in m.mine) {
        Line(s.kind, ItemRules.label(s.kind), "Your stall closes in ${span(s.untilMs - play.nowMs)}") {
            if (s.coins > 0 || s.wants != null) PriceTag(s.coins, listOfNotNull(s.wants)) else GameText("Open to offers", color = GoldLight, fontSize = 12.sp)
            NavButton("TAKE BACK") { if (free) c.marketOrder(CityOrder.MarketClose(s.id)) }
        }
        for (b in m.got.filter { it.stall == s.id }.sortedByDescending { it.coins }) Got(c, play, city, b)
    }
    var chosen by remember { mutableStateOf<Item?>(null) }
    val mine = play.items.filter { MarketRules.refusal(it) == null }
    SectionLabel("Put something up for sale (${m.mine.size} of ${MarketRules.MAX_STALLS})")
    if (mine.isEmpty()) {
        GameText("You have nothing to sell. Jewels, artifacts and skins can be sold here; a skin the Keep wears has to be taken off first.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        return
    }
    val item = chosen?.takeIf { it in mine }
    if (item != null) {
        SellForm(c, play, city, m, item) { chosen = null }
        Spacer(Modifier.height(8.dp))
    }
    Things(mine, listOfNotNull(item?.id)) { all -> chosen = if (item?.id in all) null else mine.first { it.id == all[0] } }
    if (item == null) GameText(
        (if (MarketRules.fee(city, 100) == 0L) "The market takes no fee today. " else "The market keeps ${city.rules.marketFee}% of the coins. ") + "Things on the market can still be stolen when your Keep falls.",
        color = TextDim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun SellForm(c: GameController, play: CityPlay, city: CityState, m: MarketView, item: Item, done: () -> Unit) {
    val usual = m.usual(item.kind)
    var amount by remember(item.id) { mutableLongStateOf(usual) }
    var wants by remember(item.id) { mutableStateOf<String?>(null) }
    var picking by remember(item.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().tray(PanelCardBg, 11.dp, rim = Gold).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(item.kind, 22.dp)
            Spacer(Modifier.width(7.dp))
            GameText("Price for your ${ItemRules.label(item.kind)}", fontFamily = GameFont, fontSize = 15.sp, modifier = Modifier.weight(1f))
            GameText((if (item.kind in m.prices) "Paid lately: " else "A fair price: ") + coins(usual), color = GoldLight, fontSize = 12.sp)
        }
        CoinPicker(amount, MarketRules.MAX_COINS) { amount = it }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameText("plus an item:", color = TextDim, fontSize = 12.sp)
            NavButton(wants?.let(ItemRules::label) ?: "NO ITEM", highlight = picking) { picking = !picking }
            if (wants != null) NavButton("CLEAR", icon = GameIcon.CLOSE) { wants = null }
        }
        if (picking) Kinds(item.kind, wants) { wants = it; picking = false }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val fee = MarketRules.fee(city, amount)
            GameText(
                if (amount == 0L && wants == null) "Without a price, others can only make offers." else "You receive ${coins(amount - fee)} coins" + (if (wants != null) " and a ${ItemRules.label(wants!!)}" else "") + ". Others may also make offers.",
                color = TextDim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            MenuButton("SELL", primary = true, enabled = play.online && !play.forging && MarketRules.closed(city, play.nowMs) == null && m.mine.size < MarketRules.MAX_STALLS) {
                if (c.marketOrder(CityOrder.MarketSell(item.id, amount, wants))) done()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Kinds(not: String, chosen: String?, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (kind in ItemRules.kinds) if (kind != not) Row(
            Modifier.tray(if (kind == chosen) Color(0xFF3B3F78) else Color(0xFF252A55), 8.dp, rim = kindColor(kind).copy(alpha = 0.5f))
                .clickable { UiSound.click(); onPick(kind) }.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemIcon(kind, 16.dp)
            Spacer(Modifier.width(5.dp))
            GameText(ItemRules.label(kind), fontSize = 12.sp)
        }
    }
}

/** An offer for one of the player's stalls. */
@Composable
private fun Got(c: GameController, play: CityPlay, city: CityState, b: BidView) {
    var asking by remember(b.id) { mutableStateOf(false) }
    var amount by remember(b.id) { mutableLongStateOf(b.coins * 5 / 4 + 10) }
    val free = play.online && !play.forging
    Column(Modifier.fillMaxWidth().padding(start = 26.dp, top = 1.dp, bottom = 3.dp).tray(Color(0xFF252A55), 9.dp, rim = if (b.counter == null) Gold else PanelBorderSoft).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(1f)) {
                GameText("${b.name}${if (b.ai) " (AI)" else ""} offers", color = TextDim, fontSize = 11.sp)
                PriceTag(b.coins, b.items)
                b.counter?.let { GameText("You asked for ${coins(it)} coins instead", color = GoldLight, fontSize = 11.sp) }
            }
            NavButton("NO") { if (free) c.marketOrder(CityOrder.MarketAnswer(b.id, false)) }
            NavButton("ASK FOR MORE", highlight = asking) { asking = !asking }
            MenuButton("ACCEPT", success = true, enabled = free && MarketRules.closed(city, play.nowMs) == null) { c.marketOrder(CityOrder.MarketAnswer(b.id, true)) }
        }
        if (asking) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { CoinPicker(amount, MarketRules.MAX_COINS) { amount = it } }
            MenuButton("ASK", primary = true, enabled = free && amount != b.coins) { if (c.marketOrder(CityOrder.MarketCounter(b.id, amount))) asking = false }
        }
    }
}

// ---------------------------------------------------------------------------- own offers and history

@Composable
private fun Sent(c: GameController, play: CityPlay, city: CityState, m: MarketView) {
    if (m.sent.isEmpty()) GameText("You have made no offers. Whatever you offer is set aside, and comes back if the seller says no.", color = TextDim, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 10.dp))
    val free = play.online && !play.forging
    for (b in m.sent) {
        val counter = b.counter
        Line(
            b.kind, ItemRules.label(b.kind), if (counter == null) "Waiting for ${b.name}" else "${b.name} asks for ${coins(counter)} coins" + (if (b.items.isEmpty()) "" else " with the same things"),
            rim = if (counter == null) PanelBorderSoft else Gold,
        ) {
            PriceTag(b.coins, b.items)
            NavButton("TAKE BACK") { if (free) c.marketOrder(CityOrder.MarketUnbid(b.id)) }
            if (counter != null) MenuButton("AGREE", success = true, enabled = free && city.coins + b.coins >= counter) { c.marketOrder(CityOrder.MarketAgree(b.id)) }
        }
    }
}

@Composable
private fun Book(play: CityPlay, m: MarketView) {
    if (m.book.isEmpty()) GameText("Your deals are written down here.", color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
    for (t in m.book) {
        val who = t.name + (if (t.ai) " (AI)" else "")
        val what = when (t.end) {
            TradeEnd.SOLD -> "Sold to $who" + (if (t.fee > 0) ", fee ${coins(t.fee)}" else "")
            TradeEnd.BOUGHT -> "Bought from $who"
            TradeEnd.DECLINED -> "$who declined your offer"
        }
        Line(t.kind, ItemRules.label(t.kind), what, rim = if (t.end == TradeEnd.DECLINED) PanelBorderSoft else Success.copy(alpha = 0.6f)) {
            PriceTag(t.coins, t.items)
            GameText("${span(play.nowMs - t.ms)} ago", color = TextDim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 62.dp))
        }
    }
}
