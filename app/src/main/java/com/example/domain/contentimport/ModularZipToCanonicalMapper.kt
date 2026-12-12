package com.example.domain.contentimport

import com.example.domain.assessment.AssessmentFeedbackMode
import com.example.domain.assessment.AssessmentType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.Locale

internal data class ModularMappingResult(
  val packageDto: ContentPackageDto,
  val diagnostics: List<ImportValidationDiagnostic>,
  val stagedAssets: List<StagedPackageAsset>,
)

internal object ModularZipToCanonicalMapper {

  private data class CanonicalStageSpec(
    val order: Int,
    val titleEn: String,
    val titleFa: String,
  )

  private val DEFAULT_STAGE_CATALOG = mapOf(
    "S01" to CanonicalStageSpec(1, "Understanding the Ecosystem", "شناخت اکوسیستم"),
    "S02" to CanonicalStageSpec(2, "Account Setup and Strategy", "راه‌اندازی و استراتژی حساب"),
    "S03" to CanonicalStageSpec(3, "Content Execution and Management", "اجرا و مدیریت محتوا"),
    "S04" to CanonicalStageSpec(4, "Engagement, Growth and Audience Acquisition", "تعامل، رشد و جذب مخاطب"),
    "S05" to CanonicalStageSpec(5, "Professional Operations and Mastery", "عملیات حرفه‌ای و تسلط"),
  )

  fun mapToCanonicalPackage(
    manifest: ModularManifestDto,
    minSupportedAppVersionInt: Int,
    titleText: LocalizedTextDto,
    descriptionText: LocalizedTextDto,
    changelogText: String,
    resolvedStages: List<ManifestStageDto>,
    parsedModules: List<ModularCourseModuleDto>,
    availableAssets: Map<String, ExtractedZipAssetEntry>,
    validatedAssets: ValidatedManifestAssets = ValidatedManifestAssets(emptyMap(), emptyMap()),
    preDiagnostics: List<ImportValidationDiagnostic>,
  ): ModularMappingResult {
    val diagnostics = preDiagnostics.toMutableList()
    val isPersianOnly = manifest.schemaVersion >= ZipPackageContract.SCHEMA_VERSION_2
    val seenSectionIds = mutableSetOf<String>()
    val seenLessonIds = mutableSetOf<String>()
    val seenBlockIds = mutableSetOf<String>()
    val seenGlossaryTermIds = mutableSetOf<String>()
    val seenReferenceIds = mutableSetOf<String>()
    val availableAssetPathsLower = availableAssets.keys.associateBy { it.lowercase(Locale.US) }

    val mappedModulesById = linkedMapOf<String, ModuleDto>()
    val stageIdByModuleId = linkedMapOf<String, String>()

    parsedModules.sortedBy { it.order }.forEachIndexed { modIdx, mod ->
      val mPath = "modules[${modIdx}](${mod.moduleId})"
      requireLocalizedText(
        text = mod.title,
        path = "$mPath.title",
        labelEn = "Module '${mod.moduleId}' title",
        labelFa = "عنوان ماژول «${mod.moduleId}»",
        isPersianOnly = isPersianOnly,
        diagnostics = diagnostics,
      )
      stageIdByModuleId[mod.moduleId] = mod.learningStageId.trim().ifBlank { "S01" }

      val chapters = mod.chapters.sortedBy { it.order }.mapIndexed { chIdx, chapter ->
        val chPath = "$mPath.chapters[$chIdx]"
        requireLocalizedText(
          text = chapter.title,
          path = "$chPath.title",
          labelEn = "Chapter '${chapter.chapterId}' title",
          labelFa = "عنوان فصل «${chapter.chapterId}»",
          isPersianOnly = isPersianOnly,
          diagnostics = diagnostics,
        )
        if (chapter.order < 1) {
          diagnostics += errorDiag(
            code = "INVALID_ORDER",
            path = "$chPath.order",
            messageEn = "Chapter '${chapter.chapterId}' order must be >= 1.",
            messageFa = "ترتیب فصل «${chapter.chapterId}» باید حداقل ۱ باشد.",
          )
        }

        val lessons = chapter.lessons.sortedBy { it.order }.mapIndexed { lsnIdx, lesson ->
          val lsnPath = "$chPath.lessons[$lsnIdx]"
          val lId = lesson.lessonId.trim()
          if (lId.isNotEmpty()) {
            seenLessonIds += lId
          }
          mapLesson(
            lesson = lesson,
            lsnPath = lsnPath,
            isPersianOnly = isPersianOnly,
            seenSectionIds = seenSectionIds,
            seenBlockIds = seenBlockIds,
            seenGlossaryTermIds = seenGlossaryTermIds,
            seenReferenceIds = seenReferenceIds,
            availableAssetPathsLower = availableAssetPathsLower,
            validatedAssets = validatedAssets,
            diagnostics = diagnostics,
          )
        }

        val mappedChapterExam = chapter.chapterExam?.let { exam ->
          mapAssessment(
            assessment = exam,
            expectedKind = AssessmentType.CHAPTER_EXAM,
            path = "$chPath.chapterExam",
            defaultSortOrder = lessons.size + 1,
            isPersianOnly = isPersianOnly,
            diagnostics = diagnostics,
          )
        }

        ChapterDto(
          chapterId = chapter.chapterId.trim(),
          title = chapter.title.en.trim(),
          titleFa = chapter.title.fa.trim(),
          summary = chapter.description.en.trim(),
          summaryFa = chapter.description.fa.trim(),
          sortOrder = chapter.order.coerceAtLeast(0),
          isActive = chapter.isActive,
          lessons = lessons,
          chapterExam = mappedChapterExam,
        )
      }

      mappedModulesById[mod.moduleId.trim()] = ModuleDto(
        moduleId = mod.moduleId.trim(),
        title = mod.title.en.trim(),
        titleFa = mod.title.fa.trim(),
        summary = mod.description.en.trim(),
        summaryFa = mod.description.fa.trim(),
        sortOrder = mod.order.coerceAtLeast(0),
        isActive = mod.isActive,
        chapters = chapters,
      )
    }

    val effectiveCourseId = manifest.courseId.trim()
    val levels = buildLevels(
      courseId = effectiveCourseId,
      explicitStages = resolvedStages,
      parsedModules = parsedModules,
      mappedModulesById = mappedModulesById,
      stageIdByModuleId = stageIdByModuleId,
      diagnostics = diagnostics,
    )

    val cTitleEn = manifest.courseTitle?.en?.trim()?.ifBlank { null } ?: titleText.en.trim()
    val cTitleFa = manifest.courseTitle?.fa?.trim()?.ifBlank { null } ?: titleText.fa.trim()
    val cDescEn = manifest.courseDescription?.en?.trim()?.ifBlank { null } ?: descriptionText.en.trim()
    val cDescFa = manifest.courseDescription?.fa?.trim()?.ifBlank { null } ?: descriptionText.fa.trim()

    val course = CourseDto(
      courseId = effectiveCourseId,
      title = cTitleEn,
      titleFa = cTitleFa,
      subtitle = manifest.subtitle?.en?.trim()?.ifBlank { null } ?: cDescEn,
      subtitleFa = manifest.subtitle?.fa?.trim()?.ifBlank { null } ?: cDescFa,
      targetAccountTypes = manifest.targetAccountTypes.ifEmpty { listOf("business", "creator", "brand") },
      iconKey = manifest.iconKey.trim().ifBlank { "school" },
      sortOrder = 1,
      isPublished = manifest.isPublished,
      levels = levels,
    )

    val pkgDto = ContentPackageDto(
      schemaVersion = manifest.schemaVersion,
      packageId = manifest.packageId.trim(),
      packageKey = manifest.packageKey.trim(),
      versionCode = manifest.versionCode,
      versionName = manifest.versionName.trim(),
      minSupportedAppVersion = minSupportedAppVersionInt,
      title = titleText.en.trim(),
      titleFa = titleText.fa.trim(),
      description = descriptionText.en.trim(),
      descriptionFa = descriptionText.fa.trim(),
      changelog = changelogText,
      courses = listOf(course),
    )

    if (isPersianOnly && validatedAssets.descriptorsByPath.isNotEmpty()) {
      val knownTargetIds = seenSectionIds + seenLessonIds + seenBlockIds
      validatedAssets.descriptorsByPath.values.forEach { asset ->
        asset.usedBy.forEach { targetId ->
          if (targetId !in knownTargetIds) {
            diagnostics += errorDiag(
              code = "UNKNOWN_ASSET_USED_BY_REFERENCE",
              path = "manifest.json.assets[${asset.assetId}].usedBy",
              messageEn = "Asset '${asset.assetId}' usedBy reference '$targetId' was not found among module sections/lessons.",
              messageFa = "ارجاع usedBy با شناسه «$targetId» برای تصویر «${asset.assetId}» در بخش‌ها یا درس‌های ماژول یافت نشد.",
            )
          }
        }
      }
    }

    val stagedAssets = availableAssets.values.map { asset ->
      val declared = validatedAssets.descriptorsByPath[asset.entryPath]
      StagedPackageAsset(
        relativePath = asset.entryPath,
        sha256Checksum = asset.sha256Hex,
        bytes = asset.bytes,
        assetId = declared?.assetId.orEmpty(),
        mimeType = declared?.mimeType.orEmpty(),
      )
    }

    return ModularMappingResult(
      packageDto = pkgDto,
      diagnostics = diagnostics,
      stagedAssets = stagedAssets,
    )
  }

