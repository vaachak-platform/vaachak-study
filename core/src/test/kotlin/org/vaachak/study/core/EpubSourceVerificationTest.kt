package org.vaachak.study.core

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test

class EpubSourceVerificationTest {
    private val profile = "00000000-0000-0000-0000-000000000001"
    private val document = "00000000-0000-0000-0000-000000000002"
    private val bytes = "synthetic local copy".toByteArray()
    private val identity = EpubIdentity(profile, document,
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) })

    @Test fun verifiesActualBytesAndRejectsChangedSource() = runBlocking {
        val root = Files.createTempDirectory("epub-source-").toFile()
        try {
            val source = File(File(root, profile).apply { mkdir() }, "$document.document")
            source.writeBytes(bytes)
            EpubSourceVerification.verify(root, identity, bytes.size.toLong())
            source.writeBytes(bytes.reversedArray())
            assertThrows(ImportFailure::class.java) {
                runBlocking { EpubSourceVerification.verify(root, identity, bytes.size.toLong()) }
            }
            source.writeBytes(bytes)
            assertThrows(ImportFailure::class.java) {
                runBlocking { EpubSourceVerification.verify(root, identity, bytes.size.toLong() + 1) }
            }
            source.delete()
            assertThrows(ImportFailure::class.java) {
                runBlocking { EpubSourceVerification.verify(root, identity, bytes.size.toLong()) }
            }
        } finally { root.deleteRecursively() }
        Unit
    }

    @Test fun refusesSymlinksAndInvalidSize() {
        val root = Files.createTempDirectory("epub-source-").toFile()
        try {
            val external = File(root, "elsewhere").apply { writeBytes(bytes) }
            val source = File(File(root, profile).apply { mkdir() }, "$document.document")
            Files.createSymbolicLink(source.toPath(), external.toPath())
            assertThrows(ImportFailure::class.java) {
                EpubSourceVerification.file(root, identity, bytes.size.toLong())
            }
            assertThrows(ImportFailure::class.java) { EpubSourceVerification.file(root, identity, 0) }
            assertThrows(ImportFailure::class.java) {
                EpubSourceVerification.file(root, identity, 16L * 1024 * 1024 + 1)
            }
        } finally { root.deleteRecursively() }
    }
}
