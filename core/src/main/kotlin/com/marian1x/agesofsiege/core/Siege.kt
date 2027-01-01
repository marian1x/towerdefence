package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Raids between players of an online world.
 *
 * The attacker fights live on the phone against a picture of the other city taken when the siege was opened: its
 * towers and soldiers defend it on their own, the attacker decides who marches when, through which gate, and
 * where smoke blinds the towers. The phone then sends these moves; the server fights the siege again from them
 * and only its own result counts. Soldiers who strike the Keep come home, the fallen are gone. A defender never
 * loses buildings or soldiers, only a share of the store, and is safe behind a shield afterwards.
 */

/** The soldiers a ruler takes along. They are counted when the siege opens and can't change until it is over. */
@Serializable
data class SiegeArmy(
    val troops: List<TroopData> = emptyList(),
    /** Peasants who march for free, see [SiegeRules.LEVY]. */
    val levies: Int = 0,
    /** Health multiplier, see [SiegeRules.army]. */
    val might: Float = 1f,
    /** Charges of the Keep at home, for knights who can be called, and how many would come. */
    val charges: Int = 0,
    val knights: Int = 0,
)

/** A siege this ruler is fighting right now. */
@Serializable
data class CitySiege(
    val id: String,
    val startMs: Long,
    /** The other ruler, see [SiegeTarget.ref]. */
    val ref: String,
    val name: String,
    /** The other city as it stood at [startMs], without its store. */
    val fort: CityState,
    val army: SiegeArmy,
    /** What the store of the other city gives if its Keep falls. */
    val loot: Cost = Cost(),
    val ai: Boolean = false,
    /** The first soldier has marched: from here on the siege counts. */
    val begun: Boolean = false,
)

/** One siege in the chronicle of a city, seen from its ruler. */
@Serializable
data class SiegeEntry(
    val id: String,
    val ms: Long,
    val ref: String,
    val name: String,
    /** True if this ruler was the attacker. */
    val attack: Boolean,
    /** The attacker brought the Keep down to half or less. */
    val won: Boolean,
    /** Percent of the Keep that was destroyed. */
    val damage: Int = 0,
    val loot: Cost = Cost(),
    val coins: Int = 0,
    val soldiersLost: Int = 0,
    /** The defender may still strike back, whatever the difference in strength. */
    val revenge: Boolean = false,
    val ai: Boolean = false,
    /** The attacker left in the middle of it. */
    val broken: Boolean = false,
    /** Kind of the jewel that was stolen from the defender, and of the artifact the attacker won. */
    val stolen: String? = null,
    val prize: String? = null,
    /** Everything that a fallen beast, a camp or a ruin gave, see [Bosses]. */
    val prizes: List<String> = emptyList(),
    /** How far the building of the defender's Ark was thrown back. */
    val delayMs: Long = 0,
)

/** What the attacker can do during a siege. */
@Serializable
sealed class SiegeAction {
    /** The next soldier of this kind marches in through gate [gate]. */
    @Serializable @SerialName("march")
    data class March(val unitId: String, val gate: Int) : SiegeAction()
    /** Towers under the smoke can't shoot for a while. */
    @Serializable @SerialName("smoke")
    data class Smoke(val x: Float, val y: Float) : SiegeAction()
    /** Knights join the army, see [Charm.CALL]. */
    @Serializable @SerialName("call")
    data object Call : SiegeAction()
}

/** An action and the tick it was given at. */
@Serializable
data class SiegeMove(val tick: Int, val action: SiegeAction)

/** A siege: the same code runs on the phone (live) and on the server (as a replay). */
class SiegeBattle(fort: CityState, val army: SiegeArmy) {
    val game: BaseGame = CityRules.battlefield(fort).also { it.besiege() }
    val moves = ArrayList<SiegeMove>()

    /** Places in [SiegeArmy.troops] (levies come after them) of those who still wait outside, by kind. */
    private val waiting = LinkedHashMap<String, ArrayDeque<Int>>().apply {
        // Veterans first: they have the best chance to come back.
        for ((i, t) in army.troops.withIndex().sortedByDescending { it.value.xp }) {
            if (Content.isUnit(t.defId)) getOrPut(t.defId) { ArrayDeque() }.addLast(i)
        }
        if (army.levies > 0) put(SiegeRules.LEVY, ArrayDeque((0 until army.levies).map { army.troops.size + it }))
    }
    private val queues = Array(game.gates.size) { ArrayDeque<Pair<String, Int>>() }
    private val nextFree = IntArray(game.gates.size)

