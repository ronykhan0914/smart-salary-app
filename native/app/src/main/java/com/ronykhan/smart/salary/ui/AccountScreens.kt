package com.ronykhan.smart.salary.ui

import android.Manifest
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.net.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** বাংলা অঙ্ক (মূল bn(): toLocaleString('bn-BD')) — এই অংশের সব সংখ্যায় */
fun acctBn(value: Any): String {
    val digits = "০১২৩৪৫৬৭৮৯"
    return value.toString().map { c -> if (c in '0'..'9') digits[c - '0'] else c }
        .joinToString("")
}

/** টাকা বাংলা অঙ্কে (মূল tk()) */
fun acctTk(v: Double): String = BnFormat.tk(v)


/** নিজস্ব শেল (মূল সাব-পেজের ‹ পেছনে ফিরুন বাটনসহ); LazyColumn-এর জায়গা নির্দিষ্ট */
@Composable
fun AcctShell(title: String, onBack: () -> Unit,
              showBack: Boolean = false,
              content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()
        .appBackground().padding(16.dp)) {
        Text(title, color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize(), content = content)
        }
        // duplicate নিচের back নয় (উপরে গ্লোবাল ‹ পেছনে ফিরুন);
        // শুধু login-এ (গ্লোবাল header নেই) showBack=true
        if (showBack) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onBack, Modifier.fillMaxWidth()) {
                Text("‹ পেছনে ফিরুন") }
        }
    }
}

@Composable
fun AcctCard(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Card),
        shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content)
    }
}

@Composable
fun AcctTitle(text: String) =
    Text(text, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)

@Composable
fun AcctMuted(text: String) = Text(text, color = TextMuted, fontSize = 13.sp, lineHeight = 19.sp)

/** ছবি URI থেকে bitmap (Coil ছাড়া, নমুনা ছোট করে) */
@Composable
fun UriImage(uriText: String, modifier: Modifier, circle: Boolean = false,
             description: String = "ছবি") {
    val context = LocalContext.current
    val bitmap = remember(uriText) {
        try {
            if (uriText.isBlank()) null else if (uriText.startsWith("data:")) {
                // sync/restore থেকে আসা data:image/...;base64 ছবি
                val b64 = uriText.substringAfter("base64,", "")
                if (b64.isBlank()) null else {
                    val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            } else {
                val uri = Uri.parse(uriText)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / sample > 800 || bounds.outHeight / sample > 800) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }
        } catch (e: Exception) { null }
    }
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = if (circle) modifier.clip(CircleShape) else modifier)
    }
}

// ===== Theme Studio: মূল APP_THEMES ১২টি হুবহু নাম/রঙ =====
data class AppThemeChoice(val key: String, val name: String, val bg: Color,
                          val card: Color, val line: Color, val gold: Color,
                          val mint: Color, val rose: Color, val tx: Color, val mt: Color)

private fun hex(s: String) = Color(android.graphics.Color.parseColor(s))

