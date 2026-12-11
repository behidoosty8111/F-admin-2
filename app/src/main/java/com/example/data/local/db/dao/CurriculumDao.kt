package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.local.db.entity.QuestionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CurriculumDao {
  @Query(
    """
    SELECT c.* FROM courses c
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
    ORDER BY c.sort_order ASC, c.course_id ASC
    """
  )
  fun observePublishedCourses(): Flow<List<CourseEntity>>

  @Query("SELECT * FROM courses ORDER BY sort_order ASC, course_id ASC")
  fun observeAllCourses(): Flow<List<CourseEntity>>

  @Query("SELECT * FROM courses WHERE course_id = :courseId LIMIT 1")
  fun observeCourseById(courseId: String): Flow<CourseEntity?>

  @Query("SELECT * FROM courses WHERE course_id = :courseId LIMIT 1")
  suspend fun getCourseByIdOnce(courseId: String): CourseEntity?

  @Query(
    """
    SELECT * FROM course_levels
    WHERE course_id = :courseId AND is_active = 1 AND is_deprecated = 0
    ORDER BY level_number ASC, sort_order ASC, level_id ASC
    """
  )
  fun observeLevelsForCourse(courseId: String): Flow<List<CourseLevelEntity>>

  @Query(
    """
    SELECT l.* FROM course_levels l
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
    ORDER BY c.sort_order ASC, l.level_number ASC, l.sort_order ASC, l.level_id ASC
    """
  )
  fun observeAllLevels(): Flow<List<CourseLevelEntity>>

  @Query("SELECT * FROM course_levels WHERE level_id = :levelId LIMIT 1")
  fun observeLevelById(levelId: String): Flow<CourseLevelEntity?>

  @Query(
    """
    SELECT * FROM modules
    WHERE level_id = :levelId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, module_id ASC
    """
  )
  fun observeModulesForLevel(levelId: String): Flow<List<ModuleEntity>>

  @Query(
    """
    SELECT m.* FROM modules m
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
    ORDER BY m.sort_order ASC, m.module_id ASC
    """
  )
  fun observeAllActiveModules(): Flow<List<ModuleEntity>>

  @Query("SELECT * FROM modules WHERE module_id = :moduleId LIMIT 1")
  fun observeModuleById(moduleId: String): Flow<ModuleEntity?>

  @Query(
    """
    SELECT * FROM chapters
    WHERE module_id = :moduleId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, chapter_id ASC
    """
  )
  fun observeChaptersForModule(moduleId: String): Flow<List<ChapterEntity>>

  @Query(
    """
    SELECT ch.* FROM chapters ch
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
      AND ch.is_active = 1 AND ch.is_deprecated = 0
    ORDER BY ch.sort_order ASC, ch.chapter_id ASC
    """
  )
  fun observeAllActiveChapters(): Flow<List<ChapterEntity>>

  @Query("SELECT * FROM chapters ORDER BY sort_order ASC, chapter_id ASC")
  fun observeAllChaptersIncludingDeprecated(): Flow<List<ChapterEntity>>

  @Query("SELECT * FROM chapters WHERE chapter_id = :chapterId LIMIT 1")
  fun observeChapterById(chapterId: String): Flow<ChapterEntity?>

  @Query(
    """
    SELECT * FROM lessons
    WHERE chapter_id = :chapterId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, lesson_id ASC
    """
  )
  fun observeLessonsForChapter(chapterId: String): Flow<List<LessonEntity>>

  @Query(
    """
    SELECT ls.* FROM lessons ls
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
      AND ch.is_active = 1 AND ch.is_deprecated = 0
      AND ls.is_active = 1 AND ls.is_deprecated = 0
    ORDER BY ls.sort_order ASC, ls.lesson_id ASC
    """
  )
  fun observeAllActiveLessons(): Flow<List<LessonEntity>>

  @Query("SELECT * FROM lessons ORDER BY sort_order ASC, lesson_id ASC")
  fun observeAllLessonsIncludingDeprecated(): Flow<List<LessonEntity>>

  @Query("SELECT * FROM lessons WHERE lesson_id = :lessonId LIMIT 1")
  fun observeLessonById(lessonId: String): Flow<LessonEntity?>

  @Query("SELECT * FROM lessons WHERE lesson_id = :lessonId LIMIT 1")
  suspend fun getLessonByIdOnce(lessonId: String): LessonEntity?

  @Query("SELECT * FROM chapters WHERE chapter_id = :chapterId LIMIT 1")
  suspend fun getChapterByIdOnce(chapterId: String): ChapterEntity?

  @Query("SELECT * FROM modules WHERE module_id = :moduleId LIMIT 1")
  suspend fun getModuleByIdOnce(moduleId: String): ModuleEntity?

  @Query("SELECT * FROM course_levels WHERE level_id = :levelId LIMIT 1")
  suspend fun getLevelByIdOnce(levelId: String): CourseLevelEntity?

  @Query("SELECT * FROM lessons WHERE chapter_id = :chapterId AND is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, lesson_id ASC")
  suspend fun getActiveLessonsForChapterOnce(chapterId: String): List<LessonEntity>

  @Query("SELECT * FROM chapters WHERE module_id = :moduleId AND is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, chapter_id ASC")
  suspend fun getActiveChaptersForModuleOnce(moduleId: String): List<ChapterEntity>

  @Query("SELECT * FROM modules WHERE level_id = :levelId AND is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, module_id ASC")
  suspend fun getActiveModulesForLevelOnce(levelId: String): List<ModuleEntity>

  @Query("SELECT * FROM course_levels WHERE course_id = :courseId AND is_active = 1 AND is_deprecated = 0 ORDER BY level_number ASC, sort_order ASC, level_id ASC")
  suspend fun getActiveLevelsForCourseOnce(courseId: String): List<CourseLevelEntity>

  @Query(
    """
    SELECT c.* FROM courses c
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
    ORDER BY c.sort_order ASC, c.course_id ASC
    """
  )
  suspend fun getPublishedCoursesOnce(): List<CourseEntity>

  @Query(
    """
    SELECT l.* FROM course_levels l
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
    ORDER BY c.sort_order ASC, l.level_number ASC, l.sort_order ASC, l.level_id ASC
    """
  )
  suspend fun getAllActiveLevelsOnce(): List<CourseLevelEntity>

  @Query(
    """
    SELECT m.* FROM modules m
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
    ORDER BY m.sort_order ASC, m.module_id ASC
    """
  )
  suspend fun getAllActiveModulesOnce(): List<ModuleEntity>

  @Query(
    """
    SELECT ch.* FROM chapters ch
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
      AND ch.is_active = 1 AND ch.is_deprecated = 0
    ORDER BY ch.sort_order ASC, ch.chapter_id ASC
    """
  )
  suspend fun getAllActiveChaptersOnce(): List<ChapterEntity>

  @Query(
    """
    SELECT ls.* FROM lessons ls
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
      AND ch.is_active = 1 AND ch.is_deprecated = 0
      AND ls.is_active = 1 AND ls.is_deprecated = 0
    ORDER BY ls.sort_order ASC, ls.lesson_id ASC
    """
  )
  suspend fun getAllActiveLessonsOnce(): List<LessonEntity>

  @Query(
    """
    SELECT * FROM learning_objectives
    WHERE lesson_id = :lessonId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, objective_id ASC
    """
  )
  fun observeObjectivesForLesson(lessonId: String): Flow<List<LearningObjectiveEntity>>

  @Query(
    """
    SELECT * FROM learning_objectives
    WHERE lesson_id = :lessonId
    ORDER BY sort_order ASC, objective_id ASC
    """
  )
  suspend fun getAllObjectivesForLessonIncludingDeprecatedOnce(lessonId: String): List<LearningObjectiveEntity>

  @Query(
    """
    SELECT o.* FROM learning_objectives o
    INNER JOIN lessons ls ON ls.lesson_id = o.lesson_id
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
      AND ch.is_active = 1 AND ch.is_deprecated = 0
      AND ls.is_active = 1 AND ls.is_deprecated = 0
      AND o.is_active = 1 AND o.is_deprecated = 0
    ORDER BY o.sort_order ASC, o.objective_id ASC
    """
  )
  fun observeAllActiveObjectives(): Flow<List<LearningObjectiveEntity>>

  @Query(
    """
    SELECT * FROM lesson_contents
    WHERE lesson_id = :lessonId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, content_id ASC
    """
  )
  fun observeLessonContents(lessonId: String): Flow<List<LessonContentEntity>>

  @Query(
    """
    SELECT * FROM lesson_contents
    WHERE lesson_id = :lessonId
    ORDER BY sort_order ASC, content_id ASC
    """
  )
  fun observeAllLessonContentsForLesson(lessonId: String): Flow<List<LessonContentEntity>>

  @Query(
    """
    SELECT * FROM lesson_contents
    WHERE lesson_id = :lessonId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, content_id ASC
    """
  )
  suspend fun getLessonContentsOnce(lessonId: String): List<LessonContentEntity>

  @Query(
    """
    SELECT * FROM practical_exercises
    WHERE lesson_id = :lessonId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, exercise_id ASC
    """
  )
  fun observePracticalExercises(lessonId: String): Flow<List<PracticalExerciseEntity>>

  @Query(
    """
    SELECT * FROM practical_exercises
    WHERE lesson_id = :lessonId
    ORDER BY sort_order ASC, exercise_id ASC
    """
  )
  fun observeAllPracticalExercisesForLesson(lessonId: String): Flow<List<PracticalExerciseEntity>>

  @Query(
    """
    SELECT * FROM practical_exercises
    WHERE lesson_id = :lessonId AND is_active = 1 AND is_deprecated = 0
    ORDER BY sort_order ASC, exercise_id ASC
    """
  )
  suspend fun getPracticalExercisesOnce(lessonId: String): List<PracticalExerciseEntity>

  @Query(
    """
    SELECT COUNT(*) FROM lessons ls
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    INNER JOIN content_packages p ON p.package_id = c.package_id
    WHERE c.is_published = 1 AND c.is_deprecated = 0 AND p.is_active = 1
      AND l.is_active = 1 AND l.is_deprecated = 0
      AND m.is_active = 1 AND m.is_deprecated = 0
      AND ch.is_active = 1 AND ch.is_deprecated = 0
      AND ls.is_active = 1 AND ls.is_deprecated = 0
    """
  )
  fun observeTotalLessonCount(): Flow<Int>

  @Query("SELECT * FROM assessments WHERE is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, assessment_id ASC")
  fun observeAllAssessments(): Flow<List<AssessmentEntity>>

  @Query("SELECT * FROM assessments ORDER BY sort_order ASC, assessment_id ASC")
  fun observeAllAssessmentsIncludingDeprecated(): Flow<List<AssessmentEntity>>

  @Query("SELECT * FROM assessments WHERE assessment_id = :assessmentId LIMIT 1")
  fun observeAssessmentById(assessmentId: String): Flow<AssessmentEntity?>

  @Query("SELECT * FROM assessments WHERE assessment_id = :assessmentId LIMIT 1")
  suspend fun getAssessmentByIdOnce(assessmentId: String): AssessmentEntity?

  @Query("SELECT * FROM assessments WHERE is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, assessment_id ASC")
  suspend fun getAllAssessmentsOnce(): List<AssessmentEntity>

  @Query("SELECT * FROM questions WHERE assessment_id = :assessmentId AND is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, question_id ASC")
  fun observeQuestionsForAssessment(assessmentId: String): Flow<List<QuestionEntity>>

  @Query("SELECT * FROM questions WHERE assessment_id = :assessmentId AND is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, question_id ASC")
  suspend fun getQuestionsForAssessmentOnce(assessmentId: String): List<QuestionEntity>

  @Query("SELECT * FROM questions WHERE assessment_id = :assessmentId ORDER BY sort_order ASC, question_id ASC")
  suspend fun getAllQuestionsIncludingInactiveOnce(assessmentId: String): List<QuestionEntity>

  @Query("SELECT * FROM questions WHERE is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, question_id ASC")
  fun observeAllQuestions(): Flow<List<QuestionEntity>>

  @Query("SELECT * FROM questions ORDER BY sort_order ASC, question_id ASC")
  fun observeAllQuestionsIncludingDeprecated(): Flow<List<QuestionEntity>>

  @Query(
    """
    SELECT ao.* FROM answer_options ao
    INNER JOIN questions q ON q.question_id = ao.question_id
    WHERE q.assessment_id = :assessmentId
      AND q.is_active = 1 AND q.is_deprecated = 0
      AND ao.is_active = 1 AND ao.is_deprecated = 0
    ORDER BY q.sort_order ASC, ao.sort_order ASC, ao.option_id ASC
    """
  )
  fun observeOptionsForAssessment(assessmentId: String): Flow<List<AnswerOptionEntity>>

  @Query(
    """
    SELECT ao.* FROM answer_options ao
    INNER JOIN questions q ON q.question_id = ao.question_id
    WHERE q.assessment_id = :assessmentId
      AND q.is_active = 1 AND q.is_deprecated = 0
      AND ao.is_active = 1 AND ao.is_deprecated = 0
    ORDER BY q.sort_order ASC, ao.sort_order ASC, ao.option_id ASC
    """
  )
  suspend fun getOptionsForAssessmentOnce(assessmentId: String): List<AnswerOptionEntity>

  @Query(
    """
    SELECT ao.* FROM answer_options ao
    INNER JOIN questions q ON q.question_id = ao.question_id
    WHERE q.assessment_id = :assessmentId
    ORDER BY q.sort_order ASC, ao.sort_order ASC, ao.option_id ASC
    """
  )
  suspend fun getAllOptionsIncludingInactiveOnce(assessmentId: String): List<AnswerOptionEntity>

  @Query("SELECT * FROM answer_options WHERE is_active = 1 AND is_deprecated = 0 ORDER BY sort_order ASC, option_id ASC")
  fun observeAllAnswerOptions(): Flow<List<AnswerOptionEntity>>

  @Query("SELECT * FROM answer_options ORDER BY sort_order ASC, option_id ASC")
  fun observeAllAnswerOptionsIncludingDeprecated(): Flow<List<AnswerOptionEntity>>

  @Query("SELECT course_id FROM courses")
  suspend fun getAllCourseIdsOnce(): List<String>

  @Query("SELECT level_id FROM course_levels")
  suspend fun getAllLevelIdsOnce(): List<String>

  @Query("SELECT module_id FROM modules")
  suspend fun getAllModuleIdsOnce(): List<String>

  @Query("SELECT chapter_id FROM chapters")
  suspend fun getAllChapterIdsOnce(): List<String>

  @Query("SELECT lesson_id FROM lessons")
  suspend fun getAllLessonIdsOnce(): List<String>

  @Query("SELECT objective_id FROM learning_objectives")
  suspend fun getAllObjectiveIdsOnce(): List<String>

  @Query("SELECT content_id FROM lesson_contents")
  suspend fun getAllContentIdsOnce(): List<String>

  @Query("SELECT exercise_id FROM practical_exercises")
  suspend fun getAllExerciseIdsOnce(): List<String>

  @Query("SELECT assessment_id FROM assessments")
  suspend fun getAllAssessmentIdsOnce(): List<String>

  @Query("SELECT question_id FROM questions")
  suspend fun getAllQuestionIdsOnce(): List<String>

  @Query("SELECT option_id FROM answer_options")
  suspend fun getAllOptionIdsOnce(): List<String>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCoursesStrict(courses: List<CourseEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLevelsStrict(levels: List<CourseLevelEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertModulesStrict(modules: List<ModuleEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertChaptersStrict(chapters: List<ChapterEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLessonsStrict(lessons: List<LessonEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLearningObjectivesStrict(objectives: List<LearningObjectiveEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLessonContentsStrict(contents: List<LessonContentEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPracticalExercisesStrict(exercises: List<PracticalExerciseEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAssessmentsStrict(assessments: List<AssessmentEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertQuestionsStrict(questions: List<QuestionEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAnswerOptionsStrict(options: List<AnswerOptionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCourses(courses: List<CourseEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLevels(levels: List<CourseLevelEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertModules(modules: List<ModuleEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChapters(chapters: List<ChapterEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLessons(lessons: List<LessonEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLearningObjectives(objectives: List<LearningObjectiveEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertLessonContents(contents: List<LessonContentEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPracticalExercises(exercises: List<PracticalExerciseEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAssessments(assessments: List<AssessmentEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertQuestions(questions: List<QuestionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAnswerOptions(options: List<AnswerOptionEntity>)

  // Package-scoped snapshot queries for deterministic non-destructive diff & update
  @Query("SELECT * FROM courses WHERE package_id = :packageId ORDER BY sort_order ASC, course_id ASC")
  suspend fun getCoursesForPackageOnce(packageId: String): List<CourseEntity>

  @Query(
    """
    SELECT l.* FROM course_levels l
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY l.level_number ASC, l.sort_order ASC, l.level_id ASC
    """
  )
  suspend fun getLevelsForPackageOnce(packageId: String): List<CourseLevelEntity>

  @Query(
    """
    SELECT m.* FROM modules m
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY m.sort_order ASC, m.module_id ASC
    """
  )
  suspend fun getModulesForPackageOnce(packageId: String): List<ModuleEntity>

  @Query(
    """
    SELECT ch.* FROM chapters ch
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY ch.sort_order ASC, ch.chapter_id ASC
    """
  )
  suspend fun getChaptersForPackageOnce(packageId: String): List<ChapterEntity>

  @Query(
    """
    SELECT ls.* FROM lessons ls
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY ls.sort_order ASC, ls.lesson_id ASC
    """
  )
  suspend fun getLessonsForPackageOnce(packageId: String): List<LessonEntity>

  @Query(
    """
    SELECT o.* FROM learning_objectives o
    INNER JOIN lessons ls ON ls.lesson_id = o.lesson_id
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY o.sort_order ASC, o.objective_id ASC
    """
  )
  suspend fun getObjectivesForPackageOnce(packageId: String): List<LearningObjectiveEntity>

  @Query(
    """
    SELECT lc.* FROM lesson_contents lc
    INNER JOIN lessons ls ON ls.lesson_id = lc.lesson_id
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY lc.sort_order ASC, lc.content_id ASC
    """
  )
  suspend fun getLessonContentsForPackageOnce(packageId: String): List<LessonContentEntity>

  @Query(
    """
    SELECT pe.* FROM practical_exercises pe
    INNER JOIN lessons ls ON ls.lesson_id = pe.lesson_id
    INNER JOIN chapters ch ON ch.chapter_id = ls.chapter_id
    INNER JOIN modules m ON m.module_id = ch.module_id
    INNER JOIN course_levels l ON l.level_id = m.level_id
    INNER JOIN courses c ON c.course_id = l.course_id
    WHERE c.package_id = :packageId
    ORDER BY pe.sort_order ASC, pe.exercise_id ASC
    """
  )
  suspend fun getPracticalExercisesForPackageOnce(packageId: String): List<PracticalExerciseEntity>

  @Query(
    """
    SELECT a.* FROM assessments a
    INNER JOIN courses c ON c.course_id = a.course_id
    WHERE c.package_id = :packageId
    ORDER BY a.sort_order ASC, a.assessment_id ASC
    """
  )
  suspend fun getAssessmentsForPackageOnce(packageId: String): List<AssessmentEntity>

  @Query(
    """
    SELECT q.* FROM questions q
    INNER JOIN assessments a ON a.assessment_id = q.assessment_id
    INNER JOIN courses c ON c.course_id = a.course_id
    WHERE c.package_id = :packageId
    ORDER BY q.sort_order ASC, q.question_id ASC
    """
  )
  suspend fun getQuestionsForPackageOnce(packageId: String): List<QuestionEntity>

  @Query(
    """
    SELECT ao.* FROM answer_options ao
    INNER JOIN questions q ON q.question_id = ao.question_id
    INNER JOIN assessments a ON a.assessment_id = q.assessment_id
    INNER JOIN courses c ON c.course_id = a.course_id
    WHERE c.package_id = :packageId
    ORDER BY ao.sort_order ASC, ao.option_id ASC
    """
  )
  suspend fun getOptionsForPackageOnce(packageId: String): List<AnswerOptionEntity>

  // Non-destructive @Update methods (never triggers ON DELETE CASCADE)
  @Update
  suspend fun updateCourses(courses: List<CourseEntity>)

  @Update
  suspend fun updateLevels(levels: List<CourseLevelEntity>)

  @Update
  suspend fun updateModules(modules: List<ModuleEntity>)

  @Update
  suspend fun updateChapters(chapters: List<ChapterEntity>)

  @Update
  suspend fun updateLessons(lessons: List<LessonEntity>)

  @Update
  suspend fun updateLearningObjectives(objectives: List<LearningObjectiveEntity>)

  @Update
  suspend fun updateLessonContents(contents: List<LessonContentEntity>)

  @Update
  suspend fun updatePracticalExercises(exercises: List<PracticalExerciseEntity>)

  @Update
  suspend fun updateAssessments(assessments: List<AssessmentEntity>)

  @Update
  suspend fun updateQuestions(questions: List<QuestionEntity>)

  @Update
  suspend fun updateAnswerOptions(options: List<AnswerOptionEntity>)

  // Non-destructive deprecation updates (records stay in DB, child progress/notes/bookmarks/attempts preserved)
  @Query("UPDATE courses SET is_published = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE course_id IN (:ids)")
  suspend fun deprecateCourses(ids: List<String>, versionCode: Int)

  @Query("UPDATE course_levels SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE level_id IN (:ids)")
  suspend fun deprecateLevels(ids: List<String>, versionCode: Int)

  @Query("UPDATE modules SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE module_id IN (:ids)")
  suspend fun deprecateModules(ids: List<String>, versionCode: Int)

  @Query("UPDATE chapters SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE chapter_id IN (:ids)")
  suspend fun deprecateChapters(ids: List<String>, versionCode: Int)

  @Query("UPDATE lessons SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE lesson_id IN (:ids)")
  suspend fun deprecateLessons(ids: List<String>, versionCode: Int)

  @Query("UPDATE learning_objectives SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE objective_id IN (:ids)")
  suspend fun deprecateObjectives(ids: List<String>, versionCode: Int)

  @Query("UPDATE lesson_contents SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE content_id IN (:ids)")
  suspend fun deprecateLessonContents(ids: List<String>, versionCode: Int)

  @Query("UPDATE practical_exercises SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE exercise_id IN (:ids)")
  suspend fun deprecatePracticalExercises(ids: List<String>, versionCode: Int)

  @Query("UPDATE assessments SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE assessment_id IN (:ids)")
  suspend fun deprecateAssessments(ids: List<String>, versionCode: Int)

  @Query("UPDATE questions SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE question_id IN (:ids)")
  suspend fun deprecateQuestions(ids: List<String>, versionCode: Int)

  @Query("UPDATE answer_options SET is_active = 0, is_deprecated = 1, deprecated_version_code = :versionCode WHERE option_id IN (:ids)")
  suspend fun deprecateAnswerOptions(ids: List<String>, versionCode: Int)
}
