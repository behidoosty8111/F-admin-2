package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonProgressStatus
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminCurriculumEngineTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var database: FAdminDatabase
  private lateinit var learningRepo: LearningRepository
  private lateinit var contentRepo: ContentPackageRepository
  private lateinit var curriculumRepo: OfflineCurriculumRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    learningRepo = LearningRepository(database.curriculumDao(), database.learnerProgressDao())
    contentRepo = ContentPackageRepository(database.contentManagementDao())
    curriculumRepo = OfflineCurriculumRepository(database.curriculumDao(), database.learnerProgressDao())
  }

  @After
  fun tearDown() {
    database.close()
  }

  private suspend fun seedSampleHierarchy() {
    val pkg = ContentPackageEntity(
      packageId = "pkg_core",
      packageKey = "test.instagram.core",
      title = "Core Package",
      description = "Test package",
      schemaVersion = 1,
      installedVersionCode = 1,
      installedVersionName = "1.0.0",
      checksumSha256 = "abc123",
      isActive = true,
      installedAt = 1000L,
      updatedAt = 1000L,
    )
    database.contentManagementDao().upsertContentPackage(pkg)

    database.curriculumDao().upsertCourses(
      listOf(
        CourseEntity(
          courseId = "course_b",
          packageId = "pkg_core",
          title = "Second Course",
          subtitle = "Subtitle B",
          sortOrder = 2,
          isPublished = true,
        ),
        CourseEntity(
          courseId = "course_a",
          packageId = "pkg_core",
          title = "First Course",
          subtitle = "Subtitle A",
          sortOrder = 1,
          isPublished = true,
        ),
        CourseEntity(
          courseId = "course_draft",
          packageId = "pkg_core",
          title = "Draft Course",
          sortOrder = 0,
          isPublished = false,
        ),
      )
    )

    database.curriculumDao().upsertLevels(
      listOf(
        CourseLevelEntity(
          levelId = "lvl_2",
          courseId = "course_a",
          levelNumber = 2,
          title = "Level Two",
          description = "Intermediate",
          sortOrder = 1,
          isActive = true,
        ),
        CourseLevelEntity(
          levelId = "lvl_1",
          courseId = "course_a",
          levelNumber = 1,
          title = "Level One",
          description = "Foundation",
          sortOrder = 2,
          isActive = true,
        ),
        CourseLevelEntity(
          levelId = "lvl_inactive",
          courseId = "course_a",
          levelNumber = 3,
          title = "Inactive Level",
          sortOrder = 3,
          isActive = false,
        ),
      )
    )

    database.curriculumDao().upsertModules(
      listOf(
        ModuleEntity(
          moduleId = "mod_2",
          levelId = "lvl_1",
          title = "Module Two",
          summary = "Second module",
          sortOrder = 2,
        ),
        ModuleEntity(
          moduleId = "mod_1",
          levelId = "lvl_1",
          title = "Module One",
          summary = "First module",
          sortOrder = 1,
        ),
        ModuleEntity(
          moduleId = "mod_lvl2",
          levelId = "lvl_2",
          title = "Level 2 Module",
          sortOrder = 1,
        ),
      )
    )

    database.curriculumDao().upsertChapters(
      listOf(
        ChapterEntity(
          chapterId = "ch_2",
          moduleId = "mod_1",
          title = "Chapter Two",
          sortOrder = 2,
        ),
        ChapterEntity(
          chapterId = "ch_1",
          moduleId = "mod_1",
          title = "Chapter One",
          sortOrder = 1,
        ),
        ChapterEntity(
          chapterId = "ch_lvl2",
          moduleId = "mod_lvl2",
          title = "Level 2 Chapter",
          sortOrder = 1,
        ),
      )
    )

    database.curriculumDao().upsertLessons(
      listOf(
        LessonEntity(
          lessonId = "lsn_3",
          chapterId = "ch_2",
          title = "Lesson Three",
          summary = "Third lesson",
          estimatedMinutes = 15,
          difficulty = "intermediate",
          sortOrder = 1,
        ),
        LessonEntity(
          lessonId = "lsn_2",
          chapterId = "ch_1",
          title = "Lesson Two",
          summary = "Second lesson",
          estimatedMinutes = 12,
          difficulty = "beginner",
          sortOrder = 2,
        ),
        LessonEntity(
          lessonId = "lsn_1",
          chapterId = "ch_1",
          title = "Lesson One",
          summary = "First lesson",
          estimatedMinutes = 8,
          difficulty = "beginner",
          sortOrder = 1,
        ),
        LessonEntity(
          lessonId = "lsn_lvl2",
          chapterId = "ch_lvl2",
          title = "Level Two Lesson",
          estimatedMinutes = 20,
          difficulty = "advanced",
          sortOrder = 1,
        ),
        LessonEntity(
          lessonId = "lsn_inactive",
          chapterId = "ch_1",
          title = "Inactive Lesson",
          sortOrder = 0,
          isActive = false,
        ),
      )
    )

    database.curriculumDao().upsertLearningObjectives(
      listOf(
        LearningObjectiveEntity(
          objectiveId = "obj_2",
          lessonId = "lsn_1",
          statement = "Second objective",
          sortOrder = 2,
        ),
        LearningObjectiveEntity(
          objectiveId = "obj_1",
          lessonId = "lsn_1",
          statement = "First objective",
          sortOrder = 1,
        ),
      )
    )
  }

  @Test
  fun `retrieves complete hierarchy with deterministic ordering and parent-child filtering`() =
    runTest {
      seedSampleHierarchy()

      val hierarchy = curriculumRepo.observeCurriculumHierarchy().first()

      assertEquals(listOf("course_a", "course_b"), hierarchy.map { it.course.courseId })

      val courseA = hierarchy.first()
      assertEquals(2, courseA.totalLevels)
      assertEquals(3, courseA.totalModules)
      assertEquals(3, courseA.totalChapters)
      assertEquals(4, courseA.summary.totalLessons)

      assertEquals(listOf("lvl_1", "lvl_2"), courseA.levels.map { it.level.levelId })

      val lvl1 = courseA.levels.first()
      assertEquals(listOf("mod_1", "mod_2"), lvl1.modules.map { it.module.moduleId })

      val mod1 = lvl1.modules.first()
      assertEquals(listOf("ch_1", "ch_2"), mod1.chapters.map { it.chapter.chapterId })

      val ch1 = mod1.chapters.first()
      assertEquals(listOf("lsn_1", "lsn_2"), ch1.lessons.map { it.lesson.lessonId })
      assertEquals(listOf("obj_1", "obj_2"), ch1.lessons.first().objectives.map { it.objectiveId })

      val courseB = hierarchy[1]
      assertEquals(0, courseB.totalLevels)
      assertEquals(0, courseB.summary.totalLessons)
      assertEquals(0, courseB.summary.progressPercent)
    }

  @Test
  fun `handles empty curriculum and missing parent or child identifiers safely`() = runTest {
    val emptyHierarchy = curriculumRepo.observeCurriculumHierarchy().first()
    assertTrue(emptyHierarchy.isEmpty())

    val missingCourseState = curriculumRepo.observeCourseDetail("non_existent")
      .first { it !is CurriculumResourceState.Loading }
    assertTrue(missingCourseState is CurriculumResourceState.Missing)

    val missingLevelState = curriculumRepo.observeLevelDetail("non_existent")
      .first { it !is CurriculumResourceState.Loading }
    assertTrue(missingLevelState is CurriculumResourceState.Missing)

    val missingModuleState = curriculumRepo.observeModuleDetail("non_existent")
      .first { it !is CurriculumResourceState.Loading }
    assertTrue(missingModuleState is CurriculumResourceState.Missing)

    val missingChapterState = curriculumRepo.observeChapterDetail("non_existent")
      .first { it !is CurriculumResourceState.Loading }
    assertTrue(missingChapterState is CurriculumResourceState.Missing)

    val missingLessonState = curriculumRepo.observeLessonOverview("non_existent")
      .first { it !is CurriculumResourceState.Loading }
    assertTrue(missingLessonState is CurriculumResourceState.Missing)
  }

  @Test
  fun `evaluates all 5 lesson statuses and rejects invalid completions without timestamp`() =
    runTest {
      seedSampleHierarchy()

      val baselineCourse = curriculumRepo.observeCurriculumHierarchy().first().first()
      val baselineStatuses = baselineCourse.levels
        .flatMap { it.modules }
        .flatMap { it.chapters }
        .flatMap { it.lessons }
        .associate { it.lesson.lessonId to it.status }

      assertEquals(LessonProgressStatus.AVAILABLE, baselineStatuses["lsn_1"])
      assertEquals(LessonProgressStatus.LOCKED, baselineStatuses["lsn_2"])
      assertEquals(LessonProgressStatus.LOCKED, baselineStatuses["lsn_3"])
      assertEquals(LessonProgressStatus.LOCKED, baselineStatuses["lsn_lvl2"])

      database.learnerProgressDao().upsertLessonProgress(
        LessonProgressEntity(
          lessonId = "lsn_1",
          status = "completed",
          completionPercent = 100,
          timeSpentSeconds = 480,
          lastAccessedAt = 2000L,
          completedAt = 2500L,
        )
      )
      database.learnerProgressDao().upsertLessonProgress(
        LessonProgressEntity(
          lessonId = "lsn_2",
          status = "review_required",
          completionPercent = 60,
          timeSpentSeconds = 300,
          lastAccessedAt = 2600L,
          completedAt = null,
        )
      )
      database.learnerProgressDao().upsertLessonProgress(
        LessonProgressEntity(
          lessonId = "lsn_3",
          status = "completed",
          completionPercent = 100,
          lastAccessedAt = 2700L,
          completedAt = null,
        )
      )

      val updatedCourse = curriculumRepo.observeCurriculumHierarchy().first().first()
      val updatedStatuses = updatedCourse.levels
        .flatMap { it.modules }
        .flatMap { it.chapters }
        .flatMap { it.lessons }
        .associate { it.lesson.lessonId to it.status }

      assertEquals(LessonProgressStatus.COMPLETED, updatedStatuses["lsn_1"])
      assertEquals(LessonProgressStatus.REVIEW_REQUIRED, updatedStatuses["lsn_2"])
      assertEquals(LessonProgressStatus.IN_PROGRESS, updatedStatuses["lsn_3"])
      assertEquals(LessonProgressStatus.LOCKED, updatedStatuses["lsn_lvl2"])
      assertEquals(1, updatedCourse.summary.completedLessons)
      assertEquals(25, updatedCourse.summary.progressPercent)

      database.learnerProgressDao().upsertLessonProgress(
        LessonProgressEntity(
          lessonId = "lsn_2",
          status = "completed",
          completionPercent = 100,
          lastAccessedAt = 2800L,
          completedAt = 2900L,
        )
      )
      database.learnerProgressDao().upsertLevelProgress(
        LevelProgressEntity(
          levelId = "lvl_2",
          isUnlocked = true,
          completionPercent = 0,
          updatedAt = 2900L,
        )
      )

      val unlockedCourse = curriculumRepo.observeCurriculumHierarchy().first().first()
      val unlockedStatuses = unlockedCourse.levels
        .flatMap { it.modules }
        .flatMap { it.chapters }
        .flatMap { it.lessons }
        .associate { it.lesson.lessonId to it.status }

      assertEquals(LessonProgressStatus.COMPLETED, unlockedStatuses["lsn_2"])
      assertEquals(LessonProgressStatus.AVAILABLE, unlockedStatuses["lsn_lvl2"])
      assertEquals(LessonProgressStatus.IN_PROGRESS, unlockedStatuses["lsn_3"])
    }

  @Test
  fun `workspace viewmodel aggregates single-learner progress reactively across curriculum hierarchy`() =
    runBlocking {
      seedSampleHierarchy()

      val store = ViewModelStore()
      val viewModel = ViewModelProvider(
        store,
        LearningWorkspaceViewModel.Factory(
          learningRepository = learningRepo,
          contentPackageRepository = contentRepo,
          curriculumRepository = curriculumRepo,
        ),
      )[LearningWorkspaceViewModel::class.java]

      val collectorJob = launch { viewModel.uiState.collect() }
      try {
        suspend fun awaitProgress(expectedPercent: Int) = withTimeout(5_000) {
          while (true) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val state = viewModel.uiState.value
            val course = state.curriculumCourses.firstOrNull()
            if (!state.isCurriculumLoading &&
              course != null &&
              course.summary.progressPercent == expectedPercent
            ) {
              return@withTimeout state
            }
            delay(20)
          }
          @Suppress("UNREACHABLE_CODE")
          error("Unreachable")
        }

        val initialState = awaitProgress(0)
        val initialLessons = initialState.curriculumCourses.first()
          .levels.flatMap { it.modules }.flatMap { it.chapters }.flatMap { it.lessons }
          .associate { it.lesson.lessonId to it.status }
        assertEquals(LessonProgressStatus.AVAILABLE, initialLessons["lsn_1"])
        assertEquals(LessonProgressStatus.LOCKED, initialLessons["lsn_2"])

        database.learnerProgressDao().upsertLessonProgress(
          LessonProgressEntity(
            lessonId = "lsn_1",
            status = "completed",
            completionPercent = 100,
            lastAccessedAt = 3000L,
            completedAt = 3100L,
          )
        )

        val updatedState = awaitProgress(25)
        val updatedLessons = updatedState.curriculumCourses.first()
          .levels.flatMap { it.modules }.flatMap { it.chapters }.flatMap { it.lessons }
          .associate { it.lesson.lessonId to it.status }
        assertEquals(LessonProgressStatus.COMPLETED, updatedLessons["lsn_1"])
        assertEquals(LessonProgressStatus.AVAILABLE, updatedLessons["lsn_2"])
        assertEquals(25, updatedState.dashboardMetrics.overallProgressPercent)
      } finally {
        collectorJob.cancel()
        store.clear()
      }
    }

  @Test
  fun `non-destructive migration v1 to v3 preserves reminders and consolidates user config`() =
    runTest {
      val dbFile = File(tempFolder.newFolder(), "migration_v1_v3.db")
      val callback = object : SupportSQLiteOpenHelper.Callback(1) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          createV1CoreSchema(db)
          db.execSQL(
            "INSERT INTO user_profiles (user_id, display_name, role_subtitle, focus_track, avatar_token, preferred_language, daily_target_minutes, current_level_id, created_at, updated_at, last_active_at) " +
              "VALUES (7, 'Kiana', 'Admin', 'business', 'sapphire', 'fa', 25, NULL, 1000, 1000, 1000)"
          )
          db.execSQL(
            "INSERT INTO reminders (reminder_id, user_id, title, hour_of_day, minute_of_hour, days_mask, is_enabled, created_at, updated_at) " +
              "VALUES (12, 7, 'Morning Study', 8, 30, 127, 1, 1000, 1000)"
          )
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
        val localConfig = migratedDb.learnerProgressDao().getLocalLearnerConfigOnce()
        assertNotNull(localConfig)
        assertEquals(25, localConfig?.dailyTargetMinutes)
        assertEquals("fa", localConfig?.preferredLanguage)

        val preservedReminders = migratedDb.learnerProgressDao().getAllRemindersOnce()
        assertEquals(1, preservedReminders.size)
        assertEquals("Morning Study", preservedReminders.first().title)

        assertEquals(
          FAdminDatabase.SCHEMA_VERSION,
          SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { it.version },
        )
      } finally {
        migratedDb.close()
      }
    }

  @Test
  fun `non-destructive migration v2 to v3 consolidates multi-profile records safely without false completion`() =
    runTest {
      val dbFile = File(tempFolder.newFolder(), "migration_v2_v3.db")
      val callback = object : SupportSQLiteOpenHelper.Callback(2) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          createV2FullSchema(db)

          // Seed curriculum
          db.execSQL(
            "INSERT INTO content_packages (package_id, package_key, title, description, schema_version, installed_version_code, installed_version_name, checksum_sha256, is_active, installed_at, updated_at) " +
              "VALUES ('pkg_core', 'core.pkg', 'Core Package', 'Curriculum', 1, 1, '1.0', 'hash', 1, 1000, 1000)"
          )
          db.execSQL(
            "INSERT INTO courses (course_id, package_id, title, title_fa, subtitle, subtitle_fa, target_account_types, icon_key, sort_order, is_published) " +
              "VALUES ('course_a', 'pkg_core', 'Instagram Mastery', '', 'Core track', '', 'all', 'school', 1, 1)"
          )
          db.execSQL(
            "INSERT INTO course_levels (level_id, course_id, level_number, title, title_fa, description, description_fa, sort_order, is_active) " +
              "VALUES ('lvl_1', 'course_a', 1, 'Foundation', '', 'Level 1', '', 1, 1)"
          )
          db.execSQL(
            "INSERT INTO modules (module_id, level_id, title, title_fa, summary, summary_fa, sort_order, is_active) " +
              "VALUES ('mod_1', 'lvl_1', 'Module 1', '', 'Summary', '', 1, 1)"
          )
          db.execSQL(
            "INSERT INTO chapters (chapter_id, module_id, title, title_fa, summary, summary_fa, sort_order, is_active) " +
              "VALUES ('ch_1', 'mod_1', 'Chapter 1', '', 'Summary', '', 1, 1)"
          )
          db.execSQL(
            "INSERT INTO lessons (lesson_id, chapter_id, title, title_fa, summary, summary_fa, estimated_minutes, difficulty, sort_order, is_active) " +
              "VALUES ('lsn_1', 'ch_1', 'Lesson 1', '', '', '', 10, 'beginner', 1, 1)," +
              "('lsn_2', 'ch_1', 'Lesson 2', '', '', '', 12, 'beginner', 2, 1)," +
              "('lsn_3', 'ch_1', 'Lesson 3', '', '', '', 15, 'intermediate', 3, 1)"
          )
          db.execSQL(
            "INSERT INTO assessments (assessment_id, course_id, level_id, chapter_id, title, title_fa, passing_score_percent, time_limit_minutes, sort_order) " +
              "VALUES ('assess_1', 'course_a', 'lvl_1', 'ch_1', 'Checkpoint 1', '', 70, 10, 1)"
          )

          // Seed 2 legacy learner profiles (User 2 was active more recently)
          db.execSQL(
            "INSERT INTO user_profiles (user_id, display_name, role_subtitle, focus_track, avatar_token, preferred_language, daily_target_minutes, current_level_id, created_at, updated_at, last_active_at) " +
              "VALUES (1, 'Earlier User', '', 'personal', 'sapphire', 'en', 20, NULL, 1000, 1000, 1000)," +
              "(2, 'Latest User', 'Shop', 'online_shop', 'emerald', 'fa', 35, 'lvl_1', 2000, 5000, 5000)"
          )

          // lsn_1: both validly completed -> must remain completed with summed timeSpent and max completedAt
          // lsn_2: user 1 invalid completed (completed_at=NULL), user 2 available -> must become in_progress with NULL completed_at
          // lsn_3: user 1 validly completed, user 2 review_required -> conservative merge keeps review_required with NULL completed_at
          db.execSQL(
            "INSERT INTO user_lesson_progress (user_id, lesson_id, status, completion_percent, time_spent_seconds, last_accessed_at, completed_at) VALUES " +
              "(1, 'lsn_1', 'completed', 100, 300, 2000, 2000)," +
              "(2, 'lsn_1', 'completed', 100, 150, 4000, 4000)," +
              "(1, 'lsn_2', 'completed', 100, 90, 2100, NULL)," +
              "(2, 'lsn_2', 'available', 20, 40, 2500, NULL)," +
              "(1, 'lsn_3', 'completed', 100, 400, 3000, 3000)," +
              "(2, 'lsn_3', 'review_required', 60, 120, 4500, NULL)"
          )

          db.execSQL(
            "INSERT INTO user_chapter_progress (user_id, chapter_id, completed_lessons, total_lessons, completion_percent, updated_at) VALUES " +
              "(1, 'ch_1', 3, 3, 100, 3000)," +
              "(2, 'ch_1', 1, 3, 33, 4500)"
          )
          db.execSQL(
            "INSERT INTO user_module_progress (user_id, module_id, completion_percent, updated_at) VALUES " +
              "(1, 'mod_1', 100, 3000)," +
              "(2, 'mod_1', 33, 4500)"
          )
          db.execSQL(
            "INSERT INTO user_level_progress (user_id, level_id, is_unlocked, completion_percent, updated_at) VALUES " +
              "(1, 'lvl_1', 1, 100, 3000)," +
              "(2, 'lvl_1', 1, 33, 4500)"
          )

          // Two assessment attempts with identical scores/timestamps must BOTH survive
          db.execSQL(
            "INSERT INTO assessment_attempts (attempt_id, user_id, assessment_id, score_percent, correct_count, total_questions, passed, started_at, completed_at) VALUES " +
              "(10, 1, 'assess_1', 80, 4, 5, 1, 4900, 5000)," +
              "(11, 2, 'assess_1', 80, 4, 5, 1, 4900, 5000)"
          )

          // Daily plans colliding on date_epoch_day = 20500
          db.execSQL(
            "INSERT INTO daily_learning_plans (plan_id, user_id, date_epoch_day, target_minutes, completed_minutes, target_lessons, completed_lessons, streak_days, updated_at) VALUES " +
              "(1, 1, 20500, 20, 15, 1, 1, 2, 2000)," +
              "(2, 2, 20500, 35, 25, 2, 1, 5, 5000)"
          )

          // Duplicate reminder across profiles + distinct reminder
          db.execSQL(
            "INSERT INTO reminders (reminder_id, user_id, title, hour_of_day, minute_of_hour, days_mask, is_enabled, created_at, updated_at) VALUES " +
              "(3, 1, 'Morning Study', 8, 30, 127, 0, 1000, 1000)," +
              "(9, 2, '  morning study ', 8, 30, 127, 1, 2000, 3000)," +
              "(12, 2, 'Night Review', 21, 0, 127, 1, 2500, 2500)"
          )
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
        val dao = migratedDb.learnerProgressDao()

        // 1. Local learner config uses most recently active profile (User 2)
        val config = dao.getLocalLearnerConfigOnce()
        assertNotNull(config)
        assertEquals(35, config?.dailyTargetMinutes)
        assertEquals("fa", config?.preferredLanguage)
        assertEquals("lvl_1", config?.currentLevelId)

        // 2. Lesson progress reconciliation
        val lessonProgress = dao.observeLessonProgress().first().associateBy { it.lessonId }
        assertEquals(3, lessonProgress.size)

        val lsn1 = lessonProgress.getValue("lsn_1")
        assertEquals("completed", lsn1.status)
        assertEquals(100, lsn1.completionPercent)
        assertEquals(450, lsn1.timeSpentSeconds)
        assertEquals(4000L, lsn1.completedAt)

        val lsn2 = lessonProgress.getValue("lsn_2")
        assertEquals("in_progress", lsn2.status)
        assertTrue(lsn2.completionPercent <= 99)
        assertNull(lsn2.completedAt)

        val lsn3 = lessonProgress.getValue("lsn_3")
        assertEquals("review_required", lsn3.status)
        assertTrue(lsn3.completionPercent <= 99)
        assertNull(lsn3.completedAt)

        // 3. Chapter / Module / Level progress do not falsely show 100%
        val lvlProgress = dao.observeLevelProgress().first()
        assertEquals(1, lvlProgress.size)
        assertTrue(lvlProgress.first().isUnlocked)
        assertEquals(33, lvlProgress.first().completionPercent)

        // 4. Both assessment attempts preserved
        val attempts = dao.observeAssessmentAttempts().first()
        assertEquals(2, attempts.size)
        assertEquals(setOf(10L, 11L), attempts.map { it.attemptId }.toSet())

        // 5. Colliding daily plans consolidated cleanly
        val plans = dao.observeDailyPlans().first()
        assertEquals(1, plans.size)
        assertEquals(35, plans.first().targetMinutes)
        assertEquals(40, plans.first().completedMinutes)
        assertEquals(5, plans.first().streakDays)

        // 6. Reminders deduplicated cleanly
        val reminders = dao.getAllRemindersOnce().sortedBy { it.reminderId }
        assertEquals(2, reminders.size)
        assertEquals(3L, reminders[0].reminderId)
        assertTrue(reminders[0].isEnabled)
        assertEquals("Night Review", reminders[1].title)

        // 7. Curriculum intact & obsolete profile tables dropped
        val courses = migratedDb.curriculumDao().observePublishedCourses().first()
        assertEquals(1, courses.size)
        assertEquals("course_a", courses.first().courseId)

        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
          assertEquals(FAdminDatabase.SCHEMA_VERSION, sqlite.version)
          val tableNames = mutableSetOf<String>()
          sqlite.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
            while (cursor.moveToNext()) {
              tableNames += cursor.getString(0)
            }
          }
          assertFalse(tableNames.contains("user_profiles"))
          assertFalse(tableNames.contains("user_lesson_progress"))
          assertFalse(tableNames.contains("user_chapter_progress"))
          assertFalse(tableNames.contains("user_module_progress"))
          assertFalse(tableNames.contains("user_level_progress"))
          assertTrue(tableNames.contains("lesson_progress"))
          assertTrue(tableNames.contains("local_learner_config"))
          assertTrue(tableNames.contains("lesson_bookmarks"))
          assertTrue(tableNames.contains("lesson_notes"))
          assertTrue(tableNames.contains("assessment_sessions"))
        }
      } finally {
        migratedDb.close()
      }
    }

  private fun createV1CoreSchema(db: SupportSQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_profiles (
        user_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        display_name TEXT NOT NULL,
        role_subtitle TEXT NOT NULL,
        focus_track TEXT NOT NULL,
        avatar_token TEXT NOT NULL,
        preferred_language TEXT NOT NULL,
        daily_target_minutes INTEGER NOT NULL,
        current_level_id TEXT,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        last_active_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_profiles_display_name ON user_profiles (display_name)")
    createSharedContentTables(db, includeIsActive = false)
    createV1V2UserProgressTables(db)
  }

  private fun createV2FullSchema(db: SupportSQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_profiles (
        user_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        display_name TEXT NOT NULL,
        role_subtitle TEXT NOT NULL,
        focus_track TEXT NOT NULL,
        avatar_token TEXT NOT NULL,
        preferred_language TEXT NOT NULL,
        daily_target_minutes INTEGER NOT NULL,
        current_level_id TEXT,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        last_active_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_profiles_display_name ON user_profiles (display_name)")
    createSharedContentTables(db, includeIsActive = true)
    createV1V2UserProgressTables(db)
  }

  private fun createSharedContentTables(db: SupportSQLiteDatabase, includeIsActive: Boolean) {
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

    val activeCol = if (includeIsActive) ", is_active INTEGER NOT NULL DEFAULT 1" else ""
    val descFaCol = if (includeIsActive) ", description_fa TEXT NOT NULL DEFAULT ''" else ""
    val summaryFaCol = if (includeIsActive) ", summary_fa TEXT NOT NULL DEFAULT ''" else ""
    val lessonSummaryCols = if (includeIsActive) {
      ", summary TEXT NOT NULL DEFAULT '', summary_fa TEXT NOT NULL DEFAULT ''"
    } else {
      ""
    }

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
        description TEXT NOT NULL
        $descFaCol,
        sort_order INTEGER NOT NULL
        $activeCol,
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
        summary TEXT NOT NULL
        $summaryFaCol,
        sort_order INTEGER NOT NULL
        $activeCol,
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
        summary TEXT NOT NULL
        $summaryFaCol,
        sort_order INTEGER NOT NULL
        $activeCol,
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
        title_fa TEXT NOT NULL
        $lessonSummaryCols,
        estimated_minutes INTEGER NOT NULL,
        difficulty TEXT NOT NULL,
        sort_order INTEGER NOT NULL
        $activeCol,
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
    if (includeIsActive) {
      db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_objectives_sort_order ON learning_objectives (sort_order)")
    }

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
  }

  private fun createV1V2UserProgressTables(db: SupportSQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS assessment_attempts (
        attempt_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        user_id INTEGER NOT NULL,
        assessment_id TEXT NOT NULL,
        score_percent INTEGER NOT NULL,
        correct_count INTEGER NOT NULL,
        total_questions INTEGER NOT NULL,
        passed INTEGER NOT NULL,
        started_at INTEGER NOT NULL,
        completed_at INTEGER NOT NULL,
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
        FOREIGN KEY(assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_user_id ON assessment_attempts (user_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_assessment_id ON assessment_attempts (assessment_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_completed_at ON assessment_attempts (completed_at)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_lesson_progress (
        user_id INTEGER NOT NULL,
        lesson_id TEXT NOT NULL,
        status TEXT NOT NULL,
        completion_percent INTEGER NOT NULL,
        time_spent_seconds INTEGER NOT NULL,
        last_accessed_at INTEGER NOT NULL,
        completed_at INTEGER,
        PRIMARY KEY(user_id, lesson_id),
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
        FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_lesson_progress_user_id ON user_lesson_progress (user_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_lesson_progress_lesson_id ON user_lesson_progress (lesson_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_lesson_progress_last_accessed_at ON user_lesson_progress (last_accessed_at)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_chapter_progress (
        user_id INTEGER NOT NULL,
        chapter_id TEXT NOT NULL,
        completed_lessons INTEGER NOT NULL,
        total_lessons INTEGER NOT NULL,
        completion_percent INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        PRIMARY KEY(user_id, chapter_id),
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
        FOREIGN KEY(chapter_id) REFERENCES chapters(chapter_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_chapter_progress_user_id ON user_chapter_progress (user_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_chapter_progress_chapter_id ON user_chapter_progress (chapter_id)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_module_progress (
        user_id INTEGER NOT NULL,
        module_id TEXT NOT NULL,
        completion_percent INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        PRIMARY KEY(user_id, module_id),
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
        FOREIGN KEY(module_id) REFERENCES modules(module_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_module_progress_user_id ON user_module_progress (user_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_module_progress_module_id ON user_module_progress (module_id)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_level_progress (
        user_id INTEGER NOT NULL,
        level_id TEXT NOT NULL,
        is_unlocked INTEGER NOT NULL,
        completion_percent INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        PRIMARY KEY(user_id, level_id),
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
        FOREIGN KEY(level_id) REFERENCES course_levels(level_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_level_progress_user_id ON user_level_progress (user_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_user_level_progress_level_id ON user_level_progress (level_id)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS daily_learning_plans (
        plan_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        user_id INTEGER NOT NULL,
        date_epoch_day INTEGER NOT NULL,
        target_minutes INTEGER NOT NULL,
        completed_minutes INTEGER NOT NULL,
        target_lessons INTEGER NOT NULL,
        completed_lessons INTEGER NOT NULL,
        streak_days INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_daily_learning_plans_user_id_date_epoch_day ON daily_learning_plans (user_id, date_epoch_day)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_daily_learning_plans_user_id ON daily_learning_plans (user_id)")

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS reminders (
        reminder_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        user_id INTEGER NOT NULL,
        title TEXT NOT NULL,
        hour_of_day INTEGER NOT NULL,
        minute_of_hour INTEGER NOT NULL,
        days_mask INTEGER NOT NULL,
        is_enabled INTEGER NOT NULL,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        FOREIGN KEY(user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS index_reminders_user_id ON reminders (user_id)")
  }
}
