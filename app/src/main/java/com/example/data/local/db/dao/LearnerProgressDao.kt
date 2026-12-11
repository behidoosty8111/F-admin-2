package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentSessionEntity
import com.example.data.local.db.entity.ChapterProgressEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LessonBookmarkEntity
import com.example.data.local.db.entity.LessonNoteEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.LocalLearnerConfigEntity
import com.example.data.local.db.entity.ModuleProgressEntity
import com.example.data.local.db.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LearnerProgressDao {
  @Query("SELECT * FROM lesson_progress ORDER BY last_accessed_at DESC")
  fun observeLessonProgress(): Flow<List<LessonProgressEntity>>

  @Query("SELECT * FROM lesson_progress WHERE lesson_id = :lessonId LIMIT 1")
  fun observeLessonProgressById(lessonId: String): Flow<LessonProgressEntity?>

  @Query("SELECT * FROM lesson_progress WHERE lesson_id = :lessonId LIMIT 1")
  suspend fun getLessonProgressOnce(lessonId: String): LessonProgressEntity?

  @Query("SELECT * FROM lesson_progress")
  suspend fun getAllLessonProgressOnce(): List<LessonProgressEntity>

  @Query("SELECT * FROM chapter_progress")
  fun observeChapterProgress(): Flow<List<ChapterProgressEntity>>

  @Query("SELECT * FROM module_progress")
  fun observeModuleProgress(): Flow<List<ModuleProgressEntity>>

  @Query("SELECT * FROM level_progress")
  fun observeLevelProgress(): Flow<List<LevelProgressEntity>>

  @Query("SELECT * FROM level_progress WHERE level_id = :levelId LIMIT 1")
  suspend fun getLevelProgressOnce(levelId: String): LevelProgressEntity?

  @Query("SELECT * FROM assessment_attempts ORDER BY completed_at DESC, attempt_id DESC")
  fun observeAssessmentAttempts(): Flow<List<AssessmentAttemptEntity>>

  @Query("SELECT * FROM assessment_attempts WHERE assessment_id = :assessmentId ORDER BY attempt_number DESC, completed_at DESC")
  fun observeAttemptsForAssessment(assessmentId: String): Flow<List<AssessmentAttemptEntity>>

  @Query("SELECT * FROM assessment_attempts WHERE attempt_id = :attemptId LIMIT 1")
  fun observeAttemptById(attemptId: Long): Flow<AssessmentAttemptEntity?>

  @Query("SELECT * FROM assessment_attempts WHERE attempt_id = :attemptId LIMIT 1")
  suspend fun getAttemptByIdOnce(attemptId: Long): AssessmentAttemptEntity?

  @Query("SELECT * FROM assessment_attempts WHERE submission_key = :submissionKey LIMIT 1")
  suspend fun getAttemptBySubmissionKeyOnce(submissionKey: String): AssessmentAttemptEntity?

  @Query("SELECT MAX(attempt_number) FROM assessment_attempts WHERE assessment_id = :assessmentId")
  suspend fun getMaxAttemptNumberOnce(assessmentId: String): Int?

  @Query("SELECT * FROM assessment_sessions")
  fun observeAllActiveAssessmentSessions(): Flow<List<AssessmentSessionEntity>>

  @Query("SELECT * FROM assessment_sessions WHERE assessment_id = :assessmentId LIMIT 1")
  fun observeActiveAssessmentSession(assessmentId: String): Flow<AssessmentSessionEntity?>

  @Query("SELECT * FROM assessment_sessions WHERE assessment_id = :assessmentId LIMIT 1")
  suspend fun getActiveAssessmentSessionOnce(assessmentId: String): AssessmentSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertActiveAssessmentSession(session: AssessmentSessionEntity)

  @Query("DELETE FROM assessment_sessions WHERE assessment_id = :assessmentId")
  suspend fun deleteActiveAssessmentSession(assessmentId: String)

  @Query("SELECT * FROM daily_learning_plans ORDER BY date_epoch_day DESC")
  fun observeDailyPlans(): Flow<List<DailyLearningPlanEntity>>

  @Query("SELECT * FROM daily_learning_plans WHERE date_epoch_day = :epochDay LIMIT 1")
  fun observeDailyPlanForDay(epochDay: Long): Flow<DailyLearningPlanEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDailyPlan(plan: DailyLearningPlanEntity)

  @Query("SELECT * FROM reminders ORDER BY hour_of_day ASC, minute_of_hour ASC, reminder_id ASC")
  fun observeReminders(): Flow<List<ReminderEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReminder(reminder: ReminderEntity): Long

  @Update
  suspend fun updateReminder(reminder: ReminderEntity)

  @Query("UPDATE reminders SET is_enabled = :enabled, updated_at = :updatedAt WHERE reminder_id = :reminderId")
  suspend fun setReminderEnabled(reminderId: Long, enabled: Boolean, updatedAt: Long)

  @Query("DELETE FROM reminders WHERE reminder_id = :reminderId")
  suspend fun deleteReminder(reminderId: Long)

  @Query("SELECT * FROM reminders WHERE reminder_id = :reminderId LIMIT 1")
  suspend fun getReminderById(reminderId: Long): ReminderEntity?

  @Query("SELECT * FROM reminders ORDER BY reminder_id ASC")
  suspend fun getAllRemindersOnce(): List<ReminderEntity>

  @Query("SELECT * FROM daily_learning_plans WHERE date_epoch_day = :epochDay LIMIT 1")
  suspend fun getDailyPlanForDayOnce(epochDay: Long): DailyLearningPlanEntity?

  @Query("SELECT * FROM lesson_progress WHERE status = 'in_progress' ORDER BY last_accessed_at DESC LIMIT 1")
  suspend fun getInProgressLessonOnce(): LessonProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLessonProgress(progress: LessonProgressEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChapterProgress(progress: ChapterProgressEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertModuleProgress(progress: ModuleProgressEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevelProgress(progress: LevelProgressEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAssessmentAttempt(attempt: AssessmentAttemptEntity): Long

  @Query("SELECT * FROM local_learner_config WHERE id = 1 LIMIT 1")
  fun observeLocalLearnerConfig(): Flow<LocalLearnerConfigEntity?>

  @Query("SELECT * FROM local_learner_config WHERE id = 1 LIMIT 1")
  suspend fun getLocalLearnerConfigOnce(): LocalLearnerConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLocalLearnerConfig(config: LocalLearnerConfigEntity)

  // Local-only bookmarks & personal notes
  @Query("SELECT * FROM lesson_bookmarks WHERE lesson_id = :lessonId LIMIT 1")
  fun observeBookmarkForLesson(lessonId: String): Flow<LessonBookmarkEntity?>

  @Query("SELECT * FROM lesson_bookmarks ORDER BY created_at DESC")
  fun observeAllBookmarks(): Flow<List<LessonBookmarkEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBookmark(bookmark: LessonBookmarkEntity)

  @Query("DELETE FROM lesson_bookmarks WHERE lesson_id = :lessonId")
  suspend fun deleteBookmark(lessonId: String)

  @Query("SELECT * FROM assessment_attempts ORDER BY completed_at DESC, attempt_id DESC")
  suspend fun getAllAssessmentAttemptsOnce(): List<AssessmentAttemptEntity>

  @Query("SELECT * FROM assessment_attempts WHERE assessment_id IN (:assessmentIds)")
  suspend fun getAttemptsForAssessmentsOnce(assessmentIds: List<String>): List<AssessmentAttemptEntity>

  @Query("UPDATE assessment_attempts SET question_snapshots_json = :snapshotsJson WHERE attempt_id = :attemptId")
  suspend fun updateAttemptQuestionSnapshot(attemptId: Long, snapshotsJson: String)

  @Query("SELECT * FROM daily_learning_plans ORDER BY date_epoch_day DESC")
  suspend fun getAllDailyPlansOnce(): List<DailyLearningPlanEntity>

  @Query("SELECT * FROM lesson_bookmarks ORDER BY created_at DESC")
  suspend fun getAllBookmarksOnce(): List<LessonBookmarkEntity>

  @Query("SELECT * FROM lesson_notes ORDER BY updated_at DESC, note_id DESC")
  suspend fun getAllLessonNotesOnce(): List<LessonNoteEntity>

  @Query("SELECT * FROM lesson_notes WHERE lesson_id = :lessonId ORDER BY updated_at DESC, note_id DESC")
  fun observeNotesForLesson(lessonId: String): Flow<List<LessonNoteEntity>>

  @Query("SELECT * FROM lesson_notes WHERE note_id = :noteId LIMIT 1")
  suspend fun getNoteByIdOnce(noteId: Long): LessonNoteEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNote(note: LessonNoteEntity): Long

  @Update
  suspend fun updateNote(note: LessonNoteEntity)

  @Query("DELETE FROM lesson_notes WHERE note_id = :noteId")
  suspend fun deleteNote(noteId: Long)
}
