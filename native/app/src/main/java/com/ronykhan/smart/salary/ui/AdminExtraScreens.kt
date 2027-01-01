package com.ronykhan.smart.salary.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.net.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * অ্যাডমিন প্যানেলের বাকি পেজ — মূল admin.html হুবহু লেখা/ক্রম/endpoint:
 * Admin ব্যবস্থাপনা (Super Admin), বেতন সূত্র, বেতন কাঠামো পরিচালনা,
 * Admin Activity, নোটিফিকেশন (Push পরীক্ষা/আপডেট/Drive ব্যাকআপ) ও
 * নিরাপত্তা পেজের নিজের পাসওয়ার্ড পরিবর্তন।
 * টোকেন শুধু মেমরিতে (AdminScreen থেকে আসে), কোনো ফিচার বাদ নয়;
 * শুধু এই ডিভাইসে Admin push চালু করা FCM সেটিং ছাড়া সম্ভব নয় বলে
 * সৎভাবে বলা আছে (ওয়েব প্যানেলে তা Web Push দিয়ে হয়)।
 */

private fun jsonList(obj: JSONObject?, key: String): List<JSONObject> {
    val arr = obj?.optJSONArray(key) ?: return emptyList()
    return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
}

private fun numText(obj: JSONObject?, key: String): String {
    if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
    val v = obj.optDouble(key, Double.NaN)
    if (v.isNaN()) return obj.optString(key)
    return if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}

/** সংখ্যা ক্ষেত্রের লেখা থেকে Double; বাংলা অঙ্কও চলবে। */
internal fun adminParseNumber(text: String): Double? =
    acctBnToEn(text.trim()).toDoubleOrNull()

/** Push ফলাফলের লেখা মূল admin.html হুবহু। */
internal fun adminPushResultText(d: JSONObject): String =
    "Subscriptions: ${d.optInt("subscribers")} · Provider accepted: " +
        "${d.optInt("sent")} · Failed: ${d.optInt("failed")} · " +
        "Expired removed: ${d.optInt("expired")}। Provider accepted " +
        "মানে ফোনে প্রদর্শিত নিশ্চিত নয়।"

/** Activity action-এর বাংলা নাম মূল admin.html হুবহু। */
internal fun adminActivityLabel(action: String): String = when (action) {
    "user_status_changed" -> "ব্যবহারকারীর অবস্থা পরিবর্তন"
    "user_password_reset" -> "ব্যবহারকারীর পাসওয়ার্ড রিসেট"
    "user_account_deleted" -> "ব্যবহারকারী অ্যাকাউন্ট মুছে ফেলা"
    "admin_created" -> "নতুন Admin তৈরি"
    "admin_status_changed" -> "Admin অবস্থা পরিবর্তন"
    "admin_password_reset" -> "Admin পাসওয়ার্ড রিসেট"
    "admin_own_password_changed" -> "নিজের Admin পাসওয়ার্ড পরিবর্তন"
    else -> action.ifEmpty { "—" }
}

@Composable
private fun AdminMsg(msg: String) {
    if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
}

@Composable
private fun ConfirmDialog(title: String, text: String,
                          confirmLabel: String,
                          onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(title) }, text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        })
}

