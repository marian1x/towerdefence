package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.MatchRules
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.RealmFormat
import com.marian1x.agesofsiege.core.RealmStart
import com.marian1x.agesofsiege.core.TroopData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealmMatchTest {
    private class Match(format: RealmFormat, count: Int) {
        val inbox = List(count) { ArrayList<NetMsg>() }
        val game = RealmMatch(MatchRules.realmSetup(1, 42, format, List(count) { "Player $it" })) { slot, msg ->
            inbox[slot] += msg
        }
        init { for (slot in inbox.indices) game.attach(slot) }

        fun march(sequence: Long, target: Int) {
            val troops = List(20) { TroopData("knight", Content.unit("knight").hp) }
            // The slot in the payload cannot act on behalf of another player.
            game.message(0, NetMsg.Delivery(sequence, NetMsg.SendArmy(1, troops, targetPlayer = target)))
        }

        inline fun <reified T : NetMsg> actions(slot: Int) =
            inbox[slot].filterIsInstance<NetMsg.Delivery>().map { it.message }.filterIsInstance<T>()

        fun snapshot(slot: Int) = inbox[slot].filterIsInstance<NetMsg.Snapshot>().last()
    }

    @Test
    fun anOfflineCapitalIsResolvedWhileTheOtherPlayersContinue() {
        val match = Match(RealmFormat.FREE_FOR_ALL, 3)
        match.game.detach(1)
        match.march(1, 1)
        match.game.tick(500f)
        assertFalse(match.snapshot(0).players[1].connected)
        assertTrue(match.snapshot(0).worldTime > 0f)
        assertTrue(match.actions<NetMsg.Assault>(1).isEmpty())
        assertTrue(match.snapshot(0).expeditions.single().returning)
        match.game.tick(500f)
        assertEquals(Cost(60, 30, 30), match.actions<NetMsg.ArmyHome>(0).single().loot)
    }

    @Test
    fun anActiveSiegeIsResolvedOnDisconnectAndCancelledOnRejoin() {
        val match = Match(RealmFormat.FREE_FOR_ALL, 3)
        match.march(1, 1)
        match.game.tick(500f)
        val assault = match.actions<NetMsg.Assault>(1).single()
        val assaultDelivery = match.inbox[1].filterIsInstance<NetMsg.Delivery>().first()
        match.game.message(1, NetMsg.Ack(assaultDelivery.sequence))
        match.game.detach(1)
        match.game.tick(0.1f)
        assertTrue(match.snapshot(0).expeditions.single().returning)
        match.inbox[1].clear()
        match.game.attach(1)
        assertEquals(assaultDelivery.sequence, match.inbox[1].filterIsInstance<RealmStart>().single().deliveredThrough)
        assertTrue(match.actions<NetMsg.Assault>(1).isEmpty())
        assertEquals(assault.assaultId, match.actions<NetMsg.AssaultCancelled>(1).single().assaultId)
        match.game.message(1, NetMsg.Delivery(1, NetMsg.AssaultResult(assault.assaultId, assault.units, 0, assault.units, Cost(50))))
        match.game.tick(500f)
        assertEquals(Cost(60, 30, 30), match.actions<NetMsg.ArmyHome>(0).single().loot)
    }

    @Test
    fun teamsCanReinforceTheirAllyAndReplayDoesNotDuplicateOrders() {
        val match = Match(RealmFormat.TEAMS, 4)
        match.march(1, 2)
        match.march(1, 2)
        match.game.message(0, NetMsg.Delivery(2, NetMsg.Supplies(0, 1, Cost(50))))
        match.game.message(0, NetMsg.Delivery(3, NetMsg.Supplies(0, 2, Cost(50))))
        match.game.tick(500f)
        val allyDeliveries = match.actions<NetMsg.ArmyHome>(2)
        assertEquals(20, allyDeliveries.sumOf { it.troops.size })
        assertEquals(50, allyDeliveries.sumOf { it.loot.gold })
        assertTrue(match.actions<NetMsg.ArmyHome>(1).isEmpty())
        assertTrue(match.actions<NetMsg.Assault>(2).isEmpty())
        match.march(4, 3)
        match.game.tick(500f)
        assertEquals(1, match.actions<NetMsg.Assault>(3).size)
        match.game.leave(3)
        match.game.tick(500f)
        match.game.tick(500f)
        assertEquals(Cost(), match.actions<NetMsg.ArmyHome>(0).single().loot)
    }
}
