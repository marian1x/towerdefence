package com.marian1x.agesofsiege.ui

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Campaign
import com.marian1x.agesofsiege.core.ColonyFocus
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EvolutionContent
import com.marian1x.agesofsiege.core.MatchMode
import com.marian1x.agesofsiege.core.Phase
import com.marian1x.agesofsiege.core.Poi
import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.RivalMission
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.game.GameController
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
        Row(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(10.dp)) {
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
                GameText(
                    "Drag to pan · pinch to zoom",
                    color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(10.dp)).background(Color(0xB0101420)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            SidePanel(c, camp)
        }
    }
}

@Composable
private fun SidePanel(c: GameController, camp: Campaign) {
    val hud = c.hud
    val evo = camp.evolution
    Column(
        Modifier.width(264.dp).fillMaxHeight().padding(end = 9.dp, top = 9.dp, bottom = 9.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF1273141), Color(0xF3121926))))
            .border(1.dp, Color(0xFF4F5660), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState()).padding(12.dp),
    ) {
        GameText(hud.settings.lordName, fontFamily = GameFont, fontSize = 19.sp, color = Gold)
        GameText(
            "${evo.era.label} · Galaxy ${GameController.roman(evo.galaxy)} · Outposts ${evo.outposts}",
            color = Color(0xFF000000L or evo.era.accentRgb.toLong()),
            fontSize = 11.sp,
        )
        if (evo.era == Era.CYBERPUNK) {
            GameText(
                if (evo.arkLaunched) "Orbital Ark: LAUNCHED" else "Orbital Ark: Stage ${evo.arkStage}/5",
                color = Color(0xFFF0ABFC),
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(Color(0xB3111722)).padding(6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            RealmResource(ResourceKind.GOLD, hud.gold)
            RealmResource(ResourceKind.WOOD, hud.wood)
            RealmResource(ResourceKind.STONE, hud.stone)
        }
        GameText(
            "Army ${hud.armyTotal}/${hud.armyCap} · ${hud.readyTroops} at base · ${hud.away} away",
            color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
        )
        if (hud.phase == Phase.ACTIVE) {
            GameText("⚠ Wave ${hud.wave} is attacking your base!", color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        } else {
            GameText("Next wave in ${hud.countdown}s", color = TextDim, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        val sel = hud.realmSel
        if (sel == null) {
            GameText("Tap the land to choose a destination.", color = Color.White, fontSize = 14.sp)
        } else {
            SelectionCard(c, sel.first, sel.second) { hud.realmSel = null }
        }
        if (camp.mp != null) MatchStatus(c) else RivalStatus(c)
        if (sel == null) Legend()
        if (hud.reports.isNotEmpty()) {
            SectionLabel("Reports")
            for ((text, good) in hud.reports.take(8)) {
                GameText("• $text", color = if (good) Color(0xFF9CE8A8) else Color(0xFFFFC59A), fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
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
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = 12f * density
        }
    }
    val bg = remember { Paint().apply { isAntiAlias = true } }
    val rect = remember { RectF() }
    val pos = remember { FloatArray(2) }
    Canvas(Modifier.fillMaxSize()) {
        c.frame.intValue // redraw every frame
        val camp = c.campaign
        val world = camp.world
        val r3d = c.r3d
        if (!r3d.showingRealm) return@Canvas
        val canvas = drawContext.canvas.nativeCanvas

        fun tag(x: Float, y: Float, z: Float, text: String, color: Int, fill: Int = 0xCC101420.toInt()) {
            if (!r3d.worldToScreen(x, y, z, pos)) return
            val w = paint.measureText(text) / 2 + 7f * density
            rect.set(pos[0] - w, pos[1] - 15f * density, pos[0] + w, pos[1] + 4f * density)
            bg.color = fill
            canvas.drawRoundRect(rect, 8f * density, 8f * density, bg)
            paint.color = color
            canvas.drawText(text, pos[0], pos[1] - 1f * density, paint)
        }

        val home = c.realm.labelAnchor(world.home.first, world.home.second, 2.9f)
        val view = camp.mp
        tag(home[0], home[1], home[2], view?.me?.name ?: c.hud.settings.lordName, 0xFF9FC8FF.toInt())
        if (view != null && view.setup.realmFormat != null) {
            for (p in view.players) {
                if (p.slot == view.mySlot) continue
                val a = c.realm.labelAnchor(p.homeX, p.homeY, 3f)
                val enemy = view.isOpponent(p.slot)
                val label = if (enemy) "${p.name} ⚔${p.defense.toInt()}" else "🤝 ${p.name}"
                tag(a[0], a[1], a[2], label, if (enemy) 0xFFFF8A7A.toInt() else 0xFF7FB8FF.toInt())
            }
        }
        world.allyHome?.let { (ax, ay) ->
            val a = c.realm.labelAnchor(ax, ay, 2.9f)
            tag(a[0], a[1], a[2], "🤝 ${view?.other?.name ?: "Ally"}", 0xFF7FB8FF.toInt())
        }
        for (col in camp.evolution.colonies) {
            val a = c.realm.labelAnchor(col.x, col.y, 2.3f)
            tag(a[0], a[1], a[2], "${col.name} · Lv.${col.level}", 0xFF000000.toInt() or col.focus.accentRgb)
        }
        for (p in world.pois) {
            val visible = world.isExplored(p.x, p.y) || (p.kind == PoiKind.RIVAL_CAPITAL && camp.rival.contact)
            if (!visible) continue
            if (camp.rivalControls(p.id)) {
                val level = camp.rival.frontier.bases[p.id]
                val a = c.realm.labelAnchor(p.x, p.y, if (level != null) 2.5f else 1.8f)
                val label = camp.rivalBaseName(p.id) + if (level == null) "" else " · Lv.$level"
                tag(a[0], a[1], a[2], label, if (camp.rival.vassal) 0xFF9CE8A8.toInt() else 0xFFFF8A7A.toInt(), 0xCC3A1010.toInt())
                continue
            }
            if (p.cleared && p.kind != PoiKind.RUINS && p.kind != PoiKind.RIVAL_CAPITAL) continue
            val a = c.realm.labelAnchor(p.x, p.y, if (p.kind == PoiKind.RIVAL_CAPITAL) 3.0f else 1.4f)
            when (p.kind) {
                PoiKind.CACHE -> tag(a[0], a[1], a[2], "Supplies", 0xFFFFD34D.toInt())
                PoiKind.CAMP -> tag(a[0], a[1], a[2], "Camp ⚔${p.power.toInt()}", 0xFFFFB0A0.toInt())
                PoiKind.RUINS -> if (p.cleared) tag(a[0], a[1], a[2], "Ruins ✓", 0xFF9CE8A8.toInt())
                else tag(a[0], a[1], a[2], "Ruins ⚔${p.power.toInt()}", 0xFFE0D0FF.toInt())
                PoiKind.RIVAL_CAPITAL -> if (camp.rival.vassal) tag(a[0], a[1], a[2], "${camp.rival.name} (vassal)", 0xFF9CE8A8.toInt())
                else tag(a[0], a[1], a[2], "${camp.rival.name} ⚔${camp.rival.defense.toInt()}", 0xFFFF8A7A.toInt(), 0xCC3A1010.toInt())
            }
        }
        for (e in camp.expeditions) {
            val a = c.realm.armyAnchor(e)
            val power = e.troops.sumOf { Content.troopPower(it).toDouble() }.toInt()
            val mine = view == null || e.owner == view.mySlot
            val cell = e.path[e.progress.toInt().coerceIn(0, e.path.lastIndex)]
            if (!mine && !world.isExplored(cell % World.W, cell / World.W)) continue
            val owner = if (mine) "" else "${view?.players?.getOrNull(e.owner)?.name ?: "?"} "
            val color = when {
                view?.isOpponent(e.owner) == true -> 0xFFFF8A7A.toInt()
                !mine -> 0xFF9FC8FF.toInt()
                e.returning -> 0xFF9CE8A8.toInt()
                else -> 0xFFFFD34D.toInt()
            }
            val state = if (e.besieging) "⚔ sieging " else if (e.returning) "↩ " else ""
            tag(a[0], a[1], a[2], "$owner$state${e.troops.size} ⚔$power", color)
        }
        if (view == null) for (march in listOfNotNull(camp.rival.frontier.expedition, camp.rival.frontier.raid)) {
            if (!world.isExplored(march.cell % World.W, march.cell / World.W)) continue
            val a = c.realm.rivalMarchAnchor(march)
            val label = when (march.mission) {
                RivalMission.SCOUT -> "Rival scouts"
                RivalMission.CONQUER -> "Rival expedition"
                RivalMission.RAID -> "Raid · ${march.units} troops"
            }
            tag(a[0], a[1], a[2], label, 0xFFFF8A7A.toInt(), 0xCC3A1010.toInt())
        }
    }
}

@Composable
private fun RivalStatus(c: GameController) {
    c.hud.realmSecond
    val camp = c.campaign
    val r = camp.rival
    val known = r.contact || camp.world.isExplored(camp.world.rivalHome.first, camp.world.rivalHome.second)
    SectionLabel("Rival")
    when {
        !known -> GameText("A rival lord rules somewhere to the east. Explore to find them.", color = TextDim, fontSize = 12.sp)
        r.vassal -> GameText("${r.name} is your vassal and pays tribute.", color = Color(0xFF9CE8A8), fontSize = 13.sp)
        else -> {
            GameText("${r.name} · ${r.era.shortLabel}", color = Color(0xFFFF8A7A), fontFamily = GameFont, fontSize = 16.sp)
            GameText("Capital defense ⚔ ${r.defense.toInt()} · victories ${r.defeats}/3", color = Color.White, fontSize = 12.sp)
            val f = r.frontier
            if (r.contact) GameText(
                if (r.arkLaunched) "Their Ark has left the galaxy" else if (f.ark > 0) "Orbital Ark: stage ${f.ark}/5" else f.goal.label,
                color = if (f.ark > 0) Color(0xFFF0ABFC) else Color(0xFFFFC59A), fontSize = 12.sp,
            )
            if (f.ark > 0 && !r.arkLaunched) GameText("Every time you storm the capital, a stage falls.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
            val knownBases = camp.world.pois.count { it.id in r.frontier.bases && camp.world.isExplored(it.x, it.y) }
            GameText("Discovered rival bases: $knownBases", color = TextDim, fontSize = 12.sp)
            val raid = r.frontier.raid
            when {
                raid != null -> GameText("Raid from ${raid.origin} · ~${raid.secondsRemaining(camp.settings.pace)}s to your base",
                    color = Color(0xFFFFA18F), fontSize = 12.sp)
                camp.base.pendingRivalUnits > 0 -> GameText("Rival troops will join the next wave.", color = Color(0xFFFFA18F), fontSize = 12.sp)
                r.contact -> GameText("Rival musters again in ~${(r.raidTimer / camp.settings.pace.mult).toInt().coerceAtLeast(0)}s",
                    color = TextDim, fontSize = 12.sp)
            }
        }
    }
}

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
    SectionLabel("Map key")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    val poi = world.poiAt(x, y)?.takeIf { explored || (it.kind == PoiKind.RIVAL_CAPITAL && camp.rival.contact) }
    val rivalSite = poi?.takeIf { camp.rivalControls(it.id) }
    val isHome = x == world.home.first && y == world.home.second
    val view = camp.mp
    val players = c.mp?.realmPlayers.orEmpty().ifEmpty { view?.players.orEmpty() }
    val target = players.firstOrNull { it.slot != view?.mySlot && it.home == (x to y) }
    val isAlly = view != null && target != null && view.setup.allied(view.mySlot, target.slot)
    val counts = remember(x, y) { mutableStateMapOf<String, Int>() }
    var chosenFocus by remember(x, y) { mutableStateOf(ColonyFocus.RESOURCE) }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelCardBg).padding(10.dp)) {
        val title = when {
            isHome -> "Your capital"
            colony != null -> "${colony.name} · Lv.${colony.level}"
            target != null -> "${target.name}'s capital"
            rivalSite != null -> camp.rivalBaseName(rivalSite.id)
            poi != null -> if (poi.kind == PoiKind.RIVAL_CAPITAL) "${camp.rival.name}'s capital" else poi.kind.label
            !explored -> "Unexplored land"
            else -> terrain.name.lowercase().replaceFirstChar { it.uppercase() }
        }
        GameText(title, fontFamily = GameFont, fontSize = 18.sp, color = Color.White)
        if (target?.left == true) {
            GameText("This player left the match.", color = TextDim, fontSize = 12.sp)
            return@Column
        }
        if (colony != null) {
            val accent = Color(0xFF000000L or colony.focus.accentRgb.toLong())
            GameText("${colony.focus.label} · ${colony.focus.summary}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val upCost = EvolutionContent.colonyUpgradeCost(colony.level)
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
                camp.rival.vassal -> "Held by your vassal."
                rivalSite.id in camp.rival.frontier.bases -> "Forward base · Send troops to stop it launching raids."
                else -> "Captured camp · Take it before the rival builds a base."
            }
            GameText(description, color = TextDim, fontSize = 12.sp)
            if (camp.rival.vassal) return@Column
        }
        else if (poi != null) PoiDetails(camp, poi)
        else GameText(if (explored) "Send scouts to reveal the land around it, or found a satellite city." else "Unknown. Send soldiers to scout.", color = TextDim, fontSize = 12.sp)

        // Multi-city expansion: allow founding a Satellite City on any explored passable tile or cleared POI.
        val settleableTile = view == null && explored && rivalSite == null &&
            (poi == null || (poi.cleared && poi.kind != PoiKind.RIVAL_CAPITAL))
        if (settleableTile) {
            val cap = EvolutionContent.maxColoniesFor(camp.evolution.era)
            val cost = EvolutionContent.colonyFoundCost(camp.evolution.colonies.size)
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
        if (poi?.kind == PoiKind.RIVAL_CAPITAL && camp.rival.vassal) return@Column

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
                Image(painterResource(unitIcon(u.id)), name, Modifier.size(34.dp))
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
            ?: poi?.let { if (it.kind == PoiKind.RIVAL_CAPITAL) camp.rival.defense else it.power }?.toInt() ?: 0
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
        PoiKind.RIVAL_CAPITAL -> GameText(
            if (camp.mp?.mode == MatchMode.VERSUS)
                "Defense ⚔ ${camp.rival.defense.toInt()}. Your army storms ${camp.rival.name}'s base for real – their towers and soldiers fight back. Every attacker who reaches the keep steals 5% of their resources."
            else "Defense ⚔ ${camp.rival.defense.toInt()}. Win 3 assaults to make ${camp.rival.name} your vassal. Each victory plunders their treasury.",
            color = TextDim, fontSize = 12.sp,
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF39425A)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GameText(label, color = Color.White, fontSize = 16.sp) }
}
