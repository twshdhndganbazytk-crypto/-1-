package com.example.feature.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ai.LocalAiEngine
import com.example.core.ai.ScheduleConflict
import com.example.core.ai.ScheduleProposal
import com.example.core.common.JalaliCalendar
import com.example.core.database.GoalsAndHabitsRepository
import com.example.core.database.HabitEntity
import com.example.core.database.HabitRecordEntity
import com.example.core.database.PlannerRepository
import com.example.core.database.RecurrenceType
import com.example.core.database.ReminderCategory
import com.example.core.database.ReminderEntity
import com.example.core.database.ReminderRepository
import com.example.core.database.TaskCategoryEntity
import com.example.core.database.TaskEntity
import com.example.core.reminders.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HabitWithStats(
    val habit: HabitEntity,
    val completedToday: Boolean,
    val currentStreakDays: Int,
    val weeklyCount: Int,
    val monthlyPercent: Int,
    val last7DaysStatus: List<Boolean>
)

data class PlannerUiState(
    val selectedEpochDay: Long = JalaliCalendar.todayEpochDay(),
    val calendarJalaliYear: Int = JalaliCalendar.epochDayToJalali(JalaliCalendar.todayEpochDay()).year,
    val calendarJalaliMonth: Int = JalaliCalendar.epochDayToJalali(JalaliCalendar.todayEpochDay()).month,
    val allTasks: List<TaskEntity> = emptyList(),
    val tasksForSelectedDay: List<TaskEntity> = emptyList(),
    val categories: List<TaskCategoryEntity> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val habitsWithStats: List<HabitWithStats> = emptyList(),
    val pendingProposal: ScheduleProposal? = null,
    val statusMessage: String? = null
)

