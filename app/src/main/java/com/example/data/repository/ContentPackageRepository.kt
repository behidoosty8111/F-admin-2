package com.example.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.dao.ContentManagementDao
import com.example.data.local.db.dao.CurriculumDao
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ContentPackageValidator
import com.example.domain.contentimport.ExistingDatabaseImportContext
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.PackageValidationReport
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafJsonFileReader
import com.example.domain.contentimport.SafReadResult
import com.example.domain.contentimport.SafSelectedFileMetadata
import kotlinx.coroutines.flow.Flow

data class ContentArchitectureReadiness(
  val supportedSchemaMajorVersion: Int = ContentPackageContract.SUPPORTED_SCHEMA_VERSION,
  val safMimeTypes: List<String> = listOf("application/json", "text/plain", "*/*"),
  val requiresChecksumVerification: Boolean = true,
  val preservesUserProgressOnUpdate: Boolean = true,
  val importEnginePhase: Int = 3,
  val maxPackageSizeMb: Int = (ContentPackageContract.MAX_PACKAGE_BYTES / (1024L * 1024L)).toInt(),
)

sealed interface SafPackageValidationOutcome {
  data class ReadFailure(val failure: SafReadResult.Failure) : SafPackageValidationOutcome
  data class Validated(val report: PackageValidationReport) : SafPackageValidationOutcome
}

sealed interface PackageImportExecutionResult {
  data class Succeeded(
    val packageEntity: ContentPackageEntity,
    val importedRecordCount: Int,
    val warningCount: Int,
    val historyEntryId: Long,
  ) : PackageImportExecutionResult

  data class Rejected(
    val report: PackageValidationReport,
    val messageEn: String,
    val messageFa: String,
    val historyEntryId: Long?,
  ) : PackageImportExecutionResult

  data class Failed(
    val sourceFileName: String,
    val messageEn: String,
    val messageFa: String,
    val historyEntryId: Long?,
  ) : PackageImportExecutionResult
}

