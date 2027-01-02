package com.ronykhan.smart.salary.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.data.DayOptions
import com.ronykhan.smart.salary.payslip.PayslipPdf
import com.ronykhan.smart.salary.salary.LeaveRecord
import com.ronykhan.smart.salary.salary.MonthlyRecord
import com.ronykhan.smart.salary.salary.PayslipDetail
import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.OcrPayslipLayout
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.util.XlsParser
import com.ronykhan.smart.salary.util.XlsxParser
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

val BN_MONTHS = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")

fun monthLabel(ym: YearMonth) = "${BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)}"

/**
 * মূল recs(): saved + profile hist/detail মিশিয়ে calcR পুনঃহিসাব।
 * ইতিহাস/রিপোর্ট/পে-স্লিপ সব জায়গায় এই তালিকাই (কাঁচা pay নয়)।
 */
fun loadRecs(
    context: android.content.Context, store: SalaryStore,
    structure: com.ronykhan.smart.salary.salary.SalaryStructureData,
    saved: List<MonthlyRecord> = store.loadMonthly()
): List<MonthlyRecord> {
    val profile = ProfileStore(context).load()
    val hist = runCatching {
        val arr = JSONArray(profile.histJson)
        (0 until arr.length()).mapNotNull { i ->
            val row = arr.optJSONArray(i) ?: return@mapNotNull null
            (0 until row.length()).map { row.optDouble(it) }
        }
    }.getOrDefault(emptyList())
    val detail = runCatching {
        store.parseMonthlyRecord(org.json.JSONObject(profile.detailJson))
    }.getOrNull()
    return SalaryLogic.recsMerge(saved, structure, hist, detail)
}

/** মূল tk(): '৳' + bn(n) — বাংলা সংখ্যায় */
fun tk(v: Double): String = BnFormat.tk(v)

@Composable
fun ScreenShell(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // নোট: স্ক্রল নয় — অন্য স্ক্রিনগুলো ভিতরে LazyColumn(weight) ব্যবহার করে
    Column(Modifier.fillMaxSize().appBackground()
        .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        content() // duplicate নিচের back নয়; উপরে গ্লোবাল back আছে
    }
}

@Composable
fun InfoCard(rows: List<Pair<String, String>>, highlightLast: Boolean = false) {
    Card(colors = CardDefaults.cardColors(containerColor = Card),
        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, (k, v) ->
                val last = highlightLast && i == rows.lastIndex
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, color = if (last) Mint else TextMain,
                        fontWeight = if (last) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f))
                    Text(v, color = if (last) Mint else TextMain,
                        fontWeight = if (last) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun MonthPicker(ym: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton({ onChange(ym.minusMonths(1)) }) { Text("‹ আগের মাস") }
        Text(monthLabel(ym), color = TextMain, fontWeight = FontWeight.Bold)
        OutlinedButton({ onChange(ym.plusMonths(1)) }) { Text("পরের মাস ›") }
    }
}

// ================= ছুটির হিসাব (leaveView + holiday override হুবহু) =================

@Composable
fun LeaveScreen(
    records: List<DailyRecord>, ym: YearMonth,
    onMonth: (YearMonth) -> Unit, onBack: () -> Unit,
    allRecords: List<DailyRecord> = records
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    var manual by remember { mutableStateOf(store.loadLeave()) }
    var holidays by remember { mutableStateOf(store.loadHolidays()) }
    var calYm by remember { mutableStateOf(ym) }
    var type by remember { mutableStateOf("leave") }
    var reason by remember { mutableStateOf("") }
    var selectedDates by remember { mutableStateOf<List<String>>(emptyList()) }
    var calendarOpen by remember { mutableStateOf(false) }
    // একধাপ পিছনে: খোলা ক্যালেন্ডার আগে বন্ধ, তারপর স্ক্রিন থেকে ফেরত
    BackHandler(enabled = calendarOpen) { calendarOpen = false }
    var editId by remember { mutableStateOf<String?>(null) }
    var detailType by remember { mutableStateOf("all") }
    var notice by remember { mutableStateOf("") }
    var holidayPick by remember { mutableStateOf<Set<String>>(emptySet()) }

    val daily = if (allRecords.isNotEmpty()) allRecords else records
    val all = SalaryLogic.leaveAllDates(manual, daily)
    val details = if (detailType == "all") all else all.filter { it.type == detailType }
    val detailTitle = if (detailType == "all") "সর্বমোট ছুটি ও অনুপস্থিতি"
        else SalaryLogic.leaveLabel(detailType)
    val typeOptions = SalaryLogic.LEAVE_TYPES

    SalaryShell(onBack) {
        HeroCard(kicker = "LEAVE & ABSENCE TRACKER", title = "ছুটির হিসাব",
            desc = "একই ক্যালেন্ডার থেকে একাধিক তারিখ নির্বাচন করে ছুটি সংরক্ষণ করুন।",
            footerLabel = "সর্বমোট ছুটি ও অনুপস্থিতি",
            footerValue = "${bn(all.size)} দিন")

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("NEW LEAVE ENTRY", color = Mint, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("ছুটি / অনুপস্থিতি যোগ করুন", color = TextMain,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Text(if (editId != null) "সংশোধন" else "নতুন এন্ট্রি", color = Mint,
                    fontSize = 12.sp, modifier = Modifier
                        .background(Mint.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp))
            }
            DropdownField("ছুটির ধরন", typeOptions.map { it.second },
                typeOptions.firstOrNull { it.first == type }?.second ?: "নৈমিত্তিক ছুটি") { label ->
                type = typeOptions.first { it.second == label }.first
            }
            if (type == "other") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldLabel("অন্যান্য কারণ")
                    OutlinedTextField(reason, { reason = it }, singleLine = true,
                        placeholder = { Text("কারণ লিখুন") }, modifier = Modifier.fillMaxWidth())
                }
            }
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        FieldLabel("নির্বাচিত তারিখ")
                        Text("${bn(selectedDates.size)} দিন", color = TextMain,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton({ calendarOpen = !calendarOpen }) {
                        Text(if (calendarOpen) "▦ ক্যালেন্ডার বন্ধ" else "▦ ক্যালেন্ডার")
                    }
                }
                if (calendarOpen) {
                    CalendarHead(calYm, "একাধিক তারিখ নির্বাচন") { calYm = calYm.plusMonths(it) }
                    CalendarGrid(calYm,
                        selectedDates.filter { it.startsWith(calYm.toString()) }
                            .map { it.substring(8).toInt() }.toSet()) { d ->
                        val date = calYm.atDay(d).toString()
                        selectedDates = if (date in selectedDates)
                            selectedDates - date else (selectedDates + date).sorted()
                    }
                    Text("● নির্বাচিত দিন   তারিখে চাপ দিয়ে নির্বাচন/বাতিল করুন",
                        color = TextMuted, fontSize = 12.sp)
                    Button(onClick = { calendarOpen = false },
                        modifier = Modifier.fillMaxWidth()) { Text("ওকে") }
                }
                Text(if (selectedDates.isEmpty()) "এখনো কোনো তারিখ নির্বাচন করা হয়নি"
                    else selectedDates.joinToString(" · ") { date ->
                        val p = date.split("-")
                        "${bn(p[2].toInt())} ${BN_MONTHS[p[1].toInt() - 1]} ${bnYear(p[0].toInt())}"
                    }, color = TextMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { selectedDates = emptyList() },
                    modifier = Modifier.weight(1f)) { Text("তারিখ পরিষ্কার") }
                Button(onClick = {
                    when {
                        selectedDates.isEmpty() ->
                            notice = "ক্যালেন্ডার থেকে অন্তত একটি তারিখ নির্বাচন করুন"
                        type == "other" && reason.isBlank() ->
                            notice = "অন্যান্য ছুটির কারণ লিখুন"
                        else -> {
                            val id = editId ?: "L${System.currentTimeMillis()}"
                            val serial = manual.firstOrNull { it.id == editId }?.serial
                                ?: (manual.maxOfOrNull { it.serial } ?: 0) + 1
                            val rec = LeaveRecord(id, serial, type,
                                selectedDates.distinct().sorted(), reason.trim())
                            manual = if (editId != null)
                                manual.map { if (it.id == editId) rec else it }
                            else manual + rec
                            store.saveLeave(manual)
                            selectedDates = emptyList(); editId = null
                            calendarOpen = false; detailType = type; reason = ""
                            notice = "ছুটির হিসাব সংরক্ষিত হয়েছে"
                        }
                    }
                }, modifier = Modifier.weight(1f)) {
                    Text(if (editId != null) "সংশোধন সংরক্ষণ" else "ছুটি সংরক্ষণ")
                }
            }
            if (editId != null) OutlinedButton(onClick = {
                editId = null; selectedDates = emptyList(); calendarOpen = false
            }, modifier = Modifier.fillMaxWidth()) { Text("সম্পাদনা বাতিল") }
            if (notice.isNotEmpty()) Text(notice, color = Mint, fontSize = 13.sp)
            Text("দৈনিক ইনপুটে ছুটি বা অনুপস্থিতি দিলে এখানে স্বয়ংক্রিয়ভাবে যুক্ত হবে; " +
                "একই তারিখ দুইবার গণনা হবে না।", color = TextMuted, fontSize = 13.sp)
        }

        // ধরন অনুযায়ী বিস্তারিত দেখা
        Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceButton("সর্বমোট", selected = detailType == "all",
                modifier = Modifier.width(110.dp)) { detailType = "all" }
            typeOptions.forEach { (v, label) ->
                ChoiceButton(label, selected = detailType == v,
                    modifier = Modifier.width(140.dp)) { detailType = v }
            }
        }

        SectionCard("$detailTitle — বিস্তারিত তারিখ", trailing = "${bn(details.size)} দিন") {
            if (details.isEmpty())
                Text("এখনো কোনো ছুটি বা অনুপস্থিতির রেকর্ড নেই।", color = TextMuted)
            else {
                Row(Modifier.fillMaxWidth()) {
                    listOf("সিরিয়াল", "তারিখ", "ধরন / বর্ণনা", "দিন", "কাজ").forEach {
                        Text(it, color = TextMuted, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                }
                details.forEachIndexed { i, x ->
                    val p = x.date.split("-")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(bn(x.serial ?: (i + 1)), color = TextMain,
                            modifier = Modifier.weight(0.6f))
                        Text("${bn(p[2].toInt())} ${BN_MONTHS[p[1].toInt() - 1]} ${bnYear(p[0].toInt())}",
                            color = TextMain, modifier = Modifier.weight(1.4f), fontSize = 13.sp)
                        Text(SalaryLogic.leaveLabel(x.type) +
                            (if (x.reason.isNotBlank() && !x.auto) " · ${x.reason}" else "") +
                            (if (x.auto) " (স্বয়ংক্রিয়)" else ""),
                            color = TextMain, modifier = Modifier.weight(1.4f), fontSize = 13.sp)
                        Text("১", color = TextMain, modifier = Modifier.weight(0.4f))
                        if (!x.auto && x.recordId != null) {
                            Row(Modifier.weight(1.2f)) {
                                TextButton(onClick = {
                                    val r = manual.firstOrNull { it.id == x.recordId }
                                    if (r != null) {
                                        editId = r.id; type = r.type; reason = r.reason
                                        selectedDates = r.dates; calendarOpen = true
                                        r.dates.firstOrNull()?.let {
                                            calYm = YearMonth.from(LocalDate.parse(it))
                                        }
                                    }
                                }) { Text("সম্পাদনা", fontSize = 12.sp) }
                                TextButton(onClick = {
                                    manual = manual.filter { it.id != x.recordId }
                                    store.saveLeave(manual)
                                    notice = "ছুটির রেকর্ড মুছে ফেলা হয়েছে"
                                }) { Text("মুছুন", fontSize = 12.sp, color = Color(0xFFFF9B9B)) }
                            }
                        } else Text("—", color = TextMuted, modifier = Modifier.weight(1.2f))
                    }
                }
            }
        }

        // সরকারি / অন্যান্য ছুটির ক্যালেন্ডার
        val (official, other) = holidays
        val cal = SalaryLogic.workCalendar(daily, calYm, official, other)
        SectionCard("সরকারি ছুটি") {
            Text("ক্যালেন্ডার থেকে একাধিক তারিখ নির্বাচন করে সরকারি ছুটি সংরক্ষণ করুন।",
                color = TextMuted)
            CalendarHead(calYm, "তারিখ নির্বাচন করুন") {
                calYm = calYm.plusMonths(it); onMonth(calYm)
            }
            CalendarGrid(calYm,
                holidayPick.filter { it.startsWith(calYm.toString()) }
                    .map { it.substring(8).toInt() }.toSet(),
                (official + other).filter { it.startsWith(calYm.toString()) }
                    .map { it.substring(8).toInt() }.toSet()) { d ->
                val date = calYm.atDay(d).toString()
                holidayPick = if (date in holidayPick) holidayPick - date else holidayPick + date
            }
            Text("নির্বাচিত তারিখ: ${bn(holidayPick.size)}", color = TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    if (holidayPick.isEmpty()) notice = "ছুটির তারিখ নির্বাচন করুন"
                    else {
                        holidays = (official + holidayPick) to (other - holidayPick)
                        store.saveHolidays(holidays.first, holidays.second)
                        holidayPick = emptySet(); notice = "সরকারি ছুটি সংরক্ষিত"
                    }
                }, modifier = Modifier.weight(1f)) { Text("সরকারি ছুটি সংরক্ষণ") }
                OutlinedButton(onClick = {
                    if (holidayPick.isEmpty()) notice = "ছুটির তারিখ নির্বাচন করুন"
                    else {
                        holidays = (official - holidayPick) to (other + holidayPick)
                        store.saveHolidays(holidays.first, holidays.second)
                        holidayPick = emptySet(); notice = "অন্যান্য ছুটি সংরক্ষিত"
                    }
                }, modifier = Modifier.weight(1f)) { Text("অন্যান্য ছুটি সংরক্ষণ") }
            }
            val monthOfficial = official.filter { it.startsWith(calYm.toString()) }.sorted()
            if (monthOfficial.isEmpty()) Text("কোনো তারিখ যোগ করা হয়নি", color = TextMuted)
            monthOfficial.forEach { date ->
                RowKV("${bn(date.substring(8).toInt())} ${BN_MONTHS[calYm.monthValue - 1]}", "")
                TextButton(onClick = {
                    holidays = (official - date) to other
                    store.saveHolidays(holidays.first, holidays.second)
                }) { Text("মুছুন", color = Color(0xFFFF9B9B)) }
            }
            Text("অন্যান্য ছুটি", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            val monthOther = other.filter { it.startsWith(calYm.toString()) }.sorted()
            if (monthOther.isEmpty()) Text("কোনো তারিখ যোগ করা হয়নি", color = TextMuted)
            monthOther.forEach { date ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${bn(date.substring(8).toInt())} ${BN_MONTHS[calYm.monthValue - 1]}",
                        color = TextMain)
                    TextButton(onClick = {
                        holidays = official to (other - date)
                        store.saveHolidays(holidays.first, holidays.second)
                    }) { Text("মুছুন", color = Color(0xFFFF9B9B)) }
                }
            }
            Text("মাসের মোট কার্যদিবস = ${bn(cal.calendarDays)} − ${bn(cal.fridays)} − " +
                "${bn(cal.officialHolidayCount)} − ${bn(cal.otherHolidayCount)} = " +
                bn(cal.workingDays), color = Mint, fontWeight = FontWeight.Bold)
        }
    }
}

