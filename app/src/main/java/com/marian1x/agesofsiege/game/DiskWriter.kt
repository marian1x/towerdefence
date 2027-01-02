package com.marian1x.agesofsiege.game

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Writes the saves away from the main thread: a busy phone can take seconds until a file is safely on its storage.
 * Files are written in order, and only the newest contents of each.
 */
internal object DiskWriter {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "saves") }
    private val waiting = HashMap<File, ByteArray>()

    fun write(file: File, contents: ByteArray) {
        synchronized(waiting) { waiting[file] = contents }
        worker.execute {
            val bytes = synchronized(waiting) { waiting[file] } ?: return@execute
            val target = AtomicFile(file)
            try {
                val stream = target.startWrite()
                try {
                    stream.write(bytes)
                    target.finishWrite(stream)
                } catch (t: Throwable) {
                    target.failWrite(stream)
                    throw t
                }
            } catch (t: Throwable) {
                Log.w("AgesOfSiege", "Could not write ${file.name}", t)
            }
            // (Something newer may have arrived in the meantime; its own turn comes next.)
            synchronized(waiting) { if (waiting[file] === bytes) waiting.remove(file) }
        }
    }

    /** True if [file] is there or about to be. */
    fun exists(file: File): Boolean = synchronized(waiting) { file in waiting } || file.exists()

    /** Waits until everything is written, but no longer than two seconds. */
    fun flush() {
        if (synchronized(waiting) { waiting.isEmpty() }) return
        runCatching { worker.submit {}.get(2, TimeUnit.SECONDS) }
    }
}