    /** Nothing moves until the first soldier marches. */
    var started = false
        private set
    /** Smoke can be thrown again at this tick. */
    var smokeReady = 0
        private set

    val kinds: List<String> get() = waiting.keys.toList()
    fun left(unitId: String): Int = waiting[unitId]?.size ?: 0
    /** The knights have been called. */
    var called = false
        private set
    val spent: Int get() = if (called) BurnRules.CHARM_COST else 0
    val marched: Int get() = army.troops.size + army.levies + (if (called) army.knights else 0) - waiting.values.sumOf { it.size }

    /** Percent of the Keep that is destroyed. */
    val damage: Int get() = ((game.keepMaxHp - game.keepHp.coerceAtLeast(0)) * 100 / game.keepMaxHp).coerceIn(0, 100)
    val won: Boolean get() = damage >= SiegeRules.WIN_PERCENT
    val timeLeft: Int get() = (SiegeRules.MAX_TICKS - game.tick).coerceAtLeast(0)
    val over: Boolean
        get() = game.outcome != null || game.tick >= SiegeRules.MAX_TICKS ||
            (started && waiting.values.all { it.isEmpty() } && queues.all { it.isEmpty() } && game.enemies.none { it.alive })

    fun act(action: SiegeAction): CommandResult {
        if (over) return CommandResult.Rejected("The siege is over")
        if (moves.size >= SiegeRules.MAX_MOVES) return CommandResult.Rejected("Too many orders in one siege")
        when (action) {
            SiegeAction.Call -> {
                if (called) return CommandResult.Rejected("Only once in a battle")
                if (army.knights == 0 || army.charges < BurnRules.CHARM_COST) return CommandResult.Rejected("Burn a jewel for the Keep first: this takes ${BurnRules.CHARM_COST} charges")
                called = true
                val first = army.troops.size + army.levies
                waiting.getOrPut("knight") { ArrayDeque() }.addAll((0 until army.knights).map { first + it })
            }
            is SiegeAction.March -> {
                if (action.gate !in queues.indices) return CommandResult.Rejected("There is no such gate")
                val next = waiting[action.unitId]?.removeFirstOrNull() ?: return CommandResult.Rejected("Nobody of them is left")
                queues[action.gate].addLast(action.unitId to next)
                started = true
            }
            is SiegeAction.Smoke -> {
                if (!started) return CommandResult.Rejected("Send soldiers first")
                if (game.tick < smokeReady) return CommandResult.Rejected("The next smoke isn't ready yet")
                if (!action.x.isFinite() || !action.y.isFinite()) return CommandResult.Rejected("Invalid target")
                game.smoke(action.x, action.y, SiegeRules.SMOKE_SECONDS)
                smokeReady = game.tick + SiegeRules.SMOKE_PAUSE_TICKS
            }
        }
        moves += SiegeMove(game.tick, action)
        return CommandResult.Ok
    }

    fun step() {
        if (!started || over) return
        for ((gate, queue) in queues.withIndex()) {
            if (queue.isEmpty() || game.tick < nextFree[gate]) continue
            val (unitId, place) = queue.removeFirst()
            val rank = army.troops.getOrNull(place)?.let { Content.rankDamageMult(Content.rankFor(it.xp)) } ?: 1f
            game.invade(Content.invader(unitId), gate, army.might * rank, place)
            nextFree[gate] = game.tick + SiegeRules.MARCH_GAP_TICKS
        }
        game.step()
    }

    /** The soldiers who are still alive, rested; and how many of them fell. */
    fun survivors(): List<TroopData> {
        val fallen = game.fallenInvaders
        return army.troops.filterIndexed { i, _ -> i !in fallen }.map { it.copy(hp = Content.unit(it.defId).hp) }
    }
}

object SiegeRules {
    const val LEVY = "levy"
    /** The attacker wins when half of the Keep is gone. */
    const val WIN_PERCENT = 50
    /** A siege lasts at most four minutes. */
    const val MAX_TICKS = 4 * 60 * 30
    const val MAX_MOVES = 200
    /** Soldiers at one gate march half a second apart. */
    const val MARCH_GAP_TICKS = 15
    const val SMOKE_RADIUS = 2.3f
    const val SMOKE_SECONDS = 6f
    const val SMOKE_PAUSE_TICKS = 20 * 30
    /** Looking at the other city and fighting together may take this long. */
    const val LIMIT_MS = 15 * 60_000L
    /** The same ruler can be attacked again after this long. */
    const val AGAIN_MS = 20 * CityRules.HOUR_MS
    const val REVENGE_MS = 48 * CityRules.HOUR_MS
    /** Rulers with less than this share of the attacker's strength are left alone. */
    const val WEAKEST_PERCENT = 60
    private const val LOG_SIZE = 40

