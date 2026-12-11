package com.example.ui.screens.learning

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.example.core.designsystem.components.FAdminLoadingState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.FAdminTextField
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.SecondaryCharcoalButton
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.core.localization.formatLocalizedDateTime
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonAdjacentRef
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.curriculum.LessonReaderData
import com.example.data.local.db.entity.LessonNoteEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.repository.LessonCompletionBlocker
import com.example.data.repository.LessonCompletionOutcome
import com.example.domain.lesson.LessonContentBlockParser
import com.example.domain.lesson.ParsedLessonBlock
import com.example.ui.screens.study.LinkedAssessmentCard
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

private const val KEY_END_OF_LESSON_MARKER = "end_of_lesson_marker"
private const val BLOCK_KEY_PREFIX = "lesson_block_item_"

@OptIn(ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun LessonReaderScreen(
  resourceState: CurriculumResourceState<LessonReaderData>,
  lastCompletionOutcome: LessonCompletionOutcome?,
  onClearCompletionOutcome: () -> Unit,
  onBack: () -> Unit,
  onNavigateToLesson: (String) -> Unit,
  onReturnToChapter: (String) -> Unit,
  onReturnToCurriculum: () -> Unit,
  onRecordReadingProgress: (
    lessonId: String,
    lastReadBlockIndex: Int,
    lastReadContentId: String?,
    lastScrollOffset: Int,
    totalBlocks: Int,
    reachedEnd: Boolean,
    additionalTimeSpentSeconds: Long,
  ) -> Unit,
  onSetExerciseCompleted: (lessonId: String, exerciseId: String, completed: Boolean) -> Unit,
  onCompleteLesson: (lessonId: String, confirmed: Boolean, additionalTimeSpentSeconds: Long) -> Unit,
  onSetBookmarked: (lessonId: String, bookmarked: Boolean) -> Unit,
  onAddNote: (lessonId: String, noteText: String) -> Unit,
  onUpdateNote: (noteId: Long, noteText: String) -> Unit,
  onDeleteNote: (noteId: Long) -> Unit,
  onOpenAssessment: (String) -> Unit = {},
  showLearningTips: Boolean = true,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val lang = LocalAppLanguage.current

  val readerData = (resourceState as? CurriculumResourceState.Success)?.data
  val isLocked = readerData?.lessonNode?.status == LessonProgressStatus.LOCKED

  val topTitle = readerData?.lessonNode?.lesson?.let {
    localizedText(lang, it.title, it.titleFa)
  } ?: strings.readerTitleFallback

  val topSubtitle = readerData?.let { data ->
    "${localizedText(lang, data.course.title, data.course.titleFa)} · ${localizedText(lang, data.level.title, data.level.titleFa)}"
  }

  var showNotesDialog by rememberSaveable(readerData?.lessonNode?.lesson?.lessonId) {
    mutableStateOf(false)
  }
  var showCompletionConfirmDialog by rememberSaveable(readerData?.lessonNode?.lesson?.lessonId) {
    mutableStateOf(false)
  }
  var lockedNextHintVisible by rememberSaveable(readerData?.lessonNode?.lesson?.lessonId) {
    mutableStateOf(false)
  }

  val parsedBlocks = remember(readerData?.contents, lang) {
    readerData?.contents?.let { LessonContentBlockParser.parseBlocks(it, lang) }.orEmpty()
  }

  val lessonId = readerData?.lessonNode?.lesson?.lessonId
  val listState = rememberLazyListState()

  val latestOnRecordProgress by rememberUpdatedState(onRecordReadingProgress)
  val latestBlocks by rememberUpdatedState(parsedBlocks)
  val latestReaderData by rememberUpdatedState(readerData)

  var sessionStartMillis by remember(lessonId) { mutableLongStateOf(System.currentTimeMillis()) }
  var lastSavedSecondMarkMillis by remember(lessonId) { mutableLongStateOf(sessionStartMillis) }
  var hasRestoredPosition by remember(lessonId) { mutableStateOf(false) }

  LaunchedEffect(lessonId) {
    lockedNextHintVisible = false
    onClearCompletionOutcome()
  }

  // One-shot restore of saved reading position when unlocked lesson opens.
  val showNativeWorkflowTip = showLearningTips && !isLocked && readerData != null && !readerData.isDeprecatedArchive
  val headerItemsBeforeBlocks = 1 +
    (if (readerData?.isDeprecatedArchive == true) 1 else 0) +
    (if ((readerData?.lessonNode?.objectives?.isNotEmpty()) == true) 1 else 0) +
    (if (showNativeWorkflowTip) 1 else 0)
  LaunchedEffect(lessonId, isLocked, parsedBlocks.size, headerItemsBeforeBlocks) {
    val data = readerData ?: return@LaunchedEffect
    if (hasRestoredPosition) return@LaunchedEffect
    if (isLocked) {
      hasRestoredPosition = true
      return@LaunchedEffect
    }
    val savedProgress = data.lessonNode.progress
    if (savedProgress != null &&
      parsedBlocks.isNotEmpty() &&
      (savedProgress.lastReadBlockIndex > 0 || savedProgress.lastScrollOffset > 0)
    ) {
      val targetBlockIndex = savedProgress.lastReadBlockIndex.coerceIn(0, parsedBlocks.lastIndex)
      val targetLazyIndex = (headerItemsBeforeBlocks + targetBlockIndex).coerceAtLeast(0)
      listState.scrollToItem(
        index = targetLazyIndex,
        scrollOffset = savedProgress.lastScrollOffset.coerceAtLeast(0),
      )
    }
    hasRestoredPosition = true
  }

  // Persist scroll progress and end-reached state cleanly without modifying locked/missing lessons.
  LaunchedEffect(lessonId, isLocked, hasRestoredPosition) {
    if (lessonId == null || isLocked || !hasRestoredPosition) return@LaunchedEffect

    // Immediately record immediate end-reached transition, debounce regular scroll updates.
    snapshotFlow {
      extractScrollProgressSnapshot(
        listState = listState,
        blocks = latestBlocks,
        headerItemsBeforeBlocks = headerItemsBeforeBlocks,
      )
    }
      .distinctUntilChanged()
      .debounce { snapshot -> if (snapshot.reachedEnd) 0L else 350L }
      .collect { snapshot ->
        val data = latestReaderData ?: return@collect
        if (data.lessonNode.status == LessonProgressStatus.LOCKED || data.isDeprecatedArchive) return@collect
        val hasValidContent = LessonContentBlockParser.hasValidReadableContent(latestBlocks)
        if (!hasValidContent) return@collect
        val now = System.currentTimeMillis()
        val deltaSec = ((now - lastSavedSecondMarkMillis) / 1000L).coerceIn(0L, 300L)
        if (deltaSec > 0L) lastSavedSecondMarkMillis = now
        latestOnRecordProgress(
          lessonId,
          snapshot.blockIndex,
          snapshot.contentId,
          snapshot.scrollOffset,
          latestBlocks.size,
          snapshot.reachedEnd && hasValidContent,
          deltaSec,
        )
      }
  }

  // Flush final position & time spent when leaving an unlocked reader screen.
  DisposableEffect(lessonId, isLocked) {
    onDispose {
      val data = latestReaderData
      val hasValidContent = LessonContentBlockParser.hasValidReadableContent(latestBlocks)
      if (lessonId != null &&
        data != null &&
        data.lessonNode.status != LessonProgressStatus.LOCKED &&
        !data.isDeprecatedArchive &&
        hasValidContent
      ) {
        val snapshot = extractScrollProgressSnapshot(
          listState = listState,
          blocks = latestBlocks,
          headerItemsBeforeBlocks = headerItemsBeforeBlocks,
        )
        val now = System.currentTimeMillis()
        val deltaSec = ((now - lastSavedSecondMarkMillis) / 1000L).coerceIn(0L, 300L)
        latestOnRecordProgress(
          lessonId,
          snapshot.blockIndex,
          snapshot.contentId,
          snapshot.scrollOffset,
          latestBlocks.size,
          snapshot.reachedEnd && hasValidContent,
          deltaSec,
        )
      }
    }
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = topTitle,
        subtitle = topSubtitle,
        onBack = onBack,
        actions = {
          if (readerData != null && !isLocked) {
            IconButton(
              onClick = {
                onSetBookmarked(readerData.lessonNode.lesson.lessonId, !readerData.isBookmarked)
              },
              enabled = readerData.isBookmarked || !readerData.isDeprecatedArchive,
              modifier = Modifier
                .size(48.dp)
                .testTag("lesson_bookmark_btn"),
            ) {
              Icon(
                imageVector = if (readerData.isBookmarked) {
                  Icons.Outlined.Bookmark
                } else {
                  Icons.Outlined.BookmarkBorder
                },
                contentDescription = if (readerData.isBookmarked) {
                  strings.readerBookmarkRemoveDesc
                } else {
                  strings.readerBookmarkAddDesc
                },
                tint = if (readerData.isBookmarked) FAdminColors.SapphireAccent else FAdminColors.InkPrimary,
              )
            }

            IconButton(
              onClick = { showNotesDialog = true },
              modifier = Modifier
                .size(48.dp)
                .testTag("lesson_notes_btn"),
            ) {
              BadgedBox(
                badge = {
                  if (readerData.notes.isNotEmpty()) {
                    Badge(
                      containerColor = FAdminColors.IndigoPrimary,
                      contentColor = FAdminColors.InkPrimary,
                    ) {
                      Text("${readerData.notes.size}")
                    }
                  }
                },
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.StickyNote2,
                  contentDescription = strings.readerNotesButtonDesc,
                  tint = if (readerData.notes.isNotEmpty()) FAdminColors.SapphireAccent else FAdminColors.InkPrimary,
                )
              }
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("lesson_reader_screen"),
    ) {
      when (resourceState) {
        is CurriculumResourceState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            FAdminLoadingState()
          }
        }

        is CurriculumResourceState.Empty,
        is CurriculumResourceState.Missing,
        is CurriculumResourceState.Error -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(spacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
          ) {
            FAdminEmptyState(
              title = strings.hierarchyMissingTitle,
              description = strings.hierarchyMissingBody,
              icon = Icons.AutoMirrored.Outlined.MenuBook,
              actionLabel = strings.readerReturnToCurriculumAction,
              onAction = onReturnToCurriculum,
              actionTestTag = "lesson_missing_return_curriculum_btn",
            )
          }
        }

        is CurriculumResourceState.Success -> {
          val data = resourceState.data
          val lesson = data.lessonNode.lesson
          val chapter = data.chapter

          if (data.lessonNode.status == LessonProgressStatus.LOCKED) {
            LockedLessonGateView(
              data = data,
              lang = lang,
              onReturnToChapter = { onReturnToChapter(chapter.chapterId) },
              onReturnToCurriculum = onReturnToCurriculum,
              modifier = Modifier
                .fillMaxSize()
                .padding(spacing.screenPadding),
            )
          } else {
            val savedProgress = data.lessonNode.progress
            val hasValidContent = remember(parsedBlocks) {
              LessonContentBlockParser.hasValidReadableContent(parsedBlocks)
            }
            val liveSnapshot by remember(listState, parsedBlocks, headerItemsBeforeBlocks) {
              derivedStateOf {
                extractScrollProgressSnapshot(
                  listState = listState,
                  blocks = parsedBlocks,
                  headerItemsBeforeBlocks = headerItemsBeforeBlocks,
                )
              }
            }
            val reachedEnd = hasValidContent && (
              (savedProgress?.reachedEnd == true) ||
                liveSnapshot.reachedEnd ||
                data.lessonNode.status == LessonProgressStatus.COMPLETED
              )
            val displayPercent = when {
              data.lessonNode.status == LessonProgressStatus.COMPLETED -> 100
              parsedBlocks.isEmpty() || !hasValidContent -> 0
              else -> maxOf(
                savedProgress?.completionPercent ?: 0,
                if (reachedEnd) 95 else (((liveSnapshot.blockIndex + 1).toFloat() / parsedBlocks.size) * 95f).toInt(),
              ).coerceIn(0, 99)
            }
            val currentSection = if (parsedBlocks.isEmpty()) 0 else (liveSnapshot.blockIndex + 1).coerceIn(1, parsedBlocks.size)

            // Sticky Reading Progress Header
            ReaderProgressStickyBar(
              percent = displayPercent,
              currentSection = currentSection,
              totalSections = parsedBlocks.size,
              isBookmarked = data.isBookmarked,
              reachedEnd = reachedEnd,
            )

            val doneExerciseIds = remember(savedProgress?.completedExercisesJson) {
              LessonContentBlockParser.parseCompletedExerciseIds(savedProgress?.completedExercisesJson.orEmpty())
            }
            val allExercisesCompleted = remember(data.practicalExercises, doneExerciseIds) {
              data.practicalExercises.isEmpty() ||
                data.practicalExercises.all { it.exerciseId in doneExerciseIds }
            }

            LazyColumn(
              state = listState,
              modifier = Modifier
                .fillMaxSize()
                .testTag("lesson_reader_content_list"),
              contentPadding = PaddingValues(spacing.screenPadding),
              verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
              // 0: Hierarchy Context + Lesson Metadata Header
              item(key = "lesson_reader_header") {
                LessonReaderContextHeader(
                  data = data,
                  lang = lang,
                )
              }

              if (data.isDeprecatedArchive) {
                item(key = "lesson_reader_archived_banner") {
                  ObsidianCard(
                    modifier = Modifier.testTag("lesson_reader_archived_banner"),
                    containerColor = FAdminColors.AmberContainer.copy(alpha = 0.55f),
                    borderColor = FAdminColors.AmberWarning.copy(alpha = 0.55f),
                    contentPadding = 14.dp,
                  ) {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      verticalAlignment = Alignment.Top,
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = strings.archivedLessonBadge,
                        tint = FAdminColors.AmberWarning,
                        modifier = Modifier.size(20.dp),
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = strings.archivedLessonReaderTitle,
                          style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                          color = FAdminColors.AmberWarning,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                          text = strings.archivedLessonReaderBody,
                          style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                          color = FAdminColors.InkPrimary,
                        )
                      }
                    }
                  }
                }
              }

              // 1: Learning Objectives (when present)
              if (data.lessonNode.objectives.isNotEmpty()) {
                item(key = "lesson_reader_objectives") {
                  ObjectivesListCard(
                    objectives = data.lessonNode.objectives,
                    lang = lang,
                    strings = strings,
                  )
                }
              }

              // Optional Native Workflow Tip (controlled by StudyPreferences.showLearningTips)
              if (showNativeWorkflowTip) {
                item(key = "lesson_reader_native_workflow_tip") {
                  ObsidianCard(
                    modifier = Modifier.testTag("lesson_native_workflow_tip_card"),
                    containerColor = FAdminColors.SapphireContainer.copy(alpha = 0.42f),
                    borderColor = FAdminColors.SapphireAccent.copy(alpha = 0.45f),
                    contentPadding = spacing.cardPadding,
                  ) {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      verticalAlignment = Alignment.Top,
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = FAdminColors.SapphireAccent,
                        modifier = Modifier.size(20.dp),
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = strings.readerNativeWorkflowTipTitle,
                          style = MaterialTheme.typography.titleSmall,
                          color = FAdminColors.SapphireBright,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                          text = strings.readerNativeWorkflowTipBody,
                          style = MaterialTheme.typography.bodySmall,
                          color = FAdminColors.InkSecondary,
                        )
                      }
                    }
                  }
                }
              }

              // 2..N: Lesson Content Blocks or Empty Content State
              if (parsedBlocks.isEmpty()) {
                item(key = "lesson_reader_empty_content") {
                  FAdminEmptyState(
                    title = strings.readerContentEmptyTitle,
                    description = strings.readerContentEmptyBody,
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    modifier = Modifier.testTag("lesson_reader_empty_content"),
                  )
                }
              } else {
                itemsIndexed(
                  items = parsedBlocks,
                  key = { index, _ -> "$BLOCK_KEY_PREFIX$index" },
                ) { _, block ->
                  LessonContentBlockView(block = block)
                }
              }

              // Practical Exercises Section (if defined in Room for this lesson)
              if (data.practicalExercises.isNotEmpty()) {
                item(key = "lesson_reader_exercises") {
                  PracticalExercisesCard(
                    exercises = data.practicalExercises,
                    doneIds = doneExerciseIds,
                    lang = lang,
                    onToggleExercise = { exerciseId, done ->
                      onSetExerciseCompleted(lesson.lessonId, exerciseId, done)
                    },
                  )
                }
              }

              // Explicit End-of-Lesson Marker
              item(key = KEY_END_OF_LESSON_MARKER) {
                EndOfLessonMarkerRow(
                  reachedEnd = reachedEnd,
                  modifier = Modifier.testTag(KEY_END_OF_LESSON_MARKER),
                )
              }

              // Completion Card
              item(key = "lesson_reader_completion_card") {
                LessonCompletionSectionCard(
                  status = data.lessonNode.status,
                  completedAt = savedProgress?.completedAt,
                  hasValidContent = hasValidContent,
                  reachedEnd = reachedEnd,
                  allExercisesCompleted = allExercisesCompleted,
                  isDeprecatedArchive = data.isDeprecatedArchive,
                  completionOutcome = lastCompletionOutcome,
                  onRequestConfirm = { showCompletionConfirmDialog = true },
                )
              }

              // Linked Lesson Assessments (if present in Room)
              if (data.assessments.isNotEmpty()) {
                item(key = "lesson_reader_assessments") {
                  Column(
                    modifier = Modifier.testTag("lesson_reader_assessments_section"),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                  ) {
                    SectionHeader(title = strings.lessonAssessmentSectionTitle)
                    data.assessments.forEach { summary ->
                      LinkedAssessmentCard(
                        summary = summary,
                        onClick = onOpenAssessment,
                      )
                    }
                  }
                }
              }

              // Local Personal Notes Preview Card (quick access in addition to top-bar button)
              item(key = "lesson_reader_notes_card") {
                PersonalNotesPreviewCard(
                  notes = data.notes,
                  onOpenNotes = { showNotesDialog = true },
                )
              }

              // Lesson Footer Navigation (Prev / Next / Return to Chapter / Return to Curriculum)
              item(key = "lesson_reader_footer_nav") {
                LessonReaderNavigationFooter(
                  previousLesson = data.previousLesson,
                  nextLesson = data.nextLesson,
                  lang = lang,
                  showNextLockedHint = lockedNextHintVisible,
                  onOpenLesson = { target ->
                    if (target.status == LessonProgressStatus.LOCKED) {
                      lockedNextHintVisible = true
                    } else {
                      lockedNextHintVisible = false
                      onNavigateToLesson(target.lessonId)
                    }
                  },
                  onReturnToChapter = { onReturnToChapter(chapter.chapterId) },
                  onReturnToCurriculum = onReturnToCurriculum,
                )
              }
            }

            if (showCompletionConfirmDialog) {
              AlertDialog(
                onDismissRequest = { showCompletionConfirmDialog = false },
                containerColor = FAdminColors.GraphiteSurface,
                titleContentColor = FAdminColors.InkPrimary,
                textContentColor = FAdminColors.InkSecondary,
                modifier = Modifier.testTag("lesson_completion_confirm_dialog"),
                title = { Text(strings.readerConfirmCompletionTitle) },
                text = { Text(strings.readerConfirmCompletionBody) },
                confirmButton = {
                  PrimarySapphireButton(
                    text = strings.readerConfirmCompletionAction,
                    onClick = {
                      showCompletionConfirmDialog = false
                      val now = System.currentTimeMillis()
                      val deltaSec = ((now - lastSavedSecondMarkMillis) / 1000L).coerceIn(0L, 300L)
                      lastSavedSecondMarkMillis = now
                      onCompleteLesson(lesson.lessonId, true, deltaSec)
                    },
                    testTag = "lesson_completion_confirm_btn",
                  )
                },
                dismissButton = {
                  TextButton(
                    onClick = { showCompletionConfirmDialog = false },
                    modifier = Modifier.testTag("lesson_completion_cancel_btn"),
                  ) {
                    Text(strings.cancelAction, color = FAdminColors.InkSecondary)
                  }
                },
              )
            }

            if (showNotesDialog) {
              LessonNotesDialog(
                notes = data.notes,
                onDismiss = { showNotesDialog = false },
                onAddNote = { text -> onAddNote(lesson.lessonId, text) },
                onUpdateNote = onUpdateNote,
                onDeleteNote = onDeleteNote,
              )
            }
          }
        }
      }
    }
  }
}

