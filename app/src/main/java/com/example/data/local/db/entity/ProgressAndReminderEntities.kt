package com.example.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "lesson_progress",
  foreignKeys = [
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["last_accessed_at"]),
  ],
)
data class LessonProgressEntity(
  @PrimaryKey
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "status")
  val status: String = "not_started",
  @ColumnInfo(name = "completion_percent")
  val completionPercent: Int = 0,
  @ColumnInfo(name = "time_spent_seconds")
  val timeSpentSeconds: Long = 0L,
  @ColumnInfo(name = "last_accessed_at")
  val lastAccessedAt: Long = 0L,
  @ColumnInfo(name = "completed_at")
  val completedAt: Long? = null,
  @ColumnInfo(name = "last_read_block_index")
  val lastReadBlockIndex: Int = 0,
  @ColumnInfo(name = "last_read_content_id")
  val lastReadContentId: String? = null,
  @ColumnInfo(name = "last_scroll_offset")
  val lastScrollOffset: Int = 0,
  @ColumnInfo(name = "reached_end")
  val reachedEnd: Boolean = false,
  @ColumnInfo(name = "completed_exercises_json")
  val completedExercisesJson: String = "[]",
)

@Entity(
  tableName = "lesson_bookmarks",
  foreignKeys = [
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class LessonBookmarkEntity(
  @PrimaryKey
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
)

@Entity(
  tableName = "lesson_notes",
  foreignKeys = [
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["lesson_id"]),
    Index(value = ["updated_at"]),
  ],
)
data class LessonNoteEntity(
  @PrimaryKey(autoGenerate = true)
  @ColumnInfo(name = "note_id")
  val noteId: Long = 0L,
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "note_text")
  val noteText: String,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)

@Entity(
  tableName = "chapter_progress",
  foreignKeys = [
    ForeignKey(
      entity = ChapterEntity::class,
      parentColumns = ["chapter_id"],
      childColumns = ["chapter_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class ChapterProgressEntity(
  @PrimaryKey
  @ColumnInfo(name = "chapter_id")
  val chapterId: String,
  @ColumnInfo(name = "completed_lessons")
  val completedLessons: Int = 0,
  @ColumnInfo(name = "total_lessons")
  val totalLessons: Int = 0,
  @ColumnInfo(name = "completion_percent")
  val completionPercent: Int = 0,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long = 0L,
)

@Entity(
  tableName = "module_progress",
  foreignKeys = [
    ForeignKey(
      entity = ModuleEntity::class,
      parentColumns = ["module_id"],
      childColumns = ["module_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class ModuleProgressEntity(
  @PrimaryKey
  @ColumnInfo(name = "module_id")
  val moduleId: String,
  @ColumnInfo(name = "completion_percent")
  val completionPercent: Int = 0,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long = 0L,
)

@Entity(
  tableName = "level_progress",
  foreignKeys = [
    ForeignKey(
      entity = CourseLevelEntity::class,
      parentColumns = ["level_id"],
      childColumns = ["level_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class LevelProgressEntity(
  @PrimaryKey
  @ColumnInfo(name = "level_id")
  val levelId: String,
  @ColumnInfo(name = "is_unlocked")
  val isUnlocked: Boolean = false,
  @ColumnInfo(name = "completion_percent")
  val completionPercent: Int = 0,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long = 0L,
)

@Entity(
  tableName = "daily_learning_plans",
  indices = [
    Index(value = ["date_epoch_day"], unique = true),
  ],
)
data class DailyLearningPlanEntity(
  @PrimaryKey(autoGenerate = true)
  @ColumnInfo(name = "plan_id")
  val planId: Long = 0L,
  @ColumnInfo(name = "date_epoch_day")
  val dateEpochDay: Long,
  @ColumnInfo(name = "target_minutes")
  val targetMinutes: Int,
  @ColumnInfo(name = "completed_minutes")
  val completedMinutes: Int = 0,
  @ColumnInfo(name = "target_lessons")
  val targetLessons: Int = 1,
  @ColumnInfo(name = "completed_lessons")
  val completedLessons: Int = 0,
  @ColumnInfo(name = "streak_days")
  val streakDays: Int = 0,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)

@Entity(tableName = "reminders")
data class ReminderEntity(
  @PrimaryKey(autoGenerate = true)
  @ColumnInfo(name = "reminder_id")
  val reminderId: Long = 0L,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "hour_of_day")
  val hourOfDay: Int,
  @ColumnInfo(name = "minute_of_hour")
  val minuteOfHour: Int,
  @ColumnInfo(name = "days_mask")
  val daysMask: Int = 0b1111111,
  @ColumnInfo(name = "is_enabled")
  val isEnabled: Boolean = true,
  @ColumnInfo(name = "created_at")
  val createdAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)

@Entity(tableName = "local_learner_config")
data class LocalLearnerConfigEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: Int = SINGLE_LEARNER_CONFIG_ID,
  @ColumnInfo(name = "daily_target_minutes")
  val dailyTargetMinutes: Int = 20,
  @ColumnInfo(name = "current_level_id")
  val currentLevelId: String? = null,
  @ColumnInfo(name = "preferred_language")
  val preferredLanguage: String = "en",
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long = 0L,
) {
  companion object {
    const val SINGLE_LEARNER_CONFIG_ID = 1
  }
}
