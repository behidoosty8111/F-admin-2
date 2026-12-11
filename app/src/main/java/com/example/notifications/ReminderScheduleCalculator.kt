package com.example.notifications

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import java.util.Calendar
import java.util.TimeZone

object ReminderScheduleCalculator {

  const val ALL_DAYS_MASK = 0b1111111

  /**
   * Computes the next UTC epoch millisecond trigger time strictly after [nowMillis]
   * for the specified local wall-clock [hourOfDay]:[minuteOfHour] in [timeZone],
   * respecting [daysMask] (bit 0 = Sunday .. bit 6 = Saturday) and DST transitions.
   *
   * Returns null if [daysMask] has no enabled days.
   */
  fun computeNextTriggerMillis(
    hourOfDay: Int,
    minuteOfHour: Int,
    daysMask: Int = ALL_DAYS_MASK,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long? {
    val activeMask = daysMask and ALL_DAYS_MASK
    if (activeMask == 0) return null

    val safeHour = hourOfDay.coerceIn(0, 23)
    val safeMinute = minuteOfHour.coerceIn(0, 59)

    for (dayOffset in 0..7) {
      val candidate = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (dayOffset > 0) {
          add(Calendar.DAY_OF_YEAR, dayOffset)
        }
        set(Calendar.HOUR_OF_DAY, safeHour)
        set(Calendar.MINUTE, safeMinute)
      }

      val dayBit = 1 shl (candidate.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY)
      if ((activeMask and dayBit) != 0 && candidate.timeInMillis > nowMillis) {
        return candidate.timeInMillis
      }
    }
    return null
  }
}

data class ReminderLaunchRequest(
  val reminderId: Long,
  val destination: String,
  val legacyUserId: Long? = null,
)

object ReminderIntents {
  const val EXTRA_REMINDER_ID = "com.example.fadmin.EXTRA_REMINDER_ID"
  const val EXTRA_REMINDER_DESTINATION = "com.example.fadmin.EXTRA_REMINDER_DESTINATION"
  const val EXTRA_LEGACY_REMINDER_USER_ID = "com.example.fadmin.EXTRA_REMINDER_USER_ID"

  const val DEST_DAILY_LEARNING = "daily_learning"
  const val DEST_REMINDERS = "reminders"

  fun reminderAlarmUri(reminderId: Long): Uri =
    "fadmin://reminder/$reminderId".toUri()

  fun reminderOpenUri(reminderId: Long, destination: String): Uri =
    "fadmin://open/$destination?reminderId=$reminderId".toUri()

  fun alarmRequestCode(reminderId: Long): Int =
    ((reminderId * 31L).toInt() and 0x7FFFFFFF).coerceAtLeast(1)

  fun notificationId(reminderId: Long): Int =
    ((reminderId * 31L).toInt() and 0x7FFFFFFF).coerceAtLeast(1)

  fun legacyAlarmUri(legacyUserId: Long, reminderId: Long): Uri =
    "fadmin://reminder/$legacyUserId/$reminderId".toUri()

  fun legacyAlarmRequestCode(legacyUserId: Long, reminderId: Long): Int =
    ((reminderId * 31L + legacyUserId).toInt() and 0x7FFFFFFF)

  fun parseLaunchRequest(intent: Intent?): ReminderLaunchRequest? {
    if (intent == null) return null
    val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
    if (reminderId <= 0L) return null
    val destination = intent.getStringExtra(EXTRA_REMINDER_DESTINATION) ?: DEST_DAILY_LEARNING
    val legacyUserId = intent.getLongExtra(EXTRA_LEGACY_REMINDER_USER_ID, -1L).takeIf { it > 0L }
    return ReminderLaunchRequest(
      reminderId = reminderId,
      destination = destination,
      legacyUserId = legacyUserId,
    )
  }
}
