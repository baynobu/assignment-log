package io.github.baynobu.assignmentlog.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.baynobu.assignmentlog.ai.AiAssistantService
import io.github.baynobu.assignmentlog.ai.AiProviderException
import io.github.baynobu.assignmentlog.ai.AiProviderId
import io.github.baynobu.assignmentlog.core.AiAction
import io.github.baynobu.assignmentlog.core.AiBreakdownDraftDto
import io.github.baynobu.assignmentlog.core.AiStartGuideDraftDto
import io.github.baynobu.assignmentlog.core.AiTaskContextDto
import io.github.baynobu.assignmentlog.core.AiTaskDraftDto
import io.github.baynobu.assignmentlog.core.BuildAiPromptRequestDto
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
import io.github.baynobu.assignmentlog.data.prefs.SecureKeyStore
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import io.github.baynobu.assignmentlog.data.repo.AssignmentRepository
import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    URGENT,
    INDIVIDUAL,
    GROUP_PBL,
    DONE,
}

data class LogSummaryCounts(
    val doneCount: Int = 0,
    val urgentCount: Int = 0,
    val groupActiveCount: Int = 0,
    val activeCount: Int = 0,
    val unscheduledActiveCount: Int = 0,
)

fun isUrgentLevel(level: UrgencyLevel?): Boolean =
    level == UrgencyLevel.OVERDUE ||
        level == UrgencyLevel.DUE_TODAY ||
        level == UrgencyLevel.DUE_SOON

fun computeLogSummaryCounts(
    tasks: List<TaskWithDetails>,
    urgencyByTaskId: Map<Long, TaskUrgencyScoreDto>,
): LogSummaryCounts {
    var doneCount = 0
    var urgentCount = 0
    var groupActiveCount = 0
    var activeCount = 0
    var unscheduledActiveCount = 0

    for (item in tasks) {
        val task = item.task
        if (task.isDone) {
            doneCount += 1
        } else {
            activeCount += 1
            if (isUrgentLevel(urgencyByTaskId[task.id]?.level)) {
                urgentCount += 1
            }
            if (task.workMode == WorkMode.GROUP_PBL) {
                groupActiveCount += 1
            }
            if (task.deadlineEpochMs == null) {
                unscheduledActiveCount += 1
            }
        }
    }

    return LogSummaryCounts(
        doneCount = doneCount,
        urgentCount = urgentCount,
        groupActiveCount = groupActiveCount,
        activeCount = activeCount,
        unscheduledActiveCount = unscheduledActiveCount,
    )
}

fun matchesLogFilter(
    item: TaskWithDetails,
    filter: LogFilter,
    urgencyLevel: UrgencyLevel?,
): Boolean = when (filter) {
    LogFilter.ALL -> true
    LogFilter.ACTIVE -> !item.task.isDone
    LogFilter.URGENT -> !item.task.isDone && isUrgentLevel(urgencyLevel)
    LogFilter.INDIVIDUAL -> item.task.workMode == WorkMode.INDIVIDUAL
    LogFilter.GROUP_PBL -> item.task.workMode == WorkMode.GROUP_PBL
    LogFilter.DONE -> item.task.isDone
}

sealed interface AiConnectionTestState {
    data object Idle : AiConnectionTestState
    data object Testing : AiConnectionTestState
    data class Success(val message: String) : AiConnectionTestState
    data class Error(val message: String) : AiConnectionTestState
}

sealed interface AiPreviewDraft {
    val truncated: Boolean
    val providerLabel: String

    data class ExtractTaskFromMaterial(
        val materialId: Long,
        val defaultCourseId: Long?,
        val defaultWeekNumber: Int,
        val draft: AiTaskDraftDto,
        override val truncated: Boolean,
        override val providerLabel: String,
    ) : AiPreviewDraft

    data class ExtractCriteriaForTask(
        val taskId: Long,
        val draft: AiTaskDraftDto,
        override val truncated: Boolean,
        override val providerLabel: String,
    ) : AiPreviewDraft

    data class BreakdownStepsForTask(
        val taskId: Long,
        val draft: AiBreakdownDraftDto,
        override val truncated: Boolean,
        override val providerLabel: String,
    ) : AiPreviewDraft

    data class StartGuideForTask(
        val taskId: Long,
        val draft: AiStartGuideDraftDto,
        override val truncated: Boolean,
        override val providerLabel: String,
    ) : AiPreviewDraft
}

