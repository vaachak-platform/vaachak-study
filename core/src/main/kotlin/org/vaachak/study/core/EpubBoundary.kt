package org.vaachak.study.core

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64

/** Bounded passive EPUB admission. No original markup reaches the renderer. */
internal object EpubBoundary {
    const val POLICY = "strict-epub-v1"
    const val ADMISSION_REVISION = "strict-epub-compat-v4"
    private const val PREPARED_CLEANUP_FAILED = "Prepared publication cleanup failed"
    private const val MAX_LOCATOR_RECORD = 12_000
    private const val LOCATOR_FIELDS = 8
    private const val LOCATOR_IDENTITY_FIELDS = 6
    private const val LOCATOR_PAYLOAD_INDEX = 7
    class Rejected(val reason: String, cause: Throwable? = null) : IllegalArgumentException(reason, cause)
    data class Scope(val profile: String, val document: String, val sha256: String)
    data class Grant(val activeProfile: String, val scope: Scope)
    class Prepared internal constructor(val file: File, val scope: Scope, val spine: List<String>) : AutoCloseable {
        override fun close() { check(!file.exists() || file.delete()) { PREPARED_CLEANUP_FAILED } }
    }
    fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
        "%02x".format(it.toInt() and UNSIGNED_BYTE_MASK) }
    private fun authorize(grant: Grant, requested: Scope) {
        need(grant.scope == requested && grant.activeProfile == requested.profile &&
            subject.matches(requested.profile) && subject.matches(requested.document) &&
                digestPattern.matches(requested.sha256), "scope")
    }
    /** Caller supplies the repository's trusted private workspace and grant. */
    fun prepare(
        grant: Grant, requested: Scope, directory: File, open: () -> InputStream,
        checkpoint: () -> Unit = {},
    ): Prepared {
        authorize(grant, requested)
        need(directory.isDirectory, "private-directory")
        val snapshot = Files.createTempFile(directory.toPath(), "source-", ".epub").toFile()
        var result: File? = null
        val outcome = runCatching {
            need(snapshotSource(snapshot, open, checkpoint) == requested.sha256, "source-hash")
            val entries = readArchive(snapshot, checkpoint)
            val spine = EpubPackageAdmission(entries, checkpoint).verify()
            checkpoint()
            val output = Files.createTempFile(directory.toPath(), "prepared-", ".epub").toFile()
            result = output
            writePrepared(output, entries, checkpoint)
            checkpoint()
            Prepared(output, requested, spine)
        }
        outcome.exceptionOrNull()?.let { failure ->
            if (result?.delete() == false) {
                failure.addSuppressed(IllegalStateException(PREPARED_CLEANUP_FAILED))
            }
        }
        if (!snapshot.delete()) {
            val failure = IllegalStateException("Snapshot cleanup failed")
            result?.let { prepared ->
                if (prepared.exists() && !prepared.delete()) {
                    failure.addSuppressed(IllegalStateException(PREPARED_CLEANUP_FAILED))
                }
            }
            throw failure
        }
        return outcome.getOrThrow()
    }
    /** Versioned locator envelope; caller validates actual Readium JSON href against the envelope before use. */
    fun encodeLocator(scope: Scope, spine: List<String>, href: String, payload: String): String {
        need(digestPattern.matches(scope.sha256) && subject.matches(scope.profile) &&
            subject.matches(scope.document) && href in spine && payload.toByteArray().size in 1..EPUB_BUFFER_SIZE,
            "locator")
        fun b64(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray())
        return "epub:v1:$POLICY:${scope.profile}:${scope.document}:${scope.sha256}:${b64(href)}:${b64(payload)}"
    }
    fun decodeLocator(record: String, grant: Grant, scope: Scope, spine: List<String>): Pair<String, String> {
        authorize(grant, scope); need(record.length <= MAX_LOCATOR_RECORD, "locator-size")
        val p = record.split(':'); need(p.size == LOCATOR_FIELDS && p.take(LOCATOR_IDENTITY_FIELDS) == listOf("epub",
            "v1", POLICY, scope.profile, scope.document, scope.sha256), "locator-identity")
        fun decode(s: String): String = utf8(Base64.getUrlDecoder().decode(s))
        val href = decode(p[LOCATOR_IDENTITY_FIELDS]); val payload = decode(p[LOCATOR_PAYLOAD_INDEX]);
            need(encodeLocator(scope, spine, href, payload) == record, "locator")
        return href to payload
    }
}
