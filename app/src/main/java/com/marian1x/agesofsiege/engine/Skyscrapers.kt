package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.TAU
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.dim
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.mix
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.neon
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.shade
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** The megacity around the field of the last age: storeys of lit windows, neon signs, landing pads and roof gardens. */
internal object Skyscrapers {
    private const val FRAME = 0x6B7AAA
    private const val METAL = 0x8892B4
    private const val DARK = 0x3A4470
    private const val PALE = 0xCCD5EE
    private const val GLASS = 0x2F5E92
    private const val PAVING = 0x8A95BA
    private val hulls = intArrayOf(0x46527C, 0x55487C, 0x3E5A80, 0x5A6690)
    private val signs = intArrayOf(CyberArt.CYAN, CyberArt.MAGENTA, CyberArt.GOLD, CyberArt.MAGENTA, CyberArt.VIOLET)

    private fun MeshBuilder.pane(x0: Float, y0: Float, x1: Float, y1: Float, z: Float, color: Int) =
        quad(V3(x0, y0, z), V3(x1, y0, z), V3(x1, y1, z), V3(x0, y1, z), color)

    private fun windowLight(rnd: Random): Int = when (rnd.nextInt(20)) {
        in 0..9 -> dim(0xFFD890)
        in 10..14 -> dim(0x8FE8FF)
        in 15..16 -> dim(0xFF9AE0)
        else -> neon(0xFFEBC0)
    }

