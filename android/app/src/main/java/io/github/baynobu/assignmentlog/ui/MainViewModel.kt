package io.github.baynobu.assignmentlog.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.KnownCourseDto
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.core.MilestoneInputDto
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.QuickParseRequestDto
import io.github.baynobu.assignmentlog.core.QuickParseResponseDto
import io.github.baynobu.assignmentlog.core.RustCoreBridge
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.TaskUrgencyInputDto
import io.github.baynobu.assignmentlog.core.TaskUrgencyScoreDto
import io.github.baynobu.assignmentlog.core.UrgencyLevel
import io.github.baynobu.assignmentlog.core.UrgencyRequestDto
import io.github.baynobu.assignmentlog.core.WeekPlanRequestDto
import io.github.baynobu.assignmentlog.core.WeekPlanResponseDto
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.MaterialEntity
import io.github.baynobu.assignmentlog.data.db.MilestoneEntity
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.data.repo.AssignmentRepository
import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab {
    LOG,
    WEEK,
    GROUP,
    MATERIALS,
}

enum class LogFilter {
    ALL,
    ACTIVE,
    INDIVIDUAL,
    GROUP_PBL,
}

data class AppUiState(
    val semesterConfig: SemesterConfig = SemesterConfig(),
    val todayIso: String = DateFormatters.todayIso(),
    val weekPlan: WeekPlanResponseDto? = null,
    val activeCourses: List<CourseEntity> = emptyList(),
    val allCourses: List<CourseEntity> = emptyList(),
    val milestones: List<MilestoneEntity> = emptyList(),
    val tasks: List<TaskWithDetails> = emptyList(),
    val materials: List<MaterialEntity> = emptyList(),
    val urgencyByTaskId: Map<Long, TaskUrgencyScoreDto> = emptyMap(),
    val priorityTasks: List<TaskWithDetails> = emptyList(),
    val selectedFilter: LogFilter = LogFilter.ALL,
    val selectedWeek: Int = 1,
    val isNativeRustReady: Boolean = RustCoreBridge.isNativeReady(),
)

private data class DataSnapshot(
    val config: SemesterConfig,
    val courses: List<CourseEntity>,
    val milestones: List<MilestoneEntity>,
    val tasks: List<TaskWithDetails>,
    val materials: List<MaterialEntity>,
)

