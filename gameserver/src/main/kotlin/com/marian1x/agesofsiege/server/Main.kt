package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Lockstep
import com.marian1x.agesofsiege.core.NetCodec
import com.marian1x.agesofsiege.core.NetMsg
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val MAX_LINE = 64 * 1024
private const val MAX_QUEUE = 4000
private const val MAX_CLIENTS = 64

/**
 * Entry point. Listens on 127.0.0.1 only: the Node relay authenticates friends (lobby key, TLS) and forwards
 * "AOS1 GAME" connections here. Environment: AOS_GAME_PORT (default 47823), STATE_DIRECTORY or AOS_DATA,
 * AOS_WORLD_ID (the online Evolution world; none without it).
 */
fun main() {
    val port = System.getenv("AOS_GAME_PORT")?.toIntOrNull() ?: 47823
    val dir = File(System.getenv("STATE_DIRECTORY") ?: System.getenv("AOS_DATA") ?: ".")
    val players = PlayerStore(File(dir, "players.json"))
    val loop = Executors.newSingleThreadScheduledExecutor { Thread(it, "game-loop") }
    val world = System.getenv("AOS_WORLD_ID")?.takeIf { it.isNotBlank() }?.let { id ->
        require(id.matches(Regex("[A-Za-z0-9_-]{1,48}"))) { "Invalid AOS_WORLD_ID" }
        val store = WorldStore(dir.toPath().resolve("world-$id"), id)
        println("Online world $id: ${store.size} cities")
        WorldService(store)
    }
    val hub = Hub(players, world = world)
    loop.scheduleAtFixedRate({ safe { hub.tick() } }, Lockstep.TURN_MS, Lockstep.TURN_MS, TimeUnit.MILLISECONDS)
    loop.scheduleAtFixedRate({ safe { hub.housekeeping() } }, 2, 2, TimeUnit.SECONDS)
    loop.scheduleAtFixedRate({ safe { players.saveIfDirty() } }, 30, 30, TimeUnit.SECONDS)
    Runtime.getRuntime().addShutdownHook(Thread { players.saveIfDirty() })

    val server = ServerSocket(port, 50, InetAddress.getLoopbackAddress())
    println("Ages of Siege game server listening on 127.0.0.1:$port (${players.size} known players)")
    while (true) {
        val socket = server.accept()
        if (hub.clientCount >= MAX_CLIENTS) {
            runCatching { socket.close() }
            continue
        }
        SocketClient(socket, loop, hub).start()
    }
}

private fun safe(block: () -> Unit) {
    try {
        block()
    } catch (t: Throwable) {
        System.err.println("Game loop error: $t")
        t.printStackTrace()
    }
}

/** One phone: a reader thread, a writer thread, and every message handed to the game loop. */
private class SocketClient(private val socket: Socket, private val loop: ScheduledExecutorService, private val hub: Hub) : Client {
    private val queue = LinkedBlockingQueue<String>()
    @Volatile private var closed = false

    fun start() {
        socket.tcpNoDelay = true
        socket.soTimeout = 0
        loop.execute { hub.connected(this) }
        thread(name = "client-read", isDaemon = true) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val line = StringBuilder()
                while (!closed) {
                    val c = reader.read()
                    if (c < 0) break
                    if (c == '\n'.code) {
                        val text = line.toString()
                        line.setLength(0)
                        if (text.isBlank()) continue
                        val msg = runCatching { NetCodec.decode(text) }.getOrNull() ?: continue
                        loop.execute { safe { hub.message(this, msg) } }
                    } else {
                        if (line.length >= MAX_LINE) break
                        line.append(c.toChar())
                    }
                }
            } catch (_: Exception) {
            }
            close("closed")
        }
        thread(name = "client-write", isDaemon = true) {
            try {
                val out = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                while (!closed || queue.isNotEmpty()) {
                    val first = queue.poll(if (closed) 0 else 5, TimeUnit.SECONDS) ?: continue
                    out.write(first)
                    out.newLine()
                    while (true) {
                        val next = queue.poll() ?: break
                        out.write(next)
                        out.newLine()
                    }
                    out.flush()
                }
            } catch (_: Exception) {
                close("write failed")
            }
        }
    }

    override fun send(msg: NetMsg) {
        if (closed) return
        if (queue.size > MAX_QUEUE) return close("too slow")
        queue.offer(NetCodec.encode(msg))
    }

    override fun close(reason: String) {
        if (closed) return
        closed = true
        // Let queued messages (e.g. a final error) go out first.
        thread(isDaemon = true) {
            Thread.sleep(300)
            runCatching { socket.close() }
        }
        loop.execute { hub.disconnected(this) }
    }
}
