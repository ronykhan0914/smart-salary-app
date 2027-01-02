package com.ronykhan.smart.salary.ui

import androidx.activity.compose.BackHandler
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.DayOptions
import com.ronykhan.smart.salary.data.Profile
import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.YearMonth

// ================= সাধারণ উপাদান (মূল .card/.hero/.row রূপ) =================

@Composable
fun SalaryShell(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().appBackground()
            .padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // duplicate নিচের back বাটন নয়: উপরে গ্লোবাল ‹ পেছনে ফিরুন আছে
        // (মূল index.html-এও একটি top back); nested hub-এ system back
        content()
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun HeroCard(kicker: String? = null, title: String, desc: String? = null,
             footerLabel: String? = null, footerValue: String? = null) {
    Card(colors = CardDefaults.cardColors(containerColor = Card),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, Line, RoundedCornerShape(20.dp))) {
        Column(Modifier.background(Brush.linearGradient(listOf(Card, Bg))).padding(16.dp)) {
            if (kicker != null) Text(kicker, color = Mint, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(title, color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (desc != null) Text(desc, color = TextMuted, fontSize = 14.sp)
            if (footerLabel != null && footerValue != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()
                    .background(Mint.copy(alpha = 0.08f), RoundedCornerShape(13.dp))
                    .border(1.dp, Mint.copy(alpha = 0.25f), RoundedCornerShape(13.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(footerLabel, color = TextMain, fontSize = 14.sp)
                    Text(footerValue, color = Mint, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SectionCard(title: String? = null, trailing: String? = null,
                content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Card),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, Line, RoundedCornerShape(20.dp))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                if (trailing != null) Text(trailing, color = Mint, fontSize = 12.sp,
                    modifier = Modifier.background(Mint.copy(alpha = 0.10f),
                        RoundedCornerShape(999.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            content()
        }
    }
}

@Composable
fun RowKV(label: String, value: String, bold: Boolean = false, mint: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = if (bold) TextMain else TextMuted,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f))
        Text(value, color = if (mint) Mint else TextMain,
            fontWeight = if (bold || mint) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun FieldLabel(text: String) =
    Text(text, color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Bold)

/** মূল choice-grid: বাছাই করা বাটনে সবুজ গ্রেডিয়েন্ট + ✓ */
@Composable
fun ChoiceButton(label: String, sub: String? = null, selected: Boolean,
                 modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier
        .background(
            if (selected) Brush.linearGradient(listOf(Color(0xFF236B40), Color(0xFF12351F)))
            else Brush.linearGradient(listOf(Mint.copy(alpha = 0.05f), Mint.copy(alpha = 0.05f))),
            RoundedCornerShape(11.dp))
        .border(if (selected) 2.dp else 1.dp,
            if (selected) Color(0xFF63E99A) else Mint.copy(alpha = 0.30f),
            RoundedCornerShape(11.dp))
        .clickable { onClick() }.padding(vertical = 10.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, color = TextMuted, fontSize = 11.sp)
        }
        if (selected) Text("✓", color = Color(0xFFA7F3C4), fontSize = 11.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 5.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceGrid(options: List<String>, selected: String, columns: Int = 2,
               onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { opt ->
                    ChoiceButton(opt, selected = opt == selected,
                        modifier = Modifier.weight(1f)) { onSelect(opt) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit,
                modifier: Modifier = Modifier, placeholder: String? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        OutlinedTextField(value, onChange, singleLine = true,
            placeholder = placeholder?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth())
    }
}

/** মূল <select>-এর Native রূপ: চাপ দিলে তালিকা থেকে বাছাই */
@Composable
fun DropdownField(label: String, options: List<String>, selected: String,
                  modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        OutlinedButton({ open = true }, Modifier.fillMaxWidth()) {
            Text("$selected  ▾", color = TextMain)
        }
    }
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text(label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { opt ->
                    Text(opt, color = if (opt == selected) Mint else TextMain,
                        fontWeight = if (opt == selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onSelect(opt); open = false }
                            .padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("বাতিল") } })
}

/** মূল calendar-grid: রবি–শনি, নির্বাচিত/সংরক্ষিত চিহ্ন, legend */
@Composable
fun CalendarGrid(ym: YearMonth, selectedDays: Set<Int>, savedDays: Set<Int> = emptySet(),
                 dayDetail: Map<Int, String> = emptyMap(),
                 onDay: (Int) -> Unit) {
    val firstDow = ym.atDay(1).dayOfWeek.value % 7 // রবি=0
    val dim = ym.lengthOfMonth()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DayOptions.WEEKDAYS.forEach {
                Text(it, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        val cells: List<Int?> = List(firstDow) { null } + (1..dim).toList()
        cells.chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { d ->
                    if (d == null) Spacer(Modifier.weight(1f)
                        .height(if (dayDetail.isEmpty()) 38.dp else 60.dp))
                    else {
                        val selected = d in selectedDays
                        val saved = d in savedDays
                        Box(Modifier.weight(1f)
                            .height(if (dayDetail.isEmpty()) 38.dp else 60.dp)
                            .background(
                                if (selected) Brush.linearGradient(
                                    listOf(Color(0xFF236B40), Color(0xFF12351F)))
                                else Brush.linearGradient(listOf(
                                    if (saved) Color(0xFF153C25) else Card,
                                    if (saved) Color(0xFF153C25) else Card)),
                                RoundedCornerShape(11.dp))
                            .border(if (selected) 2.dp else 1.dp,
                                if (selected) Color(0xFFA5F3C5)
                                else if (saved) Color(0xFF35D076) else Line,
                                RoundedCornerShape(11.dp))
                            .clickable { onDay(d) }
                            .semantics {
                                contentDescription =
                                    "${bn(d)} ${BN_MONTHS[ym.monthValue - 1]} " +
                                        bnYear(ym.year)
                            },
                            contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(bn(d), color = TextMain, fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp)
                                val detail = dayDetail[d]
                                if (detail != null)
                                    Text(detail, color = Color(0xFFFFE4A0), fontSize = 8.sp,
                                        lineHeight = 10.sp,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                else
                                    Text(if (saved) "●" else if (selected) "✓" else "",
                                        color = Color(0xFF72E99D), fontSize = 9.sp)
                            }
                        }
                    }
                }
                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun CalendarHead(ym: YearMonth, sub: String, onMove: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton({ onMove(-1) }) { Text("‹", fontSize = 20.sp) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)}",
                color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(sub, color = TextMuted, fontSize = 12.sp)
        }
        OutlinedButton({ onMove(1) }) { Text("›", fontSize = 20.sp) }
    }
}

/** মূল bar() চার্ট */
@Composable
fun BarChart(values: List<Double>, labels: List<String>) {
    val max = maxOf(1.0, values.maxOrNull() ?: 1.0)
    Row(Modifier.fillMaxWidth().height(170.dp).horizontalScroll(rememberScrollState())
        .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.width(38.dp).fillMaxHeight()) {
                Text(BnFormat.tk(v), color = TextMuted, fontSize = 9.sp, maxLines = 1)
                Box(Modifier.width(24.dp)
                    .height((maxOf(3.0, v / max * 110)).dp)
                    .background(Brush.verticalGradient(listOf(Mint, Mint2)),
                        RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)))
                Text(labels.getOrElse(i) { "" }, color = TextMuted, fontSize = 9.sp, maxLines = 1)
            }
        }
    }
}

/** মূল line() চার্ট */
@Composable
fun LineChart(values: List<Double>, labels: List<String>) {
    val max = maxOf(1.0, values.maxOrNull() ?: 1.0)
    val mint = Mint
    Column {
        Canvas(Modifier.fillMaxWidth().height(150.dp).padding(8.dp)) {
            if (values.size < 2) return@Canvas
            val stepX = size.width / (values.size - 1)
            val pts = values.mapIndexed { i, v ->
                Offset(i * stepX, size.height - (v / max).toFloat() * (size.height - 16f) - 8f)
            }
            val path = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, mint, style = Stroke(width = 3f))
            pts.forEach { drawCircle(mint, radius = 5f, center = it) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, color = TextMuted, fontSize = 9.sp) }
        }
    }
}

@Composable
fun KpiGrid(items: List<Pair<String, String>>) {
    AdaptiveGrid(spacing = 0.dp) { columns ->
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                row.forEach { (label, value) ->
                    Card(colors = CardDefaults.cardColors(containerColor = Card),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                            .border(1.dp, Line, RoundedCornerShape(16.dp))) {
                        Column(Modifier.padding(13.dp)) {
                            Text(label, color = TextMuted, fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            Text(value, color = Mint, fontSize = 17.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    }
}

// ================= বেতন ব্যবস্থাপনা hub (salaryHubView হুবহু) =================

/**
 * মূল salaryHubView: hero + বর্তমান মাসিক মোট বেতন + ৪ কার্ড মূল ক্রমে।
 * কার্ড চাপলে সংশ্লিষ্ট স্ক্রিন এই hub-এর ভিতরেই খোলে; বাইরের callback
 * দিলে (onOpen) মূল অ্যাপের show() এর মতো আলাদা স্ক্রিনে যাওয়া যায়।
 */
@Composable
fun SalaryHubScreen(
    monthlyTotal: Double = 19200.0,
    allRecords: List<DailyRecord> = emptyList(),
    employeeName: String = "", designation: String = "", employeeId: String = "",
    company: String = "", grade: Int = 3, doj: String = "",
    onStructureSaved: (Double) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    var page by remember { mutableStateOf("hub") }
    BackHandler(enabled = page != "hub") { page = "hub" }
    var structure by remember { mutableStateOf(store.structureOrDefault(monthlyTotal)) }
    // মাস শেষে সম্পূর্ণ মাসের স্বয়ংক্রিয় চূড়ান্তকরণ (autoFinalizeCompletedMonths)
    LaunchedEffect(allRecords, structure) {
        if (allRecords.isNotEmpty()) {
            val holidays = store.loadHolidays()
            val before = store.loadMonthly()
            val after = SalaryLogic.autoFinalize(
                allRecords, before, structure, holidays.first, holidays.second)
            if (after != before) store.saveMonthly(after)
        }
    }
    when (page) {
        "nighttiffin" -> NightTiffinRulesScreen(monthlyTotal,
            onSaved = { structure = store.structureOrDefault(monthlyTotal) },
            onBack = { page = "hub" })
        "salary" -> SalaryStructureScreen(monthlyTotal,
            onSaved = { structure = store.structureOrDefault(monthlyTotal); onStructureSaved(it) },
            onBack = { page = "hub" })
        "hist" -> HistoryScreen(allRecords, monthlyTotal,
            onOpenMonth = { page = "hub" }, onBack = { page = "hub" })
        "slip" -> PayslipScreen(
            allRecords.filter { it.date.startsWith(YearMonth.now().toString()) },
            monthlyTotal, YearMonth.now(), {}, employeeName = employeeName,
            allRecords = allRecords, designation = designation, employeeId = employeeId,
            company = company, grade = grade, doj = doj, onBack = { page = "hub" })
        "salarycalc" -> SalaryCalculatorScreen { page = "hub" }
        else -> SalaryShell(onBack) {
            HeroCard(title = "বেতন ব্যবস্থাপনা",
                desc = "বেতন কাঠামো, মাসিক হিসাব, ইতিহাস, পে স্লিপ ও ক্যালকুলেটর—সব বিভাগ আলাদা করে খুলুন।",
                footerLabel = "বর্তমান মাসিক মোট বেতন",
                footerValue = BnFormat.tk(structure.total))
            val actions = listOf(
                Triple("salary", "বেতন কাঠামো", "মূল বেতন ও ভাতা সম্পাদনা"),
                Triple("hist", "বেতন ইতিহাস", "মাসভিত্তিক সংরক্ষিত বেতন রেকর্ড"),
                Triple("slip", "বেতন পে স্লিপ", "থিমসহ পে স্লিপ দেখুন ও প্রিন্ট করুন"),
                Triple("salarycalc", "বেতন হিসাব", "গ্রেড অনুযায়ী বেতন বিভাজন"),
                Triple("nighttiffin", "নাইট বিল ও টিফিন বিল",
                    "শিফট ও ওভারটাইম অনুযায়ী বিলের নিয়ম")
            )
            AdaptiveGrid(spacing = 12.dp) { columns ->
            actions.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (key, title, sub) ->
                        Card(colors = CardDefaults.cardColors(containerColor = Card),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 150.dp)
                                .border(1.dp, Line, RoundedCornerShape(20.dp))
                                .clickable { page = key }
                                .semantics { contentDescription = title }) {
                            Column(Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Box(Modifier.size(36.dp)
                                    .background(Mint.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text("৳", color = Mint, fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                                Text(title, color = TextMain, fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                Text(sub, color = TextMuted, fontSize = 13.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(12.dp))
                                Text("খুলুন →", color = Mint, fontSize = 12.sp)
                            }
                        }
                    }
                    repeat(columns - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            }
        }
    }
}

// ================= বেতন হিসাব / গ্রেড ক্যালকুলেটর =================

/** salaryCalculatorView হুবহু; সার্ভার কনফিগ (/api/public/salary-calculator) থাকলে তা-ই */
@Composable
fun SalaryCalculatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // পুরো server config: grades, allowances, houseRentRate,
    // otMultiplier/otDivisor, note, effectiveDate, status
    var config by remember {
        mutableStateOf(SalaryCalculator.DEFAULT_GRADE_CONFIG) }
    val grades = config.grades
    val note = config.note
    var grade by remember { mutableStateOf(3) }
    var totalText by remember { mutableStateOf("19200") }
    LaunchedEffect(Unit) {
        runCatching {
            val json = withContext(Dispatchers.IO) {
                val conn = URL("https://smart-salary-app.onrender.com/api/public/salary-calculator")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 8000; conn.readTimeout = 8000
                conn.inputStream.bufferedReader().readText()
            }
            val cfg = JSONObject(json).optJSONObject("config")
            if (cfg != null) {
                config = SalaryCalculator.parseGradeConfig(cfg)
                if (totalText == "19200") totalText =
                    (config.grades[grade] ?: 19200.0).toInt().toString()
            }
        }
    }
    val total = totalText.toDoubleOrNull() ?: 0.0
    val s = SalaryCalculator.structureFromTotal(total, config)
    val valid = total > config.fixedAllowances
    SalaryShell(onBack) {
        SectionCard("বেতন হিসাব · ২০২৬ প্রাথমিক মডেল") {
            Text("গ্রেড ও সর্বমোট মাসিক বেতন লিখুন। সরকারি গেজেট প্রকাশিত হলে Admin Panel থেকে সূত্র হালনাগাদ হবে।",
                color = TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DropdownField("গ্রেড",
                    listOf("গ্রেড ১", "গ্রেড ২", "গ্রেড ৩", "গ্রেড ৪", "গ্রেড ৫ — শিক্ষানবিস"),
                    listOf("গ্রেড ১", "গ্রেড ২", "গ্রেড ৩", "গ্রেড ৪", "গ্রেড ৫ — শিক্ষানবিস")[grade - 1],
                    Modifier.weight(1f)) { label ->
                    grade = label.filter { it in '১'..'৫' }.firstOrNull()
                        ?.let { "১২৩৪৫".indexOf(it) + 1 } ?: 3
                    totalText = (grades[grade] ?: 0.0).let {
                        if (it == it.toInt().toDouble()) it.toInt().toString() else it.toString()
                    }
                }
                NumberField("সর্বমোট মাসিক বেতন (৳)", totalText,
                    { totalText = it }, Modifier.weight(1f))
            }
            Text("নির্বাচিত গ্রেড: ${bn(grade)} · ইনপুট মোট বেতন: ৳ ${bn(total)}",
                color = TextMain)
            val cells = listOf(
                "মূল বেতন" to s.basic, "বাড়ি ভাড়া" to s.house,
                "চিকিৎসা ভাতা" to s.medical, "খাদ্য ভাতা" to s.food,
                "যাতায়াত ভাতা" to s.travel, "ওভারটাইম / ঘণ্টা" to s.otRate
            )
            AdaptiveGrid(spacing = 9.dp) { cellColumns ->
            cells.chunked(cellColumns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    row.forEach { (label, v) ->
                        Card(colors = CardDefaults.cardColors(containerColor = Bg),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                                .border(1.dp, Line, RoundedCornerShape(14.dp))) {
                            Column(Modifier.padding(12.dp)) {
                                Text(label, color = TextMuted, fontSize = 12.sp)
                                Text(if (valid) "৳ ${bn(v)}" else "—", color = Mint,
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                    repeat(cellColumns - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            }
            Text(note, color = TextMuted, fontSize = 13.sp)
            Text("কার্যকর: ${config.effectiveDate} · অবস্থা: ${config.status} · " +
                "বাড়ি ভাড়া হার: ${bn(config.houseRentRate * 100)}% · " +
                "ওভারটাইম: মূল বেতন × ${bn(config.otMultiplier)} / " +
                bn(config.otDivisor), color = TextMuted, fontSize = 12.sp)
            Text(
                if (valid) "মোট যাচাই: ৳ ${bn(s.total)} · গ্রেড ${bn(grade)} রেফারেন্স: " +
                    "৳ ${bn(grades[grade] ?: 0.0)}" +
                    if (total < (grades[grade] ?: 0.0)) " · রেফারেন্সের চেয়ে কম" else ""
                else "সর্বমোট বেতন ভাতার যোগফলের চেয়ে বেশি হতে হবে।",
                color = TextMuted, fontSize = 13.sp)
            var pdfMsg by remember { mutableStateOf("") }
            // মূল salaryCalculatorView: একটাই বাটন "PDF / প্রিন্ট সংরক্ষণ"
            // (printSalaryEstimate); বাড়তি আলাদা PDF/প্রিন্ট বাটন নয়
            Button(onClick = {
                val text = "গ্রেড ${bn(grade)} · সর্বমোট মাসিক বেতন ৳ ${bn(total)}\n" +
                    cells.joinToString("\n") { "${it.first}: ৳ ${bn(it.second)}" } +
                    "\n$note"
                pdfMsg = com.ronykhan.smart.salary.payslip.TextPdf.print(
                    context, "salary-calculator.pdf",
                    "বেতন হিসাব · ২০২৬ প্রাথমিক মডেল", text)
            }, modifier = Modifier.fillMaxWidth()) {
                Text("PDF / প্রিন্ট সংরক্ষণ")
            }
            if (pdfMsg.isNotEmpty()) Text(pdfMsg, color = Mint, fontSize = 13.sp)
            Text("এটি অনুমানভিত্তিক হিসাব; সরকারি গেজেটের আগে চূড়ান্ত আইনগত বেতন হিসাব নয়।",
                color = TextMuted, fontSize = 13.sp)
        }
    }
}

// ================= নাইট বিল ও টিফিন বিলের নিয়ম (nightTiffinView হুবহু) =================

/**
 * অফিসের শিফট/ওভারটাইম অনুযায়ী নাইট ও টিফিন বিলের নিয়ম।
 * একাধিক শর্ত মিললে তালিকার প্রথম মেলা সূত্র কার্যকর (প্রতি বিলে একটি)।
 * নিয়ম এই অ্যাকাউন্টের বেতন কাঠামোর সঙ্গে সংরক্ষিত হয়।
 */
@Composable
fun NightTiffinRulesScreen(
    monthlyTotal: Double = 19200.0,
    onSaved: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    val structure = remember(monthlyTotal) { store.structureOrDefault(monthlyTotal) }
    var rules by remember { mutableStateOf(structure.effectiveRules) }
    var notice by remember { mutableStateOf("") }

    fun numText(v: Double) =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

    SalaryShell(onBack) {
        HeroCard(kicker = "OFFICE ALLOWANCE RULES", title = "নাইট বিল ও টিফিন বিল",
            desc = "অফিসের শিফট ও ওভারটাইমের নিয়ম অনুযায়ী নাইট ও টিফিন বিল " +
                "নির্ধারণ করুন। একাধিক শর্ত থাকলে তালিকার প্রথম মেলা সূত্র কার্যকর হবে।")
        SectionCard("সংরক্ষিত সূত্র") {
            if (rules.isEmpty())
                Text("কোনো নিয়ম নেই — টিফিন/নাইট বিল যোগ হবে না।", color = TextMuted)
            rules.forEachIndexed { index, rule ->
                Column(Modifier.fillMaxWidth()
                    .background(Bg, RoundedCornerShape(14.dp))
                    .border(1.dp, Line, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownField("শিফট",
                            listOf("A Shift", "B Shift", "General Shift"),
                            when (rule.shift) {
                                "A" -> "A Shift"; "B" -> "B Shift"; else -> "General Shift"
                            }, Modifier.weight(1f)) { label ->
                            val shift = when (label) {
                                "A Shift" -> "A"; "B Shift" -> "B"; else -> "General"
                            }
                            rules = rules.mapIndexed { i, r ->
                                if (i == index) r.copy(shift = shift) else r
                            }
                        }
                        DropdownField("বিল", listOf("টিফিন বিল", "নাইট বিল"),
                            if (rule.bill == "night") "নাইট বিল" else "টিফিন বিল",
                            Modifier.weight(1f)) { label ->
                            rules = rules.mapIndexed { i, r ->
                                if (i == index) r.copy(
                                    bill = if (label == "নাইট বিল") "night" else "tiffin")
                                else r
                            }
                        }
                    }
                    DropdownField("শর্ত",
                        listOf("ঠিক সমান", "কমপক্ষে", "এর বেশি", "ঘণ্টার মধ্যে"),
                        when (rule.op) {
                            "min" -> "কমপক্ষে"; "gt" -> "এর বেশি"
                            "range" -> "ঘণ্টার মধ্যে"; else -> "ঠিক সমান"
                        }) { label ->
                        val op = when (label) {
                            "কমপক্ষে" -> "min"; "এর বেশি" -> "gt"
                            "ঘণ্টার মধ্যে" -> "range"; else -> "eq"
                        }
                        rules = rules.mapIndexed { i, r ->
                            if (i == index) r.copy(op = op) else r
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField("ওভারটাইম ঘণ্টা", numText(rule.hours), { v ->
                            rules = rules.mapIndexed { i, r ->
                                if (i == index) r.copy(hours = v.toDoubleOrNull() ?: 0.0)
                                else r
                            }
                        }, Modifier.weight(1f))
                        if (rule.op == "range")
                            NumberField("সর্বোচ্চ ঘণ্টা (রেঞ্জ)", numText(rule.maxHours), { v ->
                                rules = rules.mapIndexed { i, r ->
                                    if (i == index) r.copy(
                                        maxHours = v.toDoubleOrNull() ?: 0.0)
                                    else r
                                }
                            }, Modifier.weight(1f))
                        NumberField("বিলের টাকা (৳)", numText(rule.amount), { v ->
                            rules = rules.mapIndexed { i, r ->
                                if (i == index) r.copy(amount = v.toDoubleOrNull() ?: 0.0)
                                else r
                            }
                        }, Modifier.weight(1f))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FieldLabel("অতিরিক্ত শর্ত / নোট")
                        OutlinedTextField(rule.extra, { v ->
                            rules = rules.mapIndexed { i, r ->
                                if (i == index) r.copy(extra = v.take(180)) else r
                            }
                        }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedButton(onClick = {
                        rules = rules.filterIndexed { i, _ -> i != index }
                    }) { Text("সূত্র বাদ দিন") }
                }
            }
            OutlinedButton(onClick = {
                rules = rules + SalaryCalculator.NightTiffinRule(
                    "A", "tiffin", "eq", 1.0, 1.0, 0.0)
            }, modifier = Modifier.fillMaxWidth()) { Text("＋ নতুন নিয়ম যোগ করুন") }
            Button(onClick = {
                if (rules.any { !SalaryCalculator.isValidRule(it) }) {
                    notice = "সূত্রের শিফট, ঘণ্টা, সীমা ও বিলের টাকা সঠিকভাবে দিন"
                } else {
                    store.saveStructure(structure.copy(nightTiffinRules = rules))
                    onSaved()
                    notice = "এই অফিসের নাইট ও টিফিন বিলের সূত্র সংরক্ষিত হয়েছে"
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("নিয়ম সংরক্ষণ করুন") }
            if (notice.isNotEmpty()) Text(notice, color = Mint, fontSize = 13.sp)
        }
    }
}
