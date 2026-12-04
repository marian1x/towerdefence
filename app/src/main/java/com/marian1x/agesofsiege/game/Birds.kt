package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.random.Random

/**
 * Now and then a small V of birds crosses the sky above the battlefield, flapping, with their shadows
 * sweeping over the ground. Purely cosmetic (real time, not part of the simulation).
 */
internal class Birds(private val r3d: Renderer3D) {
    private class Bird(val entity: Int) {
        var ox = 0f
        var oz = 0f
        var phase = 0f
    }

    private val mesh = r3d.upload(MeshBuilder().apply { bird(this) })
    private val mi = r3d.litInstance(0xFFFFFF)
    private val flock = Array(FLOCK) { Bird(r3d.createRenderable(mesh, mi, shadows = true)) }
    private var shown = false
    private var timer = 8f
    private var active = false
    private var x = 0f
    private var z = 0f
    private var dx = 0f
    private var dz = 0f
    private var y = 4f
    private var t = 0f
    private val rnd = Random(3)

    /** Off at night and in places without sky life. */
    var enabled = true

    fun update(dt: Float, w: Float, h: Float) {
        if (dt <= 0f) return
        if (!active) {
            timer -= dt
            if (timer <= 0f && enabled) launch(w, h)
            return
        }
        t += dt
        x += dx * dt
        z += dz * dt
        val yaw = atan2(dx, dz)
        for (b in flock) {
            val flap = sin(t * 8.5f + b.phase)
            r3d.setTransform(
                b.entity, x + b.ox, y + sin(t * 1.3f + b.phase) * 0.18f, z + b.oz,
                yaw = yaw, scale = 0.42f, sy = 0.42f * flap,
            )
        }
        if (x < -14f || x > w + 14f || z < -14f || z > h + 14f) {
            hide()
            timer = 16f + rnd.nextFloat() * 22f
        }
    }

    private fun launch(w: Float, h: Float) {
        active = true
        t = 0f
        val leftToRight = rnd.nextBoolean()
        x = if (leftToRight) -12f else w + 12f
        z = 1f + rnd.nextFloat() * (h - 2f)
        val speed = 2.2f + rnd.nextFloat() * 0.8f
        dx = if (leftToRight) speed else -speed
        dz = (rnd.nextFloat() - 0.5f) * 1.2f
        y = 3.6f + rnd.nextFloat() * 1.4f
        val count = 3 + rnd.nextInt(FLOCK - 2)
        for ((i, b) in flock.withIndex()) {
            // V formation behind the leader, a little ragged.
            val rank = (i + 1) / 2
            val side = if (i % 2 == 0) 1f else -1f
            val back = rank * 0.55f
            b.ox = (if (leftToRight) -back else back) + (rnd.nextFloat() - 0.5f) * 0.15f
            b.oz = side * rank * 0.5f + (rnd.nextFloat() - 0.5f) * 0.15f
            b.phase = rnd.nextFloat() * 6.28f
            if (i < count) {
                r3d.scene.addEntity(b.entity)
            } else {
                r3d.scene.remove(b.entity)
            }
        }
        shown = true
    }

    private fun hide() {
        active = false
        if (shown) for (b in flock) r3d.scene.remove(b.entity)
        shown = false
    }

    fun reset() {
        hide()
        timer = 8f + rnd.nextFloat() * 10f
    }

    companion object {
        private const val FLOCK = 7

        /** A tiny gull: a body and two wings whose tips rise above it (the flap scales Y through zero). */
        private fun bird(b: MeshBuilder) = with(b) {
            box(-0.035f, -0.03f, -0.13f, 0.035f, 0.03f, 0.13f, 0xE9E6E0, 0xF4F2EE)
            box(-0.02f, -0.02f, 0.13f, 0.02f, 0.02f, 0.17f, 0xF0B43C) // beak
            for (side in floatArrayOf(-1f, 1f)) {
                tri(0f, 0f, -0.07f, 0f, 0f, 0.09f, side * 0.48f, 0.22f, -0.04f, 0xF2F0EC)
                tri(side * 0.48f, 0.22f, -0.04f, 0f, 0f, 0.09f, side * 0.62f, 0.12f, 0.06f, 0x3A3A40)
            }
        }
    }
}
