package com.marian1x.agesofsiege.engine

import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.filamat.MaterialBuilder
import com.marian1x.agesofsiege.core.LevelTheme
import com.marian1x.agesofsiege.core.Tile
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * The hand-painted battlefield floor: one opaque shader that paints grass, organic dirt roads with a dark rim
 * and pebbles, wet mud around ponds and a darker forest floor outside the field. Roads come from a blurred mask
 * texture (road tiles, the stubs leaving each gate and the Keep's courtyard), so their edges are soft and wobbly
 * instead of square tiles. The floor reaches far past the field, so the battle sits on a mainland, not an island.
 */
internal class PaintedGround(private val r3d: Renderer3D) {
    class Palette(
        val grassDark: Int, val grassLight: Int, val clump: Int, val dry: Int, val dryAmount: Float,
        val forest: Int, val road: Int, val roadLight: Int, val rim: Int, val mud: Int, val pebble: Int,
        val glow: Int = 0, val glowAmount: Float = 0f, val clouds: Float = 0.5f,
        /** Ponds: deep center, shallow ring and foam at the shore. */
        val waterDeep: Int = 0x2A7AA6, val waterShallow: Int = 0x5CBACB, val foam: Int = 0xEAF6F2,
        /** Emissive strength of the ponds (lava in the Ashen Marches). */
        val waterGlow: Float = 0f,
        /** Ripple speed (0 = frozen solid). */
        val waterFlow: Float = 1f,
    )

    companion object {
        /** Mask texels per tile. */
        const val RES = 8
        /** Tiles of mask around the field (roads keep going out to here, then the edge texel repeats). */
        const val MARGIN = 10
        const val EXTENT = 70f

        fun palette(theme: LevelTheme): Palette = when (theme) {
            LevelTheme.MEADOW -> Palette(
                0x5C9E3C, 0x95C95A, 0x4F8C36, 0xC6B45E, 0.3f, 0x467E34,
                0xD9B87A, 0xEED29A, 0x8A6236, 0x6E5232, 0xA89C88,
            )
            LevelTheme.AUTUMN -> Palette(
                0x7A8E3C, 0xAFAE56, 0x6C7E36, 0xC08A48, 0.35f, 0x5E6A32,
                0xD2AE76, 0xE8CC96, 0x7E5430, 0x5E4428, 0xA0927E,
                waterDeep = 0x2A6A8A, waterShallow = 0x5AA2AE,
            )
            LevelTheme.FROST -> Palette(
                0xCFDCEA, 0xF7FAFD, 0xA9BCCE, 0x8FA1B4, 0.3f, 0xB4C6D8,
                0xA8B4C2, 0xC9D3DE, 0x6E7E92, 0x7A8696, 0x8E98A6, clouds = 0.3f,
                waterDeep = 0x8CBCE0, waterShallow = 0xBCDCF2, foam = 0xF4FAFF, waterFlow = 0f,
            )
            LevelTheme.NIGHT -> Palette(
                0x22472F, 0x3E6E48, 0x183626, 0x4E5A44, 0.3f, 0x17321F,
                0x7A7084, 0x948AA0, 0x3A3446, 0x2E2A34, 0x6A6676, glow = 0x7FA8FF, glowAmount = 0.0f, clouds = 0f,
                waterDeep = 0x123050, waterShallow = 0x2A5874, foam = 0x9EB8D4,
            )
            LevelTheme.MARSH -> Palette(
                0x4A6530, 0x7E9446, 0x34481F, 0x5C4A2C, 0.55f, 0x34461F,
                0x9A8460, 0xB49E76, 0x4E3E26, 0x3E3220, 0x7E7462,
                waterDeep = 0x344E30, waterShallow = 0x62804E, foam = 0xC4CEA0,
            )
            LevelTheme.EMBER -> Palette(
                0x3A2D28, 0x5E4A3E, 0x2A201C, 0x241B17, 0.55f, 0x2A201C,
                0x7E6250, 0x9A7A62, 0x3A1E14, 0x2A1A14, 0x5A4C46, glow = 0xFF6A1E, glowAmount = 1.6f, clouds = 0.3f,
                waterDeep = 0xD2400E, waterShallow = 0xFF8A26, foam = 0xFFD68A, waterGlow = 2.2f, waterFlow = 0.35f,
            )
        }
    }

    private val material: Material = buildMaterial()
    val instance: MaterialInstance = material.createInstance()
    private var mask: Texture? = null
    private var maskW = 0
    private var maskH = 0
    private var road = FloatArray(0)
    private var originX = 0f
    private var originZ = 0f
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)

    /** One quad far beyond the field (the shader does all the painting). */
    val mesh: Mesh = r3d.upload(MeshBuilder().apply {
        val y = 0.004f
        triUp(-EXTENT, y, EXTENT, EXTENT, y, EXTENT, EXTENT, y, -EXTENT, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF)
        triUp(-EXTENT, y, EXTENT, EXTENT, y, -EXTENT, -EXTENT, y, -EXTENT, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF)
    })

    /** Smoothed road value (0 grass .. 1 road center) at a world position, for placing trees and props. */
    fun roadAt(x: Float, z: Float): Float {
        if (maskW == 0) return 0f
        val i = ((x - originX) * RES).toInt().coerceIn(0, maskW - 1)
        val j = ((z - originZ) * RES).toInt().coerceIn(0, maskH - 1)
        return road[j * maskW + i]
    }

    /** Rebuilds the mask for a battlefield and applies the chapter's colors. */
    fun prepare(
        tiles: Array<Tile>, w: Int, h: Int, gates: List<Pair<Int, Int>>,
        keepX: Int, keepY: Int, keepW: Int, keepH: Int, p: Palette,
    ) {
        originX = -MARGIN.toFloat()
        originZ = -MARGIN.toFloat()
        val mw = (w + 2 * MARGIN) * RES
        val mh = (h + 2 * MARGIN) * RES
        val raw = FloatArray(mw * mh)
        val wet = FloatArray(mw * mh)
        fun fillTile(tx: Int, ty: Int, v: Float, into: FloatArray) {
            val x0 = (tx + MARGIN) * RES
            val y0 = (ty + MARGIN) * RES
            for (yy in y0 until y0 + RES) for (xx in x0 until x0 + RES) {
                if (xx in 0 until mw && yy in 0 until mh) into[yy * mw + xx] = max(into[yy * mw + xx], v)
            }
        }
        for (y in 0 until h) for (x in 0 until w) {
            when (tiles[y * w + x]) {
                Tile.ROAD -> fillTile(x, y, 1f, raw)
                Tile.WATER -> fillTile(x, y, 1f, wet)
                else -> Unit
            }
        }
        // Roads leave the map straight out of every gate.
        for ((gx, gy) in gates) {
            val (dx, dy) = when {
                gx == 0 -> -1 to 0
                gx == w - 1 -> 1 to 0
                gy == 0 -> 0 to -1
                gy == h - 1 -> 0 to 1
                else -> 0 to 0
            }
            fillTile(gx, gy, 1f, raw)
            if (dx == 0 && dy == 0) continue
            var x = gx + dx
            var y = gy + dy
            while (x in -MARGIN until w + MARGIN && y in -MARGIN until h + MARGIN) {
                fillTile(x, y, 1f, raw)
                x += dx
                y += dy
            }
        }
        // A trodden courtyard in front of the Keep.
        for (y in keepY - 1..keepY + keepH) for (x in keepX - 1..keepX + keepW) {
            if (x in 0 until w && y in 0 until h && tiles[y * w + x] != Tile.WATER) fillTile(x, y, 0.62f, raw)
        }
        road = blur(blur(raw, mw, mh, 3), mw, mh, 3)
        // Twice blurred so pond corners come out round (the shader cuts the shore at ~0.5).
        val wetBlur = blur(blur(wet, mw, mh, 3), mw, mh, 3)
        val pixels = ByteBuffer.allocateDirect(mw * mh * 4)
        for (i in 0 until mw * mh) {
            pixels.put((road[i] * 255f).toInt().coerceIn(0, 255).toByte())
            pixels.put((wetBlur[i] * 255f).toInt().coerceIn(0, 255).toByte())
            pixels.put(0).put(0)
        }
        pixels.flip()
        if (mw != maskW || mh != maskH || mask == null) {
            mask?.let { r3d.engine.destroyTexture(it) }
            mask = Texture.Builder().width(mw).height(mh).levels(1)
                .format(Texture.InternalFormat.RGBA8).sampler(Texture.Sampler.SAMPLER_2D).build(r3d.engine)
        }
        maskW = mw
        maskH = mh
        mask!!.setImage(r3d.engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGBA, Texture.Type.UBYTE))
        instance.setParameter("mask", mask!!, sampler)
        instance.setParameter("origin", originX, originZ, mw / RES.toFloat(), mh / RES.toFloat())
        instance.setParameter("field", 0f, 0f, w.toFloat(), h.toFloat())
        fun lin(name: String, c: Int, a: Float = 1f) = instance.setParameter(
            name,
            MeshBuilder.srgbToLinear(c shr 16 and 0xff), MeshBuilder.srgbToLinear(c shr 8 and 0xff),
            MeshBuilder.srgbToLinear(c and 0xff), a,
        )
        lin("grassDark", p.grassDark)
        lin("grassLight", p.grassLight)
        lin("clump", p.clump)
        lin("dry", p.dry, p.dryAmount)
        lin("forest", p.forest)
        lin("road", p.road)
        lin("roadLight", p.roadLight)
        lin("rim", p.rim)
        lin("mud", p.mud)
        lin("pebble", p.pebble)
        lin("glow", p.glow, p.glowAmount)
        lin("waterDeep", p.waterDeep, p.waterFlow)
        lin("waterShallow", p.waterShallow)
        lin("foam", p.foam, p.waterGlow)
        instance.setParameter("clouds", p.clouds)
    }

    /** Separable box blur (radius in texels). */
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

    private fun buildMaterial(): Material {
        MaterialBuilder.init()
        return try {
            val b = MaterialBuilder().name("paintedGround")
                .samplerParameter(
                    MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT,
                    MaterialBuilder.ParameterPrecision.MEDIUM, "mask",
                )
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "origin")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "field")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "clouds")
            for (name in listOf("grassDark", "grassLight", "clump", "dry", "forest", "road", "roadLight", "rim", "mud", "pebble", "glow", "waterDeep", "waterShallow", "foam")) {
                b.uniformParameter(MaterialBuilder.UniformType.FLOAT4, name)
            }
            r3d.compile(
                b.shading(MaterialBuilder.Shading.LIT)
                    .material(
                        """
                        float pgHash(highp vec2 p) {
                            highp vec3 q = fract(vec3(p.xyx) * 0.1031);
                            q += dot(q, q.yzx + 33.33);
                            return fract((q.x + q.y) * q.z);
                        }
                        float pgNoise(highp vec2 p) {
                            highp vec2 i = floor(p);
                            vec2 f = fract(p);
                            vec2 u = f * f * (3.0 - 2.0 * f);
                            return mix(mix(pgHash(i), pgHash(i + vec2(1.0, 0.0)), u.x),
                                       mix(pgHash(i + vec2(0.0, 1.0)), pgHash(i + vec2(1.0, 1.0)), u.x), u.y);
                        }
                        float pgFbm(highp vec2 p) {
                            return pgNoise(p) * 0.5 + pgNoise(p * 2.03 + 1.7) * 0.3 + pgNoise(p * 4.01 + 3.1) * 0.2;
                        }
                        void material(inout MaterialInputs material) {
                            highp vec2 p = getUserWorldPosition().xz;
                            vec4 m = texture(materialParams_mask, (p - materialParams.origin.xy) / materialParams.origin.zw);
                            float roadV = m.r;
                            float wet = m.g;
                            float n1 = pgFbm(p * 0.9);
                            float n2 = pgNoise(p * 3.7);
                            highp float t = getUserTime().x;
                            // Ponds: the blurred water mask cut at ~0.5 with a wobbly shore.
                            float we = wet + (n1 - 0.5) * 0.16;
                            float water = smoothstep(0.5, 0.535, we);
                            highp float tf = t * materialParams.waterDeep.a;
                            float ra = pgNoise(p * 2.6 + vec2(tf * 0.6, tf * 0.35)) - 0.5;
                            float rb = pgNoise(p * 3.1 - vec2(tf * 0.4, -tf * 0.5) + 4.0) - 0.5;
                            material.normal = normalize(vec3(ra * 0.5 * water, rb * 0.5 * water, 1.0));
                            prepareMaterial(material);
                            // Organic road edge: the blurred mask wobbled by noise.
                            float edge = roadV + (n1 - 0.5) * 0.3 + (n2 - 0.5) * 0.08;
                            float onRoad = smoothstep(0.46, 0.52, edge);
                            float rim = smoothstep(0.32, 0.46, edge) * (1.0 - onRoad);
                            // Painted grass: broad light/dark sweeps, darker clumps, dry patches.
                            float big = pgFbm(p * 0.22);
                            vec3 grass = mix(materialParams.grassDark.rgb, materialParams.grassLight.rgb, smoothstep(0.3, 0.75, big));
                            float clump = smoothstep(0.55, 0.8, pgNoise(p * 1.55 + 9.0));
                            grass = mix(grass, materialParams.clump.rgb, clump * 0.38);
                            grass *= 0.9 + 0.2 * n2;
                            grass = mix(grass, materialParams.dry.rgb, smoothstep(0.62, 0.82, pgNoise(p * 0.5 + 17.0)) * materialParams.dry.a);
                            // Forest floor beyond the field.
                            vec2 out2 = max(materialParams.field.xy - p, p - materialParams.field.zw);
                            float outside = smoothstep(0.2, 3.0, max(out2.x, out2.y));
                            grass = mix(grass, materialParams.forest.rgb, outside * 0.75);
                            // Grass darkens toward the road's lip.
                            grass *= 1.0 - smoothstep(0.18, 0.34, edge) * 0.18;
                            // Dirt road: lighter worn center, speckled, with pebbles.
                            vec3 rc = mix(materialParams.road.rgb, materialParams.roadLight.rgb, smoothstep(0.62, 0.97, roadV + (n1 - 0.5) * 0.3));
                            rc *= 0.9 + 0.18 * pgNoise(p * 6.5);
                            highp vec2 cp = p * 7.0;
                            highp vec2 cell = floor(cp);
                            float h = pgHash(cell);
                            vec2 off = vec2(pgHash(cell + 3.1), pgHash(cell + 7.7)) - 0.5;
                            float peb = step(h, 0.13) * smoothstep(0.2, 0.1, length(fract(cp) - 0.5 - off * 0.5));
                            rc = mix(rc, materialParams.pebble.rgb, peb * 0.85);
                            vec3 col = mix(grass, materialParams.rim.rgb, rim);
                            col = mix(col, rc, onRoad);
                            col = mix(col, materialParams.mud.rgb, smoothstep(0.12, 0.5, wet) * (1.0 - onRoad) * 0.85);
                            // Dark wet bank right at the shore, then shallow ring, deep center, foam and ripple rings.
                            col *= 1.0 - smoothstep(0.4, 0.5, we) * (1.0 - water) * 0.35;
                            vec3 wc = mix(materialParams.waterShallow.rgb, materialParams.waterDeep.rgb, smoothstep(0.6, 0.9, wet + (n2 - 0.5) * 0.1));
                            float shore = 1.0 - smoothstep(0.535, 0.58, we);
                            float ring = smoothstep(0.82, 0.97, sin(we * 48.0 - tf * 2.2)) * (1.0 - smoothstep(0.56, 0.72, we));
                            float foam = clamp(shore * 0.9 + ring * 0.45, 0.0, 1.0);
                            wc = mix(wc, materialParams.foam.rgb, foam);
                            col = mix(col, wc, water);
                            // Cloud shadows drifting over everything.
                            float cloud = pgNoise(p * 0.1 + vec2(t * 0.032, t * 0.018)) * 0.65 + pgNoise(p * 0.23 + vec2(t * 0.05, -t * 0.014)) * 0.35;
                            col *= 1.0 - smoothstep(0.52, 0.74, cloud) * materialParams.clouds * 0.38;
                            material.baseColor = vec4(col, 1.0);
                            material.roughness = mix(mix(0.95, 0.86, onRoad), mix(0.12, 0.6, foam), water);
                            material.metallic = 0.0;
                            material.reflectance = mix(0.2, 0.55, water);
                            // Glowing cracks along the road rims and lava pools (Ashen Marches).
                            float pulse = 0.65 + 0.35 * sin(t * 2.0 + p.x * 2.7 + p.y * 1.3);
                            vec3 glowCol = materialParams.glow.rgb * rim * rim * materialParams.glow.a * pulse;
                            glowCol += wc * water * materialParams.foam.a * (0.75 + 0.25 * pulse);
                            material.emissive = vec4(glowCol, 0.0);
                        }
                        """.trimIndent(),
                    ),
            )
        } finally {
            MaterialBuilder.shutdown()
        }
    }
}
