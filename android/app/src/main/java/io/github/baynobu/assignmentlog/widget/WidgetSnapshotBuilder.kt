package io.github.baynobu.assignmentlog.widget

import io.github.baynobu.assignmentlog.core.MilestoneInputDto
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.RustCoreBridge
import io.github.baynobu.assignmentlog.core.SemesterStatus
import io.github.baynobu.assignmentlog.core.TaskUrgencyInputDto
import io.github.baynobu.assignmentlog.core.TaskUrgencyScoreDto
import io.github.baynobu.assignmentlog.core.UrgencyLevel
import io.github.baynobu.assignmentlog.core.UrgencyRequestDto
import io.github.baynobu.assignmentlog.core.WeekPlanRequestDto
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.MilestoneEntity
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class WidgetUrgencyTone {
    OVERDUE,
    DUE_TODAY,
    DUE_SOON,
    GROUP_PBL,
    NORMAL,
}

data class WidgetTaskRow(
    val taskId: Long,
    val title: String,
    val subtitle: String,
    val urgencyLevel: UrgencyLevel,
    val urgencyTone: WidgetUrgencyTone,
    val isGroupPbl: Boolean,
    val isAssignedToday: Boolean,
    val accentColorHex: String?,
)

data class WidgetSnapshot(
    val headerTitle: String,
    val milestoneBadge: String?,
    val visibleTasks: List<WidgetTaskRow>,
    val totalActiveTasks: Int,
    val remainingTaskCount: Int,
    val emptyStateTitle: String,
    val emptyStateSubtitle: String,
)

object WidgetSnapshotBuilder {
    const val DEFAULT_MAX_VISIBLE_TASKS = 4
    const val MAX_SUPPORTED_ROWS = 6

