package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Notice
import com.marian1x.agesofsiege.core.NoticeKind
import com.marian1x.agesofsiege.core.PlayerCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom

/** A player who may not come online until [untilMs] (0 = for good). */
@Serializable
data class Ban(val reason: String, val sinceMs: Long, val untilMs: Long = 0) {
    fun active(now: Long) = untilMs == 0L || now < untilMs
}

/** What the server knows about one player, whatever world they live in. */
@Serializable
data class PlayerRecord(
    val id: String,
    /** The name the phone sends. */
    val name: String,
    val lastSeen: Long,
    /** 0 = before anybody kept count. */
    val firstSeen: Long = 0,
    val sessions: Int = 0,
    val playMs: Long = 0,
    /** A name given by the server's keeper, used instead of the phone's. */
    val alias: String = "",
    val ban: Ban? = null,
    /** May play, but not write to others. */
    val mute: Ban? = null,
    /** Letters the player hasn't read yet. */
    val notices: List<Notice> = emptyList(),
    val warnings: Int = 0,
    /** For the keeper's eyes only. */
    val note: String = "",
    val card: PlayerCard? = null,
) {
    val shownName get() = alias.ifBlank { name }
}

/**
 * Known players: a hash of each phone's private token -> a stable player id and everything about the player that
 * doesn't belong to a world. Saved as JSON. Not thread-safe: only the game loop calls it.
 */
class PlayerStore(private val file: File?, private val now: () -> Long = System::currentTimeMillis) {
    @Serializable
    private data class Data(val players: Map<String, PlayerRecord> = emptyMap())

    private companion object {
        const val MAX_NOTICES = 20
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val players = LinkedHashMap<String, PlayerRecord>()
    private val ownerById = HashMap<String, String>()
    private val random = SecureRandom()
    private var dirty = false
    private var lastNotice = 0L

    init {
        file?.takeIf { it.exists() }?.let { f ->
            runCatching { json.decodeFromString(Data.serializer(), f.readText()) }.onSuccess { players.putAll(it.players) }.onFailure {
                // Never overwrite something that might still be repaired by hand.
                System.err.println("Players can't be read, starting an empty list: $it")
                runCatching { f.copyTo(File(f.absoluteFile.parentFile, "${f.name}.damaged-${now()}")) }
            }
        }
        for ((owner, r) in players) ownerById[r.id] = owner
    }

    val size get() = players.size
    val all: Map<String, PlayerRecord> get() = players

    fun get(owner: String): PlayerRecord? = players[owner]
    fun ownerOf(id: String): String? = ownerById[id]

    /** A phone came online. */
    fun arrived(owner: String, name: String, card: PlayerCard?): PlayerRecord {
        val t = now()
        val old = players[owner] ?: PlayerRecord(newId(), name, t, firstSeen = t).also { ownerById[it.id] = owner }
        return old.copy(name = name, lastSeen = t, sessions = old.sessions + 1, card = card ?: old.card).also { put(owner, it) }
    }

    /** The phone left after [ms]. */
    fun left(owner: String, ms: Long) {
        update(owner) { it.copy(lastSeen = now(), playMs = it.playMs + ms.coerceAtLeast(0L)) }
    }

    fun update(owner: String, change: (PlayerRecord) -> PlayerRecord): PlayerRecord? =
        players[owner]?.let(change)?.also { put(owner, it) }

    /** Puts a letter into the player's box; the oldest one goes when it is full. */
    fun notify(owner: String, kind: NoticeKind, text: String): PlayerRecord? {
        lastNotice = maxOf(now(), lastNotice + 1)
        return update(owner) {
            it.copy(
                notices = (it.notices + Notice(lastNotice, kind, text, now())).takeLast(MAX_NOTICES),
                warnings = it.warnings + if (kind == NoticeKind.WARNING) 1 else 0,
            )
        }
    }

    fun read(owner: String, noticeId: Long) {
        update(owner) { r -> r.copy(notices = r.notices.filter { it.id != noticeId }) }
    }

    /** Whether the player may not play right now; a ban that has run out is lifted. */
    fun banOf(owner: String): Ban? {
        val ban = players[owner]?.ban ?: return null
        if (ban.active(now())) return ban
        update(owner) { it.copy(ban = null) }
        return null
    }

    /** Whether the player may not write in the chat right now. */
    fun muteOf(owner: String): Ban? = players[owner]?.mute?.takeIf { it.active(now()) }

    fun forget(owner: String) {
        players.remove(owner)?.let { ownerById.remove(it.id) }
        dirty = true
    }

    private fun put(owner: String, r: PlayerRecord) {
        players[owner] = r
        dirty = true
    }

    private fun newId(): String {
        while (true) {
            val id = (1..8).joinToString("") { "%x".format(random.nextInt(16)) }
            if (id !in ownerById) return id
        }
    }

    fun saveIfDirty() {
        val f = file ?: return
        if (!dirty) return
        runCatching { writeSafely(f, json.encodeToString(Data.serializer(), Data(players))) }
            .onSuccess { dirty = false }
            .onFailure { System.err.println("Could not save players: $it") }
    }
}

/** Replaces [file] in one step, so a power cut leaves either the old or the new text. */
internal fun writeSafely(file: File, text: String) {
    val folder = file.absoluteFile.parentFile
    folder.mkdirs()
    val tmp = File(folder, file.name + ".tmp")
    java.io.FileOutputStream(tmp).use { out ->
        out.write(text.toByteArray())
        out.fd.sync()
    }
    Files.move(tmp.toPath(), file.absoluteFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}
