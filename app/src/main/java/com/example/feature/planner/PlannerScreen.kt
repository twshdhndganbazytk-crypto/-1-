package com.example.feature.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ai.ScheduleConflict
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.RecurrenceType
import com.example.core.database.TaskCategoryEntity
import com.example.core.database.TaskEntity
import com.example.core.database.TaskPriority
import com.example.core.design.DeepNavy
import com.example.core.design.EmptyStateCard
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.SectionHeader
import com.example.core.design.TurquoiseAccent
import com.example.core.design.WarningAmber
import com.example.core.design.ZendegiCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(
    state: PlannerUiState,
    initialSubTab: Int = 0,
    viewModel: PlannerViewModel,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 2)) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (selectedSubTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingTask = null
                        showTaskDialog = true
                    },
                    containerColor = TurquoiseAccent,
                    contentColor = DeepNavy,
                    modifier = Modifier.testTag("planner_add_task_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "افزودن وظیفه")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) {
                SecondaryTabRow(
                    selectedTabIndex = selectedSubTab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = selectedSubTab == 0,
                        onClick = { selectedSubTab = 0 },
                        text = { Text("برنامه‌ریز روزانه") },
                        modifier = Modifier.testTag("planner_tab_daily")
                    )
                    Tab(
                        selected = selectedSubTab == 1,
                        onClick = { selectedSubTab = 1 },
                        text = { Text("تقویم و یادآورها") },
                        modifier = Modifier.testTag("planner_tab_calendar")
                    )
                    Tab(
                        selected = selectedSubTab == 2,
                        onClick = { selectedSubTab = 2 },
                        text = { Text("عادت‌ها") },
                        modifier = Modifier.testTag("planner_tab_habits")
                    )
                }

                when (selectedSubTab) {
                    0 -> DailyPlannerContent(
                        state = state,
                        viewModel = viewModel,
                        onEditTask = {
                            editingTask = it
                            showTaskDialog = true
                        },
                        onAddTask = {
                            editingTask = null
                            showTaskDialog = true
                        }
                    )
                    1 -> CalendarRemindersSection(
                        state = state,
                        viewModel = viewModel
                    )
                    2 -> HabitsSection(
                        state = state,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    if (showTaskDialog) {
        TaskEditorDialog(
            initialTask = editingTask,
            defaultEpochDay = state.selectedEpochDay,
            categories = state.categories,
            checkConflicts = { day, start, dur, ignoreId ->
                viewModel.checkTaskConflicts(day, start, dur, ignoreId)
            },
            suggestFreeSlot = { day, dur ->
                viewModel.suggestFreeSlot(day, dur)
            },
            onDismiss = { showTaskDialog = false },
            onConfirm = { task, createReminder ->
                viewModel.saveTask(task, createReminder)
                showTaskDialog = false
            }
        )
    }
}

@Composable
private fun DailyPlannerContent(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEditTask: (TaskEntity) -> Unit,
    onAddTask: () -> Unit
) {
    var aiPromptText by remember { mutableStateOf("") }
    var showSmartPlanDialog by remember { mutableStateOf(false) }
    val today = JalaliCalendar.todayEpochDay()
    val unfinished = state.tasksForSelectedDay.filter { !it.isCompleted }
    val completed = state.tasksForSelectedDay.filter { it.isCompleted }
    val catMap = state.categories.associateBy { it.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Date Selector Strip + Quick Smart Planner Button
        item {
            ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { viewModel.selectDay(state.selectedEpochDay - 1L) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "روز قبل")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = JalaliCalendar.formatFullPersianDate(state.selectedEpochDay),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (state.selectedEpochDay) {
                                today -> "امروز"
                                today + 1L -> "فردا"
                                today - 1L -> "دیروز"
                                else -> JalaliCalendar.formatGregorianCompact(state.selectedEpochDay)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TurquoiseAccent
                        )
                    }
                    IconButton(onClick = { viewModel.selectDay(state.selectedEpochDay + 1L) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "روز بعد")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.selectedEpochDay == today,
                            onClick = { viewModel.selectDay(today) },
                            label = { Text("امروز") }
                        )
                        FilterChip(
                            selected = state.selectedEpochDay == today + 1L,
                            onClick = { viewModel.selectDay(today + 1L) },
                            label = { Text("فردا") }
                        )
                    }
                    AssistChip(
                        onClick = { showSmartPlanDialog = true },
                        leadingIcon = {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = TurquoiseAccent, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("چینش هوشمند", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("planner_open_smart_dialog")
                    )
                }
            }
        }

        // 2. Proposal Approval Preview Card (only visible when generated)
        item {
            AnimatedVisibility(visible = state.pendingProposal != null) {
                state.pendingProposal?.let { proposal ->
                    ZendegiCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = "پیش‌نمایش برنامه پیشنهادی",
                            style = MaterialTheme.typography.titleMedium,
                            color = TurquoiseAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(proposal.summaryFa, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.approvePendingProposal()
                                    aiPromptText = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = IncomeEmerald, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("planner_approve_proposal_button")
                            ) {
                                Text("تأیید و ثبت برنامه")
                            }
                            OutlinedButton(
                                onClick = { viewModel.dismissPendingProposal() },
                                modifier = Modifier.testTag("planner_dismiss_proposal_button")
                            ) {
                                Text("انصراف")
                            }
                        }
                    }
                }
            }
        }

        // 3. Unfinished Tasks
        item {
            SectionHeader(
                title = "کارهای در حال انجام (${PersianNumberFormatter.toPersianDigits(unfinished.size)})"
            )
        }
        if (unfinished.isEmpty() && completed.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CalendarMonth,
                    title = "برنامه این روز خالی است",
                    subtitle = "با دکمه + کار جدید بسازید یا از «چینش هوشمند» استفاده کنید.",
                    actionLabel = "افزودن کار",
                    onAction = onAddTask
                )
            }
        } else {
            items(unfinished, key = { "task_u_${it.id}" }) { task ->
                TaskRowCard(
                    task = task,
                    category = catMap[task.categoryId],
                    onToggle = { viewModel.toggleTaskCompleted(task) },
                    onEdit = { onEditTask(task) },
                    onDelete = { viewModel.deleteTask(task) }
                )
            }
        }

        // Completed Tasks
        if (completed.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "تکمیل‌شده (${PersianNumberFormatter.toPersianDigits(completed.size)})"
                )
            }
            items(completed, key = { "task_c_${it.id}" }) { task ->
                TaskRowCard(
                    task = task,
                    category = catMap[task.categoryId],
                    onToggle = { viewModel.toggleTaskCompleted(task) },
                    onEdit = { onEditTask(task) },
                    onDelete = { viewModel.deleteTask(task) }
                )
            }
        }
    }

    if (showSmartPlanDialog) {
        AlertDialog(
            onDismissRequest = { showSmartPlanDialog = false },
            title = { Text("چینش هوشمند برنامه") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "برنامه خود را به فارسی بنویسید؛ پیش‌نمایش بدون تداخل ساخته می‌شود و فقط با تأیید شما ثبت می‌گردد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = aiPromptText,
                        onValueChange = { aiPromptText = it },
                        placeholder = {
                            Text(
                                "مثلاً: فردا ساعت ۱۰ جلسه دارم یا ۴ ساعت کار و ۲ ساعت مطالعه",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planner_ai_prompt_input")
                    )
                    AssistChip(
                        onClick = {
                            aiPromptText = "برای فردا برنامه‌ریزی کن. ساعت ۸ بیدار میشوم، ۴ ساعت کار دارم و ۲ ساعت مطالعه میخواهم."
                        },
                        label = { Text("درج مثال آماده", style = MaterialTheme.typography.labelSmall) }
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.generateSmartDaySuggestion()
                            showSmartPlanDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planner_auto_suggest_button")
                    ) {
                        Text("پیشنهاد خودکار بر اساس کارهای عقب‌افتاده")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (aiPromptText.isNotBlank()) {
                            viewModel.generateProposalFromPrompt(aiPromptText)
                            showSmartPlanDialog = false
                        }
                    },
                    enabled = aiPromptText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                    modifier = Modifier.testTag("planner_ai_build_button")
                ) {
                    Text("ساخت پیش‌نمایش")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSmartPlanDialog = false }) { Text("بستن") }
            }
        )
    }
}

