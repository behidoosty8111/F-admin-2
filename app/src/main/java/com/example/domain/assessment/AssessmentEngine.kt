package com.example.domain.assessment

import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.QuestionEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AssessmentType(
  val storageKey: String,
  val requiredQuestionCount: Int,
  val requiredDifficultyCounts: Map<QuestionDifficulty, Int>,
) {
  LESSON_ASSESSMENT(
    storageKey = "lesson_assessment",
    requiredQuestionCount = 20,
    requiredDifficultyCounts = mapOf(
      QuestionDifficulty.EASY to 4,
      QuestionDifficulty.MEDIUM to 6,
      QuestionDifficulty.DIFFICULT to 4,
      QuestionDifficulty.CHALLENGING to 6,
    ),
  ),
  CHAPTER_EXAM(
    storageKey = "chapter_exam",
    requiredQuestionCount = 30,
    requiredDifficultyCounts = mapOf(
      QuestionDifficulty.EASY to 6,
      QuestionDifficulty.MEDIUM to 9,
      QuestionDifficulty.DIFFICULT to 6,
      QuestionDifficulty.CHALLENGING to 9,
    ),
  );

  val minimumChallengingPercent: Int = 30

  companion object {
    fun fromStorageKey(raw: String?): AssessmentType? {
      val normalized = raw?.trim()?.lowercase().orEmpty()
      return entries.firstOrNull { it.storageKey == normalized }
    }
  }
}

enum class AssessmentFeedbackMode(val storageKey: String) {
  PRACTICE_IMMEDIATE("practice_immediate"),
  EXAM_AFTER_SUBMISSION("exam_after_submission");

  companion object {
    fun fromStorageKey(raw: String?): AssessmentFeedbackMode? {
      val normalized = raw?.trim()?.lowercase().orEmpty()
      return entries.firstOrNull { it.storageKey == normalized }
    }

    fun resolveOrNull(raw: String?, type: AssessmentType?): AssessmentFeedbackMode? {
      val trimmed = raw?.trim().orEmpty()
      if (trimmed.isEmpty()) {
        return when (type) {
          AssessmentType.CHAPTER_EXAM -> EXAM_AFTER_SUBMISSION
          AssessmentType.LESSON_ASSESSMENT -> PRACTICE_IMMEDIATE
          null -> null
        }
      }
      return fromStorageKey(trimmed)
    }
  }
}

enum class QuestionDifficulty(val storageKey: String, val rank: Int) {
  EASY("easy", 0),
  MEDIUM("medium", 1),
  DIFFICULT("difficult", 2),
  CHALLENGING("challenging", 3);

  companion object {
    fun fromStorageKey(raw: String?): QuestionDifficulty? {
      val normalized = raw?.trim()?.lowercase().orEmpty()
      return entries.firstOrNull { it.storageKey == normalized }
    }
  }
}

enum class AssessmentValidationCode {
  ASSESSMENT_MISSING,
  ASSESSMENT_INACTIVE,
  INVALID_ASSESSMENT_TYPE,
  INVALID_FEEDBACK_MODE,
  INVALID_VERSION,
  INVALID_APPROVED_THRESHOLD,
  MISSING_LESSON_ASSOCIATION,
  MISSING_CHAPTER_ASSOCIATION,
  CONFLICTING_LESSON_ASSOCIATION,
  INCOMPATIBLE_CURRICULUM_HIERARCHY,
  INVALID_QUESTION_COUNT,
  INVALID_DIFFICULTY_DISTRIBUTION,
  INSUFFICIENT_CHALLENGING_RATIO,
  INVALID_DIFFICULTY_ORDER,
  DUPLICATE_QUESTION_ID,
  INVALID_QUESTION_ID,
  INCOMPATIBLE_QUESTION_ASSESSMENT,
  EMPTY_QUESTION_PROMPT,
  UNSUPPORTED_QUESTION_TYPE,
  INVALID_QUESTION_DIFFICULTY,
  INVALID_OPTION_COUNT,
  INVALID_OPTION_ID,
  DUPLICATE_OPTION_ID,
  EMPTY_OPTION_LABEL,
  INVALID_CORRECT_OPTION_COUNT,
}

