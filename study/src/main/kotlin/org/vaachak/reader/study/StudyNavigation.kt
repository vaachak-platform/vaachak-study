package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun StudyHeader(profile: String?, onSettings: () -> Unit, onProfile: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Vaachak Study", style = MaterialTheme.typography.titleMedium)
                    Text("Offline · Active profile: ${profile ?: "Preparing…"}",
                        style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onProfile, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("nav-profile")) {
                    Icon(painterResource(R.drawable.study_profile), contentDescription = "Switch profile")
                }
                IconButton(onClick = onSettings, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("nav-settings")) {
                    Icon(painterResource(R.drawable.study_settings), contentDescription = "Settings")
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
internal fun StudyRail(current: Destination, onSelect: (Destination) -> Unit) {
    Row(Modifier.fillMaxHeight()) {
        Column(Modifier.width(112.dp).testTag("nav-rail").selectableGroup()
            .verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            primaryDestinations.forEach { item ->
                StudyNavItem(item, item == current, Modifier.fillMaxWidth()) { onSelect(item) }
            }
        }
        VerticalDivider()
    }
}

@Composable
internal fun StudyBottomBar(current: Destination, onSelect: (Destination) -> Unit) {
    val largeText = LocalDensity.current.fontScale >= StudyLayout.LARGE_FONT
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider()
            val scroll = if (largeText) Modifier.horizontalScroll(rememberScrollState()) else Modifier
            Row(Modifier.fillMaxWidth().then(scroll).testTag("nav-bottom").selectableGroup()) {
                primaryDestinations.forEach { item ->
                    val width = if (largeText) Modifier.width(112.dp) else Modifier.weight(1f)
                    StudyNavItem(item, item == current, width) { onSelect(item) }
                }
            }
        }
    }
}

@Composable
private fun StudyNavItem(item: Destination, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.sizeIn(minHeight = 56.dp).testTag("nav-${item.name.lowercase()}")
        .selectable(selected = active, role = Role.Tab, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(painterResource(item.icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(item.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Surface(color = if (active) colors.primary else colors.surface) {
            Box(Modifier.width(24.dp).height(2.dp))
        }
    }
}
