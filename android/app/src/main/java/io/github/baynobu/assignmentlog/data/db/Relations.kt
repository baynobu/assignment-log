package io.github.baynobu.assignmentlog.data.db

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class TaskWithDetails(
    @Embedded val task: TaskEntity,
    @Relation(
        parentColumn = "courseId",
        entityColumn = "id",
    )
    val course: CourseEntity? = null,
    @Relation(
        parentColumn = "id",
        entityColumn = "taskId",
    )
    val checklist: List<TaskChecklistItemEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = TaskMaterialCrossRef::class,
            parentColumn = "taskId",
            entityColumn = "materialId",
        ),
    )
    val materials: List<MaterialEntity> = emptyList(),
) {
    val sortedChecklist: List<TaskChecklistItemEntity>
        get() = checklist.sortedWith(compareBy({ it.orderIndex }, { it.id }))

    val doneChecklistCount: Int
        get() = checklist.count { it.isDone }

    val totalChecklistCount: Int
        get() = checklist.size
}

data class SemesterSummaryRow(
    @Embedded val semester: SemesterEntity,
    val totalTasks: Int,
    val completedTasks: Int,
    val groupPblTasks: Int,
    val courseCount: Int,
    val materialCount: Int,
)
