package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.AllianceDo
import com.marian1x.agesofsiege.core.AllianceRead
import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.core.Banned
import com.marian1x.agesofsiege.core.BattleCmd
import com.marian1x.agesofsiege.core.BattleEnd
import com.marian1x.agesofsiege.core.BattleHash
import com.marian1x.agesofsiege.core.BattleLog
import com.marian1x.agesofsiege.core.BattleReject
import com.marian1x.agesofsiege.core.BattleStart
import com.marian1x.agesofsiege.core.ChatBlock
import com.marian1x.agesofsiege.core.ChatRead
import com.marian1x.agesofsiege.core.ChatReport
import com.marian1x.agesofsiege.core.ChatSay
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityRead
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.CommandResult
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameInfo
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.Levels
import com.marian1x.agesofsiege.core.Lockstep
import com.marian1x.agesofsiege.core.MatchRules
import com.marian1x.agesofsiege.core.MapRead
import com.marian1x.agesofsiege.core.MarketRead
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.NoticeRead
import com.marian1x.agesofsiege.core.Notices
import com.marian1x.agesofsiege.core.Outcome
import com.marian1x.agesofsiege.core.PartyCreate
import com.marian1x.agesofsiege.core.PartyInfo
import com.marian1x.agesofsiege.core.PartyJoin
import com.marian1x.agesofsiege.core.PartyLeave
import com.marian1x.agesofsiege.core.PartyLevel
import com.marian1x.agesofsiege.core.PartyMember
import com.marian1x.agesofsiege.core.PartyPhase
import com.marian1x.agesofsiege.core.PartyStart
import com.marian1x.agesofsiege.core.PartyState
import com.marian1x.agesofsiege.core.PlayerResult
import com.marian1x.agesofsiege.core.RealmFormat
import com.marian1x.agesofsiege.core.SeasonRead
import com.marian1x.agesofsiege.core.SlotCommand
import com.marian1x.agesofsiege.core.TargetsRead
import com.marian1x.agesofsiege.core.SiegeLive
import com.marian1x.agesofsiege.core.WatchRead
import com.marian1x.agesofsiege.core.WorldsRead
import java.security.MessageDigest
import java.security.SecureRandom

/** A connected phone, as the hub sees it. */
interface Client {
    fun send(msg: NetMsg)
    fun close(reason: String)
}

/**
 * All game-server state. Not thread-safe: every call happens on one thread (the server's game loop).
 * [now] is injectable so tests can control time.
 */
