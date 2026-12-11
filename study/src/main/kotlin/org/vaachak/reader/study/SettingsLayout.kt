package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun SettingsScreen(
    wide: Boolean,
    category: SettingsCategory?,
    model: StudyViewModel,
    onCategory: (SettingsCategory?) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle(Destination.SETTINGS)
        if (wide) {
            Row(Modifier.weight(1f).testTag("settings-two-pane")) {
                CategoryList(category ?: SettingsCategory.GENERAL, Modifier.width(232.dp), onCategory)
                VerticalDivider(Modifier.padding(horizontal = 8.dp))
                Column(Modifier.weight(1f)) {
                    CategoryDetail(category ?: SettingsCategory.GENERAL, model)
                }
            }
        } else if (category == null) {
            CategoryList(null, Modifier.weight(1f), onCategory)
        } else {
            TextButton(onClick = { onCategory(null) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings-back")) {
                Text("All settings")
            }
            CategoryDetail(category, model)
        }
    }
}

@Composable
private fun CategoryList(
    selectedCategory: SettingsCategory?,
    modifier: Modifier,
    onCategory: (SettingsCategory) -> Unit,
) {
    Column(modifier.testTag("settings-categories").verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsCategory.entries.forEach { category ->
            OutlinedButton(onClick = { onCategory(category) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("settings-${category.name.lowercase()}")
                .semantics { selected = category == selectedCategory }) {
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(category.label, style = MaterialTheme.typography.labelLarge)
                    Text(category.summary, style = MaterialTheme.typography.bodySmall)
                }
                Text(if (selectedCategory == category) "•" else "›")
            }
        }
    }
}

@Composable
private fun CategoryDetail(category: SettingsCategory, model: StudyViewModel) {
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val display by model.display.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    key(category) {
        Column(Modifier.fillMaxSize().testTag("settings-detail").verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(category.label, style = MaterialTheme.typography.titleLarge)
            Text(category.summary, style = MaterialTheme.typography.bodySmall)
            when (category) {
                SettingsCategory.GENERAL -> {
                    ProfileSettings(profiles, busy, model)
                    Text("Offline mode: enforced. This build has no internet permission.")
                }
                SettingsCategory.APPEARANCE -> DisplaySettings(display, busy, model::setDisplay)
                SettingsCategory.PRIVACY -> {
                    Text("Vaachak Study · Local study space")
                    Text("Private notes are encrypted on this device. Key loss can prevent recovery.")
                    Text("Explicit text exports are readable outside Study.")
                    Text("Study data stays local. Profiles organize data; they do not provide PIN protection.")
                }
                else -> SettingsGuidance(category)
            }
        }
    }
}
