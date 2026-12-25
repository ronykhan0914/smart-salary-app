package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.LeaveSummary
import com.ronykhan.smart.salary.salary.MonthSummary
import com.ronykhan.smart.salary.salary.PayslipDetail
import java.time.YearMonth

val BN_MONTHS = listOf("জানুয়ারি","ফেব্রুয়ারি","মার্চ","এপ্রিল","মে","জুন",
    "জুলাই","আগস্ট","সেপ্টেম্বর","অক্টোবর","নভেম্বর","ডিসেম্বর")
fun monthLabel(ym: YearMonth) = "${BN_MONTHS[ym.monthValue - 1]} ${ym.year}"
fun tk(v: Double) = "৳${"%.2f".format(v)}"

@Composable
fun ScreenShell(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg, Card))).padding(16.dp)) {
        Text(title, color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        content()
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onBack, Modifier.fillMaxWidth()) { Text("হোমে ফিরুন") }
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
                        fontWeight = if (last) FontWeight.Bold else FontWeight.Normal)
                    Text(v, color = if (last) Mint else TextMain,
                        fontWeight = if (last) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun MonthPicker(ym: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        OutlinedButton({ onChange(ym.minusMonths(1)) }) { Text("‹ আগের মাস") }
        Text(monthLabel(ym), color = TextMain, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp))
        OutlinedButton({ onChange(ym.plusMonths(1)) }) { Text("পরের মাস ›") }
    }
    Spacer(Modifier.height(10.dp))
}

/** ছুটির হিসাব: ধরন অনুযায়ী দিন (বর্তমান অ্যাপে নির্দিষ্ট ব্যালান্স/কোটা নেই) */
@Composable
fun LeaveScreen(records: List<DailyRecord>, ym: YearMonth,
                onMonth: (YearMonth) -> Unit, onBack: () -> Unit) {
    val s = LeaveSummary.summarize(records)
    ScreenShell("ছুটির হিসাব", onBack) {
        MonthPicker(ym, onMonth)
        InfoCard(s.rows.map { it.label to "${it.days} দিন" } + listOf(
            "মোট ছুটি" to "${s.totalLeave} দিন",
            "সরকারি ছুটি" to "${s.govtHoliday} দিন",
            "সাপ্তাহিক ছুটি" to "${s.weeklyOff} দিন",
            "অনুপস্থিতি" to "${s.absentDays} দিন"
        ), highlightLast = false)
        Spacer(Modifier.height(10.dp))
        Text("ছুটি যোগ করতে দৈনিক ইনপুটে অবস্থা ‘ছুটি’ ও ছুটির ধরন নির্বাচন করুন।",
            color = TextMuted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
    }
}

/** মাসিক রেকর্ড ও বেতন ইতিহাস: মাস বেছে সারসংক্ষেপের তালিকা */
@Composable
fun HistoryScreen(all: List<DailyRecord>, monthlyTotal: Double,
                  onOpenMonth: (YearMonth) -> Unit, onBack: () -> Unit) {
    val months = all.map { it.date.substring(0, 7) }.distinct().sortedDescending()
    ScreenShell("বেতন ইতিহাস", onBack) {
        if (months.isEmpty()) Text("এখনো কোনো মাসের রেকর্ড নেই। দৈনিক ইনপুট দিন।", color = TextMuted)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(months) { key ->
                val recs = all.filter { it.date.startsWith(key) }
                val s = MonthSummary.summarize(recs, monthlyTotal)
                val ym = YearMonth.parse(key)
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(monthLabel(ym), color = Mint, fontWeight = FontWeight.Bold)
                        Text("হাজিরা ${s.presentDays} · অনুপস্থিত ${s.absentDays} · ছুটি ${s.leaveDays} · OT ${s.overtimeHours} ঘণ্টা",
                            color = TextMain, fontSize = 13.sp)
                        Text("আনুমানিক প্রাপ্য ${tk(s.estimatedPay)}", color = TextMain)
                        TextButton({ onOpenMonth(ym) }) { Text("বিস্তারিত রিপোর্ট দেখুন") }
                    }
                }
            }
        }
    }
}

