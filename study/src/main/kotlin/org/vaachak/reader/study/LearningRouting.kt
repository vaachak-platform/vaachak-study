package org.vaachak.reader.study

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.vaachak.study.core.ReaderSourceAnchor

internal class LearningRoute(val anchor: ReaderSourceAnchor?, val consume: () -> Unit,
                             val fromReader: (ReaderSourceAnchor) -> Unit)

/** Only an admitted edition/position survives the reader-to-practice navigation. */
internal class LearningRouting(private val model: LearningUiModel) {
    private var pending by mutableStateOf<ReaderSourceAnchor?>(null)

    fun canSelect(current: Destination, next: Destination): Boolean =
        current != Destination.PRACTICE || next == current || (!model.busy && !model.focused)

    fun selected(current: Destination, next: Destination) {
        if (current == Destination.PRACTICE && next != current) model.close()
        pending = null
    }

    fun profileChanged(profile: String?) { if (pending?.edition?.profileId != profile) pending = null }
    fun interrupt() { pending = null }

    fun route(profile: String?, select: (Destination) -> Unit) = LearningRoute(
        pending?.takeIf { it.edition.profileId == profile }, { pending = null },
        { anchor ->
            if (anchor.edition.profileId == profile) {
                select(Destination.PRACTICE)
                pending = anchor
            }
        },
    )
}

@Composable
internal fun ReaderCardAction(tag: String, enabled: Boolean, anchor: suspend () -> ReaderSourceAnchor) {
    val route = LocalLearningRoute.current ?: return
    ReaderAnchorAction(tag, enabled, anchor, ReaderAnchorText.CARD) { route.fromReader(it) }
}
