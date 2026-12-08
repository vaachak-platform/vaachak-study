package org.vaachak.study.core

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import java.util.zip.ZipFile
import org.junit.Test

class EpubBoundaryRegressionTest {
    private val fixture = File("src/androidTest/assets/s024d/corpus-shape.epub")

    @Test fun snapshotFailureRemovesPreparedPublication() = cleanupFailure(blockPrepared = false)

    @Test fun bothCleanupFailuresAreReported() = cleanupFailure(blockPrepared = true)

    @Test fun lateCancellationReportsFailedPreparedCleanup() = cleanupFailure(blockPrepared = true, cancel = true)

    private fun cleanupFailure(blockPrepared: Boolean, cancel: Boolean = false) {
        val directory = Files.createTempDirectory("epub-cleanup-test-").toFile()
        val bytes = fixture.readBytes()
        val scope = EpubBoundary.Scope("profile-a", "document-a", EpubBoundary.sha(bytes))
        val grant = EpubBoundary.Grant(scope.profile, scope)
        try {
            var total = 0
            EpubBoundary.prepare(grant, scope, directory, { bytes.inputStream() }, { total++ }).use { }
            check(total > 0 && directory.list().orEmpty().isEmpty())
            var calls = 0
            val failure = runCatching {
                EpubBoundary.prepare(grant, scope, directory, { bytes.inputStream() }, {
                    if (++calls == total) {
                        val files = directory.listFiles().orEmpty()
                        if (!cancel) blockDeletion(files.single { it.name.startsWith("source-") })
                        if (blockPrepared) blockDeletion(files.single { it.name.startsWith("prepared-") })
                        if (cancel) throw CancellationException("Synthetic cancellation")
                    }
                }).use { }
            }.exceptionOrNull()
            check(calls == total)
            checkNotNull(failure)
            check(failure.message == if (cancel) "Synthetic cancellation" else "Snapshot cleanup failed")
            check(failure.suppressed.map { it.message } == if (blockPrepared) {
                listOf("Prepared publication cleanup failed")
            } else emptyList<String>())
            check(directory.listFiles().orEmpty().count { it.name.startsWith("prepared-") } ==
                if (blockPrepared) 1 else 0)
        } finally {
            check(directory.deleteRecursively())
        }
    }

    private fun blockDeletion(file: File) {
        check(file.delete() && file.mkdir())
        File(file, "marker").writeText("synthetic")
    }

    @Test fun jfifFieldsAreReadInOrder() {
        val jpeg = ZipFile(fixture).use { zip ->
            zip.getInputStream(zip.getEntry("OPS/images/green.jpg")).use { it.readBytes() }
        }
        check(BoundedJpeg.pixels(jpeg) { } > 0)
        val malformed = listOf(11 to 2, 12 to 3, 13 to 3, 15 to 0, 17 to 0, 18 to 1, 19 to 1)
        for ((offset, value) in malformed) {
            val bytes = jpeg.copyOf().apply { this[offset] = value.toByte() }
            val failure = runCatching { BoundedJpeg.pixels(bytes) { } }.exceptionOrNull()
            check(failure is EpubBoundary.Rejected && failure.reason == "jpeg-jfif")
        }
    }
}
