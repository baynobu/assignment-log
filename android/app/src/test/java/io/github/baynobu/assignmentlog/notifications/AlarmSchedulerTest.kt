package io.github.baynobu.assignmentlog.notifications

import io.github.baynobu.assignmentlog.core.ReminderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSchedulerTest {

    @Test
    fun stableRequestCodeIsDeterministicAndPositive() {
        val code1 = AlarmScheduler.stableRequestCode("task-42-h3")
        val code2 = AlarmScheduler.stableRequestCode("task-42-h3")
        val codeOther = AlarmScheduler.stableRequestCode("task-42-h1")

        assertEquals(code1, code2)
        assertNotEquals(code1, codeOther)
        assertTrue(code1 > 0)
        assertTrue(codeOther > 0)
    }

    @Test
    fun channelMappingSeparatesDeadlinesAndDigest() {
        assertEquals(
            NotificationHelper.CHANNEL_DEADLINES,
            NotificationHelper.channelForKind(ReminderKind.DEADLINE_H0),
        )
        assertEquals(
            NotificationHelper.CHANNEL_DEADLINES,
            NotificationHelper.channelForKind(ReminderKind.DEADLINE_H1),
        )
        assertEquals(
            NotificationHelper.CHANNEL_DEADLINES,
            NotificationHelper.channelForKind(ReminderKind.DEADLINE_H3),
        )
        assertEquals(
            NotificationHelper.CHANNEL_DIGEST,
            NotificationHelper.channelForKind(ReminderKind.DAILY_DIGEST),
        )
        assertEquals(
            NotificationHelper.CHANNEL_DIGEST,
            NotificationHelper.channelForKind(ReminderKind.WEEKLY_UNSCHEDULED),
        )
    }
}
