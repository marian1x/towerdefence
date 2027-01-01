package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.mix
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.neon
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.shade
import kotlin.math.cos
import kotlin.math.sin

/**
 * What the rare things of the online world look like: skins and guns of the Keep, and jewels. Colours marked with
 * [neon] glow, so all of it is drawn with the neon material.
 */
internal object KeepArt {
    private const val TAU = MeshBuilder.TAU
    /** Where the four corner towers of the Keep stand. */
    const val CORNER = 0.92f
    private const val IRON = 0x3A3F4C
    private const val BRONZE = 0xB9793A
    private const val STONE = 0xB9B4AC
    private const val WOOD = 0x7A5230

    /** The colours of the Keep itself under [skin]. */
    fun paint(skin: KeepSkin): ModelLibrary.Paint {
        val (wall, roof) = when (skin) {
            KeepSkin.MARBLE -> 0xF6F2EA to 0x8FB2D4
            KeepSkin.CRIMSON -> 0xD9A79A to 0xA3121E
            KeepSkin.OBSIDIAN -> 0x5C5470 to 0x231E31
            KeepSkin.DRAGON -> 0xB5775A to 0x6E1E16
            KeepSkin.FROST -> 0xE2F5FF to 0x46AEF0
            KeepSkin.BLOOD -> 0x7A3E50 to 0x2A0F1A
            KeepSkin.GOLDEN -> 0xFFEDB8 to 0xE7A21A
        }
        return ModelLibrary.Paint(skin.kind, wall, roof, skin.trim)
    }

    /** Top of the corner towers. */
    fun towerTop(level: Int): Float = 0.95f + 0.1f * level.coerceIn(1, 8)

    private inline fun MeshBuilder.corners(block: MeshBuilder.(Int) -> Unit) {
        for (i in 0 until 4) push {
            rotateY(i * TAU / 4f)
            translate(CORNER, 0f, CORNER)
            block(i)
        }
    }

    /** A round turret of laid stones with a corbelled, crenellated top; [r] is its radius at the foot. */
    fun turret(b: MeshBuilder, top: Float, wall: Int, trim: Int, r: Float = 0.25f) = with(b) {
        val rows = (top / 0.115f).toInt().coerceAtLeast(3)
        val n = 9
        val course = (top - 0.02f) / rows
        val joint = shade(wall, 0.55f)
        prism(n * 2, r * 0.97f, r * 0.79f, 0.02f, top, joint)
        fun at(a: Float, q: Float, y: Float) = V3(cos(a) * q, y, sin(a) * q)
        for (row in 0 until rows) for (i in 0 until n) {
            val a0 = (i + (row % 2) * 0.5f) * TAU / n + 0.045f
            val a1 = a0 + TAU / n - 0.09f
            val am = (a0 + a1) / 2f
            val y0 = 0.02f + row * course + 0.007f
            val y1 = y0 + course - 0.014f
            // Every stone has its own tone and stands out a little more or less than its neighbours.
            val seed = (row * 7 + i * 13) % 11 / 10f
            val color = shade(wall, 0.84f + 0.26f * seed)
            val out = r * (1f - 0.19f * row / rows) + 0.004f + 0.008f * ((row * 5 + i * 3) % 7 / 6f)
            val back = out - 0.022f
            val n0 = V3(cos(a0), 0f, sin(a0)); val n1 = V3(cos(a1), 0f, sin(a1)); val nm = V3(cos(am), 0f, sin(am))
            val inset = (a1 - a0) * 0.07f
            val lo0 = at(a0 + inset, out, y0 + 0.008f); val lom = at(am, out + 0.006f, y0 + 0.008f); val lo1 = at(a1 - inset, out, y0 + 0.008f)
            val hi0 = at(a0 + inset, out, y1 - 0.008f); val him = at(am, out + 0.006f, y1 - 0.008f); val hi1 = at(a1 - inset, out, y1 - 0.008f)
            triN(lo0, lom, him, n0, nm, nm, color, color, color); triN(lo0, him, hi0, n0, nm, n0, color, color, color)
            triN(lom, lo1, hi1, nm, n1, n1, color, color, color); triN(lom, hi1, him, nm, n1, nm, color, color, color)
            val up = V3(nm.x * 0.5f, 0.85f, nm.z * 0.5f)
            val down = V3(nm.x * 0.7f, -0.7f, nm.z * 0.7f)
            val light = shade(color, 1.12f); val dark = shade(color, 0.75f)
            val t0 = at(a0, back, y1); val t1 = at(a1, back, y1); val b0 = at(a0, back, y0); val b1 = at(a1, back, y0)
            triN(hi0, him, t0, up, up, up, color, color, light); triN(him, hi1, t1, up, up, up, color, color, light); triN(him, t1, t0, up, up, up, color, light, light)
            triN(lo0, lom, b0, down, down, down, color, color, dark); triN(lom, lo1, b1, down, down, down, color, color, dark)
            triN(lo0, hi0, b0, n0, n0, n0, color, color, dark); triN(hi0, t0, b0, n0, n0, n0, color, dark, dark)
            triN(lo1, hi1, b1, n1, n1, n1, color, color, dark); triN(hi1, t1, b1, n1, n1, n1, color, dark, dark)
        }
        // Corbels, a coloured band, the walk and the merlons.
        for (i in 0 until n) push {
            rotateY(i * TAU / n)
            box(r * 0.78f, top - 0.07f, -0.02f, r * 1.05f, top, 0.02f, shade(wall, 0.8f))
        }
        prism(n * 2, r * 1.08f, r * 1.1f, top, top + 0.03f, shade(wall, 0.95f))
        prism(n * 2, r * 1.07f, r * 1.07f, top + 0.03f, top + 0.065f, trim, shade(wall, 0.6f))
        for (i in 0 until 7) push {
            rotateY(i * TAU / 7f)
            box(r * 0.8f, top + 0.065f, -r * 0.24f, r * 1.1f, top + 0.16f, r * 0.24f, shade(wall, 0.92f + 0.05f * (i % 3)))
            box(r * 0.77f, top + 0.16f, -r * 0.28f, r * 1.14f, top + 0.18f, r * 0.28f, shade(wall, 1.1f))
        }
    }

