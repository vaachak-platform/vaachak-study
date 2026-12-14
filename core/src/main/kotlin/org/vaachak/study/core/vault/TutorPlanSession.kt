package org.vaachak.study.core.vault

import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

suspend fun LearningSession.mapTutorCards(topic: TutorRef, cards: List<UUID>) =
    repository.tutor(token) { mapCards(topic, cards) }

suspend fun LearningSession.resetTutorUnderstanding(topic: TutorRef) =
    repository.tutor(token) { resetEvidence(topic, clock()) }

/** All source probes run in the current lease; the transaction also verifies the input revision inventory. */
private suspend fun LearningSession.unavailablePlanSources(data: LearningSnapshot): Set<UUID> {
    val blocked = mutableSetOf<UUID>()
    val cache = mutableMapOf<org.vaachak.study.core.ReaderSourceAnchor, Boolean>()
    val entries = data.entries.filter {
        it.content is TutorTopic || it.content is LearningCard || it.content is QuestionDraft
    }
    for (entry in entries) {
        val anchor = sourceOf(entry.content) ?: continue
        val available = cache[anchor] ?: (resolve(anchor) is NotesSource.Available).also { cache[anchor] = it }
        if (!available) blocked += entry.id
    }
    return blocked
}

private suspend fun LearningSession.planData(): LearningSnapshot = repository.tutor(token) {
    require(activeTutor(snapshot) == null) { "Resume saved work first" }
    snapshot
}

suspend fun LearningSession.tutorPlanWorkspace(): TutorPlanWorkspace {
    val data = planData()
    val blocked = unavailablePlanSources(data)
    val now = clock()
    val engine = TutorPlannerEngine(data, now, blocked)
    val plans = tutorPlans(data).map(engine::view)
    return TutorPlanWorkspace(plans.firstOrNull(), plans.drop(1), engine.preferences(null)?.minutes ?: DEFAULT_BUDGET)
}

suspend fun LearningSession.previewTutorPlan(budget: Int, zone: String = ZoneId.systemDefault().id): TutorPlanPreview {
    val data = planData()
    val blocked = unavailablePlanSources(data)
    val now = clock()
    return TutorPlannerEngine(data, now, blocked).preview(tutorPlanDate(now, zone), budget)
}

suspend fun LearningSession.acceptTutorPlan(preview: TutorPlanPreview, tasks: List<TutorPlanTask>, replace: Boolean) :
    TutorRef {
    val data = planData()
    val blocked = unavailablePlanSources(data)
    return repository.tutor(token) { acceptPlan(preview, tasks, clock(), blocked, replace) }
}

suspend fun LearningSession.updateTutorPlanTask(ref: TutorRef, index: Int, status: TutorTaskStatus,
    deferredTo: LocalDate? = null) = repository.tutor(token) { disposition(ref, index, status, deferredTo, clock()) }

suspend fun LearningSession.refreshTutorPlanProgress() = repository.tutor(token) { savePlanProgress(clock()) }

suspend fun LearningSession.launchTutorPlanTask(ref: TutorRef, index: Int): TutorPlanLaunch {
    val data = planData()
    val blocked = unavailablePlanSources(data)
    val digest = tutorInputDigest(data)
    return repository.tutor(token) {
        require(digest == tutorInputDigest(snapshot)) { "Plan inputs changed; refresh" }
        val task = planTask(ref, index, clock(), blocked)
        val entries = task.targets.map { target -> snapshot.entries.single(target::matches) }
        when (task.kind) {
            TutorTaskKind.REVIEW -> TutorPlanLaunch.Review(entries)
            TutorTaskKind.PRACTICE -> TutorPlanLaunch.Practice(PracticeRound(token, UUID.randomUUID(), entries, true))
            TutorTaskKind.DIAGNOSTIC -> TutorPlanLaunch.Diagnostic(
                startDiagnostic(checkNotNull(task.topic), task.targets))
            TutorTaskKind.LESSON -> TutorPlanLaunch.Lesson(startLesson(task.targets.single(), false))
            TutorTaskKind.READING -> TutorPlanLaunch.Reading(
                checkNotNull((entries.single().content as TutorTopic).source))
        }
    }
}

private const val DEFAULT_BUDGET = 30
