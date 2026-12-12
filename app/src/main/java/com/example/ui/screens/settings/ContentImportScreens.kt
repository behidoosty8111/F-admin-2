package com.example.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SecondaryCharcoalButton
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.core.localization.FAdminStrings
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.data.repository.ContentArchitectureReadiness
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.ImportCompatibilityStatus
import com.example.domain.contentimport.ImportValidationDiagnostic
import com.example.domain.contentimport.PackageValidationReport
import com.example.domain.contentimport.PackageValidationVerdict
import com.example.domain.contentimport.SafSelectedFileMetadata
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings
import com.example.ui.viewmodel.JsonImportStage
import com.example.ui.viewmodel.JsonImportUiState
import java.util.Locale

/** Screen 16: Content Management */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContentManagementScreen(
  packages: List<ContentPackageEntity>,
  importHistory: List<ContentImportHistoryEntity>,
  onOpenJsonImport: () -> Unit,
  onBack: () -> Unit,
  versions: List<ContentVersionEntity> = emptyList(),
  revisions: List<ContentRevisionEntity> = emptyList(),
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val language = LocalAppLanguage.current

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.contentMgmtTitle,
        subtitle = strings.contentMgmtSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("content_management_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      item {
        PrimarySapphireButton(
          text = strings.contentOpenJsonImportAction,
          onClick = onOpenJsonImport,
          icon = Icons.Outlined.UploadFile,
          modifier = Modifier.fillMaxWidth(),
          testTag = "content_open_json_import_btn",
        )
      }

      item {
        SectionHeader(title = strings.contentInstalledPackagesTitle)
      }

      if (packages.isEmpty()) {
        item {
          FAdminEmptyState(
            title = strings.contentInstalledEmptyTitle,
            description = strings.contentInstalledEmptyBody,
            icon = Icons.Outlined.FolderZip,
            showVaultArtwork = true,
          )
        }
      } else {
        items(packages, key = { it.packageId }) { pkg ->
          val displayTitle = if (language == AppLanguage.PERSIAN) {
            pkg.titleFa.ifBlank { pkg.title }
          } else {
            pkg.title.ifBlank { pkg.titleFa }
          }
          val displayDesc = if (language == AppLanguage.PERSIAN) {
            pkg.descriptionFa.ifBlank { pkg.description }
          } else {
            pkg.description.ifBlank { pkg.descriptionFa }
          }
          ObsidianCard(
            modifier = Modifier.testTag("installed_package_card_${pkg.packageId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = displayTitle,
                  style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "${pkg.packageKey} · ${pkg.installedVersionName}",
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.InkSecondary,
                )
              }
              StatusPill(text = strings.contentPackageVersionBadge(pkg.installedVersionCode))
            }
            if (displayDesc.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = displayDesc,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                color = FAdminColors.InkSecondary,
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              StatusPill(
                text = strings.contentPackageSchemaLabel(pkg.schemaVersion),
                accentColor = FAdminColors.SapphireAccent,
                containerColor = FAdminColors.SapphireContainer,
              )
              if (pkg.checksumSha256.isNotBlank()) {
                StatusPill(
                  text = strings.contentPackageChecksumLabel(pkg.checksumSha256.take(12)),
                  accentColor = FAdminColors.InkSecondary,
                  containerColor = FAdminColors.CharcoalContainer,
                )
              }
            }
          }
        }
      }

      item {
        SectionHeader(title = strings.contentImportHistoryTitle)
      }

      if (importHistory.isEmpty()) {
        item {
          ObsidianCard {
            Text(
              text = strings.contentImportHistoryEmpty,
              style = MaterialTheme.typography.bodyMedium,
              color = FAdminColors.InkSecondary,
            )
          }
        }
      } else {
        items(importHistory, key = { it.importId }) { entry ->
          val isSuccess = entry.status.equals(ContentPackageContract.STATUS_SUCCEEDED, ignoreCase = true)
          val isSkipped = entry.status.equals(ContentPackageContract.STATUS_SKIPPED_DUPLICATE, ignoreCase = true)
          val pillAccent = when {
            isSuccess -> FAdminColors.EmeraldSuccess
            isSkipped -> FAdminColors.AmberWarning
            else -> FAdminColors.CrimsonError
          }
          val pillContainer = when {
            isSuccess -> FAdminColors.EmeraldContainer
            isSkipped -> FAdminColors.AmberContainer
            else -> FAdminColors.CrimsonContainer
          }
          ObsidianCard(
            modifier = Modifier.testTag("import_history_card_${entry.importId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = entry.sourceFileName,
                  style = MaterialTheme.typography.titleSmall,
                  color = FAdminColors.InkPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = formatImportTimestamp(entry.importedAt, language),
                  style = MaterialTheme.typography.labelSmall,
                  color = FAdminColors.InkMuted,
                )
              }
              StatusPill(
                text = strings.contentImportStatusLabel(entry.status),
                accentColor = pillAccent,
                containerColor = pillContainer,
              )
            }
              Spacer(modifier = Modifier.height(8.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                StatusPill(
                  text = strings.contentImportOperationLabel(entry.operationType),
                  accentColor = FAdminColors.SapphireAccent,
                  containerColor = FAdminColors.SapphireContainer,
                )
                val versionBadgeText = if (
                  !entry.previousVersionName.isNullOrBlank() &&
                  !entry.packageVersionName.isNullOrBlank()
                ) {
                  strings.contentHistoryVersionTransitionLabel(
                    entry.previousVersionName,
                    entry.packageVersionName,
                  )
                } else {
                  entry.packageVersionName
                }
                if (!versionBadgeText.isNullOrBlank()) {
                  StatusPill(
                    text = versionBadgeText,
                    accentColor = FAdminColors.SapphireAccent,
                    containerColor = FAdminColors.CharcoalContainer,
                  )
                }
                if (entry.importedCount > 0) {
                  StatusPill(
                    text = strings.contentHistoryImportedCountLabel(entry.importedCount),
                    accentColor = FAdminColors.EmeraldSuccess,
                    containerColor = FAdminColors.EmeraldContainer,
                  )
                }
                if (entry.updatedCount > 0) {
                  StatusPill(
                    text = strings.contentHistoryUpdatedCountLabel(entry.updatedCount),
                    accentColor = FAdminColors.SapphireAccent,
                    containerColor = FAdminColors.SapphireContainer,
                  )
                }
                if (entry.deprecatedCount > 0) {
                  StatusPill(
                    text = strings.contentHistoryDeprecatedCountLabel(entry.deprecatedCount),
                    accentColor = FAdminColors.AmberWarning,
                    containerColor = FAdminColors.AmberContainer,
                  )
                }
                if (entry.unchangedCount > 0) {
                  StatusPill(
                    text = strings.contentHistoryUnchangedCountLabel(entry.unchangedCount),
                    accentColor = FAdminColors.InkSecondary,
                    containerColor = FAdminColors.CharcoalContainer,
                  )
                }
                if (entry.conflictCount > 0) {
                  StatusPill(
                    text = strings.contentHistoryConflictCountLabel(entry.conflictCount),
                    accentColor = FAdminColors.CrimsonError,
                    containerColor = FAdminColors.CrimsonContainer,
                  )
                }
                if (entry.skippedCount > 0) {
                  StatusPill(
                    text = strings.contentHistorySkippedCountLabel(entry.skippedCount),
                    accentColor = FAdminColors.AmberWarning,
                    containerColor = FAdminColors.AmberContainer,
                  )
                }
              }
              if (!entry.errorDetail.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = entry.errorDetail,
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.CrimsonError,
                )
              } else if (entry.validationSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = strings.contentHistorySummaryLabel(
                    entry.status,
                    entry.operationType.equals(ContentPackageContract.OPERATION_PACKAGE_UPDATE, ignoreCase = true),
                    entry.importedCount,
                    entry.updatedCount,
                    entry.deprecatedCount,
                    entry.unchangedCount,
                    entry.conflictCount,
                    entry.validationSummary,
                  ),
                  style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                  color = FAdminColors.InkSecondary,
                )
              }
            }
          }
        }

      item {
        SectionHeader(
          title = strings.contentVersionHistoryTitle,
          modifier = Modifier.testTag("content_version_history_section"),
        )
      }

      if (versions.isEmpty()) {
        item {
          ObsidianCard {
            Text(
              text = strings.contentVersionHistoryEmpty,
              style = MaterialTheme.typography.bodyMedium,
              color = FAdminColors.InkSecondary,
            )
          }
        }
      } else {
        items(versions, key = { "ver_${it.versionId}" }) { version ->
          PackageVersionHistoryCard(
            version = version,
            strings = strings,
            language = language,
          )
        }
      }

      item {
        SectionHeader(
          title = strings.contentRevisionsTitle,
          modifier = Modifier.testTag("content_revisions_section"),
        )
      }

      if (revisions.isEmpty()) {
        item {
          ObsidianCard {
            Text(
              text = strings.contentRevisionsEmpty,
              style = MaterialTheme.typography.bodyMedium,
              color = FAdminColors.InkSecondary,
            )
          }
        }
      } else {
        items(revisions.take(30), key = { "rev_${it.revisionId}" }) { revision ->
          ContentRevisionLogCard(
            revision = revision,
            strings = strings,
            language = language,
          )
        }
      }
    }
  }
}

