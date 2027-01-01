package com.marian1x.agesofsiege.ui

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Armor
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EvolutionContent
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
import com.marian1x.agesofsiege.game.towerTrait
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun GameScreen(c: GameController) {
    val hud = c.hud
    BackHandler(enabled = hud.screen != Screen.MENU || hud.overlay != Overlay.NONE) {
        when {
            hud.curtain != null -> Unit // the scene is changing
            hud.overlay == Overlay.ARMORY -> c.closeArmory()
            hud.overlay == Overlay.CARDS -> c.collectCards()
            hud.overlay == Overlay.LOADOUT -> c.closeLoadout()
            hud.overlay == Overlay.RESULTS -> c.leaveBattle()
            hud.overlay == Overlay.LEADERBOARD -> hud.overlay = if (c.battle?.finished == true) Overlay.RESULTS else Overlay.NONE
            hud.overlay == Overlay.SETTINGS || hud.overlay == Overlay.NEW_GAME || hud.overlay == Overlay.CONFIRM_RESTART ->
                hud.overlay = if (hud.screen == Screen.MENU || hud.screen == Screen.CAMPAIGN) Overlay.NONE else Overlay.PAUSE
            hud.overlay == Overlay.MULTIPLAYER -> {
                c.cancelMatch()
                hud.overlay = Overlay.NONE
            }
            hud.overlay == Overlay.CITY_GATE -> c.leaveCity()
            hud.overlay != Overlay.NONE -> hud.overlay = Overlay.NONE
            hud.screen == Screen.WORLD -> c.openBase()
            hud.screen == Screen.CAMPAIGN -> c.toMainMenu()
            else -> hud.overlay = Overlay.PAUSE
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { c.r3d.surfaceView }, modifier = Modifier.fillMaxSize())
        val show = c.launch
        if (show != null) ArkLaunchScreen(c, show) else Scenes(c)
        SceneCurtain(c)
    }
}

