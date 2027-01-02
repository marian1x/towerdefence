package com.marian1x.agesofsiege.engine

import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.marian1x.agesofsiege.core.World
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** A single soft cloud layer. The mask stores the previous and current fog at each cell center. */
internal class RealmMist(private val renderer: Renderer3D, cellSize: Float) {
    companion object {
        const val HEIGHT = 3.35f
        private const val FEATHER = 10f
        private const val REVEAL_SECONDS = 0.65f
    }

    private val width = World.W * cellSize
    private val depth = World.H * cellSize
    private val material = renderer.compile(Shaders.REALM_MIST)
    private val mask = Texture.Builder().width(World.W).height(World.H).levels(1)
        .format(Texture.InternalFormat.RG8).sampler(Texture.Sampler.SAMPLER_2D).build(renderer.engine)
    private val instance = renderer.instance(material).apply {
        setParameter("extent", width, depth)
        setParameter("reveal", 1f)
        setParameter("visibility", mask, TextureSampler(TextureSampler.MinFilter.LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE))
    }
    private val mesh = renderer.upload(MeshBuilder().apply {
        quad(
            V3(-FEATHER, HEIGHT, -FEATHER), V3(-FEATHER, HEIGHT, depth + FEATHER),
            V3(width + FEATHER, HEIGHT, depth + FEATHER), V3(width + FEATHER, HEIGHT, -FEATHER),
            0xFFFFFF,
        )
    })
    private val entity = renderer.createRenderable(mesh, instance, shadows = false).also {
        renderer.realmScene.addEntity(it)
    }
    private var world: World? = null
    private var progress = 1f
    private val before = IntArray(World.W * World.H)
    private val known = BooleanArray(before.size)

    fun update(next: World, dt: Float) {
        if (world !== next || !known.contentEquals(next.explored)) {
            val sameWorld = world === next
            val pixels = ByteBuffer.allocateDirect(known.size * 2)
            for (i in known.indices) {
                val previous = if (known[i]) 0 else 255
                known[i] = next.explored[i]
                val target = if (known[i]) 0 else 255
                before[i] = if (sameWorld) (before[i] + (previous - before[i]) * progress).roundToInt() else target
                pixels.put(before[i].toByte()).put(target.toByte())
            }
            pixels.flip()
            mask.setImage(renderer.engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RG, Texture.Type.UBYTE))
            world = next
            progress = if (sameWorld) 0f else 1f
            instance.setParameter("reveal", progress)
        }
        if (progress < 1f) {
            progress = (progress + dt / REVEAL_SECONDS).coerceAtMost(1f)
            instance.setParameter("reveal", progress)
        }
    }

    fun destroy() {
        renderer.destroyEntity(entity)
        renderer.destroyMesh(mesh)
        renderer.engine.destroyTexture(mask)
    }
}
