package com.marian1x.agesofsiege.net

import android.content.Context
import java.io.File
import java.net.Socket
import java.util.UUID

/** How this phone reaches the game server: the first saved friends lobby, plus a private player token. */
object GameServerAccess {
    fun available(context: Context): Boolean = server(context) != null

    private fun server(context: Context): LobbyServer? = runCatching { SavedLobbyServers(context).load().firstOrNull() }.getOrNull()

    /** A random secret that identifies this phone to the server (kept out of backups). */
    fun token(context: Context): String {
        val f = File(context.noBackupFilesDir, "game-token")
        val existing = runCatching { f.readText().trim() }.getOrNull()
        if (existing != null && existing.length >= 32) return existing
        val token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")
        runCatching { f.writeText(token) }
        return token
    }

    fun connect(context: Context, complete: (Result<Socket>) -> Unit) {
        val s = server(context)
        if (s == null) {
            complete(Result.failure(IllegalStateException("Add a friends lobby first (Play with a friend → Friends lobby).")))
            return
        }
        connectGameServer(s.endpoint, s.key) { r ->
            complete(r.recoverCatching { throw IllegalStateException(onlineConnectionError(it)) })
        }
    }
}
