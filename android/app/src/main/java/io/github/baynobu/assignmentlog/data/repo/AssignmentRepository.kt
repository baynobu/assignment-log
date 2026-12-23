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
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import io.github.baynobu.assignmentlog.data.db.SemesterSummaryRow
import io.github.baynobu.assignmentlog.data.db.TaskChecklistItemEntity
import io.github.baynobu.assignmentlog.data.db.TaskEntity
import io.github.baynobu.assignmentlog.data.db.TaskMaterialCrossRef
import io.github.baynobu.assignmentlog.data.db.TaskWithDetails
import io.github.baynobu.assignmentlog.data.prefs.LegacySemesterPrefs
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.data.prefs.SemesterPreferencesRepository
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import io.github.baynobu.assignmentlog.pdf.PdfStorageAndExtractor
import io.github.baynobu.assignmentlog.ui.util.DateFormatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun mergeLegacyPrefsIntoInitialSemester(
    initialSemester: SemesterEntity,
    legacy: LegacySemesterPrefs,
): SemesterEntity? {
    if (legacy.alreadyMigrated) return null
    val cleanLabel = legacy.label?.trim()?.takeIf { it.isNotEmpty() }
    val cleanStart = legacy.startIso?.trim()?.takeIf { DateFormatters.isValidIsoDate(it) }
    val cleanWeeks = legacy.totalWeeks?.takeIf { it in 1..52 }
    if (cleanLabel == null && cleanStart == null && cleanWeeks == null) return null

    val updated = initialSemester.copy(
        name = cleanLabel ?: initialSemester.name,
        startDateIso = cleanStart ?: initialSemester.startDateIso,
        totalWeeks = cleanWeeks ?: initialSemester.totalWeeks,
    )
    return if (updated != initialSemester) updated else null
}

