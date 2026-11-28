package com.example.core.ai

import com.example.core.common.JalaliCalendar
import com.example.core.common.PersianNumberFormatter
import com.example.core.database.TaskCategoryEntity
import com.example.core.database.TaskEntity
import com.example.core.database.TaskPriority
import kotlin.math.max

/**
 * Deterministic, genuine local planning engine for Persian scheduling commands,
 * conflict detection, realistic buffer estimation, and rescheduling unfinished tasks.
 */
class DeterministicLocalPlanningEngine : LocalPlanningEngine {

    override fun detectConflicts(
        candidateStartMinute: Int,
        candidateDurationMinutes: Int,
        existingTasks: List<TaskEntity>,
        ignoreTaskId: Long
    ): List<ScheduleConflict> {
        val candEnd = candidateStartMinute + candidateDurationMinutes
        return existingTasks
            .filter { it.id != ignoreTaskId }
            .mapNotNull { task ->
                val taskStart = task.startMinuteOfDay
                val taskEnd = task.startMinuteOfDay + task.durationMinutes
                val overlapStart = max(candidateStartMinute, taskStart)
                val overlapEnd = minOf(candEnd, taskEnd)
                if (overlapStart < overlapEnd) {
                    ScheduleConflict(task, overlapStart, overlapEnd)
                } else {
                    null
                }
            }
    }

    override fun suggestSlotForTask(
        desiredStartMinute: Int,
        durationMinutes: Int,
        existingTasks: List<TaskEntity>,
        wakeUpMinute: Int
    ): Int {
        val sorted = existingTasks.sortedBy { it.startMinuteOfDay }
        var cursor = max(desiredStartMinute, wakeUpMinute)
        for (task in sorted) {
            val taskStart = task.startMinuteOfDay
            val taskEnd = task.startMinuteOfDay + task.durationMinutes
            if (cursor + durationMinutes <= taskStart) {
                return cursor
            }
            if (cursor < taskEnd) {
                cursor = taskEnd + 15 // 15 min realistic transition buffer
            }
        }
        return cursor.coerceAtMost(23 * 60 - durationMinutes.coerceAtMost(180))
    }

