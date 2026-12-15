package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.UUID
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorLesson
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.startTutorLesson
import org.vaachak.study.core.vault.tutorBlockers

private class TopicSelection(val entry: LearningEntry, val blockers: List<UUID>)

@Composable
internal fun TutorLessons(workspace: TutorWorkspace.Browse) {
    val model = checkNotNull(LocalLearningModel.current)
    var selection by remember { mutableStateOf<TopicSelection?>(null) }
    var editing by remember { mutableStateOf(false) }
    val chosen = selection
    if (chosen == null) {
        Text("Structured lessons")
        if (workspace.topics.isEmpty()) Text("No topics. Create a curriculum first.")
        workspace.topics.forEach { topic ->
            LearningButton((topic.content as TutorTopic).title, "tutor-lesson-topic-${topic.id}") {
                model.task({ tutorBlockers(topic.tutorRef()) }) { selection = TopicSelection(topic, it) }
            }
        }
    } else {
        val topic = chosen.entry
        val lesson = workspace.lessons.singleOrNull { (it.content as TutorLesson).topic.id == topic.id }
        Text((topic.content as TutorTopic).title)
        if (editing) {
            TutorLessonEditor(topic, workspace.questions, lesson)
            LearningButton("Cancel lesson edit", "tutor-lesson-edit-cancel") { editing = false }
        } else {
            TutorLessonPreview(topic, lesson, workspace, chosen.blockers)
            LearningButton(if (lesson == null) "Author lesson" else "Edit lesson", "tutor-edit-lesson") {
                editing = true
            }
            if (lesson != null) TutorRemove(lesson, "Delete authored lesson", true)
            LearningButton("Back to lesson topics", "tutor-lesson-topics") { selection = null }
        }
    }
}

@Composable
private fun TutorLessonPreview(topic: LearningEntry, lesson: LearningEntry?,
                               workspace: TutorWorkspace.Browse, blockers: List<UUID>) {
    val model = checkNotNull(LocalLearningModel.current)
    var confirm by remember { mutableStateOf(false) }
    if (lesson == null) {
        Text("No authored material. Add an explanation, example or exercise.")
        return
    }
    val content = lesson.content as TutorLesson
    val fresh = content.topic.matches(topic) && content.blocks.all { block ->
        block.question == null || workspace.questions.any { block.question?.matches(it) == true }
    }
    Text("${content.blocks.size} authored blocks · revision ${lesson.revision}")
    if (!fresh) Text("Lesson references changed. Review and save the lesson against current revisions.")
    TutorBlockerLabels(workspace, blockers)
    LearningButton("Start lesson", "tutor-start-lesson", fresh && blockers.isEmpty()) {
        model.task({ startTutorLesson(lesson.tutorRef()) }) { model.publishTutor(TutorWorkspace.Lesson(it)) }
    }
    if (fresh && blockers.isNotEmpty()) {
        LearningButton("Study anyway", "tutor-study-anyway") { confirm = true }
        if (confirm) {
            Text("Start this lesson without marking prerequisites complete?")
            LearningButton("Confirm prerequisite override", "tutor-confirm-override") {
                model.task({ startTutorLesson(lesson.tutorRef(), true) }) {
                    model.publishTutor(TutorWorkspace.Lesson(it))
                }
            }
            LearningButton("Cancel override", "tutor-cancel-override") { confirm = false }
        }
    }
}

@Composable
internal fun TutorBlockerLabels(workspace: TutorWorkspace.Browse, blockers: List<UUID>) {
    if (blockers.isNotEmpty()) {
        Text("Prerequisites not complete:")
        workspace.topics.filter { it.id in blockers }.forEach { Text((it.content as TutorTopic).title) }
    }
}
