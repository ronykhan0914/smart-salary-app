package com.ronykhan.smart.salary.salary

import com.ronykhan.smart.salary.data.DailyRecord
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sign

/**
 * মূল অ্যাপের (index.html) বেতন-অংশের ডাটা মডেল ও সূত্র হুবহু:
 * getU()/saveSal() কাঠামো, calcR(), monthWorkCalendar(),
 * monthlyAutoBonuses(), histAutoTotal(), totalsCard()।
 */

/** বেতন কাঠামো + বোনাস/কর্তন সেটিংস (মূল u.e + adj/attB/shiftB/…) */
data class SalaryStructureData(
    val basic: Double = 0.0, val house: Double = 0.0, val medical: Double = 0.0,
    val travel: Double = 0.0, val food: Double = 0.0, val adj: Double = 0.0,
    val attB: Double = 0.0, val shiftB: Double = 0.0,
    val festivalBonus: Double = 0.0, val festivalMonths: String = "",
    val fundDed: Double = 0.0, val busDed: Double = 0.0
) {
    /** ratesOf(): sal = সব উপাদানের যোগ + adj */
    val total: Double get() = basic + house + medical + travel + food + adj
    /** ratesOf(): perDay = sal/30 */
    val perDay: Double get() = total / 30.0
    /** ratesOf(): rate = basic/208*2 */
    val otRate: Double get() = SalaryCalculator.otRate(basic)

    companion object {
        /** সংরক্ষিত কাঠামো না থাকলে মোট বেতন থেকে বিভাজন (গ্রেড ক্যালকুলেটরের সূত্র) */
        fun fromTotal(total: Double): SalaryStructureData {
            val s = SalaryCalculator.structureFromTotal(total)
            return SalaryStructureData(s.basic, s.house, s.medical, s.travel, s.food)
        }
    }
}

/** অফিসভিত্তিক নাইট/টিফিন বিলের সহজ সূত্র। */
data class NightTiffinRule(
    val shift: String,
    val bill: String,
    val condition: String,
    val hours: Double,
    val maxHours: Double = hours,
    val amount: Double,
    val note: String = ""
)

fun defaultNightTiffinRules() = listOf(
    NightTiffinRule("General", "tiffin", "eq", 5.0, amount = 22.0),
    NightTiffinRule("General", "night", "eq", 7.0, amount = 100.0),
    NightTiffinRule("B", "night", "min", 1.0, amount = 45.0)
)

/**
 * সংরক্ষিত মাসিক বেতন রেকর্ড (মূল rec_ তালিকার একটি সারি)।
 * tAuto=true: স্বয়ংক্রিয় হিসাব (saveMonth v:2); false: হাতে প্রাপ্ত মোড।
 * manualFields=true হলে বিস্তারিত ক্ষেত্রসহ calcR() সূত্র।
 */
data class MonthlyRecord(
    val y: Int, val m: Int,
    val pay: Double = 0.0, val fund: Double = 0.0,
    val oh: Double? = null, val otRate: Double? = null,
    val sal: Double = 0.0, val bonus: Double = 0.0, val shift: Double = 0.0,
    val festival: Double = 0.0, val tn: Double = 0.0, val ot: Double = 0.0,
    val transport: Double = 0.0, val tAuto: Boolean = true,
    val manualFields: Boolean = false,
    val arrears: Double = 0.0, val adjustment: Double = 0.0,
    val maternityAdjustment: Double = 0.0, val relativeDed: Double = 0.0,
    val loan: Double = 0.0, val qs: Double = 0.0, val qsDed: Double = 0.0,
    val advance: Double = 0.0, val absenceDed: Double = 0.0,
    val incomeTax: Double = 0.0, val stamp: Double = 0.0, val unpaidDed: Double = 0.0,
    val manualPay: Double? = null
) {
    val key: String get() = "$y-${m.toString().padStart(2, '0')}"
}

/** ছুটির রেকর্ড (মূল leave_ তালিকা: {id, serial, type, dates, reason}) */
data class LeaveRecord(
    val id: String, val serial: Int, val type: String,
    val dates: List<String>, val reason: String = ""
)

