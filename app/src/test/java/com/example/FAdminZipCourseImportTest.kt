package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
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
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.datastore.StudyPreferences
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.AssessmentSubmitOutcome
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.LessonCompletionOutcome
import com.example.data.repository.OfflineCurriculumRepository
import com.example.data.repository.PackageImportExecutionResult
import com.example.data.repository.SafPackageValidationOutcome
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.contentimport.AndroidSafJsonFileReader
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafeZipPackageExtractor
import com.example.domain.contentimport.SafReadErrorCode
import com.example.domain.contentimport.SafReadResult
import com.example.domain.contentimport.ZipExtractionResult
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminZipCourseImportTest {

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
  private lateinit var assetsRootDir: File
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var learningRepo: LearningRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository
  private lateinit var assessmentRepo: AssessmentRepository

  private var fakeClockMillis: Long = 1_790_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.cacheDir, "fadmin_zip_staging").deleteRecursively()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val dsFile = tempFolder.newFile("fadmin_zip_import_prefs.preferences_pb")
    prefs = AppPreferencesDataStore(
      PreferenceDataStoreFactory.create(scope = dsScope) { dsFile },
    )
    safReader = AndroidSafJsonFileReader(context)
    assetsRootDir = tempFolder.newFolder("imported_course_assets")
    contentRepo = ContentPackageRepository(
      contentManagementDao = database.contentManagementDao(),
      curriculumDao = database.curriculumDao(),
      database = database,
      safJsonFileReader = safReader,
      clockMillis = { fakeClockMillis },
      learnerProgressDao = database.learnerProgressDao(),
      importedAssetsRootDir = assetsRootDir,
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
    File(context.cacheDir, "fadmin_zip_staging").deleteRecursively()
  }

  private fun assertNoStagingLeaks() {
    val stagingDir = File(context.cacheDir, "fadmin_zip_staging")
    val children = stagingDir.listFiles().orEmpty()
    assertTrue("Expected zero leftover temp staging dirs, found: ${children.map { it.name }}", children.isEmpty())
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }

  private fun minimalPngBytes(): ByteArray = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
    0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
    0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(),
    0x89.toByte(), 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
    0x54, 0x78, 0x9C.toByte(), 0x63, 0x00, 0x01, 0x00, 0x00,
    0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, 0xB4.toByte(), 0x00,
    0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(),
    0x42, 0x60, 0x82.toByte(),
  )

  private fun buildQuestionsArrayJson(
    questionPrefix: String,
    count: Int,
    modifiedFirstQuestion: Boolean = false,
    duplicateOptionIdInFirst: Boolean = false,
  ): String {
    val difficulties = if (count == 30) {
      List(6) { "easy" } + List(9) { "medium" } + List(6) { "difficult" } + List(9) { "challenging" }
    } else {
      List(4) { "easy" } + List(6) { "medium" } + List(4) { "difficult" } + List(6) { "challenging" }
    }
    return (1..count).joinToString(",") { i ->
      val qId = "${questionPrefix}_q_$i"
      val promptSuffix = if (modifiedFirstQuestion && i == 1) " (v2 updated)" else ""
      val diff = difficulties.getOrElse(i - 1) { "medium" }
      val secondOptId = if (duplicateOptionIdInFirst && i == 1) "A" else "B"
      """
      {
        "questionId": "$qId",
        "difficulty": "$diff",
        "prompt": {
          "en": "Test question $i for $questionPrefix$promptSuffix?",
          "fa": "سوال تستی $i برای $questionPrefix$promptSuffix؟"
        },
        "options": [
          { "optionId": "A", "text": { "en": "Choice A $i", "fa": "گزینه الف $i" } },
          { "optionId": "$secondOptId", "text": { "en": "Choice B $i", "fa": "گزینه ب $i" } },
          { "optionId": "C", "text": { "en": "Choice C $i", "fa": "گزینه ج $i" } },
          { "optionId": "D", "text": { "en": "Choice D $i", "fa": "گزینه د $i" } }
        ],
        "correctOptionId": "A",
        "explanation": {
          "en": "Synthetic test explanation $i.",
          "fa": "توضیح تستی شماره $i."
        }
      }
      """.trimIndent()
    }
  }

  private fun buildModularModuleJson(
    courseId: String = "course_zip_test",
    moduleId: String,
    moduleOrder: Int,
    stageId: String = "S01",
    moduleVersion: Int = 1,
    includeLesson2: Boolean = true,
    lesson1Updated: Boolean = false,
    lesson1Difficulty: String = "beginner",
    assetRefPath: String? = "assets/diagram_test.png",
    duplicateSectionId: Boolean = false,
    duplicateGlossaryTermId: Boolean = false,
    duplicateReferenceId: Boolean = false,
    duplicateOptionId: Boolean = false,
    includeChapterExam: Boolean = (moduleOrder == 1),
  ): String {
    val l1TitleSuffix = if (lesson1Updated) " Revised" else ""
    val secondSecId = if (duplicateSectionId) "${moduleId}_sec_1" else "${moduleId}_sec_2"
    val secondTermId = if (duplicateGlossaryTermId) "${moduleId}_term_1" else "${moduleId}_term_2"
    val secondRefId = if (duplicateReferenceId) "${moduleId}_ref_1" else "${moduleId}_ref_2"
    val imageBlockJson = if (assetRefPath != null) {
      """,
      {
        "type": "image",
        "assetPath": "$assetRefPath",
        "alt": { "en": "Test diagram", "fa": "نمودار تست" },
        "caption": { "en": "Synthetic offline graphic", "fa": "تصویر گرافیکی آفلاین" }
      }"""
    } else ""

    val lesson2Json = if (!includeLesson2) "" else {
      """,
      {
        "lessonId": "${moduleId}_lesson_2",
        "order": 2,
        "estimatedMinutes": 15,
        "difficulty": "$lesson1Difficulty",
        "title": { "en": "Second Test Lesson ($moduleId)", "fa": "درس تستی دوم ($moduleId)" },
        "summary": { "en": "Second synthetic lesson summary.", "fa": "خلاصه درس تستی دوم." },
        "learningObjectives": {
          "en": ["Verify second lesson flow"],
          "fa": ["بررسی روند درس دوم"]
        },
        "sections": [
          {
            "sectionId": "${moduleId}_l2_sec_1",
            "order": 1,
            "heading": { "en": "Core Section", "fa": "بخش اصلی" },
            "blocks": [
              {
                "type": "paragraph",
                "text": { "en": "Second lesson test body.", "fa": "متن تستی درس دوم." }
              }
            ]
          }
        ],
        "keyTakeaways": {
          "en": ["Synthetic takeaway item"],
          "fa": ["نکته کلیدی تستی"]
        },
        "practicalExercises": [
          {
            "exerciseId": "${moduleId}_l2_ex_1",
            "title": { "en": "Checklist Check", "fa": "بررسی چک‌لیست" },
            "instructions": {
              "en": "Run local checklist.",
              "fa": "چک‌لیست محلی را اجرا کنید."
            },
            "evaluationCriteria": [
              { "en": "Item one", "fa": "مورد اول" }
            ],
            "maxScore": 100
          }
        ],
        "glossary": [],
        "references": []
      }"""
    }

    val chapterExamJson = if (!includeChapterExam) "null" else {
      """
      {
        "assessmentId": "${moduleId}_ch1_exam",
        "type": "chapter_exam",
        "title": { "en": "Chapter Exam $moduleId", "fa": "آزمون فصل $moduleId" },
        "description": { "en": "Synthetic 30-question exam", "fa": "آزمون تستی ۳۰ سوالی" },
        "passingScorePercent": 80,
        "isPassingThresholdApproved": true,
        "timeLimitMinutes": 35,
        "feedbackMode": "exam_after_submission",
        "allowQuestionRandomization": true,
        "questionCount": 30,
        "difficultyDistribution": { "easy": 6, "medium": 9, "difficult": 6, "challenging": 9 },
        "questions": [${buildQuestionsArrayJson("${moduleId}_ce", 30)}]
      }
      """.trimIndent()
    }

    return """
    {
      "schemaVersion": 1,
      "courseId": "$courseId",
      "moduleId": "$moduleId",
      "moduleVersion": $moduleVersion,
      "order": $moduleOrder,
      "learningStageId": "$stageId",
      "isActive": true,
      "title": { "en": "Module $moduleOrder Title", "fa": "عنوان ماژول $moduleOrder" },
      "description": { "en": "Synthetic module $moduleOrder summary.", "fa": "توضیح ماژول تستی $moduleOrder." },
      "prerequisites": [],
      "chapters": [
        {
          "chapterId": "${moduleId}_ch1",
          "order": 1,
          "isActive": true,
          "title": { "en": "Chapter 1 ($moduleId)", "fa": "فصل ۱ ($moduleId)" },
          "description": { "en": "Chapter 1 summary.", "fa": "خلاصه فصل ۱." },
          "chapterExam": $chapterExamJson,
          "lessons": [
            {
              "lessonId": "${moduleId}_lesson_1",
              "order": 1,
              "isActive": true,
              "estimatedMinutes": 20,
              "difficulty": "$lesson1Difficulty",
              "title": { "en": "Lesson 1 ($moduleId)$l1TitleSuffix", "fa": "درس ۱ ($moduleId)$l1TitleSuffix" },
              "summary": { "en": "Synthetic lesson 1 summary.", "fa": "خلاصه درس تستی ۱." },
              "learningObjectives": {
                "en": ["Objective A", "Objective B"],
                "fa": ["هدف الف", "هدف ب"]
              },
              "sections": [
                {
                  "sectionId": "${moduleId}_sec_1",
                  "order": 1,
                  "heading": { "en": "Section One", "fa": "بخش اول" },
                  "blocks": [
                    {
                      "type": "paragraph",
                      "text": { "en": "Synthetic **bold** text block.", "fa": "متن تستی **برجسته** آفلاین." }
                    },
                    {
                      "type": "bullet_list",
                      "title": { "en": "Bullets", "fa": "فهرست" },
                      "items": {
                        "en": ["Alpha", "Beta"],
                        "fa": ["الف", "ب"]
                      }
                    },
                    {
                      "type": "numbered_list",
                      "items": {
                        "en": ["Step 1", "Step 2"],
                        "fa": ["گام ۱", "گام ۲"]
                      }
                    },
                    {
                      "type": "callout",
                      "variant": "tip",
                      "title": { "en": "Tip", "fa": "نکته" },
                      "text": { "en": "Check settings carefully.", "fa": "تنظیمات را بادقت بررسی کنید." }
                    }
                  ]
                },
                {
                  "sectionId": "$secondSecId",
                  "order": 2,
                  "heading": { "en": "Section Two", "fa": "بخش دوم" },
                  "blocks": [
                    {
                      "type": "table",
                      "caption": { "en": "Comparison", "fa": "مقایسه" },
                      "columns": {
                        "en": ["Key", "Value"],
                        "fa": ["کلید", "مقدار"]
                      },
                      "rows": [
                        { "en": ["K1", "V1"], "fa": ["ک۱", "م۱"] }
                      ]
                    },
                    {
                      "type": "example",
                      "title": { "en": "Sample Setup", "fa": "نمونه تنظیم" },
                      "content": { "en": "Example body text.", "fa": "متن نمونه مثال." }
                    },
                    {
                      "type": "case_study",
                      "title": { "en": "Case Study", "fa": "مطالعه موردی" },
                      "scenario": { "en": "Account audit scenario.", "fa": "سناریوی بررسی حساب." },
                      "analysis": { "en": "Resolved step-by-step.", "fa": "حل گام‌به‌گام." }
                    },
                    {
                      "type": "quote",
                      "text": { "en": "Consistency builds reliability.", "fa": "پایداری سبب اطمینان می‌شود." },
                      "attribution": { "en": "Editorial Note", "fa": "یادداشت فنی" }
                    }$imageBlockJson
                  ]
                }
              ],
              "keyTakeaways": {
                "en": ["Key point 1"],
                "fa": ["جمع‌بندی ۱"]
              },
              "glossary": [
                {
                  "termId": "${moduleId}_term_1",
                  "term": "Term One",
                  "translation": { "en": "Term One", "fa": "واژه یک" },
                  "definition": { "en": "Definition one.", "fa": "تعریف یک." }
                },
                {
                  "termId": "$secondTermId",
                  "term": "Term Two",
                  "translation": { "en": "Term Two", "fa": "واژه دو" },
                  "definition": { "en": "Definition two.", "fa": "تعریف دو." }
                }
              ],
              "practicalExercises": [
                {
                  "exerciseId": "${moduleId}_l1_ex_1",
                  "title": { "en": "Verify Structure", "fa": "تایید ساختار" },
                  "instructions": { "en": "Confirm all panels.", "fa": "تمام بخش‌ها را بررسی کنید." },
                  "evaluationCriteria": [
                    { "en": "Check A", "fa": "بررسی الف" },
                    { "en": "Check B", "fa": "بررسی ب" }
                  ],
                  "maxScore": 100
                }
              ],
              "references": [
                {
                  "referenceId": "${moduleId}_ref_1",
                  "title": "Official Documentation Citation",
                  "publisher": "Platform Help",
                  "url": "https://example.com/ref1",
                  "sourceType": "official",
                  "accessedAt": "2026-01-10",
                  "notes": { "en": "Platform Help Handbook, Section 1", "fa": "دفترچه راهنمای رسمی، بخش ۱" }
                },
                {
                  "referenceId": "$secondRefId",
                  "title": "Internal Spec Reference",
                  "publisher": "Spec Desk",
                  "url": "https://example.com/ref2",
                  "sourceType": "article",
                  "accessedAt": "2026-01-10",
                  "notes": { "en": "Operational Checklist Guide", "fa": "راهنمای چک‌لیست عملیاتی" }
                }
              ],
              "assessment": {
                "assessmentId": "${moduleId}_l1_quiz",
                "type": "lesson_quiz",
                "title": { "en": "Lesson 1 Quiz", "fa": "آزمون درس ۱" },
                "description": { "en": "Synthetic 20-question quiz", "fa": "آزمون تستی ۲۰ سوالی" },
                "passingScorePercent": 70,
                "isPassingThresholdApproved": true,
                "timeLimitMinutes": 15,
                "feedbackMode": "practice_immediate",
                "allowQuestionRandomization": true,
                "questionCount": 20,
                "difficultyDistribution": { "easy": 4, "medium": 6, "difficult": 4, "challenging": 6 },
                "questions": [${buildQuestionsArrayJson("${moduleId}_lq", 20, modifiedFirstQuestion = lesson1Updated, duplicateOptionIdInFirst = duplicateOptionId)}]
              }
            }$lesson2Json
          ]
        }
      ]
    }
    """.trimIndent()
  }

  private fun createModularZipFile(
    fileName: String = "course_package.zip",
    packageId: String = "pkg_zip_official",
    packageKey: String = "fadmin_official_zip_course",
    courseId: String = "course_zip_test",
    versionCode: Int = 1,
    versionName: String = "1.0.0",
    minSupportedAppVersion: String = "1.0.0",
    contentFormat: String = "modular-json-in-zip",
    isCompleteCourse: Boolean = false,
    modules: List<Pair<String, String>>,
    manifestModuleRefsOverride: List<Triple<String, Int, String>>? = null,
    assets: Map<String, ByteArray> = mapOf("assets/diagram_test.png" to minimalPngBytes()),
    includeManifestAssetList: Boolean = true,
    tamperFirstModuleSha: Boolean = false,
    omitManifest: Boolean = false,
    extraZipEntries: Map<String, ByteArray> = emptyMap(),
  ): File {
    val modulesRefs = manifestModuleRefsOverride ?: modules.mapIndexed { idx, (modId, _) ->
      Triple(modId, idx + 1, "modules/module_%02d.json".format(idx + 1))
    }

    val moduleEntriesMap = linkedMapOf<String, ByteArray>()
    val manifestModulesJson = modulesRefs.mapIndexed { idx, (modId, order, filePath) ->
      val jsonText = modules.getOrNull(idx)?.second
      val bytes = jsonText?.toByteArray(StandardCharsets.UTF_8)
      if (bytes != null) {
        moduleEntriesMap[filePath] = bytes
      }
      val parsedModVersion = jsonText?.let {
        Regex("\"moduleVersion\"\\s*:\\s*(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull()
      } ?: 1
      val computedSha = if (bytes != null) sha256Hex(bytes) else "0".repeat(64)
      val effectiveSha = if (tamperFirstModuleSha && idx == 0) {
        computedSha.replaceFirstChar { if (it == 'a') 'b' else 'a' }
      } else {
        computedSha
      }
      val byteSize = bytes?.size ?: 128
      """
      {
        "moduleId": "$modId",
        "order": $order,
        "file": "$filePath",
        "version": $parsedModVersion,
        "sha256": "$effectiveSha",
        "byteSize": $byteSize,
        "title": { "en": "Module $order", "fa": "ماژول $order" },
        "required": true
      }
      """.trimIndent()
    }.joinToString(",")

    val manifestAssetsJson = if (!includeManifestAssetList || assets.isEmpty()) "" else {
      assets.entries.joinToString(",") { (path, bytes) ->
        """
        {
          "path": "$path",
          "sha256": "${sha256Hex(bytes)}",
          "byteSize": ${bytes.size},
          "required": true
        }
        """.trimIndent()
      }
    }

    val stage1Ids = modulesRefs.take(1).joinToString(",") { "\"${it.first}\"" }
    val stage2List = modulesRefs.drop(1)
    val stagesJson = buildList {
      if (stage1Ids.isNotEmpty()) {
        add(
          """
          {
            "stageId": "S01",
            "order": 1,
            "title": { "en": "Stage 1 Ecosystem", "fa": "مرحله ۱ اکوسیستم" },
            "description": { "en": "Foundations", "fa": "مبانی" },
            "moduleIds": [$stage1Ids]
          }
          """.trimIndent()
        )
      }
      if (stage2List.isNotEmpty()) {
        val stage2Ids = stage2List.joinToString(",") { "\"${it.first}\"" }
        add(
          """
          {
            "stageId": "S02",
            "order": 2,
            "title": { "en": "Stage 2 Strategy", "fa": "مرحله ۲ استراتژی" },
            "description": { "en": "Strategy", "fa": "استراتژی" },
            "moduleIds": [$stage2Ids]
          }
          """.trimIndent()
        )
      }
    }.joinToString(",")

    val manifestJson = """
    {
      "schemaVersion": 1,
      "packageId": "$packageId",
      "packageKey": "$packageKey",
      "contentFormat": "$contentFormat",
      "versionCode": $versionCode,
      "versionName": "$versionName",
      "minSupportedAppVersion": "$minSupportedAppVersion",
      "courseId": "$courseId",
      "isCompleteCourse": $isCompleteCourse,
      "title": { "en": "Official ZIP Academy Course", "fa": "دوره رسمی آکادمی ZIP" },
      "description": { "en": "Synthetic modular course test package.", "fa": "بسته آزمایشی دوره ماژولار." },
      "changelog": { "en": "Release $versionName", "fa": "نسخه $versionName" },
      "targetAccountTypes": ["personal", "business", "creator", "brand"],
      "stages": [$stagesJson],
      "modules": [$manifestModulesJson],
      "assets": [$manifestAssetsJson]
    }
    """.trimIndent()

    val outFile = File(tempFolder.root, fileName)
    ZipOutputStream(outFile.outputStream()).use { zos ->
      if (!omitManifest) {
        zos.putNextEntry(ZipEntry("manifest.json"))
        zos.write(manifestJson.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
      }
      for ((path, bytes) in moduleEntriesMap) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(bytes)
        zos.closeEntry()
      }
      for ((path, bytes) in assets) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(bytes)
        zos.closeEntry()
      }
      for ((path, bytes) in extraZipEntries) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return outFile
  }

  private fun writeRawCustomZip(
    fileName: String,
    entries: List<RawZipEntrySpec>,
  ): File {
    val localData = ByteArrayOutputStream()
    val cdData = ByteArrayOutputStream()
    val offsets = mutableListOf<Int>()

    for (entry in entries) {
      val nameBytes = entry.name.toByteArray(StandardCharsets.UTF_8)
      val crc = CRC32().apply { update(entry.payload) }.value.toInt()
      val offset = localData.size()
      offsets += offset

      val lfh = ByteBuffer.allocate(30 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
      lfh.putInt(0x04034B50)
      lfh.putShort(20)
      lfh.putShort(entry.gpbf.toShort())
      lfh.putShort(entry.compressionMethod.toShort())
      lfh.putShort(0)
      lfh.putShort(0)
      lfh.putInt(crc)
      lfh.putInt(entry.payload.size)
      lfh.putInt(entry.payload.size)
      lfh.putShort(nameBytes.size.toShort())
      lfh.putShort(0)
      lfh.put(nameBytes)
      localData.write(lfh.array())
      localData.write(entry.payload)

      val cdh = ByteBuffer.allocate(46 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
      cdh.putInt(0x02014B50)
      cdh.putShort(entry.versionMadeBy.toShort())
      cdh.putShort(20)
      cdh.putShort(entry.gpbf.toShort())
      cdh.putShort(entry.compressionMethod.toShort())
      cdh.putShort(0)
      cdh.putShort(0)
      cdh.putInt(crc)
      cdh.putInt(entry.payload.size)
      cdh.putInt(entry.payload.size)
      cdh.putShort(nameBytes.size.toShort())
      cdh.putShort(0)
      cdh.putShort(0)
      cdh.putShort(0)
      cdh.putShort(0)
      cdh.putInt(entry.externalAttributes)
      cdh.putInt(offset)
      cdh.put(nameBytes)
      cdData.write(cdh.array())
    }

    val cdOffset = localData.size()
    val cdBytes = cdData.toByteArray()
    val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
    eocd.putInt(0x06054B50)
    eocd.putShort(0)
    eocd.putShort(0)
    eocd.putShort(entries.size.toShort())
    eocd.putShort(entries.size.toShort())
    eocd.putInt(cdBytes.size)
    eocd.putInt(cdOffset)
    eocd.putShort(0)

    val outFile = File(tempFolder.root, fileName)
    outFile.outputStream().use { out ->
      out.write(localData.toByteArray())
      out.write(cdBytes)
      out.write(eocd.array())
    }
    return outFile
  }

  private data class RawZipEntrySpec(
    val name: String,
    val payload: ByteArray,
    val gpbf: Int = 0x0800,
    val compressionMethod: Int = 0, // STORE
    val versionMadeBy: Int = 0x031E, // Unix
    val externalAttributes: Int = 0,
  )

  @Test
  fun validModularZip_importsEndToEndViaSaf_populatesCurriculumAssessmentsAndAssets() = runBlocking {
    val mod1 = buildModularModuleJson(
      moduleId = "M01",
      moduleOrder = 1,
      stageId = "S01",
      lesson1Difficulty = "professional_mastery",
      includeChapterExam = true,
    )
    val mod2 = buildModularModuleJson(
      moduleId = "M02",
      moduleOrder = 2,
      stageId = "S02",
      includeLesson2 = false,
      includeChapterExam = false,
    )
    val zipFile = createModularZipFile(
      fileName = "official_course_v1.zip",
      modules = listOf("M01" to mod1, "M02" to mod2),
    )

    val outcome = contentRepo.readAndValidateSafUri(Uri.fromFile(zipFile))
    assertTrue("Expected Validated outcome, got $outcome", outcome is SafPackageValidationOutcome.Validated)
    val report = (outcome as SafPackageValidationOutcome.Validated).report

    assertEquals(ContentPackageContract.FORMAT_MODULAR_ZIP, report.sourceFormat)
    assertEquals(ContentPackageContract.FORMAT_MODULAR_ZIP, report.fileMetadata?.sourceFormat)
    assertEquals(PackageValidationVerdict.VALID, report.verdict)
    assertTrue(report.isImportAllowed)
    assertEquals("Official ZIP Academy Course", report.packageTitle)
    assertEquals("دوره رسمی آکادمی ZIP", report.packageTitleFa)
    assertEquals(1, report.previewSummary.coursesCount)
    assertEquals(2, report.previewSummary.levelsCount)
    assertEquals(2, report.previewSummary.modulesCount)
    assertEquals(2, report.previewSummary.chaptersCount)
    assertEquals(3, report.previewSummary.lessonsCount)
    assertEquals(3, report.previewSummary.assessmentsCount) // 2 lesson quizzes + 1 chapter exam
    assertEquals(70, report.previewSummary.questionsCount) // 20 + 20 + 30
    assertNoStagingLeaks()

    val importResult = contentRepo.importValidatedPackage(report)
    assertTrue("Expected Succeeded, got $importResult", importResult is PackageImportExecutionResult.Succeeded)
    val succeeded = importResult as PackageImportExecutionResult.Succeeded
    assertFalse(succeeded.isPackageUpdate)

    // Verify hierarchy via CurriculumRepository
    val courses = curriculumRepo.observeCurriculumHierarchy().first()
    assertEquals(1, courses.size)
    assertEquals("course_zip_test", courses.first().course.courseId)
    assertEquals(2, courses.first().levels.size)
    assertEquals("S01", courses.first().levels[0].level.levelId.substringAfter("__"))
    assertEquals("S02", courses.first().levels[1].level.levelId.substringAfter("__"))

    // Verify lesson reader blocks, glossary, takeaways, references, and image block
    val readerState = curriculumRepo.observeLessonReader("M01_lesson_1").first { it !is CurriculumResourceState.Loading }
    assertTrue("Expected Success, got $readerState", readerState is CurriculumResourceState.Success)
    val readerData = (readerState as CurriculumResourceState.Success).data
    assertEquals("professional_mastery", readerData.lessonNode.lesson.difficulty)
    val parsedBlocks = LessonContentBlockParser.parseBlocks(readerData.contents, AppLanguage.ENGLISH)
    assertTrue(parsedBlocks.none { it is ParsedLessonBlock.Malformed || it is ParsedLessonBlock.Unsupported })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.LocalImage && it.assetPath == "assets/diagram_test.png" })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.Table })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.Example })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.Quote })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.BulletList && it.title.contains("Key Takeaways") })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.BulletList && it.title.contains("Glossary") })
    assertTrue(parsedBlocks.any { it is ParsedLessonBlock.BulletList && it.title.contains("References") })

    // Verify persisted offline image asset inside app-private directory
    val savedAsset = File(assetsRootDir, "assets/diagram_test.png")
    assertTrue(savedAsset.exists() && savedAsset.isFile)
    assertEquals(sha256Hex(minimalPngBytes()), sha256Hex(savedAsset.readBytes()))

    // Verify 20Q & 30Q assessments launch cleanly
    val startQuiz = assessmentRepo.startOrResumeAssessment("M01_l1_quiz")
    assertNotNull(startQuiz)
    val detailQuiz = assessmentRepo.observeAssessmentDetail("M01_l1_quiz").first { it !is AssessmentDetailState.Loading }
    assertTrue("Expected Success, got $detailQuiz", detailQuiz is AssessmentDetailState.Success)
    assertEquals(20, (detailQuiz as AssessmentDetailState.Success).data.activeSessionState?.orderedQuestions?.size)
  }

  @Test
  fun modularZipUpdate_v1ToV2_preservesLearnerProgressAttemptsBookmarksNotesAndPrefs() = runBlocking {
    val v1Mod1 = buildModularModuleJson(
      moduleId = "M01",
      moduleOrder = 1,
      stageId = "S01",
      moduleVersion = 1,
      includeLesson2 = true,
      lesson1Updated = false,
      includeChapterExam = false,
    )
    val v1Zip = createModularZipFile(
      fileName = "course_v1.zip",
      versionCode = 1,
      versionName = "1.0.0",
      modules = listOf("M01" to v1Mod1),
    )

    val v1Report = (contentRepo.readAndValidateSafUri(Uri.fromFile(v1Zip)) as SafPackageValidationOutcome.Validated).report
    assertTrue(contentRepo.importValidatedPackage(v1Report) is PackageImportExecutionResult.Succeeded)

    // Learner activity on v1
    prefs.updateStudyPreferences(StudyPreferences(compactStudyMode = true, reminderLeadMinutes = 15))
    database.learnerProgressDao().upsertLocalLearnerConfig(
      LocalLearnerConfigEntity(id = 1, dailyTargetMinutes = 40, preferredLanguage = "en", updatedAt = fakeClockMillis)
    )
    learningRepo.saveTodayTarget(targetMinutes = 40, targetLessons = 2)
    learningRepo.addReminder("Evening Instagram Audit", 19, 30)

    // Complete Lesson 1 (mark end reached + practical exercise completed first) and partly study + bookmark + note Lesson 2
    learningRepo.recordReadingProgress(
      lessonId = "M01_lesson_1",
      lastReadBlockIndex = 10,
      lastReadContentId = null,
      lastScrollOffset = 0,
      totalBlocks = 11,
      reachedEnd = true,
      additionalTimeSpentSeconds = 120,
    )
    assertTrue(learningRepo.setPracticalExerciseCompleted("M01_lesson_1", "M01_l1_ex_1", completed = true))
    assertTrue(learningRepo.completeLesson("M01_lesson_1", confirmed = true, additionalTimeSpentSeconds = 300) is LessonCompletionOutcome.Completed)
    learningRepo.recordReadingProgress(
      lessonId = "M01_lesson_2",
      lastReadBlockIndex = 1,
      lastReadContentId = null,
      lastScrollOffset = 120,
      totalBlocks = 3,
      reachedEnd = false,
      additionalTimeSpentSeconds = 95,
    )
    learningRepo.setBookmarked("M01_lesson_2", bookmarked = true)
    learningRepo.addLessonNote("M01_lesson_2", "Keep this checklist saved.")

    // Take and submit v1 assessment
    assessmentRepo.startOrResumeAssessment("M01_l1_quiz")
    val detailV1Quiz = assessmentRepo.observeAssessmentDetail("M01_l1_quiz").first { it !is AssessmentDetailState.Loading }
    val preparedQuestions = (detailV1Quiz as AssessmentDetailState.Success)
      .data.activeSessionState!!.orderedQuestions
    for (pq in preparedQuestions) {
      assessmentRepo.selectAnswer("M01_l1_quiz", pq.question.questionId, "${pq.question.questionId}__A")
    }
    val submitOutcome = assessmentRepo.submitAssessment("M01_l1_quiz")
    assertTrue(submitOutcome is AssessmentSubmitOutcome.Submitted)
    val v1AttemptId = (submitOutcome as AssessmentSubmitOutcome.Submitted).attemptId

    // Build v2 ZIP: updates Lesson 1 & Quiz question 1, deprecates Lesson 2, adds M02
    fakeClockMillis += 10_000L
    val v2Mod1 = buildModularModuleJson(
      moduleId = "M01",
      moduleOrder = 1,
      stageId = "S01",
      moduleVersion = 2,
      includeLesson2 = false, // deprecated in v2
      lesson1Updated = true,
      includeChapterExam = false,
    )
    val v2Mod2 = buildModularModuleJson(
      moduleId = "M02",
      moduleOrder = 2,
      stageId = "S02",
      moduleVersion = 1,
      includeLesson2 = false,
      includeChapterExam = false,
    )
    val v2Zip = createModularZipFile(
      fileName = "course_v2.zip",
      versionCode = 2,
      versionName = "1.1.0",
      modules = listOf("M01" to v2Mod1, "M02" to v2Mod2),
    )

    val v2Outcome = contentRepo.readAndValidateSafUri(Uri.fromFile(v2Zip))
    assertTrue(v2Outcome is SafPackageValidationOutcome.Validated)
    val v2Report = (v2Outcome as SafPackageValidationOutcome.Validated).report
    assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, v2Report.compatibilityStatus)
    assertTrue(v2Report.isImportAllowed)
    assertTrue((v2Report.diffResult?.modifiedCount ?: 0) > 0)
    assertTrue((v2Report.diffResult?.newlyDeprecatedCount ?: 0) > 0)
    assertTrue((v2Report.diffResult?.newCount ?: 0) > 0)

    val v2Exec = contentRepo.importValidatedPackage(v2Report)
    assertTrue("Expected v2 Succeeded, got $v2Exec", v2Exec is PackageImportExecutionResult.Succeeded)
    assertTrue((v2Exec as PackageImportExecutionResult.Succeeded).isPackageUpdate)

    // Verify all learner records preserved
    val studyPrefs = prefs.appPreferences.first().studyPreferences
    assertTrue(studyPrefs.compactStudyMode)
    assertEquals(15, studyPrefs.reminderLeadMinutes)
    assertEquals(1, learningRepo.observeReminders().first().size)
    assertEquals(40, learningRepo.observeTodayPlan().first()?.targetMinutes)

    val l1Progress = database.learnerProgressDao().getLessonProgressOnce("M01_lesson_1")
    assertEquals(LessonProgressStatus.COMPLETED.storageKey, l1Progress?.status)

    val l2Reader = curriculumRepo.observeLessonReader("M01_lesson_2").first { it !is CurriculumResourceState.Loading }
    assertTrue("Expected Success, got $l2Reader", l2Reader is CurriculumResourceState.Success)
    val l2Data = (l2Reader as CurriculumResourceState.Success).data
    assertTrue(l2Data.isDeprecatedArchive)
    assertTrue(l2Data.isBookmarked)
    assertEquals(1, l2Data.notes.size)
    assertEquals("Keep this checklist saved.", l2Data.notes.first().noteText)

    val attemptDetail = assessmentRepo.observeAttemptResult(v1AttemptId).first { it !is AssessmentAttemptDetailState.Loading }
    assertTrue("Expected Success, got $attemptDetail", attemptDetail is AssessmentAttemptDetailState.Success)
    val attemptReady = (attemptDetail as AssessmentAttemptDetailState.Success).data
    assertEquals(100, attemptReady.attempt.scorePercent)
    assertEquals(20, attemptReady.questionReviews.size)

    // Check duplicate v2, checksum conflict at v2, and downgrade v1
    val dupReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(v2Zip)) as SafPackageValidationOutcome.Validated).report
    assertEquals(ImportCompatibilityStatus.EXACT_DUPLICATE, dupReport.compatibilityStatus)
    assertFalse(dupReport.isImportAllowed)

    val conflictZip = createModularZipFile(
      fileName = "course_v2_modified.zip",
      versionCode = 2,
      versionName = "1.1.0-alt",
      modules = listOf("M01" to v2Mod1, "M02" to v2Mod2),
    )
    val conflictReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(conflictZip)) as SafPackageValidationOutcome.Validated).report
    assertEquals(ImportCompatibilityStatus.SAME_VERSION_CHECKSUM_CONFLICT, conflictReport.compatibilityStatus)
    assertFalse(conflictReport.isImportAllowed)

    val olderReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(v1Zip)) as SafPackageValidationOutcome.Validated).report
    assertEquals(ImportCompatibilityStatus.OLDER_VERSION_REJECTED, olderReport.compatibilityStatus)
    assertFalse(olderReport.isImportAllowed)
  }

  @Test
  fun security_zipSlipTraversalAndAbsolutePaths_areBlockedCleanly() = runBlocking {
    val maliciousNames = listOf(
      "../../evil.json",
      "/etc/passwd.json",
      "modules/../../escape.json",
      "modules\\win.json",
      "C:/abs/mod.json",
    )
    for ((idx, entryName) in maliciousNames.withIndex()) {
      val badZip = writeRawCustomZip(
        fileName = "zip_slip_$idx.zip",
        entries = listOf(
          RawZipEntrySpec("manifest.json", "{}".toByteArray()),
          RawZipEntrySpec(entryName, "{}".toByteArray()),
        ),
      )
      val outcome = contentRepo.readAndValidateSafUri(Uri.fromFile(badZip))
      assertTrue("Expected ReadFailure for '$entryName', got $outcome", outcome is SafPackageValidationOutcome.ReadFailure)
      assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (outcome as SafPackageValidationOutcome.ReadFailure).failure.errorCode)
    }
    assertTrue(database.contentManagementDao().getAllContentPackagesOnce().isEmpty())
    assertNoStagingLeaks()
  }

  @Test
  fun security_disallowedExtensionsSymlinksAndEncryptedEntries_areRejected() = runBlocking {
    val executableExts = listOf("modules/payload.dex", "scripts/run.sh", "bin/evil.exe", "web/index.html", "code/x.js")
    for ((idx, name) in executableExts.withIndex()) {
      val zip = createModularZipFile(
        fileName = "exec_$idx.zip",
        modules = listOf("M01" to buildModularModuleJson(moduleId = "M01", moduleOrder = 1)),
        extraZipEntries = mapOf(name to "payload".toByteArray()),
      )
      val res = contentRepo.readAndValidateSafUri(Uri.fromFile(zip))
      assertTrue("Expected ReadFailure for $name", res is SafPackageValidationOutcome.ReadFailure)
      assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (res as SafPackageValidationOutcome.ReadFailure).failure.errorCode)
    }

    // Unix symlink entry (S_IFLNK = 0xA000 shifted to upper 16 bits of externalAttributes)
    val symlinkZip = writeRawCustomZip(
      fileName = "symlink.zip",
      entries = listOf(
        RawZipEntrySpec("manifest.json", "{}".toByteArray()),
        RawZipEntrySpec(
          name = "modules/module_01.json",
          payload = "/etc/passwd".toByteArray(),
          versionMadeBy = 0x031E,
          externalAttributes = (0xA000 shl 16),
        ),
      ),
    )
    val symRes = contentRepo.readAndValidateSafUri(Uri.fromFile(symlinkZip))
    assertTrue(symRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (symRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // Encrypted entry via GPBF bit 0 AND AES compression method 99
    val encryptedZip = writeRawCustomZip(
      fileName = "encrypted.zip",
      entries = listOf(
        RawZipEntrySpec("manifest.json", "{}".toByteArray(), gpbf = 0x0001),
      ),
    )
    val encRes = contentRepo.readAndValidateSafUri(Uri.fromFile(encryptedZip))
    assertTrue(encRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (encRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    val aesZip = writeRawCustomZip(
      fileName = "aes_encrypted.zip",
      entries = listOf(
        RawZipEntrySpec("manifest.json", "{}".toByteArray(), compressionMethod = 99),
      ),
    )
    val aesRes = contentRepo.readAndValidateSafUri(Uri.fromFile(aesZip))
    assertTrue(aesRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (aesRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    assertNoStagingLeaks()
  }

  @Test
  fun security_zipBombRatioUncompressedAndEntryLimits_areEnforced() = runBlocking {
    // 1. Compression ratio bomb (>100:1 on >4096 bytes)
    val bombFile = File(tempFolder.root, "ratio_bomb.zip")
    ZipOutputStream(bombFile.outputStream()).use { zos ->
      zos.putNextEntry(ZipEntry("manifest.json"))
      zos.write("{}".toByteArray())
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("modules/module_01.json"))
      zos.write(ByteArray(500_000) { 'A'.code.toByte() })
      zos.closeEntry()
    }
    val ratioRes = contentRepo.readAndValidateSafUri(Uri.fromFile(bombFile))
    assertTrue(ratioRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (ratioRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // 2. Entry count > 256 rejected by default extractor
    val manyEntriesZip = File(tempFolder.root, "too_many_entries.zip")
    ZipOutputStream(manyEntriesZip.outputStream()).use { zos ->
      zos.putNextEntry(ZipEntry("manifest.json"))
      zos.write("{}".toByteArray())
      zos.closeEntry()
      for (i in 1..260) {
        zos.putNextEntry(ZipEntry("assets/icon_$i.png"))
        zos.write(byteArrayOf(1, 2, 3, 4))
        zos.closeEntry()
      }
    }
    val manyRes = contentRepo.readAndValidateSafUri(Uri.fromFile(manyEntriesZip))
    assertTrue(manyRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (manyRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // 3. Explicit extractor uncompressed byte limit check
    val boundedZip = createModularZipFile(
      fileName = "bounded_size_check.zip",
      modules = listOf("M01" to buildModularModuleJson(moduleId = "M01", moduleOrder = 1)),
    )
    val tightExtractor = SafeZipPackageExtractor(
      stagingParentDir = File(context.cacheDir, "fadmin_zip_staging"),
      maxTotalUncompressedBytes = 1024L,
    )
    val tightRes = boundedZip.inputStream().use { tightExtractor.extractFromStream(it) }
    assertTrue(tightRes is ZipExtractionResult.Failure)
    assertEquals(SafReadErrorCode.FILE_TOO_LARGE, (tightRes as ZipExtractionResult.Failure).errorCode)

    // 4. Empty & corrupt ZIP archive checks
    val emptyZip = File(tempFolder.root, "empty.zip").apply { writeBytes(ByteArray(0)) }
    val emptyRes = contentRepo.readAndValidateSafUri(Uri.fromFile(emptyZip))
    assertTrue(emptyRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.EMPTY_FILE, (emptyRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    val corruptZip = File(tempFolder.root, "corrupt.zip").apply { writeText("not-a-valid-zip-stream") }
    val corruptRes = contentRepo.readAndValidateSafUri(Uri.fromFile(corruptZip))
    assertTrue(corruptRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_INVALID_ARCHIVE, (corruptRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    assertNoStagingLeaks()
  }

  @Test
  fun validation_sha256Utf8UnlistedMissingDuplicateAndCompleteCourseChecks_enforceReferenceSpec() = runBlocking {
    val validMod = buildModularModuleJson(moduleId = "M01", moduleOrder = 1, includeChapterExam = false)

    // 1. Missing manifest.json
    val noManifestZip = createModularZipFile(
      fileName = "no_manifest.zip",
      modules = listOf("M01" to validMod),
      omitManifest = true,
    )
    val noManifestRes = contentRepo.readAndValidateSafUri(Uri.fromFile(noManifestZip))
    assertTrue(noManifestRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_MISSING_ENTRY, (noManifestRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // 2. Invalid UTF-8 bytes inside module JSON
    val badUtf8Zip = createModularZipFile(
      fileName = "bad_utf8.zip",
      modules = listOf("M01" to validMod),
      extraZipEntries = emptyMap(),
    )
    // Rewrite zip cleanly with invalid UTF-8 in module_01
    val rawBadUtf8Zip = File(tempFolder.root, "raw_bad_utf8.zip")
    ZipOutputStream(rawBadUtf8Zip.outputStream()).use { zos ->
      zos.putNextEntry(ZipEntry("manifest.json"))
      zos.write("{\"schemaVersion\":1}".toByteArray())
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("modules/module_01.json"))
      zos.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0xFD.toByte()))
      zos.closeEntry()
    }
    badUtf8Zip.delete()
    val utf8Res = contentRepo.readAndValidateSafUri(Uri.fromFile(rawBadUtf8Zip))
    assertTrue(utf8Res is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.INVALID_UTF8, (utf8Res as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // 3. SHA-256 mismatch
    val shaZip = createModularZipFile(
      fileName = "sha_mismatch.zip",
      modules = listOf("M01" to validMod),
      tamperFirstModuleSha = true,
    )
    val shaReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(shaZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(shaReport.isImportAllowed)
    assertTrue(shaReport.errorDiagnostics.any { it.code == "MODULE_SHA256_MISMATCH" })

    // 4. Unlisted extra module file
    val unlistedZip = createModularZipFile(
      fileName = "unlisted_mod.zip",
      modules = listOf("M01" to validMod),
      extraZipEntries = mapOf("modules/module_99.json" to validMod.toByteArray()),
    )
    val unlistedReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(unlistedZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(unlistedReport.isImportAllowed)
    assertTrue(unlistedReport.errorDiagnostics.any { it.code == "UNLISTED_MODULE_FILE" })

    // 5. Missing declared module file
    val missingModZip = createModularZipFile(
      fileName = "missing_mod.zip",
      modules = emptyList(),
      manifestModuleRefsOverride = listOf(Triple("M01", 1, "modules/module_01.json")),
    )
    val missingModReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(missingModZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(missingModReport.isImportAllowed)
    assertTrue(missingModReport.errorDiagnostics.any { it.code == "MISSING_MODULE_FILE" })

    // 6. Missing asset referenced in lesson
    val missingAssetZip = createModularZipFile(
      fileName = "missing_asset.zip",
      modules = listOf("M01" to validMod),
      assets = emptyMap(),
      includeManifestAssetList = false,
    )
    val missingAssetReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(missingAssetZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(missingAssetReport.isImportAllowed)
    assertTrue(missingAssetReport.errorDiagnostics.any { it.code == "MISSING_ZIP_ASSET" })

    // 7. isCompleteCourse=true with < 12 modules rejected
    val incompleteZip = createModularZipFile(
      fileName = "incomplete_course.zip",
      modules = listOf("M01" to validMod),
      isCompleteCourse = true,
    )
    val incompleteReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(incompleteZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(incompleteReport.isImportAllowed)
    assertTrue(incompleteReport.errorDiagnostics.any { it.code == "INCOMPLETE_COURSE_MODULES" })

    // 8. Duplicate sectionId, termId, referenceId, optionId
    val dupIdsMod = buildModularModuleJson(
      moduleId = "M01",
      moduleOrder = 1,
      includeChapterExam = false,
      duplicateSectionId = true,
      duplicateGlossaryTermId = true,
      duplicateReferenceId = true,
      duplicateOptionId = true,
    )
    val dupIdsZip = createModularZipFile(fileName = "dup_ids.zip", modules = listOf("M01" to dupIdsMod))
    val dupIdsReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(dupIdsZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(dupIdsReport.isImportAllowed)
    val codes = dupIdsReport.errorDiagnostics.map { it.code }.toSet()
    assertTrue("Expected DUPLICATE_SECTION_ID in $codes", "DUPLICATE_SECTION_ID" in codes)
    assertTrue("Expected DUPLICATE_GLOSSARY_TERM_ID in $codes", "DUPLICATE_GLOSSARY_TERM_ID" in codes)
    assertTrue("Expected DUPLICATE_REFERENCE_ID in $codes", "DUPLICATE_REFERENCE_ID" in codes)
    assertTrue("Expected DUPLICATE_OPTION_ID in $codes", "DUPLICATE_OPTION_ID" in codes)
  }

  @Test
  fun atomicRollback_transactionFailure_leavesDatabaseAndAssetDirClean() = runBlocking {
    val mod1 = buildModularModuleJson(moduleId = "M01", moduleOrder = 1, includeChapterExam = false)
    val zipFile = createModularZipFile(
      fileName = "rollback_test.zip",
      modules = listOf("M01" to mod1),
      assets = mapOf("assets/diagram_test.png" to minimalPngBytes()),
    )

    val report = (contentRepo.readAndValidateSafUri(Uri.fromFile(zipFile)) as SafPackageValidationOutcome.Validated).report
    assertTrue(report.isImportAllowed)

    val execResult = contentRepo.importValidatedPackage(report) {
      throw IllegalStateException("Simulated atomic transaction abort")
    }
    assertTrue(execResult is PackageImportExecutionResult.Failed)
    assertTrue(database.contentManagementDao().getAllContentPackagesOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllCourseIdsOnce().isEmpty())
    assertFalse(File(assetsRootDir, "assets/diagram_test.png").exists())

    val history = contentRepo.observeImportHistory().first()
    assertTrue(history.any { it.status == ContentPackageContract.STATUS_FAILED })
  }

  @Test
  fun legacySingleJsonCompatibility_remainsIntactAlongsideZipImport() = runBlocking {
    val mod1 = buildModularModuleJson(moduleId = "M01", moduleOrder = 1, includeChapterExam = false)
    val zipFile = createModularZipFile(fileName = "compat_check.zip", modules = listOf("M01" to mod1))

    // Legacy readJsonFile strictly rejects .zip files as before
    val legacyZipRead = safReader.readJsonFile(Uri.fromFile(zipFile))
    assertTrue(legacyZipRead is SafReadResult.Failure)
    assertEquals(SafReadErrorCode.UNSUPPORTED_FILE_TYPE, (legacyZipRead as SafReadResult.Failure).errorCode)

    // Unified SAF read accepts standard single-file .json packages
    val singleJsonFile = File(tempFolder.root, "legacy_single.json").apply {
      writeText(
        """
        {
          "schemaVersion": 1,
          "packageId": "pkg_legacy_json",
          "packageKey": "fadmin_legacy_single_json",
          "versionCode": 1,
          "versionName": "1.0.0",
          "minSupportedAppVersion": 1,
          "title": "Legacy JSON Course",
          "titleFa": "دوره JSON تک‌فایلی",
          "description": "Legacy single JSON check",
          "descriptionFa": "بررسی فایل تکی قدیمی",
          "courses": [
            {
              "courseId": "course_legacy_1",
              "title": "Legacy Course",
              "titleFa": "دوره قدیمی",
              "subtitle": "Sub",
              "subtitleFa": "زیرعنوان",
              "levels": [
                {
                  "levelId": "lvl_1",
                  "levelNumber": 1,
                  "title": "Level 1",
                  "titleFa": "سطح ۱",
                  "modules": [
                    {
                      "moduleId": "mod_leg_1",
                      "title": "Module 1",
                      "titleFa": "ماژول ۱",
                      "chapters": [
                        {
                          "chapterId": "ch_leg_1",
                          "title": "Chapter 1",
                          "titleFa": "فصل ۱",
                          "lessons": [
                            {
                              "lessonId": "lsn_leg_1",
                              "title": "Lesson 1",
                              "titleFa": "درس ۱",
                              "difficulty": "beginner",
                              "estimatedMinutes": 10,
                              "contentBlocks": [
                                {
                                  "contentId": "blk_leg_1",
                                  "blockType": "paragraph",
                                  "bodyText": "Legacy paragraph.",
                                  "bodyTextFa": "پاراگراف قدیمی."
                                }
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
          ]
        }
        """.trimIndent()
      )
    }

    val outcome = contentRepo.readAndValidateSafUri(Uri.fromFile(singleJsonFile))
    assertTrue("Expected Validated legacy JSON, got $outcome", outcome is SafPackageValidationOutcome.Validated)
    val report = (outcome as SafPackageValidationOutcome.Validated).report
    assertEquals(ContentPackageContract.FORMAT_SINGLE_JSON, report.sourceFormat)
    assertTrue(report.isImportAllowed)
    val installRes = contentRepo.importValidatedPackage(report)
    assertTrue(installRes is PackageImportExecutionResult.Succeeded)
  }

  @Test
  fun uiFlow_jsonImportScreen_picksModularZipShowsPreviewAndImportsAtomically() {
    runBlocking { prefs.setHasSeenWelcome(true) }
    val mod1 = buildModularModuleJson(moduleId = "M01", moduleOrder = 1, includeChapterExam = false)
    val zipFile = createModularZipFile(
      fileName = "ui_preview_course.zip",
      modules = listOf("M01" to mod1),
    )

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

    // Trigger SAF selection of the modular .zip archive
    workspaceVm.onJsonFileSelected(Uri.fromFile(zipFile))
    composeRule.waitUntil(8_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.PreviewReady
    }

    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_file_card"))
    composeRule.onNodeWithText("ui_preview_course.zip").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportFormatZipBadge).assertIsDisplayed()

    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_preview_card"))
    composeRule.onNodeWithText("Official ZIP Academy Course").assertIsDisplayed()

    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsEnabled().performClick()
    composeRule.onNodeWithTag("json_import_dialog_confirm_btn").performClick()

    composeRule.waitUntil(8_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_success_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportSuccessTitle).assertIsDisplayed()
  }
}
