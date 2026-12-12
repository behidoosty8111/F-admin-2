package com.example.domain.contentimport

import com.example.core.localization.AppLanguage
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
import com.example.domain.assessment.AssessmentCurriculumLinkContext
import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.assessment.AssessmentType
import com.example.domain.assessment.AssessmentValidator
import com.example.domain.lesson.LessonContentBlockParser
import com.example.domain.lesson.ParsedLessonBlock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

class ContentPackageValidator(
  private val appVersionCode: Int = ContentPackageContract.SUPPORTED_APP_VERSION_CODE,
  private val supportedSchemaVersion: Int = ContentPackageContract.SUPPORTED_SCHEMA_VERSION,
  private val supportedSchemaVersions: Set<Int> = if (
    supportedSchemaVersion == ContentPackageContract.SUPPORTED_SCHEMA_VERSION
  ) {
    ContentPackageContract.SUPPORTED_SCHEMA_VERSIONS
  } else {
    setOf(supportedSchemaVersion)
  },
) {

  private val strictJson = Json {
    ignoreUnknownKeys = false
    isLenient = false
    coerceInputValues = false
  }

  private val metadataJsonEncoder = Json {
    encodeDefaults = false
  }

  fun validateRawJson(
    rawJson: String,
    fileMetadata: SafSelectedFileMetadata?,
    existingDb: ExistingDatabaseImportContext,
    nowMillis: Long = System.currentTimeMillis(),
  ): PackageValidationReport {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) {
      return invalidParseReport(
        fileMetadata = fileMetadata,
        code = "EMPTY_JSON",
        messageEn = "JSON content is empty.",
        messageFa = "محتوای JSON خالی است.",
      )
    }

    val dto = try {
      strictJson.decodeFromString(ContentPackageDto.serializer(), trimmed)
    } catch (e: SerializationException) {
      return invalidParseReport(
        fileMetadata = fileMetadata,
        code = "MALFORMED_JSON",
        messageEn = "JSON package failed strict schema parsing: ${e.message?.take(240) ?: "Invalid JSON structure"}.",
        messageFa = "ساختار JSON با قرارداد رسمی بسته آموزشی سازگار نیست یا دارای خطای نحوی است.",
      )
    } catch (e: IllegalArgumentException) {
      return invalidParseReport(
        fileMetadata = fileMetadata,
        code = "MALFORMED_JSON",
        messageEn = "Invalid JSON payload: ${e.message?.take(240) ?: "Parse error"}.",
        messageFa = "خواندن فایل JSON با خطا مواجه شد.",
      )
    }

    val fallbackChecksum = fileMetadata?.sha256Checksum?.takeIf { it.isNotBlank() }
      ?: AndroidSafJsonFileReader.sha256Hex(rawJson.toByteArray(Charsets.UTF_8))

    return validateParsedPackage(
      dto = dto,
      fileMetadata = fileMetadata,
      existingDb = existingDb,
      nowMillis = nowMillis,
      fallbackChecksumSha256 = fallbackChecksum,
    )
  }

  fun validateParsedPackage(
    dto: ContentPackageDto,
    fileMetadata: SafSelectedFileMetadata?,
    existingDb: ExistingDatabaseImportContext,
    nowMillis: Long = System.currentTimeMillis(),
    fallbackChecksumSha256: String = "",
    preDiagnostics: List<ImportValidationDiagnostic> = emptyList(),
    stagedAssets: List<StagedPackageAsset> = emptyList(),
    sourceFormat: String = fileMetadata?.sourceFormat ?: ContentPackageContract.FORMAT_SINGLE_JSON,
    sourcePackageType: String? = null,
  ): PackageValidationReport {
    val diagnostics = mutableListOf<ImportValidationDiagnostic>().apply {
      addAll(preDiagnostics)
    }

    val pkgId = dto.packageId.trim()
    val pkgKey = dto.packageKey.trim()
    val versionName = dto.versionName.trim()
    val pkgTitleEn = dto.title.trim()
    val pkgTitleFa = dto.titleFa.trim()
    val pkgDescEn = dto.description.trim()
    val pkgDescFa = dto.descriptionFa.trim()
    val isPersianOnlyContent = dto.schemaVersion >= ZipPackageContract.SCHEMA_VERSION_2

    if (dto.schemaVersion !in supportedSchemaVersions) {
      diagnostics += error(
        code = "UNSUPPORTED_SCHEMA_VERSION",
        path = "schemaVersion",
        messageEn = "Unsupported package schemaVersion=${dto.schemaVersion}. Expected schemaVersion in ${supportedSchemaVersions.sorted()}.",
        messageFa = "نسخه ساختار بسته (${dto.schemaVersion}) پشتیبانی نمی‌شود.",
      )
    }

    if (!isValidIdentifier(pkgId)) {
      diagnostics += error(
        code = "INVALID_PACKAGE_ID",
        path = "packageId",
        messageEn = "packageId '$pkgId' is empty or contains invalid identifier characters.",
        messageFa = "شناسه بسته (packageId) خالی یا نامعتبر است.",
      )
    }

    if (!isValidIdentifier(pkgKey)) {
      diagnostics += error(
        code = "INVALID_PACKAGE_KEY",
        path = "packageKey",
        messageEn = "packageKey '$pkgKey' is empty or contains invalid identifier characters.",
        messageFa = "کلید بسته (packageKey) خالی یا نامعتبر است.",
      )
    }

    if (dto.versionCode < 1) {
      diagnostics += error(
        code = "INVALID_PACKAGE_VERSION",
        path = "versionCode",
        messageEn = "versionCode must be >= 1 (found ${dto.versionCode}).",
        messageFa = "کد نسخه بسته باید حداقل ۱ باشد.",
      )
    }

    if (versionName.isEmpty()) {
      diagnostics += error(
        code = "MISSING_VERSION_NAME",
        path = "versionName",
        messageEn = "versionName must not be blank.",
        messageFa = "نام نسخه بسته نمی‌تواند خالی باشد.",
      )
    }

    if (dto.minSupportedAppVersion < 1) {
      diagnostics += error(
        code = "INVALID_MIN_APP_VERSION",
        path = "minSupportedAppVersion",
        messageEn = "minSupportedAppVersion must be >= 1.",
        messageFa = "حداقل نسخه پشتیبانی‌شده اپلیکیشن باید حداقل ۱ باشد.",
      )
    } else if (dto.minSupportedAppVersion > appVersionCode) {
      diagnostics += error(
        code = "INCOMPATIBLE_APP_VERSION",
        path = "minSupportedAppVersion",
        messageEn = "Package requires app version >= ${dto.minSupportedAppVersion}, current app version is $appVersionCode.",
        messageFa = "این بسته به نسخه ${dto.minSupportedAppVersion} اپلیکیشن نیاز دارد (نسخه فعلی: $appVersionCode).",
      )
    }

    if (pkgTitleEn.isEmpty() && pkgTitleFa.isEmpty()) {
      diagnostics += error(
        code = "MISSING_PACKAGE_TITLE",
        path = "title",
        messageEn = "Package must define a title in English or Persian.",
        messageFa = "بسته باید حداقل دارای عنوان انگلیسی یا فارسی باشد.",
      )
    } else {
      if (!isPersianOnlyContent && pkgTitleEn.isEmpty()) {
        diagnostics += warning(
          code = "MISSING_SECONDARY_TRANSLATION",
          path = "title",
          messageEn = "Package English title is missing; Persian title will be displayed as fallback.",
          messageFa = "عنوان انگلیسی بسته وارد نشده است؛ عنوان فارسی نمایش داده می‌شود.",
        )
      }
      if (pkgTitleFa.isEmpty()) {
        diagnostics += warning(
          code = "MISSING_SECONDARY_TRANSLATION",
          path = "titleFa",
          messageEn = "Package Persian title is missing; English title will be displayed as fallback.",
          messageFa = "عنوان فارسی بسته وارد نشده است؛ عنوان انگلیسی نمایش داده می‌شود.",
        )
      }
    }

    if (dto.courses.isEmpty()) {
      diagnostics += error(
        code = "EMPTY_PACKAGE_CURRICULUM",
        path = "courses",
        messageEn = "Package contains no courses.",
        messageFa = "بسته هیچ دوره‌ای ندارد.",
      )
    }

    // Track per-type IDs and global curriculum node IDs (to catch cross-tier cycles/collisions).
    val seenNodeIds = mutableSetOf<String>()
    val seenCourseIds = mutableSetOf<String>()
    val seenLevelIds = mutableSetOf<String>()
    val seenModuleIds = mutableSetOf<String>()
    val seenChapterIds = mutableSetOf<String>()
    val seenLessonIds = mutableSetOf<String>()
    val seenObjectiveIds = mutableSetOf<String>()
    val seenContentIds = mutableSetOf<String>()
    val seenExerciseIds = mutableSetOf<String>()
    val seenAssessmentIds = mutableSetOf<String>()
    val seenQuestionIds = mutableSetOf<String>()
    val seenOptionIds = mutableSetOf<String>()

    val courseEntities = mutableListOf<CourseEntity>()
    val levelEntities = mutableListOf<CourseLevelEntity>()
    val moduleEntities = mutableListOf<ModuleEntity>()
    val chapterEntities = mutableListOf<ChapterEntity>()
    val lessonEntities = mutableListOf<LessonEntity>()
    val objectiveEntities = mutableListOf<LearningObjectiveEntity>()
    val contentEntities = mutableListOf<LessonContentEntity>()
    val exerciseEntities = mutableListOf<PracticalExerciseEntity>()
    val assessmentEntities = mutableListOf<AssessmentEntity>()
    val questionEntities = mutableListOf<QuestionEntity>()
    val optionEntities = mutableListOf<AnswerOptionEntity>()

    var lessonAssessmentsCount = 0
    var chapterExamsCount = 0
    var englishItemsCount = 0
    var persianItemsCount = 0

    // Collect assessment pairs for second-pass curriculum link validation via AssessmentValidator.
    val pendingAssessments = mutableListOf<Triple<String, AssessmentDto, AssessmentEntity>>()
    val questionsByAssessmentId = mutableMapOf<String, List<QuestionEntity>>()
    val optionsByAssessmentId = mutableMapOf<String, List<AnswerOptionEntity>>()

    val activeLessonChapterById = mutableMapOf<String, String>()
    val activeChapterModuleById = mutableMapOf<String, String>()
    val activeModuleLevelById = mutableMapOf<String, String>()
    val activeLevelCourseById = mutableMapOf<String, String>()

    val allLessonChapterById = mutableMapOf<String, String>()
    val allChapterModuleById = mutableMapOf<String, String>()
    val allModuleLevelById = mutableMapOf<String, String>()
    val allLevelCourseById = mutableMapOf<String, String>()

    dto.courses.forEachIndexed { courseIdx, course ->
      val coursePath = "courses[$courseIdx]"
      val cId = course.courseId.trim()
      validateUniqueEntityId(
        id = cId,
        typeLabel = "courseId",
        path = "$coursePath.courseId",
        seenSameType = seenCourseIds,
        seenAllNodes = seenNodeIds,
        diagnostics = diagnostics,
      )
      validateSortOrder(course.sortOrder, "$coursePath.sortOrder", diagnostics)
      if (course.title.isBlank() && course.titleFa.isBlank()) {
        diagnostics += error(
          code = "MISSING_TITLE",
          path = "$coursePath.title",
          messageEn = "Course '$cId' must have a non-empty title in EN or FA.",
          messageFa = "دوره «$cId» باید عنوان انگلیسی یا فارسی داشته باشد.",
        )
      }
      if (course.title.isNotBlank()) englishItemsCount++
      if (course.titleFa.isNotBlank()) persianItemsCount++
      warnIfMissingBilingualPair(
        enText = course.title,
        faText = course.titleFa,
        path = coursePath,
        itemLabelEn = "Course '$cId' title",
        itemLabelFa = "عنوان دوره «$cId»",
        isPersianOnly = isPersianOnlyContent,
        diagnostics = diagnostics,
      )

      if (course.levels.isEmpty()) {
        diagnostics += error(
          code = "EMPTY_HIERARCHY_NODE",
          path = "$coursePath.levels",
          messageEn = "Course '$cId' has no learning levels.",
          messageFa = "دوره «$cId» هیچ سطح یادگیری ندارد.",
        )
      }

      courseEntities += CourseEntity(
        courseId = cId,
        packageId = pkgId,
        title = course.title.trim().ifBlank { course.titleFa.trim() },
        titleFa = course.titleFa.trim(),
        subtitle = course.subtitle.trim(),
        subtitleFa = course.subtitleFa.trim(),
        targetAccountTypes = course.targetAccountTypes.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "),
        iconKey = course.iconKey.trim().ifBlank { "school" },
        sortOrder = course.sortOrder,
        isPublished = course.isPublished,
      )

      val seenLevelNumbersInCourse = mutableSetOf<Int>()
      course.levels.forEachIndexed { levelIdx, level ->
        val levelPath = "$coursePath.levels[$levelIdx]"
        val lId = level.levelId.trim()
        validateUniqueEntityId(
          id = lId,
          typeLabel = "levelId",
          path = "$levelPath.levelId",
          seenSameType = seenLevelIds,
          seenAllNodes = seenNodeIds,
          diagnostics = diagnostics,
        )
        if (level.levelNumber < 1) {
          diagnostics += error(
            code = "INVALID_LEVEL_NUMBER",
            path = "$levelPath.levelNumber",
            messageEn = "Level '$lId' levelNumber must be >= 1 (found ${level.levelNumber}).",
            messageFa = "شماره سطح «$lId» باید حداقل ۱ باشد.",
          )
        } else if (!seenLevelNumbersInCourse.add(level.levelNumber)) {
          diagnostics += error(
            code = "DUPLICATE_LEVEL_NUMBER",
            path = "$levelPath.levelNumber",
            messageEn = "Duplicate levelNumber ${level.levelNumber} in course '$cId'.",
            messageFa = "شماره سطح ${level.levelNumber} در دوره «$cId» تکراری است.",
          )
        }
        validateSortOrder(level.sortOrder, "$levelPath.sortOrder", diagnostics)
        if (level.title.isBlank() && level.titleFa.isBlank()) {
          diagnostics += error(
            code = "MISSING_TITLE",
            path = "$levelPath.title",
            messageEn = "Level '$lId' must have a non-empty title in EN or FA.",
            messageFa = "سطح «$lId» باید عنوان انگلیسی یا فارسی داشته باشد.",
          )
        }
        if (level.title.isNotBlank()) englishItemsCount++
        if (level.titleFa.isNotBlank()) persianItemsCount++
        warnIfMissingBilingualPair(
          enText = level.title,
          faText = level.titleFa,
          path = levelPath,
          itemLabelEn = "Level '$lId' title",
          itemLabelFa = "عنوان سطح «$lId»",
          isPersianOnly = isPersianOnlyContent,
          diagnostics = diagnostics,
        )

        if (level.modules.isEmpty()) {
          diagnostics += error(
            code = "EMPTY_HIERARCHY_NODE",
            path = "$levelPath.modules",
            messageEn = "Level '$lId' has no modules.",
            messageFa = "سطح «$lId» هیچ ماژولی ندارد.",
          )
        }

        if (lId.isNotEmpty() && cId.isNotEmpty()) {
          allLevelCourseById[lId] = cId
          if (level.isActive && course.isPublished) {
            activeLevelCourseById[lId] = cId
          }
        }

        levelEntities += CourseLevelEntity(
          levelId = lId,
          courseId = cId,
          levelNumber = level.levelNumber,
          title = level.title.trim().ifBlank { level.titleFa.trim() },
          titleFa = level.titleFa.trim(),
          description = level.description.trim(),
          descriptionFa = level.descriptionFa.trim(),
          sortOrder = level.sortOrder,
          isActive = level.isActive,
        )

        level.modules.forEachIndexed { moduleIdx, module ->
          val modulePath = "$levelPath.modules[$moduleIdx]"
          val mId = module.moduleId.trim()
          validateUniqueEntityId(
            id = mId,
            typeLabel = "moduleId",
            path = "$modulePath.moduleId",
            seenSameType = seenModuleIds,
            seenAllNodes = seenNodeIds,
            diagnostics = diagnostics,
          )
          validateSortOrder(module.sortOrder, "$modulePath.sortOrder", diagnostics)
          if (module.title.isBlank() && module.titleFa.isBlank()) {
            diagnostics += error(
              code = "MISSING_TITLE",
              path = "$modulePath.title",
              messageEn = "Module '$mId' must have a non-empty title in EN or FA.",
              messageFa = "ماژول «$mId» باید عنوان انگلیسی یا فارسی داشته باشد.",
            )
          }
          if (module.title.isNotBlank()) englishItemsCount++
          if (module.titleFa.isNotBlank()) persianItemsCount++
          warnIfMissingBilingualPair(
            enText = module.title,
            faText = module.titleFa,
            path = modulePath,
            itemLabelEn = "Module '$mId' title",
            itemLabelFa = "عنوان ماژول «$mId»",
            isPersianOnly = isPersianOnlyContent,
            diagnostics = diagnostics,
          )

          if (module.chapters.isEmpty()) {
            diagnostics += error(
              code = "EMPTY_HIERARCHY_NODE",
              path = "$modulePath.chapters",
              messageEn = "Module '$mId' has no chapters.",
              messageFa = "ماژول «$mId» هیچ فصلی ندارد.",
            )
          }

          if (mId.isNotEmpty() && lId.isNotEmpty()) {
            allModuleLevelById[mId] = lId
            if (module.isActive && level.isActive && course.isPublished) {
              activeModuleLevelById[mId] = lId
            }
          }

          moduleEntities += ModuleEntity(
            moduleId = mId,
            levelId = lId,
            title = module.title.trim().ifBlank { module.titleFa.trim() },
            titleFa = module.titleFa.trim(),
            summary = module.summary.trim(),
            summaryFa = module.summaryFa.trim(),
            sortOrder = module.sortOrder,
            isActive = module.isActive,
          )

          module.chapters.forEachIndexed { chapterIdx, chapter ->
            val chapterPath = "$modulePath.chapters[$chapterIdx]"
            val chId = chapter.chapterId.trim()
            validateUniqueEntityId(
              id = chId,
              typeLabel = "chapterId",
              path = "$chapterPath.chapterId",
              seenSameType = seenChapterIds,
              seenAllNodes = seenNodeIds,
              diagnostics = diagnostics,
            )
            validateSortOrder(chapter.sortOrder, "$chapterPath.sortOrder", diagnostics)
            if (chapter.title.isBlank() && chapter.titleFa.isBlank()) {
              diagnostics += error(
                code = "MISSING_TITLE",
                path = "$chapterPath.title",
                messageEn = "Chapter '$chId' must have a non-empty title in EN or FA.",
                messageFa = "فصل «$chId» باید عنوان انگلیسی یا فارسی داشته باشد.",
              )
            }
            if (chapter.title.isNotBlank()) englishItemsCount++
            if (chapter.titleFa.isNotBlank()) persianItemsCount++
            warnIfMissingBilingualPair(
              enText = chapter.title,
              faText = chapter.titleFa,
              path = chapterPath,
              itemLabelEn = "Chapter '$chId' title",
              itemLabelFa = "عنوان فصل «$chId»",
              isPersianOnly = isPersianOnlyContent,
              diagnostics = diagnostics,
            )

            if (chapter.lessons.isEmpty()) {
              diagnostics += error(
                code = "EMPTY_HIERARCHY_NODE",
                path = "$chapterPath.lessons",
                messageEn = "Chapter '$chId' has no lessons.",
                messageFa = "فصل «$chId» هیچ درسی ندارد.",
              )
            }

            if (chId.isNotEmpty() && mId.isNotEmpty()) {
              allChapterModuleById[chId] = mId
              if (chapter.isActive && module.isActive && level.isActive && course.isPublished) {
                activeChapterModuleById[chId] = mId
              }
            }

            chapterEntities += ChapterEntity(
              chapterId = chId,
              moduleId = mId,
              title = chapter.title.trim().ifBlank { chapter.titleFa.trim() },
              titleFa = chapter.titleFa.trim(),
              summary = chapter.summary.trim(),
              summaryFa = chapter.summaryFa.trim(),
              sortOrder = chapter.sortOrder,
              isActive = chapter.isActive,
            )

            chapter.lessons.forEachIndexed { lessonIdx, lesson ->
              val lessonPath = "$chapterPath.lessons[$lessonIdx]"
              val lsnId = lesson.lessonId.trim()
              validateUniqueEntityId(
                id = lsnId,
                typeLabel = "lessonId",
                path = "$lessonPath.lessonId",
                seenSameType = seenLessonIds,
                seenAllNodes = seenNodeIds,
                diagnostics = diagnostics,
              )
              validateSortOrder(lesson.sortOrder, "$lessonPath.sortOrder", diagnostics)
              if (lesson.title.isBlank() && lesson.titleFa.isBlank()) {
                diagnostics += error(
                  code = "MISSING_TITLE",
                  path = "$lessonPath.title",
                  messageEn = "Lesson '$lsnId' must have a non-empty title in EN or FA.",
                  messageFa = "درس «$lsnId» باید عنوان انگلیسی یا فارسی داشته باشد.",
                )
              }
              if (lesson.estimatedMinutes !in 1..600) {
                diagnostics += error(
                  code = "INVALID_LESSON_DURATION",
                  path = "$lessonPath.estimatedMinutes",
                  messageEn = "Lesson '$lsnId' estimatedMinutes must be between 1 and 600 (found ${lesson.estimatedMinutes}).",
                  messageFa = "مدت زمان تخمینی درس «$lsnId» باید بین ۱ تا ۶۰۰ دقیقه باشد.",
                )
              }
              val normalizedDifficulty = lesson.difficulty.trim().lowercase(Locale.US)
              if (normalizedDifficulty !in ALLOWED_LESSON_DIFFICULTIES) {
                diagnostics += error(
                  code = "INVALID_LESSON_DIFFICULTY",
                  path = "$lessonPath.difficulty",
                  messageEn = "Lesson '$lsnId' has invalid difficulty '${lesson.difficulty}'. Expected beginner, intermediate, or advanced.",
                  messageFa = "سطح دشواری درس «$lsnId» معتبر نیست.",
                )
              }
              if (lesson.title.isNotBlank()) englishItemsCount++
              if (lesson.titleFa.isNotBlank()) persianItemsCount++
              warnIfMissingBilingualPair(
                enText = lesson.title,
                faText = lesson.titleFa,
                path = lessonPath,
                itemLabelEn = "Lesson '$lsnId' title",
                itemLabelFa = "عنوان درس «$lsnId»",
                isPersianOnly = isPersianOnlyContent,
                diagnostics = diagnostics,
              )

              if (lsnId.isNotEmpty() && chId.isNotEmpty()) {
                allLessonChapterById[lsnId] = chId
                if (lesson.isActive && chapter.isActive && module.isActive && level.isActive && course.isPublished) {
                  activeLessonChapterById[lsnId] = chId
                }
              }

              lessonEntities += LessonEntity(
                lessonId = lsnId,
                chapterId = chId,
                title = lesson.title.trim().ifBlank { lesson.titleFa.trim() },
                titleFa = lesson.titleFa.trim(),
                summary = lesson.summary.trim(),
                summaryFa = lesson.summaryFa.trim(),
                estimatedMinutes = lesson.estimatedMinutes,
                difficulty = normalizedDifficulty.ifBlank { "beginner" },
                sortOrder = lesson.sortOrder,
                isActive = lesson.isActive,
              )

              // Objectives
              lesson.objectives.forEachIndexed { objIdx, objective ->
                val objPath = "$lessonPath.objectives[$objIdx]"
                val objId = objective.objectiveId.trim()
                validateUniqueEntityId(
                  id = objId,
                  typeLabel = "objectiveId",
                  path = "$objPath.objectiveId",
                  seenSameType = seenObjectiveIds,
                  seenAllNodes = seenNodeIds,
                  diagnostics = diagnostics,
                )
                validateSortOrder(objective.sortOrder, "$objPath.sortOrder", diagnostics)
                if (objective.statement.isBlank() && objective.statementFa.isBlank()) {
                  diagnostics += error(
                    code = "EMPTY_OBJECTIVE",
                    path = "$objPath.statement",
                    messageEn = "Learning objective '$objId' must have non-empty statement text.",
                    messageFa = "هدف یادگیری «$objId» نمی‌تواند بدون متن باشد.",
                  )
                }
                if (objective.statement.isNotBlank()) englishItemsCount++
                if (objective.statementFa.isNotBlank()) persianItemsCount++

                objectiveEntities += LearningObjectiveEntity(
                  objectiveId = objId,
                  lessonId = lsnId,
                  statement = objective.statement.trim().ifBlank { objective.statementFa.trim() },
                  statementFa = objective.statementFa.trim(),
                  sortOrder = objective.sortOrder,
                )
              }

              // Content Blocks
              if (lesson.contentBlocks.isEmpty()) {
                diagnostics += error(
                  code = "MISSING_LESSON_CONTENT",
                  path = "$lessonPath.contentBlocks",
                  messageEn = "Lesson '$lsnId' must include at least one content block.",
                  messageFa = "درس «$lsnId» باید حداقل یک بلوک محتوای آموزشی داشته باشد.",
                )
              }

              val lessonBlockEntities = mutableListOf<LessonContentEntity>()
              lesson.contentBlocks.forEachIndexed { blockIdx, block ->
                val blockPath = "$lessonPath.contentBlocks[$blockIdx]"
                val cntId = block.contentId.trim()
                validateUniqueEntityId(
                  id = cntId,
                  typeLabel = "contentId",
                  path = "$blockPath.contentId",
                  seenSameType = seenContentIds,
                  seenAllNodes = seenNodeIds,
                  diagnostics = diagnostics,
                )
                validateSortOrder(block.sortOrder, "$blockPath.sortOrder", diagnostics)
                val encodedMeta = block.metadata?.let { metadataJsonEncoder.encodeToString(JsonObject.serializer(), it) } ?: ""

                val contentEntity = LessonContentEntity(
                  contentId = cntId,
                  lessonId = lsnId,
                  blockType = block.blockType.trim(),
                  bodyText = block.bodyText.trim(),
                  bodyTextFa = block.bodyTextFa.trim(),
                  metadataJson = encodedMeta,
                  sortOrder = block.sortOrder,
                )

                validateContentBlock(
                  entity = contentEntity,
                  rawMeta = block.metadata,
                  path = blockPath,
                  isPersianOnly = isPersianOnlyContent,
                  diagnostics = diagnostics,
                )

                if (contentEntity.bodyText.isNotBlank()) englishItemsCount++
                if (contentEntity.bodyTextFa.isNotBlank()) persianItemsCount++

                lessonBlockEntities += contentEntity
                contentEntities += contentEntity
              }

              if (lessonBlockEntities.isNotEmpty() &&
                !LessonContentBlockParser.hasValidReadableContentEntities(lessonBlockEntities)
              ) {
                diagnostics += error(
                  code = "NO_READABLE_LESSON_CONTENT",
                  path = "$lessonPath.contentBlocks",
                  messageEn = "Lesson '$lsnId' has no valid readable content blocks.",
                  messageFa = "درس «$lsnId» فاقد بلوک محتوای قابل مطالعه معتبر است.",
                )
              }

              // Practical Exercises
              lesson.practicalExercises.forEachIndexed { exIdx, exercise ->
                val exPath = "$lessonPath.practicalExercises[$exIdx]"
                val exId = exercise.exerciseId.trim()
                validateUniqueEntityId(
                  id = exId,
                  typeLabel = "exerciseId",
                  path = "$exPath.exerciseId",
                  seenSameType = seenExerciseIds,
                  seenAllNodes = seenNodeIds,
                  diagnostics = diagnostics,
                )
                validateSortOrder(exercise.sortOrder, "$exPath.sortOrder", diagnostics)
                if (exercise.title.isBlank() && exercise.titleFa.isBlank()) {
                  diagnostics += error(
                    code = "EMPTY_EXERCISE_TITLE",
                    path = "$exPath.title",
                    messageEn = "Practical exercise '$exId' must define a title.",
                    messageFa = "تمرین عملی «$exId» باید عنوان داشته باشد.",
                  )
                }
                if (exercise.instructions.isBlank() && exercise.instructionsFa.isBlank()) {
                  diagnostics += error(
                    code = "EMPTY_EXERCISE_INSTRUCTIONS",
                    path = "$exPath.instructions",
                    messageEn = "Practical exercise '$exId' must define instructions.",
                    messageFa = "تمرین عملی «$exId» باید دستورالعمل انجام داشته باشد.",
                  )
                }
                if (exercise.title.isNotBlank() || exercise.instructions.isNotBlank()) englishItemsCount++
                if (exercise.titleFa.isNotBlank() || exercise.instructionsFa.isNotBlank()) persianItemsCount++

                val cleanChecklist = exercise.checklist.map { it.trim() }.filter { it.isNotEmpty() }
                val checklistJson = if (cleanChecklist.isEmpty()) {
                  ""
                } else {
                  metadataJsonEncoder.encodeToString(cleanChecklist)
                }

                exerciseEntities += PracticalExerciseEntity(
                  exerciseId = exId,
                  lessonId = lsnId,
                  title = exercise.title.trim().ifBlank { exercise.titleFa.trim() },
                  titleFa = exercise.titleFa.trim(),
                  instructions = exercise.instructions.trim().ifBlank { exercise.instructionsFa.trim() },
                  instructionsFa = exercise.instructionsFa.trim(),
                  checklistJson = checklistJson,
                  sortOrder = exercise.sortOrder,
                )
              }

              // Optional Lesson Assessment
              lesson.assessment?.let { asmt ->
                val asmtPath = "$lessonPath.assessment"
                lessonAssessmentsCount++
                collectAssessmentEntities(
                  dto = asmt,
                  expectedType = AssessmentType.LESSON_ASSESSMENT,
                  courseId = cId,
                  levelId = lId,
                  chapterId = chId,
                  lessonId = lsnId,
                  path = asmtPath,
                  isPersianOnly = isPersianOnlyContent,
                  seenAssessmentIds = seenAssessmentIds,
                  seenQuestionIds = seenQuestionIds,
                  seenOptionIds = seenOptionIds,
                  seenAllNodes = seenNodeIds,
                  assessmentEntities = assessmentEntities,
                  questionEntities = questionEntities,
                  optionEntities = optionEntities,
                  pendingAssessments = pendingAssessments,
                  questionsByAssessmentId = questionsByAssessmentId,
                  optionsByAssessmentId = optionsByAssessmentId,
                  diagnostics = diagnostics,
                )
                asmt.questions.forEach { q ->
                  if (q.prompt.isNotBlank()) englishItemsCount++
                  if (q.promptFa.isNotBlank()) persianItemsCount++
                }
              }
            }

            // Optional Chapter Examination
            chapter.chapterExam?.let { exam ->
              val examPath = "$chapterPath.chapterExam"
              chapterExamsCount++
              collectAssessmentEntities(
                dto = exam,
                expectedType = AssessmentType.CHAPTER_EXAM,
                courseId = cId,
                levelId = lId,
                chapterId = chId,
                lessonId = null,
                path = examPath,
                isPersianOnly = isPersianOnlyContent,
                seenAssessmentIds = seenAssessmentIds,
                seenQuestionIds = seenQuestionIds,
                seenOptionIds = seenOptionIds,
                seenAllNodes = seenNodeIds,
                assessmentEntities = assessmentEntities,
                questionEntities = questionEntities,
                optionEntities = optionEntities,
                pendingAssessments = pendingAssessments,
                questionsByAssessmentId = questionsByAssessmentId,
                optionsByAssessmentId = optionsByAssessmentId,
                diagnostics = diagnostics,
              )
              exam.questions.forEach { q ->
                if (q.prompt.isNotBlank()) englishItemsCount++
                if (q.promptFa.isNotBlank()) persianItemsCount++
              }
            }
          }
        }
      }
    }

    // Second pass: run authoritative AssessmentValidator against collected link hierarchy
    val activeLinkContext = AssessmentCurriculumLinkContext(
      activeLessonChapterById = activeLessonChapterById,
      activeChapterModuleById = activeChapterModuleById,
      activeModuleLevelById = activeModuleLevelById,
      activeLevelCourseById = activeLevelCourseById,
    )
    val allLinkContext = AssessmentCurriculumLinkContext(
      activeLessonChapterById = allLessonChapterById,
      activeChapterModuleById = allChapterModuleById,
      activeModuleLevelById = allModuleLevelById,
      activeLevelCourseById = allLevelCourseById,
    )
    pendingAssessments.forEach { (asmtPath, _, asmtEntity) ->
      val qList = questionsByAssessmentId[asmtEntity.assessmentId].orEmpty()
      val oList = optionsByAssessmentId[asmtEntity.assessmentId].orEmpty()
      val result = AssessmentValidator.validate(
        assessment = asmtEntity,
        questions = qList,
        options = oList,
        curriculumContext = if (asmtEntity.isActive) activeLinkContext else allLinkContext,
      )
      if (!result.isValid) {
        result.issues.forEach { issue ->
          diagnostics += error(
            code = "ASSESSMENT_${issue.code.name}",
            path = asmtPath,
            messageEn = issue.message,
            messageFa = issue.messageFa,
          )
        }
      }
    }

    // Third pass: package identity/version/checksum compatibility & deterministic diff BEFORE any DB mutation
    val effectiveChecksum = fileMetadata?.sha256Checksum?.takeIf { it.isNotBlank() }
      ?: fallbackChecksumSha256
    val totalEntities = courseEntities.size +
      levelEntities.size +
      moduleEntities.size +
      chapterEntities.size +
      lessonEntities.size +
      objectiveEntities.size +
      contentEntities.size +
      exerciseEntities.size +
      assessmentEntities.size +
      questionEntities.size +
      optionEntities.size

    val sameIdPkg = existingDb.installedPackages.firstOrNull { it.packageId == pkgId }
    val sameKeyPkg = existingDb.installedPackages.firstOrNull { it.packageKey == pkgKey }
    val isCoreFormatIncompatible =
      dto.schemaVersion !in supportedSchemaVersions ||
        dto.minSupportedAppVersion < 1 ||
        dto.minSupportedAppVersion > appVersionCode ||
        dto.versionCode < 1

    var compatibilityStatus = ImportCompatibilityStatus.NEW_PACKAGE
    var existingMatchingCount = 0
    var conflictCount = 0
    var newRecordsCount = 0
    var modifiedRecordsCount = 0
    var unchangedRecordsCount = 0
    var removedRecordsCount = 0
    var deprecatedRecordsCount = 0
    var isPackageUpdate = false
    var diffResult: PackageDiffResult? = null

    val hasIdentityMismatch =
      (sameIdPkg != null && sameIdPkg.packageKey != pkgKey) ||
        (sameKeyPkg != null && sameKeyPkg.packageId != pkgId)

    when {
      hasIdentityMismatch -> {
        compatibilityStatus = ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE
        conflictCount = 1
        if (sameIdPkg != null && sameIdPkg.packageKey != pkgKey) {
          diagnostics += error(
            code = "PACKAGE_KEY_CONFLICT",
            path = "packageKey",
            messageEn = "Package '$pkgId' is already registered with key '${sameIdPkg.packageKey}', which does not match '$pkgKey'.",
            messageFa = "بسته «$pkgId» با کلید «${sameIdPkg.packageKey}» ثبت شده است و با کلید «$pkgKey» مطابقت ندارد.",
          )
        }
        if (sameKeyPkg != null && sameKeyPkg.packageId != pkgId) {
          diagnostics += error(
            code = "PACKAGE_KEY_CONFLICT",
            path = "packageKey",
            messageEn = "Package key '$pkgKey' is already registered by installed package '${sameKeyPkg.packageId}'.",
            messageFa = "کلید بسته «$pkgKey» هم‌اکنون به بسته نصب‌شده «${sameKeyPkg.packageId}» اختصاص دارد.",
          )
        }
      }

      sameIdPkg != null -> {
        isPackageUpdate = true
        when {
          isCoreFormatIncompatible -> {
            compatibilityStatus = ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE
          }

          dto.versionCode < sameIdPkg.installedVersionCode -> {
            compatibilityStatus = ImportCompatibilityStatus.OLDER_VERSION_REJECTED
            diagnostics += error(
              code = "OLDER_VERSION_REJECTED",
              path = "versionCode",
              messageEn = "Installed package '$pkgId' is v${sameIdPkg.installedVersionCode} (${sameIdPkg.installedVersionName}). Downgrading to older v${dto.versionCode} (${dto.versionName}) is rejected.",
              messageFa = "نسخه نصب‌شده بسته «$pkgId» کد ${sameIdPkg.installedVersionCode} (${sameIdPkg.installedVersionName}) است. بازگشت به نسخه قدیمی‌تر ${dto.versionCode} (${dto.versionName}) مجاز نیست.",
            )
          }

          dto.versionCode == sameIdPkg.installedVersionCode -> {
            val installedSum = sameIdPkg.checksumSha256.trim()
            val incomingSum = effectiveChecksum.trim()
            val checksumDiffers = installedSum.isNotEmpty() &&
              incomingSum.isNotEmpty() &&
              !installedSum.equals(incomingSum, ignoreCase = true)

            existingMatchingCount = totalEntities
            if (checksumDiffers) {
              compatibilityStatus = ImportCompatibilityStatus.SAME_VERSION_CHECKSUM_CONFLICT
              conflictCount = 1
              diagnostics += error(
                code = "SAME_VERSION_CHECKSUM_CONFLICT",
                path = "versionCode",
                messageEn = "Package '$pkgId' v${dto.versionName} (${dto.versionCode}) is already installed with a different SHA-256 checksum. Bump versionCode to publish an update.",
                messageFa = "بسته «$pkgId» با نسخه ${dto.versionName} (${dto.versionCode}) اما با امضای SHA-256 متفاوت از قبل نصب است. برای انتشار تغییر، کد نسخه را افزایش دهید.",
              )
            } else {
              compatibilityStatus = ImportCompatibilityStatus.EXACT_DUPLICATE
              diagnostics += error(
                code = "DUPLICATE_PACKAGE_VERSION",
                path = "packageId",
                messageEn = "Package '$pkgId' version ${dto.versionName} (${dto.versionCode}) is already installed with matching checksum. Duplicate import is skipped cleanly.",
                messageFa = "بسته «$pkgId» با نسخه ${dto.versionName} (${dto.versionCode}) و امضای یکسان قبلاً نصب شده است و دوباره وارد نمی‌شود.",
              )
            }
          }

          else -> {
            // dto.versionCode > sameIdPkg.installedVersionCode -> compute deterministic diff
            val existingSnapshot = existingDb.packageSnapshotsById[sameIdPkg.packageId]
              ?: ExistingPackageCurriculumSnapshot(packageEntity = sameIdPkg)
            val computedDiff = ContentPackageDiffEngine.computeDiff(
              packageId = pkgId,
              previousVersionCode = sameIdPkg.installedVersionCode,
              targetVersionCode = dto.versionCode,
              existingSnapshot = existingSnapshot,
              existingDb = existingDb,
              incomingCourses = courseEntities,
              incomingLevels = levelEntities,
              incomingModules = moduleEntities,
              incomingChapters = chapterEntities,
              incomingLessons = lessonEntities,
              incomingObjectives = objectiveEntities,
              incomingContents = contentEntities,
              incomingExercises = exerciseEntities,
              incomingAssessments = assessmentEntities,
              incomingQuestions = questionEntities,
              incomingOptions = optionEntities,
            )
            diffResult = computedDiff
            newRecordsCount = computedDiff.newCount
            modifiedRecordsCount = computedDiff.modifiedCount
            unchangedRecordsCount = computedDiff.unchangedCount
            removedRecordsCount = computedDiff.removedCount
            deprecatedRecordsCount = computedDiff.newlyDeprecatedCount
            existingMatchingCount = computedDiff.unchangedCount + computedDiff.modifiedCount
            conflictCount = computedDiff.conflictCount

            val conflictEntries = computedDiff.entries.filter { it.changeType == DiffChangeType.CONFLICT }
            if (conflictEntries.isNotEmpty()) {
              diagnostics += error(
                code = "ENTITY_ID_CONFLICT",
                path = "curriculum",
                messageEn = "${conflictEntries.size} blocking conflict(s) detected during update diff (e.g. ${conflictEntries.take(3).joinToString("; ") { "${it.entityType.storageKey}:${it.entityId}" }}). Existing data kept untouched.",
                messageFa = "${conflictEntries.size} تداخل مسدودکننده هنگام بررسی تغییرات نسخه جدید شناسایی شد. داده‌های فعلی بدون تغییر حفظ شدند.",
              )
            }

            compatibilityStatus = if (
              computedDiff.hasBlockingConflicts ||
              diagnostics.any { it.severity == ValidationSeverity.ERROR }
            ) {
              ImportCompatibilityStatus.UPDATE_WITH_BLOCKING_CONFLICTS
            } else {
              ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION
            }
          }
        }
      }

      else -> {
        val collisions = findDatabaseIdCollisions(
          existingDb = existingDb,
          courses = courseEntities,
          levels = levelEntities,
          modules = moduleEntities,
          chapters = chapterEntities,
          lessons = lessonEntities,
          objectives = objectiveEntities,
          contents = contentEntities,
          exercises = exerciseEntities,
          assessments = assessmentEntities,
          questions = questionEntities,
          options = optionEntities,
        )
        if (collisions.isNotEmpty()) {
          conflictCount = collisions.size
          compatibilityStatus = ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE
          diagnostics += error(
            code = "ENTITY_ID_CONFLICT",
            path = "curriculum",
            messageEn = "${collisions.size} content identifier(s) already exist in the local database (e.g. ${collisions.take(3).joinToString(", ")}). Existing curriculum and progress were kept untouched.",
            messageFa = "${collisions.size} شناسه محتوا هم‌اکنون در پایگاه‌داده محلی وجود دارد (مثلاً ${collisions.take(3).joinToString("، ")}). داده‌های فعلی بدون تغییر حفظ شدند.",
          )
        } else if (isCoreFormatIncompatible) {
          compatibilityStatus = ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE
        } else {
          compatibilityStatus = ImportCompatibilityStatus.NEW_PACKAGE
          if (diagnostics.none { it.severity == ValidationSeverity.ERROR }) {
            newRecordsCount = totalEntities
          }
        }
      }
    }

    val hasErrors = diagnostics.any { it.severity == ValidationSeverity.ERROR }
    val hasWarnings = diagnostics.any { it.severity == ValidationSeverity.WARNING }
    val verdict = when {
      hasErrors -> PackageValidationVerdict.INVALID
      hasWarnings -> PackageValidationVerdict.VALID_WITH_WARNINGS
      else -> PackageValidationVerdict.VALID
    }

    val preview = ImportPreviewSummary(
      coursesCount = courseEntities.size,
      levelsCount = levelEntities.size,
      modulesCount = moduleEntities.size,
      chaptersCount = chapterEntities.size,
      lessonsCount = lessonEntities.size,
      objectivesCount = objectiveEntities.size,
      contentBlocksCount = contentEntities.size,
      practicalExercisesCount = exerciseEntities.size,
      assessmentsCount = assessmentEntities.size,
      lessonAssessmentsCount = lessonAssessmentsCount,
      chapterExamsCount = chapterExamsCount,
      questionsCount = questionEntities.size,
      answerOptionsCount = optionEntities.size,
      englishLocalizedItemsCount = englishItemsCount,
      persianLocalizedItemsCount = persianItemsCount,
      newRecordsCount = newRecordsCount,
      modifiedRecordsCount = modifiedRecordsCount,
      unchangedRecordsCount = unchangedRecordsCount,
      removedRecordsCount = removedRecordsCount,
      deprecatedRecordsCount = deprecatedRecordsCount,
      existingMatchingCount = existingMatchingCount,
      conflictCount = conflictCount,
      assetsCount = stagedAssets.size,
    )

    val canBuildBundle = !hasErrors &&
      conflictCount == 0 &&
      (compatibilityStatus == ImportCompatibilityStatus.NEW_PACKAGE ||
        compatibilityStatus == ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION)

    val validatedBundle = if (canBuildBundle) {
      val effectiveTitle = pkgTitleEn.ifBlank { pkgTitleFa }
      val effectiveDesc = pkgDescEn.ifBlank { pkgDescFa }
      ValidatedContentPackageBundle(
        packageEntity = ContentPackageEntity(
          packageId = pkgId,
          packageKey = pkgKey,
          title = effectiveTitle,
          description = effectiveDesc,
          schemaVersion = dto.schemaVersion,
          installedVersionCode = dto.versionCode,
          installedVersionName = versionName,
          checksumSha256 = effectiveChecksum,
          isActive = true,
          installedAt = sameIdPkg?.installedAt ?: nowMillis,
          updatedAt = nowMillis,
          titleFa = pkgTitleFa,
          descriptionFa = pkgDescFa,
        ),
        versionEntity = ContentVersionEntity(
          packageId = pkgId,
          versionCode = dto.versionCode,
          versionName = versionName,
          schemaVersion = dto.schemaVersion,
          minSupportedAppVersion = dto.minSupportedAppVersion,
          changelog = dto.changelog.trim(),
          recordedAt = nowMillis,
          checksumSha256 = effectiveChecksum,
          operationType = if (isPackageUpdate) {
            ContentPackageContract.OPERATION_PACKAGE_UPDATE
          } else {
            ContentPackageContract.OPERATION_INITIAL_INSTALL
          },
          status = ContentPackageContract.VERSION_STATUS_APPLIED,
        ),
        courses = courseEntities,
        levels = levelEntities,
        modules = moduleEntities,
        chapters = chapterEntities,
        lessons = lessonEntities,
        objectives = objectiveEntities,
        contents = contentEntities,
        exercises = exerciseEntities,
        assessments = assessmentEntities,
        questions = questionEntities,
        options = optionEntities,
        diffResult = diffResult,
        stagedAssets = stagedAssets,
        sourceFormat = sourceFormat,
      )
    } else {
      null
    }

    return PackageValidationReport(
      verdict = verdict,
      compatibilityStatus = compatibilityStatus,
      fileMetadata = fileMetadata,
      packageId = pkgId.takeIf { it.isNotEmpty() },
      packageKey = pkgKey.takeIf { it.isNotEmpty() },
      packageTitle = pkgTitleEn.ifBlank { pkgTitleFa },
      packageTitleFa = pkgTitleFa.ifBlank { pkgTitleEn },
      packageDescription = pkgDescEn.ifBlank { pkgDescFa },
      packageDescriptionFa = pkgDescFa.ifBlank { pkgDescEn },
      changelog = dto.changelog.trim(),
      schemaVersion = dto.schemaVersion,
      versionCode = dto.versionCode,
      versionName = versionName.takeIf { it.isNotEmpty() },
      installedVersionCode = sameIdPkg?.installedVersionCode,
      installedVersionName = sameIdPkg?.installedVersionName,
      installedChecksumSha256 = sameIdPkg?.checksumSha256,
      effectiveChecksumSha256 = effectiveChecksum,
      isPackageUpdate = isPackageUpdate,
      sourceFormat = sourceFormat,
      packageType = sourcePackageType,
      previewSummary = preview,
      diffResult = diffResult,
      diagnostics = diagnostics,
      validatedBundle = validatedBundle,
    )
  }

  private fun collectAssessmentEntities(
    dto: AssessmentDto,
    expectedType: AssessmentType,
    courseId: String,
    levelId: String,
    chapterId: String,
    lessonId: String?,
    path: String,
    isPersianOnly: Boolean,
    seenAssessmentIds: MutableSet<String>,
    seenQuestionIds: MutableSet<String>,
    seenOptionIds: MutableSet<String>,
    seenAllNodes: MutableSet<String>,
    assessmentEntities: MutableList<AssessmentEntity>,
    questionEntities: MutableList<QuestionEntity>,
    optionEntities: MutableList<AnswerOptionEntity>,
    pendingAssessments: MutableList<Triple<String, AssessmentDto, AssessmentEntity>>,
    questionsByAssessmentId: MutableMap<String, List<QuestionEntity>>,
    optionsByAssessmentId: MutableMap<String, List<AnswerOptionEntity>>,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    val asmtId = dto.assessmentId.trim()
    validateUniqueEntityId(
      id = asmtId,
      typeLabel = "assessmentId",
      path = "$path.assessmentId",
      seenSameType = seenAssessmentIds,
      seenAllNodes = seenAllNodes,
      diagnostics = diagnostics,
    )
    validateSortOrder(dto.sortOrder, "$path.sortOrder", diagnostics)

    val declaredType = AssessmentType.fromStorageKey(dto.assessmentType)
    if (declaredType != expectedType) {
      diagnostics += error(
        code = "MISMATCHED_ASSESSMENT_TYPE",
        path = "$path.assessmentType",
        messageEn = "Assessment '$asmtId' must have assessmentType='${expectedType.storageKey}' (found '${dto.assessmentType}').",
        messageFa = "نوع آزمون «$asmtId» باید «${expectedType.storageKey}» باشد.",
      )
    }

    if (dto.title.isBlank() && dto.titleFa.isBlank()) {
      diagnostics += error(
        code = "MISSING_TITLE",
        path = "$path.title",
        messageEn = "Assessment '$asmtId' must define a non-empty title in EN or FA.",
        messageFa = "آزمون «$asmtId» باید عنوان انگلیسی یا فارسی داشته باشد.",
      )
    }

    // Reject unapproved passing thresholds strictly (never silently fix or override).
    if (dto.passingScorePercent != null && !dto.isPassingThresholdApproved) {
      diagnostics += error(
        code = "UNAPPROVED_PASSING_THRESHOLD",
        path = "$path.passingScorePercent",
        messageEn = "Assessment '$asmtId' specifies passingScorePercent=${dto.passingScorePercent} without approval (isPassingThresholdApproved=false).",
        messageFa = "آزمون «$asmtId» دارای حد نصاب قبولی تاییدنشده است. تعیین حد نصاب بدون تایید رسمی مجاز نیست.",
      )
    }

    if (dto.timeLimitMinutes != null && dto.timeLimitMinutes !in 1..240) {
      diagnostics += error(
        code = "INVALID_TIME_LIMIT",
        path = "$path.timeLimitMinutes",
        messageEn = "Assessment '$asmtId' timeLimitMinutes must be between 1 and 240 when provided.",
        messageFa = "محدودیت زمانی آزمون «$asmtId» باید بین ۱ تا ۲۴۰ دقیقه باشد.",
      )
    }

    val resolvedMode = AssessmentFeedbackMode.resolveOrNull(dto.feedbackMode, expectedType)?.storageKey
      ?: dto.feedbackMode.trim()

    val asmtEntity = AssessmentEntity(
      assessmentId = asmtId,
      courseId = courseId,
      levelId = levelId,
      chapterId = chapterId,
      lessonId = lessonId,
      assessmentType = dto.assessmentType.trim().ifBlank { expectedType.storageKey },
      title = dto.title.trim().ifBlank { dto.titleFa.trim() },
      titleFa = dto.titleFa.trim(),
      description = dto.description.trim(),
      descriptionFa = dto.descriptionFa.trim(),
      feedbackMode = resolvedMode,
      allowQuestionRandomization = dto.allowQuestionRandomization,
      passingScorePercent = dto.passingScorePercent,
      isPassingThresholdApproved = dto.isPassingThresholdApproved,
      assessmentVersion = dto.assessmentVersion,
      timeLimitMinutes = dto.timeLimitMinutes,
      sortOrder = dto.sortOrder,
      isActive = dto.isActive,
    )
    assessmentEntities += asmtEntity
    pendingAssessments += Triple(path, dto, asmtEntity)

    val qList = mutableListOf<QuestionEntity>()
    val oList = mutableListOf<AnswerOptionEntity>()

    dto.questions.forEachIndexed { qIdx, q ->
      val qPath = "$path.questions[$qIdx]"
      val qId = q.questionId.trim()
      validateUniqueEntityId(
        id = qId,
        typeLabel = "questionId",
        path = "$qPath.questionId",
        seenSameType = seenQuestionIds,
        seenAllNodes = seenNodeIdsPlaceholder(),
        diagnostics = diagnostics,
      )
      validateSortOrder(q.sortOrder, "$qPath.sortOrder", diagnostics)
      if (q.points < 1) {
        diagnostics += error(
          code = "INVALID_QUESTION_POINTS",
          path = "$qPath.points",
          messageEn = "Question '$qId' points must be >= 1.",
          messageFa = "امتیاز سوال «$qId» باید حداقل ۱ باشد.",
        )
      }
      warnIfMissingBilingualPair(
        enText = q.prompt,
        faText = q.promptFa,
        path = qPath,
        itemLabelEn = "Question '$qId' prompt",
        itemLabelFa = "متن سوال «$qId»",
        isPersianOnly = isPersianOnly,
        diagnostics = diagnostics,
      )

      val qEntity = QuestionEntity(
        questionId = qId,
        assessmentId = asmtId,
        prompt = q.prompt.trim().ifBlank { q.promptFa.trim() },
        promptFa = q.promptFa.trim(),
        scenarioText = q.scenarioText.trim().ifBlank { q.scenarioTextFa.trim() },
        scenarioTextFa = q.scenarioTextFa.trim(),
        questionType = q.questionType.trim(),
        difficulty = q.difficulty.trim().lowercase(Locale.US),
        explanation = q.explanation.trim().ifBlank { q.explanationFa.trim() },
        explanationFa = q.explanationFa.trim(),
        points = q.points,
        sortOrder = q.sortOrder,
      )
      qList += qEntity
      questionEntities += qEntity

      q.options.forEachIndexed { optIdx, opt ->
        val optPath = "$qPath.options[$optIdx]"
        val optId = opt.optionId.trim()
        validateUniqueEntityId(
          id = optId,
          typeLabel = "optionId",
          path = "$optPath.optionId",
          seenSameType = seenOptionIds,
          seenAllNodes = seenNodeIdsPlaceholder(),
          diagnostics = diagnostics,
        )
        validateSortOrder(opt.sortOrder, "$optPath.sortOrder", diagnostics)
        val oEntity = AnswerOptionEntity(
          optionId = optId,
          questionId = qId,
          label = opt.label.trim().ifBlank { opt.labelFa.trim() },
          labelFa = opt.labelFa.trim(),
          isCorrect = opt.isCorrect,
          sortOrder = opt.sortOrder,
        )
        oList += oEntity
        optionEntities += oEntity
      }
    }

    questionsByAssessmentId[asmtId] = qList
    optionsByAssessmentId[asmtId] = oList
  }

  private fun validateContentBlock(
    entity: LessonContentEntity,
    rawMeta: JsonObject?,
    path: String,
    isPersianOnly: Boolean,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    // Reject prohibited remote URLs / path traversal in asset metadata or image blocks
    rawMeta?.forEach { (key, value) ->
      val text = (value as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
      if (key.lowercase(Locale.US) in ASSET_METADATA_KEYS && text.isNotEmpty()) {
        validateAssetReference(key = key, value = text, path = path, diagnostics = diagnostics)
      }
    }

    val normalizedType = entity.blockType.trim().lowercase(Locale.US)
    if (normalizedType in IMAGE_BLOCK_TYPES) {
      if (entity.bodyText.isNotBlank() && hasProhibitedUriOrTraversal(entity.bodyText)) {
        diagnostics += error(
          code = "UNSAFE_ASSET_REFERENCE",
          path = "$path.bodyText",
          messageEn = "Remote URLs or unsafe path traversal references are forbidden in image blocks.",
          messageFa = "استفاده از نشانی اینترنتی یا مسیر ناامن در بلوک‌های تصویر مجاز نیست.",
        )
      }
      if (entity.bodyTextFa.isNotBlank() && hasProhibitedUriOrTraversal(entity.bodyTextFa)) {
        diagnostics += error(
          code = "UNSAFE_ASSET_REFERENCE",
          path = "$path.bodyTextFa",
          messageEn = "Remote URLs or unsafe path traversal references are forbidden in image blocks.",
          messageFa = "استفاده از نشانی اینترنتی یا مسیر ناامن در بلوک‌های تصویر مجاز نیست.",
        )
      }
    }

    val hasEnglish = entity.bodyText.isNotBlank() || rawMetaHasEnglish(rawMeta)
    val hasPersian = entity.bodyTextFa.isNotBlank() || rawMetaHasPersian(rawMeta)

    val parsedEn = if (hasEnglish) LessonContentBlockParser.parseSingleBlock(entity, AppLanguage.ENGLISH) else null
    val parsedFa = if (hasPersian) LessonContentBlockParser.parseSingleBlock(entity, AppLanguage.PERSIAN) else null

    val primaryParsed = parsedEn ?: parsedFa ?: LessonContentBlockParser.parseSingleBlock(entity, AppLanguage.ENGLISH)
    when (primaryParsed) {
      is ParsedLessonBlock.Unsupported -> {
        diagnostics += error(
          code = "UNSUPPORTED_CONTENT_BLOCK",
          path = "$path.blockType",
          messageEn = "Unsupported lesson content blockType '${entity.blockType}'.",
          messageFa = "نوع بلوک محتوای «${entity.blockType}» در این نسخه پشتیبانی نمی‌شود.",
        )
        return
      }
      is ParsedLessonBlock.Malformed -> {
        diagnostics += error(
          code = "MALFORMED_CONTENT_BLOCK",
          path = path,
          messageEn = "Malformed content block '${entity.contentId}': ${primaryParsed.reason}.",
          messageFa = "ساختار بلوک محتوای «${entity.contentId}» ناقص یا نامعتبر است.",
        )
        return
      }
      else -> Unit
    }

    if (parsedFa is ParsedLessonBlock.Malformed && entity.bodyTextFa.isNotBlank()) {
      diagnostics += error(
        code = "MALFORMED_CONTENT_BLOCK_FA",
        path = path,
        messageEn = "Persian translation of block '${entity.contentId}' is malformed: ${parsedFa.reason}.",
        messageFa = "محتوای فارسی بلوک «${entity.contentId}» نامعتبر است.",
      )
    }

    if (entity.bodyText.isNotBlank() && entity.bodyTextFa.isBlank()) {
      diagnostics += warning(
        code = "MISSING_SECONDARY_TRANSLATION",
        path = "$path.bodyTextFa",
        messageEn = "Content block '${entity.contentId}' is missing Persian translation.",
        messageFa = "ترجمه فارسی بلوک محتوای «${entity.contentId}» وارد نشده است.",
      )
    } else if (!isPersianOnly && entity.bodyTextFa.isNotBlank() && entity.bodyText.isBlank()) {
      diagnostics += warning(
        code = "MISSING_SECONDARY_TRANSLATION",
        path = "$path.bodyText",
        messageEn = "Content block '${entity.contentId}' is missing English text.",
        messageFa = "متن انگلیسی بلوک محتوای «${entity.contentId}» وارد نشده است.",
      )
    }
  }

  private fun validateAssetReference(
    key: String,
    value: String,
    path: String,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    if (hasProhibitedUriOrTraversal(value)) {
      diagnostics += error(
        code = "UNSAFE_ASSET_REFERENCE",
        path = "$path.metadata.$key",
        messageEn = "Unsafe or remote asset reference '$value' is forbidden in offline mode.",
        messageFa = "ارجاع ناامن یا اینترنتی «$value» در حالت آفلاین مجاز نیست.",
      )
      return
    }
    if ((key.equals("drawable", ignoreCase = true) || key.equals("drawable_name", ignoreCase = true)) &&
      !DRAWABLE_NAME_REGEX.matches(value)
    ) {
      diagnostics += error(
        code = "INVALID_DRAWABLE_NAME",
        path = "$path.metadata.$key",
        messageEn = "Invalid drawable resource name '$value'.",
        messageFa = "نام منبع تصویر «$value» معتبر نیست.",
      )
    }
  }

  private fun findDatabaseIdCollisions(
    existingDb: ExistingDatabaseImportContext,
    courses: List<CourseEntity>,
    levels: List<CourseLevelEntity>,
    modules: List<ModuleEntity>,
    chapters: List<ChapterEntity>,
    lessons: List<LessonEntity>,
    objectives: List<LearningObjectiveEntity>,
    contents: List<LessonContentEntity>,
    exercises: List<PracticalExerciseEntity>,
    assessments: List<AssessmentEntity>,
    questions: List<QuestionEntity>,
    options: List<AnswerOptionEntity>,
  ): List<String> {
    val conflicts = mutableListOf<String>()
    val allExistingIds = existingDb.allExistingIds
    courses.forEach { if (it.courseId in allExistingIds) conflicts += "course:${it.courseId}" }
    levels.forEach { if (it.levelId in allExistingIds) conflicts += "level:${it.levelId}" }
    modules.forEach { if (it.moduleId in allExistingIds) conflicts += "module:${it.moduleId}" }
    chapters.forEach { if (it.chapterId in allExistingIds) conflicts += "chapter:${it.chapterId}" }
    lessons.forEach { if (it.lessonId in allExistingIds) conflicts += "lesson:${it.lessonId}" }
    objectives.forEach { if (it.objectiveId in allExistingIds) conflicts += "objective:${it.objectiveId}" }
    contents.forEach { if (it.contentId in allExistingIds) conflicts += "content:${it.contentId}" }
    exercises.forEach { if (it.exerciseId in allExistingIds) conflicts += "exercise:${it.exerciseId}" }
    assessments.forEach { if (it.assessmentId in allExistingIds) conflicts += "assessment:${it.assessmentId}" }
    questions.forEach { if (it.questionId in allExistingIds) conflicts += "question:${it.questionId}" }
    options.forEach { if (it.optionId in allExistingIds) conflicts += "option:${it.optionId}" }
    return conflicts
  }

  private fun validateUniqueEntityId(
    id: String,
    typeLabel: String,
    path: String,
    seenSameType: MutableSet<String>,
    seenAllNodes: MutableSet<String>,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    if (!isValidIdentifier(id)) {
      diagnostics += error(
        code = "INVALID_ENTITY_ID",
        path = path,
        messageEn = "$typeLabel '$id' is empty or contains invalid characters.",
        messageFa = "شناسه «$typeLabel» خالی یا نامعتبر است.",
      )
      return
    }
    if (!seenSameType.add(id)) {
      diagnostics += error(
        code = "DUPLICATE_ENTITY_ID",
        path = path,
        messageEn = "Duplicate $typeLabel '$id' inside package.",
        messageFa = "شناسه تکراری «$id» در بسته وجود دارد.",
      )
      return
    }
    if (!seenAllNodes.add(id)) {
      diagnostics += error(
        code = "HIERARCHY_CYCLE_OR_ID_REUSE",
        path = path,
        messageEn = "Identifier '$id' is reused across multiple curriculum nodes, risking a cycle or reference collision.",
        messageFa = "شناسه «$id» بین چند گره مختلف سلسله‌مراتب تکرار شده است.",
      )
    }
  }

  private fun validateSortOrder(
    sortOrder: Int,
    path: String,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    if (sortOrder < 0) {
      diagnostics += error(
        code = "INVALID_SORT_ORDER",
        path = path,
        messageEn = "sortOrder must be >= 0 (found $sortOrder).",
        messageFa = "ترتیب نمایش (sortOrder) باید نامنفی باشد.",
      )
    }
  }

  private fun warnIfMissingBilingualPair(
    enText: String,
    faText: String,
    path: String,
    itemLabelEn: String,
    itemLabelFa: String,
    isPersianOnly: Boolean = false,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    if (enText.isNotBlank() && faText.isBlank()) {
      diagnostics += warning(
        code = "MISSING_SECONDARY_TRANSLATION",
        path = path,
        messageEn = "$itemLabelEn is missing Persian translation.",
        messageFa = "ترجمه فارسی برای $itemLabelFa ثبت نشده است.",
      )
    } else if (!isPersianOnly && faText.isNotBlank() && enText.isBlank()) {
      diagnostics += warning(
        code = "MISSING_SECONDARY_TRANSLATION",
        path = path,
        messageEn = "$itemLabelEn is missing English translation.",
        messageFa = "ترجمه انگلیسی برای $itemLabelFa ثبت نشده است.",
      )
    }
  }

  private fun invalidParseReport(
    fileMetadata: SafSelectedFileMetadata?,
    code: String,
    messageEn: String,
    messageFa: String,
  ): PackageValidationReport {
    return PackageValidationReport(
      verdict = PackageValidationVerdict.INVALID,
      compatibilityStatus = ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE,
      fileMetadata = fileMetadata,
      diagnostics = listOf(
        error(
          code = code,
          path = "$",
          messageEn = messageEn,
          messageFa = messageFa,
        )
      ),
    )
  }

  private fun rawMetaHasEnglish(meta: JsonObject?): Boolean {
    if (meta == null) return false
    return meta.keys.any { k -> !k.endsWith("_fa") && !k.endsWith("Fa") }
  }

  private fun rawMetaHasPersian(meta: JsonObject?): Boolean {
    if (meta == null) return false
    return meta.keys.any { k -> k.endsWith("_fa") || k.endsWith("Fa") }
  }

  private fun seenNodeIdsPlaceholder(): MutableSet<String> = HashSet(1)

  private fun error(
    code: String,
    path: String,
    messageEn: String,
    messageFa: String,
  ) = ImportValidationDiagnostic(
    code = code,
    severity = ValidationSeverity.ERROR,
    path = path,
    messageEn = messageEn,
    messageFa = messageFa,
  )

  private fun warning(
    code: String,
    path: String,
    messageEn: String,
    messageFa: String,
  ) = ImportValidationDiagnostic(
    code = code,
    severity = ValidationSeverity.WARNING,
    path = path,
    messageEn = messageEn,
    messageFa = messageFa,
  )

  companion object {
    private val IDENTIFIER_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._:-]{0,127}$")
    private val DRAWABLE_NAME_REGEX = Regex("^[a-z][a-z0-9_]{0,127}$")
    private val ALLOWED_LESSON_DIFFICULTIES = setOf(
      "beginner",
      "intermediate",
      "advanced",
      "professional_mastery",
    )
    private val IMAGE_BLOCK_TYPES = setOf("image", "asset_image", "diagram")
    private val ASSET_METADATA_KEYS = setOf("asset_path", "assetpath", "path", "src", "drawable", "drawable_name")

    fun isValidIdentifier(value: String): Boolean = IDENTIFIER_REGEX.matches(value.trim())

    fun hasProhibitedUriOrTraversal(raw: String): Boolean {
      val trimmed = raw.trim()
      val lower = trimmed.lowercase(Locale.US)
      return lower.startsWith("http://") ||
        lower.startsWith("https://") ||
        lower.startsWith("ftp://") ||
        lower.startsWith("file://") ||
        lower.startsWith("content://") ||
        lower.startsWith("javascript:") ||
        lower.startsWith("data:") ||
        trimmed.startsWith("/") ||
        trimmed.contains("..") ||
        trimmed.contains("\\")
    }
  }
}
