package com.example.ui.screens.learning

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.FAdminLoadingState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.core.localization.FAdminStrings
import com.example.data.curriculum.CourseDetailData
import com.example.data.curriculum.CourseNode
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.curriculum.NodeCompletionSummary
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings

internal fun localizedText(lang: AppLanguage, primary: String, persian: String): String =
  if (lang == AppLanguage.PERSIAN) persian.ifBlank { primary } else primary.ifBlank { persian }

internal fun statusLabel(status: LessonProgressStatus, strings: FAdminStrings): String =
  when (status) {
    LessonProgressStatus.LOCKED -> strings.lessonStatusLocked
    LessonProgressStatus.AVAILABLE -> strings.lessonStatusAvailable
    LessonProgressStatus.IN_PROGRESS -> strings.lessonStatusInProgress
    LessonProgressStatus.COMPLETED -> strings.lessonStatusCompleted
    LessonProgressStatus.REVIEW_REQUIRED -> strings.lessonStatusReviewRequired
  }

internal fun statusColors(status: LessonProgressStatus): Pair<Color, Color> =
  when (status) {
    LessonProgressStatus.LOCKED -> FAdminColors.InkMuted to FAdminColors.CharcoalContainer
    LessonProgressStatus.AVAILABLE -> FAdminColors.SapphireAccent to FAdminColors.SapphireContainer
    LessonProgressStatus.IN_PROGRESS -> FAdminColors.SapphireBright to FAdminColors.IndigoContainer
    LessonProgressStatus.COMPLETED -> FAdminColors.EmeraldSuccess to FAdminColors.EmeraldContainer
    LessonProgressStatus.REVIEW_REQUIRED -> FAdminColors.AmberWarning to FAdminColors.AmberContainer
  }

internal fun statusIcon(status: LessonProgressStatus): ImageVector =
  when (status) {
    LessonProgressStatus.LOCKED -> Icons.Outlined.Lock
    LessonProgressStatus.AVAILABLE -> Icons.Outlined.PlayCircleOutline
    LessonProgressStatus.IN_PROGRESS -> Icons.Outlined.PendingActions
    LessonProgressStatus.COMPLETED -> Icons.Outlined.CheckCircle
    LessonProgressStatus.REVIEW_REQUIRED -> Icons.Outlined.RateReview
  }

@Composable
internal fun LessonStatusBadge(
  status: LessonProgressStatus,
  modifier: Modifier = Modifier,
) {
  val strings = LocalFAdminStrings.current
  val (accent, container) = statusColors(status)
  StatusPill(
    text = statusLabel(status, strings),
    accentColor = accent,
    containerColor = container,
    modifier = modifier,
  )
}

@Composable
internal fun HierarchySummaryProgressBar(
  summary: NodeCompletionSummary,
  modifier: Modifier = Modifier,
) {
  val ratio = (summary.progressPercent / 100f).coerceIn(0f, 1f)
  LinearProgressIndicator(
    progress = { ratio },
    modifier = modifier
      .fillMaxWidth()
      .height(6.dp)
      .clip(RoundedCornerShape(3.dp)),
    color = if (summary.status == LessonProgressStatus.COMPLETED) {
      FAdminColors.EmeraldSuccess
    } else {
      FAdminColors.SapphireAccent
    },
    trackColor = FAdminColors.CharcoalHigh,
  )
}