  private fun buildLevels(
    courseId: String,
    explicitStages: List<ManifestStageDto>,
    parsedModules: List<ModularCourseModuleDto>,
    mappedModulesById: Map<String, ModuleDto>,
    stageIdByModuleId: Map<String, String>,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): List<CourseLevelDto> {
    if (explicitStages.isNotEmpty()) {
      return explicitStages.sortedBy { it.order }.mapIndexed { idx, stage ->
        val rawStageId = stage.stageId.trim()
        val levelId = scopedLevelId(courseId, rawStageId)
        val stageModules = stage.moduleIds.mapNotNull { mappedModulesById[it.trim()] }
        CourseLevelDto(
          levelId = levelId,
          levelNumber = stage.order.takeIf { it >= 1 } ?: (idx + 1),
          title = stage.title.en.trim().ifBlank { DEFAULT_STAGE_CATALOG[rawStageId]?.titleEn ?: "Stage ${idx + 1}" },
          titleFa = stage.title.fa.trim().ifBlank { DEFAULT_STAGE_CATALOG[rawStageId]?.titleFa ?: "مرحله ${idx + 1}" },
          description = stage.description.en.trim(),
          descriptionFa = stage.description.fa.trim(),
          sortOrder = stage.order.coerceAtLeast(1),
          isActive = true,
          modules = stageModules,
        )
      }
    }

    // Group modules by learningStageId cleanly in deterministic canonical/module order
    val groupedStageIds = parsedModules
      .sortedBy { it.order }
      .map { stageIdByModuleId[it.moduleId] ?: "S01" }
      .distinct()
      .sortedWith(
        compareBy(
          { DEFAULT_STAGE_CATALOG[it]?.order ?: Int.MAX_VALUE },
          { it },
        )
      )

    if (groupedStageIds.isEmpty()) {
      diagnostics += errorDiag(
        code = "EMPTY_HIERARCHY_NODE",
        path = "modules",
        messageEn = "No modules are available to map into learning levels.",
        messageFa = "هیچ ماژولی برای نگاشت به سطوح یادگیری یافت نشد.",
      )
      return emptyList()
    }

    return groupedStageIds.mapIndexed { idx, rawStageId ->
      val spec = DEFAULT_STAGE_CATALOG[rawStageId]
      val stageModules = parsedModules
        .sortedBy { it.order }
        .filter { (stageIdByModuleId[it.moduleId] ?: "S01") == rawStageId }
        .mapNotNull { mappedModulesById[it.moduleId.trim()] }

      CourseLevelDto(
        levelId = scopedLevelId(courseId, rawStageId),
        levelNumber = idx + 1,
        title = spec?.titleEn ?: "Stage $rawStageId",
        titleFa = spec?.titleFa ?: "مرحله $rawStageId",
        description = "",
        descriptionFa = "",
        sortOrder = spec?.order ?: (idx + 1),
        isActive = true,
        modules = stageModules,
      )
    }
  }

  private fun scopedLevelId(courseId: String, stageId: String): String {
    val cleanCourse = courseId.trim().take(80).ifEmpty { "course" }
    val cleanStage = stageId.trim().take(40).ifEmpty { "S01" }
    return "${cleanCourse}__${cleanStage}"
  }

