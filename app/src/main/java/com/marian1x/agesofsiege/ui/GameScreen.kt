package com.marian1x.agesofsiege.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Armor
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.Phase
import com.marian1x.agesofsiege.core.StructureKind
import com.marian1x.agesofsiege.core.TargetPriority
import com.marian1x.agesofsiege.core.TowerSpecialization
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.InputMode
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.Screen
import com.marian1x.agesofsiege.game.SelectedInfo
import com.marian1x.agesofsiege.game.TutorialStep
import com.marian1x.agesofsiege.game.UiSound
import com.marian1x.agesofsiege.game.WaveBannerNotice
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds

@Composable
fun GameScreen(c: GameController) {
    val hud = c.hud
    BackHandler(enabled = hud.screen != Screen.MENU || hud.overlay != Overlay.NONE) {
        when {
            hud.overlay == Overlay.RESULTS -> c.leaveBattle()
            hud.overlay == Overlay.LEADERBOARD -> hud.overlay = if (c.battle?.finished == true) Overlay.RESULTS else Overlay.NONE
            hud.overlay == Overlay.SETTINGS || hud.overlay == Overlay.NEW_GAME || hud.overlay == Overlay.CONFIRM_RESTART ->
                hud.overlay = if (hud.screen == Screen.MENU || hud.screen == Screen.CAMPAIGN) Overlay.NONE else Overlay.PAUSE
            hud.overlay == Overlay.MULTIPLAYER -> {
                c.cancelMatch()
                hud.overlay = Overlay.NONE
            }
            hud.overlay != Overlay.NONE -> hud.overlay = Overlay.NONE
            hud.screen == Screen.WORLD -> c.openBase()
            hud.screen == Screen.CAMPAIGN -> c.toMainMenu()
            else -> hud.overlay = Overlay.PAUSE
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { c.r3d.surfaceView }, modifier = Modifier.fillMaxSize())
        AnimatedContent(
            targetState = hud.screen,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "screenTransition",
        ) { screen ->
            when (screen) {
                Screen.GAME -> {
                    Box(Modifier.fillMaxSize()) {
                        // Camera gestures + taps on the 3D world.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    // panZoomLock: a pinch never turns into an accidental rotation.
                                    detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, rotation ->
                                        if (pan != Offset.Zero) c.onPan(centroid.x, centroid.y, pan.x, pan.y)
                                        if (zoom != 1f) c.onZoom(zoom)
                                        if (rotation != 0f) c.onRotate(rotation)
                                    }
                                }
                                .pointerInput(Unit) { detectTapGestures(onTap = { c.onTap(it.x, it.y) }) }
                        )
                        WorldOverlay(c)
                        Hud(c)
                    }
                }
                Screen.WORLD -> WorldMapScreen(c)
                Screen.MENU -> MainMenu(c)
                Screen.CAMPAIGN -> CampaignMapScreen(c)
            }
        }
        when (hud.overlay) {
            Overlay.PAUSE -> PauseMenu(c)
            Overlay.SETTINGS -> SettingsPanel(c)
            Overlay.NEW_GAME -> NewGamePanel(c)
            Overlay.CONFIRM_RESTART -> ConfirmRestart(c)
            Overlay.ARMY -> ArmyPanel(c)
            Overlay.MULTIPLAYER -> MultiplayerPanel(c)
            Overlay.SPECIALIZATION -> hud.selected?.let { SpecializationDialog(c, it) }
            Overlay.BRIEFING -> hud.briefing?.let { BriefingDialog(c, it) }
            Overlay.RESULTS -> hud.summary?.let { ResultsDialog(c, it) }
            Overlay.PERKS -> PerksDialog(c)
            Overlay.QUESTS -> QuestsDialog(c)
            Overlay.DAILY -> DailyDialog(c)
            Overlay.LEADERBOARD -> LeaderboardDialog(c)
            Overlay.BESTIARY -> BestiaryDialog(hud.bestiaryEnemyId ?: "raider") { hud.overlay = Overlay.NONE }
            Overlay.NONE -> Unit
        }
        if (hud.screen != Screen.MENU) {
            WaitingForFriend(c)
            if (hud.screen == Screen.GAME) CoopWaiting(c)
            Toasts(c)
        }
    }
}

