package com.marian1x.agesofsiege.engine

import android.content.Context
import android.graphics.BitmapFactory
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Tile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The hand-painted battlefield floor: one opaque shader over a painted detail texture (tools/art/ground_texture.py).
 * Roads and ponds are distance fields, so roads curve through corners with an even width, sink a little below the
 * meadow (an earth bank on the far side, blades hanging over the near side) and ponds get rounded shores.
 * Soft shade under trees and rocks is baked into the same mask. The floor reaches far past the field, so the
 * battle sits on a mainland, not an island.
 */
internal class PaintedGround(private val r3d: Renderer3D, context: Context) {
    class Palette(
        val grassDark: Int, val grassLight: Int, val dry: Int, val dryAmount: Float,
        val forest: Int, val road: Int, val roadLight: Int, val bank: Int, val bankDark: Int,
        val glow: Int = 0, val glowAmount: Float = 0f, val clouds: Float = 0.5f,
        /** Ponds: deep center, shallow ring and foam at the shore. */
        val waterDeep: Int = 0x2F86B4, val waterShallow: Int = 0x6CC6D2, val foam: Int = 0xEAF6F2,
        /** Emissive strength of the ponds (lava in the Ashen Marches). */
        val waterGlow: Float = 0f,
        /** Ripple speed (0 = frozen solid). */
        val waterFlow: Float = 1f,
        /** Contrast of the painted grass strokes (snow and ash are calmer). */
        val strokes: Float = 1f,
        /** 1 = paved like a city, with asphalt streets, instead of grass and earth. */
        val tech: Float = 0f,
    )

    /** Soft shade painted on the floor under a tree or rock. */
    class Shade(val x: Float, val z: Float, val r: Float, val strength: Float)

    companion object {
        /** Mask texels per tile. */
        const val RES = 8
        /** Tiles of mask around the field (roads keep going out to here, then the edge texel repeats). */
        const val MARGIN = 10
        const val EXTENT = 70f
        /** Half the width of a road, in tiles. */
        const val ROAD_HALF = 0.56f
        /** Distances are only exact this close to an edge; further out they stay flat (no seams for fwidth to catch). */
        private const val FAR = 1.6f

        fun palette(theme: LevelTheme): Palette = when (theme) {
            LevelTheme.MEADOW -> Palette(
                0x6E9648, 0x96B864, 0xB4AE66, 0.26f, 0x56803E,
                0xC8955E, 0xDEB07A, 0x8E5A33, 0x4C2D17,
                waterDeep = 0x4A84A0, waterShallow = 0x86B8BC, foam = 0xD6E6E2,
            )
            LevelTheme.AUTUMN -> Palette(
                0xA5823C, 0xD2A95C, 0xCC7C44, 0.42f, 0x86683A,
                0xCB9A66, 0xE4BB88, 0x8E5830, 0x4C2C18,
                waterDeep = 0x2F7694, waterShallow = 0x66AEB8,
            )
            LevelTheme.FROST -> Palette(
                0x9FBFE6, 0xF1F3F2, 0x8FB4DE, 0.4f, 0xB4CCE8,
                0xA59C96, 0xC2BAB2, 0x7F8DA2, 0x4A586E, clouds = 0.3f,
                waterDeep = 0x3F86D0, waterShallow = 0x8CC8F4, foam = 0xF4FAFF, waterFlow = 0f, strokes = 0.4f,
            )
            LevelTheme.NIGHT -> Palette(
                0x2F6050, 0x4C8A6A, 0x5E7A62, 0.3f, 0x254C42,
                0x8A7E92, 0xA89CB0, 0x4E4258, 0x28202F, clouds = 0f,
                waterDeep = 0x1E4870, waterShallow = 0x3C7898, foam = 0xA8C4E0,
            )
            LevelTheme.MARSH -> Palette(
                0x5E7A38, 0x8EA24C, 0x7A6438, 0.5f, 0x465C2C,
                0xA08860, 0xBCA47A, 0x64492A, 0x342413,
                waterDeep = 0x3E5E3C, waterShallow = 0x74945A, foam = 0xC8D2A6,
            )
            LevelTheme.EMBER -> Palette(
                0x544C5E, 0x7A7086, 0x453C4C, 0.5f, 0x443C4C,
                0xA88874, 0xC6A48A, 0x5E2E22, 0x2A1418, glow = 0xFF6A1E, glowAmount = 0.9f, clouds = 0.3f,
                waterDeep = 0xE84408, waterShallow = 0xFF9420, foam = 0xFFD070, waterGlow = 1f, waterFlow = 0.35f,
                strokes = 0.6f,
            )
        }

        /** The Evolution base: the land changes with the era. */
        fun palette(era: Era): Palette = when (era) {
            Era.MEDIEVAL -> palette(LevelTheme.MEADOW)
            Era.GUNPOWDER -> Palette(
                0x7C9044, 0xAAB45C, 0xC4A85C, 0.4f, 0x64783A,
                0xC29262, 0xDAB082, 0x8A5832, 0x4A2C17,
            )
            Era.INDUSTRIAL -> Palette(
                0x66764E, 0x8E9A6C, 0x8C826C, 0.5f, 0x505E40,
                0x8E8880, 0xAAA49A, 0x5E5650, 0x322E2C,
            )
            Era.MODERN -> Palette(
                0x5C8C58, 0x86B078, 0x9CB07C, 0.22f, 0x46724A,
                0x9AA2A8, 0xBCC4C8, 0x5E6A70, 0x30383E,
            )
            Era.CYBERPUNK -> Palette(
                0x525E7C, 0x7582A0, 0x3E7A74, 0.2f, 0x465070,
                0x2A3150, 0x3A4264, 0x9AA6C4, 0x465070, glow = 0x4FDCFF, glowAmount = 1f, clouds = 0.25f,
                waterDeep = 0x2C7ED0, waterShallow = 0x6CD0F4, foam = 0xF0FCFF, strokes = 0.12f, tech = 1f,
            )
        }

        /** The vegetation that grows in an era. */
        fun growth(era: Era): LevelTheme = when (era) {
            Era.INDUSTRIAL -> LevelTheme.MARSH
            Era.CYBERPUNK -> LevelTheme.NIGHT
            else -> LevelTheme.MEADOW
        }
    }

