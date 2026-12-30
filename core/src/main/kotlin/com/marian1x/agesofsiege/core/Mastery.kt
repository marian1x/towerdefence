package com.marian1x.agesofsiege.core

import kotlin.math.max

/*
 * Mastery: every weapon, skill and troop card grows with use, from level 1 to 10. Each level makes it 2% better and
 * levels 5 and 10 add something new. The commander has a rank of their own that also rises after a lost battle.
 * Only battles with the player's own cards use it (see [Loadout]); shared-gear modes stay equal for everyone.
 */

/** What a card learns at mastery level 5 or 10. */
class MasteryPerk(
    val name: String,
    val benefit: String,
    /** Combat traits of a weapon, added to those of its specialization. */
    val traits: SpecProfile? = null,
)

/** Mastery points a card earned in one battle. */
class MasteryGain(val card: Card, val points: Int, val xpBefore: Int, val xpAfter: Int) {
    val levelBefore get() = Mastery.level(xpBefore)
    val levelAfter get() = Mastery.level(xpAfter)
    val leveledUp get() = levelAfter > levelBefore
}

/** Commander experience from one battle. */
class CommanderGain(val points: Int, val xpBefore: Int, val xpAfter: Int) {
    val rankBefore get() = Commander.rank(xpBefore)
    val rankAfter get() = Commander.rank(xpAfter)
    val rankedUp get() = rankAfter > rankBefore
}

object Mastery {
    const val MAX_LEVEL = 10
    const val FIRST_PERK = 5
    /** What each level above the first adds: weapon damage, troop health and damage, faster skills. */
    const val LEVEL_BONUS = 0.02f

    const val POINTS_KILL = 1
    const val POINTS_BOSS = 10
    const val POINTS_TROOP_KILL = 2
    const val POINTS_CAST = 6
    /** For every type that stands on the battlefield when a wave is cleared (support towers learn too). */
    const val POINTS_WAVE = 2

    /** Points needed for levels 1..10. */
    private val thresholds = intArrayOf(0, 25, 70, 140, 240, 370, 530, 720, 950, 1250)

    fun level(xp: Int): Int = thresholds.count { xp >= it }.coerceIn(1, MAX_LEVEL)
    fun xpFor(level: Int): Int = thresholds[level.coerceIn(1, MAX_LEVEL) - 1]

    /** 0..1 on the way to the next level (1 at the top). */
    fun progress(xp: Int): Float {
        val l = level(xp)
        if (l >= MAX_LEVEL) return 1f
        return (xp - xpFor(l)).toFloat() / (xpFor(l + 1) - xpFor(l))
    }

    fun bonus(level: Int): Float = LEVEL_BONUS * (level.coerceIn(1, MAX_LEVEL) - 1)

    /** Short text for what the levels have given so far. */
    fun bonusText(card: Card, level: Int): String {
        val p = (bonus(level) * 100).toInt()
        return when (card.kind) {
            CardKind.WEAPON -> if (Content.tower(card.id).isSupport) "+$p% aura" else "+$p% damage"
            CardKind.SKILL -> "$p% faster recharge"
            CardKind.TROOP -> "+$p% health and damage"
            CardKind.RELIC -> ""
        }
    }

    private fun weapon(name: String, benefit: String, traits: SpecProfile) = MasteryPerk(name, benefit, traits)
    private fun t(
        damage: Float = 1f, range: Float = 0f, rate: Float = 1f, splash: Float = 0f, targets: Int = 0, pierce: Float = 0f, boss: Float = 0f,
        chill: Float = 0f, brittle: Float = 0f, burn: Float = 0f, burnFor: Float = 0f, shred: Float = 0f,
    ) = SpecProfile(
        "", "", damageMult = damage, rangeBonus = range, fireRateMult = rate, splashBonus = splash, extraTargets = targets, armorPierce = pierce,
        bossDamageBonus = boss, chillBonusSec = chill, brittleSeconds = brittle, burnDps = burn, burnSeconds = burnFor, shredPerHit = shred,
    )

