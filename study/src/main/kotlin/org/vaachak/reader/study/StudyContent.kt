package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.vaachak.study.core.Profile

@Composable
internal fun StudyContent(
    destination: Destination,
    model: StudyViewModel,
    wide: Boolean,
    category: SettingsCategory?,
    onCategory: (SettingsCategory?) -> Unit,
) {
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val active = profiles.singleOrNull { it.active }
    Column(Modifier.fillMaxSize().testTag("screen-${destination.name.lowercase()}")) {
        if (error) {
            Text("Operation could not complete. Check the input or restart the app.", Modifier.padding(16.dp))
            TextButton(onClick = model::clearError) { Text("Dismiss") }
        }
        key(destination) {
            when {
                active == null -> Text("Preparing local profile…", Modifier.padding(16.dp))
                destination == Destination.SETTINGS -> SettingsScreen(wide, category, model, onCategory)
                destination == Destination.LIBRARY -> key(active.id) {
                    LibraryOrLinkedSource(active, wide, model.library)
                }
                destination == Destination.NOTES -> key(active.id) { NotesPanel(active.id, model.notesUi) }
                destination == Destination.PRACTICE -> key(active.id) { LearningPanel(active.id, model.learningUi) }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScreenTitle(destination)
                    if (destination == Destination.TODAY) key(active.id) {
                        TodayDashboard(active, busy, wide, model)
                    }
                    else PlannedContent(destination)
                }
            }
        }
    }
}

@Composable
internal fun ScreenTitle(destination: Destination) {
    Text(destination.label, style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.testTag("title-${destination.name.lowercase()}"))
    Text(destination.description, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun GoalCard(active: Profile, busy: Boolean, onSave: (String, String) -> Unit) {
    Text("Personal study goal", style = MaterialTheme.typography.labelLarge)
    OutlinedCard(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("today-goal-card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GoalEditor(active, busy, onSave)
        }
    }
}

@Composable
private fun PlannedContent(destination: Destination) {
    val (title, explanation) = when (destination) {
        Destination.TUTOR -> "No lessons yet" to "Offline curriculum and guided lessons are planned for S05."
        else -> error("Unsupported destination")
    }
    OutlinedCard(Modifier.fillMaxWidth().testTag("empty-${destination.name.lowercase()}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(explanation)
            Text("Not available in the S01 foundation build.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
