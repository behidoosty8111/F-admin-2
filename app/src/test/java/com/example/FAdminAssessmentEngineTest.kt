package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.core.localization.PersianFAdminStrings
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.QuestionEntity
import com.example.data.repository.AssessmentAccessBlocker
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.AssessmentStartOutcome
import com.example.data.repository.AssessmentSubmitOutcome
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.domain.assessment.AssessmentCurriculumLinkContext
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.assessment.AssessmentScorer
import com.example.domain.assessment.AssessmentSessionPlanner
import com.example.domain.assessment.AssessmentType
import com.example.domain.assessment.AssessmentValidationCode
import com.example.domain.assessment.AssessmentValidator
import com.example.domain.assessment.QuestionDifficulty
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.navigation.FAdminRoute
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.learning.ChapterDetailsScreen
import com.example.ui.screens.learning.LessonOverviewScreen
import com.example.ui.screens.learning.LessonReaderScreen
import com.example.ui.screens.study.AssessmentIntroScreen
import com.example.ui.screens.study.AssessmentPlayerScreen
import com.example.ui.screens.study.AssessmentResultScreen
import com.example.ui.screens.study.AssessmentsScreen
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.AssessmentActionUiState
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminAssessmentEngineTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var database: FAdminDatabase
  private lateinit var learningRepo: LearningRepository
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository
  private lateinit var assessmentRepo: AssessmentRepository
  private var fakeClockMillis = 500_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    fakeClockMillis = 500_000L
    learningRepo = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = database,
    )
    contentRepo = ContentPackageRepository(database.contentManagementDao())
    curriculumRepo = OfflineCurriculumRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
    )
    assessmentRepo = AssessmentRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = database,
      randomProvider = { Random(42) },
    )
  }

  @After
  fun tearDown() {
    database.close()
  }

  private fun buildQuestionBank(
    assessmentId: String,
    type: AssessmentType,
    correctIndexPerQuestion: Int = 1,
  ): Pair<List<QuestionEntity>, List<AnswerOptionEntity>> {
    val questions = mutableListOf<QuestionEntity>()
    val options = mutableListOf<AnswerOptionEntity>()
    var sortIndex = 1

    QuestionDifficulty.entries.forEach { difficulty ->
      val count = type.requiredDifficultyCounts.getValue(difficulty)
      repeat(count) { tierIdx ->
        val qId = "${assessmentId}_q_${sortIndex.toString().padStart(2, '0')}"
        val scenarioEn = if (difficulty == QuestionDifficulty.CHALLENGING) {
          "Account scenario #$sortIndex: Engagement dropped 35% after switching posting hours on a creator page."
        } else {
          ""
        }
        val scenarioFa = if (difficulty == QuestionDifficulty.CHALLENGING) {
          "سناریوی عملی #$sortIndex: نرخ تعامل پیج پس از تغییر ساعت انتشار ۳۵ درصد کاهش یافته است."
        } else {
          ""
        }
        questions += QuestionEntity(
          questionId = qId,
          assessmentId = assessmentId,
          prompt = "Question $sortIndex (${difficulty.storageKey}): What is the optimal Instagram workflow?",
          promptFa = "سوال $sortIndex (${difficulty.storageKey}): بهترین تصمیم مدیریتی در اینستاگرام چیست؟",
          scenarioText = scenarioEn,
          scenarioTextFa = scenarioFa,
          questionType = "single_choice",
          difficulty = difficulty.storageKey,
          explanation = "Explanation for $qId based on native Insights metrics.",
          explanationFa = "توضیح آموزشی سوال $qId بر اساس آمار بومی اینستاگرام.",
          points = 1,
          sortOrder = sortIndex,
        )
        for (optIdx in 0 until 4) {
          options += AnswerOptionEntity(
            optionId = "${qId}_opt_${optIdx + 1}",
            questionId = qId,
            label = "Option ${optIdx + 1} for $qId",
            labelFa = "گزینه ${optIdx + 1} برای $qId",
            isCorrect = (optIdx == correctIndexPerQuestion),
            sortOrder = optIdx + 1,
          )
        }
        sortIndex += 1
      }
    }
    return questions to options
  }

  private suspend fun seedBaseCurriculumAndAssessments(
    db: FAdminDatabase = database,
    includeLesson1Assessment: Boolean = true,
    includeLesson2LockedAssessment: Boolean = true,
    includeChapter1Exam: Boolean = true,
    includeChapter2LockedExam: Boolean = true,
    allowQuestionRandomization: Boolean = true,
    passingScorePercent: Int? = null,
    isPassingThresholdApproved: Boolean = false,
  ) {
    db.contentManagementDao().upsertContentPackage(
      ContentPackageEntity(
        packageId = "pkg_assess",
        packageKey = "test.assessment.pkg",
        title = "Assessment Test Package",
        description = "Offline test fixture",
        schemaVersion = 1,
        installedVersionCode = 1,
        installedVersionName = "1.0.0",
        checksumSha256 = "sha256_assess",
        isActive = true,
        installedAt = 1_000L,
        updatedAt = 1_000L,
      )
    )
    db.curriculumDao().upsertCourses(
      listOf(
        CourseEntity(
          courseId = "course_1",
          packageId = "pkg_assess",
          title = "Instagram Page Administration",
          titleFa = "مدیریت حرفه‌ای پیج اینستاگرام",
          sortOrder = 1,
          isPublished = true,
        )
      )
    )
    db.curriculumDao().upsertLevels(
      listOf(
        CourseLevelEntity(
          levelId = "lvl_1",
          courseId = "course_1",
          levelNumber = 1,
          title = "Level 1: Foundations",
          titleFa = "سطح ۱: مبانی",
          sortOrder = 1,
        )
      )
    )
    db.curriculumDao().upsertModules(
      listOf(
        ModuleEntity(
          moduleId = "mod_1",
          levelId = "lvl_1",
          title = "Identity & Analytics",
          titleFa = "هویت و تحلیل آمار",
          sortOrder = 1,
        )
      )
    )
    db.curriculumDao().upsertChapters(
      listOf(
        ChapterEntity(
          chapterId = "ch_1",
          moduleId = "mod_1",
          title = "Chapter 1: Profile Operations",
          titleFa = "فصل ۱: عملیات پروفایل",
          sortOrder = 1,
        ),
        ChapterEntity(
          chapterId = "ch_2",
          moduleId = "mod_1",
          title = "Chapter 2: Insights Governance",
          titleFa = "فصل ۲: تحلیل شاخص‌ها",
          sortOrder = 2,
        ),
      )
    )
    db.curriculumDao().upsertLessons(
      listOf(
        LessonEntity(
          lessonId = "lsn_1",
          chapterId = "ch_1",
          title = "Bio & Category Optimization",
          titleFa = "بهینه‌سازی بیو و دسته‌بندی",
          summary = "Configure creator and business categories natively.",
          summaryFa = "تنظیم اصولی دسته‌بندی و بیو پیج.",
          estimatedMinutes = 12,
          sortOrder = 1,
        ),
        LessonEntity(
          lessonId = "lsn_2",
          chapterId = "ch_2",
          title = "Retention Diagnostics",
          titleFa = "تحلیل ماندگاری مخاطب",
          summary = "Inspect watch time and saves.",
          summaryFa = "بررسی نرخ ذخیره و زمان تماشا.",
          estimatedMinutes = 15,
          sortOrder = 1,
        ),
      )
    )
    db.curriculumDao().upsertLessonContents(
      listOf(
        LessonContentEntity(
          contentId = "blk_lsn1_1",
          lessonId = "lsn_1",
          blockType = "paragraph",
          bodyText = "Configure clear contact action buttons inside Professional Dashboard.",
          bodyTextFa = "دکمه‌های تماس را در داشبورد حرفه‌ای تنظیم کنید.",
          sortOrder = 1,
        ),
        LessonContentEntity(
          contentId = "blk_lsn2_1",
          lessonId = "lsn_2",
          blockType = "paragraph",
          bodyText = "Review native Insights retention curves weekly.",
          bodyTextFa = "نمودار حفظ مخاطب را هفتگی بررسی کنید.",
          sortOrder = 1,
        ),
      )
    )

    val assessments = mutableListOf<AssessmentEntity>()
    val questions = mutableListOf<QuestionEntity>()
    val options = mutableListOf<AnswerOptionEntity>()

    if (includeLesson1Assessment) {
      assessments += AssessmentEntity(
        assessmentId = "assess_lsn1",
        courseId = "course_1",
        levelId = "lvl_1",
        chapterId = "ch_1",
        lessonId = "lsn_1",
        assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
        title = "Lesson 1 Practical Assessment",
        titleFa = "ارزیابی عملی درس اول",
        description = "20 structured questions from easy to challenging.",
        descriptionFa = "۲۰ سوال استاندارد از آسان تا چالشی.",
        feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey,
        allowQuestionRandomization = allowQuestionRandomization,
        passingScorePercent = passingScorePercent,
        isPassingThresholdApproved = isPassingThresholdApproved,
        assessmentVersion = 1,
        sortOrder = 1,
        isActive = true,
      )
      val (q, o) = buildQuestionBank("assess_lsn1", AssessmentType.LESSON_ASSESSMENT)
      questions += q
      options += o
    }

    if (includeLesson2LockedAssessment) {
      assessments += AssessmentEntity(
        assessmentId = "assess_lsn2",
        courseId = "course_1",
        levelId = "lvl_1",
        chapterId = "ch_2",
        lessonId = "lsn_2",
        assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
        title = "Lesson 2 Retention Assessment",
        titleFa = "ارزیابی درس دوم",
        feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey,
        allowQuestionRandomization = allowQuestionRandomization,
        passingScorePercent = passingScorePercent,
        isPassingThresholdApproved = isPassingThresholdApproved,
        assessmentVersion = 1,
        sortOrder = 2,
        isActive = true,
      )
      val (q, o) = buildQuestionBank("assess_lsn2", AssessmentType.LESSON_ASSESSMENT)
      questions += q
      options += o
    }

    if (includeChapter1Exam) {
      assessments += AssessmentEntity(
        assessmentId = "exam_ch1",
        courseId = "course_1",
        levelId = "lvl_1",
        chapterId = "ch_1",
        lessonId = null,
        assessmentType = AssessmentType.CHAPTER_EXAM.storageKey,
        title = "Chapter 1 Comprehensive Exam",
        titleFa = "آزمون جامع فصل اول",
        description = "30 formal examination questions.",
        descriptionFa = "۳۰ سوال آزمون رسمی فصل.",
        feedbackMode = AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION.storageKey,
        allowQuestionRandomization = allowQuestionRandomization,
        passingScorePercent = passingScorePercent,
        isPassingThresholdApproved = isPassingThresholdApproved,
        assessmentVersion = 1,
        sortOrder = 3,
        isActive = true,
      )
      val (q, o) = buildQuestionBank("exam_ch1", AssessmentType.CHAPTER_EXAM)
      questions += q
      options += o
    }

    if (includeChapter2LockedExam) {
      assessments += AssessmentEntity(
        assessmentId = "exam_ch2",
        courseId = "course_1",
        levelId = "lvl_1",
        chapterId = "ch_2",
        lessonId = null,
        assessmentType = AssessmentType.CHAPTER_EXAM.storageKey,
        title = "Chapter 2 Comprehensive Exam",
        titleFa = "آزمون جامع فصل دوم",
        feedbackMode = AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION.storageKey,
        allowQuestionRandomization = allowQuestionRandomization,
        passingScorePercent = passingScorePercent,
        isPassingThresholdApproved = isPassingThresholdApproved,
        assessmentVersion = 1,
        sortOrder = 4,
        isActive = true,
      )
      val (q, o) = buildQuestionBank("exam_ch2", AssessmentType.CHAPTER_EXAM)
      questions += q
      options += o
    }

    db.curriculumDao().upsertAssessments(assessments)
    db.curriculumDao().upsertQuestions(questions)
    db.curriculumDao().upsertAnswerOptions(options)
  }

  private fun defaultContext(): AssessmentCurriculumLinkContext =
    AssessmentCurriculumLinkContext(
      activeLessonChapterById = mapOf("lsn_1" to "ch_1"),
      activeChapterModuleById = mapOf("ch_1" to "mod_1"),
      activeModuleLevelById = mapOf("mod_1" to "lvl_1"),
      activeLevelCourseById = mapOf("lvl_1" to "course_1"),
    )

  @Test
  fun `01_valid lesson assessment 20q and chapter exam 30q conform to exact difficulty distributions`() {
    val lessonAssessment = AssessmentEntity(
      assessmentId = "a_lesson",
      courseId = "course_1",
      levelId = "lvl_1",
      chapterId = "ch_1",
      lessonId = "lsn_1",
      assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
      title = "Lesson Check",
      feedbackMode = AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey,
    )
    val (lessonQ, lessonO) = buildQuestionBank("a_lesson", AssessmentType.LESSON_ASSESSMENT)
    val lessonRes = AssessmentValidator.validate(lessonAssessment, lessonQ, lessonO, defaultContext())
    assertTrue(lessonRes.isValid)
    assertTrue(lessonRes.issues.isEmpty())
    assertEquals(20, lessonRes.validatedQuestions.size)
    assertEquals(4, lessonRes.actualDifficultyCounts[QuestionDifficulty.EASY])
    assertEquals(6, lessonRes.actualDifficultyCounts[QuestionDifficulty.MEDIUM])
    assertEquals(4, lessonRes.actualDifficultyCounts[QuestionDifficulty.DIFFICULT])
    assertEquals(6, lessonRes.actualDifficultyCounts[QuestionDifficulty.CHALLENGING])

    val chapterExam = AssessmentEntity(
      assessmentId = "a_chapter",
      courseId = "course_1",
      levelId = "lvl_1",
      chapterId = "ch_1",
      lessonId = null,
      assessmentType = AssessmentType.CHAPTER_EXAM.storageKey,
      title = "Chapter Exam",
      feedbackMode = AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION.storageKey,
    )
    val (chapterQ, chapterO) = buildQuestionBank("a_chapter", AssessmentType.CHAPTER_EXAM)
    val chapterRes = AssessmentValidator.validate(chapterExam, chapterQ, chapterO, defaultContext())
    assertTrue(chapterRes.isValid)
    assertTrue(chapterRes.issues.isEmpty())
    assertEquals(30, chapterRes.validatedQuestions.size)
    assertEquals(6, chapterRes.actualDifficultyCounts[QuestionDifficulty.EASY])
    assertEquals(9, chapterRes.actualDifficultyCounts[QuestionDifficulty.MEDIUM])
    assertEquals(6, chapterRes.actualDifficultyCounts[QuestionDifficulty.DIFFICULT])
    assertEquals(9, chapterRes.actualDifficultyCounts[QuestionDifficulty.CHALLENGING])
  }

  @Test
  fun `02_validator rejects malformed option counts correctness empty prompts duplicate ids wrong order and incompatible links`() {
    val baseAssessment = AssessmentEntity(
      assessmentId = "a_val",
      courseId = "course_1",
      levelId = "lvl_1",
      chapterId = "ch_1",
      lessonId = "lsn_1",
      assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
      title = "Validation Test",
    )
    val (validQ, validO) = buildQuestionBank("a_val", AssessmentType.LESSON_ASSESSMENT)
    val ctx = defaultContext()

    // A. Option count != 4 (3 options) & 5 options
    val threeOpts = validO.filterNot { it.optionId == "${validQ.first().questionId}_opt_4" }
    val resThreeOpts = AssessmentValidator.validate(baseAssessment, validQ, threeOpts, ctx)
    assertFalse(resThreeOpts.isValid)
    assertTrue(resThreeOpts.issues.any { it.code == AssessmentValidationCode.INVALID_OPTION_COUNT })

    val fiveOpts = validO + AnswerOptionEntity(
      optionId = "${validQ.first().questionId}_opt_5",
      questionId = validQ.first().questionId,
      label = "Extra fifth option",
      isCorrect = false,
      sortOrder = 5,
    )
    val resFiveOpts = AssessmentValidator.validate(baseAssessment, validQ, fiveOpts, ctx)
    assertFalse(resFiveOpts.isValid)
    assertTrue(resFiveOpts.issues.any { it.code == AssessmentValidationCode.INVALID_OPTION_COUNT })

    // B. Zero correct options
    val zeroCorrect = validO.map {
      if (it.questionId == validQ.first().questionId) it.copy(isCorrect = false) else it
    }
    val resZeroCorrect = AssessmentValidator.validate(baseAssessment, validQ, zeroCorrect, ctx)
    assertFalse(resZeroCorrect.isValid)
    assertTrue(resZeroCorrect.issues.any { it.code == AssessmentValidationCode.INVALID_CORRECT_OPTION_COUNT })

    // C. Multiple correct options
    val twoCorrect = validO.map {
      if (it.optionId == "${validQ.first().questionId}_opt_1") it.copy(isCorrect = true) else it
    }
    val resTwoCorrect = AssessmentValidator.validate(baseAssessment, validQ, twoCorrect, ctx)
    assertFalse(resTwoCorrect.isValid)
    assertTrue(resTwoCorrect.issues.any { it.code == AssessmentValidationCode.INVALID_CORRECT_OPTION_COUNT })

    // D. Empty prompt text
    val emptyPrompt = validQ.mapIndexed { idx, q ->
      if (idx == 0) q.copy(prompt = "   ", promptFa = "") else q
    }
    val resEmptyPrompt = AssessmentValidator.validate(baseAssessment, emptyPrompt, validO, ctx)
    assertFalse(resEmptyPrompt.isValid)
    assertTrue(resEmptyPrompt.issues.any { it.code == AssessmentValidationCode.EMPTY_QUESTION_PROMPT })

    // E. Duplicate & blank question IDs
    val dupIdQ = validQ.toMutableList().apply {
      this[1] = this[1].copy(questionId = this[0].questionId)
    }
    val resDupId = AssessmentValidator.validate(baseAssessment, dupIdQ, validO, ctx)
    assertFalse(resDupId.isValid)
    assertTrue(resDupId.issues.any { it.code == AssessmentValidationCode.DUPLICATE_QUESTION_ID })

    val blankIdQ = validQ.mapIndexed { idx, q -> if (idx == 0) q.copy(questionId = " ") else q }
    val resBlankId = AssessmentValidator.validate(baseAssessment, blankIdQ, validO, ctx)
    assertFalse(resBlankId.isValid)
    assertTrue(resBlankId.issues.any { it.code == AssessmentValidationCode.INVALID_QUESTION_ID })

    // F. Invalid difficulty metadata
    val invalidDiffQ = validQ.mapIndexed { idx, q ->
      if (idx == 0) q.copy(difficulty = "grandmaster") else q
    }
    val resInvalidDiff = AssessmentValidator.validate(baseAssessment, invalidDiffQ, validO, ctx)
    assertFalse(resInvalidDiff.isValid)
    assertTrue(resInvalidDiff.issues.any { it.code == AssessmentValidationCode.INVALID_QUESTION_DIFFICULTY })

    // G. Wrong question count (19 instead of 20)
    val resShortCount = AssessmentValidator.validate(baseAssessment, validQ.dropLast(1), validO, ctx)
    assertFalse(resShortCount.isValid)
    assertTrue(resShortCount.issues.any { it.code == AssessmentValidationCode.INVALID_QUESTION_COUNT })

    // H. Wrong difficulty distribution (5 Easy / 5 Medium / 4 Difficult / 6 Challenging = 20)
    val wrongDistQ = validQ.mapIndexed { idx, q ->
      if (idx == 4) q.copy(difficulty = QuestionDifficulty.EASY.storageKey) else q
    }
    val resWrongDist = AssessmentValidator.validate(baseAssessment, wrongDistQ, validO, ctx)
    assertFalse(resWrongDist.isValid)
    assertTrue(resWrongDist.issues.any { it.code == AssessmentValidationCode.INVALID_DIFFICULTY_DISTRIBUTION })

    // I. Non-monotonic easy-to-challenging progression (Challenging placed before Medium)
    val outOfOrderQ = validQ.toMutableList().apply {
      val mediumQ = this[4]
      val challengingQ = this[19]
      this[4] = challengingQ.copy(sortOrder = mediumQ.sortOrder)
      this[19] = mediumQ.copy(sortOrder = challengingQ.sortOrder)
    }
    val resOutOfOrder = AssessmentValidator.validate(baseAssessment, outOfOrderQ, validO, ctx)
    assertFalse(resOutOfOrder.isValid)
    assertTrue(resOutOfOrder.issues.any { it.code == AssessmentValidationCode.INVALID_DIFFICULTY_ORDER })

    // J. Incompatible lesson/chapter associations
    val chapterExamWithLesson = baseAssessment.copy(
      assessmentType = AssessmentType.CHAPTER_EXAM.storageKey,
      lessonId = "lsn_1",
    )
    val resConflict = AssessmentValidator.validate(chapterExamWithLesson, emptyList(), emptyList(), ctx)
    assertFalse(resConflict.isValid)
    assertTrue(resConflict.issues.any { it.code == AssessmentValidationCode.CONFLICTING_LESSON_ASSOCIATION })

    val lessonWrongChapter = baseAssessment.copy(chapterId = "ch_other")
    val resMismatch = AssessmentValidator.validate(lessonWrongChapter, validQ, validO, ctx)
    assertFalse(resMismatch.isValid)
    assertTrue(resMismatch.issues.any { it.code == AssessmentValidationCode.INCOMPATIBLE_CURRICULUM_HIERARCHY })
  }

  @Test
  fun `03_scorer computes exact score breakdown and strictly omits pass fail unless threshold approved`() {
    val unapproved = AssessmentEntity(
      assessmentId = "a_score",
      courseId = "course_1",
      chapterId = "ch_1",
      lessonId = "lsn_1",
      assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
      title = "Score Test",
      passingScorePercent = 70,
      isPassingThresholdApproved = false, // Must remain null when unapproved!
    )
    val (q, o) = buildQuestionBank("a_score", AssessmentType.LESSON_ASSESSMENT)
    val validated = AssessmentValidator.validate(unapproved, q, o, defaultContext()).validatedQuestions

    // Answer 15 correct, 3 incorrect, 2 unanswered -> 75%
    val selected = mutableMapOf<String, String>()
    validated.forEachIndexed { idx, vq ->
      when {
        idx < 15 -> selected[vq.entity.questionId] = vq.correctOptionId
        idx < 18 -> selected[vq.entity.questionId] = vq.options.first { it.optionId != vq.correctOptionId }.optionId
        else -> Unit
      }
    }

    val unapprovedBreakdown = AssessmentScorer.score(
      assessment = unapproved,
      validatedQuestions = validated,
      selectedAnswers = selected,
      startedAtMillis = 10_000L,
      completedAtMillis = 135_000L,
    )
    assertEquals(20, unapprovedBreakdown.totalQuestions)
    assertEquals(15, unapprovedBreakdown.correctCount)
    assertEquals(3, unapprovedBreakdown.incorrectCount)
    assertEquals(2, unapprovedBreakdown.unansweredCount)
    assertEquals(75, unapprovedBreakdown.scorePercent)
    assertEquals(125L, unapprovedBreakdown.durationSeconds)
    assertNull(unapprovedBreakdown.passed)
    assertEquals(4, unapprovedBreakdown.difficultyBreakdown[QuestionDifficulty.EASY]?.correct)
    assertEquals(2, unapprovedBreakdown.difficultyBreakdown[QuestionDifficulty.CHALLENGING]?.unanswered)

    // With explicit approved threshold 75 -> passed == true; with 80 -> passed == false
    val passApproved = unapproved.copy(passingScorePercent = 75, isPassingThresholdApproved = true)
    assertEquals(true, AssessmentScorer.score(passApproved, validated, selected, 0L, 1_000L).passed)

    val failApproved = unapproved.copy(passingScorePercent = 80, isPassingThresholdApproved = true)
    assertEquals(false, AssessmentScorer.score(failApproved, validated, selected, 0L, 1_000L).passed)
  }

  @Test
  fun `04_retake planner randomizes option order and within tier questions while preserving easy to challenging order and scoring`() {
    val assessment = AssessmentEntity(
      assessmentId = "a_rand",
      courseId = "course_1",
      chapterId = "ch_1",
      lessonId = "lsn_1",
      assessmentType = AssessmentType.LESSON_ASSESSMENT.storageKey,
      title = "Randomization Test",
      allowQuestionRandomization = true,
    )
    val (q, o) = buildQuestionBank("a_rand", AssessmentType.LESSON_ASSESSMENT)
    val validated = AssessmentValidator.validate(assessment, q, o, defaultContext()).validatedQuestions

    val firstAttempt = AssessmentSessionPlanner.planOrder(assessment, validated, attemptNumber = 1, Random(7))
    assertEquals(validated.map { it.entity.questionId }, firstAttempt.orderedQuestionIds)
    validated.forEach { vq ->
      assertEquals(vq.options.map { it.optionId }, firstAttempt.optionOrderByQuestionId[vq.entity.questionId])
    }

    val retakeAttempt = AssessmentSessionPlanner.planOrder(assessment, validated, attemptNumber = 2, Random(7))
    assertEquals(validated.size, retakeAttempt.orderedQuestionIds.size)
    assertEquals(validated.map { it.entity.questionId }.toSet(), retakeAttempt.orderedQuestionIds.toSet())

    // Option order changes on retake while keeping correct optionId intact
    var anyOptionReordered = false
    validated.forEach { vq ->
      val canonical = vq.options.map { it.optionId }
      val reordered = retakeAttempt.optionOrderByQuestionId.getValue(vq.entity.questionId)
      assertEquals(canonical.toSet(), reordered.toSet())
      assertTrue(vq.correctOptionId in reordered)
      if (reordered != canonical) anyOptionReordered = true
    }
    assertTrue(anyOptionReordered)

    // Within-tier randomization preserves Easy -> Medium -> Difficult -> Challenging monotonicity
    val byId = validated.associateBy { it.entity.questionId }
    val ranks = retakeAttempt.orderedQuestionIds.map { byId.getValue(it).difficulty.rank }
    assertEquals(ranks.sorted(), ranks)

    // Scoring selects by optionId so correctness is unaffected by option display order
    val selectedCorrectById = retakeAttempt.orderedQuestionIds.associateWith { qId ->
      byId.getValue(qId).correctOptionId
    }
    val score = AssessmentScorer.score(assessment, validated, selectedCorrectById, 0L, 2_000L)
    assertEquals(100, score.scorePercent)
    assertEquals(20, score.correctCount)
  }

  @Test
  fun `05_active session persists across db reopen without polluting attempts and retakes retain all attempts with idempotency`() = runBlocking {
    val dbFile = tempFolder.newFile("assessment_session_persist.db")
    var diskDb = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.absolutePath)
      .allowMainThreadQueries()
      .build()

    seedBaseCurriculumAndAssessments(diskDb)
    var repo = AssessmentRepository(
      curriculumDao = diskDb.curriculumDao(),
      learnerProgressDao = diskDb.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = diskDb,
      randomProvider = { Random(99) },
    )

    val start1 = repo.startOrResumeAssessment("assess_lsn1")
    assertTrue(start1 is AssessmentStartOutcome.Ready && !start1.resumed)
    assertTrue(repo.selectAnswer("assess_lsn1", "assess_lsn1_q_01", "assess_lsn1_q_01_opt_2"))
    assertTrue(repo.revealPracticeFeedback("assess_lsn1", "assess_lsn1_q_01"))
    assertTrue(repo.setCurrentQuestionIndex("assess_lsn1", 4))

    // Incomplete attempt must NEVER appear in completed attempts table
    assertEquals(0, diskDb.learnerProgressDao().observeAttemptsForAssessment("assess_lsn1").first().size)
    val savedKey = diskDb.learnerProgressDao().getActiveAssessmentSessionOnce("assess_lsn1")!!.pendingSubmissionKey
    diskDb.close()

    // Reopen DB from disk and verify exact session resume state
    diskDb = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.absolutePath)
      .allowMainThreadQueries()
      .build()
    repo = AssessmentRepository(
      curriculumDao = diskDb.curriculumDao(),
      learnerProgressDao = diskDb.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = diskDb,
      randomProvider = { Random(99) },
    )
    val detailAfterReopen = repo.observeAssessmentDetail("assess_lsn1")
      .first { it is AssessmentDetailState.Success } as AssessmentDetailState.Success
    val active = detailAfterReopen.data.activeSessionState
    assertNotNull(active)
    assertEquals(4, active!!.currentQuestionIndex)
    assertEquals(1, active.answeredCount)
    assertEquals("assess_lsn1_q_01_opt_2", active.orderedQuestions[0].selectedOptionId)
    assertTrue(active.orderedQuestions[0].isFeedbackRevealed)

    fakeClockMillis += 60_000L
    val submit1 = repo.submitAssessment("assess_lsn1") as AssessmentSubmitOutcome.Submitted
    assertFalse(submit1.duplicatePrevented)

    // Duplicate submission with same submissionKey must NOT create a duplicate row
    val dupSubmit = repo.submitAssessment("assess_lsn1", explicitSubmissionKey = savedKey) as AssessmentSubmitOutcome.Submitted
    assertTrue(dupSubmit.duplicatePrevented)
    assertEquals(submit1.attemptId, dupSubmit.attemptId)
    assertEquals(1, diskDb.learnerProgressDao().observeAttemptsForAssessment("assess_lsn1").first().size)
    assertNull(diskDb.learnerProgressDao().getActiveAssessmentSessionOnce("assess_lsn1"))

    // Start Retake (Attempt 2) and answer all 20 correctly
    val start2 = repo.startOrResumeAssessment("assess_lsn1") as AssessmentStartOutcome.Ready
    assertFalse(start2.resumed)
    for (i in 1..20) {
      val qId = "assess_lsn1_q_${i.toString().padStart(2, '0')}"
      assertTrue(repo.selectAnswer("assess_lsn1", qId, "${qId}_opt_2"))
    }
    fakeClockMillis += 45_000L
    val submit2 = repo.submitAssessment("assess_lsn1") as AssessmentSubmitOutcome.Submitted
    assertNotEquals(submit1.attemptId, submit2.attemptId)

    val attempts = diskDb.learnerProgressDao().observeAttemptsForAssessment("assess_lsn1").first()
    assertEquals(2, attempts.size)
    assertEquals(listOf(2, 1), attempts.map { it.attemptNumber })
    assertEquals(listOf(100, 5), attempts.map { it.scorePercent })
    assertNull(attempts[0].passed)
    assertNull(attempts[1].passed)

    diskDb.close()
  }

  @Test
  fun `06_formal exam mode withholds check answer and explanations until submission`() {
    runBlocking {
      seedBaseCurriculumAndAssessments()
      assertTrue(assessmentRepo.startOrResumeAssessment("exam_ch1") is AssessmentStartOutcome.Ready)
      // Repository strictly blocks practice feedback reveal on formal exams
      assertTrue(assessmentRepo.selectAnswer("exam_ch1", "exam_ch1_q_01", "exam_ch1_q_01_opt_2"))
      assertFalse(assessmentRepo.revealPracticeFeedback("exam_ch1", "exam_ch1_q_01"))
    }

    composeRule.setContent {
      val detailFlow = remember { assessmentRepo.observeAssessmentDetail("exam_ch1") }
      val detailState by detailFlow.collectAsStateWithLifecycle(initialValue = AssessmentDetailState.Loading)
      FAdminTheme(language = AppLanguage.ENGLISH) {
        AssessmentPlayerScreen(
          detailState = detailState,
          actionState = AssessmentActionUiState(),
          onEnsureSessionStarted = {},
          onSelectAnswer = { aId, qId, oId ->
            runBlocking { assessmentRepo.selectAnswer(aId, qId, oId) }
          },
          onNavigateQuestion = { aId, idx ->
            runBlocking { assessmentRepo.setCurrentQuestionIndex(aId, idx) }
          },
          onRevealPracticeFeedback = { aId, qId ->
            runBlocking { assessmentRepo.revealPracticeFeedback(aId, qId) }
          },
          onSubmitAssessment = {},
          onDiscardSession = {},
          onClearSubmitOutcome = {},
          onNavigateToResult = { _, _ -> },
          onBack = {},
        )
      }
    }

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_question_card").fetchSemanticsNodes().isNotEmpty()
    }

    // Formal exam must NOT show Check Answer button, practice score pill, or explanation before submit
    composeRule.onNodeWithTag("assessment_check_answer_btn").assertDoesNotExist()
    composeRule.onNodeWithTag("assessment_practice_feedback_card").assertDoesNotExist()
    composeRule.onNodeWithTag("assessment_practice_score_pill").assertDoesNotExist()
    assertTrue(
      composeRule.onAllNodes(hasText("Explanation for exam_ch1_q_01", substring = true))
        .fetchSemanticsNodes().isEmpty()
    )
  }

  @Test
  fun `07_practice mode check answer reveals immediate feedback correct answer explanation and score`() {
    runBlocking {
      seedBaseCurriculumAndAssessments()
      assertTrue(assessmentRepo.startOrResumeAssessment("assess_lsn1") is AssessmentStartOutcome.Ready)
    }

    composeRule.setContent {
      val detailFlow = remember { assessmentRepo.observeAssessmentDetail("assess_lsn1") }
      val detailState by detailFlow.collectAsStateWithLifecycle(initialValue = AssessmentDetailState.Loading)
      FAdminTheme(language = AppLanguage.ENGLISH) {
        AssessmentPlayerScreen(
          detailState = detailState,
          actionState = AssessmentActionUiState(),
          onEnsureSessionStarted = {},
          onSelectAnswer = { aId, qId, oId ->
            runBlocking { assessmentRepo.selectAnswer(aId, qId, oId) }
          },
          onNavigateQuestion = { aId, idx ->
            runBlocking { assessmentRepo.setCurrentQuestionIndex(aId, idx) }
          },
          onRevealPracticeFeedback = { aId, qId ->
            runBlocking { assessmentRepo.revealPracticeFeedback(aId, qId) }
          },
          onSubmitAssessment = {},
          onDiscardSession = {},
          onClearSubmitOutcome = {},
          onNavigateToResult = { _, _ -> },
          onBack = {},
        )
      }
    }

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_check_answer_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_check_answer_btn").assertIsNotEnabled()

    // Select correct option 2 and check answer
    composeRule.onNodeWithTag("assessment_option_assess_lsn1_q_01_opt_2").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasTestTag("assessment_check_answer_btn") and isEnabled())
        .fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_check_answer_btn").performScrollTo().assertIsEnabled().performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_practice_feedback_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("assessment_practice_feedback_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_practice_score_pill").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishFAdminStrings.assessmentCorrectFeedbackTitle).performScrollTo().assertIsDisplayed()
    composeRule.onNode(hasText("Explanation for assess_lsn1_q_01", substring = true)).performScrollTo().assertIsDisplayed()
    composeRule.onNode(hasText(EnglishFAdminStrings.assessmentCurrentScoreLabel(1, 1))).assertIsDisplayed()
  }

  @Test
  fun `08_player supports changing answer navigator jump incomplete warning and neutral result breakdown`() {
    runBlocking {
      seedBaseCurriculumAndAssessments()
      assertTrue(assessmentRepo.startOrResumeAssessment("exam_ch1") is AssessmentStartOutcome.Ready)
      // Pre-answer questions 2..30 so we can test changing answer on Q1 and full final submission
      for (i in 2..30) {
        val qId = "exam_ch1_q_${i.toString().padStart(2, '0')}"
        assertTrue(assessmentRepo.selectAnswer("exam_ch1", qId, "${qId}_opt_2"))
      }
    }

    var actionState by mutableStateOf(AssessmentActionUiState())
    var navigatedAttemptId by mutableStateOf<Long?>(null)

    composeRule.setContent {
      val detailFlow = remember { assessmentRepo.observeAssessmentDetail("exam_ch1") }
      val detailState by detailFlow.collectAsStateWithLifecycle(initialValue = AssessmentDetailState.Loading)
      val attemptFlow = remember(navigatedAttemptId) {
        navigatedAttemptId?.let { assessmentRepo.observeAttemptResult(it) }
      }
      val attemptState = attemptFlow?.collectAsStateWithLifecycle(
        initialValue = AssessmentAttemptDetailState.Loading
      )?.value

      FAdminTheme(language = AppLanguage.ENGLISH) {
        if (attemptState != null) {
          AssessmentResultScreen(
            attemptState = attemptState,
            actionState = actionState,
            onClearStartOutcome = { actionState = actionState.copy(lastStartOutcome = null) },
            onRetakeAssessment = {},
            onNavigateToPlayer = {},
            onBackToAssessments = {},
            onBack = {},
          )
        } else {
          AssessmentPlayerScreen(
            detailState = detailState,
            actionState = actionState,
            onEnsureSessionStarted = {},
            onSelectAnswer = { aId, qId, oId ->
              runBlocking { assessmentRepo.selectAnswer(aId, qId, oId) }
            },
            onNavigateQuestion = { aId, idx ->
              runBlocking { assessmentRepo.setCurrentQuestionIndex(aId, idx) }
            },
            onRevealPracticeFeedback = { _, _ -> },
            onSubmitAssessment = { aId ->
              val outcome = runBlocking { assessmentRepo.submitAssessment(aId) }
              actionState = actionState.copy(lastSubmitOutcome = outcome)
            },
            onDiscardSession = {},
            onClearSubmitOutcome = { actionState = actionState.copy(lastSubmitOutcome = null) },
            onNavigateToResult = { _, attemptId -> navigatedAttemptId = attemptId },
            onBack = {},
          )
        }
      }
    }

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_question_card").fetchSemanticsNodes().isNotEmpty()
    }

    // Q1 is still unanswered -> tapping submit triggers incomplete submission dialog
    composeRule.onNodeWithTag("assessment_submit_btn").performClick()
    composeRule.onNodeWithTag("assessment_incomplete_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_cancel_submit_btn").performClick()

    // Select wrong option 1, then change selection to correct option 2 before submission
    composeRule.onNodeWithTag("assessment_option_exam_ch1_q_01_opt_1").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("assessment_option_exam_ch1_q_01_opt_2").performScrollTo().performClick()
    composeRule.waitForIdle()

    // Open Question Navigator and jump to Q30
    composeRule.onNodeWithTag("assessment_navigator_btn").performClick()
    composeRule.onNodeWithTag("assessment_navigator_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_nav_item_29").performScrollTo().performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasText(EnglishFAdminStrings.assessmentQuestionProgressLabel(30, 30)))
        .fetchSemanticsNodes().isNotEmpty()
    }

    // All 30 answered -> tapping submit shows final confirmation dialog
    composeRule.onNodeWithTag("assessment_submit_btn").performClick()
    composeRule.onNodeWithTag("assessment_final_submit_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_confirm_submit_btn").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_result_score_card").fetchSemanticsNodes().isNotEmpty()
    }

    // Neutral badge (no fabricated pass/fail), 100%, difficulty breakdown, and retake CTA
    composeRule.onNodeWithTag("assessment_result_neutral_badge").assertIsDisplayed()
    composeRule.onNodeWithText("100%").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_result_screen")
      .performScrollToNode(hasTestTag("assessment_difficulty_breakdown_card"))
    composeRule.onNodeWithTag("assessment_difficulty_breakdown_card").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_result_screen")
      .performScrollToNode(hasTestTag("assessment_retake_btn"))
    composeRule.onNodeWithTag("assessment_retake_btn").assertIsDisplayed()
  }

  @Test
  fun `09_curriculum locks block locked lesson and chapter assessments and completing assessment never marks lesson complete`() {
    runBlocking {
      seedBaseCurriculumAndAssessments()

      // Locked lesson assessment & locked chapter exam must be blocked at repository boundary
      val lockedLessonRes = assessmentRepo.startOrResumeAssessment("assess_lsn2")
      assertTrue(lockedLessonRes is AssessmentStartOutcome.Blocked)
      assertEquals(AssessmentAccessBlocker.LESSON_LOCKED, (lockedLessonRes as AssessmentStartOutcome.Blocked).blocker)

      val lockedChapterRes = assessmentRepo.startOrResumeAssessment("exam_ch2")
      assertTrue(lockedChapterRes is AssessmentStartOutcome.Blocked)
      assertEquals(AssessmentAccessBlocker.CHAPTER_LOCKED, (lockedChapterRes as AssessmentStartOutcome.Blocked).blocker)

      // Completing unlocked Lesson 1 assessment 100% must NEVER complete lsn_1 or unlock lsn_2
      assertTrue(assessmentRepo.startOrResumeAssessment("assess_lsn1") is AssessmentStartOutcome.Ready)
      for (i in 1..20) {
        val qId = "assess_lsn1_q_${i.toString().padStart(2, '0')}"
        assertTrue(assessmentRepo.selectAnswer("assess_lsn1", qId, "${qId}_opt_2"))
      }
      val submit = assessmentRepo.submitAssessment("assess_lsn1")
      assertTrue(submit is AssessmentSubmitOutcome.Submitted)

      val lsn1Prog = database.learnerProgressDao().getLessonProgressOnce("lsn_1")
      assertFalse(lsn1Prog?.status == LessonProgressStatus.COMPLETED.storageKey)
      val overview2 = curriculumRepo.observeLessonOverview("lsn_2")
        .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success
      assertEquals(LessonProgressStatus.LOCKED, overview2.data.lessonNode.status)
    }

    // Verify direct route navigation to locked AssessmentDetail & AssessmentPlayer blocks access in UI
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val vmStore = ViewModelStore()
    try {
      val prefs = AppPreferencesDataStore(
        PreferenceDataStoreFactory.create(
          scope = dsScope,
          produceFile = { File(tempFolder.newFolder(), "lock_nav.preferences_pb") },
        )
      )
      runBlocking { prefs.setHasSeenWelcome(true) }
      val sessionVm = ViewModelProvider(vmStore, FAdminSessionViewModel.Factory(prefs))[FAdminSessionViewModel::class.java]
      val workspaceVm = ViewModelProvider(
        vmStore,
        LearningWorkspaceViewModel.Factory(learningRepo, contentRepo, curriculumRepo, assessmentRepo),
      )[LearningWorkspaceViewModel::class.java]

      var navRef: androidx.navigation.NavHostController? = null
      composeRule.setContent {
        val sessionState by sessionVm.uiState.collectAsStateWithLifecycle()
        val navController = rememberNavController()
        navRef = navController
        FAdminTheme(language = sessionState.language) {
          FAdminAppRoot(
            sessionViewModel = sessionVm,
            workspaceViewModel = workspaceVm,
            navController = navController,
          )
        }
      }

      composeRule.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        composeRule.onAllNodesWithTag("dashboard_screen").fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.runOnUiThread {
        navRef!!.navigate(FAdminRoute.AssessmentDetail("assess_lsn2"))
      }
      composeRule.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        composeRule.onAllNodesWithTag("assessment_locked_card").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("assessment_locked_card").assertIsDisplayed()

      composeRule.runOnUiThread {
        navRef!!.navigate(FAdminRoute.AssessmentPlayer("exam_ch2"))
      }
      composeRule.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        composeRule.onAllNodesWithTag("assessment_player_locked_card").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("assessment_player_locked_card").assertIsDisplayed()
      assertNull(runBlocking { database.learnerProgressDao().getActiveAssessmentSessionOnce("exam_ch2") })
    } finally {
      vmStore.clear()
      ShadowLooper.idleMainLooper()
      dsScope.cancel()
    }
  }

  @Test
  fun `10_linked assessments surface across chapter details lesson overview lesson reader and dashboard`() {
    val (chapterData, overviewData, readerData, dashboardState) = runBlocking {
      seedBaseCurriculumAndAssessments()
      // Complete one attempt so Dashboard shows recent assessment result cleanly
      assertTrue(assessmentRepo.startOrResumeAssessment("assess_lsn1") is AssessmentStartOutcome.Ready)
      assertTrue(assessmentRepo.selectAnswer("assess_lsn1", "assess_lsn1_q_01", "assess_lsn1_q_01_opt_2"))
      assertTrue(assessmentRepo.submitAssessment("assess_lsn1") is AssessmentSubmitOutcome.Submitted)

      val ch = curriculumRepo.observeChapterDetail("ch_1")
        .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success
      val ov = curriculumRepo.observeLessonOverview("lsn_1")
        .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success
      val rd = curriculumRepo.observeLessonReader("lsn_1")
        .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success
      val m = learningRepo.observeDashboardMetrics().first()
      val h = learningRepo.observeLearningHistory().first()
      listOf(ch, ov, rd, m to h)
    }

    @Suppress("UNCHECKED_CAST")
    val chSuccess = chapterData as CurriculumResourceState.Success<com.example.data.curriculum.ChapterDetailData>
    @Suppress("UNCHECKED_CAST")
    val ovSuccess = overviewData as CurriculumResourceState.Success<com.example.data.curriculum.LessonOverviewData>
    @Suppress("UNCHECKED_CAST")
    val rdSuccess = readerData as CurriculumResourceState.Success<com.example.data.curriculum.LessonReaderData>
    @Suppress("UNCHECKED_CAST")
    val dashPair = dashboardState as Pair<com.example.data.repository.LearnerDashboardMetrics, List<com.example.data.repository.LearningHistoryItem>>

    var screenMode by mutableStateOf(0)
    var clickedAssessmentId by mutableStateOf<String?>(null)
    var clickedAttemptId by mutableStateOf<Long?>(null)

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        when (screenMode) {
          0 -> ChapterDetailsScreen(
            resourceState = chSuccess,
            onBack = {},
            onOpenLessonOverview = {},
            onOpenAssessment = { clickedAssessmentId = it },
            onOpenContentManagement = {},
          )
          1 -> LessonOverviewScreen(
            resourceState = ovSuccess,
            onBack = {},
            onStartReading = {},
            onOpenAssessment = { clickedAssessmentId = it },
            onOpenContentManagement = {},
          )
          2 -> LessonReaderScreen(
            resourceState = rdSuccess,
            lastCompletionOutcome = null,
            onClearCompletionOutcome = {},
            onBack = {},
            onNavigateToLesson = {},
            onReturnToChapter = {},
            onReturnToCurriculum = {},
            onRecordReadingProgress = { _, _, _, _, _, _, _ -> },
            onSetExerciseCompleted = { _, _, _ -> },
            onCompleteLesson = { _, _, _ -> },
            onSetBookmarked = { _, _ -> },
            onAddNote = { _, _ -> },
            onUpdateNote = { _, _ -> },
            onDeleteNote = {},
            onOpenAssessment = { clickedAssessmentId = it },
          )
          else -> DashboardScreen(
            metrics = dashPair.first,
            recentHistory = dashPair.second,
            onOpenDailyLearning = {},
            onOpenAssessments = {},
            onOpenHistory = {},
            onOpenReminders = {},
            onOpenContentManagement = {},
            onOpenCourses = {},
            onOpenAttemptResult = { _, attemptId -> clickedAttemptId = attemptId },
          )
        }
      }
    }

    // 1. Chapter Details surfaces linked Chapter Exam
    composeRule.onNodeWithTag("chapter_details_screen")
      .performScrollToNode(hasTestTag("chapter_exam_section"))
    composeRule.onNodeWithTag("linked_assessment_card_exam_ch1").assertIsDisplayed().performClick()
    assertEquals("exam_ch1", clickedAssessmentId)

    // 2. Lesson Overview surfaces linked Lesson Assessment
    clickedAssessmentId = null
    screenMode = 1
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lesson_overview_screen")
      .performScrollToNode(hasTestTag("lesson_assessment_section"))
    composeRule.onNodeWithTag("linked_assessment_card_assess_lsn1").assertIsDisplayed().performClick()
    assertEquals("assess_lsn1", clickedAssessmentId)

    // 3. Lesson Reader surfaces linked Lesson Assessment
    clickedAssessmentId = null
    screenMode = 2
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_reader_assessments_section"))
    composeRule.onNodeWithTag("linked_assessment_card_assess_lsn1").assertIsDisplayed().performClick()
    assertEquals("assess_lsn1", clickedAssessmentId)

    // 4. Dashboard surfaces recent assessment attempt and opens AttemptResult
    screenMode = 3
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasText("Lesson 1 Practical Assessment", substring = true))
    composeRule.onAllNodesWithText("Lesson 1 Practical Assessment", substring = true).onFirst().performClick()
    assertNotNull(clickedAttemptId)
  }

  @Test
  fun `11_persian rtl localization renders assessments hub intro player and result cleanly`() {
    val (catalog, attemptId) = runBlocking {
      seedBaseCurriculumAndAssessments()
      assertTrue(assessmentRepo.startOrResumeAssessment("assess_lsn1") is AssessmentStartOutcome.Ready)
      assertTrue(assessmentRepo.selectAnswer("assess_lsn1", "assess_lsn1_q_01", "assess_lsn1_q_01_opt_2"))
      val sub = assessmentRepo.submitAssessment("assess_lsn1") as AssessmentSubmitOutcome.Submitted
      val cat = assessmentRepo.observeAssessmentCatalog().first { it.isNotEmpty() }
      cat to sub.attemptId
    }

    var observedLayoutDirection: LayoutDirection? = null
    var mode by mutableStateOf(0)

    composeRule.setContent {
      val detailFlow = remember { assessmentRepo.observeAssessmentDetail("assess_lsn1") }
      val detailState by detailFlow.collectAsStateWithLifecycle(initialValue = AssessmentDetailState.Loading)
      val attemptFlow = remember { assessmentRepo.observeAttemptResult(attemptId) }
      val attemptState by attemptFlow.collectAsStateWithLifecycle(initialValue = AssessmentAttemptDetailState.Loading)

      FAdminTheme(language = AppLanguage.PERSIAN) {
        observedLayoutDirection = LocalLayoutDirection.current
        when (mode) {
          0 -> AssessmentsScreen(
            assessmentCatalog = catalog,
            attempts = emptyList(),
            onBack = {},
          )
          1 -> AssessmentIntroScreen(
            detailState = detailState,
            actionState = AssessmentActionUiState(),
            onClearStartOutcome = {},
            onStartOrResume = {},
            onDiscardSession = {},
            onNavigateToPlayer = {},
            onOpenAttemptResult = { _, _ -> },
            onBack = {},
          )
          else -> AssessmentResultScreen(
            attemptState = attemptState,
            actionState = AssessmentActionUiState(),
            onClearStartOutcome = {},
            onRetakeAssessment = {},
            onNavigateToPlayer = {},
            onBackToAssessments = {},
            onBack = {},
          )
        }
      }
    }

    composeRule.waitForIdle()
    assertEquals(LayoutDirection.Rtl, observedLayoutDirection)
    composeRule.onNodeWithText(PersianFAdminStrings.assessmentsTitle).assertIsDisplayed()
    composeRule.onNodeWithText("ارزیابی عملی درس اول").assertIsDisplayed()

    mode = 1
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_blueprint_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(PersianFAdminStrings.assessmentDifficultyMixTitle).assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_intro_screen")
      .performScrollToNode(hasTestTag("assessment_start_btn"))
    composeRule.onNodeWithText(PersianFAdminStrings.assessmentStartAction).assertIsDisplayed()

    mode = 2
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_result_score_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(PersianFAdminStrings.assessmentResultTitle).assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_result_neutral_badge").assertIsDisplayed()
  }

  @Test
  fun `12_room migration 4 to 5 preserves historical attempts backfills attempt number and clears unapproved pass flags`() = runBlocking {
    val dbFile = tempFolder.newFile("fadmin_v4_to_v5_migration.db")
    val callback = object : SupportSQLiteOpenHelper.Callback(4) {
      override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS content_packages (
            package_id TEXT NOT NULL PRIMARY KEY,
            package_key TEXT NOT NULL,
            title TEXT NOT NULL,
            description TEXT NOT NULL,
            schema_version INTEGER NOT NULL,
            installed_version_code INTEGER NOT NULL,
            installed_version_name TEXT NOT NULL,
            checksum_sha256 TEXT NOT NULL,
            is_active INTEGER NOT NULL,
            installed_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_content_packages_package_key ON content_packages (package_key)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS content_versions (
            version_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            package_id TEXT NOT NULL,
            version_code INTEGER NOT NULL,
            version_name TEXT NOT NULL,
            schema_version INTEGER NOT NULL,
            min_supported_app_version INTEGER NOT NULL,
            changelog TEXT NOT NULL,
            recorded_at INTEGER NOT NULL,
            FOREIGN KEY(package_id) REFERENCES content_packages(package_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_versions_package_id ON content_versions (package_id)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS content_import_history (
            import_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            package_id TEXT,
            source_file_name TEXT NOT NULL,
            source_uri TEXT NOT NULL,
            status TEXT NOT NULL,
            schema_version INTEGER,
            package_version_name TEXT,
            error_detail TEXT,
            imported_at INTEGER NOT NULL,
            FOREIGN KEY(package_id) REFERENCES content_packages(package_id) ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_import_history_package_id ON content_import_history (package_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_import_history_imported_at ON content_import_history (imported_at)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS courses (
            course_id TEXT NOT NULL PRIMARY KEY,
            package_id TEXT NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            subtitle TEXT NOT NULL,
            subtitle_fa TEXT NOT NULL,
            target_account_types TEXT NOT NULL,
            icon_key TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            is_published INTEGER NOT NULL,
            FOREIGN KEY(package_id) REFERENCES content_packages(package_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_courses_package_id ON courses (package_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_courses_sort_order ON courses (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS course_levels (
            level_id TEXT NOT NULL PRIMARY KEY,
            course_id TEXT NOT NULL,
            level_number INTEGER NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            description TEXT NOT NULL,
            description_fa TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            is_active INTEGER NOT NULL,
            FOREIGN KEY(course_id) REFERENCES courses(course_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_levels_course_id ON course_levels (course_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_course_levels_sort_order ON course_levels (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS modules (
            module_id TEXT NOT NULL PRIMARY KEY,
            level_id TEXT NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            summary TEXT NOT NULL,
            summary_fa TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            is_active INTEGER NOT NULL,
            FOREIGN KEY(level_id) REFERENCES course_levels(level_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_modules_level_id ON modules (level_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_modules_sort_order ON modules (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS chapters (
            chapter_id TEXT NOT NULL PRIMARY KEY,
            module_id TEXT NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            summary TEXT NOT NULL,
            summary_fa TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            is_active INTEGER NOT NULL,
            FOREIGN KEY(module_id) REFERENCES modules(module_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_module_id ON chapters (module_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_sort_order ON chapters (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS lessons (
            lesson_id TEXT NOT NULL PRIMARY KEY,
            chapter_id TEXT NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            summary TEXT NOT NULL,
            summary_fa TEXT NOT NULL,
            estimated_minutes INTEGER NOT NULL,
            difficulty TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            is_active INTEGER NOT NULL,
            FOREIGN KEY(chapter_id) REFERENCES chapters(chapter_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lessons_chapter_id ON lessons (chapter_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lessons_sort_order ON lessons (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS learning_objectives (
            objective_id TEXT NOT NULL PRIMARY KEY,
            lesson_id TEXT NOT NULL,
            statement TEXT NOT NULL,
            statement_fa TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_objectives_lesson_id ON learning_objectives (lesson_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_objectives_sort_order ON learning_objectives (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS lesson_contents (
            content_id TEXT NOT NULL PRIMARY KEY,
            lesson_id TEXT NOT NULL,
            block_type TEXT NOT NULL,
            body_text TEXT NOT NULL,
            body_text_fa TEXT NOT NULL,
            metadata_json TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_contents_lesson_id ON lesson_contents (lesson_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_contents_sort_order ON lesson_contents (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS practical_exercises (
            exercise_id TEXT NOT NULL PRIMARY KEY,
            lesson_id TEXT NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            instructions TEXT NOT NULL,
            instructions_fa TEXT NOT NULL,
            checklist_json TEXT NOT NULL,
            sort_order INTEGER NOT NULL,
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_practical_exercises_lesson_id ON practical_exercises (lesson_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_practical_exercises_sort_order ON practical_exercises (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS assessments (
            assessment_id TEXT NOT NULL PRIMARY KEY,
            course_id TEXT,
            level_id TEXT,
            chapter_id TEXT,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            passing_score_percent INTEGER NOT NULL,
            time_limit_minutes INTEGER,
            sort_order INTEGER NOT NULL,
            FOREIGN KEY(course_id) REFERENCES courses(course_id) ON DELETE CASCADE,
            FOREIGN KEY(level_id) REFERENCES course_levels(level_id) ON DELETE SET NULL,
            FOREIGN KEY(chapter_id) REFERENCES chapters(chapter_id) ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_course_id ON assessments (course_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_level_id ON assessments (level_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_chapter_id ON assessments (chapter_id)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS questions (
            question_id TEXT NOT NULL PRIMARY KEY,
            assessment_id TEXT NOT NULL,
            prompt TEXT NOT NULL,
            prompt_fa TEXT NOT NULL,
            question_type TEXT NOT NULL,
            explanation TEXT NOT NULL,
            points INTEGER NOT NULL,
            sort_order INTEGER NOT NULL,
            FOREIGN KEY(assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_assessment_id ON questions (assessment_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_sort_order ON questions (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS answer_options (
            option_id TEXT NOT NULL PRIMARY KEY,
            question_id TEXT NOT NULL,
            label TEXT NOT NULL,
            label_fa TEXT NOT NULL,
            is_correct INTEGER NOT NULL,
            sort_order INTEGER NOT NULL,
            FOREIGN KEY(question_id) REFERENCES questions(question_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_answer_options_question_id ON answer_options (question_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_answer_options_sort_order ON answer_options (sort_order)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS assessment_attempts (
            attempt_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            assessment_id TEXT NOT NULL,
            score_percent INTEGER NOT NULL,
            correct_count INTEGER NOT NULL,
            total_questions INTEGER NOT NULL,
            passed INTEGER NOT NULL,
            started_at INTEGER NOT NULL,
            completed_at INTEGER NOT NULL,
            FOREIGN KEY(assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_assessment_id ON assessment_attempts (assessment_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_completed_at ON assessment_attempts (completed_at)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS lesson_progress (
            lesson_id TEXT NOT NULL PRIMARY KEY,
            status TEXT NOT NULL,
            completion_percent INTEGER NOT NULL,
            time_spent_seconds INTEGER NOT NULL,
            last_accessed_at INTEGER NOT NULL,
            completed_at INTEGER,
            last_read_block_index INTEGER NOT NULL DEFAULT 0,
            last_read_content_id TEXT,
            last_scroll_offset INTEGER NOT NULL DEFAULT 0,
            reached_end INTEGER NOT NULL DEFAULT 0,
            completed_exercises_json TEXT NOT NULL DEFAULT '[]',
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_progress_last_accessed_at ON lesson_progress (last_accessed_at)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS lesson_bookmarks (
            lesson_id TEXT NOT NULL PRIMARY KEY,
            created_at INTEGER NOT NULL,
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS lesson_notes (
            note_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            lesson_id TEXT NOT NULL,
            note_text TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_notes_lesson_id ON lesson_notes (lesson_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_notes_updated_at ON lesson_notes (updated_at)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS chapter_progress (
            chapter_id TEXT NOT NULL PRIMARY KEY,
            completed_lessons INTEGER NOT NULL,
            total_lessons INTEGER NOT NULL,
            completion_percent INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY(chapter_id) REFERENCES chapters(chapter_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS module_progress (
            module_id TEXT NOT NULL PRIMARY KEY,
            completion_percent INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY(module_id) REFERENCES modules(module_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS level_progress (
            level_id TEXT NOT NULL PRIMARY KEY,
            is_unlocked INTEGER NOT NULL,
            completion_percent INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY(level_id) REFERENCES course_levels(level_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS daily_learning_plans (
            plan_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            date_epoch_day INTEGER NOT NULL,
            target_minutes INTEGER NOT NULL,
            completed_minutes INTEGER NOT NULL,
            target_lessons INTEGER NOT NULL,
            completed_lessons INTEGER NOT NULL,
            streak_days INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_daily_learning_plans_date_epoch_day ON daily_learning_plans (date_epoch_day)")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS reminders (
            reminder_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            title TEXT NOT NULL,
            hour_of_day INTEGER NOT NULL,
            minute_of_hour INTEGER NOT NULL,
            days_mask INTEGER NOT NULL,
            is_enabled INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS local_learner_config (
            id INTEGER NOT NULL PRIMARY KEY,
            daily_target_minutes INTEGER NOT NULL,
            current_level_id TEXT,
            preferred_language TEXT NOT NULL,
            updated_at INTEGER NOT NULL
          )
          """.trimIndent()
        )

        // Seed v4 records including historical attempts with unapproved v4 default passing_score_percent=70 & passed=1
        db.execSQL("INSERT INTO content_packages VALUES ('pkg_1', 'k', 'Pkg', 'Desc', 1, 1, '1.0', 'abc', 1, 1000, 1000)")
        db.execSQL("INSERT INTO courses VALUES ('c_1', 'pkg_1', 'Course', 'دوره', 'Sub', '', 'all', 'school', 1, 1)")
        db.execSQL("INSERT INTO course_levels VALUES ('lv_1', 'c_1', 1, 'L1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO modules VALUES ('md_1', 'lv_1', 'M1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO chapters VALUES ('ch_1', 'md_1', 'C1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO lessons VALUES ('ls_1', 'ch_1', 'Lsn1', '', '', '', 10, 'beginner', 1, 1)")
        db.execSQL("INSERT INTO lesson_progress VALUES ('ls_1', 'completed', 100, 300, 5000, 5000, 2, 'blk_2', 120, 1, '[]')")
        db.execSQL("INSERT INTO lesson_bookmarks VALUES ('ls_1', 5100)")
        db.execSQL("INSERT INTO lesson_notes VALUES (1, 'ls_1', 'Keep bio clear', 5200, 5200)")
        db.execSQL("INSERT INTO assessments VALUES ('ex_1', 'c_1', 'lv_1', 'ch_1', 'Legacy Exam', 'آزمون قبلی', 70, NULL, 1)")
        db.execSQL("INSERT INTO questions VALUES ('q_1', 'ex_1', 'Prompt 1', '', 'single_choice', 'Exp 1', 1, 1)")
        db.execSQL("INSERT INTO answer_options VALUES ('o_1', 'q_1', 'Choice A', '', 1, 1)")
        db.execSQL("INSERT INTO assessment_attempts VALUES (1, 'ex_1', 60, 18, 30, 0, 10000, 40000)")
        db.execSQL("INSERT INTO assessment_attempts VALUES (2, 'ex_1', 85, 25, 30, 1, 50000, 95000)")
      }

      override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    val helper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(callback)
        .build()
    )
    helper.writableDatabase.close()
    helper.close()

    val migratedDb = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.absolutePath)
      .addMigrations(*FAdminDatabase.MIGRATIONS)
      .allowMainThreadQueries()
      .build()

    try {
      // 1. Historical attempts preserved with monotonic attemptNumber and unapproved v4 passed flag cleared to NULL
      val attempts = migratedDb.learnerProgressDao().observeAttemptsForAssessment("ex_1").first()
      assertEquals(2, attempts.size)
      val byId = attempts.associateBy { it.attemptId }
      assertEquals(1, byId.getValue(1L).attemptNumber)
      assertEquals(2, byId.getValue(2L).attemptNumber)
      assertNull(byId.getValue(1L).passed)
      assertNull(byId.getValue(2L).passed)
      assertEquals(30L, byId.getValue(1L).durationSeconds)
      assertEquals(12, byId.getValue(1L).incorrectCount)

      // 2. Migrated assessment clears unapproved v4 default passing_score_percent
      val migratedAssessment = migratedDb.curriculumDao().getAssessmentByIdOnce("ex_1")!!
      assertEquals("chapter_exam", migratedAssessment.assessmentType)
      assertEquals("exam_after_submission", migratedAssessment.feedbackMode)
      assertFalse(migratedAssessment.isPassingThresholdApproved)
      assertNull(migratedAssessment.passingScorePercent)

      // 3. Migrated lesson progress, bookmarks, notes intact & assessment_sessions table ready
      assertEquals("completed", migratedDb.learnerProgressDao().getLessonProgressOnce("ls_1")?.status)
      assertEquals(1, migratedDb.learnerProgressDao().observeNotesForLesson("ls_1").first().size)
      assertNull(migratedDb.learnerProgressDao().getActiveAssessmentSessionOnce("ex_1"))

      SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
        assertEquals(FAdminDatabase.SCHEMA_VERSION, sqlite.version)
      }
    } finally {
      migratedDb.close()
    }
  }
}
