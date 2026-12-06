package org.vaachak.study.core

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class CopiedDocument(val sha256: String, val size: Long)

internal object DocumentInput {
    private const val BUFFER_SIZE = 64 * 1024
    private const val UNSIGNED_BYTE_MASK = 0xFF

    fun cleanupStage(stage: File, onDeferred: () -> Unit) {
        if (stage.exists() && !stage.delete()) onDeferred()
    }

    suspend fun copy(source: InputStream, destination: File, limit: Long = LibraryRules.MAX_BYTES): CopiedDocument {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        destination.outputStream().use { output ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = source.read(buffer)
                if (count == -1) break
                ensureImport(count != 0, "File provider returned no data.")
                size += count
                ensureImport(size <= limit, "File exceeds the import size limit.")
                digest.update(buffer, 0, count)
                output.write(buffer, 0, count)
            }
            output.fd.sync()
        }
        ensureImport(size != 0L, "The selected file is empty.")
        val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and UNSIGNED_BYTE_MASK) }
        return CopiedDocument(hash, size)
    }
}

class ImportFailure(message: String) : java.io.IOException(message)

internal fun ensureImport(condition: Boolean, message: String) {
    if (!condition) throw ImportFailure(message)
}
