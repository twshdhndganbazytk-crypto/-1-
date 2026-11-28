package com.example.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.common.CurrencyUnit
import com.example.core.design.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "zendegiyar_prefs")

data class UserSecurityAndAiPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencyUnit: CurrencyUnit = CurrencyUnit.TOMAN,
    val notificationsEnabled: Boolean = true,
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometricEnabled: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val localModelPath: String = "",
    val aiAllowTasksAccess: Boolean = true,
    val aiAllowFinanceAccess: Boolean = true,
    val aiAllowGoalsAccess: Boolean = true,
    val aiAllowHabitsAccess: Boolean = true,
    val aiBackendPreference: String = "AUTO", // AUTO, CPU, GPU
    val aiContextSizeTokens: Int = 2048,
    val aiMaxResponseLength: String = "MEDIUM", // SHORT, MEDIUM, LONG
    val aiTemperaturePreset: String = "BALANCED", // PRECISE, BALANCED, CREATIVE
    val aiUseKnowledgeDocs: Boolean = true
)

class PreferencesDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CURRENCY_UNIT = stringPreferencesKey("currency_unit")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val LOCAL_MODEL_PATH = stringPreferencesKey("local_model_path")
        val AI_ALLOW_TASKS = booleanPreferencesKey("ai_allow_tasks")
        val AI_ALLOW_FINANCE = booleanPreferencesKey("ai_allow_finance")
        val AI_ALLOW_GOALS = booleanPreferencesKey("ai_allow_goals")
        val AI_ALLOW_HABITS = booleanPreferencesKey("ai_allow_habits")
        val AI_BACKEND_PREF = stringPreferencesKey("ai_backend_pref")
        val AI_CONTEXT_SIZE = intPreferencesKey("ai_context_size")
        val AI_MAX_RESPONSE_LEN = stringPreferencesKey("ai_max_response_len")
        val AI_TEMPERATURE_PRESET = stringPreferencesKey("ai_temperature_preset")
        val AI_USE_KNOWLEDGE_DOCS = booleanPreferencesKey("ai_use_knowledge_docs")
    }

    val prefsFlow: Flow<UserSecurityAndAiPrefs> = context.dataStore.data.map { prefs ->
        UserSecurityAndAiPrefs(
            themeMode = ThemeMode.entries.find { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM,
            currencyUnit = CurrencyUnit.entries.find { it.name == prefs[Keys.CURRENCY_UNIT] } ?: CurrencyUnit.TOMAN,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
            localModelPath = prefs[Keys.LOCAL_MODEL_PATH] ?: "",
            aiAllowTasksAccess = prefs[Keys.AI_ALLOW_TASKS] ?: true,
            aiAllowFinanceAccess = prefs[Keys.AI_ALLOW_FINANCE] ?: true,
            aiAllowGoalsAccess = prefs[Keys.AI_ALLOW_GOALS] ?: true,
            aiAllowHabitsAccess = prefs[Keys.AI_ALLOW_HABITS] ?: true,
            aiBackendPreference = prefs[Keys.AI_BACKEND_PREF] ?: "AUTO",
            aiContextSizeTokens = prefs[Keys.AI_CONTEXT_SIZE] ?: 2048,
            aiMaxResponseLength = prefs[Keys.AI_MAX_RESPONSE_LEN] ?: "MEDIUM",
            aiTemperaturePreset = prefs[Keys.AI_TEMPERATURE_PRESET] ?: "BALANCED",
            aiUseKnowledgeDocs = prefs[Keys.AI_USE_KNOWLEDGE_DOCS] ?: true
        )
    }

    suspend fun getSnapshot(): UserSecurityAndAiPrefs = prefsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setCurrencyUnit(unit: CurrencyUnit) {
        context.dataStore.edit { it[Keys.CURRENCY_UNIT] = unit.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setPin(hash: String, salt: String) {
        context.dataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_HASH] = hash
            it[Keys.PIN_SALT] = salt
        }
    }

    suspend fun disablePin() {
        context.dataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_HASH] = ""
            it[Keys.PIN_SALT] = ""
            it[Keys.BIOMETRIC_ENABLED] = false
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setLocalModelPath(path: String) {
        context.dataStore.edit { it[Keys.LOCAL_MODEL_PATH] = path }
    }

    suspend fun setAiBackendPreference(backend: String) {
        context.dataStore.edit { it[Keys.AI_BACKEND_PREF] = backend }
    }

    suspend fun setAiContextSizeTokens(tokens: Int) {
        context.dataStore.edit { it[Keys.AI_CONTEXT_SIZE] = tokens.coerceIn(512, 8192) }
    }

    suspend fun setAiMaxResponseLength(preset: String) {
        context.dataStore.edit { it[Keys.AI_MAX_RESPONSE_LEN] = preset }
    }

    suspend fun setAiTemperaturePreset(preset: String) {
        context.dataStore.edit { it[Keys.AI_TEMPERATURE_PRESET] = preset }
    }

    suspend fun setAiUseKnowledgeDocs(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AI_USE_KNOWLEDGE_DOCS] = enabled }
    }

    suspend fun setAiPermissions(
        tasks: Boolean,
        finance: Boolean,
        goals: Boolean,
        habits: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.AI_ALLOW_TASKS] = tasks
            it[Keys.AI_ALLOW_FINANCE] = finance
            it[Keys.AI_ALLOW_GOALS] = goals
            it[Keys.AI_ALLOW_HABITS] = habits
        }
    }

    suspend fun clearSecurityAndModelPrefs() {
        context.dataStore.edit { it.clear() }
    }
}
