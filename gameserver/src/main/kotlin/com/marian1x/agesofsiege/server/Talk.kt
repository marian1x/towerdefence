package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.ChatRules
import com.marian1x.agesofsiege.core.ChatVoice
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.Normalizer

/**
 * What the rulers of all worlds say to each other, who doesn't want to hear whom, and what was reported to the
 * keeper. Kept in one small file: old lines go by themselves. Not thread-safe, only [WorldService]'s worker calls it.
 *
 * A private line is between its two rulers. The keeper sees one only if one of them has reported it.
 */
internal class Talk(private val file: File?, private val now: () -> Long = System::currentTimeMillis) {
    @Serializable
    data class Line(
        val id: Long,
        val ms: Long,
        val world: String,
        val room: ChatRoom,
        /** The alliance, or "" for the other rooms. */
        val alliance: String = "",
        /** Hash of the writer's token, "" for news and for the keeper. */
        val owner: String = "",
        val name: String = "",
        val tag: String = "",
        val text: String,
        /** The reader of a private line. */
        val to: String = "",
        val toName: String = "",
        val voice: ChatVoice = ChatVoice.PLAYER,
        /** Nobody sees it any more but the keeper. */
        val gone: Boolean = false,
    )

    @Serializable
    data class Report(
        val id: Long,
        val ms: Long,
        val world: String,
        val reason: String,
        val line: Line,
        /** What was said before it, so the keeper can understand it. */
        val before: List<Line> = emptyList(),
        /** Owners and names of those who reported it. */
        val by: Map<String, String> = emptyMap(),
        /** What the keeper decided, "" = nothing yet. */
        val verdict: String = "",
    )

    @Serializable
    private data class Data(
        val lines: List<Line> = emptyList(),
        /** Owner to those this player has blocked, with their names. */
        val blocks: Map<String, Map<String, String>> = emptyMap(),
        val reports: List<Report> = emptyList(),
        /** The keeper's own additions to the word list. */
        val words: List<String> = emptyList(),
    )

