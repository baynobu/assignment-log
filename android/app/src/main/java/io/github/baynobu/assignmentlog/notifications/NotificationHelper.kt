package io.github.baynobu.assignmentlog.notifications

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
import io.github.baynobu.assignmentlog.MainActivity
import io.github.baynobu.assignmentlog.R
import io.github.baynobu.assignmentlog.core.ReminderKind

object NotificationHelper {
    const val CHANNEL_DEADLINES = "assignment_deadlines"
    const val CHANNEL_DIGEST = "assignment_digest"
    const val EXTRA_OPEN_TASK_ID = "io.github.baynobu.assignmentlog.EXTRA_OPEN_TASK_ID"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val deadlineChannel = NotificationChannel(
            CHANNEL_DEADLINES,
            "Pengingat Deadline Tugas",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifikasi bertingkat H-3, H-1, dan H-0 sebelum deadline tugas."
        }

        val digestChannel = NotificationChannel(
            CHANNEL_DIGEST,
            "Ringkasan Harian & Tanpa DL",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Ringkasan tugas pagi dan pengingat mingguan tugas tanpa deadline."
        }

        manager.createNotificationChannel(deadlineChannel)
        manager.createNotificationChannel(digestChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun channelForKind(kind: ReminderKind): String = when (kind) {
        ReminderKind.DEADLINE_H3,
        ReminderKind.DEADLINE_H1,
        ReminderKind.DEADLINE_H0 -> CHANNEL_DEADLINES

        ReminderKind.DAILY_DIGEST,
        ReminderKind.WEEKLY_UNSCHEDULED -> CHANNEL_DIGEST
    }

    fun showReminderNotification(
        context: Context,
        reminderId: String,
        taskId: Long?,
        kind: ReminderKind,
        title: String,
        body: String,
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (taskId != null && taskId > 0L) {
                putExtra(EXTRA_OPEN_TASK_ID, taskId)
            }
        }
        val requestCode = AlarmScheduler.stableRequestCode(reminderId)
        val contentIntent = PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val priority = when (kind) {
            ReminderKind.DEADLINE_H0, ReminderKind.DEADLINE_H1 -> NotificationCompat.PRIORITY_HIGH
            ReminderKind.DEADLINE_H3 -> NotificationCompat.PRIORITY_DEFAULT
            ReminderKind.DAILY_DIGEST, ReminderKind.WEEKLY_UNSCHEDULED -> NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, channelForKind(kind))
            .setSmallIcon(R.drawable.ic_stat_assignment)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Gracefully ignored if POST_NOTIFICATIONS permission was revoked at runtime
        }
    }
}
