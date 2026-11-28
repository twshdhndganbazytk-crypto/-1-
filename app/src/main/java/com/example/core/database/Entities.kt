package com.example.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class TaskPriority(val level: Int, val labelFa: String) {
    LOW(1, "کم"),
    NORMAL(2, "عادی"),
    HIGH(3, "بالا"),
    URGENT(4, "فوری")
}

enum class RecurrenceType(val labelFa: String) {
    NONE("بدون تکرار"),
    DAILY("روزانه"),
    WEEKLY("هفتگی"),
    MONTHLY("ماهانه")
}

enum class FinancialType(val labelFa: String) {
    INCOME("درآمد"),
    EXPENSE("هزینه")
}

enum class PaymentMethod(val labelFa: String) {
    BANK_CARD("کارت بانکی"),
    CASH("نقد"),
    TRANSFER("کارت به کارت / پایا"),
    OTHER("سایر")
}

enum class DebtType(val labelFa: String) {
    DEBT("بدهی من"),
    RECEIVABLE("طلب من"),
    INSTALLMENT("قسط")
}

enum class ReminderCategory(val labelFa: String) {
    TASK("وظیفه"),
    INSTALLMENT("قسط"),
    BILL("قبض"),
    HABIT("عادت"),
    CUSTOM("شخصی")
}

@Serializable
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String = "کاربر گرامی",
    val roleLabel: String = "برنامه‌ریزی شخصی",
    val dailyAvailableMinutes: Int = 480,
    val wakeUpMinuteOfDay: Int = 480,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "task_categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class TaskCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long,
    val iconKey: String,
    val isDefault: Boolean = false
)

@Serializable
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("categoryId"),
        Index("dueEpochDay"),
        Index("isCompleted")
    ]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val dueEpochDay: Long,
    val startMinuteOfDay: Int, // 0..1439
    val durationMinutes: Int,  // > 0
    val priorityLevel: Int = TaskPriority.NORMAL.level,
    val categoryId: Long? = null,
    val recurrence: String = RecurrenceType.NONE.name,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "financial_categories",
    indices = [Index(value = ["keyName"], unique = true)]
)
data class FinancialCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyName: String,
    val titleFa: String,
    val type: String, // INCOME or EXPENSE
    val colorHex: Long,
    val isEssential: Boolean = true,
    val isDefault: Boolean = true
)

@Serializable
@Entity(
    tableName = "income_transactions",
    foreignKeys = [
        ForeignKey(
            entity = FinancialCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("categoryId"), Index("epochDay")]
)
data class IncomeTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountRial: Long,
    val categoryId: Long,
    val epochDay: Long,
    val description: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "expense_transactions",
    foreignKeys = [
        ForeignKey(
            entity = FinancialCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("categoryId"), Index("epochDay")]
)
data class ExpenseTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountRial: Long,
    val categoryId: Long,
    val epochDay: Long,
    val paymentMethod: String = PaymentMethod.BANK_CARD.name,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = FinancialCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("categoryId"),
        Index(value = ["jalaliYear", "jalaliMonth", "categoryId"], unique = true)
    ]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jalaliYear: Int,
    val jalaliMonth: Int,
    val categoryId: Long? = null, // null = overall monthly budget
    val limitRial: Long,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "debts_receivables",
    indices = [Index("type"), Index("dueEpochDay"), Index("isSettled")]
)
data class DebtReceivableEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val counterpartyName: String = "",
    val type: String, // DEBT, RECEIVABLE, INSTALLMENT
    val totalAmountRial: Long,
    val paidAmountRial: Long = 0L,
    val installmentCount: Int = 1,
    val paidInstallments: Int = 0,
    val dueEpochDay: Long,
    val notes: String = "",
    val isSettled: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "savings_goals",
    indices = [Index("priorityLevel"), Index("deadlineEpochDay")]
)
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val goalCategory: String = "مالی", // مالی، مهارت، تحصیل، سلامتی، خرید
    val targetAmountRial: Long = 0L, // 0 if non-monetary progress (e.g., 100 units/hours)
    val currentAmountRial: Long = 0L,
    val targetUnits: Int = 100,
    val currentUnits: Int = 0,
    val isMonetary: Boolean = true,
    val deadlineEpochDay: Long,
    val priorityLevel: Int = TaskPriority.NORMAL.level,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val categoryKey: String = "PERSONAL",
    val targetPerWeek: Int = 7,
    val reminderMinuteOfDay: Int? = null,
    val isActive: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "habit_records",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("habitId"), Index(value = ["habitId", "epochDay"], unique = true)]
)
data class HabitRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val epochDay: Long,
    val isCompleted: Boolean = true,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "reminders",
    indices = [Index("triggerEpochDay"), Index("isEnabled")]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String = "",
    val category: String = ReminderCategory.CUSTOM.name,
    val triggerEpochDay: Long,
    val triggerMinuteOfDay: Int,
    val recurrence: String = RecurrenceType.NONE.name,
    val linkedEntityId: Long? = null,
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "ai_conversations")
data class AiConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val summaryText: String = "",
    val summarizedUpToMessageId: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "ai_conversation_messages",
    foreignKeys = [
        ForeignKey(
            entity = AiConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId"), Index("createdAtMillis")]
)
data class AiConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val sender: String, // USER or ASSISTANT
    val content: String,
    val engineSource: String = "DETERMINISTIC", // DETERMINISTIC, LOCAL_LLM, DOCUMENT_RAG
    val actionPayloadJson: String? = null,
    val isActionApplied: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "knowledge_documents")
data class KnowledgeDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val docType: String, // PDF or TXT
    val fileSizeBytes: Long,
    val charCount: Int,
    val chunkCount: Int,
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "knowledge_chunks",
    foreignKeys = [
        ForeignKey(
            entity = KnowledgeDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class KnowledgeChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val chunkIndex: Int,
    val pageNumber: Int = 1,
    val content: String
)

@Serializable
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = "SYSTEM",
    val currencyUnit: String = "TOMAN",
    val notificationsEnabled: Boolean = true,
    val autoBackupEnabled: Boolean = false,
    val lastBackupAtMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
