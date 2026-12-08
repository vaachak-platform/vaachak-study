package org.vaachak.study.core

import java.io.File
import java.security.MessageDigest

private const val PDF_HASH_BUFFER = 64 * 1024
private const val PDF_HASH_MASK = 255

internal suspend fun verifyPdfEdition(file: File, size: Long, hash: String, checkpoint: suspend () -> Unit) {
    val digest = MessageDigest.getInstance("SHA-256")
    var total = 0L
    file.inputStream().use { input ->
        val buffer = ByteArray(PDF_HASH_BUFFER)
        while (true) {
            checkpoint()
            val count = input.read(buffer)
            if (count == -1) break
            total += count
            ensureImport(count > 0 && total <= size, "Private PDF copy changed.")
            digest.update(buffer, 0, count)
        }
    }
    checkpoint()
    val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and PDF_HASH_MASK) }
    ensureImport(total == size && actual == hash, "Private PDF copy changed.")
}
