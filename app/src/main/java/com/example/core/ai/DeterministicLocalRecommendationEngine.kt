package com.example.core.ai

import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.HabitEntity
import com.example.core.database.HabitRecordEntity
import com.example.core.database.IncomeTransactionEntity
import com.example.core.database.SavingsGoalEntity
import com.example.core.database.TaskEntity

class DeterministicLocalRecommendationEngine : LocalRecommendationEngine {

    override fun projectGoals(
        todayEpochDay: Long,
        goals: List<SavingsGoalEntity>,
        monthlyNetSavingsRial: Long
    ): List<GoalProjection> {
        return goals.map { goal ->
            if (goal.isMonetary) {
                val target = goal.targetAmountRial.coerceAtLeast(1L)
                val progress = ((goal.currentAmountRial * 100L) / target).toInt().coerceIn(0, 100)
                val remaining = (target - goal.currentAmountRial).coerceAtLeast(0L)
                val estimatedDays = if (remaining == 0L) {
                    0
                } else if (monthlyNetSavingsRial > 0L) {
                    val dailySavings = (monthlyNetSavingsRial / 30L).coerceAtLeast(1L)
                    ((remaining + dailySavings - 1L) / dailySavings).toInt().coerceAtMost(36500)
                } else {
                    null
                }
                val dateFa = when {
                    remaining == 0L -> "تکمیل شده"
                    estimatedDays != null -> JalaliCalendar.epochDayToJalali(todayEpochDay + estimatedDays).formatLong()
                    else -> "نیازمند ثبت پس‌انداز ماهانه"
                }
                GoalProjection(
                    goalId = goal.id,
                    title = goal.title,
                    progressPercent = progress,
                    remainingRial = remaining,
                    estimatedDaysToComplete = estimatedDays,
                    estimatedCompletionDateFa = dateFa
                )
            } else {
                val target = goal.targetUnits.coerceAtLeast(1)
                val progress = ((goal.currentUnits * 100) / target).coerceIn(0, 100)
                val daysElapsed = ((System.currentTimeMillis() - goal.createdAtMillis) / 86_400_000L).toInt().coerceAtLeast(1)
                val remainingUnits = (target - goal.currentUnits).coerceAtLeast(0)
                val estimatedDays = if (remainingUnits == 0) {
                    0
                } else if (goal.currentUnits > 0) {
                    ((remainingUnits.toLong() * daysElapsed.toLong()) / goal.currentUnits.toLong()).toInt().coerceAtLeast(1)
                } else null
                val dateFa = when {
                    remainingUnits == 0 -> "تکمیل شده"
                    estimatedDays != null -> JalaliCalendar.epochDayToJalali(todayEpochDay + estimatedDays).formatLong()
                    else -> "شروع پیشرفت ثبت نشده"
                }
                GoalProjection(
                    goalId = goal.id,
                    title = goal.title,
                    progressPercent = progress,
                    remainingRial = 0L,
                    estimatedDaysToComplete = estimatedDays,
                    estimatedCompletionDateFa = dateFa
                )
            }
        }
    }

