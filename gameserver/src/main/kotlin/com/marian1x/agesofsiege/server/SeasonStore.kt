package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.SeasonCity
import com.marian1x.agesofsiege.core.SeasonUnavailable
import com.marian1x.agesofsiege.core.SeasonUpgrade
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Single-city season prototype. Balances use 1/60,000 resource units so elapsed milliseconds
 * accrue exactly at whole resources per minute. All work runs on the season writer thread.
 */
internal class SeasonStore(private val directory: Path, val id: String) {
    companion object {
        private const val MINUTE_MS = 60_000L
        private const val MAX_LEVEL = 5
        private val stableId = Regex("[A-Za-z0-9_-]{1,48}")
        private val ownerKey = Regex("[0-9a-f]{64}")
    }

    init {
        require(stableId.matches(id)) { "Invalid season id" }
        Files.createDirectories(directory)
    }

    @Serializable
    private data class Balance(val gold: Long, val wood: Long, val stone: Long) {
        fun whole() = Cost((gold / MINUTE_MS).toInt(), (wood / MINUTE_MS).toInt(), (stone / MINUTE_MS).toInt())
        fun deduct(cost: Cost) = Balance(gold - cost.gold * MINUTE_MS, wood - cost.wood * MINUTE_MS, stone - cost.stone * MINUTE_MS)
    }

    @Serializable
    private data class City(
        val updatedMs: Long,
        val level: Int = 1,
        val balance: Balance = Balance(140 * MINUTE_MS, 100 * MINUTE_MS, 85 * MINUTE_MS),
        val finishMs: Long? = null,
        val upgrades: List<String> = emptyList(),
    )

    fun read(owner: String, now: Long): SeasonCity = access(owner, now, null)

    fun upgrade(owner: String, now: Long, request: SeasonUpgrade): SeasonCity = access(owner, now, request)

    private fun access(owner: String, clock: Long, request: SeasonUpgrade?): SeasonCity {
        require(ownerKey.matches(owner)) { "Invalid city owner" }
        val file = directory.resolve("$owner.json")
        val stored = if (Files.exists(file)) Json.decodeFromString<City>(Files.readString(file)) else null
        val now = maxOf(0L, clock, stored?.updatedMs ?: 0L)
        val current = materialize(stored ?: City(now), now)
        val cost = cost(current.level)
        val error = when {
            request == null -> null
            request.seasonId != id -> "A different season is open"
            !stableId.matches(request.requestId) -> "Invalid upgrade request"
            request.requestId in current.upgrades -> null
            request.expectedLevel != current.level -> "City level changed. Refresh and retry."
            current.finishMs != null -> "An upgrade is already underway"
            cost == null -> "Workshop is at maximum level"
            !canAfford(current.balance.whole(), cost) -> "More resources are needed"
            else -> null
        }
        val updated = if (request != null && cost != null && error == null && request.requestId !in current.upgrades) {
            current.copy(
                balance = current.balance.deduct(cost),
                finishMs = now + duration(current.level),
                upgrades = current.upgrades + request.requestId,
            )
        } else current
        if (stored == null || current !== updated || stored.level != updated.level) write(file, updated)
        return SeasonCity(
            id, updated.level, updated.balance.whole(), production(updated.level), cap(updated.level),
            cost(updated.level), updated.finishMs?.let { it - now } ?: 0L, duration(updated.level),
            request?.requestId, error,
        )
    }

    private fun materialize(city: City, now: Long): City {
        val finish = city.finishMs
        if (finish != null && finish <= now) {
            val upgraded = accrue(city, finish).copy(level = city.level + 1, finishMs = null)
            return accrue(upgraded, now)
        }
        return accrue(city, now)
    }

    private fun accrue(city: City, until: Long): City {
        // Even the slowest resource fills an empty warehouse in less than a day.
        val elapsed = (until - city.updatedMs).coerceIn(0L, 24 * 60 * MINUTE_MS)
        val income = production(city.level)
        val capacity = cap(city.level) * MINUTE_MS
        return city.copy(
            updatedMs = until,
            balance = Balance(
                minOf(capacity, city.balance.gold + income.gold * elapsed),
                minOf(capacity, city.balance.wood + income.wood * elapsed),
                minOf(capacity, city.balance.stone + income.stone * elapsed),
            ),
        )
    }

    private fun canAfford(balance: Cost, cost: Cost) =
        balance.gold >= cost.gold && balance.wood >= cost.wood && balance.stone >= cost.stone

    private fun production(level: Int) = Cost(24 + (level - 1) * 8, 18 + (level - 1) * 6, 12 + (level - 1) * 4)
    private fun cap(level: Int) = 450 + (level - 1) * 250
    private fun cost(level: Int) = if (level >= MAX_LEVEL) null else Cost(105 * level, 75 * level, 60 * level)
    private fun duration(level: Int) = if (level >= MAX_LEVEL) 0L else level * MINUTE_MS * 2

    private fun write(path: Path, value: City) {
        val temp = Files.createTempFile(directory, "city-", ".tmp")
        try {
            FileOutputStream(temp.toFile()).use {
                it.write(Json.encodeToString(value).toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}

/** A bounded writer keeps filesystem and season requests off the real-time lobby loop. */
class SeasonService internal constructor(private val store: SeasonStore) {
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(128)) { job ->
        Thread(job, "season-writer").apply { isDaemon = true }
    }

    internal fun request(owner: String, command: SeasonUpgrade?, reply: (NetMsg) -> Unit) {
        val accepted = runCatching {
            worker.execute {
                val now = System.currentTimeMillis()
                val response = runCatching {
                    if (command == null) store.read(owner, now) else store.upgrade(owner, now, command)
                }.getOrElse {
                    System.err.println("Season storage error: ${it.javaClass.simpleName}")
                    SeasonUnavailable(command?.requestId, "Season storage is temporarily unavailable")
                }
                reply(response)
            }
        }
        if (accepted.isFailure) reply(SeasonUnavailable(command?.requestId, "Season is busy. Please retry."))
    }
}