    private fun MeshBuilder.tower(top: Float, wall: Int, trim: Int, sides: Int = 8) {
        if (sides == 8) return turret(this, top, wall, trim)
        prism(sides, 0.25f, 0.2f, 0.02f, top, wall, shade(wall, 0.85f))
        prism(sides, 0.22f, 0.27f, top, top + 0.07f, trim)
        for (i in 0 until 6) push {
            rotateY(i * TAU / 6f)
            box(0.18f, top + 0.07f, -0.045f, 0.265f, top + 0.16f, 0.045f, wall, trim)
        }
    }

    /** The post of a marksman in the style of [era]. */
    private fun MeshBuilder.lookout(top: Float, era: Era) {
        when (era) {
            Era.MEDIEVAL -> tower(top, STONE, 0x8E96A8)
            Era.GUNPOWDER -> tower(top, 0xB98468, 0xC9A050)
            Era.INDUSTRIAL, Era.MODERN -> {
                // A lattice mast with a platform and a railing.
                val steel = if (era == Era.INDUSTRIAL) 0x6E5A50 else 0xC6D0D8
                val accent = if (era == Era.INDUSTRIAL) BRONZE else 0x3F8FE0
                for (i in 0 until 4) push {
                    rotateY(i * TAU / 4f + TAU / 8f)
                    box(0.15f, 0f, -0.02f, 0.19f, top, 0.02f, steel)
                    for (j in 0 until 3) push {
                        val y = top * (0.12f + 0.3f * j)
                        rotateY(TAU / 8f)
                        box(0.105f, y, -0.12f, 0.125f, y + 0.03f, 0.12f, shade(steel, 0.85f))
                    }
                }
                prism(8, 0.22f, 0.26f, top - 0.03f, top + 0.06f, shade(steel, 0.9f), shade(steel, 0.7f))
                for (i in 0 until 8) push {
                    rotateY((i + 0.5f) * TAU / 8f)
                    box(0.225f, top + 0.12f, -0.1f, 0.24f, top + 0.16f, 0.1f, accent)
                    box(0.225f, top + 0.05f, -0.1f, 0.24f, top + 0.14f, -0.085f, steel)
                }
            }
            Era.CYBERPUNK -> {
                prism(8, 0.2f, 0.16f, 0.02f, top, 0x46527C)
                for (i in 0 until 4) push {
                    rotateY(i * TAU / 4f)
                    box(0.15f, 0.1f, -0.014f, 0.195f, top - 0.08f, 0.014f, neon(0x39DCFF))
                }
                prism(8, 0.17f, 0.26f, top - 0.06f, top + 0.05f, 0x8892B4, 0x3A4470)
                prism(8, 0.266f, 0.266f, top + 0.01f, top + 0.03f, neon(0xFF4AC8))
            }
        }
    }