  private fun mapLesson(
    lesson: ModularLessonDto,
    lsnPath: String,
    isPersianOnly: Boolean,
    seenSectionIds: MutableSet<String>,
    seenBlockIds: MutableSet<String>,
    seenGlossaryTermIds: MutableSet<String>,
    seenReferenceIds: MutableSet<String>,
    availableAssetPathsLower: Map<String, String>,
    validatedAssets: ValidatedManifestAssets,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): LessonDto {
    val lsnId = lesson.lessonId.trim()
    requireLocalizedText(
      text = lesson.title,
      path = "$lsnPath.title",
      labelEn = "Lesson '$lsnId' title",
      labelFa = "عنوان درس «$lsnId»",
      isPersianOnly = isPersianOnly,
      diagnostics = diagnostics,
    )
    if (lesson.order < 1) {
      diagnostics += errorDiag(
        code = "INVALID_ORDER",
        path = "$lsnPath.order",
        messageEn = "Lesson '$lsnId' order must be >= 1.",
        messageFa = "ترتیب درس «$lsnId» باید حداقل ۱ باشد.",
      )
    }

    val objectives = mapObjectives(lsnId, lesson.learningObjectives)
    val contentBlocks = mutableListOf<LessonContentBlockDto>()
    var blockSortOrder = 1

    lesson.sections.sortedBy { it.order }.forEachIndexed { secIdx, section ->
      val secPath = "$lsnPath.sections[$secIdx]"
      val secId = section.sectionId.trim()
      if (!ContentPackageValidator.isValidIdentifier(secId)) {
        diagnostics += errorDiag(
          code = "INVALID_SECTION_ID",
          path = "$secPath.sectionId",
          messageEn = "Section ID '$secId' in lesson '$lsnId' is empty or invalid.",
          messageFa = "شناسه بخش «$secId» در درس «$lsnId» خالی یا نامعتبر است.",
        )
      } else if (!seenSectionIds.add(secId)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_SECTION_ID",
          path = "$secPath.sectionId",
          messageEn = "Duplicate sectionId '$secId' detected.",
          messageFa = "شناسه بخش تکراری «$secId» وجود دارد.",
        )
      }

      if (section.heading.en.isNotBlank() || section.heading.fa.isNotBlank()) {
        requireLocalizedText(
          text = section.heading,
          path = "$secPath.heading",
          labelEn = "Section '$secId' heading",
          labelFa = "عنوان بخش «$secId»",
          isPersianOnly = isPersianOnly,
          diagnostics = diagnostics,
        )
        contentBlocks += LessonContentBlockDto(
          contentId = "${lsnId}__sec_${secIdx + 1}_h",
          blockType = "heading",
          bodyText = section.heading.en.trim(),
          bodyTextFa = section.heading.fa.trim(),
          metadata = buildJsonObject { put("level", 2) },
          sortOrder = blockSortOrder++,
        )
      }

      section.blocks.forEachIndexed { blkIdx, block ->
        val blkPath = "$secPath.blocks[$blkIdx]"
        val explicitBlockId = block.blockId?.trim()?.takeIf { ContentPackageValidator.isValidIdentifier(it) }
        if (explicitBlockId != null) {
          seenBlockIds += explicitBlockId
        }
        val contentId = explicitBlockId ?: "${lsnId}__s${secIdx + 1}_b${blkIdx + 1}"
        val mappedBlock = mapBlock(
          contentId = contentId,
          block = block,
          blockPath = blkPath,
          sortOrder = blockSortOrder++,
          isPersianOnly = isPersianOnly,
          availableAssetPathsLower = availableAssetPathsLower,
          validatedAssets = validatedAssets,
          diagnostics = diagnostics,
        )
        contentBlocks += mappedBlock
      }
    }

    // Glossary entries -> validated & rendered cleanly inside lesson body
    if (lesson.glossary.isNotEmpty()) {
      val glossaryEn = mutableListOf<String>()
      val glossaryFa = mutableListOf<String>()
      lesson.glossary.forEachIndexed { gIdx, entry ->
        val gPath = "$lsnPath.glossary[$gIdx]"
        val termId = entry.termId.trim()
        if (!ContentPackageValidator.isValidIdentifier(termId)) {
          diagnostics += errorDiag(
            code = "INVALID_TERM_ID",
            path = "$gPath.termId",
            messageEn = "Glossary termId '$termId' is empty or invalid.",
            messageFa = "شناسه اصطلاح واژه‌نامه «$termId» نامعتبر است.",
          )
        } else if (!seenGlossaryTermIds.add(termId)) {
          diagnostics += errorDiag(
            code = "DUPLICATE_GLOSSARY_TERM_ID",
            path = "$gPath.termId",
            messageEn = "Duplicate glossary termId '$termId' detected.",
            messageFa = "شناسه واژه‌نامه تکراری «$termId» وجود دارد.",
          )
        }
        requireLocalizedText(
          text = entry.definition,
          path = "$gPath.definition",
          labelEn = "Glossary '${entry.term}' definition",
          labelFa = "تعریف اصطلاح «${entry.term}»",
          isPersianOnly = isPersianOnly,
          diagnostics = diagnostics,
        )
        val termLabelEn = entry.translation.en.trim().ifBlank { entry.term.trim() }
        val termLabelFa = entry.translation.fa.trim().ifBlank { entry.term.trim() }
        if (entry.definition.en.isNotBlank()) {
          glossaryEn += "$termLabelEn: ${entry.definition.en.trim()}"
        }
        if (entry.definition.fa.isNotBlank()) {
          glossaryFa += "$termLabelFa: ${entry.definition.fa.trim()}"
        }
      }
      contentBlocks += LessonContentBlockDto(
        contentId = "${lsnId}__glossary",
        blockType = "bullet_list",
        bodyText = "",
        bodyTextFa = "",
        metadata = buildJsonObject {
          if (!isPersianOnly || glossaryEn.isNotEmpty()) {
            put("title", "Glossary")
          }
          put("title_fa", "واژه‌نامه")
          put("items", buildJsonArray { glossaryEn.forEach { add(JsonPrimitive(it)) } })
          put("items_fa", buildJsonArray { glossaryFa.forEach { add(JsonPrimitive(it)) } })
        },
        sortOrder = blockSortOrder++,
      )
    }

    // Key Takeaways -> structured tip callout / bullet list
    val takeawaysEn = lesson.keyTakeaways.en.map { it.trim() }.filter { it.isNotEmpty() }
    val takeawaysFa = lesson.keyTakeaways.fa.map { it.trim() }.filter { it.isNotEmpty() }
    if (takeawaysEn.isNotEmpty() || takeawaysFa.isNotEmpty()) {
      contentBlocks += LessonContentBlockDto(
        contentId = "${lsnId}__takeaways",
        blockType = "bullet_list",
        bodyText = "",
        bodyTextFa = "",
        metadata = buildJsonObject {
          if (!isPersianOnly || takeawaysEn.isNotEmpty()) {
            put("title", "Key Takeaways")
          }
          put("title_fa", "جمع‌بندی و نکات کلیدی")
          put("items", buildJsonArray { takeawaysEn.forEach { add(JsonPrimitive(it)) } })
          put("items_fa", buildJsonArray { takeawaysFa.forEach { add(JsonPrimitive(it)) } })
        },
        sortOrder = blockSortOrder++,
      )
    }

