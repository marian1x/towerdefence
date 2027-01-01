package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable

/*
 * The rare things of the online world: jewels, artifacts and skins of the Keep.
 *
 * Every one of them is an [Item] with a number of its own, so it can be stolen, traded and followed, but never
 * copied. What drops and whether a jewel holds is decided by the server alone; the phone only shows it.
 */

/** Where an item came from. It never changes, however often the item is traded. */
@Serializable
enum class ItemSource {
    FOUND, WON, EVENT, PURCHASED,
    /** Made by its first owner, or bought with coins in the game. */
    MADE,
}

/** Where an item is at the moment. */
@Serializable
enum class ItemPlace {
    /** At hand. A jewel here can be stolen by a victorious attacker. */
    BAG,
    /** Still on the battlefield at ([Item.x], [Item.y]), until its owner picks it up. */
    GROUND,
    /** A jewel nobody can steal. */
    VAULT,
    /** The skin the Keep wears. */
    WORN,
    /** Promised to somebody on the market. */
    MARKET,
}

/** A single thing a player owns. Its [id] is unique in its world, so it can be moved but never copied. */
@Serializable
data class Item(
    val id: Long,
    val kind: String,
    val source: ItemSource,
    val bornMs: Long,
    val place: ItemPlace = ItemPlace.BAG,
    val x: Float = 0f,
    val y: Float = 0f,
)

enum class Jewel(val kind: String, val label: String, val rgb: Int, /** How often it drops, compared with the others. */ val weight: Int, val effect: String) {
    RUBY("ruby", "Ruby", 0xFF3B4E, 22, "+6% damage of a tower"),
    TOPAZ("topaz", "Topaz", 0xFFB92E, 20, "+4% attack speed of a tower"),
    SAPPHIRE("sapphire", "Sapphire", 0x3F7BFF, 18, "+6% strength and armour of all soldiers"),
    EMERALD("emerald", "Emerald", 0x2FD479, 22, "+10% income of a building"),
    AMETHYST("amethyst", "Amethyst", 0xB05CFF, 16, "+4 health of the Keep, +5% room in the store"),
    /** Fits everywhere and never breaks. */
    DIAMOND("diamond", "Diamond", 0xDDF6FF, 2, "Fits anywhere and never fails"),
    // Fused from three small ones: nobody drops them.
    GREAT_RUBY("great-ruby", "Great Ruby", 0xFF6A5A, 0, "+6% damage of a tower, and it never fails"),
    GREAT_TOPAZ("great-topaz", "Great Topaz", 0xFFD24A, 0, "+4% attack speed of a tower, and it never fails"),
    GREAT_SAPPHIRE("great-sapphire", "Great Sapphire", 0x62A8FF, 0, "+6% strength and armour of all soldiers, and it never fails"),
    GREAT_EMERALD("great-emerald", "Great Emerald", 0x5CF29A, 0, "+10% income of a building, and it never fails"),
    GREAT_AMETHYST("great-amethyst", "Great Amethyst", 0xCF8AFF, 0, "+4 health of the Keep, +5% room in the store, and it never fails"),
    ;

    val great: Boolean get() = ordinal > DIAMOND.ordinal
    /** The small jewel of the same colour. */
    val colour: Jewel get() = if (great) entries[ordinal - DIAMOND.ordinal - 1] else this
    /** What it is worth when it burns, counted in small jewels. A little more than what it was fused from. */
    val worth: Int get() = if (this == DIAMOND) 14 else if (great) 4 else 1

    companion object {
        /** The fused jewel of the same colour as the small one [j]. */
        fun greatOf(j: Jewel): Jewel = entries[DIAMOND.ordinal + 1 + j.ordinal]
        fun of(kind: String): Jewel? = entries.firstOrNull { it.kind == kind }
    }
}

/** Trophies that are joined into weapons and skins of the Keep. */
enum class Artifact(val kind: String, val label: String, val rgb: Int, val fromWarlord: Int, val fromSiege: Int, val text: String) {
    SCALE("scale", "Dragon Scale", 0xD8442E, 32, 0, "Warlords wear them under the armour"),
    GEAR("gear", "Ancient Gear", 0xC8923C, 30, 15, "From an engine nobody can build any more"),
    RUNE("rune", "Frost Rune", 0x6FD8FF, 28, 0, "Cold to the touch, even in a fire"),
    SEAL("seal", "Royal Seal", 0xF2C94C, 0, 75, "Taken from the Keep of another ruler"),
    SHARD("shard", "Star Shard", 0xC79BFF, 10, 10, "Fell from the sky. Very rare"),
    ;

