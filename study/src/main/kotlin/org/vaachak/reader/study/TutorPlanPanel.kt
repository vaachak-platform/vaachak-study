package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningCard
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.TutorPlanLaunch
import org.vaachak.study.core.vault.TutorPlanTask
import org.vaachak.study.core.vault.TutorPlanTaskView
import org.vaachak.study.core.vault.TutorPlanView
import org.vaachak.study.core.vault.TutorPlanWorkspace
import org.vaachak.study.core.vault.TutorTaskKind
import org.vaachak.study.core.vault.TutorTaskStatus
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.launchTutorPlanTask
import org.vaachak.study.core.vault.refreshTutorPlanProgress
import org.vaachak.study.core.vault.updateTutorPlanTask
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun TutorTaskLabel(task: TutorPlanTask, workspace: TutorWorkspace.Browse) {
    val title = task.topic?.let { ref -> workspace.topics.singleOrNull(ref::matches)?.content as? TutorTopic }?.title
    val reason = when (task.kind) {
        TutorTaskKind.REVIEW -> "Due self-rated recall review"
        TutorTaskKind.DIAGNOSTIC -> "Not assessed · independent diagnostic"
        TutorTaskKind.PRACTICE -> "Revisit or consolidate · current mapped questions"
        TutorTaskKind.LESSON -> "Next incomplete authored lesson"
        TutorTaskKind.READING -> "Original linked reading · self-report only"
    }
    Text("$reason · ${task.minutes} min" + (title?.let { " · $it" } ?: ""))
    TutorTaskTargets(task, workspace)
}

@Composable
private fun TutorTaskTargets(task: TutorPlanTask, workspace: TutorWorkspace.Browse) {
    if (task.kind !in setOf(TutorTaskKind.REVIEW, TutorTaskKind.PRACTICE, TutorTaskKind.DIAGNOSTIC)) return
    val targets = task.targets.map { ref ->
        val entry = (workspace.cards + workspace.questions).singleOrNull(ref::matches)
        when (val value = entry?.content) {
            is LearningCard -> value.draft.front
            is QuestionDraft -> value.prompt
            else -> "Original revision no longer current"
        }
    }
    targets.forEach { Text(it) }
}

@Composable
internal fun TutorAcceptedPlanPanel(plan: TutorPlanView, workspace: TutorWorkspace.Browse, reload: () -> Unit,
                                    launch: (TutorPlanLaunch) -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    Text("Accepted plan · ${plan.date.date} · ${plan.date.zone} · revision ${plan.ordinal}")
    val completed = plan.tasks.filter { it.status == TutorTaskStatus.COMPLETED }
    Text("${completed.size} / ${plan.tasks.size} tasks complete · " +
        "${completed.sumOf { it.task.minutes }} estimated minutes")
    LearningButton("Save committed progress", "tutor-plan-save-progress") {
        model.task({ refreshTutorPlanProgress() }) { reload() }
    }
    plan.tasks.forEach { row ->
        TutorTaskLabel(row.task, workspace)
        Text("${row.status.name.lowercase().replaceFirstChar { it.uppercase() }}" +
            (row.deferredTo?.let { " · $it" } ?: ""))
        if (row.status == TutorTaskStatus.PENDING || row.status == TutorTaskStatus.BLOCKED) {
            TutorPlanActions(plan, row, reload, launch)
        }
    }
}

@Composable
private fun TutorPlanActions(plan: TutorPlanView, row: TutorPlanTaskView, reload: () -> Unit,
                             launch: (TutorPlanLaunch) -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val route = LocalNotesRoute.current
    val enabled = row.status == TutorTaskStatus.PENDING
    val index = row.index
    if (!enabled) Text("Original target, source or prerequisite unavailable. " +
        "Refresh or explicitly replace; no automatic remap.")
    val canStart = enabled && (row.task.kind != TutorTaskKind.READING || route != null)
    LearningButton("Start task", "tutor-plan-start-$index", canStart) {
        model.task({ launchTutorPlanTask(plan.ref, index) }) { result ->
            when (result) {
                is TutorPlanLaunch.Lesson -> model.publishTutor(TutorWorkspace.Lesson(result.view))
                is TutorPlanLaunch.Diagnostic -> model.publishTutor(TutorWorkspace.Diagnostic(result.view))
                is TutorPlanLaunch.Reading -> { model.close(); route?.openSource?.invoke(result.anchor) }
                else -> launch(result)
            }
        }
    }
    if (row.task.kind == TutorTaskKind.READING && enabled) {
        LearningButton("Mark reading done · self-report", "tutor-plan-read-done-$index") {
            model.task({ updateTutorPlanTask(plan.ref, index, TutorTaskStatus.COMPLETED) }) { reload() }
        }
    }
    LearningButton("Skip task · no score", "tutor-plan-skip-$index") {
        model.task({ updateTutorPlanTask(plan.ref, index, TutorTaskStatus.SKIPPED) }) { reload() }
    }
    TutorDeferTask(plan, index, reload)
}

@Composable
private fun TutorDeferTask(plan: TutorPlanView, index: Int, reload: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val today = LocalDate.now(ZoneId.of(plan.date.zone))
    var open by remember(plan.ref.id, index) { mutableStateOf(false) }
    var text by remember(plan.ref.id, index) { mutableStateOf(today.plusDays(1).toString()) }
    LearningButton("Defer task", "tutor-plan-defer-$index") { open = !open }
    if (!open) return
    TutorField("Later date (YYYY-MM-DD)", "tutor-plan-date-$index", text) { text = it }
    val day = runCatching { LocalDate.parse(text) }.getOrNull()?.takeIf { it > today }
    LearningButton("Confirm defer · no score", "tutor-plan-confirm-defer-$index", day != null) {
        model.task({ updateTutorPlanTask(plan.ref, index, TutorTaskStatus.DEFERRED, checkNotNull(day)) }) {
            open = false; reload()
        }
    }
}

@Composable
internal fun TutorPlanHistory(data: TutorPlanWorkspace, workspace: TutorWorkspace.Browse) {
    var expanded by remember { mutableStateOf(false) }
    LearningButton("Previous plan revisions (${data.history.size})", "tutor-plan-history") { expanded = !expanded }
    if (!expanded) return
    data.history.forEach { plan ->
        Text("${plan.date.date} · ${plan.date.zone} · revision ${plan.ordinal} · ${plan.budget} minutes")
        plan.tasks.forEach { row -> TutorTaskLabel(row.task, workspace); Text(row.status.name) }
    }
}
