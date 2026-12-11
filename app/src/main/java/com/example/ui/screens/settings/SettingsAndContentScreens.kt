package com.example.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAlert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.designsystem.components.FAdminEmptyState
import com.example.core.designsystem.components.FAdminSubScreenTopBar
import com.example.core.designsystem.components.FAdminTextField
import com.example.core.designsystem.components.NavigationListRow
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.SapphireAccentCard
import com.example.core.designsystem.components.SecondaryCharcoalButton
import com.example.core.designsystem.components.SectionHeader
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.data.local.datastore.StudyPreferences
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.data.repository.ContentArchitectureReadiness
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings
import java.util.Locale

/** Screen 13: Notifications and Reminders */
@Composable
fun RemindersScreen(
  reminders: List<ReminderEntity>,
  onAddReminder: (title: String, hour: Int, minute: Int) -> Unit,
  onUpdateReminder: (reminderId: Long, title: String, hour: Int, minute: Int) -> Unit,
  onToggleReminder: (reminderId: Long, enabled: Boolean) -> Unit,
  onDeleteReminder: (reminderId: Long) -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val context = LocalContext.current

  var showAddDialog by remember { mutableStateOf(false) }
  var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }
  var permissionDeniedOnce by remember { mutableStateOf(false) }
  var hasNotificationPermission by remember {
    mutableStateOf(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    )
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasNotificationPermission = granted
    if (!granted) {
      permissionDeniedOnce = true
    }
  }

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.remindersTitle,
        subtitle = strings.remindersSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("reminders_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        item {
          ObsidianCard(
            containerColor = if (hasNotificationPermission) {
              FAdminColors.EmeraldContainer.copy(alpha = 0.55f)
            } else {
              FAdminColors.CharcoalContainer
            },
            borderColor = if (hasNotificationPermission) {
              FAdminColors.EmeraldSuccess.copy(alpha = 0.5f)
            } else {
              FAdminColors.SlateBorder
            },
          ) {
            Text(
              text = strings.remindersPermissionTitle,
              style = MaterialTheme.typography.titleMedium,
              color = FAdminColors.InkPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = when {
                hasNotificationPermission -> strings.remindersPermissionGranted
                permissionDeniedOnce -> strings.remindersPermissionDeniedBanner
                else -> strings.remindersPermissionBody
              },
              style = MaterialTheme.typography.bodySmall,
              color = if (permissionDeniedOnce && !hasNotificationPermission) {
                FAdminColors.AmberWarning
              } else {
                FAdminColors.InkSecondary
              },
            )
            if (!hasNotificationPermission) {
              Spacer(modifier = Modifier.height(10.dp))
              SecondaryCharcoalButton(
                text = strings.remindersPermissionGrant,
                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              )
            }
          }
        }
      }

      item {
        PrimarySapphireButton(
          text = strings.remindersAddAction,
          onClick = { showAddDialog = true },
          icon = Icons.Outlined.AddAlert,
          modifier = Modifier.fillMaxWidth(),
          testTag = "reminders_add_btn",
        )
      }

      if (reminders.isEmpty()) {
        item {
          FAdminEmptyState(
            title = strings.remindersEmptyTitle,
            description = strings.remindersEmptyBody,
            icon = Icons.Outlined.NotificationsActive,
          )
        }
      } else {
        items(reminders, key = { it.reminderId }) { reminder ->
          ObsidianCard(
            onClick = { editingReminder = reminder },
            contentPadding = 14.dp,
            modifier = Modifier.testTag("reminder_card_${reminder.reminderId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = FAdminColors.SapphireAccent,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = reminder.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = FAdminColors.InkPrimary,
                )
                Text(
                  text = String.format(
                    Locale.US,
                    "%02d:%02d",
                    reminder.hourOfDay,
                    reminder.minuteOfHour,
                  ),
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.SapphireAccent,
                )
              }
              IconButton(
                onClick = { editingReminder = reminder },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("reminder_edit_btn_${reminder.reminderId}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Edit,
                  contentDescription = strings.remindersEditAction,
                  tint = FAdminColors.InkSecondary,
                )
              }
              Switch(
                checked = reminder.isEnabled,
                onCheckedChange = { onToggleReminder(reminder.reminderId, it) },
                colors = SwitchDefaults.colors(
                  checkedThumbColor = FAdminColors.ObsidianDeep,
                  checkedTrackColor = FAdminColors.SapphireAccent,
                ),
              )
              IconButton(
                onClick = { onDeleteReminder(reminder.reminderId) },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = strings.confirmAction,
                  tint = FAdminColors.InkMuted,
                )
              }
            }
          }
        }
      }
    }
  }

  val activeDialogReminder = editingReminder
  if (showAddDialog || activeDialogReminder != null) {
    var title by remember(activeDialogReminder?.reminderId, showAddDialog) {
      mutableStateOf(activeDialogReminder?.title ?: strings.remindersDefaultTitle)
    }
    var hourText by remember(activeDialogReminder?.reminderId, showAddDialog) {
      mutableStateOf(
        activeDialogReminder?.hourOfDay?.let { String.format(Locale.US, "%02d", it) } ?: "20"
      )
    }
    var minuteText by remember(activeDialogReminder?.reminderId, showAddDialog) {
      mutableStateOf(
        activeDialogReminder?.minuteOfHour?.let { String.format(Locale.US, "%02d", it) } ?: "00"
      )
    }

    AlertDialog(
      onDismissRequest = {
        showAddDialog = false
        editingReminder = null
      },
      containerColor = FAdminColors.GraphiteSurface,
      titleContentColor = FAdminColors.InkPrimary,
      title = {
        Text(
          if (activeDialogReminder != null) strings.remindersEditDialogTitle
          else strings.remindersNewDialogTitle
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          FAdminTextField(
            value = title,
            onValueChange = { title = it },
            label = strings.remindersNameLabel,
            placeholder = strings.remindersDefaultTitle,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FAdminTextField(
              value = hourText,
              onValueChange = { hourText = it.filter { c -> c.isDigit() }.take(2) },
              label = strings.remindersHourLabel,
              placeholder = "20",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
            FAdminTextField(
              value = minuteText,
              onValueChange = { minuteText = it.filter { c -> c.isDigit() }.take(2) },
              label = strings.remindersMinuteLabel,
              placeholder = "00",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val h = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 20
            val m = minuteText.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val resolvedTitle = title.ifBlank { strings.remindersDefaultTitle }
            if (activeDialogReminder != null) {
              onUpdateReminder(activeDialogReminder.reminderId, resolvedTitle, h, m)
            } else {
              onAddReminder(resolvedTitle, h, m)
            }
            showAddDialog = false
            editingReminder = null
          },
        ) {
          Text(strings.saveAction, color = FAdminColors.SapphireAccent)
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showAddDialog = false
            editingReminder = null
          },
        ) {
          Text(strings.cancelAction, color = FAdminColors.InkSecondary)
        }
      },
    )
  }
}

