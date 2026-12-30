package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Squad
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary
import com.marian1x.agesofsiege.engine.Palette
import com.marian1x.agesofsiege.engine.Renderer3D
import com.marian1x.agesofsiege.engine.V3
import kotlin.math.min
import kotlin.random.Random

/** Spectacle of the campaign cards: lightning bolts, falling meteors, ice around frozen raiders and squad standards. */
internal class ArsenalFx(private val r3d: Renderer3D, private val models: ModelLibrary, private val fx: Fx) {
    private class Bolt(val mesh: Mesh, val entity: Int) {
        var life = BOLT_SECONDS
        var shown = true
    }

    private class Meteor(val x: Float, val z: Float, val rock: Model) {
        var left = Content.METEOR_DELAY
        val yaw = Random.nextFloat() * 6f
    }

    private class Standard(val entity: Int, val level: Int) {
        var x = 0f
        var z = 0f
        /** 1 -> 0 after the squad is posted somewhere new. */
        var drop = 1f
    }

    private val glowMi = r3d.litInstance(0xFFFFFF, r3d.glowMaterial)
    private val iceMi = r3d.litInstance(0xFFFFFF, r3d.crystalMaterial)
    private val solidMi = r3d.litInstance(Palette.WHITE)
    private val iceMesh by lazy { r3d.upload(MeshBuilder().apply { iceBlock(this) }) }
    private val standardMeshes = HashMap<Int, Mesh>()

    private val bolts = ArrayList<Bolt>()
    private val meteors = ArrayList<Meteor>()
    private val ice = HashMap<Int, Int>()
    private val standards = HashMap<Int, Standard>()

    // ------------------------------------------------------------ lightning

    /** A jagged bolt from the obelisk's orb through every struck raider. */
    fun lightning(fromX: Float, fromY: Float, fromZ: Float, points: List<Pair<Float, Float>>) {
        if (points.isEmpty()) return
        val b = MeshBuilder()
        var from = V3(fromX, fromY, fromZ)
        for ((i, p) in points.withIndex()) {
            val to = V3(p.first, HIT_HEIGHT, p.second)
            arc(b, from, to, if (i == 0) 0.05f else 0.034f, if (i == 0) 0xF4EEFF else 0xC9B4FF)
            if (i == 0) arc(b, from, to, 0.022f, 0xB18CFF)
            from = to
        }
        while (bolts.size >= MAX_BOLTS) drop(bolts.removeAt(0))
        val mesh = r3d.upload(b)
        val entity = r3d.createRenderable(mesh, glowMi, shadows = false)
        r3d.setTransform(entity, 0f, 0f, 0f)
        r3d.scene.addEntity(entity)
        bolts += Bolt(mesh, entity)
    }

