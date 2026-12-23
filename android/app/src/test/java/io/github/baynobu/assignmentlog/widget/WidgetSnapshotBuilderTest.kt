package io.github.baynobu.assignmentlog.widget

import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.UrgencyLevel
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.MilestoneEntity
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class WidgetSnapshotBuilderTest {
    private val wibOffsetMinutes = 420
    private val wibOffset = ZoneOffset.ofTotalSeconds(wibOffsetMinutes * 60)

    private fun epochWib(isoDate: String, hour: Int = 23, minute: Int = 59): Long =
        LocalDate.parse(isoDate)
            .atTime(LocalTime.of(hour, minute))
            .toInstant(wibOffset)
            .toEpochMilli()

    private val activeSemester = SemesterEntity(
        id = 1L,
        name = "Semester 6",
        startDateIso = "2027-02-08",
        totalWeeks = 17,
        isActive = true,
        isArchived = false,
        createdAtEpochMs = 1_000L,
    )

    private val courses = listOf(
        CourseEntity(id = 10L, semesterId = 1L, name = "Machine Learning", shortCode = "ML", colorHex = "#5B4DF0"),
        CourseEntity(id = 11L, semesterId = 1L, name = "Pengolahan Citra", shortCode = "PCDVK", colorHex = "#0EA5E9"),
        CourseEntity(id = 12L, semesterId = 1L, name = "Business Intelligence", shortCode = "BI", colorHex = "#10B981"),
    )

    private val milestones = listOf(
        MilestoneEntity(id = 1L, semesterId = 1L, weekNumber = 8, label = "UTS", kind = MilestoneKind.UTS),
        MilestoneEntity(id = 2L, semesterId = 1L, weekNumber = 16, label = "Presentasi PBL", kind = MilestoneKind.PBL),
    )

    private fun task(
        id: Long,
        title: String,
        semesterId: Long = 1L,
        courseId: Long? = 10L,
        weekNumber: Int = 4,
        assignedDate: String = "2027-03-01",
        deadlineEpochMs: Long? = null,
        workMode: WorkMode = WorkMode.INDIVIDUAL,
        isDone: Boolean = false,
    ): TaskEntity = TaskEntity(
        id = id,
        semesterId = semesterId,
        title = title,
        notes = "",
        courseId = courseId,
        weekNumber = weekNumber,
        assignedDate = assignedDate,
        deadlineEpochMs = deadlineEpochMs,
        workMode = workMode,
        taskType = TaskType.OTHER,
        isDone = isDone,
        createdAtEpochMs = id * 1_000L,
        updatedAtEpochMs = id * 1_000L,
    )

    @Test
    fun buildOrdersDeadlinesAndElevatesTodaysUnscheduledRightAfterDueSoon() {
        val todayIso = "2027-03-03" // Week 4 of 2027-02-08
        val nowMs = epochWib(todayIso, hour = 9, minute = 0)

        val tasks = listOf(
            // Completed task must be excluded
            task(1L, "Sudah selesai", deadlineEpochMs = epochWib("2027-03-02"), isDone = true),
            // Archived semester task must be excluded
            task(2L, "Semester lama", semesterId = 2L, deadlineEpochMs = epochWib("2027-03-02")),
            // THIS_WEEK (5 days away)
            task(3L, "Tugas Minggu Ini", courseId = 11L, deadlineEpochMs = epochWib("2027-03-08")),
            // UNSCHEDULED entered earlier (older)
            task(4L, "Tanpa DL Kemarin", courseId = 12L, assignedDate = "2027-03-01", deadlineEpochMs = null),
            // UNSCHEDULED entered today -> elevated right after DUE_SOON
            task(5L, "Resume Arsitektur Data", courseId = 12L, assignedDate = todayIso, deadlineEpochMs = null),
            // DUE_SOON (tomorrow)
            task(6L, "Jobsheet 4 OpenCV", courseId = 11L, deadlineEpochMs = epochWib("2027-03-04")),
            // DUE_TODAY with PBL bonus
            task(7L, "Review 2 jurnal ML", courseId = 10L, deadlineEpochMs = epochWib(todayIso), workMode = WorkMode.GROUP_PBL),
            // OVERDUE
            task(8L, "Submit Revisi Laporan", courseId = 10L, deadlineEpochMs = epochWib("2027-03-02")),
        )

        val snapshot = WidgetSnapshotBuilder.build(
            semester = activeSemester,
            tasks = tasks,
            courses = courses,
            milestones = milestones,
            nowEpochMs = nowMs,
            todayIso = todayIso,
            timezoneOffsetMinutes = wibOffsetMinutes,
            maxVisibleTasks = 6,
        )

        assertEquals("Semester 6 · Minggu 4", snapshot.headerTitle)
        assertEquals("UTS 26h", snapshot.milestoneBadge)
        assertEquals(6, snapshot.totalActiveTasks)
        assertEquals(0, snapshot.remainingTaskCount)
        assertEquals(
            listOf(8L, 7L, 6L, 5L, 3L, 4L),
            snapshot.visibleTasks.map { it.taskId },
        )

        assertEquals(UrgencyLevel.OVERDUE, snapshot.visibleTasks[0].urgencyLevel)
        assertEquals(WidgetUrgencyTone.OVERDUE, snapshot.visibleTasks[0].urgencyTone)
        assertEquals("ML · Terlambat (2 Mar)", snapshot.visibleTasks[0].subtitle)

        assertEquals("ML · PBL · Hari Ini", snapshot.visibleTasks[1].subtitle)
        assertEquals("PCDVK · Besok (4 Mar)", snapshot.visibleTasks[2].subtitle)
        assertEquals("BI · Tanpa DL · Hari Ini", snapshot.visibleTasks[3].subtitle)
        assertTrue(snapshot.visibleTasks[3].isAssignedToday)
        assertEquals("PCDVK · DL 8 Mar", snapshot.visibleTasks[4].subtitle)
        assertEquals("BI · Tanpa DL · M4", snapshot.visibleTasks[5].subtitle)
    }

    @Test
    fun buildRespectsMaxVisibleLimitAndComputesRemainingCount() {
        val todayIso = "2027-03-03"
        val nowMs = epochWib(todayIso, hour = 10, minute = 0)
        val tasks = (1L..7L).map { id ->
            task(
                id = id,
                title = "Tugas #$id",
                assignedDate = todayIso,
                deadlineEpochMs = epochWib("2027-03-${(3 + id).toString().padStart(2, '0')}"),
            )
        }

        val compact = WidgetSnapshotBuilder.build(
            semester = activeSemester,
            tasks = tasks,
            courses = courses,
            milestones = milestones,
            nowEpochMs = nowMs,
            todayIso = todayIso,
            timezoneOffsetMinutes = wibOffsetMinutes,
            maxVisibleTasks = 4,
        )
        assertEquals(4, compact.visibleTasks.size)
        assertEquals(7, compact.totalActiveTasks)
        assertEquals(3, compact.remainingTaskCount)

        val expanded = WidgetSnapshotBuilder.build(
            semester = activeSemester,
            tasks = tasks,
            courses = courses,
            milestones = milestones,
            nowEpochMs = nowMs,
            todayIso = todayIso,
            timezoneOffsetMinutes = wibOffsetMinutes,
            maxVisibleTasks = 6,
        )
        assertEquals(6, expanded.visibleTasks.size)
        assertEquals(1, expanded.remainingTaskCount)
    }

    @Test
    fun buildHandlesEmptyActiveTasksAndNullSemesterGracefully() {
        val todayIso = "2027-03-03"
        val nowMs = epochWib(todayIso, hour = 8, minute = 0)

        val emptySnapshot = WidgetSnapshotBuilder.build(
            semester = activeSemester,
            tasks = listOf(task(1L, "Selesai", isDone = true)),
            courses = courses,
            milestones = milestones,
            nowEpochMs = nowMs,
            todayIso = todayIso,
            timezoneOffsetMinutes = wibOffsetMinutes,
        )
        assertEquals(0, emptySnapshot.totalActiveTasks)
        assertTrue(emptySnapshot.visibleTasks.isEmpty())
        assertEquals("Semua tugas aktif aman!", emptySnapshot.emptyStateTitle)

        val noSemester = WidgetSnapshotBuilder.build(
            semester = null,
            tasks = emptyList(),
            courses = emptyList(),
            milestones = emptyList(),
            nowEpochMs = nowMs,
            todayIso = todayIso,
            timezoneOffsetMinutes = wibOffsetMinutes,
        )
        assertEquals("Assignment Log", noSemester.headerTitle)
        assertNull(noSemester.milestoneBadge)
        assertEquals(0, noSemester.totalActiveTasks)
    }

    @Test
    fun resolveMaxVisibleTasksScalesWithWidgetHeight() {
        assertEquals(4, WidgetSnapshotBuilder.resolveMaxVisibleTasks(110))
        assertEquals(4, WidgetSnapshotBuilder.resolveMaxVisibleTasks(150))
        assertEquals(5, WidgetSnapshotBuilder.resolveMaxVisibleTasks(180))
        assertEquals(6, WidgetSnapshotBuilder.resolveMaxVisibleTasks(220))
        assertEquals(6, WidgetSnapshotBuilder.resolveMaxVisibleTasks(300))
    }

    @Test
    fun pblTaskReceivesPriorityBonusOverEqualDeadlineIndividualTask() {
        val todayIso = "2027-03-03"
        val nowMs = epochWib(todayIso, hour = 9, minute = 0)
        val sameDeadline = epochWib("2027-03-05")

        val tasks = listOf(
            task(101L, "Individu", deadlineEpochMs = sameDeadline, workMode = WorkMode.INDIVIDUAL),
            task(100L, "Kelompok PBL", deadlineEpochMs = sameDeadline, workMode = WorkMode.GROUP_PBL),
        )

        val snapshot = WidgetSnapshotBuilder.build(
            semester = activeSemester,
            tasks = tasks,
            courses = courses,
            milestones = milestones,
            nowEpochMs = nowMs,
            todayIso = todayIso,
            timezoneOffsetMinutes = wibOffsetMinutes,
        )

        assertEquals(listOf(100L, 101L), snapshot.visibleTasks.map { it.taskId })
        assertTrue(snapshot.visibleTasks[0].isGroupPbl)
    }
}
