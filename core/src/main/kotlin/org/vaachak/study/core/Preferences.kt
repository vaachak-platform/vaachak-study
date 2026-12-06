package org.vaachak.study.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.studySettings by preferencesDataStore("study_settings")

enum class DisplayMode { SYSTEM, LIGHT, DARK, E_INK }

fun parseDisplayMode(value: String?): DisplayMode =
    DisplayMode.entries.firstOrNull { it.name == value } ?: DisplayMode.SYSTEM

class StudyPreferences(context: Context) {
    private val store = context.applicationContext.studySettings
    private val displayKey = stringPreferencesKey("display_mode")
    val display = store.data.map { parseDisplayMode(it[displayKey]) }

    suspend fun setDisplay(mode: DisplayMode) {
        store.edit { it[displayKey] = mode.name }
    }
}

// S01 intentionally denies every external request, even if a future caller tries to opt in.
object NetworkPolicy {
    fun requireAvailable(): Nothing = error("Network features are not available in S01")
}
