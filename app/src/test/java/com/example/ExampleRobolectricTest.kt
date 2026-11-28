package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.JalaliCalendar
import com.example.core.database.BackupRepository
import com.example.core.database.DatabaseSeeder
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.IncomeTransactionEntity
import com.example.core.database.PreferencesDataStore
import com.example.core.database.TaskEntity
import com.example.core.database.ZendegiYarDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: ZendegiYarDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = ZendegiYarDatabase.buildInMemory(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches ZendegiYar AI and offline manifest has no INTERNET permission`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("زندگییار AI", appName)

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(requested.contains(Manifest.permission.INTERNET))
    }

    @Test
    fun `room database operations and encrypted backup export import round trip`() = runBlocking {
        DatabaseSeeder.ensureDefaults(db)
        val prefs = PreferencesDataStore(context)
        val backupRepo = BackupRepository(db, prefs)

        val today = JalaliCalendar.todayEpochDay()
        db.taskDao().insert(
            TaskEntity(
                title = "مطالعه معماری تمیز",
                dueEpochDay = today,
                startMinuteOfDay = 600,
                durationMinutes = 90
            )
        )
        db.incomeDao().insert(
            IncomeTransactionEntity(
                amountRial = 15_000_000L,
                categoryId = 10L,
                epochDay = today,
                description = "پروژه آفلاین"
            )
        )
        db.expenseDao().insert(
            ExpenseTransactionEntity(
                amountRial = 2_500_000L,
                categoryId = 1L,
                epochDay = today,
                notes = "خرید خوراک"
            )
        )

        val encrypted = backupRepo.exportEncryptedBackup("TestPass1405")
        backupRepo.clearAllPersonalData()
        assertEquals(0, db.taskDao().getAllSync().size)
        assertEquals(0, db.incomeDao().getAllSync().size)

        backupRepo.importEncryptedBackup(encrypted, "TestPass1405")
        val restoredTasks = db.taskDao().getAllSync()
        val restoredIncomes = db.incomeDao().getAllSync()
        val restoredExpenses = db.expenseDao().getAllSync()

        assertEquals(1, restoredTasks.size)
        assertEquals("مطالعه معماری تمیز", restoredTasks.first().title)
        assertEquals(15_000_000L, restoredIncomes.sumOf { it.amountRial })
        assertEquals(2_500_000L, restoredExpenses.sumOf { it.amountRial })
    }

    @Test
    fun `manifest disables cloud allowBackup and local llm engine reports unavailable when no model installed`() = runBlocking {
        val appFlags = context.applicationInfo.flags
        assertEquals(0, appFlags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP)

        val llmEngine = com.example.core.ai.LiteRtLmLanguageModelEngine(context)
        val status = llmEngine.inspectModelStatus("")
        assertFalse(status is com.example.core.ai.LocalModelStatus.Available)
        val unavailable = status as com.example.core.ai.LocalModelStatus.Unavailable
        assertFalse(unavailable.reasonFa.isBlank())
    }

    @Test
    fun `local ai coordinator answers greetings, tasks, today spending, and debts from local db`() = runBlocking {
        DatabaseSeeder.ensureDefaults(db)
        val plannerRepo = com.example.core.database.PlannerRepository(db)
        val financeRepo = com.example.core.database.FinanceRepository(db)
        val goalsRepo = com.example.core.database.GoalsAndHabitsRepository(db)
        val knowledgeRepo = com.example.core.database.KnowledgeRepository(db)
        val chatRepo = com.example.core.database.AiChatRepository(db)

        val today = JalaliCalendar.todayEpochDay()
        plannerRepo.saveTask(
            TaskEntity(
                title = "جلسه پروژه",
                dueEpochDay = today,
                startMinuteOfDay = 600,
                durationMinutes = 60
            )
        )
        financeRepo.addExpense(
            ExpenseTransactionEntity(
                amountRial = 1_200_000L,
                categoryId = 1L,
                epochDay = today,
                notes = "ناهار"
            )
        )
        financeRepo.saveDebtReceivable(
            com.example.core.database.DebtReceivableEntity(
                title = "قسط لپ‌تاپ",
                counterpartyName = "فروشگاه",
                type = com.example.core.database.DebtType.INSTALLMENT.name,
                totalAmountRial = 25_000_000L,
                dueEpochDay = today + 5L
            )
        )

        val coordinator = com.example.core.ai.LocalAiCoordinator(
            languageModelEngine = com.example.core.ai.LiteRtLmLanguageModelEngine(context),
            documentKnowledgeEngine = com.example.core.ai.AndroidLocalDocumentKnowledgeEngine(context, knowledgeRepo),
            planningEngine = com.example.core.ai.DeterministicLocalPlanningEngine(),
            financialAnalysisEngine = com.example.core.ai.DeterministicLocalFinancialAnalysisEngine(),
            recommendationEngine = com.example.core.ai.DeterministicLocalRecommendationEngine(),
            plannerRepository = plannerRepo,
            financeRepository = financeRepo,
            goalsAndHabitsRepository = goalsRepo,
            aiChatRepository = chatRepo
        )
        val perms = com.example.core.ai.AiChatContextPermissions()

        val greeting = coordinator.processUserMessage("سلام", emptyList(), perms, com.example.core.common.CurrencyUnit.TOMAN, "")
        assertEquals(com.example.core.ai.AiEngineSource.DETERMINISTIC, greeting.engineSource)
        assert(greeting.textFa.contains("سلام"))

        val tasksReply = coordinator.processUserMessage("امروز چه کارهایی دارم؟", emptyList(), perms, com.example.core.common.CurrencyUnit.TOMAN, "")
        assert(tasksReply.textFa.contains("جلسه پروژه"))

        val todaySpendReply = coordinator.processUserMessage("امروز چقدر خرج کردم؟", emptyList(), perms, com.example.core.common.CurrencyUnit.TOMAN, "")
        assert(todaySpendReply.textFa.contains("۱۲۰٬۰۰۰ تومان"))

        val debtsReply = coordinator.processUserMessage("اقساط و بدهی‌هام چقدره؟", emptyList(), perms, com.example.core.common.CurrencyUnit.TOMAN, "")
        assert(debtsReply.textFa.contains("قسط لپ‌تاپ"))

        val wordTxReply = coordinator.processUserMessage("پنجاه هزار تومن اسنپ", emptyList(), perms, com.example.core.common.CurrencyUnit.TOMAN, "")
        assertEquals("TRANSACTION_PREVIEW", wordTxReply.actionPayload?.actionType)
        assertEquals(500_000L, wordTxReply.actionPayload?.transaction?.amountRial)
    }
}
