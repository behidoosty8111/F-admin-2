package com.example.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.designsystem.components.FAdminAdaptiveScaffold
import com.example.core.designsystem.components.FAdminLoadingState
import com.example.core.designsystem.components.PrimaryNavDestination
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentDetailState
import com.example.notifications.ReminderIntents
import com.example.notifications.ReminderLaunchRequest
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.learning.ChapterDetailsScreen
import com.example.ui.screens.learning.CourseDetailsScreen
import com.example.ui.screens.learning.CoursesScreen
import com.example.ui.screens.learning.LearningPathScreen
import com.example.ui.screens.learning.LessonOverviewScreen
import com.example.ui.screens.learning.LessonReaderScreen
import com.example.ui.screens.learning.LevelDetailsScreen
import com.example.ui.screens.learning.ModuleDetailsScreen
import com.example.ui.screens.onboarding.WelcomeScreen
import com.example.ui.screens.settings.AboutScreen
import com.example.ui.screens.settings.ContentManagementScreen
import com.example.ui.screens.settings.JsonImportScreen
import com.example.ui.screens.settings.LanguageSettingsScreen
import com.example.ui.screens.settings.RemindersScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.study.AssessmentIntroScreen
import com.example.ui.screens.study.AssessmentPlayerScreen
import com.example.ui.screens.study.AssessmentResultScreen
import com.example.ui.screens.study.AssessmentsScreen
import com.example.ui.screens.study.DailyLearningScreen
import com.example.ui.screens.study.LearningHistoryScreen
import com.example.ui.screens.study.LearningProgressScreen
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalFAdminSpacing
import com.example.ui.theme.fAdminSpacing
import com.example.ui.viewmodel.FAdminSessionViewModel
import com.example.ui.viewmodel.LearningWorkspaceViewModel