class Hub(
    private val players: PlayerStore,
    private val world: WorldService? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    internal var metrics: Metrics? = null
    private val random = SecureRandom()

    private class Session(val client: Client) {
        var playerId: String? = null
        var name = ""
        var lastHeard = 0L
        var realmSupported = false
        /** Hash of the phone's private token: the key of this player's online city. */
        var owner: String? = null
        var since = 0L
        /** The world this player looked at last, "" = none in this session. */
        var worldId = ""
        /** The app understands letters from the server's keeper. */
        var letters = false
        /** The app has asked for the chat, so it understands new lines. */
        var talks = false
    }

    class Member(val playerId: String, var name: String, var slot: Int) {
        var session: Any? = null
        var left = false
        val connected get() = session != null
    }

    class Battle(val id: Long, val seed: Long, val game: BaseGame, val names: List<String>) {
        var turn = 0
        val pending = ArrayList<SlotCommand>()
        /** Turns that carried commands (empty ones are implied). */
        val log = ArrayList<NetMsg.Turn>()
        val hashes = LinkedHashMap<Int, Long>()
        var finished = false
    }

    inner class Party(val code: String, var levelId: String, val realmFormat: RealmFormat?) {
        val members = ArrayList<Member>()
        var phase = PartyPhase.LOBBY
        var battle: Battle? = null
        internal var realm: RealmMatch? = null
        var emptySince = 0L
        val host get() = members.firstOrNull { !it.left }

        fun info(slotOf: Member) = PartyInfo(
            code, levelId,
            members.filter { !it.left }.map { PartyMember(it.slot, it.name, it.connected) },
            host?.slot ?: 0, phase, slotOf.slot, realmFormat,
        )
    }

    private val sessions = HashMap<Client, Session>()
    private val parties = HashMap<String, Party>()
    private val partyOf = HashMap<String, Party>() // playerId -> party
    var log: (String) -> Unit = { println(it) }
    /** When the latest new players came, so that a flood of invented ones can't fill the disk. */
    private val newcomers = ArrayDeque<Long>()
    private var lastRealmId = 0L

    val partyCount get() = parties.size
    val clientCount get() = sessions.size

    // ------------------------------------------------------------ connections

    fun connected(client: Client) {
        sessions[client] = Session(client).also { it.lastHeard = now() }
    }

    fun disconnected(client: Client) {
        val s = sessions.remove(client) ?: return
        val id = s.playerId ?: return
        gone(s)
        val party = partyOf[id] ?: return
        val m = party.members.firstOrNull { it.session === s } ?: return
        m.session = null
        if (party.phase == PartyPhase.LOBBY) {
            leave(party, m) // in the lobby a dropped player simply leaves
        } else {
            broadcastState(party)
            party.realm?.detach(m.slot)
            if (party.realm != null) {
                broadcast(party, GameInfo("${m.name} disconnected."))
            } else if (paused(party)) {
                broadcast(party, GameInfo("${m.name} disconnected – the battle waits for them."))
            } else {
                broadcast(party, GameInfo("${m.name} disconnected. Their towers keep fighting."))
            }
        }
    }

    private fun gone(s: Session) {
        val played = now() - s.since
        s.owner?.let { world?.visiting?.remove(it) }
        s.owner?.let { players.left(it, played) }
        metrics?.left(played)
    }

    fun message(client: Client, msg: NetMsg) {
        val s = sessions[client] ?: return
        s.lastHeard = now()
        if (s.playerId == null) {
            if (msg is GameHello) hello(s, msg) else client.close("hello first")
            return
        }
        val id = s.playerId!!
        val party = partyOf[id]
        val me = party?.members?.firstOrNull { it.playerId == id }
        when (msg) {
            is NetMsg.Ping -> Unit
            is CityRead -> {
                visits(s, msg.worldId)
                world?.request(s.owner ?: return, s.name, msg.worldId, null, client::send)
            }
            is CityDo -> {
                visits(s, msg.worldId)
                world?.request(s.owner ?: return, s.name, msg.worldId, msg, client::send)
            }
            is TargetsRead -> world?.targets(s.owner ?: return, msg.worldId, client::send)
            is MapRead -> world?.map(s.owner ?: return, msg.worldId, msg.province, client::send)
            is SiegeLive -> world?.live(s.owner ?: return, msg)
            is WatchRead -> world?.watch(s.owner ?: return, msg, client::send)
            is AllianceRead -> world?.alliances(s.owner ?: return, msg.worldId, null, client::send)
            is AllianceDo -> world?.alliances(s.owner ?: return, msg.worldId, msg.order, client::send)
            is ChatRead -> {
                visits(s, msg.worldId)
                s.talks = true
                world?.chat(s.owner ?: return, msg.worldId, silenced(s), client::send)
            }
            is ChatSay -> world?.say(s.owner ?: return, msg, silenced(s), client::send)
            is ChatReport -> world?.report(s.owner ?: return, msg, client::send)
            is ChatBlock -> world?.block(s.owner ?: return, msg, silenced(s), client::send)
            is MarketRead -> world?.market(s.owner ?: return, msg.worldId, client::send)
            is SeasonRead -> world?.season(s.owner ?: return, msg.worldId, client::send)
            is WorldsRead -> world?.list(s.owner ?: return, client::send)
            is NoticeRead -> players.read(s.owner ?: return, msg.id)
            is PartyCreate -> {
                if (msg.realmFormat != null && !s.realmSupported) return client.send(GameInfo("Update the app to play Realm", true))
                if (msg.realmFormat == null && Levels.get(msg.levelId) == null) {
                    return client.send(GameInfo("Unknown battle", true))
                }
                if (party != null && me != null) leave(party, me)
                val p = Party(newCode(), msg.levelId, msg.realmFormat)
                parties[p.code] = p
                join(p, s)
                log("party ${p.code} created by ${s.name}")
            }
            is PartyJoin -> {
                val p = parties[msg.code.trim().uppercase()] ?: return client.send(GameInfo("No party with that code", true))
                if (p.realmFormat != null && !s.realmSupported) return client.send(GameInfo("Update the app to join this Realm party", true))
                if (p === party) return broadcastState(p)
                val returning = p.members.firstOrNull { it.playerId == id && !it.left }
                when {
                    returning != null -> attach(p, returning, s)
                    p.phase != PartyPhase.LOBBY -> client.send(GameInfo("That party is already fighting", true))
                    p.members.count { !it.left } >= Lockstep.MAX_PLAYERS -> client.send(GameInfo("That party is full (4 players)", true))
                    else -> {
                        if (party != null && me != null) leave(party, me)
                        join(p, s)
                    }
                }
            }
            is PartyLeave -> {
                if (party != null && me != null) leave(party, me)
                client.send(PartyState(null))
            }
            is PartyLevel -> if (party != null && me != null && party.host === me && party.phase == PartyPhase.LOBBY &&
                party.realmFormat == null && Levels.get(msg.levelId) != null) {
                party.levelId = msg.levelId
                broadcastState(party)
            }
            is PartyStart -> if (party != null && me != null && party.host === me && party.phase == PartyPhase.LOBBY) start(party)
            is NetMsg.Status, is NetMsg.Delivery, is NetMsg.Ack -> if (me != null) party?.realm?.message(me.slot, msg)
            is BattleCmd -> {
                val b = party?.battle
                if (b == null || me == null || b.finished) return
                if (b.pending.count { it.slot == me.slot } < 20) b.pending += SlotCommand(me.slot, msg.cmd)
            }
            is BattleHash -> {
                val b = party?.battle ?: return
                val mine = b.hashes[msg.turn] ?: return
                if (mine != msg.hash) {
                    log("desync in ${party.code} for ${s.name} at turn ${msg.turn}")
                    client.send(GameInfo("Resyncing the battle…"))
                    client.send(BattleLog(b.id, b.turn - 1, ArrayList(b.log)))
                }
            }
            else -> Unit
        }
    }

    private fun visits(s: Session, worldId: String) {
        s.worldId = worldId
        s.owner?.let { world?.visiting?.put(it, worldId) }
    }

    /** Why the player may not write, or null. */
    private fun silenced(s: Session): String? = s.owner?.let(players::muteOf)?.let { "You can't write ${until(it)}: ${it.reason}" }

    private fun until(ban: Ban) =
        if (ban.untilMs == 0L) "any more" else "for another ${((ban.untilMs - now()) / 3_600_000L).coerceAtLeast(0L).let { if (it >= 48) "${it / 24} days" else "${it + 1} hours" }}"

    private fun hello(s: Session, msg: GameHello) {
        if (msg.protocol != MatchRules.PROTOCOL) {
            s.client.send(GameInfo("Different game versions. Update the app.", true))
            s.client.close("protocol")
            return
        }
        if (msg.token.length !in 16..128) return s.client.close("token")
        val owner = hash(msg.token)
        val new = players.get(owner) == null
        if (new) {
            while (newcomers.isNotEmpty() && now() - newcomers.first() > 3_600_000) newcomers.removeFirst()
            if (newcomers.size >= 200) {
                s.client.send(GameInfo("Too many new players at once. Please try again in an hour.", true))
                return s.client.close("newcomers")
            }
            newcomers.addLast(now())
        }
        val record = players.arrived(owner, msg.name.trim().filter { it >= ' ' }.take(18).ifBlank { "Commander" }, msg.card)
        val name = record.shownName
        val id = record.id
        players.banOf(owner)?.let { return dismiss(s.client, it) }
        metrics?.arrived(owner, new)
        val party = partyOf[id]
        if (party?.realmFormat != null && !msg.realmSupported) {
            s.client.send(GameInfo("Update the app to rejoin your Realm party", true))
            s.client.close("realm version")
            return
        }
        s.realmSupported = msg.realmSupported
        // One connection per player: the newest wins.
        sessions.values.firstOrNull { it !== s && it.playerId == id }?.let {
            sessions.remove(it.client)
            gone(it)
            it.client.send(GameInfo("You connected from another device.", true))
            it.client.close("replaced")
        }
        s.playerId = id
        s.name = name
        s.owner = owner
        s.since = now()
        s.letters = msg.card != null
        s.client.send(GameWelcome(id, realmSupported = true, cityRules = if (world != null) CityRules.VERSION else 0))
        deliver(s)
        val m = party?.members?.firstOrNull { it.playerId == id && !it.left }
        if (party != null && m != null) {
            m.name = name
            attach(party, m, s)
        } else {
            s.client.send(PartyState(null))
            msg.partyCode?.let { message(s.client, PartyJoin(it)) }
        }
    }

    private fun dismiss(client: Client, ban: Ban) {
        val end = if (ban.untilMs == 0L) "for good" else "for another ${((ban.untilMs - now()) / 3_600_000L).coerceAtLeast(0L).let { if (it >= 48) "${it / 24} days" else "${it + 1} hours" }}"
        client.send(GameInfo("You can't play online $end: ${ban.reason}", true)) // apps that don't know Banned yet
        client.send(Banned(ban.reason, ban.untilMs, now()))
        client.close("banned")
    }

    private fun deliver(s: Session) {
        val letters = s.owner?.let(players::get)?.notices.orEmpty()
        if (letters.isEmpty()) return
        if (s.letters) s.client.send(Notices(letters)) else s.client.send(GameInfo(letters.last().text))
    }

    // ------------------------------------------------------------ the server's keeper

    class Online(val playerId: String, val name: String, val since: Long, val worldId: String, val party: String?)

    fun online(): List<Online> = sessions.values.mapNotNull { s -> s.playerId?.let { Online(it, s.name, s.since, s.worldId, partyOf[it]?.code) } }

    private fun sessionOf(owner: String) = sessions.values.firstOrNull { it.owner == owner }

    /** Shows a player something they didn't ask for; a city only if they are looking at that world. */
    fun push(owner: String, msg: NetMsg) {
        val s = sessionOf(owner) ?: return
        if (msg is CityView && msg.worldId != s.worldId) return
        s.client.send(msg)
    }

    /** Brings [msg] to everybody who has the chat of this world: to all of them, or only to [owners], but never to [except]. */
    fun spread(worldId: String, owners: Set<String>?, except: Set<String>, msg: NetMsg) {
        for (s in sessions.values) {
            val owner = s.owner ?: continue
            if (s.talks && s.worldId == worldId && owner !in except && (owners == null || owner in owners)) s.client.send(msg)
        }
    }

    /** Brings new letters to a player who is online; the others get them at the next visit. */
    fun deliver(owner: String) {
        sessionOf(owner)?.let(::deliver)
    }

    /** Ends the connection: with the reason if the player is banned, otherwise the app simply comes back. */
    fun kick(owner: String): Boolean {
        val s = sessionOf(owner) ?: return false
        val ban = players.banOf(owner)
        if (ban != null) dismiss(s.client, ban) else s.client.close("kicked")
        return true
    }

    /** The keeper gave a player a new name. */
    fun renamed(owner: String, name: String) {
        sessionOf(owner)?.name = name
    }

    private fun hash(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun newCode(): String {
        while (true) {
            val code = (1..4).map { Lockstep.CODE_ALPHABET[random.nextInt(Lockstep.CODE_ALPHABET.length)] }.joinToString("")
            if (code !in parties) return code
        }
    }

    // ------------------------------------------------------------ parties

    private fun join(p: Party, s: Session) {
        val id = s.playerId ?: return
        val m = Member(id, s.name, p.members.count { !it.left })
        m.session = s
        p.members += m
        partyOf[id] = p
        broadcastState(p)
    }

    /** A member comes back (new connection) to a lobby or a running battle. */
    private fun attach(p: Party, m: Member, s: Session) {
        m.session = s
        partyOf[m.playerId] = p
        broadcastState(p)
        p.realm?.attach(m.slot)
        val b = p.battle
        if (b != null && p.phase == PartyPhase.BATTLE) {
            s.client.send(BattleStart(b.id, b.seed, p.levelId, b.names, m.slot))
            s.client.send(BattleLog(b.id, b.turn - 1, ArrayList(b.log)))
            broadcast(p, GameInfo("${m.name} is back!"))
        }
    }

    private fun leave(p: Party, m: Member) {
        partyOf.remove(m.playerId)
        if (p.phase == PartyPhase.LOBBY) {
            p.members.remove(m)
            p.members.forEachIndexed { i, it -> it.slot = i } // keep slots 0..n-1 for the next battle
        } else {
            m.left = true
            m.session = null
            p.realm?.leave(m.slot)
            val format = p.realmFormat
            if (format != null && p.members.filterNot { it.left }.distinctBy { format.team(it.slot) }.size < 2) {
                broadcast(p, NetMsg.Bye("All your opponents left the match."))
                p.members.removeAll { it.left }
                p.members.forEachIndexed { i, member -> member.slot = i }
                p.realm = null
                p.phase = PartyPhase.LOBBY
            }
        }
        if (p.members.none { !it.left }) {
            parties.remove(p.code)
            log("party ${p.code} closed")
        } else {
            broadcastState(p)
        }
    }

    private fun broadcastState(p: Party) {
        for (m in p.members) if (!m.left) (m.session as? Session)?.client?.send(PartyState(p.info(m)))
    }

    private fun broadcast(p: Party, msg: NetMsg) {
        for (m in p.members) if (!m.left) (m.session as? Session)?.client?.send(msg)
    }

    private fun start(p: Party) {
        val active = p.members.filter { !it.left }
        if (active.any { !it.connected }) return broadcast(p, GameInfo("Wait until everyone is connected", true))
        val seed = random.nextLong() and 0xffffffL
        val names = active.sortedBy { it.slot }.map { it.name }
        val format = p.realmFormat
        if (format != null) {
            if (active.size !in format.minimum..format.maximum) {
                return broadcast(p, GameInfo("${format.label} needs ${format.minimum} players to start", true))
            }
            lastRealmId = maxOf(now(), lastRealmId + 1)
            val setup = MatchRules.realmSetup(lastRealmId, seed, format, names)
            val realm = RealmMatch(setup) { slot, msg ->
                val member = p.members.firstOrNull { !it.left && it.slot == slot }
                (member?.session as? Session)?.client?.send(msg)
            }
            p.realm = realm
            p.phase = PartyPhase.BATTLE
            broadcastState(p)
            for (m in active) realm.attach(m.slot)
            metrics?.coopBattle()
            log("party ${p.code} started Realm ${format.label} with ${active.size} players")
            return
        }
        val setup = Lockstep.setup(p.levelId, active.size) ?: return
        val b = Battle(now(), seed, BaseGame(seed, setup), names)
        p.battle = b
        p.phase = PartyPhase.BATTLE
        broadcastState(p)
        for (m in active) (m.session as? Session)?.client?.send(BattleStart(b.id, seed, p.levelId, names, m.slot))
        metrics?.coopBattle()
        log("party ${p.code} battle ${p.levelId} with ${names.joinToString()}")
    }

    /**
     * Two-player battles wait while someone is away; with 3–4 players the others carry on
     * (the absent player's towers keep fighting). A lone player's battle waits too.
     */
    fun paused(p: Party): Boolean {
        val active = p.members.filter { !it.left }
        val away = active.count { !it.connected }
        return away > 0 && (active.size <= 2 || away == active.size)
    }

    // ------------------------------------------------------------ clock

    /** Called every [Lockstep.TURN_MS]: plays one turn of every running battle. */
    fun tick() {
        for (p in parties.values.toList()) {
            p.realm?.tick(Lockstep.TURN_MS / 1000f)
            val b = p.battle ?: continue
            if (b.finished || p.phase != PartyPhase.BATTLE || paused(p)) continue
            val accepted = ArrayList<SlotCommand>()
            for (c in b.pending) {
                val r = b.game.execute(c.cmd, c.slot)
                if (r is CommandResult.Rejected) {
                    p.members.firstOrNull { it.slot == c.slot && !it.left }?.let { (it.session as? Session)?.client?.send(BattleReject(r.reason)) }
                } else accepted += c
            }
            b.pending.clear()
            repeat(Lockstep.TURN_TICKS) { b.game.step() }
            b.game.drainEvents()
            val turn = NetMsg.Turn(b.turn, accepted)
            if (accepted.isNotEmpty()) b.log += turn
            if (b.turn % Lockstep.HASH_EVERY == 0) {
                b.hashes[b.turn] = b.game.stateHash()
                while (b.hashes.size > 40) b.hashes.remove(b.hashes.keys.first())
            }
            broadcast(p, turn)
            b.turn++
            val o = b.game.outcome
            if (o != null) finish(p, b, o)
        }
    }

    private fun finish(p: Party, b: Battle, o: Outcome) {
        b.finished = true
        val g = b.game
        val results = b.names.mapIndexed { slot, name -> PlayerResult(slot, name, g.stats.killsByPlayer[slot], g.stats.goldByPlayer[slot]) }
        broadcast(p, BattleEnd(o == Outcome.WON, g.stars, g.wave, g.score(), results))
        log("party ${p.code} battle ${p.levelId} ${o.name.lowercase()} at wave ${g.wave}")
        // Back to the lobby for another round; players who left for good are dropped.
        p.phase = PartyPhase.LOBBY
        p.battle = null
        p.members.removeAll { it.left }
        p.members.forEachIndexed { i, it -> it.slot = i }
        broadcastState(p)
    }

    /** Called every couple of seconds: pings, silent connections, abandoned parties. */
    fun housekeeping() {
        val t = now()
        metrics?.online(sessions.values.count { it.playerId != null })
        for ((client, s) in sessions.toList()) {
            if (t - s.lastHeard > 20_000) client.close("timeout") else client.send(NetMsg.Ping)
        }
        for (p in parties.values.toList()) {
            val anyone = p.members.any { !it.left && it.connected }
            if (anyone) p.emptySince = 0L
            else if (p.emptySince == 0L) p.emptySince = t
            else if (t - p.emptySince > 15 * 60_000) {
                for (m in p.members) partyOf.remove(m.playerId, p)
                parties.remove(p.code)
                log("party ${p.code} expired")
            }
        }
    }
}