class MainViewModel(
    private val repository: AssignmentRepository,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(LogFilter.ALL)
    private val userSelectedWeek = MutableStateFlow<Int?>(null)

    private val dataSnapshot = combine(
        repository.semesterConfig,
        repository.allCourses,
        repository.milestones,
        repository.allTasks,
        repository.allMaterials,
    ) { config, courses, milestones, tasks, materials ->
        DataSnapshot(
            config = config,
            courses = courses,
            milestones = milestones,
            tasks = tasks,
            materials = materials,
        )
    }

    val uiState: StateFlow<AppUiState> = combine(
        dataSnapshot,
        selectedFilter,
        userSelectedWeek,
    ) { data, filter, chosenWeek ->
        val todayIso = DateFormatters.todayIso()
        val weekPlan = RustCoreBridge.computeWeekPlan(
            WeekPlanRequestDto(
                semesterStartIso = data.config.semesterStartIso,
                todayIso = todayIso,
                totalWeeks = data.config.totalWeeks,
                milestones = data.milestones
                    .filter { it.weekNumber in 1..data.config.totalWeeks }
                    .map { MilestoneInputDto(week = it.weekNumber, label = it.label, kind = it.kind) },
            )
        ).getOrNull()

        val urgencyList = RustCoreBridge.computeTasksUrgency(
            UrgencyRequestDto(
                nowEpochMs = System.currentTimeMillis(),
                currentWeek = weekPlan?.currentWeek,
                timezoneOffsetMinutes = DateFormatters.currentTzOffsetMinutes(),
                tasks = data.tasks.map { item ->
                    TaskUrgencyInputDto(
                        id = item.task.id,
                        workMode = item.task.workMode,
                        deadlineEpochMs = item.task.deadlineEpochMs,
                        isDone = item.task.isDone,
                        weekNumber = item.task.weekNumber,
                    )
                },
            )
        ).getOrDefault(emptyList())

        val urgencyMap = urgencyList.associateBy { it.taskId }
        val priorityTasks = data.tasks
            .filter { item ->
                val level = urgencyMap[item.task.id]?.level
                !item.task.isDone && (
                    level == UrgencyLevel.OVERDUE ||
                        level == UrgencyLevel.DUE_TODAY ||
                        level == UrgencyLevel.DUE_SOON
                    )
            }
            .sortedByDescending { urgencyMap[it.task.id]?.score ?: 0 }

        val effectiveWeek = (chosenWeek ?: weekPlan?.focusWeek ?: 1)
            .coerceIn(1, data.config.totalWeeks)

        AppUiState(
            semesterConfig = data.config,
            todayIso = todayIso,
            weekPlan = weekPlan,
            activeCourses = data.courses.filter { !it.isArchived },
            allCourses = data.courses,
            milestones = data.milestones,
            tasks = data.tasks,
            materials = data.materials,
            urgencyByTaskId = urgencyMap,
            priorityTasks = priorityTasks,
            selectedFilter = filter,
            selectedWeek = effectiveWeek,
            isNativeRustReady = RustCoreBridge.isNativeReady(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultMilestonesSeeded()
        }
    }

    fun setFilter(filter: LogFilter) {
        selectedFilter.value = filter
    }

    fun selectWeek(week: Int) {
        userSelectedWeek.value = week
    }

    fun previewQuickInput(rawText: String): QuickParseResponseDto? {
        if (rawText.isBlank()) return null
        val state = uiState.value
        val request = QuickParseRequestDto(
            rawText = rawText,
            todayIso = state.todayIso,
            semesterStartIso = state.semesterConfig.semesterStartIso,
            totalWeeks = state.semesterConfig.totalWeeks,
            knownCourses = state.activeCourses.map {
                KnownCourseDto(id = it.id, name = it.name, shortCode = it.shortCode)
            },
        )
        return RustCoreBridge.parseQuickInput(request).getOrNull()
    }

    fun createTask(
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        deadlineIso: String?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.createTask(
                title = title,
                notes = notes,
                courseId = courseId,
                weekNumber = weekNumber,
                assignedDate = DateFormatters.todayIso(),
                deadlineEpochMs = DateFormatters.isoDateToEndOfDayEpochMs(deadlineIso),
                workMode = workMode,
                groupName = groupName,
                taskType = taskType,
            )
        }
    }

    fun updateTask(task: TaskEntity) {
        if (task.title.isBlank()) return
        viewModelScope.launch {
            repository.updateTask(task)
        }
    }

    fun toggleTaskDone(taskId: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.toggleTaskDone(taskId, isDone)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
        }
    }

    fun addChecklistItem(taskId: Long, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.addChecklistItem(taskId, text, ChecklistSource.MANUAL)
        }
    }

    fun toggleChecklistItem(itemId: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.toggleChecklistItem(itemId, isDone)
        }
    }

    fun deleteChecklistItem(itemId: Long) {
        viewModelScope.launch {
            repository.deleteChecklistItem(itemId)
        }
    }

    fun updateSemesterConfig(label: String, startIso: String, totalWeeks: Int) {
        if (!DateFormatters.isValidIsoDate(startIso)) return
        viewModelScope.launch {
            repository.updateSemesterConfig(label, startIso, totalWeeks)
        }
    }

    fun updateNotificationSettings(
        digestEnabled: Boolean,
        digestHour: Int,
        digestMinute: Int,
        unscheduledEnabled: Boolean,
        weeklyDay: Int,
    ) {
        viewModelScope.launch {
            repository.updateNotificationSettings(
                digestEnabled = digestEnabled,
                digestHour = digestHour,
                digestMinute = digestMinute,
                unscheduledReminderEnabled = unscheduledEnabled,
                weeklyUnscheduledDay = weeklyDay,
            )
        }
    }

    fun rescheduleReminders() {
        viewModelScope.launch {
            repository.rescheduleReminders()
        }
    }

    fun saveCourse(id: Long = 0, name: String, shortCode: String, colorHex: String) {
        if (name.isBlank() || shortCode.isBlank()) return
        viewModelScope.launch {
            repository.saveCourse(id = id, name = name, shortCode = shortCode, colorHex = colorHex)
        }
    }

    fun setCourseArchived(courseId: Long, archived: Boolean) {
        viewModelScope.launch {
            repository.setCourseArchived(courseId, archived)
        }
    }

    fun saveMilestone(weekNumber: Int, label: String, kind: MilestoneKind) {
        if (label.isBlank()) return
        viewModelScope.launch {
            repository.saveMilestone(weekNumber = weekNumber, label = label, kind = kind)
        }
    }

    fun deleteMilestone(milestoneId: Long) {
        viewModelScope.launch {
            repository.deleteMilestone(milestoneId)
        }
    }

    fun addLecturerInsight(title: String, content: String, weekNumber: Int, courseId: Long?) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            repository.addLecturerInsight(
                title = title.ifBlank { content.take(40) },
                content = content,
                weekNumber = weekNumber,
                courseId = courseId,
            )
        }
    }

    fun saveMaterial(
        title: String,
        courseId: Long?,
        weekNumber: Int,
        kind: MaterialKind,
        sourceUrl: String? = null,
        localFilePath: String? = null,
        markdownContent: String = "",
        linkToTaskId: Long? = null,
    ) {
        viewModelScope.launch {
            repository.saveMaterial(
                title = title,
                courseId = courseId,
                weekNumber = weekNumber,
                kind = kind,
                sourceUrl = sourceUrl,
                localFilePath = localFilePath,
                markdownContent = markdownContent,
                linkToTaskId = linkToTaskId,
            )
        }
    }

    fun updateMaterial(material: MaterialEntity) {
        viewModelScope.launch {
            repository.updateMaterial(material)
        }
    }

    fun linkTaskMaterial(taskId: Long, materialId: Long) {
        viewModelScope.launch {
            repository.linkTaskMaterial(taskId, materialId)
        }
    }

    fun unlinkTaskMaterial(taskId: Long, materialId: Long) {
        viewModelScope.launch {
            repository.unlinkTaskMaterial(taskId, materialId)
        }
    }

    fun deleteMaterial(materialId: Long) {
        viewModelScope.launch {
            val deleted = repository.deleteMaterial(materialId)
            PdfStorageAndExtractor.deleteLocalPdfIfExists(deleted?.localFilePath)
        }
    }

    companion object {
        fun factory(repository: AssignmentRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(repository) as T
                }
            }
    }
}