    companion object {
        fun of(kind: String): Artifact? = entries.firstOrNull { it.kind == kind }
    }
}

/** A look of the Keep. [coins] alone buys it, or [coins] and [parts] make it; without both it can only be won. */
enum class KeepSkin(
    val kind: String, val label: String, val text: String, val coins: Int, val parts: Map<Artifact, Int> = emptyMap(),
    /** Colours of the walls and of the ornaments. */
    val wall: Int, val trim: Int,
) {
    MARBLE("skin-marble", "White Marble", "Bright walls with silver battlements", 4_000, wall = 0xF4F1EA, trim = 0xBFD3E6),
    CRIMSON("skin-crimson", "Crimson Citadel", "Dark red walls and golden spires", 12_000, wall = 0xA8323A, trim = 0xF2C14E),
    OBSIDIAN("skin-obsidian", "Obsidian Throne", "Black volcanic glass with glowing veins", 30_000, wall = 0x3A3548, trim = 0xFF6A2B),
    DRAGON("skin-dragon", "Dragon's Lair", "Horns and scales of the beasts you defeated", 10_000, mapOf(Artifact.SCALE to 3, Artifact.SHARD to 1), wall = 0x7E3A2C, trim = 0xFFB03A),
    FROST("skin-frost", "Frost Palace", "Walls of ice that never melt", 10_000, mapOf(Artifact.RUNE to 3, Artifact.SHARD to 1), wall = 0xBFE9FF, trim = 0x58C8FF),
    BLOOD("skin-blood", "Blood Moon Keep", "Only for those who fought under the red moon", 0, wall = 0x5A1E2E, trim = 0xFF3355),
    GOLDEN("skin-golden", "Golden Palace", "Only for the champions of an event", 0, wall = 0xF2C94C, trim = 0xFFF3B0),
    ;

    val event: Boolean get() = coins == 0

    companion object {
        fun of(kind: String): KeepSkin? = entries.firstOrNull { it.kind == kind }
    }
}

/** Weapons on the towers of the Keep, each in [KeepWork.MAX] steps. */
@Serializable
enum class KeepWork(val label: String, val text: String) {
    ARCHERS("Keep Archers", "Marksmen on the battlements"),
    CANNONS("Keep Cannons", "Heavy guns on the corner towers"),
    ;

    /** What step [n] (1 is the first) costs. */
    fun cost(n: Int): KeepWorkCost? = when (this) {
        ARCHERS -> when (n) {
            1 -> KeepWorkCost(2_500, 2, mapOf(Artifact.SCALE to 1, Artifact.SEAL to 1))
            2 -> KeepWorkCost(7_500, 4, mapOf(Artifact.SCALE to 2, Artifact.SEAL to 2))
            3 -> KeepWorkCost(20_000, 6, mapOf(Artifact.SCALE to 3, Artifact.SEAL to 3, Artifact.SHARD to 1))
            else -> null
        }
        CANNONS -> when (n) {
            1 -> KeepWorkCost(4_000, 3, mapOf(Artifact.GEAR to 1, Artifact.SCALE to 1))
            2 -> KeepWorkCost(12_000, 5, mapOf(Artifact.GEAR to 2, Artifact.SCALE to 2))
            3 -> KeepWorkCost(30_000, 7, mapOf(Artifact.GEAR to 3, Artifact.SCALE to 3, Artifact.SHARD to 1))
            else -> null
        }
    }

    companion object {
        const val MAX = 3
    }
}

class KeepWorkCost(val coins: Int, /** The Keep needs this level first. */ val keepLevel: Int, val parts: Map<Artifact, Int>)

/** What a jewel is pressed into. */
@Serializable
enum class ForgeSpot { STRUCTURE, ARMY, KEEP }

/** How the last try with a jewel ended, told only to the one who tried. */
@Serializable
data class Forged(val kind: String, val held: Boolean, /** The step reached, or the one it stays at. */ val level: Int, val spot: ForgeSpot, val x: Int = 0, val y: Int = 0)

