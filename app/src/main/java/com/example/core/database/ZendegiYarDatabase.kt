package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        UserProfileEntity::class,
        TaskCategoryEntity::class,
        TaskEntity::class,
        FinancialCategoryEntity::class,
        IncomeTransactionEntity::class,
        ExpenseTransactionEntity::class,
        BudgetEntity::class,
        DebtReceivableEntity::class,
        SavingsGoalEntity::class,
        HabitEntity::class,
        HabitRecordEntity::class,
        ReminderEntity::class,
        AiConversationEntity::class,
        AiConversationMessageEntity::class,
        KnowledgeDocumentEntity::class,
        KnowledgeChunkEntity::class,
        AppSettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ZendegiYarDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun taskCategoryDao(): TaskCategoryDao
    abstract fun taskDao(): TaskDao
    abstract fun financialCategoryDao(): FinancialCategoryDao
    abstract fun incomeDao(): IncomeDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun budgetDao(): BudgetDao
    abstract fun debtReceivableDao(): DebtReceivableDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun habitDao(): HabitDao
    abstract fun reminderDao(): ReminderDao
    abstract fun aiConversationDao(): AiConversationDao
    abstract fun knowledgeDocumentDao(): KnowledgeDocumentDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_conversations ADD COLUMN summaryText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ai_conversations ADD COLUMN summarizedUpToMessageId INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS knowledge_documents (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        docType TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        charCount INTEGER NOT NULL,
                        chunkCount INTEGER NOT NULL,
                        addedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS knowledge_chunks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        documentId INTEGER NOT NULL,
                        chunkIndex INTEGER NOT NULL,
                        pageNumber INTEGER NOT NULL,
                        content TEXT NOT NULL,
                        FOREIGN KEY(documentId) REFERENCES knowledge_documents(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_chunks_documentId ON knowledge_chunks(documentId)")
            }
        }

        fun build(context: Context): ZendegiYarDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ZendegiYarDatabase::class.java,
                "zendegiyar_local.db"
            ).addMigrations(MIGRATION_1_2).build()
        }

        fun buildInMemory(context: Context): ZendegiYarDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                ZendegiYarDatabase::class.java
            ).allowMainThreadQueries().build()
        }
    }
}

/**
 * Seeds ONLY structural category definitions and default profile/settings.
 * Never seeds fake financial figures, fake tasks, or fake sample transactions.
 */
object DatabaseSeeder {
    val DEFAULT_TASK_CATEGORIES = listOf(
        TaskCategoryEntity(id = 1, name = "کار و شغلی", colorHex = 0xFF1E3E62, iconKey = "work", isDefault = true),
        TaskCategoryEntity(id = 2, name = "مطالعه و آموزش", colorHex = 0xFF16C7C2, iconKey = "study", isDefault = true),
        TaskCategoryEntity(id = 3, name = "خانواده و خانه", colorHex = 0xFFFFB703, iconKey = "home", isDefault = true),
        TaskCategoryEntity(id = 4, name = "سلامت و ورزش", colorHex = 0xFF10B981, iconKey = "health", isDefault = true),
        TaskCategoryEntity(id = 5, name = "امور مالی و اداری", colorHex = 0xFF6366F1, iconKey = "finance", isDefault = true),
        TaskCategoryEntity(id = 6, name = "شخصی", colorHex = 0xFF8B5CF6, iconKey = "personal", isDefault = true)
    )

    val DEFAULT_FINANCIAL_CATEGORIES = listOf(
        // Expenses
        FinancialCategoryEntity(id = 1, keyName = "food", titleFa = "خوراک و غذا", type = FinancialType.EXPENSE.name, colorHex = 0xFFFFB703, isEssential = true),
        FinancialCategoryEntity(id = 2, keyName = "transportation", titleFa = "حمل و نقل", type = FinancialType.EXPENSE.name, colorHex = 0xFF38BDF8, isEssential = true),
        FinancialCategoryEntity(id = 3, keyName = "housing", titleFa = "مسکن و اجاره", type = FinancialType.EXPENSE.name, colorHex = 0xFF1E3E62, isEssential = true),
        FinancialCategoryEntity(id = 4, keyName = "shopping", titleFa = "خرید", type = FinancialType.EXPENSE.name, colorHex = 0xFFEC4899, isEssential = false),
        FinancialCategoryEntity(id = 5, keyName = "education", titleFa = "آموزش", type = FinancialType.EXPENSE.name, colorHex = 0xFF16C7C2, isEssential = true),
        FinancialCategoryEntity(id = 6, keyName = "healthcare", titleFa = "سلامت و درمان", type = FinancialType.EXPENSE.name, colorHex = 0xFF10B981, isEssential = true),
        FinancialCategoryEntity(id = 7, keyName = "entertainment", titleFa = "تفریح و سرگرمی", type = FinancialType.EXPENSE.name, colorHex = 0xFFA855F7, isEssential = false),
        FinancialCategoryEntity(id = 8, keyName = "bills", titleFa = "قبوض و شارژ", type = FinancialType.EXPENSE.name, colorHex = 0xFFF97316, isEssential = true),
        FinancialCategoryEntity(id = 9, keyName = "other_expenses", titleFa = "سایر هزینه‌ها", type = FinancialType.EXPENSE.name, colorHex = 0xFF64748B, isEssential = false),
        // Income
        FinancialCategoryEntity(id = 10, keyName = "salary", titleFa = "حقوق و دستمزد", type = FinancialType.INCOME.name, colorHex = 0xFF10B981, isEssential = true),
        FinancialCategoryEntity(id = 11, keyName = "business_income", titleFa = "درآمد کسب‌وکار", type = FinancialType.INCOME.name, colorHex = 0xFF16C7C2, isEssential = true),
        FinancialCategoryEntity(id = 12, keyName = "other_income", titleFa = "سایر درآمدها", type = FinancialType.INCOME.name, colorHex = 0xFFFFB703, isEssential = true)
    )

    suspend fun ensureDefaults(db: ZendegiYarDatabase) {
        db.withTransaction {
            if (db.taskCategoryDao().getAllSync().isEmpty()) {
                db.taskCategoryDao().insertAll(DEFAULT_TASK_CATEGORIES)
            }
            if (db.financialCategoryDao().getAllSync().isEmpty()) {
                db.financialCategoryDao().insertAll(DEFAULT_FINANCIAL_CATEGORIES)
            }
            if (db.userProfileDao().getProfileSync() == null) {
                db.userProfileDao().upsert(UserProfileEntity())
            }
            if (db.appSettingsDao().getSync() == null) {
                db.appSettingsDao().upsert(AppSettingsEntity())
            }
        }
    }

    fun seedAsync(db: ZendegiYarDatabase) {
        CoroutineScope(Dispatchers.IO).launch {
            ensureDefaults(db)
        }
    }
}
