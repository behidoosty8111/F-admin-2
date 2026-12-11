package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.datastore.StudyPreferences
import com.example.data.local.db.FAdminDatabase
import com.example.data.repository.LearningRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminFoundationTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var database: FAdminDatabase
  private lateinit var prefsStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
  private lateinit var dataStore: AppPreferencesDataStore
  private lateinit var learningRepo: LearningRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val prefsScope = TestScope(UnconfinedTestDispatcher())
    prefsStore = PreferenceDataStoreFactory.create(
      scope = prefsScope,
      produceFile = { File(tempFolder.newFolder(), "test_fadmin.preferences_pb") },
    )
    dataStore = AppPreferencesDataStore(prefsStore)
    learningRepo = LearningRepository(database.curriculumDao(), database.learnerProgressDao())
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun `persists single local learner plans reminders and preferences cleanly`() = runTest {
    learningRepo.addReminder("Morning Review", 8, 45)
    learningRepo.saveTodayTarget(targetMinutes = 45, targetLessons = 3)
    dataStore.setAppLanguage(AppLanguage.PERSIAN)
    dataStore.setHasSeenWelcome(true)
    dataStore.updateStudyPreferences(
      StudyPreferences(
        compactStudyMode = true,
        showLearningTips = false,
        autoStartDailyCheckIn = false,
      )
    )

    val reminders = learningRepo.observeReminders().first()
    val plan = learningRepo.observeTodayPlan().first()
    val config = learningRepo.observeLocalLearnerConfig().first()
    val prefsState = dataStore.appPreferences.first()

    assertEquals(1, reminders.size)
    assertEquals("Morning Review", reminders.first().title)
    assertEquals(45, plan?.targetMinutes)
    assertEquals(3, plan?.targetLessons)
    assertEquals(45, config?.dailyTargetMinutes)
    assertTrue(prefsState.hasSeenWelcome)
    assertEquals(AppLanguage.PERSIAN, prefsState.appLanguage)
    assertTrue(prefsState.studyPreferences.compactStudyMode)
    assertFalse(prefsState.studyPreferences.showLearningTips)
    assertFalse(prefsState.studyPreferences.autoStartDailyCheckIn)
  }

  @Test
  fun `migrates legacy user datastore study preferences and removes active user key`() = runTest {
    prefsStore.edit { prefs ->
      prefs[longPreferencesKey("active_user_id")] = 7L
      prefs[booleanPreferencesKey("user_7_compact_study_mode")] = true
      prefs[booleanPreferencesKey("user_7_show_learning_tips")] = false
    }

    val upgradedState = dataStore.appPreferences.first()
    assertTrue(upgradedState.studyPreferences.compactStudyMode)
    assertFalse(upgradedState.studyPreferences.showLearningTips)

    // Saving flat preferences removes legacy multi-user keys cleanly.
    dataStore.updateStudyPreferences(upgradedState.studyPreferences)
    val rawPrefs = prefsStore.data.first()
    assertFalse(rawPrefs.contains(longPreferencesKey("active_user_id")))
    assertFalse(rawPrefs.contains(booleanPreferencesKey("user_7_compact_study_mode")))
  }

  @Test
  fun `dashboard metrics remain honestly zero when no content is installed`() = runTest {
    val metrics = learningRepo.observeDashboardMetrics().first()

    assertEquals(0, metrics.totalCourses)
    assertEquals(0, metrics.totalLessons)
    assertEquals(0, metrics.completedLessons)
    assertEquals(0, metrics.overallProgressPercent)
    assertEquals(0, metrics.streakDays)
    assertNull(metrics.currentLevelName)
    assertEquals(20, metrics.todayTargetMinutes)
  }

  @Test
  fun `application manifest remains strictly offline with no internet permission`() {
    val pkgInfo = context.packageManager.getPackageInfo(
      context.packageName,
      PackageManager.GET_PERMISSIONS,
    )
    val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
    assertFalse(permissions.contains(Manifest.permission.INTERNET))
    assertTrue(permissions.contains(Manifest.permission.POST_NOTIFICATIONS))
    assertTrue(permissions.contains(Manifest.permission.RECEIVE_BOOT_COMPLETED))
  }
}
