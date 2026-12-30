package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.engine.CyberArt
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.sin
import kotlin.random.Random

/** Flying cars that cross the Cyberpunk city on fixed lanes above the roofs. Purely cosmetic. */
internal class SkyTraffic(private val r3d: Renderer3D) {
    private class Car(val entity: Int) {
        /** Position across the lane, height, position along it and speed (the sign is the direction). */
        var lane = 0f
        var y = 0f
        var at = 0f
        var speed = 0f
        var alongX = true
        var phase = 0f
    }

    private val rnd = Random(17)
    private val mi by lazy { r3d.litInstance(0xFFFFFF, r3d.neonMaterial) }
    private val cars by lazy {
        intArrayOf(CyberArt.CYAN, CyberArt.MAGENTA, CyberArt.GOLD).map { color -> r3d.upload(MeshBuilder().apply { CyberArt.flyer(this, color) }) }
            .let { meshes -> List(COUNT) { Car(r3d.createRenderable(meshes[it % meshes.size], mi, shadows = false)) } }
    }
    private var shown = false
    private var time = 0f

    var enabled = false

    fun update(dt: Float, w: Float, h: Float) {
        if (enabled != shown) {
            shown = enabled
            for (car in cars) {
                if (enabled) {
                    dispatch(car, w, h, anywhere = true)
                    r3d.scene.addEntity(car.entity)
                } else r3d.scene.remove(car.entity)
            }
        }
        if (!shown || dt <= 0f) return
        time += dt
        for (car in cars) {
            car.at += car.speed * dt
            val end = (if (car.alongX) w else h) + REACH
            if (car.at < -REACH || car.at > end) dispatch(car, w, h, anywhere = false)
            val y = car.y + 0.12f * sin(time * 1.4f + car.phase)
            val forward = car.speed > 0f
            if (car.alongX) r3d.setTransform(car.entity, car.at, y, car.lane, yaw = if (forward) HALF_PI else -HALF_PI)
            else r3d.setTransform(car.entity, car.lane, y, car.at, yaw = if (forward) 0f else HALF_PI * 2f)
        }
    }

    private fun dispatch(car: Car, w: Float, h: Float, anywhere: Boolean) {
        car.alongX = rnd.nextFloat() < 0.7f
        val forward = rnd.nextBoolean()
        // Most lanes run behind the field or beside it; few cross the battle, high up.
        car.lane = when {
            car.alongX -> if (rnd.nextFloat() < 0.75f) -2.5f - rnd.nextFloat() * 9f else rnd.nextFloat() * h
            rnd.nextBoolean() -> -2f - rnd.nextFloat() * 7f
            else -> w + 1f + rnd.nextFloat() * 7f
        }
        car.y = 3.4f + rnd.nextFloat() * 2.6f + if (forward) 0.6f else 0f
        val length = if (car.alongX) w else h
        car.at = if (anywhere) -REACH + rnd.nextFloat() * (length + 2 * REACH) else if (forward) -REACH else length + REACH
        car.speed = (2.4f + rnd.nextFloat() * 2f) * if (forward) 1f else -1f
        car.phase = rnd.nextFloat() * 6f
    }

    private companion object {
        const val COUNT = 12
        const val REACH = 16f
        const val HALF_PI = (Math.PI / 2).toFloat()
    }
}
