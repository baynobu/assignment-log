package io.github.baynobu.assignmentlog.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val shortCode: String,
    val colorHex: String,
    val isArchived: Boolean = false,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["assignedDate"]),
        Index(value = ["weekNumber"]),
        Index(value = ["workMode"]),
        Index(value = ["deadlineEpochMs"]),
        Index(value = ["courseId"]),
    ],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val courseId: Long? = null,
    val weekNumber: Int,
    val assignedDate: String,
    val deadlineEpochMs: Long? = null,
    val workMode: WorkMode = WorkMode.INDIVIDUAL,
    val groupName: String? = null,
    val taskType: TaskType = TaskType.OTHER,
    val isDone: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "task_checklist_items",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["taskId"])],
)
data class TaskChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val text: String,
    val source: ChecklistSource = ChecklistSource.MANUAL,
    val isDone: Boolean = false,
    val orderIndex: Int = 0,
)

@Entity(
    tableName = "materials",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["weekNumber"]),
        Index(value = ["courseId"]),
        Index(value = ["kind"]),
    ],
)
data class MaterialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val courseId: Long? = null,
    val weekNumber: Int,
    val kind: MaterialKind,
    val sourceUrl: String? = null,
    val localFilePath: String? = null,
    val markdownContent: String = "",
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "task_material_links",
    primaryKeys = ["taskId", "materialId"],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MaterialEntity::class,
            parentColumns = ["id"],
            childColumns = ["materialId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["taskId"]),
        Index(value = ["materialId"]),
    ],
)
data class TaskMaterialCrossRef(
    val taskId: Long,
    val materialId: Long,
)

@Entity(
    tableName = "milestones",
    indices = [Index(value = ["weekNumber"])],
)
data class MilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val weekNumber: Int,
    val label: String,
    val kind: MilestoneKind,
)
