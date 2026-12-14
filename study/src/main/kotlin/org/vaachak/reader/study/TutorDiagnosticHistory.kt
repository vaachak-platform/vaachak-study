package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.Instant
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.reviewTutorDiagnostic

@Composable
internal fun TutorDiagnosticHistory(workspace: TutorWorkspace.Browse) {
    val model = checkNotNull(LocalLearningModel.current)
    var visible by remember { mutableStateOf(false) }
    LearningButton(if (visible) "Hide submitted diagnostics" else "Submitted diagnostics", "tutor-history") {
        visible = !visible
    }
    if (visible) {
        if (workspace.history.diagnostics.isEmpty()) Text("No submitted diagnostics.")
        workspace.history.diagnostics.forEach { item ->
            val title = (workspace.topics.singleOrNull(item.topic::matches)?.content as? TutorTopic)?.title
                ?: "Historical topic (original revision)"
            Text("$title · revision ${item.topic.revision} · ${Instant.ofEpochMilli(item.submittedAt)}")
            LearningButton("Result · ${item.score.correct} / ${item.score.total}", "tutor-history-${item.ref.id}") {
                model.task({ reviewTutorDiagnostic(item.ref) }) { model.publishTutor(TutorWorkspace.Diagnostic(it)) }
            }
        }
    }
}