    /** Card id -> what it learns at level 5 and at level 10. */
    private val perks: Map<String, Pair<MasteryPerk, MasteryPerk>> = mapOf(
        "archer" to (weapon("Steel Tips", "Arrows bite deeper into heavy armor", t(pierce = 0.20f)) to
            weapon("Master Archers", "+20% attack speed", t(rate = 1.20f))),
        "ballista" to (weapon("Broadheads", "+20% damage to bosses and rams", t(boss = 0.20f)) to
            weapon("Siege Winch", "+20% damage", t(damage = 1.20f))),
        "catapult" to (weapon("Wide Impact", "+0.25 splash radius", t(splash = 0.25f)) to
            weapon("Burning Boulders", "Boulders set raiders on fire", t(burn = 7f, burnFor = 3f))),
        "frost" to (weapon("Deep Cold", "Chills 0.8 s longer", t(chill = 0.8f)) to
            weapon("Cracked Ice", "Hit raiders take 25% more damage for a moment", t(brittle = 1.6f))),
        "repeater" to (weapon("Oiled Crank", "+10% attack speed", t(rate = 1.10f)) to
            weapon("Rending Bolts", "Every bolt wears armor down", t(shred = 0.04f))),
        "banner" to (weapon("Tall Banner", "Reaches 0.5 tiles further", t(range = 0.5f)) to
            weapon("Hymn of War", "The aura is 40% stronger", t(damage = 1.4f))),
        "brazier" to (weapon("Hot Coals", "Raiders keep burning for 3 s", t(burn = 6f, burnFor = 3f)) to
            weapon("Bonfire", "+0.3 fire radius and +10% damage", t(damage = 1.10f, splash = 0.30f))),
        "spikes" to (weapon("Whetted Spikes", "+15% damage", t(damage = 1.15f)) to
            weapon("Cruel Barbs", "Wounded raiders take more damage from everything", t(shred = 0.06f))),
        "storm" to (weapon("Long Arc", "Lightning jumps to one more raider", t(targets = 1)) to
            weapon("Thunderclap", "+20% damage", t(damage = 1.20f))),
        "bombard" to (weapon("Grapeshot", "+0.25 blast radius", t(splash = 0.25f)) to
            weapon("Drilled Gunners", "+20% attack speed", t(rate = 1.20f))),
        "dragon" to (weapon("White Flame", "The fire burns 50% hotter", t(burn = 18f, burnFor = 3.5f)) to
            weapon("Ancient Dragon", "+15% damage and +0.4 range", t(damage = 1.15f, range = 0.4f))),

        Ability.VOLLEY.name to (MasteryPerk("Heavy Arrows", "+25% damage") to MasteryPerk("Second Volley", "A second rain of arrows follows")),
        Ability.TAR.name to (MasteryPerk("Deep Pit", "Lasts 3 s longer") to MasteryPerk("Boiling Tar", "Raiders in the tar take 25% more damage")),
        Ability.NOVA.name to (MasteryPerk("Long Winter", "Freezes 1 s longer") to MasteryPerk("Ice Shards", "Also deals damage to everyone it freezes")),
        Ability.REINFORCE.name to (MasteryPerk("Fourth Spear", "Four militiamen come") to MasteryPerk("Home Guard", "They stay 12 s longer")),
        Ability.METEOR.name to (MasteryPerk("Iron Core", "+30% damage") to MasteryPerk("Star Caller", "Ready again 25% sooner")),
        Ability.RALLY.name to (MasteryPerk("Long Call", "Lasts 4 s longer") to MasteryPerk("Battle Cry", "Heals every soldier in the field")),

        "swordsman" to (MasteryPerk("Shield Wall", "+25% health") to MasteryPerk("One More Shield", "A fourth soldier joins the squad")),
        "bowman" to (MasteryPerk("Longbows", "+25% damage") to MasteryPerk("One More Bow", "A fourth soldier joins the squad")),
        "knight" to (MasteryPerk("Fresh Horses", "Fallen knights return 35% sooner") to MasteryPerk("One More Lance", "A third knight joins the squad")),
        "pikeman" to (MasteryPerk("Braced Pikes", "+25% damage") to MasteryPerk("One More Pike", "A fourth soldier joins the squad")),
    )

