package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.TAU
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.neon
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The Orbital Ark and the traffic of the last age. (Its buildings are models, tools/blender/era_cyberpunk.py, and the
 * city around them comes from [Skyscrapers].) Drawn with the neon material, where a [neon] color shines by itself.
 */
internal object CyberArt {
    const val CYAN = 0x4FDCFF
    const val MAGENTA = 0xFF5CD6
    const val GOLD = 0xFFC658
    const val VIOLET = 0xA98BFF
    const val GREEN = 0x5CF2B0
    const val ORANGE = 0xFF9A4A
    private const val PEARL = 0xEEF1FC
    private const val SHELL = 0xD3DAF0
    private const val STEEL = 0x8E9CC6
    private const val INDIGO = 0x55609E
    private const val GLASS = 0x7FB6F2
    private const val BRASS = 0xE8B85C

    /** A thin band of light around a prism. */
    private fun MeshBuilder.band(sides: Int, r: Float, y: Float, h: Float, color: Int, angle0: Float = 0f) =
        prism(sides, r, r, y, y + h, neon(color), neon(color), angle0, capBottom = false)

    /** A hoop with a square cross-section that floats around a tower. */
    private fun MeshBuilder.hoop(r: Float, width: Float, y: Float, h: Float, segments: Int, color: Int) {
        val inner = r - width / 2f
        val outer = r + width / 2f
        for (i in 0 until segments) {
            val a0 = i.toFloat() / segments * TAU
            val a1 = (i + 1f) / segments * TAU
            fun at(a: Float, rr: Float, yy: Float) = V3(cos(a) * rr, yy, sin(a) * rr)
            quad(at(a0, outer, y), at(a1, outer, y), at(a1, outer, y + h), at(a0, outer, y + h), color)
            quad(at(a1, inner, y), at(a0, inner, y), at(a0, inner, y + h), at(a1, inner, y + h), color)
            quad(at(a0, inner, y + h), at(a0, outer, y + h), at(a1, outer, y + h), at(a1, inner, y + h), color)
            quad(at(a0, outer, y), at(a0, inner, y), at(a1, inner, y), at(a1, outer, y), color)
        }
    }

    /** A flying car: a drop-shaped cabin with a trail of light. */
    fun flyer(b: MeshBuilder, color: Int) = with(b) {
        cbox(0.22f, 0.5f, -0.05f, 0.05f, PEARL, SHELL)
        cbox(0.17f, 0.24f, 0.05f, 0.13f, GLASS, 0x9ACBFA)
        box(-0.11f, -0.03f, 0.25f, 0.11f, 0.02f, 0.27f, neon(0xFFF6DC))
        box(-0.1f, -0.03f, -0.3f, 0.1f, 0.03f, -0.25f, neon(color))
        tri(-0.09f, 0f, -0.3f, 0.09f, 0f, -0.3f, 0f, 0f, -1.7f, neon(color))
        for (side in listOf(-1f, 1f)) box(side * 0.14f - 0.035f, -0.075f, -0.2f, side * 0.14f + 0.035f, -0.03f, 0.2f, neon(CYAN))
    }

    // ------------------------------------------------------------------ the Orbital Ark

    /** Launch pad and gantry. It stays on the ground when the Ark leaves. */
    fun arkPad(b: MeshBuilder, stage: Int) = with(b) {
        prism(16, 2.35f, 2.2f, 0f, 0.1f, SHELL, PEARL)
        band(16, 2.22f, 0.1f, 0.05f, CYAN)
        prism(16, 1.95f, 1.85f, 0.1f, 0.24f, PEARL, 0xB4BFE4)
        ring(1.5f, 1.62f, 0.245f, 32, neon(GOLD))
        ring(0.95f, 1.02f, 0.245f, 28, neon(CYAN))
        for (i in 0 until 8) push {
            rotateY(i * TAU / 8f)
            box(1.66f, 0.24f, -0.03f, 1.84f, 0.27f, 0.03f, neon(if (i % 2 == 0) CYAN else MAGENTA))
        }
        if (stage < 1) return@with
        for (i in 0 until 4) push {
            rotateY(i * TAU / 4f + TAU / 8f)
            translate(1.62f, 0f, 0f)
            val top = 2.9f + min(stage, 4) * 0.3f
            prism(6, 0.24f, 0.13f, 0.24f, top, PEARL)
            for (y in listOf(0.9f, 1.7f, 2.5f)) band(6, 0.24f - y * 0.036f, y, 0.05f, CYAN)
            prism(6, 0.17f, 0.17f, top, top + 0.08f, BRASS)
            ico(0.14f, neon(MAGENTA), 1, cy = top + 0.2f)
        }
    }

