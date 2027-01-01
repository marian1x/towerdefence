package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EvolutionContent
import com.marian1x.agesofsiege.core.HeroStory
import com.marian1x.agesofsiege.core.Item
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.ItemSource
import com.marian1x.agesofsiege.core.KeepWork
import com.marian1x.agesofsiege.core.NoticeKind
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.core.SeasonRules
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.WorldRules
import com.marian1x.agesofsiege.core.WorldTime
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.lang.management.ManagementFactory
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** The relay's leaderboards, managed over its loopback port with a key only this machine knows. */
class Leaderboards(private val key: String?, private val port: Int = 47822) {
    val available get() = !key.isNullOrBlank()

    internal fun ask(request: JsonObject): JsonObject {
        if (!available) throw Refusal("The leaderboards aren't connected to this page")
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 2000)
                s.soTimeout = 5000
                val input = s.getInputStream().bufferedReader()
                val out = s.getOutputStream()
                out.write("AOS1 ADMIN $key\n".toByteArray())
                out.flush()
                if (input.readLine() != "READY") throw Refusal("The relay doesn't accept this page")
                out.write("$request\n".toByteArray())
                out.flush()
                Json.parseToJsonElement(input.readLine().orEmpty()).jsonObject
            }
        } catch (e: Refusal) {
            throw e
        } catch (e: Exception) {
            throw Refusal("The leaderboards don't answer: ${e.message}")
        }
    }
}

/**
 * The page of the server's keeper. It listens on 127.0.0.1 only; nginx brings it to the outside under [BASE] with
 * TLS. The page itself is plain files (`resources/admin`), everything it shows and changes goes through the JSON
 * calls below. Every change is written to the [AdminLog].
 */
