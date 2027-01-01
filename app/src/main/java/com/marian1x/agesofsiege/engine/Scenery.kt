package com.marian1x.agesofsiege.engine

import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Tile
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Everything that grows or lies around on a painted battlefield, ready to upload. */
internal class Scenery {
    /** Trees and undergrowth by map chunk (so off-screen parts are culled); near ones cast shadows. */
    val near = HashMap<Int, MeshBuilder>()
    val far = HashMap<Int, MeshBuilder>()
    /** Grass, flowers and ferns that sway in the wind. */
    val plants = MeshBuilder()
    /** Rocks, logs, fences: things that stand still. */
    val solids = MeshBuilder()
    /** Soft shade for the floor ([PaintedGround.bake]). */
    val shades = ArrayList<PaintedGround.Shade>()

    fun chunk(map: HashMap<Int, MeshBuilder>, x: Float, z: Float): MeshBuilder =
        map.getOrPut(((x + 20f) / 11f).toInt() * 16 + ((z + 20f) / 11f).toInt()) { MeshBuilder() }
}

/**
 * Stylized vegetation and rocks. Each kind is modelled once per chapter as a few prototypes (overlapping leaves
 * around soft-shaded lobes, chiselled boulders, arching ferns) and stamped many times over the map.
 */
internal object SceneryArt {
    /** Leaf colors from the shaded inside of a crown to its sunlit top. */
    private class Ramp(val deep: Int, val mid: Int, val light: Int) {
        fun at(t: Float): Int = if (t < 0.5f) MeshBuilder.mix(deep, mid, max(t, 0f) * 2f) else MeshBuilder.mix(mid, light, min(t, 1f) * 2f - 1f)
    }

    private class Look(
        val leaves: List<Ramp>, val pines: List<Ramp>, val grass: Ramp, val fern: Ramp,
        val rock: Int, val rockTop: Int, val petals: IntArray, val pineShare: Float,
        /** The big formations around the field: rock face and whatever covers their tops. */
        val crag: Int, val cragTop: Int,
        val snow: Boolean = false, val dead: Boolean = false,
    )

    private fun look(theme: LevelTheme): Look = when (theme) {
        LevelTheme.MEADOW -> Look(
            listOf(Ramp(0x255C34, 0x458C3C, 0x86BE4E), Ramp(0x336E30, 0x629E3C, 0xA2CC56), Ramp(0x205638, 0x387C40, 0x6CAE4C)),
            listOf(Ramp(0x1C5842, 0x2F8252, 0x78BC68)),
            Ramp(0x4F8A30, 0x74AC3E, 0xB2DA62), Ramp(0x2F7034, 0x55A03C, 0xA2D458),
            0x7E838C, 0xACB0B0, intArrayOf(0xFFFFFF, 0xF25C54, 0xFFD84A, 0x6FA8F0), 0.22f,
            0x858A92, 0x6E9A44,
        )
        LevelTheme.AUTUMN -> Look(
            listOf(Ramp(0x94442A, 0xD07A30, 0xF2B848), Ramp(0x9C5A24, 0xDC9C34, 0xF8D45E), Ramp(0x7A3426, 0xBC5030, 0xE88A48), Ramp(0x56702E, 0x8CA03C, 0xC8C858)),
            listOf(Ramp(0x2C5A3A, 0x4E8048, 0x92AE5C)),
            Ramp(0x7E7A30, 0xA8A03E, 0xDCCB66), Ramp(0x7A6A2A, 0xB08C36, 0xE2BC58),
            0x938C84, 0xCBC2B4, intArrayOf(0xF6E7C8, 0xE4572E, 0xF3B33D, 0xB05A8C), 0.14f,
            0xA07E6C, 0xD6B48E,
        )
        LevelTheme.FROST -> Look(
            listOf(Ramp(0x2A5E5C, 0x4E8C82, 0xE8F2F8)),
            listOf(Ramp(0x1D4E50, 0x347268, 0x5E9A88), Ramp(0x24565E, 0x3C7E7C, 0x6CA8A0)),
            Ramp(0x3A84C4, 0x68B0EA, 0xB4E2FF), Ramp(0x2F78BC, 0x56A4E4, 0xA8DCFF),
            0x8294A8, 0xF4F8FC, intArrayOf(0xBFE0FF, 0xFFFFFF, 0xA8C8F0), 1f,
            0x7088A8, 0xF6F6F0, snow = true,
        )
        LevelTheme.NIGHT -> Look(
            listOf(Ramp(0x1C4048, 0x2F6A62, 0x64A88C), Ramp(0x20484A, 0x3A7A66, 0x7CBC94)),
            listOf(Ramp(0x173A44, 0x28605E, 0x529080)),
            Ramp(0x2C5E50, 0x46846A, 0x82BC92), Ramp(0x265850, 0x40846C, 0x7CC09A),
            0x6E7488, 0xA2AAC0, intArrayOf(0xCFE4FF, 0xB9A4FF, 0x8FE8E0), 0.35f,
            0x626A84, 0x4C8A78,
        )
        LevelTheme.MARSH -> Look(
            listOf(Ramp(0x3E5628, 0x68823A, 0xA8B458), Ramp(0x4A5A28, 0x7C8A3C, 0xBCB860)),
            listOf(Ramp(0x2E4C34, 0x4C7044, 0x88A05C)),
            Ramp(0x566E2C, 0x7E9640, 0xBCC468), Ramp(0x42602C, 0x6C8C3C, 0xB0C060),
            0x7C8072, 0xACB094, intArrayOf(0xE8E4B0, 0xD8A0C8, 0xF0D060), 0.18f,
            0x7A7E6C, 0x8A9C4C,
        )
        LevelTheme.EMBER -> Look(
            listOf(Ramp(0x4A2A20, 0x7A4028, 0xB8683A)),
            listOf(Ramp(0x302624, 0x4A3A34, 0x6E564A)),
            Ramp(0x5A3A38, 0x94503A, 0xE07A3C), Ramp(0x5E2E28, 0xA84A2C, 0xF08A40),
            0x5A5260, 0x857A88, intArrayOf(0xFF8A3A, 0xFFC04A), 0f,
            0x544E5E, 0x7C7488, dead = true,
        )
    }

    /** Parks of the Cyberpunk age: blossom and turquoise crowns, mint lawns, pale stones. */
    private val cyber = Look(
        listOf(Ramp(0xB24C9C, 0xF08CCE, 0xFFD2F0), Ramp(0x1F8FA0, 0x4CCFD2, 0xB6F8EE), Ramp(0x7A62C8, 0xB09CF0, 0xE4DAFF)),
        listOf(Ramp(0x1D7E94, 0x46BCC8, 0xAEF2EC)),
        Ramp(0x3FA79A, 0x6CD8BC, 0xC4FBE2), Ramp(0x3A9CA8, 0x64CFD0, 0xC0F8F0),
        0xA9B2D8, 0xEDF0FF, intArrayOf(0xFFFFFF, 0xFF7AD9, 0x7AE9FF, 0xFFE08A), 0.12f,
        0xA9B2D8, 0xEDF0FF,
    )

