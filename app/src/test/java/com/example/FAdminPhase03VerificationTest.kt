package com.example

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.core.localization.PersianFAdminStrings
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.datastore.StudyPreferences
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.AssessmentStartOutcome
import com.example.data.repository.AssessmentSubmitOutcome
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.data.repository.PackageImportExecutionResult
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.contentimport.AndroidSafJsonFileReader
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ContentPackageValidator
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafReadErrorCode
import com.example.domain.contentimport.SafReadResult
import com.example.domain.lesson.LessonContentBlockParser
import com.example.domain.lesson.ParsedLessonBlock
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.JsonImportStage
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminPhase03VerificationTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Application
  private lateinit var database: FAdminDatabase
  private lateinit var dsScope: CoroutineScope
  private lateinit var viewModelStore: ViewModelStore
  private lateinit var prefs: AppPreferencesDataStore
  private lateinit var safReader: AndroidSafJsonFileReader
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var learningRepo: LearningRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository
  private lateinit var assessmentRepo: AssessmentRepository

  private var fakeClockMillis: Long = 1_785_000_000_000L

  @Before
  fun setUp() {
    Phase03SafContentProvider.entries.clear()
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val dsFile = File(tempFolder.newFolder(), "phase03_verify.preferences_pb")
    prefs = AppPreferencesDataStore(
      PreferenceDataStoreFactory.create(scope = dsScope) { dsFile },
    )
    safReader = AndroidSafJsonFileReader(context)
    contentRepo = ContentPackageRepository(
      contentManagementDao = database.contentManagementDao(),
      curriculumDao = database.curriculumDao(),
      database = database,
      safJsonFileReader = safReader,
      clockMillis = { fakeClockMillis },
      learnerProgressDao = database.learnerProgressDao(),
    )
    learningRepo = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = database,
    )
    curriculumRepo = OfflineCurriculumRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
    )
    assessmentRepo = AssessmentRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      database = database,
      clockMillis = { fakeClockMillis },
    )
  }

  @After
  fun tearDown() {
    Phase03SafContentProvider.entries.clear()
    viewModelStore.clear()
    ShadowLooper.idleMainLooper()
    dsScope.cancel()
    database.close()
  }

  // --- Test-Only Fixtures (in-memory / temp tests only; never bundled in production app) ---

  private fun buildQuestionsJson(
    questionPrefix: String,
    count: Int = 20,
    modifiedQ1: Boolean = false,
    omitQ2: Boolean = false,
    appendQuestionId: String? = null,
    overrideQ1OptionIdConflict: String? = null,
  ): String {
    val difficulties = if (count == 30) {
      List(6) { "easy" } + List(9) { "medium" } + List(6) { "difficult" } + List(9) { "challenging" }
    } else {
      List(4) { "easy" } + List(6) { "medium" } + List(4) { "difficult" } + List(6) { "challenging" }
    }
    val items = mutableListOf<String>()
    for (i in 1..count) {
      if (omitQ2 && i == 2) continue
      val qId = "${questionPrefix}_q_$i"
      val diff = difficulties.getOrElse(i - 1) { "medium" }
      val isQ1 = i == 1
      val prompt = if (isQ1 && modifiedQ1) {
        "V2 Updated Prompt 1: Identify official Instagram Insights retention signal"
      } else {
        "V1 Baseline Prompt $i: Instagram account operations standard check"
      }
      val promptFa = if (isQ1 && modifiedQ1) {
        "سوال به‌روزرسانی‌شده ۱: شاخص نگهداشت در آمار اینستاگرام کدام است؟"
      } else {
        "سوال پایه $i: بررسی استاندارد عملیات پیج اینستاگرام"
      }
      val explanation = if (isQ1 && modifiedQ1) {
        "V2 Updated Explanation: Retention signals track Saves and Shares in Insights."
      } else {
        "V1 Baseline Explanation $i: Use native Instagram account tools."
      }
      val explanationFa = if (isQ1 && modifiedQ1) {
        "توضیح جدید: شاخص نگهداشت شامل ذخیره و اشتراک‌گذاری است."
      } else {
        "توضیح پایه $i: از ابزارهای رسمی اینستاگرام استفاده کنید."
      }
      val optACorrect = !(isQ1 && modifiedQ1)
      val optBCorrect = isQ1 && modifiedQ1
      val optALabel = if (isQ1 && modifiedQ1) "V2 Legacy Distractor A" else "V1 Correct Native Method A"
      val optBLabel = if (isQ1 && modifiedQ1) "V2 Correct Insights Saves B" else "V1 Distractor Method B"
      val optAId = if (isQ1 && overrideQ1OptionIdConflict != null) overrideQ1OptionIdConflict else "${qId}_opt_a"

      items += """
        {
          "questionId": "$qId",
          "prompt": "$prompt",
          "promptFa": "$promptFa",
          "scenarioText": "Business profile scenario $i",
          "scenarioTextFa": "سناریوی پیج تجاری $i",
          "questionType": "single_choice",
          "difficulty": "$diff",
          "explanation": "$explanation",
          "explanationFa": "$explanationFa",
          "points": 1,
          "sortOrder": $i,
          "options": [
            {"optionId": "$optAId", "label": "$optALabel", "labelFa": "گزینه اول $i", "isCorrect": $optACorrect, "sortOrder": 1},
            {"optionId": "${qId}_opt_b", "label": "$optBLabel", "labelFa": "گزینه دوم $i", "isCorrect": $optBCorrect, "sortOrder": 2},
            {"optionId": "${qId}_opt_c", "label": "Manual Screenshot Log C", "labelFa": "گزینه سوم $i", "isCorrect": false, "sortOrder": 3},
            {"optionId": "${qId}_opt_d", "label": "Skip Governance Check D", "labelFa": "گزینه چهارم $i", "isCorrect": false, "sortOrder": 4}
          ]
        }
      """.trimIndent()
    }
    if (appendQuestionId != null) {
      val extraSortOrder = if (omitQ2) 2 else count + 1
      items += """
        {
          "questionId": "$appendQuestionId",
          "prompt": "V2 Extra Question: Non-follower reach attribution check",
          "promptFa": "سوال جدید نسخه ۲: سنجش جذب مخاطب جدید",
          "scenarioText": "Growth audit",
          "scenarioTextFa": "ممیزی رشد",
          "questionType": "single_choice",
          "difficulty": "easy",
          "explanation": "Compare follower vs non-follower reach inside Insights.",
          "explanationFa": "مقایسه دسترسی فالوور و غیرفالوور در بخش آمار.",
          "points": 1,
          "sortOrder": $extraSortOrder,
          "options": [
            {"optionId": "${appendQuestionId}_opt_a", "label": "Non-follower reach share", "labelFa": "سهم دسترسی غیرفالوور", "isCorrect": true, "sortOrder": 1},
            {"optionId": "${appendQuestionId}_opt_b", "label": "Profile bio edits", "labelFa": "ویرایش بیو", "isCorrect": false, "sortOrder": 2},
            {"optionId": "${appendQuestionId}_opt_c", "label": "Draft folder count", "labelFa": "تعداد پیش‌نویس", "isCorrect": false, "sortOrder": 3},
            {"optionId": "${appendQuestionId}_opt_d", "label": "Archived stories only", "labelFa": "فقط استوری بایگانی", "isCorrect": false, "sortOrder": 4}
          ]
        }
      """.trimIndent()
    }
    return items.joinToString(",\n")
  }

  private fun buildPhase03PackageJson(
    packageId: String = "pkg_p3_main",
    packageKey: String = "fadmin.p3.main",
    versionCode: Int = 1,
    versionName: String = "1.0.0",
    changelog: String = "Baseline release",
    prefix: String = "p3",
    courseTitle: String = "Instagram Governance Track",
    courseTitleFa: String = "مسیر حاکمیت اینستاگرام",
    lesson1Title: String = "Account Security Audit",
    lesson1TitleFa: String = "ممیزی امنیت اکانت",
    lesson1Body: String = "Review native Accounts Center sessions and authenticator recovery codes.",
    lesson1BodyFa: String = "نشست‌های فعال و کدهای بازیابی را در مرکز اکانت بررسی کنید.",
    includeLesson2: Boolean = true,
    includeLesson3: Boolean = false,
    modifyQ1: Boolean = false,
    omitQ2: Boolean = false,
    appendQuestionId: String? = null,
    passingScorePercent: Int = 70,
    assessmentVersion: Int = 1,
    assessmentType: String = "lesson_assessment",
    extraBlockJson: String = "",
    overrideQ1OptionIdConflict: String? = null,
    chapterExamId: String? = null,
  ): String {
    val lesson2Json = if (includeLesson2) {
      """
      ,{
        "lessonId": "${prefix}_ls_2",
        "title": "Profile & Bio Architecture",
        "titleFa": "معماری پروفایل و بیو",
        "summary": "Structure native bio and category fields cleanly.",
        "summaryFa": "چیدمان استاندارد بیو و دسته‌بندی پیج.",
        "estimatedMinutes": 10,
        "difficulty": "intermediate",
        "sortOrder": 2,
        "isActive": true,
        "objectives": [],
        "contentBlocks": [
          {
            "contentId": "${prefix}_blk_ls2_1",
            "blockType": "paragraph",
            "bodyText": "Keep your value proposition concise and native.",
            "bodyTextFa": "ارزش پیشنهادی پیج را مختصر و دقیق بنویسید.",
            "sortOrder": 1
          }
        ],
        "practicalExercises": []
      }
      """.trimIndent()
    } else ""

    val lesson3Json = if (includeLesson3) {
      """
      ,{
        "lessonId": "${prefix}_ls_3",
        "title": "Insights Conversion Funnel",
        "titleFa": "قیف تبدیل در آمار پیج",
        "summary": "Evaluate Saves and Shares funnel metrics.",
        "summaryFa": "تحلیل شاخص‌های ذخیره و ارسال.",
        "estimatedMinutes": 12,
        "difficulty": "advanced",
        "sortOrder": 3,
        "isActive": true,
        "objectives": [],
        "contentBlocks": [
          {
            "contentId": "${prefix}_blk_ls3_1",
            "blockType": "paragraph",
            "bodyText": "Track Shares per 1,000 Reach cleanly.",
            "bodyTextFa": "نرخ اشتراک‌گذاری به ازای هر هزار بازدید را ثبت کنید.",
            "sortOrder": 1
          }
        ],
        "practicalExercises": []
      }
      """.trimIndent()
    } else ""

    val questionsJson = buildQuestionsJson(
      questionPrefix = "${prefix}_qset",
      count = 20,
      modifiedQ1 = modifyQ1,
      omitQ2 = omitQ2,
      appendQuestionId = appendQuestionId,
      overrideQ1OptionIdConflict = overrideQ1OptionIdConflict,
    )

    return """
      {
        "schemaVersion": 1,
        "packageId": "$packageId",
        "packageKey": "$packageKey",
        "versionCode": $versionCode,
        "versionName": "$versionName",
        "minSupportedAppVersion": 1,
        "title": "$courseTitle",
        "titleFa": "$courseTitleFa",
        "description": "Local offline training package.",
        "descriptionFa": "بسته آموزشی آفلاین.",
        "changelog": "$changelog",
        "courses": [
          {
            "courseId": "${prefix}_course_1",
            "title": "$courseTitle",
            "titleFa": "$courseTitleFa",
            "subtitle": "Structured operations syllabus",
            "subtitleFa": "سرفصل ساختاریافته مدیریت پیج",
            "targetAccountTypes": ["business", "creator"],
            "iconKey": "school",
            "sortOrder": 1,
            "isPublished": true,
            "levels": [
              {
                "levelId": "${prefix}_lvl_1",
                "levelNumber": 1,
                "title": "Level 1 Operations",
                "titleFa": "سطح ۱ عملیات",
                "description": "Core foundations",
                "descriptionFa": "مبانی اصلی",
                "sortOrder": 1,
                "isActive": true,
                "modules": [
                  {
                    "moduleId": "${prefix}_mod_1",
                    "title": "Security Core",
                    "titleFa": "هسته امنیت",
                    "summary": "Access governance",
                    "summaryFa": "حاکمیت دسترسی",
                    "sortOrder": 1,
                    "isActive": true,
                    "chapters": [
                      {
                        "chapterId": "${prefix}_ch_1",
                        "title": "Account Controls",
                        "titleFa": "کنترل‌های اکانت",
                        "summary": "Core security workflow",
                        "summaryFa": "جریان امنیتی پایه",
                        "sortOrder": 1,
                        "isActive": true,
                        "lessons": [
                          {
                            "lessonId": "${prefix}_ls_1",
                            "title": "$lesson1Title",
                            "titleFa": "$lesson1TitleFa",
                            "summary": "Audit logins and recovery methods",
                            "summaryFa": "بررسی ورودها و روش‌های بازیابی",
                            "estimatedMinutes": 10,
                            "difficulty": "beginner",
                            "sortOrder": 1,
                            "isActive": true,
                            "objectives": [
                              {
                                "objectiveId": "${prefix}_obj_1",
                                "statement": "Audit active login devices weekly",
                                "statementFa": "بررسی هفتگی دستگاه‌های فعال",
                                "sortOrder": 1
                              }
                            ],
                            "contentBlocks": [
                              {
                                "contentId": "${prefix}_blk_ls1_1",
                                "blockType": "heading",
                                "bodyText": "$lesson1Title",
                                "bodyTextFa": "$lesson1TitleFa",
                                "sortOrder": 1
                              },
                              {
                                "contentId": "${prefix}_blk_ls1_2",
                                "blockType": "paragraph",
                                "bodyText": "$lesson1Body",
                                "bodyTextFa": "$lesson1BodyFa",
                                "sortOrder": 2
                              }
                              $extraBlockJson
                            ],
                            "practicalExercises": [],
                            "assessment": {
                              "assessmentId": "${prefix}_as_ls1",
                              "assessmentType": "$assessmentType",
                              "title": "Lesson 1 Assessment",
                              "titleFa": "آزمون درس اول",
                              "description": "20-question assessment",
                              "descriptionFa": "آزمون ۲۰ سوالی",
                              "feedbackMode": "exam_after_submission",
                              "allowQuestionRandomization": false,
                              "passingScorePercent": $passingScorePercent,
                              "isPassingThresholdApproved": true,
                              "assessmentVersion": $assessmentVersion,
                              "sortOrder": 1,
                              "isActive": true,
                              "questions": [
                                $questionsJson
                              ]
                            }
                          }
                          $lesson2Json
                          $lesson3Json
                        ]
                        ${
                          if (chapterExamId != null) {
                            val chQuestions = buildQuestionsJson(
                              questionPrefix = "${prefix}_cexam",
                              count = 30,
                              modifiedQ1 = modifyQ1,
                            )
                            """
                            ,"chapterExam": {
                              "assessmentId": "$chapterExamId",
                              "assessmentType": "chapter_exam",
                              "title": "Chapter 1 Exam",
                              "titleFa": "آزمون فصل اول",
                              "description": "30-question chapter exam",
                              "descriptionFa": "آزمون ۳۰ سوالی فصل",
                              "feedbackMode": "exam_after_submission",
                              "allowQuestionRandomization": false,
                              "passingScorePercent": 75,
                              "isPassingThresholdApproved": true,
                              "assessmentVersion": $assessmentVersion,
                              "sortOrder": 2,
                              "isActive": true,
                              "questions": [$chQuestions]
                            }
                            """.trimIndent()
                          } else {
                            ""
                          }
                        }
                      }
                    ]
                  }
                ]
              }
            ]
          }
        ]
      }
    """.trimIndent()
  }

  private fun createViewModels(): Pair<FAdminSessionViewModel, LearningWorkspaceViewModel> {
    val sessionVm = ViewModelProvider(
      viewModelStore,
      FAdminSessionViewModel.Factory(prefs),
    )[FAdminSessionViewModel::class.java]
    val workspaceVm = ViewModelProvider(
      viewModelStore,
      LearningWorkspaceViewModel.Factory(
        learningRepository = learningRepo,
        contentPackageRepository = contentRepo,
        curriculumRepository = curriculumRepo,
        assessmentRepository = assessmentRepo,
      ),
    )[LearningWorkspaceViewModel::class.java]
    return sessionVm to workspaceVm
  }

  private fun mountAppRoot(
    sessionVm: FAdminSessionViewModel,
    workspaceVm: LearningWorkspaceViewModel,
  ) {
    composeRule.setContent {
      val sessionState by sessionVm.uiState.collectAsStateWithLifecycle()
      FAdminTheme(language = sessionState.language) {
        FAdminAppRoot(
          sessionViewModel = sessionVm,
          workspaceViewModel = workspaceVm,
        )
      }
    }
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      !sessionVm.uiState.value.isLoading && !workspaceVm.uiState.value.isCurriculumLoading
    }
  }

  private fun findSchemaFile(version: Int): File {
    val candidates = listOf(
      File("schemas/com.example.data.local.db.FAdminDatabase/$version.json"),
      File("app/schemas/com.example.data.local.db.FAdminDatabase/$version.json"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Unable to locate Room v$version schema JSON in ${File(".").absolutePath}")
  }

  // --- Tests ---

  @Test
  fun `scenario A and G full offline SAF URI import workflow with error recovery and EN FA RTL verification`() {
    runBlocking { prefs.setHasSeenWelcome(true) }
    Robolectric.setupContentProvider(Phase03SafContentProvider::class.java, Phase03SafContentProvider.AUTHORITY)
    val (sessionVm, workspaceVm) = createViewModels()
    mountAppRoot(sessionVm, workspaceVm)

    // Clean initial state: 0 courses, 0% progress, empty dashboard state
    assertTrue(workspaceVm.uiState.value.courses.isEmpty())
    assertEquals(0, workspaceVm.uiState.value.dashboardMetrics.overallProgressPercent)
    composeRule.onNodeWithTag("dashboard_continue_empty_card").assertIsDisplayed()

    // Navigate to Learning Path & verify empty curriculum state
    composeRule.onNodeWithTag("nav_learning_path").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("learning_path_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("learning_path_screen").performScrollToNode(hasTestTag("learning_path_import_btn"))
    composeRule.onNodeWithTag("learning_path_import_btn").assertIsDisplayed()

    // Navigate Settings -> Content Management -> Import JSON Package
    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("settings_content_row").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("settings_content_row").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_open_json_import_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("content_open_json_import_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_screen").fetchSemanticsNodes().isNotEmpty()
    }

    // 1. Trigger missing SAF URI -> verify Persian localized error code label & recovery reset
    sessionVm.switchLanguage(AppLanguage.PERSIAN)
    workspaceVm.onJsonFileSelected(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/missing_pkg.json"))
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.FileReadError
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_read_error_card"))
    composeRule.onNodeWithText(
      text = PersianFAdminStrings.safReadErrorCodeLabel(SafReadErrorCode.FILE_NOT_FOUND.name),
      substring = true,
    ).assertIsDisplayed()

    // Choose Another File resets flow cleanly to Idle
    composeRule.onNodeWithTag("json_import_reset_btn").performClick()
    composeRule.waitForIdle()
    assertEquals(JsonImportStage.Idle, workspaceVm.jsonImportState.value.stage)

    // 2. Select valid package through real ContentProvider SAF URI
    sessionVm.switchLanguage(AppLanguage.ENGLISH)
    val v1Json = buildPhase03PackageJson(versionCode = 1, versionName = "1.0.0")
    Phase03SafContentProvider.entries["/curriculum_v1.json"] = Phase03SafEntry(
      displayName = "curriculum_v1.json",
      mimeType = "application/json",
      bytes = v1Json.toByteArray(Charsets.UTF_8),
    )
    workspaceVm.onJsonFileSelected(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/curriculum_v1.json"))
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.isImportAllowed == true
    }

    // DB remains empty prior to confirmation & cancel dialog leaves DB empty
    assertTrue(workspaceVm.uiState.value.courses.isEmpty())
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsEnabled().performClick()
    composeRule.onNodeWithTag("json_import_dialog_cancel_btn").performClick()
    composeRule.waitForIdle()
    assertTrue(workspaceVm.uiState.value.courses.isEmpty())

    // Confirm atomic installation
    composeRule.onNodeWithTag("json_import_confirm_btn").performClick()
    composeRule.onNodeWithTag("json_import_dialog_confirm_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_success_card").fetchSemanticsNodes().isNotEmpty()
    }

    // Inspect Courses -> Learning Path -> Open Lesson 1 in Reader in EN & FA RTL
    composeRule.onNodeWithTag("json_import_inspect_courses_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("course_card_p3_course_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("course_card_p3_course_1").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_learning_path").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("path_expand_level_p3_lvl_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("path_expand_level_p3_lvl_1").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("path_expand_module_p3_mod_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("path_expand_module_p3_mod_1").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("path_expand_chapter_p3_ch_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("path_expand_chapter_p3_ch_1").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("path_lesson_row_p3_ls_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("path_lesson_row_p3_ls_1").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_overview_header").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_overview_screen").performScrollToNode(hasTestTag("lesson_overview_start_reading_btn"))
    composeRule.onNodeWithTag("lesson_overview_start_reading_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_content_list").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasText("Review native Accounts Center sessions and authenticator recovery codes."))
    composeRule.onNodeWithText("Review native Accounts Center sessions and authenticator recovery codes.").assertIsDisplayed()

    // Verify Persian RTL content rendering in reader without re-importing
    sessionVm.switchLanguage(AppLanguage.PERSIAN)
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasText("نشست‌های فعال و کدهای بازیابی را در مرکز اکانت بررسی کنید.")).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasText("نشست‌های فعال و کدهای بازیابی را در مرکز اکانت بررسی کنید."))
    composeRule.onNodeWithText("نشست‌های فعال و کدهای بازیابی را در مرکز اکانت بررسی کنید.").assertIsDisplayed()
  }

  @Test
  fun `scenario B and E rapid reselection importing guard and second distinct package preserve active session and learner records`() = runBlocking {
    val pkgAlpha = buildPhase03PackageJson(
      packageId = "pkg_alpha",
      packageKey = "fadmin.alpha",
      prefix = "alpha",
      courseTitle = "Alpha Governance",
      courseTitleFa = "دوره آلفا",
    )
    val pkgBeta = buildPhase03PackageJson(
      packageId = "pkg_beta",
      packageKey = "fadmin.beta",
      prefix = "beta",
      courseTitle = "Beta Analytics",
      courseTitleFa = "دوره بتا",
    )

    // 1. Install Alpha & populate learner progress, bookmark, note, today plan, reminder, config, prefs & active assessment session
    assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(pkgAlpha)) is PackageImportExecutionResult.Succeeded)
    assertTrue(assessmentRepo.startOrResumeAssessment("alpha_as_ls1") is AssessmentStartOutcome.Ready)
    assertTrue(assessmentRepo.selectAnswer("alpha_as_ls1", "alpha_qset_q_1", "alpha_qset_q_1_opt_a"))
    learningRepo.recordReadingProgress("alpha_ls_1", 1, "alpha_blk_ls1_2", 120, 2, reachedEnd = true, additionalTimeSpentSeconds = 120)
    learningRepo.completeLesson("alpha_ls_1", confirmed = true)
    assertTrue(learningRepo.recordReadingProgress("alpha_ls_2", 0, "alpha_blk_ls2_1", 140, 1, reachedEnd = false, additionalTimeSpentSeconds = 90))
    learningRepo.setBookmarked("alpha_ls_2", true)
    learningRepo.addLessonNote("alpha_ls_2", "Personal bio audit note")
    val today = TimeUnit.MILLISECONDS.toDays(fakeClockMillis)
    database.learnerProgressDao().upsertDailyPlan(
      DailyLearningPlanEntity(
        dateEpochDay = today,
        targetMinutes = 45,
        completedMinutes = 15,
        targetLessons = 2,
        completedLessons = 0,
        streakDays = 3,
        updatedAt = fakeClockMillis,
      ),
    )
    database.learnerProgressDao().insertReminder(
      ReminderEntity(title = "Daily Admin Review", hourOfDay = 9, minuteOfHour = 15, daysMask = 127, isEnabled = true, createdAt = fakeClockMillis, updatedAt = fakeClockMillis),
    )
    database.learnerProgressDao().upsertLocalLearnerConfig(
      LocalLearnerConfigEntity(dailyTargetMinutes = 45, currentLevelId = "alpha_lvl_1", preferredLanguage = "fa", updatedAt = fakeClockMillis),
    )
    prefs.setAppLanguage(AppLanguage.PERSIAN)
    prefs.updateStudyPreferences(StudyPreferences(compactStudyMode = true, showLearningTips = false, autoStartDailyCheckIn = false))

    val (_, workspaceVm) = createViewModels()

    // 2. Rapid re-selection cancels stale validation job cleanly and lands on Beta
    workspaceVm.onRawJsonPreviewForTest(pkgAlpha, "stale_alpha.json")
    workspaceVm.onRawJsonPreviewForTest(pkgBeta, "fresh_beta.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.packageId == "pkg_beta"
    }

    // 3. Guard while Importing: re-selection / reset / duplicate confirm calls do not corrupt active import
    workspaceVm.confirmAndImportSelectedPackage()
    assertTrue(workspaceVm.jsonImportState.value.stage is JsonImportStage.Importing)
    workspaceVm.onRawJsonPreviewForTest(pkgAlpha, "ignored_during_import.json")
    workspaceVm.onJsonFileSelected(Uri.parse("content://ignored/while_importing.json"))
    workspaceVm.resetJsonImportFlow()
    workspaceVm.confirmAndImportSelectedPackage()
    assertTrue(workspaceVm.jsonImportState.value.stage is JsonImportStage.Importing)

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.ImportSucceeded
    }

    // 4. Both courses exist AND all Alpha learner records + unsubmitted assessment session survived 100%
    assertEquals(2, database.curriculumDao().getPublishedCoursesOnce().size)
    val activeSession = database.learnerProgressDao().getActiveAssessmentSessionOnce("alpha_as_ls1")
    assertNotNull(activeSession)
    assertTrue(activeSession!!.selectedAnswersJson.contains("alpha_qset_q_1_opt_a"))
    assertEquals(140, database.learnerProgressDao().getLessonProgressOnce("alpha_ls_2")?.lastScrollOffset)
    assertEquals(listOf("alpha_ls_2"), database.learnerProgressDao().observeAllBookmarks().first().map { it.lessonId })
    assertEquals("Personal bio audit note", database.learnerProgressDao().observeNotesForLesson("alpha_ls_2").first().first().noteText)
    assertEquals(45, database.learnerProgressDao().observeDailyPlanForDay(today).first()?.targetMinutes)
    assertEquals(1, database.learnerProgressDao().observeReminders().first().size)
    assertEquals(AppLanguage.PERSIAN, prefs.appPreferences.first().appLanguage)
  }

  @Test
  fun `scenario C no-change bump skips spurious revisions and deprecated bookmarked lesson shows archive UI in EN and FA RTL`() {
    runBlocking {
      prefs.setHasSeenWelcome(true)
      val v1Json = buildPhase03PackageJson(versionCode = 1, versionName = "1.0.0", includeLesson2 = true)
      assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

      // 1. Compatible no-change bump (v1 -> v2) updates version metadata with 0 diff mutations and 0 revision rows
      val v2SameContent = buildPhase03PackageJson(versionCode = 2, versionName = "2.0.0", changelog = "Metadata bump only", includeLesson2 = true)
      val v2Report = contentRepo.validateJsonContent(v2SameContent)
      assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, v2Report.compatibilityStatus)
      val diff = v2Report.diffResult!!
      assertEquals(0, diff.newCount)
      assertEquals(0, diff.modifiedCount)
      assertEquals(0, diff.removedCount)
      assertEquals(0, diff.deprecatedCount)
      assertTrue(diff.unchangedCount > 0)
      assertTrue(contentRepo.importValidatedPackage(v2Report) is PackageImportExecutionResult.Succeeded)
      assertEquals(2, database.contentManagementDao().getContentPackageByIdOnce("pkg_p3_main")?.installedVersionCode)
      assertTrue(contentRepo.observeRevisionsForPackage("pkg_p3_main").first().isEmpty())

      // 2. Bookmark uncompleted lesson p3_ls_2 + add personal note
      learningRepo.recordReadingProgress("p3_ls_2", 0, "p3_blk_ls2_1", 50, 1, reachedEnd = false, additionalTimeSpentSeconds = 40)
      learningRepo.setBookmarked("p3_ls_2", true)
      learningRepo.addLessonNote("p3_ls_2", "Keep bio headline under 80 chars")
    }

    val (sessionVm, workspaceVm) = createViewModels()
    mountAppRoot(sessionVm, workspaceVm)

    // 3. Apply v3 omitting p3_ls_2 (REMOVED -> safe non-destructive deprecation) through Compose UI
    val v3OmitLesson2 = buildPhase03PackageJson(
      versionCode = 3,
      versionName = "3.0.0",
      changelog = "Archived Bio lesson and added Insights Funnel",
      includeLesson2 = false,
      includeLesson3 = true,
    )
    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("settings_content_row").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("settings_content_row").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_open_json_import_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("content_open_json_import_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_screen").fetchSemanticsNodes().isNotEmpty()
    }

    workspaceVm.onRawJsonPreviewForTest(v3OmitLesson2, "v3_archive_ls2.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.compatibilityStatus ==
        ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").performClick()
    composeRule.onNodeWithTag("json_import_dialog_confirm_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_success_card").fetchSemanticsNodes().isNotEmpty()
    }

    // Check Persian localized version history & revision labels on Content Management
    sessionVm.switchLanguage(AppLanguage.PERSIAN)
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_management_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("content_management_screen").performScrollToNode(hasTestTag("content_revisions_section"))
    assertTrue(
      composeRule.onAllNodes(
        hasText(PersianFAdminStrings.jsonImportDiffChangeLabel("REMOVED"), substring = true),
      ).fetchSemanticsNodes().isNotEmpty(),
    )

    // 4. Switch to English -> back to Settings top-level tab -> navigate to Progress -> verify Archived badge
    sessionVm.switchLanguage(AppLanguage.ENGLISH)
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("nav_progress").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("nav_progress").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("learning_progress_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("learning_progress_screen").performScrollToNode(hasTestTag("progress_bookmarks_list"))
    composeRule.onNodeWithTag("progress_bookmark_card_p3_ls_2").performScrollTo()
    composeRule.onNodeWithTag("bookmark_archived_badge_p3_ls_2", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("progress_bookmark_card_p3_ls_2").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_archived_banner").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_reader_archived_pill").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_archived_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasTestTag("lesson_notes_preview_card"))
    composeRule.onNodeWithText("Keep bio headline under 80 chars").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasTestTag("lesson_complete_btn"))
    composeRule.onNodeWithTag("lesson_complete_btn").assertIsNotEnabled()
    composeRule.onNodeWithText(EnglishFAdminStrings.archivedLessonCompletionNote).assertIsDisplayed()
  }

  @Test
  fun `scenario D historical assessment attempt UI review remains exact v1 while retake uses v2 scoring and options`() {
    val v1AttemptId = runBlocking {
      prefs.setHasSeenWelcome(true)
      val v1Json = buildPhase03PackageJson(versionCode = 1, versionName = "1.0.0", passingScorePercent = 70, assessmentVersion = 1)
      assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

      // Submit Attempt #1 on v1 (100% score using v1 keys)
      assertTrue(assessmentRepo.startOrResumeAssessment("p3_as_ls1") is AssessmentStartOutcome.Ready)
      for (i in 1..20) {
        assessmentRepo.selectAnswer("p3_as_ls1", "p3_qset_q_$i", "p3_qset_q_${i}_opt_a")
      }
      val outcome1 = assessmentRepo.submitAssessment("p3_as_ls1") as AssessmentSubmitOutcome.Submitted
      assertEquals(100, (assessmentRepo.observeAttemptResult(outcome1.attemptId).first { it is AssessmentAttemptDetailState.Success } as AssessmentAttemptDetailState.Success).data.attempt.scorePercent)

      // Apply v2 updating Q1 prompt & swapping Q1 correct answer (opt_a -> opt_b), omitting Q2, adding Q21, raising passing threshold to 80%
      fakeClockMillis += 10_000L
      val v2Json = buildPhase03PackageJson(
        versionCode = 2,
        versionName = "2.0.0",
        changelog = "Revised assessment rules & passing score 80%",
        modifyQ1 = true,
        omitQ2 = true,
        appendQuestionId = "p3_qset_q_21",
        passingScorePercent = 80,
        assessmentVersion = 2,
      )
      assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v2Json)) is PackageImportExecutionResult.Succeeded)

      // Take Retake (Attempt #2) on v2: get 15/20 right (75%) -> fails new 80% threshold while Attempt #1 stays 100% Passed!
      assertTrue(assessmentRepo.startOrResumeAssessment("p3_as_ls1") is AssessmentStartOutcome.Ready)
      val detailV2 = (assessmentRepo.observeAssessmentDetail("p3_as_ls1").first { it is AssessmentDetailState.Success } as AssessmentDetailState.Success).data
      val v2Questions = detailV2.activeSessionState!!.orderedQuestions
      assertEquals(20, v2Questions.size)
      v2Questions.forEachIndexed { idx, pq ->
        val chooseCorrect = idx < 15
        val optId = if (chooseCorrect) pq.correctOptionId else pq.orderedOptions.first { it.optionId != pq.correctOptionId }.optionId
        assessmentRepo.selectAnswer("p3_as_ls1", pq.question.questionId, optId)
      }
      val outcome2 = assessmentRepo.submitAssessment("p3_as_ls1") as AssessmentSubmitOutcome.Submitted
      val att2Detail = (assessmentRepo.observeAttemptResult(outcome2.attemptId).first { it is AssessmentAttemptDetailState.Success } as AssessmentAttemptDetailState.Success).data
      assertEquals(75, att2Detail.attempt.scorePercent)
      assertEquals(false, att2Detail.attempt.passed)

      val postRetakeCatalog = (assessmentRepo.observeAssessmentDetail("p3_as_ls1").first { it is AssessmentDetailState.Success } as AssessmentDetailState.Success).data
      assertEquals(2, postRetakeCatalog.attempts.size)
      outcome1.attemptId
    }

    // Mount Compose UI -> open Attempt #1 from Dashboard Recent Assessment Results & inspect immutable v1 snapshots
    val (sessionVm, workspaceVm) = createViewModels()
    mountAppRoot(sessionVm, workspaceVm)

    composeRule.onNodeWithTag("dashboard_screen").performScrollToNode(hasTestTag("dashboard_attempt_card_$v1AttemptId"))
    composeRule.onNodeWithTag("dashboard_attempt_card_$v1AttemptId").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("assessment_result_score_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("100%").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_result_pass_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("assessment_result_screen").performScrollToNode(hasTestTag("assessment_review_question_0"))
    composeRule.onNodeWithText("V1 Baseline Prompt 1: Instagram account operations standard check").assertIsDisplayed()
    composeRule.onNodeWithText("V1 Correct Native Method A", substring = true).assertIsDisplayed()
  }

  @Test
  fun `scenario E and F rejects structural conflicts unsafe bodyTextFa parser traversal and SAF edge cases`() = runBlocking {
    val v1Json = buildPhase03PackageJson(versionCode = 1, versionName = "1.0.0")
    assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

    // 1. Structural assessment binding conflict (e.g. changing assessmentType or reparenting option) blocked cleanly
    val conflictingTypeJson = buildPhase03PackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      assessmentType = "chapter_exam",
    )
    val typeConflictReport = contentRepo.validateJsonContent(conflictingTypeJson)
    assertFalse(typeConflictReport.isImportAllowed)

    val reparentOptionJson = buildPhase03PackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      overrideQ1OptionIdConflict = "p3_qset_q_3_opt_a",
    )
    val optionConflictReport = contentRepo.validateJsonContent(reparentOptionJson)
    assertFalse(optionConflictReport.isImportAllowed)

    // 2. Validator rejects unsafe external URL / traversal inside Persian image block (bodyTextFa)
    val validator = ContentPackageValidator()
    val unsafeFaImagePkg = buildPhase03PackageJson(
      packageId = "pkg_unsafe_img",
      packageKey = "fadmin.unsafe.img",
      prefix = "uimg",
      extraBlockJson = """
        ,{
          "contentId": "uimg_blk_bad",
          "blockType": "image",
          "bodyText": "assets/diagrams/safe_diagram.png",
          "bodyTextFa": "https://remote-tracker.invalid/secret.png",
          "sortOrder": 3
        }
      """.trimIndent(),
    )
    val unsafeImgReport = validator.validateRawJson(unsafeFaImagePkg, null, com.example.domain.contentimport.ExistingDatabaseImportContext())
    assertEquals(PackageValidationVerdict.INVALID, unsafeImgReport.verdict)
    assertTrue(unsafeImgReport.errorDiagnostics.any { it.code == "UNSAFE_ASSET_REFERENCE" })

    // 3. LessonContentBlockParser runtime defense rejects prohibited schemes & path traversal on image blocks
    listOf(
      "https://example.com/a.png",
      "http://example.com/a.png",
      "file:///etc/passwd",
      "content://media/external/images/1",
      "javascript:alert(1)",
      "data:image/png;base64,AAA",
      "../escape/diagram.png",
      "diagrams\\win.png",
      "/abs/root/diagram.png",
    ).forEach { dangerousPath ->
      val parsed = LessonContentBlockParser.parseSingleBlock(
        LessonContentEntity(
          contentId = "blk_sec",
          lessonId = "ls_sec",
          blockType = "image",
          bodyText = dangerousPath,
          bodyTextFa = dangerousPath,
          metadataJson = "{}",
          sortOrder = 1,
        ),
        language = AppLanguage.ENGLISH,
      )
      assertTrue("Expected Malformed for $dangerousPath", parsed is ParsedLessonBlock.Malformed)
    }

    // 4. SAF boundary matrix over real ContentProvider URIs
    Robolectric.setupContentProvider(Phase03SafContentProvider::class.java, Phase03SafContentProvider.AUTHORITY)
    Phase03SafContentProvider.entries["/bad.zip"] = Phase03SafEntry("bad.zip", "application/zip", "{}".toByteArray())
    Phase03SafContentProvider.entries["/empty.json"] = Phase03SafEntry("empty.json", "application/json", ByteArray(0))
    Phase03SafContentProvider.entries["/bad_utf8.json"] = Phase03SafEntry("bad_utf8.json", "application/json", byteArrayOf(0x7B, 0xFF.toByte(), 0x7D))
    Phase03SafContentProvider.entries["/big.json"] = Phase03SafEntry("big.json", "application/json", "a".repeat(256).toByteArray())
    Phase03SafContentProvider.entries["/corrupt.json"] = Phase03SafEntry("corrupt.json", "application/json", "{not_json".toByteArray())

    assertEquals(SafReadErrorCode.UNSUPPORTED_FILE_TYPE, (safReader.readJsonFile(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/bad.zip")) as SafReadResult.Failure).errorCode)
    assertEquals(SafReadErrorCode.EMPTY_FILE, (safReader.readJsonFile(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/empty.json")) as SafReadResult.Failure).errorCode)
    assertEquals(SafReadErrorCode.INVALID_UTF8, (safReader.readJsonFile(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/bad_utf8.json")) as SafReadResult.Failure).errorCode)
    assertEquals(SafReadErrorCode.FILE_TOO_LARGE, (safReader.readJsonFile(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/big.json"), maxBytes = 64L) as SafReadResult.Failure).errorCode)

    val corruptRead = safReader.readJsonFile(Uri.parse("content://${Phase03SafContentProvider.AUTHORITY}/corrupt.json")) as SafReadResult.Success
    val corruptReport = contentRepo.validateJsonContent(corruptRead.metadata.rawJson, corruptRead.metadata)
    assertTrue(corruptReport.errorDiagnostics.any { it.code == "MALFORMED_JSON" })
  }

  @Test
  fun `chained v3 to v7 non-destructive Room migration preserves learner data and completes post-migration package update`() = runBlocking {
    val dbFile = tempFolder.newFile("fadmin_v3_to_v7.db")
    dbFile.delete()

    val v3SchemaJson = Json.parseToJsonElement(findSchemaFile(3).readText()).jsonObject
    val entities = v3SchemaJson["database"]!!.jsonObject["entities"]!!.jsonArray

    val callback = object : SupportSQLiteOpenHelper.Callback(3) {
      override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys=OFF;")
        entities.forEach { elem ->
          val obj = elem.jsonObject
          val table = obj["tableName"]!!.jsonPrimitive.content
          val sql = obj["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table)
          db.execSQL(sql)
          obj["indices"]?.jsonArray?.forEach { idx ->
            db.execSQL(idx.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
          }
        }
        db.execSQL("PRAGMA foreign_keys=ON;")

        // Seed realistic v3 single-learner & curriculum records using explicit columns
        db.execSQL(
          """
          INSERT INTO content_packages (package_id, package_key, title, description, schema_version, installed_version_code, installed_version_name, checksum_sha256, is_active, installed_at, updated_at)
          VALUES ('pkg_p3_main', 'fadmin.p3.main', 'Instagram Governance Track', 'v3 migrated', 1, 1, '1.0.0', 'sha_v3', 1, 1000, 1000)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO courses (course_id, package_id, title, title_fa, subtitle, subtitle_fa, target_account_types, icon_key, sort_order, is_published)
          VALUES ('p3_course_1', 'pkg_p3_main', 'Instagram Governance Track', 'مسیر حاکمیت اینستاگرام', 'Sub', '', 'business', 'school', 1, 1)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO course_levels (level_id, course_id, level_number, title, title_fa, description, description_fa, sort_order, is_active)
          VALUES ('p3_lvl_1', 'p3_course_1', 1, 'Level 1', 'سطح ۱', '', '', 1, 1)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO modules (module_id, level_id, title, title_fa, summary, summary_fa, sort_order, is_active)
          VALUES ('p3_mod_1', 'p3_lvl_1', 'Security Core', 'هسته امنیت', '', '', 1, 1)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO chapters (chapter_id, module_id, title, title_fa, summary, summary_fa, sort_order, is_active)
          VALUES ('p3_ch_1', 'p3_mod_1', 'Account Controls', 'کنترل‌های اکانت', '', '', 1, 1)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO lessons (lesson_id, chapter_id, title, title_fa, summary, summary_fa, estimated_minutes, difficulty, sort_order, is_active)
          VALUES ('p3_ls_1', 'p3_ch_1', 'Account Security Audit', 'ممیزی امنیت اکانت', '', '', 10, 'beginner', 1, 1)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO lesson_progress (lesson_id, status, completion_percent, time_spent_seconds, last_accessed_at, completed_at)
          VALUES ('p3_ls_1', 'completed', 100, 360, 5000, 5000)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO assessments (assessment_id, course_id, level_id, chapter_id, title, title_fa, passing_score_percent, time_limit_minutes, sort_order)
          VALUES ('p3_ch1_exam', 'p3_course_1', 'p3_lvl_1', 'p3_ch_1', 'Chapter 1 Exam', 'آزمون فصل اول', 75, NULL, 2)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO questions (question_id, assessment_id, prompt, prompt_fa, question_type, explanation, points, sort_order)
          VALUES ('p3_cexam_q_1', 'p3_ch1_exam', 'Original v3 Prompt', '', 'single_choice', 'Original v3 Explanation', 1, 1)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO answer_options (option_id, question_id, label, label_fa, is_correct, sort_order)
          VALUES ('p3_cexam_q_1_opt_a', 'p3_cexam_q_1', 'Original v3 Opt A', '', 1, 1),
                 ('p3_cexam_q_1_opt_b', 'p3_cexam_q_1', 'Original v3 Opt B', '', 0, 2)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO assessment_attempts (attempt_id, assessment_id, score_percent, correct_count, total_questions, passed, started_at, completed_at)
          VALUES (7, 'p3_ch1_exam', 100, 1, 1, 1, 4000, 4500)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO daily_learning_plans (plan_id, date_epoch_day, target_minutes, completed_minutes, target_lessons, completed_lessons, streak_days, updated_at)
          VALUES (1, 20100, 30, 15, 1, 1, 2, 5000)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO reminders (reminder_id, title, hour_of_day, minute_of_hour, days_mask, is_enabled, created_at, updated_at)
          VALUES (2, 'Study Reminder v3', 18, 0, 127, 1, 3000, 3000)
          """.trimIndent(),
        )
        db.execSQL(
          """
          INSERT INTO local_learner_config (id, daily_target_minutes, current_level_id, preferred_language, updated_at)
          VALUES (1, 30, 'p3_lvl_1', 'fa', 5000)
          """.trimIndent(),
        )
      }

      override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    val helper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(callback)
        .build(),
    )
    helper.writableDatabase.close()
    helper.close()

    val migratedDb = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.absolutePath)
      .addMigrations(*FAdminDatabase.MIGRATIONS)
      .allowMainThreadQueries()
      .build()

    try {
      // Trigger Room open/migration first via DAO reads, then assert schema version & preserved records
      assertEquals("completed", migratedDb.learnerProgressDao().getLessonProgressOnce("p3_ls_1")?.status)
      assertEquals(1, migratedDb.learnerProgressDao().observeAttemptsForAssessment("p3_ch1_exam").first().size)
      assertEquals(30, migratedDb.learnerProgressDao().observeLocalLearnerConfig().first()?.dailyTargetMinutes)
      assertEquals(1, migratedDb.learnerProgressDao().observeReminders().first().size)

      SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
        assertEquals(FAdminDatabase.SCHEMA_VERSION, sqlite.version)
      }

      // Execute a post-migration v2 package update on the migrated database
      val migratedRepo = ContentPackageRepository(
        contentManagementDao = migratedDb.contentManagementDao(),
        curriculumDao = migratedDb.curriculumDao(),
        database = migratedDb,
        safJsonFileReader = safReader,
        clockMillis = { fakeClockMillis },
        learnerProgressDao = migratedDb.learnerProgressDao(),
      )
      val migratedAssessmentRepo = AssessmentRepository(
        curriculumDao = migratedDb.curriculumDao(),
        learnerProgressDao = migratedDb.learnerProgressDao(),
        database = migratedDb,
        clockMillis = { fakeClockMillis },
      )
      val v2AfterMigJson = buildPhase03PackageJson(
        versionCode = 2,
        versionName = "2.0.0",
        changelog = "Post-migration v3->v7 update",
        modifyQ1 = true,
        includeLesson3 = true,
        assessmentVersion = 2,
        chapterExamId = "p3_ch1_exam",
      )
      val v2Report = migratedRepo.validateJsonContent(v2AfterMigJson)
      assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, v2Report.compatibilityStatus)
      assertTrue(v2Report.isImportAllowed)
      assertTrue(migratedRepo.importValidatedPackage(v2Report) is PackageImportExecutionResult.Succeeded)

      // Pre-migration attempt 7 still renders its pre-update v3 prompt & score cleanly while live assessment advanced to v2
      val attempt7State = migratedAssessmentRepo.observeAttemptResult(7L)
        .first { it !is AssessmentAttemptDetailState.Loading } as AssessmentAttemptDetailState.Success
      assertEquals(100, attempt7State.data.attempt.scorePercent)
      assertEquals("Original v3 Prompt", attempt7State.data.questionReviews.first().question.prompt)
      assertEquals(2, migratedDb.contentManagementDao().getContentPackageByIdOnce("pkg_p3_main")?.installedVersionCode)
      assertNotNull(migratedDb.curriculumDao().getLessonByIdOnce("p3_ls_3"))
    } finally {
      migratedDb.close()
    }
  }
}

internal data class Phase03SafEntry(
  val displayName: String,
  val mimeType: String,
  val bytes: ByteArray,
)

class Phase03SafContentProvider : ContentProvider() {
  companion object {
    const val AUTHORITY = "com.example.phase03.saf"
    internal val entries = mutableMapOf<String, Phase03SafEntry>()
  }

  override fun onCreate(): Boolean = true

  override fun query(
    uri: Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?,
  ): Cursor? {
    val entry = entries[uri.path] ?: return null
    val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
    val cursor = MatrixCursor(cols)
    val row = Array<Any?>(cols.size) { idx ->
      when (cols[idx]) {
        OpenableColumns.DISPLAY_NAME -> entry.displayName
        OpenableColumns.SIZE -> entry.bytes.size.toLong()
        else -> null
      }
    }
    cursor.addRow(row)
    return cursor
  }

  override fun getType(uri: Uri): String? = entries[uri.path]?.mimeType

  override fun insert(uri: Uri, values: ContentValues?): Uri? = null

  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

  override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

  override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
    val entry = entries[uri.path] ?: throw FileNotFoundException("No SAF entry for ${uri.path}")
    val cacheDir = context?.cacheDir ?: throw FileNotFoundException("No cacheDir")
    val tempFile = File.createTempFile("p3_saf_", ".tmp", cacheDir).apply {
      writeBytes(entry.bytes)
      deleteOnExit()
    }
    return ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
  }
}
