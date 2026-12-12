package com.example.ui.screens.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.MetricTile
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.repository.BookmarkedLessonItem
import com.example.data.repository.HistoryItemKind
import com.example.data.repository.LearnerDashboardMetrics
import com.example.data.repository.LearningHistoryItem
import com.example.ui.screens.learning.localizedText
import com.example.ui.screens.learning.statusLabel
import com.example.ui.screens.study.AttemptPassStatusPill
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings
import java.util.Locale

/** Main Dashboard */
@Composable
fun DashboardScreen(
  metrics: LearnerDashboardMetrics,
  recentHistory: List<LearningHistoryItem>,
  bookmarkedLessons: List<BookmarkedLessonItem> = emptyList(),
  onOpenDailyLearning: () -> Unit,
  onOpenAssessments: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenReminders: () -> Unit,
  onOpenContentManagement: () -> Unit,
  onOpenCourses: () -> Unit,
  onContinueLesson: (String) -> Unit = { onOpenCourses() },
  onOpenBookmarkedLesson: (String) -> Unit = onContinueLesson,
  onOpenAttemptResult: (assessmentId: String, attemptId: Long) -> Unit = { _, _ -> onOpenAssessments() },
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("dashboard_screen"),
    contentPadding = PaddingValues(spacing.screenPadding),
    verticalArrangement = Arrangement.spacedBy(spacing.md),
  ) {
    // Academy Workspace Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(FAdminColors.IndigoContainer)
              .border(1.5.dp, FAdminColors.SapphireAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.School,
              contentDescription = strings.appName,
              tint = FAdminColors.SapphireAccent,
              modifier = Modifier.size(24.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings.dashboardHeaderTitle,
              style = MaterialTheme.typography.titleLarge,
              color = FAdminColors.InkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings.appSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = FAdminColors.SapphireAccent,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        StatusPill(
          text = strings.offlineBadge,
          accentColor = FAdminColors.EmeraldSuccess,
          containerColor = FAdminColors.EmeraldContainer,
        )
      }
    }

    // 2x2 Real Metrics Grid (calculated strictly from stored DB records)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
          val resolvedLevelLabel = metrics.currentLevelName?.let { name ->
            localizedText(lang, name, metrics.currentLevelNameFa.orEmpty())
          } ?: strings.dashboardLevelUnassigned
          MetricTile(
            label = strings.dashboardCurrentLevelLabel,
            value = resolvedLevelLabel,
            icon = Icons.Outlined.School,
            accentColor = FAdminColors.IndigoPrimary,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = strings.dashboardOverallProgressLabel,
            value = "${metrics.overallProgressPercent}%",
            icon = Icons.Outlined.Timeline,
            accentColor = FAdminColors.SapphireAccent,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
          MetricTile(
            label = strings.dashboardDailyTargetLabel,
            value = strings.dashboardDailyMinutesFormat(
              metrics.todayCompletedMinutes,
              metrics.todayTargetMinutes,
            ),
            icon = Icons.Outlined.CalendarToday,
            accentColor = FAdminColors.EmeraldSuccess,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = strings.dashboardStreakLabel,
            value = strings.dashboardStreakDaysFormat(metrics.streakDays),
            icon = Icons.Outlined.LocalFireDepartment,
            accentColor = FAdminColors.AmberWarning,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    // Continue Learning
    item {
      SectionHeader(title = strings.dashboardContinueTitle)
      Spacer(modifier = Modifier.height(8.dp))
      if (metrics.continueLessonId == null) {
        val allLessonsCompleted = metrics.totalCourses > 0 &&
          metrics.totalLessons > 0 &&
          metrics.completedLessons >= metrics.totalLessons
        SapphireAccentCard(
          modifier = Modifier.testTag(
            if (allLessonsCompleted) "dashboard_continue_all_done_card" else "dashboard_continue_empty_card"
          ),
          onClick = onOpenCourses,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = if (allLessonsCompleted) {
                Icons.Outlined.CheckCircleOutline
              } else {
                Icons.Outlined.PlayCircleOutline
              },
              contentDescription = null,
              tint = if (allLessonsCompleted) {
                FAdminColors.EmeraldSuccess
              } else {
                FAdminColors.SapphireAccent
              },
              modifier = Modifier.size(32.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (allLessonsCompleted) {
                  strings.dashboardContinueAllDoneTitle
                } else {
                  strings.dashboardContinueEmptyTitle
                },
                style = MaterialTheme.typography.titleMedium,
                color = FAdminColors.InkPrimary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = if (allLessonsCompleted) {
                  strings.dashboardContinueAllDoneBody
                } else {
                  strings.dashboardContinueEmptyBody
                },
                style = MaterialTheme.typography.bodySmall,
                color = FAdminColors.InkSecondary,
              )
            }
          }
        }
      } else {
        val activeLessonId = metrics.continueLessonId
        val primaryTitle = metrics.continueLessonTitle?.takeIf { it.isNotBlank() }
        val persianTitle = metrics.continueLessonTitleFa?.takeIf { it.isNotBlank() }
        val continueTitle = if (lang == AppLanguage.PERSIAN) {
          persianTitle ?: primaryTitle ?: activeLessonId
        } else {
          primaryTitle ?: persianTitle ?: activeLessonId
        }
        val actionDesc = if (metrics.continueLessonStatus == LessonProgressStatus.AVAILABLE) {
          strings.lessonOverviewStartReadingAction
        } else {
          strings.dashboardContinueResumeAction
        }
        SapphireAccentCard(
          modifier = Modifier.testTag("dashboard_continue_lesson_card"),
          onClick = { onContinueLesson(activeLessonId) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.PlayCircleOutline,
              contentDescription = actionDesc,
              tint = FAdminColors.SapphireAccent,
              modifier = Modifier.size(30.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = continueTitle,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                color = FAdminColors.InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(6.dp))
              LinearProgressIndicator(
                progress = { (metrics.continueLessonPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
                  .clip(RoundedCornerShape(3.dp))
                  .semantics {
                    contentDescription = strings.progressPercentContentDescription(metrics.continueLessonPercent)
                  },
                color = FAdminColors.SapphireAccent,
                trackColor = FAdminColors.CharcoalHigh,
              )
            }
            StatusPill(text = "${metrics.continueLessonPercent}%")
          }
        }
      }
    }

    // Bookmarked Lessons (displayed when the learner has saved bookmarks)
    if (bookmarkedLessons.isNotEmpty()) {
      item {
        SectionHeader(title = strings.bookmarksSectionTitle)
        Spacer(modifier = Modifier.height(8.dp))
        Column(
          modifier = Modifier.testTag("dashboard_bookmarks_section"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          bookmarkedLessons.take(3).forEach { item ->
            val title = localizedText(lang, item.title, item.titleFa)
            val chapter = localizedText(lang, item.chapterTitle, item.chapterTitleFa)
            ObsidianCard(
              modifier = Modifier.testTag("dashboard_bookmark_card_${item.lessonId}"),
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
                Column(modifier = Modifier.weight(1f)) {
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
                  StatusPill(text = "${item.completionPercent}%")
                  if (item.isDeprecated) {
                    StatusPill(
                      text = strings.archivedLessonBadge,
                      accentColor = FAdminColors.AmberWarning,
                      containerColor = FAdminColors.AmberContainer,
                      modifier = Modifier.testTag("dashboard_bookmark_archived_${item.lessonId}"),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // Quick Workspace Shortcuts
    item {
      SectionHeader(title = strings.dashboardQuickActionsTitle)
      Spacer(modifier = Modifier.height(8.dp))
      val fontScale = LocalDensity.current.fontScale
      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val useTwoByTwoGrid = maxWidth < 380.dp || fontScale > 1.25f
        if (useTwoByTwoGrid) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              QuickShortcutTile(
                label = strings.openDailyLearningAction,
                icon = Icons.Outlined.CalendarToday,
                onClick = onOpenDailyLearning,
                modifier = Modifier.weight(1f),
                testTag = "shortcut_daily_learning",
              )
              QuickShortcutTile(
                label = strings.openAssessmentsAction,
                icon = Icons.AutoMirrored.Outlined.Assignment,
                onClick = onOpenAssessments,
                modifier = Modifier.weight(1f),
                testTag = "shortcut_assessments",
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              QuickShortcutTile(
                label = strings.openHistoryAction,
                icon = Icons.Outlined.History,
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f),
                testTag = "shortcut_history",
              )
              QuickShortcutTile(
                label = strings.openContentManagerAction,
                icon = Icons.Outlined.FolderZip,
                onClick = onOpenContentManagement,
                modifier = Modifier.weight(1f),
                testTag = "shortcut_content",
              )
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            QuickShortcutTile(
              label = strings.openDailyLearningAction,
              icon = Icons.Outlined.CalendarToday,
              onClick = onOpenDailyLearning,
              modifier = Modifier.weight(1f),
              testTag = "shortcut_daily_learning",
            )
            QuickShortcutTile(
              label = strings.openAssessmentsAction,
              icon = Icons.AutoMirrored.Outlined.Assignment,
              onClick = onOpenAssessments,
              modifier = Modifier.weight(1f),
              testTag = "shortcut_assessments",
            )
            QuickShortcutTile(
              label = strings.openHistoryAction,
              icon = Icons.Outlined.History,
              onClick = onOpenHistory,
              modifier = Modifier.weight(1f),
              testTag = "shortcut_history",
            )
            QuickShortcutTile(
              label = strings.openContentManagerAction,
              icon = Icons.Outlined.FolderZip,
              onClick = onOpenContentManagement,
              modifier = Modifier.weight(1f),
              testTag = "shortcut_content",
            )
          }
        }
      }
    }

    // Today's Learning Activities
    item {
      SectionHeader(
        title = strings.dashboardTodayTitle,
        actionLabel = strings.openDailyLearningAction,
        onAction = onOpenDailyLearning,
      )
      Spacer(modifier = Modifier.height(8.dp))
      ObsidianCard {
        val ratio = if (metrics.todayTargetMinutes > 0) {
          (metrics.todayCompletedMinutes.toFloat() / metrics.todayTargetMinutes.toFloat())
            .coerceIn(0f, 1f)
        } else 0f
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.dashboardDailyMinutesFormat(
              metrics.todayCompletedMinutes,
              metrics.todayTargetMinutes,
            ),
            style = MaterialTheme.typography.titleSmall,
            color = FAdminColors.InkPrimary,
          )
          StatusPill(text = "${(ratio * 100).toInt()}%")
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { ratio },
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .semantics {
              contentDescription = strings.progressPercentContentDescription((ratio * 100).toInt())
            },
          color = FAdminColors.SapphireAccent,
          trackColor = FAdminColors.CharcoalHigh,
        )
        Spacer(modifier = Modifier.height(10.dp))
        val hasInstalledOrTodayActivity = metrics.totalCourses > 0 ||
          metrics.todayCompletedMinutes > 0 ||
          metrics.todayCompletedLessons > 0
        Text(
          text = if (hasInstalledOrTodayActivity) {
            strings.dashboardTodayActiveBody(
              metrics.todayCompletedLessons,
              metrics.todayTargetLessons,
            )
          } else {
            strings.dashboardTodayEmptyBody
          },
          style = MaterialTheme.typography.bodySmall,
          color = FAdminColors.InkSecondary,
        )
      }
    }

    // Recent Assessment Results
    item {
      SectionHeader(
        title = strings.dashboardAssessmentsTitle,
        actionLabel = strings.openAssessmentsAction,
        onAction = onOpenAssessments,
      )
      Spacer(modifier = Modifier.height(8.dp))
      if (metrics.recentAttempts.isEmpty()) {
        FAdminEmptyState(
          title = strings.assessmentsAttemptsEmptyTitle,
          description = strings.dashboardAssessmentsEmptyBody,
          icon = Icons.AutoMirrored.Outlined.Assignment,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val summaries = metrics.recentAttemptSummaries.ifEmpty {
            metrics.recentAttempts.map { attempt ->
              com.example.data.repository.RecentAssessmentAttemptSummary(
                attempt = attempt,
                assessmentTitle = attempt.assessmentId,
                assessmentTitleFa = "",
                assessmentTypeKey = attempt.assessmentType,
              )
            }
          }
          summaries.forEach { summary ->
            val attempt = summary.attempt
            val title = localizedText(lang, summary.assessmentTitle, summary.assessmentTitleFa)
            ObsidianCard(
              modifier = Modifier.testTag("dashboard_attempt_card_${attempt.attemptId}"),
              onClick = { onOpenAttemptResult(attempt.assessmentId, attempt.attemptId) },
              contentPadding = 12.dp,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = strings.assessmentAttemptNumberLabel(attempt.attemptNumber),
                    style = MaterialTheme.typography.labelSmall,
                    color = FAdminColors.InkMuted,
                  )
                }
                AttemptPassStatusPill(
                  passed = attempt.passed,
                  scorePercent = attempt.scorePercent,
                )
              }
            }
          }
        }
      }
    }

    // Upcoming Reminders
    item {
      SectionHeader(
        title = strings.dashboardRemindersTitle,
        actionLabel = strings.remindersAddAction,
        onAction = onOpenReminders,
      )
      Spacer(modifier = Modifier.height(8.dp))
      if (metrics.upcomingReminders.isEmpty()) {
        FAdminEmptyState(
          title = strings.remindersEmptyTitle,
          description = strings.dashboardRemindersEmptyBody,
          icon = Icons.Outlined.NotificationsActive,
          actionLabel = strings.remindersAddAction,
          onAction = onOpenReminders,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          metrics.upcomingReminders.forEach { reminder ->
            ObsidianCard(onClick = onOpenReminders, contentPadding = 12.dp) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = reminder.title,
                  style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                )
                StatusPill(
                  text = String.format(
                    Locale.US,
                    "%02d:%02d",
                    reminder.hourOfDay,
                    reminder.minuteOfHour,
                  )
                )
              }
            }
          }
        }
      }
    }

    // Recent Activity
    item {
      SectionHeader(
        title = strings.dashboardRecentActivityTitle,
        actionLabel = strings.openHistoryAction,
        onAction = onOpenHistory,
      )
      Spacer(modifier = Modifier.height(8.dp))
      if (recentHistory.isEmpty()) {
        FAdminEmptyState(
          title = strings.historyEmptyTitle,
          description = strings.dashboardRecentActivityEmptyBody,
          icon = Icons.Outlined.AutoAwesomeMotion,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          recentHistory.take(3).forEach { entry ->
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
            val entryClick: (() -> Unit)? = when (entry.kind) {
              HistoryItemKind.ASSESSMENT_ATTEMPT -> {
                if (entry.assessmentId != null && entry.attemptId != null) {
                  { onOpenAttemptResult(entry.assessmentId, entry.attemptId) }
                } else null
              }
              HistoryItemKind.LESSON_PROGRESS -> {
                entry.lessonId?.let { targetId -> { onContinueLesson(targetId) } }
              }
              HistoryItemKind.DAILY_PLAN -> {
                { onOpenDailyLearning() }
              }
            }
            ObsidianCard(
              onClick = entryClick,
              contentPadding = 12.dp,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = entryTitle,
                  style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkPrimary,
                  modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Column(
                  horizontalAlignment = Alignment.End,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = entryDetail,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkSecondary,
                  )
                  if (entry.isDeprecated) {
                    StatusPill(
                      text = strings.archivedLessonBadge,
                      accentColor = FAdminColors.AmberWarning,
                      containerColor = FAdminColors.AmberContainer,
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
}

@Composable
private fun QuickShortcutTile(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String,
) {
  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.medium,
    color = FAdminColors.GraphiteSurface,
    border = BorderStroke(1.dp, FAdminColors.SlateBorderSubtle),
    modifier = modifier
      .heightIn(min = 80.dp)
      .testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = FAdminColors.SapphireAccent,
        modifier = Modifier.size(22.dp),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = FAdminColors.InkPrimary,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