/** বিস্তারিত রিপোর্ট: মাসের হাজিরা/OT/ভাতা পূর্ণ বিবরণ + দৈনিক তালিকা */
@Composable
fun ReportScreen(records: List<DailyRecord>, monthlyTotal: Double, ym: YearMonth,
                 onMonth: (YearMonth) -> Unit, onBack: () -> Unit) {
    val s = MonthSummary.summarize(records, monthlyTotal)
    val leave = LeaveSummary.summarize(records)
    ScreenShell("বিস্তারিত রিপোর্ট", onBack) {
        MonthPicker(ym, onMonth)
        InfoCard(listOf(
            "হাজিরা" to "${s.presentDays} দিন",
            "অনুপস্থিত" to "${s.absentDays} দিন",
            "ছুটি (সব ধরন)" to "${leave.totalLeave} দিন",
            "সরকারি ছুটি" to "${leave.govtHoliday} দিন",
            "সাপ্তাহিক ছুটি" to "${s.weeklyOffDays} দিন",
            "মোট ওভারটাইম" to "${s.overtimeHours} ঘণ্টা",
            "মজুরি" to tk(s.wageTotal),
            "ওভারটাইম বিল" to tk(s.otTotal),
            "টিফিন বিল" to tk(s.tiffinTotal),
            "নাইট বিল" to tk(s.nightTotal),
            "আনুমানিক প্রাপ্য" to tk(s.estimatedPay)
        ), highlightLast = true)
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(records) { r ->
                Text("${r.date} · ${r.status} · ${r.shift} · OT ${r.overtimeHours}ঘ",
                    color = TextMuted, fontSize = 13.sp)
            }
        }
    }
}

/** পে-স্লিপ: বিদ্যমান সব ঘর; কর্তন/বোনাস ইনপুট দিলে gross/net লাইভ।
 *  শেয়ার/PDF প্রিন্ট ধাপ ৫-এ যোগ হবে। */
