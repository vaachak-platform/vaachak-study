package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.TutorWorkspace

private enum class TutorSection { HUB, CURRICULUM, LESSONS, DIAGNOSTIC, EVIDENCE, PLANNER, PREFERENCES }

@Composable
internal fun TutorHub(workspace: TutorWorkspace.Browse, profile: String, library: LibraryActions) {
    val model = checkNotNull(LocalLearningModel.current)
    var section by remember { mutableStateOf(TutorSection.HUB) }
    when (section) {
        TutorSection.HUB -> {
            Text("Tutor · offline learning")
            Text("${workspace.subjects.size} curricula · ${workspace.topics.size} topics")
            if (model.anchor != null) {
                Text("Reader position ready. In Curriculum, explicitly choose to link it to a topic.")
                LearningButton("Cancel reader draft", "tutor-source-cancel", action = model::consumeAnchor)
            }
            LearningButton("Curriculum", "tutor-curriculum") { section = TutorSection.CURRICULUM }
            LearningButton("Lessons", "tutor-lessons") { section = TutorSection.LESSONS }
            LearningButton("Diagnostic", "tutor-diagnostic") { section = TutorSection.DIAGNOSTIC }
            LearningButton("Preferences", "tutor-preferences") { section = TutorSection.PREFERENCES }
            LearningButton("Evidence", "tutor-evidence") { section = TutorSection.EVIDENCE }
            LearningButton("Planner", "tutor-planner") { section = TutorSection.PLANNER }
            LearningButton("Lock private Tutor", "tutor-lock", action = model::close)
        }
        TutorSection.CURRICULUM -> TutorCurriculum(workspace, profile, library)
        TutorSection.LESSONS -> TutorLessons(workspace)
        TutorSection.DIAGNOSTIC -> TutorDiagnostics(workspace)
        TutorSection.EVIDENCE -> TutorEvidenceScreen(workspace)
        TutorSection.PLANNER -> TutorPlanner(workspace)
        TutorSection.PREFERENCES -> TutorPreferencesEditor(workspace)
    }
    if (section != TutorSection.HUB && !model.focused) {
        LearningButton("Back to Tutor", "tutor-hub") { section = TutorSection.HUB }
        LearningBack { section = TutorSection.HUB }
    }
}