    // ------------------------------------------------------------------ prototypes

    private val UP = V3(0f, 1f, 0f)

    private fun sphere(i: Int, n: Int, turn: Float): V3 {
        // Golden-angle spiral from the top down to a bit below the equator.
        val y = 1f - (i + 0.5f) / n * 1.5f
        val r = sqrt(max(0f, 1f - y * y))
        val a = i * 2.39996f + turn
        return V3(cos(a) * r, y, sin(a) * r)
    }

    /**
     * One leafy lobe: a soft dark core with [n] overlapping leaves that point outward and down like shingles.
     * [y0]..[y1] is the height range of the whole crown, so lobes shade together from deep to sunlit.
     */
    private fun MeshBuilder.lobe(c: V3, r: Float, ramp: Ramp, n: Int, leaf: Float, y0: Float, y1: Float, rnd: Random, coreDetail: Int = 1) {
        fun tone(p: V3, d: V3) = ((p.y - y0) / (y1 - y0)) * 0.62f + (d.y * 0.5f + 0.5f) * 0.38f
        val squash = 0.86f
        val (verts, faces) = MeshBuilder.icosphere(coreDetail)
        val core = r * 0.9f
        for (f in faces) {
            val d = f.map { verts[it] }
            val p = d.map { V3(c.x + it.x * core, c.y + it.y * core * squash, c.z + it.z * core) }
            val k = List(3) { ramp.at(tone(p[it], d[it]) * 0.6f - 0.04f) }
            triN(p[0], p[1], p[2], d[0], d[1], d[2], k[0], k[1], k[2])
        }
        val turn = rnd.nextFloat() * 6.28f
        for (i in 0 until n) {
            val s = sphere(i, n, turn)
            val d = V3(s.x + (rnd.nextFloat() - 0.5f) * 0.3f, s.y + (rnd.nextFloat() - 0.5f) * 0.2f, s.z + (rnd.nextFloat() - 0.5f) * 0.3f).normalized()
            val slide = d * d.y - UP
            val down = if (slide.dot(slide) < 0.05f) V3(cos(turn + i), 0f, sin(turn + i)) else slide.normalized()
            val side = d.cross(down).normalized()
            val l = leaf * (0.8f + rnd.nextFloat() * 0.45f)
            val wide = l * 0.36f
            val root = V3(c.x + d.x * r * 0.93f, c.y + d.y * r * 0.93f * squash, c.z + d.z * r * 0.93f)
            val belly = root + down * (l * 0.45f) + d * (l * 0.24f)
            val tip = root + down * l + d * (l * 0.12f)
            val nrm = (d * 0.75f + UP * 0.3f).normalized()
            val nl = (nrm + side * 0.35f).normalized()
            val nr = (nrm - side * 0.35f).normalized()
            val t = tone(root, d) * 0.94f + (rnd.nextFloat() - 0.5f) * 0.1f
            val cr = ramp.at(t * 0.8f)
            val cb = ramp.at(t)
            val ct = ramp.at(t + 0.1f)
            triN(root, belly + side * wide, tip, nrm, nl, nl, cr, cb, ct)
            triN(root, belly - side * wide, tip, nrm, nr, nr, cr, cb, ct)
        }
    }

    private fun MeshBuilder.trunk(r: Float, h: Float, c: Int) {
        val dark = MeshBuilder.mix(c, 0x1A0E08, 0.4f)
        val n = 8
        for (i in 0 until n) {
            val a0 = i * MeshBuilder.TAU / n
            val a1 = (i + 1) * MeshBuilder.TAU / n
            val n0 = V3(cos(a0), 0.1f, sin(a0))
            val n1 = V3(cos(a1), 0.1f, sin(a1))
            // Flared roots, slim top.
            val rings = floatArrayOf(r * 1.7f, r, r * 0.8f)
            // Every second edge is a root below and a ridge of bark above.
            val w0 = if (i % 2 == 0) floatArrayOf(1.35f, 1.1f, 1f) else floatArrayOf(0.72f, 0.9f, 1f)
            val w1 = if (i % 2 == 1) floatArrayOf(1.35f, 1.1f, 1f) else floatArrayOf(0.72f, 0.9f, 1f)
            val ys = floatArrayOf(-0.01f, h * 0.22f, h)
            val cs = intArrayOf(MeshBuilder.mix(c, 0x5A6A38, 0.35f), if (i % 2 == 0) c else MeshBuilder.mix(c, dark, 0.5f), dark)
            for (k in 0..1) {
                val p00 = V3(n0.x * rings[k] * w0[k], ys[k], n0.z * rings[k] * w0[k])
                val p10 = V3(n1.x * rings[k] * w1[k], ys[k], n1.z * rings[k] * w1[k])
                val p01 = V3(n0.x * rings[k + 1] * w0[k + 1], ys[k + 1], n0.z * rings[k + 1] * w0[k + 1])
                val p11 = V3(n1.x * rings[k + 1] * w1[k + 1], ys[k + 1], n1.z * rings[k + 1] * w1[k + 1])
                triN(p00, p10, p11, n0, n1, n1, cs[k], cs[k], cs[k + 1])
                triN(p00, p11, p01, n0, n1, n0, cs[k], cs[k + 1], cs[k + 1])
            }
        }
    }

    /** Broadleaf tree, about 1.25 units tall. */
    private fun broadleaf(ramp: Ramp, seed: Int, detailed: Boolean) = MeshBuilder().apply {
        val rnd = Random(seed)
        trunk(0.065f, 0.5f, 0x80573A)
        val y0 = 0.36f
        val y1 = 1.28f
        if (detailed) {
            val around = 4 + rnd.nextInt(2)
            val turn = rnd.nextFloat() * 6.28f
            for (k in 0 until around) {
                val a = turn + k * MeshBuilder.TAU / around + (rnd.nextFloat() - 0.5f) * 0.4f
                val r = 0.25f + rnd.nextFloat() * 0.07f
                lobe(V3(cos(a) * 0.29f, 0.6f + rnd.nextFloat() * 0.12f, sin(a) * 0.29f), r, ramp, 34, 0.15f, y0, y1, rnd)
            }
            lobe(V3((rnd.nextFloat() - 0.5f) * 0.1f, 0.92f, (rnd.nextFloat() - 0.5f) * 0.1f), 0.35f, ramp, 52, 0.17f, y0, y1, rnd)
        } else {
            val turn = rnd.nextFloat() * 6.28f
            for (k in 0..2) {
                val a = turn + k * 2.09f
                lobe(V3(cos(a) * 0.26f, 0.62f + rnd.nextFloat() * 0.1f, sin(a) * 0.26f), 0.31f, ramp, 24, 0.17f, y0, y1, rnd, coreDetail = 0)
            }
            lobe(V3(0f, 0.93f, 0f), 0.35f, ramp, 34, 0.18f, y0, y1, rnd, coreDetail = 0)
        }
    }

