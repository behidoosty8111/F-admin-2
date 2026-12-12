package com.example.core.localization

import androidx.compose.runtime.Immutable

@Immutable
interface FAdminStrings {
  val appName: String
  val appSubtitle: String
  val backContentDescription: String
  val loadingContentDescription: String
  val progressPercentContentDescription: (percent: Int) -> String
  val switchLanguageAction: String
  val offlineBadge: String
  val phaseFoundationBadge: String

  // Navigation
  val navDashboard: String
  val navPath: String
  val navCourses: String
  val navProgress: String
  val navSettings: String

  // Welcome Screen
  val welcomeHeroTitle: String
  val welcomeHeroSubtitle: String
  val welcomeAudienceTitle: String
  val welcomeAudienceBody: String
  val welcomeOfflineTitle: String
  val welcomeOfflineBody: String
  val welcomeGetStarted: String

  // Common Actions
  val saveAction: String
  val cancelAction: String
  val confirmAction: String
  val dailyTargetMinutesLabel: String
  val minutesPerDaySuffix: String

  // Dashboard
  val dashboardHeaderTitle: String
  val dashboardCurrentLevelLabel: String
  val dashboardLevelUnassigned: String
  val dashboardOverallProgressLabel: String
  val dashboardDailyTargetLabel: String
  val dashboardDailyMinutesFormat: (done: Int, target: Int) -> String
  val dashboardStreakLabel: String
  val dashboardStreakDaysFormat: (days: Int) -> String
  val dashboardContinueTitle: String
  val dashboardContinueEmptyTitle: String
  val dashboardContinueEmptyBody: String
  val dashboardContinueAllDoneTitle: String
  val dashboardContinueAllDoneBody: String
  val dashboardTodayTitle: String
  val dashboardTodayEmptyBody: String
  val dashboardTodayActiveBody: (completedLessons: Int, targetLessons: Int) -> String
  val dashboardAssessmentsTitle: String
  val dashboardAssessmentsEmptyBody: String
  val dashboardRemindersTitle: String
  val dashboardRemindersEmptyBody: String
  val dashboardRecentActivityTitle: String
  val dashboardRecentActivityEmptyBody: String
  val dashboardQuickActionsTitle: String
  val openDailyLearningAction: String
  val openAssessmentsAction: String
  val openHistoryAction: String
  val openContentManagerAction: String

  // Learning Path
  val learningPathTitle: String
  val learningPathSubtitle: String
  val learningPathEmptyTitle: String
  val learningPathEmptyBody: String
  val learningPathGoToImport: String

  // Courses & Course Details
  val coursesTitle: String
  val coursesSubtitle: String
  val coursesEmptyTitle: String
  val coursesEmptyBody: String
  val coursesAllAccountTypesNote: String
  val courseDetailsTitle: String
  val courseDetailsEmptyTitle: String
  val courseDetailsEmptyBody: String
  val courseLevelsCountLabel: (count: Int) -> String

  // Curriculum Hierarchy & Statuses
  val levelDetailsTitle: String
  val moduleDetailsTitle: String
  val chapterDetailsTitle: String
  val lessonOverviewTitle: String
  val hierarchyMissingTitle: String
  val hierarchyMissingBody: String
  val hierarchyModulesCountLabel: (count: Int) -> String
  val hierarchyChaptersCountLabel: (count: Int) -> String
  val hierarchyLessonsCountLabel: (count: Int) -> String
  val hierarchyMinutesLabel: (minutes: Int) -> String
  val learningObjectivesTitle: String
  val learningObjectivesEmptyBody: String
  val curriculumLevelsSectionTitle: String
  val curriculumModulesSectionTitle: String
  val curriculumChaptersSectionTitle: String
  val curriculumLessonsSectionTitle: String
  val curriculumNoChildrenBody: String
  val lessonLockedPolicyNote: String
  val lessonReaderReadyNote: String
  val learningPathCourseSelectorTitle: String
  val learningPathExpandHint: String
  val openDetailsAction: String
  val curriculumAccountScopeLabel: String
  val lessonDifficultyLabel: (difficulty: String) -> String
  val lessonStatusLocked: String
  val lessonStatusAvailable: String
  val lessonStatusInProgress: String
  val lessonStatusCompleted: String
  val lessonStatusReviewRequired: String

  // Lesson Reader & Interactive Learning Experience
  val lessonOverviewStartReadingAction: String
  val lessonOverviewContinueReadingAction: String
  val lessonOverviewReviewLessonAction: String
  val lessonOverviewReadAgainAction: String
  val dashboardContinueResumeAction: String
  val readerTitleFallback: String
  val readerBlockNoteTitle: String
  val readerBlockTipTitle: String
  val readerBlockWarningTitle: String
  val readerBlockExampleBadge: String
  val readerBlockStepsBadge: String
  val readerImageUnavailableTitle: String
  val readerUnsupportedBlockTitle: String
  val readerUnsupportedBlockMessage: (blockType: String) -> String
  val readerMalformedBlockTitle: String
  val readerProgressLabel: (percent: Int) -> String
  val readerBlockCounterLabel: (current: Int, total: Int) -> String
  val readerContentEmptyTitle: String
  val readerContentEmptyBody: String
  val readerLockedTitle: String
  val readerLockedBody: String
  val readerExercisesSectionTitle: String
  val readerExercisesChecklistHint: String
  val readerExerciseToggleHint: (title: String) -> String
  val readerEndReachedBadge: String
  val readerCompletionCardTitle: String
  val readerCompletionBlockedContent: String
  val readerCompletionBlockedEnd: String
  val readerCompletionBlockedExercises: String
  val readerCompletionReadyBody: String
  val readerMarkCompletedAction: String
  val readerConfirmCompletionTitle: String
  val readerConfirmCompletionBody: String
  val readerConfirmCompletionAction: String
  val readerCompletedStatusTitle: String
  val readerCompletedTimestampLabel: (formattedTime: String) -> String
  val readerNextUnlockedHint: String
  val readerPreviousLessonAction: String
  val readerNextLessonAction: String
  val readerNextLessonLockedHint: String
  val readerReturnToChapterAction: String
  val readerReturnToCurriculumAction: String
  val readerBookmarkAddDesc: String
  val readerBookmarkRemoveDesc: String
  val readerBookmarkSavedBadge: String
  val readerNotesButtonDesc: String
  val readerNotesTitle: String
  val readerNotesSubtitle: String
  val readerNotesEmptyBody: String
  val readerNoteInputLabel: String
  val readerNoteInputPlaceholder: String
  val readerNoteAddAction: String
  val readerNoteEditTitle: String
  val readerNoteSaveAction: String
  val readerNoteDeleteAction: String
  val readerNoteEditDesc: String
  val readerNoteDeleteDesc: String
  val readerCloseAction: String
  val readerNativeWorkflowTipTitle: String
  val readerNativeWorkflowTipBody: String

  // Bookmarks & Localized History
  val bookmarksSectionTitle: String
  val bookmarksEmptyBody: String
  val historyDayLabel: (epochDay: Long) -> String
  val historyMinutesFormat: (done: Int, target: Int) -> String

  // Curriculum extras
  val levelBadgeFormat: (levelNumber: Int) -> String

  // Daily Learning
  val dailyLearningTitle: String
  val dailyLearningSubtitle: String
  val dailyTargetEditorTitle: String
  val dailyTargetLessonsLabel: String
  val dailySavePlanAction: String
  val dailyPlanSavedMessage: String
  val dailyTodaySummaryTitle: String
  val dailyCurriculumReadyTitle: String
  val dailyCurriculumReadyBody: String
  val dailyOpenNextLessonAction: String
  val dailyOpenCoursesAction: String
  val dailyActivitiesEmptyTitle: String
  val dailyActivitiesEmptyBody: String

  // Assessments
  val assessmentsTitle: String
  val assessmentsSubtitle: String
  val assessmentsAvailableTab: String
  val assessmentsAttemptsTab: String
  val assessmentsEmptyTitle: String
  val assessmentsEmptyBody: String
  val assessmentsAttemptsEmptyTitle: String
  val assessmentsAttemptsEmptyBody: String
  val assessmentTypeLesson: String
  val assessmentTypeChapter: String
  val assessmentTypeUnknown: String
  val difficultyEasy: String
  val difficultyMedium: String
  val difficultyDifficult: String
  val difficultyChallenging: String
  val feedbackModePractice: String
  val feedbackModeExam: String
  val feedbackModePracticeDesc: String
  val feedbackModeExamDesc: String
  val assessmentValidationFailedTitle: String
  val assessmentValidationFailedBody: String
  val assessmentMissingTitle: String
  val assessmentMissingBody: String
  val assessmentLockedTitle: String
  val assessmentLockedLessonBody: String
  val assessmentLockedChapterBody: String
  val assessmentIntroOverviewTitle: String
  val assessmentQuestionCountLabel: (count: Int) -> String
  val assessmentDifficultyMixTitle: String
  val assessmentDifficultyMixItem: (label: String, count: Int) -> String
  val assessmentPassingRuleApproved: (threshold: Int) -> String
  val assessmentPassingRuleUnapproved: String
  val assessmentStartAction: String
  val assessmentResumeAction: String
  val assessmentRetakeAction: String
  val assessmentDiscardSessionAction: String
  val assessmentPastAttemptsTitle: String
  val assessmentAttemptNumberLabel: (attemptNumber: Int) -> String
  val assessmentQuestionProgressLabel: (current: Int, total: Int) -> String
  val assessmentAnsweredCountLabel: (answered: Int, total: Int) -> String
  val assessmentUnansweredCountLabel: (unanswered: Int) -> String
  val assessmentScenarioLabel: String
  val assessmentCheckAnswerAction: String
  val assessmentPreviousQuestionAction: String
  val assessmentNextQuestionAction: String
  val assessmentSubmitAction: String
  val assessmentSubmittingLabel: String
  val assessmentNavigatorAction: String
  val assessmentNavigatorTitle: String
  val assessmentAnsweredBadge: String
  val assessmentUnansweredBadge: String
  val assessmentCorrectFeedbackTitle: String
  val assessmentIncorrectFeedbackTitle: String
  val assessmentCorrectAnswerLabel: String
  val assessmentExplanationLabel: String
  val assessmentCurrentScoreLabel: (correct: Int, checked: Int) -> String
  val assessmentIncompleteDialogTitle: String
  val assessmentIncompleteDialogBody: (unanswered: Int, total: Int) -> String
  val assessmentFinalSubmitDialogTitle: String
  val assessmentFinalSubmitDialogBody: (answered: Int, total: Int) -> String
  val assessmentSubmitConfirmAction: String
  val assessmentExitConfirmTitle: String
  val assessmentExitConfirmBody: String
  val assessmentExitSaveAction: String
  val assessmentExitDiscardAction: String
  val assessmentResultTitle: String
  val assessmentScoreLabel: String
  val assessmentStatusPassed: String
  val assessmentStatusNeedsReview: String
  val assessmentStatusUnapprovedNeutral: String
  val assessmentCorrectLabel: String
  val assessmentIncorrectLabel: String
  val assessmentUnansweredLabel: String
  val assessmentDurationLabel: String
  val assessmentVersionLabel: (version: Int) -> String
  val assessmentDifficultyBreakdownTitle: String
  val assessmentReviewAnswersTitle: String
  val assessmentYourAnswerLabel: String
  val assessmentNoAnswerSelected: String
  val assessmentBackToAssessmentsAction: String
  val assessmentDurationFormat: (minutes: Int, seconds: Int) -> String
  val assessmentsAttemptCountLabel: (count: Int) -> String
  val assessmentsBestScoreLabel: (score: Int) -> String
  val assessmentsResumeBadge: String
  val assessmentsOpenAction: String
  val assessmentsInvalidBadge: String
  val assessmentsLockedBadge: String
  val chapterExamSectionTitle: String
  val lessonAssessmentSectionTitle: String
  val progressTotalAttemptsLabel: String
  val progressAverageScoreLabel: String

  // Learning Progress
  val progressTitle: String
  val progressSubtitle: String
  val progressCompletedLessons: String
  val progressAssessmentsPassed: String
  val progressDailyPlansLogged: String
  val progressEmptyTitle: String
  val progressEmptyBody: String

  // Learning History
  val historyTitle: String
  val historySubtitle: String
  val historyEmptyTitle: String
  val historyEmptyBody: String

  // Study Preferences (in Settings)
  val settingsStudyPreferencesTitle: String
  val studyCompactModeLabel: String
  val studyCompactModeDesc: String
  val studyShowTipsLabel: String
  val studyShowTipsDesc: String
  val studyAutoCheckInLabel: String
  val studyAutoCheckInDesc: String

  // Notifications and Reminders
  val remindersTitle: String
  val remindersSubtitle: String
  val remindersAddAction: String
  val remindersEmptyTitle: String
  val remindersEmptyBody: String
  val remindersNewDialogTitle: String
  val remindersEditDialogTitle: String
  val remindersEditAction: String
  val remindersNameLabel: String
  val remindersDefaultTitle: String
  val remindersHourLabel: String
  val remindersMinuteLabel: String
  val remindersInvalidTitleError: String
  val remindersInvalidHourError: String
  val remindersInvalidMinuteError: String
  val remindersPermissionTitle: String
  val remindersPermissionBody: String
  val remindersPermissionGrant: String
  val remindersPermissionGranted: String
  val remindersPermissionDeniedBanner: String

  // Settings & Language Settings
  val settingsTitle: String
  val settingsSubtitle: String
  val settingsLanguageItem: String
  val settingsLanguageSubtitle: (langName: String) -> String
  val settingsRemindersItem: String
  val settingsContentMgmtItem: String
  val settingsAboutItem: String
  val languageSettingsTitle: String
  val languageSettingsSubtitle: String
  val languageEnglishDesc: String
  val languagePersianDesc: String
  val languageRtlIndicator: String

