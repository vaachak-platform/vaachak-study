package org.vaachak.study.core

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Read-only fingerprint check. This class never interprets ZIP, XML, or book markup. */
internal object EpubSourceVerification {
    private const val MAX_SOURCE = 16L * 1024 * 1024 // Candidate admission limit from S02.4-B-R2.
    private const val BUFFER_SIZE = 64 * 1024
    private const val BYTE_MASK = 0xff

    fun file(root: File, identity: EpubIdentity, expectedSize: Long): File {
        val folder = File(root.canonicalFile, ProfileRules.id(identity.profile))
        val file = File(folder, "${ProfileRules.id(identity.document)}.document")
        ensureImport(expectedSize in 1..MAX_SOURCE, "EPUB exceeds the candidate source limit.")
        ensureImport(file.canonicalFile == file.absoluteFile && file.isFile && file.length() == expectedSize,
            "Private EPUB copy is missing or invalid.")
        return file
    }

    suspend fun verify(root: File, identity: EpubIdentity, expectedSize: Long) {
        val source = file(root, identity, expectedSize)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        source.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count == -1) break
                total += count
                ensureImport(count > 0 && total <= expectedSize, "Private EPUB copy changed.")
                digest.update(buffer, 0, count)
            }
        }
        currentCoroutineContext().ensureActive()
        val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and BYTE_MASK) }
        ensureImport(total == expectedSize && hash == identity.sha256, "Private EPUB copy changed.")
    }
}
