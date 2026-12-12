package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.core.localization.FAdminStrings
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.domain.contentimport.ContentPackageContract
import com.example.domain.contentimport.DiffChangeType
import com.example.domain.contentimport.PackageDiffResult
import com.example.ui.theme.FAdminColors
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PackageUpdateDiffCard(
  diffResult: PackageDiffResult,
  changelog: String,
  installedVersionName: String?,
  installedVersionCode: Int?,
  targetVersionName: String?,
  targetVersionCode: Int?,
  strings: FAdminStrings,
  language: AppLanguage,
) {
  ObsidianCard(
    containerColor = FAdminColors.ObsidianElevated,
    borderColor = if (diffResult.hasBlockingConflicts) {
      FAdminColors.CrimsonError.copy(alpha = 0.55f)
    } else {
      FAdminColors.SapphireAccent.copy(alpha = 0.4f)
    },
    modifier = Modifier.testTag("json_import_diff_card"),
  ) {
    Text(
      text = strings.jsonImportDiffCardTitle,
      style = MaterialTheme.typography.titleMedium,
      color = FAdminColors.InkPrimary,
    )
    if (installedVersionName != null && installedVersionCode != null && targetVersionName != null && targetVersionCode != null) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = strings.jsonImportVersionTransitionLabel(
          installedVersionName,
          installedVersionCode,
          targetVersionName,
          targetVersionCode,
        ),
        style = MaterialTheme.typography.labelMedium,
        color = FAdminColors.SapphireAccent,
        modifier = Modifier.testTag("json_import_version_transition"),
      )
    }
    if (changelog.isNotBlank()) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = strings.jsonImportChangelogTitle,
        style = MaterialTheme.typography.labelSmall,
        color = FAdminColors.InkMuted,
      )
      Text(
        text = changelog,
        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
        modifier = Modifier.testTag("json_import_changelog_text"),
      )
    }
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      StatusPill(
        text = strings.jsonImportDiffNewLabel(diffResult.newCount),
        accentColor = FAdminColors.EmeraldSuccess,
        containerColor = FAdminColors.EmeraldContainer,
      )
      StatusPill(
        text = strings.jsonImportDiffModifiedLabel(diffResult.modifiedCount),
        accentColor = FAdminColors.SapphireAccent,
        containerColor = FAdminColors.SapphireContainer,
      )
      StatusPill(
        text = strings.jsonImportDiffUnchangedLabel(diffResult.unchangedCount),
        accentColor = FAdminColors.InkSecondary,
        containerColor = FAdminColors.CharcoalContainer,
      )
      if (diffResult.removedCount > 0) {
        StatusPill(
          text = strings.jsonImportDiffRemovedLabel(diffResult.removedCount),
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
        )
      }
      if (diffResult.deprecatedCount > 0) {
        StatusPill(
          text = strings.jsonImportDiffDeprecatedLabel(diffResult.deprecatedCount),
          accentColor = FAdminColors.AmberWarning,
          containerColor = FAdminColors.AmberContainer,
        )
      }
      if (diffResult.conflictCount > 0) {
        StatusPill(
          text = strings.jsonImportDiffConflictsLabel(diffResult.conflictCount),
          accentColor = FAdminColors.CrimsonError,
          containerColor = FAdminColors.CrimsonContainer,
        )
      }
    }

    val interestingEntries = diffResult.nonUnchangedEntries
    if (interestingEntries.isNotEmpty()) {
      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider(color = FAdminColors.SlateBorder)
      Spacer(modifier = Modifier.height(10.dp))
      val previewCap = 20
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        interestingEntries.take(previewCap).forEach { entry ->
          val (accent, container) = diffColors(entry.changeType)
          val titleText = if (language == AppLanguage.PERSIAN) {
            entry.titleFa.ifBlank { entry.titleEn }
          } else {
            entry.titleEn.ifBlank { entry.titleFa }
          }
          val summaryText = if (language == AppLanguage.PERSIAN) {
            entry.summaryFa.ifBlank { entry.summaryEn }
          } else {
            entry.summaryEn.ifBlank { entry.summaryFa }
          }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("diff_entry_${entry.entityId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${strings.jsonImportDiffEntityLabel(entry.entityType.storageKey)} · ${entry.entityId}",
                style = MaterialTheme.typography.labelMedium,
                color = FAdminColors.InkPrimary,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              StatusPill(
                text = strings.jsonImportDiffChangeLabel(entry.changeType.storageKey),
                accentColor = accent,
                containerColor = container,
              )
            }
            if (titleText.isNotBlank()) {
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = titleText,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                color = FAdminColors.InkPrimary,
              )
            }
            Text(
              text = summaryText,
              style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
              color = FAdminColors.InkSecondary,
            )
          }
        }
        if (interestingEntries.size > previewCap) {
          Text(
            text = strings.jsonImportDiffMoreItemsLabel(interestingEntries.size - previewCap),
            style = MaterialTheme.typography.labelSmall,
            color = FAdminColors.InkMuted,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PackageVersionHistoryCard(
  version: ContentVersionEntity,
  strings: FAdminStrings,
  language: AppLanguage,
) {
  val isApplied = version.status.equals(ContentPackageContract.VERSION_STATUS_APPLIED, ignoreCase = true)
  val accent = if (isApplied) FAdminColors.EmeraldSuccess else FAdminColors.CrimsonError
  val container = if (isApplied) FAdminColors.EmeraldContainer else FAdminColors.CrimsonContainer
  ObsidianCard(
    modifier = Modifier.testTag("content_version_card_${version.versionId}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = "${version.packageId} · ${version.versionName}",
          style = MaterialTheme.typography.titleSmall,
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = formatContentTimestamp(version.recordedAt, language),
          style = MaterialTheme.typography.labelSmall,
          color = FAdminColors.InkMuted,
        )
      }
      StatusPill(
        text = strings.contentPackageVersionBadge(version.versionCode),
        accentColor = accent,
        containerColor = container,
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      StatusPill(
        text = strings.contentImportOperationLabel(version.operationType),
        accentColor = FAdminColors.SapphireAccent,
        containerColor = FAdminColors.SapphireContainer,
      )
      StatusPill(
        text = strings.contentPackageSchemaLabel(version.schemaVersion),
        accentColor = FAdminColors.InkSecondary,
        containerColor = FAdminColors.CharcoalContainer,
      )
      if (version.checksumSha256.isNotBlank()) {
        StatusPill(
          text = strings.contentPackageChecksumLabel(version.checksumSha256.take(12)),
          accentColor = FAdminColors.InkSecondary,
          containerColor = FAdminColors.CharcoalContainer,
        )
      }
    }
    if (version.changelog.isNotBlank()) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = strings.contentChangelogPrefix(version.changelog),
        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContentRevisionLogCard(
  revision: ContentRevisionEntity,
  strings: FAdminStrings,
  language: AppLanguage,
) {
  val parsedChange = DiffChangeType.entries.firstOrNull {
    it.storageKey.equals(revision.changeType, ignoreCase = true)
  } ?: DiffChangeType.MODIFIED
  val (accent, container) = diffColors(parsedChange)
  ObsidianCard(
    contentPadding = 12.dp,
    modifier = Modifier.testTag("content_revision_card_${revision.revisionId}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${strings.jsonImportDiffEntityLabel(revision.entityType)} · ${revision.entityId}",
        style = MaterialTheme.typography.titleSmall,
        color = FAdminColors.InkPrimary,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      StatusPill(
        text = strings.jsonImportDiffChangeLabel(revision.changeType),
        accentColor = accent,
        containerColor = container,
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = strings.contentRevisionSummaryLabel(
        revision.changeType,
        revision.entityType,
        revision.entityId,
        revision.previousVersionCode,
        revision.versionCode,
        revision.summary,
      ),
      style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
      color = FAdminColors.InkSecondary,
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      StatusPill(
        text = strings.contentRevisionVersionLabel(revision.previousVersionCode, revision.versionCode),
        accentColor = FAdminColors.SapphireAccent,
        containerColor = FAdminColors.CharcoalContainer,
      )
      Text(
        text = formatContentTimestamp(revision.recordedAt, language),
        style = MaterialTheme.typography.labelSmall,
        color = FAdminColors.InkMuted,
        modifier = Modifier.align(Alignment.CenterVertically),
      )
    }
  }
}

private fun diffColors(changeType: DiffChangeType): Pair<Color, Color> = when (changeType) {
  DiffChangeType.NEW -> FAdminColors.EmeraldSuccess to FAdminColors.EmeraldContainer
  DiffChangeType.MODIFIED -> FAdminColors.SapphireAccent to FAdminColors.SapphireContainer
  DiffChangeType.REMOVED,
  DiffChangeType.DEPRECATED -> FAdminColors.AmberWarning to FAdminColors.AmberContainer
  DiffChangeType.CONFLICT -> FAdminColors.CrimsonError to FAdminColors.CrimsonContainer
  DiffChangeType.UNCHANGED -> FAdminColors.InkSecondary to FAdminColors.CharcoalContainer
}

internal fun formatContentTimestamp(millis: Long, language: AppLanguage): String {
  val locale = if (language == AppLanguage.PERSIAN) Locale.forLanguageTag("fa-IR") else Locale.US
  return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
    .format(Date(millis))
}
