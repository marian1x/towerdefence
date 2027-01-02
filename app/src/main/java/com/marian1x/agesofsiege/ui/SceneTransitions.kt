package com.marian1x.agesofsiege.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.composed
import com.marian1x.agesofsiege.game.CurtainStyle
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.marian1x.agesofsiege.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.game.Curtain
import com.marian1x.agesofsiege.game.GameController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DoorDark = Color(0xFF231A14)
private val DoorMid = Color(0xFF3D2C1F)
private val DoorLight = Color(0xFF574030)
private val Iron = Color(0xFF4A4C52)
private val IronLight = Color(0xFF7C8088)

/**
 * Castle gates between scenes: the two doors slam shut, the next battle's name shows on a crest,
 * the scene is swapped behind them, and they swing open again.
 */
@Composable
internal fun SceneCurtain(c: GameController) {
    val cur = c.hud.curtain ?: return
    val onClosed = { c.curtainClosed(cur.id) }
    val onOpened = { c.curtainOpened(cur.id) }
    // Nobody waits longer than three seconds behind the gates.
    val wait: suspend () -> Unit = {
        withTimeoutOrNull(3_000) { snapshotFlow { c.hud.curtainHold }.first { !it } }
        // The first look at a scene waits for its shaders: open only when it is really on the screen.
        withFrameNanos { }
        val drawn = c.r3d.framesDrawn
        withTimeoutOrNull(2_000) { while (c.r3d.framesDrawn < drawn + 4) withFrameNanos { } }
    }
    val onOpening = { c.hud.curtainOpening = true }
    when (cur.style) {
        CurtainStyle.GATES -> CurtainGates(cur, onClosed, wait, onOpening, onOpened)
        CurtainStyle.CLOUDS -> CurtainClouds(cur, onClosed, wait, onOpening, onOpened)
    }
}

/** Swallows every touch while the scene changes. */
private fun Modifier.noTouch(key: Any) = pointerInput(key) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
    }
}

/** A cloud: place and size as shares of the screen, and the side it drifts in from. */
private class Puff(val x: Float, val y: Float, val r: Float, val side: Int, val tone: Color)

private val puffs = run {
    val random = Random(7)
    List(30) { i ->
        val side = if (i % 2 == 0) -1 else 1
        Puff(0.5f + side * (0.04f + 0.5f * random.nextFloat()), (i / 2) / 14f + 0.06f * random.nextFloat(), 0.16f + 0.14f * random.nextFloat(), side, listOf(Color(0xFFFFFFFF), Color(0xFFE9F1FC), Color(0xFFD8E6F8))[i % 3])
    }
}

/** Clouds drift in from both sides, the scene changes behind them, and they part again. */
@Composable
private fun CurtainClouds(cur: Curtain, onClosed: () -> Unit, wait: suspend () -> Unit, onOpening: () -> Unit, onOpened: () -> Unit) {
    val cover = remember(cur.id) { Animatable(if (cur.shut) 1f else 0f) }
    LaunchedEffect(cur.id) {
        if (!cur.shut) cover.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        onClosed()
        wait()
        onOpening()
        cover.animateTo(0f, tween(620, easing = FastOutSlowInEasing))
        onOpened()
    }
    Canvas(Modifier.fillMaxSize().noTouch(cur.id)) {
        val k = cover.value
        // Behind the clouds the sky closes just before the scene changes.
        drawRect(Brush.verticalGradient(listOf(Color(0xFFF4F8FF), Color(0xFFC4D6EE))), alpha = ((k - 0.5f) / 0.4f).coerceIn(0f, 1f))
        for (p in puffs) {
            val r = size.height * p.r * (1.5f + 0.5f * k)
            val at = Offset(size.width * (p.x + p.side * (1f - k) * 0.85f), size.height * p.y)
            drawCircle(
                // Lit from above: the light sits in the upper half of each cloud, a soft blue shade below.
                Brush.radialGradient(0f to p.tone, 0.5f to p.tone, 0.8f to Color(0xFFBBD0EA).copy(alpha = 0.75f), 1f to Color(0x00BBD0EA), center = at, radius = r),
                radius = r, center = at, alpha = (k * 1.6f).coerceAtMost(1f),
            )
        }
    }
}

/** True inside a dialog that is on its way out. */
internal val LocalDialogLeaving = compositionLocalOf { false }

internal const val DIALOG_OUT_MS = 150

/** Keeps a dialog on the screen while it fades away. A dialog that is leaving takes no more taps. */
@Composable
internal fun <T : Any> DialogHost(target: T?, content: @Composable (T) -> Unit) {
    AnimatedContent(
        target,
        Modifier.fillMaxSize(),
        transitionSpec = { EnterTransition.None togetherWith fadeOut(tween(DIALOG_OUT_MS, delayMillis = 10)) using null },
        label = "dialog",
    ) { value ->
        if (value != null) Box(Modifier.fillMaxSize()) {
            val leaving = transition.targetState == EnterExitState.PostExit
            CompositionLocalProvider(LocalDialogLeaving provides leaving) { content(value) }
            if (leaving) Box(Modifier.fillMaxSize().noTouch(Unit))
        }
    }
}

/** [value], or what it was last if the dialog is already leaving. */
@Composable
internal fun <T : Any> held(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return if (LocalDialogLeaving.current) last[0] as T? else value
}

/** A menu part slides in when [shown], each [order] a little after the one before. */
internal fun Modifier.entrance(shown: Boolean, order: Int, fromTop: Boolean = false): Modifier = composed {
    val k = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        delay(order * 65L)
        k.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 260f))
    }
    graphicsLayer {
        alpha = k.value.coerceIn(0f, 1f)
        if (fromTop) translationY = (k.value - 1f) * 46.dp.toPx() else translationX = (k.value - 1f) * 70.dp.toPx()
    }
}