/** Something that fell on the battlefield. */
class Find(val kind: String, val x: Float, val y: Float)

/** A raider who fell in a raid, for the finds. */
class Kill(val defId: String, val x: Float, val y: Float)

/** The city and everything its ruler owns after an order, or the reason why nothing changed. */
class ItemOutcome(val city: CityState, val items: List<Item>, val error: String? = null, val forged: Forged? = null, val burning: Burning? = null)

object ItemRules {
    /** Highest step of anything that takes jewels. */
    const val MAX_STEP = 5
    private val chances = intArrayOf(100, 80, 60, 45, 30)

    /** One in so many raiders drops a jewel, in a first raid and in a hunt. */
    const val RAIDER_ONE_IN = 1_500
    const val HUNTED_ONE_IN = 4_500
    const val WARLORD_JEWEL_ONE_IN = 5
    const val WARLORD_ARTIFACT_ONE_IN = 12
    const val HUNTED_WARLORD_ONE_IN = 400
    const val HUNTED_WARLORD_JEWEL_ONE_IN = 150
    /** One taken ruin in so many hides a jewel, and half as many camps. */
    const val RUINS_JEWEL_ONE_IN = 6
    /** One won siege in so many brings an artifact; twice as often if nothing is left of the Keep. */
    const val SIEGE_ARTIFACT_ONE_IN = 10

    /** Percent of success to reach [step]. */
    fun chance(jewel: Jewel, step: Int): Int = if (jewel == Jewel.DIAMOND || jewel.great) 100 else chances[(step - 1).coerceIn(0, chances.size - 1)]

    fun damageMult(power: Int) = 1f + 0.06f * power
    fun rateMult(haste: Int) = 1f + 0.04f * haste
    /** Strength of soldiers in every battle. */
    fun armyMult(armor: Int) = 1f + 0.06f * armor
    /** Part of every blow that a soldier at home feels. */
    fun armyHurt(armor: Int) = 1f - 0.05f * armor
    fun keepHealth(gem: Int) = 4 * gem

    /** Jewels that can be kept where nobody can steal them. */
    fun vaultSlots(keepLevel: Int) = 1 + keepLevel

    fun label(kind: String): String = Jewel.of(kind)?.label ?: Artifact.of(kind)?.label ?: KeepSkin.of(kind)?.label ?: kind
    fun known(kind: String) = Jewel.of(kind) != null || Artifact.of(kind) != null || KeepSkin.of(kind) != null
    val kinds: List<String> get() = Jewel.entries.map { it.kind } + Artifact.entries.map { it.kind } + KeepSkin.entries.map { it.kind }

    // ------------------------------------------------------------------ finding

    private fun jewel(roll: () -> Double): Jewel {
        var n = (roll() * Jewel.entries.sumOf { it.weight }).toInt()
        return Jewel.entries.first { n -= it.weight; n < 0 }
    }

    private fun artifact(roll: () -> Double, weight: (Artifact) -> Int): Artifact {
        var n = (roll() * Artifact.entries.sumOf(weight)).toInt()
        return Artifact.entries.first { n -= weight(it); n < 0 }
    }

    /** Prizes of an event. A diamond can't be won there. */
    internal fun anyJewel(roll: () -> Double): Jewel = jewel(roll).let { if (it == Jewel.DIAMOND) Jewel.RUBY else it }
    internal fun anyArtifact(roll: () -> Double): Artifact = Artifact.entries.let { it[(roll() * it.size).toInt().coerceAtMost(it.size - 1)] }

    /**
     * What fallen raiders leave behind. A raid that was won for the first time ([first]) pays far better than a
     * hunt or a lost raid, which can be repeated as often as one likes. [roll] gives numbers from 0 to 1.
     */
    fun finds(kills: List<Kill>, first: Boolean, luck: Int, event: EventKind? = null, roll: () -> Double): List<Find> {
        if (luck <= 0) return emptyList()
        val out = ArrayList<Find>()
        for (k in kills) {
            val boss = Content.enemy(k.defId).boss
            val better = if (event == EventKind.JEWEL_RAIN) 3 else if (event == EventKind.BLOOD_MOON && boss) 4 else 1
            fun hit(oneIn: Int) = roll() * oneIn * 100 < luck * better
            fun drop(kind: String) { out += Find(kind, k.x.coerceIn(0.6f, BaseGame.WIDTH - 0.6f), k.y.coerceIn(0.6f, BaseGame.HEIGHT - 0.6f)) }
            if (boss) {
                if (hit(if (first) WARLORD_JEWEL_ONE_IN else HUNTED_WARLORD_JEWEL_ONE_IN)) drop(jewel(roll).kind)
                if (hit(if (first) WARLORD_ARTIFACT_ONE_IN else HUNTED_WARLORD_ONE_IN)) drop(artifact(roll) { it.fromWarlord }.kind)
            } else if (hit(if (first) RAIDER_ONE_IN else HUNTED_ONE_IN)) drop(jewel(roll).kind)
        }
        return out
    }

