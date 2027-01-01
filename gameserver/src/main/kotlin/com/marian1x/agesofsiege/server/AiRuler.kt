package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Ability
import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.Charm
import com.marian1x.agesofsiege.core.CityBattle
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityOutcome
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.ForgeSpot
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemPlace
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.core.KeepWork
import com.marian1x.agesofsiege.core.SeasonRules
import com.marian1x.agesofsiege.core.SiegeAction
import com.marian1x.agesofsiege.core.SiegeArmy
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.TowerSpecialization
import com.marian1x.agesofsiege.core.WorldTime
import kotlinx.serialization.Serializable
import java.util.Random
import kotlin.math.hypot

/** How well a ruler played by the server knows the game, and how often it looks after its city. */
@Serializable
enum class AiLevel(internal val restMinutes: Int, internal val sleepHours: Int, internal val raids: Int, internal val siegeChance: Double) {
    EASY(300, 9, 1, 0.2), NORMAL(120, 8, 2, 0.4), HARD(45, 5, 3, 0.65),
}

/** What the server remembers about a ruler it plays itself. */
@Serializable
internal data class AiMind(val level: AiLevel, /** The next visit to the city. */ val nextMs: Long)

/** The rulers played by the server in one world, set by the keeper. */
@Serializable
data class AiRules(
    val count: Int = 0,
    /** Null = a mixture. */
    val level: AiLevel? = null,
    /** [count] is the number of all rulers: an AI leaves whenever a real player arrives. */
    val makeRoom: Boolean = true,
    /** They attack other rulers, real ones too. */
    val sieges: Boolean = true,
    /** A new AI begins as if it had been here for this many days already (never longer than the world itself). */
    val headStartDays: Int = 3,
) {
    fun sane() = copy(count = count.coerceIn(0, 50), headStartDays = headStartDays.coerceIn(0, 60))
}

/**
 * Plays a city the way a player would: it looks in now and then, pays for what it can afford, keeps the builders
 * busy, fights the next raids when it expects to win them and attacks others with its soldiers. It uses the same
 * orders as a phone and gets nothing for free; only the head start of a new AI is simulated quickly.
 */
internal class AiRuler(private val random: Random) {
    companion object {
        private val NAMES = listOf(
            "Aldric", "Ysolde", "Casimir", "Brunhild", "Leofric", "Isaura", "Radomir", "Sunniva", "Baldwin", "Ottilie", "Ragnar", "Melisende",
            "Ansgar", "Eudora", "Bogdan", "Rosalind", "Tancred", "Zorana", "Godric", "Philippa", "Lothar", "Ingrid", "Mircea", "Avelina",
            "Osric", "Theodora", "Hakon", "Gisela", "Dragomir", "Emmeline", "Wulfric", "Adelheid", "Cormac", "Liutgard", "Stefan", "Matilda",
            "Eadric", "Sigrun", "Vasile", "Constance", "Roderick", "Helisende", "Igor", "Beatrix", "Alaric", "Thyra", "Florian", "Ermengard",
            "Gareth", "Ludmila", "Neagoe", "Oriana", "Perceval", "Runa", "Sorin", "Tiberia", "Ulric", "Valeria", "Yaroslav", "Zelinda",
        )
        private val TOWERS = mapOf(
            AiLevel.EASY to listOf("archer", "archer", "ballista", "archer", "catapult", "archer"),
            AiLevel.NORMAL to listOf("archer", "ballista", "catapult", "archer", "frost", "repeater"),
            AiLevel.HARD to listOf("archer", "ballista", "archer", "repeater", "catapult", "frost", "banner", "ballista", "brazier", "repeater"),
        )
        private const val HOUR = CityRules.HOUR_MS
    }

    fun name(taken: Set<String>): String {
        val free = NAMES.filter { it !in taken }
        if (free.isNotEmpty()) return free[random.nextInt(free.size)]
        return generateSequence(2) { it + 1 }.flatMap { n -> NAMES.asSequence().map { "$it $n" } }.first { it !in taken }
    }

    /** When a ruler who is at the keyboard at [now] comes back. Everybody sleeps, but not at the same hours. */
    fun next(level: AiLevel, owner: String, now: Long): Long {
        var t = now + (level.restMinutes * 60_000L * (0.6 + 0.8 * random.nextDouble())).toLong()
        val bedtime = Math.floorMod(owner.hashCode(), 24)
        val hour = Math.floorMod(t / HOUR - bedtime, 24L).toInt()
        if (hour < level.sleepHours) t += (level.sleepHours - hour) * HOUR + random.nextInt(40) * 60_000L
        return t
    }

