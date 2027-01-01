package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Marks on the ground that make the battlefield read better: soft contact shadows under every raider, soldier
 * and building, and scorch marks that linger after explosions and fade away. Everything is pooled.
 */
internal class GroundMarks(private val r3d: Renderer3D) {
    private val shadowMesh = r3d.upload(MeshBuilder().apply { softDisc(this) })
    private val splatMesh = r3d.upload(MeshBuilder().apply { splat(this) })

    /** Blobs of one shape, shown for the frames in which they are asked for. */
    private inner class Pool(val mesh: com.marian1x.agesofsiege.engine.Mesh, val mi: com.google.android.filament.MaterialInstance) {
        private val entities = ArrayList<Int>()
        private val shown = ArrayList<Boolean>()
        private var used = 0

        fun begin() {
            used = 0
        }

        fun put(x: Float, z: Float, size: Float, y: Float = 0f) {
            if (used == entities.size) {
                entities += r3d.createRenderable(mesh, mi, shadows = false).also { r3d.setPriority(it, 2) }
                shown += false
            }
            if (!shown[used]) {
                r3d.scene.addEntity(entities[used])
                shown[used] = true
            }
            r3d.setTransform(entities[used++], x, y, z, scale = size, sy = 1f)
        }

        fun end() {
            for (i in used until entities.size) if (shown[i]) {
                r3d.scene.remove(entities[i])
                shown[i] = false
            }
        }
    }

    /** Friend and foe stand on shadows of a different color: blue and red, dark enough to stay shadows. */
    private val friends = Pool(shadowMesh, r3d.litInstance(0x0A2A78, r3d.decalMaterial, 0.72f))
    private val foes = Pool(shadowMesh, r3d.litInstance(0x86100A, r3d.decalMaterial, 0.74f))
    private val buildings = Pool(r3d.upload(MeshBuilder().apply { softBlock(this) }), r3d.litInstance(0x0A0A14, r3d.decalMaterial, 0.8f))

    private class Scorch(val entity: Int, val mi: com.google.android.filament.MaterialInstance) {
        var life = 0f
        var maxLife = 1f
        var alpha = 0f
        var inScene = false
    }

    private val scorches = ArrayList<Scorch>()
    private var nextScorch = 0
    private val rnd = Random(7)

    /** Call once per frame before [shadow] and [footprint]. */
    fun beginShadows() {
        friends.begin()
        foes.begin()
        buildings.begin()
    }

    /** A soft dark blob under a unit at ([x], [z]) with [radius] (smaller for fliers), who fights for the player or against. */
    fun shadow(x: Float, z: Float, radius: Float, friend: Boolean) = (if (friend) friends else foes).put(x, z, radius * 1.12f)

    /** Soft shade around the foot of a building [size] tiles wide; it lies below the pavement the building may stand on. */
    fun footprint(x: Float, z: Float, size: Float) = buildings.put(x, z, size / 2f, 0.014f - Y)

    /** Hides the shadows not used this frame. */
    fun endShadows() {
        friends.end()
        foes.end()
        buildings.end()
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
        beginShadows()
        endShadows()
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

        /** A rounded square, dark up to the edge of the tile and fading outside it. */
        private fun softBlock(b: MeshBuilder) {
            val n = 32
            fun p(i: Int, r: Float): Pair<Float, Float> {
                val a = (i + 0.5f) * 6.2832f / n
                val c = cos(a); val s = sin(a)
                // Superellipse: between a circle and the square footprint.
                val k = r / Math.pow((c * c * c * c + s * s * s * s).toDouble(), 0.25).toFloat()
                return c * k to s * k
            }
            fun band(r0: Float, r1: Float, c0: Int, c1: Int) {
                for (i in 0 until n) {
                    val (ax, az) = p(i, r0); val (bx, bz) = p(i + 1, r0)
                    val (cx, cz) = p(i, r1); val (dx, dz) = p(i + 1, r1)
                    b.triUp(ax, Y, az, bx, Y, bz, dx, Y, dz, c0, c0, c1)
                    b.triUp(ax, Y, az, dx, Y, dz, cx, Y, cz, c0, c1, c1)
                }
            }
            band(0.001f, 0.86f, 0xFFFFFF, 0xFFFFFF)
            band(0.86f, 1.08f, 0xFFFFFF, 0xB4B4B4)
            band(1.08f, 1.3f, 0xB4B4B4, 0x484848)
            band(1.3f, 1.62f, 0x484848, 0x000000)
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
