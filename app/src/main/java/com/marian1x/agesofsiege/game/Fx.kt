package com.marian1x.agesofsiege.game

import com.google.android.filament.MaterialInstance
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Pooled low-poly particle & ground shockwave system: sparks, dust, debris, coins and impact rings. */
class Fx(private val r: Renderer3D, private val cube: Mesh, private val puff: Mesh, private val spark: Mesh, private val ringMesh: Mesh) {
    private class P(val entity: Int, val mi: MaterialInstance, val glow: Boolean, val vapor: Boolean) {
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vy = 0f; var vz = 0f
        var life = 0f; var maxLife = 1f
        var size = 0.1f
        var gravity = 9f
        var spin = 0f
        var grow = false
        var active = false
        /** Air resistance: dust rolls out fast and then hangs. */
        var drag = 0f
        /** Rubble keeps its size until the last moment, and lies still once it has come to rest. */
        var solid = false
        /** Color of a cloud. */
        var color = 0xFFFFFF
        /** Flatness of a piece of rubble. */
        var flat = 1f
        /** A ball of fire: white hot, then this color, then dark. -1 = the color stays. */
        var fire = -1
        /** Seconds until the next puff of smoke behind a burning fragment; below zero = no trail. */
        var trail = -1f

        fun plain() {
            drag = 0f
            solid = false
            flat = 1f
            fire = -1
            trail = -1f
        }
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
    /** The balls of fire of explosions and the flashes of guns. */
    private val firePool = ArrayList<P>()
    private val pools: Array<ArrayList<P>>
    private val wavePool = ArrayList<Wave>()
    private val rnd = Random(11)

    init {
        repeat(110) { litPool += make(false, cube) }
        repeat(90) { puffPool += make(false, puff, vapor = true) }
        repeat(150) { glowPool += make(true, spark) }
        repeat(36) { firePool += make(true, puff, vapor = true) }
        pools = arrayOf(litPool, puffPool, glowPool, firePool)
        repeat(24) {
            val mi = r.litInstance(0xFFFFFF, r.ghostMaterial, 0.75f)
            val e = r.createRenderable(ringMesh, mi, shadows = false)
            r.setTransform(e, 0f, -50f, 0f, scale = 0f)
            r.scene.addEntity(e)
            wavePool += Wave(e, mi)
        }
    }

    private fun make(glow: Boolean, mesh: Mesh, vapor: Boolean = false): P {
        val mi = r.litInstance(0xFFFFFF, if (vapor) r.vaporMaterial else if (glow) r.glowMaterial else r.litMaterial)
        if (vapor) {
            mi.setParameter("heat", if (glow) 1f else 0f)
            mi.setParameter("seed", 0f)
        }
        // Particles never cast shadows (saves shadow-pass draw calls) and stay permanently attached
        // to the scene parked at scale 0 when inactive (avoids per-spawn scene.addEntity/remove churn).
        val e = r.createRenderable(mesh, mi, shadows = false)
        r.setTransform(e, 0f, -50f, 0f, scale = 0f)
        r.scene.addEntity(e)
        return P(e, mi, glow, vapor)
    }

    private fun take(glow: Boolean, soft: Boolean = false): P? {
        val pool = if (glow) glowPool else if (soft) puffPool else litPool
        return free(pool)
    }

    private fun free(pool: List<P>): P? {
        val p = pool.firstOrNull { !it.active } ?: return null
        p.active = true
        p.plain()
        return p
    }

    /** One short ball of light: the muzzle of a gun, the heart of an explosion. */
    fun flare(x: Float, y: Float, z: Float, size: Float, color: Int, life: Float = 0.12f, vx: Float = 0f, vy: Float = 0f, vz: Float = 0f) {
        val p = free(firePool) ?: return
        p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz
        p.maxLife = life; p.life = life
        p.size = size; p.gravity = 0f; p.spin = rnd.nextFloat() * 6f; p.grow = false
        p.drag = 3.5f
        p.fire = color
        flame(p)
    }

