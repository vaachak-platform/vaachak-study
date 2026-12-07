package org.vaachak.study.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfIsolationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Suppress("DEPRECATION") // Platform compatibility for the API 30–32 int-flags overload only.
    @Test fun nonExportedIsolatedManifest() {
        val component = ComponentName(context, IsolatedPdfService::class.java)
        val service = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getServiceInfo(component, PackageManager.ComponentInfoFlags.of(0))
        } else {
            context.packageManager.getServiceInfo(component, 0)
        }
        assertFalse(service.exported)
        assertTrue(service.flags and ServiceInfo.FLAG_ISOLATED_PROCESS != 0)
        assertFalse(Process.isIsolated())
    }

    @Test fun actualWorkerUidAndReadOnlyDescriptor(): Unit = runBlocking {
        val file = fixture()
        val original = file.readBytes()
        val output = coverageDirectory()
        try {
            assertTrue(File(context.applicationInfo.dataDir).canRead())
            val result = probe(file, ParcelFileDescriptor.MODE_READ_ONLY, output?.resolve("worker-valid.ec"))
            result.requireIsolation(Process.myUid(), Process.myPid())
            result.requireValidPdf()
            assertNotEquals(Process.myUid(), result.workerUid)
            assertNotEquals(Process.myPid(), result.workerPid)
            assertFalse(result.privateReadable)
            assertFalse(result.internetGranted)
            assertTrue(result.pages > 0)
            assertArrayEquals(original, file.readBytes())
            val rejected = probe(file, ParcelFileDescriptor.MODE_READ_WRITE, output?.resolve("worker-writable.ec"))
            rejected.requireIsolation(Process.myUid(), Process.myPid())
            assertEquals(PdfProbeProtocol.UNSAFE, rejected.status)
            assertArrayEquals(original, file.readBytes())
            // A recognizable but truncated PDF exercises the actual native parser failure path.
            file.writeText("%PDF-1.7\n")
            val malformed = probe(file, ParcelFileDescriptor.MODE_READ_ONLY, output?.resolve("worker-malformed.ec"))
            malformed.requireIsolation(Process.myUid(), Process.myPid())
            assertEquals(PdfProbeProtocol.INVALID, malformed.status)
            InstrumentationRegistry.getInstrumentation().context.assets.open("s02/locked.pdf").use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            val locked = probe(file, ParcelFileDescriptor.MODE_READ_ONLY, output?.resolve("worker-locked.ec"))
            locked.requireIsolation(Process.myUid(), Process.myPid())
            assertEquals(PdfProbeProtocol.LOCKED, locked.status)
            file.writeBytes(original)
            // A normal rejected request does not poison a later valid probe.
            assertEquals(12, PdfProbeClient.inspect(context, file))
        } finally {
            check(file.delete())
        }
    }

    private suspend fun probe(file: File, mode: Int, target: File? = null): PdfProbeReply =
        ParcelFileDescriptor.open(file, mode).use { descriptor ->
            withTimeout(PdfProbeProtocol.TIMEOUT_MS) {
                if (target == null) PdfProbeSession(context).exchange(descriptor)
                else capture(descriptor, target)
            }
        }

    private suspend fun capture(descriptor: ParcelFileDescriptor, target: File): PdfProbeReply {
        val snapshot = CompletableDeferred<ByteArray>()
        val reply = PdfProbeSession(context, snapshot).exchange(descriptor)
        reply.requireIsolation(Process.myUid(), Process.myPid())
        writeSnapshot(target, snapshot.await())
        return reply
    }

    private fun writeSnapshot(target: File, bytes: ByteArray) {
        check(!target.exists()) { "Use a fresh coverage output directory" }
        check(bytes.size in 1..PdfProbeProtocol.MAX_COVERAGE_BYTES)
        target.writeBytes(bytes)
    }

    private fun coverageDirectory(): File? {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("vaachakPdfCoverageCapture") != "true") return null
        val path = checkNotNull(args.getString("additionalTestOutputDir")) {
            "Enable Android additional test output for worker coverage capture"
        }
        return File(path).apply { check(isDirectory || mkdirs()) }
    }

    private fun fixture(): File = File.createTempFile("pdf-isolation-", ".pdf", context.cacheDir).apply {
        InstrumentationRegistry.getInstrumentation().context.assets.open("s02/text.pdf").use { input ->
            outputStream().use { output -> input.copyTo(output) }
        }
    }
}