/** ♛ Admin ব্যবস্থাপনা — শুধু Super Admin (মূল admins পেজ)। */
@Composable
internal fun AdminAdminsPage(token: String, modifier: Modifier = Modifier) {
    var admins by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var newUser by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resetTarget by remember { mutableStateOf<JSONObject?>(null) }
    var toggleTarget by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()

    fun load() {
        busy = true
        scope.launch {
            try {
                val d = withContext(Dispatchers.IO) { ApiClient.adminAdmins(token) }
                admins = jsonList(d, "admins"); msg = ""
            } catch (e: Exception) { msg = e.message ?: "তথ্য আনা যায়নি" }
            busy = false
        }
    }
    LaunchedEffect(token) { load() }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle("নতুন Admin তৈরি")
                AcctMuted("শুধু Super Admin এই অংশ ব্যবহার করতে পারবেন। " +
                    "নতুন Admin সাধারণ ব্যবস্থাপনা করতে পারবেন, কিন্তু অন্য " +
                    "Admin তৈরি বা Super Admin নিয়ন্ত্রণ করতে পারবেন না।")
                Field("নতুন Admin Username", newUser, { newUser = it })
                Field("অস্থায়ী/প্রাথমিক Password (কমপক্ষে ১০ অক্ষর)",
                    newPass, { newPass = it }, password = true)
                Button(onClick = {
                    busy = true; msg = "তৈরি হচ্ছে…"
                    scope.launch {
                        msg = try {
                            withContext(Dispatchers.IO) {
                                ApiClient.adminCreateAdmin(token,
                                    newUser.trim(), newPass) }
                            newUser = ""; newPass = ""; load()
                            "নতুন Admin তৈরি হয়েছে"
                        } catch (e: Exception) { e.message ?: "তৈরি হয়নি" }
                        busy = false
                    }
                }, enabled = !busy && newUser.trim().length >= 3 &&
                    newPass.length >= 10,
                    modifier = Modifier.fillMaxWidth()) {
                    Text("নতুন Admin তৈরি করুন")
                }
                AdminMsg(msg)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                AcctTitle("Admin তালিকা")
                OutlinedButton(onClick = { load() }, enabled = !busy) {
                    Text("Refresh")
                }
            }
            if (admins.isEmpty()) AcctMuted("লোড হচ্ছে…")
        }
        items(admins, key = { it.optString("id") }) { a ->
            val isSuperAdmin = a.optBoolean("is_superadmin")
            val active = a.optBoolean("is_active")
            Card(colors = CardDefaults.cardColors(containerColor = Card),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(a.optString("username"), color = TextMain,
                        fontWeight = FontWeight.Bold)
                    Text((if (isSuperAdmin) "Super Admin" else "সাধারণ Admin") +
                        " · " + if (active) "সক্রিয়" else "নিষ্ক্রিয়",
                        color = TextMuted, fontSize = 12.sp)
                    if (isSuperAdmin) {
                        Text("মূল Admin", color = Mint, fontSize = 12.sp)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { toggleTarget = a },
                                enabled = !busy) {
                                Text(if (active) "বন্ধ করুন" else "সক্রিয় করুন")
                            }
                            OutlinedButton(onClick = { resetTarget = a },
                                enabled = !busy) { Text("পাসওয়ার্ড রিসেট") }
                        }
                    }
                }
            }
        }
    }
    toggleTarget?.let { a ->
        val active = a.optBoolean("is_active")
        ConfirmDialog("Admin অবস্থা",
            if (active) "এই Admin নিষ্ক্রিয় করবেন?"
            else "এই Admin সক্রিয় করবেন?",
            if (active) "বন্ধ করুন" else "সক্রিয় করুন",
            onConfirm = {
                toggleTarget = null; busy = true
                scope.launch {
                    msg = try {
                        withContext(Dispatchers.IO) {
                            ApiClient.adminAdminStatus(token,
                                a.optString("id"), !active) }
                        load(); "Admin status পরিবর্তন হয়েছে"
                    } catch (e: Exception) { e.message ?: "হয়নি" }
                    busy = false
                }
            }, onDismiss = { toggleTarget = null })
    }
    resetTarget?.let { a ->
        var pw by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { resetTarget = null },
            title = { Text("Admin পাসওয়ার্ড রিসেট") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${a.optString("username")} — নতুন পাসওয়ার্ড " +
                        "কমপক্ষে ১০ অক্ষর।", color = TextMuted, fontSize = 13.sp)
                    Field("নতুন পাসওয়ার্ড", pw, { pw = it }, password = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    resetTarget = null; busy = true
                    scope.launch {
                        msg = try {
                            withContext(Dispatchers.IO) {
                                ApiClient.adminAdminPasswordReset(token,
                                    a.optString("id"), pw) }
                            "Admin পাসওয়ার্ড রিসেট হয়েছে"
                        } catch (e: Exception) { e.message ?: "হয়নি" }
                        busy = false
                    }
                }, enabled = pw.length >= 10) { Text("রিসেট করুন") }
            },
            dismissButton = {
                TextButton(onClick = { resetTarget = null }) { Text("বাতিল") }
            })
    }
}