data class AssessmentValidationIssue(
  val code: AssessmentValidationCode,
  val message: String,
  val messageFa: String,
  val questionId: String? = null,
)

data class ValidatedQuestion(
  val entity: QuestionEntity,
  val difficulty: QuestionDifficulty,
  val options: List<AnswerOptionEntity>,
  val correctOptionId: String,
)

data class AssessmentCurriculumLinkContext(
  val activeLessonChapterById: Map<String, String> = emptyMap(),
  val activeChapterModuleById: Map<String, String> = emptyMap(),
  val activeModuleLevelById: Map<String, String> = emptyMap(),
  val activeLevelCourseById: Map<String, String> = emptyMap(),
)

data class AssessmentValidationResult(
  val isValid: Boolean,
  val assessmentType: AssessmentType?,
  val feedbackMode: AssessmentFeedbackMode?,
  val validatedQuestions: List<ValidatedQuestion>,
  val actualDifficultyCounts: Map<QuestionDifficulty, Int>,
  val issues: List<AssessmentValidationIssue>,
)

@Serializable
data class DifficultyScoreStats(
  val total: Int = 0,
  val correct: Int = 0,
  val incorrect: Int = 0,
  val unanswered: Int = 0,
) {
  val percent: Int
    get() = if (total > 0) ((correct * 100f) / total).roundToInt().coerceIn(0, 100) else 0
}

@Serializable
data class AttemptOptionSnapshot(
  val optionId: String,
  val label: String,
  val labelFa: String = "",
  val isCorrect: Boolean = false,
  val sortOrder: Int = 0,
)

@Serializable
data class AttemptQuestionSnapshot(
  val questionId: String,
  val prompt: String,
  val promptFa: String = "",
  val scenarioText: String = "",
  val scenarioTextFa: String = "",
  val questionType: String = "single_choice",
  val difficulty: String = "medium",
  val explanation: String = "",
  val explanationFa: String = "",
  val points: Int = 1,
  val sortOrder: Int = 0,
  val options: List<AttemptOptionSnapshot> = emptyList(),
)

data class AssessmentScoreBreakdown(
  val totalQuestions: Int,
  val correctCount: Int,
  val incorrectCount: Int,
  val unansweredCount: Int,
  val scorePercent: Int,
  val difficultyBreakdown: Map<QuestionDifficulty, DifficultyScoreStats>,
  val passed: Boolean?,
  val durationSeconds: Long,
)

object AssessmentValidator {
  const val REQUIRED_OPTIONS_PER_QUESTION = 4
  const val SUPPORTED_QUESTION_TYPE = "single_choice"

