package io.github.baynobu.assignmentlog.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterDao {
    @Query(
        """
        SELECT s.*,
            (SELECT COUNT(*) FROM tasks t WHERE t.semesterId = s.id) AS totalTasks,
            (SELECT COUNT(*) FROM tasks t WHERE t.semesterId = s.id AND t.isDone = 1) AS completedTasks,
            (SELECT COUNT(*) FROM tasks t WHERE t.semesterId = s.id AND t.workMode = 'GROUP_PBL') AS groupPblTasks,
            (SELECT COUNT(*) FROM courses c WHERE c.semesterId = s.id) AS courseCount,
            (SELECT COUNT(*) FROM materials m WHERE m.semesterId = s.id) AS materialCount
        FROM semesters s
        ORDER BY s.isActive DESC, s.isArchived ASC, s.createdAtEpochMs DESC, s.id DESC
        """
    )
    fun observeAllSemesterSummaries(): Flow<List<SemesterSummaryRow>>

    @Query("SELECT * FROM semesters WHERE isActive = 1 LIMIT 1")
    fun observeActiveSemester(): Flow<SemesterEntity?>

    @Query("SELECT * FROM semesters WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveSemesterSnapshot(): SemesterEntity?

    @Query("SELECT * FROM semesters WHERE id = :semesterId LIMIT 1")
    suspend fun getSemesterById(semesterId: Long): SemesterEntity?

    @Query("SELECT * FROM semesters ORDER BY isActive DESC, isArchived ASC, createdAtEpochMs DESC, id DESC")
    suspend fun getAllSemestersSnapshot(): List<SemesterEntity>

    @Query("SELECT COUNT(*) FROM semesters")
    suspend fun countSemesters(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSemester(semester: SemesterEntity): Long

    @Update
    suspend fun updateSemester(semester: SemesterEntity)

    @Query("UPDATE semesters SET isActive = 0 WHERE isActive = 1")
    suspend fun clearActiveFlags()

    @Query("UPDATE semesters SET isActive = 1, isArchived = 0, archivedAtEpochMs = NULL WHERE id = :semesterId")
    suspend fun markSemesterActive(semesterId: Long)

    @Query("UPDATE semesters SET isActive = 0, isArchived = 1, archivedAtEpochMs = :archivedAtEpochMs WHERE id = :semesterId")
    suspend fun markSemesterArchived(semesterId: Long, archivedAtEpochMs: Long)

    @Query("DELETE FROM semesters WHERE id = :semesterId")
    suspend fun deleteSemesterById(semesterId: Long)

    @Transaction
    suspend fun setActiveSemester(semesterId: Long): Boolean {
        val target = getSemesterById(semesterId) ?: return false
        if (target.isActive && !target.isArchived) return true
        clearActiveFlags()
        markSemesterActive(semesterId)
        return true
    }

    @Transaction
    suspend fun createSemesterAndOptionallyActivate(
        semester: SemesterEntity,
        archivePreviousActive: Boolean,
        nowEpochMs: Long,
    ): Long {
        if (semester.isActive) {
            val previousActive = getActiveSemesterSnapshot()
            clearActiveFlags()
            if (archivePreviousActive && previousActive != null) {
                markSemesterArchived(previousActive.id, nowEpochMs)
            }
        }
        return insertSemester(semester)
    }

    @Transaction
    suspend fun archiveSemesterSafely(
        semesterId: Long,
        nowEpochMs: Long,
    ): Boolean {
        val all = getAllSemestersSnapshot()
        if (all.size <= 1) return false
        val target = all.firstOrNull { it.id == semesterId } ?: return false
        if (target.isActive) {
            val replacement = all.firstOrNull { it.id != semesterId && !it.isArchived }
                ?: all.firstOrNull { it.id != semesterId }
                ?: return false
            clearActiveFlags()
            markSemesterActive(replacement.id)
        }
        markSemesterArchived(semesterId, nowEpochMs)
        return true
    }

    @Transaction
    suspend fun deleteSemesterSafely(semesterId: Long): Boolean {
        val all = getAllSemestersSnapshot()
        if (all.size <= 1) return false
        val target = all.firstOrNull { it.id == semesterId } ?: return false
        if (target.isActive) {
            val replacement = all.firstOrNull { it.id != semesterId && !it.isArchived }
                ?: all.firstOrNull { it.id != semesterId }
                ?: return false
            clearActiveFlags()
            markSemesterActive(replacement.id)
        }
        deleteSemesterById(semesterId)
        return true
    }
}

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses WHERE semesterId = :semesterId AND isArchived = 0 ORDER BY shortCode ASC, name ASC")
    fun observeActiveCourses(semesterId: Long): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE semesterId = :semesterId ORDER BY isArchived ASC, shortCode ASC, name ASC")
    fun observeAllCourses(semesterId: Long): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE semesterId = :semesterId AND isArchived = 0 ORDER BY shortCode ASC, name ASC")
    suspend fun getActiveCoursesSnapshot(semesterId: Long): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE semesterId = :semesterId ORDER BY isArchived ASC, shortCode ASC, name ASC")
    suspend fun getAllCoursesSnapshot(semesterId: Long): List<CourseEntity>

    @Query("SELECT COUNT(*) FROM courses")
    suspend fun countAllCourses(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourse(course: CourseEntity): Long

    @Query("UPDATE courses SET isArchived = :archived WHERE id = :courseId")
    suspend fun setArchived(courseId: Long, archived: Boolean)

    @Query("DELETE FROM courses WHERE id = :courseId")
    suspend fun deleteCourse(courseId: Long)
}

@Dao
interface TaskDao {
    @Transaction
    @Query("SELECT * FROM tasks WHERE semesterId = :semesterId ORDER BY assignedDate DESC, isDone ASC, createdAtEpochMs DESC")
    fun observeAllTasksWithDetails(semesterId: Long): Flow<List<TaskWithDetails>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :taskId")
    fun observeTaskWithDetailsById(taskId: Long): Flow<TaskWithDetails?>

    @Query("SELECT * FROM tasks WHERE semesterId = :semesterId")
    suspend fun getTasksSnapshotForSemester(semesterId: Long): List<TaskEntity>

    @Query("SELECT semesterId FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskSemesterId(taskId: Long): Long?

    @Query("SELECT COUNT(*) FROM tasks")
    suspend fun countAllTasks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query(
        "UPDATE tasks SET isDone = :isDone, completedAtEpochMs = :completedAtEpochMs, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :taskId"
    )
    suspend fun toggleTaskDone(
        taskId: Long,
        isDone: Boolean,
        completedAtEpochMs: Long?,
        updatedAtEpochMs: Long,
    )

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: Long)
}

@Dao
interface ChecklistDao {
    @Query("SELECT * FROM task_checklist_items WHERE taskId = :taskId ORDER BY orderIndex ASC, id ASC")
    fun observeChecklistForTask(taskId: Long): Flow<List<TaskChecklistItemEntity>>

    @Query("SELECT COALESCE(MAX(orderIndex), -1) + 1 FROM task_checklist_items WHERE taskId = :taskId")
    suspend fun nextOrderIndex(taskId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: TaskChecklistItemEntity): Long

    @Query("UPDATE task_checklist_items SET isDone = :isDone WHERE id = :itemId")
    suspend fun toggleItemDone(itemId: Long, isDone: Boolean)

    @Query("DELETE FROM task_checklist_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)
}

@Dao
interface MaterialDao {
    @Query("SELECT * FROM materials WHERE semesterId = :semesterId ORDER BY weekNumber DESC, createdAtEpochMs DESC")
    fun observeAllMaterials(semesterId: Long): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials WHERE semesterId = :semesterId AND weekNumber = :weekNumber ORDER BY createdAtEpochMs DESC")
    fun observeMaterialsByWeek(semesterId: Long, weekNumber: Int): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials WHERE id = :materialId")
    suspend fun getMaterialById(materialId: Long): MaterialEntity?

    @Query("SELECT localFilePath FROM materials WHERE semesterId = :semesterId AND localFilePath IS NOT NULL AND localFilePath != ''")
    suspend fun getPdfPathsForSemester(semesterId: Long): List<String>

    @Query("SELECT COUNT(*) FROM materials")
    suspend fun countAllMaterials(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaterial(material: MaterialEntity): Long

    @Update
    suspend fun updateMaterial(material: MaterialEntity)

    @Query("DELETE FROM materials WHERE id = :materialId")
    suspend fun deleteMaterial(materialId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkTaskMaterial(crossRef: TaskMaterialCrossRef)

    @Query("DELETE FROM task_material_links WHERE taskId = :taskId AND materialId = :materialId")
    suspend fun unlinkTaskMaterial(taskId: Long, materialId: Long)
}

@Dao
interface MilestoneDao {
    @Query("SELECT * FROM milestones WHERE semesterId = :semesterId ORDER BY weekNumber ASC, id ASC")
    fun observeMilestones(semesterId: Long): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones WHERE semesterId = :semesterId ORDER BY weekNumber ASC, id ASC")
    suspend fun getMilestonesSnapshot(semesterId: Long): List<MilestoneEntity>

    @Query("SELECT COUNT(*) FROM milestones WHERE semesterId = :semesterId")
    suspend fun countMilestonesForSemester(semesterId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(milestones: List<MilestoneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMilestone(milestone: MilestoneEntity): Long

    @Query("DELETE FROM milestones WHERE id = :milestoneId")
    suspend fun deleteMilestone(milestoneId: Long)
}
