package com.marian1x.agesofsiege.engine

import com.google.android.filament.MaterialInstance
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Tile
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A living battlefield, built procedurally per biome: a transparent detail layer over the ground
 * (patches, dry spots, worn road edges, speckles) and one merged mesh of grass tufts and props
 * that sway in the wind (see [Renderer3D.foliageMaterial]).
 */
internal object TerrainArt {
    /** Cartoon outline thickness for procedural trees and props (world units). */
    const val OUTLINE = 0.04f

    /** Ink color of outlines per chapter: warm dark brown, cool navy in the snow, near-black in the ashes. */
    fun inkColor(theme: LevelTheme): Int = when (theme) {
        LevelTheme.FROST -> 0x1A2230
        LevelTheme.NIGHT -> 0x0C1014
        LevelTheme.EMBER -> 0x140C0A
        else -> 0x24180E
    }
    enum class Props { FLOWERS, LEAVES, SNOW, REEDS, EMBERS }

    class Style(
        val grassDark: Int,
        val grassLight: Int,
        val dry: Int,
        val dryAmount: Float,
        val wear: Int,
        val wearAmount: Float,
        val speckA: Int,
        val speckB: Int,
        /** Share of 1/6-tile cells with a speckle. */
        val speckDensity: Float,
        /** Base opacity of the detail layer. */
        val opacity: Float,
        /** Speckles glow (embers). */
        val speckGlow: Float = 0f,
        val tufts: IntArray,
        val tuftsPerTile: Float,
        val tuftHeight: Float,
        val pebble: Int,
        val props: Props,
        val wind: Float = 1f,
        /** Strength of the cloud shadows drifting over the field (0 at night). */
        val clouds: Float = 0.5f,
    )

    fun style(theme: LevelTheme): Style = when (theme) {
        LevelTheme.MEADOW -> Style(
            0x3F8A33, 0x8CC95A, 0xC2B064, 0.45f, 0x8A6A44, 0.8f, 0xF6F2E4, 0xF3C94A, 0.05f, 0.34f,
            tufts = intArrayOf(0x3F7F2C, 0x56A03A, 0x6DB447), tuftsPerTile = 3.2f, tuftHeight = 0.2f,
            pebble = 0xA9A7A0, props = Props.FLOWERS,
        )
        LevelTheme.AUTUMN -> Style(
            0x7E7430, 0xC29A40, 0xB4642C, 0.55f, 0x7A5434, 0.8f, 0xD6522A, 0xE9A63B, 0.09f, 0.4f,
            tufts = intArrayOf(0x8F7A30, 0xB58E3A, 0x7A6A2A), tuftsPerTile = 2.6f, tuftHeight = 0.22f,
            pebble = 0xA39A8C, props = Props.LEAVES,
        )
        LevelTheme.FROST -> Style(
            0xB9CCDD, 0xF6FAFE, 0x8C9DB0, 0.3f, 0x7F8C99, 0.7f, 0xFFFFFF, 0xCFE3F6, 0.05f, 0.52f,
            tufts = intArrayOf(0x6F8C74, 0x8AA68C, 0xA9BFAA), tuftsPerTile = 1.1f, tuftHeight = 0.15f,
            pebble = 0x8E99A6, props = Props.SNOW, wind = 0.45f, clouds = 0.32f,
        )
        LevelTheme.NIGHT -> Style(
            0x244A38, 0x4A7A58, 0x5A665A, 0.3f, 0x4A4652, 0.75f, 0x9FC8FF, 0xE6DEFF, 0.035f, 0.36f,
            speckGlow = 0.6f,
            tufts = intArrayOf(0x34604A, 0x46765A, 0x2C5040), tuftsPerTile = 2.8f, tuftHeight = 0.2f,
            pebble = 0x7C7E8A, props = Props.FLOWERS, clouds = 0f,
        )
        LevelTheme.MARSH -> Style(
            0x435A2A, 0x788A42, 0x55442C, 0.6f, 0x4A3C28, 0.85f, 0xC9D46A, 0x8FB04A, 0.04f, 0.42f,
            tufts = intArrayOf(0x56722F, 0x6F8C3C, 0x465E26), tuftsPerTile = 3f, tuftHeight = 0.26f,
            pebble = 0x7D7660, props = Props.REEDS, wind = 0.8f,
        )
        LevelTheme.EMBER -> Style(
            0x342824, 0x5C483C, 0x221A17, 0.65f, 0x2C221E, 0.85f, 0xFF7A2A, 0xFFB24A, 0.035f, 0.46f,
            speckGlow = 2.2f,
            tufts = intArrayOf(0x5A4834, 0x6E5A3C, 0x4A3A2A), tuftsPerTile = 1.4f, tuftHeight = 0.16f,
            pebble = 0x4A403C, props = Props.EMBERS, wind = 0.6f, clouds = 0.35f,
        )
    }

