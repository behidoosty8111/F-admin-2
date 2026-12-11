package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.LessonCompletionBlocker
import com.example.data.repository.LessonCompletionOutcome
import com.example.data.repository.OfflineCurriculumRepository
import com.example.domain.lesson.CalloutKind
import com.example.domain.lesson.LessonContentBlockParser
import com.example.domain.lesson.ParsedLessonBlock
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.navigation.FAdminRoute
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.learning.LessonReaderScreen
import com.example.ui.screens.learning.parseInlineFormattedText
import com.example.ui.screens.study.LearningHistoryScreen
import com.example.ui.screens.study.LearningProgressScreen
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.robolectric.shadows.ShadowLooper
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
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminLessonReaderTest {

  @get:Rule
  val composeRule = createComposeRule()

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var database: FAdminDatabase
  private lateinit var learningRepo: LearningRepository
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository
  private var fakeTimeMillis: Long = 100_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    fakeTimeMillis = 100_000L
    learningRepo = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      clockMillis = { fakeTimeMillis },
      database = database,
    )
    contentRepo = ContentPackageRepository(database.contentManagementDao())
    curriculumRepo = OfflineCurriculumRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
    )
  }

  @After
  fun tearDown() {
    database.close()
  }

  private suspend fun seedRichCurriculum(
    db: FAdminDatabase = database,
    includeLesson1Content: Boolean = true,
    includePracticalExerciseOnLesson1: Boolean = false,
  ) {
    db.contentManagementDao().upsertContentPackage(
      ContentPackageEntity(
        packageId = "pkg_test",
        packageKey = "test.reader.pkg",
        title = "Reader Test Package",
        description = "Test fixture",
        schemaVersion = 1,
        installedVersionCode = 1,
        installedVersionName = "1.0.0",
        checksumSha256 = "sha256_test",
        isActive = true,
        installedAt = 1000L,
        updatedAt = 1000L,
      )
    )
    db.curriculumDao().upsertCourses(
      listOf(
        CourseEntity(
          courseId = "course_1",
          packageId = "pkg_test",
          title = "Instagram Operations",
          titleFa = "مدیریت عملیاتی اینستاگرام",
          subtitle = "Core workflows",
          subtitleFa = "فرآیندهای اصلی",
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
          description = "Core setup",
          sortOrder = 1,
        ),
        CourseLevelEntity(
          levelId = "lvl_2",
          courseId = "course_1",
          levelNumber = 2,
          title = "Level 2: Growth",
          titleFa = "سطح ۲: رشد",
          description = "Growth phase",
          sortOrder = 2,
        ),
      )
    )
    db.curriculumDao().upsertModules(
      listOf(
        ModuleEntity(
          moduleId = "mod_1",
          levelId = "lvl_1",
          title = "Profile Architecture",
          titleFa = "معماری پروفایل",
          sortOrder = 1,
        ),
        ModuleEntity(
          moduleId = "mod_2",
          levelId = "lvl_2",
          title = "Analytics Mastery",
          titleFa = "تسلط بر آمار",
          sortOrder = 1,
        ),
      )
    )
    db.curriculumDao().upsertChapters(
      listOf(
        ChapterEntity(
          chapterId = "ch_1",
          moduleId = "mod_1",
          title = "Bio & Identity",
          titleFa = "بیو و هویت",
          sortOrder = 1,
        ),
        ChapterEntity(
          chapterId = "ch_2",
          moduleId = "mod_2",
          title = "Insights Dashboard",
          titleFa = "داشبورد آمار",
          sortOrder = 1,
        ),
      )
    )
    db.curriculumDao().upsertLessons(
      listOf(
        LessonEntity(
          lessonId = "lsn_1",
          chapterId = "ch_1",
          title = "Crafting a Clear Bio",
          titleFa = "نوشتن بیوگرافی شفاف",
          summary = "Establish a crisp positioning statement.",
          summaryFa = "تدوین معرفی شفاف و حرفه‌ای برای پیج.",
          estimatedMinutes = 9,
          difficulty = "beginner",
          sortOrder = 1,
        ),
        LessonEntity(
          lessonId = "lsn_2",
          chapterId = "ch_1",
          title = "Action Buttons Setup",
          titleFa = "تنظیم دکمه‌های اقدام",
          summary = "Configure native contact actions.",
          summaryFa = "پیکربندی دکمه‌های ارتباطی بومی.",
          estimatedMinutes = 6,
          difficulty = "intermediate",
          sortOrder = 2,
        ),
        LessonEntity(
          lessonId = "lsn_3",
          chapterId = "ch_2",
          title = "Reach vs Impressions",
          titleFa = "ریچ در برابر ایمپرشن",
          summary = "Understand native reach metrics.",
          estimatedMinutes = 12,
          difficulty = "advanced",
          sortOrder = 1,
        ),
      )
    )
    db.curriculumDao().upsertLearningObjectives(
      listOf(
        LearningObjectiveEntity(
          objectiveId = "obj_1",
          lessonId = "lsn_1",
          statement = "Define value proposition in 150 characters",
          statementFa = "تعریف ارزش پیشنهادی در ۱۵۰ کاراکتر",
          sortOrder = 1,
        ),
        LearningObjectiveEntity(
          objectiveId = "obj_2",
          lessonId = "lsn_1",
          statement = "Verify native category visibility",
          statementFa = "بررسی نمایش دسته‌بندی بومی اکانت",
          sortOrder = 2,
        ),
      )
    )

    if (includeLesson1Content) {
      db.curriculumDao().upsertLessonContents(
        listOf(
          LessonContentEntity(
            contentId = "blk_01_heading",
            lessonId = "lsn_1",
            blockType = "heading",
            bodyText = "Bio Structure Blueprint",
            bodyTextFa = "ساختار استاندارد بیو",
            metadataJson = """{"level":1}""",
            sortOrder = 1,
          ),
          LessonContentEntity(
            contentId = "blk_02_paragraph",
            lessonId = "lsn_1",
            blockType = "paragraph",
            bodyText = "Use **clear keywords** and *concise proof* in your profile.",
            bodyTextFa = "از **کلمات کلیدی شفاف** و *شواهد کوتاه* استفاده کنید.",
            metadataJson = "",
            sortOrder = 2,
          ),
          LessonContentEntity(
            contentId = "blk_03_unordered",
            lessonId = "lsn_1",
            blockType = "unordered_list",
            bodyText = "- Who you serve\n- What outcome you deliver",
            bodyTextFa = "- مخاطب هدف\n- نتیجه مشخص",
            metadataJson = """{"title":"Core Elements","title_fa":"اجزای اصلی"}""",
            sortOrder = 3,
          ),
          LessonContentEntity(
            contentId = "blk_04_ordered",
            lessonId = "lsn_1",
            blockType = "ordered_list",
            bodyText = "1. Open Edit Profile\n2. Update Bio field",
            bodyTextFa = "۱. باز کردن ویرایش پروفایل\n۲. تغییر متن بیو",
            metadataJson = "",
            sortOrder = 4,
          ),
          LessonContentEntity(
            contentId = "blk_05_note",
            lessonId = "lsn_1",
            blockType = "note",
            bodyText = "Keep links unified inside the native Links section.",
            bodyTextFa = "لینک‌ها را در بخش بومی Links مرتب کنید.",
            metadataJson = """{"title":"Native Link Slots"}""",
            sortOrder = 5,
          ),
          LessonContentEntity(
            contentId = "blk_06_tip",
            lessonId = "lsn_1",
            blockType = "tip",
            bodyText = "Place searchable terms inside the Name field.",
            bodyTextFa = "عبارت قابل جستجو را در فیلد Name قرار دهید.",
            metadataJson = "",
            sortOrder = 6,
          ),
          LessonContentEntity(
            contentId = "blk_07_warning",
            lessonId = "lsn_1",
            blockType = "warning",
            bodyText = "Avoid keyword stuffing across bio lines.",
            bodyTextFa = "از تکرار بی‌مورد کلمات کلیدی خودداری کنید.",
            metadataJson = "",
            sortOrder = 7,
          ),
          LessonContentEntity(
            contentId = "blk_08_quote",
            lessonId = "lsn_1",
            blockType = "quote",
            bodyText = "Clarity beats cleverness in mobile profile headers.",
            bodyTextFa = "شفافیت همیشه از ابهام موثرتر است.",
            metadataJson = """{"attribution":"Academy Standard","attribution_fa":"استاندارد آکادمی"}""",
            sortOrder = 8,
          ),
          LessonContentEntity(
            contentId = "blk_09_example",
            lessonId = "lsn_1",
            blockType = "example",
            bodyText = "Online ceramic studio | Handcrafted tableware | Orders via DM",
            bodyTextFa = "استودیو سرامیک | ظروف دست‌ساز | سفارش از طریق دایرکت",
            metadataJson = """{"title":"Shop Example","title_fa":"مثال فروشگاه"}""",
            sortOrder = 9,
          ),
          LessonContentEntity(
            contentId = "blk_10_steps",
            lessonId = "lsn_1",
            blockType = "steps",
            bodyText = "",
            bodyTextFa = "",
            metadataJson = """{"title":"Bio Audit Checklist","steps":["Read profile on small screen","Verify CTA","Check contrast"]}""",
            sortOrder = 10,
          ),
          LessonContentEntity(
            contentId = "blk_11_table",
            lessonId = "lsn_1",
            blockType = "table",
            bodyText = "",
            bodyTextFa = "",
            metadataJson = """{"caption":"Bio Lines","headers":["Line","Purpose"],"rows":[["Line 1","Identity"],["Line 2","Value"]]}""",
            sortOrder = 11,
          ),
          LessonContentEntity(
            contentId = "blk_12_image",
            lessonId = "lsn_1",
            blockType = "image",
            bodyText = "",
            bodyTextFa = "",
            metadataJson = """{"drawable":"img_welcome_hero","caption":"Local academy figure","alt":"Academy visual"}""",
            sortOrder = 12,
          ),
          LessonContentEntity(
            contentId = "blk_13_unsupported",
            lessonId = "lsn_1",
            blockType = "interactive_3d_widget",
            bodyText = "Future widget",
            bodyTextFa = "",
            metadataJson = "",
            sortOrder = 13,
          ),
          LessonContentEntity(
            contentId = "blk_14_malformed",
            lessonId = "lsn_1",
            blockType = "table",
            bodyText = "",
            bodyTextFa = "",
            metadataJson = "{broken-json",
            sortOrder = 14,
          ),
        )
      )
    }

    // Lesson 2 has simple valid content so unlocking & navigating works cleanly
    db.curriculumDao().upsertLessonContents(
      listOf(
        LessonContentEntity(
          contentId = "blk_lsn2_1",
          lessonId = "lsn_2",
          blockType = "paragraph",
          bodyText = "Enable Email, Call, or Directions in Contact Options.",
          bodyTextFa = "گزینه‌های تماس را در تنظیمات فعال کنید.",
          metadataJson = "",
          sortOrder = 1,
        )
      )
    )

    if (includePracticalExerciseOnLesson1) {
      db.curriculumDao().upsertPracticalExercises(
        listOf(
          PracticalExerciseEntity(
            exerciseId = "ex_bio_draft",
            lessonId = "lsn_1",
            title = "Draft 3 Bio Variations",
            titleFa = "نگارش ۳ نسخه بیو",
            instructions = "Write three clear variations using native character limits.",
            instructionsFa = "سه نسخه شفاف با رعایت محدودیت کاراکتر بنویسید.",
            checklistJson = """["Variant A written","Variant B written"]""",
            sortOrder = 1,
          )
        )
      )
    }
  }

  @Test
  fun `1_opening valid lesson returns full hierarchy objectives and metadata`() = runTest {
    seedRichCurriculum()

    val state = curriculumRepo.observeLessonReader("lsn_1")
      .first { it !is CurriculumResourceState.Loading }
    assertTrue(state is CurriculumResourceState.Success)
    val data = (state as CurriculumResourceState.Success).data

    assertEquals("Instagram Operations", data.course.title)
    assertEquals("Level 1: Foundations", data.level.title)
    assertEquals("Profile Architecture", data.module.title)
    assertEquals("Bio & Identity", data.chapter.title)
    assertEquals("Crafting a Clear Bio", data.lessonNode.lesson.title)
    assertEquals(9, data.lessonNode.lesson.estimatedMinutes)
    assertEquals(2, data.lessonNode.objectives.size)
    assertEquals(14, data.contents.size)
    assertNull(data.previousLesson)
    assertEquals("lsn_2", data.nextLesson?.lessonId)
    assertEquals(LessonProgressStatus.LOCKED, data.nextLesson?.status)
  }

  @Test
  fun `2_renders all supported content blocks plus unsupported and malformed diagnostics`() = runTest {
    seedRichCurriculum()

    val rawBlocks = database.curriculumDao().getLessonContentsOnce("lsn_1")
    val parsedEn = LessonContentBlockParser.parseBlocks(rawBlocks, AppLanguage.ENGLISH)

    assertEquals(14, parsedEn.size)
    assertTrue(parsedEn[0] is ParsedLessonBlock.Heading)
    assertTrue(parsedEn[1] is ParsedLessonBlock.Paragraph)
    assertFalse((parsedEn[2] as ParsedLessonBlock.BulletList).ordered)
    assertTrue((parsedEn[3] as ParsedLessonBlock.BulletList).ordered)
    assertEquals(CalloutKind.NOTE, (parsedEn[4] as ParsedLessonBlock.Callout).kind)
    assertEquals(CalloutKind.TIP, (parsedEn[5] as ParsedLessonBlock.Callout).kind)
    assertEquals(CalloutKind.WARNING, (parsedEn[6] as ParsedLessonBlock.Callout).kind)
    assertEquals("Academy Standard", (parsedEn[7] as ParsedLessonBlock.Quote).attribution)
    assertTrue(parsedEn[8] is ParsedLessonBlock.Example)
    assertEquals(3, (parsedEn[9] as ParsedLessonBlock.Steps).steps.size)
    assertEquals(listOf("Line", "Purpose"), (parsedEn[10] as ParsedLessonBlock.Table).headers)
    assertEquals("img_welcome_hero", (parsedEn[11] as ParsedLessonBlock.LocalImage).drawableName)
    assertTrue(parsedEn[12] is ParsedLessonBlock.Unsupported)
    assertTrue(parsedEn[13] is ParsedLessonBlock.Malformed)

    // Remote URLs in image blocks must be rejected offline as Malformed
    val remoteImageBlock = LessonContentBlockParser.parseSingleBlock(
      LessonContentEntity(
        contentId = "img_remote",
        lessonId = "lsn_1",
        blockType = "image",
        bodyText = "https://example.com/photo.jpg",
      ),
      AppLanguage.ENGLISH,
    )
    assertTrue(remoteImageBlock is ParsedLessonBlock.Malformed)

    val state = curriculumRepo.observeLessonReader("lsn_1")
      .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = state,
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
        )
      }
    }

    // Header + hierarchy context + objectives render cleanly
    composeRule.onAllNodesWithText("Crafting a Clear Bio").onFirst().assertIsDisplayed()
    composeRule.onNodeWithText("Define value proposition in 150 characters").assertIsDisplayed()

    // Scroll through blocks and verify diagnostics & specialized blocks are rendered
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_block_blk_13_unsupported"))
    composeRule.onNodeWithText(EnglishFAdminStrings.readerUnsupportedBlockTitle).assertIsDisplayed()

    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_block_blk_14_malformed"))
    composeRule.onNodeWithText(EnglishFAdminStrings.readerMalformedBlockTitle).assertIsDisplayed()
  }

  @Test
  fun `3_handles missing lesson content gracefully and blocks completion`() = runTest {
    seedRichCurriculum(includeLesson1Content = false)

    val outcome = learningRepo.completeLesson(lessonId = "lsn_1", confirmed = true)
    assertEquals(
      LessonCompletionOutcome.Blocked(LessonCompletionBlocker.MISSING_CONTENT),
      outcome,
    )

    val state = curriculumRepo.observeLessonReader("lsn_1")
      .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = state,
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
        )
      }
    }

    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_reader_empty_content"))
    composeRule.onNodeWithTag("lesson_reader_empty_content").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_complete_btn"))
    composeRule.onNodeWithTag("lesson_complete_btn").assertIsNotEnabled()
  }

  @Test
  fun `4_renders persian RTL localization and localized content blocks`() = runTest {
    seedRichCurriculum()

    val state = curriculumRepo.observeLessonReader("lsn_1")
      .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.PERSIAN) {
        LessonReaderScreen(
          resourceState = state,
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
        )
      }
    }

    composeRule.onAllNodesWithText("نوشتن بیوگرافی شفاف").onFirst().assertIsDisplayed()
    composeRule.onNodeWithText("تعریف ارزش پیشنهادی در ۱۵۰ کاراکتر").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_block_blk_01_heading"))
    composeRule.onNodeWithText("ساختار استاندارد بیو").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_block_blk_09_example"))
    composeRule.onNodeWithText(PersianFAdminStrings.readerBlockExampleBadge).assertIsDisplayed()
  }

  @Test
  fun `5_and_6_saves reading position without auto completion and restores on reopen`() = runTest {
    seedRichCurriculum()

    // Save reading progress partway through lesson (block 7, scrollOffset 42, not reachedEnd)
    val saved = learningRepo.recordReadingProgress(
      lessonId = "lsn_1",
      lastReadBlockIndex = 7,
      lastReadContentId = "blk_08_quote",
      lastScrollOffset = 42,
      totalBlocks = 14,
      reachedEnd = false,
      additionalTimeSpentSeconds = 65L,
    )
    assertTrue(saved)

    val row = database.learnerProgressDao().getLessonProgressOnce("lsn_1")
    assertNotNull(row)
    assertEquals(LessonProgressStatus.IN_PROGRESS.storageKey, row?.status)
    assertNull(row?.completedAt)
    assertEquals(7, row?.lastReadBlockIndex)
    assertEquals("blk_08_quote", row?.lastReadContentId)
    assertEquals(42, row?.lastScrollOffset)
    assertFalse(row?.reachedEnd == true)
    assertTrue((row?.completionPercent ?: 0) in 1..99)
    assertEquals(65L, row?.timeSpentSeconds)

    // No duplicate rows created when recording again
    learningRepo.recordReadingProgress(
      lessonId = "lsn_1",
      lastReadBlockIndex = 9,
      lastReadContentId = "blk_10_steps",
      lastScrollOffset = 10,
      totalBlocks = 14,
      reachedEnd = false,
      additionalTimeSpentSeconds = 15L,
    )
    val allProgress = database.learnerProgressDao().getAllLessonProgressOnce()
    assertEquals(1, allProgress.size)
    assertEquals(80L, allProgress.first().timeSpentSeconds)

    // Reopen LessonReaderScreen and verify Compose restores scroll to saved block (blk_10_steps)
    val restoredState = curriculumRepo.observeLessonReader("lsn_1")
      .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success

    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = restoredState,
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
        )
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("lesson_block_blk_10_steps").assertIsDisplayed()
  }

  @Test
  fun `7_8_9_10_11_premature completion blocked and explicit completion unlocks next lesson and recalculates progress`() =
    runTest {
      seedRichCurriculum(includePracticalExerciseOnLesson1 = true)

      // 7a. Unconfirmed blocked
      assertEquals(
        LessonCompletionOutcome.Blocked(LessonCompletionBlocker.NOT_CONFIRMED),
        learningRepo.completeLesson("lsn_1", confirmed = false),
      )

      // 7b. End not reached blocked
      learningRepo.recordReadingProgress(
        lessonId = "lsn_1",
        lastReadBlockIndex = 2,
        lastReadContentId = "blk_03_unordered",
        lastScrollOffset = 0,
        totalBlocks = 14,
        reachedEnd = false,
      )
      assertEquals(
        LessonCompletionOutcome.Blocked(LessonCompletionBlocker.END_NOT_REACHED),
        learningRepo.completeLesson("lsn_1", confirmed = true),
      )

      // 7c. Pending practical exercise blocked even after end reached
      learningRepo.recordReadingProgress(
        lessonId = "lsn_1",
        lastReadBlockIndex = 13,
        lastReadContentId = "blk_14_malformed",
        lastScrollOffset = 0,
        totalBlocks = 14,
        reachedEnd = true,
      )
      assertEquals(
        LessonCompletionOutcome.Blocked(LessonCompletionBlocker.PENDING_EXERCISES),
        learningRepo.completeLesson("lsn_1", confirmed = true),
      )

      // Mark practical exercise completed
      assertTrue(learningRepo.setPracticalExerciseCompleted("lsn_1", "ex_bio_draft", true))

      // 8 & 9. Explicit confirmed completion succeeds with valid completedAt > 0
      fakeTimeMillis = 555_000L
      val outcome = learningRepo.completeLesson("lsn_1", confirmed = true, additionalTimeSpentSeconds = 30L)
      assertTrue(outcome is LessonCompletionOutcome.Completed)
      val completedOutcome = outcome as LessonCompletionOutcome.Completed
      assertEquals(555_000L, completedOutcome.completedAt)
      assertEquals("lsn_2", completedOutcome.unlockedNextLessonId)

      val lsn1Row = database.learnerProgressDao().getLessonProgressOnce("lsn_1")
      assertEquals(LessonProgressStatus.COMPLETED.storageKey, lsn1Row?.status)
      assertEquals(100, lsn1Row?.completionPercent)
      assertEquals(555_000L, lsn1Row?.completedAt)

      // 10 & 11. Chapter/Module/Level/Course/Dashboard/History & Next Lesson unlock updated
      val hierarchy = curriculumRepo.observeCurriculumHierarchy().first()
      val course = hierarchy.first()
      assertEquals(1, course.summary.completedLessons)
      assertEquals(33, course.summary.progressPercent) // 1 of 3 active lessons
      assertEquals(50, course.levels.first().summary.progressPercent) // 1 of 2 in level 1

      val statuses = course.levels.flatMap { it.modules }.flatMap { it.chapters }.flatMap { it.lessons }
        .associate { it.lesson.lessonId to it.status }
      assertEquals(LessonProgressStatus.COMPLETED, statuses["lsn_1"])
      assertEquals(LessonProgressStatus.AVAILABLE, statuses["lsn_2"])
      assertEquals(LessonProgressStatus.LOCKED, statuses["lsn_3"])

      val dashboard = learningRepo.observeDashboardMetrics().first()
      assertEquals(1, dashboard.completedLessons)
      assertEquals(33, dashboard.overallProgressPercent)
      assertTrue(dashboard.todayCompletedMinutes >= 9)

      val history = learningRepo.observeLearningHistory().first()
      assertTrue(history.any { it.title == "Crafting a Clear Bio" && it.detail.contains("completed") })

      // Complete lsn_2 -> must unlock lvl_2 and lsn_3!
      learningRepo.recordReadingProgress("lsn_2", 0, "blk_lsn2_1", 0, 1, reachedEnd = true)
      val outcome2 = learningRepo.completeLesson("lsn_2", confirmed = true)
      assertTrue(outcome2 is LessonCompletionOutcome.Completed)
      assertEquals("lsn_3", (outcome2 as LessonCompletionOutcome.Completed).unlockedNextLessonId)

      val lvl2Prog = database.learnerProgressDao().getLevelProgressOnce("lvl_2")
      assertNotNull(lvl2Prog)
      assertTrue(lvl2Prog?.isUnlocked == true)
      val config = database.learnerProgressDao().getLocalLearnerConfigOnce()
      assertEquals("lvl_2", config?.currentLevelId)
    }

  @Test
  fun `8_ui confirmation dialog completes lesson on screen`() {
    runBlocking {
      seedRichCurriculum()
      learningRepo.recordReadingProgress(
        lessonId = "lsn_1",
        lastReadBlockIndex = 13,
        lastReadContentId = "blk_14_malformed",
        lastScrollOffset = 0,
        totalBlocks = 14,
        reachedEnd = true,
      )
    }

    val viewModel = LearningWorkspaceViewModel(
      learningRepository = learningRepo,
      contentPackageRepository = contentRepo,
      curriculumRepository = curriculumRepo,
    )

    composeRule.setContent {
      val readerFlow = remember { viewModel.observeLessonReader("lsn_1") }
      val state = readerFlow.collectAsStateWithLifecycleForTest()
      val wsState by viewModel.uiState.collectAsStateWithLifecycle()
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = state,
          lastCompletionOutcome = wsState.lastCompletionOutcome,
          onClearCompletionOutcome = viewModel::clearCompletionOutcome,
          onBack = {},
          onNavigateToLesson = {},
          onReturnToChapter = {},
          onReturnToCurriculum = {},
          onRecordReadingProgress = viewModel::recordReadingProgress,
          onSetExerciseCompleted = viewModel::setPracticalExerciseCompleted,
          onCompleteLesson = viewModel::completeLesson,
          onSetBookmarked = viewModel::setLessonBookmarked,
          onAddNote = viewModel::addLessonNote,
          onUpdateNote = viewModel::updateLessonNote,
          onDeleteNote = viewModel::deleteLessonNote,
        )
      }
    }

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_content_list").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_complete_btn"))
    composeRule.onNodeWithTag("lesson_complete_btn").assertIsEnabled().performClick()

    composeRule.onNodeWithTag("lesson_completion_confirm_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("lesson_completion_confirm_btn").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_completed_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_completed_card").assertIsDisplayed()
    runBlocking {
      val persisted = database.learnerProgressDao().getLessonProgressOnce("lsn_1")
      assertEquals(LessonProgressStatus.COMPLETED.storageKey, persisted?.status)
      assertTrue((persisted?.completedAt ?: 0L) > 0L)
    }
  }

  @Test
  fun `12_prevents access to locked lesson via direct navigation and writes no progress`() {
    val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    try {
      runBlocking {
        seedRichCurriculum()
      }

      val prefsStore = PreferenceDataStoreFactory.create(
        scope = dsScope,
        produceFile = { File(tempFolder.newFolder(), "locked_nav_test.preferences_pb") },
      )
      val prefs = AppPreferencesDataStore(prefsStore)
      runBlocking {
        prefs.setAppLanguage(AppLanguage.ENGLISH)
        prefs.setHasSeenWelcome(true)
      }
      val sessionViewModel = FAdminSessionViewModel(prefs)
      val workspaceViewModel = LearningWorkspaceViewModel(
        learningRepository = learningRepo,
        contentPackageRepository = contentRepo,
        curriculumRepository = curriculumRepo,
      )

      composeRule.setContent {
        val navController = rememberNavController()
        val sessionState by sessionViewModel.uiState.collectAsStateWithLifecycle()
        FAdminTheme(language = sessionState.language) {
          FAdminAppRoot(
            sessionViewModel = sessionViewModel,
            workspaceViewModel = workspaceViewModel,
            navController = navController,
          )
        }
        androidx.compose.runtime.LaunchedEffect(sessionState.isLoading) {
          if (!sessionState.isLoading) {
            navController.navigate(FAdminRoute.LessonReader("lsn_2"))
          }
        }
      }

      composeRule.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        composeRule.onAllNodesWithTag("lesson_reader_locked_state").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithTag("lesson_reader_locked_state").assertIsDisplayed()
      composeRule.onNodeWithText(EnglishFAdminStrings.readerLockedTitle).assertIsDisplayed()

      runBlocking {
        // Must never record progress or completion for a locked lesson
        assertFalse(learningRepo.recordReadingProgress("lsn_2", 0, "blk_lsn2_1", 0, 1, true))
        assertEquals(
          LessonCompletionOutcome.Blocked(LessonCompletionBlocker.LESSON_LOCKED),
          learningRepo.completeLesson("lsn_2", confirmed = true),
        )
        assertNull(database.learnerProgressDao().getLessonProgressOnce("lsn_2"))
      }
    } finally {
      ShadowLooper.idleMainLooper()
      dsScope.cancel()
    }
  }

  @Test
  fun `13_reopening completed lesson preserves completion status timestamp and 100 percent`() = runTest {
    seedRichCurriculum()
    learningRepo.recordReadingProgress("lsn_1", 13, "blk_14_malformed", 0, 14, reachedEnd = true)
    fakeTimeMillis = 222_000L
    assertTrue(learningRepo.completeLesson("lsn_1", confirmed = true) is LessonCompletionOutcome.Completed)

    // Reopen & scroll back up to block 2
    fakeTimeMillis = 333_000L
    assertTrue(
      learningRepo.recordReadingProgress(
        lessonId = "lsn_1",
        lastReadBlockIndex = 2,
        lastReadContentId = "blk_03_unordered",
        lastScrollOffset = 15,
        totalBlocks = 14,
        reachedEnd = false,
        additionalTimeSpentSeconds = 20L,
      )
    )

    val row = database.learnerProgressDao().getLessonProgressOnce("lsn_1")
    assertEquals(LessonProgressStatus.COMPLETED.storageKey, row?.status)
    assertEquals(100, row?.completionPercent)
    assertEquals(222_000L, row?.completedAt)
    assertTrue(row?.reachedEnd == true)
    assertEquals(2, row?.lastReadBlockIndex)
  }

  @Test
  fun `14_and_15_bookmarks and personal notes add edit delete without modifying curriculum entities`() {
    val originalState = runBlocking {
      seedRichCurriculum()
      val lesson = database.curriculumDao().getLessonByIdOnce("lsn_1")
      val contents = database.curriculumDao().getLessonContentsOnce("lsn_1")

      // Bookmark toggle
      learningRepo.setBookmarked("lsn_1", true)
      assertTrue(database.learnerProgressDao().observeBookmarkForLesson("lsn_1").first() != null)
      learningRepo.setBookmarked("lsn_1", false)
      assertNull(database.learnerProgressDao().observeBookmarkForLesson("lsn_1").first())

      // Re-add bookmark and exercise Personal Notes via LessonReaderScreen UI
      learningRepo.setBookmarked("lsn_1", true)
      lesson to contents
    }
    val workspaceViewModel = LearningWorkspaceViewModel(learningRepo, contentRepo, curriculumRepo)

    composeRule.setContent {
      val readerFlow = remember { workspaceViewModel.observeLessonReader("lsn_1") }
      val state = readerFlow.collectAsStateWithLifecycleForTest()
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = state,
          lastCompletionOutcome = null,
          onClearCompletionOutcome = {},
          onBack = {},
          onNavigateToLesson = {},
          onReturnToChapter = {},
          onReturnToCurriculum = {},
          onRecordReadingProgress = workspaceViewModel::recordReadingProgress,
          onSetExerciseCompleted = workspaceViewModel::setPracticalExerciseCompleted,
          onCompleteLesson = workspaceViewModel::completeLesson,
          onSetBookmarked = workspaceViewModel::setLessonBookmarked,
          onAddNote = workspaceViewModel::addLessonNote,
          onUpdateNote = workspaceViewModel::updateLessonNote,
          onDeleteNote = workspaceViewModel::deleteLessonNote,
        )
      }
    }

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_notes_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_notes_btn").performClick()
    composeRule.onNodeWithTag("lesson_notes_dialog").assertIsDisplayed()

    // Add note
    composeRule.onNodeWithTag("lesson_note_input").performTextInput("Focus on bio line 1 clarity")
    composeRule.onNodeWithTag("lesson_note_submit_btn").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasText("Focus on bio line 1 clarity")).fetchSemanticsNodes().isNotEmpty()
    }
    val insertedNote = runBlocking {
      database.learnerProgressDao().observeNotesForLesson("lsn_1").first().single()
    }

    // Edit note
    composeRule.onNodeWithTag("lesson_note_edit_${insertedNote.noteId}").performClick()
    composeRule.onNodeWithTag("lesson_note_input").performTextClearance()
    composeRule.onNodeWithTag("lesson_note_input").performTextInput("Updated bio takeaway")
    composeRule.onNodeWithTag("lesson_note_submit_btn").performClick()

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasText("Updated bio takeaway")).fetchSemanticsNodes().isNotEmpty()
    }
    runBlocking {
      assertEquals(
        "Updated bio takeaway",
        database.learnerProgressDao().observeNotesForLesson("lsn_1").first().single().noteText,
      )
    }

    // Delete note
    composeRule.onNodeWithTag("lesson_note_delete_${insertedNote.noteId}").performClick()
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasText(EnglishFAdminStrings.readerNotesEmptyBody)).fetchSemanticsNodes().isNotEmpty()
    }
    runBlocking {
      assertTrue(database.learnerProgressDao().observeNotesForLesson("lsn_1").first().isEmpty())
      // Curriculum content remains completely untouched
      assertEquals(originalState.first, database.curriculumDao().getLessonByIdOnce("lsn_1"))
      assertEquals(originalState.second, database.curriculumDao().getLessonContentsOnce("lsn_1"))
    }
  }

  @Test
  fun `16_progress bookmarks and notes persist across recreated database and viewmodel`() = runTest {
    val dbFile = File(tempFolder.newFolder(), "reader_persistence.db")
    val db1 = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.absolutePath)
      .addMigrations(*FAdminDatabase.MIGRATIONS)
      .allowMainThreadQueries()
      .build()

    val repo1 = LearningRepository(db1.curriculumDao(), db1.learnerProgressDao(), clockMillis = { 777_000L }, database = db1)
    seedRichCurriculum(db = db1)
    repo1.recordReadingProgress("lsn_1", 8, "blk_09_example", 120, 14, reachedEnd = false, additionalTimeSpentSeconds = 45L)
    repo1.setBookmarked("lsn_1", true)
    repo1.addLessonNote("lsn_1", "Remember to review profile bio")
    db1.close()

    // Recreate DB and ViewModel from disk
    val db2 = Room.databaseBuilder(context, FAdminDatabase::class.java, dbFile.absolutePath)
      .addMigrations(*FAdminDatabase.MIGRATIONS)
      .allowMainThreadQueries()
      .build()
    try {
      val repo2 = LearningRepository(db2.curriculumDao(), db2.learnerProgressDao(), database = db2)
      val curr2 = OfflineCurriculumRepository(db2.curriculumDao(), db2.learnerProgressDao())
      val pkg2 = ContentPackageRepository(db2.contentManagementDao())
      val vm2 = LearningWorkspaceViewModel(repo2, pkg2, curr2)

      val readerState = vm2.observeLessonReader("lsn_1")
        .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success
      assertEquals(8, readerState.data.lessonNode.progress?.lastReadBlockIndex)
      assertEquals(120, readerState.data.lessonNode.progress?.lastScrollOffset)
      assertTrue(readerState.data.isBookmarked)
      assertEquals(listOf("Remember to review profile bio"), readerState.data.notes.map { it.noteText })
    } finally {
      db2.close()
    }
  }

  @Test
  fun `17_non destructive migration v3 to v4 preserves existing lesson progress and adds reader tables`() = runTest {
    val dbFile = File(tempFolder.newFolder(), "migration_v3_v4.db")
    val callback = object : SupportSQLiteOpenHelper.Callback(3) {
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
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_progress_last_accessed_at ON lesson_progress (last_accessed_at)")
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

        db.execSQL("INSERT INTO content_packages VALUES ('pkg_core', 'core.pkg', 'Core', 'Desc', 1, 1, '1.0', 'h', 1, 1000, 1000)")
        db.execSQL("INSERT INTO courses VALUES ('course_1', 'pkg_core', 'Course', '', 'Sub', '', 'all', 'school', 1, 1)")
        db.execSQL("INSERT INTO course_levels VALUES ('lvl_1', 'course_1', 1, 'Level 1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO modules VALUES ('mod_1', 'lvl_1', 'Mod 1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO chapters VALUES ('ch_1', 'mod_1', 'Ch 1', '', '', '', 1, 1)")
        db.execSQL("INSERT INTO lessons VALUES ('lsn_1', 'ch_1', 'Lesson 1', '', '', '', 8, 'beginner', 1, 1)")
        db.execSQL("INSERT INTO lesson_progress VALUES ('lsn_1', 'completed', 100, 320, 5000, 6000)")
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
      val progress = migratedDb.learnerProgressDao().getLessonProgressOnce("lsn_1")
      assertNotNull(progress)
      assertEquals("completed", progress?.status)
      assertEquals(100, progress?.completionPercent)
      assertEquals(6000L, progress?.completedAt)
      assertEquals(0, progress?.lastReadBlockIndex)
      assertFalse(progress?.reachedEnd == true)

      val repo = LearningRepository(migratedDb.curriculumDao(), migratedDb.learnerProgressDao(), database = migratedDb)
      repo.setBookmarked("lsn_1", true)
      val noteId = repo.addLessonNote("lsn_1", "Migrated note check")
      assertNotNull(noteId)
      assertEquals(1, migratedDb.learnerProgressDao().observeNotesForLesson("lsn_1").first().size)

      SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
        assertEquals(FAdminDatabase.SCHEMA_VERSION, sqlite.version)
      }
    } finally {
      migratedDb.close()
    }
  }

  @Test
  fun `18_inline formatting styles bold italic and preserves snake_case identifiers`() {
    val parsed = parseInlineFormattedText(
      "Use **Bio Links** with _clear proof_ and *native insights* for creator_studio_id or brand_account."
    )
    assertEquals(
      "Use Bio Links with clear proof and native insights for creator_studio_id or brand_account.",
      parsed.text,
    )
    assertTrue(parsed.spanStyles.any { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold })
    assertTrue(parsed.spanStyles.count { it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic } == 2)
  }

  @Test
  fun `19_footer navigation shows locked next hint and navigates between unlocked lessons`() {
    runBlocking {
      seedRichCurriculum()
    }

    var navigatedTarget: String? = null
    composeRule.setContent {
      val readerFlow = remember { curriculumRepo.observeLessonReader("lsn_1") }
      val liveState = readerFlow.collectAsStateWithLifecycleForTest()
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = liveState,
          lastCompletionOutcome = null,
          onClearCompletionOutcome = {},
          onBack = {},
          onNavigateToLesson = { navigatedTarget = it },
          onReturnToChapter = {},
          onReturnToCurriculum = {},
          onRecordReadingProgress = { _, _, _, _, _, _, _ -> },
          onSetExerciseCompleted = { _, _, _ -> },
          onCompleteLesson = { _, _, _ -> },
          onSetBookmarked = { _, _ -> },
          onAddNote = { _, _ -> },
          onUpdateNote = { _, _ -> },
          onDeleteNote = {},
        )
      }
    }

    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodesWithTag("lesson_reader_content_list").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_nav_next_btn"))
    composeRule.onNodeWithTag("lesson_nav_next_btn").performClick()
    composeRule.onNodeWithTag("lesson_next_locked_hint").assertIsDisplayed()
    assertNull(navigatedTarget)

    // Complete lsn_1 -> lsn_2 becomes unlocked and live observer updates next lesson action
    runBlocking {
      learningRepo.recordReadingProgress("lsn_1", 13, "blk_14_malformed", 0, 14, reachedEnd = true)
      assertTrue(learningRepo.completeLesson("lsn_1", confirmed = true) is LessonCompletionOutcome.Completed)
    }
    composeRule.waitUntil(5_000) {
      ShadowLooper.idleMainLooper()
      composeRule.onAllNodes(hasText("100%", substring = true)).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("lesson_reader_content_list")
      .performScrollToNode(hasTestTag("lesson_nav_next_btn"))
    composeRule.onNodeWithTag("lesson_nav_next_btn").performClick()
    assertEquals("lsn_2", navigatedTarget)
  }

  @Test
  fun `20_bookmarks surface in dashboard and learning progress and history localizes in persian`() {
    val (bookmarks, metrics, history) = runBlocking {
      seedRichCurriculum()
      learningRepo.recordReadingProgress("lsn_1", 13, "blk_14_malformed", 0, 14, reachedEnd = true)
      assertTrue(learningRepo.completeLesson("lsn_1", confirmed = true) is LessonCompletionOutcome.Completed)
      learningRepo.setBookmarked("lsn_1", true)

      val bm = learningRepo.observeBookmarkedLessons().first()
      assertEquals(1, bm.size)
      assertEquals("نوشتن بیوگرافی شفاف", bm.first().titleFa)

      val m = learningRepo.observeDashboardMetrics().first()
      assertEquals("سطح ۱: مبانی", m.currentLevelNameFa)
      val h = learningRepo.observeLearningHistory().first()
      Triple(bm, m, h)
    }

    var openedBookmarkId: String? = null
    val activeScreen = mutableIntStateOf(0)
    composeRule.setContent {
      val currentScreen by remember { activeScreen }
      FAdminTheme(language = AppLanguage.PERSIAN) {
        when (currentScreen) {
          0 -> DashboardScreen(
            metrics = metrics,
            recentHistory = history,
            bookmarkedLessons = bookmarks,
            onOpenDailyLearning = {},
            onOpenAssessments = {},
            onOpenHistory = {},
            onOpenReminders = {},
            onOpenContentManagement = {},
            onOpenCourses = {},
            onContinueLesson = {},
            onOpenBookmarkedLesson = { openedBookmarkId = it },
          )
          1 -> LearningProgressScreen(
            metrics = metrics,
            attempts = emptyList(),
            dailyPlansCount = 1,
            bookmarkedLessons = bookmarks,
            onOpenHistory = {},
            onOpenBookmarkedLesson = { openedBookmarkId = it },
          )
          else -> LearningHistoryScreen(history = history, onBack = {})
        }
      }
    }

    composeRule.onNodeWithText("سطح ۱: مبانی").assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_screen")
      .performScrollToNode(hasTestTag("dashboard_bookmark_card_lsn_1"))
    composeRule.onNodeWithTag("dashboard_bookmark_card_lsn_1").assertIsDisplayed().performClick()
    assertEquals("lsn_1", openedBookmarkId)

    activeScreen.intValue = 1
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("learning_progress_screen")
      .performScrollToNode(hasTestTag("progress_bookmark_card_lsn_1"))
    composeRule.onNodeWithTag("progress_bookmark_card_lsn_1").assertIsDisplayed()

    activeScreen.intValue = 2
    composeRule.waitForIdle()
    composeRule.onNodeWithText("نوشتن بیوگرافی شفاف").assertIsDisplayed()
    composeRule.onNode(hasText(PersianFAdminStrings.lessonStatusCompleted, substring = true)).assertIsDisplayed()
  }

  @Test
  fun `21_empty lesson never records reachedEnd and unavailable image renders fallback`() = runTest {
    seedRichCurriculum(includeLesson1Content = false)
    val emptyState = curriculumRepo.observeLessonReader("lsn_1")
      .first { it is CurriculumResourceState.Success } as CurriculumResourceState.Success

    var recordedEndFlags = mutableListOf<Boolean>()
    composeRule.setContent {
      FAdminTheme(language = AppLanguage.ENGLISH) {
        LessonReaderScreen(
          resourceState = emptyState,
          lastCompletionOutcome = null,
          onClearCompletionOutcome = {},
          onBack = {},
          onNavigateToLesson = {},
          onReturnToChapter = {},
          onReturnToCurriculum = {},
          onRecordReadingProgress = { _, _, _, _, _, reachedEnd, _ ->
            recordedEndFlags += reachedEnd
          },
          onSetExerciseCompleted = { _, _, _ -> },
          onCompleteLesson = { _, _, _ -> },
          onSetBookmarked = { _, _ -> },
          onAddNote = { _, _ -> },
          onUpdateNote = { _, _ -> },
          onDeleteNote = {},
        )
      }
    }

    composeRule.waitForIdle()
    assertTrue(recordedEndFlags.none { it })
    assertTrue(
      composeRule.onAllNodes(hasText(EnglishFAdminStrings.readerEndReachedBadge)).fetchSemanticsNodes().isEmpty()
    )

    // Verify unavailable drawable fallback block parsing
    val missingDrawable = LessonContentBlockParser.parseSingleBlock(
      LessonContentEntity(
        contentId = "blk_missing_img",
        lessonId = "lsn_1",
        blockType = "image",
        bodyText = "",
        metadataJson = """{"drawable":"nonexistent_asset_xyz"}""",
      ),
      AppLanguage.ENGLISH,
    )
    assertTrue(missingDrawable is ParsedLessonBlock.LocalImage)
  }
}

@androidx.compose.runtime.Composable
private fun <T> kotlinx.coroutines.flow.Flow<CurriculumResourceState<T>>.collectAsStateWithLifecycleForTest(): CurriculumResourceState<T> {
  val state = collectAsStateWithLifecycle(
    initialValue = CurriculumResourceState.Loading,
  )
  return state.value
}