val APP_THEME_CHOICES = listOf(
    AppThemeChoice("emerald", "Emerald Premium · ডিফল্ট", hex("#030806"), hex("#0b1b11"), hex("#245b39"), hex("#39e98b"), hex("#28d878"), hex("#83e9a7"), hex("#f7fff9"), hex("#b7d5c1")),
    AppThemeChoice("ocean", "Ocean Emerald", hex("#03090c"), hex("#0b2024"), hex("#24515a"), hex("#4fd5bd"), hex("#32bba4"), hex("#9de4d8"), hex("#f4fffd"), hex("#b8d8d2")),
    AppThemeChoice("amethyst", "Royal Amethyst", hex("#08050d"), hex("#1a1025"), hex("#50376a"), hex("#b38be0"), hex("#9b77cb"), hex("#d9c5ed"), hex("#fcf8ff"), hex("#c9bdd5")),
    AppThemeChoice("ruby", "Ruby Garnet", hex("#0d0507"), hex("#281016"), hex("#69313e"), hex("#db6a80"), hex("#c64d68"), hex("#efb6c1"), hex("#fff8f9"), hex("#d9c0c5")),
    AppThemeChoice("arctic", "Arctic Teal", hex("#030b0c"), hex("#0d2224"), hex("#286064"), hex("#59c9c1"), hex("#39b7aa"), hex("#a9e5df"), hex("#f4ffff"), hex("#b9d4d2")),
    AppThemeChoice("sapphire", "Sapphire Blue", hex("#04070e"), hex("#101a2c"), hex("#344e78"), hex("#679de0"), hex("#4f86ce"), hex("#b7ccef"), hex("#f7faff"), hex("#bdc8d8")),
    AppThemeChoice("crimson", "Crimson Luxe", hex("#0c0507"), hex("#251016"), hex("#62303a"), hex("#d45e6e"), hex("#b94a5b"), hex("#edb4bb"), hex("#fff8f8"), hex("#d8c0c2")),
    AppThemeChoice("forest", "Forest Noir", hex("#030906"), hex("#102016"), hex("#31583c"), hex("#62b87a"), hex("#4b9c66"), hex("#b4d6b8"), hex("#f7fff8"), hex("#bfd0c1")),
    AppThemeChoice("copper", "Copper Flame", hex("#0a0705"), hex("#24170f"), hex("#68442b"), hex("#c98250"), hex("#a9673c"), hex("#e8c4a2"), hex("#fffaf5"), hex("#d7c7b7")),
    AppThemeChoice("glacier", "Glacier Blue", hex("#03080d"), hex("#101e2a"), hex("#31516b"), hex("#71b5dc"), hex("#4c91b9"), hex("#c1e0f2"), hex("#f7fbff"), hex("#c1ced8")),
    AppThemeChoice("plum", "Plum Royale", hex("#09050c"), hex("#211327"), hex("#5c3b67"), hex("#b28bc8"), hex("#936ca8"), hex("#ddc5e7"), hex("#fff9ff"), hex("#d0c0d4")),
    AppThemeChoice("graphite", "Graphite Mint", hex("#050809"), hex("#111a1b"), hex("#344b49"), hex("#8bd8bd"), hex("#56b99b"), hex("#c0eadb"), hex("#f4fbf8"), hex("#b9d1c9"))
)

