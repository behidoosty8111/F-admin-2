package com.example.ui.screens.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.MetricTile
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.repository.AssessmentCatalogItem
import com.example.data.repository.BookmarkedLessonItem
import com.example.data.repository.HistoryItemKind
import com.example.data.repository.LearnerDashboardMetrics
import com.example.data.repository.LearningHistoryItem
import com.example.ui.screens.learning.LessonStatusBadge
import com.example.ui.screens.learning.localizedText
import com.example.ui.screens.learning.statusLabel
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Screen: Daily Learning */
@Composable
fun DailyLearningScreen(
  defaultDailyTargetMinutes: Int,
  todayPlan: DailyLearningPlanEntity?,
  planSavedFlag: Boolean,
  onAcknowledgeSaved: () -> Unit,
  onSaveDailyTarget: (minutes: Int, lessons: Int) -> Unit,
  onBack: () -> Unit,
  hasInstalledContent: Boolean = false,
  nextLessonId: String? = null,
  nextLessonTitle: String? = null,
  nextLessonTitleFa: String? = null,
  streakDays: Int = 0,
  onOpenLesson: (String) -> Unit = {},
  onOpenCourses: () -> Unit = {},
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current
  val snackbarHostState = remember { SnackbarHostState() }

  var targetMinutes by remember(todayPlan?.planId, defaultDailyTargetMinutes) {
    mutableIntStateOf(todayPlan?.targetMinutes ?: defaultDailyTargetMinutes)
  }
  var targetLessons by remember(todayPlan?.planId) {
    mutableIntStateOf(todayPlan?.targetLessons ?: 1)
  }

  LaunchedEffect(planSavedFlag) {
    if (planSavedFlag) {
      snackbarHostState.showSnackbar(strings.dailyPlanSavedMessage)
      onAcknowledgeSaved()
    }
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.dailyLearningTitle,
        subtitle = strings.dailyLearningSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("daily_learning_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      item {
        SapphireAccentCard {
          Text(
            text = strings.dailyTargetEditorTitle,
            style = MaterialTheme.typography.titleMedium,
            color = FAdminColors.InkPrimary,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.dailyTargetMinutesLabel,
              style = MaterialTheme.typography.bodyMedium,
              color = FAdminColors.InkSecondary,
            )
            StatusPill(text = "$targetMinutes ${strings.minutesPerDaySuffix}")
          }
          Slider(
            value = targetMinutes.toFloat(),
            onValueChange = { targetMinutes = ((it / 5f).roundToInt() * 5).coerceIn(5, 120) },
            valueRange = 5f..120f,
            modifier = Modifier.semantics {
              contentDescription = "${strings.dailyTargetMinutesLabel}: $targetMinutes ${strings.minutesPerDaySuffix}"
            },
            colors = SliderDefaults.colors(
              thumbColor = FAdminColors.SapphireAccent,
              activeTrackColor = FAdminColors.IndigoPrimary,
              inactiveTrackColor = FAdminColors.CharcoalHigh,
            ),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.dailyTargetLessonsLabel,
              style = MaterialTheme.typography.bodyMedium,
              color = FAdminColors.InkSecondary,
            )
            StatusPill(text = "$targetLessons")
          }
          Slider(
            value = targetLessons.toFloat(),
            onValueChange = { targetLessons = it.roundToInt().coerceIn(1, 10) },
            valueRange = 1f..10f,
            steps = 8,
            modifier = Modifier.semantics {
              contentDescription = "${strings.dailyTargetLessonsLabel}: $targetLessons"
            },
            colors = SliderDefaults.colors(
              thumbColor = FAdminColors.SapphireAccent,
              activeTrackColor = FAdminColors.IndigoPrimary,
              inactiveTrackColor = FAdminColors.CharcoalHigh,
            ),
          )
          Spacer(modifier = Modifier.height(12.dp))
          PrimarySapphireButton(
            text = strings.dailySavePlanAction,
            onClick = { onSaveDailyTarget(targetMinutes, targetLessons) },
            modifier = Modifier.fillMaxWidth(),
            testTag = "daily_save_plan_btn",
          )
        }
      }

      if (todayPlan != null || hasInstalledContent) {
        val doneMinutes = todayPlan?.completedMinutes ?: 0
        val goalMinutes = todayPlan?.targetMinutes ?: defaultDailyTargetMinutes
        val doneLessons = todayPlan?.completedLessons ?: 0
        val goalLessons = todayPlan?.targetLessons ?: 1
        val minuteRatio = if (goalMinutes > 0) (doneMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f) else 0f
        val effectiveStreak = maxOf(streakDays, todayPlan?.streakDays ?: 0)

        item {
          ObsidianCard(
            modifier = Modifier.testTag("daily_today_progress_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.dailyTodaySummaryTitle,
                style = MaterialTheme.typography.titleMedium,
                color = FAdminColors.InkPrimary,
              )
              StatusPill(text = strings.dashboardStreakDaysFormat(effectiveStreak))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.dashboardDailyMinutesFormat(doneMinutes, goalMinutes),
                style = MaterialTheme.typography.bodyMedium,
                color = FAdminColors.InkSecondary,
              )
              StatusPill(text = "${(minuteRatio * 100).toInt()}%")
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
              progress = { minuteRatio },
              modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .semantics {
                  contentDescription = strings.progressPercentContentDescription((minuteRatio * 100).toInt())
                },
              color = FAdminColors.SapphireAccent,
              trackColor = FAdminColors.CharcoalHigh,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = strings.dashboardTodayActiveBody(doneLessons, goalLessons),
              style = MaterialTheme.typography.bodySmall,
              color = FAdminColors.InkSecondary,
            )
            if (hasInstalledContent) {
              Spacer(modifier = Modifier.height(12.dp))
              if (nextLessonId != null) {
                val resolvedTitle = localizedText(
                  lang = lang,
                  primary = nextLessonTitle ?: nextLessonId,
                  persian = nextLessonTitleFa.orEmpty(),
                )
                Text(
                  text = resolvedTitle,
                  style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.SapphireAccent,
                )
                Spacer(modifier = Modifier.height(8.dp))
                PrimarySapphireButton(
                  text = strings.dailyOpenNextLessonAction,
                  onClick = { onOpenLesson(nextLessonId) },
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "daily_next_lesson_btn",
                )
              } else {
                Text(
                  text = strings.dailyCurriculumReadyBody,
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.InkMuted,
                )
                Spacer(modifier = Modifier.height(8.dp))
                PrimarySapphireButton(
                  text = strings.dailyOpenCoursesAction,
                  onClick = onOpenCourses,
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "daily_open_courses_btn",
                )
              }
            } else {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = strings.dailyActivitiesEmptyBody,
                style = MaterialTheme.typography.bodySmall,
                color = FAdminColors.InkMuted,
              )
            }
          }
        }
      } else {
        item {
          FAdminEmptyState(
            title = strings.dailyActivitiesEmptyTitle,
            description = strings.dailyActivitiesEmptyBody,
            icon = Icons.Outlined.CalendarToday,
          )
        }
      }
    }
  }
}