    /** Clamps that hold the hull until lift-off. */
    fun arkClamps(b: MeshBuilder) = with(b) {
        for (i in 0 until 4) push {
            rotateY(i * TAU / 4f + TAU / 8f)
            for (y in listOf(1.5f, 2.6f)) {
                box(0.66f, y, -0.08f, 1.56f, y + 0.14f, 0.08f, SHELL, PEARL)
                box(0.64f, y - 0.03f, -0.12f, 0.76f, y + 0.17f, 0.12f, BRASS)
            }
        }
    }

    /** The Ark itself, growing with every stage: engines and hull, garden dome, star drive. Its base is at y = 0.24. */
    fun arkShip(b: MeshBuilder, stage: Int) = with(b) {
        if (stage < 2) return@with
        for (i in 0 until 5) push {
            if (i > 0) {
                rotateY(i * TAU / 4f)
                translate(0.52f, 0f, 0f)
            }
            prism(10, 0.27f, 0.15f, 0.3f, 0.66f, STEEL, INDIGO)
            prism(10, 0.24f, 0.24f, 0.29f, 0.31f, neon(0x8FE6FF))
        }
        prism(16, 0.82f, 0.96f, 0.62f, 1.1f, PEARL)
        prism(16, 0.96f, 0.8f, 1.1f, 2.0f, PEARL)
        band(16, 0.93f, 1.22f, 0.06f, CYAN)
        prism(16, 0.84f, 0.84f, 1.98f, 2.06f, BRASS)
        prism(16, 0.8f, 0.7f, 2.06f, 2.9f, SHELL)
        for (i in 0 until 8) push {
            rotateY(i * TAU / 8f)
            box(0.735f, 2.18f, -0.045f, 0.81f, 2.78f, 0.045f, neon(0xFFE2A0))
        }
        if (stage < 3) {
            prism(16, 0.7f, 0.7f, 2.9f, 2.96f, BRASS)
            return@with
        }
        // Garden dome: green terraces under glass ribs.
        prism(20, 1.12f, 1.12f, 2.9f, 3.02f, BRASS)
        band(20, 1.13f, 2.94f, 0.04f, GOLD)
        prism(20, 0.98f, 0.9f, 3.02f, 3.2f, 0x4ECB8C, 0x7CEBB0)
        prism(20, 0.62f, 0.5f, 3.2f, 3.42f, 0x5ADB9C, 0x92F5C4)
        for (i in 0 until 10) push {
            rotateY(i * TAU / 10f)
            for (k in 0 until 5) {
                val a0 = k / 5f * TAU / 4f
                val a1 = (k + 1) / 5f * TAU / 4f
                val x0 = cos(a0) * 1.06f
                val x1 = cos(a1) * 1.06f
                val y0 = 3.02f + sin(a0) * 0.92f
                val y1 = 3.02f + sin(a1) * 0.92f
                quad(V3(x0, y0, -0.02f), V3(x0, y0, 0.02f), V3(x1, y1, 0.02f), V3(x1, y1, -0.02f), neon(0x9FE8FF))
            }
        }
        if (stage < 4) return@with
        prism(16, 0.3f, 0.26f, 3.42f, 4.05f, PEARL)
        prism(16, 0.4f, 0.3f, 4.05f, 4.4f, PEARL)
        band(16, 0.4f, 4.07f, 0.05f, MAGENTA)
        cone(16, 0.3f, 4.4f, 5.35f, PEARL)
        ico(0.09f, neon(GOLD), 1, cy = 5.4f)
        // Star drive: four swept wings and the ring they carry.
        for (i in 0 until 4) push {
            rotateY(i * TAU / 4f)
            quad(V3(0.86f, 0.9f, 0f), V3(1.42f, 0.62f, 0f), V3(1.42f, 1.9f, 0f), V3(0.8f, 2.5f, 0f), PEARL)
            box(1.38f, 0.5f, -0.07f, 1.5f, 2.2f, 0.07f, PEARL, BRASS)
            box(1.5f, 0.66f, -0.03f, 1.515f, 2.04f, 0.03f, neon(MAGENTA))
        }
        hoop(1.44f, 0.12f, 1.6f, 0.12f, 36, BRASS)
        hoop(1.44f, 0.135f, 1.64f, 0.04f, 36, neon(MAGENTA))
    }

    /** Engine fire, pointing down from y = 0 with a length of 1. */
    fun arkFlame(b: MeshBuilder) = with(b) {
        for (i in 0 until 5) push {
            if (i > 0) {
                rotateY(i * TAU / 4f)
                translate(0.52f, 0f, 0f)
            }
            prism(10, 0.01f, 0.23f, -0.72f - (if (i == 0) 0.28f else 0f), 0f, 0x5CC8FF, capBottom = false)
            prism(10, 0.01f, 0.14f, -0.5f, 0.01f, 0xFFF4D8, capBottom = false)
        }
    }
}