    override fun parseAndBuildProposal(
        userMessage: String,
        todayEpochDay: Long,
        wakeUpMinute: Int,
        existingTasksForDay: (Long) -> List<TaskEntity>,
        unfinishedPastTasks: List<TaskEntity>,
        categories: List<TaskCategoryEntity>
    ): ScheduleProposal? {
        val normalized = normalizePlanningText(userMessage)

        val generalNonCalendarMarkers = listOf(
            "kotlin", "کاتلین", "python", "پایتون", "جاوا", "برنامه نویسی", "کد ", "اپلیکیشن",
            "نرم افزار", "یادگیری زبان", "زبان انگلیسی", "30 روزه", "۳۰ روزه",
            "چیست", "چرا ", "تفاوت ", "توضیح بده", "یاد بده", "آموزش ",
            "ترجمه", "مقاله", "دعوت نامه", "ایمیل رسمی", "تاریخچه", "ایده کسب", "کسب وکار", "کسب و کار",
            "رژیم غذایی", "پیام قبلی", "درباره چه موضوعی", "مسئله ریاضی"
        )
        if (generalNonCalendarMarkers.any { normalized.contains(it) }) return null

        val isTaskListQuestion = (normalized.contains("چه کار") || normalized.contains("چیا") || normalized.contains("کدام") ||
            normalized.contains("لیست") || normalized.contains("بگو") || normalized.contains("نشان") ||
            normalized.contains("؟") || normalized.contains("?")) &&
            !normalized.contains("برنامه ریزی") && !normalized.contains("برنامه بچین") &&
            !normalized.contains("تنظیم کن") && !normalized.contains("مرتب کن") && !normalized.contains("اضافه کن")
        if (isTaskListQuestion) return null

        val planningKeywords = listOf(
            "برنامه ریزی", "برنامه روز", "برنامه فردا", "برنامه امروز", "برنامه بچین", "برنامه تنظیم",
            "برایم برنامه", "زمانبندی", "زمان بندی", "بیدار", "ساعت", "دقیقه",
            "وقت آزاد", "کار دارم", "مطالعه دارم", "تسک", "وظیفه",
            "اضافه کن", "ثبت کن", "بذار", "جلسه", "ورزش", "قرار", "مرتب کن", "عقب افتاده"
        )
        if (planningKeywords.none { normalized.contains(it) }) return null

        val targetDay = when {
            normalized.contains("پس فردا") || normalized.contains("پسفردا") -> todayEpochDay + 2L
            normalized.contains("فردا") -> todayEpochDay + 1L
            else -> todayEpochDay
        }

        val existing = existingTasksForDay(targetDay)

        // Rescheduling request for overdue/unfinished tasks
        if (normalized.contains("عقب افتاده") || normalized.contains("ناتمام") || normalized.contains("باززمان بندی") || normalized.contains("مرتب کن")) {
            return buildAutoScheduleForDay(
                targetEpochDay = targetDay,
                wakeUpMinute = extractWakeTime(normalized) ?: wakeUpMinute,
                availableMinutes = 240,
                existingTasks = existing,
                unfinishedPastTasks = unfinishedPastTasks,
                categories = categories
            )
        }

        val explicitWakeTime = extractWakeTime(normalized, onlyExplicitWake = true)
        val extractedWakeMinute = explicitWakeTime ?: wakeUpMinute
        val extractedBlocks = extractTaskBlocks(normalized, categories)

        // Handle "من روزانه ۵ ساعت وقت آزاد دارم. برایم برنامه تنظیم کن."
        val freeTimeHours = Regex("""(\d+)\s*ساعت\s*(?:وقت\s*آزاد|زمان\s*آزاد)""")
            .find(normalized)?.groupValues?.get(1)?.toIntOrNull()

        if (extractedBlocks.isEmpty() && freeTimeHours == null) {
            // Try single natural task extraction e.g. "فردا ساعت ۱۰ جلسه دارم" or "یه کار اضافه کن خرید میوه"
            val singleTask = extractSingleNaturalTask(normalized, categories)
            if (singleTask != null) {
                val desiredStart = extractExplicitStartTime(normalized)
                    ?: suggestSlotForTask(extractedWakeMinute, singleTask.durationMinutes, existing, extractedWakeMinute)
                val conflicts = detectConflicts(desiredStart, singleTask.durationMinutes, existing)
                val finalStart = if (conflicts.isNotEmpty()) {
                    suggestSlotForTask(desiredStart, singleTask.durationMinutes, existing, extractedWakeMinute)
                } else {
                    desiredStart
                }
                val conflictNotes = if (conflicts.isNotEmpty()) {
                    listOf("تداخل با «${conflicts.first().existingTask.title}» اصلاح شد و به ساعت ${PersianNumberFormatter.formatTime(finalStart)} منتقل گردید.")
                } else emptyList()

                val proposedItem = ProposedTaskItem(
                    title = singleTask.title,
                    description = "ثبت‌شده از گفتگوی هوشمند آفلاین",
                    dueEpochDay = targetDay,
                    startMinuteOfDay = finalStart,
                    durationMinutes = singleTask.durationMinutes,
                    priorityLevel = singleTask.priorityLevel,
                    categoryId = singleTask.categoryId,
                    hasConflict = conflicts.isNotEmpty(),
                    conflictNote = if (conflicts.isNotEmpty()) "جابجا شده به‌دلیل تداخل" else ""
                )
                val dateLabel = JalaliCalendar.formatFullPersianDate(targetDay)
                val summary = buildString {
                    append("پیش‌نمایش کار جدید برای $dateLabel:\n")
                    append("• ${proposedItem.title} — ساعت ${PersianNumberFormatter.formatTime(finalStart)} (${PersianNumberFormatter.formatDurationMinutes(proposedItem.durationMinutes)})")
                    if (conflictNotes.isNotEmpty()) {
                        append("\n• ${conflictNotes.first()}")
                    }
                    append("\n\nبرای افزودن به تقویم، دکمه «تأیید و ثبت برنامه» را بزنید.")
                }
                return ScheduleProposal(
                    targetEpochDay = targetDay,
                    proposedTasks = listOf(proposedItem),
                    conflictsDetected = conflictNotes,
                    summaryFa = summary
                )
            }

            if (!normalized.contains("برنامه")) return null
        }

        if (extractedBlocks.isEmpty()) {
            val availMinutes = (freeTimeHours ?: 4) * 60
            return buildAutoScheduleForDay(
                targetEpochDay = targetDay,
                wakeUpMinute = extractedWakeMinute,
                availableMinutes = availMinutes,
                existingTasks = existing,
                unfinishedPastTasks = unfinishedPastTasks,
                categories = categories
            )
        }

        val proposed = mutableListOf<ProposedTaskItem>()
        val conflicts = mutableListOf<String>()
        var cursor = extractedWakeMinute

        // Leave a realistic 30-min morning prep block if wake-up time was explicitly specified
        if (explicitWakeTime != null) {
            cursor += 30
        }

        for (block in extractedBlocks) {
            val occupied = existing + proposed.map {
                TaskEntity(
                    title = it.title,
                    dueEpochDay = targetDay,
                    startMinuteOfDay = it.startMinuteOfDay,
                    durationMinutes = it.durationMinutes
                )
            }
            val directConflicts = detectConflicts(cursor, block.durationMinutes, existing)
            val chosenStart = if (directConflicts.isNotEmpty()) {
                val alt = suggestSlotForTask(cursor, block.durationMinutes, occupied, extractedWakeMinute)
                conflicts.add(
                    "تداخل زمانی برای «${block.title}» با «${directConflicts.first().existingTask.title}» شناسایی شد و به ساعت ${PersianNumberFormatter.formatTime(alt)} منتقل گردید."
                )
                alt
            } else {
                suggestSlotForTask(cursor, block.durationMinutes, occupied, extractedWakeMinute)
            }

            proposed.add(
                ProposedTaskItem(
                    title = block.title,
                    description = "پیشنهاد خودکار برنامه‌ریز محلی با در نظر گرفتن زمان استراحت بین کارها",
                    dueEpochDay = targetDay,
                    startMinuteOfDay = chosenStart,
                    durationMinutes = block.durationMinutes,
                    priorityLevel = block.priorityLevel,
                    categoryId = block.categoryId,
                    hasConflict = directConflicts.isNotEmpty(),
                    conflictNote = if (directConflicts.isNotEmpty()) "جابجا شده به‌دلیل تداخل" else ""
                )
            )
            // Realistic break buffer after >= 60m blocks
            val breakMinutes = if (block.durationMinutes >= 90) 20 else 15
            cursor = chosenStart + block.durationMinutes + breakMinutes
        }

        val dateLabel = JalaliCalendar.formatFullPersianDate(targetDay)
        val summary = buildString {
            append("برنامه پیشنهادی برای $dateLabel آماده شد (شروع از ${PersianNumberFormatter.formatTime(extractedWakeMinute)}):\n")
            proposed.forEachIndexed { idx, item ->
                append("${PersianNumberFormatter.toPersianDigits(idx + 1)}. ${item.title} — ساعت ${PersianNumberFormatter.formatTime(item.startMinuteOfDay)} (${PersianNumberFormatter.formatDurationMinutes(item.durationMinutes)})\n")
            }
            if (conflicts.isNotEmpty()) {
                append("\nتداخل‌های اصلاح‌شده:\n")
                conflicts.forEach { append("• $it\n") }
            }
            append("\nبرای ثبت این برنامه در لیست وظایف، دکمه «تأیید و ثبت برنامه» را بزنید.")
        }

        return ScheduleProposal(
            targetEpochDay = targetDay,
            proposedTasks = proposed,
            conflictsDetected = conflicts,
            summaryFa = summary.trim()
        )
    }

