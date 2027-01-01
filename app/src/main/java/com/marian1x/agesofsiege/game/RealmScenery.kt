package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.Terrain
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.V3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Everything that grows and stands on the map: woods, mountains, fields, villages, bridges and the towns around the Keeps. */
internal class RealmScenery(private val land: RealmLand) {
    private val world = land.world
    private val rnd = Random(world.seed)

    /** Windmills whose sails turn: x, y, z, direction. */
    val mills = ArrayList<FloatArray>()
    private val taken = ArrayList<FloatArray>()

    private fun proto(make: MeshBuilder.(Random) -> Unit) = MeshBuilder().apply { make(Random(rnd.nextInt())) }

    private val pines = List(3) { proto { pine(it, 0x28603E, 0x62A858, 0x3E7E4C) } }
    private val whitePines = List(3) { proto { pine(it, 0x3A6A62, 0x88AEA8, 0xF6FAFD) } }
    private val crowns = List(3) { k -> proto { leafy(it, 0x2C6A30, intArrayOf(0x86B83E, 0x6CA83A, 0x98C24A)[k]) } }
    private val golden = List(2) { k -> proto { leafy(it, 0x9A5A22, intArrayOf(0xE8A83C, 0xDE7C38)[k]) } }
    private val willows = List(2) { proto { leafy(it, 0x2E4A2C, 0x7C8C4A) } }
    private val dead = List(2) { proto { bare(it) } }
    private val cacti = List(2) { proto { cactus(it) } }
    private val palms = List(2) { proto { palm(it) } }
    private val rocks = List(3) { proto { ico(1f, 0x8E8890, 1, 0.3f, it.nextInt(), 0.75f, 0.3f) } }
    private val redRocks = List(2) { proto { ico(1f, 0xB4744A, 1, 0.3f, it.nextInt(), 0.7f, 0.3f) } }
    private val bushes = List(2) { k -> proto { ico(1f, intArrayOf(0x5E9A3E, 0x74A648)[k], 1, 0.22f, it.nextInt(), 0.7f, 0.25f) } }

    private fun MeshBuilder.put(p: MeshBuilder, x: Float, z: Float, s: Float, sink: Float = 0.03f) =
        stamp(p, x, land.heightAt(x, z) - sink, z, rnd.nextFloat() * 6.28f, s, 0.9f + rnd.nextFloat() * 0.2f)

    private fun MeshBuilder.tree(x: Float, z: Float, size: Float) {
        val snow = land.snow(x, z)
        val desert = land.desert(x, z)
        val swamp = land.swamp(x, z)
        val luck = rnd.nextFloat()
        val kind = when {
            snow > 0.5f -> if (luck < 0.94f) whitePines else dead
            desert > 0.5f -> if (luck < 0.55f) cacti else palms
            swamp > 0.5f -> if (luck < 0.5f) willows else if (luck < 0.8f) dead else pines
            land.noise(x, z, 7f, 55) > 0.68f && luck < 0.5f -> golden
            luck < 0.55f -> pines
            else -> crowns
        }
        put(kind[rnd.nextInt(kind.size)], x, z, size)
        land.shade(x, z, 0.5f * size, if (snow > 0.5f) 0.35f else 0.55f)
    }

    /** All that never changes, as one mesh. */
    fun build(homes: Collection<Int>): MeshBuilder {
        val b = MeshBuilder()
        b.bridges()
        b.villages(homes)
        for (cell in homes) {
            b.farms(cell, 3 + rnd.nextInt(3), 3.1f, 5.4f)
            val (x, z) = land.spot(cell)
            land.shade(x, z, 2.1f, 0.5f)
        }
        val blocked = HashSet<Int>()
        for (p in world.pois) blocked += world.idx(p.x, p.y)
        for (h in homes) for (dy in -1..1) for (dx in -1..1) {
            val x = h % World.W + dx
            val y = h / World.W + dy
            if (world.inBounds(x, y)) blocked += world.idx(x, y)
        }
        for (y in 0 until World.H) for (x in 0 until World.W) {
            if (world.idx(x, y) in blocked) continue
            b.cell(x, y, world.terrainAt(x, y))
        }
        // The coast beyond the last cells grows wild.
        repeat(1400) {
            val x = -7f + rnd.nextFloat() * (RealmLand.WIDE + 14f)
            val z = -7f + rnd.nextFloat() * (RealmLand.DEEP + 14f)
            if (x > 0f && z > 0f && x < RealmLand.WIDE && z < RealmLand.DEEP) return@repeat
            if (!land.dry(x, z, 0.2f) || !land.free(x, z, 0.25f)) return@repeat
            if (land.noise(x, z, 4.5f, 57) > 0.5f) b.tree(x, z, 0.7f + rnd.nextFloat() * 0.4f)
        }
        return b
    }