  fun validate(
    assessment: AssessmentEntity?,
    questions: List<QuestionEntity>,
    options: List<AnswerOptionEntity>,
    curriculumContext: AssessmentCurriculumLinkContext? = null,
  ): AssessmentValidationResult {
    if (assessment == null) {
      return AssessmentValidationResult(
        isValid = false,
        assessmentType = null,
        feedbackMode = null,
        validatedQuestions = emptyList(),
        actualDifficultyCounts = emptyMap(),
        issues = listOf(
          AssessmentValidationIssue(
            code = AssessmentValidationCode.ASSESSMENT_MISSING,
            message = "Assessment record was not found in the local database.",
            messageFa = "اطلاعات این آزمون در پایگاه‌داده محلی یافت نشد.",
          )
        ),
      )
    }

    val issues = mutableListOf<AssessmentValidationIssue>()

    if (!assessment.isActive) {
      issues += AssessmentValidationIssue(
        code = AssessmentValidationCode.ASSESSMENT_INACTIVE,
        message = "Assessment '${assessment.assessmentId}' is inactive.",
        messageFa = "آزمون «${assessment.assessmentId}» در حال حاضر غیرفعال است.",
      )
    }

    val parsedType = AssessmentType.fromStorageKey(assessment.assessmentType)
    if (parsedType == null) {
      issues += AssessmentValidationIssue(
        code = AssessmentValidationCode.INVALID_ASSESSMENT_TYPE,
        message = "Unsupported assessment type '${assessment.assessmentType}'. Expected 'lesson_assessment' or 'chapter_exam'.",
        messageFa = "نوع آزمون «${assessment.assessmentType}» معتبر نیست. فقط آزمون درس یا آزمون فصل پشتیبانی می‌شود.",
      )
    }

    val parsedMode = AssessmentFeedbackMode.resolveOrNull(assessment.feedbackMode, parsedType)
    if (parsedMode == null) {
      issues += AssessmentValidationIssue(
        code = AssessmentValidationCode.INVALID_FEEDBACK_MODE,
        message = "Unsupported feedback mode '${assessment.feedbackMode}'.",
        messageFa = "حالت نمایش بازخورد «${assessment.feedbackMode}» نامعتبر است.",
      )
    }

    if (assessment.assessmentVersion < 1) {
      issues += AssessmentValidationIssue(
        code = AssessmentValidationCode.INVALID_VERSION,
        message = "Assessment version must be >= 1 (found ${assessment.assessmentVersion}).",
        messageFa = "نسخه آزمون باید حداقل ۱ باشد (مقدار فعلی: ${assessment.assessmentVersion}).",
      )
    }

    if (assessment.isPassingThresholdApproved) {
      val threshold = assessment.passingScorePercent
      if (threshold == null || threshold !in 1..100) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_APPROVED_THRESHOLD,
          message = "Approved passing threshold must be between 1 and 100.",
          messageFa = "حد نصاب قبولی تاییدشده باید عددی بین ۱ تا ۱۰۰ باشد.",
        )
      }
    }

    validateCurriculumAssociation(
      assessment = assessment,
      parsedType = parsedType,
      curriculumContext = curriculumContext,
      issues = issues,
    )

    val sortedQuestions = questions.sortedWith(compareBy({ it.sortOrder }, { it.questionId }))
    val optionsByQuestionId = options.groupBy { it.questionId }
    val seenQuestionIds = mutableSetOf<String>()
    val validatedQuestions = mutableListOf<ValidatedQuestion>()
    val actualCounts = QuestionDifficulty.entries.associateWith { 0 }.toMutableMap()

    for (q in sortedQuestions) {
      val trimmedId = q.questionId.trim()
      if (trimmedId.isEmpty()) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_QUESTION_ID,
          message = "Question has an empty or blank identifier.",
          messageFa = "یک سوال دارای شناسه خالی یا نامعتبر است.",
          questionId = q.questionId,
        )
        continue
      }

      if (!seenQuestionIds.add(trimmedId)) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.DUPLICATE_QUESTION_ID,
          message = "Duplicate question identifier '$trimmedId'.",
          messageFa = "شناسه سوال «$trimmedId» تکراری است.",
          questionId = trimmedId,
        )
        continue
      }

      if (q.assessmentId != assessment.assessmentId) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INCOMPATIBLE_QUESTION_ASSESSMENT,
          message = "Question '$trimmedId' belongs to '${q.assessmentId}' instead of '${assessment.assessmentId}'.",
          messageFa = "سوال «$trimmedId» متعلق به آزمون دیگری است و با این آزمون همخوانی ندارد.",
          questionId = trimmedId,
        )
      }

      if (q.prompt.trim().isEmpty() && q.promptFa.trim().isEmpty()) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.EMPTY_QUESTION_PROMPT,
          message = "Question '$trimmedId' has empty question text.",
          messageFa = "متن سوال «$trimmedId» خالی است.",
          questionId = trimmedId,
        )
      }

      if (!q.questionType.trim().equals(SUPPORTED_QUESTION_TYPE, ignoreCase = true)) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.UNSUPPORTED_QUESTION_TYPE,
          message = "Question '$trimmedId' has unsupported type '${q.questionType}'.",
          messageFa = "نوع سوال «$trimmedId» پشتیبانی نمی‌شود (${q.questionType}).",
          questionId = trimmedId,
        )
      }

      val difficulty = QuestionDifficulty.fromStorageKey(q.difficulty)
      if (difficulty == null) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_QUESTION_DIFFICULTY,
          message = "Question '$trimmedId' has invalid difficulty metadata '${q.difficulty}'.",
          messageFa = "سطح دشواری سوال «$trimmedId» نامعتبر است (${q.difficulty}).",
          questionId = trimmedId,
        )
      } else {
        actualCounts[difficulty] = (actualCounts[difficulty] ?: 0) + 1
      }

      val qOptions = optionsByQuestionId[q.questionId].orEmpty()
        .sortedWith(compareBy({ it.sortOrder }, { it.optionId }))

      if (qOptions.size != REQUIRED_OPTIONS_PER_QUESTION) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_OPTION_COUNT,
          message = "Question '$trimmedId' must have exactly 4 options (found ${qOptions.size}).",
          messageFa = "سوال «$trimmedId» باید دقیقاً ۴ گزینه داشته باشد (تعداد فعلی: ${qOptions.size}).",
          questionId = trimmedId,
        )
      }

      val seenOptionIds = mutableSetOf<String>()
      var optionStructureValid = true
      for (opt in qOptions) {
        val optId = opt.optionId.trim()
        if (optId.isEmpty()) {
          optionStructureValid = false
          issues += AssessmentValidationIssue(
            code = AssessmentValidationCode.INVALID_OPTION_ID,
            message = "Question '$trimmedId' contains an option with an empty identifier.",
            messageFa = "در سوال «$trimmedId» گزینه‌ای با شناسه خالی وجود دارد.",
            questionId = trimmedId,
          )
        } else if (!seenOptionIds.add(optId)) {
          optionStructureValid = false
          issues += AssessmentValidationIssue(
            code = AssessmentValidationCode.DUPLICATE_OPTION_ID,
            message = "Question '$trimmedId' contains duplicate option identifier '$optId'.",
            messageFa = "شناسه گزینه «$optId» در سوال «$trimmedId» تکراری است.",
            questionId = trimmedId,
          )
        }
        if (opt.label.trim().isEmpty() && opt.labelFa.trim().isEmpty()) {
          optionStructureValid = false
          issues += AssessmentValidationIssue(
            code = AssessmentValidationCode.EMPTY_OPTION_LABEL,
            message = "Question '$trimmedId' contains an option with empty text.",
            messageFa = "متن یکی از گزینه‌های سوال «$trimmedId» خالی است.",
            questionId = trimmedId,
          )
        }
      }

      val correctOptions = qOptions.filter { it.isCorrect }
      if (correctOptions.size != 1) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_CORRECT_OPTION_COUNT,
          message = "Question '$trimmedId' must have exactly 1 correct option (found ${correctOptions.size}).",
          messageFa = "سوال «$trimmedId» باید دقیقاً ۱ گزینه صحیح داشته باشد (تعداد فعلی: ${correctOptions.size}).",
          questionId = trimmedId,
        )
      }

      if (
        difficulty != null &&
        q.assessmentId == assessment.assessmentId &&
        (q.prompt.isNotBlank() || q.promptFa.isNotBlank()) &&
        q.questionType.trim().equals(SUPPORTED_QUESTION_TYPE, ignoreCase = true) &&
        qOptions.size == REQUIRED_OPTIONS_PER_QUESTION &&
        optionStructureValid &&
        correctOptions.size == 1
      ) {
        validatedQuestions += ValidatedQuestion(
          entity = q,
          difficulty = difficulty,
          options = qOptions,
          correctOptionId = correctOptions.first().optionId,
        )
      }
    }

    if (parsedType != null) {
      if (sortedQuestions.size != parsedType.requiredQuestionCount) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_QUESTION_COUNT,
          message = "${parsedType.storageKey} requires exactly ${parsedType.requiredQuestionCount} questions (found ${sortedQuestions.size}).",
          messageFa = "این نوع آزمون باید دقیقاً ${parsedType.requiredQuestionCount} سوال داشته باشد (تعداد فعلی: ${sortedQuestions.size}).",
        )
      }

      val expected = parsedType.requiredDifficultyCounts
      val mismatchDetails = QuestionDifficulty.entries.mapNotNull { diff ->
        val expectedCount = expected[diff] ?: 0
        val actualCount = actualCounts[diff] ?: 0
        if (expectedCount != actualCount) "${diff.storageKey}: $actualCount/$expectedCount" else null
      }
      if (mismatchDetails.isNotEmpty()) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_DIFFICULTY_DISTRIBUTION,
          message = "Difficulty distribution mismatch (${mismatchDetails.joinToString(", ")}).",
          messageFa = "توزیع سطح دشواری سوالات با استاندارد مطابقت ندارد (${mismatchDetails.joinToString("، ")}).",
        )
      }

      val challengingCount = actualCounts[QuestionDifficulty.CHALLENGING] ?: 0
      if (sortedQuestions.isNotEmpty() && (challengingCount * 100) < (sortedQuestions.size * parsedType.minimumChallengingPercent)) {
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INSUFFICIENT_CHALLENGING_RATIO,
          message = "At least ${parsedType.minimumChallengingPercent}% challenging questions are required.",
          messageFa = "حداقل ${parsedType.minimumChallengingPercent}٪ از سوالات باید چالشی و سناریومحور باشند.",
        )
      }
    }

    // Validate Easy -> Medium -> Difficult -> Challenging ordering.
    var maxSeenRank = -1
    var orderViolated = false
    for (q in sortedQuestions) {
      val diff = QuestionDifficulty.fromStorageKey(q.difficulty) ?: continue
      if (diff.rank < maxSeenRank) {
        orderViolated = true
        issues += AssessmentValidationIssue(
          code = AssessmentValidationCode.INVALID_DIFFICULTY_ORDER,
          message = "Question '${q.questionId}' (${diff.storageKey}) appears out of easy-to-challenging progression order.",
          messageFa = "سوال «${q.questionId}» ترتیب استاندارد آسان به چالشی را نقض کرده است.",
          questionId = q.questionId,
        )
        break
      }
      maxSeenRank = diff.rank
    }

    val isValid = issues.isEmpty() &&
      parsedType != null &&
      parsedMode != null &&
      !orderViolated &&
      validatedQuestions.size == sortedQuestions.size

    return AssessmentValidationResult(
      isValid = isValid,
      assessmentType = parsedType,
      feedbackMode = parsedMode,
      validatedQuestions = validatedQuestions,
      actualDifficultyCounts = actualCounts.toMap(),
      issues = issues,
    )
  }

  private fun validateCurriculumAssociation(
    assessment: AssessmentEntity,
    parsedType: AssessmentType?,
    curriculumContext: AssessmentCurriculumLinkContext?,
    issues: MutableList<AssessmentValidationIssue>,
  ) {
    when (parsedType) {
      AssessmentType.LESSON_ASSESSMENT -> {
        val lessonId = assessment.lessonId?.trim().orEmpty()
        if (lessonId.isEmpty()) {
          issues += AssessmentValidationIssue(
            code = AssessmentValidationCode.MISSING_LESSON_ASSOCIATION,
            message = "Lesson assessment requires a valid lesson_id association.",
            messageFa = "آزمون درس باید به یک درس مشخص متصل باشد.",
          )
          return
        }
        if (curriculumContext != null) {
          val actualChapterId = curriculumContext.activeLessonChapterById[lessonId]
          if (actualChapterId == null) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Lesson '$lessonId' does not exist or is inactive.",
              messageFa = "درس متصل به این آزمون یافت نشد یا غیرفعال است.",
            )
            return
          }
          val declaredChapter = assessment.chapterId?.trim()?.takeIf { it.isNotEmpty() }
          if (declaredChapter != null && declaredChapter != actualChapterId) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Assessment chapter_id '$declaredChapter' does not match lesson's chapter '$actualChapterId'.",
              messageFa = "فصل ثبت‌شده برای آزمون با فصل واقعی درس همخوانی ندارد.",
            )
          }
          val actualModuleId = curriculumContext.activeChapterModuleById[actualChapterId]
          val actualLevelId = actualModuleId?.let { curriculumContext.activeModuleLevelById[it] }
          val actualCourseId = actualLevelId?.let { curriculumContext.activeLevelCourseById[it] }
          val declaredLevel = assessment.levelId?.trim()?.takeIf { it.isNotEmpty() }
          if (declaredLevel != null && actualLevelId != null && declaredLevel != actualLevelId) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Assessment level_id '$declaredLevel' does not match lesson's level '$actualLevelId'.",
              messageFa = "سطح ثبت‌شده برای آزمون با سطح واقعی درس همخوانی ندارد.",
            )
          }
          val declaredCourse = assessment.courseId?.trim()?.takeIf { it.isNotEmpty() }
          if (declaredCourse != null && actualCourseId != null && declaredCourse != actualCourseId) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Assessment course_id '$declaredCourse' does not match lesson's course '$actualCourseId'.",
              messageFa = "دوره ثبت‌شده برای آزمون با دوره واقعی درس همخوانی ندارد.",
            )
          }
        }
      }

      AssessmentType.CHAPTER_EXAM -> {
        val chapterId = assessment.chapterId?.trim().orEmpty()
        if (chapterId.isEmpty()) {
          issues += AssessmentValidationIssue(
            code = AssessmentValidationCode.MISSING_CHAPTER_ASSOCIATION,
            message = "Chapter examination requires a valid chapter_id association.",
            messageFa = "آزمون فصل باید به یک فصل مشخص متصل باشد.",
          )
          return
        }
        val declaredLesson = assessment.lessonId?.trim().orEmpty()
        if (declaredLesson.isNotEmpty()) {
          issues += AssessmentValidationIssue(
            code = AssessmentValidationCode.CONFLICTING_LESSON_ASSOCIATION,
            message = "Chapter examination must not be scoped to an individual lesson_id ('$declaredLesson').",
            messageFa = "آزمون فصل نباید به یک درس منفرد محدود شده باشد.",
          )
        }
        if (curriculumContext != null) {
          val actualModuleId = curriculumContext.activeChapterModuleById[chapterId]
          if (actualModuleId == null) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Chapter '$chapterId' does not exist or is inactive.",
              messageFa = "فصل متصل به این آزمون یافت نشد یا غیرفعال است.",
            )
            return
          }
          val actualLevelId = curriculumContext.activeModuleLevelById[actualModuleId]
          val actualCourseId = actualLevelId?.let { curriculumContext.activeLevelCourseById[it] }
          val declaredLevel = assessment.levelId?.trim()?.takeIf { it.isNotEmpty() }
          if (declaredLevel != null && actualLevelId != null && declaredLevel != actualLevelId) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Assessment level_id '$declaredLevel' does not match chapter's level '$actualLevelId'.",
              messageFa = "سطح ثبت‌شده برای آزمون با سطح واقعی فصل همخوانی ندارد.",
            )
          }
          val declaredCourse = assessment.courseId?.trim()?.takeIf { it.isNotEmpty() }
          if (declaredCourse != null && actualCourseId != null && declaredCourse != actualCourseId) {
            issues += AssessmentValidationIssue(
              code = AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY,
              message = "Assessment course_id '$declaredCourse' does not match chapter's course '$actualCourseId'.",
              messageFa = "دوره ثبت‌شده برای آزمون با دوره واقعی فصل همخوانی ندارد.",
            )
          }
        }
      }

      null -> Unit
    }
  }
}