    override fun buildAutoScheduleForDay(
        targetEpochDay: Long,
        wakeUpMinute: Int,
        availableMinutes: Int,
        existingTasks: List<TaskEntity>,
        unfinishedPastTasks: List<TaskEntity>,
        categories: List<TaskCategoryEntity>
    ): ScheduleProposal {
        val proposed = mutableListOf<ProposedTaskItem>()
        val rescheduledIds = mutableListOf<Long>()
        var remainingBudget = availableMinutes.coerceIn(60, 720)
        var cursor = wakeUpMinute

        val workCatId = categories.firstOrNull { it.iconKey == "work" }?.id ?: 1L
        val studyCatId = categories.firstOrNull { it.iconKey == "study" }?.id ?: 2L
        val healthCatId = categories.firstOrNull { it.iconKey == "health" }?.id ?: 4L

        // First reschedule high-priority unfinished past tasks
        for (pastTask in unfinishedPastTasks.take(3)) {
            if (remainingBudget < 30) break
            val dur = pastTask.durationMinutes.coerceAtMost(remainingBudget).coerceAtLeast(30)
            val occupied = existingTasks + proposed.map {
                TaskEntity(title = it.title, dueEpochDay = targetEpochDay, startMinuteOfDay = it.startMinuteOfDay, durationMinutes = it.durationMinutes)
            }
            val start = suggestSlotForTask(cursor, dur, occupied, wakeUpMinute)
            proposed.add(
                ProposedTaskItem(
                    title = "${pastTask.title} (باززمان‌بندی)",
                    description = "منتقل‌شده از وظایف ناتمام قبلی بر اساس اولویت",
                    dueEpochDay = targetEpochDay,
                    startMinuteOfDay = start,
                    durationMinutes = dur,
                    priorityLevel = pastTask.priorityLevel,
                    categoryId = pastTask.categoryId ?: workCatId
                )
            )
            rescheduledIds.add(pastTask.id)
            remainingBudget -= dur
            cursor = start + dur + 15
        }

        // Fill remaining free time with balanced focus blocks
        if (remainingBudget >= 90) {
            val focusDur = (remainingBudget * 50) / 100
            val occupied = existingTasks + proposed.map {
                TaskEntity(title = it.title, dueEpochDay = targetEpochDay, startMinuteOfDay = it.startMinuteOfDay, durationMinutes = it.durationMinutes)
            }
            val start1 = suggestSlotForTask(cursor, focusDur, occupied, wakeUpMinute)
            proposed.add(
                ProposedTaskItem(
                    title = "بلوک تمرکز و کار اصلی",
                    description = "اختصاص‌یافته برای پیشبرد اولویت اول روزانه",
                    dueEpochDay = targetEpochDay,
                    startMinuteOfDay = start1,
                    durationMinutes = focusDur,
                    priorityLevel = TaskPriority.HIGH.level,
                    categoryId = workCatId
                )
            )
            remainingBudget -= focusDur
            cursor = start1 + focusDur + 20
        }

        if (remainingBudget >= 45) {
            val studyDur = (remainingBudget * 60) / 100
            val occupied = existingTasks + proposed.map {
                TaskEntity(title = it.title, dueEpochDay = targetEpochDay, startMinuteOfDay = it.startMinuteOfDay, durationMinutes = it.durationMinutes)
            }
            val start2 = suggestSlotForTask(cursor, studyDur, occupied, wakeUpMinute)
            proposed.add(
                ProposedTaskItem(
                    title = "مطالعه و ارتقای مهارت",
                    description = "زمان‌بندی متعادل بر اساس وقت آزاد شما",
                    dueEpochDay = targetEpochDay,
                    startMinuteOfDay = start2,
                    durationMinutes = studyDur,
                    priorityLevel = TaskPriority.NORMAL.level,
                    categoryId = studyCatId
                )
            )
            remainingBudget -= studyDur
            cursor = start2 + studyDur + 15
        }

        if (remainingBudget >= 30) {
            val occupied = existingTasks + proposed.map {
                TaskEntity(title = it.title, dueEpochDay = targetEpochDay, startMinuteOfDay = it.startMinuteOfDay, durationMinutes = it.durationMinutes)
            }
            val start3 = suggestSlotForTask(cursor, 30, occupied, wakeUpMinute)
            proposed.add(
                ProposedTaskItem(
                    title = "تحرک، استراحت فعال و مرور روز",
                    description = "حفظ تعادل انرژی و جمع‌بندی وظایف",
                    dueEpochDay = targetEpochDay,
                    startMinuteOfDay = start3,
                    durationMinutes = 30,
                    priorityLevel = TaskPriority.NORMAL.level,
                    categoryId = healthCatId
                )
            )
        }

        val dateLabel = JalaliCalendar.formatFullPersianDate(targetEpochDay)
        val summary = buildString {
            append("بر اساس ${PersianNumberFormatter.formatDurationMinutes(availableMinutes)} وقت آزاد برای $dateLabel، این برنامه پیشنهادی بدون تداخل طراحی شد:\n")
            proposed.forEachIndexed { idx, item ->
                append("${PersianNumberFormatter.toPersianDigits(idx + 1)}. ${item.title} — ${PersianNumberFormatter.formatTime(item.startMinuteOfDay)} (${PersianNumberFormatter.formatDurationMinutes(item.durationMinutes)})\n")
            }
            append("\nدر صورت تأیید شما، وظایف در تقویم ثبت می‌شوند.")
        }

        return ScheduleProposal(
            targetEpochDay = targetEpochDay,
            proposedTasks = proposed,
            rescheduledTaskIds = rescheduledIds,
            summaryFa = summary.trim()
        )
    }