    private fun MeshBuilder.cell(cx: Int, cy: Int, t: Terrain) {
        val mx = (cx + 0.5f) * RealmLand.CELL
        val mz = (cy + 0.5f) * RealmLand.CELL
        val desert = land.desert(mx, mz)
        val trees = when (t) {
            Terrain.FOREST -> if (desert > 0.5f) 2 + rnd.nextInt(2) else 6 + rnd.nextInt(3)
            Terrain.GRASS -> if (rnd.nextFloat() < 0.14f) 1 + rnd.nextInt(2) else 0
            Terrain.HILLS -> if (rnd.nextFloat() < 0.35f) 1 else 0
            else -> 0
        }
        fun place(edge: Float) = (cx * RealmLand.CELL + edge + rnd.nextFloat() * (RealmLand.CELL - 2 * edge)) to (cy * RealmLand.CELL + edge + rnd.nextFloat() * (RealmLand.CELL - 2 * edge))
        repeat(trees) {
            val (x, z) = place(0.05f)
            if (land.free(x, z, 0.2f) && taken.none { hypot(it[0] - x, it[1] - z) < it[2] }) tree(x, z, 0.75f + rnd.nextFloat() * 0.45f)
        }
        if (t == Terrain.GRASS || t == Terrain.HILLS) if (rnd.nextFloat() < 0.3f) {
            val (x, z) = place(0.3f)
            if (land.free(x, z, 0.15f) && land.snow(x, z) < 0.5f) {
                if (desert > 0.5f) put(redRocks[rnd.nextInt(2)], x, z, 0.1f + rnd.nextFloat() * 0.14f)
                else put(bushes[rnd.nextInt(2)], x, z, 0.1f + rnd.nextFloat() * 0.07f)
            }
        }
        if (t == Terrain.MOUNTAIN) {
            // A tall peak near the middle of the cell and lower ones leaning on it: ranges grow together.
            val x = mx + (rnd.nextFloat() - 0.5f) * 1.1f
            val z = mz + (rnd.nextFloat() - 0.5f) * 1.1f
            peak(x, z, 1.15f + rnd.nextFloat() * 0.4f, 1.5f + rnd.nextFloat() * 1.3f, 0.25f)
            val turn = rnd.nextFloat() * 6.28f
            repeat(2) { k ->
                val a = turn + k * 2.6f
                peak(x + cos(a) * 0.72f, z + sin(a) * 0.72f, 0.5f + rnd.nextFloat() * 0.18f, 0.75f + rnd.nextFloat() * 0.55f, 0.2f)
            }
        }
        if (t == Terrain.MOUNTAIN || (t == Terrain.HILLS && rnd.nextFloat() < 0.3f)) repeat(1 + rnd.nextInt(2)) {
            val (x, z) = place(0.3f)
            if (land.free(x, z, 0.15f)) put(if (desert > 0.5f) redRocks[rnd.nextInt(2)] else rocks[rnd.nextInt(3)], x, z, 0.14f + rnd.nextFloat() * 0.16f)
        }
    }

    // ------------------------------------------------------------------ mountains

