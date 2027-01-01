package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary

/** What the soldiers and the buildings of every age look like, in the base and in the realm. */
internal class EraVisuals(private val models: ModelLibrary) {
    /** Every age has its own soldiers (tools/blender/ages.py); pikemen only fight in the campaign. */
    fun troopModel(defId: String, era: Era): String = when (defId) {
        "bowman" -> ofAge("archer_crew", era)
        "knight" -> ofAge("knight", era)
        "pikeman" -> "pikeman"
        else -> ofAge("swordsman", era)
    }

    /** The building or soldier [name] as it looks in [era] (tools/blender/era_*.py). */
    fun ofAge(name: String, era: Era): String = if (era == Era.MEDIEVAL) name else "${name}_${era.name.lowercase()}"

    /** The Keep of the Middle Ages grows by its corner towers; the later ones have three sizes. */
    fun keepModel(era: Era, level: Int): String =
        if (era == Era.MEDIEVAL) "keep" else ofAge("keep_${if (level <= 1) 1 else if (level <= 3) 2 else 3}", era)

    /** The colours of a skin of the Armory, or none. */
    fun dress(model: Model, skin: ArmorySkin?) {
        if (skin == null) return models.setTint(model, 1f, 1f, 1f)
        val color = skin.color
        models.setTint(model, 0.52f + (color shr 16 and 255) / 390f, 0.52f + (color shr 8 and 255) / 390f, 0.52f + (color and 255) / 390f)
    }

    /** Vehicles have no skeleton: they roll and recoil as a whole. */
    fun isVehicle(model: Model) = !model.hasAnimation("idle")
}
