package com.example.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ai.InferenceBackendPreference
import com.example.core.ai.LlmRuntimeConfig
import com.example.core.ai.LocalAiEngine
import com.example.core.ai.LocalAiRuntimeTelemetry
import com.example.core.ai.LocalModelBenchmarkResult
import com.example.core.ai.LocalModelSpec
import com.example.core.ai.LocalModelStatus
import com.example.core.ai.ResponseLengthPreset
import com.example.core.ai.TemperaturePreset
import com.example.core.common.CryptoBackupManager
import com.example.core.common.CurrencyUnit
import com.example.core.database.BackupRepository
import com.example.core.database.PreferencesDataStore
import com.example.core.database.ProfileSettingsRepository
import com.example.core.database.ReminderRepository
import com.example.core.database.UserProfileEntity
import com.example.core.database.UserSecurityAndAiPrefs
import com.example.core.design.ThemeMode
import com.example.core.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SettingsUiState(
    val profile: UserProfileEntity = UserProfileEntity(),
    val prefs: UserSecurityAndAiPrefs = UserSecurityAndAiPrefs(),
    val lastBackupAtMillis: Long? = null,
    val candidateModels: List<LocalModelSpec> = emptyList(),
    val modelStatus: LocalModelStatus? = null,
    val runtimeTelemetry: LocalAiRuntimeTelemetry = LocalAiRuntimeTelemetry(),
    val benchmarkResult: LocalModelBenchmarkResult? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val profileSettingsRepository: ProfileSettingsRepository,
    private val preferencesDataStore: PreferencesDataStore,
    private val backupRepository: BackupRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler,
    private val localAiEngine: LocalAiEngine
) : ViewModel() {

    private val modelStatus = MutableStateFlow<LocalModelStatus?>(null)
    private val benchmarkResult = MutableStateFlow<LocalModelBenchmarkResult?>(null)
    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    init {
        refreshModelStatus()
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        profileSettingsRepository.observeProfile(),
        profileSettingsRepository.observeSettings(),
        preferencesDataStore.prefsFlow,
        modelStatus,
        localAiEngine.languageModelEngine.runtimeTelemetryFlow,
        benchmarkResult,
        isBusy,
        statusMessage
    ) { values ->
        val profile = values[0] as? UserProfileEntity ?: UserProfileEntity()
        val dbSettings = values[1] as? com.example.core.database.AppSettingsEntity
        val prefs = values[2] as UserSecurityAndAiPrefs
        val mStatus = values[3] as? LocalModelStatus
        val telemetry = values[4] as LocalAiRuntimeTelemetry
        val bench = values[5] as? LocalModelBenchmarkResult
        val busy = values[6] as Boolean
        val msg = values[7] as? String

        SettingsUiState(
            profile = profile,
            prefs = prefs,
            lastBackupAtMillis = dbSettings?.lastBackupAtMillis,
            candidateModels = localAiEngine.languageModelEngine.getCandidateModels(),
            modelStatus = mStatus,
            runtimeTelemetry = telemetry,
            benchmarkResult = bench,
            isBusy = busy,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(
            candidateModels = localAiEngine.languageModelEngine.getCandidateModels()
        )
    )

    fun refreshModelStatus() {
        viewModelScope.launch {
            val prefs = preferencesDataStore.getSnapshot()
            modelStatus.value = localAiEngine.languageModelEngine.inspectModelStatus(prefs.localModelPath)
        }
    }

    fun updateProfile(displayName: String, roleLabel: String, dailyAvailableMinutes: Int) {
        viewModelScope.launch {
            val current = profileSettingsRepository.getProfileSync()
            profileSettingsRepository.updateProfile(
                current.copy(
                    displayName = displayName.trim().ifBlank { "کاربر گرامی" },
                    roleLabel = roleLabel.trim().ifBlank { "برنامه‌ریزی شخصی" },
                    dailyAvailableMinutes = dailyAvailableMinutes.coerceIn(60, 960),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            statusMessage.value = "پروفایل کاربری به‌روزرسانی شد."
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesDataStore.setThemeMode(mode) }
    }

    fun setCurrencyUnit(unit: CurrencyUnit) {
        viewModelScope.launch { preferencesDataStore.setCurrencyUnit(unit) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setNotificationsEnabled(enabled) }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setAutoBackupEnabled(enabled)
            reminderScheduler.ensurePeriodicWorkers(enabled)
        }
    }

    fun setPin(pin: String) {
        if (pin.length < 4) {
            statusMessage.value = "رمز پین باید حداقل ۴ رقم باشد."
            return
        }
        viewModelScope.launch {
            val hashed = CryptoBackupManager.hashPin(pin)
            preferencesDataStore.setPin(hashed.hashBase64, hashed.saltBase64)
            statusMessage.value = "قفل پین محلی فعال شد."
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            preferencesDataStore.disablePin()
            statusMessage.value = "قفل پین غیرفعال شد."
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setBiometricEnabled(enabled) }
    }

    fun setAiBackendPreference(pref: InferenceBackendPreference) {
        viewModelScope.launch {
            preferencesDataStore.setAiBackendPreference(pref.name)
            statusMessage.value = "پردازشگر مدل به ${pref.labelFa} تغییر یافت (در بارگذاری بعدی اعمال می‌شود)."
        }
    }

    fun setAiContextSizeTokens(tokens: Int) {
        viewModelScope.launch { preferencesDataStore.setAiContextSizeTokens(tokens) }
    }

    fun setAiMaxResponseLength(preset: ResponseLengthPreset) {
        viewModelScope.launch { preferencesDataStore.setAiMaxResponseLength(preset.name) }
    }

    fun setAiTemperaturePreset(preset: TemperaturePreset) {
        viewModelScope.launch { preferencesDataStore.setAiTemperaturePreset(preset.name) }
    }

    fun exportEncryptedBackupToUri(context: Context, uri: Uri, passphrase: String) {
        viewModelScope.launch {
            isBusy.value = true
            try {
                val encrypted = backupRepository.exportEncryptedBackup(passphrase)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encrypted.toByteArray(Charsets.UTF_8))
                    } ?: error("امکان نوشتن در مسیر انتخاب‌شده وجود ندارد.")
                }
                statusMessage.value = "نسخه پشتیبان رمزنگاری‌شده با موفقیت ذخیره شد."
            } catch (e: Exception) {
                statusMessage.value = "خطا در تهیه پشتیبان: ${e.message ?: "نامشخص"}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun importEncryptedBackupFromUri(context: Context, uri: Uri, passphrase: String) {
        viewModelScope.launch {
            isBusy.value = true
            try {
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("امکان خواندن فایل پشتیبان وجود ندارد.")
                }
                backupRepository.importEncryptedBackup(content, passphrase)
                val restoredReminders = reminderRepository.getEnabledSync()
                restoredReminders.forEach { reminderScheduler.scheduleReminder(it) }
                statusMessage.value = "اطلاعات و یادآورها با موفقیت از پشتیبان رمزنگاری‌شده بازیابی شدند."
            } catch (_: Exception) {
                statusMessage.value = "بازیابی ناموفق بود؛ رمز عبور پشتیبان یا ساختار فایل صحیح نیست."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun importLocalAiModel(uri: Uri) {
        viewModelScope.launch {
            isBusy.value = true
            val res = localAiEngine.languageModelEngine.importLocalModelFromUri(uri)
            res.fold(
                onSuccess = { path ->
                    preferencesDataStore.setLocalModelPath(path)
                    benchmarkResult.value = null
                    refreshModelStatus()
                    statusMessage.value = "فایل مدل با موفقیت وارد شد؛ اکنون می‌توانید بارگذاری و تست پاسخ را اجرا کنید."
                },
                onFailure = { err ->
                    statusMessage.value = "وارد کردن مدل ناموفق بود: ${err.message}"
                }
            )
            isBusy.value = false
        }
    }

    fun loadLocalAiModel() {
        viewModelScope.launch {
            isBusy.value = true
            val prefs = preferencesDataStore.getSnapshot()
            val path = prefs.localModelPath
            val config = buildRuntimeConfig(prefs)
            val res = localAiEngine.languageModelEngine.loadModel(path, config)
            res.fold(
                onSuccess = { info ->
                    val note = info.fallbackNoteFa?.let { " ($it)" }.orEmpty()
                    statusMessage.value = "مدل ${info.modelName} روی ${info.activeBackendLabel} در ${info.loadTimeMs}ms بارگذاری شد$note."
                },
                onFailure = { err ->
                    statusMessage.value = "بارگذاری مدل ناموفق بود: ${err.message}"
                }
            )
            refreshModelStatus()
            isBusy.value = false
        }
    }

    fun unloadLocalAiModel() {
        viewModelScope.launch {
            isBusy.value = true
            localAiEngine.languageModelEngine.unloadModel()
            refreshModelStatus()
            statusMessage.value = "مدل از حافظه رم تخلیه شد."
            isBusy.value = false
        }
    }

    fun removeLocalAiModel() {
        viewModelScope.launch {
            isBusy.value = true
            val currentPath = uiState.value.prefs.localModelPath
            localAiEngine.languageModelEngine.removeImportedModel(currentPath)
            preferencesDataStore.setLocalModelPath("")
            benchmarkResult.value = null
            refreshModelStatus()
            statusMessage.value = "فایل مدل زبانی محلی حذف شد."
            isBusy.value = false
        }
    }

    fun runLocalModelBenchmark() {
        viewModelScope.launch {
            isBusy.value = true
            val prefs = preferencesDataStore.getSnapshot()
            val res = localAiEngine.languageModelEngine.runBenchmark(
                modelPath = prefs.localModelPath,
                config = buildRuntimeConfig(prefs)
            )
            benchmarkResult.value = res
            refreshModelStatus()
            statusMessage.value = if (res.success) {
                "تست و بنچمارک مدل با موفقیت انجام شد."
            } else {
                "تست مدل ناموفق بود: ${res.errorReasonFa}"
            }
            isBusy.value = false
        }
    }

    private fun buildRuntimeConfig(prefs: UserSecurityAndAiPrefs): LlmRuntimeConfig {
        return LlmRuntimeConfig(
            backendPreference = InferenceBackendPreference.entries.find { it.name == prefs.aiBackendPreference }
                ?: InferenceBackendPreference.AUTO,
            contextSizeTokens = prefs.aiContextSizeTokens,
            responseLength = ResponseLengthPreset.entries.find { it.name == prefs.aiMaxResponseLength }
                ?: ResponseLengthPreset.MEDIUM,
            temperaturePreset = TemperaturePreset.entries.find { it.name == prefs.aiTemperaturePreset }
                ?: TemperaturePreset.BALANCED
        )
    }

    fun clearAllPersonalData(context: Context? = null) {
        viewModelScope.launch {
            isBusy.value = true
            reminderRepository.getEnabledSync().forEach { reminderScheduler.cancelReminder(it.id) }
            reminderScheduler.ensurePeriodicWorkers(autoBackupEnabled = false)
            localAiEngine.languageModelEngine.removeImportedModel(uiState.value.prefs.localModelPath)
            context?.let { ctx ->
                withContext(Dispatchers.IO) {
                    File(ctx.filesDir, "auto_backups").deleteRecursively()
                }
            }
            backupRepository.clearAllPersonalData()
            benchmarkResult.value = null
            refreshModelStatus()
            statusMessage.value = "تمامی داده‌های شخصی و فایل‌های پشتیبان از دستگاه پاک‌سازی شدند."
            isBusy.value = false
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    class Factory(
        private val profileSettingsRepository: ProfileSettingsRepository,
        private val preferencesDataStore: PreferencesDataStore,
        private val backupRepository: BackupRepository,
        private val reminderRepository: ReminderRepository,
        private val reminderScheduler: ReminderScheduler,
        private val localAiEngine: LocalAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                profileSettingsRepository,
                preferencesDataStore,
                backupRepository,
                reminderRepository,
                reminderScheduler,
                localAiEngine
            ) as T
        }
    }
}