    // References -> validated unique IDs & rendered as offline citation text
    if (lesson.references.isNotEmpty()) {
      val refEn = mutableListOf<String>()
      val refFa = mutableListOf<String>()
      lesson.references.forEachIndexed { rIdx, ref ->
        val rPath = "$lsnPath.references[$rIdx]"
        val refId = ref.referenceId.trim()
        if (!ContentPackageValidator.isValidIdentifier(refId)) {
          diagnostics += errorDiag(
            code = "INVALID_REFERENCE_ID",
            path = "$rPath.referenceId",
            messageEn = "Reference ID '$refId' is empty or invalid.",
            messageFa = "شناسه منبع «$refId» نامعتبر است.",
          )
        } else if (!seenReferenceIds.add(refId)) {
          diagnostics += errorDiag(
            code = "DUPLICATE_REFERENCE_ID",
            path = "$rPath.referenceId",
            messageEn = "Duplicate referenceId '$refId' detected.",
            messageFa = "شناسه منبع تکراری «$refId» وجود دارد.",
          )
        }
        val titlePart = ref.title.trim().ifBlank { refId }
        val publisherPart = ref.publisher.trim().takeIf { it.isNotEmpty() }?.let { " — $it" }.orEmpty()
        val typePart = ref.sourceType.trim().takeIf { it.isNotEmpty() }?.let { " [$it]" }.orEmpty()
        val accessedPart = ref.accessedAt.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        val urlPart = ref.url.trim().takeIf { it.isNotEmpty() }?.let { " — $it" }.orEmpty()
        val noteEn = ref.notes.en.trim().takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
        val noteFa = ref.notes.fa.trim().takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
        if (!isPersianOnly || noteEn.isNotEmpty()) {
          refEn += "$titlePart$publisherPart$typePart$accessedPart$urlPart$noteEn"
        }
        refFa += "$titlePart$publisherPart$typePart$accessedPart$urlPart$noteFa"
      }
      contentBlocks += LessonContentBlockDto(
        contentId = "${lsnId}__references",
        blockType = "bullet_list",
        bodyText = "",
        bodyTextFa = "",
        metadata = buildJsonObject {
          if (!isPersianOnly || refEn.isNotEmpty()) {
            put("title", "References & Sources")
          }
          put("title_fa", "منابع و مراجع")
          put("items", buildJsonArray { refEn.forEach { add(JsonPrimitive(it)) } })
          put("items_fa", buildJsonArray { refFa.forEach { add(JsonPrimitive(it)) } })
        },
        sortOrder = blockSortOrder++,
      )
    }

