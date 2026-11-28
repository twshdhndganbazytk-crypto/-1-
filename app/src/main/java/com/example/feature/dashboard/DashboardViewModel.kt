package com.example.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ai.GoalProjection
import com.example.core.ai.LocalAiEngine
import com.example.core.ai.RecommendationItem
import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.database.FinanceRepository
import com.example.core.database.GoalsAndHabitsRepository
import com.example.core.database.PlannerRepository
import com.example.core.database.PreferencesDataStore
import com.example.core.database.ProfileSettingsRepository
import com.example.core.database.ReminderEntity
import com.example.core.database.ReminderRepository
import com.example.core.database.SavingsGoalEntity
import com.example.core.database.TaskEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val userName: String = "کاربر گرامی",
    val persianDateFull: String = "",
    val gregorianDateCompact: String = "",
    val greetingFa: String = "خوش آمدید",
    val todayTasks: List<TaskEntity> = emptyList(),
    val dailyProgressPercent: Int = 0,
    val upcomingReminders: List<ReminderEntity> = emptyList(),
    val todayIncomeRial: Long = 0L,
    val todayExpenseRial: Long = 0L,
    val remainingDailyBudgetRial: Long = 0L,
    val activeGoal: SavingsGoalEntity? = null,
    val activeGoalProjection: GoalProjection? = null,
    val recommendations: List<RecommendationItem> = emptyList(),
    val currencyUnit: CurrencyUnit = CurrencyUnit.TOMAN
)

