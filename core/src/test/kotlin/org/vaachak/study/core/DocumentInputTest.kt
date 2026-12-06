package org.vaachak.study.core

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocumentInputTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun boundedCopyPreservesBytesAndHashes() = runBlocking {
        val file = temp.newFile()
        val bytes = "abc".encodeToByteArray()
        val result = DocumentInput.copy(ByteArrayInputStream(bytes), file, 3)
        assertEquals(3L, result.size)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", result.sha256)
        assertArrayEquals(bytes, file.readBytes())
    }

    @Test fun rejectsEmptyOversizeAndBrokenProviders() {
        val file: File = temp.newFile()
        assertThrows(ImportFailure::class.java) {
            runBlocking { DocumentInput.copy(ByteArrayInputStream(byteArrayOf()), file) }
        }
        assertThrows(ImportFailure::class.java) {
            runBlocking { DocumentInput.copy(ByteArrayInputStream(byteArrayOf(1, 2)), file, 1) }
        }
        val broken = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
        }
        assertThrows(ImportFailure::class.java) { runBlocking { DocumentInput.copy(broken, file) } }
    }

    @Test fun cleanupStageDeletesFileAndIgnoresAbsentPath() {
        val stage = temp.newFile()
        var deferred = 0
        DocumentInput.cleanupStage(stage) { deferred++ }
        assertFalse(stage.exists())
        DocumentInput.cleanupStage(stage) { deferred++ }
        assertEquals(0, deferred)
    }

    @Test fun cleanupStageReportsFailureWithoutDiscardingRecoverableData() {
        val stage = temp.newFolder()
        val child = File(stage, "retained").apply { writeText("data") }
        var deferred = 0
        DocumentInput.cleanupStage(stage) { deferred++ }
        assertEquals(1, deferred)
        assertTrue(child.exists())
        assertEquals("data", child.readText())
    }
}