    /** Layered conifer with drooping, jagged skirts; [snow] settles on the branch tips and the crown. */
    /** One big crown for the woods beyond the forest edge, where only the canopy shows. */
    private fun canopy(ramp: Ramp, seed: Int) = MeshBuilder().apply {
        trunk(0.065f, 0.4f, 0x80573A)
        lobe(V3(0f, 0.72f, 0f), 0.52f, ramp, 30, 0.24f, 0.2f, 1.24f, Random(seed))
    }

    private fun conifer(ramp: Ramp, seed: Int, detailed: Boolean, snow: Boolean) = MeshBuilder().apply {
        val rnd = Random(seed)
        trunk(0.06f, 0.32f, 0x6E4A32)
        val tiers = if (detailed) 5 else 4
        val points = if (detailed) 11 else 8
        for (k in 0 until tiers) {
            val f = k / (tiers - 1f)
            val r = 0.47f * (1f - f * 0.72f)
            val yTip = 0.2f + f * 0.78f
            val yTop = yTip + 0.46f - f * 0.08f
            val turn = rnd.nextFloat() * 6.28f
            val apex = V3(0f, yTop, 0f)
            val inner = ramp.at(0.05f + f * 0.25f)
            val rim = if (snow) 0xF2F8FC else ramp.at(0.72f + f * 0.28f)
            val notch = ramp.at(0.3f + f * 0.25f)
            for (i in 0 until points) {
                val a = turn + i * MeshBuilder.TAU / points
                val half = MeshBuilder.TAU / points / 2f
                val long = r * (0.92f + rnd.nextFloat() * 0.16f)
                val tip = V3(cos(a) * long, yTip - 0.045f, sin(a) * long)
                val shoulder = V3(cos(a) * long * 0.62f, yTip + 0.13f, sin(a) * long * 0.62f)
                val left = V3(cos(a - half) * r * 0.7f, yTip + 0.045f, sin(a - half) * r * 0.7f)
                val right = V3(cos(a + half) * r * 0.7f, yTip + 0.045f, sin(a + half) * r * 0.7f)
                val out = V3(cos(a), 0.75f, sin(a)).normalized()
                val nl = V3(cos(a - half), 0.6f, sin(a - half)).normalized()
                val nr = V3(cos(a + half), 0.6f, sin(a + half)).normalized()
                val mid = if (snow) MeshBuilder.mix(rim, ramp.at(0.6f), 0.25f) else ramp.at(0.5f + f * 0.3f)
                triN(apex, left, shoulder, UP, nl, out, inner, notch, mid)
                triN(apex, shoulder, right, UP, out, nr, inner, mid, notch)
                triN(shoulder, left, tip, out, nl, out, mid, notch, rim)
                triN(shoulder, tip, right, out, out, nr, mid, rim, notch)
            }
        }
        if (snow) push {
            translate(0f, 1.36f, 0f)
            mound(0.07f, 0.12f, 0xFFFFFF, 0xE4EEF8)
        }
    }

    /** Burnt tree: a crooked trunk with a few bare, tapering branches. */
    private fun deadTree(seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        val c = 0x5A4840
        fun limb(a: V3, b: V3, ra: Float, rb: Float) {
            val axis = (b - a).normalized()
            val u = (if (abs(axis.y) > 0.9f) V3(1f, 0f, 0f) else UP).cross(axis).normalized()
            val v = axis.cross(u)
            val n = 6
            for (i in 0 until n) {
                val n0 = u * cos(i * MeshBuilder.TAU / n) + v * sin(i * MeshBuilder.TAU / n)
                val n1 = u * cos((i + 1) * MeshBuilder.TAU / n) + v * sin((i + 1) * MeshBuilder.TAU / n)
                val top = MeshBuilder.mix(c, 0x9A8274, 0.35f)
                triN(a + n0 * ra, a + n1 * ra, b + n1 * rb, n0, n1, n1, c, c, top)
                triN(a + n0 * ra, b + n1 * rb, b + n0 * rb, n0, n1, n0, c, top, top)
            }
        }
        val knee = V3((rnd.nextFloat() - 0.5f) * 0.16f, 0.45f, (rnd.nextFloat() - 0.5f) * 0.16f)
        val top = V3(knee.x + (rnd.nextFloat() - 0.5f) * 0.3f, 1.02f, knee.z + (rnd.nextFloat() - 0.5f) * 0.3f)
        limb(V3(0f, -0.02f, 0f), knee, 0.1f, 0.065f)
        limb(knee, top, 0.065f, 0.018f)
        repeat(4) { k ->
            val a = k * 1.7f + rnd.nextFloat()
            val t = 0.1f + k * 0.2f
            val from = knee + (top - knee) * t
            val mid = V3(from.x + cos(a) * 0.2f, from.y + 0.12f, from.z + sin(a) * 0.2f)
            limb(from, mid, 0.034f, 0.022f)
            limb(mid, V3(mid.x + cos(a + 0.5f) * 0.12f, mid.y + 0.16f, mid.z + sin(a + 0.5f) * 0.12f), 0.022f, 0.006f)
        }
    }

    /** Low leafy bush, sometimes dotted with [berries]. */
    private fun bush(ramp: Ramp, seed: Int, berries: Int?) = MeshBuilder().apply {
        val rnd = Random(seed)
        val spots = listOf(V3(-0.12f, 0.12f, 0.02f), V3(0.13f, 0.11f, 0.05f), V3(0.01f, 0.19f, -0.07f))
        for ((k, s) in spots.withIndex()) lobe(s, 0.16f - k * 0.008f, ramp, 24, 0.105f, -0.02f, 0.36f, rnd, coreDetail = 0)
        if (berries != null) repeat(9) {
            val a = rnd.nextFloat() * 6.28f
            val r = 0.1f + rnd.nextFloat() * 0.16f
            flowerHead(V3(cos(a) * r, 0.33f - r * 0.55f, sin(a) * r * 0.8f), 0.026f, berries, 0xFFF0B0, rnd.nextFloat() * 6f)
        }
    }

    private fun MeshBuilder.flowerHead(c: V3, r: Float, petal: Int, heart: Int, turn: Float) {
        for (k in 0 until 5) {
            val a = turn + k * MeshBuilder.TAU / 5f
            val left = V3(c.x + cos(a - 0.5f) * r * 0.75f, c.y + 0.004f, c.z + sin(a - 0.5f) * r * 0.75f)
            val right = V3(c.x + cos(a + 0.5f) * r * 0.75f, c.y + 0.004f, c.z + sin(a + 0.5f) * r * 0.75f)
            val tip = V3(c.x + cos(a) * r * 1.25f, c.y - 0.004f, c.z + sin(a) * r * 1.25f)
            val dim = MeshBuilder.mix(petal, 0x604060, 0.18f)
            triN(c, left, tip, UP, UP, UP, dim, petal, petal)
            triN(c, tip, right, UP, UP, UP, dim, petal, petal)
        }
        val y = c.y + 0.008f
        val h = r * 0.42f
        triN(V3(c.x - h, y, c.z - h * 0.6f), V3(c.x + h, y, c.z - h * 0.6f), V3(c.x, y, c.z + h), UP, UP, UP, heart, heart, heart)
        triN(V3(c.x - h, y, c.z + h * 0.6f), V3(c.x + h, y, c.z + h * 0.6f), V3(c.x, y, c.z - h), UP, UP, UP, heart, heart, heart)
    }

