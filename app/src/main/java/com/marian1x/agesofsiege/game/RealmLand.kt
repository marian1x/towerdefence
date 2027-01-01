package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.Terrain
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.RealmGround
import com.marian1x.agesofsiege.engine.V3
import java.nio.ByteBuffer
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The geography of a [World] as the map shows it: a winding coast, climates, rivers and roads. The rules only know the
 * cells of the world; everything here grows from its seed and is there for the eye.
 *
 * @param cities cells of the cities, which the roads connect
 */
internal class RealmLand(val world: World, val cities: List<Int>) {
    companion object {
        const val CELL = RealmView.CELL
        /** World units of sea, shore and islands drawn around the cells. */
        const val MARGIN = 14f
        /** Terrain vertices per world unit. */
        private const val RES = 3
        /** Texels per world unit of the distance fields. */
        private const val TEX = 8
        private const val FAR = RealmGround.RANGE - RealmGround.BIAS
        const val WIDE = World.W * CELL
        const val DEEP = World.H * CELL
        private const val ROAD = 0.15f
        private const val TRAIL = 0.07f

        fun hash(a: Int, b: Int, salt: Int = 0): Float {
            var h = a * 374761393 + b * 668265263 + salt * 1274126177
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0xffff) / 65535f // 0..1
        }

