package com.marian1x.agesofsiege.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockstepTest {

    private fun freeTile(g: BaseGame, from: Int = 0): Pair<Int, Int> {
        var n = 0
        for (y in 1 until BaseGame.HEIGHT - 1) for (x in 2 until BaseGame.WIDTH - 2) {
            if (g.canPlace("archer", x, y) == null && n++ >= from) return x to y
        }
        error("no room")
    }

    /** A scripted co-op battle: both players build and cast, turn by turn. */
    private fun script(g: BaseGame): List<NetMsg.Turn> {
        val turns = ArrayList<NetMsg.Turn>()
        val (ax, ay) = freeTile(g, 3)
        val (bx, by) = freeTile(g, 40)
        for (t in 0 until 1200) {
            val cmds = when (t) {
                5 -> listOf(SlotCommand(0, Command.Place("archer", ax, ay)), SlotCommand(1, Command.Place("ballista", bx, by)))
                12 -> listOf(SlotCommand(1, Command.StartWave))
                80 -> listOf(SlotCommand(0, Command.CastAbility(Ability.VOLLEY, 10.5f, 6.5f)))
                200 -> listOf(SlotCommand(1, Command.Upgrade(3)))
                else -> emptyList()
            }
            turns += NetMsg.Turn(t, cmds)
        }
        return turns
    }

    @Test
    fun sameTurnsGiveTheSameBattle() {
        val setup = Lockstep.setup("2-5", 2)!!
        val a = BaseGame(77, setup)
        val b = BaseGame(77, setup)
        val turns = script(a)
        for (t in turns) {
            // Every turn travels as JSON, exactly as over the network.
            val wire = NetCodec.decode(NetCodec.encode(t)) as NetMsg.Turn
            Lockstep.apply(a, t)
            Lockstep.apply(b, wire)
            if (t.turn % Lockstep.HASH_EVERY == 0) assertEquals("desync at turn ${t.turn}", a.stateHash(), b.stateHash())
        }
        assertEquals(a.stateHash(), b.stateHash())
        assertTrue("the raiders should have done something", a.stats.kills + a.leaks > 0)
    }

    @Test
    fun hashNoticesADifference() {
        val setup = Lockstep.setup("1-1", 2)!!
        val a = BaseGame(5, setup)
        val b = BaseGame(5, setup)
        b.execute(Command.StartWave, 1)
        assertNotEquals(a.stateHash(), b.stateHash())
    }

    @Test
    fun everyPlayerHasTheirOwnGoldAndTowers() {
        val g = BaseGame(9, Lockstep.setup("1-1", 2)!!)
        val solo = BaseGame(9, BattleSetup(Levels.get("1-1")!!))
        assertEquals(2, g.purses.size)
        assertTrue(g.purse(0).gold < solo.res.gold)
        val (x, y) = freeTile(g)
        val before0 = g.purse(0).gold
        val before1 = g.purse(1).gold
        assertTrue(g.execute(Command.Place("archer", x, y), 1) is CommandResult.Ok)
        assertEquals(before0, g.purse(0).gold)
        assertEquals(before1 - 75f, g.purse(1).gold)
        val tower = assertNotNull(g.structureAt(x, y)).let { g.structureAt(x, y)!! }
        assertEquals(1, tower.owner)
        assertTrue(g.execute(Command.Sell(tower.id), 0) is CommandResult.Rejected)
        assertTrue(g.execute(Command.Sell(tower.id), 1) is CommandResult.Ok)
        // Abilities recharge per player.
        assertTrue(g.execute(Command.CastAbility(Ability.VOLLEY, 5f, 5f), 0) is CommandResult.Ok)
        assertTrue(g.execute(Command.CastAbility(Ability.VOLLEY, 5f, 5f), 1) is CommandResult.Ok)
        assertTrue(g.execute(Command.CastAbility(Ability.VOLLEY, 5f, 5f), 0) is CommandResult.Rejected)
        assertTrue(g.execute(Command.StartWave, 7) is CommandResult.Rejected)
    }

    @Test
    fun commandsSurviveJson() {
        val all = listOf(
            Command.Place("archer", 3, 4), Command.Upgrade(7), Command.Specialize(7, TowerSpecialization.RAPID),
            Command.Sell(2), Command.StartWave, Command.CastVolley(1f, 2f), Command.CastAbility(Ability.TAR, 3.5f, 4.25f),
            Command.SetPriority(9, TargetPriority.STRONG), Command.Recruit("knight"),
        )
        for (c in all) {
            val back = NetCodec.decode(NetCodec.encode(BattleCmd(c))) as BattleCmd
            assertEquals(c, back.cmd)
        }
        val state = PartyState(PartyInfo("AB3D", "1-1", listOf(PartyMember(0, "Ana", true)), 0, PartyPhase.LOBBY, 0))
        assertEquals(state, NetCodec.decode(NetCodec.encode(state)))
    }
}
