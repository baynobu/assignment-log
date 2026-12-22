package io.github.baynobu.assignmentlog.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.baynobu.assignmentlog.core.MilestoneKind

@Database(
    entities = [
        CourseEntity::class,
        TaskEntity::class,
        TaskChecklistItemEntity::class,
        MaterialEntity::class,
        TaskMaterialCrossRef::class,
        MilestoneEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(AppTypeConverters::class)
abstract class AssignmentDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun taskDao(): TaskDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun materialDao(): MaterialDao
    abstract fun milestoneDao(): MilestoneDao

    companion object {
        private const val DB_NAME = "assignment_log.db"

        @Volatile
        private var instance: AssignmentDatabase? = null

        val DEFAULT_MILESTONES: List<MilestoneEntity> = listOf(
            MilestoneEntity(weekNumber = 8, label = "UTS", kind = MilestoneKind.UTS),
            MilestoneEntity(weekNumber = 16, label = "Presentasi PBL", kind = MilestoneKind.PBL),
            MilestoneEntity(weekNumber = 17, label = "UAS", kind = MilestoneKind.UAS),
        )

        fun getInstance(context: Context): AssignmentDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AssignmentDatabase::class.java,
                    DB_NAME,
                )
                    .addCallback(SeedMilestonesCallback)
                    .build()
                    .also { instance = it }
            }
        }

        private val SeedMilestonesCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.beginTransaction()
                try {
                    db.execSQL(
                        "INSERT INTO milestones (weekNumber, label, kind) VALUES (8, 'UTS', 'UTS')"
                    )
                    db.execSQL(
                        "INSERT INTO milestones (weekNumber, label, kind) VALUES (16, 'Presentasi PBL', 'PBL')"
                    )
                    db.execSQL(
                        "INSERT INTO milestones (weekNumber, label, kind) VALUES (17, 'UAS', 'UAS')"
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
    }
}
