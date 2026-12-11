package com.example.ui.screens.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.PrimarySapphireButton
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.AppLanguage
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
  onSwitchLanguage: (AppLanguage) -> Unit,
  onEnterDashboard: () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current
  val currentLanguage = LocalAppLanguage.current

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            FAdminColors.ObsidianDeep,
            FAdminColors.ObsidianElevated,
            FAdminColors.ObsidianDeep,
          )
        )
      )
      .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = spacing.maxContentWidth)
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = spacing.screenPadding, vertical = spacing.md),
      verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
      // Top Brand Header + Instant Language Switcher
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .padding(end = 10.dp),
        ) {
          Text(
            text = strings.appName,
            style = MaterialTheme.typography.headlineMedium,
            color = FAdminColors.InkPrimary,
          )
          Text(
            text = strings.appSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.SapphireAccent,
          )
        }

        val nextLang = if (currentLanguage == AppLanguage.ENGLISH) {
          AppLanguage.PERSIAN
        } else {
          AppLanguage.ENGLISH
        }
        Surface(
          onClick = { onSwitchLanguage(nextLang) },
          shape = RoundedCornerShape(50),
          color = FAdminColors.CharcoalContainer,
          border = BorderStroke(1.dp, FAdminColors.SlateBorder),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics {
              role = Role.Button
              contentDescription = "${strings.switchLanguageAction}: ${nextLang.nativeLabel}"
            }
            .testTag("welcome_language_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Language,
              contentDescription = null,
              tint = FAdminColors.SapphireAccent,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = nextLang.nativeLabel,
              style = MaterialTheme.typography.labelMedium,
              color = FAdminColors.InkPrimary,
            )
          }
        }
      }

      // Hero Artwork Card
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
          .clip(MaterialTheme.shapes.extraLarge),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_welcome_hero),
          contentDescription = strings.welcomeHeroTitle,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  Color.Transparent,
                  FAdminColors.ObsidianDeep.copy(alpha = 0.88f),
                )
              )
            )
            .padding(spacing.md),
          contentAlignment = Alignment.BottomStart,
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            StatusPill(
              text = strings.offlineBadge,
              accentColor = FAdminColors.EmeraldSuccess,
              containerColor = FAdminColors.EmeraldContainer,
            )
            StatusPill(
              text = strings.phaseFoundationBadge,
              accentColor = FAdminColors.SapphireAccent,
              containerColor = FAdminColors.SapphireContainer,
            )
          }
        }
      }

      Text(
        text = strings.welcomeHeroTitle,
        style = MaterialTheme.typography.displaySmall,
        color = FAdminColors.InkPrimary,
      )
      Text(
        text = strings.welcomeHeroSubtitle,
        style = MaterialTheme.typography.bodyLarge,
        color = FAdminColors.InkSecondary,
      )

      WelcomeFeatureCard(
        icon = Icons.Outlined.VerifiedUser,
        title = strings.welcomeAudienceTitle,
        body = strings.welcomeAudienceBody,
        accent = FAdminColors.IndigoPrimary,
      )

      WelcomeFeatureCard(
        icon = Icons.Outlined.School,
        title = strings.welcomeOfflineTitle,
        body = strings.welcomeOfflineBody,
        accent = FAdminColors.SapphireAccent,
      )

      Spacer(modifier = Modifier.height(4.dp))

      PrimarySapphireButton(
        text = strings.welcomeGetStarted,
        onClick = onEnterDashboard,
        icon = Icons.Outlined.OfflinePin,
        modifier = Modifier.fillMaxWidth(),
        testTag = "welcome_enter_dashboard_btn",
      )

      Spacer(modifier = Modifier.height(spacing.md))
    }
  }
}

@Composable
private fun WelcomeFeatureCard(
  icon: ImageVector,
  title: String,
  body: String,
  accent: Color,
) {
  ObsidianCard(
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = FAdminColors.SlateBorder,
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = FAdminColors.InkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = body,
          style = MaterialTheme.typography.bodyMedium,
          color = FAdminColors.InkSecondary,
        )
      }
    }
  }
}
