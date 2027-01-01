package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.core.ChatName
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.CityMarch
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.MapBoss
import com.marian1x.agesofsiege.core.MapCity
import com.marian1x.agesofsiege.core.MapMarch
import com.marian1x.agesofsiege.core.MapView
import com.marian1x.agesofsiege.core.MapWild
import com.marian1x.agesofsiege.core.MarchRules
import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.Wilds
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.Complaint
import com.marian1x.agesofsiege.game.GameController

private val SkyBlue = Color(0xFF7ED8FF)
private val Alarm = Color(0xFFFF8A7A)
private val Warm = Color(0xFFFFB070)
private val Friend = Color(0xFF8CF29A)

/** The map of an online world: the cities of all rulers, camps, ruins, and every army on the road. */
@Composable
internal fun OnlineMapScreen(c: GameController) {
    val play = c.city ?: return
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, rotation ->
                        if (pan != Offset.Zero) c.onPan(centroid.x, centroid.y, pan.x, pan.y)
                        if (zoom != 1f) c.onZoom(zoom)
                        if (rotation != 0f) c.onRotate(rotation)
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onTap = { c.onTap(it.x, it.y) }) }
        )
        OnlineLabels(c, play)
        var armies by remember { mutableStateOf(false) }
        val sel = c.hud.realmSel
        LaunchedEffect(sel) { if (sel != null) armies = false }
        Box(Modifier.fillMaxSize().stillPadding().padding(10.dp)) {
            Column(Modifier.align(Alignment.TopStart), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MenuButton("CITY", icon = GameIcon.BACK) { c.openBase() }
                CameraControls(c)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChatButton(c, 36.dp)
                    if ((play.city?.rules?.allianceSize ?: 0) > 0) AllianceButton(c, play)
                }
            }
            Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ArmyChips(c, play, onMap = true)
            }
            val map = play.map
            Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (map == null) {
                    MapHint(if (play.online) "Your scouts are drawing the map…" else "Reconnecting…", Modifier)
                    return@Column
                }
                ProvinceBar(c, play, map)
                when {
                    sel != null -> MapCard(Modifier.weight(1f, fill = false), onClose = { c.hud.realmSel = null }) { PlaceCard(c, play, map, sel.second * World.W + sel.first) }
                    armies -> MapCard(Modifier.weight(1f, fill = false), onClose = { armies = false }) { ArmyList(c, play, map) }
                    else -> MapButtons(c, play, map) { armies = true }
                }
            }
            if (map != null && sel == null && !armies) MapHint("Tap a city, a camp, a ruin or a great beast", Modifier.align(Alignment.BottomStart))
        }
    }
}

/** The name of the world, and the way to its other provinces. */
@Composable
private fun ProvinceBar(c: GameController, play: CityPlay, map: MapView) {
    Row(
        Modifier.tray(Color(0xE6242A60), 12.dp).padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (map.provinces > 1) Step("‹", map.province > 0) { c.showProvince(map.province - 1) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
            GameText(play.worldName, fontFamily = GameFont, fontSize = 15.sp, color = Gold, maxLines = 1)
            if (map.province != map.home) GameText("Back to my city", fontSize = 11.sp, color = SkyBlue, modifier = Modifier.clickable { c.showProvince(map.home) })
            else if (map.provinces > 1) GameText("Province ${map.province + 1} of ${map.provinces}", fontSize = 11.sp, color = TextDim)
        }
        if (map.provinces > 1) Step("›", map.province < map.provinces - 1) { c.showProvince(map.province + 1) }
    }
}

private fun onTheRoad(play: CityPlay, map: MapView) =
    map.marches.filter { it.place(play.nowMs) != null }.sortedBy { if (it.me) 0 else if (it.hostile) 1 else 2 }

@Composable
private fun MapButtons(c: GameController, play: CityPlay, map: MapView, onArmies: () -> Unit) {
    val road = onTheRoad(play, map)
    if (road.isNotEmpty()) NavButton("ARMIES · ${road.size}", icon = GameIcon.SWORDS, highlight = road.any { it.hostile }, onClick = onArmies)
    map.boss?.takeIf { it.backMs <= play.nowMs }?.let { b ->
        NavButton("${b.kind.label.uppercase()} · ${b.level}", icon = GameIcon.SKULL, highlight = b.healMs > play.nowMs) { c.lookAtPlace(b.cell % World.W, b.cell / World.W) }
    }
}

