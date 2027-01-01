package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Campaign
import com.marian1x.agesofsiege.core.ColonyFocus
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EvolutionContent
import com.marian1x.agesofsiege.core.LordNature
import com.marian1x.agesofsiege.core.MatchMode
import com.marian1x.agesofsiege.core.Phase
import com.marian1x.agesofsiege.core.Poi
import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.Rival
import com.marian1x.agesofsiege.core.RivalMission
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.RealmView
import com.marian1x.agesofsiege.game.UiSound

/**
 * The realm screen: the 3D realm (rendered by RealmView behind this UI) with camera gestures,
 * floating labels over landmarks, and the side panel for sending armies.
 */
@Composable
fun WorldMapScreen(c: GameController) {
    val camp = c.campaign
    Box(Modifier.fillMaxSize()) {
        // Camera gestures + taps on the 3D realm (full-screen so coordinates match the 3D view).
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
        RealmLabels(c)
        var page by remember { mutableStateOf<RealmPage?>(null) }
        val sel = c.hud.realmSel
        LaunchedEffect(sel) { if (sel != null) page = null }
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(10.dp)) {
            Column(Modifier.align(Alignment.TopStart)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuButton("BASE", icon = GameIcon.BACK) { c.openBase() }
                    val evoReady = camp.canAdvanceEra().first || camp.canBuildArkStage().first
                    NavButton(
                        if (camp.evolution.era == Era.CYBERPUNK) "KEEP · ARK ${camp.evolution.arkStage}/5" else "KEEP · LV.${camp.evolution.keepLevel}",
                        icon = GameIcon.CASTLE,
                        highlight = evoReady,
                    ) { c.openKeep() }
                }
                Spacer(Modifier.height(6.dp))
                CameraControls(c)
            }
            if (sel == null && page == null) MapHint("Tap a place to see what is there", Modifier.align(Alignment.BottomStart))
            Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RealmStrip(c)
                val open = page
                when {
                    sel != null -> MapCard(Modifier.weight(1f, fill = false), onClose = { c.hud.realmSel = null }) {
                        SelectionCard(c, sel.first, sel.second) { c.hud.realmSel = null }
                    }
                    open != null -> MapCard(Modifier.weight(1f, fill = false), onClose = { page = null }) { RealmPageContent(c, camp, open) }
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NavButton(if (camp.mp != null) "PLAYERS" else if (camp.lords.size == 1) "RIVAL" else "LORDS", icon = GameIcon.CROWN) { page = RealmPage.LORDS }
                        if (c.hud.reports.isNotEmpty()) NavButton("NEWS", icon = GameIcon.SCROLL) { page = RealmPage.NEWS }
                        NavButton("KEY", icon = GameIcon.COMPASS) { page = RealmPage.KEY }
                    }
                }
            }
        }
    }
}

private enum class RealmPage { LORDS, NEWS, KEY }

@Composable
internal fun MapHint(text: String, modifier: Modifier) = GameText(
    text, color = Color.White, fontSize = 12.sp,
    modifier = modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xB0101420)).padding(horizontal = 10.dp, vertical = 4.dp),
)

