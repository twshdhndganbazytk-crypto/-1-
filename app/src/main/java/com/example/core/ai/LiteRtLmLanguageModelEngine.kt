package com.example.core.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Debug
import com.example.core.database.AiConversationMessageEntity
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device LLM runtime powered by Google's official LiteRT-LM Kotlin SDK.
 * Strictly offline (zero network permissions/downloads), single-thread executor owned,
 * supports CPU/GPU with automatic GPU-to-CPU fallback, streaming token emission,
 * cancellation, memory protection, and honest status/telemetry reporting.
 */
class LiteRtLmLanguageModelEngine(
    private val context: Context
) : LocalLanguageModelEngine {

    private val engineExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ZendegiYar-LiteRT-LM").apply { isDaemon = true }
    }
    private val engineDispatcher = engineExecutor.asCoroutineDispatcher()
    private val engineMutex = Mutex()
    private val engineScope = CoroutineScope(SupervisorJob() + engineDispatcher)

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedModelPath: String? = null
    private var loadedBackendPref: InferenceBackendPreference? = null
    private var activeBackendLabel: String? = null
    private var activeConversationKey: Long? = null
    private var activeSystemInstruction: String? = null
    private var activeSamplerKey: String? = null

    private val isGeneratingFlag = AtomicBoolean(false)
    private val cancelRequestedFlag = AtomicBoolean(false)

    private val _telemetry = MutableStateFlow(LocalAiRuntimeTelemetry())
    override val runtimeTelemetryFlow: StateFlow<LocalAiRuntimeTelemetry> = _telemetry.asStateFlow()

    override fun getCandidateModels(): List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "qwen2_5_1_5b_int4",
            name = "Qwen2.5-1.5B-Instruct (INT4)",
            family = "Qwen 2.5",
            parameterCount = "1.5B",
            license = "Apache-2.0",
            approximateSizeMb = 1050,
            estimatedRamMb = 1900,
            minDeviceRamMb = 4096,
            contextWindowTokens = 4096,
            requiredAbi = "arm64-v8a",
            formatRequirement = ".litertlm",
            persianScore = "بسیار خوب (متعادل‌ترین گزینه)",
            reasoningScore = "خوب",
            mathAndCodingScore = "خوب (پشتیبانی قوی از Kotlin/Python و ریاضی پایه)",
            persianQualityNote = "بهترین توازن بین کیفیت زبان فارسی، دستورپذیری، کدنویسی و مصرف حافظه برای گوشی‌های ۴ تا ۶ گیگابایت رم.",
            recommendedSourceFa = "مخزن litert-community در Hugging Face (فایل .litertlm)"
        ),
        LocalModelSpec(
            id = "gemma_4_e2b_it",
            name = "Gemma-4-E2B-it (INT4/PLE)",
            family = "Gemma 4",
            parameterCount = "2.3B Effective",
            license = "Gemma Terms of Use",
            approximateSizeMb = 2580,
            estimatedRamMb = 2200,
            minDeviceRamMb = 6144,
            contextWindowTokens = 8192,
            requiredAbi = "arm64-v8a",
            formatRequirement = ".litertlm",
            persianScore = "عالی",
            reasoningScore = "بسیار خوب",
            mathAndCodingScore = "بسیار خوب",
            persianQualityNote = "قوی‌ترین کیفیت استدلال، آموزش گام‌به‌گام و زبان فارسی در دستگاه‌های ۶ و ۸ گیگابایت رم به بالا با mmap هوشمند.",
            recommendedSourceFa = "litert-community/gemma-4-E2B-it-litert-lm (gemma-4-E2B-it.litertlm)"
        ),
        LocalModelSpec(
            id = "gemma_3_1b_it",
            name = "Gemma-3-1B-IT (INT4)",
            family = "Gemma 3",
            parameterCount = "1.0B",
            license = "Gemma Terms of Use",
            approximateSizeMb = 580,
            estimatedRamMb = 1250,
            minDeviceRamMb = 4096,
            contextWindowTokens = 4096,
            requiredAbi = "arm64-v8a",
            formatRequirement = ".litertlm",
            persianScore = "متوسط تا خوب",
            reasoningScore = "متوسط",
            mathAndCodingScore = "پایه تا متوسط",
            persianQualityNote = "حجم کم و سرعت بالا در پردازنده موبایل؛ مناسب گوشی‌های اقتصادی ۴ گیگابایت رم.",
            recommendedSourceFa = "litert-community/Gemma3-1B-IT (فایل .litertlm)"
        ),
        LocalModelSpec(
            id = "qwen3_4b_int4",
            name = "Qwen3-4B-Instruct (INT4)",
            family = "Qwen 3",
            parameterCount = "4.0B",
            license = "Apache-2.0",
            approximateSizeMb = 2500,
            estimatedRamMb = 4200,
            minDeviceRamMb = 8192,
            contextWindowTokens = 4096,
            requiredAbi = "arm64-v8a",
            formatRequirement = ".litertlm",
            persianScore = "عالی",
            reasoningScore = "عالی",
            mathAndCodingScore = "عالی",
            persianQualityNote = "کیفیت بسیار بالا در ریاضیات، استدلال و برنامه‌نویسی؛ فقط مناسب گوشی‌های پرچم‌دار ۸ تا ۱۲ گیگابایت رم.",
            recommendedSourceFa = "litert-community/Qwen3-4B (فایل .litertlm)"
        ),
        LocalModelSpec(
            id = "qwen3_0_6b_int4",
            name = "Qwen3-0.6B (INT4)",
            family = "Qwen 3",
            parameterCount = "0.6B",
            license = "Apache-2.0",
            approximateSizeMb = 450,
            estimatedRamMb = 900,
            minDeviceRamMb = 3072,
            contextWindowTokens = 4096,
            requiredAbi = "arm64-v8a",
            formatRequirement = ".litertlm",
            persianScore = "پایه",
            reasoningScore = "پایه",
            mathAndCodingScore = "پایه",
            persianQualityNote = "بسیار سبک و سریع برای تست یا دستگاه‌های کم‌حافظه، اما دانش عمومی محدودتری دارد.",
            recommendedSourceFa = "litert-community/Qwen3-0.6B (Qwen3-0.6B.litertlm)"
        )
    )

    private fun readDeviceMemoryMb(): Pair<Long, Long> {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            val totalMb = info.totalMem / (1024L * 1024L)
            val availMb = info.availMem / (1024L * 1024L)
            totalMb to availMb
        } catch (_: Exception) {
            0L to 0L
        }
    }

    private fun estimateRamNeedMb(fileSizeMb: Long): Long {
        return ((fileSizeMb * 1.30) + 450).toLong().coerceAtLeast(800L)
    }

    private fun updateTelemetryMemory(mutate: (LocalAiRuntimeTelemetry) -> LocalAiRuntimeTelemetry = { it }) {
        val (totalRam, availRam) = readDeviceMemoryMb()
        val nativeHeapMb = runCatching { Debug.getNativeHeapAllocatedSize() / (1024L * 1024L) }.getOrDefault(0L)
        _telemetry.update { current ->
            mutate(
                current.copy(
                    deviceTotalRamMb = totalRam,
                    deviceAvailableRamMb = availRam,
                    nativeHeapAllocatedMb = nativeHeapMb
                )
            )
        }
    }

    override suspend fun inspectModelStatus(configuredPath: String): LocalModelStatus =
        withContext(Dispatchers.IO) {
            val (totalRamMb, availRamMb) = readDeviceMemoryMb()
            val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
            val isArm64 = abis.any { it.contains("arm64", ignoreCase = true) }

            val candidateFile = when {
                configuredPath.isNotBlank() && File(configuredPath).exists() -> File(configuredPath)
                else -> findAnyLocalModelFile()
            }

            if (candidateFile == null || !candidateFile.exists() || candidateFile.length() < MIN_MODEL_BYTES) {
                updateTelemetryMemory {
                    it.copy(
                        isModelLoaded = engine != null,
                        loadedModelName = loadedModelPath?.let { p -> File(p).name },
                        loadedModelPath = loadedModelPath
                    )
                }
                return@withContext LocalModelStatus.Unavailable(
                    reasonFa = "هیچ فایل مدل زبانی (.litertlm) در حافظه خصوصی برنامه نصب نشده است. برای عملکرد آفلاین و سبک ماندن فایل نصبی، فایل مدل را از بخش مدیریت مدل به صورت محلی وارد کنید.",
                    deviceTotalRamMb = totalRamMb,
                    deviceAvailableRamMb = availRamMb,
                    supportedAbis = abis
                )
            }

            val formatCheck = validateModelFileFormat(candidateFile)
            if (formatCheck.isFailure) {
                return@withContext LocalModelStatus.Unavailable(
                    reasonFa = formatCheck.exceptionOrNull()?.message ?: "فرمت فایل مدل معتبر نیست.",
                    deviceTotalRamMb = totalRamMb,
                    deviceAvailableRamMb = availRamMb,
                    supportedAbis = abis
                )
            }

            if (!isArm64) {
                return@withContext LocalModelStatus.Unavailable(
                    reasonFa = "پردازنده این دستگاه (${abis.joinToString()}) از اجرای arm64-v8a برای LiteRT-LM پشتیبانی نمی‌کند.",
                    deviceTotalRamMb = totalRamMb,
                    deviceAvailableRamMb = availRamMb,
                    supportedAbis = abis
                )
            }

            if (totalRamMb in 1 until 3000L) {
                return@withContext LocalModelStatus.Unavailable(
                    reasonFa = "رم کل دستگاه ($totalRamMb مگابایت) کمتر از حداقل لازم برای اجرای مدل زبانی آفلاین است.",
                    deviceTotalRamMb = totalRamMb,
                    deviceAvailableRamMb = availRamMb,
                    supportedAbis = abis
                )
            }

            val fileSizeMb = candidateFile.length() / (1024L * 1024L)
            val estRam = estimateRamNeedMb(fileSizeMb)
            val isLoaded = engine != null && loadedModelPath == candidateFile.absolutePath

            updateTelemetryMemory {
                it.copy(
                    isModelLoaded = isLoaded,
                    loadedModelPath = loadedModelPath,
                    loadedModelName = loadedModelPath?.let { p -> File(p).name },
                    activeBackendLabel = activeBackendLabel
                )
            }

            LocalModelStatus.Available(
                modelName = candidateFile.name,
                filePath = candidateFile.absolutePath,
                fileSizeMb = fileSizeMb,
                formatLabel = if (candidateFile.name.endsWith(".litertlm", ignoreCase = true)) ".litertlm" else ".task",
                estimatedRamMb = estRam,
                deviceTotalRamMb = totalRamMb,
                deviceAvailableRamMb = availRamMb,
                isLoadedInMemory = isLoaded,
                activeBackendLabel = if (isLoaded) activeBackendLabel else null,
                lastLoadTimeMs = _telemetry.value.lastLoadTimeMs,
                lastInferenceTimeMs = _telemetry.value.lastInferenceTimeMs,
                lastTokensPerSecond = _telemetry.value.lastTokensPerSecond,
                lastMemoryDeltaMb = _telemetry.value.lastMemoryDeltaMb
            )
        }

    private fun modelsDir(): File = File(context.filesDir, "models").apply { mkdirs() }

    private fun findAnyLocalModelFile(): File? {
        return modelsDir().listFiles()
            ?.firstOrNull {
                it.isFile && (
                    it.name.endsWith(".litertlm", ignoreCase = true) ||
                        it.name.endsWith(".task", ignoreCase = true)
                    )
            }
    }

    override suspend fun importLocalModelFromUri(uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawName = resolveDisplayName(uri)
                if (rawName.endsWith(".gguf", ignoreCase = true)) {
                    error("فایل‌های GGUF به‌صورت مستقیم توسط LiteRT-LM پشتیبانی نمی‌شوند. لطفاً نسخه .litertlm مدل را انتخاب کنید.")
                }
                val fileName = rawName
                    .takeIf { it.endsWith(".litertlm", ignoreCase = true) || it.endsWith(".task", ignoreCase = true) }
                    ?: "local_model.litertlm"

                // Remove older models before replacing to save storage
                unloadModel()
                modelsDir().listFiles()?.forEach { old -> runCatching { old.delete() } }

                val dest = File(modelsDir(), fileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("دسترسی به فایل انتخاب‌شده امکان‌پذیر نیست.")

                if (dest.length() < MIN_MODEL_BYTES) {
                    dest.delete()
                    error("حجم فایل انتخاب‌شده بسیار کم است و یک مدل زبانی معتبر محسوب نمی‌شود.")
                }

                val validation = validateModelFileFormat(dest)
                if (validation.isFailure) {
                    dest.delete()
                    throw validation.exceptionOrNull()!!
                }
                dest.absolutePath
            }
        }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "local_model.litertlm"
    }

    override suspend fun removeImportedModel(path: String) {
        unloadModel()
        withContext(Dispatchers.IO) {
            if (path.isNotBlank()) {
                runCatching { File(path).delete() }
            }
            modelsDir().listFiles()?.forEach { runCatching { it.delete() } }
            _telemetry.update {
                it.copy(
                    isModelLoaded = false,
                    loadedModelName = null,
                    loadedModelPath = null,
                    activeBackendLabel = null,
                    lastLoadTimeMs = null,
                    lastInferenceTimeMs = null,
                    lastTokensPerSecond = null,
                    lastMemoryDeltaMb = null,
                    lastErrorFa = null
                )
            }
        }
    }

    override suspend fun loadModel(
        modelPath: String,
        config: LlmRuntimeConfig
    ): Result<LoadedModelInfo> = withContext(engineDispatcher) {
        engineMutex.withLock {
            runCatching {
                ensureEngineLoadedLocked(modelPath, config)
            }.onFailure { err ->
                updateTelemetryMemory {
                    it.copy(
                        isLoading = false,
                        isModelLoaded = false,
                        lastErrorFa = err.message ?: "خطا در بارگذاری مدل LiteRT-LM"
                    )
                }
            }
        }
    }

    private suspend fun ensureEngineLoadedLocked(
        modelPath: String,
        config: LlmRuntimeConfig
    ): LoadedModelInfo {
        val file = File(modelPath)
        if (!file.exists() || file.length() < MIN_MODEL_BYTES) {
            error("فایل مدل در مسیر مشخص‌شده یافت نشد یا ناقص است.")
        }
        validateModelFileFormat(file).getOrThrow()

        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        if (abis.isNotEmpty() && abis.none { it.contains("arm64", ignoreCase = true) }) {
            error("معماری دستگاه (${abis.joinToString()}) از LiteRT-LM arm64-v8a پشتیبانی نمی‌کند.")
        }

        val (totalRamMb, availRamMb) = readDeviceMemoryMb()
        val fileSizeMb = file.length() / (1024L * 1024L)
        val estRamMb = estimateRamNeedMb(fileSizeMb)
        if (availRamMb in 1 until 550L) {
            error("حافظه رم آزاد فعلی ($availRamMb مگابایت) برای بارگذاری ایمن مدل کافی نیست؛ لطفاً برنامه‌های پس‌زمینه را ببندید.")
        }

        val alreadyLoadedSame = engine != null &&
            loadedModelPath == file.absolutePath &&
            (loadedBackendPref == config.backendPreference || config.backendPreference == InferenceBackendPreference.AUTO)

        if (alreadyLoadedSame) {
            return LoadedModelInfo(
                modelName = file.name,
                filePath = file.absolutePath,
                fileSizeMb = fileSizeMb,
                activeBackendLabel = activeBackendLabel ?: "CPU",
                loadTimeMs = _telemetry.value.lastLoadTimeMs ?: 0L,
                estimatedRamMb = estRamMb
            )
        }

        releaseEngineLocked()
        updateTelemetryMemory { it.copy(isLoading = true, lastErrorFa = null) }

        runCatching { Engine.setNativeMinLogSeverity(LogSeverity.ERROR) }

        val attemptBackends: List<Pair<Backend, String>> = when (config.backendPreference) {
            InferenceBackendPreference.CPU -> listOf(Backend.CPU() to "CPU")
            InferenceBackendPreference.GPU -> listOf(Backend.GPU() to "GPU", Backend.CPU() to "CPU (بازگشت از GPU)")
            InferenceBackendPreference.AUTO -> listOf(Backend.GPU() to "GPU", Backend.CPU() to "CPU (بازگشت خودکار)")
        }

        var lastException: Throwable? = null
        var fallbackNote: String? = null
        val t0 = System.currentTimeMillis()

        for ((index, candidate) in attemptBackends.withIndex()) {
            val (backendObj, label) = candidate
            var candidateEngine: Engine? = null
            try {
                val engineConfig = EngineConfig(
                    modelPath = file.absolutePath,
                    backend = backendObj,
                    cacheDir = context.cacheDir.path
                )
                candidateEngine = Engine(engineConfig)
                candidateEngine.initialize()
                val loadMs = System.currentTimeMillis() - t0
                engine = candidateEngine
                loadedModelPath = file.absolutePath
                loadedBackendPref = config.backendPreference
                activeBackendLabel = label
                activeConversationKey = null
                activeSystemInstruction = null
                activeSamplerKey = null

                updateTelemetryMemory {
                    it.copy(
                        isLoading = false,
                        isModelLoaded = true,
                        loadedModelName = file.name,
                        loadedModelPath = file.absolutePath,
                        activeBackendLabel = label,
                        lastLoadTimeMs = loadMs,
                        lastErrorFa = fallbackNote
                    )
                }

                return LoadedModelInfo(
                    modelName = file.name,
                    filePath = file.absolutePath,
                    fileSizeMb = fileSizeMb,
                    activeBackendLabel = label,
                    loadTimeMs = loadMs,
                    estimatedRamMb = estRamMb,
                    fallbackNoteFa = fallbackNote
                )
            } catch (t: Throwable) {
                lastException = t
                // Do NOT call close() on an Engine whose initialize() threw (LiteRT-LM contract)
                candidateEngine = null
                if (index == 0 && attemptBackends.size > 1) {
                    fallbackNote = "شتاب‌دهنده GPU پشتیبانی نشد (${t.message ?: "خطای OpenCL/GPU"})؛ اجرا روی CPU."
                }
            }
        }

        updateTelemetryMemory {
            it.copy(
                isLoading = false,
                isModelLoaded = false,
                lastErrorFa = lastException?.message ?: "عدم موفقیت در بارگذاری مدل LiteRT-LM"
            )
        }
        throw lastException ?: IllegalStateException("خطا در راه‌اندازی LiteRT-LM")
    }

    private suspend fun releaseEngineLocked() {
        while (isGeneratingFlag.get()) {
            runCatching { conversation?.cancelProcess() }
            delay(80)
        }
        runCatching { conversation?.close() }
        conversation = null
        activeConversationKey = null
        activeSystemInstruction = null
        activeSamplerKey = null

        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
        loadedBackendPref = null
        activeBackendLabel = null

        updateTelemetryMemory {
            it.copy(
                isModelLoaded = false,
                isLoading = false,
                isGenerating = false,
                loadedModelName = null,
                loadedModelPath = null,
                activeBackendLabel = null
            )
        }
    }

    override suspend fun unloadModel() {
        withContext(engineDispatcher) {
            engineMutex.withLock {
                releaseEngineLocked()
            }
        }
    }

    override suspend fun cancelGeneration() {
        cancelRequestedFlag.set(true)
        runCatching { conversation?.cancelProcess() }
    }

    override fun streamResponse(
        modelPath: String,
        conversationKey: Long,
        prompt: String,
        history: List<AiConversationMessageEntity>,
        systemContext: String,
        config: LlmRuntimeConfig
    ): Flow<LlmStreamEvent> = channelFlow {
        withContext(engineDispatcher) {
            engineMutex.withLock {
                cancelRequestedFlag.set(false)
                val startMem = usedHeapAndNativeMb()
                var loadInfo: LoadedModelInfo? = null
                try {
                    loadInfo = ensureEngineLoadedLocked(modelPath, config)
                } catch (e: Throwable) {
                    send(LlmStreamEvent.Error(e.message ?: "خطا در بارگذاری مدل محلی"))
                    return@withLock
                }

                val backendUsed = loadInfo.activeBackendLabel
                send(LlmStreamEvent.Started(backendUsed))

                val samplerKey = "${config.temperaturePreset.name}_${config.responseLength.name}"
                val needNewConversation = conversation == null ||
                    activeConversationKey != conversationKey ||
                    activeSystemInstruction != systemContext ||
                    activeSamplerKey != samplerKey

                try {
                    val activeConv = if (needNewConversation) {
                        runCatching { conversation?.close() }
                        conversation = null
                        val convConfig = ConversationConfig(
                            systemInstruction = Contents.of(systemContext),
                            samplerConfig = SamplerConfig(
                                topK = config.temperaturePreset.topK,
                                topP = config.temperaturePreset.topP,
                                temperature = config.temperaturePreset.temperature
                            )
                        )
                        checkNotNull(engine).createConversation(convConfig).also {
                            conversation = it
                            activeConversationKey = conversationKey
                            activeSystemInstruction = systemContext
                            activeSamplerKey = samplerKey
                        }
                    } else {
                        checkNotNull(conversation)
                    }

                    isGeneratingFlag.set(true)
                    updateTelemetryMemory { it.copy(isGenerating = true, lastErrorFa = null) }

                    val tInf0 = System.currentTimeMillis()
                    val accumulated = StringBuilder()
                    var chunkCount = 0

                    activeConv.sendMessageAsync(prompt).collect { messageChunk ->
                        if (cancelRequestedFlag.get()) {
                            runCatching { activeConv.cancelProcess() }
                            throw CancellationException("تولید پاسخ توسط کاربر متوقف شد.")
                        }
                        val delta = messageChunk.toString()
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            chunkCount++
                            send(LlmStreamEvent.Token(delta, accumulated.toString()))
                        }
                    }

                    val totalMs = (System.currentTimeMillis() - tInf0).coerceAtLeast(1L)
                    val fullText = accumulated.toString().trim()
                    val estTokens = maxOf(chunkCount, (fullText.length / 3).coerceAtLeast(1))
                    val tps = (estTokens * 1000.0) / totalMs.toDouble()
                    val memDelta = (usedHeapAndNativeMb() - startMem).coerceAtLeast(0L)

                    updateTelemetryMemory {
                        it.copy(
                            isGenerating = false,
                            lastInferenceTimeMs = totalMs,
                            lastTokensPerSecond = tps,
                            lastMemoryDeltaMb = memDelta
                        )
                    }
                    send(
                        LlmStreamEvent.Completed(
                            fullText = fullText,
                            latencyMs = totalMs,
                            tokensPerSecond = tps,
                            backendLabel = backendUsed,
                            memoryDeltaMb = memDelta
                        )
                    )
                } catch (_: CancellationException) {
                    send(LlmStreamEvent.Cancelled(""))
                } catch (e: Throwable) {
                    val msg = e.message ?: "خطا در تولید پاسخ مدل"
                    // If GPU failed on first inference (e.g. OpenCL missing), auto-fallback to CPU once!
                    if (backendUsed.startsWith("GPU") && config.backendPreference != InferenceBackendPreference.CPU) {
                        val cpuConfig = config.copy(backendPreference = InferenceBackendPreference.CPU)
                        try {
                            releaseEngineLocked()
                            val cpuInfo = ensureEngineLoadedLocked(modelPath, cpuConfig)
                            val convConfig = ConversationConfig(
                                systemInstruction = Contents.of(systemContext),
                                samplerConfig = SamplerConfig(
                                    topK = config.temperaturePreset.topK,
                                    topP = config.temperaturePreset.topP,
                                    temperature = config.temperaturePreset.temperature
                                )
                            )
                            val cpuConv = checkNotNull(engine).createConversation(convConfig).also {
                                conversation = it
                                activeConversationKey = conversationKey
                                activeSystemInstruction = systemContext
                                activeSamplerKey = samplerKey
                            }
                            val tInf0 = System.currentTimeMillis()
                            val accumulated = StringBuilder()
                            var chunks = 0
                            cpuConv.sendMessageAsync(prompt).collect { chunk ->
                                if (cancelRequestedFlag.get()) throw CancellationException()
                                val delta = chunk.toString()
                                if (delta.isNotEmpty()) {
                                    accumulated.append(delta)
                                    chunks++
                                    send(LlmStreamEvent.Token(delta, accumulated.toString()))
                                }
                            }
                            val totalMs = (System.currentTimeMillis() - tInf0).coerceAtLeast(1L)
                            val fullText = accumulated.toString().trim()
                            val estTokens = maxOf(chunks, (fullText.length / 3).coerceAtLeast(1))
                            val tps = (estTokens * 1000.0) / totalMs.toDouble()
                            val memDelta = (usedHeapAndNativeMb() - startMem).coerceAtLeast(0L)
                            updateTelemetryMemory {
                                it.copy(
                                    isGenerating = false,
                                    activeBackendLabel = "CPU (بازگشت خودکار از GPU)",
                                    lastInferenceTimeMs = totalMs,
                                    lastTokensPerSecond = tps,
                                    lastMemoryDeltaMb = memDelta
                                )
                            }
                            send(
                                LlmStreamEvent.Completed(
                                    fullText = fullText,
                                    latencyMs = totalMs,
                                    tokensPerSecond = tps,
                                    backendLabel = cpuInfo.activeBackendLabel,
                                    memoryDeltaMb = memDelta
                                )
                            )
                            return@withLock
                        } catch (fallbackErr: Throwable) {
                            updateTelemetryMemory { it.copy(isGenerating = false, lastErrorFa = fallbackErr.message) }
                            send(LlmStreamEvent.Error("خطا در اجرای GPU و CPU: ${fallbackErr.message ?: msg}"))
                            return@withLock
                        }
                    }

                    updateTelemetryMemory { it.copy(isGenerating = false, lastErrorFa = msg) }
                    send(LlmStreamEvent.Error(msg))
                } finally {
                    isGeneratingFlag.set(false)
                    updateTelemetryMemory { it.copy(isGenerating = false) }
                }
            }
        }
    }

    override suspend fun generateResponse(
        modelPath: String,
        prompt: String,
        history: List<AiConversationMessageEntity>,
        systemContext: String
    ): Result<Pair<String, Long>> {
        var finalText = ""
        var finalLatency = 0L
        var errorMsg: String? = null
        streamResponse(
            modelPath = modelPath,
            conversationKey = -1L,
            prompt = prompt,
            history = history,
            systemContext = systemContext,
            config = LlmRuntimeConfig()
        ).collect { event ->
            when (event) {
                is LlmStreamEvent.Completed -> {
                    finalText = event.fullText
                    finalLatency = event.latencyMs
                }
                is LlmStreamEvent.Error -> errorMsg = event.messageFa
                is LlmStreamEvent.Cancelled -> errorMsg = "تولید پاسخ لغو شد."
                else -> Unit
            }
        }
        return if (errorMsg != null) {
            Result.failure(IllegalStateException(errorMsg))
        } else {
            Result.success(finalText to finalLatency)
        }
    }

    override suspend fun runBenchmark(
        modelPath: String,
        config: LlmRuntimeConfig
    ): LocalModelBenchmarkResult = withContext(Dispatchers.IO) {
        val status = inspectModelStatus(modelPath)
        if (status is LocalModelStatus.Unavailable) {
            return@withContext LocalModelBenchmarkResult(
                success = false,
                modelName = "مدل نصب نشده",
                loadTimeMs = 0L,
                inferenceTimeMs = 0L,
                outputPreview = "",
                memoryDeltaMb = 0L,
                errorReasonFa = status.reasonFa
            )
        }
        val available = status as LocalModelStatus.Available
        var outText = ""
        var infMs = 0L
        var tps = 0.0
        var memDelta = 0L
        var backendUsed = ""
        var errMsg: String? = null

        streamResponse(
            modelPath = available.filePath,
            conversationKey = -999L,
            prompt = "در دو جمله دقیق به فارسی توضیح بده چرا آسمان آبی است و یک فرمول نمونه بنویس.",
            history = emptyList(),
            systemContext = "You are a helpful Persian AI assistant.",
            config = config
        ).collect { event ->
            when (event) {
                is LlmStreamEvent.Completed -> {
                    outText = event.fullText
                    infMs = event.latencyMs
                    tps = event.tokensPerSecond
                    memDelta = event.memoryDeltaMb
                    backendUsed = event.backendLabel
                }
                is LlmStreamEvent.Error -> errMsg = event.messageFa
                else -> Unit
            }
        }

        if (errMsg != null) {
            LocalModelBenchmarkResult(
                success = false,
                modelName = available.modelName,
                loadTimeMs = _telemetry.value.lastLoadTimeMs ?: 0L,
                inferenceTimeMs = 0L,
                outputPreview = "",
                memoryDeltaMb = 0L,
                errorReasonFa = errMsg
            )
        } else {
            LocalModelBenchmarkResult(
                success = true,
                modelName = available.modelName,
                backendUsed = backendUsed,
                loadTimeMs = _telemetry.value.lastLoadTimeMs ?: 0L,
                inferenceTimeMs = infMs,
                tokensPerSecond = tps,
                outputPreview = outText,
                memoryDeltaMb = memDelta
            )
        }
    }

    private fun usedHeapAndNativeMb(): Long {
        val rt = Runtime.getRuntime()
        val jvmMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val nativeMb = runCatching { Debug.getNativeHeapAllocatedSize() / (1024L * 1024L) }.getOrDefault(0L)
        return jvmMb + nativeMb
    }

    companion object {
        const val MIN_MODEL_BYTES = 1024L * 1024L

        fun validateModelFileFormat(file: File): Result<String> {
            if (!file.exists()) return Result.failure(IllegalStateException("فایل مدل یافت نشد."))
            if (file.name.endsWith(".gguf", ignoreCase = true)) {
                return Result.failure(
                    IllegalStateException("فرمت GGUF توسط LiteRT-LM پشتیبانی نمی‌شود. لطفاً فایل .litertlm دریافت کنید.")
                )
            }
            val head = ByteArray(16)
            val read = runCatching {
                FileInputStream(file).use { it.read(head) }
            }.getOrDefault(0)
            if (read >= 4) {
                val ascii = String(head, 0, read, Charsets.US_ASCII)
                if (ascii.startsWith("GGUF")) {
                    return Result.failure(
                        IllegalStateException("محتوای فایل از نوع GGUF است و با LiteRT-LM سازگار نیست. فقط فایل .litertlm معتبر است.")
                    )
                }
                val trimmed = ascii.trimStart()
                if (trimmed.startsWith("<html", ignoreCase = true) ||
                    trimmed.startsWith("<!DOC", ignoreCase = true) ||
                    trimmed.startsWith("{")
                ) {
                    return Result.failure(
                        IllegalStateException("این فایل یک صفحه وب یا خطای دانلود ناقص است، نه فایل مدل باینری.")
                    )
                }
            }
            return Result.success(
                if (file.name.endsWith(".litertlm", ignoreCase = true)) ".litertlm" else ".task"
            )
        }
    }
}
