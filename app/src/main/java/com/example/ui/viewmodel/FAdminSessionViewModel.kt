package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.localization.AppLanguage
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.datastore.AppPreferencesState
import com.example.data.local.datastore.StudyPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SessionUiState(
  val isLoading: Boolean = true,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val hasSeenWelcome: Boolean = false,
  val studyPreferences: StudyPreferences = StudyPreferences(),
)

class FAdminSessionViewModel(
  private val preferencesDataStore: AppPreferencesDataStore,
) : ViewModel() {

  val uiState: StateFlow<SessionUiState> = preferencesDataStore.appPreferences
    .map { prefs: AppPreferencesState ->
      SessionUiState(
        isLoading = false,
        language = prefs.appLanguage,
        hasSeenWelcome = prefs.hasSeenWelcome,
        studyPreferences = prefs.studyPreferences,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = SessionUiState(),
    )

  fun switchLanguage(language: AppLanguage) {
    viewModelScope.launch {
      preferencesDataStore.setAppLanguage(language)
    }
  }

  fun markWelcomeSeen() {
    viewModelScope.launch {
      preferencesDataStore.setHasSeenWelcome(true)
    }
  }

  fun updateStudyPreferences(settings: StudyPreferences) {
    viewModelScope.launch {
      preferencesDataStore.updateStudyPreferences(settings)
    }
  }

  class Factory(
    private val preferencesDataStore: AppPreferencesDataStore,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return FAdminSessionViewModel(preferencesDataStore) as T
    }
  }
}
