package com.example.domain.contentimport

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class LocalizedTextDto(
  val fa: String = "",
  val en: String = "",
)

@Serializable
data class LocalizedListDto(
  val fa: List<String> = emptyList(),
  val en: List<String> = emptyList(),
)

@Serializable
data class ManifestChangelogEntryDto(
  val versionCode: Int = 1,
  val versionName: String = "",
  val notes: LocalizedTextDto = LocalizedTextDto(),
)

@Serializable
data class ManifestModuleRefDto(
  val moduleId: String = "",
  val order: Int = 0,
  val title: LocalizedTextDto? = null,
  val file: String = "",
  val version: Int = 1,
  val sha256: String = "",
  val byteSize: Long? = null,
  val required: Boolean = true,
)

@Serializable
data class ManifestStageDto(
  val stageId: String = "",
  val order: Int = 0,
  val title: LocalizedTextDto = LocalizedTextDto(),
  val description: LocalizedTextDto = LocalizedTextDto(),
  val moduleIds: List<String> = emptyList(),
)

@Serializable
data class ManifestCourseStructureDto(
  val courseId: String = "",
  val title: LocalizedTextDto = LocalizedTextDto(),
  val description: LocalizedTextDto = LocalizedTextDto(),
  val stages: List<ManifestStageDto> = emptyList(),
  val modules: List<ManifestModuleRefDto> = emptyList(),
)

@Serializable
data class ManifestAssetDescriptorDto(
  val path: String = "",
  val file: String = "",
  val sha256: String = "",
  val byteSize: Long? = null,
  val required: Boolean = true,
)

@Serializable
data class ModularManifestDto(
  val schemaVersion: Int = 0,
  val packageId: String = "",
  val packageKey: String = "",
  val versionCode: Int = 0,
  val versionName: String = "",
  val minSupportedAppVersion: JsonElement? = null,
  val title: JsonElement? = null,
  val description: JsonElement? = null,
  val changelog: JsonElement? = null,
  val contentFormat: String? = null,
  val manifestFile: String? = null,
  val moduleDirectory: String? = null,
  val assetDirectory: String? = null,
  val courseId: String = "",
  val courseVersion: String = "",
  val courseTitle: LocalizedTextDto? = null,
  val courseDescription: LocalizedTextDto? = null,
  val subtitle: LocalizedTextDto? = null,
  val targetAccountTypes: List<String> = emptyList(),
  val iconKey: String = "school",
  val isPublished: Boolean = true,
  val isCompleteCourse: Boolean? = null,
  val stages: List<ManifestStageDto> = emptyList(),
  val courseStructure: ManifestCourseStructureDto? = null,
  val modules: List<ManifestModuleRefDto> = emptyList(),
  val assets: List<JsonElement> = emptyList(),
)

@Serializable
data class ModularCourseModuleDto(
  val schemaVersion: Int = 0,
  val courseId: String = "",
  val moduleId: String = "",
  val moduleVersion: Int = 1,
  val order: Int = 0,
  val title: LocalizedTextDto = LocalizedTextDto(),
  val description: LocalizedTextDto = LocalizedTextDto(),
  val learningStageId: String = "S01",
  val learningObjectives: LocalizedListDto = LocalizedListDto(),
  val prerequisites: List<String> = emptyList(),
  val isActive: Boolean = true,
  val chapters: List<ModularChapterDto> = emptyList(),
)

@Serializable
data class ModularChapterDto(
  val chapterId: String = "",
  val order: Int = 0,
  val title: LocalizedTextDto = LocalizedTextDto(),
  val description: LocalizedTextDto = LocalizedTextDto(),
  val learningObjectives: LocalizedListDto = LocalizedListDto(),
  val estimatedMinutes: Int = 0,
  val isActive: Boolean = true,
  val lessons: List<ModularLessonDto> = emptyList(),
  val chapterExam: ModularAssessmentDto? = null,
)

