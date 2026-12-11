package org.vaachak.reader.study

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import dagger.hilt.android.AndroidEntryPoint
import org.vaachak.study.core.vault.VaultActivityLifecycle

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var vaultActivity: VaultActivityLifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = ViewModelProvider(this)[StudyViewModel::class.java]
        vaultActivity = VaultActivityLifecycle(this, model.vaultLifecycle) {
            if (model.busy.value) null else model.profiles.value.singleOrNull { it.active }?.id
        }
        setContent { StudyApp(model, window) }
    }

    override fun onResume() {
        super.onResume()
        vaultActivity.resume(hasWindowFocus())
    }

    override fun onPause() {
        try {
            vaultActivity.pause()
        } finally {
            super.onPause()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (::vaultActivity.isInitialized) vaultActivity.focusChanged(hasFocus)
    }
}
