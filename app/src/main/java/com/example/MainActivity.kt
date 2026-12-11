package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.ReminderIntents
import com.example.notifications.ReminderLaunchRequest
import com.example.ui.navigation.FAdminAppRoot
import com.example.ui.theme.FAdminTheme
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.LearningWorkspaceViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

  private val appContainer by lazy {
    (application as FAdminApplication).appContainer
  }

  private val sessionViewModel: FAdminSessionViewModel by viewModels {
    FAdminSessionViewModel.Factory(
      preferencesDataStore = appContainer.preferencesDataStore,
    )
  }

  private val workspaceViewModel: LearningWorkspaceViewModel by viewModels {
    LearningWorkspaceViewModel.Factory(
      learningRepository = appContainer.learningRepository,
      contentPackageRepository = appContainer.contentPackageRepository,
      curriculumRepository = appContainer.curriculumRepository,
      assessmentRepository = appContainer.assessmentRepository,
    )
  }

  private val pendingReminderLaunch = MutableStateFlow<ReminderLaunchRequest?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
      pendingReminderLaunch.value = ReminderIntents.parseLaunchRequest(intent)
    }
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      val sessionState by sessionViewModel.uiState.collectAsStateWithLifecycle()
      val reminderLaunch by pendingReminderLaunch.collectAsStateWithLifecycle()
      FAdminTheme(
        language = sessionState.language,
        compactStudyMode = sessionState.studyPreferences.compactStudyMode,
      ) {
        FAdminAppRoot(
          sessionViewModel = sessionViewModel,
          workspaceViewModel = workspaceViewModel,
          pendingReminderLaunch = reminderLaunch,
          onConsumeReminderLaunch = { pendingReminderLaunch.value = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    ReminderIntents.parseLaunchRequest(intent)?.let { request ->
      pendingReminderLaunch.value = request
    }
  }
}
