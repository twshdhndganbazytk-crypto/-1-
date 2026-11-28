package com.example.core.database

import androidx.room.withTransaction
import com.example.core.common.CryptoBackupManager
import com.example.core.common.JalaliCalendar
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PlannerRepository(private val db: ZendegiYarDatabase) {
    fun observeTaskCategories(): Flow<List<TaskCategoryEntity>> = db.taskCategoryDao().observeAll()
    fun observeAllTasks(): Flow<List<TaskEntity>> = db.taskDao().observeAll()
    fun observeTasksForDay(epochDay: Long): Flow<List<TaskEntity>> = db.taskDao().observeByDay(epochDay)
    fun observeTasksInRange(startDay: Long, endDay: Long): Flow<List<TaskEntity>> =
        db.taskDao().observeInRange(startDay, endDay)

    suspend fun getTaskCategoriesSync(): List<TaskCategoryEntity> = db.taskCategoryDao().getAllSync()
    suspend fun getTasksForDaySync(epochDay: Long): List<TaskEntity> = db.taskDao().getByDaySync(epochDay)
    suspend fun getAllTasksSync(): List<TaskEntity> = db.taskDao().getAllSync()
    suspend fun getUnfinishedPastTasksSync(todayEpochDay: Long): List<TaskEntity> =
        db.taskDao().getUnfinishedPastTasksSync(todayEpochDay)

    suspend fun saveTask(task: TaskEntity): Long = db.taskDao().insert(task)
    suspend fun saveTasksAtomic(tasks: List<TaskEntity>) {
        db.withTransaction {
            db.taskDao().insertAll(tasks)
        }
    }
    suspend fun updateTask(task: TaskEntity) = db.taskDao().update(task)
    suspend fun deleteTask(task: TaskEntity) = db.taskDao().delete(task)
    suspend fun toggleTaskCompleted(taskId: Long, completed: Boolean) {
        db.taskDao().setCompleted(
            taskId = taskId,
            completed = completed,
            completedAt = if (completed) System.currentTimeMillis() else null
        )
    }
}

class FinanceRepository(private val db: ZendegiYarDatabase) {
    fun observeCategories(): Flow<List<FinancialCategoryEntity>> = db.financialCategoryDao().observeAll()
    fun observeAllIncome(): Flow<List<IncomeTransactionEntity>> = db.incomeDao().observeAll()
    fun observeAllExpenses(): Flow<List<ExpenseTransactionEntity>> = db.expenseDao().observeAll()
    fun observeMonthBudgets(year: Int, month: Int): Flow<List<BudgetEntity>> =
        db.budgetDao().observeForMonth(year, month)
    fun observeDebtsReceivables(): Flow<List<DebtReceivableEntity>> = db.debtReceivableDao().observeAll()

    suspend fun getCategoriesSync(): List<FinancialCategoryEntity> = db.financialCategoryDao().getAllSync()
    suspend fun getAllIncomeSync(): List<IncomeTransactionEntity> = db.incomeDao().getAllSync()
    suspend fun getAllExpensesSync(): List<ExpenseTransactionEntity> = db.expenseDao().getAllSync()
    suspend fun getDebtsReceivablesSync(): List<DebtReceivableEntity> = db.debtReceivableDao().getAllSync()
    suspend fun getOverallMonthBudgetSync(year: Int, month: Int): BudgetEntity? =
        db.budgetDao().getOverallMonthBudgetSync(year, month)

    suspend fun addIncome(income: IncomeTransactionEntity): Long = db.incomeDao().insert(income)
    suspend fun deleteIncome(income: IncomeTransactionEntity) = db.incomeDao().delete(income)

    suspend fun addExpense(expense: ExpenseTransactionEntity): Long = db.expenseDao().insert(expense)
    suspend fun deleteExpense(expense: ExpenseTransactionEntity) = db.expenseDao().delete(expense)

    suspend fun upsertBudget(budget: BudgetEntity): Long = db.budgetDao().upsert(budget)

    suspend fun saveDebtReceivable(item: DebtReceivableEntity): Long = db.debtReceivableDao().insert(item)
    suspend fun updateDebtReceivable(item: DebtReceivableEntity) = db.debtReceivableDao().update(item)
    suspend fun deleteDebtReceivable(item: DebtReceivableEntity) = db.debtReceivableDao().delete(item)
}

