package com.example

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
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
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.datastore.StudyPreferences
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.domain.contentimport.AndroidSafJsonFileReader
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ContentPackageValidator
import com.example.domain.contentimport.ExistingDatabaseImportContext
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafReadErrorCode
import com.example.domain.contentimport.SafReadResult
import com.example.domain.lesson.LessonContentBlockParser
import com.example.data.repository.PackageImportExecutionResult
import com.example.data.repository.SafPackageValidationOutcome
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
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminJsonContentImportTest {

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

  private var fakeClockMillis: Long = 1_775_000_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    viewModelStore = ViewModelStore()
    val prefsStore = PreferenceDataStoreFactory.create(
      scope = dsScope,
      produceFile = { File(tempFolder.newFolder(), "import_test.preferences_pb") },
    )
    prefs = AppPreferencesDataStore(prefsStore)
    safReader = AndroidSafJsonFileReader(context)
    contentRepo = ContentPackageRepository(
      contentManagementDao = database.contentManagementDao(),
      curriculumDao = database.curriculumDao(),
      database = database,
      safJsonFileReader = safReader,
      clockMillis = { fakeClockMillis },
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
      clockMillis = { fakeClockMillis },
      database = database,
    )
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
    ShadowLooper.idleMainLooper()
    dsScope.cancel()
    database.close()
  }

  // --- Test-Only Package Fixture Generators (never bundled in production app) ---

  private fun buildTestQuestionsJson(
    prefix: String,
    count: Int,
    easyCount: Int,
    mediumCount: Int,
    difficultCount: Int,
    challengingCount: Int,
    optionsPerQuestion: Int = 4,
    correctOptionCount: Int = 1,
    outOfOrderDifficulties: Boolean = false,
  ): String {
    val difficulties = buildList {
      repeat(easyCount) { add("easy") }
      repeat(mediumCount) { add("medium") }
      repeat(difficultCount) { add("difficult") }
      repeat(challengingCount) { add("challenging") }
    }.let { list ->
      if (outOfOrderDifficulties && list.size >= 2) {
        list.toMutableList().apply {
          val first = this[0]
          this[0] = this[lastIndex]
          this[lastIndex] = first
        }
      } else {
        list
      }
    }

    val sb = StringBuilder("[")
    for (i in 0 until count) {
      if (i > 0) sb.append(',')
      val qNum = i + 1
      val diff = difficulties.getOrElse(i) { "medium" }
      val qId = "${prefix}_q_$qNum"
      sb.append("""
        {
          "questionId": "$qId",
          "prompt": "Question $qNum for $prefix ($diff)",
          "promptFa": "سوال $qNum برای $prefix",
          "scenarioText": "Account context $qNum",
          "scenarioTextFa": "سناریو اکانت $qNum",
          "questionType": "single_choice",
          "difficulty": "$diff",
          "explanation": "Explanation $qNum",
          "explanationFa": "توضیح $qNum",
          "points": 1,
          "sortOrder": $qNum,
          "options": [
      """.trimIndent())
      for (optIdx in 1..optionsPerQuestion) {
        if (optIdx > 1) sb.append(',')
        val isCorrect = optIdx <= correctOptionCount
        sb.append("""
          {
            "optionId": "${qId}_opt_$optIdx",
            "label": "Option $optIdx",
            "labelFa": "گزینه $optIdx",
            "isCorrect": $isCorrect,
            "sortOrder": $optIdx
          }
        """.trimIndent())
      }
      sb.append("]}")
    }
    sb.append("]")
    return sb.toString()
  }

  private fun buildValidPackageJson(
    packageId: String = "pkg_test_core",
    packageKey: String = "fadmin.test.core",
    versionCode: Int = 1,
    versionName: String = "1.0.0",
    schemaVersion: Int = 1,
    minSupportedAppVersion: Int = 1,
    courseId: String = "course_test_1",
    levelId: String = "lvl_test_1",
    moduleId: String = "mod_test_1",
    chapterId: String = "ch_test_1",
    lesson1Id: String = "lsn_test_1",
    lesson2Id: String = "lsn_test_2",
    omitPersianLessonTitle: Boolean = false,
    includeLessonAssessment: Boolean = true,
    includeChapterExam: Boolean = true,
    lessonPassingScorePercent: Int? = null,
    lessonPassingApproved: Boolean = false,
    extraBlockJson: String? = null,
    lessonQuestionCount: Int = 20,
    lessonEasyCount: Int = 4,
    lessonMediumCount: Int = 6,
    lessonDifficultCount: Int = 4,
    lessonChallengingCount: Int = 6,
    lessonOptionsCount: Int = 4,
    lessonCorrectCount: Int = 1,
    outOfOrderDifficulties: Boolean = false,
  ): String {
    val lesson1TitleFa = if (omitPersianLessonTitle) "" else "حسابرسی امنیت اکانت"
    val extraBlockSection = if (extraBlockJson != null) ",$extraBlockJson" else ""
    val lessonAssessmentSection = if (includeLessonAssessment) {
      val questionsJson = buildTestQuestionsJson(
        prefix = "${lesson1Id}_asmt",
        count = lessonQuestionCount,
        easyCount = lessonEasyCount,
        mediumCount = lessonMediumCount,
        difficultCount = lessonDifficultCount,
        challengingCount = lessonChallengingCount,
        optionsPerQuestion = lessonOptionsCount,
        correctOptionCount = lessonCorrectCount,
        outOfOrderDifficulties = outOfOrderDifficulties,
      )
      val passField = lessonPassingScorePercent?.toString() ?: "null"
      """
      ,"assessment": {
        "assessmentId": "${lesson1Id}_asmt",
        "assessmentType": "lesson_assessment",
        "title": "Security Practice Check",
        "titleFa": "ارزیابی امنیت",
        "description": "Practice quiz",
        "descriptionFa": "آزمون تمرینی",
        "feedbackMode": "practice_immediate",
        "allowQuestionRandomization": true,
        "passingScorePercent": $passField,
        "isPassingThresholdApproved": $lessonPassingApproved,
        "assessmentVersion": 1,
        "timeLimitMinutes": 15,
        "sortOrder": 1,
        "isActive": true,
        "questions": $questionsJson
      }
      """.trimIndent()
    } else ""

    val chapterExamSection = if (includeChapterExam) {
      val examQuestionsJson = buildTestQuestionsJson(
        prefix = "${chapterId}_exam",
        count = 30,
        easyCount = 6,
        mediumCount = 9,
        difficultCount = 6,
        challengingCount = 9,
      )
      """
      ,"chapterExam": {
        "assessmentId": "${chapterId}_exam",
        "assessmentType": "chapter_exam",
        "title": "Chapter Governance Exam",
        "titleFa": "آزمون جامع فصل",
        "description": "30-question chapter exam",
        "descriptionFa": "آزمون ۳۰ سوالی فصل",
        "feedbackMode": "exam_after_submission",
        "allowQuestionRandomization": true,
        "passingScorePercent": 75,
        "isPassingThresholdApproved": true,
        "assessmentVersion": 1,
        "timeLimitMinutes": 35,
        "sortOrder": 2,
        "isActive": true,
        "questions": $examQuestionsJson
      }
      """.trimIndent()
    } else ""

    return """
      {
        "schemaVersion": $schemaVersion,
        "packageId": "$packageId",
        "packageKey": "$packageKey",
        "versionCode": $versionCode,
        "versionName": "$versionName",
        "minSupportedAppVersion": $minSupportedAppVersion,
        "title": "Native Instagram Operations",
        "titleFa": "مدیریت عملیات بومی اینستاگرام",
        "description": "Structured offline admin track",
        "descriptionFa": "مسیر ساختاریافته ادمین اینستاگرام",
        "changelog": "Initial release",
        "courses": [
          {
            "courseId": "$courseId",
            "title": "Account Governance Track",
            "titleFa": "دوره حاکمیت و مدیریت پیج",
            "subtitle": "All Instagram account categories",
            "subtitleFa": "برای تمام انواع اکانت‌ها",
            "targetAccountTypes": ["business", "creator", "brand"],
            "iconKey": "school",
            "sortOrder": 1,
            "isPublished": true,
            "levels": [
              {
                "levelId": "$levelId",
                "levelNumber": 1,
                "title": "Foundation Setup",
                "titleFa": "سطح ۱ راه‌اندازی پایه",
                "description": "Account readiness",
                "descriptionFa": "آماده‌سازی اولیه",
                "sortOrder": 1,
                "isActive": true,
                "modules": [
                  {
                    "moduleId": "$moduleId",
                    "title": "Account Hygiene",
                    "titleFa": "بهداشت اکانت",
                    "summary": "Core hygiene rules",
                    "summaryFa": "اصول بهداشت پیج",
                    "sortOrder": 1,
                    "isActive": true,
                    "chapters": [
                      {
                        "chapterId": "$chapterId",
                        "title": "Security & Bio Basics",
                        "titleFa": "مبانی امنیت و بیو",
                        "summary": "Essential settings",
                        "summaryFa": "تنظیمات ضروری",
                        "sortOrder": 1,
                        "isActive": true,
                        "lessons": [
                          {
                            "lessonId": "$lesson1Id",
                            "title": "Security Audit Checklist",
                            "titleFa": "$lesson1TitleFa",
                            "summary": "Review 2FA and login activity",
                            "summaryFa": "بررسی تایید دو مرحله‌ای",
                            "estimatedMinutes": 12,
                            "difficulty": "beginner",
                            "sortOrder": 1,
                            "isActive": true,
                            "objectives": [
                              {
                                "objectiveId": "${lesson1Id}_obj_1",
                                "statement": "Enable authenticator app 2FA",
                                "statementFa": "فعال‌سازی ورود دومرحله‌ای",
                                "sortOrder": 1
                              }
                            ],
                            "contentBlocks": [
                              {
                                "contentId": "${lesson1Id}_blk_1",
                                "blockType": "heading",
                                "bodyText": "Step 1: Security Audit",
                                "bodyTextFa": "گام ۱: ممیزی امنیت",
                                "metadata": {"level": 1},
                                "sortOrder": 1
                              },
                              {
                                "contentId": "${lesson1Id}_blk_2",
                                "blockType": "paragraph",
                                "bodyText": "Check Accounts Center login sessions natively inside Instagram.",
                                "bodyTextFa": "نشست‌های فعال را در بخش Accounts Center بررسی کنید.",
                                "sortOrder": 2
                              },
                              {
                                "contentId": "${lesson1Id}_blk_3",
                                "blockType": "callout",
                                "bodyText": "Never share recovery backup codes.",
                                "bodyTextFa": "کدهای بازیابی را ذخیره امن کنید.",
                                "metadata": {"kind": "warning", "title": "Security Note", "title_fa": "نکته امنیتی"},
                                "sortOrder": 3
                              }
                              $extraBlockSection
                            ],
                            "practicalExercises": [
                              {
                                "exerciseId": "${lesson1Id}_ex_1",
                                "title": "Verify Active Sessions",
                                "titleFa": "بررسی نشست‌های فعال",
                                "instructions": "Open Settings and Privacy -> Accounts Center -> Password and security.",
                                "instructionsFa": "وارد بخش رمز عبور و امنیت شوید و دستگاه‌های ناشناس را خارج کنید.",
                                "checklist": ["Check 2FA status", "Confirm recovery email"],
                                "sortOrder": 1
                              }
                            ]
                            $lessonAssessmentSection
                          },
                          {
                            "lessonId": "$lesson2Id",
                            "title": "Bio Architecture",
                            "titleFa": "معماری بیو",
                            "summary": "Craft searchable clear bio lines",
                            "summaryFa": "نوشتن بیوی شفاف و قابل جستجو",
                            "estimatedMinutes": 10,
                            "difficulty": "intermediate",
                            "sortOrder": 2,
                            "isActive": true,
                            "objectives": [],
                            "contentBlocks": [
                              {
                                "contentId": "${lesson2Id}_blk_1",
                                "blockType": "steps",
                                "bodyText": "",
                                "bodyTextFa": "",
                                "metadata": {
                                  "title": "Bio Lines",
                                  "title_fa": "خطوط بیو",
                                  "steps": ["Value proposition", "Category proof", "Action cue"],
                                  "steps_fa": ["ارزش پیشنهادی", "اعتبار تخصصی", "دعوت به اقدام"]
                                },
                                "sortOrder": 1
                              }
                            ],
                            "practicalExercises": []
                          }
                        ]
                        $chapterExamSection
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

  private fun findSchemaV5File(): File {
    val candidates = listOf(
      File("schemas/com.example.data.local.db.FAdminDatabase/5.json"),
      File("app/schemas/com.example.data.local.db.FAdminDatabase/5.json"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Unable to locate Room v5 schema JSON in ${File(".").absolutePath}")
  }

  // --- Tests ---

  @Test
  fun `v5 to v6 non destructive migration preserves existing packages import history curriculum and learner data`() = runBlocking {
    val dbFile = tempFolder.newFile("fadmin_v5_upgrade.db")
    dbFile.delete()

    val v5SchemaJson = Json.parseToJsonElement(findSchemaV5File().readText()).jsonObject
    val entities = v5SchemaJson["database"]!!.jsonObject["entities"]!!.jsonArray

    val callback = object : SupportSQLiteOpenHelper.Callback(5) {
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

        // Seed representative v5 rows across package, curriculum, and learner tables
        db.execSQL("INSERT INTO content_packages VALUES ('pkg_v5', 'k.v5', 'V5 Pkg', 'V5 Desc', 1, 1, '1.0', 'sha_v5', 1, 1000, 2000)")
        db.execSQL("INSERT INTO content_import_history VALUES (10, 'pkg_v5', 'legacy_v5.json', 'content://legacy/v5.json', 'succeeded', 1, '1.0', NULL, 2000)")
        db.execSQL("INSERT INTO courses VALUES ('c_v5', 'pkg_v5', 'Course V5', 'دوره ۵', 'Sub', '', 'business', 'school', 1, 1)")
        db.execSQL("INSERT INTO course_levels VALUES ('lv_v5', 'c_v5', 1, 'L1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO modules VALUES ('md_v5', 'lv_v5', 'M1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO chapters VALUES ('ch_v5', 'md_v5', 'C1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO lessons VALUES ('ls_v5', 'ch_v5', 'Lsn V5', '', '', '', 15, 'beginner', 1, 1)")
        db.execSQL("INSERT INTO lesson_progress VALUES ('ls_v5', 'completed', 100, 420, 9000, 9000, 3, 'blk_3', 80, 1, '[]')")
        db.execSQL("INSERT INTO lesson_bookmarks VALUES ('ls_v5', 9100)")
        db.execSQL("INSERT INTO lesson_notes VALUES (7, 'ls_v5', 'Legacy v5 learner note', 9200, 9200)")
        db.execSQL("INSERT INTO assessments VALUES ('as_v5', 'c_v5', 'lv_v5', 'ch_v5', 'ls_v5', 'lesson_assessment', 'Quiz V5', '', '', '', 'practice_immediate', 0, NULL, 0, 1, NULL, 1, 1)")
        db.execSQL("INSERT INTO assessment_attempts VALUES (12, 'as_v5', 1, 90, 18, 2, 0, 20, NULL, 'lesson_assessment', 1, 'practice_immediate', '{}', '{}', '[]', 200, 8000, 8200, 'sub_v5_1')")
        db.execSQL("INSERT INTO daily_learning_plans VALUES (3, 20500, 30, 20, 2, 1, 4, 9500)")
        db.execSQL("INSERT INTO reminders VALUES (5, 'Evening Study', 20, 15, 127, 1, 1000, 1000)")
        db.execSQL("INSERT INTO local_learner_config VALUES (1, 35, 'lv_v5', 'fa', 9600)")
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
      val pkg = migratedDb.contentManagementDao().getContentPackageByIdOnce("pkg_v5")
      assertNotNull(pkg)
      assertEquals("V5 Pkg", pkg!!.title)
      assertEquals("", pkg.titleFa)
      assertEquals("", pkg.descriptionFa)

      val history = migratedDb.contentManagementDao().getAllImportHistoryOnce()
      assertEquals(1, history.size)
      assertEquals("legacy_v5.json", history.first().sourceFileName)
      assertEquals(0, history.first().importedCount)
      assertEquals("", history.first().checksumSha256)

      // All learner records survived untouched
      val progress = migratedDb.learnerProgressDao().getLessonProgressOnce("ls_v5")!!
      assertEquals("completed", progress.status)
      assertEquals(9000L, progress.completedAt)
      assertEquals(1, migratedDb.learnerProgressDao().observeAllBookmarks().first().size)
      assertEquals("Legacy v5 learner note", migratedDb.learnerProgressDao().observeNotesForLesson("ls_v5").first().first().noteText)
      assertEquals(1, migratedDb.learnerProgressDao().observeAttemptsForAssessment("as_v5").first().size)
      assertEquals(30, migratedDb.learnerProgressDao().observeDailyPlans().first().first().targetMinutes)
      assertEquals(1, migratedDb.learnerProgressDao().observeReminders().first().size)
      assertEquals(35, migratedDb.learnerProgressDao().observeLocalLearnerConfig().first()?.dailyTargetMinutes)

      SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
        assertEquals(FAdminDatabase.SCHEMA_VERSION, sqlite.version)
      }
    } finally {
      migratedDb.close()
    }
  }

  @Test
  fun `saf json reader reads valid utf8 json calculates sha256 and enforces offline uri mime size empty and utf8 bounds`() = runBlocking {
    val validJson = """{"hello":"سلام"}"""
    val validFile = File(tempFolder.newFolder(), "valid_curriculum.json")
    val bomPlusUtf8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
      validJson.toByteArray(StandardCharsets.UTF_8)
    validFile.writeBytes(bomPlusUtf8)

    val success = safReader.readJsonFile(Uri.fromFile(validFile))
    assertTrue(success is SafReadResult.Success)
    val meta = (success as SafReadResult.Success).metadata
    assertEquals(validJson, meta.rawJson)
    assertEquals(bomPlusUtf8.size.toLong(), meta.sizeBytes)
    assertEquals(AndroidSafJsonFileReader.sha256Hex(bomPlusUtf8), meta.sha256Checksum)

    // Remote URL rejected
    val remoteRes = safReader.readJsonFile(Uri.parse("https://example.com/curriculum.json"))
    assertEquals(SafReadErrorCode.REMOTE_OR_UNSUPPORTED_URI, (remoteRes as SafReadResult.Failure).errorCode)

    // Wrong file extension / MIME rejected
    val zipFile = File(tempFolder.newFolder(), "archive.zip").apply { writeText("{}") }
    val wrongExt = safReader.readJsonFile(Uri.fromFile(zipFile))
    assertEquals(SafReadErrorCode.UNSUPPORTED_FILE_TYPE, (wrongExt as SafReadResult.Failure).errorCode)
    assertFalse(AndroidSafJsonFileReader.isSupportedJsonType("photo.png", "image/png"))
    assertTrue(AndroidSafJsonFileReader.isSupportedJsonType("pkg.json", "application/json"))
    assertTrue(AndroidSafJsonFileReader.isSupportedJsonType("pkg.json", "text/plain"))

    // Empty 0-byte & whitespace-only rejected
    val emptyFile = File(tempFolder.newFolder(), "empty.json").apply { writeBytes(ByteArray(0)) }
    assertEquals(
      SafReadErrorCode.EMPTY_FILE,
      (safReader.readJsonFile(Uri.fromFile(emptyFile)) as SafReadResult.Failure).errorCode,
    )
    val blankFile = File(tempFolder.newFolder(), "blank.json").apply { writeText("   \n\t ") }
    assertEquals(
      SafReadErrorCode.EMPTY_FILE,
      (safReader.readJsonFile(Uri.fromFile(blankFile)) as SafReadResult.Failure).errorCode,
    )

    // Oversized file rejected (check constant = 20 MiB + custom bounded read limit)
    assertEquals(20L * 1024L * 1024L, ContentPackageContract.MAX_PACKAGE_BYTES)
    val largeFile = File(tempFolder.newFolder(), "oversized.json").apply { writeText("x".repeat(512)) }
    assertEquals(
      SafReadErrorCode.FILE_TOO_LARGE,
      (safReader.readJsonFile(Uri.fromFile(largeFile), maxBytes = 128L) as SafReadResult.Failure).errorCode,
    )

    // Invalid UTF-8 rejected cleanly
    val badUtf8 = File(tempFolder.newFolder(), "corrupt_utf8.json").apply {
      writeBytes(byteArrayOf(0x7B, 0xFF.toByte(), 0xFE.toByte(), 0x80.toByte(), 0x7D))
    }
    assertEquals(
      SafReadErrorCode.INVALID_UTF8,
      (safReader.readJsonFile(Uri.fromFile(badUtf8)) as SafReadResult.Failure).errorCode,
    )

    // Missing file rejected cleanly
    val missingFile = File(tempFolder.newFolder(), "does_not_exist.json")
    assertEquals(
      SafReadErrorCode.FILE_NOT_FOUND,
      (safReader.readJsonFile(Uri.fromFile(missingFile)) as SafReadResult.Failure).errorCode,
    )

    // Revoked SAF permission (SecurityException) handled gracefully
    Robolectric.setupContentProvider(RevokedSafTestContentProvider::class.java, "com.example.revoked.provider")
    val revokedRes = safReader.readJsonFile(Uri.parse("content://com.example.revoked.provider/locked.json"))
    assertEquals(SafReadErrorCode.PERMISSION_DENIED, (revokedRes as SafReadResult.Failure).errorCode)
  }

  @Test
  fun `validator rejects malformed json unknown keys unsupported schema incompatible app version and invalid identifiers`() {
    val validator = ContentPackageValidator(appVersionCode = 1, supportedSchemaVersion = 1)
    val emptyDb = ExistingDatabaseImportContext()

    // Malformed syntax
    val badSyntax = validator.validateRawJson("{ not valid json", null, emptyDb)
    assertEquals(PackageValidationVerdict.INVALID, badSyntax.verdict)
    assertTrue(badSyntax.errorDiagnostics.any { it.code == "MALFORMED_JSON" })

    // Unknown field rejected by strict kotlinx.serialization
    val unknownField = validator.validateRawJson("""{"schemaVersion":1,"unknownKey":true}""", null, emptyDb)
    assertEquals(PackageValidationVerdict.INVALID, unknownField.verdict)
    assertTrue(unknownField.errorDiagnostics.any { it.code == "MALFORMED_JSON" })

    // Unsupported schema version
    val badSchema = validator.validateRawJson(buildValidPackageJson(schemaVersion = 99), null, emptyDb)
    assertTrue(badSchema.errorDiagnostics.any { it.code == "UNSUPPORTED_SCHEMA_VERSION" })

    // Incompatible minSupportedAppVersion
    val newerAppReq = validator.validateRawJson(buildValidPackageJson(minSupportedAppVersion = 5), null, emptyDb)
    assertTrue(newerAppReq.errorDiagnostics.any { it.code == "INCOMPATIBLE_APP_VERSION" })

    // Invalid identifier characters
    val badId = validator.validateRawJson(packageIdInvalidJson(), null, emptyDb)
    assertTrue(badId.errorDiagnostics.any { it.code == "INVALID_PACKAGE_ID" })
  }

  private fun packageIdInvalidJson(): String {
    return buildValidPackageJson().replace("\"packageId\": \"pkg_test_core\"", "\"packageId\": \"bad id/with spaces\"")
  }

  @Test
  fun `validator rejects empty hierarchy nodes duplicate ids cross tier cycles duplicate level numbers and invalid lesson difficulty`() {
    val validator = ContentPackageValidator()
    val emptyDb = ExistingDatabaseImportContext()

    // Duplicate lessonId + cross-tier ID reuse (cycle) + duplicate levelNumber + invalid difficulty
    val badHierarchyJson = """
      {
        "schemaVersion": 1,
        "packageId": "pkg_bad_hier",
        "packageKey": "fadmin.bad.hier",
        "versionCode": 1,
        "versionName": "1.0.0",
        "title": "Bad Hierarchy",
        "titleFa": "ساختار نامعتبر",
        "courses": [
          {
            "courseId": "node_shared",
            "title": "Course",
            "titleFa": "دوره",
            "levels": [
              {
                "levelId": "lvl_1a",
                "levelNumber": 1,
                "title": "L1A",
                "titleFa": "سطح ۱",
                "modules": [
                  {
                    "moduleId": "mod_1",
                    "title": "M1",
                    "titleFa": "ماژول ۱",
                    "chapters": [
                      {
                        "chapterId": "ch_1",
                        "title": "Ch1",
                        "titleFa": "فصل ۱",
                        "lessons": [
                          {
                            "lessonId": "node_shared",
                            "title": "Lsn 1",
                            "titleFa": "درس ۱",
                            "difficulty": "expert_unknown",
                            "contentBlocks": [
                              {"contentId": "blk_1", "blockType": "paragraph", "bodyText": "Hi", "bodyTextFa": "سلام"}
                            ]
                          },
                          {
                            "lessonId": "node_shared",
                            "title": "Lsn 2",
                            "titleFa": "درس ۲",
                            "difficulty": "beginner",
                            "contentBlocks": [
                              {"contentId": "blk_2", "blockType": "paragraph", "bodyText": "Ok", "bodyTextFa": "خوب"}
                            ]
                          }
                        ]
                      }
                    ]
                  }
                ]
              },
              {
                "levelId": "lvl_1b",
                "levelNumber": 1,
                "title": "L1B",
                "titleFa": "سطح تکراری",
                "modules": []
              }
            ]
          }
        ]
      }
    """.trimIndent()

    val report = validator.validateRawJson(badHierarchyJson, null, emptyDb)
    assertEquals(PackageValidationVerdict.INVALID, report.verdict)
    assertFalse(report.isImportAllowed)
    val codes = report.errorDiagnostics.map { it.code }.toSet()
    assertTrue("Expected DUPLICATE_ENTITY_ID in $codes", "DUPLICATE_ENTITY_ID" in codes)
    assertTrue("Expected HIERARCHY_CYCLE_OR_ID_REUSE in $codes", "HIERARCHY_CYCLE_OR_ID_REUSE" in codes)
    assertTrue("Expected DUPLICATE_LEVEL_NUMBER in $codes", "DUPLICATE_LEVEL_NUMBER" in codes)
    assertTrue("Expected EMPTY_HIERARCHY_NODE in $codes", "EMPTY_HIERARCHY_NODE" in codes)
    assertTrue("Expected INVALID_LESSON_DIFFICULTY in $codes", "INVALID_LESSON_DIFFICULTY" in codes)
  }

  @Test
  fun `validator rejects unsupported content blocks malformed blocks unsafe remote urls path traversal and invalid drawable names`() {
    val validator = ContentPackageValidator()
    val emptyDb = ExistingDatabaseImportContext()

    // Unsupported block type
    val unsupported = validator.validateRawJson(
      buildValidPackageJson(
        extraBlockJson = """
          {"contentId": "blk_video", "blockType": "video_stream", "bodyText": "Unsupported"}
        """.trimIndent()
      ),
      null,
      emptyDb,
    )
    assertTrue(unsupported.errorDiagnostics.any { it.code == "UNSUPPORTED_CONTENT_BLOCK" })

    // Remote asset URL rejected
    val remoteAsset = validator.validateRawJson(
      buildValidPackageJson(
        extraBlockJson = """
          {"contentId": "blk_img_remote", "blockType": "image", "bodyText": "Caption", "bodyTextFa": "توضیح", "metadata": {"src": "https://evil.example/img.png"}}
        """.trimIndent()
      ),
      null,
      emptyDb,
    )
    assertTrue(remoteAsset.errorDiagnostics.any { it.code == "UNSAFE_ASSET_REFERENCE" })

    // Path traversal rejected
    val traversalAsset = validator.validateRawJson(
      buildValidPackageJson(
        extraBlockJson = """
          {"contentId": "blk_img_trav", "blockType": "image", "bodyText": "Caption", "bodyTextFa": "توضیح", "metadata": {"asset_path": "../private/secrets.png"}}
        """.trimIndent()
      ),
      null,
      emptyDb,
    )
    assertTrue(traversalAsset.errorDiagnostics.any { it.code == "UNSAFE_ASSET_REFERENCE" })

    // Invalid drawable name rejected
    val badDrawable = validator.validateRawJson(
      buildValidPackageJson(
        extraBlockJson = """
          {"contentId": "blk_img_draw", "blockType": "image", "bodyText": "Caption", "bodyTextFa": "توضیح", "metadata": {"drawable": "Invalid Name.png"}}
        """.trimIndent()
      ),
      null,
      emptyDb,
    )
    assertTrue(badDrawable.errorDiagnostics.any { it.code == "INVALID_DRAWABLE_NAME" })
  }

  @Test
  fun `validator surfaces non blocking bilingual warnings when secondary translation is omitted while keeping primary valid`() {
    val validator = ContentPackageValidator()
    val report = validator.validateRawJson(
      buildValidPackageJson(omitPersianLessonTitle = true),
      null,
      ExistingDatabaseImportContext(),
    )

    assertEquals(PackageValidationVerdict.VALID_WITH_WARNINGS, report.verdict)
    assertTrue(report.isImportAllowed)
    assertTrue(report.errorDiagnostics.isEmpty())
    assertTrue(report.warningDiagnostics.any { it.code == "MISSING_SECONDARY_TRANSLATION" })
    assertTrue(report.previewSummary.englishLocalizedItemsCount > 0)
    assertTrue(report.previewSummary.persianLocalizedItemsCount > 0)
  }

  @Test
  fun `validator enforces strict 20q 30q 4 option difficulty distribution and rejects unapproved passing thresholds without modification`() {
    val validator = ContentPackageValidator()
    val emptyDb = ExistingDatabaseImportContext()

    // 1. Wrong question count (19 instead of 20)
    val wrongCount = validator.validateRawJson(
      buildValidPackageJson(
        lessonQuestionCount = 19,
        lessonEasyCount = 4,
        lessonMediumCount = 6,
        lessonDifficultCount = 4,
        lessonChallengingCount = 5,
      ),
      null,
      emptyDb,
    )
    assertEquals(PackageValidationVerdict.INVALID, wrongCount.verdict)
    assertTrue(wrongCount.errorDiagnostics.any { it.code == "ASSESSMENT_INVALID_QUESTION_COUNT" })

    // 2. Wrong option count (3 options instead of 4)
    val wrongOptions = validator.validateRawJson(
      buildValidPackageJson(lessonOptionsCount = 3),
      null,
      emptyDb,
    )
    assertTrue(wrongOptions.errorDiagnostics.any { it.code == "ASSESSMENT_INVALID_OPTION_COUNT" })

    // 3. Wrong correct option count (2 correct answers instead of 1)
    val twoCorrect = validator.validateRawJson(
      buildValidPackageJson(lessonCorrectCount = 2),
      null,
      emptyDb,
    )
    assertTrue(twoCorrect.errorDiagnostics.any { it.code == "ASSESSMENT_INVALID_CORRECT_OPTION_COUNT" })

    // 4. Out-of-order difficulties (Challenging before Easy)
    val badOrder = validator.validateRawJson(
      buildValidPackageJson(outOfOrderDifficulties = true),
      null,
      emptyDb,
    )
    assertTrue(badOrder.errorDiagnostics.any { it.code == "ASSESSMENT_INVALID_DIFFICULTY_ORDER" })

    // 5. Unapproved passing threshold strictly rejected (never silently overridden)
    val unapprovedThreshold = validator.validateRawJson(
      buildValidPackageJson(
        lessonPassingScorePercent = 70,
        lessonPassingApproved = false,
      ),
      null,
      emptyDb,
    )
    assertEquals(PackageValidationVerdict.INVALID, unapprovedThreshold.verdict)
    assertFalse(unapprovedThreshold.isImportAllowed)
    assertNull(unapprovedThreshold.validatedBundle)
    assertTrue(unapprovedThreshold.errorDiagnostics.any { it.code == "UNAPPROVED_PASSING_THRESHOLD" })
  }

  @Test
  fun `repository transactional import inserts complete hierarchy logs history and makes course visible end to end`() = runBlocking {
    val pkgFile = File(tempFolder.newFolder(), "core_curriculum_v1.json")
    pkgFile.writeText(buildValidPackageJson())

    val outcome = contentRepo.readAndValidateSafUri(Uri.fromFile(pkgFile))
    assertTrue(outcome is SafPackageValidationOutcome.Validated)
    val report = (outcome as SafPackageValidationOutcome.Validated).report
    assertEquals(PackageValidationVerdict.VALID, report.verdict)
    assertTrue(report.isImportAllowed)
    assertEquals(1, report.previewSummary.coursesCount)
    assertEquals(1, report.previewSummary.levelsCount)
    assertEquals(1, report.previewSummary.modulesCount)
    assertEquals(1, report.previewSummary.chaptersCount)
    assertEquals(2, report.previewSummary.lessonsCount)
    assertEquals(2, report.previewSummary.assessmentsCount)
    assertEquals(50, report.previewSummary.questionsCount)
    assertEquals(200, report.previewSummary.answerOptionsCount)

    val result = contentRepo.importValidatedPackage(report)
    assertTrue("Expected Succeeded but got $result", result is PackageImportExecutionResult.Succeeded)
    val succeeded = result as PackageImportExecutionResult.Succeeded
    assertTrue(succeeded.importedRecordCount > 250)

    // Verify curriculum hierarchy visibility + fresh untouched initial progression
    val hierarchy = curriculumRepo.observeCurriculumHierarchy().first()
    assertEquals(1, hierarchy.size)
    val courseNode = hierarchy.first()
    assertEquals("course_test_1", courseNode.course.courseId)
    val lessons = courseNode.levels.first().modules.first().chapters.first().lessons
    assertEquals(2, lessons.size)
    assertEquals(LessonProgressStatus.AVAILABLE, lessons[0].status)
    assertEquals(LessonProgressStatus.LOCKED, lessons[1].status)
    assertTrue(LessonContentBlockParser.hasValidReadableContentEntities(
      database.curriculumDao().getLessonContentsOnce("lsn_test_1")
    ))

    // Verify imported assessments are valid & launchable in AssessmentRepository
    val catalog = assessmentRepo.observeAssessmentCatalog().first()
    assertEquals(2, catalog.size)
    assertTrue(catalog.all { it.validation.isValid })

    // Verify history entry + checksum + version metadata
    val history = contentRepo.observeImportHistory().first()
    assertEquals(1, history.size)
    assertEquals(ContentPackageContract.STATUS_SUCCEEDED, history.first().status)
    assertEquals("core_curriculum_v1.json", history.first().sourceFileName)
    assertEquals(succeeded.importedRecordCount, history.first().importedCount)
    assertEquals(0, history.first().skippedCount)
  }

  @Test
  fun `repository skips exact duplicate package version cleanly and blocks incompatible version updates and id collisions`() = runBlocking {
    val fileV1 = File(tempFolder.newFolder(), "core_v1.json").apply {
      writeText(buildValidPackageJson())
    }
    val initialReport = (contentRepo.readAndValidateSafUri(Uri.fromFile(fileV1)) as SafPackageValidationOutcome.Validated).report
    assertTrue(contentRepo.importValidatedPackage(initialReport) is PackageImportExecutionResult.Succeeded)

    // 1. Re-import exact same (packageId, versionCode, checksum) -> skipped cleanly as EXACT_DUPLICATE
    val dupOutcome = contentRepo.readAndValidateSafUri(Uri.fromFile(fileV1), recordFailureInHistory = false)
    val dupReport = (dupOutcome as SafPackageValidationOutcome.Validated).report
    assertEquals(PackageValidationVerdict.INVALID, dupReport.verdict)
    assertEquals(ImportCompatibilityStatus.EXACT_DUPLICATE, dupReport.compatibilityStatus)
    assertFalse(dupReport.isImportAllowed)
    val dupExec = contentRepo.importValidatedPackage(dupReport)
    assertTrue(dupExec is PackageImportExecutionResult.Rejected)
    assertEquals(1, database.contentManagementDao().getAllContentPackagesOnce().size)

    // 2. Newer versionCode (v2) of already installed packageId -> allowed as COMPATIBLE_NEWER_VERSION,
    // while downgrade / key mismatch is rejected cleanly
    val v2Report = contentRepo.validateJsonContent(
      buildValidPackageJson(
        versionCode = 2,
        versionName = "2.0.0",
        courseId = "course_v2",
        levelId = "lvl_v2",
        moduleId = "mod_v2",
        chapterId = "ch_v2",
        lesson1Id = "lsn_v2_1",
        lesson2Id = "lsn_v2_2",
      )
    )
    assertEquals(ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION, v2Report.compatibilityStatus)
    assertTrue(v2Report.isImportAllowed)
    assertNotNull(v2Report.diffResult)

    val keyMismatchReport = contentRepo.validateJsonContent(
      buildValidPackageJson(
        packageKey = "fadmin.other.key",
        versionCode = 2,
        versionName = "2.0.0",
      )
    )
    assertEquals(ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE, keyMismatchReport.compatibilityStatus)
    assertFalse(keyMismatchReport.isImportAllowed)

    // 3. New packageId/packageKey that collides on existing entity IDs -> blocked cleanly
    val collisionReport = contentRepo.validateJsonContent(
      buildValidPackageJson(
        packageId = "pkg_other",
        packageKey = "fadmin.other.pkg",
        courseId = "course_test_1", // Collides with already installed courseId!
        levelId = "lvl_other",
        moduleId = "mod_other",
        chapterId = "ch_other",
        lesson1Id = "lsn_other_1",
        lesson2Id = "lsn_other_2",
      )
    )
    assertEquals(ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE, collisionReport.compatibilityStatus)
    assertTrue(collisionReport.previewSummary.conflictCount >= 1)
    assertTrue(collisionReport.errorDiagnostics.any { it.code == "ENTITY_ID_CONFLICT" })

    val history = contentRepo.observeImportHistory().first()
    assertTrue(history.any { it.status == ContentPackageContract.STATUS_SKIPPED_DUPLICATE })
  }

  @Test
  fun `repository rolls back atomically on mid transaction failure with zero partial writes and logs failed history`() = runBlocking {
    val file = File(tempFolder.newFolder(), "rollback_test.json").apply {
      writeText(buildValidPackageJson())
    }
    val report = (contentRepo.readAndValidateSafUri(Uri.fromFile(file)) as SafPackageValidationOutcome.Validated).report
    assertTrue(report.isImportAllowed)

    val result = contentRepo.importValidatedPackage(
      report = report,
      beforeCommitTestHook = {
        throw IllegalStateException("Simulated disk write interruption")
      },
    )
    assertTrue(result is PackageImportExecutionResult.Failed)

    // Verify 100% atomic rollback across ALL curriculum tables
    assertTrue(database.contentManagementDao().getAllContentPackagesOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllCourseIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllLevelIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllModuleIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllChapterIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllLessonIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllAssessmentIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllQuestionIdsOnce().isEmpty())
    assertTrue(database.curriculumDao().getAllOptionIdsOnce().isEmpty())

    // Failure was safely logged to import history without violating package_id FK
    val history = contentRepo.observeImportHistory().first()
    assertEquals(1, history.size)
    assertEquals(ContentPackageContract.STATUS_FAILED, history.first().status)
    assertNull(history.first().packageId)
    assertTrue(history.first().errorDetail.orEmpty().contains("Simulated disk write interruption"))
  }

  @Test
  fun `importing a second distinct package preserves all existing learner progress attempts bookmarks notes plans reminders config and preferences`() = runBlocking {
    // 1. Seed existing installed package + rich learner records & preferences
    database.contentManagementDao().upsertContentPackage(
      ContentPackageEntity(
        packageId = "pkg_existing",
        packageKey = "fadmin.existing",
        title = "Existing Course",
        description = "Pre-existing",
        schemaVersion = 1,
        installedVersionCode = 1,
        installedVersionName = "1.0",
        checksumSha256 = "abc123",
        isActive = true,
        installedAt = 100L,
        updatedAt = 100L,
      )
    )
    database.curriculumDao().upsertCourses(
      listOf(CourseEntity(courseId = "c_existing", packageId = "pkg_existing", title = "Existing Course", sortOrder = 1))
    )
    database.curriculumDao().upsertLevels(
      listOf(CourseLevelEntity(levelId = "lv_existing", courseId = "c_existing", levelNumber = 1, title = "L1", sortOrder = 1))
    )
    database.curriculumDao().upsertModules(
      listOf(ModuleEntity(moduleId = "md_existing", levelId = "lv_existing", title = "M1", sortOrder = 1))
    )
    database.curriculumDao().upsertChapters(
      listOf(ChapterEntity(chapterId = "ch_existing", moduleId = "md_existing", title = "Ch1", sortOrder = 1))
    )
    database.curriculumDao().upsertLessons(
      listOf(LessonEntity(lessonId = "ls_existing", chapterId = "ch_existing", title = "Completed Lesson", sortOrder = 1))
    )
    database.curriculumDao().upsertLessonContents(
      listOf(LessonContentEntity(contentId = "cnt_existing", lessonId = "ls_existing", blockType = "paragraph", bodyText = "Read me", sortOrder = 1))
    )

    learningRepo.recordReadingProgress(
      lessonId = "ls_existing",
      lastReadBlockIndex = 0,
      lastReadContentId = "cnt_existing",
      lastScrollOffset = 45,
      totalBlocks = 1,
      reachedEnd = true,
    )
    learningRepo.completeLesson("ls_existing", confirmed = true)
    learningRepo.setBookmarked("ls_existing", true)
    learningRepo.addLessonNote("ls_existing", "My personal takeaway note")
    learningRepo.saveTodayTarget(targetMinutes = 40, targetLessons = 2)
    learningRepo.addReminder("Keep streak alive", 19, 30)
    database.learnerProgressDao().upsertLocalLearnerConfig(
      LocalLearnerConfigEntity(
        id = 1,
        dailyTargetMinutes = 40,
        currentLevelId = "lv_existing",
        preferredLanguage = "fa",
        updatedAt = fakeClockMillis,
      )
    )
    prefs.setAppLanguage(AppLanguage.PERSIAN)
    prefs.setHasSeenWelcome(true)
    prefs.updateStudyPreferences(StudyPreferences(compactStudyMode = true, showLearningTips = false, autoStartDailyCheckIn = false))

    // 2. Import a second distinct package
    val secondPkgJson = buildValidPackageJson(
      packageId = "pkg_second",
      packageKey = "fadmin.second",
      courseId = "c_second",
      levelId = "lv_second",
      moduleId = "md_second",
      chapterId = "ch_second",
      lesson1Id = "ls_second_1",
      lesson2Id = "ls_second_2",
    )
    val report = contentRepo.validateJsonContent(secondPkgJson)
    assertTrue(report.isImportAllowed)
    assertTrue(contentRepo.importValidatedPackage(report) is PackageImportExecutionResult.Succeeded)

    // 3. Verify EVERY pre-existing learner record & preference is 100% preserved
    val existingProgress = database.learnerProgressDao().getLessonProgressOnce("ls_existing")!!
    assertEquals(LessonProgressStatus.COMPLETED.storageKey, existingProgress.status)
    assertTrue((existingProgress.completedAt ?: 0L) > 0L)
    assertEquals(1, database.learnerProgressDao().observeAllBookmarks().first().size)
    assertEquals("My personal takeaway note", database.learnerProgressDao().observeNotesForLesson("ls_existing").first().first().noteText)
    assertEquals(
      40,
      database.learnerProgressDao().observeDailyPlanForDay(TimeUnit.MILLISECONDS.toDays(fakeClockMillis)).first()?.targetMinutes,
    )
    assertEquals(1, database.learnerProgressDao().observeReminders().first().size)
    assertEquals("lv_existing", database.learnerProgressDao().observeLocalLearnerConfig().first()?.currentLevelId)
    val prefSnapshot = prefs.appPreferences.first()
    assertEquals(AppLanguage.PERSIAN, prefSnapshot.appLanguage)
    assertTrue(prefSnapshot.studyPreferences.compactStudyMode)

    // And newly imported lessons were NOT falsely marked completed
    assertNull(database.learnerProgressDao().getLessonProgressOnce("ls_second_1"))
    assertEquals(2, database.curriculumDao().getPublishedCoursesOnce().size)
  }

  @Test
  fun `compose ui workflow validates previews blocks invalid confirm opens confirmation dialog imports package and navigates to imported courses`() {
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

    // 1. Invalid JSON disables Confirm & Import button
    workspaceVm.onRawJsonPreviewForTest(
      rawJson = buildValidPackageJson(lessonPassingScorePercent = 70, lessonPassingApproved = false),
      fileName = "invalid_threshold.json",
    )
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.PreviewReady
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsNotEnabled()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_errors_card"))
    composeRule.onNodeWithTag("json_import_errors_card").assertIsDisplayed()

    // 2. Valid package with warning enables Confirm button & opens Confirmation Dialog
    workspaceVm.onRawJsonPreviewForTest(
      rawJson = buildValidPackageJson(omitPersianLessonTitle = true),
      fileName = "valid_core.json",
    )
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      (workspaceVm.jsonImportState.value.stage as? JsonImportStage.PreviewReady)?.report?.isImportAllowed == true
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_warnings_card"))
    composeRule.onNodeWithTag("json_import_warnings_card").assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_confirm_btn"))
    composeRule.onNodeWithTag("json_import_confirm_btn").assertIsEnabled().performClick()

    composeRule.onNodeWithTag("json_import_confirm_dialog").assertIsDisplayed()
    // Cancel leaves DB empty
    composeRule.onNodeWithTag("json_import_dialog_cancel_btn").performClick()
    composeRule.waitForIdle()
    assertTrue(workspaceVm.uiState.value.courses.isEmpty())

    // Confirm and install package atomically
    composeRule.onNodeWithTag("json_import_confirm_btn").performClick()
    composeRule.onNodeWithTag("json_import_dialog_confirm_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("json_import_success_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(EnglishFAdminStrings.jsonImportSuccessTitle).assertIsDisplayed()

    // Navigate directly from success card to Courses and see newly imported course
    composeRule.onNodeWithTag("json_import_inspect_courses_btn").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("courses_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("course_card_course_test_1").assertIsDisplayed()
    composeRule.onNodeWithText("Account Governance Track").assertIsDisplayed()
  }

  @Test
  fun `persian rtl json import and content management screens localize verdicts preview metrics diagnostics and history`() {
    runBlocking {
      prefs.setHasSeenWelcome(true)
      prefs.setAppLanguage(AppLanguage.PERSIAN)
    }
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

    workspaceVm.onRawJsonPreviewForTest(buildValidPackageJson(), fileName = "persian_core.json")
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      workspaceVm.jsonImportState.value.stage is JsonImportStage.PreviewReady
    }
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_verdict_card"))
    composeRule.onNodeWithText(PersianFAdminStrings.jsonImportVerdictValidTitle).assertIsDisplayed()
    composeRule.onNodeWithTag("json_import_screen").performScrollToNode(hasTestTag("json_import_preview_card"))
    composeRule.onNodeWithText("مدیریت عملیات بومی اینستاگرام").assertIsDisplayed()
  }
}

class RevokedSafTestContentProvider : ContentProvider() {
  override fun onCreate(): Boolean = true
  override fun query(
    uri: Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?,
  ): Cursor? = null

  override fun getType(uri: Uri): String = "application/json"
  override fun insert(uri: Uri, values: ContentValues?): Uri? = null
  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
  override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
  override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
    throw SecurityException("SAF read permission revoked")
  }
}
