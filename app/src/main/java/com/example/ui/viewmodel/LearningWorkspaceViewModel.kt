package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.curriculum.ChapterDetailData
import com.example.data.curriculum.CourseDetailData
import com.example.data.curriculum.CourseNode
import com.example.data.curriculum.CurriculumResourceState
import com.example.data.curriculum.LessonOverviewData
import com.example.data.curriculum.LessonReaderData
import com.example.data.curriculum.LevelDetailData
import com.example.data.curriculum.ModuleDetailData
import com.example.data.local.db.entity.AssessmentAttemptEntity
import com.example.data.local.db.entity.AssessmentEntity
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import com.example.data.local.db.entity.CourseEntity
import com.example.data.local.db.entity.CourseLevelEntity
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LessonBookmarkEntity
import com.example.data.local.db.entity.LevelProgressEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.data.repository.AssessmentAttemptDetailState
import com.example.data.repository.AssessmentCatalogItem
import com.example.data.repository.AssessmentDetailState
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.AssessmentStartOutcome
import com.example.data.repository.AssessmentSubmitOutcome
import com.example.data.repository.BookmarkedLessonItem
import com.example.data.repository.ContentArchitectureReadiness
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.CurriculumRepository
import com.example.data.repository.LearnerDashboardMetrics
import com.example.data.repository.LearningHistoryItem
import com.example.data.repository.LearningRepository
import com.example.data.repository.LessonCompletionOutcome
import com.example.data.repository.PackageImportExecutionResult
import com.example.data.repository.SafPackageValidationOutcome
import com.example.domain.contentimport.AndroidSafJsonFileReader
import com.example.domain.contentimport.PackageValidationReport
import com.example.domain.contentimport.SafReadResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssessmentActionUiState(
  val isStarting: Boolean = false,
  val isSubmitting: Boolean = false,
  val lastStartOutcome: AssessmentStartOutcome? = null,
  val lastSubmitOutcome: AssessmentSubmitOutcome? = null,
)

sealed interface JsonImportStage {
  data object Idle : JsonImportStage
  data object Validating : JsonImportStage
  data class FileReadError(val failure: SafReadResult.Failure) : JsonImportStage
  data class PreviewReady(val report: PackageValidationReport) : JsonImportStage
  data class Importing(val report: PackageValidationReport) : JsonImportStage
  data class ImportSucceeded(
    val report: PackageValidationReport,
    val result: PackageImportExecutionResult.Succeeded,
  ) : JsonImportStage
  data class ImportRejectedOrFailed(
    val report: PackageValidationReport?,
    val messageEn: String,
    val messageFa: String,
  ) : JsonImportStage
}

data class JsonImportUiState(
  val stage: JsonImportStage = JsonImportStage.Idle,
  val showConfirmDialog: Boolean = false,
)

data class WorkspaceUiState(
  val dashboardMetrics: LearnerDashboardMetrics = LearnerDashboardMetrics(),
  val defaultDailyTargetMinutes: Int = LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES,
  val courses: List<CourseEntity> = emptyList(),
  val curriculumCourses: List<CourseNode> = emptyList(),
  val isCurriculumLoading: Boolean = true,
  val selectedPathCourseId: String? = null,
  val expandedPathNodeIds: Set<String> = emptySet(),
  val allLevels: List<CourseLevelEntity> = emptyList(),
  val levelProgress: List<LevelProgressEntity> = emptyList(),
  val bookmarks: List<LessonBookmarkEntity> = emptyList(),
  val bookmarkedLessons: List<BookmarkedLessonItem> = emptyList(),
  val assessments: List<AssessmentEntity> = emptyList(),
  val assessmentCatalog: List<AssessmentCatalogItem> = emptyList(),
  val attempts: List<AssessmentAttemptEntity> = emptyList(),
  val dailyPlans: List<DailyLearningPlanEntity> = emptyList(),
  val todayPlan: DailyLearningPlanEntity? = null,
  val reminders: List<ReminderEntity> = emptyList(),
  val history: List<LearningHistoryItem> = emptyList(),
  val packages: List<ContentPackageEntity> = emptyList(),
  val versions: List<ContentVersionEntity> = emptyList(),
  val revisions: List<ContentRevisionEntity> = emptyList(),
  val importHistory: List<ContentImportHistoryEntity> = emptyList(),
  val contentReadiness: ContentArchitectureReadiness = ContentArchitectureReadiness(),
  val dailyPlanSavedFlag: Boolean = false,
  val lastCompletionOutcome: LessonCompletionOutcome? = null,
)

