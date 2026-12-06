package org.vaachak.reader.study

internal object StudyLayout {
    const val WIDE_DP = 720
    const val WIDE_LARGE_FONT_DP = 920
    const val LARGE_FONT = 1.3f
    const val MIN_TARGET_DP = 48

    fun wide(width: Float, fontScale: Float): Boolean =
        width >= if (fontScale >= LARGE_FONT) WIDE_LARGE_FONT_DP else WIDE_DP
}

internal val primaryDestinations = listOf(
    Destination.TODAY, Destination.LIBRARY, Destination.NOTES, Destination.TUTOR, Destination.PRACTICE,
)

internal enum class SettingsCategory(val label: String, val summary: String) {
    GENERAL("General", "Profiles and offline mode"),
    APPEARANCE("Appearance", "Theme and display"),
    LIBRARY("Library & storage", "Import, workspaces and files"),
    READING("Reading", "PDF, EPUB, speech and dictionary"),
    LEARNING("Tutor & Practice", "Learning, reviews and exams"),
    AI("AI & providers", "Optional credentials and consent"),
    SYNC("Sync & backup", "Optional encrypted sync"),
    PRIVACY("About & privacy", "Version and local data"),
}