    /** A craggy peak: ridges and gullies run down from the top, snow lies on the high ridges and melts away unevenly. */
    private fun MeshBuilder.peak(x: Float, z: Float, r: Float, tall: Float, sink: Float) {
        val desert = land.desert(x, z) > 0.5f
        val cold = land.snow(x, z) > 0.5f
        // The red mountains of the desert are flat on top.
        val h = if (desert) tall * 0.72f else tall
        val y = land.heightAt(x, z) - sink
        val n = 12
        val turn = rnd.nextFloat() * 6.28f
        val rings = if (desert) floatArrayOf(1f, 0.74f, 0.6f, 0.5f) else floatArrayOf(1f, 0.66f, 0.4f, 0.17f)
        val ys = if (desert) floatArrayOf(0f, 0.34f, 0.72f, 0.97f) else floatArrayOf(0f, 0.3f, 0.6f, 0.86f)
        val leanX = (rnd.nextFloat() - 0.5f) * 0.3f * r
        val leanZ = (rnd.nextFloat() - 0.5f) * 0.3f * r
        val side = FloatArray(n) { (if (it % 2 == 0) (if (desert) 1.05f else 1.12f) else (if (desert) 0.95f else 0.85f)) + (rnd.nextFloat() - 0.5f) * 0.18f }
        val melt = FloatArray(n) { rnd.nextFloat() * 0.3f - if (cold) 0.3f else 0f }
        val snowy = !desert && (h > 1.3f || cold)
        val p = Array(rings.size) { k ->
            Array(n) { i ->
                val a = turn + (i + (rnd.nextFloat() - 0.5f) * 0.35f) * MeshBuilder.TAU / n
                val q = r * rings[k] * (1f + (side[i] - 1f) * (if (k == 3) 0.6f else 1f))
                val px = x + cos(a) * q + leanX * ys[k]
                val pz = z + sin(a) * q + leanZ * ys[k]
                val py = y + h * (ys[k] + (rnd.nextFloat() - 0.5f) * 0.07f)
                // The foot follows the land down to the shore instead of floating over it.
                V3(px, if (k == 0) min(py, land.heightAt(px, pz) - 0.06f) else py, pz)
            }
        }
        val top = V3(x + leanX, y + h, z + leanZ)
        fun tone(k: Int, i: Int): Int {
            val ridge = i % 2 == 0
            val rock = if (desert) MeshBuilder.mix(if (ridge) 0xC4804E else 0x8E4E34, if (k % 2 == 0) 0xE0A468 else 0xB4683E, 0.45f)
            else MeshBuilder.mix(if (ridge) 0x8A7C6E else 0x645A58, 0x9C9490, ys[k] * 0.5f)
            return when {
                k == 0 -> MeshBuilder.mix(rock, if (desert) 0xC89254 else if (cold) 0xC4CED8 else 0x7E8458, 0.55f)
                snowy && ys[k] + (if (ridge) 0.1f else -0.06f) > 0.5f + melt[i] -> if (ridge) 0xF4F8FC else 0xD2DEEE
                else -> rock
            }
        }
        val peakTone = if (desert) 0xE6B078 else if (snowy) 0xFAFCFF else 0xB0ACB0
        fun face(a: V3, c: V3, d: V3, ca: Int, cc: Int, cd: Int) {
            val f = (c - a).cross(d - a).normalized()
            // Leaned towards the sky, so no flank turns black whichever way it faces.
            val g = ((if (f.y < 0f) f * -1f else f) + V3(0f, 0.55f, 0f)).normalized()
            fun soft(v: V3) = (g * 1.6f + V3(v.x - x, h * 0.25f, v.z - z).normalized()).normalized()
            triN(a, c, d, soft(a), soft(c), soft(d), ca, cc, cd)
        }
        for (i in 0 until n) {
            val j = (i + 1) % n
            for (k in 0 until rings.size - 1) {
                face(p[k][i], p[k + 1][i], p[k + 1][j], tone(k, i), tone(k + 1, i), tone(k + 1, j))
                face(p[k][i], p[k + 1][j], p[k][j], tone(k, i), tone(k + 1, j), tone(k, j))
            }
            val last = rings.size - 1
            face(p[last][i], top, p[last][j], tone(last, i), peakTone, tone(last, j))
        }
        land.shade(x, z, r * 1.5f, 0.4f)
    }

    // ------------------------------------------------------------------ trees

    private fun MeshBuilder.pine(rnd: Random, low: Int, high: Int, crest: Int) {
        cone(6, 0.085f, 0f, 0.36f, 0x6B4A2E)
        val lean = (rnd.nextFloat() - 0.5f) * 0.06f
        skirt(0.37f, 0.14f, 0.62f, low, high, crest, 0f, rnd)
        skirt(0.3f, 0.36f, 0.84f, low, high, crest, lean * 0.4f, rnd)
        skirt(0.22f, 0.59f, 1.04f, low, high, crest, lean * 0.7f, rnd)
        skirt(0.14f, 0.82f, 1.24f, low, high, crest, lean, rnd)
    }

    /** One tier of a pine: drooping branches with ragged tips, dark between them and light at the ends. */
    private fun MeshBuilder.skirt(r: Float, y0: Float, y1: Float, low: Int, high: Int, crest: Int, lean: Float, rnd: Random) {
        val n = 7
        val turn = rnd.nextFloat() * 6.28f
        val top = V3(lean, y1, 0f)
        for (i in 0 until n) {
            val a = turn + i * MeshBuilder.TAU / n
            val half = MeshBuilder.TAU / n / 2f
            val long = r * (0.9f + rnd.nextFloat() * 0.25f)
            val tip = V3(lean + cos(a) * long, y0 - r * 0.08f, sin(a) * long)
            val left = V3(lean + cos(a - half) * r * 0.66f, y0 + r * 0.22f, sin(a - half) * r * 0.66f)
            val right = V3(lean + cos(a + half) * r * 0.66f, y0 + r * 0.22f, sin(a + half) * r * 0.66f)
            val out = V3(cos(a), 0.8f, sin(a)).normalized()
            val nl = V3(cos(a - half), 0.5f, sin(a - half)).normalized()
            val nr = V3(cos(a + half), 0.5f, sin(a + half)).normalized()
            triN(top, left, tip, out, nl, out, crest, low, high)
            triN(top, tip, right, out, out, nr, crest, high, low)
        }
    }