@Composable
private fun ArmyList(c: GameController, play: CityPlay, map: MapView) {
    val armies = onTheRoad(play, map)
    GameText("Armies on the road", fontFamily = GameFont, fontSize = 18.sp, color = Gold, modifier = Modifier.padding(end = 30.dp, bottom = 4.dp))
    if (armies.isEmpty()) GameText("Nobody marches right now.", color = TextDim, fontSize = 12.sp)
    for (m in armies.take(12)) ArmyLine(c, play, m)
    if (armies.size > 12) GameText("… and ${armies.size - 12} more", color = TextDim, fontSize = 11.sp)
    GameText(
        (if (map.cities.size == 1) "1 ruler" else "${map.cities.size} rulers") + " and ${map.wilds.count { it.backMs <= play.nowMs }} camps and ruins in this province",
        color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp),
    )
}

/** Who lives on the chosen [cell], and what an army could do there. */
@Composable
private fun PlaceCard(c: GameController, play: CityPlay, map: MapView, cell: Int) {
    val city = play.city ?: return
    val land = play.land
    val chosen = map.cities.firstOrNull { land?.plots?.getOrNull(it.plot) == cell }
    val wild = map.wilds.firstOrNull { it.cell == cell }
    val boss = map.boss?.takeIf { it.cell == cell }
    val steps = if (land == null) 0 else {
        val from = if (map.province == map.home) play.homeCell?.let { (x, y) -> y * World.W + x } else if (map.province > map.home) land.westGate else land.eastGate
        remember(from, cell, map.gateSteps) { if (from == null) 0 else map.gateSteps + land.way(from, cell).size - 1 }
    }
    when {
        chosen != null -> CityCard(c, play, city, chosen, steps)
        wild != null -> WildCard(c, play, city, wild, steps)
        boss != null -> BossCard(c, play, city, map, boss, steps)
        else -> {
            GameText("Open land", fontFamily = GameFont, fontSize = 18.sp)
            GameText("Nobody lives here. Tap a city, a camp, a ruin or a great beast to send your army.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun Step(sign: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.raised(if (enabled) Face.Blue else Face.Grey, 9.dp, 2.5.dp).clickable(enabled = enabled, onClick = onClick).padding(start = 13.dp, end = 13.dp, top = 3.dp, bottom = 6.dp),
    ) { GameText(sign, fontFamily = GameFont, fontSize = 17.sp) }
}

@Composable
private fun Card(rim: Color, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.width(34.dp).height(3.dp).background(rim, RoundedCornerShape(2.dp)))
        content()
    }
}

