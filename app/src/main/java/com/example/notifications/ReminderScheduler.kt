package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.local.db.entity.ReminderEntity
import java.util.TimeZone

interface ReminderScheduler {
  fun schedule(reminder: ReminderEntity): Long?
  fun cancel(reminderId: Long)
  fun cancelAll(reminders: List<ReminderEntity>)
  fun syncAll(reminders: List<ReminderEntity>)
}

class AlarmManagerReminderScheduler(
  private val context: Context,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
) : ReminderScheduler {

  private val alarmManager: AlarmManager?
    get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

  override fun schedule(reminder: ReminderEntity): Long? {
    if (!reminder.isEnabled || reminder.reminderId <= 0L) {
      cancel(reminderId = reminder.reminderId)
      return null
    }

    val triggerAtMillis = ReminderScheduleCalculator.computeNextTriggerMillis(
      hourOfDay = reminder.hourOfDay,
      minuteOfHour = reminder.minuteOfHour,
      daysMask = reminder.daysMask,
      nowMillis = clockMillis(),
      timeZone = timeZoneProvider(),
    ) ?: run {
      cancel(reminderId = reminder.reminderId)
      return null
    }

    val pendingIntent = buildAlarmPendingIntent(
      reminderId = reminder.reminderId,
      create = true,
    ) ?: return null

    // Use setAndAllowWhileIdle with RTC_WAKEUP: reliable during Doze without requiring
    // restricted SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM Play Store permissions.
    alarmManager?.setAndAllowWhileIdle(
      AlarmManager.RTC_WAKEUP,
      triggerAtMillis,
      pendingIntent,
    )
    return triggerAtMillis
  }

  override fun cancel(reminderId: Long) {
    if (reminderId <= 0L) return
    val pendingIntent = buildAlarmPendingIntent(
      reminderId = reminderId,
      create = false,
    ) ?: return
    alarmManager?.cancel(pendingIntent)
    pendingIntent.cancel()
  }

  fun cancelLegacy(reminderId: Long, legacyUserId: Long) {
    if (reminderId <= 0L || legacyUserId <= 0L) return
    val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
      action = ACTION_TRIGGER_STUDY_REMINDER
      data = ReminderIntents.legacyAlarmUri(legacyUserId = legacyUserId, reminderId = reminderId)
      putExtra(ReminderIntents.EXTRA_LEGACY_REMINDER_USER_ID, legacyUserId)
      putExtra(ReminderIntents.EXTRA_REMINDER_ID, reminderId)
    }
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      ReminderIntents.legacyAlarmRequestCode(legacyUserId = legacyUserId, reminderId = reminderId),
      intent,
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    ) ?: return
    alarmManager?.cancel(pendingIntent)
    pendingIntent.cancel()
  }

  override fun cancelAll(reminders: List<ReminderEntity>) {
    reminders.forEach { reminder ->
      cancel(reminderId = reminder.reminderId)
    }
  }

  override fun syncAll(reminders: List<ReminderEntity>) {
    reminders.forEach { reminder ->
      if (reminder.isEnabled) {
        schedule(reminder)
      } else {
        cancel(reminderId = reminder.reminderId)
      }
    }
  }

  private fun buildAlarmPendingIntent(
    reminderId: Long,
    create: Boolean,
  ): PendingIntent? {
    val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
      action = ACTION_TRIGGER_STUDY_REMINDER
      data = ReminderIntents.reminderAlarmUri(reminderId = reminderId)
      putExtra(ReminderIntents.EXTRA_REMINDER_ID, reminderId)
    }
    val flags = if (create) {
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    } else {
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    }
    return PendingIntent.getBroadcast(
      context,
      ReminderIntents.alarmRequestCode(reminderId = reminderId),
      intent,
      flags,
    )
  }

  companion object {
    const val ACTION_TRIGGER_STUDY_REMINDER = "com.example.fadmin.ACTION_TRIGGER_STUDY_REMINDER"
  }
}
