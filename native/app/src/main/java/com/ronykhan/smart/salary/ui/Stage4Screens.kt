package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.Profile
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.net.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit,
          keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation()
            else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth())
}

/** লগইন: একই backend অ্যাকাউন্ট; অফলাইনে লগইন ছাড়াও অ্যাপ চলবে। */
@Composable
fun LoginScreen(store: ProfileStore, onDone: () -> Unit, onBack: () -> Unit) {
    var username by remember { mutableStateOf(store.load().username) }
    var password by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ScreenShell("লগইন", onBack) {
        Text("বর্তমান Smart Salary অ্যাকাউন্ট দিয়েই লগইন করুন। " +
            "ইন্টারনেট না থাকলে লগইন ছাড়াও হিসাব রাখা যাবে, পরে সিঙ্ক হবে।",
            color = TextMuted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Field("ইউজারনেম", username, { username = it })
        Spacer(Modifier.height(8.dp))
        Field("পাসওয়ার্ড", password, { password = it }, password = true)
        if (msg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(msg, color = Mint) }
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            busy = true; msg = "লগইন হচ্ছে…"
            scope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.login(username.trim().lowercase(), password) }
                    store.saveToken(res.getString("token"))
                    val user = res.optJSONObject("user") ?: JSONObject()
                    val prof = user.optJSONObject("profile") ?: JSONObject()
                    val cur = store.load()
                    store.save(cur.copy(
                        username = user.optString("username", username),
                        employeeCode = user.optString("employeeCode", cur.employeeCode),
                        name = prof.optString("name", cur.name),
                        ename = prof.optString("ename", cur.ename),
                        desig = prof.optString("desig", cur.desig),
                        email = prof.optString("email", cur.email)))
                    msg = "লগইন সফল"; onDone()
                } catch (e: Exception) {
                    msg = e.message ?: "লগইন হয়নি — ইন্টারনেট পরীক্ষা করুন"
                } finally { busy = false }
            }
        }, enabled = !busy && username.isNotBlank() && password.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()) { Text("লগইন করুন") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onDone, Modifier.fillMaxWidth()) { Text("অফলাইনে চালিয়ে যান") }
        Spacer(Modifier.weight(1f))
    }
}

/** প্রোফাইল: বিদ্যমান ফিল্ড (name/ename/desig/employeeCode/email) + গ্রেড/মাসিক বেতন/শিফট।
 *  মাসিক বেতন এখন থেকে এখান থেকে আসে (আগের ধ্রুবক ১৯২০০ সরেছে)। */
@Composable
fun ProfileScreen(store: ProfileStore, onSaved: (Profile) -> Unit, onBack: () -> Unit) {
    val init = remember { store.load() }
    var name by remember { mutableStateOf(init.name) }
    var ename by remember { mutableStateOf(init.ename) }
    var desig by remember { mutableStateOf(init.desig) }
    var code by remember { mutableStateOf(init.employeeCode) }
    var email by remember { mutableStateOf(init.email) }
    var grade by remember { mutableStateOf(init.grade) }
    var total by remember { mutableStateOf(init.monthlyTotal.toInt().toString()) }
    var shift by remember { mutableStateOf(init.shift) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    ScreenShell("প্রোফাইল", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Field("নাম (বাংলা)", name, { name = it }) }
            item { Field("নাম (ইংরেজি)", ename, { ename = it }) }
            item { Field("পদবি", desig, { desig = it }) }
            item { Field("কর্মী কোড", code, { code = it }) }
            item { Field("ইমেইল", email, { email = it }, KeyboardType.Email) }
            item {
                Text("গ্রেড (বাছাই করলে রেফারেন্স বেতন বসবে)", color = TextMuted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { g ->
                        FilterChip(selected = grade == g, onClick = {
                            grade = g
                            total = (Profile.GRADE_TOTALS[g] ?: 19200.0).toInt().toString()
                        }, label = { Text("গ্রেড $g") })
                    }
                }
            }
            item { Field("সর্বমোট মাসিক বেতন (৳)", total, { total = it }, KeyboardType.Number) }
            item {
                Text("সাধারণ শিফট", color = TextMuted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("General", "A", "B").forEach { s ->
                        FilterChip(selected = shift == s, onClick = { shift = s },
                            label = { Text(s) })
                    }
                }
            }
            if (msg.isNotEmpty()) item { Text(msg, color = Mint) }
            item {
                Button(onClick = {
                    val p = init.copy(name = name, ename = ename, desig = desig,
                        employeeCode = code, email = email, grade = grade,
                        monthlyTotal = total.toDoubleOrNull() ?: init.monthlyTotal, shift = shift)
                    store.save(p); onSaved(p)
                    val token = store.token()
                    if (token != null && email.contains("@")) {
                        scope.launch {
                            msg = try {
                                withContext(Dispatchers.IO) {
                                    ApiClient.updateProfile(token, JSONObject()
                                        .put("email", email).put("name", name)
                                        .put("ename", ename).put("desig", desig)
                                        .put("employeeCode", code)) }
                                "সংরক্ষিত ও সার্ভারে হালনাগাদ হয়েছে"
                            } catch (e: Exception) {
                                "ফোনে সংরক্ষিত; সার্ভারে হয়নি: ${e.message}"
                            }
                        }
                    } else msg = "ফোনে সংরক্ষিত হয়েছে"
                }, modifier = Modifier.fillMaxWidth()) { Text("সংরক্ষণ করুন") }
            }
        }
    }
}