/** ৳ বেতন সূত্র সেটিংস — মূল salaryformula পেজ। */
@Composable
internal fun AdminSalaryFormulaPage(token: String,
                                    modifier: Modifier = Modifier) {
    var date by remember { mutableStateOf("2026-12-01") }
    var status by remember { mutableStateOf("provisional") }
    var grades by remember { mutableStateOf(List(5) { "" }) }
    var medical by remember { mutableStateOf("") }
    var food by remember { mutableStateOf("") }
    var transport by remember { mutableStateOf("") }
    var house by remember { mutableStateOf("") }
    var otMult by remember { mutableStateOf("") }
    var otDiv by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun load() {
        busy = true
        scope.launch {
            try {
                val d = withContext(Dispatchers.IO) {
                    ApiClient.adminSalaryCalculator(token) }
                val c = d.optJSONObject("config")
                if (c != null) {
                    date = c.optString("effectiveDate", "2026-12-01")
                    status = c.optString("status", "provisional")
                    val g = c.optJSONObject("grades")
                    grades = (1..5).map { numText(g, it.toString()) }
                    val al = c.optJSONObject("allowances")
                    medical = numText(al, "medical"); food = numText(al, "food")
                    transport = numText(al, "transport")
                    house = numText(c, "houseRentRate")
                    otMult = numText(c, "otMultiplier")
                    otDiv = numText(c, "otDivisor")
                    note = c.optString("note")
                }
                history = jsonList(d, "history")
                msg = "সর্বশেষ সূত্র লোড হয়েছে"
            } catch (e: Exception) { msg = e.message ?: "তথ্য আনা যায়নি" }
            busy = false
        }
    }
    LaunchedEffect(token) { load() }

    val gradeLabels = listOf("গ্রেড ১ মোট বেতন (৳)", "গ্রেড ২ মোট বেতন (৳)",
        "গ্রেড ৩ মোট বেতন (৳)", "গ্রেড ৪ মোট বেতন (৳)",
        "গ্রেড ৫ / শিক্ষানবিস মোট (৳)")
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle("🧮 গার্মেন্টস বেতন সূত্র সেটিংস")
                AcctMuted("Admin only")
                AcctMuted("সরকারি গেজেট হাতে পাওয়ার পর এখানে গেজেটের তথ্য " +
                    "বসাবেন। সংরক্ষণ করলে সব ব্যবহারকারীর বেতন হিসাব " +
                    "স্ক্রিনে নতুন সূত্র আসবে। প্রতিটি পরিবর্তনের আগের " +
                    "সংস্করণ Audit History-তে থাকবে।")
                Field("কার্যকর হওয়ার তারিখ (YYYY-MM-DD)", date, { date = it })
                AcctMuted("সূত্রের অবস্থা")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = status == "provisional",
                        onClick = { status = "provisional" },
                        label = { Text("প্রাথমিক / গেজেটের অপেক্ষায়") })
                    FilterChip(selected = status == "gazette",
                        onClick = { status = "gazette" },
                        label = { Text("সরকারি গেজেট অনুযায়ী") })
                }
                gradeLabels.forEachIndexed { i, label ->
                    Field(label, grades[i], { v ->
                        grades = grades.toMutableList().also { it[i] = v }
                    }, keyboard = KeyboardType.Decimal)
                }
                Field("চিকিৎসা ভাতা (৳)", medical, { medical = it },
                    keyboard = KeyboardType.Decimal)
                Field("খাদ্য ভাতা (৳)", food, { food = it },
                    keyboard = KeyboardType.Decimal)
                Field("যাতায়াত ভাতা (৳)", transport, { transport = it },
                    keyboard = KeyboardType.Decimal)
                Field("বাড়ি ভাড়া হার (যেমন 0.50 = ৫০%)", house, { house = it },
                    keyboard = KeyboardType.Decimal)
                Field("ওভারটাইম গুণক", otMult, { otMult = it },
                    keyboard = KeyboardType.Decimal)
                Field("ওভারটাইম ভাগক (ঘণ্টা)", otDiv, { otDiv = it },
                    keyboard = KeyboardType.Decimal)
                Field("সূত্রের নোট / গেজেট রেফারেন্স", note, { note = it })
                Button(onClick = {
                    val g = grades.map { adminParseNumber(it) }
                    val nums = listOf(medical, food, transport, house,
                        otMult, otDiv).map { adminParseNumber(it) }
                    if (g.any { it == null } || nums.any { it == null } ||
                        date.isBlank() || note.isBlank()) {
                        msg = "সব ক্ষেত্রে সঠিক সংখ্যা ও নোট দিন।"
                        return@Button
                    }
                    busy = true; msg = "সংরক্ষণ হচ্ছে…"
                    val config = JSONObject()
                        .put("effectiveDate", date.trim()).put("status", status)
                        .put("grades", JSONObject().apply {
                            g.forEachIndexed { i, v -> put("${i + 1}", v) }
                        })
                        .put("allowances", JSONObject()
                            .put("medical", nums[0]).put("food", nums[1])
                            .put("transport", nums[2]))
                        .put("houseRentRate", nums[3])
                        .put("otMultiplier", nums[4])
                        .put("otDivisor", nums[5])
                        .put("note", note.trim())
                    scope.launch {
                        msg = try {
                            val d = withContext(Dispatchers.IO) {
                                ApiClient.adminSaveSalaryCalculator(token, config) }
                            load()
                            d.optString("message", "সূত্র সংরক্ষণ হয়েছে")
                        } catch (e: Exception) { e.message ?: "সংরক্ষণ হয়নি" }
                        busy = false
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("সূত্র সংরক্ষণ করুন")
                }
                AdminMsg(msg)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                AcctTitle("পূর্ববর্তী সূত্রের ইতিহাস")
                OutlinedButton(onClick = { load() }, enabled = !busy) {
                    Text("Refresh")
                }
            }
            if (history.isEmpty()) AcctMuted("এখনো কোনো পূর্ববর্তী পরিবর্তন নেই")
        }
        items(history) { h ->
            val v = h.optJSONObject("setting_value")
            AcctCard {
                Text("${v?.optString("status")?.ifEmpty { "আগের সূত্র" } ?: "আগের সূত্র"} · " +
                    (v?.optString("effectiveDate")?.ifEmpty { "তারিখ নেই" }
                        ?: "তারিখ নেই"),
                    color = TextMain, fontWeight = FontWeight.Bold)
                AcctMuted(acctBn(h.optString("changed_at").take(19)
                    .replace('T', ' ')))
            }
        }
    }
}

