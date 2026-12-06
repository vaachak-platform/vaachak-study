package org.vaachak.reader.study

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.DisplayMode
import org.vaachak.study.core.Profile
import org.vaachak.study.core.ProfileRules

@Composable
internal fun GoalEditor(active: Profile, busy: Boolean, onSave: (String, String) -> Unit) {
    key(active.id) {
        var goal by remember(active.goal) { mutableStateOf(active.goal) }
        OutlinedTextField(
            value = goal,
            onValueChange = { if (it.length <= ProfileRules.MAX_GOAL) goal = it },
            modifier = Modifier.fillMaxWidth().testTag("goal"),
            label = { Text("Study goal") },
            singleLine = true,
            enabled = !busy,
        )
        Button(onClick = { onSave(active.id, goal) }, enabled = !busy && goal != active.goal) {
            Text("Save goal")
        }
        Text("Saved goal: ${active.goal.ifBlank { "None" }}")
    }
}

@Composable
internal fun ProfileSettings(
    profiles: List<Profile>,
    busy: Boolean,
    model: StudyViewModel,
) {
    var name by remember { mutableStateOf("") }
    Text("Local profiles", Modifier.padding(top = 16.dp))
    Text("Profiles organize study data. They are not a password or access-control boundary.")
    profiles.forEach { profile ->
        OutlinedButton(onClick = { model.selectProfile(profile.id) }, enabled = !busy && !profile.active) {
            Text(if (profile.active) "${profile.name} (active)" else "Switch to ${profile.name}")
        }
    }
    OutlinedTextField(
        value = name,
        onValueChange = { if (it.length <= ProfileRules.MAX_NAME) name = it },
        modifier = Modifier.fillMaxWidth().testTag("profile-name"),
        label = { Text("New profile name") },
        singleLine = true,
        enabled = !busy,
    )
    Button(onClick = { model.createProfile(name); name = "" }, enabled = !busy && name.isNotBlank()) {
        Text("Create profile")
    }
}

@Composable
internal fun DisplaySettings(display: DisplayMode, busy: Boolean, onDisplay: (DisplayMode) -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        DisplayMode.entries.forEach { mode ->
            OutlinedButton(onClick = { onDisplay(mode) }, enabled = !busy && mode != display) {
                val label = if (mode == DisplayMode.E_INK) {
                    "E Ink"
                } else {
                    mode.name.lowercase().replaceFirstChar { it.uppercase() }
                }
                Text(if (mode == display) "$label (selected)" else label)
            }
        }
        Text("E Ink uses monochrome high contrast. Adjustable sharpness is planned for a later release.")
    }
}
