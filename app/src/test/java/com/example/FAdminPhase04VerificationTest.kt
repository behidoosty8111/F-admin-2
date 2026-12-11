package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.formatLocalizedDateTime
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonNode
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.curriculum.LessonReaderData
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.repository.LearningRepository
import com.example.ui.screens.learning.LessonReaderScreen
import com.example.ui.theme.FAdminTheme
import com.example.ui.theme.LocalFAdminSpacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminPhase04VerificationTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var database: FAdminDatabase
  private var fakeClockMillis: Long = 1_772_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun midnightRolloverUpdatesObserveTodayPlanAndDashboardMetrics() = runBlocking {
    val repository = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      database = database,
      clockMillis = { fakeClockMillis },
    )
    val todayFlow = repository.observeTodayPlan()
    val metricsFlow = repository.observeDashboardMetrics()

    val day1Epoch = TimeUnit.MILLISECONDS.toDays(fakeClockMillis)
    database.learnerProgressDao().upsertDailyPlan(
      DailyLearningPlanEntity(
        planId = 0L,
        dateEpochDay = day1Epoch,
        targetMinutes = 30,
        completedMinutes = 25,
        targetLessons = 2,
        completedLessons = 1,
        streakDays = 3,
        updatedAt = fakeClockMillis,
      ),
    )

    val day1Plan = todayFlow.first { it?.dateEpochDay == day1Epoch }
    assertNotNull(day1Plan)
    assertEquals(25, day1Plan?.completedMinutes)

    val day1Metrics = metricsFlow.first()
    assertEquals(25, day1Metrics.todayCompletedMinutes)
    assertEquals(30, day1Metrics.todayTargetMinutes)
    assertEquals(3, day1Metrics.streakDays)

    // Cross midnight on the same repository / Flow instances without recreating ViewModels
    fakeClockMillis += TimeUnit.DAYS.toMillis(1)
    val day2Epoch = TimeUnit.MILLISECONDS.toDays(fakeClockMillis)
    assertEquals(day1Epoch + 1L, day2Epoch)

    repository.saveTodayTarget(targetMinutes = 45, targetLessons = 3)

    val day2Plan = todayFlow.first { it?.dateEpochDay == day2Epoch }
    assertNotNull(day2Plan)
    assertEquals(day2Epoch, day2Plan?.dateEpochDay)
    assertEquals(45, day2Plan?.targetMinutes)
    assertEquals(0, day2Plan?.completedMinutes)

    val day2Metrics = metricsFlow.first()
    assertEquals(0, day2Metrics.todayCompletedMinutes)
    assertEquals(45, day2Metrics.todayTargetMinutes)
    assertEquals(3, day2Metrics.streakDays)
  }

  @Test
  fun persianAndEnglishLocalesFormatDatesDistinctlyAndSwitchLayoutDirection() {
    val sampleTimestamp = 1_772_000_000_000L
    val englishFormatted = formatLocalizedDateTime(sampleTimestamp, AppLanguage.ENGLISH)
    val persianFormatted = formatLocalizedDateTime(sampleTimestamp, AppLanguage.PERSIAN)

    assertTrue(englishFormatted.isNotBlank())
    assertTrue(persianFormatted.isNotBlank())
    assertNotEquals(englishFormatted, persianFormatted)

    var measuredDirection: LayoutDirection? = null
    composeRule.setContent {
      FAdminTheme(language = AppLanguage.PERSIAN) {
        measuredDirection = LocalLayoutDirection.current
      }
    }
    composeRule.waitForIdle()
    assertEquals(LayoutDirection.Rtl, measuredDirection)
  }

  @Test
  fun manifestDeclaresStrictOfflinePermissionsOnly() {
    val packageInfo = context.packageManager.getPackageInfo(
      context.packageName,
      PackageManager.GET_PERMISSIONS,
    )
    val requested = packageInfo.requestedPermissions?.toSet().orEmpty()
    assertTrue(Manifest.permission.POST_NOTIFICATIONS in requested)
    assertTrue(Manifest.permission.RECEIVE_BOOT_COMPLETED in requested)
    assertFalse(Manifest.permission.INTERNET in requested)
    assertFalse(Manifest.permission.ACCESS_NETWORK_STATE in requested)
    assertFalse(Manifest.permission.READ_EXTERNAL_STORAGE in requested)
    assertFalse(Manifest.permission.WRITE_EXTERNAL_STORAGE in requested)
  }

  @Test
  fun compactStudyModeAdjustsThemeSpacing() {
    var defaultPadding: Dp? = null
    var compactPadding: Dp? = null
    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH, compactStudyMode = false) {
        defaultPadding = LocalFAdminSpacing.current.cardPadding
      }
      FAdminTheme(language = AppLanguage.ENGLISH, compactStudyMode = true) {
        compactPadding = LocalFAdminSpacing.current.cardPadding
      }
    }
    composeRule.waitForIdle()
    assertEquals(16.dp, defaultPadding)
    assertEquals(12.dp, compactPadding)
  }

  @Test
  fun showLearningTipsTogglesNativeWorkflowTipInLessonReader() {
    val sampleReader = LessonReaderData(
      course = CourseEntity(courseId = "c1", packageId = "p1", title = "Course"),
      level = CourseLevelEntity(levelId = "lv1", courseId = "c1", levelNumber = 1, title = "Level 1"),
      module = ModuleEntity(moduleId = "m1", levelId = "lv1", title = "Module 1"),
      chapter = ChapterEntity(chapterId = "ch1", moduleId = "m1", title = "Chapter 1"),
      lessonNode = LessonNode(
        lesson = LessonEntity(lessonId = "ls1", chapterId = "ch1", title = "Lesson 1"),
        courseId = "c1",
        levelId = "lv1",
        moduleId = "m1",
        status = LessonProgressStatus.AVAILABLE,
        progress = null,
        objectives = emptyList(),
      ),
      contents = listOf(
        LessonContentEntity(
          contentId = "blk1",
          lessonId = "ls1",
          blockType = "paragraph",
          bodyText = "Reader body paragraph.",
        )
      ),
      practicalExercises = emptyList(),
      isBookmarked = false,
      notes = emptyList(),
      previousLesson = null,
      nextLesson = null,
    )

    var showTipsState by mutableStateOf(true)
    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = CurriculumResourceState.Success(sampleReader),
          lastCompletionOutcome = null,
          onClearCompletionOutcome = {},
          onBack = {},
          onNavigateToLesson = {},
          onReturnToChapter = {},
          onReturnToCurriculum = {},
          onRecordReadingProgress = { _, _, _, _, _, _, _ -> },
          onSetExerciseCompleted = { _, _, _ -> },
          onCompleteLesson = { _, _, _ -> },
          onSetBookmarked = { _, _ -> },
          onAddNote = { _, _ -> },
          onUpdateNote = { _, _ -> },
          onDeleteNote = {},
          showLearningTips = showTipsState,
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lesson_native_workflow_tip_card").assertIsDisplayed()

    showTipsState = false
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lesson_native_workflow_tip_card").assertDoesNotExist()
  }

  @Test
  fun autoStartDailyCheckInPreparesZeroProgressPlanIdempotently() = runBlocking {
    val repository = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      database = database,
      clockMillis = { fakeClockMillis },
    )

    repository.ensureTodayPlanPrepared()
    repository.ensureTodayPlanPrepared()

    val plans = repository.observeDailyPlans().first()
    assertEquals(1, plans.size)
    assertEquals(0, plans.first().completedMinutes)
    assertEquals(0, plans.first().completedLessons)
    assertEquals(0, plans.first().streakDays)
    assertTrue(repository.observeLearningHistory().first().isEmpty())
  }

  @Test
  fun movedNoDpiDrawablesResolveCleanly() {
    assertNotNull(ResourcesCompat.getDrawable(context.resources, R.drawable.img_app_icon_fg, null))
    assertNotNull(ResourcesCompat.getDrawable(context.resources, R.drawable.img_welcome_hero, null))
    assertNotNull(ResourcesCompat.getDrawable(context.resources, R.drawable.img_empty_state_vault, null))
  }
}
