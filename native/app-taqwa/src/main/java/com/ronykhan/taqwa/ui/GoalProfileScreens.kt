package com.ronykhan.taqwa.ui

import android.content.Intent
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
import java.time.format.DateTimeFormatter

// লক্ষ্য: মূল অ্যাপের লক্ষ্য নির্ধারণ (GoalsScreen) — খোলসের আলাদা
// নিজের লক্ষ্য-কাজ (যিকির/দুরুদ গণনা, সাপ্তাহিক চার্ট) মুছে ফেলা হয়েছে।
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
 * ফোনে ব্যাকআপ ও পুনরুদ্ধার, থিম, বিদ্যমান মেন্যুর দ্রুত প্রবেশ,
 * তথ্য ব্যবস্থাপনা, শর্তাবলি/গোপনীয়তা/সম্পর্কে।
 * নিজে যোগ করা মৃত সুইচ (নোটিফিকেশন/হাদিস/শব্দ/ভাইব্রেশন/অফলাইন/
 * স্বয়ংক্রিয় ব্যাকআপ), ভাষা/লেখার আকার ও Drive নমুনা প্রবাহ মুছে ফেলা হয়েছে;
 * নামাজের সেটিংস মূল অ্যাপের সেটিংস পেজেই আছে।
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

        // সেটিংস — মূল অ্যাপের নামাজ সময় ও হিসাব সেটিংস
        ShellCard(title = "সেটিংস") {
            QuickRow("⚙ নামাজ সময় ও হিসাব সেটিংস") { onTile("settings") }
            GoalDivider()
            QuickRow("📍 নামাজের স্থান নির্বাচন") { onLocation() }
        }

        // দ্রুত সুবিধা
        ShellCard(title = "দ্রুত সুবিধা") {
            QuickRow("🕰️ নামাজের সময়সূচী") { onTile("alarm") }
            GoalDivider()
            QuickRow("🧭 কিবলা কম্পাস") { onTile("qibla") }
            GoalDivider()
            QuickRow("🎯 লক্ষ্য নির্ধারণ") { onGoal() }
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
