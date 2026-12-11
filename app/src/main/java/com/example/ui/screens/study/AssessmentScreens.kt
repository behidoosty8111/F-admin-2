package com.example.ui.screens.study

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.FAdminLoadingState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.MetricTile
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SecondaryCharcoalButton
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.core.localization.FAdminStrings
import com.example.data.curriculum.LinkedAssessmentSummary
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.repository.AssessmentAccessBlocker
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.AssessmentStartOutcome
import com.example.data.repository.AssessmentSubmitOutcome
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.assessment.AssessmentType
import com.example.domain.assessment.AssessmentValidationIssue
import com.example.domain.assessment.QuestionDifficulty
import com.example.ui.screens.learning.localizedText
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings
import com.example.ui.viewmodel.AssessmentActionUiState
import java.text.DateFormat
import java.util.Date

internal fun assessmentTypeLabel(type: AssessmentType?, strings: FAdminStrings): String =
  when (type) {
    AssessmentType.LESSON_ASSESSMENT -> strings.assessmentTypeLesson
    AssessmentType.CHAPTER_EXAM -> strings.assessmentTypeChapter
    null -> strings.assessmentTypeUnknown
  }

internal fun difficultyLabel(difficulty: QuestionDifficulty, strings: FAdminStrings): String =
  when (difficulty) {
    QuestionDifficulty.EASY -> strings.difficultyEasy
    QuestionDifficulty.MEDIUM -> strings.difficultyMedium
    QuestionDifficulty.DIFFICULT -> strings.difficultyDifficult
    QuestionDifficulty.CHALLENGING -> strings.difficultyChallenging
  }

internal fun feedbackModeLabel(mode: AssessmentFeedbackMode?, strings: FAdminStrings): String =
  when (mode) {
    AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION -> strings.feedbackModeExam
    AssessmentFeedbackMode.PRACTICE_IMMEDIATE, null -> strings.feedbackModePractice
  }

internal fun formatAssessmentDuration(durationSeconds: Long, strings: FAdminStrings): String {
  val safe = durationSeconds.coerceAtLeast(0L)
  val mins = (safe / 60L).toInt()
  val secs = (safe % 60L).toInt()
  return strings.assessmentDurationFormat(mins, secs)
}

