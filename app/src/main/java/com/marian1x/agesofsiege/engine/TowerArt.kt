package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.TowerSpecialization

/** Tile-scale models and upgrade details for the base diorama. */
internal object TowerArt {
    const val ICE = 0x70DCFA
    const val FIRE = 0xFF8A39
    const val BRONZE = 0xB6753E
    const val REPEATER_MOUNT = 0.72f

    private const val BASALT = 0x58657A
    private const val BRASS = 0xD5A14D
    private const val ICE_SHADOW = 0x3299C9
    private const val IVORY = 0xEAF8FF
    private const val GREEN = 0x54806A

    fun hasBody(id: String) = id == "frost" || id == "brazier" || id == "repeater" || id == "banner"

    fun body(builder: MeshBuilder, id: String, tier: Int) = with(builder) {
        when (id) {
            "banner" -> BattleArt.banner(this, tier)
            "frost" -> {
                prism(8, 0.45f, 0.41f, 0f, 0.15f, Palette.STONE_DARK, Palette.STONE_LIGHT)
                prism(6, 0.29f, 0.23f, 0.15f, 0.76f, BASALT, Palette.STONE_LIGHT)
                prism(6, 0.33f, 0.34f, 0.67f, 0.79f, ICE_SHADOW, ICE)
                crystal(this, 0.17f, 0.78f, 1.55f)
                for (i in 0 until (tier + 2)) push {
                    rotateY(i * MeshBuilder.TAU / (tier + 2))
                    translate(0.26f, 0.53f, 0f)
                    rotateZ(-0.32f)
                    crystal(this, 0.075f, 0f, 0.46f)
                }
            }
            "brazier" -> {
                prism(8, 0.44f, 0.37f, 0f, 0.14f, Palette.STONE_DARK, Palette.STONE_LIGHT)
                prism(6, 0.22f, 0.27f, 0.14f, 0.54f, BASALT)
                prism(8, 0.21f, 0.41f, 0.43f, 0.69f, BRONZE, Palette.DARK)
                prism(8, 0.42f, 0.39f, 0.67f, 0.74f, BRASS, 0x42252D)
                ico(0.23f, 0xD94827, 0, squashY = 0.28f, cy = 0.76f)
                for (i in 0..2) push {
                    rotateY(i * MeshBuilder.TAU / 3f)
                    translate(0.13f, 0.75f, 0f)
                    rotateZ(-0.18f - i * 0.08f)
                    cone(5, 0.11f, 0f, 0.23f + 0.06f * i, FIRE)
                }
                cone(6, 0.105f, 0.76f, 1.21f, 0xFFE69C)
                if (tier > 1) prism(8, 0.29f, 0.3f, 0.23f, 0.3f, BRASS)
            }
            "repeater" -> {
                cbox(0.91f, 0.9f, 0f, 0.14f, Palette.STONE_DARK, Palette.STONE_LIGHT)
                cbox(0.65f, 0.64f, 0.14f, 0.6f, BASALT, Palette.STONE)
                cbox(0.82f, 0.8f, 0.59f, REPEATER_MOUNT, Palette.WOOD_DARK, Palette.WOOD)
                for (x in listOf(-0.33f, 0.33f)) {
                    box(x - 0.045f, 0.12f, -0.28f, x + 0.045f, 0.62f, 0.28f, Palette.WOOD)
                }
                if (tier > 1) cbox(0.74f, 0.72f, 0.42f, 0.48f, GREEN)
            }
        }
    }

    fun repeaterHead(builder: MeshBuilder) = with(builder) {
        prism(8, 0.19f, 0.15f, 0f, 0.11f, BRASS)
        cbox(0.26f, 0.5f, 0.1f, 0.26f, Palette.WOOD_DARK, Palette.WOOD)
        cbox(0.23f, 0.31f, 0.25f, 0.38f, GREEN)
        box(-0.32f, 0.16f, 0.18f, 0.32f, 0.22f, 0.26f, Palette.STEEL, IVORY)
        for (x in listOf(-0.082f, 0f, 0.082f)) {
            box(x - 0.016f, 0.226f, 0.03f, x + 0.016f, 0.26f, 0.39f, Palette.STEEL)
        }
    }

