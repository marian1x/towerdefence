package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Ability
import com.marian1x.agesofsiege.core.Achievements
import com.marian1x.agesofsiege.core.Armor
import com.marian1x.agesofsiege.core.CampaignStory
import com.marian1x.agesofsiege.core.Charm
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.DailyChallenge
import com.marian1x.agesofsiege.core.EnemyDef
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.LevelMode
import com.marian1x.agesofsiege.core.Levels
import com.marian1x.agesofsiege.core.Perks
import com.marian1x.agesofsiege.core.Secrets
import com.marian1x.agesofsiege.core.Trial
import com.marian1x.agesofsiege.game.BattleSummary
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.InputMode
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.Screen
import com.marian1x.agesofsiege.game.UiSound
import com.marian1x.agesofsiege.net.Leaderboards
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal fun enemyPortraitRes(id: String): Int = when (id) {
    "outrider" -> R.drawable.ic_enemy_outrider
    "brute" -> R.drawable.ic_enemy_brute
    "warlord" -> R.drawable.ic_enemy_warlord
    "shieldbearer" -> R.drawable.ic_enemy_shieldbearer
    "shaman" -> R.drawable.ic_enemy_shaman
    "harpy" -> R.drawable.ic_enemy_harpy
    "ram" -> R.drawable.ic_enemy_ram
    else -> R.drawable.ic_enemy_raider
}

private val StarOn = Color(0xFFFFD859)
private val StarOff = Color(0xFF5B6498)

@Composable
internal fun Stars(n: Int, size: Int = 16, max: Int = 3) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until max) {
            VectorIcon(
                icon = GameIcon.STAR,
                color = if (i < n) StarOn else StarOff,
                size = size.dp,
            )
        }
    }
}

@Composable
private fun Chip(
    text: String,
    face: Face = Face.Panel,
    textColor: Color = Color.White,
    icon: GameIcon? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .raised(face, 11.dp, 3.dp)
            .then(if (onClick != null) Modifier.clickable { UiSound.click(); onClick() } else Modifier)
            .padding(start = 11.dp, end = 11.dp, top = 6.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            VectorIcon(icon, color = textColor, size = 17.dp)
            Spacer(Modifier.width(5.dp))
        }
        GameText(text, color = textColor, fontFamily = GameFont, fontSize = 14.sp)
    }
}

// ------------------------------------------------------------------ campaign map

