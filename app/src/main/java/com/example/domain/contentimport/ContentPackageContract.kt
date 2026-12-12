package com.example.domain.contentimport

import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.local.db.entity.QuestionEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

object ContentPackageContract {
  const val SUPPORTED_SCHEMA_VERSION = 2
  val SUPPORTED_SCHEMA_VERSIONS: Set<Int> = setOf(1, 2)
  const val SUPPORTED_APP_VERSION_CODE = 1
  const val SUPPORTED_APP_VERSION_NAME = "1.0.0"
  const val MAX_PACKAGE_BYTES: Long = 20L * 1024L * 1024L // 20 MiB

  const val FORMAT_SINGLE_JSON = "json"
  const val FORMAT_MODULAR_ZIP = "zip"

  const val OPERATION_INITIAL_INSTALL = "initial_install"
  const val OPERATION_PACKAGE_UPDATE = "package_update"

  const val STATUS_SUCCEEDED = "succeeded"
  const val STATUS_FAILED = "failed"
  const val STATUS_SKIPPED_DUPLICATE = "skipped_duplicate"
  const val STATUS_REJECTED_INVALID = "rejected_invalid"

  const val VERSION_STATUS_APPLIED = "applied"
  const val VERSION_STATUS_REJECTED = "rejected"
}

object ZipPackageContract {
  const val SCHEMA_VERSION_1 = 1
  const val SCHEMA_VERSION_2 = 2
  const val AUTHORITATIVE_STANDARD_VERSION = "2.0.0"

  const val PACKAGE_TYPE_MODULE = "module_package"
  const val PACKAGE_TYPE_FULL_COURSE = "full_course_package"
  val SUPPORTED_PACKAGE_TYPES: Set<String> = setOf(
    PACKAGE_TYPE_MODULE,
    PACKAGE_TYPE_FULL_COURSE,
  )

  const val MAX_ARCHIVE_BYTES: Long = 20L * 1024L * 1024L // 20 MiB
  const val MAX_TOTAL_UNCOMPRESSED_BYTES: Long = 50L * 1024L * 1024L // 50 MiB
  const val MAX_ENTRY_COUNT: Int = 256
  const val MAX_SINGLE_JSON_BYTES: Long = 10L * 1024L * 1024L // 10 MiB
  const val MAX_COMPRESSION_RATIO: Long = 100L
  const val RATIO_CHECK_MIN_UNCOMPRESSED_BYTES: Long = 4096L

  const val MANIFEST_FILE_NAME = "manifest.json"
  const val MODULES_DIRECTORY = "modules/"
  const val ASSETS_DIRECTORY = "assets/"
  const val EXPECTED_CONTENT_FORMAT = "modular-json-in-zip"

  val V2_ALLOWED_IMAGE_MIME_TYPES: Set<String> = setOf(
    "image/png",
    "image/jpeg",
    "image/webp",
  )

  val ALLOWED_ENTRY_EXTENSIONS: Set<String> = setOf(
    ".json",
    ".png",
    ".jpg",
    ".jpeg",
    ".webp",
    ".svg",
  )

  val ALLOWED_ASSET_EXTENSIONS: Set<String> = setOf(
    ".png",
    ".jpg",
    ".jpeg",
    ".webp",
    ".svg",
  )
}

@Serializable
data class ContentPackageDto(
  val schemaVersion: Int,
  val packageId: String,
  val packageKey: String,
  val versionCode: Int,
  val versionName: String,
  val minSupportedAppVersion: Int = 1,
  val title: String = "",
  val titleFa: String = "",
  val description: String = "",
  val descriptionFa: String = "",
  val changelog: String = "",
  val courses: List<CourseDto> = emptyList(),
)

@Serializable
data class CourseDto(
  val courseId: String,
  val title: String = "",
  val titleFa: String = "",
  val subtitle: String = "",
  val subtitleFa: String = "",
  val targetAccountTypes: List<String> = emptyList(),
  val iconKey: String = "school",
  val sortOrder: Int = 0,
  val isPublished: Boolean = true,
  val levels: List<CourseLevelDto> = emptyList(),
)

