package io.github.baynobu.assignmentlog.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.baynobu.assignmentlog.ai.AiProviderId
import io.github.baynobu.assignmentlog.ai.DEFAULT_GEMINI_MODEL
import io.github.baynobu.assignmentlog.ai.DEFAULT_OLLAMA_MODEL
import io.github.baynobu.assignmentlog.data.db.SemesterEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.assignmentPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "assignment_prefs"
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromStored(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SYSTEM
    }
}

data class LegacySemesterPrefs(
    val label: String?,
    val startIso: String?,
    val totalWeeks: Int?,
    val alreadyMigrated: Boolean,
)

data class SemesterConfig(
    val semesterLabel: String = "Semester 6",
    val semesterStartIso: String = "2027-02-08",
    val totalWeeks: Int = 17,
    val digestEnabled: Boolean = true,
    val digestHour: Int = 7,
    val digestMinute: Int = 0,
    val unscheduledReminderEnabled: Boolean = true,
    val weeklyUnscheduledDay: Int = 6,
    val aiProvider: AiProviderId = AiProviderId.NONE,
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val ollamaBaseUrl: String = "",
    val ollamaModel: String = DEFAULT_OLLAMA_MODEL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboardingCompleted: Boolean = false,
    val bentoExpanded: Boolean = true,
) {
    fun withSemester(semester: SemesterEntity): SemesterConfig = copy(
        semesterLabel = semester.name,
        semesterStartIso = semester.startDateIso,
        totalWeeks = semester.totalWeeks.coerceIn(1, 52),
    )
}

class SemesterPreferencesRepository(private val context: Context) {
    private object Keys {
        val SEMESTER_LABEL = stringPreferencesKey("semester_label")
        val SEMESTER_START_ISO = stringPreferencesKey("semester_start_iso")
        val TOTAL_WEEKS = intPreferencesKey("total_weeks")
        val LEGACY_SEMESTER_MIGRATED_V2 = booleanPreferencesKey("legacy_semester_migrated_v2")
        val DIGEST_ENABLED = booleanPreferencesKey("digest_enabled")
        val DIGEST_HOUR = intPreferencesKey("digest_hour")
        val DIGEST_MINUTE = intPreferencesKey("digest_minute")
        val UNSCHEDULED_ENABLED = booleanPreferencesKey("unscheduled_reminder_enabled")
        val WEEKLY_UNSCHEDULED_DAY = intPreferencesKey("weekly_unscheduled_day")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val OLLAMA_BASE_URL = stringPreferencesKey("ollama_base_url")
        val OLLAMA_MODEL = stringPreferencesKey("ollama_model")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val BENTO_EXPANDED = booleanPreferencesKey("bento_expanded")
    }

    val semesterConfig: Flow<SemesterConfig> = context.assignmentPrefsDataStore.data.map { prefs ->
        SemesterConfig(
            semesterLabel = prefs[Keys.SEMESTER_LABEL] ?: "Semester 6",
            semesterStartIso = prefs[Keys.SEMESTER_START_ISO] ?: "2027-02-08",
            totalWeeks = (prefs[Keys.TOTAL_WEEKS] ?: 17).coerceIn(1, 52),
            digestEnabled = prefs[Keys.DIGEST_ENABLED] ?: true,
            digestHour = (prefs[Keys.DIGEST_HOUR] ?: 7).coerceIn(0, 23),
            digestMinute = (prefs[Keys.DIGEST_MINUTE] ?: 0).coerceIn(0, 59),
            unscheduledReminderEnabled = prefs[Keys.UNSCHEDULED_ENABLED] ?: true,
            weeklyUnscheduledDay = (prefs[Keys.WEEKLY_UNSCHEDULED_DAY] ?: 6).coerceIn(1, 7),
            aiProvider = AiProviderId.fromStored(prefs[Keys.AI_PROVIDER]),
            geminiModel = prefs[Keys.GEMINI_MODEL]?.trim()?.ifEmpty { DEFAULT_GEMINI_MODEL }
                ?: DEFAULT_GEMINI_MODEL,
            ollamaBaseUrl = prefs[Keys.OLLAMA_BASE_URL]?.trim().orEmpty(),
            ollamaModel = prefs[Keys.OLLAMA_MODEL]?.trim()?.ifEmpty { DEFAULT_OLLAMA_MODEL }
                ?: DEFAULT_OLLAMA_MODEL,
            themeMode = ThemeMode.fromStored(prefs[Keys.THEME_MODE]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            bentoExpanded = prefs[Keys.BENTO_EXPANDED] ?: true,
        )
    }

    suspend fun readLegacySemesterPrefs(): LegacySemesterPrefs {
        val prefs = context.assignmentPrefsDataStore.data.first()
        return LegacySemesterPrefs(
            label = prefs[Keys.SEMESTER_LABEL],
            startIso = prefs[Keys.SEMESTER_START_ISO],
            totalWeeks = prefs[Keys.TOTAL_WEEKS],
            alreadyMigrated = prefs[Keys.LEGACY_SEMESTER_MIGRATED_V2] ?: false,
        )
    }

    suspend fun markLegacySemesterMigrated() {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.LEGACY_SEMESTER_MIGRATED_V2] = true
        }
    }

    suspend fun updateSemesterConfig(
        semesterLabel: String,
        semesterStartIso: String,
        totalWeeks: Int,
    ) {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.SEMESTER_LABEL] = semesterLabel.trim().ifEmpty { "Semester 6" }
            prefs[Keys.SEMESTER_START_ISO] = semesterStartIso.trim()
            prefs[Keys.TOTAL_WEEKS] = totalWeeks.coerceIn(1, 52)
        }
    }

    suspend fun updateNotificationSettings(
        digestEnabled: Boolean,
        digestHour: Int,
        digestMinute: Int,
        unscheduledReminderEnabled: Boolean,
        weeklyUnscheduledDay: Int,
    ) {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.DIGEST_ENABLED] = digestEnabled
            prefs[Keys.DIGEST_HOUR] = digestHour.coerceIn(0, 23)
            prefs[Keys.DIGEST_MINUTE] = digestMinute.coerceIn(0, 59)
            prefs[Keys.UNSCHEDULED_ENABLED] = unscheduledReminderEnabled
            prefs[Keys.WEEKLY_UNSCHEDULED_DAY] = weeklyUnscheduledDay.coerceIn(1, 7)
        }
    }

    suspend fun updateAiConfig(
        aiProvider: AiProviderId,
        geminiModel: String,
        ollamaBaseUrl: String,
        ollamaModel: String,
    ) {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.AI_PROVIDER] = aiProvider.name
            prefs[Keys.GEMINI_MODEL] = geminiModel.trim().ifEmpty { DEFAULT_GEMINI_MODEL }
            prefs[Keys.OLLAMA_BASE_URL] = ollamaBaseUrl.trim()
            prefs[Keys.OLLAMA_MODEL] = ollamaModel.trim().ifEmpty { DEFAULT_OLLAMA_MODEL }
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setBentoExpanded(expanded: Boolean) {
        context.assignmentPrefsDataStore.edit { prefs ->
            prefs[Keys.BENTO_EXPANDED] = expanded
        }
    }
}
