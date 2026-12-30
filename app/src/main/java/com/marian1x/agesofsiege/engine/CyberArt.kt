package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.core.TowerSpecialization
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.TAU
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.neon
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The last age: a bright city of white ceramic, glass and gold, traced with light. Everything here is drawn with the
 * renderer's neon material, where a [neon] color shines by itself.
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

    /** The color a structure's lights shine in. */
    fun accent(defId: String): Int = when (defId) {
        "archer" -> CYAN
        "ballista" -> VIOLET
        "catapult" -> MAGENTA
        "frost" -> 0x8AEBFF
        "brazier" -> ORANGE
        "repeater" -> GREEN
        "banner", "house", "keep" -> GOLD
        "lumber" -> GREEN
        "quarry" -> ORANGE
        else -> CYAN
    }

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

    // ------------------------------------------------------------------ towers

    /** Height of the weapon platform. */
    fun headY(defId: String, level: Int): Float = when (defId) {
        "archer" -> 1.02f + 0.06f * level
        "repeater" -> 0.84f + 0.05f * level
        "ballista", "catapult" -> 0.66f + 0.05f * level
        "frost", "brazier", "banner" -> 1.12f + 0.05f * level
        else -> 0.7f + 0.05f * level
    }

    /** Pedestal, body and platform of a tower; support towers include their floating core. */
    fun tower(b: MeshBuilder, defId: String, level: Int, specialization: TowerSpecialization?, trim: Int?) = with(b) {
        val light = accent(defId)
        val deck = headY(defId, level)
        prism(8, 0.49f, 0.45f, 0f, 0.09f, SHELL, PEARL)
        band(8, 0.455f, 0.09f, 0.025f, light)
        val special = when (specialization) {
            TowerSpecialization.POWER -> 0xFF5A4C
            TowerSpecialization.REACH -> 0x4FC8FF
            TowerSpecialization.RAPID -> 0x66F08A
            null -> null
        }
        if (trim != null) hoop(0.47f, 0.05f, 0.12f, 0.035f, 16, trim)
        val floating = defId == "frost" || defId == "brazier" || defId == "banner"
        if (floating) {
            prism(8, 0.36f, 0.2f, 0.1f, 0.42f, PEARL)
            band(8, 0.27f, 0.3f, 0.03f, light)
            // Three fins hold the floating core.
            for (i in 0 until 3) push {
                rotateY(i * TAU / 3f)
                push {
                    translate(0.25f, 0.3f, 0f)
                    rotateZ(-0.22f)
                    box(-0.035f, 0f, -0.05f, 0.035f, deck - 0.42f, 0.05f, PEARL, SHELL)
                    box(0.036f, 0.05f, -0.018f, 0.046f, deck - 0.5f, 0.018f, neon(light))
                }
            }
            when (defId) {
                "frost" -> {
                    ico(0.19f, neon(0x9CF0FF), 1, cy = deck)
                    hoop(0.33f, 0.035f, deck - 0.02f, 0.035f, 20, PEARL)
                    hoop(0.27f, 0.02f, deck + 0.13f, 0.02f, 18, neon(CYAN))
                }
                "brazier" -> {
                    prism(10, 0.12f, 0.3f, deck - 0.2f, deck - 0.02f, BRASS, neon(0xFFD27A))
                    ico(0.17f, neon(0xFFB04A), 1, cy = deck + 0.14f)
                    hoop(0.33f, 0.03f, deck + 0.12f, 0.03f, 20, neon(ORANGE))
                }
                else -> {
                    prism(4, 0.02f, 0.16f, deck - 0.24f, deck + 0.02f, neon(0xFFD98A), angle0 = 0.4f)
                    prism(4, 0.16f, 0.01f, deck + 0.02f, deck + 0.34f, neon(GOLD), angle0 = 0.4f)
                    hoop(0.32f, 0.03f, deck - 0.02f, 0.03f, 20, neon(GOLD))
                    hoop(0.42f, 0.03f, deck + 0.16f, 0.025f, 22, PEARL)
                }
            }
        } else {
            prism(8, 0.37f, 0.25f, 0.1f, deck * 0.62f, PEARL)
            prism(8, 0.25f, 0.23f, deck * 0.62f, deck - 0.12f, GLASS)
            prism(8, 0.24f, 0.39f, deck - 0.12f, deck - 0.02f, SHELL, PEARL)
            band(8, 0.395f, deck - 0.045f, 0.028f, light)
            // Light seams run up the body.
            for (i in 0 until 4) push {
                rotateY(i * TAU / 4f + TAU / 8f)
                push {
                    translate(0.315f, 0.14f, 0f)
                    rotateZ(0.2f)
                    box(-0.012f, 0f, -0.02f, 0.025f, deck * 0.5f, 0.02f, neon(light))
                }
            }
        }
        // Every level past the first adds a ring of light; high levels wear gold.
        for (i in 1 until min(level, 5)) band(8, 0.375f - i * 0.024f, 0.13f + i * 0.075f, 0.022f, if (level >= 4) GOLD else light)
        if (special != null) for (side in listOf(-1f, 1f)) push {
            translate(side * 0.4f, 0.1f, 0.25f)
            prism(6, 0.045f, 0.03f, 0f, 0.4f, PEARL)
            ico(0.065f, neon(special), 0, cy = 0.46f)
        }
    }

    /** The turning weapon on top, pointing along +Z; null for towers without one. */
    fun hasHead(defId: String) = defId != "frost" && defId != "brazier" && defId != "banner" && defId != "wall" && defId != "keep"

    fun head(b: MeshBuilder, defId: String) = with(b) {
        prism(10, 0.17f, 0.14f, -0.02f, 0.08f, INDIGO, STEEL)
        when (defId) {
            "archer" -> {
                cbox(0.27f, 0.3f, 0.08f, 0.25f, PEARL, SHELL)
                for (side in listOf(-1f, 1f)) {
                    box(side * 0.1f - 0.03f, 0.13f, 0.12f, side * 0.1f + 0.03f, 0.2f, 0.46f, STEEL)
                    box(side * 0.1f - 0.034f, 0.126f, 0.4f, side * 0.1f + 0.034f, 0.204f, 0.49f, neon(CYAN))
                }
                box(-0.05f, 0.25f, -0.1f, 0.05f, 0.29f, 0.12f, neon(CYAN))
            }
            "ballista" -> {
                cbox(0.26f, 0.42f, 0.08f, 0.23f, PEARL, SHELL)
                for (side in listOf(-1f, 1f)) {
                    box(side * 0.075f - 0.03f, 0.2f, -0.24f, side * 0.075f + 0.03f, 0.3f, 0.7f, INDIGO, STEEL)
                    box(side * 0.043f - 0.006f, 0.22f, -0.1f, side * 0.043f + 0.006f, 0.28f, 0.7f, neon(VIOLET))
                }
                for (k in 0..2) box(-0.115f, 0.185f, k * 0.24f, 0.115f, 0.315f, k * 0.24f + 0.045f, PEARL)
            }
            "catapult" -> {
                cbox(0.4f, 0.34f, 0.08f, 0.24f, PEARL, SHELL)
                push {
                    translate(0f, 0.24f, 0.02f)
                    rotateX(0.85f)
                    prism(10, 0.13f, 0.15f, -0.08f, 0.42f, PEARL, INDIGO)
                    prism(10, 0.155f, 0.155f, 0.12f, 0.17f, BRASS)
                    prism(10, 0.158f, 0.158f, 0.37f, 0.42f, neon(MAGENTA))
                    ico(0.105f, neon(0xFF8AE6), 1, cy = 0.42f)
                }
            }
            "repeater" -> {
                cbox(0.34f, 0.26f, 0.08f, 0.34f, PEARL, SHELL)
                for (x in listOf(-0.1f, 0f, 0.1f)) for (y in listOf(0.15f, 0.26f)) push {
                    translate(x, y, 0.1f)
                    rotateX(TAU / 4f)
                    prism(6, 0.04f, 0.036f, 0f, 0.26f, STEEL, neon(GREEN))
                }
                for (side in listOf(-1f, 1f)) box(side * 0.17f - 0.02f, 0.12f, -0.1f, side * 0.17f + 0.02f, 0.3f, 0.06f, neon(GREEN))
            }
            else -> {
                cbox(0.28f, 0.3f, 0.08f, 0.24f, PEARL, SHELL)
                box(-0.05f, 0.12f, 0.12f, 0.05f, 0.21f, 0.48f, STEEL)
                box(-0.055f, 0.115f, 0.44f, 0.055f, 0.215f, 0.5f, neon(CYAN))
            }
        }
    }

    // ------------------------------------------------------------------ walls and buildings

    /** Two pylons with a pane of light between them; neighbours join into one long shield. */
    fun wall(b: MeshBuilder, trim: Int?) = with(b) {
        cbox(1f, 0.34f, 0f, 0.14f, SHELL, PEARL)
        for (side in listOf(-1f, 1f)) push {
            translate(side * 0.42f, 0f, 0f)
            cbox(0.16f, 0.26f, 0.1f, 0.62f, PEARL, trim ?: BRASS)
            box(-0.03f, 0.2f, 0.131f, 0.03f, 0.54f, 0.137f, neon(CYAN))
        }
        box(-0.34f, 0.16f, -0.03f, 0.34f, 0.55f, 0.03f, 0x6FCBF4)
        box(-0.34f, 0.5f, -0.04f, 0.34f, 0.55f, 0.04f, neon(CYAN))
        box(-0.34f, 0.16f, -0.04f, 0.34f, 0.2f, 0.04f, neon(CYAN))
    }

    fun building(b: MeshBuilder, defId: String, level: Int, trim: Int?) = with(b) {
        val light = accent(defId)
        val grow = 0.13f * (level - 1)
        prism(8, 0.5f, 0.47f, 0f, 0.07f, SHELL, PEARL)
        band(8, 0.475f, 0.07f, 0.02f, trim ?: light)
        when (defId) {
            "house" -> {
                // Credit Core: stacked round floors under a glass dome with a golden heart.
                for (i in 0..min(level, 3)) {
                    val r = 0.37f - i * 0.03f
                    prism(12, r, r, 0.08f + i * 0.15f, 0.19f + i * 0.15f, PEARL)
                    band(12, r - 0.02f, 0.19f + i * 0.15f, 0.04f, if (i % 2 == 0) GOLD else CYAN)
                }
                val top = 0.23f + min(level, 3) * 0.15f
                prism(12, 0.29f, 0.22f, top, top + 0.12f, GLASS)
                prism(12, 0.22f, 0.05f, top + 0.12f, top + 0.22f, 0x9ACBFA)
                prism(12, 0.13f, 0.13f, top + 0.3f, top + 0.34f, neon(GOLD))
            }
            "lumber" -> {
                // Synth-Carbon Lab: three growing tanks.
                for ((i, p) in listOf(-0.2f to -0.1f, 0.2f to -0.1f, 0f to 0.2f).withIndex()) push {
                    translate(p.first, 0f, p.second)
                    val h = 0.44f + grow + i * 0.06f
                    prism(10, 0.17f, 0.17f, 0.07f, 0.16f, PEARL)
                    prism(10, 0.135f, 0.135f, 0.16f, h, neon(0x46D89A))
                    prism(10, 0.17f, 0.12f, h, h + 0.12f, PEARL, SHELL)
                    for (k in 0..2) push {
                        rotateY(k * TAU / 3f)
                        box(0.13f, 0.16f, -0.02f, 0.165f, h, 0.02f, SHELL)
                    }
                }
            }
            "quarry" -> {
                // Nanite Extractor: a drill of light between four legs.
                val h = 0.75f + grow
                for (i in 0 until 4) push {
                    rotateY(i * TAU / 4f + TAU / 8f)
                    translate(0.36f, 0.06f, 0f)
                    rotateZ(0.32f)
                    box(-0.04f, 0f, -0.045f, 0.04f, h - 0.12f, 0.045f, PEARL, SHELL)
                }
                prism(8, 0.2f, 0.17f, h - 0.17f, h, PEARL, BRASS)
                prism(6, 0.02f, 0.11f, 0.05f, h - 0.17f, neon(ORANGE))
                hoop(0.24f, 0.04f, h * 0.45f, 0.04f, 16, neon(0xFFC07A))
            }
            else -> {
                // Cyber-Forge: a hangar with a bright gate and landing lights.
                cbox(0.78f, 0.7f, 0.07f, 0.4f + grow, PEARL, SHELL)
                push {
                    translate(0f, 0.4f + grow, 0f)
                    prism(4, 0.5f, 0.32f, 0f, 0.16f, GLASS, 0x9ACBFA, angle0 = TAU / 8f)
                }
                box(-0.22f, 0.07f, 0.35f, 0.22f, 0.34f, 0.362f, neon(CYAN))
                box(-0.18f, 0.07f, 0.362f, 0.18f, 0.3f, 0.37f, INDIGO)
                for (side in listOf(-1f, 1f)) push {
                    translate(side * 0.4f, 0f, 0.36f)
                    prism(6, 0.05f, 0.035f, 0.05f, 0.62f + grow, PEARL)
                    ico(0.06f, neon(MAGENTA), 0, cy = 0.67f + grow)
                }
            }
        }
    }

    // ------------------------------------------------------------------ keep

    /** The Citadel: four glass-tipped spires around a white needle with floating halos. */
    fun keep(b: MeshBuilder, level: Int, trim: Int?) = with(b) {
        val rise = 0.12f * (level - 1)
        prism(8, 1.16f, 1.08f, 0f, 0.1f, SHELL, PEARL, TAU / 16f)
        band(8, 1.09f, 0.1f, 0.035f, trim ?: CYAN, TAU / 16f)
        prism(8, 1.02f, 0.94f, 0.13f, 0.26f, PEARL, SHELL, TAU / 16f)
        for (i in 0 until 4) push {
            rotateY(i * TAU / 4f + TAU / 8f)
            translate(0.86f, 0f, 0f)
            val top = 1.25f + rise + (if (i % 2 == 0) 0.18f else 0f)
            prism(8, 0.25f, 0.17f, 0.2f, top, PEARL)
            for (y in listOf(0.5f, 0.8f, 1.1f)) if (y < top - 0.1f) band(8, 0.235f - y * 0.035f, y, 0.035f, CYAN)
            prism(8, 0.18f, 0.22f, top, top + 0.07f, BRASS)
            prism(8, 0.17f, 0.1f, top + 0.07f, top + 0.32f, neon(0x5FC4F5))
            prism(8, 0.1f, 0.01f, top + 0.32f, top + 0.62f, PEARL)
        }
        // Bridges between the spires and the needle.
        for (i in 0 until 4) push {
            rotateY(i * TAU / 4f + TAU / 8f)
            box(0.3f, 0.74f, -0.05f, 0.82f, 0.82f, 0.05f, PEARL, neon(CYAN))
        }
        prism(12, 0.58f, 0.44f, 0.2f, 1.2f + rise, PEARL)
        band(12, 0.545f, 0.5f, 0.04f, trim ?: GOLD)
        band(12, 0.5f, 0.86f, 0.04f, CYAN)
        prism(12, 0.5f, 0.5f, 1.2f + rise, 1.28f + rise, BRASS)
        prism(12, 0.42f, 0.36f, 1.28f + rise, 1.75f + rise, neon(0x4FB4EE))
        for (i in 0 until 6) push {
            rotateY(i * TAU / 6f)
            box(0.37f, 1.26f + rise, -0.03f, 0.44f, 1.76f + rise, 0.03f, PEARL)
        }
        prism(12, 0.42f, 0.3f, 1.75f + rise, 1.95f + rise, PEARL)
        prism(12, 0.22f, 0.012f, 1.95f + rise, 3.1f + rise, PEARL)
        hoop(0.72f, 0.07f, 1.98f + rise, 0.05f, 28, trim ?: BRASS)
        hoop(0.72f, 0.035f, 2.035f + rise, 0.02f, 28, neon(GOLD))
        hoop(0.46f, 0.045f, 2.36f + rise, 0.04f, 24, neon(MAGENTA))
        ico(0.1f, neon(0xFFF2C8), 1, cy = 3.16f + rise)
        // The gate.
        box(-0.24f, 0.14f, 0.86f, 0.24f, 0.62f, 1.0f, PEARL, BRASS)
        box(-0.16f, 0.14f, 1.0f, 0.16f, 0.53f, 1.012f, neon(CYAN))
        box(-0.12f, 0.14f, 1.012f, 0.12f, 0.49f, 1.02f, INDIGO)
    }

    // ------------------------------------------------------------------ the city around the field

    private val lights = intArrayOf(CYAN, CYAN, MAGENTA, GOLD, VIOLET)

    /** Rows of lit windows on all four sides of a block. */
    private fun MeshBuilder.windows(w: Float, d: Float, y0: Float, y1: Float, columns: Int, color: Int) {
        for (i in 0 until columns) {
            val f = (i + 0.5f) / columns - 0.5f
            val x = f * w * 0.88f
            val z = f * d * 0.88f
            val s = 0.022f + w * 0.012f
            box(x - s, y0, d / 2f, x + s, y1, d / 2f + 0.012f, neon(color))
            box(-w / 2f - 0.012f, y0, z - s, -w / 2f, y1, z + s, neon(color))
            box(w / 2f, y0, z - s, w / 2f + 0.012f, y1, z + s, neon(color))
        }
    }

    /** One of eight skyscraper designs, about 1.6 tiles wide and [h] tall. */
    private fun skyscraper(kind: Int, h: Float, rnd: Random) = MeshBuilder().apply {
        val light = lights[rnd.nextInt(lights.size)]
        val shell = listOf(PEARL, SHELL, 0xC4CBEE, 0xB9D3F4)[rnd.nextInt(4)]
        cbox(1.9f, 1.9f, 0f, 0.1f, 0xA9B4DC, 0xC3CCEC)
        when (kind) {
            0 -> { // setbacks
                val steps = 3
                for (i in 0 until steps) {
                    val w = 1.4f - i * 0.34f
                    val y0 = 0.1f + h * i / steps
                    val y1 = 0.1f + h * (i + 1) / steps
                    cbox(w, w, y0, y1, if (i == 1) GLASS else shell, PEARL)
                    windows(w, w, y0 + 0.1f, y1 - 0.12f, 4 - i, light)
                }
                prism(6, 0.09f, 0.01f, h + 0.1f, h * 1.25f + 0.2f, BRASS)
            }
            1 -> { // round tower with lit floors
                prism(14, 0.72f, 0.56f, 0.1f, h, shell, PEARL)
                val floors = max(3, (h / 0.55f).toInt())
                for (i in 1 until floors) band(14, 0.73f - 0.16f * i / floors, 0.1f + h * i / floors, 0.05f, light)
                prism(14, 0.62f, 0.62f, h, h + 0.08f, BRASS)
                prism(14, 0.42f, 0.1f, h + 0.08f, h + 0.5f, neon(0x5FBDF0))
            }
            2 -> { // twin blades with a sky bridge
                for (side in listOf(-1f, 1f)) push {
                    translate(side * 0.42f, 0f, side * 0.12f)
                    val top = h * (if (side < 0) 1f else 0.82f)
                    cbox(0.5f, 1.05f, 0.1f, top, shell, PEARL)
                    windows(0.5f, 1.05f, 0.25f, top - 0.15f, 3, light)
                    box(-0.26f, top, -0.53f, 0.26f, top + 0.05f, 0.53f, neon(light))
                }
                box(-0.3f, h * 0.55f, -0.16f, 0.3f, h * 0.55f + 0.18f, 0.16f, GLASS, neon(CYAN))
            }
            3 -> { // hexagonal spire with a halo
                prism(6, 0.78f, 0.5f, 0.1f, h * 0.6f, shell)
                prism(6, 0.5f, 0.34f, h * 0.6f, h * 0.9f, GLASS)
                prism(6, 0.34f, 0.02f, h * 0.9f, h * 1.3f, PEARL)
                band(6, 0.62f, h * 0.35f, 0.07f, light)
                hoop(0.75f, 0.08f, h * 0.95f, 0.07f, 22, neon(light))
            }
            4 -> { // arcology: terraces with gardens
                for (i in 0 until 4) {
                    val w = 1.6f - i * 0.36f
                    val y = 0.1f + h * 0.2f * i
                    cbox(w, w, y, y + h * 0.2f - 0.05f, shell, PEARL)
                    cbox(w * 0.97f, w * 0.97f, y + h * 0.2f - 0.05f, y + h * 0.2f, 0x58D8A4, 0x74E8B4)
                    windows(w, w, y + 0.06f, y + h * 0.2f - 0.1f, 6 - i, GOLD)
                }
            }
            5 -> { // dome
                prism(16, 0.86f, 0.86f, 0.1f, 0.42f, shell, PEARL)
                band(16, 0.865f, 0.22f, 0.07f, light)
                prism(16, 0.78f, 0.62f, 0.42f, 0.78f, GLASS)
                prism(16, 0.62f, 0.32f, 0.78f, 1.02f, 0x9ACBFA)
                prism(16, 0.32f, 0.02f, 1.02f, 1.12f, PEARL)
            }
            6 -> { // leaning sail
                for (i in 0 until 6) {
                    val y0 = 0.1f + h * i / 6f
                    push {
                        translate(0.07f * i, 0f, 0f)
                        cbox(1.15f - i * 0.12f, 0.6f, y0, y0 + h / 6f, if (i % 2 == 0) shell else GLASS, PEARL)
                        box(-0.4f + i * 0.04f, y0 + h / 6f - 0.06f, 0.3f, 0.4f - i * 0.04f, y0 + h / 6f - 0.01f, 0.315f, neon(light))
                    }
                }
            }
            else -> { // cube stack with a sign
                cbox(1.25f, 1.25f, 0.1f, h * 0.5f, shell, PEARL)
                windows(1.25f, 1.25f, 0.2f, h * 0.5f - 0.1f, 5, CYAN)
                push {
                    translate(0.1f, 0f, -0.05f)
                    rotateY(0.5f)
                    cbox(0.95f, 0.95f, h * 0.5f, h, GLASS, PEARL)
                }
                push {
                    translate(-0.3f, h * 0.55f, 0.66f)
                    box(-0.34f, 0f, 0f, 0.34f, h * 0.26f, 0.05f, neon(light), PEARL)
                    box(-0.26f, h * 0.05f, 0.05f, 0.26f, h * 0.08f, 0.06f, PEARL)
                    box(-0.26f, h * 0.13f, 0.05f, 0.12f, h * 0.16f, 0.06f, PEARL)
                }
            }
        }
    }

    class Lot(val x: Float, val z: Float, val r: Float)

    /** Skyscrapers around the field (low on the near side, where they would hide the battle) and where they stand. */
    class City(val blocks: List<MeshBuilder>, val lots: List<Lot>)

    fun city(w: Int, h: Int, seed: Int, detail: Float, free: (Float, Float, Float) -> Boolean): City {
        val rnd = Random(seed * 7 + 5)
        val protos = List(8) { k -> List(3) { s -> skyscraper(k, 2.2f + s * 1.5f, Random(seed + k * 31 + s * 7)) } }
        val chunks = HashMap<Int, MeshBuilder>()
        val lots = ArrayList<Lot>()
        val step = 2.6f
        var z = -26f
        while (z < h + 12f) {
            var x = -24f
            while (x < w + 24f) {
                val px = x + (rnd.nextFloat() - 0.5f) * 0.9f
                val pz = z + (rnd.nextFloat() - 0.5f) * 0.9f
                x += step
                val d = max(max(-px, px - w), max(-pz, pz - h))
                val near = pz > h - 1f
                if (d < (if (near) 3f else 2.1f)) continue
                if (rnd.nextFloat() > (if (d > 14f) 0.62f else 0.8f) * (0.6f + 0.4f * detail)) continue
                if (!free(px, pz, 1.25f)) continue
                val low = near || (pz > h * 0.45f && d < 4f)
                val size = if (low) 0 else if (d < 6f) rnd.nextInt(2) else 1 + rnd.nextInt(2)
                val kind = if (low && rnd.nextFloat() < 0.6f) (if (rnd.nextBoolean()) 5 else 4) else rnd.nextInt(8)
                val scale = (0.82f + rnd.nextFloat() * 0.3f) * (if (near) 0.7f else 1f + min(d, 16f) * 0.03f)
                val key = ((px + 40f) / 13f).toInt() * 16 + ((pz + 40f) / 13f).toInt()
                chunks.getOrPut(key) { MeshBuilder() }.stamp(protos[kind][size], px, 0f, pz, rnd.nextInt(4) * TAU / 4f, scale, 0.95f + rnd.nextFloat() * 0.08f)
                lots += Lot(px, pz, 1.1f * scale)
            }
            z += step
        }
        return City(chunks.values.toList(), lots)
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
