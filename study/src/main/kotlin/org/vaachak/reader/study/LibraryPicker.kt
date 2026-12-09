package org.vaachak.reader.study

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

internal data class LibraryPicker(val importFile: () -> Unit, val restore: (String) -> Unit)

/** Bind both picker modes to the initiating profile across Activity recreation. */
@Composable
internal fun rememberLibraryPicker(profile: String, actions: LibraryActions): LibraryPicker {
    var pendingProfile by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDocument by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val target = pendingProfile
        val document = pendingDocument
        pendingProfile = null
        pendingDocument = null
        if (uri != null && target == profile) {
            if (document == null) actions.importDocument(profile, uri)
            else actions.management.restore(profile, document, uri)
        }
    }
    val pick: (String?) -> Unit = { document ->
        pendingProfile = profile
        pendingDocument = document
        launcher.launch(arrayOf("application/pdf", "application/epub+zip"))
    }
    return LibraryPicker({ pick(null) }, { pick(it) })
}