/** The screen of the moment with its dialogs and messages. */
@Composable
private fun Scenes(c: GameController) {
    val hud = c.hud
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = hud.screen,
            transitionSpec = {
                val inward = initialState == Screen.MENU
                (fadeIn(tween(260, delayMillis = 60)) + scaleIn(tween(320), initialScale = if (inward) 0.96f else 1.04f)) togetherWith
                    (fadeOut(tween(180)) + scaleOut(tween(220), targetScale = if (inward) 1.06f else 0.96f))
            },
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
                Screen.WORLD -> if (c.city != null) OnlineMapScreen(c) else WorldMapScreen(c)
                Screen.MENU -> MainMenu(c)
                Screen.CAMPAIGN -> CampaignMapScreen(c)
            }
        }
        DialogHost(hud.overlay.takeIf { it != Overlay.NONE }) { overlay ->
            when (overlay) {
                Overlay.PAUSE -> c.city?.let { CityMenu(c, it) } ?: PauseMenu(c)
                Overlay.SETTINGS -> SettingsPanel(c)
                Overlay.NEW_GAME -> NewGamePanel(c)
                Overlay.CONFIRM_RESTART -> ConfirmRestart(c)
                Overlay.ARMY -> ArmyPanel(c)
                Overlay.MULTIPLAYER -> MultiplayerPanel(c)
                Overlay.SPECIALIZATION -> held(hud.selected)?.let { SpecializationDialog(c, it) }
                Overlay.BRIEFING -> held(hud.briefing)?.let { BriefingDialog(c, it) }
                Overlay.RESULTS -> held(hud.summary)?.let { ResultsDialog(c, it) }
                Overlay.PERKS -> PerksDialog(c)
                Overlay.QUESTS -> QuestsDialog(c)
                Overlay.DAILY -> DailyDialog(c)
                Overlay.LEADERBOARD -> LeaderboardDialog(c)
                Overlay.BESTIARY -> BestiaryDialog(hud.bestiaryEnemyId ?: "raider") { hud.overlay = Overlay.NONE }
                Overlay.EVOLUTION -> EvolutionDialog(c)
                Overlay.ARMORY -> ArmoryDialog(c)
                Overlay.CARDS -> CardReveal(c)
                Overlay.LOADOUT -> LoadoutDialog(c)
                Overlay.CITY_GATE -> CityGateDialog(c)
                Overlay.CITY_KEEP -> CityKeepDialog(c)
                Overlay.CITY_SIEGES -> CitySiegesDialog(c)
                Overlay.CITY_TREASURY -> TreasuryDialog(c)
                Overlay.CITY_MARKET -> MarketDialog(c)
                Overlay.CITY_SEASON -> SeasonDialog(c)
                Overlay.CITY_CHAT -> ChatDialog(c)
                Overlay.CITY_ALLIANCE -> AllianceDialog(c)
                Overlay.NONE -> Unit
            }
        }
        val choosing = hud.screen == Screen.GAME && hud.overlay == Overlay.NONE && hud.spoilsOffer.isNotEmpty() && c.battle?.finished == false && !hud.intro
        DialogHost(Unit.takeIf { choosing }) { if (hud.spoilsOffer.isNotEmpty()) SpoilsDialog(c) }
        val play = c.city?.takeIf { hud.screen == Screen.GAME && hud.curtain == null }
        if (play != null) CitySettling(play)
        val calm = play != null && hud.overlay == Overlay.NONE && play.calm && play.report == null
        DialogHost(play?.forged) { c.city?.let { city -> ForgedDialog(city, it) } }
        DialogHost(play?.report?.takeIf { hud.overlay == Overlay.NONE }) { c.city?.let { city -> CityReportDialog(city, it) } }
        DialogHost(Unit.takeIf { play?.watchOver == true && hud.overlay == Overlay.NONE }) { c.city?.let { city -> WatchResultDialog(c, city) } }
        DialogHost(play?.siegeReport?.takeIf { calm }) { c.city?.let { city -> SiegeReportDialog(city, it) } }
        DialogHost(play?.spoils?.takeIf { calm && play.siegeReport == null }) { c.city?.let { city -> SpoilsOfBeastDialog(city, it) } }
        DialogHost(Unit.takeIf { calm && play?.siegeReport == null && play?.spoils == null && play?.assaults?.isNotEmpty() == true }) {
            c.city?.takeIf { it.assaults.isNotEmpty() }?.let { AssaultsDialog(c, it) }
        }
        DialogHost(c.letters.firstOrNull()?.takeIf { c.canReadLetters && hud.curtain == null }) { letter -> LetterDialog(letter) { c.letterRead(letter) } }
        DialogHost(c.city?.talk?.complaint) { what -> c.city?.let { ReportDialog(it.talk, what) } }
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
            for (t in c.hud.toasts) key(t.id) {
                val shown = remember { MutableTransitionState(false).apply { targetState = true } }
                LaunchedEffect(t.id) {
                    // A whole sentence needs more time than a word.
                    delay((2200L + t.text.length * 50L).coerceIn(3000L, 6000L))
                    shown.targetState = false
                    delay(260)
                    c.dismissToast(t)
                }
                AnimatedVisibility(
                    shown,
                    enter = fadeIn(tween(160)) + slideInVertically(spring(dampingRatio = 0.7f, stiffness = 600f)) { -it } + scaleIn(tween(160), initialScale = 0.85f),
                    exit = fadeOut(tween(200)) + shrinkVertically(tween(240)) + scaleOut(tween(200), targetScale = 0.9f),
                ) {
                    Panel(accent = Color(t.color).copy(alpha = 0.7f), cornerRadius = 10.dp) {
                        GameText(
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
}

// ------------------------------------------------------------------ overlay (texts; bars and badges are drawn by BattleMarkers)

@Composable
private fun WorldOverlay(c: GameController) {
    val context = LocalContext.current
    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = ResourcesCompat.getFont(context, R.font.lilita_one)
            textAlign = Paint.Align.CENTER
            strokeJoin = Paint.Join.ROUND
        }
    }
    val pos = remember { FloatArray(2) }
    val markerPath = remember { Path() }
    val density = LocalDensity.current.density
    DisposableEffect(c, density) {
        val markers = BattleMarkers(c, density)
        c.r3d.drawMarkers = markers::draw
        onDispose { c.r3d.drawMarkers = null }
    }
    Canvas(Modifier.fillMaxSize()) {
        val tick = c.frame.intValue // redraw every frame
        val r = c.r3d
        val g = c.game
        // The gates of a city under siege carry letters.
        val siege = c.city?.takeIf { it.siege != null && it.watch == null }
        if (siege != null && g.phase == Phase.PREP && !c.hud.intro) {
            val pulse = 0.75f + 0.25f * sin(tick * 0.1f)
            val margin = 38.dp.toPx()
            for (gi in g.gates.indices) {
                val (gx, gy) = g.gates[gi]
                if (!r.worldToPicture(gx + 0.5f, 1.0f, gy + 0.5f, pos)) continue
                val cx = pos[0].coerceIn(margin, size.width - margin)
                val cy = pos[1].coerceIn(margin, size.height - margin)
                val chosen = siege.gate == gi
                val radius = 13.dp.toPx() * (if (chosen) 1.05f + 0.2f * pulse else 0.9f)
                drawCircle(if (chosen) Face.Green.bottom else Color(0xDD2A2F5C), radius, Offset(cx, cy))
                drawCircle(GoldLight.copy(alpha = 0.9f), radius, Offset(cx, cy), style = Stroke(2.dp.toPx()))
                if (cx != pos[0] || cy != pos[1]) {
                    val ang = atan2(pos[1] - cy, pos[0] - cx)
                    val tri = markerPath.apply {
                        rewind()
                        moveTo(cx + cos(ang) * (radius + 8.dp.toPx()), cy + sin(ang) * (radius + 8.dp.toPx()))
                        lineTo(cx + cos(ang + 0.55f) * radius, cy + sin(ang + 0.55f) * radius)
                        lineTo(cx + cos(ang - 0.55f) * radius, cy + sin(ang - 0.55f) * radius)
                        close()
                    }
                    drawPath(tri, GoldLight)
                }
                textPaint.textSize = radius * 1.25f
                textPaint.style = Paint.Style.FILL
                textPaint.color = 0xFFFFF3C4.toInt()
                textPaint.alpha = 255
                drawContext.canvas.nativeCanvas.drawText(gateName(gi), cx, cy + radius * 0.44f, textPaint)
            }
        }
        drawCityJobs(c, pos, textPaint)
        for (t in c.floatingTexts) {
            if (!r.worldToPicture(t.x, t.y, t.z, pos)) continue
            val a = (t.life / t.maxLife).coerceIn(0f, 1f)
            // Numbers pop in large, then settle while they rise and fade.
            val pop = 1f + 0.55f * ((a - 0.78f) / 0.22f).coerceIn(0f, 1f)
            val alpha = (255 * minOf(1f, a * 2f)).toInt()
            val canvas = drawContext.canvas.nativeCanvas
            textPaint.textSize = (if (t.big) 23.sp else 15.sp).toPx() * pop
            textPaint.style = Paint.Style.STROKE
            textPaint.strokeWidth = textPaint.textSize * 0.24f
            textPaint.color = INK_ARGB
            textPaint.alpha = alpha
            canvas.drawText(t.text, pos[0], pos[1] + textPaint.textSize * 0.05f, textPaint)
            textPaint.style = Paint.Style.FILL
            textPaint.color = t.color
            textPaint.alpha = alpha
            canvas.drawText(t.text, pos[0], pos[1], textPaint)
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

private const val INK_ARGB = 0xFF14142E.toInt()

// ------------------------------------------------------------------ HUD

@Composable
private fun Hud(c: GameController) {
    val hud = c.hud
    // The wave banner stands in the middle, but makes room for the resources when their numbers grow long.
    var hudWidth by remember { mutableIntStateOf(0) }
    var chipsWidth by remember { mutableIntStateOf(0) }
    var bannerWidth by remember { mutableIntStateOf(0) }
    // The build cards are folded away in a calm city and open in a battle.
    var dock by remember(hud.inBattle) { mutableStateOf(hud.inBattle) }
    val dockOpen = dock || hud.tutorialStep == TutorialStep.SELECT_ARCHER
    val maySay = c.city?.watch == null && hud.siege == null && c.city?.raid == null
    BackHandler(enabled = dock && !hud.inBattle && hud.overlay == Overlay.NONE) {
        if (hud.mode is InputMode.Build) c.selectBuild(null) else dock = false
    }
    Box(Modifier.fillMaxSize().stillPadding().padding(6.dp).onSizeChanged { hudWidth = it.width }) {
        if (hud.intro) {
            Panel(Modifier.align(Alignment.Center), accent = Gold, cornerRadius = 16.dp) {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GameText(
                        hud.battleName.uppercase(),
                        color = GoldLight,
                        fontFamily = GameFont,
                        fontSize = 26.sp,
                        style = TextStyle(shadow = TitleShadow),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    GameText("Tap anywhere to begin", color = TextDim, fontSize = 12.sp)
                }
            }
            return@Box
        }
        // Top-left resources.
        Column(Modifier.align(Alignment.TopStart)) {
            if (hud.siege == null) Row(Modifier.onSizeChanged { chipsWidth = it.width }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ResourceChip(ResourceKind.GOLD, hud.gold, pulse = hud.goldPulse)
                if (!hud.goldOnly) {
                    ResourceChip(ResourceKind.WOOD, hud.wood)
                    ResourceChip(ResourceKind.STONE, hud.stone)
                }
            }
            MatchBadge(c, Modifier.padding(top = 4.dp))
            RacePanel(c, Modifier.padding(top = 4.dp))
            TeamPanel(c, Modifier.padding(top = 4.dp))
            CityStatus(c, Modifier.padding(top = 4.dp))
        }
        // Top-center compact wave banner + boss bar + FTUE tutorial prompt + wave start notice.
        Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            val siege = hud.siege
            if (c.city?.calm == true) CityBanner(c, Modifier.padding(start = 110.dp)) else if (siege != null) SiegeBanner(c, siege) else WaveBanner(
                c,
                Modifier.onSizeChanged { bannerWidth = it.width }
                    .offset { IntOffset((chipsWidth + 6.dp.roundToPx() - (hudWidth - bannerWidth) / 2).coerceAtLeast(0), 0) },
            )
            if (hud.spoils.isNotEmpty()) SpoilsStrip(hud.spoils, Modifier.padding(top = 3.dp).widthIn(max = 330.dp))
            BossBar(c, Modifier.padding(top = 4.dp))
            hud.tutorialStep?.let { step ->
                TutorialBanner(step, onSkip = c::skipTutorial, modifier = Modifier.padding(top = 4.dp))
            }
            AnimatedVisibility(
                visible = hud.waveNotice != null,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)) + slideInVertically { -it / 3 },
                exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.95f, animationSpec = tween(200)) + slideOutVertically { -it / 4 },
            ) {
                hud.waveNotice?.let { notice ->
                    WaveNoticeBanner(notice, onDismiss = { c.dismissWaveNotice(notice.id) }, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        CalloutBanner(c, Modifier.align(Alignment.Center).padding(bottom = 170.dp))
        // Top-right compact controls.
        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CameraControls(c)
                if (!c.inMatch && c.city?.calm != true && c.city?.watch == null) {
                    RoundButton(
                        icon = if (hud.paused) GameIcon.PLAY else GameIcon.PAUSE,
                        highlight = hud.paused,
                        onClick = c::togglePause,
                        actionLabel = if (hud.paused) "Resume" else "Pause",
                        size = 36.dp,
                    )
                    RoundButton("${hud.speed}×", onClick = c::toggleSpeed, highlight = hud.speed > 1, actionLabel = "Toggle speed", size = 36.dp)
                }
                if (c.city?.calm == true) ChatButton(c, 36.dp)
                RoundButton(icon = GameIcon.MENU, onClick = { hud.overlay = Overlay.PAUSE }, actionLabel = "Menu", size = 36.dp)
            }
            if (updateWaiting) {
                Spacer(Modifier.height(4.dp))
                NavButton("UPDATE", highlight = true) { hud.overlay = Overlay.SETTINGS }
            }
        }
        // Bottom-left compact build dock / placement bar (hides BuildBar while confirming a tile so the map stays unobstructed).
        Column(Modifier.align(Alignment.BottomStart), horizontalAlignment = Alignment.Start) {
            val mode = hud.mode
            val preview = hud.buildPreview
            if (preview != null && mode is InputMode.Build) {
                val statLine = buildStatSummary(preview.defId)
                Panel(
                    accent = if (preview.valid) Success else Danger,
                    cornerRadius = 10.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column {
                            GameText(
                                if (preview.valid) "${nameOf(preview.defId)} · tap again or BUILD" else (preview.reason ?: "Can't build here"),
                                color = if (preview.valid) GoldLight else Danger,
                                fontFamily = GameFont,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                            if (statLine != null) {
                                GameText(statLine, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        if (preview.valid) {
                            Box(
                                Modifier
                                    .raised(Face.Green, 9.dp, 3.dp)
                                    .clickable { UiSound.click(); c.confirmBuildPreview() }
                                    .padding(start = 13.dp, end = 13.dp, top = 5.dp, bottom = 8.dp),
                            ) {
                                GameText("BUILD", fontFamily = GameFont, fontSize = 14.sp)
                            }
                        }
                        Box(
                            Modifier
                                .size(32.dp)
                                .raised(Face.Red, 9.dp, 3.dp)
                                .clickable { UiSound.click(); c.cancelBuildPreview() },
                            contentAlignment = Alignment.Center,
                        ) {
                            VectorIcon(GameIcon.CLOSE, size = 15.dp, modifier = Modifier.padding(bottom = 3.dp))
                        }
                    }
                }
            } else {
                if (mode is InputMode.Build && !hud.inBattle) PlacingCard(c, mode.defId)
                else if (mode !is InputMode.Normal) {
                    val statLine = (mode as? InputMode.Build)?.let { buildStatSummary(it.defId) }
                    val text = when (mode) {
                        is InputMode.Build -> if (mode.defId == "wall") "Tap tiles for Wall" else "Tap tile: ${nameOf(mode.defId)}" + (statLine?.let { " · $it" } ?: "")
                        is InputMode.Cast -> "Tap map: ${mode.ability.description}"
                        is InputMode.Post -> "Tap the road where the ${Content.unit(mode.unitId).name} squad should stand guard"
                        InputMode.Smoke -> "Tap the towers that should be blinded by smoke"
                        InputMode.Normal -> ""
                    }
                    Panel(Modifier.padding(bottom = 4.dp), accent = Gold.copy(alpha = 0.7f), cornerRadius = 8.dp) {
                        Row(Modifier.padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            GameText(text, color = GoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Spacer(Modifier.width(8.dp))
                            GameText(
                                "✕",
                                color = Danger,
                                fontFamily = GameFont,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable { c.selectBuild(null); hud.mode = InputMode.Normal }.padding(horizontal = 3.dp),
                            )
                        }
                    }
                }
                val siege = hud.siege
                if (c.city?.watch != null) MenuButton("LEAVE", icon = GameIcon.BACK, onClick = c::leaveWatch) else if (siege != null) SiegeBar(c, siege)
                else if (maySay && (hud.inBattle || mode !is InputMode.Build)) {
                    if (dockOpen) BuildBar(c, Modifier) { dock = false }
                    else TileButton(GameIcon.HAMMER, "BUILD", Face.Gold, size = 56.dp) { dock = true }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            if (!hud.inBattle && !dockOpen && hud.mode is InputMode.Normal && hud.selected == null && hud.squadSel == null) PlaceTiles(c)
            AbilityBar(c)
        }
        AnimatedVisibility(
            visible = hud.selected != null || hud.squadSel != null,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            val squad = hud.troops.firstOrNull { it.unitId == hud.squadSel }
            val picked = hud.selected
            if (picked != null) SelectionPanel(c, picked) else if (squad != null) SquadPanel(c, squad)
        }
    }
}

/** Where a ruler can go from the base: one row of pictures at the foot of the screen. */
@Composable
private fun PlaceTiles(c: GameController) {
    val hud = c.hud
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        val play = c.city
        if (play == null) {
            val evoReady = c.campaign.canAdvanceEra().first || c.campaign.canBuildArkStage().first
            TileButton(
                GameIcon.CASTLE, if (hud.era == Era.CYBERPUNK) "ARK ${hud.arkStage}/5" else "KEEP ${c.campaign.evolution.keepLevel}",
                if (evoReady) Face.Gold else Face.Panel,
            ) { c.openKeep() }
            TileButton(GameIcon.SHIELD, "${hud.armyTotal}/${hud.armyCap}") { hud.overlay = Overlay.ARMY }
            TileButton(GameIcon.COMPASS, "REALM", Face.Blue, badge = hud.expeditionCount.takeIf { it > 0 }?.toString()) { c.openRealm() }
            return@Row
        }
        val now = play.city ?: return@Row
        if (!play.calm) return@Row
        val ready = now.work == null && com.marian1x.agesofsiege.core.SeasonRules.next(now)?.let { com.marian1x.agesofsiege.core.SeasonRules.refusal(now, it) == null } == true
        TileButton(GameIcon.STAR, if (now.era == Era.CYBERPUNK) "ARK ${now.ark}/5" else "AGE", if (ready) Face.Gold else Face.Panel) { c.openSeason() }
        TileButton(GameIcon.CASTLE, "KEEP ${now.keepLevel}") { c.openKeep() }
        TileButton(GameIcon.SHIELD, "${hud.armyTotal}/${hud.armyCap}") { hud.overlay = Overlay.ARMY }
        TileButton(GameIcon.GEM, "JEWELS") { c.openTreasury() }
        if (now.rules.market) TileButton(GameIcon.CROWN, "MARKET", badge = play.offers.takeIf { it > 0 }?.toString()) { c.openMarket() }
        if (now.rules.allianceSize > 0) TileButton(GameIcon.USERS, play.talk.tag.ifEmpty { "ALLIES" }, badge = play.talk.calls.takeIf { it > 0 }?.toString()) { c.openAlliance() }
        if (now.rules.sieges) TileButton(GameIcon.SWORDS, "ATTACK") { c.openSieges() }
        TileButton(GameIcon.COMPASS, "MAP", Face.Blue, size = 54.dp, badge = play.incoming.size.takeIf { it > 0 }?.toString()) { c.openRealm() }
    }
}

/** What is about to be built, while the cards make room for the city. */
@Composable
private fun PlacingCard(c: GameController, defId: String) {
    val era = c.hud.era
    Row(
        Modifier.tray(Color(0xF0262A63), 13.dp, rim = Gold.copy(alpha = 0.7f)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.size(46.dp).tray(Color(0xFF58B7F2), 9.dp, rim = Color(0xFFA5E2FF)), contentAlignment = Alignment.Center) { BuildIcon(defId, era, Modifier.size(44.dp)) }
        Column {
            GameText(nameOf(defId, era), fontFamily = GameFont, fontSize = 14.sp, color = GoldLight, maxLines = 1)
            buildStatSummary(defId)?.let { GameText(it, color = Color.White, fontSize = 10.sp, maxLines = 1) }
            GameText(if (defId == "wall") "Tap the tiles for the wall" else "Tap the ground where it should stand", color = TextDim, fontSize = 11.sp, maxLines = 1)
        }
        RoundButton(icon = GameIcon.CLOSE, onClick = { c.selectBuild(null); c.hud.mode = InputMode.Normal }, actionLabel = "Cancel", size = 32.dp, face = Face.Red)
    }
}

private fun nameOf(defId: String, era: Era = Era.MEDIEVAL) =
    if (era == Era.MEDIEVAL) {
        if (Content.isTower(defId)) Content.tower(defId).name else Content.building(defId).name
    } else EvolutionContent.structureName(era, defId)

private fun buildStatSummary(defId: String): String? {
    if (!Content.isTower(defId)) return null
    val d = Content.tower(defId)
    if (d.id == "wall") return "Blocks & redirects ground paths"
    if (d.isSupport) return "+${(d.auraDamage * 100).toInt()}% DMG · +${(d.auraRate * 100).toInt()}% SPD · RNG ${"%.1f".format(d.range)}"
    val trait = towerTrait(d)?.let { " · $it" }.orEmpty()
    return "DMG ${d.damage.toInt()} · RNG ${"%.1f".format(d.range)} · ${"%.1f".format(d.fireRate)}/s$trait"
}

@Composable
private fun WaveNoticeBanner(notice: WaveBannerNotice, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(notice.id) {
        delay(if (notice.isBoss) 2200L else 1700L)
        onDismiss()
    }
    val accent = if (notice.isBoss) Danger else GoldLight
    Panel(modifier, accent = accent, cornerRadius = 11.dp) {
        Column(
            Modifier
                .widthIn(min = 180.dp, max = 300.dp)
                .background(
                    Brush.horizontalGradient(
                        if (notice.isBoss) listOf(Color(0x667A1A14), Color(0xAA4D100C), Color(0x667A1A14))
                        else listOf(Color(0x44423214), Color(0x66543D16), Color(0x44423214))
                    )
                )
                .padding(horizontal = 16.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(if (notice.isBoss) GameIcon.SKULL else GameIcon.SWORDS, color = accent, size = 14.dp)
                Spacer(Modifier.width(6.dp))
                GameText(
                    notice.title,
                    color = accent,
                    fontFamily = GameFont,
                    fontSize = 16.sp,
                    style = TextStyle(shadow = TitleShadow),
                )
                Spacer(Modifier.width(6.dp))
                VectorIcon(if (notice.isBoss) GameIcon.SKULL else GameIcon.SWORDS, color = accent, size = 14.dp)
            }
            GameText(
                notice.subtitle,
                color = if (notice.isBoss) Color(0xFFFFD0C8) else TextDim,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

enum class ResourceKind { GOLD, WOOD, STONE }

/** 9999, then 12.3k: the stores of the late ages must not push the raid off the screen. */
internal fun shortNumber(n: Int): String = if (n < 10_000) "$n" else if (n < 100_000) "${n / 1000}.${n % 1000 / 100}k" else "${n / 1000}k"

@Composable
private fun ResourceChip(kind: ResourceKind, amount: Int, pulse: Int = 0) {
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        bounce.snapTo(1.38f)
        bounce.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f))
    }
    Box(contentAlignment = Alignment.CenterStart) {
        Box(Modifier.padding(start = 13.dp).tray(PanelCardBg, 11.dp, rim = PanelBorderSoft).padding(start = 20.dp, end = 11.dp, top = 5.dp, bottom = 5.dp)) {
            GameText(shortNumber(amount), color = if (kind == ResourceKind.GOLD) GoldLight else Color.White, fontFamily = GameFont, fontSize = 17.sp)
        }
        ResourceIcon(kind, Modifier.size(30.dp).scale(bounce.value))
    }
}

@Composable
fun ResourceIcon(kind: ResourceKind, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val line = s * 0.075f
        when (kind) {
            ResourceKind.GOLD -> {
                val c = Offset(s / 2f, s / 2f)
                drawCircle(Ink, s * 0.5f, c)
                drawCircle(Color(0xFFD9820F), s * 0.5f - line, c)
                drawCircle(Color(0xFFFFC22E), s * 0.5f - line, c - Offset(0f, line * 0.45f))
                drawCircle(Color(0xFFF09A18), s * 0.29f, c)
                drawCircle(Color(0xFFFFE27A), s * 0.26f, c + Offset(0f, line * 0.35f))
                // A little crown, stamped into the coin.
                val crown = Path().apply {
                    moveTo(s * 0.35f, s * 0.62f); lineTo(s * 0.33f, s * 0.42f); lineTo(s * 0.43f, s * 0.51f); lineTo(s * 0.5f, s * 0.37f)
                    lineTo(s * 0.57f, s * 0.51f); lineTo(s * 0.67f, s * 0.42f); lineTo(s * 0.65f, s * 0.62f); close()
                }
                drawPath(crown, Color(0xFFD9820F))
                drawArc(Color(0xAAFFFFFF), 200f, 60f, false, Offset(line * 1.9f, line * 1.7f), Size(s - line * 3.8f, s - line * 3.8f), style = Stroke(line * 0.8f, cap = StrokeCap.Round))
            }
            ResourceKind.WOOD -> {
                for ((dy, tone) in listOf(0.14f to Color(0xFFB87840), 0.46f to Color(0xFFA5662F))) {
                    drawRoundRect(Ink, Offset(0f, s * dy), Size(s, s * 0.42f), CornerRadius(s * 0.2f))
                    drawRoundRect(tone, Offset(line, s * dy + line), Size(s - 2 * line, s * 0.42f - 2 * line), CornerRadius(s * 0.13f))
                    drawLine(Color(0x55FFFFFF), Offset(s * 0.2f, s * dy + line * 1.9f), Offset(s * 0.58f, s * dy + line * 1.9f), line * 0.8f, StrokeCap.Round)
                    drawCircle(Color(0xFFF1CD92), s * 0.13f, Offset(s * 0.8f, s * (dy + 0.21f)))
                    drawCircle(Color(0xFFB87840), s * 0.05f, Offset(s * 0.8f, s * (dy + 0.21f)))
                }
            }
            ResourceKind.STONE -> {
                val p = Path().apply {
                    moveTo(s * 0.08f, s * 0.8f); lineTo(s * 0.2f, s * 0.34f); lineTo(s * 0.55f, s * 0.13f)
                    lineTo(s * 0.88f, s * 0.4f); lineTo(s * 0.92f, s * 0.84f); close()
                }
                drawPath(p, Color(0xFF8E98B0))
                val top = Path().apply {
                    moveTo(s * 0.2f, s * 0.34f); lineTo(s * 0.55f, s * 0.13f); lineTo(s * 0.88f, s * 0.4f); lineTo(s * 0.52f, s * 0.5f); close()
                }
                drawPath(top, Color(0xFFD3DAE8))
                drawPath(p, Ink, style = Stroke(line, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun WaveBanner(c: GameController, modifier: Modifier) {
    val hud = c.hud
    Panel(modifier, accent = Gold.copy(alpha = 0.7f), cornerRadius = 11.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SWORDS, color = GoldLight, size = 18.dp)
                Spacer(Modifier.width(5.dp))
                GameText(
                    if (hud.totalWaves > 0) "W${hud.wave}/${hud.totalWaves}" else "W${hud.wave}",
                    fontFamily = GameFont,
                    fontSize = 17.sp,
                )
                Spacer(Modifier.width(7.dp))
                if (hud.phase == Phase.PREP) {
                    GameText("${hud.countdown}s", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(5.dp))
                    val pulseCall = hud.tutorialStep == TutorialStep.CALL_WAVE
                    val callScale = if (pulseCall) {
                        val inf = rememberInfiniteTransition(label = "callPulse")
                        inf.animateFloat(
                            0.96f, 1.07f,
                            infiniteRepeatable(tween(620, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                            label = "callScale",
                        ).value
                    } else 1f
                    Box(
                        Modifier
                            .scale(callScale)
                            .raised(Face.Green, 9.dp, 2.5.dp)
                            .clickable { UiSound.click(); c.callWave() }
                            .padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 6.dp),
                    ) {
                        GameText("CALL +${hud.countdown}", fontFamily = GameFont, fontSize = 12.sp)
                    }
                } else {
                    GameText("${hud.enemiesLeft} left", color = Color(0xFFFF9B7A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.width(1.dp).height(14.dp).background(PanelBorderSoft))
                Spacer(Modifier.width(8.dp))
                // Compact inline Keep HP bar + Star tracker.
                VectorIcon(GameIcon.SHIELD, color = Color(0xFF7ED8FF), size = 17.dp)
                Spacer(Modifier.width(4.dp))
                val f = (hud.keepHp / hud.keepMax.toFloat()).coerceIn(0f, 1f)
                GameBar(f, if (f > 0.45f) Face.Blue else Face.Red, Modifier.width(78.dp), height = 13.dp)
                Spacer(Modifier.width(5.dp))
                GameText("${hud.keepHp}", color = Color.White, fontFamily = GameFont, fontSize = 15.sp)
                if (hud.inBattle) {
                    Spacer(Modifier.width(6.dp))
                    StarTracker(c)
                }
            }
            if (hud.phase == Phase.PREP && hud.preview.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Row(
                    Modifier.widthIn(max = 330.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                                .tray(PanelCardBg, 6.dp, rim = if (e.boss) Danger.copy(alpha = 0.7f) else PanelBorderSoft)
                                .clickable { UiSound.click(); c.openBestiary(id) }
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(5.dp).clip(RoundedCornerShape(2.5.dp)).background(dotColor))
                            Spacer(Modifier.width(3.dp))
                            GameText(
                                "${e.name} ×$n",
                                color = if (e.boss) Color(0xFFFF9A8A) else Color.White,
                                fontSize = 9.sp,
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
                GameText("${step.index}/5", color = InkDark, fontFamily = GameFont, fontSize = 11.sp)
            }
            Column(Modifier.weight(1f)) {
                GameText(step.title, color = GoldLight, fontFamily = GameFont, fontSize = 13.sp)
                GameText(step.hint, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp)
            }
            GameText(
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
    c.frame.intValue // two fingers turn the view too
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (c.cameraRotated) RoundButton("N", onClick = c::resetCameraRotation, highlight = true, actionLabel = "Reset view to north", size = 36.dp)
        RoundButton(icon = GameIcon.ROTATE_RIGHT, onClick = { c.onRotate(clockwiseDegrees = 45f) }, actionLabel = "Rotate view", size = 36.dp)
    }
}

private val defenseCards = Content.towers.map { it.id }
private val townCards = listOf("barracks", "house", "lumber", "quarry")

@Composable
private fun BuildBar(c: GameController, modifier: Modifier, onFold: () -> Unit) {
    val hud = c.hud
    var town by remember { mutableStateOf(false) }
    if (hud.inBattle) town = false
    Row(
        modifier.padding(end = (56 * hud.abilities.size + 14).dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!hud.inBattle) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            BuildCategory("Defense", !town) {
                if (town && hud.mode is InputMode.Build) c.selectBuild(null)
                town = false
            }
            BuildCategory("Town", town) {
                if (!town && hud.mode is InputMode.Build) c.selectBuild(null)
                town = true
            }
            Box(Modifier.width(64.dp).raised(Face.Blue, 10.dp, 3.dp).clickable { UiSound.click(); onFold() }.padding(top = 4.dp, bottom = 7.dp), contentAlignment = Alignment.Center) {
                VectorIcon(GameIcon.FOLD, size = 16.dp)
            }
        } else RoundButton(icon = GameIcon.FOLD, onClick = onFold, actionLabel = "Fold the cards away", size = 32.dp)
        val cards = if (town) townCards else if (hud.inBattle) hud.towers else hud.towers.ifEmpty { defenseCards }
        val squads = if (town) emptyList() else hud.troops
        val count = cards.size + squads.size
        if (hud.towerLimit > 0) {
            val full = hud.towerCount >= hud.towerLimit
            Column(
                Modifier.raised(if (full) Face.Gold else Face.Purple, 12.dp, 3.5.dp).padding(start = 8.dp, end = 8.dp, top = 5.dp, bottom = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GameText("TOWERS", fontFamily = GameFont, fontSize = 10.sp)
                GameText("${hud.towerCount}/${hud.towerLimit}", fontFamily = GameFont, fontSize = 18.sp)
            }
        }
        key(town) {
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            // Slightly narrower cards when that shows all of them without scrolling.
            val fit = (maxWidth - 2.dp - 4.dp * (count - 1)) / count.coerceAtLeast(1)
            val widest = if (hud.inBattle) 66.dp else 86.dp
            val cardWidth = if (fit >= (if (hud.inBattle) 52.dp else 64.dp)) minOf(fit, widest) else widest
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (id in cards) {
                    val raw = if (town) Content.building(id).cost else Content.tower(id).cost
                    val cost = if (hud.goldOnly) raw.toGold() else raw
                    val selected = (hud.mode as? InputMode.Build)?.defId == id
                    val affordable = hud.gold >= cost.gold && hud.wood >= cost.wood && hud.stone >= cost.stone
                    val tutorialPulse = id == "archer" && hud.tutorialStep == TutorialStep.SELECT_ARCHER
                    BuildCard(id, cost, selected, affordable, tutorialPulse, era = if (hud.inBattle) Era.MEDIEVAL else hud.era, width = cardWidth) { c.selectBuild(id) }
                }
                for (s in squads) SquadCard(c, s, cardWidth)
            }
            }
        }
    }
}

@Composable
private fun BuildCategory(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .width(64.dp)
            .raised(if (selected) Face.Gold else Face.Panel, 10.dp, 3.dp)
            .clickable { UiSound.click(); onClick() }
            .padding(top = 6.dp, bottom = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        GameText(label, fontFamily = GameFont, fontSize = 12.sp)
    }
}

/** Long names ("Storm Obelisk") still fit on the narrow cards of a full army. */
internal fun cardNameSize(width: Dp) = if (width < 76.dp) 9.sp else 10.5.sp

@Composable
private fun BuildCard(
    id: String,
    cost: Cost,
    selected: Boolean,
    affordable: Boolean,
    tutorialPulse: Boolean = false,
    era: Era = Era.MEDIEVAL,
    width: Dp = 86.dp,
    onClick: () -> Unit,
) {
    val pulseScale = if (tutorialPulse && !selected) {
        val inf = rememberInfiniteTransition(label = "cardPulse")
        inf.animateFloat(
            0.97f, 1.05f,
            infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "cardScale",
        ).value
    } else 1f
    val lines = if (era == Era.MEDIEVAL) 1 else 2
    val compact = width < 70.dp
    Column(
        Modifier
            .scale(pulseScale)
            .width(width)
            .raised(if (selected || tutorialPulse) Face.Gold else Face.Panel, 12.dp, 3.5.dp)
            .clickable { UiSound.click(); onClick() }
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // A sunlit window with the tower standing in it; greyed out while it is too expensive.
        Box(
            Modifier.fillMaxWidth().height(47.dp).tray(if (affordable) Color(0xFF58B7F2) else Color(0xFF555E86), 9.dp, rim = if (affordable) Color(0xFFA5E2FF) else PanelBorderSoft),
            contentAlignment = Alignment.Center,
        ) {
            BuildIcon(id, era, Modifier.size(45.dp).alpha(if (affordable) 1f else 0.6f))
        }
        Spacer(Modifier.height(2.dp))
        // In a battle the picture is enough; the name is in the hint once the card is chosen.
        if (!compact) GameText(
            nameOf(id, era),
            color = if (affordable || selected) Color.White else TextDim,
            fontSize = cardNameSize(width),
            lineHeight = 13.sp,
            fontFamily = GameFont,
            textAlign = TextAlign.Center,
            minLines = lines,
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
        )
        // All cards are equally tall, whether the price needs one line or two.
        Box(Modifier.heightIn(min = if (compact) 0.dp else 31.dp), contentAlignment = Alignment.Center) { CostRow(cost, affordable, fontSize = 12) }
    }
}

@Composable
internal fun CostRow(cost: Cost, affordable: Boolean, fontSize: Int = 10) {
    val color = if (affordable) Color.White else Color(0xFFFF8A7E)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (cost.gold > 0) CostAmount(ResourceKind.GOLD, cost.gold, color, fontSize)
        if (cost.wood > 0) CostAmount(ResourceKind.WOOD, cost.wood, color, fontSize)
        if (cost.stone > 0) CostAmount(ResourceKind.STONE, cost.stone, color, fontSize)
    }
}

@Composable
private fun CostAmount(kind: ResourceKind, amount: Int, color: Color, fontSize: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        ResourceIcon(kind, Modifier.size((fontSize + 1).dp))
        GameText(
            amount.toString(),
            color = color,
            fontFamily = GameFont,
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 2).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun BuildIcon(id: String, era: Era, modifier: Modifier) {
    Image(buildPainter(id, era), contentDescription = nameOf(id, era), modifier = modifier)
}

/** Orders to towers make no sense in the city of somebody else. */
private fun ownTowers(c: GameController) = c.city?.siege == null

/** What else stands where the finger was: a tap takes it instead. */
@Composable
private fun NearbyRow(c: GameController, ids: List<Int>, selected: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (id in ids) {
            val s = c.game.structures[id] ?: continue
            val on = id == selected
            Box(
                Modifier
                    .size(34.dp)
                    .tray(if (on) Gold.copy(alpha = 0.55f) else SteelBottom, 7.dp, rim = if (on) GoldLight else PanelBorderSoft)
                    .clickable { UiSound.click(); c.select(id) },
                contentAlignment = Alignment.Center,
            ) {
                if (s.kind == StructureKind.KEEP) VectorIcon(GameIcon.CASTLE, size = 20.dp)
                else BuildIcon(s.defId, if (c.hud.inBattle) Era.MEDIEVAL else c.game.era, Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun SelectionPanel(c: GameController, s: SelectedInfo) {
    Panel(Modifier.width(206.dp), accent = Gold.copy(alpha = 0.75f), cornerRadius = 13.dp) {
        Column(Modifier.padding(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(s.name, color = GoldLight, fontFamily = GameFont, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier
                        .size(30.dp)
                        .raised(Face.Red, 9.dp, 2.5.dp)
                        .clickable { c.deselect() },
                    contentAlignment = Alignment.Center,
                ) {
                    VectorIcon(GameIcon.CLOSE, size = 14.dp, modifier = Modifier.padding(bottom = 2.5.dp))
                }
            }
            val nearby = c.hud.nearbyStructures
            if (nearby.size > 1 && s.id in nearby) {
                Spacer(Modifier.height(4.dp))
                NearbyRow(c, nearby, s.id)
            }
            if (s.maxLevel > 1) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    GameText("LVL ${s.level}/${s.maxLevel}", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    for (i in 1..s.maxLevel) {
                        Box(
                            Modifier
                                .padding(end = 3.dp)
                                .size(6.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i <= s.level) Gold else Color(0x38FFFFFF)),
                        )
                    }
                }
            }
            s.ownerName?.let { owner ->
                GameText(
                    if (s.mine) "Built by you" else "Built by $owner",
                    color = Color(0xFF000000 or s.ownerColor.toLong()),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(4.dp))
            GameText(s.stats, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp)
            s.nextStats?.let { nextLine ->
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .tray(Color(0x3036B86A), 6.dp, rim = Success.copy(alpha = 0.45f))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    GameText(nextLine, color = Success, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 13.sp)
                }
            }
            if (s.kind == StructureKind.TOWER) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("Rank ${GameController.roman(s.rank)}", color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                    GameText("${s.kills} kills", color = TextDim, fontSize = 10.sp)
                }
                val next = s.nextRankXp
                val prev = Content.rankXp[(s.rank - 1).coerceIn(0, Content.rankXp.size - 1)]
                val f = if (next == null) 1f else (s.xp - prev).toFloat() / (next - prev)
                Spacer(Modifier.height(2.dp))
                GameBar(f, Face.Gold, Modifier.fillMaxWidth(), height = 10.dp)
                GameText(if (next == null) "Max veterancy" else "${s.xp}/$next XP", color = TextDim, fontSize = 9.sp)
                val specialization = s.specialization
                if (specialization != null) {
                    val spec = Content.specProfile(s.defId, specialization)
                    Spacer(Modifier.height(3.dp))
                    GameText("${spec.name} · ${spec.benefit}", color = GoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 13.sp)
                } else if (s.level >= Content.SPECIALIZATION_LEVEL && !s.support && s.mine && c.city?.calm != false) {
                    Spacer(Modifier.height(5.dp))
                    NavButton("SPECIALIZE", icon = GameIcon.CROWN, highlight = true) { c.hud.overlay = Overlay.SPECIALIZATION }
                }
                if (!s.support && s.mine && ownTowers(c)) {
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (p in TargetPriority.entries) {
                            val on = p == s.priority
                            Box(
                                Modifier
                                    .tray(if (on) Gold else SteelBottom, 5.dp, rim = if (on) GoldLight else PanelBorderSoft)
                                    .clickable { UiSound.click(); c.setPriority(p) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                GameText(p.label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (on) InkDark else Color.White)
                            }
                        }
                    }
                }
            }
            if (s.kind == StructureKind.KEEP && c.canOpenKeep) {
                Spacer(Modifier.height(7.dp))
                NavButton("MANAGE KEEP", icon = GameIcon.CASTLE, highlight = true) { c.openKeep() }
            }
            if (c.city != null) CityActions(c, s) else if (s.kind != StructureKind.KEEP && s.mine) {
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val up = s.upgradeCost
                    if (up != null) {
                        val hud = c.hud
                        val ok = hud.gold >= up.gold && hud.wood >= up.wood && hud.stone >= up.stone
                        ActionButton("LVL ${s.level + 1}", up, ok, Face.Green, Modifier.weight(1f)) { c.upgradeSelected() }
                    }
                    if (s.fullRefund) {
                        ActionButton("UNDO", s.refund, true, Face.Gold, Modifier.weight(1f)) { c.sellSelected() }
                    } else {
                        ActionButton("SELL", s.refund, true, Face.Red, Modifier.weight(1f)) { c.sellSelected() }
                    }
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
        GameText("Choose one permanent doctrine for this ${s.name}.", color = TextDim, fontSize = 13.sp)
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
                    .tray(if (affordable) PanelCardBg else PanelCardBg.copy(alpha = 0.5f), 11.dp, rim = if (affordable) accent.copy(alpha = 0.65f) else PanelBorderSoft)
                    .clickable(enabled = affordable) { UiSound.click(); c.specializeSelected(choice) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VectorIcon(GameIcon.CROWN, color = if (affordable) accent else TextDim, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    GameText(spec.name, color = if (affordable) GoldLight else TextDim, fontFamily = GameFont, fontSize = 16.sp)
                    Spacer(Modifier.height(2.dp))
                    GameText(spec.benefit, color = if (affordable) Color.White else TextDim, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
internal fun ActionButton(
    label: String,
    cost: Cost,
    enabled: Boolean,
    face: Face,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .raised(if (enabled) face else Face.Grey, 11.dp, 3.5.dp)
            .clickable(enabled = enabled) { UiSound.click(); onClick() }
            .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameText(label, color = if (enabled) Color.White else TextDim, fontFamily = GameFont, fontSize = 14.sp)
        CostRow(cost, enabled, fontSize = 11)
    }
}