@Serializable
data class ModularLessonDto(
  val lessonId: String = "",
  val order: Int = 0,
  val title: LocalizedTextDto = LocalizedTextDto(),
  val summary: LocalizedTextDto? = null,
  val estimatedMinutes: Int = 10,
  val difficulty: String = "beginner",
  val isActive: Boolean = true,
  val learningObjectives: LocalizedListDto = LocalizedListDto(),
  val sections: List<ModularSectionDto> = emptyList(),
  val glossary: List<ModularGlossaryEntryDto> = emptyList(),
  val keyTakeaways: LocalizedListDto = LocalizedListDto(),
  val practicalExercises: List<ModularPracticalExerciseDto> = emptyList(),
  val references: List<ModularReferenceEntryDto> = emptyList(),
  val assessment: ModularAssessmentDto? = null,
)

@Serializable
data class ModularSectionDto(
  val sectionId: String = "",
  val order: Int = 1,
  val heading: LocalizedTextDto = LocalizedTextDto(),
  val blocks: List<ModularBlockDto> = emptyList(),
)

@Serializable
data class ModularBlockDto(
  val blockId: String? = null,
  val type: String = "",
  val text: LocalizedTextDto? = null,
  val items: LocalizedListDto? = null,
  val variant: String? = null,
  val title: LocalizedTextDto? = null,
  val columns: LocalizedListDto? = null,
  val headers: LocalizedListDto? = null,
  val rows: JsonElement? = null,
  val content: LocalizedTextDto? = null,
  val scenario: LocalizedTextDto? = null,
  val analysis: LocalizedTextDto? = null,
  val attribution: JsonElement? = null,
  val steps: LocalizedListDto? = null,
  val caption: LocalizedTextDto? = null,
  val alt: LocalizedTextDto? = null,
  val assetPath: String? = null,
  @SerialName("asset_path")
  val assetPathSnake: String? = null,
  val src: String? = null,
  val drawable: String? = null,
)

@Serializable
data class ModularGlossaryEntryDto(
  val termId: String = "",
  val term: String = "",
  val translation: LocalizedTextDto = LocalizedTextDto(),
  val definition: LocalizedTextDto = LocalizedTextDto(),
)

@Serializable
data class ModularPracticalExerciseDto(
  val exerciseId: String = "",
  val title: LocalizedTextDto = LocalizedTextDto(),
  val instructions: JsonElement? = null,
  val evaluationCriteria: List<JsonElement> = emptyList(),
  val maxScore: Int? = null,
)

@Serializable
data class ModularReferenceEntryDto(
  val referenceId: String = "",
  val title: String = "",
  val publisher: String = "",
  val url: String = "",
  val sourceType: String = "",
  val accessedAt: String = "",
  val notes: LocalizedTextDto = LocalizedTextDto(),
)

@Serializable
data class ModularAssessmentDto(
  val assessmentId: String = "",
  val type: String = "",
  val title: LocalizedTextDto? = null,
  val description: LocalizedTextDto? = null,
  val feedbackMode: String? = null,
  val allowQuestionRandomization: Boolean = false,
  val passingScorePercent: Int? = null,
  val isPassingThresholdApproved: Boolean = false,
  val assessmentVersion: Int = 1,
  val timeLimitMinutes: Int? = null,
  val questionCount: Int? = null,
  val difficultyDistribution: Map<String, Int>? = null,
  val questions: List<ModularQuestionDto> = emptyList(),
  val isActive: Boolean = true,
)

@Serializable
data class ModularQuestionDto(
  val questionId: String = "",
  val difficulty: String = "",
  val prompt: LocalizedTextDto = LocalizedTextDto(),
  val scenario: LocalizedTextDto? = null,
  val questionType: String = "single_choice",
  val options: List<ModularOptionDto> = emptyList(),
  val correctOptionId: String = "",
  val explanation: LocalizedTextDto = LocalizedTextDto(),
  val points: Int = 1,
)

@Serializable
data class ModularOptionDto(
  val optionId: String = "",
  val text: LocalizedTextDto = LocalizedTextDto(),
)