    /** The artifact a won siege brings, or null. */
    fun siegePrize(damage: Int, luck: Int, roll: () -> Double): Artifact? =
        if (roll() * SIEGE_ARTIFACT_ONE_IN * 100 < luck * (if (damage >= 100) 2 else 1)) artifact(roll) { it.fromSiege } else null

    /** The jewel that a taken camp or ruin gives up, or null. */
    fun wildJewel(kind: PoiKind, luck: Int, roll: () -> Double): Jewel? =
        if (roll() * RUINS_JEWEL_ONE_IN * (if (kind == PoiKind.RUINS) 100 else 200) < luck) anyJewel(roll) else null

    /** The jewel a won siege steals: [percent] is the chance if the Keep fell completely. The market is no vault. */
    fun stolen(items: List<Item>, damage: Int, percent: Int, roll: () -> Double): Item? {
        val open = items.filter { Jewel.of(it.kind) != null && (it.place == ItemPlace.BAG || it.place == ItemPlace.GROUND || it.place == ItemPlace.MARKET) }
        if (open.isEmpty() || roll() * 10_000 >= percent * damage) return null
        return open[(roll() * open.size).toInt().coerceAtMost(open.size - 1)]
    }

    /** [item] comes into the hands of the ruler of [city]; a jewel goes to the vault while there is room. */
    fun received(city: CityState, items: List<Item>, item: Item): List<Item> {
        val safe = Jewel.of(item.kind) != null && items.count { it.place == ItemPlace.VAULT } < vaultSlots(city.keepLevel)
        return items.filter { it.id != item.id } + item.copy(place = if (safe) ItemPlace.VAULT else ItemPlace.BAG, x = 0f, y = 0f)
    }

    // ------------------------------------------------------------------ using

    /** Steps [jewel] can still climb at this place, or the reason why it doesn't fit. */
    class Fit(val step: Int, val error: String? = null)

    /** The step that [jewel] would reach on [s]. */
    fun fit(any: Jewel, s: SavedStructure): Fit {
        val jewel = any.colour
        val tower = Content.isTower(s.defId)
        val takes = when {
            s.defId == "wall" || s.defId == "barracks" || tower && Content.tower(s.defId).isSupport -> false
            tower -> jewel == Jewel.RUBY || jewel == Jewel.TOPAZ || jewel == Jewel.DIAMOND
            else -> jewel == Jewel.EMERALD || jewel == Jewel.DIAMOND
        }
        if (!takes) return Fit(0, "This jewel doesn't fit here")
        val step = 1 + (if (usesHaste(jewel, s)) s.haste else s.power)
        return if (step > MAX_STEP) Fit(MAX_STEP, "No jewel can make this any better") else Fit(step)
    }

    /** A diamond goes where the tower has less. */
    private fun usesHaste(jewel: Jewel, s: SavedStructure) =
        jewel.colour == Jewel.TOPAZ || jewel == Jewel.DIAMOND && Content.isTower(s.defId) && s.haste < s.power

    private fun city(jewel: Jewel, own: Jewel, now: Int): Fit = when {
        jewel.colour != own && jewel != Jewel.DIAMOND -> Fit(0, "This jewel doesn't fit here")
        now >= MAX_STEP -> Fit(MAX_STEP, "No jewel can make this any better")
        else -> Fit(now + 1)
    }

    fun fitArmy(jewel: Jewel, city: CityState) = city(jewel, Jewel.SAPPHIRE, city.armor)
    fun fitKeep(jewel: Jewel, city: CityState) = city(jewel, Jewel.AMETHYST, city.keepGem)

