package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.TutorPlanLaunch
import org.vaachak.study.core.vault.TutorPlanPreview
import org.vaachak.study.core.vault.TutorPlanTask
import org.vaachak.study.core.vault.TutorPlanWorkspace
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.acceptTutorPlan
import org.vaachak.study.core.vault.previewTutorPlan
import org.vaachak.study.core.vault.refreshTutorPlanProgress
import org.vaachak.study.core.vault.resetTutorPlans
import org.vaachak.study.core.vault.tutorPlanWorkspace

private class PlannerUiState {
    var data by mutableStateOf<TutorPlanWorkspace?>(null)
    var minutes by mutableStateOf("")
    var preview by mutableStateOf<TutorPlanPreview?>(null)
    var tasks by mutableStateOf<List<TutorPlanTask>>(emptyList())
    var replace by mutableStateOf(false)
    var launch by mutableStateOf<TutorPlanLaunch?>(null)
    fun publishPreview(value: TutorPlanPreview) { preview = value; tasks = value.tasks; replace = false }
    fun clearPreview() { preview = null; tasks = emptyList(); replace = false }
}

@Composable
internal fun TutorPlanner(workspace: TutorWorkspace.Browse) {
    val model = checkNotNull(LocalLearningModel.current)
    val state = remember { PlannerUiState() }
    val reload: () -> Unit = { model.task({ tutorPlanWorkspace() }) {
        state.data = it
        if (state.minutes.isBlank()) state.minutes = it.suggestedMinutes.toString()
    } }
    LaunchedEffect(Unit) { reload() }
    val active = state.launch
    if (active != null) {
        val done: () -> Unit = {
            model.focus(false)
            state.launch = null
            model.task({ refreshTutorPlanProgress() }) { model.refreshTutor() }
        }
        when (active) {
            is TutorPlanLaunch.Review -> CardReview(active.cards, done)
            is TutorPlanLaunch.Practice -> PracticeReview(active.round, done)
            else -> Unit
        }
        return
    }
    Text("Private study planner · estimates, not measured study time")
    LearningButton("Refresh saved plan", "tutor-plan-refresh", action = reload)
    val data = state.data
    if (data == null) {
        Text(if (model.busy) "Loading planner…" else "Planner unavailable. Refresh to retry.")
        return
    }
    val current = data.current
    if (current == null) Text("No accepted plan. Generate and confirm a preview.")
    else TutorAcceptedPlanPanel(current, workspace, reload) { state.launch = it; model.focus(true) }
    if (current != null) TutorResetPlans(data) { state.clearPreview(); reload() }
    TutorPlanHistory(data, workspace)
    TutorPlanPreviewPanel(state, workspace, reload)
}

@Composable
private fun TutorPlanPreviewPanel(state: PlannerUiState, workspace: TutorWorkspace.Browse, reload: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    TutorField("Available minutes (5–180)", "tutor-plan-minutes", state.minutes) {
        state.minutes = it; state.clearPreview()
    }
    val minutes = state.minutes.toIntOrNull()?.takeIf { it in TutorLimits.MIN_MINUTES..TutorLimits.MAX_MINUTES }
    LearningButton("Generate preview", "tutor-plan-preview", minutes != null) {
        model.task({ previewTutorPlan(checkNotNull(minutes)) }, state::publishPreview)
    }
    val preview = state.preview ?: return
    Text("Preview · ${preview.date.date} · ${preview.date.zone}")
    Text("${state.tasks.sumOf { it.minutes }} / ${preview.budget} estimated minutes · " +
        "${preview.budget - state.tasks.sumOf { it.minutes }} unused")
    Text("${preview.blocked} blocked by prerequisites/source · ${preview.withoutMaterial} topics without material")
    Text("${preview.retained} outstanding tasks proposed · ${preview.omittedOutstanding} outstanding tasks not fitted")
    if (state.tasks.isEmpty()) Text("No whole eligible tasks fit. Add material, adjust minutes or retain unused time.")
    TutorEditPlanTasks(state, workspace, preview)
    val prior = state.data?.current != null
    if (prior) {
        Text("Prior plan remains in history. Confirm explicitly to replace or carry forward its outstanding work.")
        LearningButton(if (state.replace) "Selected: Replace or carry forward" else "Replace or carry forward",
            "tutor-plan-replace") { state.replace = !state.replace }
    }
    LearningButton("Accept plan", "tutor-plan-accept", state.tasks.isNotEmpty() && (!prior || state.replace)) {
        model.task({ acceptTutorPlan(preview, state.tasks, state.replace) }) { state.clearPreview(); reload() }
    }
    LearningButton("Discard preview", "tutor-plan-discard", action = state::clearPreview)
}

@Composable
private fun TutorEditPlanTasks(state: PlannerUiState, workspace: TutorWorkspace.Browse, preview: TutorPlanPreview) {
    state.tasks.forEachIndexed { index, task ->
        TutorTaskLabel(task, workspace)
        LearningButton("Move up", "tutor-plan-up-$index", index > 0) {
            val next = state.tasks.toMutableList(); next.add(index - 1, next.removeAt(index)); state.tasks = next
        }
        LearningButton("Remove task", "tutor-plan-remove-$index") {
            state.tasks = state.tasks.filterIndexed { i, _ -> i != index }
        }
    }
    var choices by remember(preview) { mutableStateOf(false) }
    LearningButton("Add eligible task", "tutor-plan-choices") { choices = !choices }
    if (!choices) return
    Text("Choose whole tasks or individual cards/questions. Remove a selected task to change its targets.")
    val used = state.tasks.flatMap { it.targets }.map { it.id }.toSet()
    val remaining = preview.budget - state.tasks.sumOf { it.minutes }
    preview.choices.forEachIndexed { index, task ->
        if (task.minutes <= remaining && task.targets.none { it.id in used }) {
            TutorTaskLabel(task, workspace)
            LearningButton("Add this task", "tutor-plan-add-$index") { state.tasks = state.tasks + task }
        }
    }
}

@Composable
private fun TutorResetPlans(data: TutorPlanWorkspace, reload: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val current = checkNotNull(data.current)
    var confirm by remember(current.ref.id) { mutableStateOf(false) }
    LearningButton("Reset all saved plans", "tutor-plan-reset") { confirm = true }
    if (confirm) {
        val count = data.history.size + 1
        Text("Delete $count plan revisions and their progress? Learning evidence and curriculum remain.")
        Text("Logical deletion only, not secure erasure.")
        LearningButton("Confirm plan reset", "tutor-plan-reset-confirm") {
            model.task({ resetTutorPlans(current.ref, count) }) { confirm = false; reload() }
        }
        LearningButton("Keep plans", "tutor-plan-reset-cancel") { confirm = false }
    }
}
