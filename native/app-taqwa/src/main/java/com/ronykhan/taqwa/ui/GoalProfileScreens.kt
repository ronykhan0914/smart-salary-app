package com.ronykhan.taqwa.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.taqwa.BuildConfig
import com.ronykhan.taqwa.R
import com.ronykhan.taqwa.data.ShellState
import com.ronykhan.taqwa.data.ThemeMode
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.backup.TaqwaBackup
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------- লক্ষ্য পেজ

/** লক্ষ্য পেজ — অনুমোদিত ডেমো অনুযায়ী। */
@Composable
fun GoalScreen(state: ShellState, showMessage: (String) -> Unit) {
    val palette = shellPalette
    val percent = state.goalPercent()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        Text(
            "🎯 আমার লক্ষ্য",
            color = palette.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
        )
        ShellCard {
            Text("আজকের লক্ষ্যের অগ্রগতি", color = palette.ink, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("${bnNum(percent)}%", color = palette.active, fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            ProgressTrack(percent / 100f, height = 12)
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    percent >= 100 -> "মাশাআল্লাহ! আজকের সব লক্ষ্য পূর্ণ হয়েছে।"
                    percent >= 60 -> "আলহামদুলিল্লাহ, ভালো এগোচ্ছেন। বাকিটুকুও পূর্ণ করুন।"
                    else -> "আজকের লক্ষ্য পূর্ণ করতে আরও আমল বাকি আছে।"
                },
                color = palette.mut, fontSize = 14.sp, lineHeight = 21.sp
            )
        }
        ShellCard {
            GoalRow("দৈনিক নামাজ", state.goalNamaz, 5, "ওয়াক্ত") {
                state.setGoal("namaz", it)
            }
            GoalDivider()
            GoalRow("যিকির", state.goalZikir, 100, "বার") {
                state.setGoal("zikir", it)
            }
            GoalDivider()
            GoalRow("কুরআন তিলাওয়াত", state.goalQuranPages, 4, "পৃষ্ঠা") {
                state.setGoal("quran_pages", it)
            }
            GoalDivider()
            GoalRow("দুরুদ শরীফ", state.goalDurud, 50, "বার") {
                state.setGoal("durud", it)
            }
        }
        ShellCard {
            Text("সাপ্তাহিক অগ্রগতি", color = palette.ink, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            val week = state.weeklyGoalPercents()
            val today = LocalDate.now()
            Row(
                modifier = Modifier.fillMaxWidth().height(110.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                week.forEachIndexed { index, value ->
                    val date = today.minusDays((6 - index).toLong())
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${bnNum(value)}%", color = palette.mut, fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height((8 + value * 0.72f).dp)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF10B981), Color(0xFF065F46))
                                    )
                                )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            BN_WEEKDAYS[date.dayOfWeek]?.take(2) ?: "",
                            color = palette.mut, fontSize = 11.5.sp
                        )
                    }
                }
            }
        }
        PrimaryButton(
            text = "লক্ষ্য সংরক্ষণ করুন",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) { showMessage("আজকের লক্ষ্য সংরক্ষণ হয়েছে।") }
    }
}

@Composable
private fun GoalRow(
    label: String,
    value: Int,
    target: Int,
    unit: String,
    onChange: (Int) -> Unit
) {
    val palette = shellPalette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = palette.ink, fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold)
            Text(
                "${bnNum(value)} / ${bnNum(target)} $unit",
                color = palette.mut, fontSize = 12.5.sp
            )
        }
        StepperButton("−") { onChange((value - stepFor(target)).coerceAtLeast(0)) }
        Spacer(Modifier.width(10.dp))
        Text(bnNum(value), color = palette.ink, fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(44.dp),
            textAlign = TextAlign.Center)
        Spacer(Modifier.width(10.dp))
        StepperButton("+") { onChange(value + stepFor(target)) }
    }
}