@Composable
private fun TaskRowCard(
    task: TaskEntity,
    category: TaskCategoryEntity?,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val priority = TaskPriority.entries.find { it.level == task.priorityLevel } ?: TaskPriority.NORMAL
    val priorityColor = when (priority) {
        TaskPriority.URGENT -> ExpenseCoral
        TaskPriority.HIGH -> GoldAccent
        TaskPriority.NORMAL -> TurquoiseAccent
        TaskPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    ZendegiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.testTag("toggle_task_${task.id}")
            ) {
                Icon(
                    imageVector = if (task.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = "تغییر وضعیت انجام",
                    tint = if (task.isCompleted) IncomeEmerald else priorityColor
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = priorityColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = priority.labelFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = priorityColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${PersianNumberFormatter.formatTime(task.startMinuteOfDay)} • ${PersianNumberFormatter.formatDurationMinutes(task.durationMinutes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (category != null) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = TurquoiseAccent
                        )
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "ویرایش وظیفه", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "حذف وظیفه", tint = ExpenseCoral)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskEditorDialog(
    initialTask: TaskEntity?,
    defaultEpochDay: Long,
    categories: List<TaskCategoryEntity>,
    checkConflicts: (Long, Int, Int, Long) -> List<ScheduleConflict>,
    suggestFreeSlot: (Long, Int) -> Int,
    onDismiss: () -> Unit,
    onConfirm: (TaskEntity, Boolean) -> Unit
) {
    var title by remember { mutableStateOf(initialTask?.title ?: "") }
    var description by remember { mutableStateOf(initialTask?.description ?: "") }
    var epochDay by remember { mutableStateOf(initialTask?.dueEpochDay ?: defaultEpochDay) }
    var startHour by remember { mutableIntStateOf((initialTask?.startMinuteOfDay ?: 540) / 60) }
    var startMin by remember { mutableIntStateOf((initialTask?.startMinuteOfDay ?: 540) % 60) }
    var durationMinutes by remember { mutableIntStateOf(initialTask?.durationMinutes ?: 60) }
    var priorityLevel by remember { mutableIntStateOf(initialTask?.priorityLevel ?: TaskPriority.NORMAL.level) }
    var selectedCatId by remember { mutableStateOf(initialTask?.categoryId ?: categories.firstOrNull()?.id) }
    var recurrence by remember {
        mutableStateOf(
            RecurrenceType.entries.find { it.name == initialTask?.recurrence } ?: RecurrenceType.NONE
        )
    }
    var createReminder by remember { mutableStateOf(initialTask == null) }

    val startMinuteOfDay = (startHour.coerceIn(0, 23) * 60) + startMin.coerceIn(0, 59)
    val conflicts = remember(epochDay, startMinuteOfDay, durationMinutes) {
        checkConflicts(epochDay, startMinuteOfDay, durationMinutes, initialTask?.id ?: -1L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTask == null) "افزودن وظیفه جدید" else "ویرایش وظیفه") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان وظیفه") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_dialog_title")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("توضیحات (اختیاری)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = JalaliCalendar.epochDayToJalali(epochDay).formatLong(),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row {
                        TextButton(onClick = { epochDay -= 1L }) { Text("روز قبل") }
                        TextButton(onClick = { epochDay += 1L }) { Text("روز بعد") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = TurquoiseAccent)
                    Text("شروع:", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { startHour = (startHour + 1) % 24 }) {
                        Text("${PersianNumberFormatter.toPersianDigits(startHour)}:۰۰")
                    }
                    Text("مدت:", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = {
                        durationMinutes = when (durationMinutes) {
                            30 -> 60
                            60 -> 90
                            90 -> 120
                            120 -> 180
                            else -> 30
                        }
                    }) {
                        Text(PersianNumberFormatter.formatDurationMinutes(durationMinutes))
                    }
                }

                if (conflicts.isNotEmpty()) {
                    Surface(
                        color = WarningAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "تداخل زمانی با «${conflicts.first().existingTask.title}»",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WarningAmber
                                )
                            }
                            TextButton(
                                onClick = {
                                    val free = suggestFreeSlot(epochDay, durationMinutes)
                                    startHour = free / 60
                                    startMin = free % 60
                                }
                            ) {
                                Text("انتقال به اولین زمان آزاد (${PersianNumberFormatter.formatTime(suggestFreeSlot(epochDay, durationMinutes))})")
                            }
                        }
                    }
                }

                Text("اولویت", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priorityLevel == p.level,
                            onClick = { priorityLevel = p.level },
                            label = { Text(p.labelFa, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (categories.isNotEmpty()) {
                    Text("دسته‌بندی", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.id,
                                onClick = { selectedCatId = cat.id },
                                label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Text("تکرار", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecurrenceType.entries.forEach { rec ->
                        FilterChip(
                            selected = recurrence == rec,
                            onClick = { recurrence = rec },
                            label = { Text(rec.labelFa, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (initialTask == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = createReminder, onCheckedChange = { createReminder = it })
                        Text("تنظیم یادآور محلی برای زمان شروع", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onConfirm(
                            TaskEntity(
                                id = initialTask?.id ?: 0L,
                                title = title.trim(),
                                description = description.trim(),
                                dueEpochDay = epochDay,
                                startMinuteOfDay = startMinuteOfDay,
                                durationMinutes = durationMinutes,
                                priorityLevel = priorityLevel,
                                categoryId = selectedCatId,
                                recurrence = recurrence.name,
                                isCompleted = initialTask?.isCompleted ?: false
                            ),
                            createReminder
                        )
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("task_dialog_save")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