class GoalsAndHabitsRepository(private val db: ZendegiYarDatabase) {
    fun observeGoals(): Flow<List<SavingsGoalEntity>> = db.savingsGoalDao().observeAll()
    suspend fun getGoalsSync(): List<SavingsGoalEntity> = db.savingsGoalDao().getAllSync()
    suspend fun saveGoal(goal: SavingsGoalEntity): Long = db.savingsGoalDao().insert(goal)
    suspend fun updateGoal(goal: SavingsGoalEntity) = db.savingsGoalDao().update(goal)
    suspend fun deleteGoal(goal: SavingsGoalEntity) = db.savingsGoalDao().delete(goal)

    fun observeActiveHabits(): Flow<List<HabitEntity>> = db.habitDao().observeActive()
    fun observeAllHabitRecords(): Flow<List<HabitRecordEntity>> = db.habitDao().observeAllRecords()
    suspend fun getHabitsSync(): List<HabitEntity> = db.habitDao().getAllSync()
    suspend fun getHabitRecordsSync(): List<HabitRecordEntity> = db.habitDao().getAllRecordsSync()

    suspend fun saveHabit(habit: HabitEntity): Long = db.habitDao().insertHabit(habit)
    suspend fun deleteHabit(habit: HabitEntity) = db.habitDao().deleteHabit(habit)

    suspend fun toggleHabitForDay(habitId: Long, epochDay: Long) {
        db.withTransaction {
            val existing = db.habitDao().getRecordSync(habitId, epochDay)
            if (existing != null) {
                db.habitDao().deleteRecord(existing)
            } else {
                db.habitDao().insertRecord(HabitRecordEntity(habitId = habitId, epochDay = epochDay))
            }
        }
    }
}

class ReminderRepository(private val db: ZendegiYarDatabase) {
    fun observeAll(): Flow<List<ReminderEntity>> = db.reminderDao().observeAll()
    suspend fun getEnabledSync(): List<ReminderEntity> = db.reminderDao().getEnabledSync()
    suspend fun getByIdSync(id: Long): ReminderEntity? = db.reminderDao().getByIdSync(id)
    suspend fun save(reminder: ReminderEntity): Long = db.reminderDao().insert(reminder)
    suspend fun update(reminder: ReminderEntity) = db.reminderDao().update(reminder)
    suspend fun delete(reminder: ReminderEntity) = db.reminderDao().delete(reminder)
}

class AiChatRepository(private val db: ZendegiYarDatabase) {
    fun observeConversations(): Flow<List<AiConversationEntity>> = db.aiConversationDao().observeConversations()
    fun observeMessages(conversationId: Long): Flow<List<AiConversationMessageEntity>> =
        db.aiConversationDao().observeMessages(conversationId)

    suspend fun ensureDefaultConversation(): Long {
        val list = db.aiConversationDao().getAllConversationsSync()
        if (list.isNotEmpty()) return list.first().id
        return db.aiConversationDao().insertConversation(
            AiConversationEntity(title = "گفتگوی هوشمند اصلی")
        )
    }

    suspend fun createConversation(title: String): Long =
        db.aiConversationDao().insertConversation(AiConversationEntity(title = title))

    suspend fun getConversationSync(conversationId: Long): AiConversationEntity? =
        db.aiConversationDao().getConversationSync(conversationId)

    suspend fun getAllMessagesForConversationSync(conversationId: Long): List<AiConversationMessageEntity> =
        db.aiConversationDao().getMessagesForConversationSync(conversationId)

    suspend fun getRecentMessagesSync(conversationId: Long, limit: Int = 12): List<AiConversationMessageEntity> =
        db.aiConversationDao().getRecentMessagesSync(conversationId, limit).reversed()

    suspend fun updateConversationSummary(conversationId: Long, summaryText: String, upToMessageId: Long) {
        db.aiConversationDao().updateConversationSummary(conversationId, summaryText, upToMessageId)
    }

    suspend fun deleteConversation(conversationId: Long) {
        db.aiConversationDao().deleteConversation(conversationId)
    }

    suspend fun appendMessage(message: AiConversationMessageEntity): Long {
        return db.withTransaction {
            val id = db.aiConversationDao().insertMessage(message)
            val conv = db.aiConversationDao().getConversationSync(message.conversationId)
            if (conv != null) {
                db.aiConversationDao().updateConversation(conv.copy(updatedAtMillis = System.currentTimeMillis()))
            }
            id
        }
    }