private fun stepFor(target: Int): Int = when {
    target >= 100 -> 10
    target >= 50 -> 5
    else -> 1
}

@Composable
private fun StepperButton(symbol: String, onClick: () -> Unit) {
    val palette = shellPalette
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(palette.chip)
            .border(1.5.dp, palette.gold.copy(alpha = 0.45f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = palette.active, fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun GoalDivider() {
    val palette = shellPalette
    Box(
        modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.line)
    )
}

// ------------------------------------------------------------------ আমি পেজ

/**
 * “আমি” পেজ — ব্যবহারকারীর নিজের প্রোফাইল ছবি ও নাম, Google লগইন (ঐচ্ছিক),
 * ব্যাকআপ ও পুনরুদ্ধার (ফোনে ফাইল + Drive নমুনা প্রবাহ), থিম, সেটিংস,
 * দ্রুত সুবিধা, তথ্য ব্যবস্থাপনা, শর্তাবলি/গোপনীয়তা/সম্পর্কে।
 * এখানে মাজহাব সেটিংস নেই, সম্পাদকের পরিচয়ও নেই (মালিকের নির্দেশ)।
 */
@Composable
fun ProfileScreen(
    state: ShellState,
    store: TaqwaStore,
    db: TaqwaDatabase,
    onTile: (String) -> Unit,
    onLocation: () -> Unit,
    onGoal: () -> Unit,
    onResetAll: () -> Unit,
    showMessage: (String) -> Unit
) {
    val palette = shellPalette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var legalDoc by remember { mutableStateOf<String?>(null) }
    var showDriveSample by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var nameDraft by remember(state.userName) { mutableStateOf(state.userName) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            state.setUserPhotoUri(uri.toString())
            showMessage("প্রোফাইল ছবি বদলানো হয়েছে।")
        }
    }

    val backupCreator = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val featureJson = JSONObject(TaqwaBackup.exportJson(store, db))
                featureJson.put("shell", state.exportJson())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(featureJson.toString(2).toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("ফাইল খোলা যায়নি।")
                }
                state.markPhoneBackupNow()
                showMessage("ফোনে ব্যাকআপ সংরক্ষণ হয়েছে।")
            } catch (e: Exception) {
                showMessage("ব্যাকআপ হয়নি: ${e.message ?: "অজানা সমস্যা"}")
            }
        }
    }

    val backupOpener = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("ফাইল খোলা যায়নি।")
                }
                val root = JSONObject(text)
                // আগে feature অংশ যাচাইসহ ফেরত (ভুল ফাইলে কিছুই বদলায় না),
                // তারপর খোলসের সেটিংস।
                val result = TaqwaBackup.restoreJson(text, store, db)
                root.optJSONObject("shell")?.let { state.importJson(it) }
                showMessage(
                    "পুনরুদ্ধার হয়েছে: নামাজের রেকর্ড ${bnNum(result.prayerRecords)}টি, " +
                        "কাজা ${bnNum(result.qadaRecords)}টি।"
                )
            } catch (e: Exception) {
                showMessage("পুনরুদ্ধার হয়নি: ${e.message ?: "অজানা সমস্যা"}")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "আমি",
            color = palette.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
        )

        UserAvatar(
            name = state.userName,
            photoUri = state.userPhotoUri,
            size = 92.dp,
            borderWidth = 3.dp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            state.userName.ifBlank { "আপনার নাম" },
            color = palette.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold
        )
        Text(
            "আপনার প্রোফাইল — ছবি ও নাম আপনার নিজের",
            color = palette.mut, fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        OutlineButton("📷 প্রোফাইল ছবি বদলান") {
            photoPicker.launch(arrayOf("image/*"))
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                label = { Text("আপনার নাম লিখুন") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            PrimaryButton("সংরক্ষণ") {
                state.setUserName(nameDraft.trim())
                showMessage("নাম সংরক্ষণ হয়েছে।")
            }
        }
        Spacer(Modifier.height(16.dp))

        // Google লগইন (ঐচ্ছিক)
        ShellCard(title = "Google লগইন (ঐচ্ছিক)") {
            if (state.googleEmail.isNotBlank()) {
                Text(
                    "লগইন করা আছে: ${state.googleEmail}",
                    color = palette.ink, fontSize = 14.5.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "নিজের Google Drive-এ ব্যাকআপ রাখা যাবে। লগআউট করলেও ফোনের ডেটা মুছবে না।",
                    color = palette.mut, fontSize = 13.sp, lineHeight = 20.sp
                )
            } else {
                Text(
                    "লগইন ছাড়াই অ্যাপের সব মূল সুবিধা চলবে। লগইন করলে নিজের " +
                        "Google Drive-এ ব্যাকআপ রাখা যাবে। শুধু প্রথমবার অনুমতি লাগবে; " +
                        "এরপর অ্যাপ সম্পূর্ণ অফলাইনে চলবে।",
                    color = palette.mut, fontSize = 13.5.sp, lineHeight = 21.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(listOf(Color.White, Color(0xFFEEF7F0)))
                        )
                        .border(1.dp, palette.line, RoundedCornerShape(16.dp))
                        .clickable {
                            scope.launch {
                                val msg = googleSignIn(context, state)
                                showMessage(
                                    if (msg.isEmpty()) "Google লগইন হয়েছে।" else msg
                                )
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_google_g),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Google দিয়ে লগইন করুন",
                        color = Color(0xFF17301F), fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // ব্যাকআপ ও পুনরুদ্ধার
        ShellCard(title = "ব্যাকআপ ও পুনরুদ্ধার") {
            PrimaryButton("📁 ফোনে ব্যাকআপ রাখুন", modifier = Modifier.fillMaxWidth()) {
                backupCreator.launch(TaqwaBackup.suggestedFileName())
            }
            Spacer(Modifier.height(10.dp))
            OutlineButton("📂 ফোন থেকে পুনরুদ্ধার করুন", modifier = Modifier.fillMaxWidth()) {
                backupOpener.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            Spacer(Modifier.height(14.dp))
            // Drive — নমুনা প্রবাহ (আসল সংযোগ OAuth সেটআপের পর)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(listOf(Color(0xFFB8912A), Color(0xFFD4AF37)))
                    )
                    .clickable { showDriveSample = true }
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "☁️ Google Drive-এ ব্যাকআপ",
                    color = Color(0xFF231A02), fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlineButton("☁️ Drive থেকে পুনরুদ্ধার", modifier = Modifier.fillMaxWidth()) {
                showDriveSample = true
            }
            Spacer(Modifier.height(6.dp))
            SettingSwitchRow(
                "স্বয়ংক্রিয় ব্যাকআপ",
                "নিয়মিত নিজে থেকে ব্যাকআপ রাখা হবে",
                state.autoBackup
            ) { state.setAutoBackup(it) }
        }

        // থিম
        ShellCard(title = "থিম") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.chip)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeSegment("☀️ লাইট", state.themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) {
                    state.setThemeMode(ThemeMode.LIGHT)
                }
                ThemeSegment("🌙 ডার্ক", state.themeMode == ThemeMode.DARK, Modifier.weight(1f)) {
                    state.setThemeMode(ThemeMode.DARK)
                }
                ThemeSegment("📱 সিস্টেম", state.themeMode == ThemeMode.SYSTEM, Modifier.weight(1f)) {
                    state.setThemeMode(ThemeMode.SYSTEM)
                }
            }
        }

        // সেটিংস
        ShellCard(title = "সেটিংস") {
            SettingSwitchRow("নোটিফিকেশন", "নামাজ ও দৈনিক বার্তার নোটিফিকেশন",
                state.notifications) { state.setNotifications(it) }
            GoalDivider()
            SettingSwitchRow("প্রতিদিন কুরআনের আয়াত", "প্রতিদিন সকাল ৯টা",
                state.dailyQuran) { state.setDailyQuran(it) }
            GoalDivider()
            SettingSwitchRow("প্রতিদিন হাদিস", "প্রতিদিন রাত ৯টা",
                state.dailyHadith) { state.setDailyHadith(it) }
            GoalDivider()
            SettingSwitchRow("অ্যালার্মের শব্দ", "নামাজের অ্যালার্মে শব্দ হবে",
                state.alarmSound) { state.setAlarmSound(it) }
            GoalDivider()
            SettingSwitchRow("ভাইব্রেশন", "অ্যালার্মে ফোন কাঁপবে",
                state.vibration) { state.setVibration(it) }
            GoalDivider()
            SettingSwitchRow("অফলাইন মোড", "ইন্টারনেট ছাড়াই সব মূল সুবিধা",
                state.offlineMode) { state.setOfflineMode(it) }
            GoalDivider()
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("লেখার আকার", color = palette.ink, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                Text("${bnNum(state.fontScalePercent)}%", color = palette.active,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = state.fontScalePercent.toFloat(),
                onValueChange = { state.setFontScalePercent(it.toInt()) },
                valueRange = 90f..120f,
                steps = 5,
                colors = SliderDefaults.colors(
                    thumbColor = palette.em2,
                    activeTrackColor = palette.em2
                )
            )
            Spacer(Modifier.height(4.dp))
            Text("ভাষা", color = palette.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.chip)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeSegment("বাংলা", state.language == "bn", Modifier.weight(1f)) {
                    state.setLanguage("bn")
                }
                ThemeSegment("English", state.language == "en", Modifier.weight(1f)) {
                    state.setLanguage("en")
                    showMessage("English ভাষা শীঘ্রই আসছে; এখন বাংলা চলবে।")
                }
                ThemeSegment("العربية", state.language == "ar", Modifier.weight(1f)) {
                    state.setLanguage("ar")
                    showMessage("আরবি ভাষা শীঘ্রই আসছে; এখন বাংলা চলবে।")
                }
            }
        }

        // দ্রুত সুবিধা
        ShellCard(title = "দ্রুত সুবিধা") {
            QuickRow("📍 অবস্থান সেটিংস") { onLocation() }
            GoalDivider()
            QuickRow("🔔 নামাজের অ্যালার্ম") { onTile("alarm") }
            GoalDivider()
            QuickRow("🧭 কিবলা কম্পাস") { onTile("qibla") }
            GoalDivider()
            QuickRow("🎯 আমার লক্ষ্য") { onGoal() }
            GoalDivider()
            QuickRow("❓ ব্যবহার নির্দেশিকা") {
                showMessage("নির্দেশিকা শীঘ্রই আসছে।")
            }
            GoalDivider()
            QuickRow("✉️ মতামত পাঠান") {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                            .putExtra(Intent.EXTRA_SUBJECT, "তাকওয়া অ্যাপ — মতামত")
                    )
                }.onFailure { showMessage("ইমেইল অ্যাপ পাওয়া যায়নি।") }
            }
        }

        // তথ্য ব্যবস্থাপনা
        ShellCard(title = "তথ্য ব্যবস্থাপনা") {
            InfoRow(
                "শেষ ফোন-ব্যাকআপ",
                if (state.lastPhoneBackupAt == 0L) "এখনো ব্যাকআপ রাখা হয়নি"
                else bnDigits(
                    java.time.Instant.ofEpochMilli(state.lastPhoneBackupAt)
                        .atZone(java.time.ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"))
                )
            )
            GoalDivider()
            InfoRow(
                "অফলাইন অবস্থা",
                if (state.offlineMode) "অফলাইনে চলছে — তথ্য ফোনেই থাকে"
                else "অফলাইন মোড বন্ধ"
            )
            GoalDivider()
            Text(
                "🗑️ সব তথ্য মুছে নতুন করে শুরু করুন",
                color = Color(0xFFB91C1C), fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { confirmDelete = true }
                    .padding(vertical = 12.dp)
            )
        }

        // শর্তাবলি / গোপনীয়তা / সম্পর্কে
        ShellCard {
            QuickRow("Terms & Service") { legalDoc = "terms-bn.txt" }
            GoalDivider()
            QuickRow("Privacy Policy") { legalDoc = "privacy-bn.txt" }
            GoalDivider()
            Spacer(Modifier.height(10.dp))
            Text(
                "তাকওয়া™ — সংস্করণ ${bnVersion(BuildConfig.VERSION_NAME)}\n" +
                    "©আব্দুর রহিম খান। সর্বস্বত্ব সংরক্ষিত।\n" +
                    "সূর্যের ছবি: NASA SDO/AIA-র আসল আলোকচিত্র (public domain)।",
                color = palette.mut, fontSize = 13.sp, lineHeight = 20.sp
            )
        }
    }

    if (showDriveSample) {
        AlertDialog(
            onDismissRequest = { showDriveSample = false },
            title = { Text("Google Drive ব্যাকআপ", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "নমুনা প্রবাহ: Google লগইন সেটআপ সম্পন্ন হলে এখান থেকে আপনার " +
                        "নিজের Google Drive-এ ব্যাকআপ রাখা ও ফিরিয়ে আনা যাবে। " +
                        "ব্যাকআপ আপনার নিজের Drive-এই থাকবে।\n\n" +
                        "এখন ফোনে ফাইল ব্যাকআপ ব্যবহার করুন — সেটি সম্পূর্ণ চালু আছে।",
                    fontSize = 14.sp, lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showDriveSample = false }) { Text("বুঝেছি") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("সব তথ্য মুছবেন?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "প্রোফাইল, সেটিংস ও লক্ষ্যের তথ্য মুছে যাবে এবং অ্যাপ প্রথমবারের " +
                        "মতো শুরু হবে। এই কাজ ফেরানো যাবে না। আগে ব্যাকআপ রাখা ভালো।",
                    fontSize = 14.sp, lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onResetAll()
                }) { Text("মুছে ফেলুন", color = Color(0xFFB91C1C)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("বাতিল") }
            }
        )
    }

    legalDoc?.let { LegalDialog(assetName = it, onClose = { legalDoc = null }) }
}