    /** An arching blade from the ground: used for grass clumps, ferns and reeds. */
    private fun MeshBuilder.blade(x: Float, z: Float, a: Float, len: Float, height: Float, wide: Float, ramp: Ramp, droop: Float) {
        val dir = V3(cos(a), 0f, sin(a))
        val side = V3(-sin(a), 0f, cos(a))
        val root = V3(x, 0f, z)
        val mid = root + dir * (len * 0.5f) + UP * (height * 0.85f)
        val tip = root + dir * len + UP * (height * (1f - droop))
        val n = (UP + dir * -0.25f).normalized()
        val c0 = ramp.at(0.12f)
        val c1 = ramp.at(0.55f)
        val c2 = ramp.at(0.98f)
        for (s in floatArrayOf(-1f, 1f)) {
            // Both halves on both sides: the foliage material is single-sided.
            val edge = mid + side * (wide * s)
            val foot = root + side * (wide * 0.45f * s)
            triUp(root.x, root.y, root.z, foot.x, foot.y, foot.z, edge.x, edge.y, edge.z, c0, c0, c1, twoSided = true)
            triUp(root.x, root.y, root.z, edge.x, edge.y, edge.z, mid.x, mid.y, mid.z, c0, c1, c1, twoSided = true)
        }
        triN(mid - side * wide, mid + side * wide, tip, n, n, n, c1, c1, c2)
        triUp(mid.x - side.x * wide, mid.y, mid.z - side.z * wide, tip.x, tip.y, tip.z, mid.x + side.x * wide, mid.y, mid.z + side.z * wide, c1, c2, c1)
    }

    private fun fern(ramp: Ramp, seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        val n = 9
        for (k in 0 until n) {
            val a = k * MeshBuilder.TAU / n + rnd.nextFloat() * 0.4f
            blade(0f, 0f, a, 0.24f + rnd.nextFloat() * 0.08f, 0.16f + rnd.nextFloat() * 0.06f, 0.036f, ramp, 0.55f)
        }
        for (k in 0 until 4) blade(0f, 0f, k * 1.57f + 0.4f, 0.1f, 0.24f, 0.028f, ramp, 0.1f)
    }

    private fun grassClump(ramp: Ramp, seed: Int, height: Float) = MeshBuilder().apply {
        val rnd = Random(seed)
        repeat(6) { k ->
            val a = k * 1.05f + rnd.nextFloat() * 0.6f
            blade((rnd.nextFloat() - 0.5f) * 0.08f, (rnd.nextFloat() - 0.5f) * 0.06f, a, 0.06f + rnd.nextFloat() * 0.06f, height * (0.7f + rnd.nextFloat() * 0.5f), 0.015f, ramp, 0.12f)
        }
    }

    private fun flowers(ramp: Ramp, petal: Int, seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        repeat(4) { blade((rnd.nextFloat() - 0.5f) * 0.14f, (rnd.nextFloat() - 0.5f) * 0.14f, rnd.nextFloat() * 6.28f, 0.07f, 0.1f, 0.016f, ramp, 0.2f) }
        repeat(5) {
            val x = (rnd.nextFloat() - 0.5f) * 0.3f
            val z = (rnd.nextFloat() - 0.5f) * 0.24f
            flowerHead(V3(x, 0.1f + rnd.nextFloat() * 0.06f, z), 0.036f + rnd.nextFloat() * 0.01f, petal, 0xFFD24A, rnd.nextFloat() * 6f)
        }
    }

    private fun reeds(ramp: Ramp, seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        repeat(7) {
            val x = (rnd.nextFloat() - 0.5f) * 0.22f
            val z = (rnd.nextFloat() - 0.5f) * 0.16f
            blade(x, z, rnd.nextFloat() * 6.28f, 0.07f, 0.34f + rnd.nextFloat() * 0.16f, 0.014f, ramp, 0.05f)
            if (it % 2 == 0) push {
                translate(x, 0.3f + rnd.nextFloat() * 0.08f, z)
                prism(6, 0.018f, 0.02f, 0f, 0.1f, 0x7A4E2C, 0x8E6038)
            }
        }
    }

    /** Boulder chiselled from a ball by random planes: big flat facets, bright on top and dark at the foot. */
    private fun boulder(side: Int, top: Int, seed: Int, detail: Int = 2) = MeshBuilder().apply {
        val rnd = Random(seed)
        val (verts, faces) = MeshBuilder.icosphere(detail)
        val planes = List(11) { k ->
            val a = k * 2.4f + rnd.nextFloat() * 0.8f
            val y = if (k == 0) 1f else rnd.nextFloat() * 1.3f - 0.35f
            V3(cos(a), y * 1.1f, sin(a)).normalized() to (0.66f + rnd.nextFloat() * 0.2f)
        }
        val stretch = V3(0.9f + rnd.nextFloat() * 0.3f, 0.72f + rnd.nextFloat() * 0.25f, 0.85f + rnd.nextFloat() * 0.25f)
        val cut = verts.map { v ->
            var p = v
            repeat(2) { for ((n, d) in planes) { val over = p.dot(n) - d; if (over > 0f) p -= n * over } }
            V3(p.x * stretch.x, max(p.y * stretch.y + 0.34f, -0.02f), p.z * stretch.z)
        }
        val foot = MeshBuilder.mix(side, 0x2A2430, 0.5f)
        for (f in faces) {
            val a = cut[f[0]]
            val b = cut[f[1]]
            val c = cut[f[2]]
            val raw = (b - a).cross(c - a)
            if (raw.dot(raw) < 1e-9f) continue
            val mid = (a + b + c) * (1f / 3f)
            var n = raw.normalized()
            if (n.dot(mid - V3(0f, 0.2f, 0f)) < 0f) n = n * -1f
            val face = if (n.y > 0.62f) top else MeshBuilder.mix(side, top, max(0f, n.y) * 0.5f)
            fun tint(p: V3) = MeshBuilder.mix(foot, face, (p.y / 0.34f + 0.25f).coerceIn(0f, 1f))
            triN(a, b, c, n, n, n, tint(a), tint(b), tint(c))
        }
    }

