package com.marian1x.agesofsiege.game

import com.google.android.filament.MaterialInstance
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Pooled low-poly particle & ground shockwave system: sparks, dust, debris, coins and impact rings. */
class Fx(private val r: Renderer3D, private val cube: Mesh, private val puff: Mesh, private val spark: Mesh, private val ringMesh: Mesh) {
    private class P(val entity: Int, val mi: MaterialInstance, val glow: Boolean) {
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vy = 0f; var vz = 0f
        var life = 0f; var maxLife = 1f
        var size = 0.1f
        var gravity = 9f
        var spin = 0f
        var grow = false
        var active = false
    }

    private class Wave(val entity: Int, val mi: MaterialInstance) {
        var x = 0f; var y = 0.04f; var z = 0f
        var maxRadius = 1.5f
        var color = 0xFFFFFF
        var life = 0f; var maxLife = 0.4f
        var active = false
    }

    private val litPool = ArrayList<P>()
    /** Smoke, dust, snow and steam: soft round puffs. */
    private val puffPool = ArrayList<P>()
    private val glowPool = ArrayList<P>()
    private val wavePool = ArrayList<Wave>()
    private val rnd = Random(11)

    init {
        repeat(110) { litPool += make(false, cube) }
        repeat(90) { puffPool += make(false, puff) }
        repeat(150) { glowPool += make(true, spark) }
        repeat(24) {
            val mi = r.litInstance(0xFFFFFF, r.ghostMaterial, 0.75f)
            val e = r.createRenderable(ringMesh, mi, shadows = false)
            r.setTransform(e, 0f, -50f, 0f, scale = 0f)
            r.scene.addEntity(e)
            wavePool += Wave(e, mi)
        }
    }

    private fun make(glow: Boolean, mesh: Mesh): P {
        val mi = r.litInstance(0xFFFFFF, if (glow) r.glowMaterial else r.litMaterial)
        // Particles never cast shadows (saves shadow-pass draw calls) and stay permanently attached
        // to the scene parked at scale 0 when inactive (avoids per-spawn scene.addEntity/remove churn).
        val e = r.createRenderable(mesh, mi, shadows = false)
        r.setTransform(e, 0f, -50f, 0f, scale = 0f)
        r.scene.addEntity(e)
        return P(e, mi, glow)
    }

    private fun take(glow: Boolean, soft: Boolean = false): P? {
        val pool = if (glow) glowPool else if (soft) puffPool else litPool
        val p = pool.firstOrNull { !it.active } ?: return null
        p.active = true
        return p
    }

    /** Expanding ground shockwave ring (explosions, frost splash, heals, upgrades, boss slams). */
    fun shockwave(x: Float, z: Float, maxRadius: Float, color: Int, life: Float = 0.42f, y: Float = 0.05f) {
        val w = wavePool.firstOrNull { !it.active } ?: return
        w.active = true
        w.x = x; w.y = y; w.z = z
        w.maxRadius = maxRadius.coerceAtLeast(0.4f)
        w.color = color
        w.maxLife = life; w.life = life
        r.setTint(w.mi, color, 0.85f)
        r.setTransform(w.entity, x, y, z, scale = 0.15f)
    }

    fun burst(
        x: Float, y: Float, z: Float, count: Int, color: Int, glow: Boolean = false,
        speed: Float = 2.5f, up: Float = 2.5f, size: Float = 0.09f, life: Float = 0.6f, gravity: Float = 9f,
        glowIntensity: Float = 1f,
        /** Smoke puffs grow and drift instead of shrinking. */
        grow: Boolean = false,
    ) {
        repeat(count) {
            val p = take(glow, grow) ?: return
            val a = rnd.nextFloat() * 6.2832f
            val s = speed * (0.4f + rnd.nextFloat() * 0.6f)
            p.x = x; p.y = y; p.z = z
            p.vx = cos(a) * s; p.vz = sin(a) * s
            p.vy = up * (0.5f + rnd.nextFloat() * 0.7f)
            p.maxLife = life * (0.7f + rnd.nextFloat() * 0.6f)
            p.life = p.maxLife
            p.size = size * (0.7f + rnd.nextFloat() * 0.6f)
            p.gravity = gravity
            p.spin = rnd.nextFloat() * 6f
            p.grow = grow
            r.setTint(p.mi, varyColor(color))
            p.mi.setParameter("flash", glowIntensity - 1f)
            r.setTransform(p.entity, x, y, z, yaw = p.spin, scale = p.size)
        }
    }