/** ৳ বেতন কাঠামো পরিচালনা — মূল signupallowances পেজ। */
@Composable
internal fun AdminSignupAllowancesPage(token: String,
                                       modifier: Modifier = Modifier) {
    var medical by remember { mutableStateOf("") }
    var transport by remember { mutableStateOf("") }
    var food by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf<JSONObject?>(null) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun load() {
        busy = true
        scope.launch {
            try {
                val d = withContext(Dispatchers.IO) {
                    ApiClient.adminSignupAllowances(token) }
                val c = d.optJSONObject("config")
                medical = numText(c, "medical").ifEmpty { "0" }
                transport = numText(c, "transport").ifEmpty { "0" }
                food = numText(c, "food").ifEmpty { "0" }
                summary = c
                val updated = d.optString("updatedAt")
                msg = if (updated.isNotEmpty() && updated != "null")
                    "সর্বশেষ সংরক্ষণ: " + acctBn(updated.take(19)
                        .replace('T', ' '))
                else "এখনো কোনো মান সংরক্ষণ করা হয়নি"
            } catch (e: Exception) { msg = e.message ?: "তথ্য আনা যায়নি" }
            busy = false
        }
    }
    LaunchedEffect(token) { load() }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle("নতুন হিসাবের বেতন কাঠামো")
                AcctMuted("Admin control")
                AcctMuted("এখানে চিকিৎসা ভাতা, যাতায়াত ভাতা ও খাদ্য ভাতা " +
                    "একবার নির্ধারণ করলে নতুন হিসাব খোলার ফর্মে সবার জন্য " +
                    "স্বয়ংক্রিয়ভাবে বসবে। বাড়ি ভাড়া নতুন হিসাবের মূল " +
                    "মজুরির ৫০% হিসেবে অ্যাপ নিজে হিসাব করবে। পুরোনো " +
                    "অ্যাকাউন্টের বেতন পরিবর্তন হবে না।")
                Field("চিকিৎসা ভাতা (৳)", medical, { medical = it },
                    keyboard = KeyboardType.Decimal)
                Field("যাতায়াত ভাতা (৳)", transport, { transport = it },
                    keyboard = KeyboardType.Decimal)
                Field("খাদ্য ভাতা (৳)", food, { food = it },
                    keyboard = KeyboardType.Decimal)
                AcctMuted("বাড়ি ভাড়া: মূল মজুরির ৫০% (স্বয়ংক্রিয়) · " +
                    "মোট বেতন: মূল মজুরি + বাড়ি ভাড়া + তিনটি নির্ধারিত ভাতা")
                Button(onClick = {
                    val m = adminParseNumber(medical)
                    val tr = adminParseNumber(transport)
                    val f = adminParseNumber(food)
                    if (m == null || tr == null || f == null ||
                        m < 0 || tr < 0 || f < 0) {
                        msg = "সঠিক ভাতার অঙ্ক দিন।"; return@Button
                    }
                    busy = true; msg = "সংরক্ষণ হচ্ছে…"
                    scope.launch {
                        msg = try {
                            val d = withContext(Dispatchers.IO) {
                                ApiClient.adminSaveSignupAllowances(
                                    token, m, tr, f) }
                            load()
                            d.optString("message", "সবার জন্য ভাতা সংরক্ষণ হয়েছে")
                        } catch (e: Exception) { e.message ?: "সংরক্ষণ হয়নি" }
                        busy = false
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("সবার জন্য ভাতা সংরক্ষণ করুন")
                }
                AdminMsg(msg)
            }
        }
        item {
            AcctCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    AcctTitle("সর্বশেষ সংরক্ষিত মান")
                    OutlinedButton(onClick = { load() }, enabled = !busy) {
                        Text("Refresh")
                    }
                }
                val c = summary
                if (c == null) AcctMuted("লোড হচ্ছে…")
                else {
                    Text("চিকিৎসা ভাতা  ৳ ${acctBn(numText(c, "medical"))}",
                        color = TextMain)
                    Text("যাতায়াত ভাতা  ৳ ${acctBn(numText(c, "transport"))}",
                        color = TextMain)
                    Text("খাদ্য ভাতা  ৳ ${acctBn(numText(c, "food"))}",
                        color = TextMain)
                    Text("বাড়ি ভাড়া  মূল মজুরির ৫০%", color = TextMain)
                }
            }
        }
    }
}