@Serializable
data class CourseLevelDto(
  val levelId: String,
  val levelNumber: Int,
  val title: String = "",
  val titleFa: String = "",
  val description: String = "",
  val descriptionFa: String = "",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val modules: List<ModuleDto> = emptyList(),
)

@Serializable
data class ModuleDto(
  val moduleId: String,
  val title: String = "",
  val titleFa: String = "",
  val summary: String = "",
  val summaryFa: String = "",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val chapters: List<ChapterDto> = emptyList(),
)

@Serializable
data class ChapterDto(
  val chapterId: String,
  val title: String = "",
  val titleFa: String = "",
  val summary: String = "",
  val summaryFa: String = "",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val lessons: List<LessonDto> = emptyList(),
  val chapterExam: AssessmentDto? = null,
)

@Serializable
data class LessonDto(
  val lessonId: String,
  val title: String = "",
  val titleFa: String = "",
  val summary: String = "",
  val summaryFa: String = "",
  val estimatedMinutes: Int = 10,
  val difficulty: String = "beginner",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val objectives: List<LearningObjectiveDto> = emptyList(),
  val contentBlocks: List<LessonContentBlockDto> = emptyList(),
  val practicalExercises: List<PracticalExerciseDto> = emptyList(),
  val assessment: AssessmentDto? = null,
)

@Serializable
data class LearningObjectiveDto(
  val objectiveId: String,
  val statement: String = "",
  val statementFa: String = "",
  val sortOrder: Int = 0,
)

@Serializable
data class LessonContentBlockDto(
  val contentId: String,
  val blockType: String,
  val bodyText: String = "",
  val bodyTextFa: String = "",
  val metadata: JsonObject? = null,
  val sortOrder: Int = 0,
)

@Serializable
data class PracticalExerciseDto(
  val exerciseId: String,
  val title: String = "",
  val titleFa: String = "",
  val instructions: String = "",
  val instructionsFa: String = "",
  val checklist: List<String> = emptyList(),
  val sortOrder: Int = 0,
)

@Serializable
data class AssessmentDto(
  val assessmentId: String,
  val assessmentType: String,
  val title: String = "",
  val titleFa: String = "",
  val description: String = "",
  val descriptionFa: String = "",
  val feedbackMode: String = "",
  val allowQuestionRandomization: Boolean = false,
  val passingScorePercent: Int? = null,
  val isPassingThresholdApproved: Boolean = false,
  val assessmentVersion: Int = 1,
  val timeLimitMinutes: Int? = null,
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  val questions: List<QuestionDto> = emptyList(),
)

@Serializable
data class QuestionDto(
  val questionId: String,
  val prompt: String = "",
  val promptFa: String = "",
  val scenarioText: String = "",
  val scenarioTextFa: String = "",
  val questionType: String = "single_choice",
  val difficulty: String = "medium",
  val explanation: String = "",
  val explanationFa: String = "",
  val points: Int = 1,
  val sortOrder: Int = 0,
  val options: List<AnswerOptionDto> = emptyList(),
)

@Serializable
data class AnswerOptionDto(
  val optionId: String,
  val label: String = "",
  val labelFa: String = "",
  val isCorrect: Boolean = false,
  val sortOrder: Int = 0,
)

data class StagedPackageAsset(
  val relativePath: String,
  val sha256Checksum: String,
  val bytes: ByteArray,
  val assetId: String = "",
  val mimeType: String = "",
)

data class SafSelectedFileMetadata(
  val uriString: String,
  val displayName: String,
  val mimeType: String?,
  val sizeBytes: Long,
  val sha256Checksum: String,
  val rawJson: String,
  val sourceFormat: String = ContentPackageContract.FORMAT_SINGLE_JSON,
)

enum class ValidationSeverity {
  ERROR,
  WARNING,
}

data class ImportValidationDiagnostic(
  val code: String,
  val severity: ValidationSeverity,
  val path: String,
  val messageEn: String,
  val messageFa: String,
)

enum class PackageValidationVerdict {
  VALID,
  VALID_WITH_WARNINGS,
  INVALID,
}

enum class ImportCompatibilityStatus {
  NEW_PACKAGE,
  EXACT_DUPLICATE,
  OLDER_VERSION_REJECTED,
  SAME_VERSION_CHECKSUM_CONFLICT,
  COMPATIBLE_NEWER_VERSION,
  INCOMPATIBLE_PACKAGE,
  UPDATE_WITH_BLOCKING_CONFLICTS,
}

