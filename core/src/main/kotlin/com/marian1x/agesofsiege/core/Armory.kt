package com.marian1x.agesofsiege.core

enum class ArmorySlot(val label: String) {
    TOWERS("Towers"), TROOPS("Troops"), KEEP("Keep")
}

enum class ArmoryUpgrade(val slot: ArmorySlot, val label: String, val benefit: String, val baseCost: Int) {
    SIEGECRAFT(ArmorySlot.TOWERS, "Siegecraft", "+5% tower damage per rank", 100),
    DRILL(ArmorySlot.TROOPS, "Field Drill", "+6% troop damage and expedition power per rank", 100),
    MASONRY(ArmorySlot.KEEP, "Masonry", "+3 Keep HP per rank", 100);

    fun nextCost(rank: Int): Int? = if (rank in 0 until 3) baseCost + rank * 60 else null
}

enum class ArmorySkin(val slot: ArmorySlot, val label: String, val color: Int, val cost: Int) {
    AMBER_TOWERS(ArmorySlot.TOWERS, "Amber Foundry", 0xFFA638, 120),
    JADE_TOWERS(ArmorySlot.TOWERS, "Jade Bastion", 0x4FFFB5, 170),
    AMBER_TROOPS(ArmorySlot.TROOPS, "Amber Guard", 0xFFA638, 120),
    JADE_TROOPS(ArmorySlot.TROOPS, "Jade Guard", 0x4FFFB5, 170),
    AMBER_KEEP(ArmorySlot.KEEP, "Amber Crown", 0xFFA638, 120),
    JADE_KEEP(ArmorySlot.KEEP, "Jade Citadel", 0x4FFFB5, 170);
}

data class ArmoryBonuses(val towerRank: Int = 0, val troopRank: Int = 0, val keepRank: Int = 0) {
    val towerDamage: Float get() = 1f + towerRank * 0.05f
    val troopPower: Float get() = 1f + troopRank * 0.06f
    val keepHp: Int get() = 3 * keepRank
}
