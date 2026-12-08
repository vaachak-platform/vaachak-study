package org.vaachak.study.core

import android.os.Debug
import android.os.Message

/** Debug-only QA export. Never writes app files from the isolated UID. */
internal object PdfWorkerCoverage : PdfCoverageObserver {
    override fun attach(request: Message, reply: Message, authorized: Boolean) {
        if (!authorized || request.what !in listOf(PdfProbeProtocol.PROBE, PdfProbeProtocol.RENDER, PdfProbeProtocol.TEXT) ||
            request.peekData()?.getBoolean(PdfProbeProtocol.COVERAGE_REQUEST) != true) return
        val bytes = snapshot()
        if (bytes != null && bytes.size in 1..PdfProbeProtocol.MAX_COVERAGE_BYTES) {
            reply.data.putByteArray(PdfProbeProtocol.COVERAGE_DATA, bytes)
            if (request.what == PdfProbeProtocol.RENDER) reply.data.putLong(PdfProbeProtocol.WORKER_PSS, Debug.getPss())
        }
    }

    private fun snapshot(): ByteArray? = try {
        val runtime = Class.forName("org.jacoco.agent.rt.RT")
        val agent = runtime.getMethod("getAgent").invoke(null)
        val type = Class.forName("org.jacoco.agent.rt.IAgent")
        type.getMethod("getExecutionData", java.lang.Boolean.TYPE).invoke(agent, false) as? ByteArray
    } catch (_: ReflectiveOperationException) {
        // A missing/incompatible runtime produces no snapshot; explicit QA fails closed.
        null
    }
}
