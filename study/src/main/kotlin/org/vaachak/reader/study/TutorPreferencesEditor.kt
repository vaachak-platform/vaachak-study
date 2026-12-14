package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.util.UUID
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorDepth
import org.vaachak.study.core.vault.TutorHints
import org.vaachak.study.core.vault.TutorLevel
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorPace
import org.vaachak.study.core.vault.TutorPreferences
import org.vaachak.study.core.vault.TutorStudySettings
import org.vaachak.study.core.vault.TutorSubject
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.saveTutorPreferences

private const val DEFAULT_MINUTES = 30

private class PreferenceDraft(old: TutorPreferences?) {
    var goal by mutableStateOf(old?.goal.orEmpty())
    var language by mutableStateOf(old?.language.orEmpty())
    var minutes by mutableStateOf((old?.minutes ?: DEFAULT_MINUTES).toString())
    var date by mutableStateOf(old?.goalDate?.toString().orEmpty())
    var level by mutableStateOf(old?.level ?: TutorLevel.UNSET)
    var pace by mutableStateOf(old?.pace ?: TutorPace.STANDARD)
    var depth by mutableStateOf(old?.depth ?: TutorDepth.STANDARD)
    var hints by mutableStateOf(old?.hints ?: TutorHints.ON_REQUEST)
}

@Composable
internal fun TutorPreferencesEditor(workspace: TutorWorkspace.Browse) {
    var subject by remember { mutableStateOf<UUID?>(null) }
    Text("Study preferences · self-declared, not an assessment")
    LearningButton(if (subject == null) "Selected: Profile defaults" else "Profile defaults", "tutor-pref-profile") {
        subject = null
    }
    workspace.subjects.forEach { entry ->
        LearningButton((if (subject == entry.id) "Selected: " else "") + (entry.content as TutorSubject).name,
            "tutor-pref-${entry.id}") { subject = entry.id }
    }
    val previous = workspace.preferences.singleOrNull { (it.content as TutorPreferences).subject == subject }
    val defaults = workspace.preferences.singleOrNull { (it.content as TutorPreferences).subject == null }
    val draft = remember(subject, previous) {
        PreferenceDraft((previous ?: defaults)?.content as? TutorPreferences)
    }
    PreferenceForm(draft)
    PreferenceSave(subject, previous, draft)
    if (previous != null) TutorRemove(previous, "Reset preferences", true)
}

@Composable
private fun PreferenceForm(draft: PreferenceDraft) {
    TutorField("Study goal", "tutor-pref-goal", draft.goal) { draft.goal = it }
    TutorField("Content language", "tutor-pref-language", draft.language) { draft.language = it }
    TutorField("Daily minutes (5–180)", "tutor-pref-minutes", draft.minutes) { draft.minutes = it }
    TutorField("Optional goal date (YYYY-MM-DD)", "tutor-pref-date", draft.date) { draft.date = it }
    TutorChoices("Starting level", "tutor-level", TutorLevel.entries, draft.level) { draft.level = it }
    TutorChoices("Pace", "tutor-pace", TutorPace.entries, draft.pace) { draft.pace = it }
    TutorChoices("Depth", "tutor-depth", TutorDepth.entries, draft.depth) { draft.depth = it }
    TutorChoices("Hints", "tutor-hints", TutorHints.entries, draft.hints) { draft.hints = it }
}

@Composable
private fun PreferenceSave(subject: UUID?, previous: LearningEntry?, draft: PreferenceDraft) {
    val model = checkNotNull(LocalLearningModel.current)
    val minutes = draft.minutes.toIntOrNull()
    val date = runCatching { LocalDate.parse(draft.date) }.getOrNull()
    val valid = minutes != null && minutes in TutorLimits.MIN_MINUTES..TutorLimits.MAX_MINUTES &&
        (draft.date.isBlank() || date != null) && draft.goal.isNotBlank() && draft.language.isNotBlank()
    LearningButton("Save preferences", "tutor-save-preferences", valid) {
        model.task({
            val settings = TutorStudySettings(draft.level, draft.pace, draft.depth, checkNotNull(minutes), draft.hints)
            saveTutorPreferences(TutorPreferences(subject, draft.goal, draft.language, settings, date),
                previous?.tutorRef())
        }) { model.refreshTutor() }
    }
}
