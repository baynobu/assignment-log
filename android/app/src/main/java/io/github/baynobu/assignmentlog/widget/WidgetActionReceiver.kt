package io.github.baynobu.assignmentlog.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.baynobu.assignmentlog.AssignmentLogApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Internal non-exported receiver for Home Screen Widget mutations.
 * Kept android:exported="false" in AndroidManifest.xml so external apps
 * cannot spoof task completion broadcasts.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_TOGGLE_TASK_DONE && action != ACTION_REFRESH_WIDGET) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching {
                    when (action) {
                        ACTION_TOGGLE_TASK_DONE -> {
                            val app = appContext as? AssignmentLogApp
                            if (app != null && taskId > 0L) {
                                val activeSemester = app.repository.getActiveSemesterSnapshot()
                                val taskSemesterId = app.repository.getTaskSemesterId(taskId)
                                if (taskSemesterId == activeSemester.id) {
                                    // toggleTaskDone reschedules alarms and refreshes widgets
                                    app.repository.toggleTaskDone(taskId = taskId, isDone = true)
                                } else {
                                    TodayDeadlineWidgetUpdater.updateAll(appContext)
                                }
                            } else {
                                TodayDeadlineWidgetUpdater.updateAll(appContext)
                            }
                        }

                        ACTION_REFRESH_WIDGET -> {
                            TodayDeadlineWidgetUpdater.updateAll(appContext)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_TASK_DONE =
            "io.github.baynobu.assignmentlog.widget.ACTION_TOGGLE_TASK_DONE"
        const val ACTION_REFRESH_WIDGET =
            "io.github.baynobu.assignmentlog.widget.ACTION_REFRESH_WIDGET"
        const val EXTRA_TASK_ID =
            "io.github.baynobu.assignmentlog.widget.EXTRA_TASK_ID"
    }
}