data class AiActionUiState(
    val isLoading: Boolean = false,
    val loadingLabel: String = "",
    val errorMessage: String? = null,
    val errorIsConfigIssue: Boolean = false,
    val pendingPreview: AiPreviewDraft? = null,
)

data class AppUiState(
    val isLoaded: Boolean = false,
    val shouldShowOnboarding: Boolean = false,
    val isManualOnboardingPreview: Boolean = false,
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
    val summaryCounts: LogSummaryCounts = LogSummaryCounts(),
    val selectedFilter: LogFilter = LogFilter.ALL,
    val selectedWeek: Int = 1,
    val isNativeRustReady: Boolean = RustCoreBridge.isNativeReady(),
    val geminiApiKeyMasked: String? = null,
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
    private val secureKeyStore: SecureKeyStore,
    private val aiService: AiAssistantService,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(LogFilter.ALL)
    private val userSelectedWeek = MutableStateFlow<Int?>(null)
    private val geminiKeyMasked = MutableStateFlow(secureKeyStore.maskedGeminiApiKey())
    private val manualOnboardingOpen = MutableStateFlow(false)

    private val _aiTestState = MutableStateFlow<AiConnectionTestState>(AiConnectionTestState.Idle)
    val aiTestState: StateFlow<AiConnectionTestState> = _aiTestState.asStateFlow()

    private val _aiActionState = MutableStateFlow(AiActionUiState())
    val aiActionState: StateFlow<AiActionUiState> = _aiActionState.asStateFlow()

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
        geminiKeyMasked,
        manualOnboardingOpen,
    ) { data, filter, chosenWeek, maskedKey, manualOnboarding ->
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
                !item.task.isDone && isUrgentLevel(urgencyMap[item.task.id]?.level)
            }
            .sortedByDescending { urgencyMap[it.task.id]?.score ?: 0 }

        val effectiveWeek = (chosenWeek ?: weekPlan?.focusWeek ?: 1)
            .coerceIn(1, data.config.totalWeeks)

        val hasExistingData = data.tasks.isNotEmpty() ||
            data.courses.isNotEmpty() ||
            data.materials.isNotEmpty()
        val shouldShowOnboarding = manualOnboarding ||
            (!data.config.onboardingCompleted && !hasExistingData)

        AppUiState(
            isLoaded = true,
            shouldShowOnboarding = shouldShowOnboarding,
            isManualOnboardingPreview = manualOnboarding,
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
            summaryCounts = computeLogSummaryCounts(data.tasks, urgencyMap),
            selectedFilter = filter,
            selectedWeek = effectiveWeek,
            isNativeRustReady = RustCoreBridge.isNativeReady(),
            geminiApiKeyMasked = maskedKey,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(
            isLoaded = false,
            geminiApiKeyMasked = secureKeyStore.maskedGeminiApiKey(),
        ),
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultMilestonesSeeded()
            val firstSnap = dataSnapshot.first()
            val hasExistingData = firstSnap.tasks.isNotEmpty() ||
                firstSnap.courses.isNotEmpty() ||
                firstSnap.materials.isNotEmpty()
            if (!firstSnap.config.onboardingCompleted && hasExistingData) {
                repository.setOnboardingCompleted(true)
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(mode)
        }
    }

    fun toggleQuickDarkLight(currentlyDark: Boolean) {
        updateThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun setBentoExpanded(expanded: Boolean) {
        viewModelScope.launch {
            repository.setBentoExpanded(expanded)
        }
    }

    fun completeOnboarding(
        semesterLabel: String? = null,
        semesterStartIso: String? = null,
        totalWeeks: Int? = null,
    ) {
        manualOnboardingOpen.value = false
        viewModelScope.launch {
            if (!semesterLabel.isNullOrBlank() &&
                !semesterStartIso.isNullOrBlank() &&
                DateFormatters.isValidIsoDate(semesterStartIso) &&
                totalWeeks != null &&
                totalWeeks in 1..52
            ) {
                repository.updateSemesterConfig(semesterLabel, semesterStartIso, totalWeeks)
            }
            repository.setOnboardingCompleted(true)
        }
    }

    fun reopenOnboarding() {
        manualOnboardingOpen.value = true
    }

    fun dismissManualOnboarding() {
        manualOnboardingOpen.value = false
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

    fun updateAiConfig(
        aiProvider: AiProviderId,
        geminiModel: String,
        ollamaBaseUrl: String,
        ollamaModel: String,
    ) {
        viewModelScope.launch {
            repository.updateAiConfig(
                aiProvider = aiProvider,
                geminiModel = geminiModel,
                ollamaBaseUrl = ollamaBaseUrl,
                ollamaModel = ollamaModel,
            )
        }
    }

    fun saveGeminiApiKey(rawKey: String): Boolean {
        val result = secureKeyStore.saveGeminiApiKey(rawKey)
        geminiKeyMasked.value = secureKeyStore.maskedGeminiApiKey()
        return result.isSuccess
    }

    fun clearGeminiApiKey() {
        secureKeyStore.clearGeminiApiKey()
        geminiKeyMasked.value = null
        _aiTestState.value = AiConnectionTestState.Idle
    }

    fun testAiConnection(
        aiProvider: AiProviderId,
        geminiModel: String,
        ollamaBaseUrl: String,
        ollamaModel: String,
    ) {
        viewModelScope.launch {
            _aiTestState.value = AiConnectionTestState.Testing
            val candidateConfig = uiState.value.semesterConfig.copy(
                aiProvider = aiProvider,
                geminiModel = geminiModel,
                ollamaBaseUrl = ollamaBaseUrl,
                ollamaModel = ollamaModel,
            )
            val result = aiService.testConnection(candidateConfig)
            _aiTestState.value = result.fold(
                onSuccess = { AiConnectionTestState.Success(it) },
                onFailure = { err ->
                    val msg = (err as? AiProviderException)?.userMessage
                        ?: err.message
                        ?: "Tes koneksi AI gagal."
                    AiConnectionTestState.Error(msg)
                },
            )
        }
    }

    fun clearAiTestState() {
        _aiTestState.value = AiConnectionTestState.Idle
    }

    fun dismissAiDialog() {
        _aiActionState.value = AiActionUiState()
    }

    fun requestExtractTaskFromMaterial(material: MaterialEntity) {
        if (material.markdownContent.isBlank()) {
            _aiActionState.value = AiActionUiState(
                errorMessage = "Isi teks/Markdown materi ini masih kosong. Tempel ringkasan materi terlebih dahulu sebelum mengekstrak tugas.",
            )
            return
        }
        val state = uiState.value
        val courseName = material.courseId?.let { cid ->
            state.allCourses.firstOrNull { it.id == cid }?.let { "${it.shortCode} - ${it.name}" }
        }
        viewModelScope.launch {
            _aiActionState.value = AiActionUiState(
                isLoading = true,
                loadingLabel = "Mengekstrak tugas & syarat dari materi...",
            )
            val request = BuildAiPromptRequestDto(
                action = AiAction.EXTRACT_TASK,
                taskContext = courseName?.let {
                    AiTaskContextDto(
                        title = material.title,
                        courseName = it,
                        weekNumber = material.weekNumber,
                    )
                },
                materialTitle = material.title,
                materialMarkdown = material.markdownContent,
                todayIso = state.todayIso,
            )
            val outcome = aiService.runAction(state.semesterConfig, request)
            _aiActionState.value = outcome.fold(
                onSuccess = { data ->
                    val draft = data.result.taskDraft
                    if (draft == null) {
                        AiActionUiState(errorMessage = "AI tidak mengembalikan draf tugas.")
                    } else {
                        AiActionUiState(
                            pendingPreview = AiPreviewDraft.ExtractTaskFromMaterial(
                                materialId = material.id,
                                defaultCourseId = material.courseId,
                                defaultWeekNumber = material.weekNumber,
                                draft = draft,
                                truncated = data.truncated,
                                providerLabel = data.providerLabel,
                            )
                        )
                    }
                },
                onFailure = { err -> mapAiActionFailure(err) },
            )
        }
    }

    fun requestExtractCriteriaForTask(taskWithDetails: TaskWithDetails) {
        val state = uiState.value
        val combinedMaterials = buildMaterialContextForTask(taskWithDetails, state.materials, includeWeekInsights = false)
        if (taskWithDetails.task.notes.isBlank() && combinedMaterials.isNullOrBlank()) {
            _aiActionState.value = AiActionUiState(
                errorMessage = "Tambahkan catatan tugas atau lampirkan materi terlebih dahulu agar AI bisa mengekstrak syarat wajib.",
            )
            return
        }
        viewModelScope.launch {
            _aiActionState.value = AiActionUiState(
                isLoading = true,
                loadingLabel = "Mengekstrak syarat wajib tugas...",
            )
            val request = BuildAiPromptRequestDto(
                action = AiAction.EXTRACT_TASK,
                taskContext = buildTaskContextDto(taskWithDetails),
                materialTitle = taskWithDetails.materials.firstOrNull()?.title,
                materialMarkdown = combinedMaterials,
                todayIso = state.todayIso,
            )
            val outcome = aiService.runAction(state.semesterConfig, request)
            _aiActionState.value = outcome.fold(
                onSuccess = { data ->
                    val draft = data.result.taskDraft
                    if (draft == null || draft.criteria.isEmpty()) {
                        AiActionUiState(errorMessage = "AI tidak menemukan daftar syarat konkret pada catatan/materi ini.")
                    } else {
                        AiActionUiState(
                            pendingPreview = AiPreviewDraft.ExtractCriteriaForTask(
                                taskId = taskWithDetails.task.id,
                                draft = draft,
                                truncated = data.truncated,
                                providerLabel = data.providerLabel,
                            )
                        )
                    }
                },
                onFailure = { err -> mapAiActionFailure(err) },
            )
        }
    }

    fun requestBreakdownStepsForTask(taskWithDetails: TaskWithDetails) {
        val state = uiState.value
        val combinedMaterials = buildMaterialContextForTask(taskWithDetails, state.materials, includeWeekInsights = true)
        viewModelScope.launch {
            _aiActionState.value = AiActionUiState(
                isLoading = true,
                loadingLabel = "Memecah tugas menjadi langkah kerja...",
            )
            val request = BuildAiPromptRequestDto(
                action = AiAction.BREAKDOWN_STEPS,
                taskContext = buildTaskContextDto(taskWithDetails),
                materialTitle = taskWithDetails.materials.firstOrNull()?.title,
                materialMarkdown = combinedMaterials,
                todayIso = state.todayIso,
            )
            val outcome = aiService.runAction(state.semesterConfig, request)
            _aiActionState.value = outcome.fold(
                onSuccess = { data ->
                    val draft = data.result.breakdownDraft
                    if (draft == null || draft.steps.isEmpty()) {
                        AiActionUiState(errorMessage = "AI tidak mengembalikan daftar langkah kerja.")
                    } else {
                        AiActionUiState(
                            pendingPreview = AiPreviewDraft.BreakdownStepsForTask(
                                taskId = taskWithDetails.task.id,
                                draft = draft,
                                truncated = data.truncated,
                                providerLabel = data.providerLabel,
                            )
                        )
                    }
                },
                onFailure = { err -> mapAiActionFailure(err) },
            )
        }
    }

    fun requestStartGuideForTask(taskWithDetails: TaskWithDetails) {
        val state = uiState.value
        val combinedMaterials = buildMaterialContextForTask(taskWithDetails, state.materials, includeWeekInsights = true)
        viewModelScope.launch {
            _aiActionState.value = AiActionUiState(
                isLoading = true,
                loadingLabel = "Menyusun panduan Mulai dari Mana...",
            )
            val request = BuildAiPromptRequestDto(
                action = AiAction.START_GUIDE,
                taskContext = buildTaskContextDto(taskWithDetails),
                materialTitle = taskWithDetails.materials.firstOrNull()?.title,
                materialMarkdown = combinedMaterials,
                todayIso = state.todayIso,
            )
            val outcome = aiService.runAction(state.semesterConfig, request)
            _aiActionState.value = outcome.fold(
                onSuccess = { data ->
                    val draft = data.result.startGuideDraft
                    if (draft == null) {
                        AiActionUiState(errorMessage = "AI tidak mengembalikan panduan pengerjaan.")
                    } else {
                        AiActionUiState(
                            pendingPreview = AiPreviewDraft.StartGuideForTask(
                                taskId = taskWithDetails.task.id,
                                draft = draft,
                                truncated = data.truncated,
                                providerLabel = data.providerLabel,
                            )
                        )
                    }
                },
                onFailure = { err -> mapAiActionFailure(err) },
            )
        }
    }

    fun applyExtractedTaskFromMaterial(
        materialId: Long,
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        deadlineIso: String?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
        selectedCriteria: List<String>,
        onCreated: (Long) -> Unit = {},
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val id = repository.createTaskFromAiDraft(
                title = title,
                notes = notes,
                courseId = courseId,
                weekNumber = weekNumber,
                assignedDate = DateFormatters.todayIso(),
                deadlineEpochMs = DateFormatters.isoDateToEndOfDayEpochMs(deadlineIso),
                workMode = workMode,
                groupName = groupName,
                taskType = taskType,
                criteria = selectedCriteria,
                sourceMaterialId = materialId,
            )
            _aiActionState.value = AiActionUiState()
            onCreated(id)
        }
    }

    fun applyAiChecklistItems(
        taskId: Long,
        selectedItems: List<String>,
        source: ChecklistSource,
        suggestedDeadlineIso: String? = null,
    ) {
        viewModelScope.launch {
            if (selectedItems.isNotEmpty()) {
                repository.addChecklistItems(taskId, selectedItems, source)
            }
            if (!suggestedDeadlineIso.isNullOrBlank() && DateFormatters.isValidIsoDate(suggestedDeadlineIso)) {
                val existing = uiState.value.tasks.firstOrNull { it.task.id == taskId }?.task
                if (existing != null && existing.deadlineEpochMs == null) {
                    repository.updateTask(
                        existing.copy(
                            deadlineEpochMs = DateFormatters.isoDateToEndOfDayEpochMs(suggestedDeadlineIso),
                        )
                    )
                }
            }
            _aiActionState.value = AiActionUiState()
        }
    }

    fun appendStartGuideToTaskNotes(taskId: Long, guideText: String) {
        if (guideText.isBlank()) {
            _aiActionState.value = AiActionUiState()
            return
        }
        viewModelScope.launch {
            val existing = uiState.value.tasks.firstOrNull { it.task.id == taskId }?.task
            if (existing != null) {
                val mergedNotes = if (existing.notes.isBlank()) {
                    guideText.trim()
                } else {
                    "${existing.notes.trim()}\n\n$guideText"
                }
                repository.updateTask(existing.copy(notes = mergedNotes))
            }
            _aiActionState.value = AiActionUiState()
        }
    }

    private fun mapAiActionFailure(err: Throwable): AiActionUiState {
        val aiErr = err as? AiProviderException
        return AiActionUiState(
            errorMessage = aiErr?.userMessage ?: err.message ?: "Gagal menjalankan aksi AI.",
            errorIsConfigIssue = aiErr?.isConfigIssue ?: false,
        )
    }

    private fun buildTaskContextDto(taskWithDetails: TaskWithDetails): AiTaskContextDto {
        val t = taskWithDetails.task
        val courseLabel = taskWithDetails.course?.let { "${it.shortCode} - ${it.name}" }
        return AiTaskContextDto(
            title = t.title,
            notes = t.notes,
            courseName = courseLabel,
            weekNumber = t.weekNumber,
            workMode = t.workMode,
            groupName = t.groupName,
            taskType = t.taskType,
            deadlineIso = DateFormatters.epochMsToIsoDate(t.deadlineEpochMs).takeIf { it.isNotBlank() },
            existingChecklist = taskWithDetails.sortedChecklist.map { it.text },
        )
    }

    private fun buildMaterialContextForTask(
        taskWithDetails: TaskWithDetails,
        allMaterials: List<MaterialEntity>,
        includeWeekInsights: Boolean,
    ): String? {
        val linkedIds = taskWithDetails.materials.map { it.id }.toSet()
        val sections = mutableListOf<String>()

        taskWithDetails.materials
            .filter { it.markdownContent.isNotBlank() }
            .forEach { mat ->
                sections.add("### ${mat.title}\n${mat.markdownContent.trim()}")
            }

        if (includeWeekInsights) {
            val weekMaterials = allMaterials.filter { mat ->
                mat.id !in linkedIds &&
                    mat.weekNumber == taskWithDetails.task.weekNumber &&
                    mat.markdownContent.isNotBlank() &&
                    (mat.kind == MaterialKind.LECTURER_INSIGHT ||
                        (taskWithDetails.task.courseId != null && mat.courseId == taskWithDetails.task.courseId))
            }
            weekMaterials.take(3).forEach { mat ->
                sections.add("### ${mat.title} (Minggu ${mat.weekNumber})\n${mat.markdownContent.trim()}")
            }
        }

        return sections.joinToString("\n\n").takeIf { it.isNotBlank() }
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
        fun factory(
            repository: AssignmentRepository,
            secureKeyStore: SecureKeyStore,
            aiService: AiAssistantService,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(repository, secureKeyStore, aiService) as T
                }
            }
    }
}
