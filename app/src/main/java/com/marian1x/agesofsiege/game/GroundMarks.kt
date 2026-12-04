package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Marks on the ground that make the battlefield read better: soft contact shadows under every raider and
 * soldier, and scorch marks that linger after explosions and fade away. Everything is pooled.
 */
internal class GroundMarks(private val r3d: Renderer3D) {
    private val shadowMesh = r3d.upload(MeshBuilder().apply { softDisc(this) })
    private val splatMesh = r3d.upload(MeshBuilder().apply { splat(this) })
    private val shadowMi = r3d.litInstance(0x000000, r3d.decalMaterial, 0.45f)

    private val shadows = ArrayList<Int>()
    private val shadowInScene = ArrayList<Boolean>()
    private var used = 0

    private class Scorch(val entity: Int, val mi: com.google.android.filament.MaterialInstance) {
        var life = 0f
        var maxLife = 1f
        var alpha = 0f
        var inScene = false
    }

    private val scorches = ArrayList<Scorch>()
    private var nextScorch = 0
    private val rnd = Random(7)

    /** Call once per frame before [shadow]. */
    fun beginShadows() {
        used = 0
    }

    /** A soft dark blob under a unit at ([x], [z]) with [radius] (smaller and lighter for fliers). */
    fun shadow(x: Float, z: Float, radius: Float) {
        if (used == shadows.size) {
            val e = r3d.createRenderable(shadowMesh, shadowMi, shadows = false)
            r3d.setPriority(e, 2)
            shadows += e
            shadowInScene += false
        }
        val e = shadows[used]
        if (!shadowInScene[used]) {
            r3d.scene.addEntity(e)
            shadowInScene[used] = true
        }
        r3d.setTransform(e, x, 0f, z, scale = radius, sy = 1f)
        used++
    }

    /** Hides the shadows not used this frame. */
    fun endShadows() {
        for (i in used until shadows.size) {
            if (shadowInScene[i]) {
                r3d.scene.remove(shadows[i])
                shadowInScene[i] = false
            }
        }
    }

    /** A burn mark at an explosion ([radius] in tiles); it fades out over [seconds]. */
    fun scorch(x: Float, z: Float, radius: Float, seconds: Float = 7f, darkness: Float = 0.55f) {
        if (scorches.size < MAX_SCORCH) {
            val mi = r3d.litInstance(0x1A120C, r3d.decalMaterial, 0f)
            val e = r3d.createRenderable(splatMesh, mi, shadows = false)
            r3d.setPriority(e, 1)
            scorches += Scorch(e, mi)
        }
        val s = scorches[nextScorch % scorches.size]
        nextScorch++
        if (!s.inScene) {
            r3d.scene.addEntity(s.entity)
            s.inScene = true
        }
        s.life = seconds
        s.maxLife = seconds
        s.alpha = darkness
        r3d.setTransform(s.entity, x, 0f, z, yaw = rnd.nextFloat() * 6.283f, scale = radius.coerceIn(0.35f, 2.2f), sy = 1f)
        r3d.setTint(s.mi, 0x1A120C, darkness)
    }

    fun update(dt: Float) {
        for (s in scorches) {
            if (!s.inScene) continue
            s.life -= dt
            if (s.life <= 0f) {
                r3d.scene.remove(s.entity)
                s.inScene = false
                continue
            }
            // Hold, then fade over the last 40%.
            val f = (s.life / (s.maxLife * 0.4f)).coerceIn(0f, 1f)
            r3d.setTint(s.mi, 0x1A120C, s.alpha * f)
        }
    }

    fun clear() {
        for (i in shadows.indices) if (shadowInScene[i]) {
            r3d.scene.remove(shadows[i])
            shadowInScene[i] = false
        }
        for (s in scorches) if (s.inScene) {
            r3d.scene.remove(s.entity)
            s.inScene = false
        }
    }

    companion object {
        private const val MAX_SCORCH = 18
        private const val Y = 0.036f

        /** A disc whose rim fades (two rings: dark core, lighter skirt via vertex color). */
        private fun softDisc(b: MeshBuilder) {
            val n = 18
            for (i in 0 until n) {
                val a0 = i * 6.2832f / n
                val a1 = (i + 1) * 6.2832f / n
                val c0 = cos(a0); val s0 = sin(a0); val c1 = cos(a1); val s1 = sin(a1)
                // Vertex red = opacity (decal material): solid core, rim fading to nothing.
                b.triUp(0f, Y, 0f, c1 * 0.55f, Y, s1 * 0.55f, c0 * 0.55f, Y, s0 * 0.55f, 0xFFFFFF, 0xE0E0E0, 0xE0E0E0)
                b.triUp(c0 * 0.55f, Y, s0 * 0.55f, c1 * 0.55f, Y, s1 * 0.55f, c1, Y, s1, 0xE0E0E0, 0xE0E0E0, 0x000000)
                b.triUp(c0 * 0.55f, Y, s0 * 0.55f, c1, Y, s1, c0, Y, s0, 0xE0E0E0, 0x000000, 0x000000)
            }
        }

        /** A ragged burn splat with darker center. */
        private fun splat(b: MeshBuilder) {
            val n = 22
            val r = Random(11)
            val radii = FloatArray(n) { 0.62f + r.nextFloat() * 0.4f }
            for (i in 0 until n) {
                val j = (i + 1) % n
                val a0 = i * 6.2832f / n
                val a1 = (i + 1) * 6.2832f / n
                b.triUp(
                    0f, Y + 0.002f, 0f,
                    cos(a1) * radii[j], Y + 0.002f, sin(a1) * radii[j],
                    cos(a0) * radii[i], Y + 0.002f, sin(a0) * radii[i],
                    0xFFFFFF, 0x000000, 0x000000,
                )
            }
        }
    }
}
