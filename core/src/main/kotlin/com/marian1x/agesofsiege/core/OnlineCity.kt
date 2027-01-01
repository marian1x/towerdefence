package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Online Evolution: a city that lives on the game server.
 *
 * The rules below are pure functions of the city and the server's clock. The server runs them and keeps the
 * result; the phone runs the same code only to answer taps at once and to count timers down. Whatever the
 * server says always wins. Raids are fought live on the phone, which then sends its commands: the server
 * replays the whole battle and only believes its own replay.
 */

/** Something being built: the structure at ([x], [y]) reaches [level] at [endsMs]. The Keep uses [KEEP], [KEEP]. */
@Serializable
data class CityJob(val x: Int, val y: Int, val level: Int, val startMs: Long, val endsMs: Long) {
    /** A new building: it stands on the map but does nothing until it is finished. */
    val isSite get() = level == 1 && !isKeep
    val isKeep get() = x == KEEP

    companion object {
        const val KEEP = -1
    }
}

/** A raid the player is fighting right now. The city can't change until it is over. */
@Serializable
data class CityRaid(
    val id: String,
    val startMs: Long,
    /** The last wave comes once more: nothing can be lost, and little can be won except for the finds. */
    val hunt: Boolean = false,
)

/** How the last raid ended. */
@Serializable
data class CityReport(
    val raidId: String,
    val wave: Int,
    val won: Boolean,
    val gold: Int = 0,
    val coins: Int = 0,
    val soldiersLost: Int = 0,
    val wallsLost: Int = 0,
    val plundered: Cost = Cost(),
    val kills: Int = 0,
    /** Length of the battle in simulation steps. */
    val ticks: Int = 0,
    val hunt: Boolean = false,
    /** What the raiders dropped; it lies on the battlefield now. Known to the server only. */
    val finds: List<String> = emptyList(),
)

@Serializable
data class CityState(
    /** Decides the ground, the obstacles and the raiders' small random moves. */
    val seed: Long,
    /** Everything here is exact at this moment (server clock). */
    val updatedMs: Long,
    /** Resources in units of 1 / [CityRules.HOUR_MS], so income per hour adds up exactly every millisecond. */
    val gold: Long,
    val wood: Long,
    val stone: Long,
    /** The currency of the online world. It never expires and has no storage limit. */
    val coins: Long = 0,
    val keepLevel: Int = 1,
    val era: Era = Era.MEDIEVAL,
    /** The next raid. */
    val wave: Int = 1,
    val structures: List<SavedStructure> = emptyList(),
    val troops: List<TroopData> = emptyList(),
    val jobs: List<CityJob> = emptyList(),
    val raid: CityRaid? = null,
    val report: CityReport? = null,
    /** The numbers of the world this city stands in, as last told by the server. */
    val rules: WorldRules = WorldRules(),
    /** A latecomer's city builds and earns faster until its Keep has this level. */
    val fastKeep: Int = 0,
    val deeds: CityDeeds = CityDeeds(),
    /** The siege this ruler leads against another city, see [SiegeRules]. */
    val siege: CitySiege? = null,
    /** Nobody can attack this city before this moment. */
    val shieldMs: Long = 0,
    /** The latest sieges, given and taken, newest first. */
    val log: List<SiegeEntry> = emptyList(),
    /** Steps of the sapphires in the soldiers' armour and of the amethysts in the Keep, see [ItemRules]. */
    val armor: Int = 0,
    val keepGem: Int = 0,
    /** Weapons on the towers of the Keep, see [KeepWork]. */
    val keepArchers: Int = 0,
    val keepCannons: Int = 0,
    /** Kind of the [KeepSkin] the Keep wears. */
    val keepSkin: String? = null,
    /** Great works finished in this age, and stages of the Ark, see [SeasonRules]. */
    val works: Int = 0,
    val ark: Int = 0,
    val work: CityWork? = null,
    /** Number of the highest age that anybody in this world has reached, as last told by the server. */
    val knowledge: Int = 0,
    /** When the world opened, for the weekly events; 0 = unknown. */
    val worldMs: Long = 0,
    val fest: EventScore = EventScore(),
    /** The army, while it is not at home, see [MarchRules]. */
    val march: CityMarch? = null,
    /** Spells of burned jewels, those that are over as well until the next look at the city. */
    val blessings: List<CityBlessing> = emptyList(),
    /** Charges for the weapons of the Keep and for [Charm]s. Keeps from before they were needed start with some. */
    val charges: Int = 10,
    /** Jewels in the tanks of the Ark, counted by [Jewel.worth]. */
    val fuel: Int = 0,
) {
    fun blessedUntil(kind: Blessing): Long = blessings.firstOrNull { it.kind == kind }?.endsMs ?: 0L
    /** Whether the spell works. What worked when a raid began works until it is over. */
    fun blessed(kind: Blessing): Boolean = blessedUntil(kind) > (raid?.startMs ?: updatedMs)
    /** The weapons of the Keep can fire. */
    val loaded: Boolean get() = charges > 0 || rules.charges == 0

    /** The event that is on at the moment. */
    val event: EventKind? get() = EventRules.at(this, updatedMs)

    fun weapons(work: KeepWork): Int = when (work) {
        KeepWork.ARCHERS -> keepArchers
        KeepWork.CANNONS -> keepCannons
    }

    val hasFastStart: Boolean get() = keepLevel < fastKeep
    val resources: Cost
        get() = Cost((gold / CityRules.HOUR_MS).toInt(), (wood / CityRules.HOUR_MS).toInt(), (stone / CityRules.HOUR_MS).toInt())

    fun jobAt(x: Int, y: Int): CityJob? = jobs.firstOrNull { !it.isKeep && it.x == x && it.y == y }
    val keepJob: CityJob? get() = jobs.firstOrNull { it.isKeep }

    internal fun toSave(structures: List<SavedStructure> = this.structures) = SaveData(
        seed = seed, gold = resources.gold.toFloat(), wood = resources.wood.toFloat(), stone = resources.stone.toFloat(),
        wave = wave, bestWave = wave - 1, structures = structures, troops = troops,
    )
}

