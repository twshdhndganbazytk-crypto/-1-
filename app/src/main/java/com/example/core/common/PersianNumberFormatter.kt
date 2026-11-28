package com.example.core.common

enum class CurrencyUnit(val code: String, val labelFa: String) {
    TOMAN("TOMAN", "تومان"),
    RIAL("RIAL", "ریال")
}

/**
 * Exact integer-only Persian formatting and Rial/Toman arithmetic utilities.
 * All monetary storage uses canonical Long Rial to eliminate floating-point errors.
 */
object PersianNumberFormatter {

    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val ARABIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch in '0'..'9' -> sb.append(PERSIAN_DIGITS[ch - '0'])
                ch == ',' -> sb.append('٬')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toPersianDigits(number: Int): String = toPersianDigits(number.toString())

    fun toPersianDigits(number: Long): String = toPersianDigits(number.toString())

    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val pIdx = PERSIAN_DIGITS.indexOf(ch)
            val aIdx = ARABIC_DIGITS.indexOf(ch)
            when {
                pIdx >= 0 -> sb.append(('0' + pIdx))
                aIdx >= 0 -> sb.append(('0' + aIdx))
                ch == '٬' || ch == ',' -> {} // strip grouping separators
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Formats integer with Persian thousand separators (٬) and Persian digits.
     */
    fun formatGroupedInteger(value: Long, persianDigits: Boolean = true): String {
        val negative = value < 0
        val absStr = kotlin.math.abs(value).toString()
        val sb = StringBuilder()
        var count = 0
        for (i in absStr.length - 1 downTo 0) {
            sb.append(absStr[i])
            count++
            if (count % 3 == 0 && i != 0) {
                sb.append(',')
            }
        }
        val formatted = (if (negative) "-" else "") + sb.reverse().toString()
        return if (persianDigits) toPersianDigits(formatted) else formatted
    }

    /**
     * Overflow-safe Long addition saturating at Long.MAX_VALUE / Long.MIN_VALUE.
     */
    fun safeAdd(a: Long, b: Long): Long {
        return try {
            Math.addExact(a, b)
        } catch (_: ArithmeticException) {
            if (a >= 0L && b >= 0L) Long.MAX_VALUE else Long.MIN_VALUE
        }
    }

    /**
     * Overflow-safe Long multiplication saturating at Long.MAX_VALUE / Long.MIN_VALUE.
     */
    fun safeMultiply(a: Long, b: Long): Long {
        return try {
            Math.multiplyExact(a, b)
        } catch (_: ArithmeticException) {
            if ((a >= 0L) == (b >= 0L)) Long.MAX_VALUE else Long.MIN_VALUE
        }
    }

    /**
     * Exact overflow-free integer percentage using BigInteger intermediate scaling.
     */
    fun safePercent(part: Long, total: Long): Int {
        if (total <= 0L) return 0
        val scaled = java.math.BigInteger.valueOf(part)
            .multiply(java.math.BigInteger.valueOf(100L))
            .divide(java.math.BigInteger.valueOf(total))
        return scaled.toLong().coerceIn(-100L, 100L).toInt()
    }

    /**
     * Converts canonical Rial integer into the user's preferred currency display (Toman = Rial / 10).
     */
    fun rialToDisplayAmount(amountRial: Long, currency: CurrencyUnit): Long {
        return when (currency) {
            CurrencyUnit.TOMAN -> amountRial / 10L
            CurrencyUnit.RIAL -> amountRial
        }
    }

    /**
     * Converts user input in selected currency into canonical Long Rial without Long wraparound.
     */
    fun inputAmountToRial(inputAmount: Long, currency: CurrencyUnit): Long {
        return when (currency) {
            CurrencyUnit.TOMAN -> safeMultiply(inputAmount, 10L)
            CurrencyUnit.RIAL -> inputAmount
        }
    }

    fun formatMoney(amountRial: Long, currency: CurrencyUnit, showUnit: Boolean = true): String {
        val displayVal = rialToDisplayAmount(amountRial, currency)
        val grouped = formatGroupedInteger(displayVal, persianDigits = true)
        return if (showUnit) "$grouped ${currency.labelFa}" else grouped
    }

    fun formatCompactMoney(amountRial: Long, currency: CurrencyUnit): String {
        val displayVal = rialToDisplayAmount(amountRial, currency)
        val absVal = kotlin.math.abs(displayVal)
        val sign = if (displayVal < 0) "-" else ""
        return when {
            absVal >= 1_000_000_000L -> {
                val whole = absVal / 1_000_000_000L
                val frac = (absVal % 1_000_000_000L) / 100_000_000L
                val num = if (frac > 0) "${toPersianDigits(whole)}.${toPersianDigits(frac)}" else toPersianDigits(whole)
                "$sign$num میلیارد ${currency.labelFa}"
            }
            absVal >= 1_000_000L -> {
                val whole = absVal / 1_000_000L
                val frac = (absVal % 1_000_000L) / 100_000L
                val num = if (frac > 0) "${toPersianDigits(whole)}.${toPersianDigits(frac)}" else toPersianDigits(whole)
                "$sign$num میلیون ${currency.labelFa}"
            }
            absVal >= 1_000L -> {
                val whole = absVal / 1_000L
                "$sign${toPersianDigits(whole)} هزار ${currency.labelFa}"
            }
            else -> "$sign${toPersianDigits(absVal)} ${currency.labelFa}"
        }
    }

    fun formatTime(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        val h = clamped / 60
        val m = clamped % 60
        return toPersianDigits("%02d:%02d".format(h, m))
    }

    fun formatDurationMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return when {
            h > 0 && m > 0 -> "${toPersianDigits(h)} ساعت و ${toPersianDigits(m)} دقیقه"
            h > 0 -> "${toPersianDigits(h)} ساعت"
            else -> "${toPersianDigits(m)} دقیقه"
        }
    }

    fun formatPercent(percent: Int): String = "${toPersianDigits(percent.coerceIn(0, 100))}٪"

    fun parsePositiveLong(rawInput: String): Long? {
        val cleaned = toEnglishDigits(rawInput).filter { it.isDigit() }
        if (cleaned.isEmpty()) return null
        return cleaned.toLongOrNull()
    }
}
