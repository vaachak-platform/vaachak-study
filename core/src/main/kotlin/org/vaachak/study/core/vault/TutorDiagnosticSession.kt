package org.vaachak.study.core.vault

suspend fun LearningSession.startTutorDiagnostic(ref: TutorRef) =
    repository.tutor(token) { startDiagnostic(ref) }
suspend fun LearningSession.resumeTutorDiagnostic(ref: TutorRef) =
    repository.tutor(token) { diagnosticView(ref) }
suspend fun LearningSession.tutorDiagnosticAnswer(ref: TutorRef, selected: Set<Int>, cursor: Int) =
    repository.tutor(token) { diagnosticAnswer(ref, selected, cursor) }
suspend fun LearningSession.submitTutorDiagnostic(ref: TutorRef) =
    repository.tutor(token) { submitDiagnostic(ref, clock()) }
suspend fun LearningSession.removeTutorHistory(ref: TutorRef) =
    repository.tutor(token) { removeCompleted(ref) }
suspend fun LearningSession.discardTutorDiagnostic(ref: TutorRef) =
    repository.tutor(token) { discardDiagnostic(ref) }

/** History may only be opened from the idle workspace and must refer to a submitted attempt. */
suspend fun LearningSession.reviewTutorDiagnostic(ref: TutorRef): TutorDiagnosticView = repository.tutor(token) {
    require(activeTutor(snapshot) == null) { "Resume active Tutor session first" }
    diagnosticView(ref).also { require(it.score != null) }
}