    fun upgradeDetail(builder: MeshBuilder, level: Int, specialization: TowerSpecialization?) = with(builder) {
        val color = when (specialization) {
            TowerSpecialization.POWER -> 0xD7584A
            TowerSpecialization.REACH -> 0x49BDD6
            TowerSpecialization.RAPID -> 0x63BD78
            null -> BRASS
        }
        if (level >= 4) {
            prism(8, 0.51f, 0.49f, 0.016f, 0.105f, BASALT, BRASS)
            if (level >= 5) prism(8, 0.52f, 0.50f, 0.108f, 0.145f, BRASS)
        }
        if (specialization != null) {
            for (sign in listOf(-1, 1)) push {
                translate(sign * 0.45f, 0f, 0.31f)
                banner(this, color, 0.82f)
            }
        }
    }

    fun shot(builder: MeshBuilder, visual: String) = with(builder) {
        if (visual == "frost") {
            rotateX(MeshBuilder.TAU / 4f)
            crystal(this, 0.095f, -0.15f, 0.21f)
        } else {
            ico(0.12f, FIRE, 0, squashY = 0.9f)
            ico(0.065f, 0xFFE960, 0, cy = 0.025f)
        }
    }

    /** Era-specific 3D projectile meshes for Evolution Mode (Gunpowder -> Cyberpunk). */
    fun eraShot(builder: MeshBuilder, era: Era, visual: String) = with(builder) {
        when (era) {
            Era.MEDIEVAL -> shot(this, visual)
            Era.GUNPOWDER -> when (visual) {
                "catapult", "ballista" -> {
                    // Cast-iron cannonball with burning fuse spark.
                    ico(0.145f, 0x282C34, 1)
                    ico(0.055f, FIRE, 0, cy = 0.11f)
                }
                "frost" -> {
                    // Alchemical frost flask with bronze neck.
                    rotateX(MeshBuilder.TAU / 4f)
                    crystal(this, 0.095f, -0.12f, 0.18f)
                    prism(6, 0.055f, 0.055f, -0.17f, -0.10f, BRONZE)
                }
                "brazier" -> {
                    ico(0.135f, 0xFF6B24, 0, squashY = 0.9f)
                    ico(0.075f, 0xFFE680, 0, cy = 0.02f)
                }
                else -> {
                    // Musket / volley-gun lead shot with bright muzzle core.
                    ico(0.07f, 0x3E4450, 0)
                    ico(0.048f, 0xFFE69C, 0)
                }
            }
            Era.INDUSTRIAL -> when (visual) {
                "catapult", "ballista" -> {
                    // Brass & steel artillery shell oriented along flight axis.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(8, 0.09f, 0.085f, -0.18f, 0.08f, 0x3D4652, BRASS)
                    cone(8, 0.085f, 0.08f, 0.24f, BRASS)
                }
                "frost" -> {
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(6, 0.075f, 0.075f, -0.14f, 0.14f, ICE, 0x607488)
                }
                "brazier" -> {
                    ico(0.125f, 0xFF7B29, 0)
                    ico(0.08f, 0xFFF099, 0)
                }
                else -> {
                    // High-velocity brass Gatling tracer slug.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(6, 0.042f, 0.036f, -0.15f, 0.10f, BRASS, 0xFFE69C)
                    cone(6, 0.036f, 0.10f, 0.19f, 0xFFE69C)
                }
            }
            Era.MODERN -> when (visual) {
                "catapult", "ballista" -> {
                    // Guided missile with white fuselage, crimson warhead & tail fins.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(8, 0.072f, 0.068f, -0.22f, 0.12f, 0xE2E8F0, 0x94A3B8)
                    cone(8, 0.068f, 0.12f, 0.28f, 0xEF4444)
                    box(-0.14f, -0.22f, -0.015f, 0.14f, -0.10f, 0.015f, 0x475569)
                    box(-0.015f, -0.22f, -0.14f, 0.015f, -0.10f, 0.14f, 0x475569)
                    ico(0.055f, 0xFF8C42, 0, cy = -0.24f)
                }
                "frost" -> {
                    // Stasis EMP pod.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(8, 0.07f, 0.07f, -0.12f, 0.12f, 0x2B3844, 0x4FD1C5)
                    ico(0.065f, 0x4FD1C5, 0, cy = 0.12f)
                }
                "brazier" -> {
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(8, 0.068f, 0.062f, -0.18f, 0.10f, 0x334155, 0xFF6B24)
                    cone(8, 0.062f, 0.10f, 0.22f, 0xFF8C42)
                }
                else -> {
                    // Autocannon / Phalanx tracer dart.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(6, 0.038f, 0.032f, -0.18f, 0.16f, 0x4FD1C5, 0xEAF8FF)
                }
            }
            Era.CYBERPUNK -> when (visual) {
                "catapult" -> {
                    // Plasma artillery sphere (magenta outer shell + bright cyan core).
                    ico(0.165f, 0xD946EF, 1)
                    ico(0.095f, 0x38BDF8, 0)
                }
                "ballista" -> {
                    // Railgun hyper-bolt (elongated cyan/magenta plasma lance).
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(6, 0.055f, 0.048f, -0.34f, 0.34f, 0x38BDF8, 0xEAF8FF)
                    prism(6, 0.085f, 0.075f, -0.14f, 0.14f, 0xD946EF)
                }
                "frost" -> {
                    // EMP disruption orb.
                    ico(0.125f, 0x38BDF8, 1)
                    ico(0.075f, 0xEAF8FF, 0)
                }
                "brazier" -> {
                    // Solar plasma bolt.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(6, 0.068f, 0.055f, -0.24f, 0.24f, 0xFF4D94, 0xFFD859)
                }
                else -> {
                    // Pulse laser / nano-swarm neon bolt.
                    rotateX(MeshBuilder.TAU / 4f)
                    prism(6, 0.04f, 0.035f, -0.26f, 0.26f, 0x38BDF8, 0xF0ABFC)
                }
            }
        }
    }