    /** The brush strokes; the realm map is painted with them too. */
    val detail: Texture

    val material: Material = r3d.compile(Shaders.PAINTED_GROUND)
    val instance: MaterialInstance = r3d.instance(material)
    private var mask: Texture? = null
    private var maskW = 0
    private var maskH = 0
    /** Signed distances in tiles: negative on the road / in the water. */
    private var road = FloatArray(0)
    private var water = FloatArray(0)
    private val origin = -MARGIN.toFloat()
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)

    /** One quad far beyond the field (the shader does all the painting). */
    val mesh: Mesh = r3d.upload(MeshBuilder().apply {
        val y = 0.004f
        triUp(-EXTENT, y, EXTENT, EXTENT, y, EXTENT, EXTENT, y, -EXTENT, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF)
        triUp(-EXTENT, y, EXTENT, EXTENT, y, -EXTENT, -EXTENT, y, -EXTENT, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF)
    })

    init {
        val options = BitmapFactory.Options().apply { inPremultiplied = false }
        val bmp = checkNotNull(context.assets.open("textures/ground.png").use { BitmapFactory.decodeStream(it, null, options) })
        val pixels = ByteBuffer.allocateDirect(bmp.width * bmp.height * 4).order(ByteOrder.nativeOrder())
        bmp.copyPixelsToBuffer(pixels)
        pixels.flip()
        val tex = Texture.Builder().width(bmp.width).height(bmp.height).levels(9)
            .format(Texture.InternalFormat.RGBA8).sampler(Texture.Sampler.SAMPLER_2D)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE).build(r3d.engine)
        tex.setImage(r3d.engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGBA, Texture.Type.UBYTE))
        tex.generateMipmaps(r3d.engine)
        bmp.recycle()
        detail = tex
        instance.setParameter(
            "detail", tex,
            TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
                .apply { anisotropy = 4f },
        )
    }

    private fun sample(field: FloatArray, x: Float, z: Float): Float {
        if (maskW == 0) return FAR
        val i = ((x - origin) * RES).toInt().coerceIn(0, maskW - 1)
        val j = ((z - origin) * RES).toInt().coerceIn(0, maskH - 1)
        return field[j * maskW + i]
    }

    /** Tiles to the nearest road edge (negative on the road), for placing trees and props. */
    fun roadDistance(x: Float, z: Float): Float = sample(road, x, z)

    /** Tiles to the nearest shore (negative in the water). */
    fun waterDistance(x: Float, z: Float): Float = sample(water, x, z)

    /** Lays out roads and ponds for a battlefield and applies the chapter's colors. Call [bake] afterwards. */
    fun prepare(
        tiles: Array<Tile>, w: Int, h: Int, gates: List<Pair<Int, Int>>,
        keepX: Int, keepY: Int, keepW: Int, keepH: Int, p: Palette, lakeSeed: Int? = null,
    ) {
        maskW = (w + 2 * MARGIN) * RES
        maskH = (h + 2 * MARGIN) * RES
        road = blur(roadField(tiles, w, h, gates, keepX, keepY, keepW, keepH), maskW, maskH, 2)
        water = blur(waterField(tiles, w, h), maskW, maskH, 1)
        if (lakeSeed != null) addLakes(w, h, Random(lakeSeed))
        instance.setParameter("origin", origin, origin, maskW / RES.toFloat(), maskH / RES.toFloat())
        instance.setParameter("field", 0f, 0f, w.toFloat(), h.toFloat())
        fun lin(name: String, c: Int, a: Float = 1f) = instance.setParameter(
            name,
            MeshBuilder.srgbToLinear(c shr 16 and 0xff), MeshBuilder.srgbToLinear(c shr 8 and 0xff),
            MeshBuilder.srgbToLinear(c and 0xff), a,
        )
        lin("grassDark", p.grassDark, p.strokes)
        lin("grassLight", p.grassLight)
        lin("dry", p.dry, p.dryAmount)
        lin("forest", p.forest)
        lin("road", p.road)
        lin("roadLight", p.roadLight)
        lin("bank", p.bank)
        lin("bankDark", p.bankDark)
        lin("glow", p.glow, p.glowAmount)
        lin("waterDeep", p.waterDeep, p.waterFlow)
        lin("waterShallow", p.waterShallow)
        lin("foam", p.foam, p.waterGlow)
        instance.setParameter("clouds", p.clouds)
        instance.setParameter("tech", p.tech)
    }

    /**
     * Lakes (ice, lava) in the land around the field, clear of every road. Each is a few overlapping circles with a
     * wavy shore. They only decorate: the battle never reaches them.
     */
    private fun addLakes(w: Int, h: Int, rnd: Random) {
        val lakes = ArrayList<FloatArray>()
        repeat(150) {
            if (lakes.size >= 7) return@repeat
            val r = 1.1f + rnd.nextFloat() * 1.2f
            val x = -8f + rnd.nextFloat() * (w + 16f)
            val z = -8f + rnd.nextFloat() * (h + 14f)
            val d = max(max(-x, x - w), max(-z, z - h))
            if (d < r * 1.35f + 0.3f) return@repeat
            if (lakes.any { hypot(x - it[0], z - it[1]) < (r + it[2]) * 1.4f + 1.5f }) return@repeat
            for (k in 0 until 16) {
                val a = k * 0.3927f
                for (q in floatArrayOf(0.5f, 1f)) {
                    val s = (r * 1.35f + 0.7f) * q
                    if (roadDistance(x + s * cos(a), z + s * sin(a)) < 0.4f) return@repeat
                }
            }
            lakes += floatArrayOf(x, z, r, rnd.nextFloat() * 6.28f)
        }
        for (k in water.indices) {
            val x = origin + (k % maskW + 0.5f) / RES
            val z = origin + (k / maskW + 0.5f) / RES
            var d = water[k]
            for ((lx, lz, r, a) in lakes) {
                if (abs(x - lx) > r + 3f || abs(z - lz) > r + 3f) continue
                val main = hypot(x - lx, z - lz) - r
                val side = hypot(x - lx - cos(a) * r * 0.7f, z - lz - sin(a) * r * 0.7f) - r * 0.62f
                val wave = 0.5f + 0.28f * sin(x * 2.9f + 1.7f * sin(z * 1.9f)) + 0.22f * sin(z * 3.7f + 1.3f * sin(x * 2.3f) + 1.1f)
                d = min(d, min(main, side) + wave * 0.3f)
            }
            water[k] = d
        }
    }

    /** Uploads the mask, with [shades] painted under everything that stands on the floor. */
    fun bake(shades: List<Shade>) {
        val mw = maskW
        val mh = maskH
        val light = FloatArray(mw * mh) { 1f }
        for (s in shades) {
            val i0 = ((s.x - s.r - origin) * RES).toInt().coerceAtLeast(0)
            val i1 = ((s.x + s.r - origin) * RES).toInt().coerceAtMost(mw - 1)
            val j0 = ((s.z - s.r - origin) * RES).toInt().coerceAtLeast(0)
            val j1 = ((s.z + s.r - origin) * RES).toInt().coerceAtMost(mh - 1)
            for (j in j0..j1) for (i in i0..i1) {
                val d = hypot(origin + (i + 0.5f) / RES - s.x, origin + (j + 0.5f) / RES - s.z) / s.r
                if (d >= 1f) continue
                val k = 1f - d * d
                light[j * mw + i] = min(light[j * mw + i], 1f - s.strength * k * k)
            }
        }
        val pixels = ByteBuffer.allocateDirect(mw * mh * 16).order(ByteOrder.nativeOrder())
        fun edge(i: Int, j: Int): Float {
            val k = j.coerceIn(0, mh - 1) * mw + i.coerceIn(0, mw - 1)
            return min(road[k], water[k])
        }
        for (j in 0 until mh) for (i in 0 until mw) {
            val k = j * mw + i
            val gx = edge(i + 1, j) - edge(i - 1, j)
            val gz = edge(i, j + 1) - edge(i, j - 1)
            pixels.putFloat(road[k])
            pixels.putFloat(water[k])
            // Which way the ground rises out of the road: -1 = toward -z (the far bank in the default view).
            pixels.putFloat(gz / max(sqrt(gx * gx + gz * gz), 1e-4f))
            pixels.putFloat(light[k])
        }
        pixels.flip()
        val old = mask
        val tex = Texture.Builder().width(mw).height(mh).levels(1)
            .format(Texture.InternalFormat.RGBA16F).sampler(Texture.Sampler.SAMPLER_2D).build(r3d.engine)
        tex.setImage(r3d.engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGBA, Texture.Type.FLOAT))
        instance.setParameter("mask", tex, sampler)
        mask = tex
        old?.let { r3d.engine.destroyTexture(it) }
    }

    /**
     * Distance to the road network: straight pieces between tile centers, quarter circles through corner tiles, a
     * stub straight out of every gate and a rounded courtyard around the Keep.
     */
    private fun roadField(
        tiles: Array<Tile>, w: Int, h: Int, gates: List<Pair<Int, Int>>, keepX: Int, keepY: Int, keepW: Int, keepH: Int,
    ): FloatArray {
        val out = FloatArray(maskW * maskH) { FAR }
        val gateSet = gates.toHashSet()
        fun isRoad(x: Int, y: Int) = x in 0 until w && y in 0 until h && (tiles[y * w + x] == Tile.ROAD || (x to y) in gateSet)
        fun paint(x0: Float, z0: Float, x1: Float, z1: Float, dist: (Float, Float) -> Float) {
            val reach = 2.2f
            val i0 = ((x0 - reach - origin) * RES).toInt().coerceAtLeast(0)
            val i1 = ((x1 + reach - origin) * RES).toInt().coerceAtMost(maskW - 1)
            val j0 = ((z0 - reach - origin) * RES).toInt().coerceAtLeast(0)
            val j1 = ((z1 + reach - origin) * RES).toInt().coerceAtMost(maskH - 1)
            for (j in j0..j1) for (i in i0..i1) {
                val d = dist(origin + (i + 0.5f) / RES, origin + (j + 0.5f) / RES)
                val k = j * maskW + i
                if (d < out[k]) out[k] = d
            }
        }
        fun segment(ax: Float, az: Float, bx: Float, bz: Float) = paint(min(ax, bx), min(az, bz), max(ax, bx), max(az, bz)) { x, z ->
            val dx = bx - ax
            val dz = bz - az
            val len2 = dx * dx + dz * dz
            val t = if (len2 < 1e-6f) 0f else (((x - ax) * dx + (z - az) * dz) / len2).coerceIn(0f, 1f)
            hypot(x - ax - dx * t, z - az - dz * t) - ROAD_HALF
        }
        val dirs = arrayOf(1 to 0, 0 to 1, -1 to 0, 0 to -1)
        for (y in 0 until h) for (x in 0 until w) {
            if (!isRoad(x, y)) continue
            val cx = x + 0.5f
            val cz = y + 0.5f
            val isGate = (x to y) in gateSet
            fun leavesMap(dx: Int, dy: Int) = x + dx !in 0 until w || y + dy !in 0 until h
            val links = dirs.filter { (dx, dy) -> isRoad(x + dx, y + dy) || (isGate && leavesMap(dx, dy)) }
            for ((dx, dy) in links) if (leavesMap(dx, dy)) segment(cx, cz, cx + dx * (MARGIN + 1), cz + dy * (MARGIN + 1))
            val corner = links.size == 2 && links[0].first * links[1].first + links[0].second * links[1].second == 0
            if (corner) {
                val sx = links[0].first + links[1].first
                val sz = links[0].second + links[1].second
                val ax = cx + sx * 0.5f
                val az = cz + sz * 0.5f
                paint(cx - 0.5f, cz - 0.5f, cx + 0.5f, cz + 0.5f) { px, pz ->
                    val vx = px - ax
                    val vz = pz - az
                    if (vx * sx <= 0f && vz * sz <= 0f) abs(hypot(vx, vz) - 0.5f) - ROAD_HALF else FAR
                }
            } else {
                if (links.isEmpty()) segment(cx, cz, cx, cz)
                for ((dx, dy) in links) segment(cx, cz, cx + dx * 0.5f, cz + dy * 0.5f)
            }
        }
        // Double lanes: no strip of bank left between them.
        for (y in 0 until h - 1) for (x in 0 until w - 1) {
            if (!isRoad(x, y) || !isRoad(x + 1, y) || !isRoad(x, y + 1) || !isRoad(x + 1, y + 1)) continue
            paint(x + 0.5f, y + 0.5f, x + 1.5f, y + 1.5f) { px, pz ->
                hypot(max(abs(px - x - 1f) - 0.5f, 0f), max(abs(pz - y - 1f) - 0.5f, 0f)) - ROAD_HALF
            }
        }
        // A trodden courtyard around the Keep.
        val kx = keepX + keepW / 2f
        val kz = keepY + keepH / 2f
        val round = 0.95f
        val hx = keepW / 2f + 0.62f - round
        val hz = keepH / 2f + 0.62f - round
        paint(kx - hx - round, kz - hz - round, kx + hx + round, kz + hz + round) { x, z ->
            hypot(max(abs(x - kx) - hx, 0f), max(abs(z - kz) - hz, 0f)) - round
        }
        return out
    }

    /** Distance to the ponds, with every outer corner rounded off. */
    private fun waterField(tiles: Array<Tile>, w: Int, h: Int): FloatArray {
        val wet = BooleanArray(maskW * maskH)
        var any = false
        for (j in 0 until maskH) for (i in 0 until maskW) {
            val x = i / RES - MARGIN
            val y = j / RES - MARGIN
            if (x in 0 until w && y in 0 until h && tiles[y * w + x] == Tile.WATER) {
                wet[j * maskW + i] = true
                any = true
            }
        }
        if (!any) return FloatArray(maskW * maskH) { FAR }
        // Shrink by the corner radius, then grow back: sharp corners don't survive. Every pond gets the roundest
        // shape that still covers the middle of all its tiles.
        val inside = distanceTo(BooleanArray(wet.size) { !wet[it] })
        val out = FloatArray(wet.size) { 99f }
        val round = FloatArray(wet.size)
        val pond = IntArray(wet.size)
        val shapes = floatArrayOf(0.95f, 0.72f, 0.42f).map { r ->
            val d = distanceTo(BooleanArray(wet.size) { inside[it] >= r })
            for (k in d.indices) d[k] -= r
            r to d
        }
        val cores = shapes.map { BooleanArray(wet.size) }
        val queue = IntArray(wet.size)
        var id = 0
        for (start in wet.indices) {
            if (!wet[start] || pond[start] != 0) continue
            id++
            var tail = 0
            queue[tail++] = start
            pond[start] = id
            var head = 0
            while (head < tail) {
                val k = queue[head++]
                for (n in intArrayOf(k - 1, k + 1, k - maskW, k + maskW)) if (n in wet.indices && wet[n] && pond[n] == 0) {
                    pond[n] = id
                    queue[tail++] = n
                }
            }
            val s = shapes.indexOfFirst { (_, d) ->
                (0 until tail).all { q ->
                    val k = queue[q]
                    (k % maskW) % RES != RES / 2 || (k / maskW) % RES != RES / 2 || d[k] < -0.2f
                }
            }.let { if (it < 0) shapes.lastIndex else it }
            for (q in 0 until tail) {
                round[queue[q]] = shapes[s].first
                cores[s][queue[q]] = inside[queue[q]] >= shapes[s].first
            }
        }
        for ((s, core) in cores.withIndex()) {
            if (core.none { it }) continue
            val d = distanceTo(core)
            for (k in out.indices) out[k] = min(out[k], d[k] - shapes[s].first)
        }
        for (k in out.indices) {
            // Real depth further in, for the shallow-to-deep gradient.
            // Wavy shores: mostly bitten inward, so the water never reaches a neighbouring road.
            val x = origin + (k % maskW + 0.5f) / RES
            val z = origin + (k / maskW + 0.5f) / RES
            val wave = 0.5f + 0.28f * sin(x * 2.9f + 1.7f * sin(z * 1.9f)) + 0.22f * sin(z * 3.7f + 1.3f * sin(x * 2.3f) + 1.1f)
            val d = if (wet[k] && inside[k] > round[k]) -inside[k] else out[k]
            out[k] = min(d + wave * 0.24f - 0.04f, FAR)
        }
        return out
    }

    /** Two-pass chamfer distance (in tiles) to the nearest set texel. */
    private fun distanceTo(set: BooleanArray): FloatArray {
        val s = 1f / RES
        val d = s * 1.4142f
        val out = FloatArray(set.size) { if (set[it]) 0f else 99f }
        fun relax(k: Int, i: Int, j: Int, di: Int, dj: Int, c: Float) {
            if (i + di !in 0 until maskW || j + dj !in 0 until maskH) return
            val v = out[(j + dj) * maskW + i + di] + c
            if (v < out[k]) out[k] = v
        }
        for (j in 0 until maskH) for (i in 0 until maskW) {
            val k = j * maskW + i
            relax(k, i, j, -1, 0, s)
            relax(k, i, j, 0, -1, s)
            relax(k, i, j, -1, -1, d)
            relax(k, i, j, 1, -1, d)
        }
        for (j in maskH - 1 downTo 0) for (i in maskW - 1 downTo 0) {
            val k = j * maskW + i
            relax(k, i, j, 1, 0, s)
            relax(k, i, j, 0, 1, s)
            relax(k, i, j, 1, 1, d)
            relax(k, i, j, -1, 1, d)
        }
        return out
    }

    /** Separable box blur (radius in texels): softens the inner corners where roads meet. */
    private fun blur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(src.size)
        val out = FloatArray(src.size)
        val n = (2 * r + 1).toFloat()
        for (y in 0 until h) {
            var acc = 0f
            for (k in -r..r) acc += src[y * w + k.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[y * w + x] = acc / n
                acc += src[y * w + min(x + r + 1, w - 1)] - src[y * w + max(x - r, 0)]
            }
        }
        for (x in 0 until w) {
            var acc = 0f
            for (k in -r..r) acc += tmp[k.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = acc / n
                acc += tmp[min(y + r + 1, h - 1) * w + x] - tmp[max(y - r, 0) * w + x]
            }
        }
        return out
    }
}
