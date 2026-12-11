package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.datastore.StudyPreferences
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.AssessmentSubmitOutcome
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.LessonCompletionOutcome
import com.example.data.repository.OfflineCurriculumRepository
import com.example.data.repository.PackageImportExecutionResult
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.DiffChangeType
import com.example.domain.contentimport.DiffEntityType
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafSelectedFileMetadata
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminPackageUpdateTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Application
  private lateinit var database: FAdminDatabase
  private lateinit var dsScope: CoroutineScope
  private lateinit var viewModelStore: ViewModelStore
  private lateinit var prefs: AppPreferencesDataStore
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var learningRepo: LearningRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository
  private lateinit var assessmentRepo: AssessmentRepository

  private var fakeClockMillis: Long = 1_780_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val dsFile = tempFolder.newFile("fadmin_pkg_update_prefs.preferences_pb")
    prefs = AppPreferencesDataStore(
      PreferenceDataStoreFactory.create(scope = dsScope) { dsFile },
    )
    contentRepo = ContentPackageRepository(
      contentManagementDao = database.contentManagementDao(),
      curriculumDao = database.curriculumDao(),
      database = database,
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
    viewModelStore.clear()
    dsScope.cancel()
    database.close()
  }

  // --- Helpers ---

  private fun sha256Of(rawJson: String): String =
    MessageDigest.getInstance("SHA-256")
      .digest(rawJson.toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }

  private fun buildQuestionsJson(
    questionPrefix: String,
    count: Int = 20,
    modifiedFirstQuestion: Boolean = false,
    omitQuestionIndex: Int? = null,
    appendExtraQuestionId: String? = null,
    reparentFirstQuestionToAssessment: String? = null,
    reparentFirstOptionToQuestion: String? = null,
  ): String {
    val difficulties = List(4) { "easy" } +
      List(6) { "medium" } +
      List(4) { "difficult" } +
      List(6) { "challenging" }
    val list = mutableListOf<String>()
    for (i in 1..count) {
      if (omitQuestionIndex != null && i == omitQuestionIndex) continue
      val qId = "${questionPrefix}_q_$i"
      val isFirst = i == 1
      val diff = difficulties.getOrElse(i - 1) { "medium" }
      val prompt = if (isFirst && modifiedFirstQuestion) {
        "Updated v2 question $i: Which Instagram Insights section measures Saves?"
      } else {
        "Question $i: How should an administrator handle Instagram governance step $i?"
      }
      val promptFa = if (isFirst && modifiedFirstQuestion) {
        "سوال ویرایش‌شده $i: کدام بخش آمار اینستاگرام ذخیره شدن پست را نشان می‌دهد؟"
      } else {
        "سوال $i: ادمین اینستاگرام چگونه باید گام مدیریتی $i را انجام دهد؟"
      }
      val explanation = if (isFirst && modifiedFirstQuestion) {
        "Updated v2 explanation: Saves appear inside Content Interactions."
      } else {
        "Use native Instagram Insights and Security Center step $i."
      }
      val explanationFa = if (isFirst && modifiedFirstQuestion) {
        "توضیح ویرایش‌شده: تعداد ذخیره‌ها در بخش تعاملات محتوا ثبت می‌شود."
      } else {
        "از آمار بومی اینستاگرام و مرکز امنیت برای گام $i استفاده کنید."
      }
      // Swap correct option on first question when modifiedFirstQuestion is true (A -> B)!
      val optACorrect = !(isFirst && modifiedFirstQuestion)
      val optBCorrect = isFirst && modifiedFirstQuestion
      val optALabel = if (isFirst && modifiedFirstQuestion) "Account Center Log (v2 old A)" else "Native Instagram Workflow A"
      val optBLabel = if (isFirst && modifiedFirstQuestion) "Insights -> Content Interactions -> Saves (v2)" else "Unverified Shortcut B"
      val optATargetId = if (isFirst && reparentFirstOptionToQuestion != null) "${questionPrefix}_q_1_opt_a" else "${qId}_opt_a"

      val qBody = """
        {
          "questionId": "$qId",
          "prompt": "$prompt",
          "promptFa": "$promptFa",
          "scenarioText": "Managing a real Instagram business profile workflow #$i.",
          "scenarioTextFa": "مدیریت جریان واقعی پیج تجاری شماره $i.",
          "questionType": "single_choice",
          "difficulty": "$diff",
          "explanation": "$explanation",
          "explanationFa": "$explanationFa",
          "points": 1,
          "sortOrder": $i,
          "options": [
            {"optionId": "$optATargetId", "label": "$optALabel", "labelFa": "گزینه اول $i", "isCorrect": $optACorrect, "sortOrder": 1},
            {"optionId": "${qId}_opt_b", "label": "$optBLabel", "labelFa": "گزینه دوم $i", "isCorrect": $optBCorrect, "sortOrder": 2},
            {"optionId": "${qId}_opt_c", "label": "Manual Screenshot Check C", "labelFa": "گزینه سوم $i", "isCorrect": false, "sortOrder": 3},
            {"optionId": "${qId}_opt_d", "label": "Ignore Metric D", "labelFa": "گزینه چهارم $i", "isCorrect": false, "sortOrder": 4}
          ]
        }
      """.trimIndent()
      list += qBody
    }

    if (appendExtraQuestionId != null) {
      val idx = omitQuestionIndex ?: (count + 1)
      list += """
        {
          "questionId": "$appendExtraQuestionId",
          "prompt": "Added v2 question: What does Reach measure inside Instagram Insights?",
          "promptFa": "سوال جدید نسخه ۲: معیار Reach در آمار اینستاگرام چیست؟",
          "scenarioText": "Analytics audit.",
          "scenarioTextFa": "بررسی آمار.",
          "questionType": "single_choice",
          "difficulty": "easy",
          "explanation": "Reach counts unique accounts that saw the content at least once.",
          "explanationFa": "معیار Reach تعداد اکانت‌های یکتایی است که محتوا را دیده‌اند.",
          "points": 1,
          "sortOrder": $idx,
          "options": [
            {"optionId": "${appendExtraQuestionId}_opt_a", "label": "Unique accounts reached", "labelFa": "اکانت‌های یکتای دیده‌شده", "isCorrect": true, "sortOrder": 1},
            {"optionId": "${appendExtraQuestionId}_opt_b", "label": "Total followers", "labelFa": "کل دنبال‌کنندگان", "isCorrect": false, "sortOrder": 2},
            {"optionId": "${appendExtraQuestionId}_opt_c", "label": "Profile avatar clicks only", "labelFa": "فقط کلیک روی تصویر پروفایل", "isCorrect": false, "sortOrder": 3},
            {"optionId": "${appendExtraQuestionId}_opt_d", "label": "Archived comments count", "labelFa": "تعداد نظرات آرشیوشده", "isCorrect": false, "sortOrder": 4}
          ]
        }
      """.trimIndent()
    }
    return list.joinToString(",\n")
  }

  private fun buildPackageJson(
    packageId: String = "pkg_ig_update",
    packageKey: String = "fadmin.ig.update",
    versionCode: Int = 1,
    versionName: String = "1.0.0",
    schemaVersion: Int = 1,
    minSupportedAppVersion: Int = 1,
    changelog: String = "Initial release",
    courseId: String = "course_upd_1",
    courseTitle: String = "Instagram Operations Mastery",
    courseTitleFa: String = "تسلط بر عملیات اینستاگرام",
    lesson1Title: String = "Account Security Basics",
    lesson1TitleFa: String = "مبانی امنیت اکانت",
    lesson1Block1Text: String = "Configure two-factor authentication cleanly in native Accounts Center.",
    lesson1ObjectiveText: String = "Secure every connected login channel",
    includeLesson2: Boolean = true,
    lesson2IsActive: Boolean = true,
    includeLesson3: Boolean = false,
    modifyAssessmentQ1: Boolean = false,
    omitAssessmentQ2: Boolean = false,
    extraQuestionId: String? = null,
    assessmentFeedbackMode: String = AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION.storageKey,
    assessmentTypeOverride: String = "lesson_assessment",
    overrideCourseIdConflict: String? = null,
    overrideLesson1IdConflict: String? = null,
  ): String {
    val lesson2Block = if (includeLesson2) {
      """
      ,{
        "lessonId": "ls_2",
        "title": "Bio & Identity Setup",
        "titleFa": "تنظیم بیو و هویت پیج",
        "summary": "Clear searchable bio setup",
        "summaryFa": "چیدمان استاندارد بیو",
        "estimatedMinutes": 10,
        "difficulty": "intermediate",
        "sortOrder": 2,
        "isActive": $lesson2IsActive,
        "objectives": [],
        "contentBlocks": [
          {
            "contentId": "blk_ls2_1",
            "blockType": "paragraph",
            "bodyText": "Keep your value proposition concise and clear for visitors.",
            "bodyTextFa": "ارزش پیشنهادی پیج را واضح و مختصر بنویسید.",
            "sortOrder": 1
          }
        ],
        "practicalExercises": []
      }
      """.trimIndent()
    } else ""

    val lesson3Block = if (includeLesson3) {
      """
      ,{
        "lessonId": "ls_3",
        "title": "Insights Retention Funnel",
        "titleFa": "قیف نگهداشت در آمار اینستاگرام",
        "summary": "Analyze Saves and Shares ratios accurately",
        "summaryFa": "تحلیل دقیق نسبت ذخیره و ارسال",
        "estimatedMinutes": 14,
        "difficulty": "advanced",
        "sortOrder": 3,
        "isActive": true,
        "objectives": [
          {
            "objectiveId": "obj_ls3_1",
            "statement": "Compare reach vs non-follower discovery weekly",
            "statementFa": "مقایسه هفتگی دسترسی با جذب غیرفالوور",
            "sortOrder": 1
          }
        ],
        "contentBlocks": [
          {
            "contentId": "blk_ls3_1",
            "blockType": "heading",
            "bodyText": "Weekly Retention Metrics",
            "bodyTextFa": "شاخص‌های هفتگی نگهداشت",
            "sortOrder": 1
          },
          {
            "contentId": "blk_ls3_2",
            "blockType": "paragraph",
            "bodyText": "Track Shares per 1,000 Reach using Instagram native Professional Dashboard.",
            "bodyTextFa": "نرخ اشتراک‌گذاری به ازای هر هزار بازدید را در داشبورد حرفه‌ای پیگیری کنید.",
            "sortOrder": 2
          }
        ],
        "practicalExercises": [
          {
            "exerciseId": "ex_ls3_1",
            "title": "Export 14-Day Insights Benchmark",
            "titleFa": "ثبت معیار ۱۴ روزه آمار",
            "instructions": "Open Professional Dashboard -> Account Insights -> Content You Shared.",
            "instructionsFa": "وارد داشبورد حرفه‌ای و بخش آمار محتوای منتشرشده شوید.",
            "checklist": ["Record top 3 Saves posts", "Record top 3 Shares Reels"],
            "sortOrder": 1
          }
        ]
      }
      """.trimIndent()
    } else ""

    val questionsJson = buildQuestionsJson(
      questionPrefix = "qset_ls1",
      count = 20,
      modifiedFirstQuestion = modifyAssessmentQ1,
      omitQuestionIndex = if (omitAssessmentQ2) 2 else null,
      appendExtraQuestionId = extraQuestionId,
    )

    val effectiveCourseId = overrideCourseIdConflict ?: courseId
    val effectiveLesson1Id = overrideLesson1IdConflict ?: "ls_1"

    return """
      {
        "schemaVersion": $schemaVersion,
        "packageId": "$packageId",
        "packageKey": "$packageKey",
        "versionCode": $versionCode,
        "versionName": "$versionName",
        "minSupportedAppVersion": $minSupportedAppVersion,
        "title": "$courseTitle Package",
        "titleFa": "$courseTitleFa",
        "description": "Offline Instagram admin training curriculum.",
        "descriptionFa": "بسته جامع مدیریت اکانت اینستاگرام.",
        "changelog": "$changelog",
        "courses": [
          {
            "courseId": "$effectiveCourseId",
            "title": "$courseTitle",
            "titleFa": "$courseTitleFa",
            "subtitle": "From basics to senior governance",
            "subtitleFa": "از مبانی تا مدیریت ارشد",
            "targetAccountTypes": ["business", "creator", "online_shop"],
            "iconKey": "school",
            "sortOrder": 1,
            "isPublished": true,
            "levels": [
              {
                "levelId": "lvl_1",
                "levelNumber": 1,
                "title": "Foundation",
                "titleFa": "سطح پایه",
                "description": "Security and governance basics",
                "descriptionFa": "مبانی امنیت و ساختار پیج",
                "sortOrder": 1,
                "isActive": true,
                "modules": [
                  {
                    "moduleId": "mod_1",
                    "title": "Security Core",
                    "titleFa": "هسته امنیت",
                    "summary": "Account access & insights setup",
                    "summaryFa": "دسترسی و تنظیمات آمار",
                    "sortOrder": 1,
                    "isActive": true,
                    "chapters": [
                      {
                        "chapterId": "ch_1",
                        "title": "Access & Protection",
                        "titleFa": "دسترسی و حفاظت",
                        "summary": "Core defense principles",
                        "summaryFa": "اصول پایه حفاظت",
                        "sortOrder": 1,
                        "isActive": true,
                        "lessons": [
                          {
                            "lessonId": "$effectiveLesson1Id",
                            "title": "$lesson1Title",
                            "titleFa": "$lesson1TitleFa",
                            "summary": "Master native security tools",
                            "summaryFa": "تسلط بر ابزارهای امنیت بومی",
                            "estimatedMinutes": 12,
                            "difficulty": "beginner",
                            "sortOrder": 1,
                            "isActive": true,
                            "objectives": [
                              {
                                "objectiveId": "obj_1",
                                "statement": "$lesson1ObjectiveText",
                                "statementFa": "ایمن‌سازی تمام روش‌های ورود",
                                "sortOrder": 1
                              }
                            ],
                            "contentBlocks": [
                              {
                                "contentId": "blk_ls1_1",
                                "blockType": "heading",
                                "bodyText": "$lesson1Title",
                                "bodyTextFa": "$lesson1TitleFa",
                                "sortOrder": 1
                              },
                              {
                                "contentId": "blk_ls1_2",
                                "blockType": "paragraph",
                                "bodyText": "$lesson1Block1Text",
                                "bodyTextFa": "احراز هویت دو مرحله‌ای را در مرکز اکانت فعال کنید.",
                                "sortOrder": 2
                              }
                            ],
                            "practicalExercises": [
                              {
                                "exerciseId": "ex_ls1_1",
                                "title": "Enable 2FA Checklist",
                                "titleFa": "چک‌لیست احراز هویت دو مرحله‌ای",
                                "instructions": "Verify authenticator app and backup codes.",
                                "instructionsFa": "اپلیکیشن احراز هویت و کدهای پشتیبان را بررسی کنید.",
                                "checklist": ["Enable Authenticator App"],
                                "sortOrder": 1
                              }
                            ],
                            "assessment": {
                              "assessmentId": "as_ls1",
                              "assessmentType": "$assessmentTypeOverride",
                              "title": "Security Mastery Check",
                              "titleFa": "ارزیابی امنیت اکانت",
                              "description": "20-question assessment covering lesson 1",
                              "descriptionFa": "آزمون ۲۰ سوالی درس اول",
                              "feedbackMode": "$assessmentFeedbackMode",
                              "allowQuestionRandomization": false,
                              "passingScorePercent": 70,
                              "isPassingThresholdApproved": true,
                              "assessmentVersion": 1,
                              "sortOrder": 1,
                              "isActive": true,
                              "questions": [
                                $questionsJson
                              ]
                            }
                          }
                          $lesson2Block
                          $lesson3Block
                        ]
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

  private fun findSchemaV6File(): File {
    val candidates = listOf(
      File("schemas/com.example.data.local.db.FAdminDatabase/6.json"),
      File("app/schemas/com.example.data.local.db.FAdminDatabase/6.json"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Unable to locate Room v6 schema JSON in ${File(".").absolutePath}")
  }

  // --- Tests ---

  @Test
  fun `version comparison handles all seven compatibility outcomes and blocks downgrades or checksum conflicts`() = runBlocking {
    val v1Json = buildPackageJson(versionCode = 1, versionName = "1.0.0")
    val v1Report = contentRepo.validateJsonContent(v1Json)
    assertEquals(ImportCompatibilityStatus.NEW_PACKAGE, v1Report.compatibilityStatus)
    assertTrue(v1Report.isImportAllowed)
    assertFalse(v1Report.isPackageUpdate)
    assertTrue(contentRepo.importValidatedPackage(v1Report) is PackageImportExecutionResult.Succeeded)

    // v2 compatible newer version (versionCode = 2)
    val v2Json = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      changelog = "Updated security module & added Insights lesson",
      lesson1Title = "Account Security Pro (v2)",
      includeLesson3 = true,
    )
    val v2Report = contentRepo.validateJsonContent(v2Json)
    assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, v2Report.compatibilityStatus)
    assertTrue(v2Report.isImportAllowed)
    assertTrue(v2Report.isPackageUpdate)
    assertEquals(1, v2Report.installedVersionCode)
    assertEquals("1.0.0", v2Report.installedVersionName)
    assertNotNull(v2Report.diffResult)
    assertTrue(contentRepo.importValidatedPackage(v2Report) is PackageImportExecutionResult.Succeeded)

    // 1. EXACT_DUPLICATE: exact same versionCode=2 & matching SHA-256
    val exactDupReport = contentRepo.validateJsonContent(v2Json)
    assertEquals(ImportCompatibilityStatus.EXACT_DUPLICATE, exactDupReport.compatibilityStatus)
    assertEquals(PackageValidationVerdict.INVALID, exactDupReport.verdict)
    assertFalse(exactDupReport.isImportAllowed)
    val exactDupExec = contentRepo.importValidatedPackage(exactDupReport)
    assertTrue(exactDupExec is PackageImportExecutionResult.Rejected)

    // 2. SAME_VERSION_CHECKSUM_CONFLICT: versionCode=2 with altered content (different SHA-256)
    val v2TamperedJson = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      changelog = "Tampered same version",
      lesson1Title = "Tampered Lesson Title",
      includeLesson3 = true,
    )
    val checksumConflictReport = contentRepo.validateJsonContent(v2TamperedJson)
    assertEquals(ImportCompatibilityStatus.SAME_VERSION_CHECKSUM_CONFLICT, checksumConflictReport.compatibilityStatus)
    assertEquals(PackageValidationVerdict.INVALID, checksumConflictReport.verdict)
    assertFalse(checksumConflictReport.isImportAllowed)
    assertTrue(checksumConflictReport.errorDiagnostics.any { it.code == "SAME_VERSION_CHECKSUM_CONFLICT" })

    // 3. OLDER_VERSION_REJECTED: versionCode=1 < installedVersionCode=2
    val downgradeReport = contentRepo.validateJsonContent(v1Json)
    assertEquals(ImportCompatibilityStatus.OLDER_VERSION_REJECTED, downgradeReport.compatibilityStatus)
    assertEquals(PackageValidationVerdict.INVALID, downgradeReport.verdict)
    assertFalse(downgradeReport.isImportAllowed)
    assertTrue(downgradeReport.errorDiagnostics.any { it.code == "OLDER_VERSION_REJECTED" })

    // 4. INCOMPATIBLE_PACKAGE: differing packageKey for same packageId & unsupported app version
    val keyMismatchReport = contentRepo.validateJsonContent(
      buildPackageJson(packageKey = "fadmin.other.key", versionCode = 3, versionName = "3.0.0"),
    )
    assertEquals(ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE, keyMismatchReport.compatibilityStatus)
    assertFalse(keyMismatchReport.isImportAllowed)
    assertTrue(keyMismatchReport.errorDiagnostics.any { it.code == "PACKAGE_KEY_CONFLICT" })

    val minAppUnsupportedReport = contentRepo.validateJsonContent(
      buildPackageJson(versionCode = 3, versionName = "3.0.0", minSupportedAppVersion = 99),
    )
    assertEquals(ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE, minAppUnsupportedReport.compatibilityStatus)
    assertFalse(minAppUnsupportedReport.isImportAllowed)

    // 5. UPDATE_WITH_BLOCKING_CONFLICTS: install another package owning "course_other", then try v3 update claiming it
    val otherPkgReport = contentRepo.validateJsonContent(
      buildPackageJson(
        packageId = "pkg_other",
        packageKey = "fadmin.other",
        courseId = "course_other",
      ).replace("\"lvl_1\"", "\"lvl_other\"")
        .replace("\"mod_1\"", "\"mod_other\"")
        .replace("\"ch_1\"", "\"ch_other\"")
        .replace("\"ls_1\"", "\"ls_other_1\"")
        .replace("\"ls_2\"", "\"ls_other_2\"")
        .replace("\"obj_1\"", "\"obj_other_1\"")
        .replace("\"blk_ls1_1\"", "\"blk_other_1\"")
        .replace("\"blk_ls1_2\"", "\"blk_other_2\"")
        .replace("\"blk_ls2_1\"", "\"blk_other_3\"")
        .replace("\"ex_ls1_1\"", "\"ex_other_1\"")
        .replace("\"as_ls1\"", "\"as_other\"")
        .replace("qset_ls1", "qset_other"),
    )
    assertEquals(ImportCompatibilityStatus.NEW_PACKAGE, otherPkgReport.compatibilityStatus)
    assertTrue(contentRepo.importValidatedPackage(otherPkgReport) is PackageImportExecutionResult.Succeeded)

    val blockingConflictV3Json = buildPackageJson(
      versionCode = 3,
      versionName = "3.0.0",
      overrideCourseIdConflict = "course_other",
    )
    val conflictReport = contentRepo.validateJsonContent(blockingConflictV3Json)
    assertEquals(ImportCompatibilityStatus.UPDATE_WITH_BLOCKING_CONFLICTS, conflictReport.compatibilityStatus)
    assertFalse(conflictReport.isImportAllowed)
    assertTrue(conflictReport.previewSummary.conflictCount >= 1)
    assertNotNull(conflictReport.diffResult)
    assertTrue(conflictReport.diffResult!!.hasBlockingConflicts)
  }

  @Test
  fun `deterministic diff engine classifies new modified unchanged removed deprecated and conflict deterministically and records revisions`() = runBlocking {
    val v1Json = buildPackageJson(
      versionCode = 1,
      versionName = "1.0.0",
      includeLesson2 = true,
      lesson2IsActive = true,
      includeLesson3 = false,
    )
    assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

    // v2:
    // - MODIFIED: ls_1 title + blk_ls1_2 + obj_1 + as_ls1 (prompt/option q1)
    // - UNCHANGED: course_upd_1, lvl_1, mod_1, ch_1, ex_ls1_1, unchanged questions 3..20
    // - REMOVED: qset_ls1_q_2 (omitted from v2)
    // - DEPRECATED: ls_2 (explicitly isActive = false in v2)
    // - NEW: ls_3 (+ obj_ls3_1, blk_ls3_1, blk_ls3_2, ex_ls3_1) & qset_ls1_q_21
    val v2Json = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      changelog = "Added Insights lesson, updated Q1, deprecated Bio lesson",
      lesson1Title = "Account Security Essentials (v2)",
      lesson1Block1Text = "Updated v2 guidance: verify backup codes in Accounts Center.",
      lesson1ObjectiveText = "Master native 2FA and active session auditing (v2)",
      includeLesson2 = true,
      lesson2IsActive = false,
      includeLesson3 = true,
      modifyAssessmentQ1 = true,
      omitAssessmentQ2 = true,
      extraQuestionId = "qset_ls1_q_21",
    )

    val reportA = contentRepo.validateJsonContent(v2Json)
    val reportB = contentRepo.validateJsonContent(v2Json)
    assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, reportA.compatibilityStatus)
    val diffA = reportA.diffResult!!
    val diffB = reportB.diffResult!!

    // Deterministic entry order & counts across repeated runs
    assertEquals(diffA.entries, diffB.entries)
    assertEquals(diffA.newCount, diffB.newCount)
    assertEquals(diffA.modifiedCount, diffB.modifiedCount)
    assertEquals(diffA.unchangedCount, diffB.unchangedCount)
    assertEquals(diffA.removedCount, diffB.removedCount)
    assertEquals(diffA.deprecatedCount, diffB.deprecatedCount)

    assertTrue(diffA.entries.any { it.entityType == DiffEntityType.LESSON && it.entityId == "ls_3" && it.changeType == DiffChangeType.NEW })
    assertTrue(diffA.entries.any { it.entityType == DiffEntityType.LESSON && it.entityId == "ls_1" && it.changeType == DiffChangeType.MODIFIED })
    assertTrue(diffA.entries.any { it.entityType == DiffEntityType.COURSE && it.entityId == "course_upd_1" && it.changeType == DiffChangeType.UNCHANGED })
    assertTrue(diffA.entries.any { it.entityType == DiffEntityType.LESSON && it.entityId == "ls_2" && it.changeType == DiffChangeType.DEPRECATED })
    assertTrue(diffA.entries.any { it.entityType == DiffEntityType.QUESTION && it.entityId == "qset_ls1_q_2" && it.changeType == DiffChangeType.REMOVED })

    val exec = contentRepo.importValidatedPackage(reportA)
    assertTrue(exec is PackageImportExecutionResult.Succeeded)
    val succeeded = exec as PackageImportExecutionResult.Succeeded
    assertTrue(succeeded.isPackageUpdate)
    assertEquals(1, succeeded.previousVersionCode)
    assertEquals("1.0.0", succeeded.previousVersionName)

    // Verify DB revision metadata & non-destructive deprecation
    val ls1 = database.curriculumDao().getLessonByIdOnce("ls_1")!!
    assertEquals(2, ls1.contentRevision)
    assertFalse(ls1.isDeprecated)
    assertTrue(ls1.isActive)

    val course = database.curriculumDao().getCourseByIdOnce("course_upd_1")!!
    assertEquals(1, course.contentRevision) // unchanged!

    val ls2 = database.curriculumDao().getLessonByIdOnce("ls_2")!!
    assertFalse(ls2.isActive)
    assertTrue(ls2.isDeprecated)
    assertEquals(2, ls2.deprecatedVersionCode)

    val q2 = database.curriculumDao().getAllQuestionsIncludingInactiveOnce("as_ls1").first {
      it.questionId == "qset_ls1_q_2"
    }
    assertFalse(q2.isActive)
    assertTrue(q2.isDeprecated)
    assertEquals(2, q2.deprecatedVersionCode)

    val ls3 = database.curriculumDao().getLessonByIdOnce("ls_3")!!
    assertEquals(1, ls3.contentRevision)
    assertTrue(ls3.isActive)
    assertFalse(ls3.isDeprecated)

    val revisions = contentRepo.observeRevisionsForPackage("pkg_ig_update").first()
    assertTrue(revisions.any { it.entityId == "ls_3" && it.changeType == "NEW" && it.previousVersionCode == 1 && it.versionCode == 2 })
    assertTrue(revisions.any { it.entityId == "ls_1" && it.changeType == "MODIFIED" })
    assertTrue(revisions.any { it.entityId == "ls_2" && it.changeType == "DEPRECATED" })
    assertTrue(revisions.any { it.entityId == "qset_ls1_q_2" && it.changeType == "REMOVED" })
  }

  @Test
  fun `atomic rollback on update failure leaves v1 package curriculum revisions and history intact`() = runBlocking {
    val v1Json = buildPackageJson(versionCode = 1, versionName = "1.0.0", lesson1Title = "Original v1 Title")
    assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

    val v2Json = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      lesson1Title = "Aborted v2 Title",
      includeLesson3 = true,
    )
    val v2Report = contentRepo.validateJsonContent(v2Json)
    assertTrue(v2Report.isImportAllowed)

    val result = contentRepo.importValidatedPackage(
      report = v2Report,
      beforeCommitTestHook = {
        throw IllegalStateException("Simulated power loss during v2 commit")
      },
    )
    assertTrue(result is PackageImportExecutionResult.Failed)

    val pkg = database.contentManagementDao().getContentPackageByIdOnce("pkg_ig_update")!!
    assertEquals(1, pkg.installedVersionCode)
    assertEquals("1.0.0", pkg.installedVersionName)
    assertEquals(sha256Of(v1Json), pkg.checksumSha256)

    val ls1 = database.curriculumDao().getLessonByIdOnce("ls_1")!!
    assertEquals("Original v1 Title", ls1.title)
    assertEquals(1, ls1.contentRevision)
    assertNull(database.curriculumDao().getLessonByIdOnce("ls_3"))
    assertTrue(contentRepo.observeRevisionsForPackage("pkg_ig_update").first().isEmpty())

    val history = contentRepo.observeImportHistory().first()
    assertTrue(history.any { it.status == ContentPackageContract.STATUS_FAILED && it.errorDetail?.contains("Simulated power loss") == true })
  }

  @Test
  fun `package update preserves all learner records and deprecated lessons remain accessible via archive history and bookmarks`() = runBlocking {
    val v1Json = buildPackageJson(versionCode = 1, versionName = "1.0.0", includeLesson2 = true)
    assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

    // Learner completes ls_1, checks ex_ls1_1, reads ls_2 partway, bookmarks ls_2, adds note on ls_2, sets plan/reminder/config/prefs
    learningRepo.setPracticalExerciseCompleted("ls_1", "ex_ls1_1", true)
    learningRepo.recordReadingProgress("ls_1", 1, "blk_ls1_2", 120, 2, reachedEnd = true, additionalTimeSpentSeconds = 300)
    assertTrue(learningRepo.completeLesson("ls_1", confirmed = true) is LessonCompletionOutcome.Completed)

    learningRepo.recordReadingProgress("ls_2", 0, "blk_ls2_1", 95, 1, reachedEnd = false, additionalTimeSpentSeconds = 110)
    learningRepo.setBookmarked("ls_2", true)
    learningRepo.addLessonNote("ls_2", "Remember to refine CTA line in bio")

    val todayEpochDay = TimeUnit.MILLISECONDS.toDays(fakeClockMillis)
    database.learnerProgressDao().upsertDailyPlan(
      DailyLearningPlanEntity(
        dateEpochDay = todayEpochDay,
        targetMinutes = 35,
        completedMinutes = 15,
        targetLessons = 2,
        completedLessons = 1,
        streakDays = 4,
        updatedAt = fakeClockMillis,
      ),
    )
    database.learnerProgressDao().insertReminder(
      ReminderEntity(
        title = "Morning IG Drill",
        hourOfDay = 8,
        minuteOfHour = 30,
        daysMask = 127,
        isEnabled = true,
        createdAt = fakeClockMillis,
        updatedAt = fakeClockMillis,
      ),
    )
    database.learnerProgressDao().upsertLocalLearnerConfig(
      LocalLearnerConfigEntity(
        dailyTargetMinutes = 40,
        currentLevelId = "lvl_1",
        preferredLanguage = "fa",
        updatedAt = fakeClockMillis,
      ),
    )
    prefs.setAppLanguage(AppLanguage.PERSIAN)
    prefs.updateStudyPreferences(StudyPreferences(compactStudyMode = true, showLearningTips = false, autoStartDailyCheckIn = false))

    // Apply v2 updating ls_1, omitting ls_2 (REMOVED -> safe non-destructive deprecation), adding ls_3
    val v2Json = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      lesson1Title = "Account Security Basics (v2 Updated)",
      includeLesson2 = false,
      includeLesson3 = true,
    )
    val updateExec = contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v2Json))
    assertTrue(updateExec is PackageImportExecutionResult.Succeeded)

    // Verify all learner records remain completely preserved
    val ls1Progress = database.learnerProgressDao().getLessonProgressOnce("ls_1")!!
    assertEquals(LessonProgressStatus.COMPLETED.storageKey, ls1Progress.status)
    assertTrue((ls1Progress.completedAt ?: 0L) > 0L)

    val ls2Progress = database.learnerProgressDao().getLessonProgressOnce("ls_2")!!
    assertEquals(LessonProgressStatus.IN_PROGRESS.storageKey, ls2Progress.status)
    assertEquals(95, ls2Progress.lastScrollOffset)

    val bookmarks = database.learnerProgressDao().observeAllBookmarks().first()
    assertEquals(listOf("ls_2"), bookmarks.map { it.lessonId })
    val ls2Notes = database.learnerProgressDao().observeNotesForLesson("ls_2").first()
    assertEquals("Remember to refine CTA line in bio", ls2Notes.first().noteText)

    assertEquals(35, database.learnerProgressDao().observeDailyPlanForDay(todayEpochDay).first()?.targetMinutes)
    assertEquals(1, database.learnerProgressDao().observeReminders().first().size)
    assertEquals(40, database.learnerProgressDao().observeLocalLearnerConfig().first()?.dailyTargetMinutes)
    assertEquals(AppLanguage.PERSIAN, prefs.appPreferences.first().appLanguage)
    assertTrue(prefs.appPreferences.first().studyPreferences.compactStudyMode)

    // Deprecated ls_2 is excluded from active hierarchy, yet still readable via archive path!
    val hierarchy = curriculumRepo.observeCurriculumHierarchy().first()
    val activeLessonIds = hierarchy.first().levels.first().modules.first().chapters.first().lessons.map { it.lesson.lessonId }
    assertEquals(listOf("ls_1", "ls_3"), activeLessonIds)

    val archiveReader = curriculumRepo.observeLessonReader("ls_2").first { it !is CurriculumResourceState.Loading }
    assertTrue(archiveReader is CurriculumResourceState.Success)
    val readerData = (archiveReader as CurriculumResourceState.Success).data
    assertTrue(readerData.isDeprecatedArchive)
    assertEquals("Remember to refine CTA line in bio", readerData.notes.first().noteText)
  }

  @Test
  fun `updating assessment preserves historical attempt snapshots including legacy blank snapshot backfill`() = runBlocking {
    val v1Json = buildPackageJson(versionCode = 1, versionName = "1.0.0")
    assertTrue(contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v1Json)) is PackageImportExecutionResult.Succeeded)

    // Complete prerequisite progress? ls_1 is the first lesson so it's already unlocked!
    assertTrue(assessmentRepo.startOrResumeAssessment("as_ls1") is com.example.data.repository.AssessmentStartOutcome.Ready)
    for (i in 1..20) {
      assessmentRepo.selectAnswer("as_ls1", "qset_ls1_q_$i", "qset_ls1_q_${i}_opt_a")
    }
    val submitOutcome = assessmentRepo.submitAssessment("as_ls1")
    assertTrue(submitOutcome is AssessmentSubmitOutcome.Submitted)
    val v1AttemptId = (submitOutcome as AssessmentSubmitOutcome.Submitted).attemptId

    // Also seed a simulated legacy pre-v7 attempt with empty questionSnapshotsJson
    val legacyOrder = (1..20).joinToString(",", "[", "]") { "\"qset_ls1_q_$it\"" }
    val legacyAttemptId = database.learnerProgressDao().insertAssessmentAttempt(
      AssessmentAttemptEntity(
        assessmentId = "as_ls1",
        attemptNumber = 0,
        scorePercent = 50,
        correctCount = 10,
        incorrectCount = 10,
        unansweredCount = 0,
        totalQuestions = 20,
        passed = false,
        assessmentType = "lesson_assessment",
        assessmentVersion = 1,
        feedbackMode = AssessmentFeedbackMode.EXAM_AFTER_SUBMISSION.storageKey,
        selectedAnswersJson = """{"qset_ls1_q_1":"qset_ls1_q_1_opt_a","qset_ls1_q_2":"qset_ls1_q_2_opt_b"}""",
        questionOrderJson = legacyOrder,
        difficultyBreakdownJson = "{}",
        questionSnapshotsJson = "",
        durationSeconds = 180,
        startedAt = fakeClockMillis - 200_000L,
        completedAt = fakeClockMillis - 20_000L,
        submissionKey = "legacy_attempt_before_v7",
      ),
    )

    // Also start an active unsubmitted session before updating the assessment
    assertTrue(assessmentRepo.startOrResumeAssessment("as_ls1") is com.example.data.repository.AssessmentStartOutcome.Ready)
    assessmentRepo.selectAnswer("as_ls1", "qset_ls1_q_1", "qset_ls1_q_1_opt_a")
    assertNotNull(database.learnerProgressDao().getActiveAssessmentSessionOnce("as_ls1"))

    // Apply v2 update: modify Q1 prompt/correct option (A -> B), omit Q2 (removed/deprecated), add Q21
    val v2Json = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      changelog = "Revised assessment questions",
      modifyAssessmentQ1 = true,
      omitAssessmentQ2 = true,
      extraQuestionId = "qset_ls1_q_21",
    )
    val updateExec = contentRepo.importValidatedPackage(contentRepo.validateJsonContent(v2Json))
    assertTrue(updateExec is PackageImportExecutionResult.Succeeded)

    // 1. Stale unsubmitted session was cleared cleanly because questions/options changed
    assertNull(database.learnerProgressDao().getActiveAssessmentSessionOnce("as_ls1"))

    // 2. Previously submitted v1 attempt STILL shows exact v1 questions, v1 option labels, v1 correct flags, v1 explanations & 100% score!
    val v1AttemptState = assessmentRepo.observeAttemptResult(v1AttemptId)
      .first { it !is AssessmentAttemptDetailState.Loading }
    assertTrue(v1AttemptState is AssessmentAttemptDetailState.Success)
    val v1Ready = (v1AttemptState as AssessmentAttemptDetailState.Success).data
    assertEquals(1, v1Ready.attempt.assessmentVersion)
    assertEquals(100, v1Ready.attempt.scorePercent)
    assertEquals(20, v1Ready.questionReviews.size)
    val v1ReviewQ1 = v1Ready.questionReviews.first { it.question.questionId == "qset_ls1_q_1" }
    assertTrue(v1ReviewQ1.question.prompt.contains("How should an administrator handle Instagram governance step 1"))
    assertEquals("qset_ls1_q_1_opt_a", v1ReviewQ1.correctOptionId)
    assertEquals("qset_ls1_q_1_opt_a", v1ReviewQ1.selectedOptionId)
    assertTrue(v1ReviewQ1.isCorrect)
    assertTrue(v1Ready.questionReviews.any { it.question.questionId == "qset_ls1_q_2" })

    // 3. Backfilled legacy attempt ALSO retains pre-update v1 Q1 & deprecated v1 Q2 snapshots!
    val legacyAttemptState = assessmentRepo.observeAttemptResult(legacyAttemptId)
      .first { it !is AssessmentAttemptDetailState.Loading }
    assertTrue(legacyAttemptState is AssessmentAttemptDetailState.Success)
    val legacyReady = (legacyAttemptState as AssessmentAttemptDetailState.Success).data
    assertEquals(20, legacyReady.questionReviews.size)
    val legacyQ1 = legacyReady.questionReviews.first { it.question.questionId == "qset_ls1_q_1" }
    assertTrue(legacyQ1.question.prompt.contains("How should an administrator handle Instagram governance step 1"))
    assertEquals("qset_ls1_q_1_opt_a", legacyQ1.correctOptionId)
    assertTrue(legacyReady.questionReviews.any { it.question.questionId == "qset_ls1_q_2" })

    // 4. Current live assessment in v2 has bumped assessmentVersion == 2 and the new 20 updated questions (no q_2, includes q_21)
    val detailV2 = (
      assessmentRepo.observeAssessmentDetail("as_ls1")
        .first { it !is AssessmentDetailState.Loading } as AssessmentDetailState.Success
      ).data
    assertEquals(2, detailV2.catalogItem.assessment.assessmentVersion)
    val liveV2Questions = database.curriculumDao().getQuestionsForAssessmentOnce("as_ls1")
    assertTrue(liveV2Questions.any { it.questionId == "qset_ls1_q_21" })
    assertFalse(liveV2Questions.any { it.questionId == "qset_ls1_q_2" })
  }

  @Test
  fun `v6 to v7 non destructive migration preserves all curriculum learner data and backfills attempt on future update`() = runBlocking {
    val dbFile = tempFolder.newFile("fadmin_v6_upgrade.db")
    dbFile.delete()

    val v6SchemaJson = Json.parseToJsonElement(findSchemaV6File().readText()).jsonObject
    val entities = v6SchemaJson["database"]!!.jsonObject["entities"]!!.jsonArray

    val callback = object : SupportSQLiteOpenHelper.Callback(6) {
      override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys=OFF;")
        entities.forEach { entityElem ->
          val obj = entityElem.jsonObject
          val tableName = obj["tableName"]!!.jsonPrimitive.content
          val createSql = obj["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", tableName)
          db.execSQL(createSql)
          obj["indices"]?.jsonArray?.forEach { idxElem ->
            val idxSql = idxElem.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", tableName)
            db.execSQL(idxSql)
          }
        }
        db.execSQL("PRAGMA foreign_keys=ON;")

        // Seed realistic v6 rows
        db.execSQL("INSERT INTO content_packages VALUES ('pkg_v6', 'k.v6', 'V6 Pkg', 'V6 Desc', 1, 1, '1.0', 'sha_v6', 1, 1000, 2000, 'بسته ۶', 'توضیح')")
        db.execSQL("INSERT INTO content_versions VALUES (1, 'pkg_v6', 1, '1.0', 1, 1, 'Initial v6', 2000)")
        db.execSQL("INSERT INTO content_import_history VALUES (10, 'pkg_v6', 'legacy_v6.json', 'content://legacy/v6.json', 'succeeded', 1, '1.0', NULL, 2000, 'k.v6', 1, 'sha_v6', 12, 0, 0, 'ok')")
        db.execSQL("INSERT INTO courses VALUES ('c_v6', 'pkg_v6', 'Course V6', 'دوره ۶', 'Sub', '', 'business', 'school', 1, 1)")
        db.execSQL("INSERT INTO course_levels VALUES ('lv_v6', 'c_v6', 1, 'L1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO modules VALUES ('md_v6', 'lv_v6', 'M1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO chapters VALUES ('ch_v6', 'md_v6', 'C1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO lessons VALUES ('ls_v6', 'ch_v6', 'Lsn V6', '', '', '', 15, 'beginner', 1, 1)")
        db.execSQL("INSERT INTO lesson_progress VALUES ('ls_v6', 'completed', 100, 420, 9000, 9000, 3, 'blk_3', 80, 1, '[]')")
        db.execSQL("INSERT INTO lesson_bookmarks VALUES ('ls_v6', 9100)")
        db.execSQL("INSERT INTO lesson_notes VALUES (7, 'ls_v6', 'Legacy v6 learner note', 9200, 9200)")
        db.execSQL("INSERT INTO assessments VALUES ('as_v6', 'c_v6', 'lv_v6', 'ch_v6', 'ls_v6', 'lesson_assessment', 'Quiz V6', '', '', '', 'practice_immediate', 0, 70, 1, 1, NULL, 1, 1)")
        db.execSQL("INSERT INTO questions VALUES ('q_v6_1', 'as_v6', 'Pre-migration V6 Prompt', '', '', '', 'single_choice', 'easy', 'V6 Explanation', '', 1, 1)")
        db.execSQL("INSERT INTO answer_options VALUES ('opt_v6_a', 'q_v6_1', 'Original V6 Option A', '', 1, 1)")
        db.execSQL("INSERT INTO answer_options VALUES ('opt_v6_b', 'q_v6_1', 'Original V6 Option B', '', 0, 2)")
        db.execSQL("INSERT INTO assessment_attempts VALUES (12, 'as_v6', 1, 100, 1, 0, 0, 1, 1, 'lesson_assessment', 1, 'practice_immediate', '{\"q_v6_1\":\"opt_v6_a\"}', '{\"q_v6_1\":\"opt_v6_a\"}', '[]', 120, 8000, 8120, 'sub_v6_1')")
        db.execSQL("INSERT INTO daily_learning_plans VALUES (3, 20500, 30, 20, 2, 1, 4, 9500)")
        db.execSQL("INSERT INTO reminders VALUES (5, 'Evening Study', 20, 15, 127, 1, 1000, 1000)")
        db.execSQL("INSERT INTO local_learner_config VALUES (1, 35, 'lv_v6', 'fa', 9600)")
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
      assertEquals(1, migratedDb.contentManagementDao().getAllContentPackagesOnce().size)
      assertEquals(1, migratedDb.contentManagementDao().getAllImportHistoryOnce().size)
      assertEquals(1, migratedDb.learnerProgressDao().observeAttemptsForAssessment("as_v6").first().size)
      assertEquals("Legacy v6 learner note", migratedDb.learnerProgressDao().observeNotesForLesson("ls_v6").first().first().noteText)
      assertEquals("completed", migratedDb.learnerProgressDao().getLessonProgressOnce("ls_v6")?.status)

      val ls = migratedDb.curriculumDao().getLessonByIdOnce("ls_v6")!!
      assertEquals(1, ls.contentRevision)
      assertFalse(ls.isDeprecated)

      SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
        assertEquals(FAdminDatabase.SCHEMA_VERSION, sqlite.version)
      }
    } finally {
      migratedDb.close()
    }
  }

  @Test
  fun `compose ui update workflow previews diff requires confirmation updates atomically and renders version and revision history in EN and FA RTL`() {
    runBlocking { prefs.setHasSeenWelcome(true) }
    val sessionVm = ViewModelProvider(viewModelStore, FAdminSessionViewModel.Factory(prefs))[FAdminSessionViewModel::class.java]
    val workspaceVm = ViewModelProvider(
      viewModelStore,
      LearningWorkspaceViewModel.Factory(
        learningRepository = learningRepo,
        contentPackageRepository = contentRepo,
        curriculumRepository = curriculumRepo,
        assessmentRepository = assessmentRepo,
      ),
    )[LearningWorkspaceViewModel::class.java]

    composeRule.setContent {
      val sessionState by sessionVm.uiState.collectAsStateWithLifecycle()
      FAdminTheme(language = sessionState.language) {
        FAdminAppRoot(sessionViewModel = sessionVm, workspaceViewModel = workspaceVm)
      }
    }
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      !sessionVm.uiState.value.isLoading && !workspaceVm.uiState.value.isCurriculumLoading
    }

    // Install v1 programmatically first
    val v1Json = buildPackageJson(versionCode = 1, versionName = "1.0.0", courseTitle = "Operations Track v1", lesson1Title = "Security v1")
    runBlocking {
      val r1 = contentRepo.validateJsonContent(
        rawJson = v1Json,
        fileMetadata = SafSelectedFileMetadata("content://test/v1.json", "v1.json", "application/json", v1Json.length.toLong(), sha256Of(v1Json), v1Json),
      )
      assertTrue(contentRepo.importValidatedPackage(r1) is PackageImportExecutionResult.Succeeded)
    }

    // Navigate Settings -> Content Management -> Import JSON Package
    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("settings_content_row").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_management_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("content_open_json_import_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_screen").fetchSemanticsNodes().isNotEmpty()
    }

    // 1. Exact duplicate shows Exact Duplicate badge & blocks confirmation
    workspaceVm.onRawJsonPreviewForTest(v1Json, "v1_dup.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.PreviewReady
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_verdict_card"))
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportCompatibilityExactDuplicateBadge).assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsNotEnabled()

    // 2. Same-version checksum conflict shows Checksum Conflict badge & blocks confirmation
    val v1Tampered = buildPackageJson(versionCode = 1, versionName = "1.0.0", courseTitle = "Tampered Track", lesson1Title = "Security Tampered")
    workspaceVm.onRawJsonPreviewForTest(v1Tampered, "v1_tampered.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.compatibilityStatus ==
        ImportCompatibilityStatus.SAME_VERSION_CHECKSUM_CONFLICT
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_verdict_card"))
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportCompatibilityChecksumConflictBadge).assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsNotEnabled()

    // 3. Preview v2 compatible newer version -> verify NOT auto-applied, diff card is displayed, cancel leaves v1 intact
    val v2Json = buildPackageJson(
      versionCode = 2,
      versionName = "2.0.0",
      changelog = "Added Insights Retention lesson & updated course title",
      courseTitle = "Operations Track v2",
      courseTitleFa = "مسیر عملیات نسخه ۲",
      lesson1Title = "Security v2 Pro",
      includeLesson2 = true,
      lesson2IsActive = false,
      includeLesson3 = true,
    )
    workspaceVm.onRawJsonPreviewForTest(v2Json, "v2_update.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.compatibilityStatus ==
        ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION
    }
    // Must still be v1 in DB before explicit user confirmation!
    runBlocking {
      assertEquals(1, database.contentManagementDao().getContentPackageByIdOnce("pkg_ig_update")?.installedVersionCode)
    }

    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_diff_card"))
    composeRule.onNodeWithTag("json_import_diff_card").assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_changelog_text").assertIsDisplayed()

    // Tap Confirm & Update -> Dialog opens -> Cancel keeps DB at v1
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsEnabled().performClick()
    composeRule.onNodeWithTag("json_import_confirm_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_dialog_cancel_btn").performClick()
    composeRule.waitForIdle()
    runBlocking {
      assertEquals(1, database.contentManagementDao().getContentPackageByIdOnce("pkg_ig_update")?.installedVersionCode)
    }

    // Re-open Dialog & Confirm -> Atomic update executes!
    composeRule.onNodeWithTag("json_import_confirm_btn").performClick()
    composeRule.onNodeWithTag("json_import_dialog_confirm_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_success_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportUpdateSuccessTitle).assertIsDisplayed()

    // Navigate to Courses to verify v2 updated curriculum visibility
    composeRule.onNodeWithTag("json_import_inspect_courses_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("courses_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("Operations Track v2").assertIsDisplayed()

    // Switch to Persian RTL -> tapping nav_settings restores JsonImportScreen on the Settings back-stack
    sessionVm.switchLanguage(AppLanguage.PERSIAN)
    composeRule.onNodeWithTag("nav_settings").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_screen").fetchSemanticsNodes().isNotEmpty()
    }

    // Preview v1 downgrade inside Persian RTL UI -> verify Older Version Rejected badge & blocked confirmation
    workspaceVm.onRawJsonPreviewForTest(v1Json, "v1_downgrade_fa.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.compatibilityStatus ==
        ImportCompatibilityStatus.OLDER_VERSION_REJECTED
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_verdict_card"))
    composeRule.onNodeWithText(PersianFAdminStrings.jsonImportCompatibilityOlderRejectedBadge).assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsNotEnabled()

    // Navigate back to Content Management -> inspect Persian RTL version history & revision entries
    composeRule.onNodeWithTag("top_bar_back_button").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("content_management_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("content_management_screen").performScrollToNode(hasTestTag("content_version_history_section"))
    composeRule.onNodeWithTag("content_version_history_section").assertIsDisplayed()
    composeRule.onNodeWithTag("content_management_screen").performScrollToNode(hasTestTag("content_revisions_section"))
    composeRule.onNodeWithTag("content_revisions_section").assertIsDisplayed()
  }
}
