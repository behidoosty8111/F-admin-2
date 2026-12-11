package com.example.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "assessments",
  foreignKeys = [
    ForeignKey(
      entity = CourseEntity::class,
      parentColumns = ["course_id"],
      childColumns = ["course_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = CourseLevelEntity::class,
      parentColumns = ["level_id"],
      childColumns = ["level_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
    ForeignKey(
      entity = ChapterEntity::class,
      parentColumns = ["chapter_id"],
      childColumns = ["chapter_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
    ForeignKey(
      entity = LessonEntity::class,
      parentColumns = ["lesson_id"],
      childColumns = ["lesson_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["course_id"]),
    Index(value = ["level_id"]),
    Index(value = ["chapter_id"]),
    Index(value = ["lesson_id"]),
  ],
)
data class AssessmentEntity(
  @PrimaryKey
  @ColumnInfo(name = "assessment_id")
  val assessmentId: String,
  @ColumnInfo(name = "course_id")
  val courseId: String? = null,
  @ColumnInfo(name = "level_id")
  val levelId: String? = null,
  @ColumnInfo(name = "chapter_id")
  val chapterId: String? = null,
  @ColumnInfo(name = "lesson_id")
  val lessonId: String? = null,
  @ColumnInfo(name = "assessment_type")
  val assessmentType: String = "lesson_assessment",
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "title_fa")
  val titleFa: String = "",
  @ColumnInfo(name = "description")
  val description: String = "",
  @ColumnInfo(name = "description_fa")
  val descriptionFa: String = "",
  @ColumnInfo(name = "feedback_mode")
  val feedbackMode: String = "practice_immediate",
  @ColumnInfo(name = "allow_question_randomization")
  val allowQuestionRandomization: Boolean = false,
  @ColumnInfo(name = "passing_score_percent")
  val passingScorePercent: Int? = null,
  @ColumnInfo(name = "is_passing_threshold_approved")
  val isPassingThresholdApproved: Boolean = false,
  @ColumnInfo(name = "assessment_version")
  val assessmentVersion: Int = 1,
  @ColumnInfo(name = "time_limit_minutes")
  val timeLimitMinutes: Int? = null,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
  @ColumnInfo(name = "content_revision")
  val contentRevision: Int = 1,
  @ColumnInfo(name = "is_deprecated")
  val isDeprecated: Boolean = false,
  @ColumnInfo(name = "deprecated_version_code")
  val deprecatedVersionCode: Int? = null,
)

@Entity(
  tableName = "questions",
  foreignKeys = [
    ForeignKey(
      entity = AssessmentEntity::class,
      parentColumns = ["assessment_id"],
      childColumns = ["assessment_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["assessment_id"]), Index(value = ["sort_order"])],
)
data class QuestionEntity(
  @PrimaryKey
  @ColumnInfo(name = "question_id")
  val questionId: String,
  @ColumnInfo(name = "assessment_id")
  val assessmentId: String,
  @ColumnInfo(name = "prompt")
  val prompt: String,
  @ColumnInfo(name = "prompt_fa")
  val promptFa: String = "",
  @ColumnInfo(name = "scenario_text")
  val scenarioText: String = "",
  @ColumnInfo(name = "scenario_text_fa")
  val scenarioTextFa: String = "",
  @ColumnInfo(name = "question_type")
  val questionType: String = "single_choice",
  @ColumnInfo(name = "difficulty")
  val difficulty: String = "medium",
  @ColumnInfo(name = "explanation")
  val explanation: String = "",
  @ColumnInfo(name = "explanation_fa")
  val explanationFa: String = "",
  @ColumnInfo(name = "points")
  val points: Int = 1,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "content_revision")
  val contentRevision: Int = 1,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
  @ColumnInfo(name = "is_deprecated")
  val isDeprecated: Boolean = false,
  @ColumnInfo(name = "deprecated_version_code")
  val deprecatedVersionCode: Int? = null,
)

@Entity(
  tableName = "answer_options",
  foreignKeys = [
    ForeignKey(
      entity = QuestionEntity::class,
      parentColumns = ["question_id"],
      childColumns = ["question_id"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index(value = ["question_id"]), Index(value = ["sort_order"])],
)
data class AnswerOptionEntity(
  @PrimaryKey
  @ColumnInfo(name = "option_id")
  val optionId: String,
  @ColumnInfo(name = "question_id")
  val questionId: String,
  @ColumnInfo(name = "label")
  val label: String,
  @ColumnInfo(name = "label_fa")
  val labelFa: String = "",
  @ColumnInfo(name = "is_correct")
  val isCorrect: Boolean = false,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int = 0,
  @ColumnInfo(name = "content_revision")
  val contentRevision: Int = 1,
  @ColumnInfo(name = "is_active")
  val isActive: Boolean = true,
  @ColumnInfo(name = "is_deprecated")
  val isDeprecated: Boolean = false,
  @ColumnInfo(name = "deprecated_version_code")
  val deprecatedVersionCode: Int? = null,
)

@Entity(
  tableName = "assessment_attempts",
  foreignKeys = [
    ForeignKey(
      entity = AssessmentEntity::class,
      parentColumns = ["assessment_id"],
      childColumns = ["assessment_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["assessment_id"]),
    Index(value = ["completed_at"]),
    Index(value = ["submission_key"], unique = true),
  ],
)
data class AssessmentAttemptEntity(
  @PrimaryKey(autoGenerate = true)
  @ColumnInfo(name = "attempt_id")
  val attemptId: Long = 0L,
  @ColumnInfo(name = "assessment_id")
  val assessmentId: String,
  @ColumnInfo(name = "attempt_number")
  val attemptNumber: Int = 1,
  @ColumnInfo(name = "score_percent")
  val scorePercent: Int,
  @ColumnInfo(name = "correct_count")
  val correctCount: Int,
  @ColumnInfo(name = "incorrect_count")
  val incorrectCount: Int = 0,
  @ColumnInfo(name = "unanswered_count")
  val unansweredCount: Int = 0,
  @ColumnInfo(name = "total_questions")
  val totalQuestions: Int,
  @ColumnInfo(name = "passed")
  val passed: Boolean? = null,
  @ColumnInfo(name = "assessment_type")
  val assessmentType: String = "lesson_assessment",
  @ColumnInfo(name = "assessment_version")
  val assessmentVersion: Int = 1,
  @ColumnInfo(name = "feedback_mode")
  val feedbackMode: String = "practice_immediate",
  @ColumnInfo(name = "difficulty_breakdown_json")
  val difficultyBreakdownJson: String = "{}",
  @ColumnInfo(name = "selected_answers_json")
  val selectedAnswersJson: String = "{}",
  @ColumnInfo(name = "question_order_json")
  val questionOrderJson: String = "[]",
  @ColumnInfo(name = "duration_seconds")
  val durationSeconds: Long = 0L,
  @ColumnInfo(name = "started_at")
  val startedAt: Long,
  @ColumnInfo(name = "completed_at")
  val completedAt: Long,
  @ColumnInfo(name = "submission_key")
  val submissionKey: String? = null,
  @ColumnInfo(name = "question_snapshots_json")
  val questionSnapshotsJson: String = "",
)

/**
 * Persists an active, incomplete assessment session locally so configuration changes and app
 * restarts restore in-progress answers and randomized option ordering without falsely recording
 * a completed attempt.
 */
@Entity(
  tableName = "assessment_sessions",
  foreignKeys = [
    ForeignKey(
      entity = AssessmentEntity::class,
      parentColumns = ["assessment_id"],
      childColumns = ["assessment_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["updated_at"])],
)
data class AssessmentSessionEntity(
  @PrimaryKey
  @ColumnInfo(name = "assessment_id")
  val assessmentId: String,
  @ColumnInfo(name = "attempt_number")
  val attemptNumber: Int,
  @ColumnInfo(name = "assessment_version")
  val assessmentVersion: Int,
  @ColumnInfo(name = "feedback_mode")
  val feedbackMode: String,
  @ColumnInfo(name = "question_order_json")
  val questionOrderJson: String,
  @ColumnInfo(name = "option_order_map_json")
  val optionOrderMapJson: String,
  @ColumnInfo(name = "selected_answers_json")
  val selectedAnswersJson: String = "{}",
  @ColumnInfo(name = "revealed_feedback_json")
  val revealedFeedbackJson: String = "[]",
  @ColumnInfo(name = "current_question_index")
  val currentQuestionIndex: Int = 0,
  @ColumnInfo(name = "pending_submission_key")
  val pendingSubmissionKey: String,
  @ColumnInfo(name = "started_at")
  val startedAt: Long,
  @ColumnInfo(name = "updated_at")
  val updatedAt: Long,
)
