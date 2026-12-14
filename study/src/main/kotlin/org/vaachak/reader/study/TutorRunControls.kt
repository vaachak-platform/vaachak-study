package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.QuestionType

internal fun tutorSelection(type: QuestionType?, selected: Set<Int>, index: Int): Set<Int> =
    if (type == QuestionType.MULTIPLE) {
        if (index in selected) selected - index else selected + index
    } else setOf(index)

@Composable
internal fun TutorRunExit(discard: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val navigate = LocalStudyNavigation.current
    var confirm by remember { mutableStateOf(false) }
    val leave = { model.close(); navigate(Destination.TODAY) }
    LearningButton("Save and leave", "tutor-save-leave", action = leave)
    LearningButton("Discard session", "tutor-discard") { confirm = true }
    if (confirm) {
        Text("Discard this unfinished session? No completion or submitted result will be recorded.")
        LearningButton("Confirm discard", "tutor-confirm-discard", action = discard)
        LearningButton("Keep session", "tutor-keep-session") { confirm = false }
    }
    LearningBack(leave)
}
