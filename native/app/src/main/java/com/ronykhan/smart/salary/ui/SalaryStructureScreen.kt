package com.ronykhan.smart.salary.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.salary.SalaryStructureData

private fun numText(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

/**
 * বেতন কাঠামো — মূল salaryCard() হুবহু: সম্পাদনাযোগ্য ক্ষেত্র, বোনাস ও কর্তন,
 * অফিস পে স্লিপের নমুনা, সংরক্ষণ ও প্রাথমিক কাঠামো ফিরিয়ে আনা।
 * OCR বিশ্লেষণ এখনো বাকি (নমুনা ছবি সংরক্ষণ হয়, লেআউট তৈরি হয় না)।
 */
@Composable
fun SalaryStructureScreen(
    monthlyTotal: Double = 19200.0,
    onSaved: (Double) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { SalaryStore(context) }
    val initial = remember(monthlyTotal) { store.structureOrDefault(monthlyTotal) }
    var basic by remember { mutableStateOf(numText(initial.basic)) }
    var house by remember { mutableStateOf(numText(initial.house)) }
    var medical by remember { mutableStateOf(numText(initial.medical)) }
    var travel by remember { mutableStateOf(numText(initial.travel)) }
    var food by remember { mutableStateOf(numText(initial.food)) }
    var adj by remember { mutableStateOf(numText(initial.adj)) }
    var attB by remember { mutableStateOf(numText(initial.attB)) }
    var shiftB by remember { mutableStateOf(numText(initial.shiftB)) }
    var festivalBonus by remember { mutableStateOf(numText(initial.festivalBonus)) }
    var festivalMonths by remember { mutableStateOf(initial.festivalMonths) }
    var fundDed by remember { mutableStateOf(numText(initial.fundDed)) }
    var busDed by remember { mutableStateOf(numText(initial.busDed)) }
    var notice by remember { mutableStateOf("") }

    fun current() = SalaryStructureData(
        basic = basic.toDoubleOrNull() ?: 0.0, house = house.toDoubleOrNull() ?: 0.0,
        medical = medical.toDoubleOrNull() ?: 0.0, travel = travel.toDoubleOrNull() ?: 0.0,
        food = food.toDoubleOrNull() ?: 0.0, adj = adj.toDoubleOrNull() ?: 0.0,
        attB = attB.toDoubleOrNull() ?: 0.0, shiftB = shiftB.toDoubleOrNull() ?: 0.0,
        festivalBonus = festivalBonus.toDoubleOrNull() ?: 0.0,
        festivalMonths = festivalMonths.trim(),
        fundDed = fundDed.toDoubleOrNull() ?: 0.0, busDed = busDed.toDoubleOrNull() ?: 0.0,
        // নাইট/টিফিন নিয়ম আলাদা মেনুতে; কাঠামো সংরক্ষণে তা অক্ষত থাকবে
        nightTiffinRules = initial.nightTiffinRules
    )

    // অফিস পে স্লিপের নমুনা ছবি (URI সংরক্ষণ; OCR লেআউট বাকি)
    val samplePrefs = remember {
        context.getSharedPreferences("smart_salary_salary", Context.MODE_PRIVATE)
    }
    var sampleUri by remember { mutableStateOf(samplePrefs.getString("payslip_sample", "") ?: "") }
    var pickerOpen by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            sampleUri = uri.toString()
            samplePrefs.edit().putString("payslip_sample", sampleUri).apply()
            notice = "নমুনা ছবি সংরক্ষণ হয়েছে"
        }
    }
    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()) { bitmap ->
        notice = if (bitmap != null)
            "ছবি তোলা হয়েছে; স্থায়ী সংরক্ষণের জন্য গ্যালারি থেকে নির্বাচন করুন"
        else "ছবি তোলা হয়নি"
    }

    SalaryShell(onBack) {
        SectionCard("বেতন কাঠামো ও বোনাস সেটিংস") {
            Text("এখানে সংরক্ষিত তথ্য মাসিক হিসাব এবং পে স্লিপে ব্যবহার হবে।", color = TextMuted)
            Text("মূল বেতন ও ভাতা", color = Mint, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("মূল বেতন", basic, { basic = it }, Modifier.weight(1f))
                NumberField("বাড়ি ভাড়া ভাতা", house, { house = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("চিকিৎসা ভাতা", medical, { medical = it }, Modifier.weight(1f))
                NumberField("যাতায়াত ভাতা", travel, { travel = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("খাদ্য ভাতা", food, { food = it }, Modifier.weight(1f))
                NumberField("সমন্বয় (+/−)", adj, { adj = it }, Modifier.weight(1f))
            }
            RowKV("বর্তমান মূল বেতন ও ভাতার মোট", BnFormat.tk(current().total), mint = true)

            Text("বোনাস ও কর্তন", color = Mint, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("হাজিরা বোনাস (৳)", attB, { attB = it }, Modifier.weight(1f))
                NumberField("শিফট ভাতা (৳)", shiftB, { shiftB = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("উৎসব বোনাস (৳)", festivalBonus,
                    { festivalBonus = it }, Modifier.weight(1f))
                NumberField("ভবিষ্যৎ তহবিল কর্তন (৳)", fundDed,
                    { fundDed = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("বাস ভাড়া কর্তন (৳)", busDed, { busDed = it }, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FieldLabel("উৎসব বোনাস প্রযোজ্য মাস (১–১২, কমা দিয়ে)")
                OutlinedTextField(festivalMonths, { festivalMonths = it }, singleLine = true,
                    placeholder = { Text("যেমন: ৪, ১০") }, modifier = Modifier.fillMaxWidth())
                Text("একাধিক মাস হলে কমা দিয়ে লিখুন। ফাঁকা রাখলে উৎসব বোনাস যোগ হবে না।",
                    color = TextMuted, fontSize = 12.sp)
            }

            Text("অফিসের পে স্লিপের নমুনা", color = Mint,
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Column(Modifier.fillMaxWidth()
                .background(Mint.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                .border(1.dp, Line, RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("আপনার অফিসের পে স্লিপের পরিষ্কার ছবি দিন। ক্যামেরা অথবা গ্যালারি থেকে " +
                    "নির্বাচন করতে পারবেন। নমুনাটি শুধু এই অ্যাকাউন্টের সঙ্গে সংরক্ষিত থাকবে।",
                    color = TextMuted)
                if (sampleUri.isBlank())
                    Text("এখনও কোনো নমুনা যোগ করা হয়নি", color = TextMuted,
                        modifier = Modifier.fillMaxWidth()
                            .border(1.dp, Line, RoundedCornerShape(12.dp)).padding(18.dp))
                else
                    Text("✓ নমুনা ছবি সংরক্ষিত আছে", color = Mint)
                Button(onClick = { pickerOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("📷 / 🖼️ নমুনা ছবি যোগ করুন")
                }
                if (sampleUri.isNotBlank()) {
                    OutlinedButton(onClick = {
                        notice = "OCR বিশ্লেষণ এখনো বাকি — নমুনা ছবি সংরক্ষিত আছে, " +
                            "পে স্লিপে অফিস ফরম্যাটই দেখানো হবে"
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("✨ নমুনা বিশ্লেষণ ও পে-স্লিপ লেআউট তৈরি")
                    }
                    OutlinedButton(onClick = {
                        sampleUri = ""
                        samplePrefs.edit().remove("payslip_sample").apply()
                        notice = "নমুনা ছবি সরানো হয়েছে"
                    }, modifier = Modifier.fillMaxWidth()) { Text("নমুনা ছবি সরান") }
                }
            }

            Button(onClick = {
                val s = current()
                store.saveStructure(s)
                onSaved(s.total)
                notice = "বেতন কাঠামো, বোনাস ও কর্তনের তথ্য সংরক্ষিত হয়েছে; " +
                    "স্বয়ংক্রিয় পে স্লিপও হালনাগাদ হয়েছে"
            }, modifier = Modifier.fillMaxWidth()) { Text("বেতন কাঠামো সংরক্ষণ করুন") }
            OutlinedButton(onClick = {
                val keptRules = store.loadStructure()?.nightTiffinRules
                store.resetStructure()
                if (keptRules != null) store.saveStructure(
                    SalaryStructureData.fromTotal(monthlyTotal)
                        .copy(nightTiffinRules = keptRules))
                val d = SalaryStructureData.fromTotal(monthlyTotal)
                basic = numText(d.basic); house = numText(d.house)
                medical = numText(d.medical); travel = numText(d.travel)
                food = numText(d.food); adj = "0"; attB = "0"; shiftB = "0"
                festivalBonus = "0"; festivalMonths = ""; fundDed = "0"; busDed = "0"
                onSaved(d.total)
                notice = "প্রাথমিক বেতন কাঠামো ফিরিয়ে আনা হয়েছে"
            }, modifier = Modifier.fillMaxWidth()) {
                Text("প্রাথমিক বেতন কাঠামো ফিরিয়ে আনুন")
            }
            if (notice.isNotEmpty()) Text(notice, color = Mint, fontSize = 13.sp)
            Text("হাজিরা ও শিফট ভাতায় ধনাত্মক (+) অঙ্ক দিলে যোগ হবে, ঋণাত্মক (−) অঙ্ক দিলে " +
                "কর্তন হবে। উৎসব বোনাস শুধু নির্বাচিত মাসে যুক্ত হবে। " +
                "ভবিষ্যৎ তহবিল হাতে প্রাপ্ত বেতন থেকে বাদ যাবে।",
                color = TextMuted, fontSize = 13.sp)
        }
    }

    if (pickerOpen) AlertDialog(onDismissRequest = { pickerOpen = false },
        title = { Text("পে স্লিপের ছবি নির্বাচন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { pickerOpen = false; camera.launch(null) },
                    modifier = Modifier.fillMaxWidth()) { Text("📷 ক্যামেরা দিয়ে ছবি তুলুন") }
                OutlinedButton(onClick = { pickerOpen = false; gallery.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()) { Text("🖼️ গ্যালারি / ফাইল থেকে নিন") }
            }
        },
        confirmButton = { TextButton({ pickerOpen = false }) { Text("বাতিল") } })
}
