package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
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
    CurtainGates(cur, onClosed = { c.curtainClosed(cur.id) }, onOpened = { c.curtainOpened(cur.id) })
}

@Composable
private fun CurtainGates(cur: Curtain, onClosed: () -> Unit, onOpened: () -> Unit) {
    val close = remember(cur.id) { Animatable(0f) }
    val crest = remember(cur.id) { Animatable(0f) }
    LaunchedEffect(cur.id) {
        close.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
        launch { crest.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
        delay(120)
        onClosed()
        // Let the new scene build and draw a frame or two behind the gates.
        withFrameNanos { }
        withFrameNanos { }
        delay(560)
        launch { crest.animateTo(0f, tween(180)) }
        delay(120)
        close.animateTo(0f, tween(520, easing = LinearOutSlowInEasing))
        onOpened()
    }
    val accent = Color(cur.accent)
    Box(
        Modifier
            .fillMaxSize()
            // Swallow every touch while the gates move.
            .pointerInput(cur.id) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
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
            },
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
            Text(
                cur.title.uppercase(),
                color = GoldLight,
                fontFamily = GameFont,
                fontSize = 30.sp,
                style = TextStyle(shadow = TitleShadow),
                textAlign = TextAlign.Center,
            )
            if (cur.subtitle.isNotBlank()) {
                Text(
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