    /** One section of a tower: a dark body, floor lines and rows of windows, about half of them lit. */
    private fun MeshBuilder.facade(w: Float, d: Float, y0: Float, y1: Float, hull: Int, rnd: Random, lit: Float = 0.45f) {
        cbox(w, d, y0, y1, hull, DARK)
        val floors = max(1, ((y1 - y0) / 0.21f).roundToInt())
        val fh = (y1 - y0) / floors
        val line = mix(hull, PALE, 0.32f)
        for (side in 0 until 4) push {
            rotateY(side * TAU / 4f)
            val half = (if (side % 2 == 0) w else d) / 2f
            val z = (if (side % 2 == 0) d else w) / 2f
            // (Nobody ever sees the back of the city.)
            if (side == 2) return@push
            val columns = max(3, (half * 1.84f / 0.17f).roundToInt())
            val cw = half * 1.84f / columns
            for (f in 0 until floors) {
                val y = y0 + f * fh
                pane(-half, y, half, y + fh * 0.15f, z + 0.006f, line)
                var c = 0
                while (c < columns) {
                    val run = min(1 + rnd.nextInt(3), columns - c)
                    val color = if (rnd.nextFloat() < lit) windowLight(rnd) else mix(GLASS, 0x9AD4F0, rnd.nextFloat() * 0.35f)
                    val x = -half * 0.92f + c * cw
                    pane(x + 0.012f, y + fh * 0.27f, x + run * cw - 0.012f, y + fh * 0.88f, z + 0.008f, color)
                    c += run
                }
            }
        }
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
            val x = sx * w / 2f
            val z = sz * d / 2f
            box(x - 0.028f, y0, z - 0.028f, x + 0.028f, y1 + 0.03f, z + 0.028f, FRAME)
        }
    }

    private fun MeshBuilder.roof(w: Float, d: Float, y: Float, rnd: Random) {
        for (i in 0 until 2 + rnd.nextInt(2)) {
            val x = (rnd.nextFloat() - 0.5f) * w * 0.55f
            val z = (rnd.nextFloat() - 0.5f) * d * 0.55f
            val s = 0.07f + rnd.nextFloat() * 0.07f
            box(x - s, y, z - s, x + s, y + s * 1.3f, z + s, METAL, PALE)
        }
    }

    /** A board of light with unreadable glyphs on the front (+z) side. */
    private fun MeshBuilder.sign(x: Float, y: Float, z: Float, w: Float, h: Float, color: Int, second: Int, rnd: Random) {
        box(x - w / 2f, y, z, x + w / 2f, y + h, z + 0.05f, 0x1C2038)
        val e = z + 0.054f
        val f = 0.022f
        pane(x - w / 2f, y, x + w / 2f, y + f, e, neon(color))
        pane(x - w / 2f, y + h - f, x + w / 2f, y + h, e, neon(color))
        pane(x - w / 2f, y, x - w / 2f + f, y + h, e, neon(color))
        pane(x + w / 2f - f, y, x + w / 2f, y + h, e, neon(color))
        val tall = h > w
        val n = max(1, ((if (tall) h / w else w / h) * 1.05f).roundToInt())
        val s = (if (tall) h else w) / n
        for (i in 0 until n) {
            val cx = if (tall) x else x - w / 2f + (i + 0.5f) * s
            val cy = if (tall) y + h - (i + 0.5f) * s else y + h / 2f
            val g = min(s, min(w, h)) * 0.3f
            val c = neon(if (i % 2 == 0) second else color)
            for (q in 0..2) if (rnd.nextFloat() < 0.8f) {
                val yy = cy - g + q * g
                pane(cx - g * (0.5f + rnd.nextFloat() / 2f), yy - 0.014f, cx + g * (0.5f + rnd.nextFloat() / 2f), yy + 0.014f, e + 0.003f, c)
            }
            for (side in listOf(-1f, 1f)) if (rnd.nextFloat() < 0.65f) {
                val xx = cx + side * g * (if (rnd.nextBoolean()) 0.8f else 0f)
                pane(xx - 0.014f, cy - g, xx + 0.014f, cy + g, e + 0.004f, c)
            }
        }
    }

    private fun MeshBuilder.helipad(r: Float, y: Float, light: Int) = push {
        translate(0f, y, 0f)
        prism(12, r * 0.8f, r, -0.07f, 0f, METAL, PAVING)
        ring(r * 0.78f, r * 0.88f, 0.008f, 20, neon(CyberArt.GOLD))
        box(-r * 0.36f, 0f, -r * 0.42f, -r * 0.22f, 0.012f, r * 0.42f, 0xFFFFFF)
        box(r * 0.22f, 0f, -r * 0.42f, r * 0.36f, 0.012f, r * 0.42f, 0xFFFFFF)
        box(-r * 0.22f, 0f, -r * 0.07f, r * 0.22f, 0.012f, r * 0.07f, 0xFFFFFF)
        for (i in 0 until 8) push {
            rotateY(i * TAU / 8f)
            box(r * 0.95f, -0.02f, -0.03f, r * 1.04f, 0.03f, 0.03f, neon(light))
        }
    }

    private fun MeshBuilder.garden(w: Float, d: Float, y: Float, rnd: Random) {
        for (i in 0 until 6) push {
            val s = 0.1f + rnd.nextFloat() * 0.08f
            translate((rnd.nextFloat() - 0.5f) * w * 0.8f, y + s * 0.6f, (rnd.nextFloat() - 0.5f) * d * 0.8f)
            ico(s, mix(0x3FBF86, 0xB8F060, rnd.nextFloat() * 0.35f), 0, jitter = 0.2f, seed = rnd.nextInt(99))
        }
    }

    private fun MeshBuilder.mast(x: Float, y: Float, z: Float, h: Float, light: Int) {
        box(x - 0.016f, y, z - 0.016f, x + 0.016f, y + h, z + 0.016f, PALE)
        box(x - 0.03f, y + h, z - 0.03f, x + 0.03f, y + h + 0.06f, z + 0.03f, neon(light))
    }

    /** One of eight designs, about 1.6 tiles wide and [h] tall. */
    private fun tower(kind: Int, h: Float, rnd: Random) = MeshBuilder().apply {
        val light = signs[rnd.nextInt(signs.size)]
        val second = signs[rnd.nextInt(signs.size)]
        val hull = hulls[rnd.nextInt(hulls.size)]
        cbox(1.9f, 1.9f, 0f, 0.07f, 0x7A86AE, PAVING)
        for (side in 0 until 4) push {
            rotateY(side * TAU / 4f)
            box(-0.8f, 0.07f, 0.88f, 0.8f, 0.085f, 0.91f, neon(light))
        }
        // The street floor is one long row of shop windows.
        fun shops(w: Float, d: Float) {
            cbox(w + 0.06f, d + 0.06f, 0.07f, 0.4f, DARK, METAL)
            for (side in listOf(0, 1, 3)) push {
                rotateY(side * TAU / 4f)
                val half = (if (side == 0) w else d) / 2f
                val z = (if (side == 0) d else w) / 2f + 0.036f
                for (i in -1..1) pane(i * half * 0.62f - half * 0.26f, 0.1f, i * half * 0.62f + half * 0.26f, 0.3f, z, dim(intArrayOf(0xFFC878, 0x8FE8FF, 0xFF9AE0)[rnd.nextInt(3)]))
                box(-half, 0.33f, z, half, 0.37f, z + 0.03f, neon(if (side == 0) light else second))
            }
        }
        when (kind) {
            0 -> { // three setbacks and a spire
                shops(1.4f, 1.4f)
                facade(1.4f, 1.4f, 0.4f, h * 0.45f, hull, rnd)
                facade(1.05f, 1.05f, h * 0.45f, h * 0.78f, hull, rnd)
                facade(0.7f, 0.7f, h * 0.78f, h, shade(hull, 1.25f), rnd, 0.6f)
                sign(0f, h * 0.48f, 0.53f, 0.3f, h * 0.26f, light, second, rnd)
                prism(4, 0.34f, 0.03f, h, h * 1.12f + 0.2f, METAL, angle0 = TAU / 8f)
                mast(0f, h * 1.12f + 0.15f, 0f, 0.5f, light)
            }
            1 -> { // round tower under a landing pad
                shops(1.3f, 1.3f)
                prism(14, 0.66f, 0.56f, 0.4f, h, GLASS, DARK)
                val floors = ((h - 0.4f) / 0.24f).roundToInt()
                for (f in 0 until floors) {
                    val y = 0.4f + (h - 0.4f) * f / floors
                    val r = 0.66f - 0.1f * f / floors
                    prism(14, r + 0.02f, r + 0.02f, y, y + 0.05f, PALE)
                    for (i in 0 until 14) if (rnd.nextFloat() < 0.5f) push {
                        // (Side i of the prism faces this way.)
                        rotateY(-(i + 0.5f) * TAU / 14f + TAU / 4f)
                        val z = r * 0.975f + 0.012f
                        pane(-r * 0.2f, y + 0.07f, r * 0.2f, y + 0.2f, z, windowLight(rnd))
                    }
                }
                helipad(0.78f, h + 0.16f, light)
            }
            2 -> { // twins with sky bridges
                shops(1.5f, 1.1f)
                for (side in listOf(-1f, 1f)) push {
                    translate(side * 0.42f, 0f, side * 0.1f)
                    val top = h * (if (side < 0) 1f else 0.82f)
                    facade(0.56f, 0.95f, 0.4f, top, if (side < 0) hull else hulls[rnd.nextInt(4)], rnd)
                    roof(0.5f, 0.8f, top, rnd)
                    sign(0f, top - h * 0.34f, 0.48f, 0.24f, h * 0.3f, if (side < 0) light else second, light, rnd)
                }
                for (q in listOf(0.38f, 0.62f)) {
                    box(-0.2f, h * q, -0.14f, 0.2f, h * q + 0.16f, 0.14f, METAL)
                    box(-0.2f, h * q + 0.04f, 0.14f, 0.2f, h * q + 0.12f, 0.15f, dim(0x8FE8FF))
                }
                mast(-0.42f, h, -0.2f, 0.6f, light)
            }
            3 -> { // a blade with a slanting roof
                shops(1.2f, 1.1f)
                facade(1.1f, 0.9f, 0.4f, h * 0.9f, hull, rnd, 0.5f)
                val y = h * 0.9f
                tri(-0.55f, y, 0.45f, 0.55f, y, 0.45f, 0.55f, y + 0.6f, 0.45f, hull)
                tri(0.55f, y, -0.45f, -0.55f, y, -0.45f, 0.55f, y + 0.6f, -0.45f, hull)
                quad(V3(-0.55f, y, 0.45f), V3(0.55f, y + 0.6f, 0.45f), V3(0.55f, y + 0.6f, -0.45f), V3(-0.55f, y, -0.45f), 0x35548C)
                quad(V3(0.55f, y, 0.45f), V3(0.55f, y, -0.45f), V3(0.55f, y + 0.6f, -0.45f), V3(0.55f, y + 0.6f, 0.45f), hull)
                push {
                    translate(-0.55f, y, 0.47f)
                    rotateZ(kotlin.math.atan2(0.6f, 1.1f))
                    box(0f, -0.02f, 0f, 1.253f, 0.03f, 0.03f, neon(light))
                }
                sign(0.3f, h * 0.35f, 0.46f, 0.3f, h * 0.48f, light, second, rnd)
            }
            4 -> { // terraces with gardens
                shops(1.6f, 1.6f)
                for (i in 0 until 4) {
                    val w = 1.6f - i * 0.36f
                    val y0 = if (i == 0) 0.4f else 0.1f + h * 0.2f * i
                    val y1 = 0.1f + h * 0.2f * (i + 1)
                    facade(w, w, y0, y1, hull, rnd, 0.55f)
                    for (side in 0 until 4) push {
                        rotateY(side * TAU / 4f)
                        for (k in -2..2) push {
                            translate(k * w * 0.19f, y1 + 0.05f, w * 0.43f)
                            ico(0.1f, mix(0x3FBF86, 0xB8F060, rnd.nextFloat() * 0.35f), 0, jitter = 0.2f, seed = rnd.nextInt(99))
                        }
                    }
                }
                mast(0f, 0.1f + h * 0.8f, 0f, 0.5f, CyberArt.GREEN)
            }
            5 -> { // market hall with a garden on the roof
                shops(1.6f, 1.5f)
                facade(1.5f, 1.4f, 0.4f, 0.95f, hull, rnd, 0.6f)
                garden(1.3f, 1.2f, 0.95f, rnd)
                sign(0f, 1f, 0.55f, 1.1f, 0.34f, light, second, rnd)
                for (x in listOf(-0.45f, 0.45f)) box(x - 0.02f, 0.95f, 0.52f, x + 0.02f, 1.05f, 0.56f, METAL)
            }
            6 -> { // a screen the height of ten storeys
                shops(1.35f, 1.1f)
                facade(1.3f, 1f, 0.4f, h, hull, rnd)
                box(-0.5f, h * 0.5f, 0.5f, 0.5f, h * 0.86f, 0.56f, 0x1C2038)
                // A picture of bars of light: it reads as advertising from afar.
                for (i in 0 until 7) {
                    val y = h * 0.5f + 0.05f + (h * 0.36f - 0.1f) * i / 7f
                    val x = 0.44f * (0.35f + 0.65f * rnd.nextFloat())
                    pane(-0.44f, y, 0.44f, y + h * 0.04f, 0.564f, dim(mix(0x2A4AB0, 0x7A2A8C, i / 6f)))
                    pane(-x, y + 0.01f, x, y + h * 0.026f, 0.568f, dim(if (i % 2 == 0) light else second))
                }
                roof(1.2f, 0.9f, h, rnd)
                helipad(0.42f, h + 0.18f, second)
            }
            else -> { // stacked blocks, turned against each other
                shops(1.25f, 1.25f)
                facade(1.25f, 1.25f, 0.4f, h * 0.5f, hull, rnd)
                push {
                    translate(0.06f, 0f, -0.04f)
                    rotateY(0.5f)
                    facade(0.95f, 0.95f, h * 0.5f + 0.08f, h, shade(hull, 1.2f), rnd, 0.55f)
                    cbox(0.8f, 0.8f, h * 0.5f, h * 0.5f + 0.08f, neon(light))
                    roof(0.8f, 0.8f, h, rnd)
                }
                sign(0f, h * 0.3f, 0.63f, 0.9f, h * 0.15f, light, second, rnd)
                mast(0.06f, h, -0.04f, 0.7f, light)
            }
        }
    }

    class Lot(val x: Float, val z: Float, val r: Float)

    /** Skyscrapers around the field (low on the near side, where they would hide the battle) and where they stand. */
    class City(val blocks: List<MeshBuilder>, val lots: List<Lot>)

    fun city(w: Int, h: Int, seed: Int, detail: Float, free: (Float, Float, Float) -> Boolean): City {
        val rnd = Random(seed * 7 + 5)
        val protos = HashMap<Int, MeshBuilder>()
        val chunks = HashMap<Int, MeshBuilder>()
        val lots = ArrayList<Lot>()
        val step = 2.6f
        var z = -24f
        while (z < h + 12f) {
            var x = -22f
            while (x < w + 22f) {
                // Streets need straight rows: the buildings hardly leave their plots.
                val px = x + (rnd.nextFloat() - 0.5f) * 0.3f
                val pz = z + (rnd.nextFloat() - 0.5f) * 0.3f
                x += step
                val d = max(max(-px, px - w), max(-pz, pz - h))
                val near = pz > h - 1f
                if (d < (if (near) 3f else 2.1f)) continue
                if (rnd.nextFloat() > (if (d > 14f) 0.66f else 0.86f) * (0.6f + 0.4f * detail)) continue
                if (!free(px, pz, 1.25f)) continue
                val low = near || (pz > h * 0.45f && d < 4f)
                val size = if (low) 0 else if (d < 6f) rnd.nextInt(2) else 1 + rnd.nextInt(2)
                val kind = if (low && rnd.nextFloat() < 0.7f) (if (rnd.nextInt(3) > 0) 5 else 4) else rnd.nextInt(8)
                val proto = protos.getOrPut(kind * 4 + size) { tower(kind, 2.2f + size * 1.5f, Random(seed + kind * 31 + size * 7)) }
                val scale = (0.82f + rnd.nextFloat() * 0.3f) * (if (near) 0.7f else 1f + min(d, 16f) * 0.03f)
                val key = ((px + 40f) / 13f).toInt() * 16 + ((pz + 40f) / 13f).toInt()
                // The signs face the field.
                chunks.getOrPut(key) { MeshBuilder() }.stamp(proto, px, 0f, pz, 0f, scale, 0.95f + rnd.nextFloat() * 0.08f)
                lots += Lot(px, pz, 1.1f * scale)
            }
            z += step
        }
        return City(chunks.values.toList(), lots)
    }
}
