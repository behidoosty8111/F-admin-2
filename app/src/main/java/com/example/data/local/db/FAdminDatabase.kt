package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.db.dao.ContentManagementDao
import com.example.data.local.db.dao.CurriculumDao
import com.example.data.local.db.dao.LearnerProgressDao
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.AssessmentSessionEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ChapterProgressEntity
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonBookmarkEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.LessonNoteEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.ModuleProgressEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.local.db.entity.QuestionEntity
import com.example.data.local.db.entity.ReminderEntity

@Database(
  entities = [
    ContentPackageEntity::class,
    ContentVersionEntity::class,
    ContentRevisionEntity::class,
    ContentImportHistoryEntity::class,
    CourseEntity::class,
    CourseLevelEntity::class,
    ModuleEntity::class,
    ChapterEntity::class,
    LessonEntity::class,
    LearningObjectiveEntity::class,
    LessonContentEntity::class,
    PracticalExerciseEntity::class,
    AssessmentEntity::class,
    QuestionEntity::class,
    AnswerOptionEntity::class,
    AssessmentAttemptEntity::class,
    AssessmentSessionEntity::class,
    LessonProgressEntity::class,
    LessonBookmarkEntity::class,
    LessonNoteEntity::class,
    ChapterProgressEntity::class,
    ModuleProgressEntity::class,
    LevelProgressEntity::class,
    DailyLearningPlanEntity::class,
    ReminderEntity::class,
    LocalLearnerConfigEntity::class,
  ],
  version = FAdminDatabase.SCHEMA_VERSION,
  exportSchema = true,
)
abstract class FAdminDatabase : RoomDatabase() {
  abstract fun curriculumDao(): CurriculumDao
  abstract fun learnerProgressDao(): LearnerProgressDao
  abstract fun contentManagementDao(): ContentManagementDao

