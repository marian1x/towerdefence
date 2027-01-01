package com.marian1x.agesofsiege.ui

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
        Row(Modifier.fillMaxSize().stillPadding()) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(10.dp)) {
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
            }
            val map = play.map
            if (map != null) MapPanel(c, play, map) else Box(Modifier.width(264.dp).padding(12.dp)) {
                GameText(if (play.online) "Your scouts are drawing the map…" else "Reconnecting…", color = GoldLight, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun MapPanel(c: GameController, play: CityPlay, map: MapView) {
    val city = play.city ?: return
    Column(
        Modifier.width(264.dp).fillMaxHeight().padding(end = 9.dp, top = 9.dp, bottom = 9.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF1273141), Color(0xF3121926))))
            .border(1.dp, Color(0xFF4F5660), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState()).padding(12.dp),
    ) {
        GameText(play.worldName, fontFamily = GameFont, fontSize = 19.sp, color = Gold, maxLines = 1)
        if (map.provinces > 1) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Step("‹", map.province > 0) { c.showProvince(map.province - 1) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                GameText("Province ${map.province + 1} of ${map.provinces}", fontSize = 13.sp, color = Color.White)
                if (map.province != map.home) GameText(
                    "Back to my city", fontSize = 11.sp, color = SkyBlue,
                    modifier = Modifier.clickable { c.showProvince(map.home) }.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Step("›", map.province < map.provinces - 1) { c.showProvince(map.province + 1) }
        }
        val sel = c.hud.realmSel?.let { (x, y) -> y * World.W + x }
        val land = play.land
        val chosen = map.cities.firstOrNull { land?.plots?.getOrNull(it.plot) == sel && sel != null }
        val wild = map.wilds.firstOrNull { it.cell == sel }
        Spacer(Modifier.height(4.dp))
        val steps = if (sel == null || land == null) 0 else {
            val from = if (map.province == map.home) play.homeCell?.let { (x, y) -> y * World.W + x } else if (map.province > map.home) land.westGate else land.eastGate
            remember(from, sel, map.gateSteps) { if (from == null) 0 else map.gateSteps + land.way(from, sel).size - 1 }
        }
        when {
            chosen != null -> CityCard(c, play, city, chosen, steps)
            wild != null -> WildCard(c, play, city, wild, steps)
            map.boss != null && map.boss!!.cell == sel -> BossCard(c, play, city, map, map.boss!!, steps)
            else -> GameText("Tap a city, a camp, a ruin or a great beast to see who lives there and to send your army.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        map.boss?.takeIf { it.cell != sel }?.let { b ->
            val x = b.cell % World.W
            Spacer(Modifier.height(5.dp))
            GameText(
                if (b.backMs > play.nowMs) "The lair of the beasts is empty" else "${b.kind.label} · level ${b.level}", color = if (b.backMs > play.nowMs) TextDim else Warm, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().tray(PanelCardBg, 8.dp, rim = if (b.healMs > play.nowMs) Alarm else PanelBorderSoft).clickable { c.lookAtPlace(x, b.cell / World.W) }.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
        val armies = map.marches.filter { it.place(play.nowMs) != null }.sortedBy { if (it.me) 0 else if (it.hostile) 1 else 2 }
        SectionLabel(if (armies.isEmpty()) "No army is on the road" else "Armies on the road")
        for (m in armies.take(12)) ArmyLine(c, play, m)
        if (armies.size > 12) GameText("… and ${armies.size - 12} more", color = TextDim, fontSize = 11.sp)
        val free = map.cities.size
        SectionLabel("In this province")
        GameText(
            (if (free == 1) "1 ruler" else "$free rulers") + " · ${map.wilds.count { it.backMs <= play.nowMs }} camps and ruins",
            color = TextDim, fontSize = 12.sp,
        )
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
    Column(Modifier.fillMaxWidth().tray(PanelCardBg, 11.dp, rim = rim).padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
}

@Composable
private fun CityCard(c: GameController, play: CityPlay, city: CityState, t: MapCity, steps: Int) {
    Card(if (t.me) Gold else PanelBorderSoft) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
        GameText("+${w.coins} coins" + if (w.kind == PoiKind.RUINS) ", and perhaps an artifact" else "", color = GoldLight, fontSize = 12.sp)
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
            GameText("The way there takes ${duration(MarchRules.travelMs(steps, city.rules))}", color = TextDim, fontSize = 12.sp)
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
    val density = LocalDensity.current.density
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = 11f * density
        }
    }
    val bg = remember { Paint().apply { isAntiAlias = true } }
    val rect = remember { RectF() }
    val pos = remember { FloatArray(2) }
    Canvas(Modifier.fillMaxSize()) {
        c.frame.intValue // redraw every frame
        val map = play.map ?: return@Canvas
        val land = play.land ?: return@Canvas
        if (!c.r3d.showingRealm) return@Canvas
        val canvas = drawContext.canvas.nativeCanvas
        val now = play.clockMs
        fun tag(at: FloatArray, text: String, color: Int, fill: Int = 0xCC101420.toInt()) {
            if (!c.r3d.worldToPicture(at[0], at[1], at[2], pos)) return
            val w = paint.measureText(text) / 2 + 6f * density
            rect.set(pos[0] - w, pos[1] - 13f * density, pos[0] + w, pos[1] + 4f * density)
            bg.color = fill
            canvas.drawRoundRect(rect, 7f * density, 7f * density, bg)
            paint.color = color
            canvas.drawText(text, pos[0], pos[1] - 1f * density, paint)
        }
        fun over(cell: Int, lift: Float) = c.realm.labelAnchor(cell % World.W, cell / World.W, lift)
        // Where the road leads on into the neighbouring provinces.
        if (map.province > 0) tag(over(land.westGate, 0.6f), "‹ Province ${map.province}", 0xFFB8C4DC.toInt(), 0x99101420.toInt())
        if (map.province < map.provinces - 1) tag(over(land.eastGate, 0.6f), "Province ${map.province + 2} ›", 0xFFB8C4DC.toInt(), 0x99101420.toInt())
        for (w in map.wilds) {
            if (w.backMs > now) continue
            val name = if (w.kind == PoiKind.CAMP) "Camp" else "Ruins"
            if (w.besieger != null) tag(over(w.cell, 1.5f), "⚔ $name ${w.level}", 0xFFFF8A7A.toInt(), 0xCC3A1517.toInt())
            else tag(over(w.cell, 1.5f), "$name ${w.level}", if (w.kind == PoiKind.CAMP) 0xFFFFB0A0.toInt() else 0xFFE0D0FF.toInt())
        }
        map.boss?.takeIf { it.backMs <= now }?.let { b ->
            val raging = b.healMs > now
            val text = (if (b.guests.any { it.fighting }) "⚔ " else "") + "${b.kind.label} ${b.level}" + if (raging) " · ${b.life}/${b.kind.life}" else ""
            tag(over(b.cell, if (b.kind == BossKind.DRAGON) 4.7f else 3.8f), text, if (raging) 0xFFFF8A7A.toInt() else 0xFFFFB070.toInt(), 0xDD3A1A10.toInt())
        }
        for (t in map.cities) {
            val cell = land.plots.getOrNull(t.plot) ?: continue
            val at = over(cell, 2.9f + 0.1f * t.keep)
            val text = (if (t.besieger != null) "⚔ " else "") + (if (t.tag.isNotEmpty()) "[${t.tag}] " else "") + t.name + (if (t.ai) " (AI)" else "") + " · ${t.keep}"
            val color = if (t.besieger != null) 0xFFFF8A7A else if (t.me) 0xFFFFD34D else if (t.ally) 0xFF8CF29A else if (t.shieldMs > now) 0xFF7ED8FF else 0xFFFFFFFF
            tag(at, text, color.toInt(), if (t.besieger != null) 0xCC3A1517.toInt() else 0xCC101420.toInt())
        }
        for (m in map.marches) {
            val at = c.realm.marchAnchor(m.id) ?: continue
            val color = if (m.hostile) 0xFFFF8A7A else if (m.me) 0xFFFFD34D else if (m.ally) 0xFF8CF29A else 0xFFD8DEEC
            tag(at, (if (m.besieging) "⚔ " else "") + (if (m.me) "Your army" else m.name) + " · ${m.soldiers}", color.toInt(), 0xB0202838.toInt())
        }
    }
}