    private fun MeshBuilder.leafy(rnd: Random, low: Int, light: Int) {
        cone(6, 0.085f, 0f, 0.4f, 0x6B4A2E)
        val turn = rnd.nextFloat() * 6.28f
        crown(0f, 0.72f, 0f, 0.3f, low, light, 1, rnd)
        for (k in 0..2) {
            val a = turn + k * 2.09f
            crown(cos(a) * 0.2f, 0.48f + k * 0.05f, sin(a) * 0.2f, 0.23f, MeshBuilder.shade(low, 0.9f), light, 0, rnd)
        }
    }

    /** A leafy crown: a ball with an uneven, tufted surface, lit from above. */
    private fun MeshBuilder.crown(x: Float, y: Float, z: Float, r: Float, low: Int, high: Int, fine: Int, rnd: Random) {
        val (verts, faces) = MeshBuilder.icosphere(fine)
        val c = V3(x, y, z)
        val bump = FloatArray(verts.size) { r * (0.88f + rnd.nextFloat() * 0.3f) }
        val fleck = FloatArray(verts.size) { rnd.nextFloat() * 0.3f - 0.15f }
        fun tone(i: Int) = MeshBuilder.mix(low, high, (verts[i].y * 0.5f + 0.5f + fleck[i]).coerceIn(0f, 1f))
        for ((i, j, k) in faces) {
            val p = verts[i] * bump[i]
            val q = verts[j] * bump[j]
            val s = verts[k] * bump[k]
            // Half way between round and faceted: tufts catch the light without looking like a gem.
            val flat = (q - p).cross(s - p).normalized()
            val face = if (flat.dot(verts[i]) < 0f) flat * -1f else flat
            fun n(v: V3) = (v + face * 0.7f).normalized()
            triN(c + p, c + q, c + s, n(verts[i]), n(verts[j]), n(verts[k]), tone(i), tone(j), tone(k))
        }
    }

    private fun MeshBuilder.limb(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r0: Float, r1: Float, color: Int) {
        val d = V3(bx - ax, by - ay, bz - az)
        val len = sqrt(d.dot(d))
        push {
            translate(ax, ay, az)
            rotateY(kotlin.math.atan2(d.x, d.z))
            rotateX(kotlin.math.acos((d.y / len).coerceIn(-1f, 1f)))
            prism(5, r0, r1, 0f, len, color, capBottom = false)
        }
    }

    private fun MeshBuilder.bare(rnd: Random) {
        val bark = 0x6E6458
        limb(0f, 0f, 0f, 0.05f, 0.55f, 0.02f, 0.07f, 0.045f, bark)
        repeat(4) {
            val a = it * 1.6f + rnd.nextFloat()
            val y = 0.32f + it * 0.07f
            limb(0.04f, y, 0.01f, 0.04f + cos(a) * 0.28f, y + 0.26f, sin(a) * 0.28f, 0.035f, 0.01f, bark)
        }
    }

    private fun MeshBuilder.cactus(rnd: Random) {
        val green = 0x5C8E4A
        prism(7, 0.085f, 0.075f, 0f, 0.56f, green, 0x8AB45E, capBottom = false)
        cone(7, 0.075f, 0.56f, 0.64f, 0x8AB45E)
        for (s in intArrayOf(-1, 1)) {
            val y = 0.24f + rnd.nextFloat() * 0.1f
            box(s * 0.07f - 0.03f, y, -0.04f, s * 0.19f + 0.03f, y + 0.07f, 0.04f, green)
            push { translate(s * 0.2f, y, 0f); prism(6, 0.048f, 0.04f, 0f, 0.22f + rnd.nextFloat() * 0.08f, green, 0x8AB45E) }
        }
    }