/** ছুটির একটি তারিখ (মূল leaveAllDates(): manual + দৈনিক ইনপুট থেকে auto) */
data class LeaveDateEntry(
    val date: String, val type: String, val reason: String = "",
    val recordId: String? = null, val serial: Int? = null, val auto: Boolean = false
)

object SalaryLogic {

    fun monthRecords(all: List<DailyRecord>, ym: YearMonth): List<DailyRecord> =
        all.filter { it.date.startsWith(ym.toString()) }.sortedBy { it.date }

    private fun isFriday(date: String): Boolean =
        runCatching { LocalDate.parse(date).dayOfWeek.value == 5 }.getOrDefault(false)

    fun dayResult(r: DailyRecord, st: SalaryStructureData,
                  rules: List<NightTiffinRule>? = null): SalaryCalculator.DayResult =
        SalaryCalculator.dayCalc(r.status, isFriday(r.date), r.overtimeHours, r.shift,
            st.perDay, st.otRate, rules)

    // ---------- monthWorkCalendar() হুবহু ----------
    data class WorkCalendar(
        val calendarDays: Int, val fridays: Int, val workingDates: List<String>,
        val officialHolidayDays: Int, val otherHolidayDays: Int, val weeklyOffDays: Int,
        val officialHolidayCount: Int, val otherHolidayCount: Int
    ) {
        val workingDays: Int get() = workingDates.size
        val holidayDays: Int get() = officialHolidayCount + otherHolidayCount
    }

    fun workCalendar(
        all: List<DailyRecord>, ym: YearMonth,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet()
    ): WorkCalendar {
        val entries = monthRecords(all, ym)
        val byDate = entries.associateBy { it.date }
        val dim = ym.lengthOfMonth()
        val working = mutableListOf<String>()
        var fridays = 0; var official = 0; var other = 0; var weekly = 0
        for (d in 1..dim) {
            val date = ym.atDay(d).toString()
            val friday = ym.atDay(d).dayOfWeek.value == 5
            val entry = byDate[date]; val status = entry?.status ?: ""
            if (friday) fridays++
            if (status == "সরকারি ছুটি") { official++; continue }
            if (status == "সাপ্তাহিক ছুটি") { weekly++; continue }
            if (status == "ছুটি" || status == "অন্যান্য ছুটি") { other++; continue }
            if (friday) {
                if (entry != null && status == "কাজ" && entry.overtimeHours > 0) working.add(date)
                continue
            }
            working.add(date)
        }
        // সরকারি/অন্যান্য ছুটির ক্যালেন্ডার (calendar_holidays) যোগ হলে কার্যদিবস থেকে বাদ;
        // শুক্রবারে পড়া ছুটি গণনায় আসে না (মূল override হুবহু)।
        val officialSet = officialHolidays.filter { it.startsWith(ym.toString()) }.toSet() +
            entries.filter { it.status == "সরকারি ছুটি" }.map { it.date }
        val otherSet = otherHolidays.filter { it.startsWith(ym.toString()) && it !in officialSet }.toSet()
        val countable = { s: Set<String> -> s.count { !isFriday(it) } }
        val holidays = officialSet + otherSet
        return WorkCalendar(
            calendarDays = dim, fridays = fridays,
            workingDates = working.filter { it !in holidays },
            officialHolidayDays = official, otherHolidayDays = other, weeklyOffDays = weekly,
            officialHolidayCount = countable(officialSet),
            otherHolidayCount = countable(otherSet)
        )
    }

    // ---------- monthlyAutoBonuses() হুবহু ----------
    data class AutoBonuses(
        val isComplete: Boolean, val workingDays: Int, val recordedWorkdays: Int,
        val recordedCalendarDays: Int, val remainingWorkdays: Int,
        val leaveDays: Int, val absentDays: Int, val dutyDays: Int,
        val attendanceBonus: Double, val shiftBonus: Double, val festivalBonus: Double,
        val calendar: WorkCalendar
    )

