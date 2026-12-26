package com.rony.khan.smart.salary.nativepreview.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rony.khan.smart.salary.nativepreview.data.local.DailyAttendanceRepository
import com.rony.khan.smart.salary.nativepreview.data.local.NativeAttendanceRecord
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun NativeAttendanceScreen(accountKey: String, repository: DailyAttendanceRepository) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var status by remember { mutableStateOf("উপস্থিত") }
    var shift by remember { mutableStateOf("General") }
    var overtime by remember { mutableStateOf("0") }
    var rows by remember { mutableStateOf<List<NativeAttendanceRecord>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            busy = true
            runCatching { repository.readDate(accountKey, date) }
                .onSuccess { rows = it; message = null }
                .onFailure { message = it.message ?: "হাজিরার তথ্য পড়া যায়নি।" }
            busy = false
        }
    }

    LaunchedEffect(accountKey) { reload() }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF153626))) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("দৈনিক হাজিরা", color = Color(0xFFE5C15B), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = date, onValueChange = { date = it }, label = { Text("তারিখ (YYYY-MM-DD)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("উপস্থিত", "অনুপস্থিত", "ছুটি").forEach { item ->
                    TextButton(onClick = { status = item }) {
                        Text(if (status == item) "✓ $item" else item, color = Color.White)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("General", "A", "B").forEach { item ->
                    TextButton(onClick = { shift = item }) {
                        Text(if (shift == item) "✓ $item" else item, color = Color.White)
                    }
                }
            }
            OutlinedTextField(
                value = overtime, onValueChange = { overtime = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("ওভারটাইম ঘণ্টা") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val hours = overtime.toDoubleOrNull()
                    if (hours == null || !hours.isFinite() || hours < 0.0) {
                        message = "ওভারটাইম ঘণ্টার মান সঠিক নয়।"
                    } else {
                        busy = true
                        scope.launch {
                            runCatching {
                                repository.save(
                                    accountKey,
                                    NativeAttendanceRecord(
                                        date = date.trim(), status = status, shift = shift,
                                        overtimeLabel = overtime, overtimeHours = hours
                                    )
                                )
                                repository.readDate(accountKey, date.trim())
                            }.onSuccess { rows = it; message = "হাজিরা এই ফোনের এনক্রিপ্টেড ডেটাবেসে সংরক্ষিত হয়েছে।" }
                                .onFailure { message = it.message ?: "হাজিরা সংরক্ষণ হয়নি।" }
                            busy = false
                        }
                    }
                }
            ) { Text(if (busy) "অপেক্ষা করুন…" else "হাজিরা সংরক্ষণ") }
            TextButton(onClick = { reload() }, enabled = !busy) { Text("এই তারিখের রেকর্ড দেখুন", color = Color(0xFFE5C15B)) }
            message?.let { Text(it, color = Color(0xFFD7E1D9)) }
            if (rows.isEmpty()) {
                Text("এই তারিখে কোনো রেকর্ড নেই।", color = Color(0xFFD7E1D9))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(rows, key = { it.rowOrdinal ?: 0 }) { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${row.status} • ${row.shift} • OT ${row.overtimeHours}h", color = Color.White)
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { repository.delete(accountKey, row.date, row.rowOrdinal ?: 0) }
                                        .onSuccess { reload(); message = "রেকর্ড মুছে ফেলা হয়েছে।" }
                                        .onFailure { message = it.message ?: "রেকর্ড মোছা যায়নি।" }
                                }
                            }) { Text("মুছুন", color = Color(0xFFFF8A80)) }
                        }
                    }
                }
            }
        }
    }
}
