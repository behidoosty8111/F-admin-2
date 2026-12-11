package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.curriculum.CurriculumHierarchyEngine
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.dao.CurriculumDao
import com.example.data.local.db.dao.LearnerProgressDao
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ChapterProgressEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LessonBookmarkEntity
import com.example.data.local.db.entity.LessonNoteEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.ModuleProgressEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.domain.lesson.LessonContentBlockParser
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

data class RecentAssessmentAttemptSummary(
  val attempt: AssessmentAttemptEntity,
  val assessmentTitle: String,
  val assessmentTitleFa: String,
  val assessmentTypeKey: String,
)

data class LearnerDashboardMetrics(
  val totalCourses: Int = 0,
  val totalLessons: Int = 0,
  val completedLessons: Int = 0,
  val overallProgressPercent: Int = 0,
  val currentLevelName: String? = null,
  val currentLevelNameFa: String? = null,
  val streakDays: Int = 0,
  val todayCompletedMinutes: Int = 0,
  val todayTargetMinutes: Int = DEFAULT_DAILY_TARGET_MINUTES,
  val todayCompletedLessons: Int = 0,
  val todayTargetLessons: Int = 1,
  val continueLessonId: String? = null,
  val continueLessonTitle: String? = null,
  val continueLessonTitleFa: String? = null,
  val continueLessonPercent: Int = 0,
  val continueLessonStatus: LessonProgressStatus? = null,
  val recentAttempts: List<AssessmentAttemptEntity> = emptyList(),
  val recentAttemptSummaries: List<RecentAssessmentAttemptSummary> = emptyList(),
  val upcomingReminders: List<ReminderEntity> = emptyList(),
  val recentLessonProgress: List<LessonProgressEntity> = emptyList(),
) {
  companion object {
    const val DEFAULT_DAILY_TARGET_MINUTES = 20
  }
}

data class BookmarkedLessonItem(
  val lessonId: String,
  val title: String,
  val titleFa: String,
  val chapterTitle: String,
  val chapterTitleFa: String,
  val completionPercent: Int,
  val status: LessonProgressStatus,
  val bookmarkedAt: Long,
  val isDeprecated: Boolean = false,
)

data class LearningHistoryItem(
  val id: String,
  val kind: HistoryItemKind,
  val title: String,
  val detail: String,
  val timestampMillis: Long,
  val titleFa: String = "",
  val lessonId: String? = null,
  val lessonStatus: LessonProgressStatus? = null,
  val progressPercent: Int? = null,
  val epochDay: Long? = null,
  val completedMinutes: Int? = null,
  val targetMinutes: Int? = null,
  val assessmentId: String? = null,
  val attemptId: Long? = null,
  val attemptNumber: Int? = null,
  val scorePercent: Int? = null,
  val assessmentPassed: Boolean? = null,
  val isDeprecated: Boolean = false,
)

enum class HistoryItemKind {
  LESSON_PROGRESS,
  ASSESSMENT_ATTEMPT,
  DAILY_PLAN,
}

enum class LessonCompletionBlocker {
  LESSON_MISSING,
  LESSON_LOCKED,
  MISSING_CONTENT,
  END_NOT_REACHED,
  PENDING_EXERCISES,
  NOT_CONFIRMED,
}

sealed interface LessonCompletionOutcome {
  data class Completed(
    val completedAt: Long,
    val unlockedNextLessonId: String?,
  ) : LessonCompletionOutcome

  data class Blocked(val reason: LessonCompletionBlocker) : LessonCompletionOutcome
}

