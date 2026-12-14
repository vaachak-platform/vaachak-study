package org.vaachak.study.core.vault

suspend fun LearningSession.resetTutorPlans(ref: TutorRef, count: Int) =
    repository.tutor(token) { resetPlans(ref, count) }
