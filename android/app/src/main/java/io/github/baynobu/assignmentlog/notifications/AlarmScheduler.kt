package io.github.baynobu.assignmentlog.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.baynobu.assignmentlog.core.ReminderRequestDto
import io.github.baynobu.assignmentlog.core.ReminderSettingsDto
import io.github.baynobu.assignmentlog.core.ReminderTaskInputDto
import io.github.baynobu.assignmentlog.core.RustCoreBridge
import io.github.baynobu.assignmentlog.core.ScheduledReminderDto
import io.github.baynobu.assignmentlog.data.db.AssignmentDatabase
import io.github.baynobu.assignmentlog.data.prefs.SemesterPreferencesRepository
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class NotificationStatus(
    val notificationsAllowed: Boolean,
    val exactAlarmsAllowed: Boolean,
    val scheduledCount: Int,
)

object AlarmScheduler {
    private const val PREFS_NAME = "assignment_alarm_registry"
    private const val KEY_ACTIVE_CODES = "active_request_codes"
    private const val KEY_SCHEDULED_COUNT = "scheduled_count"

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_KIND = "extra_kind"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"

    /**
     * Deterministic positive 31-bit FNV-1a request code so PendingIntent cancellations
     * remain stable across process restarts and device reboots.
     */
    fun stableRequestCode(reminderId: String): Int {
        var hash = 0x811c9dc5.toInt()
        for (byte in reminderId.toByteArray(Charsets.UTF_8)) {
            hash = hash xor (byte.toInt() and 0xff)
            hash *= 0x01000193
        }
        val positive = hash and 0x7fffffff
        return if (positive == 0) 1 else positive
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun getNotificationStatus(context: Context): NotificationStatus {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationStatus(
            notificationsAllowed = NotificationHelper.hasNotificationPermission(context),
            exactAlarmsAllowed = canScheduleExactAlarms(context),
            scheduledCount = prefs.getInt(KEY_SCHEDULED_COUNT, 0),
        )
    }

    suspend fun rescheduleAll(context: Context): Int = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        NotificationHelper.ensureChannels(appContext)

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return@withContext 0

        val db = AssignmentDatabase.getInstance(appContext)
        val prefsRepo = SemesterPreferencesRepository(appContext)
        val config = prefsRepo.semesterConfig.first()
        val activeSemester = db.semesterDao().getActiveSemesterSnapshot()
        val tasks = if (activeSemester != null) {
            db.taskDao().getTasksSnapshotForSemester(activeSemester.id)
        } else {
            emptyList()
        }
        val nowMs = System.currentTimeMillis()

        val request = ReminderRequestDto(
            tasks = tasks.map { t ->
                ReminderTaskInputDto(
                    id = t.id,
                    title = t.title,
                    workMode = t.workMode,
                    deadlineEpochMs = t.deadlineEpochMs,
                    isDone = t.isDone,
                    weekNumber = t.weekNumber,
                )
            },
            nowEpochMs = nowMs,
            settings = ReminderSettingsDto(
                digestEnabled = config.digestEnabled,
                digestHour = config.digestHour,
                digestMinute = config.digestMinute,
                unscheduledReminderEnabled = config.unscheduledReminderEnabled,
                weeklyUnscheduledDay = config.weeklyUnscheduledDay,
                timezoneOffsetMinutes = DateFormatters.currentTzOffsetMinutes(),
            ),
        )

        val reminders = RustCoreBridge.computeReminders(request).getOrDefault(emptyList())
        cancelPreviouslyScheduled(appContext, alarmManager)

        val useExact = canScheduleExactAlarms(appContext)
        val scheduledCodes = mutableSetOf<String>()

        reminders
            .filter { it.triggerAtEpochMs > nowMs }
            .forEach { reminder ->
                val code = stableRequestCode(reminder.id)
                val pendingIntent = buildReminderPendingIntent(appContext, code, reminder)
                scheduleSafely(alarmManager, reminder.triggerAtEpochMs, pendingIntent, useExact)
                scheduledCodes.add(code.toString())
            }

        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_ACTIVE_CODES, scheduledCodes)
            .putInt(KEY_SCHEDULED_COUNT, scheduledCodes.size)
            .apply()

        scheduledCodes.size
    }

    private fun cancelPreviouslyScheduled(context: Context, alarmManager: AlarmManager) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previous = prefs.getStringSet(KEY_ACTIVE_CODES, emptySet()).orEmpty()
        previous.forEach { rawCode ->
            val code = rawCode.toIntOrNull() ?: return@forEach
            val intent = Intent(context, ReminderReceiver::class.java)
            val existing = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
        }
    }

    private fun buildReminderPendingIntent(
        context: Context,
        requestCode: Int,
        reminder: ScheduledReminderDto,
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_TASK_ID, reminder.taskId ?: -1L)
            putExtra(EXTRA_KIND, reminder.kind.name)
            putExtra(EXTRA_TITLE, reminder.title)
            putExtra(EXTRA_BODY, reminder.body)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun scheduleSafely(
        alarmManager: AlarmManager,
        triggerAtEpochMs: Long,
        pendingIntent: PendingIntent,
        preferExact: Boolean,
    ) {
        if (preferExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtEpochMs,
                    pendingIntent,
                )
                return
            } catch (_: SecurityException) {
                // Fallback cleanly to inexact alarm if exact alarm permission was revoked at runtime
            }
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtEpochMs,
            pendingIntent,
        )
    }
}