/** A command of a raid and the tick it was given at. */
@Serializable
data class RaidCommand(val tick: Int, val cmd: Command)

/** Everything a player can ask of their own city. */
@Serializable
sealed class CityOrder {
    @Serializable @SerialName("build")
    data class Build(val defId: String, val x: Int, val y: Int) : CityOrder()
    @Serializable @SerialName("upgrade")
    data class Upgrade(val x: Int, val y: Int) : CityOrder()
    @Serializable @SerialName("specialize")
    data class Specialize(val x: Int, val y: Int, val specialization: TowerSpecialization) : CityOrder()
    /** Tears a structure down for part of its price, or cancels a building site for all of it. */
    @Serializable @SerialName("sell")
    data class Sell(val x: Int, val y: Int) : CityOrder()
    @Serializable @SerialName("priority")
    data class Priority(val x: Int, val y: Int, val priority: TargetPriority) : CityOrder()
    @Serializable @SerialName("recruit")
    data class Recruit(val unitId: String) : CityOrder()
    @Serializable @SerialName("keep")
    data object UpgradeKeep : CityOrder()
    /** Begins the next great work or stage of the Ark. */
    @Serializable @SerialName("work")
    data object BeginWork : CityOrder()
    @Serializable @SerialName("raid")
    data class StartRaid(val raidId: String, val hunt: Boolean = false) : CityOrder()
    @Serializable @SerialName("raidEnd")
    data class EndRaid(val raidId: String, val commands: List<RaidCommand>, val retreat: Boolean = false) : CityOrder()
    /** The whole army leaves for another city, a camp or a ruin. */
    @Serializable @SerialName("march")
    data class March(val marchId: String, val ref: String, val revenge: Boolean = false) : CityOrder()
    /** The army turns around. */
    @Serializable @SerialName("recall")
    data class Recall(val marchId: String) : CityOrder()
    // Sieges concern two cities, so only the server can carry these out.
    /** The army has arrived and is led against the walls. */
    @Serializable @SerialName("siege")
    data class OpenSiege(val siegeId: String, val ref: String, val revenge: Boolean = false) : CityOrder()
    /** The first soldier marches: from here on the siege counts, even if the phone is never heard of again. */
    @Serializable @SerialName("siegeGo")
    data class BeginSiege(val siegeId: String) : CityOrder()
    /** The siege is decided, or the attacker left at tick [ticks]. */
    @Serializable @SerialName("siegeEnd")
    data class EndSiege(val siegeId: String, val moves: List<SiegeMove>, val ticks: Int) : CityOrder()

    // Items: the server keeps them, so only it can carry these out. See [ItemRules].
    /** Picks up what lies on the battlefield. */
    @Serializable @SerialName("pick")
    data class PickUp(val itemId: Long) : CityOrder()
    /** Puts a jewel into the vault, or takes it out. */
    @Serializable @SerialName("protect")
    data class Protect(val itemId: Long, val on: Boolean) : CityOrder()
    /** Presses a jewel into a structure, the soldiers' armour or the Keep. If it breaks, only the jewel is lost. */
    @Serializable @SerialName("forge")
    data class Forge(val itemId: Long, val spot: ForgeSpot, val x: Int = 0, val y: Int = 0) : CityOrder()
    @Serializable @SerialName("skin")
    data class GetSkin(val kind: String) : CityOrder()
    /** 0 = no skin at all. */
    @Serializable @SerialName("wear")
    data class WearSkin(val itemId: Long) : CityOrder()
    @Serializable @SerialName("arm")
    data class ArmKeep(val work: KeepWork) : CityOrder()
    // Burned jewels, see [BurnRules].
    @Serializable @SerialName("bless")
    data class Bless(val itemId: Long) : CityOrder()
    @Serializable @SerialName("charge")
    data class Charge(val itemId: Long) : CityOrder()
    /** Fills the tanks of the Ark. */
    @Serializable @SerialName("fuel")
    data class Fuel(val itemId: Long) : CityOrder()
    /** Brings a great beast to the lair of the own province. */
    @Serializable @SerialName("lure")
    data class Lure(val itemId: Long) : CityOrder()
    /** Makes one jewel of this kind out of three. */
    @Serializable @SerialName("fuse")
    data class Fuse(val kind: String) : CityOrder()

