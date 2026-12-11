package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.curriculum.CourseNode
import com.example.data.curriculum.CurriculumHierarchyEngine
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.curriculum.LinkedAssessmentSummary
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.dao.CurriculumDao
import com.example.data.local.db.dao.LearnerProgressDao
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.AssessmentSessionEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.QuestionEntity
import com.example.domain.assessment.AssessmentCurriculumLinkContext
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.assessment.AssessmentJsonCodec
import com.example.domain.assessment.AssessmentScorer
import com.example.domain.assessment.AssessmentSessionPlanner
import com.example.domain.assessment.AssessmentType
import com.example.domain.assessment.AssessmentValidationIssue
import com.example.domain.assessment.AssessmentValidationResult
import com.example.domain.assessment.AssessmentValidator
import com.example.domain.assessment.DifficultyScoreStats
import com.example.domain.assessment.QuestionDifficulty
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import java.util.UUID
import kotlin.random.Random

enum class AssessmentAccessBlocker {
  MISSING,
  INACTIVE,
  LESSON_LOCKED,
  CHAPTER_LOCKED,
  INVALID_QUESTIONS,
}

data class AssessmentCatalogItem(
  val assessment: AssessmentEntity,
  val assessmentType: AssessmentType?,
  val feedbackMode: AssessmentFeedbackMode?,
  val validation: AssessmentValidationResult,
  val isLocked: Boolean,
  val accessBlocker: AssessmentAccessBlocker?,
  val courseTitle: String? = null,
  val courseTitleFa: String? = null,
  val levelTitle: String? = null,
  val levelTitleFa: String? = null,
  val moduleTitle: String? = null,
  val moduleTitleFa: String? = null,
  val chapterTitle: String? = null,
  val chapterTitleFa: String? = null,
  val lessonTitle: String? = null,
  val lessonTitleFa: String? = null,
  val activeSession: AssessmentSessionEntity? = null,
  val attemptCount: Int = 0,
  val latestAttempt: AssessmentAttemptEntity? = null,
  val bestScorePercent: Int? = null,
)

data class PreparedAssessmentQuestion(
  val index: Int,
  val question: QuestionEntity,
  val difficulty: QuestionDifficulty,
  val orderedOptions: List<AnswerOptionEntity>,
  val correctOptionId: String,
  val selectedOptionId: String?,
  val isFeedbackRevealed: Boolean,
)

data class ActiveAssessmentSessionState(
  val session: AssessmentSessionEntity,
  val orderedQuestions: List<PreparedAssessmentQuestion>,
  val currentQuestionIndex: Int,
  val answeredCount: Int,
  val unansweredCount: Int,
)

data class AssessmentDetailData(
  val catalogItem: AssessmentCatalogItem,
  val attempts: List<AssessmentAttemptEntity>,
  val activeSessionState: ActiveAssessmentSessionState?,
)

sealed interface AssessmentDetailState {
  data object Loading : AssessmentDetailState
  data class Missing(val assessmentId: String) : AssessmentDetailState
  data class Success(val data: AssessmentDetailData) : AssessmentDetailState
  data class Error(val message: String) : AssessmentDetailState
}

data class AttemptQuestionReviewItem(
  val index: Int,
  val question: QuestionEntity,
  val difficulty: QuestionDifficulty?,
  val options: List<AnswerOptionEntity>,
  val selectedOptionId: String?,
  val correctOptionId: String?,
  val isCorrect: Boolean,
  val isUnanswered: Boolean,
)

data class AssessmentAttemptDetailData(
  val attempt: AssessmentAttemptEntity,
  val assessment: AssessmentEntity?,
  val assessmentType: AssessmentType?,
  val feedbackMode: AssessmentFeedbackMode?,
  val difficultyBreakdown: Map<QuestionDifficulty, DifficultyScoreStats>,
  val questionReviews: List<AttemptQuestionReviewItem>,
  val isAssessmentLocked: Boolean,
  val canRetake: Boolean,
)

sealed interface AssessmentAttemptDetailState {
  data object Loading : AssessmentAttemptDetailState
  data class Missing(val attemptId: Long) : AssessmentAttemptDetailState
  data class Success(val data: AssessmentAttemptDetailData) : AssessmentAttemptDetailState
  data class Error(val message: String) : AssessmentAttemptDetailState
}

sealed interface AssessmentStartOutcome {
  data class Ready(val assessmentId: String, val resumed: Boolean) : AssessmentStartOutcome
  data class Blocked(
    val blocker: AssessmentAccessBlocker,
    val issues: List<AssessmentValidationIssue> = emptyList(),
  ) : AssessmentStartOutcome
}

sealed interface AssessmentSubmitOutcome {
  data class Submitted(
    val attemptId: Long,
    val assessmentId: String,
    val duplicatePrevented: Boolean = false,
  ) : AssessmentSubmitOutcome

  data class Blocked(
    val blocker: AssessmentAccessBlocker,
    val issues: List<AssessmentValidationIssue> = emptyList(),
  ) : AssessmentSubmitOutcome
}

