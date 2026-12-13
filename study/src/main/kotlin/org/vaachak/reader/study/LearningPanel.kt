package org.vaachak.reader.study

import android.net.Uri
import android.content.ContentResolver
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedCard
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.vaachak.study.core.vault.LearningImport
import org.vaachak.study.core.vault.LearningSession
import org.vaachak.study.core.vault.validateCards
import org.vaachak.study.core.vault.validateQuestions
import java.io.InputStream
import java.util.UUID

internal val LocalLearningRoute = staticCompositionLocalOf<LearningRoute?> { null }
internal val LocalLearningModel = staticCompositionLocalOf<LearningUiModel?> { null }

private class ImportTarget(val deck: UUID?)
private class LearningHandoff(val uri: Uri, val target: ImportTarget)

@Composable
internal fun LearningPanel(profile: String, model: LearningUiModel) {
    val privacy = LocalNotesPrivacy.current
    val route = LocalLearningRoute.current
    val resolver = LocalContext.current.contentResolver
    var target by remember(profile) { mutableStateOf<ImportTarget?>(null) }
    var handoff by remember(profile) { mutableStateOf<LearningHandoff?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        handoff = target?.let { choice -> uri?.takeIf { it.scheme == "content" }?.let { LearningHandoff(it, choice) } }
        target = null
    }
    DisposableEffect(profile, model) { onDispose { model.close() } }
    val pick: (UUID?) -> Unit = { deck ->
        target = ImportTarget(deck)
        model.close()
        try { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        catch (_: Exception) { target = null; handoff = null }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!model.focused) ScreenTitle(Destination.PRACTICE)
        model.message?.let { Text(it) }
        if (!model.opened) {
            OutlinedCard(Modifier.fillMaxWidth().testTag("empty-practice")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Private flashcards, practice and examinations")
                    Text("Learning content, schedules, answer keys and history are encrypted on this device.")
                    if (handoff != null) {
                        Text("File selected. Reopen private learning to preview; nothing has been imported.")
                    }
                    NoteButton("Open private learning", "learning-enter", privacy != null && target == null) {
                        privacy?.protect()
                        val selected = handoff
                        model.enter(profile, route?.anchor) {
                            route?.consume?.invoke()
                            if (selected != null && model.exam == null && model.submittedExam == null) {
                                model.previewImport(resolver, selected)
                            }
                            handoff = null
                        }
                    }
                    if (handoff != null) NoteButton("Cancel import", "learning-import-cancel") { handoff = null }
                }
            }
        } else {
            CompositionLocalProvider(LocalSaveableStateRegistry provides null, LocalLearningModel provides model) {
                LearningPrivate(model, pick)
            }
        }
    }
}

@Composable
internal fun LearningButton(label: String, tag: String, enabled: Boolean = true, action: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    NoteButton(label, tag, enabled && !model.busy) { model.guarded(action) }
}

@Composable
internal fun LearningBack(cancel: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    BackHandler { if (!model.busy) model.guarded(cancel) }
}

private fun LearningUiModel.previewImport(resolver: ContentResolver, selected: LearningHandoff) {
    task({ readImport(selected.target.deck, importDispatcher) {
        checkNotNull(resolver.openInputStream(selected.uri))
    } }, ::showPreview)
}

/** Decode only inside the authorized operation, then validate before publishing the preview. */
internal suspend fun LearningSession.readImport(deck: UUID?, io: CoroutineDispatcher,
                                                open: () -> InputStream): LearningPreview {
    return if (deck == null) {
        val drafts = withContext(io) { open().use(LearningImport::questions) }
        LearningPreview.Questions(validateQuestions(drafts))
    } else {
        val drafts = withContext(io) { open().use(LearningImport::cards) }
        LearningPreview.Cards(deck, validateCards(deck, drafts))
    }
}