    private fun MeshBuilder.crystal(r: Float, h: Float, color: Int, lean: Float = 0f, turn: Float = 0f) = push {
        rotateY(turn)
        rotateX(lean)
        prism(5, r * 0.7f, r, 0f, h * 0.45f, color)
        cone(5, r, h * 0.45f, h, mix(color, 0xFFFFFF, 0.35f))
    }

    /** Corner towers and ornaments of [skin]; without a skin only the towers that carry guns and marksmen. */
    fun keep(b: MeshBuilder, skin: KeepSkin?, level: Int, archers: Int, era: Era = Era.MEDIEVAL) = with(b) {
        val top = towerTop(level)
        // Towers with a marksman stay open: front left, front right, back right.
        fun open(corner: Int) = corner !in listOf(3, 0, 1).take(archers)
        if (skin == null) {
            if (archers > 0) corners { lookout(top, era) }
            return@with
        }
        val wall = skin.wall
        val trim = skin.trim
        corners { tower(top, wall, trim, if (skin == KeepSkin.OBSIDIAN || skin == KeepSkin.FROST) 5 else 8) }
        when (skin) {
            KeepSkin.MARBLE -> {
                // A colonnade on every side, on a bright step.
                prism(4, 1.72f, 1.66f, 0.01f, 0.07f, 0xFFFFFF, wall, TAU / 8f)
                for (side in 0 until 4) push {
                    rotateY(side * TAU / 4f)
                    for (x in listOf(-0.5f, -0.25f, 0.25f, 0.5f)) push {
                        translate(x, 0f, 1.1f)
                        prism(8, 0.055f, 0.045f, 0.07f, 0.66f, 0xFFFFFF)
                        cbox(0.13f, 0.13f, 0.66f, 0.71f, trim)
                    }
                    box(-0.6f, 0.71f, 1.04f, 0.6f, 0.78f, 1.16f, 0xFFFFFF, trim)
                }
            }
            KeepSkin.CRIMSON -> {
                corners { if (open(it)) spire(top, trim, 0.62f) }
                for (side in 0 until 4) push {
                    rotateY(side * TAU / 4f)
                    // Long banners with a golden hem.
                    for (x in listOf(-0.42f, 0.42f)) {
                        box(x - 0.13f, 0.3f, 1.05f, x + 0.13f, 0.95f, 1.07f, 0xC4252F)
                        box(x - 0.13f, 0.26f, 1.05f, x + 0.13f, 0.31f, 1.075f, trim)
                        push { translate(x, 0.66f, 1.075f); rotateX(TAU / 4f); disc(0.075f, 0f, 10, trim) }
                    }
                }
            }
            KeepSkin.OBSIDIAN -> {
                corners { i ->
                    if (open(i)) crystal(0.19f, 0.75f, 0x241F30, lean = 0f, turn = i * 1.3f, y = top)
                    for (y in listOf(0.3f, 0.6f, 0.9f)) if (y < top) prism(5, 0.236f, 0.232f, y, y + 0.03f, neon(trim))
                }
                for (i in 0 until 14) push {
                    val a = i * TAU / 14f
                    translate(sin(a) * 1.28f, 0f, cos(a) * 1.28f)
                    crystal(0.09f + 0.03f * (i % 3), 0.34f + 0.16f * (i % 4), if (i % 3 == 0) neon(0xE8521C) else 0x2C2638, lean = 0.32f, turn = a)
                }
                ring(1.02f, 1.2f, 0.03f, 28, neon(0xC43C10))
            }
            KeepSkin.DRAGON -> {
                corners { i ->
                    // A curved horn on every tower, pointing outwards.
                    if (open(i)) push {
                        translate(0f, top + 0.05f, 0f)
                        rotateY(TAU / 8f)
                        for (k in 0 until 5) {
                            val r = 0.13f - 0.024f * k
                            prism(7, r, r - 0.024f, 0f, 0.19f, mix(0xF0DFC0, 0x8A5A3A, k / 5f))
                            translate(0f, 0.18f, 0f)
                            rotateX(if (k < 2) 0.3f else -0.22f)
                        }
                    }
                    ico(0.05f, neon(0xFFB03A), 0, cy = top * 0.62f + 0.02f * i)
                }
                // Overlapping scales around the foot of the walls.
                for (row in 0 until 3) for (i in 0 until 20) push {
                    rotateY((i + row * 0.5f) * TAU / 20f)
                    translate(0f, 0.06f + row * 0.13f, 1.2f - row * 0.04f)
                    rotateX(-0.35f)
                    prism(4, 0.02f, 0.13f, 0f, 0.09f, shade(wall, 1.15f + 0.12f * row), trim)
                    cone(4, 0.13f, 0.09f, 0.2f, shade(wall, 1.35f))
                }
            }
            KeepSkin.FROST -> {
                corners { i ->
                    if (open(i)) {
                        crystal(0.2f, 0.95f, neon(0x7FD8FF), turn = i.toFloat(), y = top)
                        crystal(0.11f, 0.5f, 0xE9F8FF, lean = 0.45f, turn = i + 2f, y = top)
                    }
                }
                for (i in 0 until 16) push {
                    val a = i * TAU / 16f
                    translate(sin(a) * 1.24f, 0f, cos(a) * 1.24f)
                    crystal(0.07f + 0.03f * (i % 3), 0.22f + 0.15f * (i % 3), if (i % 4 == 0) neon(0x58C8FF) else 0xD4F1FF, lean = 0.3f, turn = a)
                }
                disc(1.42f, 0.022f, 30, 0xE9F8FF)
            }
            KeepSkin.BLOOD -> {
                corners {
                    if (open(it)) spire(top, 0x2C0F18, 0.7f)
                    prism(8, 0.226f, 0.222f, top * 0.55f, top * 0.55f + 0.05f, neon(trim))
                }
                // The red moon hangs over the roof in a broken halo.
                push {
                    translate(0f, 2.75f, 0f)
                    ico(0.26f, neon(0xE01E3C), 2)
                }
                for (i in 0 until 9) push {
                    rotateY(i * TAU / 9f)
                    box(-0.07f, 2.73f, 0.44f, 0.07f, 2.77f, 0.5f, neon(0xFF5A6E))
                }
                ring(1.04f, 1.2f, 0.03f, 28, neon(0x9A1228))
            }
            KeepSkin.GOLDEN -> {
                corners {
                    if (!open(it)) return@corners
                    // Onion domes.
                    prism(10, 0.16f, 0.23f, top + 0.1f, top + 0.22f, trim)
                    prism(10, 0.23f, 0.19f, top + 0.22f, top + 0.34f, wall)
                    prism(10, 0.19f, 0.03f, top + 0.34f, top + 0.52f, wall)
                    prism(6, 0.02f, 0.015f, top + 0.52f, top + 0.68f, trim)
                    ico(0.045f, neon(0xFFF3B0), 0, cy = top + 0.7f)
                }
                for (side in 0 until 4) push {
                    rotateY(side * TAU / 4f)
                    for (k in -3..3) push {
                        translate(k * 0.18f, 0f, 1.12f)
                        prism(6, 0.05f, 0.04f, 0.02f, 0.3f, wall, trim)
                        ico(0.05f, trim, 0, cy = 0.34f)
                    }
                }
                prism(4, 1.74f, 1.68f, 0.01f, 0.06f, wall, trim, TAU / 8f)
            }
        }
    }

