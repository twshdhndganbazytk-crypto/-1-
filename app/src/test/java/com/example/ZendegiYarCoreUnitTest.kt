package com.example

import com.example.core.ai.DeterministicLocalFinancialAnalysisEngine
import com.example.core.ai.DeterministicLocalPlanningEngine
import com.example.core.ai.DeterministicLocalRecommendationEngine
import com.example.core.common.CryptoBackupManager
import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.DatabaseSeeder
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.HabitEntity
import com.example.core.database.HabitRecordEntity
import com.example.core.database.IncomeTransactionEntity
import com.example.core.database.SavingsGoalEntity
import com.example.core.database.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZendegiYarCoreUnitTest {

    @Test
    fun `jalali and gregorian round-trip conversion and leap years`() {
        // Nowruz 1403-01-01 == 2024-03-20 (1403 is a Jalali leap year)
        val nowruz1403 = JalaliCalendar.jalaliToGregorian(1403, 1, 1)
        assertEquals(2024, nowruz1403.year)
        assertEquals(3, nowruz1403.month)
        assertEquals(20, nowruz1403.day)
        assertTrue(JalaliCalendar.isJalaliLeapYear(1403))
        assertEquals(30, JalaliCalendar.jalaliMonthLength(1403, 12))
        assertFalse(JalaliCalendar.isJalaliLeapYear(1404))
        assertEquals(29, JalaliCalendar.jalaliMonthLength(1404, 12))

        val back = JalaliCalendar.gregorianToJalali(2024, 3, 20)
        assertEquals(1403, back.year)
        assertEquals(1, back.month)
        assertEquals(1, back.day)

        val epoch = JalaliCalendar.jalaliToEpochDay(1405, 9, 6)
        val decoded = JalaliCalendar.epochDayToJalali(epoch)
        assertEquals(1405, decoded.year)
        assertEquals(9, decoded.month)
        assertEquals(6, decoded.day)
    }

    @Test
    fun `persian number formatting and exact integer rial toman conversion`() {
        assertEquals("۱۲۳٬۴۵۶ تومان", PersianNumberFormatter.formatMoney(1_234_560L, CurrencyUnit.TOMAN))
        assertEquals("۱٬۲۳۴٬۵۶۰ ریال", PersianNumberFormatter.formatMoney(1_234_560L, CurrencyUnit.RIAL))
        assertEquals(8_000_000L, PersianNumberFormatter.inputAmountToRial(800_000L, CurrencyUnit.TOMAN))
        assertEquals(12345L, PersianNumberFormatter.parsePositiveLong("۱۲٬۳۴۵"))
    }

    @Test
    fun `crypto backup encryption and pin hashing round trip`() {
        val hashed = CryptoBackupManager.hashPin("4829")
        assertTrue(CryptoBackupManager.verifyPin("4829", hashed.hashBase64, hashed.saltBase64))
        assertFalse(CryptoBackupManager.verifyPin("0000", hashed.hashBase64, hashed.saltBase64))

        val secretJson = """{"user":"سارا","balanceRial":35000000}"""
        val encrypted = CryptoBackupManager.encryptBackup(secretJson, "MyStrongPass1405")
        assertFalse(encrypted.contains("سارا"))
        val decrypted = CryptoBackupManager.decryptBackup(encrypted, "MyStrongPass1405")
        assertEquals(secretJson, decrypted)
    }

    @Test
    fun `financial analysis engine calculates monthly summary budget savings and parses persian commands`() {
        val engine = DeterministicLocalFinancialAnalysisEngine()
        val categories = DatabaseSeeder.DEFAULT_FINANCIAL_CATEGORIES
        val day1 = JalaliCalendar.jalaliToEpochDay(1405, 9, 1)
        val day5 = JalaliCalendar.jalaliToEpochDay(1405, 9, 5)

        val incomes = listOf(
            IncomeTransactionEntity(id = 1, amountRial = 30_000_000L, categoryId = 10L, epochDay = day1) // 3M Toman
        )
        val expenses = listOf(
            ExpenseTransactionEntity(id = 1, amountRial = 2_000_000L, categoryId = 1L, epochDay = day1), // 200k Toman Food
            ExpenseTransactionEntity(id = 2, amountRial = 8_000_000L, categoryId = 7L, epochDay = day5)  // 800k Toman Entertainment
        )

        val report = engine.analyzeMonth(
            jalaliYear = 1405,
            jalaliMonth = 9,
            todayEpochDay = day5,
            incomes = incomes,
            expenses = expenses,
            categories = categories,
            overallMonthlyBudgetRial = 25_000_000L,
            currency = CurrencyUnit.TOMAN
        )

        assertEquals(30_000_000L, report.totalIncomeRial)
        assertEquals(10_000_000L, report.totalExpenseRial)
        assertEquals(20_000_000L, report.netSavingsRial)
        assertEquals(66, report.savingsRatePercent)
        assertEquals(15_000_000L, report.remainingMonthlyBudgetRial)
        assertEquals(26, report.remainingDaysInMonth)
        assertEquals(15_000_000L / 26L, report.remainingDailyBudgetRial)
        assertEquals(8_000_000L, report.unnecessarySpendingTotalRial)

        val parsedExpense = engine.parseTransactionOrQuery(
            userMessage = "امروز ۲۰۰ هزار تومان برای غذا خرج کردم.",
            todayEpochDay = day5,
            defaultCurrency = CurrencyUnit.TOMAN,
            categories = categories,
            report = report
        )
        val txExp = parsedExpense?.actionPayload?.transaction
        assertNotNull(txExp)
        assertEquals(2_000_000L, txExp!!.amountRial)
        assertEquals("EXPENSE", txExp.type)

        val parsedIncome = engine.parseTransactionOrQuery(
            userMessage = "امروز ۸۰۰ هزار تومان درآمد داشتم.",
            todayEpochDay = day5,
            defaultCurrency = CurrencyUnit.TOMAN,
            categories = categories,
            report = report
        )
        val txInc = parsedIncome?.actionPayload?.transaction
        assertNotNull(txInc)
        assertEquals(8_000_000L, txInc!!.amountRial)
        assertEquals("INCOME", txInc.type)
    }

    @Test
    fun `planning engine detects conflicts, reschedules unfinished tasks, and parses persian prompt`() {
        val engine = DeterministicLocalPlanningEngine()
        val today = 20000L
        val tomorrow = today + 1L
        val existingTomorrow = listOf(
            TaskEntity(
                id = 1,
                title = "جلسه تیم",
                dueEpochDay = tomorrow,
                startMinuteOfDay = 510, // 08:30
                durationMinutes = 60
            )
        )

        val conflicts = engine.detectConflicts(520, 45, existingTomorrow)
        assertEquals(1, conflicts.size)

        val proposal = engine.parseAndBuildProposal(
            userMessage = "برای فردا برنامه‌ریزی کن. ساعت ۸ بیدار می‌شوم، ۴ ساعت کار دارم و ۲ ساعت مطالعه می‌خواهم.",
            todayEpochDay = today,
            wakeUpMinute = 480,
            existingTasksForDay = { day -> if (day == tomorrow) existingTomorrow else emptyList() },
            unfinishedPastTasks = emptyList(),
            categories = DatabaseSeeder.DEFAULT_TASK_CATEGORIES
        )
        assertNotNull(proposal)
        assertEquals(tomorrow, proposal!!.targetEpochDay)
        assertEquals(2, proposal.proposedTasks.size)
        assertEquals(240, proposal.proposedTasks[0].durationMinutes)
        assertEquals(120, proposal.proposedTasks[1].durationMinutes)
        // First task shifted past 08:30-09:30 conflict!
        assertTrue(proposal.proposedTasks[0].startMinuteOfDay >= 570)

        val unfinished = listOf(
            TaskEntity(
                id = 42,
                title = "ارسال گزارش ماهانه",
                dueEpochDay = today - 1L,
                startMinuteOfDay = 600,
                durationMinutes = 60,
                isCompleted = false
            )
        )
        val autoPlan = engine.buildAutoScheduleForDay(
            targetEpochDay = tomorrow,
            wakeUpMinute = 480,
            availableMinutes = 300,
            existingTasks = existingTomorrow,
            unfinishedPastTasks = unfinished,
            categories = DatabaseSeeder.DEFAULT_TASK_CATEGORIES
        )
        assertTrue(autoPlan.rescheduledTaskIds.contains(42L))
        assertTrue(autoPlan.proposedTasks.any { it.title.contains("ارسال گزارش ماهانه") })
    }

    @Test
    fun `recommendation engine projects goals, detects overdue routines, and generates weekly summary`() {
        val recEngine = DeterministicLocalRecommendationEngine()
        val finEngine = DeterministicLocalFinancialAnalysisEngine()
        val day = JalaliCalendar.jalaliToEpochDay(1405, 9, 10)
        val categories = DatabaseSeeder.DEFAULT_FINANCIAL_CATEGORIES

        val goals = listOf(
            SavingsGoalEntity(
                id = 1L,
                title = "صندوق اضطراری",
                isMonetary = true,
                targetAmountRial = 30_000_000L,
                currentAmountRial = 15_000_000L,
                deadlineEpochDay = day + 60L,
                priorityLevel = 3
            )
        )
        val projections = recEngine.projectGoals(
            todayEpochDay = day,
            goals = goals,
            monthlyNetSavingsRial = 15_000_000L // 500k Rial/day -> 30 days remaining
        )
        assertEquals(1, projections.size)
        assertEquals(50, projections.first().progressPercent)
        assertEquals(30, projections.first().estimatedDaysToComplete)

        val tasks = listOf(
            TaskEntity(id = 1L, title = "پرداخت قبض", dueEpochDay = day - 1L, startMinuteOfDay = 540, durationMinutes = 30, isCompleted = false),
            TaskEntity(id = 2L, title = "مرور کد", dueEpochDay = day, startMinuteOfDay = 600, durationMinutes = 60, isCompleted = true)
        )
        val incomes = listOf(IncomeTransactionEntity(id = 1L, amountRial = 20_000_000L, categoryId = 10L, epochDay = day))
        val expenses = listOf(ExpenseTransactionEntity(id = 1L, amountRial = 5_000_000L, categoryId = 1L, epochDay = day))
        val habits = listOf(HabitEntity(id = 7L, title = "مطالعه روزانه"))
        val records = listOf(HabitRecordEntity(id = 1L, habitId = 7L, epochDay = day - 1L))

        val report = finEngine.analyzeMonth(1405, 9, day, incomes, expenses, categories, 0L, CurrencyUnit.TOMAN)
        val recs = recEngine.generateRecommendations(day, tasks, goals, habits, records, report, CurrencyUnit.TOMAN)
        assertTrue(recs.any { it.id == "overdue_tasks" })
        assertTrue(recs.any { it.id == "habits_today" })

        val weekly = recEngine.generateWeeklySummary(day, tasks, incomes, expenses, records, CurrencyUnit.TOMAN)
        assertEquals(1, weekly.completedTasksCount)
        assertEquals(2, weekly.totalTasksCount)
        assertEquals(1, weekly.habitCheckInsCount)
        assertEquals(20_000_000L, weekly.weeklyIncomeRial)
        assertEquals(5_000_000L, weekly.weeklyExpenseRial)
    }

    @Test
    fun `overflow-safe integer arithmetic and wrong-passphrase backup rejection`() {
        assertEquals(Long.MAX_VALUE, PersianNumberFormatter.safeAdd(Long.MAX_VALUE - 10L, 50L))
        assertEquals(Long.MAX_VALUE, PersianNumberFormatter.inputAmountToRial(Long.MAX_VALUE / 2L, CurrencyUnit.TOMAN))
        assertEquals(50, PersianNumberFormatter.safePercent(5_000_000_000_000_000L, 10_000_000_000_000_000L))

        val encrypted = CryptoBackupManager.encryptBackup("""{"ok":true}""", "CorrectPass123")
        var failedWithWrongPass = false
        try {
            CryptoBackupManager.decryptBackup(encrypted, "WrongPass123")
        } catch (_: Exception) {
            failedWithWrongPass = true
        }
        assertTrue(failedWithWrongPass)
    }

    @Test
    fun `natural persian word-numbers and implicit expense categories parse accurately`() {
        val engine = DeterministicLocalFinancialAnalysisEngine()
        val categories = DatabaseSeeder.DEFAULT_FINANCIAL_CATEGORIES
        val day = JalaliCalendar.jalaliToEpochDay(1405, 9, 12)
        val emptyReport = engine.analyzeMonth(1405, 9, day, emptyList(), emptyList(), categories, 0L, CurrencyUnit.TOMAN)

        val lunch = engine.parseTransactionOrQuery(
            userMessage = "دویست هزار تومن ناهار",
            todayEpochDay = day,
            defaultCurrency = CurrencyUnit.TOMAN,
            categories = categories,
            report = emptyReport
        )?.actionPayload?.transaction
        assertNotNull(lunch)
        assertEquals("EXPENSE", lunch!!.type)
        assertEquals(2_000_000L, lunch.amountRial)

        val rent = engine.parseTransactionOrQuery(
            userMessage = "یک و نیم میلیون تومان اجاره دادم",
            todayEpochDay = day,
            defaultCurrency = CurrencyUnit.TOMAN,
            categories = categories,
            report = emptyReport
        )?.actionPayload?.transaction
        assertNotNull(rent)
        assertEquals("EXPENSE", rent!!.type)
        assertEquals(15_000_000L, rent.amountRial)

        val salary = engine.parseTransactionOrQuery(
            userMessage = "پانزده میلیون تومان حقوق",
            todayEpochDay = day,
            defaultCurrency = CurrencyUnit.TOMAN,
            categories = categories,
            report = emptyReport
        )?.actionPayload?.transaction
        assertNotNull(salary)
        assertEquals("INCOME", salary!!.type)
        assertEquals(150_000_000L, salary.amountRial)
    }

    @Test
    fun `natural single-task scheduling handles afternoon times and persian duration words`() {
        val engine = DeterministicLocalPlanningEngine()
        val today = 20000L
        val tomorrow = today + 1L

        val proposal = engine.parseAndBuildProposal(
            userMessage = "فردا ساعت ۵ عصر ورزش نیم ساعت",
            todayEpochDay = today,
            wakeUpMinute = 480,
            existingTasksForDay = { emptyList() },
            unfinishedPastTasks = emptyList(),
            categories = DatabaseSeeder.DEFAULT_TASK_CATEGORIES
        )
        assertNotNull(proposal)
        assertEquals(tomorrow, proposal!!.targetEpochDay)
        assertEquals(1, proposal.proposedTasks.size)
        assertEquals(17 * 60, proposal.proposedTasks[0].startMinuteOfDay)
        assertEquals(30, proposal.proposedTasks[0].durationMinutes)
    }
}
