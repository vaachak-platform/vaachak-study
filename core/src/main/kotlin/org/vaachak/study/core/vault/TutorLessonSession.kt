package org.vaachak.study.core.vault

suspend fun LearningSession.startTutorLesson(ref: TutorRef, override: Boolean = false) =
    repository.tutor(token) { startLesson(ref, override) }
suspend fun LearningSession.resumeTutorLesson(ref: TutorRef) = repository.tutor(token) { lessonView(ref) }
suspend fun LearningSession.tutorLessonAction(ref: TutorRef, action: TutorLessonAction) =
    repository.tutor(token) { lessonAction(ref, action) }
suspend fun LearningSession.discardTutorLesson(ref: TutorRef) = repository.tutor(token) { discardLesson(ref) }
