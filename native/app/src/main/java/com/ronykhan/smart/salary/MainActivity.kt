package com.ronykhan.smart.salary

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.room.Room
import com.ronykhan.smart.salary.data.AppDatabase
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.migration.MigrationImporter
import com.ronykhan.smart.salary.push.PushNotifications
import com.ronykhan.smart.salary.push.SmartSalaryMessagingService
import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.taqwa.TaqwaStore
import com.ronykhan.smart.salary.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    // push ব্যানারে ট্যাপ করে এলে নোটিফিকেশন কেন্দ্র খুলবে
    private var openRoute by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRoute = routeFromPush(intent)
    }

    private fun routeFromPush(intent: Intent?): String? =
        if (intent?.hasExtra(SmartSalaryMessagingService.EXTRA_PUSH_KIND) == true)
            "notifications" else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openRoute = routeFromPush(intent)
        // FCM: channel তৈরি + token নিবন্ধন (google-services.json না
        // থাকলে নিষ্ক্রিয়; লগইন না থাকলে token জমা থাকে)
        PushNotifications.register(applicationContext)
        val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "smart-salary.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build()
        val store = ProfileStore(applicationContext)
        val taqwaStore = TaqwaStore(applicationContext)
        lifecycleScope.launch {
            // একই applicationId-তে পুরোনো Capacitor APK-এর private snapshot
            // থাকলে UI খোলার আগে একবার Native Room/Profile-এ import হয়।
            runCatching {
                MigrationImporter.importBeforeFirstNativeLaunch(
                    applicationContext, db, store)
            }
            ThemeState.name = store.theme
            setContent { SmartSalaryTheme { App(db, store, taqwaStore, openRoute) } }
        }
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
        openRoute: String? = null) {
    // Back navigation history stack: nested পেজ থেকে আগের পেজে ফেরত
    var stack by remember {
        mutableStateOf(
            if (openRoute == "notifications" && store.isLoggedIn)
                listOf("home", "notifications") else listOf("splash"))
    }
    val screen = stack.last()
    fun navigate(route: String) { stack = NavHistory.push(stack, route) }
    fun resetTo(route: String) { stack = listOf(route) }
    var showExitDialog by remember { mutableStateOf(false) }
    fun goBack() {
        when (NavHistory.backAction(stack, store.isLoggedIn)) {
            NavHistory.BackAction.POP -> stack = NavHistory.pop(stack)
            NavHistory.BackAction.EXIT_DIALOG -> showExitDialog = true
            NavHistory.BackAction.TO_LOGIN -> resetTo("login")
            NavHistory.BackAction.TO_HOME -> resetTo("home")
            NavHistory.BackAction.SYSTEM_EXIT -> showExitDialog = true
        }
    }
    // অ্যাপ খোলা অবস্থায় push ট্যাপ হলে সরাসরি নোটিফিকেশন কেন্দ্রে
    LaunchedEffect(openRoute) {
        if (openRoute == "notifications" && store.isLoggedIn &&
            stack.lastOrNull() != "notifications")
            stack = listOf("home", "notifications")
    }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val scope = rememberCoroutineScope()
    val monthPrefix = LocalDate.now().toString().substring(0, 7)
    val account = store.activeAccount
    val records by db.dailyRecordDao().month(monthPrefix, account).collectAsState(initial = emptyList())
    val allRecords by db.dailyRecordDao().all(account).collectAsState(initial = emptyList())
    val ymRecords = remember(allRecords, ym) {
        allRecords.filter { it.date.startsWith(ym.toString()) }
    }
    var profile by remember { mutableStateOf(store.load()) }
    val monthlyTotal = profile.monthlyTotal // প্রোফাইল থেকে (ডিফল্ট গ্রেড ৩ = ১৯২০০)

    // ব্যাকআপ Restore-এ pending থাকা দৈনিক রেকর্ড অ্যাপ শুরুতেই Room-এ মেশে
    // (BackupScreen onRestoreDays না পেলে pendingRestoreDaysJson-এ রেখে যায়)।
    // সফলভাবে মিশলেই pending মুছবে; ব্যর্থ হলে পরের খোলায় আবার চেষ্টা হবে।
    LaunchedEffect(account) {
        if (account.isNotBlank()) runCatching {
            // পুরোনো অ্যাপের একাধিক account snapshot থাকলে প্রথমবার account
            // সক্রিয় হওয়ার সময় তার নিজস্ব Room records import হয়।
            MigrationImporter.importAccount(appContext, db, store, account)
            db.dailyRecordDao().claimLegacy(account)
            db.prayerDao().claimLegacyPrayer(account)
            db.prayerDao().claimLegacyQada(account)
        }
        val pending = store.pendingRestoreDaysJson
        if (pending.isNotBlank()) {
            runCatching {
                val days = SyncManager.parseDayPayload(JSONArray(pending))
                days.forEach { r ->
                    store.removeDeletedDay(r.date)
                    store.stampDayUpdated(r.date)
                    db.dailyRecordDao().upsert(r.copy(accountKey = account))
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

    // Android ব্যাক: history stack ধরে আগের পেজে; হোমে exit
    // নিশ্চিতকরণ; login থেকে unauthenticated home কখনো নয়।
    BackHandler(enabled = screen != "splash") {
        if (showExitDialog) showExitDialog = false else goBack()
    }
    if (showExitDialog) {
        val activity = appContext as? android.app.Activity
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            text = { Text("আপনি কি অ্যাপ থেকে বের হতে চান?") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false; activity?.finish()
                }) { Text("হ্যাঁ") }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("না")
                }
            }
        )
    }

    when (screen) {
        "splash" -> SplashScreen(
            onEnter = { resetTo(if (store.isLoggedIn) "home" else "login") }
        )
        // সংরক্ষণে স্ক্রিন বদল নয় — মূল inputView-এর মতো একই পেজে থাকে,
        // records flow হালনাগাদ হয়ে ক্যালেন্ডার/সারাংশ সঙ্গে সঙ্গে বদলায়।
        "input" -> DailyInputScreen(monthlyTotal,
            onSave = { r ->
                store.removeDeletedDay(r.date)
                store.stampDayUpdated(r.date)
                scope.launch { db.dailyRecordDao().upsert(r.copy(accountKey = account)) }
            },
            onBack = { goBack() },
            records = allRecords,
            onDelete = { d ->
                store.addDeletedDay(d)
                scope.launch { db.dailyRecordDao().delete(d, account) }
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
            onBack = { goBack() })
        "salary" -> SalaryStructureScreen(monthlyTotal,
            onSaved = { onStructureSaved(it) },
            onBack = { goBack() })
        "calculator" -> SalaryCalculatorScreen { goBack() }
        "month" -> MonthSummaryScreen(records, monthlyTotal,
            onDelete = { d -> store.addDeletedDay(d); scope.launch { db.dailyRecordDao().delete(d, account) } },
            onBack = { goBack() })
        "leave" -> LeaveScreen(ymRecords, ym, { ym = it }, { goBack() },
            allRecords = allRecords)
        "history" -> HistoryScreen(allRecords, monthlyTotal,
            onOpenMonth = { ym = it; navigate("report") }, onBack = { goBack() })
        "payslip" -> PayslipScreen(ymRecords, monthlyTotal, ym, { ym = it },
            employeeName = profile.name.ifEmpty { profile.ename },
            onBack = { goBack() },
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
            onOpenInput = { navigate("input") },
            onOpenHistory = { navigate("history") })
        "report" -> ReportScreen(ymRecords, monthlyTotal, ym, { ym = it },
            { goBack() }, allRecords = allRecords)
        "login" -> LoginScreen(store, onDone = {
            profile = store.load(); resetTo("home")
            // লগইনের পর এই ফোনের FCM token এই অ্যাকাউন্টে নিবন্ধন
            PushNotifications.register(appContext)
        },
            onBack = { goBack() })
        "profile" -> ProfileScreen(store, onSaved = { profile = it },
            onBack = { goBack() })
        "settings" -> SettingsScreen(store, onBack = { goBack() },
            onLogout = { resetTo("login") })
        "notifications" -> NotificationCenterScreen(store) { goBack() }
        "taqwa" -> TaqwaScreen(db, taqwaStore) { goBack() }
        "admin" -> AdminScreen { goBack() }
        "guide" -> GuideScreen { goBack() }
        "backup" -> BackupScreen(store, allRecords.size,
            onSync = { onResult ->
                scope.launch {
                    val token = store.token()
                    if (token == null) { onResult("আগে লগইন করুন"); return@launch }
                    try {
                        // PR #112 conflict preserve: আগে সার্ভারের অবস্থা
                        // দেখে নতুন সম্পাদনা overwritten না করে আপলোড,
                        // তারপর preserveLocal নিয়মে ডাউনলোড মেশানো।
                        val merged = withContext(Dispatchers.IO) {
                            val pendingDeleted = store.pendingDeletedDays()
                            val deletedAt = store.deletedDayAt()
                            val localUpdatedAt = store.dayUpdatedAt()
                            val local = allRecords.map {
                                SyncManager.SyncedDay(it, localUpdatedAt[it.date] ?: 0L) }
                            val remoteBefore = SyncManager.syncedDaysFromState(
                                com.ronykhan.smart.salary.net.ApiClient
                                    .syncState(token))
                            val plan = SyncManager.planDayUpload(
                                local, remoteBefore, pendingDeleted, deletedAt,
                                System.currentTimeMillis())
                            val res = SyncManager.uploadDayPlan(token, plan)
                            val remote = SyncManager.syncedDaysFromState(res)
                            val result = SyncManager.mergeDownloadedDays(
                                local, remote, pendingDeleted, deletedAt,
                                store.syncSnapshotDayAt())
                            store.clearDeletedDays(pendingDeleted)
                            store.saveSyncSnapshotDayAt(
                                remote.associate { it.record.date to it.updatedAt })
                            store.replaceDayUpdatedAt(result.upsert.associate {
                                it.record.date to it.updatedAt })
                            result
                        }
                        merged.upsert.forEach {
                            db.dailyRecordDao().upsert(
                                it.record.copy(accountKey = account)) }
                        merged.deleteDates.forEach {
                            db.dailyRecordDao().delete(it, account) }
                        store.lastSyncAt = LocalDateTime.now().toString().substring(0, 16)
                            .replace("T", " ")
                        onResult("সিঙ্ক সম্পন্ন: সার্ভার থেকে ${merged.upsert.size} দিনের রেকর্ড মিশেছে")
                    } catch (e: Exception) {
                        onResult("সিঙ্ক হয়নি (অফলাইন?): ${e.message} — ফোনের ডাটা অক্ষত আছে")
                    }
                }
            },
            onLogin = { navigate("login") },
            onLogout = { resetTo("login") }, onBack = { goBack() },
            records = allRecords,
            onRestoreDays = { days ->
                scope.launch {
                    days.forEach { r ->
                        store.removeDeletedDay(r.date)
                        store.stampDayUpdated(r.date)
                        db.dailyRecordDao().upsert(r.copy(accountKey = account))
                    }
                }
            })
        else -> HomeScreen(
            profile = profile,
            records = records,
            monthlyTotal = monthlyTotal,
            onNavigate = { route -> navigate(route) }
        )
    }
}
