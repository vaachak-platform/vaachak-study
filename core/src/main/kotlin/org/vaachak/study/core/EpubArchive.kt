package org.vaachak.study.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal fun snapshotSource(file: File, open: () -> InputStream, checkpoint: () -> Unit): String {
    val digest = MessageDigest.getInstance("SHA-256")
    open().use { input ->
        file.outputStream().use { out ->
            copySource(input, out, digest, checkpoint)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and UNSIGNED_BYTE_MASK) }
}

private fun copySource(input: InputStream, out: OutputStream, digest: MessageDigest, checkpoint: () -> Unit) {
    val buffer = ByteArray(EPUB_BUFFER_SIZE)
    var total = 0L
    while (true) {
        checkpoint()
        val count = input.read(buffer)
        if (count == -1) break
        need(count > 0, "source-read")
        total += count
        need(total <= MAX_ARCHIVE, "archive-limit")
        digest.update(buffer, 0, count)
        out.write(buffer, 0, count)
    }
}

internal fun writePrepared(file: File, entries: Map<String, ByteArray>, checkpoint: () -> Unit) {
    ZipOutputStream(file.outputStream().buffered()).use { zip ->
        for ((name, bytes) in entries) {
            checkpoint()
            val entry = ZipEntry(name).apply {
                time = EPUB_ZIP_TIMESTAMP
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                compressedSize = size
                crc = crc(bytes)
            }
            zip.putNextEntry(entry)
            zip.write(bytes)
            zip.closeEntry()
        }
    }
}

internal fun readArchive(file: File, checkpoint: () -> Unit): LinkedHashMap<String, ByteArray> {
    val out = linkedMapOf<String, ByteArray>()
    val lower = mutableSetOf<String>()
    var total = 0L
    ZipFile(file).use { zip ->
        need(zip.size() in 1..MAX_ENTRIES, "entry-count")
        val items = zip.entries()
        while (items.hasMoreElements()) {
            checkpoint()
            val entry = items.nextElement()
            verifyEntry(entry, out.isEmpty(), lower)
            val value = readEntry(zip, entry, MAX_EXPANDED - total, checkpoint)
            total += value.size
            out[entry.name] = value
        }
    }
    need(out["mimetype"]?.contentEquals(MIME.toByteArray()) == true, "mimetype")
    return out
}

private fun verifyEntry(entry: ZipEntry, first: Boolean, lower: MutableSet<String>) {
    need(path(entry.name) && !entry.isDirectory && lower.add(entry.name.lowercase(java.util.Locale.ROOT)),
        "entry-path")
    if (first) need(entry.name == "mimetype" && entry.method == ZipEntry.STORED, "mimetype")
    need(entry.method == ZipEntry.STORED || entry.method == ZipEntry.DEFLATED, "compression")
    need(entry.size in 1..MAX_ENTRY.toLong() && entry.compressedSize in 1..MAX_ARCHIVE.toLong(), "entry-limit")
}

private fun readEntry(zip: ZipFile, entry: ZipEntry, remaining: Long, checkpoint: () -> Unit): ByteArray {
    val bytes = ByteArrayOutputStream()
    zip.getInputStream(entry).use { input ->
        val buffer = ByteArray(EPUB_BUFFER_SIZE)
        while (true) {
            checkpoint()
            val count = input.read(buffer)
            if (count == -1) break
            val total = bytes.size().toLong() + count
            need(count > 0 && total <= entry.size, "actual-entry-limit")
            need(total <= remaining, "expanded-limit")
            bytes.write(buffer, 0, count)
        }
    }
    val value = bytes.toByteArray()
    need(value.size.toLong() == entry.size && crc(value) == entry.crc, "entry-integrity")
    return value
}

private fun crc(bytes: ByteArray): Long = CRC32().apply { update(bytes) }.value