    /** Entrance flags sit at the island edge, clear of buildable tiles. */
    fun gates(builder: MeshBuilder, gates: List<Pair<Int, Int>>, allOpen: Boolean = false, width: Int = 26, height: Int = 16) = with(builder) {
        for ((index, gate) in gates.withIndex()) {
            val (x, z) = gate
            val color = if (allOpen || index < Content.gatesFor(1)) Palette.ROOF_RED else 0x807DA4
            for (side in listOf(-1f, 1f)) push {
                when {
                    x == 0 -> {
                        translate(0.05f, 0f, z + 0.5f + side * 0.43f)
                        rotateY(MeshBuilder.TAU / 4f)
                    }
                    x == width - 1 -> {
                        translate(width - 0.05f, 0f, z + 0.5f + side * 0.43f)
                        rotateY(-MeshBuilder.TAU / 4f)
                    }
                    z == height - 1 -> {
                        translate(x + 0.5f + side * 0.43f, 0f, height - 0.05f)
                        rotateY(MeshBuilder.TAU / 2f)
                    }
                    else -> translate(x + 0.5f + side * 0.43f, 0f, 0.05f)
                }
                banner(this, color, 1.34f)
                cbox(0.19f, 0.18f, 0f, 0.14f, Palette.STONE_DARK, Palette.STONE_LIGHT)
            }
        }
    }

