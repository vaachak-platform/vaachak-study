package org.vaachak.reader.study

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Button(enabled = enabled && !busy, modifier = Modifier.heightIn(min = 48.dp).testTag(tag), onClick = {
        busy = true
        failed = false
        scope.launch {
            try { route.fromReader(anchor()) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }) { Text("Add card") }
    if (failed) Text("Reader position unavailable. No learning record was created.")
}