    /** A rough number for how strong a city is. */
    fun strength(city: CityState): Int {
        var sum = 60f * city.keepLevel
        for (s in city.structures) {
            if (city.jobAt(s.x, s.y)?.isSite == true) continue
            sum += when {
                s.defId == "wall" -> 1f
                Content.isTower(s.defId) -> (18f + 14f * (s.level - 1) + (if (s.specialization != null) 10f else 0f)) *
                    ItemRules.damageMult(s.power) * ItemRules.rateMult(s.haste)
                else -> 4f * s.level
            }
        }
        sum += (city.troops + city.march?.troops.orEmpty()).sumOf { Content.unit(it.defId).power.toDouble() }.toFloat() * 0.6f * ItemRules.armyMult(city.armor)
        sum += 6f * city.keepGem + 25f * city.keepArchers + 35f * city.keepCannons
        return (sum * city.era.towerDmgMult * SeasonRules.strength(city)).toInt()
    }

    /** Peasants who follow a ruler into a siege without pay. */
    fun levies(keepLevel: Int): Int = 4 + 2 * keepLevel

    /** Soldiers are armed as well as the towers at home, so a siege between equals stays open at every stage. */
    fun army(city: CityState): SiegeArmy {
        val towers = city.structures.filter { it.defId != "wall" && Content.isTower(it.defId) && city.jobAt(it.x, it.y)?.isSite != true }
        val smiths = if (towers.isEmpty()) 1f else towers.sumOf { it.level }.toFloat() / towers.size
        // Beyond level 5 a Keep only gives room for a few more towers, so the attackers grow slowly as well.
        val keep = 0.75f * (minOf(city.keepLevel, 5) - 1) + 0.25f * (city.keepLevel - 5).coerceAtLeast(0)
        val might = (1.9f + keep) * (1f + 0.55f * (smiths - 1f)) * city.era.troopPowerMult * SeasonRules.strength(city) * ItemRules.armyMult(city.armor) * (if (city.blessed(Blessing.VALOR)) BurnRules.VALOR else 1f)
        return SiegeArmy((city.march?.troops ?: city.troops).map { it.copy() }, levies(city.keepLevel), might,
            charges = city.charges, knights = if (city.rules.charges == 0) 0 else BurnRules.knights(city.keepLevel))
    }

    /** The city as the attacker finds it; its store stays a secret. */
    fun fort(city: CityState) = CityState(
        seed = city.seed, updatedMs = city.updatedMs, gold = 0, wood = 0, stone = 0, keepLevel = city.keepLevel, era = city.era, wave = city.wave,
        structures = city.structures.filter { city.jobAt(it.x, it.y)?.isSite != true },
        troops = city.troops.map { it.copy(hp = Content.unit(it.defId).hp) }, rules = city.rules,
        armor = city.armor, keepGem = city.keepGem, keepArchers = city.keepArchers, keepCannons = city.keepCannons, keepSkin = city.keepSkin,
        works = city.works, ark = city.ark, charges = city.charges, blessings = city.blessings,
    )

    /** What a siege takes from the store if the Keep falls completely. */
    fun loot(city: CityState): Cost = city.resources.let { have ->
        fun share(n: Int) = (n.toLong() * city.rules.siegeLoot / 100).toInt()
        Cost(share(have.gold), share(have.wood), share(have.stone))
    }

    fun shielded(city: CityState, now: Long): Boolean = city.shieldMs > now

    fun mayRevenge(city: CityState, ref: String, now: Long): Boolean =
        city.log.any { !it.attack && it.ref == ref && it.revenge && now - it.ms < REVENGE_MS }

    /** Why the ruler of [from] can't attack [to] (known as [ref]) now, or null. Both cities are up to date. */
    fun refusal(from: CityState, to: CityState, ref: String, now: Long, revenge: Boolean): String? {
        if (!from.rules.sieges) return "Rulers of this world live in peace"
        if (from.siege != null || from.raid != null) return "Finish the battle first"
        if (from.march != null) return "Your army is already on the road"
        if (shielded(to, now)) return "This city is under a shield"
        if (revenge && mayRevenge(from, ref, now)) return null
        if (from.log.any { it.attack && it.ref == ref && now - it.ms < AGAIN_MS }) return "You were there a short time ago"
        if (to.keepLevel < from.keepLevel && strength(to) * 100 < strength(from) * WEAKEST_PERCENT) return "This ruler is too weak for you"
        return null
    }

