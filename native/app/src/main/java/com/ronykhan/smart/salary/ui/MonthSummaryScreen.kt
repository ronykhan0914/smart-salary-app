package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.DayOptions
import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStore
import java.time.LocalDate
import java.time.YearMonth

/**
 * মাসের সারাংশ — মূল totalsCard (ডিউটি ও ওভারটাইম সারাংশ) + সংরক্ষিত তালিকা।
 * records এক মাসের রেকর্ড (parent থেকে); ym না দিলে রেকর্ড থেকে ধরা হয়।
 */
@Composable
fun MonthSummaryScreen(
    records: List<DailyRecord>, monthlyTotal: Double,
    onDelete: (String) -> Unit, onBack: () -> Unit,
    ym: YearMonth? = null
) {
    val context = LocalContext.current
    val salaryStore = remember { SalaryStore(context) }
    val structure = remember(monthlyTotal) { salaryStore.structureOrDefault(monthlyTotal) }
    val nightTiffinRules = remember { salaryStore.loadNightTiffinRules() }
    val month = ym ?: records.firstOrNull()?.let {
        runCatching { YearMonth.from(LocalDate.parse(it.date)) }.getOrNull()
    } ?: YearMonth.now()
    var deleted by remember { mutableStateOf<Set<String>>(emptySet()) }
    val entries = records.filter { it.date !in deleted }.sortedBy { it.date }

    SalaryShell(onBack) {
        HeroCard(title = "${BN_MONTHS[month.monthValue - 1]} ${bnYear(month.year)} — সংরক্ষিত হিসাব",
            footerLabel = "এই মাসে সংরক্ষিত দিন",
            footerValue = "${bn(entries.size)} / ${bn(month.lengthOfMonth())}")
        DutySummaryCard(month, entries, structure, nightTiffinRules)
        SectionCard("${BN_MONTHS[month.monthValue - 1]} ${bnYear(month.year)} — সংরক্ষিত হিসাব",
            trailing = "${bn(entries.size)} দিন") {
            if (entries.isEmpty())
                Text("এই মাসে এখনো কোনো দিনের তথ্য নেই।", color = TextMuted)
            entries.forEach { e ->
                val d = LocalDate.parse(e.date)
                val c = SalaryLogic.dayResult(e, structure, nightTiffinRules)
                val shiftLabel = when (e.shift) {
                    "General" -> "General"; "B" -> "B Shift"; "A" -> "A Shift"
                    else -> e.shift.ifBlank { "—" }
                }
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("${bn(d.dayOfMonth)} ${BN_MONTHS[month.monthValue - 1]}",
                            color = TextMain, fontWeight = FontWeight.Bold)
                        Text("${DayOptions.WEEKDAYS[d.dayOfWeek.value % 7]} · ${e.status} · " +
                            "$shiftLabel · OT ${bn(e.overtimeHours)} ঘণ্টা · " +
                            BnFormat.tk(SalaryCalculator.round2(c.total)),
                            color = TextMuted, fontSize = 13.sp)
                    }
                    OutlinedButton(onClick = {
                        deleted = deleted + e.date; onDelete(e.date)
                    }) { Text("⌫", color = Color(0xFFFF9B9B)) }
                }
            }
        }
    }
}
