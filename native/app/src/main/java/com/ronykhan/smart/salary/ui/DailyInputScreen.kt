package com.ronykhan.smart.salary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.DayOptions
import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.salary.SalaryStructureData
import java.time.LocalDate
import java.time.YearMonth

private val WDAYS_EN = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** totalsCard() হুবহু: ডিউটি ও ওভারটাইম সারাংশ */
@Composable
fun DutySummaryCard(
    ym: YearMonth, records: List<DailyRecord>, structure: SalaryStructureData,
    allRecords: List<DailyRecord> = records,
    officialHolidays: Set<String> = emptySet(), otherHolidays: Set<String> = emptySet()
) {
    val s = SalaryLogic.dutySummary(records, structure, ym,
        officialHolidays, otherHolidays, allRecords)
    SectionCard("ডিউটি ও ওভারটাইম সারাংশ — ${BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)}") {
        val cells = listOf(
            "মোট কাজের দিন" to bn(s.workDays), "A শিফট" to bn(s.shiftA),
            "B শিফট" to bn(s.shiftB), "General ডিউটি" to bn(s.shiftGeneral),
            "Off / ছুটি" to bn(s.offLeave), "অনুপস্থিত" to bn(s.absent),
            "সাপ্তাহিক ছুটি" to bn(s.weeklyOff),
            "শুক্রবারে ডিউটি/এন্ট্রি" to bn(s.fridayEntries),
            "মোট কার্যদিবস" to bn(s.workingDays ?: 0),
            "অবশিষ্ট কার্যদিবস" to bn(s.remainingWorkdays ?: 0),
            "মোট ওভারটাইম ঘণ্টা" to bn(s.otHours)
        )
        cells.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, v) ->
                    Column(Modifier.weight(1f)
                        .background(Bg, RoundedCornerShape(12.dp))
                        .border(1.dp, Line, RoundedCornerShape(12.dp))
                        .padding(10.dp)) {
                        Text(label, color = TextMuted, fontSize = 12.sp)
                        Text(v, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text("ইনপুট দেওয়া ওভারটাইম ঘণ্টার ধরন", color = Mint,
            fontWeight = FontWeight.Bold, fontSize = 14.sp)
        if (s.otCategories.isEmpty())
            Text("এখনো কোনো ওভারটাইম ইনপুট নেই।", color = TextMuted, fontSize = 13.sp)
        s.otCategories.forEach { cat ->
            RowKV("${bn(cat.hours)} ঘণ্টা ওভারটাইম · ${bn(cat.days)} দিন",
                BnFormat.tk(SalaryCalculator.round2(cat.bill)))
        }
        RowKV("মোট মূল মজুরি", BnFormat.tk(SalaryCalculator.round2(s.wage)))
        RowKV("ওভারটাইম হার", "${BnFormat.tk(SalaryCalculator.round2(s.otRate))} / ঘণ্টা")
        RowKV("মোট ওভারটাইম টাকা", BnFormat.tk(SalaryCalculator.round2(s.otMoney)))
        RowKV("টিফিন বিল", BnFormat.tk(s.tiffin))
        RowKV("নাইট বিল", BnFormat.tk(s.night))
        RowKV("মোট প্রাপ্য (দৈনিক হিসাব)",
            BnFormat.tk(SalaryCalculator.round2(s.totalPay)), bold = true, mint = true)
    }
}

/**
 * দৈনিক ইনপুট — মূল inputView (calendar-only final) + totalsCard হুবহু।
 * records: সব দৈনিক রেকর্ড (parent থেকে); না দিলে শুধু এই স্ক্রিনে সংরক্ষিতগুলো দেখাবে।
 */
@Composable
fun DailyInputScreen(
    monthlyTotal: Double,
    onSave: (DailyRecord) -> Unit,
    onBack: () -> Unit,
    records: List<DailyRecord> = emptyList(),
    onDelete: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val structure = remember(monthlyTotal) {
        SalaryStore(context).structureOrDefault(monthlyTotal)
    }
    val today = LocalDate.now()
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var selectedDay by remember { mutableStateOf(today.dayOfMonth) }
    var calendarOpen by remember { mutableStateOf(false) }
    // একধাপ পিছনে: খোলা ক্যালেন্ডার আগে বন্ধ, তারপর স্ক্রিন থেকে ফেরত
    BackHandler(enabled = calendarOpen) { calendarOpen = false }
    var localSaved by remember { mutableStateOf<List<DailyRecord>>(emptyList()) }
    var localDeleted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var notice by remember { mutableStateOf("") }

    val all = (records.filter { it.date !in localDeleted } +
        localSaved.filter { s -> records.none { it.date == s.date } })
        .distinctBy { it.date }.sortedBy { it.date }
    val entries = SalaryLogic.monthRecords(all, ym)
    val selectedDate = ym.atDay(selectedDay.coerceIn(1, ym.lengthOfMonth()))
    val selectedEntry = entries.firstOrNull { it.date == selectedDate.toString() }

    var status by remember { mutableStateOf("কাজ") }
    var shift by remember { mutableStateOf("A") }
    var otHours by remember { mutableStateOf(0.0) }
    var leaveType by remember { mutableStateOf("leave") }
    LaunchedEffect(selectedDate.toString()) {
        val e = all.firstOrNull { it.date == selectedDate.toString() }
        status = e?.status ?: "কাজ"
        shift = e?.shift?.takeIf { it in listOf("A", "B", "General") } ?: "A"
        otHours = e?.overtimeHours ?: 0.0
        leaveType = e?.leaveType ?: "leave"
    }

    val holidays = remember { SalaryStore(context).loadHolidays() }
    val preview = SalaryCalculator.dayCalc(status, selectedDate.dayOfWeek.value == 5,
        otHours, shift, structure.perDay, structure.otRate, structure.effectiveRules)
    val monthBonuses = SalaryLogic.autoBonuses(
        all, ym, structure, holidays.first, holidays.second)

    SalaryShell(onBack) {
        HeroCard(kicker = "SMART DAILY TRACKER", title = "দৈনিক ইনপুট",
            desc = "ক্যালেন্ডার থেকে তারিখ নির্বাচন করে ডিউটির তথ্য দিন।",
            footerLabel = "এই মাসে সংরক্ষিত দিন",
            footerValue = "${bn(entries.size)} / ${bn(ym.lengthOfMonth())}")

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    FieldLabel("নির্বাচিত তারিখ")
                    Text("${bn(selectedDate.dayOfMonth)} ${BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)}",
                        color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton({ calendarOpen = !calendarOpen }) { Text("▦ ক্যালেন্ডার") }
            }
            if (calendarOpen) {
                CalendarHead(ym, "তারিখ নির্বাচন করুন") { delta ->
                    ym = ym.plusMonths(delta)
                    selectedDay = selectedDay.coerceAtMost(ym.lengthOfMonth())
                }
                CalendarGrid(ym, setOf(selectedDay),
                    entries.map { it.date.substring(8).toInt() }.toSet(),
                    dayDetail = entries.associate { e ->
                        val c = SalaryLogic.dayResult(e, structure)
                        e.date.substring(8).toInt() to
                            "${if (e.status == "কাজ") "ডিউটি" else e.status}\n" +
                            "OT ${bn(e.overtimeHours)}ঘ\n" +
                            BnFormat.tk(SalaryCalculator.round2(c.total))
                    }) { d ->
                    selectedDay = d
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Text("● নির্বাচিত তারিখ   ● তথ্য সংরক্ষিত", color = TextMuted, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("মোট কার্যদিবস", color = TextMuted, fontSize = 12.sp)
                        Text("${bn(monthBonuses.workingDays)} দিন", color = TextMain,
                            fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("অবশিষ্ট কার্যদিবস", color = TextMuted, fontSize = 12.sp)
                        Text("${bn(monthBonuses.remainingWorkdays)} দিন", color = TextMain,
                            fontWeight = FontWeight.Bold)
                    }
                }
                // নির্বাচিত দিনের বিস্তারিত (ss-selected-day-details)
                val sel = selectedEntry
                if (sel != null) {
                    val c = SalaryLogic.dayResult(sel, structure)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${bn(selectedDate.dayOfMonth)} " +
                            "${BN_MONTHS[ym.monthValue - 1]} · ${sel.status}",
                            color = Mint, fontWeight = FontWeight.Bold)
                        Text("শিফট: ${sel.shift.ifBlank { "—" }}", color = TextMuted)
                        Text("ডিউটি মজুরি: " +
                            BnFormat.tk(SalaryCalculator.round2(c.wage)), color = TextMuted)
                        Text("OT: ${bn(sel.overtimeHours)} ঘণ্টা · " +
                            BnFormat.tk(SalaryCalculator.round2(c.ot)), color = TextMuted)
                        Text("টিফিন: ${BnFormat.tk(c.tiffin)} · নাইট: ${BnFormat.tk(c.night)}",
                            color = TextMuted)
                        Text("মোট আয়: " + BnFormat.tk(SalaryCalculator.round2(c.total)),
                            color = Color(0xFFFFE4A0), fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text("তারিখে চাপ দিলে সেই দিনের আয় ও ডিউটির বিস্তারিত এখানে দেখা যাবে।",
                        color = TextMuted, fontSize = 13.sp)
                }
            }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("SELECTED DATE", color = Mint, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("${bn(selectedDate.dayOfMonth)} ${BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)}",
                        color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Text(if (selectedEntry != null) "সংরক্ষিত তথ্য সম্পাদনা" else "নতুন ইনপুট",
                    color = Mint, fontSize = 12.sp,
                    modifier = Modifier.background(Mint.copy(alpha = 0.10f),
                        RoundedCornerShape(999.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            FieldLabel("ডিউটির অবস্থা")
            ChoiceGrid(DayOptions.STATUSES, status, columns = 2) { status = it }
            if (status == "ছুটি") {
                FieldLabel("ছুটির ধরন")
                ChoiceGrid(DayOptions.LEAVE_TYPES.map { it.second },
                    DayOptions.LEAVE_TYPES.firstOrNull { it.first == leaveType }?.second
                        ?: "নৈমিত্তিক ছুটি", columns = 2) { label ->
                    leaveType = DayOptions.LEAVE_TYPES.first { it.second == label }.first
                }
            }
            FieldLabel("শিফট নির্বাচন")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("A", "A Shift", "এ শিফট"), Triple("B", "B Shift", "বি শিফট"),
                    Triple("General", "General", "জেনারেল")).forEach { (v, name, sub) ->
                    ChoiceButton(name, sub, selected = shift == v,
                        modifier = Modifier.weight(1f)) { shift = v }
                }
            }
            FieldLabel("ওভারটাইম (ঘণ্টা)")
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayOptions.OT_HOURS.forEach { h ->
                    ChoiceButton(if (h == 0.0) "০" else bn(h), selected = otHours == h,
                        modifier = Modifier.width(52.dp)) { otHours = h }
                }
            }
            Column(Modifier.fillMaxWidth()
                .background(Mint.copy(alpha = 0.07f), RoundedCornerShape(13.dp))
                .border(1.dp, Mint.copy(alpha = 0.30f), RoundedCornerShape(13.dp))
                .padding(12.dp)) {
                Text("চূড়ান্ত হিসাব", color = TextMain, fontWeight = FontWeight.Bold)
                Text("তারিখ: ${bn(selectedDate.dayOfMonth)} ${BN_MONTHS[ym.monthValue - 1]} · " +
                    WDAYS_EN[selectedDate.dayOfWeek.value % 7], color = TextMain)
                Text("মূল মজুরি ${BnFormat.tk(SalaryCalculator.round2(preview.wage))} + " +
                    "ওভারটাইম ${BnFormat.tk(SalaryCalculator.round2(preview.ot))} + " +
                    "টিফিন ${BnFormat.tk(preview.tiffin)} + নাইট বিল ${BnFormat.tk(preview.night)}",
                    color = TextMain)
                Text("মোট: ${BnFormat.tk(SalaryCalculator.round2(preview.total))}",
                    color = Mint, fontWeight = FontWeight.Bold)
            }
            Button(onClick = {
                // অনুপস্থিত/ছুটিতে টিফিন/নাইট শূন্য (preview dayCalc হুবহু)
                val rec = DailyRecord(selectedDate.toString(), status, shift, otHours,
                    preview.tiffin, preview.night,
                    if (status == "ছুটি") leaveType else null)
                localSaved = localSaved.filter { it.date != rec.date } + rec
                localDeleted = localDeleted - rec.date
                onSave(rec)
                notice = "দিনের হিসাব সংরক্ষণ হয়েছে"
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (selectedEntry != null) "পরিবর্তন সংরক্ষণ করুন"
                     else "দিনের হিসাব সংরক্ষণ করুন")
            }
            if (notice.isNotEmpty()) Text(notice, color = Mint, fontSize = 13.sp)
        }

        SectionCard("${BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)} — সংরক্ষিত হিসাব",
            trailing = "${bn(entries.size)} দিন") {
            if (entries.isEmpty())
                Text("এই মাসে এখনো কোনো দিনের তথ্য নেই।", color = TextMuted)
            entries.forEach { e ->
                val d = LocalDate.parse(e.date)
                val c = SalaryLogic.dayResult(e, structure)
                val shiftLabel = when (e.shift) {
                    "General" -> "General"; "B" -> "B Shift"; "A" -> "A Shift"
                    else -> e.shift.ifBlank { "—" }
                }
                Row(Modifier.fillMaxWidth()
                    .background(Mint.copy(alpha = 0.04f), RoundedCornerShape(13.dp))
                    .border(1.dp, Mint.copy(alpha = 0.20f), RoundedCornerShape(13.dp))
                    .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${bn(d.dayOfMonth)} ${BN_MONTHS[ym.monthValue - 1]}",
                            color = TextMain, fontWeight = FontWeight.Bold)
                        Text("${DayOptions.WEEKDAYS[d.dayOfWeek.value % 7]} · ${e.status}",
                            color = TextMuted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(shiftLabel, color = TextMuted, fontSize = 12.sp)
                            Text("OT ${bn(e.overtimeHours)} ঘণ্টা", color = TextMuted, fontSize = 12.sp)
                            Text(BnFormat.tk(SalaryCalculator.round2(c.total)),
                                color = TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    OutlinedButton(onClick = {
                        ym = YearMonth.from(d); selectedDay = d.dayOfMonth; calendarOpen = true
                    }) { Text("✎") }
                    Spacer(Modifier.width(4.dp))
                    OutlinedButton(onClick = {
                        localSaved = localSaved.filter { it.date != e.date }
                        localDeleted = localDeleted + e.date
                        onDelete(e.date)
                        notice = "রেকর্ড মুছে ফেলা হয়েছে"
                    }) { Text("⌫", color = Color(0xFFFF9B9B)) }
                }
            }
        }

        DutySummaryCard(ym, entries, structure, all, holidays.first, holidays.second)
    }
}