    fun open(from: CityState, to: CityState, siegeId: String, ref: String, name: String, ai: Boolean, now: Long): CityState = from.copy(
        siege = CitySiege(siegeId, now, ref, name, fort(to), army(from), loot(to), ai),
    )

    /** The army stands before a camp or a ruin. */
    fun openWild(from: CityState, fort: CityState, siegeId: String, ref: String, name: String, loot: Cost, now: Long): CityState =
        from.copy(siege = CitySiege(siegeId, now, ref, name, fort, army(from), loot, ai = true))

    /** The first soldier marches: a shield is given up, and there is no way back. */
    fun begin(city: CityState): CityState = city.siege.let { s ->
        if (s == null || s.begun) city else city.copy(
            siege = s.copy(begun = true), shieldMs = if (Wilds.isWild(s.ref) || Bosses.isBoss(s.ref)) city.shieldMs else 0,
            log = city.log.map { if (!it.attack && it.ref == s.ref) it.copy(revenge = false) else it },
        )
    }

    /** The attacker never came back: nobody wins anything, but the attempt counts. */
    fun breakOff(city: CityState): CityState {
        val s = city.siege ?: return city
        val march = city.march?.turned(s.startMs + LIMIT_MS)
        if (!s.begun) return city.copy(siege = null, march = march)
        return city.copy(
            siege = null, march = march, deeds = city.deeds.copy(siegesLost = city.deeds.siegesLost + 1),
            log = noted(city.log, SiegeEntry(s.id, s.startMs, s.ref, s.name, attack = true, won = false, ai = s.ai, broken = true)),
        )
    }

    /** Fights the siege again from the attacker's moves, up to the moment ([ticks]) they left. */
    fun replay(siege: CitySiege, moves: List<SiegeMove>, ticks: Int): SiegeBattle {
        val battle = SiegeBattle(siege.fort, siege.army)
        val end = ticks.coerceIn(0, MAX_TICKS)
        var next = 0
        while (true) {
            while (next < moves.size && next < MAX_MOVES && moves[next].tick <= battle.game.tick) battle.act(moves[next++].action)
            if (!battle.started || battle.over || battle.game.tick >= end) return battle
            battle.step()
            battle.game.events.clear()
        }
    }

    class Settled(val from: CityState, val to: CityState, val entry: SiegeEntry)

    /**
     * Books the result of [battle] in both cities at once. [to] is the other city as it is now: it may have spent
     * or earned something since the siege opened.
     */
    fun settle(from: CityState, to: CityState, battle: SiegeBattle, fromRef: String, fromName: String, fromAi: Boolean, now: Long, stolen: String? = null, prize: String? = null): Settled? {
        val s = from.siege ?: return null
        if (battle.marched == 0) return null
        val damage = battle.damage
        val won = battle.won
        val offer = loot(to)
        fun part(promised: Int, there: Int) = (minOf(promised, there).toLong() * damage / 100).toInt()
        val taken = Cost(part(s.loot.gold, offer.gold), part(s.loot.wood, offer.wood), part(s.loot.stone, offer.stone))
        val event = EventRules.at(from, s.startMs)
        val games = event == EventKind.WAR_GAMES
        val coins = if (!won) 0 else (10 + 5 * s.fort.keepLevel) * (if (damage == 100) 2 else 1) * (if (games) 3 else 1) * from.rules.raidCoins / 100
        val delay = if (won) SeasonRules.setback(to, damage) else 0L
        val thanks = if (won) 0 else 5 * to.keepLevel * to.rules.raidCoins / 100
        val survivors = battle.survivors()
        val lost = s.army.troops.size - survivors.size
        val entry = SiegeEntry(s.id, now, s.ref, s.name, attack = true, won = won, damage = damage, loot = taken, coins = coins, soldiersLost = lost, ai = s.ai, stolen = stolen, prize = prize, delayMs = delay)
        val scored = EventRules.scored(from, if (!won) 0 else EventRules.SIEGE * (if (games) 2 else 1), s.startMs)
        val home = CityRules.grant(begin(BurnRules.spent(scored, battle.spent, weapons = false)), taken.gold, taken.wood, taken.stone, coins.toLong())
        val attacker = withdrawn(home, survivors, now).copy(
            log = noted(home.log, entry),
            deeds = from.deeds.copy(
                siegesWon = from.deeds.siegesWon + (if (won) 1 else 0), siegesLost = from.deeds.siegesLost + (if (won) 0 else 1),
                soldiersLost = from.deeds.soldiersLost + lost, goldLooted = from.deeds.goldLooted + taken.gold,
            ),
        )
        val rest = CityRules.grant(BurnRules.spent(to, 0), -taken.gold, -taken.wood, -taken.stone, thanks.toLong())
        val calm = to.rules.shieldHours * CityRules.HOUR_MS / (if (won) 1 else 4)
        val defender = rest.copy(
            shieldMs = maxOf(to.shieldMs, now + calm), work = to.work?.let { it.copy(endsMs = it.endsMs + delay) },
            log = noted(rest.log, SiegeEntry(
                s.id, now, fromRef, fromName, attack = false, won = won, damage = damage, loot = taken, coins = thanks, soldiersLost = lost,
                revenge = true, ai = fromAi, stolen = stolen, delayMs = delay,
            )),
            deeds = to.deeds.copy(defended = to.deeds.defended + (if (won) 0 else 1), sacked = to.deeds.sacked + (if (won) 1 else 0)),
        )
        return Settled(attacker, defender, entry)
    }

