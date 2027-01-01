package com.marian1x.agesofsiege.ui

import androidx.compose.ui.graphics.toArgb
import com.marian1x.agesofsiege.core.Armor
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Phase
import com.marian1x.agesofsiege.core.StructureKind
import com.marian1x.agesofsiege.engine.MarkerLayer
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.InputMode
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Life bars, badges above towers, the enemy's ways and the gates, drawn as part of the 3D picture (see [MarkerLayer]).
 * Anything with text stays in the overlay of the user interface.
 */
internal class BattleMarkers(private val c: GameController, private val density: Float) {
    /** Markers grow a little when the camera comes closer. */
    private var dp = density
    private val pos = FloatArray(2)
    private val ink = Ink.toArgb()
    private val light = GoldLight.toArgb()

    private class Tones(face: Face) {
        val top = face.top.toArgb()
        val bottom = face.bottom.toArgb()
    }

    private val green = Tones(Face.Green)
    private val gold = Tones(Face.Gold)
    private val red = Tones(Face.Red)
    private val blue = Tones(Face.Blue)
    private val success = Success.toArgb()

    fun draw(m: MarkerLayer) {
        val tick = c.frame.intValue
        dp = density * (23f / c.r3d.camDistance).coerceIn(0.7f, 1.15f)
        ways(m, tick)
        gates(m, tick)
        val g = c.game
        val r = c.r3d
        for (e in g.enemies) {
            // The shadow far below shows how high a flier is.
            if (!e.alive || !e.def.flying || !r.worldToScreen(e.x, 0.04f, e.y, pos)) continue
            m.oval(pos[0], pos[1], 14f * dp * e.def.scale, 7f * dp * e.def.scale, 0x66060508)
        }
        enemies(m)
        if (c.hud.inBattle) for (t in g.troops) {
            if (!t.alive || t.hp >= t.maxHp || !r.worldToScreen(t.x, 0.95f, t.y, pos)) continue
            life(m, 22f * dp, 4f * dp, t.hp / t.maxHp, blue)
        }
        towers(m, tick)
        jobs(m)
    }

    /** A bar centred over [pos]: ink trough, glossy fill. Returns its left end. */
    private fun life(m: MarkerLayer, w: Float, h: Float, part: Float, tones: Tones): Float {
        val line = 1.75f * dp
        val left = pos[0] - w / 2f
        val f = part.coerceIn(0f, 1f)
        m.bar(left - line, pos[1] - line, w + 2f * line, h + 2f * line, ink, line)
        m.bar(left, pos[1], w * f, h, tones.bottom, line * 0.4f)
        m.bar(left, pos[1], w * f, h * 0.5f, tones.top, line * 0.4f)
        return left
    }

    private fun pip(m: MarkerLayer, x: Float, h: Float, back: Long, front: Long) {
        m.circle(x, pos[1] + h * 0.5f, h * 0.78f, back.toInt())
        m.circle(x, pos[1] + h * 0.5f, h * 0.46f, front.toInt())
    }

    private fun enemies(m: MarkerLayer) {
        val h = 5f * dp
        for (e in c.game.enemies) {
            if (!e.alive || e.hp >= e.maxHp) continue
            if (!c.r3d.worldToScreen(e.x, GameController.enemyVisualScale(e.def) * 1.05f + 0.12f, e.y, pos)) continue
            val w = 36f * dp * (0.85f + 0.25f * e.def.scale)
            val f = e.hp / e.maxHp
            val left = life(m, w, h, f, if (f > 0.5f) green else if (f > 0.25f) gold else red)
            // What ails it on the left: cold, fire, broken armour.
            var x = left - h * 1.05f
            if (e.slowTimer > 0f) {
                pip(m, x, h, 0xDD0B253A, if (e.deepSlowTimer > 0f) 0xFF4CD6FF else 0xFF90EAFF)
                x -= h * 1.55f
            }
            if (e.burnTimer > 0f) {
                pip(m, x, h, 0xDD3D1208, 0xFFFF7A2E)
                x -= h * 1.55f
            }
            if (e.brittleTimer > 0f || e.armorShred > 0f) pip(m, x, h, 0xDD28143A, 0xFFD5A6FF)
            // What it is on the right: armoured, or in the air.
            x = left + w + h * 1.05f
            if (e.def.armor == Armor.HEAVY) {
                pip(m, x, h, 0xDD1E222E, 0xFFC8D2E0)
                x += h * 1.55f
            }
            if (e.def.flying) pip(m, x, h, 0xDD2E2038, 0xFFFFB76B)
        }
    }