    /** An expanding ring of sparks on the ground (upgrades, summons, enrage). */
    fun ring(x: Float, y: Float, z: Float, count: Int, color: Int, speed: Float = 2.6f, size: Float = 0.06f, life: Float = 0.55f, glowIntensity: Float = 2.5f) {
        for (i in 0 until count) {
            val p = take(true) ?: return
            val a = i * 6.2832f / count
            p.x = x + cos(a) * 0.2f; p.y = y; p.z = z + sin(a) * 0.2f
            p.vx = cos(a) * speed; p.vz = sin(a) * speed; p.vy = 0.4f
            p.maxLife = life; p.life = life
            p.size = size; p.gravity = 0f; p.spin = 0f; p.grow = false
            r.setTint(p.mi, color)
            p.mi.setParameter("flash", glowIntensity - 1f)
            r.setTransform(p.entity, p.x, p.y, p.z, scale = size)
        }
    }

    /** One still, glowing mote that fades out (projectile trails). */
    fun mote(x: Float, y: Float, z: Float, color: Int, size: Float = 0.035f, life: Float = 0.22f, glowIntensity: Float = 1.8f, rise: Float = 0f) {
        val p = take(true) ?: return
        p.x = x; p.y = y; p.z = z
        p.vx = 0f; p.vz = 0f; p.vy = rise
        p.maxLife = life; p.life = life
        p.size = size; p.gravity = 0f; p.spin = 0f; p.grow = false
        r.setTint(p.mi, color)
        p.mi.setParameter("flash", glowIntensity - 1f)
        r.setTransform(p.entity, x, y, z, scale = size)
    }

    /** Weather: drifting particles (snow, ash, embers, fireflies). */
    fun drift(x: Float, y: Float, z: Float, color: Int, glow: Boolean, vx: Float, vy: Float, vz: Float, size: Float, life: Float, glowIntensity: Float = 1f) {
        val p = take(glow) ?: return
        p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz
        p.maxLife = life; p.life = life
        p.size = size; p.gravity = 0f; p.spin = rnd.nextFloat() * 6f; p.grow = false
        r.setTint(p.mi, color)
        p.mi.setParameter("flash", glowIntensity - 1f)
        r.setTransform(p.entity, x, y, z, yaw = p.spin, scale = size)
    }

    /** Free sparks or puffs left (weather and marching dust stay polite when the battle needs them). */
    fun freeCount(glow: Boolean) = (if (glow) glowPool else puffPool).count { !it.active }

    private fun varyColor(c: Int): Int {
        val f = 0.85f + rnd.nextFloat() * 0.3f
        val rr = ((c shr 16 and 0xff) * f).toInt().coerceIn(0, 255)
        val gg = ((c shr 8 and 0xff) * f).toInt().coerceIn(0, 255)
        val bb = ((c and 0xff) * f).toInt().coerceIn(0, 255)
        return (rr shl 16) or (gg shl 8) or bb
    }

    fun update(dt: Float) {
        for (pool in arrayOf(litPool, puffPool, glowPool)) for (p in pool) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f || p.y < -0.5f) {
                p.active = false
                r.setTransform(p.entity, 0f, -50f, 0f, scale = 0f)
                continue
            }
            p.vy -= p.gravity * dt
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            if (p.y < 0.02f && !p.glow) {
                p.y = 0.02f; p.vy = -p.vy * 0.3f; p.vx *= 0.6f; p.vz *= 0.6f
            }
            val t = p.life / p.maxLife
            p.spin += dt * (if (p.grow) 0.8f else 5f)
            val s = if (p.grow) p.size * (0.5f + 1.3f * (1f - t)) * minOf(1f, t * 4f) else p.size * (0.3f + 0.7f * t)
            r.setTransform(p.entity, p.x, p.y, p.z, yaw = p.spin, scale = s, pitch = p.spin * 0.7f)
        }
        for (w in wavePool) {
            if (!w.active) continue
            w.life -= dt
            if (w.life <= 0f) {
                w.active = false
                r.setTransform(w.entity, 0f, -50f, 0f, scale = 0f)
                continue
            }
            val p = 1f - (w.life / w.maxLife).coerceIn(0f, 1f)
            val ease = 1f - (1f - p) * (1f - p)
            val rad = 0.15f + (w.maxRadius - 0.15f) * ease
            val alpha = (1f - p) * 0.82f
            r.setTint(w.mi, w.color, alpha)
            r.setTransform(w.entity, w.x, w.y, w.z, scale = rad)
        }
    }

    fun clear() {
        for (pool in arrayOf(litPool, puffPool, glowPool)) for (p in pool) if (p.active) {
            p.active = false
            r.setTransform(p.entity, 0f, -50f, 0f, scale = 0f)
        }
        for (w in wavePool) if (w.active) {
            w.active = false
            r.setTransform(w.entity, 0f, -50f, 0f, scale = 0f)
        }
    }
}

/** Floating combat text drawn by the Compose overlay. */
class FloatingText(val x: Float, var y: Float, val z: Float, val text: String, val color: Int, val big: Boolean = false) {
    var life = if (big) 1.6f else 0.9f
    val maxLife = life
}
