package org.vaachak.reader.study

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.vaachak.study.core.LibraryDocument

private const val PAGE_JUMP_MAX_INPUT_LENGTH = 10
private const val PAGE_LABEL_WEIGHT = 1.5f

@Composable
internal fun PdfReaderDialog(document: LibraryDocument, create: (LibraryDocument) -> PdfReaderController,
                             dismiss: () -> Unit) {
    var attempt by remember(document.id) { mutableIntStateOf(0) }
    val controller = remember(document.id, attempt) { create(document) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(controller, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { controller.close(); dismiss() }
        }
        controller.start()
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); controller.close() }
    }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            ReaderBody(document.title, controller, dismiss) { attempt++ }
        }
    }
}

internal data class ReaderView(val widthFit: Boolean = false, val zoom: Int = 1, val focus: Boolean = false)

@Composable
private fun ReaderBody(title: String, controller: PdfReaderController, dismiss: () -> Unit, retryOpen: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    var view by remember { mutableStateOf(ReaderView()) }
    var jump by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf<PdfTool?>(null) }
    var display by remember { mutableStateOf(false) }
    val update: (ReaderView) -> Unit = { next ->
        if (readerEdge(next.zoom) != readerEdge(view.zoom) && state.count > 0) {
            controller.request(state.target, readerEdge(next.zoom))
        }
        view = next
    }
    Column(Modifier.fillMaxSize().padding(8.dp).testTag("pdf-reader")) {
        if (view.focus) ReaderButton("Show tools", "pdf-tools") { update(view.copy(focus = false)) }
        else {
            ReaderHeader(title, state, dismiss) { update(view.copy(focus = true)) }
            PdfActionStrip(controller, state, { tools = it }, { display = true })
        }
        ReaderCanvas(state, view, controller, Modifier.weight(1f).fillMaxWidth(), retryOpen)
        if (!view.focus) ReaderPageControls(state, controller) { jump = true }
    }
    if (jump) PageJump(state.count, { jump = false }) { page ->
        jump = false
        controller.request(page)
    }
    tools?.let { initial ->
        val session = controller.toolsSession()
        if (session != null) PdfReaderTools(session, state.target, { tools = null }, initial) { page ->
            tools = null
            controller.request(page)
        }
    }
    if (display) PdfDisplay(view, update) { display = false }
}

@Composable
private fun ReaderHeader(title: String, state: ReaderState, dismiss: () -> Unit, focus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ReaderButton("‹", "pdf-back", modifier = Modifier.semantics {
            contentDescription = "Return to Library"
        }, action = dismiss)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("PDF · Local document", style = MaterialTheme.typography.bodySmall)
        }
        ReaderButton("Focus", "pdf-focus", state.frame != null, action = focus)
    }
    if (state.saveFailed) Text("Reading position could not be saved.")
    else if (state.savedPage == state.target) Text("Saved page ${state.target + 1}",
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ReaderCanvas(state: ReaderState, view: ReaderView, controller: PdfReaderController,
                         modifier: Modifier, retryOpen: () -> Unit) {
    Box(modifier.clipToBounds().background(readerSurround())
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant).testTag("pdf-canvas"),
        contentAlignment = Alignment.Center) {
        when {
            state.failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("PDF could not be opened or rendered. Return to Library or restart Study if the problem persists.")
                ReaderButton("Retry", "pdf-retry") {
                    if (state.count > 0) controller.request(state.target) else retryOpen()
                }
            }
            state.frame != null -> ReaderImage(state.frame, view, controller)
            else -> Text("Loading page…", Modifier.testTag("pdf-loading"))
        }
    }
}