class ContentPackageRepository(
  private val contentManagementDao: ContentManagementDao,
  private val curriculumDao: CurriculumDao? = null,
  private val database: FAdminDatabase? = null,
  private val safJsonFileReader: SafJsonFileReader? = null,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val validator: ContentPackageValidator = ContentPackageValidator(),
) {
  val readiness: ContentArchitectureReadiness = ContentArchitectureReadiness()

  fun observePackages(): Flow<List<ContentPackageEntity>> =
    contentManagementDao.observeContentPackages()

  fun observeVersions(): Flow<List<ContentVersionEntity>> =
    contentManagementDao.observeContentVersions()

  fun observeImportHistory(): Flow<List<ContentImportHistoryEntity>> =
    contentManagementDao.observeImportHistory()

  suspend fun readAndValidateSafUri(
    uri: Uri,
    recordFailureInHistory: Boolean = true,
  ): SafPackageValidationOutcome {
    val reader = safJsonFileReader ?: return SafPackageValidationOutcome.ReadFailure(
      SafReadResult.Failure(
        errorCode = com.example.domain.contentimport.SafReadErrorCode.IO_ERROR,
        uriString = uri.toString(),
        displayName = uri.lastPathSegment ?: "package.json",
        mimeType = null,
        sizeBytes = null,
        messageEn = "Offline SAF file reader is not configured.",
        messageFa = "خواننده فایل آفلاین SAF پیکربندی نشده است.",
      )
    )

    return when (val readResult = reader.readJsonFile(uri)) {
      is SafReadResult.Failure -> {
        if (recordFailureInHistory) {
          recordRejectedOrFailedHistory(
            packageId = null,
            packageKey = null,
            sourceFileName = readResult.displayName,
            sourceUri = readResult.uriString,
            status = ContentPackageContract.STATUS_FAILED,
            schemaVersion = null,
            packageVersionCode = null,
            packageVersionName = null,
            checksumSha256 = "",
            skippedCount = 0,
            warningCount = 0,
            errorDetail = readResult.messageEn,
            validationSummary = "File read rejected (${readResult.errorCode.name})",
          )
        }
        SafPackageValidationOutcome.ReadFailure(readResult)
      }
      is SafReadResult.Success -> {
        val report = validateJsonContent(
          rawJson = readResult.metadata.rawJson,
          fileMetadata = readResult.metadata,
        )
        if (recordFailureInHistory && !report.isImportAllowed) {
          val historyStatus = when (report.compatibilityStatus) {
            ImportCompatibilityStatus.ALREADY_INSTALLED_EXACT_VERSION ->
              ContentPackageContract.STATUS_SKIPPED_DUPLICATE
            else -> ContentPackageContract.STATUS_REJECTED_INVALID
          }
          val existingPkgId = report.packageId?.takeIf {
            contentManagementDao.getContentPackageByIdOnce(it) != null
          }
          recordRejectedOrFailedHistory(
            packageId = existingPkgId,
            packageKey = report.packageKey,
            sourceFileName = readResult.metadata.displayName,
            sourceUri = readResult.metadata.uriString,
            status = historyStatus,
            schemaVersion = report.schemaVersion,
            packageVersionCode = report.versionCode,
            packageVersionName = report.versionName,
            checksumSha256 = readResult.metadata.sha256Checksum,
            skippedCount = report.previewSummary.totalCurriculumEntities,
            warningCount = report.warningDiagnostics.size,
            errorDetail = report.errorDiagnostics.firstOrNull()?.messageEn
              ?: "Pre-import validation failed",
            validationSummary = buildValidationSummary(report),
          )
        }
        SafPackageValidationOutcome.Validated(report)
      }
    }
  }

  suspend fun validateJsonContent(
    rawJson: String,
    fileMetadata: SafSelectedFileMetadata? = null,
  ): PackageValidationReport {
    val existingContext = loadExistingDatabaseContext()
    return validator.validateRawJson(
      rawJson = rawJson,
      fileMetadata = fileMetadata,
      existingDb = existingContext,
      nowMillis = clockMillis().coerceAtLeast(1L),
    )
  }

  suspend fun importValidatedPackage(
    report: PackageValidationReport,
    beforeCommitTestHook: (suspend () -> Unit)? = null,
  ): PackageImportExecutionResult {
    val fileMeta = report.fileMetadata
    val sourceFileName = fileMeta?.displayName ?: "${report.packageId ?: "package"}.json"
    val sourceUri = fileMeta?.uriString.orEmpty()

    if (!report.isImportAllowed || report.validatedBundle == null) {
      val historyStatus = when (report.compatibilityStatus) {
        ImportCompatibilityStatus.ALREADY_INSTALLED_EXACT_VERSION ->
          ContentPackageContract.STATUS_SKIPPED_DUPLICATE
        else -> ContentPackageContract.STATUS_REJECTED_INVALID
      }
      val existingPkgId = report.packageId?.takeIf {
        contentManagementDao.getContentPackageByIdOnce(it) != null
      }
      val firstError = report.errorDiagnostics.firstOrNull()
      val historyId = recordRejectedOrFailedHistory(
        packageId = existingPkgId,
        packageKey = report.packageKey,
        sourceFileName = sourceFileName,
        sourceUri = sourceUri,
        status = historyStatus,
        schemaVersion = report.schemaVersion,
        packageVersionCode = report.versionCode,
        packageVersionName = report.versionName,
        checksumSha256 = fileMeta?.sha256Checksum.orEmpty(),
        skippedCount = report.previewSummary.totalCurriculumEntities,
        warningCount = report.warningDiagnostics.size,
        errorDetail = firstError?.messageEn ?: "Package validation rejected before database mutation.",
        validationSummary = buildValidationSummary(report),
      )
      return PackageImportExecutionResult.Rejected(
        report = report,
        messageEn = firstError?.messageEn ?: "Package failed pre-import validation.",
        messageFa = firstError?.messageFa ?: "بسته آموزشی پیش از ورود به پایگاه‌داده رد شد.",
        historyEntryId = historyId,
      )
    }

    val db = database
    val cDao = curriculumDao
    if (db == null || cDao == null) {
      val msgEn = "Curriculum database is not wired to ContentPackageRepository."
      val msgFa = "پایگاه‌داده برنامه درسی به مخزن بسته‌ها متصل نیست."
      val historyId = recordRejectedOrFailedHistory(
        packageId = null,
        packageKey = report.packageKey,
        sourceFileName = sourceFileName,
        sourceUri = sourceUri,
        status = ContentPackageContract.STATUS_FAILED,
        schemaVersion = report.schemaVersion,
        packageVersionCode = report.versionCode,
        packageVersionName = report.versionName,
        checksumSha256 = fileMeta?.sha256Checksum.orEmpty(),
        skippedCount = report.previewSummary.totalCurriculumEntities,
        warningCount = report.warningDiagnostics.size,
        errorDetail = msgEn,
        validationSummary = buildValidationSummary(report),
      )
      return PackageImportExecutionResult.Failed(
        sourceFileName = sourceFileName,
        messageEn = msgEn,
        messageFa = msgFa,
        historyEntryId = historyId,
      )
    }

    val bundle = report.validatedBundle
    val now = clockMillis().coerceAtLeast(1L)
    val stampedPackage = bundle.packageEntity.copy(
      installedAt = now,
      updatedAt = now,
    )
    val stampedVersion = bundle.versionEntity.copy(recordedAt = now)
    val totalEntities = bundle.totalCurriculumRecordCount
    val warningsCount = report.warningDiagnostics.size

    return try {
      val historyId = db.withTransaction {
        // Re-check inside transaction so concurrent or stale validations never overwrite existing data.
        val existingById = contentManagementDao.getContentPackageByIdOnce(stampedPackage.packageId)
        val existingByKey = contentManagementDao.getContentPackageByKeyOnce(stampedPackage.packageKey)
        check(existingById == null && existingByKey == null) {
          "Package '${stampedPackage.packageId}' or key '${stampedPackage.packageKey}' already exists in local database."
        }

        // Strict parent-before-child relational insertion.
        // Uses OnConflictStrategy.ABORT so any PK collision rolls back atomically without CASCADE deletes.
        contentManagementDao.insertContentPackageStrict(stampedPackage)
        contentManagementDao.insertContentVersion(stampedVersion)

        if (bundle.courses.isNotEmpty()) cDao.insertCoursesStrict(bundle.courses)
        if (bundle.levels.isNotEmpty()) cDao.insertLevelsStrict(bundle.levels)
        if (bundle.modules.isNotEmpty()) cDao.insertModulesStrict(bundle.modules)
        if (bundle.chapters.isNotEmpty()) cDao.insertChaptersStrict(bundle.chapters)
        if (bundle.lessons.isNotEmpty()) cDao.insertLessonsStrict(bundle.lessons)
        if (bundle.objectives.isNotEmpty()) cDao.insertLearningObjectivesStrict(bundle.objectives)
        if (bundle.contents.isNotEmpty()) cDao.insertLessonContentsStrict(bundle.contents)
        if (bundle.exercises.isNotEmpty()) cDao.insertPracticalExercisesStrict(bundle.exercises)
        if (bundle.assessments.isNotEmpty()) cDao.insertAssessmentsStrict(bundle.assessments)
        if (bundle.questions.isNotEmpty()) cDao.insertQuestionsStrict(bundle.questions)
        if (bundle.options.isNotEmpty()) cDao.insertAnswerOptionsStrict(bundle.options)

        beforeCommitTestHook?.invoke()

        contentManagementDao.insertImportHistory(
          ContentImportHistoryEntity(
            packageId = stampedPackage.packageId,
            sourceFileName = sourceFileName,
            sourceUri = sourceUri,
            status = ContentPackageContract.STATUS_SUCCEEDED,
            schemaVersion = stampedPackage.schemaVersion,
            packageVersionName = stampedPackage.installedVersionName,
            errorDetail = null,
            importedAt = now,
            packageKey = stampedPackage.packageKey,
            packageVersionCode = stampedPackage.installedVersionCode,
            checksumSha256 = stampedPackage.checksumSha256,
            importedCount = totalEntities,
            skippedCount = 0,
            warningCount = warningsCount,
            validationSummary = buildValidationSummary(report),
          )
        )
      }

      PackageImportExecutionResult.Succeeded(
        packageEntity = stampedPackage,
        importedRecordCount = totalEntities,
        warningCount = warningsCount,
        historyEntryId = historyId,
      )
    } catch (e: Exception) {
      val detail = e.message?.take(300) ?: e::class.java.simpleName
      val historyId = runCatching {
        recordRejectedOrFailedHistory(
          packageId = null,
          packageKey = stampedPackage.packageKey,
          sourceFileName = sourceFileName,
          sourceUri = sourceUri,
          status = ContentPackageContract.STATUS_FAILED,
          schemaVersion = stampedPackage.schemaVersion,
          packageVersionCode = stampedPackage.installedVersionCode,
          packageVersionName = stampedPackage.installedVersionName,
          checksumSha256 = stampedPackage.checksumSha256,
          skippedCount = totalEntities,
          warningCount = warningsCount,
          errorDetail = "Transactional import rolled back: $detail",
          validationSummary = buildValidationSummary(report),
        )
      }.getOrNull()

      PackageImportExecutionResult.Failed(
        sourceFileName = sourceFileName,
        messageEn = "Import failed and rolled back cleanly with zero partial writes: $detail",
        messageFa = "ورود بسته با خطا متوقف شد و تمام تغییرات به صورت ایمن به حالت قبل بازگردانده شدند.",
        historyEntryId = historyId,
      )
    }
  }

  private suspend fun loadExistingDatabaseContext(): ExistingDatabaseImportContext {
    val packages = contentManagementDao.getAllContentPackagesOnce()
    val cDao = curriculumDao ?: return ExistingDatabaseImportContext(installedPackages = packages)
    return ExistingDatabaseImportContext(
      installedPackages = packages,
      existingCourseIds = cDao.getAllCourseIdsOnce().toSet(),
      existingLevelIds = cDao.getAllLevelIdsOnce().toSet(),
      existingModuleIds = cDao.getAllModuleIdsOnce().toSet(),
      existingChapterIds = cDao.getAllChapterIdsOnce().toSet(),
      existingLessonIds = cDao.getAllLessonIdsOnce().toSet(),
      existingObjectiveIds = cDao.getAllObjectiveIdsOnce().toSet(),
      existingContentIds = cDao.getAllContentIdsOnce().toSet(),
      existingExerciseIds = cDao.getAllExerciseIdsOnce().toSet(),
      existingAssessmentIds = cDao.getAllAssessmentIdsOnce().toSet(),
      existingQuestionIds = cDao.getAllQuestionIdsOnce().toSet(),
      existingOptionIds = cDao.getAllOptionIdsOnce().toSet(),
    )
  }

  private suspend fun recordRejectedOrFailedHistory(
    packageId: String?,
    packageKey: String?,
    sourceFileName: String,
    sourceUri: String,
    status: String,
    schemaVersion: Int?,
    packageVersionCode: Int?,
    packageVersionName: String?,
    checksumSha256: String,
    skippedCount: Int,
    warningCount: Int,
    errorDetail: String,
    validationSummary: String,
  ): Long {
    return contentManagementDao.insertImportHistory(
      ContentImportHistoryEntity(
        packageId = packageId,
        sourceFileName = sourceFileName,
        sourceUri = sourceUri,
        status = status,
        schemaVersion = schemaVersion,
        packageVersionName = packageVersionName,
        errorDetail = errorDetail,
        importedAt = clockMillis().coerceAtLeast(1L),
        packageKey = packageKey,
        packageVersionCode = packageVersionCode,
        checksumSha256 = checksumSha256,
        importedCount = 0,
        skippedCount = skippedCount,
        warningCount = warningCount,
        validationSummary = validationSummary,
      )
    )
  }

  private fun buildValidationSummary(report: PackageValidationReport): String {
    val summary = report.previewSummary
    val verdictLabel = when (report.verdict) {
      PackageValidationVerdict.VALID -> "VALID"
      PackageValidationVerdict.VALID_WITH_WARNINGS -> "VALID_WITH_WARNINGS"
      PackageValidationVerdict.INVALID -> "INVALID"
    }
    return "$verdictLabel · courses=${summary.coursesCount}, levels=${summary.levelsCount}, " +
      "chapters=${summary.chaptersCount}, lessons=${summary.lessonsCount}, " +
      "assessments=${summary.assessmentsCount}, warnings=${report.warningDiagnostics.size}, " +
      "errors=${report.errorDiagnostics.size}"
  }
}