/** ◷ Admin Activity / Audit Trail — মূল activity পেজ। */
@Composable
internal fun AdminActivityPage(token: String,
                               modifier: Modifier = Modifier) {
    var events by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun load() {
        busy = true
        scope.launch {
            try {
                val d = withContext(Dispatchers.IO) {
                    ApiClient.adminActivity(token, 100) }
                events = jsonList(d, "events")
                msg = "সর্বশেষ ${acctBn(events.size)}টি রেকর্ড"
            } catch (e: Exception) { msg = e.message ?: "তথ্য আনা যায়নি" }
            busy = false
        }
    }
    LaunchedEffect(token) { load() }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    AcctTitle("Admin Activity / Audit Trail")
                    OutlinedButton(onClick = { load() }, enabled = !busy) {
                        Text("Refresh")
                    }
                }
                AcctMuted("সার্ভার-সংরক্ষিত প্রশাসনিক কার্যক্রম। এখানে " +
                    "পাসওয়ার্ড বা গোপন তথ্য সংরক্ষণ করা হয় না। সাধারণ " +
                    "Admin এই রেকর্ড পরিবর্তন বা মুছতে পারে না।")
                AdminMsg(msg)
                if (events.isEmpty() && !busy)
                    AcctMuted("এখনো কোনো Admin কার্যক্রম রেকর্ড নেই।")
            }
        }
        items(events) { x ->
            val v = x.optJSONObject("setting_value") ?: JSONObject()
            AcctCard {
                Text(adminActivityLabel(v.optString("action")),
                    color = TextMain, fontWeight = FontWeight.Bold)
                AcctMuted("সময়: " + acctBn(x.optString("changed_at")
                    .take(19).replace('T', ' ')))
                AcctMuted("Admin: " +
                    x.optString("admin_username").ifEmpty { "—" })
                val target = (v.optString("targetType") + " #" +
                    v.optString("targetId")).trim()
                if (target != "#") AcctMuted("টার্গেট: $target")
                val details = v.optJSONObject("details")
                if (details != null && details.length() > 0)
                    AcctMuted("বিবরণ: $details")
            }
        }
    }
}

