package io.github.baynobu.assignmentlog.ui

import io.github.baynobu.assignmentlog.core.TaskUrgencyScoreDto
import io.github.baynobu.assignmentlog.core.UrgencyLevel
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAndLogFilterTest {

    private fun sampleTask(
        id: Long,
        workMode: WorkMode = WorkMode.INDIVIDUAL,
        deadlineEpochMs: Long? = null,
        isDone: Boolean = false,
    ): TaskWithDetails = TaskWithDetails(
        task = TaskEntity(
            id = id,
            title = "Task $id",
            weekNumber = 4,
            assignedDate = "2026-12-23",
            deadlineEpochMs = deadlineEpochMs,
            workMode = workMode,
            isDone = isDone,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
    )

    @Test
    fun themeModeParsesStoredValuesSafely() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStored("LIGHT"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStored("dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(" system "))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored("unknown_value"))
    }

    @Test
    fun computeLogSummaryCountsAggregatesBentoMetricsAccurately() {
        val tasks = listOf(
            sampleTask(id = 1, workMode = WorkMode.INDIVIDUAL, deadlineEpochMs = 5_000L, isDone = true),
            sampleTask(id = 2, workMode = WorkMode.GROUP_PBL, deadlineEpochMs = 6_000L, isDone = false),
            sampleTask(id = 3, workMode = WorkMode.INDIVIDUAL, deadlineEpochMs = 7_000L, isDone = false),
            sampleTask(id = 4, workMode = WorkMode.GROUP_PBL, deadlineEpochMs = null, isDone = false),
            sampleTask(id = 5, workMode = WorkMode.INDIVIDUAL, deadlineEpochMs = null, isDone = false),
        )
        val urgency = mapOf(
            1L to TaskUrgencyScoreDto(taskId = 1, level = UrgencyLevel.COMPLETED, score = 0),
            2L to TaskUrgencyScoreDto(taskId = 2, level = UrgencyLevel.OVERDUE, score = 1020),
            3L to TaskUrgencyScoreDto(taskId = 3, level = UrgencyLevel.DUE_SOON, score = 650),
            4L to TaskUrgencyScoreDto(taskId = 4, level = UrgencyLevel.UNSCHEDULED, score = 315),
            5L to TaskUrgencyScoreDto(taskId = 5, level = UrgencyLevel.UNSCHEDULED, score = 300),
        )

        val counts = computeLogSummaryCounts(tasks, urgency)
        assertEquals(1, counts.doneCount)
        assertEquals(2, counts.urgentCount)
        assertEquals(2, counts.groupActiveCount)
        assertEquals(4, counts.activeCount)
        assertEquals(2, counts.unscheduledActiveCount)
    }

    @Test
    fun matchesLogFilterSupportsAllSixFilters() {
        val doneItem = sampleTask(id = 1, workMode = WorkMode.INDIVIDUAL, isDone = true)
        val urgentPbl = sampleTask(id = 2, workMode = WorkMode.GROUP_PBL, deadlineEpochMs = 10L, isDone = false)
        val normalInd = sampleTask(id = 3, workMode = WorkMode.INDIVIDUAL, deadlineEpochMs = null, isDone = false)

        assertTrue(matchesLogFilter(doneItem, LogFilter.ALL, UrgencyLevel.COMPLETED))
        assertTrue(matchesLogFilter(doneItem, LogFilter.DONE, UrgencyLevel.COMPLETED))
        assertFalse(matchesLogFilter(doneItem, LogFilter.ACTIVE, UrgencyLevel.COMPLETED))
        assertFalse(matchesLogFilter(doneItem, LogFilter.URGENT, UrgencyLevel.OVERDUE))

        assertTrue(matchesLogFilter(urgentPbl, LogFilter.URGENT, UrgencyLevel.DUE_TODAY))
        assertTrue(matchesLogFilter(urgentPbl, LogFilter.GROUP_PBL, UrgencyLevel.DUE_TODAY))
        assertFalse(matchesLogFilter(urgentPbl, LogFilter.INDIVIDUAL, UrgencyLevel.DUE_TODAY))

        assertTrue(matchesLogFilter(normalInd, LogFilter.ACTIVE, UrgencyLevel.UNSCHEDULED))
        assertTrue(matchesLogFilter(normalInd, LogFilter.INDIVIDUAL, UrgencyLevel.UNSCHEDULED))
        assertFalse(matchesLogFilter(normalInd, LogFilter.URGENT, UrgencyLevel.UNSCHEDULED))
    }

    @Test
    fun dateFormattersFormatsTodayDisplayAndMondayIso() {
        assertEquals("Rabu, 23 Desember", DateFormatters.formatTodayDisplay("2026-12-23"))
        assertEquals("2026-12-21", DateFormatters.currentMondayIso("2026-12-23"))
        assertEquals("2027-02-08", DateFormatters.currentMondayIso("2027-02-08"))
        assertEquals("Ikuti Sistem", DateFormatters.themeModeLabel(ThemeMode.SYSTEM))
        assertEquals("Terang", DateFormatters.themeModeLabel(ThemeMode.LIGHT))
        assertEquals("Gelap", DateFormatters.themeModeLabel(ThemeMode.DARK))
    }
}
