package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import com.ronykhan.smart.salary.salary.SalaryCalculator

/** বেতন কাঠামো — মোট বেতন দিলে basic/বাড়িভাড়া/ভাতা/OT হার (ধাপ ১-এর SalaryCalculator) */
@Composable
fun SalaryStructureScreen(onBack: () -> Unit) {
    var totalText by remember { mutableStateOf("") }
    val total = totalText.toDoubleOrNull() ?: 0.0
    val s = SalaryCalculator.structureFromTotal(total)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg, Card))).padding(16.dp)) {
        Text("বেতন কাঠামো", color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(totalText, { totalText = it }, label = { Text("সর্বমোট বেতন (৳)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Card),
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row2("মূল বেতন (Basic)", s.basic); Row2("বাড়ি ভাড়া", s.house)
                Row2("চিকিৎসা ভাতা", s.medical); Row2("খাদ্য ভাতা", s.food)
                Row2("যাতায়াত ভাতা", s.travel); Row2("সর্বমোট", s.total)
                Row2("ওভারটাইম হার (প্রতি ঘণ্টা)", s.otRate)
                Row2("দৈনিক মজুরি", SalaryCalculator.perDay(s.total))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("সূত্র: Basic = (সর্বমোট − ২৪৫০) ÷ ১.৫ · বাড়িভাড়া = Basic-এর ৫০% · OT হার = Basic ÷ ২০৮ × ২",
            color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onBack, Modifier.fillMaxWidth()) { Text("হোমে ফিরুন") }
    }
}

@Composable
private fun Row2(label: String, value: Double) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextMuted)
        Text("৳${"%.2f".format(value)}", color = TextMain, fontWeight = FontWeight.Bold)
    }
}