data class PlannedAssessmentOrder(
  val orderedQuestionIds: List<String>,
  val optionOrderByQuestionId: Map<String, List<String>>,
)

object AssessmentSessionPlanner {
  fun planOrder(
    assessment: AssessmentEntity,
    validatedQuestions: List<ValidatedQuestion>,
    attemptNumber: Int,
    random: Random = Random.Default,
  ): PlannedAssessmentOrder {
    val isRetake = attemptNumber > 1

    val orderedQuestions = if (isRetake && assessment.allowQuestionRandomization) {
      // Shuffle strictly within each difficulty tier so Easy -> Challenging order is always preserved.
      QuestionDifficulty.entries.flatMap { difficulty ->
        val tier = validatedQuestions.filter { it.difficulty == difficulty }
        if (tier.size > 1) tier.shuffled(random) else tier
      }
    } else {
      validatedQuestions
    }

    val orderedIds = orderedQuestions.map { it.entity.questionId }
    val optionOrders = orderedQuestions.associate { validated ->
      val canonicalIds = validated.options.map { it.optionId }
      val finalIds = if (isRetake) {
        val shuffled = canonicalIds.shuffled(random)
        if (shuffled == canonicalIds && canonicalIds.size > 1) {
          canonicalIds.drop(1) + canonicalIds.first()
        } else {
          shuffled
        }
      } else {
        canonicalIds
      }
      validated.entity.questionId to finalIds
    }

    return PlannedAssessmentOrder(
      orderedQuestionIds = orderedIds,
      optionOrderByQuestionId = optionOrders,
    )
  }
}

