package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.DayOptions
import com.ronykhan.smart.salary.salary.SalaryCalculator
import java.time.LocalDate

/** দৈনিক ইনপুট — বর্তমান অ্যাপের ফিল্ড/নিয়ম হুবহু: তারিখ, ডিউটির অবস্থা, শিফট, OT ঘণ্টা, ছুটির ধরন */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyInputScreen(monthlyTotal: Double, onSave: (DailyRecord) -> Unit, onBack: () -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var status by remember { mutableStateOf("কাজ") }
    var shift by remember { mutableStateOf("General") }
    var otHours by remember { mutableStateOf(0.0) }
    var leaveType by remember { mutableStateOf("leave") }
    val allowances = SalaryCalculator.dailyAllowances(shift, otHours)
    val structure = SalaryCalculator.structureFromTotal(monthlyTotal)
    val perDay = SalaryCalculator.perDay(SalaryCalculator.monthlySalary(structure))
    val isFriday = runCatching { LocalDate.parse(date).dayOfWeek.value == 5 }.getOrDefault(false)
    val preview = SalaryCalculator.dayCalc(status, isFriday, otHours, shift, perDay, structure.otRate)

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg, Card)))
            .padding(16.dp).verticalScroll(rememberScrollState())
    ) {
        Text("দৈনিক ইনপুট", color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(date, { date = it }, label = { Text("তারিখ (yyyy-MM-dd)") },
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp)); Text("ডিউটির অবস্থা", color = TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOptions.STATUSES.forEach { s ->
                FilterChip(status == s, { status = s }, label = { Text(s) })
            }
        }
        if (status == "ছুটি") {
            Spacer(Modifier.height(10.dp)); Text("ছুটির ধরন", color = TextMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOptions.LEAVE_TYPES.forEach { (v, label) ->
                    FilterChip(leaveType == v, { leaveType = v }, label = { Text(label) })
                }
            }
        }
        Spacer(Modifier.height(14.dp)); Text("শিফট", color = TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOptions.SHIFTS.forEach { s ->
                FilterChip(shift == s, { shift = s },
                    label = { Text(if (s == "General") "General Duty" else "$s Shift") })
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("ওভারটাইম: $otHours ঘণ্টা", color = TextMuted)
        Slider(otHours.toFloat(), { otHours = (it * 2).toInt() / 2.0 },
            valueRange = 0f..12f, steps = 23)
        Card(colors = CardDefaults.cardColors(containerColor = Card),
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("দিনের হিসাব (প্রিভিউ)", color = Mint, fontWeight = FontWeight.Bold)
                Text("মজুরি ৳${"%.2f".format(preview.wage)} · OT ৳${"%.2f".format(preview.ot)}",
                    color = TextMain)
                Text("টিফিন ৳${allowances.tiffin} · নাইট ৳${allowances.night} · মোট ৳${"%.2f".format(preview.total)}",
                    color = TextMain)
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            onSave(DailyRecord(date, status, shift, otHours, allowances.tiffin, allowances.night,
                if (status == "ছুটি") leaveType else null))
        }, modifier = Modifier.fillMaxWidth()) { Text("দিনের হিসাব সংরক্ষণ করুন") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onBack, Modifier.fillMaxWidth()) { Text("হোমে ফিরুন") }
    }
}
