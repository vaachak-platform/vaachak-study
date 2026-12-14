package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.tutorWorkspace

/** Tutor uses the existing learning admission and publication fence, not a second lease. */
@Composable
internal fun TutorPanel(profile: String, model: LearningUiModel, library: LibraryActions) {
    val privacy = LocalNotesPrivacy.current
    val route = LocalLearningRoute.current
    DisposableEffect(profile, model) { onDispose { model.close() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!model.focused) ScreenTitle(Destination.TUTOR)
        model.message?.let { Text(it) }
        if (!model.opened) {
            OutlinedCard(Modifier.fillMaxWidth().testTag("empty-tutor")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Private offline Tutor")
                    Text("Open private learning to view or edit your curriculum and saved lessons.")
                    NoteButton("Open private Tutor", "tutor-enter", privacy != null) {
                        privacy?.protect()
                        model.enter(profile, route?.anchor) {
                            route?.consume?.invoke()
                            if (model.exam == null && model.submittedExam == null) model.refreshTutor()
                        }
                    }
                }
            }
        } else CompositionLocalProvider(LocalSaveableStateRegistry provides null, LocalLearningModel provides model) {
            TutorPrivate(model, profile, library)
        }
    }
}

@Composable
private fun TutorPrivate(model: LearningUiModel, profile: String, library: LibraryActions) {
    val exam = model.exam
    val workspace = model.tutor
    val navigate = LocalStudyNavigation.current
    when {
        exam != null -> ExamActive(exam)
        model.submittedExam != null -> {
            Text("Examination finalized. Open Practice to review the saved result.")
            LearningButton("Open Practice", "tutor-exam-result") { model.close(); navigate(Destination.PRACTICE) }
        }
        workspace == null -> {
            Text(if (model.busy) "Loading Tutor…" else "Tutor data unavailable.")
            LearningButton("Retry Tutor", "tutor-retry", model.data != null) { model.refreshTutor() }
            LearningButton("Lock and reopen", "tutor-reopen", action = model::close)
        }
        workspace is TutorWorkspace.Browse -> key(workspace) { TutorHub(workspace, profile, library) }
        workspace is TutorWorkspace.Lesson -> TutorLessonRunScreen(workspace.view)
        workspace is TutorWorkspace.Diagnostic -> TutorDiagnosticRunScreen(workspace.view)
    }
}

internal fun LearningUiModel.refreshTutor() = task({ tutorWorkspace() }, ::publishTutor)
