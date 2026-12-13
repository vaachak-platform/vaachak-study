package org.vaachak.study.core.vault

import java.util.UUID

suspend fun LearningSession.examWorkspace(): ExamWorkspace = repository.exam(token) { workspace(examClock.now()) }

suspend fun LearningSession.startExam(topic: String?, rules: ExamRules): ExamWorkspace =
    repository.exam(token) { start(topic, rules, examClock.now()) }

suspend fun LearningSession.examAction(id: UUID, revision: Long, action: ExamAction): ExamWorkspace =
    repository.exam(token) { apply(id, revision, action, examClock.now()) }

suspend fun LearningSession.deleteExam(id: UUID, revision: Long): ExamWorkspace =
    repository.exam(token) { removeCompleted(id, revision) }

suspend fun LearningSession.retryExam(id: UUID): PracticeRound {
    val data = snapshot()
    require(data.examHeaders().any { it.id == id })
    val items = data.examItems(id).map { it.content as ExamItem }.filterNot { it.pointsCorrect }
    require(items.isNotEmpty())
    return PracticeRound(token, UUID.randomUUID(), items.map { it.questionEntry })
}