    private fun normalizePlanningText(raw: String): String {
        var text = PersianNumberFormatter.toEnglishDigits(raw)
            .replace("ي", "ی")
            .replace("ك", "ک")
            .replace("\u200c", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val replacements = listOf(
            "یک ساعت و نیم" to "90 دقیقه",
            "یک و نیم ساعت" to "90 دقیقه",
            "دو ساعت و نیم" to "150 دقیقه",
            "سه ساعت و نیم" to "210 دقیقه",
            "نیم ساعت" to "30 دقیقه",
            "سه ربع" to "45 دقیقه",
            "یک ساعت" to "1 ساعت",
            "دو ساعت" to "2 ساعت",
            "سه ساعت" to "3 ساعت",
            "چهار ساعت" to "4 ساعت",
            "پنج ساعت" to "5 ساعت",
            "شش ساعت" to "6 ساعت"
        )
        for ((src, dst) in replacements) {
            text = text.replace(src, dst)
        }

        val hourWords = mapOf(
            "ساعت یک" to "ساعت 1", "ساعت دو" to "ساعت 2", "ساعت سه" to "ساعت 3",
            "ساعت چهار" to "ساعت 4", "ساعت پنج" to "ساعت 5", "ساعت شش" to "ساعت 6",
            "ساعت هفت" to "ساعت 7", "ساعت هشت" to "ساعت 8", "ساعت نه" to "ساعت 9",
            "ساعت ده" to "ساعت 10", "ساعت یازده" to "ساعت 11", "ساعت دوازده" to "ساعت 12"
        )
        for ((src, dst) in hourWords) {
            text = text.replace(src, dst)
        }
        return text
    }

    private fun extractWakeTime(text: String, onlyExplicitWake: Boolean = false): Int? {
        val wakeRegex = Regex("""(?:بیدار|شروع).*?ساعت\s*(\d{1,2})(?::(\d{1,2}))?|ساعت\s*(\d{1,2})(?::(\d{1,2}))?\s*(?:بیدار|شروع)""")
        val m = wakeRegex.find(text)
        val hour = (m?.groupValues?.get(1)?.takeIf { it.isNotEmpty() } ?: m?.groupValues?.get(3))?.toIntOrNull()
        val minute = (m?.groupValues?.get(2)?.takeIf { it.isNotEmpty() } ?: m?.groupValues?.get(4))?.toIntOrNull() ?: 0
        if (hour != null && hour in 0..23) {
            return hour * 60 + minute.coerceIn(0, 59)
        }
        if (onlyExplicitWake) return null
        val genericTime = Regex("""ساعت\s*(\d{1,2})(?::(\d{1,2}))?""").find(text)
        val gHour = genericTime?.groupValues?.get(1)?.toIntOrNull()
        val gMin = genericTime?.groupValues?.get(2)?.toIntOrNull() ?: 0
        return if (gHour != null && gHour in 4..22) gHour * 60 + gMin.coerceIn(0, 59) else null
    }

    private fun extractExplicitStartTime(text: String): Int? {
        val match = Regex("""ساعت\s*(\d{1,2})(?::(\d{1,2}))?(?:\s*(صبح|ظهر|عصر|بعدازظهر|بعد از ظهر|شب))?""").find(text)
            ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val period = match.groupValues[3]
        if (hour in 1..11 && (period == "عصر" || period == "بعدازظهر" || period == "بعد از ظهر" || period == "شب")) {
            hour += 12
        } else if (hour == 12 && period == "شب") {
            hour = 0
        }
        return if (hour in 0..23) hour * 60 + minute.coerceIn(0, 59) else null
    }

    private data class ParsedBlock(
        val title: String,
        val durationMinutes: Int,
        val priorityLevel: Int,
        val categoryId: Long
    )

    private fun classifyTaskLabel(rawLabel: String, categories: List<TaskCategoryEntity>): Pair<Long, Int> {
        val workCatId = categories.firstOrNull { it.iconKey == "work" }?.id ?: 1L
        val studyCatId = categories.firstOrNull { it.iconKey == "study" }?.id ?: 2L
        val homeCatId = categories.firstOrNull { it.iconKey == "home" }?.id ?: 3L
        val healthCatId = categories.firstOrNull { it.iconKey == "health" }?.id ?: 4L
        val personalCatId = categories.firstOrNull { it.iconKey == "personal" }?.id ?: 6L

        return when {
            rawLabel.contains("کار") || rawLabel.contains("پروژه") || rawLabel.contains("جلسه") || rawLabel.contains("تماس") ->
                workCatId to TaskPriority.HIGH.level
            rawLabel.contains("مطالعه") || rawLabel.contains("درس") || rawLabel.contains("کتاب") || rawLabel.contains("کلاس") ->
                studyCatId to TaskPriority.HIGH.level
            rawLabel.contains("ورزش") || rawLabel.contains("پیاده") || rawLabel.contains("باشگاه") || rawLabel.contains("دکتر") ->
                healthCatId to TaskPriority.NORMAL.level
            rawLabel.contains("خانه") || rawLabel.contains("خرید") || rawLabel.contains("خانواده") ->
                homeCatId to TaskPriority.NORMAL.level
            else -> personalCatId to TaskPriority.NORMAL.level
        }
    }

    private fun extractSingleNaturalTask(text: String, categories: List<TaskCategoryEntity>): ParsedBlock? {
        var durationMin = 60
        val durMatch = Regex("""(\d+)\s*(ساعت|دقیقه)""").find(text)
        if (durMatch != null) {
            val amount = durMatch.groupValues[1].toIntOrNull()
            if (amount != null && amount > 0) {
                durationMin = if (durMatch.groupValues[2] == "ساعت") amount * 60 else amount
            }
        }

        var cleaned = text
            .replace(Regex("""ساعت\s*\d{1,2}(?::\d{1,2})?(?:\s*(?:صبح|ظهر|عصر|بعدازظهر|بعد از ظهر|شب))?"""), " ")
            .replace(Regex("""\d+\s*(?:ساعت|دقیقه)"""), " ")
            .replace(
                Regex("""(?:^|\s)(?:لطفا|لطفاً|امروز|فردا|پس فردا|پسفردا|یه کار|یک کار|کار جدید|یک وظیفه|اضافه کن|ثبت کن|بذار|برای من|برایم|دارم|میخواهم|می خواهم|کنم|بکنم|رو|را)(?=\s|$)"""),
                " "
            )
            .replace(Regex("""[،.!]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (cleaned.length < 2) return null
        val (catId, priority) = classifyTaskLabel(cleaned, categories)
        return ParsedBlock(
            title = cleaned.replaceFirstChar { it.toString() },
            durationMinutes = durationMin.coerceIn(15, 600),
            priorityLevel = priority,
            categoryId = catId
        )
    }

    private fun extractTaskBlocks(text: String, categories: List<TaskCategoryEntity>): List<ParsedBlock> {
        val blocks = mutableListOf<ParsedBlock>()
        val durationRegex = Regex("""(\d+)\s*(ساعت|دقیقه)\s+([^\d،.\n]+?)(?=(?:\s+(?:دارم|میخواهم|می‌خواهم|بخواهم|و|\d)|[،.\n]|$))""")

        for (match in durationRegex.findAll(text)) {
            val amount = match.groupValues[1].toIntOrNull() ?: continue
            val unit = match.groupValues[2]
            val rawLabel = match.groupValues[3]
                .replace(Regex("""(?:^|\s)(?:دارم|میخواهم|می خواهم|بکنم|کنم|انجام بدهم|وقت آزاد|زمان آزاد)(?=\s|$)"""), " ")
                .trim()
            if (rawLabel.isBlank() || rawLabel.contains("آزاد")) continue

            val minutes = if (unit == "ساعت") amount * 60 else amount
            val (catId, priority) = classifyTaskLabel(rawLabel, categories)
            blocks.add(
                ParsedBlock(
                    title = rawLabel.replaceFirstChar { it.toString() },
                    durationMinutes = minutes.coerceIn(15, 600),
                    priorityLevel = priority,
                    categoryId = catId
                )
            )
        }
        return blocks
    }
}
