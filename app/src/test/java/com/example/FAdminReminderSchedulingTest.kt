package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.data.local.db.FAdminDatabase
import com.example.data.repository.LearningRepository
import com.example.notifications.AlarmManagerReminderScheduler
import com.example.notifications.NotificationDispatchResult
import com.example.notifications.ReminderAlarmReceiver
import com.example.notifications.ReminderIntents
import com.example.notifications.ReminderNotificationDispatcher
import com.example.notifications.ReminderScheduleCalculator
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FAdminReminderSchedulingTest {

  private lateinit var context: Application
  private lateinit var database: FAdminDatabase
  private lateinit var scheduler: AlarmManagerReminderScheduler
  private lateinit var learningRepo: LearningRepository

  private var fakeNowMillis: Long = 1_770_000_000_000L // Fixed deterministic timestamp

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, FAdminDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    scheduler = AlarmManagerReminderScheduler(
      context = context,
      clockMillis = { fakeNowMillis },
      timeZoneProvider = { TimeZone.getTimeZone("UTC") },
    )
    learningRepo = LearningRepository(
      curriculumDao = database.curriculumDao(),
      learnerProgressDao = database.learnerProgressDao(),
      reminderScheduler = scheduler,
      clockMillis = { fakeNowMillis },
    )
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun `calculator picks future time today or rolls to tomorrow and respects daysMask`() {
    val utc = TimeZone.getTimeZone("UTC")
    val base = Calendar.getInstance(utc).apply {
      set(2026, Calendar.MARCH, 2, 10, 0, 0) // Monday
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    // Same day future time (14:30)
    val sameDay = ReminderScheduleCalculator.computeNextTriggerMillis(
      hourOfDay = 14,
      minuteOfHour = 30,
      daysMask = ReminderScheduleCalculator.ALL_DAYS_MASK,
      nowMillis = base,
      timeZone = utc,
    )!!
    val calSameDay = Calendar.getInstance(utc).apply { timeInMillis = sameDay }
    assertEquals(Calendar.MONDAY, calSameDay.get(Calendar.DAY_OF_WEEK))
    assertEquals(14, calSameDay.get(Calendar.HOUR_OF_DAY))
    assertEquals(30, calSameDay.get(Calendar.MINUTE))

    // Past time today (08:00) rolls to Tuesday
    val nextDay = ReminderScheduleCalculator.computeNextTriggerMillis(
      hourOfDay = 8,
      minuteOfHour = 0,
      daysMask = ReminderScheduleCalculator.ALL_DAYS_MASK,
      nowMillis = base,
      timeZone = utc,
    )!!
    val calNextDay = Calendar.getInstance(utc).apply { timeInMillis = nextDay }
    assertEquals(Calendar.TUESDAY, calNextDay.get(Calendar.DAY_OF_WEEK))
    assertEquals(8, calNextDay.get(Calendar.HOUR_OF_DAY))

    // Disabled mask returns null
    assertNull(
      ReminderScheduleCalculator.computeNextTriggerMillis(
        hourOfDay = 20,
        minuteOfHour = 0,
        daysMask = 0,
        nowMillis = base,
        timeZone = utc,
      )
    )
  }

  @Test
  fun `calculator preserves wall-clock hour across DST spring-forward and timezone changes`() {
    val ny = TimeZone.getTimeZone("America/New_York")
    // 2026-03-07 21:00 EST -> next day 2026-03-08 is DST spring-forward day
    val beforeDst = Calendar.getInstance(ny).apply {
      set(2026, Calendar.MARCH, 7, 21, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val dstNextTrigger = ReminderScheduleCalculator.computeNextTriggerMillis(
      hourOfDay = 20,
      minuteOfHour = 15,
      nowMillis = beforeDst,
      timeZone = ny,
    )!!
    val calAfterDst = Calendar.getInstance(ny).apply { timeInMillis = dstNextTrigger }
    assertEquals(8, calAfterDst.get(Calendar.DAY_OF_MONTH))
    assertEquals(20, calAfterDst.get(Calendar.HOUR_OF_DAY))
    assertEquals(15, calAfterDst.get(Calendar.MINUTE))
    assertEquals(22L * 3600_000L + 15L * 60_000L, dstNextTrigger - beforeDst)

    val tehran = TimeZone.getTimeZone("Asia/Tehran")
    val tehranTrigger = ReminderScheduleCalculator.computeNextTriggerMillis(
      hourOfDay = 20,
      minuteOfHour = 15,
      nowMillis = beforeDst,
      timeZone = tehran,
    )!!
    assertNotEquals(dstNextTrigger, tehranTrigger)
  }

  @Test
  fun `editing reminder updates existing alarm without duplicates and disabling or deleting cancels it`() =
    runTest {
      val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
      val shadowAlarmManager = shadowOf(alarmManager)

      val reminderId = learningRepo.addReminder("Evening Study", 20, 0)
      assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
      val initialTrigger = shadowAlarmManager.scheduledAlarms.first().triggerAtMs

      // Edit reminder time -> must stay 1 scheduled alarm (no duplicate)
      val updated = learningRepo.updateReminder(reminderId, "Night Review", 21, 30)
      assertTrue(updated)
      assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
      assertNotEquals(initialTrigger, shadowAlarmManager.scheduledAlarms.first().triggerAtMs)

      // Disable reminder -> cancels alarm
      learningRepo.setReminderEnabled(reminderId, false)
      assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

      // Re-enable -> reschedules alarm
      learningRepo.setReminderEnabled(reminderId, true)
      assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

      // Delete -> cancels alarm
      learningRepo.deleteReminder(reminderId)
      assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }

  @Test
  fun `syncAllScheduledReminders reschedules only enabled reminders after reboot`() = runTest {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val shadowAlarmManager = shadowOf(alarmManager)

    val enabledId = learningRepo.addReminder("Morning", 9, 0)
    val disabledId = learningRepo.addReminder("Evening", 21, 0)
    learningRepo.setReminderEnabled(disabledId, false)

    // Simulate reboot clearing AlarmManager queue without modifying Room records
    learningRepo.cancelAllScheduledReminders()
    assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

    learningRepo.syncAllScheduledReminders()
    assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
    val scheduledIntent = shadowOf(shadowAlarmManager.scheduledAlarms.first().operation).savedIntent
    assertEquals(enabledId, scheduledIntent.getLongExtra(ReminderIntents.EXTRA_REMINDER_ID, -1L))
  }

  @Test
  fun `legacy v2 alarm intent parses reminderId and cancelLegacy removes old PendingIntent`() {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val shadowAlarmManager = shadowOf(alarmManager)

    val legacyIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
      action = AlarmManagerReminderScheduler.ACTION_TRIGGER_STUDY_REMINDER
      data = ReminderIntents.legacyAlarmUri(legacyUserId = 4L, reminderId = 9L)
      putExtra(ReminderIntents.EXTRA_LEGACY_REMINDER_USER_ID, 4L)
      putExtra(ReminderIntents.EXTRA_REMINDER_ID, 9L)
    }
    val legacyPending = android.app.PendingIntent.getBroadcast(
      context,
      ReminderIntents.legacyAlarmRequestCode(legacyUserId = 4L, reminderId = 9L),
      legacyIntent,
      android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
    )
    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fakeNowMillis + 60_000L, legacyPending)
    assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

    val parsed = ReminderIntents.parseLaunchRequest(legacyIntent)
    assertNotNull(parsed)
    assertEquals(9L, parsed?.reminderId)
    assertEquals(4L, parsed?.legacyUserId)

    scheduler.cancelLegacy(reminderId = 9L, legacyUserId = 4L)
    assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
  }

  @Test
  fun `notification dispatcher handles denied permission gracefully and targets daily learning on grant`() =
    runTest {
      learningRepo.saveTodayTarget(targetMinutes = 35, targetLessons = 2)
      val reminderId = learningRepo.addReminder("Brand Insights", 19, 45)
      val reminder = database.learnerProgressDao().getReminderById(reminderId)!!
      val todayPlan = database.learnerProgressDao().getDailyPlanForDayOnce(learningRepo.currentEpochDay())
      val dispatcher = ReminderNotificationDispatcher(context)

      // Denied on SDK 36 -> graceful PermissionDenied without crash
      shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
      val deniedResult = dispatcher.dispatchReminderNotification(
        reminder = reminder,
        language = AppLanguage.ENGLISH,
        defaultDailyTargetMinutes = 35,
        todayPlan = todayPlan,
        inProgressLesson = null,
      )
      assertEquals(NotificationDispatchResult.PermissionDenied, deniedResult)

      // Granted -> dispatches notification with title, target minutes, and deep link
      shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
      val grantedResult = dispatcher.dispatchReminderNotification(
        reminder = reminder,
        language = AppLanguage.ENGLISH,
        defaultDailyTargetMinutes = 35,
        todayPlan = todayPlan,
        inProgressLesson = null,
      )
      assertTrue(grantedResult is NotificationDispatchResult.Dispatched)

      val notifManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val posted = shadowOf(notifManager).allNotifications
      assertEquals(1, posted.size)
      val extras = posted.first().extras
      assertTrue(extras.getString("android.title").orEmpty().contains("Brand Insights"))
      assertTrue(extras.getString("android.text").orEmpty().contains("35 min"))
      assertNotNull(posted.first().contentIntent)
      val launchRequest = ReminderIntents.parseLaunchRequest(
        shadowOf(posted.first().contentIntent).savedIntent
      )
      assertNotNull(launchRequest)
      assertEquals(reminderId, launchRequest?.reminderId)
      assertEquals(ReminderIntents.DEST_DAILY_LEARNING, launchRequest?.destination)
    }
}
