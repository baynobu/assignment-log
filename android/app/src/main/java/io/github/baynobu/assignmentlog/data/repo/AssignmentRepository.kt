package io.github.baynobu.assignmentlog.data.repo

import io.github.baynobu.assignmentlog.ai.AiProviderId
import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode
import io.github.baynobu.assignmentlog.data.db.AssignmentDatabase
import io.github.baynobu.assignmentlog.data.db.CourseEntity
import io.github.baynobu.assignmentlog.data.db.MaterialEntity
import io.github.baynobu.assignmentlog.data.db.MilestoneEntity
import io.github.baynobu.assignmentlog.data.db.TaskChecklistItemEntity
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import io.github.baynobu.assignmentlog.data.db.TaskMaterialCrossRef
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.data.prefs.SemesterPreferencesRepository
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import kotlinx.coroutines.flow.Flow

class AssignmentRepository(
    private val db: AssignmentDatabase,
    private val prefs: SemesterPreferencesRepository,
    private val onRemindersInvalidated: suspend () -> Unit = {},
) {
    val semesterConfig: Flow<SemesterConfig> = prefs.semesterConfig
    val activeCourses: Flow<List<CourseEntity>> = db.courseDao().observeActiveCourses()
    val allCourses: Flow<List<CourseEntity>> = db.courseDao().observeAllCourses()
    val allTasks: Flow<List<TaskWithDetails>> = db.taskDao().observeAllTasksWithDetails()
    val milestones: Flow<List<MilestoneEntity>> = db.milestoneDao().observeMilestones()
    val allMaterials: Flow<List<MaterialEntity>> = db.materialDao().observeAllMaterials()

    fun observeTask(taskId: Long): Flow<TaskWithDetails?> =
        db.taskDao().observeTaskWithDetailsById(taskId)

    suspend fun ensureDefaultMilestonesSeeded() {
        if (db.milestoneDao().countMilestones() == 0) {
            db.milestoneDao().insertAll(AssignmentDatabase.DEFAULT_MILESTONES)
        }
    }

    suspend fun updateSemesterConfig(
        semesterLabel: String,
        semesterStartIso: String,
        totalWeeks: Int,
    ) {
        prefs.updateSemesterConfig(semesterLabel, semesterStartIso, totalWeeks)
        onRemindersInvalidated()
    }

    suspend fun updateNotificationSettings(
        digestEnabled: Boolean,
        digestHour: Int,
        digestMinute: Int,
        unscheduledReminderEnabled: Boolean,
        weeklyUnscheduledDay: Int,
    ) {
        prefs.updateNotificationSettings(
            digestEnabled = digestEnabled,
            digestHour = digestHour,
            digestMinute = digestMinute,
            unscheduledReminderEnabled = unscheduledReminderEnabled,
            weeklyUnscheduledDay = weeklyUnscheduledDay,
        )
        onRemindersInvalidated()
    }

    suspend fun rescheduleReminders() {
        onRemindersInvalidated()
    }

    suspend fun updateAiConfig(
        aiProvider: AiProviderId,
        geminiModel: String,
        ollamaBaseUrl: String,
        ollamaModel: String,
    ) {
        prefs.updateAiConfig(
            aiProvider = aiProvider,
            geminiModel = geminiModel,
            ollamaBaseUrl = ollamaBaseUrl,
            ollamaModel = ollamaModel,
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        prefs.updateThemeMode(mode)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        prefs.setOnboardingCompleted(completed)
    }

    suspend fun setBentoExpanded(expanded: Boolean) {
        prefs.setBentoExpanded(expanded)
    }

    suspend fun saveCourse(
        id: Long = 0,
        name: String,
        shortCode: String,
        colorHex: String,
        isArchived: Boolean = false,
    ): Long {
        val cleanName = name.trim()
        val cleanCode = shortCode.trim().uppercase()
        require(cleanName.isNotEmpty()) { "Nama mata kuliah tidak boleh kosong" }
        require(cleanCode.isNotEmpty()) { "Kode singkat mata kuliah tidak boleh kosong" }
        return db.courseDao().upsertCourse(
            CourseEntity(
                id = id,
                name = cleanName,
                shortCode = cleanCode,
                colorHex = colorHex,
                isArchived = isArchived,
            )
        )
    }

    suspend fun setCourseArchived(courseId: Long, archived: Boolean) {
        db.courseDao().setArchived(courseId, archived)
    }

    suspend fun saveMilestone(
        id: Long = 0,
        weekNumber: Int,
        label: String,
        kind: MilestoneKind,
    ): Long {
        val cleanLabel = label.trim()
        require(cleanLabel.isNotEmpty()) { "Label milestone tidak boleh kosong" }
        return db.milestoneDao().upsertMilestone(
            MilestoneEntity(
                id = id,
                weekNumber = weekNumber.coerceIn(1, 52),
                label = cleanLabel,
                kind = kind,
            )
        )
    }

    suspend fun deleteMilestone(milestoneId: Long) {
        db.milestoneDao().deleteMilestone(milestoneId)
    }

    suspend fun createTask(
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        assignedDate: String,
        deadlineEpochMs: Long?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
    ): Long {
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Judul tugas tidak boleh kosong" }
        val id = db.taskDao().insertTask(
            TaskEntity(
                title = cleanTitle,
                notes = notes.trim(),
                courseId = courseId,
                weekNumber = weekNumber.coerceIn(1, 52),
                assignedDate = assignedDate,
                deadlineEpochMs = deadlineEpochMs,
                workMode = workMode,
                groupName = groupName?.trim()?.takeIf { it.isNotEmpty() && workMode == WorkMode.GROUP_PBL },
                taskType = taskType,
                isDone = false,
                completedAtEpochMs = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
        )
        onRemindersInvalidated()
        return id
    }

    suspend fun updateTask(task: TaskEntity) {
        db.taskDao().updateTask(
            task.copy(
                title = task.title.trim(),
                notes = task.notes.trim(),
                groupName = task.groupName?.trim()?.takeIf { it.isNotEmpty() && task.workMode == WorkMode.GROUP_PBL },
                updatedAtEpochMs = System.currentTimeMillis(),
            )
        )
        onRemindersInvalidated()
    }

    suspend fun toggleTaskDone(taskId: Long, isDone: Boolean) {
        val now = System.currentTimeMillis()
        db.taskDao().toggleTaskDone(
            taskId = taskId,
            isDone = isDone,
            completedAtEpochMs = if (isDone) now else null,
            updatedAtEpochMs = now,
        )
        onRemindersInvalidated()
    }

    suspend fun deleteTask(taskId: Long) {
        db.taskDao().deleteTask(taskId)
        onRemindersInvalidated()
    }

    suspend fun addChecklistItem(
        taskId: Long,
        text: String,
        source: ChecklistSource = ChecklistSource.MANUAL,
    ): Long {
        val cleanText = text.trim()
        require(cleanText.isNotEmpty()) { "Isi checklist tidak boleh kosong" }
        val nextIndex = db.checklistDao().nextOrderIndex(taskId)
        return db.checklistDao().insertItem(
            TaskChecklistItemEntity(
                taskId = taskId,
                text = cleanText,
                source = source,
                isDone = false,
                orderIndex = nextIndex,
            )
        )
    }

    suspend fun addChecklistItems(
        taskId: Long,
        items: List<String>,
        source: ChecklistSource,
    ) {
        var nextIndex = db.checklistDao().nextOrderIndex(taskId)
        items.forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotEmpty()) {
                db.checklistDao().insertItem(
                    TaskChecklistItemEntity(
                        taskId = taskId,
                        text = clean,
                        source = source,
                        isDone = false,
                        orderIndex = nextIndex,
                    )
                )
                nextIndex += 1
            }
        }
    }

    suspend fun createTaskFromAiDraft(
        title: String,
        notes: String,
        courseId: Long?,
        weekNumber: Int,
        assignedDate: String,
        deadlineEpochMs: Long?,
        workMode: WorkMode,
        groupName: String?,
        taskType: TaskType,
        criteria: List<String>,
        sourceMaterialId: Long?,
    ): Long {
        val taskId = createTask(
            title = title,
            notes = notes,
            courseId = courseId,
            weekNumber = weekNumber,
            assignedDate = assignedDate,
            deadlineEpochMs = deadlineEpochMs,
            workMode = workMode,
            groupName = groupName,
            taskType = taskType,
        )
        if (sourceMaterialId != null) {
            db.materialDao().linkTaskMaterial(TaskMaterialCrossRef(taskId, sourceMaterialId))
        }
        if (criteria.isNotEmpty()) {
            addChecklistItems(taskId, criteria, ChecklistSource.AI_CRITERIA)
        }
        return taskId
    }

    suspend fun toggleChecklistItem(itemId: Long, isDone: Boolean) {
        db.checklistDao().toggleItemDone(itemId, isDone)
    }

    suspend fun deleteChecklistItem(itemId: Long) {
        db.checklistDao().deleteItem(itemId)
    }

    suspend fun saveMaterial(
        title: String,
        courseId: Long?,
        weekNumber: Int,
        kind: MaterialKind,
        sourceUrl: String? = null,
        localFilePath: String? = null,
        markdownContent: String = "",
        linkToTaskId: Long? = null,
    ): Long {
        val cleanTitle = title.trim().ifEmpty {
            when (kind) {
                MaterialKind.PDF -> "Dokumen PDF Minggu $weekNumber"
                MaterialKind.WEB_URL -> "Modul Web Minggu $weekNumber"
                MaterialKind.LECTURER_INSIGHT -> "Catatan Dosen Minggu $weekNumber"
                MaterialKind.RAW_TEXT -> "Catatan Materi Minggu $weekNumber"
            }
        }
        val materialId = db.materialDao().insertMaterial(
            MaterialEntity(
                title = cleanTitle,
                courseId = courseId,
                weekNumber = weekNumber.coerceIn(1, 52),
                kind = kind,
                sourceUrl = sourceUrl?.trim()?.takeIf { it.isNotEmpty() },
                localFilePath = localFilePath?.trim()?.takeIf { it.isNotEmpty() },
                markdownContent = markdownContent.trim(),
                createdAtEpochMs = System.currentTimeMillis(),
            )
        )
        if (linkToTaskId != null) {
            db.materialDao().linkTaskMaterial(TaskMaterialCrossRef(linkToTaskId, materialId))
        }
        return materialId
    }

    suspend fun updateMaterial(material: MaterialEntity) {
        db.materialDao().updateMaterial(
            material.copy(
                title = material.title.trim().ifEmpty { material.title },
                markdownContent = material.markdownContent.trim(),
            )
        )
    }

    suspend fun linkTaskMaterial(taskId: Long, materialId: Long) {
        db.materialDao().linkTaskMaterial(TaskMaterialCrossRef(taskId, materialId))
    }

    suspend fun unlinkTaskMaterial(taskId: Long, materialId: Long) {
        db.materialDao().unlinkTaskMaterial(taskId, materialId)
    }

    suspend fun getMaterialById(materialId: Long): MaterialEntity? =
        db.materialDao().getMaterialById(materialId)

    suspend fun addLecturerInsight(
        title: String,
        content: String,
        weekNumber: Int,
        courseId: Long?,
    ): Long = saveMaterial(
        title = title.trim().ifEmpty { "Catatan Dosen Minggu $weekNumber" },
        courseId = courseId,
        weekNumber = weekNumber,
        kind = MaterialKind.LECTURER_INSIGHT,
        markdownContent = content,
    )

    suspend fun deleteMaterial(materialId: Long): MaterialEntity? {
        val existing = db.materialDao().getMaterialById(materialId)
        db.materialDao().deleteMaterial(materialId)
        return existing
    }
}