        private fun ease(t: Float) = t * t * (3f - 2f * t)
        fun ramp(a: Float, b: Float, v: Float) = ease(((v - a) / (b - a)).coerceIn(0f, 1f))
    }

    /** A river or a road: points (x, z, half width). */
    class Line(val points: List<FloatArray>)

    private val seed = (world.seed xor (world.seed ushr 32)).toInt()
    private val rnd = Random(world.seed)
    private val gw = ((WIDE + 2 * MARGIN) * RES).toInt() + 1
    private val gh = ((DEEP + 2 * MARGIN) * RES).toInt() + 1
    private val heights = FloatArray(gw * gh)
    private val tw = ((WIDE + 2 * MARGIN) * TEX).toInt()
    private val th = ((DEEP + 2 * MARGIN) * TEX).toInt()
    private val road = FloatArray(tw * th) { FAR }
    private val river = FloatArray(tw * th) { FAR }
    private val light = FloatArray(tw * th) { 1f }

    /** Cells with something on them: they keep their place and stay free of rivers and woods. */
    private val landmarks = HashSet<Int>()
    val roads = ArrayList<Line>()
    val rivers = ArrayList<Line>()
    /** Where a road crosses a river: x, z, direction, length. */
    val bridges = ArrayList<FloatArray>()

    // ------------------------------------------------------------------ climates

    private val snowLine = 0.17f + rnd.nextFloat() * 0.09f
    private val desertEast = rnd.nextBoolean()
    private val desertX = WIDE * (if (desertEast) 0.7f + rnd.nextFloat() * 0.2f else 0.24f + rnd.nextFloat() * 0.12f)
    private val desertZ = DEEP * (0.86f + rnd.nextFloat() * 0.12f)
    private val desertR = WIDE * (0.17f + rnd.nextFloat() * 0.05f)
    private val swampX = WIDE * (if (desertEast) 0.28f + rnd.nextFloat() * 0.14f else 0.66f + rnd.nextFloat() * 0.18f)
    private val swampZ = DEEP * (0.78f + rnd.nextFloat() * 0.16f)
    private val swampR = WIDE * (0.11f + rnd.nextFloat() * 0.04f)

    /** How much snow lies here, 0..1. */
    fun snow(x: Float, z: Float): Float = ramp(-0.035f, 0.035f, snowLine + (noise(x, z, 11f, 61) - 0.5f) * 0.2f + (noise(x, z, 3f, 62) - 0.5f) * 0.05f - z / DEEP)
    fun desert(x: Float, z: Float): Float = region(x, z, desertX, desertZ, desertR, 63)
    fun swamp(x: Float, z: Float): Float = region(x, z, swampX, swampZ, swampR, 65) * (1f - desert(x, z))

    private fun region(x: Float, z: Float, cx: Float, cz: Float, r: Float, salt: Int): Float {
        val d = hypot(x - cx, (z - cz) * 1.25f) / r + (noise(x, z, 8f, salt) - 0.5f) * 0.55f + (noise(x, z, 2.4f, salt + 1) - 0.5f) * 0.14f
        return ramp(1.06f, 0.94f, d)
    }

    // ------------------------------------------------------------------ shape of the land

    /** Smooth noise 0..1 with features [size] world units wide. */
    fun noise(x: Float, z: Float, size: Float, salt: Int): Float {
        val fx = x / size
        val fz = z / size
        val ix = floor(fx).toInt()
        val iz = floor(fz).toInt()
        val tx = ease(fx - ix)
        val tz = ease(fz - iz)
        val s = salt + seed * 31
        val a = hash(ix, iz, s) * (1 - tx) + hash(ix + 1, iz, s) * tx
        val b = hash(ix, iz + 1, s) * (1 - tx) + hash(ix + 1, iz + 1, s) * tx
        return a * (1 - tz) + b * tz
    }

    private inline fun cells(x: Float, z: Float, f: (Int, Int) -> Float): Float {
        val fx = x / CELL - 0.5f
        val fz = z / CELL - 0.5f
        val ix = floor(fx).toInt()
        val iz = floor(fz).toInt()
        val tx = ease(fx - ix)
        val tz = ease(fz - iz)
        val x0 = ix.coerceIn(0, World.W - 1)
        val x1 = (ix + 1).coerceIn(0, World.W - 1)
        val z0 = iz.coerceIn(0, World.H - 1)
        val z1 = (iz + 1).coerceIn(0, World.H - 1)
        val a = f(x0, z0) * (1 - tx) + f(x1, z0) * tx
        val b = f(x0, z1) * (1 - tx) + f(x1, z1) * tx
        return a * (1 - tz) + b * tz
    }

    private fun level(t: Terrain) = when (t) {
        Terrain.WATER -> -0.72f
        Terrain.GRASS -> 0.06f
        Terrain.FOREST -> 0.14f
        Terrain.HILLS -> 0.6f
        Terrain.MOUNTAIN -> 0.92f // the peaks themselves are part of the scenery
    }

    private fun rough(t: Terrain) = when (t) {
        Terrain.WATER -> 0.06f
        Terrain.GRASS -> 0.07f
        Terrain.FOREST -> 0.1f
        Terrain.HILLS -> 0.24f
        Terrain.MOUNTAIN -> 0.35f
    }

    /** World units beyond the last cells (negative above them). */
    private fun beyond(x: Float, z: Float): Float {
        val dx = max(-x, x - WIDE)
        val dz = max(-z, z - DEEP)
        return if (dx > 0f && dz > 0f) hypot(dx, dz) else max(dx, dz)
    }

    /** World units to the shore, positive on land. */
    private fun shore(x: Float, z: Float): Float {
        val reach = 0.7f + 6.2f * ramp(0.16f, 0.84f, noise(x, z, 9.5f, 41)) * (0.75f + 0.25f * noise(x, z, 4f, 42)) + (noise(x, z, 2.2f, 43) - 0.5f) * 1.1f
        return reach - beyond(x, z)
    }

    /** Middle and half axes of the islands off the coast; they never reach the edge of what is drawn. */
    private val isles: List<FloatArray> = Random(world.seed + 5).let { r ->
        List(16) { k ->
            val across = 0.9f + 0.85f * r.nextFloat()
            val along = across * (1f + 1.1f * r.nextFloat())
            val off = 8.9f + across + r.nextFloat() * (MARGIN - 10.2f - 2f * across).coerceAtLeast(0f)
            val side = k % 4
            val at = 3f + r.nextFloat() * ((if (side < 2) WIDE else DEEP) - 6f)
            when (side) {
                0 -> floatArrayOf(at, -off, along, across)
                1 -> floatArrayOf(at, DEEP + off, along, across)
                2 -> floatArrayOf(-off, at, across, along)
                else -> floatArrayOf(WIDE + off, at, across, along)
            }
        }
    }

    private fun islands(x: Float, z: Float): Float {
        if (beyond(x, z) < 8.4f) return -0.8f
        var most = 0f
        for (s in isles) {
            val dx = (x - s[0]) / s[2]
            val dz = (z - s[1]) / s[3]
            val d = dx * dx + dz * dz
            if (d < 1.4f) most = max(most, ramp(1f, 0.25f, d + (noise(x, z, 1.7f, 47) - 0.5f) * 0.9f))
        }
        return -0.8f + 1.15f * most
    }

    private fun build() {
        for (j in 0 until gh) for (i in 0 until gw) {
            val x = i.toFloat() / RES - MARGIN
            val z = j.toFloat() / RES - MARGIN
            val base = cells(x, z) { cx, cz -> level(world.terrainAt(cx, cz)) }
            val rough = cells(x, z) { cx, cz -> rough(world.terrainAt(cx, cz)) }
            val wave = 2f * (noise(x, z, 3.2f, 3) * 0.66f + noise(x, z, 1.25f, 17) * 0.34f) - 1f
            var h = base + wave * rough
            val s = shore(x, z)
            if (s < 0.9f) {
                // Cliffs in the mountains, beaches everywhere else.
                h = (h + 0.8f) * ease(((s + 2.7f) / 3.6f).coerceIn(0f, 1f)) - 0.8f
                h = max(h, islands(x, z))
            }
            heights[j * gw + i] = h
        }
    }

    /** Height of the ground at a world position, never below the sea. */
    fun heightAt(x: Float, z: Float): Float = max(RealmGround.WATER_Y, floorAt(x, z))

    private fun floorAt(x: Float, z: Float): Float {
        val fi = ((x + MARGIN) * RES).coerceIn(0f, gw - 1.001f)
        val fj = ((z + MARGIN) * RES).coerceIn(0f, gh - 1.001f)
        val i = fi.toInt()
        val j = fj.toInt()
        val tx = fi - i
        val tz = fj - j
        val a = heights[j * gw + i] * (1 - tx) + heights[j * gw + i + 1] * tx
        val b = heights[(j + 1) * gw + i] * (1 - tx) + heights[(j + 1) * gw + i + 1] * tx
        return a * (1 - tz) + b * tz
    }

    fun dry(x: Float, z: Float, by: Float = 0.08f) = floorAt(x, z) > RealmGround.WATER_Y + by

    // ------------------------------------------------------------------ ways

    /** The place of a cell on the map: cities and camps stand in its middle, the land between them is not a chessboard. */
    fun spot(cell: Int): FloatArray {
        val x = cell % World.W
        val y = cell / World.W
        val loose = if (cell in landmarks) 0f else 0.95f
        return floatArrayOf((x + 0.5f) * CELL + (hash(x, y, 71) - 0.5f) * loose, (y + 0.5f) * CELL + (hash(x, y, 73) - 0.5f) * loose)
    }

    /** A place along [route], [progress] cells from its start, on a smooth curve. */
    fun along(route: List<Int>, progress: Float): FloatArray {
        val last = route.lastIndex
        val p = progress.coerceIn(0f, last.toFloat())
        val i = min(p.toInt(), max(last - 1, 0))
        val t = p - i
        val b = spot(route[i])
        val c = spot(route[min(i + 1, last)])
        val a = if (i > 0) spot(route[i - 1]) else floatArrayOf(2 * b[0] - c[0], 2 * b[1] - c[1])
        val d = if (i + 2 <= last) spot(route[i + 2]) else floatArrayOf(2 * c[0] - b[0], 2 * c[1] - b[1])
        return FloatArray(2) { k ->
            0.5f * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t * t * t)
        }
    }

    /** The cheapest way from every cell to one of [sources]: the next cell on it and its cost. */
    private fun flood(sources: Collection<Int>, cost: (Int) -> Int): Pair<IntArray, IntArray> {
        val from = IntArray(World.W * World.H) { -1 }
        val sum = IntArray(from.size) { Int.MAX_VALUE }
        val open = PriorityQueue<Long>()
        for (s in sources) { sum[s] = 0; open += s.toLong() }
        while (open.isNotEmpty()) {
            val top = open.poll() ?: break
            val cell = (top and 0xffffffffL).toInt()
            if ((top shr 32).toInt() > sum[cell]) continue
            val x = cell % World.W
            val y = cell / World.W
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0 || !world.inBounds(x + dx, y + dy)) continue
                val n = world.idx(x + dx, y + dy)
                val step = cost(n)
                if (step < 0) continue
                val total = sum[cell] + if (dx != 0 && dy != 0) step * 14 / 10 else step
                if (total >= sum[n]) continue
                sum[n] = total
                from[n] = cell
                open += (total.toLong() shl 32) or n.toLong()
            }
        }
        return from to sum
    }

    private fun walk(from: IntArray, start: Int): List<Int> = generateSequence(start) { from[it].takeIf { n -> n >= 0 } }.toList()

    private fun near(cell: Int, others: Collection<Int>, by: Int) = others.any { abs(it % World.W - cell % World.W) <= by && abs(it / World.W - cell / World.W) <= by }

    private fun line(cells: List<Int>, width: (Float) -> Float, tail: List<FloatArray> = emptyList()): Line {
        val out = ArrayList<FloatArray>()
        val n = (cells.size - 1) * 7
        for (k in 0..n) {
            val p = along(cells, k / 7f)
            out += floatArrayOf(p[0], p[1], width(k / max(n, 1).toFloat()))
        }
        for (p in tail) out += floatArrayOf(p[0], p[1], width(1f))
        return Line(out)
    }

    private fun findRivers() {
        val ends = ArrayList<Int>()
        for (y in 0 until World.H) for (x in 0 until World.W) {
            if (world.terrainAt(x, y) == Terrain.WATER || ((x == 0 || y == 0 || x == World.W - 1 || y == World.H - 1) && !near(world.idx(x, y), landmarks, 1))) ends += world.idx(x, y)
        }
        val (from, sum) = flood(ends) { cell ->
            val wild = (hash(cell, 5, 81) * 14f).toInt()
            if (near(cell, landmarks, 1)) 900 else when (world.terrain[cell]) {
                Terrain.MOUNTAIN -> 46
                Terrain.HILLS -> 22
                Terrain.FOREST -> 14
                else -> 10
            } + wild
        }
        val springs = (0 until World.W * World.H).filter { world.terrain[it] == Terrain.MOUNTAIN && sum[it] in 60..899 && !near(it, landmarks, 1) }.sortedByDescending { sum[it] }
        val chosen = ArrayList<Int>()
        for (s in springs) if (chosen.size < 5 && !near(s, chosen, 6)) chosen += s
        for (s in chosen) {
            val cells = walk(from, s)
            if (cells.size < 5) continue
            val end = cells.last()
            val tail = ArrayList<FloatArray>()
            if (world.terrain[end] != Terrain.WATER) {
                // Out over the coast into the sea.
                val x = end % World.W
                val y = end / World.W
                val dx = if (x == 0) -1f else if (x == World.W - 1) 1f else 0f
                val dz = if (dx != 0f) 0f else if (y == 0) -1f else 1f
                val at = spot(end)
                var far = 0f
                while (far < 11f) {
                    far += 0.3f
                    val sway = sin(far * 0.9f + s) * 0.5f * min(far, 1.5f)
                    val px = at[0] + dx * far + dz * sway
                    val pz = at[1] + dz * far + dx * sway
                    tail += floatArrayOf(px, pz)
                    if (beyond(px, pz) > 0f && shore(px, pz) < -1.2f) break
                }
            }
            rivers += line(cells, { 0.05f + 0.17f * it }, tail)
        }
    }

    private fun findRoads() {
        if (cities.isEmpty()) return
        val cost = { cell: Int ->
            val t = world.terrain[cell]
            if (!t.passable) -1 else t.cost + (hash(cell, 3, 83) * 4f).toInt()
        }
        val net = linkedSetOf(cities.first())
        val waiting = cities.drop(1).toMutableSet()
        while (waiting.isNotEmpty()) {
            val (from, sum) = flood(net, cost)
            val next = waiting.minBy { sum[it] }
            waiting -= next
            if (sum[next] == Int.MAX_VALUE) continue
            val cells = walk(from, next)
            roads += line(cells, { ROAD })
            net += cells
        }
        // Foot paths to camps and ruins, as far as somebody still goes there.
        val (from, sum) = flood(net, cost)
        for (p in world.pois) {
            if (p.kind == PoiKind.RIVAL_CAPITAL) continue
            val cell = world.idx(p.x, p.y)
            if (sum[cell] !in 1..110) continue
            roads += line(walk(from, cell), { TRAIL })
        }
    }

    private fun stamp(field: FloatArray, line: Line) {
        val reach = FAR + 0.25f
        for (k in 0 until line.points.size - 1) {
            val (ax, az, aw) = line.points[k]
            val (bx, bz, bw) = line.points[k + 1]
            val i0 = ((min(ax, bx) - reach + MARGIN) * TEX).toInt().coerceAtLeast(0)
            val i1 = ((max(ax, bx) + reach + MARGIN) * TEX).toInt().coerceAtMost(tw - 1)
            val j0 = ((min(az, bz) - reach + MARGIN) * TEX).toInt().coerceAtLeast(0)
            val j1 = ((max(az, bz) + reach + MARGIN) * TEX).toInt().coerceAtMost(th - 1)
            val dx = bx - ax
            val dz = bz - az
            val len2 = max(dx * dx + dz * dz, 1e-6f)
            for (j in j0..j1) {
                val z = (j + 0.5f) / TEX - MARGIN
                for (i in i0..i1) {
                    val x = (i + 0.5f) / TEX - MARGIN
                    val t = (((x - ax) * dx + (z - az) * dz) / len2).coerceIn(0f, 1f)
                    val ex = x - ax - dx * t
                    val ez = z - az - dz * t
                    val w = aw + (bw - aw) * t
                    val limit = field[j * tw + i] + w
                    if (limit <= 0f) continue
                    val d2 = ex * ex + ez * ez
                    if (d2 < limit * limit) field[j * tw + i] = kotlin.math.sqrt(d2) - w
                }
            }
        }
    }

    private fun texel(x: Float, z: Float): Int {
        val i = ((x + MARGIN) * TEX).toInt().coerceIn(0, tw - 1)
        val j = ((z + MARGIN) * TEX).toInt().coerceIn(0, th - 1)
        return j * tw + i
    }

    /** World units to the edge of the nearest road (negative on it, flat beyond [FAR]). */
    fun toRoad(x: Float, z: Float): Float = road[texel(x, z)]
    fun toRiver(x: Float, z: Float): Float = river[texel(x, z)]

    private fun findBridges() {
        for (r in roads) {
            var enter = -1
            for (k in r.points.indices) {
                val p = r.points[k]
                val wet = toRiver(p[0], p[1]) < 0.03f
                if (wet && enter < 0) enter = k
                if (!wet && enter >= 0) {
                    val a = r.points[max(enter - 1, 0)]
                    val b = p
                    val x = (a[0] + b[0]) / 2
                    val z = (a[1] + b[1]) / 2
                    if (bridges.none { hypot(it[0] - x, it[1] - z) < 0.8f }) {
                        bridges += floatArrayOf(x, z, kotlin.math.atan2(b[0] - a[0], b[1] - a[1]), hypot(b[0] - a[0], b[1] - a[1]) + 0.2f, p[2])
                    }
                    enter = -1
                }
            }
        }
    }

    init {
        landmarks += cities
        for (p in world.pois) landmarks += world.idx(p.x, p.y)
        build()
        findRivers()
        findRoads()
        for (r in rivers) stamp(river, r)
        for (r in roads) stamp(road, r)
        // The stream lies a little lower than its banks.
        for (j in 0 until gh) for (i in 0 until gw) {
            val d = toRiver(i.toFloat() / RES - MARGIN, j.toFloat() / RES - MARGIN)
            if (d < 0.5f) heights[j * gw + i] -= 0.09f * ramp(0.5f, 0f, d)
        }
        findBridges()
    }

    // ------------------------------------------------------------------ what the map is painted with

    /** Soft shade under something that stands on the ground. */
    fun shade(x: Float, z: Float, r: Float, strength: Float) {
        val i0 = ((x - r + MARGIN) * TEX).toInt().coerceAtLeast(0)
        val i1 = ((x + r + MARGIN) * TEX).toInt().coerceAtMost(tw - 1)
        val j0 = ((z - r + MARGIN) * TEX).toInt().coerceAtLeast(0)
        val j1 = ((z + r + MARGIN) * TEX).toInt().coerceAtMost(th - 1)
        for (j in j0..j1) for (i in i0..i1) {
            val dx = (i + 0.5f) / TEX - MARGIN - x
            val dz = (j + 0.5f) / TEX - MARGIN - z
            val d = (dx * dx + dz * dz) / (r * r)
            if (d >= 1f) continue
            val k = j * tw + i
            light[k] = min(light[k], 1f - strength * (1f - d) * (1f - d))
        }
    }

    /** Road, river, height and shade of every texel. */
    fun paint(): ByteBuffer {
        val pixels = ByteBuffer.allocateDirect(tw * th * 4)
        for (j in 0 until th) for (i in 0 until tw) {
            val k = j * tw + i
            pixels.put(RealmGround.encode(road[k])).put(RealmGround.encode(river[k]))
            pixels.put(RealmGround.encodeHeight(floorAt((i + 0.5f) / TEX - MARGIN, (j + 0.5f) / TEX - MARGIN)))
            pixels.put((light[k] * 255f).toInt().coerceIn(0, 255).toByte())
        }
        pixels.flip()
        return pixels
    }

    fun show(ground: RealmGround, pixels: ByteBuffer) = ground.setLines(pixels, tw, th, -MARGIN, -MARGIN, tw / TEX.toFloat(), th / TEX.toFloat())

    private fun tone(t: Terrain, snow: Float, desert: Float, swamp: Float): Int {
        val (mild, cold, hot, wet) = when (t) {
            Terrain.WATER -> intArrayOf(0xDCC48C, 0xC4CED6, 0xE4C88C, 0x8C8450)
            Terrain.GRASS -> intArrayOf(0x86AE4A, 0xE4ECF2, 0xE2BC76, 0x6E7E42)
            Terrain.FOREST -> intArrayOf(0x5A8C3C, 0xC4D4DC, 0xCFA85E, 0x52683A)
            Terrain.HILLS -> intArrayOf(0xA8A650, 0xC2CCD6, 0xCC9254, 0x7A7C48)
            Terrain.MOUNTAIN -> intArrayOf(0x8E8C72, 0xB4BEC8, 0xB07C50, 0x70705A)
        }
        return MeshBuilder.mix(MeshBuilder.mix(MeshBuilder.mix(mild, wet, swamp), hot, desert), cold, snow)
    }

    private fun color(x: Float, z: Float, h: Float, steep: Float): Int {
        val snow = snow(x, z)
        val desert = desert(x, z)
        val swamp = swamp(x, z)
        // Wavy borders between the regions instead of straight cell edges.
        val wx = x + (noise(x, z, 1.7f, 31) - 0.5f) * 1.5f
        val wz = z + (noise(x, z, 1.7f, 37) - 0.5f) * 1.5f
        val fx = wx / CELL - 0.5f
        val fz = wz / CELL - 0.5f
        val ix = floor(fx).toInt()
        val iz = floor(fz).toInt()
        fun at(cx: Int, cz: Int) = tone(world.terrainAt(cx.coerceIn(0, World.W - 1), cz.coerceIn(0, World.H - 1)), snow, desert, swamp)
        val tx = ease(fx - ix)
        val top = MeshBuilder.mix(at(ix, iz), at(ix + 1, iz), tx)
        val low = MeshBuilder.mix(at(ix, iz + 1), at(ix + 1, iz + 1), tx)
        var c = MeshBuilder.mix(top, low, ease(fz - iz))
        // Dunes, meadows and moss: large patches of a second tone.
        val patch = ramp(0.5f, 0.78f, noise(x, z, 5.2f, 51))
        c = MeshBuilder.mix(c, MeshBuilder.mix(MeshBuilder.mix(0xB8BC5A, 0xF0D294, desert), 0xF8FBFD, snow), patch * 0.45f)
        c = MeshBuilder.mix(c, MeshBuilder.mix(MeshBuilder.mix(0x7E7266, 0xA8683E, desert), 0x8A94A4, snow), (steep * 2.6f).coerceIn(0f, 0.9f))
        val beach = ((RealmGround.WATER_Y + 0.27f - h) / 0.14f).coerceIn(0f, 1f)
        c = MeshBuilder.mix(c, MeshBuilder.mix(MeshBuilder.mix(0xEAD29A, 0x94895A, swamp), 0xD6DCE2, snow), beach)
        return MeshBuilder.shade(c, 0.9f + noise(x, z, 2.6f, 9) * 0.2f)
    }

    /** One smooth surface: normals and colours live on the vertices. */
    fun mesh(): Pair<MeshBuilder, IntArray> {
        val b = MeshBuilder()
        val step = 1f / RES
        fun h(i: Int, j: Int) = heights[j.coerceIn(0, gh - 1) * gw + i.coerceIn(0, gw - 1)]
        for (j in 0 until gh) for (i in 0 until gw) {
            val x = i * step - MARGIN
            val z = j * step - MARGIN
            val y = h(i, j)
            val n = V3(h(i - 1, j) - h(i + 1, j), 2f * step, h(i, j - 1) - h(i, j + 1)).normalized()
            b.vertex(V3(x, y, z), n, color(x, z, y, 0.94f - n.y))
        }
        val index = IntArray((gw - 1) * (gh - 1) * 6)
        var o = 0
        for (j in 0 until gh - 1) for (i in 0 until gw - 1) {
            val p00 = j * gw + i
            val p10 = p00 + 1
            val p01 = p00 + gw
            val p11 = p01 + 1
            // The floor of the open sea can't be seen.
            if (max(max(heights[p00], heights[p10]), max(heights[p01], heights[p11])) < RealmGround.WATER_Y - 0.02f) continue
            // Split along the diagonal that bends less.
            val corners = if (abs(heights[p00] - heights[p11]) < abs(heights[p10] - heights[p01])) intArrayOf(p00, p01, p11, p00, p11, p10) else intArrayOf(p00, p01, p10, p10, p01, p11)
            for (c in corners) index[o++] = c
        }
        return b to index.copyOf(o)
    }

    /** Pushes the borders of the rulers' lands out of round. */
    fun bend(x: Float, z: Float): Float = (noise(x, z, 2.6f, 91) - 0.5f) * 1.5f + (noise(x, z, 1.1f, 92) - 0.5f) * 0.35f

    /** A place out at sea on the way around the land, [s] = 0..1. */
    fun seaLane(s: Float): FloatArray {
        val out = 7.7f
        val w = WIDE + 2 * out
        val d = DEEP + 2 * out
        val r = 7f
        val straightW = w - 2 * r
        val straightD = d - 2 * r
        val arc = r * 1.5708f
        var at = (s - floor(s)) * (2 * straightW + 2 * straightD + 4 * arc)
        val legs = floatArrayOf(straightW, arc, straightD, arc, straightW, arc, straightD, arc)
        var k = 0
        while (k < 7 && at > legs[k]) { at -= legs[k]; k++ }
        fun corner(cx: Float, cz: Float, a0: Float) = (a0 + at / r).let { floatArrayOf(cx + cos(it) * r, cz + sin(it) * r) }
        return when (k) {
            0 -> floatArrayOf(-out + r + at, -out)
            1 -> corner(WIDE + out - r, -out + r, -1.5708f)
            2 -> floatArrayOf(WIDE + out, -out + r + at)
            3 -> corner(WIDE + out - r, DEEP + out - r, 0f)
            4 -> floatArrayOf(WIDE + out - r - at, DEEP + out)
            5 -> corner(-out + r, DEEP + out - r, 1.5708f)
            6 -> floatArrayOf(-out, DEEP + out - r - at)
            else -> corner(-out + r, -out + r, 3.1416f)
        }
    }

    /** How good this place is for a house, a field or a tree: nothing else is there already. */
    fun free(x: Float, z: Float, room: Float): Boolean = toRoad(x, z) > room && toRiver(x, z) > room && dry(x, z)
}
