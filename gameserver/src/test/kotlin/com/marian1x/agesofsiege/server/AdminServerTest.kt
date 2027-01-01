package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.AllianceDo
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.Banned
import com.marian1x.agesofsiege.core.ChatDone
import com.marian1x.agesofsiege.core.ChatGone
import com.marian1x.agesofsiege.core.ChatNew
import com.marian1x.agesofsiege.core.ChatRead
import com.marian1x.agesofsiege.core.ChatReport
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.ChatSay
import com.marian1x.agesofsiege.core.ChatView
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRead
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.NetCodec
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.NoticeKind
import com.marian1x.agesofsiege.core.NoticeRead
import com.marian1x.agesofsiege.core.Notices
import com.marian1x.agesofsiege.core.PlayerCard
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldTime
import com.marian1x.agesofsiege.core.WorldsList
import com.marian1x.agesofsiege.core.WorldsRead
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** The admin page's calls over real HTTP, against phones that are connected to the same server. */
class AdminServerTest {
    @get:Rule val folder = TemporaryFolder()
    @Volatile private var clock = 20_000 * WorldTime.DAY_MS
    private val loop = Executors.newSingleThreadScheduledExecutor()
    private lateinit var players: PlayerStore
    private lateinit var worlds: WorldService
    private lateinit var hub: Hub
    private lateinit var auth: AdminAuth
    private lateinit var admin: AdminServer
    private val http = HttpClient.newHttpClient()
    private var cookie = ""
    private var token = ""

    private inner class Phone(name: String, card: PlayerCard? = PlayerCard(40, 3, 21, 9)) : Client {
        val inbox = LinkedBlockingQueue<NetMsg>()
        @Volatile var closed = ""
        val token = "private-token-of-$name"

        init {
            loop.submit { hub.connected(this); hub.message(this, GameHello(name, token, card = card)) }.get()
        }

        override fun send(msg: NetMsg) {
            inbox.add(NetCodec.decode(NetCodec.encode(msg)))
        }

        override fun close(reason: String) {
            closed = reason
            loop.execute { hub.disconnected(this) }
        }

        fun tell(msg: NetMsg) {
            loop.submit { hub.message(this, NetCodec.decode(NetCodec.encode(msg))) }.get()
        }

        inline fun <reified T : NetMsg> next(): T {
            while (true) (inbox.poll(5, TimeUnit.SECONDS) ?: error("no ${T::class.simpleName}")).let { if (it is T) return it }
        }

        fun city(world: String): CityView {
            tell(CityRead(world))
            return next()
        }
    }

    @Before
    fun open() {
        val dir = folder.root
        players = PlayerStore(File(dir, "players.json")) { clock }
        worlds = WorldService(dir.toPath()) { clock }
        val metrics = Metrics(File(dir, "metrics.json")) { clock }
        hub = Hub(players, worlds) { clock }
        hub.metrics = metrics
        worlds.metrics = metrics
        worlds.push = { owner, msg -> loop.execute { hub.push(owner, msg) } }
        worlds.spread = { id, owners, except, msg -> loop.execute { hub.spread(id, owners, except, msg) } }
        auth = AdminAuth(dir, { clock }, rounds = 1000)
        admin = AdminServer(0, dir, loop, hub, players, worlds, metrics, auth = auth, now = { clock })
        admin.start()
    }

    @After
    fun close() {
        admin.stop()
        loop.shutdownNow()
    }