    override fun generateRecommendations(
        todayEpochDay: Long,
        tasks: List<TaskEntity>,
        goals: List<SavingsGoalEntity>,
        habits: List<HabitEntity>,
        habitRecords: List<HabitRecordEntity>,
        financialReport: FinancialAnalysisReport,
        currency: CurrencyUnit
    ): List<RecommendationItem> {
        val items = mutableListOf<RecommendationItem>()

        // 1. Overdue unfinished tasks
        val overdueTasks = tasks.filter { !it.isCompleted && it.dueEpochDay < todayEpochDay }
        if (overdueTasks.isNotEmpty()) {
            items.add(
                RecommendationItem(
                    id = "overdue_tasks",
                    title = "${PersianNumberFormatter.toPersianDigits(overdueTasks.size)} وظیفه عقب‌افتاده دارید",
                    detail = "می‌توانید از برنامه‌ریز هوشمند بخواهید این وظایف را در زمان‌های آزاد امروز یا فردا باززمان‌بندی کند.",
                    categoryTag = "برنامه‌ریزی"
                )
            )
        }

        // 2. Incomplete goals
        val incompleteGoals = goals.filter {
            if (it.isMonetary) it.currentAmountRial < it.targetAmountRial else it.currentUnits < it.targetUnits
        }
        if (incompleteGoals.isNotEmpty()) {
            val topGoal = incompleteGoals.maxByOrNull { it.priorityLevel }!!
            val pct = if (topGoal.isMonetary && topGoal.targetAmountRial > 0) {
                ((topGoal.currentAmountRial * 100L) / topGoal.targetAmountRial).toInt()
            } else if (!topGoal.isMonetary && topGoal.targetUnits > 0) {
                (topGoal.currentUnits * 100) / topGoal.targetUnits
            } else 0
            items.add(
                RecommendationItem(
                    id = "incomplete_goal_${topGoal.id}",
                    title = "پیگیری هدف «${topGoal.title}»",
                    detail = "پیشرفت فعلی: ${PersianNumberFormatter.formatPercent(pct)}. ثبت پیشرفت منظم هفتگی زمان دستیابی به این هدف را دقیق‌تر می‌کند.",
                    categoryTag = "اهداف"
                )
            )
        }

        // 3. Habit consistency
        if (habits.isNotEmpty()) {
            val todayDoneIds = habitRecords.filter { it.epochDay == todayEpochDay }.map { it.habitId }.toSet()
            val pendingToday = habits.filter { it.id !in todayDoneIds }
            if (pendingToday.isNotEmpty()) {
                items.add(
                    RecommendationItem(
                        id = "habits_today",
                        title = "${PersianNumberFormatter.toPersianDigits(pendingToday.size)} عادت امروز هنوز ثبت نشده",
                        detail = "تکمیل «${pendingToday.first().title}» زنجیره استمرار هفتگی شما را حفظ می‌کند.",
                        categoryTag = "عادت‌ها"
                    )
                )
            }
        }

        // 4. Financial insight
        financialReport.suggestionsFa.firstOrNull()?.let { finTip ->
            items.add(
                RecommendationItem(
                    id = "finance_insight",
                    title = "تحلیل بودجه و مخارج ماه",
                    detail = finTip,
                    categoryTag = "امور مالی"
                )
            )
        }

        if (items.isEmpty()) {
            items.add(
                RecommendationItem(
                    id = "getting_started",
                    title = "آماده برنامه‌ریزی هوشمند",
                    detail = "وظایف روز، درآمد یا هزینه و اهداف خود را ثبت کنید تا توصیه‌های دقیق محلی بر اساس داده‌های واقعی شما نمایش داده شوند.",
                    categoryTag = "شروع"
                )
            )
        }

        return items
    }

    override fun generateWeeklySummary(
        todayEpochDay: Long,
        tasks: List<TaskEntity>,
        incomes: List<IncomeTransactionEntity>,
        expenses: List<ExpenseTransactionEntity>,
        habitRecords: List<HabitRecordEntity>,
        currency: CurrencyUnit
    ): WeeklySummaryReport {
        val weekStart = todayEpochDay - 6L
        val weekTasks = tasks.filter { it.dueEpochDay in weekStart..todayEpochDay }
        val completed = weekTasks.count { it.isCompleted }
        val weeklyIncome = incomes.filter { it.epochDay in weekStart..todayEpochDay }.sumOf { it.amountRial }
        val weeklyExpense = expenses.filter { it.epochDay in weekStart..todayEpochDay }.sumOf { it.amountRial }
        val habitCheckIns = habitRecords.count { it.epochDay in weekStart..todayEpochDay }

        val text = buildString {
            append("گزارش ۷ روز گذشته شما:\n")
            append("• وظایف تکمیل‌شده: ${PersianNumberFormatter.toPersianDigits(completed)} از ${PersianNumberFormatter.toPersianDigits(weekTasks.size)}\n")
            append("• ثبت عادت‌های روزانه: ${PersianNumberFormatter.toPersianDigits(habitCheckIns)} بار\n")
            append("• درآمد هفته: ${PersianNumberFormatter.formatMoney(weeklyIncome, currency)}\n")
            append("• هزینه هفته: ${PersianNumberFormatter.formatMoney(weeklyExpense, currency)}")
        }

        return WeeklySummaryReport(
            completedTasksCount = completed,
            totalTasksCount = weekTasks.size,
            habitCheckInsCount = habitCheckIns,
            weeklyIncomeRial = weeklyIncome,
            weeklyExpenseRial = weeklyExpense,
            summaryTextFa = text
        )
    }
}
