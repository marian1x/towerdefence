package com.marian1x.agesofsiege.engine

import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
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
    private val landMaterial: Material = r3d.compile(Shaders.REALM_GROUND)
    private val seaMaterial: Material = r3d.compile(Shaders.REALM_SEA)
    val land: MaterialInstance
    val sea: MaterialInstance
    private var lines: Texture? = null
    private var claims: Texture? = null
    private var x0 = 0f
    private var z0 = 0f
    private var width = 1f
    private var depth = 1f

    init {
        land = r3d.instance(landMaterial).apply { setParameter("detail", detail, brush) }
        sea = r3d.instance(seaMaterial).apply { setParameter("detail", detail, brush) }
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
}