    /** Veterancy, and what a tower is ready for. */
    private fun towers(m: MarkerLayer, tick: Int) {
        val g = c.game
        val mySlot = c.hud.coop?.slot ?: 0
        val purse = g.purse(mySlot)
        val pulse = 0.85f + 0.15f * sin(tick * 0.12f)
        for (s in g.structures.values) {
            if (s.kind != StructureKind.TOWER || !c.r3d.worldToScreen(s.cx, c.markerHeight(s), s.cy, pos)) continue
            val (px, py) = pos
            val n = s.rank - 1
            for (pass in 0..1) for (i in 0 until n) {
                val x = px + (i - (n - 1) / 2f) * 7f * dp
                val a = 3.3f * dp
                val width = a * (if (pass == 0) 1.2f else 0.62f)
                val color = if (pass == 0) 0xFF000000.toInt() else light
                m.line(x - a, py - a * 0.4f, x, py + a * 0.6f, width, color)
                m.line(x, py + a * 0.6f, x + a, py - a * 0.4f, width, color)
            }
            val mine = c.hud.coop == null || s.owner == mySlot
            if (!mine || c.hud.intro || c.city?.calm == false) continue
            if (!s.towerDef.isSupport && s.level >= Content.SPECIALIZATION_LEVEL && s.specialization == null) {
                // A crown: this tower can choose what it specializes in.
                val y = py - 13f * dp - (pulse - 0.85f) * 8f * dp
                val r = 8f * dp * pulse
                m.circle(px, y, r, 0xDD241B0A.toInt())
                m.hoop(px, y, r, 1.6f * dp, light)
                val cw = r * 0.62f
                val ch = r * 0.48f
                m.bar(px - cw, y + ch * 0.1f, cw * 2f, ch * 0.55f, light)
                m.triangle(px - cw, y - ch * 0.35f, px - cw, y + ch * 0.12f, px - cw * 0.3f, y + ch * 0.12f, light)
                m.triangle(px, y - ch * 0.72f, px - cw * 0.45f, y + ch * 0.12f, px + cw * 0.45f, y + ch * 0.12f, light)
                m.triangle(px + cw, y - ch * 0.35f, px + cw, y + ch * 0.12f, px + cw * 0.3f, y + ch * 0.12f, light)
            } else if (c.hud.selected?.id != s.id && c.hud.mode !is InputMode.Build && c.city == null) {
                val up = g.upgradeCost(s) ?: continue
                if (!purse.canAfford(up)) continue
                // A green arrow: the next level is affordable.
                val x = px + 13f * dp
                val y = py - 4f * dp
                val r = 5.5f * dp
                m.circle(x, y, r, 0xDD11281B.toInt())
                m.hoop(x, y, r, 1.2f * dp, success)
                m.line(x - r * 0.42f, y + r * 0.18f, x, y - r * 0.36f, 1.6f * dp, success)
                m.line(x, y - r * 0.36f, x + r * 0.42f, y + r * 0.18f, 1.6f * dp, success)
            }
        }
    }

    /** Where the next wave will walk, while there is still time to do something about it. */
    private fun ways(m: MarkerLayer, tick: Int) {
        val wall = (c.hud.mode as? InputMode.Build)?.defId == "wall"
        if (c.game.phase != Phase.PREP && !wall || c.hud.intro) return
        val step = (tick * 0.045f) % 1f
        for (path in c.activeGatePaths()) {
            var x0 = Float.NaN
            var y0 = 0f
            for ((i, pt) in path.withIndex()) {
                if (!c.r3d.worldToScreen(pt.first, 0.08f, pt.second, pos)) {
                    x0 = Float.NaN
                    continue
                }
                if (!x0.isNaN()) {
                    m.line(x0, y0, pos[0], pos[1], 3.2f * dp, 0x38120E14)
                    m.line(x0, y0, pos[0], pos[1], 1.6f * dp, 0x55FFCA4F)
                    if (i % 3 == 0) m.circle(x0 + (pos[0] - x0) * step, y0 + (pos[1] - y0) * step, 2.4f * dp, 0xAAFFE594.toInt())
                }
                x0 = pos[0]
                y0 = pos[1]
            }
        }
    }

    /** Badges at the gates of the next wave; one that is out of the picture waits at the edge with an arrow. */
    private fun gates(m: MarkerLayer, tick: Int) {
        val g = c.game
        if (g.phase != Phase.PREP || c.hud.intro || c.city?.watch != null || c.city?.siege != null) return
        val active = if (g.level != null) g.gates.indices else 0 until minOf(g.gates.size, Content.gatesFor(g.wave))
        val pulse = 0.75f + 0.25f * sin(tick * 0.1f)
        val margin = 38f * density
        val w = c.r3d.width.toFloat()
        val h = c.r3d.height.toFloat()
        if (w < margin * 2f || h < margin * 2f) return
        for (i in active) {
            val (gx, gy) = g.gates[i]
            if (!c.r3d.worldToScreen(gx + 0.5f, 1f, gy + 0.5f, pos)) continue
            val x = pos[0].coerceIn(margin, w - margin)
            val y = pos[1].coerceIn(margin, h - margin)
            val r = 13f * dp * (0.92f + 0.12f * pulse)
            m.circle(x, y, r, 0xDD7A1F1A.toInt())
            m.hoop(x, y, r, 2f * dp, light)
            if (x != pos[0] || y != pos[1]) {
                val a = atan2(pos[1] - y, pos[0] - x)
                m.triangle(
                    x + cos(a) * (r + 8f * dp), y + sin(a) * (r + 8f * dp),
                    x + cos(a + 0.55f) * r, y + sin(a + 0.55f) * r, x + cos(a - 0.55f) * r, y + sin(a - 0.55f) * r, light,
                )
            }
            val d = r * 0.44f
            m.quad(x, y - d, x + d, y, x, y + d, x - d, y, light)
        }
    }

    /** What the builders of a calm city are working on; the time left is written by [drawCityJobs]. */
    private fun jobs(m: MarkerLayer) {
        val play = c.city?.takeIf { it.calm } ?: return
        for (job in play.city?.jobs ?: return) {
            val s = if (job.isKeep) c.game.keep else c.game.structureAt(job.x, job.y) ?: continue
            if (c.r3d.worldToScreen(s.cx, c.markerHeight(s) + 0.25f, s.cy, pos)) life(m, 46f * dp, 6f * dp, progress(job, play.nowMs), gold)
        }
    }
}
