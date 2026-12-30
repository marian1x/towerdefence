package com.marian1x.agesofsiege.core

/*
 * Campaign cards: every weapon, skill and troop the player can own. The first win on a level opens its reward card
 * for good. Ownership is derived from the recorded stars, so levels won before cards existed count too.
 */

enum class CardKind(val label: String) { WEAPON("Weapon"), SKILL("Skill"), TROOP("Troop"), RELIC("Relic") }

class Card(val kind: CardKind, val id: String) {
    val ability: Ability? get() = if (kind == CardKind.SKILL) Ability.valueOf(id) else null
    val relic: Relic? get() = if (kind == CardKind.RELIC) Relic.valueOf(id) else null

    val name: String get() = when (kind) {
        CardKind.WEAPON -> Content.tower(id).name
        CardKind.SKILL -> Ability.valueOf(id).label
        CardKind.TROOP -> Content.unit(id).name
        CardKind.RELIC -> Relic.valueOf(id).title
    }

    val description: String get() = when (kind) {
        CardKind.WEAPON -> Content.tower(id).description
        CardKind.SKILL -> Ability.valueOf(id).description
        CardKind.TROOP -> Content.unit(id).description
        CardKind.RELIC -> Relic.valueOf(id).description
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
    ) + Secrets.relics.mapValues { (_, r) -> Card(CardKind.RELIC, r.name) }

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
    /** Tower ids. */
    val weapons: List<String>,
    val skills: List<Ability>,
    val troops: List<String>,
    /** Stone walls come along for free once the player's masons can build Catapults. */
    val walls: Boolean = "catapult" in weapons,
    /** Mastery level (1..10) by card id; cards that are not listed are at level 1. */
    val mastery: Map<String, Int> = emptyMap(),
    /** The commander's rank (more starting gold). */
    val rank: Int = 1,
    /** The treasure of a secret battle that goes along. */
    val relic: Relic? = null,
) {
    fun masteryOf(cardId: String): Int = mastery[cardId] ?: 1

    val cardIds: List<String> get() = weapons + skills.map { it.name } + troops

    /** What this army has no answer to on [level], in words for the player (empty = ready). */
    fun gaps(level: LevelDef): List<String> {
        val foes = level.enemyIds.map { Content.enemy(it) }
        val guns = weapons.map { Content.tower(it) }.filter { !it.isSupport }
        return buildList {
            if (foes.any { it.flying } && guns.none { it.hitsAir }) add("Sky Raiders come here and nothing in your army can hit them.")
            if (foes.count { it.armor == Armor.HEAVY } >= 2 && guns.none { it.damageType == DamageType.ANTI_ARMOR || it.trap }) {
                add("Heavy armor ahead. Bring a Ballista, a Repeater, a Bombard or Spike Traps.")
            }
        }
    }

    companion object {
        const val MAX_WEAPONS = 6
        const val MAX_SKILLS = 3
        const val MAX_TROOPS = 2
        const val MAX_RELICS = 1

        fun limit(kind: CardKind) = when (kind) {
            CardKind.WEAPON -> MAX_WEAPONS
            CardKind.SKILL -> MAX_SKILLS
            CardKind.TROOP -> MAX_TROOPS
            CardKind.RELIC -> MAX_RELICS
        }

        /** Best first: what a player who never chose gets. Cheap towers stay in so the first waves can be met. */
        private val favourites = listOf(
            "archer", "ballista", "frost", "storm", "brazier", "dragon", "repeater", "catapult", "bombard", "banner", "spikes",
            Ability.VOLLEY.name, Ability.METEOR.name, Ability.NOVA.name, Ability.TAR.name, Ability.REINFORCE.name, Ability.RALLY.name,
            "knight", "pikeman", "swordsman", "bowman",
            Relic.CROWN.name, Relic.LANTERN.name, Relic.HAMMER.name, Relic.WINTER.name, Relic.FEATHER.name, Relic.HORN.name,
        )

        fun of(cards: List<Card>, walls: Boolean = cards.any { it.id == "catapult" }) = Loadout(
            weapons = cards.filter { it.kind == CardKind.WEAPON }.map { it.id },
            skills = cards.mapNotNull { it.ability },
            troops = cards.filter { it.kind == CardKind.TROOP }.map { it.id },
            walls = walls,
            relic = cards.firstNotNullOfOrNull { it.relic },
        )

        /** At most [limit] cards of each kind, in the order given. */
        fun within(cards: List<Card>): List<Card> = CardKind.entries.flatMap { k -> cards.filter { it.kind == k }.take(limit(k)) }

        /** A sensible army from everything the player owns. */
        fun pick(owned: List<Card>): List<Card> {
            val chosen = within(owned.sortedBy { favourites.indexOf(it.id) }).map { it.id }
            return owned.filter { it.id in chosen }
        }
    }
}
