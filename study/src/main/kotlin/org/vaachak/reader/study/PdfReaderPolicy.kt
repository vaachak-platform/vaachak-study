package org.vaachak.reader.study

internal const val READER_MAX_EDGE = 1448
internal const val READER_MIN_EDGE = 1200
internal const val READER_MAX_ZOOM = 3

internal fun jumpIndex(text: String, count: Int): Int? = text.trim()
    .takeIf { it.isNotEmpty() && it.all { digit -> digit in '0'..'9' } }
    ?.toIntOrNull()?.takeIf { it in 1..count }?.minus(1)

internal fun readerEdge(zoom: Int): Int = if (zoom == 1) READER_MIN_EDGE else READER_MAX_EDGE
