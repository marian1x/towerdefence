package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Bid
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.core.Stall
import com.marian1x.agesofsiege.core.Trade
import com.marian1x.agesofsiege.core.WildState
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldRules
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.util.zip.CRC32

/** Everything one player owns in an online world. */
@Serializable
internal data class Account(
    /** Hash of the phone's private token. */
    val owner: String,
    val name: String,
    val city: CityState,
    val items: List<Item> = emptyList(),
    /** The latest orders carried out: a phone that asks again after a lost answer must not pay twice. */
    val recent: List<String> = emptyList(),
    /** Left out of the ranking and of the chronicle by the server's keeper. */
    val hidden: Boolean = false,
    /** Raids that were over sooner than the game can play them: the sign of a changed app. */
    val suspicious: Int = 0,
    /** Set for a ruler who is played by the server, see [AiRuler]. */
    val ai: AiMind? = null,
    /** What this ruler sells, what they offered to others, and their latest deals, see [Market]. */
    val stalls: List<Stall> = emptyList(),
    val bids: List<Bid> = emptyList(),
    val trades: List<Trade> = emptyList(),
    /** Where the city stands: province * [com.marian1x.agesofsiege.core.RealmMap.PLOTS] + place, -1 = nowhere yet. */
    val plot: Int = -1,
    /** The alliance of this ruler, those they have asked, and those that have invited them, see [Alliances]. */
    val bond: Bond? = null,
    val asks: List<String> = emptyList(),
    val invites: List<String> = emptyList(),
    /** What a fallen beast has left for this ruler, see [Lairs]. */
    val hoards: List<Hoard> = emptyList(),
)

/** What makes a world different from the others. Changed by the server's keeper only. */
@Serializable
internal data class WorldMeta(
    val name: String,
    val phase: WorldPhase = WorldPhase.OPEN,
    /** When the world opens or opened its gates. */
    val startMs: Long,
    val endedMs: Long = 0,
    /** Shown to everybody in this world. */
    val message: String = "",
    val maxPlayers: Int = 1000,
    /** New rulers are welcome. */
    val open: Boolean = true,
    val rules: WorldRules = WorldRules(),
    val ai: AiRules = AiRules(),
    val finale: SeasonFinale? = null,
    /** The winner's city as it stood on the last day. */
    val finaleCity: CityState? = null,
    /** Camps and ruins that were taken, by [com.marian1x.agesofsiege.core.Wilds.ref]. */
    val wilds: Map<String, WildState> = emptyMap(),
    val alliances: Map<String, Alliance> = emptyMap(),
    /** The great beasts, by province. */
    val beasts: Map<Int, Beast> = emptyMap(),
)

/**
 * All accounts of one world, in memory and on disk.
 *
 * Every change is one line in a journal, flushed to the disk before anyone hears about it. A line holds the new
 * state of *all* accounts it touches, so a trade between two players either happened completely or not at all,
 * whatever the power does. Now and then the whole world is written to a snapshot and a new journal is started;
 * the previous pair is kept as a spare. Each line carries a checksum: an unfinished last line is ignored, damage
 * anywhere else stops the world from opening rather than quietly losing somebody's city.
 *
 * Not thread-safe: [WorldService] calls it from one thread.
 */
