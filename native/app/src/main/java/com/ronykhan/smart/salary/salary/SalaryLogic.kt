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
    val fundDed: Double = 0.0, val busDed: Double = 0.0,
    /** প্রোফাইলের বকেয়া/কর্তন (মূল u.arrears/u.relativeDed/…): auto-finalize-এ যায় */
    val arrears: Double = 0.0, val relativeDed: Double = 0.0,
    val loan: Double = 0.0, val qsDed: Double = 0.0,
    val maternityAdjustment: Double = 0.0, val advance: Double = 0.0,
    val incomeTax: Double = 0.0, val stamp: Double = 0.0,
    val unpaidDed: Double = 0.0,
    /** মূল u.e-এর বাড়তি উপাদান (৫টি নির্দিষ্টের বাইরে): নাম → টাকা */
    val extraComponents: Map<String, Double> = emptyMap(),
    /** অ্যাকাউন্টের নাইট/টিফিন নিয়ম; null = ডিফল্ট নিয়ম (nightTiffinRulesFor) */
    val nightTiffinRules: List<SalaryCalculator.NightTiffinRule>? = null
) {
    /** adj ছাড়া উপাদানের যোগ (মূল Object.values(u.e) যোগ) */
    val componentSum: Double get() = basic + house + medical + travel + food +
        extraComponents.values.sum()
    /** ratesOf(): sal = সব উপাদানের যোগ + adj */
    val total: Double get() = componentSum + adj
    val effectiveRules: List<SalaryCalculator.NightTiffinRule>
        get() = nightTiffinRules ?: SalaryCalculator.DEFAULT_NIGHT_TIFFIN_RULES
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
    val manualPay: Double? = null,
    /** autoFinalizeCompletedMonths(): মাস শেষে স্বয়ংক্রিয় চূড়ান্ত রেকর্ড */
    val autoFinalized: Boolean = false,
    val ti: Double = 0.0, val ni: Double = 0.0,
    val add: Double = 0.0, val ded: Double = 0.0,
    /**
     * মূল r.adj: auto-finalized রেকর্ডে adjustment-এর ভিতরে থাকা প্রোফাইল
     * সমন্বয়ের snapshot — পুনরায় finalize-এ দ্বিগুণ গণনা ঠেকাতে।
     * পুরোনো/manual রেকর্ডে adjustment না থাকলে adj-ই সমন্বয় (calcR)।
     */
    val adj: Double? = null,
    val v: Int = 0,
    /**
     * হিসাব সংস্করণ (PR #112): নতুন auto-finalized রেকর্ডে 2 — adjustment
     * একবারই যোগ হয়, adj=0। calcVersion ছাড়া পুরোনো auto-finalized
     * রেকর্ড পুনঃহিসাবে বদলায় না।
     */
    val calcVersion: Int = 0,
    /** মূল r.compactHistory: calcR-এর প্রথম শাখা */
    val compactHistory: Boolean = false,
    /** মূল r.e snapshot (auto-finalize-এ কাঠামোর উপাদান) */
    val e: Map<String, Double> = emptyMap(),
    /** মূল r.finalizedAt (ISO instant) */
    val finalizedAt: String? = null,
    /** ক্ষেত্রটি মূল JSON-এ ছিল কি না (calcR/monthMoney-র undefined শর্ত) */
    val hasBonus: Boolean = true, val hasPay: Boolean = true,
    val hasAdjustment: Boolean = true, val hasFund: Boolean = true,
    val hasTransport: Boolean = true, val hasOt: Boolean = true,
    /** মূল r.manualPay === true (হাতে প্রাপ্ত মোডের চিহ্ন; সংখ্যা নয়) */
    val manualPayTrue: Boolean = false,
    /** festival ক্ষেত্র ছিল কি না (slip: r.festival ?? অটো — ০ থাকলেও ০) */
    val hasFestival: Boolean = true,
    /** মূল r.src: 'excel' (hist) / 'slip' (detail) / 'saved' / 'sheet-import' */
    val src: String? = null,
    /** buildDailyPayslipDraft(): প্রাথমিক পে-স্লিপের খসড়া রেকর্ড */
    val draft: Boolean = false,
    val draftReason: String? = null,
    /** saveMonth(): ছুটি/ডিউটি দিনের snapshot */
    val leaveDays: Int? = null, val dutyDays: Int? = null,
    /** সিঙ্কের _ssUpdatedAt (epoch ms); 0 = এখনো stamp হয়নি */
    val updatedAt: Long = 0L
) {
    val key: String get() = "$y-${m.toString().padStart(2, '0')}"
}

