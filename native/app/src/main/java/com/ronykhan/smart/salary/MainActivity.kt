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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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


    // ===== পূর্ণ sync: rec/day/leave/fund/calendarHolidays/namaz/profile/
    // idCard/photo — আপলোড+ডাউনলোড merge (মূল cloudSync ৯ entity) =====
    var syncBusy by remember { mutableStateOf(false) }
    var syncQueued by remember { mutableStateOf(false) }
    var loginTarget by remember { mutableStateOf("") }
    var loginTab by remember { mutableStateOf("login") }
    var loginNotice by remember { mutableStateOf("") }

    suspend fun applyNamaz(namaz: org.json.JSONObject, acct: String) {
        val (prayers, qada) = SyncManager.parseNamaz(namaz)
        prayers.forEach {
            db.prayerDao().upsert(it.copy(accountKey = acct)) }
        val existing = db.prayerDao().qadaAllOnce(acct)
        qada.forEach { q ->
            val old = existing.firstOrNull {
                it.prayerId == q.prayerId &&
                    it.originalDate == q.originalDate }
            when {
                old == null ->
                    db.prayerDao().addQada(q.copy(accountKey = acct))
                q.status == "done" && old.status != "done" ->
                    db.prayerDao().completeQada(old.id,
                        q.completed ?: LocalDate.now().toString(), acct)
            }
        }
    }

    suspend fun fullSyncOnce(): String {
        val token = store.token() ?: return "আগে লগইন করুন"
        val acct = store.activeAccount.ifBlank { account }
        if (acct.isBlank()) return "আগে লগইন করুন"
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
            // namaz: Room নামাজ/কাজা ↔ মূল {days,qada} আকার
            val localNamaz = SyncManager.namazPayload(
                db.prayerDao().allOnce(acct),
                db.prayerDao().qadaAllOnce(acct))
            val namazMerged = SyncManager.mergeNamaz(localNamaz,
                remote("namaz") as? org.json.JSONObject)
            // ছবি: পুরোনো content URI থাকলে data URL-এ রূপান্তর;
            // snapshot থেকে স্থানীয় না বদলালে অন্য ডিভাইসেরটা আসে
            fun mediaValue(uri: String, maxDim: Int): String? =
                if (uri.isBlank()) null
                else if (uri.startsWith("data:")) uri
                else com.ronykhan.smart.salary.data.MediaDataUrl
                    .fromUri(appContext, uri, maxDim)
            val localPhoto = mediaValue(store.photoUri, 512)
            val localIdCard = mediaValue(store.idCardUri, 1024)
            val photoUpload = SyncManager.mediaDownload(
                localPhoto, remote("photo"), store.syncedPhoto)
            val idCardUpload = SyncManager.mediaDownload(
                localIdCard, remote("idCard"), store.syncedIdCard)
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
            val localProfileText = profileJson.toString()
            val core = mutableListOf<org.json.JSONObject>()
            core.add(SyncManager.operation("rec", recMerged))
            core.add(SyncManager.operation("leave", leaveMerged))
            core.add(SyncManager.operation("calendarHolidays", calMerged))
            core.add(SyncManager.operation("fund", fundMerged))
            core.add(SyncManager.operation("namaz", namazMerged))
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
            // media: মোছাও (null) পাঠানো হয় যাতে অন্য ডিভাইসে মুছে যায়;
            // রূপান্তর ব্যর্থ পুরোনো URI থাকলে সেই entity ছোঁয়া হয় না
            if (store.photoUri.isBlank() || localPhoto != null) {
                result = com.ronykhan.smart.salary.net.ApiClient
                    .syncOperations(token, JSONArray().put(
                        SyncManager.operation("photo",
                            photoUpload ?: org.json.JSONObject.NULL)))
            }
            if (store.idCardUri.isBlank() || localIdCard != null) {
                result = com.ronykhan.smart.salary.net.ApiClient
                    .syncOperations(token, JSONArray().put(
                        SyncManager.operation("idCard",
                            idCardUpload ?: org.json.JSONObject.NULL)))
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
            // fund: চূড়ান্ত state-এর সঙ্গে merge (আগের merge নয়)
            salaryStore.restoreFundJson(
                SyncManager.mergeFund(fundMerged,
                    SyncManager.entityFromState(finalState, "fund")
                        as? org.json.JSONObject).toString())
            // profile download: স্থানীয় অপরিবর্তিত থাকলে সার্ভারেরটা
            val remoteProfile = SyncManager.entityFromState(
                finalState, "profile") as? org.json.JSONObject
            if (SyncManager.shouldApplyRemoteProfile(localProfileText,
                    store.syncedProfileJson, remoteProfile)) {
                store.saveFromServerJson(remoteProfile!!, acct,
                    remoteProfile.optString("id",
                        store.load().employeeCode))
            }
            store.syncedProfileJson =
                store.profileJson(store.load()).toString()
            // ছবি download: চূড়ান্ত মান প্রয়োগ + snapshot হালনাগাদ
            val photoFinal = SyncManager.mediaDownload(localPhoto,
                SyncManager.entityFromState(finalState, "photo"),
                store.syncedPhoto)
            if (store.photoUri.isBlank() || localPhoto != null) {
                store.photoUri = photoFinal ?: ""
                store.syncedPhoto = photoFinal ?: ""
            }
            val idCardFinal = SyncManager.mediaDownload(localIdCard,
                SyncManager.entityFromState(finalState, "idCard"),
                store.syncedIdCard)
            if (store.idCardUri.isBlank() || localIdCard != null) {
                store.idCardUri = idCardFinal ?: ""
                store.syncedIdCard = idCardFinal ?: ""
            }
            val namazFinal = SyncManager.mergeNamaz(namazMerged,
                SyncManager.entityFromState(finalState, "namaz")
                    as? org.json.JSONObject)
            store.syncRevision = finalState.optLong("revision",
                store.syncRevision)
            Triple(dayResult, namazFinal, acct)
        }
        merged.first.upsert.forEach {
            db.dailyRecordDao().upsert(it.record.copy(accountKey = merged.third)) }
        merged.first.deleteDates.forEach {
            db.dailyRecordDao().delete(it, merged.third) }
        applyNamaz(merged.second, merged.third)
        profile = store.load()
        store.lastSyncAt = LocalDateTime.now().toString().substring(0, 16)
            .replace("T", " ")
        return "সিঙ্ক সম্পন্ন: সব তথ্য (বেতন, ছুটি, ছুটির ক্যালেন্ডার, " +
            "নামাজ, প্রোফাইল, ছবি, আইডি কার্ড) মিশেছে"
    }

    /**
     * Pending queueসহ sync (মূল queueCloudSync): ব্যর্থ হলে pending
     * জমা থাকে ও online/poll-এ আবার চেষ্টা হয়; চলমান sync-এর মধ্যে
     * নতুন অনুরোধ এলে শেষে আরেকবার চলে। 401 (refresh-ও ব্যর্থ)
     * হলে session মুছে লগইন পেজে পাঠানো হয়।
     */
    suspend fun fullSync(): String {
        if (store.token() == null) return "আগে লগইন করুন"
        if (syncBusy) {
            syncQueued = true
            store.syncPending = true
            return "সিঙ্ক চলছে… শেষ হলে আবার হবে"
        }
        syncBusy = true
        var message = ""
        try {
            do {
                syncQueued = false
                message = try {
                    val result = fullSyncOnce()
                    store.syncPending = false
                    store.syncAttempts = 0
                    result
                } catch (e: com.ronykhan.smart.salary.net.ApiException) {
                    if (e.code == 401) {
                        store.syncPending = true
                        loginTarget = store.activeAccount
                        loginTab = "login"
                        loginNotice = "সেশন মেয়াদ শেষ হয়েছে। " +
                            "আবার লগইন করুন; ফোনের তথ্য অক্ষত আছে।"
                        store.clearSession()
                        resetTo("login")
                        "সেশন মেয়াদ শেষ: আবার লগইন করুন"
                    } else {
                        store.syncPending = true
                        store.syncAttempts =
                            minOf(9, store.syncAttempts + 1)
                        "সিঙ্ক হয়নি: ${e.message} — পরে আবার চেষ্টা হবে, " +
                            "ফোনের ডাটা অক্ষত আছে"
                    }
                } catch (e: Exception) {
                    store.syncPending = true
                    store.syncAttempts = minOf(9, store.syncAttempts + 1)
                    "সিঙ্ক হয়নি (অফলাইন?): ${e.message} — " +
                        "online হলে নিজে পাঠানো হবে, ফোনের ডাটা অক্ষত আছে"
                }
            } while (syncQueued && store.isLoggedIn)
        } finally {
            syncBusy = false
        }
        return message
    }

    // পরিবর্তনে auto sync (debounce ৩ সেকেন্ড): সব entity-র বিষয়বস্তু
    // hash বদলালে বা pending থাকলে; ব্যর্থ হলে signature সংরক্ষণ হয়
    // না, তাই একই অবস্থায় আবার চেষ্টা হয় (মূল queueCloudSync)।
    LaunchedEffect(allRecords, profile, screen, account) {
        if (!store.isLoggedIn || account.isBlank() ||
            screen == "splash" || screen == "login") return@LaunchedEffect
        delay(3000)
        val salaryStore = com.ronykhan.smart.salary.salary.SalaryStore(appContext)
        val signature = listOf(
            allRecords.joinToString("|") {
                "${it.date}:${it.status}:${it.shift}:${it.overtimeHours}:" +
                    "${it.tiffin}:${it.night}:${it.leaveType}" },
            store.profileJson(store.load()).toString(),
            salaryStore.exportMonthlyJson().toString(),
            salaryStore.exportLeaveJson().toString(),
            salaryStore.exportCalendarHolidaysJson().toString(),
            salaryStore.exportFundJson().toString(),
            store.photoUri.hashCode().toString(),
            store.idCardUri.hashCode().toString(),
            store.pendingDeletedDays().sorted().joinToString(","),
            account
        ).joinToString("#").hashCode().toString()
        val prefs = appContext.getSharedPreferences(
            "smart_salary_profile", android.content.Context.MODE_PRIVATE)
        if (!store.syncPending &&
            prefs.getString("last_auto_sync_sig", "") == signature &&
            screen != "backup") return@LaunchedEffect
        fullSync()
        if (!store.syncPending)
            prefs.edit().putString("last_auto_sync_sig", signature).apply()
    }

    // Online হলে pending sync পাঠানো (মূল window 'online' listener)
    DisposableEffect(account) {
        val cm = appContext.getSystemService(
            android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager
            .NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                if (store.isLoggedIn && store.syncPending)
                    scope.launch { fullSync() }
            }
        }
        runCatching {
            cm?.registerNetworkCallback(
                android.net.NetworkRequest.Builder()
                    .addCapability(android.net.NetworkCapabilities
                        .NET_CAPABILITY_INTERNET)
                    .build(), callback)
        }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }

    // পর্যায়ক্রমিক poll (মূল cloudPoll: ৩ মিনিট, revision তুলনা;
    // শুরুতে ৮ সেকেন্ড পর একবার)। Pending থাকলে upload-ই আগে।
    LaunchedEffect(account) {
        if (account.isBlank()) return@LaunchedEffect
        delay(8000)
        while (true) {
            if (store.isLoggedIn) {
                if (store.syncPending) {
                    fullSync()
                } else {
                    val token = store.token()
                    if (token != null) {
                        val remoteRevision = runCatching {
                            withContext(Dispatchers.IO) {
                                com.ronykhan.smart.salary.net.ApiClient
                                    .syncState(token)
                                    .optLong("revision", 0L)
                            }
                        }.getOrNull()
                        if (remoteRevision != null &&
                            remoteRevision > store.syncRevision) fullSync()
                    }
                }
            }
            delay(180000)
        }
    }

    // Android ব্যাক (রনির সংশোধন): প্রতিটি স্ক্রিন থেকে ঠিক একধাপ
    // পিছনে (NavHistory.pop); হোম/login/splash-এ বের হওয়ার
    // সতর্কবার্তা — হ্যাঁ দিলে বের, না দিলে (বা সতর্কবার্তায় আবার
    // back দিলে) অ্যাপেই বহাল। login/back দিয়ে unauthenticated
    // home কখনো নয়।
    BackHandler {
        if (showExitDialog) showExitDialog = false else goBack()
    }
    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            text = { Text(NavHistory.EXIT_QUESTION) },
            confirmButton = {
                TextButton(onClick = {
                    // রনির নিয়ম: "হ্যাঁ" = সঙ্গে সঙ্গে বের (closing
                    // screen/অপেক্ষা নয়), ১০ মিনিট grace session
                    // রেখে (লম্বা মনে-রাখা session ছোট নয়)
                    // finishAndRemoveTask। "না" = অ্যাপে বহাল।
                    showExitDialog = false
                    if (NavHistory.exitDecision(true) ==
                        NavHistory.ExitDecision.EXIT) {
                        store.saveExitGraceSession()
                        (appContext as? android.app.Activity)
                            ?.finishAndRemoveTask()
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
    // রিলিজ নোটিশ পূর্ণ স্ক্রিনে (মূল releaseNoticeView; নিচে overlay)
    val releaseNotes = listOf(
        "বেতন ইতিহাস" to "উপরে বেতন কাঠামো কার্ড; শীট " +
            "আমদানির আগে যাচাই ও নিশ্চিতকরণ; .xls সমর্থন; " +
            "নমুনা শীট ডাউনলোড।",
        "প্রোফাইল ও হিসাব" to "যোগদানের তারিখে date-picker; " +
            "বকেয়া/কর্তন ক্ষেত্র; বাড়তি বেতন উপাদান; গ্রেড " +
            "ক্যালকুলেটরে পুরো সার্ভার কনফিগ।",
        "সাধারণ" to "নতুন সংস্করণের এই বার্তা একবারই; " +
            "APK আপডেট পরীক্ষা; গাইডে Privacy/Terms লিংক।"
    )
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
                            // লক্ষ্য username বসিয়ে লগইন (মূল goLogin(k))
                            loginTarget = username; loginTab = "login"
                            loginNotice = ""
                            resetTo("login")
                        }
                    },
                    onAddAccount = {
                        store.snapshotCurrent(); store.clearSession()
                        // মূল "আরেকটি হিসাব": সরাসরি register ট্যাব
                        loginTarget = ""; loginTab = "register"
                        loginNotice = ""
                        resetTo("login")
                    },
                    onLogout = {
                        store.snapshotCurrent(); store.clearToken()
                        resetTo("login")
                    },
                    // শিট থেকে ডিলিটেও Room-এর ওই account-এর
                    // দৈনিক/নামাজ/কাজা রেকর্ড মোছা (auth নিয়ম)
                    onDeleteAccount = { username ->
                        scope.launch {
                            db.dailyRecordDao().deleteByAccount(username)
                            db.prayerDao().deletePrayerByAccount(username)
                            db.prayerDao().deleteQadaByAccount(username)
                        }
                    })
                if (screen != "home" && screen != "taqwa") {
                    OutlinedButton(onClick = { goBack() },
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                            .semantics {
                                contentDescription = "আগের মেনুতে ফিরুন"
                            }) {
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
            loginNotice = ""; loginTarget = ""; loginTab = "login"
            // মূল freshLogin: লগইনের পর release notice দেখানো হয় না
            store.acknowledgeRelease(installedVersion)
            releasePending = false
            resetTo("home")
            // লগইনের পর এই ফোনের FCM token এই অ্যাকাউন্টে নিবন্ধন
            PushNotifications.register(appContext)
            // লগইনের পরপরই cloud restore/sync (মূল cloudRestore)
            scope.launch { fullSync() }
        },
            onBack = { goBack() },
            initialUsername = loginTarget,
            initialTab = loginTab,
            initialNotice = loginNotice)
        "profile" -> ProfileScreen(store, onSaved = { profile = it },
            onBack = { goBack() })
        "settings" -> SettingsScreen(store, onBack = { goBack() },
            onLogout = { resetTo("login") },
            onDeleteAccount = { username ->
                scope.launch {
                    db.dailyRecordDao().deleteByAccount(username)
                    db.prayerDao().deletePrayerByAccount(username)
                    db.prayerDao().deleteQadaByAccount(username)
                }
            },
            onLoginDone = {
                profile = store.load()
                PushNotifications.register(appContext)
                scope.launch { fullSync() }
            })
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
            namazJson = {
                SyncManager.namazPayload(
                    db.prayerDao().allOnce(account),
                    db.prayerDao().qadaAllOnce(account))
            },
            onRestoreNamaz = { namaz ->
                scope.launch { applyNamaz(namaz, account) }
            },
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
        // মূল #appVersionCorner: হোমে নিচের ডান কোণে সংস্করণ chip
        if (screen == "home" && !releasePending) {
            Text(
                "ভার্সন $installedVersion",
                color = Color(0xFFDFFFF0), fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFF072212).copy(alpha = 0.88f))
                    .padding(horizontal = 11.dp, vertical = 7.dp)
                    .semantics {
                        contentDescription = "অ্যাপের সংস্করণ $installedVersion"
                    }
            )
        }
        if (releasePending && screen == "home") {
            ReleaseNoticeScreen(installedVersion, releaseNotes) {
                store.acknowledgeRelease(installedVersion)
                releasePending = false
            }
        }
    }
}

