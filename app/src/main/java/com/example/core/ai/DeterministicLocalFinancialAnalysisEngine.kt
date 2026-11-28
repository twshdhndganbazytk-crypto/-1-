package com.example.core.ai

import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.ExpenseTransactionEntity
import com.example.core.database.FinancialCategoryEntity
import com.example.core.database.FinancialType
import com.example.core.database.IncomeTransactionEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Exact integer-based financial analyzer & Persian financial command interpreter.
 * Uses Long Rial arithmetic only; never auto-commits transactions without explicit confirmation.
 */
class DeterministicLocalFinancialAnalysisEngine : LocalFinancialAnalysisEngine {

    private val json = Json { prettyPrint = false; encodeDefaults = true }

    private fun safeSumRial(values: Iterable<Long>): Long {
        var total = 0L
        for (v in values) {
            total = PersianNumberFormatter.safeAdd(total, v)
        }
        return total
    }

    override fun analyzeMonth(
        jalaliYear: Int,
        jalaliMonth: Int,
        todayEpochDay: Long,
        incomes: List<IncomeTransactionEntity>,
        expenses: List<ExpenseTransactionEntity>,
        categories: List<FinancialCategoryEntity>,
        overallMonthlyBudgetRial: Long,
        currency: CurrencyUnit
    ): FinancialAnalysisReport {
        val monthRange = JalaliCalendar.jalaliMonthRangeEpochDays(jalaliYear, jalaliMonth)
        val monthIncomes = incomes.filter { it.epochDay in monthRange }
        val monthExpenses = expenses.filter { it.epochDay in monthRange }

        val totalIncome = safeSumRial(monthIncomes.map { it.amountRial })
        val totalExpense = safeSumRial(monthExpenses.map { it.amountRial })
        val netSavings = PersianNumberFormatter.safeAdd(totalIncome, -totalExpense)
        val savingsRate = PersianNumberFormatter.safePercent(netSavings, totalIncome)

        val todayJalali = JalaliCalendar.epochDayToJalali(todayEpochDay)
        val monthLength = JalaliCalendar.jalaliMonthLength(jalaliYear, jalaliMonth)
        val remainingDays = if (todayJalali.year == jalaliYear && todayJalali.month == jalaliMonth) {
            (monthLength - todayJalali.day + 1).coerceAtLeast(1)
        } else {
            monthLength
        }

        val effectiveBudget = if (overallMonthlyBudgetRial > 0L) overallMonthlyBudgetRial else totalIncome
        val remainingMonthlyBudget = PersianNumberFormatter.safeAdd(effectiveBudget, -totalExpense)
        val remainingDailyBudget = if (remainingMonthlyBudget > 0L) {
            remainingMonthlyBudget / remainingDays.toLong()
        } else 0L

        val categoryMap = categories.associateBy { it.id }
        val groupedExpenses = monthExpenses.groupBy { it.categoryId }
        val breakdown = groupedExpenses.map { (catId, list) ->
            val cat = categoryMap[catId]
            val sum = safeSumRial(list.map { it.amountRial })
            val share = PersianNumberFormatter.safePercent(sum, totalExpense).coerceAtLeast(0)
            CategorySpendingSummary(
                categoryId = catId,
                titleFa = cat?.titleFa ?: "سایر",
                totalRial = sum,
                isEssential = cat?.isEssential ?: true,
                transactionCount = list.size,
                sharePercent = share
            )
        }.sortedByDescending { it.totalRial }

        val unnecessaryTotal = safeSumRial(breakdown.filter { !it.isEssential }.map { it.totalRial })

        // Detect unusual spending patterns mathematically (overflow-safe)
        val alerts = mutableListOf<UnusualSpendingAlert>()
        for ((catId, list) in groupedExpenses) {
            if (list.size >= 2) {
                val avg = safeSumRial(list.map { it.amountRial }) / list.size.toLong()
                val outlier = list.maxByOrNull { it.amountRial }
                val threshold = PersianNumberFormatter.safeMultiply(avg, 18L) / 10L
                if (outlier != null && avg > 0L && outlier.amountRial >= threshold) {
                    val catName = categoryMap[catId]?.titleFa ?: "این دسته"
                    alerts.add(
                        UnusualSpendingAlert(
                            titleFa = "جهش غیرعادی در «$catName»",
                            detailFa = "تراکنش ${PersianNumberFormatter.formatMoney(outlier.amountRial, currency)} بیش از ۱.۸ برابر میانگین معمول این دسته است.",
                            amountRial = outlier.amountRial
                        )
                    )
                }
            }
        }
        breakdown.filter { !it.isEssential && it.sharePercent >= 25 }.forEach { item ->
            alerts.add(
                UnusualSpendingAlert(
                    titleFa = "سهم بالای هزینه غیراضطراری: ${item.titleFa}",
                    detailFa = "${PersianNumberFormatter.formatPercent(item.sharePercent)} از کل مخارج ماه در این دسته ثبت شده است.",
                    amountRial = item.totalRial
                )
            )
        }

        val suggestions = buildList {
            if (totalIncome == 0L && totalExpense == 0L) {
                add("هنوز تراکنشی برای این ماه ثبت نکرده‌اید؛ اولین درآمد یا هزینه را وارد کنید تا تحلیل دقیق نمایش داده شود.")
            } else {
                if (overallMonthlyBudgetRial > 0L && remainingMonthlyBudget < 0L) {
                    add("هزینه‌های این ماه از بودجه تعیین‌شده عبور کرده است؛ از مخارج غیراضطراری (${PersianNumberFormatter.formatMoney(unnecessaryTotal, currency)}) بکاهید.")
                } else if (overallMonthlyBudgetRial > 0L) {
                    add("برای ماندن در چارچوب بودجه ماهانه، سقف مجاز هزینه روزانه تا پایان ماه ${PersianNumberFormatter.formatMoney(remainingDailyBudget, currency)} است.")
                }
                if (totalIncome > 0L && savingsRate < 15) {
                    add("نرخ پس‌انداز فعلی ${PersianNumberFormatter.formatPercent(savingsRate.coerceAtLeast(0))} است. هدف‌گذاری برای حداقل ۲۰٪ پس‌انداز توصیه می‌شود.")
                } else if (totalIncome > 0L && savingsRate >= 20) {
                    add("نرخ پس‌انداز عالی (${PersianNumberFormatter.formatPercent(savingsRate)}) دارید؛ مازاد را به یکی از اهداف پس‌انداز منتقل کنید.")
                }
                if (unnecessaryTotal > 0L && totalExpense > 0L) {
                    val pct = PersianNumberFormatter.safePercent(unnecessaryTotal, totalExpense).coerceAtLeast(0)
                    if (pct >= 20) {
                        val thirtyPct = (java.math.BigInteger.valueOf(unnecessaryTotal)
                            .multiply(java.math.BigInteger.valueOf(3L))
                            .divide(java.math.BigInteger.valueOf(10L))).toLong()
                        add("سهم هزینه‌های غیرضروری (تفریح، خرید و موارد جانبی) ${PersianNumberFormatter.formatPercent(pct)} است؛ کاهش ۳۰٪ آن معادل ${PersianNumberFormatter.formatMoney(thirtyPct, currency)} پس‌انداز اضافه خواهد بود.")
                    }
                }
            }
        }

        return FinancialAnalysisReport(
            jalaliYear = jalaliYear,
            jalaliMonth = jalaliMonth,
            totalIncomeRial = totalIncome,
            totalExpenseRial = totalExpense,
            netSavingsRial = netSavings,
            savingsRatePercent = savingsRate,
            monthlyBudgetRial = overallMonthlyBudgetRial,
            remainingMonthlyBudgetRial = remainingMonthlyBudget,
            remainingDailyBudgetRial = remainingDailyBudget,
            remainingDaysInMonth = remainingDays,
            categoryBreakdown = breakdown,
            unnecessarySpendingTotalRial = unnecessaryTotal,
            unusualAlerts = alerts,
            suggestionsFa = suggestions
        )
    }