    private fun arc(b: MeshBuilder, from: V3, to: V3, width: Float, color: Int) {
        val d = to - from
        val len = kotlin.math.sqrt(d.dot(d))
        if (len < 0.05f) return
        val steps = (len / 0.32f).toInt().coerceIn(2, 12)
        val spread = min(0.2f, len * 0.08f)
        var a = from
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            val wobble = if (i == steps) 0f else spread
            fun j() = (Random.nextFloat() * 2f - 1f) * wobble
            val c = V3(from.x + d.x * t + j(), from.y + d.y * t + j(), from.z + d.z * t + j())
            ribbon(b, a, c, width, color)
            a = c
        }
    }

    /** Three crossed blades around the segment, so it reads as a solid streak from every side. */
    private fun ribbon(b: MeshBuilder, p: V3, q: V3, w: Float, color: Int) {
        val dir = (q - p).let { if (it.dot(it) < 1e-6f) return else it.normalized() }
        val side = (if (kotlin.math.abs(dir.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)).cross(dir).normalized() * w
        val up = dir.cross(side.normalized()) * w
        val corners = listOf(side, up, side * -1f, up * -1f)
        for (k in corners.indices) {
            val c0 = corners[k]
            val c1 = corners[(k + 1) % 4]
            b.quad(p + c0, p + c1, q + c1, q + c0, color)
            b.quad(p + c1, p + c0, q + c0, q + c1, color)
        }
    }

    private fun drop(b: Bolt) {
        r3d.destroyEntity(b.entity)
        r3d.destroyMesh(b.mesh)
    }

    // ------------------------------------------------------------ meteor

    fun meteor(x: Float, z: Float) {
        meteors += Meteor(x, z, models.acquire("boulder", 16).also { models.setTint(it, 2.6f, 0.95f, 0.4f) })
    }

    // ------------------------------------------------------------ ice

    /** Shows (or removes) the ice around a raider. Returns true on the frame it thaws. */
    fun freeze(id: Int, frozen: Boolean, x: Float, y: Float, z: Float, yaw: Float, scale: Float): Boolean {
        val e = ice[id]
        if (!frozen) {
            if (e == null) return false
            r3d.destroyEntity(e)
            ice.remove(id)
            return true
        }
        val entity = e ?: r3d.createRenderable(iceMesh, iceMi, shadows = false).also {
            r3d.scene.addEntity(it)
            ice[id] = it
        }
        r3d.setTransform(entity, x, y, z, yaw = yaw, scale = scale)
        return false
    }

    fun forgetFrozen(alive: Set<Int>) {
        if (ice.isEmpty()) return
        val it = ice.entries.iterator()
        while (it.hasNext()) {
            val (id, e) = it.next()
            if (id in alive) continue
            r3d.destroyEntity(e)
            it.remove()
        }
    }

    // ------------------------------------------------------------ frame

    fun update(game: BaseGame, simDt: Float, dt: Float) {
        for (i in bolts.indices.reversed()) {
            val b = bolts[i]
            b.life -= simDt
            if (b.life <= 0f) {
                drop(b)
                bolts.removeAt(i)
                continue
            }
            // Lightning flickers: a blink in the middle of its short life.
            val show = b.life !in BOLT_SECONDS * 0.42f..BOLT_SECONDS * 0.58f
            if (show != b.shown) {
                if (show) r3d.scene.addEntity(b.entity) else r3d.scene.remove(b.entity)
                b.shown = show
            }
        }
        for (i in meteors.indices.reversed()) {
            val m = meteors[i]
            m.left -= simDt
            if (m.left <= 0f) {
                models.release(m.rock)
                meteors.removeAt(i)
                continue
            }
            val t = 1f - m.left / Content.METEOR_DELAY
            // Slants in from the north-west and speeds up on the way down.
            val k = 1f - t * t
            val x = m.x - 5.5f * k
            val y = 0.3f + 11f * k
            val z = m.z - 4.5f * k
            r3d.setTransform(m.rock.root, x, y, z, yaw = m.yaw + t * 7f, pitch = t * 9f, scale = 3.6f)
            if (simDt > 0f && fx.freeCount(true) > 30) {
                repeat(3) {
                    fx.mote(
                        x + (Random.nextFloat() - 0.5f) * 0.5f, y + (Random.nextFloat() - 0.5f) * 0.5f, z + (Random.nextFloat() - 0.5f) * 0.5f,
                        if (Random.nextBoolean()) 0xFF7A2A else 0xFFC24A, size = 0.16f, life = 0.42f, glowIntensity = 3.4f, rise = 0.6f,
                    )
                }
                fx.burst(x, y, z, 1, 0x4A3A3A, speed = 0.3f, up = 0.3f, size = 0.22f, life = 0.8f, gravity = -0.2f, grow = true)
            }
        }
        syncStandards(game, dt)
        if (game.rallyTimer > 0f && simDt > 0f && fx.freeCount(true) > 50) {
            for (s in game.structures.values) {
                if (s.kind != com.marian1x.agesofsiege.core.StructureKind.TOWER || Random.nextFloat() > simDt * 5f) continue
                fx.mote(
                    s.cx + (Random.nextFloat() - 0.5f) * 0.7f, 0.2f, s.cy + (Random.nextFloat() - 0.5f) * 0.7f,
                    0xFFD34D, size = 0.045f, life = 0.7f, glowIntensity = 3f, rise = 1.6f,
                )
            }
        }
    }

    /** One standard per squad, planted behind its soldiers. */
    private fun syncStandards(game: BaseGame, dt: Float) {
        val it = standards.entries.iterator()
        while (it.hasNext()) {
            val (id, v) = it.next()
            val s = game.squads.firstOrNull { q -> q.id == id }
            if (s == null || s.level != v.level) {
                r3d.destroyEntity(v.entity)
                it.remove()
            }
        }
        for (s in game.squads) {
            val v = standards.getOrPut(s.id) { raise(s) }
            if (v.x != s.x || v.z != s.y) {
                v.x = s.x
                v.z = s.y
                v.drop = 1f
            }
            if (v.drop > 0f) v.drop = (v.drop - dt * 3.5f).coerceAtLeast(0f)
            r3d.setTransform(v.entity, s.x, 1.6f * v.drop * v.drop, s.y - 0.32f)
        }
    }

    private fun raise(s: Squad): Standard {
        val mesh = standardMeshes.getOrPut(s.level) { r3d.upload(MeshBuilder().apply { standard(this, s.level) }) }
        val entity = r3d.createRenderable(mesh, solidMi)
        r3d.scene.addEntity(entity)
        return Standard(entity, s.level).also { it.x = s.x; it.z = s.y }
    }

    fun clear() {
        bolts.forEach(::drop)
        bolts.clear()
        for (m in meteors) models.release(m.rock)
        meteors.clear()
        for (e in ice.values) r3d.destroyEntity(e)
        ice.clear()
        for (v in standards.values) r3d.destroyEntity(v.entity)
        standards.clear()
    }

    companion object {
        private const val BOLT_SECONDS = 0.2f
        private const val MAX_BOLTS = 14
        private const val HIT_HEIGHT = 0.42f

        /** Ice shards that grip a raider up to the waist. */
        private fun iceBlock(b: MeshBuilder) = with(b) {
            for (i in 0 until 7) push {
                val a = i * MeshBuilder.TAU / 7f
                rotateY(a)
                translate(0.3f, 0f, 0f)
                rotateZ(-0.24f)
                val h = 0.5f + 0.24f * ((i * 37 % 5) / 4f)
                prism(5, 0.1f, 0.135f, 0f, h * 0.55f, 0x4FC3EE)
                cone(5, 0.135f, h * 0.55f, h, 0xBDF3FF)
            }
            prism(9, 0.4f, 0.33f, 0.01f, 0.07f, 0x8FE4FF, 0xDFFAFF)
        }

        /** Blue war standard with one gold bar per training level. */
        private fun standard(b: MeshBuilder, level: Int) = with(b) {
            prism(8, 0.11f, 0.08f, 0f, 0.07f, Palette.STONE_DARK, Palette.STONE_LIGHT)
            prism(6, 0.026f, 0.022f, 0.05f, 1.18f, Palette.WOOD_DARK)
            ico(0.05f, Palette.GOLD, 1, cy = 1.21f)
            box(-0.03f, 1.08f, -0.02f, 0.4f, 1.12f, 0.02f, Palette.GOLD)
            box(0.02f, 0.72f, -0.014f, 0.38f, 1.09f, 0.014f, 0x2F6BD8)
            tri(0.02f, 0.72f, 0.012f, 0.2f, 0.72f, 0.012f, 0.02f, 0.58f, 0.012f, 0x2F6BD8)
            tri(0.2f, 0.72f, 0.012f, 0.38f, 0.72f, 0.012f, 0.38f, 0.58f, 0.012f, 0x2F6BD8)
            tri(0.02f, 0.72f, -0.012f, 0.02f, 0.58f, -0.012f, 0.2f, 0.72f, -0.012f, 0x2F6BD8)
            tri(0.2f, 0.72f, -0.012f, 0.38f, 0.58f, -0.012f, 0.38f, 0.72f, -0.012f, 0x2F6BD8)
            for (i in 0 until level) {
                val y = 0.8f + i * 0.085f
                box(0.09f, y, -0.02f, 0.31f, y + 0.045f, 0.02f, Palette.GOLD)
            }
        }
    }
}