    suspend fun markActionApplied(messageId: Long) = db.aiConversationDao().markActionApplied(messageId)
    suspend fun clearMessages(conversationId: Long) {
        db.withTransaction {
            db.aiConversationDao().clearConversationMessages(conversationId)
            db.aiConversationDao().updateConversationSummary(conversationId, "", 0L)
        }
    }
}

class KnowledgeRepository(private val db: ZendegiYarDatabase) {
    fun observeDocuments(): Flow<List<KnowledgeDocumentEntity>> = db.knowledgeDocumentDao().observeAllDocuments()
    suspend fun getAllDocumentsSync(): List<KnowledgeDocumentEntity> = db.knowledgeDocumentDao().getAllDocumentsSync()
    suspend fun getAllChunksSync(): List<KnowledgeChunkEntity> = db.knowledgeDocumentDao().getAllChunksSync()

    suspend fun saveDocumentWithChunks(
        document: KnowledgeDocumentEntity,
        chunks: List<Pair<Int, String>>
    ): Long {
        return db.withTransaction {
            val docId = db.knowledgeDocumentDao().insertDocument(document)
            val chunkEntities = chunks.mapIndexed { idx, (page, text) ->
                KnowledgeChunkEntity(
                    documentId = docId,
                    chunkIndex = idx,
                    pageNumber = page,
                    content = text
                )
            }
            db.knowledgeDocumentDao().insertChunks(chunkEntities)
            docId
        }
    }

    suspend fun deleteDocument(documentId: Long) = db.knowledgeDocumentDao().deleteDocument(documentId)
}

class ProfileSettingsRepository(private val db: ZendegiYarDatabase) {
    fun observeProfile(): Flow<UserProfileEntity?> = db.userProfileDao().observeProfile()
    fun observeSettings(): Flow<AppSettingsEntity?> = db.appSettingsDao().observe()
    suspend fun getProfileSync(): UserProfileEntity = db.userProfileDao().getProfileSync() ?: UserProfileEntity()
    suspend fun updateProfile(profile: UserProfileEntity) = db.userProfileDao().upsert(profile)
    suspend fun updateSettings(settings: AppSettingsEntity) = db.appSettingsDao().upsert(settings)
}

@Serializable
data class BackupBundle(
    val exportedAtMillis: Long,
    val exportedJalaliDate: String,
    val userProfile: UserProfileEntity? = null,
    val taskCategories: List<TaskCategoryEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val financialCategories: List<FinancialCategoryEntity> = emptyList(),
    val incomeTransactions: List<IncomeTransactionEntity> = emptyList(),
    val expenseTransactions: List<ExpenseTransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val debtsReceivables: List<DebtReceivableEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val habits: List<HabitEntity> = emptyList(),
    val habitRecords: List<HabitRecordEntity> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val aiConversations: List<AiConversationEntity> = emptyList(),
    val aiMessages: List<AiConversationMessageEntity> = emptyList(),
    val knowledgeDocuments: List<KnowledgeDocumentEntity> = emptyList(),
    val knowledgeChunks: List<KnowledgeChunkEntity> = emptyList(),
    val appSettings: AppSettingsEntity? = null
)

