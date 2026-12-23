package io.github.baynobu.assignmentlog

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.notifications.NotificationHelper
import io.github.baynobu.assignmentlog.ui.AppTab
import io.github.baynobu.assignmentlog.ui.AppUiState
import io.github.baynobu.assignmentlog.ui.MainViewModel
import io.github.baynobu.assignmentlog.ui.components.AiActionHostDialog
import io.github.baynobu.assignmentlog.ui.components.AppBottomNavBar
import io.github.baynobu.assignmentlog.ui.components.CreateSemesterDialog
import io.github.baynobu.assignmentlog.ui.components.QuickAddSheet
import io.github.baynobu.assignmentlog.ui.components.SemesterSwitcherSheet
import io.github.baynobu.assignmentlog.ui.components.suggestNextSemesterName
import io.github.baynobu.assignmentlog.ui.screens.GroupPblScreen
import io.github.baynobu.assignmentlog.ui.screens.LogScreen
import io.github.baynobu.assignmentlog.ui.screens.MaterialViewerScreen
import io.github.baynobu.assignmentlog.ui.screens.MaterialsScreen
import io.github.baynobu.assignmentlog.ui.screens.OnboardingScreen
import io.github.baynobu.assignmentlog.ui.screens.SettingsScreen
import io.github.baynobu.assignmentlog.ui.screens.TaskDetailScreen
import io.github.baynobu.assignmentlog.ui.screens.WeekTimelineScreen
import io.github.baynobu.assignmentlog.ui.theme.AssignmentLogTheme
import io.github.baynobu.assignmentlog.ui.theme.resolveIsDarkTheme

class MainActivity : ComponentActivity() {
    private val pendingOpenTaskId = mutableStateOf<Long?>(null)
    private val pendingOpenQuickAdd = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeLaunchIntent(intent)

