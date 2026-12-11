package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminCurriculumUiTest {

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
      produceFile = { File(tempFolder.newFolder(), "curriculum_ui_test.preferences_pb") },
    )
    val prefs = AppPreferencesDataStore(prefsStore)
    val learningRepo = LearningRepository(database.curriculumDao(), database.learnerProgressDao())
    val curriculumRepo = OfflineCurriculumRepository(database.curriculumDao(), database.learnerProgressDao())
    val contentRepo = ContentPackageRepository(database.contentManagementDao())

    runBlocking {
      prefs.setAppLanguage(AppLanguage.ENGLISH)
      prefs.setHasSeenWelcome(true)

      database.contentManagementDao().upsertContentPackage(
        ContentPackageEntity(
          packageId = "pkg_ui",
          packageKey = "test.ui.hierarchy",
          title = "UI Test Package",
          description = "Hierarchy test",
          schemaVersion = 1,
          installedVersionCode = 1,
          installedVersionName = "1.0",
          checksumSha256 = "sum",
          isActive = true,
          installedAt = 100L,
          updatedAt = 100L,
        )
      )
      database.curriculumDao().upsertCourses(
        listOf(
          CourseEntity(
            courseId = "c_1",
            packageId = "pkg_ui",
            title = "Account Governance",
            subtitle = "Structured test course",
            sortOrder = 1,
            isPublished = true,
          )
        )
      )
      database.curriculumDao().upsertLevels(
        listOf(
          CourseLevelEntity(
            levelId = "l_1",
            courseId = "c_1",
            levelNumber = 1,
            title = "Level 1 Basics",
            description = "Core setup",
            sortOrder = 1,
          )
        )
      )
      database.curriculumDao().upsertModules(
        listOf(
          ModuleEntity(
            moduleId = "m_1",
            levelId = "l_1",
            title = "Module 1 Security",
            summary = "Two-factor and access",
            sortOrder = 1,
          )
        )
      )
      database.curriculumDao().upsertChapters(
        listOf(
          ChapterEntity(
            chapterId = "ch_1",
            moduleId = "m_1",
            title = "Chapter 1 Role Check",
            summary = "Verify admin permissions",
            sortOrder = 1,
          )
        )
      )
      database.curriculumDao().upsertLessons(
        listOf(
          LessonEntity(
            lessonId = "ls_1",
            chapterId = "ch_1",
            title = "Lesson 1 Audit Access",
            summary = "Inspect active logins",
            estimatedMinutes = 10,
            difficulty = "beginner",
            sortOrder = 1,
          ),
          LessonEntity(
            lessonId = "ls_2",
            chapterId = "ch_1",
            title = "Lesson 2 Recovery Codes",
            summary = "Store backup codes safely",
            estimatedMinutes = 12,
            difficulty = "intermediate",
            sortOrder = 2,
          ),
        )
      )
      database.curriculumDao().upsertLearningObjectives(
        listOf(
          LearningObjectiveEntity(
            objectiveId = "obj_ui_1",
            lessonId = "ls_1",
            statement = "Identify active Instagram login sessions natively.",
            sortOrder = 1,
          )
        )
      )
    }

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
  fun `learning path expands full hierarchy and preserves back navigation position`() {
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
      !sessionViewModel.uiState.value.isLoading &&
        !workspaceViewModel.uiState.value.isCurriculumLoading &&
        workspaceViewModel.uiState.value.curriculumCourses.isNotEmpty()
    }
    composeRule.waitForIdle()

    // Starts directly on Dashboard because hasSeenWelcome == true
    composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()

    // Navigate to Learning Path tab
    composeRule.onNodeWithTag("nav_learning_path").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("learning_path_screen").assertIsDisplayed()
    composeRule.onNodeWithText("Account Governance").assertIsDisplayed()

    // Expand Level -> Module -> Chapter -> verify Lesson rows & status badges
    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_expand_level_l_1"))
    composeRule.onNodeWithTag("path_expand_level_l_1").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_expand_module_m_1"))
    composeRule.onNodeWithTag("path_expand_module_m_1").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_expand_chapter_ch_1"))
    composeRule.onNodeWithTag("path_expand_chapter_ch_1").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_lesson_row_ls_1"))
    composeRule.onNodeWithTag("path_lesson_row_ls_1").assertIsDisplayed()
    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_lesson_row_ls_2"))
    composeRule.onNodeWithTag("path_lesson_row_ls_2").assertExists()
    assert(composeRule.onAllNodesWithText(EnglishFAdminStrings.lessonStatusAvailable).fetchSemanticsNodes().isNotEmpty())
    composeRule.onNodeWithText(EnglishFAdminStrings.lessonStatusLocked).assertExists()

    // Drill into Course -> Level -> Module -> Chapter -> Lesson Overview and pop back preserving hierarchy
    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_open_course_c_1"))
    composeRule.onNodeWithTag("path_open_course_c_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("course_details_screen").assertIsDisplayed()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("course_details_header")).fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("course_details_screen")
      .performScrollToNode(hasTestTag("course_detail_level_l_1"))
    composeRule.onNodeWithTag("course_detail_level_l_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("level_details_screen").assertIsDisplayed()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("level_details_header")).fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("level_details_screen")
      .performScrollToNode(hasTestTag("level_detail_module_m_1"))
    composeRule.onNodeWithTag("level_detail_module_m_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("module_details_screen").assertIsDisplayed()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("module_details_header")).fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("module_details_screen")
      .performScrollToNode(hasTestTag("module_detail_chapter_ch_1"))
    composeRule.onNodeWithTag("module_detail_chapter_ch_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chapter_details_screen").assertIsDisplayed()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("chapter_details_header")).fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("chapter_details_screen")
      .performScrollToNode(hasTestTag("chapter_detail_lesson_ls_1"))
    composeRule.onNodeWithTag("chapter_detail_lesson_ls_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lesson_overview_screen").assertIsDisplayed()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("lesson_overview_header")).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_overview_screen")
      .performScrollToNode(hasTestTag("objectives_list_card"))
    composeRule.onNodeWithText("Identify active Instagram login sessions natively.").assertExists()

    // Back navigation preserves hierarchy step-by-step
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("chapter_details_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("module_details_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("level_details_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("course_details_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("learning_path_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_lesson_row_ls_1"))
    composeRule.onNodeWithTag("path_lesson_row_ls_1").assertIsDisplayed()
  }
}
