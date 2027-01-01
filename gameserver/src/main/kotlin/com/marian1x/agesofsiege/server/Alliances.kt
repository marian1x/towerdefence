package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.AllianceCard
import com.marian1x.agesofsiege.core.AllianceMember
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.AllianceRank
import com.marian1x.agesofsiege.core.AllianceRules
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.WorldPhase
import kotlinx.serialization.Serializable

/** An alliance of one world. Who belongs to it stands in the accounts, see [Bond]. */
@Serializable
internal data class Alliance(val id: String, val name: String, val tag: String, val motto: String = "", val open: Boolean = true, val bornMs: Long = 0)

/** The place of a ruler in an alliance. */
@Serializable
internal data class Bond(val id: String, val rank: AllianceRank = AllianceRank.MEMBER, val sinceMs: Long = 0)

/**
 * Founding, joining, leaving and everything else about alliances. Only [WorldService]'s worker calls it.
 *
 * An AI ruler joins when it is invited, if that alliance is worth it, but never leads one: an alliance whose last
 * player has left is dissolved.
 */
internal class Alliances(
    private val ref: (WorldStore, String) -> String,
    private val byRef: (WorldStore, String) -> Account?,
    /** Whether a player is in this world right now. */
    private val online: (WorldStore, String) -> Boolean,
    private val fine: (String) -> Boolean,
    /** News for the chat room of an alliance. */
    private val news: (WorldStore, String, String) -> Unit,
    /** Something has changed for this ruler. */
    private val tell: (WorldStore, String) -> Unit,
    private val dissolved: (WorldStore, String) -> Unit = { _, _ -> },
) {
    fun of(store: WorldStore, a: Account?): Alliance? = a?.bond?.let { store.meta.alliances[it.id] }

    fun tag(store: WorldStore, a: Account?): String = of(store, a)?.tag.orEmpty()

    fun allied(a: Account, b: Account) = a.bond != null && a.bond.id == b.bond?.id

    fun members(store: WorldStore, id: String): List<Account> = store.all.filter { it.bond?.id == id }

    /** What waits for the word of [a]: invitations, or for an officer those who want to come in. */
    fun calls(store: WorldStore, a: Account): Int {
        val bond = a.bond ?: return a.invites.count { it in store.meta.alliances }
        return if (bond.rank == AllianceRank.MEMBER) 0 else store.all.count { bond.id in it.asks }
    }

    private fun card(store: WorldStore, x: Alliance, members: List<Account>, now: Long, me: Account?) = AllianceCard(
        x.id, x.name, x.tag, x.motto, members.size, members.sumOf { SiegeRules.strength(CityRules.at(it.city, now)).toLong() },
        members.firstOrNull { it.bond?.rank == AllianceRank.LEADER }?.name.orEmpty(), x.open, x.id in me?.asks.orEmpty(), x.id in me?.invites.orEmpty(),
    )

    private fun line(store: WorldStore, a: Account, now: Long, me: String, besiegers: Map<String, String>): AllianceMember {
        val c = CityRules.at(a.city, now)
        val ref = ref(store, a.owner)
        return AllianceMember(ref, a.name, c.keepLevel, SiegeRules.strength(c), a.bond?.rank ?: AllianceRank.MEMBER, a.owner == me, a.ai != null, a.ai == null && online(store, a.owner), besiegers[ref])
    }

    fun view(store: WorldStore, owner: String, now: Long, error: String? = null, note: String? = null): AllianceView {
        val me = store.account(owner)
        val size = store.meta.rules.allianceSize
        if (me == null || size == 0) return AllianceView(store.id, error = error)
        val groups = store.all.filter { it.bond != null }.groupBy { it.bond!!.id }
        val cards = store.meta.alliances.values.map { card(store, it, groups[it.id].orEmpty(), now, me) }
        val mine = me.bond?.id
        val besiegers = store.all.filter { a -> a.city.siege?.let { now < it.startMs + SiegeRules.LIMIT_MS } == true }.associate { it.city.siege!!.ref to it.name }
        return AllianceView(
            store.id, cards.firstOrNull { it.id == mine }, me.bond?.rank ?: AllianceRank.MEMBER,
            groups[mine].orEmpty().map { line(store, it, now, owner, besiegers) }.sortedWith(compareByDescending<AllianceMember> { it.rank }.thenByDescending { it.strength }),
            if (me.bond == null || me.bond.rank == AllianceRank.MEMBER) emptyList() else store.all.filter { mine in it.asks }.take(20).map { line(store, it, now, owner, emptyMap()) },
            cards.filter { it.id != mine }.sortedWith(compareByDescending<AllianceCard> { it.invited }.thenByDescending { it.strength }).take(50),
            size, error, note,
        )
    }

    /** All members and strengths, for the keeper's page. */
    fun cards(store: WorldStore, now: Long): List<AllianceCard> =
        store.meta.alliances.values.map { card(store, it, members(store, it.id), now, null) }.sortedByDescending { it.strength }

    /** Carries out [order] of [owner] and returns what to tell them, or throws a [Refusal]. */
    fun order(store: WorldStore, owner: String, order: AllianceOrder, now: Long): String? {
        val me = store.account(owner) ?: throw Refusal("You have no city in this world")
        val rules = store.meta.rules
        if (rules.allianceSize == 0) throw Refusal("This world has no alliances")
        if (store.meta.phase != WorldPhase.OPEN) throw Refusal("${store.meta.name} is closed at the moment")
        val bond = me.bond
        fun mine() = of(store, me) ?: throw Refusal("You are in no alliance")
        fun rank(least: AllianceRank) = mine().also { if (bond!!.rank < least) throw Refusal(if (least == AllianceRank.LEADER) "Only the leader can do that" else "Only the leader and the officers can do that") }
        fun member(r: String) = byRef(store, r)?.takeIf { it.bond?.id == bond?.id && it.owner != owner } ?: throw Refusal("This ruler is not in your alliance")
        return when (order) {
            is AllianceOrder.Found -> {
                if (bond != null) throw Refusal("Leave your alliance first")
                if (me.city.siege != null || me.city.raid != null) throw Refusal("Finish the battle first")
                val city = CityRules.at(me.city, now)
                if (city.keepLevel < AllianceRules.KEEP) throw Refusal("You need Keep level ${AllianceRules.KEEP} for that")
                if (city.coins < AllianceRules.COINS) throw Refusal("You need ${AllianceRules.COINS} coins for that")
                val made = named(store, Alliance(id(store), order.name, order.tag, order.motto, order.open, now))
                store.commit(listOf(me.copy(city = city.copy(coins = city.coins - AllianceRules.COINS), bond = Bond(made.id, AllianceRank.LEADER, now), asks = emptyList(), invites = emptyList())),
                    newMeta = store.meta.copy(alliances = store.meta.alliances + (made.id to made)))
                news(store, made.id, "${me.name} has founded ${made.name}")
                tell(store, owner)
                "${made.name} is founded!"
            }
            is AllianceOrder.Change -> {
                val x = rank(AllianceRank.LEADER)
                if (!fine(order.motto)) throw Refusal("Please choose other words")
                change(store, x.copy(motto = motto(order.motto), open = order.open))
                null
            }
            is AllianceOrder.Join -> {
                if (bond != null) throw Refusal("Leave your alliance first")
                val x = store.meta.alliances[order.id] ?: throw Refusal("This alliance is gone")
                if (x.open || x.id in me.invites) {
                    join(store, me, x, now)
                    "Welcome to ${x.name}!"
                } else {
                    if (x.id in me.asks) throw Refusal("You have asked already")
                    if (me.asks.size >= AllianceRules.MAX_ASKS) throw Refusal("You have asked ${AllianceRules.MAX_ASKS} alliances already")
                    store.commit(me.copy(asks = me.asks + x.id))
                    officers(store, x.id).forEach { tell(store, it.owner) }
                    "${x.name} will answer you"
                }
            }
            is AllianceOrder.Forget -> {
                store.commit(me.copy(asks = me.asks - order.id, invites = me.invites - order.id))
                officers(store, order.id).forEach { tell(store, it.owner) }
                tell(store, owner)
                null
            }
            is AllianceOrder.Answer -> {
                val x = rank(AllianceRank.OFFICER)
                val who = byRef(store, order.ref)?.takeIf { x.id in it.asks && it.bond == null } ?: throw Refusal("This ruler doesn't ask any more")
                if (order.yes) join(store, who, x, now) else {
                    store.commit(who.copy(asks = who.asks - x.id))
                    officers(store, x.id).forEach { tell(store, it.owner) }
                }
                null
            }
            is AllianceOrder.Invite -> {
                val x = rank(AllianceRank.OFFICER)
                val who = byRef(store, order.ref)?.takeIf { it.owner != owner } ?: throw Refusal("This ruler has left the world")
                if (who.bond != null) throw Refusal(if (who.bond.id == x.id) "${who.name} is in your alliance already" else "${who.name} is in another alliance")
                val all = members(store, x.id)
                when {
                    who.ai != null -> {
                        if (all.count { it.ai != null } >= AllianceRules.MAX_AI) throw Refusal("An alliance can have ${AllianceRules.MAX_AI} AI rulers at most")
                        val best = all.maxOf { CityRules.at(it.city, now).keepLevel }
                        if (CityRules.at(who.city, now).keepLevel > best + 1) throw Refusal("${who.name} only joins if one of you has a Keep of level ${CityRules.at(who.city, now).keepLevel - 1}")
                        // The news in the chat tells everybody.
                        join(store, who, x, now)
                        null
                    }
                    x.id in who.asks -> {
                        join(store, who, x, now)
                        null
                    }
                    else -> {
                        if (all.size >= rules.allianceSize) throw Refusal("${x.name} is full")
                        if (x.id in who.invites) throw Refusal("${who.name} is invited already")
                        store.commit(who.copy(invites = (who.invites + x.id).takeLast(AllianceRules.MAX_INVITES)))
                        tell(store, who.owner)
                        "${who.name} is invited"
                    }
                }
            }
            is AllianceOrder.Expel -> {
                val x = rank(AllianceRank.OFFICER)
                val who = member(order.ref)
                if (who.bond!!.rank >= bond!!.rank) throw Refusal("You can't send away ${who.name}")
                store.commit(who.copy(bond = null))
                news(store, x.id, "${me.name} has sent ${who.name} away")
                all(store, x.id)
                tell(store, who.owner)
                null
            }
            is AllianceOrder.Rank -> {
                val x = rank(AllianceRank.LEADER)
                val who = member(order.ref)
                if (who.ai != null) throw Refusal("An AI ruler can't lead others")
                if (order.rank == AllianceRank.LEADER) store.commit(me.copy(bond = bond!!.copy(rank = AllianceRank.OFFICER)), who.copy(bond = who.bond!!.copy(rank = AllianceRank.LEADER)))
                else store.commit(who.copy(bond = who.bond!!.copy(rank = order.rank)))
                news(store, x.id, "${who.name} is now ${if (order.rank == AllianceRank.LEADER) "the leader" else if (order.rank == AllianceRank.OFFICER) "an officer" else "a member"}")
                all(store, x.id)
                null
            }
            AllianceOrder.Leave -> {
                val x = mine()
                store.commit(me.copy(bond = null))
                news(store, x.id, "${me.name} has left")
                heal(store)
                all(store, x.id)
                tell(store, owner)
                "You have left ${x.name}"
            }
        }
    }

    private fun id(store: WorldStore) = generateSequence(1) { it + 1 }.map { "$it" }.first { it !in store.meta.alliances && store.all.none { a -> it in a.asks || it in a.invites || it == a.bond?.id } }

    private fun motto(text: String) = WordFilter.tidy(text).take(AllianceRules.MAX_MOTTO)

    /** [x] with a proper name that no other alliance has. */
    private fun named(store: WorldStore, x: Alliance): Alliance {
        val out = x.copy(name = AllianceRules.tidyName(x.name), tag = x.tag.trim().uppercase(), motto = motto(x.motto))
        (AllianceRules.nameError(out.name) ?: AllianceRules.tagError(out.tag))?.let { throw Refusal(it) }
        if (!fine(out.name) || !fine(out.tag) || !fine(out.motto)) throw Refusal("Please choose other words")
        for (o in store.meta.alliances.values) if (o.id != x.id) {
            if (o.name.equals(out.name, ignoreCase = true)) throw Refusal("There is an alliance with this name already")
            if (o.tag.equals(out.tag, ignoreCase = true)) throw Refusal("${o.name} has this short name already")
        }
        return out
    }

    private fun change(store: WorldStore, x: Alliance) {
        store.commit(emptyList(), newMeta = store.meta.copy(alliances = store.meta.alliances + (x.id to x)))
        all(store, x.id)
    }

    private fun officers(store: WorldStore, id: String) = members(store, id).filter { it.bond!!.rank >= AllianceRank.OFFICER }

    private fun all(store: WorldStore, id: String) = members(store, id).forEach { tell(store, it.owner) }

    private fun join(store: WorldStore, who: Account, x: Alliance, now: Long) {
        if (members(store, x.id).size >= store.meta.rules.allianceSize) throw Refusal("${x.name} is full")
        store.commit(who.copy(bond = Bond(x.id, sinceMs = now), asks = emptyList(), invites = emptyList()))
        news(store, x.id, "${who.name} has joined")
        all(store, x.id)
    }

    /** An alliance needs a player who leads it: the next in rank takes over, and without players it is over. */
    fun heal(store: WorldStore) {
        if (store.meta.alliances.isEmpty()) return
        val groups = store.all.filter { it.bond != null }.groupBy { it.bond!!.id }
        for (x in store.meta.alliances.values.toList()) {
            val people = groups[x.id].orEmpty().filter { it.ai == null }
            if (people.any { it.bond!!.rank == AllianceRank.LEADER }) continue
            val next = people.minWithOrNull(compareByDescending<Account> { it.bond!!.rank }.thenBy { it.bond!!.sinceMs })
            if (next == null) dissolve(store, x.id) else {
                store.commit(next.copy(bond = next.bond!!.copy(rank = AllianceRank.LEADER)))
                news(store, x.id, "${next.name} is now the leader")
                all(store, x.id)
            }
        }
    }

    fun dissolve(store: WorldStore, id: String): Alliance {
        val x = store.meta.alliances[id] ?: throw Refusal("This alliance is gone")
        val was = members(store, id)
        store.commit(was.map { it.copy(bond = null) }, newMeta = store.meta.copy(alliances = store.meta.alliances - id))
        dissolved(store, id)
        was.forEach { tell(store, it.owner) }
        return x
    }

    /** The keeper gives an alliance another name. */
    fun rename(store: WorldStore, id: String, name: String, tag: String, motto: String): Alliance {
        val x = store.meta.alliances[id] ?: throw Refusal("This alliance is gone")
        return named(store, x.copy(name = name, tag = tag, motto = motto)).also { change(store, it) }
    }
}
