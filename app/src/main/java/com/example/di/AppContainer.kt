package com.example.di

import android.content.Context
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.db.FAdminDatabase
import com.example.data.repository.AssessmentRepository
import com.example.data.repository.ContentPackageRepository
import com.example.data.repository.CurriculumRepository
import com.example.data.repository.LearningRepository
import com.example.data.repository.OfflineCurriculumRepository
import com.example.notifications.AlarmManagerReminderScheduler
import com.example.notifications.ReminderScheduler

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val database: FAdminDatabase by lazy {
    FAdminDatabase.getInstance(appContext)
  }

  val preferencesDataStore: AppPreferencesDataStore by lazy {
    AppPreferencesDataStore(appContext)
  }

  val reminderScheduler: ReminderScheduler by lazy {
    AlarmManagerReminderScheduler(appContext)
  }

  val curriculumRepository: CurriculumRepository by lazy {
    OfflineCurriculumRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
    )
  }

  val learningRepository: LearningRepository by lazy {
    LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      reminderScheduler = reminderScheduler,
      database = database,
    )
  }

  val assessmentRepository: AssessmentRepository by lazy {
    AssessmentRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      database = database,
    )
  }

  val safJsonFileReader: com.example.domain.contentimport.SafJsonFileReader by lazy {
    com.example.domain.contentimport.AndroidSafJsonFileReader(appContext)
  }

  val contentPackageRepository: ContentPackageRepository by lazy {
    ContentPackageRepository(
      contentManagementDao = database.contentManagementDao(),
      curriculumDao = database.curriculumDao(),
      database = database,
      safJsonFileReader = safJsonFileReader,
      importedAssetsRootDir = java.io.File(appContext.filesDir, "imported_course_assets"),
    )
  }
}
