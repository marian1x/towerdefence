package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Burning
import com.marian1x.agesofsiege.core.CityState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** Counts what happens on the server, one line per day, for the admin page. Safe to call from any thread. */
internal class Metrics(private val file: File?, private val now: () -> Long = System::currentTimeMillis) {
    @Serializable
    data class Day(
        val players: Int = 0,
        val newPlayers: Int = 0,
        val sessions: Int = 0,
        val playMs: Long = 0,
        val raids: Int = 0,
        val raidsWon: Int = 0,
        val coopBattles: Int = 0,
        val peak: Int = 0,
        /** Sieges between rulers, and how many the attacker won. */
        val sieges: Int = 0,
        val siegesWon: Int = 0,
        /** Attacks of players on camps and ruins, and how many of them fell. */
        val camps: Int = 0,
        val campsWon: Int = 0,
        /** Blows of players against the great beasts, and how many of those fell. */
        val blows: Int = 0,
        val beasts: Int = 0,
        /** How often somebody began to watch a siege. */
        val watched: Int = 0,
        /** Lines written in the chat, and how often something was reported. */
        val messages: Int = 0,
        val reports: Int = 0,
        /** Old waves fought again, jewels and artifacts that dropped for players, and tries with jewels. */
        val hunts: Int = 0,
        val finds: Int = 0,
        val forged: Int = 0,
        val broken: Int = 0,
        /** Jewels that players burned, by what for, those that were fused out of three, and battles in which charges were spent on help. */
        val blessed: Int = 0,
        val charged: Int = 0,
        val fused: Int = 0,
        val fueled: Int = 0,
        val lured: Int = 0,
        val charms: Int = 0,
        /** Deals on the market with a player in them, the coins that were paid, and what the market kept. */
        val trades: Int = 0,
        val tradeCoins: Long = 0,
        val tradeFees: Long = 0,
    )

