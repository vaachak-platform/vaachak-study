package org.vaachak.study.core.vault

import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class NoteExportFormat { TEXT, MARKDOWN, PNG }

/** Indented blocks keep private input as literal text, not active Markdown/HTML. */
internal fun formatNote(payload: VaultPayload, format: NoteExportFormat): String = buildString {
    require(format != NoteExportFormat.PNG) { "PNG requires ink renderer" }
    fun field(label: String, value: String) {
        if (format == NoteExportFormat.MARKDOWN) {
            append("## ").append(label).append("\n\n")
            value.replace("\r\n", "\n").replace('\r', '\n').lineSequence().forEach {
                append("    ").append(it).append('\n')
            }
        } else {
            append(label).append("\n").append(value).append('\n')
        }
        append('\n')
    }
    field("Title", payload.title)
    field("Note", payload.body)
    if (payload.excerpt.isNotEmpty()) field("Excerpt", payload.excerpt)
    if (payload.locator.isNotEmpty()) field("Source locator", payload.locator)
    if (payload.sourceSha256.isNotEmpty()) field("Source SHA-256", payload.sourceSha256)
}

/** Call only after explicit plaintext-export consent and acquisition of a fresh foreground lease. */
internal class VaultNoteExport(
    private val repository: VaultRepository,
    private val session: VaultSession,
    private val io: CoroutineDispatcher,
) {
    suspend fun write(token: VaultSessionToken, id: UUID, expected: Long, format: NoteExportFormat,
                      open: () -> OutputStream) {
        val record = savedRevision(token, id, expected)
        require((record.identity.kind == VaultKind.INK) == (format == NoteExportFormat.PNG)) {
            "Export format does not match saved note kind"
        }
        // Formatting and blocking provider IO must not execute on the owner UI thread.
        withContext(io) {
            val bytes = if (format == NoteExportFormat.PNG) InkPng.encode(InkCodec.decode(record.payload.details))
            else formatNote(record.payload, format).toByteArray(Charsets.UTF_8)
            try {
                savedRevision(token, id, expected)
                writeBytes(token, bytes, open)
            } finally { bytes.fill(0) }
        }
        session.requireCurrent(token)
    }

    private suspend fun savedRevision(token: VaultSessionToken, id: UUID, expected: Long): VaultRecord {
        val record = repository.readNote(token, id) ?: throw VaultReferenceUnavailable()
        if (record.identity.revision != expected) throw VaultConflict()
        return record
    }

    private suspend fun writeBytes(token: VaultSessionToken, bytes: ByteArray, open: () -> OutputStream) {
        try {
            currentCoroutineContext().ensureActive()
            session.requireCurrent(token)
            open().use { output ->
                var offset = 0
                while (offset < bytes.size) {
                    currentCoroutineContext().ensureActive()
                    session.requireCurrent(token)
                    val count = minOf(CHUNK, bytes.size - offset)
                    output.write(bytes, offset, count)
                    offset += count
                }
                session.requireCurrent(token)
            }
            session.requireCurrent(token)
        } finally {
            bytes.fill(0)
        }
    }

    private companion object { const val CHUNK = 4096 }
}