    class Visit(val city: CityState, /** Raids that were fought, for the finds. */ val battles: List<CityBattle>)

    /** One visit: everything the ruler does with its own city. [city] is up to date and in no battle. */
    fun visit(city: CityState, level: AiLevel): Visit {
        var c = work(city, level)
        val battles = ArrayList<CityBattle>()
        repeat(level.raids) { n ->
            // Stuck at a raid that is too strong: an old wave still brings a few coins, and sometimes a jewel.
            val fought = raid(c, level, hunt = false) ?: (if (n == 0 && level != AiLevel.EASY && c.wave > 5) raid(c, level, hunt = true) else null) ?: return Visit(c, battles)
            fought.battle?.let { battles += it }
            val stuck = fought.city.wave == c.wave
            c = work(fought.city, level)
            if (stuck) return Visit(c, battles)
        }
        return Visit(c, battles)
    }

    /** The ruler picks up what was found, uses the jewels and adorns the Keep. */
    fun treasures(a: Account, level: AiLevel, now: Long, newId: () -> Long): Account {
        var city = a.city
        var items = a.items
        fun act(order: CityOrder): Boolean {
            val out = ItemRules.order(city, items, order, now, newId, random::nextDouble)
            if (out.error != null) return false
            city = out.city
            items = out.items
            return true
        }
        for (item in items.filter { it.place == ItemPlace.GROUND }) act(CityOrder.PickUp(item.id))
        for (item in items.filter { it.place == ItemPlace.BAG || it.place == ItemPlace.VAULT }) {
            val jewel = Jewel.of(item.kind) ?: continue
            // The Ark comes first; what fits nowhere is burned where it helps.
            (if (BurnRules.fuelWanted(city) > 0) CityOrder.Fuel(item.id) else place(city, jewel, item, level) ?: burn(city, jewel, item))?.let(::act)
        }
        // Coins for the next great work come first.
        val kept = SeasonRules.next(city)?.coins ?: 0
        for (work in KeepWork.entries) if (ItemRules.refusal(work, city, items) == null && city.coins - (work.cost(city.weapons(work) + 1)?.coins ?: 0) >= kept) act(CityOrder.ArmKeep(work))
        if (city.keepSkin == null) {
            // Vain, but not reckless.
            items.firstOrNull { KeepSkin.of(it.kind) != null && it.place == ItemPlace.BAG }?.let { act(CityOrder.WearSkin(it.id)) }
                ?: KeepSkin.entries.firstOrNull { ItemRules.refusal(it, city, items) == null && city.coins >= it.coins * 3 / 2 + kept }?.let { act(CityOrder.GetSkin(it.kind)) }
        }
        return a.copy(city = city, items = items)
    }

    /** Some of the jewels without a use are kept for the market. */
    private fun burn(city: CityState, jewel: Jewel, item: Item): CityOrder? = when {
        city.rules.charges > 0 && city.charges < 5 && city.keepArchers + city.keepCannons > 0 -> CityOrder.Charge(item.id)
        random.nextInt(3) == 0 && BurnRules.blessings(jewel).none { city.blessedUntil(it) > city.updatedMs } -> CityOrder.Bless(item.id)
        else -> null
    }

    private fun place(city: CityState, jewel: Jewel, item: Item, level: AiLevel): CityOrder? {
        if (jewel.colour != Jewel.AMETHYST && ItemRules.fitArmy(jewel, city).error == null && (jewel.colour == Jewel.SAPPHIRE || city.armor == ItemRules.MAX_STEP - 1)) {
            return CityOrder.Forge(item.id, ForgeSpot.ARMY)
        }
        if (jewel.colour == Jewel.AMETHYST) return if (ItemRules.fitKeep(jewel, city).error == null) CityOrder.Forge(item.id, ForgeSpot.KEEP) else null
        val fitting = city.structures.filter { ItemRules.fit(jewel, it).error == null && city.jobAt(it.x, it.y)?.isSite != true }
        if (fitting.isEmpty()) return null
        val best = if (level == AiLevel.EASY) fitting[random.nextInt(fitting.size)] else fitting.maxWith(compareBy({ it.level }, { it.kills }))
        return CityOrder.Forge(item.id, ForgeSpot.STRUCTURE, best.x, best.y)
    }

