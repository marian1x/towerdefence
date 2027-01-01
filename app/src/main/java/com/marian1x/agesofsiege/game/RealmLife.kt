package com.marian1x.agesofsiege.game

import com.google.android.filament.MaterialInstance
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.RealmGround
import com.marian1x.agesofsiege.engine.Renderer3D
import com.marian1x.agesofsiege.engine.V3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** What moves on the map without any orders: wagons on the roads, ships around the coast, birds and windmills. */
internal class RealmLife(private val r3d: Renderer3D) {
    private companion object {
        const val WAGONS = 9
        const val SHIPS = 5
        const val FLOCKS = 4
        const val BIRDS = 5
    }

    private val mi: MaterialInstance = r3d.litInstance(0xFFFFFF, r3d.neonMaterial)
    private val rnd = Random(77)

    private class Wagon(val entity: Int) {
        var road: RealmLand.Line? = null
        var at = 0f
        var step = 1
        var rest = 0f
    }

    private class Ship(val entity: Int, var s: Float, val speed: Float)
    private class Flock(val birds: IntArray, var x: Float, var z: Float, var dir: Float, val t: Float)

    private val wagonMeshes = HashMap<Boolean, Mesh>()
    private val shipMeshes = HashMap<Boolean, Mesh>()
    private val birdMesh by lazy { r3d.upload(MeshBuilder().apply { bird() }) }
    private val sailMesh by lazy { r3d.upload(MeshBuilder().apply { sails() }) }

    private val wagons = ArrayList<Wagon>()
    private val ships = ArrayList<Ship>()
    private val flocks = ArrayList<Flock>()
    private val sails = ArrayList<Pair<Int, FloatArray>>()
    private var engines = false
    private var land: RealmLand? = null
    private var time = 0f

    private fun entity(mesh: Mesh) = r3d.createRenderable(mesh, mi, shadows = false).also { r3d.realmScene.addEntity(it) }

    /** Moves in to another [land]; [mills] are its windmills. */
    fun settle(land: RealmLand, mills: List<FloatArray>, era: Era) {
        clear()
        this.land = land
        engines = era >= Era.INDUSTRIAL
        val wagon = wagonMeshes.getOrPut(engines) { r3d.upload(MeshBuilder().apply { if (engines) truck() else cart() }) }
        val ship = shipMeshes.getOrPut(engines) { r3d.upload(MeshBuilder().apply { if (engines) steamer() else sailor() }) }
        if (land.roads.isNotEmpty()) repeat(WAGONS) { wagons += Wagon(entity(wagon)).also { w -> start(w, land, anywhere = true) } }
        repeat(SHIPS) { ships += Ship(entity(ship), it / SHIPS.toFloat() + rnd.nextFloat() * 0.1f, (if (it % 2 == 0) 1f else -1f) * (0.45f + rnd.nextFloat() * 0.25f)) }
        repeat(FLOCKS) { flocks += Flock(IntArray(BIRDS) { entity(birdMesh) }, rnd.nextFloat() * RealmLand.WIDE, rnd.nextFloat() * RealmLand.DEEP, rnd.nextFloat() * 6.28f, rnd.nextFloat() * 9f) }
        for (m in mills) sails += entity(sailMesh) to m
    }

    fun clear() {
        wagons.forEach { r3d.destroyEntity(it.entity) }
        ships.forEach { r3d.destroyEntity(it.entity) }
        flocks.forEach { f -> f.birds.forEach(r3d::destroyEntity) }
        sails.forEach { r3d.destroyEntity(it.first) }
        wagons.clear(); ships.clear(); flocks.clear(); sails.clear()
        land = null
    }

