package com.example.feature.assistant

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiActionPayload
import com.example.core.ai.AiChatContextPermissions
import com.example.core.ai.AiEngineSource
import com.example.core.ai.AiTurnStreamEvent
import com.example.core.ai.DocumentCitation
import com.example.core.ai.InferenceBackendPreference
import com.example.core.ai.LlmRuntimeConfig
import com.example.core.ai.LocalAiEngine
import com.example.core.ai.LocalAiRuntimeTelemetry
import com.example.core.ai.LocalModelStatus
import com.example.core.ai.ResponseLengthPreset
import com.example.core.ai.TemperaturePreset
import com.example.core.common.CurrencyUnit
import com.example.core.database.AiChatRepository
import com.example.core.database.AiConversationEntity
import com.example.core.database.AiConversationMessageEntity
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.FinanceRepository
import com.example.core.database.FinancialType
import com.example.core.database.IncomeTransactionEntity
import com.example.core.database.KnowledgeDocumentEntity
import com.example.core.database.KnowledgeRepository
import com.example.core.database.PlannerRepository
import com.example.core.database.PreferencesDataStore
import com.example.core.database.TaskEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

data class AssistantUiState(
    val conversations: List<AiConversationEntity> = emptyList(),
    val activeConversationId: Long? = null,
    val messages: List<AiConversationMessageEntity> = emptyList(),
    val isProcessing: Boolean = false,
    val streamingReplyText: String = "",
    val streamingBackendLabel: String = "",
    val streamingCitations: List<DocumentCitation> = emptyList(),
    val permissions: AiChatContextPermissions = AiChatContextPermissions(),
    val runtimeConfig: LlmRuntimeConfig = LlmRuntimeConfig(),
    val currencyUnit: CurrencyUnit = CurrencyUnit.TOMAN,
    val modelStatus: LocalModelStatus? = null,
    val telemetry: LocalAiRuntimeTelemetry = LocalAiRuntimeTelemetry(),
    val knowledgeDocuments: List<KnowledgeDocumentEntity> = emptyList(),
    val isImportingDocument: Boolean = false,
    val statusMessage: String? = null
)