        val app = application as AssignmentLogApp
        setContent {
            val vm: MainViewModel = viewModel(
                factory = MainViewModel.factory(
                    repository = app.repository,
                    secureKeyStore = app.secureKeyStore,
                    aiService = app.aiAssistantService,
                ),
            )
            val state by vm.uiState.collectAsStateWithLifecycle()
            val isDark = resolveIsDarkTheme(state.semesterConfig.themeMode)

            AssignmentLogTheme(darkTheme = isDark) {
                AssignmentLogRoot(
                    viewModel = vm,
                    state = state,
                    isDarkTheme = isDark,
                    externalOpenTaskId = pendingOpenTaskId.value,
                    onConsumeExternalTaskId = { pendingOpenTaskId.value = null },
                    externalOpenQuickAdd = pendingOpenQuickAdd.value,
                    onConsumeExternalQuickAdd = { pendingOpenQuickAdd.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLaunchIntent(intent)
    }

    private fun consumeLaunchIntent(intent: Intent?) {
        val id = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_TASK_ID, -1L) ?: -1L
        if (id > 0L) {
            pendingOpenTaskId.value = id
            pendingOpenQuickAdd.value = false
            return
        }
        val openQuickAdd = intent?.getBooleanExtra(EXTRA_OPEN_QUICK_ADD, false) == true
        if (openQuickAdd) {
            pendingOpenQuickAdd.value = true
        }
    }

    companion object {
        const val EXTRA_OPEN_QUICK_ADD =
            "io.github.baynobu.assignmentlog.EXTRA_OPEN_QUICK_ADD"
    }
}

@Composable
private fun AssignmentLogRoot(
    viewModel: MainViewModel,
    state: AppUiState,
    isDarkTheme: Boolean,
    externalOpenTaskId: Long?,
    onConsumeExternalTaskId: () -> Unit,
    externalOpenQuickAdd: Boolean,
    onConsumeExternalQuickAdd: () -> Unit,
) {
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val aiActionState by viewModel.aiActionState.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(AppTab.LOG) }
    var selectedTaskId by remember { mutableStateOf<Long?>(null) }
    var selectedMaterialId by remember { mutableStateOf<Long?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showSemesterSwitcher by remember { mutableStateOf(false) }
    var showCreateSemesterDialog by remember { mutableStateOf(false) }
    var quickAddMode by remember { mutableStateOf<WorkMode?>(null) }

    LaunchedEffect(externalOpenTaskId, state.isLoaded) {
        if (externalOpenTaskId != null && state.isLoaded) {
            if (state.isManualOnboardingPreview) {
                viewModel.dismissManualOnboarding()
            }
            viewModel.focusSemesterForTask(externalOpenTaskId)
            selectedTaskId = externalOpenTaskId
            selectedMaterialId = null
            showSettings = false
            showSemesterSwitcher = false
            showCreateSemesterDialog = false
            quickAddMode = null
            onConsumeExternalTaskId()
        }
    }

    LaunchedEffect(externalOpenQuickAdd, state.isLoaded, state.shouldShowOnboarding, state.isManualOnboardingPreview) {
        if (externalOpenQuickAdd && state.isLoaded && (!state.shouldShowOnboarding || state.isManualOnboardingPreview)) {
            if (state.isManualOnboardingPreview) {
                viewModel.dismissManualOnboarding()
            }
            viewModel.returnToActiveSemester()
            activeTab = AppTab.LOG
            selectedTaskId = null
            selectedMaterialId = null
            showSettings = false
            showSemesterSwitcher = false
            showCreateSemesterDialog = false
            quickAddMode = WorkMode.INDIVIDUAL
            onConsumeExternalQuickAdd()
        }
    }

    // Prevent onboarding flash before local DataStore + Room emit first snapshot
    if (!state.isLoaded) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {}
        return
    }

    if (state.shouldShowOnboarding) {
        if (state.isManualOnboardingPreview) {
            BackHandler { viewModel.dismissManualOnboarding() }
        }
        OnboardingScreen(
            initialSemesterLabel = state.activeSemester?.name ?: state.semesterConfig.semesterLabel,
            initialSemesterStartIso = state.activeSemester?.startDateIso ?: state.semesterConfig.semesterStartIso,
            initialTotalWeeks = state.activeSemester?.totalWeeks ?: state.semesterConfig.totalWeeks,
            currentThemeMode = state.semesterConfig.themeMode,
            isManualPreview = state.isManualOnboardingPreview,
            onSelectThemeMode = viewModel::updateThemeMode,
            onSkip = {
                if (state.isManualOnboardingPreview) {
                    viewModel.dismissManualOnboarding()
                } else {
                    viewModel.completeOnboarding()
                }
            },
            onFinish = { label, startIso, totalWeeks ->
                viewModel.completeOnboarding(
                    semesterLabel = label,
                    semesterStartIso = startIso,
                    totalWeeks = totalWeeks,
                )
            },
        )
        return
    }

    val activeTask = selectedTaskId?.let { id ->
        state.tasks.firstOrNull { it.task.id == id }
    }
    val activeMaterial = selectedMaterialId?.let { id ->
        state.materials.firstOrNull { it.id == id }
    }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(
            state = state,
            aiTestState = aiTestState,
            onBack = { showSettings = false },
            onSelectThemeMode = viewModel::updateThemeMode,
            onToggleBentoExpanded = viewModel::setBentoExpanded,
            onReopenOnboarding = {
                showSettings = false
                viewModel.reopenOnboarding()
            },
            onCreateSemester = viewModel::createSemester,
            onUpdateSemester = viewModel::updateSemester,
            onSelectViewedSemester = { semesterId ->
                viewModel.selectViewedSemester(semesterId)
                showSettings = false
            },
            onSetActiveSemester = viewModel::setActiveSemester,
            onArchiveSemester = viewModel::archiveSemester,
            onDeleteSemester = viewModel::deleteSemester,
            onSaveNotificationSettings = viewModel::updateNotificationSettings,
            onRescheduleReminders = viewModel::rescheduleReminders,
            onSaveAiConfig = viewModel::updateAiConfig,
            onSaveGeminiApiKey = viewModel::saveGeminiApiKey,
            onClearGeminiApiKey = viewModel::clearGeminiApiKey,
            onTestAiConnection = viewModel::testAiConnection,
            onClearAiTestState = viewModel::clearAiTestState,
            onSaveCourse = viewModel::saveCourse,
            onToggleCourseArchived = viewModel::setCourseArchived,
            onSaveMilestone = viewModel::saveMilestone,
            onDeleteMilestone = viewModel::deleteMilestone,
        )
        return
    }