    /** [era] of the player: with the steam engine come other wagons and ships. */
    fun update(dt: Float, era: Era, mills: List<FloatArray>) {
        val land = land ?: return
        if (engines != (era >= Era.INDUSTRIAL)) settle(land, mills, era)
        time += dt
        for (w in wagons) drive(w, land, dt)
        for (s in ships) {
            val length = 2 * (RealmLand.WIDE + RealmLand.DEEP)
            s.s += s.speed * dt / length
            val a = land.seaLane(s.s)
            val b = land.seaLane(s.s + 0.004f * if (s.speed > 0) 1 else -1)
            r3d.setTransform(
                s.entity, a[0], RealmGround.WATER_Y - 0.02f + 0.02f * sin(time * 1.6f + s.s * 90f), a[1],
                yaw = atan2(b[0] - a[0], b[1] - a[1]), scale = 1.15f, pitch = 0.035f * sin(time * 1.2f + s.s * 70f),
            )
        }
        for (f in flocks) fly(f, dt)
        for ((e, m) in sails) {
            // The transform has no roll: the sails turn inside the mesh plane by their own matrix.
            r3d.setRoll(e, m[0], m[1], m[2], time * 0.9f + m[0])
        }
    }

    private fun start(w: Wagon, land: RealmLand, anywhere: Boolean) {
        val road = land.roads[rnd.nextInt(land.roads.size)]
        w.road = road
        w.step = if (rnd.nextBoolean()) 1 else -1
        w.at = if (anywhere) rnd.nextFloat() * (road.points.size - 1) else if (w.step > 0) 0f else road.points.size - 1f
        w.rest = if (anywhere) 0f else 2f + rnd.nextFloat() * 5f
    }

    private fun drive(w: Wagon, land: RealmLand, dt: Float) {
        val road = w.road ?: return
        val last = road.points.size - 1
        if (w.rest > 0f) {
            w.rest -= dt
            r3d.setTransform(w.entity, 0f, -30f, 0f, scale = 0.01f)
            return
        }
        val i = w.at.toInt().coerceIn(0, last - 1)
        val a = road.points[i]
        val b = road.points[i + 1]
        val dx = b[0] - a[0]
        val dz = b[1] - a[1]
        val len = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
        w.at += w.step * dt * (if (engines) 0.75f else 0.42f) / len
        if (w.at <= 0f || w.at >= last) { start(w, land, anywhere = false); return }
        val t = w.at - i
        // Keep to the right, grow out of the gate and shrink into it.
        val side = 0.055f * w.step
        val x = a[0] + dx * t - dz / len * side
        val z = a[1] + dz * t + dx / len * side
        val size = minOf(1f, w.at / 3f, (last - w.at) / 3f).coerceAtLeast(0.05f)
        val bridge = land.bridges.any { (it[0] - x) * (it[0] - x) + (it[1] - z) * (it[1] - z) < 0.09f }
        r3d.setTransform(w.entity, x, land.heightAt(x, z) + if (bridge) 0.16f else 0.01f, z, yaw = atan2(dx * w.step, dz * w.step), scale = 0.9f * size)
    }

    private fun fly(f: Flock, dt: Float) {
        f.dir += sin(time * 0.21f + f.t) * 0.25f * dt
        // Turn back before the open sea.
        val cx = RealmLand.WIDE / 2 - f.x
        val cz = RealmLand.DEEP / 2 - f.z
        if (kotlin.math.abs(cx) > RealmLand.WIDE * 0.55f || kotlin.math.abs(cz) > RealmLand.DEEP * 0.6f) {
            val want = atan2(cx, cz)
            var d = want - f.dir
            while (d > 3.1416f) d -= 6.2832f
            while (d < -3.1416f) d += 6.2832f
            f.dir += d * dt * 0.8f
        }
        f.x += sin(f.dir) * 1.5f * dt
        f.z += cos(f.dir) * 1.5f * dt
        f.birds.forEachIndexed { k, e ->
            val row = (k + 1) / 2
            val side = if (k % 2 == 0) 1f else -1f
            val ox = side * row * 0.34f
            val oz = -row * 0.32f
            val x = f.x + cos(f.dir) * ox + sin(f.dir) * oz
            val z = f.z - sin(f.dir) * ox + cos(f.dir) * oz
            val flap = sin(time * 7f + k * 0.9f + f.t)
            r3d.setTransform(e, x, 3.1f + 0.15f * sin(time * 0.8f + f.t + k), z, yaw = f.dir, scale = 0.62f, sy = 0.62f * (0.35f + flap))
        }
    }