enum class DiffChangeType(val storageKey: String, val sortRank: Int) {
  NEW("NEW", 0),
  MODIFIED("MODIFIED", 1),
  REMOVED("REMOVED", 2),
  DEPRECATED("DEPRECATED", 3),
  CONFLICT("CONFLICT", 4),
  UNCHANGED("UNCHANGED", 5),
}

enum class DiffEntityType(val storageKey: String, val tierOrder: Int) {
  COURSE("course", 0),
  LEVEL("level", 1),
  MODULE("module", 2),
  CHAPTER("chapter", 3),
  LESSON("lesson", 4),
  OBJECTIVE("learning_objective", 5),
  CONTENT_BLOCK("lesson_content", 6),
  EXERCISE("practical_exercise", 7),
  ASSESSMENT("assessment", 8),
  QUESTION("question", 9),
  ANSWER_OPTION("answer_option", 10),
}

data class ContentDiffEntry(
  val entityType: DiffEntityType,
  val entityId: String,
  val changeType: DiffChangeType,
  val titleEn: String = "",
  val titleFa: String = "",
  val summaryEn: String,
  val summaryFa: String,
  val alreadyDeprecated: Boolean = false,
)

data class PackageUpdateMutationPlan(
  val insertCourses: List<CourseEntity> = emptyList(),
  val updateCourses: List<CourseEntity> = emptyList(),
  val deprecateCourseIds: List<String> = emptyList(),

  val insertLevels: List<CourseLevelEntity> = emptyList(),
  val updateLevels: List<CourseLevelEntity> = emptyList(),
  val deprecateLevelIds: List<String> = emptyList(),

  val insertModules: List<ModuleEntity> = emptyList(),
  val updateModules: List<ModuleEntity> = emptyList(),
  val deprecateModuleIds: List<String> = emptyList(),

  val insertChapters: List<ChapterEntity> = emptyList(),
  val updateChapters: List<ChapterEntity> = emptyList(),
  val deprecateChapterIds: List<String> = emptyList(),

  val insertLessons: List<LessonEntity> = emptyList(),
  val updateLessons: List<LessonEntity> = emptyList(),
  val deprecateLessonIds: List<String> = emptyList(),

  val insertObjectives: List<LearningObjectiveEntity> = emptyList(),
  val updateObjectives: List<LearningObjectiveEntity> = emptyList(),
  val deprecateObjectiveIds: List<String> = emptyList(),

  val insertContents: List<LessonContentEntity> = emptyList(),
  val updateContents: List<LessonContentEntity> = emptyList(),
  val deprecateContentIds: List<String> = emptyList(),

  val insertExercises: List<PracticalExerciseEntity> = emptyList(),
  val updateExercises: List<PracticalExerciseEntity> = emptyList(),
  val deprecateExerciseIds: List<String> = emptyList(),

  val insertAssessments: List<AssessmentEntity> = emptyList(),
  val updateAssessments: List<AssessmentEntity> = emptyList(),
  val deprecateAssessmentIds: List<String> = emptyList(),

  val insertQuestions: List<QuestionEntity> = emptyList(),
  val updateQuestions: List<QuestionEntity> = emptyList(),
  val deprecateQuestionIds: List<String> = emptyList(),

  val insertOptions: List<AnswerOptionEntity> = emptyList(),
  val updateOptions: List<AnswerOptionEntity> = emptyList(),
  val deprecateOptionIds: List<String> = emptyList(),

  val affectedAssessmentIds: Set<String> = emptySet(),
  val assessmentQuestionsOrOptionsChangedIds: Set<String> = emptySet(),
  val revisions: List<ContentRevisionEntity> = emptyList(),
)

data class PackageDiffResult(
  val entries: List<ContentDiffEntry> = emptyList(),
  val newCount: Int = 0,
  val modifiedCount: Int = 0,
  val unchangedCount: Int = 0,
  val removedCount: Int = 0,
  val deprecatedCount: Int = 0,
  val newlyDeprecatedCount: Int = 0,
  val conflictCount: Int = 0,
  val mutationPlan: PackageUpdateMutationPlan = PackageUpdateMutationPlan(),
) {
  val hasBlockingConflicts: Boolean
    get() = conflictCount > 0

  val nonUnchangedEntries: List<ContentDiffEntry>
    get() = entries.filter { it.changeType != DiffChangeType.UNCHANGED }
}