class LearningRepository(
  private val curriculumDao: CurriculumDao,
  private val learnerProgressDao: LearnerProgressDao,
  private val reminderScheduler: ReminderScheduler? = null,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val database: FAdminDatabase? = null,
) {
  fun currentEpochDay(): Long = TimeUnit.MILLISECONDS.toDays(clockMillis())

  fun observePublishedCourses(): Flow<List<CourseEntity>> =
    curriculumDao.observePublishedCourses()

  fun observeCourseById(courseId: String): Flow<CourseEntity?> =
    curriculumDao.observeCourseById(courseId)

  fun observeLevelsForCourse(courseId: String): Flow<List<CourseLevelEntity>> =
    curriculumDao.observeLevelsForCourse(courseId)

  fun observeAllLevels(): Flow<List<CourseLevelEntity>> =
    curriculumDao.observeAllLevels()

  fun observeAssessments(): Flow<List<AssessmentEntity>> =
    curriculumDao.observeAllAssessments()

  fun observeLessonProgress(): Flow<List<LessonProgressEntity>> =
    learnerProgressDao.observeLessonProgress()

  fun observeLevelProgress(): Flow<List<LevelProgressEntity>> =
    learnerProgressDao.observeLevelProgress()

  fun observeAssessmentAttempts(): Flow<List<AssessmentAttemptEntity>> =
    learnerProgressDao.observeAssessmentAttempts()

  fun observeDailyPlans(): Flow<List<DailyLearningPlanEntity>> =
    learnerProgressDao.observeDailyPlans()

  fun observeTodayPlan(): Flow<DailyLearningPlanEntity?> =
    learnerProgressDao.observeDailyPlans().map { plans ->
      val todayDay = currentEpochDay()
      plans.firstOrNull { it.dateEpochDay == todayDay }
    }

  fun observeReminders(): Flow<List<ReminderEntity>> =
    learnerProgressDao.observeReminders()

  fun observeLocalLearnerConfig(): Flow<LocalLearnerConfigEntity?> =
    learnerProgressDao.observeLocalLearnerConfig()

  fun observeAllBookmarks(): Flow<List<LessonBookmarkEntity>> =
    learnerProgressDao.observeAllBookmarks()

  fun observeBookmarkedLessons(): Flow<List<BookmarkedLessonItem>> {
    return combine(
      learnerProgressDao.observeAllBookmarks(),
      curriculumDao.observeAllLessonsIncludingDeprecated(),
      curriculumDao.observeAllChaptersIncludingDeprecated(),
      learnerProgressDao.observeLessonProgress(),
    ) { bookmarks, allLessons, allChapters, lessonProgress ->
      val lessonsById = allLessons.associateBy { it.lessonId }
      val chaptersById = allChapters.associateBy { it.chapterId }
      val progressByLessonId = lessonProgress.associateBy { it.lessonId }
      bookmarks.mapNotNull { bookmark ->
        val lesson = lessonsById[bookmark.lessonId] ?: return@mapNotNull null
        val chapter = chaptersById[lesson.chapterId]
        val prog = progressByLessonId[lesson.lessonId]
        val status = LessonProgressStatus.fromStoredProgress(prog) ?: LessonProgressStatus.AVAILABLE
        val archived = lesson.isDeprecated || !lesson.isActive || (chapter != null && (chapter.isDeprecated || !chapter.isActive))
        BookmarkedLessonItem(
          lessonId = lesson.lessonId,
          title = lesson.title,
          titleFa = lesson.titleFa,
          chapterTitle = chapter?.title.orEmpty(),
          chapterTitleFa = chapter?.titleFa.orEmpty(),
          completionPercent = if (LessonProgressStatus.isValidCompletionRecord(prog)) 100 else (prog?.completionPercent ?: 0),
          status = status,
          bookmarkedAt = bookmark.createdAt,
          isDeprecated = archived,
        )
      }
    }
  }

  fun observeDashboardMetrics(): Flow<LearnerDashboardMetrics> {
    val localDataFlow = combine(
      learnerProgressDao.observeDailyPlans(),
      learnerProgressDao.observeReminders(),
      learnerProgressDao.observeLocalLearnerConfig(),
      curriculumDao.observeAllActiveLessons(),
    ) { allPlans, reminders, localConfig, activeLessons ->
      LocalStudySnapshot(
        allPlans = allPlans,
        reminders = reminders,
        localConfig = localConfig,
        activeLessons = activeLessons,
      )
    }.combine(curriculumDao.observeAllAssessmentsIncludingDeprecated()) { snapshot, assessments ->
      snapshot.copy(assessments = assessments)
    }.combine(curriculumDao.observeAllActiveModules()) { snapshot, modules ->
      snapshot.copy(activeModules = modules)
    }.combine(curriculumDao.observeAllActiveChapters()) { snapshot, chapters ->
      snapshot.copy(activeChapters = chapters)
    }.combine(learnerProgressDao.observeLevelProgress()) { snapshot, levelProgress ->
      snapshot.copy(levelProgress = levelProgress)
    }

    return combine(
      curriculumDao.observePublishedCourses(),
      curriculumDao.observeTotalLessonCount(),
      curriculumDao.observeAllLevels(),
      learnerProgressDao.observeLessonProgress(),
      learnerProgressDao.observeAssessmentAttempts(),
    ) { courses, totalLessons, levels, lessonProgress, attempts ->
      DashboardBaseSnapshot(
        courses = courses,
        totalLessons = totalLessons,
        levels = levels,
        lessonProgress = lessonProgress,
        attempts = attempts,
      )
    }.combine(localDataFlow) { snapshot, localData ->
      val hierarchy = if (snapshot.courses.isNotEmpty()) {
        CurriculumHierarchyEngine.buildHierarchy(
          courses = snapshot.courses,
          levels = snapshot.levels,
          modules = localData.activeModules,
          chapters = localData.activeChapters,
          lessons = localData.activeLessons,
          objectives = emptyList(),
          lessonProgress = snapshot.lessonProgress,
          levelProgress = localData.levelProgress,
        )
      } else {
        emptyList()
      }

      val activeLessonIdSet = localData.activeLessons.mapTo(HashSet()) { it.lessonId }
      val completedLessons = snapshot.lessonProgress.count {
        LessonProgressStatus.isValidCompletionRecord(it)
      }
      val activeCompletedLessons = snapshot.lessonProgress.count {
        it.lessonId in activeLessonIdSet && LessonProgressStatus.isValidCompletionRecord(it)
      }
      val overallPercent = if (snapshot.totalLessons > 0) {
        ((activeCompletedLessons * 100f) / snapshot.totalLessons).toInt().coerceIn(0, 100)
      } else {
        0
      }
      val configuredLevelId = localData.localConfig?.currentLevelId
      val resolvedLevel = configuredLevelId?.let { id ->
        snapshot.levels.firstOrNull { it.levelId == id }
      } ?: hierarchy.firstOrNull()?.levels?.lastOrNull { it.isUnlocked }?.level
      val resolvedLevelTitle = resolvedLevel?.title
      val resolvedLevelTitleFa = resolvedLevel?.titleFa
      val defaultTargetMinutes =
        localData.localConfig?.dailyTargetMinutes ?: LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES
      val todayDay = currentEpochDay()
      val todayPlan = localData.allPlans.firstOrNull { it.dateEpochDay == todayDay }
      val activeStreak = when {
        todayPlan != null && todayPlan.streakDays > 0 -> todayPlan.streakDays
        else -> localData.allPlans
          .firstOrNull { it.dateEpochDay == todayDay - 1L && (it.completedLessons > 0 || it.completedMinutes > 0) }
          ?.streakDays ?: 0
      }

      val activeLessonsById = localData.activeLessons.associateBy { it.lessonId }
      val inProgressRecord = snapshot.lessonProgress
        .firstOrNull {
          (it.status == LessonProgressStatus.IN_PROGRESS.storageKey ||
            it.status == LessonProgressStatus.REVIEW_REQUIRED.storageKey) &&
            activeLessonsById.containsKey(it.lessonId)
        }
      val continueLessonNode = if (inProgressRecord == null) {
        hierarchy
          .asSequence()
          .flatMap { it.levels.asSequence() }
          .flatMap { it.modules.asSequence() }
          .flatMap { it.chapters.asSequence() }
          .flatMap { it.lessons.asSequence() }
          .firstOrNull {
            it.status == LessonProgressStatus.AVAILABLE ||
              it.status == LessonProgressStatus.IN_PROGRESS ||
              it.status == LessonProgressStatus.REVIEW_REQUIRED
          }
      } else {
        null
      }

      val resolvedContinueLessonId = inProgressRecord?.lessonId ?: continueLessonNode?.lesson?.lessonId
      val resolvedContinueEntity = inProgressRecord?.let { activeLessonsById[it.lessonId] }
        ?: continueLessonNode?.lesson
      val resolvedContinuePercent = inProgressRecord?.completionPercent
        ?: continueLessonNode?.progress?.completionPercent
        ?: 0
      val resolvedContinueStatus = inProgressRecord?.let { LessonProgressStatus.fromStoredProgress(it) }
        ?: continueLessonNode?.status

      val assessmentsById = localData.assessments.associateBy { it.assessmentId }
      val recentAttempts = snapshot.attempts.take(3)
      val recentAttemptSummaries = recentAttempts.map { attempt ->
        val entity = assessmentsById[attempt.assessmentId]
        RecentAssessmentAttemptSummary(
          attempt = attempt,
          assessmentTitle = entity?.title ?: attempt.assessmentId,
          assessmentTitleFa = entity?.titleFa.orEmpty(),
          assessmentTypeKey = attempt.assessmentType,
        )
      }

      LearnerDashboardMetrics(
        totalCourses = snapshot.courses.size,
        totalLessons = snapshot.totalLessons,
        completedLessons = completedLessons,
        overallProgressPercent = overallPercent,
        currentLevelName = resolvedLevelTitle,
        currentLevelNameFa = resolvedLevelTitleFa,
        streakDays = activeStreak,
        todayCompletedMinutes = todayPlan?.completedMinutes ?: 0,
        todayTargetMinutes = todayPlan?.targetMinutes ?: defaultTargetMinutes,
        todayCompletedLessons = todayPlan?.completedLessons ?: 0,
        todayTargetLessons = todayPlan?.targetLessons ?: 1,
        continueLessonId = resolvedContinueLessonId,
        continueLessonTitle = resolvedContinueEntity?.title,
        continueLessonTitleFa = resolvedContinueEntity?.titleFa,
        continueLessonPercent = resolvedContinuePercent,
        continueLessonStatus = resolvedContinueStatus,
        recentAttempts = recentAttempts,
        recentAttemptSummaries = recentAttemptSummaries,
        upcomingReminders = localData.reminders.filter { it.isEnabled }.take(3),
        recentLessonProgress = snapshot.lessonProgress.take(5),
      )
    }
  }

  fun observeLearningHistory(): Flow<List<LearningHistoryItem>> {
    return combine(
      learnerProgressDao.observeLessonProgress(),
      learnerProgressDao.observeAssessmentAttempts(),
      learnerProgressDao.observeDailyPlans(),
      curriculumDao.observeAllLessonsIncludingDeprecated(),
      curriculumDao.observeAllAssessmentsIncludingDeprecated(),
    ) { lessons, attempts, plans, allLessons, allAssessments ->
      val lessonTitles = allLessons.associateBy { it.lessonId }
      val assessmentsById = allAssessments.associateBy { it.assessmentId }
      val items = mutableListOf<LearningHistoryItem>()
      lessons.forEach { progress ->
        val lessonEntity = lessonTitles[progress.lessonId]
        val resolvedTitle = lessonEntity?.title ?: progress.lessonId
        val resolvedTitleFa = lessonEntity?.titleFa.orEmpty()
        val resolvedStatus = LessonProgressStatus.fromStoredProgress(progress)
        items += LearningHistoryItem(
          id = "lesson_${progress.lessonId}",
          kind = HistoryItemKind.LESSON_PROGRESS,
          title = resolvedTitle,
          titleFa = resolvedTitleFa,
          detail = "${progress.status} (${progress.completionPercent}%)",
          timestampMillis = progress.completedAt ?: progress.lastAccessedAt,
          lessonId = progress.lessonId,
          lessonStatus = resolvedStatus,
          progressPercent = progress.completionPercent,
          isDeprecated = lessonEntity?.let { it.isDeprecated || !it.isActive } ?: false,
        )
      }
      attempts.forEach { attempt ->
        val assessmentEntity = assessmentsById[attempt.assessmentId]
        items += LearningHistoryItem(
          id = "attempt_${attempt.attemptId}",
          kind = HistoryItemKind.ASSESSMENT_ATTEMPT,
          title = assessmentEntity?.title ?: attempt.assessmentId,
          titleFa = assessmentEntity?.titleFa.orEmpty(),
          detail = "${attempt.scorePercent}%",
          timestampMillis = attempt.completedAt,
          assessmentId = attempt.assessmentId,
          attemptId = attempt.attemptId,
          attemptNumber = attempt.attemptNumber,
          scorePercent = attempt.scorePercent,
          assessmentPassed = attempt.passed,
          isDeprecated = assessmentEntity?.let { it.isDeprecated || !it.isActive } ?: false,
        )
      }
      plans.filter { it.completedMinutes > 0 || it.completedLessons > 0 }.forEach { plan ->
        items += LearningHistoryItem(
          id = "plan_${plan.planId}",
          kind = HistoryItemKind.DAILY_PLAN,
          title = "Day ${plan.dateEpochDay}",
          detail = "${plan.completedMinutes}/${plan.targetMinutes} min",
          timestampMillis = plan.updatedAt,
          epochDay = plan.dateEpochDay,
          completedMinutes = plan.completedMinutes,
          targetMinutes = plan.targetMinutes,
        )
      }
      items.sortedByDescending { it.timestampMillis }
    }
  }

  /**
   * Persists reading position, reached-end state, and accumulated study time without ever
   * automatically marking a lesson completed or erasing an existing valid completion.
   */
  suspend fun recordReadingProgress(
    lessonId: String,
    lastReadBlockIndex: Int,
    lastReadContentId: String?,
    lastScrollOffset: Int,
    totalBlocks: Int,
    reachedEnd: Boolean,
    additionalTimeSpentSeconds: Long = 0L,
  ): Boolean {
    return inWriteTransaction {
      val statusInHierarchy = resolveHierarchyLessonStatusOnce(lessonId) ?: return@inWriteTransaction false
      if (statusInHierarchy == LessonProgressStatus.LOCKED) {
        return@inWriteTransaction false
      }

      val now = clockMillis().coerceAtLeast(1L)
      val existing = learnerProgressDao.getLessonProgressOnce(lessonId)
      val safeBlockIndex = lastReadBlockIndex.coerceAtLeast(0)
      val safeScrollOffset = lastScrollOffset.coerceAtLeast(0)
      val safeTime = (existing?.timeSpentSeconds ?: 0L) + additionalTimeSpentSeconds.coerceAtLeast(0L)
      val preservedReachedEnd = (existing?.reachedEnd == true) || reachedEnd

      if (LessonProgressStatus.isValidCompletionRecord(existing)) {
        // Reopening a completed lesson preserves completion status, timestamp, and 100%.
        learnerProgressDao.upsertLessonProgress(
          existing!!.copy(
            status = LessonProgressStatus.COMPLETED.storageKey,
            completionPercent = 100,
            timeSpentSeconds = safeTime,
            lastAccessedAt = now,
            lastReadBlockIndex = safeBlockIndex,
            lastReadContentId = lastReadContentId ?: existing.lastReadContentId,
            lastScrollOffset = safeScrollOffset,
            reachedEnd = true,
          )
        )
        return@inWriteTransaction true
      }

      val computedPercent = when {
        totalBlocks > 0 -> {
          val ratioPercent = (((safeBlockIndex + 1).toFloat() / totalBlocks.toFloat()) * 99f).toInt()
          val floorPercent = if (preservedReachedEnd) 95 else 5
          maxOf(existing?.completionPercent ?: 0, ratioPercent, floorPercent).coerceIn(1, 99)
        }
        else -> (existing?.completionPercent ?: 0).coerceIn(0, 99)
      }

      val nextStatus = if (existing?.status.equals(LessonProgressStatus.REVIEW_REQUIRED.storageKey, ignoreCase = true)) {
        LessonProgressStatus.REVIEW_REQUIRED.storageKey
      } else {
        LessonProgressStatus.IN_PROGRESS.storageKey
      }

      learnerProgressDao.upsertLessonProgress(
        LessonProgressEntity(
          lessonId = lessonId,
          status = nextStatus,
          completionPercent = computedPercent,
          timeSpentSeconds = safeTime,
          lastAccessedAt = now,
          completedAt = null,
          lastReadBlockIndex = safeBlockIndex,
          lastReadContentId = lastReadContentId ?: existing?.lastReadContentId,
          lastScrollOffset = safeScrollOffset,
          reachedEnd = preservedReachedEnd,
          completedExercisesJson = existing?.completedExercisesJson ?: "[]",
        )
      )
      true
    }
  }

  /**
   * Toggles completion of an existing PracticalExerciseEntity for an unlocked lesson.
   */
  suspend fun setPracticalExerciseCompleted(
    lessonId: String,
    exerciseId: String,
    completed: Boolean,
  ): Boolean {
    return inWriteTransaction {
      val statusInHierarchy = resolveHierarchyLessonStatusOnce(lessonId) ?: return@inWriteTransaction false
      if (statusInHierarchy == LessonProgressStatus.LOCKED) {
        return@inWriteTransaction false
      }
      val now = clockMillis().coerceAtLeast(1L)
      val existing = learnerProgressDao.getLessonProgressOnce(lessonId)
      val currentSet = LessonContentBlockParser
        .parseCompletedExerciseIds(existing?.completedExercisesJson.orEmpty())
        .toMutableSet()
      if (completed) {
        currentSet += exerciseId
      } else {
        currentSet -= exerciseId
      }
      val encoded = LessonContentBlockParser.encodeCompletedExerciseIds(currentSet)

      if (LessonProgressStatus.isValidCompletionRecord(existing)) {
        learnerProgressDao.upsertLessonProgress(
          existing!!.copy(
            completedExercisesJson = encoded,
            lastAccessedAt = now,
          )
        )
      } else {
        val nextStatus = if (existing?.status.equals(LessonProgressStatus.REVIEW_REQUIRED.storageKey, ignoreCase = true)) {
          LessonProgressStatus.REVIEW_REQUIRED.storageKey
        } else {
          LessonProgressStatus.IN_PROGRESS.storageKey
        }
        learnerProgressDao.upsertLessonProgress(
          (existing ?: LessonProgressEntity(lessonId = lessonId)).copy(
            status = nextStatus,
            completionPercent = (existing?.completionPercent ?: 5).coerceIn(1, 99),
            lastAccessedAt = now,
            completedAt = null,
            completedExercisesJson = encoded,
          )
        )
      }
      true
    }
  }

  /**
   * Explicitly completes a lesson only after verifying all required completion conditions:
   * - Explicit user confirmation.
   * - Lesson exists, is active, and is unlocked.
   * - Lesson has valid readable content.
   * - Learner reached the end of the lesson.
   * - Any practical exercises defined for the lesson are completed.
   *
   * On success, atomically persists lesson_progress, recalculates chapter/module/level progress,
   * unlocks the next eligible level if applicable, and logs today's completed lesson/minutes.
   */
  suspend fun completeLesson(
    lessonId: String,
    confirmed: Boolean,
    additionalTimeSpentSeconds: Long = 0L,
  ): LessonCompletionOutcome {
    if (!confirmed) {
      return LessonCompletionOutcome.Blocked(LessonCompletionBlocker.NOT_CONFIRMED)
    }

    return inWriteTransaction {
      val lesson = curriculumDao.getLessonByIdOnce(lessonId)
        ?: return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.LESSON_MISSING)
      if (!lesson.isActive) {
        return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.LESSON_MISSING)
      }

      val statusInHierarchy = resolveHierarchyLessonStatusOnce(lessonId)
        ?: return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.LESSON_MISSING)
      if (statusInHierarchy == LessonProgressStatus.LOCKED) {
        return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.LESSON_LOCKED)
      }

      val contents = curriculumDao.getLessonContentsOnce(lessonId)
      if (!LessonContentBlockParser.hasValidReadableContentEntities(contents)) {
        return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.MISSING_CONTENT)
      }

      val existing = learnerProgressDao.getLessonProgressOnce(lessonId)
      val wasValidlyCompleted = LessonProgressStatus.isValidCompletionRecord(existing)
      if (!wasValidlyCompleted && existing?.reachedEnd != true) {
        return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.END_NOT_REACHED)
      }

      val exercises = curriculumDao.getPracticalExercisesOnce(lessonId)
      if (!wasValidlyCompleted && exercises.isNotEmpty()) {
        val doneIds = LessonContentBlockParser.parseCompletedExerciseIds(existing?.completedExercisesJson.orEmpty())
        val allDone = exercises.all { it.exerciseId in doneIds }
        if (!allDone) {
          return@inWriteTransaction LessonCompletionOutcome.Blocked(LessonCompletionBlocker.PENDING_EXERCISES)
        }
      }

      val now = clockMillis().coerceAtLeast(1L)
      val finalCompletedAt = existing?.completedAt?.takeIf { it > 0L } ?: now
      val safeTime = (existing?.timeSpentSeconds ?: 0L) + additionalTimeSpentSeconds.coerceAtLeast(0L)

      learnerProgressDao.upsertLessonProgress(
        LessonProgressEntity(
          lessonId = lessonId,
          status = LessonProgressStatus.COMPLETED.storageKey,
          completionPercent = 100,
          timeSpentSeconds = safeTime,
          lastAccessedAt = now,
          completedAt = finalCompletedAt,
          lastReadBlockIndex = existing?.lastReadBlockIndex ?: (contents.size - 1).coerceAtLeast(0),
          lastReadContentId = existing?.lastReadContentId ?: contents.lastOrNull()?.contentId,
          lastScrollOffset = existing?.lastScrollOffset ?: 0,
          reachedEnd = true,
          completedExercisesJson = existing?.completedExercisesJson ?: "[]",
        )
      )

      val unlockedNextLessonId = recalculateHierarchyProgressAfterLessonCompletion(
        completedLesson = lesson,
        nowMillis = now,
      )

      if (!wasValidlyCompleted) {
        recordDailyLearningCompletion(
          creditedMinutes = maxOf(1, (safeTime / 60L).toInt().coerceAtLeast(lesson.estimatedMinutes)),
          nowMillis = now,
        )
      }

      LessonCompletionOutcome.Completed(
        completedAt = finalCompletedAt,
        unlockedNextLessonId = unlockedNextLessonId,
      )
    }
  }

  suspend fun setBookmarked(lessonId: String, bookmarked: Boolean) {
    val lesson = curriculumDao.getLessonByIdOnce(lessonId) ?: return
    if (bookmarked && (!lesson.isActive || lesson.isDeprecated)) return
    if (bookmarked) {
      learnerProgressDao.upsertBookmark(
        LessonBookmarkEntity(
          lessonId = lessonId,
          createdAt = clockMillis().coerceAtLeast(1L),
        )
      )
    } else {
      learnerProgressDao.deleteBookmark(lessonId)
    }
  }

  suspend fun addLessonNote(lessonId: String, noteText: String): Long? {
    val trimmed = noteText.trim()
    if (trimmed.isBlank()) return null
    val lesson = curriculumDao.getLessonByIdOnce(lessonId) ?: return null
    if (!lesson.isActive) return null
    val now = clockMillis().coerceAtLeast(1L)
    return learnerProgressDao.insertNote(
      LessonNoteEntity(
        lessonId = lessonId,
        noteText = trimmed,
        createdAt = now,
        updatedAt = now,
      )
    )
  }

  suspend fun updateLessonNote(noteId: Long, noteText: String): Boolean {
    val trimmed = noteText.trim()
    if (trimmed.isBlank()) return false
    val existing = learnerProgressDao.getNoteByIdOnce(noteId) ?: return false
    learnerProgressDao.updateNote(
      existing.copy(
        noteText = trimmed,
        updatedAt = clockMillis().coerceAtLeast(1L),
      )
    )
    return true
  }

  suspend fun deleteLessonNote(noteId: Long) {
    learnerProgressDao.deleteNote(noteId)
  }

  private suspend fun <T> inWriteTransaction(block: suspend () -> T): T {
    val db = database ?: return block()
    return db.withTransaction { block() }
  }

  private suspend fun resolveHierarchyLessonStatusOnce(lessonId: String): LessonProgressStatus? {
    val courses = curriculumDao.getPublishedCoursesOnce()
    val levels = curriculumDao.getAllActiveLevelsOnce()
    val modules = curriculumDao.getAllActiveModulesOnce()
    val chapters = curriculumDao.getAllActiveChaptersOnce()
    val lessons = curriculumDao.getAllActiveLessonsOnce()
    val progress = learnerProgressDao.getAllLessonProgressOnce()
    val levelProgress = levels.mapNotNull { lvl -> learnerProgressDao.getLevelProgressOnce(lvl.levelId) }
    val hierarchy = CurriculumHierarchyEngine.buildHierarchy(
      courses = courses,
      levels = levels,
      modules = modules,
      chapters = chapters,
      lessons = lessons,
      objectives = emptyList(),
      lessonProgress = progress,
      levelProgress = levelProgress,
    )
    return hierarchy
      .flatMap { it.levels }
      .flatMap { it.modules }
      .flatMap { it.chapters }
      .flatMap { it.lessons }
      .firstOrNull { it.lesson.lessonId == lessonId }
      ?.status
  }

  private suspend fun recalculateHierarchyProgressAfterLessonCompletion(
    completedLesson: com.example.data.local.db.entity.LessonEntity,
    nowMillis: Long,
  ): String? {
    val courses = curriculumDao.getPublishedCoursesOnce()
    val levels = curriculumDao.getAllActiveLevelsOnce()
    val modules = curriculumDao.getAllActiveModulesOnce()
    val chapters = curriculumDao.getAllActiveChaptersOnce()
    val lessons = curriculumDao.getAllActiveLessonsOnce()
    val allProgress = learnerProgressDao.getAllLessonProgressOnce()
    val levelProgress = levels.mapNotNull { learnerProgressDao.getLevelProgressOnce(it.levelId) }

    val hierarchy = CurriculumHierarchyEngine.buildHierarchy(
      courses = courses,
      levels = levels,
      modules = modules,
      chapters = chapters,
      lessons = lessons,
      objectives = emptyList(),
      lessonProgress = allProgress,
      levelProgress = levelProgress,
    )

    // Update affected chapter, module, level, and unlock next eligible level if current level reached 100%.
    val targetChapter = curriculumDao.getChapterByIdOnce(completedLesson.chapterId)
    val targetModule = targetChapter?.let { curriculumDao.getModuleByIdOnce(it.moduleId) }
    val targetLevel = targetModule?.let { curriculumDao.getLevelByIdOnce(it.levelId) }

    val courseNode = hierarchy.firstOrNull { c ->
      c.levels.any { lvl ->
        lvl.modules.any { mod ->
          mod.chapters.any { ch -> ch.chapter.chapterId == completedLesson.chapterId }
        }
      }
    }

    if (courseNode != null) {
      val levelIdx = courseNode.levels.indexOfFirst { it.level.levelId == targetLevel?.levelId }
      val levelNode = courseNode.levels.getOrNull(levelIdx)
      val moduleNode = levelNode?.modules?.firstOrNull { it.module.moduleId == targetModule?.moduleId }
      val chapterNode = moduleNode?.chapters?.firstOrNull { it.chapter.chapterId == targetChapter?.chapterId }

      if (chapterNode != null) {
        learnerProgressDao.upsertChapterProgress(
          ChapterProgressEntity(
            chapterId = chapterNode.chapter.chapterId,
            completedLessons = chapterNode.summary.completedLessons,
            totalLessons = chapterNode.summary.totalLessons,
            completionPercent = chapterNode.summary.progressPercent,
            updatedAt = nowMillis,
          )
        )
      }
      if (moduleNode != null) {
        learnerProgressDao.upsertModuleProgress(
          ModuleProgressEntity(
            moduleId = moduleNode.module.moduleId,
            completionPercent = moduleNode.summary.progressPercent,
            updatedAt = nowMillis,
          )
        )
      }
      if (levelNode != null) {
        learnerProgressDao.upsertLevelProgress(
          LevelProgressEntity(
            levelId = levelNode.level.levelId,
            isUnlocked = levelNode.isUnlocked,
            completionPercent = levelNode.summary.progressPercent,
            updatedAt = nowMillis,
          )
        )
        // Update current_level_id in local_learner_config to active level if unset or completed
        val existingConfig = learnerProgressDao.getLocalLearnerConfigOnce()
        val nextLevelNode = courseNode.levels.getOrNull(levelIdx + 1)
        if (levelNode.summary.progressPercent == 100 && nextLevelNode != null) {
          val existingNextLevelProg = learnerProgressDao.getLevelProgressOnce(nextLevelNode.level.levelId)
          learnerProgressDao.upsertLevelProgress(
            LevelProgressEntity(
              levelId = nextLevelNode.level.levelId,
              isUnlocked = true,
              completionPercent = existingNextLevelProg?.completionPercent ?: nextLevelNode.summary.progressPercent,
              updatedAt = nowMillis,
            )
          )
          learnerProgressDao.upsertLocalLearnerConfig(
            (existingConfig ?: LocalLearnerConfigEntity()).copy(
              currentLevelId = nextLevelNode.level.levelId,
              updatedAt = nowMillis,
            )
          )
        } else if (existingConfig?.currentLevelId.isNullOrBlank()) {
          learnerProgressDao.upsertLocalLearnerConfig(
            (existingConfig ?: LocalLearnerConfigEntity()).copy(
              currentLevelId = levelNode.level.levelId,
              updatedAt = nowMillis,
            )
          )
        }
      }

      val flattenedLessons = courseNode.levels
        .flatMap { it.modules }
        .flatMap { it.chapters }
        .flatMap { it.lessons }
      val currentIndex = flattenedLessons.indexOfFirst { it.lesson.lessonId == completedLesson.lessonId }
      val nextLesson = if (currentIndex >= 0) flattenedLessons.getOrNull(currentIndex + 1) else null
      if (nextLesson != null && nextLesson.status != LessonProgressStatus.LOCKED) {
        return nextLesson.lesson.lessonId
      }
    }

    return null
  }

  private suspend fun recordDailyLearningCompletion(
    creditedMinutes: Int,
    nowMillis: Long,
  ) {
    val today = currentEpochDay()
    val existingToday = learnerProgressDao.getDailyPlanForDayOnce(today)
    val existingYesterday = learnerProgressDao.getDailyPlanForDayOnce(today - 1L)
    val localConfig = learnerProgressDao.getLocalLearnerConfigOnce()
    val targetMinutes = existingToday?.targetMinutes
      ?: localConfig?.dailyTargetMinutes
      ?: LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES
    val targetLessons = existingToday?.targetLessons ?: 1

    val computedStreak = when {
      existingToday != null && existingToday.streakDays > 0 -> existingToday.streakDays
      existingYesterday != null && (existingYesterday.completedLessons > 0 || existingYesterday.completedMinutes > 0) ->
        (existingYesterday.streakDays.coerceAtLeast(1)) + 1
      else -> 1
    }

    learnerProgressDao.upsertDailyPlan(
      DailyLearningPlanEntity(
        planId = existingToday?.planId ?: 0L,
        dateEpochDay = today,
        targetMinutes = targetMinutes,
        completedMinutes = (existingToday?.completedMinutes ?: 0) + creditedMinutes.coerceAtLeast(1),
        targetLessons = targetLessons,
        completedLessons = (existingToday?.completedLessons ?: 0) + 1,
        streakDays = computedStreak,
        updatedAt = nowMillis,
      )
    )
  }

  suspend fun saveTodayTarget(targetMinutes: Int, targetLessons: Int) {
    val now = clockMillis()
    val today = currentEpochDay()
    val safeMinutes = targetMinutes.coerceIn(5, 240)
    val safeLessons = targetLessons.coerceIn(1, 20)
    val existingToday = learnerProgressDao.getDailyPlanForDayOnce(today)
    learnerProgressDao.upsertDailyPlan(
      DailyLearningPlanEntity(
        planId = existingToday?.planId ?: 0L,
        dateEpochDay = today,
        targetMinutes = safeMinutes,
        completedMinutes = existingToday?.completedMinutes ?: 0,
        targetLessons = safeLessons,
        completedLessons = existingToday?.completedLessons ?: 0,
        streakDays = existingToday?.streakDays ?: 0,
        updatedAt = now,
      )
    )
    val existingConfig = learnerProgressDao.getLocalLearnerConfigOnce()
    learnerProgressDao.upsertLocalLearnerConfig(
      (existingConfig ?: LocalLearnerConfigEntity()).copy(
        dailyTargetMinutes = safeMinutes,
        updatedAt = now,
      )
    )
  }

  /**
   * Idempotently ensures today's learning cadence target exists when Auto Check-In is enabled,
   * strictly recording 0 completed minutes, 0 completed lessons, and 0 streak days until real study occurs.
   */
  suspend fun ensureTodayPlanPrepared() {
    inWriteTransaction {
      val today = currentEpochDay()
      val existingToday = learnerProgressDao.getDailyPlanForDayOnce(today)
      if (existingToday == null) {
        val now = clockMillis().coerceAtLeast(1L)
        val localConfig = learnerProgressDao.getLocalLearnerConfigOnce()
        val targetMinutes = (localConfig?.dailyTargetMinutes
          ?: LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES).coerceIn(5, 240)
        learnerProgressDao.upsertDailyPlan(
          DailyLearningPlanEntity(
            planId = 0L,
            dateEpochDay = today,
            targetMinutes = targetMinutes,
            completedMinutes = 0,
            targetLessons = 1,
            completedLessons = 0,
            streakDays = 0,
            updatedAt = now,
          )
        )
      }
    }
  }

  suspend fun addReminder(
    title: String,
    hourOfDay: Int,
    minuteOfHour: Int,
    daysMask: Int = 0b1111111,
  ): Long {
    val now = clockMillis()
    val entity = ReminderEntity(
      title = title.trim(),
      hourOfDay = hourOfDay.coerceIn(0, 23),
      minuteOfHour = minuteOfHour.coerceIn(0, 59),
      daysMask = daysMask,
      isEnabled = true,
      createdAt = now,
      updatedAt = now,
    )
    val insertedId = learnerProgressDao.insertReminder(entity)
    reminderScheduler?.schedule(entity.copy(reminderId = insertedId))
    return insertedId
  }

  suspend fun updateReminder(
    reminderId: Long,
    title: String,
    hourOfDay: Int,
    minuteOfHour: Int,
    daysMask: Int = 0b1111111,
  ): Boolean {
    val existing = learnerProgressDao.getReminderById(reminderId) ?: return false
    val updated = existing.copy(
      title = title.trim().ifBlank { existing.title },
      hourOfDay = hourOfDay.coerceIn(0, 23),
      minuteOfHour = minuteOfHour.coerceIn(0, 59),
      daysMask = daysMask,
      updatedAt = clockMillis(),
    )
    learnerProgressDao.updateReminder(updated)
    if (updated.isEnabled) {
      reminderScheduler?.schedule(updated)
    } else {
      reminderScheduler?.cancel(reminderId = updated.reminderId)
    }
    return true
  }

  suspend fun setReminderEnabled(reminderId: Long, enabled: Boolean) {
    learnerProgressDao.setReminderEnabled(
      reminderId = reminderId,
      enabled = enabled,
      updatedAt = clockMillis(),
    )
    val updated = learnerProgressDao.getReminderById(reminderId)
    if (updated != null && updated.isEnabled) {
      reminderScheduler?.schedule(updated)
    } else {
      reminderScheduler?.cancel(reminderId = reminderId)
    }
  }

  suspend fun deleteReminder(reminderId: Long) {
    reminderScheduler?.cancel(reminderId = reminderId)
    learnerProgressDao.deleteReminder(reminderId = reminderId)
  }

  suspend fun cancelAllScheduledReminders() {
    val reminders = learnerProgressDao.getAllRemindersOnce()
    reminderScheduler?.cancelAll(reminders)
  }

  suspend fun syncAllScheduledReminders() {
    val reminders = learnerProgressDao.getAllRemindersOnce()
    reminderScheduler?.syncAll(reminders)
  }

  private data class DashboardBaseSnapshot(
    val courses: List<CourseEntity>,
    val totalLessons: Int,
    val levels: List<CourseLevelEntity>,
    val lessonProgress: List<LessonProgressEntity>,
    val attempts: List<AssessmentAttemptEntity>,
  )

  private data class LocalStudySnapshot(
    val allPlans: List<DailyLearningPlanEntity>,
    val reminders: List<ReminderEntity>,
    val localConfig: LocalLearnerConfigEntity?,
    val activeLessons: List<com.example.data.local.db.entity.LessonEntity>,
    val assessments: List<AssessmentEntity> = emptyList(),
    val activeModules: List<ModuleEntity> = emptyList(),
    val activeChapters: List<ChapterEntity> = emptyList(),
    val levelProgress: List<LevelProgressEntity> = emptyList(),
  )

  internal fun createDefaultAssessmentRepository(): AssessmentRepository =
    AssessmentRepository(
      curriculumDao = curriculumDao,
      learnerProgressDao = learnerProgressDao,
      clockMillis = clockMillis,
      database = database,
    )
}