internal object AssessmentCatalogResolver {
  fun buildCurriculumLinkContext(hierarchy: List<CourseNode>): AssessmentCurriculumLinkContext {
    val lessonChapter = mutableMapOf<String, String>()
    val chapterModule = mutableMapOf<String, String>()
    val moduleLevel = mutableMapOf<String, String>()
    val levelCourse = mutableMapOf<String, String>()

    for (courseNode in hierarchy) {
      for (levelNode in courseNode.levels) {
        levelCourse[levelNode.level.levelId] = courseNode.course.courseId
        for (moduleNode in levelNode.modules) {
          moduleLevel[moduleNode.module.moduleId] = levelNode.level.levelId
          for (chapterNode in moduleNode.chapters) {
            chapterModule[chapterNode.chapter.chapterId] = moduleNode.module.moduleId
            for (lessonNode in chapterNode.lessons) {
              lessonChapter[lessonNode.lesson.lessonId] = chapterNode.chapter.chapterId
            }
          }
        }
      }
    }

    return AssessmentCurriculumLinkContext(
      activeLessonChapterById = lessonChapter,
      activeChapterModuleById = chapterModule,
      activeModuleLevelById = moduleLevel,
      activeLevelCourseById = levelCourse,
    )
  }

  fun resolveCatalogItem(
    assessment: AssessmentEntity,
    questions: List<QuestionEntity>,
    options: List<AnswerOptionEntity>,
    attempts: List<AssessmentAttemptEntity>,
    activeSession: AssessmentSessionEntity?,
    hierarchy: List<CourseNode>,
    curriculumContext: AssessmentCurriculumLinkContext = buildCurriculumLinkContext(hierarchy),
  ): AssessmentCatalogItem {
    val validation = AssessmentValidator.validate(
      assessment = assessment,
      questions = questions,
      options = options,
      curriculumContext = curriculumContext,
    )

    val location = locateCurriculumMetadata(
      assessment = assessment,
      assessmentType = validation.assessmentType,
      hierarchy = hierarchy,
    )

    val isLocked = when {
      !assessment.isActive -> true
      validation.assessmentType == AssessmentType.LESSON_ASSESSMENT -> {
        location.lessonStatus == null || location.lessonStatus == LessonProgressStatus.LOCKED
      }
      validation.assessmentType == AssessmentType.CHAPTER_EXAM -> {
        location.chapterStatus == null || location.chapterStatus == LessonProgressStatus.LOCKED
      }
      else -> false
    }

    val blocker = when {
      !assessment.isActive -> AssessmentAccessBlocker.INACTIVE
      !validation.isValid -> AssessmentAccessBlocker.INVALID_QUESTIONS
      isLocked && validation.assessmentType == AssessmentType.CHAPTER_EXAM -> AssessmentAccessBlocker.CHAPTER_LOCKED
      isLocked && validation.assessmentType == AssessmentType.LESSON_ASSESSMENT -> AssessmentAccessBlocker.LESSON_LOCKED
      else -> null
    }

    val sortedAttempts = attempts.sortedWith(
      compareByDescending<AssessmentAttemptEntity> { it.completedAt }
        .thenByDescending { it.attemptId }
    )
    val latestAttempt = sortedAttempts.firstOrNull()
    val bestScore = sortedAttempts.maxOfOrNull { it.scorePercent }

    return AssessmentCatalogItem(
      assessment = assessment,
      assessmentType = validation.assessmentType,
      feedbackMode = validation.feedbackMode,
      validation = validation,
      isLocked = isLocked,
      accessBlocker = blocker,
      courseTitle = location.course?.title,
      courseTitleFa = location.course?.titleFa,
      levelTitle = location.level?.title,
      levelTitleFa = location.level?.titleFa,
      moduleTitle = location.module?.title,
      moduleTitleFa = location.module?.titleFa,
      chapterTitle = location.chapter?.title,
      chapterTitleFa = location.chapter?.titleFa,
      lessonTitle = location.lesson?.title,
      lessonTitleFa = location.lesson?.titleFa,
      activeSession = activeSession,
      attemptCount = sortedAttempts.size,
      latestAttempt = latestAttempt,
      bestScorePercent = bestScore,
    )
  }

  fun toLinkedSummary(item: AssessmentCatalogItem): LinkedAssessmentSummary {
    return LinkedAssessmentSummary(
      assessmentId = item.assessment.assessmentId,
      title = item.assessment.title,
      titleFa = item.assessment.titleFa,
      assessmentType = item.assessmentType,
      feedbackMode = item.feedbackMode,
      questionCount = item.validation.validatedQuestions.size.takeIf { it > 0 }
        ?: item.assessmentType?.requiredQuestionCount
        ?: 0,
      isValid = item.validation.isValid,
      isLocked = item.isLocked,
      attemptCount = item.attemptCount,
      latestAttemptScorePercent = item.latestAttempt?.scorePercent,
      latestAttemptPassed = item.latestAttempt?.passed,
      hasActiveSession = item.activeSession != null,
    )
  }

  private data class LocatedMetadata(
    val course: CourseEntity? = null,
    val level: CourseLevelEntity? = null,
    val module: ModuleEntity? = null,
    val chapter: ChapterEntity? = null,
    val lesson: LessonEntity? = null,
    val lessonStatus: LessonProgressStatus? = null,
    val chapterStatus: LessonProgressStatus? = null,
  )

