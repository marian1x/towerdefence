package com.marian1x.agesofsiege.core

/*
 * Campaign cards: every weapon, skill and troop the player can own. The first win on a level opens its reward card
 * for good. Ownership is derived from the recorded stars, so levels won before cards existed count too.
 */

enum class CardKind(val label: String) { WEAPON("Weapon"), SKILL("Skill"), TROOP("Troop") }

class Card(val kind: CardKind, val id: String) {
    val ability: Ability? get() = if (kind == CardKind.SKILL) Ability.valueOf(id) else null

    val name: String get() = when (kind) {
        CardKind.WEAPON -> Content.tower(id).name
        CardKind.SKILL -> Ability.valueOf(id).label
        CardKind.TROOP -> Content.unit(id).name
    }

    val description: String get() = when (kind) {
        CardKind.WEAPON -> Content.tower(id).description
        CardKind.SKILL -> Ability.valueOf(id).description
        CardKind.TROOP -> Content.unit(id).description
    }

    override fun toString() = "$kind:$id"
}

object Cards {
    private fun weapon(id: String) = Card(CardKind.WEAPON, id)
    private fun skill(a: Ability) = Card(CardKind.SKILL, a.name)
    private fun troop(id: String) = Card(CardKind.TROOP, id)

    /** Owned from the very first battle. */
    val starters: List<Card> = listOf(weapon("archer"), weapon("ballista"), skill(Ability.VOLLEY))

    /** Level id -> the card its first win opens. */
    private val rewards: Map<String, Card> = linkedMapOf(
        "1-1" to troop("swordsman"),
        "1-2" to weapon("catapult"),
        "1-3" to weapon("frost"),
        "1-4" to weapon("repeater"),
        "1-5" to weapon("banner"),
        "1-6" to skill(Ability.TAR),
        "2-1" to weapon("brazier"),
        "2-2" to skill(Ability.NOVA),
        "2-3" to troop("bowman"),
        "2-4" to skill(Ability.REINFORCE),
        "2-5" to weapon("spikes"),
        "2-6" to troop("knight"),
        "3-1" to weapon("storm"),
        "3-2" to skill(Ability.METEOR),
        "3-3" to troop("pikeman"),
        "3-4" to weapon("bombard"),
        "3-5" to skill(Ability.RALLY),
        "3-6" to weapon("dragon"),
    )

    val all: List<Card> = starters + rewards.values
    private val byId = all.associateBy { it.id }

    fun get(id: String): Card? = byId[id]
    fun rewardFor(levelId: String): Card? = rewards[levelId]
    /** The level whose first win opens [card] (null for starters). */
    fun levelFor(card: Card): String? = rewards.entries.firstOrNull { it.value.id == card.id }?.key
}

/**
 * What the player brings into a campaign battle. Null in [BattleSetup] means the level's own fixed gear
 * (Daily, Weekly, Race and Co-op, where everyone plays with the same equipment).
 */
data class Loadout(
    /** Tower ids; walls come along for free and don't count against [MAX_WEAPONS]. */
    val weapons: List<String>,
    val skills: List<Ability>,
    val troops: List<String>,
) {
    companion object {
        const val MAX_WEAPONS = 6
        const val MAX_SKILLS = 3
        const val MAX_TROOPS = 2

        fun of(cards: List<Card>): Loadout {
            val weapons = cards.filter { it.kind == CardKind.WEAPON }.map { it.id }
            return Loadout(
                // The masons that build catapults also build walls.
                weapons = weapons,
                skills = cards.mapNotNull { it.ability },
                troops = cards.filter { it.kind == CardKind.TROOP }.map { it.id },
            )
        }
    }
}
