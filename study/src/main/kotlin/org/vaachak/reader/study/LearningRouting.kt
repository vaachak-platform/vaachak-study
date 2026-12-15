package org.vaachak.reader.study

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.vaachak.study.core.ReaderSourceAnchor

internal class LearningRoute(val anchor: ReaderSourceAnchor?, val consume: () -> Unit,
                             val fromReader: (ReaderSourceAnchor) -> Unit,
                             val fromTutorReader: (ReaderSourceAnchor) -> Unit)

internal fun Destination.isLearningDestination() = this == Destination.PRACTICE || this == Destination.TUTOR

/** Only an admitted edition/position survives the reader-to-practice navigation. */
internal class LearningRouting(private val model: LearningUiModel) {
    private var pending by mutableStateOf<ReaderSourceAnchor?>(null)
    private var target by mutableStateOf<Destination?>(null)

    fun canSelect(current: Destination, next: Destination): Boolean =
        !current.isLearningDestination() || next == current || (!model.busy && !model.focused)

    fun selected(current: Destination, next: Destination) {
        if (current.isLearningDestination() && next != current) model.close()
        interrupt()
    }

    fun profileChanged(profile: String?) { if (pending?.edition?.profileId != profile) interrupt() }
    fun interrupt() { pending = null; target = null }

    fun route(profile: String?, current: Destination, select: (Destination) -> Unit) = LearningRoute(
        pending?.takeIf { it.edition.profileId == profile && target == current }, ::interrupt,
        { anchor -> fromReader(profile, anchor, Destination.PRACTICE, select) },
        { anchor -> fromReader(profile, anchor, Destination.TUTOR, select) },
    )

    private fun fromReader(profile: String?, anchor: ReaderSourceAnchor,
                           next: Destination, select: (Destination) -> Unit) {
        if (anchor.edition.profileId == profile) {
            select(next)
            target = next
            pending = anchor
        }
    }
}

@Composable
internal fun ReaderCardAction(tag: String, enabled: Boolean, anchor: suspend () -> ReaderSourceAnchor) {
    val route = LocalLearningRoute.current ?: return
    ReaderAnchorAction(tag, enabled, anchor, ReaderAnchorText.CARD) { route.fromReader(it) }
}

@Composable
internal fun ReaderTutorAction(tag: String, enabled: Boolean, anchor: suspend () -> ReaderSourceAnchor) {
    val route = LocalLearningRoute.current ?: return
    ReaderAnchorAction(tag, enabled, anchor, ReaderAnchorText.TUTOR) { route.fromTutorReader(it) }
}