/** The realm seen from above: one banner per level along the road to the Marauder stronghold. */
@Composable
fun CampaignMapScreen(c: GameController) {
    val hud = c.hud
    hud.profileVersion
    val profile = c.profile
    val density = LocalDensity.current
    val flagW = with(density) { 74.dp.toPx() }
    val flagH = with(density) { 82.dp.toPx() }
    val pulse by rememberInfiniteTransition(label = "flag").animateFloat(
        1f, 1.12f, infiniteRepeatable(tween(720, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val current = profile.currentLevel()
    // Progress show after a win: stars stamp in, the road draws itself, the new banner drops in.
    val cel = hud.mapCelebration
    val road = remember(cel?.id) { Animatable(if (cel?.toIndex == null) 1f else 0f) }
    val drop = remember(cel?.id) { Animatable(if (cel?.toIndex == null) 1f else 0f) }
    val chapterBanner = remember(cel?.id) { Animatable(0f) }
    val secretBanner = remember(cel?.id) { Animatable(0f) }
    val stamp = remember(cel?.id) { Animatable(1f) }
    var starsShown by remember(cel?.id) { mutableIntStateOf(cel?.let { it.stars - it.newStars } ?: 0) }
    LaunchedEffect(cel?.id) {
        val cl = cel ?: return@LaunchedEffect
        snapshotFlow { hud.curtain == null && hud.overlay != Overlay.CARDS }.first { it }
        delay(350)
        for (k in starsShown until cl.stars) {
            starsShown = k + 1
            UiSound.star(k)
            c.audio.haptic(20, 80 + 40 * k)
            stamp.snapTo(1.8f)
            stamp.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
            delay(80)
        }
        if (cl.toIndex != null) {
            delay(200)
            c.audio.play("whoosh", 0.4f, rate = 1.2f, minGapMs = 0)
            road.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
            c.audio.play("bong", 0.6f, minGapMs = 0)
            c.audio.play("star", 0.5f, minGapMs = 0)
            launch { drop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow)) }
            if (cl.chapterOpened != null) {
                delay(250)
                c.audio.play("achievement", 0.8f, minGapMs = 0)
                chapterBanner.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
                delay(1700)
                chapterBanner.animateTo(0f, tween(300))
            } else delay(1000)
        } else delay(500)
        cl.secretOpened?.let { secret ->
            c.flyToSecret(secret)
            delay(700)
            c.audio.play("secret", 0.9f, minGapMs = 0)
            c.audio.haptic(45, 180)
            secretBanner.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
            delay(1900)
            secretBanner.animateTo(0f, tween(300))
        }
        c.finishMapCelebration(cl.id)
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, rotation ->
                    if (pan != Offset.Zero) c.onPan(centroid.x, centroid.y, pan.x, pan.y)
                    if (zoom != 1f) c.onZoom(zoom)
                    if (rotation != 0f) c.onRotate(rotation)
                }
            },
        )
        // The road between the banners.
        val tmp = remember { FloatArray(2) }
        Canvas(Modifier.fillMaxSize()) {
            c.frame.intValue
            var prev: Offset? = null
            for (i in Levels.all.indices) {
                val a = c.levelAnchor(i)
                if (!c.r3d.worldToPicture(a[0], a[1] - 1.1f, a[2], tmp)) { prev = null; continue }
                val p = Offset(tmp[0], tmp[1])
                prev?.let {
                    val drawing = cel != null && i == cel.toIndex
                    val done = profile.stars(Levels.all[i - 1].id) > 0 && !drawing
                    drawLine(
                        Color(0x66000000), it + Offset(0f, 2f), p + Offset(0f, 2f), strokeWidth = 7f, cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)),
                    )
                    drawLine(
                        if (done) Color(0xE0FFD859) else Color(0x88EAE2D2), it, p, strokeWidth = 4.5f, cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)),
                    )
                    if (drawing) {
                        // The conquered road grows toward the new banner, led by a glowing spark.
                        val head = it + (p - it) * road.value
                        drawLine(Color(0xFFFFD859), it, head, strokeWidth = 6f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
                        if (road.value in 0.001f..0.999f) {
                            drawCircle(Color(0x66FFD859), 16f, head)
                            drawCircle(Color(0xFFFFF2B0), 6.5f, head)
                        }
                    }
                }
                if (cel != null && i == cel.toIndex && drop.value > 0.02f && drop.value < 0.98f) {
                    val k = drop.value.coerceIn(0f, 1f)
                    drawCircle(Color(0xFFFFD859).copy(alpha = (1f - k) * 0.8f), 18f + 120f * k, p, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f * (1f - k) + 1f))
                }
                prev = p
            }
            // Hidden paths branch off once their battle is open.
            for ((k, secret) in Secrets.all.withIndex()) {
                if (!profile.isUnlocked(secret)) continue
                val a = c.levelAnchor(c.secretNeighbour(k))
                if (!c.r3d.worldToPicture(a[0], a[1] - 1.1f, a[2], tmp)) continue
                val from = Offset(tmp[0], tmp[1])
                val b = c.secretAnchor(k)
                if (!c.r3d.worldToPicture(b[0], b[1] - 1.1f, b[2], tmp)) continue
                drawLine(
                    SecretColor.copy(alpha = 0.85f), from, Offset(tmp[0], tmp[1]), strokeWidth = 4f, cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 13f)),
                )
            }
        }
        SecretFlags(c, pulse)
        for ((i, level) in Levels.all.withIndex()) {
            val revealing = cel != null && i == cel.toIndex
            val unlocked = profile.isUnlocked(level) && !(revealing && road.value < 1f)
            val stamping = cel != null && i == cel.fromIndex
            val stars = if (stamping) starsShown else profile.stars(level.id)
            val isCurrent = level === current && unlocked && cel == null
            Column(
                Modifier
                    .offset {
                        c.frame.intValue
                        val a = c.levelAnchor(i)
                        if (c.r3d.worldToPicture(a[0], a[1], a[2], tmp)) IntOffset((tmp[0] - flagW / 2).roundToInt(), (tmp[1] - flagH).roundToInt())
                        else IntOffset(-10_000, -10_000)
                    }
                    .width(74.dp)
                    .scale(if (isCurrent) pulse else 1f)
                    .graphicsLayer {
                        if (revealing && unlocked) {
                            val k = drop.value
                            translationY = -(1f - k) * 90.dp.toPx()
                            alpha = (k * 2.5f).coerceIn(0f, 1f)
                            scaleX = 0.8f + 0.2f * k
                            scaleY = 0.8f + 0.2f * k
                        }
                    }
                    .clickable {
                        if (unlocked) c.openBriefing(level) else {
                            UiSound.audio?.play("error", 0.5f)
                            val gate = Levels.chapterStarGate(level.chapter)
                            c.toastLocked(if (profile.totalStars < gate) "Chapter ${level.chapter} needs $gate stars" else "Win the previous battle first")
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val crest = when {
                    !unlocked -> Face.Grey
                    stars == 3 -> Face.Gold
                    stars > 0 -> Face.Green
                    else -> Face.Red
                }
                Box(
                    Modifier
                        .size(50.dp)
                        .raised(crest, 15.dp, 4.dp, rim = if (isCurrent) Color.White else null)
                        .padding(bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (unlocked) {
                        GameText(level.id, color = Color.White, fontFamily = GameFont, fontSize = 18.sp)
                    } else {
                        VectorIcon(GameIcon.LOCK, color = Color(0xFFDDE1F0), size = 24.dp)
                    }
                }
                if (unlocked) {
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.scale(if (stamping) stamp.value else 1f)) { Stars(stars, 17) }
                }
                if (isCurrent) {
                    Spacer(Modifier.height(2.dp))
                    GameText(
                        level.name,
                        fontFamily = GameFont,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .wrapContentWidth(unbounded = true)
                            .tray(Color(0xE0141219), 7.dp, rim = Gold.copy(alpha = 0.6f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        val opened = cel?.chapterOpened
        if (opened != null && chapterBanner.value > 0.01f) {
            Panel(
                Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val k = chapterBanner.value
                        scaleX = 0.5f + 0.5f * k
                        scaleY = 0.5f + 0.5f * k
                        alpha = k.coerceIn(0f, 1f)
                    },
                accent = Gold,
                cornerRadius = 16.dp,
            ) {
                Column(Modifier.padding(horizontal = 26.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GameText("CHAPTER $opened UNLOCKED", color = Gold, fontFamily = GameFont, fontSize = 15.sp)
                    GameText(
                        Levels.chapters[opened - 1].first.uppercase(),
                        color = GoldLight,
                        fontFamily = GameFont,
                        fontSize = 30.sp,
                        style = androidx.compose.ui.text.TextStyle(shadow = TitleShadow),
                    )
                    GameText(Levels.chapters[opened - 1].second, color = TextDim, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        }
        cel?.secretOpened?.let { if (secretBanner.value > 0.01f) SecretBanner(it, secretBanner.value, Modifier.align(Alignment.Center)) }
        // Top bar.
        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundButton(icon = GameIcon.BACK, onClick = { c.toMainMenu() }, actionLabel = "Back to the menu")
            Panel(accent = Gold.copy(alpha = 0.7f)) {
                Row(Modifier.padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    VectorIcon(GameIcon.SWORDS, color = GoldLight, size = 18.dp)
                    Spacer(Modifier.width(7.dp))
                    GameText("CAMPAIGN", fontFamily = GameFont, fontSize = 19.sp, color = GoldLight)
                    Spacer(Modifier.width(10.dp))
                    VectorIcon(GameIcon.STAR, color = StarOn, size = 16.dp)
                    Spacer(Modifier.width(4.dp))
                    GameText("${profile.totalStars}/${Levels.all.size * 3}", color = StarOn, fontFamily = GameFont, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Chip("ARMY", face = Face.Gold, icon = GameIcon.SWORDS, onClick = { c.openLoadout() })
            Chip(
                text = "${profile.glory} Glory",
                face = Face.Purple,
                icon = GameIcon.GLORY,
            ) { hud.overlay = Overlay.PERKS }
            val questsReady = profile.quests.count { it.done && !it.claimed }
            Chip(
                text = if (questsReady > 0) "QUESTS ($questsReady)" else "QUESTS",
                face = if (questsReady > 0) Face.Gold else Face.Blue,
                icon = GameIcon.SCROLL,
                onClick = { hud.overlay = Overlay.QUESTS },
            )
            Chip("DAILY", face = Face.Blue, icon = GameIcon.CALENDAR, onClick = { hud.overlay = Overlay.DAILY })
            Chip("FOES", face = Face.Blue, icon = GameIcon.SKULL, onClick = { c.openBestiary("raider") })
        }
        // Chapters.
        Column(Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for ((k, ch) in Levels.chapters.withIndex()) {
                val n = k + 1
                val open = profile.chapterOpen(n)
                val got = Levels.chapter(n).sumOf { profile.stars(it.id) }
                Panel(accent = if (open) PanelBorder else PanelBorderSoft, cornerRadius = 11.dp) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        GameText("$n · ${ch.first}", color = if (open) Color.White else TextDim, fontFamily = GameFont, fontSize = 14.sp)
                        Spacer(Modifier.width(9.dp))
                        if (open) {
                            VectorIcon(GameIcon.STAR, color = StarOn, size = 12.dp)
                            Spacer(Modifier.width(3.dp))
                            GameText("$got/18", color = StarOn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        } else {
                            VectorIcon(GameIcon.LOCK, color = TextDim, size = 12.dp)
                            Spacer(Modifier.width(3.dp))
                            GameText("${Levels.chapterStarGate(n)}", color = TextDim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Panel(Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(10.dp), accent = Gold.copy(alpha = 0.8f)) {
            Column(Modifier.padding(12.dp).widthIn(max = 264.dp)) {
                GameText("NEXT: ${current.id} ${current.name}", color = GoldLight, fontFamily = GameFont, fontSize = 16.sp)
                Spacer(Modifier.height(2.dp))
                GameText(current.intro, color = TextDim, fontSize = 11.sp, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                RewardRow(current, profile)
                Spacer(Modifier.height(8.dp))
                MenuButton("PLAY BATTLE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.PLAY) { c.openBriefing(current) }
            }
        }
    }
}

// ------------------------------------------------------------------ briefing

@Composable
fun BriefingDialog(c: GameController, level: LevelDef) {
    val profile = c.profile
    c.hud.profileVersion
    val record = profile.levels[level.id]
    var mode by remember(level.id) { mutableStateOf(LevelMode.NORMAL) }
    var inspectedEnemy by remember(level.id) { mutableStateOf<String?>(null) }
    val enemy = inspectedEnemy
    if (enemy != null) {
        BestiaryDialog(enemy) { inspectedEnemy = null }
        return
    }

    val accent = when (level.chapter) {
        1 -> Color(0xFFB8DB91)
        2 -> Color(0xFFA8D8F2)
        else -> Color(0xFFFFAD91)
    }
    val setup = profile.campaignSetup(level, mode)
    val trial = level.trial
    GameDialog(
        "${level.id} · ${level.name}",
        width = 560,
        onClose = { c.hud.overlay = Overlay.NONE },
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MenuButton("RANKING", Modifier.weight(1f), icon = GameIcon.TROPHY) {
                    c.openLeaderboard(level.boardId(mode), "${level.id} ${level.name} · ${mode.label}")
                }
                MenuButton("TO BATTLE", Modifier.weight(2f), primary = true, icon = GameIcon.SWORDS, enabled = profile.modeUnlocked(level, mode)) {
                    c.startLevel(level, mode)
                }
            }
        },
    ) {
        val shape = RoundedCornerShape(11.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(
                Brush.horizontalGradient(listOf(accent.copy(alpha = 0.19f), PanelCardBg)),
            ).border(1.dp, accent.copy(alpha = 0.46f), shape).padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Stars(profile.stars(level.id), 16)
                GameText(
                    if (trial != null) "Secret battle · ${Levels.chapters[level.chapter - 1].first}" else Levels.chapters[level.chapter - 1].first,
                    color = if (trial != null) SecretColor else accent, fontSize = 12.sp, modifier = Modifier.weight(1f),
                )
                GameText(if (level.roads) "Road battle" else "Open field", color = TextDim, fontSize = 11.sp)
            }
            CampaignStory.before(level.id)?.let {
                GameText(it, color = GoldLight, fontSize = 13.sp, lineHeight = 17.sp)
            }
            GameText(level.intro, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp)
        }
        val story = CampaignStory.after(level.id)
        if (story != null && profile.stars(level.id) > 0) {
            var showStory by remember(level.id) { mutableStateOf(false) }
            Spacer(Modifier.height(5.dp))
            MenuButton(if (showStory) "HIDE STORY" else "REPLAY VICTORY STORY", icon = GameIcon.SCROLL) { showStory = !showStory }
            if (showStory) StoryCard(story, Levels.next(level.id) == null)
        }

        SectionLabel(if (trial != null) "The rule" else "Your army")
        if (trial != null) TrialRow(trial) else ArmyRow(c, level)

        SectionLabel("Mode")
        val modes = if (trial != null) Trial.modes else listOf(LevelMode.NORMAL, LevelMode.HEROIC, LevelMode.IRON, LevelMode.ENDLESS)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in modes) {
                val unlocked = profile.modeUnlocked(level, m)
                val completed = (m == LevelMode.HEROIC && record?.heroic == true) || (m == LevelMode.IRON && record?.iron == true)
                val selected = mode == m
                Chip(
                    text = m.label,
                    face = if (selected) Face.Gold else if (unlocked) Face.Blue else Face.Grey,
                    icon = when {
                        !unlocked -> GameIcon.LOCK
                        completed -> GameIcon.CHECK
                        else -> null
                    },
                ) { mode = m }
            }
        }
        val modeText = when (mode) {
            LevelMode.NORMAL -> when {
                trial != null -> "The first win gives you a relic. Stars from secret battles pay Glory."
                level.chapter == 1 -> "Win to unlock the next battle. Prevent leaks to earn all three stars."
                level.spec.routes.size > 1 -> "Expect flanking raids in later waves. Win to unlock the next battle."
                else -> "Later waves overlap. Win to unlock the next battle."
            }
            LevelMode.HEROIC -> "Tougher, faster raiders. Win for +2 Glory. Requires 3 stars."
            LevelMode.IRON -> "One leak ends the battle. Win for +3 Glory. Requires 3 stars."
            LevelMode.ENDLESS -> "Hold as long as you can. Every ${com.marian1x.agesofsiege.core.Spoils.EVERY} waves, choose a boon from the Spoils of War. " +
                "Best wave ${record?.endlessBest ?: 0}. Requires a win."
            else -> ""
        }
        GameText(modeText, color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))

        SectionLabel("Battle plan")
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BriefingStat(GameIcon.SWORDS, if (mode == LevelMode.ENDLESS) "Endless waves" else "${level.waveCount} waves", accent, Modifier.weight(1f))
            BriefingStat(GameIcon.COMPASS, "${level.spec.routes.size} gates", accent, Modifier.weight(1f))
            BriefingStat(GameIcon.SHIELD, "${if (mode == LevelMode.IRON) 1 else level.keepHp + 4 * (profile.perks["stonework"] ?: 0)} HP",
                accent, Modifier.weight(1f))
        }
        GameText("${setup.startingGold} starting gold · 2 stars with at most ${level.twoStarLeaks} leaks",
            color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
        GameText(level.tip, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        if (level.newHere.isNotBlank()) {
            GameText("New here: ${level.newHere}", color = GoldLight, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.height(6.dp))
        RewardRow(level, profile)
        SectionLabel("Raiders (tap for counters & stats)")
        for (id in level.enemyIds) {
            val e = Content.enemy(id)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .tray(PanelCardBg, 9.dp, rim = if (e.boss) Danger.copy(alpha = 0.55f) else PanelBorderSoft)
                    .clickable { UiSound.click(); inspectedEnemy = id }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .tray(if (e.boss) Color(0x665A1A14) else Color(0x66120F18), 8.dp, rim = if (e.boss) Danger.copy(alpha = 0.7f) else PanelBorderSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(enemyPortraitRes(id)), contentDescription = e.name, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(8.dp))
                GameText(
                    e.name,
                    color = if (e.boss) Color(0xFFFF8A7A) else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(122.dp),
                )
                GameText(e.description, color = TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Spacer(Modifier.width(6.dp))
                GameText("INFO", color = GoldLight, fontFamily = GameFont, fontSize = 10.sp)
            }
        }

        val perks = profile.perks.values.sum()
        if (perks > 0) GameText("War Council perks active ($perks)", color = GloryColor, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        if ((record?.bestScore ?: 0) > 0) GameText("Best score ${record?.bestScore}", color = TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun BriefingStat(icon: GameIcon, text: String, accent: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier.clip(shape).background(PanelCardBg).padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VectorIcon(icon, color = accent, size = 14.dp)
        GameText(text, color = Color.White, fontSize = 11.sp, lineHeight = 13.sp)
    }
}

// ------------------------------------------------------------------ results

@Composable
fun ResultsDialog(c: GameController, s: BattleSummary) {
    val shown = remember(s) { mutableIntStateOf(0) }
    val scales = remember(s) { List(3) { Animatable(0f) } }
    val score = remember(s) { Animatable(0f) }
    LaunchedEffect(s) {
        delay(420)
        for (i in 0 until s.stars) {
            UiSound.star(i)
            c.audio.haptic(25, 90 + 50 * i)
            scales[i].animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            shown.intValue = i + 1
            delay(160)
        }
        score.animateTo(s.score.toFloat(), tween(900, easing = FastOutSlowInEasing))
    }
    val title = when {
        s.mode.endless -> "Held for ${s.wave - 1} Waves"
        s.race != null -> if (s.race.youWon) "RACE WON!" else if (s.won) "VICTORY" else "DEFEAT"
        s.won -> "VICTORY!"
        else -> "THE KEEP HAS FALLEN"
    }
    GameDialog(title, width = if (s.record != null) 790 else 520, footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.race == null && s.mode != LevelMode.COOP) {
                    MenuButton("RETRY", Modifier.weight(1f), primary = !s.won || (s.stars < 3 && !s.hasNext)) { c.retryBattle() }
                }
                if (s.hasNext) MenuButton("CONTINUE", Modifier.weight(1f), primary = true, icon = GameIcon.CHEVRON_RIGHT) { c.nextLevel() }
                val back = when {
                    s.mode == LevelMode.COOP -> "BACK TO PARTY"
                    s.race != null || s.mode == LevelMode.DAILY || s.mode == LevelMode.WEEKLY -> "DONE"
                    else -> "MAP"
                }
                MenuButton(back, Modifier.weight(1f), primary = s.mode == LevelMode.COOP) { c.leaveBattle() }
            }
    }) {
        val r = s.record
        GameText("${s.levelId} · ${s.levelName} · ${s.mode.label}", color = TextDim, fontSize = 13.sp)
        // The battle on the left, what it earned on the right: both in sight without scrolling.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                if (!s.mode.endless && s.won) {
                    val sparklePhase by rememberInfiniteTransition(label = "victorySpark").animateFloat(
                        0f, 1f,
                        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Restart),
                        label = "spark",
                    )
                    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        if (s.stars == 3 && shown.intValue >= 3) {
                            Canvas(Modifier.fillMaxWidth().height(72.dp)) {
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f
                                for (k in 0 until 12) {
                                    val a = (k / 12.0) * 2.0 * PI + sparklePhase * 2.0 * PI * 0.25
                                    val r = 46f + 42f * ((k % 3) * 0.45f)
                                    val pulse = 0.35f + 0.65f * kotlin.math.abs(sin(sparklePhase * PI * 2.0 + k * 0.8)).toFloat()
                                    val px = cx + cos(a).toFloat() * r * 1.45f
                                    val py = cy + sin(a).toFloat() * r * 0.52f
                                    drawCircle(GoldLight.copy(alpha = 0.65f * pulse), 2.5f + 2.5f * pulse, Offset(px, py))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                            for (i in 0 until 3) {
                                Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                                    if (scales[i].value > 0.1f) {
                                        Box(
                                            Modifier
                                                .size(58.dp)
                                                .scale(scales[i].value)
                                                .clip(CircleShape)
                                                .background(Brush.radialGradient(listOf(Gold.copy(alpha = 0.45f), Color.Transparent))),
                                        )
                                    }
                                    if (scales[i].value < 0.9f) VectorIcon(GameIcon.STAR, color = StarOff, size = 48.dp)
                                    VectorIcon(GameIcon.STAR, color = StarOn, size = 48.dp, modifier = Modifier.scale(scales[i].value))
                                }
                            }
                        }
                    }
                }
                val leakText = when {
                    !s.won && !s.mode.endless -> "Wave ${s.wave}${if (s.totalWaves > 0) " of ${s.totalWaves}" else ""}. ${s.leaks} raiders broke through."
                    s.mode.endless -> "${s.kills} raiders defeated."
                    s.stars == 3 -> "Flawless — not a single raider reached the Keep!"
                    s.stars == 2 -> "${s.leaks} raider${if (s.leaks == 1) "" else "s"} got through. Stop them all for 3 stars!"
                    else -> "${s.leaks} raiders got through. Allow at most ${s.twoStarLeaks} for 2 stars."
                }
                GameText(leakText, color = Color.White, fontSize = 14.sp)

                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("Score ", color = TextDim, fontSize = 14.sp)
                    GameText("${score.value.toInt()}", color = GoldLight, fontFamily = GameFont, fontSize = 26.sp)
                    if (s.record?.newBest == true) {
                        Spacer(Modifier.width(10.dp))
                        Chip("NEW BEST", face = Face.Green, icon = GameIcon.CROWN)
                    }
                }
                if (s.mvpTowerName != null && s.mvpTowerKills > 0) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .tray(Color(0x38FFCA4F), 10.dp, rim = Gold.copy(alpha = 0.55f))
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VectorIcon(GameIcon.CROWN, color = GoldLight, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        GameText("MVP TOWER", color = Gold, fontFamily = GameFont, fontSize = 12.sp)
                        Spacer(Modifier.width(8.dp))
                        GameText(s.mvpTowerName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        GameText("${s.mvpTowerKills} kills", color = GoldLight, fontFamily = GameFont, fontSize = 13.sp)
                    }
                }
                if (s.bestStreak >= 3) {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        VectorIcon(GameIcon.BOLT, color = Color(0xFFFFA640), size = 15.dp)
                        Spacer(Modifier.width(6.dp))
                        GameText("Best multi-kill: ${s.bestStreak} raiders in one blow", color = Color(0xFFFFC27A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                SpoilsSummary(s.spoils)
            }
            if (r != null) Column(Modifier.weight(1.25f)) {
                r.newCard?.let { card ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp).tray(PanelCardBg, 11.dp, rim = cardGlow(card)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(painterResource(cardIconRes(card)), contentDescription = null, modifier = Modifier.size(46.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            GameText("NEW ${cardLabel(card)} WON", color = cardGlow(card), fontFamily = GameFont, fontSize = 12.sp)
                            GameText(card.name, color = Color.White, fontFamily = GameFont, fontSize = 19.sp)
                        }
                    }
                }
                GrowthSummary(c, r)
                if (r.coinsGained > 0) {
                    GameText("+${r.coinsGained} Crown Coins · Spend in the Royal Armory", color = GoldLight, fontSize = 13.sp)
                }
                if (r.gloryGained > 0) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VectorIcon(GameIcon.GLORY, color = GloryColor, size = 14.dp)
                        Spacer(Modifier.width(5.dp))
                        GameText("+${r.gloryGained} Glory for the War Council", color = GloryColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                for (a in r.achievements) {
                    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        VectorIcon(GameIcon.TROPHY, color = GoldLight, size = 14.dp)
                        Spacer(Modifier.width(6.dp))
                        GameText("${a.name} — ${a.description}", color = GoldLight, fontSize = 13.sp)
                    }
                }
                for (q in r.quests) {
                    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        VectorIcon(GameIcon.CHECK, color = Success, size = 14.dp)
                        Spacer(Modifier.width(6.dp))
                        GameText("Quest done: ${c.profile.questText(q)} (claim in Quests)", color = Success, fontSize = 12.sp)
                    }
                }
            }
        }
        if (s.won && s.mode == LevelMode.NORMAL) {
            CampaignStory.after(s.levelId)?.let { story ->
                Spacer(Modifier.height(6.dp))
                val next = Levels.next(s.levelId)
                StoryCard(story, next == null)
                if (next != null && !s.hasNext) {
                    GameText("Earn ${Levels.chapterStarGate(next.chapter)} total stars to open ${next.name}.", color = GoldLight, fontSize = 12.sp)
                }
            }
        }
        s.race?.let { GameText(it.text, color = if (it.youWon) Success else Color(0xFFFFB070), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
        if (s.mode == LevelMode.COOP) {
            SectionLabel("Team")
            val team = s.team
            if (team == null) GameText("Collecting results…", color = TextDim, fontSize = 12.sp)
            else for (p in team.sortedByDescending { it.kills }) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF000000 or com.marian1x.agesofsiege.game.CoopInfo.COLORS[p.slot.coerceIn(0, 3)].toLong())))
                    Spacer(Modifier.width(8.dp))
                    GameText(p.name, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    GameText("${p.kills} kills · ${p.gold} gold", color = TextDim, fontSize = 12.sp)
                }
            }
        }
        if (s.board != null && !Leaderboards.available(LocalContext.current)) {
            GameText("Add a friends lobby to compare scores with friends.", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }

        if (s.board != null) {
            Spacer(Modifier.height(8.dp))
            MenuButton("FRIENDS RANKING", Modifier.fillMaxWidth(), icon = GameIcon.TROPHY) { c.openLeaderboard(s.board, "${s.levelName} · ${s.mode.label}") }
        }
    }
}

// ------------------------------------------------------------------ war council (perks)

@Composable
fun PerksDialog(c: GameController) {
    val profile = c.profile
    c.hud.profileVersion
    GameDialog("War Council", width = 560, onClose = { c.hud.overlay = Overlay.NONE }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(GameIcon.GLORY, color = GloryColor, size = 20.dp)
            Spacer(Modifier.width(6.dp))
            GameText("${profile.glory} Glory", color = GloryColor, fontFamily = GameFont, fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            GameText("Earned from stars, Heroic/Iron wins, achievements and quests.", color = TextDim, fontSize = 12.sp)
        }
        GameText("Perks apply to campaign battles (not to the Daily Challenge or races).", color = TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        for (p in Perks.all) {
            val lvl = profile.perk(p.id)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .tray(PanelCardBg, 11.dp, rim = if (lvl >= p.maxLevel) GloryColor.copy(alpha = 0.5f) else PanelBorderSoft)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameText(p.name, color = Color.White, fontFamily = GameFont, fontSize = 15.sp)
                        Spacer(Modifier.width(8.dp))
                        for (i in 0 until p.maxLevel) {
                            Box(Modifier.padding(end = 3.dp).size(9.dp).clip(CircleShape).background(if (i < lvl) GloryColor else Color(0x40FFFFFF)))
                        }
                    }
                    GameText(p.description, color = TextDim, fontSize = 12.sp)
                }
                Spacer(Modifier.width(8.dp))
                if (lvl < p.maxLevel) {
                    MenuButton("+${p.cost}", enabled = profile.glory >= p.cost, icon = GameIcon.GLORY) { c.buyPerk(p.id) }
                } else {
                    Chip("MAX", face = Face.Purple)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuButton("REFUND ALL", Modifier.weight(1f), enabled = profile.glorySpent > 0) { c.resetPerks() }
            MenuButton("DONE", Modifier.weight(1f), primary = true, icon = GameIcon.CHECK) { c.hud.overlay = Overlay.NONE }
        }
    }
}

// ------------------------------------------------------------------ quests + achievements

@Composable
fun QuestsDialog(c: GameController) {
    val profile = c.profile
    c.hud.profileVersion
    LaunchedEffect(Unit) { profile.refreshQuests(c.today()) }
    GameDialog("Quests & Deeds", width = 560, onClose = { c.hud.overlay = Overlay.NONE }) {
        SectionLabel("Today's quests (new ones every day)")
        for (q in profile.quests) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .tray(PanelCardBg, 11.dp, rim = if (q.done && !q.claimed) Gold.copy(alpha = 0.7f) else PanelBorderSoft)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    GameText(profile.questText(q), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(5.dp))
                    GameBar(q.progress.toFloat() / q.target, Face.Green, Modifier.fillMaxWidth(), height = 11.dp)
                    GameText("${q.progress}/${q.target}", color = TextDim, fontSize = 11.sp)
                }
                Spacer(Modifier.width(10.dp))
                when {
                    q.claimed -> VectorIcon(GameIcon.CHECK, color = Success, size = 22.dp)
                    q.done -> MenuButton("+1", primary = true, icon = GameIcon.GLORY) { c.claimQuest(q) }
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        GameText("+1 ", color = TextDim, fontFamily = GameFont, fontSize = 13.sp)
                        VectorIcon(GameIcon.GLORY, color = TextDim, size = 13.dp)
                    }
                }
            }
        }
        GameText("Finish all three for a bonus Glory.", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
        SectionLabel("Deeds (${profile.achievements.size}/${Achievements.all.size})")
        for (a in Achievements.all) {
            val got = a.id in profile.achievements
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(
                    if (got) GameIcon.TROPHY else GameIcon.STAR_OUTLINE,
                    color = if (got) GoldLight else TextDim.copy(alpha = 0.45f),
                    size = 16.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    GameText(a.name, color = if (got) GoldLight else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    GameText(a.description, color = TextDim, fontSize = 11.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameText("+${a.glory} ", color = if (got) GloryColor else TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    VectorIcon(GameIcon.GLORY, color = if (got) GloryColor else TextDim, size = 12.dp)
                }
            }
        }
        SectionLabel("Battle Record")
        GameText(
            "${profile.battlesWon} battles won · ${profile.totalKills} raiders defeated · ${profile.totalShatters} shatters · ${profile.bossKills} Warlords slain",
            color = Color.White, fontSize = 12.sp,
        )
    }
}

// ------------------------------------------------------------------ daily challenge

@Composable
fun DailyDialog(c: GameController) {
    val profile = c.profile
    c.hud.profileVersion
    val day = c.today()
    val setup = remember(day) { DailyChallenge.forDay(day) }
    val best = profile.daily[day]
    var left by remember { mutableIntStateOf(0) }
    LaunchedEffect(day) {
        while (true) {
            left = (86_400 - (System.currentTimeMillis() / 1000 % 86_400)).toInt()
            delay(1000)
        }
    }
    GameDialog("Daily & Weekly", width = 520, onClose = { c.hud.overlay = Overlay.NONE }) {
        GameText("Everyone gets the same battle today. No perks — pure skill.", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        GameText("${setup.level.id} · ${setup.level.name}", color = GoldLight, fontFamily = GameFont, fontSize = 20.sp)
        GameText(setup.level.intro, color = TextDim, fontSize = 12.sp)
        SectionLabel("Today's rules")
        for (m in setup.modifiers) {
            Row(Modifier.padding(vertical = 2.dp)) {
                GameText(m.label, color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(134.dp))
                GameText(m.description, color = Color.White, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText(if (best != null) "Your best today: $best" else "Not played yet today", color = if (best != null) GoldLight else TextDim, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            if (profile.dailyStreak > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VectorIcon(GameIcon.FLAME, color = Color(0xFFFF9B5A), size = 15.dp)
                    Spacer(Modifier.width(4.dp))
                    GameText("${profile.dailyStreak}-day streak", color = Color(0xFFFF9B5A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        GameText("New challenge in ${left / 3600}h ${(left % 3600) / 60}m", color = TextDim, fontSize = 11.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuButton("RANKING", Modifier.weight(1f), icon = GameIcon.TROPHY) { c.openLeaderboard(DailyChallenge.boardId(day), "Daily Challenge") }
            MenuButton(if (best != null) "TRY AGAIN" else "PLAY", Modifier.weight(2f), primary = true, icon = GameIcon.PLAY) { c.startDaily() }
        }
        Spacer(Modifier.height(12.dp))
        WeeklyGauntletCard(c)
    }
}

// ------------------------------------------------------------------ leaderboard

@Composable
fun LeaderboardDialog(c: GameController) {
    val board = c.hud.leaderboardId ?: return
    val context = LocalContext.current
    var entries by remember(board) { mutableStateOf<List<Leaderboards.Entry>?>(null) }
    var error by remember(board) { mutableStateOf<String?>(null) }
    LaunchedEffect(board) {
        Leaderboards.top(context, board) { r ->
            r.onSuccess { entries = it }.onFailure { error = it.message }
        }
    }
    val back = { c.hud.overlay = if (c.battle?.finished == true) Overlay.RESULTS else if (c.hud.screen == Screen.CAMPAIGN && c.hud.briefing != null) Overlay.BRIEFING else Overlay.NONE }
    GameDialog("Friends Ranking", width = 460, onClose = back) {
        GameText(c.hud.leaderboardTitle, color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        val list = entries
        when {
            error != null -> GameText(error ?: "", color = Color(0xFFFFB070), fontSize = 13.sp)
            list == null -> GameText("Loading…", color = TextDim, fontSize = 13.sp)
            list.isEmpty() -> GameText("No scores yet. Be the first!", color = Color.White, fontSize = 14.sp)
            else -> for ((i, e) in list.withIndex()) {
                val me = e.name == c.playerName()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .tray(if (me) Color(0x554A3C18) else PanelCardBg, 9.dp, rim = if (me) Gold.copy(alpha = 0.65f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (i < 3) {
                        val medalCol = when (i) { 0 -> GoldLight; 1 -> Color(0xFFD5DCE6); else -> Color(0xFFD68D54) }
                        Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterStart) {
                            VectorIcon(GameIcon.CROWN, color = medalCol, size = 16.dp)
                        }
                    } else {
                        GameText("${i + 1}.", color = TextDim, fontFamily = GameFont, fontSize = 14.sp, modifier = Modifier.width(30.dp))
                    }
                    GameText(e.name, color = if (me) GoldLight else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (e.stars > 0) Stars(e.stars, 12)
                    Spacer(Modifier.width(8.dp))
                    GameText("${e.score}", color = GoldLight, fontFamily = GameFont, fontSize = 16.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MenuButton("BACK", Modifier.fillMaxWidth(), icon = GameIcon.BACK) { back() }
    }
}

// ------------------------------------------------------------------ bestiary / enemy info

@Composable
fun BestiaryDialog(initialEnemyId: String, onClose: () -> Unit) {
    val entries = remember { Content.enemies.filter { it.id != "rival" && !it.treasure } }
    var selectedId by remember(initialEnemyId) {
        mutableStateOf(if (entries.any { it.id == initialEnemyId }) initialEnemyId else entries.first().id)
    }
    val enemy = remember(selectedId) { Content.enemy(selectedId) }
    val counters = remember(selectedId) { bestiaryCounters(enemy) }

    GameDialog("Bestiary · Foe Intel", width = 540, onClose = onClose) {
        // Horizontal enemy selector tabs with 3D thumbnails.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (e in entries) {
                val active = e.id == selectedId
                Row(
                    Modifier
                        .tray(if (active) Gold else SteelBottom, 9.dp, rim = if (active) GoldLight else PanelBorderSoft)
                        .clickable { UiSound.click(); selectedId = e.id }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painterResource(enemyPortraitRes(e.id)),
                        contentDescription = e.name,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    GameText(
                        e.name,
                        color = if (active) InkDark else Color.White,
                        fontFamily = GameFont,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Selected enemy header + 3D portrait + badges.
        Column(
            Modifier
                .fillMaxWidth()
                .tray(PanelCardBg, 12.dp, rim = if (enemy.boss) Danger.copy(alpha = 0.65f) else PanelBorder)
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.radialGradient(
                                if (enemy.boss) listOf(Color(0x997A2218), Color(0xEE181216))
                                else listOf(Color(0x883A3348), Color(0xEE141219))
                            )
                        )
                        .border(1.2.dp, if (enemy.boss) Danger.copy(alpha = 0.75f) else Gold.copy(alpha = 0.65f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(enemyPortraitRes(enemy.id)),
                        contentDescription = enemy.name,
                        modifier = Modifier.size(64.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (enemy.boss) {
                            VectorIcon(GameIcon.SKULL, color = Danger, size = 16.dp)
                            Spacer(Modifier.width(5.dp))
                        }
                        GameText(
                            enemy.name,
                            color = if (enemy.boss) Color(0xFFFF9A8A) else GoldLight,
                            fontFamily = GameFont,
                            fontSize = 21.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        BestiaryBadge(
                            if (enemy.armor == Armor.HEAVY) "HEAVY ARMOR" else "LIGHT ARMOR",
                            if (enemy.armor == Armor.HEAVY) Color(0xFF424A5E) else Color(0xFF3E3524),
                            if (enemy.armor == Armor.HEAVY) Color(0xFFD2DCEB) else GoldLight,
                        )
                        if (enemy.boss) BestiaryBadge("BOSS · ENRAGES", Color(0xFF5A1D1D), Color(0xFFFF9688))
                        if (enemy.flying) BestiaryBadge("FLYING", Color(0xFF3E294D), Color(0xFFFFC57A))
                        if (enemy.healPerSec > 0f) BestiaryBadge("HEALS ${enemy.healPerSec.toInt()} HP/S", Color(0xFF1D472D), Success)
                        if (enemy.splashResist > 0f) BestiaryBadge("SPLASH -${(enemy.splashResist * 100).toInt()}%", Color(0xFF2B3A4D), Color(0xFF9AD4FF))
                        if (enemy.splitCount > 0) BestiaryBadge("SPLITS ×${enemy.splitCount}", Color(0xFF4C331A), GoldLight)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            GameText(enemy.description, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(10.dp))
            // 4 stat tiles.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BestiaryStat("BASE HP", "${enemy.hp.toInt()}", Color.White, Modifier.weight(1f))
                BestiaryStat("SPEED", "${"%.1f".format(enemy.speed)}/s", Color(0xFF8BE2FF), Modifier.weight(1f))
                BestiaryStat("BOUNTY", "+${enemy.bounty}g", GoldLight, Modifier.weight(1f))
                BestiaryStat("KEEP DMG", "-${enemy.keepDamage}", Color(0xFFFF8F80), Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            GameText("BEST COUNTERS", color = Gold, fontFamily = GameFont, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (tower in counters.first) {
                    BestiaryBadge(tower, Color(0x4036B86A), Success)
                }
            }
            Spacer(Modifier.height(5.dp))
            GameText(counters.second, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.height(12.dp))
        MenuButton("CLOSE", Modifier.fillMaxWidth(), icon = GameIcon.CHECK) { onClose() }
    }
}

@Composable
private fun BestiaryBadge(text: String, bg: Color, fg: Color) {
    GameText(
        text,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .tray(bg, 6.dp, rim = fg.copy(alpha = 0.4f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
private fun BestiaryStat(label: String, value: String, valueColor: Color, modifier: Modifier) {
    Column(
        modifier
            .tray(Color(0x55120F18), 8.dp, rim = PanelBorderSoft)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameText(label, color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        GameText(value, color = valueColor, fontFamily = GameFont, fontSize = 15.sp)
    }
}

private fun bestiaryCounters(e: EnemyDef): Pair<List<String>, String> = when (e.id) {
    "raider" -> listOf("Archer Tower", "Flame Brazier", "Catapult") to
        "Lightly armored infantry. Archers with Twin Volley and splash towers shred groups quickly."
    "outrider" -> listOf("Frost Spire", "Tar Pit", "Archer Tower") to
        "Very fast runners. Slow them with Frost Spire or Tar Pit before they slip past your kill zone."
    "brute" -> listOf("Ballista", "Repeater", "Frost Spire") to
        "Heavy armor cuts arrow damage by 45%. Anti-armor bolts deal +70% bonus damage!"
    "shieldbearer" -> listOf("Ballista", "Repeater", "Bodkin Archer") to
        "Blocks 60% of splash damage from Catapults and Braziers. Focus single-target bolts."
    "shaman" -> listOf("Ballista", "Archer Tower", "Volley") to
        "Heals nearby raiders continuously. Snipe it early or burst the pack with Volley / Shatter."
    "harpy" -> listOf("Archer Tower", "Repeater", "Frost Spire") to
        "Flies directly over walls at the Keep. Catapults cannot hit flyers — keep ranged coverage near the Keep."
    "ram" -> listOf("Ballista", "Repeater", "Flame Brazier") to
        "Massive heavy armor, then drops 3 Raiders when destroyed. Pair anti-armor with splash cleanup."
    "warlord" -> listOf("Siege Ballista", "Frost + Brazier", "Tar Pit") to
        "Enrages below 50% HP, summons raiders, and smashes walls. Stack Brittle Ice, Armor Shredder, and Shatter combos!"
    else -> listOf("Archer Tower", "Ballista") to e.description
}

// ------------------------------------------------------------------ battle HUD pieces

/** Live star tracker: compact stars (only shows leak count if > 0). */
@Composable
internal fun StarTracker(c: GameController) {
    val hud = c.hud
    if (hud.battleMode != LevelMode.NORMAL && hud.battleMode != LevelMode.HEROIC && hud.battleMode != LevelMode.DAILY) return
    val stars = when {
        hud.leaks <= 0 -> 3
        hud.leaks <= hud.twoStarLeaks -> 2
        else -> 1
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Stars(stars, 11)
        if (hud.leaks > 0) {
            Spacer(Modifier.width(3.dp))
            GameText("-${hud.leaks}", color = Color(0xFFFFB070), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Slim health bar for a Warlord on the field. */
@Composable
internal fun BossBar(c: GameController, modifier: Modifier = Modifier) {
    c.frame.intValue
    val boss = c.game.enemies.firstOrNull { it.alive && it.def.boss } ?: return
    val f = (boss.hp / boss.maxHp).coerceIn(0f, 1f)
    Panel(modifier.width(240.dp), accent = if (boss.enraged) Danger else Color(0xAAFF7A66), cornerRadius = 9.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SKULL, color = if (boss.enraged) Danger else Color(0xFFFFB0A0), size = 12.dp)
                Spacer(Modifier.width(5.dp))
                GameText(
                    boss.def.name.uppercase() + if (boss.enraged) " · ENRAGED" else "",
                    color = if (boss.enraged) Danger else Color(0xFFFFC0B2),
                    fontFamily = GameFont,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(3.dp))
            GameBar(f, Face.Red, Modifier.fillMaxWidth(), height = 13.dp)
        }
    }
}

/** Race: the opponent's battle at a glance, and the button to send raiders. */
@Composable
internal fun RacePanel(c: GameController, modifier: Modifier = Modifier) {
    val r = c.hud.race ?: return
    c.hud.raceVersion
    Panel(modifier, accent = Color(0xAAFF8A5A)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SWORDS, color = Color(0xFFFF9A6E), size = 13.dp)
                Spacer(Modifier.width(5.dp))
                GameText("vs ${r.opponent}", color = Color.White, fontFamily = GameFont, fontSize = 14.sp)
            }
            val status = when (r.outcome) {
                null -> "Wave ${r.wave} · Keep ${r.keepHp}/${r.keepMax} · ${r.score} pts"
                else -> if (r.outcome == com.marian1x.agesofsiege.core.Outcome.WON) "Finished! ${r.score} pts" else "Their Keep fell (wave ${r.wave})"
            }
            GameText(status, color = TextDim, fontSize = 11.sp)
            Spacer(Modifier.height(5.dp))
            GameText(
                "SEND RAIDERS ×${r.tokens}",
                color = if (r.tokens > 0) InkDark else TextDim,
                fontFamily = GameFont,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (r.tokens > 0) Color(0xFFFF8A5A) else Color(0x33FFFFFF))
                    .clickable { c.sendRaceSquad() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            GameText("Sent ${r.sent} · received ${r.received}", color = TextDim, fontSize = 10.sp)
        }
    }
}

/** Compact ability buttons with cooldown sweeps & numeric countdown. */
@Composable
internal fun AbilityBar(c: GameController, modifier: Modifier = Modifier) {
    val hud = c.hud
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        // Help that an online city pays for with charges of its Keep.
        for ((charm, refusal) in hud.charms) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(46.dp).raised(if (refusal == null) Face.Blue else Face.Grey, 23.dp, 3.dp).clickable { c.useCharm(charm) }, contentAlignment = Alignment.Center) {
                VectorIcon(if (charm == Charm.MEND) GameIcon.HAMMER else GameIcon.SHIELD, color = if (refusal == null) Color.White else TextDim, size = 24.dp, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(1.dp))
            GameText(if (charm == Charm.MEND) "MEND" else "KNIGHTS", color = if (refusal == null) GoldLight else TextDim, fontFamily = GameFont, fontSize = 10.sp)
        }
        for (a in hud.abilities) {
            val ready = (hud.abilityReady[a] ?: 1f).coerceIn(0f, 1f)
            val secs = hud.abilitySeconds[a] ?: 0
            val armed = (hud.mode as? InputMode.Cast)?.ability == a
            val big = a == Ability.VOLLEY
            val s = if (big) 58.dp else 50.dp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(s)
                        .raised(if (armed) Face.Red else if (ready >= 1f) Face.Gold else Face.Grey, s / 2, 3.dp)
                        .clickable { c.armAbility(a) },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(abilityIconRes(a)),
                        contentDescription = a.label,
                        modifier = Modifier.padding(bottom = 3.dp).size(s * 0.84f),
                    )
                    Canvas(Modifier.size(s)) {
                        if (ready < 1f) drawArc(Color(0xB80A090E), -90f + 360f * ready, 360f * (1f - ready), true, Offset.Zero, size)
                    }
                    if (ready < 1f && secs > 0) {
                        GameText("$secs", color = Color.White, fontFamily = GameFont, fontSize = 20.sp)
                    }
                }
                Spacer(Modifier.height(1.dp))
                GameText(
                    a.label.uppercase(),
                    color = if (armed) Color(0xFFFFA87A) else if (ready >= 1f) GoldLight else TextDim,
                    fontFamily = GameFont,
                    fontSize = 10.sp,
                )
            }
        }
    }
}
