package com.marian1x.agesofsiege.engine

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws a small picture of a mesh on the CPU, seen from the same angle as the pre-rendered building icons. */
internal object MeshIcon {
    private const val YAW = 0.55f
    private const val PITCH = 0.5f
    private const val SAMPLES = 2

    fun render(size: Int, build: MeshBuilder.() -> Unit): Bitmap {
        val b = MeshBuilder().apply(build)
        val n = size * SAMPLES
        val cy = cos(YAW); val sy = sin(YAW)
        val cp = cos(PITCH); val sp = sin(PITCH)
        // Camera space: x right, y up, z towards the viewer.
        val p = FloatArray(b.vertexCount * 3)
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until b.vertexCount) {
            val x = b.positions[i * 3]; val y = b.positions[i * 3 + 1]; val z = b.positions[i * 3 + 2]
            val rx = x * cy - z * sy
            val rz = x * sy + z * cy
            p[i * 3] = rx
            p[i * 3 + 1] = y * cp - rz * sp
            p[i * 3 + 2] = y * sp + rz * cp
            minX = min(minX, p[i * 3]); maxX = max(maxX, p[i * 3])
            minY = min(minY, p[i * 3 + 1]); maxY = max(maxY, p[i * 3 + 1])
        }
        val scale = n * 0.92f / max(maxX - minX, maxY - minY).coerceAtLeast(1e-3f)
        val midX = (minX + maxX) / 2f
        val midY = (minY + maxY) / 2f
        val color = IntArray(n * n)
        val depth = FloatArray(n * n) { -Float.MAX_VALUE }
        for (t in 0 until b.vertexCount / 3) {
            val i = t * 3
            val x0 = n / 2f + (p[i * 3] - midX) * scale; val y0 = n / 2f - (p[i * 3 + 1] - midY) * scale
            val x1 = n / 2f + (p[i * 3 + 3] - midX) * scale; val y1 = n / 2f - (p[i * 3 + 4] - midY) * scale
            val x2 = n / 2f + (p[i * 3 + 6] - midX) * scale; val y2 = n / 2f - (p[i * 3 + 7] - midY) * scale
            val area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
            if (area > -1e-4f && area < 1e-4f) continue
            val paint = paint(b, i)
            for (py in max(0, floor(min(y0, min(y1, y2))).toInt())..min(n - 1, ceil(max(y0, max(y1, y2))).toInt())) {
                for (px in max(0, floor(min(x0, min(x1, x2))).toInt())..min(n - 1, ceil(max(x0, max(x1, x2))).toInt())) {
                    val fx = px + 0.5f; val fy = py + 0.5f
                    val w1 = ((fx - x0) * (y2 - y0) - (x2 - x0) * (fy - y0)) / area
                    val w2 = ((x1 - x0) * (fy - y0) - (fx - x0) * (y1 - y0)) / area
                    if (w1 < 0f || w2 < 0f || w1 + w2 > 1f) continue
                    val z = p[i * 3 + 2] * (1f - w1 - w2) + p[i * 3 + 5] * w1 + p[i * 3 + 8] * w2
                    val at = py * n + px
                    if (z <= depth[at]) continue
                    depth[at] = z
                    color[at] = paint
                }
            }
        }
        return Bitmap.createBitmap(shrink(color, n, size), size, size, Bitmap.Config.ARGB_8888)
    }

    /** Flat light from the upper left; neon colors keep their full strength. */
    private fun paint(b: MeshBuilder, i: Int): Int {
        val c = b.colors[i]
        if (c and MeshBuilder.NEON != 0) return OPAQUE or MeshBuilder.mix(c and RGB, 0xFFFFFF, 0.15f)
        val nx = b.normals[i * 3]; val ny = b.normals[i * 3 + 1]; val nz = b.normals[i * 3 + 2]
        // Faces may be wound either way: light the side that is seen.
        val seen = if (nx * sin(YAW) * cos(PITCH) + ny * sin(PITCH) + nz * cos(YAW) * cos(PITCH) < 0f) -1f else 1f
        val light = 0.84f + 0.26f * seen * (-0.45f * nx + 0.8f * ny + 0.3f * nz)
        return OPAQUE or (MeshBuilder.shade(c, light) and RGB)
    }

    private fun shrink(src: IntArray, n: Int, size: Int) = IntArray(size * size) { at ->
        val x = at % size * SAMPLES
        val y = at / size * SAMPLES
        var a = 0; var r = 0; var g = 0; var b = 0
        for (dy in 0 until SAMPLES) for (dx in 0 until SAMPLES) {
            val c = src[(y + dy) * n + x + dx]
            if (c == 0) continue
            a++
            r += c shr 16 and 0xff; g += c shr 8 and 0xff; b += c and 0xff
        }
        if (a == 0) 0 else (255 * a / (SAMPLES * SAMPLES) shl 24) or (r / a shl 16) or (g / a shl 8) or b / a
    }

    private const val RGB = 0xFFFFFF
    private const val OPAQUE = 0xFF shl 24
}
