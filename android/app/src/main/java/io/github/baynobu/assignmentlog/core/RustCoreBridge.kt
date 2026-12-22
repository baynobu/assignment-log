package io.github.baynobu.assignmentlog.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

object RustCoreBridge {
    internal val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val nativeLoaded: Boolean by lazy {
        try {
            System.loadLibrary("assignment_core")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    @JvmStatic
    private external fun nativeComputeWeekPlan(requestJson: String): String?

    @JvmStatic
    private external fun nativeComputeTasksUrgency(requestJson: String): String?

    @JvmStatic
    private external fun nativeParseQuickInput(requestJson: String): String?

    @JvmStatic
    private external fun nativeComputeReminders(requestJson: String): String?

    @JvmStatic
    private external fun nativeConvertHtmlToMarkdown(requestJson: String): String?

    fun isNativeReady(): Boolean = nativeLoaded

    internal fun <T> encodeRequest(serializer: KSerializer<T>, value: T): String =
        json.encodeToString(serializer, value)

    internal fun <T> decodeEnvelope(
        rawJson: String?,
        dataSerializer: KSerializer<T>,
    ): Result<T> {
        if (rawJson.isNullOrBlank()) {
            return Result.failure(
                CoreException(ErrorCode.INTERNAL_ERROR, "Respons kosong dari Rust core")
            )
        }
        return runCatching {
            val envelope = json.decodeFromString(
                ApiEnvelopeDto.serializer(dataSerializer),
                rawJson,
            )
            if (envelope.ok) {
                envelope.data ?: throw CoreException(
                    ErrorCode.INTERNAL_ERROR,
                    "Envelope ok=true tidak memuat data",
                )
            } else {
                val err = envelope.error
                throw CoreException(
                    code = err?.code ?: ErrorCode.INTERNAL_ERROR,
                    message = err?.message ?: "Kesalahan tidak diketahui dari Rust core",
                )
            }
        }
    }

    fun computeWeekPlan(request: WeekPlanRequestDto): Result<WeekPlanResponseDto> {
        if (!nativeLoaded) {
            return JvmCoreFallback.computeWeekPlan(request)
        }
        val payload = encodeRequest(WeekPlanRequestDto.serializer(), request)
        val raw = nativeComputeWeekPlan(payload)
        return decodeEnvelope(raw, WeekPlanResponseDto.serializer())
    }

    fun computeTasksUrgency(request: UrgencyRequestDto): Result<List<TaskUrgencyScoreDto>> {
        if (!nativeLoaded) {
            return JvmCoreFallback.computeTasksUrgency(request)
        }
        val payload = encodeRequest(UrgencyRequestDto.serializer(), request)
        val raw = nativeComputeTasksUrgency(payload)
        return decodeEnvelope(raw, ListSerializer(TaskUrgencyScoreDto.serializer()))
    }

    fun parseQuickInput(request: QuickParseRequestDto): Result<QuickParseResponseDto> {
        if (!nativeLoaded) {
            return JvmCoreFallback.parseQuickInput(request)
        }
        val payload = encodeRequest(QuickParseRequestDto.serializer(), request)
        val raw = nativeParseQuickInput(payload)
        return decodeEnvelope(raw, QuickParseResponseDto.serializer())
    }

    fun computeReminders(request: ReminderRequestDto): Result<List<ScheduledReminderDto>> {
        if (!nativeLoaded) {
            return JvmCoreFallback.computeReminders(request)
        }
        val payload = encodeRequest(ReminderRequestDto.serializer(), request)
        val raw = nativeComputeReminders(payload)
        return decodeEnvelope(raw, ListSerializer(ScheduledReminderDto.serializer()))
    }

    fun convertHtmlToMarkdown(request: HtmlToMarkdownRequestDto): Result<HtmlToMarkdownResponseDto> {
        if (!nativeLoaded) {
            return JvmCoreFallback.convertHtmlToMarkdown(request)
        }
        val payload = encodeRequest(HtmlToMarkdownRequestDto.serializer(), request)
        val raw = nativeConvertHtmlToMarkdown(payload)
        return decodeEnvelope(raw, HtmlToMarkdownResponseDto.serializer())
    }
}

/**
 * Lightweight deterministic fallback used ONLY when libassignment_core.so is unavailable
 * (e.g., JVM host unit tests or Android Studio Compose Previews). On Android devices,
 * RustCoreBridge invokes the compiled Rust JNI library directly.
 */
internal object JvmCoreFallback {
    private const val MS_PER_HOUR = 3_600_000L

    fun computeWeekPlan(request: WeekPlanRequestDto): Result<WeekPlanResponseDto> = runCatching {
        if (request.totalWeeks !in 1..52) {
            throw CoreException(ErrorCode.OUT_OF_RANGE, "totalWeeks harus 1..=52")
        }
        val start = runCatching { LocalDate.parse(request.semesterStartIso.trim()) }
            .getOrElse { throw CoreException(ErrorCode.INVALID_DATE, "semesterStartIso tidak valid") }
        val today = runCatching { LocalDate.parse(request.todayIso.trim()) }
            .getOrElse { throw CoreException(ErrorCode.INVALID_DATE, "todayIso tidak valid") }

        val daysFromStart = ChronoUnit.DAYS.between(start, today)
        val totalDays = request.totalWeeks.toLong() * 7L
        val (status, currentWeek, focusWeek) = when {
            daysFromStart < 0L -> Triple(SemesterStatus.BEFORE_SEMESTER, null, 1)
            daysFromStart >= totalDays -> Triple(SemesterStatus.AFTER_SEMESTER, null, request.totalWeeks)
            else -> {
                val w = (daysFromStart / 7L).toInt() + 1
                Triple(SemesterStatus.ACTIVE, w, w)
            }
        }

        val summaries = request.milestones.mapIndexed { idx, m ->
            if (m.week !in 1..request.totalWeeks) {
                throw CoreException(ErrorCode.OUT_OF_RANGE, "Minggu milestone di luar rentang")
            }
            val label = m.label.trim()
            if (label.isEmpty()) {
                throw CoreException(ErrorCode.INVALID_INPUT, "Label milestone kosong")
            }
            val wStart = start.plusDays((m.week - 1).toLong() * 7L)
            val wEnd = wStart.plusDays(6L)
            val inferred = m.kind ?: when {
                label.contains("uts", ignoreCase = true) -> MilestoneKind.UTS
                label.contains("uas", ignoreCase = true) -> MilestoneKind.UAS
                label.contains("pbl", ignoreCase = true) -> MilestoneKind.PBL
                else -> MilestoneKind.CUSTOM
            }
            Triple(
                idx,
                MilestoneSummaryDto(
                    week = m.week,
                    label = label,
                    kind = inferred,
                    startDateIso = wStart.toString(),
                    endDateIso = wEnd.toString(),
                ),
                wStart to wEnd,
            )
        }.sortedWith(compareBy({ it.second.week }, { it.first }))

        val weeks = (1..request.totalWeeks).map { w ->
            val wStart = start.plusDays((w - 1).toLong() * 7L)
            val wEnd = wStart.plusDays(6L)
            WeekRangeDto(
                weekNumber = w,
                startDateIso = wStart.toString(),
                endDateIso = wEnd.toString(),
                isCurrent = currentWeek == w,
                milestones = summaries.filter { it.second.week == w }.map { it.second },
            )
        }

        val nextEntry = summaries.firstOrNull { !it.third.second.isBefore(today) }
        val nextDays = nextEntry?.let { entry ->
            if (today.isBefore(entry.third.first)) {
                ChronoUnit.DAYS.between(today, entry.third.first)
            } else {
                0L
            }
        }

        WeekPlanResponseDto(
            semesterStatus = status,
            currentWeek = currentWeek,
            focusWeek = focusWeek,
            daysUntilNextMilestone = nextDays,
            nextMilestone = nextEntry?.second,
            weeks = weeks,
        )
    }

    fun computeTasksUrgency(request: UrgencyRequestDto): Result<List<TaskUrgencyScoreDto>> =
        runCatching {
            val offset = ZoneOffset.ofTotalSeconds(request.timezoneOffsetMinutes * 60)
            val nowDate = Instant.ofEpochMilli(request.nowEpochMs).atOffset(offset).toLocalDate()
            request.tasks.map { task ->
                if (task.isDone) {
                    return@map TaskUrgencyScoreDto(task.id, UrgencyLevel.COMPLETED, 0, null)
                }
                val bonus = if (task.workMode == WorkMode.GROUP_PBL) 15 else 0
                val dl = task.deadlineEpochMs
                if (dl == null) {
                    val base = if (request.currentWeek != null && task.weekNumber <= request.currentWeek) 300 else 150
                    return@map TaskUrgencyScoreDto(task.id, UrgencyLevel.UNSCHEDULED, base + bonus, null)
                }
                val diffMs = dl - request.nowEpochMs
                val hours = diffMs / MS_PER_HOUR
                val (level, base) = if (diffMs < 0L) {
                    UrgencyLevel.OVERDUE to (1000 + (-hours).coerceIn(0L, 300L).toInt())
                } else {
                    val dlDate = Instant.ofEpochMilli(dl).atOffset(offset).toLocalDate()
                    when {
                        dlDate == nowDate || diffMs <= 24L * MS_PER_HOUR ->
                            UrgencyLevel.DUE_TODAY to (800 + (24 - hours.coerceIn(0L, 24L).toInt()))
                        diffMs <= 72L * MS_PER_HOUR ->
                            UrgencyLevel.DUE_SOON to (600 + (72 - hours.coerceIn(0L, 72L).toInt()))
                        diffMs <= 168L * MS_PER_HOUR ->
                            UrgencyLevel.THIS_WEEK to (400 + (168 - hours.coerceIn(0L, 168L).toInt()))
                        else -> UrgencyLevel.UPCOMING to 200
                    }
                }
                TaskUrgencyScoreDto(task.id, level, base + bonus, hours)
            }
        }

    fun parseQuickInput(request: QuickParseRequestDto): Result<QuickParseResponseDto> =
        runCatching {
            val trimmed = request.rawText.trim()
            if (trimmed.isEmpty()) {
                throw CoreException(ErrorCode.INVALID_INPUT, "Teks quick input tidak boleh kosong")
            }
            val lower = trimmed.lowercase()
            val workMode = if (lower.contains("pbl") || lower.contains("kelompok")) {
                WorkMode.GROUP_PBL
            } else {
                WorkMode.INDIVIDUAL
            }
            val taskType = when {
                lower.contains("jurnal") || lower.contains("paper") -> TaskType.JOURNAL
                lower.contains("jobsheet") || lower.contains("praktikum") || lower.contains("modul") -> TaskType.JOBSHEET
                lower.contains("resume") || lower.contains("rangkuman") -> TaskType.RESUME
                lower.contains("presentasi") || lower.contains("slide") || lower.contains("ppt") -> TaskType.PRESENTATION
                lower.contains("coding") || lower.contains("program") || lower.contains("api") -> TaskType.CODING
                else -> TaskType.OTHER
            }
            val matchedCourse = request.knownCourses.firstOrNull { course ->
                val code = course.shortCode.trim()
                code.isNotEmpty() && Regex("\\b${Regex.escape(code)}\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(trimmed)
            } ?: request.knownCourses.firstOrNull { course ->
                course.name.trim().length >= 3 && lower.contains(course.name.trim().lowercase())
            }
            val clean = trimmed
                .replace(Regex("^\\s*[(\\[]?pbl[)\\]:]?\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifEmpty { trimmed }
            QuickParseResponseDto(
                cleanTitle = clean,
                workMode = workMode,
                taskType = taskType,
                matchedCourseId = matchedCourse?.id,
                weekNumber = null,
                deadlineIso = null,
                confidence = 0.5f,
            )
        }

    fun computeReminders(request: ReminderRequestDto): Result<List<ScheduledReminderDto>> =
        Result.success(emptyList())

    fun convertHtmlToMarkdown(request: HtmlToMarkdownRequestDto): Result<HtmlToMarkdownResponseDto> =
        runCatching {
            val trimmed = request.html.trim()
            if (trimmed.isEmpty()) {
                throw CoreException(ErrorCode.INVALID_INPUT, "HTML input tidak boleh kosong")
            }
            val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(trimmed)
            val title = titleMatch?.groupValues?.getOrNull(1)?.trim().orEmpty().ifEmpty { "Materi Web" }
            val stripped = trimmed
                .replace(Regex("<(script|style|noscript)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(request.maxChars)
            HtmlToMarkdownResponseDto(
                title = title,
                markdown = stripped,
                charCount = stripped.length,
                looksLikeEmptyJsPage = stripped.length < 40,
            )
        }
}