    // The market, see [MarketRules].
    /** Offers an item for [coins], an item of the kind [wants], or both; for neither, others name their price. */
    @Serializable @SerialName("mSell")
    data class MarketSell(val item: Long, val coins: Long, val wants: String? = null) : CityOrder()
    @Serializable @SerialName("mClose")
    data class MarketClose(val stall: Long) : CityOrder()
    /** Pays the price that is asked. */
    @Serializable @SerialName("mTake")
    data class MarketTake(val stall: Long) : CityOrder()
    /** Offers something else; it takes the place of an earlier offer for the same thing. */
    @Serializable @SerialName("mBid")
    data class MarketBid(val stall: Long, val coins: Long, val items: List<Long> = emptyList()) : CityOrder()
    @Serializable @SerialName("mUnbid")
    data class MarketUnbid(val bid: Long) : CityOrder()
    /** The seller accepts or declines an offer. */
    @Serializable @SerialName("mAnswer")
    data class MarketAnswer(val bid: Long, val yes: Boolean) : CityOrder()
    /** The seller asks for [coins] instead, together with the same items. */
    @Serializable @SerialName("mCounter")
    data class MarketCounter(val bid: Long, val coins: Long) : CityOrder()
    /** The other side agrees to what the seller asked. */
    @Serializable @SerialName("mAgree")
    data class MarketAgree(val bid: Long) : CityOrder()

    /** Only the server can say how this ends. */
    val serverOnly: Boolean get() = this is March || this is OpenSiege || this is EndSiege || aboutItems || aboutMarket
    val aboutMarket: Boolean
        get() = this is MarketSell || this is MarketClose || this is MarketTake || this is MarketBid || this is MarketUnbid ||
            this is MarketAnswer || this is MarketCounter || this is MarketAgree
    val aboutItems: Boolean get() = this is PickUp || this is Protect || this is Forge || this is GetSkin || this is WearSkin || this is ArmKeep ||
        this is Bless || this is Charge || this is Fuel || this is Lure || this is Fuse
}

/** The city after an order, or the unchanged city and the reason why not. */
data class CityOutcome(val city: CityState, val error: String? = null, /** The raid that was just fought again. */ val battle: CityBattle? = null)

/**
 * A raid on an online city: the same code runs on the phone (live) and on the server (as a replay).
 * Only skills and tower targets can be used; building waits until the raid is over.
 */
class CityBattle(city: CityState) {
    val hunt: Boolean = city.raid?.hunt == true
    val wave: Int = if (!hunt) city.wave else (city.wave - 1).coerceAtLeast(1).let { last ->
        // Under the Blood Moon the last wave with a warlord returns.
        if (last >= 5 && EventRules.at(city, city.raid?.startMs ?: 0L) == EventKind.BLOOD_MOON) last - last % 5 else last
    }
    val game: BaseGame = CityRules.battlefield(city.copy(wave = wave))
    val commands = ArrayList<RaidCommand>()
    /** Everyone who fell, in order. Only filled by [CityRules.replay]. */
    val fallen = ArrayList<Kill>()
    private val rules = city.rules
    private val charges = city.charges
    private val called = HashSet<Charm>()
    /** Charges that the [Charm]s of this battle have cost. */
    val spent: Int get() = called.size * BurnRules.CHARM_COST

    /** Why [charm] can't be used now, or null. */
    fun refusal(charm: Charm): String? = when {
        rules.charges == 0 -> "There are no charges in this world"
        charm in called -> "Only once in a battle"
        charm == Charm.MEND && !game.hurt -> "Nothing is broken yet"
        charges - spent < BurnRules.CHARM_COST -> "Burn a jewel for the Keep first: this takes ${BurnRules.CHARM_COST} charges"
        else -> null
    }

    init {
        game.execute(Command.StartWave)
        game.res.gold = 0f // from here on the purse is the loot
    }

    val over: Boolean get() = game.phase != Phase.ACTIVE || game.tick >= CityRules.RAID_MAX_TICKS
    val won: Boolean get() = game.wave > wave

    fun act(cmd: Command): CommandResult {
        if (over) return CommandResult.Rejected("The raid is over")
        if (cmd !is Command.CastAbility && cmd !is Command.CastVolley && cmd !is Command.SetPriority && cmd !is Command.UseCharm) {
            return CommandResult.Rejected("Not during a raid")
        }
        if (commands.size >= CityRules.RAID_MAX_COMMANDS) return CommandResult.Rejected("Too many orders in one raid")
        if (cmd is Command.UseCharm) refusal(cmd.charm)?.let { return CommandResult.Rejected(it) }
        val tick = game.tick
        val result = game.execute(cmd)
        if (result is CommandResult.Ok) {
            commands += RaidCommand(tick, cmd)
            if (cmd is Command.UseCharm) called += cmd.charm
        }
        return result
    }

    fun step() = game.step()
}

object CityRules {
    /** Raised whenever a change here (or in the battle engine) would make phone and server disagree. */
    const val VERSION = 8
    const val HOUR_MS = 3_600_000L
    private const val MINUTE_MS = 60_000L
    /** A raid that never reports back counts as lost after this long. */
    const val RAID_LIMIT_MS = 45 * MINUTE_MS
    const val RAID_MAX_TICKS = 10 * 60 * 30
    const val RAID_MAX_COMMANDS = 400
    /** Offline production per minute times this is the online production per hour. */
    const val INCOME_PER_HOUR = 12
    /** Percent of the coins of a first victory that a hunt brings. */
    private const val HUNT_COINS = 25
    /** A Keep can be raised this far, two levels more with every age. */
    const val MAX_KEEP = 13
    private const val FIRST_KEEP = 5

