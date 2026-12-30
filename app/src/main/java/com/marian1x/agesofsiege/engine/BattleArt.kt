package com.marian1x.agesofsiege.engine

/** Procedural pieces for campaign battlefields and the new raider types. */
internal object BattleArt {
    private const val CLOTH = 0x8E3B2E
    private const val CLOTH_DARK = 0x5E2620
    private const val IRON = 0x6F737B
    private const val SHAMAN_GLOW = 0x7CFF9A

    /** Glider wings carried by Sky Raiders (centered on the rider, wings along X). */
    fun wings(b: MeshBuilder) = with(b) {
        box(-0.03f, 0.55f, -0.18f, 0.03f, 0.6f, 0.2f, Palette.WOOD_DARK)
        for (side in listOf(-1f, 1f)) {
            val x0 = 0.03f * side
            val x1 = 0.72f * side
            tri(x0, 0.62f, -0.18f, x1, 0.7f, 0.05f, x0, 0.62f, 0.22f, CLOTH)
            tri(x0, 0.6f, 0.22f, x1, 0.68f, 0.05f, x0, 0.6f, -0.18f, CLOTH_DARK)
            box(minOf(x0, x1), 0.66f, 0.03f, maxOf(x0, x1), 0.69f, 0.07f, Palette.WOOD)
        }
    }

    /** A wheeled battering ram with a roof; pushed by its crew. */
    fun ram(b: MeshBuilder) = with(b) {
        // Wheels.
        for (x in listOf(-0.32f, 0.32f)) for (z in listOf(-0.32f, 0.3f)) push {
            translate(x, 0.16f, z)
            rotateZ(MeshBuilder.TAU / 4f)
            prism(8, 0.16f, 0.16f, -0.05f, 0.05f, Palette.WOOD_DARK)
        }
        box(-0.3f, 0.16f, -0.5f, 0.3f, 0.24f, 0.5f, Palette.WOOD)
        // The log with an iron head.
        push {
            translate(0f, 0.42f, 0f)
            rotateX(MeshBuilder.TAU / 4f)
            prism(8, 0.11f, 0.11f, -0.55f, 0.55f, 0x8A5A32)
            prism(8, 0.14f, 0.12f, 0.55f, 0.72f, IRON)
        }
        // Roof frame.
        for (x in listOf(-0.27f, 0.27f)) for (z in listOf(-0.42f, 0.42f)) box(x - 0.03f, 0.24f, z - 0.03f, x + 0.03f, 0.75f, z + 0.03f, Palette.WOOD_DARK)
        push { translate(0f, 0.75f, 0f); gable(0.7f, 1.0f, 0f, 0.28f, 0x7A6A52) }
    }

    /** Banner poles at the Keep's front corners (world space); cloths come from [bannerCloth]. */
    fun keepBannerPoles(b: MeshBuilder, spots: List<Pair<Float, Float>>) = with(b) {
        for ((x, z) in spots) push {
            translate(x, 0f, z)
            prism(6, 0.09f, 0.07f, 0f, 0.1f, Palette.STONE_DARK, Palette.STONE_LIGHT)
            cbox(0.045f, 0.045f, 0.1f, 1.85f, Palette.WOOD_DARK)
            push { translate(0f, 1.9f, 0f); ico(0.055f, Palette.GOLD, 1) }
        }
    }

    /** A swallow-tailed banner, local space: hangs from the pole at x = 0, flies toward +X (rippled by the cloth shader). */
    fun bannerCloth(b: MeshBuilder, main: Int, trim: Int) = with(b) {
        val cols = 7
        val rows = 3
        val w = 0.62f
        val y0 = 1.32f
        val y1 = 1.8f
        for (i in 0 until cols) for (j in 0 until rows) {
            val xa = w * i / cols
            val xb = w * (i + 1) / cols
            val ya = y0 + (y1 - y0) * j / rows
            val yb = y0 + (y1 - y0) * (j + 1) / rows
            // Swallow tail: the last column loses its middle row.
            if (i == cols - 1 && j == 1) continue
            val edge = j == 0 || j == rows - 1 || i == 0
            val emblem = i in 2..4 && j == 1
            val c = when {
                emblem -> trim
                edge -> MeshBuilder.mix(main, 0x000000, 0.18f)
                else -> main
            }
            quad(V3(xa, ya, 0f), V3(xb, ya, 0f), V3(xb, yb, 0f), V3(xa, yb, 0f), c)
        }
        // Gold hem along the top.
        quad(V3(0f, y1, 0f), V3(w, y1, 0f), V3(w, y1 + 0.035f, 0f), V3(0f, y1 + 0.035f, 0f), trim)
    }

