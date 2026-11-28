package com.example.core.ai

import com.example.core.database.FinancialType
import com.example.core.database.TaskEntity
import kotlinx.serialization.Serializable

enum class AiEngineSource(val labelFa: String) {
    DETERMINISTIC("پردازشگر هوشمند محلی برنامه"),
    LOCAL_LLM("مدل زبانی محلی (LiteRT-LM)"),
    DOCUMENT_RAG("جستجو در اسناد محلی")
}

enum class InferenceBackendPreference(val labelFa: String) {
    AUTO("خودکار (GPU با بازگشت به CPU)"),
    CPU("پردازنده مرکزی (CPU)"),
    GPU("شتاب‌دهنده گرافیکی (GPU)")
}

enum class ResponseLengthPreset(val maxTokensHint: Int, val labelFa: String, val instructionFa: String) {
    SHORT(256, "کوتاه", "پاسخ را خلاصه، مستقیم و حدود ۱ تا ۲ پاراگراف بنویس."),
    MEDIUM(512, "متوسط", "پاسخ را کامل، ساختارمند و با مثال روشن بنویس."),
    LONG(1024, "کامل", "پاسخ را جامع، گام‌به‌گام و همراه با مثال و جزئیات دقیق بنویس.")
}

enum class TemperaturePreset(
    val temperature: Double,
    val topK: Int,
    val topP: Double,
    val labelFa: String
) {
    PRECISE(0.3, 20, 0.90, "دقیق (علمی و کدنویسی)"),
    BALANCED(0.7, 40, 0.95, "متعادل (گفتگوی عمومی)"),
    CREATIVE(0.9, 50, 0.96, "خلاق (ایده‌پردازی و نگارش)")
}

data class LlmRuntimeConfig(
    val backendPreference: InferenceBackendPreference = InferenceBackendPreference.AUTO,
    val contextSizeTokens: Int = 2048,
    val responseLength: ResponseLengthPreset = ResponseLengthPreset.MEDIUM,
    val temperaturePreset: TemperaturePreset = TemperaturePreset.BALANCED
)

data class LocalModelSpec(
    val id: String,
    val name: String,
    val family: String = "",
    val parameterCount: String = "",
    val license: String,
    val approximateSizeMb: Int,
    val estimatedRamMb: Int = 2048,
    val minDeviceRamMb: Int,
    val contextWindowTokens: Int = 4096,
    val requiredAbi: String,
    val formatRequirement: String = ".litertlm",
    val persianScore: String = "عالی",
    val reasoningScore: String = "خوب",
    val mathAndCodingScore: String = "خوب",
    val persianQualityNote: String,
    val recommendedSourceFa: String = ""
)

data class LoadedModelInfo(
    val modelName: String,
    val filePath: String,
    val fileSizeMb: Long,
    val activeBackendLabel: String,
    val loadTimeMs: Long,
    val estimatedRamMb: Long,
    val fallbackNoteFa: String? = null
)

data class LocalAiRuntimeTelemetry(
    val isModelLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val loadedModelName: String? = null,
    val loadedModelPath: String? = null,
    val activeBackendLabel: String? = null,
    val lastLoadTimeMs: Long? = null,
    val lastInferenceTimeMs: Long? = null,
    val lastTokensPerSecond: Double? = null,
    val lastMemoryDeltaMb: Long? = null,
    val deviceTotalRamMb: Long = 0L,
    val deviceAvailableRamMb: Long = 0L,
    val nativeHeapAllocatedMb: Long = 0L,
    val lastErrorFa: String? = null
)

sealed interface LlmStreamEvent {
    data class Started(val backendLabel: String) : LlmStreamEvent
    data class Token(val delta: String, val accumulated: String) : LlmStreamEvent
    data class Completed(
        val fullText: String,
        val latencyMs: Long,
        val tokensPerSecond: Double,
        val backendLabel: String,
        val memoryDeltaMb: Long
    ) : LlmStreamEvent
    data class Cancelled(val partialText: String) : LlmStreamEvent
    data class Error(val messageFa: String) : LlmStreamEvent
}

sealed interface LocalModelStatus {
    data class Available(
        val modelName: String,
        val filePath: String,
        val fileSizeMb: Long,
        val formatLabel: String = ".litertlm",
        val estimatedRamMb: Long = 2048L,
        val deviceTotalRamMb: Long,
        val deviceAvailableRamMb: Long,
        val isLoadedInMemory: Boolean = false,
        val activeBackendLabel: String? = null,
        val lastLoadTimeMs: Long? = null,
        val lastInferenceTimeMs: Long? = null,
        val lastTokensPerSecond: Double? = null,
        val lastMemoryDeltaMb: Long? = null
    ) : LocalModelStatus

