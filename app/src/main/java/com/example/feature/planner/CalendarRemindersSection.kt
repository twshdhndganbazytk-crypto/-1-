package com.example.feature.planner

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.RecurrenceType
import com.example.core.database.ReminderCategory
import com.example.core.database.ReminderEntity
import com.example.core.design.DeepNavy
import com.example.core.design.EmptyStateCard
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.SectionHeader
import com.example.core.design.TurquoiseAccent
import com.example.core.design.WarningAmber
import com.example.core.design.ZendegiCard
import com.example.core.reminders.NotificationHelper

@Composable
fun CalendarRemindersSection(
    state: PlannerUiState,
    viewModel: PlannerViewModel
) {
    val context = LocalContext.current
    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasNotifPerm = granted }
    )

    var showWeeklyOnly by remember { mutableStateOf(false) }
    var showAddReminderDialog by remember { mutableStateOf(false) }

    val year = state.calendarJalaliYear
    val month = state.calendarJalaliMonth
    val monthStartEpoch = JalaliCalendar.jalaliToEpochDay(year, month, 1)
    val monthLength = JalaliCalendar.jalaliMonthLength(year, month)
    val firstWeekdayOffset = JalaliCalendar.persianWeekdayIndex(monthStartEpoch) // 0=شنبه..6=جمعه
    val today = JalaliCalendar.todayEpochDay()

    val taskDaysSet = remember(state.allTasks) { state.allTasks.map { it.dueEpochDay }.toSet() }
    val reminderDaysSet = remember(state.reminders) { state.reminders.filter { it.isEnabled }.map { it.triggerEpochDay }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                ZendegiCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = WarningAmber.copy(alpha = 0.14f)
                ) {
                    Text("مجوز ارسال اعلان غیرفعال است", style = MaterialTheme.typography.titleSmall, color = WarningAmber)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "برای نمایش یادآورهای محلی سررسید اقساط، قبوض و وظایف، مجوز اعلان را فعال کنید.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        colors = ButtonDefaults.buttonColors(containerColor = TurquoiseAccent, contentColor = DeepNavy)
                    ) {
                        Text("فعال‌سازی مجوز اعلان")
                    }
                }
            }
        }

        // Solar Hijri Calendar Card
        item {
            ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.shiftCalendarMonth(-1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "ماه قبل")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${JalaliCalendar.monthName(month)} ${PersianNumberFormatter.toPersianDigits(year)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = JalaliCalendar.formatGregorianCompact(state.selectedEpochDay),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { viewModel.shiftCalendarMonth(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "ماه بعد")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilterChip(
                        selected = showWeeklyOnly,
                        onClick = { showWeeklyOnly = !showWeeklyOnly },
                        label = { Text(if (showWeeklyOnly) "نمای هفتگی" else "نمای ماهانه") }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                val weekHeaders = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekHeaders.forEach { header ->
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                if (showWeeklyOnly) {
                    val selWeekday = JalaliCalendar.persianWeekdayIndex(state.selectedEpochDay)
                    val weekStart = state.selectedEpochDay - selWeekday
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (i in 0 until 7) {
                            val dayEpoch = weekStart + i
                            val j = JalaliCalendar.epochDayToJalali(dayEpoch)
                            CalendarDayCell(
                                dayNumber = j.day,
                                isSelected = dayEpoch == state.selectedEpochDay,
                                isToday = dayEpoch == today,
                                hasTask = dayEpoch in taskDaysSet,
                                hasReminder = dayEpoch in reminderDaysSet,
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.selectDay(dayEpoch) }
                            )
                        }
                    }
                } else {
                    val totalCells = firstWeekdayOffset + monthLength
                    val rows = (totalCells + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 0 until rows) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                for (c in 0 until 7) {
                                    val cellIdx = r * 7 + c
                                    val dayNum = cellIdx - firstWeekdayOffset + 1
                                    if (dayNum in 1..monthLength) {
                                        val dayEpoch = monthStartEpoch + (dayNum - 1)
                                        CalendarDayCell(
                                            dayNumber = dayNum,
                                            isSelected = dayEpoch == state.selectedEpochDay,
                                            isToday = dayEpoch == today,
                                            hasTask = dayEpoch in taskDaysSet,
                                            hasReminder = dayEpoch in reminderDaysSet,
                                            modifier = Modifier.weight(1f),
                                            onClick = { viewModel.selectDay(dayEpoch) }
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reminders Section Header
        item {
            SectionHeader(
                title = "یادآورهای محلی (${PersianNumberFormatter.toPersianDigits(state.reminders.size)})",
                actionLabel = "+ یادآور جدید",
                actionTag = "add_reminder_button",
                onAction = { showAddReminderDialog = true }
            )
        }

        if (state.reminders.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AddAlert,
                    title = "یادآوری ثبت نشده است",
                    subtitle = "برای اقساط، قبوض، وظایف مهم یا عادت‌ها یادآور آفلاین تنظیم کنید؛ پس از ری‌استارت گوشی هم بازیابی می‌شوند.",
                    actionLabel = "ایجاد یادآور",
                    onAction = { showAddReminderDialog = true }
                )
            }
        } else {
            items(state.reminders, key = { "rem_${it.id}" }) { rem ->
                val cat = ReminderCategory.entries.find { it.name == rem.category } ?: ReminderCategory.CUSTOM
                val rec = RecurrenceType.entries.find { it.name == rem.recurrence } ?: RecurrenceType.NONE
                ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = if (rem.isEnabled) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rem.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${cat.labelFa} • ${JalaliCalendar.epochDayToJalali(rem.triggerEpochDay).formatLong()} ساعت ${PersianNumberFormatter.formatTime(rem.triggerMinuteOfDay)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (rec != RecurrenceType.NONE) {
                                Text("تکرار: ${rec.labelFa}", style = MaterialTheme.typography.labelSmall, color = TurquoiseAccent)
                            }
                        }
                        Switch(
                            checked = rem.isEnabled,
                            onCheckedChange = { viewModel.toggleReminderEnabled(rem) }
                        )
                        IconButton(onClick = { viewModel.deleteReminder(rem) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف یادآور", tint = ExpenseCoral)
                        }
                    }
                }
            }
        }
    }

    if (showAddReminderDialog) {
        AddReminderDialog(
            defaultEpochDay = state.selectedEpochDay,
            onDismiss = { showAddReminderDialog = false },
            onSave = { reminder ->
                viewModel.saveReminder(reminder)
                showAddReminderDialog = false
            }
        )
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isSelected: Boolean,
    isToday: Boolean,
    hasTask: Boolean,
    hasReminder: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        isSelected -> TurquoiseAccent
        isToday -> TurquoiseAccent.copy(alpha = 0.18f)
        else -> Color.Transparent
    }
    val textColor = when {
        isSelected -> DeepNavy
        isToday -> TurquoiseAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .let { if (isToday && !isSelected) it.border(1.dp, TurquoiseAccent, RoundedCornerShape(10.dp)) else it }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = PersianNumberFormatter.toPersianDigits(dayNumber),
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
            )
            if (hasTask || hasReminder) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (hasTask) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) DeepNavy else TurquoiseAccent)
                        )
                    }
                    if (hasReminder) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(GoldAccent)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddReminderDialog(
    defaultEpochDay: Long,
    onDismiss: () -> Unit,
    onSave: (ReminderEntity) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var epochDay by remember { mutableStateOf(defaultEpochDay) }
    var hour by remember { mutableIntStateOf(9) }
    var category by remember { mutableStateOf(ReminderCategory.CUSTOM) }
    var recurrence by remember { mutableStateOf(RecurrenceType.NONE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ایجاد یادآور جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان یادآور") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reminder_dialog_title")
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("متن یادآوری (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(JalaliCalendar.epochDayToJalali(epochDay).formatLong(), style = MaterialTheme.typography.labelLarge)
                    Row {
                        TextButton(onClick = { epochDay -= 1L }) { Text("روز قبل") }
                        TextButton(onClick = { epochDay += 1L }) { Text("روز بعد") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ساعت یادآوری:", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { hour = (hour + 1) % 24 }) {
                        Text("${PersianNumberFormatter.toPersianDigits(hour)}:۰۰")
                    }
                }
                Text("نوع یادآور", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReminderCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelFa, style = MaterialTheme.typography.labelSmall) }
                        )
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(
                            ReminderEntity(
                                title = title.trim(),
                                message = message.trim(),
                                category = category.name,
                                triggerEpochDay = epochDay,
                                triggerMinuteOfDay = hour * 60,
                                recurrence = recurrence.name,
                                isEnabled = true
                            )
                        )
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("reminder_dialog_save")
            ) {
                Text("ذخیره یادآور")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
