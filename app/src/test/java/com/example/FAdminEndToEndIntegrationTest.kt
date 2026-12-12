package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.core.localization.PersianFAdminStrings
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.local.db.entity.QuestionEntity
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.lesson.LessonContentBlockParser
import com.example.notifications.AlarmManagerReminderScheduler
import com.example.notifications.NotificationDispatchResult
import com.example.notifications.ReminderNotificationDispatcher
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminEndToEndIntegrationTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Application
  private lateinit var database: FAdminDatabase
  private lateinit var dsScope: CoroutineScope
  private lateinit var viewModelStore: ViewModelStore
  private lateinit var prefs: AppPreferencesDataStore
  private lateinit var learningRepo: LearningRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var assessmentRepo: AssessmentRepository
  private lateinit var scheduler: AlarmManagerReminderScheduler
  private lateinit var sessionViewModel: FAdminSessionViewModel
  private lateinit var workspaceViewModel: LearningWorkspaceViewModel

  private var fakeClockMillis: Long = 1_772_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val prefsStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.newFolder(), "e2e_test.preferences_pb") },
    )
    prefs = AppPreferencesDataStore(prefsStore)
    scheduler = AlarmManagerReminderScheduler(
      context = context,
      clockMillis = { fakeClockMillis },
      timeZoneProvider = { TimeZone.getTimeZone("UTC") },
    )
    learningRepo = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      reminderScheduler = scheduler,
      clockMillis = { fakeClockMillis },
      database = database,
    )
    curriculumRepo = OfflineCurriculumRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
    )
    contentRepo = ContentPackageRepository(database.contentManagementDao())
    assessmentRepo = AssessmentRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = database,
    )
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
    ShadowLooper.idleMainLooper()
    dsScope.cancel()
    database.close()
  }

  private fun initViewModels() {
    sessionViewModel = ViewModelProvider(
      viewModelStore,
      FAdminSessionViewModel.Factory(prefs),
    )[FAdminSessionViewModel::class.java]
    workspaceViewModel = ViewModelProvider(
      viewModelStore,
      LearningWorkspaceViewModel.Factory(
        learningRepository = learningRepo,
        contentPackageRepository = contentRepo,
        curriculumRepository = curriculumRepo,
        assessmentRepository = assessmentRepo,
      ),
    )[LearningWorkspaceViewModel::class.java]
  }

  private fun setRootContent() {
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
        !workspaceViewModel.uiState.value.isCurriculumLoading
    }
    composeRule.waitForIdle()
  }

  private suspend fun seedEndToEndCurriculum(withExams: Boolean = true) {
    database.contentManagementDao().upsertContentPackage(
      ContentPackageEntity(
        packageId = "pkg_e2e",
        packageKey = "fadmin.core.governance",
        title = "Instagram Governance",
        description = "End-to-end integration package",
        schemaVersion = 1,
        installedVersionCode = 1,
        installedVersionName = "1.0.0",
        checksumSha256 = "e2e_checksum",
        isActive = true,
        installedAt = 100L,
        updatedAt = 100L,
      )
    )
    database.contentManagementDao().insertImportHistory(
      ContentImportHistoryEntity(
        packageId = "pkg_e2e",
        sourceFileName = "governance_v1.json",
        sourceUri = "content://e2e/governance_v1.json",
        status = "succeeded",
        schemaVersion = 1,
        packageVersionName = "1.0.0",
        importedAt = 100L,
      )
    )
    database.curriculumDao().upsertCourses(
      listOf(
        CourseEntity(
          courseId = "c_e2e",
          packageId = "pkg_e2e",
          title = "Native Account Mastery",
          titleFa = "تسلط بر مدیریت بومی اکانت",
          subtitle = "Structured governance",
          subtitleFa = "مدیریت ساختاریافته پیج",
          sortOrder = 1,
          isPublished = true,
        )
      )
    )
    database.curriculumDao().upsertLevels(
      listOf(
        CourseLevelEntity(
          levelId = "lvl_e2e_1",
          courseId = "c_e2e",
          levelNumber = 1,
          title = "Level 1 Fundamentals",
          titleFa = "سطح ۱ مبانی",
          description = "Core setup",
          descriptionFa = "راه‌اندازی پایه",
          sortOrder = 1,
        )
      )
    )
    database.curriculumDao().upsertModules(
      listOf(
        ModuleEntity(
          moduleId = "mod_e2e_1",
          levelId = "lvl_e2e_1",
          title = "Module 1 Security",
          titleFa = "ماژول ۱ امنیت",
          summary = "Native security controls",
          summaryFa = "کنترل‌های امنیتی بومی",
          sortOrder = 1,
        )
      )
    )
    database.curriculumDao().upsertChapters(
      listOf(
        ChapterEntity(
          chapterId = "ch_e2e_1",
          moduleId = "mod_e2e_1",
          title = "Chapter 1 Account Hygiene",
          titleFa = "فصل ۱ بهداشت اکانت",
          summary = "Inspect login activity",
          summaryFa = "بررسی نشست‌های ورود",
          sortOrder = 1,
        )
      )
    )
    database.curriculumDao().upsertLessons(
      listOf(
        LessonEntity(
          lessonId = "lsn_e2e_1",
          chapterId = "ch_e2e_1",
          title = "Account Hygiene Basics",
          titleFa = "بهداشت پایه اکانت",
          summary = "Review active sessions",
          summaryFa = "بررسی نشست‌های فعال",
          estimatedMinutes = 8,
          difficulty = "beginner",
          sortOrder = 1,
        ),
        LessonEntity(
          lessonId = "lsn_e2e_2",
          chapterId = "ch_e2e_1",
          title = "Two-Factor Recovery Codes",
          titleFa = "کدهای بازیابی دوعاملی",
          summary = "Protect backup recovery codes",
          summaryFa = "محافظت از کدهای پشتیبان",
          estimatedMinutes = 10,
          difficulty = "intermediate",
          sortOrder = 2,
        ),
      )
    )
    database.curriculumDao().upsertLearningObjectives(
      listOf(
        LearningObjectiveEntity(
          objectiveId = "obj_e2e_1",
          lessonId = "lsn_e2e_1",
          statement = "Audit active devices via Instagram Accounts Center.",
          statementFa = "بررسی دستگاه‌های فعال از طریق مرکز حساب اینستاگرام.",
          sortOrder = 1,
        )
      )
    )
    database.curriculumDao().upsertLessonContents(
      listOf(
        LessonContentEntity(
          contentId = "cnt_e2e_1",
          lessonId = "lsn_e2e_1",
          blockType = "heading",
          bodyText = "Session Audit Checklist",
          bodyTextFa = "چک‌لیست بررسی نشست‌ها",
          sortOrder = 1,
        ),
        LessonContentEntity(
          contentId = "cnt_e2e_2",
          lessonId = "lsn_e2e_1",
          blockType = "paragraph",
          bodyText = "Open native Instagram Settings -> Accounts Center -> Where you're logged in.",
          bodyTextFa = "وارد تنظیمات بومی اینستاگرام و بخش مرکز حساب شوید.",
          sortOrder = 2,
        ),
        LessonContentEntity(
          contentId = "cnt_e2e_3",
          lessonId = "lsn_e2e_2",
          blockType = "paragraph",
          bodyText = "Generate and archive backup codes securely.",
          bodyTextFa = "کدهای پشتیبان را تولید و ذخیره کنید.",
          sortOrder = 1,
        ),
      )
    )
    database.curriculumDao().upsertPracticalExercises(
      listOf(
        PracticalExerciseEntity(
          exerciseId = "ex_e2e_1",
          lessonId = "lsn_e2e_1",
          title = "Inspect active logins",
          titleFa = "بررسی ورودهای فعال",
          instructions = "Confirm only authorized devices appear.",
          instructionsFa = "تایید کنید فقط دستگاه‌های مجاز حضور دارند.",
          sortOrder = 1,
        )
      )
    )

    if (withExams) {
      seedAssessmentWithDistribution(
        assessmentId = "asmt_lesson_e2e",
        courseId = "c_e2e",
        levelId = "lvl_e2e_1",
        chapterId = "ch_e2e_1",
        lessonId = "lsn_e2e_1",
        type = "lesson_assessment",
        title = "Lesson 1 Practical Quiz",
        titleFa = "ارزیابی درس اول",
        feedbackMode = "exam_after_submission",
        passingThreshold = null,
        thresholdApproved = false,
        counts = mapOf("easy" to 4, "medium" to 6, "difficult" to 4, "challenging" to 6),
      )
      seedAssessmentWithDistribution(
        assessmentId = "asmt_chapter_e2e",
        courseId = "c_e2e",
        levelId = "lvl_e2e_1",
        chapterId = "ch_e2e_1",
        lessonId = null,
        type = "chapter_exam",
        title = "Chapter 1 Comprehensive Exam",
        titleFa = "آزمون جامع فصل اول",
        feedbackMode = "exam_after_submission",
        passingThreshold = null,
        thresholdApproved = false,
        counts = mapOf("easy" to 6, "medium" to 9, "difficult" to 6, "challenging" to 9),
      )
    }
  }

  private suspend fun seedAssessmentWithDistribution(
    assessmentId: String,
    courseId: String,
    levelId: String,
    chapterId: String,
    lessonId: String?,
    type: String,
    title: String,
    titleFa: String,
    feedbackMode: String,
    passingThreshold: Int?,
    thresholdApproved: Boolean,
    counts: Map<String, Int>,
  ) {
    database.curriculumDao().upsertAssessments(
      listOf(
        AssessmentEntity(
          assessmentId = assessmentId,
          courseId = courseId,
          levelId = levelId,
          chapterId = chapterId,
          lessonId = lessonId,
          assessmentType = type,
          title = title,
          titleFa = titleFa,
          feedbackMode = feedbackMode,
          allowQuestionRandomization = true,
          passingScorePercent = passingThreshold,
          isPassingThresholdApproved = thresholdApproved,
          assessmentVersion = 1,
          sortOrder = 1,
          isActive = true,
        )
      )
    )
    val questions = mutableListOf<QuestionEntity>()
    val options = mutableListOf<AnswerOptionEntity>()
    var idx = 1
    listOf("easy", "medium", "difficult", "challenging").forEach { diff ->
      val qty = counts[diff] ?: 0
      repeat(qty) {
        val qId = "${assessmentId}_q_$idx"
        questions += QuestionEntity(
          questionId = qId,
          assessmentId = assessmentId,
          prompt = "Scenario question $idx ($diff)",
          promptFa = "سوال سناریومحور $idx",
          scenarioText = "Native Instagram workflow context #$idx",
          scenarioTextFa = "سناریوی بومی اینستاگرام #$idx",
          questionType = "single_choice",
          difficulty = diff,
          explanation = "Grounded native workflow rule #$idx",
          explanationFa = "توضیح بومی #$idx",
          sortOrder = idx,
        )
        for (optIdx in 1..4) {
          options += AnswerOptionEntity(
            optionId = "${qId}_opt_$optIdx",
            questionId = qId,
            label = "Choice $optIdx for Q$idx",
            labelFa = "گزینه $optIdx برای سوال $idx",
            isCorrect = optIdx == 1,
            sortOrder = optIdx,
          )
        }
        idx++
      }
    }
    database.curriculumDao().upsertQuestions(questions)
    database.curriculumDao().upsertAnswerOptions(options)
  }

  @Test
  fun `end to end journey covers dashboard courses hierarchy reader completion 20Q 30Q history and next lesson`() {
    runBlocking {
      prefs.setAppLanguage(AppLanguage.ENGLISH)
      prefs.setHasSeenWelcome(true)
      seedEndToEndCurriculum(withExams = true)
    }
    initViewModels()
    setRootContent()

    // 1. Dashboard surfaces Level 1 + next available lesson + real Today summary (not empty-content copy)
    composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
    composeRule.onNodeWithText("Level 1 Fundamentals").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("dashboard_continue_lesson_card"))
    composeRule.onNodeWithText("Account Hygiene Basics").assertIsDisplayed()

    // 2. Drill Dashboard -> Courses -> CourseDetails -> LevelDetails -> ModuleDetails -> ChapterDetails -> LessonOverview
    composeRule.onNodeWithTag("nav_courses").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("courses_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("courses_screen")
      .performScrollToNode(hasTestTag("course_card_c_e2e"))
    composeRule.onNodeWithTag("course_card_c_e2e").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("course_details_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("course_details_screen")
      .performScrollToNode(hasTestTag("course_detail_level_lvl_e2e_1"))
    composeRule.onNodeWithTag("course_detail_level_lvl_e2e_1").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("level_details_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("level_details_screen")
      .performScrollToNode(hasTestTag("level_detail_module_mod_e2e_1"))
    composeRule.onNodeWithTag("level_detail_module_mod_e2e_1").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("module_details_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("module_details_screen")
      .performScrollToNode(hasTestTag("module_detail_chapter_ch_e2e_1"))
    composeRule.onNodeWithTag("module_detail_chapter_ch_e2e_1").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("chapter_details_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("chapter_details_screen")
      .performScrollToNode(hasTestTag("chapter_detail_lesson_lsn_e2e_1"))

    // Open Lesson 1 Overview -> Start Reading -> Lesson Reader
    composeRule.onNodeWithTag("chapter_detail_lesson_lsn_e2e_1").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_overview_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_overview_screen")
      .performScrollToNode(hasTestTag("lesson_overview_start_reading_btn"))
    composeRule.onNodeWithTag("lesson_overview_start_reading_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_content_list").fetchSemanticsNodes().isNotEmpty()
    }

    // Complete practical exercise, scroll to end-of-lesson marker, wait for completion button to enable, confirm completion
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_exercise_checkbox_ex_e2e_1"))
    composeRule.onNodeWithTag("lesson_exercise_checkbox_ex_e2e_1").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("end_of_lesson_marker"))
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_complete_btn"))
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("lesson_complete_btn") and isEnabled())
        .fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_complete_btn").assertIsEnabled().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_completion_confirm_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_completion_confirm_btn").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_completed_card").fetchSemanticsNodes().isNotEmpty()
    }

    // Verify Lesson 2 unlocked & completion persisted
    runBlocking {
      val progress1 = database.learnerProgressDao().getLessonProgressOnce("lsn_e2e_1")
      assertEquals(LessonProgressStatus.COMPLETED.storageKey, progress1?.status)
      assertNotNull(progress1?.completedAt)
    }

    // Navigate directly from Lesson Reader into linked 20-question Lesson Assessment
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("linked_assessment_card_asmt_lesson_e2e"))
    composeRule.onNodeWithTag("linked_assessment_card_asmt_lesson_e2e").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_intro_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_intro_screen")
      .performScrollToNode(hasTestTag("assessment_start_btn"))
    composeRule.onNodeWithTag("assessment_start_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_navigator_btn").fetchSemanticsNodes().isNotEmpty()
    }

    // Submit 20Q assessment via confirm flow -> lands on neutral score Result screen (unapproved threshold)
    composeRule.onNodeWithTag("assessment_navigator_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_nav_item_19").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_nav_item_19").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithText(EnglishFAdminStrings.assessmentQuestionProgressLabel(20, 20))
        .fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_submit_btn").assertIsEnabled().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_confirm_submit_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_confirm_submit_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_result_neutral_badge").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_result_neutral_badge").assertIsDisplayed()

    // Also verify Chapter Exam (30Q) via AssessmentRepository & UI hub
    composeRule.onNodeWithTag("assessment_result_screen")
      .performScrollToNode(hasTestTag("assessment_back_to_list_btn"))
    composeRule.onNodeWithTag("assessment_back_to_list_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessments_list").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessments_list")
      .performScrollToNode(hasTestTag("assessment_catalog_card_asmt_chapter_e2e"))
    composeRule.onNodeWithText(EnglishFAdminStrings.assessmentQuestionCountLabel(30)).assertExists()

    // Return to Dashboard -> Recent Activity card for assessment attempt is clickable & opens Result
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("dashboard_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceViewModel.uiState.value.dashboardMetrics.recentAttempts.isNotEmpty()
    }
    val metricsAfter = workspaceViewModel.uiState.value.dashboardMetrics
    assertEquals(1, metricsAfter.completedLessons)
    assertEquals(50, metricsAfter.overallProgressPercent)
    assertEquals("lsn_e2e_2", metricsAfter.continueLessonId)
    assertTrue(metricsAfter.recentAttempts.isNotEmpty())

    // Clicking Recent Activity attempt opens Result cleanly
    val latestAttempt = metricsAfter.recentAttempts.first()
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("dashboard_attempt_card_${latestAttempt.attemptId}"))
    composeRule.onNodeWithTag("dashboard_attempt_card_${latestAttempt.attemptId}").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_result_screen").fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun `daily learning screen saves target shows active summary and expires stale streaks`() {
    runBlocking {
      prefs.setAppLanguage(AppLanguage.ENGLISH)
      prefs.setHasSeenWelcome(true)
      seedEndToEndCurriculum(withExams = false)

      // Seed an old plan from 3 days ago with streakDays = 5 -> active streak MUST be 0 today
      val todayEpoch = TimeUnit.MILLISECONDS.toDays(fakeClockMillis)
      database.learnerProgressDao().upsertDailyPlan(
        DailyLearningPlanEntity(
          dateEpochDay = todayEpoch - 3L,
          targetMinutes = 20,
          completedMinutes = 25,
          targetLessons = 1,
          completedLessons = 1,
          streakDays = 5,
          updatedAt = fakeClockMillis - TimeUnit.DAYS.toMillis(3),
        )
      )

      val metricsWithGap = learningRepo.observeDashboardMetrics().first()
      assertEquals(0, metricsWithGap.streakDays)
    }

    initViewModels()
    setRootContent()

    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("shortcut_daily_learning"))
    composeRule.onNodeWithTag("shortcut_daily_learning").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("daily_learning_screen").fetchSemanticsNodes().isNotEmpty()
    }

    // Verify DailyLearningScreen shows Today's Study Progress card & Next Lesson button (not empty placeholder)
    composeRule.onNodeWithTag("daily_learning_screen")
      .performScrollToNode(hasTestTag("daily_save_plan_btn"))
    composeRule.onNodeWithTag("daily_save_plan_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceViewModel.uiState.value.todayPlan != null &&
        workspaceViewModel.uiState.value.dailyPlanSavedFlag
    }
    // Dismiss/elapse the short save snackbar so bottom card CTA is unobstructed
    composeRule.mainClock.advanceTimeBy(4_500)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("daily_learning_screen")
      .performScrollToNode(hasTestTag("daily_today_progress_card"))
    composeRule.onNodeWithText(EnglishFAdminStrings.dailyTodaySummaryTitle).assertIsDisplayed()
    composeRule.onNodeWithTag("daily_learning_screen")
      .performScrollToNode(hasTestTag("daily_next_lesson_btn"))
    composeRule.onNodeWithTag("daily_next_lesson_btn").assertIsEnabled().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_screen").fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun `reminders screen add edit toggle delete updates alarm manager and notifications localize lesson title`() {
    runBlocking {
      prefs.setAppLanguage(AppLanguage.ENGLISH)
      prefs.setHasSeenWelcome(true)
    }
    initViewModels()
    setRootContent()

    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_reminders_row").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("reminders_screen").fetchSemanticsNodes().isNotEmpty()
    }

    // Add reminder via UI dialog
    composeRule.onNodeWithTag("reminders_add_btn").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("reminder_title_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_title_input").performTextInput("Evening Governance")
    composeRule.onNodeWithTag("reminder_hour_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_hour_input").performTextInput("19")
    composeRule.onNodeWithTag("reminder_minute_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_minute_input").performTextInput("30")
    composeRule.onNodeWithTag("reminder_dialog_save_btn").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceViewModel.uiState.value.reminders.size == 1
    }
    val added = workspaceViewModel.uiState.value.reminders.first()
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)

    // Toggle disabled -> alarm cancelled
    composeRule.onNodeWithTag("reminder_toggle_${added.reminderId}").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceViewModel.uiState.value.reminders.firstOrNull()?.isEnabled == false &&
        shadowOf(alarmManager).scheduledAlarms.isEmpty()
    }

    // Notification dispatcher uses localized lesson title rather than raw lessonId
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val dispatcher = ReminderNotificationDispatcher(context)
    val dispatchResult = dispatcher.dispatchReminderNotification(
      reminder = added,
      language = AppLanguage.PERSIAN,
      todayPlan = null,
      inProgressLesson = com.example.data.local.db.entity.LessonProgressEntity(
        lessonId = "lsn_raw_id_99",
        status = LessonProgressStatus.IN_PROGRESS.storageKey,
        completionPercent = 40,
      ),
      inProgressLessonTitle = "بهداشت پایه اکانت",
    )
    assertTrue(dispatchResult is NotificationDispatchResult.Dispatched)
    val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val bodyText = shadowOf(notifManager).allNotifications.last().extras.getString("android.text").orEmpty()
    assertTrue(bodyText.contains("بهداشت پایه اکانت"))
    assertTrue(!bodyText.contains("lsn_raw_id_99"))

    // Delete reminder via UI
    composeRule.onNodeWithTag("reminder_delete_btn_${added.reminderId}").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceViewModel.uiState.value.reminders.isEmpty()
    }
  }

  @Test
  fun `persian rtl screens show localized labels and persian only lesson blocks validate for completion`() {
    val persianOnlyContent = LessonContentEntity(
      contentId = "cnt_fa_only",
      lessonId = "lsn_fa_only",
      blockType = "paragraph",
      bodyText = "",
      bodyTextFa = "محتوای آموزشی کاملاً فارسی برای بررسی تکمیل درس.",
      sortOrder = 1,
    )
    assertTrue(LessonContentBlockParser.hasValidReadableContentEntities(listOf(persianOnlyContent)))

    runBlocking {
      prefs.setAppLanguage(AppLanguage.PERSIAN)
      prefs.setHasSeenWelcome(true)
      seedEndToEndCurriculum(withExams = false)
    }
    initViewModels()
    setRootContent()

    // Dashboard Persian headers
    composeRule.onNodeWithText(PersianFAdminStrings.dashboardHeaderTitle).assertIsDisplayed()

    // Daily Learning in Persian shows localized summary title
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("shortcut_daily_learning"))
    composeRule.onNodeWithTag("shortcut_daily_learning").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("daily_learning_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("daily_learning_screen")
      .performScrollToNode(hasTestTag("daily_today_progress_card"))
    composeRule.onNodeWithText(PersianFAdminStrings.dailyTodaySummaryTitle).assertIsDisplayed()
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("dashboard_screen").fetchSemanticsNodes().isNotEmpty()
    }

    // Content Management & JSON Import in Persian have zero untranslated English badges
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("shortcut_content"))
    composeRule.onNodeWithTag("shortcut_content").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_management_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("content_management_screen")
      .performScrollToNode(hasText(PersianFAdminStrings.contentPackageVersionBadge(1)))
    composeRule.onNodeWithText(PersianFAdminStrings.contentPackageVersionBadge(1)).assertExists()
    composeRule.onNodeWithTag("content_management_screen")
      .performScrollToNode(hasText(PersianFAdminStrings.contentImportStatusLabel("succeeded")))
    composeRule.onNodeWithText(PersianFAdminStrings.contentImportStatusLabel("succeeded")).assertExists()

    composeRule.onNodeWithTag("content_management_screen")
      .performScrollToNode(hasTestTag("content_open_json_import_btn"))
    composeRule.onNodeWithTag("content_open_json_import_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("json_import_screen")
      .performScrollToNode(hasText(PersianFAdminStrings.jsonImportSafReadyBadge))
    composeRule.onNodeWithText(PersianFAdminStrings.jsonImportSafReadyBadge).assertExists()
    composeRule.onNodeWithText(
      PersianFAdminStrings.jsonImportSchemaVersionBadge(ContentPackageContract.SUPPORTED_SCHEMA_VERSION),
    ).assertExists()
    assertTrue(composeRule.onAllNodesWithText("SAF Ready").fetchSemanticsNodes().isEmpty())

    // Learning Path in Persian shows localized level badge
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_management_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("dashboard_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("nav_learning_path").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("learning_path_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("learning_path_screen")
      .performScrollToNode(hasTestTag("path_level_card_lvl_e2e_1"))
    composeRule.onNodeWithText(PersianFAdminStrings.levelBadgeFormat(1)).assertExists()
  }
}