    /** Offline Evolution base: the land changes a little with the era. */
    fun style(era: Era): Style = when (era) {
        Era.MEDIEVAL, Era.MODERN -> style(LevelTheme.MEADOW)
        Era.GUNPOWDER -> style(LevelTheme.MEADOW).let {
            Style(it.grassDark, 0x9FC25A, it.dry, 0.6f, it.wear, it.wearAmount, it.speckA, it.speckB, 0.04f, it.opacity,
                tufts = it.tufts, tuftsPerTile = it.tuftsPerTile, tuftHeight = it.tuftHeight, pebble = it.pebble, props = it.props)
        }
        Era.INDUSTRIAL -> Style(
            0x4E6A3E, 0x7E8E5E, 0x8A8270, 0.6f, 0x5E5648, 0.85f, 0x9A9A92, 0x6E6E68, 0.06f, 0.42f,
            tufts = intArrayOf(0x4E6E38, 0x627E46), tuftsPerTile = 2f, tuftHeight = 0.18f,
            pebble = 0x77767A, props = Props.FLOWERS,
        )
        Era.CYBERPUNK -> style(LevelTheme.NIGHT).let {
            Style(it.grassDark, it.grassLight, it.dry, it.dryAmount, it.wear, it.wearAmount, 0xFF4FD8, 0x4FE8FF, 0.04f, it.opacity,
                speckGlow = 2.4f, tufts = it.tufts, tuftsPerTile = it.tuftsPerTile, tuftHeight = it.tuftHeight,
                pebble = it.pebble, props = Props.FLOWERS, clouds = 0f)
        }
    }

    private fun lin(c: Int, a: Float, mi: MaterialInstance, name: String) {
        mi.setParameter(
            name,
            MeshBuilder.srgbToLinear(c shr 16 and 0xff),
            MeshBuilder.srgbToLinear(c shr 8 and 0xff),
            MeshBuilder.srgbToLinear(c and 0xff),
            a,
        )
    }

    fun applyStyle(mi: MaterialInstance, s: Style) {
        lin(s.grassDark, 1f, mi, "grassDark")
        lin(s.grassLight, 1f, mi, "grassLight")
        lin(s.dry, s.dryAmount, mi, "dry")
        lin(s.wear, s.wearAmount, mi, "wear")
        lin(s.speckA, 1f, mi, "speckA")
        lin(s.speckB, 1f, mi, "speckB")
        mi.setParameter("detail", s.speckDensity, s.opacity, s.speckGlow, s.clouds)
    }