/** ছুটির রেকর্ড (মূল leave_ তালিকা: {id, serial, type, dates, reason}) */
data class LeaveRecord(
    val id: String, val serial: Int, val type: String,
    val dates: List<String>, val reason: String = "",
    /** সিঙ্কের _ssUpdatedAt (epoch ms); 0 = এখনো stamp হয়নি */
    val updatedAt: Long = 0L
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

    fun dayResult(r: DailyRecord, st: SalaryStructureData): SalaryCalculator.DayResult =
        SalaryCalculator.dayCalc(r.status, isFriday(r.date), r.overtimeHours, r.shift,
            st.perDay, st.otRate, st.effectiveRules)

    /**
     * মাসের ওভারটাইম ঘণ্টা — চূড়ান্ত override হুবহু (index.html:3626-3632):
     * দৈনিক ইনপুটের কাঁচা oh যোগ >0 হলে তা-ই (অবস্থা যাই হোক, মূলের
     * শেষ সংজ্ঞায় status-শূন্য নেই); নইলে সংরক্ষিত r.oh >0 হলে তা;
     * নইলে আগের শৃঙ্খলা (কার্যকর যোগ, যা তখন ০-ই হবে)।
     */
    fun monthOtHours(all: List<DailyRecord>, ym: YearMonth, rec: MonthlyRecord? = null): Double {
        val daily = monthRecords(all, ym).sumOf { max(0.0, it.overtimeHours) }
        if (daily > 0) return daily
        val saved = rec?.oh?.takeIf { it.isFinite() }?.let { max(0.0, it) } ?: 0.0
        if (saved > 0) return saved
        return monthRecords(all, ym).sumOf {
            SalaryCalculator.effectiveOtHours(it.status, it.overtimeHours) }
    }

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
        // চূড়ান্ত override (index.html:4177-4192): কার্যদিবস = শুক্রবার বাদে
        // সব দিন, শুধু calendar_holidays (official/other) বাদ। দৈনিক status
        // (ছুটি/সরকারি ছুটি/সাপ্তাহিক ছুটি) কার্যদিবস বদলায় না; শুক্রবারে
        // OT থাকলেও তা কার্যদিবস নয়। শুক্রবারে পড়া ছুটি দ্বিতীয়বার বাদ নয়।
        val dim = ym.lengthOfMonth()
        fun valid(date: String): Boolean {
            val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return false
            return YearMonth.from(d) == ym
        }
        val officialSet = officialHolidays.filter { valid(it) }.toSet()
        val otherSet = otherHolidays.filter { valid(it) && it !in officialSet }.toSet()
        val holidays = officialSet + otherSet
        var fridays = 0
        val working = mutableListOf<String>()
        for (d in 1..dim) {
            val date = ym.atDay(d)
            if (date.dayOfWeek.value == 5) { fridays++; continue }
            if (date.toString() in holidays) continue
            working.add(date.toString())
        }
        val officialCount = officialSet.count { !isFriday(it) }
        val otherCount = otherSet.count { !isFriday(it) }
        return WorkCalendar(
            calendarDays = dim, fridays = fridays, workingDates = working,
            officialHolidayDays = officialCount, otherHolidayDays = otherCount,
            weeklyOffDays = 0,
            officialHolidayCount = officialCount, otherHolidayCount = otherCount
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
        val bonuses: AutoBonuses, val total: Double,
        /** কার্যকর OT ঘণ্টা (override-এর পরের oh) */
        val oh: Double = 0.0
    )

    fun histAutoTotal(
        all: List<DailyRecord>, ym: YearMonth, oh: Double, fund: Double,
        st: SalaryStructureData, rateOverride: Double = 0.0,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet()
    ): HistAuto {
        val rate = if (rateOverride != 0.0) rateOverride else st.otRate
        // চূড়ান্ত override (index.html:3541-3546): দৈনিক OT যোগ >0 হলে
        // ফর্মের oh নয়, দৈনিক যোগই কার্যকর ঘণ্টা।
        val dailyHours = monthOtHours(all, ym)
        val effectiveOh = if (dailyHours > 0) dailyHours else oh
        val b = autoBonuses(all, ym, st, officialHolidays, otherHolidays)
        // অনুপস্থিত দিনের বেতন নয় (PR #112): প্রতি অনুপস্থিত দিনে sal/30 কাটা
        val base = st.total - b.absentDays * st.perDay
        // নিয়ম বদলালে পুরোনো সংরক্ষিত ti/ni নয়, বর্তমান নিয়মে পুনঃহিসাব
        // (মূল dayCalc-ভিত্তিক সব হিসাবের সঙ্গে মিলিয়ে)
        val tn = monthRecords(all, ym).sumOf {
            val c = dayResult(it, st); c.tiffin + c.night
        }
        val ot = effectiveOh * rate
        val bus = st.busDed
        val gross = base + b.attendanceBonus + b.shiftBonus + b.festivalBonus + tn + ot
        val total = gross - fund - bus
        return HistAuto(base, rate, ot, tn, gross, fund, bus,
            b.attendanceBonus, b.shiftBonus, b.festivalBonus, b,
            round(total * 100) / 100, effectiveOh)
    }

    /**
     * calcR() সব শাখা হুবহু, মূল ক্রমে:
     * compactHistory → autoFinalized → manualFields → v:2 →
     * bonus undefined (শুধু pay) → সাধারণ।
     */
    fun calcMonthly(r: MonthlyRecord, st: SalaryStructureData): MonthlyRecord {
        if (r.compactHistory) {
            val sal = r.sal
            val oh = r.oh ?: 0.0
            val ot = if (r.hasOt) r.ot
                else oh * (r.otRate?.takeIf { it != 0.0 } ?: st.otRate)
            val fund = r.fund
            return r.copy(sal = sal, ot = ot, hasOt = true,
                add = ot, ded = fund, pay = sal + ot - fund)
        }
        // autoFinalized হলে সংরক্ষিত sal/add/ded/pay-ই চূড়ান্ত, পুনঃযোগ নয়
        if (r.autoFinalized && r.pay.isFinite()) return r
        if (r.manualFields) {
            val sal = r.sal
            val ot = (r.oh ?: 0.0) * st.otRate
            val fund = max(0.0, r.fund)
            val adjustment = if (r.hasAdjustment) r.adjustment else (r.adj ?: 0.0)
            val extraAdd = r.arrears + max(0.0, adjustment)
            val extraDed = r.relativeDed + r.loan + r.qsDed + r.maternityAdjustment +
                r.advance + r.absenceDed + r.incomeTax + r.stamp + r.unpaidDed +
                max(0.0, -adjustment)
            val add = r.bonus + r.shift + r.festival + ot + extraAdd
            val ded = fund + r.transport + extraDed
            val formulaPay = sal + add - ded
            return r.copy(ot = ot, hasOt = true, add = add, ded = ded,
                pay = r.manualPay ?: formulaPay)
        }
        if (r.v == 2) return r // সংরক্ষিত sal/add/ded/pay হুবহু
        if (!r.hasBonus) return r // শুধু pay
        // সাধারণ শাখা: sal = প্রোফাইলের উপাদান যোগ + প্রোফাইল adj;
        // fund/transport রেকর্ডে না থাকলে প্রোফাইলের fundDed/busDed।
        val sal = st.componentSum + st.adj
        val fund = max(0.0, if (r.hasFund) r.fund else st.fundDed)
        val transport = if (r.hasTransport) r.transport else st.busDed
        val adjustment = if (r.hasAdjustment) r.adjustment else (r.adj ?: 0.0)
        val extraAdd = r.arrears + max(0.0, adjustment)
        val extraDed = r.relativeDed + r.loan + r.qsDed + r.maternityAdjustment +
            r.advance + r.absenceDed + r.incomeTax + r.stamp + r.unpaidDed +
            max(0.0, -adjustment)
        val add = r.bonus + r.ot + r.shift + r.festival + extraAdd
        val ded = fund + transport + extraDed
        return r.copy(sal = sal, fund = fund, hasFund = true,
            transport = transport, hasTransport = true,
            add = add, ded = ded, pay = sal + add - ded)
    }

    // ---------- ssMonthMoney() / ssForecast() / autoFinalize হুবহু ----------
    /** সংরক্ষিত রেকর্ডের অতিরিক্ত কর্তন (মূল extra তালিকা) */
    fun extraDeductions(r: MonthlyRecord?): Double = if (r == null) 0.0 else
        max(0.0, r.relativeDed) + max(0.0, r.loan) + max(0.0, r.qsDed) +
            max(0.0, r.maternityAdjustment) + max(0.0, r.advance) +
            max(0.0, r.absenceDed) + max(0.0, r.incomeTax) +
            max(0.0, r.stamp) + max(0.0, r.unpaidDed)

    /**
     * রেকর্ডের মাসভিত্তিক সমন্বয়: adjustment থাকলে তা-ই; auto-finalized হলে
     * adj (প্রোফাইল snapshot) আলাদা করে আর যোগ নয় — দ্বিগুণ গণনা ঠেকানো।
     */
    fun recordAdjustment(r: MonthlyRecord?): Double = when {
        r == null -> 0.0
        r.hasAdjustment -> r.adjustment
        r.autoFinalized -> 0.0
        else -> r.adj ?: 0.0
    }

    data class MonthMoney(
        val wage: Double, val ot: Double, val hours: Double,
        val tiffin: Double, val night: Double, val base: Double,
        val bonuses: AutoBonuses, val net: Double
    )

    /**
     * ssMonthMoney() হুবহু: মাস সম্পূর্ণ হলে base=মাসিক মোট বেতন (adjসহ),
     * অসম্পূর্ণ হলে base=দৈনিক মজুরির যোগ; বোনাস/তহবিল/বাস শুধু সম্পূর্ণ মাসে।
     * সম্পূর্ণ + autoFinalized হলে net=সংরক্ষিত pay; হাতে-প্রাপ্ত মোডে
     * net=pay−অতিরিক্ত কর্তন−ঋণাত্মক সমন্বয়; manualFields হলে calcR pay।
     */
    fun monthMoney(
        all: List<DailyRecord>, ym: YearMonth, st: SalaryStructureData,
        record: MonthlyRecord? = null,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet(),
        uptoDay: Int? = null
    ): MonthMoney {
        val entries = monthRecords(all, ym).filter {
            uptoDay == null || (it.date.substring(8).toIntOrNull() ?: 0) <= uptoDay
        }
        var wage = 0.0; var ot = 0.0; var hours = 0.0; var ti = 0.0; var ni = 0.0
        entries.forEach { e ->
            val c = dayResult(e, st)
            wage += c.wage; ot += c.ot
            hours += SalaryCalculator.effectiveOtHours(e.status, e.overtimeHours)
            ti += c.tiffin; ni += c.night
        }
        val b = autoBonuses(all, ym, st, officialHolidays, otherHolidays)
        val complete = b.isComplete
        val festival = if (complete) b.festivalBonus else 0.0
        val attendance = if (complete) b.attendanceBonus else 0.0
        val shift = if (complete) b.shiftBonus else 0.0
        // মাস সম্পূর্ণ ও সংরক্ষিত রেকর্ড না থাকলে অনুপস্থিত দিনের বেতন কাটা
        // (PR #112); রেকর্ড থাকলে absenceDed অতিরিক্ত কর্তনে ধরা হয়।
        val base = if (complete)
            st.total - if (record == null) b.absentDays * st.perDay else 0.0
        else wage
        val gross = base + ot + ti + ni + attendance + shift + festival
        val deductions = if (complete)
            max(0.0, st.fundDed) + max(0.0, st.busDed) else 0.0
        val extra = extraDeductions(record)
        // ssMonthMoney: autoFinalized রেকর্ডের adjustment আবার যোগ/কাটা নয়
        // (তা সংরক্ষিত pay-র ভিতরেই আছে); বকেয়া তবু extraIncome-এ থাকে।
        val adjustment = recordAdjustment(record)
        val effectiveAdjustment =
            if (record?.autoFinalized == true) 0.0 else adjustment
        val extraIncome = if (record == null) 0.0
            else max(0.0, record.arrears) + max(0.0, effectiveAdjustment)
        val negativeAdjustment = max(0.0, -effectiveAdjustment)
        var net = gross - deductions + extraIncome - extra - negativeAdjustment
        if (complete && record != null && record.autoFinalized && record.pay.isFinite()) {
            net = record.pay
        } else if (complete && record != null && (record.manualPayTrue ||
                (!record.tAuto && !record.manualFields) ||
                (!record.hasBonus && !record.manualFields &&
                    record.v != 2 && record.hasPay))) {
            // হাতে প্রাপ্ত মোড: net = pay − অতিরিক্ত কর্তন − ঋণাত্মক সমন্বয়
            net = record.pay - extra - negativeAdjustment
        } else if (record != null && record.manualFields) {
            net = calcMonthly(record, st).pay
        }
        return MonthMoney(wage, ot, hours, ti, ni, base, b, net)
    }

    data class Forecast(
        val total: Double, val projectedOtHours: Double, val projectedBills: Double,
        val remaining: Int, val recorded: Int, val progress: Int,
        val base: Double, val actualOt: Double, val actualBills: Double,
        val attendance: Double, val shift: Double, val festival: Double,
        val deductions: Double, val extraIncome: Double, val isComplete: Boolean
    )

    /**
     * ssForecast() হুবহু: এখন পর্যন্ত গড় OT/বিল × অবশিষ্ট কার্যদিবস ধরে
     * সম্ভাব্য বেতন; বোনাসের যোগ্যতা বর্তমান ছুটি/অনুপস্থিতি অনুযায়ী,
     * সব সংরক্ষিত অতিরিক্ত আয়/কর্তনসহ। মাস সম্পূর্ণ হলে total=reconciled net।
     */
    fun forecast(
        all: List<DailyRecord>, ym: YearMonth, st: SalaryStructureData,
        record: MonthlyRecord? = null,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet()
    ): Forecast {
        val b = autoBonuses(all, ym, st, officialHolidays, otherHolidays)
        val money = monthMoney(all, ym, st, record, officialHolidays, otherHolidays)
        val extra = extraDeductions(record)
        // auto-finalized রেকর্ডের adjustment forecast-এ আবার যোগ নয়
        // (PR #112): প্রোফাইল adj base-এর ভিতরেই আছে।
        val adjustment = if (record?.autoFinalized == true) 0.0
            else recordAdjustment(record)
        val extraIncome = max(0.0, record?.arrears ?: 0.0) + max(0.0, adjustment)
        val negativeAdjustment = max(0.0, -adjustment)
        val recorded = max(0, b.recordedWorkdays)
        val remaining = max(0, b.remainingWorkdays)
        val avgOt = if (recorded > 0) money.hours / recorded else 0.0
        val avgBills = if (recorded > 0) (money.tiffin + money.night) / recorded else 0.0
        val projectedOt = avgOt * remaining
        val projectedBills = avgBills * remaining
        val attendance = if (b.absentDays == 0 && b.leaveDays <= 1) st.attB else 0.0
        val shiftPenalty = if (b.workingDays > 0)
            abs(st.shiftB) / b.workingDays * (b.leaveDays + b.absentDays) else 0.0
        val shift = if (st.shiftB == 0.0) 0.0 else
            st.shiftB.sign * max(0.0, round((abs(st.shiftB) - shiftPenalty) * 100) / 100)
        val festivalMonths = st.festivalMonths
            .map { c -> if (c in '০'..'৯') ('0' + (c - '০')) else c }.joinToString("")
            .split(Regex("[,،\\s]+")).mapNotNull { it.toIntOrNull() }.filter { it in 1..12 }
        val festival = if (ym.monthValue in festivalMonths) max(0.0, st.festivalBonus) else 0.0
        val deductions = max(0.0, st.fundDed) + max(0.0, st.busDed) + extra + negativeAdjustment
        // অনুপস্থিত দিনের বেতন forecast-এও নয়; রেকর্ডে absenceDed থাকলে
        // তা deductions-এ আগেই ধরা, তাই দুবার কাটা হয় না (মূল ssForecast)।
        val absenceCut = if (record != null && record.absenceDed > 0) 0.0
            else b.absentDays * st.perDay
        val projected = round((st.total - absenceCut + money.ot +
            projectedOt * st.otRate +
            money.tiffin + money.night + projectedBills +
            attendance + shift + festival + extraIncome - deductions) * 100) / 100
        return Forecast(
            total = if (b.isComplete) money.net else projected,
            projectedOtHours = projectedOt, projectedBills = projectedBills,
            remaining = remaining, recorded = recorded,
            progress = if (b.workingDays > 0)
                minOf(100, round(recorded.toDouble() / b.workingDays * 100).toInt()) else 100,
            base = st.total, actualOt = money.ot, actualBills = money.tiffin + money.night,
            attendance = attendance, shift = shift, festival = festival,
            deductions = deductions, extraIncome = extraIncome, isComplete = b.isComplete
        )
    }

    /**
     * autoFinalizeCompletedMonths() চূড়ান্ত রূপ হুবহু:
     * - পরের মাসের ১ তারিখের আগে তৈরি নয় (মাসের শেষ দিনেও নয়);
     * - সব কার্যদিবসের ইনপুট সম্পূর্ণ (isComplete) হতে হবে;
     * - ওই মাসের যেকোনো সংরক্ষিত রেকর্ড থাকলে তৈরি/বদল নয়;
     * - বকেয়া ও অতিরিক্ত কর্তন প্রোফাইল থেকে (u.arrears/u.relativeDed/…),
     *   absenceDed = অনুপস্থিত দিন × (উপাদান যোগ + adjustment)/30;
     * - e snapshot ও finalizedAt সংরক্ষিত থাকে, adj=0, adjustment=প্রোফাইল adj।
     * ফেরত: হালনাগাদ তালিকা (পরিবর্তন না হলে আগের তালিকাই)।
     */
    fun autoFinalize(
        all: List<DailyRecord>, monthly: List<MonthlyRecord>, st: SalaryStructureData,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet(),
        today: LocalDate = LocalDate.now(),
        nowIso: String = java.time.Instant.now().toString()
    ): List<MonthlyRecord> {
        val months = all.mapNotNull {
            runCatching { YearMonth.parse(it.date.substring(0, 7)) }.getOrNull()
        }.distinct().sorted()
        var result = monthly
        for (ym in months) {
            if (today.isBefore(ym.plusMonths(1).atDay(1))) continue
            if (result.any { it.y == ym.year && it.m == ym.monthValue }) continue
            val bonus = autoBonuses(all, ym, st, officialHolidays, otherHolidays)
            if (!bonus.isComplete) continue
            val entries = monthRecords(all, ym)
            val hours = entries.sumOf {
                SalaryCalculator.effectiveOtHours(it.status, it.overtimeHours) }
            val ot = hours * st.otRate
            var ti = 0.0; var ni = 0.0
            entries.forEach { e ->
                val c = SalaryCalculator.allowancesForStatus(
                    e.status, e.shift, e.overtimeHours, st.effectiveRules)
                ti += c.tiffin; ni += c.night
            }
            val fund = max(0.0, st.fundDed)
            val transport = max(0.0, st.busDed)
            val adjustment = st.adj
            val arrears = max(0.0, st.arrears)
            val absenceDed = round(
                bonus.absentDays * (st.componentSum + adjustment) / 30.0 * 100) / 100
            val extraDeduction = max(0.0, st.relativeDed) + max(0.0, st.loan) +
                max(0.0, st.qsDed) + max(0.0, st.maternityAdjustment) +
                max(0.0, st.advance) + absenceDed + max(0.0, st.incomeTax) +
                max(0.0, st.stamp) + max(0.0, st.unpaidDed)
            val additions = bonus.attendanceBonus + bonus.shiftBonus +
                bonus.festivalBonus + ot + ti + ni + arrears +
                max(0.0, adjustment)
            val deductions = fund + transport + extraDeduction +
                max(0.0, -adjustment)
            val pay = round((st.componentSum + additions - deductions) * 100) / 100
            val record = MonthlyRecord(
                y = ym.year, m = ym.monthValue, v = 3, calcVersion = 2,
                autoFinalized = true, finalizedAt = nowIso,
                e = mapOf(
                    "basic" to st.basic, "house" to st.house,
                    "medical" to st.medical, "travel" to st.travel,
                    "food" to st.food) + st.extraComponents,
                sal = st.componentSum, adj = 0.0, adjustment = adjustment,
                arrears = arrears,
                relativeDed = max(0.0, st.relativeDed),
                loan = max(0.0, st.loan), qsDed = max(0.0, st.qsDed),
                maternityAdjustment = max(0.0, st.maternityAdjustment),
                advance = max(0.0, st.advance), absenceDed = absenceDed,
                incomeTax = max(0.0, st.incomeTax),
                stamp = max(0.0, st.stamp), unpaidDed = max(0.0, st.unpaidDed),
                bonus = bonus.attendanceBonus, shift = bonus.shiftBonus,
                festival = bonus.festivalBonus, ot = ot, otRate = st.otRate,
                oh = hours, ti = ti, ni = ni, tn = ti + ni,
                fund = fund, transport = transport,
                add = additions, ded = deductions, pay = pay, tAuto = true
            )
            result = result + record
        }
        return result.sortedWith(compareBy({ it.y }, { it.m }))
    }

    // ---------- totalsCard() হুবহু ----------
    /** ইনপুটে থাকা ওভারটাইম ঘণ্টার ধরন (dynamic category) */
    data class OtCategory(val hours: Double, val days: Int, val bill: Double)

    data class DutySummary(
        val workDays: Int, val shiftA: Int, val shiftB: Int, val shiftGeneral: Int,
        val offLeave: Int, val absent: Int, val weeklyOff: Int, val fridayEntries: Int,
        val otHours: Double, val ot3: Int, val ot55: Int, val ot5: Int, val otOther: Int,
        val wage: Double, val otRate: Double, val otMoney: Double,
        val tiffin: Double, val night: Double,
        /** শুধু ইনপুটে থাকা ঘণ্টার ধরন, ছোট থেকে বড় (totalsCard override) */
        val otCategories: List<OtCategory> = emptyList(),
        val leave: Int = 0,
        /** ym দিলে মোট/অবশিষ্ট কার্যদিবস (ক্যালেন্ডার সারাংশ) */
        val workingDays: Int? = null, val remainingWorkdays: Int? = null
    ) { val totalPay: Double get() = wage + otMoney + tiffin + night }

    fun dutySummary(
        records: List<DailyRecord>, st: SalaryStructureData,
        ym: YearMonth? = null,
        officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet(),
        allRecords: List<DailyRecord> = records
    ): DutySummary {
        var wage = 0.0; var ot = 0.0; var oh = 0.0; var ti = 0.0; var ni = 0.0
        var abs = 0; var leave = 0; var weekly = 0; var fridayDays = 0
        val shifts = mutableMapOf("A" to 0, "B" to 0, "Off" to 0, "General" to 0)
        var c3 = 0; var c55 = 0; var c5 = 0; var cOther = 0
        val buckets = sortedMapOf<Double, Pair<Int, Double>>()
        records.forEach { e ->
            val c = dayResult(e, st)
            val h = SalaryCalculator.effectiveOtHours(e.status, e.overtimeHours)
            wage += c.wage; ot += c.ot; oh += h; ti += c.tiffin; ni += c.night
            if (e.status == "অনুপস্থিত" || e.status == "অনুপস্থিতি") abs++
            if (e.status == "ছুটি" || e.status == "অন্যান্য ছুটি") leave++
            if (e.status == "সাপ্তাহিক ছুটি") weekly++
            if (shifts.containsKey(e.shift) && e.status == "কাজ")
                shifts[e.shift] = (shifts[e.shift] ?: 0) + 1
            if (isFriday(e.date)) fridayDays++
            when (h) {
                3.0 -> c3++; 5.5 -> c55++; 5.0 -> c5++
                else -> if (h > 0) cOther++
            }
            if (h > 0) {
                val old = buckets[h] ?: (0 to 0.0)
                buckets[h] = (old.first + 1) to (old.second + c.ot)
            }
        }
        val bonuses = ym?.let {
            autoBonuses(allRecords, it, st, officialHolidays, otherHolidays)
        }
        return DutySummary(
            workDays = records.count { it.status == "কাজ" },
            shiftA = shifts["A"] ?: 0, shiftB = shifts["B"] ?: 0,
            shiftGeneral = shifts["General"] ?: 0,
            offLeave = (shifts["Off"] ?: 0) + leave,
            absent = abs, weeklyOff = weekly, fridayEntries = fridayDays,
            otHours = oh, ot3 = c3, ot55 = c55, ot5 = c5, otOther = cOther,
            wage = wage, otRate = st.otRate, otMoney = ot, tiffin = ti, night = ni,
            otCategories = buckets.map { (h, v) -> OtCategory(h, v.first, v.second) },
            leave = leave,
            workingDays = bonuses?.workingDays,
            remainingWorkdays = bonuses?.remainingWorkdays
        )
    }


    // ---------- buildDailyPayslipDraft() চূড়ান্ত রূপ হুবহু ----------
    /**
     * সর্বশেষ দৈনিক-ইনপুট মাসের প্রাথমিক পে-স্লিপ খসড়া
     * (index.html:702-712 + চূড়ান্ত override 4434-4444):
     * sal-ভিত্তি = Σদৈনিক মজুরি + (শুক্রবার − ইনপুট-দেওয়া শুক্রবার)×perDay;
     * উপাদান ও adj ওই অনুপাতে (ratio) round2 করে স্কেল হয়;
     * বোনাস/fund/transport শুধু মাস সম্পূর্ণ হলে।
     * দৈনিক ইনপুট না থাকলে null।
     */
    fun draftPayslip(
        all: List<DailyRecord>, st: SalaryStructureData,
        officialHolidays: Set<String> = emptySet(),
        otherHolidays: Set<String> = emptySet()
    ): MonthlyRecord? {
        val months = all.mapNotNull {
            runCatching { YearMonth.parse(it.date.substring(0, 7)) }.getOrNull()
        }.distinct().sorted()
        val ym = months.lastOrNull() ?: return null
        val rows = monthRecords(all, ym)
        if (rows.isEmpty()) return null
        val bonus = autoBonuses(all, ym, st, officialHolidays, otherHolidays)
        val cal = bonus.calendar
        var wage = 0.0; var ot = 0.0; var ti = 0.0; var ni = 0.0; var hours = 0.0
        rows.forEach { e ->
            val c = dayResult(e, st)
            wage += c.wage; ot += c.ot; ti += c.tiffin; ni += c.night
            hours += SalaryCalculator.effectiveOtHours(e.status, e.overtimeHours)
        }
        val recordedFridays = rows.filter { isFriday(it.date) }
            .map { it.date }.distinct().size
        wage += max(0, cal.fridays - recordedFridays) * st.perDay
        val sal = SalaryCalculator.round2(wage)
        val attendance = if (bonus.isComplete) bonus.attendanceBonus else 0.0
        val shift = if (bonus.isComplete) bonus.shiftBonus else 0.0
        val festival = if (bonus.isComplete) bonus.festivalBonus else 0.0
        val fund = if (bonus.isComplete) max(0.0, st.fundDed) else 0.0
        val transport = if (bonus.isComplete) max(0.0, st.busDed) else 0.0
        // চূড়ান্ত override: উপাদান/adj ratio অনুযায়ী স্কেল
        val ratio = if (st.total != 0.0)
            (sal / st.total).coerceIn(0.0, 1.0) else 0.0
        fun scaled(v: Double) = SalaryCalculator.round2(v * ratio)
        val e = linkedMapOf(
            "basic" to scaled(st.basic), "house" to scaled(st.house),
            "medical" to scaled(st.medical), "travel" to scaled(st.travel),
            "food" to scaled(st.food))
        st.extraComponents.forEach { (k, v) -> e[k] = scaled(v) }
        val adj = scaled(st.adj)
        val base = e.values.sum()
        val add = attendance + shift + festival + ot + (ti + ni) + max(0.0, adj)
        val ded = fund + transport + max(0.0, -adj)
        return MonthlyRecord(
            y = ym.year, m = ym.monthValue, v = 2, draft = true,
            draftReason = if (bonus.isComplete) "মাসের ইনপুট সম্পূর্ণ"
                else "মাসের ইনপুট এখনো অসম্পূর্ণ",
            sal = base, e = e, adj = adj,
            bonus = attendance, shift = shift, festival = festival,
            ot = SalaryCalculator.round2(ot), otRate = st.otRate, oh = hours,
            ti = ti, ni = ni, tn = ti + ni, fund = fund, transport = transport,
            add = add, ded = ded,
            pay = SalaryCalculator.round2(base + add - ded), tAuto = true)
    }

    // ---------- slip() হিসাব হুবহু (index.html:789-842 + override) ----------
    /** মূল manualReceivedOnly সংজ্ঞা হুবহু */
    fun manualOnlyOf(r: MonthlyRecord?): Boolean = r != null &&
        (r.manualPayTrue || !r.tAuto ||
            (!r.hasBonus && !r.manualFields && r.v != 2 && r.hasPay))

    /** চূড়ান্ত slip override: উপাদান = {...বর্তমান e, ...r.e} */
    fun mergedComponents(st: SalaryStructureData, r: MonthlyRecord?): Map<String, Double> {
        val out = linkedMapOf(
            "basic" to st.basic, "house" to st.house, "medical" to st.medical,
            "travel" to st.travel, "food" to st.food)
        st.extraComponents.forEach { (k, v) -> out[k] = v }
        r?.e?.forEach { (k, v) -> out[k] = v }
        return out
    }

    data class PayslipCalc(
        val manualOnly: Boolean, val salaryTotal: Double,
        val components: Map<String, Double>,
        val tiffin: Double, val night: Double, val arrears: Double,
        val bonus: Double, val shiftBonus: Double, val festival: Double,
        val ot: Double, val hours: Double, val otRate: Double,
        val adjustment: Double, val fund: Double, val bus: Double,
        val gross: Double, val deductions: Double, val net: Double
    )

    /**
     * slip()-এর টাকার হিসাব হুবহু। rec=null হলে মূলের missing-month
     * খালি স্লিপ (manualPay:true, pay:0, fund:0) — অন্য মাসের বেতন নয়।
     * draft থাকলে caller rec হিসেবে draft-ই দেবে (মূল slip()-এর মতো)।
     */
    fun payslipCalc(
        all: List<DailyRecord>, ym: YearMonth, st: SalaryStructureData,
        rec: MonthlyRecord?, bonuses: AutoBonuses
    ): PayslipCalc {
        val r = rec ?: MonthlyRecord(
            y = ym.year, m = ym.monthValue, pay = 0.0, fund = 0.0,
            manualPayTrue = true, hasBonus = false)
        val entries = monthRecords(all, ym)
        val hours = monthOtHours(all, ym, rec)
        val otRate = st.otRate
        val manualOnly = manualOnlyOf(r)
        val fund = max(0.0, if (r.hasFund) r.fund else st.fundDed)
        val maternity = max(0.0, r.maternityAdjustment)
        val bus = if (manualOnly) 0.0
            else if (r.hasTransport) r.transport else st.busDed
        val arrears = if (manualOnly) 0.0 else r.arrears
        val bonus = if (manualOnly) 0.0
            else if (bonuses.isComplete) bonuses.attendanceBonus else 0.0
        val shiftBonus = if (manualOnly) 0.0
            else if (bonuses.isComplete) bonuses.shiftBonus else 0.0
        val festival = if (manualOnly) 0.0
            else if (bonuses.isComplete)
                if (r.hasFestival) r.festival else bonuses.festivalBonus
            else 0.0
        val ot = if (manualOnly) 0.0 else hours * otRate
        val adjustment = if (manualOnly || r.autoFinalized)
            if (r.hasAdjustment) r.adjustment else 0.0
        else if (r.hasAdjustment) r.adjustment else (r.adj ?: st.adj)
        val components = mergedComponents(st, rec)
        val salaryTotal = if (manualOnly) max(0.0, r.pay) + fund
            else if (r.sal > 0) r.sal else components.values.sum()
        var ti = 0.0; var ni = 0.0
        if (!manualOnly) entries.forEach { e ->
            val a = SalaryCalculator.allowancesForStatus(
                e.status, e.shift, e.overtimeHours, st.effectiveRules)
            ti += a.tiffin; ni += a.night
        }
        val p = SalaryCalculator.payslip(
            salaryTotal = salaryTotal, tiffinNightTotal = ti + ni,
            arrears = arrears, bonus = bonus, shiftBonus = shiftBonus,
            festival = festival, ot = ot, adjustment = adjustment,
            fund = fund, bus = bus, relativeDed = r.relativeDed, loan = r.loan,
            qsDed = r.qsDed, maternityAdjustment = maternity,
            advance = r.advance, absenceDed = r.absenceDed,
            tax = r.incomeTax, stamp = r.stamp, unpaidDed = r.unpaidDed)
        return PayslipCalc(
            manualOnly, salaryTotal, components, ti, ni, arrears, bonus,
            shiftBonus, festival, ot, hours, otRate, adjustment, fund, bus,
            p.gross, p.deductions, p.net)
    }

    // ---------- recs() হুবহু: hist/detail/saved মিশিয়ে calcR ----------
    /**
     * মূল recs() (index.html:386-396): u.hist [y,m,pay] সারি (src excel),
     * u.detail (src slip), saved রেকর্ড (src saved) — পরের উৎস আগেরটিকে
     * একই মাসে প্রতিস্থাপন করে; প্রতিটিতে calcR পুনঃহিসাব।
     */
    fun recsMerge(
        saved: List<MonthlyRecord>, st: SalaryStructureData,
        hist: List<List<Double>> = emptyList(),
        detail: MonthlyRecord? = null
    ): List<MonthlyRecord> {
        val map = linkedMapOf<Int, MonthlyRecord>()
        hist.forEach { row ->
            if (row.size < 3) return@forEach
            val y = row[0].toInt(); val m = row[1].toInt()
            if (y > 0 && m in 1..12) map[y * 100 + m] = MonthlyRecord(
                y = y, m = m, pay = row[2], hasBonus = false,
                hasFund = false, hasTransport = false, src = "excel")
        }
        detail?.let { d ->
            if (d.y > 0 && d.m in 1..12)
                map[d.y * 100 + d.m] = calcMonthly(d, st).copy(src = "slip")
        }
        saved.forEach { r ->
            if (r.y > 0 && r.m in 1..12)
                map[r.y * 100 + r.m] = calcMonthly(r, st)
                    .copy(src = r.src ?: "saved")
        }
        return map.values.sortedWith(compareBy({ it.y }, { it.m }))
    }

    /**
     * legacy fund_hist: rec.fund না থাকলে fund_hist[year][month-1]
     * (index.html:2379-2392 fundFor হুবহু)।
     */
    fun legacyFundFor(
        r: MonthlyRecord?, year: Int, month: Int,
        fundHist: Map<Int, List<Double>>
    ): Double {
        if (r != null && r.hasFund) return max(0.0, r.fund)
        val legacy = fundHist[year]?.getOrNull(month - 1) ?: 0.0
        return max(0.0, legacy)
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
            // autoDayLeaveEntries(): সরকারি/অন্যান্য ছুটিও আলাদা ধরনে গণনা হয়
            // মূল autoDayLeaveEntries() হুবহু: দৈনিক "ছুটি" সবসময়
            // type='leave' (দৈনিক ইনপুটে ধরন বাছাই মূল অ্যাপে নেই)।
            val type = when (e.status) {
                "ছুটি" -> "leave"
                "সরকারি ছুটি" -> "government"
                "অন্যান্য ছুটি" -> "other"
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

    /** LEAVE_TYPES হুবহু ক্রমে (সরকারি/অন্যান্য ছুটিসহ) */
    val LEAVE_TYPES = listOf(
        "government" to "সরকারি ছুটি", "illness" to "অসুস্থতা ছুটি",
        "leave" to "নৈমিত্তিক ছুটি", "compensatory" to "কম্পেনসেটরি ছুটি",
        "earned" to "অর্জিত ছুটি", "unpaid" to "বিনা বেতন ছুটি",
        "umrah" to "উমরাহ হজ্জ্ব ছুটি", "special" to "স্পেশাল ছুটি",
        "other" to "অন্যান্য ছুটি"
    )

    fun leaveLabel(type: String): String = when (type) {
        "government" -> "সরকারি ছুটি"
        "illness" -> "অসুস্থতা ছুটি"; "leave" -> "নৈমিত্তিক ছুটি"
        "compensatory" -> "কম্পেনসেটরি ছুটি"; "earned" -> "অর্জিত ছুটি"
        "unpaid" -> "বিনা বেতন ছুটি"; "umrah" -> "উমরাহ হজ্জ্ব ছুটি"
        "special" -> "স্পেশাল ছুটি"; "absence" -> "অনুপস্থিতি"
        "other" -> "অন্যান্য ছুটি"
        else -> "পূর্বের রেকর্ড"
    }
}
