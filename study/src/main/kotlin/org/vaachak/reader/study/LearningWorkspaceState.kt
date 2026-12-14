package org.vaachak.reader.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.ExamView
import org.vaachak.study.core.vault.ExamWorkspace
import org.vaachak.study.core.vault.LearningSession
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.TutorWorkspace

/** Values are memory-only and cleared by the same protected lease revocation as existing learning data. */
internal open class LearningWorkspaceState {
    var data by mutableStateOf<LearningSnapshot?>(null)
        protected set
    var exam by mutableStateOf<ExamView?>(null)
        private set
    var submittedExam by mutableStateOf<UUID?>(null)
        private set
    var focused by mutableStateOf(false)
        protected set
    var anchor by mutableStateOf<ReaderSourceAnchor?>(null)
        protected set
    var preview by mutableStateOf<LearningPreview?>(null)
        protected set

    var tutor by mutableStateOf<TutorWorkspace?>(null)
        private set

    fun publishTutor(result: TutorWorkspace) {
        check(exam == null && submittedExam == null)
        tutor = result
        data = null; preview = null
        focused = result !is TutorWorkspace.Browse
        if (focused) anchor = null
    }

    fun publishExam(result: ExamWorkspace) {
        tutor = null
        when (result) {
            is ExamWorkspace.Active -> {
                data = null; preview = null; anchor = null; submittedExam = null
                exam = result.view; focused = true
            }
            is ExamWorkspace.Ready -> {
                exam = null; data = result.snapshot; submittedExam = result.submitted
                focused = result.submitted != null
            }
        }
    }

    fun setExamResult(id: UUID?) { submittedExam = id; focused = id != null }

    protected fun clearWorkspace() {
        data = null; exam = null; submittedExam = null; tutor = null
        focused = false; anchor = null; preview = null
    }
}

internal fun LearningUiModel.examTask(action: suspend LearningSession.() -> ExamWorkspace) =
    task(action, ::publishExam)

internal fun LearningUiModel.viewExamResult(id: UUID?) = guarded { setExamResult(id) }
