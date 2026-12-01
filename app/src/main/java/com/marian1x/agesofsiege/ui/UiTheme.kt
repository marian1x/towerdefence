package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.game.UiSound
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------------ Medieval Palette

internal val PanelBg = Color(0xEC18161E)
internal val PanelBgTop = Color(0xF225212E)
internal val PanelBgBottom = Color(0xF2141219)
internal val PanelCardBg = Color(0xFF24202C)
internal val PanelBorder = Color(0xFF7B623D)
internal val PanelBorderSoft = Color(0x66C7A36B)
internal val PanelInnerHighlight = Color(0x28FFE7B8)

internal val Gold = Color(0xFFFFCA4F)
internal val GoldLight = Color(0xFFFFE594)
internal val GoldDark = Color(0xFFAD7416)
internal val Bronze = Color(0xFF9C7644)
internal val Danger = Color(0xFFFF5E4D)
internal val DangerDark = Color(0xFF7A1F1A)
internal val Success = Color(0xFF6FE08A)
internal val SuccessDark = Color(0xFF1F5E36)
internal val SteelTop = Color(0xFF393E4F)
internal val SteelBottom = Color(0xFF232734)
internal val SteelLedge = Color(0xFF151822)
internal val GloryColor = Color(0xFFC99BFF)
internal val GloryBg = Color(0xF032234C)
internal val TextDim = Color(0xC2EAE2D2)
internal val InkDark = Color(0xFF1C150C)

/** Lilita One (SIL Open Font License) – chunky display font for titles and numbers. */
internal val GameFont = FontFamily(Font(R.font.lilita_one))

internal val TitleShadow = Shadow(Color(0xCC000000), Offset(0f, 3f), 6f)
internal val LabelShadow = Shadow(Color(0xAA000000), Offset(0f, 1.5f), 3f)

// ------------------------------------------------------------------ Vector Icon Library

enum class GameIcon {
    STAR, STAR_OUTLINE, LOCK, TROPHY, SWORDS, SHIELD, CROWN, FLAME, SNOWFLAKE, WINGS,
    PLAY, PAUSE, MENU, CLOSE, BACK, GEAR, SCROLL, CALENDAR, USERS, COMPASS,
    ROTATE_LEFT, ROTATE_RIGHT, SKULL, GLORY, CHECK, CHEVRON_RIGHT, BOLT, CASTLE,
}

@Composable
internal fun VectorIcon(
    icon: GameIcon,
    color: Color = Color.White,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) {
        drawGameIcon(icon, color)
    }
}