/** ♧ নোটিফিকেশন পরীক্ষা + আপডেট Push + Drive ব্যাকআপ — মূল notifications পেজ। */
@Composable
internal fun AdminNotificationsPage(token: String, isSuper: Boolean,
                                    modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var testMsg by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("/index.html") }
    var sendMsg by remember { mutableStateOf("") }
    var sendResult by remember { mutableStateOf("") }
    var driveStatus by remember {
        mutableStateOf("Backup সংযোগের অবস্থা যাচাই হয়নি।") }
    var busy by remember { mutableStateOf(false) }
    var confirmTest by remember { mutableStateOf(false) }
    var confirmSend by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun loadDrive() {
        scope.launch {
            driveStatus = try {
                val d = withContext(Dispatchers.IO) {
                    ApiClient.adminDriveStatus(token) }
                if (!d.optBoolean("connected"))
                    "Google Drive সংযুক্ত নয়। Super Admin একবার Google " +
                        "Account অনুমোদন দিন।"
                else {
                    val b = d.optJSONObject("lastBackup")
                    "সংযুক্ত: " + d.optString("email") +
                        if (b != null && b.optString("createdAt").isNotEmpty())
                            " · সর্বশেষ ব্যাকআপ: " +
                                acctBn(b.optString("createdAt").take(19)
                                    .replace('T', ' ')) + " · " +
                                acctBn(b.optInt("rowCount")) + " rows · " +
                                b.optString("fileName")
                        else " · এখনো কোনো স্বয়ংক্রিয় ব্যাকআপ সম্পন্ন হয়নি।"
                }
            } catch (e: Exception) { e.message ?: "যাচাই হয়নি" }
        }
    }
    LaunchedEffect(token) { loadDrive() }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle("Push Notification পরীক্ষা")
                AcctMuted("Admin only · সব subscribed device")
                AcctMuted("এই পরীক্ষা সব সক্রিয় Push Subscription-এ একটি " +
                    "সাধারণ Test Notification পাঠাবে। কুরআন/হাদিসের " +
                    "দৈনিক কনটেন্ট পাঠাবে না। প্রতি ৫ মিনিটে একবার " +
                    "পাঠানো যাবে।")
                AcctMuted("পাঠানোর আগে ফোনগুলোতে অ্যাপ/ওয়েব অ্যাপের " +
                    "Notification Permission Allow এবং Push Subscription " +
                    "সক্রিয় থাকতে হবে।")
                AcctMuted("🔔 এই Admin ডিভাইসে নতুন হিসাবের নোটিফিকেশন: " +
                    "Native অ্যাপে FCM সেটিং (google-services.json) এখনো " +
                    "বাকি, তাই এই ডিভাইসে চালু করা যাচ্ছে না — ওয়েব " +
                    "Admin Panel থেকে চালু করা যায়।")
                Button(onClick = { confirmTest = true }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth()) {
                    Text("সব সাবস্ক্রাইব করা ফোনে Test Notification পাঠান")
                }
                AdminMsg(testMsg)
                if (testResult.isNotEmpty()) AcctMuted(testResult)
            }
        }
        item {
            AcctCard {
                AcctTitle("সবার কাছে আপডেট নোটিফিকেশন পাঠান")
                AcctMuted("Admin only")
                AcctMuted("সাবস্ক্রাইব করা ফোনে নিজের শিরোনাম, বার্তা ও " +
                    "অ্যাপের লিংকসহ Push পাঠান। প্রতি ৫ মিনিটে একবার " +
                    "পাঠানো যাবে।")
                Field("নোটিফিকেশনের শিরোনাম", title, { title = it })
                Field("বার্তা", body, { body = it })
                Field("খোলার লিংক (অ্যাপের পথ বা HTTPS URL)", url, { url = it })
                Button(onClick = { confirmSend = true },
                    enabled = !busy && title.isNotBlank() &&
                        body.isNotBlank() && url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()) {
                    Text("সব সাবস্ক্রাইব করা ফোনে পাঠান")
                }
                AdminMsg(sendMsg)
                if (sendResult.isNotEmpty()) AcctMuted(sendResult)
            }
        }
        item {
            AcctCard {
                AcctTitle("দৈনিক সময়সূচি")
                AcctMuted("সকাল ৯:০০ — কুরআনের আয়াত (বাংলাদেশ সময়)")
                AcctMuted("রাত ৯:০০ — সহিহ বুখারি/মুসলিম হাদিস (বাংলাদেশ সময়)")
                AcctMuted("দৈনিক কনটেন্টের API বা delivery failure হলে " +
                    "এই পরীক্ষার ফল সেটি সমাধান হিসেবে গণ্য হবে না।")
            }
        }
        item {
            AcctCard {
                AcctTitle("কেন্দ্রীয় Google Drive ডাটাবেজ ব্যাকআপ")
                AcctMuted("Super Admin")
                AcctMuted("Super Admin-এর Google Drive-এ সব ব্যবহারকারীর " +
                    "ডাটাবেজের এনক্রিপ্টেড ব্যাকআপ প্রতিদিন রাত ২টায় জমা " +
                    "হয়। সর্বশেষ ৩০ দিনের কপি রাখা হয়। প্রথমবার Admin " +
                    "Google Account একবার সংযুক্ত করতে হয়।")
                if (isSuper) {
                    Button(onClick = {
                        busy = true
                        driveStatus = "Google অনুমতি লিংক তৈরি হচ্ছে…"
                        scope.launch {
                            try {
                                val d = withContext(Dispatchers.IO) {
                                    ApiClient.adminDriveConnect(token) }
                                val authUrl = d.optString("authUrl")
                                if (authUrl.isNotEmpty()) {
                                    context.startActivity(Intent(
                                        Intent.ACTION_VIEW, Uri.parse(authUrl)))
                                    driveStatus = "ব্রাউজারে Google অনুমতি " +
                                        "শেষ করে ফিরে এসে Backup Status " +
                                        "Refresh চাপুন।"
                                } else driveStatus = "অনুমতি লিংক পাওয়া যায়নি।"
                            } catch (e: Exception) {
                                driveStatus = e.message ?: "লিংক তৈরি হয়নি"
                            }
                            busy = false
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Google Drive সংযুক্ত করুন")
                    }
                } else {
                    AcctMuted("Drive সংযোগ শুধু Super Admin করতে পারবেন।")
                }
                OutlinedButton(onClick = { loadDrive() },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("Backup Status Refresh")
                }
                AcctMuted(driveStatus)
            }
        }
    }
    if (confirmTest) ConfirmDialog("Test Notification",
        "সব সক্রিয় Push Subscription-এ Test Notification পাঠাবেন?",
        "পাঠান",
        onConfirm = {
            confirmTest = false; busy = true
            testMsg = "পাঠানো হচ্ছে…"; testResult = ""
            scope.launch {
                try {
                    val d = withContext(Dispatchers.IO) {
                        ApiClient.adminPushTest(token) }
                    testMsg = "সার্ভারের ফলাফল পাওয়া গেছে"
                    testResult = adminPushResultText(d)
                } catch (e: Exception) {
                    testMsg = e.message ?: "পাঠানো হয়নি"
                }
                busy = false
            }
        }, onDismiss = { confirmTest = false })
    if (confirmSend) ConfirmDialog("আপডেট নোটিফিকেশন",
        "এই আপডেট নোটিফিকেশন সব সক্রিয় Push Subscription-এ পাঠাবেন?",
        "পাঠান",
        onConfirm = {
            confirmSend = false; busy = true
            sendMsg = "পাঠানো হচ্ছে…"; sendResult = ""
            scope.launch {
                try {
                    val d = withContext(Dispatchers.IO) {
                        ApiClient.adminPushSend(token, title.trim(),
                            body.trim(), url.trim()) }
                    sendMsg = "সার্ভারের ফলাফল পাওয়া গেছে"
                    sendResult = adminPushResultText(d)
                } catch (e: Exception) {
                    sendMsg = e.message ?: "পাঠানো হয়নি"
                }
                busy = false
            }
        }, onDismiss = { confirmSend = false })
}