    private fun MeshBuilder.palm(rnd: Random) {
        val lean = 0.1f + rnd.nextFloat() * 0.12f
        limb(0f, 0f, 0f, lean * 0.5f, 0.42f, 0f, 0.06f, 0.045f, 0x9A7448)
        limb(lean * 0.5f, 0.42f, 0f, lean, 0.84f, 0f, 0.045f, 0.035f, 0xA8825A)
        val n = 7
        for (i in 0 until n) {
            val a = i * MeshBuilder.TAU / n + rnd.nextFloat() * 0.3f
            val c = cos(a)
            val s = sin(a)
            val root = V3(lean, 0.84f, 0f)
            val mid = V3(lean + c * 0.24f, 0.94f, s * 0.24f)
            val tip = V3(lean + c * 0.5f, 0.74f, s * 0.5f)
            val w = V3(-s * 0.075f, -0.02f, c * 0.075f)
            val up = V3(c * 0.3f, 1f, s * 0.3f).normalized()
            triN(root, mid + w, mid - w, up, up, up, 0x4E7E34, 0x6E9E40, 0x6E9E40)
            triN(mid + w, tip, mid - w, up, up, up, 0x6E9E40, 0x9CC054, 0x6E9E40)
        }
    }

    // ------------------------------------------------------------------ what people built

    private fun MeshBuilder.bridges() {
        for ((x, z, yaw, long, half) in land.bridges) {
            val y = land.heightAt(x, z)
            push {
                translate(x, y, z)
                rotateY(yaw)
                val w = half + 0.1f
                val stone = 0xB8AC98
                val n = 6
                fun arch(t: Float) = 0.06f + 0.11f * sin(t * PI.toFloat())
                for (i in 0 until n) {
                    val t0 = i / n.toFloat()
                    val t1 = (i + 1) / n.toFloat()
                    val z0 = (t0 - 0.5f) * long
                    val z1 = (t1 - 0.5f) * long
                    quad(V3(-w, arch(t0), z0), V3(-w, arch(t1), z1), V3(w, arch(t1), z1), V3(w, arch(t0), z0), if (i % 2 == 0) 0xC8A878 else 0xBC9A6A)
                    for (s in intArrayOf(-1, 1)) {
                        quad(V3(s * w, arch(t0) + 0.09f, z0), V3(s * w, arch(t1) + 0.09f, z1), V3(s * w, arch(t1) - 0.1f, z1), V3(s * w, arch(t0) - 0.1f, z0), stone)
                        quad(V3(s * w, arch(t0) + 0.09f, z0), V3(s * w, arch(t1) + 0.09f, z1), V3(s * (w - 0.045f), arch(t1) + 0.09f, z1), V3(s * (w - 0.045f), arch(t0) + 0.09f, z0), 0xDCD2C0)
                    }
                }
                for (s in intArrayOf(-1, 1)) for (e in intArrayOf(-1, 1)) push { translate(s * w, 0f, e * long / 2); cbox(0.09f, 0.09f, -0.06f, 0.24f, stone, 0xE2D8C6) }
            }
        }
    }

    /** A field of crops in rows that follow the ground. */
    private fun MeshBuilder.field(x: Float, z: Float, yaw: Float, w: Float, d: Float): Boolean {
        val c = cos(yaw)
        val s = sin(yaw)
        fun at(u: Float, v: Float) = V3(x + c * u + s * v, 0f, z - s * u + c * v)
        for (u in floatArrayOf(-0.5f, 0f, 0.5f)) for (v in floatArrayOf(-0.5f, 0f, 0.5f)) {
            val p = at(u * (w + 0.2f), v * (d + 0.2f))
            if (!land.free(p.x, p.z, 0.16f) || land.heightAt(p.x, p.z) > 0.35f) return false
            if (taken.any { hypot(it[0] - p.x, it[1] - p.z) < it[2] }) return false
        }
        val (low, high) = when (rnd.nextInt(5)) {
            0, 1 -> 0xC8982E to 0xF2CE5A // wheat
            2 -> 0x4E7E2E to 0x86B444 // greens
            3 -> 0x7A5230 to 0xA87848 // ploughed
            else -> if (rnd.nextFloat() < 0.4f) 0x6A5A9A to 0xA88ED0 else 0xA8B83A to 0xDCE06A
        }
        val rows = (w / 0.12f).toInt().coerceAtLeast(4)
        val steps = (d / 0.3f).toInt().coerceAtLeast(2)
        for (i in 0 until rows) for (k in 0 until steps) {
            val u0 = (i / rows.toFloat() - 0.5f) * w
            val u1 = ((i + 1) / rows.toFloat() - 0.5f) * w
            val v0 = (k / steps.toFloat() - 0.5f) * d
            val v1 = ((k + 1) / steps.toFloat() - 0.5f) * d
            fun lift(u: Float, v: Float, h: Float) = at(u, v).let { V3(it.x, land.heightAt(it.x, it.z) + h, it.z) }
            val um = (u0 + u1) / 2
            val a0 = lift(u0, v0, 0.03f); val a1 = lift(u0, v1, 0.03f)
            val m0 = lift(um, v0, 0.085f); val m1 = lift(um, v1, 0.085f)
            val b0 = lift(u1, v0, 0.03f); val b1 = lift(u1, v1, 0.03f)
            val up = V3(0f, 1f, 0f)
            val left = V3(-c * 0.5f, 1f, s * 0.5f).normalized()
            val right = V3(c * 0.5f, 1f, -s * 0.5f).normalized()
            triN(a0, a1, m1, left, left, up, low, low, high)
            triN(a0, m1, m0, left, up, up, low, high, high)
            triN(m0, m1, b1, up, up, right, high, high, low)
            triN(m0, b1, b0, up, right, right, high, low, low)
        }
        taken += floatArrayOf(x, z, hypot(w, d) * 0.5f + 0.08f)
        return true
    }

