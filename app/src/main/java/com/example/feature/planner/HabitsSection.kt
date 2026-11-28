package com.example.feature.planner

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.PersianNumberFormatter
import com.example.core.design.DeepNavy
import com.example.core.design.EmptyStateCard
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.SectionHeader
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitsSection(
    state: PlannerUiState,
    viewModel: PlannerViewModel
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var prefillTitle by remember { mutableStateOf("") }

    val quickTemplates = listOf(
        "ورزش روزانه",
        "مطالعه کتاب",
        "درس خواندن",
        "خواب به‌موقع",
        "نوشیدن آب کافی",
        "پیاده‌روی"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                SectionHeader(
                    title = "افزودن سریع عادت‌ها",
                    actionLabel = "+ عادت دلخواه",
                    actionTag = "add_custom_habit_button",
                    onAction = {
                        prefillTitle = ""
                        showAddDialog = true
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickTemplates.forEach { tpl ->
                        AssistChip(
                            onClick = {
                                prefillTitle = tpl
                                showAddDialog = true
                            },
                            label = { Text(tpl, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "یادآوری: ردیابی عادت‌ها برای نظم شخصی و انگیزه روزانه است و جایگزین توصیه یا تشخیص پزشکی نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (state.habitsWithStats.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.SelfImprovement,
                    title = "هنوز عادتی اضافه نکرده‌اید",
                    subtitle = "یکی از عادت‌های آماده بالا را انتخاب کنید یا عادت شخصی خود را بسازید.",
                    actionLabel = "ایجاد اولین عادت",
                    onAction = {
                        prefillTitle = ""
                        showAddDialog = true
                    }
                )
            }
        } else {
            items(state.habitsWithStats, key = { "habit_${it.habit.id}" }) { item ->
                ZendegiCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { viewModel.toggleHabitToday(item.habit.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.toggleHabitToday(item.habit.id) },
                            modifier = Modifier.testTag("toggle_habit_${item.habit.id}")
                        ) {
                            Icon(
                                imageVector = if (item.completedToday) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = "ثبت انجام عادت امروز",
                                tint = if (item.completedToday) IncomeEmerald else TurquoiseAccent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.habit.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.LocalFireDepartment,
                                        contentDescription = "زنجیره روزانه",
                                        tint = GoldAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${PersianNumberFormatter.toPersianDigits(item.currentStreakDays)} روز پیاپی",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = GoldAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "هفته: ${PersianNumberFormatter.toPersianDigits(item.weeklyCount)}/${PersianNumberFormatter.toPersianDigits(item.habit.targetPerWeek)} • ماه: ${PersianNumberFormatter.formatPercent(item.monthlyPercent)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item.last7DaysStatus.forEach { done ->
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(if (done) IncomeEmerald else MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { viewModel.deleteHabit(item.habit) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف عادت", tint = ExpenseCoral)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddHabitDialog(
            initialTitle = prefillTitle,
            onDismiss = { showAddDialog = false },
            onSave = { title, target, reminderMinute ->
                viewModel.addHabit(title, target, reminderMinute)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddHabitDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int?) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var targetPerWeek by remember { mutableIntStateOf(7) }
    var withReminder by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableIntStateOf(20) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ایجاد عادت روزانه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان عادت") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("habit_dialog_title")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("هدف هفتگی:", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { targetPerWeek = if (targetPerWeek >= 7) 3 else targetPerWeek + 1 }) {
                        Text("${PersianNumberFormatter.toPersianDigits(targetPerWeek)} روز در هفته")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = withReminder, onCheckedChange = { withReminder = it })
                    Text("یادآور روزانه ساعت ${PersianNumberFormatter.toPersianDigits(reminderHour)}:۰۰", style = MaterialTheme.typography.bodySmall)
                }
                if (withReminder) {
                    TextButton(onClick = { reminderHour = (reminderHour + 1) % 24 }) {
                        Text("تغییر ساعت یادآور")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title, targetPerWeek, if (withReminder) reminderHour * 60 else null)
                    }
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy),
                modifier = Modifier.testTag("habit_dialog_save")
            ) {
                Text("ذخیره عادت")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
