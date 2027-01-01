package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.BossGuest
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.MapBoss
import com.marian1x.agesofsiege.core.Province
import com.marian1x.agesofsiege.core.RealmMap
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.Spot
import kotlinx.serialization.Serializable

/** What one ruler has done to a beast, in points of its life. */
@Serializable
internal data class Blow(val siegeId: String, val points: Int)

/** The beast of a province, or the lair it has left. */
@Serializable
internal data class Beast(
    val kind: BossKind,
    val level: Int,
    val bornMs: Long,
    val leavesMs: Long,
    /** By the owner of the army. They count until [rageMs]. */
    val blows: Map<String, Blow> = emptyMap(),
    val rageMs: Long = 0,
    /** It fell then; 0 = it lives, or it left unbeaten. */
    val fellMs: Long = 0,
    /** The lair is empty until then; 0 = the beast is there. */
    val backMs: Long = 0,
) {
    val there: Boolean get() = backMs == 0L
    fun raging(now: Long) = there && now < rageMs
    fun life(now: Long): Int = if (raging(now)) (kind.life - blows.values.sumOf { it.points }).coerceAtLeast(0) else kind.life
}

/** What a beast left for a ruler who was busy when it fell. */
@Serializable
internal data class Hoard(val siegeId: String, val loot: Cost, val coins: Int, val prizes: List<String>)