/** Screen 9: Assessments */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentsScreen(
  assessmentCatalog: List<AssessmentCatalogItem>,
  attempts: List<AssessmentAttemptEntity>,
  onOpenAssessment: (String) -> Unit = {},
  onOpenAttemptResult: (assessmentId: String, attemptId: Long) -> Unit = { _, _ -> },
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current
  val dateFormat = remember(lang) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, lang.javaLocale())
  }
  var selectedTab by remember { mutableIntStateOf(0) }
  val catalogById = remember(assessmentCatalog) {
    assessmentCatalog.associateBy { it.assessment.assessmentId }
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.assessmentsTitle,
        subtitle = strings.assessmentsSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("assessments_screen"),
    ) {
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = FAdminColors.ObsidianElevated,
        contentColor = FAdminColors.SapphireAccent,
        indicator = { tabPositions ->
          TabRowDefaults.SecondaryIndicator(
            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
            color = FAdminColors.SapphireAccent,
          )
        },
      ) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          modifier = Modifier.testTag("assessments_tab_available"),
          text = { Text(strings.assessmentsAvailableTab) },
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          modifier = Modifier.testTag("assessments_tab_attempts"),
          text = { Text(strings.assessmentsAttemptsTab) },
        )
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("assessments_list"),
        contentPadding = PaddingValues(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        if (selectedTab == 0) {
          if (assessmentCatalog.isEmpty()) {
            item {
              FAdminEmptyState(
                title = strings.assessmentsEmptyTitle,
                description = strings.assessmentsEmptyBody,
                icon = Icons.AutoMirrored.Outlined.Assignment,
                showVaultArtwork = true,
              )
            }
          } else {
            items(assessmentCatalog, key = { it.assessment.assessmentId }) { item ->
              val title = localizedText(lang, item.assessment.title, item.assessment.titleFa)
              val contextPath = listOfNotNull(
                item.chapterTitle?.let { localizedText(lang, it, item.chapterTitleFa.orEmpty()) },
                item.lessonTitle?.let { localizedText(lang, it, item.lessonTitleFa.orEmpty()) },
              ).filter { it.isNotBlank() }.joinToString(" › ")

              ObsidianCard(
                modifier = Modifier.testTag("assessment_catalog_card_${item.assessment.assessmentId}"),
                onClick = { onOpenAssessment(item.assessment.assessmentId) },
                borderColor = when {
                  item.isLocked -> FAdminColors.SlateBorderSubtle
                  !item.validation.isValid -> FAdminColors.CrimsonError.copy(alpha = 0.5f)
                  else -> FAdminColors.SlateBorder
                },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    if (contextPath.isNotBlank()) {
                      Text(
                        text = contextPath,
                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
                        color = FAdminColors.SapphireAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                      text = title,
                      style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                      color = FAdminColors.InkPrimary,
                    )
                  }
                  Spacer(modifier = Modifier.size(8.dp))
                  when {
                    item.isLocked -> StatusPill(
                      text = strings.assessmentsLockedBadge,
                      accentColor = FAdminColors.InkMuted,
                      containerColor = FAdminColors.CharcoalContainer,
                    )
                    !item.validation.isValid -> StatusPill(
                      text = strings.assessmentsInvalidBadge,
                      accentColor = FAdminColors.CrimsonError,
                      containerColor = FAdminColors.CrimsonContainer,
                    )
                    item.activeSession != null -> StatusPill(
                      text = strings.assessmentsResumeBadge,
                      accentColor = FAdminColors.AmberWarning,
                      containerColor = FAdminColors.AmberContainer,
                    )
                    item.latestAttempt != null -> AttemptPassStatusPill(
                      passed = item.latestAttempt.passed,
                      scorePercent = item.latestAttempt.scorePercent,
                    )
                  }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  StatusPill(text = assessmentTypeLabel(item.assessmentType, strings))
                  StatusPill(text = feedbackModeLabel(item.feedbackMode, strings))
                  val qCount = item.validation.validatedQuestions.size.takeIf { it > 0 }
                    ?: item.assessmentType?.requiredQuestionCount
                    ?: 0
                  if (qCount > 0) {
                    StatusPill(text = strings.assessmentQuestionCountLabel(qCount))
                  }
                  if (item.attemptCount > 0) {
                    StatusPill(text = strings.assessmentsAttemptCountLabel(item.attemptCount))
                  }
                  item.bestScorePercent?.let { best ->
                    StatusPill(text = strings.assessmentsBestScoreLabel(best))
                  }
                }
              }
            }
          }
        } else {
          if (attempts.isEmpty()) {
            item {
              FAdminEmptyState(
                title = strings.assessmentsAttemptsEmptyTitle,
                description = strings.assessmentsAttemptsEmptyBody,
                icon = Icons.Outlined.CheckCircleOutline,
              )
            }
          } else {
            items(attempts, key = { it.attemptId }) { attempt ->
              val entity = catalogById[attempt.assessmentId]?.assessment
              val title = entity?.let { localizedText(lang, it.title, it.titleFa) } ?: attempt.assessmentId
              AttemptHistoryRowCard(
                attempt = attempt,
                assessmentTitle = title,
                dateFormat = dateFormat,
                onClick = { onOpenAttemptResult(attempt.assessmentId, attempt.attemptId) },
              )
            }
          }
        }
      }
    }
  }
}