internal fun DrawScope.drawGameIcon(icon: GameIcon, color: Color) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val r = minOf(w, h) * 0.44f
    val stroke = minOf(w, h) * 0.11f

    when (icon) {
        GameIcon.STAR, GameIcon.STAR_OUTLINE -> {
            val p = starPath(cx, cy, r, r * 0.46f)
            if (icon == GameIcon.STAR) {
                drawPath(p, color)
                drawPath(p, Color(0x44FFFFFF), style = Stroke(width = stroke * 0.45f, join = StrokeJoin.Round))
            } else {
                drawPath(p, color, style = Stroke(width = stroke * 0.85f, join = StrokeJoin.Round))
            }
        }
        GameIcon.LOCK -> {
            drawArc(
                color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(cx - r * 0.52f, cy - r * 0.88f),
                size = Size(r * 1.04f, r * 0.96f),
                style = Stroke(width = stroke * 1.05f, cap = StrokeCap.Round),
            )
            drawRoundRect(
                color,
                topLeft = Offset(cx - r * 0.72f, cy - r * 0.18f),
                size = Size(r * 1.44f, r * 1.05f),
                cornerRadius = CornerRadius(r * 0.22f),
            )
            drawCircle(Color(0xCC18161E), r * 0.17f, Offset(cx, cy + r * 0.25f))
            drawLine(
                Color(0xCC18161E),
                Offset(cx, cy + r * 0.25f), Offset(cx, cy + r * 0.56f),
                strokeWidth = stroke * 0.8f, cap = StrokeCap.Round,
            )
        }
        GameIcon.TROPHY -> {
            val cup = Path().apply {
                moveTo(cx - r * 0.62f, cy - r * 0.78f)
                lineTo(cx + r * 0.62f, cy - r * 0.78f)
                lineTo(cx + r * 0.44f, cy + r * 0.08f)
                lineTo(cx - r * 0.44f, cy + r * 0.08f)
                close()
            }
            drawPath(cup, color)
            drawArc(
                color, 90f, 180f, false,
                Offset(cx - r * 0.95f, cy - r * 0.65f), Size(r * 0.55f, r * 0.55f),
                style = Stroke(stroke * 0.85f, cap = StrokeCap.Round),
            )
            drawArc(
                color, -90f, 180f, false,
                Offset(cx + r * 0.40f, cy - r * 0.65f), Size(r * 0.55f, r * 0.55f),
                style = Stroke(stroke * 0.85f, cap = StrokeCap.Round),
            )
            drawLine(color, Offset(cx, cy + r * 0.05f), Offset(cx, cy + r * 0.62f), stroke * 1.2f)
            drawRoundRect(color, Offset(cx - r * 0.52f, cy + r * 0.58f), Size(r * 1.04f, r * 0.28f), CornerRadius(r * 0.12f))
        }
        GameIcon.SWORDS -> {
            for (s in listOf(-1f, 1f)) {
                drawLine(color, Offset(cx - s * r * 0.68f, cy + r * 0.68f), Offset(cx + s * r * 0.72f, cy - r * 0.72f), stroke * 1.15f, StrokeCap.Round)
                drawLine(color, Offset(cx - s * r * 0.64f, cy + r * 0.24f), Offset(cx - s * r * 0.24f, cy + r * 0.64f), stroke * 0.95f, StrokeCap.Round)
            }
        }
        GameIcon.SHIELD -> {
            val p = Path().apply {
                moveTo(cx, cy - r * 0.92f)
                lineTo(cx + r * 0.78f, cy - r * 0.58f)
                lineTo(cx + r * 0.68f, cy + r * 0.2f)
                lineTo(cx, cy + r * 0.92f)
                lineTo(cx - r * 0.68f, cy + r * 0.2f)
                lineTo(cx - r * 0.78f, cy - r * 0.58f)
                close()
            }
            drawPath(p, color)
            drawLine(Color(0x55FFFFFF), Offset(cx, cy - r * 0.7f), Offset(cx, cy + r * 0.68f), stroke * 0.6f)
        }
        GameIcon.CROWN -> {
            val p = Path().apply {
                moveTo(cx - r * 0.82f, cy + r * 0.55f)
                lineTo(cx - r * 0.88f, cy - r * 0.42f)
                lineTo(cx - r * 0.35f, cy + r * 0.05f)
                lineTo(cx, cy - r * 0.65f)
                lineTo(cx + r * 0.35f, cy + r * 0.05f)
                lineTo(cx + r * 0.88f, cy - r * 0.42f)
                lineTo(cx + r * 0.82f, cy + r * 0.55f)
                close()
            }
            drawPath(p, color)
            drawRoundRect(color, Offset(cx - r * 0.82f, cy + r * 0.45f), Size(r * 1.64f, r * 0.28f), CornerRadius(r * 0.1f))
        }
        GameIcon.FLAME -> {
            val outer = Path().apply {
                moveTo(cx, cy - r * 0.95f)
                quadraticTo(cx + r * 0.95f, cy - r * 0.1f, cx + r * 0.62f, cy + r * 0.58f)
                quadraticTo(cx + r * 0.32f, cy + r * 0.95f, cx, cy + r * 0.9f)
                quadraticTo(cx - r * 0.32f, cy + r * 0.95f, cx - r * 0.62f, cy + r * 0.58f)
                quadraticTo(cx - r * 0.95f, cy - r * 0.1f, cx, cy - r * 0.95f)
                close()
            }
            drawPath(outer, color)
            val inner = Path().apply {
                moveTo(cx, cy - r * 0.2f)
                quadraticTo(cx + r * 0.4f, cy + r * 0.35f, cx, cy + r * 0.72f)
                quadraticTo(cx - r * 0.4f, cy + r * 0.35f, cx, cy - r * 0.2f)
                close()
            }
            drawPath(inner, Color(0xBBFFF2B0))
        }
        GameIcon.SNOWFLAKE -> {
            for (i in 0 until 3) {
                val a = i * (PI / 3.0)
                val dx = cos(a).toFloat() * r * 0.85f
                val dy = sin(a).toFloat() * r * 0.85f
                drawLine(color, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), stroke * 0.95f, StrokeCap.Round)
            }
            drawCircle(color, r * 0.2f, Offset(cx, cy))
        }
        GameIcon.WINGS -> {
            for (s in listOf(-1f, 1f)) {
                val p = Path().apply {
                    moveTo(cx, cy + r * 0.2f)
                    lineTo(cx + s * r * 0.92f, cy - r * 0.55f)
                    lineTo(cx + s * r * 0.65f, cy + r * 0.22f)
                    lineTo(cx + s * r * 0.32f, cy + r * 0.45f)
                    close()
                }
                drawPath(p, color)
            }
        }
        GameIcon.PLAY -> {
            val p = Path().apply {
                moveTo(cx - r * 0.45f, cy - r * 0.72f)
                lineTo(cx + r * 0.78f, cy)
                lineTo(cx - r * 0.45f, cy + r * 0.72f)
                close()
            }
            drawPath(p, color)
        }
        GameIcon.PAUSE -> {
            drawRoundRect(color, Offset(cx - r * 0.55f, cy - r * 0.68f), Size(r * 0.38f, r * 1.36f), CornerRadius(r * 0.14f))
            drawRoundRect(color, Offset(cx + r * 0.17f, cy - r * 0.68f), Size(r * 0.38f, r * 1.36f), CornerRadius(r * 0.14f))
        }
        GameIcon.MENU -> {
            for (dy in listOf(-0.52f, 0f, 0.52f)) {
                drawLine(color, Offset(cx - r * 0.72f, cy + r * dy), Offset(cx + r * 0.72f, cy + r * dy), stroke * 1.15f, StrokeCap.Round)
            }
        }
        GameIcon.CLOSE -> {
            drawLine(color, Offset(cx - r * 0.58f, cy - r * 0.58f), Offset(cx + r * 0.58f, cy + r * 0.58f), stroke * 1.25f, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.58f, cy - r * 0.58f), Offset(cx - r * 0.58f, cy + r * 0.58f), stroke * 1.25f, StrokeCap.Round)
        }
        GameIcon.BACK -> {
            val p = Path().apply {
                moveTo(cx + r * 0.35f, cy - r * 0.65f)
                lineTo(cx - r * 0.45f, cy)
                lineTo(cx + r * 0.35f, cy + r * 0.65f)
            }
            drawPath(p, color, style = Stroke(stroke * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        GameIcon.CHEVRON_RIGHT -> {
            val p = Path().apply {
                moveTo(cx - r * 0.3f, cy - r * 0.62f)
                lineTo(cx + r * 0.45f, cy)
                lineTo(cx - r * 0.3f, cy + r * 0.62f)
            }
            drawPath(p, color, style = Stroke(stroke * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        GameIcon.GEAR -> {
            for (i in 0 until 8) {
                val a = i * (PI / 4.0)
                val x0 = cx + cos(a).toFloat() * r * 0.52f
                val y0 = cy + sin(a).toFloat() * r * 0.52f
                val x1 = cx + cos(a).toFloat() * r * 0.88f
                val y1 = cy + sin(a).toFloat() * r * 0.88f
                drawLine(color, Offset(x0, y0), Offset(x1, y1), stroke * 1.35f, StrokeCap.Round)
            }
            drawCircle(color, r * 0.58f, Offset(cx, cy), style = Stroke(stroke * 1.45f))
        }
        GameIcon.SCROLL -> {
            drawRoundRect(color, Offset(cx - r * 0.65f, cy - r * 0.78f), Size(r * 1.3f, r * 1.56f), CornerRadius(r * 0.2f), style = Stroke(stroke * 1.0f))
            for (dy in listOf(-0.34f, 0.02f, 0.38f)) {
                drawLine(color, Offset(cx - r * 0.36f, cy + r * dy), Offset(cx + r * 0.36f, cy + r * dy), stroke * 0.9f, StrokeCap.Round)
            }
        }
        GameIcon.CALENDAR -> {
            drawRoundRect(color, Offset(cx - r * 0.72f, cy - r * 0.58f), Size(r * 1.44f, r * 1.34f), CornerRadius(r * 0.18f), style = Stroke(stroke * 1.0f))
            drawLine(color, Offset(cx - r * 0.72f, cy - r * 0.16f), Offset(cx + r * 0.72f, cy - r * 0.16f), stroke * 0.9f)
            drawLine(color, Offset(cx - r * 0.35f, cy - r * 0.84f), Offset(cx - r * 0.35f, cy - r * 0.42f), stroke * 1.0f, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.35f, cy - r * 0.84f), Offset(cx + r * 0.35f, cy - r * 0.42f), stroke * 1.0f, StrokeCap.Round)
            drawCircle(color, r * 0.16f, Offset(cx, cy + r * 0.28f))
        }
        GameIcon.USERS -> {
            drawCircle(color, r * 0.32f, Offset(cx - r * 0.24f, cy - r * 0.38f))
            drawArc(color, 180f, 180f, true, Offset(cx - r * 0.82f, cy + r * 0.06f), Size(r * 1.16f, r * 0.96f))
            drawCircle(color.copy(alpha = 0.75f), r * 0.24f, Offset(cx + r * 0.42f, cy - r * 0.24f))
            drawArc(color.copy(alpha = 0.75f), 180f, 180f, true, Offset(cx + r * 0.02f, cy + r * 0.18f), Size(r * 0.84f, r * 0.72f))
        }
        GameIcon.COMPASS -> {
            drawCircle(color, r * 0.86f, Offset(cx, cy), style = Stroke(stroke * 0.9f))
            val needleN = Path().apply {
                moveTo(cx, cy - r * 0.65f)
                lineTo(cx + r * 0.24f, cy)
                lineTo(cx - r * 0.24f, cy)
                close()
            }
            drawPath(needleN, color)
            val needleS = Path().apply {
                moveTo(cx, cy + r * 0.65f)
                lineTo(cx + r * 0.24f, cy)
                lineTo(cx - r * 0.24f, cy)
                close()
            }
            drawPath(needleS, color.copy(alpha = 0.45f))
        }
        GameIcon.ROTATE_LEFT, GameIcon.ROTATE_RIGHT -> {
            val dir = if (icon == GameIcon.ROTATE_LEFT) -1f else 1f
            drawArc(
                color,
                startAngle = if (dir < 0) -140f else -40f,
                sweepAngle = if (dir < 0) 240f else -240f,
                useCenter = false,
                topLeft = Offset(cx - r * 0.68f, cy - r * 0.68f),
                size = Size(r * 1.36f, r * 1.36f),
                style = Stroke(stroke * 1.15f, cap = StrokeCap.Round),
            )
            val tipX = cx + dir * r * 0.56f
            val tipY = cy - r * 0.46f
            val arrow = Path().apply {
                moveTo(tipX, tipY)
                lineTo(tipX - dir * r * 0.42f, tipY - r * 0.16f)
                lineTo(tipX - dir * r * 0.06f, tipY + r * 0.4f)
                close()
            }
            drawPath(arrow, color)
        }
        GameIcon.SKULL -> {
            drawCircle(color, r * 0.68f, Offset(cx, cy - r * 0.12f))
            drawRoundRect(color, Offset(cx - r * 0.4f, cy + r * 0.34f), Size(r * 0.8f, r * 0.44f), CornerRadius(r * 0.12f))
            drawCircle(Color(0xEE18161E), r * 0.18f, Offset(cx - r * 0.26f, cy - r * 0.08f))
            drawCircle(Color(0xEE18161E), r * 0.18f, Offset(cx + r * 0.26f, cy - r * 0.08f))
        }
        GameIcon.GLORY -> {
            val p = Path().apply {
                moveTo(cx, cy - r * 0.94f)
                lineTo(cx + r * 0.32f, cy - r * 0.32f)
                lineTo(cx + r * 0.94f, cy)
                lineTo(cx + r * 0.32f, cy + r * 0.32f)
                lineTo(cx, cy + r * 0.94f)
                lineTo(cx - r * 0.32f, cy + r * 0.32f)
                lineTo(cx - r * 0.94f, cy)
                lineTo(cx - r * 0.32f, cy - r * 0.32f)
                close()
            }
            drawPath(p, color)
        }
        GameIcon.CHECK -> {
            val p = Path().apply {
                moveTo(cx - r * 0.65f, cy + r * 0.04f)
                lineTo(cx - r * 0.18f, cy + r * 0.54f)
                lineTo(cx + r * 0.72f, cy - r * 0.52f)
            }
            drawPath(p, color, style = Stroke(stroke * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        GameIcon.BOLT -> {
            val p = Path().apply {
                moveTo(cx + r * 0.12f, cy - r * 0.9f)
                lineTo(cx - r * 0.52f, cy + r * 0.08f)
                lineTo(cx - r * 0.02f, cy + r * 0.08f)
                lineTo(cx - r * 0.16f, cy + r * 0.9f)
                lineTo(cx + r * 0.54f, cy - r * 0.1f)
                lineTo(cx + r * 0.04f, cy - r * 0.1f)
                close()
            }
            drawPath(p, color)
        }
        GameIcon.CASTLE -> {
            drawRect(color, Offset(cx - r * 0.72f, cy - r * 0.25f), Size(r * 1.44f, r * 1.05f))
            for (x in listOf(-0.72f, -0.18f, 0.36f)) {
                drawRect(color, Offset(cx + r * x, cy - r * 0.68f), Size(r * 0.36f, r * 0.46f))
            }
            drawRoundRect(Color(0xEE18161E), Offset(cx - r * 0.22f, cy + r * 0.24f), Size(r * 0.44f, r * 0.58f), CornerRadius(r * 0.22f))
        }
    }
}

internal fun starPath(cx: Float, cy: Float, outerR: Float, innerR: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val a = -PI / 2.0 + i * (PI / 5.0)
        val rad = if (i % 2 == 0) outerR else innerR
        val x = cx + cos(a).toFloat() * rad
        val y = cy + sin(a).toFloat() * rad
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

// ------------------------------------------------------------------ Styled Surfaces & Buttons

/** Medieval beveled dark-slate panel with bronze/gold border, top sheen, and ornate corner brackets. */
@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    accent: Color = PanelBorder,
    cornerRadius: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(PanelBgTop, PanelBgBottom)))
            .border(1.2.dp, Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.45f))), shape)
            .drawBehind {
                // Subtle warm inner top bevel line.
                drawLine(
                    PanelInnerHighlight,
                    Offset(size.width * 0.08f, 2f),
                    Offset(size.width * 0.92f, 2f),
                    strokeWidth = 1.5f,
                )
                // Ornate medieval corner rivets & tiny filigree brackets when panel is large enough.
                if (size.width >= 90f && size.height >= 44f) {
                    val m = 5.5f
                    val arm = minOf(10f, size.minDimension * 0.16f)
                    val bracketCol = accent.copy(alpha = 0.65f)
                    val rivetCol = GoldLight.copy(alpha = 0.55f)
                    val corners = listOf(
                        Triple(Offset(m, m), 1f, 1f),
                        Triple(Offset(size.width - m, m), -1f, 1f),
                        Triple(Offset(m, size.height - m), 1f, -1f),
                        Triple(Offset(size.width - m, size.height - m), -1f, -1f),
                    )
                    for ((c, dx, dy) in corners) {
                        drawLine(bracketCol, c, Offset(c.x + dx * arm, c.y), strokeWidth = 1.4f, cap = StrokeCap.Round)
                        drawLine(bracketCol, c, Offset(c.x, c.y + dy * arm), strokeWidth = 1.4f, cap = StrokeCap.Round)
                        drawCircle(rivetCol, 1.7f, Offset(c.x + dx * 2.2f, c.y + dy * 2.2f))
                    }
                }
            },
    ) {
        content()
    }
}

