package com.rony.khan.smart.salary.nativepreview.domain.salary

import java.time.LocalDate

data class SavedSalaryRecord(val year: Int, val month: Int, val pay: Double)

data class SalaryReportPeriod(val label: Int, val amount: Double)

data class ShiftReport(
    val shift: String,
    val days: Int,
    val overtimeHours: Double,
    val overtimeBill: Double,
    val attendanceDays: Int
)

data class SalaryReportSummary(
    val dailyWage: Double,
    val overtimeBill: Double,
    val tiffinAllowance: Double,
    val nightAllowance: Double,
    val totalDailyIncome: Double,
    val overtimeHours: Double,
    val overtimeDays: Int,
    val averageOvertimeHoursPerDay: Double,
    val presentDays: Int,
    val leaveDays: Int,
    val holidayDays: Int,
    val absentDays: Int,
    val attendanceRatePercent: Int,
    val savedSalaryRecordCount: Int,
    val savedSalaryTotal: Double,
    val shifts: List<ShiftReport>,
    val periods: List<SalaryReportPeriod>
)

/**
 * Native port of the filtering and summary arithmetic in production reportsView().
 * This is a report summary, not the app's final monthly net-pay calculation.
 */
object SalaryReportCalculator {
    fun summarize(
        entries: List<DailyEntry>,
        rates: SalaryRates,
        year: Int,
        month: Int? = null,
        shiftFilter: String? = null,
        savedRecords: List<SavedSalaryRecord> = emptyList()
    ): SalaryReportSummary {
        val rows = entries.mapNotNull { entry ->
            val date = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return@mapNotNull null
            if (date.year != year || (month != null && date.monthValue != month)) return@mapNotNull null
            if (shiftFilter != null && shiftFilter != entry.shift) return@mapNotNull null
            entry to DailySalaryCalculator.calculate(entry, rates)
        }

        fun sum(selector: (DailySalary) -> Double): Double = rows.sumOf { selector(it.second) }
        val hours = rows.sumOf { (entry, _) -> entry.overtimeHours.takeIf { it.isFinite() } ?: 0.0 }
        val overtimeDays = rows.count { (entry, _) -> entry.overtimeHours > 0.0 }
        val present = rows.count { it.first.status == "কাজ" || it.first.status == "উপস্থিত" }
        val leave = rows.count { it.first.status == "ছুটি" }
        val holiday = rows.count { it.first.status == "শুক্রবার" || it.first.status == "হলিডে" }
        val absent = rows.count { it.first.status == "অনুপস্থিত" }
        val validAttendanceDays = present + leave + holiday + absent

        val shiftStats = listOf("General", "A", "B").map { shift ->
            val group = rows.filter { it.first.shift == shift }
            ShiftReport(
                shift = shift,
                days = group.size,
                overtimeHours = group.sumOf { it.first.overtimeHours.takeIf { h -> h.isFinite() } ?: 0.0 },
                overtimeBill = group.sumOf { it.second.overtime },
                attendanceDays = group.count { it.first.status == "কাজ" || it.first.status == "উপস্থিত" }
            )
        }

        val periodGroups = if (month == null) {
            (1..12).map { m ->
                SalaryReportPeriod(
                    label = m,
                    amount = rows.filter { runCatching { LocalDate.parse(it.first.date).monthValue == m }.getOrDefault(false) }
                        .sumOf { it.second.total }
                )
            }
        } else {
            rows.groupBy { LocalDate.parse(it.first.date).dayOfMonth }
                .toSortedMap()
                .map { (day, group) -> SalaryReportPeriod(day, group.sumOf { it.second.total }) }
        }

        val matchedSaved = savedRecords.filter {
            it.year == year && (month == null || it.month == month)
        }

        return SalaryReportSummary(
            dailyWage = sum { it.wage },
            overtimeBill = sum { it.overtime },
            tiffinAllowance = sum { it.tiffinAllowance },
            nightAllowance = sum { it.nightAllowance },
            totalDailyIncome = sum { it.total },
            overtimeHours = hours,
            overtimeDays = overtimeDays,
            averageOvertimeHoursPerDay = if (overtimeDays == 0) 0.0 else hours / overtimeDays,
            presentDays = present,
            leaveDays = leave,
            holidayDays = holiday,
            absentDays = absent,
            attendanceRatePercent = if (validAttendanceDays == 0) 0 else (present * 100.0 / validAttendanceDays).toInt(),
            savedSalaryRecordCount = matchedSaved.size,
            savedSalaryTotal = matchedSaved.sumOf { it.pay },
            shifts = shiftStats,
            periods = periodGroups
        )
    }
}
