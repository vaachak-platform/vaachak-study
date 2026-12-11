package org.vaachak.reader.study

import androidx.compose.runtime.Composable

@Composable
internal fun privateEditorVisible(model: StudyViewModel): Boolean =
    LocalNotesRoute.current?.anchor != null || model.notesUi.editor?.editing == true
