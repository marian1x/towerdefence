package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.marian1x.agesofsiege.core.Content

/** Stylized isometric illustrations for the procedural tower models, shaded to match the 3D icons. */
@Composable
internal fun NewTowerIcon(id: String, modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = Content.tower(id).name }) {
        val u = size.minDimension / 48f
        fun face(color: Long, vararg points: Pair<Float, Float>) {
            val path = Path()
            for ((index, point) in points.withIndex()) {
                val (x, y) = point
                if (index == 0) path.moveTo(x * u, y * u) else path.lineTo(x * u, y * u)
            }
            path.close()
            drawPath(path, Color(color))
        }

        // Ambient glow matching each tower's theme.
        val aura = when (id) {
            "frost" -> Color(0x446CD8F8)
            "brazier" -> Color(0x48FF8A39)
            "repeater" -> Color(0x389CE8A8)
            else -> Color(0x40FFD66B)
        }
        drawCircle(
            Brush.radialGradient(listOf(aura, Color.Transparent), center = Offset(24f * u, 22f * u), radius = 22f * u),
            radius = 22f * u,
            center = Offset(24f * u, 22f * u),
        )

        // Stone plinth & soft shadow.
        drawOval(Color(0x66000000), Offset(4f * u, 35f * u), Size(40f * u, 11f * u))
        face(0xFF9AA4B5, 6f to 34f, 23f to 26f, 42f to 33f, 25f to 41f)
        face(0xFF4F5C70, 6f to 34f, 25f to 41f, 25f to 46f, 6f to 39f)
        face(0xFF66768C, 25f to 41f, 42f to 33f, 42f to 38f, 25f to 46f)

        when (id) {
            "frost" -> {
                face(0xFF4A6482, 16f to 34f, 18f to 20f, 29f to 20f, 33f to 34f, 25f to 39f)
                face(0xFF288AC0, 14f to 24f, 18f to 30f, 25f to 33f, 32f to 28f, 35f to 18f, 23f to 4f)
                face(0xFF72DFFF, 14f to 24f, 23f to 4f, 24f to 25f, 25f to 33f)
                face(0xFFD9FAFF, 23f to 4f, 35f to 18f, 24f to 25f)
                face(0xFF93ECFF, 9f to 23f, 15f to 26f, 17f to 35f, 11f to 31f)
                face(0xFF66D5F0, 38f to 17f, 39f to 29f, 32f to 34f, 34f to 25f)
                drawCircle(Color(0xEEFFFFFF), 2.2f * u, Offset(23f * u, 7f * u))
            }
            "brazier" -> {
                face(0xFF6A5358, 17f to 36f, 18f to 26f, 30f to 26f, 33f to 34f, 25f to 39f)
                face(0xFFB36B3B, 8f to 21f, 40f to 21f, 35f to 32f, 25f to 36f, 14f to 32f)
                drawOval(Color(0xFFF0B254), Offset(7f * u, 16f * u), Size(34f * u, 13f * u))
                drawOval(Color(0xFF5A2729), Offset(10f * u, 18f * u), Size(28f * u, 8f * u))
                face(0xFFFF7A30, 14f to 23f, 12f to 12f, 21f to 16f, 25f to 3f, 30f to 14f, 36f to 10f, 34f to 24f, 26f to 27f)
                face(0xFFFFE48C, 20f to 24f, 25f to 9f, 31f to 23f, 26f to 26f)
                drawCircle(Color(0xEEFFF7C2), 2f * u, Offset(25f * u, 18f * u))
            }
            "repeater" -> {
                face(0xFF755339, 12f to 34f, 12f to 19f, 23f to 14f, 36f to 19f, 36f to 32f, 24f to 39f)
                face(0xFFC28B54, 12f to 19f, 23f to 14f, 36f to 19f, 25f to 25f)
                face(0xFF5D9476, 14f to 24f, 24f to 29f, 24f to 12f, 33f to 9f, 37f to 17f, 31f to 25f)
                drawLine(Color(0xFFD8E8EE), Offset(7f * u, 12f * u), Offset(38f * u, 23f * u), 4.2f * u, cap = StrokeCap.Round)
                for (i in 0..2) drawLine(
                    Color(0xFFFFE096),
                    Offset((16f + i * 3f) * u, 16f * u),
                    Offset((29f + i * 3f) * u, 6f * u),
                    1.8f * u,
                    cap = StrokeCap.Round,
                )
            }
            "banner" -> {
                drawLine(Color(0xFF6E4A2A), Offset(18f * u, 38f * u), Offset(18f * u, 5f * u), 2.8f * u, cap = StrokeCap.Round)
                drawCircle(Color(0xFFFFD86B), 2.8f * u, Offset(18f * u, 5f * u))
                face(0xFFD1483A, 19f to 7f, 40f to 9f, 37f to 16f, 40f to 23f, 19f to 22f)
                face(0xFFA02E24, 19f to 19f, 39f to 20f, 40f to 23f, 19f to 22f)
                face(0xFFFFD86B, 19f to 13f, 38f to 14f, 37f to 17f, 19f to 16f)
            }
        }
    }
}
