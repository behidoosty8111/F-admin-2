package com.example.data.curriculum

import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.ModuleEntity

/**
 * Deterministic curriculum hierarchy builder and progress-status evaluator.
 *
 * Default Prerequisite Policy (when explicit prerequisite tables are not defined):
 * 1. Curriculum nodes are ordered deterministically:
 *    - Courses: (sortOrder, courseId)
 *    - Levels: (levelNumber, sortOrder, levelId)
 *    - Modules: (sortOrder, moduleId)
 *    - Chapters: (sortOrder, chapterId)
 *    - Lessons: (sortOrder, lessonId)
 *    - Objectives: (sortOrder, objectiveId)
 * 2. Stored learner progress takes precedence when valid:
 *    - COMPLETED only if status == "completed" AND completedAt != null && completedAt > 0.
 *    - REVIEW_REQUIRED if status == "review_required".
 *    - IN_PROGRESS if status == "in_progress" (or invalid completion missing timestamp).
 * 3. For active lessons without started/completed/review progress:
 *    - The first active lesson of a published course is AVAILABLE as the learner's entry point.
 *    - The first active lesson of a subsequent level is AVAILABLE if the local
 *      LevelProgressEntity explicitly marks that level unlocked (isUnlocked == true), OR
 *      the immediately preceding active lesson in deterministic course order has a valid COMPLETED record.
 *    - Every other subsequent lesson is AVAILABLE only once its immediately preceding active
 *      lesson has a valid COMPLETED record; otherwise it remains LOCKED.
 * 4. No lesson is ever unlocked or marked completed from fabricated progress.
 */
object CurriculumHierarchyEngine {

  private data class OrderedLessonRef(
    val courseId: String,
    val levelId: String,
    val moduleId: String,
    val chapterId: String,
    val lesson: LessonEntity,
    val isFirstInLevel: Boolean,
  )

