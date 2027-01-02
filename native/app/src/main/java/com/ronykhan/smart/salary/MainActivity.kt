package com.ronykhan.smart.salary

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.delay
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
            BackgroundState.pattern = validBgPattern(store.backgroundPattern)
            BackgroundState.design = validBgDesign(store.backgroundDesign)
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
                // মূল applyBk: day প্রতিস্থাপন (merge নয়) — ব্যাকআপে
                // না থাকা দিন ফিরে আসবে না।
                val days = SyncManager.parseDayPayload(JSONArray(pending))
                val keep = days.map { it.date }.toSet()
                allRecords.filter { it.date !in keep }
                    .forEach { store.addDeletedDay(it.date) }
                db.dailyRecordDao().deleteAll(account)
                days.forEach { r ->
                    store.removeDeletedDay(r.date)
                    store.stampDayUpdated(r.date)
                    db.dailyRecordDao().upsert(r.copy(accountKey = account))
                }
                store.pendingRestoreDaysJson = ""
            }
        }
    }

    // বেতন কাঠামো সংরক্ষণে পুরো কাঠামো প্রোফাইলে হালনাগাদ
    // (মূল getU মিশ্রণ: sync/backup-এ পুরোনো basic/ভাতা যাবে না)
    fun onStructureSaved(total: Double) {
        val structure = com.ronykhan.smart.salary.salary
            .SalaryStore(appContext).loadStructure()
        profile = if (structure != null) profile.copy(
            monthlyTotal = structure.total,
            basic = structure.basic, house = structure.house,
            medical = structure.medical, travel = structure.travel,
            food = structure.food, adj = structure.adj,
            attB = structure.attB, shiftB = structure.shiftB,
            festivalBonus = structure.festivalBonus,
            festivalMonths = structure.festivalMonths,
            fundDed = structure.fundDed, busDed = structure.busDed,
            arrears = structure.arrears, relativeDed = structure.relativeDed,
            loan = structure.loan, qsDed = structure.qsDed,
            advance = structure.advance, incomeTax = structure.incomeTax,
            stamp = structure.stamp, unpaidDed = structure.unpaidDed,
            maternityAdjustment = structure.maternityAdjustment,
            extraComponents = structure.extraComponents)
        else if (total > 0) profile.copy(monthlyTotal = total)
        else profile
        store.save(profile)
    }


    // ===== পূর্ণ sync (Batch 3): rec/leave/calendarHolidays/photo/idCard/
    // fund/profile + day, আপলোড+ডাউনলোড merge (মূল cloudSync হুবহু entity) =====
    var syncBusy by remember { mutableStateOf(false) }
    suspend fun fullSync(): String {
        val token = store.token() ?: return "আগে লগইন করুন"
        if (syncBusy) return "সিঙ্ক চলছে…"
        syncBusy = true
        try {
            val salaryStore = com.ronykhan.smart.salary.salary.SalaryStore(appContext)
            val merged = withContext(Dispatchers.IO) {
                val remoteState = com.ronykhan.smart.salary.net.ApiClient
                    .syncState(token)
                fun remote(entity: String) =
                    SyncManager.entityFromState(remoteState, entity)
                // ডাউনলোড merge: স্থানীয় অফলাইন সম্পাদনা হারায় না
                val recMerged = SyncManager.mergeRec(
                    salaryStore.exportMonthlyJson(), remote("rec"))
                val leaveMerged = SyncManager.mergeLeave(
                    salaryStore.exportLeaveJson(), remote("leave"))
                val calMerged = SyncManager.mergeCalendarHolidays(
                    salaryStore.exportCalendarHolidaysJson(),
                    remote("calendarHolidays") as? org.json.JSONObject)
                val fundMerged = SyncManager.mergeFund(
                    salaryStore.exportFundJson(),
                    remote("fund") as? org.json.JSONObject)
                val photoMerged = SyncManager.mergeMedia(
                    store.photoUri.takeIf { it.startsWith("data:") },
                    remote("photo"))
                val idCardMerged = SyncManager.mergeMedia(
                    store.idCardUri.takeIf { it.startsWith("data:") },
                    remote("idCard"))
                // day: বিদ্যমান conflict-preserve পরিকল্পনা
                val pendingDeleted = store.pendingDeletedDays()
                val deletedAt = store.deletedDayAt()
                val localUpdatedAt = store.dayUpdatedAt()
                val localDays = allRecords.map {
                    SyncManager.SyncedDay(it, localUpdatedAt[it.date] ?: 0L) }
                val remoteDays = SyncManager.syncedDaysFromState(remoteState)
                val plan = SyncManager.planDayUpload(
                    localDays, remoteDays, pendingDeleted, deletedAt,
                    System.currentTimeMillis())
                // আপলোড: core entity ৩টি করে, media আলাদা (মূল cloudSync ক্রম)
                val profileJson = store.profileJson(store.load(),
                    SyncManager.nightTiffinRulesJson(
                        salaryStore.loadStructure()?.nightTiffinRules),
                    salaryStore.loadStructure())
                val core = mutableListOf<org.json.JSONObject>()
                core.add(SyncManager.operation("rec", recMerged))
                core.add(SyncManager.operation("leave", leaveMerged))
                core.add(SyncManager.operation("calendarHolidays", calMerged))
                core.add(SyncManager.operation("fund", fundMerged))
                core.add(SyncManager.operation("profile", profileJson))
                val dayPayload = org.json.JSONObject()
                    .put("items", SyncManager.syncedDayPayload(plan.send))
                    .put("deletedKeys", JSONArray(plan.deletedKeys))
                    .put("deletedAt", plan.deletedAt)
                core.add(SyncManager.operation("day", dayPayload))
                var result: org.json.JSONObject? = null
                core.chunked(3).forEach { batch ->
                    val ops = JSONArray(); batch.forEach { ops.put(it) }
                    result = com.ronykhan.smart.salary.net.ApiClient
                        .syncOperations(token, ops)
                }
                listOf("photo" to photoMerged, "idCard" to idCardMerged)
                    .forEach { (entity, value) ->
                        if (value != null) {
                            result = com.ronykhan.smart.salary.net.ApiClient
                                .syncOperations(token, JSONArray().put(
                                    SyncManager.operation(entity, value)))
                        }
                    }
                // সার্ভারের চূড়ান্ত state আবার merge করে স্থানীয়তে প্রয়োগ
                val finalState = result ?: remoteState
                val dayResult = SyncManager.mergeDownloadedDays(
                    localDays, SyncManager.syncedDaysFromState(finalState),
                    pendingDeleted, deletedAt, store.syncSnapshotDayAt())
                store.clearDeletedDays(pendingDeleted)
                store.saveSyncSnapshotDayAt(
                    SyncManager.syncedDaysFromState(finalState)
                        .associate { it.record.date to it.updatedAt })
                store.replaceDayUpdatedAt(dayResult.upsert.associate {
                    it.record.date to it.updatedAt })
                // সব entity স্থানীয়তে প্রয়োগ (restore-এর মতোই)
                salaryStore.restoreMonthlyJson(
                    SyncManager.mergeRec(recMerged,
                        SyncManager.entityFromState(finalState, "rec")).toString())
                salaryStore.restoreLeaveJson(
                    SyncManager.mergeLeave(leaveMerged,
                        SyncManager.entityFromState(finalState, "leave")).toString())
                salaryStore.restoreCalendarHolidaysJson(
                    SyncManager.mergeCalendarHolidays(calMerged,
                        SyncManager.entityFromState(finalState, "calendarHolidays")
                            as? org.json.JSONObject).toString())
                salaryStore.restoreFundJson(fundMerged.toString())
                if (photoMerged != null && store.photoUri.isBlank())
                    store.photoUri = photoMerged
                if (idCardMerged != null && store.idCardUri.isBlank())
                    store.idCardUri = idCardMerged
                dayResult
            }
            merged.upsert.forEach {
                db.dailyRecordDao().upsert(it.record.copy(accountKey = account)) }
            merged.deleteDates.forEach {
                db.dailyRecordDao().delete(it, account) }
            store.lastSyncAt = LocalDateTime.now().toString().substring(0, 16)
                .replace("T", " ")
            return "সিঙ্ক সম্পন্ন: সব তথ্য (বেতন, ছুটি, ছুটির ক্যালেন্ডার, " +
                "ছবি, আইডি কার্ড) মিশেছে"
        } catch (e: Exception) {
            return "সিঙ্ক হয়নি (অফলাইন?): ${e.message} — ফোনের ডাটা অক্ষত আছে"
        } finally {
            syncBusy = false
        }
    }

    // পরিবর্তনে auto sync (debounce ৩ সেকেন্ড): রেকর্ড/প্রোফাইল বদলালে বা
    // পেজ বদলালে; লগইন না থাকলে নয়। একই signature বারবার পাঠানো হয় না।
    LaunchedEffect(allRecords, profile, screen, account) {
        if (!store.isLoggedIn || account.isBlank() ||
            screen == "splash" || screen == "login") return@LaunchedEffect
        delay(3000)
        val signature = (allRecords.size.toString() + ":" +
            allRecords.sumOf { it.overtimeHours } + ":" +
            profile.monthlyTotal + ":" + account)
        val prefs = appContext.getSharedPreferences(
            "smart_salary_profile", android.content.Context.MODE_PRIVATE)
        if (prefs.getString("last_auto_sync_sig", "") == signature &&
            screen != "backup") return@LaunchedEffect
        fullSync()
        prefs.edit().putString("last_auto_sync_sig", signature).apply()
    }

    // Android ব্যাক (রনির সংশোধন): প্রতিটি স্ক্রিন থেকে ঠিক একধাপ
    // পিছনে; হোম/login/splash-এ বের হওয়ার সতর্কবার্তা — হ্যাঁ দিলে
    // বের, না দিলে (বা সতর্কবার্তায় আবার back দিলে) অ্যাপেই বহাল।
    // login/back দিয়ে unauthenticated home কখনো নয়।
    BackHandler {
        if (showExitDialog) showExitDialog = false else goBack()
    }
    if (showExitDialog) {
        val activity = appContext as? android.app.Activity
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            text = { Text(NavHistory.EXIT_QUESTION) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    if (NavHistory.exitDecision(true) ==
                        NavHistory.ExitDecision.EXIT) {
                        // মূল confirmAppExit-এর ১০ মিনিট grace session,
                        // তবে মনে-রাখা লম্বা session ছোট করা হয় না
                        if (store.activeAccount.isNotBlank()) {
                            val prefs = appContext.getSharedPreferences(
                                "smart_salary_profile",
                                android.content.Context.MODE_PRIVATE)
                            val grace = System.currentTimeMillis() +
                                10 * 60 * 1000L
                            if (prefs.getLong("sess_exp", 0L) < grace)
                                prefs.edit().putLong("sess_exp", grace)
                                    .apply()
                        }
                        activity?.finishAndRemoveTask()
                    }
                }) { Text(NavHistory.EXIT_YES) }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (NavHistory.exitDecision(false) ==
                        NavHistory.ExitDecision.STAY)
                        showExitDialog = false
                }) { Text(NavHistory.EXIT_NO) }
            }
        )
    }

    // ===== Batch 4: release notice + APK update check + auto-finalize =====
    val installedVersion = remember {
        runCatching {
            appContext.packageManager
                .getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull() ?: "1.0.0"
    }
    // নতুন সংস্করণে একবার 'কী বদলেছে' (মূল releaseNoticeView; ack চাবি হুবহু।
    // মূলের মতো fresh login-এ ack বসে — login onDone-এ নিচে।)
    var releasePending by remember {
        mutableStateOf(ParityBatch4Logic.releaseNoticePending(
            store.releaseAck(installedVersion)))
    }
    if (releasePending && screen == "home") {
        AlertDialog(
            onDismissRequest = { /* মূলের মতো বাটনেই এগোতে হয় */ },
            title = { Text("কী বদলেছে") },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text("নতুন সংস্করণ · SMART SALARY UPDATE $installedVersion",
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "বেতন ইতিহাস" to "উপরে বেতন কাঠামো কার্ড; শীট " +
                            "আমদানির আগে যাচাই ও নিশ্চিতকরণ; .xls সমর্থন; " +
                            "নমুনা শীট ডাউনলোড।",
                        "প্রোফাইল ও হিসাব" to "যোগদানের তারিখে date-picker; " +
                            "বকেয়া/কর্তন ক্ষেত্র; বাড়তি বেতন উপাদান; গ্রেড " +
                            "ক্যালকুলেটরে পুরো সার্ভার কনফিগ।",
                        "সাধারণ" to "নতুন সংস্করণের এই বার্তা একবারই; " +
                            "APK আপডেট পরীক্ষা; গাইডে Privacy/Terms লিংক।"
                    ).forEachIndexed { i, (t, d) ->
                        Text("${i + 1}. $t", fontWeight = FontWeight.Bold)
                        Text(d, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.acknowledgeRelease(installedVersion)
                    releasePending = false
                }) { Text("ড্যাশবোর্ডে প্রবেশ করুন") }
            })
    }
    // APK update check (মূল checkForApkUpdate: GitHub release, ১৫ মিনিট
    // throttle, শুরুতে ১.৮ সেকেন্ড পরে, তারপর প্রতি ঘণ্টায়)
    var updateTag by remember { mutableStateOf<String?>(null) }
    var updateName by remember { mutableStateOf("") }
    var updateBody by remember { mutableStateOf("") }
    var updateDismissedTag by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        delay(1800)
        var lastCheck = 0L
        while (true) {
            if (System.currentTimeMillis() - lastCheck >= 15 * 60 * 1000) {
                runCatching {
                    val json = withContext(Dispatchers.IO) {
                        val conn = java.net.URL(
                            "https://api.github.com/repos/ronykhan0914/" +
                                "smart-salary-app-download/releases/latest")
                            .openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 8000; conn.readTimeout = 8000
                        conn.setRequestProperty("Accept",
                            "application/vnd.github+json")
                        conn.inputStream.bufferedReader().readText()
                    }
                    lastCheck = System.currentTimeMillis()
                    val release = org.json.JSONObject(json)
                    val tag = release.optString("tag_name")
                    val assets = release.optJSONArray("assets")
                    val names = if (assets == null) emptyList() else
                        (0 until assets.length()).map {
                            assets.optJSONObject(it)?.optString("name") ?: "" }
                    if (ParityBatch4Logic.updateAvailable(
                            tag, names, installedVersion) &&
                        tag != updateDismissedTag) {
                        updateTag = tag
                        updateName = release.optString("name")
                        updateBody = release.optString("body")
                    }
                }
            }
            delay(60 * 60 * 1000)
        }
    }
    updateTag?.let { tag ->
        AlertDialog(
            onDismissRequest = {
                updateDismissedTag = tag; updateTag = null },
            title = { Text("Smart Salary $tag আপডেট") },
            text = {
                androidx.compose.foundation.layout.Column(
                    Modifier.heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())) {
                    Text((updateName.ifBlank { "নতুন সংস্করণ" }) +
                        " — অফিসিয়াল APK ডাউনলোড")
                    Spacer(Modifier.height(8.dp))
                    Text(updateBody.ifBlank {
                        "এই রিলিজের বিস্তারিত পরিবর্তন-তালিকা প্রকাশিত হয়নি।"
                    }.take(4500), fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        appContext.startActivity(Intent(Intent.ACTION_VIEW,
                            android.net.Uri.parse(
                                "https://github.com/ronykhan0914/" +
                                    "smart-salary-app-download/releases/" +
                                    "latest/download/Smart-Salary.apk")))
                    }
                    updateDismissedTag = tag; updateTag = null
                }) { Text("অফিসিয়াল APK ডাউনলোড") }
            },
            dismissButton = {
                TextButton(onClick = {
                    updateDismissedTag = tag; updateTag = null
                }) { Text("পরে") }
            })
    }
    // auto-finalize app start/home-এও (আগে শুধু hub/payslip-এ ছিল):
    // সম্পূর্ণ পুরোনো মাসের রেকর্ড হোমে এলেই তৈরি হয়, হাতে তৈরি অক্ষত।
    LaunchedEffect(screen, allRecords, account) {
        if ((screen == "home" || screen == "splash") &&
            allRecords.isNotEmpty() && account.isNotBlank()) {
            runCatching {
                val salaryStore =
                    com.ronykhan.smart.salary.salary.SalaryStore(appContext)
                val structure = salaryStore.structureOrDefault(monthlyTotal)
                    .let { st ->
                        // প্রোফাইলের বকেয়া/কর্তন কাঠামোতে না থাকলে মেশানো
                        if (st.arrears == 0.0 && profile.arrears != 0.0)
                            st.copy(arrears = profile.arrears,
                                relativeDed = profile.relativeDed,
                                loan = profile.loan, qsDed = profile.qsDed,
                                advance = profile.advance,
                                incomeTax = profile.incomeTax,
                                stamp = profile.stamp,
                                unpaidDed = profile.unpaidDed,
                                maternityAdjustment =
                                    profile.maternityAdjustment,
                                extraComponents =
                                    st.extraComponents.ifEmpty {
                                        profile.extraComponents })
                        else st
                    }
                val holidays = salaryStore.loadHolidays()
                val before = salaryStore.loadMonthly()
                val after = com.ronykhan.smart.salary.salary.SalaryLogic
                    .autoFinalize(allRecords, before, structure,
                        holidays.first, holidays.second)
                if (after != before) salaryStore.saveMonthly(after)
            }
        }
    }

    Box(Modifier.fillMaxSize().appBackground()) {
        // মূল body[data-bg-design]::after — হালকা মসজিদ চিহ্ন নিচে
        Text("🕌", fontSize = 180.sp,
            modifier = Modifier.align(Alignment.BottomCenter)
                .alpha(0.07f).padding(bottom = 8.dp))
        Column(Modifier.fillMaxSize()) {
            if (screen != "splash" && screen != "login") {
                GlobalHeader(store, profile,
                    onNotifications = { navigate("notifications") },
                    onSwitchAccount = { username ->
                        if (username != store.activeAccount) {
                            store.snapshotCurrent(); store.clearSession()
                            resetTo("login")
                        }
                    },
                    onAddAccount = {
                        store.snapshotCurrent(); store.clearSession()
                        resetTo("login")
                    },
                    onLogout = {
                        store.snapshotCurrent(); store.clearToken()
                        resetTo("login")
                    })
                if (screen != "home" && screen != "taqwa") {
                    OutlinedButton(onClick = { goBack() },
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)) {
                        Text("‹ পেছনে ফিরুন")
                    }
                }
            }
            Box(Modifier.weight(1f)) {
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
            presentFallback = profile.present.toIntOrNull() ?: 0,
            onOpenInput = { navigate("input") },
            onOpenHistory = { navigate("history") })
        "report" -> ReportScreen(ymRecords, monthlyTotal, ym, { ym = it },
            { goBack() }, allRecords = allRecords)
        "login" -> LoginScreen(store, onDone = {
            profile = store.load()
            // মূল freshLogin: লগইনের পর release notice দেখানো হয় না
            store.acknowledgeRelease(installedVersion)
            releasePending = false
            resetTo("home")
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
                scope.launch { onResult(fullSync()) }
            },
            onLogin = { navigate("login") },
            onLogout = { resetTo("login") }, onBack = { goBack() },
            records = allRecords,
            onRestoreDays = { days ->
                scope.launch {
                    // মূল applyBk: day প্রতিস্থাপন, merge নয়
                    val keep = days.map { it.date }.toSet()
                    allRecords.filter { it.date !in keep }
                        .forEach { store.addDeletedDay(it.date) }
                    db.dailyRecordDao().deleteAll(account)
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
        }
    }
}

/**
 * গ্লোবাল হেডার (মূল index.html header হুবহু): বামে স্মার্ট স্যালারি +
 * আপনার ব্যক্তিগত বেতন ব্যবস্থাপনা, ডানে 🔔 নোটিফিকেশন, শেয়ার,
 * avatar (চাপ দিলে অ্যাকাউন্ট শিট)।
 */
@Composable
fun GlobalHeader(store: ProfileStore,
                 profile: com.ronykhan.smart.salary.data.Profile,
                 onNotifications: () -> Unit,
                 onSwitchAccount: (String) -> Unit,
                 onAddAccount: () -> Unit,
                 onLogout: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showAccounts by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("স্মার্ট স্যালারি", color = TextMain, fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold)
            Text("আপনার ব্যক্তিগত বেতন ব্যবস্থাপনা", color = TextMuted,
                fontSize = 12.sp)
        }
        Text("🔔", fontSize = 20.sp,
            modifier = Modifier.clip(CircleShape)
                .background(Brush.linearGradient(listOf(Mint, Mint2)))
                .clickable { onNotifications() }
                .padding(horizontal = 10.dp, vertical = 8.dp))
        Spacer(Modifier.width(8.dp))
        Text("শেয়ার", color = Color(0xFF07130B), fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clip(RoundedCornerShape(99.dp))
                .background(Brush.linearGradient(listOf(Mint, Mint2)))
                .clickable {
                    val url = "https://github.com/ronykhan0914/" +
                        "smart-salary-app-download/releases/latest/download/" +
                        "Smart-Salary.apk"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "স্মার্ট স্যালারি অ্যাপ ডাউনলোড")
                        putExtra(Intent.EXTRA_TEXT,
                            "Smart Salary App — সহজে বেতন ও হিসাব ব্যবস্থাপনা। " +
                                "সর্বশেষ APK ডাউনলোড করুন।\n" + url)
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(intent, "অ্যাপ শেয়ার করুন"))
                    }
                }
                .padding(horizontal = 13.dp, vertical = 9.dp))
        Spacer(Modifier.width(8.dp))
        val letter = profile.ename.firstOrNull()?.uppercase()
            ?: profile.name.firstOrNull()?.toString() ?: "স"
        Box(Modifier.size(46.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Mint, Mint2)))
            .clickable { showAccounts = true },
            contentAlignment = Alignment.Center) {
            Text(letter, color = Color(0xFF07130B), fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold)
        }
    }
    if (showAccounts) {
        val accounts = store.knownAccounts()
        AlertDialog(
            onDismissRequest = { showAccounts = false },
            title = { Text("অ্যাকাউন্ট পরিবর্তন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("অ্যাকাউন্ট বদলাতে ওই অ্যাকাউন্টের পাসওয়ার্ড দিয়ে " +
                        "লগইন করতে হবে।", color = TextMuted, fontSize = 13.sp)
                    if (accounts.isEmpty())
                        Text(profile.name.ifEmpty { profile.username },
                            color = TextMain, fontWeight = FontWeight.Bold)
                    accounts.forEach { acct ->
                        val username = acct.optString("username")
                        Row(Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Card)
                            .clickable {
                                showAccounts = false
                                onSwitchAccount(username)
                            }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Mint, Mint2))),
                                contentAlignment = Alignment.Center) {
                                Text(acct.optString("name").firstOrNull()
                                    ?.toString() ?: "স",
                                    color = Color(0xFF07130B),
                                    fontWeight = FontWeight.ExtraBold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(acct.optString("name").ifEmpty { username },
                                    color = TextMain,
                                    fontWeight = FontWeight.Bold)
                                Text(acct.optString("desig"), color = TextMuted,
                                    fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showAccounts = false; onAddAccount()
                }) { Text("+ আরেকটি হিসাব যোগ করুন") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAccounts = false; onLogout()
                }) { Text("লগআউট করুন") }
            })
    }
}
