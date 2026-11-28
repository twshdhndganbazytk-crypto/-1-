package com.example.feature.finance

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.DebtType
import com.example.core.database.SavingsGoalEntity
import com.example.core.database.TaskPriority
import com.example.core.design.DeepNavy
import com.example.core.design.EmptyStateCard
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.SectionHeader
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiCard

@Composable
fun DebtsReceivablesSection(
    state: FinanceUiState,
    viewModel: FinanceViewModel
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val totalDebt = state.debtsReceivables
        .filter { !it.isSettled && (it.type == DebtType.DEBT.name || it.type == DebtType.INSTALLMENT.name) }
        .sumOf { (it.totalAmountRial - it.paidAmountRial).coerceAtLeast(0L) }
    val totalReceivable = state.debtsReceivables
        .filter { !it.isSettled && it.type == DebtType.RECEIVABLE.name }
        .sumOf { (it.totalAmountRial - it.paidAmountRial).coerceAtLeast(0L) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ZendegiCard(modifier = Modifier.weight(1f)) {
                    Text("باقی‌مانده بدهی و اقساط", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = PersianNumberFormatter.formatMoney(totalDebt, state.currencyUnit),
                        style = MaterialTheme.typography.titleMedium,
                        color = ExpenseCoral,
                        fontWeight = FontWeight.Bold
                    )
                }
                ZendegiCard(modifier = Modifier.weight(1f)) {
                    Text("باقی‌مانده طلب‌ها", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = PersianNumberFormatter.formatMoney(totalReceivable, state.currencyUnit),
                        style = MaterialTheme.typography.titleMedium,
                        color = IncomeEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "اقساط، بدهی و طلب‌ها (${PersianNumberFormatter.toPersianDigits(state.debtsReceivables.size)})",
                actionLabel = "+ افزودن مورد",
                actionTag = "add_debt_button",
                onAction = { showAddDialog = true }
            )
        }

        if (state.debtsReceivables.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CreditScore,
                    title = "قسط یا بدهی ثبت نشده است",
                    subtitle = "اقساط ماهانه، بدهی‌ها و طلب‌های خود را با یادآور سررسید مدیریت کنید.",
                    actionLabel = "ثبت قسط یا بدهی",
                    onAction = { showAddDialog = true }
                )
            }
        } else {
            items(state.debtsReceivables, key = { "debt_${it.id}" }) { item ->
                val dType = DebtType.entries.find { it.name == item.type } ?: DebtType.DEBT
                val accent = when (dType) {
                    DebtType.RECEIVABLE -> IncomeEmerald
                    DebtType.INSTALLMENT -> GoldAccent
                    DebtType.DEBT -> ExpenseCoral
                }
                val pct = if (item.totalAmountRial > 0L) ((item.paidAmountRial * 100L) / item.totalAmountRial).toInt().coerceIn(0, 100) else 0

                ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(color = accent.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        dType.labelFa,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (item.isSettled) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = "تسویه‌شده", tint = IncomeEmerald)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            if (item.counterpartyName.isNotBlank()) {
                                Text("طرف حساب: ${item.counterpartyName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "سررسید: ${JalaliCalendar.epochDayToJalali(item.dueEpochDay).formatLong()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.deleteDebtReceivable(item) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "پرداخت‌شده: ${PersianNumberFormatter.formatMoney(item.paidAmountRial, state.currencyUnit)} از ${PersianNumberFormatter.formatMoney(item.totalAmountRial, state.currencyUnit)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (item.installmentCount > 1) {
                            Text(
                                text = "قسط ${PersianNumberFormatter.toPersianDigits(item.paidInstallments)}/${PersianNumberFormatter.toPersianDigits(item.installmentCount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TurquoiseAccent
                            )
                        }
                    }

                    if (!item.isSettled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.payNextInstallmentOrSettle(item) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (item.installmentCount > 1) "ثبت پرداخت یک قسط" else "ثبت تسویه کامل")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddDebtDialog(
            currencyUnit = state.currencyUnit,
            onDismiss = { showAddDialog = false },
            onSave = { title, counterparty, type, amount, installments, dueDay, notes, reminder ->
                viewModel.addDebtReceivable(title, counterparty, type, amount, installments, dueDay, notes, reminder)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalsSection(
    state: FinanceUiState,
    viewModel: FinanceViewModel
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var prefillTitle by remember { mutableStateOf("") }
    var progressTargetGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }

    val templates = listOf(
        "خرید خودرو",
        "خرید خانه",
        "خرید گوشی",
        "پس‌انداز اضطراری",
        "یادگیری مهارت جدید",
        "تکمیل دوره آموزشی",
        "ارتقای آمادگی جسمانی"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeader(
                    title = "اهداف و پس‌انداز",
                    actionLabel = "+ هدف جدید",
                    actionTag = "add_goal_button",
                    onAction = {
                        prefillTitle = ""
                        showAddDialog = true
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    templates.forEach { tpl ->
                        AssistChip(
                            onClick = {
                                prefillTitle = tpl
                                showAddDialog = true
                            },
                            label = { Text(tpl, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) }
                        )
                    }
                }
            }
        }

        if (state.goalsWithProjections.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Savings,
                    title = "هنوز هدفی ثبت نکرده‌اید",
                    subtitle = "اهداف مالی یا مهارتی خود را تعریف کنید تا تاریخ تخمینی تحقق آن‌ها بر اساس پیشرفت واقعی محاسبه شود.",
                    actionLabel = "ایجاد اولین هدف",
                    onAction = {
                        prefillTitle = ""
                        showAddDialog = true
                    }
                )
            }
        } else {
            items(state.goalsWithProjections, key = { "goal_${it.first.id}" }) { (goal, projection) ->
                val priority = TaskPriority.entries.find { it.level == goal.priorityLevel } ?: TaskPriority.NORMAL
                ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Flag, contentDescription = null, tint = GoldAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(goal.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${goal.goalCategory} • اولویت ${priority.labelFa} • مهلت: ${JalaliCalendar.epochDayToJalali(goal.deadlineEpochDay).formatLong()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = PersianNumberFormatter.formatPercent(projection.progressPercent),
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { viewModel.deleteGoal(goal) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف هدف", tint = ExpenseCoral)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { projection.progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = GoldAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val progressLabel = if (goal.isMonetary) {
                        "${PersianNumberFormatter.formatMoney(goal.currentAmountRial, state.currencyUnit)} از ${PersianNumberFormatter.formatMoney(goal.targetAmountRial, state.currencyUnit)}"
                    } else {
                        "${PersianNumberFormatter.toPersianDigits(goal.currentUnits)} از ${PersianNumberFormatter.toPersianDigits(goal.targetUnits)} واحد"
                    }
                    Text(progressLabel, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "تاریخ تخمینی تکمیل (بر مبنای روند واقعی): ${projection.estimatedCompletionDateFa}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TurquoiseAccent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { progressTargetGoal = goal },
                        colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("افزودن پیشرفت / پس‌انداز")
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddGoalDialog(
            initialTitle = prefillTitle,
            currencyUnit = state.currencyUnit,
            onDismiss = { showAddDialog = false },
            onSave = { title, cat, isMon, target, current, deadline, priority ->
                viewModel.addGoal(title, cat, isMon, target, current, deadline, priority)
                showAddDialog = false
            }
        )
    }

    progressTargetGoal?.let { goal ->
        AddGoalProgressDialog(
            goal = goal,
            currencyUnit = state.currencyUnit,
            onDismiss = { progressTargetGoal = null },
            onConfirm = { delta ->
                viewModel.addGoalProgress(goal, delta)
                progressTargetGoal = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddDebtDialog(
    currencyUnit: CurrencyUnit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, Int, Long, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var counterparty by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(DebtType.INSTALLMENT) }
    var amountInput by remember { mutableStateOf("") }
    var installmentsInput by remember { mutableStateOf("1") }
    var dueDay by remember { mutableStateOf(JalaliCalendar.todayEpochDay() + 30L) }
    var notes by remember { mutableStateOf("") }
    var createReminder by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ثبت قسط / بدهی / طلب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DebtType.entries.forEach { dt ->
                        FilterChip(
                            selected = type == dt,
                            onClick = { type = dt },
                            label = { Text(dt.labelFa, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان (مثلاً قسط وام یا بدهی)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it },
                    label = { Text("بانک / شخص طرف حساب") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("مبلغ کل (${currencyUnit.labelFa})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == DebtType.INSTALLMENT) {
                    OutlinedTextField(
                        value = installmentsInput,
                        onValueChange = { installmentsInput = it },
                        label = { Text("تعداد اقساط") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("سررسید: ${JalaliCalendar.epochDayToJalali(dueDay).formatNumeric()}", style = MaterialTheme.typography.labelMedium)
                    Row {
                        TextButton(onClick = { dueDay -= 7L }) { Text("-۷ روز") }
                        TextButton(onClick = { dueDay += 7L }) { Text("+۷ روز") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = createReminder, onCheckedChange = { createReminder = it })
                    Text("تنظیم یادآور سررسید", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            val amount = PersianNumberFormatter.parsePositiveLong(amountInput)
            val instCount = PersianNumberFormatter.parsePositiveLong(installmentsInput)?.toInt() ?: 1
            Button(
                onClick = {
                    if (title.isNotBlank() && amount != null && amount > 0L) {
                        onSave(title, counterparty, type.name, amount, instCount, dueDay, notes, createReminder)
                    }
                },
                enabled = title.isNotBlank() && amount != null && amount > 0L
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddGoalDialog(
    initialTitle: String,
    currencyUnit: CurrencyUnit,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean, Long, Long, Long, Int) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var isMonetary by remember {
        mutableStateOf(
            !(initialTitle.contains("مهارت") || initialTitle.contains("دوره") || initialTitle.contains("جسمانی"))
        )
    }
    var targetInput by remember { mutableStateOf("") }
    var currentInput by remember { mutableStateOf("0") }
    var priorityLevel by remember { mutableIntStateOf(TaskPriority.HIGH.level) }
    var deadlineDay by remember { mutableStateOf(JalaliCalendar.todayEpochDay() + 90L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ایجاد هدف شخصی جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان هدف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("goal_dialog_title")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("هدف مالی (${currencyUnit.labelFa})", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isMonetary, onCheckedChange = { isMonetary = it })
                }
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it },
                    label = { Text(if (isMonetary) "مبلغ هدف (${currencyUnit.labelFa})" else "مقدار هدف (مثلاً ۱۰۰ ساعت/واحد)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("goal_dialog_target")
                )
                OutlinedTextField(
                    value = currentInput,
                    onValueChange = { currentInput = it },
                    label = { Text("پیشرفت فعلی") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مهلت: ${JalaliCalendar.epochDayToJalali(deadlineDay).formatLong()}", style = MaterialTheme.typography.labelSmall)
                    Row {
                        TextButton(onClick = { deadlineDay -= 30L }) { Text("-۱ ماه") }
                        TextButton(onClick = { deadlineDay += 30L }) { Text("+۱ ماه") }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priorityLevel == p.level,
                            onClick = { priorityLevel = p.level },
                            label = { Text(p.labelFa, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            val target = PersianNumberFormatter.parsePositiveLong(targetInput)
            val current = PersianNumberFormatter.parsePositiveLong(currentInput) ?: 0L
            Button(
                onClick = {
                    if (title.isNotBlank() && target != null && target > 0L) {
                        val cat = if (isMonetary) "مالی" else "مهارت و رشد"
                        onSave(title, cat, isMonetary, target, current, deadlineDay, priorityLevel)
                    }
                },
                enabled = title.isNotBlank() && target != null && target > 0L,
                modifier = Modifier.testTag("goal_dialog_save")
            ) {
                Text("ثبت هدف")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun AddGoalProgressDialog(
    goal: SavingsGoalEntity,
    currencyUnit: CurrencyUnit,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ثبت پیشرفت برای «${goal.title}»") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(if (goal.isMonetary) "مبلغ اضافه‌شده (${currencyUnit.labelFa})" else "واحد اضافه‌شده") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            val delta = PersianNumberFormatter.parsePositiveLong(input)
            Button(
                onClick = { if (delta != null && delta > 0L) onConfirm(delta) },
                enabled = delta != null && delta > 0L
            ) {
                Text("ثبت پیشرفت")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
