package org.vaachak.study.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreferencesTest {
    @Test fun storesDisplayMode() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = StudyPreferences(context)
        try {
            DisplayMode.entries.forEach { mode ->
                preferences.setDisplay(mode)
                assertEquals(mode, preferences.display.first())
            }
        } finally { preferences.setDisplay(DisplayMode.SYSTEM) }
    }
}