/** Short messages (rejections, reports) – shown on every in-game screen. */
@Composable
private fun Toasts(c: GameController) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 96.dp), contentAlignment = Alignment.TopCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (t in c.hud.toasts) {
                LaunchedEffect(t.id) {
                    delay(3.seconds)
                    c.dismissToast(t)
                }
                Panel(accent = Color(t.color).copy(alpha = 0.7f), cornerRadius = 10.dp) {
                    Text(
                        t.text,
                        color = Color(t.color),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ overlay (health bars, badges, gates, numbers)

@Composable
private fun WorldOverlay(c: GameController) {
    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(4f, 0f, 2f, android.graphics.Color.argb(220, 0, 0, 0))
        }
    }
    val pos = remember { FloatArray(2) }
    Canvas(Modifier.fillMaxSize()) {
        val tick = c.frame.intValue // redraw every frame
        val r = c.r3d
        val g = c.game
        val barW = 32.dp.toPx()
        val barH = 4.5.dp.toPx()

        // Animated enemy path preview from active gates to the Keep during PREP or Build mode.
        if ((g.phase == Phase.PREP || c.hud.mode is InputMode.Build) && !c.hud.intro) {
            val paths = c.activeGatePaths()
            val prevPt = FloatArray(2)
            val animPhase = (tick * 0.045f) % 1f
            for (path in paths) {
                var hasPrev = false
                for ((idx, pt) in path.withIndex()) {
                    if (!r.worldToScreen(pt.first, 0.08f, pt.second, pos)) {
                        hasPrev = false
                        continue
                    }
                    if (hasPrev) {
                        val a = Offset(prevPt[0], prevPt[1])
                        val b = Offset(pos[0], pos[1])
                        drawLine(Color(0x55120E14), a, b, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color(0x88FFCA4F), a, b, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        // Marching directional glow dot along every 3rd segment.
                        if (idx % 3 == 0) {
                            val dot = a + (b - a) * animPhase
                            drawCircle(Color(0xCCFFE594), 3.4.dp.toPx(), dot)
                        }
                    }
                    prevPt[0] = pos[0]
                    prevPt[1] = pos[1]
                    hasPrev = true
                }
            }
        }

        // Active gate indicators during PREP phase (pulsing arrows pointing toward incoming wave gates).
        if (g.phase == Phase.PREP && !c.hud.intro) {
            val activeGates = if (g.level != null) g.gates.indices.toList() else (0 until minOf(g.gates.size, Content.gatesFor(g.wave))).toList()
            val pulse = 0.75f + 0.25f * sin(tick * 0.1f)
            val margin = 38.dp.toPx()
            val badgeR = 13.dp.toPx()
            for (gi in activeGates) {
                val (gx, gy) = g.gates[gi]
                if (!r.worldToScreen(gx + 0.5f, 1.0f, gy + 0.5f, pos)) continue
                val onScreen = pos[0] in margin..(size.width - margin) && pos[1] in margin..(size.height - margin)
                val cx = pos[0].coerceIn(margin, size.width - margin)
                val cy = pos[1].coerceIn(margin, size.height - margin)
                val radius = badgeR * (0.92f + 0.12f * pulse)
                drawCircle(Color(0xDD7A1F1A), radius, Offset(cx, cy))
                drawCircle(GoldLight.copy(alpha = 0.9f), radius, Offset(cx, cy), style = Stroke(2.dp.toPx()))
                if (!onScreen) {
                    val ang = atan2(pos[1] - cy, pos[0] - cx)
                    val tip = Offset(cx + cos(ang) * (radius + 8.dp.toPx()), cy + sin(ang) * (radius + 8.dp.toPx()))
                    val l = Offset(cx + cos(ang + 0.55f) * radius, cy + sin(ang + 0.55f) * radius)
                    val rr = Offset(cx + cos(ang - 0.55f) * radius, cy + sin(ang - 0.55f) * radius)
                    val tri = Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(rr.x, rr.y); close() }
                    drawPath(tri, GoldLight)
                }
                // Small skull/sword diamond inside badge.
                val d = radius * 0.44f
                val dia = Path().apply {
                    moveTo(cx, cy - d); lineTo(cx + d, cy); lineTo(cx, cy + d); lineTo(cx - d, cy); close()
                }
                drawPath(dia, GoldLight)
            }
        }

        // Ground shadow ellipses beneath flying enemies so airborne height reads clearly.
        for (e in g.enemies) {
            if (!e.alive || !e.def.flying) continue
            if (!r.worldToScreen(e.x, 0.04f, e.y, pos)) continue
            val rw = 14.dp.toPx() * e.def.scale
            val rh = 7.dp.toPx() * e.def.scale
            drawOval(Color(0x66060508), Offset(pos[0] - rw, pos[1] - rh), Size(rw * 2f, rh * 2f))
        }

        // Enemy health bars + trait / status pips.
        for (e in g.enemies) {
            if (!e.alive || e.hp >= e.maxHp) continue
            if (!r.worldToScreen(e.x, GameController.enemyVisualScale(e.def) * 1.05f + 0.12f, e.y, pos)) continue
            val w = barW * (0.85f + 0.25f * e.def.scale)
            val left = pos[0] - w / 2
            drawRoundRect(Color(0xDD110F16), Offset(left - 1.5f, pos[1] - 1.5f), Size(w + 3f, barH + 3f), CornerRadius(3f))
            val f = (e.hp / e.maxHp).coerceIn(0f, 1f)
            val col = if (f > 0.5f) Success else if (f > 0.25f) Gold else Danger
            drawRoundRect(col, Offset(left, pos[1]), Size(w * f, barH), CornerRadius(2f))

            // Left status pips: chilled ice, burning flame, brittle violet.
            var leftCursor = left - barH * 1.05f
            if (e.slowTimer > 0f) {
                val center = Offset(leftCursor, pos[1] + barH * 0.5f)
                drawCircle(Color(0xDD0B253A), barH * 0.78f, center)
                drawCircle(if (e.deepSlowTimer > 0f) Color(0xFF4CD6FF) else Color(0xFF90EAFF), barH * 0.46f, center)
                leftCursor -= barH * 1.55f
            }
            if (e.burnTimer > 0f) {
                val center = Offset(leftCursor, pos[1] + barH * 0.5f)
                drawCircle(Color(0xDD3D1208), barH * 0.78f, center)
                drawCircle(Color(0xFFFF7A2E), barH * 0.48f, center)
                leftCursor -= barH * 1.55f
            }
            if (e.brittleTimer > 0f || e.armorShred > 0f) {
                val center = Offset(leftCursor, pos[1] + barH * 0.5f)
                drawCircle(Color(0xDD28143A), barH * 0.78f, center)
                drawCircle(Color(0xFFD5A6FF), barH * 0.46f, center)
            }
            // Right trait pips: heavy armor shield or flying wing dot.
            var rightCursor = left + w + barH * 1.05f
            if (e.def.armor == Armor.HEAVY) {
                val c0 = Offset(rightCursor, pos[1] + barH * 0.5f)
                drawCircle(Color(0xDD1E222E), barH * 0.78f, c0)
                drawCircle(Color(0xFFC8D2E0), barH * 0.44f, c0)
                rightCursor += barH * 1.55f
            }
            if (e.def.flying) {
                val c0 = Offset(rightCursor, pos[1] + barH * 0.5f)
                drawCircle(Color(0xDD2E2038), barH * 0.78f, c0)
                drawCircle(Color(0xFFFFB76B), barH * 0.44f, c0)
            }
        }
        // Veterancy pips + ready-to-specialize crown + affordable-upgrade indicator above towers.
        val mySlot = c.hud.coop?.slot ?: 0
        val purse = g.purse(mySlot)
        val badgePulse = 0.85f + 0.15f * sin(tick * 0.12f)
        for (s in g.structures.values) {
            if (s.kind != StructureKind.TOWER) continue
            if (!r.worldToScreen(s.cx, c.markerHeight(s), s.cy, pos)) continue
            if (s.rank >= 2) {
                val n = s.rank - 1
                val gap = 7.dp.toPx()
                for (i in 0 until n) {
                    val x = pos[0] + (i - (n - 1) / 2f) * gap
                    drawChevron(Offset(x, pos[1]), 3.3.dp.toPx())
                }
            }
            val mine = c.hud.coop == null || s.owner == mySlot
            if (!mine || c.hud.intro) continue
            val canSpec = !s.towerDef.isSupport && s.level >= Content.SPECIALIZATION_LEVEL && s.specialization == null
            if (canSpec) {
                // Pulsing golden crown badge when a Level 3 tower can pick a specialization.
                val cy = pos[1] - 13.dp.toPx() - (badgePulse - 0.85f) * 8.dp.toPx()
                val cr = 8.dp.toPx() * badgePulse
                drawCircle(Color(0xDD241B0A), cr, Offset(pos[0], cy))
                drawCircle(GoldLight, cr, Offset(pos[0], cy), style = Stroke(1.6.dp.toPx()))
                val cw = cr * 0.62f
                val ch = cr * 0.48f
                val crown = Path().apply {
                    moveTo(pos[0] - cw, cy + ch * 0.65f)
                    lineTo(pos[0] - cw, cy - ch * 0.35f)
                    lineTo(pos[0] - cw * 0.38f, cy + ch * 0.1f)
                    lineTo(pos[0], cy - ch * 0.72f)
                    lineTo(pos[0] + cw * 0.38f, cy + ch * 0.1f)
                    lineTo(pos[0] + cw, cy - ch * 0.35f)
                    lineTo(pos[0] + cw, cy + ch * 0.65f)
                    close()
                }
                drawPath(crown, GoldLight)
            } else if (c.hud.selected?.id != s.id) {
                val up = g.upgradeCost(s)
                if (up != null && purse.canAfford(up)) {
                    // Subtle green upward pip when an upgrade is affordable.
                    val ux = pos[0] + 13.dp.toPx()
                    val uy = pos[1] - 4.dp.toPx()
                    val ur = 5.5.dp.toPx()
                    drawCircle(Color(0xDD11281B), ur, Offset(ux, uy))
                    drawCircle(Success, ur, Offset(ux, uy), style = Stroke(1.2.dp.toPx()))
                    val arrow = Path().apply {
                        moveTo(ux - ur * 0.42f, uy + ur * 0.18f)
                        lineTo(ux, uy - ur * 0.36f)
                        lineTo(ux + ur * 0.42f, uy + ur * 0.18f)
                    }
                    drawPath(arrow, Success, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
        for (t in c.floatingTexts) {
            if (!r.worldToScreen(t.x, t.y, t.z, pos)) continue
            val a = (t.life / t.maxLife).coerceIn(0f, 1f)
            textPaint.color = t.color
            textPaint.alpha = (255 * minOf(1f, a * 2f)).toInt()
            textPaint.textSize = (if (t.big) 20.sp else 13.sp).toPx()
            drawContext.canvas.nativeCanvas.drawText(t.text, pos[0], pos[1], textPaint)
        }
        // Coins fly from fallen raiders to the gold counter (top-left).
        val target = Offset(36.dp.toPx(), 28.dp.toPx())
        val coinR = 5.dp.toPx()
        for (f in c.coinFlies) {
            val t = f.t.coerceIn(0f, 1f)
            val e = t * t
            val start = Offset(f.x, f.y)
            val ctrl = Offset(f.x + (target.x - f.x) * 0.2f, minOf(f.y, target.y) - 80f)
            val p = start * ((1 - e) * (1 - e)) + ctrl * (2 * e * (1 - e)) + target * (e * e)
            drawCircle(GoldDark, coinR, p)
            drawCircle(GoldLight, coinR * 0.72f, p)
        }
    }
}

private fun DrawScope.drawChevron(center: Offset, s: Float) {
    val p = Path().apply {
        moveTo(center.x - s, center.y - s * 0.4f)
        lineTo(center.x, center.y + s * 0.6f)
        lineTo(center.x + s, center.y - s * 0.4f)
    }
    drawPath(p, Color(0xFF000000), style = Stroke(width = s * 1.2f, cap = StrokeCap.Round))
    drawPath(p, GoldLight, style = Stroke(width = s * 0.62f, cap = StrokeCap.Round))
}

// ------------------------------------------------------------------ HUD

@Composable
private fun Hud(c: GameController) {
    val hud = c.hud
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(10.dp)) {
        if (hud.intro) {
            Panel(Modifier.align(Alignment.Center), accent = Gold, cornerRadius = 16.dp) {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        hud.battleName.uppercase(),
                        color = GoldLight,
                        fontFamily = GameFont,
                        fontSize = 26.sp,
                        style = TextStyle(shadow = TitleShadow),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Tap anywhere to begin", color = TextDim, fontSize = 12.sp)
                }
            }
            return@Box
        }
        // Top-left resources.
        Column(Modifier.align(Alignment.TopStart)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ResourceChip(ResourceKind.GOLD, hud.gold, pulse = hud.goldPulse)
                if (!hud.goldOnly) {
                    ResourceChip(ResourceKind.WOOD, hud.wood)
                    ResourceChip(ResourceKind.STONE, hud.stone)
                }
            }
            MatchBadge(c, Modifier.padding(top = 6.dp))
            RacePanel(c, Modifier.padding(top = 6.dp))
            TeamPanel(c, Modifier.padding(top = 6.dp))
        }
        // Top-center wave banner + boss bar + FTUE tutorial prompt + cinematic wave start banner.
        Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            WaveBanner(c, Modifier)
            BossBar(c, Modifier.padding(top = 6.dp))
            hud.tutorialStep?.let { step ->
                TutorialBanner(step, onSkip = c::skipTutorial, modifier = Modifier.padding(top = 6.dp))
            }
            AnimatedVisibility(
                visible = hud.waveNotice != null,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.88f, animationSpec = tween(220)) + slideInVertically { -it / 3 },
                exit = fadeOut(tween(260)) + scaleOut(targetScale = 0.94f, animationSpec = tween(260)) + slideOutVertically { -it / 4 },
            ) {
                hud.waveNotice?.let { notice ->
                    WaveNoticeBanner(notice, onDismiss = { c.dismissWaveNotice(notice.id) }, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        // Top-right controls.
        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!c.inMatch) {
                    RoundButton(
                        icon = if (hud.paused) GameIcon.PLAY else GameIcon.PAUSE,
                        highlight = hud.paused,
                        onClick = c::togglePause,
                        actionLabel = if (hud.paused) "Resume" else "Pause",
                    )
                    RoundButton("${hud.speed}×", onClick = c::toggleSpeed, highlight = hud.speed > 1, actionLabel = "Toggle speed")
                }
                RoundButton(icon = GameIcon.MENU, onClick = { hud.overlay = Overlay.PAUSE }, actionLabel = "Menu")
            }
            Spacer(Modifier.height(6.dp))
            CameraControls(c)
            Spacer(Modifier.height(8.dp))
            if (!hud.inBattle) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NavButton("ARMY ${hud.garrison.values.sum() + hud.away}/${hud.armyCap}", icon = GameIcon.SWORDS) { hud.overlay = Overlay.ARMY }
                NavButton(
                    if (hud.expeditionCount > 0) "REALM •${hud.expeditionCount}" else "REALM",
                    icon = GameIcon.COMPASS,
                ) { c.openRealm() }
            }
            if (updateWaiting) {
                Spacer(Modifier.height(6.dp))
                NavButton("UPDATE", highlight = true) { hud.overlay = Overlay.SETTINGS }
            }
        }
        Column(Modifier.align(Alignment.BottomStart), horizontalAlignment = Alignment.Start) {
            val mode = hud.mode
            val preview = hud.buildPreview
            if (preview != null && mode is InputMode.Build) {
                val statLine = buildStatSummary(preview.defId)
                Panel(
                    Modifier.padding(bottom = 6.dp),
                    accent = if (preview.valid) Success else Danger,
                    cornerRadius = 11.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column {
                            Text(
                                if (preview.valid) "${nameOf(preview.defId)} ready" else (preview.reason ?: "Can't build here"),
                                color = if (preview.valid) GoldLight else Danger,
                                fontFamily = GameFont,
                                fontSize = 14.sp,
                            )
                            if (statLine != null) {
                                Text(statLine, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                if (preview.valid) "Tap tile again or press BUILD" else "Tap another green tile",
                                color = TextDim,
                                fontSize = 10.sp,
                            )
                        }
                        if (preview.valid) {
                            NavButton("BUILD", icon = GameIcon.CHECK, highlight = true) { c.confirmBuildPreview() }
                        }
                        Text(
                            "CANCEL",
                            color = TextDim,
                            fontFamily = GameFont,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable { c.cancelBuildPreview() }.padding(horizontal = 4.dp),
                        )
                    }
                }
            } else if (mode !is InputMode.Normal) {
                val text = when (mode) {
                    is InputMode.Build -> if (mode.defId == "wall") "Tap tiles to place Stone Walls" else "Tap a tile to preview ${nameOf(mode.defId)}"
                    is InputMode.Cast -> "Tap the battlefield: ${mode.ability.description}"
                    InputMode.Normal -> ""
                }
                val statLine = (mode as? InputMode.Build)?.let { buildStatSummary(it.defId) }
                Panel(Modifier.padding(bottom = 6.dp), accent = Gold.copy(alpha = 0.75f), cornerRadius = 10.dp) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(text, color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (statLine != null) {
                                Text(statLine, color = TextDim, fontSize = 10.sp)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "CANCEL",
                            color = Danger,
                            fontFamily = GameFont,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { c.selectBuild(null); hud.mode = InputMode.Normal }.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            BuildBar(c, Modifier)
        }
        AbilityBar(c, Modifier.align(Alignment.BottomEnd))
        AnimatedVisibility(
            visible = hud.selected != null,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            hud.selected?.let { SelectionPanel(c, it) }
        }
    }
}

private fun nameOf(defId: String) =
    if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name

private fun buildStatSummary(defId: String): String? {
    if (!Content.isTower(defId)) return null
    val d = Content.tower(defId)
    if (d.id == "wall") return "Blocks & redirects ground paths"
    if (d.isSupport) return "+${(d.auraDamage * 100).toInt()}% DMG · +${(d.auraRate * 100).toInt()}% SPD · RNG ${"%.1f".format(d.range)}"
    val trait = when {
        !d.hitsAir -> " · Ground"
        d.chillSeconds > 0f -> " · Slow"
        d.splash > 0f -> " · Splash"
        d.damageType == com.marian1x.agesofsiege.core.DamageType.ANTI_ARMOR -> " · Anti-armor"
        else -> ""
    }
    return "DMG ${d.damage.toInt()} · RNG ${"%.1f".format(d.range)} · ${"%.1f".format(d.fireRate)}/s$trait"
}

@Composable
private fun WaveNoticeBanner(notice: WaveBannerNotice, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(notice.id) {
        delay(if (notice.isBoss) 2800L else 2100L)
        onDismiss()
    }
    val accent = if (notice.isBoss) Danger else GoldLight
    Panel(modifier.widthIn(min = 250.dp, max = 380.dp), accent = accent, cornerRadius = 14.dp) {
        Column(
            Modifier
                .background(
                    Brush.horizontalGradient(
                        if (notice.isBoss) listOf(Color(0x667A1A14), Color(0xAA4D100C), Color(0x667A1A14))
                        else listOf(Color(0x44423214), Color(0x66543D16), Color(0x44423214))
                    )
                )
                .padding(horizontal = 20.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(if (notice.isBoss) GameIcon.SKULL else GameIcon.SWORDS, color = accent, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    notice.title,
                    color = accent,
                    fontFamily = GameFont,
                    fontSize = 21.sp,
                    style = TextStyle(shadow = TitleShadow),
                )
                Spacer(Modifier.width(8.dp))
                VectorIcon(if (notice.isBoss) GameIcon.SKULL else GameIcon.SWORDS, color = accent, size = 18.dp)
            }
            Text(
                notice.subtitle,
                color = if (notice.isBoss) Color(0xFFFFD0C8) else TextDim,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

enum class ResourceKind { GOLD, WOOD, STONE }

@Composable
private fun ResourceChip(kind: ResourceKind, amount: Int, pulse: Int = 0) {
    // The gold coin bounces when flying coins arrive.
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        bounce.snapTo(1.38f)
        bounce.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f))
    }
    Panel(accent = if (kind == ResourceKind.GOLD) Gold.copy(alpha = 0.75f) else PanelBorder, cornerRadius = 12.dp) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ResourceIcon(kind, Modifier.size(18.dp).scale(bounce.value))
            Spacer(Modifier.width(6.dp))
            Text("$amount", color = if (kind == ResourceKind.GOLD) GoldLight else Color.White, fontFamily = GameFont, fontSize = 18.sp)
        }
    }
}

@Composable
fun ResourceIcon(kind: ResourceKind, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        when (kind) {
            ResourceKind.GOLD -> {
                drawCircle(GoldDark, s / 2)
                drawCircle(Gold, s / 2 * 0.84f)
                drawCircle(Color(0xFFFFF0B8), s / 2 * 0.42f, center = Offset(s * 0.42f, s * 0.42f))
            }
            ResourceKind.WOOD -> {
                drawRoundRect(Color(0xFF7A4E28), Offset(0f, s * 0.22f), Size(s, s * 0.56f), CornerRadius(s * 0.28f))
                drawCircle(Color(0xFFE2B57E), s * 0.24f, center = Offset(s * 0.78f, s * 0.5f))
                drawCircle(Color(0xFFB07A44), s * 0.12f, center = Offset(s * 0.78f, s * 0.5f))
            }
            ResourceKind.STONE -> {
                val p = Path().apply {
                    moveTo(s * 0.1f, s * 0.8f); lineTo(s * 0.25f, s * 0.3f); lineTo(s * 0.6f, s * 0.15f)
                    lineTo(s * 0.92f, s * 0.45f); lineTo(s * 0.85f, s * 0.85f); close()
                }
                drawPath(p, Color(0xFF8D939B))
                drawLine(Color(0xFFD7DBE0), Offset(s * 0.3f, s * 0.35f), Offset(s * 0.6f, s * 0.22f), strokeWidth = s * 0.08f)
            }
        }
    }
}

@Composable
private fun WaveBanner(c: GameController, modifier: Modifier) {
    val hud = c.hud
    Panel(modifier.widthIn(min = 264.dp), accent = Gold.copy(alpha = 0.7f), cornerRadius = 14.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SWORDS, color = GoldLight, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (hud.totalWaves > 0) "WAVE ${hud.wave}/${hud.totalWaves}" else "WAVE ${hud.wave}",
                    color = GoldLight,
                    fontFamily = GameFont,
                    fontSize = 19.sp,
                )
                Spacer(Modifier.width(10.dp))
                if (hud.phase == Phase.PREP) {
                    Text("in ${hud.countdown}s", color = TextDim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    val pulseCall = hud.tutorialStep == TutorialStep.CALL_WAVE
                    val callScale = if (pulseCall) {
                        val inf = rememberInfiniteTransition(label = "callPulse")
                        inf.animateFloat(
                            0.96f, 1.08f,
                            infiniteRepeatable(tween(620, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                            label = "callScale",
                        ).value
                    } else 1f
                    Box(
                        Modifier
                            .scale(callScale)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.verticalGradient(listOf(GoldLight, Gold)))
                            .border(if (pulseCall) 2.dp else 1.dp, Color(0xFFFFF2C2), RoundedCornerShape(8.dp))
                            .clickable { UiSound.click(); c.callWave() }
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text("CALL +${hud.countdown}", color = InkDark, fontFamily = GameFont, fontSize = 12.sp)
                    }
                } else {
                    Text("${hud.enemiesLeft} raiders left", color = Color(0xFFFF9B7A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(5.dp))
            // Keep HP bar with shield icon.
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SHIELD, color = Color(0xFF7ED8FF), size = 13.dp)
                Spacer(Modifier.width(5.dp))
                val f = (hud.keepHp / hud.keepMax.toFloat()).coerceIn(0f, 1f)
                val barColors = if (f > 0.45f) listOf(Color(0xFF42B4F5), Success) else listOf(Color(0xFFD1483E), Gold)
                Box(
                    Modifier
                        .width(164.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x8808070B))
                        .border(0.75.dp, PanelBorderSoft, RoundedCornerShape(4.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Brush.horizontalGradient(barColors)),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text("${hud.keepHp}", color = Color.White, fontFamily = GameFont, fontSize = 13.sp)
                if (hud.inBattle) {
                    Spacer(Modifier.width(10.dp))
                    StarTracker(c)
                }
            }
            if (hud.phase == Phase.PREP && hud.preview.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Row(
                    Modifier.widthIn(max = 350.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for ((id, n) in hud.preview) {
                        val e = Content.enemy(id)
                        val dotColor = when {
                            e.boss -> Danger
                            e.flying -> Color(0xFFFFB76B)
                            e.healPerSec > 0f -> Success
                            e.armor == Armor.HEAVY -> Color(0xFFC8D2E0)
                            else -> GoldLight
                        }
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(PanelCardBg)
                                .border(0.75.dp, if (e.boss) Danger.copy(alpha = 0.7f) else PanelBorderSoft, RoundedCornerShape(7.dp))
                                .clickable { UiSound.click(); c.openBestiary(id) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(dotColor))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "${e.name} ×$n",
                                color = if (e.boss) Color(0xFFFF9A8A) else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialBanner(step: TutorialStep, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier.widthIn(max = 370.dp), accent = GoldLight, cornerRadius = 12.dp) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(Gold)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text("${step.index}/5", color = InkDark, fontFamily = GameFont, fontSize = 11.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(step.title, color = GoldLight, fontFamily = GameFont, fontSize = 13.sp)
                Text(step.hint, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp)
            }
            Text(
                "SKIP",
                color = TextDim,
                fontFamily = GameFont,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { UiSound.click(); onSkip() }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun CameraControls(c: GameController) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        RoundButton(icon = GameIcon.ROTATE_LEFT, onClick = { c.onRotate(45f) }, actionLabel = "Rotate view left", size = 38.dp)
        RoundButton("N", onClick = c::resetCameraRotation, highlight = !c.cameraRotated, actionLabel = "Reset view to north", size = 38.dp)
        RoundButton(icon = GameIcon.ROTATE_RIGHT, onClick = { c.onRotate(-45f) }, actionLabel = "Rotate view right", size = 38.dp)
    }
}

private val defenseCards = Content.towers.map { it.id }
private val townCards = listOf("barracks", "house", "lumber", "quarry")

@Composable
private fun BuildBar(c: GameController, modifier: Modifier) {
    val hud = c.hud
    var town by remember { mutableStateOf(false) }
    if (hud.inBattle) town = false
    Row(
        modifier.padding(end = (70 * hud.abilities.size + 22).dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!hud.inBattle) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BuildCategory("Defense", !town) {
                if (town && hud.mode is InputMode.Build) c.selectBuild(null)
                town = false
            }
            BuildCategory("Town", town) {
                if (!town && hud.mode is InputMode.Build) c.selectBuild(null)
                town = true
            }
        }
        key(town) {
            Row(
                Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (id in if (town) townCards else hud.towers.ifEmpty { defenseCards }) {
                    val raw = if (town) Content.building(id).cost else Content.tower(id).cost
                    val cost = if (hud.goldOnly) raw.toGold() else raw
                    val selected = (hud.mode as? InputMode.Build)?.defId == id
                    val affordable = hud.gold >= cost.gold && hud.wood >= cost.wood && hud.stone >= cost.stone
                    val tutorialPulse = id == "archer" && hud.tutorialStep == TutorialStep.SELECT_ARCHER
                    BuildCard(id, cost, selected, affordable, tutorialPulse) { c.selectBuild(id) }
                }
            }
        }
    }
}

@Composable
private fun BuildCategory(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .width(68.dp)
            .clip(shape)
            .background(
                if (selected) Brush.verticalGradient(listOf(GoldLight, Gold))
                else Brush.verticalGradient(listOf(PanelBgTop, PanelBgBottom))
            )
            .border(1.dp, if (selected) Color(0xFFFFF2C2) else PanelBorder, shape)
            .clickable { UiSound.click(); onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (selected) InkDark else Color.White, fontFamily = GameFont, fontSize = 13.sp)
    }
}

@Composable
private fun BuildCard(
    id: String,
    cost: Cost,
    selected: Boolean,
    affordable: Boolean,
    tutorialPulse: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val pulseScale = if (tutorialPulse && !selected) {
        val inf = rememberInfiniteTransition(label = "cardPulse")
        inf.animateFloat(
            0.97f, 1.05f,
            infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "cardScale",
        ).value
    } else 1f
    val bgBrush = when {
        selected -> Brush.verticalGradient(listOf(Color(0xF54C3C1B), Color(0xF52A2110)))
        tutorialPulse -> Brush.verticalGradient(listOf(Color(0xF53B311B), Color(0xF5221C11)))
        else -> Brush.verticalGradient(listOf(PanelBgTop, PanelBgBottom))
    }
    Column(
        Modifier
            .scale(pulseScale)
            .width(92.dp)
            .clip(shape)
            .background(if (selected || tutorialPulse) GoldDark else SteelLedge)
            .padding(bottom = 2.5.dp)
            .clip(shape)
            .background(bgBrush)
            .border(if (selected || tutorialPulse) 2.dp else 1.dp, if (selected || tutorialPulse) GoldLight else PanelBorder, shape)
            .clickable { UiSound.click(); onClick() }
            .alpha(if (affordable || selected) 1f else 0.72f)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BuildIcon(id, Modifier.size(46.dp))
        Text(
            nameOf(id).replace(" Tower", "").replace("Stone ", ""),
            color = if (selected) GoldLight else if (affordable) Color.White else TextDim,
            fontSize = 12.sp,
            fontFamily = GameFont,
            maxLines = 1,
        )
        val role = when (id) {
            "archer" -> "Light foes"
            "ballista", "repeater" -> "Anti-armor"
            "catapult", "brazier" -> "Area splash"
            "frost" -> "Slows foes"
            "banner" -> "Aura buff"
            "wall" -> "Maze wall"
            "barracks" -> "Train troops"
            "house" -> "Gold income"
            "lumber" -> "Wood income"
            else -> "Stone income"
        }
        Text(role, color = TextDim, fontSize = 9.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        CostRow(cost, affordable)
    }
}

@Composable
internal fun CostRow(cost: Cost, affordable: Boolean, fontSize: Int = 10) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        val col = if (affordable) GoldLight else Danger.copy(alpha = 0.95f)
        if (cost.gold > 0) { ResourceIcon(ResourceKind.GOLD, Modifier.size(10.dp)); Text("${cost.gold}", color = col, fontWeight = FontWeight.Bold, fontSize = fontSize.sp) }
        if (cost.wood > 0) { ResourceIcon(ResourceKind.WOOD, Modifier.size(10.dp)); Text("${cost.wood}", color = col, fontWeight = FontWeight.Bold, fontSize = fontSize.sp) }
        if (cost.stone > 0) { ResourceIcon(ResourceKind.STONE, Modifier.size(10.dp)); Text("${cost.stone}", color = col, fontWeight = FontWeight.Bold, fontSize = fontSize.sp) }
    }
}

/** Build-card icons rendered from the real 3D models by tools/blender/render_previews.py. */
@Composable
private fun BuildIcon(id: String, modifier: Modifier) {
    if (id == "frost" || id == "brazier" || id == "repeater" || id == "banner") {
        NewTowerIcon(id, modifier)
        return
    }
    val res = when (id) {
        "archer" -> R.drawable.ic_build_archer
        "ballista" -> R.drawable.ic_build_ballista
        "catapult" -> R.drawable.ic_build_catapult
        "wall" -> R.drawable.ic_build_wall
        "house" -> R.drawable.ic_build_house
        "barracks" -> R.drawable.ic_build_barracks
        "lumber" -> R.drawable.ic_build_lumber
        else -> R.drawable.ic_build_quarry
    }
    Image(painterResource(res), contentDescription = nameOf(id), modifier = modifier)
}

@Composable
private fun SelectionPanel(c: GameController, s: SelectedInfo) {
    Panel(Modifier.width(236.dp), accent = Gold.copy(alpha = 0.75f), cornerRadius = 15.dp) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.name, color = GoldLight, fontFamily = GameFont, fontSize = 19.sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SteelBottom)
                        .clickable { c.deselect() },
                    contentAlignment = Alignment.Center,
                ) {
                    VectorIcon(GameIcon.CLOSE, color = TextDim, size = 12.dp)
                }
            }
            if (s.maxLevel > 1) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Text("LEVEL ${s.level}/${s.maxLevel}", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    for (i in 1..s.maxLevel) {
                        Box(
                            Modifier
                                .padding(end = 3.dp)
                                .size(7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i <= s.level) Gold else Color(0x38FFFFFF)),
                        )
                    }
                }
            }
            s.ownerName?.let { owner ->
                Text(
                    if (s.mine) "Built by you" else "Built by $owner",
                    color = Color(0xFF000000 or s.ownerColor.toLong()),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(s.stats, color = Color.White, fontSize = 12.sp, lineHeight = 16.sp)
            s.nextStats?.let { nextLine ->
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0x3036B86A))
                        .border(0.75.dp, Success.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                ) {
                    Text(nextLine, color = Success, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
                }
            }
            if (s.kind == StructureKind.TOWER) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rank ${GameController.roman(s.rank)}", color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("${s.kills} kills", color = TextDim, fontSize = 11.sp)
                }
                val next = s.nextRankXp
                val prev = Content.rankXp[(s.rank - 1).coerceIn(0, Content.rankXp.size - 1)]
                val f = if (next == null) 1f else (s.xp - prev).toFloat() / (next - prev)
                Spacer(Modifier.height(3.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x70000000))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).background(Brush.horizontalGradient(listOf(Gold, GoldLight))))
                }
                Text(if (next == null) "Max veterancy" else "${s.xp}/$next XP", color = TextDim, fontSize = 10.sp)
                val specialization = s.specialization
                if (specialization != null) {
                    val spec = Content.specProfile(s.defId, specialization)
                    Spacer(Modifier.height(4.dp))
                    Text("${spec.name} · ${spec.benefit}", color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
                } else if (s.level >= Content.SPECIALIZATION_LEVEL && !s.support && s.mine) {
                    Spacer(Modifier.height(6.dp))
                    NavButton("SPECIALIZE", icon = GameIcon.CROWN, highlight = true) { c.hud.overlay = Overlay.SPECIALIZATION }
                }
                if (!s.support && s.mine) {
                    Spacer(Modifier.height(7.dp))
                    Text("TARGET PRIORITY", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (p in TargetPriority.entries) {
                            val on = p == s.priority
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (on) Gold else SteelBottom)
                                    .border(0.75.dp, if (on) GoldLight else PanelBorderSoft, RoundedCornerShape(6.dp))
                                    .clickable { UiSound.click(); c.setPriority(p) }
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                            ) {
                                Text(p.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) InkDark else Color.White)
                            }
                        }
                    }
                }
            }
            if (s.kind != StructureKind.KEEP && s.mine) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val up = s.upgradeCost
                    if (up != null) {
                        val hud = c.hud
                        val ok = hud.gold >= up.gold && hud.wood >= up.wood && hud.stone >= up.stone
                        ActionButton("LEVEL ${s.level + 1}", up, ok, Color(0xFF39935A), SuccessDark, Modifier.weight(1f)) { c.upgradeSelected() }
                    }
                    ActionButton("SELL", s.refund, true, Color(0xFFA6342D), DangerDark, Modifier.weight(1f)) { c.sellSelected() }
                }
            }
        }
    }
}

