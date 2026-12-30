package com.ronykhan.smart.salary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.room.Room
import com.ronykhan.smart.salary.data.AppDatabase
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.salary.SalaryStructureData
import com.ronykhan.smart.salary.taqwa.TaqwaStore
import com.ronykhan.smart.salary.taqwa.PrayerAlarmScheduler
import com.ronykhan.smart.salary.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "smart-salary.db")
            .addMigrations(AppDatabase.MIGRATION_1_2).build()
        val store = ProfileStore(applicationContext)
        val taqwaStore = TaqwaStore(applicationContext)
        ThemeState.name = store.theme
        PrayerAlarmScheduler.scheduleAll(applicationContext)
        setContent { SmartSalaryTheme { App(db, store, taqwaStore,
            startRoute = intent.getStringExtra("openRoute").orEmpty()) } }
    }
}

/*
 * Route নাম (বিদ্যমানগুলো অপরিবর্তিত, নতুন: splash/hub/calculator/notifications):
 *   splash    — পরিচিতি স্ক্রিন; "প্রবেশ করুন" → সেশন থাকলে home, নইলে login
 *               (মূল startApp() হুবহু)
 *   home      — হোম (ui/HomeScreens.kt)
 *   input     — দৈনিক ইনপুট        hub       — বেতন ব্যবস্থাপনা হাব
 *   salary    — বেতন কাঠামো        calculator— বেতন হিসাব (গ্রেড)
 *   leave     — ছুটির হিসাব         report    — রিপোর্ট
 *   backup    — ব্যাকআপ             settings  — সেটিংস
 *   admin     — অ্যাডমিন প্যানেল     guide     — অ্যাপ ব্যবহার নির্দেশিকা
 *   taqwa     — তাকওয়া              profile   — প্রোফাইল
 *   payslip   — পে স্লিপ            history   — বেতন ইতিহাস
 *   month     — মাসের সারাংশ        login     — লগইন
 *   notifications — নোটিফিকেশন কেন্দ্র (সেটিংস থেকেও পৌঁছানো যায়)
 */