    private val buildMinutes = longArrayOf(1, 15, 60, 240, 600)
    private val keepMinutes = longArrayOf(120, 600, 1800, 4320, 4320, 5760, 5760, 7200, 7200, 8640, 8640, 10080)

    /** A city founded [now] in a world that opened at [worldStartMs] and plays by [rules]. */
    fun newCity(seed: Long, now: Long, rules: WorldRules = WorldRules(), worldStartMs: Long = now, knowledge: Int = 0) = CityState(
        seed, now, gold = rules.startGold * HOUR_MS, wood = rules.startWood * HOUR_MS, stone = rules.startStone * HOUR_MS,
        coins = rules.startCoins.toLong(), rules = rules,
        // The later the age of the others, the longer the head start.
        fastKeep = if (isLate(rules, worldStartMs, now)) (rules.lateKeep + 2 * knowledge).coerceAtMost(MAX_KEEP - 2) else 0,
        deeds = CityDeeds(joinedMs = now), shieldMs = now + rules.shieldDays * WorldTime.DAY_MS, knowledge = knowledge, worldMs = worldStartMs, charges = 0,
    )

    /** Whether somebody who arrives [now] gets the head start for latecomers. */
    fun isLate(rules: WorldRules, worldStartMs: Long, now: Long): Boolean =
        rules.lateAfterDays > 0 && now - worldStartMs >= rules.lateAfterDays * WorldTime.DAY_MS

    // ------------------------------------------------------------------ numbers shown on the phone

    fun storage(city: CityState, keepLevel: Int = city.keepLevel): Int = 
        (city.rules.storage.toLong() * keepLevel * (100 + 5 * city.keepGem) / 100 * SeasonRules.room(city) / 100).toInt()
    /** The highest level of the Keep in this age. */
    fun maxKeep(era: Era): Int = FIRST_KEEP + 2 * era.ordinal
    // The land around the Keep has an end: later levels give less room.
    fun maxBuildings(keepLevel: Int): Int = 6 + 4 * minOf(keepLevel, FIRST_KEEP) + 2 * (keepLevel - FIRST_KEEP).coerceAtLeast(0)
    fun maxWalls(keepLevel: Int): Int = 30 * minOf(keepLevel, FIRST_KEEP) + 10 * (keepLevel - FIRST_KEEP).coerceAtLeast(0)
    fun maxLevel(keepLevel: Int): Int = keepLevel + 1

    /** How long the builders of [city] need to bring a [defId] to [level]. */
    fun buildMs(city: CityState, defId: String, level: Int): Long =
        if (defId == "wall") 0L else workMs(city, buildMinutes[(level - 1).coerceIn(0, buildMinutes.size - 1)])

    private fun workMs(city: CityState, minutes: Long): Long {
        val speed = city.rules.buildSpeed.toLong() * (if (city.hasFastStart) city.rules.lateSpeed else 100) * (if (city.event == EventKind.BUILDERS) 2 else 1)
        return (minutes * MINUTE_MS * 10_000L / speed).coerceAtLeast(1000L)
    }

    /** What the next level of the Keep costs, or null if there is none (in this age). */
    fun keepCost(city: CityState): Cost? = city.keepLevel.let { if (it >= maxKeep(city.era)) null else Cost(900 * it, 500 * it, 600 * it) }
    /** How long the next Keep level takes. */
    fun keepMs(city: CityState): Long = workMs(city, keepMinutes[(city.keepLevel - 1).coerceIn(0, keepMinutes.size - 1)])

    /** Coins for winning the next raid. */
    fun raidCoins(city: CityState, event: EventKind? = city.event): Int =
        ((10L + 2 * city.wave) * (if (city.wave % 5 == 0) 2 else 1) * city.rules.raidCoins / 100 *
            (if (event == EventKind.CARAVANS) 200 else if (event == EventKind.GRAND_MARKET) 150 else 100) / 100).toInt()

    /** Coins for beating the last wave once more. */
    fun huntCoins(city: CityState, event: EventKind? = city.event): Int =
        raidCoins(city.copy(wave = (city.wave - 1).coerceAtLeast(1)), event) * HUNT_COINS / 100

    /** Income per hour. Building sites earn nothing yet; a building being upgraded keeps its old income. */
    fun perHour(city: CityState): Cost {
        val keep = Content.keepProduction
        val k = INCOME_PER_HOUR * (10 + 2 * (city.keepLevel - 1))
        var gold = keep.gold * k / 10
        var wood = keep.wood * k / 10
        var stone = keep.stone * k / 10
        for (s in city.structures) {
            if (!Content.isBuilding(s.defId) || city.jobAt(s.x, s.y)?.isSite == true) continue
            val p = Content.building(s.defId).produces
            val f = INCOME_PER_HOUR * (10 + 6 * (s.level - 1)) * (10 + s.power)
            gold += p.gold * f / 100
            wood += p.wood * f / 100
            stone += p.stone * f / 100
        }
        fun share(n: Int) = earned(city, n)
        return Cost(share(gold), share(wood), share(stone))
    }

