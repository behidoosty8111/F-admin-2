package com.example.domain.contentimport

import com.example.data.local.db.entity.AnswerOptionEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ChapterEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.LearningObjectiveEntity
import com.example.data.local.db.entity.LessonContentEntity
import com.example.data.local.db.entity.LessonEntity
import com.example.data.local.db.entity.ModuleEntity
import com.example.data.local.db.entity.PracticalExerciseEntity
import com.example.data.local.db.entity.QuestionEntity

object ContentPackageDiffEngine {

  fun computeDiff(
    packageId: String,
    previousVersionCode: Int,
    targetVersionCode: Int,
    existingSnapshot: ExistingPackageCurriculumSnapshot,
    existingDb: ExistingDatabaseImportContext,
    incomingCourses: List<CourseEntity>,
    incomingLevels: List<CourseLevelEntity>,
    incomingModules: List<ModuleEntity>,
    incomingChapters: List<ChapterEntity>,
    incomingLessons: List<LessonEntity>,
    incomingObjectives: List<LearningObjectiveEntity>,
    incomingContents: List<LessonContentEntity>,
    incomingExercises: List<PracticalExerciseEntity>,
    incomingAssessments: List<AssessmentEntity>,
    incomingQuestions: List<QuestionEntity>,
    incomingOptions: List<AnswerOptionEntity>,
  ): PackageDiffResult {
    val entries = mutableListOf<ContentDiffEntry>()
    val revisions = mutableListOf<ContentRevisionEntity>()

    val affectedAssessmentIds = mutableSetOf<String>()
    val assessmentContentChangedIds = mutableSetOf<String>()

    fun recordRevision(
      type: DiffEntityType,
      entityId: String,
      changeType: DiffChangeType,
      summary: String,
    ) {
      if (changeType == DiffChangeType.UNCHANGED) return
      revisions += ContentRevisionEntity(
        packageId = packageId,
        versionCode = targetVersionCode,
        previousVersionCode = previousVersionCode,
        entityType = type.storageKey,
        entityId = entityId,
        changeType = changeType.storageKey,
        summary = summary,
        recordedAt = 0L, // Stamped inside ContentPackageRepository transaction
      )
    }

    // Build sets of IDs owned by OTHER packages or OTHER entity tiers in the DB
    val allOtherPackageCourseIds = existingDb.existingCourseIds - existingSnapshot.courseIds
    val allOtherPackageLevelIds = existingDb.existingLevelIds - existingSnapshot.levelIds
    val allOtherPackageModuleIds = existingDb.existingModuleIds - existingSnapshot.moduleIds
    val allOtherPackageChapterIds = existingDb.existingChapterIds - existingSnapshot.chapterIds
    val allOtherPackageLessonIds = existingDb.existingLessonIds - existingSnapshot.lessonIds
    val allOtherPackageObjectiveIds = existingDb.existingObjectiveIds - existingSnapshot.objectiveIds
    val allOtherPackageContentIds = existingDb.existingContentIds - existingSnapshot.contentIds
    val allOtherPackageExerciseIds = existingDb.existingExerciseIds - existingSnapshot.exerciseIds
    val allOtherPackageAssessmentIds = existingDb.existingAssessmentIds - existingSnapshot.assessmentIds
    val allOtherPackageQuestionIds = existingDb.existingQuestionIds - existingSnapshot.questionIds
    val allOtherPackageOptionIds = existingDb.existingOptionIds - existingSnapshot.optionIds

    fun idsInOtherTiers(ownType: DiffEntityType): Set<String> {
      return buildSet {
        if (ownType != DiffEntityType.COURSE) addAll(existingDb.existingCourseIds)
        if (ownType != DiffEntityType.LEVEL) addAll(existingDb.existingLevelIds)
        if (ownType != DiffEntityType.MODULE) addAll(existingDb.existingModuleIds)
        if (ownType != DiffEntityType.CHAPTER) addAll(existingDb.existingChapterIds)
        if (ownType != DiffEntityType.LESSON) addAll(existingDb.existingLessonIds)
        if (ownType != DiffEntityType.OBJECTIVE) addAll(existingDb.existingObjectiveIds)
        if (ownType != DiffEntityType.CONTENT_BLOCK) addAll(existingDb.existingContentIds)
        if (ownType != DiffEntityType.EXERCISE) addAll(existingDb.existingExerciseIds)
        if (ownType != DiffEntityType.ASSESSMENT) addAll(existingDb.existingAssessmentIds)
        if (ownType != DiffEntityType.QUESTION) addAll(existingDb.existingQuestionIds)
        if (ownType != DiffEntityType.ANSWER_OPTION) addAll(existingDb.existingOptionIds)
      }
    }

    // 1. Courses
    val existingCourses = existingSnapshot.courses.associateBy { it.courseId }
    val insertCourses = mutableListOf<CourseEntity>()
    val updateCourses = mutableListOf<CourseEntity>()
    val deprecateCourseIds = mutableListOf<String>()
    val courseOtherTiers = idsInOtherTiers(DiffEntityType.COURSE)
    val incomingCourseIds = incomingCourses.mapTo(mutableSetOf()) { it.courseId }

    for (inc in incomingCourses) {
      val prev = existingCourses[inc.courseId]
      when {
        inc.courseId in allOtherPackageCourseIds || inc.courseId in courseOtherTiers -> {
          val msgEn = "Course ID '${inc.courseId}' collides with an existing record outside this package's course namespace."
          val msgFa = "شناسه دوره «${inc.courseId}» با یک رکورد موجود دیگر در پایگاه‌داده تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.COURSE, inc.courseId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.COURSE, inc.courseId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          val stamped = inc.copy(contentRevision = 1, isDeprecated = false, deprecatedVersionCode = null)
          insertCourses += stamped
          val msgEn = "Added course '${inc.title}'."
          val msgFa = "دوره «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.COURSE, inc.courseId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.COURSE, inc.courseId, DiffChangeType.NEW, msgEn)
        }
        !prev.isDeprecated && coursesEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.COURSE,
            inc.courseId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Course unchanged.",
            "دوره بدون تغییر باقی ماند.",
          )
        }
        else -> {
          val stamped = inc.copy(
            contentRevision = prev.contentRevision + 1,
            isDeprecated = false,
            deprecatedVersionCode = null,
          )
          updateCourses += stamped
          val msgEn = if (prev.isDeprecated) {
            "Restored and updated course '${inc.title}' (rev ${stamped.contentRevision})."
          } else {
            "Updated course '${inc.title}' metadata (rev ${stamped.contentRevision})."
          }
          val msgFa = if (prev.isDeprecated) {
            "دوره «${inc.titleFa.ifBlank { inc.title }}» بازیابی و به‌روزرسانی شد."
          } else {
            "مشخصات دوره «${inc.titleFa.ifBlank { inc.title }}» به‌روزرسانی شد."
          }
          entries += ContentDiffEntry(DiffEntityType.COURSE, inc.courseId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.COURSE, inc.courseId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.courses) {
      if (prev.courseId !in incomingCourseIds) {
        if (!prev.isDeprecated) {
          deprecateCourseIds += prev.courseId
          val msgEn = "Course '${prev.title}' omitted in v$targetVersionCode; safely deprecated with learner records preserved."
          val msgFa = "دوره «${prev.titleFa.ifBlank { prev.title }}» در نسخه جدید حذف و برای حفظ سوابق به‌صورت ایمن بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.COURSE, prev.courseId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.COURSE, prev.courseId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.COURSE,
            prev.courseId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Course remains archived from v${prev.deprecatedVersionCode ?: previousVersionCode}.",
            "دوره از نسخه قبلی در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 2. Levels
    val existingLevels = existingSnapshot.levels.associateBy { it.levelId }
    val insertLevels = mutableListOf<CourseLevelEntity>()
    val updateLevels = mutableListOf<CourseLevelEntity>()
    val deprecateLevelIds = mutableListOf<String>()
    val levelOtherTiers = idsInOtherTiers(DiffEntityType.LEVEL)
    val incomingLevelIds = incomingLevels.mapTo(mutableSetOf()) { it.levelId }

    for (inc in incomingLevels) {
      val prev = existingLevels[inc.levelId]
      when {
        inc.levelId in allOtherPackageLevelIds || inc.levelId in levelOtherTiers -> {
          val msgEn = "Level ID '${inc.levelId}' collides with an existing record outside this package's levels."
          val msgFa = "شناسه سطح «${inc.levelId}» با یک رکورد موجود در پایگاه‌داده تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          val stamped = inc.copy(contentRevision = 1, isDeprecated = false, deprecatedVersionCode = null)
          insertLevels += stamped
          val msgEn = "Added level '${inc.title}'."
          val msgFa = "سطح «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.NEW, msgEn)
        }
        !inc.isActive -> {
          if (prev.isDeprecated || !prev.isActive) {
            if (levelsEqualIgnoreActive(prev, inc)) {
              entries += ContentDiffEntry(
                DiffEntityType.LEVEL,
                inc.levelId,
                DiffChangeType.DEPRECATED,
                inc.title,
                inc.titleFa,
                "Level remains deprecated.",
                "سطح در وضعیت بایگانی باقی می‌ماند.",
                alreadyDeprecated = true,
              )
            } else {
              val stamped = inc.copy(
                isActive = false,
                contentRevision = prev.contentRevision + 1,
                isDeprecated = true,
                deprecatedVersionCode = prev.deprecatedVersionCode ?: targetVersionCode,
              )
              updateLevels += stamped
              entries += ContentDiffEntry(
                DiffEntityType.LEVEL,
                inc.levelId,
                DiffChangeType.DEPRECATED,
                inc.title,
                inc.titleFa,
                "Updated archived level '${inc.title}'.",
                "مشخصات سطح بایگانی‌شده «${inc.titleFa.ifBlank { inc.title }}» به‌روزرسانی شد.",
                alreadyDeprecated = true,
              )
            }
          } else {
            val stamped = inc.copy(
              isActive = false,
              contentRevision = prev.contentRevision + 1,
              isDeprecated = true,
              deprecatedVersionCode = targetVersionCode,
            )
            updateLevels += stamped
            val msgEn = "Level '${inc.title}' marked deprecated in v$targetVersionCode; progress preserved."
            val msgFa = "سطح «${inc.titleFa.ifBlank { inc.title }}» با حفظ پیشرفت کاربر بایگانی شد."
            entries += ContentDiffEntry(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.DEPRECATED, inc.title, inc.titleFa, msgEn, msgFa)
            recordRevision(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.DEPRECATED, msgEn)
          }
        }
        !prev.isDeprecated && prev.isActive && levelsEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.LEVEL,
            inc.levelId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Level unchanged.",
            "سطح بدون تغییر باقی ماند.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isDeprecated = false, deprecatedVersionCode = null)
          updateLevels += stamped
          val msgEn = "Updated level '${inc.title}' (rev ${stamped.contentRevision})."
          val msgFa = "سطح «${inc.titleFa.ifBlank { inc.title }}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LEVEL, inc.levelId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.levels) {
      if (prev.levelId !in incomingLevelIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateLevelIds += prev.levelId
          val msgEn = "Level '${prev.title}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "سطح «${prev.titleFa.ifBlank { prev.title }}» در نسخه جدید حذف و به صورت ایمن بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.LEVEL, prev.levelId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LEVEL, prev.levelId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.LEVEL,
            prev.levelId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Level remains archived.",
            "سطح در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 3. Modules
    val existingModules = existingSnapshot.modules.associateBy { it.moduleId }
    val insertModules = mutableListOf<ModuleEntity>()
    val updateModules = mutableListOf<ModuleEntity>()
    val deprecateModuleIds = mutableListOf<String>()
    val moduleOtherTiers = idsInOtherTiers(DiffEntityType.MODULE)
    val incomingModuleIds = incomingModules.mapTo(mutableSetOf()) { it.moduleId }

    for (inc in incomingModules) {
      val prev = existingModules[inc.moduleId]
      when {
        inc.moduleId in allOtherPackageModuleIds || inc.moduleId in moduleOtherTiers -> {
          val msgEn = "Module ID '${inc.moduleId}' collides with an existing record outside this package's modules."
          val msgFa = "شناسه ماژول «${inc.moduleId}» با یک رکورد موجود در پایگاه‌داده تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          val stamped = inc.copy(contentRevision = 1, isDeprecated = false, deprecatedVersionCode = null)
          insertModules += stamped
          val msgEn = "Added module '${inc.title}'."
          val msgFa = "ماژول «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.NEW, msgEn)
        }
        !inc.isActive -> {
          if (prev.isDeprecated || !prev.isActive) {
            if (!modulesEqualIgnoreActive(prev, inc)) {
              updateModules += inc.copy(
                isActive = false,
                contentRevision = prev.contentRevision + 1,
                isDeprecated = true,
                deprecatedVersionCode = prev.deprecatedVersionCode ?: targetVersionCode,
              )
            }
            entries += ContentDiffEntry(
              DiffEntityType.MODULE,
              inc.moduleId,
              DiffChangeType.DEPRECATED,
              inc.title,
              inc.titleFa,
              "Module remains deprecated.",
              "ماژول در وضعیت بایگانی باقی می‌ماند.",
              alreadyDeprecated = true,
            )
          } else {
            val stamped = inc.copy(
              isActive = false,
              contentRevision = prev.contentRevision + 1,
              isDeprecated = true,
              deprecatedVersionCode = targetVersionCode,
            )
            updateModules += stamped
            val msgEn = "Module '${inc.title}' marked deprecated in v$targetVersionCode."
            val msgFa = "ماژول «${inc.titleFa.ifBlank { inc.title }}» بایگانی شد."
            entries += ContentDiffEntry(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.DEPRECATED, inc.title, inc.titleFa, msgEn, msgFa)
            recordRevision(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.DEPRECATED, msgEn)
          }
        }
        !prev.isDeprecated && prev.isActive && modulesEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.MODULE,
            inc.moduleId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Module unchanged.",
            "ماژول بدون تغییر باقی ماند.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isDeprecated = false, deprecatedVersionCode = null)
          updateModules += stamped
          val msgEn = "Updated module '${inc.title}' (rev ${stamped.contentRevision})."
          val msgFa = "ماژول «${inc.titleFa.ifBlank { inc.title }}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.MODULE, inc.moduleId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.modules) {
      if (prev.moduleId !in incomingModuleIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateModuleIds += prev.moduleId
          val msgEn = "Module '${prev.title}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "ماژول «${prev.titleFa.ifBlank { prev.title }}» در نسخه جدید حذف و به صورت ایمن بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.MODULE, prev.moduleId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.MODULE, prev.moduleId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.MODULE,
            prev.moduleId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Module remains archived.",
            "ماژول در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 4. Chapters
    val existingChapters = existingSnapshot.chapters.associateBy { it.chapterId }
    val insertChapters = mutableListOf<ChapterEntity>()
    val updateChapters = mutableListOf<ChapterEntity>()
    val deprecateChapterIds = mutableListOf<String>()
    val chapterOtherTiers = idsInOtherTiers(DiffEntityType.CHAPTER)
    val incomingChapterIds = incomingChapters.mapTo(mutableSetOf()) { it.chapterId }

    for (inc in incomingChapters) {
      val prev = existingChapters[inc.chapterId]
      when {
        inc.chapterId in allOtherPackageChapterIds || inc.chapterId in chapterOtherTiers -> {
          val msgEn = "Chapter ID '${inc.chapterId}' collides with an existing record outside this package's chapters."
          val msgFa = "شناسه فصل «${inc.chapterId}» با یک رکورد موجود در پایگاه‌داده تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          val stamped = inc.copy(contentRevision = 1, isDeprecated = false, deprecatedVersionCode = null)
          insertChapters += stamped
          val msgEn = "Added chapter '${inc.title}'."
          val msgFa = "فصل «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.NEW, msgEn)
        }
        !inc.isActive -> {
          if (prev.isDeprecated || !prev.isActive) {
            if (!chaptersEqualIgnoreActive(prev, inc)) {
              updateChapters += inc.copy(
                isActive = false,
                contentRevision = prev.contentRevision + 1,
                isDeprecated = true,
                deprecatedVersionCode = prev.deprecatedVersionCode ?: targetVersionCode,
              )
            }
            entries += ContentDiffEntry(
              DiffEntityType.CHAPTER,
              inc.chapterId,
              DiffChangeType.DEPRECATED,
              inc.title,
              inc.titleFa,
              "Chapter remains deprecated.",
              "فصل در وضعیت بایگانی باقی می‌ماند.",
              alreadyDeprecated = true,
            )
          } else {
            val stamped = inc.copy(
              isActive = false,
              contentRevision = prev.contentRevision + 1,
              isDeprecated = true,
              deprecatedVersionCode = targetVersionCode,
            )
            updateChapters += stamped
            val msgEn = "Chapter '${inc.title}' marked deprecated in v$targetVersionCode."
            val msgFa = "فصل «${inc.titleFa.ifBlank { inc.title }}» بایگانی شد."
            entries += ContentDiffEntry(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.DEPRECATED, inc.title, inc.titleFa, msgEn, msgFa)
            recordRevision(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.DEPRECATED, msgEn)
          }
        }
        !prev.isDeprecated && prev.isActive && chaptersEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.CHAPTER,
            inc.chapterId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Chapter unchanged.",
            "فصل بدون تغییر باقی ماند.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isDeprecated = false, deprecatedVersionCode = null)
          updateChapters += stamped
          val msgEn = "Updated chapter '${inc.title}' (rev ${stamped.contentRevision})."
          val msgFa = "فصل «${inc.titleFa.ifBlank { inc.title }}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.CHAPTER, inc.chapterId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.chapters) {
      if (prev.chapterId !in incomingChapterIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateChapterIds += prev.chapterId
          val msgEn = "Chapter '${prev.title}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "فصل «${prev.titleFa.ifBlank { prev.title }}» در نسخه جدید حذف و به صورت ایمن بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.CHAPTER, prev.chapterId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.CHAPTER, prev.chapterId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.CHAPTER,
            prev.chapterId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Chapter remains archived.",
            "فصل در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 5. Lessons
    val existingLessons = existingSnapshot.lessons.associateBy { it.lessonId }
    val insertLessons = mutableListOf<LessonEntity>()
    val updateLessons = mutableListOf<LessonEntity>()
    val deprecateLessonIds = mutableListOf<String>()
    val lessonOtherTiers = idsInOtherTiers(DiffEntityType.LESSON)
    val incomingLessonIds = incomingLessons.mapTo(mutableSetOf()) { it.lessonId }

    for (inc in incomingLessons) {
      val prev = existingLessons[inc.lessonId]
      when {
        inc.lessonId in allOtherPackageLessonIds || inc.lessonId in lessonOtherTiers -> {
          val msgEn = "Lesson ID '${inc.lessonId}' collides with an existing record outside this package's lessons."
          val msgFa = "شناسه درس «${inc.lessonId}» با یک رکورد موجود در پایگاه‌داده تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          val stamped = inc.copy(contentRevision = 1, isDeprecated = false, deprecatedVersionCode = null)
          insertLessons += stamped
          val msgEn = "Added lesson '${inc.title}'."
          val msgFa = "درس «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.NEW, msgEn)
        }
        !inc.isActive -> {
          if (prev.isDeprecated || !prev.isActive) {
            if (!lessonsEqualIgnoreActive(prev, inc)) {
              updateLessons += inc.copy(
                isActive = false,
                contentRevision = prev.contentRevision + 1,
                isDeprecated = true,
                deprecatedVersionCode = prev.deprecatedVersionCode ?: targetVersionCode,
              )
            }
            entries += ContentDiffEntry(
              DiffEntityType.LESSON,
              inc.lessonId,
              DiffChangeType.DEPRECATED,
              inc.title,
              inc.titleFa,
              "Lesson remains archived.",
              "درس در وضعیت بایگانی باقی می‌ماند.",
              alreadyDeprecated = true,
            )
          } else {
            val stamped = inc.copy(
              isActive = false,
              contentRevision = prev.contentRevision + 1,
              isDeprecated = true,
              deprecatedVersionCode = targetVersionCode,
            )
            updateLessons += stamped
            val msgEn = "Lesson '${inc.title}' marked deprecated in v$targetVersionCode; progress, bookmarks, and notes preserved."
            val msgFa = "درس «${inc.titleFa.ifBlank { inc.title }}» با حفظ پیشرفت، نشانک‌ها و یادداشت‌ها بایگانی شد."
            entries += ContentDiffEntry(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.DEPRECATED, inc.title, inc.titleFa, msgEn, msgFa)
            recordRevision(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.DEPRECATED, msgEn)
          }
        }
        !prev.isDeprecated && prev.isActive && lessonsEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.LESSON,
            inc.lessonId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Lesson unchanged.",
            "درس بدون تغییر باقی ماند.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isDeprecated = false, deprecatedVersionCode = null)
          updateLessons += stamped
          val msgEn = if (prev.isDeprecated) {
            "Restored and updated lesson '${inc.title}' (rev ${stamped.contentRevision})."
          } else {
            "Updated lesson '${inc.title}' (rev ${stamped.contentRevision}); learner progress preserved."
          }
          val msgFa = "درس «${inc.titleFa.ifBlank { inc.title }}» با حفظ پیشرفت کاربر به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LESSON, inc.lessonId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.lessons) {
      if (prev.lessonId !in incomingLessonIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateLessonIds += prev.lessonId
          val msgEn = "Lesson '${prev.title}' omitted in v$targetVersionCode; archived safely so progress, bookmarks, and notes stay intact."
          val msgFa = "درس «${prev.titleFa.ifBlank { prev.title }}» در نسخه جدید حذف و برای حفظ پیشرفت، نشانک‌ها و یادداشت‌ها بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.LESSON, prev.lessonId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.LESSON, prev.lessonId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.LESSON,
            prev.lessonId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Lesson remains archived.",
            "درس در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 6. Learning Objectives
    val existingObjectives = existingSnapshot.objectives.associateBy { it.objectiveId }
    val insertObjectives = mutableListOf<LearningObjectiveEntity>()
    val updateObjectives = mutableListOf<LearningObjectiveEntity>()
    val deprecateObjectiveIds = mutableListOf<String>()
    val objectiveOtherTiers = idsInOtherTiers(DiffEntityType.OBJECTIVE)
    val incomingObjectiveIds = incomingObjectives.mapTo(mutableSetOf()) { it.objectiveId }

    for (inc in incomingObjectives) {
      val prev = existingObjectives[inc.objectiveId]
      when {
        inc.objectiveId in allOtherPackageObjectiveIds || inc.objectiveId in objectiveOtherTiers -> {
          val msgEn = "Objective ID '${inc.objectiveId}' collides with an existing record outside this package."
          val msgFa = "شناسه هدف «${inc.objectiveId}» با یک رکورد موجود تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.OBJECTIVE, inc.objectiveId, DiffChangeType.CONFLICT, inc.statement, inc.statementFa, msgEn, msgFa)
          recordRevision(DiffEntityType.OBJECTIVE, inc.objectiveId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          insertObjectives += inc.copy(contentRevision = 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          val msgEn = "Added learning objective '${inc.objectiveId}'."
          val msgFa = "هدف یادگیری «${inc.objectiveId}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.OBJECTIVE, inc.objectiveId, DiffChangeType.NEW, inc.statement, inc.statementFa, msgEn, msgFa)
          recordRevision(DiffEntityType.OBJECTIVE, inc.objectiveId, DiffChangeType.NEW, msgEn)
        }
        !prev.isDeprecated && prev.isActive && objectivesEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.OBJECTIVE,
            inc.objectiveId,
            DiffChangeType.UNCHANGED,
            inc.statement,
            inc.statementFa,
            "Objective unchanged.",
            "هدف یادگیری بدون تغییر است.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          updateObjectives += stamped
          val msgEn = "Updated learning objective '${inc.objectiveId}' (rev ${stamped.contentRevision})."
          val msgFa = "هدف یادگیری «${inc.objectiveId}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.OBJECTIVE, inc.objectiveId, DiffChangeType.MODIFIED, inc.statement, inc.statementFa, msgEn, msgFa)
          recordRevision(DiffEntityType.OBJECTIVE, inc.objectiveId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.objectives) {
      if (prev.objectiveId !in incomingObjectiveIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateObjectiveIds += prev.objectiveId
          val msgEn = "Objective '${prev.objectiveId}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "هدف یادگیری «${prev.objectiveId}» در نسخه جدید بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.OBJECTIVE, prev.objectiveId, DiffChangeType.REMOVED, prev.statement, prev.statementFa, msgEn, msgFa)
          recordRevision(DiffEntityType.OBJECTIVE, prev.objectiveId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.OBJECTIVE,
            prev.objectiveId,
            DiffChangeType.DEPRECATED,
            prev.statement,
            prev.statementFa,
            "Objective remains archived.",
            "هدف یادگیری در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 7. Lesson Content Blocks
    val existingContents = existingSnapshot.contents.associateBy { it.contentId }
    val insertContents = mutableListOf<LessonContentEntity>()
    val updateContents = mutableListOf<LessonContentEntity>()
    val deprecateContentIds = mutableListOf<String>()
    val contentOtherTiers = idsInOtherTiers(DiffEntityType.CONTENT_BLOCK)
    val incomingContentIds = incomingContents.mapTo(mutableSetOf()) { it.contentId }

    for (inc in incomingContents) {
      val prev = existingContents[inc.contentId]
      when {
        inc.contentId in allOtherPackageContentIds || inc.contentId in contentOtherTiers -> {
          val msgEn = "Content block ID '${inc.contentId}' collides with an existing record outside this package."
          val msgFa = "شناسه بلوک محتوای «${inc.contentId}» با یک رکورد موجود تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.CONTENT_BLOCK, inc.contentId, DiffChangeType.CONFLICT, inc.blockType, inc.blockType, msgEn, msgFa)
          recordRevision(DiffEntityType.CONTENT_BLOCK, inc.contentId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          insertContents += inc.copy(contentRevision = 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          val msgEn = "Added content block '${inc.contentId}' (${inc.blockType})."
          val msgFa = "بلوک محتوای «${inc.contentId}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.CONTENT_BLOCK, inc.contentId, DiffChangeType.NEW, inc.blockType, inc.blockType, msgEn, msgFa)
          recordRevision(DiffEntityType.CONTENT_BLOCK, inc.contentId, DiffChangeType.NEW, msgEn)
        }
        !prev.isDeprecated && prev.isActive && contentsEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.CONTENT_BLOCK,
            inc.contentId,
            DiffChangeType.UNCHANGED,
            inc.blockType,
            inc.blockType,
            "Content block unchanged.",
            "بلوک محتوا بدون تغییر است.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          updateContents += stamped
          val msgEn = "Updated content block '${inc.contentId}' (rev ${stamped.contentRevision})."
          val msgFa = "بلوک محتوای «${inc.contentId}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.CONTENT_BLOCK, inc.contentId, DiffChangeType.MODIFIED, inc.blockType, inc.blockType, msgEn, msgFa)
          recordRevision(DiffEntityType.CONTENT_BLOCK, inc.contentId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.contents) {
      if (prev.contentId !in incomingContentIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateContentIds += prev.contentId
          val msgEn = "Content block '${prev.contentId}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "بلوک محتوای «${prev.contentId}» در نسخه جدید بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.CONTENT_BLOCK, prev.contentId, DiffChangeType.REMOVED, prev.blockType, prev.blockType, msgEn, msgFa)
          recordRevision(DiffEntityType.CONTENT_BLOCK, prev.contentId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.CONTENT_BLOCK,
            prev.contentId,
            DiffChangeType.DEPRECATED,
            prev.blockType,
            prev.blockType,
            "Content block remains archived.",
            "بلوک محتوا در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 8. Practical Exercises
    val existingExercises = existingSnapshot.exercises.associateBy { it.exerciseId }
    val insertExercises = mutableListOf<PracticalExerciseEntity>()
    val updateExercises = mutableListOf<PracticalExerciseEntity>()
    val deprecateExerciseIds = mutableListOf<String>()
    val exerciseOtherTiers = idsInOtherTiers(DiffEntityType.EXERCISE)
    val incomingExerciseIds = incomingExercises.mapTo(mutableSetOf()) { it.exerciseId }

    for (inc in incomingExercises) {
      val prev = existingExercises[inc.exerciseId]
      when {
        inc.exerciseId in allOtherPackageExerciseIds || inc.exerciseId in exerciseOtherTiers -> {
          val msgEn = "Practical exercise ID '${inc.exerciseId}' collides with an existing record outside this package."
          val msgFa = "شناسه تمرین عملی «${inc.exerciseId}» با یک رکورد موجود تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.EXERCISE, inc.exerciseId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.EXERCISE, inc.exerciseId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          insertExercises += inc.copy(contentRevision = 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          val msgEn = "Added practical exercise '${inc.title}'."
          val msgFa = "تمرین عملی «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.EXERCISE, inc.exerciseId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.EXERCISE, inc.exerciseId, DiffChangeType.NEW, msgEn)
        }
        !prev.isDeprecated && prev.isActive && exercisesEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.EXERCISE,
            inc.exerciseId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Practical exercise unchanged.",
            "تمرین عملی بدون تغییر است.",
          )
        }
        else -> {
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          updateExercises += stamped
          val msgEn = "Updated practical exercise '${inc.title}' (rev ${stamped.contentRevision})."
          val msgFa = "تمرین عملی «${inc.titleFa.ifBlank { inc.title }}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.EXERCISE, inc.exerciseId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.EXERCISE, inc.exerciseId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.exercises) {
      if (prev.exerciseId !in incomingExerciseIds) {
        if (!prev.isDeprecated && prev.isActive) {
          deprecateExerciseIds += prev.exerciseId
          val msgEn = "Practical exercise '${prev.title}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "تمرین عملی «${prev.titleFa.ifBlank { prev.title }}» بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.EXERCISE, prev.exerciseId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.EXERCISE, prev.exerciseId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.EXERCISE,
            prev.exerciseId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Practical exercise remains archived.",
            "تمرین عملی در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 9. Assessments
    val existingAssessments = existingSnapshot.assessments.associateBy { it.assessmentId }
    val insertAssessments = mutableListOf<AssessmentEntity>()
    val updateAssessments = mutableListOf<AssessmentEntity>()
    val deprecateAssessmentIds = mutableListOf<String>()
    val assessmentOtherTiers = idsInOtherTiers(DiffEntityType.ASSESSMENT)
    val incomingAssessmentIds = incomingAssessments.mapTo(mutableSetOf()) { it.assessmentId }

    for (inc in incomingAssessments) {
      val prev = existingAssessments[inc.assessmentId]
      val hasUnsafeBindingChange = prev != null && (
        prev.assessmentType != inc.assessmentType ||
          prev.lessonId != inc.lessonId ||
          prev.chapterId != inc.chapterId ||
          prev.courseId != inc.courseId
        )
      when {
        inc.assessmentId in allOtherPackageAssessmentIds || inc.assessmentId in assessmentOtherTiers -> {
          val msgEn = "Assessment ID '${inc.assessmentId}' collides with an existing record outside this package."
          val msgFa = "شناسه آزمون «${inc.assessmentId}» با یک رکورد موجود تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.CONFLICT, msgEn)
        }
        hasUnsafeBindingChange -> {
          val msgEn = "Assessment '${inc.assessmentId}' cannot change its type or curriculum parent binding safely without breaking attempt history."
          val msgFa = "تغییر نوع یا اتصال درسی/فصلی آزمون «${inc.assessmentId}» به دلیل حفظ سوابق آزمون‌های قبلی مجاز نیست."
          entries += ContentDiffEntry(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.CONFLICT, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          insertAssessments += inc.copy(contentRevision = 1, isDeprecated = false, deprecatedVersionCode = null)
          val msgEn = "Added assessment '${inc.title}'."
          val msgFa = "آزمون «${inc.titleFa.ifBlank { inc.title }}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.NEW, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.NEW, msgEn)
        }
        !inc.isActive -> {
          affectedAssessmentIds += inc.assessmentId
          assessmentContentChangedIds += inc.assessmentId
          if (prev.isDeprecated || !prev.isActive) {
            if (!assessmentsEqualIgnoreActive(prev, inc)) {
              updateAssessments += inc.copy(
                isActive = false,
                contentRevision = prev.contentRevision + 1,
                isDeprecated = true,
                deprecatedVersionCode = prev.deprecatedVersionCode ?: targetVersionCode,
              )
            }
            entries += ContentDiffEntry(
              DiffEntityType.ASSESSMENT,
              inc.assessmentId,
              DiffChangeType.DEPRECATED,
              inc.title,
              inc.titleFa,
              "Assessment remains archived.",
              "آزمون در وضعیت بایگانی باقی می‌ماند.",
              alreadyDeprecated = true,
            )
          } else {
            val stamped = inc.copy(
              isActive = false,
              contentRevision = prev.contentRevision + 1,
              isDeprecated = true,
              deprecatedVersionCode = targetVersionCode,
            )
            updateAssessments += stamped
            val msgEn = "Assessment '${inc.title}' deprecated in v$targetVersionCode; historical attempts and snapshots preserved."
            val msgFa = "آزمون «${inc.titleFa.ifBlank { inc.title }}» با حفظ تاریخچه کامل آزمون‌ها بایگانی شد."
            entries += ContentDiffEntry(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.DEPRECATED, inc.title, inc.titleFa, msgEn, msgFa)
            recordRevision(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.DEPRECATED, msgEn)
          }
        }
        !prev.isDeprecated && prev.isActive && assessmentsEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.ASSESSMENT,
            inc.assessmentId,
            DiffChangeType.UNCHANGED,
            inc.title,
            inc.titleFa,
            "Assessment metadata unchanged.",
            "مشخصات آزمون بدون تغییر است.",
          )
        }
        else -> {
          affectedAssessmentIds += inc.assessmentId
          if (prev.assessmentVersion != inc.assessmentVersion || prev.feedbackMode != inc.feedbackMode ||
            prev.passingScorePercent != inc.passingScorePercent ||
            prev.isPassingThresholdApproved != inc.isPassingThresholdApproved
          ) {
            assessmentContentChangedIds += inc.assessmentId
          }
          val resolvedVersion = if (inc.assessmentVersion <= prev.assessmentVersion) {
            prev.assessmentVersion + 1
          } else {
            inc.assessmentVersion
          }
          val stamped = inc.copy(
            assessmentVersion = resolvedVersion,
            contentRevision = prev.contentRevision + 1,
            isDeprecated = false,
            deprecatedVersionCode = null,
          )
          updateAssessments += stamped
          val msgEn = "Updated assessment '${inc.title}' (v${stamped.assessmentVersion}, historical attempts preserved)."
          val msgFa = "آزمون «${inc.titleFa.ifBlank { inc.title }}» به نسخه ${stamped.assessmentVersion} به‌روزرسانی شد (سوابق قبلی دست‌نخورده است)."
          entries += ContentDiffEntry(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.MODIFIED, inc.title, inc.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ASSESSMENT, inc.assessmentId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.assessments) {
      if (prev.assessmentId !in incomingAssessmentIds) {
        affectedAssessmentIds += prev.assessmentId
        assessmentContentChangedIds += prev.assessmentId
        if (!prev.isDeprecated && prev.isActive) {
          deprecateAssessmentIds += prev.assessmentId
          val msgEn = "Assessment '${prev.title}' omitted in v$targetVersionCode; safely deprecated while preserving past attempts."
          val msgFa = "آزمون «${prev.titleFa.ifBlank { prev.title }}» در نسخه جدید حذف و با حفظ سوابق قبلی بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.ASSESSMENT, prev.assessmentId, DiffChangeType.REMOVED, prev.title, prev.titleFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ASSESSMENT, prev.assessmentId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.ASSESSMENT,
            prev.assessmentId,
            DiffChangeType.DEPRECATED,
            prev.title,
            prev.titleFa,
            "Assessment remains archived.",
            "آزمون در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 10. Questions
    val existingQuestions = existingSnapshot.questions.associateBy { it.questionId }
    val insertQuestions = mutableListOf<QuestionEntity>()
    val updateQuestions = mutableListOf<QuestionEntity>()
    val deprecateQuestionIds = mutableListOf<String>()
    val questionOtherTiers = idsInOtherTiers(DiffEntityType.QUESTION)
    val incomingQuestionIds = incomingQuestions.mapTo(mutableSetOf()) { it.questionId }
    val questionAssessmentLookup = mutableMapOf<String, String>().apply {
      existingSnapshot.questions.forEach { put(it.questionId, it.assessmentId) }
      incomingQuestions.forEach { putIfAbsent(it.questionId, it.assessmentId) }
    }

    for (inc in incomingQuestions) {
      val prev = existingQuestions[inc.questionId]
      when {
        inc.questionId in allOtherPackageQuestionIds || inc.questionId in questionOtherTiers -> {
          val msgEn = "Question ID '${inc.questionId}' collides with an existing record outside this package."
          val msgFa = "شناسه سوال «${inc.questionId}» با یک رکورد موجود تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.CONFLICT, inc.prompt, inc.promptFa, msgEn, msgFa)
          recordRevision(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.CONFLICT, msgEn)
        }
        prev != null && prev.assessmentId != inc.assessmentId -> {
          val msgEn = "Question '${inc.questionId}' cannot move from assessment '${prev.assessmentId}' to '${inc.assessmentId}'."
          val msgFa = "انتقال سوال «${inc.questionId}» بین آزمون‌های مختلف مجاز نیست."
          entries += ContentDiffEntry(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.CONFLICT, inc.prompt, inc.promptFa, msgEn, msgFa)
          recordRevision(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          if (inc.assessmentId in existingAssessments) {
            affectedAssessmentIds += inc.assessmentId
            assessmentContentChangedIds += inc.assessmentId
          }
          insertQuestions += inc.copy(contentRevision = 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          val msgEn = "Added question '${inc.questionId}'."
          val msgFa = "سوال «${inc.questionId}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.NEW, inc.prompt, inc.promptFa, msgEn, msgFa)
          recordRevision(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.NEW, msgEn)
        }
        !prev.isDeprecated && prev.isActive && questionsEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.QUESTION,
            inc.questionId,
            DiffChangeType.UNCHANGED,
            inc.prompt,
            inc.promptFa,
            "Question unchanged.",
            "سوال بدون تغییر است.",
          )
        }
        else -> {
          affectedAssessmentIds += inc.assessmentId
          assessmentContentChangedIds += inc.assessmentId
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          updateQuestions += stamped
          val msgEn = "Updated question '${inc.questionId}' (rev ${stamped.contentRevision})."
          val msgFa = "سوال «${inc.questionId}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.MODIFIED, inc.prompt, inc.promptFa, msgEn, msgFa)
          recordRevision(DiffEntityType.QUESTION, inc.questionId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.questions) {
      if (prev.questionId !in incomingQuestionIds) {
        affectedAssessmentIds += prev.assessmentId
        assessmentContentChangedIds += prev.assessmentId
        if (!prev.isDeprecated && prev.isActive) {
          deprecateQuestionIds += prev.questionId
          val msgEn = "Question '${prev.questionId}' omitted in v$targetVersionCode; safely deprecated while preserving attempt snapshots."
          val msgFa = "سوال «${prev.questionId}» با حفظ تاریخچه آزمون‌های قبلی بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.QUESTION, prev.questionId, DiffChangeType.REMOVED, prev.prompt, prev.promptFa, msgEn, msgFa)
          recordRevision(DiffEntityType.QUESTION, prev.questionId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.QUESTION,
            prev.questionId,
            DiffChangeType.DEPRECATED,
            prev.prompt,
            prev.promptFa,
            "Question remains archived.",
            "سوال در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // 11. Answer Options
    val existingOptions = existingSnapshot.options.associateBy { it.optionId }
    val insertOptions = mutableListOf<AnswerOptionEntity>()
    val updateOptions = mutableListOf<AnswerOptionEntity>()
    val deprecateOptionIds = mutableListOf<String>()
    val optionOtherTiers = idsInOtherTiers(DiffEntityType.ANSWER_OPTION)
    val incomingOptionIds = incomingOptions.mapTo(mutableSetOf()) { it.optionId }

    for (inc in incomingOptions) {
      val prev = existingOptions[inc.optionId]
      val parentAssessmentId = questionAssessmentLookup[inc.questionId]
      when {
        inc.optionId in allOtherPackageOptionIds || inc.optionId in optionOtherTiers -> {
          val msgEn = "Answer option ID '${inc.optionId}' collides with an existing record outside this package."
          val msgFa = "شناسه گزینه «${inc.optionId}» با یک رکورد موجود تداخل دارد."
          entries += ContentDiffEntry(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.CONFLICT, inc.label, inc.labelFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.CONFLICT, msgEn)
        }
        prev != null && prev.questionId != inc.questionId -> {
          val msgEn = "Answer option '${inc.optionId}' cannot move from question '${prev.questionId}' to '${inc.questionId}'."
          val msgFa = "انتقال گزینه «${inc.optionId}» به سوال دیگر مجاز نیست."
          entries += ContentDiffEntry(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.CONFLICT, inc.label, inc.labelFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.CONFLICT, msgEn)
        }
        prev == null -> {
          if (parentAssessmentId != null && parentAssessmentId in existingAssessments) {
            affectedAssessmentIds += parentAssessmentId
            assessmentContentChangedIds += parentAssessmentId
          }
          insertOptions += inc.copy(contentRevision = 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          val msgEn = "Added answer option '${inc.optionId}'."
          val msgFa = "گزینه «${inc.optionId}» اضافه شد."
          entries += ContentDiffEntry(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.NEW, inc.label, inc.labelFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.NEW, msgEn)
        }
        !prev.isDeprecated && prev.isActive && optionsEqual(prev, inc) -> {
          entries += ContentDiffEntry(
            DiffEntityType.ANSWER_OPTION,
            inc.optionId,
            DiffChangeType.UNCHANGED,
            inc.label,
            inc.labelFa,
            "Answer option unchanged.",
            "گزینه بدون تغییر است.",
          )
        }
        else -> {
          if (parentAssessmentId != null) {
            affectedAssessmentIds += parentAssessmentId
            assessmentContentChangedIds += parentAssessmentId
          }
          val stamped = inc.copy(contentRevision = prev.contentRevision + 1, isActive = true, isDeprecated = false, deprecatedVersionCode = null)
          updateOptions += stamped
          val msgEn = "Updated answer option '${inc.optionId}' (rev ${stamped.contentRevision})."
          val msgFa = "گزینه «${inc.optionId}» به‌روزرسانی شد."
          entries += ContentDiffEntry(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.MODIFIED, inc.label, inc.labelFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ANSWER_OPTION, inc.optionId, DiffChangeType.MODIFIED, msgEn)
        }
      }
    }
    for (prev in existingSnapshot.options) {
      if (prev.optionId !in incomingOptionIds) {
        val parentAssessmentId = questionAssessmentLookup[prev.questionId]
        if (parentAssessmentId != null) {
          affectedAssessmentIds += parentAssessmentId
          assessmentContentChangedIds += parentAssessmentId
        }
        if (!prev.isDeprecated && prev.isActive) {
          deprecateOptionIds += prev.optionId
          val msgEn = "Answer option '${prev.optionId}' omitted in v$targetVersionCode; safely deprecated."
          val msgFa = "گزینه «${prev.optionId}» در نسخه جدید بایگانی شد."
          entries += ContentDiffEntry(DiffEntityType.ANSWER_OPTION, prev.optionId, DiffChangeType.REMOVED, prev.label, prev.labelFa, msgEn, msgFa)
          recordRevision(DiffEntityType.ANSWER_OPTION, prev.optionId, DiffChangeType.REMOVED, msgEn)
        } else {
          entries += ContentDiffEntry(
            DiffEntityType.ANSWER_OPTION,
            prev.optionId,
            DiffChangeType.DEPRECATED,
            prev.label,
            prev.labelFa,
            "Answer option remains archived.",
            "گزینه در وضعیت بایگانی باقی می‌ماند.",
            alreadyDeprecated = true,
          )
        }
      }
    }

    // Also bump assessmentVersion on unchanged parent assessments if any of their questions/options changed,
    // so AssessmentRepository.isSessionCompatible and audit logs accurately reflect the content change.
    val alreadyMutatedAssessments = (insertAssessments.map { it.assessmentId } +
      updateAssessments.map { it.assessmentId } +
      deprecateAssessmentIds).toSet()
    for (changedAssessmentId in assessmentContentChangedIds) {
      if (changedAssessmentId !in alreadyMutatedAssessments) {
        val existingAsmt = existingAssessments[changedAssessmentId]
        if (existingAsmt != null && existingAsmt.isActive && !existingAsmt.isDeprecated) {
          updateAssessments += existingAsmt.copy(
            assessmentVersion = existingAsmt.assessmentVersion + 1,
            contentRevision = existingAsmt.contentRevision + 1,
          )
        }
      }
    }

    val sortedEntries = entries.sortedWith(
      compareBy<ContentDiffEntry>(
        { it.changeType.sortRank },
        { it.entityType.tierOrder },
        { it.entityId },
      )
    )

    val newCount = sortedEntries.count { it.changeType == DiffChangeType.NEW }
    val modifiedCount = sortedEntries.count { it.changeType == DiffChangeType.MODIFIED }
    val unchangedCount = sortedEntries.count { it.changeType == DiffChangeType.UNCHANGED }
    val removedCount = sortedEntries.count { it.changeType == DiffChangeType.REMOVED }
    val deprecatedEntriesCount = sortedEntries.count { it.changeType == DiffChangeType.DEPRECATED }
    val newlyExplicitlyDeprecatedCount = sortedEntries.count {
      it.changeType == DiffChangeType.DEPRECATED && !it.alreadyDeprecated
    }
    val conflictCount = sortedEntries.count { it.changeType == DiffChangeType.CONFLICT }

    val mutationPlan = PackageUpdateMutationPlan(
      insertCourses = insertCourses,
      updateCourses = updateCourses,
      deprecateCourseIds = deprecateCourseIds,
      insertLevels = insertLevels,
      updateLevels = updateLevels,
      deprecateLevelIds = deprecateLevelIds,
      insertModules = insertModules,
      updateModules = updateModules,
      deprecateModuleIds = deprecateModuleIds,
      insertChapters = insertChapters,
      updateChapters = updateChapters,
      deprecateChapterIds = deprecateChapterIds,
      insertLessons = insertLessons,
      updateLessons = updateLessons,
      deprecateLessonIds = deprecateLessonIds,
      insertObjectives = insertObjectives,
      updateObjectives = updateObjectives,
      deprecateObjectiveIds = deprecateObjectiveIds,
      insertContents = insertContents,
      updateContents = updateContents,
      deprecateContentIds = deprecateContentIds,
      insertExercises = insertExercises,
      updateExercises = updateExercises,
      deprecateExerciseIds = deprecateExerciseIds,
      insertAssessments = insertAssessments,
      updateAssessments = updateAssessments,
      deprecateAssessmentIds = deprecateAssessmentIds,
      insertQuestions = insertQuestions,
      updateQuestions = updateQuestions,
      deprecateQuestionIds = deprecateQuestionIds,
      insertOptions = insertOptions,
      updateOptions = updateOptions,
      deprecateOptionIds = deprecateOptionIds,
      affectedAssessmentIds = affectedAssessmentIds,
      assessmentQuestionsOrOptionsChangedIds = assessmentContentChangedIds,
      revisions = revisions.sortedWith(compareBy({ it.entityType }, { it.entityId })),
    )

    return PackageDiffResult(
      entries = sortedEntries,
      newCount = newCount,
      modifiedCount = modifiedCount,
      unchangedCount = unchangedCount,
      removedCount = removedCount,
      deprecatedCount = deprecatedEntriesCount,
      newlyDeprecatedCount = removedCount + newlyExplicitlyDeprecatedCount,
      conflictCount = conflictCount,
      mutationPlan = mutationPlan,
    )
  }

  private fun coursesEqual(a: CourseEntity, b: CourseEntity): Boolean =
    a.packageId == b.packageId &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.subtitle == b.subtitle &&
      a.subtitleFa == b.subtitleFa &&
      a.targetAccountTypes == b.targetAccountTypes &&
      a.iconKey == b.iconKey &&
      a.sortOrder == b.sortOrder &&
      a.isPublished == b.isPublished

  private fun levelsEqual(a: CourseLevelEntity, b: CourseLevelEntity): Boolean =
    a.isActive == b.isActive && levelsEqualIgnoreActive(a, b)

  private fun levelsEqualIgnoreActive(a: CourseLevelEntity, b: CourseLevelEntity): Boolean =
    a.courseId == b.courseId &&
      a.levelNumber == b.levelNumber &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.description == b.description &&
      a.descriptionFa == b.descriptionFa &&
      a.sortOrder == b.sortOrder

  private fun modulesEqual(a: ModuleEntity, b: ModuleEntity): Boolean =
    a.isActive == b.isActive && modulesEqualIgnoreActive(a, b)

  private fun modulesEqualIgnoreActive(a: ModuleEntity, b: ModuleEntity): Boolean =
    a.levelId == b.levelId &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.summary == b.summary &&
      a.summaryFa == b.summaryFa &&
      a.sortOrder == b.sortOrder

  private fun chaptersEqual(a: ChapterEntity, b: ChapterEntity): Boolean =
    a.isActive == b.isActive && chaptersEqualIgnoreActive(a, b)

  private fun chaptersEqualIgnoreActive(a: ChapterEntity, b: ChapterEntity): Boolean =
    a.moduleId == b.moduleId &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.summary == b.summary &&
      a.summaryFa == b.summaryFa &&
      a.sortOrder == b.sortOrder

  private fun lessonsEqual(a: LessonEntity, b: LessonEntity): Boolean =
    a.isActive == b.isActive && lessonsEqualIgnoreActive(a, b)

  private fun lessonsEqualIgnoreActive(a: LessonEntity, b: LessonEntity): Boolean =
    a.chapterId == b.chapterId &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.summary == b.summary &&
      a.summaryFa == b.summaryFa &&
      a.estimatedMinutes == b.estimatedMinutes &&
      a.difficulty == b.difficulty &&
      a.sortOrder == b.sortOrder

  private fun objectivesEqual(a: LearningObjectiveEntity, b: LearningObjectiveEntity): Boolean =
    a.lessonId == b.lessonId &&
      a.statement == b.statement &&
      a.statementFa == b.statementFa &&
      a.sortOrder == b.sortOrder

  private fun contentsEqual(a: LessonContentEntity, b: LessonContentEntity): Boolean =
    a.lessonId == b.lessonId &&
      a.blockType == b.blockType &&
      a.bodyText == b.bodyText &&
      a.bodyTextFa == b.bodyTextFa &&
      a.metadataJson == b.metadataJson &&
      a.sortOrder == b.sortOrder

  private fun exercisesEqual(a: PracticalExerciseEntity, b: PracticalExerciseEntity): Boolean =
    a.lessonId == b.lessonId &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.instructions == b.instructions &&
      a.instructionsFa == b.instructionsFa &&
      a.checklistJson == b.checklistJson &&
      a.sortOrder == b.sortOrder

  private fun assessmentsEqual(a: AssessmentEntity, b: AssessmentEntity): Boolean =
    a.isActive == b.isActive && assessmentsEqualIgnoreActive(a, b)

  private fun assessmentsEqualIgnoreActive(a: AssessmentEntity, b: AssessmentEntity): Boolean =
    a.courseId == b.courseId &&
      a.levelId == b.levelId &&
      a.chapterId == b.chapterId &&
      a.lessonId == b.lessonId &&
      a.assessmentType == b.assessmentType &&
      a.title == b.title &&
      a.titleFa == b.titleFa &&
      a.description == b.description &&
      a.descriptionFa == b.descriptionFa &&
      a.feedbackMode == b.feedbackMode &&
      a.allowQuestionRandomization == b.allowQuestionRandomization &&
      a.passingScorePercent == b.passingScorePercent &&
      a.isPassingThresholdApproved == b.isPassingThresholdApproved &&
      a.assessmentVersion == b.assessmentVersion &&
      a.timeLimitMinutes == b.timeLimitMinutes &&
      a.sortOrder == b.sortOrder

  private fun questionsEqual(a: QuestionEntity, b: QuestionEntity): Boolean =
    a.assessmentId == b.assessmentId &&
      a.prompt == b.prompt &&
      a.promptFa == b.promptFa &&
      a.scenarioText == b.scenarioText &&
      a.scenarioTextFa == b.scenarioTextFa &&
      a.questionType == b.questionType &&
      a.difficulty == b.difficulty &&
      a.explanation == b.explanation &&
      a.explanationFa == b.explanationFa &&
      a.points == b.points &&
      a.sortOrder == b.sortOrder

  private fun optionsEqual(a: AnswerOptionEntity, b: AnswerOptionEntity): Boolean =
    a.questionId == b.questionId &&
      a.label == b.label &&
      a.labelFa == b.labelFa &&
      a.isCorrect == b.isCorrect &&
      a.sortOrder == b.sortOrder
}
