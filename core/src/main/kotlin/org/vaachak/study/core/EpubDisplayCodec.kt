package org.vaachak.study.core

internal object EpubDisplayCodec {
    private const val FIELD_COUNT = 4
    private const val ZOOM_INDEX = 3

    fun encode(value: HybridAppearance) = listOf(value.paper.name, value.family.name,
        value.spacing.name, value.zoom.toString()).joinToString(":")
    fun decode(text: String): HybridAppearance {
        val parts = text.split(':')
        return if (parts.size != FIELD_COUNT) HybridAppearance() else try {
            HybridAppearance(ReaderPaper.valueOf(parts[0]), ReaderFamily.valueOf(parts[1]),
                ReaderSpacing.valueOf(parts[2]), parts[ZOOM_INDEX].toInt())
        } catch (_: IllegalArgumentException) { HybridAppearance() }
    }
}