  // Content Management & JSON Import Entry Point
  val contentMgmtTitle: String
  val contentMgmtSubtitle: String
  val contentInstalledPackagesTitle: String
  val contentInstalledEmptyTitle: String
  val contentInstalledEmptyBody: String
  val contentImportHistoryTitle: String
  val contentImportHistoryEmpty: String
  val contentOpenJsonImportAction: String
  val contentPackageVersionBadge: (versionCode: Int) -> String
  val contentPackageSchemaLabel: (schemaVersion: Int) -> String
  val contentPackageChecksumLabel: (shortHash: String) -> String
  val contentImportStatusLabel: (status: String) -> String
  val contentImportOperationLabel: (operationType: String) -> String
  val contentHistoryImportedCountLabel: (count: Int) -> String
  val contentHistoryUpdatedCountLabel: (count: Int) -> String
  val contentHistoryDeprecatedCountLabel: (count: Int) -> String
  val contentHistoryUnchangedCountLabel: (count: Int) -> String
  val contentHistoryConflictCountLabel: (count: Int) -> String
  val contentHistorySkippedCountLabel: (count: Int) -> String
  val contentHistoryVersionTransitionLabel: (prevVersion: String, nextVersion: String) -> String
  val contentVersionHistoryTitle: String
  val contentVersionHistoryEmpty: String
  val contentRevisionsTitle: String
  val contentRevisionsEmpty: String
  val contentChangelogPrefix: (changelog: String) -> String
  val contentRevisionVersionLabel: (prevVersion: Int?, version: Int) -> String
  val jsonImportTitle: String
  val jsonImportSubtitle: String
  val jsonImportPhase3Title: String
  val jsonImportPhase3Body: String
  val jsonImportSafNoticeTitle: String
  val jsonImportSafNoticeBody: String
  val jsonImportSchemaVersionBadge: (majorVersion: Int) -> String
  val jsonImportSafReadyBadge: String
  val jsonImportChecklistTitle: String
  val jsonImportChecklistItems: List<String>
  val jsonImportSelectFileAction: String
  val jsonImportChooseAnotherAction: String
  val jsonImportValidatingTitle: String
  val jsonImportValidatingBody: String
  val jsonImportImportingTitle: String
  val jsonImportImportingBody: String
  val jsonImportUpdatingTitle: String
  val jsonImportUpdatingBody: String
  val jsonImportFileInfoTitle: String
  val jsonImportFileNameLabel: String
  val jsonImportFileFormatLabel: String
  val jsonImportFormatZipBadge: String
  val jsonImportFormatJsonBadge: String
  val jsonImportFileSizeLabel: String
  val jsonImportFileMimeLabel: String
  val jsonImportFileChecksumLabel: String
  val jsonImportReadErrorTitle: String
  val jsonImportVerdictValidTitle: String
  val jsonImportVerdictWarningsTitle: String
  val jsonImportVerdictInvalidTitle: String
  val jsonImportCompatibilityNewBadge: String
  val jsonImportCompatibilityExactDuplicateBadge: String
  val jsonImportCompatibilityOlderRejectedBadge: String
  val jsonImportCompatibilityChecksumConflictBadge: String
  val jsonImportCompatibilityNewerUpdateBadge: String
  val jsonImportCompatibilityIncompatibleBadge: String
  val jsonImportCompatibilityBlockingConflictsBadge: String
  val jsonImportPreviewTitle: String
  val jsonImportUpdatePreviewTitle: String
  val jsonImportVersionTransitionLabel: (installedName: String, installedCode: Int, targetName: String, targetCode: Int) -> String
  val jsonImportChangelogTitle: String
  val jsonImportDiffCardTitle: String
  val jsonImportDiffNewLabel: (count: Int) -> String
  val jsonImportDiffModifiedLabel: (count: Int) -> String
  val jsonImportDiffUnchangedLabel: (count: Int) -> String
  val jsonImportDiffRemovedLabel: (count: Int) -> String
  val jsonImportDiffDeprecatedLabel: (count: Int) -> String
  val jsonImportDiffConflictsLabel: (count: Int) -> String
  val jsonImportDiffMoreItemsLabel: (count: Int) -> String
  val jsonImportDiffChangeLabel: (changeKey: String) -> String
  val jsonImportDiffEntityLabel: (entityStorageKey: String) -> String
  val jsonImportPackageMetaLabel: (versionName: String, versionCode: Int, schemaVersion: Int) -> String
  val jsonImportNewRecordsLabel: (count: Int) -> String
  val jsonImportExistingMatchingLabel: (count: Int) -> String
  val jsonImportConflictsCountLabel: (count: Int) -> String
  val jsonImportCoursesLabel: String
  val jsonImportLevelsLabel: String
  val jsonImportModulesLabel: String
  val jsonImportChaptersLabel: String
  val jsonImportLessonsLabel: String
  val jsonImportObjectivesLabel: String
  val jsonImportBlocksLabel: String
  val jsonImportExercisesLabel: String
  val jsonImportAssessmentsLabel: String
  val jsonImportAssessmentMixLabel: (lessonCount: Int, chapterCount: Int) -> String
  val jsonImportQuestionsLabel: String
  val jsonImportOptionsLabel: String
  val jsonImportAssetsLabel: String
  val jsonImportPackageTypeLabel: (packageType: String) -> String
  val jsonImportBilingualCoverageLabel: (enCount: Int, faCount: Int) -> String
  val jsonImportErrorsTitle: (count: Int) -> String
  val jsonImportWarningsTitle: (count: Int) -> String
  val jsonImportConfirmAction: String
  val jsonImportUpdateConfirmAction: String
  val jsonImportConfirmDisabledHint: String
  val jsonImportConfirmDialogTitle: String
  val jsonImportConfirmUpdateDialogTitle: String
  val jsonImportConfirmDialogBody: (title: String, versionName: String, totalRecords: Int) -> String
  val jsonImportConfirmUpdateDialogBody: (title: String, oldVersion: String, newVersion: String, newCount: Int, modifiedCount: Int, deprecatedCount: Int, unchangedCount: Int) -> String
  val jsonImportConfirmProceedAction: String
  val jsonImportConfirmUpdateProceedAction: String
  val jsonImportSuccessTitle: String
  val jsonImportUpdateSuccessTitle: String
  val jsonImportSuccessBody: (title: String, importedRecords: Int) -> String
  val jsonImportUpdateSuccessBody: (title: String, newVersion: String, newCount: Int, updatedCount: Int, deprecatedCount: Int, unchangedCount: Int) -> String
  val jsonImportInspectCoursesAction: String
  val jsonImportInspectPathAction: String
  val jsonImportFailureTitle: String
  val archivedLessonBadge: String
  val archivedLessonReaderTitle: String
  val archivedLessonReaderBody: String
  val archivedLessonCompletionNote: String
  val safReadErrorCodeLabel: (codeName: String) -> String
  val contentRevisionSummaryLabel: (
    changeKey: String,
    entityTypeKey: String,
    entityId: String,
    prevVersion: Int?,
    nextVersion: Int,
    rawSummary: String,
  ) -> String
  val contentHistorySummaryLabel: (
    status: String,
    isUpdate: Boolean,
    importedCount: Int,
    updatedCount: Int,
    deprecatedCount: Int,
    unchangedCount: Int,
    conflictCount: Int,
    rawSummary: String,
  ) -> String

  // About F ADMIN
  val aboutTitle: String
  val aboutSubtitle: String
  val aboutMissionTitle: String
  val aboutMissionBody: String
  val aboutNativeInstagramTitle: String
  val aboutNativeInstagramBody: String
  val aboutArchitectureTitle: String
  val aboutArchitectureBody: String
  val aboutVersionLabel: String
}