class BackupRepository(
    private val db: ZendegiYarDatabase,
    private val prefsDataStore: PreferencesDataStore
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportEncryptedBackup(passphrase: String): String {
        val bundle = BackupBundle(
            exportedAtMillis = System.currentTimeMillis(),
            exportedJalaliDate = JalaliCalendar.formatFullPersianDate(JalaliCalendar.todayEpochDay()),
            userProfile = db.userProfileDao().getProfileSync(),
            taskCategories = db.taskCategoryDao().getAllSync(),
            tasks = db.taskDao().getAllSync(),
            financialCategories = db.financialCategoryDao().getAllSync(),
            incomeTransactions = db.incomeDao().getAllSync(),
            expenseTransactions = db.expenseDao().getAllSync(),
            budgets = db.budgetDao().getAllSync(),
            debtsReceivables = db.debtReceivableDao().getAllSync(),
            savingsGoals = db.savingsGoalDao().getAllSync(),
            habits = db.habitDao().getAllSync(),
            habitRecords = db.habitDao().getAllRecordsSync(),
            reminders = db.reminderDao().getAllSync(),
            aiConversations = db.aiConversationDao().getAllConversationsSync(),
            aiMessages = db.aiConversationDao().getAllMessagesSync(),
            knowledgeDocuments = db.knowledgeDocumentDao().getAllDocumentsSync(),
            knowledgeChunks = db.knowledgeDocumentDao().getAllChunksSync(),
            appSettings = db.appSettingsDao().getSync()
        )
        val plain = json.encodeToString(bundle)
        val encrypted = CryptoBackupManager.encryptBackup(plain, passphrase)
        val currentSettings = db.appSettingsDao().getSync() ?: AppSettingsEntity()
        db.appSettingsDao().upsert(currentSettings.copy(lastBackupAtMillis = System.currentTimeMillis()))
        return encrypted
    }

    suspend fun importEncryptedBackup(encryptedContent: String, passphrase: String) {
        val plainJson = CryptoBackupManager.decryptBackup(encryptedContent, passphrase)
        val bundle = json.decodeFromString<BackupBundle>(plainJson)
        db.withTransaction {
            db.knowledgeDocumentDao().deleteAllDocuments()
            db.aiConversationDao().deleteAllConversations()
            db.reminderDao().deleteAll()
            db.habitDao().deleteAllRecords()
            db.habitDao().deleteAllHabits()
            db.savingsGoalDao().deleteAll()
            db.debtReceivableDao().deleteAll()
            db.budgetDao().deleteAll()
            db.expenseDao().deleteAll()
            db.incomeDao().deleteAll()
            db.taskDao().deleteAll()

            DatabaseSeeder.ensureDefaults(db)

            bundle.userProfile?.let { db.userProfileDao().upsert(it) }
            if (bundle.taskCategories.isNotEmpty()) db.taskCategoryDao().insertAll(bundle.taskCategories)
            if (bundle.financialCategories.isNotEmpty()) db.financialCategoryDao().insertAll(bundle.financialCategories)
            if (bundle.tasks.isNotEmpty()) db.taskDao().insertAll(bundle.tasks)
            if (bundle.incomeTransactions.isNotEmpty()) db.incomeDao().insertAll(bundle.incomeTransactions)
            if (bundle.expenseTransactions.isNotEmpty()) db.expenseDao().insertAll(bundle.expenseTransactions)
            if (bundle.budgets.isNotEmpty()) db.budgetDao().insertAll(bundle.budgets)
            if (bundle.debtsReceivables.isNotEmpty()) db.debtReceivableDao().insertAll(bundle.debtsReceivables)
            if (bundle.savingsGoals.isNotEmpty()) db.savingsGoalDao().insertAll(bundle.savingsGoals)
            if (bundle.habits.isNotEmpty()) db.habitDao().insertAllHabits(bundle.habits)
            if (bundle.habitRecords.isNotEmpty()) db.habitDao().insertAllRecords(bundle.habitRecords)
            if (bundle.reminders.isNotEmpty()) db.reminderDao().insertAll(bundle.reminders)
            if (bundle.aiConversations.isNotEmpty()) db.aiConversationDao().insertAllConversations(bundle.aiConversations)
            if (bundle.aiMessages.isNotEmpty()) db.aiConversationDao().insertAllMessages(bundle.aiMessages)
            if (bundle.knowledgeDocuments.isNotEmpty()) db.knowledgeDocumentDao().insertAllDocuments(bundle.knowledgeDocuments)
            if (bundle.knowledgeChunks.isNotEmpty()) db.knowledgeDocumentDao().insertChunks(bundle.knowledgeChunks)
            bundle.appSettings?.let { db.appSettingsDao().upsert(it) }
        }
    }

    suspend fun clearAllPersonalData() {
        db.withTransaction {
            db.knowledgeDocumentDao().deleteAllDocuments()
            db.aiConversationDao().deleteAllConversations()
            db.reminderDao().deleteAll()
            db.habitDao().deleteAllRecords()
            db.habitDao().deleteAllHabits()
            db.savingsGoalDao().deleteAll()
            db.debtReceivableDao().deleteAll()
            db.budgetDao().deleteAll()
            db.expenseDao().deleteAll()
            db.incomeDao().deleteAll()
            db.taskDao().deleteAll()
            db.userProfileDao().upsert(UserProfileEntity())
            db.appSettingsDao().upsert(AppSettingsEntity())
        }
        prefsDataStore.clearSecurityAndModelPrefs()
    }
}
