package io.github.baynobu.assignmentlog.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses WHERE isArchived = 0 ORDER BY shortCode ASC, name ASC")
    fun observeActiveCourses(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY isArchived ASC, shortCode ASC, name ASC")
    fun observeAllCourses(): Flow<List<CourseEntity>>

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
    @Query("SELECT * FROM tasks ORDER BY assignedDate DESC, isDone ASC, createdAtEpochMs DESC")
    fun observeAllTasksWithDetails(): Flow<List<TaskWithDetails>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :taskId")
    fun observeTaskWithDetailsById(taskId: Long): Flow<TaskWithDetails?>

    @Query("SELECT * FROM tasks")
    suspend fun getAllTasksSnapshot(): List<TaskEntity>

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
    @Query("SELECT * FROM materials ORDER BY weekNumber DESC, createdAtEpochMs DESC")
    fun observeAllMaterials(): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials WHERE weekNumber = :weekNumber ORDER BY createdAtEpochMs DESC")
    fun observeMaterialsByWeek(weekNumber: Int): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials WHERE id = :materialId")
    suspend fun getMaterialById(materialId: Long): MaterialEntity?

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
    @Query("SELECT * FROM milestones ORDER BY weekNumber ASC, id ASC")
    fun observeMilestones(): Flow<List<MilestoneEntity>>

    @Query("SELECT COUNT(*) FROM milestones")
    suspend fun countMilestones(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(milestones: List<MilestoneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMilestone(milestone: MilestoneEntity): Long

    @Query("DELETE FROM milestones WHERE id = :milestoneId")
    suspend fun deleteMilestone(milestoneId: Long)
}