/** Screen: Settings */
@Composable
fun SettingsScreen(
  studyPreferences: StudyPreferences,
  onUpdateStudyPreferences: (StudyPreferences) -> Unit,
  onOpenLanguageSettings: () -> Unit,
  onOpenReminders: () -> Unit,
  onOpenContentManagement: () -> Unit,
  onOpenAbout: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val currentLanguage = LocalAppLanguage.current

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("settings_screen"),
    contentPadding = PaddingValues(spacing.screenPadding),
    verticalArrangement = Arrangement.spacedBy(spacing.sm),
  ) {
    item {
      Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Text(
          text = strings.settingsTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.settingsSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = FAdminColors.InkSecondary,
        )
      }
    }

    item {
      NavigationListRow(
        title = strings.settingsLanguageItem,
        subtitle = strings.settingsLanguageSubtitle(currentLanguage.nativeLabel),
        leadingIcon = Icons.Outlined.Language,
        accentColor = FAdminColors.SapphireAccent,
        trailingBadge = currentLanguage.code.uppercase(Locale.US),
        onClick = onOpenLanguageSettings,
        testTag = "settings_language_row",
      )
    }

    item {
      NavigationListRow(
        title = strings.settingsRemindersItem,
        leadingIcon = Icons.Outlined.NotificationsActive,
        accentColor = FAdminColors.IndigoPrimary,
        onClick = onOpenReminders,
        testTag = "settings_reminders_row",
      )
    }

    item {
      NavigationListRow(
        title = strings.settingsContentMgmtItem,
        leadingIcon = Icons.Outlined.FolderZip,
        accentColor = FAdminColors.AmberWarning,
        onClick = onOpenContentManagement,
        testTag = "settings_content_row",
      )
    }

    item {
      NavigationListRow(
        title = strings.settingsAboutItem,
        leadingIcon = Icons.Outlined.Info,
        accentColor = FAdminColors.InkSecondary,
        onClick = onOpenAbout,
        testTag = "settings_about_row",
      )
    }

    item {
      Spacer(modifier = Modifier.height(8.dp))
      SectionHeader(title = strings.settingsStudyPreferencesTitle)
    }

    item {
      ObsidianCard {
        PreferenceToggleRow(
          title = strings.studyCompactModeLabel,
          subtitle = strings.studyCompactModeDesc,
          checked = studyPreferences.compactStudyMode,
          onCheckedChange = {
            onUpdateStudyPreferences(studyPreferences.copy(compactStudyMode = it))
          },
          testTag = "pref_compact_study_switch",
        )
        Spacer(modifier = Modifier.height(10.dp))
        PreferenceToggleRow(
          title = strings.studyShowTipsLabel,
          subtitle = strings.studyShowTipsDesc,
          checked = studyPreferences.showLearningTips,
          onCheckedChange = {
            onUpdateStudyPreferences(studyPreferences.copy(showLearningTips = it))
          },
          testTag = "pref_show_tips_switch",
        )
        Spacer(modifier = Modifier.height(10.dp))
        PreferenceToggleRow(
          title = strings.studyAutoCheckInLabel,
          subtitle = strings.studyAutoCheckInDesc,
          checked = studyPreferences.autoStartDailyCheckIn,
          onCheckedChange = {
            onUpdateStudyPreferences(studyPreferences.copy(autoStartDailyCheckIn = it))
          },
          testTag = "pref_auto_checkin_switch",
        )
      }
    }
  }
}

