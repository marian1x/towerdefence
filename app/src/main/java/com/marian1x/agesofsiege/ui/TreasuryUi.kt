package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Artifact
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.Burning
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.ForgeSpot
import com.marian1x.agesofsiege.core.Forged
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.core.KeepWork
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.UiSound

private val Warm = Color(0xFFFFB070)

private fun rgb(value: Int) = Color(0xFF000000 or value.toLong())

/** The colour of a jewel, an artifact or a skin. */
internal fun kindColor(kind: String): Color =
    rgb(Jewel.of(kind)?.rgb ?: Artifact.of(kind)?.rgb ?: KeepSkin.of(kind)?.trim ?: 0xFFFFFF)

@Composable
internal fun ItemIcon(kind: String, size: Dp, modifier: Modifier = Modifier) {
    val icon = when (kind) {
        Artifact.SCALE.kind -> GameIcon.SHIELD
        Artifact.GEAR.kind -> GameIcon.GEAR
        Artifact.RUNE.kind -> GameIcon.SNOWFLAKE
        Artifact.SEAL.kind -> GameIcon.TROPHY
        Artifact.SHARD.kind -> GameIcon.STAR
        else -> if (KeepSkin.of(kind) != null) GameIcon.CASTLE else GameIcon.GEM
    }
    if (Jewel.of(kind)?.great != true) return VectorIcon(icon, color = kindColor(kind), size = size, modifier = modifier)
    // Great jewels carry a star.
    Box(modifier.size(size)) {
        VectorIcon(icon, color = kindColor(kind), size = size)
        VectorIcon(GameIcon.STAR, color = GoldLight, size = size * 0.5f, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

/** Jewels of this kind that can be used. */
internal fun CityPlay.jewels(j: Jewel): Int = items.count { it.kind == j.kind && (it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT) }

private fun CityPlay.artifacts(a: Artifact): Int = items.count { it.kind == a.kind && it.place == ItemPlace.BAG }

/** Everything rare that a ruler owns. */
@Composable
internal fun TreasuryDialog(c: GameController) {
    val play = c.city ?: return
    val city = play.city ?: return
    var tab by remember { mutableIntStateOf(0) }
    GameDialog("Treasury", width = 620, onClose = { c.hud.overlay = Overlay.NONE }) {
        ChipRow(listOf("Jewels", "Keep weapons", "Keep skins"), tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        when (tab) {
            0 -> Jewels(c, play, city)
            1 -> {
                Artifacts(play)
                if (city.rules.charges > 0 && city.keepArchers + city.keepCannons > 0) GameText(
                    if (city.charges > 0) "Loaded: ${city.charges} charges, 1 for every battle." else "The weapons are silent. Burn a jewel to load them.",
                    color = if (city.charges > 0) GoldLight else Warm, fontSize = 12.sp,
                )
                for (work in KeepWork.entries) WorkCard(c, play, city, work)
            }
            else -> {
                Artifacts(play)
                Skins(c, play, city)
            }
        }
    }
}

@Composable
private fun Jewels(c: GameController, play: CityPlay, city: CityState) {
    val vault = play.items.count { it.place == ItemPlace.VAULT }
    val slots = ItemRules.vaultSlots(city.keepLevel)
    GameText(
        "Raiders drop them rarely; warlords, ruins and great beasts more often. Tap a tower or a building in your city to press a jewel into it for good, or burn a jewel here for something big right now.",
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
    )
    Spacer(Modifier.height(6.dp))
    Powers(play, city)
    Row(Modifier.fillMaxWidth().tray(PanelCardBg, 9.dp, rim = Color(0xFF7ED8FF)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        VectorIcon(GameIcon.LOCK, color = Color(0xFF7ED8FF), size = 16.dp)
        Spacer(Modifier.width(8.dp))
        GameText("Vault $vault of $slots", fontFamily = GameFont, fontSize = 14.sp)
        Spacer(Modifier.width(10.dp))
        GameText("Loose jewels can be stolen when your Keep falls. The vault and jewels in use are safe.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(4.dp))
    var open by remember { mutableStateOf<Jewel?>(null) }
    for (j in Jewel.entries) {
        val safe = play.items.filter { it.kind == j.kind && it.place == ItemPlace.VAULT }
        val loose = play.items.filter { it.kind == j.kind && it.place == ItemPlace.BAG }
        val offered = play.items.count { it.kind == j.kind && it.place == ItemPlace.MARKET }
        val usable = safe.size + loose.size
        val any = usable > 0 || offered > 0
        if (j.great && !any) continue
        Column(
            Modifier.fillMaxWidth().padding(vertical = 2.5.dp).alpha(if (any) 1f else 0.6f).tray(PanelCardBg, 10.dp, rim = if (any) kindColor(j.kind).copy(alpha = 0.7f) else PanelBorderSoft),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable(enabled = usable > 0) { UiSound.click(); open = if (open == j) null else j }.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ItemIcon(j.kind, 28.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    GameText(j.label, fontFamily = GameFont, fontSize = 15.sp, color = kindColor(j.kind))
                    GameText(j.effect, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
                }
                if (any) {
                    Column(horizontalAlignment = Alignment.End) {
                        if (safe.isNotEmpty()) GameText("${safe.size} in the vault", color = Color(0xFF7ED8FF), fontSize = 11.sp)
                        if (loose.isNotEmpty()) GameText("${loose.size} loose", color = Warm, fontSize = 11.sp)
                        if (offered > 0) GameText("$offered on the market", color = TextDim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (loose.isNotEmpty() && vault < slots) NavButton("LOCK UP", icon = GameIcon.LOCK) { c.protectJewel(loose[0].id, true) }
                    else if (safe.isNotEmpty()) NavButton("TAKE OUT") { c.protectJewel(safe[0].id, false) }
                    if (usable > 0) {
                        Spacer(Modifier.width(6.dp))
                        NavButton(if (open == j) "CLOSE" else "BURN", highlight = open != j) { open = if (open == j) null else j }
                    }
                } else GameText("none", color = TextDim, fontSize = 11.sp)
            }
            if (open == j && usable > 0) Uses(c, play, city, j)
        }
    }
    SectionLabel("Soldiers and Keep")
    ForgeCard(c, play, "Soldiers' armour", city.armor, "+${6 * city.armor}% strength and armour in every battle", ForgeSpot.ARMY, Jewel.SAPPHIRE) { ItemRules.fitArmy(it, city) }
    ForgeCard(c, play, "Heart of the Keep", city.keepGem, "+${4 * city.keepGem} health, +${5 * city.keepGem}% room in the store", ForgeSpot.KEEP, Jewel.AMETHYST) { ItemRules.fitKeep(it, city) }
}

/** What burned jewels are doing right now: the blessings and the charges of the Keep. */
@Composable
private fun Powers(play: CityPlay, city: CityState) {
    val now = play.nowMs
    val spells = city.blessings.filter { it.endsMs > now }
    if (spells.isEmpty() && city.rules.charges == 0) return
    Column(Modifier.fillMaxWidth().padding(bottom = 5.dp).tray(PanelCardBg, 9.dp, rim = Gold.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (b in spells) Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(GameIcon.FLAME, color = rgb(b.kind.rgb), size = 15.dp)
            Spacer(Modifier.width(8.dp))
            GameText(b.kind.label, fontFamily = GameFont, fontSize = 13.sp, color = rgb(b.kind.rgb))
            Spacer(Modifier.width(8.dp))
            GameText(b.kind.text, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
            GameText(duration(b.endsMs - now), color = GoldLight, fontSize = 12.sp)
        }
        if (city.rules.charges > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(GameIcon.BOLT, color = if (city.charges > 0) GoldLight else Warm, size = 15.dp)
            Spacer(Modifier.width(8.dp))
            GameText("${city.charges} charges", fontFamily = GameFont, fontSize = 13.sp, color = if (city.charges > 0) GoldLight else Warm)
            Spacer(Modifier.width(8.dp))
            GameText(
                "The weapons of your Keep use 1 in every battle. Help in the middle of a battle costs ${BurnRules.CHARM_COST}: knights, or walls that stand again.",
                color = TextDim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Everything that can be done with the jewel [j], and exactly what will happen. Burning takes a second tap. */
@Composable
private fun Uses(c: GameController, play: CityPlay, city: CityState, j: Jewel) {
    var sure by remember(j) { mutableStateOf<Burning?>(null) }
    val ready = play.online && !play.forging && !play.locked

    @Composable
    fun Use(what: Burning, icon: GameIcon, title: String, text: String, button: String, refusal: String?, act: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 11.dp, top = 2.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(icon, color = if (refusal == null) kindColor(j.kind) else TextDim, size = 19.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                GameText(title, fontFamily = GameFont, fontSize = 13.sp, color = if (refusal == null) Color.White else TextDim)
                GameText(refusal ?: text, color = if (refusal == null) TextDim else Warm, fontSize = 11.sp, lineHeight = 14.sp)
            }
            Spacer(Modifier.width(8.dp))
            SmallButton(if (sure == what) "SURE?" else button, if (sure == what) Face.Gold else Face.Green, ready && refusal == null) {
                if (sure == what) {
                    sure = null
                    act()
                } else sure = what
            }
        }
    }

    Box(Modifier.fillMaxWidth().padding(horizontal = 11.dp).height(1.dp).background(PanelBorderSoft))
    Spacer(Modifier.height(3.dp))
    val spells = BurnRules.blessings(j)
    val hours = BurnRules.blessMs(j, city.rules) / CityRules.HOUR_MS
    if (city.rules.blessHours > 0) Use(
        Burning.BLESSED, GameIcon.FLAME, spells.singleOrNull()?.label ?: "All five blessings",
        (spells.singleOrNull()?.text ?: "Stronger towers and soldiers, a tougher Keep, a faster army and twice the income") + " for $hours hours." +
            (if (spells.any { city.blessedUntil(it) > play.nowMs }) " It lengthens the one you have." else ""),
        "BLESS", BurnRules.refusal(Burning.BLESSED, j, city),
    ) { c.burnJewel(j.kind, Burning.BLESSED) }
    if (city.rules.charges > 0) Use(
        Burning.CHARGED, GameIcon.BOLT, "Load the Keep", "+${BurnRules.charges(j, city.rules)} charges for its weapons and for help in battle.", "LOAD",
        BurnRules.refusal(Burning.CHARGED, j, city),
    ) { c.burnJewel(j.kind, Burning.CHARGED) }
    if (city.era == Era.CYBERPUNK && city.rules.arkFuel > 0) Use(
        Burning.FUELED, GameIcon.STAR, "Fuel for the Ark", "+${j.worth} in the tanks. The Ark still needs ${BurnRules.fuelWanted(city).coerceAtLeast(0)}.", "FILL",
        BurnRules.refusal(Burning.FUELED, j, city),
    ) { c.burnJewel(j.kind, Burning.FUELED) }
    if (city.rules.bosses > 0) BurnRules.beast(j).let { beast ->
        Use(
            Burning.LURED, GameIcon.SKULL, "Lure a great beast",
            "The ${beast.label} comes to the lair of your province. It takes ${beast.armies} armies to bring it down, and its hoard is rich.", "LURE",
            if (city.keepLevel < 3) "The Keep must reach level 3 first" else null,
        ) { c.burnJewel(j.kind, Burning.LURED) }
    }
    val better = if (j.great) Jewel.DIAMOND else if (j == Jewel.DIAMOND) null else Jewel.greatOf(j)
    if (better != null) {
        val have = if (j.great) Jewel.entries.filter { it.great }.sumOf { play.jewels(it) } else play.jewels(j)
        Use(
            Burning.FUSED, GameIcon.GEM, "Fuse three into a ${better.label}",
            if (j.great) "Any three great jewels become one Diamond, and this never fails." else "It never breaks when you press it into something, and it burns like ${better.worth} small ones.",
            "FUSE", if (have < BurnRules.FUSE) "You have $have of ${BurnRules.FUSE}" + (if (j.great) " great jewels" else "") else null,
        ) { c.fuseJewels(better) }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Pips(now: Int, max: Int, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 1..max) Box(Modifier.size(9.dp).tray(if (i <= now) color else Color(0xFF2A2F5C), 3.dp, rim = if (i <= now) Color.White.copy(alpha = 0.5f) else PanelBorderSoft))
    }
}

/** Something of the whole city that takes jewels in steps. */
@Composable
private fun ForgeCard(c: GameController, play: CityPlay, name: String, step: Int, effect: String, spot: ForgeSpot, own: Jewel, fit: (Jewel) -> ItemRules.Fit) {
    var chosen by remember { mutableStateOf<Jewel?>(null) }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 10.dp, rim = kindColor(own.kind).copy(alpha = 0.6f)).padding(horizontal = 11.dp, vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText(name, fontFamily = GameFont, fontSize = 15.sp)
                    Spacer(Modifier.width(9.dp))
                    Pips(step, ItemRules.MAX_STEP, kindColor(own.kind))
                }
                GameText(if (step == 0) "${own.label} or Diamond" else effect, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
            }
            for (j in listOf(own, Jewel.greatOf(own), Jewel.DIAMOND)) {
                if (play.jewels(j) == 0 || fit(j).error != null) continue
                Spacer(Modifier.width(6.dp))
                val on = chosen == j
                Row(
                    Modifier.raised(if (play.forging) Face.Grey else if (on) Face.Gold else Face.Blue, 10.dp, 3.dp)
                        .clickable(enabled = !play.forging && play.online) {
                            UiSound.click()
                            if (on) {
                                chosen = null
                                c.useJewel(j.kind, spot)
                            } else chosen = j
                        }
                        .padding(start = 9.dp, end = 10.dp, top = 6.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ItemIcon(j.kind, 18.dp)
                    Spacer(Modifier.width(5.dp))
                    GameText(if (on) "SURE?" else "${ItemRules.chance(j, fit(j).step)}%", fontFamily = GameFont, fontSize = 14.sp)
                }
            }
        }
        chosen?.let { GameText(if (it.great || it == Jewel.DIAMOND) "It never fails. Tap again to press it in." else "The jewel is used up, whether it holds or breaks. Tap again to try.", color = Warm, fontSize = 11.sp) }
    }
}

@Composable
private fun Artifacts(play: CityPlay) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (a in Artifact.entries) {
            val n = play.artifacts(a)
            Column(
                Modifier.weight(1f).alpha(if (n > 0) 1f else 0.55f).tray(PanelCardBg, 10.dp, rim = if (n > 0) kindColor(a.kind).copy(alpha = 0.8f) else PanelBorderSoft).padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ItemIcon(a.kind, 24.dp)
                GameText("×$n", fontFamily = GameFont, fontSize = 14.sp, color = if (n > 0) GoldLight else TextDim)
                GameText(a.label, fontSize = 10.sp, color = Color.White, maxLines = 1)
            }
        }
    }
    GameText(
        "Artifacts come from warlords and from the Keeps of other rulers. Joined together they become something no coin can buy alone.",
        color = TextDim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(vertical = 5.dp),
    )
}

/** Coins and artifacts, those that are missing in orange. */
@Composable
private fun Price(play: CityPlay, city: CityState, coins: Int, parts: Map<Artifact, Int>) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (coins > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(GameIcon.CROWN, color = GoldLight, size = 14.dp)
            Spacer(Modifier.width(3.dp))
            GameText("$coins", fontSize = 12.sp, color = if (city.coins >= coins) Color.White else Warm)
        }
        for ((a, n) in parts) Row(verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(a.kind, 15.dp)
            Spacer(Modifier.width(3.dp))
            val have = play.artifacts(a)
            GameText("${minOf(have, n)}/$n", fontSize = 12.sp, color = if (have >= n) Color.White else Warm)
        }
    }
}

@Composable
private fun WorkCard(c: GameController, play: CityPlay, city: CityState, work: KeepWork) {
    val step = city.weapons(work)
    val cost = work.cost(step + 1)
    val why = ItemRules.refusal(work, city, play.items)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).tray(PanelCardBg, 11.dp, rim = if (why == null) Gold else PanelBorderSoft).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VectorIcon(if (work == KeepWork.ARCHERS) GameIcon.USERS else GameIcon.FLAME, color = GoldLight, size = 26.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(work.label, fontFamily = GameFont, fontSize = 16.sp)
                Spacer(Modifier.width(9.dp))
                Pips(step, KeepWork.MAX, Gold)
            }
            GameText(work.text + ". They defend your Keep in raids and sieges.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
            if (cost != null) {
                Spacer(Modifier.height(4.dp))
                Price(play, city, cost.coins, cost.parts)
                if (city.keepLevel < cost.keepLevel) GameText("Needs Keep level ${cost.keepLevel}", color = Warm, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        if (cost == null) GameText("COMPLETE", fontFamily = GameFont, fontSize = 14.sp, color = Success)
        else MenuButton(if (step == 0) "BUILD" else "ADD ONE", primary = true, enabled = why == null && play.online && !play.forging) { c.armKeep(work) }
    }
}

@Composable
private fun Skins(c: GameController, play: CityPlay, city: CityState) {
    if (city.keepSkin != null) Box(Modifier.padding(vertical = 3.dp)) { NavButton("TAKE THE SKIN OFF") { c.wearSkin(0L) } }
    for (skin in KeepSkin.entries) {
        val own = play.items.firstOrNull { it.kind == skin.kind && it.place == ItemPlace.WORN }
            ?: play.items.firstOrNull { it.kind == skin.kind && it.place != ItemPlace.MARKET }
        val worn = own?.place == ItemPlace.WORN
        val why = ItemRules.refusal(skin, city, play.items)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).tray(PanelCardBg, 11.dp, rim = if (worn) Gold else if (own != null) Success else PanelBorderSoft).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.raised(Face(rgb(skin.wall), rgb(skin.wall).copy(alpha = 0.8f), rgb(skin.trim)), 9.dp, 4.dp).padding(7.dp)) {
                VectorIcon(GameIcon.CASTLE, color = rgb(skin.trim), size = 24.dp)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                GameText(skin.label, fontFamily = GameFont, fontSize = 15.sp, color = if (worn) GoldLight else Color.White)
                GameText(skin.text, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
                if (own == null && !skin.event) {
                    Spacer(Modifier.height(3.dp))
                    Price(play, city, skin.coins, skin.parts)
                }
            }
            Spacer(Modifier.width(10.dp))
            when {
                worn -> GameText("WORN", fontFamily = GameFont, fontSize = 14.sp, color = GoldLight)
                own != null -> MenuButton("WEAR", primary = true, enabled = play.online && !play.forging) { c.wearSkin(own.id) }
                skin.event -> GameText("EVENT PRIZE", fontFamily = GameFont, fontSize = 12.sp, color = TextDim)
                else -> MenuButton(if (skin.parts.isEmpty()) "BUY" else "MAKE", enabled = why == null && play.online && !play.forging) { c.getSkin(skin) }
            }
        }
    }
}

/** The moment of truth after a try with a jewel. */
@Composable
internal fun ForgedDialog(play: CityPlay, f: Forged) {
    val enter = remember(f) { Animatable(0f) }
    LaunchedEffect(f) { enter.animateTo(1f, tween(320)) }
    val p = enter.value
    val color = kindColor(f.kind)
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0C0D2A).copy(alpha = 0.5f * p))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { play.dismissForged() },
        contentAlignment = Alignment.Center,
    ) {
        Panel(Modifier.scale(0.7f + 0.3f * p).alpha(p), accent = if (f.held) color else PanelBorderSoft, cornerRadius = 16.dp) {
            Column(Modifier.widthIn(min = 260.dp, max = 340.dp).padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ItemIcon(f.kind, 58.dp, Modifier.alpha(if (f.held) 1f else 0.45f))
                Spacer(Modifier.height(6.dp))
                val name = ItemRules.label(f.kind)
                GameText(if (f.held) "THE ${name.uppercase()} HOLDS!" else "THE ${name.uppercase()} BROKE", fontFamily = GameFont, fontSize = 21.sp, color = if (f.held) color else Warm, textAlign = TextAlign.Center)
                GameText(
                    if (f.held) "Step ${f.level} of ${ItemRules.MAX_STEP} reached" else if (f.level > 0) "Everything stays as it was, at step ${f.level}." else "Everything else stays as it was.",
                    color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                MenuButton("OK", Modifier.fillMaxWidth(), primary = f.held, icon = GameIcon.CHECK) { play.dismissForged() }
            }
        }
    }
}
