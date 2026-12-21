package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.TasbeehPhrase
import com.example.domain.MasteryCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mueenDataStore by preferencesDataStore(name = "mueen_settings")

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val TEACHER_NAME = stringPreferencesKey("teacher_name")
        val HALQAH_NAME = stringPreferencesKey("halqah_name")
        val RECITATION_PROXY_URL = stringPreferencesKey("recitation_proxy_url")
        val ACTIVE_PERSON_ID = longPreferencesKey("active_person_id")
        val TASBEEH_DAILY_COUNT = intPreferencesKey("tasbeeh_daily_count")
        val TASBEEH_LIFETIME_COUNT = longPreferencesKey("tasbeeh_lifetime_count")
        val TASBEEH_LAST_EPOCH_DAY = longPreferencesKey("tasbeeh_last_epoch_day")
        val TASBEEH_SELECTED_PHRASE = stringPreferencesKey("tasbeeh_selected_phrase")
        val TASBEEH_SESSION_COUNT = intPreferencesKey("tasbeeh_session_count")
        val TASBEEH_TARGET_COUNT = intPreferencesKey("tasbeeh_target_count")
        val TASBEEH_HAPTICS = booleanPreferencesKey("tasbeeh_haptics")
    }

    val settingsFlow: Flow<AppSettings> = context.mueenDataStore.data.map { prefs ->
        val today = MasteryCalculator.currentEpochDay()
        val lastDay = prefs[Keys.TASBEEH_LAST_EPOCH_DAY] ?: 0L
        val dailyCount = if (lastDay == today) (prefs[Keys.TASBEEH_DAILY_COUNT] ?: 0) else 0
        AppSettings(
            teacherName = prefs[Keys.TEACHER_NAME] ?: "",
            halqahName = prefs[Keys.HALQAH_NAME] ?: "",
            recitationProxyUrl = prefs[Keys.RECITATION_PROXY_URL] ?: "",
            activePersonId = prefs[Keys.ACTIVE_PERSON_ID] ?: -1L,
            tasbeehDailyCount = dailyCount,
            tasbeehLifetimeCount = prefs[Keys.TASBEEH_LIFETIME_COUNT] ?: 0L,
            tasbeehLastEpochDay = lastDay,
            tasbeehSelectedPhraseId = prefs[Keys.TASBEEH_SELECTED_PHRASE]
                ?: TasbeehPhrase.defaultPhrases.first().id,
            tasbeehCurrentSessionCount = prefs[Keys.TASBEEH_SESSION_COUNT] ?: 0,
            tasbeehTargetCount = prefs[Keys.TASBEEH_TARGET_COUNT] ?: 33,
            tasbeehHapticsEnabled = prefs[Keys.TASBEEH_HAPTICS] ?: true
        )
    }

    suspend fun saveHalqahSettings(teacherName: String, halqahName: String) {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.TEACHER_NAME] = teacherName.trim()
            prefs[Keys.HALQAH_NAME] = halqahName.trim()
        }
    }

    suspend fun saveRecitationProxyUrl(url: String) {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.RECITATION_PROXY_URL] = url.trim()
        }
    }

    suspend fun setActivePersonId(personId: Long) {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PERSON_ID] = personId
        }
    }

    suspend fun incrementTasbeeh() {
        val today = MasteryCalculator.currentEpochDay()
        context.mueenDataStore.edit { prefs ->
            val lastDay = prefs[Keys.TASBEEH_LAST_EPOCH_DAY] ?: 0L
            val daily = if (lastDay == today) (prefs[Keys.TASBEEH_DAILY_COUNT] ?: 0) else 0
            prefs[Keys.TASBEEH_DAILY_COUNT] = daily + 1
            prefs[Keys.TASBEEH_LIFETIME_COUNT] = (prefs[Keys.TASBEEH_LIFETIME_COUNT] ?: 0L) + 1L
            prefs[Keys.TASBEEH_LAST_EPOCH_DAY] = today
            prefs[Keys.TASBEEH_SESSION_COUNT] = (prefs[Keys.TASBEEH_SESSION_COUNT] ?: 0) + 1
        }
    }

    suspend fun resetTasbeehSession() {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.TASBEEH_SESSION_COUNT] = 0
        }
    }

    suspend fun selectTasbeehPhrase(phraseId: String, defaultTarget: Int) {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.TASBEEH_SELECTED_PHRASE] = phraseId
            prefs[Keys.TASBEEH_TARGET_COUNT] = defaultTarget
            prefs[Keys.TASBEEH_SESSION_COUNT] = 0
        }
    }

    suspend fun setTasbeehTarget(target: Int) {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.TASBEEH_TARGET_COUNT] = target.coerceAtLeast(1)
        }
    }

    suspend fun setTasbeehHaptics(enabled: Boolean) {
        context.mueenDataStore.edit { prefs ->
            prefs[Keys.TASBEEH_HAPTICS] = enabled
        }
    }
}