    private companion object {
        const val WORLD_LINES = 200
        const val ALLIANCE_LINES = 100
        const val PRIVATE_LINES = 60
        const val KEEP_MS = 30L * 86_400_000
        const val MAX_REPORTS = 300
        const val MAX_BLOCKS = 200
        /** So many different players make a line disappear until the keeper has looked at it. */
        const val HIDE_AFTER = 3
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val rooms = LinkedHashMap<String, ArrayDeque<Line>>()
    private val blocks = HashMap<String, MutableMap<String, String>>()
    private val reports = ArrayList<Report>()
    private val said = HashMap<String, ArrayDeque<Long>>()
    private val lately = HashMap<String, ArrayDeque<Pair<Long, String>>>()
    private var lastId = 0L
    private var dirty = false
    val filter = WordFilter()

    init {
        file?.takeIf { it.exists() }?.let { f ->
            runCatching { json.decodeFromString(Data.serializer(), f.readText()) }.onSuccess { d ->
                for (l in d.lines) rooms.getOrPut(key(l)) { ArrayDeque() } += l
                d.blocks.forEach { (k, v) -> blocks[k] = LinkedHashMap(v) }
                reports += d.reports
                filter.extra = d.words
                lastId = maxOf(d.lines.maxOfOrNull { it.id } ?: 0L, d.reports.maxOfOrNull { it.id } ?: 0L)
            }.onFailure {
                System.err.println("The chat can't be read, starting an empty one: $it")
                runCatching { f.copyTo(File(f.absoluteFile.parentFile, "${f.name}.damaged-${now()}")) }
            }
        }
    }

    private fun key(l: Line) = when (l.room) {
        ChatRoom.WORLD -> "w:${l.world}"
        ChatRoom.ALLIANCE -> "a:${l.world}:${l.alliance}"
        ChatRoom.PRIVATE -> "p:${l.world}:${minOf(l.owner, l.to)}:${maxOf(l.owner, l.to)}"
    }

    private fun newId(): Long = maxOf(now(), lastId + 1).also { lastId = it }

    /** Why [owner] can't say [text] now, or null. */
    fun refusal(owner: String, text: String): String? {
        val t = now()
        val times = said.getOrPut(owner) { ArrayDeque() }
        while (times.isNotEmpty() && t - times.first() > 60_000) times.removeFirst()
        val last = lately.getOrPut(owner) { ArrayDeque() }
        while (last.isNotEmpty() && t - last.first().first > 60_000) last.removeFirst()
        return when {
            text.isBlank() -> "Write something first"
            times.size >= 15 || times.count { t - it < 8_000 } >= 4 -> "Slow down a little, please"
            last.count { it.second.equals(text, ignoreCase = true) } >= 2 -> "You have said that already"
            else -> null
        }
    }

    /** Stores a line with its words filtered, and returns it with its number. */
    fun add(draft: Line): Line {
        val line = draft.copy(id = newId(), ms = now(), text = if (draft.voice == ChatVoice.PLAYER) filter.clean(draft.text) else draft.text)
        val room = rooms.getOrPut(key(line)) { ArrayDeque() }
        room += line
        val most = when (line.room) { ChatRoom.WORLD -> WORLD_LINES; ChatRoom.ALLIANCE -> ALLIANCE_LINES; ChatRoom.PRIVATE -> PRIVATE_LINES }
        while (room.size > most) room.removeFirst()
        if (line.owner.isNotEmpty()) {
            said.getOrPut(line.owner) { ArrayDeque() } += line.ms
            lately.getOrPut(line.owner) { ArrayDeque() } += line.ms to draft.text
        }
        dirty = true
        return line
    }

    fun blocked(owner: String): Map<String, String> = blocks[owner].orEmpty()

    fun blocks(owner: String, other: String) = blocks[owner]?.containsKey(other) == true

    /** Those who don't want to hear [owner]. */
    fun blockedBy(owner: String): Set<String> = if (owner.isEmpty()) emptySet() else blocks.entries.filter { owner in it.value }.mapTo(HashSet()) { it.key }

    fun block(owner: String, other: String, name: String, on: Boolean) {
        val mine = blocks.getOrPut(owner) { LinkedHashMap() }
        if (on && mine.size < MAX_BLOCKS) mine[other] = name else if (!on) mine.remove(other)
        if (mine.isEmpty()) blocks.remove(owner)
        dirty = true
    }

    /** What [owner] can read in [world], oldest first. */
    fun lines(world: String, owner: String, alliance: String): List<Line> {
        val out = ArrayList<Line>()
        rooms["w:$world"]?.let { out += it.takeLast(80) }
        if (alliance.isNotEmpty()) rooms["a:$world:$alliance"]?.let { out += it.takeLast(80) }
        val talks = rooms.entries.filter { (k, v) -> k.startsWith("p:$world:") && v.lastOrNull()?.let { it.owner == owner || it.to == owner } == true }
        talks.sortedByDescending { it.value.last().ms }.take(20).forEach { out += it.value.takeLast(30) }
        return out.filter { !it.gone && !blocks(owner, it.owner) && !blocks(owner, it.to) }.sortedBy { it.id }
    }

    fun line(world: String, id: Long): Line? = rooms.entries.asSequence().filter { ":$world" in it.key }.flatMap { it.value }.firstOrNull { it.world == world && it.id == id }

    /** May [owner] read [l]? */
    fun sees(l: Line, owner: String, alliance: String) = !l.gone && when (l.room) {
        ChatRoom.WORLD -> true
        ChatRoom.ALLIANCE -> l.alliance == alliance && alliance.isNotEmpty()
        ChatRoom.PRIVATE -> l.owner == owner || l.to == owner
    }

    /** Somebody reports [line]; returns true if it should disappear at once. */
    fun report(line: Line, by: String, byName: String, reason: String): Boolean {
        val at = reports.indexOfFirst { it.verdict.isEmpty() && it.world == line.world && (if (line.id != 0L) it.line.id == line.id else it.line.id == 0L && it.line.text == line.text) }
        val old = reports.getOrNull(at)
        if (old != null) reports[at] = old.copy(by = old.by + (by to byName)) else {
            val before = if (line.id == 0L) emptyList() else rooms[key(line)].orEmpty().filter { it.id < line.id }.takeLast(5)
            reports += Report(newId(), now(), line.world, reason, line, before, mapOf(by to byName))
            while (reports.size > MAX_REPORTS) reports.removeAt(reports.indexOfFirst { it.verdict.isNotEmpty() }.coerceAtLeast(0))
        }
        dirty = true
        val n = old?.let { it.by.size + if (by in it.by) 0 else 1 } ?: 1
        return line.id != 0L && n >= HIDE_AFTER && line(line.world, line.id)?.gone == false
    }

    /** Hides a line from everybody, or shows it again. */
    fun hide(world: String, id: Long, gone: Boolean = true): Line? {
        for (room in rooms.values) {
            val i = room.indexOfFirst { it.world == world && it.id == id }
            if (i < 0) continue
            dirty = true
            return room[i].copy(gone = gone).also { room[i] = it }
        }
        return null
    }

    /** The keeper has decided about a report. */
    fun decide(id: Long, verdict: String): Report? {
        val i = reports.indexOfFirst { it.id == id }
        if (i < 0) return null
        dirty = true
        return reports[i].copy(verdict = verdict).also { reports[i] = it }
    }

    /** Lines everybody in [world] can read, and those of its alliances. */
    fun open(world: String): List<Line> = rooms.entries.filter { it.key == "w:$world" || it.key.startsWith("a:$world:") }.flatMap { it.value }.sortedBy { it.id }

    fun reports(): List<Report> = reports.sortedByDescending { it.ms }

    var words: List<String>
        get() = filter.extra
        set(value) {
            filter.extra = value.map { it.trim().lowercase() }.filter { it.length in 2..40 }.distinct().take(500)
            dirty = true
        }

    /** A player wants to be forgotten: their lines and blocks go. */
    fun forget(owner: String) {
        for (room in rooms.values) room.removeAll { it.owner == owner || it.to == owner }
        blocks.remove(owner)
        blocks.values.forEach { it.remove(owner) }
        reports.removeAll { it.line.owner == owner }
        dirty = true
    }

    fun forgetAlliance(world: String, id: String) {
        if (rooms.remove("a:$world:$id") != null) dirty = true
    }

    fun saveIfDirty() {
        val f = file ?: return
        if (!dirty) return
        val from = now() - KEEP_MS
        for (room in rooms.values) while (room.isNotEmpty() && room.first().ms < from) room.removeFirst()
        rooms.values.removeIf { it.isEmpty() }
        reports.removeAll { it.verdict.isNotEmpty() && it.ms < from }
        said.entries.removeIf { (it.value.lastOrNull() ?: 0) < now() - 60_000 }
        lately.entries.removeIf { (it.value.lastOrNull()?.first ?: 0) < now() - 60_000 }
        runCatching { writeSafely(f, json.encodeToString(Data.serializer(), Data(rooms.values.flatten(), blocks, reports, words))) }
            .onSuccess { dirty = false }
            .onFailure { System.err.println("Could not save the chat: $it") }
    }
}

/**
 * Replaces bad words and links. A list of words can't judge a sentence, so this is only the first line; reports
 * and the keeper are the second.
 *
 * The list is `words.txt`: one word per line, `word*` also catches everything that begins with it.
 */
internal class WordFilter(text: String = WordFilter::class.java.getResourceAsStream("/words.txt")?.use { String(it.readBytes()) }.orEmpty()) {
    private val base = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    private var whole = emptySet<String>()
    private var stems = emptyList<String>()