    private fun MeshBuilder.crystal(r: Float, h: Float, color: Int, lean: Float = 0f, turn: Float = 0f, y: Float) = push {
        translate(0f, y, 0f)
        crystal(r, h, color, lean, turn)
    }

    private fun MeshBuilder.spire(top: Float, color: Int, height: Float) {
        prism(8, 0.29f, 0.2f, top + 0.13f, top + 0.13f + height * 0.3f, color)
        prism(8, 0.2f, 0.012f, top + 0.13f + height * 0.3f, top + 0.13f + height, shade(color, 1.1f))
        ico(0.035f, 0xFFF0C0, 0, cy = top + 0.15f + height)
    }

    /** Heavy guns on platforms in front of the towers, one more with every step. */
    fun guns(b: MeshBuilder, count: Int, level: Int) = with(b) {
        val y = towerTop(level) * 0.7f
        for (i in 0 until count) push {
            // On balconies between the towers, above and beside the gate.
            translate(floatArrayOf(-0.46f, 0.46f, 0f)[i.coerceAtMost(2)], y + (if (i == 2) 0.12f else 0f), 1.06f)
            cbox(0.36f, 0.44f, -0.06f, 0.02f, WOOD, 0x9A6B40)
            for (x in listOf(-0.13f, 0.13f)) push {
                translate(x, -0.06f, 0.12f)
                rotateX(-0.75f)
                box(-0.022f, -0.36f, -0.022f, 0.022f, 0f, 0.022f, WOOD)
            }
            // Carriage and barrel.
            box(-0.11f, 0.02f, -0.16f, -0.06f, 0.19f, 0.12f, BRONZE)
            box(0.06f, 0.02f, -0.16f, 0.11f, 0.19f, 0.12f, BRONZE)
            push {
                translate(0f, 0.19f, -0.14f)
                rotateX(TAU / 4f - 0.14f)
                prism(10, 0.09f, 0.075f, -0.04f, 0.2f, IRON)
                prism(10, 0.075f, 0.062f, 0.2f, 0.46f, IRON)
                prism(10, 0.086f, 0.086f, 0.46f, 0.52f, BRONZE)
                prism(10, 0.095f, 0.095f, 0.1f, 0.14f, BRONZE)
            }
        }
    }

