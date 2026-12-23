package io.github.baynobu.assignmentlog.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.baynobu.assignmentlog.MainActivity
import io.github.baynobu.assignmentlog.R
import io.github.baynobu.assignmentlog.data.db.AssignmentDatabase
import io.github.baynobu.assignmentlog.notifications.NotificationHelper
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object TodayDeadlineWidgetUpdater {
    private const val REQUEST_CODE_OPEN_APP = 10_000
    private const val REQUEST_CODE_QUICK_ADD = 10_001
    private const val REQUEST_CODE_REFRESH = 10_002
    private const val REQUEST_CODE_OPEN_TASK_BASE = 20_000
    private const val REQUEST_CODE_TOGGLE_TASK_BASE = 30_000

    private data class RowSlotIds(
        val rowId: Int,
        val accentId: Int,
        val checkId: Int,
        val contentId: Int,
        val titleId: Int,
        val metaId: Int,
    )

    private val rowSlots = listOf(
        RowSlotIds(
            rowId = R.id.widget_row_0,
            accentId = R.id.widget_row_accent_0,
            checkId = R.id.widget_row_check_0,
            contentId = R.id.widget_row_content_0,
            titleId = R.id.widget_row_title_0,
            metaId = R.id.widget_row_meta_0,
        ),
        RowSlotIds(
            rowId = R.id.widget_row_1,
            accentId = R.id.widget_row_accent_1,
            checkId = R.id.widget_row_check_1,
            contentId = R.id.widget_row_content_1,
            titleId = R.id.widget_row_title_1,
            metaId = R.id.widget_row_meta_1,
        ),
        RowSlotIds(
            rowId = R.id.widget_row_2,
            accentId = R.id.widget_row_accent_2,
            checkId = R.id.widget_row_check_2,
            contentId = R.id.widget_row_content_2,
            titleId = R.id.widget_row_title_2,
            metaId = R.id.widget_row_meta_2,
        ),
        RowSlotIds(
            rowId = R.id.widget_row_3,
            accentId = R.id.widget_row_accent_3,
            checkId = R.id.widget_row_check_3,
            contentId = R.id.widget_row_content_3,
            titleId = R.id.widget_row_title_3,
            metaId = R.id.widget_row_meta_3,
        ),
        RowSlotIds(
            rowId = R.id.widget_row_4,
            accentId = R.id.widget_row_accent_4,
            checkId = R.id.widget_row_check_4,
            contentId = R.id.widget_row_content_4,
            titleId = R.id.widget_row_title_4,
            metaId = R.id.widget_row_meta_4,
        ),
        RowSlotIds(
            rowId = R.id.widget_row_5,
            accentId = R.id.widget_row_accent_5,
            checkId = R.id.widget_row_check_5,
            contentId = R.id.widget_row_content_5,
            titleId = R.id.widget_row_title_5,
            metaId = R.id.widget_row_meta_5,
        ),
    )

    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(appContext, TodayDeadlineWidgetProvider::class.java)
        )
        if (ids.isEmpty()) return
        updateWidgets(appContext, ids)
    }

    suspend fun updateWidgets(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            val manager = AppWidgetManager.getInstance(appContext)
            val db = AssignmentDatabase.getInstance(appContext)
            val activeSemester = db.semesterDao().getActiveSemesterSnapshot()
            val tasks = if (activeSemester != null) {
                db.taskDao().getTasksSnapshotForSemester(activeSemester.id)
            } else {
                emptyList()
            }
            val courses = if (activeSemester != null) {
                db.courseDao().getAllCoursesSnapshot(activeSemester.id)
            } else {
                emptyList()
            }
            val milestones = if (activeSemester != null) {
                db.milestoneDao().getMilestonesSnapshot(activeSemester.id)
            } else {
                emptyList()
            }

            val nowMs = System.currentTimeMillis()
            val tzOffset = DateFormatters.currentTzOffsetMinutes()
            val todayIso = WidgetSnapshotBuilder.todayIsoInOffset(nowMs, tzOffset)

            appWidgetIds.forEach { widgetId ->
                val options = manager.getAppWidgetOptions(widgetId)
                val minHeightDp = options.getInt(
                    AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                    110,
                )
                val maxVisible = WidgetSnapshotBuilder.resolveMaxVisibleTasks(minHeightDp)
                val snapshot = WidgetSnapshotBuilder.build(
                    semester = activeSemester,
                    tasks = tasks,
                    courses = courses,
                    milestones = milestones,
                    nowEpochMs = nowMs,
                    todayIso = todayIso,
                    timezoneOffsetMinutes = tzOffset,
                    maxVisibleTasks = maxVisible,
                )
                val views = buildRemoteViews(appContext, snapshot)
                manager.updateAppWidget(widgetId, views)
            }
        }
    }

    private fun buildRemoteViews(
        context: Context,
        snapshot: WidgetSnapshot,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today_deadline)

        views.setTextViewText(R.id.widget_header_title, snapshot.headerTitle)
        if (snapshot.milestoneBadge != null) {
            views.setTextViewText(R.id.widget_milestone_badge, snapshot.milestoneBadge)
            views.setViewVisibility(R.id.widget_milestone_badge, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.widget_milestone_badge, View.GONE)
        }

        val openAppIntent = buildOpenAppPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_header_title, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_milestone_badge, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_footer_container, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_btn_quick_add, buildQuickAddPendingIntent(context))
        views.setOnClickPendingIntent(R.id.widget_btn_refresh, buildRefreshPendingIntent(context))

        if (snapshot.visibleTasks.isEmpty()) {
            views.setViewVisibility(R.id.widget_empty_state, View.VISIBLE)
            views.setTextViewText(R.id.widget_empty_title, snapshot.emptyStateTitle)
            views.setTextViewText(R.id.widget_empty_subtitle, snapshot.emptyStateSubtitle)
            views.setOnClickPendingIntent(R.id.widget_empty_state, buildQuickAddPendingIntent(context))
            rowSlots.forEach { slot ->
                views.setViewVisibility(slot.rowId, View.GONE)
            }
            views.setTextViewText(R.id.widget_footer_remaining, "0 tugas aktif")
        } else {
            views.setViewVisibility(R.id.widget_empty_state, View.GONE)
            rowSlots.forEachIndexed { index, slot ->
                val row = snapshot.visibleTasks.getOrNull(index)
                if (row == null) {
                    views.setViewVisibility(slot.rowId, View.GONE)
                } else {
                    views.setViewVisibility(slot.rowId, View.VISIBLE)
                    views.setTextViewText(slot.titleId, row.title)
                    views.setTextViewText(slot.metaId, row.subtitle)
                    views.setTextColor(slot.metaId, resolveMetaColor(context, row.urgencyTone))
                    views.setInt(
                        slot.accentId,
                        "setColorFilter",
                        resolveAccentColor(context, row),
                    )
                    views.setOnClickPendingIntent(
                        slot.contentId,
                        buildOpenTaskPendingIntent(context, row.taskId),
                    )
                    views.setOnClickPendingIntent(
                        slot.checkId,
                        buildToggleTaskDonePendingIntent(context, row.taskId),
                    )
                }
            }

            val footerText = if (snapshot.remainingTaskCount > 0) {
                "+${snapshot.remainingTaskCount} tugas aktif lainnya"
            } else {
                "${snapshot.totalActiveTasks} tugas aktif"
            }
            views.setTextViewText(R.id.widget_footer_remaining, footerText)
        }

        return views
    }

    private fun resolveMetaColor(context: Context, tone: WidgetUrgencyTone): Int {
        val colorRes = when (tone) {
            WidgetUrgencyTone.OVERDUE -> R.color.widget_accent_overdue
            WidgetUrgencyTone.DUE_TODAY -> R.color.widget_accent_today
            WidgetUrgencyTone.DUE_SOON -> R.color.widget_accent_soon
            WidgetUrgencyTone.GROUP_PBL,
            WidgetUrgencyTone.NORMAL -> R.color.widget_text_secondary
        }
        return ContextCompat.getColor(context, colorRes)
    }

    private fun resolveAccentColor(context: Context, row: WidgetTaskRow): Int {
        if (row.urgencyTone == WidgetUrgencyTone.OVERDUE) {
            return ContextCompat.getColor(context, R.color.widget_accent_overdue)
        }
        val parsedCourseColor = WidgetSnapshotBuilder.parseColorIntOrNull(row.accentColorHex)
        if (parsedCourseColor != null) {
            return parsedCourseColor
        }
        val fallbackRes = when (row.urgencyTone) {
            WidgetUrgencyTone.OVERDUE -> R.color.widget_accent_overdue
            WidgetUrgencyTone.DUE_TODAY -> R.color.widget_accent_today
            WidgetUrgencyTone.DUE_SOON -> R.color.widget_accent_soon
            WidgetUrgencyTone.GROUP_PBL -> R.color.widget_accent_pbl
            WidgetUrgencyTone.NORMAL -> R.color.widget_accent_primary
        }
        return ContextCompat.getColor(context, fallbackRes)
    }

    private fun buildOpenAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildQuickAddPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_QUICK_ADD, true)
            data = "assignmentlog://widget/quick-add".toUri()
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_QUICK_ADD,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildRefreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_REFRESH_WIDGET
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildOpenTaskPendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationHelper.EXTRA_OPEN_TASK_ID, taskId)
            data = "assignmentlog://widget/open-task/$taskId".toUri()
        }
        val code = REQUEST_CODE_OPEN_TASK_BASE + ((taskId % 10_000L).toInt().coerceAtLeast(0))
        return PendingIntent.getActivity(
            context,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildToggleTaskDonePendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_TOGGLE_TASK_DONE
            putExtra(WidgetActionReceiver.EXTRA_TASK_ID, taskId)
            data = "assignmentlog://widget/toggle-task/$taskId".toUri()
        }
        val code = REQUEST_CODE_TOGGLE_TASK_BASE + ((taskId % 10_000L).toInt().coerceAtLeast(0))
        return PendingIntent.getBroadcast(
            context,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
