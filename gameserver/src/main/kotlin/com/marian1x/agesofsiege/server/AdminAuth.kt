package com.marian1x.agesofsiege.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission.OWNER_READ
import java.nio.file.attribute.PosixFilePermission.OWNER_WRITE
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The keeper's password and who is logged in.
 *
 * Only a slow, salted hash of the password is kept. The very first password is random and lies in
 * `admin-password.txt` next to it, readable by the server's owner alone, until it is changed on the page.
 * Deleting `admin.json` and restarting the server makes a new first password.
 */
internal class AdminAuth(private val folder: File, private val now: () -> Long = System::currentTimeMillis, private val rounds: Int = 210_000) {
    @Serializable
    private data class Secret(val salt: String, val hash: String, val rounds: Int)

    class Session(val id: String, val csrf: String, val sinceMs: Long) {
        @Volatile var usedMs = sinceMs
    }

    sealed class Login {
        class Ok(val session: Session) : Login()
        data object Wrong : Login()
        class Wait(val seconds: Long) : Login()
    }

    companion object {
        private const val LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"
        const val MIN_LENGTH = 10
        const val IDLE_MS = 2 * 3_600_000L
        const val MAX_MS = 12 * 3_600_000L
        private const val WINDOW_MS = 15 * 60_000L
        /** Wrong passwords within the window: from one address, and from everywhere together. */
        private const val TRIES = 5
        private const val TRIES_TOTAL = 60
    }

    private val file = File(folder, "admin.json")
    private val first = File(folder, "admin-password.txt")
    private val random = SecureRandom()
    private val sessions = HashMap<String, Session>()
    private val failures = ArrayDeque<Pair<String, Long>>()
    private var secret: Secret

    /** The first password is still in use. */
    val initial: Boolean get() = first.exists()

    init {
        val known = if (file.exists()) Json.decodeFromString(Secret.serializer(), file.readText()) else null
        secret = known ?: run {
            val password = (1..4).joinToString("-") { (1..5).map { LETTERS[random.nextInt(LETTERS.length)] }.joinToString("") }
            private(first, password + "\n")
            store(password)
        }
    }

    private fun private(target: File, text: String) {
        writeSafely(target, text)
        runCatching { Files.setPosixFilePermissions(target.toPath(), setOf(OWNER_READ, OWNER_WRITE)) }
    }

    private fun store(password: String): Secret {
        val salt = ByteArray(16).also(random::nextBytes)
        val s = Secret(encode(salt), encode(hash(password, salt, rounds)), rounds)
        private(file, Json.encodeToString(Secret.serializer(), s))
        return s
    }

    private fun hash(password: String, salt: ByteArray, rounds: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512").generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded

    private fun encode(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun decode(s: String) = Base64.getUrlDecoder().decode(s)
    private fun token() = encode(ByteArray(32).also(random::nextBytes))

    private fun matches(password: String): Boolean =
        password.length <= 200 && MessageDigest.isEqual(hash(password, decode(secret.salt), secret.rounds), decode(secret.hash))

    /** One login at a time: hashing is slow on purpose, and guessing in parallel gains nothing. */
    @Synchronized
    fun login(password: String, address: String): Login {
        val t = now()
        while (failures.isNotEmpty() && t - failures.first().second > WINDOW_MS) failures.removeFirst()
        val mine = failures.filter { it.first == address }
        if (mine.size >= TRIES) return Login.Wait((WINDOW_MS - (t - mine.first().second)) / 1000 + 1)
        if (failures.size >= TRIES_TOTAL) return Login.Wait(60)
        if (!matches(password)) {
            failures += address to t
            System.err.println("Admin page: wrong password from $address")
            return Login.Wrong
        }
        failures.removeAll { it.first == address }
        sessions.values.removeIf { !alive(it) }
        val s = Session(token(), token(), t)
        sessions[s.id] = s
        return Login.Ok(s)
    }

    private fun alive(s: Session) = now().let { it - s.usedMs < IDLE_MS && it - s.sinceMs < MAX_MS }

    @Synchronized
    fun session(id: String?): Session? {
        val s = sessions[id ?: return null] ?: return null
        if (!alive(s)) {
            sessions.remove(id)
            return null
        }
        s.usedMs = now()
        return s
    }

    @Synchronized
    fun logout(s: Session) {
        sessions.remove(s.id)
    }

    /** Sets a new password and logs everybody else out. */
    @Synchronized
    fun change(s: Session, old: String, new: String) {
        if (!matches(old)) throw Refusal("The current password is wrong")
        if (new.length !in MIN_LENGTH..200) throw Refusal("Please use at least $MIN_LENGTH characters")
        if (new == old) throw Refusal("That is the same password")
        secret = store(new)
        first.delete()
        sessions.keys.retainAll(setOf(s.id))
    }
}
