package io.github.baynobu.assignmentlog.ui.util

import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.UrgencyLevel
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object DateFormatters {
    private val shortMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
    )

    private val fullMonths = arrayOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    fun todayIso(): String = LocalDate.now().toString()

    fun currentMondayIso(todayIso: String = todayIso()): String {
        val date = runCatching { LocalDate.parse(todayIso.trim()) }.getOrElse { LocalDate.now() }
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
    }

    fun formatTodayDisplay(iso: String): String {
        val date = runCatching { LocalDate.parse(iso.trim()) }.getOrNull() ?: return iso
        val dayName = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Senin"
            DayOfWeek.TUESDAY -> "Selasa"
            DayOfWeek.WEDNESDAY -> "Rabu"
            DayOfWeek.THURSDAY -> "Kamis"
            DayOfWeek.FRIDAY -> "Jumat"
            DayOfWeek.SATURDAY -> "Sabtu"
            DayOfWeek.SUNDAY -> "Minggu"
        }
        return "$dayName, ${date.dayOfMonth} ${fullMonths[date.monthValue - 1]}"
    }

    fun currentTzOffsetMinutes(): Int =
        ZoneId.systemDefault().rules.getOffset(Instant.now()).totalSeconds / 60

    fun isValidIsoDate(raw: String): Boolean =
        runCatching { LocalDate.parse(raw.trim()) }.isSuccess

    fun formatShortDate(iso: String): String {
        val date = runCatching { LocalDate.parse(iso.trim()) }.getOrNull() ?: return iso
        return "${date.dayOfMonth} ${shortMonths[date.monthValue - 1]}"
    }

    fun formatWeekRange(startIso: String, endIso: String): String {
        val start = runCatching { LocalDate.parse(startIso) }.getOrNull() ?: return "$startIso - $endIso"
        val end = runCatching { LocalDate.parse(endIso) }.getOrNull() ?: return "$startIso - $endIso"
        return if (start.monthValue == end.monthValue && start.year == end.year) {
            "${start.dayOfMonth}–${end.dayOfMonth} ${shortMonths[end.monthValue - 1]} ${end.year}"
        } else {
            "${start.dayOfMonth} ${shortMonths[start.monthValue - 1]}–${end.dayOfMonth} ${shortMonths[end.monthValue - 1]} ${end.year}"
        }
    }

    fun formatAssignedDateHeader(iso: String, todayIso: String): String {
        val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
        val today = runCatching { LocalDate.parse(todayIso) }.getOrNull()
        if (today != null) {
            if (date == today) return "Hari Ini · ${formatShortDate(iso)}"
            if (date == today.minusDays(1)) return "Kemarin · ${formatShortDate(iso)}"
        }
        val dayName = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Sen"
            DayOfWeek.TUESDAY -> "Sel"
            DayOfWeek.WEDNESDAY -> "Rab"
            DayOfWeek.THURSDAY -> "Kam"
            DayOfWeek.FRIDAY -> "Jum"
            DayOfWeek.SATURDAY -> "Sab"
            DayOfWeek.SUNDAY -> "Min"
        }
        return "$dayName, ${date.dayOfMonth} ${shortMonths[date.monthValue - 1]} ${date.year}"
    }

    fun isoDateToEndOfDayEpochMs(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val date = runCatching { LocalDate.parse(iso.trim()) }.getOrNull() ?: return null
        return date.atTime(LocalTime.of(23, 59)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun epochMsToIsoDate(epochMs: Long?): String {
        if (epochMs == null) return ""
        return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }

    fun formatDeadlineBadge(deadlineEpochMs: Long?, urgencyLevel: UrgencyLevel?): String {
        if (deadlineEpochMs == null) return "Tanpa DL"
        val dateIso = epochMsToIsoDate(deadlineEpochMs)
        return when (urgencyLevel) {
            UrgencyLevel.OVERDUE -> "Terlambat · ${formatShortDate(dateIso)}"
            UrgencyLevel.DUE_TODAY -> "Hari Ini"
            UrgencyLevel.DUE_SOON -> "DL ${formatShortDate(dateIso)}"
            else -> "DL ${formatShortDate(dateIso)}"
        }
    }

    fun taskTypeLabel(type: TaskType): String = when (type) {
        TaskType.RESUME -> "Resume"
        TaskType.JOBSHEET -> "Jobsheet"
        TaskType.JOURNAL -> "Jurnal"
        TaskType.CODING -> "Coding"
        TaskType.PRESENTATION -> "Presentasi"
        TaskType.OTHER -> "Lainnya"
    }

    fun workModeLabel(mode: WorkMode): String = when (mode) {
        WorkMode.INDIVIDUAL -> "Individu"
        WorkMode.GROUP_PBL -> "Kelompok / PBL"
    }

    fun milestoneKindLabel(kind: MilestoneKind): String = when (kind) {
        MilestoneKind.UTS -> "UTS"
        MilestoneKind.UAS -> "UAS"
        MilestoneKind.PBL -> "PBL"
        MilestoneKind.CUSTOM -> "Custom"
    }

    fun themeModeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> "Ikuti Sistem"
        ThemeMode.LIGHT -> "Terang"
        ThemeMode.DARK -> "Gelap"
    }
}
