package com.marian1x.agesofsiege.engine

import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.filamat.MaterialBuilder
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Paints the land and the sea of the realm map. Roads, rivers and the sea floor come as distances in one texture, so
 * their edges stay sharp however close the camera is; the lands of the rulers are a second, smaller one that changes
 * while the game runs.
 */
internal class RealmGround(private val r3d: Renderer3D, detail: Texture) {
    companion object {
        /** Distances between -[BIAS] and [RANGE] - [BIAS] world units fit into the texture. */
        const val RANGE = 1.6f
        const val BIAS = 0.2f
        /** Height of the sea. */
        const val WATER_Y = -0.2f
        /** Texels per world unit of the borders. */
        private const val CLAIM_RES = 4
        /** How far inside its border a land can be measured. */
        private const val CLAIM_DEPTH = 3f

        fun encode(d: Float): Byte = ((d + BIAS) / RANGE * 255f).roundToInt().coerceIn(0, 255).toByte()
        fun encodeHeight(h: Float): Byte = ((h + 0.8f) / RANGE * 255f).roundToInt().coerceIn(0, 255).toByte()
    }

    /** The land of a ruler: a round realm of radius [r] that gives way to its neighbours. */
    class Claim(val x: Float, val z: Float, val r: Float, val color: Int)

    private val smooth = TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)
    private val brush = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT).apply { anisotropy = 4f }
    private val landMaterial: Material
    private val seaMaterial: Material
    val land: MaterialInstance
    val sea: MaterialInstance
    private var lines: Texture? = null
    private var claims: Texture? = null
    private var x0 = 0f
    private var z0 = 0f
    private var width = 1f
    private var depth = 1f

    init {
        MaterialBuilder.init()
        try {
            landMaterial = buildLand()
            seaMaterial = buildSea()
        } finally {
            MaterialBuilder.shutdown()
        }
        land = landMaterial.createInstance().apply { setParameter("detail", detail, brush) }
        sea = seaMaterial.createInstance().apply { setParameter("detail", detail, brush) }
    }

    /** [pixels]: road, river, height and shade per texel, for the land from ([x], [z]) on. */
    fun setLines(pixels: ByteBuffer, texW: Int, texH: Int, x: Float, z: Float, w: Float, d: Float) {
        x0 = x; z0 = z; width = w; depth = d
        val old = lines
        val tex = Texture.Builder().width(texW).height(texH).levels(1)
            .format(Texture.InternalFormat.RGBA8).sampler(Texture.Sampler.SAMPLER_2D).build(r3d.engine)
        tex.setImage(r3d.engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGBA, Texture.Type.UBYTE))
        for (mi in arrayOf(land, sea)) {
            mi.setParameter("lines", tex, smooth)
            mi.setParameter("frame", x, z, w, d)
        }
        lines = tex
        old?.let { r3d.engine.destroyTexture(it) }
        setClaims(emptyList()) { _, _ -> 0f }
    }

    /** Draws the borders. [bend] moves a place a little, so no border is a perfect circle. */
    fun setClaims(list: List<Claim>, bend: (Float, Float) -> Float) {
        val w = (width * CLAIM_RES).toInt()
        val h = (depth * CLAIM_RES).toInt()
        val pixels = ByteBuffer.allocateDirect(w * h * 4)
        for (j in 0 until h) for (i in 0 until w) {
            val x = x0 + (i + 0.5f) / CLAIM_RES
            val z = z0 + (j + 0.5f) / CLAIM_RES
            var best: Claim? = null
            var v1 = 9f
            var v2 = 9f
            if (list.isNotEmpty()) {
                val push = bend(x, z)
                for (c in list) {
                    val v = (hypot(x - c.x, z - c.z) + push) / c.r
                    if (v < v1) { v2 = v1; v1 = v; best = c } else if (v < v2) v2 = v
                }
            }
            val c = best
            if (c == null || v1 > 1.6f) {
                pixels.putInt(0)
                continue
            }
            val inside = minOf((1f - v1) * c.r, (v2 - v1) * c.r * 0.5f)
            for (shift in intArrayOf(16, 8, 0)) pixels.put((MeshBuilder.srgbToLinear(c.color shr shift and 0xff) * 255f).roundToInt().toByte())
            pixels.put(((inside / CLAIM_DEPTH * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255).toByte())
        }
        pixels.flip()
        val old = claims
        val tex = Texture.Builder().width(w).height(h).levels(1)
            .format(Texture.InternalFormat.RGBA8).sampler(Texture.Sampler.SAMPLER_2D).build(r3d.engine)
        tex.setImage(r3d.engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGBA, Texture.Type.UBYTE))
        land.setParameter("claims", tex, smooth)
        claims = tex
        old?.let { r3d.engine.destroyTexture(it) }
    }

    private fun sampler(b: MaterialBuilder, name: String) = b.samplerParameter(
        MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT, MaterialBuilder.ParameterPrecision.MEDIUM, name,
    )

    private fun buildLand(): Material {
        val b = MaterialBuilder().name("realmGround").require(MaterialBuilder.VertexAttribute.COLOR)
        for (name in listOf("lines", "claims", "detail")) sampler(b, name)
        return r3d.compile(
            b.uniformParameter(MaterialBuilder.UniformType.FLOAT4, "frame")
                .shading(MaterialBuilder.Shading.LIT)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        highp vec3 wp = getUserWorldPosition();
                        highp vec2 p = wp.xz;
                        highp vec2 uv = (p - materialParams.frame.xy) / materialParams.frame.zw;
                        highp float t = getUserTime().x;
                        vec4 m = texture(materialParams_lines, uv);
                        vec3 fine = texture(materialParams_detail, p * 0.27).rgb;
                        vec3 mid = texture(materialParams_detail, vec2(p.y, -p.x) * 0.071 + 0.31).rgb;
                        float aa = clamp((fwidth(p.x) + fwidth(p.y)) * 0.6, 0.008, 0.16);
                        float wob = (mid.g - 0.5) * 0.14 + (fine.g - 0.5) * 0.05;

                        // Brushed ground in the colours of its region.
                        vec3 col = getColor().rgb;
                        col *= 1.0 + (fine.r - 0.5) * 0.85 + (mid.r - 0.5) * 0.55;

                        // Roads: packed earth, lighter in the middle, with a darker rim.
                        float road = m.r * 1.6 - 0.2 + wob * 0.55;
                        float onRoad = 1.0 - smoothstep(-aa, aa, road);
                        vec3 dirt = mix(vec3(0.44, 0.27, 0.13), vec3(0.72, 0.52, 0.30), smoothstep(0.0, -0.11, road));
                        dirt *= 1.0 + (fine.g - 0.5) * 0.7;
                        col *= 1.0 - (1.0 - smoothstep(0.0, 0.10 + aa, road)) * 0.3;
                        col = mix(col, mix(dirt, col, 0.18), onRoad);

                        // Rivers with sandy banks; light runs down the stream.
                        float river = m.g * 1.6 - 0.2 + wob * 0.8;
                        col = mix(col, vec3(0.60, 0.46, 0.27), (1.0 - smoothstep(0.02, 0.12 + aa, river)) * 0.75);
                        float wet = 1.0 - smoothstep(-aa, aa, river);
                        float wa = texture(materialParams_detail, p * 0.19 + vec2(t * 0.012, t * 0.016)).g;
                        float wb = texture(materialParams_detail, vec2(p.y, p.x) * 0.27 - vec2(t * 0.014, -t * 0.010)).g;
                        vec3 stream = mix(vec3(0.20, 0.55, 0.66), vec3(0.05, 0.27, 0.46), smoothstep(-0.01, -0.16, river + (wa - 0.5) * 0.06));
                        stream = mix(stream, vec3(0.85, 0.95, 0.97), smoothstep(0.56, 0.64, wa * 0.5 + wb * 0.5) * 0.4 + (1.0 - smoothstep(0.0, 0.035, -river)) * 0.35);
                        col = mix(col, stream, wet);

                        // Whose land it is: a line along the border and a glow that fades inward.
                        vec4 claim = texture(materialParams_claims, uv);
                        float inside = (claim.a * 2.0 - 1.0) * 3.0 + wob * 0.6;
                        float mine = smoothstep(-aa, aa, inside);
                        float edge = mine * (1.0 - smoothstep(0.11, 0.11 + aa, inside));
                        col = mix(col, claim.rgb, mine * (0.04 + 0.34 * exp(-max(inside, 0.0) * 1.9)) * (1.0 - wet * 0.6));
                        col = mix(col, claim.rgb * 1.1 + 0.04, edge * 0.92);
                        col *= 1.0 - (smoothstep(-0.1 - aa, -0.02, inside) * (1.0 - mine)) * 0.32 * step(0.004, claim.a);

                        // Wet sand at the water's edge, soft shade under woods and houses, drifting clouds.
                        col *= mix(0.72, 1.0, smoothstep(0.0, 0.07, wp.y + 0.2));
                        col *= mix(vec3(0.40, 0.48, 0.55), vec3(1.0), m.a);
                        vec2 bend = (mid.gr - 0.5) * 0.05;
                        float cloud = texture(materialParams_detail, vec2(p.x * 0.8 + p.y * 0.6, p.y * 0.8 - p.x * 0.6) * 0.0125 + bend + vec2(t * 0.0032, t * 0.0019)).g;
                        col *= 1.0 - smoothstep(0.52, 0.64, cloud) * 0.24;

                        material.baseColor = vec4(col, 1.0);
                        material.roughness = mix(0.95, 0.3, wet);
                        material.metallic = 0.0;
                        material.reflectance = mix(0.15, 0.4, wet);
                        material.emissive = vec4(claim.rgb * edge * 0.10, 0.0);
                    }
                    """.trimIndent(),
                ),
        )
    }

    private fun buildSea(): Material {
        val b = MaterialBuilder().name("realmSea")
        for (name in listOf("lines", "detail")) sampler(b, name)
        return r3d.compile(
            b.uniformParameter(MaterialBuilder.UniformType.FLOAT4, "frame")
                .shading(MaterialBuilder.Shading.LIT)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        highp vec2 p = getUserWorldPosition().xz;
                        highp float t = getUserTime().x;
                        float floorY = texture(materialParams_lines, (p - materialParams.frame.xy) / materialParams.frame.zw).b * 1.6 - 0.8;
                        float deep = -0.2 - floorY;
                        float wa = texture(materialParams_detail, p * 0.083 + vec2(t * 0.006, t * 0.004)).g;
                        float wb = texture(materialParams_detail, vec2(p.y, p.x) * 0.121 - vec2(t * 0.005, -t * 0.007)).g;
                        float broad = texture(materialParams_detail, vec2(p.x + p.y, p.y - p.x) * 0.013 + vec2(t * 0.0006)).g;

                        vec3 col = mix(vec3(0.24, 0.66, 0.66), vec3(0.06, 0.34, 0.52), smoothstep(0.0, 0.34, deep + (wa - 0.5) * 0.16));
                        col = mix(col, vec3(0.025, 0.17, 0.36), smoothstep(0.24, 0.6, deep + (broad - 0.5) * 0.3));
                        // Foam laps at the shore, and rings of it roll in over the shallows.
                        float lap = 0.030 + 0.016 * sin(t * 1.1 + (wa - 0.5) * 16.0);
                        float foam = (1.0 - smoothstep(lap, lap + 0.02, deep)) * 0.9;
                        float ring = fract(deep * 4.6 + t * 0.07 + (wb - 0.5) * 0.35);
                        float roll = smoothstep(0.84, 0.93, ring) * (1.0 - smoothstep(0.95, 1.0, ring));
                        foam += roll * (1.0 - smoothstep(0.1, 0.42, deep)) * smoothstep(0.4, 0.56, wa) * 0.75;
                        float glint = smoothstep(0.585, 0.65, wa * 0.5 + wb * 0.5) * 0.16;
                        col = mix(col, vec3(0.90, 0.97, 0.98), clamp(foam + glint, 0.0, 1.0));
                        float cloud = texture(materialParams_detail, vec2(p.x * 0.8 + p.y * 0.6, p.y * 0.8 - p.x * 0.6) * 0.0125 + vec2(t * 0.0032, t * 0.0019)).g;
                        col *= 1.0 - smoothstep(0.52, 0.64, cloud) * 0.2;

                        material.normal = normalize(vec3((wa - 0.5) * 0.5, (wb - 0.5) * 0.5, 1.0));
                        prepareMaterial(material);
                        material.baseColor = vec4(col, 1.0);
                        material.roughness = mix(0.26, 0.7, clamp(foam, 0.0, 1.0));
                        material.metallic = 0.0;
                        material.reflectance = 0.45;
                    }
                    """.trimIndent(),
                ),
        )
    }

    fun destroy() {
        r3d.engine.destroyMaterialInstance(land)
        r3d.engine.destroyMaterialInstance(sea)
        r3d.engine.destroyMaterial(landMaterial)
        r3d.engine.destroyMaterial(seaMaterial)
        lines?.let { r3d.engine.destroyTexture(it) }
        claims?.let { r3d.engine.destroyTexture(it) }
    }
}