class AssistantViewModel(
    private val aiChatRepository: AiChatRepository,
    private val plannerRepository: PlannerRepository,
    private val financeRepository: FinanceRepository,
    private val knowledgeRepository: KnowledgeRepository,
    private val preferencesDataStore: PreferencesDataStore,
    private val localAiEngine: LocalAiEngine
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }
    private val activeConvId = MutableStateFlow<Long?>(null)
    private val isProcessing = MutableStateFlow(false)
    private val streamingReplyText = MutableStateFlow("")
    private val streamingBackendLabel = MutableStateFlow("")
    private val streamingCitations = MutableStateFlow<List<DocumentCitation>>(emptyList())
    private val modelStatus = MutableStateFlow<LocalModelStatus?>(null)
    private val isImportingDocument = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            val id = aiChatRepository.ensureDefaultConversation()
            activeConvId.value = id
            val prefs = preferencesDataStore.getSnapshot()
            modelStatus.value = localAiEngine.languageModelEngine.inspectModelStatus(prefs.localModelPath)
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val messagesFlow = activeConvId.flatMapLatest { convId ->
        if (convId == null) flowOf(emptyList()) else aiChatRepository.observeMessages(convId)
    }

    private data class StreamTransientState(
        val busy: Boolean,
        val streamText: String,
        val backend: String,
        val citations: List<DocumentCitation>,
        val importingDoc: Boolean
    )

    private val transientFlow = combine(
        isProcessing,
        streamingReplyText,
        streamingBackendLabel,
        streamingCitations,
        isImportingDocument
    ) { busy, sText, backend, cits, importing ->
        StreamTransientState(busy, sText, backend, cits, importing)
    }

    val uiState: StateFlow<AssistantUiState> = combine(
        aiChatRepository.observeConversations(),
        activeConvId,
        messagesFlow,
        transientFlow,
        preferencesDataStore.prefsFlow,
        modelStatus,
        localAiEngine.languageModelEngine.runtimeTelemetryFlow,
        knowledgeRepository.observeDocuments(),
        statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val conversations = values[0] as List<AiConversationEntity>
        val convId = values[1] as? Long
        @Suppress("UNCHECKED_CAST")
        val messages = values[2] as List<AiConversationMessageEntity>
        val transient = values[3] as StreamTransientState
        val prefs = values[4] as com.example.core.database.UserSecurityAndAiPrefs
        val mStatus = values[5] as? LocalModelStatus
        val telemetry = values[6] as LocalAiRuntimeTelemetry
        @Suppress("UNCHECKED_CAST")
        val docs = values[7] as List<KnowledgeDocumentEntity>
        val msg = values[8] as? String

        AssistantUiState(
            conversations = conversations,
            activeConversationId = convId,
            messages = messages,
            isProcessing = transient.busy,
            streamingReplyText = transient.streamText,
            streamingBackendLabel = transient.backend,
            streamingCitations = transient.citations,
            permissions = AiChatContextPermissions(
                allowTasks = prefs.aiAllowTasksAccess,
                allowFinance = prefs.aiAllowFinanceAccess,
                allowGoals = prefs.aiAllowGoalsAccess,
                allowHabits = prefs.aiAllowHabitsAccess,
                useKnowledgeDocuments = prefs.aiUseKnowledgeDocs
            ),
            runtimeConfig = LlmRuntimeConfig(
                backendPreference = InferenceBackendPreference.entries.find { it.name == prefs.aiBackendPreference }
                    ?: InferenceBackendPreference.AUTO,
                contextSizeTokens = prefs.aiContextSizeTokens,
                responseLength = ResponseLengthPreset.entries.find { it.name == prefs.aiMaxResponseLength }
                    ?: ResponseLengthPreset.MEDIUM,
                temperaturePreset = TemperaturePreset.entries.find { it.name == prefs.aiTemperaturePreset }
                    ?: TemperaturePreset.BALANCED
            ),
            currencyUnit = prefs.currencyUnit,
            modelStatus = mStatus,
            telemetry = telemetry,
            knowledgeDocuments = docs,
            isImportingDocument = transient.importingDoc,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AssistantUiState()
    )

    fun refreshModelStatus() {
        viewModelScope.launch {
            val prefs = preferencesDataStore.getSnapshot()
            modelStatus.value = localAiEngine.languageModelEngine.inspectModelStatus(prefs.localModelPath)
        }
    }

    fun selectConversation(id: Long) {
        if (isProcessing.value) return
        activeConvId.value = id
    }

    fun createNewConversation() {
        if (isProcessing.value) return
        viewModelScope.launch {
            val count = uiState.value.conversations.size + 1
            val id = aiChatRepository.createConversation("گفتگوی هوشمند $count")
            activeConvId.value = id
        }
    }

    fun deleteConversation(id: Long) {
        if (isProcessing.value) return
        viewModelScope.launch {
            aiChatRepository.deleteConversation(id)
            val fallbackId = aiChatRepository.ensureDefaultConversation()
            if (activeConvId.value == id) {
                activeConvId.value = fallbackId
            }
            statusMessage.value = "گفتگو حذف شد."
        }
    }

    fun clearCurrentConversation() {
        if (isProcessing.value) return
        val convId = activeConvId.value ?: return
        viewModelScope.launch {
            aiChatRepository.clearMessages(convId)
            statusMessage.value = "تاریخچه این گفتگو پاک شد."
        }
    }

    fun togglePermission(
        tasks: Boolean = uiState.value.permissions.allowTasks,
        finance: Boolean = uiState.value.permissions.allowFinance,
        goals: Boolean = uiState.value.permissions.allowGoals,
        habits: Boolean = uiState.value.permissions.allowHabits
    ) {
        viewModelScope.launch {
            preferencesDataStore.setAiPermissions(tasks, finance, goals, habits)
        }
    }

    fun setUseKnowledgeDocuments(enabled: Boolean) {
        viewModelScope.launch { preferencesDataStore.setAiUseKnowledgeDocs(enabled) }
    }

    fun setResponseLength(preset: ResponseLengthPreset) {
        viewModelScope.launch { preferencesDataStore.setAiMaxResponseLength(preset.name) }
    }

    fun setTemperaturePreset(preset: TemperaturePreset) {
        viewModelScope.launch { preferencesDataStore.setAiTemperaturePreset(preset.name) }
    }

    fun setContextSizeTokens(tokens: Int) {
        viewModelScope.launch { preferencesDataStore.setAiContextSizeTokens(tokens) }
    }

    fun importKnowledgeDocument(uri: Uri) {
        viewModelScope.launch {
            isImportingDocument.value = true
            val res = localAiEngine.documentKnowledgeEngine.importDocumentFromUri(uri)
            res.fold(
                onSuccess = { doc ->
                    statusMessage.value = "سند «${doc.title}» (${doc.chunkCount} بخش) برای جستجوی آفلاین آماده شد."
                },
                onFailure = { err ->
                    statusMessage.value = "وارد کردن سند ناموفق بود: ${err.message ?: "خطای ناشناخته"}"
                }
            )
            isImportingDocument.value = false
        }
    }

    fun deleteKnowledgeDocument(documentId: Long) {
        viewModelScope.launch {
            localAiEngine.documentKnowledgeEngine.deleteDocument(documentId)
            statusMessage.value = "سند از پایگاه دانش محلی حذف شد."
        }
    }

    fun stopGeneration() {
        viewModelScope.launch {
            localAiEngine.languageModelEngine.cancelGeneration()
            activeGenerationJob?.cancel()
            isProcessing.value = false
            streamingReplyText.value = ""
            streamingBackendLabel.value = ""
            streamingCitations.value = emptyList()
        }
    }

    fun regenerateLastResponse() {
        if (isProcessing.value) return
        val lastUserMsg = uiState.value.messages.lastOrNull { it.sender == "USER" } ?: return
        sendMessageInternal(lastUserMsg.content, appendUserMessage = false)
    }

    fun sendMessage(rawText: String) {
        sendMessageInternal(rawText, appendUserMessage = true)
    }

    private fun sendMessageInternal(rawText: String, appendUserMessage: Boolean) {
        val text = rawText.trim()
        if (text.isEmpty() || isProcessing.value) return

        activeGenerationJob = viewModelScope.launch {
            isProcessing.value = true
            streamingReplyText.value = ""
            streamingBackendLabel.value = ""
            streamingCitations.value = emptyList()

            try {
                val convId = activeConvId.value ?: aiChatRepository.ensureDefaultConversation().also {
                    activeConvId.value = it
                }
                val conv = aiChatRepository.getConversationSync(convId)

                if (appendUserMessage) {
                    aiChatRepository.appendMessage(
                        AiConversationMessageEntity(
                            conversationId = convId,
                            sender = "USER",
                            content = text
                        )
                    )
                }

                val prefs = preferencesDataStore.getSnapshot()
                val allMsgs = aiChatRepository.getAllMessagesForConversationSync(convId)
                val historyWithoutCurrent = if (allMsgs.isNotEmpty() && allMsgs.last().sender == "USER") {
                    allMsgs.dropLast(1)
                } else {
                    allMsgs
                }

                val permissions = AiChatContextPermissions(
                    allowTasks = prefs.aiAllowTasksAccess,
                    allowFinance = prefs.aiAllowFinanceAccess,
                    allowGoals = prefs.aiAllowGoalsAccess,
                    allowHabits = prefs.aiAllowHabitsAccess,
                    useKnowledgeDocuments = prefs.aiUseKnowledgeDocs
                )
                val runtimeConfig = LlmRuntimeConfig(
                    backendPreference = InferenceBackendPreference.entries.find { it.name == prefs.aiBackendPreference }
                        ?: InferenceBackendPreference.AUTO,
                    contextSizeTokens = prefs.aiContextSizeTokens,
                    responseLength = ResponseLengthPreset.entries.find { it.name == prefs.aiMaxResponseLength }
                        ?: ResponseLengthPreset.MEDIUM,
                    temperaturePreset = TemperaturePreset.entries.find { it.name == prefs.aiTemperaturePreset }
                        ?: TemperaturePreset.BALANCED
                )

                localAiEngine.streamUserMessage(
                    conversationId = convId,
                    conversationSummary = conv?.summaryText.orEmpty(),
                    userMessage = text,
                    history = historyWithoutCurrent,
                    permissions = permissions,
                    currency = prefs.currencyUnit,
                    configuredModelPath = prefs.localModelPath,
                    runtimeConfig = runtimeConfig
                ).collect { event ->
                    when (event) {
                        is AiTurnStreamEvent.Streaming -> {
                            if (event.backendLabel.isNotBlank()) {
                                streamingBackendLabel.value = event.backendLabel
                            }
                            if (event.partialText.isNotEmpty()) {
                                streamingReplyText.value = event.partialText
                            }
                            if (event.citations.isNotEmpty()) {
                                streamingCitations.value = event.citations
                            }
                        }
                        is AiTurnStreamEvent.Finished -> {
                            val resp = event.response
                            val footer = buildString {
                                append(resp.textFa)
                                if (resp.engineSource == AiEngineSource.LOCAL_LLM && resp.latencyMs != null) {
                                    val tpsFormatted = resp.tokensPerSecond?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "-"
                                    append("\n\n— ${resp.backendUsed ?: "LiteRT-LM"} • ${resp.latencyMs}ms • $tpsFormatted tok/s")
                                }
                            }
                            aiChatRepository.appendMessage(
                                AiConversationMessageEntity(
                                    conversationId = convId,
                                    sender = "ASSISTANT",
                                    content = footer,
                                    engineSource = resp.engineSource.name,
                                    actionPayloadJson = resp.structuredJson,
                                    isActionApplied = false
                                )
                            )
                        }
                        is AiTurnStreamEvent.Cancelled -> {
                            val partial = event.partialText.ifBlank { streamingReplyText.value }
                            if (partial.isNotBlank()) {
                                aiChatRepository.appendMessage(
                                    AiConversationMessageEntity(
                                        conversationId = convId,
                                        sender = "ASSISTANT",
                                        content = "$partial\n\n(تولید پاسخ متوقف شد)",
                                        engineSource = AiEngineSource.LOCAL_LLM.name
                                    )
                                )
                            }
                        }
                    }
                }
                modelStatus.value = localAiEngine.languageModelEngine.inspectModelStatus(prefs.localModelPath)
            } catch (_: CancellationException) {
                val partial = streamingReplyText.value
                val convId = activeConvId.value
                if (partial.isNotBlank() && convId != null) {
                    aiChatRepository.appendMessage(
                        AiConversationMessageEntity(
                            conversationId = convId,
                            sender = "ASSISTANT",
                            content = "$partial\n\n(تولید پاسخ متوقف شد)",
                            engineSource = AiEngineSource.LOCAL_LLM.name
                        )
                    )
                }
            } finally {
                isProcessing.value = false
                streamingReplyText.value = ""
                streamingBackendLabel.value = ""
                streamingCitations.value = emptyList()
            }
        }
    }

    fun approveActionInMessage(message: AiConversationMessageEntity) {
        val payloadJson = message.actionPayloadJson ?: return
        if (message.isActionApplied) return
        viewModelScope.launch {
            val payload = runCatching { json.decodeFromString<AiActionPayload>(payloadJson) }.getOrNull() ?: return@launch
            when (payload.actionType) {
                "TRANSACTION_PREVIEW" -> {
                    val tx = payload.transaction ?: return@launch
                    if (tx.financialType == FinancialType.INCOME) {
                        financeRepository.addIncome(
                            IncomeTransactionEntity(
                                amountRial = tx.amountRial,
                                categoryId = tx.categoryId,
                                epochDay = tx.epochDay,
                                description = tx.description
                            )
                        )
                    } else {
                        financeRepository.addExpense(
                            ExpenseTransactionEntity(
                                amountRial = tx.amountRial,
                                categoryId = tx.categoryId,
                                epochDay = tx.epochDay,
                                notes = tx.description
                            )
                        )
                    }
                    aiChatRepository.markActionApplied(message.id)
                    statusMessage.value = "تراکنش با تأیید شما در دفتر مالی ذخیره شد."
                }
                "SCHEDULE_PREVIEW" -> {
                    val schedule = payload.schedule ?: return@launch
                    val entities = schedule.proposedTasks.map {
                        TaskEntity(
                            title = it.title,
                            description = it.description,
                            dueEpochDay = it.dueEpochDay,
                            startMinuteOfDay = it.startMinuteOfDay,
                            durationMinutes = it.durationMinutes,
                            priorityLevel = it.priorityLevel,
                            categoryId = it.categoryId
                        )
                    }
                    plannerRepository.saveTasksAtomic(entities)
                    aiChatRepository.markActionApplied(message.id)
                    statusMessage.value = "${entities.size} وظیفه با تأیید شما در برنامه روزانه ثبت شد."
                }
            }
        }
    }

    fun parsePayload(jsonString: String?): AiActionPayload? {
        if (jsonString.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<AiActionPayload>(jsonString) }.getOrNull()
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    class Factory(
        private val aiChatRepository: AiChatRepository,
        private val plannerRepository: PlannerRepository,
        private val financeRepository: FinanceRepository,
        private val knowledgeRepository: KnowledgeRepository,
        private val preferencesDataStore: PreferencesDataStore,
        private val localAiEngine: LocalAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AssistantViewModel(
                aiChatRepository,
                plannerRepository,
                financeRepository,
                knowledgeRepository,
                preferencesDataStore,
                localAiEngine
            ) as T
        }
    }
}
