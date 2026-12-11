package com.example.data.repository

import com.example.data.curriculum.ChapterDetailData
import com.example.data.curriculum.CourseDetailData
import com.example.data.curriculum.CourseNode
import com.example.data.curriculum.CurriculumHierarchyEngine
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonAdjacentRef
import com.example.data.curriculum.LessonNode
import com.example.data.curriculum.LessonOverviewData
import com.example.data.curriculum.LessonReaderData
import com.example.data.curriculum.LevelDetailData
import com.example.data.curriculum.LinkedAssessmentSummary
import com.example.data.curriculum.ModuleDetailData
import com.example.data.local.db.dao.CurriculumDao
import com.example.data.local.db.dao.LearnerProgressDao
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.AssessmentSessionEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.QuestionEntity
import com.example.domain.assessment.AssessmentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

interface CurriculumRepository {
  fun observePublishedCourses(): Flow<List<CourseEntity>>
  fun observeLevelsForCourse(courseId: String): Flow<List<CourseLevelEntity>>
  fun observeModulesForLevel(levelId: String): Flow<List<ModuleEntity>>
  fun observeChaptersForModule(moduleId: String): Flow<List<ChapterEntity>>
  fun observeLessonsForChapter(chapterId: String): Flow<List<LessonEntity>>

  fun observeCurriculumHierarchy(): Flow<List<CourseNode>>
  fun observeCourseDetail(courseId: String): Flow<CurriculumResourceState<CourseDetailData>>
  fun observeLevelDetail(levelId: String): Flow<CurriculumResourceState<LevelDetailData>>
  fun observeModuleDetail(moduleId: String): Flow<CurriculumResourceState<ModuleDetailData>>
  fun observeChapterDetail(chapterId: String): Flow<CurriculumResourceState<ChapterDetailData>>
  fun observeLessonOverview(lessonId: String): Flow<CurriculumResourceState<LessonOverviewData>>
  fun observeLessonReader(lessonId: String): Flow<CurriculumResourceState<LessonReaderData>>
}