    /** A cart heaped with stolen gold, pushed by a raider at its handles (-Z). */
    fun wagon(b: MeshBuilder) = with(b) {
        for (x in listOf(-0.31f, 0.31f)) for (z in listOf(-0.28f, 0.28f)) push {
            translate(x, 0.17f, z)
            rotateZ(MeshBuilder.TAU / 4f)
            prism(10, 0.17f, 0.17f, -0.045f, 0.045f, Palette.WOOD_DARK)
            prism(6, 0.05f, 0.05f, -0.06f, 0.06f, IRON)
        }
        // Bed and side boards.
        box(-0.29f, 0.2f, -0.44f, 0.29f, 0.27f, 0.44f, Palette.WOOD)
        box(-0.31f, 0.27f, -0.44f, -0.26f, 0.45f, 0.44f, Palette.WOOD_DARK)
        box(0.26f, 0.27f, -0.44f, 0.31f, 0.45f, 0.44f, Palette.WOOD_DARK)
        box(-0.29f, 0.27f, 0.4f, 0.29f, 0.45f, 0.45f, Palette.WOOD_DARK)
        box(-0.29f, 0.27f, -0.45f, 0.29f, 0.4f, -0.4f, Palette.WOOD_DARK)
        // An open chest and a heap of coins.
        box(-0.17f, 0.27f, 0.02f, 0.17f, 0.49f, 0.32f, 0x7A4A2A, 0x8A5A32)
        box(-0.18f, 0.27f, 0.16f, 0.18f, 0.31f, 0.18f, IRON)
        box(-0.18f, 0.49f, 0.3f, 0.18f, 0.66f, 0.34f, 0x7A4A2A)
        for ((x, y, z) in listOf(
            Triple(-0.08f, 0.5f, 0.12f), Triple(0.07f, 0.52f, 0.2f), Triple(0f, 0.55f, 0.1f),
            Triple(-0.14f, 0.34f, -0.2f), Triple(0.1f, 0.33f, -0.24f), Triple(0f, 0.38f, -0.12f),
            Triple(-0.02f, 0.31f, -0.32f), Triple(0.15f, 0.31f, -0.08f),
        )) push { translate(x, y, z); ico(0.085f, Palette.GOLD, 1) }
        // Push handles.
        box(-0.22f, 0.36f, -0.72f, -0.18f, 0.4f, -0.44f, Palette.WOOD_DARK)
        box(0.18f, 0.36f, -0.72f, 0.22f, 0.4f, -0.44f, Palette.WOOD_DARK)
    }

    /** Big tower shield held in front of a Shieldbearer. */
    fun shield(b: MeshBuilder) = with(b) {
        box(-0.2f, 0.12f, 0.2f, 0.2f, 0.78f, 0.25f, 0x7A4A2A, 0x8A5A32)
        box(-0.21f, 0.12f, 0.24f, 0.21f, 0.16f, 0.27f, IRON)
        box(-0.21f, 0.74f, 0.24f, 0.21f, 0.78f, 0.27f, IRON)
        box(-0.05f, 0.35f, 0.25f, 0.05f, 0.55f, 0.29f, Palette.GOLD)
    }

    /** Shaman's staff with a glowing orb. */
    fun staff(b: MeshBuilder) = with(b) {
        box(0.2f, 0f, 0.05f, 0.24f, 1.05f, 0.09f, Palette.WOOD_DARK)
        push { translate(0.22f, 1.12f, 0.07f); ico(0.085f, SHAMAN_GLOW, 1) }
    }

    /** Thin gilded crown for veteran tower types (cosmetic, earned by kills over the campaign). */
    fun gildedTrim(b: MeshBuilder, tier: Int) = with(b) {
        val c = if (tier >= 2) 0xFFE08A else Palette.GOLD
        prism(8, 0.47f, 0.47f, 0.02f, 0.07f, c)
        if (tier >= 2) for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
            translate(0.44f, 0f, 0f)
            cbox(0.06f, 0.06f, 0.02f, 0.16f, c)
        }
    }
}
