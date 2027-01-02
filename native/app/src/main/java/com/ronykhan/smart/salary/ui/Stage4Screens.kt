package com.ronykhan.smart.salary.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.ronykhan.smart.salary.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.Profile
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.net.ApiClient
import com.ronykhan.smart.salary.net.ApiException
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.salary.SalaryStructureData
import com.ronykhan.smart.salary.sync.SyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.Period

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit,
          keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false,
          placeholder: String = "") {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true,
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder) }) else null,
        visualTransformation = if (password && !visible) PasswordVisualTransformation()
            else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        trailingIcon = if (password) ({
            TextButton(onClick = { visible = !visible },
                modifier = Modifier.semantics {
                    contentDescription =
                        if (visible) "পাসওয়ার্ড লুকান" else "পাসওয়ার্ড দেখান"
                }) { Text("👁") }
        }) else null,
        modifier = Modifier.fillMaxWidth())
}

/** যোগদানের তারিখ: মূল ক্যালেন্ডার পদ্ধতি — ছোট, ডায়নামিক,
 *  তারিখ নির্বাচন করলেই বন্ধ (CompactDatePickerDialog)। */
@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, label = { Text(label) },
        singleLine = true, placeholder = { Text("YYYY-MM-DD") },
        trailingIcon = {
            TextButton(onClick = { open = true },
                modifier = Modifier.semantics {
                    contentDescription = "$label ক্যালেন্ডার খুলুন"
                }) { Text("📅") }
        },
        modifier = Modifier.fillMaxWidth())
    if (open) {
        CompactDatePickerDialog(
            initial = runCatching { LocalDate.parse(value.trim()) }
                .getOrElse { LocalDate.now() },
            onDismiss = { open = false },
            onPick = { onChange(it.toString()) })
    }
}

private val RECOVERY_QUESTIONS = listOf(
    "আপনার প্রথম স্কুলের নাম কী?", "আপনার মায়ের নাম কী?",
    "আপনার জন্মস্থান কোথায়?", "আপনার প্রিয় খাবার কী?",
    "আপনার প্রথম কর্মস্থলের নাম কী?")

/** সংরক্ষিত নাইট/টিফিন সূত্র JSON (profile sync/backup-এর জন্য, PR #112) */
private fun nightTiffinRulesJson(context: android.content.Context): JSONArray? =
    SyncManager.nightTiffinRulesJson(
        SalaryStore(context).loadStructure()?.nightTiffinRules)

/**
 * সার্ভার/backup profile-এর নাইট/টিফিন সূত্র স্থানীয় কাঠামোতে বসানো
 * (PR #112 restore/sync); সূত্র না থাকলে আগের সূত্র অক্ষত থাকে।
 */
private fun applyNightTiffinRules(context: android.content.Context,
                                 rules: List<com.ronykhan.smart.salary.salary
                                     .SalaryCalculator.NightTiffinRule>?) {
    if (rules == null) return
    val salaryStore = SalaryStore(context)
    val current = salaryStore.loadStructure()
        ?: SalaryStructureData.fromTotal(0.0)
    salaryStore.saveStructure(current.copy(nightTiffinRules = rules))
}

/**
 * সার্ভার/backup profile এলে বেতন কাঠামোও হালনাগাদ (মূল getU
 * মিশ্রণের মতো) — শুধু নাইট/টিফিন সূত্র নয়।
 */
private fun applyProfileStructure(context: android.content.Context,
                                  prof: JSONObject,
                                  rules: List<com.ronykhan.smart.salary
                                      .salary.SalaryCalculator
                                      .NightTiffinRule>?) {
    SalaryStore(context).applyProfileStructure(prof, rules)
}

/**
 * লগইন / নতুন হিসাব খুলুন / পাসওয়ার্ড পুনরুদ্ধার — মূল অ্যাপের ট্যাব ও ধাপ হুবহু
 * (loginForm/regForm/showCreated/showRecover)। সার্ভার লগইন + অফলাইন
 * PBKDF2 যাচাই; মনে রাখুন = ৩০ দিনের সেশন।
 */