/** Screen 10: Learning Progress */
@Composable
fun LearningProgressScreen(
  metrics: LearnerDashboardMetrics,
  attempts: List<AssessmentAttemptEntity>,
  dailyPlansCount: Int,
  bookmarkedLessons: List<BookmarkedLessonItem> = emptyList(),
  onOpenHistory: () -> Unit,
  onOpenBookmarkedLesson: (String) -> Unit = {},
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current
  val approvedPassedCount = attempts.count { it.passed == true }
  val hasAnyApprovedThreshold = attempts.any { it.passed != null }
  val avgScore = if (attempts.isNotEmpty()) {
    (attempts.sumOf { it.scorePercent }.toFloat() / attempts.size).roundToInt()
  } else {
    0
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("learning_progress_screen"),
    contentPadding = PaddingValues(spacing.screenPadding),
    verticalArrangement = Arrangement.spacedBy(spacing.md),
  ) {
    item {
      Column {
        Text(
          text = strings.progressTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.progressSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = FAdminColors.InkSecondary,
        )
      }
    }

    item {
      SapphireAccentCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.dashboardOverallProgressLabel,
            style = MaterialTheme.typography.titleMedium,
            color = FAdminColors.InkPrimary,
          )
          StatusPill(text = "${metrics.overallProgressPercent}%")
        }
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
          progress = { (metrics.overallProgressPercent / 100f).coerceIn(0f, 1f) },
          modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .semantics {
              contentDescription = strings.progressPercentContentDescription(metrics.overallProgressPercent)
            },
          color = FAdminColors.SapphireAccent,
          trackColor = FAdminColors.CharcoalHigh,
        )
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        MetricTile(
          label = strings.progressCompletedLessons,
          value = "${metrics.completedLessons}",
          icon = Icons.Outlined.CheckCircleOutline,
          accentColor = FAdminColors.EmeraldSuccess,
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = if (hasAnyApprovedThreshold) strings.progressAssessmentsPassed else strings.progressTotalAttemptsLabel,
          value = if (hasAnyApprovedThreshold) "$approvedPassedCount" else "${attempts.size}",
          icon = Icons.AutoMirrored.Outlined.Assignment,
          accentColor = FAdminColors.IndigoPrimary,
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
      ) {
        MetricTile(
          label = strings.progressDailyPlansLogged,
          value = "$dailyPlansCount",
          icon = Icons.Outlined.CalendarToday,
          accentColor = FAdminColors.SapphireAccent,
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = strings.progressAverageScoreLabel,
          value = if (attempts.isEmpty()) "0%" else "$avgScore%",
          icon = Icons.Outlined.Timeline,
          accentColor = FAdminColors.AmberWarning,
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      SectionHeader(title = strings.bookmarksSectionTitle)
      Spacer(modifier = Modifier.height(8.dp))
      if (bookmarkedLessons.isEmpty()) {
        ObsidianCard(
          modifier = Modifier.testTag("progress_bookmarks_empty"),
          contentPadding = 14.dp,
        ) {
          Text(
            text = strings.bookmarksEmptyBody,
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.InkMuted,
          )
        }
      } else {
        Column(
          modifier = Modifier.testTag("progress_bookmarks_list"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          bookmarkedLessons.forEach { item ->
            val title = localizedText(lang, item.title, item.titleFa)
            val chapter = localizedText(lang, item.chapterTitle, item.chapterTitleFa)
            ObsidianCard(
              modifier = Modifier.testTag("progress_bookmark_card_${item.lessonId}"),
              onClick = { onOpenBookmarkedLesson(item.lessonId) },
              contentPadding = 12.dp,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.Bookmark,
                  contentDescription = strings.readerBookmarkSavedBadge,
                  tint = FAdminColors.SapphireAccent,
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (chapter.isNotBlank()) {
                    Text(
                      text = chapter,
                      style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
                      color = FAdminColors.InkMuted,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Column(
                  horizontalAlignment = Alignment.End,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  LessonStatusBadge(status = item.status)
                  if (item.isDeprecated) {
                    StatusPill(
                      text = strings.archivedLessonBadge,
                      accentColor = FAdminColors.AmberWarning,
                      containerColor = FAdminColors.AmberContainer,
                      modifier = Modifier.testTag("bookmark_archived_badge_${item.lessonId}"),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (metrics.completedLessons == 0 && attempts.isEmpty()) {
      item {
        FAdminEmptyState(
          title = strings.progressEmptyTitle,
          description = strings.progressEmptyBody,
          icon = Icons.Outlined.Timeline,
          actionLabel = strings.openHistoryAction,
          onAction = onOpenHistory,
        )
      }
    }
  }
}

/** Screen 11: Learning History */
@Composable
fun LearningHistoryScreen(
  history: List<LearningHistoryItem>,
  onOpenAttemptResult: (assessmentId: String, attemptId: Long) -> Unit = { _, _ -> },
  onOpenLesson: (lessonId: String) -> Unit = {},
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current
  val dateFormat = remember(lang) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, lang.javaLocale())
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.historyTitle,
        subtitle = strings.historySubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("learning_history_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
      if (history.isEmpty()) {
        item {
          FAdminEmptyState(
            title = strings.historyEmptyTitle,
            description = strings.historyEmptyBody,
            icon = Icons.Outlined.History,
          )
        }
      } else {
        item {
          SectionHeader(title = strings.dashboardRecentActivityTitle)
        }
        items(history, key = { it.id }) { entry ->
          val entryTitle = when (entry.kind) {
            HistoryItemKind.DAILY_PLAN -> entry.epochDay?.let { strings.historyDayLabel(it) } ?: entry.title
            HistoryItemKind.LESSON_PROGRESS -> localizedText(lang, entry.title, entry.titleFa)
            HistoryItemKind.ASSESSMENT_ATTEMPT -> localizedText(lang, entry.title, entry.titleFa)
          }
          val entryDetail = when (entry.kind) {
            HistoryItemKind.LESSON_PROGRESS -> {
              val st = entry.lessonStatus
              val pct = entry.progressPercent
              if (st != null && pct != null) "${statusLabel(st, strings)} ($pct%)" else entry.detail
            }
            HistoryItemKind.DAILY_PLAN -> {
              val done = entry.completedMinutes
              val target = entry.targetMinutes
              if (done != null && target != null) strings.historyMinutesFormat(done, target) else entry.detail
            }
            HistoryItemKind.ASSESSMENT_ATTEMPT -> {
              val attNum = entry.attemptNumber?.let { strings.assessmentAttemptNumberLabel(it) }
              if (attNum != null) "$attNum · ${entry.detail}" else entry.detail
            }
          }
          val clickAction: (() -> Unit)? = when (entry.kind) {
            HistoryItemKind.ASSESSMENT_ATTEMPT -> {
              if (entry.assessmentId != null && entry.attemptId != null) {
                { onOpenAttemptResult(entry.assessmentId, entry.attemptId) }
              } else null
            }
            HistoryItemKind.LESSON_PROGRESS -> {
              entry.lessonId?.let { targetId -> { onOpenLesson(targetId) } }
            }
            HistoryItemKind.DAILY_PLAN -> null
          }
          ObsidianCard(
            onClick = clickAction,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = entryTitle,
                  style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = dateFormat.format(Date(entry.timestampMillis)),
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.InkMuted,
                )
              }
              Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                if (entry.kind == HistoryItemKind.ASSESSMENT_ATTEMPT && entry.scorePercent != null) {
                  AttemptPassStatusPill(
                    passed = entry.assessmentPassed,
                    scorePercent = entry.scorePercent,
                  )
                } else {
                  StatusPill(text = entryDetail)
                }
                if (entry.isDeprecated) {
                  StatusPill(
                    text = strings.archivedLessonBadge,
                    accentColor = FAdminColors.AmberWarning,
                    containerColor = FAdminColors.AmberContainer,
                    modifier = Modifier.testTag("history_archived_badge_${entry.id}"),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
