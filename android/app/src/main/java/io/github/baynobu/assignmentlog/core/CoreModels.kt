package io.github.baynobu.assignmentlog.core

import kotlinx.serialization.Serializable

@Serializable
enum class WorkMode {
    INDIVIDUAL,
    GROUP_PBL,
}

@Serializable
enum class TaskType {
    RESUME,
    JOBSHEET,
    JOURNAL,
    CODING,
    PRESENTATION,
    OTHER,
}

@Serializable
enum class ChecklistSource {
    MANUAL,
    AI_CRITERIA,
    AI_STEP,
}

@Serializable
enum class MaterialKind {
    PDF,
    WEB_URL,
    LECTURER_INSIGHT,
    RAW_TEXT,
}

@Serializable
enum class MilestoneKind {
    UTS,
    UAS,
    PBL,
    CUSTOM,
}

@Serializable
enum class SemesterStatus {
    BEFORE_SEMESTER,
    ACTIVE,
    AFTER_SEMESTER,
}

@Serializable
enum class UrgencyLevel {
    OVERDUE,
    DUE_TODAY,
    DUE_SOON,
    THIS_WEEK,
    UPCOMING,
    UNSCHEDULED,
    COMPLETED,
}

@Serializable
enum class ReminderKind {
    DEADLINE_H3,
    DEADLINE_H1,
    DEADLINE_H0,
    DAILY_DIGEST,
    WEEKLY_UNSCHEDULED,
}

@Serializable
enum class ErrorCode {
    INVALID_JSON,
    INVALID_INPUT,
    INVALID_DATE,
    OUT_OF_RANGE,
    INTERNAL_ERROR,
}

@Serializable
data class CoreErrorDto(
    val code: ErrorCode,
    val message: String,
)

@Serializable
data class ApiEnvelopeDto<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: CoreErrorDto? = null,
)

class CoreException(
    val code: ErrorCode,
    override val message: String,
) : IllegalArgumentException(message)

@Serializable
data class MilestoneInputDto(
    val week: Int,
    val label: String,
    val kind: MilestoneKind? = null,
)

@Serializable
data class WeekPlanRequestDto(
    val semesterStartIso: String,
    val todayIso: String,
    val totalWeeks: Int = 17,
    val milestones: List<MilestoneInputDto> = emptyList(),
)

@Serializable
data class MilestoneSummaryDto(
    val week: Int,
    val label: String,
    val kind: MilestoneKind,
    val startDateIso: String,
    val endDateIso: String,
)

@Serializable
data class WeekRangeDto(
    val weekNumber: Int,
    val startDateIso: String,
    val endDateIso: String,
    val isCurrent: Boolean,
    val milestones: List<MilestoneSummaryDto> = emptyList(),
)

@Serializable
data class WeekPlanResponseDto(
    val semesterStatus: SemesterStatus,
    val currentWeek: Int? = null,
    val focusWeek: Int,
    val daysUntilNextMilestone: Long? = null,
    val nextMilestone: MilestoneSummaryDto? = null,
    val weeks: List<WeekRangeDto>,
)

@Serializable
data class TaskUrgencyInputDto(
    val id: Long,
    val workMode: WorkMode,
    val deadlineEpochMs: Long? = null,
    val isDone: Boolean,
    val weekNumber: Int,
)

@Serializable
data class UrgencyRequestDto(
    val nowEpochMs: Long,
    val currentWeek: Int? = null,
    val timezoneOffsetMinutes: Int = 420,
    val tasks: List<TaskUrgencyInputDto>,
)

@Serializable
data class TaskUrgencyScoreDto(
    val taskId: Long,
    val level: UrgencyLevel,
    val score: Int,
    val hoursUntilDeadline: Long? = null,
)

@Serializable
data class KnownCourseDto(
    val id: Long,
    val name: String,
    val shortCode: String,
)

@Serializable
data class QuickParseRequestDto(
    val rawText: String,
    val todayIso: String,
    val semesterStartIso: String? = null,
    val totalWeeks: Int = 17,
    val knownCourses: List<KnownCourseDto> = emptyList(),
)

