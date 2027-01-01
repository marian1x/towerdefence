package com.marian1x.agesofsiege.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.marian1x.agesofsiege.R
import kotlin.math.min
import kotlin.math.sin

/**
 * The name plates of a map. All plates of a frame are collected first; then the important ones take their place and
 * the others step up, shrink to their badge or fade away, so that no name ever covers another one.
 */
internal class MapPlates(font: Typeface?, private val dp: Float) {
    companion object {
        const val MINOR = 0
        const val PLACE = 1
        const val ARMY = 2
        const val CITY = 3
        const val OWN = 4

        private const val INK = 0xFF14142E.toInt()
        const val ALARM = 0xFF8A7A
    }

    private class Plate {
        var key: Any = ""
        var x = 0f
        var y = 0f
        var text = ""
        var badge = ""
        var color = 0
        var rank = 0
        var alarm = false
    }

    /** What is left of a plate from one frame to the next, so that it moves and fades smoothly. */
    private class Seen {
        var alpha = 0f
        var lift = 0f
        var small = false
        var text = ""
        var width = 0f
        var badge = ""
        var badgeWidth = 0f
        var frame = 0
    }

    private val pool = ArrayList<Plate>()
    private val list = ArrayList<Plate>()
    private val seen = HashMap<Any, Seen>()
    private val taken = ArrayList<RectF>()
    private val rects = ArrayList<RectF>()
    private var frame = 0
    private var last = 0L
    private var time = 0f

    private val letters = Paint().apply { isAntiAlias = true; typeface = font; textAlign = Paint.Align.CENTER }
    private val fill = Paint().apply { isAntiAlias = true }
    private val line = Paint().apply { isAntiAlias = true; style = Paint.Style.STROKE }
    private val rect = RectF()
    private val path = Path()

    /** [x],[y] is the point on the screen the plate belongs to; [badge] is a short number in the colour of the owner. */
    fun add(key: Any, x: Float, y: Float, text: String, color: Int, rank: Int, badge: String = "", alarm: Boolean = false) {
        val p = pool.getOrNull(list.size) ?: Plate().also { pool += it }
        p.key = key; p.x = x; p.y = y; p.text = text; p.badge = badge; p.color = color or 0xFF000000.toInt(); p.rank = rank; p.alarm = alarm
        list += p
    }

    private fun size(rank: Int) = (if (rank >= CITY) 12.5f else 11f) * dp