@Composable
private fun CityCard(c: GameController, play: CityPlay, city: CityState, t: MapCity, steps: Int) {
    Card(if (t.me) Gold else PanelBorderSoft) {
        Row(Modifier.padding(end = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GameText(if (t.me) "Your city" else t.name, fontFamily = GameFont, fontSize = 18.sp, maxLines = 1)
            if (t.ai) AiTag()
        }
        GameText("${t.era.label} · Keep ${t.keep}", color = TextDim, fontSize = 12.sp)
        if (t.tag.isNotEmpty()) GameText(if (t.ally) "[${t.tag}] Your ally" else "Alliance [${t.tag}]", color = if (t.ally || t.me) Friend else SkyBlue, fontSize = 12.sp)
        if (t.besieger != null) {
            GameText("Under attack by ${t.besieger}!", color = Alarm, fontSize = 12.sp)
            WatchButton(c, play, city, t.ref, "${t.besieger} attacks ${t.name}")
        }
        if (t.shieldMs > play.nowMs) GameText("Shield for ${duration(t.shieldMs - play.nowMs)}", color = SkyBlue, fontSize = 12.sp)
        if (t.me) {
            GameText("${city.troops.size} soldiers at home", color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            MenuButton("ENTER", Modifier.fillMaxWidth(), primary = true) { c.openBase() }
            return@Card
        }
        val (word, color) = comparison(t.strength, SiegeRules.strength(city))
        GameText(word, color = color, fontSize = 13.sp)
        GameText("${t.towers} towers · ${t.soldiers} soldiers at home", color = Color.White, fontSize = 12.sp)
        if (!t.ally) {
            GameText("Loot up to", color = TextDim, fontSize = 11.sp)
            CostRow(t.loot, true, fontSize = 12)
            MarchButton(c, play, city, t.ref, steps, t.refusal)
        }
        val talk = play.talk
        FlowRow(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (talk.officer && !t.bonded) SmallButton("INVITE", Face.Green, !talk.busy) { talk.order(AllianceOrder.Invite(t.ref)) }
            if (!t.ai && city.rules.chat) SmallButton("MESSAGE") { c.openChat(ChatRoom.PRIVATE, ChatName(t.ref, t.name)) }
            if (!t.ai) SmallButton("REPORT") { talk.complaint = Complaint(0, t.ref, t.name, "The name ${t.name}") }
        }
    }
}

@Composable
private fun WildCard(c: GameController, play: CityPlay, city: CityState, w: MapWild, steps: Int) {
    val empty = w.backMs > play.nowMs
    Card(PanelBorderSoft) {
        GameText(Wilds.name(w.kind), fontFamily = GameFont, fontSize = 18.sp)
        if (empty) {
            GameText("Empty. New ones move in within ${duration(w.backMs - play.nowMs)}.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            return@Card
        }
        GameText("Level ${w.level}", color = TextDim, fontSize = 12.sp)
        if (w.besieger != null) {
            GameText("${w.besieger} is fighting here!", color = Alarm, fontSize = 12.sp)
            WatchButton(c, play, city, w.ref, "${w.besieger} at the ${Wilds.name(w.kind)}")
        }
        val (word, color) = comparison(w.strength, SiegeRules.strength(city))
        GameText(word, color = color, fontSize = 13.sp)
        GameText("Loot", color = TextDim, fontSize = 11.sp)
        CostRow(w.loot, true, fontSize = 12)
        GameText("+${w.coins} coins" + if (w.kind == PoiKind.RUINS) ", and perhaps an artifact or a jewel" else ", and now and then a jewel", color = GoldLight, fontSize = 12.sp)
        GameText("An attack here doesn't cost you your shield.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
        MarchButton(c, play, city, w.ref, steps, null)
    }
}

/** The great beast of the province: its life, who is there, and what its hoard is worth. */
@Composable
private fun BossCard(c: GameController, play: CityPlay, city: CityState, map: MapView, b: MapBoss, steps: Int) {
    val now = play.nowMs
    if (b.backMs > now) return Card(PanelBorderSoft) {
        GameText("Empty lair", fontFamily = GameFont, fontSize = 18.sp)
        GameText("The ${b.kind.label} is gone. Another beast comes in about ${duration(b.backMs - now)}.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        if (play.homeCell != null) {
            GameText("You don't have to wait: burn a jewel, and one comes at once.", color = GoldLight, fontSize = 12.sp, lineHeight = 15.sp)
            SmallButton("LURE A BEAST", Face.Gold) { c.openTreasury() }
        }
    }
    val raging = b.healMs > now
    Card(if (raging) Alarm else Warm) {
        GameText(b.kind.label, fontFamily = GameFont, fontSize = 18.sp, color = Warm)
        GameText("Level ${b.level} · ${b.kind.text}", color = TextDim, fontSize = 12.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(3.dp))
        GameBar(b.life / b.kind.life.toFloat(), Face.Red, Modifier.fillMaxWidth(), height = 14.dp)
        GameText("Life ${b.life} of ${b.kind.life}", color = Color.White, fontSize = 12.sp)
        if (raging) GameText("It rages! Its wounds close in ${duration(b.healMs - now)}.", color = Alarm, fontSize = 12.sp, lineHeight = 15.sp)
        else GameText("Takes ${b.kind.armies} armies or more. After the first blow the others have ${b.rage} minutes.", color = TextDim, fontSize = 12.sp, lineHeight = 15.sp)
        val (word, color) = comparison(b.strength, SiegeRules.strength(city))
        GameText(word, color = color, fontSize = 13.sp)

        val mine = b.guests.firstOrNull { it.me && it.blow >= 0 }
        if (b.guests.isNotEmpty()) GameText("Before the lair", color = TextDim, fontSize = 11.sp)
        for (g in b.guests.take(8)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            GameText(
                if (g.me) "You" else (if (g.tag.isNotEmpty()) "[${g.tag}] " else "") + g.name,
                color = if (g.me) GoldLight else if (g.ally) Friend else Color.White, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f),
            )
            GameText(
                if (g.fighting) "fights now!" else if (g.blow >= 0) "−${g.blow}" else if (g.arriveMs > now) duration(g.arriveMs - now) else "waits · ${g.soldiers}",
                color = if (g.fighting) Alarm else if (g.blow >= 0) Warm else TextDim, fontSize = 12.sp, maxLines = 1,
            )
        }
        if (b.guests.size > 8) GameText("… and ${b.guests.size - 8} more", color = TextDim, fontSize = 11.sp)
        b.guests.firstOrNull { it.fighting && !it.me }?.let { WatchButton(c, play, city, b.ref, "${it.name} at the lair") }

        GameText("Hoard: up to this for every attacker", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
        CostRow(b.loot, true, fontSize = 12)
        GameText(
            "+${b.coins} coins, " + when (b.kind) {
                BossKind.TROLL -> "and perhaps a jewel"
                BossKind.COLOSSUS -> "jewels and perhaps an artifact"
                BossKind.DRAGON -> "a jewel for sure, and dragon scales"
            },
            color = GoldLight, fontSize = 12.sp, lineHeight = 15.sp,
        )
        if (mine != null) GameText("You have struck it. If it falls before its wounds close, you get your share wherever you are.", color = Friend, fontSize = 12.sp, lineHeight = 15.sp)
        else MarchButton(c, play, city, b.ref, steps, null)
        if (city.march?.ref == b.ref && city.march!!.arrived(now) && mine == null && !raging) GameText(
            "Your army waits here for two hours. Strike when your allies are here too.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp,
        )
        if (play.talk.tag.isNotEmpty() && city.rules.chat) Box(Modifier.padding(top = 4.dp)) { SmallButton("CALL YOUR ALLIES", Face.Green) { c.callAllies(b, map.province) } }
        else if (play.talk.tag.isEmpty() && city.rules.allianceSize > 0) GameText("Allies make this much easier: join or found an alliance.", color = SkyBlue, fontSize = 11.sp, lineHeight = 14.sp)
        GameText("It moves on in ${duration(b.leavesMs - now)}. An attack here doesn't cost you your shield.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun WatchButton(c: GameController, play: CityPlay, city: CityState, ref: String, title: String) {
    if (!city.rules.watching) return
    MenuButton("WATCH", Modifier.fillMaxWidth(), primary = true, enabled = play.online && !play.waiting) { c.watchSiege(ref, title) }
    Spacer(Modifier.height(3.dp))
}

/** The way there and the order to go, or what the army does there already. */
@Composable
private fun MarchButton(c: GameController, play: CityPlay, city: CityState, ref: String, steps: Int, refusal: String?) {
    val march = city.march
    val ready = play.online && !play.waiting && !play.locked
    Spacer(Modifier.height(4.dp))
    when {
        march?.ref == ref && march.arrived(play.nowMs) -> {
            AttackButton(c, play, march, Modifier.fillMaxWidth())
            return
        }
        march?.ref == ref && !march.returning -> GameText("Your army arrives in ${duration(march.arriveMs - play.nowMs)}", color = GoldLight, fontSize = 12.sp)
        march != null -> GameText("Your army is on the road. It has to come home first.", color = Warm, fontSize = 12.sp, lineHeight = 15.sp)
        refusal != null -> GameText(refusal, color = Warm, fontSize = 12.sp, lineHeight = 15.sp)
        else -> {
            GameText("The way there takes ${duration(MarchRules.travelMs(steps, city))}", color = TextDim, fontSize = 12.sp)
            val soldiers = city.troops.size
            GameText(
                "$soldiers soldiers and ${SiegeRules.levies(city.keepLevel)} levies will go. Meanwhile the soldiers don't defend your city.",
                color = TextDim, fontSize = 11.sp, lineHeight = 14.sp,
            )
            MenuButton("MARCH", Modifier.fillMaxWidth(), primary = true, enabled = ready, icon = GameIcon.SWORDS) { c.sendArmy(ref) }
        }
    }
}

/** The order to attack. Giving up the shield needs a second tap. */
@Composable
private fun AttackButton(c: GameController, play: CityPlay, march: CityMarch, modifier: Modifier = Modifier) {
    var sure by remember(march.id) { mutableStateOf(false) }
    val costs = play.shieldLeft > 0 && !Wilds.isWild(march.ref) && !Bosses.isBoss(march.ref)
    MenuButton(
        if (sure && costs) "GIVE UP SHIELD" else "ATTACK", modifier, primary = !(sure && costs), danger = sure && costs,
        enabled = play.online && !play.waiting && !play.locked,
    ) { if (costs && !sure) sure = true else c.leadAttack() }
}

/** Where the own army is, and who marches on this city. Shown in the city and on the map. */
@Composable
internal fun ArmyChips(c: GameController, play: CityPlay, onMap: Boolean = false) {
    play.assault?.let { foe ->
        Row(
            Modifier.widthIn(max = 300.dp).tray(Color(0xE63A1517), 9.dp, rim = Alarm).padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VectorIcon(GameIcon.SWORDS, color = Alarm, size = 15.dp)
            Spacer(Modifier.width(6.dp))
            GameText("$foe storms your city!", color = Alarm, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            if (play.city?.rules?.watching == true) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.raised(Face.Gold, 8.dp, 2.dp).clickable(enabled = play.online && !play.waiting) { c.watchSiege("", "$foe attacks you") }.padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 5.dp),
                ) { GameText("WATCH", fontFamily = GameFont, fontSize = 12.sp) }
            }
        }
    }
    for (a in play.incoming.take(2)) Row(
        Modifier.widthIn(max = 300.dp).tray(Color(0xE63A1517), 9.dp, rim = Alarm).clickable(enabled = !onMap) { c.openRealm() }.padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VectorIcon(GameIcon.SWORDS, color = Alarm, size = 15.dp)
        Spacer(Modifier.width(6.dp))
        val left = a.arriveMs - play.nowMs
        GameText(if (left > 0) "${a.name} marches on your city: ${duration(left)}" else "${a.name} stands before your walls!", color = Alarm, fontSize = 12.sp, maxLines = 1)
    }
    val m = play.city?.march ?: return
    val here = m.arrived(play.nowMs)
    Row(
        Modifier.widthIn(max = 330.dp).tray(PanelCardBg, 9.dp, rim = if (here) Gold else PanelBorderSoft).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VectorIcon(GameIcon.SHIELD, color = GoldLight, size = 14.dp)
        Spacer(Modifier.width(6.dp))
        GameText(
            when {
                m.returning -> "Your army is home in ${duration(m.homeMs - play.nowMs)}"
                here -> "Your army stands before ${m.name}"
                else -> "To ${m.name}: ${duration(m.arriveMs - play.nowMs)}"
            },
            color = if (here) GoldLight else Color.White, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, modifier = Modifier.weight(1f, fill = false),
        )
        if (here) {
            Spacer(Modifier.width(8.dp))
            SmallAttack(c, play, m)
        }
        if (!m.returning) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.raised(Face.Blue, 8.dp, 2.dp).clickable(enabled = play.online && !play.waiting) { c.recallArmy() }.padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 5.dp),
            ) { GameText("RECALL", fontFamily = GameFont, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun SmallAttack(c: GameController, play: CityPlay, march: CityMarch) {
    var sure by remember(march.id) { mutableStateOf(false) }
    val costs = play.shieldLeft > 0 && !Wilds.isWild(march.ref) && !Bosses.isBoss(march.ref)
    val ready = play.online && !play.waiting && !play.locked
    Box(
        Modifier.raised(if (!ready) Face.Grey else if (sure && costs) Face.Red else Face.Gold, 8.dp, 2.dp)
            .clickable(enabled = ready) { if (costs && !sure) sure = true else c.leadAttack() }.padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 5.dp),
    ) { GameText(if (sure && costs) "GIVE UP SHIELD" else "ATTACK", fontFamily = GameFont, fontSize = 12.sp) }
}

@Composable
private fun ArmyLine(c: GameController, play: CityPlay, m: MapMarch) {
    val color = if (m.hostile) Alarm else if (m.me) GoldLight else if (m.ally) Friend else Color.White
    Column(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).tray(PanelCardBg, 8.dp, rim = if (m.hostile) Alarm else PanelBorderSoft)
            .clickable { c.lookAtArmy(m.id) }.padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        GameText(if (m.me) "Your army" else m.name, color = color, fontSize = 12.sp, maxLines = 1)
        GameText(
            when {
                m.besieging -> "fights at ${m.goal}"
                m.returning -> "goes home: ${duration(m.homeMs - play.nowMs)}"
                play.nowMs >= m.arriveMs -> "waits before ${m.goal}"
                else -> "to ${if (m.hostile) "your city" else m.goal}: ${duration(m.arriveMs - play.nowMs)}"
            } + " · ${m.soldiers} soldiers",
            color = TextDim, fontSize = 11.sp, maxLines = 1,
        )
    }
}

/** Names over the cities, camps and armies. */
@Composable
private fun OnlineLabels(c: GameController, play: CityPlay) {
    val plates = rememberMapPlates()
    val pos = remember { FloatArray(2) }
    Canvas(Modifier.fillMaxSize()) {
        c.frame.intValue // redraw every frame
        val map = play.map ?: return@Canvas
        val land = play.land ?: return@Canvas
        if (!c.r3d.showingRealm || !c.realmDrawn) return@Canvas
        val now = play.clockMs
        fun tag(key: Any, at: FloatArray, text: String, color: Int, rank: Int, badge: String = "", alarm: Boolean = false) {
            if (c.r3d.worldToPicture(at[0], at[1], at[2], pos)) plates.add(key, pos[0], pos[1], text, color, rank, badge, alarm)
        }
        fun over(cell: Int, lift: Float) = c.realm.labelAnchor(cell % World.W, cell / World.W, lift)
        // Where the road leads on into the neighbouring provinces.
        if (map.province > 0) tag("west", over(land.westGate, 0.6f), "‹ Province ${map.province}", 0xB8C4DC, MapPlates.PLACE)
        if (map.province < map.provinces - 1) tag("east", over(land.eastGate, 0.6f), "Province ${map.province + 2} ›", 0xB8C4DC, MapPlates.PLACE)
        for (w in map.wilds) {
            if (w.backMs > now) continue
            tag(w.ref, over(w.cell, 1.5f), if (w.kind == PoiKind.CAMP) "Camp" else "Ruins", if (w.kind == PoiKind.CAMP) 0xF08A6C else 0xB79CF0, MapPlates.PLACE, "${w.level}", alarm = w.besieger != null)
        }
        map.boss?.takeIf { it.backMs <= now }?.let { b ->
            val raging = b.healMs > now
            tag(
                b.ref, over(b.cell, if (b.kind == BossKind.DRAGON) 4.7f else 3.8f), b.kind.label + if (raging) " · ${b.life}/${b.kind.life}" else "", 0xFF9A3C, MapPlates.CITY, "${b.level}",
                alarm = raging || b.guests.any { it.fighting },
            )
        }
        for (t in map.cities) {
            val cell = land.plots.getOrNull(t.plot) ?: continue
            tag(
                t.ref, over(cell, 2.9f + 0.1f * t.keep), (if (t.tag.isNotEmpty()) "[${t.tag}] " else "") + t.name, c.realm.landColor(t),
                if (t.me) MapPlates.OWN else MapPlates.CITY, "${t.keep}", alarm = t.besieger != null,
            )
        }
        for (m in map.marches) {
            val at = c.realm.marchAnchor(m.id) ?: continue
            val color = if (m.hostile) 0xFF6A55 else if (m.me) 0xFFD34D else if (m.ally) 0x62DC74 else 0xB8C4DC
            tag("m" + m.id, at, if (m.me) "Your army" else m.name, color, MapPlates.ARMY, "${m.soldiers}", alarm = m.hostile)
        }
        plates.draw(drawContext.canvas.nativeCanvas, far = c.r3d.camDistance > 52f)
    }
}