    // ------------------------------------------------------------ building

    private fun work(city: CityState, level: AiLevel): CityState {
        var c = city
        repeat(60) {
            val order = decide(c, level) ?: return c
            val out = CityRules.order(c, order)
            if (out.error != null) return c
            c = out.city
        }
        return c
    }

    /** The next thing worth doing that can be paid right now, or null. */
    private fun decide(city: CityState, level: AiLevel): CityOrder? {
        val have = city.resources
        fun can(c: Cost) = have.gold >= c.gold && have.wood >= c.wood && have.stone >= c.stone
        val buildings = city.structures.filter { it.defId != "wall" }

        // A doctrine for every experienced tower: instant, and no builder is needed.
        if (can(Content.specializationCost)) buildings.firstOrNull {
            it.level >= Content.SPECIALIZATION_LEVEL && it.specialization == null && Content.isTower(it.defId) &&
                !Content.tower(it.defId).isSupport && city.jobAt(it.x, it.y) == null
        }?.let { return CityOrder.Specialize(it.x, it.y, if (level == AiLevel.EASY) TowerSpecialization.entries[random.nextInt(3)] else doctrine(it.defId)) }

        // The Ark of a ruler nobody plays never leaves: the last stage is for real players.
        val step = SeasonRules.next(city)?.takeIf { city.work == null && !(it.ark && it.number == it.of) }
        if (step != null) {
            if (SeasonRules.refusal(city, step) == null) return CityOrder.BeginWork
            val ready = city.keepLevel >= step.keepLevel && city.wave > step.raids && city.coins >= step.coins
            // Everything else waits until the scholars are paid; a careless ruler thinks of that every third day only.
            if (ready && (level != AiLevel.EASY || city.updatedMs / WorldTime.DAY_MS % 3 == 0L)) return null
        }

        if (city.jobs.size < city.rules.builders) {
            val missing = missing(city, level)
            for (defId in missing.take(if (level == AiLevel.EASY) 1 else 3)) {
                val cost = if (Content.isTower(defId)) Content.tower(defId).cost else Content.building(defId).cost
                if (can(cost)) spot(city, defId, level)?.let { return CityOrder.Build(defId, it.first, it.second) }
            }
            val keepCost = CityRules.keepCost(city)
            val grown = missing.isEmpty() || buildings.size >= CityRules.maxBuildings(city.keepLevel) - 2
            var saving = false
            if (keepCost != null && city.keepJob == null && grown) {
                if (can(keepCost)) return CityOrder.UpgradeKeep
                // Nearly there: a patient ruler doesn't spend it on something else.
                saving = level != AiLevel.EASY && have.gold * 2 >= keepCost.gold && have.wood * 2 >= keepCost.wood && have.stone * 2 >= keepCost.stone
            }
            if (!saving && (missing.isEmpty() || level != AiLevel.EASY)) upgrade(city, level, ::can)?.let { return it }
        }
        recruit(city, level)?.let { return it }
        if (level != AiLevel.EASY && missing(city, level).size <= 2) wall(city, level)?.let { return it }
        return null
    }

    private fun doctrine(defId: String) = when (defId) {
        "frost", "catapult" -> TowerSpecialization.REACH
        "archer", "repeater" -> TowerSpecialization.RAPID
        else -> TowerSpecialization.POWER
    }

    /** What this Keep still has room for, the most urgent first. */
    private fun missing(city: CityState, level: AiLevel): List<String> {
        val keep = city.keepLevel
        val room = CityRules.maxBuildings(keep)
        val mix = TOWERS.getValue(level)
        val plan = ArrayList<String>(room)
        val economy = ArrayDeque(listOf("house", "lumber", "quarry", "house", "barracks", "quarry", "lumber", "house", "barracks", "house", "quarry", "lumber"))
        var towers = 0
        while (plan.size < room) {
            // Two of five are for income and soldiers, the rest defends them.
            if (plan.size % 5 == 0 || plan.size % 5 == 2) economy.removeFirstOrNull()?.let { plan += it; continue }
            plan += mix[towers++ % mix.size]
        }
        for (s in city.structures) plan.remove(s.defId)
        return if (city.structures.count { it.defId != "wall" } >= room) emptyList() else plan
    }

