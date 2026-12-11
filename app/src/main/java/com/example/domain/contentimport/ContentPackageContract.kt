package com.example.domain.contentimport

import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentPackageEntity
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
  const val SUPPORTED_SCHEMA_VERSION = 1
  const val SUPPORTED_APP_VERSION_CODE = 1
  const val MAX_PACKAGE_BYTES: Long = 20L * 1024L * 1024L // 20 MiB

  const val STATUS_SUCCEEDED = "succeeded"
  const val STATUS_FAILED = "failed"
  const val STATUS_SKIPPED_DUPLICATE = "skipped_duplicate"
  const val STATUS_REJECTED_INVALID = "rejected_invalid"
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

data class SafSelectedFileMetadata(
  val uriString: String,
  val displayName: String,
  val mimeType: String?,
  val sizeBytes: Long,
  val sha256Checksum: String,
  val rawJson: String,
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
  ALREADY_INSTALLED_EXACT_VERSION,
  VERSION_CONFLICT_UNSUPPORTED_UPDATE,
  ID_COLLISION_WITH_EXISTING_DATA,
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
  val existingMatchingCount: Int = 0,
  val conflictCount: Int = 0,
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
)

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
  val schemaVersion: Int? = null,
  val versionCode: Int? = null,
  val versionName: String? = null,
  val previewSummary: ImportPreviewSummary = ImportPreviewSummary(),
  val diagnostics: List<ImportValidationDiagnostic> = emptyList(),
  val validatedBundle: ValidatedContentPackageBundle? = null,
) {
  val errorDiagnostics: List<ImportValidationDiagnostic>
    get() = diagnostics.filter { it.severity == ValidationSeverity.ERROR }

  val warningDiagnostics: List<ImportValidationDiagnostic>
    get() = diagnostics.filter { it.severity == ValidationSeverity.WARNING }

  val isImportAllowed: Boolean
    get() = verdict != PackageValidationVerdict.INVALID &&
      compatibilityStatus == ImportCompatibilityStatus.NEW_PACKAGE &&
      validatedBundle != null &&
      errorDiagnostics.isEmpty()
}