private data class ScrollProgressSnapshot(
  val blockIndex: Int,
  val contentId: String?,
  val scrollOffset: Int,
  val reachedEnd: Boolean,
)

private fun extractScrollProgressSnapshot(
  listState: LazyListState,
  blocks: List<ParsedLessonBlock>,
  headerItemsBeforeBlocks: Int,
): ScrollProgressSnapshot {
  val visibleItems = listState.layoutInfo.visibleItemsInfo
  val reachedEndMarker = visibleItems.any { it.key == KEY_END_OF_LESSON_MARKER }
  val visibleBlockIndices = visibleItems.mapNotNull { info ->
    val key = info.key as? String ?: return@mapNotNull null
    if (key.startsWith(BLOCK_KEY_PREFIX)) {
      key.removePrefix(BLOCK_KEY_PREFIX).toIntOrNull()
    } else {
      null
    }
  }

  val blockIndex = when {
    blocks.isEmpty() -> 0
    reachedEndMarker -> blocks.lastIndex
    visibleBlockIndices.isNotEmpty() -> visibleBlockIndices.first().coerceIn(0, blocks.lastIndex)
    else -> (listState.firstVisibleItemIndex - headerItemsBeforeBlocks).coerceIn(0, blocks.lastIndex)
  }
  val contentId = blocks.getOrNull(blockIndex)?.contentId
  val offset = if (
    blocks.isNotEmpty() &&
    !reachedEndMarker &&
    listState.firstVisibleItemIndex >= headerItemsBeforeBlocks &&
    listState.firstVisibleItemIndex < headerItemsBeforeBlocks + blocks.size
  ) {
    listState.firstVisibleItemScrollOffset.coerceAtLeast(0)
  } else {
    0
  }

  return ScrollProgressSnapshot(
    blockIndex = blockIndex,
    contentId = contentId,
    scrollOffset = offset,
    reachedEnd = blocks.isNotEmpty() && reachedEndMarker,
  )
}

