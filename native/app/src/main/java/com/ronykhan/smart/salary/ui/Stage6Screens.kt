package com.ronykhan.smart.salary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.net.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * অ্যাডমিন প্যানেল: মূল admin.html-এর লগইন, Recovery, Dashboard Overview ও
 * সকল ব্যবহারকারী (খোঁজ/অবস্থা/পেজিনেশন/বন্ধ-সক্রিয়/পাসওয়ার্ড রিসেট)।
 * টোকেন শুধু মেমরিতে (মূল sessionStorage-এর মতো), মেয়াদ সার্ভারে ৩০ মিনিট।
 * বাকি পেজ (Admin ব্যবস্থাপনা, বেতন সূত্র, বেতন কাঠামো পরিচালনা,
 * Activity, নোটিফিকেশন/Push/Drive, নিজের পাসওয়ার্ড পরিবর্তন)
 * AdminExtraScreens.kt-তে মূল admin.html হুবহু endpoint-এ আছে।
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var apiCopied by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showRecovery by remember { mutableStateOf(false) }
    var adminToken by remember { mutableStateOf<String?>(null) }
    var adminName by remember { mutableStateOf("") }
    var isSuper by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf("overview") }
    // একধাপ পিছনে: admin-এর ভিতরের পেজ থেকে overview-তে, recovery বন্ধ
    BackHandler(enabled = showRecovery) { showRecovery = false }
    BackHandler(enabled = adminToken != null && page != "overview") {
        page = "overview" }
    var stats by remember { mutableStateOf<JSONObject?>(null) }
    var recent by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var users by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var totalUsers by remember { mutableStateOf(0) }
    var userPage by remember { mutableStateOf(1) }
    var totalPages by remember { mutableStateOf(1) }
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resetTarget by remember { mutableStateOf<JSONObject?>(null) }
    var adminMe by remember { mutableStateOf<JSONObject?>(null) }
    var refreshNonce by remember { mutableStateOf(0) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    fun loadOverview(token: String) {
        busy = true
        scope.launch {
            try {
                val s = withContext(Dispatchers.IO) { ApiClient.adminStats(token) }
                stats = s.optJSONObject("counts")
                val arr = s.optJSONArray("recentUsers")
                recent = if (arr == null) emptyList() else
                    (0 until minOf(arr.length(), 10)).mapNotNull { arr.optJSONObject(it) }
                msg = ""
            } catch (e: Exception) {
                msg = "তথ্য আনা যায়নি: ${e.message}"
                if (e.message?.contains("403") == true) adminToken = null
            }
            busy = false
        }
    }
    fun loadUsers(token: String, p: Int = userPage) {
        busy = true
        scope.launch {
            try {
                val u = withContext(Dispatchers.IO) {
                    ApiClient.adminUsers(token, page = p, q = query.trim(),
                        status = statusFilter) }
                val arr = u.optJSONArray("users")
                users = if (arr == null) emptyList() else
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                totalUsers = u.optInt("total")
                userPage = u.optInt("page", p)
                totalPages = u.optInt("totalPages", 1)
                msg = ""
            } catch (e: Exception) {
                msg = "তথ্য আনা যায়নি: ${e.message}"
            }
            busy = false
        }
    }

    fun loadSecurity(token: String) {
        busy = true
        scope.launch {
            try {
                val me = withContext(Dispatchers.IO) { ApiClient.adminMe(token) }
                adminMe = me.optJSONObject("admin") ?: me
                msg = ""
            } catch (e: Exception) {
                msg = "সেশন তথ্য আনা যায়নি: ${e.message}"
                if (e.message?.contains("403") == true) adminToken = null
            }
            busy = false
        }
    }

    AcctShell("অ্যাডমিন প্যানেল", onBack) {
        if (adminToken == null) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    AcctCard {
                        Text("SMART SALARY", color = Mint, fontSize = 22.sp,
                            fontWeight = FontWeight.Bold)
                        AcctMuted("SECURE ADMINISTRATION PORTAL")
                        Text("● SECURE", color = Mint, fontSize = 12.sp)
                        Text("নিরাপদ প্রশাসনিক প্রবেশ", color = TextMuted, fontSize = 12.sp)
                        AcctTitle("Admin Login")
                        AcctMuted("অনুমোদিত প্রশাসক পরিচয় দিয়ে প্রবেশ করুন")
                        Field("Admin Username", username, { username = it },
                            placeholder = "Admin username")
                        Field("Password", password, { password = it },
                            password = true, placeholder = "Password")
                        Button(onClick = {
                            busy = true; msg = ""
                            scope.launch {
                                try {
                                    val res = withContext(Dispatchers.IO) {
                                        ApiClient.adminLogin(
                                            username.trim().lowercase(), password) }
                                    password = ""
                                    adminToken = res.optString("token").ifEmpty { null }
                                    val admin = res.optJSONObject("admin")
                                    adminName = admin?.optString("username") ?: ""
                                    isSuper = admin?.optBoolean("isSuperadmin") == true
                                    page = "overview"
                                    adminToken?.let { loadOverview(it) }
                                        ?: run { msg = "লগইন হয়নি"; busy = false }
                                } catch (e: Exception) {
                                    msg = e.message ?: "লগইন হয়নি"; busy = false
                                }
                            }
                        }, enabled = !busy && username.isNotBlank() && password.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (busy) "যাচাই হচ্ছে…" else "নিরাপদে প্রবেশ করুন")
                        }
                        OutlinedButton(onClick = { showRecovery = !showRecovery },
                            modifier = Modifier.fillMaxWidth()) {
                            Text("Admin Account Recovery")
                        }
                        if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
                        Row(verticalAlignment =
                            androidx.compose.ui.Alignment.CenterVertically) {
                            AcctMuted("API SERVER  " +
                                "https://smart-salary-app.onrender.com")
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(
                                    "https://smart-salary-app.onrender.com"))
                                apiCopied = true
                            }) { Text(if (apiCopied) "কপি হয়েছে" else "কপি") }
                        }
                        AcctMuted("সেশন নিরাপত্তার জন্য লগইন ৩০ মিনিট পর শেষ হবে।")
                    }
                }
                if (showRecovery) item {
                    AdminRecoveryCard(onBackToLogin = { showRecovery = false })
                }
            }
        } else {
            val token = adminToken!!
            // মূল admin.html: বাম drawer + ☰ (উপরে horizontal মেনু নয়)
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = Bg) {
                        Column(
                            Modifier.fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment =
                                androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(46.dp)
                                    .background(Brush.linearGradient(
                                        listOf(Mint2, Mint)),
                                        RoundedCornerShape(15.dp)),
                                    contentAlignment =
                                        androidx.compose.ui.Alignment.Center) {
                                    Text("S", color = Color(0xFF072313),
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold)
                                }
                                Column {
                                    Text("SMART SALARY", color = TextMain,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold)
                                    Text("ADMIN CONTROL", color = TextMuted,
                                        fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment =
                                androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp)) {
                                Text("✦", color = Mint)
                                Column(Modifier.weight(1f)) {
                                    Text("ডাইনামিক মেনু", color = TextMain,
                                        fontWeight = FontWeight.Bold)
                                    Text("CONTROL CENTER", color = TextMuted,
                                        fontSize = 11.sp)
                                }
                                Text("● LIVE", color = Mint, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                            val openPage: (String) -> Unit = { key ->
                                page = key
                                when (key) {
                                    "overview" -> loadOverview(token)
                                    "users" -> loadUsers(token, 1)
                                    "security" -> loadSecurity(token)
                                }
                                scope.launch { drawerState.close() }
                            }
                            NavigationDrawerItem(
                                label = { Text("◈ ড্যাশবোর্ড", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "overview",
                                onClick = { openPage("overview") },
                                modifier = Modifier.semantics {
                                    contentDescription = "◈ ড্যাশবোর্ড"
                                }
                            )
                            Text("01  ব্যবহারকারী ব্যবস্থাপনা", color = TextMuted, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                            NavigationDrawerItem(
                                label = { Text("সকল ব্যবহারকারী", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "users",
                                onClick = { openPage("users") },
                                modifier = Modifier.semantics {
                                    contentDescription = "সকল ব্যবহারকারী"
                                }
                            )
                            if (isSuper) {
                                Text("02  Admin ব্যবস্থাপনা", color = TextMuted, fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                                NavigationDrawerItem(
                                    label = { Text("Admin তালিকা ও নতুন Admin", maxLines = 1,
                                        overflow = TextOverflow.Ellipsis) },
                                    selected = page == "admins",
                                    onClick = { openPage("admins") },
                                    modifier = Modifier.semantics {
                                        contentDescription = "Admin তালিকা ও নতুন Admin"
                                    }
                                )
                            }
                            Text("03  বেতন ব্যবস্থাপনা", color = TextMuted, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                            NavigationDrawerItem(
                                label = { Text("বেতন সূত্র সেটিংস", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "salaryformula",
                                onClick = { openPage("salaryformula") },
                                modifier = Modifier.semantics {
                                    contentDescription = "বেতন সূত্র সেটিংস"
                                }
                            )
                            NavigationDrawerItem(
                                label = { Text("বেতন কাঠামো পরিচালনা", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "signupallowances",
                                onClick = { openPage("signupallowances") },
                                modifier = Modifier.semantics {
                                    contentDescription = "বেতন কাঠামো পরিচালনা"
                                }
                            )
                            Text("04  নিরাপত্তা ও সেটিংস", color = TextMuted, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                            NavigationDrawerItem(
                                label = { Text("Password ও সেশন", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "security",
                                onClick = { openPage("security") },
                                modifier = Modifier.semantics {
                                    contentDescription = "Password ও সেশন"
                                }
                            )
                            NavigationDrawerItem(
                                label = { Text("◷ Admin Activity / Audit", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "activity",
                                onClick = { openPage("activity") },
                                modifier = Modifier.semantics {
                                    contentDescription = "◷ Admin Activity / Audit"
                                }
                            )
                            NavigationDrawerItem(
                                label = { Text("♧ নোটিফিকেশন পরীক্ষা", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis) },
                                selected = page == "notifications",
                                onClick = { openPage("notifications") },
                                modifier = Modifier.semantics {
                                    contentDescription = "♧ নোটিফিকেশন পরীক্ষা"
                                }
                            )
                            Spacer(Modifier.height(12.dp))
                            AcctMuted("আপনার প্রশাসনিক নিয়ন্ত্রণ এক জায়গায়")
                            Spacer(Modifier.height(24.dp))
                            OutlinedButton(onClick = {
                                scope.launch { drawerState.close() }
                                adminToken = null; stats = null
                                users = emptyList(); recent = emptyList()
                                adminMe = null; msg = ""
                            }, Modifier.fillMaxWidth()) {
                                Text("Logout ↗")
                            }
                        }
                    }
                }
            ) {
            Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.size(48.dp)
                    .background(Brush.linearGradient(
                        listOf(Color(0xFF8DECB5), Color(0xFF50DC8A))),
                        RoundedCornerShape(14.dp))
                    .clickable { scope.launch { drawerState.open() } }
                    .semantics { contentDescription = "মেনু খুলুন" },
                    contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text("☰", color = Color(0xFF0A2C18), fontSize = 25.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(when (page) {
                        "users" -> "ব্যবহারকারী ব্যবস্থাপনা"
                        "admins" -> "Admin ব্যবস্থাপনা"
                        "salaryformula" -> "বেতন সূত্র সেটিংস"
                        "signupallowances" -> "বেতন কাঠামো পরিচালনা"
                        "security" -> "নিরাপত্তা ও সেশন"
                        "activity" -> "Admin Activity / Audit"
                        "notifications" -> "নোটিফিকেশন পরীক্ষা"
                        else -> "Dashboard Overview"
                    },
                        color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("নিরাপদ Admin সেশন · $adminName", color = TextMuted,
                        fontSize = 12.sp)
                }
                OutlinedButton(onClick = {
                    when (page) {
                        "users" -> loadUsers(token)
                        "security" -> loadSecurity(token)
                        "overview" -> loadOverview(token)
                        else -> refreshNonce++ // পেজ নতুন করে লোড হয়
                    }
                }, enabled = !busy) { Text("↻ Refresh") }
            }
            Spacer(Modifier.height(8.dp))
            if (msg.isNotEmpty()) {
                Text(msg, color = Mint, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
            }
            if (page == "overview") {
                LazyColumn(Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        val c = stats
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("মোট ব্যবহারকারী" to (c?.optInt("total") ?: 0),
                                "সক্রিয় অ্যাকাউন্ট" to (c?.optInt("active") ?: 0))
                                .forEach { (label, value) ->
                                    Card(colors = CardDefaults.cardColors(
                                        containerColor = Card),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(label, color = TextMuted, fontSize = 12.sp)
                                            Text(if (c == null) "—" else acctBn(value),
                                                color = TextMain, fontSize = 24.sp,
                                                fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("নিষ্ক্রিয় অ্যাকাউন্ট" to (c?.optInt("disabled") ?: 0),
                                "এই মাসে নতুন" to (c?.optInt("this_month") ?: 0))
                                .forEach { (label, value) ->
                                    Card(colors = CardDefaults.cardColors(
                                        containerColor = Card),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(label, color = TextMuted, fontSize = 12.sp)
                                            Text(if (c == null) "—" else acctBn(value),
                                                color = TextMain, fontSize = 24.sp,
                                                fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                        }
                    }
                    item {
                        AcctCard {
                            AcctTitle("প্রশাসনিক শর্টকাট")
                            AcctMuted("SMART CONTROL CENTER")
                            val shortcuts = listOf(
                                Triple("♙ ব্যবহারকারী", "অ্যাকাউন্ট ও তালিকা", "users")) +
                                (if (isSuper) listOf(Triple("♛ Admin ব্যবস্থাপনা",
                                    "নতুন Admin ও নিয়ন্ত্রণ", "admins"))
                                else emptyList()) + listOf(
                                Triple("৳ বেতন সূত্র", "গ্রেড ও হিসাবের নিয়ম", "salaryformula"),
                                Triple("৳ বেতন কাঠামো পরিচালনা", "মূল মজুরি ও নির্ধারিত ভাতা", "signupallowances"),
                                Triple("◇ নিরাপত্তা", "Password ও সেশন", "security"),
                                Triple("◷ Admin Activity", "কার্যক্রমের ইতিহাস", "activity"),
                                Triple("♧ নোটিফিকেশন", "Push পরীক্ষা", "notifications"))
                            AdaptiveGrid(spacing = 8.dp) { shortcutColumns ->
                            shortcuts.chunked(shortcutColumns).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { (title, sub, key) ->
                                        Card(colors = CardDefaults.cardColors(
                                            containerColor = Bg),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f)
                                                .semantics {
                                                    contentDescription = title
                                                }
                                                .clickable {
                                                page = key
                                                when (key) {
                                                    "users" -> loadUsers(token, 1)
                                                    "security" -> loadSecurity(token)
                                                }
                                            }) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(title, color = TextMain,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp)
                                                Text(sub, color = TextMuted, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                    repeat(shortcutColumns - pair.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                            }
                            if (isSuper) AcctMuted("Super Admin হিসেবে লগইন করা আছে।")
                        }
                    }
                    item {
                        AcctCard {
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                AcctTitle("সাম্প্রতিক ব্যবহারকারী")
                                TextButton(onClick = {
                                    page = "users"; loadUsers(token, 1)
                                }) { Text("সব ব্যবহারকারী দেখুন") }
                            }
                            if (recent.isEmpty()) AcctMuted("তথ্য লোড হচ্ছে…")
                            recent.forEach { u -> AdminUserRow(u) }
                        }
                    }
                }
            } else if (page == "users") {
                LazyColumn(Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        AcctCard {
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween) {
                                AcctTitle("ব্যবহারকারী ব্যবস্থাপনা — রিভিউ ভিডিও")
                                Text("১৫ সেকেন্ড", color = Mint,
                                    fontSize = 12.sp)
                            }
                            AcctMuted("সার্চ, ব্যবহারকারীর অবস্থা ও " +
                                "অ্যাকাউন্ট নিয়ন্ত্রণের সংক্ষিপ্ত ভিজ্যুয়াল গাইড।")
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(
                                        Intent.ACTION_VIEW, Uri.parse(
                                            "https://app.heygen.com/videos/" +
                                                "9f84cb19c528478bb374cbc89ec1d5c5")))
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text("▶ রিভিউ ভিডিও দেখুন")
                            }
                        }
                    }
                    item {
                        AcctCard {
                            AcctTitle("ব্যবহারকারী ব্যবস্থাপনা")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) {
                                    Field("খুঁজুন (নাম/কোড/ইমেইল)", query, { query = it })
                                }
                                Button(onClick = { loadUsers(token, 1) },
                                    enabled = !busy) { Text("খুঁজুন") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("all" to "সব অবস্থা", "active" to "সক্রিয়",
                                    "disabled" to "নিষ্ক্রিয়").forEach { (key, label) ->
                                    FilterChip(selected = statusFilter == key,
                                        onClick = {
                                            statusFilter = key; loadUsers(token, 1)
                                        }, label = { Text(label) })
                                }
                            }
                            AcctMuted("মোট ব্যবহারকারী: ${acctBn(totalUsers)} · " +
                                "পৃষ্ঠা ${acctBn(userPage)} / ${acctBn(totalPages)}")
                        }
                    }
                    items(users, key = {
                        it.optString("id").ifEmpty { it.optString("username") }
                    }) { u ->
                        Card(colors = CardDefaults.cardColors(containerColor = Card),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AdminUserRow(u)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val active = u.optBoolean("is_active")
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            msg = try {
                                                withContext(Dispatchers.IO) {
                                                    ApiClient.adminUserStatus(token,
                                                        u.optString("id"), !active) }
                                                loadUsers(token)
                                                if (active) "অ্যাকাউন্ট বন্ধ করা হয়েছে"
                                                else "অ্যাকাউন্ট সক্রিয় করা হয়েছে"
                                            } catch (e: Exception) {
                                                "হয়নি: ${e.message}"
                                            }
                                        }
                                    }, enabled = !busy) {
                                        Text(if (active) "বন্ধ" else "সক্রিয়")
                                    }
                                    OutlinedButton(onClick = { resetTarget = u },
                                        enabled = !busy) { Text("পাসওয়ার্ড রিসেট") }
                                }
                            }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            OutlinedButton(onClick = { loadUsers(token, userPage - 1) },
                                enabled = !busy && userPage > 1) { Text("← আগের") }
                            OutlinedButton(onClick = { loadUsers(token, userPage + 1) },
                                enabled = !busy && userPage < totalPages) {
                                Text("পরের →")
                            }
                        }
                    }
                }
            } else if (page == "admins" && isSuper) {
                key(refreshNonce) { AdminAdminsPage(token, Modifier.weight(1f)) }
            } else if (page == "salaryformula") {
                key(refreshNonce) { AdminSalaryFormulaPage(token, Modifier.weight(1f)) }
            } else if (page == "signupallowances") {
                key(refreshNonce) { AdminSignupAllowancesPage(token, Modifier.weight(1f)) }
            } else if (page == "activity") {
                key(refreshNonce) { AdminActivityPage(token, Modifier.weight(1f)) }
            } else if (page == "notifications") {
                key(refreshNonce) { AdminNotificationsPage(token, isSuper, Modifier.weight(1f)) }
            } else {
                // নিরাপত্তা ও সেশন: ApiClient.adminMe (GET /api/admin/me)
                LazyColumn(Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        AcctCard {
                            AcctTitle("নিরাপত্তা ও সেশন")
                            val me = adminMe
                            if (me == null) {
                                AcctMuted(if (busy) "সেশন তথ্য লোড হচ্ছে…"
                                    else "সেশন তথ্য পাওয়া যায়নি। Refresh চাপুন।")
                            } else {
                                val name = me.optString("username")
                                    .ifEmpty { adminName }
                                Text("Admin: $name", color = TextMain,
                                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                AcctMuted(if (me.optBoolean("isSuperadmin") || isSuper)
                                    "ভূমিকা: Super Admin" else "ভূমিকা: Admin")
                                val email = me.optString("email")
                                if (email.isNotEmpty() && email != "null")
                                    AcctMuted("ইমেইল: $email")
                            }
                            AcctMuted("সেশন টোকেন শুধু এই অ্যাপের মেমরিতে থাকে; " +
                                "সার্ভারে মেয়াদ ৩০ মিনিট। অ্যাপ বন্ধ করলে আবার " +
                                "লগইন করতে হবে।")
                            AcctMuted("API SERVER  https://smart-salary-app.onrender.com")
                        }
                    }
                    item {
                        AdminChangePasswordCard(token) {
                            adminToken = null; stats = null
                            users = emptyList(); recent = emptyList()
                            adminMe = null
                            msg = "পাসওয়ার্ড পরিবর্তন হয়েছে। নতুন পাসওয়ার্ড " +
                                "দিয়ে আবার লগইন করুন।"
                        }
                    }
                    item {
                        AcctCard {
                            AcctTitle("সেশন নিরাপত্তা")
                            AcctMuted("এই ডিভাইস থেকে বের হলে Admin token " +
                                "মুছে যাবে। অন্য ডিভাইসের সেশন স্বয়ংক্রিয়ভাবে " +
                                "বাতিল হবে না; Token-এর মেয়াদ ৩০ মিনিট।")
                        }
                    }
                }
            }
            }
            }
        }
    }
    resetTarget?.let { u ->
        var newPw by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { resetTarget = null },
            title = { Text("পাসওয়ার্ড রিসেট") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${u.optString("username")} — নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষর।",
                        color = TextMuted, fontSize = 13.sp)
                    Field("নতুন পাসওয়ার্ড", newPw, { newPw = it }, password = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val token = adminToken ?: return@TextButton
                    scope.launch {
                        msg = try {
                            withContext(Dispatchers.IO) {
                                ApiClient.adminUserPasswordReset(
                                    token, u.optString("id"), newPw) }
                            "ব্যবহারকারীর পাসওয়ার্ড রিসেট হয়েছে"
                        } catch (e: Exception) { "হয়নি: ${e.message}" }
                        resetTarget = null
                    }
                }, enabled = newPw.length >= 8) { Text("রিসেট করুন") }
            },
            dismissButton = {
                TextButton(onClick = { resetTarget = null }) { Text("বাতিল") }
            })
    }
}

@Composable
private fun AdminUserRow(u: JSONObject) {
    Column {
        Text(u.optString("username"), color = TextMain, fontWeight = FontWeight.Bold)
        Text("কোড: ${acctBn(u.optString("employee_code"))}  •  " +
            if (u.optBoolean("is_active")) "সক্রিয়" else "নিষ্ক্রিয়",
            color = TextMuted, fontSize = 12.sp)
        val email = u.optString("email")
        if (email.isNotEmpty() && email != "null")
            Text(email, color = TextMuted, fontSize = 12.sp)
        val created = u.optString("created_at")
        if (created.isNotEmpty() && created != "null")
            Text(acctBn(created.take(10)), color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun AdminRecoveryCard(onBackToLogin: () -> Unit) {
    var username by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AcctCard {
        AcctTitle("Admin Account Recovery")
        AcctMuted("Super Admin পাসওয়ার্ড পুনরুদ্ধার করতে সার্ভার Recovery Code প্রয়োজন।")
        Field("Admin Username", username, { username = it },
            placeholder = "Super Admin username")
        Field("Recovery Code", code, { code = it }, password = true,
            placeholder = "Render-এ সংরক্ষিত Recovery Code")
        Field("নতুন পাসওয়ার্ড", newPw, { newPw = it }, password = true)
        Field("নতুন পাসওয়ার্ড নিশ্চিত করুন", confirmPw, { confirmPw = it },
            password = true)
        Button(onClick = {
            msg = when {
                newPw.length < 10 -> "নতুন পাসওয়ার্ড কমপক্ষে ১০ অক্ষরের হতে হবে।"
                newPw != confirmPw -> "নতুন পাসওয়ার্ড দুটি মিলছে না।"
                else -> ""
            }
            if (msg.isNotEmpty()) return@Button
            busy = true
            scope.launch {
                msg = try {
                    withContext(Dispatchers.IO) {
                        ApiClient.adminRecover(username.trim().lowercase(), code, newPw) }
                    "পাসওয়ার্ড পুনরুদ্ধার হয়েছে। এখন Login করুন।"
                } catch (e: Exception) { e.message ?: "পুনরুদ্ধার হয়নি" }
                busy = false
            }
        }, enabled = !busy && username.isNotBlank() && code.isNotBlank(),
            modifier = Modifier.fillMaxWidth()) { Text("পাসওয়ার্ড পুনরুদ্ধার") }
        OutlinedButton(onBackToLogin, Modifier.fillMaxWidth()) {
            Text("Login-এ ফিরে যান")
        }
        if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
    }
}

/** অ্যাপ ব্যবহার নির্দেশিকা: মূল guideView — খোঁজ, ২১ অধ্যায়, আগের/পরের অধ্যায় */
@Composable
fun GuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(-1) }
    // একধাপ পিছনে: খোলা অধ্যায় থেকে অধ্যায় তালিকায়
    BackHandler(enabled = open >= 0) { open = -1 }
    var search by remember { mutableStateOf("") }
    AcctShell("অ্যাপ ব্যবহার নির্দেশিকা", onBack) {
        if (open >= 0) {
            val (title, lines) = GUIDE_LESSONS[open]
            LazyColumn(Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(onClick = { open = -1 }) { Text("← সব অধ্যায়") }
                }
                item {
                    AcctCard {
                        Text("${acctBn(open + 1)}. $title", color = TextMain,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        lines.forEachIndexed { i, line ->
                            if (i == 0) {
                                Text(line, color = Mint, fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold)
                            } else if (line.endsWith("→")) {
                                // Privacy/Terms লিংক clickable (মূল guide
                                // অধ্যায়ের <a href="privacy.html"> হুবহু)
                                val url = when {
                                    title.contains("Privacy Policy") ->
                                        "https://smart-salary-app" +
                                            ".onrender.com/privacy.html"
                                    title.contains("Terms of Service") ->
                                        "https://smart-salary-app" +
                                            ".onrender.com/terms.html"
                                    else -> null
                                }
                                Text(line, color = Mint, fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = if (url == null) Modifier
                                        else Modifier.clickable {
                                            runCatching {
                                                context.startActivity(Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse(url)))
                                            }
                                        })
                            } else {
                                Text(line, color = TextMuted, fontSize = 14.sp,
                                    lineHeight = 21.sp)
                            }
                        }
                        // অফলাইন পূর্ণ পাঠ (privacy.html/terms.html হুবহু)
                        val offline = when {
                            title.contains("Privacy Policy") ->
                                PRIVACY_OFFLINE_TEXT
                            title.contains("Terms of Service") ->
                                TERMS_OFFLINE_TEXT
                            else -> null
                        }
                        if (offline != null) {
                            Spacer(Modifier.height(10.dp))
                            Text("অফলাইন পূর্ণ পাঠ (ইন্টারনেট ছাড়াই):",
                                color = Mint, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp)
                            offline.split("\n\n").forEach { para ->
                                Text(para, color = TextMuted, fontSize = 14.sp,
                                    lineHeight = 21.sp)
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(onClick = { open-- }, enabled = open > 0) {
                            Text("← আগের অধ্যায়")
                        }
                        OutlinedButton(onClick = { open++ },
                            enabled = open < GUIDE_LESSONS.lastIndex) {
                            Text("পরের অধ্যায় →")
                        }
                    }
                }
            }
        } else {
            AcctTitle("স্মার্ট স্যালারি — ব্যবহার নির্দেশিকা")
            Spacer(Modifier.height(8.dp))
            Field("অধ্যায় খুঁজুন", search, { search = it },
                placeholder = "খুঁজুন…")
            Spacer(Modifier.height(10.dp))
            Text("নির্দেশিকার অধ্যায়সমূহ", color = Mint, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val filtered = remember(search) {
                val q = search.trim()
                GUIDE_LESSONS.indices.filter { i ->
                    q.isBlank() || GUIDE_LESSONS[i].first.contains(q) ||
                        GUIDE_LESSONS[i].second.any { it.contains(q) }
                }
            }
            LazyColumn(Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (filtered.isEmpty()) item {
                    AcctCard { AcctMuted("কোনো অধ্যায় পাওয়া যায়নি।") }
                }
                items(filtered, key = { it }) { i ->
                    Card(colors = CardDefaults.cardColors(containerColor = Card),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().clickable { open = i }) {
                        Column(Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${acctBn(i + 1)}. ${GUIDE_LESSONS[i].first}",
                                color = TextMain, fontWeight = FontWeight.Bold,
                                fontSize = 15.sp)
                            Text("বিস্তারিত নির্দেশিকা খুলুন →", color = Mint,
                                fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
