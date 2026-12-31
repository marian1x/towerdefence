package com.marian1x.agesofsiege.engine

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

    private fun MeshBuilder.tower(top: Float, wall: Int, trim: Int, sides: Int = 8) {
        prism(sides, 0.25f, 0.2f, 0.02f, top, wall, shade(wall, 0.85f))
        prism(sides, 0.22f, 0.27f, top, top + 0.07f, trim)
        for (i in 0 until 6) push {
            rotateY(i * TAU / 6f)
            box(0.18f, top + 0.07f, -0.045f, 0.265f, top + 0.16f, 0.045f, wall, trim)
        }
    }

    private fun MeshBuilder.crystal(r: Float, h: Float, color: Int, lean: Float = 0f, turn: Float = 0f) = push {
        rotateY(turn)
        rotateX(lean)
        prism(5, r * 0.7f, r, 0f, h * 0.45f, color)
        cone(5, r, h * 0.45f, h, mix(color, 0xFFFFFF, 0.35f))
    }

    /** Corner towers and ornaments of [skin]; without a skin only the towers that carry guns and marksmen. */
    fun keep(b: MeshBuilder, skin: KeepSkin?, level: Int, archers: Int) = with(b) {
        val top = towerTop(level)
        // Towers with a marksman stay open: front left, front right, back right.
        fun open(corner: Int) = corner !in listOf(3, 0, 1).take(archers)
        if (skin == null) {
            if (archers > 0) corners { tower(top, STONE, 0x8E96A8) }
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