class AssignmentRepository(
    private val db: AssignmentDatabase,
    private val prefs: SemesterPreferencesRepository,
    private val onRemindersInvalidated: suspend () -> Unit = {},
    private val onWidgetInvalidated: suspend () -> Unit = {},
) {
    private val initMutex = Mutex()

    val semesterConfig: Flow<SemesterConfig> = prefs.semesterConfig
    val allSemesterSummaries: Flow<List<SemesterSummaryRow>> =
        db.semesterDao().observeAllSemesterSummaries()
    val activeSemester: Flow<SemesterEntity?> = db.semesterDao().observeActiveSemester()

    fun observeActiveCourses(semesterId: Long): Flow<List<CourseEntity>> =
        db.courseDao().observeActiveCourses(semesterId)

    fun observeAllCourses(semesterId: Long): Flow<List<CourseEntity>> =
        db.courseDao().observeAllCourses(semesterId)

    fun observeAllTasks(semesterId: Long): Flow<List<TaskWithDetails>> =
        db.taskDao().observeAllTasksWithDetails(semesterId)

    fun observeMilestones(semesterId: Long): Flow<List<MilestoneEntity>> =
        db.milestoneDao().observeMilestones(semesterId)

    fun observeAllMaterials(semesterId: Long): Flow<List<MaterialEntity>> =
        db.materialDao().observeAllMaterials(semesterId)

    fun observeTask(taskId: Long): Flow<TaskWithDetails?> =
        db.taskDao().observeTaskWithDetailsById(taskId)

    suspend fun getActiveCoursesSnapshot(semesterId: Long): List<CourseEntity> =
        db.courseDao().getActiveCoursesSnapshot(semesterId)

    suspend fun getTaskSemesterId(taskId: Long): Long? =
        db.taskDao().getTaskSemesterId(taskId)

    suspend fun hasAnyDataAcrossAllSemesters(): Boolean {
        return db.taskDao().countAllTasks() > 0 ||
            db.courseDao().countAllCourses() > 0 ||
            db.materialDao().countAllMaterials() > 0
    }

    /**
     * Guarantees at least 1 active semester exists in Room and runs a one-time sync
     * of legacy v0.1.0 DataStore semester preferences into semesters.id = 1.
     */
    suspend fun ensureSemestersInitialized(): SemesterEntity = initMutex.withLock {
        val dao = db.semesterDao()
        var active = dao.getActiveSemesterSnapshot()

        if (active == null) {
            val all = dao.getAllSemestersSnapshot()
            if (all.isEmpty()) {
                val now = System.currentTimeMillis()
                val newId = dao.insertSemester(
                    SemesterEntity(
                        id = AssignmentDatabase.DEFAULT_SEMESTER_ID,
                        name = AssignmentDatabase.DEFAULT_SEMESTER_NAME,
                        startDateIso = AssignmentDatabase.DEFAULT_SEMESTER_START_ISO,
                        totalWeeks = AssignmentDatabase.DEFAULT_SEMESTER_TOTAL_WEEKS,
                        isActive = true,
                        isArchived = false,
                        createdAtEpochMs = now,
                    )
                )
                if (db.milestoneDao().countMilestonesForSemester(newId) == 0) {
                    db.milestoneDao().insertAll(AssignmentDatabase.defaultMilestonesForSemester(newId))
                }
                active = dao.getSemesterById(newId)
            } else {
                val fallback = all.firstOrNull { !it.isArchived } ?: all.first()
                dao.setActiveSemester(fallback.id)
                active = dao.getSemesterById(fallback.id)
            }
        }

        val resolvedActive = active ?: SemesterEntity(
            id = AssignmentDatabase.DEFAULT_SEMESTER_ID,
            name = AssignmentDatabase.DEFAULT_SEMESTER_NAME,
            startDateIso = AssignmentDatabase.DEFAULT_SEMESTER_START_ISO,
            totalWeeks = AssignmentDatabase.DEFAULT_SEMESTER_TOTAL_WEEKS,
            isActive = true,
            isArchived = false,
            createdAtEpochMs = System.currentTimeMillis(),
        )

        val legacy = prefs.readLegacySemesterPrefs()
        if (!legacy.alreadyMigrated) {
            val initialRow = dao.getSemesterById(AssignmentDatabase.DEFAULT_SEMESTER_ID) ?: resolvedActive
            val merged = mergeLegacyPrefsIntoInitialSemester(initialRow, legacy)
            if (merged != null) {
                dao.updateSemester(merged)
            }
            prefs.markLegacySemesterMigrated()
            return@withLock dao.getActiveSemesterSnapshot() ?: merged ?: resolvedActive
        }

        resolvedActive
    }

    suspend fun getActiveSemesterSnapshot(): SemesterEntity {
        return db.semesterDao().getActiveSemesterSnapshot() ?: ensureSemestersInitialized()
    }

    suspend fun createSemester(
        name: String,
        startDateIso: String,
        totalWeeks: Int,
        setActive: Boolean = true,
        archivePreviousActive: Boolean = true,
        seedDefaultMilestones: Boolean = true,
    ): Long {
        val cleanName = name.trim()
        val cleanStart = startDateIso.trim()
        require(cleanName.isNotEmpty()) { "Nama semester tidak boleh kosong" }
        require(DateFormatters.isValidIsoDate(cleanStart)) { "Tanggal mulai semester tidak valid" }
        val now = System.currentTimeMillis()
        val clampedWeeks = totalWeeks.coerceIn(1, 52)
        val newId = db.semesterDao().createSemesterAndOptionallyActivate(
            semester = SemesterEntity(
                name = cleanName,
                startDateIso = cleanStart,
                totalWeeks = clampedWeeks,
                isActive = setActive,
                isArchived = false,
                createdAtEpochMs = now,
                archivedAtEpochMs = null,
            ),
            archivePreviousActive = archivePreviousActive,
            nowEpochMs = now,
        )
        if (seedDefaultMilestones) {
            val milestones = AssignmentDatabase.defaultMilestonesForSemester(newId)
                .filter { it.weekNumber <= clampedWeeks }
            if (milestones.isNotEmpty()) {
                db.milestoneDao().insertAll(milestones)
            }
        }
        if (setActive) {
            onRemindersInvalidated()
            onWidgetInvalidated()
        }
        return newId
    }

    suspend fun updateSemester(semester: SemesterEntity) {
        val cleanName = semester.name.trim()
        val cleanStart = semester.startDateIso.trim()
        require(cleanName.isNotEmpty()) { "Nama semester tidak boleh kosong" }
        require(DateFormatters.isValidIsoDate(cleanStart)) { "Tanggal mulai semester tidak valid" }
        db.semesterDao().updateSemester(
            semester.copy(
                name = cleanName,
                startDateIso = cleanStart,
                totalWeeks = semester.totalWeeks.coerceIn(1, 52),
            )
        )
        if (semester.isActive) {
            onRemindersInvalidated()
            onWidgetInvalidated()
        }
    }

    suspend fun setActiveSemester(semesterId: Long): Boolean {
        val changed = db.semesterDao().setActiveSemester(semesterId)
        if (changed) {
            onRemindersInvalidated()
            onWidgetInvalidated()
        }
        return changed
    }

    suspend fun archiveSemester(semesterId: Long): Boolean {
        val archived = db.semesterDao().archiveSemesterSafely(
            semesterId = semesterId,
            nowEpochMs = System.currentTimeMillis(),
        )
        if (archived) {
            onRemindersInvalidated()
            onWidgetInvalidated()
        }
        return archived
    }

    suspend fun deleteSemester(semesterId: Long): Boolean {
        val pdfPaths = db.materialDao().getPdfPathsForSemester(semesterId)
        val deleted = db.semesterDao().deleteSemesterSafely(semesterId)
        if (deleted) {
            pdfPaths.forEach { path ->
                PdfStorageAndExtractor.deleteLocalPdfIfExists(path)
            }
            onRemindersInvalidated()
            onWidgetInvalidated()
        }
        return deleted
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
        semesterId: Long,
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
        val savedId = db.courseDao().upsertCourse(
            CourseEntity(
                id = id,
                semesterId = semesterId,
                name = cleanName,
                shortCode = cleanCode,
                colorHex = colorHex,
                isArchived = isArchived,
            )
        )
        onWidgetInvalidated()
        return savedId
    }

    suspend fun setCourseArchived(courseId: Long, archived: Boolean) {
        db.courseDao().setArchived(courseId, archived)
        onWidgetInvalidated()
    }

    suspend fun saveMilestone(
        semesterId: Long,
        id: Long = 0,
        weekNumber: Int,
        label: String,
        kind: MilestoneKind,
    ): Long {
        val cleanLabel = label.trim()
        require(cleanLabel.isNotEmpty()) { "Label milestone tidak boleh kosong" }
        val savedId = db.milestoneDao().upsertMilestone(
            MilestoneEntity(
                id = id,
                semesterId = semesterId,
                weekNumber = weekNumber.coerceIn(1, 52),
                label = cleanLabel,
                kind = kind,
            )
        )
        onWidgetInvalidated()
        return savedId
    }

    suspend fun deleteMilestone(milestoneId: Long) {
        db.milestoneDao().deleteMilestone(milestoneId)
        onWidgetInvalidated()
    }

    suspend fun createTask(
        semesterId: Long,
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
                semesterId = semesterId,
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
        onWidgetInvalidated()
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
        onWidgetInvalidated()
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
        onWidgetInvalidated()
    }

    suspend fun deleteTask(taskId: Long) {
        db.taskDao().deleteTask(taskId)
        onRemindersInvalidated()
        onWidgetInvalidated()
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
        semesterId: Long,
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
            semesterId = semesterId,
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
        semesterId: Long,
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
                semesterId = semesterId,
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
        semesterId: Long,
        title: String,
        content: String,
        weekNumber: Int,
        courseId: Long?,
    ): Long = saveMaterial(
        semesterId = semesterId,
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
