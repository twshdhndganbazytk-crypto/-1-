package com.example.core.ai

import com.example.core.common.CurrencyUnit
import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.AiChatRepository
import com.example.core.database.AiConversationMessageEntity
import com.example.core.database.DebtType
import com.example.core.database.FinanceRepository
import com.example.core.database.GoalsAndHabitsRepository
import com.example.core.database.PlannerRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalAiCoordinator(
    override val languageModelEngine: LocalLanguageModelEngine,
    override val documentKnowledgeEngine: LocalDocumentKnowledgeEngine,
    override val planningEngine: LocalPlanningEngine,
    override val financialAnalysisEngine: LocalFinancialAnalysisEngine,
    override val recommendationEngine: LocalRecommendationEngine,
    private val plannerRepository: PlannerRepository,
    private val financeRepository: FinanceRepository,
    private val goalsAndHabitsRepository: GoalsAndHabitsRepository,
    private val aiChatRepository: AiChatRepository? = null
) : LocalAiEngine {

    private val json = Json { prettyPrint = false; encodeDefaults = true }

    override suspend fun processUserMessage(
        userMessage: String,
        history: List<AiConversationMessageEntity>,
        permissions: AiChatContextPermissions,
        currency: CurrencyUnit,
        configuredModelPath: String
    ): AiAssistantResponse {
        var finalResponse: AiAssistantResponse? = null
        streamUserMessage(
            conversationId = history.firstOrNull()?.conversationId ?: -1L,
            conversationSummary = "",
            userMessage = userMessage,
            history = history,
            permissions = permissions,
            currency = currency,
            configuredModelPath = configuredModelPath,
            runtimeConfig = LlmRuntimeConfig()
        ).collect { event ->
            when (event) {
                is AiTurnStreamEvent.Finished -> finalResponse = event.response
                is AiTurnStreamEvent.Cancelled -> {
                    finalResponse = AiAssistantResponse(
                        textFa = event.partialText.ifBlank { "تولید پاسخ متوقف شد." },
                        engineSource = AiEngineSource.LOCAL_LLM
                    )
                }
                else -> Unit
            }
        }
        return finalResponse ?: AiAssistantResponse(
            textFa = "پاسخی دریافت نشد.",
            engineSource = AiEngineSource.DETERMINISTIC
        )
    }

    override fun streamUserMessage(
        conversationId: Long,
        conversationSummary: String,
        userMessage: String,
        history: List<AiConversationMessageEntity>,
        permissions: AiChatContextPermissions,
        currency: CurrencyUnit,
        configuredModelPath: String,
        runtimeConfig: LlmRuntimeConfig
    ): Flow<AiTurnStreamEvent> = flow {
        val today = JalaliCalendar.todayEpochDay()
        val todayJalali = JalaliCalendar.epochDayToJalali(today)

        val financialCategories = financeRepository.getCategoriesSync()
        val allIncomes = if (permissions.allowFinance) financeRepository.getAllIncomeSync() else emptyList()
        val allExpenses = if (permissions.allowFinance) financeRepository.getAllExpensesSync() else emptyList()
        val allDebts = if (permissions.allowFinance) financeRepository.getDebtsReceivablesSync() else emptyList()
        val monthBudget = if (permissions.allowFinance) {
            financeRepository.getOverallMonthBudgetSync(todayJalali.year, todayJalali.month)?.limitRial ?: 0L
        } else 0L

        val report = financialAnalysisEngine.analyzeMonth(
            jalaliYear = todayJalali.year,
            jalaliMonth = todayJalali.month,
            todayEpochDay = today,
            incomes = allIncomes,
            expenses = allExpenses,
            categories = financialCategories,
            overallMonthlyBudgetRial = monthBudget,
            currency = currency
        )

        val normalized = normalizeInput(userMessage)
        val allTasks = if (permissions.allowTasks) plannerRepository.getAllTasksSync() else emptyList()
        val taskCategories = plannerRepository.getTaskCategoriesSync()
            .ifEmpty { com.example.core.database.DatabaseSeeder.DEFAULT_TASK_CATEGORIES }
        val unfinishedPast = if (permissions.allowTasks) {
            plannerRepository.getUnfinishedPastTasksSync(today)
        } else emptyList()

        // 0. Check if this is clearly an open-ended general knowledge / coding / educational / translation / multi-turn question.
        // If so, DO NOT allow deterministic personal app rules to hijack it.
        val isGeneralPurpose = isExplicitGeneralPurposeQuestion(normalized)

        if (!isGeneralPurpose) {
            // A. Greetings & Help
            if (isGreetingOrHelp(normalized)) {
                val todayPending = allTasks.count { it.dueEpochDay == today && !it.isCompleted }
                val todayExp = allExpenses.filter { it.epochDay == today }.fold(0L) { acc, e ->
                    PersianNumberFormatter.safeAdd(acc, e.amountRial)
                }
                val modelStatus = languageModelEngine.inspectModelStatus(configuredModelPath)
                val modelReady = modelStatus is LocalModelStatus.Available
                val reply = buildString {
                    append("سلام! من دستیار هوشمند آفلاین زندگی‌یار هستم.\n")
                    if (permissions.allowTasks || permissions.allowFinance) {
                        append("\nخلاصه امروز شما:\n")
                        if (permissions.allowTasks) {
                            append("• کارهای باقی‌مانده امروز: ${PersianNumberFormatter.toPersianDigits(todayPending)} مورد\n")
                        }
                        if (permissions.allowFinance) {
                            append("• هزینه امروز: ${PersianNumberFormatter.formatMoney(todayExp, currency)}\n")
                        }
                    }
                    append("\nمی‌توانید:\n")
                    if (modelReady) {
                        append("• هر سؤال علمی، آموزشی، برنامه‌نویسی، ترجمه یا تحلیلی بپرسید\n")
                    }
                    append("• هزینه یا درآمد ثبت کنید (مثلاً: «دویست هزار تومان ناهار خرج کردم»)\n")
                    append("• کار و زمان‌بندی ثبت کنید (مثلاً: «فردا ساعت ۱۰ جلسه دارم»)")
                }
                emit(
                    AiTurnStreamEvent.Finished(
                        AiAssistantResponse(textFa = reply, engineSource = AiEngineSource.DETERMINISTIC)
                    )
                )
                return@flow
            }

            // B. Personal financial queries & transactions
            val isPersonalFinanceQuery = (normalized.contains("چقدر") || normalized.contains("بودجه") ||
                normalized.contains("پس انداز") || normalized.contains("پسانداز") ||
                normalized.contains("غیرضروری") || normalized.contains("بدهی") ||
                normalized.contains("قسط") || normalized.contains("اقساط") ||
                normalized.contains("طلب") || normalized.contains("وضعیت مالی")) &&
                !normalized.contains("چیست") && !normalized.contains("تفاوت")

            if (isPersonalFinanceQuery && !permissions.allowFinance && !normalized.contains("درآمد و")) {
                emit(
                    AiTurnStreamEvent.Finished(
                        AiAssistantResponse(
                            textFa = "دسترسی دستیار به داده‌های مالی غیرفعال است. از تنظیمات بالای گفتگو دسترسی «امور مالی» را روشن کنید.",
                            engineSource = AiEngineSource.DETERMINISTIC
                        )
                    )
                )
                return@flow
            }

            if (normalized.contains("امروز") && isPersonalFinanceQuery &&
                (normalized.contains("خرج") || normalized.contains("هزینه") || normalized.contains("درآمد"))
            ) {
                val todayExp = allExpenses.filter { it.epochDay == today }.fold(0L) { acc, e ->
                    PersianNumberFormatter.safeAdd(acc, e.amountRial)
                }
                val todayInc = allIncomes.filter { it.epochDay == today }.fold(0L) { acc, i ->
                    PersianNumberFormatter.safeAdd(acc, i.amountRial)
                }
                val reply = "گزارش مالی امروز (${JalaliCalendar.formatFullPersianDate(today)}):\n" +
                    "• درآمد امروز: ${PersianNumberFormatter.formatMoney(todayInc, currency)}\n" +
                    "• هزینه امروز: ${PersianNumberFormatter.formatMoney(todayExp, currency)}\n" +
                    "• سهمیه مجاز روزانه باقی‌مانده: ${PersianNumberFormatter.formatMoney(report.remainingDailyBudgetRial, currency)}"
                emit(AiTurnStreamEvent.Finished(AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)))
                return@flow
            }

            val hasMoneyDigitOrWord = Regex("""\d+|هزار|میلیون|میلیارد|تومان|تومن|ریال""").containsMatchIn(normalized)
            if ((normalized.contains("بدهی") || normalized.contains("قسط") || normalized.contains("اقساط") || normalized.contains("طلب")) &&
                (!hasMoneyDigitOrWord || isPersonalFinanceQuery)
            ) {
                val activeDebts = allDebts.filter {
                    !it.isSettled && (it.type == DebtType.DEBT.name || it.type == DebtType.INSTALLMENT.name)
                }
                val activeReceivables = allDebts.filter {
                    !it.isSettled && it.type == DebtType.RECEIVABLE.name
                }
                val debtSum = activeDebts.fold(0L) { acc, d ->
                    PersianNumberFormatter.safeAdd(acc, (d.totalAmountRial - d.paidAmountRial).coerceAtLeast(0L))
                }
                val recSum = activeReceivables.fold(0L) { acc, d ->
                    PersianNumberFormatter.safeAdd(acc, (d.totalAmountRial - d.paidAmountRial).coerceAtLeast(0L))
                }

                val reply = if (activeDebts.isEmpty() && activeReceivables.isEmpty()) {
                    "در حال حاضر بدهی، قسط یا طلب تسویه‌نشده‌ای در دفتر مالی ثبت نشده است."
                } else {
                    buildString {
                        append("وضعیت بدهی‌ها، اقساط و مطالبات فعال:\n")
                        append("• مجموع بدهی و اقساط: ${PersianNumberFormatter.formatMoney(debtSum, currency)} (${PersianNumberFormatter.toPersianDigits(activeDebts.size)} مورد)\n")
                        append("• مجموع مطالبات: ${PersianNumberFormatter.formatMoney(recSum, currency)} (${PersianNumberFormatter.toPersianDigits(activeReceivables.size)} مورد)\n")
                        val upcoming = activeDebts.sortedBy { it.dueEpochDay }.take(3)
                        if (upcoming.isNotEmpty()) {
                            append("\nنزدیک‌ترین سررسیدها:\n")
                            upcoming.forEach { item ->
                                val rem = (item.totalAmountRial - item.paidAmountRial).coerceAtLeast(0L)
                                append("• ${item.title}: ${PersianNumberFormatter.formatMoney(rem, currency)} (${JalaliCalendar.epochDayToJalali(item.dueEpochDay).formatLong()})\n")
                            }
                        }
                    }.trim()
                }
                emit(AiTurnStreamEvent.Finished(AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)))
                return@flow
            }

            val financialResponse = financialAnalysisEngine.parseTransactionOrQuery(
                userMessage = userMessage,
                todayEpochDay = today,
                defaultCurrency = currency,
                categories = financialCategories,
                report = report
            )
            if (financialResponse != null) {
                emit(AiTurnStreamEvent.Finished(financialResponse))
                return@flow
            }

            // C. Personal Task Queries
            val isTaskQuery = (normalized.contains("کار") || normalized.contains("وظیفه") || normalized.contains("وظایف") || normalized.contains("تسک") || normalized.contains("برنامه")) &&
                (normalized.contains("چه") || normalized.contains("چیا") || normalized.contains("کدام") || normalized.contains("چند") || normalized.contains("لیست") || normalized.contains("؟") || normalized.contains("?")) &&
                !normalized.contains("برنامه ریزی") && !normalized.contains("برنامه بچین") && !normalized.contains("تنظیم کن") && !normalized.contains("مرتب کن")

            if (isTaskQuery) {
                if (!permissions.allowTasks) {
                    emit(
                        AiTurnStreamEvent.Finished(
                            AiAssistantResponse(
                                textFa = "دسترسی دستیار به وظایف غیرفعال است. از تنظیمات گفتگو دسترسی «وظایف» را روشن کنید.",
                                engineSource = AiEngineSource.DETERMINISTIC
                            )
                        )
                    )
                    return@flow
                }
                val targetDay = when {
                    normalized.contains("پس فردا") || normalized.contains("پسفردا") -> today + 2L
                    normalized.contains("فردا") -> today + 1L
                    else -> today
                }
                if (normalized.contains("عقب افتاده") || normalized.contains("ناتمام") || normalized.contains("گذشته")) {
                    val reply = if (unfinishedPast.isEmpty()) {
                        "عالی است! هیچ کار عقب‌افتاده‌ای از روزهای قبل ندارید."
                    } else {
                        buildString {
                            append("کارهای عقب‌افتاده (${PersianNumberFormatter.toPersianDigits(unfinishedPast.size)} مورد):\n")
                            unfinishedPast.take(6).forEachIndexed { idx, t ->
                                append("${PersianNumberFormatter.toPersianDigits(idx + 1)}. ${t.title} (${JalaliCalendar.epochDayToJalali(t.dueEpochDay).formatLong()})\n")
                            }
                            append("\nبرای زمان‌بندی بنویسید: «کارهای عقب‌افتاده را مرتب کن».")
                        }.trim()
                    }
                    emit(AiTurnStreamEvent.Finished(AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)))
                    return@flow
                }

                val dayTasks = allTasks.filter { it.dueEpochDay == targetDay }.sortedBy { it.startMinuteOfDay }
                val dayLabel = when (targetDay) {
                    today -> "امروز"
                    today + 1L -> "فردا"
                    else -> "پس‌فردا"
                }
                val reply = if (dayTasks.isEmpty()) {
                    "برای $dayLabel هنوز کاری ثبت نشده است."
                } else {
                    buildString {
                        append("برنامه $dayLabel (${JalaliCalendar.formatFullPersianDate(targetDay)}):\n")
                        dayTasks.forEachIndexed { idx, t ->
                            val status = if (t.isCompleted) "✓ " else ""
                            append("${PersianNumberFormatter.toPersianDigits(idx + 1)}. $status${t.title} — ساعت ${PersianNumberFormatter.formatTime(t.startMinuteOfDay)} (${PersianNumberFormatter.formatDurationMinutes(t.durationMinutes)})\n")
                        }
                    }.trim()
                }
                emit(AiTurnStreamEvent.Finished(AiAssistantResponse(reply, AiEngineSource.DETERMINISTIC)))
                return@flow
            }

            // D. Personal Scheduling Proposals
            val scheduleProposal = planningEngine.parseAndBuildProposal(
                userMessage = userMessage,
                todayEpochDay = today,
                wakeUpMinute = 480,
                existingTasksForDay = { day -> allTasks.filter { it.dueEpochDay == day } },
                unfinishedPastTasks = unfinishedPast,
                categories = taskCategories
            )
            if (scheduleProposal != null) {
                val payload = AiActionPayload(actionType = "SCHEDULE_PREVIEW", schedule = scheduleProposal)
                emit(
                    AiTurnStreamEvent.Finished(
                        AiAssistantResponse(
                            textFa = scheduleProposal.summaryFa,
                            engineSource = AiEngineSource.DETERMINISTIC,
                            actionPayload = payload,
                            structuredJson = json.encodeToString(payload)
                        )
                    )
                )
                return@flow
            }

            // E. Weekly Personal Summary & Personal Goal/Habit Recommendations
            val goals = if (permissions.allowGoals) goalsAndHabitsRepository.getGoalsSync() else emptyList()
            val habits = if (permissions.allowHabits) goalsAndHabitsRepository.getHabitsSync() else emptyList()
            val habitRecords = if (permissions.allowHabits) goalsAndHabitsRepository.getHabitRecordsSync() else emptyList()

            if (normalized.contains("گزارش هفته") || normalized.contains("خلاصه هفته") || normalized.contains("عملکرد هفته")) {
                val weekly = recommendationEngine.generateWeeklySummary(
                    todayEpochDay = today,
                    tasks = allTasks,
                    incomes = allIncomes,
                    expenses = allExpenses,
                    habitRecords = habitRecords,
                    currency = currency
                )
                emit(AiTurnStreamEvent.Finished(AiAssistantResponse(weekly.summaryTextFa, AiEngineSource.DETERMINISTIC)))
                return@flow
            }

            if (normalized.contains("اهدافم") || normalized.contains("عادت") || normalized.contains("پیشنهاد برای برنامه") || normalized.contains("بهره وری من")) {
                val recs = recommendationEngine.generateRecommendations(
                    todayEpochDay = today,
                    tasks = allTasks,
                    goals = goals,
                    habits = habits,
                    habitRecords = habitRecords,
                    financialReport = report,
                    currency = currency
                )
                val text = buildString {
                    append("تحلیل و پیشنهادهای شخصی‌سازی‌شده بر اساس داده‌های محلی شما:\n")
                    recs.forEachIndexed { idx, rec ->
                        append("${PersianNumberFormatter.toPersianDigits(idx + 1)}. [${rec.categoryTag}] ${rec.title}\n${rec.detail}\n\n")
                    }
                }.trim()
                emit(AiTurnStreamEvent.Finished(AiAssistantResponse(text, AiEngineSource.DETERMINISTIC)))
                return@flow
            }
        }

        // 1. Local Document Knowledge Retrieval (RAG)
        val passages = if (permissions.useKnowledgeDocuments) {
            documentKnowledgeEngine.searchRelevantPassages(userMessage, maxResults = 3)
        } else emptyList()
        val citations = passages.map {
            DocumentCitation(
                documentId = it.documentId,
                documentTitle = it.documentTitle,
                pageNumber = it.pageNumber,
                excerptPreview = it.content.take(180)
            )
        }

        // 2. Active Conversation Context & Token Windowing (strictly scoped to conversationId)
        val effectiveSummary = conversationSummary.ifBlank {
            if (conversationId > 0L) aiChatRepository?.getConversationSync(conversationId)?.summaryText.orEmpty() else ""
        }
        val effectiveSummarizedUpToId = if (conversationId > 0L) {
            aiChatRepository?.getConversationSync(conversationId)?.summarizedUpToMessageId ?: 0L
        } else 0L

        val systemInstruction = buildGeneralSystemInstruction(
            today = today,
            runtimeConfig = runtimeConfig,
            permissions = permissions,
            todayTaskCount = allTasks.count { it.dueEpochDay == today && !it.isCompleted },
            report = report,
            currency = currency,
            passages = passages
        )

        val contextWindow = ConversationContextManager.prepareContextWindow(
            activeConversationId = conversationId,
            existingSummary = effectiveSummary,
            summarizedUpToMessageId = effectiveSummarizedUpToId,
            allMessagesInConversation = history,
            currentUserPrompt = userMessage,
            contextSizeTokens = runtimeConfig.contextSizeTokens,
            reservedResponseTokens = runtimeConfig.responseLength.maxTokensHint,
            systemInstructionTokens = ConversationContextManager.estimateTokens(systemInstruction)
        )

        if (conversationId > 0L && contextWindow.updatedSummaryText != null && contextWindow.updatedSummarizedUpToId != null) {
            aiChatRepository?.updateConversationSummary(
                conversationId = conversationId,
                summaryText = contextWindow.updatedSummaryText,
                upToMessageId = contextWindow.updatedSummarizedUpToId
            )
        }

        val fullSystemPromptWithMemory = buildString {
            append(systemInstruction)
            if (contextWindow.conversationSummary.isNotBlank()) {
                append("\n\n[خلاصه پیام‌های قبلی این گفتگو (حافظه محلی)]:\n")
                append(contextWindow.conversationSummary)
            }
            if (contextWindow.includedRecentMessages.isNotEmpty()) {
                append("\n\n[تاریخچه اخیر همین گفتگو]:\n")
                contextWindow.includedRecentMessages.forEach { msg ->
                    val role = if (msg.sender == "USER") "کاربر" else "دستیار"
                    append("$role: ${msg.content.take(500)}\n")
                }
            }
        }

        // 3. Open-Ended Inference via Official LiteRT-LM Local LLM
        val modelStatus = languageModelEngine.inspectModelStatus(configuredModelPath)
        var llmErrorMessage: String? = null

        if (modelStatus is LocalModelStatus.Available) {
            var completedResponse: AiAssistantResponse? = null
            var wasCancelled = false
            var cancelledText = ""

            languageModelEngine.streamResponse(
                modelPath = modelStatus.filePath,
                conversationKey = conversationId,
                prompt = userMessage,
                history = contextWindow.includedRecentMessages,
                systemContext = fullSystemPromptWithMemory,
                config = runtimeConfig
            ).collect { event ->
                when (event) {
                    is LlmStreamEvent.Started -> {
                        emit(AiTurnStreamEvent.Streaming("", event.backendLabel, citations))
                    }
                    is LlmStreamEvent.Token -> {
                        emit(AiTurnStreamEvent.Streaming(event.accumulated, "", citations))
                    }
                    is LlmStreamEvent.Completed -> {
                        val citationPayload = if (citations.isNotEmpty()) {
                            json.encodeToString(AiActionPayload(actionType = "NONE", citations = citations))
                        } else null
                        completedResponse = AiAssistantResponse(
                            textFa = event.fullText,
                            engineSource = AiEngineSource.LOCAL_LLM,
                            actionPayload = if (citations.isNotEmpty()) AiActionPayload("NONE", citations = citations) else null,
                            structuredJson = citationPayload,
                            citations = citations,
                            latencyMs = event.latencyMs,
                            tokensPerSecond = event.tokensPerSecond,
                            backendUsed = event.backendLabel
                        )
                    }
                    is LlmStreamEvent.Cancelled -> {
                        wasCancelled = true
                        cancelledText = event.partialText
                    }
                    is LlmStreamEvent.Error -> {
                        llmErrorMessage = event.messageFa
                    }
                }
            }

            if (wasCancelled) {
                emit(AiTurnStreamEvent.Cancelled(cancelledText))
                return@flow
            }
            completedResponse?.let {
                emit(AiTurnStreamEvent.Finished(it))
                return@flow
            }
        }

        // 4. Honest Document Search Fallback (if user imported PDF/TXT and no LLM generated an answer)
        if (passages.isNotEmpty()) {
            val ragText = buildString {
                append("نتیجه جستجوی مستقیم در اسناد محلی شما")
                if (llmErrorMessage != null) append(" (خطای مدل زبانی: $llmErrorMessage)")
                append(":\n\n")
                passages.forEachIndexed { idx, p ->
                    append("${PersianNumberFormatter.toPersianDigits(idx + 1)}. منبع «${p.documentTitle}» (صفحه ${PersianNumberFormatter.toPersianDigits(p.pageNumber)}):\n")
                    append(p.content)
                    append("\n\n")
                }
                append("توجه: این بخش عیناً از اسناد واردشده استخراج شده است و پاسخ مدل زبانی نیست.")
            }.trim()
            val payload = AiActionPayload(actionType = "NONE", citations = citations)
            emit(
                AiTurnStreamEvent.Finished(
                    AiAssistantResponse(
                        textFa = ragText,
                        engineSource = AiEngineSource.DOCUMENT_RAG,
                        actionPayload = payload,
                        structuredJson = json.encodeToString(payload),
                        citations = citations
                    )
                )
            )
            return@flow
        }

        // 5. Honest Model-Unavailable Notice (NEVER fabricate fake canned answers for general questions!)
        val statusReason = (modelStatus as? LocalModelStatus.Unavailable)?.reasonFa
        val explanation = buildString {
            if (llmErrorMessage != null) {
                append("اجرای مدل زبانی محلی با خطا متوقف شد:\n$llmErrorMessage\n\n")
                append("می‌توانید از بخش «مدیریت مدل هوش مصنوعی» وضعیت حافظه، CPU/GPU یا سلامت فایل مدل را بررسی کنید.")
            } else {
                append("برای پاسخ طبیعی به پرسش‌های عمومی، علمی، ریاضی، برنامه‌نویسی، ترجمه و گفتگوی آزاد، باید یک فایل مدل زبانی آفلاین (فرمت .litertlm مثل Qwen2.5-1.5B یا Gemma-4-E2B) در دستگاه وارد و بارگذاری شود.\n\n")
                if (!statusReason.isNullOrBlank()) {
                    append("وضعیت فعلی: $statusReason\n\n")
                }
                append("برنامه ۱۰۰٪ آفلاین است و از سرور ابری استفاده نمی‌کند. روی دکمه «مدیریت مدل آفلاین» بزنید تا فایل مدل خود را وارد کنید.")
            }
        }
        emit(
            AiTurnStreamEvent.Finished(
                AiAssistantResponse(
                    textFa = explanation,
                    engineSource = AiEngineSource.DETERMINISTIC,
                    requiresModelSetup = true
                )
            )
        )
    }

    private fun buildGeneralSystemInstruction(
        today: Long,
        runtimeConfig: LlmRuntimeConfig,
        permissions: AiChatContextPermissions,
        todayTaskCount: Int,
        report: FinancialAnalysisReport,
        currency: CurrencyUnit,
        passages: List<RetrievedDocumentPassage>
    ): String = buildString {
        appendLine("You are a capable, knowledgeable, thoughtful and helpful AI assistant named زندگی‌یار AI (ZendegiYar AI).")
        appendLine("You can discuss any general subject, answer open-ended questions, explain complex concepts step by step, solve math problems, write and debug code, translate languages, write letters/articles, brainstorm ideas, and assist with daily planning and personal finance.")
        appendLine("Primary language: Persian (فارسی). Write fluent, natural Persian with proper RTL structure unless the user explicitly asks for another language or translation.")
        appendLine("Understand the user's actual intent rather than relying on predefined commands. Provide direct, well-structured answers with headings, lists, and fenced code blocks where useful.")
        appendLine("Response style preference: ${runtimeConfig.responseLength.instructionFa}")
        appendLine("When uncertain, state uncertainty honestly without inventing facts. You operate 100% offline on the user's Android device: never claim live internet access, current news, or live prices.")
        appendLine("For personal app actions (saving tasks or financial transactions), always ask user confirmation instead of claiming changes were saved automatically.")
        appendLine("Current Jalali date: ${JalaliCalendar.formatFullPersianDate(today)}.")

        if (permissions.allowTasks || permissions.allowFinance) {
            append("Optional user context (only mention if relevant to user's question): ")
            if (permissions.allowTasks) append("Pending tasks today=$todayTaskCount. ")
            if (permissions.allowFinance) {
                append("Monthly income=${PersianNumberFormatter.formatMoney(report.totalIncomeRial, currency)}, ")
                append("Monthly expense=${PersianNumberFormatter.formatMoney(report.totalExpenseRial, currency)}.")
            }
            appendLine()
        }

        if (passages.isNotEmpty()) {
            appendLine("\n[اطلاعات استخراج‌شده از اسناد محلی کاربر — در پاسخ بین اطلاعات سند (با ذکر نام سند و صفحه) و دانش عمومی خود تفکیک کن]:")
            passages.forEach { p ->
                appendLine("--- منبع: ${p.documentTitle} (صفحه ${p.pageNumber}) ---")
                appendLine(p.content)
            }
        }
    }

    private fun normalizeInput(raw: String): String {
        return PersianNumberFormatter.toEnglishDigits(raw)
            .replace("ي", "ی")
            .replace("ك", "ک")
            .replace("\u200c", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun isExplicitGeneralPurposeQuestion(norm: String): Boolean {
        val generalMarkers = listOf(
            "چیست", "چیه", "چرا ", "تفاوت ", "فرق ", "تعریف ", "مفهوم ", "تاریخچه",
            "کوانتوم", "فیزیک", "ریاضی", "مشتق", "انتگرال", "جبر", "شیمی", "زیست",
            "مسئله ریاضی", "مرحله به مرحله", "گام به گام", "از صفر",
            "kotlin", "کاتلین", "python", "پایتون", "java", "جاوا", "کد ", "دیباگ", "خطای کد",
            "اپلیکیشن اندروید", "برنامه ساده", "برنامه نویسی",
            "ترجمه", "به انگلیسی", "به فارسی", "بنویس", "حرفه ای تر", "بازنویسی", "ایمیل رسمی", "دعوت نامه", "مقاله",
            "یادگیری زبان", "زبان انگلیسی", "30 روزه", "۳۰ روزه",
            "کسب و کار", "کسب وکار", "کسبوکار", "ایده ", "پیشنهاد بده", "معرفی کن", "تورم", "توضیح بده", "شرح بده",
            "مقایسه کن", "تحلیل کن", "در پیام قبلی", "پیام قبل", "درباره چه موضوعی", "صحبت کردیم", "ادامه بده",
            "هوش مصنوعی", "یادگیری ماشین"
        )
        return generalMarkers.any { norm.contains(it) }
    }

    private fun isGreetingOrHelp(norm: String): Boolean {
        val cleaned = norm.replace(Regex("""[!.؟?]"""), "").trim()
        val exactGreetings = setOf(
            "سلام", "درود", "خوبی", "سلام خوبی", "صبح بخیر", "عصر بخیر", "شب بخیر",
            "کمک", "راهنما", "چیکار میکنی", "چکار میکنی", "چه کارهایی میکنی"
        )
        if (cleaned in exactGreetings) return true
        return cleaned.startsWith("سلام ") && cleaned.length <= 20 &&
            !cleaned.contains("تومان") && !cleaned.contains("ساعت") && !cleaned.contains("خرج")
    }
}