    /**
     * A cliff: a squat column of rock with broad upright faces, a beveled rim and a nearly flat, differently colored
     * top (turf, snow, dust). About 1.4 units tall and wide at scale 1; stands in groups around the field.
     */
    private fun crag(side: Int, top: Int, seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        val (verts, faces) = MeshBuilder.icosphere(3)
        val planes = ArrayList<Pair<V3, Float>>()
        val n = 6 + rnd.nextInt(2)
        for (k in 0 until n) {
            val a = (k + rnd.nextFloat() * 0.5f) * MeshBuilder.TAU / n
            planes += V3(cos(a), 0.06f + rnd.nextFloat() * 0.16f, sin(a)).normalized() to 0.6f + rnd.nextFloat() * 0.14f
            // The bevel runs along the rim of every face.
            planes += V3(cos(a), 0.95f, sin(a)).normalized() to 0.78f + rnd.nextFloat() * 0.05f
        }
        planes += V3((rnd.nextFloat() - 0.5f) * 0.24f, 1f, rnd.nextFloat() * 0.16f).normalized() to 0.6f
        val tall = 1.45f + rnd.nextFloat() * 0.5f
        val cut = verts.map { v ->
            var p = v
            repeat(4) { for ((nrm, d) in planes) { val over = p.dot(nrm) - d; if (over > 0f) p -= nrm * over } }
            V3(p.x, max(p.y * tall + 0.42f, -0.03f), p.z)
        }
        val foot = MeshBuilder.mix(side, 0x241E30, 0.45f)
        val rim = MeshBuilder.mix(side, 0xFFFFFF, 0.24f)
        for (f in faces) {
            val a = cut[f[0]]
            val b = cut[f[1]]
            val c = cut[f[2]]
            val raw = (b - a).cross(c - a)
            if (raw.dot(raw) < 1e-9f || max(a.y, max(b.y, c.y)) < 0f) continue
            val mid = (a + b + c) * (1f / 3f)
            var nrm = raw.normalized()
            if (nrm.dot(mid - V3(0f, 0.4f, 0f)) < 0f) nrm = nrm * -1f
            val face = if (nrm.y > 0.86f) top else if (nrm.y > 0.42f) rim else side
            fun tint(p: V3) = MeshBuilder.mix(foot, face, (p.y / 0.8f + 0.2f).coerceIn(0f, 1f))
            triN(a, b, c, nrm, nrm, nrm, tint(a), tint(b), tint(c))
        }
    }

    /** A giant curved tusk half buried in the ash. */
    private fun tusk(seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        val steps = 9
        val sides = 8
        val bend = 1.5f + rnd.nextFloat() * 0.35f
        fun center(t: Float): V3 {
            val a = t * bend
            return V3((1f - cos(a)) * 0.95f, sin(a) * 1.15f - 0.05f, 0f)
        }
        fun ring(t: Float, i: Int): Pair<V3, V3> {
            val a = t * bend
            val tangent = V3(sin(a), cos(a), 0f).normalized()
            val u = V3(tangent.y, -tangent.x, 0f)
            val ang = i * MeshBuilder.TAU / sides
            val nrm = u * cos(ang) + V3(0f, 0f, 1f) * sin(ang)
            return center(t) + nrm * (0.2f * (1f - t * t * 0.96f)) to nrm
        }
        fun tone(t: Float) = MeshBuilder.mix(0x6E6470, 0xE2D6C4, (t * 1.5f).coerceIn(0f, 1f))
        for (s in 0 until steps) for (i in 0 until sides) {
            val t0 = s / steps.toFloat()
            val t1 = (s + 1) / steps.toFloat()
            val (p00, n00) = ring(t0, i)
            val (p01, n01) = ring(t0, i + 1)
            val (p10, n10) = ring(t1, i)
            val (p11, n11) = ring(t1, i + 1)
            triN(p00, p01, p11, n00, n01, n11, tone(t0), tone(t0), tone(t1))
            triN(p00, p11, p10, n00, n11, n10, tone(t0), tone(t1), tone(t1))
        }
    }

    /** A burst of ice crystals. */
    private fun crystals(seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        repeat(6) { k ->
            val a = k * 1.05f + rnd.nextFloat() * 0.4f
            val main = k == 0
            push {
                if (!main) translate(cos(a) * 0.15f, 0f, sin(a) * 0.15f)
                rotateY(-a)
                rotateZ(if (main) 0.06f else -0.35f - rnd.nextFloat() * 0.3f)
                val h = if (main) 0.62f else 0.24f + rnd.nextFloat() * 0.2f
                val r = if (main) 0.1f else 0.06f
                prism(5, r * 0.85f, r, -0.06f, h, 0x5FB6EC, 0xBFEBFF)
                prism(5, r, 0.004f, h, h + r * 2.1f, 0xA6E2FF, 0xEAFBFF)
            }
        }
    }

    /** Smooth heap (snow drift, ash). */
    private fun MeshBuilder.mound(r: Float, h: Float, top: Int, foot: Int) {
        val (verts, faces) = MeshBuilder.icosphere(1)
        for (f in faces) {
            val d = f.map { verts[it] }
            if (d.all { it.y < -0.1f }) continue
            val p = d.map { V3(it.x * r, it.y * h, it.z * r) }
            val c = d.map { MeshBuilder.mix(foot, top, (it.y * 1.2f).coerceIn(0f, 1f)) }
            val n = d.map { V3(it.x, it.y * 1.4f + 0.2f, it.z).normalized() }
            triN(p[0], p[1], p[2], n[0], n[1], n[2], c[0], c[1], c[2])
        }
    }

    private fun mushrooms(seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        repeat(3) { k ->
            push {
                translate((k - 1) * 0.085f, 0f, (rnd.nextFloat() - 0.5f) * 0.1f)
                scale(0.8f + rnd.nextFloat() * 0.5f)
                prism(6, 0.018f, 0.014f, 0f, 0.06f, 0xF2E6D0)
                translate(0f, 0.055f, 0f)
                mound(0.052f, 0.044f, 0xE8643C, 0xB83C28)
            }
        }
    }

    private fun logs(seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        for ((i, pos) in listOf(-0.12f to 0.085f, 0.12f to 0.085f, 0f to 0.24f).withIndex()) push {
            translate(pos.first, pos.second, (rnd.nextFloat() - 0.5f) * 0.06f)
            rotateX(MeshBuilder.TAU / 4f)
            prism(9, 0.09f, 0.09f, -0.33f + i * 0.02f, 0.33f, 0x8A5E3A, 0xE0BC84)
            prism(9, 0.055f, 0.055f, 0.33f, 0.334f, 0xC89A60)
        }
    }

    private fun haystack() = MeshBuilder().apply {
        val (verts, faces) = MeshBuilder.icosphere(2)
        for (f in faces) {
            val d = f.map { verts[it] }
            if (d.all { it.y < -0.1f }) continue
            val p = d.map { V3(it.x * 0.3f * (1f - max(it.y, 0f) * 0.12f), it.y * 0.42f, it.z * 0.3f) }
            val c = d.map { MeshBuilder.mix(0xB88A36, 0xF4D674, (it.y * 0.9f + 0.15f + sin(it.x * 23f + it.z * 17f) * 0.14f).coerceIn(0f, 1f)) }
            triN(p[0], p[1], p[2], d[0], d[1], d[2], c[0], c[1], c[2])
        }
        prism(8, 0.292f, 0.28f, 0.1f, 0.15f, 0x9A6A34)
    }

