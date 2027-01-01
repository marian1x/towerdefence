package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.SavedStructure
import com.marian1x.agesofsiege.core.SiegeAction
import com.marian1x.agesofsiege.core.SiegeBattle
import com.marian1x.agesofsiege.core.SiegeLive
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.TroopData
import com.marian1x.agesofsiege.core.WatchRead
import com.marian1x.agesofsiege.core.WatchedSiege
import com.marian1x.agesofsiege.core.WorldRules
import com.marian1x.agesofsiege.core.WorldTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SiegeServerTest {
    @get:Rule val folder = TemporaryFolder()
    private var clock = 20_000 * WorldTime.DAY_MS
    private lateinit var worlds: WorldService
    private val pushed = ArrayList<Pair<String, NetMsg>>()
    private var requests = 0

    @Before
    fun open() {
        worlds = WorldService(folder.root.toPath()) { clock }
        worlds.push = { owner, msg -> pushed += owner to msg }
    }

    private fun CityState.grown(towers: Int, soldiers: Int): CityState {
        val game = CityRules.plan(copy(gold = 900 * CityRules.HOUR_MS))
        val spots = (13..19).flatMap { x -> (4..11).map { x to it } }.filter { (x, y) -> (x + y) % 2 == 0 && game.canPlace("archer", x, y) == null }.take(towers)
        return copy(structures = spots.map { (x, y) -> SavedStructure("archer", x, y, 1, 0, 0) }, troops = List(soldiers) { TroopData("swordsman", 90f) }, shieldMs = 0)
    }

    private fun ruler(name: String, towers: Int = 4, soldiers: Int = 10) {
        worlds.answer(name, name, null, "1")
        worlds.edit("1", name, calm = true) { it.copy(city = it.city.grown(towers, soldiers)) }
    }

    private fun send(name: String, order: CityOrder): CityView = worlds.answer(name, name, CityDo("request-${requests++}", order, "1"))
    private fun city(name: String) = worlds.answer(name, name, null, "1").city!!
    private fun target(from: String, name: String) = worlds.targets(from, "1").targets.first { it.name == name }

    /** The army marches and is led against the walls as soon as it is there. */
    private fun besiege(name: String, id: String, ref: String, revenge: Boolean = false): CityView {
        val left = send(name, CityOrder.March("march-$id", ref, revenge))
        if (left.error != null) return left
        clock = left.city!!.march!!.arriveMs
        return send(name, CityOrder.OpenSiege(id, ref, revenge))
    }

    /** Everybody marches at once; returns the battle as the phone saw it. */
    private fun fight(name: String, id: String): Pair<SiegeBattle, CityView> {
        val siege = city(name).siege!!
        val battle = SiegeBattle(siege.fort, siege.army)
        for (k in battle.kinds) while (battle.left(k) > 0) battle.act(SiegeAction.March(k, 0))
        assertNull(send(name, CityOrder.BeginSiege(id)).error)
        while (!battle.over) battle.step()
        clock += 4 * 60_000
        return battle to send(name, CityOrder.EndSiege(id, battle.moves, battle.game.tick))
    }

    @Test
    fun aSiegeIsDecidedOnTheServer() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", towers = 3)
        ruler("bob", towers = 3, soldiers = 0)
        ruler("eve")
        val ref = target("ann", "bob").ref
        assertTrue("nobody learns who is behind a city", "bob" !in ref)
        assertEquals("you can't attack yourself", setOf("bob", "eve"), worlds.targets("ann", "1").targets.mapTo(HashSet()) { it.name })

        assertNotNull(besiege("ann", "siege-0001", "nobody").error)
        assertNotNull("the army has to walk there", send("ann", CityOrder.OpenSiege("siege-0001", ref)).error)
        pushed.clear()
        val view = besiege("ann", "siege-0001", ref)
        assertEquals("Bob sees them come", "ann", (pushed.first { it.first == "bob" }.second as CityView).incoming.single().name)
        assertNull(view.error)
        assertEquals("the store of the other city stays a secret", 0, view.city!!.siege!!.fort.resources.gold)
        assertNotNull("one siege at a time", besiege("ann", "siege-0002", target("ann", "eve").ref).error)
        assertTrue("nobody else may attack Bob now", worlds.targets("eve", "1").targets.none { it.name == "bob" })
        assertEquals("ann", worlds.map("eve", "1", -1).cities.first { it.ref == ref }.besieger)

        val before = city("bob")
        pushed.clear()
        val (battle, end) = fight("ann", "siege-0001")
        assertNull(end.error)
        val entry = end.city!!.log.single()
        assertEquals(battle.damage, entry.damage)
        assertTrue("damage ${entry.damage}", entry.won)
        val after = city("bob")
        assertEquals(CityRules.at(before, clock).resources.gold - entry.loot.gold, after.resources.gold)
        assertEquals("Bob is told at once", "bob", pushed.last { it.second is CityView }.first)
        assertTrue(worlds.targets("eve", "1").shielded >= 1)

        // The same request again, a siege that is over, and another try right away: nothing more to win.
        assertNotNull(send("ann", CityOrder.EndSiege("siege-0001", battle.moves, battle.game.tick)).error)
        assertNotNull(send("ann", CityOrder.March("march-0004", ref)).error)
        assertTrue("on the way home", city("ann").march!!.returning && city("ann").troops.isEmpty())
        clock += 10 * 60_000
        assertNull(city("ann").march)
        assertEquals(10 - entry.soldiersLost, city("ann").troops.size)
        assertNotNull("under a shield", send("ann", CityOrder.March("march-0005", ref)).error)
        assertEquals(entry, city("ann").log.single())

        // Everything is still there after a restart, and Bob strikes back although Ann is much stronger by now.
        worlds = WorldService(folder.root.toPath()) { clock }
        assertEquals(entry, city("ann").log.single())
        val told = city("bob").log.single()
        assertTrue(told.revenge)
        assertNull(besiege("bob", "siege-0005", told.ref, revenge = true).error)
    }

    @Test
    fun inventedMovesWinNothing() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", soldiers = 0)
        ruler("bob", towers = 8)
        besiege("ann", "siege-0001", target("ann", "bob").ref)
        send("ann", CityOrder.BeginSiege("siege-0001"))
        // Soldiers Ann doesn't have, sent within a moment.
        val moves = List(150) { com.marian1x.agesofsiege.core.SiegeMove(0, SiegeAction.March("knight", it % 3)) }
        val end = send("ann", CityOrder.EndSiege("siege-0001", moves, 7200)).city!!
        assertNull(end.siege)
        assertTrue(end.log.single().let { !it.won && it.loot.total == 0 })
        assertTrue(city("bob").log.isEmpty())
    }

    @Test
    fun aiRulersLiveMakeRoomAndRespectShields() {
        worlds.create("Aurora", clock - 10 * WorldTime.DAY_MS, "", 100, WorldRules(), AiRules(count = 3, level = AiLevel.EASY, headStartDays = 2))
        repeat(4) { worlds.live(60_000) }
        fun ais() = worlds.ranking("1").filter { it.ai != null }
        assertEquals(3, ais().size)
        assertEquals("different names", 3, ais().map { it.name }.toSet().size)
        assertTrue("two days of work", ais().all { it.ai!!.nextMs > clock && it.city.structures.size >= 5 && it.city.wave > 1 })
        assertEquals(3, worlds.list("ann").worlds.single().ai)

        // A real player takes the place of the weakest AI, and is safe behind a shield for a week.
        worlds.answer("ann", "Ann", null, "1")
        worlds.live(60_000)
        assertEquals(2, ais().size)
        assertTrue(worlds.targets("ann", "1").targets.all { it.ai })
        repeat(12) { clock += 7 * CityRules.HOUR_MS; worlds.live(60_000) }
        assertTrue(city("ann").log.isEmpty())
        assertTrue("they go on by themselves", ais().all { it.city.wave > 5 })
        assertTrue("only real players are counted as players", worlds.briefs().keys == setOf("ann"))

        // The keeper sends them away.
        worlds.configure("1") { it.copy(ai = it.ai.copy(count = 0)) }
        repeat(3) { worlds.live(1000) }
        assertEquals(0, ais().size)
    }

    @Test
    fun aiRulersAttackAndAreAttacked() {
        worlds.create("Aurora", clock - 10 * WorldTime.DAY_MS, "", 100, WorldRules(), AiRules(count = 6, level = AiLevel.NORMAL, headStartDays = 4, makeRoom = false))
        repeat(7) { worlds.live(120_000) }
        repeat(30) { clock += 2 * CityRules.HOUR_MS; worlds.live(120_000) }
        val all = worlds.ranking("1")
        assertTrue("somebody attacked somebody", all.any { a -> a.city.log.any { it.attack } })
        assertTrue(all.all { it.city.siege == null })
        assertEquals("every attack is remembered on both sides", all.sumOf { a -> a.city.log.count { it.attack && !com.marian1x.agesofsiege.core.Wilds.isWild(it.ref) } }, all.sumOf { a -> a.city.log.count { !it.attack } })

        val camps = all.flatMap { a -> a.city.log.filter { it.attack && com.marian1x.agesofsiege.core.Wilds.isWild(it.ref) } }
        println("AI rulers at camps: ${camps.count { it.won }} of ${camps.size} won, Keeps ${all.map { it.city.keepLevel }}, soldiers lost ${camps.sumOf { it.soldiersLost }}, damage ${camps.map { it.damage }}")
        // A camp of one's own level is a fair fight for an army at home, one two levels higher is not.
        val fallen = (-2..4).associateWith { d ->
            val tries = all.filter { it.city.troops.size >= 5 && it.city.keepLevel + d >= 1 }.flatMap { a ->
                (0 until 4).map { AiRuler(java.util.Random(it.toLong())).attack(com.marian1x.agesofsiege.core.Wilds.fort(com.marian1x.agesofsiege.core.PoiKind.CAMP, a.city.keepLevel + d, it * 77L), com.marian1x.agesofsiege.core.SiegeRules.army(a.city), AiLevel.NORMAL) }
            }
            if (tries.isEmpty()) return@associateWith null
            println("camp at Keep ${if (d < 0) "" else "+"}$d: ${tries.count { it.won }} of ${tries.size} fall, soldiers lost ${tries.sumOf { it.army.troops.size - it.survivors().size }} of ${tries.sumOf { it.army.troops.size }}")
            tries.count { it.won } * 100 / tries.size
        }
        fallen[0]?.let { assertTrue("camps of one's own level can be taken: $fallen", it >= 70) }
        fallen[4]?.let { assertTrue("camps far above it can't: $fallen", it <= 30) }
        ruler("ann", towers = 12, soldiers = 20)
        val t = worlds.targets("ann", "1").targets.firstOrNull()
        if (t != null) {
            assertNull(besiege("ann", "siege-0001", t.ref).error)
            assertNull(fight("ann", "siege-0001").second.error)
            assertTrue(city("ann").log.first().ai)
        }
        assertEquals("the season belongs to real players", "ann", worlds.finalePreview("1").heroes.single().name)
    }

    @Test
    fun everybodySeesTheArmiesOnTheMap() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", towers = 3)
        ruler("bob", towers = 3, soldiers = 0)
        ruler("eve")
        val before = worlds.map("eve", "1", -1)
        assertEquals(3, before.cities.size)
        assertEquals("one city per place", 3, before.cities.map { it.plot }.toSet().size)
        assertEquals("eve", before.cities.single { it.me }.name)
        assertTrue("camps and ruins ${before.wilds.size}", before.wilds.size >= 5)
        val ref = target("ann", "bob").ref
        val march = send("ann", CityOrder.March("march-0001", ref)).city!!.march!!
        assertEquals(10, march.troops.size)
        val middle = (march.leftMs + march.arriveMs) / 2
        clock = middle
        val seen = worlds.map("eve", "1", -1).marches.single()
        assertEquals("ann" to "bob", seen.name to seen.goal)
        assertTrue(!seen.hostile && !seen.me)
        assertEquals(0.5f, seen.place(clock)!!, 0.05f)
        assertTrue(worlds.map("bob", "1", 0).marches.single().hostile)
        assertNull("she calls them back", send("ann", CityOrder.Recall("march-0001")).error)
        clock += 1000
        assertTrue(worlds.map("bob", "1", 0).marches.single().let { !it.hostile && it.returning && it.place(clock)!! in 0.3f..0.5f })
        assertTrue(worlds.answer("bob", "bob", null, "1").incoming.isEmpty())
        clock = middle + (march.arriveMs - march.leftMs)
        assertEquals(10, city("ann").troops.size)
        assertTrue(worlds.map("eve", "1", -1).marches.isEmpty())

        // An army without orders goes home by itself, also while the server is off.
        send("ann", CityOrder.March("march-0002", ref))
        clock += 3 * CityRules.HOUR_MS
        worlds = WorldService(folder.root.toPath()) { clock }
        assertEquals(10, city("ann").troops.size)
        assertEquals("the map is the same after a restart", before.cities.map { it.ref to it.plot }.toSet(), worlds.map("eve", "1", -1).cities.map { it.ref to it.plot }.toSet())
    }

    /** Catches up with what the server has told so far. */
    private fun follow(w: WatchedSiege) {
        while (w.step()) w.battle.game.events.clear()
    }

    @Test
    fun aSiegeIsWatchedWhileItIsFought() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann")
        ruler("bob", towers = 5)
        ruler("eve")
        val ref = target("ann", "bob").ref
        assertNotNull("nothing to see yet", worlds.watch("eve", WatchRead("1", ref)).error)
        besiege("ann", "siege-0001", ref)
        val siege = city("ann").siege!!
        val first = worlds.watch("eve", WatchRead("1", ref))
        assertEquals("ann" to "bob", first.attacker to first.name)
        val seen = WatchedSiege(first, first.fort!!, first.army!!)
        follow(seen)
        assertEquals("nobody has marched", 0, seen.battle.game.tick)
        assertNull(city("bob").let { worlds.answer("bob", "bob", null, "1").assault })

        val real = SiegeBattle(siege.fort, siege.army)
        for (k in real.kinds) while (real.left(k) > 2) real.act(SiegeAction.March(k, 0))
        pushed.clear()
        send("ann", CityOrder.BeginSiege("siege-0001"))
        assertEquals("Bob is told at once", "ann", (pushed.first { it.first == "bob" }.second as CityView).assault)
        var sent = 0
        fun tell(from: Int) {
            worlds.told("ann", SiegeLive("1", "siege-0001", from, real.moves.drop(from), real.game.tick))
            sent = real.moves.size
        }
        fun look(w: WatchedSiege, who: String) = worlds.watch(who, WatchRead("1", w.ref, w.siegeId, w.have)).also(w::take)
        repeat(200) { real.step() }
        tell(0)
        look(seen, "eve")
        follow(seen)
        assertEquals(200, seen.battle.game.tick)
        assertEquals(real.game.keepHp, seen.battle.game.keepHp)
        assertEquals(real.game.enemies.map { it.x to it.hp }, seen.battle.game.enemies.map { it.x to it.hp })
        // The rest goes through another gate; Bob comes late and sees the same, although a message is repeated.
        for (k in real.kinds) while (real.left(k) > 0) real.act(SiegeAction.March(k, 1))
        repeat(150) { real.step() }
        tell(sent)
        tell(0)
        val late = worlds.watch("bob", WatchRead("1", "")).let { WatchedSiege(it, it.fort!!, it.army!!) }
        follow(late)
        assertEquals(2, look(seen, "eve").watchers)
        follow(seen)
        assertEquals(350, late.battle.game.tick)
        assertEquals(real.game.enemies.map { it.x to it.hp }, late.battle.game.enemies.map { it.x to it.hp })
        assertEquals(late.battle.damage, seen.battle.damage)
        while (!real.over) real.step()
        clock += 4 * 60_000
        val end = send("ann", CityOrder.EndSiege("siege-0001", real.moves, real.game.tick))
        assertTrue(look(seen, "eve").over)
        follow(seen)
        assertTrue(seen.done)
        assertEquals(end.city!!.log.first().damage, seen.battle.damage)
        assertNotNull("and nobody finds it any more", worlds.watch("eve", WatchRead("1", ref)).error)
        worlds.configure("1") { it.copy(rules = it.rules.copy(watching = false)) }
        assertNotNull("the keeper can forbid it", worlds.watch("eve", WatchRead("1", ref)).error)
    }

    @Test
    fun anAiFightsAtTheRealPace() {
        worlds.create("Aurora", clock - 10 * WorldTime.DAY_MS, "", 100, WorldRules(), AiRules(count = 6, level = AiLevel.HARD, headStartDays = 4, makeRoom = false))
        repeat(7) { worlds.live(120_000) }
        worlds.answer("ann", "ann", null, "1")
        var attacker: Account? = null
        for (i in 0 until 400) {
            clock = maxOf(clock, worlds.ranking("1").mapNotNull { it.ai?.nextMs }.min())
            worlds.live(1)
            attacker = worlds.ranking("1").firstOrNull { it.city.siege != null } ?: continue
            break
        }
        val siege = attacker!!.city.siege!!
        val first = worlds.watch("ann", WatchRead("1", siege.ref))
        assertEquals(attacker.name, first.attacker)
        assertEquals("nobody sees what comes", 0, first.tick)
        val w = WatchedSiege(first, first.fort!!, first.army!!)
        clock += 50_000
        w.take(worlds.watch("ann", WatchRead("1", siege.ref, w.siegeId, w.have)))
        follow(w)
        assertEquals(300, w.battle.game.tick)
        assertTrue("still open", worlds.ranking("1").first { it.owner == attacker.owner }.city.siege != null)
        clock += 4 * 60_000
        worlds.live(120_000)
        val after = worlds.ranking("1").first { it.owner == attacker.owner }.city
        assertNull(after.siege)
        assertTrue("the army is on its way home", after.march == null || after.march!!.returning)
        w.take(worlds.watch("ann", WatchRead("1", siege.ref, w.siegeId, w.have)))
        follow(w)
        assertTrue(w.done)
        assertEquals(after.log.first { it.id == siege.id }.damage, w.battle.damage)
    }

    @Test
    fun aCampFallsAndFillsAgain() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        ruler("ann", towers = 5, soldiers = 20)
        val camp = worlds.map("ann", "1", -1).wilds.minBy { it.level }
        assertNull(besiege("ann", "siege-0001", camp.ref).error)
        val (battle, end) = fight("ann", "siege-0001")
        assertTrue("damage ${battle.damage} at level ${camp.level}", battle.won)
        val entry = end.city!!.log.single()
        assertTrue(entry.coins == camp.coins && entry.loot.gold in 1..camp.loot.gold)
        assertEquals(1, end.city!!.deeds.camps)
        assertTrue(worlds.map("ann", "1", -1).wilds.first { it.ref == camp.ref }.backMs > clock)
        clock += 10 * 60_000
        assertNotNull("nobody is there", send("ann", CityOrder.March("march-0009", camp.ref)).error)
        clock += 13 * CityRules.HOUR_MS
        assertEquals(0L, worlds.map("ann", "1", -1).wilds.first { it.ref == camp.ref }.backMs)
        assertNull(send("ann", CityOrder.March("march-0010", camp.ref)).error)
    }

    @Test
    fun aNeighbourProvinceIsReachedThroughTheGates() {
        worlds.create("Aurora", 0, "", 100, WorldRules())
        for (i in 1..20) ruler("ruler$i", towers = 3)
        assertEquals(2, worlds.map("ruler1", "1", -1).provinces)
        val far = worlds.map("ruler1", "1", 1).cities.first()
        val m = send("ruler1", CityOrder.March("march-0001", far.ref)).city!!.march!!
        clock = m.leftMs + 1000
        assertEquals(1, worlds.map("ruler2", "1", 0).marches.count { it.place(clock) != null })
        assertEquals(0, worlds.map("ruler2", "1", 1).marches.count { it.place(clock) != null })
        clock = m.arriveMs + 1000
        assertEquals(0, worlds.map("ruler2", "1", 0).marches.count { it.place(clock) != null })
        assertEquals(1f, worlds.map("ruler2", "1", 1).marches.single().place(clock)!!, 0f)
    }
}
