package io.github.baynobu.assignmentlog

import android.app.Application
import io.github.baynobu.assignmentlog.data.db.AssignmentDatabase
import io.github.baynobu.assignmentlog.data.prefs.SemesterPreferencesRepository
import io.github.baynobu.assignmentlog.data.repo.AssignmentRepository

class AssignmentLogApp : Application() {
    val database: AssignmentDatabase by lazy {
        AssignmentDatabase.getInstance(this)
    }

    val preferencesRepository: SemesterPreferencesRepository by lazy {
        SemesterPreferencesRepository(this)
    }

    val repository: AssignmentRepository by lazy {
        AssignmentRepository(database, preferencesRepository)
    }
}
