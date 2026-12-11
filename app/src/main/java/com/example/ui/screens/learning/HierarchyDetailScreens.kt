package com.example.ui.screens.learning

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.FAdminLoadingState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.data.curriculum.ChapterDetailData
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonOverviewData
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.curriculum.LevelDetailData
import com.example.data.curriculum.ModuleDetailData
import com.example.ui.screens.study.LinkedAssessmentCard
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelDetailsScreen(
  resourceState: CurriculumResourceState<LevelDetailData>,
  onBack: () -> Unit,
  onOpenModuleDetails: (String) -> Unit,
  onOpenContentManagement: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  val topSubtitle = (resourceState as? CurriculumResourceState.Success)?.data?.course?.let {
    localizedText(lang, it.title, it.titleFa)
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.levelDetailsTitle,
        subtitle = topSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("level_details_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (resourceState) {
        is CurriculumResourceState.Loading -> item { FAdminLoadingState() }
        is CurriculumResourceState.Empty,
        is CurriculumResourceState.Missing,
        is CurriculumResourceState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.hierarchyMissingTitle,
              description = strings.hierarchyMissingBody,
              icon = Icons.Outlined.Layers,
              actionLabel = strings.learningPathGoToImport,
              onAction = onOpenContentManagement,
            )
          }
        }
        is CurriculumResourceState.Success -> {
          val levelNode = resourceState.data.levelNode
          val level = levelNode.level
          val title = localizedText(lang, level.title, level.titleFa)
          val description = localizedText(lang, level.description, level.descriptionFa)

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("level_details_header"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                StatusPill(text = strings.levelBadgeFormat(level.levelNumber))
                LessonStatusBadge(status = levelNode.summary.status)
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = FAdminColors.InkPrimary,
              )
              if (description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = description,
                  style = MaterialTheme.typography.bodyMedium,
                  color = FAdminColors.InkSecondary,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              HierarchySummaryProgressBar(summary = levelNode.summary)
              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = strings.hierarchyModulesCountLabel(levelNode.totalModules))
                StatusPill(text = strings.hierarchyChaptersCountLabel(levelNode.totalChapters))
                StatusPill(text = strings.hierarchyLessonsCountLabel(levelNode.summary.totalLessons))
              }
            }
          }

          if (resourceState.data.objectives.isNotEmpty()) {
            item {
              ObjectivesListCard(
                objectives = resourceState.data.objectives,
                lang = lang,
                strings = strings,
              )
            }
          }

          item {
            SectionHeader(title = strings.curriculumModulesSectionTitle)
          }

          if (levelNode.modules.isEmpty()) {
            item {
              FAdminEmptyState(
                title = strings.curriculumModulesSectionTitle,
                description = strings.curriculumNoChildrenBody,
                icon = Icons.Outlined.FolderOpen,
              )
            }
          } else {
            items(levelNode.modules, key = { it.module.moduleId }) { moduleNode ->
              val module = moduleNode.module
              val modTitle = localizedText(lang, module.title, module.titleFa)
              val modSummary = localizedText(lang, module.summary, module.summaryFa)
              ObsidianCard(
                modifier = Modifier.testTag("level_detail_module_${module.moduleId}"),
                onClick = { onOpenModuleDetails(module.moduleId) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = modTitle,
                      style = MaterialTheme.typography.titleMedium,
                      color = FAdminColors.InkPrimary,
                    )
                    if (modSummary.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = modSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = FAdminColors.InkSecondary,
                      )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = "${strings.hierarchyChaptersCountLabel(moduleNode.totalChapters)} · ${strings.hierarchyLessonsCountLabel(moduleNode.summary.totalLessons)} (${moduleNode.summary.progressPercent}%)",
                      style = MaterialTheme.typography.labelSmall,
                      color = FAdminColors.InkMuted,
                    )
                  }
                  Spacer(modifier = Modifier.size(8.dp))
                  LessonStatusBadge(status = moduleNode.summary.status)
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
fun ModuleDetailsScreen(
  resourceState: CurriculumResourceState<ModuleDetailData>,
  onBack: () -> Unit,
  onOpenChapterDetails: (String) -> Unit,
  onOpenContentManagement: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  val topSubtitle = (resourceState as? CurriculumResourceState.Success)?.data?.let { data ->
    "${localizedText(lang, data.course.title, data.course.titleFa)} · ${localizedText(lang, data.level.title, data.level.titleFa)}"
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.moduleDetailsTitle,
        subtitle = topSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("module_details_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (resourceState) {
        is CurriculumResourceState.Loading -> item { FAdminLoadingState() }
        is CurriculumResourceState.Empty,
        is CurriculumResourceState.Missing,
        is CurriculumResourceState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.hierarchyMissingTitle,
              description = strings.hierarchyMissingBody,
              icon = Icons.Outlined.FolderOpen,
              actionLabel = strings.learningPathGoToImport,
              onAction = onOpenContentManagement,
            )
          }
        }
        is CurriculumResourceState.Success -> {
          val moduleNode = resourceState.data.moduleNode
          val module = moduleNode.module
          val title = localizedText(lang, module.title, module.titleFa)
          val summaryText = localizedText(lang, module.summary, module.summaryFa)

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("module_details_header"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = title,
                  style = MaterialTheme.typography.headlineSmall,
                  color = FAdminColors.InkPrimary,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.size(8.dp))
                LessonStatusBadge(status = moduleNode.summary.status)
              }
              if (summaryText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = summaryText,
                  style = MaterialTheme.typography.bodyMedium,
                  color = FAdminColors.InkSecondary,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              HierarchySummaryProgressBar(summary = moduleNode.summary)
              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = strings.hierarchyChaptersCountLabel(moduleNode.totalChapters))
                StatusPill(text = strings.hierarchyLessonsCountLabel(moduleNode.summary.totalLessons))
              }
            }
          }

          if (resourceState.data.objectives.isNotEmpty()) {
            item {
              ObjectivesListCard(
                objectives = resourceState.data.objectives,
                lang = lang,
                strings = strings,
              )
            }
          }

          item {
            SectionHeader(title = strings.curriculumChaptersSectionTitle)
          }

          if (moduleNode.chapters.isEmpty()) {
            item {
              FAdminEmptyState(
                title = strings.curriculumChaptersSectionTitle,
                description = strings.curriculumNoChildrenBody,
                icon = Icons.AutoMirrored.Outlined.MenuBook,
              )
            }
          } else {
            items(moduleNode.chapters, key = { it.chapter.chapterId }) { chapterNode ->
              val chapter = chapterNode.chapter
              val chTitle = localizedText(lang, chapter.title, chapter.titleFa)
              val chSummary = localizedText(lang, chapter.summary, chapter.summaryFa)
              ObsidianCard(
                modifier = Modifier.testTag("module_detail_chapter_${chapter.chapterId}"),
                onClick = { onOpenChapterDetails(chapter.chapterId) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = chTitle,
                      style = MaterialTheme.typography.titleMedium,
                      color = FAdminColors.InkPrimary,
                    )
                    if (chSummary.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = chSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = FAdminColors.InkSecondary,
                      )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = "${strings.hierarchyLessonsCountLabel(chapterNode.summary.totalLessons)} (${chapterNode.summary.progressPercent}%)",
                      style = MaterialTheme.typography.labelSmall,
                      color = FAdminColors.InkMuted,
                    )
                  }
                  Spacer(modifier = Modifier.size(8.dp))
                  LessonStatusBadge(status = chapterNode.summary.status)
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
fun ChapterDetailsScreen(
  resourceState: CurriculumResourceState<ChapterDetailData>,
  bookmarkedLessonIds: Set<String> = emptySet(),
  onBack: () -> Unit,
  onOpenLessonOverview: (String) -> Unit,
  onOpenAssessment: (String) -> Unit = {},
  onOpenContentManagement: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  val topSubtitle = (resourceState as? CurriculumResourceState.Success)?.data?.let { data ->
    "${localizedText(lang, data.level.title, data.level.titleFa)} · ${localizedText(lang, data.module.title, data.module.titleFa)}"
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.chapterDetailsTitle,
        subtitle = topSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("chapter_details_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (resourceState) {
        is CurriculumResourceState.Loading -> item { FAdminLoadingState() }
        is CurriculumResourceState.Empty,
        is CurriculumResourceState.Missing,
        is CurriculumResourceState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.hierarchyMissingTitle,
              description = strings.hierarchyMissingBody,
              icon = Icons.AutoMirrored.Outlined.MenuBook,
              actionLabel = strings.learningPathGoToImport,
              onAction = onOpenContentManagement,
            )
          }
        }
        is CurriculumResourceState.Success -> {
          val chapterNode = resourceState.data.chapterNode
          val chapter = chapterNode.chapter
          val title = localizedText(lang, chapter.title, chapter.titleFa)
          val summaryText = localizedText(lang, chapter.summary, chapter.summaryFa)

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("chapter_details_header"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = title,
                  style = MaterialTheme.typography.headlineSmall,
                  color = FAdminColors.InkPrimary,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.size(8.dp))
                LessonStatusBadge(status = chapterNode.summary.status)
              }
              if (summaryText.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = summaryText,
                  style = MaterialTheme.typography.bodyMedium,
                  color = FAdminColors.InkSecondary,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              HierarchySummaryProgressBar(summary = chapterNode.summary)
              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = strings.hierarchyLessonsCountLabel(chapterNode.summary.totalLessons))
                StatusPill(text = "${chapterNode.summary.progressPercent}%")
              }
            }
          }

          if (resourceState.data.objectives.isNotEmpty()) {
            item {
              ObjectivesListCard(
                objectives = resourceState.data.objectives,
                lang = lang,
                strings = strings,
              )
            }
          }

          item {
            SectionHeader(title = strings.curriculumLessonsSectionTitle)
          }

          if (chapterNode.lessons.isEmpty()) {
            item {
              FAdminEmptyState(
                title = strings.curriculumLessonsSectionTitle,
                description = strings.curriculumNoChildrenBody,
                icon = Icons.AutoMirrored.Outlined.MenuBook,
              )
            }
          } else {
            items(chapterNode.lessons, key = { it.lesson.lessonId }) { lessonNode ->
              val lesson = lessonNode.lesson
              val lessonTitle = localizedText(lang, lesson.title, lesson.titleFa)
              val lessonSummary = localizedText(lang, lesson.summary, lesson.summaryFa)
              val (accent, _) = statusColors(lessonNode.status)

              ObsidianCard(
                modifier = Modifier.testTag("chapter_detail_lesson_${lesson.lessonId}"),
                onClick = { onOpenLessonOverview(lesson.lessonId) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = statusIcon(lessonNode.status),
                    contentDescription = statusLabel(lessonNode.status, strings),
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = lessonTitle,
                      style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                      color = FAdminColors.InkPrimary,
                    )
                    if (lessonSummary.isNotBlank()) {
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = lessonSummary,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                        color = FAdminColors.InkSecondary,
                      )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = "${strings.hierarchyMinutesLabel(lesson.estimatedMinutes)} · ${strings.lessonDifficultyLabel(lesson.difficulty)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = FAdminColors.InkMuted,
                    )
                  }
                  if (lesson.lessonId in bookmarkedLessonIds) {
                    Icon(
                      imageVector = Icons.Outlined.Bookmark,
                      contentDescription = strings.readerBookmarkSavedBadge,
                      tint = FAdminColors.SapphireAccent,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  LessonStatusBadge(status = lessonNode.status)
                }
              }
            }
          }

          if (resourceState.data.assessments.isNotEmpty()) {
            item(key = "chapter_exam_section") {
              Column(
                modifier = Modifier.testTag("chapter_exam_section"),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
              ) {
                SectionHeader(title = strings.chapterExamSectionTitle)
                resourceState.data.assessments.forEach { summary ->
                  LinkedAssessmentCard(
                    summary = summary,
                    onClick = onOpenAssessment,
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
fun LessonOverviewScreen(
  resourceState: CurriculumResourceState<LessonOverviewData>,
  onBack: () -> Unit,
  onStartReading: (String) -> Unit = {},
  onOpenAssessment: (String) -> Unit = {},
  onOpenContentManagement: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  val topSubtitle = (resourceState as? CurriculumResourceState.Success)?.data?.let { data ->
    "${localizedText(lang, data.module.title, data.module.titleFa)} · ${localizedText(lang, data.chapter.title, data.chapter.titleFa)}"
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.lessonOverviewTitle,
        subtitle = topSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("lesson_overview_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (resourceState) {
        is CurriculumResourceState.Loading -> item { FAdminLoadingState() }
        is CurriculumResourceState.Empty,
        is CurriculumResourceState.Missing,
        is CurriculumResourceState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.hierarchyMissingTitle,
              description = strings.hierarchyMissingBody,
              icon = Icons.AutoMirrored.Outlined.MenuBook,
              actionLabel = strings.learningPathGoToImport,
              onAction = onOpenContentManagement,
            )
          }
        }
        is CurriculumResourceState.Success -> {
          val lessonNode = resourceState.data.lessonNode
          val lesson = lessonNode.lesson
          val title = localizedText(lang, lesson.title, lesson.titleFa)
          val summary = localizedText(lang, lesson.summary, lesson.summaryFa)
          val (accent, container) = statusColors(lessonNode.status)

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("lesson_overview_header"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = FAdminColors.SapphireAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = strings.hierarchyMinutesLabel(lesson.estimatedMinutes),
                    style = MaterialTheme.typography.labelMedium,
                    color = FAdminColors.InkPrimary,
                  )
                }
                LessonStatusBadge(status = lessonNode.status)
              }
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = FAdminColors.InkPrimary,
              )
              if (summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = summary,
                  style = MaterialTheme.typography.bodyMedium,
                  color = FAdminColors.InkSecondary,
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = strings.lessonDifficultyLabel(lesson.difficulty))
                lessonNode.progress?.let { prog ->
                  StatusPill(
                    text = "${prog.completionPercent}%",
                    accentColor = accent,
                    containerColor = container,
                  )
                }
              }
            }
          }

          item {
            ObjectivesListCard(
              objectives = lessonNode.objectives,
              lang = lang,
              strings = strings,
            )
          }

          item {
            ObsidianCard {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = statusIcon(lessonNode.status),
                  contentDescription = statusLabel(lessonNode.status, strings),
                  tint = accent,
                  modifier = Modifier.size(22.dp),
                )
                Text(
                  text = if (lessonNode.status == LessonProgressStatus.LOCKED) {
                    strings.lessonLockedPolicyNote
                  } else {
                    strings.lessonReaderReadyNote
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.InkSecondary,
                  modifier = Modifier.weight(1f),
                )
              }
              if (lessonNode.status != LessonProgressStatus.LOCKED) {
                val ctaLabel = when (lessonNode.status) {
                  LessonProgressStatus.IN_PROGRESS -> strings.lessonOverviewContinueReadingAction
                  LessonProgressStatus.REVIEW_REQUIRED -> strings.lessonOverviewReviewLessonAction
                  LessonProgressStatus.COMPLETED -> strings.lessonOverviewReadAgainAction
                  else -> strings.lessonOverviewStartReadingAction
                }
                Spacer(modifier = Modifier.height(14.dp))
                PrimarySapphireButton(
                  text = ctaLabel,
                  onClick = { onStartReading(lesson.lessonId) },
                  icon = Icons.Outlined.PlayCircleOutline,
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "lesson_overview_start_reading_btn",
                )
              }
            }
          }

          if (resourceState.data.assessments.isNotEmpty()) {
            item(key = "lesson_assessment_section") {
              Column(
                modifier = Modifier.testTag("lesson_assessment_section"),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
              ) {
                SectionHeader(title = strings.lessonAssessmentSectionTitle)
                resourceState.data.assessments.forEach { summary ->
                  LinkedAssessmentCard(
                    summary = summary,
                    onClick = onOpenAssessment,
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
