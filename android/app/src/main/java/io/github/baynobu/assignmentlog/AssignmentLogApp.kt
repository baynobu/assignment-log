package io.github.baynobu.assignmentlog

import android.app.Application
import io.github.baynobu.assignmentlog.ai.AiAssistantService
import io.github.baynobu.assignmentlog.data.db.AssignmentDatabase
import io.github.baynobu.assignmentlog.data.prefs.SecureKeyStore
import io.github.baynobu.assignmentlog.data.prefs.SemesterPreferencesRepository
import io.github.baynobu.assignmentlog.data.repo.AssignmentRepository
import io.github.baynobu.assignmentlog.notifications.AlarmScheduler
import io.github.baynobu.assignmentlog.notifications.NotificationHelper
import io.github.baynobu.assignmentlog.widget.TodayDeadlineWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AssignmentLogApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AssignmentDatabase by lazy {
        AssignmentDatabase.getInstance(this)
    }

    val preferencesRepository: SemesterPreferencesRepository by lazy {
        SemesterPreferencesRepository(this)
    }

    val secureKeyStore: SecureKeyStore by lazy {
        SecureKeyStore(this)
    }

    val aiAssistantService: AiAssistantService by lazy {
        AiAssistantService(
            geminiApiKeyProvider = { secureKeyStore.getGeminiApiKey() },
        )
    }

    val repository: AssignmentRepository by lazy {
        AssignmentRepository(
            db = database,
            prefs = preferencesRepository,
            onRemindersInvalidated = { AlarmScheduler.rescheduleAll(this@AssignmentLogApp) },
            onWidgetInvalidated = { TodayDeadlineWidgetUpdater.updateAll(this@AssignmentLogApp) },
        )
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        appScope.launch {
            runCatching {
                repository.ensureSemestersInitialized()
                AlarmScheduler.rescheduleAll(this@AssignmentLogApp)
                TodayDeadlineWidgetUpdater.updateAll(this@AssignmentLogApp)
            }
        }
    }
}