/** Screen 17: Offline JSON Package Import */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JsonImportScreen(
  readiness: ContentArchitectureReadiness,
  importState: JsonImportUiState,
  onSelectFileUri: (Uri) -> Unit,
  onRequestConfirmImport: () -> Unit,
  onDismissConfirmDialog: () -> Unit,
  onConfirmImport: () -> Unit,
  onResetImport: () -> Unit,
  onInspectCourses: () -> Unit,
  onInspectLearningPath: () -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val language = LocalAppLanguage.current

  val safLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onSelectFileUri(uri)
    }
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.jsonImportTitle,
        subtitle = strings.jsonImportSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("json_import_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      item {
        SapphireAccentCard {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Lock,
              contentDescription = null,
              tint = FAdminColors.EmeraldSuccess,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.jsonImportSafNoticeTitle,
                style = MaterialTheme.typography.titleMedium,
                color = FAdminColors.InkPrimary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = strings.jsonImportSafNoticeBody,
                style = MaterialTheme.typography.bodySmall,
                color = FAdminColors.InkSecondary,
              )
              Spacer(modifier = Modifier.height(8.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                StatusPill(text = strings.jsonImportSchemaVersionBadge(readiness.supportedSchemaMajorVersion))
                StatusPill(text = strings.jsonImportSafReadyBadge)
              }
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
          val isBusy = importState.stage is JsonImportStage.Validating ||
            importState.stage is JsonImportStage.Importing
          PrimarySapphireButton(
            text = strings.jsonImportSelectFileAction,
            onClick = { safLauncher.launch(readiness.safMimeTypes.toTypedArray()) },
            icon = Icons.Outlined.UploadFile,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth(),
            testTag = "json_import_pick_file_btn",
          )
        }
      }

      when (val stage = importState.stage) {
        JsonImportStage.Idle -> {
          item {
            FAdminEmptyState(
              title = strings.jsonImportPhase3Title,
              description = strings.jsonImportPhase3Body,
              icon = Icons.Outlined.UploadFile,
              showVaultArtwork = true,
            )
          }
          item {
            SectionHeader(title = strings.jsonImportChecklistTitle)
          }
          items(strings.jsonImportChecklistItems) { checklistItem ->
            ObsidianCard(contentPadding = 12.dp) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.CheckCircle,
                  contentDescription = null,
                  tint = FAdminColors.SapphireAccent,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = checklistItem,
                  style = MaterialTheme.typography.bodyMedium,
                  color = FAdminColors.InkPrimary,
                )
              }
            }
          }
        }

        JsonImportStage.Validating -> {
          item {
            ImportProgressCard(
              title = strings.jsonImportValidatingTitle,
              body = strings.jsonImportValidatingBody,
              testTag = "json_import_validating_card",
            )
          }
        }

        is JsonImportStage.Importing -> {
          val isUpdate = stage.report.isPackageUpdate
          item {
            ImportProgressCard(
              title = if (isUpdate) strings.jsonImportUpdatingTitle else strings.jsonImportImportingTitle,
              body = if (isUpdate) strings.jsonImportUpdatingBody else strings.jsonImportImportingBody,
              testTag = "json_import_importing_card",
            )
          }
        }

        is JsonImportStage.FileReadError -> {
          item {
            ObsidianCard(
              containerColor = FAdminColors.CrimsonContainer.copy(alpha = 0.65f),
              borderColor = FAdminColors.CrimsonError.copy(alpha = 0.55f),
              modifier = Modifier.testTag("json_import_read_error_card"),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Icon(
                  imageVector = Icons.Outlined.ErrorOutline,
                  contentDescription = null,
                  tint = FAdminColors.CrimsonError,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = strings.jsonImportReadErrorTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = FAdminColors.CrimsonError,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = if (language == AppLanguage.PERSIAN) stage.failure.messageFa else stage.failure.messageEn,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkPrimary,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "${stage.failure.displayName} · ${strings.safReadErrorCodeLabel(stage.failure.errorCode.name)}",
                    style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkSecondary,
                  )
                }
              }
              Spacer(modifier = Modifier.height(12.dp))
              SecondaryCharcoalButton(
                text = strings.jsonImportChooseAnotherAction,
                onClick = onResetImport,
                modifier = Modifier.fillMaxWidth(),
                testTag = "json_import_reset_btn",
              )
            }
          }
        }

        is JsonImportStage.PreviewReady -> {
          val report = stage.report
          report.fileMetadata?.let { fileMeta ->
            item {
              SelectedFileMetadataCard(fileMeta = fileMeta, strings = strings)
            }
          }
          item {
            ValidationVerdictCard(report = report, strings = strings)
          }
          report.diffResult?.let { diffResult ->
            item {
              PackageUpdateDiffCard(
                diffResult = diffResult,
                changelog = report.changelog,
                installedVersionName = report.installedVersionName,
                installedVersionCode = report.installedVersionCode,
                targetVersionName = report.versionName,
                targetVersionCode = report.versionCode,
                strings = strings,
                language = language,
              )
            }
          }
          item {
            PackagePreviewCard(report = report, strings = strings, language = language)
          }
          if (report.errorDiagnostics.isNotEmpty()) {
            item {
              DiagnosticsSectionCard(
                title = strings.jsonImportErrorsTitle(report.errorDiagnostics.size),
                diagnostics = report.errorDiagnostics,
                isError = true,
                language = language,
                testTag = "json_import_errors_card",
              )
            }
          }
          if (report.warningDiagnostics.isNotEmpty()) {
            item {
              DiagnosticsSectionCard(
                title = strings.jsonImportWarningsTitle(report.warningDiagnostics.size),
                diagnostics = report.warningDiagnostics,
                isError = false,
                language = language,
                testTag = "json_import_warnings_card",
              )
            }
          }
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (!report.isImportAllowed) {
                Text(
                  text = strings.jsonImportConfirmDisabledHint,
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.AmberWarning,
                )
              }
              PrimarySapphireButton(
                text = if (report.isPackageUpdate) {
                  strings.jsonImportUpdateConfirmAction
                } else {
                  strings.jsonImportConfirmAction
                },
                onClick = onRequestConfirmImport,
                enabled = report.isImportAllowed,
                icon = Icons.Outlined.CheckCircle,
                modifier = Modifier.fillMaxWidth(),
                testTag = "json_import_confirm_btn",
              )
              SecondaryCharcoalButton(
                text = strings.jsonImportChooseAnotherAction,
                onClick = onResetImport,
                modifier = Modifier.fillMaxWidth(),
                testTag = "json_import_reset_btn",
              )
            }
          }
        }

        is JsonImportStage.ImportSucceeded -> {
          val report = stage.report
          val pkg = stage.result.packageEntity
          val pkgTitle = if (language == AppLanguage.PERSIAN) {
            pkg.titleFa.ifBlank { pkg.title }
          } else {
            pkg.title.ifBlank { pkg.titleFa }
          }
          val isUpdate = stage.result.isPackageUpdate
          item {
            ObsidianCard(
              containerColor = FAdminColors.EmeraldContainer.copy(alpha = 0.65f),
              borderColor = FAdminColors.EmeraldSuccess.copy(alpha = 0.6f),
              modifier = Modifier.testTag("json_import_success_card"),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.CheckCircle,
                  contentDescription = null,
                  tint = FAdminColors.EmeraldSuccess,
                )
                Text(
                  text = if (isUpdate) strings.jsonImportUpdateSuccessTitle else strings.jsonImportSuccessTitle,
                  style = MaterialTheme.typography.titleMedium,
                  color = FAdminColors.EmeraldSuccess,
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = if (isUpdate) {
                  strings.jsonImportUpdateSuccessBody(
                    pkgTitle,
                    pkg.installedVersionName,
                    stage.result.importedRecordCount,
                    stage.result.updatedRecordCount,
                    stage.result.deprecatedRecordCount,
                    stage.result.unchangedRecordCount,
                  )
                } else {
                  strings.jsonImportSuccessBody(pkgTitle, stage.result.importedRecordCount)
                },
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                color = FAdminColors.InkPrimary,
              )
              Spacer(modifier = Modifier.height(14.dp))
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimarySapphireButton(
                  text = strings.jsonImportInspectCoursesAction,
                  onClick = onInspectCourses,
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "json_import_inspect_courses_btn",
                )
                SecondaryCharcoalButton(
                  text = strings.jsonImportInspectPathAction,
                  onClick = onInspectLearningPath,
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "json_import_inspect_path_btn",
                )
                SecondaryCharcoalButton(
                  text = strings.jsonImportChooseAnotherAction,
                  onClick = onResetImport,
                  modifier = Modifier.fillMaxWidth(),
                  testTag = "json_import_reset_btn",
                )
              }
            }
          }
          report.diffResult?.let { diffResult ->
            item {
              PackageUpdateDiffCard(
                diffResult = diffResult,
                changelog = report.changelog,
                installedVersionName = report.installedVersionName,
                installedVersionCode = report.installedVersionCode,
                targetVersionName = report.versionName,
                targetVersionCode = report.versionCode,
                strings = strings,
                language = language,
              )
            }
          }
          item {
            PackagePreviewCard(report = report, strings = strings, language = language)
          }
        }

        is JsonImportStage.ImportRejectedOrFailed -> {
          item {
            ObsidianCard(
              containerColor = FAdminColors.CrimsonContainer.copy(alpha = 0.65f),
              borderColor = FAdminColors.CrimsonError.copy(alpha = 0.55f),
              modifier = Modifier.testTag("json_import_failure_card"),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Icon(
                  imageVector = Icons.Outlined.ErrorOutline,
                  contentDescription = null,
                  tint = FAdminColors.CrimsonError,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = strings.jsonImportFailureTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = FAdminColors.CrimsonError,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = if (language == AppLanguage.PERSIAN) stage.messageFa else stage.messageEn,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                    color = FAdminColors.InkPrimary,
                    modifier = Modifier.testTag("json_import_failure_message"),
                  )
                }
              }
              Spacer(modifier = Modifier.height(12.dp))
              SecondaryCharcoalButton(
                text = strings.jsonImportChooseAnotherAction,
                onClick = onResetImport,
                modifier = Modifier.fillMaxWidth(),
                testTag = "json_import_reset_btn",
              )
            }
          }
        }
      }
    }
  }

  val previewReport = (importState.stage as? JsonImportStage.PreviewReady)?.report
  if (importState.showConfirmDialog && previewReport != null) {
    val pkgTitle = if (language == AppLanguage.PERSIAN) {
      previewReport.packageTitleFa.ifBlank { previewReport.packageTitle }
    } else {
      previewReport.packageTitle.ifBlank { previewReport.packageTitleFa }
    }
    val isUpdate = previewReport.isPackageUpdate
    val diff = previewReport.diffResult
    AlertDialog(
      onDismissRequest = onDismissConfirmDialog,
      containerColor = FAdminColors.GraphiteSurface,
      titleContentColor = FAdminColors.InkPrimary,
      modifier = Modifier.testTag("json_import_confirm_dialog"),
      title = {
        Text(
          if (isUpdate) strings.jsonImportConfirmUpdateDialogTitle else strings.jsonImportConfirmDialogTitle,
        )
      },
      text = {
        Text(
          text = if (isUpdate && diff != null) {
            strings.jsonImportConfirmUpdateDialogBody(
              pkgTitle,
              previewReport.installedVersionName ?: "v${previewReport.installedVersionCode ?: 1}",
              previewReport.versionName ?: "v${previewReport.versionCode ?: 1}",
              diff.newCount,
              diff.modifiedCount,
              diff.removedCount + diff.newlyDeprecatedCount,
              diff.unchangedCount,
            )
          } else {
            strings.jsonImportConfirmDialogBody(
              pkgTitle,
              previewReport.versionName ?: "1.0",
              previewReport.previewSummary.newRecordsCount,
            )
          },
          style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkSecondary,
        )
      },
      confirmButton = {
        TextButton(
          onClick = onConfirmImport,
          modifier = Modifier.testTag("json_import_dialog_confirm_btn"),
        ) {
          Text(
            if (isUpdate) strings.jsonImportConfirmUpdateProceedAction else strings.jsonImportConfirmProceedAction,
            color = FAdminColors.SapphireAccent,
          )
        }
      },
      dismissButton = {
        TextButton(
          onClick = onDismissConfirmDialog,
          modifier = Modifier.testTag("json_import_dialog_cancel_btn"),
        ) {
          Text(strings.cancelAction, color = FAdminColors.InkSecondary)
        }
      },
    )
  }
}

