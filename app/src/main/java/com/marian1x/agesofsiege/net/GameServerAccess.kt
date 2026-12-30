package com.marian1x.agesofsiege.net

import android.content.Context
import com.marian1x.agesofsiege.BuildConfig
import java.io.File
import java.net.Socket
import java.util.UUID

/** How this phone reaches the official game server: its address comes with the app, players are told apart by a private token. */
object GameServerAccess {
    /** A random secret that identifies this phone to the server (kept out of backups). */
    fun token(context: Context): String {
        val f = File(context.noBackupFilesDir, "game-token")
        val existing = runCatching { f.readText().trim() }.getOrNull()
        if (existing != null && existing.length >= 32) return existing
        val token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")
        runCatching { f.writeText(token) }
        return token
    }

    fun connect(complete: (Result<Socket>) -> Unit) {
        val endpoint = RelayEndpoint.parse(BuildConfig.GAME_SERVER)
        if (endpoint == null) {
            complete(Result.failure(IllegalStateException("This app was built without a game server.")))
            return
        }
        connectGameServer(endpoint) { r ->
            complete(r.recoverCatching { throw IllegalStateException(onlineConnectionError(it)) })
        }
    }
}