    /** The siege is over, and those who are left go home. */
    private fun withdrawn(city: CityState, survivors: List<TroopData>, now: Long): CityState {
        val m = city.march ?: return city.copy(siege = null, troops = survivors)
        return city.copy(siege = null, march = m.copy(troops = survivors).turned(now))
    }

    /** Books the end of an attack on a camp or a ruin that gives [coins] if it falls. Null if nobody marched. */
    fun settleWild(from: CityState, battle: SiegeBattle, coins: Int, now: Long, prizes: List<String> = emptyList()): CityState? {
        val s = from.siege ?: return null
        if (battle.marched == 0) return null
        val won = battle.won
        val survivors = battle.survivors()
        val lost = s.army.troops.size - survivors.size
        val taken = if (won) s.loot * (battle.damage / 100f) else Cost()
        val paid = if (won) coins else 0
        val entry = SiegeEntry(s.id, now, s.ref, s.name, attack = true, won = won, damage = battle.damage, loot = taken, coins = paid, soldiersLost = lost, prize = prizes.firstOrNull(), prizes = prizes)
        val home = CityRules.grant(begin(BurnRules.spent(EventRules.scored(from, if (won) EventRules.HUNT else 0, s.startMs), battle.spent, weapons = false)), taken.gold, taken.wood, taken.stone, paid.toLong())
        return withdrawn(home, survivors, now).copy(
            log = noted(home.log, entry),
            deeds = from.deeds.copy(camps = from.deeds.camps + (if (won) 1 else 0), soldiersLost = from.deeds.soldiersLost + lost, goldLooted = from.deeds.goldLooted + taken.gold),
        )
    }

    /** Books an attack that took nothing from anybody: [entry] tells what it brought. */
    internal fun returned(from: CityState, battle: SiegeBattle, entry: SiegeEntry, now: Long): CityState {
        val survivors = battle.survivors()
        val lost = from.siege!!.army.troops.size - survivors.size
        val home = CityRules.grant(begin(BurnRules.spent(from, battle.spent, weapons = false)), coins = entry.coins.toLong())
        return withdrawn(home, survivors, now).copy(
            log = noted(home.log, entry.copy(soldiersLost = lost)), deeds = from.deeds.copy(soldiersLost = from.deeds.soldiersLost + lost),
        )
    }

    private fun noted(log: List<SiegeEntry>, entry: SiegeEntry) = (listOf(entry) + log).take(LOG_SIZE)
}

/** A city that can be attacked, as the list on the phone shows it. */
@Serializable
data class SiegeTarget(
    /** Names a ruler of this world to other players without telling who is behind it. */
    val ref: String,
    val name: String,
    val keep: Int,
    val era: Era = Era.MEDIEVAL,
    val strength: Int = 0,
    val towers: Int = 0,
    val soldiers: Int = 0,
    val loot: Cost = Cost(),
    /** Played by the server. */
    val ai: Boolean = false,
)

/** Player -> server: whom could I attack in world [worldId]? */
@Serializable @SerialName("tRead")
data class TargetsRead(val worldId: String) : NetMsg()

@Serializable @SerialName("tList")
data class TargetsList(
    val worldId: String,
    val strength: Int,
    val targets: List<SiegeTarget>,
    /** Rulers who would be on the list but are behind a shield. */
    val shielded: Int = 0,
) : NetMsg()