    fun destroy() {
        clear()
        (wagonMeshes.values + shipMeshes.values).forEach(r3d::destroyMesh)
        wagonMeshes.clear()
        shipMeshes.clear()
    }

    // ------------------------------------------------------------------ shapes, all looking to +z

    private fun MeshBuilder.wheel(x: Float, z: Float, r: Float, color: Int) = push {
        translate(x, r, z)
        rotateZ(1.5708f)
        prism(8, r, r, -0.012f, 0.012f, color, 0x8A6844)
    }

    /** A covered wagon with its horse. */
    private fun MeshBuilder.cart() {
        cbox(0.12f, 0.24f, 0.05f, 0.09f, 0x8A5A32)
        push { translate(0f, 0.09f, 0f); rotateX(1.5708f); prism(8, 0.068f, 0.068f, -0.11f, 0.11f, 0xF6F0E0, 0xD8CCB0) }
        for (s in intArrayOf(-1, 1)) { wheel(s * 0.07f, 0.07f, 0.045f, 0x4A3220); wheel(s * 0.07f, -0.07f, 0.045f, 0x4A3220) }
        box(-0.03f, 0.07f, 0.2f, 0.03f, 0.13f, 0.34f, 0x7A4E2E)
        box(-0.02f, 0.11f, 0.32f, 0.02f, 0.19f, 0.37f, 0x6A4226)
        box(-0.018f, 0.15f, 0.36f, 0.018f, 0.185f, 0.42f, 0x7A4E2E)
        for (s in intArrayOf(-1, 1)) for (z in floatArrayOf(0.215f, 0.325f)) box(s * 0.02f - 0.008f, 0f, z - 0.008f, s * 0.02f + 0.008f, 0.07f, z + 0.008f, 0x4E3220)
        box(-0.006f, 0.08f, 0.1f, 0.006f, 0.09f, 0.22f, 0x5E3E22)
    }

    private fun MeshBuilder.truck() {
        cbox(0.13f, 0.34f, 0.045f, 0.075f, 0x3A414E)
        box(-0.065f, 0.07f, -0.17f, 0.065f, 0.2f, 0.05f, 0xDCE2EA, 0xF4F6FA)
        box(-0.06f, 0.07f, 0.06f, 0.06f, 0.17f, 0.16f, 0xC8503C)
        box(-0.052f, 0.115f, 0.155f, 0.052f, 0.16f, 0.168f, 0x6AB4DC)
        for (s in intArrayOf(-1, 1)) { box(s * 0.04f - 0.012f, 0.08f, 0.16f, s * 0.04f + 0.012f, 0.1f, 0.17f, MeshBuilder.neon(0xFFF0B0)); wheel(s * 0.066f, 0.1f, 0.036f, 0x22262E); wheel(s * 0.066f, -0.11f, 0.036f, 0x22262E) }
    }

    private fun MeshBuilder.hull(w: Float, l: Float, h: Float, color: Int, deck: Int) {
        val n = 7
        fun half(t: Float) = w * (1f - kotlin.math.abs(2f * t - 0.85f).let { it * it * it } * 0.62f).coerceAtLeast(0.06f)
        fun rise(t: Float) = h + 0.05f * (2f * t - 1f) * (2f * t - 1f)
        for (i in 0 until n) {
            val t0 = i / n.toFloat()
            val t1 = (i + 1) / n.toFloat()
            val z0 = (t0 - 0.5f) * l
            val z1 = (t1 - 0.5f) * l
            for (s in intArrayOf(-1, 1)) {
                quad(V3(s * half(t0) * 0.6f, 0f, z0), V3(s * half(t1) * 0.6f, 0f, z1), V3(s * half(t1), rise(t1), z1), V3(s * half(t0), rise(t0), z0), color)
            }
            quad(V3(-half(t0), rise(t0) - 0.02f, z0), V3(-half(t1), rise(t1) - 0.02f, z1), V3(half(t1), rise(t1) - 0.02f, z1), V3(half(t0), rise(t0) - 0.02f, z0), deck)
        }
        for (e in intArrayOf(0, 1)) {
            val t = e.toFloat()
            val z = (t - 0.5f) * l
            quad(V3(-half(t) * 0.6f, 0f, z), V3(half(t) * 0.6f, 0f, z), V3(half(t), rise(t), z), V3(-half(t), rise(t), z), color)
        }
    }