/** What a ruler has to know on the map: the stores, the army and the next wave. */
@Composable
private fun RealmStrip(c: GameController) {
    val hud = c.hud
    Row(
        Modifier.tray(Color(0xE6242A60), 11.dp).padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        RealmResource(ResourceKind.GOLD, hud.gold)
        RealmResource(ResourceKind.WOOD, hud.wood)
        RealmResource(ResourceKind.STONE, hud.stone)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(GameIcon.SHIELD, color = Color(0xFF9FC8FF), size = 13.dp)
            GameText("${hud.readyTroops}/${hud.armyCap}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (hud.phase == Phase.ACTIVE) Box(Modifier.tray(Color(0xE63A1517), 9.dp, rim = Danger).padding(horizontal = 10.dp, vertical = 4.dp)) {
        GameText("Wave ${hud.wave} attacks your base!", color = Color(0xFFFFA18F), fontSize = 12.sp)
    } else if (hud.countdown in 1..59) Box(Modifier.tray(Color(0xD9242A60), 9.dp).padding(horizontal = 10.dp, vertical = 3.dp)) {
        GameText("Next wave in ${hud.countdown}s", color = TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun RealmPageContent(c: GameController, camp: Campaign, page: RealmPage) {
    val hud = c.hud
    val evo = camp.evolution
    when (page) {
        RealmPage.LORDS -> {
            GameText(hud.settings.lordName, fontFamily = GameFont, fontSize = 18.sp, color = Gold, maxLines = 1, modifier = Modifier.padding(end = 30.dp))
            GameText("${evo.era.label} · Galaxy ${GameController.roman(evo.galaxy)} · Outposts ${evo.outposts}", color = Color(0xFF000000L or evo.era.accentRgb.toLong()), fontSize = 11.sp)
            if (evo.era == Era.CYBERPUNK) GameText(
                if (evo.arkLaunched) "Orbital Ark: LAUNCHED" else "Orbital Ark: Stage ${evo.arkStage}/5", color = Color(0xFFF0ABFC), fontSize = 11.sp,
            )
            GameText("Army ${hud.armyTotal}/${hud.armyCap} · ${hud.readyTroops} at base · ${hud.away} away", color = TextDim, fontSize = 12.sp)
            if (camp.mp != null) MatchStatus(c) else RivalStatus(c)
        }
        RealmPage.NEWS -> {
            GameText("News", fontFamily = GameFont, fontSize = 18.sp, color = Gold)
            for ((text, good) in hud.reports.take(12)) {
                GameText("• $text", color = if (good) Color(0xFF9CE8A8) else Color(0xFFFFC59A), fontSize = 12.sp, lineHeight = 15.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        RealmPage.KEY -> Legend()
    }
}

@Composable
private fun RealmResource(kind: ResourceKind, amount: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        ResourceIcon(kind, Modifier.size(13.dp))
        GameText(amount.toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/** Name / strength tags floating above landmarks and marching armies. */
@Composable
private fun RealmLabels(c: GameController) {
    val plates = rememberMapPlates()
    val pos = remember { FloatArray(2) }
    Canvas(Modifier.fillMaxSize()) {
        c.frame.intValue // redraw every frame
        val camp = c.campaign
        val world = camp.world
        val r3d = c.r3d
        if (!r3d.showingRealm || !c.realmDrawn) return@Canvas

        fun tag(key: Any, at: FloatArray, text: String, color: Int, rank: Int, badge: String = "", alarm: Boolean = false) {
            if (r3d.worldToPicture(at[0], at[1], at[2], pos)) plates.add(key, pos[0], pos[1], text, color, rank, badge, alarm)
        }

        val home = c.realm.labelAnchor(world.home.first, world.home.second, 2.9f)
        val view = camp.mp
        tag("home", home, view?.me?.name ?: c.hud.settings.lordName, RealmView.MINE, MapPlates.OWN, "${camp.evolution.keepLevel}")
        if (view != null && view.setup.realmFormat != null) {
            for (p in view.players) {
                if (p.slot == view.mySlot) continue
                val a = c.realm.labelAnchor(p.homeX, p.homeY, 3f)
                if (view.isOpponent(p.slot)) tag("p${p.slot}", a, "${p.name} · ${p.defense.toInt()}", 0xFF7A68, MapPlates.CITY, "⚔")
                else tag("p${p.slot}", a, p.name, RealmView.FRIEND, MapPlates.CITY)
            }
        }
        world.allyHome?.let { (ax, ay) -> tag("ally", c.realm.labelAnchor(ax, ay, 2.9f), view?.other?.name ?: "Ally", RealmView.FRIEND, MapPlates.CITY) }
        for (col in camp.evolution.colonies) tag("c${col.id}", c.realm.labelAnchor(col.x, col.y, 2.3f), col.name, col.focus.accentRgb, MapPlates.CITY, "${col.level}")
        for (p in world.pois) {
            val visible = world.isExplored(p.x, p.y) || (p.kind == PoiKind.RIVAL_CAPITAL && camp.lordAt(p.id)?.contact == true)
            if (!visible) continue
            val holder = camp.lordOf(p.id)
            if (holder != null) {
                val level = holder.frontier.bases[p.id]
                val a = c.realm.labelAnchor(p.x, p.y, if (level != null) 2.5f else 1.8f)
                tag(p.id, a, camp.rivalBaseName(p.id), lordColor(camp, holder), if (level == null) MapPlates.PLACE else MapPlates.CITY, level?.toString().orEmpty())
                continue
            }
            if (p.cleared && p.kind != PoiKind.RIVAL_CAPITAL) continue
            val a = c.realm.labelAnchor(p.x, p.y, if (p.kind == PoiKind.RIVAL_CAPITAL) 3.0f else 1.4f)
            when (p.kind) {
                PoiKind.CACHE -> tag(p.id, a, "Supplies", 0xFFD34D, MapPlates.MINOR, "!")
                PoiKind.CAMP -> tag(p.id, a, "Camp", 0xF08A6C, MapPlates.PLACE, "${p.power.toInt()}")
                PoiKind.RUINS -> tag(p.id, a, "Ruins", 0xB79CF0, MapPlates.PLACE, "${p.power.toInt()}")
                PoiKind.RIVAL_CAPITAL -> camp.lordAt(p.id)?.let { lord ->
                    tag(p.id, a, if (lord.vassal) "${lord.name} (vassal)" else lord.name, lordColor(camp, lord), MapPlates.CITY, if (lord.vassal) "" else "${lord.defense.toInt()}")
                }
            }
        }
        for (e in camp.expeditions) {
            val a = c.realm.armyAnchor(e)
            val mine = view == null || e.owner == view.mySlot
            val cell = e.path[e.progress.toInt().coerceIn(0, e.path.lastIndex)]
            if (!mine && !world.isExplored(cell % World.W, cell / World.W)) continue
            val color = when {
                view?.isOpponent(e.owner) == true -> 0xFF7A68
                !mine -> 0x7FB8FF
                e.returning -> 0x7CE890
                else -> 0xFFD34D
            }
            val name = if (e.besieging) "attacks" else if (e.returning) "going home" else if (mine) "your army" else view?.players?.getOrNull(e.owner)?.name ?: "?"
            tag("e${e.id}", a, name, color, MapPlates.ARMY, "${e.troops.size}", alarm = e.besieging)
        }
        if (view == null) for (lord in camp.lords) for (march in listOfNotNull(lord.frontier.expedition, lord.frontier.raid)) {
            if (!world.isExplored(march.cell % World.W, march.cell / World.W)) continue
            val a = c.realm.rivalMarchAnchor(march)
            val many = camp.lords.size > 1
            when (march.mission) {
                RivalMission.SCOUT -> tag("s${lord.name}", a, if (many) "${lord.name}'s scouts" else "Rival scouts", lordColor(camp, lord), MapPlates.PLACE)
                RivalMission.CONQUER -> tag("q${lord.name}", a, if (many) "${lord.name}'s army" else "Rival army", lordColor(camp, lord), MapPlates.ARMY)
                RivalMission.RAID -> tag("r${lord.name}", a, "Raid!", lordColor(camp, lord), MapPlates.ARMY, "${march.units}", alarm = true)
            }
        }
        plates.draw(drawContext.canvas.nativeCanvas, far = r3d.camDistance > 52f)
    }
}

private fun lordColor(camp: Campaign, lord: Rival): Int =
    0xFF000000.toInt() or if (lord.vassal) RealmView.FRIEND else RealmView.LORD_COLORS[camp.lords.indexOf(lord).coerceAtLeast(0) % RealmView.LORD_COLORS.size]

@Composable
private fun RivalStatus(c: GameController) {
    c.hud.realmSecond
    val camp = c.campaign
    val known = camp.lords.filter { it.contact || camp.world.isExplored(it.homeX, it.homeY) }
    val hidden = camp.lords.size - known.size
    SectionLabel(if (camp.lords.size == 1) "Rival" else "Lords of the realm")
    for (lord in known) LordStatus(c, lord)
    if (hidden > 0) GameText(
        if (camp.lords.size == 1) "A rival lord rules somewhere to the east. Explore to find them."
        else if (known.isEmpty()) "$hidden lords rule somewhere in this realm. Explore to find them."
        else "$hidden more ${if (hidden == 1) "lord is" else "lords are"} still hidden in the mist.",
        color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
    )
    if (camp.base.pendingRivalUnits > 0) GameText("Rival troops will join the next wave.", color = Color(0xFFFFA18F), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun LordStatus(c: GameController, r: Rival) {
    c.hud.realmSecond // the same lord object changes all the time
    val camp = c.campaign
    val f = r.frontier
    val color = Color(lordColor(camp, r))
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        GameText("${r.name} · ${r.era.shortLabel}", color = color, fontFamily = GameFont, fontSize = 15.sp)
        if (r.nature != LordNature.STEADY) GameText("${r.nature.label} · ${r.nature.text}", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
        if (r.vassal) {
            GameText("Your vassal. Pays tribute.", color = color, fontSize = 12.sp)
            return@Column
        }
        GameText("Capital ⚔ ${r.defense.toInt()} · victories ${r.defeats}/3", color = Color.White, fontSize = 12.sp)
        if (r.contact) GameText(
            if (r.arkLaunched) "Their Ark has left the galaxy" else if (f.ark > 0) "Orbital Ark: stage ${f.ark}/5" else f.goal.label,
            color = if (f.ark > 0) Color(0xFFF0ABFC) else Color(0xFFFFC59A), fontSize = 12.sp,
        )
        if (f.ark > 0 && !r.arkLaunched) GameText("Every time you storm the capital, a stage falls.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
        val knownBases = camp.world.pois.count { it.id in f.captured && camp.world.isExplored(it.x, it.y) }
        if (knownBases > 0) GameText("Known outposts and cities: $knownBases", color = TextDim, fontSize = 12.sp)
        val raid = f.raid
        val speed = camp.settings.speed
        when {
            raid != null -> GameText("Raid from ${raid.origin} · ~${span(raid.secondsRemaining(speed))} to your base", color = Color(0xFFFFA18F), fontSize = 12.sp)
            r.contact -> GameText("Musters again in ~${span((r.raidTimer / speed).toInt().coerceAtLeast(0))}", color = TextDim, fontSize = 12.sp)
        }
    }
}

private fun span(seconds: Int): String = if (seconds < 100) "${seconds}s" else "${(seconds + 30) / 60} min"

/** Multiplayer: the other player's status (and the AI rival in co-op). */
@Composable
private fun MatchStatus(c: GameController) {
    val camp = c.campaign
    val view = camp.mp ?: return
    val format = view.setup.realmFormat
    val connected = c.mp?.peerConnected == true
    SectionLabel(format?.let { "Realm ${it.label}" } ?: if (view.mode == MatchMode.VERSUS) "Opponent" else "Ally")
    val players = c.mp?.realmPlayers.orEmpty().ifEmpty { view.players }
    for (other in players.filter { it.slot != view.mySlot }) {
        val isOnline = if (format != null) other.connected else connected
        GameText(
            other.name + if (format != null && view.setup.allied(view.mySlot, other.slot)) " · Ally" else "",
            fontFamily = GameFont, fontSize = 16.sp,
            color = if (view.isOpponent(other.slot)) Color(0xFFFF8A7A) else Color(0xFF9FC8FF),
        )
        GameText("Capital ⚔ ${other.defense.toInt()} · ${other.army} soldiers home · wave ${other.wave}", color = Color.White, fontSize = 12.sp)
        val presence = when {
            other.left -> "○ left the match"
            isOnline -> "● connected"
            connected -> "○ away"
            else -> "○ not connected – game paused"
        }
        GameText(presence, color = if (isOnline) Color(0xFF9CE8A8) else Color(0xFFFFC59A), fontSize = 12.sp)
    }
    if (view.mode == MatchMode.COOP) {
        val r = camp.rival
        SectionLabel("Common enemy")
        GameText(r.name, color = Color(0xFFFF8A7A), fontFamily = GameFont, fontSize = 16.sp)
        GameText(if (r.vassal) "Defeated – you won together!" else "Capital defense ⚔ ${r.defense.toInt()} · victories ${r.defeats}/3", color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun Legend() {
    GameText("Map key", fontFamily = GameFont, fontSize = 18.sp, color = Gold)
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        LegendItem(GameIcon.STAR, Gold, "Coloured borders show who rules the land. Yours is golden.")
        LegendItem(GameIcon.CASTLE, GoldLight, "Capital and satellite cities")
        LegendItem(GameIcon.SCROLL, Color(0xFFFFD34D), "Supply caches carry unguarded loot")
        LegendItem(GameIcon.SWORDS, Color(0xFFFFB0A0), "Camps and ruins guard treasure")
        LegendItem(GameIcon.CASTLE, Color(0xFFFF8A7A), "Rival bases launch raids")
        LegendItem(GameIcon.COMPASS, Color(0xFFA8C1D5), "Send scouts into the mist to reveal more land")
    }
}

@Composable
private fun LegendItem(icon: GameIcon, color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        VectorIcon(icon, color = color, size = 13.dp)
        GameText(text, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun SelectionCard(c: GameController, x: Int, y: Int, onDone: () -> Unit) {
    val camp = c.campaign
    val world = camp.world
    val hud = c.hud
    hud.evolutionVersion
    hud.realmSecond
    val explored = world.isExplored(x, y)
    val terrain = world.terrainAt(x, y)
    val colony = camp.colonyAt(x, y)
    val poi = world.poiAt(x, y)?.takeIf { explored || (it.kind == PoiKind.RIVAL_CAPITAL && camp.lordAt(it.id)?.contact == true) }
    val rivalSite = poi?.takeIf { camp.rivalControls(it.id) }
    /** The lord who rules the selected place. */
    val lord = poi?.let { camp.lordOf(it.id) ?: camp.lordAt(it.id).takeIf { _ -> it.kind == PoiKind.RIVAL_CAPITAL } }
    val isHome = x == world.home.first && y == world.home.second
    val view = camp.mp
    val players = c.mp?.realmPlayers.orEmpty().ifEmpty { view?.players.orEmpty() }
    val target = players.firstOrNull { it.slot != view?.mySlot && it.home == (x to y) }
    val isAlly = view != null && target != null && view.setup.allied(view.mySlot, target.slot)
    val counts = remember(x, y) { mutableStateMapOf<String, Int>() }
    var chosenFocus by remember(x, y) { mutableStateOf(ColonyFocus.RESOURCE) }

    Column(Modifier.fillMaxWidth()) {
        val title = when {
            isHome -> "Your capital"
            colony != null -> "${colony.name} · Lv.${colony.level}"
            target != null -> "${target.name}'s capital"
            rivalSite != null -> camp.rivalBaseName(rivalSite.id)
            poi != null -> if (poi.kind == PoiKind.RIVAL_CAPITAL) "${lord?.name}'s capital" else poi.kind.label
            !explored -> "Unexplored land"
            else -> terrain.name.lowercase().replaceFirstChar { it.uppercase() }
        }
        GameText(title, fontFamily = GameFont, fontSize = 18.sp, color = Color.White, modifier = Modifier.padding(end = 30.dp))
        if (target?.left == true) {
            GameText("This player left the match.", color = TextDim, fontSize = 12.sp)
            return@Column
        }
        if (colony != null) {
            val accent = Color(0xFF000000L or colony.focus.accentRgb.toLong())
            GameText("${colony.focus.label} · ${colony.focus.summary}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val upCost = camp.colonyUpgradeCost(colony.level)
            if (upCost != null) {
                val (canUp, upReason) = camp.canUpgradeColony(colony.id)
                CostRow(upCost, camp.base.res.canAfford(upCost), fontSize = 11)
                if (!canUp && upReason != null) {
                    GameText(upReason, color = Color(0xFFFFB070), fontSize = 10.sp)
                }
                Spacer(Modifier.height(6.dp))
                MenuButton("UPGRADE TO LV.${colony.level + 1}", Modifier.fillMaxWidth(), primary = canUp, enabled = canUp) {
                    c.upgradeColony(colony.id)
                }
            } else {
                GameText("Maximum city level (${EvolutionContent.MAX_COLONY_LEVEL}/${EvolutionContent.MAX_COLONY_LEVEL}) reached.", color = Success, fontSize = 12.sp)
            }
            return@Column
        }
        when {
            isHome -> {
                GameText("Your keep and its defenders.", color = TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MenuButton("ENTER BASE", Modifier.weight(1f), primary = true) { c.openBase() }
                    if (c.canOpenKeep) MenuButton("KEEP", Modifier.weight(1f), icon = GameIcon.CASTLE, onClick = c::openKeep)
                }
                return@Column
            }
            explored && !terrain.passable -> {
                GameText("Impassable terrain.", color = TextDim, fontSize = 12.sp)
                return@Column
            }
            isAlly -> {
                GameText("Your ally. Send soldiers to join their garrison, or share resources.", color = TextDim, fontSize = 12.sp)
                SectionLabel("Send supplies")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MenuButton("50 gold") { c.sendSupplies(com.marian1x.agesofsiege.core.Cost(gold = 50)) }
                    MenuButton("50 wood") { c.sendSupplies(com.marian1x.agesofsiege.core.Cost(wood = 50)) }
                    MenuButton("50 stone") { c.sendSupplies(com.marian1x.agesofsiege.core.Cost(stone = 50)) }
                }
            }
        }
        if (isAlly) Unit
        else if (target != null) GameText(
            "Defense ⚔ ${target.defense.toInt()}. March here to attack their keep.",
            color = TextDim, fontSize = 12.sp,
        )
        else if (rivalSite != null) {
            val description = when {
                lord?.vassal == true -> "Held by your vassal."
                lord != null && rivalSite.id in lord.frontier.bases -> "Forward base of ${lord.name} · Send troops to stop it launching raids."
                else -> "Held by ${lord?.name} · Take it before a base stands here."
            }
            GameText(description, color = TextDim, fontSize = 12.sp)
            if (lord?.vassal == true) return@Column
        }
        else if (poi != null) PoiDetails(camp, poi)
        else GameText(if (explored) "Send scouts to reveal the land around it, or found a satellite city." else "Unknown. Send soldiers to scout.", color = TextDim, fontSize = 12.sp)

        // Multi-city expansion: allow founding a Satellite City on any explored passable tile or cleared POI.
        val settleableTile = view == null && explored && rivalSite == null &&
            (poi == null || (poi.cleared && poi.kind != PoiKind.RIVAL_CAPITAL))
        if (settleableTile) {
            val cap = EvolutionContent.maxColoniesFor(camp.evolution.era)
            val cost = camp.colonyFoundCost()
            val (canFound, foundReason) = camp.canFoundColony(x, y)
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .tray(PanelCardBg, 10.dp, rim = if (canFound) Gold.copy(alpha = 0.65f) else PanelBorderSoft)
                    .padding(8.dp),
            ) {
                GameText(
                    "FOUND SATELLITE CITY (${camp.evolution.colonies.size}/$cap)",
                    color = GoldLight,
                    fontFamily = GameFont,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (f in ColonyFocus.entries) {
                        val on = f == chosenFocus
                        val col = Color(0xFF000000L or f.accentRgb.toLong())
                        Box(
                            Modifier
                                .weight(1f)
                                .tray(if (on) col.copy(alpha = 0.28f) else SteelBottom, 6.dp, rim = if (on) col else PanelBorderSoft)
                                .clickable { UiSound.click(); chosenFocus = f }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GameText(f.shortLabel, color = if (on) col else TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                GameText(chosenFocus.summary, color = TextDim, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))
                CostRow(cost, camp.base.res.canAfford(cost), fontSize = 10)
                if (!canFound && foundReason != null) {
                    GameText(foundReason, color = Color(0xFFFFB070), fontSize = 10.sp)
                }
                Spacer(Modifier.height(5.dp))
                MenuButton("FOUND ${chosenFocus.shortLabel.uppercase()} CITY", Modifier.fillMaxWidth(), primary = canFound, enabled = canFound) {
                    c.foundColony(x, y, chosenFocus)
                }
            }
        }
        if (rivalSite == null && poi?.cleared == true && poi.kind != PoiKind.RIVAL_CAPITAL) return@Column
        if (poi?.kind == PoiKind.RIVAL_CAPITAL && lord?.vassal == true) return@Column

        camp.etaSeconds(x, y)?.let { GameText("March time: ~${it}s each way", color = TextDim, fontSize = 12.sp) }
        SectionLabel("Choose soldiers")
        if (hud.garrison.values.sum() == 0) {
            GameText("No soldiers at home. Recruit at the Barracks (ARMY).", color = Color(0xFFFFC59A), fontSize = 12.sp)
            return@Column
        }
        for (u in Content.units) {
            val have = hud.garrison[u.id] ?: 0
            if (have == 0) continue
            val n = counts[u.id] ?: 0
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                val name = EvolutionContent.unitName(camp.evolution.era, u.id)
                Image(unitPainter(u.id, camp.evolution.era), name, Modifier.size(34.dp))
                GameText("$name ($have)", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                StepButton("−") { counts[u.id] = (n - 1).coerceAtLeast(0) }
                GameText("$n", color = Gold, fontFamily = GameFont, fontSize = 16.sp, modifier = Modifier.width(28.dp).padding(horizontal = 6.dp))
                StepButton("+") { counts[u.id] = (n + 1).coerceAtMost(have) }
            }
        }
        val squadPower = counts.entries.sumOf { (id, n) -> (Content.unit(id).power * n).toDouble() }
        val power = if (view != null) squadPower.toInt()
            else (squadPower * camp.evolution.era.troopPowerMult * camp.evolution.colonyTroopPowerMult * camp.armory.troopPower).toInt()
        val defense = target?.takeUnless { isAlly }?.defense?.toInt()
            ?: rivalSite?.let { camp.rivalBaseDefense(it.id).toInt() }
            ?: poi?.let { if (it.kind == PoiKind.RIVAL_CAPITAL) lord?.defense ?: 0f else it.power }?.toInt() ?: 0
        GameText(
            "Squad power ⚔ $power" + if (defense > 0) "  vs  defense ⚔ $defense" else "",
            color = if (defense == 0 || power >= defense) Color(0xFF9CE8A8) else Color(0xFFFFC59A), fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuButton("ALL") { for (u in Content.units) counts[u.id] = hud.garrison[u.id] ?: 0 }
            val action = when {
                isAlly -> "REINFORCE"
                target != null || rivalSite != null -> "ATTACK"
                poi != null -> "MARCH"
                else -> "SCOUT"
            }
            MenuButton(action, Modifier.weight(1f), primary = true, enabled = counts.values.sum() > 0) {
                if (c.sendExpedition(counts.filterValues { it > 0 }, poi?.id ?: -1, x, y)) onDone()
            }
        }
    }
}

@Composable
private fun PoiDetails(camp: Campaign, poi: Poi) {
    val lootText = listOfNotNull(
        poi.loot.gold.takeIf { it > 0 }?.let { "$it gold" },
        poi.loot.wood.takeIf { it > 0 }?.let { "$it wood" },
        poi.loot.stone.takeIf { it > 0 }?.let { "$it stone" },
    ).joinToString(", ")
    when (poi.kind) {
        PoiKind.CACHE -> GameText(if (poi.cleared) "Already looted." else "Unguarded supplies: $lootText", color = TextDim, fontSize = 12.sp)
        PoiKind.CAMP, PoiKind.RUINS ->
            if (poi.cleared) GameText("Cleared.", color = Color(0xFF9CE8A8), fontSize = 12.sp)
            else GameText("Guarded (defense ⚔ ${poi.power.toInt()}). Loot: $lootText", color = TextDim, fontSize = 12.sp)
        PoiKind.RIVAL_CAPITAL -> camp.lordAt(poi.id)?.let { lord -> GameText(
            if (camp.mp?.mode == MatchMode.VERSUS)
                "Defense ⚔ ${lord.defense.toInt()}. Your army storms ${lord.name}'s base for real – their towers and soldiers fight back. Every attacker who reaches the keep steals 5% of their resources."
            else "Defense ⚔ ${lord.defense.toInt()}. Win 3 assaults to make ${lord.name} your vassal. Each victory plunders their treasury.",
            color = TextDim, fontSize = 12.sp,
        ) }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF39425A)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GameText(label, color = Color.White, fontSize = 16.sp) }
}