@Composable
fun LoginScreen(store: ProfileStore, onDone: () -> Unit, onBack: () -> Unit,
                initialUsername: String = "",
                initialTab: String = "login",
                initialNotice: String = "") {
    var tab by remember(initialTab) {
        mutableStateOf(initialTab) } // login|register|recover|created
    // একধাপ পিছনে: register/recover/created থেকে back দিলে লগইন ট্যাবে
    BackHandler(enabled = tab != "login") { tab = "login" }
    // account বদলাতে goLogin(k): লক্ষ্য username আগে থেকে বসানো (PR #112)
    var username by remember(initialUsername) {
        mutableStateOf(initialUsername.ifEmpty { store.load().username }) }
    var notice by remember(initialNotice) { mutableStateOf(initialNotice) }
    AcctShell("", onBack, showBack = true) {
        // মূল লোগো + SMART SALARY + tagline (login brand)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.smart_salary_logo),
                contentDescription = "Smart Salary লোগো",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(84.dp).clip(RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.height(8.dp))
            Text("SMART SALARY", color = Mint, fontSize = 24.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("আপনার বেতনের হিসাব, সহজে ও নিরাপদে", color = TextMuted,
                fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(14.dp))
        if (tab == "login" || tab == "register") {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(Card).padding(4.dp)) {
                listOf("login" to "লগইন", "register" to "নতুন হিসাব খুলুন").forEach { (key, label) ->
                    val on = tab == key
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (on) Brush.linearGradient(
                            listOf(Color(0xFFE8CE8D), Color(0xFFB98A36)))
                            else Brush.linearGradient(listOf(Card, Card)))
                        .clickable { tab = key; notice = "" }
                        .padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            color = if (on) Color(0xFF1B160B) else TextMuted)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (notice.isNotEmpty()) {
            Text(notice, color = Mint, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
        }
        when (tab) {
            "register" -> RegisterForm(store,
                onCreated = { user, code -> username = user; tab = "created:$code" })
            "recover" -> RecoverForm(store,
                onBackToLogin = { tab = "login" },
                onDone = { user ->
                    username = user; tab = "login"
                    notice = "নতুন পাসওয়ার্ড সংরক্ষিত হয়েছে। এখন লগইন করুন।"
                })
            else -> if (tab.startsWith("created:")) {
                val code = tab.removePrefix("created:")
                AcctCard {
                    Text("হিসাব খোলা হয়েছে ✓", color = TextMuted,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text("ইমেইল: $username", color = TextMain, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text("এই ইমেইল ও পাসওয়ার্ড দিয়ে লগইন করুন।",
                        color = TextMuted, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center)
                    Text("পুনরুদ্ধার কোড (এখানে একবারই দেখানো হবে)", color = TextMuted,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text(code, color = Mint, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text("এটি কাগজে লিখে নিরাপদ জায়গায় রাখুন।", color = TextMuted,
                        fontSize = 12.sp, modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { tab = "login" }, modifier = Modifier.fillMaxWidth()) {
                    Text("লগইন পেজে যান")
                }
            } else LoginForm(store, username, { username = it },
                onForgot = { tab = "recover" }, onDone = onDone)
        }
    }
}

@Composable
private fun ColumnScope.LoginForm(store: ProfileStore, username: String,
                      onUsername: (String) -> Unit, onForgot: () -> Unit,
                      onDone: () -> Unit) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var rememberMe by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Field("ইমেইল / ইউজারনেম", username, onUsername,
            KeyboardType.Email, placeholder = "ইমেইল ঠিকানা লিখুন") }
        item { Field("Password", password, { password = it },
            password = true, placeholder = "পাসওয়ার্ড") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(rememberMe, { rememberMe = it })
                Text("এই ফোনে মনে রাখুন (৩০ দিন)", color = TextMuted, fontSize = 14.sp)
            }
        }
        if (err.isNotEmpty()) item {
            Text(err, color = Color(0xFFFF8A8A), fontSize = 13.sp)
        }
        item {
            Button(onClick = {
                busy = true; err = ""
                val user = username.trim().lowercase()
                scope.launch {
                    try {
                        val res = withContext(Dispatchers.IO) {
                            ApiClient.login(user, password, rememberMe) }
                        // মনে রাখুন: access+refresh (৩০ দিন নবায়ন);
                        // না হলে শুধু access, মেমরি session-এ sync চলবে
                        store.saveToken(res.getString("token"),
                            refreshToken = if (rememberMe)
                                res.optString("refreshToken")
                                    .takeIf { it.isNotBlank() } else null)
                        val u = res.optJSONObject("user") ?: JSONObject()
                        val serverProfile =
                            u.optJSONObject("profile") ?: JSONObject()
                        // নতুন হিসাবে username-এর জায়গায় ইমেইল আসে;
                        // পুরোনো হিসাবে username অক্ষত থাকে।
                        val canonical = u.optString("username")
                            .ifEmpty { u.optString("email", user) }
                        store.saveFromServerJson(serverProfile,
                            canonical,
                            u.optString("employeeCode")
                                .ifEmpty { serverProfile.optString("id") },
                            rememberSession = rememberMe)
                        // sync থেকে কাঠামো + নাইট/টিফিন সূত্র ফেরত
                        applyProfileStructure(context, serverProfile,
                            SyncManager.parseNightTiffinRules(
                                serverProfile.optJSONArray("nightTiffinRules")))
                        withContext(Dispatchers.IO) {
                            store.saveOfflineCredential(canonical, password) }
                        onDone()
                    } catch (e: ApiException) {
                        // সার্ভার উত্তর দিয়েছে (ভুল পাসওয়ার্ড/বন্ধ অ্যাকাউন্ট) — অফলাইন bypass নয়
                        err = e.message ?: "অনলাইন লগইন ব্যর্থ"
                    } catch (e: Exception) {
                        val offlineOk = withContext(Dispatchers.IO) {
                            store.verifyOfflineLoginFor(user, password) }
                        if (offlineOk) {
                            // যাচাই করা অফলাইন লগইনেও মূল sessSave হুবহু session
                            store.switchToAccount(user)
                            onDone()
                        }
                        else err = "সার্ভারে সংযোগ নেই; এই ডিভাইসে নিরাপদ অফলাইন লগইন সক্রিয় নেই অথবা পাসওয়ার্ড মেলেনি"
                    } finally { busy = false }
                }
            }, enabled = !busy && username.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()) { Text("লগইন করুন") }
        }
        item {
            TextButton(onForgot, Modifier.fillMaxWidth()) {
                Text("পাসওয়ার্ড ভুলে গেছেন?")
            }
        }
    }
}

@Composable
private fun ColumnScope.RegisterForm(store: ProfileStore, onCreated: (String, String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var desig by remember { mutableStateOf("") }
    var dept by remember { mutableStateOf("") }
    var empId by remember { mutableStateOf("") }
    var doj by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var question by remember { mutableStateOf(RECOVERY_QUESTIONS[0]) }
    var answer by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle("নতুন স্মার্ট অ্যাকাউন্ট")
                AcctMuted("অল্প তথ্য দিয়ে সহজে হিসাব খুলুন।")
            }
        }
        item { Field("নাম *", name, { name = it }, placeholder = "আপনার নাম") }
        item { Field("অফিসের নাম *", company, { company = it },
            placeholder = "অফিস / প্রতিষ্ঠানের নাম") }
        item { Field("পদবী *", desig, { desig = it }, placeholder = "আপনার পদবী") }
        item { Field("বিভাগ *", dept, { dept = it }, placeholder = "আপনার বিভাগ") }
        item { Field("আইডি কার্ড নাম্বার *", empId, { empId = it },
            placeholder = "কর্মী আইডি / কার্ড নম্বর") }
        item { DateField("চাকরিতে যোগদানের তারিখ *", doj, { doj = it }) }
        item { Field("ইমেইল / জিমেইল *", email, { email = it },
            KeyboardType.Email, placeholder = "এই ইমেইল দিয়েই লগইন হবে") }
        item { Field("পাসওয়ার্ড *", pw, { pw = it },
            password = true, placeholder = "কমপক্ষে ৮ অক্ষর") }
        item { Field("পাসওয়ার্ড নিশ্চিত করুন *", pw2, { pw2 = it },
            password = true, placeholder = "আবার পাসওয়ার্ড লিখুন") }
        item {
            Text("ভুলে গেলে উদ্ধারের প্রশ্ন *", color = TextMuted, fontSize = 13.sp)
            RECOVERY_QUESTIONS.forEach { q ->
                Row(Modifier.fillMaxWidth().clickable { question = q },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(question == q, { question = q })
                    Text(q, color = TextMain, fontSize = 14.sp)
                }
            }
        }
        item { Field("উত্তর *", answer, { answer = it },
            placeholder = "উত্তরটি মনে রাখুন") }
        item {
            Row(verticalAlignment = Alignment.Top) {
                Checkbox(agree, { agree = it })
                Column {
                    Text("আমি Terms of Service এবং Privacy Policy পড়েছি ও মেনে নিচ্ছি। " +
                        "টিক না দিলে অ্যাকাউন্ট খোলা যাবে না।",
                        color = TextMain, fontSize = 13.sp, lineHeight = 19.sp)
                    Row {
                        TextButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://smart-salary-app.onrender.com/terms.html")))
                        }) { Text("Terms of Service") }
                        TextButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://smart-salary-app.onrender.com/privacy.html")))
                        }) { Text("Privacy Policy") }
                    }
                }
            }
        }
        item {
            AcctCard {
                AcctMuted("💡 অন্যান্য বাকি সম্পূর্ণ তথ্য প্রোফাইল মেনু থেকে দিয়ে দিতে হবে। না হলে অ্যাপের কাজে বাধাগ্রস্ত হবে।")
            }
        }
        if (err.isNotEmpty()) item { Text(err, color = Color(0xFFFF8A8A), fontSize = 13.sp) }
        item {
            Button(onClick = {
                val required = listOf(
                    name to "নাম", company to "অফিসের নাম", desig to "পদবী",
                    dept to "বিভাগ", empId to "আইডি কার্ড নাম্বার",
                    doj to "চাকরিতে যোগদানের তারিখ", email to "ইমেইল / জিমেইল",
                    pw to "পাসওয়ার্ড",
                    pw2 to "পাসওয়ার্ড নিশ্চিতকরণ", answer to "উদ্ধারের প্রশ্নের উত্তর")
                val miss = required.firstOrNull { it.first.isBlank() }
                err = when {
                    miss != null -> miss.second + " লিখুন"
                    !agree -> "Terms of Service ও Privacy Policy মেনে নিতে টিক চিহ্ন দিন। সম্মতি ছাড়া অ্যাকাউন্ট খোলা যাবে না।"
                    empId.trim().length > 80 ->
                        "আইডি কার্ড নাম্বার সর্বোচ্চ ৮০ অক্ষরের হতে পারবে"
                    !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim()) ->
                        "সঠিক ইমেইল / জিমেইল লিখুন"
                    pw.length < 8 -> "পাসওয়ার্ড কমপক্ষে ৮ অক্ষর হতে হবে"
                    pw != pw2 -> "পাসওয়ার্ড দুবার মেলেনি"
                    else -> ""
                }
                if (err.isEmpty()) err = store.duplicateRegistration(
                    email, empId, email) ?: ""
                if (err.isNotEmpty()) return@Button
                busy = true; err = "নিরাপদ অ্যাকাউন্ট তৈরি হচ্ছে…"
                val mail = email.trim().lowercase()
                val username = mail
                scope.launch {
                    try {
                        val profile = JSONObject()
                            .put("name", name.trim()).put("ename", name.trim())
                            .put("email", mail).put("id", empId.trim())
                            .put("desig", desig.trim()).put("company", company.trim())
                            .put("dept", dept.trim()).put("doj", doj.trim())
                            .put("days", 0).put("present", 0).put("salaryTotal", 0)
                            .put("pfRate", 7).put("pfDed", 0).put("otRate", 0)
                            .put("e", JSONObject().put("basic", 0).put("house", 0)
                                .put("medical", 0).put("travel", 0).put("food", 0))
                            .put("adj", 0).put("attB", 0).put("shiftB", 0)
                            .put("busDed", 0).put("fundDed", 0).put("hist", JSONArray())
                        val res = withContext(Dispatchers.IO) {
                            // মূল waitForRegistrationApi: health ৩ বার
                            // retry (১.৮ সেকেন্ড ব্যবধান), প্রস্তুত না
                            // হলে নিবন্ধন শুরুই হয় না
                            var lastError: Exception? = null
                            var ready = false
                            for (attempt in 0 until 3) {
                                try {
                                    val health = ApiClient.health()
                                    if (health.optBoolean("ok") &&
                                        health.optString("database") == "ready") {
                                        ready = true; break
                                    }
                                    lastError = IllegalStateException(
                                        if (health.optString("database") ==
                                            "schema_not_ready")
                                            "ডাটাবেস এখনো প্রস্তুত নয়। কিছুক্ষণ পর আবার চেষ্টা করুন।"
                                        else "কেন্দ্রীয় সার্ভার প্রস্তুত নয়।")
                                } catch (e: Exception) { lastError = e }
                                if (attempt < 2)
                                    kotlinx.coroutines.delay(1800)
                            }
                            if (!ready) throw IllegalStateException(
                                lastError?.message?.takeIf {
                                    it.contains("ডাটাবেস") ||
                                        it.contains("সার্ভার প্রস্তুত") }
                                    ?: "সার্ভারে সংযোগ হচ্ছে না। ইন্টারনেট বা সার্ভার পরীক্ষা করে আবার চেষ্টা করুন।")
                            try {
                                ApiClient.register(empId.trim(), pw, mail,
                                    profile, question, answer)
                            } catch (e: ApiException) {
                                throw e
                            } catch (e: Exception) {
                                // Network ছিন্ন: হিসাব তৈরি হয়ে থাকতে
                                // পারে — login দিয়ে reconcile (মূল নিয়ম);
                                // সফল হলে তৈরি হিসেবেই ধরা হয়
                                try {
                                    ApiClient.login(mail, pw,
                                        remember = false)
                                } catch (loginError: Exception) { throw e }
                            }
                        }
                        val token = res.optString("token")
                        if (token.isEmpty())
                            throw IllegalStateException("সার্ভার অ্যাকাউন্ট তৈরি নিশ্চিত করতে পারেনি।")
                        store.saveToken(token)
                        // মূল নিয়ম: নিবন্ধনের পর session চালু হয় না,
                        // লগইন পেজে পাসওয়ার্ড দিয়ে লগইন বাধ্যতামূলক
                        store.saveFromServerJson(profile, username,
                            empId.trim(), rememberSession = false,
                            startSession = false)
                        val code = res.optString("recoveryCode")
                            .ifEmpty { ProfileStore.genRecoveryCode() }
                        withContext(Dispatchers.IO) {
                            store.saveOfflineCredential(username, pw)
                            // নিবন্ধনের পরপরই cloud sync (মূল cloudSync):
                            // নতুন হিসাবের profile entity সার্ভারে যায়
                            runCatching {
                                SyncManager.uploadProfile(token,
                                    store.profileJson(store.load()))
                            }
                        }
                        store.saveRecovery(question, answer, code)
                        store.snapshotCurrent(username)
                        store.clearSession()
                        onCreated(username, code)
                    } catch (e: Exception) {
                        err = "অ্যাকাউন্ট তৈরি হয়নি: ${e.message}"
                    } finally { busy = false }
                }
            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "হিসাব তৈরি হচ্ছে…" else "অ্যাকাউন্ট খুলুন")
            }
        }
        item {
            Text("* চিহ্নিত সব তথ্য আবশ্যক।", color = TextMuted, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ColumnScope.RecoverForm(store: ProfileStore, onBackToLogin: () -> Unit,
                        onDone: (String) -> Unit) {
    var step by remember { mutableStateOf(1) }
    // একধাপ পিছনে: পুনরুদ্ধারের পরের ধাপ থেকে আগের ধাপে
    BackHandler(enabled = step > 1) { step -= 1 }
    var codeNo by remember { mutableStateOf("") }
    var answerInput by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var newPw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // সার্ভার-পুনরুদ্ধার: ইমেইল/ইউজারনেম + প্রশ্ন (নতুন ফোনেও চলবে);
    // না মিললে ফোনে থাকা হিসাবের স্থানীয় পদ্ধতি আগের মতোই।
    var serverId by remember { mutableStateOf("") }
    var serverQuestion by remember { mutableStateOf("") }
    var newCode by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (step) {
            1 -> {
                item { Field("ইমেইল / ইউজারনেম", codeNo, { codeNo = it },
                    KeyboardType.Email, placeholder = "ইমেইল ঠিকানা লিখুন") }
                if (err.isNotEmpty()) item { Text(err, color = Color(0xFFFF8A8A)) }
                item {
                    Button(onClick = {
                        val id = codeNo.trim().lowercase()
                        busy = true; err = ""
                        scope.launch {
                            var question = ""
                            try {
                                val res = withContext(Dispatchers.IO) {
                                    ApiClient.recoveryQuestion(id) }
                                question = res.optString("question")
                                    .takeIf { it.isNotEmpty() && it != "null" } ?: ""
                            } catch (e: Exception) { question = "" }
                            busy = false
                            if (question.isNotEmpty()) {
                                serverId = id; serverQuestion = question; step = 2
                            } else {
                                val profile = store.load()
                                val local = profile.employeeCode == codeNo.trim() ||
                                    profile.email.lowercase() == id ||
                                    profile.username.lowercase() == id
                                err = when {
                                    !local ->
                                        "এই ইমেইল/কোড নম্বরে কোনো হিসাব পাওয়া যায়নি"
                                    store.recoveryQuestion == null ->
                                        "এই হিসাবে পুনরুদ্ধার প্রশ্ন নেই। লগইন করে পাসওয়ার্ড বদলান, অথবা Admin-এর সঙ্গে যোগাযোগ করুন।"
                                    else -> ""
                                }
                                if (err.isEmpty()) { serverId = ""; step = 2 }
                            }
                        }
                    }, enabled = !busy && codeNo.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()) { Text("পরবর্তী") }
                }
                item {
                    TextButton(onBackToLogin, Modifier.fillMaxWidth()) {
                        Text("← লগইনে ফিরুন")
                    }
                }
            }
            2 -> {
                item {
                    AcctCard {
                        Text("আপনার পুনরুদ্ধার প্রশ্ন", color = TextMuted, fontSize = 13.sp)
                        Text(serverQuestion.ifEmpty { store.recoveryQuestion ?: "" },
                            color = TextMain, fontWeight = FontWeight.Bold)
                    }
                }
                item { Field("উত্তর বা পুনরুদ্ধার কোড", answerInput,
                    { answerInput = it }, placeholder = "উত্তর বা কোড লিখুন") }
                if (err.isNotEmpty()) item { Text(err, color = Color(0xFFFF8A8A)) }
                item {
                    Button(onClick = {
                        if (answerInput.isBlank()) {
                            err = "উত্তর বা পুনরুদ্ধার কোড লিখুন"; return@Button
                        }
                        if (serverId.isNotEmpty()) {
                            // সার্ভারে উত্তর যাচাই নতুন পাসওয়ার্ডের সঙ্গেই হয়।
                            err = ""; step = 3; return@Button
                        }
                        val left = store.recoveryLockMinutesLeft()
                        if (left > 0) {
                            err = "অনেকবার ভুল হয়েছে। ${acctBn(left)} মিনিট পরে আবার চেষ্টা করুন"
                            return@Button
                        }
                        if (store.verifyRecovery(answerInput)) {
                            store.recoveryResetLock(); err = ""; step = 3
                        } else {
                            err = if (store.recoveryFailedAttempt())
                                "৫ বার ভুল হয়েছে। ১০ মিনিট অপেক্ষা করুন"
                            else "উত্তর বা পুনরুদ্ধার কোড মিলছে না"
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("যাচাই করুন") }
                }
                item {
                    TextButton(onClick = { step = 1; err = "" },
                        Modifier.fillMaxWidth()) { Text("← ফিরে যান") }
                }
            }
            4 -> {
                item {
                    AcctCard {
                        Text("পাসওয়ার্ড বদলানো হয়েছে ✓", color = TextMuted,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center)
                        Text("নতুন পুনরুদ্ধার কোড (এখানে একবারই দেখানো হবে)",
                            color = TextMuted, modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center)
                        Text(newCode, color = Mint, fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center)
                        Text("আগের কোড আর চলবে না। এটি কাগজে লিখে নিরাপদ জায়গায় রাখুন।",
                            color = TextMuted, fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center)
                    }
                }
                item {
                    Button(onClick = { onDone(serverId) },
                        modifier = Modifier.fillMaxWidth()) {
                        Text("লগইন পেজে যান")
                    }
                }
            }
            else -> {
                item {
                    AcctCard {
                        Text("আপনার ইমেইল / ইউজারনেম", color = TextMuted, fontSize = 13.sp)
                        Text(serverId.ifEmpty { store.load().username },
                            color = TextMain, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold)
                    }
                }
                item { Field("নতুন পাসওয়ার্ড (কমপক্ষে ৮ অক্ষর)", newPw,
                    { newPw = it }, password = true) }
                item { Field("নতুন পাসওয়ার্ড আবার", newPw2,
                    { newPw2 = it }, password = true) }
                if (err.isNotEmpty()) item { Text(err, color = Color(0xFFFF8A8A)) }
                item {
                    Button(onClick = {
                        err = when {
                            newPw.length < 8 -> "পাসওয়ার্ড কমপক্ষে ৮ অক্ষর হতে হবে"
                            newPw != newPw2 -> "পাসওয়ার্ড দুবার মেলেনি"
                            else -> ""
                        }
                        if (err.isNotEmpty()) return@Button
                        busy = true
                        scope.launch {
                            try {
                                if (serverId.isNotEmpty()) {
                                    val res = withContext(Dispatchers.IO) {
                                        ApiClient.recover(serverId, answerInput, newPw) }
                                    val u = res.optJSONObject("user") ?: JSONObject()
                                    val canonical = u.optString("username")
                                        .ifEmpty { u.optString("email", serverId) }
                                    withContext(Dispatchers.IO) {
                                        store.saveOfflineCredential(canonical, newPw) }
                                    newCode = res.optString("recoveryCode")
                                    serverId = canonical
                                    if (newCode.isNotEmpty()) step = 4
                                    else onDone(canonical)
                                } else {
                                    val username = store.load().username
                                    withContext(Dispatchers.IO) {
                                        store.saveOfflineCredential(username, newPw) }
                                    onDone(username)
                                }
                            } catch (e: Exception) {
                                err = e.message ?: "পুনরুদ্ধার হয়নি"
                            } finally { busy = false }
                        }
                    }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth()) { Text("পাসওয়ার্ড বদলান") }
                }
            }
        }
    }
}

/** প্রোফাইল: মূল profileView হুবহু — hero, অফিস আইডি কার্ড, ১৭ ক্ষেত্র, বেতন কাঠামো ১০ ক্ষেত্র */
@Composable
fun ProfileScreen(store: ProfileStore, onSaved: (Profile) -> Unit, onBack: () -> Unit) {
    val init = remember { store.load() }
    val context = LocalContext.current
    var name by remember { mutableStateOf(init.name) }
    var ename by remember { mutableStateOf(init.ename) }
    var email by remember { mutableStateOf(init.email) }
    var empId by remember { mutableStateOf(init.employeeCode) }
    var desig by remember { mutableStateOf(init.desig) }
    var company by remember { mutableStateOf(init.company) }
    var dept by remember { mutableStateOf(init.dept) }
    var grade by remember { mutableStateOf(init.grade.toString()) }
    var doj by remember { mutableStateOf(init.doj) }
    var days by remember { mutableStateOf(init.days) }
    var present by remember { mutableStateOf(init.present) }
    var div by remember { mutableStateOf(init.div) }
    var sec by remember { mutableStateOf(init.sec) }
    var sub by remember { mutableStateOf(init.sub) }
    var unit by remember { mutableStateOf(init.unit) }
    var floor by remember { mutableStateOf(init.floor) }
    var line by remember { mutableStateOf(init.line) }
    fun numText(v: Double) = if (v == 0.0) "0" else
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
    var basic by remember { mutableStateOf(numText(init.basic)) }
    var house by remember { mutableStateOf(numText(init.house)) }
    var medical by remember { mutableStateOf(numText(init.medical)) }
    var travel by remember { mutableStateOf(numText(init.travel)) }
    var food by remember { mutableStateOf(numText(init.food)) }
    var adj by remember { mutableStateOf(numText(init.adj)) }
    var attB by remember { mutableStateOf(numText(init.attB)) }
    var shiftB by remember { mutableStateOf(numText(init.shiftB)) }
    var busDed by remember { mutableStateOf(numText(init.busDed)) }
    var fundDed by remember { mutableStateOf(numText(init.fundDed)) }
    var arrears by remember { mutableStateOf(numText(init.arrears)) }
    var relativeDed by remember { mutableStateOf(numText(init.relativeDed)) }
    var loan by remember { mutableStateOf(numText(init.loan)) }
    var qs by remember { mutableStateOf(numText(init.qs)) }
    var qsDed by remember { mutableStateOf(numText(init.qsDed)) }
    var advance by remember { mutableStateOf(numText(init.advance)) }
    var incomeTax by remember { mutableStateOf(numText(init.incomeTax)) }
    var stamp by remember { mutableStateOf(numText(init.stamp)) }
    var unpaidDed by remember { mutableStateOf(numText(init.unpaidDed)) }
    var maternityAdjustment by remember {
        mutableStateOf(numText(init.maternityAdjustment)) }
    var photoUri by remember { mutableStateOf(store.photoUri) }
    var idCardUri by remember { mutableStateOf(store.idCardUri) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // মূল অ্যাপের মতো data URL সংরক্ষণ: content URI অন্য ডিভাইসে
    // চলবে না, data URL sync/backup-এ যায় ও download-এ ফিরে আসে।
    fun persistUri(uri: Uri, maxDim: Int): String {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) { }
        return com.ronykhan.smart.salary.data.MediaDataUrl
            .fromUri(context, uri.toString(), maxDim) ?: uri.toString()
    }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val value = withContext(Dispatchers.IO) { persistUri(uri, 512) }
            photoUri = value; store.photoUri = value
            store.syncPending = true
        }
    }
    val idCardPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val value = withContext(Dispatchers.IO) { persistUri(uri, 1024) }
            idCardUri = value; store.idCardUri = value
            store.syncPending = true
        }
    }

    AcctShell("প্রোফাইল", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AcctCard {
                    Column(Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (photoUri.isNotEmpty())
                            UriImage(photoUri, Modifier.size(88.dp), circle = true)
                        else Text("👤", fontSize = 44.sp)
                        Text(name.ifEmpty { ename }.ifEmpty { "আমার প্রোফাইল" },
                            color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("${desig.ifEmpty { "ব্যক্তিগত ও চাকরির তথ্য" }} · প্রোফাইল",
                            color = TextMuted, fontSize = 13.sp)
                        val tenure = try {
                            val start = LocalDate.parse(doj.trim())
                            val p = Period.between(start, LocalDate.now())
                            "আমার চাকরির বয়স: ${acctBn(p.years)} বছর ${acctBn(p.months)} মাস ${acctBn(p.days)} দিন"
                        } catch (e: Exception) { "" }
                        if (tenure.isNotEmpty())
                            Text(tenure, color = Mint, fontSize = 13.sp)
                        TextButton(onClick = { photoPicker.launch("image/*") }) {
                            Text("📷 প্রোফাইল ছবি পরিবর্তন")
                        }
                    }
                }
            }
            item {
                AcctCard {
                    AcctTitle("অফিস আইডি কার্ড")
                    if (idCardUri.isNotEmpty())
                        UriImage(idCardUri, Modifier.fillMaxWidth().height(200.dp)
                            .clip(RoundedCornerShape(14.dp)))
                    else AcctMuted("এখনও আইডি কার্ডের ছবি যোগ করা হয়নি।")
                    Text("ছবি যোগ / পরিবর্তন", color = TextMuted, fontSize = 13.sp)
                    OutlinedButton(onClick = { idCardPicker.launch("image/*") },
                        modifier = Modifier.fillMaxWidth()) { Text("ছবি নির্বাচন করুন") }
                }
            }
            item {
                AcctCard {
                    AcctTitle("ব্যক্তিগত ও চাকরির তথ্য")
                    Field("নাম", name, { name = it })
                    Field("ইংরেজি নাম", ename, { ename = it })
                    Field("ব্যক্তিগত ইমেইল (Google Drive)", email, { email = it },
                        KeyboardType.Email)
                    Field("কর্মী আইডি", empId, { empId = it })
                    Field("পদবি", desig, { desig = it })
                    Field("কোম্পানি", company, { company = it })
                    Field("বিভাগ", dept, { dept = it })
                    Field("গ্রেড", grade, { grade = it }, KeyboardType.Number)
                    DateField("যোগদানের তারিখ", doj, { doj = it })
                    Field("মাসিক কার্যদিবস", days, { days = it }, KeyboardType.Number)
                    Field("উপস্থিতি", present, { present = it }, KeyboardType.Number)
                    Field("ডিভিশন", div, { div = it })
                    Field("সেকশন", sec, { sec = it })
                    Field("সাব-সেকশন", sub, { sub = it })
                    Field("ইউনিট", unit, { unit = it })
                    Field("ফ্লোর", floor, { floor = it })
                    Field("লাইন", line, { line = it })
                    Spacer(Modifier.height(6.dp))
                    AcctTitle("বেতন কাঠামো")
                    Field("মূল বেতন", basic, { basic = it }, KeyboardType.Decimal)
                    Field("বাড়ি ভাড়া", house, { house = it }, KeyboardType.Decimal)
                    Field("চিকিৎসা", medical, { medical = it }, KeyboardType.Decimal)
                    Field("যাতায়াত", travel, { travel = it }, KeyboardType.Decimal)
                    Field("খাদ্য", food, { food = it }, KeyboardType.Decimal)
                    Field("সমন্বয়", adj, { adj = it }, KeyboardType.Decimal)
                    Field("হাজিরা বোনাস", attB, { attB = it }, KeyboardType.Decimal)
                    Field("শিফট ভাতা", shiftB, { shiftB = it }, KeyboardType.Decimal)
                    Field("বাস ভাড়া কর্তন", busDed, { busDed = it }, KeyboardType.Decimal)
                    Field("ভবিষ্যৎ তহবিল কর্তন", fundDed, { fundDed = it },
                        KeyboardType.Decimal)
                    Spacer(Modifier.height(6.dp))
                    AcctTitle("বকেয়া ও কর্তন")
                    AcctMuted("মাস শেষের স্বয়ংক্রিয় হিসাব (auto-finalize) ও " +
                        "পে স্লিপে এই মানগুলো ব্যবহৃত হয়।")
                    Field("বকেয়া (৳)", arrears, { arrears = it },
                        KeyboardType.Decimal)
                    Field("স্বজন কর্তন (৳)", relativeDed, { relativeDed = it },
                        KeyboardType.Decimal)
                    Field("অগ্রিম ঋণ (৳)", loan, { loan = it },
                        KeyboardType.Decimal)
                    Field("কিউ এস", qs, { qs = it }, KeyboardType.Decimal)
                    Field("কিউ এস কর্তন (৳)", qsDed, { qsDed = it },
                        KeyboardType.Decimal)
                    Field("অগ্রিম (৳)", advance, { advance = it },
                        KeyboardType.Decimal)
                    Field("আয়কর (৳)", incomeTax, { incomeTax = it },
                        KeyboardType.Decimal)
                    Field("রেভেনিউ স্ট্যাম্প (৳)", stamp, { stamp = it },
                        KeyboardType.Decimal)
                    Field("বিনা বেতনে কর্তন (৳)", unpaidDed,
                        { unpaidDed = it }, KeyboardType.Decimal)
                    Field("মাতৃত্বকালীন সমন্বয় (৳)", maternityAdjustment,
                        { maternityAdjustment = it }, KeyboardType.Decimal)
                    fun n(v: String) = v.trim().replace(",", "")
                        .let { s -> acctBnToEn(s).toDoubleOrNull() ?: 0.0 }
                    val structure = n(basic) + n(house) + n(medical) +
                        n(travel) + n(food) + n(adj)
                    if (structure > 0)
                        Text("মাসিক মোট বেতন: ${acctTk(structure)}",
                            color = Mint, fontWeight = FontWeight.Bold)
                    if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
                    Button(onClick = {
                        val p = init.copy(
                            name = name.trim(), ename = ename.trim(),
                            email = email.trim().lowercase(), employeeCode = empId.trim(),
                            desig = desig.trim(), company = company.trim(),
                            dept = dept.trim(), grade = grade.trim().toIntOrNull() ?: init.grade,
                            doj = doj.trim(), days = days.trim(), present = present.trim(),
                            div = div.trim(), sec = sec.trim(), sub = sub.trim(),
                            unit = unit.trim(), floor = floor.trim(), line = line.trim(),
                            basic = n(basic), house = n(house), medical = n(medical),
                            travel = n(travel), food = n(food), adj = n(adj),
                            attB = n(attB), shiftB = n(shiftB),
                            busDed = n(busDed), fundDed = n(fundDed),
                            arrears = n(arrears), relativeDed = n(relativeDed),
                            loan = n(loan), qs = n(qs), qsDed = n(qsDed),
                            advance = n(advance), incomeTax = n(incomeTax),
                            stamp = n(stamp), unpaidDed = n(unpaidDed),
                            maternityAdjustment = n(maternityAdjustment),
                            monthlyTotal = if (structure > 0) structure
                                else init.monthlyTotal)
                        store.save(p); store.rememberAccount(p); onSaved(p)
                        // কাঠামোর বকেয়া/কর্তনও হালনাগাদ (auto-finalize
                        // SalaryStructureData থেকে পড়ে); বাকি কাঠামো অক্ষত
                        runCatching {
                            // প্রোফাইলের কাঠামো-ক্ষেত্র SalaryStore-এও
                            // (দ্বৈত সংরক্ষণে পুরোনো কাঠামো থাকবে না)
                            val salaryStore = SalaryStore(context)
                            val current = salaryStore.loadStructure()
                            val base = current
                                ?: SalaryStructureData.fromTotal(p.monthlyTotal)
                            salaryStore.saveStructure(base.copy(
                                basic = p.basic, house = p.house,
                                medical = p.medical, travel = p.travel,
                                food = p.food, adj = p.adj,
                                attB = p.attB, shiftB = p.shiftB,
                                festivalBonus = p.festivalBonus,
                                festivalMonths = p.festivalMonths,
                                fundDed = p.fundDed, busDed = p.busDed,
                                arrears = p.arrears,
                                relativeDed = p.relativeDed,
                                loan = p.loan, qsDed = p.qsDed,
                                advance = p.advance,
                                incomeTax = p.incomeTax,
                                stamp = p.stamp,
                                unpaidDed = p.unpaidDed,
                                maternityAdjustment = p.maternityAdjustment,
                                extraComponents =
                                    p.extraComponents.ifEmpty {
                                        base.extraComponents }))
                        }
                        val token = store.token()
                        if (token != null && p.email.contains("@")) {
                            scope.launch {
                                msg = try {
                                    withContext(Dispatchers.IO) {
                                        ApiClient.updateProfile(token, JSONObject()
                                            .put("email", p.email).put("name", p.name)
                                            .put("ename", p.ename).put("desig", p.desig)
                                            .put("employeeCode", p.employeeCode))
                                        try {
                                            SyncManager.uploadProfile(token,
                                                store.profileJson(p,
                                                    nightTiffinRulesJson(context),
                                                    SalaryStore(context)
                                                        .loadStructure()))
                                        } catch (e: Exception) { }
                                    }
                                    "প্রোফাইল সংরক্ষিত ও সার্ভারে হালনাগাদ হয়েছে"
                                } catch (e: Exception) {
                                    "ফোনে সংরক্ষিত; সার্ভারে হয়নি: ${e.message}"
                                }
                            }
                        } else msg = "প্রোফাইল ফোনে সংরক্ষিত হয়েছে"
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("প্রোফাইল সংরক্ষণ করুন")
                    }
                }
            }
        }
    }
}

