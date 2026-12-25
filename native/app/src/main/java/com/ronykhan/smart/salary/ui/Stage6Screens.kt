package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.net.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * অ্যাডমিন প্যানেল (ধাপ ৬): আলাদা admin লগইন (POST /api/admin/login,
 * টোকেনের মেয়াদ ৩০ মিনিট, শুধু মেমরিতে থাকে — সংরক্ষণ হয় না)।
 * admin অধিকার ছাড়া পরিসংখ্যান/ব্যবহারকারী তালিকা খুলবে না; সার্ভারও
 * adminOnly দিয়ে যাচাই করে (সাধারণ ব্যবহারকারীর টোকেনে 403)।
 *
 * Native-এ যা আছে: পরিসংখ্যান (/api/admin/stats) ও ব্যবহারকারী তালিকা
 * খোঁজাসহ (/api/admin/users) — শুধু দেখা।
 * ওয়েব admin.html-এই থাকবে (সিদ্ধান্ত ও কারণ): ব্যবহারকারী বন্ধ/পাসওয়ার্ড
 * রিসেট/ডাটা রিসেট/অ্যাকাউন্ট মুছে ফেলা, নতুন Admin তৈরি, Google Drive
 * ব্যাকআপ সংযোগ, push পাঠানো, বেতন ক্যালকুলেটর সেটিংস — এগুলো ধ্বংসাত্মক
 * বা বিরল কাজ; ভুল চাপে ক্ষতি এড়াতে ও নিরীক্ষার সুবিধায় ওয়েবেই নিরাপদ।
 */
@Composable
fun AdminScreen(onBack: () -> Unit) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var adminToken by remember { mutableStateOf<String?>(null) }
    var adminName by remember { mutableStateOf("") }
    var stats by remember { mutableStateOf<JSONObject?>(null) }
    var users by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun loadAll(token: String, q: String) {
        busy = true
        scope.launch {
            try {
                val (s, u) = withContext(Dispatchers.IO) {
                    ApiClient.adminStats(token) to ApiClient.adminUsers(token, q = q)
                }
                stats = s.optJSONObject("counts")
                val arr = u.optJSONArray("users")
                users = if (arr == null) emptyList()
                    else (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                msg = "মোট ব্যবহারকারী: ${u.optInt("total")}"
            } catch (e: Exception) {
                msg = "তথ্য আনা যায়নি: ${e.message}"
                if (e.message?.contains("403") == true) adminToken = null
            }
            busy = false
        }
    }

    ScreenShell("অ্যাডমিন প্যানেল", onBack) {
        if (adminToken == null) {
            Text("শুধু অনুমোদিত অ্যাডমিনের জন্য। সাধারণ লগইন দিয়ে খুলবে না।",
                color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Field("Admin ইউজারনেম", username, { username = it })
            Spacer(Modifier.height(8.dp))
            Field("Admin পাসওয়ার্ড", password, { password = it }, password = true)
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                busy = true; msg = ""
                scope.launch {
                    try {
                        val res = withContext(Dispatchers.IO) {
                            ApiClient.adminLogin(username.trim().lowercase(), password)
                        }
                        password = ""
                        adminToken = res.optString("token").ifEmpty { null }
                        adminName = res.optJSONObject("admin")?.optString("username") ?: ""
                        adminToken?.let { loadAll(it, "") }
                            ?: run { msg = "লগইন হয়নি"; busy = false }
                    } catch (e: Exception) {
                        msg = "লগইন হয়নি: ${e.message}"; busy = false
                    }
                }
            }, enabled = !busy && username.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()) { Text("Admin লগইন") }
        } else {
            Text("Admin: $adminName", color = Mint, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            stats?.let { c ->
                InfoCard(listOf(
                    "মোট ব্যবহারকারী" to "${c.optInt("total")}",
                    "সক্রিয়" to "${c.optInt("active")}",
                    "বন্ধ" to "${c.optInt("disabled")}",
                    "এই মাসে নতুন" to "${c.optInt("this_month")}"
                ))
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    Field("খুঁজুন (নাম/কোড/ইমেইল)", query, { query = it })
                }
                Button(onClick = { adminToken?.let { loadAll(it, query.trim()) } },
                    enabled = !busy) { Text("খুঁজুন") }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(users) { u ->
                    Card(colors = CardDefaults.cardColors(containerColor = Card),
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(u.optString("username"), color = TextMain,
                                fontWeight = FontWeight.Bold)
                            Text("কোড: ${u.optString("employee_code")}  •  " +
                                if (u.optBoolean("is_active")) "সক্রিয়" else "বন্ধ",
                                color = TextMuted, fontSize = 12.sp)
                            val email = u.optString("email")
                            if (email.isNotEmpty() && email != "null")
                                Text(email, color = TextMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("ব্যবহারকারী বন্ধ/পাসওয়ার্ড রিসেট/মুছে ফেলা ও Google Drive " +
                "ব্যাকআপের মতো কাজ ওয়েব Admin Panel থেকেই করতে হবে।",
                color = TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                adminToken = null; stats = null; users = emptyList(); msg = ""
            }, Modifier.fillMaxWidth()) { Text("Admin লগআউট") }
        }
        if (msg.isNotEmpty()) {
            Spacer(Modifier.height(8.dp)); Text(msg, color = Mint, fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))
    }
}

/** অ্যাপ গাইড: বর্তমান গাইডের ২১টি পাঠ হুবহু (GuideData.kt), পাঠ বেছে পড়া যায়। */
@Composable
fun GuideScreen(onBack: () -> Unit) {
    var open by remember { mutableStateOf(-1) }
    ScreenShell("অ্যাপ গাইড", onBack) {
        LazyColumn(Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(GUIDE_LESSONS.indices.toList()) { i ->
                val (title, lines) = GUIDE_LESSONS[i]
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    modifier = Modifier.fillMaxWidth()
                        .clickable { open = if (open == i) -1 else i }) {
                    Column(Modifier.padding(14.dp)) {
                        Text("${i + 1}. $title", color = TextMain,
                            fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (open == i) {
                            Spacer(Modifier.height(8.dp))
                            lines.forEach { line ->
                                Text(line, color = TextMuted, fontSize = 13.sp)
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}