class AdminServer internal constructor(
    private val port: Int,
    folder: File,
    private val loop: ScheduledExecutorService,
    private val hub: Hub,
    private val players: PlayerStore,
    private val worlds: WorldService?,
    private val metrics: Metrics,
    private val boards: Leaderboards = Leaderboards(null),
    private val auth: AdminAuth = AdminAuth(folder),
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val BASE = "/towerdefense"
        private const val COOKIE = "aos_admin"
        /** How the owners of AI cities begin. */
        private const val AI = "ai-"
        private const val MAX_BODY = 256 * 1024
        private val FILES = mapOf(
            "/" to ("index.html" to "text/html"), "/app.js" to ("app.js" to "text/javascript"), "/style.css" to ("style.css" to "text/css"),
            "/icon.svg" to ("icon.svg" to "image/svg+xml"),
        )
    }

    private val state = folder
    private val log = AdminLog(File(folder, "admin-log.jsonl"), now)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val startedMs = now()
    private var server: HttpServer? = null

    val address: Int get() = server?.address?.port ?: port

    fun start() {
        worlds?.ended = { id, finale ->
            log.add("end", "The Ark of ${finale.heroes.firstOrNull()?.name} left ${finale.world} after ${finale.days} days: the season is over", worldId = id)
        }
        val s = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 50)
        s.executor = Executors.newFixedThreadPool(4) { Thread(it, "admin-page").apply { isDaemon = true } }
        s.createContext("/") { x -> x.use { handle(it) } }
        s.start()
        server = s
    }

    fun stop() {
        server?.stop(0)
    }

    private fun HttpExchange.use(block: (HttpExchange) -> Unit) = try {
        block(this)
    } finally {
        close()
    }

    // ------------------------------------------------------------ http

    private class Request(val get: Map<String, String>, val body: JsonObject, val address: String, val session: AdminAuth.Session?) {
        fun text(key: String, max: Int = 300): String =
            (body[key]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: get[key] ?: "").filter { it >= ' ' || it == '\n' }.trim().take(max)

        fun need(key: String, max: Int = 300) = text(key, max).ifEmpty { throw Refusal("\"$key\" is missing") }
        fun int(key: String): Int? = (body[key] as? JsonPrimitive)?.intOrNull
        fun long(key: String): Long? = (body[key] as? JsonPrimitive)?.longOrNull
        fun flag(key: String): Boolean? = (body[key] as? JsonPrimitive)?.booleanOrNull
    }

    private class Denied(val status: Int, message: String) : Exception(message)

    private fun handle(x: HttpExchange) {
        x.responseHeaders.apply {
            set("Content-Security-Policy", "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'")
            set("X-Content-Type-Options", "nosniff")
            set("Referrer-Policy", "no-referrer")
            set("Cache-Control", "no-store")
        }
        val path = x.requestURI.path
        when {
            path == BASE -> {
                x.responseHeaders.set("Location", "$BASE/")
                x.sendResponseHeaders(301, -1)
            }
            path.startsWith("$BASE/api/") -> api(x, path.removePrefix("$BASE/api/"))
            path.startsWith("$BASE/") && x.requestMethod == "GET" && FILES.containsKey(path.removePrefix(BASE)) -> {
                val (name, type) = FILES.getValue(path.removePrefix(BASE))
                val bytes = javaClass.getResourceAsStream("/admin/$name")?.use { it.readBytes() }
                if (bytes == null) send(x, 404, "text/plain", "Not found".toByteArray()) else send(x, 200, "$type; charset=utf-8", bytes)
            }
            else -> send(x, 404, "text/plain", "Not found".toByteArray())
        }
    }

    private fun send(x: HttpExchange, status: Int, type: String, bytes: ByteArray) {
        x.responseHeaders.set("Content-Type", type)
        x.sendResponseHeaders(status, bytes.size.toLong())
        x.responseBody.write(bytes)
    }

    private fun answer(x: HttpExchange, status: Int, body: JsonElement) = send(x, status, "application/json; charset=utf-8", body.toString().toByteArray())

    private fun api(x: HttpExchange, call: String) {
        val (status, body) = try {
            200 to dispatch(x, call)
        } catch (e: Denied) {
            e.status to error(e.message)
        } catch (e: Refusal) {
            400 to error(e.message)
        } catch (_: RejectedExecutionException) {
            503 to error("The server is busy. Please try again.")
        } catch (_: TimeoutException) {
            503 to error("The server is busy. Please try again.")
        } catch (t: Throwable) {
            System.err.println("Admin page, $call: $t")
            500 to error("Something went wrong on the server: ${t.javaClass.simpleName}")
        }
        answer(x, status, body)
    }

    private fun error(text: String?) = buildJsonObject { put("error", text ?: "Error") }

    private fun dispatch(x: HttpExchange, call: String): JsonObject {
        // Only nginx on this machine talks to this port, so its word about the visitor's address counts.
        val address = x.requestHeaders.getFirst("X-Real-IP") ?: "local"
        val cookie = x.requestHeaders["Cookie"].orEmpty().flatMap { it.split(';') }.map { it.trim() }
            .firstOrNull { it.startsWith("$COOKIE=") }?.substringAfter('=')
        val session = auth.session(cookie)
        if (x.requestMethod == "GET") {
            if (call == "session") return whoAmI(session)
            if (session == null) throw Denied(401, "Please log in")
            return read(call, Request(query(x.requestURI.rawQuery), JsonObject(emptyMap()), address, session))
        }
        if (x.requestMethod != "POST") throw Denied(405, "Unknown request")
        // A foreign page can neither send JSON nor our own header without the browser asking first.
        if (x.requestHeaders.getFirst("Content-Type")?.startsWith("application/json") != true) throw Denied(415, "JSON only")
        x.requestHeaders.getFirst("Sec-Fetch-Site")?.let { if (it != "same-origin") throw Denied(403, "Wrong page") }
        val bytes = x.requestBody.readNBytes(MAX_BODY + 1)
        if (bytes.size > MAX_BODY) throw Denied(413, "Too much text")
        val body = runCatching { Json.parseToJsonElement(String(bytes)).jsonObject }.getOrElse { throw Denied(400, "Invalid request") }
        val r = Request(emptyMap(), body, address, session)
        if (call == "login") {
            return when (val l = auth.login((body["password"] as? JsonPrimitive)?.contentOrNull.orEmpty(), address)) {
                is AdminAuth.Login.Ok -> {
                    cookie(x, l.session.id, AdminAuth.MAX_MS / 1000)
                    log.add("login", "Logged in from $address")
                    whoAmI(l.session)
                }
                AdminAuth.Login.Wrong -> throw Denied(401, "Wrong password")
                is AdminAuth.Login.Wait -> throw Denied(429, "Too many wrong passwords. Try again in ${l.seconds / 60 + 1} minutes.")
            }
        }
        if (session == null) throw Denied(401, "Please log in")
        if (x.requestHeaders.getFirst("X-AOS-Token") != session.csrf) throw Denied(403, "Please reload the page")
        if (call == "logout") {
            auth.logout(session)
            cookie(x, "", 0)
            return JsonObject(emptyMap())
        }
        return write(call, r) ?: buildJsonObject { put("ok", true) }
    }

    private fun cookie(x: HttpExchange, value: String, seconds: Long) =
        x.responseHeaders.add("Set-Cookie", "$COOKIE=$value; Path=$BASE; Max-Age=$seconds; HttpOnly; Secure; SameSite=Strict")

    private fun whoAmI(s: AdminAuth.Session?) = buildJsonObject {
        put("loggedIn", s != null)
        if (s != null) {
            put("token", s.csrf)
            put("firstPassword", auth.initial)
        }
    }

    private fun query(raw: String?): Map<String, String> = raw.orEmpty().split('&').filter { '=' in it }.associate {
        URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }

    // ------------------------------------------------------------ helpers

    /** Runs [block] on the game loop, the only thread that may touch players and connections. */
    private fun <T> onLoop(block: () -> T): T = try {
        loop.submit(Callable(block)).get(10, TimeUnit.SECONDS)
    } catch (e: ExecutionException) {
        throw e.cause ?: e
    }

    private fun world(): WorldService = worlds ?: throw Refusal("This server has no online worlds")

    private fun list(items: Iterable<JsonElement>): JsonArray = JsonArray(items.toList())

    private fun <T> each(items: Iterable<T>, make: JsonObjectBuilder.(T) -> Unit): JsonArray = list(items.map { buildJsonObject { make(it) } })

    private class Known(val owner: String, val record: PlayerRecord)

    private fun player(id: String): Known = onLoop {
        val owner = players.ownerOf(id)
        val record = owner?.let(players::get) ?: throw Refusal("There is no such player")
        Known(owner, record)
    }

    /** Somebody with a city: a player, or a ruler played by the server, who has no [record]. */
    private class Ruler(val id: String, val owner: String, val name: String, val record: PlayerRecord?)

    private fun ruler(id: String, worldId: String): Ruler {
        if (!id.startsWith(AI)) return player(id).let { Ruler(id, it.owner, it.record.shownName, it.record) }
        val a = world().citiesOf(id).firstOrNull { it.first.id == worldId }?.second ?: throw Refusal("There is no such ruler")
        return Ruler(id, id, a.name, null)
    }

    private fun ruler(r: Request) = ruler(r.need("id"), r.need("world"))

    private fun letter(owner: String, kind: NoticeKind, text: String) = onLoop {
        players.notify(owner, kind, text)
        players.saveIfDirty()
        hub.deliver(owner)
    }

    // ------------------------------------------------------------ reading

    private fun read(call: String, r: Request): JsonObject = when (call) {
        "overview" -> overview()
        "worlds" -> worldList()
        "world" -> worldPage(r.need("id"))
        "market" -> marketPage(r.need("id"))
        "chat" -> chatPage(r.text("id"))
        "finale" -> buildJsonObject { put("finale", json.encodeToJsonElement(world().finalePreview(r.need("id")))) }
        "players" -> playerList()
        "player" -> playerPage(r.need("id"))
        "log" -> logPage(r.get["player"])
        "scores" -> boards.ask(buildJsonObject { put("t", "boards") })
        else -> throw Denied(404, "Unknown request")
    }

    private fun overview(): JsonObject {
        val (online, total) = onLoop { hub.online() to players.size }
        val parties = onLoop { hub.partyCount }
        val all = worlds?.overview()
        val os = ManagementFactory.getOperatingSystemMXBean()
        val rt = Runtime.getRuntime()
        return buildJsonObject {
            put("now", now())
            put("startedMs", startedMs)
            put("players", total)
            put("parties", parties)
            put("reports", worlds?.openReports() ?: 0)
            put("online", each(online.sortedBy { it.since }) {
                put("id", it.playerId); put("name", it.name); put("since", it.since); put("world", it.worldId); put("party", it.party)
            })
            put("days", each(metrics.days(60)) { (day, d) ->
                put("day", day); put("players", d.players); put("newPlayers", d.newPlayers); put("sessions", d.sessions); put("playMs", d.playMs)
                put("raids", d.raids); put("raidsWon", d.raidsWon); put("coopBattles", d.coopBattles); put("peak", d.peak)
                put("sieges", d.sieges); put("siegesWon", d.siegesWon); put("camps", d.camps); put("campsWon", d.campsWon); put("watched", d.watched)
                put("blows", d.blows); put("beasts", d.beasts)
                put("messages", d.messages); put("reports", d.reports)
                put("hunts", d.hunts); put("finds", d.finds); put("forged", d.forged); put("broken", d.broken)
                put("blessed", d.blessed); put("charged", d.charged); put("fused", d.fused); put("fueled", d.fueled); put("lured", d.lured); put("charms", d.charms)
                put("trades", d.trades); put("tradeCoins", d.tradeCoins); put("tradeFees", d.tradeFees)
            })
            put("hours", each(metrics.hours(72)) { (ms, n) -> put("ms", ms); put("players", n) })
            put("worlds", each(all?.worlds.orEmpty()) { world(it) })
            put("damaged", each(all?.damaged.orEmpty().entries) { put("id", it.key); put("why", it.value) })
            put("system", buildJsonObject {
                put("memoryUsed", rt.totalMemory() - rt.freeMemory())
                put("memoryMax", rt.maxMemory())
                put("diskFree", state.absoluteFile.usableSpace)
                put("diskTotal", state.absoluteFile.totalSpace)
                put("load", os.systemLoadAverage)
                put("processors", os.availableProcessors)
                put("java", System.getProperty("java.version"))
                put("rules", CityRules.VERSION)
            })
        }
    }

    private fun JsonObjectBuilder.world(w: WorldService.World) {
        val m = w.meta
        put("id", w.id); put("name", m.name); put("phase", m.phase.name); put("startMs", m.startMs); put("endedMs", m.endedMs)
        put("day", WorldTime.day(m.startMs, if (m.endedMs > 0) m.endedMs else now()))
        put("players", w.players); put("maxPlayers", m.maxPlayers); put("open", m.open); put("message", m.message)
        put("rules", json.encodeToJsonElement(m.rules)); put("ais", w.ai); put("ai", json.encodeToJsonElement(m.ai))
    }

    private fun worldList(): JsonObject {
        val all = world().overview()
        return buildJsonObject {
            put("now", now())
            put("worlds", each(all.worlds) { world(it) })
            put("damaged", each(all.damaged.entries) { put("id", it.key); put("why", it.value) })
            put("archived", each(all.archived) { put("key", it.key); put("id", it.id); put("sinceMs", it.sinceMs) })
            put("defaults", json.encodeToJsonElement(WorldRules()))
            put("aiDefaults", json.encodeToJsonElement(AiRules()))
        }
    }

    private fun worldPage(id: String): JsonObject {
        val w = world().overview().worlds.firstOrNull { it.id == id } ?: throw Refusal("There is no world $id")
        val ranking = world().ranking(id)
        val known = onLoop { ranking.associate { it.owner to players.get(it.owner) } }
        val online = onLoop { hub.online().mapTo(HashSet()) { it.playerId } }
        return buildJsonObject {
            put("now", now())
            put("world", buildJsonObject { world(w) })
            w.meta.finale?.let { put("finale", json.encodeToJsonElement(it)) }
            put("alliances", each(world().allianceCards(id)) {
                put("id", it.id); put("name", it.name); put("tag", it.tag); put("motto", it.motto); put("leader", it.leader)
                put("members", it.members); put("strength", it.strength); put("open", it.open)
            })
            put("beasts", each(world().beasts(id)) { card ->
                val b = card.beast
                put("province", card.province); put("kind", b.kind.label); put("level", b.level); put("there", b.there); put("backMs", b.backMs); put("leavesMs", b.leavesMs)
                put("fellMs", b.fellMs); put("life", card.life); put("full", b.kind.life); put("rageMs", b.rageMs.takeIf { b.raging(now()) })
                put("hunters", each(card.hunters) { (name, points) -> put("name", name); put("points", points) })
            })
            put("beastKinds", each(BossKind.entries) { put("id", it.name); put("label", it.label); put("armies", it.armies) })
            put("ranking", each(ranking) { a ->
                val c = a.city
                val p = known[a.owner]
                put("id", p?.id ?: a.owner.takeIf { a.ai != null }); put("ai", a.ai?.level?.name); put("name", p?.shownName ?: a.name); put("hidden", a.hidden); put("suspicious", a.suspicious)
                put("keep", c.keepLevel); put("era", c.era.label); put("wave", c.wave); put("coins", c.coins)
                put("works", c.works); put("ark", c.ark); put("progress", SeasonRules.progress(c))
                put("buildings", c.structures.count { it.defId != "wall" }); put("soldiers", c.troops.size + (c.march?.troops?.size ?: 0))
                put("raidsWon", c.heroRaidsWon()); put("raidsLost", c.deeds.raidsLost); put("kills", c.deeds.kills)
                put("daysActive", c.deeds.daysActive); put("joinedMs", c.deeds.joinedMs)
                put("strength", SiegeRules.strength(c)); put("marchTo", c.march?.takeIf { !it.returning }?.name); put("siegesWon", c.deeds.siegesWon); put("siegesLost", c.deeds.siegesLost)
                put("defended", c.deeds.defended); put("sacked", c.deeds.sacked); put("shieldMs", c.shieldMs)
                put("tag", a.bond?.let { w.meta.alliances[it.id]?.tag })
                put("lastSeen", p?.lastSeen); put("banned", p?.ban?.active(now()) == true); put("online", p?.id in online)
            })
        }
    }

    private fun marketPage(id: String): JsonObject {
        val name = worldName(id)
        val page = world().marketPage(id)
        val known = onLoop { (page.stalls.map { it.owner } + page.deals.map { it.owner }).toSet().associateWith { players.get(it)?.id } }
        return buildJsonObject {
            put("now", now())
            put("name", name)
            put("stalls", each(page.stalls) {
                put("id", it.stall.id); put("item", ItemRules.label(it.stall.kind)); put("coins", it.stall.coins); put("wants", it.stall.wants?.let(ItemRules::label))
                put("bids", it.stall.bids); put("sinceMs", it.sinceMs); put("name", it.seller); put("ai", it.ai); put("playerId", known[it.owner] ?: it.owner.takeIf { _ -> it.ai })
            })
            put("deals", each(page.deals) {
                put("ms", it.trade.ms); put("item", ItemRules.label(it.trade.kind)); put("coins", it.trade.coins); put("fee", it.trade.fee)
                put("items", it.trade.items.joinToString(", ", transform = ItemRules::label)); put("name", it.seller); put("buyer", it.trade.name)
                put("playerId", known[it.owner] ?: it.owner.takeIf { o -> o.startsWith(AI) })
            })
        }
    }

    /** The open rooms of a world, and everything that was reported. Private lines are only here if somebody reported them. */
    private fun chatPage(id: String): JsonObject {
        val all = world().overview().worlds
        val page = world().talkPage(id)
        val owners = (page.lines.map { it.owner } + page.reports.flatMap { r -> r.by.keys + r.line.owner + r.line.to + r.before.map { it.owner } }).toSet()
        val known = onLoop { owners.associateWith { players.get(it) } }
        fun JsonObjectBuilder.line(l: Talk.Line) {
            put("id", l.id); put("ms", l.ms); put("name", l.name); put("tag", l.tag); put("text", l.text); put("room", l.room.name); put("voice", l.voice.name); put("gone", l.gone)
            put("playerId", known[l.owner]?.id); put("muted", known[l.owner]?.mute?.active(now()) == true); put("to", l.toName)
            put("alliance", if (l.room == ChatRoom.ALLIANCE) page.alliances[l.alliance] ?: l.alliance else null)
        }
        return buildJsonObject {
            put("now", now())
            put("id", id)
            put("worlds", each(all) { put("id", it.id); put("name", it.meta.name) })
            put("lines", each(page.lines) { line(it) })
            put("reports", each(page.reports) { r ->
                put("id", r.id); put("ms", r.ms); put("world", r.world); put("worldName", all.firstOrNull { it.id == r.world }?.meta?.name ?: "#" + r.world)
                put("reason", r.reason); put("verdict", r.verdict); put("by", r.by.values.joinToString(", ")); put("count", r.by.size)
                put("line", buildJsonObject { line(r.line) }); put("before", each(r.before) { line(it) })
            })
            put("words", list(page.words.map { JsonPrimitive(it) }))
        }
    }

    private fun com.marian1x.agesofsiege.core.CityState.heroRaidsWon() = maxOf(deeds.raidsWon, wave - 1)

    private fun JsonObjectBuilder.record(p: PlayerRecord) {
        put("id", p.id); put("name", p.shownName); put("phoneName", p.name); put("alias", p.alias)
        put("firstSeen", p.firstSeen); put("lastSeen", p.lastSeen); put("sessions", p.sessions); put("playMs", p.playMs)
        put("warnings", p.warnings); put("note", p.note); put("unread", p.notices.size)
        put("ban", p.ban?.takeIf { it.active(now()) }?.let { json.encodeToJsonElement(it) } ?: JsonNull)
        put("mute", p.mute?.takeIf { it.active(now()) }?.let { json.encodeToJsonElement(it) } ?: JsonNull)
        put("card", p.card?.let { json.encodeToJsonElement(it) } ?: JsonNull)
    }

    private fun playerList(): JsonObject {
        val all = onLoop { players.all.entries.map { it.key to it.value } }
        val online = onLoop { hub.online().mapTo(HashSet()) { it.playerId } }
        val briefs = worlds?.briefs().orEmpty()
        return buildJsonObject {
            put("now", now())
            put("players", each(all) { (owner, p) ->
                record(p)
                put("online", p.id in online)
                val cities = briefs[owner].orEmpty()
                put("keep", cities.maxOfOrNull { it.keep } ?: 0)
                put("wave", cities.maxOfOrNull { it.wave } ?: 0)
                put("suspicious", cities.sumOf { it.suspicious })
                put("worlds", list(cities.map { JsonPrimitive(it.worldId) }))
            })
        }
    }

    private fun playerPage(id: String): JsonObject {
        val record = if (id.startsWith(AI)) null else player(id).record
        val owner = if (record == null) id else player(id).owner
        val online = onLoop { hub.online().firstOrNull { it.playerId == id } }
        val cities = worlds?.citiesOf(owner).orEmpty()
        if (record == null && cities.isEmpty()) throw Refusal("This AI ruler has left the world")
        return buildJsonObject {
            put("now", now())
            put("player", buildJsonObject {
                if (record == null) {
                    put("id", id); put("name", cities.first().second.name); put("ai", true)
                } else {
                    record(record)
                    put("online", online != null)
                    put("onlineSince", online?.since)
                    put("refused", worlds?.refusedOrders(owner) ?: 0)
                    put("letters", json.encodeToJsonElement(record.notices))
                }
            })
            put("cities", each(cities) { (w, a) ->
                put("worldId", w.id); put("worldName", w.meta.name); put("phase", w.meta.phase.name)
                put("hidden", a.hidden); put("suspicious", a.suspicious)
                a.bond?.let { b -> w.meta.alliances[b.id]?.let { put("alliance", "${it.name} [${it.tag}], ${b.rank.label.lowercase()}") } }
                val c = a.city
                put("gold", c.resources.gold); put("wood", c.resources.wood); put("stone", c.resources.stone); put("coins", c.coins)
                put("keep", c.keepLevel); put("era", c.era.name); put("wave", c.wave)
                put("works", c.works); put("ark", c.ark); put("workEnds", c.work?.endsMs); put("work", if (c.work == null) null else SeasonRules.next(c)?.name)
                put("event", c.event?.label); put("points", c.fest.points)
                put("storage", CityRules.storage(c)); put("income", json.encodeToJsonElement(CityRules.perHour(c)))
                put("raidSince", c.raid?.startMs); put("deeds", json.encodeToJsonElement(c.deeds))
                put("siegeSince", c.siege?.startMs); put("siegeOf", c.siege?.name); put("shieldMs", c.shieldMs); put("strength", SiegeRules.strength(c))
                c.march?.let { m ->
                    put("marchTo", m.name); put("marchSoldiers", m.troops.size); put("marchArrives", m.arriveMs); put("marchHome", m.homeMs)
                }
                put("ai", a.ai?.level?.name); put("nextVisit", a.ai?.nextMs)
                put("sieges", each(c.log.take(20)) { e ->
                    put("ms", e.ms); put("name", e.name); put("attack", e.attack); put("won", e.won); put("damage", e.damage); put("ai", e.ai); put("broken", e.broken)
                    put("gold", e.loot.gold); put("wood", e.loot.wood); put("stone", e.loot.stone); put("soldiersLost", e.soldiersLost)
                })
                put("items", each(a.items.sortedBy { it.kind }) { i ->
                    put("id", i.id); put("name", ItemRules.label(i.kind)); put("source", i.source.name); put("place", i.place.name); put("bornMs", i.bornMs)
                })
                put("armor", c.armor); put("keepGem", c.keepGem); put("keepArchers", c.keepArchers); put("keepCannons", c.keepCannons)
                put("charges", c.charges); put("fuel", c.fuel)
                put("blessings", each(c.blessings.filter { it.endsMs > c.updatedMs }) { put("name", it.kind.label); put("endsMs", it.endsMs) })
                put("skin", c.keepSkin?.let { ItemRules.label(it) })
                put("troops", each(c.troops.groupBy { it.defId }.entries) { put("name", Content.unit(it.key).name); put("count", it.value.size) })
                put("structures", each(c.structures.filter { it.defId != "wall" }) { s ->
                    put("x", s.x); put("y", s.y); put("level", s.level); put("kills", s.kills)
                    put("name", EvolutionContent.structureName(c.era, s.defId)); put("max", highest(s.defId)); put("power", s.power); put("haste", s.haste)
                })
                put("walls", c.structures.count { it.defId == "wall" })
                put("jobs", each(c.jobs) { j ->
                    put("what", if (j.isKeep) "Keep" else c.structures.firstOrNull { it.x == j.x && it.y == j.y }?.let { EvolutionContent.structureName(c.era, it.defId) })
                    put("level", j.level); put("endsMs", j.endsMs)
                })
            })
            put("log", logEntries(log.latest(40, id)))
            put("eras", each(Era.entries) { put("id", it.name); put("label", it.label) })
            put("maxKeep", CityRules.MAX_KEEP); put("maxWorks", SeasonRules.WORKS - 1); put("maxArk", SeasonRules.ARK_STAGES)
            put("kinds", each(ItemRules.kinds) { put("id", it); put("label", ItemRules.label(it)) })
        }
    }

    private fun highest(defId: String) = 1 + if (Content.isTower(defId)) Content.tower(defId).upgradeCosts.size else Content.building(defId).upgradeCosts.size

    private fun logPage(playerId: String?) = buildJsonObject {
        put("now", now())
        put("log", logEntries(log.latest(300, playerId)))
    }

    private fun logEntries(entries: List<AdminLog.Entry>): JsonArray {
        val undone = log.undone()
        return each(entries) {
            put("id", it.id); put("ms", it.ms); put("action", it.action); put("text", it.text); put("playerId", it.playerId); put("worldId", it.worldId)
            put("canUndo", it.undo != null && it.id !in undone)
            put("undone", it.id in undone)
        }
    }

    // ------------------------------------------------------------ changing

    private fun write(call: String, r: Request): JsonObject? {
        when (call) {
            "password" -> {
                auth.change(r.session!!, (r.body["old"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (r.body["new"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                log.add("password", "Changed the password of this page")
            }
            "world/create" -> return createWorld(r)
            "world/configure" -> configureWorld(r)
            "world/gift" -> giftWorld(r)
            "world/end" -> endWorld(r)
            "world/reopen" -> {
                val id = r.need("id")
                world().reopen(id)
                log.add("reopen", "Reopened the season of ${worldName(id)}", worldId = id)
            }
            "world/archive" -> {
                val id = r.need("id")
                val name = worldName(id)
                confirmed(r, name)
                world().archive(id)
                log.add("archive", "Moved world $id ($name) to the archive", worldId = id)
            }
            "world/restore" -> {
                val id = world().restore(r.need("key"))
                log.add("restore", "Brought world $id (${worldName(id)}) back from the archive", worldId = id)
            }
            "message" -> messageAll(r)
            "player/ban" -> ban(r)
            "player/unban" -> {
                val p = player(r.need("id"))
                onLoop { players.update(p.owner) { it.copy(ban = null) }; players.saveIfDirty() }
                log.add("unban", "Lifted the ban of ${p.record.shownName}", p.record.id)
            }
            "player/mute" -> {
                val p = player(r.need("id"))
                val reason = r.need("reason")
                val hours = r.long("hours") ?: 24L
                if (hours !in 0..24 * 3650) throw Refusal("That is not a sensible time")
                onLoop { players.update(p.owner) { it.copy(mute = Ban(reason, now(), if (hours == 0L) 0 else now() + hours * 3_600_000)) } }
                val span = if (hours == 0L) "for good" else if (hours % 24 == 0L) "for ${hours / 24} ${if (hours == 24L) "day" else "days"}" else "for $hours ${if (hours == 1L) "hour" else "hours"}"
                letter(p.owner, NoticeKind.PENALTY, "You can't write in the chat $span.\n$reason")
                log.add("mute", "${p.record.shownName} can't write in the chat $span: $reason", p.record.id)
            }
            "player/unmute" -> {
                val p = player(r.need("id"))
                onLoop { players.update(p.owner) { it.copy(mute = null) }; players.saveIfDirty() }
                log.add("unmute", "${p.record.shownName} may write in the chat again", p.record.id)
            }
            "chat/line" -> {
                val id = r.need("world")
                val gone = r.flag("gone") ?: true
                val l = world().moderate(id, r.long("line") ?: throw Refusal("\"line\" is missing"), gone)
                log.add("chat", "${if (gone) "Removed" else "Put back"} a line of ${l.name} in ${worldName(id)}: ${l.text}", onLoop { players.get(l.owner)?.id }.orEmpty(), id)
            }
            "chat/report" -> {
                val remove = r.flag("remove") ?: throw Refusal("\"remove\" is missing")
                val e = world().decide(r.long("report") ?: throw Refusal("\"report\" is missing"), remove)
                log.add("report", "${if (remove) "Removed what was reported" else "Nothing wrong with what was reported"}: ${e.line.name}: ${e.line.text}", onLoop { players.get(e.line.owner)?.id }.orEmpty(), e.world)
            }
            "chat/words" -> {
                val words = r.text("words", 20_000).lines().map { it.trim() }.filter { it.isNotEmpty() }
                world().setWords(words)
                log.add("words", "The word list has ${words.size} words of its own now")
            }
            "chat/say" -> {
                val id = r.need("world")
                val text = r.need("text", 200)
                world().speak(id, text)
                log.add("chat", "Said in the chat of ${worldName(id)}: $text", worldId = id)
            }
            "alliance/rename" -> {
                val id = r.need("world")
                val name = world().renameAlliance(id, r.need("alliance"), r.need("name"), r.need("tag"), r.text("motto"))
                log.add("alliance", "Changed the name or the motto of the alliance $name in ${worldName(id)}", worldId = id)
            }
            "beast/send" -> {
                val id = r.need("world")
                val kind = BossKind.entries.firstOrNull { it.name == r.need("kind") } ?: throw Refusal("Unknown beast")
                val n = r.int("province") ?: throw Refusal("Which province?")
                val b = world().sendBeast(id, n - 1, kind, r.int("level") ?: throw Refusal("Which level?"))
                log.add("beast", "Sent a ${kind.label} of level ${b.level} to province $n of ${worldName(id)}", worldId = id)
            }
            "beast/remove" -> {
                val id = r.need("world")
                val n = r.int("province") ?: throw Refusal("Which province?")
                val b = world().removeBeast(id, n - 1)
                log.add("beast", "Took the ${b.kind.label} away from province $n of ${worldName(id)}", worldId = id)
            }
            "alliance/dissolve" -> {
                val id = r.need("world")
                val a = world().allianceCards(id).firstOrNull { it.id == r.need("alliance") } ?: throw Refusal("This alliance is gone")
                confirmed(r, a.name)
                world().dissolveAlliance(id, a.id)
                log.add("alliance", "Dissolved the alliance ${a.name} in ${worldName(id)}", worldId = id)
            }
            "player/letter" -> {
                val p = player(r.need("id"))
                val kind = NoticeKind.entries.firstOrNull { it.name == r.text("kind") } ?: NoticeKind.NEWS
                val text = r.need("text")
                letter(p.owner, kind, text)
                log.add(if (kind == NoticeKind.WARNING) "warning" else "letter", "To ${p.record.shownName}: $text", p.record.id)
            }
            "player/note" -> {
                val p = player(r.need("id"))
                onLoop { players.update(p.owner) { it.copy(note = r.text("note", 2000)) }; players.saveIfDirty() }
            }
            "player/rename" -> {
                val p = player(r.need("id"))
                val alias = r.text("name", 18)
                onLoop {
                    players.update(p.owner) { it.copy(alias = alias) }
                    players.saveIfDirty()
                    hub.renamed(p.owner, alias.ifBlank { p.record.name })
                }
                worlds?.citiesOf(p.owner).orEmpty().forEach { (w, _) -> world().edit(w.id, p.owner, false) { it.copy(name = alias.ifBlank { p.record.name }) } }
                log.add("rename", if (alias.isBlank()) "${p.record.shownName} may use their own name again" else "${p.record.shownName} is now called $alias", p.record.id)
            }
            "player/kick" -> {
                val p = player(r.need("id"))
                if (!onLoop { hub.kick(p.owner) }) throw Refusal("${p.record.shownName} is not online")
                log.add("kick", "Disconnected ${p.record.shownName}", p.record.id)
            }
            "player/delete" -> {
                val p = player(r.need("id"))
                confirmed(r, p.record.shownName)
                worlds?.forget(p.owner)
                onLoop { hub.kick(p.owner); players.forget(p.owner); players.saveIfDirty() }
                log.add("delete", "Deleted player ${p.record.id} with all cities")
            }
            "city/set" -> setCity(r)
            "city/grant" -> grant(r)
            "city/structure" -> structure(r)
            "city/item" -> item(r)
            "city/finish" -> changeCity(r, "finish", "finished all building work of", calm = true) { it.copy(city = CityRules.finishWork(it.city)) }
            "city/finishwork" -> changeCity(r, "finish", "finished the great work of", calm = true) { it.copy(city = CityRules.finishStudy(it.city) ?: throw Refusal("No great work is going on")) }
            "city/endraid" -> changeCity(r, "endraid", "ended the raid of", calm = false) {
                if (it.city.raid == null) throw Refusal("There is no raid")
                it.copy(city = it.city.copy(raid = null))
            }
            "city/endsiege" -> changeCity(r, "endsiege", "called off the siege of", calm = false) {
                if (it.city.siege == null) throw Refusal("There is no siege")
                it.copy(city = it.city.copy(siege = null))
            }
            "city/marchhome" -> changeCity(r, "march", "brought home the army of", calm = false) {
                if (it.city.march == null) throw Refusal("The army is at home")
                if (it.city.siege != null) throw Refusal("Call off the siege first")
                it.copy(city = com.marian1x.agesofsiege.core.MarchRules.home(it.city))
            }
            "city/shield" -> {
                val hours = r.int("hours")?.takeIf { it in 0..24 * 90 } ?: throw Refusal("Use 0 to 2160 hours")
                changeCity(r, "shield", if (hours == 0) "took the shield from" else "gave a shield to", calm = false, detail = if (hours == 0) "" else "$hours hours") {
                    it.copy(city = it.city.copy(shieldMs = if (hours == 0) 0L else it.city.updatedMs + hours * CityRules.HOUR_MS))
                }
            }
            "city/ai" -> {
                val level = AiLevel.entries.firstOrNull { it.name == r.text("level") } ?: throw Refusal("Unknown level")
                changeCity(r, "ai", "changed the AI", calm = false, detail = level.name.lowercase()) { a -> a.copy(ai = (a.ai ?: throw Refusal("This is a real player")).copy(level = level)) }
            }
            "city/reset" -> {
                confirmed(r, ruler(r).name)
                changeCity(r, "reset", "gave a new, empty city to", calm = false) { world().fresh(r.need("world"), it) }
            }
            "city/hide" -> {
                val hide = r.flag("hidden") ?: throw Refusal("\"hidden\" is missing")
                changeCity(r, "hide", if (hide) "took out of the ranking:" else "put back into the ranking:", calm = false) { it.copy(hidden = hide) }
            }
            "city/remove" -> {
                val p = ruler(r)
                confirmed(r, p.name)
                val id = r.need("world")
                world().remove(id, p.owner)
                log.add("remove", "Removed the city of ${p.name} from ${worldName(id)}", p.id, id)
            }
            "market/close" -> {
                val id = r.need("world")
                val a = world().takeDown(id, r.long("stall") ?: throw Refusal("\"stall\" is missing"))
                log.add("market", "Took something of ${a.name} off the market of ${worldName(id)}", onLoop { players.get(a.owner)?.id } ?: a.owner.takeIf { it.startsWith(AI) }.orEmpty(), id)
            }
            "log/undo" -> undo(r)
            "scores/remove" -> {
                val board = r.need("board")
                val name = r.need("name")
                val out = boards.ask(buildJsonObject { put("t", "remove"); put("board", board); put("name", name) })
                if (out["t"]?.jsonPrimitive?.contentOrNull != "ok") throw Refusal("That score is not there any more")
                log.add("score", "Removed the score of $name from $board")
            }
            else -> throw Denied(404, "Unknown request")
        }
        return null
    }

    /** Things that can't be taken back need the name typed in. */
    private fun confirmed(r: Request, name: String) {
        if (r.text("confirm") != name) throw Refusal("Type \"$name\" to confirm")
    }

    private fun worldName(id: String): String = world().overview().worlds.firstOrNull { it.id == id }?.meta?.name ?: throw Refusal("There is no world $id")

    private fun rules(r: Request): WorldRules? = (r.body["rules"] as? JsonObject)?.let {
        runCatching { json.decodeFromJsonElement<WorldRules>(it) }.getOrElse { throw Refusal("A rule is not a whole number") }
    }

    private fun aiRules(r: Request): AiRules? = (r.body["ai"] as? JsonObject)?.let {
        runCatching { json.decodeFromJsonElement<AiRules>(it) }.getOrElse { throw Refusal("The settings of the AI rulers can't be read") }
    }

    private fun createWorld(r: Request): JsonObject {
        val name = r.need("name", 24)
        val id = world().create(name, r.long("startMs") ?: 0L, r.text("message"), r.int("maxPlayers") ?: 1000, rules(r) ?: WorldRules(), aiRules(r) ?: AiRules())
        log.add("create", "Created world $id ($name)", worldId = id)
        return buildJsonObject { put("id", id) }
    }

    private fun configureWorld(r: Request) {
        val id = r.need("id")
        val phase = r.text("phase").takeIf { it.isNotEmpty() }?.let { p -> WorldPhase.entries.firstOrNull { it.name == p && it != WorldPhase.ENDED } ?: throw Refusal("Unknown state") }
        val rules = rules(r)
        val ai = aiRules(r)
        lateinit var before: WorldMeta
        val after = world().configure(id) { m ->
            before = m
            if (m.phase == WorldPhase.ENDED) throw Refusal("This season is over")
            m.copy(
                name = r.text("name", 24).ifEmpty { m.name },
                message = if ("message" in r.body) r.text("message") else m.message,
                phase = phase ?: m.phase,
                open = r.flag("open") ?: m.open,
                maxPlayers = r.int("maxPlayers") ?: m.maxPlayers,
                startMs = r.long("startMs")?.takeIf { it > 0 } ?: m.startMs,
                rules = rules ?: m.rules,
                ai = ai ?: m.ai,
            )
        }
        val changes = changes(json.encodeToJsonElement(before).jsonObject, json.encodeToJsonElement(after).jsonObject)
        if (changes.isNotEmpty()) log.add("configure", "${after.name}: ${changes.joinToString(", ")}".take(600), worldId = id)
    }

    private fun changes(old: JsonObject, new: JsonObject): List<String> = new.entries.flatMap { (k, v) ->
        val o = old[k]
        when {
            o == v -> emptyList()
            v is JsonObject && o is JsonObject -> changes(o, v)
            else -> listOf("$k $o \u2192 $v")
        }
    }

    private class Amounts(val gold: Int, val wood: Int, val stone: Int, val coins: Long) {
        val empty get() = gold == 0 && wood == 0 && stone == 0 && coins == 0L
        fun text() = listOf(gold to "gold", wood to "wood", stone to "stone", coins to "coins").filter { it.first.toLong() != 0L }.joinToString(", ") { "${it.first} ${it.second}" }
    }

    private fun amounts(r: Request): Amounts {
        fun n(key: String) = (r.long(key) ?: 0L).also { if (it !in 0..1_000_000) throw Refusal("Use amounts from 0 to 1,000,000") }
        return Amounts(n("gold").toInt(), n("wood").toInt(), n("stone").toInt(), n("coins")).also { if (it.empty) throw Refusal("Nothing to give or take") }
    }

    private fun giftWorld(r: Request) {
        val id = r.need("id")
        val a = amounts(r)
        val text = r.text("text")
        val owners = world().editAll(id) { it.copy(city = CityRules.grant(it.city, a.gold, a.wood, a.stone, a.coins)) }
        onLoop { for (o in owners) { players.notify(o, NoticeKind.GIFT, giftText(a, text)); hub.deliver(o) }; players.saveIfDirty() }
        log.add("gift", "Gave ${a.text()} to all ${owners.size} rulers of ${worldName(id)}. $text".trim(), worldId = id)
    }

    private fun giftText(a: Amounts, text: String) = (if (text.isEmpty()) "" else "$text\n") + "You received ${a.text()}."

    private fun endWorld(r: Request) {
        val id = r.need("id")
        confirmed(r, worldName(id))
        val draft = world().finalePreview(id)
        val texts = (r.body["finale"] as? JsonObject)?.let { runCatching { json.decodeFromJsonElement<SeasonFinale>(it) }.getOrElse { throw Refusal("The story can't be read") } }
        fun tidy(h: HeroStory) = h.copy(
            title = h.title.trim().take(80), paragraphs = h.paragraphs.map { it.trim().take(1200) }.filter { it.isNotEmpty() }.take(8), facts = h.facts.take(6),
        )
        // The keeper may rewrite every word, but the numbers of the season stay what they are.
        val finale = if (texts == null) draft else draft.copy(
            heroes = draft.heroes.map { h -> texts.heroes.firstOrNull { it.rank == h.rank && it.name == h.name }?.let { tidy(it).copy(facts = h.facts) } ?: h },
            farewell = texts.farewell.trim().take(1200),
        )
        world().end(id, finale)
        log.add("end", "Ended the season of ${finale.world} after ${finale.days} days. Winner: ${finale.heroes.firstOrNull()?.name}", worldId = id)
    }

    private fun messageAll(r: Request) {
        val text = r.need("text")
        val worldId = r.text("world")
        val inWorld = if (worldId.isEmpty()) null else world().ranking(worldId).mapTo(HashSet()) { it.owner }
        val n = onLoop {
            val owners = players.all.keys.filter { inWorld == null || it in inWorld }
            for (o in owners) { players.notify(o, NoticeKind.NEWS, text); hub.deliver(o) }
            players.saveIfDirty()
            owners.size
        }
        log.add("message", "To $n players${if (worldId.isEmpty()) "" else " of ${worldName(worldId)}"}: $text", worldId = worldId)
    }

    private fun ban(r: Request) {
        val p = player(r.need("id"))
        val reason = r.need("reason")
        val hours = r.long("hours") ?: 0L
        if (hours !in 0..24 * 3650) throw Refusal("That is not a sensible time")
        onLoop {
            players.update(p.owner) { it.copy(ban = Ban(reason, now(), if (hours == 0L) 0 else now() + hours * 3_600_000)) }
            players.saveIfDirty()
            hub.kick(p.owner)
        }
        log.add("ban", "Banned ${p.record.shownName} ${if (hours == 0L) "for good" else "for $hours hours"}: $reason", p.record.id)
    }

    private fun changeCity(r: Request, action: String, what: String, calm: Boolean, detail: String = "", undoable: Boolean = true, change: (Account) -> Account) {
        val p = ruler(r)
        val id = r.need("world")
        val edit = world().edit(id, p.owner, calm, change)
        log.add(action, "${what.replaceFirstChar { it.uppercase() }} ${p.name} in ${worldName(id)}${if (detail.isEmpty()) "" else ": $detail"}", p.id, id, undo = edit.before.city.takeIf { undoable })
    }

    private fun setCity(r: Request) {
        val era = r.text("era").takeIf { it.isNotEmpty() }?.let { e -> Era.entries.firstOrNull { it.name == e } ?: throw Refusal("Unknown age") }
        val keep = r.int("keep")?.also { if (it !in 1..CityRules.MAX_KEEP) throw Refusal("The Keep has levels 1 to ${CityRules.MAX_KEEP}") }
        val wave = r.int("wave")?.also { if (it !in 1..10_000) throw Refusal("Raids go from 1 to 10,000") }
        fun amount(key: String) = r.long(key)?.also { if (it !in 0..100_000_000) throw Refusal("\"$key\" is out of range") }
        val gold = amount("gold"); val wood = amount("wood"); val stone = amount("stone"); val coins = amount("coins")
        fun step(key: String, max: Int) = r.int(key)?.also { if (it !in 0..max) throw Refusal("\"$key\" goes from 0 to $max") }
        val armor = step("armor", ItemRules.MAX_STEP); val gem = step("keepGem", ItemRules.MAX_STEP)
        val works = step("works", SeasonRules.WORKS - 1); val ark = step("ark", SeasonRules.ARK_STAGES)
        val archers = step("keepArchers", KeepWork.MAX); val cannons = step("keepCannons", KeepWork.MAX)
        val charges = step("charges", BurnRules.MOST_CHARGES); val fuel = step("fuel", 1000)
        val detail = listOf("charges of the Keep" to charges, "Ark fuel" to fuel, "army jewels" to armor, "Keep jewels" to gem, "Keep archers" to archers, "Keep cannons" to cannons, "gold" to gold, "wood" to wood, "stone" to stone, "coins" to coins, "Keep" to keep, "next raid" to wave, "age" to era?.label, "great works" to works, "Ark stages" to ark)
            .filter { it.second != null }.joinToString(", ") { "${it.first} ${it.second}" }
        if (detail.isEmpty()) throw Refusal("Nothing was changed")
        changeCity(r, "edit", "changed the city of", calm = listOf(keep, wave, era, armor, gem, archers, cannons, works, ark, charges, fuel).any { it != null }, detail = detail) { a ->
            val c = a.city
            a.copy(city = c.copy(
                gold = gold?.let { it * CityRules.HOUR_MS } ?: c.gold, wood = wood?.let { it * CityRules.HOUR_MS } ?: c.wood,
                stone = stone?.let { it * CityRules.HOUR_MS } ?: c.stone, coins = coins ?: c.coins,
                keepLevel = keep ?: c.keepLevel, wave = wave ?: c.wave, era = era ?: c.era,
                // Works belong to their age, and the Ark to the last one.
                works = if ((era ?: c.era) == Era.CYBERPUNK) 0 else works ?: if (era != null && era != c.era) 0 else c.works,
                ark = if ((era ?: c.era) != Era.CYBERPUNK) 0 else ark ?: c.ark,
                work = c.work.takeIf { era == null && works == null && ark == null },
                armor = armor ?: c.armor, keepGem = gem ?: c.keepGem, keepArchers = archers ?: c.keepArchers, keepCannons = cannons ?: c.keepCannons,
                charges = charges ?: c.charges, fuel = fuel ?: c.fuel,
                // Work on a Keep whose level was just decided would only confuse it.
                jobs = if (keep == null || keep == c.keepLevel) c.jobs else c.jobs.filter { !it.isKeep },
            ))
        }
    }

    private fun grant(r: Request) {
        val a = amounts(r)
        val fine = r.flag("fine") == true
        val text = r.text("text")
        if (fine && text.isEmpty()) throw Refusal("Tell the player what the penalty is for")
        val sign = if (fine) -1 else 1
        changeCity(r, if (fine) "fine" else "gift", if (fine) "fined" else "gave a gift to", calm = false, detail = "${a.text()}. $text".trim()) {
            it.copy(city = CityRules.grant(it.city, sign * a.gold, sign * a.wood, sign * a.stone, sign * a.coins))
        }
        ruler(r).record ?: return
        letter(player(r.need("id")).owner, if (fine) NoticeKind.PENALTY else NoticeKind.GIFT, if (fine) "$text\nYou were fined ${a.text()}." else giftText(a, text))
    }

    private fun structure(r: Request) {
        val x = r.int("x") ?: throw Refusal("\"x\" is missing")
        val y = r.int("y") ?: throw Refusal("\"y\" is missing")
        val level = r.int("level") ?: throw Refusal("\"level\" is missing")
        changeCity(r, "building", if (level == 0) "removed a building of" else "changed a building of", calm = true, detail = "at $x, $y" + if (level > 0) " to level $level" else "") { a ->
            val s = a.city.structures.firstOrNull { it.x == x && it.y == y } ?: throw Refusal("Nothing stands there any more")
            if (level !in 0..highest(s.defId)) throw Refusal("This building has levels 1 to ${highest(s.defId)}")
            a.copy(city = a.city.copy(
                structures = if (level == 0) a.city.structures - s else a.city.structures.map { if (it === s) it.copy(level = level) else it },
                jobs = a.city.jobs.filter { it.x != x || it.y != y },
            ))
        }
    }

    /** Gives new items, or takes one away. */
    private fun item(r: Request) {
        val itemId = r.long("item")
        if (itemId != null) {
            var name = ""
            // The log is written after the change, so it knows the name.
            val p = ruler(r)
            val id = r.need("world")
            world().edit(id, p.owner, calm = true) { a ->
                val item = a.items.firstOrNull { it.id == itemId } ?: throw Refusal("This item is not there any more")
                name = ItemRules.label(item.kind)
                a.copy(items = a.items - item)
            }
            log.add("item", "Took $name from ${p.name} in ${worldName(id)}", p.id, id)
            return
        }
        val kind = r.need("kind").also { if (!ItemRules.known(it)) throw Refusal("Unknown item") }
        val count = (r.int("count") ?: 1).also { if (it !in 1..50) throw Refusal("Give 1 to 50 at once") }
        val text = r.text("text")
        changeCity(r, "item", "gave items to", calm = false, detail = "$count x ${ItemRules.label(kind)}. $text".trim(), undoable = false) { a ->
            var items = a.items
            repeat(count) { items = ItemRules.received(a.city, items, Item(world().itemId(), kind, ItemSource.EVENT, a.city.updatedMs)) }
            a.copy(items = items)
        }
        ruler(r).record ?: return
        letter(player(r.need("id")).owner, NoticeKind.GIFT, (if (text.isEmpty()) "" else "$text\n") + "You received ${if (count > 1) "$count x " else "a "}${ItemRules.label(kind)}.")
    }

    private fun undo(r: Request) {
        val e = r.long("entry")?.let(log::entry) ?: throw Refusal("That entry is gone")
        val before = e.undo ?: throw Refusal("This change can't be taken back")
        if (e.id in log.undone()) throw Refusal("This change was already taken back")
        val p = ruler(e.playerId, e.worldId)
        world().edit(e.worldId, p.owner, calm = true) { a ->
            // The city returns as it was at that moment; its clock goes on from now.
            val shift = a.city.updatedMs - before.updatedMs
            a.copy(city = before.copy(
                updatedMs = a.city.updatedMs, raid = null, siege = null, rules = a.city.rules,
                jobs = before.jobs.map { it.copy(startMs = it.startMs + shift, endsMs = it.endsMs + shift) },
                work = before.work?.let { it.copy(startMs = it.startMs + shift, endsMs = it.endsMs + shift) },
                blessings = before.blessings.map { it.copy(endsMs = it.endsMs + shift) },
            ))
        }
        log.add("undo", "Took back: ${e.text}", e.playerId, e.worldId, undoOf = e.id)
    }
}