    /** What becomes of a normal hourly income of [n] under the rules of this world and the head start of [city]. */
    fun earned(city: CityState, n: Int): Int =
        (n * city.rules.income.toLong() * (if (city.hasFastStart) city.rules.lateSpeed else 100) / 10_000L * SeasonRules.income(city) / 100).toInt() * (if (city.blessedUntil(Blessing.HARVEST) > city.updatedMs) 2 else 1)

    // ------------------------------------------------------------------ time

    /**
     * The city at [clock]: income collected and finished work done. Going there in one step or in many gives
     * exactly the same city, so nothing has to be stored while the player is away.
     */
    fun at(city: CityState, clock: Long): CityState {
        val now = maxOf(clock, city.updatedMs)
        var c = city
        c.siege?.let { if (now >= it.startMs + SiegeRules.LIMIT_MS) c = SiegeRules.breakOff(c) }
        c.raid?.let { raid ->
            val limit = raid.startMs + RAID_LIMIT_MS
            if (now < limit) return accrue(c, now)
            c = lost(accrue(c, maxOf(limit, c.updatedMs)), raid.id)
        }
        while (true) {
            val job = c.jobs.minByOrNull { it.endsMs }
            val work = c.work
            if (work != null && work.endsMs <= now && (job == null || work.endsMs <= job.endsMs)) {
                c = SeasonRules.finish(accrue(c, maxOf(work.endsMs, c.updatedMs)))
                continue
            }
            if (job == null || job.endsMs > now) break
            c = finish(accrue(c, maxOf(job.endsMs, c.updatedMs)), job)
        }
        return MarchRules.at(accrue(c, now), now)
    }

    private fun accrue(city: CityState, until: Long): CityState {
        // The harvest may end on the way.
        val turn = city.blessedUntil(Blessing.HARVEST)
        return if (turn > city.updatedMs && turn < until) grown(grown(city, turn), until) else grown(city, until)
    }

    private fun grown(city: CityState, until: Long): CityState {
        val elapsed = until - city.updatedMs
        if (elapsed <= 0L) return city
        val income = perHour(city)
        val cap = storage(city) * HOUR_MS
        // Loot may overfill the store; only income stops when it is full.
        fun grow(have: Long, perHour: Int): Long = when {
            have >= cap || perHour <= 0 -> have
            elapsed >= (cap - have) / perHour + 1 -> cap
            else -> minOf(cap, have + perHour * elapsed)
        }
        return city.copy(
            updatedMs = until,
            gold = grow(city.gold, income.gold), wood = grow(city.wood, income.wood), stone = grow(city.stone, income.stone),
            // A raid is fought with the blessings of its first moment, whoever looks at it and when.
            blessings = if (city.raid != null || city.blessings.none { it.endsMs <= until }) city.blessings else city.blessings.filter { it.endsMs > until },
        )
    }

    private fun finish(city: CityState, job: CityJob): CityState {
        val jobs = city.jobs - job
        if (job.isKeep) return city.copy(keepLevel = job.level, jobs = jobs)
        return city.copy(
            jobs = jobs,
            structures = city.structures.map { if (it.x == job.x && it.y == job.y) it.copy(level = job.level) else it },
        )
    }

    // ------------------------------------------------------------------ orders

    /** Carries out [order] on a city that is already up to date (see [at]). */
    fun order(city: CityState, order: CityOrder): CityOutcome {
        if (city.raid != null && order !is CityOrder.EndRaid) return CityOutcome(city, "Finish the raid first")
        if (city.siege != null && order !is CityOrder.BeginSiege) return CityOutcome(city, "Finish the siege first")
        if (order.serverOnly) return CityOutcome(city, "Only the server can decide this")
        return when (order) {
            is CityOrder.BeginSiege ->
                if (city.siege?.id != order.siegeId) CityOutcome(city, "That siege is already over") else CityOutcome(SiegeRules.begin(city))
            is CityOrder.Recall -> {
                val m = city.march
                if (m == null || m.id != order.marchId || m.returning) CityOutcome(city, "The army is already on its way home")
                else CityOutcome(MarchRules.at(city.copy(march = m.turned(city.updatedMs)), city.updatedMs))
            }
            is CityOrder.Build -> build(city, order)
            is CityOrder.Upgrade -> upgrade(city, order.x, order.y)
            is CityOrder.Specialize -> change(city, order.x, order.y) { game, s ->
                Command.Specialize(s.id, order.specialization) to negative(game.specializationCost())
            }
            is CityOrder.Priority -> change(city, order.x, order.y) { _, s -> Command.SetPriority(s.id, order.priority) to Balance() }
            is CityOrder.Sell -> sell(city, order.x, order.y)
            is CityOrder.Recruit -> recruit(city, order.unitId)
            CityOrder.UpgradeKeep -> upgradeKeep(city)
            CityOrder.BeginWork -> SeasonRules.begin(city)
            is CityOrder.StartRaid -> when {
                order.raidId.length !in 8..64 -> CityOutcome(city, "Invalid raid")
                city.structures.none { Content.isTower(it.defId) && it.defId != "wall" && city.jobAt(it.x, it.y)?.isSite != true } ->
                    CityOutcome(city, "Finish a tower first")
                order.hunt && city.wave < 2 -> CityOutcome(city, "Win a raid first")
                else -> CityOutcome(city.copy(raid = CityRaid(order.raidId, city.updatedMs, order.hunt)))
            }
            is CityOrder.EndRaid -> endRaid(city, order)
            else -> CityOutcome(city, "Unknown order")
        }
    }