object EnglishFAdminStrings : FAdminStrings {
  override val appName = "F ADMIN"
  override val appSubtitle = "Instagram Account Management Academy"
  override val backContentDescription = "Navigate back"
  override val loadingContentDescription = "Loading content"
  override val progressPercentContentDescription: (Int) -> String = { percent -> "$percent% progress" }
  override val switchLanguageAction = "Language"
  override val offlineBadge = "100% Offline-First"
  override val phaseFoundationBadge = "Unified Local Academy"
  override val navDashboard = "Dashboard"
  override val navPath = "Path"
  override val navCourses = "Courses"
  override val navProgress = "Progress"
  override val navSettings = "Settings"
  override val welcomeHeroTitle = "Master Professional Instagram Account Management"
  override val welcomeHeroSubtitle = "Structured offline education from absolute beginner to senior account administrator using Instagram's native tools."
  override val welcomeAudienceTitle = "Built for Every Account Type"
  override val welcomeAudienceBody = "Designed for personal, business, online shop, corporate, educational, service-provider, creator, and professional brand accounts."
  override val welcomeOfflineTitle = "Unified Offline Learning Environment"
  override val welcomeOfflineBody = "Follow one structured curriculum and standard on this device, with all progress, daily targets, reminders, and assessments stored locally."
  override val welcomeGetStarted = "Enter Learning Workspace"
  override val saveAction = "Save"
  override val cancelAction = "Cancel"
  override val confirmAction = "Delete"
  override val dailyTargetMinutesLabel = "Daily Learning Target"
  override val minutesPerDaySuffix = "min / day"
  override val dashboardHeaderTitle = "F ADMIN Workspace"
  override val dashboardCurrentLevelLabel = "Current Level"
  override val dashboardLevelUnassigned = "Awaiting Curriculum"
  override val dashboardOverallProgressLabel = "Course Progress"
  override val dashboardDailyTargetLabel = "Daily Target"
  override val dashboardDailyMinutesFormat: (Int, Int) -> String = { done, target -> "$done / $target min" }
  override val dashboardStreakLabel = "Learning Streak"
  override val dashboardStreakDaysFormat: (Int) -> String = { days -> "$days days" }
  override val dashboardContinueTitle = "Continue Learning"
  override val dashboardContinueEmptyTitle = "No Active Lesson Yet"
  override val dashboardContinueEmptyBody = "Educational modules and lessons will appear here once content packages are installed."
  override val dashboardContinueAllDoneTitle = "All Lessons Completed"
  override val dashboardContinueAllDoneBody = "You have completed every available lesson. Review your courses or take chapter examinations."
  override val dashboardTodayTitle = "Today's Learning Activities"
  override val dashboardTodayEmptyBody = "Your daily study target is configured. Guided daily lesson tasks will populate after course content is installed."
  override val dashboardTodayActiveBody: (Int, Int) -> String = { done, target -> "Today's lesson goal: $done / $target lessons completed." }
  override val dashboardAssessmentsTitle = "Recent Assessment Results"
  override val dashboardAssessmentsEmptyBody = "No assessment attempts recorded yet."
  override val dashboardRemindersTitle = "Upcoming Reminders"
  override val dashboardRemindersEmptyBody = "No active local reminders configured yet."
  override val dashboardRecentActivityTitle = "Recent Activity"
  override val dashboardRecentActivityEmptyBody = "Learning sessions, completed lessons, and assessment history will appear here."
  override val dashboardQuickActionsTitle = "Workspace Shortcuts"
  override val openDailyLearningAction = "Daily Plan"
  override val openAssessmentsAction = "Assessments"
  override val openHistoryAction = "History"
  override val openContentManagerAction = "Content"
  override val learningPathTitle = "Learning Path"
  override val learningPathSubtitle = "Structured mastery levels from beginner fundamentals to strategic account leadership"
  override val learningPathEmptyTitle = "Learning Path Ready for Content"
  override val learningPathEmptyBody = "Your progression map is wired to the local database. Course levels and modules will appear here once an official package is imported."
  override val learningPathGoToImport = "View Content Management"
  override val coursesTitle = "Courses"
  override val coursesSubtitle = "Native Instagram management tracks across all account models"
  override val coursesEmptyTitle = "No Courses Installed Yet"
  override val coursesEmptyBody = "F ADMIN keeps installed curriculum packages separate from your personal study records. Install course packages in Phase 03 to explore lessons here."
  override val coursesAllAccountTypesNote = "Supports Personal, Business, Online Shop, Corporate, Educational, Service-Provider, Creator & Brand accounts."
  override val courseDetailsTitle = "Course Details"
  override val courseDetailsEmptyTitle = "Course Details Unavailable"
  override val courseDetailsEmptyBody = "Select an installed course to inspect its levels, modules, chapters, and learning objectives."
  override val courseLevelsCountLabel: (Int) -> String = { count -> "$count levels" }
  override val levelDetailsTitle = "Level Details"
  override val moduleDetailsTitle = "Module Details"
  override val chapterDetailsTitle = "Chapter Details"
  override val lessonOverviewTitle = "Lesson Overview"
  override val hierarchyMissingTitle = "Content Unavailable"
  override val hierarchyMissingBody = "This curriculum section was not found or is currently inactive."
  override val hierarchyModulesCountLabel: (Int) -> String = { count -> "$count modules" }
  override val hierarchyChaptersCountLabel: (Int) -> String = { count -> "$count chapters" }
  override val hierarchyLessonsCountLabel: (Int) -> String = { count -> "$count lessons" }
  override val hierarchyMinutesLabel: (Int) -> String = { minutes -> "$minutes min" }
  override val learningObjectivesTitle = "Learning Objectives"
  override val learningObjectivesEmptyBody = "No learning objectives are recorded for this item yet."
  override val curriculumLevelsSectionTitle = "Learning Levels"
  override val curriculumModulesSectionTitle = "Modules"
  override val curriculumChaptersSectionTitle = "Chapters"
  override val curriculumLessonsSectionTitle = "Lessons"
  override val curriculumNoChildrenBody = "No curriculum entries have been added under this section yet."
  override val lessonLockedPolicyNote = "Locked by progression policy. Complete the preceding lesson first."
  override val lessonReaderReadyNote = "This lesson is unlocked and ready for study. Open the interactive reader to study and save progress."
  override val learningPathCourseSelectorTitle = "Available Courses"
  override val learningPathExpandHint = "Expand levels, modules, and chapters or tap any item to open its details."
  override val openDetailsAction = "Inspect"
  override val curriculumAccountScopeLabel = "Target Account Types"
  override val lessonDifficultyLabel: (String) -> String = { difficulty ->
    when (difficulty.trim().lowercase()) {
      "intermediate" -> "Intermediate"
      "advanced" -> "Advanced"
      "professional_mastery" -> "Professional Mastery"
      else -> "Beginner"
    }
  }
  override val lessonStatusLocked = "Locked"
  override val lessonStatusAvailable = "Available"
  override val lessonStatusInProgress = "In Progress"
  override val lessonStatusCompleted = "Completed"
  override val lessonStatusReviewRequired = "Review Required"
  override val lessonOverviewStartReadingAction = "Start Reading"
  override val lessonOverviewContinueReadingAction = "Continue Reading"
  override val lessonOverviewReviewLessonAction = "Review Lesson"
  override val lessonOverviewReadAgainAction = "Read Again"
  override val dashboardContinueResumeAction = "Resume"
  override val readerTitleFallback = "Lesson Reader"
  override val readerBlockNoteTitle = "Important Note"
  override val readerBlockTipTitle = "Pro Tip"
  override val readerBlockWarningTitle = "Warning"
  override val readerBlockExampleBadge = "Example"
  override val readerBlockStepsBadge = "Step-by-Step Guide"
  override val readerImageUnavailableTitle = "Local visual asset unavailable"
  override val readerUnsupportedBlockTitle = "Unsupported Content Block"
  override val readerUnsupportedBlockMessage: (String) -> String = { blockType -> "Block type \"$blockType\" is not supported by this version of F ADMIN." }
  override val readerMalformedBlockTitle = "Malformed Content Block"
  override val readerProgressLabel: (Int) -> String = { percent -> "$percent% read" }
  override val readerBlockCounterLabel: (Int, Int) -> String = { current, total -> "Section $current of $total" }
  override val readerContentEmptyTitle = "No Lesson Content Available"
  override val readerContentEmptyBody = "This lesson currently has no readable content blocks in the local curriculum database."
  override val readerLockedTitle = "Lesson Locked"
  override val readerLockedBody = "Sequential progression requires completing the previous lesson or prerequisite level before reading this lesson."
  override val readerExercisesSectionTitle = "Practical Exercises"
  override val readerExercisesChecklistHint = "Complete all practical tasks before marking this lesson as completed."
  override val readerExerciseToggleHint: (String) -> String = { title -> "Toggle exercise: $title" }
  override val readerEndReachedBadge = "End of lesson reached"
  override val readerCompletionCardTitle = "Lesson Completion"
  override val readerCompletionBlockedContent = "Valid readable lesson content is required before completion."
  override val readerCompletionBlockedEnd = "Scroll to the end of this lesson before marking it as completed."
  override val readerCompletionBlockedExercises = "Complete all practical exercises above before confirming completion."
  override val readerCompletionReadyBody = "You have reached the end of this lesson. Confirm below to record completion and unlock what comes next."
  override val readerMarkCompletedAction = "Mark Lesson as Completed"
  override val readerConfirmCompletionTitle = "Confirm Lesson Completion"
  override val readerConfirmCompletionBody = "Mark this lesson as completed? Your local mastery progress and sequential unlocks will update immediately."
  override val readerConfirmCompletionAction = "Confirm Completion"
  override val readerCompletedStatusTitle = "Lesson Completed"
  override val readerCompletedTimestampLabel: (String) -> String = { formatted -> "Completed on $formatted" }
  override val readerNextUnlockedHint = "The next lesson in your learning path is now unlocked."
  override val readerPreviousLessonAction = "Previous Lesson"
  override val readerNextLessonAction = "Next Lesson"
  override val readerNextLessonLockedHint = "Complete the current lesson first to unlock the next lesson."
  override val readerReturnToChapterAction = "Return to Chapter"
  override val readerReturnToCurriculumAction = "Return to Curriculum"
  override val readerBookmarkAddDesc = "Bookmark lesson"
  override val readerBookmarkRemoveDesc = "Remove bookmark"
  override val readerBookmarkSavedBadge = "Bookmarked"
  override val readerNotesButtonDesc = "Personal notes"
  override val readerNotesTitle = "Personal Study Notes"
  override val readerNotesSubtitle = "Stored locally on this device without altering the curriculum"
  override val readerNotesEmptyBody = "No personal notes added for this lesson yet."
  override val readerNoteInputLabel = "Personal Note"
  override val readerNoteInputPlaceholder = "Write your key takeaway or reminder for this lesson..."
  override val readerNoteAddAction = "Add Note"
  override val readerNoteEditTitle = "Edit Note"
  override val readerNoteSaveAction = "Save Note"
  override val readerNoteDeleteAction = "Delete Note"
  override val readerNoteEditDesc = "Edit note"
  override val readerNoteDeleteDesc = "Delete note"
  override val readerCloseAction = "Close"
  override val readerNativeWorkflowTipTitle = "Native Instagram Workflow Tip"
  override val readerNativeWorkflowTipBody = "Keep Instagram's native Professional Dashboard, Insights, and Settings screens ready to inspect each concept first-hand without relying on third-party tools."
  override val bookmarksSectionTitle = "Bookmarked Lessons"
  override val bookmarksEmptyBody = "No lessons bookmarked yet. Bookmark any lesson inside the reader to revisit it quickly."
  override val historyDayLabel: (Long) -> String = { day -> "Day $day" }
  override val historyMinutesFormat: (Int, Int) -> String = { done, target -> "$done/$target min" }
  override val levelBadgeFormat: (Int) -> String = { levelNumber -> "L$levelNumber" }
  override val dailyLearningTitle = "Daily Learning"
  override val dailyLearningSubtitle = "Configure your daily study cadence and learning target"
  override val dailyTargetEditorTitle = "Today's Target Configuration"
  override val dailyTargetLessonsLabel = "Target Lessons Today"
  override val dailySavePlanAction = "Save Daily Plan"
  override val dailyPlanSavedMessage = "Daily learning plan updated."
  override val dailyTodaySummaryTitle = "Today's Study Progress"
  override val dailyCurriculumReadyTitle = "Ready for Today's Study"
  override val dailyCurriculumReadyBody = "Open your next available lesson or explore your installed courses to record study minutes toward today's target."
  override val dailyOpenNextLessonAction = "Continue Next Lesson"
  override val dailyOpenCoursesAction = "Browse Courses"
  override val dailyActivitiesEmptyTitle = "No Scheduled Lessons for Today"
  override val dailyActivitiesEmptyBody = "Daily lesson assignments will appear once curriculum packages are imported."
  override val assessmentsTitle = "Assessments"
  override val assessmentsSubtitle = "Evaluate practical Instagram administration mastery"
  override val assessmentsAvailableTab = "Assessments"
  override val assessmentsAttemptsTab = "My Attempts"
  override val assessmentsEmptyTitle = "No Assessments Installed"
  override val assessmentsEmptyBody = "Scenario quizzes and native Instagram workflow evaluations will be enabled in the assessment module."
  override val assessmentsAttemptsEmptyTitle = "No Attempts Recorded"
  override val assessmentsAttemptsEmptyBody = "Your completed assessment scores and review records will be stored locally on this device."
  override val assessmentTypeLesson = "Lesson Assessment"
  override val assessmentTypeChapter = "Chapter Examination"
  override val assessmentTypeUnknown = "Assessment"
  override val difficultyEasy = "Easy"
  override val difficultyMedium = "Medium"
  override val difficultyDifficult = "Difficult"
  override val difficultyChallenging = "Challenging"
  override val feedbackModePractice = "Practice Mode"
  override val feedbackModeExam = "Formal Exam Mode"
  override val feedbackModePracticeDesc = "Immediate feedback, correct answer, and explanation are available after checking each question."
  override val feedbackModeExamDesc = "Correct answers and explanations remain withheld until final exam submission."
  override val assessmentValidationFailedTitle = "Assessment Validation Failed"
  override val assessmentValidationFailedBody = "This assessment failed structural or question quality checks and cannot start until fixed."
  override val assessmentMissingTitle = "Assessment Unavailable"
  override val assessmentMissingBody = "This assessment record could not be found in the local database."
  override val assessmentLockedTitle = "Assessment Locked"
  override val assessmentLockedLessonBody = "Complete the prerequisite lessons to unlock this lesson before starting its assessment."
  override val assessmentLockedChapterBody = "Unlock this chapter by reaching its first lesson before starting the chapter examination."
  override val assessmentIntroOverviewTitle = "Assessment Blueprint"
  override val assessmentQuestionCountLabel: (Int) -> String = { count -> "$count questions" }
  override val assessmentDifficultyMixTitle = "Difficulty Distribution (Easy → Challenging)"
  override val assessmentDifficultyMixItem: (String, Int) -> String = { label, count -> "$label: $count" }
  override val assessmentPassingRuleApproved: (Int) -> String = { threshold -> "Approved passing threshold: $threshold%" }
  override val assessmentPassingRuleUnapproved = "Score is recorded without a pass/fail label (no approved passing threshold)."
  override val assessmentStartAction = "Start Assessment"
  override val assessmentResumeAction = "Resume Attempt"
  override val assessmentRetakeAction = "Retake Assessment"
  override val assessmentDiscardSessionAction = "Discard In-Progress Attempt"
  override val assessmentPastAttemptsTitle = "Previous Attempts"
  override val assessmentAttemptNumberLabel: (Int) -> String = { attemptNumber -> "Attempt #$attemptNumber" }
  override val assessmentQuestionProgressLabel: (Int, Int) -> String = { current, total -> "Question $current of $total" }
  override val assessmentAnsweredCountLabel: (Int, Int) -> String = { answered, total -> "$answered/$total answered" }
  override val assessmentUnansweredCountLabel: (Int) -> String = { unanswered -> "$unanswered unanswered" }
  override val assessmentScenarioLabel = "Practical Scenario"
  override val assessmentCheckAnswerAction = "Check Answer"
  override val assessmentPreviousQuestionAction = "Previous"
  override val assessmentNextQuestionAction = "Next"
  override val assessmentSubmitAction = "Submit"
  override val assessmentSubmittingLabel = "Submitting..."
  override val assessmentNavigatorAction = "Questions"
  override val assessmentNavigatorTitle = "Question Navigator"
  override val assessmentAnsweredBadge = "Answered"
  override val assessmentUnansweredBadge = "Unanswered"
  override val assessmentCorrectFeedbackTitle = "Correct Answer"
  override val assessmentIncorrectFeedbackTitle = "Incorrect Answer"
  override val assessmentCorrectAnswerLabel = "Correct Answer"
  override val assessmentExplanationLabel = "Explanation"
  override val assessmentCurrentScoreLabel: (Int, Int) -> String = { correct, checked -> "Checked Score: $correct / $checked" }
  override val assessmentIncompleteDialogTitle = "Unanswered Questions Remaining"
  override val assessmentIncompleteDialogBody: (Int, Int) -> String = { unanswered, total -> "You still have $unanswered unanswered out of $total questions. Unanswered questions count as 0. Submit anyway?" }
  override val assessmentFinalSubmitDialogTitle = "Submit Assessment"
  override val assessmentFinalSubmitDialogBody: (Int, Int) -> String = { answered, total -> "Submit your answers ($answered of $total answered)? Your attempt will be scored and saved permanently." }
  override val assessmentSubmitConfirmAction = "Submit Final Answers"
  override val assessmentExitConfirmTitle = "Leave Active Assessment?"
  override val assessmentExitConfirmBody = "Your current answers remain saved locally so you can resume later, or you can discard this in-progress attempt."
  override val assessmentExitSaveAction = "Save & Exit"
  override val assessmentExitDiscardAction = "Discard Attempt"
  override val assessmentResultTitle = "Assessment Result"
  override val assessmentScoreLabel = "Final Score"
  override val assessmentStatusPassed = "Passed"
  override val assessmentStatusNeedsReview = "Below Approved Threshold"
  override val assessmentStatusUnapprovedNeutral = "Score Recorded"
  override val assessmentCorrectLabel = "Correct"
  override val assessmentIncorrectLabel = "Incorrect"
  override val assessmentUnansweredLabel = "Unanswered"
  override val assessmentDurationLabel = "Duration"
  override val assessmentVersionLabel: (Int) -> String = { version -> "v$version" }
  override val assessmentDifficultyBreakdownTitle = "Difficulty Breakdown"
  override val assessmentReviewAnswersTitle = "Question & Answer Review"
  override val assessmentYourAnswerLabel = "Your Answer"
  override val assessmentNoAnswerSelected = "No answer selected"
  override val assessmentBackToAssessmentsAction = "All Assessments"
  override val assessmentDurationFormat: (Int, Int) -> String = { minutes, seconds -> if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s" }
  override val assessmentsAttemptCountLabel: (Int) -> String = { count -> "$count attempts" }
  override val assessmentsBestScoreLabel: (Int) -> String = { score -> "Best: $score%" }
  override val assessmentsResumeBadge = "In Progress"
  override val assessmentsOpenAction = "Open"
  override val assessmentsInvalidBadge = "Invalid"
  override val assessmentsLockedBadge = "Locked"
  override val chapterExamSectionTitle = "Chapter Examination"
  override val lessonAssessmentSectionTitle = "Lesson Assessment"
  override val progressTotalAttemptsLabel = "Assessment Attempts"
  override val progressAverageScoreLabel = "Average Score"
  override val progressTitle = "Learning Progress"
  override val progressSubtitle = "Mastery metrics calculated strictly from stored local records"
  override val progressCompletedLessons = "Completed Lessons"
  override val progressAssessmentsPassed = "Assessments Passed"
  override val progressDailyPlansLogged = "Active Study Days"
  override val progressEmptyTitle = "Zero Progress Recorded Yet"
  override val progressEmptyBody = "Metrics remain at 0% until you complete real lessons and assessments. Nothing is simulated."
  override val historyTitle = "Learning History"
  override val historySubtitle = "Chronological log of your local study activity"
  override val historyEmptyTitle = "No Learning History Yet"
  override val historyEmptyBody = "Completed lessons, assessment attempts, and daily learning milestones will appear here in chronological order."
  override val settingsStudyPreferencesTitle = "Study Preferences"
  override val studyCompactModeLabel = "Compact Dashboard Cards"
  override val studyCompactModeDesc = "Use denser summary cards across the study workspace"
  override val studyShowTipsLabel = "Show Native Instagram Workflow Tips"
  override val studyShowTipsDesc = "Display native tool tips during guided lessons"
  override val studyAutoCheckInLabel = "Daily Study Check-In"
  override val studyAutoCheckInDesc = "Automatically prepare today's study cadence on launch"
  override val remindersTitle = "Notifications & Reminders"
  override val remindersSubtitle = "Local offline study reminders scheduled on this device"
  override val remindersAddAction = "Add Reminder"
  override val remindersEmptyTitle = "No Local Reminders Set"
  override val remindersEmptyBody = "Add a local reminder schedule on this device. No network connection is required."
  override val remindersNewDialogTitle = "New Local Reminder"
  override val remindersEditDialogTitle = "Edit Local Reminder"
  override val remindersEditAction = "Edit reminder"
  override val remindersNameLabel = "Reminder Title"
  override val remindersDefaultTitle = "Daily Instagram Study"
  override val remindersHourLabel = "Hour (0-23)"
  override val remindersMinuteLabel = "Minute (0-59)"
  override val remindersInvalidTitleError = "Enter a reminder title."
  override val remindersInvalidHourError = "Enter an hour from 0 to 23."
  override val remindersInvalidMinuteError = "Enter a minute from 0 to 59."
  override val remindersPermissionTitle = "Notification Permission"
  override val remindersPermissionBody = "Grant notification permission so local study alarms can alert this device on Android 13+."
  override val remindersPermissionGrant = "Allow Notifications"
  override val remindersPermissionGranted = "Notification Permission Ready"
  override val remindersPermissionDeniedBanner = "Notification permission is currently denied. Schedules stay saved locally and will notify once permission is enabled in Settings."
  override val settingsTitle = "Settings"
  override val settingsSubtitle = "Application preferences, study options, and offline content"
  override val settingsLanguageItem = "Language & Layout Direction"
  override val settingsLanguageSubtitle: (String) -> String = { lang -> "Current: $lang" }
  override val settingsRemindersItem = "Notifications & Reminders"
  override val settingsContentMgmtItem = "Content Management"
  override val settingsAboutItem = "About F ADMIN"
  override val languageSettingsTitle = "Language Settings"
  override val languageSettingsSubtitle = "Switch instantly between English (LTR) and Persian (RTL)"
  override val languageEnglishDesc = "Inter typography · Left-to-Right layout"
  override val languagePersianDesc = "Vazirmatn typography · Right-to-Left layout"
  override val languageRtlIndicator = "Active Direction: LTR (Left-to-Right)"
  override val contentMgmtTitle = "Content Management"
  override val contentMgmtSubtitle = "Offline curriculum packages, schema versioning, and import logs"
  override val contentInstalledPackagesTitle = "Installed Content Packages"
  override val contentInstalledEmptyTitle = "No Content Packages Installed"
  override val contentInstalledEmptyBody = "Import a verified JSON curriculum package using Android's system document picker (SAF) to add courses, lessons, and assessments offline."
  override val contentImportHistoryTitle = "Import History"
  override val contentImportHistoryEmpty = "No JSON package imports have been executed yet."
  override val contentOpenJsonImportAction = "Import JSON Package"
  override val contentPackageVersionBadge: (Int) -> String = { versionCode -> "v$versionCode" }
  override val contentPackageSchemaLabel: (Int) -> String = { schema -> "Schema v$schema" }
  override val contentPackageChecksumLabel: (String) -> String = { hash -> "SHA-256: $hash" }
  override val contentImportStatusLabel: (String) -> String = { status ->
    when (status.trim().lowercase()) {
      "succeeded", "success", "completed" -> "Succeeded"
      "skipped_duplicate" -> "Skipped (Duplicate)"
      "rejected_invalid" -> "Rejected (Invalid)"
      "failed", "error" -> "Failed"
      "pending", "in_progress" -> "Pending"
      else -> status
    }
  }
  override val contentImportOperationLabel: (String) -> String = { op ->
    when (op.trim().lowercase()) {
      "package_update" -> "Package Update"
      else -> "Initial Install"
    }
  }
  override val contentHistoryImportedCountLabel: (Int) -> String = { count -> "$count new" }
  override val contentHistoryUpdatedCountLabel: (Int) -> String = { count -> "$count updated" }
  override val contentHistoryDeprecatedCountLabel: (Int) -> String = { count -> "$count deprecated" }
  override val contentHistoryUnchangedCountLabel: (Int) -> String = { count -> "$count unchanged" }
  override val contentHistoryConflictCountLabel: (Int) -> String = { count -> "$count conflicts" }
  override val contentHistorySkippedCountLabel: (Int) -> String = { count -> "$count skipped" }
  override val contentHistoryVersionTransitionLabel: (String, String) -> String = { prev, next -> "$prev → $next" }
  override val contentVersionHistoryTitle = "Package Version History"
  override val contentVersionHistoryEmpty = "No package version entries recorded yet."
  override val contentRevisionsTitle = "Content Revision Log"
  override val contentRevisionsEmpty = "No entity revisions recorded yet."
  override val contentChangelogPrefix: (String) -> String = { log -> "Changelog: $log" }
  override val contentRevisionVersionLabel: (Int?, Int) -> String = { prev, version ->
    if (prev != null) "v$prev → v$version" else "v$version"
  }
  override val jsonImportTitle = "Import & Update Course Package"
  override val jsonImportSubtitle = "SAF .zip / .json picker, diff preview, and atomic Room updates"
  override val jsonImportPhase3Title = "Offline ZIP & JSON Course Import Engine"
  override val jsonImportPhase3Body = "Select an official modular .zip course archive (manifest + modules + assets) or a legacy .json package. F ADMIN verifies security boundaries, UTF-8, SHA-256, schema, assessments, and version compatibility before importing."
  override val jsonImportSafNoticeTitle = "Privacy-First Storage Access Framework"
  override val jsonImportSafNoticeBody = "Files are read strictly through Android's system document picker (SAF) up to 20 MiB with Zip-Slip/Zip-Bomb defense, strict UTF-8, and SHA-256 verification. Zero network or broad storage permissions are used."
  override val jsonImportSchemaVersionBadge: (Int) -> String = { majorVersion -> "Schema v$majorVersion" }
  override val jsonImportSafReadyBadge = "SAF Ready"
  override val jsonImportChecklistTitle = "Validation & Update Guarantees"
  override val jsonImportChecklistItems = listOf(
    "Zip Slip, Zip Bomb & symlink protection with strict UTF-8 and SHA-256 verification up to 20 MiB",
    "Complete hierarchy, block-type, and 20Q/30Q assessment validation before DB writes",
    "Deterministic diff preview (New, Modified, Unchanged, Removed, Deprecated, Conflicts) before applying updates",
    "Atomic Room transactions that roll back completely on any failure",
    "Existing learner progress, attempts, snapshots, notes, bookmarks, and reminders remain preserved",
  )
  override val jsonImportSelectFileAction = "Select Course File (.ZIP / .JSON)"
  override val jsonImportChooseAnotherAction = "Choose Another File"
  override val jsonImportValidatingTitle = "Validating Course Package..."
  override val jsonImportValidatingBody = "Checking archive security, SHA-256, UTF-8 encoding, version compatibility, diff entries, content blocks, and assessments."
  override val jsonImportImportingTitle = "Installing Curriculum Package..."
  override val jsonImportImportingBody = "Writing validated package records inside an atomic local Room transaction."
  override val jsonImportUpdatingTitle = "Applying Curriculum Package Update..."
  override val jsonImportUpdatingBody = "Applying version diff atomically while preserving learner progress and historical assessment snapshots."
  override val jsonImportFileInfoTitle = "Selected File Metadata"
  override val jsonImportFileNameLabel = "File Name"
  override val jsonImportFileFormatLabel = "Package Format"
  override val jsonImportFormatZipBadge = "Official ZIP Archive"
  override val jsonImportFormatJsonBadge = "Single JSON Package"
  override val jsonImportFileSizeLabel = "File Size"
  override val jsonImportFileMimeLabel = "MIME Type"
  override val jsonImportFileChecksumLabel = "SHA-256"
  override val jsonImportReadErrorTitle = "Unable to Read Selected File"
  override val jsonImportVerdictValidTitle = "Validation Passed — Ready to Proceed"
  override val jsonImportVerdictWarningsTitle = "Valid With Warnings — Ready to Proceed"
  override val jsonImportVerdictInvalidTitle = "Validation Failed — Action Blocked"
  override val jsonImportCompatibilityNewBadge = "New Package"
  override val jsonImportCompatibilityExactDuplicateBadge = "Exact Duplicate"
  override val jsonImportCompatibilityOlderRejectedBadge = "Older Version Rejected"
  override val jsonImportCompatibilityChecksumConflictBadge = "Same-Version Checksum Conflict"
  override val jsonImportCompatibilityNewerUpdateBadge = "Compatible Newer Version"
  override val jsonImportCompatibilityIncompatibleBadge = "Incompatible Package"
  override val jsonImportCompatibilityBlockingConflictsBadge = "Update With Blocking Conflicts"
  override val jsonImportPreviewTitle = "Package Import Preview"
  override val jsonImportUpdatePreviewTitle = "Package Update Preview"
  override val jsonImportVersionTransitionLabel: (String, Int, String, Int) -> String = { installedName, installedCode, targetName, targetCode ->
    "Installed: $installedName (v$installedCode) → Incoming: $targetName (v$targetCode)"
  }
  override val jsonImportChangelogTitle = "Release Changelog"
  override val jsonImportDiffCardTitle = "Deterministic Update Diff"
  override val jsonImportDiffNewLabel: (Int) -> String = { count -> "$count New" }
  override val jsonImportDiffModifiedLabel: (Int) -> String = { count -> "$count Modified" }
  override val jsonImportDiffUnchangedLabel: (Int) -> String = { count -> "$count Unchanged" }
  override val jsonImportDiffRemovedLabel: (Int) -> String = { count -> "$count Removed" }
  override val jsonImportDiffDeprecatedLabel: (Int) -> String = { count -> "$count Deprecated" }
  override val jsonImportDiffConflictsLabel: (Int) -> String = { count -> "$count Conflicts" }
  override val jsonImportDiffMoreItemsLabel: (Int) -> String = { count -> "+$count more changes in this update" }
  override val jsonImportDiffChangeLabel: (String) -> String = { changeKey ->
    when (changeKey.uppercase()) {
      "NEW" -> "NEW"
      "MODIFIED" -> "MODIFIED"
      "REMOVED" -> "REMOVED"
      "DEPRECATED" -> "DEPRECATED"
      "CONFLICT" -> "CONFLICT"
      "UNCHANGED" -> "UNCHANGED"
      else -> changeKey
    }
  }
  override val jsonImportDiffEntityLabel: (String) -> String = { key ->
    when (key.lowercase()) {
      "course" -> "Course"
      "level" -> "Level"
      "module" -> "Module"
      "chapter" -> "Chapter"
      "lesson" -> "Lesson"
      "learning_objective" -> "Objective"
      "lesson_content" -> "Block"
      "practical_exercise" -> "Exercise"
      "assessment" -> "Assessment"
      "question" -> "Question"
      "answer_option" -> "Option"
      else -> key
    }
  }
  override val jsonImportPackageMetaLabel: (String, Int, Int) -> String = { versionName, versionCode, schemaVersion ->
    "Version $versionName (code $versionCode) · Schema v$schemaVersion"
  }
  override val jsonImportNewRecordsLabel: (Int) -> String = { count -> "$count new records" }
  override val jsonImportExistingMatchingLabel: (Int) -> String = { count -> "$count already installed" }
  override val jsonImportConflictsCountLabel: (Int) -> String = { count -> "$count conflicts" }
  override val jsonImportCoursesLabel = "Courses"
  override val jsonImportLevelsLabel = "Levels"
  override val jsonImportModulesLabel = "Modules"
  override val jsonImportChaptersLabel = "Chapters"
  override val jsonImportLessonsLabel = "Lessons"
  override val jsonImportObjectivesLabel = "Objectives"
  override val jsonImportBlocksLabel = "Content Blocks"
  override val jsonImportExercisesLabel = "Exercises"
  override val jsonImportAssessmentsLabel = "Assessments"
  override val jsonImportAssessmentMixLabel: (Int, Int) -> String = { lessonCount, chapterCount ->
    "$lessonCount lesson / $chapterCount chapter exam"
  }
  override val jsonImportQuestionsLabel = "Questions"
  override val jsonImportOptionsLabel = "Answer Options"
  override val jsonImportAssetsLabel = "Local Visual Assets"
  override val jsonImportPackageTypeLabel: (String) -> String = { packageType ->
    when (packageType.trim().lowercase()) {
      "module_package" -> "1-Module Package"
      "full_course_package" -> "Full Course Package (12 Modules)"
      else -> packageType
    }
  }
  override val jsonImportBilingualCoverageLabel: (Int, Int) -> String = { enCount, faCount ->
    "Localized items: $enCount EN · $faCount FA"
  }
  override val jsonImportErrorsTitle: (Int) -> String = { count -> "Blocking Validation Errors ($count)" }
  override val jsonImportWarningsTitle: (Int) -> String = { count -> "Non-Blocking Warnings ($count)" }
  override val jsonImportConfirmAction = "Confirm & Import Package"
  override val jsonImportUpdateConfirmAction = "Confirm & Update Package"
  override val jsonImportConfirmDisabledHint = "Resolve blocking validation errors, version conflicts, or checksum conflicts before continuing."
  override val jsonImportConfirmDialogTitle = "Confirm Offline Package Import"
  override val jsonImportConfirmUpdateDialogTitle = "Confirm Atomic Package Update"
  override val jsonImportConfirmDialogBody: (String, String, Int) -> String = { title, versionName, totalRecords ->
    "Install \"$title\" ($versionName) with $totalRecords curriculum records into the local database? Your existing progress, attempts, notes, bookmarks, and reminders will not be modified."
  }
  override val jsonImportConfirmUpdateDialogBody: (String, String, String, Int, Int, Int, Int) -> String = { title, oldVersion, newVersion, newCount, modifiedCount, deprecatedCount, unchangedCount ->
    "Update \"$title\" from $oldVersion to $newVersion?\n\nDiff summary: $newCount new, $modifiedCount modified, $deprecatedCount deprecated/removed, $unchangedCount unchanged.\n\nAll learner progress, bookmarks, notes, reminders, and historical assessment attempts/scores remain safely preserved."
  }
  override val jsonImportConfirmProceedAction = "Install Package"
  override val jsonImportConfirmUpdateProceedAction = "Apply Update"
  override val jsonImportSuccessTitle = "Package Imported Successfully"
  override val jsonImportUpdateSuccessTitle = "Package Updated Successfully"
  override val jsonImportSuccessBody: (String, Int) -> String = { title, importedRecords ->
    "\"$title\" was verified and installed atomically ($importedRecords curriculum records added). Local learner records remained untouched."
  }
  override val jsonImportUpdateSuccessBody: (String, String, Int, Int, Int, Int) -> String = { title, newVersion, newCount, updatedCount, deprecatedCount, unchangedCount ->
    "\"$title\" updated atomically to $newVersion ($newCount new, $updatedCount modified, $deprecatedCount deprecated, $unchangedCount unchanged). Learner progress and past assessment attempts remained intact."
  }
  override val jsonImportInspectCoursesAction = "Inspect Courses"
  override val jsonImportInspectPathAction = "Open Learning Path"
  override val jsonImportFailureTitle = "Operation Not Completed"
  override val archivedLessonBadge = "Archived"
  override val archivedLessonReaderTitle = "Archived Lesson (Read-Only)"
  override val archivedLessonReaderBody = "This lesson was removed or archived in a curriculum update. Your completed progress, bookmarks, and personal study notes remain preserved."
  override val archivedLessonCompletionNote = "Completion actions are disabled because this lesson is archived."
  override val safReadErrorCodeLabel: (String) -> String = { codeName ->
    when (codeName.uppercase()) {
      "REMOTE_OR_UNSUPPORTED_URI" -> "Unsupported or remote URI"
      "PERMISSION_DENIED" -> "File access permission denied"
      "UNSUPPORTED_FILE_TYPE" -> "Unsupported file format"
      "FILE_NOT_FOUND" -> "File not found"
      "EMPTY_FILE" -> "Empty file"
      "FILE_TOO_LARGE" -> "File exceeds 20 MB limit"
      "INVALID_UTF8" -> "Invalid UTF-8 encoding"
      "IO_ERROR" -> "Local file read error"
      "ZIP_INVALID_ARCHIVE" -> "Invalid or corrupted ZIP archive"
      "ZIP_SECURITY_VIOLATION" -> "Blocked ZIP security violation"
      "ZIP_MISSING_ENTRY" -> "Required file missing from ZIP archive"
      else -> codeName
    }
  }
  override val contentRevisionSummaryLabel: (String, String, String, Int?, Int, String) -> String = { _, _, _, _, _, rawSummary ->
    rawSummary
  }
  override val contentHistorySummaryLabel: (String, Boolean, Int, Int, Int, Int, Int, String) -> String = { _, _, _, _, _, _, _, rawSummary ->
    rawSummary
  }
  override val aboutTitle = "About F ADMIN"
  override val aboutSubtitle = "Offline-first Instagram account administration academy"
  override val aboutMissionTitle = "Universal Account Mastery"
  override val aboutMissionBody = "F ADMIN trains learners from beginner to professional Instagram account manager across personal, business, online shop, corporate, educational, service-provider, creator, and brand accounts."
  override val aboutNativeInstagramTitle = "Native Instagram Focus"
  override val aboutNativeInstagramBody = "Curriculum architecture prioritizes Instagram's native insights, content workflows, community management, and account governance without relying on third-party video editors."
  override val aboutArchitectureTitle = "Offline-First Native Architecture"
  override val aboutArchitectureBody = "Built natively in Kotlin with Jetpack Compose, Material 3, Room, DataStore, Navigation Compose, and full RTL/LTR support."
  override val aboutVersionLabel = "F ADMIN Academy · Offline Architecture (v1.0)"
}

object PersianFAdminStrings : FAdminStrings {
  override val appName = "F ADMIN"
  override val appSubtitle = "آکادمی جامع مدیریت حرفه‌ای اینستاگرام"
  override val backContentDescription = "بازگشت"
  override val loadingContentDescription = "در حال بارگذاری محتوا"
  override val progressPercentContentDescription: (Int) -> String = { percent -> "$percent درصد پیشرفت" }
  override val switchLanguageAction = "زبان"
  override val offlineBadge = "۱۰۰٪ آفلاین و مستقل"
  override val phaseFoundationBadge = "محیط یادگیری یکپارچه"
  override val navDashboard = "داشبورد"
  override val navPath = "مسیر یادگیری"
  override val navCourses = "دوره‌ها"
  override val navProgress = "پیشرفت"
  override val navSettings = "تنظیمات"
  override val welcomeHeroTitle = "مدیریت حرفه‌ای اکانت‌های اینستاگرام را اصولی بیاموزید"
  override val welcomeHeroSubtitle = "آموزش ساختاریافته و آفلاین از سطح کاملاً مبتدی تا ادمین حرفه‌ای با تمرکز بر ابزارها و قابلیت‌های بومی خود اینستاگرام."
  override val welcomeAudienceTitle = "مناسب برای همه نوع اکانت"
  override val welcomeAudienceBody = "طراحی‌شده برای مدیریت پیج‌های شخصی، کسب‌وکار، فروشگاه آنلاین، شرکتی، آموزشی، خدماتی، تولید محتوا و برندهای حرفه‌ای."
  override val welcomeOfflineTitle = "محیط یادگیری محلی و یکپارچه"
  override val welcomeOfflineBody = "مسیر آموزشی واحد با استاندارد حرفه‌ای روی دستگاه شما؛ تمام پیشرفت‌ها، برنامه روزانه، یادآورها و آزمون‌ها به صورت آفلاین ذخیره می‌شوند."
  override val welcomeGetStarted = "ورود به محیط یادگیری"
  override val saveAction = "ذخیره"
  override val cancelAction = "انصراف"
  override val confirmAction = "حذف"
  override val dailyTargetMinutesLabel = "هدف مطالعه روزانه"
  override val minutesPerDaySuffix = "دقیقه در روز"
  override val dashboardHeaderTitle = "فضای کاری F ADMIN"
  override val dashboardCurrentLevelLabel = "سطح فعلی"
  override val dashboardLevelUnassigned = "در انتظار محتوا"
  override val dashboardOverallProgressLabel = "پیشرفت کل"
  override val dashboardDailyTargetLabel = "هدف روزانه"
  override val dashboardDailyMinutesFormat: (Int, Int) -> String = { done, target -> "$done از $target دقیقه" }
  override val dashboardStreakLabel = "تداوم مطالعه"
  override val dashboardStreakDaysFormat: (Int) -> String = { days -> "$days روز" }
  override val dashboardContinueTitle = "ادامه یادگیری"
  override val dashboardContinueEmptyTitle = "هنوز درس فعالی ثبت نشده است"
  override val dashboardContinueEmptyBody = "پس از نصب بسته‌های آموزشی، درس‌های جاری و دکمه ادامه یادگیری در این بخش نمایش داده می‌شوند."
  override val dashboardContinueAllDoneTitle = "تمام درس‌ها تکمیل شده‌اند"
  override val dashboardContinueAllDoneBody = "شما تمام درس‌های موجود را تکمیل کرده‌اید. برای مرور یا شرکت در آزمون فصل به بخش دوره‌ها بروید."
  override val dashboardTodayTitle = "فعالیت‌های یادگیری امروز"
  override val dashboardTodayEmptyBody = "هدف مطالعه روزانه شما ثبت شده است. تکالیف آموزشی روزانه پس از نصب محتوای دوره نمایش داده می‌شوند."
  override val dashboardTodayActiveBody: (Int, Int) -> String = { done, target -> "هدف درس امروز: $done از $target درس تکمیل شده است." }
  override val dashboardAssessmentsTitle = "نتایج آزمون‌های اخیر"
  override val dashboardAssessmentsEmptyBody = "هنوز آزمونی ثبت نشده است."
  override val dashboardRemindersTitle = "یادآورهای پیش‌رو"
  override val dashboardRemindersEmptyBody = "یادآور فعالی تنظیم نشده است."
  override val dashboardRecentActivityTitle = "فعالیت‌های اخیر"
  override val dashboardRecentActivityEmptyBody = "تاریخچه مطالعه درس‌ها، آزمون‌ها و فعالیت‌های روزانه در این بخش نمایش داده می‌شود."
  override val dashboardQuickActionsTitle = "دسترسی سریع"
  override val openDailyLearningAction = "برنامه روزانه"
  override val openAssessmentsAction = "آزمون‌ها"
  override val openHistoryAction = "تاریخچه"
  override val openContentManagerAction = "مدیریت محتوا"
  override val learningPathTitle = "مسیر یادگیری"
  override val learningPathSubtitle = "نقشه گام‌به‌گام تسلط از مبانی مقدماتی تا مدیریت استراتژیک پیج"
  override val learningPathEmptyTitle = "مسیر یادگیری آماده دریافت محتواست"
  override val learningPathEmptyBody = "ساختار سطوح و فصل‌ها در پایگاه‌داده آماده است. پس از وارد کردن بسته آموزشی، مسیر یادگیری اینجا نمایش داده می‌شود."
  override val learningPathGoToImport = "مشاهده مدیریت محتوا"
  override val coursesTitle = "دوره‌ها"
  override val coursesSubtitle = "دوره‌های جامع مدیریت اینستاگرام برای تمام مدل‌های اکانت"
  override val coursesEmptyTitle = "هنوز دوره‌ای نصب نشده است"
  override val coursesEmptyBody = "در F ADMIN محتوای دوره‌ها از سوابق مطالعه شخصی شما جداست. پس از وارد کردن بسته محتوا، دوره‌ها اینجا ظاهر می‌شوند."
  override val coursesAllAccountTypesNote = "پوشش کامل پیج‌های شخصی، کسب‌وکار، فروشگاه آنلاین، شرکتی، آموزشی، خدماتی، کریتور و برند حرفه‌ای."
  override val courseDetailsTitle = "جزئیات دوره"
  override val courseDetailsEmptyTitle = "جزئیات دوره در دسترس نیست"
  override val courseDetailsEmptyBody = "با نصب دوره، سطوح، ماژول‌ها، فصل‌ها و اهداف آموزشی هر دوره در این صفحه نمایش داده می‌شوند."
  override val courseLevelsCountLabel: (Int) -> String = { count -> "$count سطح" }
  override val levelDetailsTitle = "جزئیات سطح"
  override val moduleDetailsTitle = "جزئیات ماژول"
  override val chapterDetailsTitle = "جزئیات فصل"
  override val lessonOverviewTitle = "نمای کلی درس"
  override val hierarchyMissingTitle = "محتوا در دسترس نیست"
  override val hierarchyMissingBody = "این بخش آموزشی یافت نشد یا در حال حاضر غیرفعال است."
  override val hierarchyModulesCountLabel: (Int) -> String = { count -> "$count ماژول" }
  override val hierarchyChaptersCountLabel: (Int) -> String = { count -> "$count فصل" }
  override val hierarchyLessonsCountLabel: (Int) -> String = { count -> "$count درس" }
  override val hierarchyMinutesLabel: (Int) -> String = { minutes -> "$minutes دقیقه" }
  override val learningObjectivesTitle = "اهداف یادگیری"
  override val learningObjectivesEmptyBody = "هنوز هدف یادگیری برای این بخش ثبت نشده است."
  override val curriculumLevelsSectionTitle = "سطوح یادگیری"
  override val curriculumModulesSectionTitle = "ماژول‌ها"
  override val curriculumChaptersSectionTitle = "فصل‌ها"
  override val curriculumLessonsSectionTitle = "درس‌ها"
  override val curriculumNoChildrenBody = "هنوز موردی در این بخش ثبت نشده است."
  override val lessonLockedPolicyNote = "طبق ترتیب پیشرفت دوره قفل است. ابتدا درس قبلی را تکمیل کنید."
  override val lessonReaderReadyNote = "این درس باز است و آماده مطالعه می‌باشد. برای خواندن محتوا و ثبت پیشرفت، درس‌خوان تعاملی را باز کنید."
  override val learningPathCourseSelectorTitle = "دوره‌های موجود"
  override val learningPathExpandHint = "برای مشاهده زیرمجموعه‌ها باز کنید یا برای جزئیات روی هر بخش بزنید."
  override val openDetailsAction = "جزئیات"
  override val curriculumAccountScopeLabel = "اکانت‌های هدف"
  override val lessonDifficultyLabel: (String) -> String = { difficulty ->
    when (difficulty.trim().lowercase()) {
      "intermediate" -> "متوسط"
      "advanced" -> "پیشرفته"
      "professional_mastery" -> "تسلط حرفه‌ای"
      else -> "مبتدی"
    }
  }
  override val lessonStatusLocked = "قفل‌شده"
  override val lessonStatusAvailable = "در دسترس"
  override val lessonStatusInProgress = "در حال مطالعه"
  override val lessonStatusCompleted = "تکمیل‌شده"
  override val lessonStatusReviewRequired = "نیازمند مرور"
  override val lessonOverviewStartReadingAction = "شروع مطالعه"
  override val lessonOverviewContinueReadingAction = "ادامه مطالعه"
  override val lessonOverviewReviewLessonAction = "مرور درس"
  override val lessonOverviewReadAgainAction = "مطالعه مجدد"
  override val dashboardContinueResumeAction = "ادامه"
  override val readerTitleFallback = "درس‌خوان"
  override val readerBlockNoteTitle = "نکته مهم"
  override val readerBlockTipTitle = "پیشنهاد کاربردی"
  override val readerBlockWarningTitle = "هشدار مهم"
  override val readerBlockExampleBadge = "مثال واقعی"
  override val readerBlockStepsBadge = "راهنمای گام‌به‌گام"
  override val readerImageUnavailableTitle = "تصویر محلی در دسترس نیست"
  override val readerUnsupportedBlockTitle = "بخش محتوای پشتیبانی‌نشده"
  override val readerUnsupportedBlockMessage: (String) -> String = { blockType -> "نوع بلوک «$blockType» در این نسخه از F ADMIN پشتیبانی نمی‌شود." }
  override val readerMalformedBlockTitle = "بلوک محتوای نامعتبر"
  override val readerProgressLabel: (Int) -> String = { percent -> "$percent٪ مطالعه شده" }
  override val readerBlockCounterLabel: (Int, Int) -> String = { current, total -> "بخش $current از $total" }
  override val readerContentEmptyTitle = "محتوایی برای این درس ثبت نشده است"
  override val readerContentEmptyBody = "در حال حاضر هیچ بلوک محتوای قابل مطالعه‌ای برای این درس در پایگاه‌داده محلی وجود ندارد."
  override val readerLockedTitle = "این درس قفل است"
  override val readerLockedBody = "طبق ترتیب آموزشی دوره، ابتدا باید درس یا سطح پیش‌نیاز را تکمیل کنید تا دسترسی به این درس باز شود."
  override val readerExercisesSectionTitle = "تمرین‌های عملی"
  override val readerExercisesChecklistHint = "تمام تمرین‌های عملی این بخش را پیش از ثبت تکمیل درس انجام دهید."
  override val readerExerciseToggleHint: (String) -> String = { title -> "تغییر وضعیت تمرین: $title" }
  override val readerEndReachedBadge = "به پایان محتوای درس رسیدید"
  override val readerCompletionCardTitle = "تکمیل درس"
  override val readerCompletionBlockedContent = "برای تکمیل درس، وجود محتوای معتبر الزامی است."
  override val readerCompletionBlockedEnd = "لطفاً ابتدا تا پایان محتوای درس مطالعه کنید."
  override val readerCompletionBlockedExercises = "ابتدا تمام تمرین‌های عملی بالا را تیک بزنید."
  override val readerCompletionReadyBody = "مطالعه این درس به پایان رسید. برای ثبت پیشرفت و باز شدن درس بعدی، تکمیل درس را تایید کنید."
  override val readerMarkCompletedAction = "ثبت تکمیل درس"
  override val readerConfirmCompletionTitle = "تایید تکمیل درس"
  override val readerConfirmCompletionBody = "آیا از ثبت تکمیل این درس مطمئن هستید؟ درصد پیشرفت شما و قفل درس بعدی بلافاصله به‌روزرسانی می‌شود."
  override val readerConfirmCompletionAction = "تایید و تکمیل"
  override val readerCompletedStatusTitle = "این درس تکمیل شده است"
  override val readerCompletedTimestampLabel: (String) -> String = { formatted -> "تاریخ تکمیل: $formatted" }
  override val readerNextUnlockedHint = "درس بعدی در مسیر یادگیری شما اکنون باز شد."
  override val readerPreviousLessonAction = "درس قبلی"
  override val readerNextLessonAction = "درس بعدی"
  override val readerNextLessonLockedHint = "برای باز شدن درس بعدی، ابتدا همین درس را تکمیل کنید."
  override val readerReturnToChapterAction = "بازگشت به فصل"
  override val readerReturnToCurriculumAction = "بازگشت به مسیر یادگیری"
  override val readerBookmarkAddDesc = "نشانک‌گذاری درس"
  override val readerBookmarkRemoveDesc = "حذف نشانک"
  override val readerBookmarkSavedBadge = "نشانک‌شده"
  override val readerNotesButtonDesc = "یادداشت‌های شخصی"
  override val readerNotesTitle = "یادداشت‌های شخصی مطالعه"
  override val readerNotesSubtitle = "به‌صورت محلی روی دستگاه شما ذخیره می‌شوند و محتوای دوره را تغییر نمی‌دهند"
  override val readerNotesEmptyBody = "هنوز یادداشتی برای این درس ثبت نکرده‌اید."
  override val readerNoteInputLabel = "یادداشت شخصی"
  override val readerNoteInputPlaceholder = "نکته کلیدی یا جمع‌بندی خودتان از این درس را بنویسید..."
  override val readerNoteAddAction = "افزودن یادداشت"
  override val readerNoteEditTitle = "ویرایش یادداشت"
  override val readerNoteSaveAction = "ذخیره یادداشت"
  override val readerNoteDeleteAction = "حذف یادداشت"
  override val readerNoteEditDesc = "ویرایش یادداشت"
  override val readerNoteDeleteDesc = "حذف یادداشت"
  override val readerCloseAction = "بستن"
  override val readerNativeWorkflowTipTitle = "نکته کاربردی ابزارهای بومی اینستاگرام"
  override val readerNativeWorkflowTipBody = "برای تمرین عملی هر بخش، داشبورد حرفه‌ای (Professional Dashboard)، آمار بومی (Insights) و تنظیمات خود اینستاگرام را بدون استفاده از ابزارهای جانبی بررسی کنید."
  override val bookmarksSectionTitle = "درس‌های نشانک‌شده"
  override val bookmarksEmptyBody = "هنوز درسی نشانک‌گذاری نشده است. برای دسترسی سریع، هر درسی را داخل درس‌خوان نشانک کنید."
  override val historyDayLabel: (Long) -> String = { day -> "روز $day" }
  override val historyMinutesFormat: (Int, Int) -> String = { done, target -> "$done از $target دقیقه" }
  override val levelBadgeFormat: (Int) -> String = { levelNumber -> "سطح $levelNumber" }
  override val dailyLearningTitle = "یادگیری روزانه"
  override val dailyLearningSubtitle = "تنظیم ریتم مطالعه و هدف روزانه"
  override val dailyTargetEditorTitle = "تنظیم هدف امروز"
  override val dailyTargetLessonsLabel = "تعداد درس هدف امروز"
  override val dailySavePlanAction = "ذخیره برنامه روزانه"
  override val dailyPlanSavedMessage = "برنامه روزانه با موفقیت ذخیره شد."
  override val dailyTodaySummaryTitle = "پیشرفت مطالعه امروز"
  override val dailyCurriculumReadyTitle = "آماده برای مطالعه امروز"
  override val dailyCurriculumReadyBody = "درس در دسترس بعدی را مطالعه کنید یا وارد دوره‌ها شوید تا زمان مطالعه و پیشرفت امروز شما ثبت شود."
  override val dailyOpenNextLessonAction = "ادامه درس بعدی"
  override val dailyOpenCoursesAction = "مشاهده دوره‌ها"
  override val dailyActivitiesEmptyTitle = "برنامه درسی فعالی برای امروز نیست"
  override val dailyActivitiesEmptyBody = "پس از نصب بسته‌های آموزشی، درس‌های پیشنهادی امروز در این قسمت نمایش داده می‌شوند."
  override val assessmentsTitle = "آزمون‌ها و ارزیابی"
  override val assessmentsSubtitle = "سنجش عملی مهارت مدیریت بومی اینستاگرام"
  override val assessmentsAvailableTab = "آزمون‌ها"
  override val assessmentsAttemptsTab = "نتایج من"
  override val assessmentsEmptyTitle = "هنوز آزمونی نصب نشده است"
  override val assessmentsEmptyBody = "آزمون‌های سناریومحور و ارزیابی‌های تخصصی در ماژول آزمون فعال خواهند شد."
  override val assessmentsAttemptsEmptyTitle = "هنوز آزمونی ثبت نشده است"
  override val assessmentsAttemptsEmptyBody = "نمرات و سوابق آزمون‌های شما به صورت محلی در این دستگاه ذخیره می‌شوند."
  override val assessmentTypeLesson = "ارزیابی درس"
  override val assessmentTypeChapter = "آزمون فصل"
  override val assessmentTypeUnknown = "آزمون"
  override val difficultyEasy = "آسان"
  override val difficultyMedium = "متوسط"
  override val difficultyDifficult = "دشوار"
  override val difficultyChallenging = "چالشی"
  override val feedbackModePractice = "حالت تمرینی"
  override val feedbackModeExam = "حالت آزمون رسمی"
  override val feedbackModePracticeDesc = "پس از بررسی هر سوال، درستی پاسخ، گزینه صحیح و توضیح آموزشی بلافاصله نمایش داده می‌شود."
  override val feedbackModeExamDesc = "پاسخ صحیح و توضیحات تا زمان ثبت نهایی آزمون پنهان می‌مانند."
  override val assessmentValidationFailedTitle = "خطا در اعتبارسنجی آزمون"
  override val assessmentValidationFailedBody = "ساختار یا سوالات این آزمون با استانداردهای کیفی مطابقت ندارد و تا زمان اصلاح قابل شروع نیست."
  override val assessmentMissingTitle = "آزمون در دسترس نیست"
  override val assessmentMissingBody = "اطلاعات این آزمون در پایگاه‌داده محلی یافت نشد."
  override val assessmentLockedTitle = "آزمون قفل است"
  override val assessmentLockedLessonBody = "برای شرکت در ارزیابی این درس، ابتدا درس‌های پیش‌نیاز را تکمیل کنید تا دسترسی درس باز شود."
  override val assessmentLockedChapterBody = "برای شرکت در آزمون فصل، ابتدا باید به نخستین درس این فصل دسترسی پیدا کنید."
  override val assessmentIntroOverviewTitle = "ساختار آزمون"
  override val assessmentQuestionCountLabel: (Int) -> String = { count -> "$count سوال" }
  override val assessmentDifficultyMixTitle = "توزیع سطح دشواری (آسان ← چالشی)"
  override val assessmentDifficultyMixItem: (String, Int) -> String = { label, count -> "$label: $count" }
  override val assessmentPassingRuleApproved: (Int) -> String = { threshold -> "حد نصاب قبولی تاییدشده: $threshold٪" }
  override val assessmentPassingRuleUnapproved = "نمره بدون برچسب قبولی/ردی ثبت می‌شود (حد نصاب تاییدشده تعیین نشده است)."
  override val assessmentStartAction = "شروع آزمون"
  override val assessmentResumeAction = "ادامه آزمون نیمه‌تمام"
  override val assessmentRetakeAction = "شرکت مجدد در آزمون"
  override val assessmentDiscardSessionAction = "لغو آزمون نیمه‌تمام"
  override val assessmentPastAttemptsTitle = "سوابق تلاش‌های قبلی"
  override val assessmentAttemptNumberLabel: (Int) -> String = { attemptNumber -> "نوبت $attemptNumber" }
  override val assessmentQuestionProgressLabel: (Int, Int) -> String = { current, total -> "سوال $current از $total" }
  override val assessmentAnsweredCountLabel: (Int, Int) -> String = { answered, total -> "$answered از $total پاسخ‌داده‌شده" }
  override val assessmentUnansweredCountLabel: (Int) -> String = { unanswered -> "$unanswered بی‌پاسخ" }
  override val assessmentScenarioLabel = "سناریوی عملی"
  override val assessmentCheckAnswerAction = "بررسی پاسخ"
  override val assessmentPreviousQuestionAction = "سوال قبلی"
  override val assessmentNextQuestionAction = "سوال بعدی"
  override val assessmentSubmitAction = "ثبت نهایی"
  override val assessmentSubmittingLabel = "در حال ثبت..."
  override val assessmentNavigatorAction = "فهرست سوالات"
  override val assessmentNavigatorTitle = "راهنمای سوالات"
  override val assessmentAnsweredBadge = "پاسخ‌داده‌شده"
  override val assessmentUnansweredBadge = "بی‌پاسخ"
  override val assessmentCorrectFeedbackTitle = "پاسخ صحیح است"
  override val assessmentIncorrectFeedbackTitle = "پاسخ نادرست است"
  override val assessmentCorrectAnswerLabel = "پاسخ صحیح"
  override val assessmentExplanationLabel = "توضیح آموزشی"
  override val assessmentCurrentScoreLabel: (Int, Int) -> String = { correct, checked -> "امتیاز بررسی‌شده: $correct از $checked" }
  override val assessmentIncompleteDialogTitle = "سوالات بی‌پاسخ باقی مانده‌اند"
  override val assessmentIncompleteDialogBody: (Int, Int) -> String = { unanswered, total -> "شما هنوز به $unanswered سوال از $total سوال پاسخ نداده‌اید. امتیاز سوالات بی‌پاسخ صفر است. آیا آزمون ثبت شود؟" }
  override val assessmentFinalSubmitDialogTitle = "تایید ثبت نهایی آزمون"
  override val assessmentFinalSubmitDialogBody: (Int, Int) -> String = { answered, total -> "آیا از ثبت نهایی پاسخ‌ها ($answered از $total پاسخ‌داده‌شده) مطمئن هستید؟ نتیجه به صورت دائمی ذخیره خواهد شد." }
  override val assessmentSubmitConfirmAction = "ثبت نهایی پاسخ‌ها"
  override val assessmentExitConfirmTitle = "خروج از آزمون فعال؟"
  override val assessmentExitConfirmBody = "پاسخ‌های فعلی شما روی دستگاه ذخیره می‌مانند تا بعداً ادامه دهید، یا می‌توانید این نوبت نیمه‌تمام را لغو کنید."
  override val assessmentExitSaveAction = "ذخیره و خروج"
  override val assessmentExitDiscardAction = "حذف آزمون نیمه‌تمام"
  override val assessmentResultTitle = "نتیجه آزمون"
  override val assessmentScoreLabel = "نمره نهایی"
  override val assessmentStatusPassed = "قبول‌شده"
  override val assessmentStatusNeedsReview = "کمتر از حد نصاب تاییدشده"
  override val assessmentStatusUnapprovedNeutral = "نمره ثبت شد"
  override val assessmentCorrectLabel = "صحیح"
  override val assessmentIncorrectLabel = "غلط"
  override val assessmentUnansweredLabel = "بی‌پاسخ"
  override val assessmentDurationLabel = "مدت زمان"
  override val assessmentVersionLabel: (Int) -> String = { version -> "نسخه $version" }
  override val assessmentDifficultyBreakdownTitle = "تحلیل بر اساس سطح دشواری"
  override val assessmentReviewAnswersTitle = "مرور سوالات و پاسخ‌ها"
  override val assessmentYourAnswerLabel = "پاسخ شما"
  override val assessmentNoAnswerSelected = "پاسخی انتخاب نشد"
  override val assessmentBackToAssessmentsAction = "بازگشت به آزمون‌ها"
  override val assessmentDurationFormat: (Int, Int) -> String = { minutes, seconds -> if (minutes > 0) "$minutes دقیقه و $seconds ثانیه" else "$seconds ثانیه" }
  override val assessmentsAttemptCountLabel: (Int) -> String = { count -> "$count نوبت" }
  override val assessmentsBestScoreLabel: (Int) -> String = { score -> "بهترین نمره: $score٪" }
  override val assessmentsResumeBadge = "در حال انجام"
  override val assessmentsOpenAction = "مشاهده"
  override val assessmentsInvalidBadge = "نامعتبر"
  override val assessmentsLockedBadge = "قفل‌شده"
  override val chapterExamSectionTitle = "آزمون جامع فصل"
  override val lessonAssessmentSectionTitle = "ارزیابی درس"
  override val progressTotalAttemptsLabel = "تعداد آزمون‌ها"
  override val progressAverageScoreLabel = "میانگین نمره"
  override val progressTitle = "پیشرفت یادگیری"
  override val progressSubtitle = "شاخص‌های واقعی محاسبه‌شده از داده‌های محلی دستگاه"
  override val progressCompletedLessons = "درس‌های تکمیل‌شده"
  override val progressAssessmentsPassed = "آزمون‌های قبول‌شده"
  override val progressDailyPlansLogged = "روزهای مطالعه ثبت‌شده"
  override val progressEmptyTitle = "هنوز پیشرفتی ثبت نشده است"
  override val progressEmptyBody = "تا زمان مطالعه درس‌های واقعی و شرکت در آزمون‌ها، تمام شاخص‌ها به صورت صادقانه ۰٪ باقی می‌مانند."
  override val historyTitle = "تاریخچه یادگیری"
  override val historySubtitle = "گزارش زمانی فعالیت‌های آموزشی شما"
  override val historyEmptyTitle = "تاریخچه‌ای ثبت نشده است"
  override val historyEmptyBody = "درس‌های مطالعه شده، آزمون‌ها و برنامه روزانه شما به ترتیب زمانی در این صفحه ثبت می‌شوند."
  override val settingsStudyPreferencesTitle = "ترجیحات مطالعه"
  override val studyCompactModeLabel = "کارت‌های فشرده داشبورد"
  override val studyCompactModeDesc = "نمایش فشرده‌تر اطلاعات در فضای کاری مطالعه"
  override val studyShowTipsLabel = "نمایش نکات ابزارهای بومی اینستاگرام"
  override val studyShowTipsDesc = "نمایش راهنماهای کاربردی در درس‌های آینده"
  override val studyAutoCheckInLabel = "ثبت خودکار برنامه روزانه"
  override val studyAutoCheckInDesc = "آماده‌سازی خودکار برنامه مطالعه هنگام ورود به برنامه"
  override val remindersTitle = "اعلان‌ها و یادآورها"
  override val remindersSubtitle = "یادآورهای محلی آفلاین زمان‌بندی‌شده روی این دستگاه"
  override val remindersAddAction = "افزودن یادآور"
  override val remindersEmptyTitle = "یادآوری تنظیم نشده است"
  override val remindersEmptyBody = "یک زمان یادآور محلی روی دستگاه تعریف کنید. هیچ نیازی به اینترنت وجود ندارد."
  override val remindersNewDialogTitle = "یادآور محلی جدید"
  override val remindersEditDialogTitle = "ویرایش یادآور محلی"
  override val remindersEditAction = "ویرایش یادآور"
  override val remindersNameLabel = "عنوان یادآور"
  override val remindersDefaultTitle = "مطالعه روزانه اینستاگرام"
  override val remindersHourLabel = "ساعت (۰ تا ۲۳)"
  override val remindersMinuteLabel = "دقیقه (۰ تا ۵۹)"
  override val remindersInvalidTitleError = "عنوان یادآور را وارد کنید."
  override val remindersInvalidHourError = "ساعت باید بین ۰ تا ۲۳ باشد."
  override val remindersInvalidMinuteError = "دقیقه باید بین ۰ تا ۵۹ باشد."
  override val remindersPermissionTitle = "مجوز اعلان دستگاه"
  override val remindersPermissionBody = "برای ارسال یادآورهای محلی در اندروید ۱۳ و بالاتر، مجوز اعلان را تایید کنید."
  override val remindersPermissionGrant = "تایید مجوز اعلان"
  override val remindersPermissionGranted = "مجوز اعلان آماده است"
  override val remindersPermissionDeniedBanner = "مجوز اعلان رد شده است. زمان‌بندی‌های شما به صورت محلی ذخیره می‌مانند و پس از فعال‌سازی مجوز در تنظیمات، اعلان نمایش داده می‌شود."
  override val settingsTitle = "تنظیمات"
  override val settingsSubtitle = "پیکربندی برنامه، ترجیحات مطالعه و محتوای آفلاین"
  override val settingsLanguageItem = "زبان و جهت چیدمان"
  override val settingsLanguageSubtitle: (String) -> String = { lang -> "زبان فعال: $lang" }
  override val settingsRemindersItem = "اعلان‌ها و یادآورها"
  override val settingsContentMgmtItem = "مدیریت محتوا"
  override val settingsAboutItem = "درباره F ADMIN"
  override val languageSettingsTitle = "تنظیمات زبان"
  override val languageSettingsSubtitle = "تغییر آنی بین فارسی (راست‌به‌چپ) و انگلیسی (چپ‌به‌راست)"
  override val languageEnglishDesc = "فونت Inter · چیدمان چپ‌به‌راست (LTR)"
  override val languagePersianDesc = "فونت وزیرمتن · چیدمان راست‌به‌چپ (RTL)"
  override val languageRtlIndicator = "جهت چیدمان فعال: RTL (راست‌به‌چپ)"
  override val contentMgmtTitle = "مدیریت محتوا"
  override val contentMgmtSubtitle = "بسته‌های آموزشی آفلاین، نسخه‌بندی و تاریخچه ورود محتوا"
  override val contentInstalledPackagesTitle = "بسته‌های محتوای نصب‌شده"
  override val contentInstalledEmptyTitle = "بسته‌ای نصب نشده است"
  override val contentInstalledEmptyBody = "برای افزودن دوره‌ها، درس‌ها و آزمون‌ها به صورت آفلاین، یک بسته JSON معتبر را از طریق انتخابگر سیستم (SAF) وارد کنید."
  override val contentImportHistoryTitle = "تاریخچه ورود بسته‌ها"
  override val contentImportHistoryEmpty = "هنوز هیچ بسته JSON وارد نشده است."
  override val contentOpenJsonImportAction = "ورود بسته JSON"
  override val contentPackageVersionBadge: (Int) -> String = { versionCode -> "نسخه $versionCode" }
  override val contentPackageSchemaLabel: (Int) -> String = { schema -> "ساختار نسخه $schema" }
  override val contentPackageChecksumLabel: (String) -> String = { hash -> "امضای SHA-256: $hash" }
  override val contentImportStatusLabel: (String) -> String = { status ->
    when (status.trim().lowercase()) {
      "succeeded", "success", "completed" -> "موفق"
      "skipped_duplicate" -> "رد شده (تکراری)"
      "rejected_invalid" -> "رد شده (نامعتبر)"
      "failed", "error" -> "ناموفق"
      "pending", "in_progress" -> "در حال انجام"
      else -> status
    }
  }
  override val contentImportOperationLabel: (String) -> String = { op ->
    when (op.trim().lowercase()) {
      "package_update" -> "به‌روزرسانی بسته"
      else -> "نصب اولیه"
    }
  }
  override val contentHistoryImportedCountLabel: (Int) -> String = { count -> "$count مورد جدید" }
  override val contentHistoryUpdatedCountLabel: (Int) -> String = { count -> "$count مورد ویرایش" }
  override val contentHistoryDeprecatedCountLabel: (Int) -> String = { count -> "$count منقضی‌شده" }
  override val contentHistoryUnchangedCountLabel: (Int) -> String = { count -> "$count بدون تغییر" }
  override val contentHistoryConflictCountLabel: (Int) -> String = { count -> "$count تداخل" }
  override val contentHistorySkippedCountLabel: (Int) -> String = { count -> "$count مورد نادیده گرفته شد" }
  override val contentHistoryVersionTransitionLabel: (String, String) -> String = { prev, next -> "$prev ← $next" }
  override val contentVersionHistoryTitle = "تاریخچه نسخه‌های بسته‌ها"
  override val contentVersionHistoryEmpty = "هنوز هیچ سابقه نسخه‌ای ثبت نشده است."
  override val contentRevisionsTitle = "گزارش تغییرات و بازبینی محتوا"
  override val contentRevisionsEmpty = "هنوز هیچ بازبینی محتوایی ثبت نشده است."
  override val contentChangelogPrefix: (String) -> String = { log -> "تغییرات نسخه: $log" }
  override val contentRevisionVersionLabel: (Int?, Int) -> String = { prev, version ->
    if (prev != null) "نسخه $prev ← نسخه $version" else "نسخه $version"
  }
  override val jsonImportTitle = "ورود و به‌روزرسانی بسته آموزشی"
  override val jsonImportSubtitle = "انتخاب فایل .zip / .json با SAF، پیش‌نمایش و به‌روزرسانی تراکنشی در Room"
  override val jsonImportPhase3Title = "موتور آفلاین ورود بسته‌های ZIP و JSON"
  override val jsonImportPhase3Body = "یک فایل آرشیو رسمی .zip (شامل manifest، ماژول‌ها و تصاویر) یا یک فایل .json را انتخاب کنید. F ADMIN پیش از ثبت، امنیت فایل، UTF-8، SHA-256، ساختار، آزمون‌ها و سازگاری نسخه را بررسی می‌کند."
  override val jsonImportSafNoticeTitle = "معماری امن بدون مجوز دسترسی کل حافظه"
  override val jsonImportSafNoticeBody = "فایل‌ها تنها با انتخاب مستقیم شما از طریق انتخابگر رسمی سیستم (SAF) تا سقف ۲۰ مگابایت با محافظت در برابر Zip Slip و Zip Bomb، بررسی UTF-8 و SHA-256 خوانده می‌شوند."
  override val jsonImportSchemaVersionBadge: (Int) -> String = { majorVersion -> "ساختار نسخه $majorVersion" }
  override val jsonImportSafReadyBadge = "آماده برای SAF"
  override val jsonImportChecklistTitle = "تضمین‌های اعتبارسنجی و به‌روزرسانی"
  override val jsonImportChecklistItems = listOf(
    "محافظت در برابر Zip Slip، Zip Bomb و لینک‌های مخرب با بررسی UTF-8 و SHA-256 تا سقف ۲۰ مگابایت",
    "اعتبارسنجی کامل سلسله‌مراتب، بلوک‌های محتوا و آزمون‌های ۲۰ و ۳۰ سوالی پیش از ثبت",
    "محاسبه و پیش‌نمایش دقیق تغییرات (جدید، ویرایش‌شده، بدون تغییر، حذف‌شده، منقضی‌شده، تداخل)",
    "تراکنش اتمی Room با بازگشت کامل تغییرات در صورت بروز خطا",
    "حفظ کامل پیشرفت یادگیری، سوابق آزمون‌ها، یادداشت‌ها، نشانک‌ها و یادآورهای کاربر",
  )
  override val jsonImportSelectFileAction = "انتخاب فایل دوره (.ZIP / .JSON)"
  override val jsonImportChooseAnotherAction = "انتخاب فایل دیگر"
  override val jsonImportValidatingTitle = "در حال اعتبارسنجی بسته آموزشی..."
  override val jsonImportValidatingBody = "بررسی امنیت آرشیو، امضای SHA-256، رمزگذاری UTF-8، سازگاری نسخه، بلوک‌های درس و استاندارد آزمون‌ها."
  override val jsonImportImportingTitle = "در حال نصب بسته آموزشی..."
  override val jsonImportImportingBody = "ذخیره‌سازی تراکنشی و ایمن اطلاعات تاییدشده در پایگاه‌داده محلی Room."
  override val jsonImportUpdatingTitle = "در حال اعمال به‌روزرسانی بسته..."
  override val jsonImportUpdatingBody = "اعمال تراکنشی تغییرات نسخه همراه با حفظ کامل پیشرفت و سوابق تاریخی آزمون‌های کاربر."
  override val jsonImportFileInfoTitle = "مشخصات فایل انتخاب‌شده"
  override val jsonImportFileNameLabel = "نام فایل"
  override val jsonImportFileFormatLabel = "قالب بسته"
  override val jsonImportFormatZipBadge = "بسته رسمی ZIP"
  override val jsonImportFormatJsonBadge = "بسته تک‌فایلی JSON"
  override val jsonImportFileSizeLabel = "حجم فایل"
  override val jsonImportFileMimeLabel = "نوع MIME"
  override val jsonImportFileChecksumLabel = "امضای SHA-256"
  override val jsonImportReadErrorTitle = "خطا در خواندن فایل انتخاب‌شده"
  override val jsonImportVerdictValidTitle = "اعتبارسنجی موفق — آماده برای ادامه"
  override val jsonImportVerdictWarningsTitle = "معتبر همراه با هشدار — آماده برای ادامه"
  override val jsonImportVerdictInvalidTitle = "اعتبارسنجی ناموفق — عملیات مسدود شد"
  override val jsonImportCompatibilityNewBadge = "بسته جدید"
  override val jsonImportCompatibilityExactDuplicateBadge = "تکراری دقیق"
  override val jsonImportCompatibilityOlderRejectedBadge = "نسخه قدیمی‌تر رد شد"
  override val jsonImportCompatibilityChecksumConflictBadge = "تعارض امضای نسخه هم‌شماره"
  override val jsonImportCompatibilityNewerUpdateBadge = "نسخه جدیدتر سازگار"
  override val jsonImportCompatibilityIncompatibleBadge = "بسته ناسازگار"
  override val jsonImportCompatibilityBlockingConflictsBadge = "به‌روزرسانی دارای تداخل مسدودکننده"
  override val jsonImportPreviewTitle = "پیش‌نمایش بسته پیش از ورود"
  override val jsonImportUpdatePreviewTitle = "پیش‌نمایش به‌روزرسانی بسته"
  override val jsonImportVersionTransitionLabel: (String, Int, String, Int) -> String = { installedName, installedCode, targetName, targetCode ->
    "نصب‌شده: $installedName (نسخه $installedCode) ← ورودی: $targetName (نسخه $targetCode)"
  }
  override val jsonImportChangelogTitle = "فهرست تغییرات نسخه"
  override val jsonImportDiffCardTitle = "تغییرات دقیق بسته (Diff)"
  override val jsonImportDiffNewLabel: (Int) -> String = { count -> "$count جدید" }
  override val jsonImportDiffModifiedLabel: (Int) -> String = { count -> "$count ویرایش‌شده" }
  override val jsonImportDiffUnchangedLabel: (Int) -> String = { count -> "$count بدون تغییر" }
  override val jsonImportDiffRemovedLabel: (Int) -> String = { count -> "$count حذف‌شده" }
  override val jsonImportDiffDeprecatedLabel: (Int) -> String = { count -> "$count منقضی‌شده" }
  override val jsonImportDiffConflictsLabel: (Int) -> String = { count -> "$count تداخل" }
  override val jsonImportDiffMoreItemsLabel: (Int) -> String = { count -> "+$count تغییر دیگر در این به‌روزرسانی" }
  override val jsonImportDiffChangeLabel: (String) -> String = { changeKey ->
    when (changeKey.uppercase()) {
      "NEW" -> "جدید"
      "MODIFIED" -> "ویرایش‌شده"
      "REMOVED" -> "حذف‌شده"
      "DEPRECATED" -> "منقضی‌شده"
      "CONFLICT" -> "تداخل"
      "UNCHANGED" -> "بدون تغییر"
      else -> changeKey
    }
  }
  override val jsonImportDiffEntityLabel: (String) -> String = { key ->
    when (key.lowercase()) {
      "course" -> "دوره"
      "level" -> "سطح"
      "module" -> "ماژول"
      "chapter" -> "فصل"
      "lesson" -> "درس"
      "learning_objective" -> "هدف آموزشی"
      "lesson_content" -> "بلوک محتوا"
      "practical_exercise" -> "تمرین عملی"
      "assessment" -> "آزمون"
      "question" -> "سوال"
      "answer_option" -> "گزینه"
      else -> key
    }
  }
  override val jsonImportPackageMetaLabel: (String, Int, Int) -> String = { versionName, versionCode, schemaVersion ->
    "نسخه $versionName (کد $versionCode) · ساختار نسخه $schemaVersion"
  }
  override val jsonImportNewRecordsLabel: (Int) -> String = { count -> "$count رکورد جدید" }
  override val jsonImportExistingMatchingLabel: (Int) -> String = { count -> "$count مورد از قبل نصب‌شده" }
  override val jsonImportConflictsCountLabel: (Int) -> String = { count -> "$count تداخل" }
  override val jsonImportCoursesLabel = "دوره‌ها"
  override val jsonImportLevelsLabel = "سطوح"
  override val jsonImportModulesLabel = "ماژول‌ها"
  override val jsonImportChaptersLabel = "فصل‌ها"
  override val jsonImportLessonsLabel = "درس‌ها"
  override val jsonImportObjectivesLabel = "اهداف"
  override val jsonImportBlocksLabel = "بلوک‌های محتوا"
  override val jsonImportExercisesLabel = "تمرین‌های عملی"
  override val jsonImportAssessmentsLabel = "آزمون‌ها"
  override val jsonImportAssessmentMixLabel: (Int, Int) -> String = { lessonCount, chapterCount ->
    "$lessonCount ارزیابی درس / $chapterCount آزمون فصل"
  }
  override val jsonImportQuestionsLabel = "سوالات"
  override val jsonImportOptionsLabel = "گزینه‌ها"
  override val jsonImportAssetsLabel = "فایل‌های تصویر محلی"
  override val jsonImportPackageTypeLabel: (String) -> String = { packageType ->
    when (packageType.trim().lowercase()) {
      "module_package" -> "بسته تک‌ماژول"
      "full_course_package" -> "بسته دوره کامل (۱۲ ماژول)"
      else -> packageType
    }
  }
  override val jsonImportBilingualCoverageLabel: (Int, Int) -> String = { enCount, faCount ->
    "پوشش زبانی: $enCount انگلیسی · $faCount فارسی"
  }
  override val jsonImportErrorsTitle: (Int) -> String = { count -> "خطاهای مسدودکننده ($count)" }
  override val jsonImportWarningsTitle: (Int) -> String = { count -> "هشدارهای غیرمسدودکننده ($count)" }
  override val jsonImportConfirmAction = "تایید و نصب بسته"
  override val jsonImportUpdateConfirmAction = "تایید و به‌روزرسانی بسته"
  override val jsonImportConfirmDisabledHint = "برای فعال شدن عملیات، خطاهای اعتبارسنجی، تعارض نسخه یا تداخل شناسه را برطرف کنید."
  override val jsonImportConfirmDialogTitle = "تایید نهایی ورود بسته آموزشی"
  override val jsonImportConfirmUpdateDialogTitle = "تایید نهایی به‌روزرسانی اتمی بسته"
  override val jsonImportConfirmDialogBody: (String, String, Int) -> String = { title, versionName, totalRecords ->
    "آیا از نصب بسته «$title» ($versionName) شامل $totalRecords رکورد آموزشی مطمئن هستید؟ پیشرفت‌های قبلی، آزمون‌ها، یادداشت‌ها و یادآورهای شما بدون هیچ تغییری حفظ خواهند شد."
  }
  override val jsonImportConfirmUpdateDialogBody: (String, String, String, Int, Int, Int, Int) -> String = { title, oldVersion, newVersion, newCount, modifiedCount, deprecatedCount, unchangedCount ->
    "آیا بسته «$title» از نسخه $oldVersion به $newVersion به‌روزرسانی شود؟\n\nخلاصه تغییرات: $newCount جدید، $modifiedCount ویرایش‌شده، $deprecatedCount منقضی‌شده/حذف‌شده، $unchangedCount بدون تغییر.\n\nتمام پیشرفت‌های یادگیری، نشانک‌ها، یادداشت‌ها، یادآورها و سوابق/نمرات آزمون‌های قبلی کاملاً حفظ می‌شوند."
  }
  override val jsonImportConfirmProceedAction = "نصب بسته"
  override val jsonImportConfirmUpdateProceedAction = "اعمال به‌روزرسانی"
  override val jsonImportSuccessTitle = "بسته آموزشی با موفقیت وارد شد"
  override val jsonImportUpdateSuccessTitle = "بسته آموزشی با موفقیت به‌روزرسانی شد"
  override val jsonImportSuccessBody: (String, Int) -> String = { title, importedRecords ->
    "بسته «$title» پس از اعتبارسنجی کامل به صورت تراکنشی نصب شد ($importedRecords رکورد آموزشی). سوابق مطالعه محلی شما دست‌نخورده باقی ماندند."
  }
  override val jsonImportUpdateSuccessBody: (String, String, Int, Int, Int, Int) -> String = { title, newVersion, newCount, updatedCount, deprecatedCount, unchangedCount ->
    "بسته «$title» به صورت اتمی به نسخه $newVersion ارتقا یافت ($newCount جدید، $updatedCount ویرایش‌شده، $deprecatedCount منقضی‌شده، $unchangedCount بدون تغییر). پیشرفت یادگیری و سوابق آزمون‌های قبلی شما حفظ شدند."
  }
  override val jsonImportInspectCoursesAction = "مشاهده دوره‌ها"
  override val jsonImportInspectPathAction = "مشاهده مسیر یادگیری"
  override val jsonImportFailureTitle = "عملیات انجام نشد"
  override val archivedLessonBadge = "بایگانی‌شده"
  override val archivedLessonReaderTitle = "درس بایگانی‌شده (فقط خواندنی)"
  override val archivedLessonReaderBody = "این درس در به‌روزرسانی جدیدتر بسته آموزشی بایگانی شده است. پیشرفت ثبت‌شده، نشانک و یادداشت‌های شخصی شما همچنان به صورت ایمن محفوظ هستند."
  override val archivedLessonCompletionNote = "ثبت تکمیل جدید برای درس‌های بایگانی‌شده غیرفعال است."
  override val safReadErrorCodeLabel: (String) -> String = { codeName ->
    when (codeName.uppercase()) {
      "REMOTE_OR_UNSUPPORTED_URI" -> "نشانی نامعتبر یا غیرمحلی"
      "PERMISSION_DENIED" -> "عدم دسترسی به فایل"
      "UNSUPPORTED_FILE_TYPE" -> "فرمت فایل پشتیبانی نمی‌شود"
      "FILE_NOT_FOUND" -> "فایل یافت نشد"
      "EMPTY_FILE" -> "فایل خالی است"
      "FILE_TOO_LARGE" -> "حجم فایل بیش از ۲۰ مگابایت است"
      "INVALID_UTF8" -> "کدگذاری UTF-8 نامعتبر است"
      "IO_ERROR" -> "خطای خواندن فایل محلی"
      "ZIP_INVALID_ARCHIVE" -> "فایل آرشیو ZIP نامعتبر یا خراب است"
      "ZIP_SECURITY_VIOLATION" -> "نقض امنیت آرشیو ZIP شناسایی و مسدود شد"
      "ZIP_MISSING_ENTRY" -> "فایل ضروری در آرشیو ZIP یافت نشد"
      else -> codeName
    }
  }
  override val contentRevisionSummaryLabel: (String, String, String, Int?, Int, String) -> String = { changeKey, entityTypeKey, entityId, prevVersion, nextVersion, _ ->
    val entityLabel = jsonImportDiffEntityLabel(entityTypeKey)
    val changeLabel = jsonImportDiffChangeLabel(changeKey)
    if (prevVersion != null) {
      "$changeLabel $entityLabel «$entityId» (نسخه $prevVersion ← $nextVersion)"
    } else {
      "$changeLabel $entityLabel «$entityId» در نسخه $nextVersion"
    }
  }
  override val contentHistorySummaryLabel: (String, Boolean, Int, Int, Int, Int, Int, String) -> String = { status, isUpdate, importedCount, updatedCount, deprecatedCount, unchangedCount, conflictCount, _ ->
    val statusText = contentImportStatusLabel(status)
    if (isUpdate) {
      "$statusText · $importedCount جدید، $updatedCount ویرایش، $deprecatedCount منقضی، $unchangedCount بدون تغییر" +
        if (conflictCount > 0) "، $conflictCount تداخل" else ""
    } else {
      "$statusText · $importedCount رکورد"
    }
  }
  override val aboutTitle = "درباره F ADMIN"
  override val aboutSubtitle = "آکادمی آفلاین مدیریت حرفه‌ای اینستاگرام"
  override val aboutMissionTitle = "آموزش جامع برای همه اکانت‌ها"
  override val aboutMissionBody = "F ADMIN فراگیران را از سطح مبتدی تا مدیریت حرفه‌ای اکانت‌های شخصی، تجاری، فروشگاهی، شرکتی، آموزشی، خدماتی، کریتور و برند آماده می‌کند."
  override val aboutNativeInstagramTitle = "تمرکز بر ابزارهای بومی اینستاگرام"
  override val aboutNativeInstagramBody = "معماری آموزشی بر قابلیت‌های اصلی اینستاگرام، تحلیل آمار، مدیریت تعامل و اصول اداره پیج متمرکز است و وابسته به نرم‌افزارهای جانبی ویرایش نیست."
  override val aboutArchitectureTitle = "معماری بومی آفلاین"
  override val aboutArchitectureBody = "توسعه‌یافته با کاتلین، Jetpack Compose، متریال ۳، پایگاه‌داده Room، DataStore و پشتیبانی کامل دو‌زبانه راست‌به‌چپ و چپ‌به‌راست."
  override val aboutVersionLabel = "آکادمی F ADMIN · معماری آفلاین (نسخه ۱.۰)"
}