/** সেটিংস: থিম পছন্দ + কুরআন/হাদিস নোটিফিকেশন (বিদ্যমান preferences endpoint) */
@Composable
fun SettingsScreen(store: ProfileStore, onBack: () -> Unit) {
    var theme by remember { mutableStateOf(store.theme) }
    var quran by remember { mutableStateOf(store.quranNotif) }
    var hadith by remember { mutableStateOf(store.hadithNotif) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun syncPrefs() {
        val token = store.token() ?: return
        scope.launch {
            msg = try {
                withContext(Dispatchers.IO) { ApiClient.setNotifPrefs(token, quran, hadith) }
                "নোটিফিকেশন পছন্দ সার্ভারে সংরক্ষিত"
            } catch (e: Exception) { "ফোনে সংরক্ষিত; সার্ভারে হয়নি" }
        }
    }
    ScreenShell("সেটিংস", onBack) {
        Text("থিম", color = Mint, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("emerald" to "এমারল্ড", "dark" to "ডার্ক", "light" to "লাইট").forEach { (k, label) ->
                FilterChip(selected = theme == k,
                    onClick = { theme = k; store.theme = k; ThemeState.name = k }, label = { Text(label) })
            }
        }
        Text("থিম বদলালে সব স্ক্রিনে সঙ্গে সঙ্গে কার্যকর হবে।",
            color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Text("নোটিফিকেশন", color = Mint, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("দৈনিক কুরআনের আয়াত", color = TextMain)
            Switch(quran, { quran = it; store.quranNotif = it; syncPrefs() })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("দৈনিক হাদিস", color = TextMain)
            Switch(hadith, { hadith = it; store.hadithNotif = it; syncPrefs() })
        }
        if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
    }
}

/** ব্যাকআপ/সিঙ্ক: অফলাইন-প্রথম; আপলোডের পর সার্ভারের state ডাউনলোড হয়ে মিশে যায়। */
@Composable
fun BackupScreen(store: ProfileStore, recordCount: Int,
                 onSync: (onResult: (String) -> Unit) -> Unit,
                 onLogin: () -> Unit, onBack: () -> Unit) {
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    ScreenShell("ব্যাকআপ ও সিঙ্ক", onBack) {
        InfoCard(listOf(
            "অবস্থা" to if (store.isLoggedIn) "লগইন করা (${store.load().username})" else "লগইন করা নেই",
            "ফোনে দৈনিক রেকর্ড" to "$recordCount দিন",
            "শেষ সিঙ্ক" to store.lastSyncAt.ifEmpty { "কখনো নয়" }
        ))
        Spacer(Modifier.height(10.dp))
        Text("অফলাইনে সব হিসাব ফোনেই থাকে। সিঙ্ক করলে দৈনিক রেকর্ড সার্ভারে " +
            "যাবে এবং সার্ভারের রেকর্ড ফোনে মিশে আসবে; একই তারিখে সর্বশেষ " +
            "পাঠানো রেকর্ড জিতবে, অন্য তারিখ মুছবে না।",
            color = TextMuted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        if (!store.isLoggedIn) {
            Button(onLogin, Modifier.fillMaxWidth()) { Text("আগে লগইন করুন") }
        } else {
            Button(onClick = { busy = true; msg = "সিঙ্ক হচ্ছে…"
                onSync { result -> msg = result; busy = false } },
                enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("এখনই সিঙ্ক করুন") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { store.clearToken(); msg = "লগআউট হয়েছে" },
                Modifier.fillMaxWidth()) { Text("লগআউট") }
        }
        if (msg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(msg, color = Mint) }
        Spacer(Modifier.weight(1f))
    }
}
