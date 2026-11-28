package com.marian1x.agesofsiege.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.SecureRandom

/**
 * Known players: a hash of each phone's private token -> a stable player id and the last name used.
 * Saved as JSON so ids survive restarts (Evolution mode will hang cities off these ids).
 */
class PlayerStore(private val file: File?) {
    @Serializable
    private data class Record(val id: String, var name: String, var lastSeen: Long)

    @Serializable
    private data class Data(val players: MutableMap<String, Record> = mutableMapOf())

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val data: Data = file?.takeIf { it.exists() }?.let {
        runCatching { json.decodeFromString(Data.serializer(), it.readText()) }.getOrNull()
    } ?: Data()
    private val random = SecureRandom()
    private var dirty = false

    val size get() = data.players.size

    fun idFor(tokenHash: String, name: String): String {
        val r = data.players.getOrPut(tokenHash) {
            Record((1..8).joinToString("") { "%x".format(random.nextInt(16)) }, name, 0)
        }
        r.name = name
        r.lastSeen = System.currentTimeMillis()
        dirty = true
        return r.id
    }

    fun saveIfDirty() {
        val f = file ?: return
        if (!dirty) return
        dirty = false
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(Data.serializer(), data))
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        }.onFailure { System.err.println("Could not save players: $it") }
    }
}
