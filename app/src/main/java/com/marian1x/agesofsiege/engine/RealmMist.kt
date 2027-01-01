package com.marian1x.agesofsiege.engine

import com.google.android.filament.Material
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.filamat.MaterialBuilder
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
    private val material = buildMaterial()
    private val mask = Texture.Builder().width(World.W).height(World.H).levels(1)
        .format(Texture.InternalFormat.RG8).sampler(Texture.Sampler.SAMPLER_2D).build(renderer.engine)
    private val instance = material.createInstance().apply {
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

    private fun buildMaterial(): Material {
        MaterialBuilder.init()
        return try {
            renderer.compile(
                MaterialBuilder().name("realmMist")
                    .samplerParameter(
                        MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT,
                        MaterialBuilder.ParameterPrecision.MEDIUM, "visibility",
                    )
                    .uniformParameter(MaterialBuilder.UniformType.FLOAT2, "extent")
                    .uniformParameter(MaterialBuilder.UniformType.FLOAT, "reveal")
                    .shading(MaterialBuilder.Shading.UNLIT)
                    .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
                    .depthWrite(false)
                    .material(
                        """
                        float mistHash(vec2 p) {
                            vec3 q = fract(vec3(p.xyx) * 0.1031);
                            q += dot(q, q.yzx + 33.33);
                            return fract((q.x + q.y) * q.z);
                        }

                        float mistNoise(vec2 p) {
                            vec2 i = floor(p);
                            vec2 f = fract(p);
                            vec2 w = f * f * (3.0 - 2.0 * f);
                            float a = mix(mistHash(i), mistHash(i + vec2(1.0, 0.0)), w.x);
                            float b = mix(mistHash(i + vec2(0.0, 1.0)), mistHash(i + 1.0), w.x);
                            return mix(a, b, w.y);
                        }

                        void material(inout MaterialInputs material) {
                            prepareMaterial(material);
                            highp vec2 p = getUserWorldPosition().xz;
                            vec2 limits = materialParams.extent;
                            vec2 mask = texture(materialParams_visibility, p / limits).rg;
                            float cover = mix(mask.x, mask.y, materialParams.reveal);
                            highp float t = getUserTime().x;
                            vec2 drift = vec2(0.22, -0.15) * t;
                            float broad = mistNoise((p + drift) * vec2(0.12, 0.17));
                            float wisps = mistNoise((p - drift * 0.6) * vec2(0.32, 0.43));
                            float cloud = mix(broad, wisps, 0.32);
                            float distOutside = max(max(-p.x, p.x - limits.x), max(-p.y, p.y - limits.y));
                            // The open sea has no secrets: only the coast lies in the mist.
                            float border = 1.0 - smoothstep(1.0, 7.0, distOutside + (cloud - 0.5) * 5.0);
                            float feathered = cover + (cloud - 0.5) * 0.55 * cover * (1.0 - cover);
                            float alpha = smoothstep(0.06, 0.96, feathered) * mix(0.85, 0.97, cloud) * border;
                            vec3 cloudColor = mix(vec3(0.25, 0.36, 0.48), vec3(0.70, 0.82, 0.87), smoothstep(0.12, 0.89, cloud));
                            material.baseColor = vec4(cloudColor * alpha, alpha);
                        }
                        """.trimIndent(),
                    ),
            )
        } finally {
            MaterialBuilder.shutdown()
        }
    }

    fun destroy() {
        renderer.destroyEntity(entity)
        renderer.destroyMesh(mesh)
        renderer.engine.destroyMaterialInstance(instance)
        renderer.engine.destroyMaterial(material)
        renderer.engine.destroyTexture(mask)
    }
}