    private fun raw(path: String, body: String? = null, headers: Map<String, String> = emptyMap()): HttpResponse<String> {
        val r = HttpRequest.newBuilder(URI("http://127.0.0.1:${admin.address}${AdminServer.BASE}$path"))
        if (cookie.isNotEmpty()) r.header("Cookie", cookie)
        if (body != null) {
            r.header("Content-Type", "application/json").header("X-AOS-Token", token).POST(HttpRequest.BodyPublishers.ofString(body))
        }
        headers.forEach { (k, v) -> r.setHeader(k, v) }
        return http.send(r.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun json(r: HttpResponse<String>): JsonObject = Json.parseToJsonElement(r.body()).jsonObject
    private fun get(path: String): JsonObject = raw("/api/$path").let { assertEquals(it.body(), 200, it.statusCode()); json(it) }
    private fun post(path: String, body: String): JsonObject = raw("/api/$path", body).let { assertEquals(it.body(), 200, it.statusCode()); json(it) }
    private fun refused(path: String, body: String): String = raw("/api/$path", body).let {
        assertEquals(it.body(), 400, it.statusCode())
        json(it).getValue("error").jsonPrimitive.content
    }

    private fun login(password: String = File(folder.root, "admin-password.txt").readText().trim()) {
        val r = raw("/api/login", """{"password":"$password"}""")
        assertEquals(r.body(), 200, r.statusCode())
        cookie = r.headers().firstValue("Set-Cookie").get().substringBefore(';')
        token = json(r).getValue("token").jsonPrimitive.content
    }

    private fun JsonObject.list(key: String): JsonArray = getValue(key).jsonArray
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int
    private fun idOf(p: Phone): String = loop.submit(Callable { players.all.values.first { p.token.endsWith(it.name) }.id }).get()

    @Test
    fun nobodyGetsInWithoutThePassword() {
        assertEquals(200, raw("/").statusCode())
        assertTrue(raw("/").headers().firstValue("Content-Security-Policy").get().contains("default-src 'none'"))
        assertEquals(404, raw("/../players.json").statusCode())
        assertEquals(404, raw("/admin.json").statusCode())
        for (call in listOf("overview", "worlds", "players", "player?id=x", "log")) assertEquals(call, 401, raw("/api/$call").statusCode())
        assertEquals(401, raw("/api/world/create", """{"name":"X"}""").statusCode())

        assertEquals(401, raw("/api/login", """{"password":"wrong"}""").statusCode())
        login()
        val header = raw("/api/login", """{"password":"${File(folder.root, "admin-password.txt").readText().trim()}"}""").headers().firstValue("Set-Cookie").get()
        for (flag in listOf("HttpOnly", "Secure", "SameSite=Strict", "Path=/towerdefense")) assertTrue(header, flag in header)
        get("overview")
        // The cookie alone is not enough to change anything: a foreign page can't know the token.
        assertEquals(403, raw("/api/world/create", """{"name":"X"}""", mapOf("X-AOS-Token" to "guess")).statusCode())
        assertEquals(403, raw("/api/world/create", """{"name":"X"}""", mapOf("Sec-Fetch-Site" to "cross-site")).statusCode())
        assertEquals(415, raw("/api/world/create", """{"name":"X"}""", mapOf("Content-Type" to "text/plain")).statusCode())
        assertEquals(404, raw("/api/nonsense").statusCode())

        clock += AdminAuth.IDLE_MS + 1
        assertEquals("a forgotten login ends", 401, raw("/api/overview").statusCode())
    }

    @Test
    fun guessingIsStoppedAndThePasswordCanBeChanged() {
        val from = mapOf("X-Real-IP" to "203.0.113.9")
        val first = File(folder.root, "admin-password.txt").readText().trim()
        repeat(5) { assertEquals(401, raw("/api/login", """{"password":"guess$it"}""", from).statusCode()) }
        assertEquals("even the right one has to wait", 429, raw("/api/login", """{"password":"$first"}""", from).statusCode())
        login(first) // another address is not locked out
        assertTrue(json(raw("/api/session")).getValue("firstPassword").jsonPrimitive.boolean)

        assertTrue(refused("password", """{"old":"$first","new":"short"}""").contains("at least"))
        assertTrue(refused("password", """{"old":"nope","new":"a long new password"}""").contains("wrong"))
        post("password", """{"old":"$first","new":"a long new password"}""")
        assertFalse(File(folder.root, "admin-password.txt").exists())
        assertFalse(File(folder.root, "admin.json").readText().contains("long new"))
        val again = AdminAuth(folder.root, { clock }, rounds = 1000)
        assertTrue(again.login("a long new password", "x") is AdminAuth.Login.Ok)
        assertTrue(again.login(first, "x") is AdminAuth.Login.Wrong)
    }

    @Test
    fun theKeeperSendsBeastsAndTakesThemAway() {
        login()
        post("world/create", """{"name":"Aurora"}""")
        fun there(): List<JsonObject> = get("world?id=1").list("beasts").map { it.jsonObject }.filter { it.getValue("there").jsonPrimitive.boolean && it.int("province") == 0 } // the page adds the 1

        post("beast/send", """{"world":"1","province":1,"kind":"DRAGON","level":4}""")
        val dragon = there().single()
        assertEquals("Elder Dragon", dragon.text("kind"))
        assertEquals(4, dragon.int("level"))
        assertEquals(1000, dragon.int("life"))
        assertEquals("nobody has struck it", 0, dragon.list("hunters").size)

        assertTrue(refused("beast/send", """{"world":"1","province":1,"kind":"KITTEN","level":1}""").contains("Unknown"))
        assertTrue(refused("beast/send", """{"world":"1","province":99,"kind":"TROLL","level":1}""").contains("provinces"))
        assertTrue(refused("beast/send", """{"world":"1","province":1,"kind":"TROLL"}""").contains("level"))

        post("beast/remove", """{"world":"1","province":1}""")
        assertEquals(0, there().size)
        assertTrue(raw("/api/log").body().contains("Elder Dragon"))
    }

    @Test
    fun theKeeperLooksAfterTheChat() {
        login()
        post("world/create", """{"name":"Aurora"}""")
        val ann = Phone("Ann")
        val bob = Phone("Bob")
        for (p in listOf(ann, bob)) {
            p.city("1")
            post("city/set", """{"world":"1","id":"${idOf(p)}","keep":3,"coins":100}""")
            p.tell(ChatRead("1"))
            assertNull(p.next<ChatView>().closed)
        }
        ann.tell(ChatSay("1", ChatRoom.WORLD, "buy cheap gold", requestId = "say-1"))
        val heard = bob.next<ChatNew>().line
        assertEquals("buy cheap gold", heard.text)
        ann.tell(ChatSay("1", ChatRoom.PRIVATE, "psst, a secret", to = bob.chat().me, requestId = "say-2"))
        bob.next<ChatNew>()
        assertEquals("a private line is nobody's business", listOf("buy cheap gold"), get("chat?id=1").list("lines").map { it.jsonObject.text("text") })

        bob.tell(ChatReport("1", heard.id, "Spam or advertising"))
        assertNotNull(bob.next<ChatDone>().note)
        assertEquals(1, get("overview").int("reports"))
        val report = get("chat?id=1").list("reports").single().jsonObject
        assertEquals("Spam or advertising", report.text("reason"))
        post("chat/report", """{"report":${report.getValue("id").jsonPrimitive.content},"remove":true}""")
        assertEquals(heard.id, bob.next<ChatGone>().id)
        assertEquals(0, get("overview").int("reports"))

        val id = idOf(ann)
        assertTrue(refused("player/mute", """{"id":"$id","hours":24}""").contains("reason"))
        post("player/mute", """{"id":"$id","hours":24,"reason":"No advertising"}""")
        ann.tell(ChatSay("1", ChatRoom.WORLD, "hello", requestId = "say-3"))
        var done = ann.next<ChatDone>()
        while (done.requestId != "say-3") done = ann.next()
        assertTrue(done.error!!, done.error!!.contains("No advertising"))
        post("player/unmute", """{"id":"$id"}""")
        ann.tell(ChatSay("1", ChatRoom.WORLD, "hello zonk", requestId = "say-4"))
        assertNull(ann.next<ChatDone>().error)

        post("chat/words", """{"words":"zonk"}""")
        ann.tell(ChatSay("1", ChatRoom.WORLD, "you ZONK", requestId = "say-5"))
        post("chat/say", """{"world":"1","text":"Welcome to Aurora"}""")
        assertEquals(listOf("hello zonk", "you ***", "Welcome to Aurora"), List(3) { bob.next<ChatNew>().line.text })

        ann.tell(AllianceDo("1", AllianceOrder.Found("Iron Wolves", "wolf")))
        assertEquals("WOLF", ann.next<AllianceView>().mine!!.tag)
        val a = get("world?id=1").list("alliances").single().jsonObject
        post("alliance/rename", """{"world":"1","alliance":"${a.text("id")}","name":"Silver Wolves","tag":"SW"}""")
        assertTrue(refused("alliance/dissolve", """{"world":"1","alliance":"${a.text("id")}","confirm":"Iron Wolves"}""").contains("Type"))
        post("alliance/dissolve", """{"world":"1","alliance":"${a.text("id")}","confirm":"Silver Wolves"}""")
        assertTrue(get("world?id=1").list("alliances").isEmpty())
        // The news of the new name may still wait in the queue.
        var tag = ann.city("1").tag
        while (tag.isNotEmpty()) tag = ann.next<CityView>().tag
        assertEquals("", tag)
    }

    private fun Phone.chat(): ChatView {
        tell(ChatRead("1"))
        return next()
    }

    @Test
    fun worldsAreCreatedChangedAndArchived() {
        login()
        val ann = Phone("Ann")
        ann.tell(WorldsRead)
        assertTrue(ann.next<WorldsList>().worlds.isEmpty())
        assertEquals("1", post("world/create", """{"name":"Aurora","rules":{"startGold":900,"buildSpeed":200}}""").text("id"))
        val later = clock + 3 * WorldTime.DAY_MS
        assertEquals("2", post("world/create", """{"name":"Borealis","startMs":$later}""").text("id"))
        assertTrue(refused("world/create", """{"name":"  "}""").contains("missing"))
        assertTrue(refused("world/create", """{"name":"X","rules":{"startGold":"much"}}""").contains("whole number"))

        ann.tell(WorldsRead)
        assertEquals(listOf("Aurora", "Borealis"), ann.next<WorldsList>().worlds.map { it.name })
        val city = ann.city("1")
        assertEquals(900, city.city!!.resources.gold)
        assertEquals("Aurora", city.worldName)
        assertTrue(ann.city("2").error!!.contains("not opened"))
        assertTrue(ann.city("9").error!!.contains("closed"))

        // New rules reach a phone that is looking, and the old income still counts until now.
        ann.city("1")
        clock += CityRules.HOUR_MS
        post("world/configure", """{"id":"1","name":"Aurora Prime","message":"Hello","rules":{"income":0,"startGold":900}}""")
        val changed = ann.next<CityView>()
        assertEquals("Aurora Prime", changed.worldName)
        assertEquals("Hello", changed.message)
        assertEquals(0, CityRules.perHour(changed.city!!).gold)
        assertEquals(900 + CityRules.perHour(city.city!!).gold, changed.city!!.resources.gold)
        assertTrue(refused("world/configure", """{"id":"1","startMs":5}""").contains("first day"))

        // Maintenance: looking is allowed, orders are not. A closed door keeps new rulers out, not old ones.
        post("world/configure", """{"id":"1","phase":"LOCKED"}""")
        ann.next<CityView>()
        ann.tell(CityDo("request-1", CityOrder.UpgradeKeep, "1"))
        assertEquals("Hello", ann.next<CityView>().error)
        post("world/configure", """{"id":"1","phase":"OPEN","open":false}""")
        val bob = Phone("Bob")
        assertTrue(bob.city("1").error!!.contains("new rulers"))
        assertNotNull(ann.city("1").city)

        assertTrue(refused("world/archive", """{"id":"1","confirm":"aurora"}""").contains("Type"))
        post("world/archive", """{"id":"1","confirm":"Aurora Prime"}""")
        while (ann.next<CityView>().error?.contains("closed") != true) Unit // answers from before may still arrive
        val list = get("worlds")
        assertEquals(1, list.list("worlds").size)
        // An archived number is not used again, so nothing can be mixed up.
        assertEquals("3", post("world/create", """{"name":"Corona"}""").text("id"))
        post("world/restore", """{"key":"${list.list("archived").first().jsonObject.text("key")}"}""")
        assertEquals("Aurora Prime", ann.city("1").worldName)

        // Everything is still there after a restart.
        val reopened = WorldService(folder.root.toPath()) { clock }
        assertEquals(setOf("Aurora Prime", "Borealis", "Corona"), reopened.overview().worlds.mapTo(HashSet()) { it.meta.name })
    }

    @Test
    fun aiRulersAreManagedFromThePage() {
        login()
        post("world/create", """{"name":"Aurora","ai":{"count":2,"level":"HARD","headStartDays":0}}""")
        repeat(3) { worlds.live(30_000) }
        val list = get("worlds").list("worlds").single().jsonObject
        assertEquals(2, list.int("ais"))
        assertEquals("HARD", list.getValue("ai").jsonObject.text("level"))
        val ai = get("world?id=1").list("ranking").first().jsonObject
        assertEquals("HARD", ai.text("ai"))
        val id = ai.text("id")

        // The city of an AI has a page and the same controls, but nobody to write to.
        val page = get("player?id=$id")
        assertTrue(page.getValue("player").jsonObject.getValue("ai").jsonPrimitive.boolean)
        assertEquals(ai.text("name"), page.getValue("player").jsonObject.text("name"))
        post("city/grant", """{"id":"$id","world":"1","coins":70}""")
        post("city/ai", """{"id":"$id","world":"1","level":"EASY"}""")
        post("city/shield", """{"id":"$id","world":"1","hours":48}""")
        val city = get("player?id=$id").list("cities").single().jsonObject
        assertEquals("EASY", city.text("ai"))
        assertTrue(city.int("coins") >= 70)
        assertEquals(clock + 48 * CityRules.HOUR_MS, city.text("shieldMs").toLong())
        refused("player/ban", """{"id":"$id","reason":"x"}""")
        val entry = get("log").list("log").first { it.jsonObject.text("action") == "gift" }.jsonObject
        post("log/undo", """{"entry":${entry.text("id")}}""")
        assertTrue(get("player?id=$id").list("cities").single().jsonObject.int("coins") < 70)

        assertTrue(refused("world/configure", """{"id":"1","ai":{"count":"many"}}""").contains("AI"))
        post("world/configure", """{"id":"1","ai":{"count":0}}""")
        repeat(3) { worlds.live(1000) }
        assertEquals(0, get("worlds").list("worlds").single().jsonObject.int("ais"))
        assertTrue(refused("city/shield", """{"id":"$id","world":"1","hours":1}""").contains("no such ruler"))
    }

    @Test
    fun cheatersCanBeWarnedFinedAndBanned() {
        login()
        post("world/create", """{"name":"Aurora","rules":{"startCoins":50}}""")
        val ann = Phone("Ann")
        ann.next<GameWelcome>()
        ann.city("1")
        val id = idOf(ann)
        val row = get("players").list("players").single().jsonObject
        assertEquals("Ann", row.text("name"))
        assertEquals(1, row.int("keep"))
        assertEquals("true", row.text("online"))
        assertEquals("21", row.getValue("card").jsonObject.text("stars"))

        post("player/letter", """{"id":"$id","kind":"WARNING","text":"No bots, please"}""")
        val letter = ann.next<Notices>().list.single()
        assertEquals(NoticeKind.WARNING, letter.kind)
        ann.tell(NoticeRead(letter.id))
        assertEquals(1, get("player?id=$id").getValue("player").jsonObject.int("warnings"))
        assertEquals(0, get("player?id=$id").getValue("player").jsonObject.int("unread"))

        assertTrue(refused("city/grant", """{"world":"1","id":"$id","coins":20,"fine":true}""").contains("what the penalty"))
        post("city/grant", """{"world":"1","id":"$id","coins":80,"gold":100,"fine":true,"text":"Cheating in raids"}""")
        val fined = ann.next<CityView>().city!!
        assertEquals(0L, fined.coins)
        assertEquals(300, fined.resources.gold)
        assertTrue(ann.next<Notices>().list.single().text.contains("80 coins"))

        post("player/ban", """{"id":"$id","reason":"Changed app","hours":24}""")
        assertEquals("Changed app", ann.next<Banned>().reason)
        assertEquals("banned", ann.closed)
        val back = Phone("Ann")
        assertEquals(clock + 24 * 3_600_000, back.next<Banned>().untilMs)
        assertTrue("a banned phone is never welcomed", back.inbox.none { it is GameWelcome })
        // The ban survives a restart and ends by itself.
        assertNotNull(PlayerStore(File(folder.root, "players.json")) { clock }.all.values.single().ban)
        clock += 25 * 3_600_000L
        login()
        Phone("Ann").next<GameWelcome>()

        post("player/ban", """{"id":"$id","reason":"Again"}""")
        assertEquals(0L, Phone("Ann").next<Banned>().untilMs)
        post("player/unban", """{"id":"$id"}""")
        Phone("Ann").next<GameWelcome>()

        post("player/rename", """{"id":"$id","name":"Player 1"}""")
        assertEquals("Player 1", get("world?id=1").list("ranking").single().jsonObject.text("name"))
        assertTrue(refused("player/delete", """{"id":"$id","confirm":"Ann"}""").contains("Player 1"))
        post("player/delete", """{"id":"$id","confirm":"Player 1"}""")
        assertEquals(0, get("players").list("players").size)
        assertEquals(0, get("world?id=1").list("ranking").size)
        val actions = get("log").list("log").map { it.jsonObject.text("action") }
        assertTrue(actions.toString(), actions.containsAll(listOf("warning", "fine", "ban", "unban", "rename", "delete", "login")))
    }

    @Test
    fun aCityCanBeEditedAndTheChangeTakenBack() {
        login()
        post("world/create", """{"name":"Aurora"}""")
        val ann = Phone("Ann")
        val before = ann.city("1").city!!
        val id = idOf(ann)
        post("city/set", """{"world":"1","id":"$id","gold":5000,"keep":4,"wave":30,"era":"CYBERPUNK","charges":25,"fuel":7}""")
        val after = ann.next<CityView>().city!!
        assertEquals(listOf(25, 7), listOf(after.charges, after.fuel))
        assertEquals(listOf(5000, 4, 30), listOf(after.resources.gold, after.keepLevel, after.wave))
        assertTrue(refused("city/set", """{"world":"1","id":"$id","keep":77}""").contains("levels"))
        assertTrue(refused("city/set", """{"world":"1","id":"$id"}""").contains("Nothing"))
        assertTrue(refused("city/set", """{"world":"1","id":"nobody","keep":2}""").contains("no such player"))

        val game = CityRules.plan(after)
        val (x, y) = (2..12).flatMap { x -> (1..14).map { x to it } }.first { (x, y) -> game.canPlace("archer", x, y) == null }
        ann.tell(CityDo("request-1", CityOrder.Build("archer", x, y), "1"))
        assertNull(ann.next<CityView>().error)
        post("city/finish", """{"world":"1","id":"$id"}""")
        assertTrue(ann.next<CityView>().city!!.jobs.isEmpty())
        post("city/structure", """{"world":"1","id":"$id","x":$x,"y":$y,"level":3}""")
        assertEquals(3, ann.next<CityView>().city!!.structures.single().level)
        assertTrue(refused("city/structure", """{"world":"1","id":"$id","x":$x,"y":$y,"level":99}""").contains("levels"))

        // During a raid only money may change: the battle must stay the one the phone is fighting.
        ann.tell(CityDo("request-2", CityOrder.StartRaid("raid-0001"), "1"))
        ann.next<CityView>()
        assertTrue(refused("city/set", """{"world":"1","id":"$id","wave":2}""").contains("raid"))
        post("city/grant", """{"world":"1","id":"$id","coins":5}""")
        ann.next<CityView>()
        // Finished in the same second: no phone can play that fast.
        ann.tell(CityDo("request-3", CityOrder.EndRaid("raid-0001", emptyList()), "1"))
        ann.next<CityView>()
        assertEquals(1, get("world?id=1").list("ranking").single().jsonObject.int("suspicious"))

        val edit = get("log").list("log").map { it.jsonObject }.first { it.text("action") == "edit" }
        post("log/undo", """{"entry":${edit.text("id")}}""")
        val restored = ann.next<CityView>().city!!
        assertEquals(before.copy(updatedMs = restored.updatedMs), restored)
        assertTrue(refused("log/undo", """{"entry":${edit.text("id")}}""").contains("already"))
    }

    @Test
    fun aSeasonEndsWithTheStoryOfItsBestRulers() {
        login()
        post("world/create", """{"name":"Aurora"}""")
        val phones = listOf("Ann", "Bob", "Cem", "Dora", "Eve").map { Phone(it) }
        val ids = phones.map { it.city("1"); idOf(it) }
        ids.forEachIndexed { i, id -> post("city/set", """{"world":"1","id":"$id","wave":${10 + i}}""") }
        post("city/hide", """{"world":"1","id":"${ids[4]}","hidden":true}""") // Eve cheated her way to the top
        clock += 120 * WorldTime.DAY_MS
        login()
        val draft = get("finale?id=1").getValue("finale").jsonObject
        assertEquals(listOf("Dora", "Cem", "Bob"), draft.list("heroes").map { it.jsonObject.text("name") })
        assertEquals(121, draft.int("days"))

        assertTrue(refused("world/end", """{"id":"1"}""").contains("Type"))
        val story = draft.toString().replace("\"farewell\":\"\"", "\"farewell\":\"See you among the stars\"")
        phones[1].inbox.clear()
        phones[1].city("1")
        post("world/end", """{"id":"1","confirm":"Aurora","finale":$story}""")
        val shown = phones[1].next<CityView>()
        assertEquals(WorldPhase.ENDED, shown.phase)
        assertEquals("Dora", shown.finale!!.heroes.first().name)
        assertEquals("See you among the stars", shown.finale!!.farewell)
        assertEquals(13, shown.finaleCity!!.wave)
        phones[1].tell(CityDo("request-1", CityOrder.UpgradeKeep, "1"))
        assertNotNull("nothing can be ordered any more", phones[1].next<CityView>().finale)
        assertNotNull("late visitors see it too", Phone("Fay").city("1").finale)
        assertTrue(refused("world/end", """{"id":"1","confirm":"Aurora"}""").contains("already"))

        clock += WorldTime.DAY_MS
        login()
        post("world/reopen", """{"id":"1"}""")
        assertNull(phones[1].city("1").finale)
    }

    @Test
    fun giftsAndNewsReachEverybody() {
        login()
        post("world/create", """{"name":"Aurora"}""")
        val ann = Phone("Ann")
        ann.city("1")
        val old = Phone("Old", card = null) // an app that doesn't know letters
        post("world/gift", """{"id":"1","coins":25,"text":"Happy New Year"}""")
        assertEquals(25L, ann.next<CityView>().city!!.coins)
        assertEquals("Happy New Year\nYou received 25 coins.", ann.next<Notices>().list.single().text)
        post("message", """{"text":"<b>Maintenance</b> at noon"}""")
        assertEquals(2, ann.next<Notices>().list.size)
        assertEquals("<b>Maintenance</b> at noon", old.next<com.marian1x.agesofsiege.core.GameInfo>().text)
        ann.close("gone")
        assertEquals("letters wait until they are read", 2, Phone("Ann").next<Notices>().list.size)
        val o = get("overview")
        assertEquals(2, o.int("players"))
        assertEquals(60, o.list("days").size)
        assertEquals(2, o.list("days").last().jsonObject.int("players"))
    }
}