    private fun mild(x: Float, z: Float) = land.snow(x, z) < 0.3f && land.desert(x, z) < 0.3f && land.swamp(x, z) < 0.5f

    private fun MeshBuilder.farms(cell: Int, count: Int, near: Float, far: Float) {
        val (hx, hz) = land.spot(cell)
        var left = count
        repeat(count * 9) {
            if (left == 0) return
            val a = rnd.nextFloat() * 6.28f
            val r = near + rnd.nextFloat() * (far - near)
            val x = hx + cos(a) * r
            val z = hz + sin(a) * r
            if (mild(x, z) && field(x, z, rnd.nextFloat() * 3.14f, 0.7f + rnd.nextFloat() * 0.7f, 0.6f + rnd.nextFloat() * 0.5f)) left--
        }
    }

    /** Hamlets along the roads, far from every city. */
    private fun MeshBuilder.villages(homes: Collection<Int>) {
        val spots = land.roads.flatMap { it.points.filterIndexed { k, _ -> k % 7 == 3 } }.shuffled(rnd)
        val built = ArrayList<FloatArray>()
        for (p in spots) {
            if (built.size >= 13) break
            val x = p[0]
            val z = p[1]
            if (homes.any { c -> land.spot(c).let { hypot(it[0] - x, it[1] - z) < 5.5f } }) continue
            if (world.pois.any { hypot((it.x + 0.5f) * RealmLand.CELL - x, (it.y + 0.5f) * RealmLand.CELL - z) < 2.6f }) continue
            if (built.any { hypot(it[0] - x, it[1] - z) < 6.5f } || land.heightAt(x, z) > 0.4f) continue
            var houses = 0
            repeat(26) {
                if (houses >= 6) return@repeat
                val a = rnd.nextFloat() * 6.28f
                val r = 0.35f + rnd.nextFloat() * 1.05f
                val hx = x + cos(a) * r
                val hz = z + sin(a) * r
                if (!land.free(hx, hz, 0.2f) || taken.any { hypot(it[0] - hx, it[1] - hz) < it[2] + 0.18f }) return@repeat
                hut(hx, hz)
                taken += floatArrayOf(hx, hz, 0.24f)
                houses++
            }
            if (houses < 2) continue
            built += p
            val cell = (z / RealmLand.CELL).toInt().coerceIn(0, World.H - 1) * World.W + (x / RealmLand.CELL).toInt().coerceIn(0, World.W - 1)
            if (mild(x, z)) {
                mill(x, z)
                farms(cell, 3, 1.3f, 2.9f)
            }
        }
    }

    private fun MeshBuilder.mill(x: Float, z: Float) {
        repeat(12) {
            val a = rnd.nextFloat() * 6.28f
            val px = x + cos(a) * 1.5f
            val pz = z + sin(a) * 1.5f
            if (!land.free(px, pz, 0.3f) || taken.any { hypot(it[0] - px, it[1] - pz) < it[2] + 0.28f }) return@repeat
            val y = land.heightAt(px, pz)
            push {
                translate(px, y - 0.04f, pz)
                prism(8, 0.2f, 0.13f, 0f, 0.56f, 0xF0E6D0, capBottom = false)
                prism(8, 0.215f, 0.2f, 0f, 0.1f, 0xA89C8C, capBottom = false)
                cone(8, 0.18f, 0.55f, 0.76f, 0xB4532E)
                box(-0.04f, 0f, 0.17f, 0.04f, 0.17f, 0.21f, 0x6A4628)
                box(-0.02f, 0.5f, 0.1f, 0.02f, 0.54f, 0.24f, 0x6A4628)
            }
            land.shade(px, pz, 0.42f, 0.5f)
            taken += floatArrayOf(px, pz, 0.45f)
            mills += floatArrayOf(px, y + 0.48f, pz + 0.24f)
            return
        }
    }

