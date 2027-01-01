package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as turned
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.game.UiSound
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------------ Palette

/** The dark line around every button, card and title. */
internal val Ink = Color(0xFF14142E)

internal val PanelBg = Color(0xF52C3373)
internal val PanelBgTop = Color(0xFF46509E)
internal val PanelBgBottom = Color(0xFF2E3577)
internal val PanelLip = Color(0xFF1E2356)
internal val PanelCardBg = Color(0xFF242A60)
internal val PanelBorder = Color(0xFF7683D6)
internal val PanelBorderSoft = Color(0x807683D6)

internal val Gold = Color(0xFFFFC83A)
internal val GoldLight = Color(0xFFFFE070)
internal val GoldDark = Color(0xFFC8730F)
internal val Danger = Color(0xFFFF5B4F)
internal val DangerDark = Color(0xFF8E1C22)
internal val Success = Color(0xFF74E86A)
internal val SuccessDark = Color(0xFF1E7A34)
internal val SteelTop = Color(0xFF6474D2)
internal val SteelBottom = Color(0xFF3E4BA0)
internal val GloryColor = Color(0xFFE3A8FF)
internal val GloryBg = Color(0xFF6A35B8)
internal val TextDim = Color(0xFFC4CCF4)
internal val InkDark = Color(0xFF3A1D04)

/** Lilita One (SIL Open Font License) – chunky display font for titles and numbers. */
internal val GameFont = FontFamily(Font(R.font.lilita_one))

internal val TitleShadow = Shadow(Color(0x99000000), Offset(0f, 5f), 4f)
internal val LabelShadow = Shadow(Color(0xCC14142E), Offset(0f, 3f), 4f)

/**
 * Text of the game. Anything in [GameFont] gets a dark ink outline with a heavier foot, like lettering on a toy
 * box; dark text on gold and plain body text stay as they are.
 */
@Composable
internal fun GameText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    style: TextStyle = LocalTextStyle.current,
) {
    val outlined = fontFamily == GameFont && color != InkDark
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        if (!outlined) modifier else modifier.drawBehind {
            val l = layout ?: return@drawBehind
            val em = l.layoutInput.style.fontSize.toPx()
            val pen = Stroke(width = em * 0.2f, join = StrokeJoin.Round)
            drawText(l, Ink, Offset(0f, em * 0.075f), drawStyle = pen)
            drawText(l, Ink, drawStyle = pen)
        },
        color = color, fontSize = fontSize, fontWeight = fontWeight ?: if (fontFamily == null) FontWeight.Medium else null,
        fontFamily = fontFamily, letterSpacing = letterSpacing, textAlign = textAlign, lineHeight = if (lineHeight == TextUnit.Unspecified && fontSize.isSp) fontSize * 1.32f else lineHeight,
        overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines,
        onTextLayout = { layout = it }, style = style,
    )
}

// ------------------------------------------------------------------ Vector Icon Library

enum class GameIcon {
    STAR, STAR_OUTLINE, LOCK, TROPHY, SWORDS, SHIELD, CROWN, FLAME, SNOWFLAKE, WINGS,
    PLAY, PAUSE, MENU, CLOSE, BACK, GEAR, SCROLL, CALENDAR, USERS, COMPASS,
    ROTATE_LEFT, ROTATE_RIGHT, SKULL, GLORY, CHECK, CHEVRON_RIGHT, BOLT, CASTLE, GEM, CHAT, HAMMER, FOLD,
}

@Composable
internal fun VectorIcon(
    icon: GameIcon,
    color: Color = Color.White,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) {
        // Ink silhouette: the icon stamped around itself, a little lower at the foot.
        if (color != InkDark && color.alpha > 0.6f) {
            val o = this.size.minDimension * 0.055f
            for ((dx, dy) in inkOffsets) translate(dx * o, dy * o) { drawGameIcon(icon, Ink) }
        }
        drawGameIcon(icon, color)
    }
}