    /** A change of the stored resources in whole units. */
    private class Balance(val gold: Int = 0, val wood: Int = 0, val stone: Int = 0)

    private fun negative(c: Cost) = Balance(-c.gold, -c.wood, -c.stone)
    private fun positive(c: Cost) = Balance(c.gold, c.wood, c.stone)

    private fun CityState.plus(b: Balance) = copy(
        gold = (gold + b.gold * HOUR_MS).coerceAtLeast(0L),
        wood = (wood + b.wood * HOUR_MS).coerceAtLeast(0L),
        stone = (stone + b.stone * HOUR_MS).coerceAtLeast(0L),
    )

    private fun affordable(city: CityState, c: Cost): Boolean =
        city.resources.let { it.gold >= c.gold && it.wood >= c.wood && it.stone >= c.stone }

    private fun build(city: CityState, o: CityOrder.Build): CityOutcome {
        if (!Content.isTower(o.defId) && !Content.isBuilding(o.defId)) return CityOutcome(city, "Unknown building")
        val wall = o.defId == "wall"
        val same = city.structures.count { (it.defId == "wall") == wall }
        val error = when {
            wall && same >= maxWalls(city.keepLevel) -> "Only ${maxWalls(city.keepLevel)} walls. Upgrade the Keep for more."
            !wall && same >= maxBuildings(city.keepLevel) -> "Only ${maxBuildings(city.keepLevel)} buildings. Upgrade the Keep for more."
            !wall && city.jobs.size >= city.rules.builders -> "All builders are busy"
            else -> null
        }
        if (error != null) return CityOutcome(city, error)
        val game = plan(city)
        val result = game.execute(Command.Place(o.defId, o.x, o.y))
        if (result is CommandResult.Rejected) return CityOutcome(city, result.reason)
        val paid = city.plus(negative(game.costOf(o.defId))).copy(
            structures = game.toSave().structures,
            deeds = if (wall) city.deeds else city.deeds.copy(built = city.deeds.built + 1),
        )
        val time = buildMs(city, o.defId, 1)
        return CityOutcome(if (time == 0L) paid else paid.copy(jobs = paid.jobs + CityJob(o.x, o.y, 1, city.updatedMs, city.updatedMs + time)))
    }

    private fun upgrade(city: CityState, x: Int, y: Int): CityOutcome {
        val game = plan(city)
        val s = game.structureAt(x, y)?.takeIf { it.kind != StructureKind.KEEP } ?: return CityOutcome(city, "Nothing to upgrade here")
        val cost = game.upgradeCost(s)
        val error = when {
            city.jobAt(x, y) != null -> "The builders are already working here"
            cost == null -> "Max level"
            s.level >= maxLevel(city.keepLevel) -> "Upgrade the Keep to level ${s.level} first"
            city.jobs.size >= city.rules.builders -> "All builders are busy"
            !affordable(city, cost) -> "Not enough resources"
            else -> null
        }
        if (error != null || cost == null) return CityOutcome(city, error)
        // Walls are raised at once and could be sold again: no points for them.
        val points = if (s.defId == "wall") 0 else EventRules.UPGRADE
        return CityOutcome(
            EventRules.scored(city, points, city.updatedMs).plus(negative(cost)).copy(
                structures = city.structures.map { if (it.x == x && it.y == y) it.copy(invested = it.invested + cost) else it },
                jobs = city.jobs + CityJob(x, y, s.level + 1, city.updatedMs, city.updatedMs + buildMs(city, s.defId, s.level + 1)),
                deeds = city.deeds.copy(upgraded = city.deeds.upgraded + 1),
            ),
        )
    }

    private fun upgradeKeep(city: CityState): CityOutcome {
        val cost = keepCost(city)
        val error = when {
            cost == null -> if (city.keepLevel >= MAX_KEEP) "The Keep is at its highest level" else "The next age allows a higher Keep"
            city.keepJob != null -> "The Keep is already being upgraded"
            city.jobs.size >= city.rules.builders -> "All builders are busy"
            !affordable(city, cost) -> "Not enough resources"
            else -> null
        }
        if (error != null || cost == null) return CityOutcome(city, error)
        val job = CityJob(CityJob.KEEP, CityJob.KEEP, city.keepLevel + 1, city.updatedMs, city.updatedMs + keepMs(city))
        return CityOutcome(EventRules.scored(city, EventRules.UPGRADE, city.updatedMs).plus(negative(cost)).copy(jobs = city.jobs + job, deeds = city.deeds.copy(upgraded = city.deeds.upgraded + 1)))
    }

    private fun sell(city: CityState, x: Int, y: Int): CityOutcome {
        val job = city.jobAt(x, y)
        val site = city.structures.firstOrNull { it.x == x && it.y == y }
        if (job != null && job.isSite && site != null) {
            return CityOutcome(
                city.plus(positive(site.invested)).copy(
                    structures = city.structures - site, jobs = city.jobs - job,
                    deeds = city.deeds.copy(built = (city.deeds.built - 1).coerceAtLeast(0)),
                ),
            )
        }
        return change(city, x, y) { game, s -> Command.Sell(s.id) to positive(game.sellValue(s)) }
    }