/**
 * মূল releaseNoticeView() পূর্ণ স্ক্রিন রূপ: ৪ skin / ৪ palette
 * (FNV-1a hash % 4), শিরোনাম রূপভেদ, SMART SALARY / UPDATE / BUILD,
 * সর্বোচ্চ ৫ সারি নম্বরসহ, বাটন "ড্যাশবোর্ডে প্রবেশ করুন"।
 */
@Composable
private fun ReleaseNoticeScreen(
    version: String,
    notes: List<Pair<String, String>>,
    onAcknowledge: () -> Unit
) {
    val items = notes.take(5).ifEmpty {
        listOf("এই বিল্ডের পরিবর্তন-তথ্য পাওয়া যায়নি" to
            "পরিবর্তনের তালিকা তৈরি না হওয়ায় নির্দিষ্ট ফিচার দাবি করা হচ্ছে না।")
    }
    val seed = items.joinToString("|") { "${it.first} ${it.second}" }
        .ifEmpty { version }
    val skin = ParityUiLogic.releaseSkin(seed)
    val palettes = listOf(
        Triple(Color(0xFF55E69A), Color(0xFF07351D), Color(0xFFB8FFD5)),
        Triple(Color(0xFF65D7FF), Color(0xFF102E54), Color(0xFFC4F3FF)),
        Triple(Color(0xFFE9BD67), Color(0xFF4A2B08), Color(0xFFFFEDB9)),
        Triple(Color(0xFFC39CFF), Color(0xFF30165B), Color(0xFFEADCFF))
    )
    val (accent, deep, soft) = palettes[skin]
    val build = ParityUiLogic.releaseBuildNumber(version)
    Column(
        Modifier.fillMaxSize().background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .semantics { contentDescription = "কী বদলেছে" },
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(deep, Bg)))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (skin) {
                0 -> {
                    Text("SMART SALARY", color = accent, fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text("UPDATE $version", color = soft, fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text("BUILD $build", color = accent, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold)
                    Text("নতুন সংস্করণ", color = TextMuted, fontSize = 13.sp)
                    Text("কী বদলেছে", color = TextMain, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold)
                }
                1 -> {
                    Text("SS", color = accent, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text(version, color = soft, fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text("NEW RELEASE", color = accent, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold)
                    Text("SMART SALARY", color = TextMuted, fontSize = 13.sp)
                    Text("আপডেটের বিবরণ", color = TextMain, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text("এই বিল্ডে অন্তর্ভুক্ত পরিবর্তনসমূহ",
                        color = TextMuted, fontSize = 14.sp)
                }
                2 -> {
                    Text("BUILD $build · CHANGELOG", color = accent,
                        fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text("নতুন সংযোজন ও সংশোধন", color = TextMain,
                        fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text("এই সংস্করণে যা বাস্তবে পরিবর্তিত হয়েছে",
                        color = TextMuted, fontSize = 14.sp)
                }
                else -> {
                    Text("✦", color = accent, fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text("SMART SALARY / $version", color = TextMuted,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("রিলিজ হাইলাইটস", color = TextMain, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        items.forEachIndexed { i, (title, detail) ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Card)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(String.format("%02d", i + 1), color = accent,
                    fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Column(Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text(detail, color = TextMuted, fontSize = 14.sp)
                }
            }
        }
        Button(onClick = onAcknowledge, modifier = Modifier.fillMaxWidth()) {
            Text("ড্যাশবোর্ডে প্রবেশ করুন")
        }
    }
}

/**
 * গ্লোবাল হেডার (মূল index.html header হুবহু): বামে স্মার্ট স্যালারি +
 * আপনার ব্যক্তিগত বেতন ব্যবস্থাপনা, ডানে 🔔 নোটিফিকেশন, শেয়ার,
 * avatar (চাপ দিলে অ্যাকাউন্ট শিট)।
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalHeader(store: ProfileStore,
                 profile: com.ronykhan.smart.salary.data.Profile,
                 onNotifications: () -> Unit,
                 onSwitchAccount: (String) -> Unit,
                 onAddAccount: () -> Unit,
                 onLogout: () -> Unit,
                 onDeleteAccount: (String) -> Unit = {}) {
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
                .semantics { contentDescription = "নোটিফিকেশন" }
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
                .semantics { contentDescription = "শেয়ার" }
                .padding(horizontal = 13.dp, vertical = 9.dp))
        Spacer(Modifier.width(8.dp))
        val letter = profile.ename.firstOrNull()?.uppercase()
            ?: profile.name.firstOrNull()?.toString() ?: "স"
        Box(Modifier.size(46.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Mint, Mint2)))
            .clickable { showAccounts = true }
            .semantics { contentDescription = "একাউন্ট পরিবর্তন" },
            contentAlignment = Alignment.Center) {
            Text(letter, color = Color(0xFF07130B), fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold)
        }
    }
    if (showAccounts) {
        // মূল openSwitch(): নিচ থেকে ওঠা শিট (AlertDialog নয়),
        // শিরোনাম "একাউন্ট পরিচালনা" ও বর্ণনা হুবহু AccountManageContent-এ
        ModalBottomSheet(
            onDismissRequest = { showAccounts = false },
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Card
        ) {
            AccountManageContent(
                store,
                plain = true,
                onSwitch = { username ->
                    showAccounts = false
                    if (username != store.activeAccount)
                        onSwitchAccount(username)
                },
                onAddAccount = {
                    showAccounts = false; onAddAccount()
                },
                onLogout = {
                    showAccounts = false; onLogout()
                },
                // বর্তমান হিসাব মুছলে শিট বন্ধ; লগআউট
                // AccountManageContent-এর onLogout দিয়ে হয়
                onDeletedCurrent = { showAccounts = false },
                onDeleteAccount = onDeleteAccount
            )
        }
    }
}