/** Covers the black window while the 3D world is being prepared, then fades away. The goblin of the icon tells a joke. */
@Composable
internal fun LoadingVeil(ready: Boolean) {
    val context = LocalContext.current
    val quote = rememberSaveable(saver = StartQuotes.Saver) { StartQuotes.next(context) }
    AnimatedVisibility(!ready, enter = EnterTransition.None, exit = fadeOut(tween(650))) {
        Column(
            Modifier.fillMaxSize().noTouch(Unit)
                .background(Brush.verticalGradient(listOf(Color(0xFF3B5BB5), Color(0xFF26307A), Color(0xFF14163F)))),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.goblin_king), contentDescription = null, modifier = Modifier.fillMaxHeight(0.42f))
            GameTitleEmblem()
            Spacer(Modifier.height(14.dp))
            GameText("\u201C${quote.text}\u201D", Modifier.widthIn(max = 620.dp).padding(horizontal = 24.dp), fontSize = 19.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            GameText("\u2014 ${quote.by}", color = Color(0xFFFFD84A), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            val step by rememberInfiniteTransition(label = "loading").animateFloat(0f, 3f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "dots")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { i -> Box(Modifier.size(8.dp).graphicsLayer { alpha = if (step.toInt() == i) 1f else 0.3f }.background(Color(0xFFD8E6F8), CircleShape)) }
            }
        }
    }
}

@Composable
private fun CurtainGates(cur: Curtain, onClosed: () -> Unit, wait: suspend () -> Unit, onOpening: () -> Unit, onOpened: () -> Unit) {
    val close = remember(cur.id) { Animatable(if (cur.shut) 1f else 0f) }
    val crest = remember(cur.id) { Animatable(0f) }
    LaunchedEffect(cur.id) {
        if (!cur.shut) close.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
        launch { crest.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
        delay(120)
        onClosed()
        // Let the new scene build and draw a frame or two behind the gates.
        wait()
        delay(560)
        onOpening()
        launch { crest.animateTo(0f, tween(180)) }
        delay(120)
        close.animateTo(0f, tween(520, easing = LinearOutSlowInEasing))
        onOpened()
    }
    val accent = Color(cur.accent)
    Box(
        Modifier
            .fillMaxSize()
            .noTouch(cur.id),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val k = close.value
            drawRect(Color.Black.copy(alpha = 0.35f * k))
            val half = size.width / 2f
            val shift = (1f - k) * (half + 24f)
            drawDoor(left = -shift, width = half, accent = accent, mirror = false)
            drawDoor(left = half + shift, width = half, accent = accent, mirror = true)
        }
        val s = crest.value
        Column(
            Modifier.graphicsLayer {
                scaleX = 0.6f + 0.4f * s
                scaleY = 0.6f + 0.4f * s
                alpha = s.coerceIn(0f, 1f)
            }.tray(Color(0xFF2B1F16), 18.dp, rim = Gold).padding(horizontal = 34.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .graphicsLayer { rotationZ = (1f - s) * -40f },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(listOf(accent, accent.copy(alpha = 0.55f), DoorDark)))
                    drawCircle(Gold, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f))
                }
                VectorIcon(GameIcon.SWORDS, color = Color(0xFF1C140E), size = 34.dp)
            }
            Spacer(Modifier.height(8.dp))
            GameText(
                cur.title.uppercase(),
                color = GoldLight,
                fontFamily = GameFont,
                fontSize = 30.sp,
                style = TextStyle(shadow = TitleShadow),
                textAlign = TextAlign.Center,
            )
            if (cur.subtitle.isNotBlank()) {
                GameText(
                    cur.subtitle,
                    color = accent,
                    fontSize = 14.sp,
                    style = TextStyle(shadow = LabelShadow),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One wooden gate leaf: vertical planks, iron bands with rivets and a gold seam on the meeting edge. */
private fun DrawScope.drawDoor(left: Float, width: Float, accent: Color, mirror: Boolean) {
    val h = size.height
    drawRect(
        Brush.horizontalGradient(
            if (mirror) listOf(DoorMid, DoorDark) else listOf(DoorDark, DoorMid),
            startX = left, endX = left + width,
        ),
        topLeft = Offset(left, 0f), size = Size(width, h),
    )
    // Planks.
    val plank = 46f
    var x = left + plank
    while (x < left + width - 4f) {
        drawRect(Color(0x66000000), topLeft = Offset(x, 0f), size = Size(3f, h))
        drawRect(DoorLight.copy(alpha = 0.35f), topLeft = Offset(x + 3f, 0f), size = Size(1.5f, h))
        x += plank
    }
    // Iron bands and rivets.
    for (fy in floatArrayOf(0.16f, 0.5f, 0.84f)) {
        val y = h * fy
        drawRect(Iron, topLeft = Offset(left, y - 11f), size = Size(width, 22f))
        drawRect(IronLight.copy(alpha = 0.6f), topLeft = Offset(left, y - 11f), size = Size(width, 3f))
        var rx = left + 24f
        while (rx < left + width - 10f) {
            drawCircle(IronLight, radius = 4.2f, center = Offset(rx, y))
            drawCircle(Color(0x88000000), radius = 4.2f, center = Offset(rx + 1.2f, y + 1.2f), alpha = 0.4f)
            rx += 70f
        }
    }
    // Meeting edge.
    val edge = if (mirror) left else left + width - 7f
    drawRect(Brush.verticalGradient(listOf(Gold, accent, Gold)), topLeft = Offset(edge, 0f), size = Size(7f, h))
}