@Composable
private fun ReaderImage(frame: ReaderFrame, view: ReaderView, controller: PdfReaderController) {
    val image = remember(frame) { frame.bitmap.asImageBitmap() }
    var visible by remember(frame) { mutableStateOf(false) }
    LaunchedEffect(frame, visible) {
        if (visible) {
            withFrameNanos { }
            withFrameNanos { }
            controller.displayed(frame)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ratio = image.width.toFloat() / image.height
        val baseWidth = if (view.widthFit) maxWidth else minOf(maxWidth, maxHeight * ratio)
        val width = baseWidth * view.zoom.toFloat()
        val height = width / ratio
        val canvasWidth = maxOf(maxWidth, width)
        val canvasHeight = maxOf(maxHeight, height)
        val x = rememberScrollState()
        val y = rememberScrollState()
        Box(Modifier.fillMaxSize().horizontalScroll(x).verticalScroll(y)) {
            Box(Modifier.width(canvasWidth).height(canvasHeight),
                contentAlignment = Alignment.Center) {
                Image(image, contentDescription = "PDF page ${frame.page + 1}; text selection is not available",
                    modifier = Modifier.width(width).height(height).testTag("pdf-raster").onGloballyPositioned {
                        val bounds = it.boundsInWindow()
                        visible = bounds.width > 0f && bounds.height > 0f
                    }, contentScale = ContentScale.Fit)
            }
        }
    }
}

@Composable
internal fun ReaderFitControls(view: ReaderView, update: (ReaderView) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FitButton("Fit page", "pdf-fit-page", !view.widthFit) { update(view.copy(widthFit = false)) }
        FitButton("Fit width", "pdf-fit-width", view.widthFit) { update(view.copy(widthFit = true)) }
        ReaderButton("−", "pdf-zoom-out", view.zoom > 1,
            modifier = Modifier.semantics { contentDescription = "Zoom out" }) {
            update(view.copy(zoom = view.zoom - 1))
        }
        ReaderButton("+", "pdf-zoom-in", view.zoom < READER_MAX_ZOOM,
            modifier = Modifier.semantics { contentDescription = "Zoom in" }) {
            update(view.copy(zoom = view.zoom + 1))
        }
    }
}

@Composable
private fun FitButton(label: String, tag: String, selected: Boolean, action: () -> Unit) {
    val modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .testTag(tag).semantics { this.selected = selected }
    if (selected) Button(onClick = action, modifier = modifier) { Text(label) }
    else OutlinedButton(onClick = action, modifier = modifier) { Text(label) }
}

@Composable
private fun ReaderPageControls(state: ReaderState, controller: PdfReaderController, jump: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("pdf-footer"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ReaderButton("Previous", "pdf-prev", state.target > 0, modifier = Modifier.weight(1f)) {
            controller.request(state.target - 1)
        }
        ReaderButton(if (state.count > 0) "Page ${state.target + 1} of ${state.count}" else "Page",
            "pdf-jump", state.count > 0, modifier = Modifier.weight(PAGE_LABEL_WEIGHT), action = jump)
        ReaderButton("Next", "pdf-next", state.target + 1 < state.count, modifier = Modifier.weight(1f)) {
            controller.request(state.target + 1)
        }
    }
}

@Composable
internal fun ReaderButton(label: String, tag: String, enabled: Boolean = true,
                         modifier: Modifier = Modifier, action: () -> Unit) {
    val target = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag)
    OutlinedButton(onClick = action, enabled = enabled, modifier = target) {
        Text(label)
    }
}

@Composable
private fun PageJump(count: Int, dismiss: () -> Unit, select: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    val page = jumpIndex(text, count)
    AlertDialog(onDismissRequest = dismiss, title = { Text("Jump to page") }, text = {
        OutlinedTextField(value = text,
            onValueChange = { text = it.take(PAGE_JUMP_MAX_INPUT_LENGTH) }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            isError = text.isNotBlank() && page == null,
            label = { Text("Page 1–$count") }, modifier = Modifier.testTag("pdf-jump-input"))
    }, confirmButton = {
        Button(onClick = { page?.let(select) }, enabled = page != null,
            modifier = Modifier.testTag("pdf-jump-confirm")) { Text("Go") }
    }, dismissButton = {
        ReaderButton("Cancel", "pdf-jump-cancel", action = dismiss)
    })
}