    /** Runs one of the base's own commands on the structure at ([x], [y]) and books the resources exactly. */
    private fun change(city: CityState, x: Int, y: Int, command: (BaseGame, Structure) -> Pair<Command, Balance>): CityOutcome {
        if (city.jobAt(x, y) != null) return CityOutcome(city, "The builders are still working here")
        val game = plan(city)
        val s = game.structureAt(x, y) ?: return CityOutcome(city, "Nothing stands here")
        val (cmd, price) = command(game, s)
        val result = game.execute(cmd)
        if (result is CommandResult.Rejected) return CityOutcome(city, result.reason)
        return CityOutcome(city.plus(price).copy(structures = game.toSave().structures))
    }

    private fun recruit(city: CityState, unitId: String): CityOutcome {
        if (!Content.isUnit(unitId)) return CityOutcome(city, "Unknown soldier")
        // An unfinished Barracks can't train anyone.
        val game = base(city, finishedOnly = true).also { it.addAwayTroops(city.march?.troops.orEmpty()) }
        val result = game.execute(Command.Recruit(unitId))
        if (result is CommandResult.Rejected) return CityOutcome(city, result.reason)
        return CityOutcome(
            city.plus(negative(Content.unit(unitId).cost)).copy(
                troops = game.toSave().troops, deeds = city.deeds.copy(soldiersTrained = city.deeds.soldiersTrained + 1),
            ),
        )
    }

    // ------------------------------------------------------------------ raids

    private fun endRaid(city: CityState, order: CityOrder.EndRaid): CityOutcome {
        val raid = city.raid
        if (raid == null || raid.id != order.raidId) return CityOutcome(city, "That raid is already over")
        if (order.retreat) return CityOutcome(lost(city, raid.id))
        val battle = replay(city, order.commands)
        return CityOutcome(BurnRules.spent(if (raid.hunt) settleHunt(city, raid, battle) else settle(city, battle), battle.spent, weapons = !raid.hunt), battle = battle)
    }

    /** Fights the raid again from the player's commands. The result is the only one that counts. */
    fun replay(city: CityState, commands: List<RaidCommand>): CityBattle {
        val battle = CityBattle(city)
        var next = 0
        while (!battle.over) {
            while (next < commands.size && next < RAID_MAX_COMMANDS && commands[next].tick <= battle.game.tick) battle.act(commands[next++].cmd)
            battle.step()
            for (e in battle.game.events) if (e is GameEvent.EnemyDied) battle.fallen += Kill(e.defId, e.x, e.y)
            battle.game.events.clear()
        }
        return battle
    }

    /** A hunt: experience, a few coins and the finds. Walls and soldiers are as good as before. */
    private fun settleHunt(city: CityState, raid: CityRaid, battle: CityBattle): CityState {
        val fought = battle.game.toSave().structures.associateBy { it.x to it.y }
        val kills = battle.game.stats.kills
        val coins = if (battle.won) huntCoins(city, EventRules.at(city, raid.startMs)) else 0
        return EventRules.scored(city, if (battle.won) EventRules.HUNT else 0, raid.startMs).copy(
            structures = city.structures.map { s -> fought[s.x to s.y]?.let { s.copy(xp = it.xp, kills = it.kills) } ?: s },
            coins = city.coins + coins,
            raid = null,
            report = CityReport(raid.id, battle.wave, battle.won, coins = coins, kills = kills, ticks = battle.game.tick, hunt = true),
            deeds = city.deeds.copy(kills = city.deeds.kills + kills, hunts = city.deeds.hunts + 1),
        )
    }

    private fun settle(city: CityState, battle: CityBattle): CityState {
        val raid = city.raid ?: return city
        val after = battle.game.toSave()
        val fought = after.structures.associateBy { it.x to it.y }
        // Sites were not part of the battle; walls that fell are gone.
        val standing = city.structures.mapNotNull { s -> if (city.jobAt(s.x, s.y)?.isSite == true) s else fought[s.x to s.y] }
        // Survivors rest and heal at home.
        val survivors = after.troops.map { it.copy(hp = Content.unit(it.defId).hp) }
        val soldiersLost = (city.troops.size - survivors.size).coerceAtLeast(0)
        val wallsLost = (city.structures.size - standing.size).coerceAtLeast(0)
        val scarred = city.copy(
            structures = standing,
            jobs = city.jobs.filter { job -> job.isKeep || standing.any { it.x == job.x && it.y == job.y } },
            troops = survivors,
            deeds = city.deeds.copy(soldiersLost = city.deeds.soldiersLost + soldiersLost, wallsLost = city.deeds.wallsLost + wallsLost),
        )
        val kills = battle.game.stats.kills
        if (!battle.won) return lost(scarred, raid.id, soldiersLost, wallsLost, kills, battle.game.tick)
        val gold = battle.game.res.gold.toInt()
        val coins = raidCoins(city, EventRules.at(city, raid.startMs))
        return EventRules.scored(scarred, EventRules.RAID, raid.startMs).plus(Balance(gold = gold)).copy(
            wave = city.wave + 1,
            coins = city.coins + coins,
            raid = null,
            report = CityReport(raid.id, city.wave, true, gold, coins, soldiersLost, wallsLost, kills = kills, ticks = battle.game.tick),
            deeds = scarred.deeds.won(kills, gold, (battle.game.keepHp * 100 / battle.game.keepMaxHp).coerceIn(1, 100)),
        )
    }

