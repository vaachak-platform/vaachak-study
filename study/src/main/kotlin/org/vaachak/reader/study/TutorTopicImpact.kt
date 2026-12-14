package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorLesson
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace

@Composable
internal fun TutorTopicImpact(workspace: TutorWorkspace.Browse, topics: List<LearningEntry>,
    previous: LearningEntry, editDependent: (LearningEntry) -> Unit) {
    val dependents = topics.filter { previous.id in (it.content as TutorTopic).prerequisites }
    val lesson = workspace.lessons.singleOrNull { (it.content as TutorLesson).topic.id == previous.id }
    Text("Deletion impact: ${dependents.size} dependent topics")
    dependents.forEach { entry ->
        Text((entry.content as TutorTopic).title)
        LearningButton("Discard draft and edit prerequisite mapping", "tutor-impact-${entry.id}") {
            editDependent(entry)
        }
    }
    if (lesson != null) Text("An authored lesson is linked. Remove it explicitly in Lessons before deleting.")
    Text("Unlink or reassign prerequisites before deletion. Historical revisions are retained.")
    TutorRemove(previous, "Delete topic", dependents.isEmpty() && lesson == null)
}