    private fun upgrade(city: CityState, level: AiLevel, can: (Cost) -> Boolean): CityOrder? {
        val top = CityRules.maxLevel(city.keepLevel)
        val options = city.structures.filter { it.defId != "wall" && it.level < top && city.jobAt(it.x, it.y) == null }.mapNotNull { s ->
            val costs = if (Content.isTower(s.defId)) Content.tower(s.defId).upgradeCosts else Content.building(s.defId).upgradeCosts
            costs.getOrNull(s.level - 1)?.takeIf(can)?.let { s to it }
        }
        if (options.isEmpty()) return null
        val pick = if (level == AiLevel.EASY) options[random.nextInt(options.size)].first else options.minWith(
            compareBy({ it.first.level + (if (Content.isTower(it.first.defId)) 0 else if (it.first.defId == "barracks") 1 else -1) }, { -it.first.kills }, { it.second.total }),
        ).first
        return CityOrder.Upgrade(pick.x, pick.y)
    }

    private fun recruit(city: CityState, level: AiLevel): CityOrder? {
        val rooms = city.structures.filter { it.defId == "barracks" && city.jobAt(it.x, it.y)?.isSite != true }.sumOf { it.level }
        if (rooms == 0 || city.troops.size >= Content.ARMY_BASE_CAP + rooms * Content.ARMY_CAP_PER_BARRACKS_LEVEL) return null
        val have = city.resources
        val reserve = CityRules.storage(city) * (if (level == AiLevel.HARD) 3 else 5) / 10
        val kinds = if (level == AiLevel.EASY) listOf("swordsman", "bowman") else listOf("knight", "swordsman", "bowman")
        val want = if (level != AiLevel.EASY && city.troops.count { it.defId == "bowman" } * 4 < city.troops.size) listOf("bowman") + kinds else kinds
        val unit = want.firstOrNull { id ->
            val c = Content.unit(id).cost
            have.gold - c.gold >= reserve && have.wood - c.wood >= reserve / 2 && have.stone - c.stone >= reserve / 3
        } ?: return null
        return CityOrder.Recruit(unit)
    }

    private fun paths(game: BaseGame) = game.gates.map { (x, y) -> game.tracePathFrom(x, y) }

    /** A tower goes where it covers the longest part of the raiders' ways, everything else where they never come. */
    private fun spot(city: CityState, defId: String, level: AiLevel): Pair<Int, Int>? {
        val game = CityRules.plan(city)
        val ways = paths(game)
        val tower = if (Content.isTower(defId)) Content.tower(defId) else null
        val onWay = ways.flatten().mapTo(HashSet()) { it.first.toInt() to it.second.toInt() }
        val mates = city.structures.filter { Content.isTower(it.defId) && it.defId != "wall" }
        val options = ArrayList<Pair<Float, Pair<Int, Int>>>()
        for (y in 0 until game.height) for (x in 0 until game.width) {
            if (x to y in onWay || game.canPlace(defId, x, y) != null) continue
            val cx = x + 0.5f
            val cy = y + 0.5f
            val score = when {
                tower == null -> {
                    val near = ways.minOf { way -> way.minOf { (px, py) -> hypot(px - cx, py - cy) } }
                    near.coerceAtMost(4f) - 0.12f * hypot(game.keep.cx - cx, game.keep.cy - cy)
                }
                tower.isSupport -> mates.count { hypot(it.x - x.toFloat(), it.y - y.toFloat()) <= tower.range }.toFloat()
                else -> ways.sumOf { way -> way.count { (px, py) -> hypot(px - cx, py - cy) <= tower.range } }.toFloat() +
                    // All ways end at the Keep; a little spread keeps one smoke from blinding everything.
                    -0.6f * mates.count { hypot(it.x - x.toFloat(), it.y - y.toFloat()) < 1.6f }
            }
            options += score to (x to y)
        }
        if (options.isEmpty()) return null
        options.sortByDescending { it.first }
        val choice = when (level) { AiLevel.EASY -> 40; AiLevel.NORMAL -> 8; AiLevel.HARD -> 2 }
        return options[random.nextInt(minOf(choice, options.size))].second
    }

