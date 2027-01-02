package com.ronykhan.taqwa.feature.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.backup.TaqwaBackup
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * “আমি” পেজের backup অংশ — ফোনে JSON backup তৈরি ও ফেরত আনা।
 * “আমি” পেজ শুধু এই composable বসালেই হবে:
 * `TaqwaBackupSection(store, db)`।
 * এখানে মাজহাব সেটিংস নেই (মালিকের নির্দেশ অনুযায়ী)।
 */
@Composable
fun TaqwaBackupSection(store: TaqwaStore, db: TaqwaDatabase) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }

    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = try {
                val json = withContext(Dispatchers.IO) {
                    TaqwaBackup.exportJson(store, db)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("ফাইল খোলা যায়নি।")
                }
                "Backup সংরক্ষণ হয়েছে।"
            } catch (e: Exception) {
                "Backup হয়নি: ${e.message ?: "অজানা সমস্যা"}"
            }
        }
    }

    val openDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("ফাইল পড়া যায়নি।")
                }
                val result = withContext(Dispatchers.IO) {
                    TaqwaBackup.restoreJson(json, store, db)
                }
                "Backup ফেরত এসেছে: নামাজ রেকর্ড ${result.prayerRecords}টি, " +
                    "কাজা ${result.qadaRecords}টি, সেটিংস ${result.prefsKeys}টি।"
            } catch (e: Exception) {
                "Restore হয়নি: ${e.message ?: "অজানা সমস্যা"}"
            }
        }
    }

    GoldCard {
        Text("Backup ও Restore", color = TGold, fontSize = 17.sp,
            fontWeight = FontWeight.Bold)
        Text(
            "নামাজের হিসাব, কাজা, সেটিংস, মসজিদ ও তালিমের তথ্য " +
                "একটি JSON ফাইলে ফোনে সংরক্ষণ করুন; নতুন ফোনে সেই ফাইল " +
                "থেকে ফেরত আনুন।",
            color = TMuted, fontSize = 13.sp
        )
        GoldButton("Backup ফাইল তৈরি করুন") {
            createDoc.launch(TaqwaBackup.suggestedFileName())
        }
        GoldOutlineButton("Backup ফাইল থেকে ফেরত আনুন") {
            openDoc.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        if (status.isNotEmpty()) {
            Text(status, color = TText, fontSize = 13.sp)
        }
    }
}
