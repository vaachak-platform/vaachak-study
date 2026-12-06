package org.vaachak.reader.study

import androidx.activity.compose.BackHandler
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

@Composable
fun StudyApp(model: StudyViewModel) {
    val display by model.display.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    var destination by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var previous by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    val select: (Destination) -> Unit = { next ->
        if (destination != Destination.SETTINGS && next == Destination.SETTINGS) previous = destination
        destination = next
        category = null
    }
    StudyTheme(display) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                val wide = StudyLayout.wide(maxWidth.value, LocalDensity.current.fontScale)
                BackHandler(destination != Destination.TODAY) {
                    if (destination == Destination.SETTINGS && category != null && !wide) category = null
                    else select(if (destination == Destination.SETTINGS) previous else Destination.TODAY)
                }
                Column {
                    StudyHeader(profiles.singleOrNull { it.active }?.name,
                        onSettings = { select(Destination.SETTINGS) }, onProfile = {
                            select(Destination.SETTINGS)
                            category = SettingsCategory.GENERAL
                        })
                    if (wide) {
                        Row(Modifier.weight(1f)) {
                            StudyRail(destination, select)
                            Column(Modifier.weight(1f)) {
                                StudyContent(destination, model, wide, category) { category = it }
                            }
                        }
                    } else {
                        Column(Modifier.weight(1f)) {
                            StudyContent(destination, model, wide, category) { category = it }
                        }
                        StudyBottomBar(destination, select)
                    }
                }
            }
        }
    }
}