@Composable
fun PayslipScreen(records: List<DailyRecord>, monthlyTotal: Double, ym: YearMonth,
                  onMonth: (YearMonth) -> Unit, employeeName: String = "",
                  onBack: () -> Unit) {
    var fund by remember { mutableStateOf("") }
    var bus by remember { mutableStateOf("") }
    var advance by remember { mutableStateOf("") }
    var loan by remember { mutableStateOf("") }
    var bonus by remember { mutableStateOf("") }
    var festival by remember { mutableStateOf("") }
    // ধাপ ৪: বাকি কর্তন/আয় ইনপুট (লজিকে আগেই ছিল)
    var arrears by remember { mutableStateOf("") }
    var shiftBonus by remember { mutableStateOf("") }
    var adjustment by remember { mutableStateOf("") }
    var relativeDed by remember { mutableStateOf("") }
    var qsDed by remember { mutableStateOf("") }
    var maternity by remember { mutableStateOf("") }
    var absenceDed by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("") }
    var stamp by remember { mutableStateOf("") }
    var unpaidDed by remember { mutableStateOf("") }
    fun num(s: String) = s.toDoubleOrNull() ?: 0.0
    val d = PayslipDetail.build(records, monthlyTotal, PayslipDetail.Inputs(
        fund = num(fund), bus = num(bus), advance = num(advance), loan = num(loan),
        bonus = num(bonus), festival = num(festival), arrears = num(arrears),
        shiftBonus = num(shiftBonus), adjustment = num(adjustment),
        relativeDed = num(relativeDed), qsDed = num(qsDed),
        maternityAdjustment = num(maternity), absenceDed = num(absenceDed),
        tax = num(tax), stamp = num(stamp), unpaidDed = num(unpaidDed)))
    ScreenShell("পে-স্লিপ", onBack) {
        MonthPicker(ym, onMonth)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                InfoCard(listOf(
                    "মূল মজুরী" to tk(d.structure.basic),
                    "বাড়ি ভাড়া" to tk(d.structure.house),
                    "চিকিৎসা ভাতা" to tk(d.structure.medical),
                    "যাতায়াত ভাতা" to tk(d.structure.travel),
                    "খাদ্য ভাতা" to tk(d.structure.food),
                    "মোট বেতন" to tk(d.salaryTotal),
                    "টিফিন বিল" to tk(d.tiffin),
                    "নাইট বিল" to tk(d.night),
                    "উপস্থিতি বোনাস" to tk(d.inputs.bonus),
                    "উৎসব বোনাস" to tk(d.inputs.festival),
                    "মোট ওভারটাইম প্রদেয় (${d.otHours}ঘ)" to tk(d.ot),
                    "মোট প্রদেয়" to tk(d.gross)
                ), highlightLast = true)
            }
            item {
                InfoCard(listOf(
                    "বাস ভাড়া কর্তন" to tk(d.inputs.bus),
                    "স্বজন কর্তন" to tk(d.inputs.relativeDed),
                    "অগ্রিম ঋণ" to tk(d.inputs.loan),
                    "কিউ এস কর্তন" to tk(d.inputs.qsDed),
                    "মাতৃত্বকালীন সমন্বয়" to tk(d.inputs.maternityAdjustment),
                    "অগ্রিম" to tk(d.inputs.advance),
                    "অনুপস্থিতি কর্তন" to tk(d.inputs.absenceDed),
                    "ভবিষ্যৎ তহবিল কর্তন" to tk(d.inputs.fund),
                    "আয়কর" to tk(d.inputs.tax),
                    "রেভেনিউ স্ট্যাম্প" to tk(d.inputs.stamp),
                    "বিনা বেতনে কর্তন" to tk(d.inputs.unpaidDed),
                    "মোট কর্তন" to tk(d.deductions),
                    "নেট প্রদেয়" to tk(d.net)
                ), highlightLast = true)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("বোনাস/কর্তন বসান (ঐচ্ছিক)", color = TextMuted, fontSize = 13.sp)
                    listOf(
                        "উপস্থিতি বোনাস" to bonus, "উৎসব বোনাস" to festival,
                        "বকেয়া" to arrears, "শিফট ভাতা" to shiftBonus,
                        "সমন্বয়" to adjustment,
                        "ভবিষ্যৎ তহবিল কর্তন" to fund, "বাস ভাড়া কর্তন" to bus,
                        "স্বজন কর্তন" to relativeDed, "অগ্রিম ঋণ" to loan,
                        "কিউ এস কর্তন" to qsDed, "মাতৃত্বকালীন সমন্বয়" to maternity,
                        "অগ্রিম" to advance, "অনুপস্থিতি কর্তন" to absenceDed,
                        "আয়কর" to tax, "রেভেনিউ স্ট্যাম্প" to stamp,
                        "বিনা বেতনে কর্তন" to unpaidDed
                    ).forEach { (label, value) ->
                        OutlinedTextField(value, { v ->
                            when (label) {
                                "উপস্থিতি বোনাস" -> bonus = v
                                "উৎসব বোনাস" -> festival = v
                                "বকেয়া" -> arrears = v
                                "শিফট ভাতা" -> shiftBonus = v
                                "সমন্বয়" -> adjustment = v
                                "ভবিষ্যৎ তহবিল কর্তন" -> fund = v
                                "বাস ভাড়া কর্তন" -> bus = v
                                "স্বজন কর্তন" -> relativeDed = v
                                "অগ্রিম ঋণ" -> loan = v
                                "কিউ এস কর্তন" -> qsDed = v
                                "মাতৃত্বকালীন সমন্বয়" -> maternity = v
                                "অগ্রিম" -> advance = v
                                "অনুপস্থিতি কর্তন" -> absenceDed = v
                                "আয়কর" -> tax = v
                                "রেভেনিউ স্ট্যাম্প" -> stamp = v
                                else -> unpaidDed = v
                            }
                        }, label = { Text(label) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth())
                    }
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var pdfStatus by remember { mutableStateOf("") }
                    Button(onClick = {
                        pdfStatus = com.ronykhan.smart.salary.payslip.PayslipPdf.share(
                            context, employeeName, monthLabel(ym), d)
                    }, modifier = Modifier.fillMaxWidth()) { Text("পে-স্লিপ PDF শেয়ার করুন") }
                    if (pdfStatus.isNotEmpty())
                        Text(pdfStatus, color = Mint, fontSize = 12.sp)
                }
            }
        }
    }
}
