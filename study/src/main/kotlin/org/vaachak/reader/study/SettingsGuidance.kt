package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
internal fun SettingsGuidance(category: SettingsCategory) {
    val select = LocalStudyNavigation.current
    when (category) {
        SettingsCategory.LIBRARY -> {
            Text("Import, workspaces, metadata and exact-copy recovery are managed in Library.")
            NoteButton("Open Library", "settings-open-library") { select(Destination.LIBRARY) }
        }
        SettingsCategory.READING -> Text("Open Display in a reader for fit, zoom or EPUB typography.")
        SettingsCategory.LEARNING -> {
            Text("Cards, practice and offline lessons: cards and practice are in Practice; " +
                "offline lessons arrive in S05.")
            NoteButton("Open Practice", "settings-open-practice") { select(Destination.PRACTICE) }
        }
        SettingsCategory.AI -> Text("AI providers are not available in this offline build. Planned for S07.")
        SettingsCategory.SYNC -> Text("Encrypted sync and backup are not available. Planned for S08.")
        else -> Unit
    }
}
