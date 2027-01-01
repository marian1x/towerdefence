package com.marian1x.agesofsiege.game

import com.google.android.filament.Scene
import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.MeshBuilder.Companion.neon
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary
import com.marian1x.agesofsiege.engine.Renderer3D

/** What the soldiers and the skyline of every age look like, in the base and in the realm. */
internal class EraVisuals(private val renderer: Renderer3D, private val models: ModelLibrary) {
    private val skylines = HashMap<Era, Mesh>()
    /** Plain paint for the older ages; the lights of the last one shine. */
    private val neonMi = renderer.litInstance(0xFFFFFF, renderer.neonMaterial)

    /** Every age has its own soldiers (tools/blender/ages.py); pikemen only fight in the campaign. */
    fun troopModel(defId: String, era: Era): String {
        val name = when (defId) {
            "bowman" -> "archer_crew"
            "knight" -> "knight"
            "pikeman" -> return "pikeman"
            else -> "swordsman"
        }
        return if (era == Era.MEDIEVAL) name else "${name}_${era.name.lowercase()}"
    }

    /** Soldiers keep their own colours unless they wear a skin of the Armory. */
    fun dress(model: Model, skin: ArmorySkin?) = tint(model, Era.MEDIEVAL, skin)

    fun skyline(era: Era, scene: Scene): Int {
        if (era == Era.MEDIEVAL) return 0
        val mesh = skylines.getOrPut(era) {
            renderer.upload(MeshBuilder().apply {
                for (side in listOf(-1f, 1f)) push {
                    translate(side * 0.76f, 0f, -0.5f)
                    eraTower(era, 0.26f, 0.25f, 1.65f + era.index * 0.22f)
                }
                translate(0f, 0f, -0.76f)
                eraTower(era, 0.38f, 0.24f, 2.4f + era.index * 0.19f)
            })
        }
        return add(mesh, scene)
    }

    private fun add(mesh: Mesh, scene: Scene): Int =
        renderer.createRenderable(mesh, neonMi, shadows = false).also { scene.addEntity(it) }

    fun tint(model: Model, era: Era, skin: ArmorySkin? = null) {
        if (skin != null) {
            val color = skin.color
            models.setTint(model, 0.52f + (color shr 16 and 255) / 390f,
                0.52f + (color shr 8 and 255) / 390f, 0.52f + (color and 255) / 390f)
            return
        }
        when (era) {
            Era.MEDIEVAL -> models.setTint(model, 1f, 1f, 1f)
            Era.GUNPOWDER -> models.setTint(model, 1.06f, 0.84f, 0.71f)
            Era.INDUSTRIAL -> models.setTint(model, 0.76f, 0.88f, 1.05f)
            Era.MODERN -> models.setTint(model, 0.72f, 0.92f, 0.88f)
            Era.CYBERPUNK -> models.setTint(model, 1.12f, 1.16f, 1.34f)
        }
    }

    /** Vehicles have no skeleton: they roll and recoil as a whole. */
    fun isVehicle(model: Model) = !model.hasAnimation("idle")

    companion object {
        fun MeshBuilder.structureKit(era: Era, defId: String, w: Int, h: Int, top: Float) {
            if (defId == "wall") {
                // Plates bolted around the masonry; the battlements stay free.
                cbox(w * 1f, h * 0.8f, 0.17f, 0.3f, frame(era))
                cbox(w * 1f, h * 0.82f, 0.215f, 0.255f, era.accentRgb)
                for (x in listOf(-0.42f, 0.42f)) push {
                    translate(x * w, 0f, 0f)
                    cbox(0.09f, h * 0.84f, 0.05f, 0.5f, frame(era))
                }
                return
            }
            // A chimney or mast behind the ridge, just clear of the roof.
            translate(w * 0.27f, 0f, -h * 0.26f)
            eraTower(era, 0.075f + w * 0.015f, 0.1f, top.coerceIn(0.55f, 1.05f) + 0.1f)
        }

        private fun MeshBuilder.eraTower(era: Era, radius: Float, y: Float, height: Float) {
            val accent = era.accentRgb
            val tall = height - y
            fun band(at: Float, r: Float, color: Int) = prism(8, r, r, y + tall * at - radius * 0.22f, y + tall * at + radius * 0.22f, color)
            when (era) {
                Era.MEDIEVAL -> Unit
                Era.GUNPOWDER -> {
                    // Brick chimney with stone collars.
                    prism(8, radius * 1.1f, radius * 0.82f, y, height, 0xA8604A)
                    band(0.04f, radius * 1.3f, 0xB9AFA4)
                    band(0.62f, radius * 1.02f, 0xC9BEB0)
                    prism(8, radius * 0.92f, radius * 1.16f, height - radius * 0.5f, height, 0xC9BEB0, 0x4A3A36)
                }
                Era.INDUSTRIAL -> {
                    // Riveted steel stack with brass hoops and a sooty mouth.
                    prism(10, radius, radius * 0.78f, y, height, 0x8391A6)
                    band(0.04f, radius * 1.25f, 0x66758A)
                    band(0.45f, radius * 0.98f, 0xD0A050)
                    band(0.75f, radius * 0.92f, 0xD0A050)
                    prism(10, radius * 0.8f, radius * 1.05f, height - radius * 0.55f, height, 0x66758A, 0x353A46)
                }
                Era.MODERN -> {
                    // White mast: teal bands, a thin antenna and a panel.
                    prism(8, radius * 0.9f, radius * 0.6f, y, y + tall * 0.72f, 0xE2E8EE)
                    band(0.3f, radius * 0.9f, accent)
                    band(0.72f, radius * 0.95f, 0x90A0AE)
                    prism(6, radius * 0.24f, radius * 0.16f, y + tall * 0.72f, height + radius, 0xAAB8C4)
                    cbox(radius * 1.9f, radius * 0.3f, y + tall * 0.8f, y + tall * 0.95f, accent)
                    ico(radius * 0.28f, 0xFF5C4A, 0, cy = height + radius)
                }
                Era.CYBERPUNK -> {
                    // Slim white pylon with light bands and a bright crystal.
                    prism(6, radius * 1.05f, radius * 0.55f, y, height, 0xE6EAFB)
                    band(0.04f, radius * 1.3f, 0xB4BFE4)
                    band(0.35f, radius * 0.98f, neon(0x5CE0F4))
                    band(0.68f, radius * 0.82f, neon(accent))
                    ico(radius * 0.62f, neon(0x9CF4FF), 0, cy = height + radius * 0.5f)
                }
            }
        }

        private fun frame(era: Era) = when (era) {
            Era.MEDIEVAL -> 0x616064
            Era.GUNPOWDER -> 0x9A8E88
            Era.INDUSTRIAL -> 0x74839A
            Era.MODERN -> 0xA8B6C0
            Era.CYBERPUNK -> 0xD3DAF0
        }
    }
}
