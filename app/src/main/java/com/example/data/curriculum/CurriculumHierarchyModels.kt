package com.example.data.curriculum

import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.LessonNoteEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.PracticalExerciseEntity

/**
 * Canonical learning status supported by the F ADMIN curriculum engine.
 */
enum class LessonProgressStatus(val storageKey: String) {
  LOCKED("locked"),
  AVAILABLE("available"),
  IN_PROGRESS("in_progress"),
  COMPLETED("completed"),
  REVIEW_REQUIRED("review_required");

  companion object {
    fun isValidCompletionRecord(progress: LessonProgressEntity?): Boolean {
      if (progress == null) return false
      return progress.status.equals(COMPLETED.storageKey, ignoreCase = true) &&
        progress.completedAt != null &&
        progress.completedAt > 0L
    }

    fun fromStoredProgress(progress: LessonProgressEntity?): LessonProgressStatus? {
      if (progress == null) return null
      val normalized = progress.status.trim().lowercase()
      return when (normalized) {
        COMPLETED.storageKey -> {
          // Never mark a lesson completed without a valid completion timestamp record.
          if (isValidCompletionRecord(progress)) COMPLETED else IN_PROGRESS
        }
        REVIEW_REQUIRED.storageKey -> REVIEW_REQUIRED
        IN_PROGRESS.storageKey -> IN_PROGRESS
        AVAILABLE.storageKey -> AVAILABLE
        LOCKED.storageKey -> LOCKED
        else -> {
          if (progress.completionPercent in 1..99 || progress.timeSpentSeconds > 0L) {
            IN_PROGRESS
          } else {
            null
          }
        }
      }
    }
  }
}

data class NodeCompletionSummary(
  val totalLessons: Int = 0,
  val completedLessons: Int = 0,
  val inProgressLessons: Int = 0,
  val reviewRequiredLessons: Int = 0,
  val availableLessons: Int = 0,
  val lockedLessons: Int = 0,
  val progressPercent: Int = 0,
  val status: LessonProgressStatus = LessonProgressStatus.LOCKED,
)

data class LessonNode(
  val lesson: LessonEntity,
  val courseId: String,
  val levelId: String,
  val moduleId: String,
  val status: LessonProgressStatus,
  val progress: LessonProgressEntity?,
  val objectives: List<LearningObjectiveEntity>,
)

data class ChapterNode(
  val chapter: ChapterEntity,
  val courseId: String,
  val levelId: String,
  val moduleId: String,
  val lessons: List<LessonNode>,
  val summary: NodeCompletionSummary,
)

data class ModuleNode(
  val module: ModuleEntity,
  val courseId: String,
  val levelId: String,
  val chapters: List<ChapterNode>,
  val summary: NodeCompletionSummary,
) {
  val totalChapters: Int get() = chapters.size
}

data class LevelNode(
  val level: CourseLevelEntity,
  val courseId: String,
  val modules: List<ModuleNode>,
  val summary: NodeCompletionSummary,
  val isUnlocked: Boolean,
) {
  val totalModules: Int get() = modules.size
  val totalChapters: Int get() = modules.sumOf { it.totalChapters }
}

data class CourseNode(
  val course: CourseEntity,
  val levels: List<LevelNode>,
  val summary: NodeCompletionSummary,
  val objectives: List<LearningObjectiveEntity>,
) {
  val totalLevels: Int get() = levels.size
  val totalModules: Int get() = levels.sumOf { it.totalModules }
  val totalChapters: Int get() = levels.sumOf { it.totalChapters }
}

sealed interface CurriculumResourceState<out T> {
  data object Loading : CurriculumResourceState<Nothing>
  data class Empty(val reason: String? = null) : CurriculumResourceState<Nothing>
  data class Missing(val targetId: String) : CurriculumResourceState<Nothing>
  data class Success<T>(val data: T) : CurriculumResourceState<T>
  data class Error(val message: String) : CurriculumResourceState<Nothing>
}

data class LinkedAssessmentSummary(
  val assessmentId: String,
  val title: String,
  val titleFa: String,
  val assessmentType: com.example.domain.assessment.AssessmentType?,
  val feedbackMode: com.example.domain.assessment.AssessmentFeedbackMode?,
  val questionCount: Int,
  val isValid: Boolean,
  val isLocked: Boolean,
  val attemptCount: Int,
  val latestAttemptScorePercent: Int? = null,
  val latestAttemptPassed: Boolean? = null,
  val hasActiveSession: Boolean = false,
)

data class CourseDetailData(
  val courseNode: CourseNode,
)

data class LevelDetailData(
  val course: CourseEntity,
  val levelNode: LevelNode,
  val objectives: List<LearningObjectiveEntity>,
)

data class ModuleDetailData(
  val course: CourseEntity,
  val level: CourseLevelEntity,
  val moduleNode: ModuleNode,
  val objectives: List<LearningObjectiveEntity>,
)

data class ChapterDetailData(
  val course: CourseEntity,
  val level: CourseLevelEntity,
  val module: ModuleEntity,
  val chapterNode: ChapterNode,
  val objectives: List<LearningObjectiveEntity>,
  val assessments: List<LinkedAssessmentSummary> = emptyList(),
)

data class LessonOverviewData(
  val course: CourseEntity,
  val level: CourseLevelEntity,
  val module: ModuleEntity,
  val chapter: ChapterEntity,
  val lessonNode: LessonNode,
  val assessments: List<LinkedAssessmentSummary> = emptyList(),
)

data class LessonAdjacentRef(
  val lessonId: String,
  val title: String,
  val titleFa: String,
  val status: LessonProgressStatus,
)

data class LessonReaderData(
  val course: CourseEntity,
  val level: CourseLevelEntity,
  val module: ModuleEntity,
  val chapter: ChapterEntity,
  val lessonNode: LessonNode,
  val contents: List<LessonContentEntity>,
  val practicalExercises: List<PracticalExerciseEntity>,
  val isBookmarked: Boolean,
  val notes: List<LessonNoteEntity>,
  val previousLesson: LessonAdjacentRef?,
  val nextLesson: LessonAdjacentRef?,
  val assessments: List<LinkedAssessmentSummary> = emptyList(),
  val isDeprecatedArchive: Boolean = false,
)