// ------------------------------------------------------------ সাধারণ উপাদান

@Composable
fun ShellCard(
    title: String? = null,
    content: @Composable () -> Unit
) {
    val palette = shellPalette
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .border(1.5.dp, palette.line, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        if (title != null) {
            Text(title, color = palette.ink, fontSize = 16.5.sp,
                fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
fun ProgressTrack(fraction: Float, height: Int = 8) {
    val palette = shellPalette
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.chip)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF10B981), Color(0xFFD4AF37))
                    )
                )
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF047857), Color(0xFF065F46)))
            )
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun OutlineButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = shellPalette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, palette.em2, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = palette.active, fontSize = 15.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ThemeSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = shellPalette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) palette.card else Color.Transparent)
            .then(
                if (selected) Modifier.border(
                    1.5.dp, palette.gold.copy(alpha = 0.6f), RoundedCornerShape(11.dp)
                ) else Modifier
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) palette.active else palette.mut,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    sub: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val palette = shellPalette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
            Text(sub, color = palette.mut, fontSize = 12.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Color(0xFF047857),
                uncheckedTrackColor = Color(0xFFCBD5D1)
            )
        )
    }
}

@Composable
private fun QuickRow(label: String, onClick: () -> Unit) {
    val palette = shellPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.ink, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text("›", color = palette.mut, fontSize = 20.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = shellPalette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.ink, fontSize = 15.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(value, color = palette.mut, fontSize = 13.sp, textAlign = TextAlign.End)
    }
}
