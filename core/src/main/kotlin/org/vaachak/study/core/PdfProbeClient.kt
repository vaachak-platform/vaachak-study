package org.vaachak.study.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import android.os.SharedMemory
import java.io.File
import kotlinx.coroutines.CompletableDeferred

internal object PdfProbeClient {
    private val gate = PdfProbeGate(PdfProbeProtocol.TIMEOUT_MS)

    suspend fun inspect(context: Context, file: File): Int {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            val reply = gate.execute {
                PdfProbeSession(context.applicationContext).exchange(descriptor).also {
                    it.requireIsolation(Process.myUid(), Process.myPid())
                    ensureImport(it.raster == null && it.text == null, "Unexpected PDF content response.")
                }
            }
            // An ordinary malformed or locked file does not quarantine a healthy transport.
            reply.requireValidPdf()
            return reply.pages
        }
    }

    suspend fun render(context: Context, file: File, spec: PdfRasterSpec, count: Int): PdfPageRaster {
        val result = gate.execute {
            RasterExchange(renderExchange(context, file, spec, count))
        }
        // Rejected pages do not quarantine an otherwise healthy transport.
        return result.page ?: throw ImportFailure("PDF page could not be rendered.")
    }

    suspend fun text(context: Context, file: File, request: PdfTextRequest, count: Int): PdfTextReply {
        val reply = gate.execute {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfProbeSession(context.applicationContext).exchange(descriptor, text = request).also {
                    it.requireIsolation(Process.myUid(), Process.myPid())
                    if (it.status == PdfProbeProtocol.OK) {
                        ensureImport(it.pages == count && it.raster == null, "Invalid PDF text response.")
                        requireNotNull(it.text).requireMatches(request, count)
                    }
                }
            }
        }
        reply.requireValidPdf()
        return checkNotNull(reply.text)
    }

    private suspend fun renderExchange(context: Context, file: File, spec: PdfRasterSpec, count: Int): PdfPageRaster? =
        SharedMemory.create("study-pdf-raster", spec.bytes).use { memory ->
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                exchangeRaster(context, descriptor, PdfRenderRequest(spec, memory), count)
            }
        }

    private suspend fun exchangeRaster(
        context: Context, descriptor: ParcelFileDescriptor, request: PdfRenderRequest, count: Int,
    ): PdfPageRaster? {
        val reply = PdfProbeSession(context.applicationContext).exchange(descriptor, request)
        reply.requireIsolation(Process.myUid(), Process.myPid())
        if (reply.status != PdfProbeProtocol.OK) return null
        ensureImport(reply.pages == count, "PDF page count changed.")
        ensureImport(reply.text == null, "Unexpected PDF text response.")
        val info = reply.raster ?: throw ImportFailure("Missing PDF raster response.")
        info.requireMatches(request.spec, count)
        return PdfPageRaster(count, info, readRaster(request.memory, info.bytes))
    }
}

/** One connection and one reply channel per request; never reused after completion. */
internal class PdfProbeSession(
    private val context: Context,
    private val coverage: CompletableDeferred<ByteArray>? = null,
    private val workerPss: CompletableDeferred<Long>? = null,
) : ServiceConnection {
    private val connected = CompletableDeferred<Messenger>()
    private val result = CompletableDeferred<PdfProbeReply>()
    private val receiver = Messenger(Handler(Looper.getMainLooper()) { message ->
        receive(message)
        true
    })

    suspend fun exchange(descriptor: ParcelFileDescriptor, raster: PdfRenderRequest? = null,
                         text: PdfTextRequest? = null): PdfProbeReply {
        require(raster == null || text == null)
        val intent = Intent(context, IsolatedPdfService::class.java)
        var bound = false
        var unbindFailed = false
        val reply = try {
            bound = context.bindService(intent, Context.BIND_AUTO_CREATE, context.mainExecutor, this)
            ensureImport(bound, "PDF service could not start.")
            val service = connected.await()
            val operation = when {
                text != null -> PdfProbeProtocol.TEXT
                raster != null -> PdfProbeProtocol.RENDER
                else -> PdfProbeProtocol.PROBE
            }
            val request = Message.obtain(null, operation).apply {
                obj = descriptor
                replyTo = receiver
                if (coverage != null) data.putBoolean(PdfProbeProtocol.COVERAGE_REQUEST, true)
                raster?.let { data.putRenderRequest(it) }
                text?.let { data.putTextRequest(it) }
            }
            service.send(request)
            result.await()
        } catch (_: RemoteException) {
            throw ImportFailure("PDF service disconnected. Restart Study before trying again.")
        } finally {
            connected.cancel()
            result.cancel()
            try {
                // Even an unsuccessful bind can have registered a connection.
                context.unbindService(this)
            } catch (_: IllegalArgumentException) {
                unbindFailed = bound
            }
        }
        ensureImport(!unbindFailed, "PDF service could not be released. Restart Study before trying again.")
        return reply
    }

    override fun onServiceConnected(name: ComponentName, service: IBinder) {
        connected.complete(Messenger(service))
    }

    override fun onServiceDisconnected(name: ComponentName) = disconnected()
    override fun onBindingDied(name: ComponentName) = disconnected()
    override fun onNullBinding(name: ComponentName) = disconnected()

    private fun disconnected() {
        val failure = ImportFailure("PDF service disconnected. Restart Study before trying again.")
        connected.completeExceptionally(failure)
        result.completeExceptionally(failure)
    }

    private fun receive(message: Message) {
        if (message.what != PdfProbeProtocol.RESULT) {
            disconnected()
            return
        }
        val data = message.data
        coverage?.let { receiveCoverage(data, it) }
        workerPss?.complete(data.getLong(PdfProbeProtocol.WORKER_PSS, -1L))
        result.complete(PdfProbeReply(message.arg1, message.arg2, message.sendingUid,
            data.getInt(PdfProbeProtocol.PID, -1), data.getBoolean(PdfProbeProtocol.PRIVATE_READ, true),
            data.getBoolean(PdfProbeProtocol.INTERNET, true),
            if (data.containsKey(PdfProbeProtocol.PAGE)) data.rasterInfo() else null, data.textReply()))
    }
}

private fun receiveCoverage(data: Bundle, target: CompletableDeferred<ByteArray>) {
    val bytes = data.getByteArray(PdfProbeProtocol.COVERAGE_DATA)
    if (bytes != null && bytes.size in 1..PdfProbeProtocol.MAX_COVERAGE_BYTES) {
        target.complete(bytes)
    } else {
        target.completeExceptionally(ImportFailure("Isolated worker coverage snapshot unavailable."))
    }
}

private data class RasterExchange(val page: PdfPageRaster?)

private fun Bundle.putRenderRequest(request: PdfRenderRequest) {
    putInt(PdfProbeProtocol.PAGE, request.spec.page)
    putInt(PdfProbeProtocol.WIDTH, request.spec.width)
    putInt(PdfProbeProtocol.HEIGHT, request.spec.height)
    putParcelable(PdfProbeProtocol.RASTER_MEMORY, request.memory)
}

internal fun readRaster(memory: SharedMemory, bytes: Int): ByteArray {
    require(bytes in 1..memory.size)
    val buffer = memory.mapReadOnly()
    return try {
        ByteArray(bytes).also { buffer.get(it) }
    } finally {
        SharedMemory.unmap(buffer)
    }
}