/** বাংলা অঙ্কে লেখা সংখ্যাও পড়া যাবে */
fun acctBnToEn(text: String): String {
    val bn = "০১২৩৪৫৬৭৮৯"
    return text.map { c -> val i = bn.indexOf(c); if (i >= 0) '0' + i else c }
        .joinToString("")
}

/**
 * সেটিংস: মূল settingsView চূড়ান্ত ক্রম — hero, ব্যাকগ্রাউন্ড ডিজাইন,
 * Theme Studio, নিরাপত্তা (পাসওয়ার্ড পরিবর্তন), 🛡️ নিরাপত্তা,
 * শেষে দ্বিতীয় ব্যাকগ্রাউন্ড ডিজাইন। নোটিফিকেশন কেন্দ্রের কার্ডও আছে
 * (মূল হেডারের 🔔-এর বদলে এখান থেকে পৌঁছানো যায়)।
 */
@Composable
fun SettingsScreen(store: ProfileStore, onBack: () -> Unit,
                   onLogout: () -> Unit = {},
                   onDeleteAccount: (String) -> Unit = {},
                   onLoginDone: () -> Unit = {}) {
    // সেটিংসের ভিতরের nested পেজেও history stack
    var pageStack by remember { mutableStateOf(listOf("main")) }
    val page = pageStack.last()
    fun openPage(p: String) { pageStack = NavHistory.push(pageStack, p) }
    fun backPage() {
        if ((page == "login" || page == "register" ||
                page.startsWith("login:")) &&
            !store.isLoggedIn) onLogout()
        else if (pageStack.size > 1) pageStack = NavHistory.pop(pageStack)
        else onBack()
    }
    BackHandler(enabled = page != "main") { backPage() }
    when (page) {
        "themes" -> AcctShell("Theme Studio", { backPage() }) {
            ThemeStudioContent(store)
        }
        "notifications" -> NotificationCenterScreen(store) { backPage() }
        // account বদলাতে পাসওয়ার্ড লাগবে (PR #112): অন্য account-এ চাপ
        // দিলে session মুছে ওই username নিয়ে লগইন পেজ; একই account-এ
        // চাপ দিলে শুধু এই পেজ বন্ধ হয়ে সেটিংসে ফেরত।
        "accounts" -> AcctShell("একাউন্ট পরিচালনা", { backPage() }) {
            LazyColumn(Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    AccountManageContent(store,
                        onSwitch = { username ->
                            if (username == store.activeAccount) backPage()
                            else {
                                store.snapshotCurrent()
                                store.clearSession()
                                openPage("login:$username")
                            }
                        },
                        // মূল "আরেকটি হিসাব": সরাসরি register ট্যাব
                        onAddAccount = { openPage("register") },
                        onLogout = { store.clearToken(); onLogout() },
                        onDeleteAccount = onDeleteAccount)
                }
            }
        }
        else -> if (page.startsWith("login:")) {
            LoginScreen(store, onDone = {
                    pageStack = listOf("main"); onLoginDone() },
                onBack = { backPage() },
                initialUsername = page.removePrefix("login:"))
        } else if (page == "login" || page == "register") {
            LoginScreen(store, onDone = {
                    pageStack = listOf("main"); onLoginDone() },
                onBack = { backPage() },
                initialTab = if (page == "register") "register" else "login")
        } else SettingsMain(store, onOpenThemes = { openPage("themes") },
            onOpenNotifications = { openPage("notifications") },
            onBack = onBack,
            onLogout = onLogout)
    }
}