    /** The wall that makes the raiders walk the longest detour, as long as stone is plentiful. */
    private fun wall(city: CityState, level: AiLevel): CityOrder? {
        val walls = city.structures.count { it.defId == "wall" }
        if (walls >= CityRules.maxWalls(city.keepLevel) * (if (level == AiLevel.HARD) 9 else 4) / 10) return null
        if (city.resources.stone < CityRules.storage(city) * 4 / 10) return null
        val game = CityRules.plan(city)
        fun length() = game.gates.sumOf { (x, y) -> game.flow.dist[game.idx(x, y)] }
        val before = length()
        var best: Pair<Int, Int>? = null
        var gain = 9
        for ((px, py) in paths(game).flatten().toSet()) {
            val x = px.toInt()
            val y = py.toInt()
            if (game.execute(Command.Place("wall", x, y)) !is com.marian1x.agesofsiege.core.CommandResult.Ok) continue
            val longer = length() - before
            game.structureAt(x, y)?.let { game.execute(Command.Sell(it.id)) }
            if (longer > gain) { gain = longer; best = x to y }
        }
        return best?.let { (x, y) -> CityOrder.Build("wall", x, y) }
    }

    // ------------------------------------------------------------ battles

    /** Fights the next raid, or returns null if the ruler would rather wait. */
    private fun raid(city: CityState, level: AiLevel, hunt: Boolean): CityOutcome? {
        val started = CityRules.order(city, CityOrder.StartRaid(id(), hunt)).let { if (it.error != null) return null else it.city }
        val battle = CityBattle(started)
        var think = 0
        while (!battle.over) {
            if (level != AiLevel.EASY && think-- <= 0) {
                think = 15
                val g = battle.game
                // The last reserves, if there are any.
                if (g.keepHp * 5 < g.keepMaxHp * 2 && battle.refusal(Charm.MEND) == null) battle.act(Command.UseCharm(Charm.MEND))
                if (g.cooldown(Ability.VOLLEY) <= 0f && g.enemies.size >= 3) {
                    val at = g.enemies.maxBy { e -> g.enemies.count { hypot(it.x - e.x, it.y - e.y) < Ability.VOLLEY.radius } }
                    if (at.x > 1f && at.y > 1f) battle.act(Command.CastAbility(Ability.VOLLEY, at.x, at.y))
                }
            }
            battle.step()
            battle.game.events.clear()
        }
        // Only a careless ruler starts a raid that can't be won.
        if (!battle.won && (level != AiLevel.EASY || random.nextInt(3) > 0)) return null
        return CityRules.order(started, CityOrder.EndRaid(started.raid!!.id, battle.commands))
    }

    /** The best of a few ways to attack [fort], played to the end. */
    fun attack(fort: CityState, army: SiegeArmy, level: AiLevel): SiegeBattle {
        val gates = 0..2
        val plans = when (level) {
            AiLevel.EASY -> listOf(random.nextInt(3))
            AiLevel.NORMAL -> gates.shuffled(random).take(2)
            AiLevel.HARD -> gates.toList()
        }
        return plans.map { storm(SiegeBattle(fort, army), it, smoke = level != AiLevel.EASY) }.maxBy { it.damage }
    }

    private fun storm(battle: SiegeBattle, gate: Int, smoke: Boolean): SiegeBattle {
        // The cheap ones draw the first shots, the fast riders arrive together with them.
        for (kind in listOf(SiegeRules.LEVY, "swordsman", "bowman", "knight")) while (battle.left(kind) > 0) {
            if (battle.act(SiegeAction.March(kind, gate)) !is com.marian1x.agesofsiege.core.CommandResult.Ok) break
        }
        val g = battle.game
        while (!battle.over) {
            if (smoke && g.tick % 15 == 0 && g.tick >= battle.smokeReady) {
                val front = g.enemies.filter { it.alive && it.x > 1f && it.y > 1f }
                if (front.size >= 3) {
                    val x = front.map { it.x }.average().toFloat()
                    val y = front.map { it.y }.average().toFloat()
                    val towers = g.structures.values.filter { Content.isTower(it.defId) && it.defId != "wall" && hypot(it.cx - x, it.cy - y) <= it.towerRange }
                    towers.maxByOrNull { t -> towers.count { hypot(it.cx - t.cx, it.cy - t.cy) <= SiegeRules.SMOKE_RADIUS } }
                        ?.let { battle.act(SiegeAction.Smoke(it.cx, it.cy)) }
                }
            }
            battle.step()
            g.events.clear()
        }
        return battle
    }

    fun id(): String = "ai-" + java.lang.Long.toHexString(random.nextLong()).padStart(16, '0')
}
