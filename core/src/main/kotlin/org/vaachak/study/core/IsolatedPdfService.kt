package org.vaachak.study.core

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import android.os.SharedMemory
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.IOException

/** The only PdfRenderer constructor in production. No repository or Hilt injection. */
class IsolatedPdfService : Service() {
    private lateinit var worker: HandlerThread
    private lateinit var endpoint: Messenger

    override fun onCreate() {
        super.onCreate()
        worker = HandlerThread("study-pdf-probe").apply { start() }
        endpoint = Messenger(Handler(worker.looper) { message ->
            handleProbe(message)
            true
        })
    }

    override fun onBind(intent: Intent): IBinder = endpoint.binder

    override fun onDestroy() {
        worker.quitSafely()
        super.onDestroy()
    }

    private fun handleProbe(message: Message) {
        val privateReadable = File(applicationInfo.dataDir).canRead()
        val internetGranted = checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED
        val authorized = Process.isIsolated() && !privateReadable && !internetGranted &&
            message.sendingUid == applicationInfo.uid
        val descriptor = message.obj as? ParcelFileDescriptor
        val result = processRequest(message, descriptor, authorized)
        val reply = Message.obtain(null, PdfProbeProtocol.RESULT, result.status, result.pages).apply {
            data = Bundle().apply {
                putInt(PdfProbeProtocol.PID, Process.myPid())
                putBoolean(PdfProbeProtocol.PRIVATE_READ, privateReadable)
                putBoolean(PdfProbeProtocol.INTERNET, internetGranted)
                result.raster?.let { putRasterInfo(it) }
                result.text?.let { putTextReply(it) }
            }
        }
        PdfWorkerCoverage.attach(message, reply, authorized)
        try {
            message.replyTo?.send(reply)
        } catch (_: RemoteException) {
            // The client may have cancelled or died. No retry and no sensitive diagnostic.
        }
    }
}

internal fun interface PdfCoverageObserver {
    fun attach(request: Message, reply: Message, authorized: Boolean)
}

private data class ProbeOutcome(val status: Int, val pages: Int = 0, val raster: PdfRasterInfo? = null,
                                val text: PdfTextReply? = null)

private fun processRequest(message: Message, descriptor: ParcelFileDescriptor?, authorized: Boolean): ProbeOutcome {
    // Decode and close the transferred shared-memory handle even for a rejected request.
    val memory = renderMemory(message.data)
    return memory.use {
        if (descriptor == null) ProbeOutcome(PdfProbeProtocol.INVALID)
        else dispatchDescriptor(message, descriptor, authorized, memory)
    }
}

private fun dispatchDescriptor(
    message: Message, descriptor: ParcelFileDescriptor, authorized: Boolean, memory: SharedMemory?,
): ProbeOutcome {
    val request = if (message.what == PdfProbeProtocol.RENDER && memory != null) {
        decodeRenderRequest(message.data, memory)
    } else null
    val text = if (message.what == PdfProbeProtocol.TEXT && memory == null) message.data.textRequest() else null
    val allowed = authorized && when (message.what) {
        PdfProbeProtocol.PROBE -> memory == null
        PdfProbeProtocol.RENDER -> request != null && request.memory.size == request.spec.bytes
        PdfProbeProtocol.TEXT -> text != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        else -> false
    }
    return inspectDescriptor(descriptor, allowed, request, text)
}

private fun inspectDescriptor(
    descriptor: ParcelFileDescriptor, allowed: Boolean, request: PdfRenderRequest?, text: PdfTextRequest?,
): ProbeOutcome {
    var transferred = false
    return try {
        if (!allowed || !readOnlyRegularFile(descriptor)) {
            ProbeOutcome(PdfProbeProtocol.UNSAFE)
        } else {
            val renderer = PdfRenderer(descriptor).also { transferred = true }
            renderer.use { rendererOutcome(it, request, text) }
        }
    } catch (_: SecurityException) {
        ProbeOutcome(PdfProbeProtocol.LOCKED)
    } catch (_: IOException) {
        ProbeOutcome(PdfProbeProtocol.INVALID)
    } catch (_: IllegalArgumentException) {
        ProbeOutcome(PdfProbeProtocol.INVALID)
    } catch (_: ErrnoException) {
        ProbeOutcome(PdfProbeProtocol.UNSAFE)
    } finally {
        // PdfRenderer owns the incoming descriptor only after successful construction.
        if (!transferred) descriptor.close()
    }
}

private fun rendererOutcome(renderer: PdfRenderer, request: PdfRenderRequest?, text: PdfTextRequest?): ProbeOutcome {
    val count = renderer.pageCount
    return when {
        count <= 0 -> ProbeOutcome(PdfProbeProtocol.INVALID)
        text != null -> textOutcome(renderer, text)
        request == null -> ProbeOutcome(PdfProbeProtocol.OK, count)
        else -> PdfPageWorker.render(renderer, request)?.let { ProbeOutcome(PdfProbeProtocol.OK, count, it) }
            ?: ProbeOutcome(PdfProbeProtocol.INVALID)
    }
}

private fun textOutcome(renderer: PdfRenderer, request: PdfTextRequest): ProbeOutcome {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || request.first !in 0 until renderer.pageCount) {
        return ProbeOutcome(PdfProbeProtocol.INVALID)
    }
    return ProbeOutcome(PdfProbeProtocol.OK, renderer.pageCount, text = PdfTextWorker.read(renderer, request))
}

private fun readOnlyRegularFile(descriptor: ParcelFileDescriptor): Boolean {
    val fd = descriptor.fileDescriptor
    val flags = Os.fcntlInt(fd, OsConstants.F_GETFL, 0)
    val stat = Os.fstat(fd)
    return (flags and OsConstants.O_ACCMODE) == OsConstants.O_RDONLY &&
        OsConstants.S_ISREG(stat.st_mode) && stat.st_size in 1..LibraryRules.MAX_BYTES
}