@Composable
private fun SettingsMain(store: ProfileStore, onOpenThemes: () -> Unit,
                         onOpenNotifications: () -> Unit,
                         onBack: () -> Unit,
                         onLogout: () -> Unit = {}) {
    val profile = remember { store.load() }
    var bgPattern by remember { mutableStateOf(store.backgroundPattern) }
    var bgDesign by remember { mutableStateOf(store.backgroundDesign) }
    var pwPanel by remember { mutableStateOf(false) }
    BackHandler(enabled = pwPanel) { pwPanel = false }
    var curPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var pwStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val bgNames = mapOf("emerald" to "Emerald Mosque", "gold" to "Royal Gold",
        "night" to "Night Crescent", "arch" to "Islamic Arch")
    AcctShell("সেটিংস", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AcctCard {
                    AcctTitle("⚙️ অ্যাপ সেটিংস")
                    AcctMuted("আপনার অ্যাকাউন্ট ও নিরাপত্তার প্রয়োজনীয় সেটিংস এক জায়গায়।")
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("অ্যাকাউন্ট", color = TextMain)
                        Text(profile.name.ifEmpty { profile.ename }
                            .ifEmpty { "ব্যবহারকারী" },
                            color = TextMain, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("কর্মী আইডি", color = TextMain)
                        Text(acctBn(profile.employeeCode.ifEmpty { "—" }),
                            color = TextMain, fontWeight = FontWeight.Bold)
                    }
                    AcctMuted("অ্যাপ থেকে বের হওয়ার সময় ‘হ্যাঁ’ চাপলে ১০ মিনিটের মধ্যে ফিরলে লগইন ছাড়াই প্রবেশ করা যাবে। ১০ মিনিট পার হলে আবার লগইন করতে হবে।")
                }
            }
            item {
                AcctCard {
                    AcctTitle("🕌 ব্যাকগ্রাউন্ড ডিজাইন")
                    AcctMuted("হালকা, স্থির মসজিদ-অনুপ্রাণিত নকশা। ভারী আবহাওয়া অ্যানিমেশন নেই; বর্তমান অ্যাপ থিমের রঙ অনুসরণ করে।")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bgNames.entries.take(2).forEach { (key, label) ->
                            FilterChip(selected = bgPattern == key, onClick = {
                                bgPattern = key; store.backgroundPattern = key; BackgroundState.pattern = key
                            }, label = { Text(label) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bgNames.entries.drop(2).forEach { (key, label) ->
                            FilterChip(selected = bgPattern == key, onClick = {
                                bgPattern = key; store.backgroundPattern = key; BackgroundState.pattern = key
                            }, label = { Text(label) })
                        }
                    }
                    AcctMuted("নির্বাচিত ব্যাকগ্রাউন্ড: ${bgNames[bgPattern] ?: bgNames["emerald"]}")
                }
            }
            item {
                AcctCard {
                    AcctTitle("🔔 নোটিফিকেশন")
                    AcctMuted("কোরআনের আয়াত, হাদিস ও নোটিফিকেশন অনুমতি আলাদা পেজে নিয়ন্ত্রণ করুন।")
                    Button(onClick = onOpenNotifications,
                        modifier = Modifier.fillMaxWidth()) {
                        Text("নোটিফিকেশন মেনু খুলুন")
                    }
                }
            }
            item {
                AcctCard {
                    AcctTitle("🎨 Theme Studio")
                    AcctMuted("১২টি প্রিমিয়াম রঙের থিম থেকে পছন্দ করুন। অ্যাপের গঠন ও হিসাব অপরিবর্তিত থাকবে।")
                    Button(onClick = onOpenThemes, modifier = Modifier.fillMaxWidth()) {
                        Text("থিম নির্বাচন করুন")
                    }
                }
            }
            item {
                AcctCard {
                    AcctTitle("🔐 নিরাপত্তা")
                    AcctMuted("বর্তমান পাসওয়ার্ড যাচাই করে নতুন পাসওয়ার্ড সেট করুন। কমপক্ষে ৮ অক্ষর ব্যবহার করুন।")
                    AcctMuted("এই ফোনে লগইন তথ্য সংরক্ষিত থাকতে পারে। অন্যের ফোনে ব্যবহার শেষে লগআউট করুন এবং ফোনটি সুরক্ষিত রাখুন।")
                    OutlinedButton(onClick = { pwPanel = !pwPanel },
                        modifier = Modifier.fillMaxWidth()) { Text("পাসওয়ার্ড পরিবর্তন") }
                    if (pwPanel) {
                        Field("বর্তমান পাসওয়ার্ড", curPw, { curPw = it },
                            password = true, placeholder = "বর্তমান পাসওয়ার্ড লিখুন")
                        Field("নতুন পাসওয়ার্ড", newPw, { newPw = it },
                            password = true, placeholder = "কমপক্ষে ৮ অক্ষর")
                        Field("নতুন পাসওয়ার্ড আবার লিখুন", confirmPw,
                            { confirmPw = it }, password = true,
                            placeholder = "নতুন পাসওয়ার্ড নিশ্চিত করুন")
                        Button(onClick = {
                            pwStatus = when {
                                curPw.isEmpty() || newPw.isEmpty() || confirmPw.isEmpty() ->
                                    "তিনটি ঘরই পূরণ করুন।"
                                newPw.length < 8 ||
                                    newPw.toByteArray(Charsets.UTF_8).size > 72 ->
                                    "নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষর এবং সর্বোচ্চ ৭২ বাইট হতে হবে।"
                                newPw != confirmPw -> "নতুন পাসওয়ার্ড দুটি মিলছে না।"
                                newPw == curPw ->
                                    "নতুন পাসওয়ার্ডটি বর্তমান পাসওয়ার্ড থেকে আলাদা দিন।"
                                store.token() == null ->
                                    "পাসওয়ার্ড পরিবর্তন করতে আগে লগইন করুন।"
                                else -> ""
                            }
                            if (pwStatus.isNotEmpty()) return@Button
                            val token = store.token()!!
                            scope.launch {
                                pwStatus = try {
                                    withContext(Dispatchers.IO) {
                                        val res = ApiClient.changePassword(
                                            token, curPw, newPw)
                                        // সার্ভার নতুন জোড়া দেয় (অন্য
                                        // ডিভাইসের refresh বাতিল হয়েছে)
                                        res.optString("token")
                                            .takeIf { it.isNotBlank() }
                                            ?.let { fresh ->
                                                store.saveToken(fresh,
                                                    refreshToken = res
                                                        .optString("refreshToken")
                                                        .takeIf { r ->
                                                            r.isNotBlank() })
                                            }
                                        store.saveOfflineCredential(
                                            store.load().username, newPw)
                                    }
                                    curPw = ""; newPw = ""; confirmPw = ""
                                    "পাসওয়ার্ড সফলভাবে পরিবর্তন হয়েছে। পরবর্তী লগইনে নতুন পাসওয়ার্ড ব্যবহার করুন।"
                                } catch (e: Exception) {
                                    e.message ?: "পাসওয়ার্ড পরিবর্তন করা যায়নি"
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("নতুন পাসওয়ার্ড সংরক্ষণ করুন")
                        }
                        if (pwStatus.isNotEmpty())
                            Text(pwStatus, color = Mint, fontSize = 13.sp)
                    }
                }
            }
            item {
                AcctCard {
                    AcctTitle("🛡️ নিরাপত্তা")
                    AcctMuted("নিজের অ্যাকাউন্টের পাসওয়ার্ড কাউকে দেবেন না। অ্যাপের অনুমতি ও লগইন তথ্য নিজের নিয়ন্ত্রণে রাখুন।")
                }
            }
            item {
                AcctCard {
                    AcctTitle("🕌 ব্যাকগ্রাউন্ড ডিজাইন")
                    AcctMuted("হালকা মসজিদ-অনুপ্রাণিত স্থির নকশা বেছে নিন। আবহাওয়ার ভারী অ্যানিমেশন বন্ধ।")
                    val designs = listOf(
                        Triple("emerald", "মসজিদ এমেরাল্ড",
                            listOf(Color(0xFF0B3829), Color(0xFF35D076))),
                        Triple("gold", "মসজিদ গোল্ড",
                            listOf(Color(0xFF241A08), Color(0xFF9B762C))),
                        Triple("night", "নাইট স্কাই",
                            listOf(Color(0xFF06152D), Color(0xFF1D4C83))),
                        Triple("teal", "শান্ত টিল",
                            listOf(Color(0xFF062E31), Color(0xFF13847D))),
                        Triple("violet", "ভায়োলেট আর্ক",
                            listOf(Color(0xFF211238), Color(0xFF6942A0))))
                    designs.chunked(3).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { (key, label, colors) ->
                                Column(Modifier.weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Card)
                                    .clickable {
                                        bgDesign = key; store.backgroundDesign = key; BackgroundState.design = key
                                    }.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.fillMaxWidth().height(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Brush.linearGradient(colors)))
                                    Spacer(Modifier.height(5.dp))
                                    Text(label, fontSize = 12.sp,
                                        color = if (bgDesign == key) Mint else TextMain,
                                        fontWeight = if (bgDesign == key)
                                            FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                            repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = {
                    store.clearToken(); onLogout()
                }, modifier = Modifier.fillMaxWidth()) { Text("লগআউট করুন") }
            }
        }
    }
}

/**
 * ব্যাকআপ সেন্টার: মূল backupView+backupCard হুবহু — সংখ্যা, ৪টি কাজ, নিয়ম।
 * JSON ফোনে ব্যাকআপ/Restore সত্যিই কাজ করে (v9 আকার); সার্ভার payload থাকলে
 * rec/leave-সহ পুরোটা যায়। Google Drive: AuthorizationClient দিয়ে মূল
 * drive.appdata পথ; Android OAuth client নিবন্ধিত না থাকলে Google-এর
 * ত্রুটিই সৎভাবে দেখানো হয় (ভুয়া সাফল্য নয়)।
 * records/onRestoreDays MainActivity থেকে দিলে দৈনিক রেকর্ড সরাসরি মিশবে;
 * না দিলে Restore-এর দিনগুলো pending হিসেবে সংরক্ষিত থাকে।
 */
@Composable
fun BackupScreen(store: ProfileStore, recordCount: Int,
                 onSync: (onResult: (String) -> Unit) -> Unit,
                 onLogin: () -> Unit, onBack: () -> Unit,
                 onLogout: () -> Unit = onLogin,
                 records: List<DailyRecord> = emptyList(),
                 salaryRecordCount: Int = 0, leaveRecordCount: Int = 0,
                 onRestoreDays: ((List<DailyRecord>) -> Unit)? = null,
                 namazJson: suspend () -> JSONObject? = { null },
                 onRestoreNamaz: (JSONObject) -> Unit = {}) {
    val context = LocalContext.current
    val profile = remember { store.load() }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var lastBackup by remember { mutableStateOf(store.lastBackupAt) }
    var recCount by remember { mutableStateOf(salaryRecordCount) }
    var leaveCount by remember { mutableStateOf(leaveRecordCount) }
    var serverPayload by remember { mutableStateOf<JSONObject?>(null) }
    var pendingRestore by remember { mutableStateOf<SyncManager.BackupData?>(null) }
    val scope = rememberCoroutineScope()

    fun nowBn(): String {
        val dt = java.time.LocalDateTime.now()
        return acctBn("%04d-%02d-%02d %02d:%02d".format(
            dt.year, dt.monthValue, dt.dayOfMonth, dt.hour, dt.minute))
    }
    fun markBackup() { lastBackup = nowBn(); store.lastBackupAt = lastBackup }

    LaunchedEffect(Unit) {
        val token = store.token() ?: return@LaunchedEffect
        try {
            val payload = withContext(Dispatchers.IO) {
                ApiClient.restore(token).optJSONObject("payload") }
            serverPayload = payload
            val (r, l) = SyncManager.countsFromPayload(payload)
            if (r > 0) recCount = r
            if (l > 0) leaveCount = l
        } catch (e: Exception) { /* অফলাইনে স্থানীয় সংখ্যাই দেখাবে */ }
    }

    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) { msg = "ফাইল নির্বাচন বাতিল হয়েছে"; return@rememberLauncherForActivityResult }
        scope.launch {
            msg = try {
                val json = withContext(Dispatchers.IO) {
                    var payload = serverPayload
                    val token = store.token()
                    if (payload == null && token != null) {
                        payload = try {
                            ApiClient.restore(token).optJSONObject("payload")
                        } catch (e: Exception) { null }
                    }
                    val salaryStore = SalaryStore(context)
                    SyncManager.buildBackupJson(profile.username, profile.email,
                        store.profileJson(store.load(),
                            nightTiffinRulesJson(context),
                            salaryStore.loadStructure()), records, payload,
                        salaryStore.exportMonthlyJson(), salaryStore.exportLeaveJson(),
                        localCalendarHolidays = salaryStore.exportCalendarHolidaysJson(),
                        localPhoto = store.photoUri.takeIf { it.startsWith("data:") },
                        localIdCard = store.idCardUri.takeIf { it.startsWith("data:") },
                        localFund = salaryStore.exportFundJson(),
                        localNamaz = namazJson())
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("ফাইল খোলা যায়নি")
                }
                markBackup()
                "ব্যাকআপ সফল: JSON ফাইল সংরক্ষিত হয়েছে।"
            } catch (e: Exception) {
                "ফোনে ব্যাকআপ সংরক্ষণ করা যায়নি: ${e.message}"
            }
        }
    }
    val openDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) { msg = "ফাইল নির্বাচন বাতিল হয়েছে"; return@rememberLauncherForActivityResult }
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IllegalStateException("ফাইল পড়া যায়নি")
                }
                if (text.toByteArray(Charsets.UTF_8).size > 8 * 1024 * 1024)
                    throw IllegalArgumentException(
                        "ব্যাকআপ ফাইল ৮ MB-এর বেশি। ছোট/সঠিক JSON ব্যাকআপ নির্বাচন করুন।")
                pendingRestore = SyncManager.parseBackupJson(text, profile.email)
            } catch (e: Exception) {
                msg = e.message ?: "ফাইল পড়া যায়নি"
            }
        }
    }
    // Google Drive (মূল gBackup/gRestore): অনুমতি → identity যাচাই
    // (Google ইমেইল = প্রোফাইল ইমেইল) → appDataFolder-এ একই ফাইল।
    var driveAction by remember { mutableStateOf("") } // backup|restore
    fun driveFileName() = "smart-salary-" +
        profile.employeeCode.ifBlank { profile.username } + ".json"
    suspend fun buildBackupText(googleEmail: String): String =
        withContext(Dispatchers.IO) {
            var payload = serverPayload
            val token = store.token()
            if (payload == null && token != null) {
                payload = try {
                    ApiClient.restore(token).optJSONObject("payload")
                } catch (e: Exception) { null }
            }
            val salaryStore = SalaryStore(context)
            SyncManager.buildBackupJson(profile.username, googleEmail,
                store.profileJson(store.load(), nightTiffinRulesJson(context)),
                records, payload,
                salaryStore.exportMonthlyJson(), salaryStore.exportLeaveJson(),
                localCalendarHolidays = salaryStore.exportCalendarHolidaysJson(),
                localPhoto = store.photoUri.takeIf { it.startsWith("data:") },
                localIdCard = store.idCardUri.takeIf { it.startsWith("data:") },
                localFund = salaryStore.exportFundJson(),
                localNamaz = namazJson())
        }
    fun runDrive(accessToken: String) {
        val action = driveAction
        scope.launch {
            busy = true
            msg = try {
                val email = withContext(Dispatchers.IO) {
                    DriveBackup.verifiedEmail(accessToken) }
                if (profile.email.isBlank() ||
                    email != profile.email.lowercase())
                    throw IllegalStateException(
                        "Drive ব্যাকআপ হবে প্রোফাইলের ইমেইলের যাচাইকৃত " +
                            "Google অ্যাকাউন্টে। অন্য ব্যক্তির Google " +
                            "অ্যাকাউন্ট দিয়ে ব্যাকআপ নেওয়া যাবে না।")
                if (action == "backup") {
                    val text = buildBackupText(email)
                    withContext(Dispatchers.IO) {
                        DriveBackup.upload(accessToken, driveFileName(), text) }
                    markBackup()
                    "Google Drive-এ ব্যাকআপ সম্পন্ন হয়েছে।"
                } else {
                    val text = withContext(Dispatchers.IO) {
                        DriveBackup.download(accessToken, driveFileName()) }
                        ?: throw IllegalStateException(
                            "Google Drive-এ এই অ্যাকাউন্টের কোনো ব্যাকআপ পাওয়া যায়নি।")
                    val data = SyncManager.parseBackupJson(text, profile.email)
                    if (data.googleEmail.isNotBlank() &&
                        data.googleEmail.lowercase() != profile.email.lowercase())
                        throw IllegalStateException(
                            "Drive ব্যাকআপের ইমেইল বর্তমান ব্যবহারকারীর সঙ্গে মেলেনি।")
                    pendingRestore = data
                    "Drive ব্যাকআপ পাওয়া গেছে। Restore নিশ্চিত করুন।"
                }
            } catch (e: Exception) {
                e.message ?: "Google Drive কাজ হয়নি"
            } finally { busy = false }
        }
    }
    val driveResolution = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val data = result.data
        if (data == null) {
            msg = "Google লগইন বাতিল হয়েছে।"
        } else try {
            val authResult = com.google.android.gms.auth.api.identity
                .Identity.getAuthorizationClient(
                    context as android.app.Activity)
                .getAuthorizationResultFromIntent(data)
            when (val outcome = DriveBackup.outcomeOf(authResult)) {
                is DriveBackup.AuthOutcome.Token -> runDrive(outcome.accessToken)
                is DriveBackup.AuthOutcome.Failed -> msg = outcome.message
                is DriveBackup.AuthOutcome.Resolution ->
                    msg = "Google অনুমতি সম্পন্ন হয়নি। আবার চেষ্টা করুন।"
            }
        } catch (e: Exception) {
            msg = DriveBackup.friendlyError(e)
        }
    }
    fun startDrive(action: String) {
        driveAction = action
        msg = "Google অ্যাকাউন্ট যাচাই হচ্ছে…"
        DriveBackup.authorize(context) { outcome ->
            when (outcome) {
                is DriveBackup.AuthOutcome.Token -> runDrive(outcome.accessToken)
                is DriveBackup.AuthOutcome.Failed -> msg = outcome.message
                is DriveBackup.AuthOutcome.Resolution -> try {
                    driveResolution.launch(
                        androidx.activity.result.IntentSenderRequest.Builder(
                            outcome.pendingIntent.intentSender).build())
                } catch (e: Exception) {
                    msg = DriveBackup.friendlyError(e)
                }
            }
        }
    }

    AcctShell("ব্যাকআপ সেন্টার", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AcctCard {
                    AcctTitle("ব্যাকআপ সেন্টার")
                    AcctMuted("আপনার দৈনিক ইনপুট, বেতন ইতিহাস, ছুটির হিসাব, প্রোফাইল ও প্রয়োজনীয় অ্যাপ তথ্য নিরাপদে সংরক্ষণ করুন।")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("দৈনিক ইনপুট" to acctBn(recordCount),
                            "বেতন রেকর্ড" to acctBn(recCount)).forEach { (label, value) ->
                            Card(colors = CardDefaults.cardColors(containerColor = Bg),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(label, color = TextMuted, fontSize = 12.sp)
                                    Text(value, color = TextMain, fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Card(colors = CardDefaults.cardColors(containerColor = Bg),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("ছুটির রেকর্ড", color = TextMuted, fontSize = 12.sp)
                                Text(acctBn(leaveCount), color = TextMain,
                                    fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = Bg),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("সর্বশেষ ব্যাকআপ", color = TextMuted, fontSize = 12.sp)
                                Text(lastBackup.ifEmpty { "এখনও নেওয়া হয়নি" },
                                    color = TextMain, fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item {
                AcctCard {
                    AcctTitle("ব্যাকআপ")
                    AcctMuted("সর্বশেষ ব্যাকআপ: ${lastBackup.ifEmpty { "এখনও নেওয়া হয়নি" }}")
                    AcctMuted("প্রোফাইল ইমেইল: ${profile.email.ifEmpty { "যোগ করা হয়নি" }}\n" +
                        "Drive-এ ব্যাকআপ হবে এই ইমেইলের যাচাইকৃত Google অ্যাকাউন্টে।")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { startDrive("backup") },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)) {
                            Text("☁ Google Drive Backup", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { startDrive("restore") },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)) {
                            Text("↩ Google Drive Restore", fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val stamp = java.time.LocalDateTime.now().toString()
                                .replace(":", "-").replace(".", "-")
                            createDoc.launch(
                                "salary-backup-${profile.username.ifEmpty { "user" }}-$stamp.json")
                        }, modifier = Modifier.weight(1f)) {
                            Text("📥 ফোনে ব্যাকআপ", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = {
                            openDoc.launch(arrayOf("application/json", "*/*"))
                        }, modifier = Modifier.weight(1f)) {
                            Text("📤 ফাইল থেকে Restore", fontSize = 12.sp)
                        }
                    }
                    AcctMuted("প্রথমবার Google অ্যাকাউন্ট নির্বাচন ও অনুমতি দিন। অন্য ব্যক্তির Google অ্যাকাউন্ট দিয়ে ব্যাকআপ নেওয়া যাবে না।")
                    if (!store.isLoggedIn) {
                        Button(onLogin, Modifier.fillMaxWidth()) {
                            Text("আগে লগইন করুন")
                        }
                    } else {
                        Button(onClick = {
                            busy = true; msg = "সিঙ্ক হচ্ছে…"
                            onSync { result -> msg = result; busy = false }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text("এখনই সিঙ্ক করুন")
                        }
                        AcctMuted("শেষ সিঙ্ক: ${store.lastSyncAt.ifEmpty { "কখনো নয়" }}")
                        OutlinedButton(onClick = {
                            store.clearToken(); onLogout()
                        }, Modifier.fillMaxWidth()) { Text("লগআউট") }
                    }
                    if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
                }
            }
            item {
                AcctCard {
                    AcctTitle("ব্যাকআপ ব্যবহারের নিয়ম")
                    listOf(
                        "ফোনে ব্যাকআপ নিলে JSON ফাইল ডাউনলোড হবে।",
                        "ফাইলটি Google Drive বা নিরাপদ স্থানে রাখুন।",
                        "Restore করার আগে সঠিক অ্যাকাউন্টের ব্যাকআপ নির্বাচন করুন।",
                        "Restore করলে বর্তমান সংরক্ষিত তথ্যের কিছু অংশ প্রতিস্থাপিত হতে পারে; আগে বর্তমান ডেটার আরেকটি ব্যাকআপ নিন।"
                    ).forEachIndexed { i, rule ->
                        AcctMuted("${acctBn(i + 1)}. $rule")
                    }
                }
            }
        }
    }
    pendingRestore?.let { data ->
        AlertDialog(onDismissRequest = { pendingRestore = null },
            title = { Text("Restore") },
            text = {
                Text("এই অ্যাকাউন্টের বর্তমান তথ্য ব্যাকআপের তথ্য দিয়ে আপডেট হবে। " +
                    "নিরাপত্তার জন্য আগে বর্তমান তথ্যের ব্যাকআপ রাখা আছে কি? Restore চালাবেন?\n\n" +
                    "দৈনিক ইনপুট: ${acctBn(data.days.size)} · " +
                    "বেতন রেকর্ড: ${acctBn(data.salaryRecordCount)} · " +
                    "ছুটির রেকর্ড: ${acctBn(data.leaveRecordCount)}")
            },
            confirmButton = {
                TextButton(onClick = {
                    // মূল applyBk: ব্যর্থতায় আগের তথ্যে rollback;
                    // leave/fund/calendar থাকলেই প্রতিস্থাপন।
                    val salaryStore = SalaryStore(context)
                    val beforeProfile = store.load()
                    val beforeMonthly = salaryStore.exportMonthlyJson().toString()
                    val beforeLeave = salaryStore.exportLeaveJson().toString()
                    val beforeCalendar =
                        salaryStore.exportCalendarHolidaysJson().toString()
                    val beforeFund = salaryStore.exportFundJson().toString()
                    val beforeStructure = salaryStore.loadStructure()
                    val beforePhoto = store.photoUri
                    val beforeIdCard = store.idCardUri
                    try {
                        data.profile?.let { prof ->
                            store.saveFromServerJson(prof, profile.username,
                                prof.optString("id", profile.employeeCode))
                            applyProfileStructure(context, prof,
                                data.nightTiffinRules)
                        } ?: applyNightTiffinRules(context,
                            data.nightTiffinRules)
                        salaryStore.restoreMonthlyJson(data.rawSalaryJson)
                        if (data.hasLeave)
                            salaryStore.restoreLeaveJson(data.rawLeaveJson)
                        if (data.hasCalendar)
                            salaryStore.restoreCalendarHolidaysJson(
                                data.rawCalendarJson)
                        if (data.hasFund)
                            salaryStore.restoreFundJson(data.rawFundJson)
                        data.photo?.let { store.photoUri = it }
                        data.idCard?.let { store.idCardUri = it }
                        data.namaz?.let { onRestoreNamaz(it) }
                        if (onRestoreDays != null) {
                            onRestoreDays(data.days)
                            msg = "তথ্য পুনরুদ্ধার হয়েছে।"
                        } else {
                            store.pendingRestoreDaysJson = data.rawDayJson
                            msg = "তথ্য পুনরুদ্ধার হয়েছে। দৈনিক রেকর্ড " +
                                "${acctBn(data.days.size)}টি সংরক্ষিত আছে; " +
                                "অ্যাপ আবার খুললে প্রতিস্থাপিত হবে।"
                        }
                        markBackup()
                    } catch (e: Exception) {
                        runCatching { store.save(beforeProfile) }
                        runCatching {
                            salaryStore.restoreMonthlyJson(beforeMonthly) }
                        runCatching {
                            salaryStore.restoreLeaveJson(beforeLeave) }
                        runCatching {
                            salaryStore.restoreCalendarHolidaysJson(
                                beforeCalendar) }
                        runCatching {
                            salaryStore.restoreFundJson(beforeFund) }
                        runCatching {
                            if (beforeStructure != null)
                                salaryStore.saveStructure(beforeStructure)
                            else salaryStore.resetStructure() }
                        store.photoUri = beforePhoto
                        store.idCardUri = beforeIdCard
                        msg = "পুনরুদ্ধার সম্পন্ন হয়নি। আগের তথ্য " +
                            "পুনরুদ্ধার করা হয়েছে। ${e.message ?: ""}"
                    }
                    pendingRestore = null
                }) { Text("Restore চালান") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("বাতিল") }
            })
    }
}