/** নিরাপত্তা পেজ: নিজের Admin Password পরিবর্তন (মূল security পেজ)। */
@Composable
internal fun AdminChangePasswordCard(token: String,
                                     onChanged: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AcctCard {
        AcctTitle("Admin Password পরিবর্তন")
        AcctMuted("নতুন পাসওয়ার্ড কমপক্ষে ১০ অক্ষরের হতে হবে। " +
            "পরিবর্তনের পর আবার লগইন করতে হবে।")
        Field("বর্তমান Password", current, { current = it }, password = true)
        Field("নতুন Password", next, { next = it }, password = true)
        Field("নতুন Password আবার লিখুন", confirm, { confirm = it },
            password = true)
        Button(onClick = {
            if (next != confirm) {
                msg = "নতুন দুইটি পাসওয়ার্ড মিলছে না"; return@Button
            }
            busy = true; msg = "যাচাই হচ্ছে…"
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        ApiClient.adminChangePassword(token, current, next) }
                    onChanged()
                } catch (e: Exception) {
                    msg = e.message ?: "পরিবর্তন হয়নি"; busy = false
                }
            }
        }, enabled = !busy && current.isNotEmpty() && next.length >= 10,
            modifier = Modifier.fillMaxWidth()) {
            Text("Password পরিবর্তন করুন")
        }
        AdminMsg(msg)
    }
}
