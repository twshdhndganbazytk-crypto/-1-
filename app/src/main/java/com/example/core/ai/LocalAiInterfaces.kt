package com.example.core.ai

import android.net.Uri
import com.example.core.common.CurrencyUnit
import com.example.core.database.AiConversationMessageEntity
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.FinancialCategoryEntity
import com.example.core.database.HabitEntity
import com.example.core.database.HabitRecordEntity
import com.example.core.database.IncomeTransactionEntity
import com.example.core.database.KnowledgeDocumentEntity
import com.example.core.database.SavingsGoalEntity
import com.example.core.database.TaskCategoryEntity
import com.example.core.database.TaskEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface LocalLanguageModelEngine {
    val runtimeTelemetryFlow: StateFlow<LocalAiRuntimeTelemetry>

    fun getCandidateModels(): List<LocalModelSpec>
    suspend fun inspectModelStatus(configuredPath: String): LocalModelStatus
    suspend fun importLocalModelFromUri(uri: Uri): Result<String>
    suspend fun removeImportedModel(path: String)

    suspend fun loadModel(
        modelPath: String,
        config: LlmRuntimeConfig = LlmRuntimeConfig()
    ): Result<LoadedModelInfo>

    suspend fun unloadModel()
    suspend fun cancelGeneration()

    fun streamResponse(
        modelPath: String,
        conversationKey: Long,
        prompt: String,
        history: List<AiConversationMessageEntity>,
        systemContext: String,
        config: LlmRuntimeConfig = LlmRuntimeConfig()
    ): Flow<LlmStreamEvent>

    suspend fun generateResponse(
        modelPath: String,
        prompt: String,
        history: List<AiConversationMessageEntity>,
        systemContext: String
    ): Result<Pair<String, Long>>

    suspend fun runBenchmark(
        modelPath: String,
        config: LlmRuntimeConfig = LlmRuntimeConfig()
    ): LocalModelBenchmarkResult
}

data class RetrievedDocumentPassage(
    val documentId: Long,
    val documentTitle: String,
    val pageNumber: Int,
    val content: String,
    val score: Double
)

interface LocalDocumentKnowledgeEngine {
    suspend fun importDocumentFromUri(uri: Uri): Result<KnowledgeDocumentEntity>
    suspend fun searchRelevantPassages(query: String, maxResults: Int = 4): List<RetrievedDocumentPassage>
    suspend fun deleteDocument(documentId: Long)
}

interface LocalPlanningEngine {
    fun detectConflicts(
        candidateStartMinute: Int,
        candidateDurationMinutes: Int,
        existingTasks: List<TaskEntity>,
        ignoreTaskId: Long = -1L
    ): List<ScheduleConflict>

    fun suggestSlotForTask(
        desiredStartMinute: Int,
        durationMinutes: Int,
        existingTasks: List<TaskEntity>,
        wakeUpMinute: Int = 420
    ): Int

    fun parseAndBuildProposal(
        userMessage: String,
        todayEpochDay: Long,
        wakeUpMinute: Int,
        existingTasksForDay: (Long) -> List<TaskEntity>,
        unfinishedPastTasks: List<TaskEntity>,
        categories: List<TaskCategoryEntity>
    ): ScheduleProposal?

    fun buildAutoScheduleForDay(
        targetEpochDay: Long,
        wakeUpMinute: Int,
        availableMinutes: Int,
        existingTasks: List<TaskEntity>,
        unfinishedPastTasks: List<TaskEntity>,
        categories: List<TaskCategoryEntity>
    ): ScheduleProposal
}

interface LocalFinancialAnalysisEngine {
    fun parseTransactionOrQuery(
        userMessage: String,
        todayEpochDay: Long,
        defaultCurrency: CurrencyUnit,
        categories: List<FinancialCategoryEntity>,
        report: FinancialAnalysisReport
    ): AiAssistantResponse?

    fun analyzeMonth(
        jalaliYear: Int,
        jalaliMonth: Int,
        todayEpochDay: Long,
        incomes: List<IncomeTransactionEntity>,
        expenses: List<ExpenseTransactionEntity>,
        categories: List<FinancialCategoryEntity>,
        overallMonthlyBudgetRial: Long,
        currency: CurrencyUnit
    ): FinancialAnalysisReport
}

interface LocalRecommendationEngine {
    fun generateRecommendations(
        todayEpochDay: Long,
        tasks: List<TaskEntity>,
        goals: List<SavingsGoalEntity>,
        habits: List<HabitEntity>,
        habitRecords: List<HabitRecordEntity>,
        financialReport: FinancialAnalysisReport,
        currency: CurrencyUnit
    ): List<RecommendationItem>

    fun projectGoals(
        todayEpochDay: Long,
        goals: List<SavingsGoalEntity>,
        monthlyNetSavingsRial: Long
    ): List<GoalProjection>

    fun generateWeeklySummary(
        todayEpochDay: Long,
        tasks: List<TaskEntity>,
        incomes: List<IncomeTransactionEntity>,
        expenses: List<ExpenseTransactionEntity>,
        habitRecords: List<HabitRecordEntity>,
        currency: CurrencyUnit
    ): WeeklySummaryReport
}

interface LocalAiEngine {
    val languageModelEngine: LocalLanguageModelEngine
    val documentKnowledgeEngine: LocalDocumentKnowledgeEngine
    val planningEngine: LocalPlanningEngine
    val financialAnalysisEngine: LocalFinancialAnalysisEngine
    val recommendationEngine: LocalRecommendationEngine

    fun streamUserMessage(
        conversationId: Long,
        conversationSummary: String,
        userMessage: String,
        history: List<AiConversationMessageEntity>,
        permissions: AiChatContextPermissions,
        currency: CurrencyUnit,
        configuredModelPath: String,
        runtimeConfig: LlmRuntimeConfig
    ): Flow<AiTurnStreamEvent>

    suspend fun processUserMessage(
        userMessage: String,
        history: List<AiConversationMessageEntity>,
        permissions: AiChatContextPermissions,
        currency: CurrencyUnit,
        configuredModelPath: String
    ): AiAssistantResponse
}
