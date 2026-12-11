package org.vaachak.reader.study

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.vaachak.study.core.PdfReaderSession
import org.vaachak.study.core.ReaderSourceAnchor

internal data class ReaderFrame(val page: Int, val bitmap: Bitmap)
internal data class ReaderState(
    val count: Int = 0,
    val target: Int = 0,
    val frame: ReaderFrame? = null,
    val failed: Boolean = false,
    val savedPage: Int? = null,
    val saveFailed: Boolean = false,
)
private data class ReaderRequest(val page: Int, val edge: Int, val generation: Long)

/** Main-thread controller. Closing invalidates publication without cancelling an active native exchange. */
internal class PdfReaderController(
    private val scope: CoroutineScope,
    private val renderDispatcher: CoroutineDispatcher,
    private val open: suspend () -> PdfReaderSession,
) {
    private val mutable = MutableStateFlow(ReaderState())
    val state = mutable.asStateFlow()
    private val requests = Channel<ReaderRequest>(Channel.CONFLATED)
    private val writes = Mutex()
    private var session: PdfReaderSession? = null
    private var closed = false
    private var started = false
    private var generation = 0L
    private var edge = READER_MIN_EDGE
    private var acknowledged: ReaderFrame? = null

    private var sourceAnchor: ReaderSourceAnchor.Pdf? = null

    fun initialAnchor(anchor: ReaderSourceAnchor.Pdf) {
        check(!started && !closed)
        sourceAnchor = anchor
    }

    fun start() {
        if (started || closed) return
        started = true
        scope.launch { process() }
    }

    fun request(page: Int, resolution: Int = edge) {
        if (closed || page !in 0 until mutable.value.count) return
        edge = resolution.coerceIn(READER_MIN_EDGE, READER_MAX_EDGE)
        generation++
        mutable.value = mutable.value.copy(target = page, frame = null, failed = false)
        acknowledged = null
        requests.trySend(ReaderRequest(page, edge, generation))
    }

    fun displayed(frame: ReaderFrame) {
        if (closed || mutable.value.frame !== frame || acknowledged === frame) return
        acknowledged = frame
        scope.launch {
            writes.withLock {
                if (!closed && mutable.value.frame === frame) persist(frame.page)
            }
        }
    }

    fun toolsSession(): PdfReaderSession? = session?.takeUnless { closed || mutable.value.frame == null }

    fun close() {
        closed = true
        generation++
        acknowledged = null
        sourceAnchor = null
        mutable.value = ReaderState()
        requests.close()
        session?.close()
    }

    private suspend fun process() {
        try {
            val opened = open()
            session = opened
            if (closed) return
            val first = sourceAnchor?.let { opened.resolve(it) } ?: opened.initialPage
            sourceAnchor = null
            mutable.value = ReaderState(count = opened.pageCount, target = first)
            request(first)
            for (request in requests) {
                if (closed) break
                render(opened, request)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            fail()
        } finally {
            session?.close()
        }
    }

    private suspend fun render(opened: PdfReaderSession, request: ReaderRequest) {
        try {
            val bitmap = withContext(renderDispatcher) {
                opened.render(request.page, request.edge, request.edge).toBitmap()
            }
            if (!closed && generation == request.generation) {
                mutable.value = mutable.value.copy(frame = ReaderFrame(request.page, bitmap))
            } else bitmap.recycle() // Never published to Compose.
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (generation == request.generation) fail()
        }
    }

    private suspend fun persist(page: Int) {
        try {
            session?.savePage(page)
            if (!closed) mutable.value = mutable.value.copy(savedPage = page, saveFailed = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!closed) mutable.value = mutable.value.copy(saveFailed = true)
        }
    }

    private fun fail() {
        if (!closed) mutable.value = mutable.value.copy(frame = null, failed = true)
    }
}
