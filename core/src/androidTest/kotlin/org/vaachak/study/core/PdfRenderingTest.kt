package org.vaachak.study.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SharedMemory
import android.os.SystemClock
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfRenderingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun isolatedRasterAndPageRejection() = runBlocking {
        val file = File.createTempFile("pdf-render-", ".pdf", context.cacheDir)
        val original = asset("text.pdf")
        file.writeBytes(original)
        val output = outputDirectory()
        try {
            val valid = exchange(file, PdfRasterSpec(0, 612, 792), output?.resolve("worker-render.ec"))
            assertEquals(PdfProbeProtocol.OK, valid.reply.status)
            assertEquals(12, valid.reply.pages)
            assertEquals(PdfRasterInfo(0, 612, 792, 612, 792), valid.reply.raster)
            assertTrue(valid.hasInk)
            val rejected = exchange(file, PdfRasterSpec(12, 612, 792), output?.resolve("worker-page-rejected.ec"))
            assertEquals(PdfProbeProtocol.INVALID, rejected.reply.status)
            assertNull(rejected.reply.raster)
            assertArrayEquals(original, file.readBytes())
            output?.let {
                val result = JSONObject().put("worker_render_ms", valid.millis)
                    .put("worker_post_render_pss_kib", valid.workerPss)
                    .put("raster_bytes", PdfRasterSpec(0, 612, 792).bytes)
                writeNew(it.resolve("pdf-worker-render-metrics.json"), result.toString().encodeToByteArray())
            }
        } finally {
            check(file.delete())
        }
        Unit
    }

    @Test fun authorizedSessionRenderResumeAndRemoval() = runBlocking {
        ReaderFixture(context).use { fixture ->
            val original = asset("text.pdf")
            val document = fixture.importDocument("text.pdf", original)
            val session = fixture.repository.openPdf(fixture.a, document.id)
            val hostBefore = Debug.getPss()
            val timings = mutableListOf<Long>()
            session.use { verifySession(it, timings) }
            assertArrayEquals(original, fixture.file(document).readBytes())
            rejectsImport { session.render(0, 100, 100) }
            verifyResume(fixture, document)
            outputDirectory()?.let { writeReaderMetrics(it, timings, hostBefore) }
        }
        Unit
    }

    @Test fun studyToolsKeepBookmarksAndTextBoundToPrivateEdition() = runBlocking {
        ReaderFixture(context).use { fixture ->
            val document = fixture.importDocument("text.pdf", asset("text.pdf"))
            val anchor = fixture.repository.openPdf(fixture.a, document.id).use { session ->
                assertTrue(session.bookmarks().isEmpty())
                session.setBookmark(2, true)
                session.setBookmark(2, true)
                assertEquals(listOf(2), session.bookmarks())
                rejectsArgument { session.setBookmark(12, true) }
                if (session.textAvailable) {
                    val page = session.pageText(0)
                    assertEquals(0, page.page)
                    assertTrue(page.text.isNotBlank())
                    val term = page.text.trim().split(Regex("\\s+")).first().take(30)
                    assertTrue(0 in session.search(term).matchingPages)
                    outputDirectory()?.let { captureTextCoverage(fixture.file(document), term, it) }
                } else rejectsImport { session.pageText(0) }
                session.anchor(2)
            }
            fixture.repository.openPdf(fixture.a, document.id).use { session ->
                assertEquals(2, session.resolve(anchor))
                val file = fixture.file(document)
                val original = file.readBytes()
                try {
                    val changed = original.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
                    file.writeBytes(changed)
                    rejectsImport { session.resolve(anchor) }
                } finally { file.writeBytes(original) }
                assertEquals(listOf(2), session.bookmarks())
                session.setBookmark(2, false)
                assertTrue(session.bookmarks().isEmpty())
                session.setBookmark(3, true)
                fixture.db.profiles().activate(fixture.b)
                rejectsImport { session.bookmarks() }
                rejectsImport { session.resolve(anchor) }
                fixture.db.profiles().activate(fixture.a)
                fixture.repository.remove(fixture.a, document.id)
                assertTrue(fixture.db.pdfBookmarks().pages(fixture.a, document.id, document.sha256).isEmpty())
                rejectsImport { session.setBookmark(1, true) }
            }
        }
    }

    @Test fun rejectsNonPdfMissingAndPendingCopies() = runBlocking {
        ReaderFixture(context).use { fixture ->
            val epub = fixture.importDocument("book.epub", asset("book.epub"))
            rejectsImport { fixture.repository.openPdf(fixture.a, epub.id) }
            val pdf = fixture.importDocument("text.pdf", asset("text.pdf"))
            rejectsImport { fixture.repository.openPdf(fixture.b, pdf.id) }
            fixture.db.library().markRemoval(fixture.a, pdf.id)
            rejectsImport { fixture.repository.openPdf(fixture.a, pdf.id) }
            fixture.repository.remove(fixture.a, pdf.id)
            val second = fixture.importDocument("text.pdf", asset("text.pdf"))
            check(fixture.file(second).delete())
            rejectsImport { fixture.repository.openPdf(fixture.a, second.id) }
        }
    }

    private suspend fun captureTextCoverage(file: File, term: String, output: File) {
        val requests = listOf("worker-text.ec" to PdfTextRequest(0, 1, null),
            "worker-search.ec" to PdfTextRequest(0, PDF_SEARCH_BATCH, term))
        for ((name, request) in requests) {
            val coverage = CompletableDeferred<ByteArray>()
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                withTimeout(PdfProbeProtocol.TIMEOUT_MS) {
                    val reply = PdfProbeSession(context, coverage).exchange(descriptor, text = request)
                    reply.requireIsolation(Process.myUid(), Process.myPid())
                    assertEquals(PdfProbeProtocol.OK, reply.status)
                    assertNull(reply.raster)
                    checkNotNull(reply.text).requireMatches(request, 12)
                    writeNew(output.resolve(name), coverage.await())
                }
            }
        }
    }

    private suspend fun verifySession(session: PdfReaderSession, timings: MutableList<Long>) {
        assertEquals(12, session.pageCount)
        assertEquals(0, session.initialPage)
        val first = timedPage(session, 0, timings)
        val last = timedPage(session, 11, timings)
        val repeat = timedPage(session, 0, timings)
        assertRasterContent(first, last, repeat)
        session.savePage(11)
        rejectsArgument { session.render(12, 100, 100) }
        rejectsArgument { session.render(0, 2049, 100) }
    }

    private suspend fun verifyResume(fixture: ReaderFixture, document: LibraryDocument) {
        fixture.repository.openPdf(fixture.a, document.id).use { resumed ->
            assertEquals(11, resumed.initialPage)
            fixture.db.profiles().activate(fixture.b)
            rejectsImport { resumed.render(0, 100, 100) }
            rejectsImport { resumed.savePage(0) }
            fixture.db.profiles().activate(fixture.a)
            fixture.repository.remove(fixture.a, document.id)
            rejectsImport { resumed.render(0, 100, 100) }
        }
    }

    private fun writeReaderMetrics(folder: File, timings: List<Long>, hostBefore: Long) {
        val result = JSONObject().put("render_ms", org.json.JSONArray(timings))
            .put("host_pss_before_kib", hostBefore).put("host_pss_after_kib", Debug.getPss())
            .put("raster_max_bytes", PdfRasterSpec(0, 612, 792).bytes)
        writeNew(folder.resolve("pdf-reader-render-metrics.json"), result.toString().encodeToByteArray())
    }

    private suspend fun exchange(file: File, spec: PdfRasterSpec, target: File?): RenderTestResult {
        return SharedMemory.create("pdf-render-test", spec.bytes).use { memory ->
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                renderRequest(descriptor, PdfRenderRequest(spec, memory), target)
            }
        }
    }

    private suspend fun renderRequest(
        descriptor: ParcelFileDescriptor, request: PdfRenderRequest, target: File?,
    ): RenderTestResult = withTimeout(PdfProbeProtocol.TIMEOUT_MS) {
        val coverage = target?.let { CompletableDeferred<ByteArray>() }
        val pss = target?.let { CompletableDeferred<Long>() }
        val start = SystemClock.elapsedRealtime()
        val reply = PdfProbeSession(context, coverage, pss).exchange(descriptor, request)
        val millis = SystemClock.elapsedRealtime() - start
        reply.requireIsolation(Process.myUid(), Process.myPid())
        if (target != null) writeNew(target, checkNotNull(coverage).await())
        val ink = renderedInk(reply, request)
        RenderTestResult(reply, millis, pss?.await() ?: -1L, ink)
    }

    private fun renderedInk(reply: PdfProbeReply, request: PdfRenderRequest): Boolean {
        val info = reply.raster ?: return false
        info.requireMatches(request.spec, reply.pages)
        val raster = PdfPageRaster(reply.pages, info, readRaster(request.memory, info.bytes))
        val bitmap = raster.toBitmap()
        return try { hasInk(bitmap) } finally { bitmap.recycle() }
    }
}

