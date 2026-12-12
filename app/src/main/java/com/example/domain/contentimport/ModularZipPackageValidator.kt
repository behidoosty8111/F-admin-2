package com.example.domain.contentimport

import com.example.domain.contentimport.ModularZipToCanonicalMapper.errorDiag
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

internal data class DeclaredZipAsset(
  val assetId: String,
  val relativePath: String,
  val mimeType: String,
  val sha256Hex: String,
  val sizeBytes: Long,
  val usedBy: List<String>,
)

internal data class ValidatedManifestAssets(
  val descriptorsByPath: Map<String, DeclaredZipAsset>,
  val descriptorsById: Map<String, DeclaredZipAsset>,
)

class ModularZipPackageValidator(
  private val appVersionCode: Int = ContentPackageContract.SUPPORTED_APP_VERSION_CODE,
  private val appVersionName: String = ContentPackageContract.SUPPORTED_APP_VERSION_NAME,
  private val supportedSchemaVersion: Int = ContentPackageContract.SUPPORTED_SCHEMA_VERSION,
  private val baseValidator: ContentPackageValidator = ContentPackageValidator(
    appVersionCode = appVersionCode,
    supportedSchemaVersion = supportedSchemaVersion,
  ),
) {

  private val strictJson = Json {
    ignoreUnknownKeys = false
    isLenient = false
    coerceInputValues = false
  }

  fun validateExtractedZipPackage(
    extractedPackage: ExtractedZipPackageData,
    fileMetadata: SafSelectedFileMetadata?,
    existingDb: ExistingDatabaseImportContext,
    nowMillis: Long = System.currentTimeMillis(),
  ): PackageValidationReport {
    val manifestRaw = extractedPackage.manifestEntry.rawJson.trim()
    if (manifestRaw.isEmpty()) {
      return invalidReport(
        fileMetadata = fileMetadata,
        code = "EMPTY_MANIFEST_JSON",
        path = "manifest.json",
        messageEn = "manifest.json is empty.",
        messageFa = "فایل manifest.json خالی است.",
      )
    }

    val manifest = try {
      strictJson.decodeFromString(ModularManifestDto.serializer(), manifestRaw)
    } catch (e: SerializationException) {
      return invalidReport(
        fileMetadata = fileMetadata,
        code = "MALFORMED_MANIFEST_JSON",
        path = "manifest.json",
        messageEn = "manifest.json failed strict schema parsing: ${e.message?.take(220) ?: "Invalid manifest JSON"}.",
        messageFa = "ساختار فایل manifest.json با استاندارد رسمی سازگار نیست یا دارای خطای نحوی است.",
      )
    } catch (e: IllegalArgumentException) {
      return invalidReport(
        fileMetadata = fileMetadata,
        code = "MALFORMED_MANIFEST_JSON",
        path = "manifest.json",
        messageEn = "Unable to parse manifest.json: ${e.message?.take(220) ?: "Parse error"}.",
        messageFa = "خواندن فایل manifest.json با خطا مواجه شد.",
      )
    }

    val diagnostics = mutableListOf<ImportValidationDiagnostic>()
    val isV2 = manifest.schemaVersion >= ZipPackageContract.SCHEMA_VERSION_2

    if (!manifest.contentFormat.isNullOrBlank() &&
      !manifest.contentFormat.trim().equals(ZipPackageContract.EXPECTED_CONTENT_FORMAT, ignoreCase = true)
    ) {
      diagnostics += errorDiag(
        code = "INVALID_CONTENT_FORMAT",
        path = "manifest.json.contentFormat",
        messageEn = "Unsupported contentFormat '${manifest.contentFormat}'. Expected '${ZipPackageContract.EXPECTED_CONTENT_FORMAT}'.",
        messageFa = "قالب محتوای «${manifest.contentFormat}» در manifest.json پشتیبانی نمی‌شود.",
      )
    }

    val normalizedPackageType = manifest.packageType?.trim()?.takeIf { it.isNotEmpty() }
    if (isV2) {
      if (normalizedPackageType == null) {
        diagnostics += errorDiag(
          code = "MISSING_PACKAGE_TYPE",
          path = "manifest.json.packageType",
          messageEn = "Standard V2 manifest.json requires packageType ('module_package' or 'full_course_package').",
          messageFa = "در استاندارد نسخه ۲، فیلد packageType در manifest.json الزامی است ('module_package' یا 'full_course_package').",
        )
      } else if (normalizedPackageType !in ZipPackageContract.SUPPORTED_PACKAGE_TYPES) {
        diagnostics += errorDiag(
          code = "UNSUPPORTED_PACKAGE_TYPE",
          path = "manifest.json.packageType",
          messageEn = "Unsupported packageType '$normalizedPackageType'. Expected 'module_package' or 'full_course_package'.",
          messageFa = "نوع بسته «$normalizedPackageType» پشتیبانی نمی‌شود. فقط module_package و full_course_package مجاز هستند.",
        )
      }
    } else if (normalizedPackageType != null && normalizedPackageType !in ZipPackageContract.SUPPORTED_PACKAGE_TYPES) {
      diagnostics += errorDiag(
        code = "UNSUPPORTED_PACKAGE_TYPE",
        path = "manifest.json.packageType",
        messageEn = "Unsupported packageType '$normalizedPackageType'. Expected 'module_package' or 'full_course_package'.",
        messageFa = "نوع بسته «$normalizedPackageType» پشتیبانی نمی‌شود.",
      )
    }

    if (normalizedPackageType == ZipPackageContract.PACKAGE_TYPE_MODULE && manifest.isCompleteCourse == true) {
      diagnostics += errorDiag(
        code = "CONFLICTING_PACKAGE_TYPE",
        path = "manifest.json.packageType",
        messageEn = "packageType 'module_package' conflicts with isCompleteCourse=true.",
        messageFa = "نوع بسته «module_package» با مقدار isCompleteCourse=true ناسازگار است.",
      )
    }

    val minAppInt = parseAndValidateMinAppVersion(manifest.minSupportedAppVersion, diagnostics)
    val titleText = parseLocalizedText(manifest.title, "manifest.json.title", isV2 = isV2, diagnostics = diagnostics)
    val descriptionText = parseLocalizedText(manifest.description, "manifest.json.description", isV2 = isV2, diagnostics = diagnostics)
    if (!isV2 && titleText.en.isBlank()) {
      diagnostics += errorDiag(
        code = "MISSING_BILINGUAL_EN",
        path = "manifest.json.title.en",
        messageEn = "Manifest title requires a non-empty English value.",
        messageFa = "عنوان انگلیسی بسته در manifest.json الزامی است.",
      )
    }
    if (titleText.fa.isBlank()) {
      diagnostics += errorDiag(
        code = "MISSING_BILINGUAL_FA",
        path = "manifest.json.title.fa",
        messageEn = "Manifest title requires a non-empty Persian (fa) value.",
        messageFa = "عنوان فارسی بسته در manifest.json الزامی است.",
      )
    }

    val changelogText = parseChangelog(manifest.changelog, diagnostics)

    if (!ContentPackageValidator.isValidIdentifier(manifest.courseId)) {
      diagnostics += errorDiag(
        code = "INVALID_COURSE_ID",
        path = "manifest.json.courseId",
        messageEn = "Manifest courseId '${manifest.courseId}' is missing or invalid.",
        messageFa = "شناسه دوره (courseId) در manifest.json خالی یا نامعتبر است.",
      )
    }

    val manifestModules = manifest.modules.ifEmpty { manifest.courseStructure?.modules.orEmpty() }
    if (manifestModules.isEmpty()) {
      diagnostics += errorDiag(
        code = "EMPTY_MANIFEST_MODULES",
        path = "manifest.json.modules",
        messageEn = "manifest.json does not declare any modules.",
        messageFa = "در فایل manifest.json هیچ ماژولی معرفی نشده است.",
      )
    }

    if (manifest.moduleCount != null && manifest.moduleCount != manifestModules.size) {
      diagnostics += errorDiag(
        code = "MODULE_COUNT_MISMATCH",
        path = "manifest.json.moduleCount",
        messageEn = "Manifest moduleCount=${manifest.moduleCount} does not match declared modules count=${manifestModules.size}.",
        messageFa = "تعداد ماژول اعلام‌شده (${manifest.moduleCount}) با تعداد واقعی ماژول‌ها (${manifestModules.size}) برابر نیست.",
      )
    }

    val seenDeclaredModuleIds = mutableSetOf<String>()
    val seenDeclaredOrders = mutableSetOf<Int>()
    val seenDeclaredFiles = mutableSetOf<String>()
    val parsedModules = mutableListOf<ModularCourseModuleDto>()

    manifestModules.forEachIndexed { idx, ref ->
      val refPath = "manifest.json.modules[$idx]"
      val refModId = ref.moduleId.trim()
      val refFile = ref.file.trim().replace('\\', '/')
      val refSha = ref.sha256.trim().lowercase(Locale.US)

      if (!ContentPackageValidator.isValidIdentifier(refModId)) {
        diagnostics += errorDiag(
          code = "INVALID_MODULE_ID",
          path = "$refPath.moduleId",
          messageEn = "Manifest moduleId '$refModId' is empty or invalid.",
          messageFa = "شناسه ماژول «$refModId» در manifest.json نامعتبر است.",
        )
      } else if (!seenDeclaredModuleIds.add(refModId)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_MODULE_ID",
          path = "$refPath.moduleId",
          messageEn = "Duplicate moduleId '$refModId' in manifest.json.",
          messageFa = "شناسه ماژول «$refModId» در manifest.json تکراری است.",
        )
      }

      if (ref.order < 1) {
        diagnostics += errorDiag(
          code = "INVALID_MODULE_ORDER",
          path = "$refPath.order",
          messageEn = "Module '$refModId' order must be >= 1 (found ${ref.order}).",
          messageFa = "ترتیب ماژول «$refModId» باید حداقل ۱ باشد.",
        )
      } else if (!seenDeclaredOrders.add(ref.order)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_MODULE_ORDER",
          path = "$refPath.order",
          messageEn = "Duplicate module order ${ref.order} in manifest.json.",
          messageFa = "شماره ترتیب ماژول (${ref.order}) در manifest.json تکراری است.",
        )
      }

      if (refFile.isEmpty() ||
        !refFile.startsWith(ZipPackageContract.MODULES_DIRECTORY) ||
        !refFile.endsWith(".json", ignoreCase = true) ||
        ContentPackageValidator.hasProhibitedUriOrTraversal(refFile)
      ) {
        diagnostics += errorDiag(
          code = "INVALID_MODULE_FILE_PATH",
          path = "$refPath.file",
          messageEn = "Module '$refModId' file path '$refFile' must be a safe relative path under modules/*.json.",
          messageFa = "مسیر فایل ماژول «$refModId» باید زیر پوشه modules/*.json باشد.",
        )
      } else if (!seenDeclaredFiles.add(refFile)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_MODULE_FILE",
          path = "$refPath.file",
          messageEn = "Duplicate module file path '$refFile' in manifest.json.",
          messageFa = "مسیر فایل ماژول «$refFile» در manifest.json تکراری است.",
        )
      }

      if (!SHA256_HEX_REGEX.matches(refSha)) {
        diagnostics += errorDiag(
          code = "INVALID_MODULE_SHA256",
          path = "$refPath.sha256",
          messageEn = "Module '$refModId' requires a valid 64-character SHA-256 hex digest in manifest.json.",
          messageFa = "امضای SHA-256 برای ماژول «$refModId» در manifest.json نامعتبر است.",
        )
      }

      val extractedModule = extractedPackage.moduleEntriesByPath[refFile]
      if (extractedModule == null) {
        if (ref.required) {
          diagnostics += errorDiag(
            code = "MISSING_MODULE_FILE",
            path = "$refPath.file",
            messageEn = "Declared module file '$refFile' is missing from the ZIP package.",
            messageFa = "فایل ماژول «$refFile» که در manifest.json معرفی شده در آرشیو ZIP وجود ندارد.",
          )
        }
        return@forEachIndexed
      }

      if (SHA256_HEX_REGEX.matches(refSha) && !extractedModule.sha256Hex.equals(refSha, ignoreCase = true)) {
        diagnostics += errorDiag(
          code = "MODULE_SHA256_MISMATCH",
          path = "$refPath.sha256",
          messageEn = "SHA-256 verification failed for '$refFile' (expected ${refSha.take(12)}…, actual ${extractedModule.sha256Hex.take(12)}…).",
          messageFa = "تطابق امضای SHA-256 برای فایل «$refFile» ناموفق بود؛ فایل تغییر یافته یا ناقص است.",
        )
        return@forEachIndexed
      }

      if (ref.byteSize != null && ref.byteSize > 0L && ref.byteSize != extractedModule.sizeBytes) {
        diagnostics += errorDiag(
          code = "MODULE_SIZE_MISMATCH",
          path = "$refPath.byteSize",
          messageEn = "Byte size mismatch for '$refFile' (declared ${ref.byteSize}, extracted ${extractedModule.sizeBytes}).",
          messageFa = "اندازه بایتی فایل «$refFile» با مقدار ثبت‌شده در manifest.json مطابقت ندارد.",
        )
      }

      val parsedModule = try {
        strictJson.decodeFromString(ModularCourseModuleDto.serializer(), extractedModule.rawJson.trim())
      } catch (e: SerializationException) {
        diagnostics += errorDiag(
          code = "MALFORMED_MODULE_JSON",
          path = refFile,
          messageEn = "Module file '$refFile' failed strict JSON schema parsing: ${e.message?.take(200) ?: "Parse error"}.",
          messageFa = "ساختار JSON فایل «$refFile» نامعتبر است و قابل پردازش نیست.",
        )
        return@forEachIndexed
      } catch (e: IllegalArgumentException) {
        diagnostics += errorDiag(
          code = "MALFORMED_MODULE_JSON",
          path = refFile,
          messageEn = "Unable to decode '$refFile': ${e.message?.take(200) ?: "Parse error"}.",
          messageFa = "خواندن محتوای فایل «$refFile» با خطا مواجه شد.",
        )
        return@forEachIndexed
      }

      if (parsedModule.schemaVersion != manifest.schemaVersion) {
        diagnostics += errorDiag(
          code = "MODULE_SCHEMA_MISMATCH",
          path = "$refFile.schemaVersion",
          messageEn = "Module '$refModId' schemaVersion=${parsedModule.schemaVersion} does not match manifest schemaVersion=${manifest.schemaVersion}.",
          messageFa = "نسخه ساختار ماژول «$refModId» با manifest.json یکسان نیست.",
        )
      }
      if (parsedModule.courseId.trim() != manifest.courseId.trim()) {
        diagnostics += errorDiag(
          code = "MODULE_COURSE_MISMATCH",
          path = "$refFile.courseId",
          messageEn = "Module '$refModId' courseId '${parsedModule.courseId}' does not match manifest courseId '${manifest.courseId}'.",
          messageFa = "شناسه دوره در ماژول «$refModId» با manifest.json همخوانی ندارد.",
        )
      }
      if (parsedModule.moduleId.trim() != refModId) {
        diagnostics += errorDiag(
          code = "MODULE_ID_MISMATCH",
          path = "$refFile.moduleId",
          messageEn = "Module file '$refFile' moduleId '${parsedModule.moduleId}' does not match manifest '$refModId'.",
          messageFa = "شناسه ماژول داخل «$refFile» با manifest.json مطابقت ندارد.",
        )
      }
      if (parsedModule.order != ref.order) {
        diagnostics += errorDiag(
          code = "MODULE_ORDER_MISMATCH",
          path = "$refFile.order",
          messageEn = "Module '$refModId' order=${parsedModule.order} does not match manifest order=${ref.order}.",
          messageFa = "ترتیب ماژول «$refModId» در فایل ماژول با manifest.json یکسان نیست.",
        )
      }
      if (parsedModule.moduleVersion != ref.version) {
        diagnostics += errorDiag(
          code = "MODULE_VERSION_MISMATCH",
          path = "$refFile.moduleVersion",
          messageEn = "Module '$refModId' version=${parsedModule.moduleVersion} does not match manifest version=${ref.version}.",
          messageFa = "نسخه ماژول «$refModId» با مقدار ثبت‌شده در manifest.json مطابقت ندارد.",
        )
      }

      parsedModules += parsedModule
    }

    // Reject unlisted JSON entries in modules/
    val unlistedModuleFiles = extractedPackage.moduleEntriesByPath.keys - seenDeclaredFiles
    unlistedModuleFiles.sorted().forEach { extraPath ->
      diagnostics += errorDiag(
        code = "UNLISTED_MODULE_FILE",
        path = extraPath,
        messageEn = "ZIP archive contains unlisted file '$extraPath' not declared in manifest.json.",
        messageFa = "فایل «$extraPath» در آرشیو ZIP وجود دارد اما در manifest.json ثبت نشده است.",
      )
    }

    val isFullCoursePackage = normalizedPackageType == ZipPackageContract.PACKAGE_TYPE_FULL_COURSE ||
      manifest.isCompleteCourse == true
    val isSingleModulePackage = normalizedPackageType == ZipPackageContract.PACKAGE_TYPE_MODULE

    if (isSingleModulePackage && manifestModules.size != 1) {
      diagnostics += errorDiag(
        code = "INVALID_MODULE_PACKAGE_COUNT",
        path = "manifest.json.modules",
        messageEn = "Standalone module_package ZIP must contain exactly 1 module (found ${manifestModules.size}).",
        messageFa = "بسته تکی ماژول (module_package) باید دقیقاً شامل ۱ ماژول باشد (تعداد فعلی: ${manifestModules.size}).",
      )
    }

    if (isFullCoursePackage) {
      val expectedCompleteIds = (1..12).map { "M%02d".format(Locale.US, it) }
      val actualOrderedIds = manifestModules.sortedBy { it.order }.map { it.moduleId.trim() }
      val expectedOrders = (1..12).toSet()
      if (actualOrderedIds != expectedCompleteIds || seenDeclaredOrders != expectedOrders) {
        diagnostics += errorDiag(
          code = "INCOMPLETE_COURSE_MODULES",
          path = "manifest.json.modules",
          messageEn = "Complete course package requires modules M01..M12 in strict order 1..12.",
          messageFa = "بسته دوره کامل باید شامل هر ۱۲ ماژول M01 تا M12 به ترتیب ۱ تا ۱۲ باشد.",
        )
      }
    } else if (!isSingleModulePackage && seenDeclaredOrders.isNotEmpty()) {
      // Legacy V1 multi-module partial package check
      val expectedOrders = (1..manifestModules.size).toSet()
      if (seenDeclaredOrders != expectedOrders) {
        diagnostics += errorDiag(
          code = "NON_SEQUENTIAL_MODULE_ORDER",
          path = "manifest.json.modules",
          messageEn = "Module order numbers must be sequential 1..${manifestModules.size} without gaps.",
          messageFa = "شماره ترتیب ماژول‌ها در manifest.json باید پیوسته از ۱ تا ${manifestModules.size} باشد.",
        )
      }
    }

    // Validate explicit stages if provided
    val resolvedStages = manifest.stages.ifEmpty { manifest.courseStructure?.stages.orEmpty() }
    if (resolvedStages.isNotEmpty()) {
      validateStages(resolvedStages, seenDeclaredModuleIds, diagnostics)
    }

    // Validate declared manifest assets (existence, path traversal, MIME, size, SHA-256, assetId, unlisted)
    val validatedAssets = validateDeclaredAssets(
      assetsList = manifest.assets,
      availableAssets = extractedPackage.assetEntriesByPath,
      isV2 = isV2,
      diagnostics = diagnostics,
    )

    // Convert modular structures to canonical ContentPackageDto
    val mappingResult = ModularZipToCanonicalMapper.mapToCanonicalPackage(
      manifest = manifest,
      minSupportedAppVersionInt = minAppInt,
      titleText = titleText,
      descriptionText = descriptionText,
      changelogText = changelogText,
      resolvedStages = resolvedStages,
      parsedModules = parsedModules,
      availableAssets = extractedPackage.assetEntriesByPath,
      validatedAssets = validatedAssets,
      preDiagnostics = diagnostics,
    )

    val effectiveFileMeta = (fileMetadata ?: SafSelectedFileMetadata(
      uriString = "",
      displayName = "course_package.zip",
      mimeType = "application/zip",
      sizeBytes = extractedPackage.archiveSizeBytes,
      sha256Checksum = extractedPackage.archiveSha256Hex,
      rawJson = extractedPackage.manifestEntry.rawJson,
      sourceFormat = ContentPackageContract.FORMAT_MODULAR_ZIP,
    )).copy(
      sha256Checksum = extractedPackage.archiveSha256Hex,
      sizeBytes = extractedPackage.archiveSizeBytes,
      sourceFormat = ContentPackageContract.FORMAT_MODULAR_ZIP,
    )

    return baseValidator.validateParsedPackage(
      dto = mappingResult.packageDto,
      fileMetadata = effectiveFileMeta,
      existingDb = existingDb,
      nowMillis = nowMillis,
      fallbackChecksumSha256 = extractedPackage.archiveSha256Hex,
      preDiagnostics = mappingResult.diagnostics,
      stagedAssets = mappingResult.stagedAssets,
      sourceFormat = ContentPackageContract.FORMAT_MODULAR_ZIP,
      sourcePackageType = normalizedPackageType,
    )
  }

  private fun parseAndValidateMinAppVersion(
    element: JsonElement?,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): Int {
    if (element == null) return 1
    val primitive = element as? JsonPrimitive
    if (primitive == null) {
      diagnostics += errorDiag(
        code = "INVALID_MIN_APP_VERSION",
        path = "manifest.json.minSupportedAppVersion",
        messageEn = "minSupportedAppVersion must be an integer or semantic version string.",
        messageFa = "فیلد minSupportedAppVersion باید عدد یا نسخه استاندارد (مانند 1.0.0) باشد.",
      )
      return 1
    }

    val intVal = primitive.intOrNull
    if (intVal != null) return intVal

    val raw = primitive.contentOrNull?.trim().orEmpty()
    val match = SEMVER_REGEX.matchEntire(raw)
    if (match == null) {
      diagnostics += errorDiag(
        code = "INVALID_MIN_APP_VERSION",
        path = "manifest.json.minSupportedAppVersion",
        messageEn = "Invalid minSupportedAppVersion '$raw'. Expected integer or MAJOR.MINOR.PATCH.",
        messageFa = "فرمت حداقل نسخه پشتیبانی‌شده اپلیکیشن («$raw») معتبر نیست.",
      )
      return 1
    }

    val reqTuple = Triple(
      match.groupValues[1].toIntOrNull() ?: 1,
      match.groupValues[2].toIntOrNull() ?: 0,
      match.groupValues[3].toIntOrNull() ?: 0,
    )
    val curParts = SEMVER_REGEX.matchEntire(appVersionName)
    val curTuple = Triple(
      curParts?.groupValues?.get(1)?.toIntOrNull() ?: appVersionCode,
      curParts?.groupValues?.get(2)?.toIntOrNull() ?: 0,
      curParts?.groupValues?.get(3)?.toIntOrNull() ?: 0,
    )

    val isNewerRequired = reqTuple.first > curTuple.first ||
      (reqTuple.first == curTuple.first && reqTuple.second > curTuple.second) ||
      (reqTuple.first == curTuple.first && reqTuple.second == curTuple.second && reqTuple.third > curTuple.third)

    return if (isNewerRequired) {
      maxOf(appVersionCode + 1, reqTuple.first)
    } else {
      reqTuple.first.coerceAtLeast(1)
    }
  }

  private fun parseLocalizedText(
    element: JsonElement?,
    path: String,
    isV2: Boolean,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): LocalizedTextDto {
    if (element == null) return LocalizedTextDto()
    return when (element) {
      is JsonPrimitive -> {
        if (!element.isString) {
          diagnostics += errorDiag(
            code = "INVALID_LOCALIZED_TEXT",
            path = path,
            messageEn = "Expected string or {fa, en} object at $path.",
            messageFa = "ساختار متن در مسیر $path نامعتبر است.",
          )
          LocalizedTextDto()
        } else {
          val text = element.content.trim()
          if (isV2) LocalizedTextDto(fa = text, en = "") else LocalizedTextDto(fa = text, en = text)
        }
      }
      is JsonObject -> {
        val unknownKey = element.keys.firstOrNull { it != "fa" && it != "en" }
        if (unknownKey != null) {
          diagnostics += errorDiag(
            code = "INVALID_LOCALIZED_TEXT",
            path = "$path.$unknownKey",
            messageEn = "Unknown key '$unknownKey' in localized text at $path.",
            messageFa = "کلید ناشناخته «$unknownKey» در متن دوزبانه در مسیر $path وجود دارد.",
          )
        }
        val fa = (element["fa"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
        val en = (element["en"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
        LocalizedTextDto(fa = fa, en = en)
      }
      else -> {
        diagnostics += errorDiag(
          code = "INVALID_LOCALIZED_TEXT",
          path = path,
          messageEn = "Expected bilingual {fa, en} object or text string at $path.",
          messageFa = "ساختار متن دوزبانه در مسیر $path نامعتبر است.",
        )
        LocalizedTextDto()
      }
    }
  }

  private fun parseChangelog(
    element: JsonElement?,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): String {
    if (element == null) return ""
    return when (element) {
      is JsonPrimitive -> element.contentOrNull?.trim().orEmpty()
      is JsonArray -> {
        element.mapIndexedNotNull { idx, item ->
          runCatching {
            strictJson.decodeFromJsonElement(ManifestChangelogEntryDto.serializer(), item)
          }.onFailure {
            diagnostics += errorDiag(
              code = "MALFORMED_CHANGELOG",
              path = "manifest.json.changelog[$idx]",
              messageEn = "Malformed changelog entry at index $idx.",
              messageFa = "ساختار گزارش تغییرات (changelog) در ردیف $idx نامعتبر است.",
            )
          }.getOrNull()?.let { entry ->
            val note = entry.notes.en.trim().ifBlank { entry.notes.fa.trim() }
            val ver = entry.versionName.trim().ifBlank { "v${entry.versionCode}" }
            if (note.isNotBlank()) "$ver: $note" else ver
          }
        }.joinToString("\n")
      }
      else -> ""
    }
  }

  private fun validateStages(
    stages: List<ManifestStageDto>,
    declaredModuleIds: Set<String>,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ) {
    val seenStageIds = mutableSetOf<String>()
    val seenOrders = mutableSetOf<Int>()
    val assignedModuleIds = mutableSetOf<String>()

    stages.forEachIndexed { idx, stage ->
      val sPath = "manifest.json.stages[$idx]"
      val sId = stage.stageId.trim()
      if (!ContentPackageValidator.isValidIdentifier(sId)) {
        diagnostics += errorDiag(
          code = "INVALID_STAGE_ID",
          path = "$sPath.stageId",
          messageEn = "Stage ID '$sId' is empty or invalid.",
          messageFa = "شناسه مرحله «$sId» نامعتبر است.",
        )
      } else if (!seenStageIds.add(sId)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_STAGE_ID",
          path = "$sPath.stageId",
          messageEn = "Duplicate stageId '$sId' in manifest.json.",
          messageFa = "شناسه مرحله «$sId» تکراری است.",
        )
      }
      if (stage.order < 1 || !seenOrders.add(stage.order)) {
        diagnostics += errorDiag(
          code = "INVALID_STAGE_ORDER",
          path = "$sPath.order",
          messageEn = "Stage '$sId' order must be unique and >= 1.",
          messageFa = "ترتیب مرحله «$sId» باید یکتا و حداقل ۱ باشد.",
        )
      }
      stage.moduleIds.forEach { modIdRaw ->
        val modId = modIdRaw.trim()
        if (modId !in declaredModuleIds) {
          diagnostics += errorDiag(
            code = "UNKNOWN_STAGE_MODULE",
            path = "$sPath.moduleIds",
            messageEn = "Stage '$sId' references unknown moduleId '$modId'.",
            messageFa = "مرحله «$sId» به ماژول نامعتبر «$modId» اشاره دارد.",
          )
        } else if (!assignedModuleIds.add(modId)) {
          diagnostics += errorDiag(
            code = "DUPLICATE_STAGE_MODULE_ASSIGNMENT",
            path = "$sPath.moduleIds",
            messageEn = "Module '$modId' is assigned to multiple stages.",
            messageFa = "ماژول «$modId» به چند مرحله مختلف اختصاص داده شده است.",
          )
        }
      }
    }

    val unassigned = declaredModuleIds - assignedModuleIds
    if (unassigned.isNotEmpty()) {
      diagnostics += errorDiag(
        code = "UNASSIGNED_STAGE_MODULES",
        path = "manifest.json.stages",
        messageEn = "Modules not assigned to any stage: ${unassigned.sorted().joinToString(", ")}.",
        messageFa = "ماژول‌های زیر به هیچ مرحله‌ای متصل نشده‌اند: ${unassigned.sorted().joinToString("، ")}.",
      )
    }
  }

  private fun validateDeclaredAssets(
    assetsList: List<JsonElement>,
    availableAssets: Map<String, ExtractedZipAssetEntry>,
    isV2: Boolean,
    diagnostics: MutableList<ImportValidationDiagnostic>,
  ): ValidatedManifestAssets {
    val byPath = linkedMapOf<String, DeclaredZipAsset>()
    val byId = linkedMapOf<String, DeclaredZipAsset>()

    if (assetsList.isEmpty()) {
      availableAssets.keys.sorted().forEach { extra ->
        diagnostics += errorDiag(
          code = "UNLISTED_ASSET_FILE",
          path = extra,
          messageEn = "Asset '$extra' exists in ZIP but is not listed in manifest.json.assets.",
          messageFa = "فایل «$extra» در آرشیو ZIP موجود است اما در فهرست assets مانیفست ثبت نشده است.",
        )
      }
      return ValidatedManifestAssets(byPath, byId)
    }

    val declaredPaths = mutableSetOf<String>()
    val declaredAssetIds = mutableSetOf<String>()

    assetsList.forEachIndexed { idx, elem ->
      val aPath = "manifest.json.assets[$idx]"
      val descriptor = when (elem) {
        is JsonPrimitive -> {
          if (isV2 || !elem.isString) {
            diagnostics += errorDiag(
              code = "MALFORMED_MANIFEST_ASSET",
              path = aPath,
              messageEn = "Asset descriptor at $aPath must be a valid asset metadata object.",
              messageFa = "مشخصات فایل جانبی در مسیر $aPath نامعتبر است.",
            )
            return@forEachIndexed
          }
          ManifestAssetDescriptorDto(path = elem.content.trim())
        }
        is JsonObject -> try {
          strictJson.decodeFromJsonElement(ManifestAssetDescriptorDto.serializer(), elem)
        } catch (e: SerializationException) {
          diagnostics += errorDiag(
            code = "MALFORMED_MANIFEST_ASSET",
            path = aPath,
            messageEn = "Asset descriptor at $aPath failed strict parsing: ${e.message?.take(180) ?: "Invalid asset descriptor"}.",
            messageFa = "ساختار مشخصات فایل جانبی در مسیر $aPath نامعتبر است.",
          )
          return@forEachIndexed
        }
        else -> {
          diagnostics += errorDiag(
            code = "MALFORMED_MANIFEST_ASSET",
            path = aPath,
            messageEn = "Asset descriptor at $aPath must be an object.",
            messageFa = "مشخصات فایل جانبی در مسیر $aPath نامعتبر است.",
          )
          return@forEachIndexed
        }
      }

      val targetPath = descriptor.file.trim().ifBlank { descriptor.path.trim() }.replace('\\', '/')
      if (targetPath.isEmpty() ||
        !targetPath.startsWith(ZipPackageContract.ASSETS_DIRECTORY) ||
        ContentPackageValidator.hasProhibitedUriOrTraversal(targetPath)
      ) {
        diagnostics += errorDiag(
          code = "INVALID_ASSET_PATH",
          path = aPath,
          messageEn = "Declared asset path '$targetPath' must be a safe path inside assets/.",
          messageFa = "مسیر فایل جانبی «$targetPath» باید به صورت امن داخل پوشه assets/ باشد.",
        )
        return@forEachIndexed
      }
      if (!declaredPaths.add(targetPath)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_ASSET_PATH",
          path = aPath,
          messageEn = "Duplicate declared asset path '$targetPath' in manifest.json.assets.",
          messageFa = "مسیر فایل جانبی «$targetPath» در manifest.json تکراری است.",
        )
        return@forEachIndexed
      }

      val assetId = descriptor.assetId.trim()
      if (isV2 && !ContentPackageValidator.isValidIdentifier(assetId)) {
        diagnostics += errorDiag(
          code = "INVALID_ASSET_ID",
          path = "$aPath.assetId",
          messageEn = "Asset '$targetPath' requires a valid non-empty assetId in Standard V2.",
          messageFa = "فایل جانبی «$targetPath» در استاندارد نسخه ۲ باید دارای assetId معتبر باشد.",
        )
      } else if (assetId.isNotEmpty() && !declaredAssetIds.add(assetId)) {
        diagnostics += errorDiag(
          code = "DUPLICATE_ASSET_ID",
          path = "$aPath.assetId",
          messageEn = "Duplicate assetId '$assetId' in manifest.json.assets.",
          messageFa = "شناسه فایل جانبی «$assetId» در manifest.json تکراری است.",
        )
      }

      val mimeType = descriptor.mimeType.trim().lowercase(Locale.US)
      if (isV2) {
        if (mimeType !in ZipPackageContract.V2_ALLOWED_IMAGE_MIME_TYPES) {
          diagnostics += errorDiag(
            code = "INVALID_ASSET_MIME_TYPE",
            path = "$aPath.mimeType",
            messageEn = "Unsupported asset mimeType '${descriptor.mimeType}' for '$targetPath'. Allowed: ${ZipPackageContract.V2_ALLOWED_IMAGE_MIME_TYPES.joinToString(", ")}.",
            messageFa = "نوع MIME فایل «$targetPath» پشتیبانی نمی‌شود (${descriptor.mimeType}). فقط image/png، image/jpeg و image/webp مجاز هستند.",
          )
        } else if (!extensionMatchesMimeType(targetPath, mimeType)) {
          diagnostics += errorDiag(
            code = "ASSET_MIME_EXTENSION_MISMATCH",
            path = "$aPath.mimeType",
            messageEn = "Asset file '$targetPath' extension does not match declared mimeType '$mimeType'.",
            messageFa = "پسوند فایل «$targetPath» با mimeType اعلام‌شده ($mimeType) همخوانی ندارد.",
          )
        }
      }

      val extracted = availableAssets[targetPath]
      if (extracted == null) {
        if (descriptor.required) {
          diagnostics += errorDiag(
            code = "MISSING_DECLARED_ASSET",
            path = aPath,
            messageEn = "Declared asset '$targetPath' is missing from ZIP.",
            messageFa = "فایل جانبی «$targetPath» در آرشیو ZIP یافت نشد.",
          )
        }
        return@forEachIndexed
      }

      val declaredSha = descriptor.sha256.trim().lowercase(Locale.US)
      if (isV2 && !SHA256_HEX_REGEX.matches(declaredSha)) {
        diagnostics += errorDiag(
          code = "INVALID_ASSET_SHA256",
          path = "$aPath.sha256",
          messageEn = "Asset '$targetPath' requires a valid 64-character SHA-256 hex digest in manifest.json.",
          messageFa = "امضای SHA-256 برای فایل «$targetPath» در manifest.json الزامی و نامعتبر است.",
        )
      } else if (declaredSha.isNotEmpty() && !declaredSha.equals(extracted.sha256Hex, ignoreCase = true)) {
        diagnostics += errorDiag(
          code = "ASSET_SHA256_MISMATCH",
          path = "$aPath.sha256",
          messageEn = "SHA-256 verification failed for asset '$targetPath'.",
          messageFa = "تطابق SHA-256 برای فایل «$targetPath» ناموفق بود.",
        )
      }

      val declaredSize = descriptor.sizeBytes ?: descriptor.byteSize
      if (descriptor.sizeBytes != null && descriptor.byteSize != null && descriptor.sizeBytes != descriptor.byteSize) {
        diagnostics += errorDiag(
          code = "ASSET_SIZE_MISMATCH",
          path = "$aPath.sizeBytes",
          messageEn = "Conflicting sizeBytes (${descriptor.sizeBytes}) and byteSize (${descriptor.byteSize}) for '$targetPath'.",
          messageFa = "مقدار sizeBytes و byteSize برای فایل «$targetPath» متناقض است.",
        )
      } else if (declaredSize != null && declaredSize > 0L && declaredSize != extracted.sizeBytes) {
        diagnostics += errorDiag(
          code = "ASSET_SIZE_MISMATCH",
          path = "$aPath.sizeBytes",
          messageEn = "Byte size mismatch for asset '$targetPath' (declared $declaredSize, extracted ${extracted.sizeBytes}).",
          messageFa = "اندازه بایتی فایل «$targetPath» با مقدار ثبت‌شده در manifest.json مطابقت ندارد.",
        )
      }

      val validatedRecord = DeclaredZipAsset(
        assetId = assetId,
        relativePath = targetPath,
        mimeType = mimeType,
        sha256Hex = extracted.sha256Hex,
        sizeBytes = extracted.sizeBytes,
        usedBy = descriptor.usedBy.map { it.trim() }.filter { it.isNotEmpty() },
      )
      byPath[targetPath] = validatedRecord
      if (assetId.isNotEmpty()) {
        byId[assetId] = validatedRecord
      }
    }

    val unlistedAssets = availableAssets.keys - declaredPaths
    unlistedAssets.sorted().forEach { extra ->
      diagnostics += errorDiag(
        code = "UNLISTED_ASSET_FILE",
        path = extra,
        messageEn = "Asset '$extra' exists in ZIP but is not listed in manifest.json.assets.",
        messageFa = "فایل «$extra» در آرشیو ZIP موجود است اما در فهرست assets مانیفست ثبت نشده است.",
      )
    }

    return ValidatedManifestAssets(descriptorsByPath = byPath, descriptorsById = byId)
  }

  private fun extensionMatchesMimeType(path: String, mimeType: String): Boolean {
    val lower = path.lowercase(Locale.US)
    return when (mimeType) {
      "image/png" -> lower.endsWith(".png")
      "image/jpeg" -> lower.endsWith(".jpg") || lower.endsWith(".jpeg")
      "image/webp" -> lower.endsWith(".webp")
      else -> false
    }
  }

  private fun invalidReport(
    fileMetadata: SafSelectedFileMetadata?,
    code: String,
    path: String,
    messageEn: String,
    messageFa: String,
  ): PackageValidationReport {
    return PackageValidationReport(
      verdict = PackageValidationVerdict.INVALID,
      compatibilityStatus = ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE,
      fileMetadata = fileMetadata,
      sourceFormat = ContentPackageContract.FORMAT_MODULAR_ZIP,
      diagnostics = listOf(errorDiag(code, path, messageEn, messageFa)),
    )
  }

  companion object {
    private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")
    private val SEMVER_REGEX = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)$")
  }
}
