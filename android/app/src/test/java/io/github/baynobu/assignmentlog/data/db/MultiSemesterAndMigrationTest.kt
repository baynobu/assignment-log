package io.github.baynobu.assignmentlog.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.baynobu.assignmentlog.data.prefs.LegacySemesterPrefs
import io.github.baynobu.assignmentlog.data.prefs.SemesterConfig
import io.github.baynobu.assignmentlog.data.prefs.ThemeMode
import io.github.baynobu.assignmentlog.data.repo.mergeLegacyPrefsIntoInitialSemester
import io.github.baynobu.assignmentlog.ui.components.suggestNextSemesterName
import io.github.baynobu.assignmentlog.ui.isReadOnlyArchiveMode
import io.github.baynobu.assignmentlog.ui.resolveViewedSemester
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

class MultiSemesterAndMigrationTest {

    private fun recordMigration1To2Sql(): List<String> {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            when (method.name) {
                "execSQL" -> {
                    val sql = args?.firstOrNull() as? String
                    if (sql != null) statements.add(sql)
                    Unit
                }
                else -> throw UnsupportedOperationException("Unexpected call: ${method.name}")
            }
        } as SupportSQLiteDatabase

        AssignmentDatabase.executeMigration1To2(db, nowEpochMs = 1_700_000_000_000L)
        return statements
    }

    private fun locateExportedSchemaV2(): File {
        val relative = "schemas/io.github.baynobu.assignmentlog.data.db.AssignmentDatabase/2.json"
        val candidates = listOf(
            File(relative),
            File("app/$relative"),
            File("android/app/$relative"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Exported Room v2 schema not found. Checked: ${candidates.map { it.absolutePath }}")
    }

    @Test
    fun migration1To2MatchesExportedRoomV2SchemaExactly() {
        val statements = recordMigration1To2Sql()
        val schemaFile = locateExportedSchemaV2()
        val root = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        val database = root["database"]!!.jsonObject
        assertEquals(2, database["version"]!!.jsonPrimitive.content.toInt())

        val entities = database["entities"]!!.jsonArray
        assertEquals(7, entities.size)

        for (entityElement in entities) {
            val entity = entityElement.jsonObject
            val tableName = entity["tableName"]!!.jsonPrimitive.content
            val expectedCreateSql = entity["createSql"]!!.jsonPrimitive.content
                .replace("\${TABLE_NAME}", tableName)

            assertTrue(
                "MIGRATION_1_2 missing exact CREATE TABLE for `$tableName`:\nExpected: $expectedCreateSql",
                statements.contains(expectedCreateSql),
            )

            val indices = entity["indices"]?.jsonArray.orEmpty()
            for (indexElement in indices) {
                val expectedIndexSql = indexElement.jsonObject["createSql"]!!.jsonPrimitive.content
                    .replace("\${TABLE_NAME}", tableName)
                assertTrue(
                    "MIGRATION_1_2 missing exact CREATE INDEX for `$tableName`:\nExpected: $expectedIndexSql",
                    statements.contains(expectedIndexSql),
                )
            }
        }
    }

    @Test
    fun migration1To2DropsChildrenBeforeParentsAndRestoresAllSixTables() {
        val statements = recordMigration1To2Sql()

        val firstDropIndex = statements.indexOfFirst { it.startsWith("DROP TABLE `") }
        assertTrue("Expected DROP TABLE statements", firstDropIndex > 0)

        // All 6 TEMP snapshots must happen before the first DROP TABLE
        val expectedTempSnapshots = listOf(
            "_mig_courses",
            "_mig_tasks",
            "_mig_checklist",
            "_mig_materials",
            "_mig_links",
            "_mig_milestones",
        )
        expectedTempSnapshots.forEach { tempName ->
            val snapIdx = statements.indexOfFirst { it.startsWith("CREATE TEMP TABLE `$tempName` AS SELECT") }
            assertTrue("Missing TEMP snapshot $tempName before DROP", snapIdx in 0 until firstDropIndex)
        }

        // Verify safe FK drop order: children dropped before parents
        val dropLinks = statements.indexOf("DROP TABLE `task_material_links`")
        val dropChecklist = statements.indexOf("DROP TABLE `task_checklist_items`")
        val dropTasks = statements.indexOf("DROP TABLE `tasks`")
        val dropMaterials = statements.indexOf("DROP TABLE `materials`")
        val dropMilestones = statements.indexOf("DROP TABLE `milestones`")
        val dropCourses = statements.indexOf("DROP TABLE `courses`")

        assertTrue(dropLinks in 0 until dropTasks)
        assertTrue(dropLinks in 0 until dropMaterials)
        assertTrue(dropChecklist in 0 until dropTasks)
        assertTrue(dropTasks in 0 until dropCourses)
        assertTrue(dropMaterials in 0 until dropCourses)
        assertTrue(dropMilestones > 0)

        // Default semester id=1 seeded before restoring scoped tables
        val insertSemester = statements.indexOfFirst { it.startsWith("INSERT INTO `semesters`") }
        val restoreCourses = statements.indexOfFirst { it.startsWith("INSERT INTO `courses`") }
        val restoreTasks = statements.indexOfFirst { it.startsWith("INSERT INTO `tasks`") }
        val restoreMaterials = statements.indexOfFirst { it.startsWith("INSERT INTO `materials`") }
        val restoreMilestones = statements.indexOfFirst { it.startsWith("INSERT INTO `milestones`") }
        val restoreChecklist = statements.indexOfFirst { it.startsWith("INSERT INTO `task_checklist_items`") }
        val restoreLinks = statements.indexOfFirst { it.startsWith("INSERT INTO `task_material_links`") }

        assertTrue(insertSemester in 0 until restoreCourses)
        assertTrue(restoreCourses in 0 until restoreTasks)
        assertTrue(restoreCourses in 0 until restoreMaterials)
        assertTrue(restoreTasks in 0 until restoreChecklist)
        assertTrue(restoreTasks in 0 until restoreLinks)
        assertTrue(restoreMaterials in 0 until restoreLinks)
        assertTrue(restoreMilestones > insertSemester)

        // All TEMP tables are dropped at the end
        expectedTempSnapshots.forEach { tempName ->
            val cleanupIdx = statements.indexOf("DROP TABLE `$tempName`")
            assertTrue("Missing TEMP cleanup for $tempName", cleanupIdx > restoreLinks)
        }
    }

    @Test
    fun mergeLegacyPrefsUpdatesInitialSemesterOnceAndIgnoresInvalidValues() {
        val initial = SemesterEntity(
            id = 1L,
            name = "Semester 6",
            startDateIso = "2027-02-08",
            totalWeeks = 17,
            isActive = true,
            isArchived = false,
            createdAtEpochMs = 1_000L,
        )

        val merged = mergeLegacyPrefsIntoInitialSemester(
            initialSemester = initial,
            legacy = LegacySemesterPrefs(
                label = "Semester 6 Genap",
                startIso = "2027-02-15",
                totalWeeks = 16,
                alreadyMigrated = false,
            ),
        )
        assertNotNull(merged)
        assertEquals("Semester 6 Genap", merged!!.name)
        assertEquals("2027-02-15", merged.startDateIso)
        assertEquals(16, merged.totalWeeks)

        // Already migrated must be a no-op
        assertNull(
            mergeLegacyPrefsIntoInitialSemester(
                initialSemester = initial,
                legacy = LegacySemesterPrefs(
                    label = "Changed",
                    startIso = "2027-03-01",
                    totalWeeks = 18,
                    alreadyMigrated = true,
                ),
            )
        )

        // Invalid date/weeks safely ignored while valid label still applies
        val partial = mergeLegacyPrefsIntoInitialSemester(
            initialSemester = initial,
            legacy = LegacySemesterPrefs(
                label = "Semester Custom",
                startIso = "not-a-date",
                totalWeeks = 999,
                alreadyMigrated = false,
            ),
        )
        assertNotNull(partial)
        assertEquals("Semester Custom", partial!!.name)
        assertEquals("2027-02-08", partial.startDateIso)
        assertEquals(17, partial.totalWeeks)
    }

    @Test
    fun resolveViewedSemesterAndArchiveModeIsolatesActiveVsArchived() {
        val sem6 = SemesterEntity(
            id = 1L,
            name = "Semester 6",
            startDateIso = "2027-02-08",
            totalWeeks = 17,
            isActive = false,
            isArchived = true,
            createdAtEpochMs = 1_000L,
            archivedAtEpochMs = 2_000L,
        )
        val sem7 = SemesterEntity(
            id = 2L,
            name = "Semester 7",
            startDateIso = "2027-08-30",
            totalWeeks = 17,
            isActive = true,
            isArchived = false,
            createdAtEpochMs = 3_000L,
        )
        val summaries = listOf(
            SemesterSummaryRow(sem7, totalTasks = 3, completedTasks = 1, groupPblTasks = 1, courseCount = 4, materialCount = 2),
            SemesterSummaryRow(sem6, totalTasks = 24, completedTasks = 24, groupPblTasks = 6, courseCount = 7, materialCount = 15),
        )

        // Default view = active semester (editable)
        val defaultViewed = resolveViewedSemester(summaries, sem7, requestedViewedSemesterId = null)
        assertEquals(sem7, defaultViewed)
        assertFalse(isReadOnlyArchiveMode(sem7, defaultViewed))

        // Viewing archived semester -> read-only mode enabled
        val archiveViewed = resolveViewedSemester(summaries, sem7, requestedViewedSemesterId = 1L)
        assertEquals(sem6, archiveViewed)
        assertTrue(isReadOnlyArchiveMode(sem7, archiveViewed))

        // Deleted/missing requested semester falls back cleanly to active semester
        val fallbackViewed = resolveViewedSemester(summaries, sem7, requestedViewedSemesterId = 999L)
        assertEquals(sem7, fallbackViewed)
        assertFalse(isReadOnlyArchiveMode(sem7, fallbackViewed))
    }

    @Test
    fun suggestNextSemesterNameAndConfigProjectionWorkCleanly() {
        assertEquals("Semester 7", suggestNextSemesterName(listOf("Semester 6")))
        assertEquals("Semester 8", suggestNextSemesterName(listOf("Semester 5", "Semester 7", "Semester 6")))
        assertEquals("Semester Baru", suggestNextSemesterName(listOf("Semester Genap")))

        val baseConfig = SemesterConfig(themeMode = ThemeMode.DARK, bentoExpanded = false)
        val sem7 = SemesterEntity(
            id = 2L,
            name = "Semester 7",
            startDateIso = "2027-08-30",
            totalWeeks = 16,
            isActive = true,
            isArchived = false,
            createdAtEpochMs = 3_000L,
        )
        val projected = baseConfig.withSemester(sem7)
        assertEquals("Semester 7", projected.semesterLabel)
        assertEquals("2027-08-30", projected.semesterStartIso)
        assertEquals(16, projected.totalWeeks)
        assertEquals(ThemeMode.DARK, projected.themeMode)
        assertFalse(projected.bentoExpanded)
    }
}
