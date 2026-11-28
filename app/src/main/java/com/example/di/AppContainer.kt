package com.example.di

import android.content.Context
import com.example.core.ai.AndroidLocalDocumentKnowledgeEngine
import com.example.core.ai.DeterministicLocalFinancialAnalysisEngine
import com.example.core.ai.DeterministicLocalPlanningEngine
import com.example.core.ai.DeterministicLocalRecommendationEngine
import com.example.core.ai.LiteRtLmLanguageModelEngine
import com.example.core.ai.LocalAiCoordinator
import com.example.core.ai.LocalAiEngine
import com.example.core.database.AiChatRepository
import com.example.core.database.BackupRepository
import com.example.core.database.DatabaseSeeder
import com.example.core.database.FinanceRepository
import com.example.core.database.GoalsAndHabitsRepository
import com.example.core.database.KnowledgeRepository
import com.example.core.database.PlannerRepository
import com.example.core.database.PreferencesDataStore
import com.example.core.database.ProfileSettingsRepository
import com.example.core.database.ReminderRepository
import com.example.core.database.ZendegiYarDatabase
import com.example.core.reminders.NotificationHelper
import com.example.core.reminders.ReminderScheduler

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ZendegiYarDatabase = ZendegiYarDatabase.build(appContext)
    val preferencesDataStore = PreferencesDataStore(appContext)

    val plannerRepository = PlannerRepository(database)
    val financeRepository = FinanceRepository(database)
    val goalsAndHabitsRepository = GoalsAndHabitsRepository(database)
    val reminderRepository = ReminderRepository(database)
    val aiChatRepository = AiChatRepository(database)
    val knowledgeRepository = KnowledgeRepository(database)
    val profileSettingsRepository = ProfileSettingsRepository(database)
    val backupRepository = BackupRepository(database, preferencesDataStore)

    val reminderScheduler = ReminderScheduler(appContext)

    val localAiEngine: LocalAiEngine = LocalAiCoordinator(
        languageModelEngine = LiteRtLmLanguageModelEngine(appContext),
        documentKnowledgeEngine = AndroidLocalDocumentKnowledgeEngine(appContext, knowledgeRepository),
        planningEngine = DeterministicLocalPlanningEngine(),
        financialAnalysisEngine = DeterministicLocalFinancialAnalysisEngine(),
        recommendationEngine = DeterministicLocalRecommendationEngine(),
        plannerRepository = plannerRepository,
        financeRepository = financeRepository,
        goalsAndHabitsRepository = goalsAndHabitsRepository,
        aiChatRepository = aiChatRepository
    )

    init {
        NotificationHelper.ensureChannels(appContext)
        DatabaseSeeder.seedAsync(database)
    }
}