  companion object {
    const val DATABASE_NAME = "f_admin_learning.db"
    const val SCHEMA_VERSION = 7

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE course_levels ADD COLUMN description_fa TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE course_levels ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE modules ADD COLUMN summary_fa TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE modules ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE chapters ADD COLUMN summary_fa TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE chapters ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE lessons ADD COLUMN summary TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE lessons ADD COLUMN summary_fa TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE lessons ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_objectives_sort_order ON learning_objectives (sort_order)")
      }
    }

    /**
     * Safe, non-destructive consolidation migration from multi-profile v2 to single-local-learner v3:
     * - Preserves all curriculum packages, courses, levels, modules, chapters, lessons, objectives, and assessments.
     * - Preserves most recently active learner settings (daily_target_minutes, current_level_id, preferred_language)
     *   in [local_learner_config].
     * - Consolidates [user_lesson_progress] into [lesson_progress] conservatively so incomplete or review-required
     *   work and invalid completed records (missing/non-positive completed_at) are NEVER marked completed.
     * - Reconciles chapter, module, and level progress without inflating incomplete summaries to 100%.
     * - Preserves ALL [assessment_attempts] without collapsing identical scores.
     * - Consolidates [daily_learning_plans] by date_epoch_day summing completed study minutes/lessons.
     * - Consolidates [reminders] while deduplicating identical (title, hour, minute, days_mask) schedules.
     * - Drops obsolete multi-user tables and foreign keys cleanly.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // 1. Preserve local learner config from most recently active profile (if any)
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
        db.execSQL(
          """
          INSERT OR IGNORE INTO local_learner_config (
            id,
            daily_target_minutes,
            current_level_id,
            preferred_language,
            updated_at
          )
          SELECT
            1,
            daily_target_minutes,
            current_level_id,
            preferred_language,
            updated_at
          FROM user_profiles
          ORDER BY last_active_at DESC, user_id ASC
          LIMIT 1
          """.trimIndent()
        )

        // 2. Consolidate lesson progress deterministically & conservatively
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
        db.execSQL(
          """
          INSERT INTO lesson_progress (
            lesson_id,
            status,
            completion_percent,
            time_spent_seconds,
            last_accessed_at,
            completed_at
          )
          SELECT
            ulp.lesson_id,
            CASE
              WHEN MAX(CASE WHEN LOWER(TRIM(ulp.status)) = 'review_required' THEN 1 ELSE 0 END) = 1
                THEN 'review_required'
              WHEN MAX(
                CASE
                  WHEN LOWER(TRIM(ulp.status)) = 'in_progress' THEN 1
                  WHEN LOWER(TRIM(ulp.status)) = 'completed'
                    AND (ulp.completed_at IS NULL OR ulp.completed_at <= 0) THEN 1
                  WHEN LOWER(TRIM(ulp.status)) NOT IN ('completed', 'review_required', 'available', 'locked')
                    AND (ulp.completion_percent BETWEEN 1 AND 99 OR ulp.time_spent_seconds > 0) THEN 1
                  ELSE 0
                END
              ) = 1
                THEN 'in_progress'
              WHEN MAX(
                CASE
                  WHEN LOWER(TRIM(ulp.status)) = 'completed'
                    AND ulp.completed_at IS NOT NULL
                    AND ulp.completed_at > 0 THEN 1
                  ELSE 0
                END
              ) = 1
                THEN 'completed'
              WHEN MAX(CASE WHEN LOWER(TRIM(ulp.status)) = 'available' THEN 1 ELSE 0 END) = 1
                THEN 'available'
              WHEN MAX(CASE WHEN LOWER(TRIM(ulp.status)) = 'locked' THEN 1 ELSE 0 END) = 1
                THEN 'locked'
              ELSE 'not_started'
            END AS consolidated_status,
            CASE
              WHEN MAX(CASE WHEN LOWER(TRIM(ulp.status)) = 'review_required' THEN 1 ELSE 0 END) = 1
                OR MAX(
                  CASE
                    WHEN LOWER(TRIM(ulp.status)) = 'in_progress' THEN 1
                    WHEN LOWER(TRIM(ulp.status)) = 'completed'
                      AND (ulp.completed_at IS NULL OR ulp.completed_at <= 0) THEN 1
                    WHEN LOWER(TRIM(ulp.status)) NOT IN ('completed', 'review_required', 'available', 'locked')
                      AND (ulp.completion_percent BETWEEN 1 AND 99 OR ulp.time_spent_seconds > 0) THEN 1
                    ELSE 0
                  END
                ) = 1
                THEN MIN(
                  99,
                  MAX(
                    CASE
                      WHEN LOWER(TRIM(ulp.status)) = 'completed'
                        AND ulp.completed_at IS NOT NULL
                        AND ulp.completed_at > 0 THEN 0
                      ELSE MIN(99, MAX(0, ulp.completion_percent))
                    END
                  )
                )
              WHEN MAX(
                CASE
                  WHEN LOWER(TRIM(ulp.status)) = 'completed'
                    AND ulp.completed_at IS NOT NULL
                    AND ulp.completed_at > 0 THEN 1
                  ELSE 0
                END
              ) = 1
                THEN 100
              ELSE 0
            END AS consolidated_percent,
            SUM(MAX(0, ulp.time_spent_seconds)) AS consolidated_time_spent,
            MAX(ulp.last_accessed_at) AS consolidated_last_accessed,
            CASE
              WHEN MAX(CASE WHEN LOWER(TRIM(ulp.status)) = 'review_required' THEN 1 ELSE 0 END) = 1
                OR MAX(
                  CASE
                    WHEN LOWER(TRIM(ulp.status)) = 'in_progress' THEN 1
                    WHEN LOWER(TRIM(ulp.status)) = 'completed'
                      AND (ulp.completed_at IS NULL OR ulp.completed_at <= 0) THEN 1
                    WHEN LOWER(TRIM(ulp.status)) NOT IN ('completed', 'review_required', 'available', 'locked')
                      AND (ulp.completion_percent BETWEEN 1 AND 99 OR ulp.time_spent_seconds > 0) THEN 1
                    ELSE 0
                  END
                ) = 1
                THEN NULL
              ELSE MAX(
                CASE
                  WHEN LOWER(TRIM(ulp.status)) = 'completed'
                    AND ulp.completed_at IS NOT NULL
                    AND ulp.completed_at > 0 THEN ulp.completed_at
                  ELSE NULL
                END
              )
            END AS consolidated_completed_at
          FROM user_lesson_progress ulp
          WHERE EXISTS (SELECT 1 FROM lessons l WHERE l.lesson_id = ulp.lesson_id)
          GROUP BY ulp.lesson_id
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS user_lesson_progress")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_lesson_progress_last_accessed_at ON lesson_progress (last_accessed_at)")

        // 3. Reconcile chapter progress conservatively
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
          INSERT INTO chapter_progress (
            chapter_id,
            completed_lessons,
            total_lessons,
            completion_percent,
            updated_at
          )
          SELECT
            ucp.chapter_id,
            CASE
              WHEN MIN(ucp.completion_percent) < 100 AND MAX(ucp.completion_percent) = 100
                THEN MIN(ucp.completed_lessons)
              ELSE MAX(ucp.completed_lessons)
            END,
            MAX(ucp.total_lessons),
            CASE
              WHEN MIN(ucp.completion_percent) < 100 AND MAX(ucp.completion_percent) = 100
                THEN MIN(ucp.completion_percent)
              ELSE MAX(ucp.completion_percent)
            END,
            MAX(ucp.updated_at)
          FROM user_chapter_progress ucp
          WHERE EXISTS (SELECT 1 FROM chapters ch WHERE ch.chapter_id = ucp.chapter_id)
          GROUP BY ucp.chapter_id
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS user_chapter_progress")

        // 4. Reconcile module progress conservatively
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
          INSERT INTO module_progress (module_id, completion_percent, updated_at)
          SELECT
            ump.module_id,
            CASE
              WHEN MIN(ump.completion_percent) < 100 AND MAX(ump.completion_percent) = 100
                THEN MIN(ump.completion_percent)
              ELSE MAX(ump.completion_percent)
            END,
            MAX(ump.updated_at)
          FROM user_module_progress ump
          WHERE EXISTS (SELECT 1 FROM modules m WHERE m.module_id = ump.module_id)
          GROUP BY ump.module_id
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS user_module_progress")

        // 5. Reconcile level progress conservatively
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
          INSERT INTO level_progress (level_id, is_unlocked, completion_percent, updated_at)
          SELECT
            ulp.level_id,
            MAX(ulp.is_unlocked),
            CASE
              WHEN MIN(ulp.completion_percent) < 100 AND MAX(ulp.completion_percent) = 100
                THEN MIN(ulp.completion_percent)
              ELSE MAX(ulp.completion_percent)
            END,
            MAX(ulp.updated_at)
          FROM user_level_progress ulp
          WHERE EXISTS (SELECT 1 FROM course_levels cl WHERE cl.level_id = ulp.level_id)
          GROUP BY ulp.level_id
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS user_level_progress")

        // 6. Preserve ALL assessment attempts (including identical scores) without user_id
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS assessment_attempts_v3 (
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
        db.execSQL(
          """
          INSERT INTO assessment_attempts_v3 (
            attempt_id,
            assessment_id,
            score_percent,
            correct_count,
            total_questions,
            passed,
            started_at,
            completed_at
          )
          SELECT
            attempt_id,
            assessment_id,
            score_percent,
            correct_count,
            total_questions,
            passed,
            started_at,
            completed_at
          FROM assessment_attempts
          WHERE EXISTS (SELECT 1 FROM assessments a WHERE a.assessment_id = assessment_attempts.assessment_id)
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS assessment_attempts")
        db.execSQL("ALTER TABLE assessment_attempts_v3 RENAME TO assessment_attempts")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_assessment_id ON assessment_attempts (assessment_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_completed_at ON assessment_attempts (completed_at)")

        // 7. Consolidate daily learning plans per calendar day
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS daily_learning_plans_v3 (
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
        db.execSQL(
          """
          INSERT INTO daily_learning_plans_v3 (
            plan_id,
            date_epoch_day,
            target_minutes,
            completed_minutes,
            target_lessons,
            completed_lessons,
            streak_days,
            updated_at
          )
          SELECT
            MIN(plan_id),
            date_epoch_day,
            MAX(target_minutes),
            SUM(MAX(0, completed_minutes)),
            MAX(target_lessons),
            SUM(MAX(0, completed_lessons)),
            MAX(streak_days),
            MAX(updated_at)
          FROM daily_learning_plans
          GROUP BY date_epoch_day
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS daily_learning_plans")
        db.execSQL("ALTER TABLE daily_learning_plans_v3 RENAME TO daily_learning_plans")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_daily_learning_plans_date_epoch_day ON daily_learning_plans (date_epoch_day)")

        // 8. Consolidate reminders and deduplicate identical schedules
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS reminders_v3 (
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
          INSERT INTO reminders_v3 (
            reminder_id,
            title,
            hour_of_day,
            minute_of_hour,
            days_mask,
            is_enabled,
            created_at,
            updated_at
          )
          SELECT
            MIN(reminder_id),
            TRIM(title),
            hour_of_day,
            minute_of_hour,
            days_mask,
            MAX(is_enabled),
            MIN(created_at),
            MAX(updated_at)
          FROM reminders
          GROUP BY LOWER(TRIM(title)), hour_of_day, minute_of_hour, days_mask
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS reminders")
        db.execSQL("ALTER TABLE reminders_v3 RENAME TO reminders")

        // 9. Remove obsolete user_profiles table
        db.execSQL("DROP TABLE IF EXISTS user_profiles")
      }
    }

    /**
     * Non-destructive v3 -> v4 migration for Phase 02 Prompt 02 Lesson Reader:
     * - Adds reading position & end-reached tracking columns to [lesson_progress].
     * - Creates local-only [lesson_bookmarks] and [lesson_notes] tables linked via lesson_id.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE lesson_progress ADD COLUMN last_read_block_index INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lesson_progress ADD COLUMN last_read_content_id TEXT")
        db.execSQL("ALTER TABLE lesson_progress ADD COLUMN last_scroll_offset INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lesson_progress ADD COLUMN reached_end INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lesson_progress ADD COLUMN completed_exercises_json TEXT NOT NULL DEFAULT '[]'")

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
      }
    }

    /**
     * Non-destructive v4 -> v5 migration for Phase 02 Prompt 03 Assessment & Exam Engine:
     * - Extends [assessments] with lesson association, assessment type, feedback mode,
     *   question randomization config, versioning, and nullable unapproved passing thresholds.
     * - Extends [questions] with difficulty level, optional scenario context, and Persian explanation.
     * - Extends [assessment_attempts] preserving all existing completed attempts while removing
     *   unapproved false pass/fail defaults and adding breakdown/attemptNumber/idempotency metadata.
     * - Adds [assessment_sessions] for resumable active attempts without polluting completed history.
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // 1. Evolve assessments table safely
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS assessments_v5 (
            assessment_id TEXT NOT NULL PRIMARY KEY,
            course_id TEXT,
            level_id TEXT,
            chapter_id TEXT,
            lesson_id TEXT,
            assessment_type TEXT NOT NULL,
            title TEXT NOT NULL,
            title_fa TEXT NOT NULL,
            description TEXT NOT NULL,
            description_fa TEXT NOT NULL,
            feedback_mode TEXT NOT NULL,
            allow_question_randomization INTEGER NOT NULL,
            passing_score_percent INTEGER,
            is_passing_threshold_approved INTEGER NOT NULL,
            assessment_version INTEGER NOT NULL,
            time_limit_minutes INTEGER,
            sort_order INTEGER NOT NULL,
            is_active INTEGER NOT NULL,
            FOREIGN KEY(course_id) REFERENCES courses(course_id) ON DELETE CASCADE,
            FOREIGN KEY(level_id) REFERENCES course_levels(level_id) ON DELETE SET NULL,
            FOREIGN KEY(chapter_id) REFERENCES chapters(chapter_id) ON DELETE SET NULL,
            FOREIGN KEY(lesson_id) REFERENCES lessons(lesson_id) ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          INSERT INTO assessments_v5 (
            assessment_id,
            course_id,
            level_id,
            chapter_id,
            lesson_id,
            assessment_type,
            title,
            title_fa,
            description,
            description_fa,
            feedback_mode,
            allow_question_randomization,
            passing_score_percent,
            is_passing_threshold_approved,
            assessment_version,
            time_limit_minutes,
            sort_order,
            is_active
          )
          SELECT
            assessment_id,
            course_id,
            level_id,
            chapter_id,
            NULL,
            CASE WHEN chapter_id IS NOT NULL THEN 'chapter_exam' ELSE 'lesson_assessment' END,
            title,
            title_fa,
            '',
            '',
            CASE WHEN chapter_id IS NOT NULL THEN 'exam_after_submission' ELSE 'practice_immediate' END,
            0,
            NULL,
            0,
            1,
            time_limit_minutes,
            sort_order,
            1
          FROM assessments
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS assessments")
        db.execSQL("ALTER TABLE assessments_v5 RENAME TO assessments")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_course_id ON assessments (course_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_level_id ON assessments (level_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_chapter_id ON assessments (chapter_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessments_lesson_id ON assessments (lesson_id)")

        // 2. Extend questions table
        db.execSQL("ALTER TABLE questions ADD COLUMN scenario_text TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE questions ADD COLUMN scenario_text_fa TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE questions ADD COLUMN difficulty TEXT NOT NULL DEFAULT 'medium'")
        db.execSQL("ALTER TABLE questions ADD COLUMN explanation_fa TEXT NOT NULL DEFAULT ''")

        // 3. Evolve assessment_attempts preserving all historical rows
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS assessment_attempts_v5 (
            attempt_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            assessment_id TEXT NOT NULL,
            attempt_number INTEGER NOT NULL,
            score_percent INTEGER NOT NULL,
            correct_count INTEGER NOT NULL,
            incorrect_count INTEGER NOT NULL,
            unanswered_count INTEGER NOT NULL,
            total_questions INTEGER NOT NULL,
            passed INTEGER,
            assessment_type TEXT NOT NULL,
            assessment_version INTEGER NOT NULL,
            feedback_mode TEXT NOT NULL,
            difficulty_breakdown_json TEXT NOT NULL,
            selected_answers_json TEXT NOT NULL,
            question_order_json TEXT NOT NULL,
            duration_seconds INTEGER NOT NULL,
            started_at INTEGER NOT NULL,
            completed_at INTEGER NOT NULL,
            submission_key TEXT,
            FOREIGN KEY(assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          INSERT INTO assessment_attempts_v5 (
            attempt_id,
            assessment_id,
            attempt_number,
            score_percent,
            correct_count,
            incorrect_count,
            unanswered_count,
            total_questions,
            passed,
            assessment_type,
            assessment_version,
            feedback_mode,
            difficulty_breakdown_json,
            selected_answers_json,
            question_order_json,
            duration_seconds,
            started_at,
            completed_at,
            submission_key
          )
          SELECT
            aa.attempt_id,
            aa.assessment_id,
            (
              SELECT COUNT(*)
              FROM assessment_attempts prev
              WHERE prev.assessment_id = aa.assessment_id
                AND (prev.completed_at < aa.completed_at OR (prev.completed_at = aa.completed_at AND prev.attempt_id <= aa.attempt_id))
            ),
            aa.score_percent,
            aa.correct_count,
            MAX(0, aa.total_questions - aa.correct_count),
            0,
            aa.total_questions,
            NULL,
            COALESCE((SELECT a.assessment_type FROM assessments a WHERE a.assessment_id = aa.assessment_id), 'lesson_assessment'),
            1,
            COALESCE((SELECT a.feedback_mode FROM assessments a WHERE a.assessment_id = aa.assessment_id), 'practice_immediate'),
            '{}',
            '{}',
            '[]',
            MAX(0, (aa.completed_at - aa.started_at) / 1000),
            aa.started_at,
            aa.completed_at,
            NULL
          FROM assessment_attempts aa
          WHERE EXISTS (SELECT 1 FROM assessments a WHERE a.assessment_id = aa.assessment_id)
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS assessment_attempts")
        db.execSQL("ALTER TABLE assessment_attempts_v5 RENAME TO assessment_attempts")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_assessment_id ON assessment_attempts (assessment_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_attempts_completed_at ON assessment_attempts (completed_at)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_assessment_attempts_submission_key ON assessment_attempts (submission_key)")

        // 4. Add resumable active session table
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS assessment_sessions (
            assessment_id TEXT NOT NULL PRIMARY KEY,
            attempt_number INTEGER NOT NULL,
            assessment_version INTEGER NOT NULL,
            feedback_mode TEXT NOT NULL,
            question_order_json TEXT NOT NULL,
            option_order_map_json TEXT NOT NULL,
            selected_answers_json TEXT NOT NULL,
            revealed_feedback_json TEXT NOT NULL,
            current_question_index INTEGER NOT NULL,
            pending_submission_key TEXT NOT NULL,
            started_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY(assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_assessment_sessions_updated_at ON assessment_sessions (updated_at)")
      }
    }

    /**
     * Non-destructive v5 -> v6 migration for Phase 03 Prompt 01 JSON Content Import:
     * - Adds bilingual package metadata columns [title_fa] and [description_fa] to [content_packages].
     * - Extends [content_import_history] with structured audit metadata (package key/version code,
     *   checksum, imported/skipped/warning counts, and validation summary).
     * - Preserves all installed curriculum and learner records untouched.
     */
    val MIGRATION_5_6 = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE content_packages ADD COLUMN title_fa TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE content_packages ADD COLUMN description_fa TEXT NOT NULL DEFAULT ''")

        db.execSQL("ALTER TABLE content_import_history ADD COLUMN package_key TEXT")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN package_version_code INTEGER")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN checksum_sha256 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN imported_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN skipped_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN warning_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN validation_summary TEXT NOT NULL DEFAULT ''")
      }
    }

    /**
     * Non-destructive v6 -> v7 migration for Phase 03 Prompt 02 Package Update & Versioning Engine:
     * - Extends [content_versions] and [content_import_history] with update diff & operation audit columns.
     * - Creates [content_revisions] to track per-entity additions, updates, deprecations, and conflicts.
     * - Adds non-destructive revision & deprecation columns across curriculum and assessment tables
     *   (never dropping or replacing active rows or learner child records).
     * - Adds [question_snapshots_json] to [assessment_attempts] so completed attempt reviews remain
     *   immutable even when questions/options are revised or deprecated in future package versions.
     */
    val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE content_versions ADD COLUMN checksum_sha256 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE content_versions ADD COLUMN operation_type TEXT NOT NULL DEFAULT 'initial_install'")
        db.execSQL("ALTER TABLE content_versions ADD COLUMN status TEXT NOT NULL DEFAULT 'applied'")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS content_revisions (
            revision_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            package_id TEXT NOT NULL,
            version_code INTEGER NOT NULL,
            previous_version_code INTEGER,
            entity_type TEXT NOT NULL,
            entity_id TEXT NOT NULL,
            change_type TEXT NOT NULL,
            summary TEXT NOT NULL,
            recorded_at INTEGER NOT NULL,
            FOREIGN KEY(package_id) REFERENCES content_packages(package_id) ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_revisions_package_id ON content_revisions (package_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_revisions_version_code ON content_revisions (version_code)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_revisions_entity_type ON content_revisions (entity_type)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_content_revisions_recorded_at ON content_revisions (recorded_at)")

        db.execSQL("ALTER TABLE content_import_history ADD COLUMN operation_type TEXT NOT NULL DEFAULT 'initial_install'")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN previous_version_code INTEGER")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN previous_version_name TEXT")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN updated_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN deprecated_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN unchanged_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE content_import_history ADD COLUMN conflict_count INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE courses ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE courses ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE courses ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE course_levels ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE course_levels ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE course_levels ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE modules ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE modules ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE modules ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE chapters ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE chapters ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chapters ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE lessons ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE lessons ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lessons ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE learning_objectives ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE learning_objectives ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE learning_objectives ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE learning_objectives ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE lesson_contents ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE lesson_contents ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE lesson_contents ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE lesson_contents ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE practical_exercises ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE practical_exercises ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE practical_exercises ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE practical_exercises ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE assessments ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE assessments ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE assessments ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE questions ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE questions ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE questions ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE questions ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE answer_options ADD COLUMN content_revision INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE answer_options ADD COLUMN is_active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE answer_options ADD COLUMN is_deprecated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE answer_options ADD COLUMN deprecated_version_code INTEGER")

        db.execSQL("ALTER TABLE assessment_attempts ADD COLUMN question_snapshots_json TEXT NOT NULL DEFAULT ''")
      }
    }

    /**
     * Explicit, non-destructive migration registry for F ADMIN schema evolutions.
     * Never use fallbackToDestructiveMigration() in production builds.
     */
    val MIGRATIONS: Array<Migration> = arrayOf(
      MIGRATION_1_2,
      MIGRATION_2_3,
      MIGRATION_3_4,
      MIGRATION_4_5,
      MIGRATION_5_6,
      MIGRATION_6_7,
    )

    @Volatile
    private var INSTANCE: FAdminDatabase? = null

    fun getInstance(context: Context): FAdminDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          FAdminDatabase::class.java,
          DATABASE_NAME,
        )
          .addCallback(
            object : Callback() {
              override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("PRAGMA foreign_keys=ON;")
              }
            }
          )
          .addMigrations(*MIGRATIONS)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
