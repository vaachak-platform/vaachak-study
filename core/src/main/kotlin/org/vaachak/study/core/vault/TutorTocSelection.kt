package org.vaachak.study.core.vault

import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor

/** TOC labels are candidates only. Objectives and selection require explicit user input. */
class TutorTocSelection(val title: String, val objective: String, val source: ReaderSourceAnchor.Epub)

/** Build a complete proposed batch before the existing atomic encrypted import. */
fun tutorTocTopics(subject: UUID, existing: List<LearningEntry>, selected: List<TutorTocSelection>): List<TutorTopic> {
    val topics = existing.mapNotNull { it.content as? TutorTopic }.filter { it.subject == subject }
    require(selected.isNotEmpty() && topics.size + selected.size <= TutorLimits.TOPICS)
    require(selected.map { it.source.edition }.distinct().size == 1)
    val names = topics.map { LearningRules.normalized(it.title) }.toMutableSet()
    val sequences = (0 until TutorLimits.TOPICS).filterNot { index -> topics.any { it.sequence == index } }
    return selected.mapIndexed { index, row ->
        val title = LearningRules.text(row.title, TutorLimits.SHORT)
        require(names.add(LearningRules.normalized(title))) { "Duplicate topic" }
        val objective = TutorObjective(UUID.randomUUID(), row.objective)
        TutorTopic(subject, title, sequences[index], TutorTopicLinks(emptyList(), listOf(objective), emptyList()),
            row.source)
    }
}
