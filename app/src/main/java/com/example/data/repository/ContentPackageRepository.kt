package com.example.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.db.FAdminDatabase
import com.example.data.local.db.dao.ContentManagementDao
import com.example.data.local.db.dao.CurriculumDao
import com.example.data.local.db.dao.LearnerProgressDao
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.domain.assessment.AssessmentJsonCodec
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ContentPackageValidator
import com.example.domain.contentimport.ExistingDatabaseImportContext
import com.example.domain.contentimport.ExistingPackageCurriculumSnapshot
import com.example.domain.contentimport.ExtractedZipPackageData
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.ModularZipPackageValidator
import com.example.domain.contentimport.PackageValidationReport
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafJsonFileReader
import com.example.domain.contentimport.SafPackageReadResult
import com.example.domain.contentimport.SafPackageReader
import com.example.domain.contentimport.SafReadResult
import com.example.domain.contentimport.SafSelectedFileMetadata
import com.example.domain.contentimport.StagedPackageAsset
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class ContentArchitectureReadiness(
  val supportedSchemaMajorVersion: Int = ContentPackageContract.SUPPORTED_SCHEMA_VERSION,
  val safMimeTypes: List<String> = listOf(
    "application/zip",
    "application/x-zip-compressed",
    "application/json",
    "text/plain",
    "*/*",
  ),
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
    val isPackageUpdate: Boolean = false,
    val updatedRecordCount: Int = 0,
    val deprecatedRecordCount: Int = 0,
    val unchangedRecordCount: Int = 0,
    val previousVersionCode: Int? = null,
    val previousVersionName: String? = null,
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
  private val learnerProgressDao: LearnerProgressDao? = database?.learnerProgressDao(),
  private val modularZipValidator: ModularZipPackageValidator = ModularZipPackageValidator(baseValidator = validator),
  private val importedAssetsRootDir: File? = null,
) {
  val readiness: ContentArchitectureReadiness = ContentArchitectureReadiness()

  fun observePackages(): Flow<List<ContentPackageEntity>> =
    contentManagementDao.observeContentPackages()

  fun observeVersions(): Flow<List<ContentVersionEntity>> =
    contentManagementDao.observeContentVersions()

  fun observeRevisions(): Flow<List<ContentRevisionEntity>> =
    contentManagementDao.observeContentRevisions()

  fun observeRevisionsForPackage(packageId: String): Flow<List<ContentRevisionEntity>> =
    contentManagementDao.observeRevisionsForPackage(packageId)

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

    val readResult: SafPackageReadResult = if (reader is SafPackageReader) {
      reader.readPackageFile(uri)
    } else {
      when (val legacy = reader.readJsonFile(uri)) {
        is SafReadResult.Failure -> SafPackageReadResult.Failure(legacy)
        is SafReadResult.Success -> SafPackageReadResult.SingleJson(legacy.metadata)
      }
    }

    return when (readResult) {
      is SafPackageReadResult.Failure -> {
        val failure = readResult.failure
        if (recordFailureInHistory) {
          recordRejectedOrFailedHistory(
            packageId = null,
            packageKey = null,
            sourceFileName = failure.displayName,
            sourceUri = failure.uriString,
            status = ContentPackageContract.STATUS_FAILED,
            schemaVersion = null,
            packageVersionCode = null,
            packageVersionName = null,
            checksumSha256 = "",
            skippedCount = 0,
            warningCount = 0,
            errorDetail = failure.messageEn,
            validationSummary = "File read rejected (${failure.errorCode.name})",
          )
        }
        SafPackageValidationOutcome.ReadFailure(failure)
      }

      is SafPackageReadResult.SingleJson -> {
        val report = validateJsonContent(
          rawJson = readResult.metadata.rawJson,
          fileMetadata = readResult.metadata,
        )
        recordInvalidValidationIfNeeded(
          report = report,
          metadata = readResult.metadata,
          recordFailureInHistory = recordFailureInHistory,
        )
        SafPackageValidationOutcome.Validated(report)
      }

      is SafPackageReadResult.ModularZip -> {
        val report = validateExtractedZipPackage(
          extractedPackage = readResult.extractedPackage,
          fileMetadata = readResult.metadata,
        )
        recordInvalidValidationIfNeeded(
          report = report,
          metadata = readResult.metadata,
          recordFailureInHistory = recordFailureInHistory,
        )
        SafPackageValidationOutcome.Validated(report)
      }
    }
  }

  private suspend fun recordInvalidValidationIfNeeded(
    report: PackageValidationReport,
    metadata: SafSelectedFileMetadata,
    recordFailureInHistory: Boolean,
  ) {
    if (recordFailureInHistory && !report.isImportAllowed) {
      val historyStatus = when (report.compatibilityStatus) {
        ImportCompatibilityStatus.EXACT_DUPLICATE ->
          ContentPackageContract.STATUS_SKIPPED_DUPLICATE
        else -> ContentPackageContract.STATUS_REJECTED_INVALID
      }
      val existingPkgId = report.packageId?.takeIf {
        contentManagementDao.getContentPackageByIdOnce(it) != null
      }
      recordRejectedOrFailedHistory(
        packageId = existingPkgId,
        packageKey = report.packageKey,
        sourceFileName = metadata.displayName,
        sourceUri = metadata.uriString,
        status = historyStatus,
        schemaVersion = report.schemaVersion,
        packageVersionCode = report.versionCode,
        packageVersionName = report.versionName,
        checksumSha256 = metadata.sha256Checksum,
        skippedCount = report.previewSummary.totalCurriculumEntities,
        warningCount = report.warningDiagnostics.size,
        errorDetail = report.errorDiagnostics.firstOrNull()?.messageEn
          ?: "Pre-import validation failed",
        validationSummary = buildValidationSummary(report),
        operationType = if (report.isPackageUpdate) {
          ContentPackageContract.OPERATION_PACKAGE_UPDATE
        } else {
          ContentPackageContract.OPERATION_INITIAL_INSTALL
        },
        previousVersionCode = report.installedVersionCode,
        previousVersionName = report.installedVersionName,
        conflictCount = report.previewSummary.conflictCount,
      )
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

  suspend fun validateExtractedZipPackage(
    extractedPackage: ExtractedZipPackageData,
    fileMetadata: SafSelectedFileMetadata? = null,
  ): PackageValidationReport {
    val existingContext = loadExistingDatabaseContext()
    return modularZipValidator.validateExtractedZipPackage(
      extractedPackage = extractedPackage,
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
    val effectiveChecksum = report.effectiveChecksumSha256.ifBlank { fileMeta?.sha256Checksum.orEmpty() }

    if (!report.isImportAllowed || report.validatedBundle == null) {
      val historyStatus = when (report.compatibilityStatus) {
        ImportCompatibilityStatus.EXACT_DUPLICATE ->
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
        checksumSha256 = effectiveChecksum,
        skippedCount = report.previewSummary.totalCurriculumEntities,
        warningCount = report.warningDiagnostics.size,
        errorDetail = firstError?.messageEn ?: "Package validation rejected before database mutation.",
        validationSummary = buildValidationSummary(report),
        operationType = if (report.isPackageUpdate) {
          ContentPackageContract.OPERATION_PACKAGE_UPDATE
        } else {
          ContentPackageContract.OPERATION_INITIAL_INSTALL
        },
        previousVersionCode = report.installedVersionCode,
        previousVersionName = report.installedVersionName,
        conflictCount = report.previewSummary.conflictCount,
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
        checksumSha256 = effectiveChecksum,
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
    val warningsCount = report.warningDiagnostics.size

    return if (report.compatibilityStatus == ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION) {
      executePackageUpdateTransaction(
        db = db,
        cDao = cDao,
        report = report,
        sourceFileName = sourceFileName,
        sourceUri = sourceUri,
        now = now,
        warningsCount = warningsCount,
        beforeCommitTestHook = beforeCommitTestHook,
      )
    } else {
      executeInitialInstallTransaction(
        db = db,
        cDao = cDao,
        report = report,
        sourceFileName = sourceFileName,
        sourceUri = sourceUri,
        now = now,
        warningsCount = warningsCount,
        beforeCommitTestHook = beforeCommitTestHook,
      )
    }
  }

  private suspend fun executeInitialInstallTransaction(
    db: FAdminDatabase,
    cDao: CurriculumDao,
    report: PackageValidationReport,
    sourceFileName: String,
    sourceUri: String,
    now: Long,
    warningsCount: Int,
    beforeCommitTestHook: (suspend () -> Unit)?,
  ): PackageImportExecutionResult {
    val bundle = requireNotNull(report.validatedBundle)
    val stampedPackage = bundle.packageEntity.copy(
      installedAt = now,
      updatedAt = now,
    )
    val stampedVersion = bundle.versionEntity.copy(
      recordedAt = now,
      operationType = ContentPackageContract.OPERATION_INITIAL_INSTALL,
      status = ContentPackageContract.VERSION_STATUS_APPLIED,
    )
    val totalEntities = bundle.totalCurriculumRecordCount

    val assetTxn = importedAssetsRootDir?.let { PersistedAssetTransaction(it) }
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

        if (bundle.stagedAssets.isNotEmpty()) {
          assetTxn?.stageAndWrite(bundle.stagedAssets)
        }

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
            operationType = ContentPackageContract.OPERATION_INITIAL_INSTALL,
          )
        )
      }

      PackageImportExecutionResult.Succeeded(
        packageEntity = stampedPackage,
        importedRecordCount = totalEntities,
        warningCount = warningsCount,
        historyEntryId = historyId,
        isPackageUpdate = false,
      )
    } catch (e: Exception) {
      assetTxn?.rollback()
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
          operationType = ContentPackageContract.OPERATION_INITIAL_INSTALL,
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

  private suspend fun executePackageUpdateTransaction(
    db: FAdminDatabase,
    cDao: CurriculumDao,
    report: PackageValidationReport,
    sourceFileName: String,
    sourceUri: String,
    now: Long,
    warningsCount: Int,
    beforeCommitTestHook: (suspend () -> Unit)?,
  ): PackageImportExecutionResult {
    val bundle = requireNotNull(report.validatedBundle)
    val diff = requireNotNull(bundle.diffResult ?: report.diffResult)
    val plan = diff.mutationPlan
    val targetVersionCode = bundle.packageEntity.installedVersionCode

    val assetTxn = importedAssetsRootDir?.let { PersistedAssetTransaction(it) }
    return try {
      lateinit var persistedPackage: ContentPackageEntity
      var prevVersionCode = 0
      var prevVersionName = ""

      val historyId = db.withTransaction {
        // Re-verify installed package version inside transaction to guard against stale previews.
        val existingById = contentManagementDao.getContentPackageByIdOnce(bundle.packageEntity.packageId)
        val existingByKey = contentManagementDao.getContentPackageByKeyOnce(bundle.packageEntity.packageKey)
        check(existingById != null && existingByKey != null && existingById.packageId == existingByKey.packageId) {
          "Installed package '${bundle.packageEntity.packageId}' is missing or has a key mismatch."
        }
        check(targetVersionCode > existingById.installedVersionCode) {
          "Downgrade or duplicate version blocked inside transaction: installed=${existingById.installedVersionCode}, target=$targetVersionCode."
        }
        if (report.installedVersionCode != null && existingById.installedVersionCode != report.installedVersionCode) {
          throw IllegalStateException(
            "Package version changed concurrently (expected v${report.installedVersionCode}, found v${existingById.installedVersionCode})."
          )
        }

        prevVersionCode = existingById.installedVersionCode
        prevVersionName = existingById.installedVersionName

        // Protect historical assessments BEFORE mutating/deprecating any questions or options:
        // Backfill immutable questionSnapshotsJson on any past attempt lacking a snapshot.
        backfillMissingAttemptSnapshots(
          cDao = cDao,
          packageId = existingById.packageId,
          additionalAssessmentIds = plan.affectedAssessmentIds,
        )

        // Invalidate only unsubmitted in-progress sessions whose questions/options or scoring rules changed.
        // Completed AssessmentAttemptEntity records are NEVER deleted or modified.
        learnerProgressDao?.let { lpDao ->
          for (asmtId in plan.assessmentQuestionsOrOptionsChangedIds) {
            lpDao.deleteActiveAssessmentSession(asmtId)
          }
        }

        persistedPackage = bundle.packageEntity.copy(
          installedAt = existingById.installedAt,
          updatedAt = now,
          isActive = true,
        )
        val stampedVersion = bundle.versionEntity.copy(
          recordedAt = now,
          operationType = ContentPackageContract.OPERATION_PACKAGE_UPDATE,
          status = ContentPackageContract.VERSION_STATUS_APPLIED,
        )

        contentManagementDao.updateContentPackage(persistedPackage)
        contentManagementDao.insertContentVersion(stampedVersion)

        // 1. Non-destructive parent-before-child inserts (ABORT) and @Update updates (never triggers ON DELETE CASCADE)
        if (plan.insertCourses.isNotEmpty()) cDao.insertCoursesStrict(plan.insertCourses)
        if (plan.updateCourses.isNotEmpty()) cDao.updateCourses(plan.updateCourses)

        if (plan.insertLevels.isNotEmpty()) cDao.insertLevelsStrict(plan.insertLevels)
        if (plan.updateLevels.isNotEmpty()) cDao.updateLevels(plan.updateLevels)

        if (plan.insertModules.isNotEmpty()) cDao.insertModulesStrict(plan.insertModules)
        if (plan.updateModules.isNotEmpty()) cDao.updateModules(plan.updateModules)

        if (plan.insertChapters.isNotEmpty()) cDao.insertChaptersStrict(plan.insertChapters)
        if (plan.updateChapters.isNotEmpty()) cDao.updateChapters(plan.updateChapters)

        if (plan.insertLessons.isNotEmpty()) cDao.insertLessonsStrict(plan.insertLessons)
        if (plan.updateLessons.isNotEmpty()) cDao.updateLessons(plan.updateLessons)

        if (plan.insertObjectives.isNotEmpty()) cDao.insertLearningObjectivesStrict(plan.insertObjectives)
        if (plan.updateObjectives.isNotEmpty()) cDao.updateLearningObjectives(plan.updateObjectives)

        if (plan.insertContents.isNotEmpty()) cDao.insertLessonContentsStrict(plan.insertContents)
        if (plan.updateContents.isNotEmpty()) cDao.updateLessonContents(plan.updateContents)

        if (plan.insertExercises.isNotEmpty()) cDao.insertPracticalExercisesStrict(plan.insertExercises)
        if (plan.updateExercises.isNotEmpty()) cDao.updatePracticalExercises(plan.updateExercises)

        if (plan.insertAssessments.isNotEmpty()) cDao.insertAssessmentsStrict(plan.insertAssessments)
        if (plan.updateAssessments.isNotEmpty()) cDao.updateAssessments(plan.updateAssessments)

        if (plan.insertQuestions.isNotEmpty()) cDao.insertQuestionsStrict(plan.insertQuestions)
        if (plan.updateQuestions.isNotEmpty()) cDao.updateQuestions(plan.updateQuestions)

        if (plan.insertOptions.isNotEmpty()) cDao.insertAnswerOptionsStrict(plan.insertOptions)
        if (plan.updateOptions.isNotEmpty()) cDao.updateAnswerOptions(plan.updateOptions)

        // 2. Non-destructive child-before-parent deprecations (records preserved in DB for learner history/notes/attempts)
        deprecateChunked(plan.deprecateOptionIds) { cDao.deprecateAnswerOptions(it, targetVersionCode) }
        deprecateChunked(plan.deprecateQuestionIds) { cDao.deprecateQuestions(it, targetVersionCode) }
        deprecateChunked(plan.deprecateAssessmentIds) { cDao.deprecateAssessments(it, targetVersionCode) }
        deprecateChunked(plan.deprecateExerciseIds) { cDao.deprecatePracticalExercises(it, targetVersionCode) }
        deprecateChunked(plan.deprecateContentIds) { cDao.deprecateLessonContents(it, targetVersionCode) }
        deprecateChunked(plan.deprecateObjectiveIds) { cDao.deprecateObjectives(it, targetVersionCode) }
        deprecateChunked(plan.deprecateLessonIds) { cDao.deprecateLessons(it, targetVersionCode) }
        deprecateChunked(plan.deprecateChapterIds) { cDao.deprecateChapters(it, targetVersionCode) }
        deprecateChunked(plan.deprecateModuleIds) { cDao.deprecateModules(it, targetVersionCode) }
        deprecateChunked(plan.deprecateLevelIds) { cDao.deprecateLevels(it, targetVersionCode) }
        deprecateChunked(plan.deprecateCourseIds) { cDao.deprecateCourses(it, targetVersionCode) }

        // 3. Persist per-entity revision history
        if (plan.revisions.isNotEmpty()) {
          val stampedRevisions = plan.revisions.map { it.copy(recordedAt = now) }
          contentManagementDao.insertContentRevisions(stampedRevisions)
        }

        beforeCommitTestHook?.invoke()

        if (bundle.stagedAssets.isNotEmpty()) {
          assetTxn?.stageAndWrite(bundle.stagedAssets)
        }

        contentManagementDao.insertImportHistory(
          ContentImportHistoryEntity(
            packageId = persistedPackage.packageId,
            sourceFileName = sourceFileName,
            sourceUri = sourceUri,
            status = ContentPackageContract.STATUS_SUCCEEDED,
            schemaVersion = persistedPackage.schemaVersion,
            packageVersionName = persistedPackage.installedVersionName,
            errorDetail = null,
            importedAt = now,
            packageKey = persistedPackage.packageKey,
            packageVersionCode = persistedPackage.installedVersionCode,
            checksumSha256 = persistedPackage.checksumSha256,
            importedCount = diff.newCount,
            skippedCount = 0,
            warningCount = warningsCount,
            validationSummary = buildValidationSummary(report),
            operationType = ContentPackageContract.OPERATION_PACKAGE_UPDATE,
            previousVersionCode = prevVersionCode,
            previousVersionName = prevVersionName,
            updatedCount = diff.modifiedCount,
            deprecatedCount = diff.newlyDeprecatedCount,
            unchangedCount = diff.unchangedCount,
            conflictCount = 0,
          )
        )
      }

      PackageImportExecutionResult.Succeeded(
        packageEntity = persistedPackage,
        importedRecordCount = diff.newCount,
        warningCount = warningsCount,
        historyEntryId = historyId,
        isPackageUpdate = true,
        updatedRecordCount = diff.modifiedCount,
        deprecatedRecordCount = diff.newlyDeprecatedCount,
        unchangedRecordCount = diff.unchangedCount,
        previousVersionCode = prevVersionCode,
        previousVersionName = prevVersionName,
      )
    } catch (e: Exception) {
      assetTxn?.rollback()
      val detail = e.message?.take(300) ?: e::class.java.simpleName
      val safePkgId = runCatching {
        contentManagementDao.getContentPackageByIdOnce(bundle.packageEntity.packageId)?.packageId
      }.getOrNull()
      val historyId = runCatching {
        recordRejectedOrFailedHistory(
          packageId = safePkgId,
          packageKey = bundle.packageEntity.packageKey,
          sourceFileName = sourceFileName,
          sourceUri = sourceUri,
          status = ContentPackageContract.STATUS_FAILED,
          schemaVersion = bundle.packageEntity.schemaVersion,
          packageVersionCode = targetVersionCode,
          packageVersionName = bundle.packageEntity.installedVersionName,
          checksumSha256 = bundle.packageEntity.checksumSha256,
          skippedCount = report.previewSummary.totalCurriculumEntities,
          warningCount = warningsCount,
          errorDetail = "Transactional update rolled back: $detail",
          validationSummary = buildValidationSummary(report),
          operationType = ContentPackageContract.OPERATION_PACKAGE_UPDATE,
          previousVersionCode = report.installedVersionCode,
          previousVersionName = report.installedVersionName,
          conflictCount = diff.conflictCount,
        )
      }.getOrNull()

      PackageImportExecutionResult.Failed(
        sourceFileName = sourceFileName,
        messageEn = "Update failed and rolled back cleanly with zero partial writes: $detail",
        messageFa = "به‌روزرسانی بسته با خطا متوقف شد و تمام تغییرات به صورت کامل به نسخه قبل بازگردانده شدند.",
        historyEntryId = historyId,
      )
    }
  }

  private suspend fun backfillMissingAttemptSnapshots(
    cDao: CurriculumDao,
    packageId: String,
    additionalAssessmentIds: Set<String>,
  ) {
    val lpDao = learnerProgressDao ?: return
    val existingPackageAssessments = cDao.getAssessmentsForPackageOnce(packageId).map { it.assessmentId }
    val allIds = (existingPackageAssessments + additionalAssessmentIds).distinct()
    if (allIds.isEmpty()) return

    val attemptsToCheck = mutableListOf<com.example.data.local.db.entity.AssessmentAttemptEntity>()
    allIds.chunked(500).forEach { chunk ->
      attemptsToCheck += lpDao.getAttemptsForAssessmentsOnce(chunk)
    }

    val blankSnapshotAttempts = attemptsToCheck.filter { it.questionSnapshotsJson.isBlank() }
    if (blankSnapshotAttempts.isEmpty()) return

    val questionsCache = mutableMapOf<String, List<com.example.data.local.db.entity.QuestionEntity>>()
    val optionsCache = mutableMapOf<String, List<com.example.data.local.db.entity.AnswerOptionEntity>>()

    for (attempt in blankSnapshotAttempts) {
      val qList = questionsCache.getOrPut(attempt.assessmentId) {
        cDao.getAllQuestionsIncludingInactiveOnce(attempt.assessmentId)
      }
      val oList = optionsCache.getOrPut(attempt.assessmentId) {
        cDao.getAllOptionsIncludingInactiveOnce(attempt.assessmentId)
      }
      if (qList.isEmpty()) continue
      val snapshots = AssessmentJsonCodec.buildQuestionSnapshotsFromEntities(
        assessmentId = attempt.assessmentId,
        questions = qList,
        options = oList,
        questionOrder = AssessmentJsonCodec.decodeQuestionOrder(attempt.questionOrderJson),
      )
      val encoded = AssessmentJsonCodec.encodeQuestionSnapshots(snapshots)
      if (encoded.isNotBlank()) {
        lpDao.updateAttemptQuestionSnapshot(attempt.attemptId, encoded)
      }
    }
  }

  private suspend fun deprecateChunked(
    ids: List<String>,
    action: suspend (List<String>) -> Unit,
  ) {
    if (ids.isEmpty()) return
    ids.chunked(500).forEach { chunk -> action(chunk) }
  }

  private suspend fun loadExistingDatabaseContext(): ExistingDatabaseImportContext {
    val packages = contentManagementDao.getAllContentPackagesOnce()
    val cDao = curriculumDao ?: return ExistingDatabaseImportContext(installedPackages = packages)
    val snapshotsById = packages.associate { pkg ->
      pkg.packageId to ExistingPackageCurriculumSnapshot(
        packageEntity = pkg,
        courses = cDao.getCoursesForPackageOnce(pkg.packageId),
        levels = cDao.getLevelsForPackageOnce(pkg.packageId),
        modules = cDao.getModulesForPackageOnce(pkg.packageId),
        chapters = cDao.getChaptersForPackageOnce(pkg.packageId),
        lessons = cDao.getLessonsForPackageOnce(pkg.packageId),
        objectives = cDao.getObjectivesForPackageOnce(pkg.packageId),
        contents = cDao.getLessonContentsForPackageOnce(pkg.packageId),
        exercises = cDao.getPracticalExercisesForPackageOnce(pkg.packageId),
        assessments = cDao.getAssessmentsForPackageOnce(pkg.packageId),
        questions = cDao.getQuestionsForPackageOnce(pkg.packageId),
        options = cDao.getOptionsForPackageOnce(pkg.packageId),
      )
    }
    return ExistingDatabaseImportContext(
      installedPackages = packages,
      packageSnapshotsById = snapshotsById,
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
    operationType: String = ContentPackageContract.OPERATION_INITIAL_INSTALL,
    previousVersionCode: Int? = null,
    previousVersionName: String? = null,
    conflictCount: Int = 0,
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
        operationType = operationType,
        previousVersionCode = previousVersionCode,
        previousVersionName = previousVersionName,
        conflictCount = conflictCount,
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
    return if (report.isPackageUpdate) {
      "$verdictLabel (${report.compatibilityStatus.name}) · format=${report.sourceFormat} · new=${summary.newRecordsCount}, " +
        "modified=${summary.modifiedRecordsCount}, unchanged=${summary.unchangedRecordsCount}, " +
        "deprecated=${summary.deprecatedRecordsCount}, conflicts=${summary.conflictCount}, " +
        "warnings=${report.warningDiagnostics.size}"
    } else {
      "$verdictLabel · format=${report.sourceFormat} · courses=${summary.coursesCount}, levels=${summary.levelsCount}, " +
        "chapters=${summary.chaptersCount}, lessons=${summary.lessonsCount}, " +
        "assessments=${summary.assessmentsCount}, warnings=${report.warningDiagnostics.size}, " +
        "errors=${report.errorDiagnostics.size}"
    }
  }

  private class PersistedAssetTransaction(
    private val rootDir: File,
  ) {
    private val createdFiles = mutableListOf<File>()
    private val previousContents = linkedMapOf<File, ByteArray>()
    private val jsonCodec = Json { encodeDefaults = true }

    fun stageAndWrite(assets: List<StagedPackageAsset>) {
      if (!rootDir.exists()) {
        rootDir.mkdirs()
      }
      val canonicalRoot = rootDir.canonicalFile
      val rootPrefix = canonicalRoot.path.let {
        if (it.endsWith(File.separator)) it else it + File.separator
      }

      val indexFile = File(canonicalRoot, ASSET_INDEX_FILE_NAME).canonicalFile
      require(indexFile.path.startsWith(rootPrefix)) {
        "Asset index file escapes imported asset root."
      }
      val existingIndex = loadAssetIndex(indexFile).toMutableMap()
      var indexDirty = false

      for (asset in assets) {
        val normalizedRel = asset.relativePath.replace('\\', '/').trimStart('/')
        require(
          normalizedRel.isNotBlank() &&
            !normalizedRel.contains("..") &&
            !normalizedRel.contains(':')
        ) {
          "Unsafe staged asset path '${asset.relativePath}'."
        }
        val target = File(canonicalRoot, normalizedRel).canonicalFile
        require(target.path.startsWith(rootPrefix)) {
          "Staged asset escapes imported asset root: '${asset.relativePath}'."
        }
        target.parentFile?.let { parent ->
          if (!parent.exists()) {
            parent.mkdirs()
          }
        }
        if (target.exists() && target.isFile && !previousContents.containsKey(target)) {
          previousContents[target] = target.readBytes()
        } else if (!target.exists()) {
          createdFiles += target
        }
        target.writeBytes(asset.bytes)

        val cleanAssetId = asset.assetId.trim()
        if (cleanAssetId.isNotEmpty() && existingIndex[cleanAssetId] != normalizedRel) {
          existingIndex[cleanAssetId] = normalizedRel
          indexDirty = true
        }
      }

      if (indexDirty) {
        if (indexFile.exists() && indexFile.isFile && !previousContents.containsKey(indexFile)) {
          previousContents[indexFile] = indexFile.readBytes()
        } else if (!indexFile.exists()) {
          createdFiles += indexFile
        }
        indexFile.writeText(jsonCodec.encodeToString(existingIndex))
      }
    }

    private fun loadAssetIndex(indexFile: File): Map<String, String> {
      if (!indexFile.exists() || !indexFile.isFile) return emptyMap()
      return runCatching {
        jsonCodec.decodeFromString<Map<String, String>>(indexFile.readText())
      }.getOrDefault(emptyMap())
    }

    fun rollback() {
      for (file in createdFiles.asReversed()) {
        runCatching { file.delete() }
      }
      for ((file, bytes) in previousContents) {
        runCatching { file.writeBytes(bytes) }
      }
    }

    companion object {
      const val ASSET_INDEX_FILE_NAME = "asset_index.json"
    }
  }
}