    override fun parseTransactionOrQuery(
        userMessage: String,
        todayEpochDay: Long,
        defaultCurrency: CurrencyUnit,
        categories: List<FinancialCategoryEntity>,
        report: FinancialAnalysisReport
    ): AiAssistantResponse? {
        val text = normalizeFa(userMessage)
        if (isConceptualOrGeneralPrompt(text)) return null

        // Case 1: Inline two-figure comparison query e.g. "در این ماه ۳ میلیون تومان درآمد و ۲ میلیون تومان هزینه داشتم."
        val inlineIncome = Regex("""([^\s،.]+(?:\s+[^\s،.]+){0,4})\s*درآمد""").find(text)
        val inlineExpense = Regex("""([^\s،.]+(?:\s+[^\s،.]+){0,4})\s*(?:هزینه|خرج)""").find(text)
        if (inlineIncome != null && inlineExpense != null) {
            val incRial = extractMoneyFromSentence(inlineIncome.groupValues[1], defaultCurrency)
            val expRial = extractMoneyFromSentence(inlineExpense.groupValues[1], defaultCurrency)
            if (incRial != null && expRial != null) {
                val net = PersianNumberFormatter.safeAdd(incRial, -expRial)
                val rate = if (incRial > 0) PersianNumberFormatter.safePercent(net, incRial) else 0
                val expPct = if (incRial > 0) PersianNumberFormatter.safePercent(expRial, incRial) else 0
                val reply = buildString {
                    append("تحلیل ارقام اعلام‌شده شما:\n")
                    append("• درآمد: ${PersianNumberFormatter.formatMoney(incRial, defaultCurrency)}\n")
                    append("• هزینه: ${PersianNumberFormatter.formatMoney(expRial, defaultCurrency)}\n")
                    append("• مانده خالص (پس‌انداز): ${PersianNumberFormatter.formatMoney(net, defaultCurrency)}\n")
                    if (incRial > 0L) {
                        append("• نسبت هزینه به درآمد: ${PersianNumberFormatter.formatPercent(expPct)}\n")
                        append("• نرخ پس‌انداز: ${PersianNumberFormatter.formatPercent(rate)}\n")
                    }
                    if (net > 0) {
                        append("\nپیشنهاد: با اختصاص مبلغ ${PersianNumberFormatter.formatMoney(net, defaultCurrency)} به یک هدف پس‌انداز، امنیت مالی ماهانه خود را تقویت کنید.")
                    } else if (net < 0) {
                        append("\nهشدار: هزینه‌ها ${PersianNumberFormatter.formatMoney(-net, defaultCurrency)} بیشتر از درآمد است و نیاز به بازنگری مخارج غیرضروری دارید.")
                    }
                }
                return AiAssistantResponse(
                    textFa = reply,
                    engineSource = AiEngineSource.DETERMINISTIC
                )
            }
        }

        val isQuestion = text.contains("چقدر") || text.contains("کدام") || text.contains("چطور") ||
            text.contains("چند") || text.contains("وضعیت") || text.contains("گزارش") ||
            text.contains("بیشترین") || text.contains("تراز") || text.contains("؟") || text.contains("?")

        // Case 2: Financial question queries
        if (isQuestion || text.contains("بودجه") || text.contains("پس انداز") || text.contains("پسانداز") || text.contains("غیرضروری")) {
            if (text.contains("پس انداز") || text.contains("پسانداز") || text.contains("مانده خالص")) {
                val reply = if (report.totalIncomeRial == 0L && report.totalExpenseRial == 0L) {
                    "در ماه جاری هنوز درآمد یا هزینه‌ای ثبت نشده است تا میزان پس‌انداز محاسبه شود."
                } else {
                    "خلاصه پس‌انداز ماه جاری:\n" +
                        "• کل درآمد: ${PersianNumberFormatter.formatMoney(report.totalIncomeRial, defaultCurrency)}\n" +
                        "• کل هزینه: ${PersianNumberFormatter.formatMoney(report.totalExpenseRial, defaultCurrency)}\n" +
                        "• خالص پس‌انداز: ${PersianNumberFormatter.formatMoney(report.netSavingsRial, defaultCurrency)} (${PersianNumberFormatter.formatPercent(report.savingsRatePercent.coerceAtLeast(0))})"
                }
                return AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)
            }

            if (text.contains("بودجه")) {
                val reply = if (report.monthlyBudgetRial <= 0L && report.totalIncomeRial <= 0L) {
                    "هنوز بودجه ماهانه‌ای تنظیم نکرده‌اید. از بخش «امور مالی > بودجه» سقف بودجه خود را مشخص کنید."
                } else {
                    val baseLabel = if (report.monthlyBudgetRial > 0L) "بودجه مصوب ماهانه" else "بر اساس درآمد ماه"
                    "وضعیت بودجه تا پایان ماه (${PersianNumberFormatter.toPersianDigits(report.remainingDaysInMonth)} روز باقی‌مانده):\n" +
                        "• مبنا ($baseLabel): ${PersianNumberFormatter.formatMoney(if (report.monthlyBudgetRial > 0L) report.monthlyBudgetRial else report.totalIncomeRial, defaultCurrency)}\n" +
                        "• هزینه شده: ${PersianNumberFormatter.formatMoney(report.totalExpenseRial, defaultCurrency)}\n" +
                        "• مانده بودجه ماه: ${PersianNumberFormatter.formatMoney(report.remainingMonthlyBudgetRial, defaultCurrency)}\n" +
                        "• سهمیه مجاز روزانه: ${PersianNumberFormatter.formatMoney(report.remainingDailyBudgetRial, defaultCurrency)}"
                }
                return AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)
            }

