package com.example.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ai.FinancialAnalysisReport
import com.example.core.ai.GoalProjection
import com.example.core.ai.LocalAiEngine
import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.BudgetEntity
import com.example.core.database.DebtReceivableEntity
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.FinanceRepository
import com.example.core.database.FinancialCategoryEntity
import com.example.core.database.FinancialType
import com.example.core.database.GoalsAndHabitsRepository
import com.example.core.database.IncomeTransactionEntity
import com.example.core.database.PaymentMethod
import com.example.core.database.PreferencesDataStore
import com.example.core.database.ReminderCategory
import com.example.core.database.ReminderEntity
import com.example.core.database.ReminderRepository
import com.example.core.database.SavingsGoalEntity
import com.example.core.reminders.ReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ReportPeriod(val labelFa: String) {
    MONTHLY("گزارش ماهانه"),
    YEARLY("گزارش سالانه")
}

sealed interface LedgerEntry {
    val id: Long
    val amountRial: Long
    val categoryId: Long
    val epochDay: Long
    val note: String
    val createdAtMillis: Long

    data class Income(val entity: IncomeTransactionEntity) : LedgerEntry {
        override val id: Long = entity.id
        override val amountRial: Long = entity.amountRial
        override val categoryId: Long = entity.categoryId
        override val epochDay: Long = entity.epochDay
        override val note: String = entity.description
        override val createdAtMillis: Long = entity.createdAtMillis
    }

    data class Expense(val entity: ExpenseTransactionEntity) : LedgerEntry {
        override val id: Long = entity.id
        override val amountRial: Long = entity.amountRial
        override val categoryId: Long = entity.categoryId
        override val epochDay: Long = entity.epochDay
        override val note: String = entity.notes
        override val createdAtMillis: Long = entity.createdAtMillis
    }
}

data class FinanceUiState(
    val selectedYear: Int = JalaliCalendar.epochDayToJalali(JalaliCalendar.todayEpochDay()).year,
    val selectedMonth: Int = JalaliCalendar.epochDayToJalali(JalaliCalendar.todayEpochDay()).month,
    val reportPeriod: ReportPeriod = ReportPeriod.MONTHLY,
    val currencyUnit: CurrencyUnit = CurrencyUnit.TOMAN,
    val categories: List<FinancialCategoryEntity> = emptyList(),
    val monthlyReport: FinancialAnalysisReport? = null,
    val yearlyIncomeRial: Long = 0L,
    val yearlyExpenseRial: Long = 0L,
    val ledgerEntries: List<LedgerEntry> = emptyList(),
    val debtsReceivables: List<DebtReceivableEntity> = emptyList(),
    val goalsWithProjections: List<Pair<SavingsGoalEntity, GoalProjection>> = emptyList(),
    val statusMessage: String? = null
)