    if (activeMaterial != null) {
        BackHandler { selectedMaterialId = null }
        val course = activeMaterial.courseId?.let { cid ->
            state.allCourses.firstOrNull { it.id == cid }
        }
        MaterialViewerScreen(
            material = activeMaterial,
            course = course,
            tasks = state.tasks,
            isReadOnly = state.isViewingArchive,
            semesterName = state.semesterConfig.semesterLabel,
            activeSemesterName = state.activeSemester?.name,
            onReturnToActiveSemester = viewModel::returnToActiveSemester,
            onBack = { selectedMaterialId = null },
            onUpdateMaterial = viewModel::updateMaterial,
            onDeleteMaterial = viewModel::deleteMaterial,
            onLinkTask = viewModel::linkTaskMaterial,
            onUnlinkTask = viewModel::unlinkTaskMaterial,
            onExtractTaskWithAi = viewModel::requestExtractTaskFromMaterial,
        )
        AiActionHostDialog(
            actionState = aiActionState,
            courses = state.activeCourses,
            totalWeeks = state.semesterConfig.totalWeeks,
            onDismiss = viewModel::dismissAiDialog,
            onOpenSettings = {
                selectedMaterialId = null
                showSettings = true
            },
            onConfirmExtractedTask = { matId, title, notes, courseId, week, deadline, mode, group, type, criteria ->
                viewModel.applyExtractedTaskFromMaterial(
                    materialId = matId,
                    title = title,
                    notes = notes,
                    courseId = courseId,
                    weekNumber = week,
                    deadlineIso = deadline,
                    workMode = mode,
                    groupName = group,
                    taskType = type,
                    selectedCriteria = criteria,
                    onCreated = { newTaskId ->
                        selectedMaterialId = null
                        selectedTaskId = newTaskId
                    },
                )
            },
            onConfirmChecklistItems = viewModel::applyAiChecklistItems,
            onAppendStartGuideNotes = viewModel::appendStartGuideToTaskNotes,
        )
        return
    }

