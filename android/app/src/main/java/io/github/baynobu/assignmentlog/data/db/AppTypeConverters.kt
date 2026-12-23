package io.github.baynobu.assignmentlog.data.db

import androidx.room.TypeConverter
import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode

class AppTypeConverters {
    @TypeConverter
    fun fromWorkMode(value: WorkMode): String = value.name

    @TypeConverter
    fun toWorkMode(raw: String): WorkMode =
        runCatching { WorkMode.valueOf(raw) }.getOrDefault(WorkMode.INDIVIDUAL)

    @TypeConverter
    fun fromTaskType(value: TaskType): String = value.name

    @TypeConverter
    fun toTaskType(raw: String): TaskType =
        runCatching { TaskType.valueOf(raw) }.getOrDefault(TaskType.OTHER)

    @TypeConverter
    fun fromChecklistSource(value: ChecklistSource): String = value.name

    @TypeConverter
    fun toChecklistSource(raw: String): ChecklistSource =
        runCatching { ChecklistSource.valueOf(raw) }.getOrDefault(ChecklistSource.MANUAL)

    @TypeConverter
    fun fromMaterialKind(value: MaterialKind): String = value.name

    @TypeConverter
    fun toMaterialKind(raw: String): MaterialKind =
        runCatching { MaterialKind.valueOf(raw) }.getOrDefault(MaterialKind.RAW_TEXT)

    @TypeConverter
    fun fromMilestoneKind(value: MilestoneKind): String = value.name

    @TypeConverter
    fun toMilestoneKind(raw: String): MilestoneKind =
        runCatching { MilestoneKind.valueOf(raw) }.getOrDefault(MilestoneKind.CUSTOM)
}