// ================= বেতন ইতিহাস (salaryHistoryView হুবহু) =================

@Composable
fun HistoryScreen(
    all: List<DailyRecord>, monthlyTotal: Double,
    onOpenMonth: (YearMonth) -> Unit, onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    val structure = remember(monthlyTotal) { store.structureOrDefault(monthlyTotal) }
    var monthly by remember { mutableStateOf(store.loadMonthly()) }
    var year by remember { mutableStateOf(YearMonth.now().year) }
    var formYear by remember { mutableStateOf(YearMonth.now().year) }
    var formMonth by remember { mutableStateOf(YearMonth.now().monthValue) }
    var editing by remember { mutableStateOf<MonthlyRecord?>(null) }
    var detailed by remember { mutableStateOf(false) }
    var autoMode by remember { mutableStateOf(true) }
    var payText by remember { mutableStateOf("") }
    var ohText by remember { mutableStateOf("") }
    var fundText by remember { mutableStateOf(numTextLocal(structure.fundDed)) }
    var notice by remember { mutableStateOf("") }
    // বিস্তারিত মোডের ক্ষেত্র
    var dBonus by remember { mutableStateOf("") }; var dShift by remember { mutableStateOf("") }
    var dFestival by remember { mutableStateOf("") }; var dBus by remember { mutableStateOf("") }
    var dArrears by remember { mutableStateOf("") }; var dQs by remember { mutableStateOf("") }
    var dRelative by remember { mutableStateOf("") }; var dLoan by remember { mutableStateOf("") }
    var dQsDed by remember { mutableStateOf("") }; var dAdvance by remember { mutableStateOf("") }
    var dAdj by remember { mutableStateOf("") }; var dAbsence by remember { mutableStateOf("") }
    var dTax by remember { mutableStateOf("") }; var dStamp by remember { mutableStateOf("") }
    var dUnpaid by remember { mutableStateOf("") }; var dMaternity by remember { mutableStateOf("") }

    fun num(s: String) = s.toDoubleOrNull() ?: 0.0
    val formYm = YearMonth.of(formYear, formMonth)
    val holidays = remember { store.loadHolidays() }
    val auto = SalaryLogic.histAutoTotal(all, formYm, num(ohText), num(fundText),
        structure, editing?.otRate ?: 0.0, holidays.first, holidays.second)
    val detailedRecord = MonthlyRecord(
        y = formYear, m = formMonth, sal = structure.total, bonus = num(dBonus),
        shift = num(dShift), festival = num(dFestival), oh = num(ohText),
        fund = num(fundText), transport = num(dBus), arrears = num(dArrears),
        qs = num(dQs), relativeDed = num(dRelative), loan = num(dLoan),
        qsDed = num(dQsDed), advance = num(dAdvance), adjustment = num(dAdj),
        absenceDed = num(dAbsence), incomeTax = num(dTax), stamp = num(dStamp),
        unpaidDed = num(dUnpaid), maternityAdjustment = num(dMaternity),
        manualFields = true, tAuto = false,
        manualPay = if (autoMode) null else payText.toDoubleOrNull()
    )
    val detailedCalc = SalaryLogic.calcMonthly(detailedRecord, structure)

    fun loadForm(r: MonthlyRecord?) {
        editing = r
        if (r == null) {
            autoMode = true; payText = ""; ohText = ""
            fundText = numTextLocal(structure.fundDed); detailed = false
        } else {
            formYear = r.y; formMonth = r.m; year = r.y
            autoMode = r.tAuto; detailed = r.manualFields
            payText = if (r.tAuto) "" else numTextLocal(r.pay)
            ohText = r.oh?.let { numTextLocal(it) } ?: ""
            fundText = numTextLocal(r.fund)
            dBonus = numTextLocal(r.bonus); dShift = numTextLocal(r.shift)
            dFestival = numTextLocal(r.festival); dBus = numTextLocal(r.transport)
            dArrears = numTextLocal(r.arrears); dQs = numTextLocal(r.qs)
            dRelative = numTextLocal(r.relativeDed); dLoan = numTextLocal(r.loan)
            dQsDed = numTextLocal(r.qsDed); dAdvance = numTextLocal(r.advance)
            dAdj = numTextLocal(r.adjustment); dAbsence = numTextLocal(r.absenceDed)
            dTax = numTextLocal(r.incomeTax); dStamp = numTextLocal(r.stamp)
            dUnpaid = numTextLocal(r.unpaidDed); dMaternity = numTextLocal(r.maternityAdjustment)
        }
    }

    // আমদানির আগে যাচাই/নিশ্চিতকরণ (মূল importSalarySheet হুবহু):
    // ফাইল পড়ে সারাংশ দেখানো হয়; নিশ্চিত না করলে কিছুই সংরক্ষিত হয় না।
    var pendingImport by remember {
        mutableStateOf<ParityBatch4Logic.ImportCheck.Ready?>(null) }
    var pendingJson by remember {
        mutableStateOf<Pair<List<MonthlyRecord>, org.json.JSONObject?>?>(null) }
    fun checkRows(rows: List<List<String>>) {
        when (val check = ParityBatch4Logic.checkSheetRows(rows,
            monthly.map { "${it.y}-${it.m}" }.toSet())) {
            is ParityBatch4Logic.ImportCheck.Error -> notice = check.message
            is ParityBatch4Logic.ImportCheck.Ready -> pendingImport = check
        }
    }
    val csvImport = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)
                ?.readBytes() ?: ByteArray(0)
            when {
                XlsxParser.isXlsx(bytes) ->
                    checkRows(XlsxParser.parse(bytes.inputStream()))
                XlsParser.isXls(bytes) ->
                    checkRows(XlsParser.parse(bytes))
                else -> checkRows(ParityBatch4Logic.parseCsvRows(
                    bytes.toString(Charsets.UTF_8)))
            }
        }.onFailure { notice = "শীট পড়া যায়নি: ${it.message}" }
    }
    val jsonImport = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.readText() ?: ""
            val root = org.json.JSONObject(text)
            if (root.optString("app") != "salary" ||
                root.optString("kind") != "history-import" ||
                root.optJSONArray("rec") == null)
                throw IllegalArgumentException(
                    "এটি Smart Salary-এর ব্যক্তিগত ইতিহাস ফাইল নয়")
            val arr = root.getJSONArray("rec")
            val fresh = mutableListOf<MonthlyRecord>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                // মূল importHistoryFile: rec-এর সব ক্ষেত্র হুবহু
                val r = store.parseMonthlyRecord(o)
                if (r.y > 0 && r.m in 1..12 &&
                    monthly.none { it.y == r.y && it.m == r.m } &&
                    fresh.none { it.y == r.y && it.m == r.m }) {
                    fresh.add(r)
                }
            }
            if (fresh.isEmpty())
                notice = "নতুন কোনো মাস পাওয়া যায়নি। সব মাস আগেই সংরক্ষিত আছে।"
            else pendingJson = fresh to root.optJSONObject("fund")
        }.onFailure { notice = "JSON পড়া যায়নি: ${it.message}" }
    }
    // নমুনা শীট download: ফাইল হিসেবে সংরক্ষণ (মূল Blob download হুবহু)
    val sampleDownload = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(),
                    0xBF.toByte())) // UTF-8 BOM (মূল \uFEFF)
                out.write(ParityBatch4Logic.TEMPLATE_CSV
                    .toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("ফাইল খোলা যায়নি")
            notice = "নমুনা শীট সংরক্ষিত হয়েছে: " +
                ParityBatch4Logic.TEMPLATE_NAME
        }.onFailure { notice = "নমুনা শীট সংরক্ষণ হয়নি: ${it.message}" }
    }

    // মূল salaryHistoryView: R = recs() (calcR পুনঃহিসাবসহ),
    // fund = rec.fund ?? legacy fund_hist
    val recs = loadRecs(context, store, structure, monthly)
    val fundHist = remember(monthly) { store.fundHistMap() }
    fun fundFor(r: MonthlyRecord?) =
        SalaryLogic.legacyFundFor(r, r?.y ?: year, r?.m ?: 1, fundHist)
    val yearRecords = recs.filter { it.y == year }
    val allReceived = recs.sumOf { it.pay }
    val allFund = recs.sumOf { fundFor(it) }
    val allEarned = allReceived + allFund

    // আমদানি নিশ্চিতকরণ (মূল confirm হুবহু)
    pendingImport?.let { check ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("শীট যাচাই সম্পন্ন") },
            text = { Text(check.confirmMessage()) },
            confirmButton = {
                TextButton(onClick = {
                    check.fresh.forEach { r ->
                        monthly = store.upsertMonthly(
                            ParityBatch4Logic.toRecord(r))
                    }
                    notice = "${bn(check.fresh.size)} মাসের বেতন শীট থেকে " +
                        "সফলভাবে যোগ হয়েছে।"
                    pendingImport = null
                }) { Text("যোগ করুন") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text("বাতিল") }
            })
    }
    pendingJson?.let { (fresh, fundObj) ->
        AlertDialog(
            onDismissRequest = { pendingJson = null },
            title = { Text("ইতিহাস আমদানি") },
            text = { Text("${bn(fresh.size)}টি নতুন মাস যোগ হবে। " +
                "আগে থেকে থাকা মাস অপরিবর্তিত আছে। যোগ করবেন?") },
            confirmButton = {
                TextButton(onClick = {
                    fresh.forEach { monthly = store.upsertMonthly(it) }
                    // মূল: fund_hist মেশানো (আগের মান থাকলে অক্ষত)
                    fundObj?.let { store.mergeFundHistJson(it) }
                    notice = "${bn(fresh.size)} মাসের পুরোনো ইতিহাস যোগ " +
                        "হয়েছে। আগে থেকে থাকা মাস অপরিবর্তিত আছে।"
                    pendingJson = null
                }) { Text("যোগ করুন") }
            },
            dismissButton = {
                TextButton(onClick = { pendingJson = null }) {
                    Text("বাতিল") }
            })
    }

    SalaryShell(onBack) {
        // উপরে বেতন কাঠামো কার্ড (বর্তমান কাঠামোর সারাংশ)
        SectionCard("বেতন কাঠামো") {
            RowKV("মূল বেতন", BnFormat.tk(structure.basic))
            RowKV("বাড়ি ভাড়া ভাতা", BnFormat.tk(structure.house))
            RowKV("চিকিৎসা ভাতা", BnFormat.tk(structure.medical))
            RowKV("যাতায়াত ভাতা", BnFormat.tk(structure.travel))
            RowKV("খাদ্য ভাতা", BnFormat.tk(structure.food))
            structure.extraComponents.forEach { (name, amount) ->
                RowKV(name, BnFormat.tk(amount))
            }
            if (structure.adj != 0.0)
                RowKV("সমন্বয় (+/−)", BnFormat.tk(structure.adj))
            RowKV("বর্তমান মাসিক মোট বেতন", BnFormat.tk(structure.total),
                bold = true, mint = true)
        }
        SectionCard {
            Text("♛ আপনার মোট অর্জিত টাকা", color = Mint,
                fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(BnFormat.tk(allEarned), color = Mint,
                fontWeight = FontWeight.Bold, fontSize = 30.sp)
            Text("চাকরিতে যোগদানের পর থেকে সর্বমোট অর্জন", color = TextMuted)
            RowKV("◉ হাতে মোট প্রাপ্ত", BnFormat.tk(allReceived))
            RowKV("▣ ভবিষ্যৎ তহবিলে মোট কর্তন", BnFormat.tk(allFund), mint = true)
            Text("মোট অর্জিত = হাতে প্রাপ্ত + ভবিষ্যৎ তহবিল",
                color = TextMuted, fontSize = 12.sp)
        }

        SectionCard("পূর্ববর্তী মাসের বেতন") {
            Text("যে মাসের হিসাব আগে যোগ হয়নি, সেটি নতুন করে লিখুন। " +
                "আগে সংরক্ষিত মাসের তথ্য সম্পাদনা করেও সংরক্ষণ করতে পারবেন।",
                color = TextMuted)
            OutlinedButton(onClick = { loadForm(null) }) {
                Text("＋ নতুন মাসের হিসাব যোগ করুন")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceButton("স্বয়ংক্রিয় / প্রাপ্য", selected = !detailed,
                    modifier = Modifier.weight(1f)) { detailed = false }
                ChoiceButton("বিস্তারিত হিসাব", selected = detailed,
                    modifier = Modifier.weight(1f)) { detailed = true }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DropdownField("বছর", (2023..2028).map { bnYear(it) }, bnYear(formYear),
                    Modifier.weight(1f)) { label ->
                    formYear = (2023..2028).first { bnYear(it) == label }; year = formYear
                }
                DropdownField("মাস", BN_MONTHS, BN_MONTHS[formMonth - 1],
                    Modifier.weight(1f)) { formMonth = BN_MONTHS.indexOf(it) + 1 }
            }
            NumberField("হাতে প্রাপ্ত মোট বেতন (৳)",
                if (autoMode && !detailed) auto.total.toString() else payText,
                { payText = it; autoMode = false },
                placeholder = "স্বয়ংক্রিয় হিসাব")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("ওভারটাইম ঘণ্টা", ohText, { ohText = it },
                    Modifier.weight(1f), placeholder = "০")
                NumberField("ভবিষ্যৎ তহবিল কর্তন (৳)", fundText,
                    { fundText = it }, Modifier.weight(1f))
            }
            if (detailed) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("হাজিরা বোনাস", dBonus, { dBonus = it }, Modifier.weight(1f))
                    NumberField("শিফট ভাতা", dShift, { dShift = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("উৎসব বোনাস", dFestival, { dFestival = it }, Modifier.weight(1f))
                    NumberField("বাস ভাড়া কর্তন", dBus, { dBus = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("বকেয়া (৳)", dArrears, { dArrears = it }, Modifier.weight(1f))
                    NumberField("কিউ এস", dQs, { dQs = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("স্বজন কর্তন (৳)", dRelative, { dRelative = it }, Modifier.weight(1f))
                    NumberField("অগ্রিম ঋণ (৳)", dLoan, { dLoan = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("কিউ এস কর্তন (৳)", dQsDed, { dQsDed = it }, Modifier.weight(1f))
                    NumberField("অগ্রিম (৳)", dAdvance, { dAdvance = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("সমন্বয় (+/−)", dAdj, { dAdj = it }, Modifier.weight(1f))
                    NumberField("অনুপস্থিত কর্তন (৳)", dAbsence, { dAbsence = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("আয়কর (৳)", dTax, { dTax = it }, Modifier.weight(1f))
                    NumberField("রেভেনিউ স্ট্যাম্প (৳)", dStamp, { dStamp = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("বিনা বেতনে কর্তন (৳)", dUnpaid, { dUnpaid = it }, Modifier.weight(1f))
                    NumberField("মাতৃত্বকালীন সমন্বয় (৳)", dMaternity,
                        { dMaternity = it }, Modifier.weight(1f))
                }
                Text("ওটি হার = মূল মজুরি / ২০৮ × ২; মোট ওটি = ওটি হার × ওভারটাইম ঘণ্টা।",
                    color = TextMuted, fontSize = 12.sp)
                RowKV("বিস্তারিত হিসাবের প্রাপ্য", BnFormat.tk(detailedCalc.pay),
                    bold = true, mint = true)
            }
            Text(if (autoMode) "হিসাব: স্বয়ংক্রিয় (সূত্র অনুযায়ী)"
                else "হিসাব: ম্যানুয়াল — মোট বেতন আপনি নিজে লিখেছেন", color = TextMuted)
            val b = auto.bonuses
            Text("Leave ${bn(b.leaveDays)} দিন · অনুপস্থিত ${bn(b.absentDays)} দিন · " +
                "কার্যদিবস ${bn(b.workingDays)} · ক্যালেন্ডার এন্ট্রি " +
                "${bn(b.recordedCalendarDays)}/${bn(formYm.lengthOfMonth())} দিন · " +
                (if (b.isComplete) "মাসের তথ্য সম্পূর্ণ"
                 else "সব দিনের ইনপুট সম্পূর্ণ হলে বোনাস যুক্ত হবে") +
                " · হাজিরা বোনাস ${BnFormat.tk(auto.att)} · শিফট ভাতা " +
                "${BnFormat.tk(SalaryCalculator.round2(auto.shift))} · উৎসব বোনাস " +
                "${BnFormat.tk(auto.festival)} · টিফিন/নাইট বিল ${BnFormat.tk(auto.tn)} · " +
                "ওভারটাইম ${BnFormat.tk(SalaryCalculator.round2(auto.ot))} · সর্বমোট বেতন " +
                "${BnFormat.tk(SalaryCalculator.round2(auto.gross))} · কর্তন " +
                BnFormat.tk(SalaryCalculator.round2(auto.fund + auto.bus)),
                color = TextMuted, fontSize = 13.sp)
            OutlinedButton(onClick = { autoMode = true; payText = "" }) {
                Text("স্বয়ংক্রিয় হিসাবে ফিরুন")
            }
            Button(onClick = {
                val existing = monthly.firstOrNull { it.y == formYear && it.m == formMonth }
                val editingSame = editing != null && editing!!.y == formYear &&
                    editing!!.m == formMonth
                when {
                    existing != null && !editingSame ->
                        notice = "এই মাসের হিসাব আগে থেকেই আছে। " +
                            "তালিকার সম্পাদনা বোতাম ব্যবহার করুন।"
                    !autoMode && payText.isBlank() && !detailed ->
                        notice = "প্রাপ্ত মোট বেতন লিখুন, অথবা স্বয়ংক্রিয় হিসাবে ফিরুন।"
                    else -> {
                        // মূল saveMonth/saveDetailedMonth হুবহু:
                        // সাধারণ v:2 + add/ded + leave/duty snapshot;
                        // বিস্তারিত রেকর্ডে pay/tn সংরক্ষিত হয় না
                        // (calcR পুনঃহিসাবে pay আসে)।
                        val rec = if (detailed) detailedCalc.copy(
                            otRate = structure.otRate, tn = 0.0,
                            pay = 0.0, hasPay = false)
                        else MonthlyRecord(
                            y = formYear, m = formMonth, v = 2, sal = auto.base,
                            bonus = auto.att, shift = auto.shift, festival = auto.festival,
                            tn = auto.tn, otRate = auto.rate, oh = num(ohText), ot = auto.ot,
                            fund = num(fundText), transport = auto.bus,
                            add = auto.att + auto.shift + auto.festival +
                                auto.ot + auto.tn,
                            ded = num(fundText) + auto.bus,
                            leaveDays = auto.bonuses.leaveDays,
                            dutyDays = auto.bonuses.dutyDays,
                            pay = SalaryCalculator.round2(
                                if (autoMode) auto.total
                                else max(0.0, num(payText))),
                            tAuto = autoMode)
                        monthly = store.upsertMonthly(rec)
                        notice = "${BN_MONTHS[formMonth - 1]} ${bnYear(formYear)} সংরক্ষিত — " +
                            "প্রাপ্য ${BnFormat.tk(
                                if (detailed) detailedCalc.pay else rec.pay)}"
                        editing = rec
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("সংরক্ষণ / সংশোধন") }
            if (editing != null) {
                OutlinedButton(onClick = { loadForm(null) },
                    modifier = Modifier.fillMaxWidth()) { Text("নতুন মাসের ইনপুট") }
                OutlinedButton(onClick = {
                    monthly = store.deleteMonthly(editing!!.y, editing!!.m)
                    notice = "রেকর্ড মুছে ফেলা হয়েছে"; loadForm(null)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("এই মাসের রেকর্ড মুছুন", color = Color(0xFFFF9B9B))
                }
            }
            if (notice.isNotEmpty()) Text(notice, color = Mint, fontSize = 13.sp)
            Text("সূত্র: সর্বমোট বেতন = মূল বেতন + হাজিরা বোনাস + শিফট ভাতা + " +
                "নির্ধারিত মাসের উৎসব বোনাস + টিফিন/নাইট বিল + ওভারটাইম। " +
                "প্রাপ্য = সর্বমোট বেতন − ভবিষ্যৎ তহবিল − বাস ভাড়া। " +
                "প্রাপ্য টাকা নিজে লিখলে সেটাই সংরক্ষিত হবে।",
                color = TextMuted, fontSize = 13.sp)
        }

        SectionCard("${bnYear(year)} সালের মাসভিত্তিক বেতন ও ভবিষ্যৎ তহবিল") {
            DropdownField("বছর", (2023..2028).map { bnYear(it) }, bnYear(year)) { label ->
                year = (2023..2028).first { bnYear(it) == label }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("মাস", "হাতে প্রাপ্ত", "তহবিল কর্তন", "মোট অর্জিত",
                    "ওভারটাইম ঘণ্টা", "ওভারটাইম বিল", "").forEach {
                    Text(it, color = TextMuted, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
            }
            var totalPay = 0.0; var totalFund = 0.0; var totalOtH = 0.0; var totalOtBill = 0.0
            (1..12).forEach { m ->
                val r = yearRecords.firstOrNull { it.m == m }
                val f = SalaryLogic.legacyFundFor(r, year, m, fundHist)
                val hours = SalaryLogic.monthOtHours(
                    all, YearMonth.of(year, m), r)
                val otBill = if (r != null && r.ot > 0) r.ot
                    else hours * (r?.otRate ?: structure.otRate)
                if (r != null) totalPay += r.pay
                totalFund += f // legacy fund মাসের রেকর্ড না থাকলেও মোটে
                totalOtH += hours; totalOtBill += otBill
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(BN_MONTHS[m - 1], color = TextMain, fontSize = 12.sp,
                        modifier = Modifier.weight(1f))
                    Text(r?.let { BnFormat.tk(it.pay) } ?: "—", color = TextMain,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (f > 0) BnFormat.tk(f) else "—", color = TextMain,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(r?.let { BnFormat.tk(it.pay + f) } ?: "—", color = TextMain,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(bn(hours), color = TextMain, fontSize = 12.sp,
                        modifier = Modifier.weight(1f))
                    Text(BnFormat.tk(otBill), color = TextMain, fontSize = 12.sp,
                        modifier = Modifier.weight(1f))
                    if (r != null) TextButton(onClick = { loadForm(r) },
                        modifier = Modifier.weight(1f)) {
                        Text("সম্পাদনা", fontSize = 11.sp)
                    } else Text("—", color = TextMuted, modifier = Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Text("সর্বমোট", color = TextMain, fontWeight = FontWeight.Bold,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(BnFormat.tk(totalPay), color = TextMain, fontWeight = FontWeight.Bold,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(BnFormat.tk(totalFund), color = TextMain, fontWeight = FontWeight.Bold,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(BnFormat.tk(totalPay + totalFund), color = TextMain,
                    fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(bn(totalOtH), color = TextMain, fontWeight = FontWeight.Bold,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(BnFormat.tk(totalOtBill), color = TextMain,
                    fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
            TextButton(onClick = { onOpenMonth(YearMonth.of(year, formMonth)) }) {
                Text("বিস্তারিত রিপোর্ট দেখুন")
            }
        }

        val chartValues = (1..12).map { m ->
            yearRecords.firstOrNull { it.m == m }?.pay ?: 0.0
        }
        SectionCard("${bnYear(year)} সালের আয় — বার চার্ট") {
            BarChart(chartValues, BN_MONTHS.map { it.take(3) })
        }
        SectionCard("${bnYear(year)} সালের আয় — লাইন চার্ট") {
            LineChart(chartValues, BN_MONTHS.map { it.take(3) })
        }

        SectionCard("Excel / CSV শীট থেকে বেতন আমদানি") {
            Text("Excel-এর .xlsx / .xls অথবা .csv ফাইল সরাসরি নির্বাচন করুন। " +
                "প্রথম সারিতে কলামের নাম থাকতে হবে। আমদানির আগে মাসভিত্তিক তথ্য যাচাই করে " +
                "নিশ্চিত করা হবে; আগে থাকা মাসের তথ্য বদলাবে না।", color = TextMuted)
            OutlinedButton(onClick = {
                sampleDownload.launch(ParityBatch4Logic.TEMPLATE_NAME)
            }) { Text("⬇ নমুনা Excel/CSV শীট") }
            FieldLabel("আপনার বেতনের শীট নির্বাচন করুন")
            OutlinedButton(onClick = { csvImport.launch("*/*") },
                modifier = Modifier.fillMaxWidth()) { Text("CSV শীট নির্বাচন করুন") }
            Text("প্রয়োজনীয় কলাম: বছর, মাস, হাতে প্রাপ্ত বেতন। " +
                "ঐচ্ছিক: ভবিষ্যৎ তহবিল, ওভারটাইম ঘণ্টা। " +
                "(.xlsx, পুরোনো .xls ও CSV সরাসরি পড়া হয়)",
                color = TextMuted, fontSize = 12.sp)
            Text("Smart Salary JSON ব্যাকআপ", color = TextMain,
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("আগের Smart Salary ইতিহাস JSON ফাইল থাকলে সেটিও এখানে আমদানি করা যাবে।",
                color = TextMuted)
            OutlinedButton(onClick = { jsonImport.launch("*/*") },
                modifier = Modifier.fillMaxWidth()) { Text("JSON ফাইল নির্বাচন করুন") }
            if (notice.isNotEmpty()) Text(notice, color = Mint, fontSize = 13.sp)
        }
    }
}

private fun numTextLocal(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

// ================= রিপোর্ট (reportsView হুবহু) =================

@Composable
fun ReportScreen(
    records: List<DailyRecord>, monthlyTotal: Double, ym: YearMonth,
    onMonth: (YearMonth) -> Unit, onBack: () -> Unit,
    allRecords: List<DailyRecord> = records
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    val structure = remember(monthlyTotal) { store.structureOrDefault(monthlyTotal) }
    // মূল reportsView(u, R): R = recs() calcR পুনঃহিসাবসহ
    val monthly = remember { loadRecs(context, store, structure) }
    var year by remember { mutableStateOf(ym.year) }
    var month by remember { mutableStateOf(ym.monthValue) } // 0 = সারা বছর
    var kind by remember { mutableStateOf("ot") }
    var shiftFilter by remember { mutableStateOf("all") }

    val source = (if (allRecords.isNotEmpty()) allRecords else records).filter { e ->
        val p = e.date.split("-").mapNotNull { it.toIntOrNull() }
        p.size == 3 && p[0] == year && (kind == "annual" || month == 0 || p[1] == month)
    }
    val data = source.filter { shiftFilter == "all" || it.shift == shiftFilter }
        .sortedBy { it.date }
    val rows = data.map { it to SalaryLogic.dayResult(it, structure) }
    fun total(k: (SalaryCalculator.DayResult) -> Double) = rows.sumOf { k(it.second) }
    val hours = rows.sumOf { it.first.overtimeHours }
    fun count(v: String) = rows.count { it.first.status == v }
    val otRows = rows.filter { it.first.overtimeHours > 0 }
    val shifts = listOf("General" to "General Duty", "A" to "A Shift", "B" to "B Shift")
    val tabs = listOf("ot" to "ওভারটাইম", "monthly" to "মাসিক", "annual" to "বার্ষিক",
        "attendance" to "উপস্থিতি", "finance" to "আয়-ব্যয়")
    val title = tabs.firstOrNull { it.first == kind }?.second ?: "রিপোর্ট"

    @Composable
    fun DetailCard(cardTitle: String) {
        SectionCard(cardTitle) {
            if (rows.isEmpty()) Text("এই সময়ের কোনো দৈনিক ইনপুট নেই।", color = TextMuted)
            else {
                Row(Modifier.fillMaxWidth()) {
                    listOf("তারিখ", "শিফট", "OT", "অবস্থা", "মজুরি", "OT বিল",
                        "টিফিন/নাইট", "মোট").forEach {
                        Text(it, color = TextMuted, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                }
                rows.forEach { (e, c) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(e.date, color = TextMain, fontSize = 11.sp,
                            modifier = Modifier.weight(1.4f))
                        Text(e.shift.ifBlank { "—" }, color = TextMain, fontSize = 11.sp,
                            modifier = Modifier.weight(1f))
                        Text(bn(e.overtimeHours), color = TextMain, fontSize = 11.sp,
                            modifier = Modifier.weight(0.7f))
                        Text(e.status, color = TextMain, fontSize = 11.sp,
                            modifier = Modifier.weight(1.2f))
                        Text(BnFormat.tk(c.wage), color = TextMain, fontSize = 11.sp,
                            modifier = Modifier.weight(1f))
                        Text(BnFormat.tk(c.ot), color = TextMain, fontSize = 11.sp,
                            modifier = Modifier.weight(1f))
                        Text(BnFormat.tk(c.tiffin + c.night), color = TextMain,
                            fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Text(BnFormat.tk(c.total), color = TextMain, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    SalaryShell(onBack) {
        HeroCard(title = "রিপোর্ট সেন্টার · $title",
            desc = "দৈনিক ইনপুট ও সংরক্ষিত বেতন রেকর্ড থেকে তথ্যভিত্তিক বিশ্লেষণ।")
        Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            tabs.forEach { (k, label) ->
                ChoiceButton(label, selected = kind == k,
                    modifier = Modifier.width(110.dp)) { kind = k }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DropdownField("বছর", listOf(2024, 2025, 2026, 2027, year).distinct().sorted()
                .map { bnYear(it) }, bnYear(year), Modifier.weight(1f)) { label ->
                year = listOf(2024, 2025, 2026, 2027, year).distinct()
                    .first { bnYear(it) == label }
            }
            DropdownField("মাস", listOf("সারা বছর") + BN_MONTHS,
                if (month == 0) "সারা বছর" else BN_MONTHS[month - 1],
                Modifier.weight(1f)) { label ->
                month = if (label == "সারা বছর") 0 else BN_MONTHS.indexOf(label) + 1
                if (month > 0) onMonth(YearMonth.of(year, month))
            }
        }
        DropdownField("শিফট ফিল্টার",
            listOf("সব শিফট", "General", "A", "B"),
            if (shiftFilter == "all") "সব শিফট" else shiftFilter) { label ->
            shiftFilter = if (label == "সব শিফট") "all" else label
        }
        Text("বছর: ${bnYear(year)} · মাস: " +
            (if (month == 0) "সারা বছর" else BN_MONTHS[month - 1]) +
            " · শিফট: " + if (shiftFilter == "all") "সব শিফট" else shiftFilter,
            color = TextMuted, fontSize = 13.sp)

        when (kind) {
            "ot" -> {
                KpiGrid(listOf(
                    "মোট OT ঘণ্টা" to bn(hours), "OT বিল" to BnFormat.tk(total { it.ot }),
                    "OT দিন" to bn(otRows.size),
                    "গড় OT / দিন" to bn(if (otRows.isNotEmpty())
                        SalaryCalculator.round2(hours / otRows.size * 10) / 10 else 0.0)
                ))
                SectionCard("শিফটভিত্তিক বিশ্লেষণ") {
                    shifts.forEach { (key, name) ->
                        val a = rows.filter { it.first.shift == key }
                        RowKV("$name · ${bn(a.size)} দিন / " +
                            "${bn(a.sumOf { it.first.overtimeHours })} ঘণ্টা",
                            BnFormat.tk(a.sumOf { it.second.ot }))
                    }
                }
                SectionCard("OT ঘণ্টার ধরন") {
                    // শুধু ইনপুটে থাকা ঘণ্টার ধরন (dynamic category)
                    otRows.map { it.first.overtimeHours }.distinct().sorted()
                        .forEach { h ->
                        val a = otRows.filter { it.first.overtimeHours == h }
                        RowKV("${bn(h)} ঘণ্টা · ${bn(a.size)} দিন",
                            BnFormat.tk(a.sumOf { it.second.ot }))
                    }
                    if (otRows.isEmpty())
                        Text("এখনো কোনো ওভারটাইম ইনপুট নেই।", color = TextMuted)
                }
                DetailCard("দিনভিত্তিক OT তালিকা")
            }
            "attendance" -> {
                val present = count("কাজ") + count("উপস্থিত")
                val leave = count("ছুটি")
                val friday = count("শুক্রবার") + count("হলিডে")
                val absent = count("অনুপস্থিত")
                val valid = present + leave + friday + absent
                KpiGrid(listOf(
                    "উপস্থিতি" to bn(present), "ছুটি" to bn(leave),
                    "শুক্রবার / হলিডে" to bn(friday), "অনুপস্থিতি" to bn(absent),
                    "উপস্থিতির হার" to
                        "${bn(if (valid > 0) Math.round(present * 100.0 / valid) else 0)}%"
                ))
                SectionCard("শিফটভিত্তিক উপস্থিতি") {
                    shifts.forEach { (key, name) ->
                        val a = rows.filter { it.first.shift == key }
                        RowKV(name, "${bn(a.count { it.first.status in listOf("কাজ", "উপস্থিত") })}" +
                            " / ${bn(a.size)}")
                    }
                }
                DetailCard("দৈনিক উপস্থিতির বিস্তারিত")
            }
            "monthly", "annual" -> {
                val salaryRecords = monthly.filter {
                    it.y == year && (kind == "annual" || month == 0 || it.m == month)
                }
                KpiGrid(listOf(
                    (if (kind == "annual") "বার্ষিক দৈনিক আয়" else "মোট দৈনিক আয়") to
                        BnFormat.tk(total { it.total }),
                    "কার্য দিবস" to bn(rows.count { it.first.status != "অনুপস্থিত" }),
                    "OT ঘণ্টা" to bn(hours),
                    "সংরক্ষিত বেতন রেকর্ড" to bn(salaryRecords.size)
                ))
                SectionCard(if (kind == "annual") "১২ মাসের আয়" else "দিনভিত্তিক আয়") {
                    if (kind == "annual") {
                        BarChart((1..12).map { m ->
                            rows.filter { it.first.date.substring(5, 7).toInt() == m }
                                .sumOf { it.second.total }
                        }, BN_MONTHS.map { it.take(3) })
                    } else {
                        val byDay = rows.groupBy { it.first.date.substring(8, 10).toInt() }
                            .toSortedMap()
                        BarChart(byDay.values.map { v -> v.sumOf { it.second.total } },
                            byDay.keys.map { "দিন ${bn(it)}" })
                    }
                }
                SectionCard("সংরক্ষিত বেতন ইতিহাস") {
                    if (salaryRecords.isEmpty())
                        Text("এই সময়ের কোনো সংরক্ষিত বেতন রেকর্ড নেই।", color = TextMuted)
                    salaryRecords.forEach {
                        RowKV("${BN_MONTHS[it.m - 1]} ${bnYear(it.y)}", BnFormat.tk(it.pay))
                    }
                }
                DetailCard("দৈনিক বিস্তারিত")
            }
            else -> { // finance
                val saved = monthly.filter { it.y == year && (month == 0 || it.m == month) }
                KpiGrid(listOf(
                    "দৈনিক ইনপুট আয়" to BnFormat.tk(total { it.total }),
                    "মূল মজুরি" to BnFormat.tk(total { it.wage }),
                    "OT আয়" to BnFormat.tk(total { it.ot }),
                    "টিফিন ও নাইট" to BnFormat.tk(total { it.tiffin + it.night }),
                    "সংরক্ষিত বেতন" to BnFormat.tk(saved.sumOf { it.pay })
                ))
                SectionCard("দৈনিক আয়ের উৎস") {
                    RowKV("মূল মজুরি", BnFormat.tk(total { it.wage }))
                    RowKV("ওভারটাইম", BnFormat.tk(total { it.ot }))
                    RowKV("টিফিন বিল", BnFormat.tk(total { it.tiffin }))
                    RowKV("নাইট বিল", BnFormat.tk(total { it.night }))
                }
                SectionCard("সংরক্ষিত মাসিক বেতন") {
                    Text("দৈনিক ইনপুটের সঙ্গে যোগ করা হয়নি, যাতে দ্বৈত গণনা না হয়।",
                        color = TextMuted)
                    if (saved.isEmpty()) Text("কোনো রেকর্ড নেই।", color = TextMuted)
                    saved.forEach {
                        RowKV("${BN_MONTHS[it.m - 1]} ${bnYear(it.y)}", BnFormat.tk(it.pay))
                    }
                }
                DetailCard("দৈনিক বিস্তারিত")
            }
        }

        var pdfMsg by remember { mutableStateOf("") }
        fun reportText(): String {
            // মূল printCurrentPage পুরো রিপোর্ট পেজ ছাপে: KPI, শাখা
            // বিশ্লেষণ, সংরক্ষিত বেতন ও দিনভিত্তিক বিস্তারিত সবই PDF-এ।
            val saved = monthly.filter {
                it.y == year && (kind == "annual" || month == 0 || it.m == month) }
            val sb = StringBuilder()
            sb.append("বছর: ${bnYear(year)} · মাস: ")
                .append(if (month == 0) "সারা বছর" else BN_MONTHS[month - 1])
                .append(" · শিফট: ")
                .append(if (shiftFilter == "all") "সব শিফট" else shiftFilter)
                .append("\n\n")
            sb.append("মোট OT ঘণ্টা: ${bn(hours)} · OT বিল: ")
                .append("${BnFormat.tk(total { it.ot })} · OT দিন: ")
                .append("${bn(otRows.size)}\n")
            sb.append("মোট দৈনিক আয়: ${BnFormat.tk(total { it.total })} · ")
                .append("মূল মজুরি: ${BnFormat.tk(total { it.wage })} · ")
                .append("টিফিন ও নাইট: ")
                .append("${BnFormat.tk(total { it.tiffin + it.night })}\n")
            sb.append("উপস্থিতি: ${bn(count("কাজ") + count("উপস্থিত"))} · ")
                .append("ছুটি: ${bn(count("ছুটি"))} · ")
                .append("অনুপস্থিতি: ${bn(count("অনুপস্থিত"))}\n\n")
            sb.append("শিফটভিত্তিক বিশ্লেষণ\n")
            shifts.forEach { (key, name) ->
                val a = rows.filter { it.first.shift == key }
                sb.append("$name · ${bn(a.size)} দিন / ")
                    .append("${bn(a.sumOf { it.first.overtimeHours })} ঘণ্টা · ")
                    .append("${BnFormat.tk(a.sumOf { it.second.ot })}\n")
            }
            sb.append("\nOT ঘণ্টার ধরন\n")
            otRows.map { it.first.overtimeHours }.distinct().sorted()
                .forEach { h ->
                    val a = otRows.filter { it.first.overtimeHours == h }
                    sb.append("${bn(h)} ঘণ্টা · ${bn(a.size)} দিন · ")
                        .append("${BnFormat.tk(a.sumOf { it.second.ot })}\n")
                }
            sb.append("\nসংরক্ষিত বেতন ইতিহাস\n")
            if (saved.isEmpty()) sb.append("কোনো রেকর্ড নেই।\n")
            saved.forEach {
                sb.append("${BN_MONTHS[it.m - 1]} ${bnYear(it.y)} · ")
                    .append("${BnFormat.tk(it.pay)}\n")
            }
            sb.append("সংরক্ষিত বেতন মোট: ")
                .append("${BnFormat.tk(saved.sumOf { it.pay })}\n\n")
            sb.append("দিনভিত্তিক বিস্তারিত\n")
            sb.append(rows.joinToString("\n") { (e, c) ->
                "${e.date} · ${e.shift} · OT ${bn(e.overtimeHours)} · " +
                    "${e.status} · মজুরি ${BnFormat.tk(c.wage)} · " +
                    "OT বিল ${BnFormat.tk(c.ot)} · " +
                    "টিফিন/নাইট ${BnFormat.tk(c.tiffin + c.night)} · " +
                    "মোট ${BnFormat.tk(c.total)}"
            })
            return sb.toString()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                pdfMsg = com.ronykhan.smart.salary.payslip.TextPdf.share(
                    context, "smart-salary-report.pdf",
                    "রিপোর্ট সেন্টার · $title", reportText())
            }, modifier = Modifier.weight(1f)) { Text("▤ PDF") }
            OutlinedButton(onClick = {
                pdfMsg = com.ronykhan.smart.salary.payslip.TextPdf.print(
                    context, "smart-salary-report.pdf",
                    "রিপোর্ট সেন্টার · $title", reportText())
            }, modifier = Modifier.weight(1f)) { Text("▤ প্রিন্ট করুন") }
        }
        if (pdfMsg.isNotEmpty()) Text(pdfMsg, color = Mint, fontSize = 13.sp)
    }
}

// ================= পে স্লিপ (slip() অফিস ফরম্যাট হুবহু) =================

private data class SlipTheme(val key: String, val label: String,
                             val bg: Color, val fg: Color, val accent: Color)

private val SLIP_THEMES = listOf(
    // মূল slip-v2 চূড়ান্ত রঙ (index.html polish স্তর): bg/fg/উপরের সীমানা
    SlipTheme("classic", "ক্লাসিক", Color(0xFFFFFFFF), Color(0xFF17202A), Color(0xFF475569)),
    SlipTheme("modern", "মডার্ন", Color(0xFFEFF6FF), Color(0xFF102A43), Color(0xFF2563EB)),
    SlipTheme("minimal", "মিনিমাল", Color(0xFFFFFFFF), Color(0xFF111111), Color(0xFFD4D4D4)),
    SlipTheme("dark", "ডার্ক", Color(0xFF0B1220), Color(0xFFF8FAFC), Color(0xFF38BDF8)),
    SlipTheme("emerald", "এমেরাল্ড", Color(0xFFECFDF5), Color(0xFF064E3B), Color(0xFF059669)),
    SlipTheme("purple", "পার্পল", Color(0xFFFAF5FF), Color(0xFF3B0764), Color(0xFF9333EA)),
    SlipTheme("orange", "অরেঞ্জ", Color(0xFFFFF7ED), Color(0xFF7C2D12), Color(0xFFEA580C)),
    SlipTheme("navy", "নেভি", Color(0xFFEFF6FF), Color(0xFF172554), Color(0xFF1E3A8A)),
    SlipTheme("rose", "রোজ", Color(0xFFFFF1F2), Color(0xFF881337), Color(0xFFE11D48)),
    SlipTheme("teal", "টিল", Color(0xFFF0FDF9), Color(0xFF134E4A), Color(0xFF0F766E))
)

@Composable
fun PayslipScreen(
    records: List<DailyRecord>, monthlyTotal: Double, ym: YearMonth,
    onMonth: (YearMonth) -> Unit, employeeName: String = "",
    onBack: () -> Unit,
    allRecords: List<DailyRecord> = records,
    designation: String = "", employeeId: String = "", company: String = "",
    grade: Int = 3, doj: String = "", division: String = "", department: String = "",
    section: String = "", unitFloor: String = "", line: String = "",
    presentFallback: Int = 0,
    onOpenInput: () -> Unit = {}, onOpenHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    val structure = remember(monthlyTotal) { store.structureOrDefault(monthlyTotal) }
    var monthly by remember { mutableStateOf(store.loadMonthly()) }
    val daily = if (allRecords.isNotEmpty()) allRecords else records
    // সম্পূর্ণ পুরোনো মাস স্বয়ংক্রিয় চূড়ান্তকরণ (হাতে তৈরি রেকর্ড অক্ষত)
    LaunchedEffect(daily, structure) {
        if (daily.isNotEmpty()) {
            val holidays = store.loadHolidays()
            val after = SalaryLogic.autoFinalize(
                daily, monthly, structure, holidays.first, holidays.second)
            if (after != monthly) { store.saveMonthly(after); monthly = after }
        }
    }
    var slipYm by remember { mutableStateOf(ym) }
    var themeKey by remember { mutableStateOf(store.slipTheme) }
    var status by remember { mutableStateOf("") }
    val theme = SLIP_THEMES.firstOrNull { it.key == themeKey } ?: SLIP_THEMES[4]

    val hasData = monthly.isNotEmpty() || daily.isNotEmpty()
    if (!hasData) {
        SalaryShell(onBack) {
            HeroCard(title = "পে স্লিপ তৈরি করা হয়নি",
                desc = "পে স্লিপে প্রকৃত বেতন দেখাতে আগে এই মাসের দৈনিক ডিউটি সংরক্ষণ করুন " +
                    "অথবা বেতন ইতিহাসে মাসের বেতনের তথ্য যোগ করুন।")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onOpenInput, modifier = Modifier.weight(1f)) {
                    Text("দৈনিক ইনপুট দিন")
                }
                OutlinedButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) {
                    Text("বেতন ইতিহাসে তথ্য দিন")
                }
            }
        }
        return
    }

    val years = (monthly.map { it.y } + daily.mapNotNull {
        it.date.substring(0, 4).toIntOrNull()
    } + slipYm.year).distinct().sorted()
    val entries = SalaryLogic.monthRecords(daily, slipYm)
    val holidays = remember { store.loadHolidays() }
    // মূল slip(): রেকর্ড না থাকলে সর্বশেষ দৈনিক মাসের draft বসে;
    // অন্য মাসে খালি স্লিপ (অন্য মাসের বেতন নয়)।
    val draft = SalaryLogic.draftPayslip(
        daily, structure, holidays.first, holidays.second)
    val savedRec = loadRecs(context, store, structure, monthly)
        .firstOrNull { it.y == slipYm.year && it.m == slipYm.monthValue }
    val isDraft = savedRec == null && draft != null &&
        draft.y == slipYm.year && draft.m == slipYm.monthValue
    val rec = savedRec ?: if (isDraft) draft else null
    val cal = SalaryLogic.workCalendar(daily, slipYm, holidays.first, holidays.second)
    val bonuses = SalaryLogic.autoBonuses(daily, slipYm, structure,
        holidays.first, holidays.second)
    val leaveData = SalaryLogic.leaveAllDates(store.loadLeave(), daily)
        .filter { it.date.startsWith(slipYm.toString()) }
    fun countType(t: String) = leaveData.count { it.type == t }
    val absent = entries.count { it.status == "অনুপস্থিত" || it.status == "অনুপস্থিতি" }
    val presentCount = entries.filter {
        it.date in cal.workingDates &&
            it.status !in listOf("অনুপস্থিত", "অনুপস্থিতি", "ছুটি", "সরকারি ছুটি")
    }.map { it.date }.distinct().size
    // মূল presentShown: present || u.present fallback
    val presentShown = minOf(cal.workingDays,
        if (presentCount > 0) presentCount else presentFallback)
    val calc = SalaryLogic.payslipCalc(daily, slipYm, structure, rec, bonuses)
    val hours = calc.hours
    val otRate = calc.otRate
    val fund = calc.fund
    val maternity = max(0.0, rec?.maternityAdjustment ?: 0.0)
    val bus = calc.bus
    val arrears = calc.arrears
    val bonus = calc.bonus
    val shiftBonus = calc.shiftBonus
    val festival = calc.festival
    val ot = calc.ot
    val adjustment = calc.adjustment
    val qs = rec?.qs ?: 0.0
    val salaryTotal = calc.salaryTotal
    val ti = calc.tiffin
    val ni = calc.night
    val p = SalaryCalculator.Payslip(calc.gross, calc.deductions, calc.net)
    val missing = rec == null // মূল _missingMonth: draft/saved না থাকলেই

    val profileRows = listOf(
        "Name" to employeeName, "Designation" to designation, "Emp. ID" to employeeId,
        "Division" to division, "Department" to department, "Section" to section,
        "Unit/Floor" to unitFloor, "Line" to line, "Grade" to bn(grade), "DOJ" to doj
    )
    val leaveRows = listOf(
        "কার্য দিন" to bn(cal.workingDays), "হাজিরা" to bn(presentShown),
        "সরকারি ছুটি" to bn(countType("government")),
        "কম্পেনসেটরি ছুটি" to bn(countType("compensatory")),
        "নৈমিত্তিক ছুটি" to bn(countType("leave")),
        "অর্জিত ছুটি" to bn(countType("earned")),
        "বিনা বেতন ছুটি" to bn(countType("unpaid")),
        "উমরাহ হজ্জ্ব ছুটি" to bn(countType("umrah")),
        "অসুস্থতা ছুটি" to bn(countType("illness")),
        "স্পেশাল ছুটি" to bn(countType("special")),
        "অন্যান্য ছুটি" to bn(countType("other")),
        "অনুপস্থিতি" to bn(if (absent > 0) absent else countType("absence")),
        "কিউ এস" to bn(qs), "ওভারটাইম ঘন্টা" to bn(hours),
        "ওভারটাইম/ঘন্টা:" to BnFormat.tk(otRate)
    )
    fun comp(v: Double) = BnFormat.tk(v)
    // মূল slip(): উপাদান r.e snapshot (বর্তমানের সঙ্গে মেশানো), শুধু ৫টি সারি
    val earningRows = listOf(
        "মূল মজুরী" to comp(calc.components["basic"] ?: 0.0),
        "বাড়ি ভাড়া" to comp(calc.components["house"] ?: 0.0),
        "চিকিৎসা ভাতা" to comp(calc.components["medical"] ?: 0.0),
        "যাতায়াত ভাতা" to comp(calc.components["travel"] ?: 0.0),
        "খাদ্য ভাতা" to comp(calc.components["food"] ?: 0.0)) +
        listOf(
        "মোট বেতন" to BnFormat.tk(salaryTotal), "অর্জিত আয়" to "",
        "টিফিন বিল" to BnFormat.tk(ti), "নাইট বিল" to BnFormat.tk(ni),
        "বকেয়া" to BnFormat.tk(arrears), "উপস্থিতি বোনাস" to BnFormat.tk(bonus),
        "শিফট ভাতা" to BnFormat.tk(shiftBonus), "উৎসব বোনাস" to BnFormat.tk(festival),
        "মোট ওভারটাইম প্রদেয়" to BnFormat.tk(ot), "মোট প্রদেয়" to BnFormat.tk(p.gross)
    )
    val deductionRows = listOf(
        "বাস ভাড়া কর্তন" to BnFormat.tk(bus),
        "স্বজন কর্তন" to BnFormat.tk(rec?.relativeDed ?: 0.0),
        "অগ্রিম ঋণ" to BnFormat.tk(rec?.loan ?: 0.0),
        "কিউ এস কর্তন" to BnFormat.tk(rec?.qsDed ?: 0.0),
        "মাতৃত্বকালীন সমন্বয়" to BnFormat.tk(maternity),
        "অগ্রিম" to BnFormat.tk(rec?.advance ?: 0.0),
        "সমন্বয়" to BnFormat.tk(kotlin.math.abs(adjustment)),
        "অনুপস্থিত" to BnFormat.tk(rec?.absenceDed ?: 0.0),
        "ভবিষ্যৎ তহবিল কর্তন" to BnFormat.tk(fund),
        "আয়কর" to BnFormat.tk(rec?.incomeTax ?: 0.0),
        "রেভেনিউ স্ট্যাম্প" to BnFormat.tk(rec?.stamp ?: 0.0),
        "বিনা বেতনে কর্তন:" to BnFormat.tk(rec?.unpaidDed ?: 0.0),
        "মোট কর্তন:" to BnFormat.tk(p.deductions),
        "নেট প্রদেয়" to BnFormat.tk(p.net)
    )

    // নভেম্বর অবস্থা মূলমতো (__ssNovMonthWrapped): নভেম্বরের রেকর্ড না
    // থাকলে অন্য মাসের বেতনসহ খালি স্লিপ নয় — শুধু বছর/মাস নির্বাচন,
    // বার্তা ও ইতিহাসে যাওয়ার বাটন।
    if (missing && slipYm.monthValue == 11) {
        SalaryShell(onBack) {
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DropdownField("বছর নির্বাচন", years.map { bnYear(it) },
                        bnYear(slipYm.year), Modifier.weight(1f)) { label ->
                        slipYm = YearMonth.of(
                            years.first { bnYear(it) == label }, 11)
                        onMonth(slipYm)
                    }
                    DropdownField("মাস নির্বাচন", BN_MONTHS,
                        BN_MONTHS[10], Modifier.weight(1f)) { label ->
                        slipYm = YearMonth.of(slipYm.year,
                            BN_MONTHS.indexOf(label) + 1)
                        onMonth(slipYm)
                    }
                }
                Text("নভেম্বর মাসের পে স্লিপ", color = TextMain,
                    fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("নভেম্বর মাসের বেতন তথ্য এখনো সংরক্ষিত নেই। " +
                    "বেতন ইতিহাসে নভেম্বরের প্রাপ্ত বেতন ও ভবিষ্যৎ তহবিলের " +
                    "তথ্য যোগ করে আবার পে স্লিপ খুলুন।", color = TextMuted)
                Button(onClick = onOpenHistory,
                    modifier = Modifier.fillMaxWidth()) {
                    Text("বেতন ইতিহাসে তথ্য যোগ করুন")
                }
            }
        }
        return
    }

    SalaryShell(onBack) {
        if (missing) SectionCard("এই মাসের তথ্য নেই") {
            Text("${BN_MONTHS[slipYm.monthValue - 1]} ${bnYear(slipYm.year)} মাসের বেতন তথ্য " +
                "এখনো সংরক্ষিত হয়নি। নিচের খালি পে স্লিপে অন্য মাসের বেতন দেখানো হচ্ছে না। " +
                "বেতন ইতিহাসে তথ্য যোগ করলে এখানে সঠিক হিসাব দেখা যাবে।", color = TextMuted)
            OutlinedButton(onClick = onOpenHistory) { Text("বেতন ইতিহাসে যান") }
        }
        if (isDraft) SectionCard {
            Text("প্রাথমিক পে স্লিপ", color = Mint, fontWeight = FontWeight.Bold)
            Text("${draft?.draftReason ?: ""}; মাসের সব তথ্য সম্পূর্ণ হলে " +
                "চূড়ান্ত বেতন ও বোনাস পুনরায় হিসাব হবে।",
                color = TextMuted)
        }
        SectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DropdownField("বছর নির্বাচন", years.map { bnYear(it) }, bnYear(slipYm.year),
                    Modifier.weight(1f)) { label ->
                    slipYm = YearMonth.of(years.first { bnYear(it) == label },
                        slipYm.monthValue)
                    onMonth(slipYm)
                }
                DropdownField("মাস নির্বাচন", BN_MONTHS, BN_MONTHS[slipYm.monthValue - 1],
                    Modifier.weight(1f)) { label ->
                    slipYm = YearMonth.of(slipYm.year, BN_MONTHS.indexOf(label) + 1)
                    onMonth(slipYm)
                }
            }
            DropdownField("পে স্লিপের ডিজাইন", SLIP_THEMES.map { it.label }, theme.label) { label ->
                themeKey = SLIP_THEMES.first { it.label == label }.key
                store.slipTheme = themeKey
                status = "নির্বাচিত পে স্লিপ ডিজাইন সংরক্ষণ হয়েছে"
            }
        }

        // অফিস ফরম্যাট স্লিপ
        Card(colors = CardDefaults.cardColors(containerColor = theme.bg),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, theme.accent, RoundedCornerShape(8.dp))) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (company.isNotBlank()) Text(company, color = theme.fg,
                    fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("${BN_MONTHS[slipYm.monthValue - 1]} ${slipYm.year}",
                    color = theme.accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("- - - - - - - - - - - - - - - - - - - - - - - - -",
                    color = theme.accent, fontSize = 12.sp)
                @Composable
                fun SlipRow(label: String, value: String, bold: Boolean = false) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(label, color = theme.fg, modifier = Modifier.weight(1f),
                            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp)
                        Text(": ", color = theme.fg)
                        Text(value.ifBlank { "—" }, color = if (bold) theme.accent else theme.fg,
                            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp)
                    }
                }
                profileRows.forEach { (k, v) -> SlipRow(k, v) }
                Spacer(Modifier.height(6.dp))
                leaveRows.forEach { (k, v) -> SlipRow(k, v) }
                Spacer(Modifier.height(6.dp))
                earningRows.forEachIndexed { i, (k, v) ->
                    SlipRow(k, v, bold = k == "মোট বেতন" || k == "অর্জিত আয়" || i == earningRows.lastIndex)
                }
                Text("- - - - - - - - - - - - - - - - - - - - - - - - -",
                    color = theme.accent, fontSize = 12.sp)
                deductionRows.forEachIndexed { i, (k, v) ->
                    SlipRow(k, v, bold = i >= deductionRows.size - 2)
                }
                Text("- - - - - - - - - - - - - - - - - - - - - - - - -",
                    color = theme.accent, fontSize = 12.sp)
                Text("স্মার্ট স্যালারি অ্যাপ দ্বারা স্বয়ংক্রিয়ভাবে তৈরি",
                    color = theme.fg, fontSize = 12.sp)
            }
        }

        // নমুনা OCR লেআউট (মূল ssRenderOcrPayslip): বিশ্লেষণ করা
        // লাইনের ক্রমে এই মাসের মান; ৪টির কম মিললে দেখানো হয় না
        val ocrLines = remember {
            runCatching {
                val raw = context.getSharedPreferences(
                    "smart_salary_salary", android.content.Context.MODE_PRIVATE)
                    .getString("payslip_ocr_lines", "") ?: ""
                if (raw.isBlank()) emptyList()
                else JSONArray(raw).let { arr ->
                    List(arr.length()) { arr.optString(it) } }
            }.getOrDefault(emptyList())
        }
        val ocrRows = OcrPayslipLayout.matchedRows(ocrLines,
            OcrPayslipLayout.Values(
                name = employeeName, designation = designation,
                id = employeeId, company = company,
                period = "${BN_MONTHS[slipYm.monthValue - 1]} ${bnYear(slipYm.year)}",
                basic = comp(calc.components["basic"] ?: 0.0),
                house = comp(calc.components["house"] ?: 0.0),
                medical = comp(calc.components["medical"] ?: 0.0),
                travel = comp(calc.components["travel"] ?: 0.0),
                food = comp(calc.components["food"] ?: 0.0),
                tiffin = BnFormat.tk(ti), night = BnFormat.tk(ni),
                attendance = bn(presentShown), ot = BnFormat.tk(ot),
                shift = BnFormat.tk(shiftBonus),
                festival = BnFormat.tk(festival),
                bonus = BnFormat.tk(bonus), fund = BnFormat.tk(fund),
                governmentLeave = bn(countType("government")),
                otherLeave = bn(countType("other")),
                casualLeave = bn(countType("leave")),
                compensatoryLeave = bn(countType("compensatory")),
                earnedLeave = bn(countType("earned")),
                unpaidLeave = bn(countType("unpaid")),
                illnessLeave = bn(countType("illness")),
                umrahLeave = bn(countType("umrah")),
                specialLeave = bn(countType("special")),
                absence = bn(absent),
                deductions = BnFormat.tk(p.deductions),
                gross = BnFormat.tk(p.gross), net = BnFormat.tk(p.net)))
        if (ocrRows.isNotEmpty()) SectionCard("নমুনা পে স্লিপের লেআউট (OCR)") {
            ocrRows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(label, color = TextMain, modifier = Modifier.weight(1f),
                        fontSize = 14.sp)
                    Text(value, color = Mint, fontSize = 14.sp)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                status = savePayslipPng(context, theme,
                    "${BN_MONTHS[slipYm.monthValue - 1]} ${slipYm.year}",
                    profileRows + leaveRows + earningRows + deductionRows)
            }, modifier = Modifier.weight(1f)) { Text("↓ সেভ করুন") }
            OutlinedButton(onClick = {
                val detail = PayslipDetail.buildFromCalc(calc, PayslipDetail.Inputs(
                    arrears = arrears, bonus = bonus, shiftBonus = shiftBonus,
                    festival = festival, adjustment = adjustment, fund = fund, bus = bus,
                    relativeDed = rec?.relativeDed ?: 0.0, loan = rec?.loan ?: 0.0,
                    qsDed = rec?.qsDed ?: 0.0, maternityAdjustment = maternity,
                    advance = rec?.advance ?: 0.0, absenceDed = rec?.absenceDed ?: 0.0,
                    tax = rec?.incomeTax ?: 0.0, stamp = rec?.stamp ?: 0.0,
                    unpaidDed = rec?.unpaidDed ?: 0.0))
                status = PayslipPdf.share(context, employeeName,
                    "${BN_MONTHS[slipYm.monthValue - 1]} ${bnYear(slipYm.year)}", detail)
            }, modifier = Modifier.weight(1f)) { Text("▤ PDF") }
        }
        OutlinedButton(onClick = {
            val detail = PayslipDetail.buildFromCalc(calc, PayslipDetail.Inputs(
                arrears = arrears, bonus = bonus, shiftBonus = shiftBonus,
                festival = festival, adjustment = adjustment, fund = fund, bus = bus,
                relativeDed = rec?.relativeDed ?: 0.0, loan = rec?.loan ?: 0.0,
                qsDed = rec?.qsDed ?: 0.0, maternityAdjustment = maternity,
                advance = rec?.advance ?: 0.0, absenceDed = rec?.absenceDed ?: 0.0,
                tax = rec?.incomeTax ?: 0.0, stamp = rec?.stamp ?: 0.0,
                unpaidDed = rec?.unpaidDed ?: 0.0))
            status = PayslipPdf.print(context, employeeName,
                "${BN_MONTHS[slipYm.monthValue - 1]} ${bnYear(slipYm.year)}", detail)
        }, modifier = Modifier.fillMaxWidth()) { Text("▤ প্রিন্ট করুন") }
        Text("সঠিক মাপের জন্য PDF-এ A4 (210 × 297 মিমি), Portrait এবং " +
            "“Fit to page”/পৃষ্ঠা অনুযায়ী ফিট নির্বাচন করুন। " +
            "পে স্লিপ এক পাতায় রাখতে স্কেল সামঞ্জস্য করুন।",
            color = TextMuted, fontSize = 12.sp)
        if (status.isNotEmpty()) Text(status, color = Mint, fontSize = 13.sp)
    }
}

/** মূল savePayslipPng()-এর Native রূপ: স্লিপের ছবি (PNG) তৈরি করে শেয়ার */
private fun savePayslipPng(
    context: android.content.Context, theme: SlipTheme,
    title: String, rows: List<Pair<String, String>>
): String = runCatching {
    val width = 900
    val lineH = 44
    val height = 160 + rows.size * lineH + 80
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(android.graphics.Color.argb(255,
        (theme.bg.red * 255).toInt(), (theme.bg.green * 255).toInt(),
        (theme.bg.blue * 255).toInt()))
    val fg = android.graphics.Color.argb(255,
        (theme.fg.red * 255).toInt(), (theme.fg.green * 255).toInt(),
        (theme.fg.blue * 255).toInt())
    val titlePaint = Paint().apply { color = fg; textSize = 42f; isFakeBoldText = true }
    val paint = Paint().apply { color = fg; textSize = 30f }
    canvas.drawText(title, 48f, 80f, titlePaint)
    var y = 160f
    rows.forEach { (k, v) ->
        canvas.drawText(k, 48f, y, paint)
        canvas.drawText(v.ifBlank { "—" }, 560f, y, paint)
        y += lineH
    }
    canvas.drawText("স্মার্ট স্যালারি অ্যাপ দ্বারা স্বয়ংক্রিয়ভাবে তৈরি", 48f, y + 20f, paint)
    val dir = File(context.cacheDir, "payslips").apply { mkdirs() }
    val file = File(dir, "payslip.png")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "পে স্লিপ সেভ করুন"))
    "PNG তৈরি হয়েছে, সেভ/শেয়ার করার অপশন খুলেছে"
}.getOrElse { "PNG তৈরি হয়নি: ${it.message}" }