    /** Jewels set into the foot of a tower or building, the [power] ones on the left and the [haste] ones on the right. */
    fun settings(b: MeshBuilder, power: Int, haste: Int, tower: Boolean, w: Int, h: Int) = with(b) {
        val x = w / 2f - 0.09f
        val z = h / 2f - 0.05f
        fun row(n: Int, side: Float, color: Int) {
            for (i in 0 until n) push {
                translate(side * (x - i * 0.1f), 0.02f, z + 0.03f * i)
                scale(1.75f)
                prism(6, 0.045f, 0.04f, 0f, 0.03f, 0xC99A3C)
                prism(6, 0.022f, 0.036f, 0.03f, 0.06f, neon(color))
                cone(6, 0.036f, 0.06f, 0.12f, neon(mix(color, 0xFFFFFF, 0.25f)))
            }
        }
        row(power, -1f, if (tower) 0xFF3B4E else 0x2FD479)
        row(haste, 1f, 0xFFB92E)
    }

    /** A cut stone, about 0.4 tall, standing on its point. */
    fun jewel(b: MeshBuilder, color: Int) = with(b) {
        val light = mix(color, 0xFFFFFF, 0.4f)
        prism(6, 0.01f, 0.17f, 0f, 0.2f, neon(color))
        prism(6, 0.17f, 0.17f, 0.2f, 0.23f, neon(light))
        prism(6, 0.17f, 0.1f, 0.23f, 0.32f, neon(mix(color, 0xFFFFFF, 0.18f)), neon(light))
    }

    /** An artifact: a glowing core in a golden cage. */
    fun artifact(b: MeshBuilder, color: Int) = with(b) {
        push { translate(0f, 0.19f, 0f); ico(0.11f, neon(color), 1) }
        for (i in 0 until 3) push {
            translate(0f, 0.19f, 0f)
            rotateY(i * TAU / 3f)
            rotateX(TAU / 4f - 0.4f)
            ring(0.15f, 0.185f, 0f, 16, 0xE0A93C)
            push { rotateX(TAU / 2f); ring(0.15f, 0.185f, 0f, 16, 0xE0A93C) }
        }
    }
}
