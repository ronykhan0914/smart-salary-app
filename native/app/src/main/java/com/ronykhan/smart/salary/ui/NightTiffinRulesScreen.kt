package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.salary.NightTiffinRule
import com.ronykhan.smart.salary.salary.SalaryStore

/** অফিসের নিয়ম অনুযায়ী একাধিক সহজ শিফট/ঘণ্টাভিত্তিক নাইট ও টিফিন বিল সূত্র। */
@Composable
fun NightTiffinRulesScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember { SalaryStore(context) }
    var rules by remember { mutableStateOf(store.loadNightTiffinRules()) }
    var shift by remember { mutableStateOf("A") }
    var bill by remember { mutableStateOf("night") }
    var condition by remember { mutableStateOf("min") }
    var hours by remember { mutableStateOf("1") }
    var maxHours by remember { mutableStateOf("8") }
    var amount by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }

    fun save(next: List<NightTiffinRule>) {
        rules = next
        store.saveNightTiffinRules(next)
        notice = "নিয়ম সংরক্ষিত হয়েছে"
    }
    SalaryShell(onBack) {
        HeroCard(kicker = "OFFICE PAY RULES", title = "নাইট বিল ও টিফিন বিল",
            desc = "নিজের অফিসের শিফট ও ওভারটাইম অনুযায়ী বিলের সহজ নিয়ম যোগ করুন।",
            footerLabel = "সক্রিয় সূত্র", footerValue = bn(rules.size))
        SectionCard("নতুন বিলের নিয়ম") {
            FieldLabel("শিফট")
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("A", "B", "General").forEach { v ->
                    ChoiceButton(v, selected = shift == v, modifier = Modifier.weight(1f)) { shift = v }
                }
            }
            FieldLabel("বিলের ধরন")
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ChoiceButton("নাইট বিল", selected = bill == "night",
                    modifier = Modifier.weight(1f)) { bill = "night" }
                ChoiceButton("টিফিন বিল", selected = bill == "tiffin",
                    modifier = Modifier.weight(1f)) { bill = "tiffin" }
            }
            DropdownField("ওভারটাইমের শর্ত",
                listOf("ঠিক যত ঘণ্টা", "কমপক্ষে", "এর বেশি", "ঘণ্টার রেঞ্জ"),
                when (condition) {
                    "eq" -> "ঠিক যত ঘণ্টা"; "min" -> "কমপক্ষে"
                    "gt" -> "এর বেশি"; else -> "ঘণ্টার রেঞ্জ"
                }) {
                condition = when (it) {
                    "ঠিক যত ঘণ্টা" -> "eq"; "কমপক্ষে" -> "min"
                    "এর বেশি" -> "gt"; else -> "range"
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(if (condition == "range") "সর্বনিম্ন ঘণ্টা" else "ওভারটাইম ঘণ্টা",
                    hours, { hours = it }, Modifier.weight(1f))
                if (condition == "range")
                    NumberField("সর্বোচ্চ ঘণ্টা", maxHours, { maxHours = it }, Modifier.weight(1f))
            }
            NumberField("এই শর্তে বিল (৳)", amount, { amount = it })
            OutlinedTextField(note, { note = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("অতিরিক্ত নিয়ম (ঐচ্ছিক)") },
                minLines = 2, placeholder = { Text("যেমন: রাত ১০টার পর প্রযোজ্য") })
            Button(onClick = {
                val h = hours.toDoubleOrNull()
                val mx = if (condition == "range") maxHours.toDoubleOrNull() else h
                val money = amount.toDoubleOrNull()
                when {
                    h == null || h < 0 || mx == null || mx < h ->
                        notice = "ওভারটাইম ঘণ্টার সীমা সঠিকভাবে লিখুন"
                    money == null || money < 0 -> notice = "বিলের টাকার পরিমাণ সঠিকভাবে লিখুন"
                    else -> {
                        save(rules + NightTiffinRule(shift, bill, condition, h, mx, money, note.trim()))
                        note = ""
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("＋ নিয়ম যোগ ও সংরক্ষণ") }
            Text("একই বিলের একাধিক শর্ত মিললে তালিকার প্রথম মিল কার্যকর হবে।",
                color = TextMuted, fontSize = 12.sp)
        }
        SectionCard("সংরক্ষিত অফিসের নিয়ম", trailing = "${bn(rules.size)}টি সূত্র") {
            if (rules.isEmpty()) Text("এখনো কোনো নিয়ম নেই।", color = TextMuted)
            rules.forEachIndexed { index, rule ->
                val conditionText = when (rule.condition) {
                    "eq" -> "ঠিক ${bn(rule.hours)} ঘণ্টা"
                    "min" -> "কমপক্ষে ${bn(rule.hours)} ঘণ্টা"
                    "gt" -> "${bn(rule.hours)} ঘণ্টার বেশি"
                    else -> "${bn(rule.hours)}–${bn(rule.maxHours)} ঘণ্টা"
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("${rule.shift} শিফট · ${if (rule.bill == "night") "নাইট বিল" else "টিফিন বিল"}",
                            color = TextMain, fontWeight = FontWeight.Bold)
                        Text("$conditionText → ${BnFormat.tk(rule.amount)}", color = Mint, fontSize = 13.sp)
                        if (rule.note.isNotBlank()) Text(rule.note, color = TextMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { save(rules.filterIndexed { i, _ -> i != index }) }) {
                        Text("বাদ দিন", color = Color(0xFFFF9B9B))
                    }
                }
                if (index != rules.lastIndex) HorizontalDivider(color = Line)
            }
            OutlinedButton(onClick = {
                save(com.ronykhan.smart.salary.salary.defaultNightTiffinRules())
            }, modifier = Modifier.fillMaxWidth()) { Text("প্রাথমিক অফিসের নিয়ম ফিরিয়ে আনুন") }
            if (notice.isNotBlank()) Text(notice, color = Mint, fontSize = 12.sp)
        }
    }
}
