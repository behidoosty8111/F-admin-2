package com.example.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "content_packages",
  indices = [Index(value = ["package_key"], unique = true)],
)
data class ContentPackageEntity(
  @PrimaryKey
  @ColumnInfo(name = "package_id")
  val packageId: String,
  @ColumnInfo(name = "package_key")
  val packageKey: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "description")
  val description: String,
  @ColumnInfo(name = "schema_version")
  val schemaVersion: Int,
  @ColumnInfo(name = "installed_version_code")
  val installedVersionCode: Int,
  @ColumnInfo(name = "installed_version_name")
  val installedVersionName: String,
  @ColumnInfo(name = "checksum_sha256")
  val checksumSha256: String,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
  @ColumnInfo(name = "installed_at")
  val installedAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)

@Entity(
  tableName = "content_versions",
  foreignKeys = [
    ForeignKey(
      entity = ContentPackageEntity::class,
      parentColumns = ["package_id"],
      childColumns = ["package_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["package_id"])],
)
data class ContentVersionEntity(
  @PrimaryKey(autoGenerate = true)
  @ColumnInfo(name = "version_id")
  val versionId: Long = 0L,
  @ColumnInfo(name = "package_id")
  val packageId: String,
  @ColumnInfo(name = "version_code")
  val versionCode: Int,
  @ColumnInfo(name = "version_name")
  val versionName: String,
  @ColumnInfo(name = "schema_version")
  val schemaVersion: Int,
  @ColumnInfo(name = "min_supported_app_version")
  val minSupportedAppVersion: Int,
  @ColumnInfo(name = "changelog")
  val changelog: String = "",
  @ColumnInfo(name = "recorded_at")
  val recordedAt: Long,
)

@Entity(
  tableName = "content_import_history",
  foreignKeys = [
    ForeignKey(
      entity = ContentPackageEntity::class,
      parentColumns = ["package_id"],
      childColumns = ["package_id"],
      onDelete = ForeignKey.SET_NULL,
    )
  ],
  indices = [Index(value = ["package_id"]), Index(value = ["imported_at"])],
)
data class ContentImportHistoryEntity(
  @PrimaryKey(autoGenerate = true)
  @ColumnInfo(name = "import_id")
  val importId: Long = 0L,
  @ColumnInfo(name = "package_id")
  val packageId: String? = null,
  @ColumnInfo(name = "source_file_name")
  val sourceFileName: String,
  @ColumnInfo(name = "source_uri")
  val sourceUri: String = "",
  @ColumnInfo(name = "status")
  val status: String,
  @ColumnInfo(name = "schema_version")
  val schemaVersion: Int? = null,
  @ColumnInfo(name = "package_version_name")
  val packageVersionName: String? = null,
  @ColumnInfo(name = "error_detail")
  val errorDetail: String? = null,
  @ColumnInfo(name = "imported_at")
  val importedAt: Long,
)

@Entity(
  tableName = "courses",
  foreignKeys = [
    ForeignKey(
      entity = ContentPackageEntity::class,
      parentColumns = ["package_id"],
      childColumns = ["package_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["package_id"]), Index(value = ["sort_order"])],
)
data class CourseEntity(
  @PrimaryKey
  @ColumnInfo(name = "course_id")
  val courseId: String,
  @ColumnInfo(name = "package_id")
  val packageId: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "subtitle")
  val subtitle: String = "",
  @ColumnInfo(name = "subtitle_fa")
  val subtitleFa: String = "",
  @ColumnInfo(name = "target_account_types")
  val targetAccountTypes: String = "",
  @ColumnInfo(name = "icon_key")
  val iconKey: String = "school",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "is_published")
  val isPublished: Boolean = true,
)

@Entity(
  tableName = "course_levels",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["course_id"],
      childColumns = ["course_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["course_id"]), Index(value = ["sort_order"])],
)
data class CourseLevelEntity(
  @PrimaryKey
  @ColumnInfo(name = "level_id")
  val levelId: String,
  @ColumnInfo(name = "course_id")
  val courseId: String,
  @ColumnInfo(name = "level_number")
  val levelNumber: Int,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "description")
  val description: String = "",
  @ColumnInfo(name = "description_fa")
  val descriptionFa: String = "",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
)

@Entity(
  tableName = "modules",
  foreignKeys = [
    ForeignKey(
      entity = CourseLevelEntity::class,
      parentColumns = ["level_id"],
      childColumns = ["level_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["level_id"]), Index(value = ["sort_order"])],
)
data class ModuleEntity(
  @PrimaryKey
  @ColumnInfo(name = "module_id")
  val moduleId: String,
  @ColumnInfo(name = "level_id")
  val levelId: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "summary")
  val summary: String = "",
  @ColumnInfo(name = "summary_fa")
  val summaryFa: String = "",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
)

@Entity(
  tableName = "chapters",
  foreignKeys = [
    ForeignKey(
      entity = ModuleEntity::class,
      parentColumns = ["module_id"],
      childColumns = ["module_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["module_id"]), Index(value = ["sort_order"])],
)
data class ChapterEntity(
  @PrimaryKey
  @ColumnInfo(name = "chapter_id")
  val chapterId: String,
  @ColumnInfo(name = "module_id")
  val moduleId: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "summary")
  val summary: String = "",
  @ColumnInfo(name = "summary_fa")
  val summaryFa: String = "",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
)

@Entity(
  tableName = "lessons",
  foreignKeys = [
    ForeignKey(
      entity = ChapterEntity::class,
      parentColumns = ["chapter_id"],
      childColumns = ["chapter_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["chapter_id"]), Index(value = ["sort_order"])],
)
data class LessonEntity(
  @PrimaryKey
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "chapter_id")
  val chapterId: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "summary")
  val summary: String = "",
  @ColumnInfo(name = "summary_fa")
  val summaryFa: String = "",
  @ColumnInfo(name = "estimated_minutes")
  val estimatedMinutes: Int = 10,
  @ColumnInfo(name = "difficulty")
  val difficulty: String = "beginner",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
)

@Entity(
  tableName = "learning_objectives",
  foreignKeys = [
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["lesson_id"]), Index(value = ["sort_order"])],
)
data class LearningObjectiveEntity(
  @PrimaryKey
  @ColumnInfo(name = "objective_id")
  val objectiveId: String,
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "statement")
  val statement: String,
  @ColumnInfo(name = "statement_fa")
  val statementFa: String = "",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
)

@Entity(
  tableName = "lesson_contents",
  foreignKeys = [
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["lesson_id"]), Index(value = ["sort_order"])],
)
data class LessonContentEntity(
  @PrimaryKey
  @ColumnInfo(name = "content_id")
  val contentId: String,
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "block_type")
  val blockType: String,
  @ColumnInfo(name = "body_text")
  val bodyText: String,
  @ColumnInfo(name = "body_text_fa")
  val bodyTextFa: String = "",
  @ColumnInfo(name = "metadata_json")
  val metadataJson: String = "",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
)

@Entity(
  tableName = "practical_exercises",
  foreignKeys = [
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["lesson_id"]), Index(value = ["sort_order"])],
)
data class PracticalExerciseEntity(
  @PrimaryKey
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "lesson_id")
  val lessonId: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "instructions")
  val instructions: String,
  @ColumnInfo(name = "instructions_fa")
  val instructionsFa: String = "",
  @ColumnInfo(name = "checklist_json")
  val checklistJson: String = "",
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
)
