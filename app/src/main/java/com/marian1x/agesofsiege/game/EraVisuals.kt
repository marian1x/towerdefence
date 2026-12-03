package com.marian1x.agesofsiege.game

import com.google.android.filament.Scene
import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary
import com.marian1x.agesofsiege.engine.Renderer3D

/** Shares equipment and architecture meshes between the base and realm scenes. */
internal class EraVisuals(private val renderer: Renderer3D, private val models: ModelLibrary) {
    private data class KitKey(val era: Era, val modelName: String, val accent: Int)
    private val kits = HashMap<KitKey, Mesh>()
    private val skylines = HashMap<Era, Mesh>()

    fun troopModel(defId: String): String = when (defId) {
        "bowman" -> "archer_crew"
        "knight" -> "warlord"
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
        renderer.createRenderable(mesh, renderer.defaultLit, shadows = false).also { scene.addEntity(it) }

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
            Era.CYBERPUNK -> models.setTint(model, 0.77f, 0.75f, 1.16f)
        }
    }

    fun isVehicle(model: Model, era: Era) = model.name == "warlord" && era.index >= Era.INDUSTRIAL.index

    private fun MeshBuilder.troopKit(era: Era, modelName: String, accent: Int) {
        if (modelName == "warlord" && era.index >= Era.INDUSTRIAL.index) {
            vehicleKit(era, accent)
            return
        }
        val heavy = modelName == "warlord"
        val ranged = modelName == "archer_crew"
        val width = if (heavy) 0.45f else 0.34f
        val pack = when (era) {
            Era.GUNPOWDER -> 0x614033
            Era.INDUSTRIAL -> 0x3D5363
            Era.MODERN -> 0x334647
            else -> 0x282441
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
                    prism(6, 0.10f, 0.075f, 0.42f, if (heavy) 0.88f else 0.73f, pack, 0x58DDEB)
                    ico(0.065f, accent, 0, cy = 0.66f)
                }
                box(-0.18f, 0.81f, 0.12f, 0.18f, 0.87f, 0.19f, 0x74E8EF)
            }
        }
        if (ranged) {
            box(-0.24f, 0.44f, -0.31f, -0.16f, 0.98f, -0.21f, pack, accent)
        } else if (heavy) {
            box(-0.29f, 0.52f, -0.14f, 0.29f, 0.66f, 0.13f, pack, accent)
        }
    }

    private fun MeshBuilder.vehicleKit(era: Era, accent: Int) {
        val hull = if (era == Era.CYBERPUNK) 0x38456F else if (era == Era.MODERN) 0x59644E else 0x6A6261
        val hover = era == Era.CYBERPUNK
        for (side in listOf(-1f, 1f)) push {
            translate(side * 0.39f, 0f, 0f)
            cbox(0.23f, 1.15f, if (hover) 0.18f else 0.02f, 0.30f, 0x263244, if (hover) accent else 0x626678)
        }
        cbox(0.73f, 1.01f, 0.22f, 0.45f, hull, accent)
        if (era == Era.INDUSTRIAL) {
            cbox(0.50f, 0.57f, 0.45f, 0.76f, hull, 0x9C8C77)
            box(0.1f, 0.75f, -0.27f, 0.21f, 0.92f, -0.13f, 0x373743)
        } else {
            prism(6, 0.32f, 0.22f, 0.42f, 0.67f, hull, accent)
        }
        box(-0.06f, 0.50f, 0.16f, 0.06f, 0.63f, 0.80f, 0x283544, accent)
    }

    companion object {
        fun MeshBuilder.structureKit(era: Era, defId: String, w: Int, h: Int, top: Float) {
            if (defId == "wall") {
                val center = (top * 0.8f).coerceAtLeast(0.15f)
                cbox(w * 0.86f, h * 0.79f, center, top + 0.08f, frame(era), era.accentRgb)
                return
            }
            val lowerProfile = defId == "quarry" || defId == "lumber"
            val height = if (lowerProfile) top + 0.24f + era.index * 0.08f else top + era.index * 0.08f
            translate(w * 0.27f, 0f, -h * 0.26f)
            eraTower(era, 0.14f + w * 0.035f, 0.14f, height)
        }

        private fun MeshBuilder.eraTower(era: Era, radius: Float, y: Float, height: Float) {
            val accent = era.accentRgb
            when (era) {
                Era.MEDIEVAL -> Unit
                Era.GUNPOWDER -> {
                    prism(6, radius, radius * 0.78f, y, height, frame(era), accent)
                    cone(6, radius * 1.13f, height, height + 0.25f, 0x80544E)
                }
                Era.INDUSTRIAL -> {
                    prism(8, radius * 0.88f, radius * 0.7f, y, height, frame(era))
                    prism(8, radius, radius, height - 0.17f, height, accent)
                }
                Era.MODERN -> {
                    cbox(radius * 1.7f, radius * 1.74f, y, height, frame(era), accent)
                    cbox(radius * 2.18f, radius * 0.65f, height, height + 0.12f, 0x4C8D89, accent)
                }
                Era.CYBERPUNK -> {
                    cbox(radius * 1.85f, radius * 1.45f, y, height, frame(era), accent)
                    cbox(radius * 0.68f, radius * 1.52f, y + 0.1f, height + 0.14f, 0x5CBBCB, accent)
                    ico(radius * 0.55f, 0x77EBFA, 0, cy = height + 0.2f)
                }
            }
        }

        private fun frame(era: Era) = when (era) {
            Era.MEDIEVAL -> 0x616064
            Era.GUNPOWDER -> 0x686061
            Era.INDUSTRIAL -> 0x3A4658
            Era.MODERN -> 0x45535A
            Era.CYBERPUNK -> 0x252A3F
        }
    }
}
