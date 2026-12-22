package io.github.baynobu.assignmentlog.core

import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RustCoreDtoTest {

    @Test
    fun encodesWeekPlanRequestInCamelCase() {
        val request = WeekPlanRequestDto(
            semesterStartIso = "2027-02-08",
            todayIso = "2027-03-01",
            totalWeeks = 17,
            milestones = listOf(
                MilestoneInputDto(week = 8, label = "UTS", kind = MilestoneKind.UTS),
            ),
        )
        val encoded = RustCoreBridge.encodeRequest(WeekPlanRequestDto.serializer(), request)
        assertTrue(encoded.contains("\"semesterStartIso\":\"2027-02-08\""))
        assertTrue(encoded.contains("\"todayIso\":\"2027-03-01\""))
        assertTrue(encoded.contains("\"totalWeeks\":17"))
        assertTrue(encoded.contains("\"kind\":\"UTS\""))
    }

    @Test
    fun decodesRustWeekPlanOkEnvelope() {
        val rustJson = """
            {
              "ok": true,
              "data": {
                "semesterStatus": "ACTIVE",
                "currentWeek": 4,
                "focusWeek": 4,
                "daysUntilNextMilestone": 28,
                "nextMilestone": {
                  "week": 8,
                  "label": "UTS",
                  "kind": "UTS",
                  "startDateIso": "2027-03-29",
                  "endDateIso": "2027-04-04"
                },
                "weeks": [
                  {
                    "weekNumber": 1,
                    "startDateIso": "2027-02-08",
                    "endDateIso": "2027-02-14",
                    "isCurrent": false,
                    "milestones": []
                  }
                ]
              }
            }
        """.trimIndent()

        val result = RustCoreBridge.decodeEnvelope(rustJson, WeekPlanResponseDto.serializer())
        assertTrue(result.isSuccess)
        val data = result.getOrThrow()
        assertEquals(SemesterStatus.ACTIVE, data.semesterStatus)
        assertEquals(4, data.currentWeek)
        assertEquals(28L, data.daysUntilNextMilestone)
        assertEquals(MilestoneKind.UTS, data.nextMilestone?.kind)
        assertEquals(1, data.weeks.size)
    }

    @Test
    fun decodesRustQuickParseOkEnvelope() {
        val rustJson = """
            {
              "ok": true,
              "data": {
                "cleanTitle": "Review 2 jurnal ML",
                "workMode": "GROUP_PBL",
                "taskType": "JOURNAL",
                "matchedCourseId": 1,
                "weekNumber": 1,
                "deadlineIso": "2026-09-02",
                "confidence": 1.0
              }
            }
        """.trimIndent()

        val result = RustCoreBridge.decodeEnvelope(rustJson, QuickParseResponseDto.serializer())
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()
        assertEquals("Review 2 jurnal ML", parsed.cleanTitle)
        assertEquals(WorkMode.GROUP_PBL, parsed.workMode)
        assertEquals(TaskType.JOURNAL, parsed.taskType)
        assertEquals(1L, parsed.matchedCourseId)
        assertEquals(1, parsed.weekNumber)
        assertEquals("2026-09-02", parsed.deadlineIso)
    }

    @Test
    fun decodesRustScheduledRemindersListEnvelope() {
        val rustJson = """
            {
              "ok": true,
              "data": [
                {
                  "id": "task-10-h3",
                  "taskId": 10,
                  "kind": "DEADLINE_H3",
                  "triggerAtEpochMs": 1802448000000,
                  "title": "[PBL] H-3 Deadline Tugas",
                  "body": "Review Jurnal ML (Minggu 1) jatuh tempo 3 hari lagi."
                },
                {
                  "id": "digest-daily",
                  "kind": "DAILY_DIGEST",
                  "triggerAtEpochMs": 1802476800000,
                  "title": "Ringkasan Tugas Hari Ini",
                  "body": "2 tugas aktif (1 mendekati deadline, 1 kelompok/PBL)."
                }
              ]
            }
        """.trimIndent()

        val result = RustCoreBridge.decodeEnvelope(
            rustJson,
            ListSerializer(ScheduledReminderDto.serializer()),
        )
        assertTrue(result.isSuccess)
        val reminders = result.getOrThrow()
        assertEquals(2, reminders.size)
        assertEquals(ReminderKind.DEADLINE_H3, reminders[0].kind)
        assertEquals(10L, reminders[0].taskId)
        assertEquals(ReminderKind.DAILY_DIGEST, reminders[1].kind)
        assertEquals(null, reminders[1].taskId)
    }

    @Test
    fun decodesRustErrorEnvelopeAsCoreException() {
        val rustErrorJson = """
            {
              "ok": false,
              "error": {
                "code": "INVALID_DATE",
                "message": "Format tanggal ISO harus YYYY-MM-DD"
              }
            }
        """.trimIndent()

        val result = RustCoreBridge.decodeEnvelope(rustErrorJson, WeekPlanResponseDto.serializer())
        assertTrue(result.isFailure)
        val err = result.exceptionOrNull() as? CoreException
        assertNotNull(err)
        assertEquals(ErrorCode.INVALID_DATE, err?.code)
    }

    @Test
    fun jvmFallbackComputesWeekPlanWhenNativeLibUnavailable() {
        assertFalse(RustCoreBridge.isNativeReady())
        val plan = RustCoreBridge.computeWeekPlan(
            WeekPlanRequestDto(
                semesterStartIso = "2027-02-08",
                todayIso = "2027-03-01",
                totalWeeks = 17,
                milestones = listOf(MilestoneInputDto(week = 8, label = "UTS")),
            )
        ).getOrThrow()
        assertEquals(4, plan.currentWeek)
        assertEquals(28L, plan.daysUntilNextMilestone)
        assertEquals(17, plan.weeks.size)
    }

    @Test
    fun decodesRustHtmlToMarkdownEnvelope() {
        val rustJson = """
            {
              "ok": true,
              "data": {
                "title": "Modul 3: Compose",
                "markdown": "# Modul 3\n\nBelajar Room DB",
                "charCount": 25,
                "looksLikeEmptyJsPage": false
              }
            }
        """.trimIndent()

        val result = RustCoreBridge.decodeEnvelope(rustJson, HtmlToMarkdownResponseDto.serializer())
        assertTrue(result.isSuccess)
        val data = result.getOrThrow()
        assertEquals("Modul 3: Compose", data.title)
        assertEquals(25, data.charCount)
        assertFalse(data.looksLikeEmptyJsPage)
    }

    @Test
    fun decodesRustAiPromptAndValidationEnvelopes() {
        val promptEnvelope = """
            {
              "ok": true,
              "data": {
                "systemPrompt": "Balas hanya JSON.",
                "userPrompt": "## Konteks Tugas\n- Judul: Jobsheet 4",
                "truncated": true
              }
            }
        """.trimIndent()
        val promptRes = RustCoreBridge.decodeEnvelope(
            promptEnvelope,
            BuildAiPromptResponseDto.serializer(),
        ).getOrThrow()
        assertTrue(promptRes.truncated)
        assertTrue(promptRes.userPrompt.contains("Jobsheet 4"))

        val validateEnvelope = """
            {
              "ok": true,
              "data": {
                "action": "EXTRACT_TASK",
                "taskDraft": {
                  "title": "Implementasi Room DB",
                  "summary": "Buat 6 entitas Room dan unit test.",
                  "workMode": "GROUP_PBL",
                  "taskType": "CODING",
                  "deadlineIso": "2027-03-10",
                  "criteria": ["Skema Room lengkap", "Test unit hijau"]
                }
              }
            }
        """.trimIndent()
        val valRes = RustCoreBridge.decodeEnvelope(
            validateEnvelope,
            ValidateAiResponseResultDto.serializer(),
        ).getOrThrow()
        assertEquals(AiAction.EXTRACT_TASK, valRes.action)
        val draft = valRes.taskDraft
        assertNotNull(draft)
        assertEquals(WorkMode.GROUP_PBL, draft?.workMode)
        assertEquals(TaskType.CODING, draft?.taskType)
        assertEquals("2027-03-10", draft?.deadlineIso)
        assertEquals(2, draft?.criteria?.size)
    }
}