    private fun lost(
        city: CityState, raidId: String, soldiersLost: Int = 0, wallsLost: Int = 0, kills: Int = 0, ticks: Int = 0,
    ): CityState {
        if (city.raid?.hunt == true) {
            return city.copy(raid = null, report = CityReport(raidId, (city.wave - 1).coerceAtLeast(1), false, kills = kills, ticks = ticks, hunt = true))
        }
        val have = city.resources
        fun share(n: Int) = (n.toLong() * city.rules.plunder / 100).toInt()
        val taken = Cost(share(have.gold), share(have.wood), share(have.stone))
        return city.plus(negative(taken)).copy(
            raid = null,
            report = CityReport(
                raidId, city.wave, false, soldiersLost = soldiersLost, wallsLost = wallsLost, plundered = taken, kills = kills, ticks = ticks,
            ),
            deeds = city.deeds.lost(kills),
        )
    }

    // ------------------------------------------------------------------ the server's keeper

    /** Gives (or, with negative numbers, takes) resources and coins. Nothing ever drops below zero. */
    fun grant(city: CityState, gold: Int = 0, wood: Int = 0, stone: Int = 0, coins: Long = 0): CityState =
        city.plus(Balance(gold, wood, stone)).copy(coins = (city.coins + coins).coerceAtLeast(0L))

    /** Everything the builders are working on is done at once. */
    fun finishWork(city: CityState): CityState = city.jobs.sortedBy { it.endsMs }.fold(city) { c, job -> finish(c, job) }

    /** The great work is done at once, or null if there is none. */
    fun finishStudy(city: CityState): CityState? = if (city.work == null) null else SeasonRules.finish(city)

    // ------------------------------------------------------------------ the 3D base

    /** The base as the player plans it, building sites included. */
    fun plan(city: CityState): BaseGame = base(city, finishedOnly = false)

    /** The base as raiders find it: building sites don't fight. */
    internal fun battlefield(city: CityState): BaseGame = base(city, finishedOnly = true)

    /** Health of the Keep on top of what its level gives. */
    private fun keepLife(city: CityState): Int = ItemRules.keepHealth(city.keepGem).let { gems ->
        if (!city.blessed(Blessing.AEGIS)) gems else gems + (Content.KEEP_MAX_HP + 5 * (city.keepLevel - 1) + gems) / 2
    }

    private fun base(city: CityState, finishedOnly: Boolean): BaseGame {
        val structures = if (finishedOnly) city.structures.filter { city.jobAt(it.x, it.y)?.isSite != true } else city.structures
        return BaseGame(city.seed).also {
            it.loadFrom(city.toSave(structures))
            it.applyEvolution(city.era, SeasonRules.strength(city) * (if (city.blessed(Blessing.FURY)) BurnRules.FURY else 1f))
            it.upgradeKeep(city.keepLevel, keepLife(city))
            it.equip(city)
            it.productionMult = 0f
        }
    }
}

// ---------------------------------------------------------------------------------- messages

/** Player → server: show me my city in world [worldId] (founded on the first visit). */
@Serializable @SerialName("cRead")
data class CityRead(val worldId: String = "") : NetMsg()

/** Player → server: do this. A repeated [requestId] is answered but never carried out twice. */
@Serializable @SerialName("cDo")
data class CityDo(val requestId: String, val order: CityOrder, val worldId: String = "") : NetMsg()

/** Server → player: the city as it is now, after [requestId] (or the reason why the order was refused). */
@Serializable @SerialName("cView")
data class CityView(
    val worldId: String,
    /** Server clock when this was sent, for the countdowns. */
    val nowMs: Long,
    val worldStartMs: Long,
    val city: CityState? = null,
    val items: List<Item> = emptyList(),
    val requestId: String? = null,
    val error: String? = null,
    val worldName: String = "",
    val phase: WorldPhase = WorldPhase.OPEN,
    /** Words of the server's keeper to everybody in this world. */
    val message: String = "",
    /** The end of the season: its chronicle and the winner's city, from which the Ark leaves. */
    val finale: SeasonFinale? = null,
    val finaleCity: CityState? = null,
    /** There is no city to show (any more), see [error]; asking again would not help. */
    val gone: Boolean = false,
    /** How the jewel of this order did. */
    val forged: Forged? = null,
    /** Offers on the market that wait for this ruler's word. */
    val offers: Int = 0,
    /** The latest line of the trade book. */
    val trade: Trade? = null,
    /** Another ruler whose Ark is about to leave. */
    val launch: RulerLine? = null,
    /** Armies on their way to this city. */
    val incoming: List<Incoming> = emptyList(),
    /** Who is attacking this city at this moment. */
    val assault: String? = null,
    /** The own alliance and its short name, "" = none. */
    val alliance: String = "",
    val tag: String = "",
    /** Invitations of alliances, or requests to join the own one, that wait for an answer. */
    val calls: Int = 0,
) : NetMsg()
