package com.example.core.common

import java.util.Calendar
import java.util.TimeZone

data class JalaliDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
) : Comparable<JalaliDate> {
    override fun compareTo(other: JalaliDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun formatNumeric(persianDigits: Boolean = true): String {
        val raw = "%04d/%02d/%02d".format(year, month, day)
        return if (persianDigits) PersianNumberFormatter.toPersianDigits(raw) else raw
    }

    fun formatLong(persianDigits: Boolean = true): String {
        val monthName = JalaliCalendar.monthName(month)
        val dayStr = if (persianDigits) PersianNumberFormatter.toPersianDigits(day.toString()) else day.toString()
        val yearStr = if (persianDigits) PersianNumberFormatter.toPersianDigits(year.toString()) else year.toString()
        return "$dayStr $monthName $yearStr"
    }
}

data class GregorianDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
) {
    fun formatNumeric(): String = "%04d-%02d-%02d".format(year, month, day)
}

/**
 * Pure Kotlin, offline Solar Hijri (Jalali) <-> Gregorian converter and EpochDay calculator.
 * Uses the standard 33-year/2820-year astronomical-aligned arithmetic algorithm (Kazimierz / Roozbeh).
 */
object JalaliCalendar {

    private val PERSIAN_MONTHS = listOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    private val PERSIAN_WEEKDAYS = listOf(
        "شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه"
    )

    private val GREGORIAN_MONTHS_FA = listOf(
        "ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
        "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"
    )

    private const val MILLIS_PER_DAY = 86_400_000L

    fun monthName(month: Int): String = PERSIAN_MONTHS.getOrElse(month - 1) { "" }

    fun gregorianMonthNameFa(month: Int): String = GREGORIAN_MONTHS_FA.getOrElse(month - 1) { "" }

    fun weekdayNameFromEpochDay(epochDay: Long): String {
        // 1970-01-01 (epochDay = 0) was Thursday (پنجشنبه = index 5 in شنبه..جمعه)
        val index = (((epochDay + 5L) % 7L + 7L) % 7L).toInt()
        return PERSIAN_WEEKDAYS[index]
    }

    /**
     * Index 0 = شنبه (Saturday) ... 6 = جمعه (Friday)
     */
    fun persianWeekdayIndex(epochDay: Long): Int {
        return (((epochDay + 5L) % 7L + 7L) % 7L).toInt()
    }

    fun todayEpochDay(timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        return gregorianToEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun currentMinuteOfDay(timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone)
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun epochDayToMillisStartOfDay(epochDay: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val g = epochDayToGregorian(epochDay)
        val cal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, g.year)
            set(Calendar.MONTH, g.month - 1)
            set(Calendar.DAY_OF_MONTH, g.day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun epochDayAndMinuteToMillis(
        epochDay: Long,
        minuteOfDay: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val g = epochDayToGregorian(epochDay)
        val cal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, g.year)
            set(Calendar.MONTH, g.month - 1)
            set(Calendar.DAY_OF_MONTH, g.day)
            set(Calendar.HOUR_OF_DAY, (minuteOfDay / 60).coerceIn(0, 23))
            set(Calendar.MINUTE, (minuteOfDay % 60).coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun isJalaliLeapYear(jy: Int): Boolean {
        val breaks = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
            1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
        )
        var jp = breaks[0]
        var jump = 0
        for (i in 1 until breaks.size) {
            val jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            jp = jm
        }
        var n = jy - jp
        if (jump - n < 6) {
            n = n - jump + ((jump + 4) / 33) * 33
        }
        var leap = (((n + 1) % 33) - 1) % 4
        if (leap == -1) leap = 4
        return leap == 0
    }

    fun jalaliMonthLength(jy: Int, jm: Int): Int {
        return when {
            jm <= 6 -> 31
            jm <= 11 -> 30
            isJalaliLeapYear(jy) -> 30
            else -> 29
        }
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): GregorianDate {
        val jyAdj = jy + 1595
        var days = -355668 + (365 * jyAdj) + ((jyAdj / 33) * 8) + (((jyAdj % 33) + 3) / 4) + jd +
            if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            gy += 100 * (--days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val salA = intArrayOf(
            0, 31, if ((gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 0
        while (gm < 13 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return GregorianDate(gy, gm, gd)
    }

    fun gregorianToEpochDay(year: Int, month: Int, day: Int): Long {
        val y = year.toLong()
        val m = month.toLong()
        val d = day.toLong()
        var total = 365L * y
        if (y >= 0) {
            total += (y + 3) / 4 - (y + 99) / 100 + (y + 399) / 400
        } else {
            total -= y / -4 - y / -100 + y / -400
        }
        total += (367 * m - 362) / 12
        total += d - 1
        if (m > 2) {
            total--
            val isLeap = (y % 4 == 0L && y % 100 != 0L) || (y % 400 == 0L)
            if (!isLeap) total--
        }
        return total - 719528L
    }

    fun epochDayToGregorian(epochDay: Long): GregorianDate {
        var zeroDay = epochDay + 719528L
        zeroDay -= 60
        var adjust = 0L
        if (zeroDay < 0) {
            val adjustCycles = (zeroDay + 1) / 146097L - 1
            adjust = adjustCycles * 400
            zeroDay += -adjustCycles * 146097L
        }
        var yearEst = (400 * zeroDay + 591) / 146097L
        var doyEst = zeroDay - (365 * yearEst + yearEst / 4 - yearEst / 100 + yearEst / 400)
        if (doyEst < 0) {
            yearEst--
            doyEst = zeroDay - (365 * yearEst + yearEst / 4 - yearEst / 100 + yearEst / 400)
        }
        yearEst += adjust
        val marchDoy0 = doyEst.toInt()
        val marchMonth0 = (marchDoy0 * 5 + 2) / 153
        val month = (marchMonth0 + 2) % 12 + 1
        val dom = marchDoy0 - (marchMonth0 * 306 + 5) / 10 + 1
        yearEst += marchMonth0 / 10
        return GregorianDate(yearEst.toInt(), month, dom)
    }

    fun epochDayToJalali(epochDay: Long): JalaliDate {
        val g = epochDayToGregorian(epochDay)
        return gregorianToJalali(g.year, g.month, g.day)
    }

    fun jalaliToEpochDay(jy: Int, jm: Int, jd: Int): Long {
        val g = jalaliToGregorian(jy, jm, jd)
        return gregorianToEpochDay(g.year, g.month, g.day)
    }

    fun jalaliMonthRangeEpochDays(jy: Int, jm: Int): LongRange {
        val start = jalaliToEpochDay(jy, jm, 1)
        val len = jalaliMonthLength(jy, jm)
        val end = start + len - 1
        return start..end
    }

    fun jalaliYearRangeEpochDays(jy: Int): LongRange {
        val start = jalaliToEpochDay(jy, 1, 1)
        val endDay = if (isJalaliLeapYear(jy)) 30 else 29
        val end = jalaliToEpochDay(jy, 12, endDay)
        return start..end
    }

    fun formatFullPersianDate(epochDay: Long): String {
        val j = epochDayToJalali(epochDay)
        val weekday = weekdayNameFromEpochDay(epochDay)
        return "$weekday، ${j.formatLong(persianDigits = true)}"
    }

    fun formatGregorianCompact(epochDay: Long): String {
        val g = epochDayToGregorian(epochDay)
        return "${g.day} ${gregorianMonthNameFa(g.month)} ${g.year}"
    }
}