/** মূল themeStudioView() হুবহু লেখা; পছন্দ সঙ্গে সঙ্গে ThemeState-এ কার্যকর */
@Composable
fun ColumnScope.ThemeStudioContent(store: ProfileStore) {
    var current by remember { mutableStateOf(store.theme) }
    AcctCard {
        AcctTitle("আপনার পছন্দের থিম")
        AcctMuted("১২টি থিম থেকে বেছে নিন। প্রতিটি থিমে নিজস্ব রঙের গ্রেডিয়েন্ট রয়েছে।")
    }
    Spacer(Modifier.height(10.dp))
    BoxWithConstraints(Modifier.weight(1f)) {
    val themeColumns = adaptiveGridColumns(maxWidth, maxHeight)
    LazyColumn(Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(APP_THEME_CHOICES.chunked(themeColumns)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { theme ->
                    val selected = theme.key == current
                    Card(colors = CardDefaults.cardColors(containerColor = theme.card),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).clickable {
                            current = theme.key; store.theme = theme.key
                            ThemeState.name = theme.key
                        }.semantics {
                            contentDescription = theme.name
                        }) {
                        Column(Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.fillMaxWidth().height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(
                                    listOf(theme.bg, theme.mint))))
                            Text(theme.name, color = theme.tx, fontSize = 13.sp,
                                fontWeight = FontWeight.Bold, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            Text(if (selected) "বর্তমানে নির্বাচিত" else "এই থিম ব্যবহার করুন",
                                color = if (selected) theme.gold else theme.mt, fontSize = 12.sp)
                        }
                    }
                }
                repeat(themeColumns - pair.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    }
}

@Composable
fun ThemeStudioScreen(store: ProfileStore, onBack: () -> Unit) {
    AcctShell("Theme Studio", onBack) { ThemeStudioContent(store) }
}

// ===== নোটিফিকেশন কেন্দ্র (মূল notificationCenterView) =====
@Composable
fun NotificationCenterScreen(store: ProfileStore, onBack: () -> Unit) {
    var page by remember { mutableStateOf("center") }
    androidx.activity.compose.BackHandler(enabled = page != "center") {
        page = "center" }
    when (page) {
        "settings" -> AcctShell("নোটিফিকেশন সেটিংস", { page = "center" }) {
            NotificationSettingsContent(store)
        }
        "quran" -> AcctShell("কুরআনের আয়াত", { page = "center" }) {
            DailyReadingContent(store, "quran")
        }
        "hadith" -> AcctShell("হাদিস", { page = "center" }) {
            DailyReadingContent(store, "hadith")
        }
        else -> AcctShell("নোটিফিকেশন", onBack) {
            NotificationCenterContent { page = it }
        }
    }
}

@Composable
fun NotificationCenterContent(onOpen: (String) -> Unit) {
    AcctCard {
        AcctTitle("🔔 নোটিফিকেশন")
        AcctMuted("নোটিফিকেশন সেটিংস এবং সংরক্ষিত ইসলামিক পাঠ আলাদা পেজে দেখুন।")
    }
    Spacer(Modifier.height(10.dp))
    val tiles = listOf(
        Triple("settings", "⚙️ নোটিফিকেশন সেটিংস", "সময়, অনুমতি ও চালু/বন্ধ"),
        Triple("quran", "📖 কুরআনের আয়াত", "সকালের আয়াত ও অর্থ"),
        Triple("hadith", "☪️ হাদিস", "সহিহ বুখারি ও মুসলিম")
    )
    AdaptiveGrid(spacing = 0.dp) { tileColumns ->
    tiles.chunked(tileColumns).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { (key, title, sub) ->
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).clickable { onOpen(key) }
                        .semantics { contentDescription = title }) {
                    Column(Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(sub, color = TextMuted, fontSize = 12.sp)
                    }
                }
            }
            repeat(tileColumns - pair.size) {
                Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}

// ===== নোটিফিকেশন সেটিংস (মূল notificationSettingsView চূড়ান্ত) =====
@Composable
fun ColumnScope.NotificationSettingsContent(store: ProfileStore) {
    val context = LocalContext.current
    var quran by remember { mutableStateOf(store.quranNotif) }
    var hadith by remember { mutableStateOf(store.hadithNotif) }
    var msg by remember { mutableStateOf("") }
    var permission by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    val scope = rememberCoroutineScope()
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        permission = NotificationManagerCompat.from(context).areNotificationsEnabled()
        // অনুমতি পেলেই FCM token নিবন্ধন (লগইন থাকলে সার্ভারেও যাবে)
        if (granted) com.ronykhan.smart.salary.push.PushNotifications
            .register(context)
        msg = if (granted) "নোটিফিকেশন অনুমতি চালু হয়েছে।"
            else "অনুমতি দেওয়া হয়নি। ফোনের App Settings থেকে Allow করুন।"
    }
    fun openPhoneSettings() {
        try {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        } catch (e: Exception) {
            msg = "Android Settings → Apps → Smart Salary → Notifications থেকে নোটিফিকেশন Allow করুন।"
        }
    }
    LaunchedEffect(Unit) {
        val token = store.token() ?: return@LaunchedEffect
        try {
            val prefs = withContext(Dispatchers.IO) { ApiClient.notifPrefs(token) }
            quran = prefs.optBoolean("quran_enabled", quran)
            hadith = prefs.optBoolean("hadith_enabled", hadith)
            store.quranNotif = quran; store.hadithNotif = hadith
        } catch (e: Exception) { /* অফলাইনে ফোনের পছন্দই থাকবে */ }
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle("⚙️ নোটিফিকেশন সেটিংস")
                AcctMuted("কুরআনের আয়াত ও হাদিসের নোটিফিকেশন আলাদাভাবে নিয়ন্ত্রণ করুন।")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ফোনের অনুমতি", color = TextMain)
                    Text(if (permission) "চালু আছে" else "Android App Notifications (Settings থেকে যাচাই করুন)",
                        color = Mint, fontSize = 12.sp, textAlign = TextAlign.End)
                }
            }
        }
        item {
            AcctCard {
                AcctTitle("📖 কুরআনের আয়াত")
                AcctMuted("প্রতিদিন সকাল ৯টা · বাংলাদেশ সময়")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(quran, { quran = it })
                    Text("কুরআনের আয়াতের নোটিফিকেশন চালু", color = TextMain)
                }
            }
        }
        item {
            AcctCard {
                AcctTitle("☪️ হাদিস")
                AcctMuted("প্রতিদিন রাত ৯টা · সহিহ বুখারি ও সহিহ মুসলিম")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(hadith, { hadith = it })
                    Text("হাদিসের নোটিফিকেশন চালু", color = TextMain)
                }
            }
        }
        item {
            AcctCard {
                Button(onClick = {
                    store.quranNotif = quran; store.hadithNotif = hadith
                    val token = store.token()
                    if (token == null) msg = "ফোনে সংরক্ষিত হয়েছে। সার্ভারে পাঠাতে আগে লগইন করুন।"
                    else scope.launch {
                        msg = try {
                            withContext(Dispatchers.IO) {
                                ApiClient.setNotifPrefs(token, quran, hadith) }
                            "সেটিংস সংরক্ষণ হয়েছে।"
                        } catch (e: Exception) {
                            "ফোনে সংরক্ষিত; সার্ভারে হয়নি: ${e.message}"
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("সেটিংস সংরক্ষণ করুন") }
                OutlinedButton(onClick = {
                    if (Build.VERSION.SDK_INT >= 33)
                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else openPhoneSettings()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("এই ফোনে নোটিফিকেশন অনুমতি চালু করুন")
                }
                OutlinedButton(onClick = {
                    permission = NotificationManagerCompat.from(context)
                        .areNotificationsEnabled()
                    msg = if (permission) "নোটিফিকেশন অনুমতি আগে থেকেই চালু আছে।"
                        else "নোটিফিকেশন অনুমতি বন্ধ আছে।"
                    if (!permission) openPhoneSettings()
                }, modifier = Modifier.fillMaxWidth()) { Text("ফোনের অনুমতি পরীক্ষা করুন") }
                OutlinedButton(onClick = {
                    quran = false; hadith = false
                    store.quranNotif = false; store.hadithNotif = false
                    // মূল unregister: এই ফোনের push token সার্ভার থেকে
                    // সরানো হয়, শুধু পছন্দ বন্ধ নয় (admin push-ও আসবে না)
                    com.ronykhan.smart.salary.push.PushNotifications
                        .unregister(context)
                    val token = store.token()
                    if (token != null) scope.launch {
                        try { withContext(Dispatchers.IO) {
                            ApiClient.setNotifPrefs(token, false, false) } }
                        catch (e: Exception) { }
                    }
                    msg = "এই ফোনে সব নোটিফিকেশন বন্ধ করা হয়েছে এবং এই ফোনের push token সার্ভার থেকে সরানো হচ্ছে।"
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("এই ফোনে সব নোটিফিকেশন বন্ধ করুন")
                }
                AcctMuted("Android 13+ এ অনুমতি Allow করুন।")
                if (msg.isNotEmpty()) Text(msg, color = Mint, fontSize = 13.sp)
            }
        }
    }
}

// ===== কুরআনের আয়াত / হাদিস (মূল notificationArchivePage + /api/daily) =====
@Composable
fun DailyReadingScreen(store: ProfileStore, kind: String, onBack: () -> Unit) {
    AcctShell(if (kind == "quran") "কুরআনের আয়াত" else "হাদিস", onBack) {
        DailyReadingContent(store, kind)
    }
}

@Composable
fun ColumnScope.DailyReadingContent(store: ProfileStore, kind: String) {
    var readings by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var msg by remember { mutableStateOf("সংরক্ষিত পাঠ লোড হচ্ছে…") }
    var reload by remember { mutableStateOf(0) }
    val isQuran = kind == "quran"
    LaunchedEffect(kind, reload) {
        msg = "সংরক্ষিত পাঠ লোড হচ্ছে…"
        try {
            val loaded = withContext(Dispatchers.IO) {
                val token = store.token()
                if (token != null) {
                    val inbox = ApiClient.notificationsInbox(token)
                    val arr = inbox.optJSONArray("items")
                    val list = if (arr == null) emptyList() else
                        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                            .filter { it.optString("kind") == kind }
                    if (list.isNotEmpty()) return@withContext list
                }
                // লগইন না থাকলে / ইনবক্স খালি হলে আজকের প্রকাশ্য পাঠ
                val today = LocalDate.now(ZoneId.of("Asia/Dhaka")).toString()
                listOf(ApiClient.dailyReading(kind, today))
            }
            readings = loaded; msg = ""
        } catch (e: Exception) {
            readings = emptyList()
            msg = "সার্ভার থেকে পাঠ আনা যায়নি: ${e.message}"
        }
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AcctCard {
                AcctTitle(if (isQuran) "📖 কুরআনের আয়াত" else "☪️ হাদিস")
                AcctMuted(if (isQuran) "প্রতিদিনের কুরআনের আয়াত ও বাংলা অর্থ"
                    else "সহিহ বুখারি ও সহিহ মুসলিমের হাদিস")
                AcctMuted("ফোনে নোটিফিকেশন মিস হলেও সার্ভারে সংরক্ষিত পাঠ এখানে পাওয়া যাবে।")
                OutlinedButton(onClick = { reload++ }) { Text("↻ পাঠ রিফ্রেশ") }
            }
        }
        if (msg.isNotEmpty()) item {
            AcctCard {
                AcctMuted(msg)
                if (msg.startsWith("সার্ভার")) OutlinedButton(onClick = { reload++ }) {
                    Text("আবার চেষ্টা করুন")
                }
            }
        }
        if (msg.isEmpty() && readings.isEmpty()) item {
            AcctCard { AcctMuted("সার্ভারে এখনো এই ধরনের কোনো পাঠ পাওয়া যায়নি।") }
        }
        items(readings) { x ->
            AcctCard {
                val date = x.optString("content_date")
                if (date.isNotEmpty()) Text(acctBn(date), color = TextMuted, fontSize = 12.sp)
                AcctTitle(x.optString("title").ifEmpty {
                    if (isQuran) "কুরআনের আয়াত" else "হাদিস" })
                val arabic = x.optString("arabic")
                if (arabic.isNotEmpty())
                    Text(arabic, color = TextMain, fontSize = 21.sp, lineHeight = 36.sp,
                        textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                val translit = x.optString("transliteration")
                if (translit.isNotEmpty()) AcctMuted("আরবি উচ্চারণ (লাতিন অক্ষরে): $translit")
                val translation = x.optString("translation")
                if (translation.isNotEmpty())
                    Text(translation, color = TextMain, fontSize = 15.sp, lineHeight = 26.sp)
                // রনির নির্দেশ: কুরআনে সূত্র হিসেবে শুধু সূরা ও আয়াত নম্বর,
                // হাদিসে শুধু উৎস গ্রন্থের নাম। ওয়েবসাইটের নাম/লিংক/টীকা নয়।
                if (isQuran) {
                    val reference = x.optString("reference")
                    if (reference.isNotEmpty()) Text(reference,
                        color = Mint, fontWeight = FontWeight.Bold,
                        fontSize = 13.sp)
                } else {
                    // উৎস গ্রন্থের নাম reference-এই আছে (সহিহ বুখারি/
                    // সহিহ মুসলিম, হাদিস নম্বর); source_name ওয়েবসাইটের
                    // তথ্য, দেখানো হবে না।
                    val reference = x.optString("reference")
                    if (reference.isNotEmpty()) Text("উৎস: $reference",
                        color = Mint, fontWeight = FontWeight.Bold,
                        fontSize = 13.sp)
                }
            }
        }
    }
}

// ===== একাউন্ট পরিচালনা (মূল openSwitch শিটের বিষয়বস্তু হুবহু) =====
@Composable
fun AccountManageContent(store: ProfileStore, onSwitch: (String) -> Unit,
                         onAddAccount: () -> Unit, onLogout: () -> Unit,
                         plain: Boolean = false,
                         onDeletedCurrent: () -> Unit = {},
                         onDeleteAccount: (String) -> Unit = {}) {
    var accounts by remember { mutableStateOf(store.knownAccounts()) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val body: @Composable ColumnScope.() -> Unit = {
        AcctTitle("একাউন্ট পরিচালনা")
        AcctMuted("ফোনে যোগ করা হিসাব পরিবর্তন বা শুধু এই ফোন থেকে " +
            "মুছে ফেলুন। সার্ভারের অ্যাকাউন্ট মুছবে না।")
        if (accounts.isEmpty())
            AcctMuted("এই ফোনে এখনো কোনো হিসাব যোগ করা হয়নি।")
        accounts.forEach { acc ->
            val username = acc.optString("username")
            val displayName = acc.optString("name").ifEmpty { username }
            Row(Modifier.fillMaxWidth()
                .semantics { contentDescription = displayName }
                .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable { onSwitch(username) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Mint, Mint2))),
                        contentAlignment = Alignment.Center) {
                        Text(displayName.take(1).uppercase(),
                            color = Color(0xFF07130B),
                            fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(displayName, color = TextMain,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(acc.optString("desig"), color = TextMuted,
                            fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        if (username == store.activeAccount)
                            Text("বর্তমান অ্যাকাউন্ট", color = Mint,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = { confirmDelete = username },
                    modifier = Modifier.semantics {
                        contentDescription = "$displayName ফোন থেকে ডিলিট"
                    }) {
                    Text("ফোন থেকে ডিলিট")
                }
            }
        }
        Button(onClick = onAddAccount, modifier = Modifier.fillMaxWidth()) {
            Text("+ আরেকটি হিসাব যোগ করুন")
        }
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Text("লগআউট করুন")
        }
    }
    if (plain) {
        // bottom sheet-এর ভিতরে: কার্ড ছাড়া, scroll-সহ (ছোট স্ক্রিন)
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = body
        )
    } else {
        AcctCard(content = body)
    }
    confirmDelete?.let { username ->
        val displayName = accounts.firstOrNull {
            it.optString("username") == username
        }?.optString("name")?.ifEmpty { username } ?: username
        AlertDialog(onDismissRequest = { confirmDelete = null },
            text = {
                Text("“$displayName” হিসাবটি শুধু এই ফোন থেকে মুছে " +
                    "ফেলবেন? সার্ভারের অ্যাকাউন্ট ও সার্ভারের তথ্য " +
                    "অক্ষত থাকবে।")
            },
            confirmButton = {
                TextButton(onClick = {
                    val wasCurrent = username == store.activeAccount
                    store.forgetAccount(username)
                    // Room-এর ওই account-এর দৈনিক/নামাজ/কাজা রেকর্ডও মোছা
                    onDeleteAccount(username)
                    accounts = store.knownAccounts(); confirmDelete = null
                    // মূল deletePhoneAccount: বর্তমান হিসাব মুছলে
                    // শিট বন্ধ (onDeletedCurrent) + লগআউট (onLogout)
                    if (wasCurrent) { onDeletedCurrent(); onLogout() }
                }) { Text("ডিলিট") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("বাতিল")
                }
            })
    }
}
