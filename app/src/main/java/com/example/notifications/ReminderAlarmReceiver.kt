package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.core.localization.AppLanguage
import com.example.data.local.datastore.AppPreferencesDataStore
import com.example.data.local.db.FAdminDatabase
import com.example.data.repository.LearnerDashboardMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class ReminderAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val launchRequest = ReminderIntents.parseLaunchRequest(intent) ?: return
    val pendingResult = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val db = FAdminDatabase.getInstance(appContext)
        val progressDao = db.learnerProgressDao()
        val scheduler = AlarmManagerReminderScheduler(appContext)

        launchRequest.legacyUserId?.let { legacyUserId ->
          scheduler.cancelLegacy(
            reminderId = launchRequest.reminderId,
            legacyUserId = legacyUserId,
          )
        }

        val reminder = progressDao.getReminderById(launchRequest.reminderId)
        if (reminder == null || !reminder.isEnabled) {
          scheduler.cancel(launchRequest.reminderId)
          return@launch
        }

        val todayEpochDay = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
        val todayPlan = progressDao.getDailyPlanForDayOnce(todayEpochDay)
        val inProgressLesson = progressDao.getInProgressLessonOnce()
        val localConfig = progressDao.getLocalLearnerConfigOnce()
        val prefsLanguage = runCatching {
          AppPreferencesDataStore(appContext).appPreferences.first().appLanguage
        }.getOrNull()
        val language = prefsLanguage ?: AppLanguage.fromCode(localConfig?.preferredLanguage)
        val inProgressLessonTitle = inProgressLesson?.let { prog ->
          db.curriculumDao().getLessonByIdOnce(prog.lessonId)?.let { lesson ->
            if (language == AppLanguage.PERSIAN && lesson.titleFa.isNotBlank()) {
              lesson.titleFa
            } else {
              lesson.title
            }
          }
        }
        val defaultDailyTargetMinutes =
          localConfig?.dailyTargetMinutes ?: LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES

        val dispatcher = ReminderNotificationDispatcher(appContext)
        dispatcher.dispatchReminderNotification(
          reminder = reminder,
          language = language,
          defaultDailyTargetMinutes = defaultDailyTargetMinutes,
          todayPlan = todayPlan,
          inProgressLesson = inProgressLesson,
          inProgressLessonTitle = inProgressLessonTitle,
        )

        // Schedule the next occurrence respecting daysMask and local timezone/DST.
        scheduler.schedule(reminder)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