    private fun MeshBuilder.sailor() {
        hull(0.17f, 0.95f, 0.17f, 0x8A5530, 0xC89A62)
        fun mast(z: Float, h: Float, w: Float) {
            push { translate(0f, 0f, z); prism(5, 0.018f, 0.012f, 0.1f, h, 0x6A4628) }
            // A sail full of wind.
            val n = 5
            for (i in 0 until n) {
                val a = i / n.toFloat()
                val b = (i + 1) / n.toFloat()
                fun p(t: Float, side: Int): V3 = V3(side * w * (0.8f + 0.2f * t), h * (0.94f - 0.62f * t), z + 0.03f + 0.11f * sin(t * 3.1416f))
                val f = V3(0f, 0.5f, 1f).normalized()
                val c0 = if (i == 2) 0x3E6CC4 else 0xFAF4E6
                triN(p(a, -1), p(a, 1), p(b, 1), f, f, f, c0, c0, c0)
                triN(p(a, -1), p(b, 1), p(b, -1), f, f, f, c0, c0, c0)
                triN(p(a, -1), p(a, 1), p(b, 1), f * -1f, f * -1f, f * -1f, c0, c0, c0)
                triN(p(a, -1), p(b, 1), p(b, -1), f * -1f, f * -1f, f * -1f, c0, c0, c0)
            }
        }
        mast(0.14f, 0.78f, 0.22f)
        mast(-0.2f, 0.62f, 0.17f)
        box(-0.1f, 0.16f, -0.46f, 0.1f, 0.29f, -0.3f, 0x9A6238, 0xC89A62)
    }

    private fun MeshBuilder.steamer() {
        hull(0.16f, 1.1f, 0.17f, 0x39425A, 0xC6B08C)
        box(-0.1f, 0.15f, -0.34f, 0.1f, 0.3f, 0.12f, 0xF2F4F8, 0xDCE2EA)
        box(-0.07f, 0.3f, -0.1f, 0.07f, 0.39f, 0.08f, 0xF2F4F8, 0xDCE2EA)
        box(-0.072f, 0.325f, 0.08f, 0.072f, 0.365f, 0.088f, MeshBuilder.dim(0xFFE2A0))
        for (z in floatArrayOf(-0.27f, -0.17f)) push { translate(0f, 0f, z); prism(8, 0.042f, 0.038f, 0.3f, 0.52f, 0xC8503C, 0x22262E) }
        for (i in 0..2) box(-0.07f, 0.17f, 0.18f + i * 0.09f, 0.07f, 0.24f, 0.25f + i * 0.09f, intArrayOf(0xC8503C, 0x3E7CC4, 0xE0A83C)[i])
    }

    private fun MeshBuilder.bird() {
        val up = V3(0f, 1f, 0f)
        val dark = 0xF4F6FA
        for (s in intArrayOf(-1, 1)) {
            val root = V3(0f, 0f, 0.07f)
            val tail = V3(0f, 0f, -0.07f)
            val mid = V3(s * 0.15f, 0.09f, 0.03f)
            val tip = V3(s * 0.3f, 0.05f, -0.05f)
            for (n in arrayOf(up, up * -1f)) {
                triN(root, tail, mid, n, n, n, dark, dark, dark)
                triN(tail, mid, tip, n, n, n, dark, dark, 0x3A4250)
            }
        }
        cone(4, 0.02f, 0f, 0.02f, dark)
    }

    private fun MeshBuilder.sails() {
        for (k in 0..3) push {
            rotateZ(k * 1.5708f)
            box(-0.008f, 0f, -0.005f, 0.008f, 0.36f, 0.005f, 0x6A4628)
            quad(V3(0.008f, 0.07f, 0.004f), V3(0.085f, 0.07f, 0.004f), V3(0.085f, 0.35f, 0.004f), V3(0.008f, 0.35f, 0.004f), 0xFAF4E6)
        }
        prism(6, 0.022f, 0.022f, -0.01f, 0.01f, 0x6A4628)
    }
}
