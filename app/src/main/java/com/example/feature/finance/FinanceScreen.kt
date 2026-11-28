package com.example.feature.finance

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.FinancialCategoryEntity
import com.example.core.database.FinancialType
import com.example.core.database.PaymentMethod
import com.example.core.design.CategoryDonutChart
import com.example.core.design.ChartSlice
import com.example.core.design.DarkBlue
import com.example.core.design.DeepNavy
import com.example.core.design.EmptyStateCard
import com.example.core.design.ExpenseCoral
import com.example.core.design.GoldAccent
import com.example.core.design.IncomeEmerald
import com.example.core.design.IncomeExpenseBarChart
import com.example.core.design.SectionHeader
import com.example.core.design.TurquoiseAccent
import com.example.core.design.WarningAmber
import com.example.core.design.ZendegiCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(
    state: FinanceUiState,
    initialSubTab: Int = 0,
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 2)) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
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
                        text = { Text("حسابداری و بودجه") },
                        modifier = Modifier.testTag("finance_tab_ledger")
                    )
                    Tab(
                        selected = selectedSubTab == 1,
                        onClick = { selectedSubTab = 1 },
                        text = { Text("اقساط و بدهی") },
                        modifier = Modifier.testTag("finance_tab_debts")
                    )
                    Tab(
                        selected = selectedSubTab == 2,
                        onClick = { selectedSubTab = 2 },
                        text = { Text("اهداف پس‌انداز") },
                        modifier = Modifier.testTag("finance_tab_goals")
                    )
                }

                when (selectedSubTab) {
                    0 -> LedgerAndBudgetTab(state = state, viewModel = viewModel)
                    1 -> DebtsReceivablesSection(state = state, viewModel = viewModel)
                    2 -> GoalsSection(state = state, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun LedgerAndBudgetTab(
    state: FinanceUiState,
    viewModel: FinanceViewModel
) {
    var showTxDialogType by remember { mutableStateOf<FinancialType?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showAnalyticsExpanded by remember { mutableStateOf(false) }

    val report = state.monthlyReport
    val catMap = remember(state.categories) { state.categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Unified Financial Hero + Month Switcher
        item {
            val dispIncome = if (state.reportPeriod == ReportPeriod.MONTHLY) report?.totalIncomeRial ?: 0L else state.yearlyIncomeRial
            val dispExpense = if (state.reportPeriod == ReportPeriod.MONTHLY) report?.totalExpenseRial ?: 0L else state.yearlyExpenseRial
            val dispNet = dispIncome - dispExpense

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(DeepNavy, DarkBlue)))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Integrated Month Switcher + Monthly/Yearly Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.shiftMonth(-1) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "ماه قبل", tint = Color.White)
                            }
                            Text(
                                text = "${JalaliCalendar.monthName(state.selectedMonth)} ${PersianNumberFormatter.toPersianDigits(state.selectedYear)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { viewModel.shiftMonth(1) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "ماه بعد", tint = Color.White)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ReportPeriod.entries.forEach { period ->
                                val selected = state.reportPeriod == period
                                TextButton(
                                    onClick = { viewModel.setReportPeriod(period) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = period.labelFa,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) TurquoiseAccent else Color.White.copy(alpha = 0.6f),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.reportPeriod == ReportPeriod.MONTHLY) "خالص ماه" else "تراز سالانه",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = PersianNumberFormatter.formatMoney(dispNet, state.currencyUnit),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (dispNet >= 0) TurquoiseAccent else ExpenseCoral,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("درآمد", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            Text(
                                PersianNumberFormatter.formatMoney(dispIncome, state.currencyUnit),
                                style = MaterialTheme.typography.titleSmall,
                                color = IncomeEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("هزینه", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            Text(
                                PersianNumberFormatter.formatMoney(dispExpense, state.currencyUnit),
                                style = MaterialTheme.typography.titleSmall,
                                color = ExpenseCoral,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (report != null && state.reportPeriod == ReportPeriod.MONTHLY) {
                        val budgetBase = if (report.monthlyBudgetRial > 0L) report.monthlyBudgetRial else report.totalIncomeRial
                        val usedRatio = if (budgetBase > 0L) (report.totalExpenseRial.toFloat() / budgetBase.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { usedRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (report.remainingMonthlyBudgetRial >= 0) GoldAccent else ExpenseCoral,
                            trackColor = Color.White.copy(alpha = 0.18f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "بودجه: ${if (report.monthlyBudgetRial > 0) PersianNumberFormatter.formatCompactMoney(report.monthlyBudgetRial, state.currencyUnit) else "تنظیم نشده"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "سهمیه روزانه: ${PersianNumberFormatter.formatCompactMoney(report.remainingDailyBudgetRial, state.currencyUnit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldAccent
                            )
                        }
                    }
                }
            }
        }

        // Action Buttons Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showTxDialogType = FinancialType.INCOME },
                    colors = ButtonDefaults.buttonColors(containerColor = IncomeEmerald, contentColor = Color.White),
                    modifier = Modifier.weight(1f).testTag("finance_add_income_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ثبت درآمد")
                }
                Button(
                    onClick = { showTxDialogType = FinancialType.EXPENSE },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseCoral, contentColor = Color.White),
                    modifier = Modifier.weight(1f).testTag("finance_add_expense_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ثبت هزینه")
                }
                OutlinedButton(
                    onClick = { showBudgetDialog = true },
                    modifier = Modifier.testTag("finance_set_budget_button")
                ) {
                    Text("بودجه")
                }
            }
        }

        // Collapsible Charts & Smart Analysis Card
        if (report != null && (report.totalIncomeRial > 0L || report.totalExpenseRial > 0L)) {
            item {
                ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAnalyticsExpanded = !showAnalyticsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.BarChart, contentDescription = null, tint = TurquoiseAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("نمودار و تحلیل هوشمند ماه", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Icon(
                            imageVector = if (showAnalyticsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showAnalyticsExpanded) "بستن نمودار" else "نمایش نمودار"
                        )
                    }

                    AnimatedVisibility(visible = showAnalyticsExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IncomeExpenseBarChart(
                                incomeRial = if (state.reportPeriod == ReportPeriod.MONTHLY) report.totalIncomeRial else state.yearlyIncomeRial,
                                expenseRial = if (state.reportPeriod == ReportPeriod.MONTHLY) report.totalExpenseRial else state.yearlyExpenseRial
                            )
                            if (report.categoryBreakdown.isNotEmpty()) {
                                Text("سهم دسته‌بندی هزینه‌ها", style = MaterialTheme.typography.titleSmall)
                                CategoryDonutChart(
                                    slices = report.categoryBreakdown.map { item ->
                                        val colorHex = catMap[item.categoryId]?.colorHex ?: 0xFF64748B
                                        ChartSlice(item.titleFa, item.totalRial, Color(colorHex))
                                    }
                                )
                            }
                            if (report.unusualAlerts.isNotEmpty() || report.suggestionsFa.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("نکات و هشدارها", style = MaterialTheme.typography.titleSmall)
                                    report.unusualAlerts.forEach { alert ->
                                        Row(verticalAlignment = Alignment.Top) {
                                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("${alert.titleFa}: ${alert.detailFa}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    report.suggestionsFa.forEach { tip ->
                                        Text(
                                            text = "• $tip",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Ledger History
        item {
            SectionHeader(
                title = "تراکنش‌ها (${PersianNumberFormatter.toPersianDigits(state.ledgerEntries.size)})"
            )
        }
        if (state.ledgerEntries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "هنوز تراکنشی ثبت نشده است",
                    subtitle = "با دکمه‌های «ثبت درآمد» یا «ثبت هزینه» دفتر مالی دقیق و آفلاین خود را شروع کنید."
                )
            }
        } else {
            items(state.ledgerEntries, key = { "${it::class.simpleName}_${it.id}" }) { entry ->
                val cat = catMap[entry.categoryId]
                val isIncome = entry is LedgerEntry.Income
                val accent = if (isIncome) IncomeEmerald else ExpenseCoral
                ZendegiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isIncome) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                contentDescription = null,
                                tint = accent
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat?.titleFa ?: "سایر", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = JalaliCalendar.epochDayToJalali(entry.epochDay).formatLong() +
                                    if (entry.note.isNotBlank()) " • ${entry.note}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${if (isIncome) "+" else "-"}${PersianNumberFormatter.formatMoney(entry.amountRial, state.currencyUnit)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { viewModel.deleteLedgerEntry(entry) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف تراکنش", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    showTxDialogType?.let { type ->
        AddTransactionDialog(
            type = type,
            currencyUnit = state.currencyUnit,
            categories = state.categories.filter { it.type == type.name },
            onDismiss = { showTxDialogType = null },
            onConfirm = { amount, catId, day, payMethod, note ->
                if (type == FinancialType.INCOME) {
                    viewModel.addIncome(amount, catId, day, note)
                } else {
                    viewModel.addExpense(amount, catId, day, payMethod, note)
                }
                showTxDialogType = null
            }
        )
    }

    if (showBudgetDialog) {
        SetBudgetDialog(
            currencyUnit = state.currencyUnit,
            currentBudgetRial = report?.monthlyBudgetRial ?: 0L,
            onDismiss = { showBudgetDialog = false },
            onConfirm = { limit ->
                viewModel.setMonthlyBudget(limit)
                showBudgetDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddTransactionDialog(
    type: FinancialType,
    currencyUnit: CurrencyUnit,
    categories: List<FinancialCategoryEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long, Long, PaymentMethod, String) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.id ?: 1L) }
    var epochDay by remember { mutableStateOf(JalaliCalendar.todayEpochDay()) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.BANK_CARD) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (type == FinancialType.INCOME) "ثبت درآمد جدید" else "ثبت هزینه جدید") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("مبلغ (${currencyUnit.labelFa})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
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
                Text("دسته‌بندی", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = cat.id },
                            label = { Text(cat.titleFa, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (type == FinancialType.EXPENSE) {
                    Text("روش پرداخت", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.entries.forEach { pm ->
                            FilterChip(
                                selected = paymentMethod == pm,
                                onClick = { paymentMethod = pm },
                                label = { Text(pm.labelFa, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("توضیحات / یادداشت") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsed = PersianNumberFormatter.parsePositiveLong(amountInput)
            Button(
                onClick = {
                    if (parsed != null && parsed > 0L) {
                        onConfirm(parsed, selectedCatId, epochDay, paymentMethod, note)
                    }
                },
                enabled = parsed != null && parsed > 0L,
                modifier = Modifier.testTag("tx_save_button")
            ) {
                Text("ثبت")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

@Composable
private fun SetBudgetDialog(
    currencyUnit: CurrencyUnit,
    currentBudgetRial: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initialDisp = PersianNumberFormatter.rialToDisplayAmount(currentBudgetRial, currencyUnit)
    var input by remember { mutableStateOf(if (initialDisp > 0L) initialDisp.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظیم بودجه ماهانه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "سقف هزینه ماه جاری را وارد کنید تا سهمیه روزانه شما به‌صورت دقیق محاسبه شود.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("بودجه ماهانه (${currencyUnit.labelFa})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("budget_limit_input")
                )
            }
        },
        confirmButton = {
            val parsed = PersianNumberFormatter.parsePositiveLong(input)
            Button(
                onClick = { if (parsed != null) onConfirm(parsed) },
                enabled = parsed != null,
                modifier = Modifier.testTag("budget_save_button")
            ) {
                Text("ذخیره بودجه")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
