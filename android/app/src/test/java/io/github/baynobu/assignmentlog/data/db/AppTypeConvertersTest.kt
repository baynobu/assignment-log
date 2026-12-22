package io.github.baynobu.assignmentlog.data.db

import io.github.baynobu.assignmentlog.core.ChecklistSource
import io.github.baynobu.assignmentlog.core.MaterialKind
import io.github.baynobu.assignmentlog.core.MilestoneKind
import io.github.baynobu.assignmentlog.core.TaskType
import io.github.baynobu.assignmentlog.core.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Test

class AppTypeConvertersTest {
    private val converters = AppTypeConverters()

    @Test
    fun roundTripsAllDomainEnums() {
        WorkMode.entries.forEach {
            assertEquals(it, converters.toWorkMode(converters.fromWorkMode(it)))
        }
        TaskType.entries.forEach {
            assertEquals(it, converters.toTaskType(converters.fromTaskType(it)))
        }
        ChecklistSource.entries.forEach {
            assertEquals(it, converters.toChecklistSource(converters.fromChecklistSource(it)))
        }
        MaterialKind.entries.forEach {
            assertEquals(it, converters.toMaterialKind(converters.fromMaterialKind(it)))
        }
        MilestoneKind.entries.forEach {
            assertEquals(it, converters.toMilestoneKind(converters.fromMilestoneKind(it)))
        }
    }

    @Test
    fun fallsBackSafelyOnUnknownEnumStrings() {
        assertEquals(WorkMode.INDIVIDUAL, converters.toWorkMode("UNKNOWN"))
        assertEquals(TaskType.OTHER, converters.toTaskType("UNKNOWN"))
        assertEquals(ChecklistSource.MANUAL, converters.toChecklistSource("UNKNOWN"))
        assertEquals(MaterialKind.RAW_TEXT, converters.toMaterialKind("UNKNOWN"))
        assertEquals(MilestoneKind.CUSTOM, converters.toMilestoneKind("UNKNOWN"))
    }
}