    fun perksOf(cardId: String): Pair<MasteryPerk, MasteryPerk>? = perks[cardId]

    /** The next special effect a card is working towards, with the level that brings it. */
    fun nextPerk(cardId: String, level: Int): Pair<Int, MasteryPerk>? {
        val (five, ten) = perks[cardId] ?: return null
        return when {
            level < FIRST_PERK -> FIRST_PERK to five
            level < MAX_LEVEL -> MAX_LEVEL to ten
            else -> null
        }
    }

    /** Combat traits a weapon has at mastery [level] (null = none yet). */
    fun traits(towerId: String, level: Int): SpecProfile? {
        val (five, ten) = perks[towerId] ?: return null
        val a = five.traits?.takeIf { level >= FIRST_PERK } ?: return null
        val b = ten.traits?.takeIf { level >= MAX_LEVEL } ?: return a
        return merge(a, b)
    }

    /** Both sets of traits at once. */
    fun merge(a: SpecProfile, b: SpecProfile) = SpecProfile(
        a.name, a.benefit,
        damageMult = a.damageMult * b.damageMult,
        rangeBonus = a.rangeBonus + b.rangeBonus,
        fireRateMult = a.fireRateMult * b.fireRateMult,
        splashBonus = a.splashBonus + b.splashBonus,
        extraTargets = a.extraTargets + b.extraTargets,
        armorPierce = a.armorPierce + b.armorPierce,
        bossDamageBonus = a.bossDamageBonus + b.bossDamageBonus,
        chillBonusSec = a.chillBonusSec + b.chillBonusSec,
        deepSlow = a.deepSlow || b.deepSlow,
        brittleSeconds = max(a.brittleSeconds, b.brittleSeconds),
        burnDps = max(a.burnDps, b.burnDps),
        burnSeconds = max(a.burnSeconds, b.burnSeconds),
        shredPerHit = a.shredPerHit + b.shredPerHit,
    )
}

/** The player's own rank. */
object Commander {
    const val MAX_RANK = 50
    /** Every rank above the first starts campaign battles with this much more gold. */
    const val GOLD_PER_RANK = 0.01f
    /** One Glory for every few ranks. */
    const val GLORY_EVERY = 3

    /** Experience needed for [rank]: 150, 350, 600, 900... */
    fun xpFor(rank: Int): Int {
        val n = rank.coerceIn(1, MAX_RANK) - 1
        return 25 * n * (n + 5)
    }

    fun rank(xp: Int): Int {
        var r = 1
        while (r < MAX_RANK && xp >= xpFor(r + 1)) r++
        return r
    }

    fun progress(xp: Int): Float {
        val r = rank(xp)
        if (r >= MAX_RANK) return 1f
        return (xp - xpFor(r)).toFloat() / (xpFor(r + 1) - xpFor(r))
    }

    /** A lost battle still pays for the waves that were held. */
    fun points(wavesCleared: Int, won: Boolean, stars: Int, mode: LevelMode): Int {
        val base = 8 * wavesCleared.coerceAtLeast(0) + if (won) 40 + 20 * stars else 0
        return if (mode == LevelMode.HEROIC || mode == LevelMode.IRON) base * 3 / 2 else base
    }

    fun title(rank: Int): String = when {
        rank >= 40 -> "Legend"
        rank >= 30 -> "High Marshal"
        rank >= 20 -> "Marshal"
        rank >= 12 -> "General"
        rank >= 7 -> "Captain"
        rank >= 3 -> "Sergeant"
        else -> "Recruit"
    }
}
