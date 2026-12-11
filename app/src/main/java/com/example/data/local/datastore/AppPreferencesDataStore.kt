package com.example.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.localization.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.fAdminDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "f_admin_preferences"
)

data class StudyPreferences(
  val compactStudyMode: Boolean = false,
  val showLearningTips: Boolean = true,
  val autoStartDailyCheckIn: Boolean = true,
  val reminderLeadMinutes: Int = 10,
)

data class AppPreferencesState(
  val hasSeenWelcome: Boolean = false,
  val appLanguage: AppLanguage = AppLanguage.ENGLISH,
  val studyPreferences: StudyPreferences = StudyPreferences(),
)

class AppPreferencesDataStore(private val dataStore: DataStore<Preferences>) {

  constructor(context: Context) : this(context.applicationContext.fAdminDataStore)

  private object Keys {
    val HAS_SEEN_WELCOME = booleanPreferencesKey("has_seen_welcome")
    val APP_LANGUAGE = stringPreferencesKey("app_language")
    val COMPACT_STUDY_MODE = booleanPreferencesKey("compact_study_mode")
    val SHOW_LEARNING_TIPS = booleanPreferencesKey("show_learning_tips")
    val AUTO_START_CHECK_IN = booleanPreferencesKey("auto_start_check_in")
    val REMINDER_LEAD_MINUTES = intPreferencesKey("reminder_lead_minutes")

    // Legacy Phase 01 multi-profile keys read strictly for one-way fallback/cleanup during upgrade.
    val LEGACY_ACTIVE_USER_ID = longPreferencesKey("active_user_id")
    fun legacyCompactStudyMode(userId: Long) = booleanPreferencesKey("user_${userId}_compact_study_mode")
    fun legacyShowLearningTips(userId: Long) = booleanPreferencesKey("user_${userId}_show_learning_tips")
    fun legacyAutoStartCheckIn(userId: Long) = booleanPreferencesKey("user_${userId}_auto_start_check_in")
    fun legacyReminderLeadMinutes(userId: Long) = intPreferencesKey("user_${userId}_reminder_lead_minutes")
  }

  val appPreferences: Flow<AppPreferencesState> = dataStore.data
    .catch { exception ->
      if (exception is IOException) emit(emptyPreferences()) else throw exception
    }
    .map { prefs ->
      val legacyUserId = prefs[Keys.LEGACY_ACTIVE_USER_ID]
      val compact = prefs[Keys.COMPACT_STUDY_MODE]
        ?: legacyUserId?.let { prefs[Keys.legacyCompactStudyMode(it)] }
        ?: false
      val tips = prefs[Keys.SHOW_LEARNING_TIPS]
        ?: legacyUserId?.let { prefs[Keys.legacyShowLearningTips(it)] }
        ?: true
      val checkIn = prefs[Keys.AUTO_START_CHECK_IN]
        ?: legacyUserId?.let { prefs[Keys.legacyAutoStartCheckIn(it)] }
        ?: true
      val leadMinutes = prefs[Keys.REMINDER_LEAD_MINUTES]
        ?: legacyUserId?.let { prefs[Keys.legacyReminderLeadMinutes(it)] }
        ?: 10

      AppPreferencesState(
        hasSeenWelcome = prefs[Keys.HAS_SEEN_WELCOME] ?: false,
        appLanguage = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]),
        studyPreferences = StudyPreferences(
          compactStudyMode = compact,
          showLearningTips = tips,
          autoStartDailyCheckIn = checkIn,
          reminderLeadMinutes = leadMinutes,
        ),
      )
    }

  suspend fun setHasSeenWelcome(seen: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.HAS_SEEN_WELCOME] = seen
      prefs.remove(Keys.LEGACY_ACTIVE_USER_ID)
    }
  }

  suspend fun setAppLanguage(language: AppLanguage) {
    dataStore.edit { prefs ->
      prefs[Keys.APP_LANGUAGE] = language.code
      prefs.remove(Keys.LEGACY_ACTIVE_USER_ID)
    }
  }

  suspend fun updateStudyPreferences(settings: StudyPreferences) {
    dataStore.edit { prefs ->
      prefs[Keys.COMPACT_STUDY_MODE] = settings.compactStudyMode
      prefs[Keys.SHOW_LEARNING_TIPS] = settings.showLearningTips
      prefs[Keys.AUTO_START_CHECK_IN] = settings.autoStartDailyCheckIn
      prefs[Keys.REMINDER_LEAD_MINUTES] = settings.reminderLeadMinutes
      prefs[Keys.LEGACY_ACTIVE_USER_ID]?.let { legacyId ->
        prefs -= Keys.legacyCompactStudyMode(legacyId)
        prefs -= Keys.legacyShowLearningTips(legacyId)
        prefs -= Keys.legacyAutoStartCheckIn(legacyId)
        prefs -= Keys.legacyReminderLeadMinutes(legacyId)
      }
      prefs -= Keys.LEGACY_ACTIVE_USER_ID
    }
  }
}
