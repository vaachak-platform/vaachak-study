package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorSubject
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.removeTutorRecord
import org.vaachak.study.core.vault.saveTutorSubject
import java.util.UUID

@Composable
internal fun TutorCurriculum(workspace: TutorWorkspace.Browse, profile: String, library: LibraryActions) {
    var subject by remember { mutableStateOf<LearningEntry?>(null) }
    var importing by remember { mutableStateOf(false) }
    val current = subject
    if (current == null) {
        Text("Curriculum")
        if (workspace.subjects.isEmpty()) Text("No curricula. Create a subject to begin.")
        SubjectEditor(null)
        workspace.subjects.forEach { entry ->
            LearningButton((entry.content as TutorSubject).name, "tutor-subject-${entry.id}") { subject = entry }
        }
    } else {
        Text((current.content as TutorSubject).name)
        if (importing) TutorTocPanel(workspace, current.id, profile, library) { importing = false }
        else {
            SubjectEditor(current)
            val topics = workspace.topics.filter { (it.content as TutorTopic).subject == current.id }
            LearningButton("Import selected TOC topics", "tutor-toc-open") { importing = true }
            TutorTopics(workspace, current.id, topics)
            val hasPreferences = workspace.preferences.any {
                (it.content as org.vaachak.study.core.vault.TutorPreferences).subject == current.id
            }
            if (hasPreferences) Text("Reset the subject preference override before deleting this curriculum.")
            TutorRemove(current, "Delete empty curriculum", topics.isEmpty() && !hasPreferences)
            LearningButton("Back to curricula", "tutor-curricula-back") { subject = null }
        }
    }
}

@Composable
private fun SubjectEditor(previous: LearningEntry?) {
    val model = checkNotNull(LocalLearningModel.current)
    var name by remember(previous?.id) { mutableStateOf((previous?.content as? TutorSubject)?.name.orEmpty()) }
    TutorField("Subject name", "tutor-subject-name", name) { name = it }
    LearningButton(if (previous == null) "Create subject" else "Save subject name", "tutor-save-subject",
        name.isNotBlank()) {
        model.task({ saveTutorSubject(name, previous?.tutorRef()) }) { model.refreshTutor() }
    }
}

@Composable
private fun TutorTopics(workspace: TutorWorkspace.Browse, subject: UUID, topics: List<LearningEntry>) {
    var editing by remember { mutableStateOf<LearningEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    val current = editing
    if (adding || current != null) {
        TutorTopicEditor(workspace, subject, topics, current) { editing = it; adding = false }
        LearningButton("Cancel topic edit", "tutor-topic-cancel") { adding = false; editing = null }
    } else {
        if (topics.isEmpty()) Text("No topics. Add a manually authored topic.")
        LearningButton("Create topic", "tutor-new-topic") { adding = true }
        topics.sortedBy { (it.content as TutorTopic).sequence }.forEach { entry ->
            LearningButton((entry.content as TutorTopic).title, "tutor-topic-${entry.id}") { editing = entry }
        }
    }
}

@Composable
internal fun TutorRemove(entry: LearningEntry, label: String, enabled: Boolean) {
    val model = checkNotNull(LocalLearningModel.current)
    var confirm by remember(entry.id) { mutableStateOf(false) }
    LearningButton(label, "tutor-remove-${entry.id}", enabled) { confirm = true }
    if (confirm) {
        Text("Delete this record? Linked current records must be unlinked first. Historical attempts remain.")
        Text("Logical deletion only; not secure erasure.")
        LearningButton("Confirm deletion", "tutor-remove-confirm") {
            model.task({ removeTutorRecord(entry.tutorRef()) }) { model.refreshTutor() }
        }
        LearningButton("Cancel deletion", "tutor-remove-cancel") { confirm = false }
    }
}