    /** Distinct 3D era architecture trims around towers & the Keep in Evolution Mode (Gunpowder -> Cyberpunk). */
    fun eraDetail(builder: MeshBuilder, era: Era, isKeep: Boolean) = with(builder) {
        val r = if (isKeep) 1.02f else 0.48f
        val hBase = if (isKeep) 0.14f else 0.08f
        when (era) {
            Era.MEDIEVAL -> Unit
            Era.GUNPOWDER -> {
                // Star-fort iron plinth & 4 bronze bastion finials.
                prism(8, r * 1.08f, r * 1.02f, 0.01f, hBase, 0x3F434C, BRONZE)
                for (i in 0 until 4) push {
                    rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
                    translate(r * 0.96f, 0f, 0f)
                    prism(6, 0.08f, 0.06f, hBase, hBase + if (isKeep) 0.55f else 0.32f, BRONZE, BRASS)
                    ico(0.065f, BRASS, 0, cy = hBase + if (isKeep) 0.59f else 0.36f)
                }
            }
            Era.INDUSTRIAL -> {
                // Riveted steel armor ring + twin iron smokestack/antenna struts.
                prism(8, r * 1.1f, r * 1.06f, 0.01f, hBase + 0.05f, 0x384552, 0x607488)
                for (side in listOf(-1f, 1f)) push {
                    translate(side * r * 0.88f, 0f, -r * 0.62f)
                    val top = if (isKeep) 1.65f else 1.05f
                    prism(6, 0.065f, 0.05f, hBase, top, 0x3D4652, 0x7BA7C2)
                    prism(6, 0.085f, 0.085f, top - 0.12f, top - 0.04f, BRONZE)
                }
            }
            Era.MODERN -> {
                // Sleek titanium pad + 4 tactical radar/sensor posts with teal emitters.
                prism(8, r * 1.12f, r * 1.08f, 0.01f, hBase + 0.04f, 0x2B3844, 0x4FD1C5)
                for (i in 0 until 4) push {
                    rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
                    translate(r * 0.96f, 0f, 0f)
                    cbox(0.09f, 0.09f, hBase, hBase + if (isKeep) 0.72f else 0.44f, 0x3A4A5A, 0x4FD1C5)
                    cbox(0.13f, 0.04f, hBase + if (isKeep) 0.66f else 0.39f, hBase + if (isKeep) 0.78f else 0.49f, 0x4FD1C5)
                }
            }
            Era.CYBERPUNK -> {
                // Obsidian-violet cyber ring + 4 neon-magenta/cyan energy pylons.
                prism(8, r * 1.14f, r * 1.08f, 0.01f, hBase + 0.06f, 0x1E1630, 0xD946EF)
                for (i in 0 until 4) push {
                    rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
                    translate(r * 1.0f, 0f, 0f)
                    val top = if (isKeep) 1.55f else 0.95f
                    prism(6, 0.075f, 0.045f, hBase, top, 0x251A3B, 0x38BDF8)
                    ico(0.07f, if (i % 2 == 0) 0xD946EF else 0x38BDF8, 1, cy = top + 0.07f)
                }
            }
        }
    }

    /** Visible 3D Orbital Ark Megastructure (structural titanium/steel hull) growing across Stages 0..5. */
    fun orbitalArkBody(builder: MeshBuilder, stage: Int) = with(builder) {
        // Coastal launch foundation rock & octagonal steel deck (always present in Cyberpunk / Stage >= 1).
        prism(8, 2.35f, 2.1f, -0.8f, 0.08f, 0x23202E, 0x353246)
        prism(8, 1.95f, 1.85f, 0.08f, 0.24f, 0x2E3446, 0x526078)
        if (stage == 0) return@with

        // Stage 1: Heavy launch gantry pylons & support struts.
        for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
            translate(1.48f, 0f, 0f)
            prism(6, 0.24f, 0.16f, 0.24f, 2.35f, 0x394457, 0x64748B)
            box(-0.75f, 1.55f, -0.07f, 0.0f, 1.72f, 0.07f, 0x475569)
        }
        if (stage < 2) return@with