data class ExistingPackageCurriculumSnapshot(
  val packageEntity: ContentPackageEntity,
  val courses: List<CourseEntity> = emptyList(),
  val levels: List<CourseLevelEntity> = emptyList(),
  val modules: List<ModuleEntity> = emptyList(),
  val chapters: List<ChapterEntity> = emptyList(),
  val lessons: List<LessonEntity> = emptyList(),
  val objectives: List<LearningObjectiveEntity> = emptyList(),
  val contents: List<LessonContentEntity> = emptyList(),
  val exercises: List<PracticalExerciseEntity> = emptyList(),
  val assessments: List<AssessmentEntity> = emptyList(),
  val questions: List<QuestionEntity> = emptyList(),
  val options: List<AnswerOptionEntity> = emptyList(),
) {
  val courseIds: Set<String> by lazy { courses.mapTo(mutableSetOf()) { it.courseId } }
  val levelIds: Set<String> by lazy { levels.mapTo(mutableSetOf()) { it.levelId } }
  val moduleIds: Set<String> by lazy { modules.mapTo(mutableSetOf()) { it.moduleId } }
  val chapterIds: Set<String> by lazy { chapters.mapTo(mutableSetOf()) { it.chapterId } }
  val lessonIds: Set<String> by lazy { lessons.mapTo(mutableSetOf()) { it.lessonId } }
  val objectiveIds: Set<String> by lazy { objectives.mapTo(mutableSetOf()) { it.objectiveId } }
  val contentIds: Set<String> by lazy { contents.mapTo(mutableSetOf()) { it.contentId } }
  val exerciseIds: Set<String> by lazy { exercises.mapTo(mutableSetOf()) { it.exerciseId } }
  val assessmentIds: Set<String> by lazy { assessments.mapTo(mutableSetOf()) { it.assessmentId } }
  val questionIds: Set<String> by lazy { questions.mapTo(mutableSetOf()) { it.questionId } }
  val optionIds: Set<String> by lazy { options.mapTo(mutableSetOf()) { it.optionId } }

  val allIds: Set<String> by lazy {
    buildSet {
      addAll(courseIds)
      addAll(levelIds)
      addAll(moduleIds)
      addAll(chapterIds)
      addAll(lessonIds)
      addAll(objectiveIds)
      addAll(contentIds)
      addAll(exerciseIds)
      addAll(assessmentIds)
      addAll(questionIds)
      addAll(optionIds)
    }
  }
}

data class ImportPreviewSummary(
  val coursesCount: Int = 0,
  val levelsCount: Int = 0,
  val modulesCount: Int = 0,
  val chaptersCount: Int = 0,
  val lessonsCount: Int = 0,
  val objectivesCount: Int = 0,
  val contentBlocksCount: Int = 0,
  val practicalExercisesCount: Int = 0,
  val assessmentsCount: Int = 0,
  val lessonAssessmentsCount: Int = 0,
  val chapterExamsCount: Int = 0,
  val questionsCount: Int = 0,
  val answerOptionsCount: Int = 0,
  val englishLocalizedItemsCount: Int = 0,
  val persianLocalizedItemsCount: Int = 0,
  val newRecordsCount: Int = 0,
  val modifiedRecordsCount: Int = 0,
  val unchangedRecordsCount: Int = 0,
  val removedRecordsCount: Int = 0,
  val deprecatedRecordsCount: Int = 0,
  val existingMatchingCount: Int = 0,
  val conflictCount: Int = 0,
  val assetsCount: Int = 0,
) {
  val totalCurriculumEntities: Int
    get() = coursesCount +
      levelsCount +
      modulesCount +
      chaptersCount +
      lessonsCount +
      objectivesCount +
      contentBlocksCount +
      practicalExercisesCount +
      assessmentsCount +
      questionsCount +
      answerOptionsCount
}