    /** Broken pieces that are thrown up, bounce and come to rest before they disappear. */
    fun rubble(x: Float, y: Float, z: Float, count: Int, color: Int, speed: Float, up: Float, size: Float, life: Float, spread: Float = 0f) {
        repeat(count) {
            val p = free(litPool) ?: return
            val a = rnd.nextFloat() * 6.2832f
            val s = speed * (0.25f + rnd.nextFloat() * 0.75f)
            p.x = x + (rnd.nextFloat() - 0.5f) * spread; p.z = z + (rnd.nextFloat() - 0.5f) * spread
            p.y = y * (0.4f + rnd.nextFloat() * 0.6f)
            p.vx = cos(a) * s; p.vz = sin(a) * s
            p.vy = up * (0.4f + rnd.nextFloat() * 0.8f)
            p.maxLife = life * (0.6f + rnd.nextFloat() * 0.6f); p.life = p.maxLife
            p.size = size * (0.5f + rnd.nextFloat() * rnd.nextFloat() * 1.5f)
            p.gravity = 11f
            p.spin = rnd.nextFloat() * 6f; p.grow = false
            p.solid = true
            p.flat = 0.5f + rnd.nextFloat() * 0.5f
            r.setTint(p.mi, varyColor(color))
            p.mi.setParameter("flash", 0f)
            r.setTransform(p.entity, p.x, p.y, p.z, yaw = p.spin, scale = p.size, sy = p.size * p.flat)
        }
    }

    /** A wall of dust that rolls outwards over the ground and hangs for a moment. */
    fun dustRing(x: Float, z: Float, radius: Float, color: Int, count: Int = 9, size: Float = 0.2f, life: Float = 0.9f) {
        val turn = rnd.nextFloat() * 6.2832f
        for (i in 0 until count) {
            val p = free(puffPool) ?: return
            val a = turn + (i + rnd.nextFloat() * 0.6f) * 6.2832f / count
            val s = radius * 3.2f * (0.75f + rnd.nextFloat() * 0.4f)
            p.x = x + cos(a) * radius * 0.25f; p.y = 0.1f; p.z = z + sin(a) * radius * 0.25f
            p.vx = cos(a) * s; p.vz = sin(a) * s; p.vy = 0.35f
            p.maxLife = life * (0.8f + rnd.nextFloat() * 0.4f); p.life = p.maxLife
            p.size = size * (0.8f + rnd.nextFloat() * 0.5f)
            p.gravity = 0f; p.drag = 3.6f
            p.spin = rnd.nextFloat() * 6f; p.grow = true
            p.color = varyColor(color)
            p.mi.setParameter("flash", 0f)
            cloud(p)
        }
    }

    /** Smoke and dust swell and thin out until nothing is left. */
    private fun cloud(p: P) {
        val t = p.life / p.maxLife
        val s = if (p.grow) p.size * (0.55f + 1.25f * (1f - t)) else p.size
        val day = r.daylight
        val c = p.color
        val lit = ((c shr 16 and 0xff) * day).toInt().coerceAtMost(255) shl 16 or (((c shr 8 and 0xff) * day).toInt().coerceAtMost(255) shl 8) or ((c and 0xff) * day).toInt().coerceAtMost(255)
        r.setTint(p.mi, lit, 0.86f * minOf(1f, t * 1.9f))
        p.mi.setParameter("seed", p.spin)
        r.setBillboard(p.entity, p.x, p.y, p.z, s, s * 0.6f)
    }

    /** White hot, then the color of the fire, then embers; it swells fast and shrinks slowly. */
    private fun flame(p: P) {
        val t = p.life / p.maxLife
        r.setTint(p.mi, heat(p.fire, t), minOf(1f, t * 3.5f))
        p.mi.setParameter("flash", 0.15f + 1.9f * t * t)
        p.mi.setParameter("seed", p.spin)
        val s = p.size * (if (t > 0.72f) 0.55f + 0.65f * (1f - t) / 0.28f else 0.5f + 0.7f * t / 0.72f)
        r.setBillboard(p.entity, p.x, p.y, p.z, s, s * 0.9f)
    }