@Composable
private fun PreferenceToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = FAdminColors.InkPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = FAdminColors.InkSecondary,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors = SwitchDefaults.colors(
        checkedThumbColor = FAdminColors.ObsidianDeep,
        checkedTrackColor = FAdminColors.SapphireAccent,
      ),
    )
  }
}

/** Screen 15: Language Settings */
@Composable
fun LanguageSettingsScreen(
  currentLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.languageSettingsTitle,
        subtitle = strings.languageSettingsSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(spacing.screenPadding)
        .testTag("language_settings_screen"),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      SapphireAccentCard {
        Text(
          text = strings.languageRtlIndicator,
          style = MaterialTheme.typography.titleMedium,
          color = FAdminColors.InkPrimary,
        )
      }

      AppLanguage.entries.forEach { lang ->
        val selected = lang == currentLanguage
        val desc = if (lang == AppLanguage.PERSIAN) {
          strings.languagePersianDesc
        } else {
          strings.languageEnglishDesc
        }
        ObsidianCard(
          onClick = { onSelectLanguage(lang) },
          containerColor = if (selected) FAdminColors.CharcoalContainer else FAdminColors.GraphiteSurface,
          borderColor = if (selected) FAdminColors.SapphireAccent else FAdminColors.SlateBorderSubtle,
          modifier = Modifier.testTag("language_option_${lang.code}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = lang.nativeLabel,
                style = MaterialTheme.typography.titleMedium,
                color = FAdminColors.InkPrimary,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = FAdminColors.InkSecondary,
              )
            }
            RadioButton(
              selected = selected,
              onClick = { onSelectLanguage(lang) },
              colors = RadioButtonDefaults.colors(
                selectedColor = FAdminColors.SapphireAccent,
                unselectedColor = FAdminColors.InkMuted,
              ),
            )
          }
        }
      }
    }
  }
}