    var extra: List<String> = emptyList()
        set(value) {
            field = value
            build()
        }

    init { build() }

    private fun build() {
        val all = base + extra
        whole = all.filter { !it.endsWith("*") }.mapTo(HashSet(), ::plain).filterTo(HashSet()) { it.length >= 2 }
        stems = all.filter { it.endsWith("*") }.map { plain(it.dropLast(1)) }.filter { it.length >= 3 }.distinct()
    }

    /** "B4D" and "b.a-d" are the same word to this filter; accents go, and doubled letters count once. */
    private fun plain(word: String): String {
        val out = StringBuilder()
        for (c in Normalizer.normalize(word.lowercase(), Normalizer.Form.NFD)) {
            val l = when (c) {
                '0' -> 'o'; '1', '!', '|' -> 'i'; '3' -> 'e'; '4', '@' -> 'a'; '5', '$' -> 's'; '7' -> 't'; 'ß' -> 's'
                else -> c
            }
            if (l.isLetter() && (out.isEmpty() || out.last() != l)) out.append(l)
        }
        return out.toString()
    }

    private fun bad(word: String): Boolean = plain(word).let { p -> p.isNotEmpty() && (p in whole || stems.any { p.startsWith(it) }) }

    fun clean(text: String): String {
        val words = LINK.replace(tidy(text), "[link]").split(' ').toMutableList()
        for (i in words.indices) if (words[i].any { it.isLetter() } && bad(words[i])) words[i] = STARS
        // Letters with spaces between them.
        var i = 0
        while (i < words.size) {
            var end = i
            while (end < words.size && words[end].length == 1) end++
            if (end - i >= 3) {
                val joined = words.subList(i, end).joinToString("")
                if (bad(joined)) {
                    repeat(end - i - 1) { words.removeAt(i + 1) }
                    words[i] = STARS
                    end = i + 1
                }
            }
            i = maxOf(end, i + 1)
        }
        return words.joinToString(" ")
    }

    /** A name is either fine or not. */
    fun fine(name: String): Boolean = clean(name) == tidy(name) && !bad(name)

    companion object {
        private const val STARS = "***"
        private val LINK = Regex("(?i)(?:https?://|www\\.)\\S+|\\b[a-z0-9-]{2,}(?:\\.[a-z0-9-]+)*\\.(?:com|net|org|ro|ru|gg|io|me|xyz|tk|info|biz|link|tv|app|site|shop|online|top|club)\\b\\S*")

        /** One line without control and invisible characters. */
        fun tidy(text: String): String =
            text.filter { it == ' ' || (!it.isISOControl() && it.category != CharCategory.FORMAT && it.category != CharCategory.CONTROL) }
                .replace(Regex("\\s+"), " ").trim().take(ChatRules.MAX_TEXT)
    }
}
