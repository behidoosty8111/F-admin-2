package com.example.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings

@Composable
fun ObsidianCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  containerColor: Color = FAdminColors.GraphiteSurface,
  borderColor: Color = FAdminColors.SlateBorderSubtle,
  contentPadding: Dp = LocalFAdminSpacing.current.cardPadding,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = MaterialTheme.shapes.large
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    shape = shape,
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      content = content,
    )
  }
}

@Composable
fun SapphireAccentCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = MaterialTheme.shapes.large
  val brush = Brush.linearGradient(
    colors = listOf(
      FAdminColors.IndigoContainer.copy(alpha = 0.72f),
      FAdminColors.SapphireContainer.copy(alpha = 0.65f),
      FAdminColors.GraphiteSurface,
    )
  )
  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(brush)
      .border(1.dp, FAdminColors.IndigoPrimary.copy(alpha = 0.45f), shape)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(LocalFAdminSpacing.current.cardPadding),
  ) {
    Column(content = content)
  }
}

@Composable
fun PrimarySapphireButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
  testTag: String? = null,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier
      .heightIn(min = 50.dp)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.buttonColors(
      containerColor = FAdminColors.IndigoPrimary,
      contentColor = FAdminColors.InkPrimary,
      disabledContainerColor = FAdminColors.CharcoalContainer,
      disabledContentColor = FAdminColors.InkMuted,
    ),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun SecondaryCharcoalButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
  testTag: String? = null,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier
      .heightIn(min = 50.dp)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(
      1.dp,
      if (enabled) FAdminColors.SlateBorder else FAdminColors.SlateBorderSubtle,
    ),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = FAdminColors.CharcoalContainer.copy(alpha = 0.65f),
      contentColor = FAdminColors.InkPrimary,
      disabledContainerColor = FAdminColors.CharcoalContainer.copy(alpha = 0.35f),
      disabledContentColor = FAdminColors.InkMuted,
    ),
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun StatusPill(
  text: String,
  accentColor: Color = FAdminColors.SapphireAccent,
  containerColor: Color = FAdminColors.SapphireContainer,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = containerColor,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = accentColor,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun SectionHeader(
  title: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = FAdminColors.InkPrimary,
      modifier = Modifier
        .weight(1f)
        .semantics { heading() },
    )
    if (actionLabel != null && onAction != null) {
      Surface(
        onClick = onAction,
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelMedium,
            color = FAdminColors.SapphireAccent,
          )
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FAdminColors.SapphireAccent,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
fun MetricTile(
  label: String,
  value: String,
  icon: ImageVector,
  accentColor: Color = FAdminColors.SapphireAccent,
  modifier: Modifier = Modifier,
) {
  val cardPadding = LocalFAdminSpacing.current.cardPadding
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.CharcoalContainer,
    borderColor = FAdminColors.SlateBorder,
    contentPadding = if (cardPadding < 14.dp) cardPadding else 14.dp,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(accentColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = FAdminColors.InkSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
      color = FAdminColors.InkPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun FAdminEmptyState(
  title: String,
  description: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  showVaultArtwork: Boolean = false,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  actionTestTag: String? = null,
) {
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = FAdminColors.SlateBorder,
    contentPadding = 20.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (showVaultArtwork) {
        Image(
          painter = painterResource(id = R.drawable.img_empty_state_vault),
          contentDescription = title,
          modifier = Modifier
            .fillMaxWidth()
            .height(156.dp)
            .clip(MaterialTheme.shapes.medium),
          contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.height(16.dp))
      } else {
        Box(
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(FAdminColors.IndigoContainer.copy(alpha = 0.65f))
            .border(1.dp, FAdminColors.IndigoPrimary.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = FAdminColors.SapphireAccent,
            modifier = Modifier.size(26.dp),
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = FAdminColors.InkPrimary,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = FAdminColors.InkSecondary,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(16.dp))
        PrimarySapphireButton(
          text = actionLabel,
          onClick = onAction,
          testTag = actionTestTag,
        )
      }
    }
  }
}

@Composable
fun FAdminLoadingState(modifier: Modifier = Modifier) {
  val strings = LocalFAdminStrings.current
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp)
      .semantics { contentDescription = strings.loadingContentDescription },
    contentAlignment = Alignment.Center,
  ) {
    CircularProgressIndicator(
      color = FAdminColors.SapphireAccent,
      trackColor = FAdminColors.CharcoalContainer,
    )
  }
}

@Composable
fun FAdminTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  placeholder: String,
  modifier: Modifier = Modifier,
  isError: Boolean = false,
  errorText: String? = null,
  singleLine: Boolean = true,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  testTag: String? = null,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(label) },
      placeholder = { Text(placeholder, color = FAdminColors.InkMuted) },
      singleLine = singleLine,
      isError = isError,
      keyboardOptions = keyboardOptions,
      shape = MaterialTheme.shapes.medium,
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = FAdminColors.SapphireAccent,
        unfocusedBorderColor = FAdminColors.SlateBorder,
        errorBorderColor = FAdminColors.CrimsonError,
        focusedLabelColor = FAdminColors.SapphireAccent,
        unfocusedLabelColor = FAdminColors.InkSecondary,
        focusedTextColor = FAdminColors.InkPrimary,
        unfocusedTextColor = FAdminColors.InkPrimary,
        cursorColor = FAdminColors.SapphireAccent,
        focusedContainerColor = FAdminColors.CharcoalContainer,
        unfocusedContainerColor = FAdminColors.CharcoalContainer.copy(alpha = 0.7f),
      ),
      modifier = Modifier
        .fillMaxWidth()
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    )
    if (isError && !errorText.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = errorText,
        style = MaterialTheme.typography.bodySmall,
        color = FAdminColors.CrimsonError,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FAdminSubScreenTopBar(
  title: String,
  onBack: () -> Unit,
  subtitle: String? = null,
  actions: @Composable () -> Unit = {},
) {
  val strings = LocalFAdminStrings.current
  TopAppBar(
    title = {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = FAdminColors.InkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    navigationIcon = {
      IconButton(
        onClick = onBack,
        modifier = Modifier
          .size(48.dp)
          .testTag("top_bar_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = strings.backContentDescription,
          tint = FAdminColors.InkPrimary,
        )
      }
    },
    actions = { actions() },
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = FAdminColors.ObsidianDeep,
      scrolledContainerColor = FAdminColors.ObsidianElevated,
    ),
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FAdminCenterTopBar(
  title: String,
  navigationIcon: @Composable () -> Unit = {},
  actions: @Composable () -> Unit = {},
) {
  CenterAlignedTopAppBar(
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = FAdminColors.InkPrimary,
      )
    },
    navigationIcon = navigationIcon,
    actions = { actions() },
    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
      containerColor = FAdminColors.ObsidianDeep,
    ),
  )
}

@Composable
fun NavigationListRow(
  title: String,
  subtitle: String? = null,
  leadingIcon: ImageVector,
  accentColor: Color = FAdminColors.SapphireAccent,
  trailingBadge: String? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  ObsidianCard(
    modifier = modifier
      .heightIn(min = 64.dp)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    onClick = onClick,
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = FAdminColors.SlateBorderSubtle,
    contentPadding = 14.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(accentColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = FAdminColors.InkPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = FAdminColors.InkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (trailingBadge != null) {
        StatusPill(text = trailingBadge)
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = FAdminColors.InkMuted,
      )
    }
  }
}