    val exercises = lesson.practicalExercises.mapIndexed { exIdx, ex ->
      val (instEn, instFa) = extractExerciseInstructions(ex.instructions)
      val checklist = ex.evaluationCriteria.mapNotNull { elem ->
        when (elem) {
          is JsonPrimitive -> elem.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
          is JsonObject -> {
            val fa = (elem["fa"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val en = (elem["en"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            when {
              fa.isNotEmpty() && en.isNotEmpty() -> "$en / $fa"
              en.isNotEmpty() -> en
              else -> fa.takeIf { it.isNotEmpty() }
            }
          }
          else -> null
        }
      }
      PracticalExerciseDto(
        exerciseId = ex.exerciseId.trim(),
        title = ex.title.en.trim(),
        titleFa = ex.title.fa.trim(),
        instructions = instEn,
        instructionsFa = instFa,
        checklist = checklist,
        sortOrder = exIdx + 1,
      )
    }

    val mappedAssessment = lesson.assessment?.let { asmt ->
      mapAssessment(
        assessment = asmt,
        expectedKind = AssessmentType.LESSON_ASSESSMENT,
        path = "$lsnPath.assessment",
        defaultSortOrder = 1,
        isPersianOnly = isPersianOnly,
        diagnostics = diagnostics,
      )
    }

    val summaryEn = lesson.summary?.en?.trim().orEmpty().ifBlank { lesson.title.en.trim() }
    val summaryFa = lesson.summary?.fa?.trim().orEmpty().ifBlank { lesson.title.fa.trim() }

    return LessonDto(
      lessonId = lsnId,
      title = lesson.title.en.trim(),
      titleFa = lesson.title.fa.trim(),
      summary = summaryEn,
      summaryFa = summaryFa,
      estimatedMinutes = lesson.estimatedMinutes,
      difficulty = lesson.difficulty.trim().lowercase(Locale.US),
      sortOrder = lesson.order.coerceAtLeast(0),
      isActive = lesson.isActive,
      objectives = objectives,
      contentBlocks = contentBlocks,
      practicalExercises = exercises,
      assessment = mappedAssessment,
    )
  }

  private fun mapObjectives(lessonId: String, list: LocalizedListDto): List<LearningObjectiveDto> {
    val maxCount = maxOf(list.en.size, list.fa.size)
    val result = mutableListOf<LearningObjectiveDto>()
    for (i in 0 until maxCount) {
      val en = list.en.getOrNull(i)?.trim().orEmpty()
      val fa = list.fa.getOrNull(i)?.trim().orEmpty()
      if (en.isEmpty() && fa.isEmpty()) continue
      result += LearningObjectiveDto(
        objectiveId = "${lessonId}__obj_${i + 1}",
        statement = en.ifBlank { fa },
        statementFa = fa,
        sortOrder = i + 1,
      )
    }
    return result
  }

  private fun mapBlock(
    contentId: String,
    block: ModularBlockDto,
    blockPath: String,
    sortOrder: Int,
    isPersianOnly: Boolean,
    availableAssetPathsLower: Map<String, String>,
    validatedAssets: ValidatedManifestAssets,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): LessonContentBlockDto {
    val rawType = block.type.trim().lowercase(Locale.US)
    return when (rawType) {
      "paragraph", "text", "body", "intro" -> {
        LessonContentBlockDto(
          contentId = contentId,
          blockType = "paragraph",
          bodyText = block.text?.en?.trim().orEmpty(),
          bodyTextFa = block.text?.fa?.trim().orEmpty(),
          sortOrder = sortOrder,
        )
      }

      "heading", "h1", "h2", "h3", "h4", "subheading" -> {
        LessonContentBlockDto(
          contentId = contentId,
          blockType = rawType,
          bodyText = block.text?.en?.trim().orEmpty().ifBlank { block.title?.en?.trim().orEmpty() },
          bodyTextFa = block.text?.fa?.trim().orEmpty().ifBlank { block.title?.fa?.trim().orEmpty() },
          sortOrder = sortOrder,
        )
      }

      "bullet_list", "unordered_list", "list", "bullets", "numbered_list", "ordered_list" -> {
        val enItems = block.items?.en.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        val faItems = block.items?.fa.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        LessonContentBlockDto(
          contentId = contentId,
          blockType = if (rawType == "numbered_list" || rawType == "ordered_list") "numbered_list" else "bullet_list",
          bodyText = "",
          bodyTextFa = "",
          metadata = buildJsonObject {
            block.title?.en?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
            block.title?.fa?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title_fa", it) }
            put("items", buildJsonArray { enItems.forEach { add(JsonPrimitive(it)) } })
            put("items_fa", buildJsonArray { faItems.forEach { add(JsonPrimitive(it)) } })
          },
          sortOrder = sortOrder,
        )
      }

      "callout", "important_note", "note", "tip", "warning", "caution" -> {
        val variant = block.variant?.trim()?.lowercase(Locale.US).orEmpty()
        val kind = when (variant) {
          "warning", "caution", "alert" -> "warning"
          "tip", "pro_tip", "recommendation" -> "tip"
          else -> when (rawType) {
            "warning", "caution" -> "warning"
            "tip" -> "tip"
            else -> "note"
          }
        }
        val bodyEn = block.text?.en?.trim().orEmpty()
        val bodyFa = block.text?.fa?.trim().orEmpty()
        LessonContentBlockDto(
          contentId = contentId,
          blockType = "callout",
          bodyText = bodyEn,
          bodyTextFa = bodyFa,
          metadata = buildJsonObject {
            put("kind", kind)
            block.title?.en?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
            block.title?.fa?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title_fa", it) }
          },
          sortOrder = sortOrder,
        )
      }

      "table" -> {
        val colSrc = block.columns ?: block.headers ?: LocalizedListDto()
        val headersEn = colSrc.en.map { it.trim() }
        val headersFa = colSrc.fa.map { it.trim() }
        val (rowsEn, rowsFa) = parseTableRows(block.rows, isPersianOnly = isPersianOnly)
        LessonContentBlockDto(
          contentId = contentId,
          blockType = "table",
          bodyText = "",
          bodyTextFa = "",
          metadata = buildJsonObject {
            val capEn = block.caption?.en?.trim().orEmpty().ifBlank { block.title?.en?.trim().orEmpty() }
            val capFa = block.caption?.fa?.trim().orEmpty().ifBlank { block.title?.fa?.trim().orEmpty() }
            if (capEn.isNotEmpty()) put("caption", capEn)
            if (capFa.isNotEmpty()) put("caption_fa", capFa)
            put("headers", buildJsonArray { headersEn.forEach { add(JsonPrimitive(it)) } })
            put("headers_fa", buildJsonArray { headersFa.forEach { add(JsonPrimitive(it)) } })
            put("rows", toJsonRowsArray(rowsEn))
            put("rows_fa", toJsonRowsArray(rowsFa))
          },
          sortOrder = sortOrder,
        )
      }

      "example" -> {
        val bodyEn = block.content?.en?.trim().orEmpty().ifBlank { block.text?.en?.trim().orEmpty() }
        val bodyFa = block.content?.fa?.trim().orEmpty().ifBlank { block.text?.fa?.trim().orEmpty() }
        LessonContentBlockDto(
          contentId = contentId,
          blockType = "example",
          bodyText = bodyEn,
          bodyTextFa = bodyFa,
          metadata = buildJsonObject {
            block.title?.en?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
            block.title?.fa?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title_fa", it) }
          },
          sortOrder = sortOrder,
        )
      }

      "case_study" -> {
        val scenEn = block.scenario?.en?.trim().orEmpty()
        val analEn = block.analysis?.en?.trim().orEmpty()
        val scenFa = block.scenario?.fa?.trim().orEmpty()
        val analFa = block.analysis?.fa?.trim().orEmpty()
        val combinedEn = listOfNotNull(
          scenEn.takeIf { it.isNotEmpty() },
          analEn.takeIf { it.isNotEmpty() }?.let { "Analysis: $it" },
        ).joinToString("\n\n").ifBlank { block.content?.en?.trim().orEmpty() }
        val combinedFa = listOfNotNull(
          scenFa.takeIf { it.isNotEmpty() },
          analFa.takeIf { it.isNotEmpty() }?.let { "تحلیل: $it" },
        ).joinToString("\n\n").ifBlank { block.content?.fa?.trim().orEmpty() }

        LessonContentBlockDto(
          contentId = contentId,
          blockType = "case_study",
          bodyText = combinedEn,
          bodyTextFa = combinedFa,
          metadata = buildJsonObject {
            block.title?.en?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
            block.title?.fa?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title_fa", it) }
          },
          sortOrder = sortOrder,
        )
      }

      "quote", "blockquote" -> {
        val (attrEn, attrFa) = parseLocalizedTextElement(block.attribution)
        LessonContentBlockDto(
          contentId = contentId,
          blockType = "quote",
          bodyText = block.text?.en?.trim().orEmpty(),
          bodyTextFa = block.text?.fa?.trim().orEmpty(),
          metadata = buildJsonObject {
            if (attrEn.isNotEmpty()) put("attribution", attrEn)
            if (attrFa.isNotEmpty()) put("attribution_fa", attrFa)
          },
          sortOrder = sortOrder,
        )
      }

      "steps", "step_by_step", "instructions" -> {
        val src = block.steps ?: block.items ?: LocalizedListDto()
        LessonContentBlockDto(
          contentId = contentId,
          blockType = "steps",
          bodyText = "",
          bodyTextFa = "",
          metadata = buildJsonObject {
            block.title?.en?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
            block.title?.fa?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title_fa", it) }
            put("steps", buildJsonArray { src.en.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
            put("steps_fa", buildJsonArray { src.fa.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
          },
          sortOrder = sortOrder,
        )
      }

      "image", "asset_image", "diagram" -> {
        val rawAssetId = block.assetId.orEmpty().trim()
        val rawAsset = (block.path ?: block.assetPathSnake ?: block.assetPath ?: block.src).orEmpty().trim()
        val rawMimeType = block.mimeType.orEmpty().trim().lowercase(Locale.US)
        val drawable = block.drawable.orEmpty().trim()

        listOfNotNull(
          block.path?.trim()?.takeIf { it.isNotEmpty() },
          block.assetPathSnake?.trim()?.takeIf { it.isNotEmpty() },
          block.assetPath?.trim()?.takeIf { it.isNotEmpty() },
          block.src?.trim()?.takeIf { it.isNotEmpty() },
        ).forEach { candidateRef ->
          if (ContentPackageValidator.hasProhibitedUriOrTraversal(candidateRef)) {
            diagnostics += errorDiag(
              code = "UNSAFE_ASSET_REFERENCE",
              path = "$blockPath.path",
              messageEn = "Asset reference '$candidateRef' uses a prohibited path, URL, or Base64 data URI.",
              messageFa = "مسیر فایل «$candidateRef» نامعتبر، اینترنتی یا از نوع Base64 ممنوعه است.",
            )
          }
        }

        var normalizedResolvedPath = rawAsset.removePrefix("assets://").trimStart('/').replace('\\', '/')
        var resolvedAssetId = rawAssetId
        var resolvedMimeType = rawMimeType

        val hasValidPath = normalizedResolvedPath.isNotEmpty() &&
          !ContentPackageValidator.hasProhibitedUriOrTraversal(rawAsset)
        val candidateZipPath = if (hasValidPath) {
          availableAssetPathsLower[normalizedResolvedPath.lowercase(Locale.US)]
            ?: availableAssetPathsLower["assets/${normalizedResolvedPath.lowercase(Locale.US)}"]
        } else {
          null
        }

        val declaredById = rawAssetId.takeIf { it.isNotEmpty() }?.let { validatedAssets.descriptorsById[it] }
        val declaredByPath = candidateZipPath?.let { validatedAssets.descriptorsByPath[it] }

        if (isPersianOnly) {
          if (!ContentPackageValidator.isValidIdentifier(rawAssetId)) {
            diagnostics += errorDiag(
              code = "MISSING_IMAGE_ASSET_ID",
              path = "$blockPath.assetId",
              messageEn = "Standard V2 image block requires a valid assetId.",
              messageFa = "بلوک تصویر در استاندارد نسخه ۲ باید دارای assetId معتبر باشد.",
            )
          } else if (declaredById == null) {
            diagnostics += errorDiag(
              code = "MISSING_MANIFEST_ASSET_ID",
              path = "$blockPath.assetId",
              messageEn = "Image block assetId '$rawAssetId' is not declared in manifest.json.assets.",
              messageFa = "شناسه تصویر «$rawAssetId» در فهرست assets مانیفست ثبت نشده است.",
            )
          }

          if (rawAsset.isEmpty()) {
            diagnostics += errorDiag(
              code = "MISSING_IMAGE_PATH",
              path = "$blockPath.path",
              messageEn = "Standard V2 image block requires a relative asset path.",
              messageFa = "بلوک تصویر در استاندارد نسخه ۲ باید دارای مسیر نسبی (path) باشد.",
            )
          } else if (hasValidPath && candidateZipPath == null) {
            diagnostics += errorDiag(
              code = "MISSING_ZIP_ASSET",
              path = "$blockPath.path",
              messageEn = "Referenced local image asset '$rawAsset' was not found inside the ZIP archive.",
              messageFa = "فایل تصویر «$rawAsset» در پوشه assets آرشیو ZIP یافت نشد.",
            )
          }

          if (declaredById != null && candidateZipPath != null &&
            !declaredById.relativePath.equals(candidateZipPath, ignoreCase = true)
          ) {
            diagnostics += errorDiag(
              code = "ASSET_ID_PATH_MISMATCH",
              path = "$blockPath.path",
              messageEn = "Image block assetId '$rawAssetId' maps to '${declaredById.relativePath}' in manifest, not '$rawAsset'.",
              messageFa = "مسیر تصویر «$rawAsset» با مسیر ثبت‌شده برای شناسه «$rawAssetId» در manifest.json مطابقت ندارد.",
            )
          }

          if (rawMimeType !in ZipPackageContract.V2_ALLOWED_IMAGE_MIME_TYPES) {
            diagnostics += errorDiag(
              code = "INVALID_IMAGE_MIME_TYPE",
              path = "$blockPath.mimeType",
              messageEn = "Standard V2 image block requires mimeType in ${ZipPackageContract.V2_ALLOWED_IMAGE_MIME_TYPES.joinToString(", ")}.",
              messageFa = "بلوک تصویر در استاندارد نسخه ۲ باید دارای mimeType معتبر باشد.",
            )
          } else if (declaredById != null && declaredById.mimeType.isNotBlank() &&
            !rawMimeType.equals(declaredById.mimeType, ignoreCase = true)
          ) {
            diagnostics += errorDiag(
              code = "IMAGE_MIME_MISMATCH",
              path = "$blockPath.mimeType",
              messageEn = "Image block mimeType '$rawMimeType' does not match manifest mimeType '${declaredById.mimeType}'.",
              messageFa = "نوع MIME بلوک تصویر با مقدار ثبت‌شده در manifest.json مطابقت ندارد.",
            )
          }
        } else if (hasValidPath && candidateZipPath == null) {
          diagnostics += errorDiag(
            code = "MISSING_ZIP_ASSET",
            path = "$blockPath.assetPath",
            messageEn = "Referenced local image asset '$rawAsset' was not found inside the ZIP archive.",
            messageFa = "فایل تصویر «$rawAsset» در پوشه assets آرشیو ZIP یافت نشد.",
          )
        }

        if (candidateZipPath != null) {
          normalizedResolvedPath = candidateZipPath
        }
        val resolvedDeclared = declaredByPath ?: declaredById
        if (resolvedAssetId.isEmpty() && resolvedDeclared != null) {
          resolvedAssetId = resolvedDeclared.assetId
        }
        if (resolvedMimeType.isEmpty() && resolvedDeclared != null) {
          resolvedMimeType = resolvedDeclared.mimeType
        }

        val capEn = block.caption?.en?.trim().orEmpty().ifBlank { block.text?.en?.trim().orEmpty() }
        val capFa = block.caption?.fa?.trim().orEmpty().ifBlank { block.text?.fa?.trim().orEmpty() }
        val altSource = block.altText ?: block.alt
        val altEn = altSource?.en?.trim().orEmpty().ifBlank { capEn }
        val altFa = altSource?.fa?.trim().orEmpty().ifBlank { capFa }

        if (isPersianOnly) {
          if (altSource == null || altSource.fa.trim().isEmpty()) {
            diagnostics += errorDiag(
              code = "MISSING_IMAGE_ALT_TEXT",
              path = "$blockPath.altText",
              messageEn = "Standard V2 image block requires non-empty Persian altText.",
              messageFa = "بلوک تصویر در استاندارد نسخه ۲ باید دارای متن جایگزین فارسی (altText) باشد.",
            )
          }
          if (block.caption == null || block.caption.fa.trim().isEmpty()) {
            diagnostics += errorDiag(
              code = "MISSING_IMAGE_CAPTION",
              path = "$blockPath.caption",
              messageEn = "Standard V2 image block requires non-empty Persian caption.",
              messageFa = "بلوک تصویر در استاندارد نسخه ۲ باید دارای شرح فارسی (caption) باشد.",
            )
          }
        }

        LessonContentBlockDto(
          contentId = contentId,
          blockType = rawType,
          bodyText = capEn,
          bodyTextFa = capFa,
          metadata = buildJsonObject {
            if (resolvedAssetId.isNotEmpty()) put("asset_id", resolvedAssetId)
            if (normalizedResolvedPath.isNotEmpty()) put("asset_path", normalizedResolvedPath)
            if (resolvedMimeType.isNotEmpty()) put("mime_type", resolvedMimeType)
            if (drawable.isNotEmpty()) put("drawable", drawable)
            if (capEn.isNotEmpty()) put("caption", capEn)
            if (capFa.isNotEmpty()) put("caption_fa", capFa)
            if (altEn.isNotEmpty()) put("alt", altEn)
            if (altFa.isNotEmpty()) put("alt_fa", altFa)
          },
          sortOrder = sortOrder,
        )
      }

      else -> {
        LessonContentBlockDto(
          contentId = contentId,
          blockType = block.type.trim(),
          bodyText = block.text?.en?.trim().orEmpty(),
          bodyTextFa = block.text?.fa?.trim().orEmpty(),
          sortOrder = sortOrder,
        )
      }
    }
  }

  private fun mapAssessment(
    assessment: ModularAssessmentDto,
    expectedKind: AssessmentType,
    path: String,
    defaultSortOrder: Int,
    isPersianOnly: Boolean,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): AssessmentDto {
    val asmtId = assessment.assessmentId.trim()
    val mappedType = when (assessment.type.trim().lowercase(Locale.US)) {
      "lesson_quiz", "lesson_assessment" -> AssessmentType.LESSON_ASSESSMENT.storageKey
      "chapter_exam" -> AssessmentType.CHAPTER_EXAM.storageKey
      else -> assessment.type.trim()
    }
    if (assessment.questionCount != null && assessment.questionCount != assessment.questions.size) {
      diagnostics += errorDiag(
        code = "ASSESSMENT_QUESTION_COUNT_MISMATCH",
        path = "$path.questionCount",
        messageEn = "Assessment '$asmtId' declares questionCount=${assessment.questionCount} but contains ${assessment.questions.size} questions.",
        messageFa = "تعداد سوالات اعلام‌شده در آزمون «$asmtId» (${assessment.questionCount}) با تعداد واقعی سوالات (${assessment.questions.size}) برابر نیست.",
      )
    }

    val declaredDist = assessment.difficultyDistribution
    if (declaredDist != null) {
      val actualByDiff = assessment.questions.groupingBy { it.difficulty.trim().lowercase(Locale.US) }.eachCount()
      declaredDist.forEach { (diffKey, expectedCount) ->
        val actual = actualByDiff[diffKey.trim().lowercase(Locale.US)] ?: 0
        if (actual != expectedCount) {
          diagnostics += errorDiag(
            code = "ASSESSMENT_DISTRIBUTION_MISMATCH",
            path = "$path.difficultyDistribution.$diffKey",
            messageEn = "Assessment '$asmtId' declared $expectedCount '$diffKey' questions but contains $actual.",
            messageFa = "تعداد سوالات سطح «$diffKey» در آزمون «$asmtId» با مقدار اعلام‌شده مطابقت ندارد.",
          )
        }
      }
    }

    val questions = assessment.questions.mapIndexed { qIdx, q ->
      val qPath = "$path.questions[$qIdx]"
      val qId = q.questionId.trim()
      requireLocalizedText(
        text = q.prompt,
        path = "$qPath.prompt",
        labelEn = "Question '$qId' prompt",
        labelFa = "متن سوال «$qId»",
        isPersianOnly = isPersianOnly,
        diagnostics = diagnostics,
      )
      requireLocalizedText(
        text = q.explanation,
        path = "$qPath.explanation",
        labelEn = "Question '$qId' explanation",
        labelFa = "توضیح پاسخ سوال «$qId»",
        isPersianOnly = isPersianOnly,
        diagnostics = diagnostics,
      )

      val rawOptionIds = mutableSetOf<String>()
      var matchedCorrect = 0
      val mappedOptions = q.options.mapIndexed { oIdx, opt ->
        val optPath = "$qPath.options[$oIdx]"
        val rawOptId = opt.optionId.trim()
        if (rawOptId.isEmpty()) {
          diagnostics += errorDiag(
            code = "INVALID_OPTION_ID",
            path = "$optPath.optionId",
            messageEn = "Option #${oIdx + 1} in question '$qId' has an empty optionId.",
            messageFa = "گزینه شماره ${oIdx + 1} در سوال «$qId» شناسه خالی دارد.",
          )
        } else if (!rawOptionIds.add(rawOptId)) {
          diagnostics += errorDiag(
            code = "DUPLICATE_OPTION_ID",
            path = "$optPath.optionId",
            messageEn = "Duplicate optionId '$rawOptId' inside question '$qId'.",
            messageFa = "شناسه گزینه «$rawOptId» در سوال «$qId» تکراری است.",
          )
        }
        requireLocalizedText(
          text = opt.text,
          path = "$optPath.text",
          labelEn = "Question '$qId' option '$rawOptId'",
          labelFa = "گزینه «$rawOptId» در سوال «$qId»",
          isPersianOnly = isPersianOnly,
          diagnostics = diagnostics,
        )
        val isCorrect = rawOptId.isNotEmpty() && rawOptId == q.correctOptionId.trim()
        if (isCorrect) matchedCorrect++

        AnswerOptionDto(
          optionId = if (qId.isNotEmpty() && rawOptId.isNotEmpty()) "${qId}__${rawOptId}" else rawOptId,
          label = opt.text.en.trim(),
          labelFa = opt.text.fa.trim(),
          isCorrect = isCorrect,
          sortOrder = oIdx + 1,
        )
      }

      if (q.correctOptionId.isBlank() || matchedCorrect != 1) {
        diagnostics += errorDiag(
          code = "INVALID_CORRECT_OPTION_ID",
          path = "$qPath.correctOptionId",
          messageEn = "Question '$qId' correctOptionId='${q.correctOptionId}' must match exactly 1 option.",
          messageFa = "شناسه پاسخ صحیح در سوال «$qId» باید دقیقاً با یکی از گزینه‌ها مطابقت داشته باشد.",
        )
      }

      QuestionDto(
        questionId = qId,
        prompt = q.prompt.en.trim(),
        promptFa = q.prompt.fa.trim(),
        scenarioText = q.scenario?.en?.trim().orEmpty(),
        scenarioTextFa = q.scenario?.fa?.trim().orEmpty(),
        questionType = q.questionType.trim().ifBlank { "single_choice" },
        difficulty = q.difficulty.trim().lowercase(Locale.US),
        explanation = q.explanation.en.trim(),
        explanationFa = q.explanation.fa.trim(),
        points = q.points,
        sortOrder = qIdx + 1,
        options = mappedOptions,
      )
    }

    val defaultTitleEn = if (expectedKind == AssessmentType.CHAPTER_EXAM) "Chapter Examination" else "Lesson Quiz"
    val defaultTitleFa = if (expectedKind == AssessmentType.CHAPTER_EXAM) "آزمون جامع فصل" else "آزمون درس"
    val resolvedFeedbackMode = assessment.feedbackMode?.trim()?.takeIf { it.isNotEmpty() }
      ?: AssessmentFeedbackMode.resolveOrNull("", expectedKind)?.storageKey
      ?: AssessmentFeedbackMode.PRACTICE_IMMEDIATE.storageKey

    return AssessmentDto(
      assessmentId = asmtId,
      assessmentType = mappedType,
      title = assessment.title?.en?.trim()?.ifBlank { null } ?: defaultTitleEn,
      titleFa = assessment.title?.fa?.trim()?.ifBlank { null } ?: defaultTitleFa,
      description = assessment.description?.en?.trim().orEmpty(),
      descriptionFa = assessment.description?.fa?.trim().orEmpty(),
      feedbackMode = resolvedFeedbackMode,
      allowQuestionRandomization = assessment.allowQuestionRandomization,
      passingScorePercent = assessment.passingScorePercent,
      isPassingThresholdApproved = assessment.isPassingThresholdApproved,
      assessmentVersion = assessment.assessmentVersion,
      timeLimitMinutes = assessment.timeLimitMinutes,
      sortOrder = defaultSortOrder,
      isActive = assessment.isActive,
      questions = questions,
    )
  }

  private fun extractExerciseInstructions(element: JsonElement?): Pair<String, String> {
    if (element == null) return "" to ""
    return when (element) {
      is JsonPrimitive -> {
        val text = element.contentOrNull?.trim().orEmpty()
        text to text
      }
      is JsonObject -> {
        val enEl = element["en"]
        val faEl = element["fa"]
        val enStr = jsonStringOrLines(enEl)
        val faStr = jsonStringOrLines(faEl)
        enStr to faStr
      }
      is JsonArray -> {
        val lines = element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }.filter { it.isNotEmpty() }
        val joined = lines.mapIndexed { idx, line -> "${idx + 1}. $line" }.joinToString("\n")
        joined to joined
      }
    }
  }

  private fun jsonStringOrLines(el: JsonElement?): String {
    return when (el) {
      is JsonPrimitive -> el.contentOrNull?.trim().orEmpty()
      is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
        .filter { it.isNotEmpty() }
        .mapIndexed { idx, s -> "${idx + 1}. $s" }
        .joinToString("\n")
      else -> ""
    }
  }

  private fun parseLocalizedTextElement(el: JsonElement?): Pair<String, String> {
    return when (el) {
      is JsonPrimitive -> {
        val v = el.contentOrNull?.trim().orEmpty()
        v to v
      }
      is JsonObject -> {
        val en = (el["en"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val fa = (el["fa"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        en to fa
      }
      else -> "" to ""
    }
  }

  private fun parseTableRows(
    rowsEl: JsonElement?,
    isPersianOnly: Boolean = false,
  ): Pair<List<List<String>>, List<List<String>>> {
    if (rowsEl == null) return emptyList<List<String>>() to emptyList()
    return when (rowsEl) {
      is JsonObject -> {
        val enRows = extract2DList(rowsEl["en"])
        val faRows = extract2DList(rowsEl["fa"]).ifEmpty { enRows }
        enRows to faRows
      }
      is JsonArray -> {
        val first = rowsEl.firstOrNull()
        when (first) {
          is JsonObject -> {
            val enRows = rowsEl.mapNotNull { rowObj ->
              (rowObj as? JsonObject)?.get("en")?.let { extract1DList(it) }
            }
            val faRows = rowsEl.mapNotNull { rowObj ->
              (rowObj as? JsonObject)?.get("fa")?.let { extract1DList(it) }
            }.ifEmpty { enRows }
            enRows to faRows
          }
          else -> {
            val rows = extract2DList(rowsEl)
            if (isPersianOnly) emptyList<List<String>>() to rows else rows to rows
          }
        }
      }
      else -> emptyList<List<String>>() to emptyList()
    }
  }

  private fun extract1DList(el: JsonElement?): List<String> {
    val arr = el as? JsonArray ?: return emptyList()
    return arr.map { (it as? JsonPrimitive)?.contentOrNull?.trim().orEmpty() }
  }

  private fun extract2DList(el: JsonElement?): List<List<String>> {
    val arr = el as? JsonArray ?: return emptyList()
    return arr.mapNotNull { row ->
      val cells = row as? JsonArray ?: return@mapNotNull null
      cells.map { (it as? JsonPrimitive)?.contentOrNull?.trim().orEmpty() }
    }.filter { it.isNotEmpty() }
  }

  private fun toJsonRowsArray(rows: List<List<String>>): JsonArray = buildJsonArray {
    rows.forEach { row ->
      add(buildJsonArray { row.forEach { cell -> add(JsonPrimitive(cell)) } })
    }
  }

  private fun requireLocalizedText(
    text: LocalizedTextDto,
    path: String,
    labelEn: String,
    labelFa: String,
    isPersianOnly: Boolean,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    if (!isPersianOnly && text.en.isBlank()) {
      diagnostics += errorDiag(
        code = "MISSING_BILINGUAL_EN",
        path = "$path.en",
        messageEn = "$labelEn requires an English value.",
        messageFa = "مقدار انگلیسی برای $labelFa الزامی است.",
      )
    }
    if (text.fa.isBlank()) {
      diagnostics += errorDiag(
        code = "MISSING_BILINGUAL_FA",
        path = "$path.fa",
        messageEn = "$labelEn requires a Persian (fa) value.",
        messageFa = "مقدار فارسی برای $labelFa الزامی است.",
      )
    }
  }

  internal fun errorDiag(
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
}