    fun autoBonuses(
        all: List<DailyRecord>, ym: YearMonth, st: SalaryStructureData,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet()
    ): AutoBonuses {
        val cal = workCalendar(all, ym, officialHolidays, otherHolidays)
        val entries = monthRecords(all, ym)
        val byDate = entries.associateBy { it.date }
        val recordedWorkdays = cal.workingDates.count { byDate.containsKey(it) }
        val remaining = max(0, cal.workingDates.size - recordedWorkdays)
        val isComplete = remaining == 0
        val eligible = entries.filter { it.date in cal.workingDates }
        val leaveDays = eligible.count { it.status == "ছুটি" }
        val absentDays = eligible.count { it.status == "অনুপস্থিত" || it.status == "অনুপস্থিতি" }
        val dutyDays = eligible.count { it.status == "কাজ" }
        val workingDays = cal.workingDates.size
        val attendanceBonus =
            if (isComplete && st.attB != 0.0 && absentDays == 0 && leaveDays <= 1) st.attB else 0.0
        val shiftPenalty =
            if (workingDays > 0) abs(st.shiftB) / workingDays * (leaveDays + absentDays) else 0.0
        val shiftBonus = if (isComplete && st.shiftB != 0.0 && workingDays > 0)
            st.shiftB.sign * max(0.0, round((abs(st.shiftB) - shiftPenalty) * 100) / 100) else 0.0
        val festivalMonths = st.festivalMonths
            .map { c -> if (c in '০'..'৯') ('0' + (c - '০')) else c }.joinToString("")
            .split(Regex("[,،\\s]+")).mapNotNull { it.toIntOrNull() }.filter { it in 1..12 }
        val festivalBonus =
            if (isComplete && ym.monthValue in festivalMonths) max(0.0, st.festivalBonus) else 0.0
        return AutoBonuses(
            isComplete, workingDays, recordedWorkdays, entries.size, remaining,
            leaveDays, absentDays, dutyDays, attendanceBonus, shiftBonus, festivalBonus, cal
        )
    }

    // ---------- histAutoTotal() হুবহু ----------
    data class HistAuto(
        val base: Double, val rate: Double, val ot: Double, val tn: Double,
        val gross: Double, val fund: Double, val bus: Double,
        val att: Double, val shift: Double, val festival: Double,
        val bonuses: AutoBonuses, val total: Double
    )

    fun histAutoTotal(
        all: List<DailyRecord>, ym: YearMonth, oh: Double, fund: Double,
        st: SalaryStructureData, rateOverride: Double = 0.0,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet()
    ): HistAuto {
        val base = st.total
        val rate = if (rateOverride != 0.0) rateOverride else st.otRate
        val b = autoBonuses(all, ym, st, officialHolidays, otherHolidays)
        val tn = monthRecords(all, ym).sumOf { it.tiffin + it.night }
        val ot = oh * rate
        val bus = st.busDed
        val gross = base + b.attendanceBonus + b.shiftBonus + b.festivalBonus + tn + ot
        val total = gross - fund - bus
        return HistAuto(base, rate, ot, tn, gross, fund, bus,
            b.attendanceBonus, b.shiftBonus, b.festivalBonus, b, round(total * 100) / 100)
    }

    /** calcR() হুবহু (manualFields ও সাধারণ শাখা) */
    fun calcMonthly(r: MonthlyRecord, st: SalaryStructureData): MonthlyRecord {
        if (r.manualFields) {
            val sal = r.sal
            val ot = (r.oh ?: 0.0) * st.otRate
            val fund = max(0.0, r.fund)
            val extraAdd = r.arrears + max(0.0, r.adjustment)
            val extraDed = r.relativeDed + r.loan + r.qsDed + r.maternityAdjustment +
                r.advance + r.absenceDed + r.incomeTax + r.stamp + r.unpaidDed +
                max(0.0, -r.adjustment)
            val add = r.bonus + r.shift + r.festival + ot + extraAdd
            val ded = fund + r.transport + extraDed
            val formulaPay = sal + add - ded
            return r.copy(ot = ot, pay = r.manualPay ?: formulaPay)
        }
        if (!r.tAuto) return r // হাতে প্রাপ্ত মোড: pay যেমন লেখা তেমনই
        return r
    }