    private fun barrels(seed: Int) = MeshBuilder().apply {
        val rnd = Random(seed)
        repeat(3) { k ->
            push {
                translate(cos(k * 2.1f) * 0.15f, 0f, sin(k * 2.1f) * 0.14f)
                rotateY(rnd.nextFloat())
                prism(10, 0.1f, 0.122f, 0f, 0.15f, 0xA06C3E)
                prism(10, 0.122f, 0.1f, 0.15f, 0.3f, 0xA8743F, 0xC89658)
                prism(10, 0.118f, 0.122f, 0.06f, 0.09f, 0x666C78)
                prism(10, 0.122f, 0.118f, 0.21f, 0.24f, 0x666C78)
            }
        }
    }

    /** What clutters the plaza of the last age instead of boulders: cargo, a generator, or scrap metal. */
    private fun cargo(kind: Int) = MeshBuilder().apply {
        fun crate(x: Float, z: Float, w: Float, d: Float, y0: Float, y1: Float, color: Int, turn: Float) = push {
            translate(x, 0f, z)
            rotateY(turn)
            cbox(w, d, y0, y1, color, MeshBuilder.mix(color, 0xFFFFFF, 0.18f))
            for (i in -1..1) box(i * w * 0.3f - 0.02f, y0 + 0.03f, d / 2f, i * w * 0.3f + 0.02f, y1 - 0.03f, d / 2f + 0.015f, MeshBuilder.shade(color, 0.75f))
            for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) cbox2(sx * w / 2f, sz * d / 2f, y0, y1, 0xB4BEDC)
        }
        when (kind) {
            0 -> {
                crate(-0.06f, -0.12f, 0.66f, 0.34f, 0f, 0.3f, 0x3D6FC4, 0.12f)
                crate(0.1f, 0.24f, 0.4f, 0.26f, 0f, 0.24f, 0xE08A3C, -0.2f)
                crate(-0.1f, -0.1f, 0.36f, 0.28f, 0.3f, 0.52f, 0xC8D0E6, 0.35f)
            }
            1 -> {
                cbox(0.62f, 0.46f, 0f, 0.1f, 0x4A5378, 0x6B7AAA)
                push { translate(0f, 0.28f, 0f); rotateZ(MeshBuilder.TAU / 4f); prism(12, 0.17f, 0.17f, -0.24f, 0.24f, 0xA7B2D2, 0x6B7AAA) }
                for (x in listOf(-0.16f, 0f, 0.16f)) push { translate(x, 0.28f, 0f); rotateZ(MeshBuilder.TAU / 4f); prism(12, 0.185f, 0.185f, -0.02f, 0.02f, 0x5A6690) }
                box(0.14f, 0.1f, 0.16f, 0.3f, 0.34f, 0.24f, 0x3A4470, 0x5A6690)
                box(0.17f, 0.2f, 0.24f, 0.27f, 0.3f, 0.25f, 0x7FF0FF)
                prism(8, 0.03f, 0.03f, 0.4f, 0.62f, 0x8892B4)
            }
            else -> {
                crate(0.02f, -0.04f, 0.5f, 0.4f, 0f, 0.22f, 0x8C97BC, -0.3f)
                for (k in 0 until 3) push {
                    translate(-0.24f + k * 0.17f, 0f, 0.26f - k * 0.04f)
                    prism(10, 0.085f, 0.085f, 0f, 0.24f, if (k == 1) 0xE0B040 else 0x46A8A0, 0xC8D0E6)
                    prism(10, 0.09f, 0.09f, 0.09f, 0.12f, 0x5A6690)
                }
                push { translate(0.05f, 0.24f, -0.05f); rotateY(0.5f); rotateZ(0.18f); cbox(0.52f, 0.05f, 0f, 0.05f, 0xB4BEDC) }
            }
        }
    }

    private fun MeshBuilder.cbox2(x: Float, z: Float, y0: Float, y1: Float, color: Int) = box(x - 0.022f, y0, z - 0.022f, x + 0.022f, y1 + 0.01f, z + 0.022f, color)

    /** The round bed a street tree grows in. */
    private fun planter() = MeshBuilder().apply {
        prism(10, 0.3f, 0.28f, 0f, 0.09f, 0xB4BEDC, 0x4A7A6A)
        prism(10, 0.31f, 0.31f, 0.02f, 0.045f, 0x46C8DC)
    }

    private val cargoes by lazy { List(3) { cargo(it) } }
    private val treeBed by lazy { planter() }

    private class Set(theme: LevelTheme, val look: Look) {
        val trees = if (look.dead) List(4) { deadTree(it * 31 + 5) } else look.leaves.flatMapIndexed { i, r -> List(2) { broadleaf(r, i * 17 + it * 7 + 3, true) } }
        val farTrees = if (look.dead) trees.take(2) else look.leaves.mapIndexed { i, r -> broadleaf(r, i * 13 + 91, false) }
        val pines = look.pines.flatMapIndexed { i, r -> List(2) { conifer(r, i * 19 + it * 5 + 1, true, look.snow) } }
        val farPines = look.pines.mapIndexed { i, r -> conifer(r, i * 23 + 77, false, look.snow) }
        val canopies = if (look.dead) farTrees else look.leaves.mapIndexed { i, r -> canopy(r, i * 31 + 17) }
        val bushes = if (look.dead) emptyList() else look.leaves.flatMapIndexed { i, r -> listOf(bush(r, i * 11 + 2, null), bush(r, i * 11 + 8, if (look.snow) 0xE05A5A else look.petals[(i + 1) % look.petals.size])) }
        val ferns = List(3) { fern(look.fern, it * 29 + 4) }
        val grass = List(4) { grassClump(look.grass, it * 37 + 9, if (theme == LevelTheme.FROST) 0.09f else 0.13f) }
        val flowers = look.petals.mapIndexed { i, p -> flowers(look.grass, p, i * 41 + 6) }
        val rocks = List(5) { boulder(look.rock, look.rockTop, it * 43 + 12) }
        val pebbles = List(3) { boulder(look.rock, look.rockTop, it * 47 + 21, detail = 0) }
        val reeds = List(2) { reeds(look.grass, it * 53 + 2) }
        val mushrooms = mushrooms(3)
        val crags = List(6) { crag(look.crag, look.cragTop, it * 59 + 7) }
        val tusks = List(3) { tusk(it * 61 + 5) }
        val crystals = List(3) { crystals(it * 67 + 11) }
        val logs = logs(5)
        val hay = haystack()
        val barrels = barrels(9)
    }

    private val sets = HashMap<LevelTheme, Set>()
    private val cyberSet by lazy { Set(LevelTheme.NIGHT, cyber) }

    private fun <T> List<T>.pick(rnd: Random) = this[rnd.nextInt(size)]

    // ------------------------------------------------------------------ placement

    /** How far the simple woods continue behind the detailed forest, in tiles. */
    private const val WOODS = 11f

    class Obstacle(val x: Int, val y: Int, val kind: Int, val variant: Int)

    fun build(
        theme: LevelTheme, tiles: Array<Tile>, w: Int, h: Int, obstacles: List<Obstacle>, seed: Int, density: Float,
        roadDistance: (Float, Float) -> Float, waterDistance: (Float, Float) -> Float, reach: Int = 7,
        /** A city stands around the field: trees gather in parks and nothing wild grows. */
        city: Boolean = false,
    ): Scenery {
        val out = Scenery()
        val set = if (city) cyberSet else sets.getOrPut(theme) { Set(theme, look(theme)) }
        val rnd = Random(seed * 13 + 1)
        fun free(x: Float, z: Float, gap: Float) = roadDistance(x, z) > gap && waterDistance(x, z) > gap
        fun turn() = rnd.nextFloat() * 6.283f
        fun light() = 0.93f + rnd.nextFloat() * 0.14f

        fun tree(x: Float, z: Float, size: Float, near: Boolean) {
            val pine = !set.look.dead && rnd.nextFloat() < set.look.pineShare
            val proto = when {
                pine -> (if (near) set.pines else set.farPines).pick(rnd)
                else -> (if (near) set.trees else set.farTrees).pick(rnd)
            }
            out.chunk(if (near) out.near else out.far, x, z).stamp(proto, x, if (city) 0.06f else 0f, z, turn(), size, light())
            if (city && near) out.solids.stamp(treeBed, x, 0f, z, 0f, size)
            out.shades += PaintedGround.Shade(x, z, size * (if (set.look.dead) 0.45f else 0.72f), if (set.look.dead) 0.35f else 0.62f)
        }
        fun rock(x: Float, z: Float, size: Float) {
            out.solids.stamp(set.rocks.pick(rnd), x, -0.02f, z, turn(), size, light())
            out.shades += PaintedGround.Shade(x, z, size * 1.5f, 0.55f)
        }
        fun bush(x: Float, z: Float, size: Float) {
            if (set.bushes.isEmpty()) return out.solids.stamp(set.pebbles.pick(rnd), x, -0.02f, z, turn(), size * 0.2f)
            out.chunk(out.near, x, z).stamp(set.bushes.pick(rnd), x, 0f, z, turn(), size, light())
            out.shades += PaintedGround.Shade(x, z, size * 0.42f, 0.5f)
        }
        fun undergrowth(x: Float, z: Float, size: Float) {
            // Nothing grows between the slabs of a plaza.
            if (city) return
            when (val r = rnd.nextFloat()) {
                in 0f..0.45f -> out.plants.stamp(set.ferns.pick(rnd), x, 0f, z, turn(), size, light())
                in 0.45f..0.7f -> out.plants.stamp(set.flowers.pick(rnd), x, 0f, z, turn(), size, 1f)
                in 0.7f..0.88f -> out.solids.stamp(set.pebbles.pick(rnd), x, -0.01f, z, turn(), 0.06f + rnd.nextFloat() * 0.06f, light())
                else -> if (r < 0.92f && theme != LevelTheme.FROST && !set.look.dead) out.solids.stamp(set.mushrooms, x, 0f, z, turn(), size)
                    else out.plants.stamp(set.grass.pick(rnd), x, 0f, z, turn(), size * 1.2f, light())
            }
        }

        // Rock formations frame the field: tall groups close by, higher ones on the horizon. Low on the near side,
        // where they would stand between the camera and the battle.
        class Block(val x: Float, val z: Float, val r: Float)
        val blocks = ArrayList<Block>()
        fun blocked(x: Float, z: Float, gap: Float) = blocks.any { val dx = x - it.x; val dz = z - it.z; dx * dx + dz * dz < (it.r + gap) * (it.r + gap) }
        fun crag(x: Float, z: Float, size: Float) {
            out.solids.stamp(set.crags.pick(rnd), x, -0.02f, z, turn(), size, light())
            blocks += Block(x, z, size * 0.72f)
            out.shades += PaintedGround.Shade(x, z, size * 1.25f, 0.6f)
        }
        val groups = ArrayList<Block>()
        val rocky = set.look.dead || set.look.snow
        if (!city) repeat(120) {
            if (groups.size >= if (rocky) 16 else 10) return@repeat
            val px = -6.5f + rnd.nextFloat() * (w + 13f)
            val pz = -6.5f + rnd.nextFloat() * (h + 11f)
            val d = max(max(-px, px - w), max(-pz, pz - h))
            val south = pz > h
            if (d < (if (south) 2.6f else 1.7f)) return@repeat
            val size = (0.95f + rnd.nextFloat() * 0.35f + min(d, 5f) * 0.17f) * (if (south) 0.6f else 1f)
            if (!free(px, pz, min(size * 0.95f, 1.4f))) return@repeat
            if (groups.any { val dx = px - it.x; val dz = pz - it.z; dx * dx + dz * dz < 12f }) return@repeat
            groups += Block(px, pz, size)
            crag(px, pz, size)
            val a0 = turn()
            repeat(2 + rnd.nextInt(3)) { k ->
                val a = a0 + k * 1.7f + rnd.nextFloat() * 0.5f
                val s = size * (0.42f + rnd.nextFloat() * 0.34f)
                val x = px + cos(a) * (size * 0.62f + s * 0.5f)
                val z = pz + sin(a) * (size * 0.62f + s * 0.5f)
                val inField = x > -s && x < w + s && z > -s && z < h + s
                if (!inField && free(x, z, min(s * 0.9f, 1.3f))) crag(x, z, s)
            }
        }
        repeat(if (city) 0 else if (rocky) 26 else 14) {
            val a = turn()
            val px = w / 2f + cos(a) * (w / 2f + 10f + rnd.nextFloat() * 5f)
            val pz = h / 2f - abs(sin(a)) * (h / 2f + 9f + rnd.nextFloat() * 5f)
            if (pz < h && free(px, pz, 1.4f) && !blocked(px, pz, 1.2f)) crag(px, pz, 2.3f + rnd.nextFloat() * 1.5f)
        }
        // Landmarks of the ashen and frozen lands.
        if (rocky) repeat(if (set.look.dead) 34 else 40) {
            val px = -4.5f + rnd.nextFloat() * (w + 9f)
            val pz = -4f + rnd.nextFloat() * (h + 7f)
            val d = max(max(-px, px - w), max(-pz, pz - h))
            if (d < 0.5f || !free(px, pz, 0.5f) || blocked(px, pz, 0.4f)) return@repeat
            if (set.look.dead && rnd.nextFloat() < 0.6f) {
                val s = 1.0f + rnd.nextFloat() * 0.8f
                out.solids.stamp(set.tusks.pick(rnd), px, 0f, pz, turn(), s, light())
                blocks += Block(px, pz, 0.5f)
                out.shades += PaintedGround.Shade(px, pz, 0.7f, 0.5f)
            } else if (set.look.snow) {
                out.solids.stamp(set.crystals.pick(rnd), px, 0f, pz, turn(), 0.7f + rnd.nextFloat() * 0.7f, 1f)
                blocks += Block(px, pz, 0.25f)
                out.shades += PaintedGround.Shade(px, pz, 0.45f, 0.35f)
            }
        }

        // Trees and boulders standing inside the field.
        for (o in obstacles) {
            val or = Random(o.variant * 7919 + o.x * 131 + o.y)
            val cx = o.x + 0.5f
            val cz = o.y + 0.5f
            val a = or.nextFloat() * 6.28f
            if (o.kind == 1 && city) {
                out.solids.stamp(cargoes[(o.variant and 0xFFFF) % 3], cx, 0f, cz, (or.nextInt(4) + or.nextFloat() * 0.2f) * 1.57f, 1.15f, 1f)
                out.shades += PaintedGround.Shade(cx, cz, 0.62f, 0.5f)
            } else if (o.kind == 1) {
                rock(cx - 0.06f, cz - 0.08f, 0.36f + or.nextFloat() * 0.08f)
                rock(cx + 0.27f, cz + 0.16f, 0.18f + or.nextFloat() * 0.06f)
                if (or.nextBoolean()) rock(cx - 0.3f, cz + 0.24f, 0.12f)
                if (or.nextFloat() < 0.6f) undergrowth(cx + 0.02f, cz + 0.34f, 0.7f)
            } else {
                tree(cx + cos(a) * 0.08f, cz - 0.06f, 0.8f + or.nextFloat() * 0.14f, near = true)
                if (or.nextFloat() < 0.6f) bush(cx + cos(a + 2f) * 0.32f, cz + 0.24f + abs(sin(a)) * 0.08f, 0.72f)
                else undergrowth(cx + cos(a + 2f) * 0.3f, cz + 0.3f, 0.9f)
            }
        }

        // The forest around the field: an undergrowth hedge first, then trees that close up further out.
        for (y in -reach until h + reach) for (x in -reach until w + reach) {
            if (x in 0 until w && y in 0 until h) continue
            val d = max(max(-x, x - (w - 1)), max(-y, y - (h - 1)))
            val chance = (if (set.look.dead) 0.3f else if (city) (if (d <= 2) 0.3f else 0.42f) else if (d <= 1) 0.34f else if (d <= 2) 0.75f else 0.95f) * (0.4f + 0.6f * density)
            if (rnd.nextFloat() < chance) {
                val px = x + 0.15f + rnd.nextFloat() * 0.7f
                val pz = y + 0.15f + rnd.nextFloat() * 0.7f
                if (free(px, pz, 0.42f) && !blocked(px, pz, 0.12f)) tree(px, pz, 1.05f + rnd.nextFloat() * 0.4f + min(d, 4) * 0.07f, near = d <= 2)
            }
            if (d > 3) continue
            repeat(if (d <= 1) 3 else 2) {
                if (rnd.nextFloat() > 0.62f * density) return@repeat
                val px = x + rnd.nextFloat()
                val pz = y + rnd.nextFloat()
                if (!free(px, pz, 0.1f) || blocked(px, pz, 0.05f)) return@repeat
                if (rnd.nextFloat() < 0.4f && free(px, pz, 0.32f)) bush(px, pz, 0.8f + rnd.nextFloat() * 0.6f) else undergrowth(px, pz, 0.9f + rnd.nextFloat() * 0.4f)
            }
            if (!city && d <= 2 && rnd.nextFloat() < 0.12f && free(x + 0.5f, y + 0.5f, 0.45f) && !blocked(x + 0.5f, y + 0.5f, 0.4f)) {
                val farms = theme == LevelTheme.MEADOW || theme == LevelTheme.AUTUMN
                when {
                    farms && rnd.nextFloat() < 0.35f -> out.solids.stamp(set.hay, x + 0.5f, 0f, y + 0.5f, turn(), 1.15f)
                    set.look.dead || rnd.nextFloat() < 0.45f -> rock(x + 0.5f, y + 0.5f, 0.4f + rnd.nextFloat() * 0.35f)
                    rnd.nextFloat() < 0.6f -> out.solids.stamp(set.logs, x + 0.5f, 0f, y + 0.5f, turn(), 1.1f)
                    else -> out.solids.stamp(set.barrels, x + 0.5f, 0f, y + 0.5f, turn(), 1.1f)
                }
                out.shades += PaintedGround.Shade(x + 0.5f, y + 0.5f, 0.55f, 0.5f)
            }
        }

        // The woods roll on to the horizon in bigger, simpler trees, so the edge of the world never shows.
        val step = 1.55f
        var fz = -reach - WOODS
        while (!city && fz < h + reach + WOODS) {
            var fx = -reach - WOODS
            while (fx < w + reach + WOODS) {
                val px = fx + rnd.nextFloat() * step
                val pz = fz + rnd.nextFloat() * step
                fx += step
                if (px > -reach && px < w + reach && pz > -reach && pz < h + reach) continue
                if (rnd.nextFloat() > (0.55f + 0.4f * density) * (if (set.look.dead) 0.4f else 1f) || !free(px, pz, 0.7f) || blocked(px, pz, 0.2f)) continue
                val pine = !set.look.dead && rnd.nextFloat() < set.look.pineShare
                val proto = (if (pine) set.farPines else set.canopies).pick(rnd)
                out.chunk(out.far, px, pz).stamp(proto, px, 0f, pz, turn(), 1.55f + rnd.nextFloat() * 0.45f, light())
            }
            fz += step
        }

        // Inside the field: plants gather along roads and shores, the open meadow stays calm for building.
        var z = 0.12f
        while (!city && z < h) {
            var x = 0.12f
            while (x < w) {
                val px = x + (rnd.nextFloat() - 0.5f) * 0.3f
                val pz = z + (rnd.nextFloat() - 0.5f) * 0.3f
                x += 0.34f
                val tile = tiles[pz.toInt().coerceIn(0, h - 1) * w + px.toInt().coerceIn(0, w - 1)]
                if (tile == Tile.ROCK || tile == Tile.TREE) continue
                val rd = roadDistance(px, pz)
                val wd = waterDistance(px, pz)
                val edge = min(rd, wd)
                if (edge < 0.05f) continue
                val roll = rnd.nextFloat()
                if (edge < 0.26f) {
                    if (roll > 0.52f * density) continue
                    if (wd < rd && !set.look.dead && !set.look.snow && rnd.nextFloat() < 0.4f) out.plants.stamp(set.reeds.pick(rnd), px, 0f, pz, turn(), 0.8f + rnd.nextFloat() * 0.3f, light())
                    else undergrowth(px, pz, 0.7f + rnd.nextFloat() * 0.35f)
                } else when {
                    roll < 0.085f * density -> out.plants.stamp(set.grass.pick(rnd), px, 0f, pz, turn(), 0.8f + rnd.nextFloat() * 0.4f, light())
                    roll < 0.103f * density -> out.plants.stamp(set.flowers.pick(rnd), px, 0f, pz, turn(), 0.75f)
                    roll < 0.112f * density -> out.solids.stamp(set.pebbles.pick(rnd), px, -0.01f, pz, turn(), 0.05f + rnd.nextFloat() * 0.05f)
                }
            }
            z += 0.34f
        }
        return out
    }
}