class LearningWorkspaceViewModel(
  private val learningRepository: LearningRepository,
  private val contentPackageRepository: ContentPackageRepository,
  private val curriculumRepository: CurriculumRepository,
  private val assessmentRepository: AssessmentRepository = learningRepository.createDefaultAssessmentRepository(),
) : ViewModel() {

  private val dailyPlanSavedFlag = MutableStateFlow(false)
  private val selectedPathCourseIdState = MutableStateFlow<String?>(null)
  private val expandedPathNodeIdsState = MutableStateFlow<Set<String>>(emptySet())
  private val lastCompletionOutcomeState = MutableStateFlow<LessonCompletionOutcome?>(null)
  private val _assessmentActionState = MutableStateFlow(AssessmentActionUiState())
  val assessmentActionState: StateFlow<AssessmentActionUiState> = _assessmentActionState.asStateFlow()
  private val _jsonImportState = MutableStateFlow(JsonImportUiState())
  val jsonImportState: StateFlow<JsonImportUiState> = _jsonImportState.asStateFlow()
  private var jsonValidationJob: Job? = null

  private val activeCurriculumHierarchyFlow: Flow<Pair<Boolean, List<CourseNode>>> =
    curriculumRepository.observeCurriculumHierarchy()
      .map { courses -> false to courses }
      .onStart { emit(true to emptyList()) }

  private val localRecordsFlow: Flow<LocalLearnerRecords> = combine(
    learningRepository.observeLevelProgress(),
    learningRepository.observeAssessmentAttempts(),
    learningRepository.observeDailyPlans(),
    learningRepository.observeTodayPlan(),
    learningRepository.observeReminders(),
  ) { levelProg, attempts, plans, todayPlan, reminders ->
    LocalLearnerRecords(
      levelProgress = levelProg,
      attempts = attempts,
      dailyPlans = plans,
      todayPlan = todayPlan,
      reminders = reminders,
    )
  }.combine(learningRepository.observeLearningHistory()) { base, history ->
    base.copy(history = history)
  }.combine(learningRepository.observeLocalLearnerConfig()) { base, config ->
    base.copy(
      defaultDailyTargetMinutes = config?.dailyTargetMinutes
        ?: LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES,
    )
  }.combine(learningRepository.observeAllBookmarks()) { base, bookmarks ->
    base.copy(bookmarks = bookmarks)
  }.combine(learningRepository.observeBookmarkedLessons()) { base, bookmarkedLessons ->
    base.copy(bookmarkedLessons = bookmarkedLessons)
  }

  private val sharedCurriculumFlow = combine(
    learningRepository.observePublishedCourses(),
    learningRepository.observeAllLevels(),
    learningRepository.observeAssessments(),
    contentPackageRepository.observePackages(),
    contentPackageRepository.observeVersions(),
  ) { courses, levels, assessments, packages, versions ->
    SharedCurriculumSnapshot(
      courses = courses,
      levels = levels,
      assessments = assessments,
      packages = packages,
      versions = versions,
    )
  }.combine(contentPackageRepository.observeRevisions()) { base, revisions ->
    base.copy(revisions = revisions)
  }.combine(contentPackageRepository.observeImportHistory()) { base, importHistory ->
    base.copy(importHistory = importHistory)
  }.combine(assessmentRepository.observeAssessmentCatalog()) { base, catalog ->
    base.copy(assessmentCatalog = catalog)
  }

  private val pathNavigationStateFlow = combine(
    selectedPathCourseIdState,
    expandedPathNodeIdsState,
    lastCompletionOutcomeState,
  ) { selectedId, expandedIds, completionOutcome ->
    Triple(selectedId, expandedIds, completionOutcome)
  }

  val uiState: StateFlow<WorkspaceUiState> = combine(
    learningRepository.observeDashboardMetrics(),
    localRecordsFlow,
    sharedCurriculumFlow,
    activeCurriculumHierarchyFlow,
  ) { metrics, localRecords, shared, (curriculumLoading, curriculumCourses) ->
    WorkspaceUiState(
      dashboardMetrics = metrics,
      defaultDailyTargetMinutes = localRecords.defaultDailyTargetMinutes,
      courses = shared.courses,
      curriculumCourses = curriculumCourses,
      isCurriculumLoading = curriculumLoading,
      allLevels = shared.levels,
      levelProgress = localRecords.levelProgress,
      bookmarks = localRecords.bookmarks,
      bookmarkedLessons = localRecords.bookmarkedLessons,
      assessments = shared.assessments,
      assessmentCatalog = shared.assessmentCatalog,
      attempts = localRecords.attempts,
      dailyPlans = localRecords.dailyPlans,
      todayPlan = localRecords.todayPlan,
      reminders = localRecords.reminders,
      history = localRecords.history,
      packages = shared.packages,
      versions = shared.versions,
      revisions = shared.revisions,
      importHistory = shared.importHistory,
      contentReadiness = contentPackageRepository.readiness,
    )
  }.combine(dailyPlanSavedFlag) { state, savedFlag ->
    state.copy(dailyPlanSavedFlag = savedFlag)
  }.combine(pathNavigationStateFlow) { state, (selectedCourseId, expandedIds, completionOutcome) ->
    val effectiveSelectedCourseId = when {
      state.curriculumCourses.isEmpty() -> null
      selectedCourseId != null && state.curriculumCourses.any { it.course.courseId == selectedCourseId } -> selectedCourseId
      else -> state.curriculumCourses.first().course.courseId
    }
    state.copy(
      selectedPathCourseId = effectiveSelectedCourseId,
      expandedPathNodeIds = expandedIds,
      lastCompletionOutcome = completionOutcome,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = WorkspaceUiState(),
  )

  fun selectLearningPathCourse(courseId: String) {
    selectedPathCourseIdState.value = courseId
  }

  fun toggleLearningPathNodeExpanded(nodeKey: String) {
    expandedPathNodeIdsState.update { current ->
      if (nodeKey in current) current - nodeKey else current + nodeKey
    }
  }

  fun observeCourseDetail(courseId: String): Flow<CurriculumResourceState<CourseDetailData>> =
    curriculumRepository.observeCourseDetail(courseId = courseId)

  fun observeLevelDetail(levelId: String): Flow<CurriculumResourceState<LevelDetailData>> =
    curriculumRepository.observeLevelDetail(levelId = levelId)

  fun observeModuleDetail(moduleId: String): Flow<CurriculumResourceState<ModuleDetailData>> =
    curriculumRepository.observeModuleDetail(moduleId = moduleId)

  fun observeChapterDetail(chapterId: String): Flow<CurriculumResourceState<ChapterDetailData>> =
    curriculumRepository.observeChapterDetail(chapterId = chapterId)

  fun observeLessonOverview(lessonId: String): Flow<CurriculumResourceState<LessonOverviewData>> =
    curriculumRepository.observeLessonOverview(lessonId = lessonId)

  fun observeLessonReader(lessonId: String): Flow<CurriculumResourceState<LessonReaderData>> =
    curriculumRepository.observeLessonReader(lessonId = lessonId)

  fun observeAssessmentDetail(assessmentId: String): Flow<AssessmentDetailState> =
    assessmentRepository.observeAssessmentDetail(assessmentId = assessmentId)

  fun observeAttemptResult(attemptId: Long): Flow<AssessmentAttemptDetailState> =
    assessmentRepository.observeAttemptResult(attemptId = attemptId)

  fun startOrResumeAssessment(assessmentId: String) {
    if (_assessmentActionState.value.isStarting) return
    _assessmentActionState.update { it.copy(isStarting = true, lastStartOutcome = null) }
    viewModelScope.launch {
      val outcome = assessmentRepository.startOrResumeAssessment(assessmentId)
      _assessmentActionState.update { it.copy(isStarting = false, lastStartOutcome = outcome) }
    }
  }

  fun selectAssessmentAnswer(assessmentId: String, questionId: String, optionId: String) {
    viewModelScope.launch {
      assessmentRepository.selectAnswer(
        assessmentId = assessmentId,
        questionId = questionId,
        optionId = optionId,
      )
    }
  }

  fun navigateAssessmentQuestion(assessmentId: String, index: Int) {
    viewModelScope.launch {
      assessmentRepository.setCurrentQuestionIndex(
        assessmentId = assessmentId,
        index = index,
      )
    }
  }

  fun revealPracticeFeedback(assessmentId: String, questionId: String) {
    viewModelScope.launch {
      assessmentRepository.revealPracticeFeedback(
        assessmentId = assessmentId,
        questionId = questionId,
      )
    }
  }

  fun submitAssessment(assessmentId: String) {
    if (_assessmentActionState.value.isSubmitting) return
    _assessmentActionState.update { it.copy(isSubmitting = true, lastSubmitOutcome = null) }
    viewModelScope.launch {
      val outcome = assessmentRepository.submitAssessment(assessmentId)
      _assessmentActionState.update { it.copy(isSubmitting = false, lastSubmitOutcome = outcome) }
    }
  }

  fun discardActiveAssessmentSession(assessmentId: String) {
    viewModelScope.launch {
      assessmentRepository.discardActiveSession(assessmentId)
    }
  }

  fun clearAssessmentStartOutcome() {
    _assessmentActionState.update { it.copy(lastStartOutcome = null) }
  }

  fun clearAssessmentSubmitOutcome() {
    _assessmentActionState.update { it.copy(lastSubmitOutcome = null) }
  }

  fun recordReadingProgress(
    lessonId: String,
    lastReadBlockIndex: Int,
    lastReadContentId: String?,
    lastScrollOffset: Int,
    totalBlocks: Int,
    reachedEnd: Boolean,
    additionalTimeSpentSeconds: Long = 0L,
  ) {
    viewModelScope.launch {
      learningRepository.recordReadingProgress(
        lessonId = lessonId,
        lastReadBlockIndex = lastReadBlockIndex,
        lastReadContentId = lastReadContentId,
        lastScrollOffset = lastScrollOffset,
        totalBlocks = totalBlocks,
        reachedEnd = reachedEnd,
        additionalTimeSpentSeconds = additionalTimeSpentSeconds,
      )
    }
  }

  fun setPracticalExerciseCompleted(
    lessonId: String,
    exerciseId: String,
    completed: Boolean,
  ) {
    viewModelScope.launch {
      learningRepository.setPracticalExerciseCompleted(
        lessonId = lessonId,
        exerciseId = exerciseId,
        completed = completed,
      )
    }
  }

  fun completeLesson(
    lessonId: String,
    confirmed: Boolean,
    additionalTimeSpentSeconds: Long = 0L,
  ) {
    viewModelScope.launch {
      val outcome = learningRepository.completeLesson(
        lessonId = lessonId,
        confirmed = confirmed,
        additionalTimeSpentSeconds = additionalTimeSpentSeconds,
      )
      lastCompletionOutcomeState.value = outcome
    }
  }

  fun clearCompletionOutcome() {
    lastCompletionOutcomeState.value = null
  }

  fun setLessonBookmarked(lessonId: String, bookmarked: Boolean) {
    viewModelScope.launch {
      learningRepository.setBookmarked(lessonId = lessonId, bookmarked = bookmarked)
    }
  }

  fun addLessonNote(lessonId: String, noteText: String) {
    viewModelScope.launch {
      learningRepository.addLessonNote(lessonId = lessonId, noteText = noteText)
    }
  }

  fun updateLessonNote(noteId: Long, noteText: String) {
    viewModelScope.launch {
      learningRepository.updateLessonNote(noteId = noteId, noteText = noteText)
    }
  }

  fun deleteLessonNote(noteId: Long) {
    viewModelScope.launch {
      learningRepository.deleteLessonNote(noteId = noteId)
    }
  }

  fun saveTodayTarget(targetMinutes: Int, targetLessons: Int) {
    viewModelScope.launch {
      learningRepository.saveTodayTarget(
        targetMinutes = targetMinutes,
        targetLessons = targetLessons,
      )
      dailyPlanSavedFlag.value = true
    }
  }

  fun acknowledgeDailyPlanSaved() {
    dailyPlanSavedFlag.value = false
  }

  fun prepareTodayCheckIn() {
    viewModelScope.launch {
      learningRepository.ensureTodayPlanPrepared()
    }
  }

  fun addReminder(title: String, hourOfDay: Int, minuteOfHour: Int) {
    if (title.isBlank()) return
    viewModelScope.launch {
      learningRepository.addReminder(
        title = title,
        hourOfDay = hourOfDay,
        minuteOfHour = minuteOfHour,
      )
    }
  }

  fun updateReminder(reminderId: Long, title: String, hourOfDay: Int, minuteOfHour: Int) {
    if (title.isBlank()) return
    viewModelScope.launch {
      learningRepository.updateReminder(
        reminderId = reminderId,
        title = title,
        hourOfDay = hourOfDay,
        minuteOfHour = minuteOfHour,
      )
    }
  }

  fun toggleReminder(reminderId: Long, enabled: Boolean) {
    viewModelScope.launch {
      learningRepository.setReminderEnabled(
        reminderId = reminderId,
        enabled = enabled,
      )
    }
  }

  fun deleteReminder(reminderId: Long) {
    viewModelScope.launch {
      learningRepository.deleteReminder(reminderId = reminderId)
    }
  }

  fun onJsonFileSelected(uri: Uri) {
    if (_jsonImportState.value.stage is JsonImportStage.Importing) return
    jsonValidationJob?.cancel()
    _jsonImportState.value = JsonImportUiState(stage = JsonImportStage.Validating)
    jsonValidationJob = viewModelScope.launch {
      when (val outcome = contentPackageRepository.readAndValidateSafUri(uri)) {
        is SafPackageValidationOutcome.ReadFailure -> {
          _jsonImportState.value = JsonImportUiState(
            stage = JsonImportStage.FileReadError(outcome.failure),
          )
        }
        is SafPackageValidationOutcome.Validated -> {
          _jsonImportState.value = JsonImportUiState(
            stage = JsonImportStage.PreviewReady(outcome.report),
          )
        }
      }
    }
  }

  fun onRawJsonPreviewForTest(rawJson: String, fileName: String = "package.json") {
    if (_jsonImportState.value.stage is JsonImportStage.Importing) return
    jsonValidationJob?.cancel()
    _jsonImportState.value = JsonImportUiState(stage = JsonImportStage.Validating)
    jsonValidationJob = viewModelScope.launch {
      val rawBytes = rawJson.toByteArray(Charsets.UTF_8)
      val report = contentPackageRepository.validateJsonContent(
        rawJson = rawJson,
        fileMetadata = com.example.domain.contentimport.SafSelectedFileMetadata(
          uriString = "content://test/$fileName",
          displayName = fileName,
          mimeType = "application/json",
          sizeBytes = rawBytes.size.toLong(),
          sha256Checksum = AndroidSafJsonFileReader.sha256Hex(rawBytes),
          rawJson = rawJson,
        ),
      )
      _jsonImportState.value = JsonImportUiState(
        stage = JsonImportStage.PreviewReady(report),
      )
    }
  }

  fun requestConfirmJsonImport() {
    val current = _jsonImportState.value.stage
    if (current is JsonImportStage.PreviewReady && current.report.isImportAllowed) {
      _jsonImportState.update { it.copy(showConfirmDialog = true) }
    }
  }

  fun dismissConfirmJsonImport() {
    _jsonImportState.update { it.copy(showConfirmDialog = false) }
  }

  fun confirmAndImportSelectedPackage() {
    val current = _jsonImportState.value.stage
    if (current is JsonImportStage.Importing) return
    val report = (current as? JsonImportStage.PreviewReady)?.report ?: return
    jsonValidationJob?.cancel()
    _jsonImportState.value = JsonImportUiState(
      stage = JsonImportStage.Importing(report),
      showConfirmDialog = false,
    )
    viewModelScope.launch {
      when (val result = contentPackageRepository.importValidatedPackage(report)) {
        is PackageImportExecutionResult.Succeeded -> {
          _jsonImportState.value = JsonImportUiState(
            stage = JsonImportStage.ImportSucceeded(report = report, result = result),
          )
        }
        is PackageImportExecutionResult.Rejected -> {
          _jsonImportState.value = JsonImportUiState(
            stage = JsonImportStage.ImportRejectedOrFailed(
              report = result.report,
              messageEn = result.messageEn,
              messageFa = result.messageFa,
            ),
          )
        }
        is PackageImportExecutionResult.Failed -> {
          _jsonImportState.value = JsonImportUiState(
            stage = JsonImportStage.ImportRejectedOrFailed(
              report = report,
              messageEn = result.messageEn,
              messageFa = result.messageFa,
            ),
          )
        }
      }
    }
  }

  fun resetJsonImportFlow() {
    if (_jsonImportState.value.stage is JsonImportStage.Importing) return
    jsonValidationJob?.cancel()
    _jsonImportState.value = JsonImportUiState()
  }

  private data class LocalLearnerRecords(
    val levelProgress: List<LevelProgressEntity> = emptyList(),
    val bookmarks: List<LessonBookmarkEntity> = emptyList(),
    val bookmarkedLessons: List<BookmarkedLessonItem> = emptyList(),
    val attempts: List<AssessmentAttemptEntity> = emptyList(),
    val dailyPlans: List<DailyLearningPlanEntity> = emptyList(),
    val todayPlan: DailyLearningPlanEntity? = null,
    val reminders: List<ReminderEntity> = emptyList(),
    val history: List<LearningHistoryItem> = emptyList(),
    val defaultDailyTargetMinutes: Int = LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES,
  )

  private data class SharedCurriculumSnapshot(
    val courses: List<CourseEntity> = emptyList(),
    val levels: List<CourseLevelEntity> = emptyList(),
    val assessments: List<AssessmentEntity> = emptyList(),
    val assessmentCatalog: List<AssessmentCatalogItem> = emptyList(),
    val packages: List<ContentPackageEntity> = emptyList(),
    val versions: List<ContentVersionEntity> = emptyList(),
    val revisions: List<ContentRevisionEntity> = emptyList(),
    val importHistory: List<ContentImportHistoryEntity> = emptyList(),
  )

  class Factory(
    private val learningRepository: LearningRepository,
    private val contentPackageRepository: ContentPackageRepository,
    private val curriculumRepository: CurriculumRepository,
    private val assessmentRepository: AssessmentRepository = learningRepository.createDefaultAssessmentRepository(),
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return LearningWorkspaceViewModel(
        learningRepository = learningRepository,
        contentPackageRepository = contentPackageRepository,
        curriculumRepository = curriculumRepository,
        assessmentRepository = assessmentRepository,
      ) as T
    }
  }
}
