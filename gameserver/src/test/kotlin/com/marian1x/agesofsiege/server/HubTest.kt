package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.BattleCmd
import com.marian1x.agesofsiege.core.BattleHash
import com.marian1x.agesofsiege.core.BattleLog
import com.marian1x.agesofsiege.core.BattleReject
import com.marian1x.agesofsiege.core.BattleStart
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameInfo
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.Lockstep
import com.marian1x.agesofsiege.core.NetCodec
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.PartyCreate
import com.marian1x.agesofsiege.core.PartyJoin
import com.marian1x.agesofsiege.core.PartyLeave
import com.marian1x.agesofsiege.core.PartyLevel
import com.marian1x.agesofsiege.core.PartyPhase
import com.marian1x.agesofsiege.core.PartyStart
import com.marian1x.agesofsiege.core.PartyState
import com.marian1x.agesofsiege.core.RealmFormat
import com.marian1x.agesofsiege.core.RealmStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HubTest {
    /** A fake phone: records what it receives (through JSON, like the wire) and replays the battle it is told. */
    private class Phone(val name: String) : Client {
        val inbox = ArrayList<NetMsg>()
        var closed = false
        var game: BaseGame? = null
        var slot = -1

        override fun send(msg: NetMsg) {
            val m = NetCodec.decode(NetCodec.encode(msg))
            inbox += m
            when (m) {
                is BattleStart -> {
                    game = BaseGame(m.seed, Lockstep.setup(m.levelId, m.names.size)!!)
                    slot = m.yourSlot
                }
                is BattleLog -> {
                    val start = inbox.filterIsInstance<BattleStart>().last()
                    val g = BaseGame(start.seed, Lockstep.setup(start.levelId, start.names.size)!!)
                    val byTurn = m.turns.associateBy { it.turn }
                    for (t in 0..m.lastTurn) Lockstep.apply(g, byTurn[t] ?: NetMsg.Turn(t))
                    game = g
                }
                is NetMsg.Turn -> game?.let { Lockstep.apply(it, m) }
                else -> Unit
            }
        }

        override fun close(reason: String) {
            closed = true
        }

        inline fun <reified T : NetMsg> last(): T? = inbox.filterIsInstance<T>().lastOrNull()
    }

    private var clock = 0L
    private val hub = Hub(PlayerStore(null)) { clock }.also { it.log = {} }

    private fun connect(name: String, realm: Boolean = true): Phone {
        val p = Phone(name)
        hub.connected(p)
        hub.message(p, GameHello(name, "token-of-$name-0123456789", realmSupported = realm))
        return p
    }

    private fun turns(n: Int) = repeat(n) { clock += Lockstep.TURN_MS; hub.tick() }

    @Test
    fun twoPlayerRealmPausesAndResumesOnTheSameMatch() {
        val host = connect("Host")
        val guest = connect("Guest")
        hub.message(host, PartyCreate(realmFormat = RealmFormat.FREE_FOR_ALL))
        val code = host.last<PartyState>()!!.party!!.code
        val legacy = connect("Legacy", realm = false)
        hub.message(legacy, PartyJoin(code))
        assertTrue(legacy.last<GameInfo>()!!.error)
        hub.message(guest, PartyJoin(code))
        hub.message(host, PartyStart)
        val start = host.last<RealmStart>()!!
        assertEquals(1, guest.last<RealmStart>()!!.yourSlot)
        turns(10)
        hub.disconnected(guest)
        turns(10)
        val paused = host.last<NetMsg.Snapshot>()!!
        turns(20)
        assertEquals(paused.worldTime, host.last<NetMsg.Snapshot>()!!.worldTime, 0f)
        assertFalse(paused.players[1].connected)

        val rejoined = connect("Guest")
        assertEquals(start.setup, rejoined.last<RealmStart>()!!.setup)
        turns(10)
        assertTrue(host.last<NetMsg.Snapshot>()!!.worldTime > paused.worldTime)
        hub.message(rejoined, PartyLeave)
        assertNotNull(host.last<NetMsg.Bye>())
        assertEquals(PartyPhase.LOBBY, host.last<PartyState>()!!.party!!.phase)
    }

    @Test
    fun teamsRequireFourPlayersAndAssignOneAllyEach() {
        val players = (0..3).map { connect("Player $it") }
        val host = players.first()
        hub.message(host, PartyCreate(realmFormat = RealmFormat.TEAMS))
        val code = host.last<PartyState>()!!.party!!.code
        for (p in players.subList(1, 3)) hub.message(p, PartyJoin(code))
        hub.message(host, PartyStart)
        assertEquals(null, host.last<RealmStart>())
        assertTrue(host.last<GameInfo>()!!.error)
        hub.message(players.last(), PartyJoin(code))
        hub.message(players[1], PartyStart)
        assertEquals(null, host.last<RealmStart>())
        hub.message(host, PartyStart)
        for ((slot, p) in players.withIndex()) {
            val start = p.last<RealmStart>()!!
            assertEquals(slot, start.yourSlot)
            assertEquals(listOf((slot + 2) % 4), start.setup.players.filter { start.setup.allied(slot, it.slot) }.map { it.slot })
        }
    }

    @Test
    fun twoFriendsPlayTheSameBattle() {
        val ana = connect("Ana")
        val bob = connect("Bob")
        assertNotNull(ana.last<GameWelcome>())
        hub.message(ana, PartyCreate("1-1"))
        val code = ana.last<PartyState>()!!.party!!.code
        hub.message(bob, PartyJoin(code.lowercase()))
        assertEquals(2, ana.last<PartyState>()!!.party!!.members.size)
        hub.message(bob, PartyStart) // only the host can start
        assertEquals(null, bob.last<BattleStart>())
        hub.message(ana, PartyStart)
        assertEquals(0, ana.last<BattleStart>()!!.yourSlot)
        assertEquals(1, bob.last<BattleStart>()!!.yourSlot)

        turns(3)
        // Each builds on their own; a tower on the same tile is refused for the second player.
        val g = ana.game!!
        var tile: Pair<Int, Int>? = null
        loop@ for (y in 1 until 15) for (x in 2 until 24) if (g.canPlace("archer", x, y) == null) { tile = x to y; break@loop }
        val (x, y) = tile!!
        hub.message(ana, BattleCmd(Command.Place("archer", x, y)))
        hub.message(bob, BattleCmd(Command.Place("archer", x, y)))
        hub.message(bob, BattleCmd(Command.StartWave))
        turns(1)
        assertTrue(bob.last<BattleReject>() != null)
        assertEquals(0, ana.game!!.structureAt(x, y)!!.owner)
        turns(200)
        assertEquals(ana.game!!.stateHash(), bob.game!!.stateHash())
        assertTrue(ana.game!!.purse(0).gold != ana.game!!.purse(1).gold)
    }

    @Test
    fun twoPlayerBattlePausesAndARejoinCatchesUp() {
        val ana = connect("Ana")
        val bob = connect("Bob")
        hub.message(ana, PartyCreate("1-1"))
        hub.message(bob, PartyJoin(ana.last<PartyState>()!!.party!!.code))
        hub.message(ana, PartyStart)
        hub.message(ana, BattleCmd(Command.StartWave))
        turns(50)
        hub.disconnected(bob)
        val before = ana.inbox.count { it is NetMsg.Turn }
        turns(20)
        assertEquals("2-player battles wait for the missing friend", before, ana.inbox.count { it is NetMsg.Turn })
        // Bob comes back on a new connection and replays the log.
        val bob2 = connect("Bob")
        assertNotNull(bob2.last<BattleLog>())
        turns(30)
        assertEquals(ana.game!!.stateHash(), bob2.game!!.stateHash())
    }

    @Test
    fun threePlayersCarryOnWithoutTheThird() {
        val (a, b, c) = listOf(connect("A"), connect("B"), connect("C"))
        hub.message(a, PartyCreate("2-5"))
        val code = a.last<PartyState>()!!.party!!.code
        hub.message(b, PartyJoin(code))
        hub.message(c, PartyJoin(code))
        hub.message(a, PartyStart)
        turns(10)
        hub.disconnected(c)
        val before = a.inbox.count { it is NetMsg.Turn }
        turns(10)
        assertEquals(before + 10, a.inbox.count { it is NetMsg.Turn })
        assertTrue(a.last<GameInfo>()!!.text.contains("keep fighting"))
    }

    @Test
    fun replacingALobbyConnectionKeepsThePlayerInTheParty() {
        val ana = connect("Ana")
        val bob = connect("Bob")
        hub.message(ana, PartyCreate("1-1"))
        val code = ana.last<PartyState>()!!.party!!.code
        hub.message(bob, PartyJoin(code))

        val replacement = connect("Ana")
        assertTrue(ana.closed)
        hub.message(ana, PartyLeave)
        hub.disconnected(ana)

        val party = replacement.last<PartyState>()!!.party!!
        assertEquals(code, party.code)
        assertEquals(party.hostSlot, party.yourSlot)
        hub.message(replacement, PartyStart)
        assertEquals(listOf("Ana", "Bob"), bob.last<BattleStart>()!!.names)
    }

    @Test
    fun expiringABattleKeepsDepartedPlayersInTheirNewParties() {
        val ana = connect("Ana")
        val bob = connect("Bob")
        hub.message(ana, PartyCreate("1-1"))
        hub.message(bob, PartyJoin(ana.last<PartyState>()!!.party!!.code))
        hub.message(ana, PartyStart)
        hub.message(ana, PartyLeave)
        hub.message(ana, PartyCreate("1-1"))
        hub.disconnected(bob)

        turns(1)
        hub.housekeeping()
        clock += 16 * 60_000L
        hub.message(ana, NetMsg.Ping)
        hub.housekeeping()

        assertEquals(1, hub.partyCount)
        hub.message(ana, PartyLevel("2-5"))
        assertEquals("2-5", ana.last<PartyState>()!!.party!!.levelId)
    }

    @Test
    fun desyncedPhoneGetsTheLog() {
        val ana = connect("Ana")
        hub.message(ana, PartyCreate("1-1"))
        hub.message(ana, PartyStart)
        turns(Lockstep.HASH_EVERY + 1)
        hub.message(ana, BattleHash(Lockstep.HASH_EVERY, 12345L))
        assertNotNull(ana.last<BattleLog>())
    }

    @Test
    fun partiesHoldFourAndWrongVersionsAreTurnedAway() {
        val players = (1..5).map { connect("P$it") }
        hub.message(players[0], PartyCreate("1-1"))
        val code = players[0].last<PartyState>()!!.party!!.code
        for (p in players.drop(1)) hub.message(p, PartyJoin(code))
        assertEquals(4, players[0].last<PartyState>()!!.party!!.members.size)
        assertTrue(players[4].last<GameInfo>()!!.error)
        assertEquals(PartyPhase.LOBBY, players[0].last<PartyState>()!!.party!!.phase)

        val old = Phone("Old")
        hub.connected(old)
        hub.message(old, GameHello("Old", "token-of-old-0123456789", protocol = 1))
        assertTrue(old.closed)
        assertFalse(players[0].closed)
    }
}
