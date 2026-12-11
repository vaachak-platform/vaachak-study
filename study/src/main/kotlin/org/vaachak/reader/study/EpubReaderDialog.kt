package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.vaachak.study.core.EpubRenderPage
import org.vaachak.study.core.EpubSession
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.ReaderSourceAnchor

@Composable
internal fun EpubReaderDialog(document: LibraryDocument, open: suspend (LibraryDocument) -> EpubSession,
    dismiss: () -> Unit) = EpubReaderDialog(document, open, null, dismiss)

@Composable
internal fun EpubReaderDialog(document: LibraryDocument, open: suspend (LibraryDocument) -> EpubSession,
    anchor: ReaderSourceAnchor.Epub?, dismiss: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var controller by remember { mutableStateOf<EpubReaderController?>(null) }
    var openFailed by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val exit by rememberUpdatedState(dismiss)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) exit() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(document.id, attempt) {
        var session: EpubSession? = null
        var ownedReader: EpubReaderController? = null
        var failed = false
        try {
            coroutineScope {
                val opened = open(document)
                session = opened
                val reader = EpubReaderController(opened, this)
                ownedReader = reader
                controller = reader
                val watcher = launch { opened.authorized.collect { if (!it) reader.stop(failure = true) } }
                try {
                    reader.initialize(anchor)
                    snapshotFlow { reader.failed }.first { it }
                    failed = true
                } finally { watcher.cancel() }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        finally {
            if (!finishEpubReader(ownedReader, session)) failed = true
            // A cancelled effect belongs to a departing reader, not a new composition.
            if (currentCoroutineContext().isActive) {
                controller = null
                openFailed = failed
            }
        }
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false,
        dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val current = controller
            if (current == null || current.failed || openFailed) {
                EpubUnavailable(openFailed && current == null, dismiss) {
                    openFailed = false
                    attempt++
                }
            } else EpubReaderBody(document.title, current, dismiss)
        }
    }
}

private const val FINAL_SAVE_TIMEOUT_MS = 2_000L
private const val PHONE_PANEL_FRACTION = 0.65f

internal suspend fun finishEpubReader(reader: EpubReaderController?, session: EpubSession?): Boolean {
    val target = reader?.closingTarget
    reader?.stop()
    return withContext(NonCancellable) {
        try {
            try {
                if (target != null) withTimeout(FINAL_SAVE_TIMEOUT_MS) { session?.save(target) }
            } finally { session?.close() }
            true
        } catch (_: Exception) { false }
    }
}

@Composable
private fun EpubUnavailable(failed: Boolean, dismiss: () -> Unit, retry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
        Text(if (failed) ("EPUB could not open or render. The edition may be unsupported or unavailable. " +
            "Your original is unchanged.")
            else "Preparing local EPUB…", Modifier.testTag(if (failed) "epub-error" else "epub-loading"))
        EpubButton("Return to Library", "epub-back", action = dismiss)
        if (failed) EpubButton("Retry", "epub-retry", action = retry)
    }
}

internal enum class EpubPanel { CONTENTS, SEARCH, BOOKMARKS, DISPLAY }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpubReaderBody(title: String, model: EpubReaderController, dismiss: () -> Unit) {
    var panel by remember { mutableStateOf<EpubPanel?>(null) }
    var focus by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(8.dp).testTag("epub-reader")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EpubButton("Back", "epub-back", action = dismiss)
            Text(title, Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium)
            EpubButton(if (focus) "Show tools" else "Focus", "epub-focus") {
                focus = !focus
                panel = null
            }
        }
        if (!focus) {
            Text(if (model.saved) "Reading position saved · approximate" else "EPUB · Local document",
                Modifier.testTag("epub-status"))
            FlowRow(Modifier.testTag("epub-action-strip"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ReaderNoteAction("epub-create-note", model.ready && !model.busy) {
                    model.session.source.anchor(checkNotNull(model.bookmarkTarget))
                }
                EpubPanel.entries.forEach { item ->
                    EpubButton(item.name.lowercase().replaceFirstChar { it.uppercase() },
                        "epub-${item.name.lowercase()}") {
                        panel = if (panel == item) null else item
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = StudyLayout.wide(maxWidth.value, LocalDensity.current.fontScale)
            val panelHeight = maxHeight * PHONE_PANEL_FRACTION
            val showPanel = panel
            if (wide) Row(Modifier.fillMaxSize()) {
                EpubCanvas(model, Modifier.weight(1f).fillMaxSize()) { panel = null }
                if (showPanel != null) EpubTools(showPanel, model, Modifier.width(300.dp), { panel = null })
            } else {
                EpubCanvas(model, Modifier.fillMaxSize()) { panel = null }
                if (showPanel != null) EpubPhoneSheet(showPanel, model, panelHeight) { panel = null }
            }
        }
        if (!focus) EpubFooter(model)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpubPhoneSheet(panel: EpubPanel, model: EpubReaderController,
                           height: androidx.compose.ui.unit.Dp, close: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        EpubTools(panel, model, Modifier.fillMaxWidth().heightIn(max = height), close)
    }
}

@Composable
private fun EpubCanvas(model: EpubReaderController, modifier: Modifier, hidePanel: () -> Unit) {
    Box(modifier.clipToBounds().border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        .testTag("epub-canvas"), contentAlignment = Alignment.Center) {
        val page = model.page
        val appearance = model.appearance
        val query = model.highlight
        val webModifier = Modifier.fillMaxSize()
        // Compose owns this host. Each admitted page gets a new child WebView, not a new slot.
        AndroidView(factory = ::EpubWebHost,
            modifier = if (page == null) webModifier else webModifier.testTag("epub-web"),
            onRelease = { it.release() },
            update = { host ->
                host.render(page, appearance, query) { candidate -> model.webCallbacks(candidate, hidePanel) }
            })
        when {
            model.invalid -> Column {
                Text("Saved reading position is unavailable. Start again only if you choose.")
                EpubButton("Start from beginning", "epub-start") { model.navigate(EpubTarget(0)) }
            }
            page == null -> Text("Loading chapter…")
            else -> Unit
        }
    }
}

private fun EpubReaderController.webCallbacks(page: EpubRenderPage,
                                            hidePanel: () -> Unit) = EpubWebCallbacks(
    { frame(page, it) }, { moved(page, it) },
    { target ->
        if (ready && !busy && accepts(page)) {
            hidePanel()
            navigate(target)
        }
    },
    { if (accepts(page)) stop(failure = true) },
)

@Composable
private fun EpubFooter(model: EpubReaderController) {
    val index = model.page?.target?.chapter ?: 0
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("epub-footer"), verticalAlignment =
        Alignment.CenterVertically) {
        EpubButton("Previous", "epub-prev", model.ready && !model.busy && index > 0) {
            model.navigate(EpubTarget(index - 1))
        }
        Text("Chapter ${index + 1} of ${model.session.chapters.size}", Modifier.padding(4.dp).testTag("epub-chapter"))
        EpubButton("Next", "epub-next", model.ready && !model.busy && index + 1 < model.session.chapters.size) {
            model.navigate(EpubTarget(index + 1))
        }
    }
}

@Composable
internal fun EpubButton(label: String, tag: String, enabled: Boolean = true, action: () -> Unit) {
    OutlinedButton(onClick = action, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp).testTag(tag)) {
        Text(label)
    }
}