class OfflineCurriculumRepository(
  private val curriculumDao: CurriculumDao,
  private val learnerProgressDao: LearnerProgressDao,
) : CurriculumRepository {

  override fun observePublishedCourses(): Flow<List<CourseEntity>> =
    curriculumDao.observePublishedCourses()

  override fun observeLevelsForCourse(courseId: String): Flow<List<CourseLevelEntity>> =
    curriculumDao.observeLevelsForCourse(courseId)

  override fun observeModulesForLevel(levelId: String): Flow<List<ModuleEntity>> =
    curriculumDao.observeModulesForLevel(levelId)

  override fun observeChaptersForModule(moduleId: String): Flow<List<ChapterEntity>> =
    curriculumDao.observeChaptersForModule(moduleId)

  override fun observeLessonsForChapter(chapterId: String): Flow<List<LessonEntity>> =
    curriculumDao.observeLessonsForChapter(chapterId)

  private fun observeSharedCatalogSnapshot(): Flow<SharedCatalogSnapshot> {
    return combine(
      curriculumDao.observePublishedCourses(),
      curriculumDao.observeAllLevels(),
      curriculumDao.observeAllActiveModules(),
      curriculumDao.observeAllActiveChapters(),
      curriculumDao.observeAllActiveLessons(),
    ) { courses, levels, modules, chapters, lessons ->
      SharedCatalogSnapshot(
        courses = courses,
        levels = levels,
        modules = modules,
        chapters = chapters,
        lessons = lessons,
      )
    }.combine(curriculumDao.observeAllActiveObjectives()) { catalog, objectives ->
      catalog.copy(objectives = objectives)
    }
  }

  private fun observeAssessmentBundleSnapshot(): Flow<AssessmentBundleSnapshot> {
    return combine(
      curriculumDao.observeAllAssessments(),
      curriculumDao.observeAllQuestions(),
      curriculumDao.observeAllAnswerOptions(),
      learnerProgressDao.observeAssessmentAttempts(),
      learnerProgressDao.observeAllActiveAssessmentSessions(),
    ) { assessments, questions, options, attempts, sessions ->
      AssessmentBundleSnapshot(
        assessments = assessments,
        questions = questions,
        options = options,
        attempts = attempts,
        sessions = sessions,
      )
    }
  }

  private fun resolveLinkedAssessments(
    courses: List<CourseNode>,
    bundle: AssessmentBundleSnapshot,
    predicate: (AssessmentEntity, AssessmentType?) -> Boolean,
  ): List<LinkedAssessmentSummary> {
    if (bundle.assessments.isEmpty()) return emptyList()
    val linkContext = AssessmentCatalogResolver.buildCurriculumLinkContext(courses)
    val questionsByAssessment = bundle.questions.groupBy { it.assessmentId }
    val optionsByQuestion = bundle.options.groupBy { it.questionId }
    val attemptsByAssessment = bundle.attempts.groupBy { it.assessmentId }
    val sessionsByAssessment = bundle.sessions.associateBy { it.assessmentId }

    return bundle.assessments.mapNotNull { assessment ->
      val parsedType = AssessmentType.fromStorageKey(assessment.assessmentType)
      if (!predicate(assessment, parsedType)) return@mapNotNull null
      val qList = questionsByAssessment[assessment.assessmentId].orEmpty()
      val oList = qList.flatMap { optionsByQuestion[it.questionId].orEmpty() }
      val item = AssessmentCatalogResolver.resolveCatalogItem(
        assessment = assessment,
        questions = qList,
        options = oList,
        attempts = attemptsByAssessment[assessment.assessmentId].orEmpty(),
        activeSession = sessionsByAssessment[assessment.assessmentId],
        hierarchy = courses,
        curriculumContext = linkContext,
      )
      AssessmentCatalogResolver.toLinkedSummary(item)
    }
  }

  override fun observeCurriculumHierarchy(): Flow<List<CourseNode>> {
    return combine(
      observeSharedCatalogSnapshot(),
      learnerProgressDao.observeLessonProgress(),
      learnerProgressDao.observeLevelProgress(),
    ) { catalog, lessonProgress, levelProgress ->
      CurriculumHierarchyEngine.buildHierarchy(
        courses = catalog.courses,
        levels = catalog.levels,
        modules = catalog.modules,
        chapters = catalog.chapters,
        lessons = catalog.lessons,
        objectives = catalog.objectives,
        lessonProgress = lessonProgress,
        levelProgress = levelProgress,
      )
    }
  }

  override fun observeCourseDetail(
    courseId: String,
  ): Flow<CurriculumResourceState<CourseDetailData>> =
    observeCurriculumHierarchy()
      .map<List<CourseNode>, CurriculumResourceState<CourseDetailData>> { courses ->
        val found = courses.firstOrNull { it.course.courseId == courseId }
        if (found == null) {
          CurriculumResourceState.Missing(courseId)
        } else {
          CurriculumResourceState.Success(CourseDetailData(courseNode = found))
        }
      }
      .onStart { emit(CurriculumResourceState.Loading) }
      .catch { error -> emit(CurriculumResourceState.Error(error.message ?: "Unknown error")) }

  override fun observeLevelDetail(
    levelId: String,
  ): Flow<CurriculumResourceState<LevelDetailData>> =
    observeCurriculumHierarchy()
      .map<List<CourseNode>, CurriculumResourceState<LevelDetailData>> { courses ->
        var match: LevelDetailData? = null
        for (courseNode in courses) {
          val levelNode = courseNode.levels.firstOrNull { it.level.levelId == levelId }
          if (levelNode != null) {
            val levelObjectives = levelNode.modules
              .flatMap { it.chapters }
              .flatMap { it.lessons }
              .flatMap { it.objectives }
              .sortedWith(compareBy({ it.sortOrder }, { it.objectiveId }))
            match = LevelDetailData(
              course = courseNode.course,
              levelNode = levelNode,
              objectives = levelObjectives,
            )
            break
          }
        }
        if (match == null) {
          CurriculumResourceState.Missing(levelId)
        } else {
          CurriculumResourceState.Success(match)
        }
      }
      .onStart { emit(CurriculumResourceState.Loading) }
      .catch { error -> emit(CurriculumResourceState.Error(error.message ?: "Unknown error")) }

  override fun observeModuleDetail(
    moduleId: String,
  ): Flow<CurriculumResourceState<ModuleDetailData>> =
    observeCurriculumHierarchy()
      .map<List<CourseNode>, CurriculumResourceState<ModuleDetailData>> { courses ->
        var match: ModuleDetailData? = null
        outer@ for (courseNode in courses) {
          for (levelNode in courseNode.levels) {
            val moduleNode = levelNode.modules.firstOrNull { it.module.moduleId == moduleId }
            if (moduleNode != null) {
              val moduleObjectives = moduleNode.chapters
                .flatMap { it.lessons }
                .flatMap { it.objectives }
                .sortedWith(compareBy({ it.sortOrder }, { it.objectiveId }))
              match = ModuleDetailData(
                course = courseNode.course,
                level = levelNode.level,
                moduleNode = moduleNode,
                objectives = moduleObjectives,
              )
              break@outer
            }
          }
        }
        if (match == null) {
          CurriculumResourceState.Missing(moduleId)
        } else {
          CurriculumResourceState.Success(match)
        }
      }
      .onStart { emit(CurriculumResourceState.Loading) }
      .catch { error -> emit(CurriculumResourceState.Error(error.message ?: "Unknown error")) }

  override fun observeChapterDetail(
    chapterId: String,
  ): Flow<CurriculumResourceState<ChapterDetailData>> =
    combine(
      observeCurriculumHierarchy(),
      observeAssessmentBundleSnapshot(),
    ) { courses, assessmentBundle ->
      var match: ChapterDetailData? = null
      outer@ for (courseNode in courses) {
        for (levelNode in courseNode.levels) {
          for (moduleNode in levelNode.modules) {
            val chapterNode = moduleNode.chapters.firstOrNull { it.chapter.chapterId == chapterId }
            if (chapterNode != null) {
              val chapterObjectives = chapterNode.lessons
                .flatMap { it.objectives }
                .sortedWith(compareBy({ it.sortOrder }, { it.objectiveId }))
              val linkedExams = resolveLinkedAssessments(courses, assessmentBundle) { assessment, type ->
                type == AssessmentType.CHAPTER_EXAM && assessment.chapterId == chapterId
              }
              match = ChapterDetailData(
                course = courseNode.course,
                level = levelNode.level,
                module = moduleNode.module,
                chapterNode = chapterNode,
                objectives = chapterObjectives,
                assessments = linkedExams,
              )
              break@outer
            }
          }
        }
      }
      if (match == null) {
        CurriculumResourceState.Missing(chapterId)
      } else {
        CurriculumResourceState.Success(match)
      }
    }
      .onStart { emit(CurriculumResourceState.Loading) }
      .catch { error -> emit(CurriculumResourceState.Error(error.message ?: "Unknown error")) }

  override fun observeLessonOverview(
    lessonId: String,
  ): Flow<CurriculumResourceState<LessonOverviewData>> =
    combine(
      observeCurriculumHierarchy(),
      observeAssessmentBundleSnapshot(),
    ) { courses, assessmentBundle ->
      val found = findLessonLocation(courses, lessonId)
      if (found == null) {
        CurriculumResourceState.Missing(lessonId)
      } else {
        val linkedAssessments = resolveLinkedAssessments(courses, assessmentBundle) { assessment, type ->
          type == AssessmentType.LESSON_ASSESSMENT && assessment.lessonId == lessonId
        }
        CurriculumResourceState.Success(
          LessonOverviewData(
            course = found.course,
            level = found.level,
            module = found.module,
            chapter = found.chapter,
            lessonNode = found.lessonNode,
            assessments = linkedAssessments,
          )
        )
      }
    }
      .onStart { emit(CurriculumResourceState.Loading) }
      .catch { error -> emit(CurriculumResourceState.Error(error.message ?: "Unknown error")) }

  override fun observeLessonReader(
    lessonId: String,
  ): Flow<CurriculumResourceState<LessonReaderData>> =
    combine(
      observeCurriculumHierarchy(),
      curriculumDao.observeAllLessonContentsForLesson(lessonId),
      curriculumDao.observeAllPracticalExercisesForLesson(lessonId),
      learnerProgressDao.observeBookmarkForLesson(lessonId),
      learnerProgressDao.observeNotesForLesson(lessonId),
    ) { courses, contents, exercises, bookmark, notes ->
      ReaderIntermediate(courses, contents, exercises, bookmark != null, notes)
    }.combine(
      combine(
        observeAssessmentBundleSnapshot(),
        curriculumDao.observeLessonById(lessonId),
        learnerProgressDao.observeLessonProgressById(lessonId),
      ) { bundle, rawLesson, rawProgress ->
        Triple(bundle, rawLesson, rawProgress)
      }
    ) { raw, (assessmentBundle, rawLesson, rawProgress) ->
      val found = findLessonLocation(raw.courses, lessonId)
      if (found != null) {
        val activeContents = raw.contents.filter { it.isActive && !it.isDeprecated }
        val activeExercises = raw.exercises.filter { it.isActive && !it.isDeprecated }
        val linkedAssessments = resolveLinkedAssessments(raw.courses, assessmentBundle) { assessment, type ->
          type == AssessmentType.LESSON_ASSESSMENT && assessment.lessonId == lessonId
        }
        CurriculumResourceState.Success(
          LessonReaderData(
            course = found.course,
            level = found.level,
            module = found.module,
            chapter = found.chapter,
            lessonNode = found.lessonNode,
            contents = activeContents,
            practicalExercises = activeExercises,
            isBookmarked = raw.isBookmarked,
            notes = raw.notes,
            previousLesson = found.previousLesson,
            nextLesson = found.nextLesson,
            assessments = linkedAssessments,
            isDeprecatedArchive = false,
          )
        )
      } else if (
        rawLesson != null &&
        (rawProgress != null || raw.isBookmarked || raw.notes.isNotEmpty())
      ) {
        val archivedChapter = curriculumDao.getChapterByIdOnce(rawLesson.chapterId)
        val archivedModule = archivedChapter?.let { curriculumDao.getModuleByIdOnce(it.moduleId) }
        val archivedLevel = archivedModule?.let { curriculumDao.getLevelByIdOnce(it.levelId) }
        val archivedCourse = archivedLevel?.let { curriculumDao.getCourseByIdOnce(it.courseId) }
        if (archivedChapter != null && archivedModule != null && archivedLevel != null && archivedCourse != null) {
          val archivedObjectives = curriculumDao.getAllObjectivesForLessonIncludingDeprecatedOnce(lessonId)
          val resolvedStatus = com.example.data.curriculum.LessonProgressStatus.fromStoredProgress(rawProgress)
            ?: com.example.data.curriculum.LessonProgressStatus.AVAILABLE
          val archivedNode = LessonNode(
            lesson = rawLesson,
            courseId = archivedCourse.courseId,
            levelId = archivedLevel.levelId,
            moduleId = archivedModule.moduleId,
            status = resolvedStatus,
            progress = rawProgress,
            objectives = archivedObjectives,
          )
          CurriculumResourceState.Success(
            LessonReaderData(
              course = archivedCourse,
              level = archivedLevel,
              module = archivedModule,
              chapter = archivedChapter,
              lessonNode = archivedNode,
              contents = raw.contents,
              practicalExercises = raw.exercises,
              isBookmarked = raw.isBookmarked,
              notes = raw.notes,
              previousLesson = null,
              nextLesson = null,
              assessments = emptyList(),
              isDeprecatedArchive = true,
            )
          )
        } else {
          CurriculumResourceState.Missing(lessonId)
        }
      } else {
        CurriculumResourceState.Missing(lessonId)
      }
    }
      .onStart { emit(CurriculumResourceState.Loading) }
      .catch { error -> emit(CurriculumResourceState.Error(error.message ?: "Unknown error")) }

  private fun findLessonLocation(
    courses: List<CourseNode>,
    lessonId: String,
  ): LocatedLesson? {
    for (courseNode in courses) {
      val flattened = mutableListOf<LocatedLessonItem>()
      for (levelNode in courseNode.levels) {
        for (moduleNode in levelNode.modules) {
          for (chapterNode in moduleNode.chapters) {
            for (lessonNode in chapterNode.lessons) {
              flattened += LocatedLessonItem(
                course = courseNode.course,
                level = levelNode.level,
                module = moduleNode.module,
                chapter = chapterNode.chapter,
                lessonNode = lessonNode,
              )
            }
          }
        }
      }
      val targetIndex = flattened.indexOfFirst { it.lessonNode.lesson.lessonId == lessonId }
      if (targetIndex >= 0) {
        val target = flattened[targetIndex]
        val prev = flattened.getOrNull(targetIndex - 1)?.lessonNode?.let { node ->
          LessonAdjacentRef(
            lessonId = node.lesson.lessonId,
            title = node.lesson.title,
            titleFa = node.lesson.titleFa,
            status = node.status,
          )
        }
        val next = flattened.getOrNull(targetIndex + 1)?.lessonNode?.let { node ->
          LessonAdjacentRef(
            lessonId = node.lesson.lessonId,
            title = node.lesson.title,
            titleFa = node.lesson.titleFa,
            status = node.status,
          )
        }
        return LocatedLesson(
          course = target.course,
          level = target.level,
          module = target.module,
          chapter = target.chapter,
          lessonNode = target.lessonNode,
          previousLesson = prev,
          nextLesson = next,
        )
      }
    }
    return null
  }

  private data class LocatedLessonItem(
    val course: CourseEntity,
    val level: CourseLevelEntity,
    val module: ModuleEntity,
    val chapter: ChapterEntity,
    val lessonNode: LessonNode,
  )

  private data class LocatedLesson(
    val course: CourseEntity,
    val level: CourseLevelEntity,
    val module: ModuleEntity,
    val chapter: ChapterEntity,
    val lessonNode: LessonNode,
    val previousLesson: LessonAdjacentRef?,
    val nextLesson: LessonAdjacentRef?,
  )

  private data class SharedCatalogSnapshot(
    val courses: List<CourseEntity> = emptyList(),
    val levels: List<CourseLevelEntity> = emptyList(),
    val modules: List<ModuleEntity> = emptyList(),
    val chapters: List<ChapterEntity> = emptyList(),
    val lessons: List<LessonEntity> = emptyList(),
    val objectives: List<LearningObjectiveEntity> = emptyList(),
  )

  private data class AssessmentBundleSnapshot(
    val assessments: List<AssessmentEntity> = emptyList(),
    val questions: List<QuestionEntity> = emptyList(),
    val options: List<AnswerOptionEntity> = emptyList(),
    val attempts: List<AssessmentAttemptEntity> = emptyList(),
    val sessions: List<AssessmentSessionEntity> = emptyList(),
  )

  private data class ReaderIntermediate(
    val courses: List<CourseNode>,
    val contents: List<LessonContentEntity>,
    val exercises: List<com.example.data.local.db.entity.PracticalExerciseEntity>,
    val isBookmarked: Boolean,
    val notes: List<com.example.data.local.db.entity.LessonNoteEntity>,
  )
}
