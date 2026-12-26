package com.rony.khan.smart.salary.nativepreview.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rony.khan.smart.salary.nativepreview.domain.salary.DailyEntry
import com.rony.khan.smart.salary.nativepreview.domain.salary.DailySalaryCalculator
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * First native daily-pay calculation surface. It deliberately does not write
 * attendance or salary history until the account-scoped repository workflow
 * and source parity fixtures are complete.
 */
@Composable
fun NativeDailySalaryCalculatorScreen() {
    var monthlyEarnings by remember { mutableStateOf("15000") }
    var basicSalary by remember { mutableStateOf("8000") }
    var adjustment by remember { mutableStateOf("0") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var status by remember { mutableStateOf("কাজ") }
    var shift by remember { mutableStateOf("General") }
    var overtime by remember { mutableStateOf("0") }
    var result by remember { mutableStateOf<com.rony.khan.smart.salary.nativepreview.domain.salary.DailySalary?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF153626))) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("দৈনিক বেতন ও ওভারটাইম হিসাব", color = Color(0xFFE5C15B), fontWeight = FontWeight.Bold)
            Text("Native Kotlin হিসাবের প্রাথমিক স্ক্রিন • এখনো সংরক্ষণ চালু হয়নি",
                color = Color(0xFFD7E1D9), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(monthlyEarnings, { monthlyEarnings = it; result = null }, label = { Text("মাসিক মোট আয় (৳)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(basicSalary, { basicSalary = it; result = null }, label = { Text("মূল বেতন (৳)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(adjustment, { adjustment = it; result = null }, label = { Text("সমন্বয় (৳)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(date, { date = it; result = null }, label = { Text("তারিখ (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(status, { status = it; result = null }, label = { Text("উপস্থিতির অবস্থা") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(shift, { shift = it; result = null }, label = { Text("শিফট (General/A/B)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(overtime, { overtime = it; result = null }, label = { Text("ওভারটাইম ঘণ্টা") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    error = null
                    result = null
                    try {
                        val earnings = monthlyEarnings.toDouble()
                        val basic = basicSalary.toDouble()
                        val adj = adjustment.toDouble()
                        val hours = overtime.toDouble()
                        require(listOf(earnings, basic, adj, hours).all { it.isFinite() }) { "সংখ্যার মান সঠিক নয়।" }
                        require(shift in setOf("General", "A", "B")) { "শিফট General, A অথবা B দিন।" }
                        LocalDate.parse(date)
                        val rates = DailySalaryCalculator.rates(mapOf("monthly" to earnings), adj, basic)
                        result = DailySalaryCalculator.calculate(
                            DailyEntry(date = date, status = status, overtimeHours = hours, shift = shift),
                            rates
                        )
                    } catch (failure: DateTimeParseException) {
                        error = "তারিখ YYYY-MM-DD ফরম্যাটে দিন।"
                    } catch (failure: Throwable) {
                        error = failure.message ?: "হিসাব করা যায়নি।"
                    }
                }
            ) { Text("হিসাব করুন") }
            if (error != null) Text(error!!, color = Color(0xFFFF8A80))
            result?.let { value ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("দৈনিক মজুরি: ৳${"%.2f".format(value.wage)}", color = Color.White)
                    Text("ওভারটাইম: ৳${"%.2f".format(value.overtime)}", color = Color.White)
                    Text("টিফিন: ৳${"%.2f".format(value.tiffinAllowance)}", color = Color.White)
                    Text("নাইট বিল: ৳${"%.2f".format(value.nightAllowance)}", color = Color.White)
                    Text("মোট: ৳${"%.2f".format(value.total)}", color = Color(0xFFE5C15B), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