@Composable
private fun ReaderProgressStickyBar(
  percent: Int,
  currentSection: Int,
  totalSections: Int,
  isBookmarked: Boolean,
  reachedEnd: Boolean,
) {
  val strings = LocalFAdminStrings.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(FAdminColors.ObsidianElevated)
      .padding(horizontal = 16.dp, vertical = 10.dp)
      .testTag("lesson_reading_progress_bar"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = strings.readerProgressLabel(percent),
          style = MaterialTheme.typography.labelMedium,
          color = FAdminColors.SapphireAccent,
        )
        if (totalSections > 0) {
          Text(
            text = "· ${strings.readerBlockCounterLabel(currentSection, totalSections)}",
            style = MaterialTheme.typography.labelSmall,
            color = FAdminColors.InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isBookmarked) {
          StatusPill(
            text = strings.readerBookmarkSavedBadge,
            accentColor = FAdminColors.SapphireBright,
            containerColor = FAdminColors.SapphireContainer,
          )
        }
        if (reachedEnd) {
          StatusPill(
            text = strings.readerEndReachedBadge,
            accentColor = FAdminColors.EmeraldSuccess,
            containerColor = FAdminColors.EmeraldContainer,
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    LinearProgressIndicator(
      progress = { (percent / 100f).coerceIn(0f, 1f) },
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(RoundedCornerShape(3.dp))
        .semantics {
          contentDescription = strings.progressPercentContentDescription(percent)
        },
      color = if (percent >= 100) FAdminColors.EmeraldSuccess else FAdminColors.SapphireAccent,
      trackColor = FAdminColors.CharcoalHigh,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonReaderContextHeader(
  data: LessonReaderData,
  lang: AppLanguage,
) {
  val strings = LocalFAdminStrings.current
  val lesson = data.lessonNode.lesson
  val courseTitle = localizedText(lang, data.course.title, data.course.titleFa)
  val levelTitle = localizedText(lang, data.level.title, data.level.titleFa)
  val moduleTitle = localizedText(lang, data.module.title, data.module.titleFa)
  val chapterTitle = localizedText(lang, data.chapter.title, data.chapter.titleFa)
  val lessonTitle = localizedText(lang, lesson.title, lesson.titleFa)
  val summary = localizedText(lang, lesson.summary, lesson.summaryFa)

  SapphireAccentCard(
    modifier = Modifier.testTag("lesson_reader_hierarchy_header"),
  ) {
    Text(
      text = "$courseTitle › $levelTitle › $moduleTitle › $chapterTitle",
      style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content),
      color = FAdminColors.SapphireAccent,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Text(
        text = lessonTitle,
        style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkPrimary,
        modifier = Modifier.weight(1f),
      )
      Spacer(modifier = Modifier.width(8.dp))
      LessonStatusBadge(status = data.lessonNode.status)
    }
    if (summary.isNotBlank()) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = summary,
        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (data.isDeprecatedArchive) {
        StatusPill(
          text = strings.archivedLessonBadge,
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
          modifier = Modifier.testTag("lesson_reader_archived_pill"),
        )
      }
      StatusPill(text = strings.hierarchyMinutesLabel(lesson.estimatedMinutes))
      StatusPill(text = strings.lessonDifficultyLabel(lesson.difficulty))
    }
  }
}

@Composable
private fun LockedLessonGateView(
  data: LessonReaderData,
  lang: AppLanguage,
  onReturnToChapter: () -> Unit,
  onReturnToCurriculum: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalFAdminStrings.current
  val lessonTitle = localizedText(lang, data.lessonNode.lesson.title, data.lessonNode.lesson.titleFa)
  val chapterTitle = localizedText(lang, data.chapter.title, data.chapter.titleFa)

  Column(
    modifier = modifier.testTag("lesson_reader_locked_state"),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    ObsidianCard(
      containerColor = FAdminColors.GraphiteSurface,
      borderColor = FAdminColors.SlateBorder,
      contentPadding = 22.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(FAdminColors.CharcoalContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = strings.readerLockedTitle,
            tint = FAdminColors.AmberWarning,
            modifier = Modifier.size(28.dp),
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = lessonTitle,
          style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = chapterTitle,
          style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkMuted,
        )
        Spacer(modifier = Modifier.height(12.dp))
        StatusPill(
          text = strings.readerLockedTitle,
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = strings.readerLockedBody,
          style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkSecondary,
        )
        Spacer(modifier = Modifier.height(18.dp))
        PrimarySapphireButton(
          text = strings.readerReturnToChapterAction,
          onClick = onReturnToChapter,
          icon = Icons.Outlined.FolderOpen,
          modifier = Modifier.fillMaxWidth(),
          testTag = "locked_return_chapter_btn",
        )
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryCharcoalButton(
          text = strings.readerReturnToCurriculumAction,
          onClick = onReturnToCurriculum,
          icon = Icons.Outlined.Route,
          modifier = Modifier.fillMaxWidth(),
          testTag = "locked_return_curriculum_btn",
        )
      }
    }
  }
}

@Composable
private fun PracticalExercisesCard(
  exercises: List<PracticalExerciseEntity>,
  doneIds: Set<String>,
  lang: AppLanguage,
  onToggleExercise: (exerciseId: String, completed: Boolean) -> Unit,
) {
  val strings = LocalFAdminStrings.current
  ObsidianCard(
    modifier = Modifier.testTag("lesson_exercises_card"),
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = FAdminColors.IndigoPrimary.copy(alpha = 0.45f),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.TaskAlt,
        contentDescription = strings.readerExercisesSectionTitle,
        tint = FAdminColors.SapphireAccent,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = strings.readerExercisesSectionTitle,
        style = MaterialTheme.typography.titleMedium,
        color = FAdminColors.InkPrimary,
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = strings.readerExercisesChecklistHint,
      style = MaterialTheme.typography.bodySmall,
      color = FAdminColors.InkSecondary,
    )
    Spacer(modifier = Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      exercises.forEach { exercise ->
        val isDone = exercise.exerciseId in doneIds
        val exTitle = localizedText(lang, exercise.title, exercise.titleFa)
        val exInstructions = localizedText(lang, exercise.instructions, exercise.instructionsFa)
        val checklistItems = remember(exercise.checklistJson) {
          LessonContentBlockParser.parseChecklistItems(exercise.checklistJson)
        }

        Surface(
          shape = MaterialTheme.shapes.medium,
          color = if (isDone) FAdminColors.EmeraldContainer.copy(alpha = 0.4f) else FAdminColors.CharcoalContainer,
          border = BorderStroke(
            1.dp,
            if (isDone) FAdminColors.EmeraldSuccess.copy(alpha = 0.5f) else FAdminColors.SlateBorderSubtle,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleExercise(exercise.exerciseId, !isDone) },
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Checkbox(
              checked = isDone,
              onCheckedChange = { checked -> onToggleExercise(exercise.exerciseId, checked) },
              colors = CheckboxDefaults.colors(
                checkedColor = FAdminColors.EmeraldSuccess,
                uncheckedColor = FAdminColors.InkSecondary,
                checkmarkColor = FAdminColors.ObsidianDeep,
              ),
              modifier = Modifier
                .semantics { contentDescription = strings.readerExerciseToggleHint(exTitle) }
                .testTag("lesson_exercise_checkbox_${exercise.exerciseId}"),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = exTitle,
                style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                color = FAdminColors.InkPrimary,
              )
              if (exInstructions.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = exInstructions,
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkSecondary,
                )
              }
              if (checklistItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                checklistItems.forEach { step ->
                  Text(
                    text = "• $step",
                    style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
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
private fun EndOfLessonMarkerRow(
  reachedEnd: Boolean,
  modifier: Modifier = Modifier,
) {
  val strings = LocalFAdminStrings.current
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    HorizontalDivider(modifier = Modifier.weight(1f), color = FAdminColors.SlateBorder)
    StatusPill(
      text = strings.readerEndReachedBadge,
      accentColor = if (reachedEnd) FAdminColors.EmeraldSuccess else FAdminColors.InkMuted,
      containerColor = if (reachedEnd) FAdminColors.EmeraldContainer else FAdminColors.CharcoalContainer,
    )
    HorizontalDivider(modifier = Modifier.weight(1f), color = FAdminColors.SlateBorder)
  }
}

@Composable
private fun LessonCompletionSectionCard(
  status: LessonProgressStatus,
  completedAt: Long?,
  hasValidContent: Boolean,
  reachedEnd: Boolean,
  allExercisesCompleted: Boolean,
  isDeprecatedArchive: Boolean,
  completionOutcome: LessonCompletionOutcome?,
  onRequestConfirm: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val lang = LocalAppLanguage.current
  val validCompletedAt = completedAt?.takeIf { status == LessonProgressStatus.COMPLETED && it > 0L }

  if (validCompletedAt != null) {
    val formattedDate = remember(validCompletedAt, lang) {
      formatLocalizedDateTime(validCompletedAt, lang)
    }
    ObsidianCard(
      modifier = Modifier.testTag("lesson_completed_card"),
      containerColor = FAdminColors.EmeraldContainer.copy(alpha = 0.48f),
      borderColor = FAdminColors.EmeraldSuccess.copy(alpha = 0.55f),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.CheckCircle,
          contentDescription = strings.readerCompletedStatusTitle,
          tint = FAdminColors.EmeraldSuccess,
          modifier = Modifier.size(26.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = strings.readerCompletedStatusTitle,
            style = MaterialTheme.typography.titleMedium,
            color = FAdminColors.EmeraldSuccess,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = strings.readerCompletedTimestampLabel(formattedDate),
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.InkPrimary,
          )
          if (completionOutcome is LessonCompletionOutcome.Completed &&
            completionOutcome.unlockedNextLessonId != null
          ) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = strings.readerNextUnlockedHint,
              style = MaterialTheme.typography.labelMedium,
              color = FAdminColors.SapphireAccent,
            )
          }
        }
      }
    }
    return
  }

  val blockerMessage = when {
    isDeprecatedArchive -> strings.archivedLessonCompletionNote
    !hasValidContent -> strings.readerCompletionBlockedContent
    !reachedEnd -> strings.readerCompletionBlockedEnd
    !allExercisesCompleted -> strings.readerCompletionBlockedExercises
    completionOutcome is LessonCompletionOutcome.Blocked -> when (completionOutcome.reason) {
      LessonCompletionBlocker.MISSING_CONTENT -> strings.readerCompletionBlockedContent
      LessonCompletionBlocker.END_NOT_REACHED -> strings.readerCompletionBlockedEnd
      LessonCompletionBlocker.PENDING_EXERCISES -> strings.readerCompletionBlockedExercises
      LessonCompletionBlocker.LESSON_LOCKED -> strings.readerLockedBody
      else -> strings.hierarchyMissingBody
    }
    else -> null
  }
  val canComplete = !isDeprecatedArchive && hasValidContent && reachedEnd && allExercisesCompleted

  ObsidianCard(
    modifier = Modifier.testTag("lesson_completion_card"),
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = if (canComplete) FAdminColors.SapphireAccent.copy(alpha = 0.55f) else FAdminColors.SlateBorder,
  ) {
    Text(
      text = strings.readerCompletionCardTitle,
      style = MaterialTheme.typography.titleMedium,
      color = FAdminColors.InkPrimary,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = blockerMessage ?: strings.readerCompletionReadyBody,
      style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
      color = if (blockerMessage != null) FAdminColors.AmberWarning else FAdminColors.InkSecondary,
    )
    Spacer(modifier = Modifier.height(14.dp))
    PrimarySapphireButton(
      text = strings.readerMarkCompletedAction,
      onClick = onRequestConfirm,
      enabled = canComplete,
      icon = Icons.Outlined.CheckCircle,
      modifier = Modifier.fillMaxWidth(),
      testTag = "lesson_complete_btn",
    )
  }
}

@Composable
private fun PersonalNotesPreviewCard(
  notes: List<LessonNoteEntity>,
  onOpenNotes: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  ObsidianCard(
    modifier = Modifier.testTag("lesson_notes_preview_card"),
    onClick = onOpenNotes,
    containerColor = FAdminColors.ObsidianElevated,
    borderColor = FAdminColors.SlateBorderSubtle,
  ) {
    SectionHeader(
      title = strings.readerNotesTitle,
      actionLabel = if (notes.isEmpty()) strings.readerNoteAddAction else "${notes.size}",
      onAction = onOpenNotes,
    )
    Spacer(modifier = Modifier.height(6.dp))
    if (notes.isEmpty()) {
      Text(
        text = strings.readerNotesEmptyBody,
        style = MaterialTheme.typography.bodySmall,
        color = FAdminColors.InkMuted,
      )
    } else {
      val latestNote = notes.first()
      Text(
        text = latestNote.noteText,
        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun LessonReaderNavigationFooter(
  previousLesson: LessonAdjacentRef?,
  nextLesson: LessonAdjacentRef?,
  lang: AppLanguage,
  showNextLockedHint: Boolean,
  onOpenLesson: (LessonAdjacentRef) -> Unit,
  onReturnToChapter: () -> Unit,
  onReturnToCurriculum: () -> Unit,
) {
  val strings = LocalFAdminStrings.current

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 4.dp, bottom = 16.dp)
      .testTag("lesson_reader_footer_nav"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (previousLesson != null) {
        SecondaryCharcoalButton(
          text = strings.readerPreviousLessonAction,
          onClick = { onOpenLesson(previousLesson) },
          icon = Icons.AutoMirrored.Outlined.ArrowBack,
          modifier = Modifier.weight(1f),
          testTag = "lesson_nav_prev_btn",
        )
      }
      if (nextLesson != null) {
        val nextLocked = nextLesson.status == LessonProgressStatus.LOCKED
        if (nextLocked) {
          SecondaryCharcoalButton(
            text = strings.readerNextLessonAction,
            onClick = { onOpenLesson(nextLesson) },
            icon = Icons.Outlined.Lock,
            modifier = Modifier.weight(1f),
            testTag = "lesson_nav_next_btn",
          )
        } else {
          PrimarySapphireButton(
            text = strings.readerNextLessonAction,
            onClick = { onOpenLesson(nextLesson) },
            icon = Icons.AutoMirrored.Outlined.ArrowForward,
            modifier = Modifier.weight(1f),
            testTag = "lesson_nav_next_btn",
          )
        }
      }
    }

    if (nextLesson != null) {
      Text(
        text = localizedText(lang, nextLesson.title, nextLesson.titleFa),
        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (showNextLockedHint) {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = FAdminColors.AmberContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, FAdminColors.AmberWarning.copy(alpha = 0.5f)),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("lesson_next_locked_hint"),
      ) {
        Text(
          text = strings.readerNextLessonLockedHint,
          style = MaterialTheme.typography.bodySmall,
          color = FAdminColors.AmberWarning,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SecondaryCharcoalButton(
        text = strings.readerReturnToChapterAction,
        onClick = onReturnToChapter,
        icon = Icons.Outlined.FolderOpen,
        modifier = Modifier.weight(1f),
        testTag = "lesson_nav_chapter_btn",
      )
      SecondaryCharcoalButton(
        text = strings.readerReturnToCurriculumAction,
        onClick = onReturnToCurriculum,
        icon = Icons.Outlined.Route,
        modifier = Modifier.weight(1f),
        testTag = "lesson_nav_curriculum_btn",
      )
    }
  }
}

@Composable
private fun LessonNotesDialog(
  notes: List<LessonNoteEntity>,
  onDismiss: () -> Unit,
  onAddNote: (String) -> Unit,
  onUpdateNote: (Long, String) -> Unit,
  onDeleteNote: (Long) -> Unit,
) {
  val strings = LocalFAdminStrings.current
  var inputText by rememberSaveable { mutableStateOf("") }
  var editingNoteId by rememberSaveable { mutableStateOf<Long?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = FAdminColors.GraphiteSurface,
    titleContentColor = FAdminColors.InkPrimary,
    textContentColor = FAdminColors.InkSecondary,
    modifier = Modifier.testTag("lesson_notes_dialog"),
    title = {
      Column {
        Text(strings.readerNotesTitle)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = strings.readerNotesSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = FAdminColors.InkMuted,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 380.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FAdminTextField(
          value = inputText,
          onValueChange = { inputText = it },
          label = if (editingNoteId != null) strings.readerNoteEditTitle else strings.readerNoteInputLabel,
          placeholder = strings.readerNoteInputPlaceholder,
          singleLine = false,
          testTag = "lesson_note_input",
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PrimarySapphireButton(
            text = if (editingNoteId != null) strings.readerNoteSaveAction else strings.readerNoteAddAction,
            enabled = inputText.isNotBlank(),
            onClick = {
              val trimmed = inputText.trim()
              if (trimmed.isNotEmpty()) {
                val targetEditId = editingNoteId
                if (targetEditId != null) {
                  onUpdateNote(targetEditId, trimmed)
                  editingNoteId = null
                } else {
                  onAddNote(trimmed)
                }
                inputText = ""
              }
            },
            modifier = Modifier.weight(1f),
            testTag = "lesson_note_submit_btn",
          )
          if (editingNoteId != null) {
            SecondaryCharcoalButton(
              text = strings.cancelAction,
              onClick = {
                editingNoteId = null
                inputText = ""
              },
              testTag = "lesson_note_cancel_edit_btn",
            )
          }
        }

        if (notes.isEmpty()) {
          Text(
            text = strings.readerNotesEmptyBody,
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.InkMuted,
            modifier = Modifier.padding(top = 4.dp),
          )
        } else {
          HorizontalDivider(color = FAdminColors.SlateBorderSubtle)
          notes.forEach { note ->
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = FAdminColors.CharcoalContainer,
              border = BorderStroke(1.dp, FAdminColors.SlateBorderSubtle),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("lesson_note_item_${note.noteId}"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = note.noteText,
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkPrimary,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = {
                    editingNoteId = note.noteId
                    inputText = note.noteText
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("lesson_note_edit_${note.noteId}"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = strings.readerNoteEditDesc,
                    tint = FAdminColors.SapphireAccent,
                  )
                }
                IconButton(
                  onClick = {
                    if (editingNoteId == note.noteId) {
                      editingNoteId = null
                      inputText = ""
                    }
                    onDeleteNote(note.noteId)
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("lesson_note_delete_${note.noteId}"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = strings.readerNoteDeleteDesc,
                    tint = FAdminColors.CrimsonError,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("lesson_notes_close_btn"),
      ) {
        Text(strings.readerCloseAction, color = FAdminColors.SapphireAccent)
      }
    },
  )
}
