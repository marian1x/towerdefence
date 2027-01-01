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

/** Shares equipment and architecture meshes between the base and realm scenes. */
internal class EraVisuals(private val renderer: Renderer3D, private val models: ModelLibrary) {
    private data class KitKey(val era: Era, val modelName: String, val accent: Int)
    private val kits = HashMap<KitKey, Mesh>()
    private val skylines = HashMap<Era, Mesh>()
    /** Plain paint for the older ages; the lights of the last one shine. */
    private val neonMi = renderer.litInstance(0xFFFFFF, renderer.neonMaterial)

    fun troopModel(defId: String): String = when (defId) {
        "bowman" -> "archer_crew"
        "knight" -> "knight"
        "pikeman" -> "pikeman"
        else -> "swordsman"
    }

    fun equip(model: Model, era: Era, scene: Scene = renderer.scene, skin: ArmorySkin? = null): Int {
        tint(model, era, skin)
        if (era == Era.MEDIEVAL && skin == null) return 0
        val accent = skin?.color ?: era.accentRgb
        val mesh = kits.getOrPut(KitKey(era, model.name, accent)) {
            renderer.upload(MeshBuilder().apply {
                if (era == Era.MEDIEVAL) {
                    box(-0.15f, 0.49f, -0.22f, 0.15f, 0.61f, 0.24f, accent)
                } else troopKit(era, model.name, accent)
            })
        }
        return add(mesh, scene)
    }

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

    fun isVehicle(model: Model, era: Era) = model.name == "knight" && era.index >= Era.INDUSTRIAL.index

    private fun MeshBuilder.troopKit(era: Era, modelName: String, accent: Int) {
        if (modelName == "knight" && era.index >= Era.INDUSTRIAL.index) {
            vehicleKit(era, accent)
            return
        }
        val heavy = modelName == "knight"
        val ranged = modelName == "archer_crew"
        val width = if (heavy) 0.45f else 0.34f
        val pack = when (era) {
            Era.GUNPOWDER -> 0x614033
            Era.INDUSTRIAL -> 0x3D5363
            Era.MODERN -> 0x334647
            else -> 0xE6EAFB
        }
        box(-width / 2f, 0.34f, -0.30f, width / 2f, 0.69f, -0.10f, pack, accent)
        when (era) {
            Era.MEDIEVAL -> Unit
            Era.GUNPOWDER -> {
                prism(8, 0.18f, 0.15f, 0.86f, 0.98f, pack, 0xBD824F)
                box(-0.15f, 0.87f, 0.04f, 0.15f, 0.90f, 0.28f, pack)
            }
            Era.INDUSTRIAL -> {
                cbox(width + 0.16f, 0.25f, 0.57f, 0.72f, pack, accent)
                for (side in listOf(-1f, 1f)) push {
                    translate(side * width * 0.46f, 0f, -0.24f)
                    prism(6, 0.074f, 0.058f, 0.48f, 0.82f, pack, accent)
                }
            }
            Era.MODERN -> {
                cbox(width + 0.16f, 0.27f, 0.57f, 0.70f, pack, accent)
                box(0.10f, 0.65f, -0.27f, 0.14f, 1.14f, -0.23f, 0x354A4A, accent)
                prism(8, 0.19f, 0.17f, 0.83f, 0.99f, pack)
            }
            Era.CYBERPUNK -> {
                for (side in listOf(-1f, 1f)) push {
                    translate(side * (width + 0.11f) * 0.55f, 0f, -0.12f)
                    prism(6, 0.10f, 0.075f, 0.42f, if (heavy) 0.88f else 0.73f, pack, neon(0x58DDEB))
                    ico(0.065f, neon(accent), 0, cy = 0.66f)
                }
                box(-0.18f, 0.81f, 0.12f, 0.18f, 0.87f, 0.19f, neon(0x74E8EF))
            }
        }
        if (ranged) {
            box(-0.24f, 0.44f, -0.31f, -0.16f, 0.98f, -0.21f, pack, accent)
        } else if (heavy) {
            box(-0.29f, 0.52f, -0.14f, 0.29f, 0.66f, 0.13f, pack, accent)
        }
    }

    private fun MeshBuilder.vehicleKit(era: Era, accent: Int) {
        val hull = if (era == Era.CYBERPUNK) 0xE6EAFB else if (era == Era.MODERN) 0x59644E else 0x6A6261
        val hover = era == Era.CYBERPUNK
        val trim = if (hover) 0xC6D0F2 else accent
        for (side in listOf(-1f, 1f)) push {
            translate(side * 0.39f, 0f, 0f)
            cbox(0.23f, 1.15f, if (hover) 0.18f else 0.02f, 0.30f, if (hover) 0x8E9CC6 else 0x263244, if (hover) 0xE6EAFB else 0x626678)
            if (hover) cbox(0.25f, 1.0f, 0.13f, 0.18f, neon(0x4FDCFF))
        }
        cbox(0.73f, 1.01f, 0.22f, 0.45f, hull, trim)
        if (hover) box(-0.3f, 0.3f, 0.505f, 0.3f, 0.36f, 0.52f, neon(accent))
        if (era == Era.INDUSTRIAL) {
            cbox(0.50f, 0.57f, 0.45f, 0.76f, hull, 0x9C8C77)
            box(0.1f, 0.75f, -0.27f, 0.21f, 0.92f, -0.13f, 0x373743)
        } else {
            prism(6, 0.32f, 0.22f, 0.42f, 0.67f, hull, trim)
        }
        box(-0.06f, 0.50f, 0.16f, 0.06f, 0.63f, 0.80f, if (hover) neon(accent) else 0x283544, trim)
    }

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
