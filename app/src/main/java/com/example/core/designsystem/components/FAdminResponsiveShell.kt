package com.example.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.LocalFAdminStrings

enum class PrimaryNavDestination(val testTag: String) {
  DASHBOARD("nav_dashboard"),
  LEARNING_PATH("nav_learning_path"),
  COURSES("nav_courses"),
  PROGRESS("nav_progress"),
  SETTINGS("nav_settings"),
}

private data class NavItemSpec(
  val destination: PrimaryNavDestination,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

@Composable
fun FAdminAdaptiveScaffold(
  selectedDestination: PrimaryNavDestination?,
  onSelectDestination: (PrimaryNavDestination) -> Unit,
  topBar: @Composable () -> Unit = {},
  snackbarHost: @Composable () -> Unit = {},
  content: @Composable () -> Unit,
) {
  val strings = LocalFAdminStrings.current
  val spacing = LocalFAdminSpacing.current

  val navItems = listOf(
    NavItemSpec(
      destination = PrimaryNavDestination.DASHBOARD,
      label = strings.navDashboard,
      selectedIcon = Icons.Filled.Home,
      unselectedIcon = Icons.Outlined.Home,
    ),
    NavItemSpec(
      destination = PrimaryNavDestination.LEARNING_PATH,
      label = strings.navPath,
      selectedIcon = Icons.Filled.Explore,
      unselectedIcon = Icons.Outlined.Explore,
    ),
    NavItemSpec(
      destination = PrimaryNavDestination.COURSES,
      label = strings.navCourses,
      selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
      unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
    ),
    NavItemSpec(
      destination = PrimaryNavDestination.PROGRESS,
      label = strings.navProgress,
      selectedIcon = Icons.AutoMirrored.Filled.TrendingUp,
      unselectedIcon = Icons.AutoMirrored.Outlined.TrendingUp,
    ),
    NavItemSpec(
      destination = PrimaryNavDestination.SETTINGS,
      label = strings.navSettings,
      selectedIcon = Icons.Filled.Settings,
      unselectedIcon = Icons.Outlined.Settings,
    ),
  )

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(FAdminColors.ObsidianDeep),
  ) {
    val useNavigationRail = maxWidth >= 600.dp && selectedDestination != null

    if (useNavigationRail) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing),
      ) {
        NavigationRail(
          containerColor = FAdminColors.ObsidianElevated,
          contentColor = FAdminColors.InkPrimary,
        ) {
          navItems.forEach { item ->
            val selected = item.destination == selectedDestination
            NavigationRailItem(
              selected = selected,
              onClick = { onSelectDestination(item.destination) },
              modifier = Modifier.testTag(item.destination.testTag),
              icon = {
                Icon(
                  imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                  contentDescription = item.label,
                )
              },
              label = {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.labelSmall,
                  textAlign = TextAlign.Center,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              colors = NavigationRailItemDefaults.colors(
                selectedIconColor = FAdminColors.SapphireAccent,
                selectedTextColor = FAdminColors.InkPrimary,
                indicatorColor = FAdminColors.IndigoContainer,
                unselectedIconColor = FAdminColors.InkMuted,
                unselectedTextColor = FAdminColors.InkMuted,
              ),
            )
          }
        }
        VerticalDivider(color = FAdminColors.SlateBorderSubtle)
        Scaffold(
          modifier = Modifier.weight(1f),
          containerColor = FAdminColors.ObsidianDeep,
          topBar = topBar,
          snackbarHost = snackbarHost,
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
          ) {
            Box(
              modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = spacing.maxContentWidth)
                .fillMaxWidth(),
            ) {
              content()
            }
          }
        }
      }
    } else {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = FAdminColors.ObsidianDeep,
        topBar = topBar,
        snackbarHost = snackbarHost,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          if (selectedDestination != null) {
            Box(modifier = Modifier.fillMaxWidth()) {
              HorizontalDivider(color = FAdminColors.SlateBorderSubtle)
              NavigationBar(
                containerColor = FAdminColors.ObsidianElevated,
                contentColor = FAdminColors.InkPrimary,
                windowInsets = WindowInsets.navigationBars,
              ) {
                navItems.forEach { item ->
                  val selected = item.destination == selectedDestination
                  NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectDestination(item.destination) },
                    modifier = Modifier.testTag(item.destination.testTag),
                    icon = {
                      Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                      )
                    },
                    label = {
                      Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    colors = NavigationBarItemDefaults.colors(
                      selectedIconColor = FAdminColors.SapphireAccent,
                      selectedTextColor = FAdminColors.InkPrimary,
                      indicatorColor = FAdminColors.IndigoContainer,
                      unselectedIconColor = FAdminColors.InkMuted,
                      unselectedTextColor = FAdminColors.InkMuted,
                    ),
                  )
                }
              }
            }
          }
        },
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentAlignment = Alignment.TopCenter,
        ) {
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .widthIn(max = spacing.maxContentWidth)
              .fillMaxWidth(),
          ) {
            content()
          }
        }
      }
    }
  }
}