class PlannerViewModel(
    private val plannerRepository: PlannerRepository,
    private val reminderRepository: ReminderRepository,
    private val goalsAndHabitsRepository: GoalsAndHabitsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val localAiEngine: LocalAiEngine
) : ViewModel() {

    private val today = JalaliCalendar.todayEpochDay()
    private val todayJalali = JalaliCalendar.epochDayToJalali(today)

    private val selectedEpochDay = MutableStateFlow(today)
    private val calendarYearMonth = MutableStateFlow(todayJalali.year to todayJalali.month)
    private val pendingProposal = MutableStateFlow<ScheduleProposal?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PlannerUiState> = combine(
        selectedEpochDay,
        calendarYearMonth,
        plannerRepository.observeAllTasks(),
        plannerRepository.observeTaskCategories(),
        reminderRepository.observeAll(),
        goalsAndHabitsRepository.observeActiveHabits(),
        goalsAndHabitsRepository.observeAllHabitRecords(),
        pendingProposal,
        statusMessage
    ) { values ->
        val selDay = values[0] as Long
        @Suppress("UNCHECKED_CAST")
        val ym = values[1] as Pair<Int, Int>
        @Suppress("UNCHECKED_CAST")
        val tasks = values[2] as List<TaskEntity>
        @Suppress("UNCHECKED_CAST")
        val cats = values[3] as List<TaskCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val reminders = values[4] as List<ReminderEntity>
        @Suppress("UNCHECKED_CAST")
        val habits = values[5] as List<HabitEntity>
        @Suppress("UNCHECKED_CAST")
        val habitRecords = values[6] as List<HabitRecordEntity>
        val proposal = values[7] as? ScheduleProposal
        val msg = values[8] as? String

        val currentToday = JalaliCalendar.todayEpochDay()
        val dayTasks = tasks.filter { it.dueEpochDay == selDay }
            .sortedWith(compareBy<TaskEntity> { it.isCompleted }.thenByDescending { it.priorityLevel }.thenBy { it.startMinuteOfDay })

        val habitStats = habits.map { habit ->
            val recordsSet = habitRecords.filter { it.habitId == habit.id }.map { it.epochDay }.toSet()
            val completedToday = currentToday in recordsSet
            var streak = 0
            var cursor = if (completedToday) currentToday else currentToday - 1L
            while (cursor in recordsSet) {
                streak++
                cursor--
            }
            val last7 = (6 downTo 0).map { offset -> (currentToday - offset) in recordsSet }
            val monthCount = (0 until 30).count { offset -> (currentToday - offset) in recordsSet }
            HabitWithStats(
                habit = habit,
                completedToday = completedToday,
                currentStreakDays = streak,
                weeklyCount = last7.count { it },
                monthlyPercent = (monthCount * 100) / 30,
                last7DaysStatus = last7
            )
        }

        PlannerUiState(
            selectedEpochDay = selDay,
            calendarJalaliYear = ym.first,
            calendarJalaliMonth = ym.second,
            allTasks = tasks,
            tasksForSelectedDay = dayTasks,
            categories = cats,
            reminders = reminders,
            habitsWithStats = habitStats,
            pendingProposal = proposal,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlannerUiState()
    )

    fun selectDay(epochDay: Long) {
        selectedEpochDay.value = epochDay
        val j = JalaliCalendar.epochDayToJalali(epochDay)
        calendarYearMonth.value = j.year to j.month
    }

    fun shiftCalendarMonth(delta: Int) {
        val (y, m) = calendarYearMonth.value
        var nm = m + delta
        var ny = y
        while (nm > 12) {
            nm -= 12
            ny++
        }
        while (nm < 1) {
            nm += 12
            ny--
        }
        calendarYearMonth.value = ny to nm
    }

    fun checkTaskConflicts(
        day: Long,
        startMinute: Int,
        durationMinutes: Int,
        ignoreTaskId: Long = -1L
    ): List<ScheduleConflict> {
        val dayTasks = uiState.value.allTasks.filter { it.dueEpochDay == day }
        return localAiEngine.planningEngine.detectConflicts(startMinute, durationMinutes, dayTasks, ignoreTaskId)
    }

    fun suggestFreeSlot(day: Long, durationMinutes: Int): Int {
        val dayTasks = uiState.value.allTasks.filter { it.dueEpochDay == day }
        return localAiEngine.planningEngine.suggestSlotForTask(480, durationMinutes, dayTasks, 450)
    }

    fun saveTask(task: TaskEntity, createReminder: Boolean = false) {
        viewModelScope.launch {
            val savedId = plannerRepository.saveTask(task)
            if (createReminder) {
                val reminder = ReminderEntity(
                    title = task.title,
                    message = task.description.ifBlank { "زمان شروع وظیفه برنامه‌ریزی‌شده فرا رسیده است." },
                    category = ReminderCategory.TASK.name,
                    triggerEpochDay = task.dueEpochDay,
                    triggerMinuteOfDay = task.startMinuteOfDay,
                    recurrence = task.recurrence,
                    linkedEntityId = savedId,
                    isEnabled = true
                )
                val remId = reminderRepository.save(reminder)
                reminderScheduler.scheduleReminder(reminder.copy(id = remId))
            }
            statusMessage.value = "وظیفه «${task.title}» ذخیره شد."
        }
    }

    fun toggleTaskCompleted(task: TaskEntity) {
        viewModelScope.launch {
            val newState = !task.isCompleted
            plannerRepository.toggleTaskCompleted(task.id, newState)
            // Handle recurring task auto-next occurrence when completed
            if (newState && task.recurrence != RecurrenceType.NONE.name) {
                val nextDay = when (RecurrenceType.entries.find { it.name == task.recurrence }) {
                    RecurrenceType.DAILY -> task.dueEpochDay + 1L
                    RecurrenceType.WEEKLY -> task.dueEpochDay + 7L
                    RecurrenceType.MONTHLY -> {
                        val j = JalaliCalendar.epochDayToJalali(task.dueEpochDay)
                        val nm = if (j.month == 12) 1 else j.month + 1
                        val ny = if (j.month == 12) j.year + 1 else j.year
                        val nd = j.day.coerceAtMost(JalaliCalendar.jalaliMonthLength(ny, nm))
                        JalaliCalendar.jalaliToEpochDay(ny, nm, nd)
                    }
                    else -> null
                }
                if (nextDay != null) {
                    val exists = plannerRepository.getTasksForDaySync(nextDay).any { it.title == task.title }
                    if (!exists) {
                        plannerRepository.saveTask(
                            task.copy(id = 0L, dueEpochDay = nextDay, isCompleted = false, completedAtMillis = null)
                        )
                    }
                }
            }
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            plannerRepository.deleteTask(task)
            statusMessage.value = "وظیفه حذف شد."
        }
    }

    fun generateProposalFromPrompt(prompt: String) {
        viewModelScope.launch {
            val todayDay = JalaliCalendar.todayEpochDay()
            val allTasks = plannerRepository.getAllTasksSync()
            val unfinishedPast = plannerRepository.getUnfinishedPastTasksSync(todayDay)
            val cats = uiState.value.categories
            val proposal = localAiEngine.planningEngine.parseAndBuildProposal(
                userMessage = prompt,
                todayEpochDay = todayDay,
                wakeUpMinute = 480,
                existingTasksForDay = { day -> allTasks.filter { it.dueEpochDay == day } },
                unfinishedPastTasks = unfinishedPast,
                categories = cats
            )
            if (proposal != null) {
                pendingProposal.value = proposal
            } else {
                statusMessage.value = "دستور برنامه‌ریزی قابل تشخیص نبود؛ مثال: «برای فردا برنامه‌ریزی کن. ساعت ۸ بیدار میشوم، ۴ ساعت کار دارم و ۲ ساعت مطالعه میخواهم.»"
            }
        }
    }

    fun generateSmartDaySuggestion() {
        viewModelScope.launch {
            val targetDay = selectedEpochDay.value
            val todayDay = JalaliCalendar.todayEpochDay()
            val existing = plannerRepository.getTasksForDaySync(targetDay)
            val unfinishedPast = plannerRepository.getUnfinishedPastTasksSync(todayDay)
            val proposal = localAiEngine.planningEngine.buildAutoScheduleForDay(
                targetEpochDay = targetDay,
                wakeUpMinute = 480,
                availableMinutes = 360,
                existingTasks = existing,
                unfinishedPastTasks = unfinishedPast,
                categories = uiState.value.categories
            )
            pendingProposal.value = proposal
        }
    }

    fun approvePendingProposal() {
        val proposal = pendingProposal.value ?: return
        viewModelScope.launch {
            val entities = proposal.proposedTasks.map {
                TaskEntity(
                    title = it.title,
                    description = it.description,
                    dueEpochDay = it.dueEpochDay,
                    startMinuteOfDay = it.startMinuteOfDay,
                    durationMinutes = it.durationMinutes,
                    priorityLevel = it.priorityLevel,
                    categoryId = it.categoryId
                )
            }
            plannerRepository.saveTasksAtomic(entities)
            selectedEpochDay.value = proposal.targetEpochDay
            pendingProposal.value = null
            statusMessage.value = "${entities.size} وظیفه با تأیید شما در برنامه ثبت شد."
        }
    }

    fun dismissPendingProposal() {
        pendingProposal.value = null
    }

    fun saveReminder(reminder: ReminderEntity) {
        viewModelScope.launch {
            val id = reminderRepository.save(reminder)
            val saved = reminder.copy(id = id)
            reminderScheduler.scheduleReminder(saved)
            statusMessage.value = "یادآور «${reminder.title}» تنظیم شد."
        }
    }

    fun toggleReminderEnabled(reminder: ReminderEntity) {
        viewModelScope.launch {
            val updated = reminder.copy(isEnabled = !reminder.isEnabled)
            reminderRepository.update(updated)
            if (updated.isEnabled) reminderScheduler.scheduleReminder(updated)
            else reminderScheduler.cancelReminder(updated.id)
        }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch {
            reminderScheduler.cancelReminder(reminder.id)
            reminderRepository.delete(reminder)
        }
    }

    fun addHabit(title: String, targetPerWeek: Int, reminderMinute: Int?) {
        viewModelScope.launch {
            val habitId = goalsAndHabitsRepository.saveHabit(
                HabitEntity(
                    title = title.trim(),
                    targetPerWeek = targetPerWeek.coerceIn(1, 7),
                    reminderMinuteOfDay = reminderMinute
                )
            )
            if (reminderMinute != null) {
                val todayDay = JalaliCalendar.todayEpochDay()
                val startDay = if (reminderMinute <= JalaliCalendar.currentMinuteOfDay()) {
                    todayDay + 1L
                } else {
                    todayDay
                }
                val reminder = ReminderEntity(
                    title = "عادت روزانه: ${title.trim()}",
                    message = "یادآوری انجام عادت روزانه شما",
                    category = ReminderCategory.HABIT.name,
                    triggerEpochDay = startDay,
                    triggerMinuteOfDay = reminderMinute,
                    recurrence = RecurrenceType.DAILY.name,
                    linkedEntityId = habitId,
                    isEnabled = true
                )
                val rId = reminderRepository.save(reminder)
                reminderScheduler.scheduleReminder(reminder.copy(id = rId))
            }
            statusMessage.value = "عادت «${title.trim()}» اضافه شد."
        }
    }

    fun toggleHabitToday(habitId: Long) {
        viewModelScope.launch {
            goalsAndHabitsRepository.toggleHabitForDay(habitId, JalaliCalendar.todayEpochDay())
        }
    }

    fun deleteHabit(habit: HabitEntity) {
        viewModelScope.launch {
            goalsAndHabitsRepository.deleteHabit(habit)
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    class Factory(
        private val plannerRepository: PlannerRepository,
        private val reminderRepository: ReminderRepository,
        private val goalsAndHabitsRepository: GoalsAndHabitsRepository,
        private val reminderScheduler: ReminderScheduler,
        private val localAiEngine: LocalAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlannerViewModel(
                plannerRepository,
                reminderRepository,
                goalsAndHabitsRepository,
                reminderScheduler,
                localAiEngine
            ) as T
        }
    }
}