data class ExistingDatabaseImportContext(
  val installedPackages: List<ContentPackageEntity> = emptyList(),
  val packageSnapshotsById: Map<String, ExistingPackageCurriculumSnapshot> = emptyMap(),
  val existingCourseIds: Set<String> = emptySet(),
  val existingLevelIds: Set<String> = emptySet(),
  val existingModuleIds: Set<String> = emptySet(),
  val existingChapterIds: Set<String> = emptySet(),
  val existingLessonIds: Set<String> = emptySet(),
  val existingObjectiveIds: Set<String> = emptySet(),
  val existingContentIds: Set<String> = emptySet(),
  val existingExerciseIds: Set<String> = emptySet(),
  val existingAssessmentIds: Set<String> = emptySet(),
  val existingQuestionIds: Set<String> = emptySet(),
  val existingOptionIds: Set<String> = emptySet(),
) {
  val allExistingIds: Set<String> by lazy {
    buildSet {
      addAll(existingCourseIds)
      addAll(existingLevelIds)
      addAll(existingModuleIds)
      addAll(existingChapterIds)
      addAll(existingLessonIds)
      addAll(existingObjectiveIds)
      addAll(existingContentIds)
      addAll(existingExerciseIds)
      addAll(existingAssessmentIds)
      addAll(existingQuestionIds)
      addAll(existingOptionIds)
    }
  }
}

data class ValidatedContentPackageBundle(
  val packageEntity: ContentPackageEntity,
  val versionEntity: ContentVersionEntity,
  val courses: List<CourseEntity>,
  val levels: List<CourseLevelEntity>,
  val modules: List<ModuleEntity>,
  val chapters: List<ChapterEntity>,
  val lessons: List<LessonEntity>,
  val objectives: List<LearningObjectiveEntity>,
  val contents: List<LessonContentEntity>,
  val exercises: List<PracticalExerciseEntity>,
  val assessments: List<AssessmentEntity>,
  val questions: List<QuestionEntity>,
  val options: List<AnswerOptionEntity>,
  val diffResult: PackageDiffResult? = null,
  val stagedAssets: List<StagedPackageAsset> = emptyList(),
  val sourceFormat: String = ContentPackageContract.FORMAT_SINGLE_JSON,
) {
  val totalCurriculumRecordCount: Int
    get() = courses.size +
      levels.size +
      modules.size +
      chapters.size +
      lessons.size +
      objectives.size +
      contents.size +
      exercises.size +
      assessments.size +
      questions.size +
      options.size
}

data class PackageValidationReport(
  val verdict: PackageValidationVerdict,
  val compatibilityStatus: ImportCompatibilityStatus,
  val fileMetadata: SafSelectedFileMetadata?,
  val packageId: String? = null,
  val packageKey: String? = null,
  val packageTitle: String = "",
  val packageTitleFa: String = "",
  val packageDescription: String = "",
  val packageDescriptionFa: String = "",
  val changelog: String = "",
  val schemaVersion: Int? = null,
  val versionCode: Int? = null,
  val versionName: String? = null,
  val installedVersionCode: Int? = null,
  val installedVersionName: String? = null,
  val installedChecksumSha256: String? = null,
  val effectiveChecksumSha256: String = "",
  val isPackageUpdate: Boolean = false,
  val sourceFormat: String = fileMetadata?.sourceFormat ?: ContentPackageContract.FORMAT_SINGLE_JSON,
  val packageType: String? = null,
  val previewSummary: ImportPreviewSummary = ImportPreviewSummary(),
  val diffResult: PackageDiffResult? = null,
  val diagnostics: List<ImportValidationDiagnostic> = emptyList(),
  val validatedBundle: ValidatedContentPackageBundle? = null,
) {
  val errorDiagnostics: List<ImportValidationDiagnostic>
    get() = diagnostics.filter { it.severity == ValidationSeverity.ERROR }

  val warningDiagnostics: List<ImportValidationDiagnostic>
    get() = diagnostics.filter { it.severity == ValidationSeverity.WARNING }

  val isImportAllowed: Boolean
    get() = verdict != PackageValidationVerdict.INVALID &&
      (compatibilityStatus == ImportCompatibilityStatus.NEW_PACKAGE ||
        compatibilityStatus == ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION) &&
      validatedBundle != null &&
      errorDiagnostics.isEmpty() &&
      previewSummary.conflictCount == 0
}