private val inkOffsets = listOf(-1f to -1f, 0f to -1.3f, 1f to -1f, -1.3f to 0f, 1.3f to 0f, -1f to 1.2f, 1f to 1.2f, 0f to 1.9f)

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
            drawCircle(Color(0xFF14142E), r * 0.17f, Offset(cx, cy + r * 0.25f))
            drawLine(
                Color(0xFF14142E),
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
            drawCircle(Color(0xFF14142E), r * 0.18f, Offset(cx - r * 0.26f, cy - r * 0.08f))
            drawCircle(Color(0xFF14142E), r * 0.18f, Offset(cx + r * 0.26f, cy - r * 0.08f))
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
        GameIcon.HAMMER -> turned(-40f, Offset(cx, cy)) {
            drawRoundRect(color, Offset(cx - r * 0.15f, cy - r * 0.3f), Size(r * 0.3f, r * 1.3f), CornerRadius(r * 0.12f))
            drawRoundRect(color, Offset(cx - r * 0.72f, cy - r * 0.92f), Size(r * 1.2f, r * 0.62f), CornerRadius(r * 0.14f))
            drawPath(Path().apply {
                moveTo(cx + r * 0.42f, cy - r * 0.92f)
                lineTo(cx + r * 0.98f, cy - r * 0.5f)
                lineTo(cx + r * 0.42f, cy - r * 0.32f)
                close()
            }, color)
        }
        GameIcon.FOLD -> {
            val p = Path().apply {
                moveTo(cx - r * 0.7f, cy - r * 0.3f)
                lineTo(cx, cy + r * 0.42f)
                lineTo(cx + r * 0.7f, cy - r * 0.3f)
            }
            drawPath(p, color, style = Stroke(stroke * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
        GameIcon.CHAT -> {
            drawRoundRect(color, Offset(cx - r * 0.95f, cy - r * 0.8f), Size(r * 1.9f, r * 1.3f), CornerRadius(r * 0.42f))
            drawPath(Path().apply {
                moveTo(cx - r * 0.5f, cy + r * 0.3f)
                lineTo(cx - r * 0.62f, cy + r * 0.95f)
                lineTo(cx + r * 0.16f, cy + r * 0.4f)
                close()
            }, color)
            if (color != Ink) for (i in -1..1) drawCircle(Ink, r * 0.13f, Offset(cx + i * r * 0.46f, cy - r * 0.15f))
        }
        GameIcon.GEM -> {
            val p = Path().apply {
                moveTo(cx - r * 0.55f, cy - r * 0.72f)
                lineTo(cx + r * 0.55f, cy - r * 0.72f)
                lineTo(cx + r * 0.98f, cy - r * 0.14f)
                lineTo(cx, cy + r * 0.92f)
                lineTo(cx - r * 0.98f, cy - r * 0.14f)
                close()
            }
            drawPath(p, color)
            if (color == Ink) return
            // Facets: a light table and a darker right side.
            drawPath(Path().apply {
                moveTo(cx - r * 0.55f, cy - r * 0.72f)
                lineTo(cx + r * 0.55f, cy - r * 0.72f)
                lineTo(cx + r * 0.36f, cy - r * 0.14f)
                lineTo(cx - r * 0.36f, cy - r * 0.14f)
                close()
            }, lerp(color, Color.White, 0.5f))
            drawPath(Path().apply {
                moveTo(cx + r * 0.36f, cy - r * 0.14f)
                lineTo(cx + r * 0.98f, cy - r * 0.14f)
                lineTo(cx, cy + r * 0.92f)
                close()
            }, lerp(color, Ink, 0.32f))
        }
        GameIcon.CASTLE -> {
            drawRect(color, Offset(cx - r * 0.72f, cy - r * 0.25f), Size(r * 1.44f, r * 1.05f))
            for (x in listOf(-0.72f, -0.18f, 0.36f)) {
                drawRect(color, Offset(cx + r * x, cy - r * 0.68f), Size(r * 0.36f, r * 0.46f))
            }
            drawRoundRect(Color(0xFF14142E), Offset(cx - r * 0.22f, cy + r * 0.24f), Size(r * 0.44f, r * 0.58f), CornerRadius(r * 0.22f))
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

/** Colors of a raised surface: sunlit top, face, and the darker lip it stands on. */
internal class Face(val top: Color, val bottom: Color, val lip: Color) {
    companion object {
        val Panel = Face(PanelBgTop, PanelBgBottom, PanelLip)
        val Gold = Face(Color(0xFFFFDC5E), Color(0xFFFFAE26), GoldDark)
        val Blue = Face(Color(0xFF5CB4FF), Color(0xFF2F7DEB), Color(0xFF1A4CA6))
        val Red = Face(Color(0xFFFF7A66), Color(0xFFDE3A36), Color(0xFF8E1C22))
        val Green = Face(Color(0xFF8BE85C), Color(0xFF3DB540), Color(0xFF1E7A34))
        val Purple = Face(Color(0xFFC27BFF), Color(0xFF8A44E0), Color(0xFF552399))
        val Grey = Face(Color(0xFF8088A6), Color(0xFF5E6686), Color(0xFF3D4460))
    }
}

/**
 * A raised cartoon surface: ink outline, glossy face with a light upper half and a highlight in the corner, and a
 * thick lip below. [pressed] sinks the face onto its lip. Content is clipped to the outline.
 */
internal fun Modifier.raised(face: Face, corner: Dp = 12.dp, lip: Dp = 3.dp, pressed: Boolean = false, rim: Color? = null): Modifier =
    clip(RoundedCornerShape(corner)).drawWithCache {
        val line = 1.75.dp.toPx()
        val foot = if (pressed) lip.toPx() * 0.3f else lip.toPx()
        val r = minOf(corner.toPx(), size.minDimension / 2f)
        val inner = (r - line).coerceAtLeast(0f)
        val w = size.width - 2f * line
        val h = size.height - 2f * line - foot
        // Buttons have a hard glint across the middle; big panels fade smoothly.
        val body = if (h < 90.dp.toPx()) Brush.verticalGradient(
            0f to lerp(face.top, Color.White, 0.12f), 0.48f to face.top, 0.52f to lerp(face.top, face.bottom, 0.65f), 1f to face.bottom,
            startY = line, endY = line + h,
        ) else Brush.verticalGradient(listOf(face.top, face.bottom), startY = line, endY = line + h)
        val edge = 1.25.dp.toPx()
        val light = rim ?: lerp(face.top, Color.White, 0.55f)
        val shine = Brush.verticalGradient(0f to light, 0.55f to light.copy(alpha = if (rim == null) 0f else 0.7f), startY = line, endY = line + h)
        onDrawBehind {
            drawRoundRect(Ink, cornerRadius = CornerRadius(r))
            drawRoundRect(face.lip, Offset(line, line), Size(w, h + foot), CornerRadius(inner))
            drawRoundRect(body, Offset(line, line), Size(w, h), CornerRadius(inner))
            drawRoundRect(shine, Offset(line + edge / 2f, line + edge / 2f), Size(w - edge, h - edge), CornerRadius((inner - edge / 2f).coerceAtLeast(0f)), style = Stroke(edge))
        }
    }

/** A shallow tray for list rows and stats: flat [color], ink outline and a thin [rim] in the accent color. */
internal fun Modifier.tray(color: Color, corner: Dp = 10.dp, rim: Color = PanelBorderSoft): Modifier =
    clip(RoundedCornerShape(corner)).drawWithCache {
        val line = 1.5.dp.toPx()
        val r = minOf(corner.toPx(), size.minDimension / 2f)
        onDrawBehind {
            drawRoundRect(Ink, cornerRadius = CornerRadius(r))
            drawRoundRect(color.compositeOver(PanelCardBg), Offset(line, line), Size(size.width - 2 * line, size.height - 2 * line), CornerRadius((r - line).coerceAtLeast(0f)))
            drawRoundRect(
                rim, Offset(line * 1.5f, line * 1.5f), Size(size.width - 3 * line, size.height - 3 * line),
                CornerRadius((r - line * 1.5f).coerceAtLeast(0f)), Stroke(line),
            )
        }
    }

/** Progress and health bar: inked trough, glossy fill. */
@Composable
internal fun GameBar(fraction: Float, face: Face, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    Canvas(modifier.height(height)) {
        val line = 1.5.dp.toPx()
        val r = size.height / 2f
        drawRoundRect(Ink, cornerRadius = CornerRadius(r))
        val h = size.height - 2 * line
        val w = (size.width - 2 * line) * fraction.coerceIn(0f, 1f)
        drawRoundRect(Color(0xFF2A2F5C), Offset(line, line), Size(size.width - 2 * line, h), CornerRadius(h / 2f))
        if (w > 1f) {
            val c = CornerRadius(minOf(h, w) / 2f)
            drawRoundRect(face.bottom, Offset(line, line), Size(w, h), c)
            drawRoundRect(face.top, Offset(line, line), Size(w, h * 0.55f), c)
            if (w > h) drawRoundRect(Color(0x88FFFFFF), Offset(line + h * 0.35f, line + h * 0.14f), Size(w - h * 0.7f, h * 0.18f), CornerRadius(h * 0.09f))
        }
    }
}

/** Raised panel behind HUD groups and dialogs; [accent] colors its inner rim. */
@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    accent: Color = PanelBorder,
    cornerRadius: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val lip = if (cornerRadius >= 14.dp) 4.dp else 2.5.dp
    Box(modifier.raised(Face.Panel, cornerRadius, lip, rim = accent).padding(bottom = lip)) { content() }
}

/** Chunky game button with a press that sinks onto its lip and an optional leading icon. */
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
    val down = pressed && enabled
    val scale by animateFloatAsState(if (down) 0.97f else 1f, tween(80), label = "btnScale")
    val face = when {
        !enabled -> Face.Grey
        primary -> Face.Gold
        danger -> Face.Red
        success -> Face.Green
        else -> Face.Blue
    }
    val textColor = if (enabled) Color.White else Color(0xFFC8CCDC)
    val lip = 4.dp
    Box(
        modifier
            .scale(scale)
            .raised(face, 12.dp, lip, pressed = down)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                UiSound.click()
                onClick()
            }
            .padding(start = 16.dp, end = 16.dp, top = if (down) 12.dp else 9.dp, bottom = if (down) 10.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                VectorIcon(icon, color = textColor, size = 20.dp)
                Spacer(Modifier.width(7.dp))
            }
            GameText(text, fontFamily = GameFont, fontSize = 17.sp, color = textColor, maxLines = 1)
            if (badge != null) {
                Spacer(Modifier.width(7.dp))
                Box(Modifier.raised(Face.Red, 9.dp, 0.dp).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    GameText(badge, fontFamily = GameFont, fontSize = 11.sp, color = Color.White)
                }
            }
        }
    }
}

/** Round HUD button with an icon or a short text (e.g. "2×", "N"). */
@Composable
internal fun RoundButton(
    label: String = "",
    onClick: () -> Unit,
    highlight: Boolean = false,
    actionLabel: String? = null,
    icon: GameIcon? = null,
    size: Dp = 42.dp,
    face: Face? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, tween(80), label = "roundScale")
    val lip = 3.dp
    Box(
        Modifier
            .size(size)
            .scale(scale)
            .raised(face ?: if (highlight) Face.Gold else Face.Panel, size * 0.3f, lip, pressed)
            .clickable(interactionSource = interaction, indication = null, onClickLabel = actionLabel) {
                UiSound.click()
                onClick()
            }
            .padding(bottom = if (pressed) 0.dp else lip),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            VectorIcon(icon, color = Color.White, size = size * 0.54f)
        } else {
            GameText(label, color = Color.White, fontFamily = GameFont, fontSize = 15.sp)
        }
    }
}