/** Tactile 3D-beveled game button with press spring and optional leading vector icon. */
@Composable
internal fun MenuButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    success: Boolean = false,
    enabled: Boolean = true,
    icon: GameIcon? = null,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.96f else 1f, tween(80), label = "btnScale")
    val shape = RoundedCornerShape(12.dp)

    val topCol = when {
        !enabled -> Color(0xFF34313C)
        primary -> GoldLight
        danger -> Color(0xFFD1483E)
        success -> Color(0xFF42A163)
        else -> SteelTop
    }
    val botCol = when {
        !enabled -> Color(0xFF24212B)
        primary -> Color(0xFFE09E24)
        danger -> Color(0xFF8C251E)
        success -> Color(0xFF256D3F)
        else -> SteelBottom
    }
    val ledgeCol = when {
        !enabled -> Color(0xFF17151C)
        primary -> GoldDark
        danger -> DangerDark
        success -> SuccessDark
        else -> SteelLedge
    }
    val borderCol = when {
        !enabled -> Color(0x33FFFFFF)
        primary -> Color(0xFFFFF2C2)
        danger -> Color(0x88FF9A8E)
        success -> Color(0x889EFFB8)
        else -> PanelBorderSoft
    }
    val textColor = when {
        !enabled -> Color(0x70FFFFFF)
        primary -> InkDark
        else -> Color.White
    }

    Box(
        modifier
            .scale(scale)
            .clip(shape)
            .background(ledgeCol)
            .padding(bottom = if (pressed && enabled) 1.dp else 3.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topCol, botCol)))
            .border(1.dp, borderCol, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                UiSound.click()
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                VectorIcon(icon, color = textColor, size = 18.dp)
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text,
                fontFamily = GameFont,
                fontSize = 17.sp,
                color = textColor,
                maxLines = 1,
                style = if (primary || !enabled) TextStyle.Default else TextStyle(shadow = LabelShadow),
            )
            if (badge != null) {
                Spacer(Modifier.width(7.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (primary) InkDark.copy(alpha = 0.22f) else Gold)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        badge,
                        fontFamily = GameFont,
                        fontSize = 11.sp,
                        color = if (primary) InkDark else InkDark,
                    )
                }
            }
        }
    }
}