@Composable
internal fun ObjectivesListCard(
  objectives: List<LearningObjectiveEntity>,
  lang: AppLanguage,
  strings: FAdminStrings,
) {
  ObsidianCard(
    modifier = Modifier.testTag("objectives_list_card"),
  ) {
    SectionHeader(title = strings.learningObjectivesTitle)
    Spacer(modifier = Modifier.height(8.dp))
    if (objectives.isEmpty()) {
      Text(
        text = strings.learningObjectivesEmptyBody,
        style = MaterialTheme.typography.bodySmall,
        color = FAdminColors.InkSecondary,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        objectives.forEachIndexed { index, objective ->
          val statement = localizedText(lang, objective.statement, objective.statementFa)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            StatusPill(text = "${index + 1}")
            Text(
              text = statement,
              style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
              color = FAdminColors.InkPrimary,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

/** Screen 5: Learning Path */
@Composable
fun LearningPathScreen(
  courses: List<CourseNode>,
  isLoading: Boolean,
  selectedCourseId: String?,
  expandedNodeIds: Set<String>,
  bookmarkedLessonIds: Set<String> = emptySet(),
  onSelectCourse: (String) -> Unit,
  onToggleNodeExpanded: (String) -> Unit,
  onOpenContentManagement: () -> Unit,
  onOpenCourseDetails: (String) -> Unit,
  onOpenLevelDetails: (String) -> Unit,
  onOpenModuleDetails: (String) -> Unit,
  onOpenChapterDetails: (String) -> Unit,
  onOpenLessonOverview: (String) -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("learning_path_screen"),
    contentPadding = PaddingValues(spacing.screenPadding),
    verticalArrangement = Arrangement.spacedBy(spacing.md),
  ) {
    item {
      Column {
        Text(
          text = strings.learningPathTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.learningPathSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = FAdminColors.InkSecondary,
        )
      }
    }

    when {
      isLoading && courses.isEmpty() -> {
        item { FAdminLoadingState() }
      }
      courses.isEmpty() -> {
        item {
          FAdminEmptyState(
            title = strings.learningPathEmptyTitle,
            description = strings.learningPathEmptyBody,
            icon = Icons.Outlined.Explore,
            showVaultArtwork = true,
            actionLabel = strings.learningPathGoToImport,
            onAction = onOpenContentManagement,
            actionTestTag = "learning_path_import_btn",
          )
        }
      }
      else -> {
        item {
          SectionHeader(title = strings.learningPathCourseSelectorTitle)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = strings.learningPathExpandHint,
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.InkSecondary,
          )
        }

        items(courses, key = { "course_${it.course.courseId}" }) { courseNode ->
          val course = courseNode.course
          val isSelectedCourse = course.courseId == (selectedCourseId ?: courses.first().course.courseId)
          val courseTitle = localizedText(lang, course.title, course.titleFa)
          val courseSubtitle = localizedText(lang, course.subtitle, course.subtitleFa)
          val cardColor = if (isSelectedCourse) FAdminColors.CharcoalHigh else FAdminColors.GraphiteSurface
          val borderColor = if (isSelectedCourse) FAdminColors.SapphireAccent.copy(alpha = 0.65f) else FAdminColors.SlateBorderSubtle

          ObsidianCard(
            modifier = Modifier.testTag("path_course_card_${course.courseId}"),
            onClick = { onSelectCourse(course.courseId) },
            containerColor = cardColor,
            borderColor = borderColor,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = courseTitle,
                  style = MaterialTheme.typography.titleMedium,
                  color = FAdminColors.InkPrimary,
                )
                if (courseSubtitle.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = courseSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = FAdminColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Spacer(modifier = Modifier.size(8.dp))
              LessonStatusBadge(status = courseNode.summary.status)
            }
            Spacer(modifier = Modifier.height(10.dp))
            HierarchySummaryProgressBar(summary = courseNode.summary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${strings.courseLevelsCountLabel(courseNode.totalLevels)} · ${strings.hierarchyLessonsCountLabel(courseNode.summary.totalLessons)} (${courseNode.summary.progressPercent}%)",
                style = MaterialTheme.typography.labelMedium,
                color = FAdminColors.InkSecondary,
                modifier = Modifier
                  .weight(1f)
                  .padding(end = 8.dp),
              )
              Surface(
                onClick = { onOpenCourseDetails(course.courseId) },
                shape = RoundedCornerShape(10.dp),
                color = FAdminColors.IndigoContainer.copy(alpha = 0.6f),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("path_open_course_${course.courseId}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = strings.openDetailsAction,
                    style = MaterialTheme.typography.labelMedium,
                    color = FAdminColors.SapphireAccent,
                  )
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = FAdminColors.SapphireAccent,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        val activeCourse = courses.firstOrNull { it.course.courseId == selectedCourseId } ?: courses.first()
        if (activeCourse.levels.isEmpty()) {
          item {
            FAdminEmptyState(
              title = strings.curriculumLevelsSectionTitle,
              description = strings.curriculumNoChildrenBody,
              icon = Icons.Outlined.Layers,
            )
          }
        } else {
          items(activeCourse.levels, key = { "level_${it.level.levelId}" }) { levelNode ->
            val level = levelNode.level
            val levelExpandedKey = "level:${level.levelId}"
            val isLevelExpanded = levelExpandedKey in expandedNodeIds
            val levelTitle = localizedText(lang, level.title, level.titleFa)
            val levelDesc = localizedText(lang, level.description, level.descriptionFa)

            ObsidianCard(
              modifier = Modifier.testTag("path_level_card_${level.levelId}"),
              onClick = { onOpenLevelDetails(level.levelId) },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    StatusPill(text = strings.levelBadgeFormat(level.levelNumber))
                    LessonStatusBadge(status = levelNode.summary.status)
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = levelTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = FAdminColors.InkPrimary,
                  )
                  if (levelDesc.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = levelDesc,
                      style = MaterialTheme.typography.bodySmall,
                      color = FAdminColors.InkSecondary,
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "${strings.hierarchyModulesCountLabel(levelNode.totalModules)} · ${strings.hierarchyLessonsCountLabel(levelNode.summary.totalLessons)} · ${levelNode.summary.progressPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = FAdminColors.InkMuted,
                  )
                }
                IconButton(
                  onClick = { onToggleNodeExpanded(levelExpandedKey) },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("path_expand_level_${level.levelId}"),
                ) {
                  Icon(
                    imageVector = if (isLevelExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = levelTitle,
                    tint = FAdminColors.SapphireAccent,
                  )
                }
              }

              AnimatedVisibility(visible = isLevelExpanded) {
                Column(
                  modifier = Modifier.padding(top = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  if (levelNode.modules.isEmpty()) {
                    Text(
                      text = strings.curriculumNoChildrenBody,
                      style = MaterialTheme.typography.bodySmall,
                      color = FAdminColors.InkMuted,
                    )
                  } else {
                    levelNode.modules.forEach { moduleNode ->
                      val module = moduleNode.module
                      val moduleExpandedKey = "module:${module.moduleId}"
                      val isModuleExpanded = moduleExpandedKey in expandedNodeIds
                      val moduleTitle = localizedText(lang, module.title, module.titleFa)

                      Surface(
                        onClick = { onOpenModuleDetails(module.moduleId) },
                        shape = MaterialTheme.shapes.medium,
                        color = FAdminColors.CharcoalContainer,
                        border = BorderStroke(1.dp, FAdminColors.SlateBorder),
                        modifier = Modifier
                          .fillMaxWidth()
                          .testTag("path_module_card_${module.moduleId}"),
                      ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                          Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            Icon(
                              imageVector = Icons.Outlined.FolderOpen,
                              contentDescription = null,
                              tint = FAdminColors.SapphireAccent,
                              modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                              Text(
                                text = moduleTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = FAdminColors.InkPrimary,
                              )
                              Text(
                                text = "${strings.hierarchyChaptersCountLabel(moduleNode.totalChapters)} · ${strings.hierarchyLessonsCountLabel(moduleNode.summary.totalLessons)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FAdminColors.InkSecondary,
                              )
                            }
                            LessonStatusBadge(status = moduleNode.summary.status)
                            IconButton(
                              onClick = { onToggleNodeExpanded(moduleExpandedKey) },
                              modifier = Modifier
                                .size(48.dp)
                                .testTag("path_expand_module_${module.moduleId}"),
                            ) {
                              Icon(
                                imageVector = if (isModuleExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = moduleTitle,
                                tint = FAdminColors.InkSecondary,
                              )
                            }
                          }

                          AnimatedVisibility(visible = isModuleExpanded) {
                            Column(
                              modifier = Modifier.padding(top = 8.dp),
                              verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                              if (moduleNode.chapters.isEmpty()) {
                                Text(
                                  text = strings.curriculumNoChildrenBody,
                                  style = MaterialTheme.typography.bodySmall,
                                  color = FAdminColors.InkMuted,
                                )
                              } else {
                                moduleNode.chapters.forEach { chapterNode ->
                                  val chapter = chapterNode.chapter
                                  val chapterExpandedKey = "chapter:${chapter.chapterId}"
                                  val isChapterExpanded = chapterExpandedKey in expandedNodeIds
                                  val chapterTitle = localizedText(lang, chapter.title, chapter.titleFa)

                                  Surface(
                                    onClick = { onOpenChapterDetails(chapter.chapterId) },
                                    shape = MaterialTheme.shapes.small,
                                    color = FAdminColors.ObsidianElevated,
                                    border = BorderStroke(1.dp, FAdminColors.SlateBorderSubtle),
                                    modifier = Modifier
                                      .fillMaxWidth()
                                      .testTag("path_chapter_card_${chapter.chapterId}"),
                                  ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                      Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                      ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                          Text(
                                            text = chapterTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = FAdminColors.InkPrimary,
                                          )
                                          Text(
                                            text = strings.hierarchyLessonsCountLabel(chapterNode.summary.totalLessons),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FAdminColors.InkMuted,
                                          )
                                        }
                                        LessonStatusBadge(status = chapterNode.summary.status)
                                        IconButton(
                                          onClick = { onToggleNodeExpanded(chapterExpandedKey) },
                                          modifier = Modifier
                                            .size(48.dp)
                                            .testTag("path_expand_chapter_${chapter.chapterId}"),
                                        ) {
                                          Icon(
                                            imageVector = if (isChapterExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            contentDescription = chapterTitle,
                                            tint = FAdminColors.InkSecondary,
                                          )
                                        }
                                      }

                                      AnimatedVisibility(visible = isChapterExpanded) {
                                        Column(
                                          modifier = Modifier.padding(top = 6.dp),
                                          verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                          if (chapterNode.lessons.isEmpty()) {
                                            Text(
                                              text = strings.curriculumNoChildrenBody,
                                              style = MaterialTheme.typography.bodySmall,
                                              color = FAdminColors.InkMuted,
                                            )
                                          } else {
                                            chapterNode.lessons.forEach { lessonNode ->
                                              val lesson = lessonNode.lesson
                                              val lessonTitle = localizedText(lang, lesson.title, lesson.titleFa)
                                              val (accent, _) = statusColors(lessonNode.status)
                                              Surface(
                                                onClick = { onOpenLessonOverview(lesson.lessonId) },
                                                shape = MaterialTheme.shapes.small,
                                                color = FAdminColors.GraphiteSurface,
                                                border = BorderStroke(1.dp, FAdminColors.SlateBorderSubtle),
                                                modifier = Modifier
                                                  .fillMaxWidth()
                                                  .heightIn(min = 48.dp)
                                                  .testTag("path_lesson_row_${lesson.lessonId}"),
                                              ) {
                                                Row(
                                                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                                  verticalAlignment = Alignment.CenterVertically,
                                                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                  Icon(
                                                    imageVector = statusIcon(lessonNode.status),
                                                    contentDescription = statusLabel(lessonNode.status, strings),
                                                    tint = accent,
                                                    modifier = Modifier.size(18.dp),
                                                  )
                                                  Text(
                                                    text = lessonTitle,
                                                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                                                    color = FAdminColors.InkPrimary,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                  )
                                                  if (lesson.lessonId in bookmarkedLessonIds) {
                                                    Icon(
                                                      imageVector = Icons.Outlined.Bookmark,
                                                      contentDescription = strings.readerBookmarkSavedBadge,
                                                      tint = FAdminColors.SapphireAccent,
                                                      modifier = Modifier.size(16.dp),
                                                    )
                                                  }
                                                  LessonStatusBadge(status = lessonNode.status)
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
        }
      }
    }
  }
}

/** Screen 6: Courses */
@Composable
fun CoursesScreen(
  courses: List<CourseNode>,
  isLoading: Boolean,
  onOpenCourseDetails: (String?) -> Unit,
  onOpenContentManagement: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("courses_screen"),
    contentPadding = PaddingValues(spacing.screenPadding),
    verticalArrangement = Arrangement.spacedBy(spacing.md),
  ) {
    item {
      Column {
        Text(
          text = strings.coursesTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.coursesSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = FAdminColors.InkSecondary,
        )
      }
    }

    item {
      SapphireAccentCard {
        Text(
          text = strings.coursesAllAccountTypesNote,
          style = MaterialTheme.typography.bodyMedium,
          color = FAdminColors.InkPrimary,
        )
      }
    }

    when {
      isLoading && courses.isEmpty() -> {
        item { FAdminLoadingState() }
      }
      courses.isEmpty() -> {
        item {
          FAdminEmptyState(
            title = strings.coursesEmptyTitle,
            description = strings.coursesEmptyBody,
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            showVaultArtwork = true,
            actionLabel = strings.learningPathGoToImport,
            onAction = onOpenContentManagement,
            actionTestTag = "courses_open_content_btn",
          )
        }
      }
      else -> {
        items(courses, key = { it.course.courseId }) { courseNode ->
          val course = courseNode.course
          val title = localizedText(lang, course.title, course.titleFa)
          val subtitle = localizedText(lang, course.subtitle, course.subtitleFa)
          ObsidianCard(
            modifier = Modifier.testTag("course_card_${course.courseId}"),
            onClick = { onOpenCourseDetails(course.courseId) },
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = FAdminColors.InkPrimary,
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.size(8.dp))
              LessonStatusBadge(status = courseNode.summary.status)
            }
            if (subtitle.isNotBlank()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = FAdminColors.InkSecondary,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            HierarchySummaryProgressBar(summary = courseNode.summary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "${strings.courseLevelsCountLabel(courseNode.totalLevels)} · ${strings.hierarchyModulesCountLabel(courseNode.totalModules)} · ${strings.hierarchyChaptersCountLabel(courseNode.totalChapters)} · ${strings.hierarchyLessonsCountLabel(courseNode.summary.totalLessons)} (${courseNode.summary.progressPercent}%)",
              style = MaterialTheme.typography.labelSmall,
              color = FAdminColors.InkSecondary,
            )
          }
        }
      }
    }
  }
}

/** Screen 7: Course Details */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseDetailsScreen(
  resourceState: CurriculumResourceState<CourseDetailData>,
  onBack: () -> Unit,
  onOpenLevelDetails: (String) -> Unit,
  onOpenContentManagement: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.courseDetailsTitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("course_details_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      when (resourceState) {
        is CurriculumResourceState.Loading -> {
          item { FAdminLoadingState() }
        }
        is CurriculumResourceState.Empty,
        is CurriculumResourceState.Missing,
        is CurriculumResourceState.Error -> {
          item {
            FAdminEmptyState(
              title = strings.courseDetailsEmptyTitle,
              description = strings.courseDetailsEmptyBody,
              icon = Icons.Outlined.Layers,
              actionLabel = strings.learningPathGoToImport,
              onAction = onOpenContentManagement,
            )
          }
        }
        is CurriculumResourceState.Success -> {
          val courseNode = resourceState.data.courseNode
          val course = courseNode.course
          val title = localizedText(lang, course.title, course.titleFa)
          val subtitle = localizedText(lang, course.subtitle, course.subtitleFa)

          item {
            SapphireAccentCard(
              modifier = Modifier.testTag("course_details_header"),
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
                LessonStatusBadge(status = courseNode.summary.status)
              }
              if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = FAdminColors.InkSecondary,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              HierarchySummaryProgressBar(summary = courseNode.summary)
              Spacer(modifier = Modifier.height(10.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StatusPill(text = strings.courseLevelsCountLabel(courseNode.totalLevels))
                StatusPill(text = strings.hierarchyModulesCountLabel(courseNode.totalModules))
                StatusPill(text = strings.hierarchyChaptersCountLabel(courseNode.totalChapters))
                StatusPill(text = strings.hierarchyLessonsCountLabel(courseNode.summary.totalLessons))
              }
              if (course.targetAccountTypes.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = "${strings.curriculumAccountScopeLabel}: ${course.targetAccountTypes}",
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.InkSecondary,
                )
              }
            }
          }

          if (courseNode.objectives.isNotEmpty()) {
            item {
              ObjectivesListCard(
                objectives = courseNode.objectives,
                lang = lang,
                strings = strings,
              )
            }
          }

          item {
            SectionHeader(title = strings.curriculumLevelsSectionTitle)
          }

          if (courseNode.levels.isEmpty()) {
            item {
              FAdminEmptyState(
                title = strings.curriculumLevelsSectionTitle,
                description = strings.curriculumNoChildrenBody,
                icon = Icons.Outlined.Layers,
              )
            }
          } else {
            items(courseNode.levels, key = { it.level.levelId }) { levelNode ->
              val level = levelNode.level
              val levelTitle = localizedText(lang, level.title, level.titleFa)
              val levelDesc = localizedText(lang, level.description, level.descriptionFa)
              ObsidianCard(
                modifier = Modifier.testTag("course_detail_level_${level.levelId}"),
                onClick = { onOpenLevelDetails(level.levelId) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = levelTitle,
                      style = MaterialTheme.typography.titleMedium,
                      color = FAdminColors.InkPrimary,
                    )
                    if (levelDesc.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = levelDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = FAdminColors.InkSecondary,
                      )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = "${strings.hierarchyModulesCountLabel(levelNode.totalModules)} · ${strings.hierarchyChaptersCountLabel(levelNode.totalChapters)} · ${strings.hierarchyLessonsCountLabel(levelNode.summary.totalLessons)} (${levelNode.summary.progressPercent}%)",
                      style = MaterialTheme.typography.labelSmall,
                      color = FAdminColors.InkMuted,
                    )
                  }
                  Spacer(modifier = Modifier.size(8.dp))
                  LessonStatusBadge(status = levelNode.summary.status)
                }
              }
            }
          }
        }
      }
    }
  }
}
