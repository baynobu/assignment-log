package io.github.baynobu.assignmentlog.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.baynobu.assignmentlog.core.MilestoneKind

@Database(
    entities = [
        SemesterEntity::class,
        CourseEntity::class,
        TaskEntity::class,
        TaskChecklistItemEntity::class,
        MaterialEntity::class,
        TaskMaterialCrossRef::class,
        MilestoneEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(AppTypeConverters::class)
abstract class AssignmentDatabase : RoomDatabase() {
    abstract fun semesterDao(): SemesterDao
    abstract fun courseDao(): CourseDao
    abstract fun taskDao(): TaskDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun materialDao(): MaterialDao
    abstract fun milestoneDao(): MilestoneDao

    companion object {
        private const val DB_NAME = "assignment_log.db"
        const val DEFAULT_SEMESTER_ID = 1L
        const val DEFAULT_SEMESTER_NAME = "Semester 6"
        const val DEFAULT_SEMESTER_START_ISO = "2027-02-08"
        const val DEFAULT_SEMESTER_TOTAL_WEEKS = 17

        @Volatile
        private var instance: AssignmentDatabase? = null

        fun defaultMilestonesForSemester(semesterId: Long): List<MilestoneEntity> = listOf(
            MilestoneEntity(semesterId = semesterId, weekNumber = 8, label = "UTS", kind = MilestoneKind.UTS),
            MilestoneEntity(semesterId = semesterId, weekNumber = 16, label = "Presentasi PBL", kind = MilestoneKind.PBL),
            MilestoneEntity(semesterId = semesterId, weekNumber = 17, label = "UAS", kind = MilestoneKind.UAS),
        )

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                executeMigration1To2(db, nowEpochMs = System.currentTimeMillis())
            }
        }

        /**
         * Zero-data-loss migration from schema v1 -> v2 (Multi-Semester).
         *
         * Snapshots all 6 v1 tables into TEMP tables, drops children before parents so
         * active PRAGMA foreign_keys = ON never fires ON DELETE CASCADE / SET NULL,
         * recreates all 7 tables + indices matching Room v2 schema exactly, and restores
         * all rows preserving original IDs with semesterId = 1.
         */
        internal fun executeMigration1To2(
            db: SupportSQLiteDatabase,
            nowEpochMs: Long,
        ) {
            // 1. Snapshot all v1 data into TEMP tables (no foreign keys on TEMP tables).
            db.execSQL(
                "CREATE TEMP TABLE `_mig_courses` AS SELECT `id`, `name`, `shortCode`, `colorHex`, `isArchived` FROM `courses`"
            )
            db.execSQL(
                "CREATE TEMP TABLE `_mig_tasks` AS SELECT `id`, `title`, `notes`, `courseId`, `weekNumber`, `assignedDate`, `deadlineEpochMs`, `workMode`, `groupName`, `taskType`, `isDone`, `completedAtEpochMs`, `createdAtEpochMs`, `updatedAtEpochMs` FROM `tasks`"
            )
            db.execSQL(
                "CREATE TEMP TABLE `_mig_checklist` AS SELECT `id`, `taskId`, `text`, `source`, `isDone`, `orderIndex` FROM `task_checklist_items`"
            )
            db.execSQL(
                "CREATE TEMP TABLE `_mig_materials` AS SELECT `id`, `title`, `courseId`, `weekNumber`, `kind`, `sourceUrl`, `localFilePath`, `markdownContent`, `createdAtEpochMs` FROM `materials`"
            )
            db.execSQL(
                "CREATE TEMP TABLE `_mig_links` AS SELECT `taskId`, `materialId` FROM `task_material_links`"
            )
            db.execSQL(
                "CREATE TEMP TABLE `_mig_milestones` AS SELECT `id`, `weekNumber`, `label`, `kind` FROM `milestones`"
            )

            // 2. Drop v1 tables in reverse dependency order (children first, parents last).
            db.execSQL("DROP TABLE `task_material_links`")
            db.execSQL("DROP TABLE `task_checklist_items`")
            db.execSQL("DROP TABLE `tasks`")
            db.execSQL("DROP TABLE `materials`")
            db.execSQL("DROP TABLE `milestones`")
            db.execSQL("DROP TABLE `courses`")

            // 3. Create v2 tables & indices matching Room's exported 2.json schema.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `semesters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `startDateIso` TEXT NOT NULL, `totalWeeks` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `archivedAtEpochMs` INTEGER)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_semesters_isActive` ON `semesters` (`isActive`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_semesters_isArchived` ON `semesters` (`isArchived`)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `semesterId` INTEGER NOT NULL, `name` TEXT NOT NULL, `shortCode` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, FOREIGN KEY(`semesterId`) REFERENCES `semesters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_courses_semesterId_isArchived` ON `courses` (`semesterId`, `isArchived`)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `semesterId` INTEGER NOT NULL, `title` TEXT NOT NULL, `notes` TEXT NOT NULL, `courseId` INTEGER, `weekNumber` INTEGER NOT NULL, `assignedDate` TEXT NOT NULL, `deadlineEpochMs` INTEGER, `workMode` TEXT NOT NULL, `groupName` TEXT, `taskType` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `completedAtEpochMs` INTEGER, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, FOREIGN KEY(`semesterId`) REFERENCES `semesters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tasks_semesterId_assignedDate` ON `tasks` (`semesterId`, `assignedDate`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tasks_semesterId_weekNumber` ON `tasks` (`semesterId`, `weekNumber`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tasks_semesterId_workMode` ON `tasks` (`semesterId`, `workMode`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tasks_semesterId_deadlineEpochMs` ON `tasks` (`semesterId`, `deadlineEpochMs`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tasks_courseId` ON `tasks` (`courseId`)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `task_checklist_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `orderIndex` INTEGER NOT NULL, FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_checklist_items_taskId` ON `task_checklist_items` (`taskId`)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `materials` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `semesterId` INTEGER NOT NULL, `title` TEXT NOT NULL, `courseId` INTEGER, `weekNumber` INTEGER NOT NULL, `kind` TEXT NOT NULL, `sourceUrl` TEXT, `localFilePath` TEXT, `markdownContent` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, FOREIGN KEY(`semesterId`) REFERENCES `semesters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_materials_semesterId_weekNumber` ON `materials` (`semesterId`, `weekNumber`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_materials_semesterId_courseId` ON `materials` (`semesterId`, `courseId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_materials_courseId` ON `materials` (`courseId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_materials_kind` ON `materials` (`kind`)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `task_material_links` (`taskId` INTEGER NOT NULL, `materialId` INTEGER NOT NULL, PRIMARY KEY(`taskId`, `materialId`), FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`materialId`) REFERENCES `materials`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_material_links_taskId` ON `task_material_links` (`taskId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_material_links_materialId` ON `task_material_links` (`materialId`)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `semesterId` INTEGER NOT NULL, `weekNumber` INTEGER NOT NULL, `label` TEXT NOT NULL, `kind` TEXT NOT NULL, FOREIGN KEY(`semesterId`) REFERENCES `semesters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_milestones_semesterId_weekNumber` ON `milestones` (`semesterId`, `weekNumber`)"
            )

            // 4. Seed default active semester (id = 1) and restore all rows with semesterId = 1.
            db.execSQL(
                "INSERT INTO `semesters` (`id`, `name`, `startDateIso`, `totalWeeks`, `isActive`, `isArchived`, `createdAtEpochMs`, `archivedAtEpochMs`) VALUES (?, ?, ?, ?, 1, 0, ?, NULL)",
                arrayOf<Any>(
                    DEFAULT_SEMESTER_ID,
                    DEFAULT_SEMESTER_NAME,
                    DEFAULT_SEMESTER_START_ISO,
                    DEFAULT_SEMESTER_TOTAL_WEEKS,
                    nowEpochMs,
                ),
            )
            db.execSQL(
                "INSERT INTO `courses` (`id`, `semesterId`, `name`, `shortCode`, `colorHex`, `isArchived`) SELECT `id`, 1, `name`, `shortCode`, `colorHex`, `isArchived` FROM `_mig_courses`"
            )
            db.execSQL(
                "INSERT INTO `tasks` (`id`, `semesterId`, `title`, `notes`, `courseId`, `weekNumber`, `assignedDate`, `deadlineEpochMs`, `workMode`, `groupName`, `taskType`, `isDone`, `completedAtEpochMs`, `createdAtEpochMs`, `updatedAtEpochMs`) SELECT `id`, 1, `title`, `notes`, `courseId`, `weekNumber`, `assignedDate`, `deadlineEpochMs`, `workMode`, `groupName`, `taskType`, `isDone`, `completedAtEpochMs`, `createdAtEpochMs`, `updatedAtEpochMs` FROM `_mig_tasks`"
            )
            db.execSQL(
                "INSERT INTO `materials` (`id`, `semesterId`, `title`, `courseId`, `weekNumber`, `kind`, `sourceUrl`, `localFilePath`, `markdownContent`, `createdAtEpochMs`) SELECT `id`, 1, `title`, `courseId`, `weekNumber`, `kind`, `sourceUrl`, `localFilePath`, `markdownContent`, `createdAtEpochMs` FROM `_mig_materials`"
            )
            db.execSQL(
                "INSERT INTO `milestones` (`id`, `semesterId`, `weekNumber`, `label`, `kind`) SELECT `id`, 1, `weekNumber`, `label`, `kind` FROM `_mig_milestones`"
            )
            db.execSQL(
                "INSERT INTO `task_checklist_items` (`id`, `taskId`, `text`, `source`, `isDone`, `orderIndex`) SELECT `id`, `taskId`, `text`, `source`, `isDone`, `orderIndex` FROM `_mig_checklist`"
            )
            db.execSQL(
                "INSERT INTO `task_material_links` (`taskId`, `materialId`) SELECT `taskId`, `materialId` FROM `_mig_links`"
            )

            // 5. Clean up TEMP tables.
            db.execSQL("DROP TABLE `_mig_links`")
            db.execSQL("DROP TABLE `_mig_checklist`")
            db.execSQL("DROP TABLE `_mig_milestones`")
            db.execSQL("DROP TABLE `_mig_materials`")
            db.execSQL("DROP TABLE `_mig_tasks`")
            db.execSQL("DROP TABLE `_mig_courses`")
        }

        fun getInstance(context: Context): AssignmentDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AssignmentDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(SeedInitialSemesterCallback)
                    .build()
                    .also { instance = it }
            }
        }

        private val SeedInitialSemesterCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                val now = System.currentTimeMillis()
                db.beginTransaction()
                try {
                    db.execSQL(
                        "INSERT INTO `semesters` (`id`, `name`, `startDateIso`, `totalWeeks`, `isActive`, `isArchived`, `createdAtEpochMs`, `archivedAtEpochMs`) VALUES (?, ?, ?, ?, 1, 0, ?, NULL)",
                        arrayOf<Any>(
                            DEFAULT_SEMESTER_ID,
                            DEFAULT_SEMESTER_NAME,
                            DEFAULT_SEMESTER_START_ISO,
                            DEFAULT_SEMESTER_TOTAL_WEEKS,
                            now,
                        ),
                    )
                    db.execSQL(
                        "INSERT INTO `milestones` (`semesterId`, `weekNumber`, `label`, `kind`) VALUES (1, 8, 'UTS', 'UTS')"
                    )
                    db.execSQL(
                        "INSERT INTO `milestones` (`semesterId`, `weekNumber`, `label`, `kind`) VALUES (1, 16, 'Presentasi PBL', 'PBL')"
                    )
                    db.execSQL(
                        "INSERT INTO `milestones` (`semesterId`, `weekNumber`, `label`, `kind`) VALUES (1, 17, 'UAS', 'UAS')"
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
    }
}