    if (activeTask != null) {
        BackHandler { selectedTaskId = null }
        TaskDetailScreen(
            taskWithDetails = activeTask,
            courses = state.activeCourses,
            allMaterials = state.materials,
            totalWeeks = state.semesterConfig.totalWeeks,
            activeAiProvider = state.semesterConfig.aiProvider,
            isReadOnly = state.isViewingArchive,
            semesterName = state.semesterConfig.semesterLabel,
            activeSemesterName = state.activeSemester?.name,
            onReturnToActiveSemester = viewModel::returnToActiveSemester,
            onBack = { selectedTaskId = null },
            onSaveTask = viewModel::updateTask,
            onDeleteTask = viewModel::deleteTask,
            onAddChecklistItem = viewModel::addChecklistItem,
            onToggleChecklistItem = viewModel::toggleChecklistItem,
            onDeleteChecklistItem = viewModel::deleteChecklistItem,
            onOpenMaterial = { selectedMaterialId = it },
            onLinkMaterial = viewModel::linkTaskMaterial,
            onUnlinkMaterial = viewModel::unlinkTaskMaterial,
            onAiBreakdownSteps = viewModel::requestBreakdownStepsForTask,
            onAiExtractCriteria = viewModel::requestExtractCriteriaForTask,
            onAiStartGuide = viewModel::requestStartGuideForTask,
        )
        AiActionHostDialog(
            actionState = aiActionState,
            courses = state.activeCourses,
            totalWeeks = state.semesterConfig.totalWeeks,
            onDismiss = viewModel::dismissAiDialog,
            onOpenSettings = {
                selectedTaskId = null
                showSettings = true
            },
            onConfirmExtractedTask = { matId, title, notes, courseId, week, deadline, mode, group, type, criteria ->
                viewModel.applyExtractedTaskFromMaterial(
                    materialId = matId,
                    title = title,
                    notes = notes,
                    courseId = courseId,
                    weekNumber = week,
                    deadlineIso = deadline,
                    workMode = mode,
                    groupName = group,
                    taskType = type,
                    selectedCriteria = criteria,
                )
            },
            onConfirmChecklistItems = viewModel::applyAiChecklistItems,
            onAppendStartGuideNotes = viewModel::appendStartGuideToTaskNotes,
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!state.isViewingArchive) {
                FloatingActionButton(
                    onClick = {
                        quickAddMode = if (activeTab == AppTab.GROUP) {
                            WorkMode.GROUP_PBL
                        } else {
                            WorkMode.INDIVIDUAL
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = "Tambah tugas cepat")
                }
            }
        },
        bottomBar = {
            AppBottomNavBar(
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
            )
        },
    ) { innerPadding ->
        when (activeTab) {
            AppTab.LOG -> LogScreen(
                state = state,
                onSelectFilter = viewModel::setFilter,
                onToggleBentoExpanded = viewModel::setBentoExpanded,
                onToggleQuickTheme = { viewModel.toggleQuickDarkLight(isDarkTheme) },
                onToggleTaskDone = viewModel::toggleTaskDone,
                onOpenTaskDetail = { selectedTaskId = it },
                onOpenSettings = { showSettings = true },
                onOpenSemesterSwitcher = { showSemesterSwitcher = true },
                onReturnToActiveSemester = viewModel::returnToActiveSemester,
                modifier = Modifier.padding(innerPadding),
            )

            AppTab.WEEK -> WeekTimelineScreen(
                state = state,
                onSelectWeek = viewModel::selectWeek,
                onToggleTaskDone = viewModel::toggleTaskDone,
                onOpenTaskDetail = { selectedTaskId = it },
                onOpenMaterial = { selectedMaterialId = it },
                onAddInsight = { title, content, week ->
                    viewModel.addLecturerInsight(title, content, week, courseId = null)
                },
                onOpenSemesterSwitcher = { showSemesterSwitcher = true },
                onReturnToActiveSemester = viewModel::returnToActiveSemester,
                modifier = Modifier.padding(innerPadding),
            )

            AppTab.GROUP -> GroupPblScreen(
                state = state,
                onToggleTaskDone = viewModel::toggleTaskDone,
                onOpenTaskDetail = { selectedTaskId = it },
                onQuickAddGroupTask = { quickAddMode = WorkMode.GROUP_PBL },
                onReturnToActiveSemester = viewModel::returnToActiveSemester,
                modifier = Modifier.padding(innerPadding),
            )

            AppTab.MATERIALS -> MaterialsScreen(
                state = state,
                onOpenMaterial = { selectedMaterialId = it },
                onSaveMaterial = { title, courseId, week, kind, url, localPath, md ->
                    viewModel.saveMaterial(
                        title = title,
                        courseId = courseId,
                        weekNumber = week,
                        kind = kind,
                        sourceUrl = url,
                        localFilePath = localPath,
                        markdownContent = md,
                    )
                },
                onDeleteMaterial = viewModel::deleteMaterial,
                onReturnToActiveSemester = viewModel::returnToActiveSemester,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

    if (showSemesterSwitcher) {
        SemesterSwitcherSheet(
            summaries = state.semesterSummaries,
            viewedSemesterId = state.viewedSemester?.id,
            onSelectSemester = viewModel::selectViewedSemester,
            onCreateNewSemester = { showCreateSemesterDialog = true },
            onManageInSettings = { showSettings = true },
            onDismiss = { showSemesterSwitcher = false },
        )
    }

    if (showCreateSemesterDialog) {
        CreateSemesterDialog(
            suggestedName = suggestNextSemesterName(state.semesterSummaries.map { it.semester.name }),
            onDismiss = { showCreateSemesterDialog = false },
            onCreate = { name, startIso, weeks, setActive, archivePrev, seedMilestones ->
                viewModel.createSemester(name, startIso, weeks, setActive, archivePrev, seedMilestones)
                showCreateSemesterDialog = false
            },
        )
    }

    val openQuickAddMode = quickAddMode
    if (openQuickAddMode != null && !state.isViewingArchive) {
        QuickAddSheet(
            defaultWorkMode = openQuickAddMode,
            defaultWeek = state.weekPlan?.focusWeek ?: state.selectedWeek,
            totalWeeks = state.semesterConfig.totalWeeks,
            courses = state.activeCourses,
            onPreviewParse = viewModel::previewQuickInput,
            onDismiss = { quickAddMode = null },
            onSaveTask = viewModel::createTask,
        )
    }
}