@Composable
private fun SpecializationDialog(c: GameController, s: SelectedInfo) {
    val cost = s.specCost
    val hud = c.hud
    val affordable = hud.gold >= cost.gold && hud.wood >= cost.wood && hud.stone >= cost.stone
    GameDialog("Specialize ${s.name}", width = 460, onClose = { hud.overlay = Overlay.NONE }) {
        Text("Choose one permanent doctrine for this ${s.name}.", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(4.dp))
        CostRow(cost, affordable, fontSize = 13)
        for (choice in TowerSpecialization.entries) {
            val spec = Content.specProfile(s.defId, choice)
            val accent = when (choice) {
                TowerSpecialization.POWER -> Color(0xFFFF8270)
                TowerSpecialization.REACH -> Color(0xFF7AD9F5)
                TowerSpecialization.RAPID -> Color(0xFF7BE092)
            }
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (affordable) PanelCardBg else PanelCardBg.copy(alpha = 0.5f))
                    .border(1.dp, if (affordable) accent.copy(alpha = 0.65f) else PanelBorderSoft, RoundedCornerShape(11.dp))
                    .clickable(enabled = affordable) { UiSound.click(); c.specializeSelected(choice) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VectorIcon(GameIcon.CROWN, color = if (affordable) accent else TextDim, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(spec.name, color = if (affordable) GoldLight else TextDim, fontFamily = GameFont, fontSize = 16.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(spec.benefit, color = if (affordable) Color.White else TextDim, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    cost: Cost,
    enabled: Boolean,
    topColor: Color,
    ledgeColor: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (enabled) ledgeColor else Color(0xFF17151C))
            .padding(bottom = 2.5.dp)
            .clip(shape)
            .background(if (enabled) topColor else topColor.copy(alpha = 0.32f))
            .border(1.dp, if (enabled) Color(0x55FFFFFF) else Color(0x22FFFFFF), shape)
            .clickable(enabled = enabled) { UiSound.click(); onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = if (enabled) Color.White else TextDim, fontFamily = GameFont, fontSize = 12.sp)
        CostRow(cost, enabled)
    }
}
