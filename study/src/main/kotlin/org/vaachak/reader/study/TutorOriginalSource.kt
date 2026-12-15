package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.NotesSource
import org.vaachak.study.core.vault.tutorTopicSource

@Composable
internal fun TutorOriginalSource(entry: LearningEntry) {
    val model = checkNotNull(LocalLearningModel.current)
    val route = LocalNotesRoute.current
    var source by remember(entry.id, entry.revision) { mutableStateOf<NotesSource?>(null) }
    LearningButton("Check original source", "tutor-source-check") {
        model.task({ tutorTopicSource(entry.tutorRef()) }) { source = it }
    }
    val current = source
    when (current) {
        is NotesSource.Available -> {
            Text("Original edition available")
            LearningButton("Leave editor and open original source", "tutor-source-open", route != null) {
                route?.openSource?.invoke(current.anchor)
            }
        }
        NotesSource.Standalone -> Text("No original source")
        NotesSource.Missing -> Text("Original source missing. Topic retained.")
        NotesSource.Changed -> Text("Original edition changed. No automatic relocation.")
        NotesSource.Unavailable -> Text("Original source unavailable. Topic retained.")
        null -> Unit
    }
}
