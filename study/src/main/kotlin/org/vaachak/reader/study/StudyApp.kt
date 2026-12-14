package org.vaachak.reader.study

import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@Composable
fun StudyApp(model: StudyViewModel, window: Window? = null) {
    val display by model.display.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    var destination by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var previous by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    val routing = remember(model, window) { StudyNotesRouting(model.notesUi, window) }
    val active = profiles.singleOrNull { it.active }?.id
    val learning = remember(model) { LearningRouting(model.learningUi) }
    val select: (Destination) -> Unit = { next ->
        if (learning.canSelect(destination, next) && routing.select(destination, next)) {
            learning.selected(destination, next)
            if (destination != Destination.SETTINGS && next == Destination.SETTINGS) previous = destination
            destination = next
            category = null
        }
    }
    LaunchedEffect(active) { routing.profileChanged(active); learning.profileChanged(active) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(routing, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) { routing.interruptPending(); learning.interrupt() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(destination) {
        if (destination != Destination.NOTES && !destination.isLearningDestination()) {
            withFrameNanos { }
            withFrameNanos { }
            routing.privacy?.release()
        }
    }
    val route = routing.route(active, select)
    CompositionLocalProvider(LocalNotesRoute provides route, LocalNotesPrivacy provides routing.privacy,
        LocalStudyNavigation provides select, LocalLearningRoute provides learning.route(active, destination, select)) {
        StudyTheme(display) {
            StudyShell(model, ShellRoute(destination, previous, category, profiles.singleOrNull { it.active }?.name),
                select) { category = it }
        }
    }
}

private class ShellRoute(val destination: Destination, val previous: Destination,
                         val category: SettingsCategory?, val profileName: String?)

@Composable
private fun StudyShell(model: StudyViewModel, state: ShellRoute, select: (Destination) -> Unit,
                       setCategory: (SettingsCategory?) -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            val wide = StudyLayout.wide(maxWidth.value, LocalDensity.current.fontScale)
            BackHandler(state.destination != Destination.TODAY) {
                if (state.destination == Destination.SETTINGS && state.category != null && !wide) setCategory(null)
                else select(if (state.destination == Destination.SETTINGS) state.previous else Destination.TODAY)
            }
            val chrome = (state.destination != Destination.NOTES || !privateEditorVisible(model)) &&
                (!state.destination.isLearningDestination() || !model.learningUi.focused)
            Column {
                if (chrome) StudyHeader(state.profileName,
                    onSettings = { select(Destination.SETTINGS) }, onProfile = {
                        select(Destination.SETTINGS)
                        setCategory(SettingsCategory.GENERAL)
                    })
                Row(Modifier.weight(1f)) {
                    if (wide && chrome) StudyRail(state.destination, select)
                    Column(Modifier.weight(1f)) {
                        StudyContent(state.destination, model, wide, state.category, setCategory)
                    }
                }
                if (!wide && chrome) StudyBottomBar(state.destination, select)
            }
        }
    }
}