    /** Vertex color whose *linear* channels are [r] and [g] (the upload converts sRGB to linear). */
    private fun linearColor(r: Float, g: Float): Int {
        fun enc(v: Float) = (v.coerceIn(0f, 1f).pow(1f / 2.2f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (enc(r) shl 16) or (enc(g) shl 8)
    }

    /**
     * The detail layer: a grid over the battlefield plus a margin. Red = worn ground near roads and gates,
     * green = opacity (fades out at the island's edge).
     */
    fun overlay(b: MeshBuilder, tiles: Array<Tile>, w: Int, h: Int, gates: List<Pair<Int, Int>>, margin: Float = 1.6f) {
        val sub = 2
        val x0 = -margin
        val z0 = -margin
        val nx = ((w + 2 * margin) * sub).toInt()
        val nz = ((h + 2 * margin) * sub).toInt()
        val step = 1f / sub
        // Distance (in tiles) to the nearest road or gate, for worn edges.
        val roadDist = FloatArray((nx + 1) * (nz + 1)) { 9f }
        val roads = ArrayList<Pair<Int, Int>>()
        for (y in 0 until h) for (x in 0 until w) if (tiles[y * w + x] == Tile.ROAD) roads += x to y
        roads += gates
        for (j in 0..nz) for (i in 0..nx) {
            val px = x0 + i * step
            val pz = z0 + j * step
            var best = 9f
            for ((rx, ry) in roads) {
                val dx = max(abs(px - (rx + 0.5f)) - 0.5f, 0f)
                val dz = max(abs(pz - (ry + 0.5f)) - 0.5f, 0f)
                val d = sqrt(dx * dx + dz * dz)
                if (d < best) best = d
            }
            roadDist[j * (nx + 1) + i] = best
        }
        fun color(i: Int, j: Int): Int {
            val px = x0 + i * step
            val pz = z0 + j * step
            val edge = min(min(px - x0, (w + margin) - px), min(pz - z0, (h + margin) - pz))
            val fade = (edge / 0.9f).coerceIn(0f, 1f)
            val d = roadDist[j * (nx + 1) + i]
            val wear = ((0.55f - d) / 0.55f).coerceIn(0f, 1f)
            return linearColor(wear, fade)
        }
        val y = 0.006f
        for (j in 0 until nz) for (i in 0 until nx) {
            val ax = x0 + i * step
            val az = z0 + j * step
            val c00 = color(i, j); val c10 = color(i + 1, j); val c11 = color(i + 1, j + 1); val c01 = color(i, j + 1)
            b.triUp(ax, y, az + step, ax + step, y, az + step, ax + step, y, az, c01, c11, c10)
            b.triUp(ax, y, az + step, ax + step, y, az, ax, y, az, c01, c10, c00)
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

    private fun shade(c: Int, f: Float): Int = MeshBuilder.mix(0x000000, c, f)

    /** One tuft: a fan of blades leaning outward, darker at the root. */
    private fun MeshBuilder.tuft(x: Float, z: Float, rnd: Random, s: Style, height: Float) {
        val blades = 3 + rnd.nextInt(3)
        val base = s.tufts[rnd.nextInt(s.tufts.size)]
        val rot = rnd.nextFloat() * 6.283f
        for (k in 0 until blades) {
            val a = rot + k * 6.283f / blades + rnd.nextFloat() * 0.5f
            val ca = cos(a)
            val sa = sin(a)
            val hgt = height * (0.6f + rnd.nextFloat() * 0.6f)
            val lean = hgt * (0.25f + rnd.nextFloat() * 0.35f)
            val wid = 0.028f + rnd.nextFloat() * 0.018f
            val tip = MeshBuilder.mix(base, 0xFFFFFF, 0.22f + rnd.nextFloat() * 0.14f)
            triUp(
                x - sa * wid, 0.004f, z + ca * wid,
                x + sa * wid, 0.004f, z - ca * wid,
                x + ca * lean, hgt, z + sa * lean,
                shade(base, 0.8f), shade(base, 0.8f), tip, twoSided = true,
            )
        }
    }

    private fun MeshBuilder.flower(x: Float, z: Float, rnd: Random, petal: Int, height: Float) {
        val stem = 0x4E8A34
        val hgt = height * (0.8f + rnd.nextFloat() * 0.5f)
        triUp(x - 0.01f, 0.004f, z, x + 0.01f, 0.004f, z, x, hgt, z, stem, stem, stem, twoSided = true)
        val r = 0.04f
        for (k in 0 until 4) {
            val a = k * 1.5708f + rnd.nextFloat() * 0.3f
            triUp(x, hgt, z, x + cos(a) * r, hgt + 0.004f, z + sin(a) * r, x + cos(a + 0.9f) * r, hgt + 0.004f, z + sin(a + 0.9f) * r, 0xFFF2A0, petal, petal, twoSided = true)
        }
    }

    private fun MeshBuilder.pebble(x: Float, z: Float, rnd: Random, c: Int) {
        push {
            translate(x, 0.008f, z)
            rotateY(rnd.nextFloat() * 6.28f)
            ico(0.028f + rnd.nextFloat() * 0.03f, MeshBuilder.mix(c, 0xFFFFFF, rnd.nextFloat() * 0.15f), 0, jitter = 0.25f, seed = rnd.nextInt(), squashY = 0.55f)
        }
    }

    private fun MeshBuilder.leaf(x: Float, z: Float, rnd: Random) {
        val colors = intArrayOf(0xD6522A, 0xE9A63B, 0xB8402A, 0xF0C24A, 0x9A5A2A)
        val c = colors[rnd.nextInt(colors.size)]
        val a = rnd.nextFloat() * 6.28f
        val l = 0.05f + rnd.nextFloat() * 0.03f
        val ca = cos(a) * l
        val sa = sin(a) * l
        val y = 0.009f + rnd.nextFloat() * 0.004f
        triUp(x - ca, y, z - sa, x - sa * 0.5f, y + 0.006f, z + ca * 0.5f, x + ca, y, z + sa, c, c, shade(c, 0.85f), twoSided = true)
        triUp(x - ca, y, z - sa, x + ca, y, z + sa, x + sa * 0.5f, y + 0.006f, z - ca * 0.5f, c, shade(c, 0.85f), c, twoSided = true)
    }

    private fun MeshBuilder.snowMound(x: Float, z: Float, rnd: Random) {
        push {
            translate(x, 0f, z)
            ico(0.12f + rnd.nextFloat() * 0.14f, 0xF4F8FC, 1, jitter = 0.18f, seed = rnd.nextInt(), squashY = 0.28f)
        }
    }

    private fun MeshBuilder.reed(x: Float, z: Float, rnd: Random) {
        val stem = intArrayOf(0x6F8C3C, 0x8A9A4A, 0x5E7A30)[rnd.nextInt(3)]
        val hgt = 0.34f + rnd.nextFloat() * 0.22f
        val lean = rnd.nextFloat() * 0.06f
        triUp(x - 0.014f, 0.004f, z, x + 0.014f, 0.004f, z, x + lean, hgt, z, shade(stem, 0.8f), shade(stem, 0.8f), stem, twoSided = true)
        triUp(x, 0.004f, z - 0.014f, x, 0.004f, z + 0.014f, x + lean, hgt, z, shade(stem, 0.8f), shade(stem, 0.8f), stem, twoSided = true)
        if (rnd.nextFloat() < 0.55f) {
            // Cattail head.
            val c = 0x6A4528
            val y0 = hgt * 0.72f
            val tx = x + lean * 0.72f
            triUp(tx - 0.018f, y0, z, tx + 0.018f, y0, z, tx, y0 + 0.09f, z, c, c, c, twoSided = true)
            triUp(tx, y0, z - 0.018f, tx, y0, z + 0.018f, tx, y0 + 0.09f, z, c, c, c, twoSided = true)
        }
    }

    /**
     * Grass tufts and biome props over every free grass tile (and the margin), merged into one mesh.
     * [occupied] tiles (trees, rocks) get none. [density] scales the amount (Low quality halves it).
     */
    fun foliage(
        b: MeshBuilder, solids: MeshBuilder, tiles: Array<Tile>, w: Int, h: Int, gates: List<Pair<Int, Int>>, s: Style, seed: Int,
        density: Float, margin: Int = 1,
    ) {
        val rnd = Random(seed)
        for (y in -margin until h + margin) for (x in -margin until w + margin) {
            if (!grassy(tiles, w, h, x, y, gates)) continue
            val nearWater = (-1..1).any { dy -> (-1..1).any { dx ->
                val tx = x + dx; val ty = y + dy
                tx in 0 until w && ty in 0 until h && tiles[ty * w + tx] == Tile.WATER
            } }
            val nearRoad = (-1..1).any { dy -> (-1..1).any { dx ->
                val tx = x + dx; val ty = y + dy
                tx in 0 until w && ty in 0 until h && tiles[ty * w + tx] == Tile.ROAD
            } }
            // More grass along edges of roads and water, as in real fields.
            var n = s.tuftsPerTile * density * (if (nearRoad || nearWater) 1.35f else 1f)
            while (n > 0f) {
                if (n < 1f && rnd.nextFloat() > n) break
                n -= 1f
                b.tuft(x + 0.08f + rnd.nextFloat() * 0.84f, y + 0.08f + rnd.nextFloat() * 0.84f, rnd, s, s.tuftHeight)
            }
            if (rnd.nextFloat() < 0.28f * density) solids.pebble(x + rnd.nextFloat(), y + rnd.nextFloat(), rnd, s.pebble)
            when (s.props) {
                Props.FLOWERS -> {
                    if (rnd.nextFloat() < 0.45f * density) {
                        val petal = if (rnd.nextBoolean()) s.speckA else s.speckB
                        repeat(1 + rnd.nextInt(3)) {
                            b.flower(x + 0.15f + rnd.nextFloat() * 0.7f, y + 0.15f + rnd.nextFloat() * 0.7f, rnd, petal, s.tuftHeight * 0.9f)
                        }
                    }
                }
                Props.LEAVES -> repeat((rnd.nextFloat() * 3.2f * density).toInt()) {
                    b.leaf(x + rnd.nextFloat(), y + rnd.nextFloat(), rnd)
                }
                Props.SNOW -> if (rnd.nextFloat() < 0.22f * density) solids.snowMound(x + 0.2f + rnd.nextFloat() * 0.6f, y + 0.2f + rnd.nextFloat() * 0.6f, rnd)
                Props.REEDS -> {
                    val chance = if (nearWater) 0.9f else 0.18f
                    if (rnd.nextFloat() < chance * density) repeat(2 + rnd.nextInt(4)) {
                        b.reed(x + 0.1f + rnd.nextFloat() * 0.8f, y + 0.1f + rnd.nextFloat() * 0.8f, rnd)
                    }
                }
                Props.EMBERS -> Unit // glowing specks are a separate unlit mesh (see [embers])
            }
        }
    }

    // ------------------------------------------------------------------ forest frame

    private fun MeshBuilder.roundTree(x: Float, z: Float, rnd: Random, greens: IntArray, size: Float, detail: Int = 1) {
        val trunk = 0x6B4A2E
        push {
            translate(x, 0f, z)
            rotateY(rnd.nextFloat() * 6.28f)
            prism(6, 0.09f * size, 0.07f * size, 0f, 0.55f * size, trunk, MeshBuilder.mix(trunk, 0x000000, 0.2f))
            // A cloud of 3-4 chunky blobs, darker below and sunlit on top.
            val blobs = 3 + rnd.nextInt(2)
            for (k in 0 until blobs) {
                val c = greens[rnd.nextInt(greens.size)]
                val a = k * 6.28f / blobs + rnd.nextFloat()
                val r = (0.34f + rnd.nextFloat() * 0.18f) * size
                val ox = if (k == 0) 0f else cos(a) * 0.26f * size
                val oz = if (k == 0) 0f else sin(a) * 0.26f * size
                val oy = (0.78f + (if (k == 0) 0.22f else rnd.nextFloat() * 0.14f)) * size
                push {
                    translate(ox, oy, oz)
                    ico(r, c, detail, jitter = 0.16f, seed = rnd.nextInt(), squashY = 0.86f)
                }
            }
        }
    }

    private fun MeshBuilder.pine(x: Float, z: Float, rnd: Random, green: Int, snow: Boolean, size: Float) {
        push {
            translate(x, 0f, z)
            rotateY(rnd.nextFloat() * 6.28f)
            prism(6, 0.07f * size, 0.06f * size, 0f, 0.3f * size, 0x5A3E26)
            var y = 0.22f * size
            var r = 0.5f * size
            for (k in 0 until 3) {
                val h = 0.62f * size
                val c = MeshBuilder.mix(green, 0xFFFFFF, k * 0.06f)
                prism(7, r, 0.02f, y, y + h, c, c)
                // Snow wraps the upper part of each tier (slightly wider than the cone there).
                if (snow) prism(7, r * 0.6f, 0.012f, y + h * 0.42f, y + h * 1.03f, 0xF4F8FC, 0xFFFFFF)
                y += h * 0.55f
                r *= 0.74f
            }
        }
    }

    private fun MeshBuilder.deadTree(x: Float, z: Float, rnd: Random, size: Float) {
        val c = 0x3A302C
        push {
            translate(x, 0f, z)
            rotateY(rnd.nextFloat() * 6.28f)
            prism(5, 0.08f * size, 0.04f * size, 0f, 1.1f * size, c)
            for (k in 0 until 3) push {
                translate(0f, (0.45f + k * 0.2f) * size, 0f)
                rotateY(k * 2.1f + rnd.nextFloat())
                rotateZ(0.9f + rnd.nextFloat() * 0.3f)
                prism(4, 0.035f * size, 0.012f * size, 0f, 0.42f * size, c)
            }
        }
    }

    private fun MeshBuilder.rockPile(x: Float, z: Float, rnd: Random, c: Int) {
        repeat(2 + rnd.nextInt(3)) {
            push {
                translate(x + (rnd.nextFloat() - 0.5f) * 0.5f, 0f, z + (rnd.nextFloat() - 0.5f) * 0.5f)
                ico(0.1f + rnd.nextFloat() * 0.16f, MeshBuilder.mix(c, 0xFFFFFF, rnd.nextFloat() * 0.18f), 0, jitter = 0.3f, seed = rnd.nextInt(), squashY = 0.7f)
            }
        }
    }

    private fun MeshBuilder.haystack(x: Float, z: Float) {
        push {
            translate(x, 0f, z)
            prism(9, 0.3f, 0.26f, 0f, 0.22f, 0xD9B54A, 0xE8C860)
            prism(9, 0.26f, 0.02f, 0.22f, 0.5f, 0xE3BE52, 0xF0D070)
        }
    }

    private fun MeshBuilder.logPile(x: Float, z: Float, rnd: Random) {
        push {
            translate(x, 0f, z)
            rotateY(rnd.nextFloat() * 6.28f)
            for ((i, pos) in listOf(-0.11f to 0.07f, 0.11f to 0.07f, 0f to 0.2f).withIndex()) push {
                translate(pos.first, pos.second, 0f)
                rotateX(MeshBuilder.TAU / 4f)
                prism(7, 0.075f, 0.075f, -0.32f + i * 0.03f, 0.32f, 0x7A5432, 0xC9A06A)
            }
        }
    }

    private fun MeshBuilder.barrels(x: Float, z: Float, rnd: Random) {
        repeat(1 + rnd.nextInt(3)) {
            push {
                translate(x + (rnd.nextFloat() - 0.5f) * 0.4f, 0f, z + (rnd.nextFloat() - 0.5f) * 0.4f)
                prism(8, 0.11f, 0.12f, 0f, 0.15f, 0x8A5A32)
                prism(8, 0.12f, 0.11f, 0.15f, 0.3f, 0x8A5A32, 0x9A6A3E)
                prism(8, 0.125f, 0.125f, 0.07f, 0.09f, 0x5A5A60)
                prism(8, 0.125f, 0.125f, 0.21f, 0.23f, 0x5A5A60)
            }
        }
    }

    private fun greens(theme: LevelTheme): IntArray = when (theme) {
        LevelTheme.AUTUMN -> intArrayOf(0xD08A34, 0xE2AE48, 0xA85A30, 0x8E9A42, 0x6E8A3A, 0xC8963E)
        LevelTheme.MARSH -> intArrayOf(0x5E7A34, 0x6F8A3C, 0x4E6A2C)
        LevelTheme.NIGHT -> intArrayOf(0x24503A, 0x2E5E46, 0x1E4232)
        else -> intArrayOf(0x3F8A32, 0x4FA03A, 0x5DB044, 0x37782C)
    }

    private fun MeshBuilder.boulder(x: Float, z: Float, r: Float, rnd: Random, c: Int, snow: Boolean) {
        push {
            translate(x, 0f, z)
            rotateY(rnd.nextFloat() * 6.28f)
            ico(r, c, 1, jitter = 0.22f, seed = rnd.nextInt(), squashY = 0.72f)
            // Sunlit, mossy or snowy top so the rock reads as a chunky painted shape.
            translate(0f, r * 0.34f, 0f)
            val top = if (snow) 0xF2F6FA else MeshBuilder.mix(c, 0xFFFFFF, 0.22f)
            ico(r * 0.78f, top, 1, jitter = 0.18f, seed = rnd.nextInt(), squashY = 0.5f)
        }
    }

    /**
     * A tree clump or boulder pile on an obstacle tile inside the field, in the forest's style (with outline in
     * [ink]). [kind] 1 = rocks, otherwise trees; [variant] seeds the arrangement.
     */
    fun fieldObstacle(b: MeshBuilder, ink: MeshBuilder, tx: Int, ty: Int, kind: Int, variant: Int, theme: LevelTheme) {
        val rnd = Random(variant * 7919 + tx * 131 + ty)
        val cx = tx + 0.5f
        val cz = ty + 0.5f
        val start = b.vertexCount
        if (kind == 1) {
            val c = when (theme) {
                LevelTheme.FROST -> 0x9AA6B4
                LevelTheme.EMBER -> 0x4A3E3A
                LevelTheme.MARSH -> 0x6E7466
                else -> 0x8E8A80
            }
            val snow = theme == LevelTheme.FROST
            b.boulder(cx - 0.08f, cz - 0.04f, 0.3f + rnd.nextFloat() * 0.06f, rnd, c, snow)
            b.boulder(cx + 0.24f, cz + 0.2f, 0.14f + rnd.nextFloat() * 0.05f, rnd, MeshBuilder.mix(c, 0x000000, 0.08f), snow)
            if (rnd.nextBoolean()) b.boulder(cx - 0.26f, cz + 0.26f, 0.1f, rnd, c, snow)
            b.outlineInto(ink, start, OUTLINE * 0.75f)
            return
        }
        val greens = greens(theme)
        // One big tree with one or two smaller ones around it, all inside the tile.
        val a = rnd.nextFloat() * 6.28f
        val spots = listOf(
            Triple(cx + cos(a) * 0.1f, cz + sin(a) * 0.1f, 0.62f + rnd.nextFloat() * 0.08f),
            Triple(cx + cos(a + 2.4f) * 0.28f, cz + sin(a + 2.4f) * 0.28f, 0.42f + rnd.nextFloat() * 0.08f),
            Triple(cx + cos(a + 4.1f) * 0.3f, cz + sin(a + 4.1f) * 0.3f, 0.36f + rnd.nextFloat() * 0.08f),
        ).take(if (rnd.nextFloat() < 0.6f) 3 else 2)
        for ((px, pz, size) in spots) {
            when (theme) {
                LevelTheme.FROST -> b.pine(px, pz, rnd, if (rnd.nextBoolean()) 0x2E5E48 else 0x3A6E54, snow = true, size = size * 1.25f)
                LevelTheme.EMBER -> b.deadTree(px, pz, rnd, size * 1.1f)
                LevelTheme.NIGHT -> if (rnd.nextFloat() < 0.4f) b.pine(px, pz, rnd, 0x1E4232, snow = false, size = size * 1.2f)
                    else b.roundTree(px, pz, rnd, greens, size, 1)
                else -> if (variant % 5 == 0) b.pine(px, pz, rnd, 0x2F6A3E, snow = false, size = size * 1.2f)
                    else b.roundTree(px, pz, rnd, greens, size, 1)
            }
        }
        b.outlineInto(ink, start, OUTLINE * 0.8f)
    }

    /**
     * Split-rail fences along the roads leaving each gate (outside the field), with a few broken spans and a
     * signpost by the first gate, all outlined into [ink]. The Ashen Marches have no fences.
     */
    fun roadside(b: MeshBuilder, ink: MeshBuilder, w: Int, h: Int, gates: List<Pair<Int, Int>>, theme: LevelTheme, seed: Int) {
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
            val start = b.vertexCount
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
            b.outlineInto(ink, start, 0.016f)
        }
    }

    /**
     * A dense forest framing the battlefield (stylized per chapter) with props near its edge. Nothing grows on
     * roads ([roadAt] > 0.18). Trees thin out right at the field's border. The first rows go into [near]
     * (rounder, casting shadows); the rest into [far] (chunkier, no shadows) to keep the triangle count low.
     * Every tree and prop also gets a cartoon outline shell in [ink].
     */
    fun forest(
        near: MeshBuilder, far: MeshBuilder, ink: MeshBuilder, w: Int, h: Int, theme: LevelTheme, seed: Int, density: Float,
        roadAt: (Float, Float) -> Float, reach: Int = 7,
    ) {
        val rnd = Random(seed * 13 + 1)
        val greens = greens(theme)
        for (y in -reach until h + reach) for (x in -reach until w + reach) {
            if (x in 0 until w && y in 0 until h) continue
            val d = max(max(-x, x - (w - 1)), max(-y, y - (h - 1))).toFloat() // tiles outside the field
            val chance = (if (d <= 1f) 0.35f else if (d <= 2f) 0.7f else 0.9f) * density
            val b = if (d <= 2f) near else far
            val detail = if (d <= 1f) 1 else 0
            var n = chance
            while (n > 0f) {
                if (n < 1f && rnd.nextFloat() > n) break
                n -= 1f
                val px = x + 0.1f + rnd.nextFloat() * 0.8f
                val pz = y + 0.1f + rnd.nextFloat() * 0.8f
                if (roadAt(px, pz) > 0.18f) continue
                val size = 0.95f + rnd.nextFloat() * 0.55f + min(d, 4f) * 0.06f
                val start = b.vertexCount
                when (theme) {
                    LevelTheme.FROST -> b.pine(px, pz, rnd, if (rnd.nextBoolean()) 0x2E5E48 else 0x3A6E54, snow = true, size = size)
                    LevelTheme.EMBER -> if (rnd.nextFloat() < 0.6f) b.deadTree(px, pz, rnd, size) else b.rockPile(px, pz, rnd, 0x4A3E3A)
                    LevelTheme.NIGHT -> if (rnd.nextFloat() < 0.35f) b.pine(px, pz, rnd, 0x1E4232, snow = false, size = size)
                        else b.roundTree(px, pz, rnd, greens, size, detail)
                    else -> if (rnd.nextFloat() < 0.18f) b.pine(px, pz, rnd, 0x2F6A3E, snow = false, size = size)
                        else b.roundTree(px, pz, rnd, greens, size, detail)
                }
                b.outlineInto(ink, start, OUTLINE)
            }
            // Props at the forest's edge, next to the field.
            if (d <= 2f && rnd.nextFloat() < 0.16f * density) {
                val px = x + 0.5f
                val pz = y + 0.5f
                if (roadAt(px, pz) > 0.1f) continue
                val start = near.vertexCount
                when {
                    theme == LevelTheme.EMBER || theme == LevelTheme.FROST -> near.rockPile(px, pz, rnd, if (theme == LevelTheme.FROST) 0x9AA6B4 else 0x4A3E3A)
                    rnd.nextFloat() < 0.35f && (theme == LevelTheme.MEADOW || theme == LevelTheme.AUTUMN) -> near.haystack(px, pz)
                    rnd.nextFloat() < 0.5f -> near.logPile(px, pz, rnd)
                    rnd.nextFloat() < 0.5f -> near.barrels(px, pz, rnd)
                    else -> near.rockPile(px, pz, rnd, 0x8E8A80)
                }
                near.outlineInto(ink, start, OUTLINE * 0.7f)
            }
        }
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

    /** Frozen ponds: a glossy sheet of ice ([surface], crystal material), frosty rims and jagged cracks ([b]). */
    fun ice(b: MeshBuilder, surface: MeshBuilder, tiles: Array<Tile>, w: Int, h: Int, seed: Int, cracksOnly: Boolean = false) {
        val rnd = Random(seed * 17 + 3)
        val crack = 0x5E86AC
        val iceA = 0x9CC6E6
        val iceB = 0xC4E0F4
        for (y in 0 until h) for (x in 0 until w) {
            if (tiles[y * w + x] != Tile.WATER) continue
            // Ice sheet: clear and frosted blues blending smoothly across the pond (continuous per-corner colors).
            fun ice(px: Float, pz: Float): Int {
                val f = 0.5f + 0.32f * sin(px * 1.7f + pz * 0.9f) * cos(pz * 1.3f - px * 0.6f) + 0.18f * sin(px * 4.1f - pz * 3.3f)
                return MeshBuilder.mix(iceA, iceB, f.coerceIn(0f, 1f))
            }
            // Painted ponds (PaintedGround) already draw the rounded sheet and its rim: only add cracks, kept inside.
            val lo = if (cracksOnly) 0.22f else 0f
            if (!cracksOnly) for (k in 0 until 4) {
                val px = x + (k % 2) * 0.5f
                val pz = y + (k / 2) * 0.5f
                val yy = 0.027f
                surface.triUp(px, yy, pz + 0.5f, px + 0.5f, yy, pz + 0.5f, px + 0.5f, yy, pz, ice(px, pz + 0.5f), ice(px + 0.5f, pz + 0.5f), ice(px + 0.5f, pz))
                surface.triUp(px, yy, pz + 0.5f, px + 0.5f, yy, pz, px, yy, pz, ice(px, pz + 0.5f), ice(px + 0.5f, pz), ice(px, pz))
            }
            if (rnd.nextFloat() < 0.6f) {
                var px = x + 0.15f + rnd.nextFloat() * 0.7f
                var pz = y + 0.15f + rnd.nextFloat() * 0.7f
                var a = rnd.nextFloat() * 6.28f
                repeat(3 + rnd.nextInt(4)) {
                    val l = 0.12f + rnd.nextFloat() * 0.18f
                    val nx = (px + cos(a) * l).coerceIn(x + lo, x + 1f - lo)
                    val nz = (pz + sin(a) * l).coerceIn(y + lo, y + 1f - lo)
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
            if (cracksOnly) continue
            // Frosted rim where the ice meets a non-ice neighbor.
            val rim = 0xF2F8FF
            val t = 0.09f
            val yy = 0.03f
            fun open(dx: Int, dy: Int): Boolean {
                val tx = x + dx; val ty = y + dy
                return tx !in 0 until w || ty !in 0 until h || tiles[ty * w + tx] != Tile.WATER
            }
            if (open(0, -1)) b.triUpQuad(x.toFloat(), y.toFloat(), x + 1f, y + t, yy, rim)
            if (open(0, 1)) b.triUpQuad(x.toFloat(), y + 1f - t, x + 1f, y + 1f, yy, rim)
            if (open(-1, 0)) b.triUpQuad(x.toFloat(), y.toFloat(), x + t, y + 1f, yy, rim)
            if (open(1, 0)) b.triUpQuad(x + 1f - t, y.toFloat(), x + 1f, y + 1f, yy, rim)
        }
    }

    private fun MeshBuilder.triUpQuad(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, c: Int, twoSided: Boolean = true) {
        triUp(x0, y, z1, x1, y, z1, x1, y, z0, c, c, c, twoSided = twoSided)
        triUp(x0, y, z1, x1, y, z0, x0, y, z0, c, c, c, twoSided = twoSided)
    }
}
