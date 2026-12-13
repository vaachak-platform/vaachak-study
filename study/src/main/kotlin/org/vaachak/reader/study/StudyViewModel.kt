package org.vaachak.reader.study

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.vaachak.study.core.DisplayMode
import org.vaachak.study.core.Profile
import org.vaachak.study.core.ProfileRepository
import org.vaachak.study.core.StudyPreferences
import org.vaachak.study.core.vault.AndroidExamClock
import org.vaachak.study.core.vault.VaultLifecycle
import org.vaachak.study.core.vault.ProtectedNotesFactory
import javax.inject.Inject
import javax.inject.Named

@HiltViewModel
class StudyViewModel @Inject constructor(
    private val repository: ProfileRepository,
    private val preferences: StudyPreferences,
    libraryRepository: org.vaachak.study.core.LibraryRepository,
    notesFactory: ProtectedNotesFactory,
    @ApplicationContext context: Context,
    @Named("learning-import") importDispatcher: CoroutineDispatcher,
) : ViewModel() {
    internal val vaultLifecycle = VaultLifecycle()
    internal val notesUi = NotesUiModel(notesFactory.create(vaultLifecycle))
    internal val learningUi = LearningUiModel(
        notesFactory.createLearning(vaultLifecycle, AndroidExamClock(context)), importDispatcher
    )
    internal val library = LibraryActions(libraryRepository, viewModelScope)
    private val mutableError = MutableStateFlow(false)
    val error = mutableError.asStateFlow()
    private val mutableBusy = MutableStateFlow(false)
    val busy = mutableBusy.asStateFlow()

    val profiles: StateFlow<List<Profile>> = repository.profiles
        .catch { mutableError.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val display = preferences.display
        .catch { mutableError.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DisplayMode.SYSTEM)

    init { perform { repository.initialize() } }

    fun createProfile(name: String) = perform(profileChange = true) { repository.create(name) }
    fun selectProfile(id: String) = perform(profileChange = true) { repository.activate(id) }
    fun saveGoal(id: String, goal: String) = perform { repository.saveGoal(id, goal) }
    fun setDisplay(mode: DisplayMode) = perform { preferences.setDisplay(mode) }
    fun clearError() { mutableError.value = false }

    override fun onCleared() {
        try {
            vaultLifecycle.leaveProtected()
        } finally {
            super.onCleared()
        }
    }

    private fun perform(profileChange: Boolean = false, block: suspend () -> Unit) {
        if (mutableBusy.value) return
        if (profileChange) vaultLifecycle.leaveProtected()
        mutableBusy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Never expose database paths, input content or secret values in diagnostics.
                mutableError.value = true
            } finally {
                mutableBusy.value = false
            }
        }
    }
}
