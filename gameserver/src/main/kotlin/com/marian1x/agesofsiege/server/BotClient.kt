package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.BattleCmd
import com.marian1x.agesofsiege.core.BattleEnd
import com.marian1x.agesofsiege.core.BattleHash
import com.marian1x.agesofsiege.core.BattleLog
import com.marian1x.agesofsiege.core.BattleStart
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameInfo
import com.marian1x.agesofsiege.core.Lockstep
import com.marian1x.agesofsiege.core.NetCodec
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.PartyState
import com.marian1x.agesofsiege.core.RealmStart
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Socket

/**
 * A test player for Party Co-op and Realm matches, run on the Pi next to the server:
 *   java -cp '/opt/ages-of-siege-game/lib/STAR' com.marian1x.agesofsiege.server.BotClientKt <party code> [port] [name]
 *   (STAR = an asterisk: the classpath is every jar in lib)
 * It joins the party, plays the battle in lockstep exactly like a phone (sending state hashes, so the
 * server checks the bot's JVM against the phone's Android runtime) and builds a few archers.
 */
fun main(args: Array<String>) {
    val code = args.getOrNull(0) ?: error("party code?")
    val port = args.getOrNull(1)?.toIntOrNull() ?: 47823
    val name = args.getOrNull(2) ?: "Bot"
    val socket = Socket("127.0.0.1", port)
    val out = PrintWriter(socket.getOutputStream(), true)
    val input = BufferedReader(InputStreamReader(socket.getInputStream()))
    fun send(m: NetMsg) = out.println(NetCodec.encode(m))
    send(GameHello(name, "bot-token-0123456789abcdef:$name", partyCode = code, realmSupported = true))
    var realmMembers: List<Boolean>? = null
    var game: BaseGame? = null
    var start: BattleStart? = null
    var built = 0
    var lastPing = System.currentTimeMillis()
    while (true) {
        val line = input.readLine() ?: break
        val msg = runCatching { NetCodec.decode(line) }.getOrNull() ?: continue
        if (System.currentTimeMillis() - lastPing > 2000) { send(NetMsg.Ping); lastPing = System.currentTimeMillis() }
        when (msg) {
            is PartyState -> println("party: ${msg.party?.members?.joinToString { it.name }} phase ${msg.party?.phase}")
            is GameInfo -> println("info: ${msg.text}")
            is RealmStart -> println("realm ${msg.setup.realmFormat?.label} as slot ${msg.yourSlot} with ${msg.setup.players.map { it.name }}")
            is NetMsg.Snapshot -> {
                val connected = msg.players.map { it.connected }
                if (realmMembers != connected) {
                    realmMembers = connected
                    println("realm time ${msg.worldTime}, connected slots: $connected")
                }
            }
            is NetMsg.Delivery -> send(NetMsg.Ack(msg.sequence))
            is NetMsg.Bye -> {
                println("realm ended: ${msg.reason}")
                break
            }
            is BattleStart -> {
                start = msg
                game = BaseGame(msg.seed, Lockstep.setup(msg.levelId, msg.names.size)!!)
                println("battle ${msg.levelId} as slot ${msg.yourSlot} with ${msg.names}")
            }
            is BattleLog -> {
                val s = start ?: continue
                val g = BaseGame(s.seed, Lockstep.setup(s.levelId, s.names.size)!!)
                val byTurn = msg.turns.associateBy { it.turn }
                for (t in 0..msg.lastTurn) Lockstep.apply(g, byTurn[t] ?: NetMsg.Turn(t))
                game = g
                println("replayed ${msg.lastTurn + 1} turns")
            }
            is NetMsg.Turn -> {
                val g = game ?: continue
                Lockstep.apply(g, msg)
                g.drainEvents()
                if (msg.turn % Lockstep.HASH_EVERY == 0) send(BattleHash(msg.turn, g.stateHash()))
                // Build an archer every 10 s while gold lasts.
                if (msg.turn % 100 == 50 && built < 6) {
                    val slot = start?.yourSlot ?: 0
                    loop@ for (y in 1 until 15) for (x in 4 until 22) {
                        if ((x + y + built) % 5 == 0 && g.canPlace("archer", x, y, slot) == null) {
                            send(BattleCmd(Command.Place("archer", x, y)))
                            built++
                            break@loop
                        }
                    }
                }
                if (msg.turn % 300 == 0) println("turn ${msg.turn} wave ${g.wave} keep ${g.keepHp} hash ${g.stateHash()}")
            }
            is BattleEnd -> {
                println("battle end: won=${msg.won} stars=${msg.stars} wave=${msg.wave} ${msg.players}")
                break
            }
            else -> Unit
        }
    }
    socket.close()
}