@Composable
internal fun AttemptPassStatusPill(
  passed: Boolean?,
  scorePercent: Int,
  modifier: Modifier = Modifier,
) {
  val strings = LocalFAdminStrings.current
  val (accent, container, label) = when (passed) {
    true -> Triple(FAdminColors.EmeraldSuccess, FAdminColors.EmeraldContainer, "$scorePercent% · ${strings.assessmentStatusPassed}")
    false -> Triple(FAdminColors.AmberWarning, FAdminColors.AmberContainer, "$scorePercent% · ${strings.assessmentStatusNeedsReview}")
    null -> Triple(FAdminColors.SapphireAccent, FAdminColors.SapphireContainer, "$scorePercent%")
  }
  StatusPill(
    text = label,
    accentColor = accent,
    containerColor = container,
    modifier = modifier,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LinkedAssessmentCard(
  summary: LinkedAssessmentSummary,
  onClick: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalFAdminStrings.current
  val lang = LocalAppLanguage.current
  val title = localizedText(lang, summary.title, summary.titleFa)

  ObsidianCard(
    modifier = modifier.testTag("linked_assessment_card_${summary.assessmentId}"),
    onClick = { onClick(summary.assessmentId) },
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = when {
      summary.isLocked -> FAdminColors.SlateBorderSubtle
      !summary.isValid -> FAdminColors.CrimsonError.copy(alpha = 0.45f)
      else -> FAdminColors.SapphireAccent.copy(alpha = 0.45f)
    },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (summary.isLocked) Icons.Outlined.Lock else Icons.AutoMirrored.Outlined.Assignment,
          contentDescription = title,
          tint = if (summary.isLocked) FAdminColors.InkMuted else FAdminColors.SapphireAccent,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkPrimary,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "${assessmentTypeLabel(summary.assessmentType, strings)} · ${strings.assessmentQuestionCountLabel(summary.questionCount)}",
            style = MaterialTheme.typography.labelSmall,
            color = FAdminColors.InkSecondary,
          )
        }
      }

      when {
        summary.isLocked -> StatusPill(
          text = strings.assessmentsLockedBadge,
          accentColor = FAdminColors.InkMuted,
          containerColor = FAdminColors.CharcoalContainer,
        )
        !summary.isValid -> StatusPill(
          text = strings.assessmentsInvalidBadge,
          accentColor = FAdminColors.CrimsonError,
          containerColor = FAdminColors.CrimsonContainer,
        )
        summary.hasActiveSession -> StatusPill(
          text = strings.assessmentsResumeBadge,
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
        )
        summary.latestAttemptScorePercent != null -> AttemptPassStatusPill(
          passed = summary.latestAttemptPassed,
          scorePercent = summary.latestAttemptScorePercent,
        )
      }
    }

    if (summary.attemptCount > 0 || summary.feedbackMode != null) {
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        summary.feedbackMode?.let {
          StatusPill(text = feedbackModeLabel(it, strings))
        }
        if (summary.attemptCount > 0) {
          StatusPill(text = strings.assessmentsAttemptCountLabel(summary.attemptCount))
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentIntroScreen(
  detailState: AssessmentDetailState,
  actionState: AssessmentActionUiState,
  onClearStartOutcome: () -> Unit,
  onStartOrResume: (String) -> Unit,
  onDiscardSession: (String) -> Unit,
  onNavigateToPlayer: (String) -> Unit,
  onOpenAttemptResult: (assessmentId: String, attemptId: Long) -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current
  val dateFormat = remember(lang) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, lang.javaLocale())
  }

  LaunchedEffect(actionState.lastStartOutcome) {
    val outcome = actionState.lastStartOutcome ?: return@LaunchedEffect
    if (outcome is AssessmentStartOutcome.Ready) {
      onClearStartOutcome()
      onNavigateToPlayer(outcome.assessmentId)
    }
  }

  val successData = (detailState as? AssessmentDetailState.Success)?.data
  val topTitle = successData?.catalogItem?.assessment?.let {
    localizedText(lang, it.title, it.titleFa)
  } ?: strings.assessmentsTitle

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = topTitle,
        subtitle = successData?.catalogItem?.assessmentType?.let { assessmentTypeLabel(it, strings) },
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("assessment_intro_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (detailState) {
        is AssessmentDetailState.Loading -> item { FAdminLoadingState() }
        is AssessmentDetailState.Missing,
        is AssessmentDetailState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.assessmentMissingTitle,
              description = strings.assessmentMissingBody,
              icon = Icons.AutoMirrored.Outlined.Assignment,
            )
          }
        }
        is AssessmentDetailState.Success -> {
          val item = detailState.data.catalogItem
          val assessment = item.assessment
          val title = localizedText(lang, assessment.title, assessment.titleFa)
          val description = localizedText(lang, assessment.description, assessment.descriptionFa)
          val breadcrumb = listOfNotNull(
            item.courseTitle?.let { localizedText(lang, it, item.courseTitleFa.orEmpty()) },
            item.levelTitle?.let { localizedText(lang, it, item.levelTitleFa.orEmpty()) },
            item.moduleTitle?.let { localizedText(lang, it, item.moduleTitleFa.orEmpty()) },
            item.chapterTitle?.let { localizedText(lang, it, item.chapterTitleFa.orEmpty()) },
            item.lessonTitle?.let { localizedText(lang, it, item.lessonTitleFa.orEmpty()) },
          ).filter { it.isNotBlank() }.joinToString(" › ")

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("assessment_intro_header"),
            ) {
              if (breadcrumb.isNotBlank()) {
                Text(
                  text = breadcrumb,
                  style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.SapphireAccent,
                )
                Spacer(modifier = Modifier.height(8.dp))
              }
              Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Content),
                color = FAdminColors.InkPrimary,
              )
              if (description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = description,
                  style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkSecondary,
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = assessmentTypeLabel(item.assessmentType, strings))
                item.feedbackMode?.let { mode ->
                  StatusPill(text = feedbackModeLabel(mode, strings))
                }
                StatusPill(text = strings.assessmentVersionLabel(assessment.assessmentVersion))
              }
            }
          }

          if (item.isLocked) {
            item {
              LockedAssessmentCard(
                isChapterExam = item.assessmentType == AssessmentType.CHAPTER_EXAM,
                testTag = "assessment_locked_card",
              )
            }
          } else if (!item.validation.isValid) {
            item {
              ValidationDiagnosticCard(
                issues = item.validation.issues,
                lang = lang,
                testTag = "assessment_validation_error_card",
              )
            }
          } else {
            val expectedDistribution = item.assessmentType?.requiredDifficultyCounts.orEmpty()
            val mode = item.feedbackMode ?: AssessmentFeedbackMode.PRACTICE_IMMEDIATE
            val hasResumeSession = detailState.data.activeSessionState != null

            item {
              ObsidianCard(
                modifier = Modifier.testTag("assessment_blueprint_card"),
              ) {
                SectionHeader(title = strings.assessmentIntroOverviewTitle)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = strings.assessmentQuestionCountLabel(item.validation.validatedQuestions.size),
                  style = MaterialTheme.typography.titleMedium,
                  color = FAdminColors.InkPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = if (mode == AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION) {
                    strings.feedbackModeExamDesc
                  } else {
                    strings.feedbackModePracticeDesc
                  },
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = strings.assessmentDifficultyMixTitle,
                  style = MaterialTheme.typography.labelMedium,
                  color = FAdminColors.SapphireAccent,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  QuestionDifficulty.entries.forEach { diff ->
                    val count = item.validation.actualDifficultyCounts[diff]
                      ?: expectedDistribution[diff]
                      ?: 0
                    StatusPill(
                      text = strings.assessmentDifficultyMixItem(difficultyLabel(diff, strings), count),
                    )
                  }
                }
                Spacer(modifier = Modifier.height(12.dp))
                val threshold = assessment.passingScorePercent?.takeIf {
                  assessment.isPassingThresholdApproved && it in 1..100
                }
                Text(
                  text = if (threshold != null) {
                    strings.assessmentPassingRuleApproved(threshold)
                  } else {
                    strings.assessmentPassingRuleUnapproved
                  },
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkMuted,
                )
                Spacer(modifier = Modifier.height(16.dp))
                PrimarySapphireButton(
                  text = if (hasResumeSession) strings.assessmentResumeAction else strings.assessmentStartAction,
                  onClick = { onStartOrResume(assessment.assessmentId) },
                  enabled = !actionState.isStarting,
                  icon = Icons.Outlined.PlayCircleOutline,
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "assessment_start_btn",
                )
                if (hasResumeSession) {
                  Spacer(modifier = Modifier.height(8.dp))
                  SecondaryCharcoalButton(
                    text = strings.assessmentDiscardSessionAction,
                    onClick = { onDiscardSession(assessment.assessmentId) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "assessment_discard_session_btn",
                  )
                }
              }
            }
          }

          val startOutcome = actionState.lastStartOutcome
          if (startOutcome is AssessmentStartOutcome.Blocked) {
            item {
              ValidationDiagnosticCard(
                issues = startOutcome.issues,
                lang = lang,
                testTag = "assessment_start_blocked_card",
              )
            }
          }

          if (detailState.data.attempts.isNotEmpty()) {
            item {
              SectionHeader(title = strings.assessmentPastAttemptsTitle)
            }
            items(detailState.data.attempts, key = { it.attemptId }) { attempt ->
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentPlayerScreen(
  detailState: AssessmentDetailState,
  actionState: AssessmentActionUiState,
  onEnsureSessionStarted: (String) -> Unit,
  onSelectAnswer: (assessmentId: String, questionId: String, optionId: String) -> Unit,
  onNavigateQuestion: (assessmentId: String, index: Int) -> Unit,
  onRevealPracticeFeedback: (assessmentId: String, questionId: String) -> Unit,
  onSubmitAssessment: (String) -> Unit,
  onDiscardSession: (String) -> Unit,
  onClearSubmitOutcome: () -> Unit,
  onNavigateToResult: (assessmentId: String, attemptId: Long) -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  var showNavigatorDialog by rememberSaveable { mutableStateOf(false) }
  var showSubmitConfirmDialog by rememberSaveable { mutableStateOf(false) }
  var showExitDialog by rememberSaveable { mutableStateOf(false) }

  val successData = (detailState as? AssessmentDetailState.Success)?.data
  val item = successData?.catalogItem
  val sessionState = successData?.activeSessionState
  val assessmentId = item?.assessment?.assessmentId
  var hasNavigatedToResult by rememberSaveable(assessmentId) { mutableStateOf(false) }

  LaunchedEffect(
    assessmentId,
    item?.isLocked,
    item?.validation?.isValid,
    sessionState?.session?.pendingSubmissionKey,
    actionState.isSubmitting,
    actionState.lastSubmitOutcome,
    hasNavigatedToResult,
  ) {
    if (assessmentId != null &&
      item.validation.isValid &&
      !item.isLocked &&
      sessionState == null &&
      !actionState.isSubmitting &&
      actionState.lastSubmitOutcome == null &&
      !hasNavigatedToResult
    ) {
      onEnsureSessionStarted(assessmentId)
    }
  }

  LaunchedEffect(actionState.lastSubmitOutcome) {
    val outcome = actionState.lastSubmitOutcome ?: return@LaunchedEffect
    if (outcome is AssessmentSubmitOutcome.Submitted) {
      hasNavigatedToResult = true
      onClearSubmitOutcome()
      onNavigateToResult(outcome.assessmentId, outcome.attemptId)
    }
  }

  BackHandler(enabled = sessionState != null && !showSubmitConfirmDialog && !showNavigatorDialog) {
    if (showExitDialog) {
      showExitDialog = false
    } else {
      showExitDialog = true
    }
  }

  val topTitle = item?.assessment?.let { localizedText(lang, it.title, it.titleFa) }
    ?: strings.assessmentsTitle

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = topTitle,
        subtitle = item?.feedbackMode?.let { feedbackModeLabel(it, strings) },
        onBack = {
          if (sessionState != null) {
            showExitDialog = true
          } else {
            onBack()
          }
        },
        actions = {
          if (sessionState != null) {
            IconButton(
              onClick = { showNavigatorDialog = true },
              modifier = Modifier
                .size(48.dp)
                .testTag("assessment_navigator_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Apps,
                contentDescription = strings.assessmentNavigatorAction,
                tint = FAdminColors.SapphireAccent,
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("assessment_player_screen"),
    ) {
      when (detailState) {
        is AssessmentDetailState.Loading -> FAdminLoadingState()
        is AssessmentDetailState.Missing,
        is AssessmentDetailState.Error -> {
          Column(modifier = Modifier.padding(spacing.screenPadding)) {
            FAdminEmptyState(
              title = strings.assessmentMissingTitle,
              description = strings.assessmentMissingBody,
              icon = Icons.AutoMirrored.Outlined.Assignment,
            )
          }
        }
        is AssessmentDetailState.Success -> {
          val catalogItem = detailState.data.catalogItem
          when {
            catalogItem.isLocked -> {
              Column(modifier = Modifier.padding(spacing.screenPadding)) {
                LockedAssessmentCard(
                  isChapterExam = catalogItem.assessmentType == AssessmentType.CHAPTER_EXAM,
                  testTag = "assessment_player_locked_card",
                )
              }
            }
            !catalogItem.validation.isValid -> {
              Column(modifier = Modifier.padding(spacing.screenPadding)) {
                ValidationDiagnosticCard(
                  issues = catalogItem.validation.issues,
                  lang = lang,
                  testTag = "assessment_player_invalid_card",
                )
              }
            }
            sessionState == null -> {
              FAdminLoadingState()
            }
            else -> {
              val questions = sessionState.orderedQuestions
              val currentIndex = sessionState.currentQuestionIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
              val activeQuestion = questions.getOrNull(currentIndex)
              val isPracticeMode = catalogItem.feedbackMode == AssessmentFeedbackMode.PRACTICE_IMMEDIATE

              if (activeQuestion == null) {
                FAdminEmptyState(
                  title = strings.assessmentValidationFailedTitle,
                  description = strings.assessmentValidationFailedBody,
                  icon = Icons.Outlined.ErrorOutline,
                )
              } else {
                val totalQuestions = questions.size
                val answeredCount = sessionState.answeredCount
                val unansweredCount = sessionState.unansweredCount
                val scrollState = rememberScrollState()

                Column(modifier = Modifier.fillMaxSize()) {
                  // Sticky Assessment Progress Bar
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .background(FAdminColors.ObsidianElevated)
                      .padding(horizontal = 16.dp, vertical = 10.dp)
                      .testTag("assessment_player_progress_bar"),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = strings.assessmentQuestionProgressLabel(currentIndex + 1, totalQuestions),
                        style = MaterialTheme.typography.titleSmall,
                        color = FAdminColors.InkPrimary,
                        modifier = Modifier
                          .weight(1f)
                          .padding(end = 8.dp),
                      )
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        StatusPill(
                          text = strings.assessmentAnsweredCountLabel(answeredCount, totalQuestions),
                          accentColor = FAdminColors.SapphireAccent,
                          containerColor = FAdminColors.SapphireContainer,
                        )
                        if (isPracticeMode) {
                          val checkedQuestions = questions.filter { it.isFeedbackRevealed }
                          if (checkedQuestions.isNotEmpty()) {
                            val checkedCorrect = checkedQuestions.count {
                              it.selectedOptionId == it.correctOptionId
                            }
                            StatusPill(
                              text = strings.assessmentCurrentScoreLabel(checkedCorrect, checkedQuestions.size),
                              accentColor = FAdminColors.EmeraldSuccess,
                              containerColor = FAdminColors.EmeraldContainer,
                              modifier = Modifier.testTag("assessment_practice_score_pill"),
                            )
                          }
                        }
                      }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val questionProgressRatio = if (totalQuestions > 0) {
                      ((currentIndex + 1).toFloat() / totalQuestions.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                      progress = { questionProgressRatio },
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .semantics {
                          contentDescription = strings.progressPercentContentDescription((questionProgressRatio * 100).toInt())
                        },
                      color = FAdminColors.SapphireAccent,
                      trackColor = FAdminColors.CharcoalHigh,
                    )
                  }

                  // Question Body
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .verticalScroll(scrollState)
                      .padding(spacing.screenPadding),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                  ) {
                    val promptText = localizedText(
                      lang,
                      activeQuestion.question.prompt,
                      activeQuestion.question.promptFa,
                    )
                    val scenarioText = localizedText(
                      lang,
                      activeQuestion.question.scenarioText,
                      activeQuestion.question.scenarioTextFa,
                    )

                    if (scenarioText.isNotBlank()) {
                      ObsidianCard(
                        modifier = Modifier.testTag("assessment_scenario_card"),
                        containerColor = FAdminColors.SapphireContainer.copy(alpha = 0.55f),
                        borderColor = FAdminColors.SapphireAccent.copy(alpha = 0.45f),
                      ) {
                        Text(
                          text = strings.assessmentScenarioLabel,
                          style = MaterialTheme.typography.labelMedium,
                          color = FAdminColors.SapphireAccent,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                          text = scenarioText,
                          style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                          color = FAdminColors.InkPrimary,
                        )
                      }
                    }

                    SapphireAccentCard(
                      modifier = Modifier.testTag("assessment_question_card"),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        StatusPill(text = difficultyLabel(activeQuestion.difficulty, strings))
                        StatusPill(
                          text = if (activeQuestion.selectedOptionId != null) {
                            strings.assessmentAnsweredBadge
                          } else {
                            strings.assessmentUnansweredBadge
                          },
                          accentColor = if (activeQuestion.selectedOptionId != null) {
                            FAdminColors.EmeraldSuccess
                          } else {
                            FAdminColors.InkMuted
                          },
                          containerColor = if (activeQuestion.selectedOptionId != null) {
                            FAdminColors.EmeraldContainer
                          } else {
                            FAdminColors.CharcoalContainer
                          },
                        )
                      }
                      Spacer(modifier = Modifier.height(10.dp))
                      Text(
                        text = promptText,
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                        color = FAdminColors.InkPrimary,
                      )
                    }

                    // Four Answer Options
                    val showRevealedPractice = isPracticeMode && activeQuestion.isFeedbackRevealed
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      activeQuestion.orderedOptions.forEachIndexed { optIdx, option ->
                        val isSelected = activeQuestion.selectedOptionId == option.optionId
                        val isCorrectOption = option.optionId == activeQuestion.correctOptionId
                        val optionLabel = localizedText(lang, option.label, option.labelFa)
                        val optionLetter = optionPrefix(optIdx, lang)

                        val bgColor = when {
                          showRevealedPractice && isCorrectOption -> FAdminColors.EmeraldContainer.copy(alpha = 0.7f)
                          showRevealedPractice && isSelected && !isCorrectOption -> FAdminColors.CrimsonContainer.copy(alpha = 0.75f)
                          isSelected -> FAdminColors.IndigoContainer.copy(alpha = 0.78f)
                          else -> FAdminColors.GraphiteSurface
                        }
                        val borderColor = when {
                          showRevealedPractice && isCorrectOption -> FAdminColors.EmeraldSuccess
                          showRevealedPractice && isSelected && !isCorrectOption -> FAdminColors.CrimsonError
                          isSelected -> FAdminColors.SapphireAccent
                          else -> FAdminColors.SlateBorder
                        }

                        Surface(
                          shape = MaterialTheme.shapes.medium,
                          color = bgColor,
                          border = BorderStroke(1.5.dp, borderColor),
                          modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .semantics(mergeDescendants = true) {
                              role = Role.RadioButton
                              selected = isSelected
                            }
                            .clickable(enabled = !showRevealedPractice && !actionState.isSubmitting) {
                              onSelectAnswer(
                                catalogItem.assessment.assessmentId,
                                activeQuestion.question.questionId,
                                option.optionId,
                              )
                            }
                            .testTag("assessment_option_${option.optionId}"),
                        ) {
                          Row(
                            modifier = Modifier
                              .fillMaxWidth()
                              .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                          ) {
                            Box(
                              modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                  if (isSelected) FAdminColors.SapphireAccent else FAdminColors.CharcoalHigh
                                ),
                              contentAlignment = Alignment.Center,
                            ) {
                              Text(
                                text = optionLetter,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) FAdminColors.ObsidianDeep else FAdminColors.InkPrimary,
                              )
                            }
                            Text(
                              text = optionLabel,
                              style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                              color = FAdminColors.InkPrimary,
                              modifier = Modifier.weight(1f),
                            )
                            if (showRevealedPractice && isCorrectOption) {
                              Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = strings.assessmentCorrectFeedbackTitle,
                                tint = FAdminColors.EmeraldSuccess,
                                modifier = Modifier.size(20.dp),
                              )
                            } else if (showRevealedPractice && isSelected && !isCorrectOption) {
                              Icon(
                                imageVector = Icons.Outlined.HighlightOff,
                                contentDescription = strings.assessmentIncorrectFeedbackTitle,
                                tint = FAdminColors.CrimsonError,
                                modifier = Modifier.size(20.dp),
                              )
                            }
                          }
                        }
                      }
                    }

                    // Practice Mode Check Answer & Immediate Feedback (NEVER shown in Formal Exam mode)
                    if (isPracticeMode) {
                      if (!activeQuestion.isFeedbackRevealed) {
                        SecondaryCharcoalButton(
                          text = strings.assessmentCheckAnswerAction,
                          onClick = {
                            onRevealPracticeFeedback(
                              catalogItem.assessment.assessmentId,
                              activeQuestion.question.questionId,
                            )
                          },
                          enabled = activeQuestion.selectedOptionId != null && !actionState.isSubmitting,
                          icon = Icons.Outlined.CheckCircle,
                          modifier = Modifier.fillMaxWidth(),
                          testTag = "assessment_check_answer_btn",
                        )
                      } else {
                        val isUserCorrect = activeQuestion.selectedOptionId == activeQuestion.correctOptionId
                        val correctOption = activeQuestion.orderedOptions.firstOrNull {
                          it.optionId == activeQuestion.correctOptionId
                        }
                        val correctText = correctOption?.let { localizedText(lang, it.label, it.labelFa) }.orEmpty()
                        val explanationText = localizedText(
                          lang,
                          activeQuestion.question.explanation,
                          activeQuestion.question.explanationFa,
                        )

                        ObsidianCard(
                          modifier = Modifier.testTag("assessment_practice_feedback_card"),
                          containerColor = if (isUserCorrect) {
                            FAdminColors.EmeraldContainer.copy(alpha = 0.55f)
                          } else {
                            FAdminColors.CrimsonContainer.copy(alpha = 0.55f)
                          },
                          borderColor = if (isUserCorrect) FAdminColors.EmeraldSuccess else FAdminColors.CrimsonError,
                        ) {
                          Text(
                            text = if (isUserCorrect) {
                              strings.assessmentCorrectFeedbackTitle
                            } else {
                              strings.assessmentIncorrectFeedbackTitle
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isUserCorrect) FAdminColors.EmeraldSuccess else FAdminColors.CrimsonError,
                          )
                          if (correctText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                              text = "${strings.assessmentCorrectAnswerLabel}: $correctText",
                              style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                              color = FAdminColors.InkPrimary,
                            )
                          }
                          if (explanationText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                              text = "${strings.assessmentExplanationLabel}: $explanationText",
                              style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                              color = FAdminColors.InkSecondary,
                            )
                          }
                        }
                      }
                    }

                    val submitOutcome = actionState.lastSubmitOutcome
                    if (submitOutcome is AssessmentSubmitOutcome.Blocked) {
                      ValidationDiagnosticCard(
                        issues = submitOutcome.issues,
                        lang = lang,
                        testTag = "assessment_submit_blocked_card",
                      )
                    }
                  }

                  // Sticky Bottom Navigation & Submit Controls
                  Surface(
                    color = FAdminColors.ObsidianElevated,
                    border = BorderStroke(1.dp, FAdminColors.SlateBorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        SecondaryCharcoalButton(
                          text = strings.assessmentPreviousQuestionAction,
                          onClick = {
                            onNavigateQuestion(catalogItem.assessment.assessmentId, currentIndex - 1)
                          },
                          enabled = currentIndex > 0 && !actionState.isSubmitting,
                          icon = Icons.AutoMirrored.Outlined.ArrowBack,
                          modifier = Modifier.weight(1f),
                          testTag = "assessment_prev_btn",
                        )

                        if (currentIndex < totalQuestions - 1) {
                          PrimarySapphireButton(
                            text = strings.assessmentNextQuestionAction,
                            onClick = {
                              onNavigateQuestion(catalogItem.assessment.assessmentId, currentIndex + 1)
                            },
                            enabled = !actionState.isSubmitting,
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                            modifier = Modifier.weight(1f),
                            testTag = "assessment_next_btn",
                          )
                        } else {
                          PrimarySapphireButton(
                            text = if (actionState.isSubmitting) {
                              strings.assessmentSubmittingLabel
                            } else {
                              strings.assessmentSubmitAction
                            },
                            onClick = { showSubmitConfirmDialog = true },
                            enabled = !actionState.isSubmitting,
                            icon = Icons.Outlined.CheckCircle,
                            modifier = Modifier.weight(1f),
                            testTag = "assessment_submit_btn",
                          )
                        }
                      }

                      if (currentIndex < totalQuestions - 1) {
                        SecondaryCharcoalButton(
                          text = if (actionState.isSubmitting) {
                            strings.assessmentSubmittingLabel
                          } else {
                            "${strings.assessmentSubmitAction} (${strings.assessmentAnsweredCountLabel(answeredCount, totalQuestions)})"
                          },
                          onClick = { showSubmitConfirmDialog = true },
                          enabled = !actionState.isSubmitting,
                          modifier = Modifier.fillMaxWidth(),
                          testTag = "assessment_submit_btn",
                        )
                      }
                    }
                  }
                }

                if (showNavigatorDialog) {
                  AlertDialog(
                    onDismissRequest = { showNavigatorDialog = false },
                    containerColor = FAdminColors.GraphiteSurface,
                    titleContentColor = FAdminColors.InkPrimary,
                    modifier = Modifier.testTag("assessment_navigator_dialog"),
                    title = { Text(strings.assessmentNavigatorTitle) },
                    text = {
                      Column(
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(max = 360.dp)
                          .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Text(
                          text = "${strings.assessmentAnsweredCountLabel(answeredCount, totalQuestions)} · ${strings.assessmentUnansweredCountLabel(unansweredCount)}",
                          style = MaterialTheme.typography.bodySmall,
                          color = FAdminColors.InkSecondary,
                        )
                        FlowRow(
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                          verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          questions.forEach { q ->
                            val isCurrent = q.index == currentIndex
                            val isAnswered = q.selectedOptionId != null
                            val bg = when {
                              isPracticeMode && q.isFeedbackRevealed && q.selectedOptionId == q.correctOptionId ->
                                FAdminColors.EmeraldContainer
                              isPracticeMode && q.isFeedbackRevealed ->
                                FAdminColors.CrimsonContainer
                              isAnswered -> FAdminColors.SapphireContainer
                              else -> FAdminColors.CharcoalContainer
                            }
                            val border = if (isCurrent) {
                              FAdminColors.SapphireAccent
                            } else if (isAnswered) {
                              FAdminColors.IndigoPrimary.copy(alpha = 0.55f)
                            } else {
                              FAdminColors.SlateBorder
                            }
                            Surface(
                              shape = RoundedCornerShape(10.dp),
                              color = bg,
                              border = BorderStroke(if (isCurrent) 2.dp else 1.dp, border),
                              modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                  showNavigatorDialog = false
                                  onNavigateQuestion(catalogItem.assessment.assessmentId, q.index)
                                }
                                .testTag("assessment_nav_item_${q.index}"),
                            ) {
                              Box(contentAlignment = Alignment.Center) {
                                Text(
                                  text = "${q.index + 1}",
                                  style = MaterialTheme.typography.labelLarge,
                                  color = FAdminColors.InkPrimary,
                                )
                              }
                            }
                          }
                        }
                      }
                    },
                    confirmButton = {
                      TextButton(onClick = { showNavigatorDialog = false }) {
                        Text(strings.readerCloseAction, color = FAdminColors.SapphireAccent)
                      }
                    },
                  )
                }

                if (showSubmitConfirmDialog) {
                  val hasUnanswered = unansweredCount > 0
                  AlertDialog(
                    onDismissRequest = { showSubmitConfirmDialog = false },
                    containerColor = FAdminColors.GraphiteSurface,
                    titleContentColor = FAdminColors.InkPrimary,
                    textContentColor = FAdminColors.InkSecondary,
                    modifier = Modifier.testTag(
                      if (hasUnanswered) "assessment_incomplete_dialog" else "assessment_final_submit_dialog"
                    ),
                    title = {
                      Text(
                        if (hasUnanswered) {
                          strings.assessmentIncompleteDialogTitle
                        } else {
                          strings.assessmentFinalSubmitDialogTitle
                        }
                      )
                    },
                    text = {
                      Text(
                        if (hasUnanswered) {
                          strings.assessmentIncompleteDialogBody(unansweredCount, totalQuestions)
                        } else {
                          strings.assessmentFinalSubmitDialogBody(answeredCount, totalQuestions)
                        }
                      )
                    },
                    confirmButton = {
                      PrimarySapphireButton(
                        text = strings.assessmentSubmitConfirmAction,
                        onClick = {
                          showSubmitConfirmDialog = false
                          onSubmitAssessment(catalogItem.assessment.assessmentId)
                        },
                        enabled = !actionState.isSubmitting,
                        testTag = "assessment_confirm_submit_btn",
                      )
                    },
                    dismissButton = {
                      TextButton(
                        onClick = { showSubmitConfirmDialog = false },
                        modifier = Modifier.testTag("assessment_cancel_submit_btn"),
                      ) {
                        Text(strings.cancelAction, color = FAdminColors.InkSecondary)
                      }
                    },
                  )
                }

                if (showExitDialog) {
                  AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    containerColor = FAdminColors.GraphiteSurface,
                    titleContentColor = FAdminColors.InkPrimary,
                    textContentColor = FAdminColors.InkSecondary,
                    modifier = Modifier.testTag("assessment_exit_dialog"),
                    title = { Text(strings.assessmentExitConfirmTitle) },
                    text = { Text(strings.assessmentExitConfirmBody) },
                    confirmButton = {
                      PrimarySapphireButton(
                        text = strings.assessmentExitSaveAction,
                        onClick = {
                          showExitDialog = false
                          onBack()
                        },
                        testTag = "assessment_exit_save_btn",
                      )
                    },
                    dismissButton = {
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        TextButton(
                          onClick = {
                            showExitDialog = false
                            onDiscardSession(catalogItem.assessment.assessmentId)
                            onBack()
                          },
                          modifier = Modifier.testTag("assessment_exit_discard_btn"),
                        ) {
                          Text(strings.assessmentExitDiscardAction, color = FAdminColors.CrimsonError)
                        }
                        TextButton(onClick = { showExitDialog = false }) {
                          Text(strings.cancelAction, color = FAdminColors.InkSecondary)
                        }
                      }
                    },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentResultScreen(
  attemptState: AssessmentAttemptDetailState,
  actionState: AssessmentActionUiState,
  onClearStartOutcome: () -> Unit,
  onRetakeAssessment: (String) -> Unit,
  onNavigateToPlayer: (String) -> Unit,
  onBackToAssessments: () -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current
  val dateFormat = remember(lang) {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, lang.javaLocale())
  }

  LaunchedEffect(actionState.lastStartOutcome) {
    val outcome = actionState.lastStartOutcome ?: return@LaunchedEffect
    if (outcome is AssessmentStartOutcome.Ready) {
      onClearStartOutcome()
      onNavigateToPlayer(outcome.assessmentId)
    }
  }

  val successData = (attemptState as? AssessmentAttemptDetailState.Success)?.data
  val subtitle = successData?.assessment?.let { localizedText(lang, it.title, it.titleFa) }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.assessmentResultTitle,
        subtitle = subtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("assessment_result_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (attemptState) {
        is AssessmentAttemptDetailState.Loading -> item { FAdminLoadingState() }
        is AssessmentAttemptDetailState.Missing,
        is AssessmentAttemptDetailState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.assessmentMissingTitle,
              description = strings.assessmentMissingBody,
              icon = Icons.AutoMirrored.Outlined.Assignment,
            )
          }
        }
        is AssessmentAttemptDetailState.Success -> {
          val data = attemptState.data
          val attempt = data.attempt

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("assessment_result_score_card"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = strings.assessmentScoreLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = FAdminColors.InkSecondary,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "${attempt.scorePercent}%",
                    style = MaterialTheme.typography.displaySmall,
                    color = FAdminColors.InkPrimary,
                  )
                }

                when (attempt.passed) {
                  true -> StatusPill(
                    text = strings.assessmentStatusPassed,
                    accentColor = FAdminColors.EmeraldSuccess,
                    containerColor = FAdminColors.EmeraldContainer,
                    modifier = Modifier.testTag("assessment_result_pass_badge"),
                  )
                  false -> StatusPill(
                    text = strings.assessmentStatusNeedsReview,
                    accentColor = FAdminColors.AmberWarning,
                    containerColor = FAdminColors.AmberContainer,
                    modifier = Modifier.testTag("assessment_result_pass_badge"),
                  )
                  null -> StatusPill(
                    text = strings.assessmentStatusUnapprovedNeutral,
                    accentColor = FAdminColors.SapphireAccent,
                    containerColor = FAdminColors.SapphireContainer,
                    modifier = Modifier.testTag("assessment_result_neutral_badge"),
                  )
                }
              }

              if (attempt.passed == null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = strings.assessmentPassingRuleUnapproved,
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkSecondary,
                )
              }

              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = assessmentTypeLabel(data.assessmentType, strings))
                StatusPill(text = strings.assessmentAttemptNumberLabel(attempt.attemptNumber))
                StatusPill(text = strings.assessmentVersionLabel(attempt.assessmentVersion))
                StatusPill(text = "${strings.assessmentDurationLabel}: ${formatAssessmentDuration(attempt.durationSeconds, strings)}")
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = dateFormat.format(Date(attempt.completedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = FAdminColors.InkMuted,
              )
            }
          }

          item {
            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              if (fontScale > 1.25f) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                  ) {
                    MetricTile(
                      label = strings.assessmentCorrectLabel,
                      value = "${attempt.correctCount}",
                      icon = Icons.Outlined.CheckCircle,
                      accentColor = FAdminColors.EmeraldSuccess,
                      modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                      label = strings.assessmentIncorrectLabel,
                      value = "${attempt.incorrectCount}",
                      icon = Icons.Outlined.HighlightOff,
                      accentColor = FAdminColors.CrimsonError,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  MetricTile(
                    label = strings.assessmentUnansweredLabel,
                    value = "${attempt.unansweredCount}",
                    icon = Icons.Outlined.Timer,
                    accentColor = FAdminColors.AmberWarning,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              } else if (maxWidth < 400.dp) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                  CompactResultStatTile(
                    label = strings.assessmentCorrectLabel,
                    value = "${attempt.correctCount}",
                    icon = Icons.Outlined.CheckCircle,
                    accentColor = FAdminColors.EmeraldSuccess,
                    modifier = Modifier.weight(1f),
                  )
                  CompactResultStatTile(
                    label = strings.assessmentIncorrectLabel,
                    value = "${attempt.incorrectCount}",
                    icon = Icons.Outlined.HighlightOff,
                    accentColor = FAdminColors.CrimsonError,
                    modifier = Modifier.weight(1f),
                  )
                  CompactResultStatTile(
                    label = strings.assessmentUnansweredLabel,
                    value = "${attempt.unansweredCount}",
                    icon = Icons.Outlined.Timer,
                    accentColor = FAdminColors.AmberWarning,
                    modifier = Modifier.weight(1f),
                  )
                }
              } else {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                  MetricTile(
                    label = strings.assessmentCorrectLabel,
                    value = "${attempt.correctCount}",
                    icon = Icons.Outlined.CheckCircle,
                    accentColor = FAdminColors.EmeraldSuccess,
                    modifier = Modifier.weight(1f),
                  )
                  MetricTile(
                    label = strings.assessmentIncorrectLabel,
                    value = "${attempt.incorrectCount}",
                    icon = Icons.Outlined.HighlightOff,
                    accentColor = FAdminColors.CrimsonError,
                    modifier = Modifier.weight(1f),
                  )
                  MetricTile(
                    label = strings.assessmentUnansweredLabel,
                    value = "${attempt.unansweredCount}",
                    icon = Icons.Outlined.Timer,
                    accentColor = FAdminColors.AmberWarning,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          if (data.difficultyBreakdown.isNotEmpty()) {
            item {
              ObsidianCard(
                modifier = Modifier.testTag("assessment_difficulty_breakdown_card"),
              ) {
                SectionHeader(title = strings.assessmentDifficultyBreakdownTitle)
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  QuestionDifficulty.entries.forEach { diff ->
                    val stats = data.difficultyBreakdown[diff]
                    if (stats != null && stats.total > 0) {
                      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                          Text(
                            text = difficultyLabel(diff, strings),
                            style = MaterialTheme.typography.labelMedium,
                            color = FAdminColors.InkPrimary,
                          )
                          Text(
                            text = "${stats.correct}/${stats.total} (${stats.percent}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = FAdminColors.SapphireAccent,
                          )
                        }
                        LinearProgressIndicator(
                          progress = { (stats.percent / 100f).coerceIn(0f, 1f) },
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                          color = FAdminColors.SapphireAccent,
                          trackColor = FAdminColors.CharcoalHigh,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (data.canRetake && data.assessment != null) {
                PrimarySapphireButton(
                  text = strings.assessmentRetakeAction,
                  onClick = { onRetakeAssessment(data.assessment.assessmentId) },
                  enabled = !actionState.isStarting,
                  icon = Icons.Outlined.Refresh,
                  modifier = Modifier.weight(1f),
                  testTag = "assessment_retake_btn",
                )
              }
              SecondaryCharcoalButton(
                text = strings.assessmentBackToAssessmentsAction,
                onClick = onBackToAssessments,
                modifier = Modifier.weight(1f),
                testTag = "assessment_back_to_list_btn",
              )
            }
          }

          if (data.questionReviews.isNotEmpty()) {
            item {
              SectionHeader(title = strings.assessmentReviewAnswersTitle)
            }
            items(data.questionReviews, key = { "${it.index}_${it.question.questionId}" }) { review ->
              val qPrompt = localizedText(lang, review.question.prompt, review.question.promptFa)
              val qScenario = localizedText(lang, review.question.scenarioText, review.question.scenarioTextFa)
              val selectedOption = review.options.firstOrNull { it.optionId == review.selectedOptionId }
              val correctOption = review.options.firstOrNull { it.optionId == review.correctOptionId }
              val explanation = localizedText(lang, review.question.explanation, review.question.explanationFa)

              ObsidianCard(
                modifier = Modifier.testTag("assessment_review_question_${review.index}"),
                borderColor = when {
                  review.isCorrect -> FAdminColors.EmeraldSuccess.copy(alpha = 0.5f)
                  review.isUnanswered -> FAdminColors.AmberWarning.copy(alpha = 0.45f)
                  else -> FAdminColors.CrimsonError.copy(alpha = 0.5f)
                },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${review.index + 1}. ${review.difficulty?.let { difficultyLabel(it, strings) }.orEmpty()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = FAdminColors.SapphireAccent,
                  )
                  StatusPill(
                    text = when {
                      review.isCorrect -> strings.assessmentCorrectLabel
                      review.isUnanswered -> strings.assessmentUnansweredLabel
                      else -> strings.assessmentIncorrectLabel
                    },
                    accentColor = when {
                      review.isCorrect -> FAdminColors.EmeraldSuccess
                      review.isUnanswered -> FAdminColors.AmberWarning
                      else -> FAdminColors.CrimsonError
                    },
                    containerColor = when {
                      review.isCorrect -> FAdminColors.EmeraldContainer
                      review.isUnanswered -> FAdminColors.AmberContainer
                      else -> FAdminColors.CrimsonContainer
                    },
                  )
                }
                if (qScenario.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = qScenario,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkSecondary,
                  )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = qPrompt,
                  style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = "${strings.assessmentYourAnswerLabel}: ${
                    selectedOption?.let { localizedText(lang, it.label, it.labelFa) }
                      ?: strings.assessmentNoAnswerSelected
                  }",
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = if (review.isCorrect) FAdminColors.EmeraldSuccess else FAdminColors.InkSecondary,
                )
                if (!review.isCorrect && correctOption != null) {
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "${strings.assessmentCorrectAnswerLabel}: ${localizedText(lang, correctOption.label, correctOption.labelFa)}",
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.EmeraldSuccess,
                  )
                }
                if (explanation.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "${strings.assessmentExplanationLabel}: $explanation",
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkMuted,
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

@Composable
private fun LockedAssessmentCard(
  isChapterExam: Boolean,
  testTag: String,
) {
  val strings = LocalFAdminStrings.current
  ObsidianCard(
    modifier = Modifier.testTag(testTag),
    containerColor = FAdminColors.CharcoalContainer,
    borderColor = FAdminColors.AmberWarning.copy(alpha = 0.5f),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Lock,
        contentDescription = strings.assessmentLockedTitle,
        tint = FAdminColors.AmberWarning,
        modifier = Modifier.size(28.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = strings.assessmentLockedTitle,
          style = MaterialTheme.typography.titleMedium,
          color = FAdminColors.AmberWarning,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = if (isChapterExam) {
            strings.assessmentLockedChapterBody
          } else {
            strings.assessmentLockedLessonBody
          },
          style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkSecondary,
        )
      }
    }
  }
}

@Composable
private fun ValidationDiagnosticCard(
  issues: List<AssessmentValidationIssue>,
  lang: AppLanguage,
  testTag: String,
) {
  val strings = LocalFAdminStrings.current
  ObsidianCard(
    modifier = Modifier.testTag(testTag),
    containerColor = FAdminColors.CrimsonContainer.copy(alpha = 0.55f),
    borderColor = FAdminColors.CrimsonError.copy(alpha = 0.65f),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.ErrorOutline,
        contentDescription = strings.assessmentValidationFailedTitle,
        tint = FAdminColors.CrimsonError,
        modifier = Modifier.size(24.dp),
      )
      Text(
        text = strings.assessmentValidationFailedTitle,
        style = MaterialTheme.typography.titleMedium,
        color = FAdminColors.CrimsonError,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = strings.assessmentValidationFailedBody,
      style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
      color = FAdminColors.InkPrimary,
    )
    if (issues.isNotEmpty()) {
      Spacer(modifier = Modifier.height(10.dp))
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        issues.forEachIndexed { idx, issue ->
          val msg = localizedText(lang, issue.message, issue.messageFa)
          Text(
            text = "${idx + 1}. $msg",
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkSecondary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AttemptHistoryRowCard(
  attempt: AssessmentAttemptEntity,
  assessmentTitle: String,
  dateFormat: DateFormat,
  onClick: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  ObsidianCard(
    modifier = Modifier.testTag("assessment_attempt_card_${attempt.attemptId}"),
    onClick = onClick,
    contentPadding = 14.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = assessmentTitle,
          style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "${strings.assessmentAttemptNumberLabel(attempt.attemptNumber)} · ${dateFormat.format(Date(attempt.completedAt))}",
          style = MaterialTheme.typography.labelSmall,
          color = FAdminColors.InkMuted,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      AttemptPassStatusPill(
        passed = attempt.passed,
        scorePercent = attempt.scorePercent,
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      StatusPill(text = "${strings.assessmentCorrectLabel}: ${attempt.correctCount}/${attempt.totalQuestions}")
      StatusPill(text = formatAssessmentDuration(attempt.durationSeconds, strings))
    }
  }
}

private fun optionPrefix(index: Int, lang: AppLanguage): String =
  if (lang == AppLanguage.PERSIAN) {
    when (index) {
      0 -> "۱"
      1 -> "۲"
      2 -> "۳"
      else -> "۴"
    }
  } else {
    when (index) {
      0 -> "A"
      1 -> "B"
      2 -> "C"
      else -> "D"
    }
  }

@Composable
private fun CompactResultStatTile(
  label: String,
  value: String,
  icon: ImageVector,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.CharcoalContainer,
    borderColor = FAdminColors.SlateBorder,
    contentPadding = 12.dp,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(accentColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkPrimary,
        maxLines = 1,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = FAdminColors.InkSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