/** Screen 16: Content Management */
@Composable
fun ContentManagementScreen(
  packages: List<ContentPackageEntity>,
  importHistory: List<ContentImportHistoryEntity>,
  onOpenJsonImport: () -> Unit,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current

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
          ObsidianCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = pkg.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = FAdminColors.InkPrimary,
                )
                Text(
                  text = pkg.installedVersionName,
                  style = MaterialTheme.typography.bodySmall,
                  color = FAdminColors.InkSecondary,
                )
              }
              StatusPill(text = "v${pkg.installedVersionCode}")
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
          ObsidianCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = entry.sourceFileName,
                style = MaterialTheme.typography.titleSmall,
                color = FAdminColors.InkPrimary,
              )
              StatusPill(text = entry.status)
            }
          }
        }
      }
    }
  }
}

/** Screen 17: JSON Import Entry Point */
@Composable
fun JsonImportScreen(
  readiness: ContentArchitectureReadiness,
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current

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
        FAdminEmptyState(
          title = strings.jsonImportPhase3Title,
          description = strings.jsonImportPhase3Body,
          icon = Icons.Outlined.UploadFile,
          showVaultArtwork = true,
        )
      }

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
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(text = "Schema v${readiness.supportedSchemaMajorVersion}")
                StatusPill(text = "SAF Ready")
              }
            }
          }
        }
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
  }
}

/** Screen 18: About F ADMIN */
@Composable
fun AboutScreen(
  onBack: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current

  Scaffold(
    containerColor = FAdminColors.ObsidianDeep,
    topBar = {
      FAdminSubScreenTopBar(
        title = strings.aboutTitle,
        subtitle = strings.aboutSubtitle,
        onBack = onBack,
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .testTag("about_screen"),
      contentPadding = PaddingValues(spacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      item {
        SapphireAccentCard {
          Text(
            text = strings.appName,
            style = MaterialTheme.typography.headlineMedium,
            color = FAdminColors.InkPrimary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = strings.aboutVersionLabel,
            style = MaterialTheme.typography.labelMedium,
            color = FAdminColors.SapphireAccent,
          )
        }
      }

      item {
        ObsidianCard {
          Text(
            text = strings.aboutMissionTitle,
            style = MaterialTheme.typography.titleMedium,
            color = FAdminColors.InkPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = strings.aboutMissionBody,
            style = MaterialTheme.typography.bodyMedium,
            color = FAdminColors.InkSecondary,
          )
        }
      }

      item {
        ObsidianCard {
          Text(
            text = strings.aboutNativeInstagramTitle,
            style = MaterialTheme.typography.titleMedium,
            color = FAdminColors.InkPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = strings.aboutNativeInstagramBody,
            style = MaterialTheme.typography.bodyMedium,
            color = FAdminColors.InkSecondary,
          )
        }
      }

      item {
        ObsidianCard {
          Text(
            text = strings.aboutArchitectureTitle,
            style = MaterialTheme.typography.titleMedium,
            color = FAdminColors.InkPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = strings.aboutArchitectureBody,
            style = MaterialTheme.typography.bodyMedium,
            color = FAdminColors.InkSecondary,
          )
        }
      }
    }
  }
}
