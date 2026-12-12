package com.example

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import com.example.core.localization.PersianFAdminStrings
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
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
import com.example.domain.contentimport.AndroidSafJsonFileReader
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafReadErrorCode
import com.example.domain.contentimport.ZipPackageContract
import com.example.domain.lesson.LessonContentBlockParser
import com.example.domain.lesson.ParsedLessonBlock
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.screens.learning.LessonContentBlockView
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.JsonImportStage
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminStandardV2ZipImportTest {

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

  private var fakeClockMillis: Long = 1_795_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.cacheDir, "fadmin_zip_staging").deleteRecursively()
    assetsRootDir = File(context.filesDir, "imported_course_assets").apply {
      deleteRecursively()
      mkdirs()
    }
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val dsFile = tempFolder.newFile("fadmin_v2_import_prefs.preferences_pb")
    prefs = AppPreferencesDataStore(
      PreferenceDataStoreFactory.create(scope = dsScope) { dsFile },
    )
    safReader = AndroidSafJsonFileReader(context)
    rebuildRepositories(database)
  }

  private fun rebuildRepositories(db: FAdminDatabase) {
    contentRepo = ContentPackageRepository(
      contentManagementDao = db.contentManagementDao(),
      curriculumDao = db.curriculumDao(),
      database = db,
      safJsonFileReader = safReader,
      clockMillis = { fakeClockMillis },
      learnerProgressDao = db.learnerProgressDao(),
      importedAssetsRootDir = assetsRootDir,
    )
    learningRepo = LearningRepository(
      curriculumDao = db.curriculumDao(),
      learnerProgressDao = db.learnerProgressDao(),
      clockMillis = { fakeClockMillis },
      database = db,
    )
    curriculumRepo = OfflineCurriculumRepository(
      curriculumDao = db.curriculumDao(),
      learnerProgressDao = db.learnerProgressDao(),
    )
    assessmentRepo = AssessmentRepository(
      curriculumDao = db.curriculumDao(),
      learnerProgressDao = db.learnerProgressDao(),
      database = db,
      clockMillis = { fakeClockMillis },
    )
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
    dsScope.cancel()
    if (database.isOpen) {
      database.close()
    }
    File(context.cacheDir, "fadmin_zip_staging").deleteRecursively()
    assetsRootDir.deleteRecursively()
  }

  private fun resolveSampleAsset(fileName: String): File {
    val candidates = listOf(
      File("public/assets/aistudio/$fileName"),
      File("../public/assets/aistudio/$fileName"),
      File("/app/applet/public/assets/aistudio/$fileName"),
      File("/public/assets/aistudio/$fileName"),
    )
    return candidates.firstOrNull { it.isFile }
      ?: error("Sample asset '$fileName' not found in candidates: ${candidates.map { it.path }}")
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }

  private fun assertNoStagingLeaks() {
    val stagingDir = File(context.cacheDir, "fadmin_zip_staging")
    val children = stagingDir.listFiles().orEmpty()
    assertTrue("Expected zero leftover staging dirs, found ${children.map { it.name }}", children.isEmpty())
  }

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

  private fun buildRealSampleV2Zip(fileName: String = "F_ADMIN_SAMPLE_MODULE_01_WITH_IMAGE.zip"): Triple<File, ByteArray, ByteArray> {
    val standardFile = resolveSampleAsset("F_ADMIN_JSON_STANDARD_V2_a187bc02.json")
    val moduleFile = resolveSampleAsset("F_ADMIN_SAMPLE_MODULE_01_c58ba8fd.json")
    val imageFile = resolveSampleAsset("F_ADMIN_SAMPLE_PROFILE_IMAGE_90585d1d.png")

    val moduleBytes = moduleFile.readBytes()
    val imageBytes = imageFile.readBytes()
    assertEquals(
      "c58ba8fd9907dd0a43401c95012a72c6dbe1257c9248fd90a35af14d177c384f",
      sha256Hex(moduleBytes),
    )
    assertEquals(
      "90585d1d7f3b9f24fdf1ddd1b8885bf743afd758b5fb4e5f886c0ef50d453391",
      sha256Hex(imageBytes),
    )
    assertEquals(2_015_363, imageBytes.size)

    val standardObj = Json.parseToJsonElement(standardFile.readText(StandardCharsets.UTF_8)).jsonObject
    val manifestExample = standardObj["manifestExample"]!!.jsonObject
    val manifestBytes = Json.encodeToString(JsonObject.serializer(), manifestExample)
      .toByteArray(StandardCharsets.UTF_8)

    val zipFile = File(tempFolder.root, fileName)
    ZipOutputStream(zipFile.outputStream()).use { zos ->
      zos.putNextEntry(ZipEntry("manifest.json"))
      zos.write(manifestBytes)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("modules/module_01.json"))
      zos.write(moduleBytes)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("assets/sample_instagram_profile.png"))
      zos.write(imageBytes)
      zos.closeEntry()
    }
    return Triple(zipFile, moduleBytes, imageBytes)
  }

  private fun buildV2QuestionsJson(prefix: String, count: Int, duplicateFirstOptionId: Boolean = false): String {
    val difficulties = if (count == 30) {
      List(6) { "easy" } + List(9) { "medium" } + List(6) { "difficult" } + List(9) { "challenging" }
    } else {
      List(4) { "easy" } + List(6) { "medium" } + List(4) { "difficult" } + List(6) { "challenging" }
    }
    return (1..count).joinToString(",") { idx ->
      val diff = difficulties[idx - 1]
      val secondOptId = if (duplicateFirstOptionId && idx == 1) "A" else "B"
      """
      {
        "questionId": "${prefix}-Q${idx.toString().padStart(2, '0')}",
        "difficulty": "$diff",
        "prompt": "پرسش فارسی شماره $idx برای $prefix؟",
        "options": [
          { "optionId": "A", "text": "گزینه الف $idx" },
          { "optionId": "$secondOptId", "text": "گزینه ب $idx" },
          { "optionId": "C", "text": "گزینه ج $idx" },
          { "optionId": "D", "text": "گزینه د $idx" }
        ],
        "correctOptionId": "A",
        "explanation": "توضیح تشریحی فارسی شماره $idx."
      }
      """.trimIndent()
    }
  }

  private fun buildSyntheticV2ModuleJson(
    moduleId: String,
    order: Int,
    courseId: String = "f_admin_v2_course",
    moduleVersion: Int = 1,
    learningStageId: String = "S01",
    includeImage: Boolean = false,
    imageAssetId: String = "IMG-$moduleId-001",
    imagePath: String = "assets/${moduleId.lowercase()}.png",
    imageMimeType: String = "image/png",
    lessonTitleSuffix: String = "",
    duplicateSectionId: Boolean = false,
    duplicateQuestionId: Boolean = false,
    includeChapterExam: Boolean = (order == 1),
  ): String {
    val sec1Id = "$moduleId-C01-L01-S01"
    val sec2Id = if (duplicateSectionId) sec1Id else "$moduleId-C01-L01-S02"
    val imageBlock = if (includeImage) {
      """,
      {
        "type": "image",
        "assetId": "$imageAssetId",
        "path": "$imagePath",
        "mimeType": "$imageMimeType",
        "altText": "تصویر نمونه فارسی برای $moduleId",
        "caption": "بازسازی آموزشی نمونه برای $moduleId"
      }"""
    } else ""
    val chapterExamJson = if (includeChapterExam) {
      """,
      "chapterExam": {
        "assessmentId": "$moduleId-C01-EXAM",
        "type": "chapter_exam",
        "questionCount": 30,
        "difficultyDistribution": { "easy": 6, "medium": 9, "difficult": 6, "challenging": 9 },
        "questions": [ ${buildV2QuestionsJson("$moduleId-EX", 30)} ]
      }"""
    } else ""
    val qPrefix = if (duplicateQuestionId) "DUP-Q" else "$moduleId-QZ"
    return """
    {
      "schemaVersion": 2,
      "courseId": "$courseId",
      "moduleId": "$moduleId",
      "moduleVersion": $moduleVersion,
      "order": $order,
      "title": "عنوان فارسی ماژول $moduleId",
      "description": "توضیح فارسی ماژول $moduleId",
      "learningStageId": "$learningStageId",
      "learningObjectives": ["هدف فارسی ماژول $moduleId"],
      "prerequisites": [],
      "chapters": [
        {
          "chapterId": "$moduleId-C01",
          "order": 1,
          "title": "فصل اول $moduleId",
          "description": "شرح فصل اول $moduleId",
          "learningObjectives": ["هدف فصل $moduleId"],
          "estimatedMinutes": 45,
          "lessons": [
            {
              "lessonId": "$moduleId-C01-L01",
              "order": 1,
              "title": "درس اول $moduleId$lessonTitleSuffix",
              "estimatedMinutes": 25,
              "difficulty": "professional_mastery",
              "learningObjectives": ["هدف درس $moduleId"],
              "sections": [
                {
                  "sectionId": "$sec1Id",
                  "order": 1,
                  "heading": "بخش اول $moduleId",
                  "blocks": [
                    { "type": "paragraph", "text": "متن آموزشی فارسی در ماژول $moduleId." },
                    { "type": "bullet_list", "items": ["نکته یک", "نکته دو"] },
                    { "type": "numbered_list", "items": ["گام نخست", "گام دوم"] },
                    { "type": "callout", "variant": "key_point", "text": "نکته کلیدی ماژول $moduleId." },
                    { "type": "table", "columns": ["ستون ۱", "ستون ۲"], "rows": [["مقدار ۱", "مقدار ۲"]] },
                    { "type": "example", "title": "مثال کاربردی", "content": "شرح مثال فارسی." },
                    { "type": "case_study", "title": "مطالعه موردی", "scenario": "سناریوی نمونه", "analysis": "تحلیل نمونه" },
                    { "type": "quote", "text": "وضوح پیام کلید موفقیت است.", "attribution": "راهنمای آموزشی" },
                    { "type": "steps", "items": ["بررسی", "اجرا", "تحلیل"] }$imageBlock
                  ]
                },
                {
                  "sectionId": "$sec2Id",
                  "order": 2,
                  "heading": "جمع‌بندی بخش",
                  "blocks": [
                    { "type": "paragraph", "text": "مرور نکات بخش دوم ماژول $moduleId." }
                  ]
                }
              ],
              "glossary": [
                { "termId": "$moduleId-G-001", "term": "تعامل", "definition": "پاسخ‌گویی فعال مخاطب به محتوا." }
              ],
              "keyTakeaways": ["خلاصه کاربردی $moduleId"],
              "practicalExercises": [
                {
                  "exerciseId": "$moduleId-EX01",
                  "title": "تمرین عملی $moduleId",
                  "instructions": ["بخش نخست را بررسی کنید."],
                  "evaluationCriteria": ["دقت"],
                  "maxScore": 100
                }
              ],
              "references": [
                {
                  "referenceId": "$moduleId-REF-001",
                  "title": "Instagram Help Center",
                  "publisher": "Meta",
                  "url": "https://help.instagram.com/",
                  "sourceType": "official",
                  "accessedAt": "2026-12-12",
                  "notes": "منبع رسمی"
                }
              ],
              "assessment": {
                "assessmentId": "$moduleId-C01-L01-QZ",
                "type": "lesson_quiz",
                "questionCount": 20,
                "difficultyDistribution": { "easy": 4, "medium": 6, "difficult": 4, "challenging": 6 },
                "questions": [ ${buildV2QuestionsJson(qPrefix, 20)} ]
              }
            }
          ]$chapterExamJson
        }
      ]
    }
    """.trimIndent()
  }

  private fun writeV2Zip(
    fileName: String,
    packageType: String,
    packageId: String = "f_admin_v2_pkg",
    packageKey: String = "f_admin_curriculum",
    versionCode: Int = 1,
    versionName: String = "1.0.0",
    courseId: String = "f_admin_v2_course",
    moduleCount: Int? = null,
    modules: List<Triple<String, Int, String>>,
    assets: List<Triple<String, String, ByteArray>> = emptyList(),
    assetUsedBy: Map<String, List<String>> = emptyMap(),
    assetShaOverrides: Map<String, String> = emptyMap(),
    moduleShaOverrides: Map<String, String> = emptyMap(),
    omitEntries: Set<String> = emptySet(),
    extraEntries: Map<String, ByteArray> = emptyMap(),
  ): File {
    val modulesJson = buildJsonArray {
      modules.forEach { (modId, order, jsonStr) ->
        val rel = "modules/module_${order.toString().padStart(2, '0')}.json"
        val bytes = jsonStr.toByteArray(StandardCharsets.UTF_8)
        add(
          buildJsonObject {
            put("moduleId", JsonPrimitive(modId))
            put("order", JsonPrimitive(order))
            put("file", JsonPrimitive(rel))
            put("version", JsonPrimitive(versionCode))
            put("sha256", JsonPrimitive(moduleShaOverrides[modId] ?: sha256Hex(bytes)))
            put("required", JsonPrimitive(true))
          },
        )
      }
    }
    val assetsJson = buildJsonArray {
      assets.forEach { (assetId, relPath, bytes) ->
        val mime = when {
          relPath.endsWith(".jpg", true) || relPath.endsWith(".jpeg", true) -> "image/jpeg"
          relPath.endsWith(".webp", true) -> "image/webp"
          else -> "image/png"
        }
        add(
          buildJsonObject {
            put("assetId", JsonPrimitive(assetId))
            put("file", JsonPrimitive(relPath))
            put("mimeType", JsonPrimitive(mime))
            put("sizeBytes", JsonPrimitive(bytes.size))
            put("sha256", JsonPrimitive(assetShaOverrides[assetId] ?: sha256Hex(bytes)))
            val usedBy = assetUsedBy[assetId].orEmpty()
            if (usedBy.isNotEmpty()) {
              put("usedBy", buildJsonArray { usedBy.forEach { add(JsonPrimitive(it)) } })
            }
          },
        )
      }
    }
    val manifestObj = buildJsonObject {
      put("schemaVersion", JsonPrimitive(2))
      put("packageType", JsonPrimitive(packageType))
      put("packageId", JsonPrimitive(packageId))
      put("packageKey", JsonPrimitive(packageKey))
      put("versionCode", JsonPrimitive(versionCode))
      put("versionName", JsonPrimitive(versionName))
      put("minSupportedAppVersion", JsonPrimitive("1.0.0"))
      put("title", JsonPrimitive("بسته آموزشی استاندارد ۲"))
      put("description", JsonPrimitive("بسته تستی استاندارد نسخه ۲"))
      put("courseId", JsonPrimitive(courseId))
      put("courseVersion", JsonPrimitive("1.0.0"))
      if (moduleCount != null) {
        put("moduleCount", JsonPrimitive(moduleCount))
      }
      put("modules", modulesJson)
      put("assets", assetsJson)
    }

    val zipFile = File(tempFolder.root, fileName)
    ZipOutputStream(zipFile.outputStream()).use { zos ->
      if ("manifest.json" !in omitEntries) {
        zos.putNextEntry(ZipEntry("manifest.json"))
        zos.write(Json.encodeToString(JsonObject.serializer(), manifestObj).toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
      }
      modules.forEach { (_, order, jsonStr) ->
        val rel = "modules/module_${order.toString().padStart(2, '0')}.json"
        if (rel !in omitEntries) {
          zos.putNextEntry(ZipEntry(rel))
          zos.write(jsonStr.toByteArray(StandardCharsets.UTF_8))
          zos.closeEntry()
        }
      }
      assets.forEach { (_, relPath, bytes) ->
        if (relPath !in omitEntries) {
          zos.putNextEntry(ZipEntry(relPath))
          zos.write(bytes)
          zos.closeEntry()
        }
      }
      extraEntries.forEach { (name, bytes) ->
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return zipFile
  }

  private fun readAssetIndex(): Map<String, String> {
    val indexFile = File(assetsRootDir, ASSET_INDEX_FILE)
    if (!indexFile.isFile) return emptyMap()
    val obj = Json.parseToJsonElement(indexFile.readText(StandardCharsets.UTF_8)).jsonObject
    return obj.mapValues { (_, v) -> (v as JsonPrimitive).contentOrNull.orEmpty() }
  }

  @Test
  fun v2SampleModule01WithImageZip_importsViaSafAndRendersPersianAndImageInUi() {
    val (zipFile, _, expectedImageBytes) = buildRealSampleV2Zip()

    lateinit var imageBlock: ParsedLessonBlock.LocalImage
    runBlocking {
      val validationOutcome = contentRepo.readAndValidateSafUri(Uri.fromFile(zipFile))
      assertTrue("Expected Validated outcome, got $validationOutcome", validationOutcome is SafPackageValidationOutcome.Validated)
      val report = (validationOutcome as SafPackageValidationOutcome.Validated).report

      assertEquals(
        "Expected VALID without warnings, got verdict=${report.verdict}, diagnostics=${report.diagnostics}",
        PackageValidationVerdict.VALID,
        report.verdict,
      )
      assertTrue(report.isImportAllowed)
      assertEquals(ZipPackageContract.SCHEMA_VERSION_2, report.schemaVersion)
      assertEquals(ZipPackageContract.PACKAGE_TYPE_MODULE, report.packageType)
      assertEquals(1, report.previewSummary.modulesCount)
      assertEquals(1, report.previewSummary.chaptersCount)
      assertEquals(1, report.previewSummary.lessonsCount)
      assertEquals(2, report.previewSummary.assessmentsCount)
      assertEquals(1, report.previewSummary.lessonAssessmentsCount)
      assertEquals(1, report.previewSummary.chapterExamsCount)
      assertEquals(50, report.previewSummary.questionsCount)
      assertEquals(1, report.previewSummary.assetsCount)
      assertTrue(
        "Expected no MISSING_SECONDARY_TRANSLATION warnings in V2 Persian-only package",
        report.warningDiagnostics.none { it.code == "MISSING_SECONDARY_TRANSLATION" },
      )

      val execResult = contentRepo.importValidatedPackage(report)
      assertTrue("Expected Succeeded import, got $execResult", execResult is PackageImportExecutionResult.Succeeded)
      assertNoStagingLeaks()

      // Verify private offline asset + asset_index.json
      val storedPng = File(assetsRootDir, "assets/sample_instagram_profile.png")
      assertTrue("Expected stored PNG at ${storedPng.path}", storedPng.isFile)
      assertEquals(sha256Hex(expectedImageBytes), sha256Hex(storedPng.readBytes()))
      val assetIndex = readAssetIndex()
      assertEquals("assets/sample_instagram_profile.png", assetIndex["IMG-M01-PROFILE-001"])

      // Verify lesson & assessment persistence
      val readerState = curriculumRepo.observeLessonReader("M01-C01-L01").first { it !is CurriculumResourceState.Loading }
      assertTrue(readerState is CurriculumResourceState.Success)
      val readerData = (readerState as CurriculumResourceState.Success).data
      assertEquals("کالبدشکافی یک پروفایل حرفه‌ای", readerData.lessonNode.lesson.titleFa)
      assertEquals("professional_mastery", readerData.lessonNode.lesson.difficulty)

      val parsedFa = LessonContentBlockParser.parseBlocks(readerData.contents, AppLanguage.PERSIAN)
      imageBlock = parsedFa.filterIsInstance<ParsedLessonBlock.LocalImage>().single()
      assertEquals("IMG-M01-PROFILE-001", imageBlock.assetId)
      assertEquals("assets/sample_instagram_profile.png", imageBlock.assetPath)
      assertEquals("image/png", imageBlock.mimeType)

      // Seed RTL session flags before setting Compose content
      prefs.setHasSeenWelcome(true)
      prefs.setAppLanguage(AppLanguage.PERSIAN)
      database.learnerProgressDao().upsertLocalLearnerConfig(
        LocalLearnerConfigEntity(
          id = 1,
          dailyTargetMinutes = 30,
          preferredLanguage = AppLanguage.PERSIAN.code,
          updatedAt = fakeClockMillis,
        ),
      )
    }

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
      composeRule.onAllNodesWithTag("dashboard_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("dashboard_continue_lesson_card"))
    composeRule.onNodeWithTag("dashboard_continue_lesson_card").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_screen").fetchSemanticsNodes().isNotEmpty() &&
        composeRule.onAllNodesWithTag("lesson_reader_content_list").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onAllNodesWithText("کالبدشکافی یک پروفایل حرفه‌ای", substring = true)
      .onFirst()
      .assertIsDisplayed()
    val imgTag = "lesson_image_rendered_${imageBlock.contentId}"
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasTestTag(imgTag))
    composeRule.onNodeWithTag(imgTag).assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithTag("lesson_image_broken_${imageBlock.contentId}").fetchSemanticsNodes().isEmpty())

    // Verify Persian caption & subsequent blocks render
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasText("بازسازی تصویری آموزشی", substring = true))
    composeRule.onAllNodesWithText("بازسازی تصویری آموزشی", substring = true).onFirst().assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasText("ارزش پیشنهادی", substring = true))
    composeRule.onAllNodesWithText("ارزش پیشنهادی", substring = true).onFirst().assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list").performScrollToNode(hasText("Instagram Help Center", substring = true))
    composeRule.onAllNodesWithText("Instagram Help Center", substring = true).onFirst().assertIsDisplayed()

    // Verify 20Q lesson quiz and 30Q chapter exam launch and load cleanly
    runBlocking {
      assertNotNull(assessmentRepo.startOrResumeAssessment("M01-C01-L01-QZ"))
      val qzState = assessmentRepo.observeAssessmentDetail("M01-C01-L01-QZ").first { it !is AssessmentDetailState.Loading }
      assertEquals(20, (qzState as AssessmentDetailState.Success).data.activeSessionState?.orderedQuestions?.size)

      assertNotNull(assessmentRepo.startOrResumeAssessment("M01-C01-EXAM"))
      val exState = assessmentRepo.observeAssessmentDetail("M01-C01-EXAM").first { it !is AssessmentDetailState.Loading }
      assertEquals(30, (exState as AssessmentDetailState.Success).data.activeSessionState?.orderedQuestions?.size)
    }
  }

  @Test
  fun v2OfflinePersistenceAcrossSimulatedRestart_deletesSourceZip_rendersPersistedContentAndAssetIdLookup() = runBlocking {
    val (zipFile, _, _) = buildRealSampleV2Zip("restart_sample.zip")
    val dbFile = tempFolder.newFile("fadmin_v2_restart.db")

    // Session 1: file-backed Room DB, import ZIP, record completion & bookmark, delete source ZIP
    val db1 = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.path)
      .allowMainThreadQueries()
      .build()
    rebuildRepositories(db1)

    val validated = (contentRepo.readAndValidateSafUri(Uri.fromFile(zipFile)) as SafPackageValidationOutcome.Validated).report
    assertTrue(contentRepo.importValidatedPackage(validated) is PackageImportExecutionResult.Succeeded)
    learningRepo.recordReadingProgress(
      lessonId = "M01-C01-L01",
      lastReadBlockIndex = 5,
      lastReadContentId = null,
      lastScrollOffset = 0,
      totalBlocks = 6,
      reachedEnd = true,
      additionalTimeSpentSeconds = 120,
    )
    assertTrue(learningRepo.setPracticalExerciseCompleted("M01-C01-L01", "M01-C01-L01-EX01", completed = true))
    assertTrue(
      learningRepo.completeLesson("M01-C01-L01", confirmed = true, additionalTimeSpentSeconds = 300) is LessonCompletionOutcome.Completed,
    )
    learningRepo.setBookmarked("M01-C01-L01", bookmarked = true)

    // Delete source ZIP completely to guarantee zero external file dependency
    assertTrue(zipFile.delete())
    assertFalse(zipFile.exists())

    db1.close()
    viewModelStore.clear()

    // Session 2: reopen brand-new Room DB instance from disk completely offline
    val db2 = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.path)
      .allowMainThreadQueries()
      .build()
    try {
      rebuildRepositories(db2)

      val readerState = curriculumRepo.observeLessonReader("M01-C01-L01").first { it !is CurriculumResourceState.Loading }
      assertTrue(readerState is CurriculumResourceState.Success)
      val data = (readerState as CurriculumResourceState.Success).data
      assertTrue(data.isBookmarked)
      assertEquals(LessonProgressStatus.COMPLETED, data.lessonNode.status)

      // Verify English UI fallback does NOT produce blank Persian-only text
      val parsedEn = LessonContentBlockParser.parseBlocks(data.contents, AppLanguage.ENGLISH)
      assertTrue(LessonContentBlockParser.hasValidReadableContent(parsedEn))
      val firstParagraphEn = parsedEn.filterIsInstance<ParsedLessonBlock.Paragraph>().first()
      assertTrue(firstParagraphEn.text.contains("پروفایل نقطه تماس اولیه"))

      // Verify image renders purely from assetId -> asset_index.json even with empty assetPath
      val originalImg = parsedEn.filterIsInstance<ParsedLessonBlock.LocalImage>().single()
      val assetIdOnlyBlock = originalImg.copy(contentId = "asset_id_only_img", assetPath = "")
      composeRule.setContent {
        FAdminTheme(language = AppLanguage.PERSIAN) {
          CompositionLocalProvider {
            LessonContentBlockView(block = assetIdOnlyBlock)
          }
        }
      }
      composeRule.onNodeWithTag("lesson_image_rendered_asset_id_only_img").assertIsDisplayed()
      assertTrue(composeRule.onAllNodesWithTag("lesson_image_broken_asset_id_only_img").fetchSemanticsNodes().isEmpty())
    } finally {
      db2.close()
    }
  }

  @Test
  fun v2StandaloneModulePackage_m02WithOrder2_succeeds_andTwoModulesFails() = runBlocking {
    val m02Json = buildSyntheticV2ModuleJson(
      moduleId = "M02",
      order = 2,
      includeImage = true,
      includeChapterExam = true,
    )
    val singleM02Zip = writeV2Zip(
      fileName = "module_02_standalone.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      packageId = "f_admin_module_M02",
      moduleCount = 1,
      modules = listOf(Triple("M02", 2, m02Json)),
      assets = listOf(Triple("IMG-M02-001", "assets/m02.png", minimalPngBytes())),
      assetUsedBy = mapOf("IMG-M02-001" to listOf("M02-C01-L01-S01")),
    )
    val m02Report = (contentRepo.readAndValidateSafUri(Uri.fromFile(singleM02Zip)) as SafPackageValidationOutcome.Validated).report
    assertEquals("Got errors: ${m02Report.diagnostics}", PackageValidationVerdict.VALID, m02Report.verdict)
    assertTrue(m02Report.isImportAllowed)
    assertTrue(contentRepo.importValidatedPackage(m02Report) is PackageImportExecutionResult.Succeeded)

    // module_package containing 2 modules must be rejected
    val m01Json = buildSyntheticV2ModuleJson(moduleId = "M01", order = 1, includeChapterExam = false)
    val twoModZip = writeV2Zip(
      fileName = "invalid_two_mod_package.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      packageId = "f_admin_bad_module_pkg",
      moduleCount = 2,
      modules = listOf(
        Triple("M01", 1, m01Json),
        Triple("M02", 2, buildSyntheticV2ModuleJson(moduleId = "M02", order = 2, includeChapterExam = false)),
      ),
    )
    val badReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(twoModZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(badReport.isImportAllowed)
    assertTrue(
      "Expected INVALID_MODULE_PACKAGE_COUNT in ${badReport.errorDiagnostics.map { it.code }}",
      badReport.errorDiagnostics.any { it.code == "INVALID_MODULE_PACKAGE_COUNT" },
    )
  }

  @Test
  fun v2FullCoursePackage_requires12Modules_andAcceptsCompleteM01ToM12() = runBlocking {
    val oneMod = buildSyntheticV2ModuleJson(moduleId = "M01", order = 1, includeChapterExam = false)
    val incompleteFullZip = writeV2Zip(
      fileName = "incomplete_full_v2.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_FULL_COURSE,
      packageId = "f_admin_full_bad",
      moduleCount = 1,
      modules = listOf(Triple("M01", 1, oneMod)),
    )
    val incompleteReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(incompleteFullZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(incompleteReport.isImportAllowed)
    assertTrue(
      "Expected INCOMPLETE_COURSE_MODULES in ${incompleteReport.errorDiagnostics.map { it.code }}",
      incompleteReport.errorDiagnostics.any { it.code == "INCOMPLETE_COURSE_MODULES" },
    )

    val all12Modules = (1..12).map { i ->
      val modId = "M${i.toString().padStart(2, '0')}"
      val stageId = when {
        i <= 3 -> "S01"
        i <= 6 -> "S02"
        i <= 9 -> "S03"
        else -> "S04"
      }
      Triple(
        modId,
        i,
        buildSyntheticV2ModuleJson(
          moduleId = modId,
          order = i,
          learningStageId = stageId,
          includeChapterExam = (i == 1),
        ),
      )
    }
    val full12Zip = writeV2Zip(
      fileName = "full_12_course_v2.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_FULL_COURSE,
      packageId = "f_admin_full_12",
      moduleCount = 12,
      modules = all12Modules,
    )
    val fullReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(full12Zip)) as SafPackageValidationOutcome.Validated).report
    assertEquals("Got diagnostics: ${fullReport.diagnostics}", PackageValidationVerdict.VALID, fullReport.verdict)
    assertEquals(12, fullReport.previewSummary.modulesCount)
    assertTrue(contentRepo.importValidatedPackage(fullReport) is PackageImportExecutionResult.Succeeded)
  }

  @Test
  fun v2SecurityAndValidationErrors_rejectAtomicallyWithoutAssetOrIndexLeaks() = runBlocking {
    val baseMod = buildSyntheticV2ModuleJson(moduleId = "M01", order = 1, includeImage = true, includeChapterExam = false)
    val png = minimalPngBytes()

    // 1. Unsupported packageType
    val badTypeZip = writeV2Zip(
      fileName = "bad_pkg_type.zip",
      packageType = "unknown_package",
      modules = listOf(Triple("M01", 1, baseMod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
    )
    val badTypeReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(badTypeZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(badTypeReport.isImportAllowed)
    assertTrue(badTypeReport.errorDiagnostics.any { it.code == "UNSUPPORTED_PACKAGE_TYPE" })

    // 2. Missing image file in ZIP
    val missingImgZip = writeV2Zip(
      fileName = "missing_img.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, baseMod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
      omitEntries = setOf("assets/m01.png"),
    )
    val missingImgReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(missingImgZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(missingImgReport.isImportAllowed)
    assertTrue(missingImgReport.errorDiagnostics.any { it.code == "MISSING_ASSET_FILE" || it.code == "MISSING_ZIP_ASSET" })

    // 3. assetId / path mismatch
    val mismatchImgMod = buildSyntheticV2ModuleJson(
      moduleId = "M01",
      order = 1,
      includeImage = true,
      imageAssetId = "IMG-M01-001",
      imagePath = "assets/other.png",
      includeChapterExam = false,
    )
    val mismatchZip = writeV2Zip(
      fileName = "mismatch_path.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, mismatchImgMod)),
      assets = listOf(
        Triple("IMG-M01-001", "assets/m01.png", png),
        Triple("IMG-M01-002", "assets/other.png", png),
      ),
    )
    val mismatchReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(mismatchZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(mismatchReport.isImportAllowed)
    assertTrue(mismatchReport.errorDiagnostics.any { it.code == "ASSET_ID_PATH_MISMATCH" })

    // 4. Asset SHA-256 mismatch
    val badAssetShaZip = writeV2Zip(
      fileName = "bad_asset_sha.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, baseMod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
      assetShaOverrides = mapOf("IMG-M01-001" to "0".repeat(64)),
    )
    val badAssetShaReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(badAssetShaZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(badAssetShaReport.isImportAllowed)
    assertTrue(badAssetShaReport.errorDiagnostics.any { it.code == "ASSET_SHA256_MISMATCH" })

    // 5. Module SHA-256 mismatch
    val badModShaZip = writeV2Zip(
      fileName = "bad_mod_sha.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, baseMod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
      moduleShaOverrides = mapOf("M01" to "f".repeat(64)),
    )
    val badModShaReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(badModShaZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(badModShaReport.isImportAllowed)
    assertTrue(badModShaReport.errorDiagnostics.any { it.code == "MODULE_SHA256_MISMATCH" })

    // 6. Base64 embedded image rejected
    val base64Mod = buildSyntheticV2ModuleJson(
      moduleId = "M01",
      order = 1,
      includeImage = true,
      imagePath = "data:image/png;base64,iVBORw0KGgo=",
      includeChapterExam = false,
    )
    val base64Zip = writeV2Zip(
      fileName = "base64_img.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, base64Mod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
    )
    val base64Report = (contentRepo.readAndValidateSafUri(Uri.fromFile(base64Zip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(base64Report.isImportAllowed)
    assertTrue(base64Report.errorDiagnostics.any { it.code == "UNSAFE_ASSET_REFERENCE" })

    // 7. Missing manifest.json
    val noManifestZip = writeV2Zip(
      fileName = "no_manifest_v2.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, baseMod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
      omitEntries = setOf("manifest.json"),
    )
    val noManifestRes = contentRepo.readAndValidateSafUri(Uri.fromFile(noManifestZip))
    assertTrue(noManifestRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_MISSING_ENTRY, (noManifestRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // 8. Zip Slip traversal
    val zipSlipZip = writeV2Zip(
      fileName = "zip_slip_v2.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, baseMod)),
      extraEntries = mapOf("../escape.png" to png),
    )
    val zipSlipRes = contentRepo.readAndValidateSafUri(Uri.fromFile(zipSlipZip))
    assertTrue(zipSlipRes is SafPackageValidationOutcome.ReadFailure)
    assertEquals(SafReadErrorCode.ZIP_SECURITY_VIOLATION, (zipSlipRes as SafPackageValidationOutcome.ReadFailure).failure.errorCode)

    // 9. usedBy unknown reference
    val badUsedByZip = writeV2Zip(
      fileName = "bad_used_by.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, baseMod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", png)),
      assetUsedBy = mapOf("IMG-M01-001" to listOf("NONEXISTENT-SEC-999")),
    )
    val badUsedByReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(badUsedByZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(badUsedByReport.isImportAllowed)
    assertTrue(badUsedByReport.errorDiagnostics.any { it.code == "UNKNOWN_ASSET_USED_BY_REFERENCE" })

    // 10. Duplicate sectionId
    val dupSecMod = buildSyntheticV2ModuleJson(
      moduleId = "M01",
      order = 1,
      duplicateSectionId = true,
      includeChapterExam = false,
    )
    val dupSecZip = writeV2Zip(
      fileName = "dup_sec.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      modules = listOf(Triple("M01", 1, dupSecMod)),
    )
    val dupSecReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(dupSecZip)) as SafPackageValidationOutcome.Validated).report
    assertFalse(dupSecReport.isImportAllowed)
    assertTrue(dupSecReport.errorDiagnostics.any { it.code == "DUPLICATE_SECTION_ID" })

    // Assert zero leaked DB records, zero persisted assets, zero index file, zero staging dirs
    assertTrue(database.contentManagementDao().getAllContentPackagesOnce().isEmpty())
    assertTrue(assetsRootDir.listFiles().orEmpty().isEmpty())
    assertFalse(File(assetsRootDir, ASSET_INDEX_FILE).exists())
    assertNoStagingLeaks()
  }

  @Test
  fun v2PackageUpdate_preservesProgressHistoryAndUpdatesAssetIndex() = runBlocking {
    val v1Mod = buildSyntheticV2ModuleJson(
      moduleId = "M01",
      order = 1,
      includeImage = true,
      lessonTitleSuffix = " (نسخه ۱)",
      includeChapterExam = false,
    )
    val v1Zip = writeV2Zip(
      fileName = "v2_update_v1.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      packageId = "f_admin_v2_upd",
      versionCode = 1,
      versionName = "1.0.0",
      modules = listOf(Triple("M01", 1, v1Mod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01.png", minimalPngBytes())),
      assetUsedBy = mapOf("IMG-M01-001" to listOf("M01-C01-L01-S01")),
    )
    val v1Report = (contentRepo.readAndValidateSafUri(Uri.fromFile(v1Zip)) as SafPackageValidationOutcome.Validated).report
    assertTrue(contentRepo.importValidatedPackage(v1Report) is PackageImportExecutionResult.Succeeded)

    // Record learner completion + quiz attempt
    learningRepo.recordReadingProgress(
      lessonId = "M01-C01-L01",
      lastReadBlockIndex = 9,
      lastReadContentId = null,
      lastScrollOffset = 0,
      totalBlocks = 10,
      reachedEnd = true,
      additionalTimeSpentSeconds = 90,
    )
    assertTrue(learningRepo.setPracticalExerciseCompleted("M01-C01-L01", "M01-EX01", completed = true))
    assertTrue(
      learningRepo.completeLesson("M01-C01-L01", confirmed = true, additionalTimeSpentSeconds = 250) is LessonCompletionOutcome.Completed,
    )

    assertNotNull(assessmentRepo.startOrResumeAssessment("M01-C01-L01-QZ"))
    val detail = (assessmentRepo.observeAssessmentDetail("M01-C01-L01-QZ").first { it !is AssessmentDetailState.Loading } as AssessmentDetailState.Success).data
    detail.activeSessionState!!.orderedQuestions.forEach { pq ->
      assessmentRepo.selectAnswer("M01-C01-L01-QZ", pq.question.questionId, "${pq.question.questionId}__A")
    }
    val submitOutcome = assessmentRepo.submitAssessment("M01-C01-L01-QZ")
    assertTrue(submitOutcome is AssessmentSubmitOutcome.Submitted)
    val attemptId = (submitOutcome as AssessmentSubmitOutcome.Submitted).attemptId

    // Update to versionCode = 2 with revised title and new asset
    val v2Mod = buildSyntheticV2ModuleJson(
      moduleId = "M01",
      order = 1,
      moduleVersion = 2,
      includeImage = true,
      imageAssetId = "IMG-M01-001",
      imagePath = "assets/m01_v2.png",
      lessonTitleSuffix = " (نسخه ۲)",
      includeChapterExam = false,
    )
    val v2Zip = writeV2Zip(
      fileName = "v2_update_v2.zip",
      packageType = ZipPackageContract.PACKAGE_TYPE_MODULE,
      packageId = "f_admin_v2_upd",
      versionCode = 2,
      versionName = "1.1.0",
      modules = listOf(Triple("M01", 1, v2Mod)),
      assets = listOf(Triple("IMG-M01-001", "assets/m01_v2.png", minimalPngBytes())),
      assetUsedBy = mapOf("IMG-M01-001" to listOf("M01-C01-L01-S01")),
    )
    val v2Report = (contentRepo.readAndValidateSafUri(Uri.fromFile(v2Zip)) as SafPackageValidationOutcome.Validated).report
    assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, v2Report.compatibilityStatus)
    val v2Exec = contentRepo.importValidatedPackage(v2Report)
    assertTrue(v2Exec is PackageImportExecutionResult.Succeeded)
    assertTrue((v2Exec as PackageImportExecutionResult.Succeeded).isPackageUpdate)

    // Verify progress & assessment history preserved AND asset_index updated
    assertEquals(LessonProgressStatus.COMPLETED.storageKey, database.learnerProgressDao().getLessonProgressOnce("M01-C01-L01")?.status)
    val attemptRes = assessmentRepo.observeAttemptResult(attemptId).first { it !is AssessmentAttemptDetailState.Loading }
    assertEquals(100, (attemptRes as AssessmentAttemptDetailState.Success).data.attempt.scorePercent)
    assertEquals("assets/m01_v2.png", readAssetIndex()["IMG-M01-001"])
    assertTrue(File(assetsRootDir, "assets/m01_v2.png").isFile)
    assertEquals(
      "درس اول M01 (نسخه ۲)",
      database.curriculumDao().getLessonByIdOnce("M01-C01-L01")?.titleFa,
    )
  }

  @Test
  fun v2ImportPreviewUi_displaysPackageTypeAndAssetCountInEnglishAndPersian() {
    val (zipFile, _, _) = buildRealSampleV2Zip("preview_ui_sample.zip")
    runBlocking {
      prefs.setHasSeenWelcome(true)
      prefs.setAppLanguage(AppLanguage.ENGLISH)
      database.learnerProgressDao().upsertLocalLearnerConfig(
        LocalLearnerConfigEntity(
          id = 1,
          dailyTargetMinutes = 30,
          preferredLanguage = AppLanguage.ENGLISH.code,
          updatedAt = fakeClockMillis,
        ),
      )
    }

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

    workspaceVm.onJsonFileSelected(Uri.fromFile(zipFile))
    composeRule.waitUntil(8_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.PreviewReady
    }

    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_preview_card"))
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportPackageTypeLabel("module_package"), substring = true).assertExists()
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportAssetsLabel, substring = true).assertExists()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsEnabled()

    assertEquals("بسته تک‌ماژول", PersianFAdminStrings.jsonImportPackageTypeLabel("module_package"))
    assertEquals("بسته دوره کامل (۱۲ ماژول)", PersianFAdminStrings.jsonImportPackageTypeLabel("full_course_package"))
  }

  @Test
  fun v1LegacySingleFileJson_remainsBackwardCompatible() = runBlocking {
    val legacyJson = """
    {
      "schemaVersion": 1,
      "packageId": "legacy_v1_pkg",
      "packageKey": "legacy_v1_key",
      "versionName": "1.0.0",
      "versionCode": 1,
      "title": "Legacy V1 Course",
      "titleFa": "دوره قدیمی نسخه ۱",
      "description": "Backward compatibility check",
      "descriptionFa": "بررسی سازگاری با نسخه ۱",
      "courses": [
        {
          "courseId": "legacy_course",
          "title": "Legacy Course",
          "titleFa": "دوره قدیمی",
          "subtitle": "Sub",
          "subtitleFa": "زیرعنوان",
          "sortOrder": 1,
          "levels": [
            {
              "levelId": "legacy_level",
              "levelNumber": 1,
              "title": "Level 1",
              "titleFa": "سطح ۱",
              "sortOrder": 1,
              "modules": [
                {
                  "moduleId": "legacy_mod",
                  "title": "Module 1",
                  "titleFa": "ماژول ۱",
                  "sortOrder": 1,
                  "chapters": [
                    {
                      "chapterId": "legacy_ch",
                      "title": "Chapter 1",
                      "titleFa": "فصل ۱",
                      "sortOrder": 1,
                      "lessons": [
                        {
                          "lessonId": "legacy_lsn",
                          "title": "Lesson 1",
                          "titleFa": "درس ۱",
                          "estimatedMinutes": 10,
                          "difficulty": "beginner",
                          "sortOrder": 1,
                          "contentBlocks": [
                            {
                              "contentId": "legacy_b1",
                              "blockType": "paragraph",
                              "bodyText": "Legacy English text.",
                              "bodyTextFa": "متن فارسی قدیمی.",
                              "sortOrder": 1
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
    val jsonFile = File(tempFolder.root, "legacy_v1.json").apply { writeText(legacyJson, StandardCharsets.UTF_8) }
    val outcome = contentRepo.readAndValidateSafUri(Uri.fromFile(jsonFile))
    assertTrue("Expected Validated, got $outcome", outcome is SafPackageValidationOutcome.Validated)
    val report = (outcome as SafPackageValidationOutcome.Validated).report
    assertTrue(report.isImportAllowed)
    assertEquals(1, report.schemaVersion)
    assertEquals(ContentPackageContract.FORMAT_SINGLE_JSON, report.sourceFormat)
    assertTrue(contentRepo.importValidatedPackage(report) is PackageImportExecutionResult.Succeeded)
  }

  private companion object {
    const val ASSET_INDEX_FILE = "asset_index.json"
  }
}
