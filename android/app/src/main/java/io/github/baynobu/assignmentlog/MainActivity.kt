package io.github.baynobu.assignmentlog

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.notifications.NotificationHelper
import io.github.baynobu.assignmentlog.ui.AppTab
import io.github.baynobu.assignmentlog.ui.MainViewModel
import io.github.baynobu.assignmentlog.ui.components.AiActionHostDialog
import io.github.baynobu.assignmentlog.ui.components.QuickAddSheet
import io.github.baynobu.assignmentlog.ui.screens.GroupPblScreen
import io.github.baynobu.assignmentlog.ui.screens.LogScreen
import io.github.baynobu.assignmentlog.ui.screens.MaterialViewerScreen
import io.github.baynobu.assignmentlog.ui.screens.MaterialsScreen
import io.github.baynobu.assignmentlog.ui.screens.SettingsScreen
import io.github.baynobu.assignmentlog.ui.screens.TaskDetailScreen
import io.github.baynobu.assignmentlog.ui.screens.WeekTimelineScreen
import io.github.baynobu.assignmentlog.ui.theme.AssignmentLogTheme

class MainActivity : ComponentActivity() {
    private val pendingOpenTaskId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeTaskIntent(intent)

        val app = application as AssignmentLogApp
        setContent {
            AssignmentLogTheme {
                val vm: MainViewModel = viewModel(
                    factory = MainViewModel.factory(
                        repository = app.repository,
                        secureKeyStore = app.secureKeyStore,
                        aiService = app.aiAssistantService,
                    ),
                )
                AssignmentLogRoot(
                    viewModel = vm,
                    externalOpenTaskId = pendingOpenTaskId.value,
                    onConsumeExternalTaskId = { pendingOpenTaskId.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeTaskIntent(intent)
    }

    private fun consumeTaskIntent(intent: Intent?) {
        val id = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_TASK_ID, -1L) ?: -1L
        if (id > 0L) {
            pendingOpenTaskId.value = id
        }
    }
}

@Composable
private fun AssignmentLogRoot(
    viewModel: MainViewModel,
    externalOpenTaskId: Long?,
    onConsumeExternalTaskId: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val aiActionState by viewModel.aiActionState.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(AppTab.LOG) }
    var selectedTaskId by remember { mutableStateOf<Long?>(null) }
    var selectedMaterialId by remember { mutableStateOf<Long?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var quickAddMode by remember { mutableStateOf<WorkMode?>(null) }

    LaunchedEffect(externalOpenTaskId) {
        if (externalOpenTaskId != null) {
            selectedTaskId = externalOpenTaskId
            selectedMaterialId = null
            showSettings = false
            onConsumeExternalTaskId()
        }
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
            onSaveSemester = viewModel::updateSemesterConfig,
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    quickAddMode = if (activeTab == AppTab.GROUP) {
                        WorkMode.GROUP_PBL
                    } else {
                        WorkMode.INDIVIDUAL
                    }
                },
            ) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = "Tambah tugas cepat")
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = activeTab == AppTab.LOG,
                    onClick = { activeTab = AppTab.LOG },
                    icon = { Icon(Icons.Outlined.Checklist, contentDescription = null) },
                    label = { Text("Log") },
                )
                NavigationBarItem(
                    selected = activeTab == AppTab.WEEK,
                    onClick = { activeTab = AppTab.WEEK },
                    icon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                    label = { Text("Minggu") },
                )
                NavigationBarItem(
                    selected = activeTab == AppTab.GROUP,
                    onClick = { activeTab = AppTab.GROUP },
                    icon = { Icon(Icons.Outlined.Group, contentDescription = null) },
                    label = { Text("Kelompok") },
                )
                NavigationBarItem(
                    selected = activeTab == AppTab.MATERIALS,
                    onClick = { activeTab = AppTab.MATERIALS },
                    icon = { Icon(Icons.Outlined.FolderCopy, contentDescription = null) },
                    label = { Text("Materi") },
                )
            }
        },
    ) { innerPadding ->
        when (activeTab) {
            AppTab.LOG -> LogScreen(
                state = state,
                onSelectFilter = viewModel::setFilter,
                onToggleTaskDone = viewModel::toggleTaskDone,
                onOpenTaskDetail = { selectedTaskId = it },
                onOpenSettings = { showSettings = true },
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
                modifier = Modifier.padding(innerPadding),
            )

            AppTab.GROUP -> GroupPblScreen(
                state = state,
                onToggleTaskDone = viewModel::toggleTaskDone,
                onOpenTaskDetail = { selectedTaskId = it },
                onQuickAddGroupTask = { quickAddMode = WorkMode.GROUP_PBL },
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
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

    val openQuickAddMode = quickAddMode
    if (openQuickAddMode != null) {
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
