package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface FAdminRoute {
  @Serializable data object Welcome : FAdminRoute
  @Serializable data object Dashboard : FAdminRoute
  @Serializable data object LearningPath : FAdminRoute
  @Serializable data object Courses : FAdminRoute
  @Serializable data class CourseDetails(val courseId: String? = null) : FAdminRoute
  @Serializable data class LevelDetails(val levelId: String) : FAdminRoute
  @Serializable data class ModuleDetails(val moduleId: String) : FAdminRoute
  @Serializable data class ChapterDetails(val chapterId: String) : FAdminRoute
  @Serializable data class LessonOverview(val lessonId: String) : FAdminRoute
  @Serializable data class LessonReader(val lessonId: String) : FAdminRoute
  @Serializable data object DailyLearning : FAdminRoute
  @Serializable data object Assessments : FAdminRoute
  @Serializable data class AssessmentDetail(val assessmentId: String) : FAdminRoute
  @Serializable data class AssessmentPlayer(val assessmentId: String) : FAdminRoute
  @Serializable data class AssessmentResult(val assessmentId: String, val attemptId: Long) : FAdminRoute
  @Serializable data object LearningProgress : FAdminRoute
  @Serializable data object LearningHistory : FAdminRoute
  @Serializable data object Reminders : FAdminRoute
  @Serializable data object Settings : FAdminRoute
  @Serializable data object LanguageSettings : FAdminRoute
  @Serializable data object ContentManagement : FAdminRoute
  @Serializable data object JsonImport : FAdminRoute
  @Serializable data object About : FAdminRoute
}