@Composable
private fun ImportProgressCard(
  title: String,
  body: String,
  testTag: String,
) {
  ObsidianCard(modifier = Modifier.testTag(testTag)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(24.dp),
        color = FAdminColors.SapphireAccent,
        strokeWidth = 2.5.dp,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = FAdminColors.InkPrimary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = body, style = MaterialTheme.typography.bodySmall, color = FAdminColors.InkSecondary)
      }
    }
  }
}

@Composable
private fun SelectedFileMetadataCard(
  fileMeta: SafSelectedFileMetadata,
  strings: FAdminStrings,
) {
  ObsidianCard(modifier = Modifier.testTag("json_import_file_card")) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = FAdminColors.SapphireAccent,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = strings.jsonImportFileInfoTitle,
        style = MaterialTheme.typography.titleSmall,
        color = FAdminColors.InkPrimary,
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    MetaRow(strings.jsonImportFileNameLabel, fileMeta.displayName)
    MetaRow(
      strings.jsonImportFileFormatLabel,
      if (fileMeta.sourceFormat == ContentPackageContract.FORMAT_MODULAR_ZIP) {
        strings.jsonImportFormatZipBadge
      } else {
        strings.jsonImportFormatJsonBadge
      },
    )
    MetaRow(strings.jsonImportFileSizeLabel, formatByteSize(fileMeta.sizeBytes))
    MetaRow(strings.jsonImportFileMimeLabel, fileMeta.mimeType ?: "application/json")
    MetaRow(strings.jsonImportFileChecksumLabel, fileMeta.sha256Checksum.take(24) + "…")
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ValidationVerdictCard(
  report: PackageValidationReport,
  strings: FAdminStrings,
) {
  val (title, accent, container, icon) = when (report.verdict) {
    PackageValidationVerdict.VALID -> QuadResult(
      strings.jsonImportVerdictValidTitle,
      FAdminColors.EmeraldSuccess,
      FAdminColors.EmeraldContainer,
      Icons.Outlined.CheckCircle,
    )
    PackageValidationVerdict.VALID_WITH_WARNINGS -> QuadResult(
      strings.jsonImportVerdictWarningsTitle,
      FAdminColors.AmberWarning,
      FAdminColors.AmberContainer,
      Icons.Outlined.WarningAmber,
    )
    PackageValidationVerdict.INVALID -> QuadResult(
      strings.jsonImportVerdictInvalidTitle,
      FAdminColors.CrimsonError,
      FAdminColors.CrimsonContainer,
      Icons.Outlined.ErrorOutline,
    )
  }

  val compatibilityLabel = when (report.compatibilityStatus) {
    ImportCompatibilityStatus.NEW_PACKAGE -> strings.jsonImportCompatibilityNewBadge
    ImportCompatibilityStatus.EXACT_DUPLICATE -> strings.jsonImportCompatibilityExactDuplicateBadge
    ImportCompatibilityStatus.OLDER_VERSION_REJECTED -> strings.jsonImportCompatibilityOlderRejectedBadge
    ImportCompatibilityStatus.SAME_VERSION_CHECKSUM_CONFLICT -> strings.jsonImportCompatibilityChecksumConflictBadge
    ImportCompatibilityStatus.COMPATIBLE_NEWER_VERSION -> strings.jsonImportCompatibilityNewerUpdateBadge
    ImportCompatibilityStatus.INCOMPATIBLE_PACKAGE -> strings.jsonImportCompatibilityIncompatibleBadge
    ImportCompatibilityStatus.UPDATE_WITH_BLOCKING_CONFLICTS -> strings.jsonImportCompatibilityBlockingConflictsBadge
  }

  ObsidianCard(
    containerColor = container.copy(alpha = 0.65f),
    borderColor = accent.copy(alpha = 0.55f),
    modifier = Modifier.testTag("json_import_verdict_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = accent)
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = accent,
        modifier = Modifier.weight(1f),
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      StatusPill(
        text = compatibilityLabel,
        accentColor = accent,
        containerColor = FAdminColors.ObsidianElevated,
      )
      StatusPill(
        text = strings.jsonImportNewRecordsLabel(report.previewSummary.newRecordsCount),
        accentColor = FAdminColors.SapphireAccent,
        containerColor = FAdminColors.SapphireContainer,
      )
      if (report.previewSummary.modifiedRecordsCount > 0) {
        StatusPill(
          text = strings.jsonImportDiffModifiedLabel(report.previewSummary.modifiedRecordsCount),
          accentColor = FAdminColors.SapphireAccent,
          containerColor = FAdminColors.SapphireContainer,
        )
      }
      if (report.previewSummary.removedRecordsCount + report.previewSummary.deprecatedRecordsCount > 0) {
        StatusPill(
          text = strings.jsonImportDiffDeprecatedLabel(
            report.previewSummary.removedRecordsCount + report.previewSummary.deprecatedRecordsCount,
          ),
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
        )
      }
      if (report.previewSummary.existingMatchingCount > 0 && report.diffResult == null) {
        StatusPill(
          text = strings.jsonImportExistingMatchingLabel(report.previewSummary.existingMatchingCount),
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
        )
      }
      if (report.previewSummary.conflictCount > 0) {
        StatusPill(
          text = strings.jsonImportConflictsCountLabel(report.previewSummary.conflictCount),
          accentColor = FAdminColors.CrimsonError,
          containerColor = FAdminColors.CrimsonContainer,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackagePreviewCard(
  report: PackageValidationReport,
  strings: FAdminStrings,
  language: AppLanguage,
) {
  val summary = report.previewSummary
  val pkgTitle = if (language == AppLanguage.PERSIAN) {
    report.packageTitleFa.ifBlank { report.packageTitle }
  } else {
    report.packageTitle.ifBlank { report.packageTitleFa }
  }
  val pkgDesc = if (language == AppLanguage.PERSIAN) {
    report.packageDescriptionFa.ifBlank { report.packageDescription }
  } else {
    report.packageDescription.ifBlank { report.packageDescriptionFa }
  }

  ObsidianCard(modifier = Modifier.testTag("json_import_preview_card")) {
    Text(
      text = if (report.isPackageUpdate) strings.jsonImportUpdatePreviewTitle else strings.jsonImportPreviewTitle,
      style = MaterialTheme.typography.labelLarge,
      color = FAdminColors.SapphireAccent,
    )
    if (pkgTitle.isNotBlank()) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = pkgTitle,
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkPrimary,
      )
    }
    if (pkgDesc.isNotBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = pkgDesc,
        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
      )
    }
    if (report.versionName != null && report.versionCode != null && report.schemaVersion != null) {
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatusPill(
          text = if (report.sourceFormat == ContentPackageContract.FORMAT_MODULAR_ZIP) {
            strings.jsonImportFormatZipBadge
          } else {
            strings.jsonImportFormatJsonBadge
          },
          accentColor = FAdminColors.SapphireAccent,
          containerColor = FAdminColors.SapphireContainer,
        )
        report.packageType?.takeIf { it.isNotBlank() }?.let { pkgType ->
          StatusPill(
            text = strings.jsonImportPackageTypeLabel(pkgType),
            accentColor = FAdminColors.EmeraldSuccess,
            containerColor = FAdminColors.EmeraldContainer,
          )
        }
        StatusPill(
          text = strings.jsonImportPackageMetaLabel(
            report.versionName,
            report.versionCode,
            report.schemaVersion,
          ),
          accentColor = FAdminColors.InkSecondary,
          containerColor = FAdminColors.CharcoalContainer,
        )
      }
    }
    Spacer(modifier = Modifier.height(10.dp))
    MetaRow(strings.jsonImportCoursesLabel, summary.coursesCount.toString())
    MetaRow(strings.jsonImportLevelsLabel, summary.levelsCount.toString())
    MetaRow(strings.jsonImportModulesLabel, summary.modulesCount.toString())
    MetaRow(strings.jsonImportChaptersLabel, summary.chaptersCount.toString())
    MetaRow(strings.jsonImportLessonsLabel, summary.lessonsCount.toString())
    MetaRow(strings.jsonImportObjectivesLabel, summary.objectivesCount.toString())
    MetaRow(strings.jsonImportBlocksLabel, summary.contentBlocksCount.toString())
    MetaRow(strings.jsonImportExercisesLabel, summary.practicalExercisesCount.toString())
    MetaRow(
      strings.jsonImportAssessmentsLabel,
      "${summary.assessmentsCount} (${strings.jsonImportAssessmentMixLabel(summary.lessonAssessmentsCount, summary.chapterExamsCount)})",
    )
    MetaRow(strings.jsonImportQuestionsLabel, summary.questionsCount.toString())
    MetaRow(strings.jsonImportOptionsLabel, summary.answerOptionsCount.toString())
    if (summary.assetsCount > 0 || report.packageType != null) {
      MetaRow(strings.jsonImportAssetsLabel, summary.assetsCount.toString())
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = strings.jsonImportBilingualCoverageLabel(
        summary.englishLocalizedItemsCount,
        summary.persianLocalizedItemsCount,
      ),
      style = MaterialTheme.typography.labelSmall,
      color = FAdminColors.SapphireAccent,
    )
  }
}

@Composable
private fun DiagnosticsSectionCard(
  title: String,
  diagnostics: List<ImportValidationDiagnostic>,
  isError: Boolean,
  language: AppLanguage,
  testTag: String,
) {
  val accent = if (isError) FAdminColors.CrimsonError else FAdminColors.AmberWarning
  val container = if (isError) FAdminColors.CrimsonContainer else FAdminColors.AmberContainer

  ObsidianCard(
    containerColor = container.copy(alpha = 0.45f),
    borderColor = accent.copy(alpha = 0.45f),
    modifier = Modifier.testTag(testTag),
  ) {
    Text(text = title, style = MaterialTheme.typography.titleSmall, color = accent)
    Spacer(modifier = Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      diagnostics.take(15).forEach { diag ->
        Column {
          Text(
            text = if (language == AppLanguage.PERSIAN) diag.messageFa else diag.messageEn,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkPrimary,
          )
          Text(
            text = "${diag.code} · ${diag.path}",
            style = MaterialTheme.typography.labelSmall,
            color = FAdminColors.InkMuted,
          )
        }
      }
    }
  }
}

@Composable
private fun MetaRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = FAdminColors.InkSecondary,
      modifier = Modifier
        .weight(1f)
        .padding(end = 12.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content),
      color = FAdminColors.InkPrimary,
      textAlign = TextAlign.End,
    )
  }
}

private fun formatByteSize(bytes: Long): String {
  return when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
  }
}

private fun formatImportTimestamp(millis: Long, language: AppLanguage): String =
  formatContentTimestamp(millis, language)

private data class QuadResult<A, B, C, D>(
  val first: A,
  val second: B,
  val third: C,
  val fourth: D,
)