    /** A small house of the countryside, as its climate wants it. */
    private fun MeshBuilder.hut(x: Float, z: Float) {
        val snow = land.snow(x, z) > 0.5f
        val desert = land.desert(x, z) > 0.5f
        push {
            translate(x, land.heightAt(x, z) - 0.03f, z)
            rotateY((rnd.nextFloat() - 0.5f) * 1.6f)
            val w = 0.24f + rnd.nextFloat() * 0.07f
            val d = 0.3f + rnd.nextFloat() * 0.1f
            if (desert) {
                cbox(w * 1.1f, d, 0f, 0.2f, 0xE6C48C, 0xF2DCAE)
                cbox(w * 0.7f, d * 0.6f, 0.2f, 0.32f, 0xDCB47A, 0xF2DCAE)
                box(-0.035f, 0f, d / 2, 0.035f, 0.12f, d / 2 + 0.012f, 0x7A4E2A)
            } else {
                cbox(w, d, 0f, 0.17f, if (snow) 0x9A7048 else 0xF0E2C4)
                gable(w * 1.3f, d * 1.16f, 0.16f, 0.17f, if (snow) 0xF2F6FA else if (rnd.nextFloat() < 0.6f) 0xC4583A else 0xC89A4A)
                box(-0.035f, 0f, d / 2, 0.035f, 0.11f, d / 2 + 0.012f, 0x5E3E22)
                box(w * 0.18f, 0.2f, -d * 0.2f, w * 0.34f, 0.36f, -d * 0.02f, 0x9A8C80)
            }
        }
        land.shade(x, z, 0.34f, 0.5f)
    }

    // ------------------------------------------------------------------ the town around a Keep

    /**
     * The houses and walls that grow around a Keep of [level] in [era]. [core] is how much room the Keep itself takes.
     * Draw it with the neon material: the last ages have lights.
     */
    fun town(cell: Int, era: Era, level: Int, core: Float): MeshBuilder {
        val b = MeshBuilder()
        val rnd = Random(cell * 31 + level)
        val (hx, hz) = land.spot(cell)
        val wanted = (6 + level * 2).coerceAtMost(26)
        val placed = ArrayList<FloatArray>()
        var k = 0
        while (placed.size < wanted && k < wanted * 6) {
            val a = k * 2.39996f + cell
            val r = core + 0.24f + 1.25f * sqrt(k / (wanted * 3f))
            k++
            val x = hx + cos(a) * r
            val z = hz + sin(a) * r
            if (!land.free(x, z, 0.16f) || placed.any { hypot(it[0] - x, it[1] - z) < 0.42f }) continue
            placed += floatArrayOf(x, z)
            b.push {
                translate(x, land.heightAt(x, z) - 0.03f, z)
                rotateY(kotlin.math.atan2(x - hx, z - hz) + (rnd.nextFloat() - 0.5f) * 0.5f)
                scale(1.3f)
                house(era, rnd)
            }
        }
        if (level >= 4) b.walls(hx, hz, core + 1.75f, era)
        return b
    }

