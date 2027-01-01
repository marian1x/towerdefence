package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.ArmorySlot
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Campaign
import com.marian1x.agesofsiege.core.PlayerProfile
import com.marian1x.agesofsiege.core.RivalMarch
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.Expedition
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.core.MapCity
import com.marian1x.agesofsiege.core.MapMarch
import com.marian1x.agesofsiege.core.MapView
import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.Province
import com.marian1x.agesofsiege.core.Terrain
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.engine.KeepArt
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary
import com.marian1x.agesofsiege.engine.Models
import com.marian1x.agesofsiege.engine.Palette
import com.marian1x.agesofsiege.engine.RealmMist
import com.marian1x.agesofsiege.engine.Renderer3D
import com.marian1x.agesofsiege.engine.V3
import com.marian1x.agesofsiege.engine.model
import com.marian1x.agesofsiege.engine.size
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The zoomed-out 3D realm: smooth painted terrain generated from [World], forests, fog-of-war clouds,
 * landmarks for points of interest, both capitals and marching armies. Lives in [Renderer3D.realmScene].
 */
class RealmView internal constructor(
    private val r3d: Renderer3D,
    private val models: ModelLibrary,
    private val eraVisuals: EraVisuals,
    private val profile: PlayerProfile,
) {
    companion object {
        /** World units per realm cell. */
        const val CELL = 2f
        /** Cells of open sea drawn around the continent. */
        private const val MARGIN = 4
        /** Terrain vertices per cell edge. */
        private const val RES = 4
        const val WATER_Y = -0.2f
        const val MIN_DIST = 9f
        const val MAX_DIST = 80f

        fun cellCenter(i: Int) = i * CELL + CELL / 2
        val widthUnits get() = World.W * CELL
        val heightUnits get() = World.H * CELL

        private fun hash(a: Int, b: Int, salt: Int = 0): Float {
            var h = a * 374761393 + b * 668265263 + salt * 1274126177
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0xffff) / 65535f // 0..1
        }
    }

    private var builtSeed: Long? = null
    private val gx = (World.W + 2 * MARGIN) * RES + 1
    private val gz = (World.H + 2 * MARGIN) * RES + 1
    private val heights = FloatArray(gx * gz)

    private val owned = ArrayList<Pair<Int, Mesh>>() // static entities + meshes, freed on rebuild
    private val mist = lazy { RealmMist(r3d, CELL) }

    private var pathEntity = 0
    private var pathMesh: Mesh? = null
    private var pathKey = ""
    private val pathMi = r3d.litInstance(0xFFFFFF, r3d.glowMaterial)

    private val poiModels = HashMap<Int, Model>()
    private val colonyModels = HashMap<Int, Model>()
    private val colonyRings = HashMap<Int, Int>()
    private val colonySkylines = HashMap<Int, Int>()
    private var landmarkEra: Era? = null
    private var homeSkin: ArmorySkin? = null
    private var homeLevel = 0
    private var homeSkyline = 0
    private val colonyRingMesh by lazy { r3d.upload(MeshBuilder().apply { Models.ringMesh(this) }) }
    private val capitalModels = HashMap<Int, Model>()
    private var homeModel: Model? = null
    private var allyModel: Model? = null

    private class Army(val models: List<Model>) {
        val kits = IntArray(models.size)
        val vehicles = BooleanArray(models.size)
        var era: Era? = null
        var skin: ArmorySkin? = null
        var t = Random.nextFloat() * 2f
    }
    private val armies = HashMap<Int, Army>()

    private val selMi = r3d.litInstance(0xFFFFFF, r3d.ghostMaterial, 0.75f)
    private val selEntity = r3d.createRenderable(r3d.upload(MeshBuilder().apply { Models.ringMesh(this) }), selMi, shadows = false)
    private var selShown = false
    private var time = 0f

    // ------------------------------------------------------------------ terrain sampling

    private fun cellBaseHeight(x: Int, y: Int, world: World): Float {
        if (!world.inBounds(x, y)) {
            val d = max(max(-x, x - (World.W - 1)), max(-y, y - (World.H - 1))).toFloat()
            return -0.55f - 0.25f * d
        }
        return when (world.terrainAt(x, y)) {
            Terrain.WATER -> -0.6f
            Terrain.GRASS -> 0.05f
            Terrain.FOREST -> 0.14f
            Terrain.HILLS -> 0.62f
            Terrain.MOUNTAIN -> 0.95f // the peaks themselves are part of the scenery
        }
    }

    private fun cellRoughness(x: Int, y: Int, world: World): Float {
        if (!world.inBounds(x, y)) return 0.05f
        return when (world.terrainAt(x, y)) {
            Terrain.WATER -> 0.08f
            Terrain.GRASS -> 0.07f
            Terrain.FOREST -> 0.1f
            Terrain.HILLS -> 0.22f
            Terrain.MOUNTAIN -> 0.35f
        }
    }

    private fun ease(t: Float) = t * t * (3f - 2f * t)

    /** Smooth noise 0..1 with features [size] world units wide. */
    private fun noise(wx: Float, wz: Float, size: Float, salt: Int) = blend(wx * CELL / size, wz * CELL / size) { x, y -> hash(x, y, salt) }

    /** Soft blend of a per-cell value at world position (cell centers are the sample points). */
    private inline fun blend(wx: Float, wz: Float, f: (Int, Int) -> Float): Float {
        val fx = wx / CELL - 0.5f
        val fy = wz / CELL - 0.5f
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = ease(fx - x0)
        val ty = ease(fy - y0)
        val a = f(x0, y0) * (1 - tx) + f(x0 + 1, y0) * tx
        val b = f(x0, y0 + 1) * (1 - tx) + f(x0 + 1, y0 + 1) * tx
        return a * (1 - ty) + b * ty
    }

    /** Terrain height at a world position (bilinear over the vertex grid). */
    fun heightAt(wx: Float, wz: Float): Float {
        val fi = (wx / CELL + MARGIN) * RES
        val fj = (wz / CELL + MARGIN) * RES
        val i0 = floor(fi).toInt().coerceIn(0, gx - 2)
        val j0 = floor(fj).toInt().coerceIn(0, gz - 2)
        val tx = (fi - i0).coerceIn(0f, 1f)
        val tz = (fj - j0).coerceIn(0f, 1f)
        val a = heights[j0 * gx + i0] * (1 - tx) + heights[j0 * gx + i0 + 1] * tx
        val b = heights[(j0 + 1) * gx + i0] * (1 - tx) + heights[(j0 + 1) * gx + i0 + 1] * tx
        return max(WATER_Y, a * (1 - tz) + b * tz)
    }

    /** World position -> realm cell, or null outside the map. */
    fun cellAt(wx: Float, wz: Float): Pair<Int, Int>? {
        val x = floor(wx / CELL).toInt()
        val y = floor(wz / CELL).toInt()
        return if (x in 0 until World.W && y in 0 until World.H) x to y else null
    }

    // ------------------------------------------------------------------ building

    /** (Re)builds the static realm when the campaign (world seed) changes. */
    fun ensureBuilt(camp: Campaign) {
        if (builtSeed == camp.world.seed) return
        val world = camp.world
        build(
            world, camp.mp?.takeIf { it.setup.realmFormat != null }?.players?.map { it.home }
                ?: (listOfNotNull(world.home, world.allyHome, world.rivalHome) + camp.lords.drop(1).map { it.homeX to it.homeY }),
        )
    }

    private fun build(world: World, homes: List<Pair<Int, Int>>) {
        clear()
        builtSeed = world.seed
        buildHeights(world)
        addStatic(buildTerrain(world), r3d.litInstance(0xFFFFFF), shadows = false)
        addStatic(buildScenery(world, homes), r3d.litInstance(0xFFFFFF), shadows = true)
        val sea = r3d.waterMaterial.createInstance().apply {
            setParameter("deepColor", 0.05f, 0.22f, 0.40f, 1f)
            setParameter("shallowColor", 0.12f, 0.48f, 0.56f, 1f)
            setParameter("foamColor", 0.80f, 0.92f, 0.94f, 0f)
        }
        addStatic(buildWater(), sea, shadows = false, y = WATER_Y)
    }

    private fun addStatic(b: MeshBuilder, mi: com.google.android.filament.MaterialInstance, shadows: Boolean, y: Float = 0f) {
        val mesh = r3d.upload(b)
        val e = r3d.createRenderable(mesh, mi, shadows)
        r3d.setTransform(e, 0f, y, 0f)
        r3d.realmScene.addEntity(e)
        owned += e to mesh
    }

    private fun clear() {
        for ((e, m) in owned) {
            r3d.destroyEntity(e)
            r3d.destroyMesh(m)
        }
        owned.clear()
        if (pathEntity != 0) { r3d.destroyEntity(pathEntity); pathEntity = 0 }
        pathMesh?.let { r3d.destroyMesh(it) }; pathMesh = null
        pathKey = ""
        for (m in poiModels.values) models.release(m)
        poiModels.clear()
        for (m in colonyModels.values) models.release(m)
        colonyModels.clear()
        for (e in colonyRings.values) r3d.destroyEntity(e)
        colonyRings.clear()
        for (m in capitalModels.values) models.release(m)
        capitalModels.clear()
        homeModel?.let { models.release(it) }; homeModel = null
        allyModel?.let { models.release(it) }; allyModel = null
        clearSkylines()
        for (a in armies.values) releaseArmy(a)
        armies.clear()
        sites.values.forEach(::releaseSite)
        sites.clear()
        for (a in marchers.values) releaseArmy(a)
        marchers.clear()
        marchPlaces.clear()
        ways.clear()
    }

    private fun buildHeights(world: World) {
        for (j in 0 until gz) for (i in 0 until gx) {
            val wx = (i.toFloat() / RES - MARGIN) * CELL
            val wz = (j.toFloat() / RES - MARGIN) * CELL
            val base = blend(wx, wz) { x, y -> cellBaseHeight(x, y, world) }
            val rough = blend(wx, wz) { x, y -> cellRoughness(x, y, world) }
            val broad = noise(wx, wz, 3.2f, 3)
            // Fine ridges only where the land is rough; the plains stay soft.
            val ridge = noise(wx, wz, 1.3f, 17)
            heights[j * gx + i] = base + (2f * (broad * 0.7f + ridge * 0.3f) - 1f) * rough
        }
    }

    private fun terrainColor(world: World, wx: Float, wz: Float, h: Float, ny: Float): Int {
        // Wavy borders between the regions instead of straight cell edges.
        val x = (wx + (noise(wx, wz, 1.7f, 31) - 0.5f) * 1.1f) / CELL - 0.5f
        val y = (wz + (noise(wx, wz, 1.7f, 37) - 0.5f) * 1.1f) / CELL - 0.5f
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        fun palette(cx: Int, cy: Int): Int = when {
            !world.inBounds(cx, cy) -> 0xD9BE82
            else -> when (world.terrainAt(cx, cy)) {
                Terrain.WATER -> 0xD9BE82
                Terrain.GRASS -> 0x6A9648
                Terrain.FOREST -> 0x47803F
                Terrain.HILLS -> 0xA3A052
                Terrain.MOUNTAIN -> 0x8C8A78
            }
        }
        val fx = ease(x - ix)
        val south = MeshBuilder.mix(palette(ix, iy), palette(ix + 1, iy), fx)
        val north = MeshBuilder.mix(palette(ix, iy + 1), palette(ix + 1, iy + 1), fx)
        val blended = MeshBuilder.mix(south, north, ease(y - iy))
        val slope = ((0.9f - ny) * 2.6f).coerceIn(0f, 0.9f)
        val rocky = MeshBuilder.mix(blended, 0x7F7884, slope)
        val sand = ((0.03f - h) / 0.16f).coerceIn(0f, 1f)
        val coast = MeshBuilder.mix(rocky, 0xDCC184, sand)
        // Broad light and dark patches, like brushed paint.
        return MeshBuilder.shade(coast, 0.82f + noise(wx, wz, 2.6f, 9) * 0.26f + noise(wx, wz, 0.9f, 13) * 0.08f)
    }

    /** One smooth surface: normals and colors live on the vertices, so no facets or checkers show. */
    private fun buildTerrain(world: World): MeshBuilder {
        val b = MeshBuilder()
        val step = CELL / RES
        fun h(i: Int, j: Int) = heights[j.coerceIn(0, gz - 1) * gx + i.coerceIn(0, gx - 1)]
        val pos = Array(gx * gz) { k -> V3((k % gx) * step - MARGIN * CELL, heights[k], (k / gx) * step - MARGIN * CELL) }
        val nrm = Array(gx * gz) { k ->
            val i = k % gx
            val j = k / gx
            V3(h(i - 1, j) - h(i + 1, j), 2f * step, h(i, j - 1) - h(i, j + 1)).normalized()
        }
        val col = IntArray(gx * gz) { k -> terrainColor(world, pos[k].x, pos[k].z, pos[k].y, nrm[k].y) }
        fun tri(p: Int, q: Int, r: Int) = b.triN(pos[p], pos[q], pos[r], nrm[p], nrm[q], nrm[r], col[p], col[q], col[r])
        for (j in 0 until gz - 1) for (i in 0 until gx - 1) {
            val p00 = j * gx + i
            val p10 = p00 + 1
            val p01 = p00 + gx
            val p11 = p01 + 1
            // Split along the diagonal that bends less.
            if (kotlin.math.abs(heights[p00] - heights[p11]) < kotlin.math.abs(heights[p10] - heights[p01])) {
                tri(p00, p01, p11)
                tri(p00, p11, p10)
            } else {
                tri(p00, p01, p10)
                tri(p10, p01, p11)
            }
        }
        return b
    }

    private fun buildWater(): MeshBuilder = MeshBuilder().apply {
        val x0 = -MARGIN * CELL - 30f
        val z0 = -MARGIN * CELL - 30f
        val w = (World.W + 2 * MARGIN) * CELL + 60f
        val d = (World.H + 2 * MARGIN) * CELL + 60f
        val n = 32
        for (i in 0 until n) for (k in 0 until n) {
            val ax = x0 + w * i / n; val bx = x0 + w * (i + 1) / n
            val az = z0 + d * k / n; val bz = z0 + d * (k + 1) / n
            quad(V3(ax, 0f, bz), V3(bx, 0f, bz), V3(bx, 0f, az), V3(ax, 0f, az), Palette.WHITE)
        }
    }

    /** Forests, lone trees, bushes and mountain rocks – one merged mesh. */
    private fun buildScenery(world: World, homes: List<Pair<Int, Int>>): MeshBuilder {
        val b = MeshBuilder()
        val rnd = Random(world.seed)
        val blocked = HashSet<Int>()
        for (p in world.pois) blocked += world.idx(p.x, p.y)
        for (h in homes) for (dy in -1..1) for (dx in -1..1) {
            val hx = h.first + dx; val hy = h.second + dy
            if (world.inBounds(hx, hy)) blocked += world.idx(hx, hy)
        }
        for (y in 0 until World.H) for (x in 0 until World.W) {
            if (world.idx(x, y) in blocked) continue
            val t = world.terrainAt(x, y)
            val trees = when (t) {
                Terrain.FOREST -> 5 + rnd.nextInt(3)
                Terrain.GRASS -> if (rnd.nextFloat() < 0.12f) 1 + rnd.nextInt(2) else 0
                Terrain.HILLS -> if (rnd.nextFloat() < 0.3f) 1 else 0
                else -> 0
            }
            repeat(trees) {
                val px = x * CELL + 0.25f + rnd.nextFloat() * (CELL - 0.5f)
                val pz = y * CELL + 0.25f + rnd.nextFloat() * (CELL - 0.5f)
                tree(b, px, heightAt(px, pz) - 0.03f, pz, 0.75f + rnd.nextFloat() * 0.45f, rnd)
            }
            if (t == Terrain.HILLS && rnd.nextFloat() < 0.5f) {
                val px = x * CELL + 0.4f + rnd.nextFloat() * (CELL - 0.8f)
                val pz = y * CELL + 0.4f + rnd.nextFloat() * (CELL - 0.8f)
                b.push { translate(px, heightAt(px, pz), pz); ico(0.16f, 0x5E8A3E, 1, 0.25f, rnd.nextInt(), 0.7f, 0.05f) }
            }
            if (t == Terrain.MOUNTAIN) {
                // A tall peak near the middle of the cell and lower ones leaning on it: ranges grow together.
                val mx = (x + 0.5f) * CELL + (rnd.nextFloat() - 0.5f) * 1.1f
                val mz = (y + 0.5f) * CELL + (rnd.nextFloat() - 0.5f) * 1.1f
                peak(b, mx, heightAt(mx, mz) - 0.25f, mz, 1.1f + rnd.nextFloat() * 0.4f, 1.5f + rnd.nextFloat() * 1.3f, rnd)
                val turn = rnd.nextFloat() * 6.28f
                repeat(2) { k ->
                    val a = turn + k * 2.6f
                    val px = mx + cos(a) * 0.72f
                    val pz = mz + sin(a) * 0.72f
                    peak(b, px, heightAt(px, pz) - 0.2f, pz, 0.5f + rnd.nextFloat() * 0.18f, 0.75f + rnd.nextFloat() * 0.55f, rnd)
                }
            }
            if (t == Terrain.MOUNTAIN || (t == Terrain.HILLS && rnd.nextFloat() < 0.25f)) {
                repeat(1 + rnd.nextInt(2)) {
                    val px = x * CELL + 0.3f + rnd.nextFloat() * (CELL - 0.6f)
                    val pz = y * CELL + 0.3f + rnd.nextFloat() * (CELL - 0.6f)
                    val r = 0.14f + rnd.nextFloat() * 0.18f
                    b.push { translate(px, heightAt(px, pz), pz); ico(r, 0x8A8490, 1, 0.3f, rnd.nextInt(), 0.75f, r * 0.3f) }
                }
            }
        }
        return b
    }

    /** A craggy peak: ridges and gullies run down from the top, snow lies on the high ridges and melts away unevenly. */
    private fun peak(b: MeshBuilder, x: Float, y: Float, z: Float, r: Float, h: Float, rnd: Random) {
        val n = 12
        val turn = rnd.nextFloat() * 6.28f
        val rings = floatArrayOf(1f, 0.66f, 0.4f, 0.17f)
        val ys = floatArrayOf(0f, 0.3f, 0.6f, 0.86f)
        val leanX = (rnd.nextFloat() - 0.5f) * 0.3f * r
        val leanZ = (rnd.nextFloat() - 0.5f) * 0.3f * r
        val side = FloatArray(n) { (if (it % 2 == 0) 1.14f else 0.82f) + (rnd.nextFloat() - 0.5f) * 0.16f }
        val melt = FloatArray(n) { rnd.nextFloat() * 0.3f }
        val snowy = h > 1.3f
        val p = Array(rings.size) { k ->
            Array(n) { i ->
                val a = turn + (i + (rnd.nextFloat() - 0.5f) * 0.35f) * MeshBuilder.TAU / n
                val q = r * rings[k] * (1f + (side[i] - 1f) * (if (k == 3) 0.6f else 1f))
                val px = x + cos(a) * q + leanX * ys[k]
                val pz = z + sin(a) * q + leanZ * ys[k]
                val py = y + h * (ys[k] + (rnd.nextFloat() - 0.5f) * 0.07f)
                // The foot follows the land down to the shore instead of floating over it.
                V3(px, if (k == 0) min(py, heightAt(px, pz) - 0.06f) else py, pz)
            }
        }
        val top = V3(x + leanX, y + h, z + leanZ)
        fun tone(k: Int, i: Int): Int {
            val ridge = i % 2 == 0
            val rock = MeshBuilder.mix(if (ridge) 0x8A7C6E else 0x645A58, 0x9C9490, ys[k] * 0.5f)
            return when {
                k == 0 -> MeshBuilder.mix(rock, 0x7E8458, 0.55f)
                snowy && ys[k] + (if (ridge) 0.1f else -0.06f) > 0.5f + melt[i] -> if (ridge) 0xF4F8FC else 0xD2DEEE
                else -> rock
            }
        }
        val peakTone = if (snowy) 0xFAFCFF else 0xB0ACB0
        fun face(a: V3, c: V3, d: V3, ca: Int, cc: Int, cd: Int) {
            val f = (c - a).cross(d - a).normalized()
            // Leaned towards the sky, so no flank turns black whichever way it faces.
            val g = ((if (f.y < 0f) f * -1f else f) + V3(0f, 0.55f, 0f)).normalized()
            fun soft(v: V3) = (g * 1.6f + V3(v.x - x, h * 0.25f, v.z - z).normalized()).normalized()
            b.triN(a, c, d, soft(a), soft(c), soft(d), ca, cc, cd)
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
    }

    private fun tree(b: MeshBuilder, x: Float, y: Float, z: Float, s: Float, rnd: Random) {
        b.push {
            translate(x, y, z)
            rotateY(rnd.nextFloat() * 6.28f)
            cone(6, 0.085f * s, 0f, 0.36f * s, 0x6B4A2E)
            if (rnd.nextFloat() < 0.6f) {
                val dark = if (rnd.nextBoolean()) 0x1F5240 else 0x28603E
                val lean = (rnd.nextFloat() - 0.5f) * 0.06f * s
                skirt(this, 0.37f * s, 0.14f * s, 0.62f * s, dark, 0x468A4E, 0f, rnd)
                skirt(this, 0.3f * s, 0.36f * s, 0.84f * s, dark, 0x529A54, lean * 0.4f, rnd)
                skirt(this, 0.22f * s, 0.59f * s, 1.04f * s, dark, 0x62A858, lean * 0.7f, rnd)
                skirt(this, 0.14f * s, 0.82f * s, 1.24f * s, dark, 0x78B862, lean, rnd)
            } else {
                val light = if (rnd.nextBoolean()) 0x86B83E else 0x6CA83A
                val turn = rnd.nextFloat() * 6.28f
                crown(this, 0f, 0.74f * s, 0f, 0.27f * s, 0x2A6230, light, rnd)
                for (k in 0..2) {
                    val a = turn + k * 2.09f
                    crown(this, cos(a) * 0.19f * s, (0.48f + k * 0.05f) * s, sin(a) * 0.19f * s, 0.21f * s, 0x245A2C, light, rnd)
                }
            }
        }
    }

    /** One tier of a pine: drooping branches with ragged tips, dark between them and light at the ends. */
    private fun skirt(b: MeshBuilder, r: Float, y0: Float, y1: Float, low: Int, high: Int, lean: Float, rnd: Random) {
        val n = 7
        val turn = rnd.nextFloat() * 6.28f
        val top = V3(lean, y1, 0f)
        val shade = MeshBuilder.mix(low, high, 0.45f)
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
            b.triN(top, left, tip, out, nl, out, shade, low, high)
            b.triN(top, tip, right, out, out, nr, shade, high, low)
        }
    }

    private val ball = MeshBuilder.icosphere(1)

    /** A leafy crown: a ball with an uneven, tufted surface, lit from above. */
    private fun crown(b: MeshBuilder, x: Float, y: Float, z: Float, r: Float, low: Int, high: Int, rnd: Random) {
        val (verts, faces) = ball
        val c = V3(x, y, z)
        val bump = FloatArray(verts.size) { r * (0.84f + rnd.nextFloat() * 0.34f) }
        val fleck = FloatArray(verts.size) { rnd.nextFloat() * 0.3f - 0.15f }
        fun tone(i: Int) = MeshBuilder.mix(low, high, (verts[i].y * 0.5f + 0.5f + fleck[i]).coerceIn(0f, 1f))
        for (f in faces) {
            val (i, j, k) = f
            val p = verts[i] * bump[i]
            val q = verts[j] * bump[j]
            val s = verts[k] * bump[k]
            // Half way between round and faceted: tufts catch the light without looking like a gem.
            val flat = (q - p).cross(s - p).normalized()
            val face = if (flat.dot(verts[i]) < 0f) flat * -1f else flat
            fun n(v: V3) = (v + face * 0.7f).normalized()
            b.triN(c + p, c + q, c + s, n(verts[i]), n(verts[j]), n(verts[k]), tone(i), tone(j), tone(k))
        }
    }

    // ------------------------------------------------------------------ per frame

    fun update(camp: Campaign, dt: Float, selected: Pair<Int, Int>?) {
        ensureBuilt(camp)
        time += dt
        val world = camp.world
        mist.value.update(world, dt)
        updateLandmarks(camp)
        updateArmies(camp, dt)
        updatePaths(camp)
        showSelection(selected, world)
    }

    private fun showSelection(sel: Pair<Int, Int>?, world: World) {
        if (sel != null) {
            val cx = cellCenter(sel.first)
            val cz = cellCenter(sel.second)
            val pulse = 1f + 0.06f * sin(time * 5f)
            val height = if (world.isExplored(sel.first, sel.second)) heightAt(cx, cz) else RealmMist.HEIGHT
            r3d.setTransform(selEntity, cx, height + 0.08f, cz, scale = CELL * 0.62f * pulse)
        }
        val show = sel != null
        if (show && !selShown) r3d.realmScene.addEntity(selEntity)
        if (!show && selShown) r3d.realmScene.remove(selEntity)
        selShown = show
    }

    // ------------------------------------------------------------------ the map of an online world

    /** A city, a camp or a ruin that stands on the map. */
    private class Site(val look: String, val model: Model, val skyline: Int)
    private val sites = HashMap<String, Site>()
    private val marchers = HashMap<String, Army>()
    private val marchPlaces = HashMap<String, FloatArray>()
    private val ways = HashMap<Pair<Int, Int>, List<Int>>()

    private fun releaseSite(site: Site) {
        models.release(site.model)
        if (site.skyline != 0) r3d.destroyEntity(site.skyline)
    }

    /** One province of an online world as the server told it in [map], at server time [now]. */
    fun updateOnline(land: Province, map: MapView, now: Long, dt: Float, selected: Pair<Int, Int>?) {
        val world = land.world
        if (builtSeed != world.seed) build(world, (land.plots + land.lair).map { it % World.W to it / World.W })
        time += dt
        mist.value.update(world, dt)
        val alive = HashSet<String>()
        for (c in map.cities) {
            val cell = land.plots.getOrNull(c.plot) ?: continue
            alive += c.ref
            site(c.ref, "${c.keep}-${c.era}-${c.skin}-${c.me}-$cell", cell) { city(c) }
        }
        for (w in map.wilds) {
            if (w.backMs > now) continue
            alive += w.ref
            site(w.ref, "${w.kind}", w.cell) { Triple(models.acquire(landmarkModel(w.kind).first, 4, r3d.realmScene), 0, landmarkModel(w.kind).second) }
        }
        map.boss?.takeIf { it.backMs <= now }?.let { b ->
            alive += b.ref
            site(b.ref, "${b.kind}", b.cell) { Triple(models.acquire(b.kind.model, 1, r3d.realmScene), 0, b.kind.size * 1.15f) }
            val fights = b.guests.any { it.fighting }
            sites[b.ref]?.model?.animate(if (fights && b.kind != BossKind.DRAGON) "attack-melee-right" else "idle", time * (if (fights) 0.8f else 0.6f))
        }
        sites.entries.removeAll { (ref, site) -> (ref !in alive).also { if (it) releaseSite(site) } }
        updateMarches(land, map, now, dt)
        showSelection(selected, world)
    }

    private fun city(c: MapCity): Triple<Model, Int, Float> {
        val model = models.acquire("keep", 4, r3d.realmScene, foe = !c.me && c.skin == null, paint = c.skin?.let { KeepSkin.of(it) }?.let(KeepArt::paint))
        eraVisuals.tint(model, c.era)
        return Triple(model, eraVisuals.skyline(c.era, r3d.realmScene), (if (c.me) 0.95f else 0.85f) + 0.045f * (c.keep - 1).coerceAtMost(12))
    }

    private inline fun site(ref: String, look: String, cell: Int, make: () -> Triple<Model, Int, Float>) {
        val old = sites[ref]
        if (old?.look == look) return
        if (old != null) releaseSite(old)
        val (model, skyline, scale) = make()
        val x = cellCenter(cell % World.W)
        val z = cellCenter(cell / World.W)
        val yaw = if (skyline != 0 || model.name == "keep") 0f else if (model.name.startsWith("beast")) 0.5f else hash(cell, 7) * 6.28f
        r3d.setTransform(model.root, x, heightAt(x, z), z, yaw = yaw, scale = scale)
        if (skyline != 0) r3d.setTransform(skyline, x, heightAt(x, z), z, yaw = yaw, scale = scale)
        sites[ref] = Site(look, model, skyline)
    }

    /** Cells an army walks in this province, in the order it walks them now. */
    private fun way(land: Province, m: MapMarch): List<Int> =
        ways.getOrPut(if (m.returning) m.to to m.from else m.from to m.to) { land.way(m.from, m.to).let { if (m.returning) it.reversed() else it } }

    private fun updateMarches(land: Province, map: MapView, now: Long, dt: Float) {
        marchPlaces.clear()
        val dots = ArrayList<Triple<List<Int>, Float, Int>>()
        var gathered = 0
        for (m in map.marches) {
            val place = m.place(now) ?: continue
            val route = way(land, m)
            val last = route.lastIndex.toFloat()
            // Before the walls an army stands at the foot of the hill, not inside the Keep.
            val waits = !m.returning && now >= m.arriveMs
            val progress = ((if (m.returning) 1f - place else place) * last).coerceAtMost(if (m.b >= 1f && !m.returning) (last - 0.55f).coerceAtLeast(0f) else last)
                // Allies who meet before a lair stand in a row, out of the reach of the beast.
                .let { if (waits && m.to == map.boss?.cell && map.boss?.backMs == 0L) it.coerceAtMost((last - 0.95f - 0.55f * gathered++).coerceAtLeast(0f)) else it }
            val army = marchers.getOrPut(m.id) {
                Army(m.kinds.map(eraVisuals::troopModel).ifEmpty { listOf("swordsman") }.map { models.acquire(it, 4, r3d.realmScene, foe = !m.me) })
            }
            equipArmy(army, m.era, null)
            positionArmy(army, route, progress, dt, hidden = false, pose = if (m.besieging) "attack-melee-right" else if (waits) "idle" else null, size = 1.25f)
            val p = pathPoint(route, progress)
            marchPlaces[m.id] = floatArrayOf(p[0], heightAt(p[0], p[1]) + 1.25f, p[1])
            val color = when {
                m.hostile -> 0xFF6A55
                m.returning && m.me -> 0x7CFC9A
                m.me -> 0xFFC94D
                else -> 0xC9D2E4
            }
            if (!waits) dots += Triple(route, progress, color)
        }
        marchers.entries.removeAll { (id, army) -> (id !in marchPlaces).also { if (it) releaseArmy(army) } }
        val key = "online|" + dots.joinToString("|") { "${it.first.first()}-${it.first.last()}-${(it.second * 2).toInt()}-${it.third}" }
        if (key == pathKey) return
        pathKey = key
        val b = MeshBuilder()
        for ((route, from, color) in dots) {
            var p = from + 0.3f
            while (p < route.lastIndex) {
                val pt = pathPoint(route, p)
                b.push { translate(pt[0], heightAt(pt[0], pt[1]) + 0.06f, pt[1]); disc(0.11f, 0f, 8, color) }
                p += 0.28f
            }
        }
        showPaths(b)
    }

    /** Where an army is on the map right now (for labels), or null if it isn't here. */
    fun marchAnchor(id: String): FloatArray? = marchPlaces[id]

    internal fun destroy() {
        if (mist.isInitialized()) mist.value.destroy()
    }

    private fun landmarkModel(kind: PoiKind) = when (kind) {
        PoiKind.CACHE -> "realm_cache" to 2.4f
        PoiKind.CAMP -> "realm_camp" to 2.6f
        PoiKind.RUINS -> "realm_ruins" to 2.2f
        PoiKind.RIVAL_CAPITAL -> "realm_rival_castle" to 1.05f
    }

    private fun updateLandmarks(camp: Campaign) {
        val world = camp.world
        val era = camp.evolution.era
        val skin = profile.skin(ArmorySlot.KEEP)
        val level = camp.evolution.keepLevel
        val existing = homeModel
        val home = existing ?: models.acquire("keep", 1, r3d.realmScene).also { homeModel = it }
        if (existing == null || landmarkEra != era || homeSkin != skin || homeLevel != level) {
            val x = cellCenter(world.home.first)
            val z = cellCenter(world.home.second)
            val scale = 1.05f + 0.07f * (level - 1)
            eraVisuals.tint(home, era, skin)
            r3d.setTransform(home.root, x, heightAt(x, z), z, scale = scale)
            homeSkin = skin
            homeLevel = level
            if (landmarkEra != era || existing == null) {
                clearSkylines()
                landmarkEra = era
                homeSkyline = eraVisuals.skyline(era, r3d.realmScene)
                for (model in colonyModels.values) eraVisuals.tint(model, era)
            }
            if (homeSkyline != 0) r3d.setTransform(homeSkyline, x, heightAt(x, z), z, scale = scale)
        }
        val ally = world.allyHome
        if (ally != null && allyModel == null) {
            allyModel = models.acquire("keep", 1, r3d.realmScene).also {
                val cx = cellCenter(ally.first)
                val cz = cellCenter(ally.second)
                r3d.setTransform(it.root, cx, heightAt(cx, cz), cz, yaw = 0.4f, scale = 0.95f)
            }
        }
        val view = camp.mp
        if (view != null && view.setup.realmFormat != null) {
            for (p in view.players) {
                if (p.slot == view.mySlot || p.slot in capitalModels) continue
                val enemy = view.isOpponent(p.slot)
                capitalModels[p.slot] = models.acquire(if (enemy) "realm_rival_castle" else "keep", if (enemy) 4 else 1, r3d.realmScene).also {
                    val cx = cellCenter(p.homeX)
                    val cz = cellCenter(p.homeY)
                    r3d.setTransform(it.root, cx, heightAt(cx, cz), cz, scale = 1.05f)
                }
            }
        }
        for (p in world.pois) {
            val holder = camp.lordOf(p.id)
            val enemy = holder != null
            val lord = camp.lordAt(p.id)
            val visible = (world.isExplored(p.x, p.y) || (p.kind == PoiKind.RIVAL_CAPITAL && lord?.contact == true)) &&
                (enemy || !(p.cleared && (p.kind == PoiKind.CACHE || p.kind == PoiKind.CAMP)))
            val name = if (enemy) "realm_rival_castle" else landmarkModel(p.kind).first
            val previous = poiModels[p.id]
            if (previous != null && (!visible || previous.name != name)) {
                models.release(previous)
                poiModels.remove(p.id)
            }
            if (!visible) continue
            val created = p.id !in poiModels
            val model = poiModels.getOrPut(p.id) { models.acquire(name, 4, r3d.realmScene) }
            val hostileCapital = p.kind == PoiKind.RIVAL_CAPITAL && view == null
            if (created || enemy || hostileCapital) {
                val cx = cellCenter(p.x)
                val cz = cellCenter(p.y)
                val yaw = if (p.kind == PoiKind.RIVAL_CAPITAL) Math.PI.toFloat() * 0.5f else hash(p.id, 7) * 6.28f
                val scale = when {
                    holder != null -> 0.65f + 0.11f * (holder.frontier.bases[p.id] ?: 0)
                    hostileCapital -> 1.05f + 0.10f * (lord?.era?.index ?: 0)
                    else -> landmarkModel(p.kind).second
                }
                r3d.setTransform(model.root, cx, heightAt(cx, cz), cz, yaw = yaw, scale = scale)
            }
        }
        // Render player-founded Satellite Cities / Colonies with focus-colored base rings.
        val aliveCols = HashSet<Int>()
        for (col in camp.evolution.colonies) {
            aliveCols += col.id
            val cx = cellCenter(col.x)
            val cz = cellCenter(col.y)
            val y = heightAt(cx, cz)
            val scale = 0.62f + 0.06f * col.level
            val m = colonyModels.getOrPut(col.id) {
                models.acquire("keep", 6, r3d.realmScene).also { eraVisuals.tint(it, era) }
            }
            val yaw = hash(col.id, 13) * 6.28f
            r3d.setTransform(m.root, cx, y, cz, yaw = yaw, scale = scale)
            if (era != Era.MEDIEVAL) {
                val skyline = colonySkylines.getOrPut(col.id) { eraVisuals.skyline(era, r3d.realmScene) }
                r3d.setTransform(skyline, cx, y, cz, yaw = yaw, scale = scale)
            }
            val ring = colonyRings.getOrPut(col.id) {
                val mi = r3d.litInstance(col.focus.accentRgb, r3d.glowMaterial)
                r3d.createRenderable(colonyRingMesh, mi, shadows = false).also { r3d.realmScene.addEntity(it) }
            }
            r3d.setTransform(ring, cx, y + 0.06f, cz, scale = 0.72f + 0.04f * col.level)
        }
        val cIt = colonyModels.entries.iterator()
        while (cIt.hasNext()) {
            val (id, m) = cIt.next()
            if (id !in aliveCols) {
                models.release(m)
                cIt.remove()
                colonyRings.remove(id)?.let { r3d.destroyEntity(it) }
                colonySkylines.remove(id)?.let { r3d.destroyEntity(it) }
            }
        }
    }

    /** Point along an expedition's path in world units. */
    private fun pathPoint(e: Expedition, progress: Float): FloatArray = pathPoint(e.path, progress)

    private fun pathPoint(route: List<Int>, progress: Float): FloatArray {
        val i0 = progress.toInt().coerceIn(0, route.lastIndex)
        val i1 = (i0 + 1).coerceAtMost(route.lastIndex)
        val f = (progress - i0).coerceIn(0f, 1f)
        val a = route[i0]
        val b = route[i1]
        val x = cellCenter(a % World.W) * (1 - f) + cellCenter(b % World.W) * f
        val z = cellCenter(a / World.W) * (1 - f) + cellCenter(b / World.W) * f
        return floatArrayOf(x, z)
    }

    private fun clearSkylines() {
        if (homeSkyline != 0) r3d.destroyEntity(homeSkyline)
        homeSkyline = 0
        colonySkylines.values.forEach(r3d::destroyEntity)
        colonySkylines.clear()
        landmarkEra = null
    }

    private fun releaseArmy(army: Army) {
        for (kit in army.kits) if (kit != 0) r3d.destroyEntity(kit)
        army.models.forEach(models::release)
    }

    private fun updateArmies(camp: Campaign, dt: Float) {
        val alive = HashSet<Int>()
        for (e in camp.expeditions) {
            alive += e.id
            val enemy = camp.mp?.isOpponent(e.owner) == true
            val era = if (enemy) Era.MEDIEVAL else camp.evolution.era
            val army = armies.getOrPut(e.id) {
                val defs = e.troops.take(3).map { if (enemy) "rival" else eraVisuals.troopModel(it.defId) }
                    .ifEmpty { listOf(if (enemy) "rival" else "swordsman") }
                Army(defs.map { models.acquire(it, 4, r3d.realmScene) })
            }
            val skin = if (enemy) null else profile.skin(ArmorySlot.TROOPS)
            equipArmy(army, era, skin)
            val hereCell = e.path[e.progress.toInt().coerceIn(0, e.path.lastIndex)]
            val hidden = enemy && !camp.world.isExplored(hereCell % World.W, hereCell / World.W)
            positionArmy(army, e.path, e.progress, dt, hidden)
        }
        if (camp.mp == null) {
            camp.lords.forEachIndexed { i, lord ->
                updateRivalMarch(camp, lord.era, lord.frontier.expedition, -1 - 2 * i, 1, dt, alive)
                updateRivalMarch(camp, lord.era, lord.frontier.raid, -2 - 2 * i, 3, dt, alive)
            }
        }
        val it = armies.entries.iterator()
        while (it.hasNext()) {
            val (id, a) = it.next()
            if (id !in alive) {
                releaseArmy(a)
                it.remove()
            }
        }
    }

    private fun equipArmy(army: Army, era: Era, skin: ArmorySkin?) {
        if (army.era == era && army.skin == skin) return
        army.models.forEachIndexed { index, model ->
            if (army.kits[index] != 0) r3d.destroyEntity(army.kits[index])
            army.kits[index] = eraVisuals.equip(model, era, r3d.realmScene, skin)
            army.vehicles[index] = eraVisuals.isVehicle(model, era)
        }
        army.era = era
        army.skin = skin
    }

    private fun updateRivalMarch(camp: Campaign, era: Era, march: RivalMarch?, id: Int, soldiers: Int, dt: Float, alive: MutableSet<Int>) {
        if (march == null || !camp.world.isExplored(march.cell % World.W, march.cell / World.W)) return
        alive += id
        val army = armies.getOrPut(id) {
            Army(List(soldiers) { models.acquire("rival", 4, r3d.realmScene) })
        }
        equipArmy(army, era, null)
        positionArmy(army, march.route, march.progress, dt, false)
    }

    private fun positionArmy(army: Army, route: List<Int>, progress: Float, dt: Float, hidden: Boolean, pose: String? = null, size: Float = 0.85f) {
        army.t += dt
        val here = pathPoint(route, progress)
        val ahead = pathPoint(route, min(route.lastIndex.toFloat(), progress + 0.3f))
        var dx = ahead[0] - here[0]
        var dz = ahead[1] - here[1]
        val len = sqrt(dx * dx + dz * dz)
        val moving = len > 1e-3f
        if (moving) { dx /= len; dz /= len } else { dx = 0f; dz = 1f }
        val yaw = atan2(dx, dz)
        army.models.forEachIndexed { k, m ->
            val kit = army.kits[k]
            if (hidden) {
                r3d.setTransform(m.root, here[0], -20f, here[1], scale = 0f)
                if (kit != 0) r3d.setTransform(kit, here[0], -20f, here[1], scale = 0f)
                return@forEachIndexed
            }
            // Small column: leader in front, two followers behind and to the sides.
            val back = if (k == 0) 0f else 0.53f * size
            val side = when (k) { 1 -> -0.35f; 2 -> 0.35f; else -> 0f } * size
            val x = here[0] - dx * back + dz * side
            val z = here[1] - dz * back - dx * side
            val height = heightAt(x, z)
            if (kit != 0) r3d.setTransform(kit, x, height, z, yaw = yaw, scale = size)
            if (army.vehicles[k]) {
                r3d.setTransform(m.root, x, -20f, z, scale = 0f)
            } else {
                r3d.setTransform(m.root, x, height, z, yaw = yaw, scale = size)
                m.animate(pose ?: if (moving) "walk" else "idle", army.t + k * 0.21f)
            }
        }
    }

    /** Dotted route from each army to its destination. */
    private fun updatePaths(camp: Campaign) {
        val key = camp.expeditions.joinToString("|") { "${it.id}:${it.returning}:${(it.progress * 2).toInt()}" }
        if (key == pathKey) return
        pathKey = key
        val b = MeshBuilder()
        val view = camp.mp
        for (e in camp.expeditions) {
            val mine = view == null || e.owner == view.mySlot
            val color = when {
                !mine && view?.mode == com.marian1x.agesofsiege.core.MatchMode.VERSUS -> continue
                !mine -> 0x7FB8FF
                e.returning -> 0x7CFC9A
                else -> 0xFFC94D
            }
            var p = e.progress
            val end = e.path.size - 1f
            while (p < end) {
                val pt = pathPoint(e, p)
                b.push { translate(pt[0], heightAt(pt[0], pt[1]) + 0.06f, pt[1]); disc(0.11f, 0f, 8, color) }
                p += 0.28f
            }
            val last = pathPoint(e, end)
            b.push { translate(last[0], heightAt(last[0], last[1]) + 0.07f, last[1]); ring(0.55f, 0.68f, 0f, 24, color) }
        }
        showPaths(b)
    }

    private fun showPaths(b: MeshBuilder) {
        if (pathEntity != 0) r3d.destroyEntity(pathEntity)
        pathMesh?.let { r3d.destroyMesh(it) }
        pathEntity = 0
        pathMesh = null
        if (b.vertexCount == 0) return
        val mesh = r3d.upload(b)
        pathMesh = mesh
        pathEntity = r3d.createRenderable(mesh, pathMi, shadows = false)
        r3d.setTransform(pathEntity, 0f, 0f, 0f)
        r3d.realmScene.addEntity(pathEntity)
    }

    /** World position (x, y, z) of a cell's landmark, for screen labels. */
    fun labelAnchor(x: Int, y: Int, lift: Float): FloatArray {
        val cx = cellCenter(x)
        val cz = cellCenter(y)
        return floatArrayOf(cx, heightAt(cx, cz) + lift, cz)
    }

    fun rivalMarchAnchor(march: RivalMarch): FloatArray {
        val p = pathPoint(march.route, march.progress)
        return floatArrayOf(p[0], heightAt(p[0], p[1]) + 1.2f, p[1])
    }

    /** Current world position of an army (for labels). */
    fun armyAnchor(e: Expedition): FloatArray {
        val p = pathPoint(e, e.progress)
        return floatArrayOf(p[0], heightAt(p[0], p[1]) + 1.2f, p[1])
    }
}