            if (text.contains("غیرضروری") || text.contains("اضافی") || text.contains("الگو")) {
                val nonEssential = report.categoryBreakdown.filter { !it.isEssential }
                val reply = if (nonEssential.isEmpty() && report.unusualAlerts.isEmpty()) {
                    "در داده‌های ثبت‌شده ماه جاری، هزینه غیرضروری یا جهش غیرعادی شناسایی نشد."
                } else {
                    buildString {
                        append("تحلیل هزینه‌های غیرضروری و الگوهای مصرف ماه جاری:\n")
                        nonEssential.forEach {
                            append("• ${it.titleFa}: ${PersianNumberFormatter.formatMoney(it.totalRial, defaultCurrency)} (${PersianNumberFormatter.formatPercent(it.sharePercent)})\n")
                        }
                        if (report.unusualAlerts.isNotEmpty()) {
                            append("\nهشدارهای الگوی غیرعادی:\n")
                            report.unusualAlerts.forEach { append("• ${it.titleFa}: ${it.detailFa}\n") }
                        }
                    }.trim()
                }
                return AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)
            }

            if (!text.contains("امروز") && (text.contains("درآمد") || text.contains("هزینه") || text.contains("خرج") ||
                    text.contains("وضعیت مالی") || text.contains("گزارش مالی") || text.contains("تراز") || text.contains("بیشترین"))
            ) {
                val reply = if (report.totalIncomeRial == 0L && report.totalExpenseRial == 0L) {
                    "هنوز در ماه جاری درآمد یا هزینه‌ای ثبت نشده است. می‌توانید همینجا بنویسید: «۲۰۰ هزار تومان ناهار خرج کردم»."
                } else {
                    buildString {
                        append("وضعیت مالی ماه جاری:\n")
                        append("• کل درآمد: ${PersianNumberFormatter.formatMoney(report.totalIncomeRial, defaultCurrency)}\n")
                        append("• کل هزینه: ${PersianNumberFormatter.formatMoney(report.totalExpenseRial, defaultCurrency)}\n")
                        append("• مانده خالص: ${PersianNumberFormatter.formatMoney(report.netSavingsRial, defaultCurrency)}\n")
                        if (report.categoryBreakdown.isNotEmpty()) {
                            append("\nبیشترین دسته‌های هزینه:\n")
                            report.categoryBreakdown.take(3).forEach { cat ->
                                append("• ${cat.titleFa}: ${PersianNumberFormatter.formatMoney(cat.totalRial, defaultCurrency)} (${PersianNumberFormatter.formatPercent(cat.sharePercent)})\n")
                            }
                        }
                    }.trim()
                }
                return AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)
            }
        }

        // Case 3: Transaction extraction (Income or Expense) -> NEVER save automatically, return preview
        if (isQuestion) return null
        val hasMoneyContext = Regex("""تومان|تومن|ریال|هزار|میلیون|میلیارد|خرج|هزینه|خرید|پرداخت|دادم|درآمد|حقوق|واریز|فروش""")
            .containsMatchIn(text)
        if (!hasMoneyContext) return null
        val amountRial = extractMoneyFromSentence(text, defaultCurrency) ?: return null

        val hasExplicitIncomeVerb = listOf("درآمد", "حقوق", "دریافت", "واریز", "سود", "فروش", "پاداش", "دستمزد", "یارانه", "عیدی")
            .any { text.contains(it) }
        val hasExplicitExpenseVerb = listOf("خرج", "هزینه", "خرید", "پرداخت", "دادم", "کارت کشیدم", "حساب کردم", "هزینه شد", "قسط")
            .any { text.contains(it) }
        val hasExpenseCategoryHint = hasExpenseCategoryKeyword(text)
        val hasIncomeCategoryHint = text.contains("پروژه") || text.contains("مشتری") || text.contains("کسب")

        val isIncome = hasExplicitIncomeVerb || (hasIncomeCategoryHint && !hasExplicitExpenseVerb && !hasExpenseCategoryHint)
        val isExpense = hasExplicitExpenseVerb || hasExpenseCategoryHint

        if (!isIncome && !isExpense) return null

        val targetDay = when {
            text.contains("دیروز") -> todayEpochDay - 1L
            text.contains("پریروز") -> todayEpochDay - 2L
            else -> todayEpochDay
        }

        val type = if (isIncome && !hasExplicitExpenseVerb && !hasExpenseCategoryHint) FinancialType.INCOME else FinancialType.EXPENSE
        val matchedCategory = inferCategory(text, type, categories)

        val proposed = ProposedTransaction(
            type = type.name,
            amountRial = amountRial,
            categoryId = matchedCategory.id,
            categoryTitleFa = matchedCategory.titleFa,
            epochDay = targetDay,
            description = userMessage.trim()
        )
        val payload = AiActionPayload(actionType = "TRANSACTION_PREVIEW", transaction = proposed)
        val structuredJson = json.encodeToString(payload)

        val typeFa = if (type == FinancialType.INCOME) "درآمد" else "هزینه"
        val dateFa = JalaliCalendar.formatFullPersianDate(targetDay)
        val previewText = buildString {
            append("پیش‌نمایش ثبت $typeFa (برای ثبت نهایی دکمه زیر را بزنید):\n")
            append("• مبلغ: ${PersianNumberFormatter.formatMoney(amountRial, defaultCurrency)}\n")
            append("• دسته‌بندی: ${matchedCategory.titleFa}\n")
            append("• تاریخ: $dateFa")
        }

        return AiAssistantResponse(
            textFa = previewText,
            engineSource = AiEngineSource.DETERMINISTIC,
            actionPayload = payload,
            structuredJson = structuredJson
        )
    }

    private fun isConceptualOrGeneralPrompt(norm: String): Boolean {
        val conceptualMarkers = listOf(
            "تفاوت ", "فرق ", "چیست", "چیه", "تعریف ", "مفهوم ", "توضیح بده", "شرح بده",
            "یاد بده", "آموزش ", "جریان نقدی", "ایده کسب", "ایده برای", "پیشنهاد بده", "راه اندازی کسب",
            "کسب و کار", "کسب وکار", "مسئله ریاضی", "کد ", "kotlin", "python",
            "ترجمه", "مقاله", "دعوت نامه", "ایمیل رسمی", "تاریخچه", "فیزیک", "کوانتوم"
        )
        return conceptualMarkers.any { norm.contains(it) }
    }

    private fun normalizeFa(raw: String): String {
        return PersianNumberFormatter.toEnglishDigits(raw)
            .replace("ي", "ی")
            .replace("ك", "ک")
            .replace("\u200c", " ")
            .replace("/", ".")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun extractMoneyFromSentence(text: String, defaultCurrency: CurrencyUnit): Long? {
        // 1. Try digit-based patterns first (supports e.g. "200 هزار تومان", "1.5 میلیون", "50000")
        val digitPattern = Regex("""([\d.]+\s*(?:و\s*نیم\s*)?(?:میلیارد|میلیون|هزار)?\s*(?:تومان|تومن|ریال)?)""")
        for (m in digitPattern.findAll(text)) {
            val candidate = m.groupValues[1].trim()
            if (candidate.any { it.isDigit() }) {
                val parsed = parseMoneyToRial(candidate, defaultCurrency)
                if (parsed != null && parsed > 0L) return parsed
            }
        }

        // 2. Try Persian word-based money expressions (e.g. "دویست هزار تومن", "یک و نیم میلیون", "پنجاه هزار")
        return parsePersianWordMoneyToRial(text, defaultCurrency)
    }

    fun parseMoneyToRial(fragment: String, defaultCurrency: CurrencyUnit): Long? {
        val norm = normalizeFa(fragment).replace(",", "")
        val numMatch = Regex("""(\d+(?:\.\d+)?)""").find(norm)
        if (numMatch == null) {
            return parsePersianWordMoneyToRial(norm, defaultCurrency)
        }
        val rawNumStr = numMatch.groupValues[1]

        val hasHalf = norm.contains("و نیم")
        val multiplier: Long = when {
            norm.contains("میلیارد") -> 1_000_000_000L
            norm.contains("میلیون") -> 1_000_000L
            norm.contains("هزار") -> 1_000L
            else -> 1L
        }

        // Exact decimal scaling using integer tenths/hundredths to avoid Float/Double monetary inaccuracy
        var scaledUnitValue: Long = if (rawNumStr.contains(".")) {
            val parts = rawNumStr.split(".")
            val whole = parts[0].toLongOrNull() ?: return null
            val fracStr = parts.getOrElse(1) { "" }.take(3).padEnd(3, '0')
            val frac = fracStr.toLongOrNull() ?: 0L
            PersianNumberFormatter.safeAdd(
                PersianNumberFormatter.safeMultiply(whole, multiplier),
                PersianNumberFormatter.safeMultiply(frac, multiplier) / 1000L
            )
        } else {
            val whole = rawNumStr.toLongOrNull() ?: return null
            PersianNumberFormatter.safeMultiply(whole, multiplier)
        }

        if (hasHalf && multiplier > 1L) {
            scaledUnitValue = PersianNumberFormatter.safeAdd(scaledUnitValue, multiplier / 2L)
        }

        return applyCurrencyUnit(norm, scaledUnitValue, defaultCurrency)
    }

    private fun parsePersianWordMoneyToRial(norm: String, defaultCurrency: CurrencyUnit): Long? {
        val words = norm.split(" ").filter { it.isNotBlank() }
        var total = 0L
        var current = 0L
        var sawNumberWord = false
        var seenAnyScale = false

        var i = 0
        while (i < words.size) {
            val w = words[i]
            val digitVal = w.toLongOrNull()
            val wordVal = PERSIAN_NUMBER_WORDS[w]

            when {
                digitVal != null -> {
                    current = PersianNumberFormatter.safeAdd(current, digitVal)
                    sawNumberWord = true
                }
                wordVal != null -> {
                    current = PersianNumberFormatter.safeAdd(current, wordVal)
                    sawNumberWord = true
                }
                w == "نیم" -> {
                    val nextScale = when (words.getOrNull(i + 1)) {
                        "میلیارد" -> { i++; 1_000_000_000L }
                        "میلیون" -> { i++; 1_000_000L }
                        "هزار" -> { i++; 1_000L }
                        else -> 0L
                    }
                    if (nextScale > 0L) {
                        val base = if (current > 0L) PersianNumberFormatter.safeMultiply(current, nextScale) else 0L
                        total = PersianNumberFormatter.safeAdd(total, PersianNumberFormatter.safeAdd(base, nextScale / 2L))
                        current = 0L
                        sawNumberWord = true
                        seenAnyScale = true
                    } else if (sawNumberWord) {
                        // e.g. "دو و نیم میلیون" -> hold half marker via fractional scale when scale appears
                        val lookaheadScale = words.drop(i + 1).firstOrNull { it == "میلیون" || it == "هزار" || it == "میلیارد" }
                        val scaleVal = when (lookaheadScale) {
                            "میلیارد" -> 1_000_000_000L
                            "میلیون" -> 1_000_000L
                            "هزار" -> 1_000L
                            else -> 0L
                        }
                        if (scaleVal > 0L) {
                            total = PersianNumberFormatter.safeAdd(total, scaleVal / 2L)
                        }
                    }
                }
                w == "هزار" || w == "میلیون" || w == "میلیارد" -> {
                    val scale = when (w) {
                        "میلیارد" -> 1_000_000_000L
                        "میلیون" -> 1_000_000L
                        else -> 1_000L
                    }
                    val factor = if (current > 0L) current else if (!sawNumberWord) 1L else 0L
                    if (factor > 0L) {
                        total = PersianNumberFormatter.safeAdd(total, PersianNumberFormatter.safeMultiply(factor, scale))
                        current = 0L
                        sawNumberWord = true
                        seenAnyScale = true
                    }
                }
                w == "و" -> {
                    // connector inside compound Persian numbers like "دو میلیون و پانصد هزار"
                }
                else -> {
                    if (sawNumberWord && seenAnyScale) break
                    if (sawNumberWord) {
                        // Reset if we read an unrelated standalone number word before a currency phrase
                        total = 0L
                        current = 0L
                        sawNumberWord = false
                        seenAnyScale = false
                    }
                }
            }
            i++
        }

        val combined = PersianNumberFormatter.safeAdd(total, current)
        if (!sawNumberWord || combined <= 0L) return null
        // Require either a scale word (هزار/میلیون/میلیارد) or an explicit currency unit (تومان/تومن/ریال) for word numbers
        val hasUnit = norm.contains("تومان") || norm.contains("تومن") || norm.contains("ریال")
        if (!seenAnyScale && !hasUnit) return null

        return applyCurrencyUnit(norm, combined, defaultCurrency)
    }

    private fun applyCurrencyUnit(norm: String, scaledUnitValue: Long, defaultCurrency: CurrencyUnit): Long {
        return when {
            norm.contains("ریال") -> scaledUnitValue
            norm.contains("تومان") || norm.contains("تومن") ->
                PersianNumberFormatter.safeMultiply(scaledUnitValue, 10L)
            else -> PersianNumberFormatter.inputAmountToRial(scaledUnitValue, defaultCurrency)
        }
    }

    private fun hasExpenseCategoryKeyword(text: String): Boolean {
        val keywords = listOf(
            "غذا", "ناهار", "شام", "صبحانه", "رستوران", "سوپر", "نان", "میوه", "قهوه", "کافه",
            "تاکسی", "اسنپ", "تپسی", "مترو", "بنزین", "اتوبوس",
            "اجاره", "مسکن", "شارژ", "لباس", "کفش", "لوازم",
            "کتاب", "آموزش", "دوره", "کلاس", "دکتر", "دارو", "درمان", "بیمارستان",
            "تفریح", "سینما", "سفر", "قبض", "برق", "آب", "گاز", "اینترنت"
        )
        return keywords.any { text.contains(it) }
    }

    private fun inferCategory(
        text: String,
        type: FinancialType,
        categories: List<FinancialCategoryEntity>
    ): FinancialCategoryEntity {
        val byKey = categories.associateBy { it.keyName }
        if (type == FinancialType.INCOME) {
            return when {
                text.contains("حقوق") || text.contains("دستمزد") || text.contains("مزایا") ->
                    byKey["salary"]
                text.contains("فروش") || text.contains("پروژه") || text.contains("مشتری") || text.contains("کسب") ->
                    byKey["business_income"]
                else -> byKey["other_income"]
            } ?: categories.first { it.type == FinancialType.INCOME.name }
        }

        return when {
            text.contains("غذا") || text.contains("ناهار") || text.contains("شام") || text.contains("صبحانه") || text.contains("رستوران") || text.contains("سوپر") || text.contains("نان") || text.contains("میوه") ->
                byKey["food"]
            text.contains("تاکسی") || text.contains("اسنپ") || text.contains("تپسی") || text.contains("مترو") || text.contains("بنزین") || text.contains("اتوبوس") ->
                byKey["transportation"]
            text.contains("اجاره") || text.contains("مسکن") || text.contains("خانه") || text.contains("شارژ ساختمان") ->
                byKey["housing"]
            text.contains("خرید") || text.contains("لباس") || text.contains("کفش") || text.contains("لوازم") ->
                byKey["shopping"]
            text.contains("کتاب") || text.contains("آموزش") || text.contains("دوره") || text.contains("دانشگاه") || text.contains("کلاس") ->
                byKey["education"]
            text.contains("دکتر") || text.contains("دارو") || text.contains("بیمارستان") || text.contains("درمان") || text.contains("پزشک") ->
                byKey["healthcare"]
            text.contains("تفریح") || text.contains("کافه") || text.contains("قهوه") || text.contains("سینما") || text.contains("سفر") || text.contains("بازی") ->
                byKey["entertainment"]
            text.contains("قبض") || text.contains("برق") || text.contains("آب") || text.contains("گاز") || text.contains("اینترنت") || text.contains("شارژ") ->
                byKey["bills"]
            else -> byKey["other_expenses"]
        } ?: categories.first { it.type == FinancialType.EXPENSE.name }
    }

    companion object {
        private val PERSIAN_NUMBER_WORDS = mapOf(
            "یک" to 1L, "یه" to 1L, "دو" to 2L, "سه" to 3L, "چهار" to 4L, "پنج" to 5L,
            "شش" to 6L, "شیش" to 6L, "هفت" to 7L, "هشت" to 8L, "نه" to 9L,
            "ده" to 10L, "یازده" to 11L, "دوازده" to 12L, "سیزده" to 13L, "چهارده" to 14L,
            "پانزده" to 15L, "پونزده" to 15L, "شانزده" to 16L, "هفده" to 17L, "هجده" to 18L, "نوزده" to 19L,
            "بیست" to 20L, "سی" to 30L, "چهل" to 40L, "پنجاه" to 50L,
            "شصت" to 60L, "هفتاد" to 70L, "هشتاد" to 80L, "نود" to 90L,
            "صد" to 100L, "یکصد" to 100L, "دویست" to 200L, "سیصد" to 300L, "چهارصد" to 400L,
            "پانصد" to 500L, "پونصد" to 500L, "ششصد" to 600L, "هفتصد" to 700L, "هشتصد" to 800L, "نهصد" to 900L
        )
    }
}
