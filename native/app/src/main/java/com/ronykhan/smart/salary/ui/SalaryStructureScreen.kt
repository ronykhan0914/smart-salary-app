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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.salary.SalaryStructureData
import com.ronykhan.smart.salary.util.OcrSalaryTextParser
import com.ronykhan.smart.salary.util.PayslipOcr
import org.json.JSONArray

private fun numText(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

/**
 * বেতন কাঠামো — মূল salaryCard() হুবহু: সম্পাদনাযোগ্য ক্ষেত্র, বোনাস ও কর্তন,
 * অফিস পে স্লিপের নমুনা, সংরক্ষণ ও প্রাথমিক কাঠামো ফিরিয়ে আনা।
 * নমুনা বিশ্লেষণ: ML Kit OCR (ফোনেই, অফলাইন) লাইন পড়ে লেআউট
 * সংরক্ষণ করে ও পাওয়া বেতন-ক্ষেত্র ফর্মে বসায়; সংরক্ষণ ব্যবহারকারীর
 * হাতে (নিচের বাটন)। বাংলা লেবেল ML Kit পড়তে পারে না — ইংরেজি
 * লেবেল/সংখ্যা মিললেই ক্ষেত্র ভরবে, বাকি হাতে বসানো যাবে।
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
    var arrears by remember { mutableStateOf(numText(initial.arrears)) }
    var relativeDed by remember { mutableStateOf(numText(initial.relativeDed)) }
    var loan by remember { mutableStateOf(numText(initial.loan)) }
    var qsDed by remember { mutableStateOf(numText(initial.qsDed)) }
    var advance by remember { mutableStateOf(numText(initial.advance)) }
    var incomeTax by remember { mutableStateOf(numText(initial.incomeTax)) }
    var stamp by remember { mutableStateOf(numText(initial.stamp)) }
    var unpaidDed by remember { mutableStateOf(numText(initial.unpaidDed)) }
    var maternityAdjustment by remember {
        mutableStateOf(numText(initial.maternityAdjustment)) }
    // বাড়তি বেতন উপাদান (মূল u.e-এর অতিরিক্ত চাবি): নাম ও টাকার সারি
    var extraRows by remember {
        mutableStateOf(initial.extraComponents.map { it.key to numText(it.value) }) }
    var newExtraName by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }

    fun current() = SalaryStructureData(
        basic = basic.toDoubleOrNull() ?: 0.0, house = house.toDoubleOrNull() ?: 0.0,
        medical = medical.toDoubleOrNull() ?: 0.0, travel = travel.toDoubleOrNull() ?: 0.0,
        food = food.toDoubleOrNull() ?: 0.0, adj = adj.toDoubleOrNull() ?: 0.0,
        attB = attB.toDoubleOrNull() ?: 0.0, shiftB = shiftB.toDoubleOrNull() ?: 0.0,
        festivalBonus = festivalBonus.toDoubleOrNull() ?: 0.0,
        festivalMonths = festivalMonths.trim(),
        fundDed = fundDed.toDoubleOrNull() ?: 0.0, busDed = busDed.toDoubleOrNull() ?: 0.0,
        arrears = arrears.toDoubleOrNull() ?: 0.0,
        relativeDed = relativeDed.toDoubleOrNull() ?: 0.0,
        loan = loan.toDoubleOrNull() ?: 0.0,
        qsDed = qsDed.toDoubleOrNull() ?: 0.0,
        advance = advance.toDoubleOrNull() ?: 0.0,
        incomeTax = incomeTax.toDoubleOrNull() ?: 0.0,
        stamp = stamp.toDoubleOrNull() ?: 0.0,
        unpaidDed = unpaidDed.toDoubleOrNull() ?: 0.0,
        maternityAdjustment = maternityAdjustment.toDoubleOrNull() ?: 0.0,
        extraComponents = extraRows
            .filter { it.first.isNotBlank() }
            .associate { it.first.trim() to (it.second.toDoubleOrNull() ?: 0.0) },
        // নাইট/টিফিন নিয়ম আলাদা মেনুতে; কাঠামো সংরক্ষণে তা অক্ষত থাকবে
        nightTiffinRules = initial.nightTiffinRules
    )

    // অফিস পে স্লিপের নমুনা ছবি ও OCR লেআউট (একই prefs)
    var analyzing by remember { mutableStateOf(false) }
    var ocrLayoutSaved by remember { mutableStateOf(false) }
    fun applyOcr(lines: List<String>, error: String?, fromCamera: Boolean) {
        analyzing = false
        if (error != null) { notice = error; return }
        if (lines.isEmpty()) {
            notice = "ছবি থেকে লেখা পড়া যায়নি। পরিষ্কার, সোজা ছবি দিন।"
            return
        }
        val prefs = context.getSharedPreferences(
            "smart_salary_salary", Context.MODE_PRIVATE)
        prefs.edit().putString("payslip_ocr_lines",
            JSONArray(lines).toString()).apply()
        ocrLayoutSaved = true
        val f = OcrSalaryTextParser.parse(lines.joinToString("\n"))
        f.basic?.let { basic = numText(it) }
        f.houseRent?.let { house = numText(it) }
        f.medical?.let { medical = numText(it) }
        f.travel?.let { travel = numText(it) }
        f.food?.let { food = numText(it) }
        val filled = listOf(f.basic, f.houseRent, f.medical, f.travel, f.food)
            .count { it != null }
        notice = "নমুনা বিশ্লেষণ হয়েছে: ${lines.size} লাইন পড়া হয়েছে, " +
            "বেতনের ${filled}টি ক্ষেত্র ফর্মে বসেছে। যাচাই করে " +
            "“বেতন কাঠামো সংরক্ষণ করুন” চাপুন। পে স্লিপে নমুনার " +
            "লেআউটও দেখানো হবে।" +
            if (filled == 0) " কোনো ক্ষেত্র মেলেনি — বাংলা লেবেলের " +
                "পে-স্লিপে এমন হতে পারে; মান হাতে বসান।" else "" +
            if (fromCamera) " ক্যামেরার ছবি স্থায়ী সংরক্ষণ হয়নি; " +
                "লেআউট সংরক্ষিত আছে।" else ""
    }
    val samplePrefs = remember {
        context.getSharedPreferences("smart_salary_salary", Context.MODE_PRIVATE)
    }
    var sampleUri by remember { mutableStateOf(samplePrefs.getString("payslip_sample", "") ?: "") }
    // আগের বিশ্লেষণের লেআউট থাকলে তা জানানো (মূল "✓ লেআউট সংরক্ষিত")
    LaunchedEffect(Unit) {
        ocrLayoutSaved = !samplePrefs.getString("payslip_ocr_lines", "")
            .isNullOrBlank()
    }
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
        if (bitmap != null) {
            analyzing = true
            notice = "ছবি তোলা হয়েছে; বিশ্লেষণ চলছে…"
            PayslipOcr.recognize(context, bitmap) { lines, error ->
                applyOcr(lines, error, fromCamera = true)
            }
        } else notice = "ছবি তোলা হয়নি"
    }
    fun analyzeSample() {
        val uriText = sampleUri
        if (uriText.isBlank() || analyzing) return
        analyzing = true
        notice = "নমুনা বিশ্লেষণ চলছে…"
        PayslipOcr.recognize(context, Uri.parse(uriText)) { lines, error ->
            applyOcr(lines, error, fromCamera = false)
        }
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
            Text("বকেয়া ও কর্তন", color = Mint,
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("বকেয়া (৳)", arrears, { arrears = it },
                    Modifier.weight(1f))
                NumberField("স্বজন কর্তন (৳)", relativeDed,
                    { relativeDed = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("অগ্রিম ঋণ (৳)", loan, { loan = it },
                    Modifier.weight(1f))
                NumberField("কিউ এস কর্তন (৳)", qsDed, { qsDed = it },
                    Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("অগ্রিম (৳)", advance, { advance = it },
                    Modifier.weight(1f))
                NumberField("আয়কর (৳)", incomeTax, { incomeTax = it },
                    Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("রেভেনিউ স্ট্যাম্প (৳)", stamp, { stamp = it },
                    Modifier.weight(1f))
                NumberField("বিনা বেতনে কর্তন (৳)", unpaidDed,
                    { unpaidDed = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("মাতৃত্বকালীন সমন্বয় (৳)", maternityAdjustment,
                    { maternityAdjustment = it }, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }

            Text("বাড়তি বেতন উপাদান", color = Mint,
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("মূল পাঁচ উপাদানের বাইরে অফিসের অন্য ভাতা থাকলে নাম ও " +
                "টাকা যোগ করুন; মোট বেতন ও পে স্লিপে যুক্ত হবে।",
                color = TextMuted, fontSize = 13.sp)
            extraRows.forEachIndexed { index, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(row.first, { name ->
                        extraRows = extraRows.mapIndexed { i, r ->
                            if (i == index) name to r.second else r }
                    }, label = { Text("উপাদানের নাম") }, singleLine = true,
                        modifier = Modifier.weight(1.2f))
                    NumberField("টাকা (৳)", row.second, { amount ->
                        extraRows = extraRows.mapIndexed { i, r ->
                            if (i == index) r.first to amount else r }
                    }, Modifier.weight(1f))
                    TextButton(onClick = {
                        extraRows = extraRows.filterIndexed { i, _ -> i != index }
                    }) { Text("মুছুন", color = Color(0xFFFF9B9B)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(newExtraName, { newExtraName = it },
                    label = { Text("নতুন উপাদানের নাম") }, singleLine = true,
                    modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    if (newExtraName.isNotBlank()) {
                        extraRows = extraRows + (newExtraName.trim() to "0")
                        newExtraName = ""
                    }
                }) { Text("＋ যোগ করুন") }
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
                if (ocrLayoutSaved)
                    Text("✓ নমুনার OCR লেআউট সংরক্ষিত। পে স্লিপে এই " +
                        "লেআউটে হিসাব দেখানো হবে।", color = Mint)
                if (sampleUri.isNotBlank()) {
                    OutlinedButton(onClick = { analyzeSample() },
                        enabled = !analyzing,
                        modifier = Modifier.fillMaxWidth()) {
                        Text(if (analyzing) "বিশ্লেষণ চলছে…"
                            else "✨ নমুনা বিশ্লেষণ ও পে-স্লিপ লেআউট তৈরি")
                    }
                    OutlinedButton(onClick = {
                        sampleUri = ""
                        ocrLayoutSaved = false
                        samplePrefs.edit().remove("payslip_sample")
                            .remove("payslip_ocr_lines").apply()
                        notice = "নমুনা ছবি ও OCR লেআউট সরানো হয়েছে"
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
                // মূল resetSal: পুরো sal_ মোছে — নাইট/টিফিন নিয়ম ও
                // পে-স্লিপ নমুনা/লেআউটসহ ডিফল্ট ফেরে।
                store.resetStructure()
                sampleUri = ""
                ocrLayoutSaved = false
                samplePrefs.edit().remove("payslip_sample")
                    .remove("payslip_ocr_lines").apply()
                val d = SalaryStructureData.fromTotal(monthlyTotal)
                basic = numText(d.basic); house = numText(d.house)
                medical = numText(d.medical); travel = numText(d.travel)
                food = numText(d.food); adj = "0"; attB = "0"; shiftB = "0"
                festivalBonus = "0"; festivalMonths = ""; fundDed = "0"; busDed = "0"
                arrears = "0"; relativeDed = "0"; loan = "0"; qsDed = "0"
                advance = "0"; incomeTax = "0"; stamp = "0"; unpaidDed = "0"
                maternityAdjustment = "0"; extraRows = emptyList()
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