    data class Unavailable(
        val reasonFa: String,
        val deviceTotalRamMb: Long,
        val deviceAvailableRamMb: Long,
        val supportedAbis: List<String>,
        val recommendedMinRamMb: Int = 4096
    ) : LocalModelStatus
}

data class LocalModelBenchmarkResult(
    val success: Boolean,
    val modelName: String,
    val backendUsed: String = "",
    val loadTimeMs: Long,
    val inferenceTimeMs: Long,
    val tokensPerSecond: Double = 0.0,
    val outputPreview: String,
    val memoryDeltaMb: Long,
    val errorReasonFa: String? = null
)

@Serializable
data class DocumentCitation(
    val documentId: Long,
    val documentTitle: String,
    val pageNumber: Int,
    val excerptPreview: String
)

@Serializable
data class ProposedTaskItem(
    val title: String,
    val description: String,
    val dueEpochDay: Long,
    val startMinuteOfDay: Int,
    val durationMinutes: Int,
    val priorityLevel: Int,
    val categoryId: Long,
    val hasConflict: Boolean = false,
    val conflictNote: String = ""
)

@Serializable
data class ScheduleProposal(
    val targetEpochDay: Long,
    val proposedTasks: List<ProposedTaskItem>,
    val rescheduledTaskIds: List<Long> = emptyList(),
    val conflictsDetected: List<String> = emptyList(),
    val summaryFa: String
)

@Serializable
data class ProposedTransaction(
    val type: String, // INCOME or EXPENSE
    val amountRial: Long,
    val categoryId: Long,
    val categoryTitleFa: String,
    val epochDay: Long,
    val description: String
) {
    val financialType: FinancialType
        get() = if (type == FinancialType.INCOME.name) FinancialType.INCOME else FinancialType.EXPENSE
}

@Serializable
data class AiActionPayload(
    val actionType: String, // TRANSACTION_PREVIEW, SCHEDULE_PREVIEW, NONE
    val transaction: ProposedTransaction? = null,
    val schedule: ScheduleProposal? = null,
    val citations: List<DocumentCitation> = emptyList()
)

data class CategorySpendingSummary(
    val categoryId: Long,
    val titleFa: String,
    val totalRial: Long,
    val isEssential: Boolean,
    val transactionCount: Int,
    val sharePercent: Int
)

data class UnusualSpendingAlert(
    val titleFa: String,
    val detailFa: String,
    val amountRial: Long
)

data class FinancialAnalysisReport(
    val jalaliYear: Int,
    val jalaliMonth: Int,
    val totalIncomeRial: Long,
    val totalExpenseRial: Long,
    val netSavingsRial: Long,
    val savingsRatePercent: Int,
    val monthlyBudgetRial: Long,
    val remainingMonthlyBudgetRial: Long,
    val remainingDailyBudgetRial: Long,
    val remainingDaysInMonth: Int,
    val categoryBreakdown: List<CategorySpendingSummary>,
    val unnecessarySpendingTotalRial: Long,
    val unusualAlerts: List<UnusualSpendingAlert>,
    val suggestionsFa: List<String>
)

data class GoalProjection(
    val goalId: Long,
    val title: String,
    val progressPercent: Int,
    val remainingRial: Long,
    val estimatedDaysToComplete: Int?,
    val estimatedCompletionDateFa: String
)

data class RecommendationItem(
    val id: String,
    val title: String,
    val detail: String,
    val categoryTag: String
)

data class WeeklySummaryReport(
    val completedTasksCount: Int,
    val totalTasksCount: Int,
    val habitCheckInsCount: Int,
    val weeklyIncomeRial: Long,
    val weeklyExpenseRial: Long,
    val summaryTextFa: String
)

data class AiChatContextPermissions(
    val allowTasks: Boolean = true,
    val allowFinance: Boolean = true,
    val allowGoals: Boolean = true,
    val allowHabits: Boolean = true,
    val useKnowledgeDocuments: Boolean = true
)

data class AiAssistantResponse(
    val textFa: String,
    val engineSource: AiEngineSource,
    val actionPayload: AiActionPayload? = null,
    val structuredJson: String? = null,
    val citations: List<DocumentCitation> = emptyList(),
    val latencyMs: Long? = null,
    val tokensPerSecond: Double? = null,
    val backendUsed: String? = null,
    val requiresModelSetup: Boolean = false
)

sealed interface AiTurnStreamEvent {
    data class Streaming(
        val partialText: String,
        val backendLabel: String,
        val citations: List<DocumentCitation> = emptyList()
    ) : AiTurnStreamEvent

    data class Finished(val response: AiAssistantResponse) : AiTurnStreamEvent
    data class Cancelled(val partialText: String) : AiTurnStreamEvent
}

data class ScheduleConflict(
    val existingTask: TaskEntity,
    val overlapStartMinute: Int,
    val overlapEndMinute: Int
)