    private fun MeshBuilder.house(era: Era, rnd: Random) {
        val w = 0.24f + rnd.nextFloat() * 0.06f
        val d = 0.27f + rnd.nextFloat() * 0.07f
        when (era) {
            Era.MEDIEVAL -> {
                cbox(w, d, 0f, 0.2f, 0xF2E4C6)
                gable(w * 1.28f, d * 1.14f, 0.19f, 0.19f, if (rnd.nextFloat() < 0.7f) 0xC4563A else 0xB88A4A)
                box(-0.03f, 0f, d / 2, 0.03f, 0.11f, d / 2 + 0.01f, 0x5E3E22)
            }
            Era.GUNPOWDER -> {
                val h = 0.25f + rnd.nextFloat() * 0.1f
                cbox(w, d, 0f, h, 0xB86A4A)
                cbox(w * 1.06f, d * 1.06f, h * 0.48f, h * 0.54f, 0xF0E4CC)
                gable(w * 1.24f, d * 1.1f, h, 0.15f, if (rnd.nextFloat() < 0.5f) 0xD07A40 else 0x4A6A9A)
                box(w * 0.14f, h, -d * 0.2f, w * 0.34f, h + 0.2f, 0f, 0x8E5240)
            }
            Era.INDUSTRIAL -> if (rnd.nextFloat() < 0.3f) {
                // A mill with a saw-tooth roof and its chimney.
                cbox(w * 1.3f, d * 1.25f, 0f, 0.2f, 0x9A5240)
                for (i in 0..1) push { translate(0f, 0f, (i - 0.5f) * d * 0.6f); gable(w * 1.3f, d * 0.58f, 0.2f, 0.1f, 0x59606C) }
                push { translate(w * 0.5f, 0f, -d * 0.45f); prism(7, 0.055f, 0.04f, 0f, 0.62f, 0xA85C46, 0x2A2622) }
            } else {
                val h = 0.26f + rnd.nextFloat() * 0.1f
                cbox(w, d, 0f, h, 0xA45E48)
                gable(w * 1.15f, d * 1.08f, h, 0.12f, 0x5A6270)
                for (s in intArrayOf(-1, 1)) box(s * w * 0.24f - 0.025f, h * 0.35f, d / 2, s * w * 0.24f + 0.025f, h * 0.65f, d / 2 + 0.008f, MeshBuilder.dim(0xFFD27A))
            }
            Era.MODERN -> {
                val h = 0.28f + rnd.nextFloat() * rnd.nextFloat() * 0.75f
                val wall = intArrayOf(0xE8EAEE, 0xCDD5DE, 0xD8C8B4)[rnd.nextInt(3)]
                cbox(w, w, 0f, h, wall, 0x8A929E)
                var y = 0.07f
                while (y + 0.05f < h) { cbox(w + 0.012f, w + 0.012f, y, y + 0.04f, if (rnd.nextFloat() < 0.3f) MeshBuilder.dim(0xFFE2A0) else 0x4A7AA0); y += 0.1f }
                cbox(w * 0.4f, w * 0.4f, h, h + 0.05f, 0xB4BCC8)
            }
            Era.CYBERPUNK -> {
                val h = 0.4f + rnd.nextFloat() * rnd.nextFloat() * 1.1f
                val glow = intArrayOf(0x5CE8FF, 0xFF5CC8, 0xFFC45C, 0x8C7CFF)[rnd.nextInt(4)]
                cbox(w, w, 0f, h, 0x5A6690, 0x8A96BE)
                var y = 0.08f
                while (y + 0.05f < h) { cbox(w + 0.01f, w + 0.01f, y, y + 0.03f, MeshBuilder.dim(if (rnd.nextFloat() < 0.6f) 0x9CD8FF else 0xFFD898)); y += 0.085f }
                cbox(w * 1.12f, w * 1.12f, h, h + 0.022f, MeshBuilder.neon(glow))
                cbox(w * 0.5f, w * 0.5f, h + 0.02f, h + 0.12f, 0x6A769E)
            }
        }
    }

    private fun MeshBuilder.walls(hx: Float, hz: Float, r: Float, era: Era) {
        val (face, cap) = when (era) {
            Era.MEDIEVAL -> 0xA8A296 to 0xCFC8BA
            Era.GUNPOWDER -> 0xB0705A to 0xE8DCC4
            Era.INDUSTRIAL -> 0x5E6876 to 0x8A94A2
            Era.MODERN -> 0xB8C0C8 to 0xE4E8EC
            Era.CYBERPUNK -> 0x4E5A84 to MeshBuilder.neon(0x5CE8FF)
        }
        val n = 22
        fun corner(i: Int): V3 {
            val a = i * MeshBuilder.TAU / n
            val x = hx + cos(a) * r
            val z = hz + sin(a) * r
            return V3(x, land.heightAt(x, z), z)
        }
        for (i in 0 until n) {
            val a = corner(i)
            val b = corner(i + 1)
            val mx = (a.x + b.x) / 2
            val mz = (a.z + b.z) / 2
            fun clear(x: Float, z: Float) = land.toRoad(x, z) > 0.12f && land.toRiver(x, z) > 0.1f && land.dry(x, z, 0.05f)
            if (!clear(a.x, a.z) || !clear(b.x, b.z) || !clear(mx, mz)) continue
            val len = hypot(b.x - a.x, b.z - a.z)
            push {
                translate(mx, min(a.y, b.y) - 0.04f, mz)
                rotateY(kotlin.math.atan2(b.x - a.x, b.z - a.z))
                cbox(0.07f, len, 0f, 0.2f, face, cap)
            }
            if (i % 2 == 0) push {
                translate(a.x, a.y - 0.04f, a.z)
                prism(7, 0.1f, 0.09f, 0f, 0.3f, face, cap)
            }
        }
    }
}