private data class RenderTestResult(
    val reply: PdfProbeReply, val millis: Long, val workerPss: Long, val hasInk: Boolean,
)

private class ReaderFixture(context: Context) : AutoCloseable {
    val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
    val repository = LibraryRepository(db, context, Dispatchers.IO)
    val a = UUID.randomUUID().toString()
    val b = UUID.randomUUID().toString()
    private val root = File(context.noBackupFilesDir, "study-documents-v1")

    init {
        runBlocking {
            db.profiles().insert(Profile(a, "A", true))
            db.profiles().insert(Profile(b, "B", false))
        }
    }

    suspend fun importDocument(name: String, bytes: ByteArray): LibraryDocument =
        (repository.importStream(a, name) { bytes.inputStream() } as ImportResult.Added).document

    fun file(document: LibraryDocument): File = File(File(root, a), "${document.id}.document")

    override fun close() {
        db.close()
        for (profile in listOf(a, b)) check(File(root, profile).deleteRecursively())
    }
}

private suspend fun timedPage(session: PdfReaderSession, page: Int, timings: MutableList<Long>): PdfPageRaster {
    val start = SystemClock.elapsedRealtime()
    val raster = session.render(page, 612, 792)
    timings.add(SystemClock.elapsedRealtime() - start)
    assertEquals(page, raster.pageIndex)
    assertEquals(12, raster.pageCount)
    assertEquals(612, raster.width)
    assertEquals(792, raster.height)
    return raster
}

