package com.example.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfileSync(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}

@Dao
interface TaskCategoryDao {
    @Query("SELECT * FROM task_categories ORDER BY id ASC")
    fun observeAll(): Flow<List<TaskCategoryEntity>>

    @Query("SELECT * FROM task_categories ORDER BY id ASC")
    suspend fun getAllSync(): List<TaskCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<TaskCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: TaskCategoryEntity): Long
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY dueEpochDay ASC, startMinuteOfDay ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE dueEpochDay = :epochDay ORDER BY isCompleted ASC, priorityLevel DESC, startMinuteOfDay ASC")
    fun observeByDay(epochDay: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE dueEpochDay BETWEEN :startDay AND :endDay ORDER BY dueEpochDay ASC, startMinuteOfDay ASC")
    fun observeInRange(startDay: Long, endDay: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY dueEpochDay ASC, startMinuteOfDay ASC")
    suspend fun getAllSync(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE dueEpochDay = :epochDay ORDER BY startMinuteOfDay ASC")
    suspend fun getByDaySync(epochDay: Long): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE dueEpochDay < :todayEpochDay AND isCompleted = 0 ORDER BY priorityLevel DESC, dueEpochDay ASC")
    suspend fun getUnfinishedPastTasksSync(todayEpochDay: Long): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Update
    suspend fun update(task: TaskEntity)

    @Delete
    suspend fun delete(task: TaskEntity)

    @Query("UPDATE tasks SET isCompleted = :completed, completedAtMillis = :completedAt WHERE id = :taskId")
    suspend fun setCompleted(taskId: Long, completed: Boolean, completedAt: Long?)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface FinancialCategoryDao {
    @Query("SELECT * FROM financial_categories ORDER BY id ASC")
    fun observeAll(): Flow<List<FinancialCategoryEntity>>

    @Query("SELECT * FROM financial_categories ORDER BY id ASC")
    suspend fun getAllSync(): List<FinancialCategoryEntity>

    @Query("SELECT * FROM financial_categories WHERE keyName = :keyName LIMIT 1")
    suspend fun getByKeySync(keyName: String): FinancialCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<FinancialCategoryEntity>)
}

@Dao
interface IncomeDao {
    @Query("SELECT * FROM income_transactions ORDER BY epochDay DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<IncomeTransactionEntity>>

    @Query("SELECT * FROM income_transactions WHERE epochDay BETWEEN :startDay AND :endDay ORDER BY epochDay DESC")
    fun observeInRange(startDay: Long, endDay: Long): Flow<List<IncomeTransactionEntity>>

    @Query("SELECT * FROM income_transactions ORDER BY epochDay DESC")
    suspend fun getAllSync(): List<IncomeTransactionEntity>

    @Query("SELECT COALESCE(SUM(amountRial), 0) FROM income_transactions WHERE epochDay BETWEEN :startDay AND :endDay")
    suspend fun sumInRangeSync(startDay: Long, endDay: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: IncomeTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<IncomeTransactionEntity>)

    @Delete
    suspend fun delete(entity: IncomeTransactionEntity)

    @Query("DELETE FROM income_transactions")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense_transactions ORDER BY epochDay DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<ExpenseTransactionEntity>>

    @Query("SELECT * FROM expense_transactions WHERE epochDay BETWEEN :startDay AND :endDay ORDER BY epochDay DESC")
    fun observeInRange(startDay: Long, endDay: Long): Flow<List<ExpenseTransactionEntity>>

    @Query("SELECT * FROM expense_transactions ORDER BY epochDay DESC")
    suspend fun getAllSync(): List<ExpenseTransactionEntity>

    @Query("SELECT COALESCE(SUM(amountRial), 0) FROM expense_transactions WHERE epochDay BETWEEN :startDay AND :endDay")
    suspend fun sumInRangeSync(startDay: Long, endDay: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ExpenseTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExpenseTransactionEntity>)

    @Delete
    suspend fun delete(entity: ExpenseTransactionEntity)

    @Query("DELETE FROM expense_transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE jalaliYear = :year AND jalaliMonth = :month")
    fun observeForMonth(year: Int, month: Int): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY jalaliYear DESC, jalaliMonth DESC")
    suspend fun getAllSync(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE jalaliYear = :year AND jalaliMonth = :month AND categoryId IS NULL LIMIT 1")
    suspend fun getOverallMonthBudgetSync(year: Int, month: Int): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<BudgetEntity>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface DebtReceivableDao {
    @Query("SELECT * FROM debts_receivables ORDER BY isSettled ASC, dueEpochDay ASC")
    fun observeAll(): Flow<List<DebtReceivableEntity>>

    @Query("SELECT * FROM debts_receivables ORDER BY dueEpochDay ASC")
    suspend fun getAllSync(): List<DebtReceivableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DebtReceivableEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<DebtReceivableEntity>)

    @Update
    suspend fun update(entity: DebtReceivableEntity)

    @Delete
    suspend fun delete(entity: DebtReceivableEntity)

    @Query("DELETE FROM debts_receivables")
    suspend fun deleteAll()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY priorityLevel DESC, deadlineEpochDay ASC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY priorityLevel DESC, deadlineEpochDay ASC")
    suspend fun getAllSync(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(goals: List<SavingsGoalEntity>)

    @Update
    suspend fun update(goal: SavingsGoalEntity)

    @Delete
    suspend fun delete(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE isActive = 1 ORDER BY id ASC")
    fun observeActive(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY id ASC")
    suspend fun getAllSync(): List<HabitEntity>

    @Query("SELECT * FROM habit_records ORDER BY epochDay DESC")
    fun observeAllRecords(): Flow<List<HabitRecordEntity>>

    @Query("SELECT * FROM habit_records ORDER BY epochDay DESC")
    suspend fun getAllRecordsSync(): List<HabitRecordEntity>

    @Query("SELECT * FROM habit_records WHERE habitId = :habitId AND epochDay = :epochDay LIMIT 1")
    suspend fun getRecordSync(habitId: Long, epochDay: Long): HabitRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: HabitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllHabits(habits: List<HabitEntity>)

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    @Delete
    suspend fun deleteHabit(habit: HabitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: HabitRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRecords(records: List<HabitRecordEntity>)

    @Delete
    suspend fun deleteRecord(record: HabitRecordEntity)

    @Query("DELETE FROM habit_records")
    suspend fun deleteAllRecords()

    @Query("DELETE FROM habits")
    suspend fun deleteAllHabits()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY triggerEpochDay ASC, triggerMinuteOfDay ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE isEnabled = 1 ORDER BY triggerEpochDay ASC, triggerMinuteOfDay ASC")
    suspend fun getEnabledSync(): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY id ASC")
    suspend fun getAllSync(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getByIdSync(id: Long): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ReminderEntity>)

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}

@Dao
interface AiConversationDao {
    @Query("SELECT * FROM ai_conversations ORDER BY updatedAtMillis DESC")
    fun observeConversations(): Flow<List<AiConversationEntity>>

    @Query("SELECT * FROM ai_conversations ORDER BY updatedAtMillis DESC")
    suspend fun getAllConversationsSync(): List<AiConversationEntity>

    @Query("SELECT * FROM ai_conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversationSync(conversationId: Long): AiConversationEntity?

    @Query("SELECT * FROM ai_conversation_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<AiConversationMessageEntity>>

    @Query("SELECT * FROM ai_conversation_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getMessagesForConversationSync(conversationId: Long): List<AiConversationMessageEntity>

    @Query("SELECT * FROM ai_conversation_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessagesSync(conversationId: Long, limit: Int): List<AiConversationMessageEntity>

    @Query("SELECT * FROM ai_conversation_messages ORDER BY id ASC")
    suspend fun getAllMessagesSync(): List<AiConversationMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: AiConversationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllConversations(items: List<AiConversationEntity>)

    @Update
    suspend fun updateConversation(conversation: AiConversationEntity)

    @Query("UPDATE ai_conversations SET summaryText = :summaryText, summarizedUpToMessageId = :upToId WHERE id = :conversationId")
    suspend fun updateConversationSummary(conversationId: Long, summaryText: String, upToId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiConversationMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllMessages(items: List<AiConversationMessageEntity>)

    @Query("UPDATE ai_conversation_messages SET isActionApplied = 1 WHERE id = :messageId")
    suspend fun markActionApplied(messageId: Long)

    @Query("DELETE FROM ai_conversation_messages WHERE conversationId = :conversationId")
    suspend fun clearConversationMessages(conversationId: Long)

    @Query("DELETE FROM ai_conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: Long)

    @Query("DELETE FROM ai_conversations")
    suspend fun deleteAllConversations()
}

@Dao
interface KnowledgeDocumentDao {
    @Query("SELECT * FROM knowledge_documents ORDER BY addedAtMillis DESC")
    fun observeAllDocuments(): Flow<List<KnowledgeDocumentEntity>>

    @Query("SELECT * FROM knowledge_documents ORDER BY addedAtMillis DESC")
    suspend fun getAllDocumentsSync(): List<KnowledgeDocumentEntity>

    @Query("SELECT * FROM knowledge_chunks ORDER BY documentId ASC, chunkIndex ASC")
    suspend fun getAllChunksSync(): List<KnowledgeChunkEntity>

    @Query("SELECT * FROM knowledge_chunks WHERE documentId = :documentId ORDER BY chunkIndex ASC")
    suspend fun getChunksForDocumentSync(documentId: Long): List<KnowledgeChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: KnowledgeDocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDocuments(docs: List<KnowledgeDocumentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<KnowledgeChunkEntity>)

    @Query("DELETE FROM knowledge_documents WHERE id = :documentId")
    suspend fun deleteDocument(documentId: Long)

    @Query("DELETE FROM knowledge_documents")
    suspend fun deleteAllDocuments()
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSync(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}
