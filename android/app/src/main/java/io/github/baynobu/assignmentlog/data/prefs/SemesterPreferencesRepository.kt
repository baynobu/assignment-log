package io.github.baynobu.assignmentlog.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.assignmentPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "assignment_prefs"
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
)

class SemesterPreferencesRepository(private val context: Context) {
    private object Keys {
        val SEMESTER_LABEL = stringPreferencesKey("semester_label")
        val SEMESTER_START_ISO = stringPreferencesKey("semester_start_iso")
        val TOTAL_WEEKS = intPreferencesKey("total_weeks")
        val DIGEST_ENABLED = booleanPreferencesKey("digest_enabled")
        val DIGEST_HOUR = intPreferencesKey("digest_hour")
        val DIGEST_MINUTE = intPreferencesKey("digest_minute")
        val UNSCHEDULED_ENABLED = booleanPreferencesKey("unscheduled_reminder_enabled")
        val WEEKLY_UNSCHEDULED_DAY = intPreferencesKey("weekly_unscheduled_day")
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
        )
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
}
