package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable

/** What a boon helps with (the UI colours cards by it). */
enum class BoonKind { OFFENSE, ECONOMY, DEFENSE, COMMAND }

/**
 * Spoils of War: in Endless every [Spoils.EVERY] cleared waves, and once halfway through a campaign battle, the
 * player picks one of three boons that last for the rest of the battle. A boon can be taken again up to [maxStacks] times.
 */
@Serializable
enum class Boon(
    val title: String,
    val description: String,
    val kind: BoonKind,
    val maxStacks: Int,
    /** Towers that get [damagePerStack] (empty = not a tower damage boon). */
    val towers: Set<String> = emptySet(),
    val damagePerStack: Float = 0f,
) {
    FLETCHERS("Fletchers' Guild", "Archer, Ballista and Repeater towers deal +15% damage.", BoonKind.OFFENSE, 3,
        setOf("archer", "ballista", "repeater"), 0.15f),
    BLACK_POWDER("Black Powder", "Catapults, Bombards and fire weapons deal +15% damage.", BoonKind.OFFENSE, 3,
        setOf("catapult", "brazier", "bombard", "dragon"), 0.15f),
    FROST_RUNES("Frost Runes", "Frost Spires deal +20% damage and chill 0.5 s longer.", BoonKind.OFFENSE, 2,
        setOf("frost"), 0.20f),
    WAR_DRUMS("War Drums", "Every tower attacks 10% faster.", BoonKind.OFFENSE, 3),
    EAGLE_EYE("Eagle Eye", "Every tower gains +0.4 range.", BoonKind.OFFENSE, 2),
    PLUNDER("Plunder", "Kills pay 20% more gold.", BoonKind.ECONOMY, 3),
    WAR_TAXES("War Taxes", "Cleared waves pay 50% more gold.", BoonKind.ECONOMY, 2),
    TREASURY("Royal Treasury", "After each wave, gain 10% of your unspent gold (up to ${Spoils.TREASURY_CAP}).", BoonKind.ECONOMY, 1),
    WAR_CHEST("War Chest", "Gain gold right now: 60 + 12 for every wave.", BoonKind.ECONOMY, Int.MAX_VALUE),
    MASONS("Master Masons", "Tower upgrades cost 15% less.", BoonKind.ECONOMY, 2),
    BASTION("Bastion", "The Keep gains +5 max health and heals 5.", BoonKind.DEFENSE, 3),
    MENDING("Mending", "Repair 8 health of the Keep.", BoonKind.DEFENSE, Int.MAX_VALUE),
    QUICK_COMMAND("Quick Command", "Abilities recharge 20% faster.", BoonKind.COMMAND, 2),
    DRILL("Drilled Ranks", "Your squads fight 25% harder and are 25% tougher.", BoonKind.COMMAND, 2),
    ;

    val repeatable: Boolean get() = maxStacks == Int.MAX_VALUE
}

object Spoils {
    /** A choice after every this many cleared waves. */
    const val EVERY = 5
    const val OFFER_SIZE = 3
    const val TREASURY_CAP = 120

    fun warChestGold(wave: Int) = 60 + 12 * wave

    /**
     * The boons offered after clearing wave [cleared]. Seeded by the battle seed and the wave (not the battle RNG),
     * so the offer never changes how the battle itself plays out.
     */
    fun offer(seed: Long, cleared: Int, eligible: List<Boon>): List<Boon> {
        val rng = Rng(seed * 6364136223846793005L + cleared * 1442695040888963407L + 0x5EED)
        val pool = eligible.toMutableList()
        val out = ArrayList<Boon>(OFFER_SIZE)
        while (out.size < OFFER_SIZE && pool.isNotEmpty()) out += pool.removeAt(rng.nextInt(pool.size))
        return out
    }
}
