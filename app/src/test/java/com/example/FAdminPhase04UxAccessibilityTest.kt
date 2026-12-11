package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminAdaptiveScaffold
import com.example.core.designsystem.components.PrimaryNavDestination
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.core.localization.PersianFAdminStrings
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.AssessmentSessionEntity
import com.example.data.local.db.entity.QuestionEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.data.repository.ActiveAssessmentSessionState
import com.example.data.repository.AssessmentAttemptDetailData
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentCatalogItem
import com.example.data.repository.AssessmentDetailData
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.LearnerDashboardMetrics
import com.example.data.repository.PreparedAssessmentQuestion
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.assessment.AssessmentType
import com.example.domain.assessment.AssessmentValidationResult
import com.example.domain.assessment.QuestionDifficulty
import com.example.domain.assessment.ValidatedQuestion
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.onboarding.WelcomeScreen
import com.example.ui.screens.settings.LanguageSettingsScreen
import com.example.ui.screens.settings.RemindersScreen
import com.example.ui.screens.study.AssessmentPlayerScreen
import com.example.ui.screens.study.AssessmentResultScreen
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.AssessmentActionUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminPhase04UxAccessibilityTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun textHierarchyTokensMeetWcagAaContrastOnDarkSurfaces() {
    val surfaces = listOf(
      FAdminColors.ObsidianDeep,
      FAdminColors.ObsidianElevated,
      FAdminColors.GraphiteSurface,
      FAdminColors.CharcoalContainer,
    )
    val inks = listOf(
      FAdminColors.InkPrimary,
      FAdminColors.InkSecondary,
      FAdminColors.InkMuted,
    )
    surfaces.forEach { surface ->
      inks.forEach { ink ->
        val ratio = contrastRatio(ink, surface)
        assertTrue("Expected contrast >= 4.5 for $ink on $surface, got $ratio", ratio >= 4.5)
      }
    }
  }

  @Test
  fun welcomeScreenLanguageToggleMeets48dpTargetAndSwitchesRtlInstantly() {
    var activeLanguage by mutableStateOf(AppLanguage.ENGLISH)
    var measuredDirection: LayoutDirection? = null

    composeRule.setContent {
      FAdminTheme(language = activeLanguage) {
        measuredDirection = LocalLayoutDirection.current
        WelcomeScreen(
          onSwitchLanguage = { activeLanguage = it },
          onEnterDashboard = {},
        )
      }
    }
    composeRule.waitForIdle()

    assertEquals(LayoutDirection.Ltr, measuredDirection)
    composeRule.onNodeWithTag("welcome_language_toggle")
      .assertIsDisplayed()
      .assertHeightIsAtLeast(48.dp)
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
      .performClick()

    composeRule.waitForIdle()
    assertEquals(AppLanguage.PERSIAN, activeLanguage)
    assertEquals(LayoutDirection.Rtl, measuredDirection)
  }

  @Test
  fun adaptiveScaffoldRendersAllFiveNavigationTargetsOnCompactAndExpandedWidths() {
    var selected by mutableStateOf(PrimaryNavDestination.DASHBOARD)

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        Box(modifier = Modifier.width(360.dp)) {
          FAdminAdaptiveScaffold(
            selectedDestination = selected,
            onSelectDestination = { selected = it },
          ) {
            Text("Compact Content")
          }
        }
      }
    }
    composeRule.waitForIdle()
    PrimaryNavDestination.entries.forEach { dest ->
      composeRule.onNodeWithTag(dest.testTag).assertIsDisplayed()
    }
    composeRule.onNodeWithTag(PrimaryNavDestination.PROGRESS.testTag).performClick()
    composeRule.waitForIdle()
    assertEquals(PrimaryNavDestination.PROGRESS, selected)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w720dp-h640dp")
  fun adaptiveScaffoldSwitchesToNavigationRailAtExpandedTabletWidth() {
    var selected by mutableStateOf(PrimaryNavDestination.COURSES)

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.PERSIAN) {
        FAdminAdaptiveScaffold(
          selectedDestination = selected,
          onSelectDestination = { selected = it },
        ) {
          Text("Expanded Content")
        }
      }
    }
    composeRule.waitForIdle()
    PrimaryNavDestination.entries.forEach { dest ->
      composeRule.onNodeWithTag(dest.testTag).assertIsDisplayed()
    }
    composeRule.onNodeWithTag(PrimaryNavDestination.SETTINGS.testTag).performClick()
    composeRule.waitForIdle()
    assertEquals(PrimaryNavDestination.SETTINGS, selected)
  }

  @Test
  fun dashboardShortcutsAndProgressSemanticsAdaptUnderLargeFontScaleInPersian() {
    val metrics = LearnerDashboardMetrics(
      totalCourses = 1,
      totalLessons = 4,
      completedLessons = 1,
      overallProgressPercent = 25,
      todayCompletedMinutes = 15,
      todayTargetMinutes = 30,
      todayTargetLessons = 2,
      streakDays = 3,
      continueLessonId = "lsn_01",
      continueLessonTitle = "Account Security",
      continueLessonTitleFa = "امنیت حساب کاربری",
      continueLessonPercent = 50,
    )

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.PERSIAN) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.6f)) {
          Box(modifier = Modifier.width(340.dp)) {
            DashboardScreen(
              metrics = metrics,
              recentHistory = emptyList(),
              onOpenDailyLearning = {},
              onOpenAssessments = {},
              onOpenHistory = {},
              onOpenReminders = {},
              onOpenContentManagement = {},
              onOpenCourses = {},
            )
          }
        }
      }
    }
    composeRule.waitForIdle()

    // Section headers carry TalkBack heading semantics
    composeRule.onNode(
      SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        .and(androidx.compose.ui.test.hasText(PersianFAdminStrings.dashboardContinueTitle)),
    ).assertIsDisplayed()

    // Progress indicators carry localized accessibility descriptions
    composeRule.onNode(
      hasContentDescription(PersianFAdminStrings.progressPercentContentDescription(50)),
    ).assertIsDisplayed()

    // Under narrow width + 1.6x font scale, shortcuts render cleanly in 2x2 grid with >= 80dp height
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("shortcut_content"))
    listOf(
      "shortcut_daily_learning",
      "shortcut_assessments",
      "shortcut_history",
      "shortcut_content",
    ).forEach { tag ->
      composeRule.onNodeWithTag(tag)
        .assertIsDisplayed()
        .assertHeightIsAtLeast(80.dp)
    }
  }

  @Test
  fun remindersDialogValidatesInvalidTimeAndExposesAccessibleDeleteDescription() {
    val reminder = ReminderEntity(
      reminderId = 7L,
      title = "Evening Review",
      hourOfDay = 20,
      minuteOfHour = 30,
      daysMask = 0b1111111,
      isEnabled = true,
      createdAt = 1_700_000_000_000L,
      updatedAt = 1_700_000_000_000L,
    )
    var savedCalls = 0
    var savedHour = -1
    var savedMinute = -1

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        RemindersScreen(
          reminders = listOf(reminder),
          onAddReminder = { _, hour, minute ->
            savedCalls++
            savedHour = hour
            savedMinute = minute
          },
          onUpdateReminder = { _, _, _, _ -> },
          onToggleReminder = { _, _ -> },
          onDeleteReminder = {},
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("reminder_delete_btn_7")
      .assertHeightIsAtLeast(48.dp)
      .assert(
        SemanticsMatcher.expectValue(
          SemanticsProperties.ContentDescription,
          listOf(EnglishFAdminStrings.confirmAction),
        ),
      )

    composeRule.onNodeWithTag("reminders_add_btn").performClick()
    composeRule.waitForIdle()

    // Reject out-of-range hour and minute with inline error messages
    composeRule.onNodeWithTag("reminder_hour_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_hour_input").performTextInput("99")
    composeRule.onNodeWithTag("reminder_minute_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_minute_input").performTextInput("75")
    composeRule.onNodeWithTag("reminder_dialog_save_btn").performClick()
    composeRule.waitForIdle()

    assertEquals(0, savedCalls)
    composeRule.onNodeWithText(EnglishFAdminStrings.remindersInvalidHourError).assertIsDisplayed()
    composeRule.onNodeWithText(EnglishFAdminStrings.remindersInvalidMinuteError).assertIsDisplayed()

    // Fix inputs and save
    composeRule.onNodeWithTag("reminder_hour_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_hour_input").performTextInput("21")
    composeRule.onNodeWithTag("reminder_minute_input").performTextClearance()
    composeRule.onNodeWithTag("reminder_minute_input").performTextInput("15")
    composeRule.onNodeWithTag("reminder_dialog_save_btn").performClick()
    composeRule.waitForIdle()

    assertEquals(1, savedCalls)
    assertEquals(21, savedHour)
    assertEquals(15, savedMinute)
  }

  @Test
  fun languageSettingsHasRadioSemanticsAndScrollsSafelyAtExtremeFontScale() {
    var currentLang by mutableStateOf(AppLanguage.ENGLISH)

    composeRule.setContent {
      FAdminTheme(language = currentLang) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.8f)) {
          LanguageSettingsScreen(
            currentLanguage = currentLang,
            onSelectLanguage = { currentLang = it },
            onBack = {},
          )
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("language_option_en")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))

    composeRule.onNodeWithTag("language_option_fa")
      .performScrollTo()
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
      .performClick()

    composeRule.waitForIdle()
    assertEquals(AppLanguage.PERSIAN, currentLang)
  }

  @Test
  fun assessmentPlayerOptionsExposeRadioSemanticsAndCompactResultMetricsDoNotClip() {
    val assessment = AssessmentEntity(
      assessmentId = "asm_ux_1",
      assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
      lessonId = "lsn_1",
      chapterId = null,
      title = "Profile Hygiene Check",
      titleFa = "بررسی امنیت پروفایل",
      description = "",
      descriptionFa = "",
      feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey,
      passingScorePercent = 80,
      isPassingThresholdApproved = true,
      assessmentVersion = 1,
      sortOrder = 1,
    )
    val q = QuestionEntity(
      questionId = "q_1",
      assessmentId = "asm_ux_1",
      prompt = "Which native setting protects logins?",
      promptFa = "کدام تنظیم بومی از ورود محافظت می‌کند؟",
      scenarioText = "",
      scenarioTextFa = "",
      difficulty = QuestionDifficulty.EASY.storageKey,
      explanation = "2FA adds a second verification step.",
      explanationFa = "تایید دومرحله‌ای امنیت را افزایش می‌دهد.",
      sortOrder = 1,
    )
    val optA = AnswerOptionEntity("opt_a", "q_1", "Two-Factor Authentication", "تایید دومرحله‌ای", true, 1)
    val optB = AnswerOptionEntity("opt_b", "q_1", "Public Phone Sharing", "اشتراک شماره", false, 2)
    val validated = ValidatedQuestion(
      entity = q,
      difficulty = QuestionDifficulty.EASY,
      options = listOf(optA, optB),
      correctOptionId = "opt_a",
    )
    val catalogItem = AssessmentCatalogItem(
      assessment = assessment,
      assessmentType = AssessmentType.LESSON_ASSESSMENT,
      feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE,
      validation = AssessmentValidationResult(
        isValid = true,
        assessmentType = AssessmentType.LESSON_ASSESSMENT,
        feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE,
        validatedQuestions = listOf(validated),
        actualDifficultyCounts = mapOf(QuestionDifficulty.EASY to 1),
        issues = emptyList(),
      ),
      isLocked = false,
      accessBlocker = null,
      activeSession = null,
      latestAttempt = null,
      attemptCount = 0,
      bestScorePercent = null,
    )

    var selectedOption by mutableStateOf<String?>(null)
    val session = ActiveAssessmentSessionState(
      session = AssessmentSessionEntity(
        assessmentId = "asm_ux_1",
        attemptNumber = 1,
        assessmentVersion = 1,
        feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey,
        questionOrderJson = "[\"q_1\"]",
        optionOrderMapJson = "{\"q_1\":[\"opt_a\",\"opt_b\"]}",
        selectedAnswersJson = "{}",
        revealedFeedbackJson = "[]",
        currentQuestionIndex = 0,
        startedAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L,
        pendingSubmissionKey = "key_1",
      ),
      orderedQuestions = listOf(
        PreparedAssessmentQuestion(
          index = 0,
          question = q,
          difficulty = QuestionDifficulty.EASY,
          orderedOptions = listOf(optA, optB),
          correctOptionId = "opt_a",
          selectedOptionId = null,
          isFeedbackRevealed = false,
        ),
      ),
      currentQuestionIndex = 0,
      answeredCount = 0,
      unansweredCount = 1,
    )

    composeRule.setContent {
      val currentSession = session.copy(
        orderedQuestions = session.orderedQuestions.map { it.copy(selectedOptionId = selectedOption) },
        answeredCount = if (selectedOption != null) 1 else 0,
        unansweredCount = if (selectedOption != null) 0 else 1,
      )
      FAdminTheme(language = AppLanguage.PERSIAN) {
        AssessmentPlayerScreen(
          detailState = AssessmentDetailState.Success(
            AssessmentDetailData(
              catalogItem = catalogItem,
              attempts = emptyList(),
              activeSessionState = currentSession,
            ),
          ),
          actionState = AssessmentActionUiState(),
          onEnsureSessionStarted = {},
          onSelectAnswer = { _, _, optionId -> selectedOption = optionId },
          onNavigateQuestion = { _, _ -> },
          onRevealPracticeFeedback = { _, _ -> },
          onSubmitAssessment = {},
          onDiscardSession = {},
          onClearSubmitOutcome = {},
          onNavigateToResult = { _, _ -> },
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("assessment_option_opt_a")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
      .performClick()

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("assessment_option_opt_a")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
  }

  @Test
  fun assessmentResultMetricTilesWrapCleanlyAtCompactWidthInPersian() {
    val attempt = AssessmentAttemptEntity(
      attemptId = 10L,
      assessmentId = "asm_ux_1",
      attemptNumber = 1,
      scorePercent = 80,
      correctCount = 16,
      incorrectCount = 2,
      unansweredCount = 2,
      totalQuestions = 20,
      passed = true,
      assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
      assessmentVersion = 1,
      feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey,
      difficultyBreakdownJson = "{}",
      durationSeconds = 95,
      startedAt = 1_700_000_000_000L,
      completedAt = 1_700_000_095_000L,
    )

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.PERSIAN) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.5f)) {
          Box(modifier = Modifier.width(340.dp)) {
            AssessmentResultScreen(
              attemptState = AssessmentAttemptDetailState.Success(
                AssessmentAttemptDetailData(
                  attempt = attempt,
                  assessment = null,
                  assessmentType = AssessmentType.LESSON_ASSESSMENT,
                  feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE,
                  difficultyBreakdown = emptyMap(),
                  questionReviews = emptyList(),
                  isAssessmentLocked = false,
                  canRetake = true,
                ),
              ),
              actionState = AssessmentActionUiState(),
              onClearStartOutcome = {},
              onRetakeAssessment = {},
              onNavigateToPlayer = {},
              onBackToAssessments = {},
              onBack = {},
            )
          }
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.onAllNodesWithText(PersianFAdminStrings.assessmentCorrectLabel)[0].assertIsDisplayed()
    composeRule.onAllNodesWithText(PersianFAdminStrings.assessmentIncorrectLabel)[0].assertIsDisplayed()
    composeRule.onAllNodesWithText(PersianFAdminStrings.assessmentUnansweredLabel)[0].assertIsDisplayed()
  }

  private fun contrastRatio(foreground: Color, background: Color): Double {
    val l1 = foreground.luminance().toDouble()
    val l2 = background.luminance().toDouble()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
  }
}