private fun assertRasterContent(first: PdfPageRaster, last: PdfPageRaster, repeat: PdfPageRaster) {
    val a = first.toBitmap()
    val b = last.toBitmap()
    val c = repeat.toBitmap()
    try {
        assertTrue(hasInk(a))
        assertTrue(hasInk(b))
        assertFalse(a.sameAs(b))
        assertTrue(a.sameAs(c))
    } finally {
        a.recycle()
        b.recycle()
        c.recycle()
    }
}

private fun hasInk(bitmap: Bitmap): Boolean {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return pixels.any { it != Color.WHITE } && pixels.any { it == Color.WHITE }
}

private fun asset(name: String): ByteArray = InstrumentationRegistry.getInstrumentation().context.assets
    .open("s02/$name").use { it.readBytes() }

private fun outputDirectory(): File? {
    val args = InstrumentationRegistry.getArguments()
    if (args.getString("vaachakPdfCoverageCapture") != "true") return null
    val path = checkNotNull(args.getString("additionalTestOutputDir"))
    return File(path).apply { check(isDirectory || mkdirs()) }
}

private fun writeNew(target: File, bytes: ByteArray) {
    check(!target.exists() && bytes.isNotEmpty())
    target.writeBytes(bytes)
}

private fun rejectsImport(block: suspend () -> Unit) {
    assertThrows(ImportFailure::class.java) { runBlocking { block() } }
}

private fun rejectsArgument(block: suspend () -> Unit) {
    assertThrows(IllegalArgumentException::class.java) { runBlocking { block() } }
}
