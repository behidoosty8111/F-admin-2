package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.localization.AppLanguage
import com.example.core.localization.EnglishFAdminStrings
import com.example.core.localization.FAdminStrings
import com.example.core.localization.PersianFAdminStrings

private val FAdminDarkColorScheme = darkColorScheme(
  primary = FAdminColors.IndigoPrimary,
  onPrimary = FAdminColors.InkPrimary,
  primaryContainer = FAdminColors.IndigoContainer,
  onPrimaryContainer = FAdminColors.InkPrimary,
  secondary = FAdminColors.SapphireAccent,
  onSecondary = FAdminColors.ObsidianDeep,
  secondaryContainer = FAdminColors.SapphireContainer,
  onSecondaryContainer = FAdminColors.SapphireBright,
  tertiary = FAdminColors.EmeraldSuccess,
  onTertiary = FAdminColors.ObsidianDeep,
  tertiaryContainer = FAdminColors.EmeraldContainer,
  onTertiaryContainer = FAdminColors.EmeraldSuccess,
  background = FAdminColors.ObsidianDeep,
  onBackground = FAdminColors.InkPrimary,
  surface = FAdminColors.GraphiteSurface,
  onSurface = FAdminColors.InkPrimary,
  surfaceVariant = FAdminColors.CharcoalContainer,
  onSurfaceVariant = FAdminColors.InkSecondary,
  surfaceContainerLowest = FAdminColors.ObsidianDeep,
  surfaceContainerLow = FAdminColors.ObsidianElevated,
  surfaceContainer = FAdminColors.GraphiteSurface,
  surfaceContainerHigh = FAdminColors.CharcoalContainer,
  surfaceContainerHighest = FAdminColors.CharcoalHigh,
  outline = FAdminColors.SlateBorder,
  outlineVariant = FAdminColors.SlateBorderSubtle,
  error = FAdminColors.CrimsonError,
  onError = FAdminColors.InkPrimary,
  errorContainer = FAdminColors.CrimsonContainer,
  onErrorContainer = FAdminColors.InkPrimary,
)

val LocalFAdminStrings = staticCompositionLocalOf<FAdminStrings> { EnglishFAdminStrings }
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

@Composable
fun FAdminTheme(
  language: AppLanguage = AppLanguage.ENGLISH,
  content: @Composable () -> Unit,
) {
  val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
  val strings = if (language == AppLanguage.PERSIAN) PersianFAdminStrings else EnglishFAdminStrings
  val spacing = FAdminSpacing()

  CompositionLocalProvider(
    LocalLayoutDirection provides layoutDirection,
    LocalFAdminStrings provides strings,
    LocalAppLanguage provides language,
    LocalFAdminSpacing provides spacing,
  ) {
    MaterialTheme(
      colorScheme = FAdminDarkColorScheme,
      typography = fAdminTypography(language),
      shapes = FAdminShapes,
      content = content,
    )
  }
}