object AssessmentScorer {
  fun score(
    assessment: AssessmentEntity,
    validatedQuestions: List<ValidatedQuestion>,
    selectedAnswers: Map<String, String>,
    startedAtMillis: Long,
    completedAtMillis: Long,
  ): AssessmentScoreBreakdown {
    val totalQuestions = validatedQuestions.size
    var correctCount = 0
    var incorrectCount = 0
    var unansweredCount = 0

    val tierTotals = QuestionDifficulty.entries.associateWith { 0 }.toMutableMap()
    val tierCorrect = QuestionDifficulty.entries.associateWith { 0 }.toMutableMap()
    val tierIncorrect = QuestionDifficulty.entries.associateWith { 0 }.toMutableMap()
    val tierUnanswered = QuestionDifficulty.entries.associateWith { 0 }.toMutableMap()

    for (q in validatedQuestions) {
      val qId = q.entity.questionId
      val diff = q.difficulty
      tierTotals[diff] = (tierTotals[diff] ?: 0) + 1

      val validOptionIds = q.options.map { it.optionId }.toSet()
      val selectedOptionId = selectedAnswers[qId]?.takeIf { it in validOptionIds }

      when {
        selectedOptionId == null -> {
          unansweredCount += 1
          tierUnanswered[diff] = (tierUnanswered[diff] ?: 0) + 1
        }
        selectedOptionId == q.correctOptionId -> {
          correctCount += 1
          tierCorrect[diff] = (tierCorrect[diff] ?: 0) + 1
        }
        else -> {
          incorrectCount += 1
          tierIncorrect[diff] = (tierIncorrect[diff] ?: 0) + 1
        }
      }
    }

    val scorePercent = if (totalQuestions > 0) {
      ((correctCount * 100f) / totalQuestions.toFloat()).roundToInt().coerceIn(0, 100)
    } else {
      0
    }

    val approvedThreshold = assessment.passingScorePercent?.takeIf {
      assessment.isPassingThresholdApproved && it in 1..100
    }
    val passed = approvedThreshold?.let { scorePercent >= it }

    val breakdown = QuestionDifficulty.entries.associateWith { diff ->
      DifficultyScoreStats(
        total = tierTotals[diff] ?: 0,
        correct = tierCorrect[diff] ?: 0,
        incorrect = tierIncorrect[diff] ?: 0,
        unanswered = tierUnanswered[diff] ?: 0,
      )
    }

    val durationSeconds = ((completedAtMillis - startedAtMillis).coerceAtLeast(0L)) / 1000L

    return AssessmentScoreBreakdown(
      totalQuestions = totalQuestions,
      correctCount = correctCount,
      incorrectCount = incorrectCount,
      unansweredCount = unansweredCount,
      scorePercent = scorePercent,
      difficultyBreakdown = breakdown,
      passed = passed,
      durationSeconds = durationSeconds,
    )
  }
}