    // ---------- totalsCard() হুবহু ----------
    data class DutySummary(
        val workDays: Int, val shiftA: Int, val shiftB: Int, val shiftGeneral: Int,
        val offLeave: Int, val absent: Int, val weeklyOff: Int, val fridayEntries: Int,
        val otHours: Double, val ot3: Int, val ot55: Int, val ot5: Int, val otOther: Int,
        val wage: Double, val otRate: Double, val otMoney: Double,
        val tiffin: Double, val night: Double,
        val overtimeBreakdown: List<Pair<Double, Int>> = emptyList()
    ) { val totalPay: Double get() = wage + otMoney + tiffin + night }

    fun dutySummary(records: List<DailyRecord>, st: SalaryStructureData,
                     rules: List<NightTiffinRule>? = null): DutySummary {
        var wage = 0.0; var ot = 0.0; var oh = 0.0; var ti = 0.0; var ni = 0.0
        var abs = 0; var leave = 0; var weekly = 0; var fridayDays = 0
        val shifts = mutableMapOf("A" to 0, "B" to 0, "Off" to 0, "General" to 0)
        var c3 = 0; var c55 = 0; var c5 = 0; var cOther = 0
        records.forEach { e ->
            val c = dayResult(e, st, rules)
            wage += c.wage; ot += c.ot; oh += e.overtimeHours; ti += c.tiffin; ni += c.night
            if (e.status == "অনুপস্থিত" || e.status == "অনুপস্থিতি") abs++
            if (e.status == "ছুটি") leave++
            if (e.status == "সাপ্তাহিক ছুটি") weekly++
            if (shifts.containsKey(e.shift) && e.status == "কাজ")
                shifts[e.shift] = (shifts[e.shift] ?: 0) + 1
            if (isFriday(e.date)) fridayDays++
            when (e.overtimeHours) {
                3.0 -> c3++; 5.5 -> c55++; 5.0 -> c5++
                else -> if (e.overtimeHours > 0) cOther++
            }
        }
        val breakdown = records.asSequence().map { it.overtimeHours }
            .filter { it > 0.0 }.groupingBy { it }.eachCount()
            .toList().sortedBy { it.first }
        return DutySummary(
            workDays = records.count { it.status == "কাজ" },
            shiftA = shifts["A"] ?: 0, shiftB = shifts["B"] ?: 0,
            shiftGeneral = shifts["General"] ?: 0,
            offLeave = (shifts["Off"] ?: 0) + leave,
            absent = abs, weeklyOff = weekly, fridayEntries = fridayDays,
            otHours = oh, ot3 = c3, ot55 = c55, ot5 = c5, otOther = cOther,
            wage = wage, otRate = st.otRate, otMoney = ot, tiffin = ti, night = ni,
            overtimeBreakdown = breakdown
        )
    }

    // ---------- leaveAllDates() হুবহু ----------
    fun leaveAllDates(manual: List<LeaveRecord>, daily: List<DailyRecord>): List<LeaveDateEntry> {
        val map = LinkedHashMap<String, LeaveDateEntry>()
        manual.forEach { r ->
            r.dates.forEach { d ->
                map[d] = LeaveDateEntry(d, r.type, r.reason, r.id, r.serial, auto = false)
            }
        }
        daily.forEach { e ->
            val type = when (e.status) {
                "ছুটি" -> e.leaveType ?: "leave"
                "অনুপস্থিত", "অনুপস্থিতি" -> "absence"
                else -> null
            }
            if (type != null && e.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && e.date !in map) {
                map[e.date] = LeaveDateEntry(
                    e.date, type, "ইনপুট সেকশন থেকে স্বয়ংক্রিয়", auto = true)
            }
        }
        return map.values.sortedBy { it.date }
    }

    fun leaveLabel(type: String): String = when (type) {
        "illness" -> "অসুস্থতা ছুটি"; "leave" -> "নৈমিত্তিক ছুটি"
        "compensatory" -> "কম্পেনসেটরি ছুটি"; "earned" -> "অর্জিত ছুটি"
        "unpaid" -> "বিনা বেতন ছুটি"; "umrah" -> "উমরাহ হজ্জ্ব ছুটি"
        "special" -> "স্পেশাল ছুটি"; "absence" -> "অনুপস্থিতি"
        "other" -> "অন্যান্য কারণ"
        else -> "পূর্বের রেকর্ড"
    }
}
