package com.example.feature.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.design.DarkBlue
import com.example.core.design.DeepNavy
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.ProgressRing
import com.example.core.design.SectionHeader
import com.example.core.design.TurquoiseAccent
import com.example.core.design.ZendegiCard

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onToggleTask: (com.example.core.database.TaskEntity) -> Unit,
    onNavigateToPlanner: (initialSubTab: Int) -> Unit,
    onNavigateToFinance: (initialSubTab: Int) -> Unit,
    onNavigateToAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Clean Hero Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(DeepNavy, DarkBlue)))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_navy_pattern),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.28f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${state.greetingFa}، ${state.userName}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = state.persianDateFull,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TurquoiseAccent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ProgressRing(
                                progress = state.dailyProgressPercent / 100f,
                                size = 68.dp,
                                strokeWidth = 7.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "پیشرفت امروز",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // 2. Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.AddTask,
                        label = "کار جدید",
                        accent = TurquoiseAccent,
                        tag = "quick_add_task",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToPlanner(0) }
                    )
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Filled.TrendingDown,
                        label = "ثبت هزینه",
                        accent = ExpenseCoral,
                        tag = "quick_add_expense",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToFinance(0) }
                    )
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        label = "ثبت درآمد",
                        accent = IncomeEmerald,
                        tag = "quick_add_income",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToFinance(0) }
                    )
                    QuickActionTile(
                        icon = Icons.Filled.AutoAwesome,
                        label = "دستیار AI",
                        accent = GoldAccent,
                        tag = "quick_open_ai",
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToAssistant
                    )
                }
            }

            // 3. Single Unified Today Financial Summary Card
            item {
                ZendegiCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigateToFinance(0) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "خلاصه مالی امروز",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { onNavigateToFinance(0) },
                            modifier = Modifier.testTag("dash_to_finance")
                        ) {
                            Text("جزئیات مالی", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactStatItem(
                            label = "درآمد امروز",
                            value = PersianNumberFormatter.formatCompactMoney(state.todayIncomeRial, state.currencyUnit),
                            color = IncomeEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        VerticalDivider(modifier = Modifier.height(34.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        CompactStatItem(
                            label = "هزینه امروز",
                            value = PersianNumberFormatter.formatCompactMoney(state.todayExpenseRial, state.currencyUnit),
                            color = ExpenseCoral,
                            modifier = Modifier.weight(1f)
                        )
                        VerticalDivider(modifier = Modifier.height(34.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        CompactStatItem(
                            label = "بودجه روزانه",
                            value = PersianNumberFormatter.formatCompactMoney(state.remainingDailyBudgetRial, state.currencyUnit),
                            color = TurquoiseAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Today's Tasks (Clean & Focused)
            item {
                SectionHeader(
                    title = "کارهای امروز (${PersianNumberFormatter.toPersianDigits(state.todayTasks.size)})",
                    actionLabel = "برنامه‌ریز",
                    actionTag = "dash_to_planner",
                    onAction = { onNavigateToPlanner(0) }
                )
            }
            if (state.todayTasks.isEmpty()) {
                item {
                    ZendegiCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigateToPlanner(0) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("امروز کاری ثبت نشده است", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "برای ثبت اولین کار کلیک کنید",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Filled.AddTask, contentDescription = null, tint = TurquoiseAccent)
                        }
                    }
                }
            } else {
                items(state.todayTasks.take(4), key = { "dash_task_${it.id}" }) { task ->
                    ZendegiCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onToggleTask(task) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onToggleTask(task) },
                                modifier = Modifier.testTag("dash_toggle_task_${task.id}")
                            ) {
                                Icon(
                                    imageVector = if (task.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = if (task.isCompleted) "انجام‌شده" else "تکمیل نشده",
                                    tint = if (task.isCompleted) IncomeEmerald else TurquoiseAccent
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
                                Text(
                                    text = "ساعت ${PersianNumberFormatter.formatTime(task.startMinuteOfDay)} • ${PersianNumberFormatter.formatDurationMinutes(task.durationMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 5. Active Goal (only shown when user actually created a goal)
            state.activeGoal?.let { goal ->
                item {
                    val proj = state.activeGoalProjection
                    val pct = proj?.progressPercent ?: 0
                    ZendegiCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigateToFinance(2) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Flag, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("هدف: ${goal.title}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                text = PersianNumberFormatter.formatPercent(pct),
                                style = MaterialTheme.typography.labelLarge,
                                color = GoldAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = GoldAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }

            // 6. Next Reminder (only shown when upcoming reminders exist)
            val nextReminder = state.upcomingReminders.firstOrNull()
            if (nextReminder != null) {
                item {
                    ZendegiCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigateToPlanner(1) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("یادآور پیش‌رو: ${nextReminder.title}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${JalaliCalendar.epochDayToJalali(nextReminder.triggerEpochDay).formatLong()} • ساعت ${PersianNumberFormatter.formatTime(nextReminder.triggerMinuteOfDay)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7. Single Top Smart Tip
            state.recommendations.firstOrNull()?.let { topTip ->
                item {
                    ZendegiCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onNavigateToAssistant
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = TurquoiseAccent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(topTip.title, style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = topTip.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactStatItem(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