    /** Whether the city still has a use for something of this kind. */
    fun useful(city: CityState, kind: String): Boolean {
        val jewel = Jewel.of(kind)
            ?: return Artifact.of(kind)?.let { a -> KeepWork.entries.any { w -> (city.weapons(w) + 1..KeepWork.MAX).any { n -> a in w.cost(n)?.parts.orEmpty() } } } ?: false
        return BurnRules.fuelWanted(city) > 0 || fitArmy(jewel, city).error == null || fitKeep(jewel, city).error == null || city.structures.any { fit(jewel, it).error == null }
    }

    fun has(items: List<Item>, parts: Map<Artifact, Int>) = parts.all { (a, n) -> items.count { it.kind == a.kind && it.place == ItemPlace.BAG } >= n }

    private fun without(items: List<Item>, parts: Map<Artifact, Int>): List<Item> {
        val gone = parts.flatMapTo(HashSet()) { (a, n) -> items.filter { it.kind == a.kind && it.place == ItemPlace.BAG }.take(n).map { it.id } }
        return items.filter { it.id !in gone }
    }

    /** Why the next step of [work] can't be built, or null. */
    fun refusal(work: KeepWork, city: CityState, items: List<Item>): String? {
        val cost = work.cost(city.weapons(work) + 1) ?: return "Nothing more can be added"
        return when {
            city.keepLevel < cost.keepLevel -> "The Keep must reach level ${cost.keepLevel} first"
            !has(items, cost.parts) -> "Artifacts are missing"
            city.coins < cost.coins -> "Not enough coins"
            else -> null
        }
    }

    fun refusal(skin: KeepSkin, city: CityState, items: List<Item>): String? = when {
        skin.event -> "This skin can only be won"
        !has(items, skin.parts) -> "Artifacts are missing"
        city.coins < skin.coins -> "Not enough coins"
        else -> null
    }