  private fun locateCurriculumMetadata(
    assessment: AssessmentEntity,
    assessmentType: AssessmentType?,
    hierarchy: List<CourseNode>,
  ): LocatedMetadata {
    val targetLessonId = assessment.lessonId?.trim()?.takeIf { it.isNotEmpty() }
    val targetChapterId = assessment.chapterId?.trim()?.takeIf { it.isNotEmpty() }

    if (assessmentType == AssessmentType.LESSON_ASSESSMENT && targetLessonId != null) {
      for (courseNode in hierarchy) {
        for (levelNode in courseNode.levels) {
          for (moduleNode in levelNode.modules) {
            for (chapterNode in moduleNode.chapters) {
              val lessonNode = chapterNode.lessons.firstOrNull { it.lesson.lessonId == targetLessonId }
              if (lessonNode != null) {
                return LocatedMetadata(
                  course = courseNode.course,
                  level = levelNode.level,
                  module = moduleNode.module,
                  chapter = chapterNode.chapter,
                  lesson = lessonNode.lesson,
                  lessonStatus = lessonNode.status,
                  chapterStatus = chapterNode.summary.status,
                )
              }
            }
          }
        }
      }
    }

    if (targetChapterId != null) {
      for (courseNode in hierarchy) {
        for (levelNode in courseNode.levels) {
          for (moduleNode in levelNode.modules) {
            val chapterNode = moduleNode.chapters.firstOrNull { it.chapter.chapterId == targetChapterId }
            if (chapterNode != null) {
              return LocatedMetadata(
                course = courseNode.course,
                level = levelNode.level,
                module = moduleNode.module,
                chapter = chapterNode.chapter,
                chapterStatus = chapterNode.summary.status,
              )
            }
          }
        }
      }
    }

    return LocatedMetadata()
  }
}

