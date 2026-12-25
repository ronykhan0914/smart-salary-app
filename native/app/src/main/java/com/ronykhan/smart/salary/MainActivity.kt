package com.ronykhan.smart.salary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import com.ronykhan.smart.salary.data.AppDatabase
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.taqwa.TaqwaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import com.ronykhan.smart.salary.salary.MonthSummary
import com.ronykhan.smart.salary.ui.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "smart-salary.db")
            .addMigrations(AppDatabase.MIGRATION_1_2).build()
        val store = ProfileStore(applicationContext)
        val taqwaStore = TaqwaStore(applicationContext)
        ThemeState.name = store.theme
        setContent { SmartSalaryTheme { App(db, store, taqwaStore) } }
    }
}

val MENU = listOf(
    "দৈনিক ইনপুট", "বেতন ব্যবস্থাপনা", "ছুটির হিসাব", "রিপোর্ট",
    "পে-স্লিপ", "বেতন ইতিহাস",
    "প্রোফাইল", "ব্যাকআপ", "সেটিংস", "লগইন", "অ্যাডমিন প্যানেল", "অ্যাপ গাইড", "তাকওয়া"
)

@Composable
fun App(db: AppDatabase, store: ProfileStore, taqwaStore: TaqwaStore) {
    var screen by remember { mutableStateOf("home") }
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val scope = rememberCoroutineScope()
    val monthPrefix = LocalDate.now().toString().substring(0, 7)
    val records by db.dailyRecordDao().month(monthPrefix).collectAsState(initial = emptyList())
    val allRecords by db.dailyRecordDao().all().collectAsState(initial = emptyList())
    val ymRecords = allRecords.filter { it.date.startsWith(ym.toString()) }
    var profile by remember { mutableStateOf(store.load()) }
    val monthlyTotal = profile.monthlyTotal // প্রোফাইল থেকে (ডিফল্ট গ্রেড ৩ = ১৯২০০)
    when (screen) {
        "input" -> DailyInputScreen(monthlyTotal,
            onSave = { r -> store.removeDeletedDay(r.date); scope.launch { db.dailyRecordDao().upsert(r) }; screen = "month" },
            onBack = { screen = "home" })
        "salary" -> SalaryStructureScreen { screen = "home" }
        "month" -> MonthSummaryScreen(records, monthlyTotal,
            onDelete = { d -> store.addDeletedDay(d); scope.launch { db.dailyRecordDao().delete(d) } },
            onBack = { screen = "home" })
        "leave" -> LeaveScreen(ymRecords, ym, { ym = it }) { screen = "home" }
        "history" -> HistoryScreen(allRecords, monthlyTotal,
            onOpenMonth = { ym = it; screen = "report" }, onBack = { screen = "home" })
        "payslip" -> PayslipScreen(ymRecords, monthlyTotal, ym, { ym = it },
            employeeName = profile.name) { screen = "home" }
        "report" -> ReportScreen(ymRecords, monthlyTotal, ym, { ym = it }) { screen = "home" }
        "login" -> LoginScreen(store, onDone = { profile = store.load(); screen = "home" },
            onBack = { screen = "home" })
        "profile" -> ProfileScreen(store, onSaved = { profile = it },
            onBack = { screen = "home" })
        "settings" -> SettingsScreen(store) { screen = "home" }
        "taqwa" -> TaqwaScreen(db, taqwaStore) { screen = "home" }
        "admin" -> AdminScreen { screen = "home" }
        "guide" -> GuideScreen { screen = "home" }
        "backup" -> BackupScreen(store, allRecords.size,
            onSync = { onResult ->
                scope.launch {
                    val token = store.token()
                    if (token == null) { onResult("আগে লগইন করুন"); return@launch }
                    try {
                        val downloaded = withContext(Dispatchers.IO) {
                            val pendingDeleted = store.pendingDeletedDays()
                            val res = SyncManager.uploadDays(token, allRecords, pendingDeleted)
                            store.clearDeletedDays(pendingDeleted)
                            SyncManager.daysFromState(res)
                        }
                        downloaded.forEach { db.dailyRecordDao().upsert(it) }
                        store.lastSyncAt = LocalDateTime.now().toString().substring(0, 16)
                            .replace("T", " ")
                        onResult("সিঙ্ক সম্পন্ন: সার্ভার থেকে ${downloaded.size} দিনের রেকর্ড মিশেছে")
                    } catch (e: Exception) {
                        onResult("সিঙ্ক হয়নি (অফলাইন?): ${e.message} — ফোনের ডাটা অক্ষত আছে")
                    }
                }
            },
            onLogin = { screen = "login" }, onBack = { screen = "home" })
        else -> HomeScreen(records.size,
            MonthSummary.summarize(records, monthlyTotal).estimatedPay) { title ->
            screen = when (title) {
                "দৈনিক ইনপুট" -> "input"
                "বেতন ব্যবস্থাপনা" -> "salary"
                "রিপোর্ট" -> "report"
                "ছুটির হিসাব" -> "leave"
                "পে-স্লিপ" -> "payslip"
                "বেতন ইতিহাস" -> "history"
                "প্রোফাইল" -> "profile"
                "ব্যাকআপ" -> "backup"
                "সেটিংস" -> "settings"
                "লগইন" -> "login"
                "তাকওয়া" -> "taqwa"
                "অ্যাডমিন প্যানেল" -> "admin"
                "অ্যাপ গাইড" -> "guide"
                else -> "home"
            }
        }
    }
}

@Composable
fun HomeScreen(recordCount: Int, estimatedPay: Double, onMenu: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, Card)))
            .padding(16.dp)
    ) {
        Text("Smart Salary", color = Mint, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("বেতন, হাজিরা ও ওভারটাইমের হিসাব", color = TextMuted, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Card),
            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("এই মাসের আনুমানিক প্রাপ্য (দৈনিক ইনপুট $recordCount দিন)", color = TextMuted)
                Text("৳${"%.2f".format(estimatedPay)}", color = TextMain,
                    fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(MENU) { title ->
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.clickable { onMenu(title) }) {
                    Text(title, color = TextMain, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("© আব্দুর রহিম খান", color = TextMuted, fontSize = 12.sp)
    }
}
