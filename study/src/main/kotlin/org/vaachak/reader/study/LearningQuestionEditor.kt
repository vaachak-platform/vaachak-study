package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.LearningLimits
import org.vaachak.study.core.vault.QuestionChoices
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.QuestionType

private class QuestionForm(old: QuestionDraft?) {
    var topic by mutableStateOf(old?.topic.orEmpty())
    var prompt by mutableStateOf(old?.prompt.orEmpty())
    var explain by mutableStateOf(old?.explain.orEmpty())
    var type by mutableStateOf(old?.type ?: QuestionType.SINGLE)
    var options by mutableStateOf(old?.options ?: listOf("", ""))
    var correct by mutableStateOf(old?.correct ?: emptySet())

    fun chooseType(value: QuestionType) {
        if (type == value) return
        if (value == QuestionType.TRUE_FALSE) options = listOf("True", "False")
        else if (type == QuestionType.TRUE_FALSE) options = listOf("", "")
        type = value
        correct = emptySet()
    }

    fun select(index: Int) {
        correct = if (type == QuestionType.MULTIPLE) {
            if (index in correct) correct - index else correct + index
        } else setOf(index)
    }
}

@Composable
internal fun QuestionEditor(entry: LearningEntry?, back: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val old = entry?.content as? QuestionDraft
    val source = if (entry == null) model.anchor else old?.source
    val form = remember(entry?.id) { QuestionForm(old) }
    Text(if (entry == null) "New question" else "Edit question")
    LearningField("Topic", "learning-topic", form.topic, LearningLimits.NAME) { form.topic = it }
    LearningField("Prompt", "learning-prompt", form.prompt, LearningLimits.TEXT) { form.prompt = it }
    QuestionType.entries.forEach { type ->
        LearningButton((if (form.type == type) "Selected: " else "") + questionLabel(type),
            "learning-question-type-${type.name}") { form.chooseType(type) }
    }
    QuestionOptions(form)
    LearningField("Explanation (required)", "learning-explain", form.explain, LearningLimits.TEXT) { form.explain = it }
    if (source != null) Text("Linked reader position · original edition only")
    if (entry != null && source != null) LearningSource(entry, "Discard changes and open original source")
    LearningButton("Save question", "learning-save-question", form.correct.isNotEmpty()) {
        val draft = QuestionDraft(form.topic, form.type, form.prompt,
            QuestionChoices(form.options, form.correct), form.explain, source)
        model.save({ question(draft, entry) }, back)
    }
    LearningDiscard(back)
}

@Composable
private fun QuestionOptions(form: QuestionForm) {
    Text("Options and answer key")
    form.options.forEachIndexed { index, value ->
        if (form.type == QuestionType.TRUE_FALSE) Text(value)
        else LearningField("Option ${index + 1}", "learning-option-$index", value, LearningLimits.OPTION) { next ->
            form.options = form.options.mapIndexed { i, text -> if (i == index) next else text }
        }
        LearningButton(if (index in form.correct) "Correct answer selected" else "Mark as correct",
            "learning-key-$index") { form.select(index) }
    }
    if (form.type != QuestionType.TRUE_FALSE) {
        LearningButton("Add option", "learning-add-option", form.options.size < LearningLimits.MAX_OPTIONS) {
            form.options = form.options + ""
        }
        LearningButton("Remove last option", "learning-remove-option", form.options.size > LearningLimits.MIN_OPTIONS) {
            form.options = form.options.dropLast(1)
            form.correct = form.correct.filter { it in form.options.indices }.toSet()
        }
    }
}

internal fun questionLabel(type: QuestionType) = when (type) {
    QuestionType.SINGLE -> "Single choice"
    QuestionType.MULTIPLE -> "Multiple selection (exact set)"
    QuestionType.TRUE_FALSE -> "True / False"
}
