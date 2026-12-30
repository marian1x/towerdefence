package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Tile
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Small touches on top of the painted ground ([PaintedGround]) and the vegetation ([SceneryArt]). */
internal object TerrainArt {
    /** How strongly plants sway in a chapter. */
    fun wind(theme: LevelTheme): Float = when (theme) {
        LevelTheme.FROST -> 0.45f
        LevelTheme.MARSH -> 0.8f
        LevelTheme.EMBER -> 0.6f
        else -> 1f
    }

    /**
     * Split-rail fences along the roads leaving each gate (outside the field), with a few broken spans and a
     * signpost by the first gate. The Ashen Marches have no fences.
     */
    fun roadside(b: MeshBuilder, w: Int, h: Int, gates: List<Pair<Int, Int>>, theme: LevelTheme, seed: Int) {
        if (theme == LevelTheme.EMBER) return
        val rnd = Random(seed * 7 + 11)
        val post = if (theme == LevelTheme.NIGHT) 0x4A3A2E else 0x6E4A2C
        val rail = if (theme == LevelTheme.NIGHT) 0x5A4636 else 0x9A6E44
        val snow = theme == LevelTheme.FROST
        for ((gi, gate) in gates.withIndex()) {
            val (gx, gy) = gate
            val (dx, dy) = when {
                gx == 0 -> -1 to 0
                gx == w - 1 -> 1 to 0
                gy == 0 -> 0 to -1
                gy == h - 1 -> 0 to 1
                else -> continue
            }
            val ox = gx + 0.5f
            val oz = gy + 0.5f
            for (side in intArrayOf(-1, 1)) {
                // Perpendicular to the road (dx, dy) is (-dy, dx).
                fun px(d: Float, off: Float = 0.9f) = ox + dx * d - dy * side * off
                fun pz(d: Float, off: Float = 0.9f) = oz + dy * d + dx * side * off
                var s = 1.1f
                val endS = 4.6f + rnd.nextFloat() * 1.5f
                while (s < endS) {
                    val s2 = s + 0.62f
                    b.push {
                        translate(px(s), 0f, pz(s))
                        rotateY(rnd.nextFloat() * 0.4f)
                        cbox(0.065f, 0.065f, 0f, 0.34f, post, MeshBuilder.mix(post, 0xFFFFFF, 0.2f))
                        if (snow) cbox(0.08f, 0.08f, 0.34f, 0.38f, 0xF4F8FC)
                    }
                    if (s2 < endS && rnd.nextFloat() < 0.88f) {
                        for (y in floatArrayOf(0.12f, 0.24f)) {
                            val x0 = min(px(s), px(s2)); val x1 = max(px(s), px(s2))
                            val z0 = min(pz(s), pz(s2)); val z1 = max(pz(s), pz(s2))
                            val tw = 0.014f
                            if (dx != 0) b.box(x0, y, z0 - tw, x1, y + 0.04f, z1 + tw, rail, MeshBuilder.mix(rail, 0xFFFFFF, 0.15f))
                            else b.box(x0 - tw, y, z0, x1 + tw, y + 0.04f, z1, rail, MeshBuilder.mix(rail, 0xFFFFFF, 0.15f))
                        }
                    }
                    s = s2
                }
                // A signpost pointing down the road out of the first gate.
                if (gi == 0 && side == 1) {
                    b.push {
                        translate(px(0.95f, 1.12f), 0f, pz(0.95f, 1.12f))
                        cbox(0.07f, 0.07f, 0f, 0.62f, post)
                    }
                    val sx = px(0.95f, 1.12f)
                    val sz = pz(0.95f, 1.12f)
                    val l = 0.36f
                    val signC = 0xC8955A
                    if (dx != 0) b.box(min(sx, sx + dx * l), 0.44f, sz - 0.05f, max(sx, sx + dx * l), 0.56f, sz + 0.05f, signC, 0xDDAE72)
                    else b.box(sx - 0.05f, 0.44f, min(sz, sz + dy * l), sx + 0.05f, 0.56f, max(sz, sz + dy * l), signC, 0xDDAE72)
                }
            }
        }
    }

    private fun grassy(tiles: Array<Tile>, w: Int, h: Int, x: Int, y: Int, gates: List<Pair<Int, Int>>): Boolean {
        val cx = x.coerceIn(0, w - 1)
        val cy = y.coerceIn(0, h - 1)
        // Gates and the road stub leading out of them stay clear.
        if (gates.any { it.first == cx && it.second == cy }) return false
        if (x < 0 || y < 0 || x >= w || y >= h) return true // the margin around the field
        return tiles[y * w + x] == Tile.GRASS
    }

    /** Glowing coals scattered over the Ashen Marches (drawn with the unlit glow material). */
    fun embers(b: MeshBuilder, tiles: Array<Tile>, w: Int, h: Int, gates: List<Pair<Int, Int>>, seed: Int, density: Float) {
        val rnd = Random(seed * 31 + 5)
        for (y in 0 until h) for (x in 0 until w) {
            if (!grassy(tiles, w, h, x, y, gates) || rnd.nextFloat() > 0.35f * density) continue
            val c = if (rnd.nextBoolean()) 0xFF6A1E else 0xFFA238
            b.push {
                translate(x + rnd.nextFloat(), 0.01f, y + rnd.nextFloat())
                ico(0.018f + rnd.nextFloat() * 0.02f, c, 0, jitter = 0.3f, seed = rnd.nextInt(), squashY = 0.6f)
            }
        }
    }

    /** Jagged cracks in the frozen ponds (the ice itself is painted by the ground shader). */
    fun ice(b: MeshBuilder, tiles: Array<Tile>, w: Int, h: Int, seed: Int) {
        val rnd = Random(seed * 17 + 3)
        val crack = 0x5E86AC
        val inset = 0.22f
        for (y in 0 until h) for (x in 0 until w) {
            if (tiles[y * w + x] != Tile.WATER || rnd.nextFloat() >= 0.6f) continue
            var px = x + 0.15f + rnd.nextFloat() * 0.7f
            var pz = y + 0.15f + rnd.nextFloat() * 0.7f
            var a = rnd.nextFloat() * 6.28f
            repeat(3 + rnd.nextInt(4)) {
                val l = 0.12f + rnd.nextFloat() * 0.18f
                val nx = (px + cos(a) * l).coerceIn(x + inset, x + 1f - inset)
                val nz = (pz + sin(a) * l).coerceIn(y + inset, y + 1f - inset)
                val ox = -sin(a) * 0.008f
                val oz = cos(a) * 0.008f
                val yy = 0.031f
                b.triUp(px - ox, yy, pz - oz, px + ox, yy, pz + oz, nx, yy, nz, crack, crack, crack, twoSided = true)
                if (rnd.nextFloat() < 0.35f) {
                    val ba = a + (if (rnd.nextBoolean()) 0.9f else -0.9f)
                    b.triUp(px - ox, yy, pz - oz, px + ox, yy, pz + oz, px + cos(ba) * l * 0.6f, yy, pz + sin(ba) * l * 0.6f, crack, crack, crack, twoSided = true)
                }
                px = nx
                pz = nz
                a += rnd.nextFloat() * 1.2f - 0.6f
            }
        }
    }
}
