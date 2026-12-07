package org.vaachak.study.core

internal object PdfProbeProtocol {
    const val PROBE = 1
    const val RESULT = 2
    const val RENDER = 3
    const val PAGE = "page"
    const val WIDTH = "width"
    const val HEIGHT = "height"
    const val SOURCE_WIDTH = "sourceWidth"
    const val SOURCE_HEIGHT = "sourceHeight"
    const val RASTER_MEMORY = "rasterMemory"
    const val OK = 0
    const val INVALID = 1
    const val LOCKED = 2
    const val UNSAFE = 3
    const val PID = "pid"
    const val PRIVATE_READ = "privateRead"
    const val INTERNET = "internet"
    const val COVERAGE_REQUEST = "qaCoverageRequest"
    const val COVERAGE_DATA = "qaCoverageData"
    const val WORKER_PSS = "qaWorkerPssKiB"
    const val MAX_COVERAGE_BYTES = 256 * 1024
    const val TIMEOUT_MS = 15_000L
}

internal data class PdfProbeReply(
    val status: Int,
    val pages: Int,
    val workerUid: Int,
    val workerPid: Int,
    val privateReadable: Boolean,
    val internetGranted: Boolean,
    val raster: PdfRasterInfo? = null,
) {
    fun requireIsolation(hostUid: Int, hostPid: Int) {
        ensureImport(workerUid > 0 && workerUid != hostUid && workerPid > 0 && workerPid != hostPid,
            "PDF service isolation could not be verified.")
        ensureImport(!privateReadable && !internetGranted, "PDF service isolation could not be verified.")
        ensureImport(status in PdfProbeProtocol.OK..PdfProbeProtocol.UNSAFE,
            "PDF service returned an invalid response.")
        ensureImport(if (status == PdfProbeProtocol.OK) pages > 0 else pages == 0,
            "PDF service returned an invalid page count.")
        ensureImport(status == PdfProbeProtocol.OK || raster == null, "Unexpected PDF raster response.")
    }

    fun requireValidPdf() {
        when (status) {
            PdfProbeProtocol.OK -> Unit
            PdfProbeProtocol.LOCKED -> throw ImportFailure("Password-protected PDF import is not available yet.")
            else -> throw ImportFailure("The selected PDF is invalid or unreadable.")
        }
    }
}
