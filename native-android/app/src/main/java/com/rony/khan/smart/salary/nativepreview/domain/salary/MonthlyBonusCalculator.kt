package com.rony.khan.smart.salary.nativepreview.domain.salary

import java.time.LocalDate
import java.time.YearMonth

data class MonthlyBonusSettings(
    val attendanceBonus: Double = 0.0,
    val shiftBonus: Double = 0.0,
    val festivalMonths: String = "",
    val festivalBonus: Double = 0.0
)

data class MonthlyWorkCalendar(
    val workingDates: List<String>,
    val fridays: Int,
    val fridayOvertimeDays: Int,
    val officialHolidayDays: Int,
    val otherHolidayDays: Int,
    val weeklyOffDays: Int,
    val calendarDays: Int
) {
    val holidayDays: Int
        get() = officialHolidayDays + otherHolidayDays + weeklyOffDays
}

data class MonthlyBonusResult(
    val leaveDays: Int,
    val absentDays: Int,
    val dutyDays: Int,
    val workingDays: Int,
    val recordedWorkdays: Int,
    val recordedCalendarDays: Int,
    val remainingWorkdays: Int,
    val isComplete: Boolean,
    val attendanceBonus: Double,
    val shiftBonus: Double,
    val festivalBonus: Double,
    val calendar: MonthlyWorkCalendar
)

/**
 * Port of production monthWorkCalendar() + monthlyAutoBonuses().
 * Inputs are the saved daily records for the selected month and the user's bonus settings.
 */
object MonthlyBonusCalculator {
    private const val WORK = "কাজ"
    private const val LEAVE = "ছুটি"
    private const val ABSENT = "অনুপস্থিত"
    private const val ABSENT_ALT = "অনুপস্থিতি"
    private const val OFFICIAL_HOLIDAY = "সরকারি ছুটি"
    private const val WEEKLY_OFF = "সাপ্তাহিক ছুটি"
    private const val OTHER_HOLIDAY = "অন্যান্য ছুটি"

    fun calculate(
        year: Int,
        month: Int,
        entries: List<DailyEntry>,
        settings: MonthlyBonusSettings
    ): MonthlyBonusResult {
        require(month in 1..12) { "month must be 1..12" }
        val yearMonth = YearMonth.of(year, month)
        val days = yearMonth.lengthOfMonth()
        val byDate = entries.mapNotNull { entry ->
            runCatching { LocalDate.parse(entry.date) }.getOrNull()
                ?.takeIf { it.year == year && it.monthValue == month }
                ?.let { it.toString() to entry }
        }.toMap()

        val workingDates = mutableListOf<String>()
        var fridays = 0
        var official = 0
        var weekly = 0
        var other = 0
        var fridayOvertime = 0

        for (day in 1..days) {
            val date = yearMonth.atDay(day)
            val key = date.toString()
            val status = byDate[key]?.status.orEmpty()
            val isFriday = date.dayOfWeek.value == 5
            if (isFriday) fridays++

            when (status) {
                OFFICIAL_HOLIDAY -> { official++; continue }
                WEEKLY_OFF -> { weekly++; continue }
                LEAVE, OTHER_HOLIDAY -> { other++; continue }
            }

            if (isFriday) {
                val entry = byDate[key]
                if (entry != null && status == WORK && entry.overtimeHours > 0.0) {
                    workingDates += key
                    fridayOvertime++
                }
                continue
            }
            workingDates += key
        }

        val calendar = MonthlyWorkCalendar(
            workingDates = workingDates,
            fridays = fridays,
            fridayOvertimeDays = fridayOvertime,
            officialHolidayDays = official,
            otherHolidayDays = other,
            weeklyOffDays = weekly,
            calendarDays = days
        )

        val recordedDates = entries.mapNotNull { entry ->
            runCatching { LocalDate.parse(entry.date) }.getOrNull()
                ?.takeIf { it.year == year && it.monthValue == month }
                ?.toString()
        }.toSet()
        val recordedWorkdays = workingDates.count { it in byDate }
        val recordedCalendarDays = recordedDates.size
        val remainingWorkdays = (workingDates.size - recordedWorkdays).coerceAtLeast(0)
        val complete = remainingWorkdays == 0
        val eligible = entries.filter { it.date in workingDates }
        val leaveDays = eligible.count { it.status == LEAVE }
        val absentDays = eligible.count { it.status == ABSENT || it.status == ABSENT_ALT }
        val dutyDays = eligible.count { it.status == WORK }
        val workingDays = workingDates.size

        val attendanceRate = settings.attendanceBonus.takeIf { it.isFinite() } ?: 0.0
        val shiftRate = settings.shiftBonus.takeIf { it.isFinite() } ?: 0.0
        val attendance = if (complete && attendanceRate != 0.0 && absentDays == 0 && leaveDays <= 1) {
            attendanceRate
        } else 0.0

        val shiftPenalty = if (workingDays > 0) {
            kotlin.math.abs(shiftRate) / workingDays * (leaveDays + absentDays)
        } else 0.0
        val shift = if (complete && shiftRate != 0.0 && workingDays > 0) {
            kotlin.math.sign(shiftRate) *
                maxOf(0.0, kotlin.math.floor((kotlin.math.abs(shiftRate) - shiftPenalty) * 100.0 + 0.5) / 100.0)
        } else 0.0

        val festivalSet = settings.festivalMonths
            .map { char -> if (char in '০'..'৯') ('0'.code + (char.code - '০'.code)).toChar() else char }
            .joinToString("")
            .split(',', '،', ' ', '\n', '\t')
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 1..12 }
            .toSet()
        val festivalAmount = settings.festivalBonus.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val festival = if (complete && month in festivalSet) festivalAmount else 0.0

        return MonthlyBonusResult(
            leaveDays = leaveDays,
            absentDays = absentDays,
            dutyDays = dutyDays,
            workingDays = workingDays,
            recordedWorkdays = recordedWorkdays,
            recordedCalendarDays = recordedCalendarDays,
            remainingWorkdays = remainingWorkdays,
            isComplete = complete,
            attendanceBonus = attendance,
            shiftBonus = shift,
            festivalBonus = festival,
            calendar = calendar
        )
    }
}