/** A picture button with its name below, for the row at the foot of the screen. */
@Composable
internal fun TileButton(icon: GameIcon, label: String, face: Face = Face.Panel, size: Dp = 44.dp, badge: String? = null, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, tween(80), label = "tileScale")
    Column(
        Modifier.scale(scale).clickable(interactionSource = interaction, indication = null, onClickLabel = label) { UiSound.click(); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(horizontal = 2.dp)) {
            Box(Modifier.size(size).raised(face, size * 0.28f, 3.dp, pressed).padding(bottom = 3.dp), contentAlignment = Alignment.Center) {
                VectorIcon(icon, color = Color.White, size = size * 0.56f)
            }
            if (badge != null) Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-4).dp).raised(Face.Red, 8.dp, 0.dp).padding(horizontal = 5.dp, vertical = 1.dp)) {
                GameText(badge, fontFamily = GameFont, fontSize = 10.sp)
            }
        }
        GameText(label, fontFamily = GameFont, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, softWrap = false)
    }
}

/** Compact navigation button (e.g. ARMY, REALM, SPECIALIZE). */
@Composable
internal fun NavButton(
    label: String,
    icon: GameIcon? = null,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(80), label = "navScale")
    Row(
        Modifier
            .scale(scale)
            .raised(if (highlight) Face.Gold else Face.Blue, 10.dp, 3.dp, pressed)
            .clickable(interactionSource = interaction, indication = null) {
                UiSound.click()
                onClick()
            }
            .padding(start = 11.dp, end = 11.dp, top = 6.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            VectorIcon(icon, color = Color.White, size = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        GameText(label, fontFamily = GameFont, fontSize = 14.sp, color = Color.White)
    }
}

/** The game's logo on the main menu. */
@Composable
internal fun GameTitleEmblem(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(54.dp).raised(Face.Red, 15.dp, 4.dp, rim = GoldLight).padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
            VectorIcon(GameIcon.CASTLE, color = GoldLight, size = 34.dp)
        }
        GameText(
            "Ages of Siege", fontFamily = GameFont, fontSize = 40.sp, lineHeight = 44.sp, color = Color(0xFFFFD84A),
            letterSpacing = 0.4.sp, maxLines = 1,
        )
    }
}

/** Thin divider inside dialogs. */
@Composable
internal fun OrnamentalDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.5.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, PanelBorder, PanelBorder, Color.Transparent))),
    )
}
