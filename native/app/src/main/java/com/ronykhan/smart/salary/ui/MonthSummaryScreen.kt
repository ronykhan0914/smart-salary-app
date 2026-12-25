package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.MonthSummary

/** মাসের সারসংক্ষেপ + দৈনিক রেকর্ড তালিকা (Room থেকে) */
@Composable
fun MonthSummaryScreen(records: List<DailyRecord>, monthlyTotal: Double,
                       onDelete: (String) -> Unit, onBack: () -> Unit) {
    val s = MonthSummary.summarize(records, monthlyTotal)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg, Card))).padding(16.dp)) {
        Text("মাসের সারসংক্ষেপ", color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Card),
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("হাজিরা ${s.presentDays} দিন · অনুপস্থিত ${s.absentDays} · ছুটি ${s.leaveDays} · সাপ্তাহিক ছুটি ${s.weeklyOffDays}", color = TextMain)
                Text("মোট ওভারটাইম ${s.overtimeHours} ঘণ্টা", color = TextMain)
                Text("মজুরি ৳${"%.2f".format(s.wageTotal)} · OT ৳${"%.2f".format(s.otTotal)}", color = TextMain)
                Text("টিফিন/নাইট ৳${"%.2f".format(s.allowanceTotal)}", color = TextMain)
                Text("আনুমানিক প্রাপ্য ৳${"%.2f".format(s.estimatedPay)}",
                    color = Mint, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(records) { r ->
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${r.date} · ${r.status} · ${r.shift} · OT ${r.overtimeHours}ঘ", color = TextMain)
                        TextButton(onClick = { onDelete(r.date) }) { Text("মুছুন") }
                    }
                }
            }
        }
        OutlinedButton(onBack, Modifier.fillMaxWidth()) { Text("হোমে ফিরুন") }
    }
}
