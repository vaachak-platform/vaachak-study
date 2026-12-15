package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorRef

internal fun LearningEntry.tutorRef() = TutorRef(id, revision)

@Composable
internal fun TutorField(label: String, tag: String, value: String, update: (String) -> Unit) {
    LearningField(label, tag, value, org.vaachak.study.core.vault.TutorLimits.BODY, update)
}

@Composable
internal fun <T : Enum<T>> TutorChoices(label: String, tag: String, values: List<T>, current: T, update: (T) -> Unit) {
    Text(label)
    values.forEachIndexed { index, value ->
        val display = value.toString().replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
        LearningButton((if (current == value) "Selected: " else "") + display, "$tag-$index") { update(value) }
    }
}
