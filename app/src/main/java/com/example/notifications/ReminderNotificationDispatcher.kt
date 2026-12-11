package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.data.local.db.entity.DailyLearningPlanEntity
import com.example.data.local.db.entity.LessonProgressEntity
import com.example.data.local.db.entity.ReminderEntity
import com.example.data.repository.LearnerDashboardMetrics

sealed interface NotificationDispatchResult {
  data class Dispatched(val notificationId: Int) : NotificationDispatchResult
  data object PermissionDenied : NotificationDispatchResult
  data object NotificationsDisabled : NotificationDispatchResult
}

class ReminderNotificationDispatcher(private val context: Context) {

  fun ensureNotificationChannel(language: AppLanguage = AppLanguage.ENGLISH) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    val existing = manager.getNotificationChannel(CHANNEL_ID)
    if (existing != null) return

    val name = if (language == AppLanguage.PERSIAN) {
      "یادآورهای مطالعه F ADMIN"
    } else {
      "F ADMIN Study Reminders"
    }
    val description = if (language == AppLanguage.PERSIAN) {
      "یادآورهای محلی مطالعه روزانه آکادمی F ADMIN"
    } else {
      "Local daily study reminders for F ADMIN Academy"
    }

    val channel = NotificationChannel(
      CHANNEL_ID,
      name,
      NotificationManager.IMPORTANCE_DEFAULT,
    ).apply {
      this.description = description
    }
    manager.createNotificationChannel(channel)
  }

  fun hasPostNotificationPermission(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return false
    }
    return true
  }

  fun dispatchReminderNotification(
    reminder: ReminderEntity,
    language: AppLanguage = AppLanguage.ENGLISH,
    defaultDailyTargetMinutes: Int = LearnerDashboardMetrics.DEFAULT_DAILY_TARGET_MINUTES,
    todayPlan: DailyLearningPlanEntity?,
    inProgressLesson: LessonProgressEntity?,
    inProgressLessonTitle: String? = null,
  ): NotificationDispatchResult {
    if (!hasPostNotificationPermission()) {
      return NotificationDispatchResult.PermissionDenied
    }
    val managerCompat = NotificationManagerCompat.from(context)
    if (!managerCompat.areNotificationsEnabled()) {
      return NotificationDispatchResult.NotificationsDisabled
    }

    ensureNotificationChannel(language)

    val completedMinutes = todayPlan?.completedMinutes ?: 0
    val targetMinutes = todayPlan?.targetMinutes ?: defaultDailyTargetMinutes
    val targetLessons = todayPlan?.targetLessons ?: 1
    val completedLessons = todayPlan?.completedLessons ?: 0

    val contentTitle = "${reminder.title} · F ADMIN"

    val activityLine = buildLearningActivitySummary(
      language = language,
      completedMinutes = completedMinutes,
      targetMinutes = targetMinutes,
      completedLessons = completedLessons,
      targetLessons = targetLessons,
      inProgressLesson = inProgressLesson,
      inProgressLessonTitle = inProgressLessonTitle,
    )

    val primaryTapIntent = buildMainActivityPendingIntent(
      reminderId = reminder.reminderId,
      destination = ReminderIntents.DEST_DAILY_LEARNING,
      requestCodeOffset = 0,
    )

    val manageRemindersIntent = buildMainActivityPendingIntent(
      reminderId = reminder.reminderId,
      destination = ReminderIntents.DEST_REMINDERS,
      requestCodeOffset = 10_000,
    )

    val openActionLabel = if (language == AppLanguage.PERSIAN) {
      "شروع مطالعه امروز"
    } else {
      "Open Daily Plan"
    }
    val remindersActionLabel = if (language == AppLanguage.PERSIAN) {
      "مدیریت یادآورها"
    } else {
      "Reminders"
    }

    val notificationId = ReminderIntents.notificationId(
      reminderId = reminder.reminderId,
    )

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_reminder_notification)
      .setContentTitle(contentTitle)
      .setContentText(activityLine)
      .setStyle(NotificationCompat.BigTextStyle().bigText(activityLine))
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setAutoCancel(true)
      .setContentIntent(primaryTapIntent)
      .addAction(0, openActionLabel, primaryTapIntent)
      .addAction(0, remindersActionLabel, manageRemindersIntent)
      .build()

    return try {
      managerCompat.notify(notificationId, notification)
      NotificationDispatchResult.Dispatched(notificationId)
    } catch (_: SecurityException) {
      NotificationDispatchResult.PermissionDenied
    }
  }

  private fun buildLearningActivitySummary(
    language: AppLanguage,
    completedMinutes: Int,
    targetMinutes: Int,
    completedLessons: Int,
    targetLessons: Int,
    inProgressLesson: LessonProgressEntity?,
    inProgressLessonTitle: String?,
  ): String {
    val lessonLabel = inProgressLessonTitle?.trim()?.takeIf { it.isNotEmpty() }
      ?: inProgressLesson?.lessonId
    return if (language == AppLanguage.PERSIAN) {
      val progressPart =
        "هدف امروز: $completedMinutes از $targetMinutes دقیقه · $completedLessons از $targetLessons درس."
      if (inProgressLesson != null && lessonLabel != null) {
        "$progressPart ادامه درس: $lessonLabel"
      } else {
        "$progressPart برای جلسه یادگیری مدیریت اینستاگرام آماده‌اید."
      }
    } else {
      val progressPart =
        "Today's goal: $completedMinutes/$targetMinutes min · $completedLessons/$targetLessons lessons."
      if (inProgressLesson != null && lessonLabel != null) {
        "$progressPart Resume lesson: $lessonLabel"
      } else {
        "$progressPart Ready for your Instagram management study session."
      }
    }
  }

  private fun buildMainActivityPendingIntent(
    reminderId: Long,
    destination: String,
    requestCodeOffset: Int,
  ): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      data = ReminderIntents.reminderOpenUri(
        reminderId = reminderId,
        destination = destination,
      )
      putExtra(ReminderIntents.EXTRA_REMINDER_ID, reminderId)
      putExtra(ReminderIntents.EXTRA_REMINDER_DESTINATION, destination)
    }
    val requestCode =
      (ReminderIntents.alarmRequestCode(reminderId) + requestCodeOffset) and 0x7FFFFFFF
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val CHANNEL_ID = "fadmin_study_reminders"
  }
}
