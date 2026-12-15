package org.vaachak.study.core.vault

/** No new authorization authority: only a live protected learning lease may reach these operations. */
suspend fun LearningSession.tutorWorkspace(): TutorWorkspace =
    repository.tutor(token) { workspace() }

suspend fun LearningSession.saveTutorSubject(name: String, previous: TutorRef? = null) =
    repository.tutor(token) { subject(name, previous) }

suspend fun LearningSession.saveTutorTopic(value: TutorTopic, previous: TutorRef? = null): TutorRef {
    val old = previous?.let { ref -> snapshot().tutorEntries().singleOrNull(ref::matches) }
    if (value.source != null && value.source != (old?.content as? TutorTopic)?.source) {
        if (resolve(value.source) !is NotesSource.Available) throw VaultReferenceUnavailable()
    }
    return repository.tutor(token) { topic(value, previous) }
}

/** Accept only explicitly selected, authored topic rows. Reader TOC acquisition is a UI/reader concern. */
suspend fun LearningSession.importTutorTopics(values: List<TutorTopic>): List<TutorRef> {
    require(values.size in 1..TutorLimits.TOPICS)
    values.forEach { topic ->
        topic.source?.let { if (resolve(it) !is NotesSource.Available) throw VaultReferenceUnavailable() }
    }
    return repository.tutor(token) { importTopics(values) }
}

suspend fun LearningSession.saveTutorPreferences(value: TutorPreferences, previous: TutorRef? = null) =
    repository.tutor(token) { preferences(value, previous) }

suspend fun LearningSession.saveTutorLesson(value: TutorLesson, previous: TutorRef? = null) =
    repository.tutor(token) { lesson(value, previous) }

suspend fun LearningSession.removeTutorRecord(ref: TutorRef) = repository.tutor(token) { remove(ref) }
suspend fun LearningSession.tutorBlockers(ref: TutorRef) = repository.tutor(token) { blockers(ref) }

suspend fun LearningSession.tutorTopicSource(ref: TutorRef): NotesSource {
    val entry = snapshot().tutorEntries().singleOrNull(ref::matches) ?: throw VaultConflict()
    return resolve((entry.content as? TutorTopic ?: throw VaultReferenceUnavailable()).source)
}
