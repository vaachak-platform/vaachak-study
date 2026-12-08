package org.vaachak.study.core

import android.os.Bundle
import org.vaachak.study.core.PdfProbeProtocol as Wire

internal fun Bundle.putTextRequest(request: PdfTextRequest) {
    putInt(Wire.TEXT_FIRST, request.first)
    putInt(Wire.TEXT_LIMIT, request.limit)
    putString(Wire.TEXT_QUERY, request.query)
}

internal fun Bundle.textRequest(): PdfTextRequest? = try {
    PdfTextRequest(getInt(Wire.TEXT_FIRST, -1), getInt(Wire.TEXT_LIMIT, 0), getString(Wire.TEXT_QUERY))
} catch (_: IllegalArgumentException) { null }

internal fun Bundle.putTextReply(reply: PdfTextReply) {
    putInt(Wire.TEXT_FIRST, reply.first)
    putInt(Wire.TEXT_SCANNED, reply.scanned)
    putIntArray(Wire.TEXT_MATCHES, reply.matches.toIntArray())
    putString(Wire.TEXT_VALUE, reply.text)
    putBoolean(Wire.TEXT_TRUNCATED, reply.truncated)
}

internal fun Bundle.textReply(): PdfTextReply? = if (containsKey(Wire.TEXT_FIRST)) {
    PdfTextReply(getInt(Wire.TEXT_FIRST, -1), getInt(Wire.TEXT_SCANNED, -1),
        getIntArray(Wire.TEXT_MATCHES)?.toList().orEmpty(), getString(Wire.TEXT_VALUE),
        getBoolean(Wire.TEXT_TRUNCATED))
} else null