/** The great beasts of the online worlds, see [Bosses]. Lives on the worker of [WorldService]. */
internal class Lairs(
    private val alliances: Alliances,
    private val province: (WorldStore, Int) -> Province,
    private val provinces: (WorldStore) -> Int,
    private val present: (Account, Long) -> Boolean,
    private val rewarded: (Account, Long) -> Account,
    private val tell: (WorldStore, Account) -> Unit,
    /** News for everybody in the chat. */
    private val news: (WorldStore, String) -> Unit,
    private val itemId: () -> Long,
    private val roll: () -> Double,
) {
    var metrics: Metrics? = null

    /** The beast that [ref] stands for, if it is at home. */
    fun beast(store: WorldStore, ref: String): Beast? =
        Bosses.parse(ref)?.let { store.meta.beasts[it] }?.takeIf { it.there && store.meta.rules.bosses > 0 }

    fun spot(store: WorldStore, ref: String): Spot? =
        Bosses.parse(ref)?.takeIf { it in 0 until provinces(store) }?.let { Spot(it, province(store, it).lair) }

    private val forts = HashMap<String, CityState>()

    fun fort(store: WorldStore, n: Int, b: Beast): CityState {
        if (forts.size > 100) forts.clear()
        val seed = Math.floorMod(province(store, n).seed + 4_409, 0x1000000L)
        return forts.getOrPut("$seed ${b.kind} ${b.level}") { Bosses.fort(b.kind, b.level, seed) }
    }

    /** Beasts come and go. One change at a time is enough. */
    fun live(store: WorldStore, now: Long) {
        if (store.meta.rules.bosses == 0) return
        for (n in 0 until provinces(store)) {
            val b = store.meta.beasts[n]
            if (b != null && b.there) {
                if (now < b.leavesMs || b.raging(now) || store.all.any { it.city.march?.ref == Bosses.ref(n) || it.city.siege?.ref == Bosses.ref(n) }) continue
                change(store, n, b.copy(blows = emptyMap(), rageMs = 0, backMs = now + 6 * CityRules.HOUR_MS))
                return
            }
            if (b != null && now < b.backMs) continue
            // It is a match for the stronger half of those who live there.
            val keeps = store.all.filter { it.plot >= 0 && it.plot / RealmMap.PLOTS == n && present(it, now) }.map { it.city.keepLevel }.sortedDescending()
            if (keeps.isEmpty() || keeps[0] < 3) continue
            val level = keeps.take((keeps.size + 1) / 2).average().toInt()
            val kinds = BossKind.entries.filter { it.rulers <= store.size }
            var dice = (roll() * kinds.sumOf { it.weight }).toInt()
            send(store, n, kinds.first { dice -= it.weight; dice < 0 }, level, now)
            return
        }
    }

    /** Why the ruler [a] can't lure the beast that comes for [jewel] now, or null. */
    fun lureRefusal(store: WorldStore, a: Account, jewel: Jewel, now: Long): String? {
        if (a.plot < 0) return "Your city has no place on the map yet"
        if (store.meta.rules.bosses == 0) return "No great beasts live in this world"
        val kind = BurnRules.beast(jewel)
        val b = store.meta.beasts[a.plot / RealmMap.PLOTS]
        val rest = (b?.fellMs?.takeIf { it > 0 } ?: 0L) + BurnRules.LURE_PAUSE_MS - now
        return when {
            b != null && b.there -> "The ${b.kind.label} is already in your province"
            a.city.keepLevel < 3 -> "The Keep must reach level 3 first"
            store.size < kind.rulers -> "The ${kind.label} only comes to a world with ${kind.rulers} rulers. Use a smaller jewel"
            b != null && b.fellMs > 0 && rest > 0 -> "The beasts still smell blood. Try again in ${rest / CityRules.HOUR_MS + 1} hours"
            else -> null
        }
    }

    /** The ruler [a] has burned [jewel] before the lair of the own province. */
    fun lure(store: WorldStore, a: Account, jewel: Jewel, now: Long): Beast =
        send(store, a.plot / RealmMap.PLOTS, BurnRules.beast(jewel), a.city.keepLevel, now, by = a.name)

    /** A new beast settles in province [n], whatever was there before; perhaps somebody ([by]) has called it. */
    fun send(store: WorldStore, n: Int, kind: BossKind, level: Int, now: Long, by: String? = null): Beast {
        val b = Beast(kind, level.coerceIn(1, CityRules.MAX_KEEP), now, now + Bosses.STAY_MS)
        change(store, n, b)
        news(store, (if (by == null) "${article(kind)} (level ${b.level}) has settled in province ${n + 1}!" else "$by has burned a jewel, and ${article(kind).replaceFirstChar { it.lowercase() }} (level ${b.level}) came to province ${n + 1}!") + " It takes at least ${kind.armies} armies to bring it down.")
        return b
    }

    fun remove(store: WorldStore, n: Int, now: Long): Beast {
        val b = store.meta.beasts[n]?.takeIf { it.there } ?: throw Refusal("There is no beast in that province")
        change(store, n, b.copy(blows = emptyMap(), rageMs = 0, backMs = now + b.kind.restHours * CityRules.HOUR_MS))
        return b
    }

    private fun article(kind: BossKind) = if (kind == BossKind.DRAGON) "An ${kind.label}" else "A ${kind.label}"

    private fun change(store: WorldStore, n: Int, b: Beast) = store.commit(emptyList(), newMeta = meta(store, n, b))
    private fun meta(store: WorldStore, n: Int, b: Beast) = store.meta.copy(beasts = store.meta.beasts + (n to b))

    /** Why [a] can't fight the beast [b] at [now], or null. */
    fun refusal(a: Account, b: Beast, now: Long): String? =
        if (b.raging(now) && a.owner in b.blows) "You have struck it already. Now your allies must finish it" else null

    /** What the AI [a] does before the lair: true = fight, false = go home, null = wait for the players. */
    fun advice(store: WorldStore, a: Account, ref: String, now: Long): Boolean? {
        val b = beast(store, ref) ?: return false
        if (refusal(a, b, now) != null) return false
        val friends = store.all.filter { it.ai == null && alliances.allied(it, a) }
        return when {
            b.raging(now) && friends.any { it.owner in b.blows } || friends.any { it.city.siege?.let { s -> s.ref == ref && s.begun } == true } -> true
            friends.any { f -> f.city.march?.let { it.ref == ref && !it.returning } == true } -> null
            else -> false
        }
    }

    // ------------------------------------------------------------ the blow

    /** Books the battle of [me] with the beast, and its fall if this was the last blow. */
    fun settle(store: WorldStore, me: Account, battle: SiegeBattle, now: Long): Account {
        val siege = me.city.siege ?: throw Refusal("That siege is already over")
        val n = Bosses.parse(siege.ref) ?: -1
        val kind = BossKind.ofSkin(siege.fort.keepSkin)
        val city = kind?.let { Bosses.settle(me.city, battle, it, siege.fort.keepLevel, now) }
        if (city == null) {
            val out = me.copy(city = SiegeRules.breakOff(me.city).copy(march = me.city.march?.turned(now)))
            store.commit(out)
            return out
        }
        val out = me.copy(city = city)
        val b = store.meta.beasts[n]?.takeIf { it.kind == kind && it.bornMs <= siege.startMs }
        val blow = Blow(siege.id, battle.damage)
        if (me.ai == null) metrics?.struck()
        if (b == null || blow.points == 0 || (!b.there && b.fellMs < siege.startMs)) {
            store.commit(out)
            return out
        }
        // Somebody who was still fighting when it fell has helped as well.
        if (!b.there) return collect(out, hoard(store, b, blow, best = false), now).also { store.commit(it) }
        val goesOn = b.rageMs > 0 && siege.startMs < b.rageMs
        val hit = b.copy(
            blows = (if (goesOn) b.blows else emptyMap()) + (me.owner to blow),
            rageMs = if (goesOn) b.rageMs else now + store.meta.rules.bossMinutes * 60_000L,
        )
        if (hit.blows.values.sumOf { it.points } < hit.kind.life) {
            store.commit(listOf(out), newMeta = meta(store, n, hit))
            for (a in friends(store, me)) if (a.city.march?.ref == siege.ref) tell(store, a)
            return out
        }
        return fall(store, n, hit, out, now)
    }

    private fun friends(store: WorldStore, me: Account) = store.all.filter { it.ai == null && it.owner != me.owner && alliances.allied(it, me) }

    private fun fall(store: WorldStore, n: Int, b: Beast, last: Account, now: Long): Account {
        val best = b.blows.maxBy { it.value.points }.key
        val paid = b.blows.entries.sortedByDescending { it.value.points }.mapNotNull { (owner, blow) ->
            val a = if (owner == last.owner) last else store.account(owner) ?: return@mapNotNull null
            collect(a, hoard(store, b, blow, owner == best), now)
        }
        store.commit(paid, newMeta = meta(store, n, b.copy(fellMs = now, backMs = now + b.kind.restHours * CityRules.HOUR_MS)))
        val names = paid.map { it.name }
        news(store, "The ${b.kind.label} of province ${n + 1} has fallen! Brought down by ${names.take(4).joinToString(", ")}${if (names.size > 4) " and ${names.size - 4} more" else ""}.")
        for (a in paid) if (a.owner != last.owner) tell(store, a)
        metrics?.beastFell()
        return paid.first { it.owner == last.owner }
    }

    private fun hoard(store: WorldStore, b: Beast, blow: Blow, best: Boolean): Hoard = store.meta.rules.let { r ->
        Hoard(blow.siegeId, Bosses.loot(b.kind, b.level, blow.points, r), Bosses.coins(b.kind, b.level, blow.points, r), Bosses.prizes(b.kind, blow.points, best, r.jewels, roll))
    }

    /** [a] gets what a beast has left, or finds it after the raid that is fought right now. */
    private fun collect(a: Account, h: Hoard, now: Long): Account = collected(a.copy(hoards = a.hoards + h), now)

    /** A running raid must not change under the hands of the phone that fights it. */
    fun collected(a: Account, now: Long): Account {
        if (a.hoards.isEmpty() || a.city.raid != null) return a
        var out = a.copy(city = CityRules.at(a.city, maxOf(now, a.city.updatedMs)), hoards = emptyList())
        for (h in a.hoards) {
            val city = Bosses.paid(out.city, h.siegeId, h.loot, h.coins, h.prizes, now)
            out = out.copy(city = city, items = h.prizes.fold(out.items) { items, kind -> ItemRules.received(city, items, Item(itemId(), kind, ItemSource.WON, now)) })
        }
        return rewarded(out, now)
    }

    // ------------------------------------------------------------ what the phone sees

    fun view(store: WorldStore, n: Int, me: Account, now: Long): MapBoss? {
        val rules = store.meta.rules
        val b = store.meta.beasts[n]?.takeIf { rules.bosses > 0 } ?: return null
        val ref = Bosses.ref(n)
        val cell = province(store, n).lair
        if (!b.there) return if (b.backMs <= now) null else MapBoss(ref, b.kind, cell, b.level, backMs = b.backMs)
        val raging = b.raging(now)
        val guests = store.all.mapNotNull { a ->
            val c = MarchLook.at(a, now)
            val blow = if (raging) b.blows[a.owner]?.points ?: -1 else -1
            val fights = c.siege?.ref == ref && now < c.siege!!.startMs + SiegeRules.LIMIT_MS
            val comes = c.march?.takeIf { it.ref == ref && !it.returning }
            if (blow < 0 && !fights && comes == null) null else BossGuest(
                a.name, alliances.tag(store, a), if (fights) c.siege!!.army.troops.size else comes?.troops?.size ?: 0, comes?.arriveMs ?: 0, fights, blow,
                me = a.owner == me.owner, ally = a.owner != me.owner && alliances.allied(a, me),
            )
        }.sortedWith(compareByDescending<BossGuest> { it.me }.thenByDescending { it.ally }.thenByDescending { it.blow }.thenBy { it.arriveMs }).take(30)
        return MapBoss(
            ref, b.kind, cell, b.level, SiegeRules.strength(fort(store, n, b)), b.life(now), if (raging) b.rageMs else 0, rules.bossMinutes, b.leavesMs, 0,
            guests, Bosses.loot(b.kind, b.level, 100, rules), Bosses.coins(b.kind, b.level, 100, rules),
        )
    }

    /** The army of a city as it is now, without growing the whole city. */
    private object MarchLook {
        fun at(a: Account, now: Long): CityState = if (a.city.march == null) a.city else CityRules.at(a.city, maxOf(now, a.city.updatedMs))
    }
}
