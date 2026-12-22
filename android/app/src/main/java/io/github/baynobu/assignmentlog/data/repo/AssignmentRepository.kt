package io.github.baynobu.assignmentlog.data.repo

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
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.data.prefs.SemesterPreferencesRepository
import kotlinx.coroutines.flow.Flow

class AssignmentRepository(
    private val db: AssignmentDatabase,
    private val prefs: SemesterPreferencesRepository,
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
        return db.taskDao().insertTask(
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
    }

    suspend fun toggleTaskDone(taskId: Long, isDone: Boolean) {
        val now = System.currentTimeMillis()
        db.taskDao().toggleTaskDone(
            taskId = taskId,
            isDone = isDone,
            completedAtEpochMs = if (isDone) now else null,
            updatedAtEpochMs = now,
        )
    }

    suspend fun deleteTask(taskId: Long) {
        db.taskDao().deleteTask(taskId)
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

    suspend fun toggleChecklistItem(itemId: Long, isDone: Boolean) {
        db.checklistDao().toggleItemDone(itemId, isDone)
    }

    suspend fun deleteChecklistItem(itemId: Long) {
        db.checklistDao().deleteItem(itemId)
    }

    suspend fun addLecturerInsight(
        title: String,
        content: String,
        weekNumber: Int,
        courseId: Long?,
    ): Long {
        val cleanTitle = title.trim().ifEmpty { "Catatan Dosen Minggu $weekNumber" }
        return db.materialDao().insertMaterial(
            MaterialEntity(
                title = cleanTitle,
                courseId = courseId,
                weekNumber = weekNumber.coerceIn(1, 52),
                kind = MaterialKind.LECTURER_INSIGHT,
                markdownContent = content.trim(),
                createdAtEpochMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteMaterial(materialId: Long) {
        db.materialDao().deleteMaterial(materialId)
    }
}