        // Stage 2: Sleek titanium starship hull & spine.
        prism(12, 0.95f, 0.72f, 0.28f, 1.45f, 0x4A5568, 0xCBD5E1)
        prism(12, 0.72f, 0.56f, 1.45f, 3.15f, 0x94A3B8, 0xE2E8F0)
        cone(12, 0.56f, 3.15f, 4.35f, 0xCBD5E1)
        // Thruster bells at base.
        for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f)
            translate(0.55f, 0f, 0f)
            prism(8, 0.28f, 0.18f, 0.14f, 0.55f, 0x262B38, 0x4A5568)
        }
        if (stage < 3) return@with

        // Stage 3: Biosphere Megadome structural frame ring around mid-hull.
        prism(16, 1.24f, 1.18f, 1.85f, 2.15f, 0x334155, 0x94A3B8)
        prism(16, 1.18f, 0.96f, 2.15f, 2.55f, 0x475569, 0xCBD5E1)
        if (stage < 4) return@with

        // Stage 4: Towering Hyperdrive fin arrays.
        for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f)
            box(0.58f, 0.75f, -0.08f, 1.42f, 2.65f, 0.08f, 0x3B4258, 0x94A3B8)
            box(1.28f, 2.2f, -0.11f, 1.48f, 3.55f, 0.11f, 0x64748B, 0xE2E8F0)
        }
    }

    /** Glowing emissive energy cores, biosphere windows & ignition halo for The Orbital Ark (Stages 0..5). */
    fun orbitalArkGlow(builder: MeshBuilder, stage: Int) = with(builder) {
        // Stage 0+: 4 corner pad beacons.
        for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
            translate(1.75f, 0f, 0f)
            ico(0.11f, if (stage >= 5) 0xFFD859 else 0x38BDF8, 1, cy = 0.34f)
        }
        if (stage < 1) return@with
        // Stage 1+: Gantry spire tips.
        for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f + MeshBuilder.TAU / 8f)
            translate(1.48f, 0f, 0f)
            ico(0.13f, if (stage >= 5) 0xFFD859 else 0xD946EF, 1, cy = 2.48f)
        }
        if (stage < 2) return@with
        // Stage 2+: Quantum Core cyan glow rings.
        ring(0.74f, 0.84f, 1.46f, 24, 0x38BDF8)
        ring(0.58f, 0.66f, 3.05f, 24, 0x38BDF8)
        if (stage < 3) return@with
        // Stage 3+: Illuminated Biosphere dome canopy.
        prism(16, 1.12f, 0.88f, 2.18f, 2.52f, 0x38BDF8, 0x7CFF9A)
        if (stage < 4) return@with
        // Stage 4+: Magenta Hyperdrive fold-ring halo & fin tips.
        ring(1.55f, 1.72f, 3.45f, 32, 0xD946EF)
        for (i in 0 until 4) push {
            rotateY(i * MeshBuilder.TAU / 4f)
            translate(1.38f, 0f, 0f)
            ico(0.16f, 0xD946EF, 1, cy = 3.68f)
        }
        if (stage < 5) return@with
        // Stage 5: Full radiant golden-plasma Ignition crown & thruster core!
        ico(0.42f, 0xFFD859, 1, cy = 4.68f)
        ring(1.1f, 1.35f, 0.28f, 28, 0xFFD859)
        ring(1.82f, 1.98f, 3.45f, 32, 0xFFD859)
    }

    private fun crystal(builder: MeshBuilder, radius: Float, low: Float, high: Float) = with(builder) {
        val middle = low + (high - low) * 0.54f
        prism(5, radius * 0.45f, radius, low, middle, ICE_SHADOW)
        cone(5, radius, middle, high, ICE)
    }

    private fun banner(builder: MeshBuilder, color: Int, height: Float) = with(builder) {
        cbox(0.042f, 0.042f, 0f, height, Palette.WOOD_DARK)
        ico(0.045f, BRASS, 0, cy = height)
        box(-0.05f, height - 0.16f, -0.02f, 0.22f, height - 0.12f, 0.02f, BRASS)
        box(0.02f, height - 0.41f, -0.012f, 0.2f, height - 0.15f, 0.012f, color)
        box(0.02f, height - 0.41f, -0.014f, 0.2f, height - 0.38f, 0.014f, BRASS)
    }
}
