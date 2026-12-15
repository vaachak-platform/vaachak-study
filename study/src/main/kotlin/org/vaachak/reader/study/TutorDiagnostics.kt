package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.startTutorDiagnostic
import org.vaachak.study.core.vault.tutorBlockers
import java.util.UUID

private class DiagnosticPreview(val entry: LearningEntry, val blockers: List<UUID>)

@Composable
internal fun TutorDiagnostics(workspace: TutorWorkspace.Browse) {
    val model = checkNotNull(LocalLearningModel.current)
    var preview by remember { mutableStateOf<DiagnosticPreview?>(null) }
    val current = preview
    if (current == null) {
        Text("Diagnostic · no timer, hints or negative marking")
        TutorDiagnosticHistory(workspace)
        if (workspace.topics.isEmpty()) Text("No topics. Create a curriculum first.")
        workspace.topics.forEach { entry ->
            LearningButton((entry.content as TutorTopic).title, "tutor-diagnostic-topic-${entry.id}") {
                model.task({ tutorBlockers(entry.tutorRef()) }) { preview = DiagnosticPreview(entry, it) }
            }
        }
    } else DiagnosticSetup(workspace, current) { preview = null }
}

@Composable
private fun DiagnosticSetup(workspace: TutorWorkspace.Browse, preview: DiagnosticPreview, back: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val navigate = LocalStudyNavigation.current
    val topic = preview.entry.content as TutorTopic
    val eligible = topic.questions.count { ref -> workspace.questions.any(ref::matches) }
    Text(topic.title)
    Text("$eligible current questions · no feedback until submission")
    val currentQuestions = topic.questions.filter { ref -> workspace.questions.any(ref::matches) }
    val repeated = workspace.history.repeatedQuestions(currentQuestions)
    if (repeated > 0) Text("Repeat diagnostic: $repeated previously submitted question revisions; not new evidence.")
    if (eligible != topic.questions.size) Text("Question revisions changed. Review the curriculum mapping first.")
    TutorBlockerLabels(workspace, preview.blockers)
    if (eligible == 0) {
        Text("No eligible questions. Add questions in Practice and map them in Curriculum.")
        LearningButton("Open Practice bank", "tutor-open-bank") { model.close(); navigate(Destination.PRACTICE) }
    }
    LearningButton("Start diagnostic", "tutor-start-diagnostic",
        eligible > 0 && eligible == topic.questions.size && preview.blockers.isEmpty()) {
        model.task({ startTutorDiagnostic(preview.entry.tutorRef()) }) {
            model.publishTutor(TutorWorkspace.Diagnostic(it))
        }
    }
    LearningButton("Skip diagnostic", "tutor-diagnostic-skip", action = back)
}
