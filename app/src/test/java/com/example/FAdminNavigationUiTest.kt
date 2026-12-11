package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.core.localization.PersianFAdminStrings
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.db.FAdminDatabase
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminNavigationUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var database: FAdminDatabase
  private lateinit var dsScope: CoroutineScope
  private lateinit var viewModelStore: ViewModelStore
  private lateinit var sessionViewModel: FAdminSessionViewModel
  private lateinit var workspaceViewModel: LearningWorkspaceViewModel

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val prefsStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.newFolder(), "ui_test.preferences_pb") },
    )
    val prefs = AppPreferencesDataStore(prefsStore)
    val learningRepo = LearningRepository(database.curriculumDao(), database.learnerProgressDao())
    val curriculumRepo = OfflineCurriculumRepository(database.curriculumDao(), database.learnerProgressDao())
    val contentRepo = ContentPackageRepository(database.contentManagementDao())

    sessionViewModel = ViewModelProvider(
      viewModelStore,
      FAdminSessionViewModel.Factory(prefs),
    )[FAdminSessionViewModel::class.java]
    workspaceViewModel = ViewModelProvider(
      viewModelStore,
      LearningWorkspaceViewModel.Factory(learningRepo, contentRepo, curriculumRepo),
    )[LearningWorkspaceViewModel::class.java]
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
    ShadowLooper.idleMainLooper()
    dsScope.cancel()
    database.close()
  }

  @Test
  fun `welcome enters dashboard directly without profile flow and navigates workspace tabs`() {
    composeRule.setContent {
      val sessionState by sessionViewModel.uiState.collectAsStateWithLifecycle()
      FAdminTheme(language = sessionState.language) {
        FAdminAppRoot(
          sessionViewModel = sessionViewModel,
          workspaceViewModel = workspaceViewModel,
        )
      }
    }

    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      !sessionViewModel.uiState.value.isLoading
    }
    composeRule.waitForIdle()

    // 1. Welcome screen visible; toggle English -> Persian -> English cleanly
    composeRule.onNodeWithTag("welcome_language_toggle").assertIsDisplayed()
    composeRule.onNodeWithTag("welcome_language_toggle").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      sessionViewModel.uiState.value.language == AppLanguage.PERSIAN
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText(PersianFAdminStrings.welcomeHeroTitle).assertIsDisplayed()

    composeRule.onNodeWithTag("welcome_language_toggle").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      sessionViewModel.uiState.value.language == AppLanguage.ENGLISH
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText(EnglishFAdminStrings.welcomeHeroTitle).assertIsDisplayed()

    // 2. Enter Dashboard directly from Welcome (no profile creation/selection step)
    composeRule.onNodeWithTag("welcome_enter_dashboard_btn").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("welcome_enter_dashboard_btn").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      sessionViewModel.uiState.value.hasSeenWelcome
    }
    composeRule.waitForIdle()

    // 3. Lands directly on Dashboard with clean Academy Workspace header and zero switch button
    composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishFAdminStrings.dashboardHeaderTitle).assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("dashboard_switch_profile_btn").fetchSemanticsNodes().isEmpty())

    // 4. Navigate across bottom tabs -> Settings (no profile/switch rows) -> Content Management -> JSON Import
    composeRule.onNodeWithTag("nav_learning_path").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("learning_path_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_courses").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("courses_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_progress").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("learning_progress_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("settings_profile_row").fetchSemanticsNodes().isEmpty())
    assertTrue(composeRule.onAllNodesWithTag("settings_switch_user_row").fetchSemanticsNodes().isEmpty())

    // Study preference switch persists without profile context
    composeRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("pref_compact_study_switch"))
    composeRule.onNodeWithTag("pref_compact_study_switch").performClick()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      sessionViewModel.uiState.value.studyPreferences.compactStudyMode
    }

    composeRule.onNodeWithTag("settings_screen")
      .performScrollToNode(hasTestTag("settings_content_row"))
    composeRule.onNodeWithTag("settings_content_row").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("content_open_json_import_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("json_import_screen").assertIsDisplayed()
  }
}