    private val shortMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
    )

    fun resolveMaxVisibleTasks(minHeightDp: Int): Int = when {
        minHeightDp >= 220 -> MAX_SUPPORTED_ROWS
        minHeightDp >= 165 -> 5
        else -> DEFAULT_MAX_VISIBLE_TASKS
    }

    fun build(
        semester: SemesterEntity?,
        tasks: List<TaskEntity>,
        courses: List<CourseEntity>,
        milestones: List<MilestoneEntity>,
        nowEpochMs: Long,
        todayIso: String,
        timezoneOffsetMinutes: Int,
        maxVisibleTasks: Int = DEFAULT_MAX_VISIBLE_TASKS,
    ): WidgetSnapshot {
        val clampedMax = maxVisibleTasks.coerceIn(1, MAX_SUPPORTED_ROWS)
        if (semester == null) {
            return WidgetSnapshot(
                headerTitle = "Assignment Log",
                milestoneBadge = null,
                visibleTasks = emptyList(),
                totalActiveTasks = 0,
                remainingTaskCount = 0,
                emptyStateTitle = "Belum ada semester aktif",
                emptyStateSubtitle = "Buka aplikasi untuk mulai mencatat tugas",
            )
        }

        val weekPlan = RustCoreBridge.computeWeekPlan(
            WeekPlanRequestDto(
                semesterStartIso = semester.startDateIso,
                todayIso = todayIso,
                totalWeeks = semester.totalWeeks,
                milestones = milestones
                    .filter { it.semesterId == semester.id && it.weekNumber in 1..semester.totalWeeks }
                    .map { MilestoneInputDto(week = it.weekNumber, label = it.label, kind = it.kind) },
            )
        ).getOrNull()

        val headerTitle = when (weekPlan?.semesterStatus) {
            SemesterStatus.ACTIVE -> "${semester.name} · Minggu ${weekPlan.focusWeek}"
            SemesterStatus.BEFORE_SEMESTER -> "${semester.name} · Pra-kuliah"
            SemesterStatus.AFTER_SEMESTER -> "${semester.name} · Selesai"
            null -> semester.name
        }

        val milestoneBadge = weekPlan?.nextMilestone?.let { next ->
            val days = weekPlan.daysUntilNextMilestone
            val shortLabel = compactMilestoneLabel(next.label, next.kind)
            when {
                days == null -> shortLabel
                days <= 0L -> "$shortLabel · M${next.week}"
                else -> "$shortLabel ${days}h"
            }
        }

        val activeTasks = tasks.filter { it.semesterId == semester.id && !it.isDone }
        if (activeTasks.isEmpty()) {
            return WidgetSnapshot(
                headerTitle = headerTitle,
                milestoneBadge = milestoneBadge,
                visibleTasks = emptyList(),
                totalActiveTasks = 0,
                remainingTaskCount = 0,
                emptyStateTitle = "Semua tugas aktif aman!",
                emptyStateSubtitle = "Ketuk + untuk mencatat tugas baru",
            )
        }

        val urgencyList = RustCoreBridge.computeTasksUrgency(
            UrgencyRequestDto(
                nowEpochMs = nowEpochMs,
                currentWeek = weekPlan?.currentWeek ?: weekPlan?.focusWeek,
                timezoneOffsetMinutes = timezoneOffsetMinutes,
                tasks = activeTasks.map { t ->
                    TaskUrgencyInputDto(
                        id = t.id,
                        workMode = t.workMode,
                        deadlineEpochMs = t.deadlineEpochMs,
                        isDone = false,
                        weekNumber = t.weekNumber,
                    )
                },
            )
        ).getOrDefault(emptyList())

        val urgencyById = urgencyList.associateBy { it.taskId }
        val courseById = courses
            .filter { it.semesterId == semester.id }
            .associateBy { it.id }

        val zoneOffset = ZoneOffset.ofTotalSeconds(timezoneOffsetMinutes * 60)
        val todayDate = runCatching { LocalDate.parse(todayIso.trim()) }
            .getOrElse { Instant.ofEpochMilli(nowEpochMs).atOffset(zoneOffset).toLocalDate() }

        val ranked = activeTasks
            .map { task ->
                val urgency = urgencyById[task.id] ?: TaskUrgencyScoreDto(
                    taskId = task.id,
                    level = if (task.deadlineEpochMs == null) UrgencyLevel.UNSCHEDULED else UrgencyLevel.UPCOMING,
                    score = 0,
                    hoursUntilDeadline = null,
                )
                val isAssignedToday = task.assignedDate.trim() == todayIso.trim()
                val tier = priorityTier(urgency.level, isAssignedToday)
                RankedWidgetTask(
                    task = task,
                    urgency = urgency,
                    isAssignedToday = isAssignedToday,
                    tier = tier,
                )
            }
            .sortedWith(
                compareBy<RankedWidgetTask> { it.tier }
                    .thenByDescending { it.urgency.score }
                    .thenBy { it.task.deadlineEpochMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.task.assignedDate }
                    .thenByDescending { it.task.id }
            )

        val visibleRows = ranked.take(clampedMax).map { entry ->
            val task = entry.task
            val course = task.courseId?.let { courseById[it] }
            val isGroupPbl = task.workMode == WorkMode.GROUP_PBL
            val tone = resolveUrgencyTone(entry.urgency.level, isGroupPbl)
            val subtitle = buildSubtitle(
                courseShortCode = course?.shortCode,
                isGroupPbl = isGroupPbl,
                task = task,
                urgencyLevel = entry.urgency.level,
                isAssignedToday = entry.isAssignedToday,
                todayDate = todayDate,
                zoneOffset = zoneOffset,
            )
            WidgetTaskRow(
                taskId = task.id,
                title = task.title,
                subtitle = subtitle,
                urgencyLevel = entry.urgency.level,
                urgencyTone = tone,
                isGroupPbl = isGroupPbl,
                isAssignedToday = entry.isAssignedToday,
                accentColorHex = course?.colorHex,
            )
        }

        val remaining = (activeTasks.size - visibleRows.size).coerceAtLeast(0)

        return WidgetSnapshot(
            headerTitle = headerTitle,
            milestoneBadge = milestoneBadge,
            visibleTasks = visibleRows,
            totalActiveTasks = activeTasks.size,
            remainingTaskCount = remaining,
            emptyStateTitle = "Semua tugas aktif aman!",
            emptyStateSubtitle = "Ketuk + untuk mencatat tugas baru",
        )
    }

    /**
     * Ordering per docs/05-v0.2-spec.md Section 4.2:
     * - Tier 0: OVERDUE, DUE_TODAY, DUE_SOON (highest urgency deadlines)
     * - Tier 1: UNSCHEDULED tasks entered today (elevated right after DUE_SOON)
     * - Tier 2: THIS_WEEK, UPCOMING (other scheduled deadlines)
     * - Tier 3: Remaining UNSCHEDULED tasks (active/past weeks first via Rust score)
     */
    private fun priorityTier(level: UrgencyLevel, isAssignedToday: Boolean): Int = when (level) {
        UrgencyLevel.OVERDUE,
        UrgencyLevel.DUE_TODAY,
        UrgencyLevel.DUE_SOON -> 0

        UrgencyLevel.UNSCHEDULED -> if (isAssignedToday) 1 else 3

        UrgencyLevel.THIS_WEEK,
        UrgencyLevel.UPCOMING -> 2

        UrgencyLevel.COMPLETED -> 4
    }

    private fun resolveUrgencyTone(
        level: UrgencyLevel,
        isGroupPbl: Boolean,
    ): WidgetUrgencyTone = when (level) {
        UrgencyLevel.OVERDUE -> WidgetUrgencyTone.OVERDUE
        UrgencyLevel.DUE_TODAY -> WidgetUrgencyTone.DUE_TODAY
        UrgencyLevel.DUE_SOON -> WidgetUrgencyTone.DUE_SOON
        else -> if (isGroupPbl) WidgetUrgencyTone.GROUP_PBL else WidgetUrgencyTone.NORMAL
    }

    private fun compactMilestoneLabel(label: String, kind: MilestoneKind): String {
        val clean = label.trim()
        if (clean.length <= 10) return clean
        return when (kind) {
            MilestoneKind.UTS -> "UTS"
            MilestoneKind.UAS -> "UAS"
            MilestoneKind.PBL -> "PBL"
            MilestoneKind.CUSTOM -> clean.take(10).trimEnd()
        }
    }

    private fun buildSubtitle(
        courseShortCode: String?,
        isGroupPbl: Boolean,
        task: TaskEntity,
        urgencyLevel: UrgencyLevel,
        isAssignedToday: Boolean,
        todayDate: LocalDate,
        zoneOffset: ZoneOffset,
    ): String {
        val parts = mutableListOf<String>()
        val cleanCode = courseShortCode?.trim().orEmpty()
        if (cleanCode.isNotEmpty()) {
            parts.add(cleanCode)
        }
        if (isGroupPbl) {
            parts.add("PBL")
        }

        val dl = task.deadlineEpochMs
        val timingLabel = if (dl != null) {
            val dlDate = Instant.ofEpochMilli(dl).atOffset(zoneOffset).toLocalDate()
            val shortDate = formatShortDate(dlDate)
            when {
                urgencyLevel == UrgencyLevel.OVERDUE -> "Terlambat ($shortDate)"
                urgencyLevel == UrgencyLevel.DUE_TODAY -> "Hari Ini"
                dlDate == todayDate.plusDays(1) -> "Besok ($shortDate)"
                else -> "DL $shortDate"
            }
        } else {
            if (isAssignedToday) {
                "Tanpa DL · Hari Ini"
            } else {
                "Tanpa DL · M${task.weekNumber}"
            }
        }
        parts.add(timingLabel)
        return parts.joinToString(" · ")
    }

    private fun formatShortDate(date: LocalDate): String =
        "${date.dayOfMonth} ${shortMonths[date.monthValue - 1]}"

    fun parseColorIntOrNull(colorHex: String?): Int? {
        if (colorHex.isNullOrBlank()) return null
        val clean = colorHex.trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                6 -> ("FF$clean").toLong(16).toInt()
                8 -> clean.toLong(16).toInt()
                else -> null
            }
        }.getOrNull()
    }

    fun todayIsoInOffset(nowEpochMs: Long, tzOffsetMinutes: Int = DateFormatters.currentTzOffsetMinutes()): String {
        val offset = ZoneOffset.ofTotalSeconds(tzOffsetMinutes * 60)
        return Instant.ofEpochMilli(nowEpochMs).atOffset(offset).toLocalDate().toString()
    }

    private data class RankedWidgetTask(
        val task: TaskEntity,
        val urgency: TaskUrgencyScoreDto,
        val isAssignedToday: Boolean,
        val tier: Int,
    )
}
