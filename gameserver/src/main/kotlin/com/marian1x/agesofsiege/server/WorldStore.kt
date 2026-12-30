package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.NetMsg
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
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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
) : AutoCloseable {
    @Serializable
    private data class Snapshot(val world: String, val startMs: Long, val seq: Long, val accounts: List<Account>)

    @Serializable
    private data class Line(val seq: Long, val accounts: List<Account>)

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

    /** When this world opened its gates. */
    var startMs = now
        private set
    val size get() = accounts.size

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
            startMs = snapshot.startMs
            seq = snapshot.seq
            snapshotSeq = snapshot.seq
            snapshot.accounts.forEach(::put)
            for ((_, path) in numbered(JOURNAL)) replay(path)
            startGeneration()
        }
    }

    fun account(owner: String): Account? = accounts[owner]

    /** Stores the new state of these accounts: all of them or, if anything fails, none. */
    fun commit(vararg changed: Account) {
        if (broken) throw IOException("World $id can't be written")
        require(changed.isNotEmpty() && changed.distinctBy { it.owner }.size == changed.size) { "One new state per account" }
        checkItems(changed.asList())
        val out = journal ?: throw IOException("World $id is closed")
        val before = out.size()
        try {
            val bytes = ByteBuffer.wrap(seal(json.encodeToString(Line(seq + 1, changed.asList()))).toByteArray())
            out.position(before)
            while (bytes.hasRemaining()) out.write(bytes)
            out.force(false)
        } catch (t: Throwable) {
            // Take the half-written line back; if even that fails nothing may be written behind it.
            runCatching { out.truncate(before); out.force(false) }.onFailure { broken = true }
            throw t
        }
        seq++
        changed.forEach(::put)
        if (seq - snapshotSeq >= linesPerJournal) {
            // The change itself is safe: a full disk here only means a longer journal.
            runCatching { startGeneration() }.onFailure { System.err.println("World $id snapshot failed: $it") }
        }
    }

    override fun close() {
        journal?.close()
        journal = null
    }

    private fun put(a: Account) {
        accounts[a.owner]?.items?.forEach { if (itemOwner[it.id] == a.owner) itemOwner.remove(it.id) }
        accounts[a.owner] = a
        for (item in a.items) itemOwner[item.id] = a.owner
    }

    /** An item can never be in two hands. */
    private fun checkItems(changed: List<Account>) {
        val owners = changed.mapTo(HashSet()) { it.owner }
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
            checkItems(line.accounts)
            line.accounts.forEach(::put)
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
                val bytes = ByteBuffer.wrap(seal(json.encodeToString(Snapshot(id, startMs, seq, accounts.values.toList()))).toByteArray())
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

/** Answers phones about their cities. One bounded worker thread keeps the disk and battle replays off the game loop. */
class WorldService internal constructor(private val store: WorldStore, private val clock: () -> Long = System::currentTimeMillis) {
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(256)) { job ->
        Thread(job, "world-writer").apply { isDaemon = true }
    }
    private val random = SecureRandom()

    internal fun request(owner: String, name: String, order: CityDo?, reply: (NetMsg) -> Unit) {
        val accepted = runCatching {
            worker.execute {
                val answer = runCatching { answer(owner, name, order) }.getOrElse {
                    System.err.println("World ${store.id}: $it")
                    unavailable(order, "The online world can't answer right now")
                }
                reply(answer)
            }
        }
        if (accepted.isFailure) reply(unavailable(order, "The online world is busy. Please try again."))
    }

    private fun unavailable(order: CityDo?, why: String) =
        CityView(store.id, clock(), store.startMs, requestId = order?.requestId, error = why)

    /** Carries out [order] (null = just look) and describes the city afterwards. */
    internal fun answer(owner: String, name: String, order: CityDo?): CityView {
        val account = store.account(owner)
            ?: Account(owner, name, CityRules.newCity(random.nextInt(0x1000000).toLong(), clock())).also { store.commit(it) }
        // The clock may be set back; a city never goes back in time.
        val now = maxOf(clock(), account.city.updatedMs)
        val city = CityRules.at(account.city, now)
        fun view(c: CityState, a: Account, error: String? = null) =
            CityView(store.id, now, store.startMs, c, a.items, order?.requestId, error)
        if (order == null || order.requestId in account.recent) return view(city, account)
        if (order.requestId.length !in 8..64) return view(city, account, "Invalid request")
        val outcome = CityRules.order(city, order.order)
        if (outcome.error != null) return view(city, account, outcome.error)
        val updated = account.copy(name = name, city = outcome.city, recent = (account.recent + order.requestId).takeLast(64))
        store.commit(updated)
        return view(updated.city, updated)
    }
}