class FinanceViewModel(
    private val financeRepository: FinanceRepository,
    private val goalsAndHabitsRepository: GoalsAndHabitsRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler,
    private val preferencesDataStore: PreferencesDataStore,
    private val localAiEngine: LocalAiEngine
) : ViewModel() {

    private val today = JalaliCalendar.todayEpochDay()
    private val todayJalali = JalaliCalendar.epochDayToJalali(today)

    private val selectedYearMonth = MutableStateFlow(todayJalali.year to todayJalali.month)
    private val reportPeriod = MutableStateFlow(ReportPeriod.MONTHLY)
    private val statusMessage = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val selectedMonthBudgetsFlow = selectedYearMonth.flatMapLatest { (y, m) ->
        financeRepository.observeMonthBudgets(y, m)
    }

    val uiState: StateFlow<FinanceUiState> = combine(
        selectedYearMonth,
        reportPeriod,
        financeRepository.observeCategories(),
        financeRepository.observeAllIncome(),
        financeRepository.observeAllExpenses(),
        selectedMonthBudgetsFlow,
        financeRepository.observeDebtsReceivables(),
        goalsAndHabitsRepository.observeGoals(),
        preferencesDataStore.prefsFlow,
        statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val ym = values[0] as Pair<Int, Int>
        val period = values[1] as ReportPeriod
        @Suppress("UNCHECKED_CAST")
        val categories = values[2] as List<FinancialCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val allIncomes = values[3] as List<IncomeTransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val allExpenses = values[4] as List<ExpenseTransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[5] as List<BudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val debts = values[6] as List<DebtReceivableEntity>
        @Suppress("UNCHECKED_CAST")
        val goals = values[7] as List<SavingsGoalEntity>
        val prefs = values[8] as com.example.core.database.UserSecurityAndAiPrefs
        val msg = values[9] as? String

        val currentToday = JalaliCalendar.todayEpochDay()
        val overallBudget = budgets.firstOrNull { it.categoryId == null }?.limitRial ?: 0L

        val report = localAiEngine.financialAnalysisEngine.analyzeMonth(
            jalaliYear = ym.first,
            jalaliMonth = ym.second,
            todayEpochDay = currentToday,
            incomes = allIncomes,
            expenses = allExpenses,
            categories = categories,
            overallMonthlyBudgetRial = overallBudget,
            currency = prefs.currencyUnit
        )

        val yearRange = JalaliCalendar.jalaliYearRangeEpochDays(ym.first)
        val monthRange = JalaliCalendar.jalaliMonthRangeEpochDays(ym.first, ym.second)
        val activeRange = if (period == ReportPeriod.MONTHLY) monthRange else yearRange

        val yearlyIncome = allIncomes.filter { it.epochDay in yearRange }.sumOf { it.amountRial }
        val yearlyExpense = allExpenses.filter { it.epochDay in yearRange }.sumOf { it.amountRial }

        val entries = (
            allIncomes.filter { it.epochDay in activeRange }.map { LedgerEntry.Income(it) } +
                allExpenses.filter { it.epochDay in activeRange }.map { LedgerEntry.Expense(it) }
            ).sortedWith(compareByDescending<LedgerEntry> { it.epochDay }.thenByDescending { it.createdAtMillis })

        val projections = localAiEngine.recommendationEngine.projectGoals(
            todayEpochDay = currentToday,
            goals = goals,
            monthlyNetSavingsRial = report.netSavingsRial
        ).associateBy { it.goalId }

        val pairedGoals = goals.map { goal ->
            val proj = projections[goal.id] ?: GoalProjection(goal.id, goal.title, 0, 0L, null, "نامشخص")
            goal to proj
        }

        FinanceUiState(
            selectedYear = ym.first,
            selectedMonth = ym.second,
            reportPeriod = period,
            currencyUnit = prefs.currencyUnit,
            categories = categories,
            monthlyReport = report,
            yearlyIncomeRial = yearlyIncome,
            yearlyExpenseRial = yearlyExpense,
            ledgerEntries = entries,
            debtsReceivables = debts,
            goalsWithProjections = pairedGoals,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FinanceUiState()
    )

    fun setReportPeriod(period: ReportPeriod) {
        reportPeriod.value = period
    }

    fun shiftMonth(delta: Int) {
        val (y, m) = selectedYearMonth.value
        var nm = m + delta
        var ny = y
        while (nm > 12) { nm -= 12; ny++ }
        while (nm < 1) { nm += 12; ny-- }
        selectedYearMonth.value = ny to nm
    }

    fun addIncome(displayAmount: Long, categoryId: Long, epochDay: Long, description: String) {
        if (displayAmount <= 0L) return
        viewModelScope.launch {
            val amountRial = PersianNumberFormatter.inputAmountToRial(displayAmount, uiState.value.currencyUnit)
            financeRepository.addIncome(
                IncomeTransactionEntity(
                    amountRial = amountRial,
                    categoryId = categoryId,
                    epochDay = epochDay,
                    description = description.trim()
                )
            )
            statusMessage.value = "درآمد با موفقیت ثبت شد."
        }
    }

    fun addExpense(
        displayAmount: Long,
        categoryId: Long,
        epochDay: Long,
        paymentMethod: PaymentMethod,
        notes: String
    ) {
        if (displayAmount <= 0L) return
        viewModelScope.launch {
            val amountRial = PersianNumberFormatter.inputAmountToRial(displayAmount, uiState.value.currencyUnit)
            financeRepository.addExpense(
                ExpenseTransactionEntity(
                    amountRial = amountRial,
                    categoryId = categoryId,
                    epochDay = epochDay,
                    paymentMethod = paymentMethod.name,
                    notes = notes.trim()
                )
            )
            statusMessage.value = "هزینه با موفقیت ثبت شد."
        }
    }

    fun deleteLedgerEntry(entry: LedgerEntry) {
        viewModelScope.launch {
            when (entry) {
                is LedgerEntry.Income -> financeRepository.deleteIncome(entry.entity)
                is LedgerEntry.Expense -> financeRepository.deleteExpense(entry.entity)
            }
            statusMessage.value = "تراکنش حذف شد."
        }
    }

    fun setMonthlyBudget(displayLimit: Long) {
        if (displayLimit < 0L) return
        viewModelScope.launch {
            val limitRial = PersianNumberFormatter.inputAmountToRial(displayLimit, uiState.value.currencyUnit)
            val ym = selectedYearMonth.value
            val existing = financeRepository.getOverallMonthBudgetSync(ym.first, ym.second)
            financeRepository.upsertBudget(
                BudgetEntity(
                    id = existing?.id ?: 0L,
                    jalaliYear = ym.first,
                    jalaliMonth = ym.second,
                    categoryId = null,
                    limitRial = limitRial
                )
            )
            statusMessage.value = "بودجه ماهانه به‌روزرسانی شد."
        }
    }

    fun addDebtReceivable(
        title: String,
        counterparty: String,
        type: String,
        totalDisplayAmount: Long,
        installmentCount: Int,
        dueEpochDay: Long,
        notes: String,
        createReminder: Boolean
    ) {
        if (totalDisplayAmount <= 0L || title.isBlank()) return
        viewModelScope.launch {
            val totalRial = PersianNumberFormatter.inputAmountToRial(totalDisplayAmount, uiState.value.currencyUnit)
            val id = financeRepository.saveDebtReceivable(
                DebtReceivableEntity(
                    title = title.trim(),
                    counterpartyName = counterparty.trim(),
                    type = type,
                    totalAmountRial = totalRial,
                    installmentCount = installmentCount.coerceAtLeast(1),
                    dueEpochDay = dueEpochDay,
                    notes = notes.trim()
                )
            )
            if (createReminder) {
                val reminder = ReminderEntity(
                    title = "سررسید مالی: ${title.trim()}",
                    message = "مبلغ کل: ${PersianNumberFormatter.formatMoney(totalRial, uiState.value.currencyUnit)}",
                    category = ReminderCategory.INSTALLMENT.name,
                    triggerEpochDay = dueEpochDay,
                    triggerMinuteOfDay = 540, // 09:00
                    linkedEntityId = id,
                    isEnabled = true
                )
                val rId = reminderRepository.save(reminder)
                reminderScheduler.scheduleReminder(reminder.copy(id = rId))
            }
            statusMessage.value = "رکورد مالی ثبت شد."
        }
    }

    fun payNextInstallmentOrSettle(item: DebtReceivableEntity) {
        viewModelScope.launch {
            val nextPaidInst = (item.paidInstallments + 1).coerceAtMost(item.installmentCount)
            val installmentStep = if (item.installmentCount > 1) {
                item.totalAmountRial / item.installmentCount.toLong()
            } else item.totalAmountRial
            val newPaidAmount = if (nextPaidInst >= item.installmentCount) {
                item.totalAmountRial
            } else {
                (item.paidAmountRial + installmentStep).coerceAtMost(item.totalAmountRial)
            }
            val settled = newPaidAmount >= item.totalAmountRial
            financeRepository.updateDebtReceivable(
                item.copy(
                    paidInstallments = nextPaidInst,
                    paidAmountRial = newPaidAmount,
                    isSettled = settled
                )
            )
            statusMessage.value = if (settled) "«${item.title}» به‌طور کامل تسویه شد." else "پرداخت قسط ثبت شد."
        }
    }

    fun deleteDebtReceivable(item: DebtReceivableEntity) {
        viewModelScope.launch {
            financeRepository.deleteDebtReceivable(item)
        }
    }

    fun addGoal(
        title: String,
        goalCategory: String,
        isMonetary: Boolean,
        targetDisplayValue: Long,
        currentDisplayValue: Long,
        deadlineEpochDay: Long,
        priorityLevel: Int
    ) {
        if (title.isBlank() || targetDisplayValue <= 0L) return
        viewModelScope.launch {
            val currency = uiState.value.currencyUnit
            val goal = if (isMonetary) {
                SavingsGoalEntity(
                    title = title.trim(),
                    goalCategory = goalCategory,
                    isMonetary = true,
                    targetAmountRial = PersianNumberFormatter.inputAmountToRial(targetDisplayValue, currency),
                    currentAmountRial = PersianNumberFormatter.inputAmountToRial(currentDisplayValue.coerceAtLeast(0L), currency),
                    deadlineEpochDay = deadlineEpochDay,
                    priorityLevel = priorityLevel
                )
            } else {
                SavingsGoalEntity(
                    title = title.trim(),
                    goalCategory = goalCategory,
                    isMonetary = false,
                    targetUnits = targetDisplayValue.toInt().coerceAtLeast(1),
                    currentUnits = currentDisplayValue.toInt().coerceAtLeast(0),
                    deadlineEpochDay = deadlineEpochDay,
                    priorityLevel = priorityLevel
                )
            }
            goalsAndHabitsRepository.saveGoal(goal)
            statusMessage.value = "هدف «${title.trim()}» ایجاد شد."
        }
    }

    fun addGoalProgress(goal: SavingsGoalEntity, deltaDisplayValue: Long) {
        if (deltaDisplayValue <= 0L) return
        viewModelScope.launch {
            val updated = if (goal.isMonetary) {
                val deltaRial = PersianNumberFormatter.inputAmountToRial(deltaDisplayValue, uiState.value.currencyUnit)
                goal.copy(currentAmountRial = (goal.currentAmountRial + deltaRial).coerceAtMost(goal.targetAmountRial))
            } else {
                goal.copy(currentUnits = (goal.currentUnits + deltaDisplayValue.toInt()).coerceAtMost(goal.targetUnits))
            }
            goalsAndHabitsRepository.updateGoal(updated)
            statusMessage.value = "پیشرفت هدف به‌روزرسانی شد."
        }
    }

    fun deleteGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch {
            goalsAndHabitsRepository.deleteGoal(goal)
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    class Factory(
        private val financeRepository: FinanceRepository,
        private val goalsAndHabitsRepository: GoalsAndHabitsRepository,
        private val reminderRepository: ReminderRepository,
        private val reminderScheduler: ReminderScheduler,
        private val preferencesDataStore: PreferencesDataStore,
        private val localAiEngine: LocalAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FinanceViewModel(
                financeRepository,
                goalsAndHabitsRepository,
                reminderRepository,
                reminderScheduler,
                preferencesDataStore,
                localAiEngine
            ) as T
        }
    }
}
