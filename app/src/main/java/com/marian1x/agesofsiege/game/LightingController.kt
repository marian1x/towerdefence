package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.StructureKind
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.sin

/**
 * Manages the pooled dynamic point lights in Filament (slots 0..1 for steady tower/Keep glows,
 * slots 2..3 for transient combat/upgrade flashes) to keep lighting flicker-free and decoupled
 * from [GameController].
 */
internal class LightingController(private val r3d: Renderer3D) {
    private class LightFlash(
        val x: Float, val y: Float, val z: Float,
        val r: Float, val g: Float, val b: Float,
        var life: Float, val maxLife: Float,
        val intensity: Float, val falloff: Float,
    )

    private val flashes = ArrayList<LightFlash>()
    private var clock = 0f

    fun flash(
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float,
        life: Float, intensity: Float, falloff: Float,
        highQuality: Boolean,
    ) {
        if (!highQuality || r3d.showingRealm) return
        if (flashes.size >= 2) flashes.removeAt(0)
        flashes += LightFlash(
            x, y.coerceAtLeast(1.35f), z, r, g, b, life, life,
            intensity.coerceAtMost(45_000f), falloff.coerceAtMost(5.5f),
        )
    }

    fun update(dt: Float, game: BaseGame, highQuality: Boolean, headYOf: (Int) -> Float?) {
        if (!highQuality || r3d.showingRealm) {
            if (flashes.isNotEmpty()) flashes.clear()
            r3d.clearPointLights(0)
            return
        }
        clock += dt
        var staticSlot = 0
        val keepFrac = game.keepHp / game.keepMaxHp.toFloat()
        if (keepFrac < 0.45f) {
            val k = game.keep
            val flick = 0.88f + 0.12f * sin(clock * 12f)
            r3d.setPointLight(staticSlot++, k.cx, 1.8f, k.cy, 1f, 0.45f, 0.16f, 20_000f * flick, 5.0f)
        }
        for (s in game.structures.values) {
            if (staticSlot >= 2) break
            if (s.kind != StructureKind.TOWER) continue
            when (s.defId) {
                "brazier" -> {
                    val hy = headYOf(s.id) ?: 1.35f
                    val flick = 0.90f + 0.10f * sin(clock * 9f + s.id * 1.7f)
                    r3d.setPointLight(staticSlot++, s.cx, hy + 0.7f, s.cy, 1f, 0.52f, 0.2f, 18_000f * flick, 4.4f)
                }
                "frost" -> {
                    val hy = headYOf(s.id) ?: 1.35f
                    val pulse = 0.92f + 0.08f * sin(clock * 4f + s.id * 1.3f)
                    r3d.setPointLight(staticSlot++, s.cx, hy + 0.7f, s.cy, 0.45f, 0.88f, 1f, 15_000f * pulse, 4.2f)
                }
                "storm" -> {
                    val hy = headYOf(s.id) ?: 1f
                    val flick = 0.8f + 0.2f * sin(clock * 17f + s.id) * sin(clock * 5.3f)
                    r3d.setPointLight(staticSlot++, s.cx, hy + 0.35f, s.cy, 0.66f, 0.52f, 1f, 15_000f * flick, 4.2f)
                }
                "dragon" -> {
                    val hy = headYOf(s.id) ?: 1f
                    val flick = 0.88f + 0.12f * sin(clock * 7f + s.id)
                    r3d.setPointLight(staticSlot++, s.cx, hy + 0.9f, s.cy, 1f, 0.5f, 0.2f, 16_000f * flick, 4.4f)
                }
            }
        }
        for (i in staticSlot until 2) r3d.clearPointLight(i)

        var flashSlot = 2
        val it = flashes.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.life -= dt
            if (f.life <= 0f) {
                it.remove()
                continue
            }
            if (flashSlot < Renderer3D.MAX_POINT_LIGHTS) {
                val frac = (f.life / f.maxLife).coerceIn(0f, 1f)
                r3d.setPointLight(flashSlot++, f.x, f.y, f.z, f.r, f.g, f.b, f.intensity * frac * frac, f.falloff)
            }
        }
        r3d.clearPointLights(flashSlot)
    }

    fun clear() {
        flashes.clear()
        r3d.clearPointLights()
    }
}