@Serializable
data class QuickParseResponseDto(
    val cleanTitle: String,
    val workMode: WorkMode,
    val taskType: TaskType,
    val matchedCourseId: Long? = null,
    val weekNumber: Int? = null,
    val deadlineIso: String? = null,
    val confidence: Float,
)

@Serializable
data class ReminderTaskInputDto(
    val id: Long,
    val title: String,
    val workMode: WorkMode,
    val deadlineEpochMs: Long? = null,
    val isDone: Boolean,
    val weekNumber: Int,
)

@Serializable
data class ReminderSettingsDto(
    val digestEnabled: Boolean = true,
    val digestHour: Int = 7,
    val digestMinute: Int = 0,
    val unscheduledReminderEnabled: Boolean = true,
    val weeklyUnscheduledDay: Int = 6,
    val unscheduledHour: Int = 19,
    val unscheduledMinute: Int = 0,
    val h0LeadHours: Int = 3,
    val timezoneOffsetMinutes: Int = 420,
)

@Serializable
data class ReminderRequestDto(
    val tasks: List<ReminderTaskInputDto>,
    val nowEpochMs: Long,
    val settings: ReminderSettingsDto = ReminderSettingsDto(),
)

@Serializable
data class ScheduledReminderDto(
    val id: String,
    val taskId: Long? = null,
    val kind: ReminderKind,
    val triggerAtEpochMs: Long,
    val title: String,
    val body: String,
)

@Serializable
data class HtmlToMarkdownRequestDto(
    val html: String,
    val sourceUrl: String? = null,
    val maxChars: Int = 80_000,
)

@Serializable
data class HtmlToMarkdownResponseDto(
    val title: String,
    val markdown: String,
    val charCount: Int,
    val looksLikeEmptyJsPage: Boolean,
)

@Serializable
enum class AiAction {
    EXTRACT_TASK,
    BREAKDOWN_STEPS,
    START_GUIDE,
}

@Serializable
data class AiTaskContextDto(
    val title: String,
    val notes: String = "",
    val courseName: String? = null,
    val weekNumber: Int? = null,
    val workMode: WorkMode? = null,
    val groupName: String? = null,
    val taskType: TaskType? = null,
    val deadlineIso: String? = null,
    val existingChecklist: List<String> = emptyList(),
)

@Serializable
data class BuildAiPromptRequestDto(
    val action: AiAction,
    val taskContext: AiTaskContextDto? = null,
    val materialTitle: String? = null,
    val materialMarkdown: String? = null,
    val todayIso: String? = null,
    val maxContextChars: Int = 24_000,
)

@Serializable
data class BuildAiPromptResponseDto(
    val systemPrompt: String,
    val userPrompt: String,
    val truncated: Boolean,
)

@Serializable
data class ValidateAiResponseRequestDto(
    val action: AiAction,
    val rawModelOutput: String,
)

@Serializable
data class AiTaskDraftDto(
    val title: String,
    val summary: String = "",
    val workMode: WorkMode = WorkMode.INDIVIDUAL,
    val taskType: TaskType = TaskType.OTHER,
    val deadlineIso: String? = null,
    val criteria: List<String> = emptyList(),
)

@Serializable
data class AiBreakdownDraftDto(
    val summary: String = "",
    val steps: List<String> = emptyList(),
    val estimatedMinutes: Int? = null,
)

@Serializable
data class AiStartGuideDraftDto(
    val firstStep: String,
    val strategy: String = "",
    val checklistFocus: List<String> = emptyList(),
    val pitfalls: List<String> = emptyList(),
)

@Serializable
data class ValidateAiResponseResultDto(
    val action: AiAction,
    val taskDraft: AiTaskDraftDto? = null,
    val breakdownDraft: AiBreakdownDraftDto? = null,
    val startGuideDraft: AiStartGuideDraftDto? = null,
)