class DashboardViewModel(
    private val plannerRepository: PlannerRepository,
    financeRepository: FinanceRepository,
    goalsAndHabitsRepository: GoalsAndHabitsRepository,
    reminderRepository: ReminderRepository,
    profileSettingsRepository: ProfileSettingsRepository,
    preferencesDataStore: PreferencesDataStore,
    private val localAiEngine: LocalAiEngine
) : ViewModel() {

    private val todayEpochDay: Long get() = JalaliCalendar.todayEpochDay()

    val uiState: StateFlow<DashboardUiState> = combine(
        profileSettingsRepository.observeProfile(),
        plannerRepository.observeAllTasks(),
        financeRepository.observeAllIncome(),
        financeRepository.observeAllExpenses(),
        financeRepository.observeCategories(),
        financeRepository.observeMonthBudgets(
            JalaliCalendar.epochDayToJalali(todayEpochDay).year,
            JalaliCalendar.epochDayToJalali(todayEpochDay).month
        ),
        goalsAndHabitsRepository.observeGoals(),
        goalsAndHabitsRepository.observeActiveHabits(),
        goalsAndHabitsRepository.observeAllHabitRecords(),
        reminderRepository.observeAll(),
        preferencesDataStore.prefsFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profile = values[0] as? com.example.core.database.UserProfileEntity
        @Suppress("UNCHECKED_CAST")
        val allTasks = values[1] as List<TaskEntity>
        @Suppress("UNCHECKED_CAST")
        val allIncomes = values[2] as List<com.example.core.database.IncomeTransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val allExpenses = values[3] as List<com.example.core.database.ExpenseTransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val finCats = values[4] as List<com.example.core.database.FinancialCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[5] as List<com.example.core.database.BudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val goals = values[6] as List<SavingsGoalEntity>
        @Suppress("UNCHECKED_CAST")
        val habits = values[7] as List<com.example.core.database.HabitEntity>
        @Suppress("UNCHECKED_CAST")
        val habitRecords = values[8] as List<com.example.core.database.HabitRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val reminders = values[9] as List<ReminderEntity>
        val prefs = values[10] as com.example.core.database.UserSecurityAndAiPrefs

        val today = JalaliCalendar.todayEpochDay()
        val todayJalali = JalaliCalendar.epochDayToJalali(today)
        val minuteNow = JalaliCalendar.currentMinuteOfDay()
        val hour = minuteNow / 60
        val greeting = when (hour) {
            in 4..11 -> "صبح بخیر"
            in 12..15 -> "ظهر بخیر"
            in 16..19 -> "عصر بخیر"
            else -> "شب بخیر"
        }

        val todayTasks = allTasks.filter { it.dueEpochDay == today }
            .sortedWith(compareBy<TaskEntity> { it.isCompleted }.thenByDescending { it.priorityLevel }.thenBy { it.startMinuteOfDay })
        val progress = if (todayTasks.isEmpty()) 0 else (todayTasks.count { it.isCompleted } * 100) / todayTasks.size

        val todayIncome = allIncomes.filter { it.epochDay == today }.sumOf { it.amountRial }
        val todayExpense = allExpenses.filter { it.epochDay == today }.sumOf { it.amountRial }
        val overallBudget = budgets.firstOrNull { it.categoryId == null }?.limitRial ?: 0L

        val finReport = localAiEngine.financialAnalysisEngine.analyzeMonth(
            jalaliYear = todayJalali.year,
            jalaliMonth = todayJalali.month,
            todayEpochDay = today,
            incomes = allIncomes,
            expenses = allExpenses,
            categories = finCats,
            overallMonthlyBudgetRial = overallBudget,
            currency = prefs.currencyUnit
        )

        val upcomingReminders = reminders
            .filter { it.isEnabled && it.triggerEpochDay >= today }
            .sortedWith(compareBy<ReminderEntity> { it.triggerEpochDay }.thenBy { it.triggerMinuteOfDay })
            .take(3)

        val activeGoal = goals.firstOrNull {
            if (it.isMonetary) it.currentAmountRial < it.targetAmountRial else it.currentUnits < it.targetUnits
        } ?: goals.firstOrNull()

        val projections = localAiEngine.recommendationEngine.projectGoals(
            todayEpochDay = today,
            goals = if (activeGoal != null) listOf(activeGoal) else emptyList(),
            monthlyNetSavingsRial = finReport.netSavingsRial
        )

        val recs = localAiEngine.recommendationEngine.generateRecommendations(
            todayEpochDay = today,
            tasks = allTasks,
            goals = goals,
            habits = habits,
            habitRecords = habitRecords,
            financialReport = finReport,
            currency = prefs.currencyUnit
        )

        DashboardUiState(
            userName = profile?.displayName?.ifBlank { "کاربر گرامی" } ?: "کاربر گرامی",
            persianDateFull = JalaliCalendar.formatFullPersianDate(today),
            gregorianDateCompact = JalaliCalendar.formatGregorianCompact(today),
            greetingFa = greeting,
            todayTasks = todayTasks,
            dailyProgressPercent = progress,
            upcomingReminders = upcomingReminders,
            todayIncomeRial = todayIncome,
            todayExpenseRial = todayExpense,
            remainingDailyBudgetRial = finReport.remainingDailyBudgetRial,
            activeGoal = activeGoal,
            activeGoalProjection = projections.firstOrNull(),
            recommendations = recs,
            currencyUnit = prefs.currencyUnit
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState(
            persianDateFull = JalaliCalendar.formatFullPersianDate(JalaliCalendar.todayEpochDay()),
            gregorianDateCompact = JalaliCalendar.formatGregorianCompact(JalaliCalendar.todayEpochDay())
        )
    )

    fun toggleTaskCompletion(task: TaskEntity) {
        viewModelScope.launch {
            plannerRepository.toggleTaskCompleted(task.id, !task.isCompleted)
        }
    }

    class Factory(
        private val plannerRepository: PlannerRepository,
        private val financeRepository: FinanceRepository,
        private val goalsAndHabitsRepository: GoalsAndHabitsRepository,
        private val reminderRepository: ReminderRepository,
        private val profileSettingsRepository: ProfileSettingsRepository,
        private val preferencesDataStore: PreferencesDataStore,
        private val localAiEngine: LocalAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(
                plannerRepository,
                financeRepository,
                goalsAndHabitsRepository,
                reminderRepository,
                profileSettingsRepository,
                preferencesDataStore,
                localAiEngine
            ) as T
        }
    }
}