    /** Draws everything that was added since the last call. From [far] away only the names of cities and armies stay. */
    fun draw(canvas: Canvas, far: Boolean) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        time += dt
        frame++
        list.sortWith { a, b -> if (a.rank != b.rank) b.rank - a.rank else if (a.alarm != b.alarm) (if (a.alarm) -1 else 1) else a.key.hashCode().compareTo(b.key.hashCode()) }
        taken.clear()
        val step = min(1f, dt * 9f)
        for ((i, p) in list.withIndex()) {
            val s = seen.getOrPut(p.key) { Seen() }
            s.frame = frame
            letters.textSize = size(p.rank)
            if (s.text != p.text) { s.text = p.text; s.width = letters.measureText(p.text) }
            if (s.badge != p.badge) { s.badge = p.badge; s.badgeWidth = if (p.badge.isEmpty()) 0f else letters.measureText(p.badge) }
            val r = rects.getOrNull(i) ?: RectF().also { rects += it }
            val short = far && p.rank <= PLACE && !p.alarm && p.badge.isNotEmpty()
            var lift = 0f
            var fits = !short && place(p, s, r, false, 0f)
            if (!fits && !short && p.rank >= ARMY) {
                // One step up, over the plate that is in the way.
                lift = height(p) + 3f * dp
                fits = place(p, s, r, false, lift)
            }
            var small = false
            if (!fits && p.badge.isNotEmpty()) {
                lift = 0f
                small = true
                fits = place(p, s, r, true, 0f)
            }
            if (fits) { taken += r; s.small = small }
            s.alpha += ((if (fits) 1f else 0f) - s.alpha) * step
            s.lift = if (s.alpha < 0.1f) lift else s.lift + (lift - s.lift) * step
        }
        // The important ones on top.
        for (i in list.indices.reversed()) {
            val p = list[i]
            val s = seen[p.key] ?: continue
            if (s.alpha > 0.03f) paint(canvas, p, s)
        }
        list.clear()
        if (seen.size > 120 || frame % 240 == 0) seen.values.removeAll { it.frame != frame }
    }

    private fun height(p: Plate) = size(p.rank) * 1.5f

    private fun badgeBox(p: Plate, s: Seen) = if (p.badge.isEmpty()) 0f else maxOf(height(p) + 2f * dp, s.badgeWidth + 9f * dp)

    private fun box(p: Plate, s: Seen, small: Boolean, lift: Float, out: RectF) {
        val h = height(p)
        val w = if (small) badgeBox(p, s) else s.width + 15f * dp + (if (p.badge.isEmpty()) 0f else badgeBox(p, s) - 5f * dp)
        out.set(p.x - w / 2, p.y - h - lift, p.x + w / 2, p.y - lift)
    }

    private fun place(p: Plate, s: Seen, out: RectF, small: Boolean, lift: Float): Boolean {
        box(p, s, small, lift, out)
        // A plate that is there already holds its ground a little: no flicker while the map moves.
        val slack = if (s.alpha > 0.5f && s.small == small) 3f * dp else 0f
        return taken.none { it.left + slack < out.right && out.left + slack < it.right && it.top + slack < out.bottom && out.top + slack < it.bottom }
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun c(shift: Int) = ((a shr shift and 255) + ((b shr shift and 255) - (a shr shift and 255)) * t).toInt() shl shift
        return 0xFF000000.toInt() or c(16) or c(8) or c(0)
    }

    private fun Paint.show(color: Int, alpha: Float) {
        this.color = color
        this.alpha = (255 * alpha).toInt().coerceIn(0, 255)
    }

    private fun write(canvas: Canvas, text: String, x: Float, base: Float, color: Int, alpha: Float) {
        letters.style = Paint.Style.STROKE
        letters.strokeWidth = letters.textSize * 0.2f
        letters.strokeJoin = Paint.Join.ROUND
        letters.show(INK, alpha)
        canvas.drawText(text, x, base + letters.textSize * 0.05f, letters)
        letters.style = Paint.Style.FILL
        letters.show(color, alpha)
        canvas.drawText(text, x, base, letters)
    }

    private fun paint(canvas: Canvas, p: Plate, s: Seen) {
        val a = s.alpha
        val pulse = if (p.alarm) 0.5f + 0.5f * sin(time * 6f) else 0f
        box(p, s, s.small, s.lift, rect)
        letters.textSize = size(p.rank)
        val base = rect.centerY() + letters.textSize * 0.35f
        val own = if (p.alarm) mix(p.color, ALARM, 0.7f) else p.color
        if (!s.small) {
            val r = rect.height() * 0.42f
            // The foot points at the place; a plate that stepped up hangs on a thread.
            fill.show(INK, a * 0.9f)
            path.rewind()
            path.moveTo(p.x - 4.5f * dp, rect.bottom - dp)
            path.lineTo(p.x + 4.5f * dp, rect.bottom - dp)
            path.lineTo(p.x, rect.bottom + 5f * dp)
            path.close()
            canvas.drawPath(path, fill)
            canvas.drawRoundRect(rect, r, r, fill)
            rect.inset(1.2f * dp, 1.2f * dp)
            fill.show(mix(mix(INK, own, 0.22f), 0xFF5A1C22.toInt(), pulse * 0.7f), a * 0.92f)
            canvas.drawRoundRect(rect, r, r, fill)
            line.strokeWidth = (if (p.rank == OWN) 1.6f else 1.1f) * dp
            line.show(own, a * (if (p.rank >= CITY || p.alarm) 0.95f else 0.5f))
            canvas.drawRoundRect(rect, r, r, line)
            rect.inset(-1.2f * dp, -1.2f * dp)
            val badge = if (p.badge.isEmpty()) 0f else badgeBox(p, s) - 5f * dp
            val ink = if (p.alarm) 0xFFFFC2B8.toInt() else if (p.rank >= CITY) mix(own, 0xFFFFFFFF.toInt(), if (p.rank == OWN) 0.25f else 0.72f) else mix(own, 0xFFFFFFFF.toInt(), 0.45f)
            write(canvas, p.text, rect.left + badge + (rect.width() - badge) / 2, base, ink, a)
        }
        if (p.badge.isEmpty()) return
        val w = badgeBox(p, s)
        val left = if (s.small) rect.left else rect.left - 3f * dp
        val h = height(p) / 2 + 1.5f * dp
        val cy = rect.centerY()
        rect.set(left, cy - h, left + w, cy + h)
        fill.show(INK, a)
        canvas.drawRoundRect(rect, h, h, fill)
        rect.inset(1.4f * dp, 1.4f * dp)
        fill.show(mix(own, 0xFF000000.toInt(), 0.18f), a)
        canvas.drawRoundRect(rect, h, h, fill)
        rect.bottom = cy
        fill.show(0xFFFFFFFF.toInt(), a * 0.2f)
        canvas.drawRoundRect(rect, h * 0.8f, h * 0.8f, fill)
        write(canvas, p.badge, left + w / 2, base, 0xFFFFFFFF.toInt(), a)
    }
}

@Composable
internal fun rememberMapPlates(): MapPlates {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    return remember(density) { MapPlates(ResourcesCompat.getFont(context, R.font.lilita_one), density) }
}

/** The one card of a map. It is as tall as what it tells, slides in at the edge and leaves the land free otherwise. */
@Composable
internal fun MapCard(modifier: Modifier = Modifier, rim: Color = PanelBorderSoft, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val come = remember { Animatable(0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, tween(190)) }
    Box(
        modifier.width(256.dp)
            .graphicsLayer { alpha = come.value; translationX = (1f - come.value) * 46.dp.toPx() }
            .tray(Color(0xF0262A63), 14.dp, rim = rim),
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) { content() }
        Box(Modifier.align(Alignment.TopEnd).padding(7.dp)) { RoundButton(icon = GameIcon.CLOSE, onClick = onClose, actionLabel = "Close", size = 27.dp) }
    }
}