    /**
     * Carries out an order that concerns items. [roll] decides whether a jewel holds, [newId] names new items; the
     * phone calls this only to see whether an order makes sense.
     */
    fun order(city: CityState, items: List<Item>, order: CityOrder, now: Long, newId: () -> Long, roll: () -> Double): ItemOutcome {
        fun no(why: String) = ItemOutcome(city, items, why)
        if (city.raid != null) return no("Finish the raid first")
        if (city.siege != null) return no("Finish the siege first")
        fun mine(id: Long) = items.firstOrNull { it.id == id }
        fun burn(id: Long, what: Burning, use: (Jewel) -> CityState): ItemOutcome {
            val item = mine(id)?.takeIf { it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT } ?: return no("You don't have this jewel")
            val jewel = Jewel.of(item.kind) ?: return no("This isn't a jewel")
            BurnRules.refusal(what, jewel, city)?.let { return no(it) }
            return ItemOutcome(used(use(jewel)), items - item, burning = what)
        }
        return when (order) {
            is CityOrder.PickUp -> {
                val item = mine(order.itemId)?.takeIf { it.place == ItemPlace.GROUND } ?: return no("Nothing lies there any more")
                ItemOutcome(city.copy(deeds = city.deeds.copy(finds = city.deeds.finds + 1)), received(city, items, item))
            }
            is CityOrder.Protect -> {
                val item = mine(order.itemId)?.takeIf { Jewel.of(it.kind) != null } ?: return no("You don't have this jewel")
                when {
                    item.place != (if (order.on) ItemPlace.BAG else ItemPlace.VAULT) -> no("This jewel isn't at hand")
                    order.on && items.count { it.place == ItemPlace.VAULT } >= vaultSlots(city.keepLevel) -> no("The vault is full. A higher Keep has more room.")
                    else -> ItemOutcome(city, items.map { if (it.id == item.id) it.copy(place = if (order.on) ItemPlace.VAULT else ItemPlace.BAG) else it })
                }
            }
            is CityOrder.Forge -> forge(city, items, order, ::no, roll)
            is CityOrder.GetSkin -> {
                val skin = KeepSkin.of(order.kind) ?: return no("Unknown skin")
                refusal(skin, city, items)?.let { return no(it) }
                ItemOutcome(city.copy(coins = city.coins - skin.coins), without(items, skin.parts) + Item(newId(), skin.kind, ItemSource.MADE, now))
            }
            is CityOrder.WearSkin -> {
                val worn = items.map { if (it.place == ItemPlace.WORN) it.copy(place = ItemPlace.BAG) else it }
                if (order.itemId == 0L) return ItemOutcome(city.copy(keepSkin = null), worn)
                val item = mine(order.itemId)?.takeIf { KeepSkin.of(it.kind) != null && it.place != ItemPlace.MARKET } ?: return no("You don't have this skin")
                ItemOutcome(city.copy(keepSkin = item.kind), worn.map { if (it.id == item.id) it.copy(place = ItemPlace.WORN) else it })
            }
            is CityOrder.ArmKeep -> {
                refusal(order.work, city, items)?.let { return no(it) }
                val cost = order.work.cost(city.weapons(order.work) + 1) ?: return no("Nothing more can be added")
                val armed = when (order.work) {
                    KeepWork.ARCHERS -> city.copy(keepArchers = city.keepArchers + 1)
                    KeepWork.CANNONS -> city.copy(keepCannons = city.keepCannons + 1)
                }
                // A new weapon comes with its first charges.
                ItemOutcome(armed.copy(coins = city.coins - cost.coins, charges = city.charges + city.rules.charges), without(items, cost.parts))
            }
            is CityOrder.Bless -> burn(order.itemId, Burning.BLESSED) { BurnRules.bless(city, it) }
            is CityOrder.Charge -> burn(order.itemId, Burning.CHARGED) { city.copy(charges = (city.charges + BurnRules.charges(it, city.rules)).coerceAtMost(BurnRules.MOST_CHARGES)) }
            is CityOrder.Fuel -> burn(order.itemId, Burning.FUELED) { city.copy(fuel = city.fuel + it.worth) }
            // Whether the beast comes is up to the server, which asks for the jewel only if it does.
            is CityOrder.Lure -> burn(order.itemId, Burning.LURED) { city }
            is CityOrder.Fuse -> {
                val kind = Jewel.of(order.kind) ?: return no("Unknown jewel")
                val parts = BurnRules.parts(items, kind) ?: return no("This takes ${BurnRules.FUSE} jewels")
                // What was bought stays marked as bought.
                val source = if (parts.any { it.source == ItemSource.PURCHASED }) ItemSource.PURCHASED else ItemSource.MADE
                val made = Item(newId(), kind.kind, source, now)
                ItemOutcome(city.copy(deeds = city.deeds.copy(jewelsUsed = city.deeds.jewelsUsed + parts.size)), received(city, items - parts.toSet(), made), burning = Burning.FUSED)
            }
            else -> no("Unknown order")
        }
    }

    private fun used(city: CityState) = city.copy(deeds = city.deeds.copy(jewelsUsed = city.deeds.jewelsUsed + 1))

    private fun forge(city: CityState, items: List<Item>, o: CityOrder.Forge, no: (String) -> ItemOutcome, roll: () -> Double): ItemOutcome {
        val item = items.firstOrNull { it.id == o.itemId && (it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT) } ?: return no("You don't have this jewel")
        val jewel = Jewel.of(item.kind) ?: return no("This isn't a jewel")
        val s = city.structures.firstOrNull { it.x == o.x && it.y == o.y }
        val fit = when (o.spot) {
            ForgeSpot.STRUCTURE -> when {
                s == null -> Fit(0, "Nothing stands here")
                city.jobAt(o.x, o.y)?.isSite == true -> Fit(0, "Finish the building first")
                else -> fit(jewel, s)
            }
            ForgeSpot.ARMY -> fitArmy(jewel, city)
            ForgeSpot.KEEP -> fitKeep(jewel, city)
        }
        if (fit.error != null) return no(fit.error)
        val held = roll() * 100 < chance(jewel, fit.step)
        val better = if (!held) city else when (o.spot) {
            ForgeSpot.STRUCTURE -> city.copy(structures = city.structures.map {
                if (it !== s) it else if (usesHaste(jewel, it)) it.copy(haste = fit.step) else it.copy(power = fit.step)
            })
            ForgeSpot.ARMY -> city.copy(armor = fit.step)
            ForgeSpot.KEEP -> city.copy(keepGem = fit.step)
        }
        return ItemOutcome(
            used(better), items - item,
            forged = Forged(item.kind, held, if (held) fit.step else fit.step - 1, o.spot, o.x, o.y),
        )
    }
}