    @Serializable
    private data class Data(
        /** By day since 1970 in the server's time zone. */
        val days: Map<Long, Day> = emptyMap(),
        /** Most players online at once, by hour since 1970. */
        val hours: Map<Long, Int> = emptyMap(),
        val today: Long = 0,
        /** Who has been here today, so nobody counts twice. */
        val seen: Set<String> = emptySet(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private var data = file?.takeIf { it.exists() }?.let { runCatching { json.decodeFromString(Data.serializer(), it.readText()) }.getOrNull() } ?: Data()
    private var dirty = false

    fun dayOf(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    private fun count(change: (Day) -> Day) {
        val d = dayOf(now())
        if (data.today != d) data = data.copy(today = d, seen = emptySet(), days = data.days.filterKeys { it > d - 400 }, hours = data.hours.filterKeys { it > now() / 3_600_000 - 24 * 15 })
        data = data.copy(days = data.days + (d to change(data.days[d] ?: Day())))
        dirty = true
    }

    @Synchronized
    fun arrived(owner: String, new: Boolean) {
        count { it.copy(sessions = it.sessions + 1, newPlayers = it.newPlayers + if (new) 1 else 0) }
        if (owner !in data.seen) {
            data = data.copy(seen = data.seen + owner)
            count { it.copy(players = it.players + 1) }
        }
    }

    @Synchronized
    fun left(playedMs: Long) = count { it.copy(playMs = it.playMs + playedMs) }

    @Synchronized
    fun raid(won: Boolean) = count { it.copy(raids = it.raids + 1, raidsWon = it.raidsWon + if (won) 1 else 0) }

    @Synchronized
    fun siege(won: Boolean) = count { it.copy(sieges = it.sieges + 1, siegesWon = it.siegesWon + if (won) 1 else 0) }

    @Synchronized
    fun camp(won: Boolean) = count { it.copy(camps = it.camps + 1, campsWon = it.campsWon + if (won) 1 else 0) }

    @Synchronized
    fun struck() = count { it.copy(blows = it.blows + 1) }

    @Synchronized
    fun beastFell() = count { it.copy(beasts = it.beasts + 1) }

    @Synchronized
    fun watched() = count { it.copy(watched = it.watched + 1) }

    @Synchronized
    fun message() = count { it.copy(messages = it.messages + 1) }

    @Synchronized
    fun reported() = count { it.copy(reports = it.reports + 1) }

    @Synchronized
    fun hunt() = count { it.copy(hunts = it.hunts + 1) }

    @Synchronized
    fun found(n: Int) = count { it.copy(finds = it.finds + n) }

    @Synchronized
    fun forged(held: Boolean) = count { it.copy(forged = it.forged + 1, broken = it.broken + if (held) 0 else 1) }

    @Synchronized
    fun burned(what: Burning) = count {
        when (what) {
            Burning.BLESSED -> it.copy(blessed = it.blessed + 1)
            Burning.CHARGED -> it.copy(charged = it.charged + 1)
            Burning.FUSED -> it.copy(fused = it.fused + 1)
            Burning.FUELED -> it.copy(fueled = it.fueled + 1)
            Burning.LURED -> it.copy(lured = it.lured + 1)
        }
    }

    @Synchronized
    fun charmed() = count { it.copy(charms = it.charms + 1) }

    @Synchronized
    fun trade(coins: Long, fee: Long) = count { it.copy(trades = it.trades + 1, tradeCoins = it.tradeCoins + coins, tradeFees = it.tradeFees + fee) }

    @Synchronized
    fun coopBattle() = count { it.copy(coopBattles = it.coopBattles + 1) }

    /** How many players are connected right now; called every few seconds. */
    @Synchronized
    fun online(players: Int) {
        val hour = now() / 3_600_000
        val before = data.hours[hour]
        if (before == null || players > before) {
            data = data.copy(hours = data.hours + (hour to players))
            dirty = true
        }
        if (players > (data.days[dayOf(now())]?.peak ?: 0)) count { it.copy(peak = players) }
    }

    /** The last [n] days, oldest first, quiet ones included. */
    @Synchronized
    fun days(n: Int): List<Pair<Long, Day>> = dayOf(now()).let { d -> (d - n + 1..d).map { it to (data.days[it] ?: Day()) } }

    /** Most players online in each of the last [n] hours: hour start in ms to players. */
    @Synchronized
    fun hours(n: Int): List<Pair<Long, Int>> = (now() / 3_600_000).let { h -> (h - n + 1..h).map { it * 3_600_000 to (data.hours[it] ?: 0) } }

    @Synchronized
    fun saveIfDirty() {
        val f = file ?: return
        if (!dirty) return
        runCatching { writeSafely(f, json.encodeToString(Data.serializer(), data)) }
            .onSuccess { dirty = false }
            .onFailure { System.err.println("Could not save the statistics: $it") }
    }
}

/** Everything the keeper changed, one JSON line per change. Lines are only ever added. */
internal class AdminLog(private val file: File?, private val now: () -> Long = System::currentTimeMillis) {
    @Serializable
    data class Entry(
        val id: Long,
        val ms: Long,
        val action: String,
        val text: String,
        val playerId: String = "",
        val worldId: String = "",
        /** The city as it was before, if this change can be taken back. */
        val undo: CityState? = null,
        /** This line took back the change with that id. */
        val undoOf: Long = 0,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val entries = ArrayList<Entry>()

    init {
        file?.takeIf { it.exists() }?.useLines { lines ->
            for (line in lines) runCatching { json.decodeFromString(Entry.serializer(), line) }.getOrNull()?.let(::keep)
        }
    }

    private fun keep(e: Entry) {
        entries += e
        if (entries.size > 3000) entries.subList(0, 500).clear()
    }

    @Synchronized
    fun add(action: String, text: String, playerId: String = "", worldId: String = "", undo: CityState? = null, undoOf: Long = 0) {
        val e = Entry((entries.lastOrNull()?.id ?: 0L) + 1, now(), action, text, playerId, worldId, undo, undoOf)
        keep(e)
        runCatching { file?.appendText(json.encodeToString(Entry.serializer(), e) + "\n") }
            .onFailure { System.err.println("Could not write the admin log: $it") }
    }

    /** Newest first. */
    @Synchronized
    fun latest(n: Int, playerId: String? = null): List<Entry> =
        entries.asReversed().asSequence().filter { playerId == null || it.playerId == playerId }.take(n).toList()

    @Synchronized
    fun entry(id: Long): Entry? = entries.firstOrNull { it.id == id }

    /** Ids of the changes that were taken back. */
    @Synchronized
    fun undone(): Set<Long> = entries.mapNotNullTo(HashSet()) { e -> e.undoOf.takeIf { it > 0 } }
}