@Composable
fun App(db: AppDatabase, store: ProfileStore, taqwaStore: TaqwaStore,
        startRoute: String = "") {
    val context = androidx.compose.ui.platform.LocalContext.current
    var profile by remember { mutableStateOf(store.load()) }
    var loginUsername by remember { mutableStateOf("") }
    var initialRoutePending by remember { mutableStateOf(startRoute == "taqwa") }
    var screen by remember { mutableStateOf(if (startRoute == "taqwa") "switching" else "splash") }
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val scope = rememberCoroutineScope()
    var activeDb by remember { mutableStateOf(db) }

    // প্রতিটি অ্যাকাউন্টের জন্য আলাদা Room database; পুরোনো smart-salary.db
    // প্রথম লগইন করা অ্যাকাউন্টের সঙ্গেই যুক্ত থাকে।
    LaunchedEffect(profile.username) {
        val user = profile.username.trim().lowercase()
        val ownerPrefs = context.getSharedPreferences("smart_salary_database_owner",
            android.content.Context.MODE_PRIVATE)
        val legacyOwner = ownerPrefs.getString("legacy_owner", "").orEmpty()
        val databaseName = when {
            user.isBlank() -> "smart-salary.db"
            legacyOwner.isBlank() -> {
                ownerPrefs.edit().putString("legacy_owner", user).apply()
                "smart-salary.db"
            }
            legacyOwner == user -> "smart-salary.db"
            else -> "smart-salary-${ProfileStore.sha256(user).take(24)}.db"
        }
        activeDb = if (databaseName == "smart-salary.db") db else
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, databaseName)
                .addMigrations(AppDatabase.MIGRATION_1_2).build()
        if (screen == "switching") screen = if (initialRoutePending) "taqwa" else "home"
        initialRoutePending = false
    }

    val monthPrefix = LocalDate.now().toString().substring(0, 7)
    val records by activeDb.dailyRecordDao().month(monthPrefix).collectAsState(initial = emptyList())
    val allRecords by activeDb.dailyRecordDao().all().collectAsState(initial = emptyList())
    val ymRecords = allRecords.filter { it.date.startsWith(ym.toString()) }
    val monthlyTotal = profile.monthlyTotal // প্রোফাইল থেকে (ডিফল্ট গ্রেড ৩ = ১৯২০০)

    // প্রতিটি অ্যাকাউন্টের বেতন কাঠামো আলাদা; প্রোফাইলের ভাতা প্রথমবার seed হয়।
    LaunchedEffect(profile.username, profile.basic, profile.house, profile.medical,
        profile.travel, profile.food, profile.adj, profile.attB, profile.shiftB) {
        if (profile.username.isNotBlank()) {
            val salaryStore = SalaryStore(context)
            if (salaryStore.loadStructure() == null &&
                listOf(profile.basic, profile.house, profile.medical, profile.travel, profile.food)
                    .any { it > 0.0 }) {
                salaryStore.saveStructure(SalaryStructureData(
                    basic = profile.basic, house = profile.house, medical = profile.medical,
                    travel = profile.travel, food = profile.food, adj = profile.adj,
                    attB = profile.attB, shiftB = profile.shiftB,
                    fundDed = profile.fundDed, busDed = profile.busDed,
                    festivalBonus = profile.festivalBonus,
                    festivalMonths = profile.festivalMonths
                ))
            }
        }
    }

    // ব্যাকআপ Restore-এ pending থাকা দৈনিক রেকর্ড অ্যাপ শুরুতেই Room-এ মেশে
    // (BackupScreen onRestoreDays না পেলে pendingRestoreDaysJson-এ রেখে যায়)।
    // সফলভাবে মিশলেই pending মুছবে; ব্যর্থ হলে পরের খোলায় আবার চেষ্টা হবে।
    LaunchedEffect(activeDb, store.pendingRestoreDaysJson) {
        val pending = store.pendingRestoreDaysJson
        if (pending.isNotBlank()) {
            runCatching {
                val days = SyncManager.parseDayPayload(JSONArray(pending))
                days.forEach { r ->
                    store.removeDeletedDay(r.date)
                    activeDb.dailyRecordDao().upsert(r)
                }
                store.pendingRestoreDaysJson = ""
            }
        }
    }

    // বেতন কাঠামো সংরক্ষণে মাসিক মোট প্রোফাইলে হালনাগাদ (হোম/হিসাবে সঙ্গে সঙ্গে)
    fun onStructureSaved(total: Double) {
        if (total > 0 && total != profile.monthlyTotal) {
            profile = profile.copy(monthlyTotal = total)
            store.save(profile)
        }
    }

    // Android ব্যাক: সাব-স্ক্রিন থেকে হোমে (মূল history আচরণের সরল রূপ)
    BackHandler(enabled = screen != "home" && screen != "splash" && screen != "switching") { screen = "home" }

    when (screen) {
        "splash" -> SplashScreen(
            onEnter = { screen = if (store.isLoggedIn) "home" else "login" }
        )
        // সংরক্ষণে স্ক্রিন বদল নয় — মূল inputView-এর মতো একই পেজে থাকে,
        // records flow হালনাগাদ হয়ে ক্যালেন্ডার/সারাংশ সঙ্গে সঙ্গে বদলায়।
        "input" -> DailyInputScreen(monthlyTotal,
            onSave = { r ->
                store.removeDeletedDay(r.date)
                scope.launch { activeDb.dailyRecordDao().upsert(r) }
            },
            onBack = { screen = "home" },
            records = allRecords,
            onDelete = { d ->
                store.addDeletedDay(d)
                scope.launch { activeDb.dailyRecordDao().delete(d) }
            })
        "hub" -> SalaryHubScreen(
            monthlyTotal = monthlyTotal,
            allRecords = allRecords,
            employeeName = profile.name.ifEmpty { profile.ename },
            designation = profile.desig,
            employeeId = profile.employeeCode,
            company = profile.company,
            grade = profile.grade,
            doj = profile.doj,
            onStructureSaved = { onStructureSaved(it) },
            onBack = { screen = "home" })
        "salary" -> SalaryStructureScreen(monthlyTotal,
            onSaved = { onStructureSaved(it) },
            onBack = { screen = "home" })
        "calculator" -> SalaryCalculatorScreen { screen = "home" }
        "month" -> MonthSummaryScreen(records, monthlyTotal,
            onDelete = { d -> store.addDeletedDay(d); scope.launch { activeDb.dailyRecordDao().delete(d) } },
            onBack = { screen = "home" })
        "leave" -> LeaveScreen(ymRecords, ym, { ym = it }, { screen = "home" },
            allRecords = allRecords)
        "history" -> HistoryScreen(allRecords, monthlyTotal,
            onOpenMonth = { ym = it; screen = "report" }, onBack = { screen = "home" })
        "payslip" -> PayslipScreen(ymRecords, monthlyTotal, ym, { ym = it },
            employeeName = profile.name.ifEmpty { profile.ename },
            onBack = { screen = "home" },
            allRecords = allRecords,
            designation = profile.desig,
            employeeId = profile.employeeCode,
            company = profile.company,
            grade = profile.grade,
            doj = profile.doj,
            division = profile.div,
            department = profile.dept,
            section = profile.sec,
            unitFloor = listOf(profile.unit, profile.floor)
                .filter { it.isNotBlank() }.joinToString(" / "),
            line = profile.line,
            onOpenInput = { screen = "input" },
            onOpenHistory = { screen = "history" })
        "report" -> ReportScreen(ymRecords, monthlyTotal, ym, { ym = it },
            { screen = "home" }, allRecords = allRecords)
        "login" -> LoginScreen(store, initialUsername = loginUsername, onDone = {
                val next = store.load()
                val changedAccount = !next.username.equals(profile.username, ignoreCase = true)
                profile = next
                loginUsername = ""
                screen = if (changedAccount) "switching" else "home"
            },
            onBack = { screen = "home" })
        "profile" -> ProfileScreen(store, onSaved = { profile = it },
            onBack = { screen = "home" }, onManageAccounts = { screen = "accounts" })
        "accounts" -> AccountManageContent(store,
            onSwitch = { username ->
                store.rememberCurrentAccountSession()
                if (store.activateAccount(username)) {
                    val changedAccount = !username.equals(profile.username, ignoreCase = true)
                    profile = store.load(); screen = if (changedAccount) "switching" else "home"
                } else {
                    loginUsername = username
                    screen = "login"
                }
            },
            onAddAccount = { store.rememberCurrentAccountSession(); loginUsername = ""; screen = "login" },
            onLogout = { store.rememberCurrentAccountSession(); store.clearToken(); loginUsername = profile.username; screen = "login" })
        "settings" -> SettingsScreen(store) { screen = "home" }
        "notifications" -> NotificationCenterScreen(store) { screen = "home" }
        "taqwa" -> TaqwaScreen(activeDb, taqwaStore) { screen = "home" }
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
                        downloaded.forEach { activeDb.dailyRecordDao().upsert(it) }
                        store.lastSyncAt = LocalDateTime.now().toString().substring(0, 16)
                            .replace("T", " ")
                        onResult("সিঙ্ক সম্পন্ন: সার্ভার থেকে ${downloaded.size} দিনের রেকর্ড মিশেছে")
                    } catch (e: Exception) {
                        onResult("সিঙ্ক হয়নি (অফলাইন?): ${e.message} — ফোনের ডাটা অক্ষত আছে")
                    }
                }
            },
            onLogin = { screen = "login" }, onBack = { screen = "home" },
            records = allRecords,
            onRestoreDays = { days ->
                scope.launch {
                    days.forEach { r ->
                        store.removeDeletedDay(r.date)
                        activeDb.dailyRecordDao().upsert(r)
                    }
                }
            })
        "switching" -> Box(Modifier.fillMaxSize(),
            contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Text("অ্যাকাউন্টের তথ্য নিরাপদে খুলছে…")
        }
        else -> HomeScreen(
            profile = profile,
            records = records,
            monthlyTotal = monthlyTotal,
            onNavigate = { route -> screen = route }
        )
    }
}