@Composable
fun FAdminAppRoot(
  sessionViewModel: FAdminSessionViewModel,
  workspaceViewModel: LearningWorkspaceViewModel,
  navController: NavHostController = rememberNavController(),
  pendingReminderLaunch: ReminderLaunchRequest? = null,
  onConsumeReminderLaunch: () -> Unit = {},
) {
  val sessionState by sessionViewModel.uiState.collectAsStateWithLifecycle()
  val workspaceState by workspaceViewModel.uiState.collectAsStateWithLifecycle()
  val assessmentActionState by workspaceViewModel.assessmentActionState.collectAsStateWithLifecycle()
  val jsonImportState by workspaceViewModel.jsonImportState.collectAsStateWithLifecycle()

  if (sessionState.isLoading) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(FAdminColors.ObsidianDeep),
    ) {
      FAdminLoadingState()
    }
    return
  }

  LaunchedEffect(sessionState.hasSeenWelcome, sessionState.studyPreferences.autoStartDailyCheckIn) {
    if (sessionState.hasSeenWelcome && sessionState.studyPreferences.autoStartDailyCheckIn) {
      workspaceViewModel.prepareTodayCheckIn()
    }
  }

  LaunchedEffect(pendingReminderLaunch) {
    val request = pendingReminderLaunch ?: return@LaunchedEffect
    sessionViewModel.markWelcomeSeen()
    val targetRoute = when (request.destination) {
      ReminderIntents.DEST_REMINDERS -> FAdminRoute.Reminders
      else -> FAdminRoute.DailyLearning
    }
    navController.navigate(FAdminRoute.Dashboard) {
      popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
      launchSingleTop = true
    }
    navController.navigate(targetRoute) {
      launchSingleTop = true
    }
    onConsumeReminderLaunch()
  }

  val startDestination: FAdminRoute = remember {
    if (sessionState.hasSeenWelcome) FAdminRoute.Dashboard else FAdminRoute.Welcome
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = navBackStackEntry?.destination
  val selectedPrimaryDest = when {
    currentDest == null -> null
    currentDest.hasRoute<FAdminRoute.Dashboard>() -> PrimaryNavDestination.DASHBOARD
    currentDest.hasRoute<FAdminRoute.LearningPath>() -> PrimaryNavDestination.LEARNING_PATH
    currentDest.hasRoute<FAdminRoute.Courses>() -> PrimaryNavDestination.COURSES
    currentDest.hasRoute<FAdminRoute.LearningProgress>() -> PrimaryNavDestination.PROGRESS
    currentDest.hasRoute<FAdminRoute.Settings>() -> PrimaryNavDestination.SETTINGS
    else -> null
  }

  CompositionLocalProvider(
    LocalFAdminSpacing provides fAdminSpacing(sessionState.studyPreferences.compactStudyMode),
  ) {
    FAdminAdaptiveScaffold(
    selectedDestination = selectedPrimaryDest,
    onSelectDestination = { tab ->
      val targetRoute = when (tab) {
        PrimaryNavDestination.DASHBOARD -> FAdminRoute.Dashboard
        PrimaryNavDestination.LEARNING_PATH -> FAdminRoute.LearningPath
        PrimaryNavDestination.COURSES -> FAdminRoute.Courses
        PrimaryNavDestination.PROGRESS -> FAdminRoute.LearningProgress
        PrimaryNavDestination.SETTINGS -> FAdminRoute.Settings
      }
      navController.navigate(targetRoute) {
        popUpTo(navController.graph.findStartDestination().id) {
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
    },
  ) {
    NavHost(
      navController = navController,
      startDestination = startDestination,
      enterTransition = { fadeIn() },
      exitTransition = { fadeOut() },
      popEnterTransition = { EnterTransition.None },
      popExitTransition = { ExitTransition.None },
    ) {
      // 1. Welcome Screen -> directly enters Main Dashboard
      composable<FAdminRoute.Welcome> {
        WelcomeScreen(
          onSwitchLanguage = sessionViewModel::switchLanguage,
          onEnterDashboard = {
            sessionViewModel.markWelcomeSeen()
            navController.navigate(FAdminRoute.Dashboard) {
              popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
              launchSingleTop = true
            }
          },
        )
      }

      // 2. Main Dashboard
      composable<FAdminRoute.Dashboard> {
        DashboardScreen(
          metrics = workspaceState.dashboardMetrics,
          recentHistory = workspaceState.history,
          bookmarkedLessons = workspaceState.bookmarkedLessons,
          onOpenDailyLearning = { navController.navigate(FAdminRoute.DailyLearning) },
          onOpenAssessments = { navController.navigate(FAdminRoute.Assessments) },
          onOpenHistory = { navController.navigate(FAdminRoute.LearningHistory) },
          onOpenReminders = { navController.navigate(FAdminRoute.Reminders) },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
          onOpenCourses = { navController.navigate(FAdminRoute.Courses) },
          onContinueLesson = { lessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = lessonId))
          },
          onOpenBookmarkedLesson = { lessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = lessonId))
          },
          onOpenAttemptResult = { assessmentId, attemptId ->
            navController.navigate(
              FAdminRoute.AssessmentResult(
                assessmentId = assessmentId,
                attemptId = attemptId,
              )
            )
          },
        )
      }

      // 3. Learning Path
      composable<FAdminRoute.LearningPath> {
        val bookmarkedIds = remember(workspaceState.bookmarks) {
          workspaceState.bookmarks.map { it.lessonId }.toSet()
        }
        LearningPathScreen(
          courses = workspaceState.curriculumCourses,
          isLoading = workspaceState.isCurriculumLoading,
          selectedCourseId = workspaceState.selectedPathCourseId,
          expandedNodeIds = workspaceState.expandedPathNodeIds,
          bookmarkedLessonIds = bookmarkedIds,
          onSelectCourse = workspaceViewModel::selectLearningPathCourse,
          onToggleNodeExpanded = workspaceViewModel::toggleLearningPathNodeExpanded,
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
          onOpenCourseDetails = { courseId ->
            navController.navigate(FAdminRoute.CourseDetails(courseId = courseId))
          },
          onOpenLevelDetails = { levelId ->
            navController.navigate(FAdminRoute.LevelDetails(levelId = levelId))
          },
          onOpenModuleDetails = { moduleId ->
            navController.navigate(FAdminRoute.ModuleDetails(moduleId = moduleId))
          },
          onOpenChapterDetails = { chapterId ->
            navController.navigate(FAdminRoute.ChapterDetails(chapterId = chapterId))
          },
          onOpenLessonOverview = { lessonId ->
            navController.navigate(FAdminRoute.LessonOverview(lessonId = lessonId))
          },
        )
      }

      // 4. Courses
      composable<FAdminRoute.Courses> {
        CoursesScreen(
          courses = workspaceState.curriculumCourses,
          isLoading = workspaceState.isCurriculumLoading,
          onOpenCourseDetails = { courseId ->
            navController.navigate(FAdminRoute.CourseDetails(courseId = courseId))
          },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
        )
      }

      // 5. Course Details
      composable<FAdminRoute.CourseDetails> { entry ->
        val route = entry.toRoute<FAdminRoute.CourseDetails>()
        val courseFlow = remember(route.courseId) {
          route.courseId?.let { id -> workspaceViewModel.observeCourseDetail(id) }
        }
        val detailState = courseFlow
          ?.collectAsStateWithLifecycle(initialValue = CurriculumResourceState.Loading)
          ?.value ?: CurriculumResourceState.Missing("")
        CourseDetailsScreen(
          resourceState = detailState,
          onBack = { navController.popBackStack() },
          onOpenLevelDetails = { levelId ->
            navController.navigate(FAdminRoute.LevelDetails(levelId = levelId))
          },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
        )
      }

      // 5a. Level Details
      composable<FAdminRoute.LevelDetails> { entry ->
        val route = entry.toRoute<FAdminRoute.LevelDetails>()
        val levelFlow = remember(route.levelId) {
          workspaceViewModel.observeLevelDetail(route.levelId)
        }
        val detailState by levelFlow
          .collectAsStateWithLifecycle(initialValue = CurriculumResourceState.Loading)
        LevelDetailsScreen(
          resourceState = detailState,
          onBack = { navController.popBackStack() },
          onOpenModuleDetails = { moduleId ->
            navController.navigate(FAdminRoute.ModuleDetails(moduleId = moduleId))
          },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
        )
      }

      // 5b. Module Details
      composable<FAdminRoute.ModuleDetails> { entry ->
        val route = entry.toRoute<FAdminRoute.ModuleDetails>()
        val moduleFlow = remember(route.moduleId) {
          workspaceViewModel.observeModuleDetail(route.moduleId)
        }
        val detailState by moduleFlow
          .collectAsStateWithLifecycle(initialValue = CurriculumResourceState.Loading)
        ModuleDetailsScreen(
          resourceState = detailState,
          onBack = { navController.popBackStack() },
          onOpenChapterDetails = { chapterId ->
            navController.navigate(FAdminRoute.ChapterDetails(chapterId = chapterId))
          },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
        )
      }

      // 5c. Chapter Details
      composable<FAdminRoute.ChapterDetails> { entry ->
        val route = entry.toRoute<FAdminRoute.ChapterDetails>()
        val chapterFlow = remember(route.chapterId) {
          workspaceViewModel.observeChapterDetail(route.chapterId)
        }
        val detailState by chapterFlow
          .collectAsStateWithLifecycle(initialValue = CurriculumResourceState.Loading)
        val bookmarkedIds = remember(workspaceState.bookmarks) {
          workspaceState.bookmarks.map { it.lessonId }.toSet()
        }
        ChapterDetailsScreen(
          resourceState = detailState,
          bookmarkedLessonIds = bookmarkedIds,
          onBack = { navController.popBackStack() },
          onOpenLessonOverview = { lessonId ->
            navController.navigate(FAdminRoute.LessonOverview(lessonId = lessonId))
          },
          onOpenAssessment = { assessmentId ->
            navController.navigate(FAdminRoute.AssessmentDetail(assessmentId = assessmentId))
          },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
        )
      }

      // 5d. Lesson Overview
      composable<FAdminRoute.LessonOverview> { entry ->
        val route = entry.toRoute<FAdminRoute.LessonOverview>()
        val lessonFlow = remember(route.lessonId) {
          workspaceViewModel.observeLessonOverview(route.lessonId)
        }
        val detailState by lessonFlow
          .collectAsStateWithLifecycle(initialValue = CurriculumResourceState.Loading)
        LessonOverviewScreen(
          resourceState = detailState,
          onBack = { navController.popBackStack() },
          onStartReading = { lessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = lessonId))
          },
          onOpenAssessment = { assessmentId ->
            navController.navigate(FAdminRoute.AssessmentDetail(assessmentId = assessmentId))
          },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
        )
      }

      // 5e. Lesson Reader
      composable<FAdminRoute.LessonReader> { entry ->
        val route = entry.toRoute<FAdminRoute.LessonReader>()
        val readerFlow = remember(route.lessonId) {
          workspaceViewModel.observeLessonReader(route.lessonId)
        }
        val detailState by readerFlow
          .collectAsStateWithLifecycle(initialValue = CurriculumResourceState.Loading)
        LessonReaderScreen(
          resourceState = detailState,
          lastCompletionOutcome = workspaceState.lastCompletionOutcome,
          onClearCompletionOutcome = workspaceViewModel::clearCompletionOutcome,
          onBack = { navController.popBackStack() },
          onNavigateToLesson = { targetLessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = targetLessonId)) {
              popUpTo<FAdminRoute.LessonReader> { inclusive = true }
            }
          },
          onReturnToChapter = { chapterId ->
            navController.navigate(FAdminRoute.ChapterDetails(chapterId = chapterId)) {
              popUpTo<FAdminRoute.LessonReader> { inclusive = true }
              launchSingleTop = true
            }
          },
          onReturnToCurriculum = {
            navController.navigate(FAdminRoute.LearningPath) {
              popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
              }
              launchSingleTop = true
              restoreState = true
            }
          },
          onRecordReadingProgress = workspaceViewModel::recordReadingProgress,
          onSetExerciseCompleted = workspaceViewModel::setPracticalExerciseCompleted,
          onCompleteLesson = workspaceViewModel::completeLesson,
          onSetBookmarked = workspaceViewModel::setLessonBookmarked,
          onAddNote = workspaceViewModel::addLessonNote,
          onUpdateNote = workspaceViewModel::updateLessonNote,
          onDeleteNote = workspaceViewModel::deleteLessonNote,
          onOpenAssessment = { assessmentId ->
            navController.navigate(FAdminRoute.AssessmentDetail(assessmentId = assessmentId))
          },
          showLearningTips = sessionState.studyPreferences.showLearningTips,
        )
      }

      // 6. Daily Learning
      composable<FAdminRoute.DailyLearning> {
        DailyLearningScreen(
          defaultDailyTargetMinutes = workspaceState.defaultDailyTargetMinutes,
          todayPlan = workspaceState.todayPlan,
          planSavedFlag = workspaceState.dailyPlanSavedFlag,
          onAcknowledgeSaved = workspaceViewModel::acknowledgeDailyPlanSaved,
          onSaveDailyTarget = workspaceViewModel::saveTodayTarget,
          onBack = { navController.popBackStack() },
          hasInstalledContent = workspaceState.curriculumCourses.isNotEmpty(),
          nextLessonId = workspaceState.dashboardMetrics.continueLessonId,
          nextLessonTitle = workspaceState.dashboardMetrics.continueLessonTitle,
          nextLessonTitleFa = workspaceState.dashboardMetrics.continueLessonTitleFa,
          streakDays = workspaceState.dashboardMetrics.streakDays,
          onOpenLesson = { lessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = lessonId))
          },
          onOpenCourses = { navController.navigate(FAdminRoute.Courses) },
        )
      }

      // 7. Assessments Hub
      composable<FAdminRoute.Assessments> {
        AssessmentsScreen(
          assessmentCatalog = workspaceState.assessmentCatalog,
          attempts = workspaceState.attempts,
          onOpenAssessment = { assessmentId ->
            navController.navigate(FAdminRoute.AssessmentDetail(assessmentId = assessmentId))
          },
          onOpenAttemptResult = { assessmentId, attemptId ->
            navController.navigate(
              FAdminRoute.AssessmentResult(
                assessmentId = assessmentId,
                attemptId = attemptId,
              )
            )
          },
          onBack = { navController.popBackStack() },
        )
      }

      // 7a. Assessment Intro / Details
      composable<FAdminRoute.AssessmentDetail> { entry ->
        val route = entry.toRoute<FAdminRoute.AssessmentDetail>()
        val detailFlow = remember(route.assessmentId) {
          workspaceViewModel.observeAssessmentDetail(route.assessmentId)
        }
        val detailState by detailFlow.collectAsStateWithLifecycle(initialValue = AssessmentDetailState.Loading)
        AssessmentIntroScreen(
          detailState = detailState,
          actionState = assessmentActionState,
          onClearStartOutcome = workspaceViewModel::clearAssessmentStartOutcome,
          onStartOrResume = workspaceViewModel::startOrResumeAssessment,
          onDiscardSession = workspaceViewModel::discardActiveAssessmentSession,
          onNavigateToPlayer = { assessmentId ->
            navController.navigate(FAdminRoute.AssessmentPlayer(assessmentId = assessmentId)) {
              launchSingleTop = true
            }
          },
          onOpenAttemptResult = { assessmentId, attemptId ->
            navController.navigate(
              FAdminRoute.AssessmentResult(
                assessmentId = assessmentId,
                attemptId = attemptId,
              )
            )
          },
          onBack = { navController.popBackStack() },
        )
      }

      // 7b. Assessment Player
      composable<FAdminRoute.AssessmentPlayer> { entry ->
        val route = entry.toRoute<FAdminRoute.AssessmentPlayer>()
        val detailFlow = remember(route.assessmentId) {
          workspaceViewModel.observeAssessmentDetail(route.assessmentId)
        }
        val detailState by detailFlow.collectAsStateWithLifecycle(initialValue = AssessmentDetailState.Loading)
        AssessmentPlayerScreen(
          detailState = detailState,
          actionState = assessmentActionState,
          onEnsureSessionStarted = workspaceViewModel::startOrResumeAssessment,
          onSelectAnswer = workspaceViewModel::selectAssessmentAnswer,
          onNavigateQuestion = workspaceViewModel::navigateAssessmentQuestion,
          onRevealPracticeFeedback = workspaceViewModel::revealPracticeFeedback,
          onSubmitAssessment = workspaceViewModel::submitAssessment,
          onDiscardSession = workspaceViewModel::discardActiveAssessmentSession,
          onClearSubmitOutcome = workspaceViewModel::clearAssessmentSubmitOutcome,
          onNavigateToResult = { assessmentId, attemptId ->
            navController.navigate(
              FAdminRoute.AssessmentResult(
                assessmentId = assessmentId,
                attemptId = attemptId,
              )
            ) {
              popUpTo<FAdminRoute.AssessmentPlayer> { inclusive = true }
              launchSingleTop = true
            }
          },
          onBack = { navController.popBackStack() },
        )
      }

      // 7c. Assessment Result & Breakdown
      composable<FAdminRoute.AssessmentResult> { entry ->
        val route = entry.toRoute<FAdminRoute.AssessmentResult>()
        val attemptFlow = remember(route.attemptId) {
          workspaceViewModel.observeAttemptResult(route.attemptId)
        }
        val attemptState by attemptFlow.collectAsStateWithLifecycle(initialValue = AssessmentAttemptDetailState.Loading)
        AssessmentResultScreen(
          attemptState = attemptState,
          actionState = assessmentActionState,
          onClearStartOutcome = workspaceViewModel::clearAssessmentStartOutcome,
          onRetakeAssessment = workspaceViewModel::startOrResumeAssessment,
          onNavigateToPlayer = { assessmentId ->
            navController.navigate(FAdminRoute.AssessmentPlayer(assessmentId = assessmentId)) {
              popUpTo<FAdminRoute.AssessmentResult> { inclusive = true }
              launchSingleTop = true
            }
          },
          onBackToAssessments = {
            val popped = navController.popBackStack(FAdminRoute.Assessments, inclusive = false)
            if (!popped) {
              navController.navigate(FAdminRoute.Assessments) {
                popUpTo<FAdminRoute.Dashboard> { inclusive = false }
                launchSingleTop = true
              }
            }
          },
          onBack = { navController.popBackStack() },
        )
      }

      // 8. Learning Progress
      composable<FAdminRoute.LearningProgress> {
        LearningProgressScreen(
          metrics = workspaceState.dashboardMetrics,
          attempts = workspaceState.attempts,
          dailyPlansCount = workspaceState.dailyPlans.count { it.completedMinutes > 0 || it.completedLessons > 0 },
          bookmarkedLessons = workspaceState.bookmarkedLessons,
          onOpenHistory = { navController.navigate(FAdminRoute.LearningHistory) },
          onOpenBookmarkedLesson = { lessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = lessonId))
          },
        )
      }

      // 9. Learning History
      composable<FAdminRoute.LearningHistory> {
        LearningHistoryScreen(
          history = workspaceState.history,
          onOpenAttemptResult = { assessmentId, attemptId ->
            navController.navigate(
              FAdminRoute.AssessmentResult(
                assessmentId = assessmentId,
                attemptId = attemptId,
              )
            )
          },
          onOpenLesson = { lessonId ->
            navController.navigate(FAdminRoute.LessonReader(lessonId = lessonId))
          },
          onBack = { navController.popBackStack() },
        )
      }

      // 10. Notifications and Reminders
      composable<FAdminRoute.Reminders> {
        RemindersScreen(
          reminders = workspaceState.reminders,
          onAddReminder = workspaceViewModel::addReminder,
          onUpdateReminder = workspaceViewModel::updateReminder,
          onToggleReminder = workspaceViewModel::toggleReminder,
          onDeleteReminder = workspaceViewModel::deleteReminder,
          onBack = { navController.popBackStack() },
        )
      }

      // 11. Settings
      composable<FAdminRoute.Settings> {
        SettingsScreen(
          studyPreferences = sessionState.studyPreferences,
          onUpdateStudyPreferences = sessionViewModel::updateStudyPreferences,
          onOpenLanguageSettings = { navController.navigate(FAdminRoute.LanguageSettings) },
          onOpenReminders = { navController.navigate(FAdminRoute.Reminders) },
          onOpenContentManagement = { navController.navigate(FAdminRoute.ContentManagement) },
          onOpenAbout = { navController.navigate(FAdminRoute.About) },
        )
      }

      // 12. Language Settings
      composable<FAdminRoute.LanguageSettings> {
        LanguageSettingsScreen(
          currentLanguage = sessionState.language,
          onSelectLanguage = sessionViewModel::switchLanguage,
          onBack = { navController.popBackStack() },
        )
      }

      // 13. Content Management
      composable<FAdminRoute.ContentManagement> {
        ContentManagementScreen(
          packages = workspaceState.packages,
          versions = workspaceState.versions,
          revisions = workspaceState.revisions,
          importHistory = workspaceState.importHistory,
          onOpenJsonImport = { navController.navigate(FAdminRoute.JsonImport) },
          onBack = { navController.popBackStack() },
        )
      }

      // 14. JSON Import Entry Point
      composable<FAdminRoute.JsonImport> {
        JsonImportScreen(
          readiness = workspaceState.contentReadiness,
          importState = jsonImportState,
          onSelectFileUri = workspaceViewModel::onJsonFileSelected,
          onRequestConfirmImport = workspaceViewModel::requestConfirmJsonImport,
          onDismissConfirmDialog = workspaceViewModel::dismissConfirmJsonImport,
          onConfirmImport = workspaceViewModel::confirmAndImportSelectedPackage,
          onResetImport = workspaceViewModel::resetJsonImportFlow,
          onInspectCourses = {
            navController.navigate(FAdminRoute.Courses) {
              popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
              }
              launchSingleTop = true
              restoreState = true
            }
          },
          onInspectLearningPath = {
            navController.navigate(FAdminRoute.LearningPath) {
              popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
              }
              launchSingleTop = true
              restoreState = true
            }
          },
          onBack = { navController.popBackStack() },
        )
      }

      // 15. About F ADMIN
      composable<FAdminRoute.About> {
        AboutScreen(
          onBack = { navController.popBackStack() },
        )
      }
    }
    }
  }
}