internal class WorldStore(
    private val directory: Path,
    val id: String,
    now: Long = System.currentTimeMillis(),
    private val linesPerJournal: Int = 2000,
    /** Settings of a world that doesn't exist yet. */
    fresh: WorldMeta? = null,
) : AutoCloseable {
    @Serializable
    private data class Snapshot(val world: String, val startMs: Long, val seq: Long, val accounts: List<Account>, val meta: WorldMeta? = null)

    @Serializable
    private data class Line(
        val seq: Long,
        val accounts: List<Account> = emptyList(),
        val removed: List<String> = emptyList(),
        val meta: WorldMeta? = null,
    )

    companion object {
        private val SNAPSHOT = Regex("snapshot-(\\d{12})\\.json")
        private val JOURNAL = Regex("journal-(\\d{12})\\.log")
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        private fun seal(text: String): String = "%08x %s\n".format(CRC32().apply { update(text.toByteArray()) }.value, text)

        /** The text of a sealed line, or null if it is damaged. */
        private fun unseal(line: String): String? {
            if (line.length < 10 || line[8] != ' ') return null
            val text = line.substring(9)
            val crc = CRC32().apply { update(text.toByteArray()) }.value
            return text.takeIf { line.substring(0, 8).toLongOrNull(16) == crc }
        }
    }

    private val accounts = HashMap<String, Account>()
    private val itemOwner = HashMap<Long, String>()
    private var seq = 0L
    private var snapshotSeq = 0L
    private var journal: FileChannel? = null
    private var broken = false

    var meta = fresh ?: WorldMeta(name = "World $id", startMs = now)
        private set
    /** When this world opened its gates. */
    val startMs get() = meta.startMs
    val size get() = accounts.size
    val all: Collection<Account> get() = accounts.values

    init {
        Files.createDirectories(directory)
        val snapshots = numbered(SNAPSHOT)
        if (snapshots.isEmpty()) {
            if (numbered(JOURNAL).isNotEmpty()) throw IOException("World $id has journals but no snapshot")
            startGeneration()
        } else {
            val snapshot = snapshots.asReversed().firstNotNullOfOrNull { (_, path) -> readSnapshot(path) }
                ?: throw IOException("World $id has no readable snapshot")
            if (snapshot.world != id) throw IOException("This folder belongs to world ${snapshot.world}")
            meta = snapshot.meta ?: WorldMeta(name = "World $id", startMs = snapshot.startMs)
            seq = snapshot.seq
            snapshotSeq = snapshot.seq
            snapshot.accounts.forEach(::put)
            for ((_, path) in numbered(JOURNAL)) replay(path)
            startGeneration()
        }
    }

    fun account(owner: String): Account? = accounts[owner]

    /** Stores the new state of these accounts: all of them or, if anything fails, none. */
    fun commit(vararg changed: Account) = commit(changed.asList())

    /** The same, together with accounts to delete and new settings of the world. */
    fun commit(changed: List<Account>, removed: List<String> = emptyList(), newMeta: WorldMeta? = null) {
        if (broken) throw IOException("World $id can't be written")
        require(changed.isNotEmpty() || removed.isNotEmpty() || newMeta != null) { "Nothing to store" }
        require((changed.map { it.owner } + removed).let { it.toSet().size == it.size }) { "One new state per account" }
        checkItems(changed, removed)
        val out = journal ?: throw IOException("World $id is closed")
        val before = out.size()
        try {
            val bytes = ByteBuffer.wrap(seal(json.encodeToString(Line(seq + 1, changed, removed, newMeta))).toByteArray())
            out.position(before)
            while (bytes.hasRemaining()) out.write(bytes)
            out.force(false)
        } catch (t: Throwable) {
            // Take the half-written line back; if even that fails nothing may be written behind it.
            runCatching { out.truncate(before); out.force(false) }.onFailure { broken = true }
            throw t
        }
        seq++
        apply(changed, removed, newMeta)
        if (seq - snapshotSeq >= linesPerJournal) {
            // The change itself is safe: a full disk here only means a longer journal.
            runCatching { startGeneration() }.onFailure { System.err.println("World $id snapshot failed: $it") }
        }
    }

    override fun close() {
        journal?.close()
        journal = null
    }

    private fun apply(changed: List<Account>, removed: List<String>, newMeta: WorldMeta?) {
        for (owner in removed) accounts.remove(owner)?.items?.forEach { if (itemOwner[it.id] == owner) itemOwner.remove(it.id) }
        changed.forEach(::put)
        if (newMeta != null) meta = newMeta
    }

    private fun put(a: Account) {
        accounts[a.owner]?.items?.forEach { if (itemOwner[it.id] == a.owner) itemOwner.remove(it.id) }
        accounts[a.owner] = a
        for (item in a.items) itemOwner[item.id] = a.owner
    }

    /** An item can never be in two hands. */
    private fun checkItems(changed: List<Account>, removed: List<String>) {
        val owners = changed.mapTo(HashSet(removed)) { it.owner }
        val seen = HashSet<Long>()
        for (a in changed) for (item in a.items) {
            val holder = itemOwner[item.id]
            check(seen.add(item.id) && (holder == null || holder in owners)) { "Item ${item.id} would exist twice" }
        }
    }

    private fun numbered(pattern: Regex): List<Pair<Long, Path>> = Files.list(directory).use { files ->
        files.iterator().asSequence().mapNotNull { p -> pattern.matchEntire(p.fileName.toString())?.let { it.groupValues[1].toLong() to p } }.toList()
    }.sortedBy { it.first }

    private fun readSnapshot(path: Path): Snapshot? = runCatching {
        unseal(Files.readString(path).removeSuffix("\n"))?.let { json.decodeFromString<Snapshot>(it) }
    }.getOrNull()

    private fun replay(path: Path) {
        val lines = Files.readString(path).split('\n').filter { it.isNotEmpty() }.map { unseal(it) }
        val good = lines.takeWhile { it != null }.filterNotNull()
        if (lines.drop(good.size).any { it != null }) throw IOException("Damaged journal ${path.fileName}")
        for (text in good) {
            val line = json.decodeFromString<Line>(text)
            if (line.seq <= seq) continue
            if (line.seq != seq + 1) throw IOException("Journal ${path.fileName} misses change ${seq + 1}")
            checkItems(line.accounts, line.removed)
            apply(line.accounts, line.removed, line.meta)
            seq = line.seq
        }
    }

    /** Writes the whole world to a snapshot and continues in a new, empty journal. */
    private fun startGeneration() {
        val snapshots = numbered(SNAPSHOT)
        val name = "%012d".format(seq)
        val target = directory.resolve("snapshot-$name.json")
        if (snapshots.none { it.first == seq && readSnapshot(it.second) != null }) {
            val temp = directory.resolve("snapshot.tmp")
            FileChannel.open(temp, CREATE, WRITE, TRUNCATE_EXISTING).use { out ->
                val bytes = ByteBuffer.wrap(seal(json.encodeToString(Snapshot(id, startMs, seq, accounts.values.toList(), meta))).toByteArray())
                while (bytes.hasRemaining()) out.write(bytes)
                out.force(true)
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            syncDirectory()
        }
        // A journal of this very snapshot can only hold an unfinished line.
        val next = FileChannel.open(directory.resolve("journal-$name.log"), CREATE, WRITE, TRUNCATE_EXISTING)
        syncDirectory()
        journal?.close()
        journal = next
        snapshotSeq = seq
        val keepFrom = numbered(SNAPSHOT).map { it.first }.takeLast(2).first()
        for ((n, path) in numbered(SNAPSHOT) + numbered(JOURNAL)) if (n < keepFrom) runCatching { Files.delete(path) }
    }

    /** Makes new file names survive a power cut (Linux; Windows can't and doesn't need to). */
    private fun syncDirectory() {
        runCatching { FileChannel.open(directory, READ).use { it.force(true) } }
    }
}