    /**
     * An explosion [radius] tiles wide: a white flash, balls of fire that cool down, earth and burning fragments
     * thrown into the air, dust along the ground and a cloud of smoke that stays.
     */
    fun explosion(x: Float, y: Float, z: Float, radius: Float, fire: Int, earth: Int, dust: Int, smoke: Int = 0x625A57) {
        val k = radius.coerceIn(0.4f, 2.6f)
        flare(x, y + 0.25f * k, z, 0.62f * k, fire, 0.15f)
        repeat(if (k > 1f) 6 else 4) {
            val a = rnd.nextFloat() * 6.2832f
            val s = k * (1.1f + rnd.nextFloat() * 1.5f)
            flare(
                x + cos(a) * 0.1f * k, y + 0.18f * k, z + sin(a) * 0.1f * k, k * (0.24f + rnd.nextFloat() * 0.18f), fire,
                0.3f + rnd.nextFloat() * 0.22f, cos(a) * s, 0.8f + rnd.nextFloat() * 1.7f, sin(a) * s,
            )
        }
        rubble(x, y + 0.12f, z, (9 * k).toInt().coerceIn(5, 16), earth, 2.4f + 0.8f * k, 4.2f + 0.8f * k, 0.085f, 1.1f)
        burst(x, y + 0.2f, z, 7, fire, glow = true, speed = 3.4f * k, up = 3f, size = 0.055f, life = 0.45f, glowIntensity = 3.4f)
        // Two or three burning fragments draw lines of smoke through the air.
        repeat(if (k > 1f) 3 else 2) {
            val p = free(glowPool) ?: return@repeat
            val a = rnd.nextFloat() * 6.2832f
            val s = 1.6f + rnd.nextFloat() * 1.5f
            p.x = x; p.y = y + 0.2f; p.z = z
            p.vx = cos(a) * s; p.vz = sin(a) * s; p.vy = 4f + rnd.nextFloat() * 1.8f
            p.maxLife = 0.8f; p.life = 0.8f
            p.size = 0.09f; p.gravity = 9.5f; p.spin = 0f; p.grow = false
            p.trail = 0.02f
            r.setTint(p.mi, fire)
            p.mi.setParameter("flash", 2.6f)
        }
        if (freeCount(false) > 14) burst(x, y + 0.35f, z, 5, smoke, speed = 0.55f * k, up = 1.15f, size = 0.3f * k, life = 1.5f, gravity = -0.25f, grow = true)
        if (freeCount(false) > 20) dustRing(x, z, k, dust, 9, 0.27f * k, 0.8f)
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
            p.color = varyColor(color)
            p.mi.setParameter("flash", glowIntensity - 1f)
            if (p.vapor) cloud(p) else {
                r.setTint(p.mi, p.color)
                r.setTransform(p.entity, x, y, z, yaw = p.spin, scale = p.size)
            }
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
        for (pool in pools) for (p in pool) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f || p.y < -0.5f) {
                p.active = false
                r.setTransform(p.entity, 0f, -50f, 0f, scale = 0f)
                continue
            }
            p.vy -= p.gravity * dt
            if (p.drag > 0f) {
                val keep = 1f / (1f + p.drag * dt)
                p.vx *= keep; p.vy *= keep; p.vz *= keep
            }
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            if (p.y < 0.02f && !p.glow) {
                p.y = 0.02f; p.vy = -p.vy * (if (p.solid) 0.42f else 0.3f); p.vx *= 0.6f; p.vz *= 0.6f
                // (A piece that hardly bounces any more stays where it is.)
                if (p.solid && p.vy < 0.7f) { p.vy = 0f; p.vx = 0f; p.vz = 0f; p.gravity = 0f }
            }
            val t = p.life / p.maxLife
            if (p.trail >= 0f) {
                p.trail -= dt
                if (p.trail < 0f) {
                    p.trail = 0.055f
                    if (freeCount(false) > 24) burst(p.x, p.y, p.z, 1, 0x6A6260, speed = 0.05f, up = 0.1f, size = 0.085f, life = 0.55f, gravity = -0.1f, grow = true)
                }
            }
            if (p.fire >= 0) {
                p.spin += dt * 4f
                flame(p)
                continue
            }
            if (p.vapor) {
                p.spin += dt * 1.1f
                cloud(p)
                continue
            }
            if (p.solid) {
                if (p.gravity > 0f) p.spin += dt * 9f
                val s = p.size * minOf(1f, t * 5f)
                r.setTransform(p.entity, p.x, p.y, p.z, yaw = p.spin, scale = s, pitch = if (p.gravity > 0f) p.spin * 0.7f else 0f, sy = s * p.flat)
                continue
            }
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

    /** [t] 1 = just lit, 0 = gone out. */
    private fun heat(c: Int, t: Float): Int {
        fun ch(shift: Int): Int {
            val v = (c shr shift and 0xff).toFloat()
            return (if (t > 0.6f) v + (255f - v) * (t - 0.6f) / 0.4f else v * (0.3f + 0.7f * t / 0.6f)).toInt().coerceIn(0, 255)
        }
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun clear() {
        for (pool in pools) for (p in pool) if (p.active) {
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
