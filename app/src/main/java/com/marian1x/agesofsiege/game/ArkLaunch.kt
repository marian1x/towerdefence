package com.marian1x.agesofsiege.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.engine.CyberArt
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.neon
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The end of a season: the Orbital Ark leaves its pad at ([x], [z]), climbs into space and jumps away, then the pages
 * about the best rulers are turned one by one. Owns the ship, the stars and the camera while it runs.
 */
class ArkLaunch internal constructor(
    val finale: SeasonFinale,
    private val r3d: Renderer3D,
    private val fx: Fx,
    private val audio: Audio,
    private val x: Float,
    private val z: Float,
    /** Moves the camera sideways by so much. */
    private val shake: (Float) -> Unit,
) {
    /** Seconds since the start; the flight is over at [FLIGHT]. */
    var time by mutableFloatStateOf(0f)
        private set
    /** 5…1 while the crowd counts, 0 otherwise. */
    var count by mutableIntStateOf(0)
        private set
    /** White flash over the whole screen, 0..1. */
    var flash by mutableFloatStateOf(0f)
        private set
    /** Page of the chronicle on screen: 0 is the title page, -1 while the Ark is still flying. */
    var page by mutableIntStateOf(-1)
    var caption by mutableStateOf<Pair<String, String>?>(null)
        private set

    private class Prop(val entity: Int, val mesh: Mesh)

    private val props = ArrayList<Prop>()
    private val solid = r3d.litInstance(0xFFFFFF, r3d.neonMaterial)
    private val fire = r3d.litInstance(0xFFFFFF, r3d.glowMaterial).also { it.setParameter("tint", 2.4f, 2.4f, 2.4f, 1f) }
    private val clamps = prop(solid) { CyberArt.arkClamps(this) }
    private val ship = prop(solid) { CyberArt.arkShip(this, 4) }
    private val flame = prop(fire, shadows = false) { CyberArt.arkFlame(this) }
    private val stars = prop(solid, shadows = false) { stars(this) }
    private val planet = prop(solid, shadows = false) { planet(this) }

    private var fxTimer = 0f
    private var lastCount = -1
    private var rumble = 0f
    private var ignited = false
    private var warped = false
    private val rnd = Random(finale.world.hashCode())

    private fun prop(mi: com.google.android.filament.MaterialInstance, shadows: Boolean = true, build: MeshBuilder.() -> Unit): Int {
        val mesh = r3d.upload(MeshBuilder().apply(build))
        val e = r3d.createRenderable(mesh, mi, shadows)
        r3d.setTransform(e, x, HIDDEN, z, scale = 0f)
        r3d.scene.addEntity(e)
        props += Prop(e, mesh)
        return e
    }

    init {
        r3d.applyLook(Looks.LAUNCH)
        r3d.beginSpace()
    }

    fun skip() {
        if (page < 0) finishFlight()
    }

    private fun finishFlight() {
        time = FLIGHT
        shake(0f)
        count = 0
        flash = 0f
        caption = null
        page = 0
        ignited = true
        r3d.space(1f)
        for (e in intArrayOf(ship, flame, clamps)) r3d.setTransform(e, x, HIDDEN, z, scale = 0f)
        audio.play("reveal", 0.8f, minGapMs = 0)
    }

    fun update(dt: Float) {
        if (page >= 0) {
            // Behind the pages the planet turns slowly below the stars.
            time += dt
            sky(SPACE_Y, 1f)
            aim(x, SPACE_Y, z, 11f, -9f, YAW + 42f + (time - FLIGHT) * 0.8f)
            return
        }
        time += dt
        if (time >= FLIGHT) {
            finishFlight()
            return
        }
        val t = time
        val up = (t - IGNITION).coerceAtLeast(0f)
        // A slow, heavy start that keeps getting faster.
        val y = if (t < IGNITION) 0f else 0.35f * up * up + 0.045f * up * up * up
        val warp = smooth((t - WARP) / 0.7f)
        val sway = 0.015f * sin(t * 31f) * smooth(rumble)

        // Clamps swing down into the pad before the engines light.
        val open = smooth((t - COUNT - 1.2f) / 1.6f)
        r3d.setTransform(clamps, x, -2.9f * open, z, yaw = open * 0.5f, scale = if (open < 1f) 1f else 0f)
        r3d.setTransform(ship, x + sway, y + warp * 26f, z, yaw = up * up * 0.018f, scale = 1f - 0.75f * warp, sy = (1f - 0.75f * warp) * (1f + warp * 9f))

        val burn = if (t < IGNITION) smooth((t - COUNT - 2.4f) / 2.4f) * 0.4f else 1.5f + minOf(up * 0.3f, 1.8f)
        if (burn > 0f && warp < 1f) {
            val flicker = 1f + 0.12f * sin(t * 47f) + 0.08f * sin(t * 71f)
            r3d.setTransform(flame, x + sway, y + 0.36f + warp * 26f, z, yaw = t * 3f, scale = 1f - 0.75f * warp, sy = burn * flicker * (1f - 0.9f * warp))
        } else r3d.setTransform(flame, x, HIDDEN, z, scale = 0f)

        story(t)
        effects(t, dt, y)
        camera(t, y, warp)
        sky(y, smooth((y - 10f) / 26f))
        flash = maxOf(peak(t, IGNITION, 0.1f, 0.9f) * 0.85f, peak(t, WARP + 0.62f, 0.12f, 0.9f))
    }

    private fun story(t: Float) {
        val hero = finale.heroes.firstOrNull()?.name.orEmpty()
        val next = when {
            t < 0.6f -> null
            t < 4.4f -> "Day ${finale.days}" to "The last evening of ${finale.world}"
            t < 4.9f -> null
            t < COUNT - 0.4f -> "The Orbital Ark is ready" to if (hero.isBlank()) "Everything that was built here leads to this moment" else "$hero gives the order"
            t in (IGNITION + 0.9f)..(IGNITION + 4.6f) -> "Lift-off" to "Every wall, every tower, every night on watch"
            t in (WARP - 3.6f)..(WARP - 0.2f) -> "Farewell, ${finale.world}" to "We will find each other among the stars"
            else -> null
        }
        if (next != caption) caption = next
        val left = if (t >= COUNT && t < IGNITION) (IGNITION - t).toInt() + 1 else 0
        if (left != lastCount) {
            lastCount = left
            count = left
            if (left > 0) audio.play("bong", 0.75f, rate = 1.25f - left * 0.05f, minGapMs = 0)
        }
    }

    private fun effects(t: Float, dt: Float, y: Float) {
        val inPad = y < 9f
        if (t in (COUNT + 1.2f)..(COUNT + 1.3f)) audio.play("creak", 0.9f, rate = 0.7f, minGapMs = 1500)
        if (t in (COUNT + 2.4f)..(COUNT + 2.5f)) audio.play("fire", 0.8f, rate = 0.6f, minGapMs = 1500)
        if (!ignited && t >= IGNITION) {
            ignited = true
            audio.play("meteor_hit", 1f, rate = 0.7f, minGapMs = 0)
            audio.play("cannon", 0.9f, rate = 0.55f, minGapMs = 0)
            audio.play("roar", 0.5f, rate = 0.5f, minGapMs = 0)
            audio.hapticPattern(longArrayOf(0, 500, 60, 700), intArrayOf(0, 220, 0, 130))
            fx.shockwave(x, z, 9f, CyberArt.CYAN, life = 1.1f, y = 0.3f)
            fx.shockwave(x, z, 14f, 0xFFF1D0, life = 1.6f, y = 0.1f)
        }
        if (!warped && t >= WARP) {
            warped = true
            audio.play("whoosh", 1f, rate = 0.6f, minGapMs = 0)
            audio.play("nova", 0.9f, rate = 0.9f, minGapMs = 0)
            audio.haptic(350, 200)
        }
        rumble = when {
            t < COUNT + 2.4f -> 0f
            t < IGNITION -> (t - COUNT - 2.4f) / 2.6f * 0.45f
            t < WARP -> (1.1f - (t - IGNITION) * 0.11f).coerceAtLeast(0.12f)
            else -> 0f
        }
        shake(rumble * 0.1f * sin(t * 63f))

        fxTimer -= dt
        if (fxTimer > 0f) return
        fxTimer = 0.05f
        if (rumble > 0f && inPad) {
            // Steam rolls outward over the plates.
            repeat(if (t < IGNITION) 2 else 6) {
                val a = rnd.nextFloat() * 2f * PI.toFloat()
                val r = 0.9f + rnd.nextFloat() * 0.9f
                fx.burst(x + cos(a) * r, 0.35f, z + sin(a) * r, 1, 0xF4F6FF, speed = 3.2f, up = 0.9f, size = 0.24f + rnd.nextFloat() * 0.2f, life = 1.4f + rnd.nextFloat(), gravity = -0.35f, grow = true)
            }
        }
        if (t >= IGNITION && t < WARP) {
            repeat(3) {
                fx.drift(
                    x + (rnd.nextFloat() - 0.5f) * 1.1f, y - rnd.nextFloat() * 1.2f, z + (rnd.nextFloat() - 0.5f) * 1.1f,
                    if (rnd.nextBoolean()) 0xFFD890 else 0x7FD8FF, true, rnd.nextFloat() - 0.5f, -3.5f - rnd.nextFloat() * 3f, rnd.nextFloat() - 0.5f, 0.1f, 0.8f, 3.6f,
                )
            }
        }
        // The whole city celebrates.
        if (t in (IGNITION + 1.2f)..(IGNITION + 6.5f) && rnd.nextFloat() < 0.3f) {
            val color = FIREWORKS[rnd.nextInt(FIREWORKS.size)]
            val fy = 3f + y * 0.8f + rnd.nextFloat() * 5f
            val a = rnd.nextFloat() * 2f * PI.toFloat()
            val r = 4f + rnd.nextFloat() * 6f
            fx.burst(x + cos(a) * r, fy, z + sin(a) * r, 30, color, glow = true, speed = 4.4f, up = 2.4f, size = 0.17f, life = 1.3f, gravity = 2.4f, glowIntensity = 3.6f)
            audio.play("boom", 0.35f, rate = 1.3f + rnd.nextFloat() * 0.4f, minGapMs = 90)
        }
    }

    private fun camera(t: Float, y: Float, warp: Float) {
        // Over the city, down to the pad, then up with the ship.
        val near = smooth(t / 5.2f)
        val close = smooth((t - 4.6f) / 4.5f)
        val follow = smooth((t - IGNITION) / 3f)
        val above = smooth((t - IGNITION - 3.5f) / 5f)
        val dist = lerp(lerp(lerp(24f, 12.5f, near), 8.6f, close), 15.5f, follow) + above * 4f + warp * 5f
        val pitch = lerp(lerp(lerp(38f, 17f, near), 7f, close), -10f, follow) + above * 4f
        val yaw = YAW + lerp(-46f, 0f, near) + close * 14f + follow * 18f + above * 10f
        // The eye stays above the ground while the target climbs.
        val aimY = lerp(lerp(0.6f, 2.4f, near), 2.7f, close) + y - follow * 0.7f
        aim(x, aimY, z, dist, if (aimY + dist * sin(Math.toRadians(pitch.toDouble())).toFloat() < 0.7f) lowest(aimY, dist) else pitch, yaw)
    }

    private fun lowest(aimY: Float, dist: Float) = Math.toDegrees(kotlin.math.asin(((0.7f - aimY) / dist).coerceIn(-1f, 1f)).toDouble()).toFloat()

    private fun aim(tx: Float, ty: Float, tz: Float, dist: Float, pitch: Float, yaw: Float) {
        r3d.camTargetX = tx
        r3d.camTargetY = ty
        r3d.camTargetZ = tz
        r3d.camDistance = dist
        r3d.camPitchDeg = pitch
        r3d.camYawDeg = (yaw + 720f) % 360f
    }

    private fun sky(y: Float, dark: Float) {
        if (!ignited) return
        r3d.space(dark)
        val k = smooth((dark - 0.25f) / 0.6f)
        r3d.setTransform(stars, r3d.camTargetX, r3d.camTargetY, r3d.camTargetZ, scale = k)
        // The planet's edge comes into view below and behind the ship.
        val rise = smooth((dark - 0.45f) / 0.55f)
        if (rise <= 0f) {
            r3d.setTransform(planet, x, HIDDEN, z, scale = 0f)
            return
        }
        val yaw = Math.toRadians(r3d.camYawDeg.toDouble()).toFloat()
        r3d.setTransform(planet, x - sin(yaw) * 88f, y - lerp(110f, 47f, rise), z - cos(yaw) * 88f, yaw = yaw + time * 0.01f, scale = 1f)
    }

    internal fun release() {
        for (p in props) {
            r3d.destroyEntity(p.entity)
            r3d.destroyMesh(p.mesh)
        }
        props.clear()
        r3d.endSpace()
        r3d.camTargetY = 0f
        shake(0f)
    }

    companion object {
        /** Moments of the flight, in seconds. */
        private const val COUNT = 9f
        private const val IGNITION = 14f
        private const val WARP = 24.6f
        const val FLIGHT = 26.6f
        private const val YAW = -72f
        private const val SPACE_Y = 60f
        private const val HIDDEN = -60f
        private val FIREWORKS = intArrayOf(CyberArt.CYAN, CyberArt.MAGENTA, CyberArt.GOLD, 0x9BFF9E, 0xFFFFFF)

        private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
        private fun smooth(v: Float): Float {
            val k = v.coerceIn(0f, 1f)
            return k * k * (3f - 2f * k)
        }

        /** Rises to 1 at [at] and fades afterwards. */
        private fun peak(t: Float, at: Float, rise: Float, fall: Float): Float =
            (if (t < at) 1f - (at - t) / rise else 1f - (t - at) / fall).coerceIn(0f, 1f)

        private fun stars(b: MeshBuilder) = with(b) {
            val rnd = Random(5)
            val colors = intArrayOf(0xFFFFFF, 0xFFFFFF, 0xBFE4FF, 0xFFE6B8, 0xFFC8F0)
            repeat(420) {
                val h = rnd.nextFloat() * 2f - 1f
                val a = rnd.nextFloat() * 2f * PI.toFloat()
                val r = sqrt(1f - h * h) * 120f
                push {
                    translate(cos(a) * r, h * 120f, sin(a) * r)
                    ico(0.13f + rnd.nextFloat() * rnd.nextFloat() * 0.42f, neon(colors[rnd.nextInt(colors.size)]), 0)
                }
            }
        }

        /** Seas, coasts and the lights of cities, seen from orbit. */
        private fun planet(b: MeshBuilder) = with(b) {
            val rnd = Random(11)
            val (verts, faces) = MeshBuilder.icosphere(4)
            val lands = List(9) {
                val h = rnd.nextFloat() * 2f - 1f
                val a = rnd.nextFloat() * 2f * PI.toFloat()
                val r = sqrt(1f - h * h)
                floatArrayOf(cos(a) * r, h, sin(a) * r, 0.86f + rnd.nextFloat() * 0.09f)
            }
            for (f in faces) {
                val p = verts[f[0]]
                val q = verts[f[1]]
                val s = verts[f[2]]
                val cx = (p.x + q.x + s.x) / 3f
                val cy = (p.y + q.y + s.y) / 3f
                val cz = (p.z + q.z + s.z) / 3f
                val land = lands.maxOf { it[0] * cx + it[1] * cy + it[2] * cz - it[3] } + (rnd.nextFloat() - 0.5f) * 0.03f
                val color = when {
                    cx > 0.93f || cx < -0.93f -> 0xF2F6FF
                    land > 0f && rnd.nextFloat() < 0.12f -> neon(0xFFD27A)
                    land > 0.03f -> 0x4FB88A
                    land > 0f -> 0x8FD0A0
                    else -> if (rnd.nextFloat() < 0.5f) 0x2E6FD0 else 0x3A7EDC
                }
                val k = PLANET
                tri(p.x * k, p.y * k, p.z * k, q.x * k, q.y * k, q.z * k, s.x * k, s.y * k, s.z * k, color)
            }
        }

        private const val PLANET = 46f
    }
}