class AssessmentRepository(
  private val curriculumDao: CurriculumDao,
  private val learnerProgressDao: LearnerProgressDao,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val database: FAdminDatabase? = null,
  private val randomProvider: () -> Random = { Random.Default },
) {

  private fun observeHierarchy(): Flow<List<CourseNode>> {
    val curriculumFlow = combine(
      curriculumDao.observePublishedCourses(),
      curriculumDao.observeAllLevels(),
      curriculumDao.observeAllActiveModules(),
      curriculumDao.observeAllActiveChapters(),
      curriculumDao.observeAllActiveLessons(),
    ) { courses, levels, modules, chapters, lessons ->
      CurriculumSnapshot(courses, levels, modules, chapters, lessons)
    }

    return combine(
      curriculumFlow,
      learnerProgressDao.observeLessonProgress(),
      learnerProgressDao.observeLevelProgress(),
    ) { curriculum, lessonProgress, levelProgress ->
      CurriculumHierarchyEngine.buildHierarchy(
        courses = curriculum.courses,
        levels = curriculum.levels,
        modules = curriculum.modules,
        chapters = curriculum.chapters,
        lessons = curriculum.lessons,
        objectives = emptyList(),
        lessonProgress = lessonProgress,
        levelProgress = levelProgress,
      )
    }
  }

  fun observeAssessmentCatalog(): Flow<List<AssessmentCatalogItem>> {
    return combine(
      observeHierarchy(),
      curriculumDao.observeAllAssessments(),
      curriculumDao.observeAllQuestions(),
      curriculumDao.observeAllAnswerOptions(),
      learnerProgressDao.observeAssessmentAttempts(),
    ) { hierarchy, assessments, questions, options, attempts ->
      CatalogIntermediate(hierarchy, assessments, questions, options, attempts)
    }.combine(learnerProgressDao.observeAllActiveAssessmentSessions()) { base, sessions ->
      val linkContext = AssessmentCatalogResolver.buildCurriculumLinkContext(base.hierarchy)
      val questionsByAssessment = base.questions.groupBy { it.assessmentId }
      val optionsByQuestion = base.options.groupBy { it.questionId }
      val attemptsByAssessment = base.attempts.groupBy { it.assessmentId }
      val sessionsByAssessment = sessions.associateBy { it.assessmentId }

      base.assessments.map { assessment ->
        val qList = questionsByAssessment[assessment.assessmentId].orEmpty()
        val oList = qList.flatMap { optionsByQuestion[it.questionId].orEmpty() }
        AssessmentCatalogResolver.resolveCatalogItem(
          assessment = assessment,
          questions = qList,
          options = oList,
          attempts = attemptsByAssessment[assessment.assessmentId].orEmpty(),
          activeSession = sessionsByAssessment[assessment.assessmentId],
          hierarchy = base.hierarchy,
          curriculumContext = linkContext,
        )
      }
    }
  }

  fun observeAssessmentDetail(assessmentId: String): Flow<AssessmentDetailState> {
    val assessmentDataFlow = combine(
      curriculumDao.observeAssessmentById(assessmentId),
      curriculumDao.observeQuestionsForAssessment(assessmentId),
      curriculumDao.observeOptionsForAssessment(assessmentId),
      learnerProgressDao.observeAttemptsForAssessment(assessmentId),
      learnerProgressDao.observeActiveAssessmentSession(assessmentId),
    ) { assessment, questions, options, attempts, session ->
      SingleAssessmentRaw(assessment, questions, options, attempts, session)
    }

    return combine(
      observeHierarchy(),
      assessmentDataFlow,
    ) { hierarchy, raw ->
      val assessment = raw.assessment ?: return@combine AssessmentDetailState.Missing(assessmentId)
      val linkContext = AssessmentCatalogResolver.buildCurriculumLinkContext(hierarchy)
      val catalogItem = AssessmentCatalogResolver.resolveCatalogItem(
        assessment = assessment,
        questions = raw.questions,
        options = raw.options,
        attempts = raw.attempts,
        activeSession = raw.session,
        hierarchy = hierarchy,
        curriculumContext = linkContext,
      )
      val activeSessionState = buildActiveSessionState(
        session = raw.session,
        catalogItem = catalogItem,
      )
      AssessmentDetailState.Success(
        AssessmentDetailData(
          catalogItem = catalogItem,
          attempts = raw.attempts,
          activeSessionState = activeSessionState,
        )
      )
    }
      .onStart { emit(AssessmentDetailState.Loading) }
      .catch { error -> emit(AssessmentDetailState.Error(error.message ?: "Unknown error")) }
  }

  fun observeAttemptResult(attemptId: Long): Flow<AssessmentAttemptDetailState> {
    return combine(
      learnerProgressDao.observeAttemptById(attemptId),
      observeAssessmentCatalog(),
      curriculumDao.observeAllAssessmentsIncludingDeprecated(),
      curriculumDao.observeAllQuestionsIncludingDeprecated(),
      curriculumDao.observeAllAnswerOptionsIncludingDeprecated(),
    ) { attempt, catalog, allAssessments, allQuestions, allOptions ->
      if (attempt == null) {
        return@combine AssessmentAttemptDetailState.Missing(attemptId)
      }
      val catalogItem = catalog.firstOrNull { it.assessment.assessmentId == attempt.assessmentId }
      val assessment = catalogItem?.assessment
        ?: allAssessments.firstOrNull { it.assessmentId == attempt.assessmentId }

      val selectedAnswers = AssessmentJsonCodec.decodeSelectedAnswers(attempt.selectedAnswersJson)
      val immutableSnapshots = AssessmentJsonCodec.decodeQuestionSnapshots(attempt.questionSnapshotsJson)

      val reviews = if (immutableSnapshots.isNotEmpty()) {
        immutableSnapshots.mapIndexed { index, snap ->
          val syntheticQuestion = QuestionEntity(
            questionId = snap.questionId,
            assessmentId = attempt.assessmentId,
            prompt = snap.prompt,
            promptFa = snap.promptFa,
            scenarioText = snap.scenarioText,
            scenarioTextFa = snap.scenarioTextFa,
            questionType = snap.questionType,
            difficulty = snap.difficulty,
            explanation = snap.explanation,
            explanationFa = snap.explanationFa,
            points = snap.points,
            sortOrder = snap.sortOrder,
          )
          val syntheticOptions = snap.options
            .sortedWith(compareBy({ it.sortOrder }, { it.optionId }))
            .map { opt ->
              AnswerOptionEntity(
                optionId = opt.optionId,
                questionId = snap.questionId,
                label = opt.label,
                labelFa = opt.labelFa,
                isCorrect = opt.isCorrect,
                sortOrder = opt.sortOrder,
              )
            }
          val correctOptionId = syntheticOptions.firstOrNull { it.isCorrect }?.optionId
          val selectedOptionId = selectedAnswers[snap.questionId]?.takeIf { sel ->
            syntheticOptions.any { it.optionId == sel }
          }
          val isUnanswered = selectedOptionId == null
          val isCorrect = !isUnanswered && selectedOptionId == correctOptionId
          AttemptQuestionReviewItem(
            index = index,
            question = syntheticQuestion,
            difficulty = QuestionDifficulty.fromStorageKey(snap.difficulty),
            options = syntheticOptions,
            selectedOptionId = selectedOptionId,
            correctOptionId = correctOptionId,
            isCorrect = isCorrect,
            isUnanswered = isUnanswered,
          )
        }
      } else {
        val assessmentQuestions = allQuestions
          .filter { it.assessmentId == attempt.assessmentId }
          .sortedWith(compareBy({ it.sortOrder }, { it.questionId }))
        val optionsByQuestion = allOptions.groupBy { it.questionId }

        val recordedOrder = AssessmentJsonCodec.decodeQuestionOrder(attempt.questionOrderJson)
        val orderedQuestions = if (recordedOrder.isNotEmpty()) {
          val byId = assessmentQuestions.associateBy { it.questionId }
          val fromOrder = recordedOrder.mapNotNull { byId[it] }
          val remaining = assessmentQuestions.filter { it.questionId !in recordedOrder.toSet() }
          fromOrder + remaining
        } else {
          assessmentQuestions
        }

        orderedQuestions.mapIndexed { index, question ->
          val qOptions = optionsByQuestion[question.questionId].orEmpty()
            .sortedWith(compareBy({ it.sortOrder }, { it.optionId }))
          val correctOptionId = qOptions.firstOrNull { it.isCorrect }?.optionId
          val selectedOptionId = selectedAnswers[question.questionId]?.takeIf { sel ->
            qOptions.any { it.optionId == sel }
          }
          val isUnanswered = selectedOptionId == null
          val isCorrect = !isUnanswered && selectedOptionId == correctOptionId
          AttemptQuestionReviewItem(
            index = index,
            question = question,
            difficulty = QuestionDifficulty.fromStorageKey(question.difficulty),
            options = qOptions,
            selectedOptionId = selectedOptionId,
            correctOptionId = correctOptionId,
            isCorrect = isCorrect,
            isUnanswered = isUnanswered,
          )
        }
      }

      val decodedBreakdown = AssessmentJsonCodec.decodeDifficultyBreakdown(attempt.difficultyBreakdownJson)
      val resolvedBreakdown = if (decodedBreakdown.isNotEmpty()) {
        decodedBreakdown
      } else {
        // Fallback summary if attempt was migrated from schema v4 without breakdown JSON
        QuestionDifficulty.entries.associateWith { diff ->
          val items = reviews.filter { it.difficulty == diff }
          DifficultyScoreStats(
            total = items.size,
            correct = items.count { it.isCorrect },
            incorrect = items.count { !it.isCorrect && !it.isUnanswered },
            unanswered = items.count { it.isUnanswered },
          )
        }.filterValues { it.total > 0 }
      }

      AssessmentAttemptDetailState.Success(
        AssessmentAttemptDetailData(
          attempt = attempt,
          assessment = assessment,
          assessmentType = AssessmentType.fromStorageKey(attempt.assessmentType) ?: catalogItem?.assessmentType,
          feedbackMode = AssessmentFeedbackMode.fromStorageKey(attempt.feedbackMode) ?: catalogItem?.feedbackMode,
          difficultyBreakdown = resolvedBreakdown,
          questionReviews = reviews,
          isAssessmentLocked = catalogItem?.isLocked ?: (assessment?.isDeprecated == true),
          canRetake = catalogItem != null &&
            !catalogItem.isLocked &&
            !catalogItem.assessment.isDeprecated &&
            catalogItem.validation.isValid,
        )
      )
    }
      .onStart { emit(AssessmentAttemptDetailState.Loading) }
      .catch { error -> emit(AssessmentAttemptDetailState.Error(error.message ?: "Unknown error")) }
  }

  suspend fun startOrResumeAssessment(assessmentId: String): AssessmentStartOutcome {
    return inWriteTransaction {
      val snapshot = loadSnapshotOnce(assessmentId)
        ?: return@inWriteTransaction AssessmentStartOutcome.Blocked(AssessmentAccessBlocker.MISSING)

      if (!snapshot.catalogItem.assessment.isActive) {
        return@inWriteTransaction AssessmentStartOutcome.Blocked(
          blocker = AssessmentAccessBlocker.INACTIVE,
          issues = snapshot.catalogItem.validation.issues,
        )
      }

      if (snapshot.catalogItem.isLocked) {
        val blocker = if (snapshot.catalogItem.assessmentType == AssessmentType.CHAPTER_EXAM) {
          AssessmentAccessBlocker.CHAPTER_LOCKED
        } else {
          AssessmentAccessBlocker.LESSON_LOCKED
        }
        return@inWriteTransaction AssessmentStartOutcome.Blocked(
          blocker = blocker,
          issues = snapshot.catalogItem.validation.issues,
        )
      }

      if (!snapshot.catalogItem.validation.isValid) {
        return@inWriteTransaction AssessmentStartOutcome.Blocked(
          blocker = AssessmentAccessBlocker.INVALID_QUESTIONS,
          issues = snapshot.catalogItem.validation.issues,
        )
      }

      val existingSession = learnerProgressDao.getActiveAssessmentSessionOnce(assessmentId)
      if (existingSession != null && isSessionCompatible(existingSession, snapshot.catalogItem)) {
        return@inWriteTransaction AssessmentStartOutcome.Ready(
          assessmentId = assessmentId,
          resumed = true,
        )
      }

      val nextAttemptNumber = (learnerProgressDao.getMaxAttemptNumberOnce(assessmentId) ?: 0) + 1
      val validatedQuestions = snapshot.catalogItem.validation.validatedQuestions
      val planned = AssessmentSessionPlanner.planOrder(
        assessment = snapshot.catalogItem.assessment,
        validatedQuestions = validatedQuestions,
        attemptNumber = nextAttemptNumber,
        random = randomProvider(),
      )
      val now = clockMillis().coerceAtLeast(1L)
      val submissionKey = "${assessmentId}_att_${nextAttemptNumber}_${UUID.randomUUID()}"
      val feedbackModeKey = snapshot.catalogItem.feedbackMode?.storageKey
        ?: AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey

      learnerProgressDao.upsertActiveAssessmentSession(
        AssessmentSessionEntity(
          assessmentId = assessmentId,
          attemptNumber = nextAttemptNumber,
          assessmentVersion = snapshot.catalogItem.assessment.assessmentVersion,
          feedbackMode = feedbackModeKey,
          questionOrderJson = AssessmentJsonCodec.encodeQuestionOrder(planned.orderedQuestionIds),
          optionOrderMapJson = AssessmentJsonCodec.encodeOptionOrderMap(planned.optionOrderByQuestionId),
          selectedAnswersJson = "{}",
          revealedFeedbackJson = "[]",
          currentQuestionIndex = 0,
          pendingSubmissionKey = submissionKey,
          startedAt = now,
          updatedAt = now,
        )
      )

      AssessmentStartOutcome.Ready(
        assessmentId = assessmentId,
        resumed = false,
      )
    }
  }

  suspend fun selectAnswer(
    assessmentId: String,
    questionId: String,
    optionId: String,
  ): Boolean {
    return inWriteTransaction {
      val session = learnerProgressDao.getActiveAssessmentSessionOnce(assessmentId) ?: return@inWriteTransaction false
      val snapshot = loadSnapshotOnce(assessmentId) ?: return@inWriteTransaction false
      if (snapshot.catalogItem.isLocked || !snapshot.catalogItem.validation.isValid) {
        return@inWriteTransaction false
      }
      val question = snapshot.catalogItem.validation.validatedQuestions
        .firstOrNull { it.entity.questionId == questionId } ?: return@inWriteTransaction false
      if (question.options.none { it.optionId == optionId }) {
        return@inWriteTransaction false
      }

      val revealed = AssessmentJsonCodec.decodeRevealedFeedback(session.revealedFeedbackJson)
      val isPractice = AssessmentFeedbackMode.fromStorageKey(session.feedbackMode) ==
        AssessmentFeedbackMode.PRACTICE_IMMEDIATE
      if (isPractice && questionId in revealed) {
        // Answer is finalized for immediate practice review once Check Answer was invoked.
        return@inWriteTransaction false
      }

      val selected = AssessmentJsonCodec.decodeSelectedAnswers(session.selectedAnswersJson).toMutableMap()
      selected[questionId] = optionId

      learnerProgressDao.upsertActiveAssessmentSession(
        session.copy(
          selectedAnswersJson = AssessmentJsonCodec.encodeSelectedAnswers(selected),
          updatedAt = clockMillis().coerceAtLeast(1L),
        )
      )
      true
    }
  }

  suspend fun setCurrentQuestionIndex(
    assessmentId: String,
    index: Int,
  ): Boolean {
    return inWriteTransaction {
      val session = learnerProgressDao.getActiveAssessmentSessionOnce(assessmentId) ?: return@inWriteTransaction false
      val orderedIds = AssessmentJsonCodec.decodeQuestionOrder(session.questionOrderJson)
      if (orderedIds.isEmpty()) return@inWriteTransaction false
      val clamped = index.coerceIn(0, orderedIds.lastIndex)
      learnerProgressDao.upsertActiveAssessmentSession(
        session.copy(
          currentQuestionIndex = clamped,
          updatedAt = clockMillis().coerceAtLeast(1L),
        )
      )
      true
    }
  }

  suspend fun revealPracticeFeedback(
    assessmentId: String,
    questionId: String,
  ): Boolean {
    return inWriteTransaction {
      val session = learnerProgressDao.getActiveAssessmentSessionOnce(assessmentId) ?: return@inWriteTransaction false
      val snapshot = loadSnapshotOnce(assessmentId) ?: return@inWriteTransaction false
      val mode = snapshot.catalogItem.feedbackMode ?: return@inWriteTransaction false
      if (mode != AssessmentFeedbackMode.PRACTICE_IMMEDIATE) {
        // Strict rule: Formal exam mode NEVER reveals feedback or explanations before final submission.
        return@inWriteTransaction false
      }

      val selected = AssessmentJsonCodec.decodeSelectedAnswers(session.selectedAnswersJson)
      if (!selected.containsKey(questionId)) {
        return@inWriteTransaction false
      }

      val revealed = AssessmentJsonCodec.decodeRevealedFeedback(session.revealedFeedbackJson).toMutableSet()
      revealed += questionId

      learnerProgressDao.upsertActiveAssessmentSession(
        session.copy(
          revealedFeedbackJson = AssessmentJsonCodec.encodeRevealedFeedback(revealed),
          updatedAt = clockMillis().coerceAtLeast(1L),
        )
      )
      true
    }
  }

  suspend fun submitAssessment(
    assessmentId: String,
    explicitSubmissionKey: String? = null,
  ): AssessmentSubmitOutcome {
    return inWriteTransaction {
      if (!explicitSubmissionKey.isNullOrBlank()) {
        val existingByExplicitKey = learnerProgressDao.getAttemptBySubmissionKeyOnce(explicitSubmissionKey)
        if (existingByExplicitKey != null) {
          return@inWriteTransaction AssessmentSubmitOutcome.Submitted(
            attemptId = existingByExplicitKey.attemptId,
            assessmentId = assessmentId,
            duplicatePrevented = true,
          )
        }
      }

      val session = learnerProgressDao.getActiveAssessmentSessionOnce(assessmentId)
        ?: return@inWriteTransaction AssessmentSubmitOutcome.Blocked(AssessmentAccessBlocker.MISSING)

      val effectiveKey = explicitSubmissionKey?.takeIf { it.isNotBlank() } ?: session.pendingSubmissionKey
      val existingAttempt = learnerProgressDao.getAttemptBySubmissionKeyOnce(effectiveKey)
      if (existingAttempt != null) {
        learnerProgressDao.deleteActiveAssessmentSession(assessmentId)
        return@inWriteTransaction AssessmentSubmitOutcome.Submitted(
          attemptId = existingAttempt.attemptId,
          assessmentId = assessmentId,
          duplicatePrevented = true,
        )
      }

      val snapshot = loadSnapshotOnce(assessmentId)
        ?: return@inWriteTransaction AssessmentSubmitOutcome.Blocked(AssessmentAccessBlocker.MISSING)

      if (snapshot.catalogItem.isLocked) {
        val blocker = if (snapshot.catalogItem.assessmentType == AssessmentType.CHAPTER_EXAM) {
          AssessmentAccessBlocker.CHAPTER_LOCKED
        } else {
          AssessmentAccessBlocker.LESSON_LOCKED
        }
        return@inWriteTransaction AssessmentSubmitOutcome.Blocked(
          blocker = blocker,
          issues = snapshot.catalogItem.validation.issues,
        )
      }

      if (!snapshot.catalogItem.validation.isValid) {
        return@inWriteTransaction AssessmentSubmitOutcome.Blocked(
          blocker = AssessmentAccessBlocker.INVALID_QUESTIONS,
          issues = snapshot.catalogItem.validation.issues,
        )
      }

      val validatedById = snapshot.catalogItem.validation.validatedQuestions.associateBy { it.entity.questionId }
      val sessionQuestionOrder = AssessmentJsonCodec.decodeQuestionOrder(session.questionOrderJson)
      val orderedQuestions = if (sessionQuestionOrder.size == validatedById.size &&
        sessionQuestionOrder.all { it in validatedById }
      ) {
        sessionQuestionOrder.map { validatedById.getValue(it) }
      } else {
        snapshot.catalogItem.validation.validatedQuestions
      }

      val selectedAnswers = AssessmentJsonCodec.decodeSelectedAnswers(session.selectedAnswersJson)
      val completedAt = clockMillis().coerceAtLeast(session.startedAt)
      val breakdown = AssessmentScorer.score(
        assessment = snapshot.catalogItem.assessment,
        validatedQuestions = orderedQuestions,
        selectedAnswers = selectedAnswers,
        startedAtMillis = session.startedAt,
        completedAtMillis = completedAt,
      )

      val maxExistingAttemptNum = learnerProgressDao.getMaxAttemptNumberOnce(assessmentId) ?: 0
      val attemptNumber = maxOf(maxExistingAttemptNum + 1, session.attemptNumber)

      val questionSnapshotsJson = AssessmentJsonCodec.encodeQuestionSnapshots(
        AssessmentJsonCodec.buildQuestionSnapshotsFromValidated(orderedQuestions)
      )

      val insertedId = learnerProgressDao.insertAssessmentAttempt(
        AssessmentAttemptEntity(
          assessmentId = assessmentId,
          attemptNumber = attemptNumber,
          scorePercent = breakdown.scorePercent,
          correctCount = breakdown.correctCount,
          incorrectCount = breakdown.incorrectCount,
          unansweredCount = breakdown.unansweredCount,
          totalQuestions = breakdown.totalQuestions,
          passed = breakdown.passed,
          assessmentType = snapshot.catalogItem.assessmentType?.storageKey
            ?: snapshot.catalogItem.assessment.assessmentType,
          assessmentVersion = snapshot.catalogItem.assessment.assessmentVersion,
          feedbackMode = snapshot.catalogItem.feedbackMode?.storageKey ?: session.feedbackMode,
          difficultyBreakdownJson = AssessmentJsonCodec.encodeDifficultyBreakdown(breakdown.difficultyBreakdown),
          selectedAnswersJson = AssessmentJsonCodec.encodeSelectedAnswers(selectedAnswers),
          questionOrderJson = AssessmentJsonCodec.encodeQuestionOrder(orderedQuestions.map { it.entity.questionId }),
          durationSeconds = breakdown.durationSeconds,
          startedAt = session.startedAt,
          completedAt = completedAt,
          submissionKey = effectiveKey,
          questionSnapshotsJson = questionSnapshotsJson,
        )
      )

      learnerProgressDao.deleteActiveAssessmentSession(assessmentId)

      AssessmentSubmitOutcome.Submitted(
        attemptId = insertedId,
        assessmentId = assessmentId,
        duplicatePrevented = false,
      )
    }
  }

  suspend fun discardActiveSession(assessmentId: String) {
    learnerProgressDao.deleteActiveAssessmentSession(assessmentId)
  }

  private fun isSessionCompatible(
    session: AssessmentSessionEntity,
    catalogItem: AssessmentCatalogItem,
  ): Boolean {
    if (session.assessmentVersion != catalogItem.assessment.assessmentVersion) return false
    val validatedById = catalogItem.validation.validatedQuestions.associateBy { it.entity.questionId }
    val sessionIds = AssessmentJsonCodec.decodeQuestionOrder(session.questionOrderJson)
    if (sessionIds.size != validatedById.size || sessionIds.toSet() != validatedById.keys) {
      return false
    }
    val optionOrderMap = AssessmentJsonCodec.decodeOptionOrderMap(session.optionOrderMapJson)
    return validatedById.all { (qId, vq) ->
      val storedOpts = optionOrderMap[qId].orEmpty()
      val actualOpts = vq.options.map { it.optionId }.toSet()
      storedOpts.size == actualOpts.size && storedOpts.toSet() == actualOpts
    }
  }

  private fun buildActiveSessionState(
    session: AssessmentSessionEntity?,
    catalogItem: AssessmentCatalogItem,
  ): ActiveAssessmentSessionState? {
    if (session == null || !catalogItem.validation.isValid || catalogItem.isLocked) return null
    if (!isSessionCompatible(session, catalogItem)) return null

    val validatedById = catalogItem.validation.validatedQuestions.associateBy { it.entity.questionId }
    val orderedIds = AssessmentJsonCodec.decodeQuestionOrder(session.questionOrderJson)
    val optionOrderMap = AssessmentJsonCodec.decodeOptionOrderMap(session.optionOrderMapJson)
    val selectedAnswers = AssessmentJsonCodec.decodeSelectedAnswers(session.selectedAnswersJson)
    val revealedFeedback = if (catalogItem.feedbackMode == AssessmentFeedbackMode.PRACTICE_IMMEDIATE) {
      AssessmentJsonCodec.decodeRevealedFeedback(session.revealedFeedbackJson)
    } else {
      emptySet()
    }

    val prepared = orderedIds.mapIndexed { idx, qId ->
      val vq = validatedById.getValue(qId)
      val optionsById = vq.options.associateBy { it.optionId }
      val orderedOptions = optionOrderMap[qId].orEmpty().mapNotNull { optionsById[it] }
      val selectedOptionId = selectedAnswers[qId]?.takeIf { it in optionsById }
      PreparedAssessmentQuestion(
        index = idx,
        question = vq.entity,
        difficulty = vq.difficulty,
        orderedOptions = orderedOptions,
        correctOptionId = vq.correctOptionId,
        selectedOptionId = selectedOptionId,
        isFeedbackRevealed = qId in revealedFeedback,
      )
    }

    val answeredCount = prepared.count { it.selectedOptionId != null }
    val clampedIndex = session.currentQuestionIndex.coerceIn(0, (prepared.size - 1).coerceAtLeast(0))

    return ActiveAssessmentSessionState(
      session = session,
      orderedQuestions = prepared,
      currentQuestionIndex = clampedIndex,
      answeredCount = answeredCount,
      unansweredCount = (prepared.size - answeredCount).coerceAtLeast(0),
    )
  }

  private suspend fun loadSnapshotOnce(assessmentId: String): SingleAssessmentSnapshot? {
    val assessment = curriculumDao.getAssessmentByIdOnce(assessmentId) ?: return null
    val questions = curriculumDao.getQuestionsForAssessmentOnce(assessmentId)
    val options = curriculumDao.getOptionsForAssessmentOnce(assessmentId)
    val hierarchy = buildHierarchyOnce()
    val linkContext = AssessmentCatalogResolver.buildCurriculumLinkContext(hierarchy)
    val activeSession = learnerProgressDao.getActiveAssessmentSessionOnce(assessmentId)
    val catalogItem = AssessmentCatalogResolver.resolveCatalogItem(
      assessment = assessment,
      questions = questions,
      options = options,
      attempts = emptyList(),
      activeSession = activeSession,
      hierarchy = hierarchy,
      curriculumContext = linkContext,
    )
    return SingleAssessmentSnapshot(catalogItem = catalogItem)
  }

  private suspend fun buildHierarchyOnce(): List<CourseNode> {
    val courses = curriculumDao.getPublishedCoursesOnce()
    val levels = curriculumDao.getAllActiveLevelsOnce()
    val modules = curriculumDao.getAllActiveModulesOnce()
    val chapters = curriculumDao.getAllActiveChaptersOnce()
    val lessons = curriculumDao.getAllActiveLessonsOnce()
    val lessonProgress = learnerProgressDao.getAllLessonProgressOnce()
    val levelProgress = levels.mapNotNull { learnerProgressDao.getLevelProgressOnce(it.levelId) }
    return CurriculumHierarchyEngine.buildHierarchy(
      courses = courses,
      levels = levels,
      modules = modules,
      chapters = chapters,
      lessons = lessons,
      objectives = emptyList(),
      lessonProgress = lessonProgress,
      levelProgress = levelProgress,
    )
  }

  private suspend fun <T> inWriteTransaction(block: suspend () -> T): T {
    val db = database ?: return block()
    return db.withTransaction { block() }
  }

  private data class CurriculumSnapshot(
    val courses: List<CourseEntity>,
    val levels: List<CourseLevelEntity>,
    val modules: List<ModuleEntity>,
    val chapters: List<ChapterEntity>,
    val lessons: List<LessonEntity>,
  )

  private data class CatalogIntermediate(
    val hierarchy: List<CourseNode>,
    val assessments: List<AssessmentEntity>,
    val questions: List<QuestionEntity>,
    val options: List<AnswerOptionEntity>,
    val attempts: List<AssessmentAttemptEntity>,
  )

  private data class SingleAssessmentRaw(
    val assessment: AssessmentEntity?,
    val questions: List<QuestionEntity>,
    val options: List<AnswerOptionEntity>,
    val attempts: List<AssessmentAttemptEntity>,
    val session: AssessmentSessionEntity?,
  )

  private data class SingleAssessmentSnapshot(
    val catalogItem: AssessmentCatalogItem,
  )
}