/** Circular HUD control button with vector icon or compact text (e.g. "2×", "N"). */
@Composable
internal fun RoundButton(
    label: String = "",
    onClick: () -> Unit,
    highlight: Boolean = false,
    actionLabel: String? = null,
    icon: GameIcon? = null,
    size: Dp = 42.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(80), label = "roundScale")
    val fg = if (highlight) InkDark else Color.White
    Box(
        Modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(if (highlight) GoldDark else SteelLedge)
            .padding(bottom = if (pressed) 1.dp else 2.5.dp)
            .clip(CircleShape)
            .background(
                if (highlight) Brush.verticalGradient(listOf(GoldLight, Gold))
                else Brush.verticalGradient(listOf(PanelBgTop, PanelBgBottom))
            )
            .border(1.2.dp, if (highlight) Color(0xFFFFF2C2) else PanelBorder, CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClickLabel = actionLabel) {
                UiSound.click()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            VectorIcon(icon, color = fg, size = size * 0.46f)
        } else {
            Text(label, color = fg, fontFamily = GameFont, fontSize = 15.sp)
        }
    }
}

/** Compact pill navigation button (e.g. ARMY, REALM, SPECIALIZE). */
@Composable
internal fun NavButton(
    label: String,
    icon: GameIcon? = null,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, tween(80), label = "navScale")
    val shape = RoundedCornerShape(12.dp)
    val fg = if (highlight) InkDark else Color.White
    Row(
        Modifier
            .scale(scale)
            .clip(shape)
            .background(if (highlight) GoldDark else SteelLedge)
            .padding(bottom = if (pressed) 1.dp else 2.dp)
            .clip(shape)
            .background(
                if (highlight) Brush.verticalGradient(listOf(GoldLight, Gold))
                else Brush.verticalGradient(listOf(PanelBgTop, PanelBgBottom))
            )
            .border(1.2.dp, if (highlight) Color(0xFFFFF2C2) else Gold.copy(alpha = 0.65f), shape)
            .clickable(interactionSource = interaction, indication = null) {
                UiSound.click()
                onClick()
            }
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            VectorIcon(icon, color = if (highlight) InkDark else Gold, size = 15.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontFamily = GameFont, fontSize = 14.sp, color = fg)
    }
}

/** Ornamental medieval title crest for the Main Menu. */
@Composable
internal fun GameTitleEmblem(modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp, 12.dp, 22.dp, 22.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFC9443A), Color(0xFF7A1F1A))))
                    .border(2.dp, GoldLight, RoundedCornerShape(12.dp, 12.dp, 22.dp, 22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                VectorIcon(GameIcon.CASTLE, color = GoldLight, size = 24.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "AGES OF SIEGE",
                    fontFamily = GameFont,
                    fontSize = 38.sp,
                    color = GoldLight,
                    style = TextStyle(shadow = Shadow(Color(0xDD000000), Offset(0f, 5f), 10f)),
                )
                Text(
                    "DEFEND  ·  EXPLORE  ·  CONQUER",
                    color = TextDim,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Brush.horizontalGradient(listOf(Gold, Bronze.copy(alpha = 0.6f), Color.Transparent))),
        )
    }
}

/** Ornamental horizontal gold divider inside dialogs. */
@Composable
internal fun OrnamentalDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.5.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, PanelBorder, Gold.copy(alpha = 0.7f), PanelBorder, Color.Transparent))),
    )
}
