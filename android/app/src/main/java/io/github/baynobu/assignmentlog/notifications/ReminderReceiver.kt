package io.github.baynobu.assignmentlog.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.baynobu.assignmentlog.core.ReminderKind
import io.github.baynobu.assignmentlog.widget.TodayDeadlineWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_ID) ?: return
        val rawTaskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        val taskId = rawTaskId.takeIf { it > 0L }
        val kindName = intent.getStringExtra(AlarmScheduler.EXTRA_KIND)
        val kind = ReminderKind.entries.firstOrNull { it.name == kindName }
            ?: ReminderKind.DEADLINE_H1
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "Pengingat Tugas"
        val body = intent.getStringExtra(AlarmScheduler.EXTRA_BODY) ?: ""

        NotificationHelper.showReminderNotification(
            context = context,
            reminderId = reminderId,
            taskId = taskId,
            kind = kind,
            title = title,
            body = body,
        )

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching {
                    AlarmScheduler.rescheduleAll(appContext)
                    TodayDeadlineWidgetUpdater.updateAll(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