object AssessmentJsonCodec {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun encodeQuestionOrder(questionIds: List<String>): String =
    json.encodeToString(questionIds)

  fun decodeQuestionOrder(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
  }

  fun encodeOptionOrderMap(map: Map<String, List<String>>): String =
    json.encodeToString(map)

  fun decodeOptionOrderMap(raw: String?): Map<String, List<String>> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching { json.decodeFromString<Map<String, List<String>>>(raw) }.getOrDefault(emptyMap())
  }

  fun encodeSelectedAnswers(map: Map<String, String>): String =
    json.encodeToString(map)

  fun decodeSelectedAnswers(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
  }

  fun encodeRevealedFeedback(questionIds: Set<String>): String =
    json.encodeToString(questionIds.toList())

  fun decodeRevealedFeedback(raw: String?): Set<String> {
    if (raw.isNullOrBlank()) return emptySet()
    return runCatching { json.decodeFromString<List<String>>(raw).toSet() }.getOrDefault(emptySet())
  }

  fun encodeDifficultyBreakdown(map: Map<QuestionDifficulty, DifficultyScoreStats>): String {
    val stringMap = map.entries.associate { (k, v) -> k.storageKey to v }
    return json.encodeToString(stringMap)
  }

  fun decodeDifficultyBreakdown(raw: String?): Map<QuestionDifficulty, DifficultyScoreStats> {
    if (raw.isNullOrBlank() || raw.trim() == "{}") return emptyMap()
    return runCatching {
      val parsed = json.decodeFromString<Map<String, DifficultyScoreStats>>(raw)
      parsed.mapNotNull { (key, stats) ->
        QuestionDifficulty.fromStorageKey(key)?.let { it to stats }
      }.toMap()
    }.getOrDefault(emptyMap())
  }

  fun encodeQuestionSnapshots(snapshots: List<AttemptQuestionSnapshot>): String {
    if (snapshots.isEmpty()) return ""
    return json.encodeToString(snapshots)
  }

  fun decodeQuestionSnapshots(raw: String?): List<AttemptQuestionSnapshot> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching { json.decodeFromString<List<AttemptQuestionSnapshot>>(raw) }
      .getOrDefault(emptyList())
  }

  fun buildQuestionSnapshotsFromValidated(
    questions: List<ValidatedQuestion>,
  ): List<AttemptQuestionSnapshot> {
    return questions.map { vq ->
      AttemptQuestionSnapshot(
        questionId = vq.entity.questionId,
        prompt = vq.entity.prompt,
        promptFa = vq.entity.promptFa,
        scenarioText = vq.entity.scenarioText,
        scenarioTextFa = vq.entity.scenarioTextFa,
        questionType = vq.entity.questionType,
        difficulty = vq.entity.difficulty,
        explanation = vq.entity.explanation,
        explanationFa = vq.entity.explanationFa,
        points = vq.entity.points,
        sortOrder = vq.entity.sortOrder,
        options = vq.options.map { opt ->
          AttemptOptionSnapshot(
            optionId = opt.optionId,
            label = opt.label,
            labelFa = opt.labelFa,
            isCorrect = opt.isCorrect,
            sortOrder = opt.sortOrder,
          )
        },
      )
    }
  }

  fun buildQuestionSnapshotsFromEntities(
    assessmentId: String,
    questions: List<QuestionEntity>,
    options: List<AnswerOptionEntity>,
    questionOrder: List<String>,
  ): List<AttemptQuestionSnapshot> {
    val activeOrMatching = questions
      .filter { it.assessmentId == assessmentId }
      .sortedWith(compareBy({ it.sortOrder }, { it.questionId }))
    val ordered = if (questionOrder.isNotEmpty()) {
      val byId = activeOrMatching.associateBy { it.questionId }
      val fromOrder = questionOrder.mapNotNull { byId[it] }
      val remaining = activeOrMatching.filter { it.questionId !in questionOrder.toSet() }
      fromOrder + remaining
    } else {
      activeOrMatching
    }
    val optionsByQuestion = options.groupBy { it.questionId }
    return ordered.map { q ->
      AttemptQuestionSnapshot(
        questionId = q.questionId,
        prompt = q.prompt,
        promptFa = q.promptFa,
        scenarioText = q.scenarioText,
        scenarioTextFa = q.scenarioTextFa,
        questionType = q.questionType,
        difficulty = q.difficulty,
        explanation = q.explanation,
        explanationFa = q.explanationFa,
        points = q.points,
        sortOrder = q.sortOrder,
        options = optionsByQuestion[q.questionId]
          .orEmpty()
          .sortedWith(compareBy({ it.sortOrder }, { it.optionId }))
          .map { opt ->
            AttemptOptionSnapshot(
              optionId = opt.optionId,
              label = opt.label,
              labelFa = opt.labelFa,
              isCorrect = opt.isCorrect,
              sortOrder = opt.sortOrder,
            )
          },
      )
    }
  }
}