  fun buildHierarchy(
    courses: List<CourseEntity>,
    levels: List<CourseLevelEntity>,
    modules: List<ModuleEntity>,
    chapters: List<ChapterEntity>,
    lessons: List<LessonEntity>,
    objectives: List<LearningObjectiveEntity>,
    lessonProgress: List<LessonProgressEntity>,
    levelProgress: List<LevelProgressEntity>,
  ): List<CourseNode> {
    val lessonProgressById = lessonProgress.associateBy { it.lessonId }
    val levelProgressById = levelProgress.associateBy { it.levelId }

    val orderedCourses = courses
      .filter { it.isPublished }
      .sortedWith(compareBy<CourseEntity>({ it.sortOrder }, { it.courseId }))

    val levelsByCourse = levels
      .filter { it.isActive }
      .sortedWith(compareBy<CourseLevelEntity>({ it.levelNumber }, { it.sortOrder }, { it.levelId }))
      .groupBy { it.courseId }

    val modulesByLevel = modules
      .filter { it.isActive }
      .sortedWith(compareBy<ModuleEntity>({ it.sortOrder }, { it.moduleId }))
      .groupBy { it.levelId }

    val chaptersByModule = chapters
      .filter { it.isActive }
      .sortedWith(compareBy<ChapterEntity>({ it.sortOrder }, { it.chapterId }))
      .groupBy { it.moduleId }

    val lessonsByChapter = lessons
      .filter { it.isActive }
      .sortedWith(compareBy<LessonEntity>({ it.sortOrder }, { it.lessonId }))
      .groupBy { it.chapterId }

    val objectivesByLesson = objectives
      .sortedWith(compareBy<LearningObjectiveEntity>({ it.sortOrder }, { it.objectiveId }))
      .groupBy { it.lessonId }

    return orderedCourses.map { course ->
      val courseLevels = levelsByCourse[course.courseId].orEmpty()

      // Flatten active lessons in deterministic course order to evaluate sequential availability.
      val flattenedRefs = mutableListOf<OrderedLessonRef>()
      courseLevels.forEach { level ->
        var firstInThisLevel = true
        modulesByLevel[level.levelId].orEmpty().forEach { module ->
          chaptersByModule[module.moduleId].orEmpty().forEach { chapter ->
            lessonsByChapter[chapter.chapterId].orEmpty().forEach { lesson ->
              flattenedRefs += OrderedLessonRef(
                courseId = course.courseId,
                levelId = level.levelId,
                moduleId = module.moduleId,
                chapterId = chapter.chapterId,
                lesson = lesson,
                isFirstInLevel = firstInThisLevel,
              )
              firstInThisLevel = false
            }
          }
        }
      }

      val resolvedLessonStatusById = HashMap<String, LessonProgressStatus>(flattenedRefs.size)
      var previousCompleted = false
      flattenedRefs.forEachIndexed { index, ref ->
        val stored = lessonProgressById[ref.lesson.lessonId]
        val storedStatus = LessonProgressStatus.fromStoredProgress(stored)
        val levelExplicitlyUnlocked = levelProgressById[ref.levelId]?.isUnlocked == true

        val resolvedStatus = when (storedStatus) {
          LessonProgressStatus.COMPLETED -> LessonProgressStatus.COMPLETED
          LessonProgressStatus.REVIEW_REQUIRED -> LessonProgressStatus.REVIEW_REQUIRED
          LessonProgressStatus.IN_PROGRESS -> LessonProgressStatus.IN_PROGRESS
          LessonProgressStatus.AVAILABLE -> LessonProgressStatus.AVAILABLE
          LessonProgressStatus.LOCKED, null -> {
            val unlockedByPolicy = when {
              index == 0 -> true
              ref.isFirstInLevel && levelExplicitlyUnlocked -> true
              previousCompleted -> true
              else -> false
            }
            if (unlockedByPolicy) LessonProgressStatus.AVAILABLE else LessonProgressStatus.LOCKED
          }
        }
        resolvedLessonStatusById[ref.lesson.lessonId] = resolvedStatus
        previousCompleted = resolvedStatus == LessonProgressStatus.COMPLETED
      }

      var allPreviousLevelsCompleted = true
      val levelNodes = courseLevels.mapIndexed { levelIndex, level ->
        val moduleNodes = modulesByLevel[level.levelId].orEmpty().map { module ->
          val chapterNodes = chaptersByModule[module.moduleId].orEmpty().map { chapter ->
            val lessonNodes = lessonsByChapter[chapter.chapterId].orEmpty().map { lesson ->
              val status = resolvedLessonStatusById[lesson.lessonId] ?: LessonProgressStatus.LOCKED
              LessonNode(
                lesson = lesson,
                courseId = course.courseId,
                levelId = level.levelId,
                moduleId = module.moduleId,
                status = status,
                progress = lessonProgressById[lesson.lessonId],
                objectives = objectivesByLesson[lesson.lessonId].orEmpty(),
              )
            }
            ChapterNode(
              chapter = chapter,
              courseId = course.courseId,
              levelId = level.levelId,
              moduleId = module.moduleId,
              lessons = lessonNodes,
              summary = summarizeLessons(lessonNodes),
            )
          }
          val moduleLessons = chapterNodes.flatMap { it.lessons }
          ModuleNode(
            module = module,
            courseId = course.courseId,
            levelId = level.levelId,
            chapters = chapterNodes,
            summary = summarizeLessons(moduleLessons),
          )
        }

        val levelLessons = moduleNodes.flatMap { mod -> mod.chapters.flatMap { it.lessons } }
        val levelSummary = summarizeLessons(levelLessons)
        val explicitLevelUnlocked = levelProgressById[level.levelId]?.isUnlocked == true
        val hasUnlockedLesson = levelLessons.any { it.status != LessonProgressStatus.LOCKED }
        val isLevelUnlocked = levelIndex == 0 ||
          explicitLevelUnlocked ||
          allPreviousLevelsCompleted ||
          hasUnlockedLesson

        if (levelLessons.isNotEmpty() && levelSummary.completedLessons < levelSummary.totalLessons) {
          allPreviousLevelsCompleted = false
        }

        LevelNode(
          level = level,
          courseId = course.courseId,
          modules = moduleNodes,
          summary = levelSummary,
          isUnlocked = isLevelUnlocked,
        )
      }

      val courseLessons = levelNodes.flatMap { lvl ->
        lvl.modules.flatMap { mod -> mod.chapters.flatMap { it.lessons } }
      }
      val courseObjectives = courseLessons.flatMap { it.objectives }
        .sortedWith(compareBy({ it.sortOrder }, { it.objectiveId }))

      CourseNode(
        course = course,
        levels = levelNodes,
        summary = summarizeLessons(courseLessons),
        objectives = courseObjectives,
      )
    }
  }

  fun summarizeLessons(lessons: List<LessonNode>): NodeCompletionSummary {
    val total = lessons.size
    if (total == 0) {
      return NodeCompletionSummary(status = LessonProgressStatus.LOCKED)
    }
    var completed = 0
    var inProgress = 0
    var reviewRequired = 0
    var available = 0
    var locked = 0

    lessons.forEach { node ->
      when (node.status) {
        LessonProgressStatus.COMPLETED -> completed++
        LessonProgressStatus.IN_PROGRESS -> inProgress++
        LessonProgressStatus.REVIEW_REQUIRED -> reviewRequired++
        LessonProgressStatus.AVAILABLE -> available++
        LessonProgressStatus.LOCKED -> locked++
      }
    }

    val percent = ((completed * 100f) / total).toInt().coerceIn(0, 100)
    val aggregateStatus = when {
      completed == total -> LessonProgressStatus.COMPLETED
      reviewRequired > 0 -> LessonProgressStatus.REVIEW_REQUIRED
      inProgress > 0 || completed > 0 -> LessonProgressStatus.IN_PROGRESS
      available > 0 -> LessonProgressStatus.AVAILABLE
      else -> LessonProgressStatus.LOCKED
    }

    return NodeCompletionSummary(
      totalLessons = total,
      completedLessons = completed,
      inProgressLessons = inProgress,
      reviewRequiredLessons = reviewRequired,
      availableLessons = available,
      lockedLessons = locked,
      progressPercent = percent,
      status = aggregateStatus,
    )
  }
}
