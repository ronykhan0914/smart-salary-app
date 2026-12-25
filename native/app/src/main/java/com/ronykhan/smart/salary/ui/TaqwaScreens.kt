package com.ronykhan.smart.salary.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ronykhan.smart.salary.data.AppDatabase
import com.ronykhan.smart.salary.data.PrayerOptions
import com.ronykhan.smart.salary.data.PrayerRecord
import com.ronykhan.smart.salary.data.QadaRecord
import com.ronykhan.smart.salary.taqwa.Hijri
import com.ronykhan.smart.salary.taqwa.PrayerAlarmScheduler
import com.ronykhan.smart.salary.taqwa.PrayerTimings
import com.ronykhan.smart.salary.taqwa.PrayerTimes
import com.ronykhan.smart.salary.taqwa.TaqwaStore
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * তাকওয়া মডিউল (ধাপ ৫): নামাজের সময়, দৈনিক নামাজের হিসাব, কাজা, তালিম কাঠামো,
 * ইসলামিক ক্যালেন্ডার/রমজান, অ্যালার্ম, কিবলা কম্পাস, হিসাব সেটিংস ও GPS অবস্থান।
 * ডাটা মডেল ও নিয়ম বর্তমান namaz-module.js হুবহু; দৈনিক হিসাবের কাঠামো
 * অনুমোদিত Final handoff ডিজাইন অনুযায়ী (ওয়াক্তভিত্তিক কার্ড, সুন্নত/ফরজ/নফল,
 * স্থান ও জামাত/একা, কাজা যোগ)।
 */
@Composable
fun TaqwaScreen(db: AppDatabase, store: TaqwaStore, onBack: () -> Unit) {
    var sub by remember { mutableStateOf("home") }
    when (sub) {
        "daily" -> DailyPrayerScreen(db) { sub = "home" }
        "qada" -> QadaScreen(db) { sub = "home" }
        "talim" -> TalimScreen { sub = "home" }
        "calendar" -> CalendarRamadanScreen(store) { sub = "home" }
        "qibla" -> QiblaScreen(store) { sub = "home" }
        "alarm" -> AlarmSettingsScreen(store) { sub = "home" }
        "settings" -> PrayerSettingsScreen(store) { sub = "home" }
        else -> TaqwaHomeScreen(db, store, onOpen = { sub = it }, onBack = onBack)
    }
}

@Composable
private fun TaqwaHomeScreen(db: AppDatabase, store: TaqwaStore,
                            onOpen: (String) -> Unit, onBack: () -> Unit) {
    val today = LocalDate.now()
    val timings = remember(store.lat, store.lon, store.method, store.school) {
        PrayerTimes.calculate(today, store.lat, store.lon, store.method, store.school, store.offsets())
    }
    val hijri = remember { Hijri.fromGregorian(today) }
    val records by db.prayerDao().day(today.toString()).collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll().collectAsState(initial = emptyList())
    val pendingQada = qada.count { it.status != "done" }
    val fardDone = records.count { it.fard }
    val nowMin = LocalTime.now().hour * 60 + LocalTime.now().minute
    val next = PrayerTimes.PRAYERS.firstOrNull {
        PrayerTimings.minutes(timings.byId(it.first)) > nowMin
    }
    ScreenShell("তাকওয়া", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(hijri.toString(), color = TextMuted, fontSize = 13.sp)
                        Text(store.placeName, color = TextMuted, fontSize = 13.sp)
                        if (next != null) {
                            Text("পরবর্তী ওয়াক্ত: ${next.second} — ${timings.byId(next.first)}",
                                color = Mint, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("আজকের সব ওয়াক্ত শেষ, পরবর্তী ফজর আগামীকাল",
                                color = Mint, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("আজ ফরজ আদায় $fardDone / ৫" +
                            if (pendingQada > 0) " · বাকি কাজা ${pendingQada}টি" else "",
                            color = TextMain)
                        if (hijri.isRamadan) {
                            Text("রমজান: সেহরির শেষ ${timings.sehriEnd} · ইফতার ${timings.iftar}",
                                color = Mint, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item {
                InfoCard(PrayerTimes.PRAYERS.map { (id, name) -> name to timings.byId(id) } +
                    listOf("সূর্যোদয়" to timings.sunrise, "সূর্যাস্ত" to timings.sunset))
            }
            items(listOf(
                "daily" to "দৈনিক নামাজের হিসাব", "qada" to "কাজা নামাজ",
                "talim" to "প্রতিদিনের তালিম", "calendar" to "ইসলামিক ক্যালেন্ডার ও রমজান",
                "qibla" to "কিবলা কম্পাস", "alarm" to "নামাজের অ্যালার্ম",
                "settings" to "নামাজের সময় ও অবস্থান সেটিংস"
            )) { (route, title) ->
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(route) }) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(title, color = TextMain, fontWeight = FontWeight.Bold)
                        Text("›", color = Mint)
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyPrayerScreen(db: AppDatabase, onBack: () -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now()) }
    val records by db.prayerDao().day(date.toString()).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    fun rec(id: String) = records.firstOrNull { it.prayerId == id }
        ?: PrayerRecord(date.toString(), id)
    fun save(r: PrayerRecord) { scope.launch { db.prayerDao().upsert(r) } }
    ScreenShell("দৈনিক নামাজের হিসাব", onBack) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({ date = date.minusDays(1) }) { Text("‹ আগের দিন") }
            Text(date.toString(), color = TextMain, fontWeight = FontWeight.Bold)
            OutlinedButton({ date = date.plusDays(1) }) { Text("পরের দিন ›") }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            PrayerTimes.PRAYERS.forEach { (id, _) ->
                save(rec(id).copy(fard = true, method = "jamaat"))
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("আলহামদুলিল্লাহ, আজ পাঁচ ওয়াক্তই জামাতে আদায় করেছি")
        }
        Text("সুন্নত ও নফলের ঘর আলাদা থাকবে। কোনো ওয়াক্ত বাদ গেলে নিচে ওয়াক্তভিত্তিক তথ্য দিন।",
            color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PrayerTimes.PRAYERS) { (id, name) ->
                val r = rec(id)
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(name, color = Mint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(r.sunnah, { save(r.copy(sunnah = !r.sunnah)) },
                                { Text("সুন্নত") })
                            FilterChip(r.fard, { save(r.copy(fard = !r.fard)) },
                                { Text("ফরজ") })
                            FilterChip(r.nafl, { save(r.copy(nafl = !r.nafl)) },
                                { Text("নফল") })
                        }
                        Text("নামাজের স্থান", color = TextMuted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrayerOptions.LOCATIONS.forEach { (key, label) ->
                                FilterChip(r.location == key,
                                    { save(r.copy(location = key)) }, { Text(label) })
                            }
                        }
                        Text("আদায়ের পদ্ধতি", color = TextMuted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrayerOptions.METHODS.forEach { (key, label) ->
                                FilterChip(r.method == key,
                                    { save(r.copy(method = key)) }, { Text(label) })
                            }
                        }
                        OutlinedButton(onClick = {
                            scope.launch {
                                db.prayerDao().addQada(QadaRecord(
                                    prayerId = id, prayerName = name,
                                    originalDate = date.toString()))
                            }
                        }) { Text("＋ এই ওয়াক্তের ফরজ কাজা হিসেবে যোগ করুন") }
                    }
                }
            }
        }
    }
}

@Composable
private fun QadaScreen(db: AppDatabase, onBack: () -> Unit) {
    val all by db.prayerDao().qadaAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val pending = all.filter { it.status != "done" }
    val done = all.filter { it.status == "done" }
    ScreenShell("কাজা নামাজ", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("বাকি কাজা নামাজ · ${pending.size}", color = Mint,
                fontWeight = FontWeight.Bold) }
            if (pending.isEmpty()) item {
                Text("কোনো বাকি কাজা সংরক্ষিত নেই। দৈনিক হিসাব থেকে কাজা যোগ করা যায়।",
                    color = TextMuted)
            }
            items(pending) { q ->
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(q.prayerName, color = TextMain, fontWeight = FontWeight.Bold)
                            Text("মূল তারিখ: ${q.originalDate}", color = TextMuted, fontSize = 12.sp)
                        }
                        Button(onClick = {
                            scope.launch {
                                db.prayerDao().completeQada(q.id, LocalDate.now().toString())
                            }
                        }) { Text("কাজা আদায় করেছি") }
                    }
                }
            }
            item { Text("আদায়কৃত কাজার ইতিহাস · ${done.size}", color = Mint,
                fontWeight = FontWeight.Bold) }
            items(done.take(100)) { q ->
                InfoCard(listOf(q.prayerName to "আদায় হয়েছে",
                    "মূল তারিখ" to q.originalDate,
                    "আদায়ের তারিখ" to (q.completed ?: "")))
            }
        }
    }
}

/**
 * তালিমের কাঠামো: বর্তমান অ্যাপের TALIM_LIBRARY-তে ৬৫টি পাঠ, নিচের বিভাগগুলোতে।
 * পাঠের মূল লেখা এখানে নতুন করে বানানো হয়নি — বর্তমান অ্যাপের পাঠ যাচাই
 * (কারী/আলেম/উৎস) শেষ হলে একই তালিকা এখানে বসবে।
 */
@Composable
private fun TalimScreen(onBack: () -> Unit) {
    val categories = listOf(
        "নবী-রাসূল" to 13, "সাহাবীদের জীবন" to 16, "ইসলামের যুদ্ধ ও ঘটনা" to 10,
        "ইসলামের গুরুত্বপূর্ণ ঘটনা" to 8, "ইসলামের গুরুত্বপূর্ণ শিক্ষা" to 10,
        "প্রসিদ্ধ আলেম" to 3, "নেককার নারী ও আল্লাহর অনুগত বান্দা" to 1,
        "সুন্নাহ ও আমল" to 1, "সুন্নাহ ও চরিত্র" to 1, "সুন্নাহ ও নবীজির চরিত্র" to 1
    )
    ScreenShell("প্রতিদিনের তালিম", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("প্রতিদিন নতুন বিষয়; একই বিষয় অন্তত ৬০ দিন পর্যন্ত পুনরাবৃত্তি হয় না " +
                    "(বর্তমান অ্যাপের নিয়ম)। মোট পাঠ ৬৫টি।",
                    color = TextMuted, fontSize = 13.sp)
            }
            items(categories) { (name, count) ->
                InfoCard(listOf(name to "${count}টি পাঠ"))
            }
            item {
                Text("দ্রষ্টব্য: পাঠের মূল লেখা (বিবরণ, প্রেক্ষাপট, শিক্ষা ও সূত্র) বর্তমান " +
                    "অ্যাপ থেকে হুবহু আসবে; ধর্মীয় বিষয়বস্তুর যাচাই শেষ না হওয়া পর্যন্ত " +
                    "এখানে শুধু কাঠামো ও বিভাগ তালিকা রাখা হয়েছে, নতুন পাঠ বানানো হয়নি।",
                    color = TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CalendarRamadanScreen(store: TaqwaStore, onBack: () -> Unit) {
    val today = LocalDate.now()
    val hijri = Hijri.fromGregorian(today)
    val timings = PrayerTimes.calculate(today, store.lat, store.lon,
        store.method, store.school, store.offsets())
    // বর্তমান অ্যাপের islamicEventsForYear তালিকা হুবহু (হিজরি মাস/দিন)
    val events = listOf(
        Triple(1, 1, "ইসলামী নববর্ষ"), Triple(1, 10, "আশুরা"),
        Triple(3, 12, "ঈদে মিলাদুন্নবী · প্রচলিত তারিখ"), Triple(7, 27, "শবে মেরাজ"),
        Triple(8, 15, "শবে বরাত"), Triple(9, 1, "রমজানের প্রথম দিন · চাঁদ দেখা সাপেক্ষে"),
        Triple(9, 17, "বদর দিবস"), Triple(9, 21, "রমজানের শেষ দশক শুরু"),
        Triple(9, 27, "লাইলাতুল কদর · সম্ভাব্য রাত"),
        Triple(10, 1, "ঈদুল ফিতর · চাঁদ দেখা সাপেক্ষে"),
        Triple(12, 9, "আরাফার দিন"), Triple(12, 10, "ঈদুল আজহা · চাঁদ দেখা সাপেক্ষে")
    )
    ScreenShell("ইসলামিক ক্যালেন্ডার ও রমজান", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                InfoCard(listOf(
                    "আজকের হিজরি তারিখ" to hijri.toString(),
                    "সেহরির সতর্কতামূলক শেষ সময়" to timings.sehriEnd,
                    "ইফতার" to timings.iftar
                ))
            }
            item {
                Text("অবস্থানভিত্তিক গণনা: ফজরের ৩ মিনিট আগে সাহরির সতর্কতামূলক শেষ সময়, " +
                    "মাগরিবের ৩ মিনিট পরে ইফতার। জেলার ইসলামিক ফাউন্ডেশনের প্রকাশিত " +
                    "সময়সূচি অগ্রাধিকার পাবে। বাংলাদেশে চূড়ান্ত চাঁদ-নির্ভর দিবস জাতীয় " +
                    "চাঁদ দেখা কমিটির ঘোষণার সঙ্গে মিলিয়ে নিন।",
                    color = TextMuted, fontSize = 12.sp)
            }
            item { Text("আগামী ৩০ দিন", color = Mint, fontWeight = FontWeight.Bold) }
            items((0..29).map { today.plusDays(it.toLong()) }) { d ->
                val h = Hijri.fromGregorian(d)
                InfoCard(listOf(d.toString() to "${h.day} ${h.monthName} ${h.year}"))
            }
            item { Text("ইসলামী গুরুত্বপূর্ণ তারিখ (হিজরি)", color = Mint,
                fontWeight = FontWeight.Bold) }
            items(events) { (m, d, title) ->
                InfoCard(listOf(title to "$d ${Hijri.MONTHS[m - 1]}"))
            }
        }
    }
}

@Composable
private fun QiblaScreen(store: TaqwaStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val qibla = PrayerTimes.qiblaBearing(store.lat, store.lon)
    var heading by remember { mutableStateOf<Double?>(null) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val matrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                val orientation = FloatArray(3)
                SensorManager.getOrientation(matrix, orientation)
                var deg = Math.toDegrees(orientation[0].toDouble())
                if (deg < 0) deg += 360
                heading = deg
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    ScreenShell("কিবলা কম্পাস", onBack) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(store.placeName, color = TextMuted)
            Text("কিবলার দিক: ${"%.0f".format(qibla)}°", color = Mint,
                fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(if (heading == null) "কম্পাস সেন্সর পাওয়া যাচ্ছে না বা চালু হচ্ছে…"
                 else "ফোনের দিক: ${"%.0f".format(heading)}°",
                color = TextMain)
            val arrowDeg = if (heading == null) qibla else qibla - heading!!
            Canvas(Modifier.size(240.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                drawCircle(color = Color(0xFF245B39), radius = size.minDimension / 2,
                    center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
                val rad = Math.toRadians(arrowDeg - 90)
                val end = Offset(center.x + (size.minDimension / 2.4f) * cos(rad).toFloat(),
                    center.y + (size.minDimension / 2.4f) * sin(rad).toFloat())
                drawLine(color = Color(0xFF39E98B), start = center, end = end, strokeWidth = 10f)
                drawCircle(color = Color(0xFFF7FFF9), radius = 12f, center = center)
            }
            Text("তীরটি কিবলার দিকে নির্দেশ করে। ধাতব বস্তু থেকে দূরে ফোনটি সমতল রাখুন।",
                color = TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AlarmSettingsScreen(store: TaqwaStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var delay by remember { mutableStateOf(store.alarmDelayAfter) }
    var status by remember { mutableStateOf("") }
    ScreenShell("নামাজের অ্যালার্ম", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PrayerTimes.PRAYERS) { (id, name) ->
                var on by remember(id) { mutableStateOf(store.alarmEnabled(id)) }
                Card(colors = CardDefaults.cardColors(containerColor = Card),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("$name ওয়াক্তের অ্যালার্ম", color = TextMain)
                        Switch(on, { on = it; store.setAlarmEnabled(id, it) })
                    }
                }
            }
            item {
                Text("স্বয়ংক্রিয় অ্যালার্মের ব্যবধান", color = TextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "ঠিক ওয়াক্তে", 5 to "৫ মিনিট পরে", 10 to "১০ মিনিট",
                        15 to "১৫ মিনিট").forEach { (v, label) ->
                        FilterChip(delay == v, { delay = v; store.alarmDelayAfter = v },
                            { Text(label) })
                    }
                }
            }
            item {
                Button(onClick = {
                    PrayerAlarmScheduler.scheduleAll(context)
                    status = "অ্যালার্ম সংরক্ষণ ও চালু হয়েছে"
                }, modifier = Modifier.fillMaxWidth()) { Text("অ্যালার্ম সংরক্ষণ ও চালু") }
            }
            if (Build.VERSION.SDK_INT >= 31) item {
                OutlinedButton(onClick = {
                    try {
                        context.startActivity(Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + context.packageName)))
                    } catch (e: Exception) { status = "অনুমতি সেটিংস খোলা যায়নি" }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("নির্ভুল সময়ে অ্যালার্মের অনুমতি")
                }
            }
            if (status.isNotEmpty()) item { Text(status, color = Mint) }
            item {
                Text("ফোনে নোটিফিকেশন ও Alarms & reminders অনুমতি সক্রিয় রাখুন। " +
                    "ফোন restart হলেও অ্যালার্ম আবার নির্ধারিত হবে।",
                    color = TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun PrayerSettingsScreen(store: TaqwaStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var method by remember { mutableStateOf(store.method) }
    var school by remember { mutableStateOf(store.school) }
    var latText by remember { mutableStateOf(store.lat.toString()) }
    var lonText by remember { mutableStateOf(store.lon.toString()) }
    var place by remember { mutableStateOf(store.placeName) }
    var status by remember { mutableStateOf("") }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) status = readGps(context, store) { la, lo ->
            latText = la.toString(); lonText = lo.toString(); place = store.placeName
        } else status = "অবস্থানের অনুমতি পাওয়া যায়নি"
    }
    ScreenShell("নামাজের সময় ও অবস্থান সেটিংস", onBack) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("হিসাবের পদ্ধতি", color = Mint, fontWeight = FontWeight.Bold) }
            items(PrayerTimes.METHODS) { (id, label) ->
                FilterChip(method == id, { method = id; store.method = id }, { Text(label) })
            }
            item {
                Text("আসরের মাজহাব", color = Mint, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(school == 1, { school = 1; store.school = 1 }, { Text("হানাফি") })
                    FilterChip(school == 0, { school = 0; store.school = 0 }, { Text("শাফেয়ি") })
                }
            }
            item { Text("সময় সমন্বয় (মিনিট, −১৫ থেকে +১৫)", color = Mint,
                fontWeight = FontWeight.Bold) }
            items(listOf("Fajr" to "ফজর", "Dhuhr" to "যোহর", "Asr" to "আসর",
                "Maghrib" to "মাগরিব", "Isha" to "এশা")) { (key, label) ->
                var value by remember(key) { mutableStateOf(store.offset(key)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = TextMain)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton({ value = (value - 1).coerceAtLeast(-15)
                            store.setOffset(key, value) }) { Text("−") }
                        Text(" $value ", color = TextMain)
                        OutlinedButton({ value = (value + 1).coerceAtMost(15)
                            store.setOffset(key, value) }) { Text("+") }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("অবস্থান", color = Mint, fontWeight = FontWeight.Bold)
                    OutlinedTextField(place, { place = it }, label = { Text("স্থানের নাম") },
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(latText, { latText = it }, label = { Text("অক্ষাংশ (latitude)") },
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(lonText, { lonText = it }, label = { Text("দ্রাঘিমাংশ (longitude)") },
                        modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        val la = latText.toDoubleOrNull(); val lo = lonText.toDoubleOrNull()
                        if (la == null || lo == null || kotlin.math.abs(la) > 90 ||
                            kotlin.math.abs(lo) > 180) {
                            status = "সঠিক অক্ষাংশ/দ্রাঘিমাংশ দিন"
                        } else {
                            store.lat = la; store.lon = lo; store.placeName = place
                            PrayerAlarmScheduler.scheduleAll(context)
                            status = "অবস্থান ও হিসাব সেটিংস সংরক্ষিত হয়েছে। অ্যালার্মও আপডেট হয়েছে।"
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("সংরক্ষণ করুন") }
                    OutlinedButton(onClick = {
                        if (ContextCompat.checkSelfPermission(context,
                                Manifest.permission.ACCESS_FINE_LOCATION) ==
                            PackageManager.PERMISSION_GRANTED) {
                            status = readGps(context, store) { la, lo ->
                                latText = la.toString(); lonText = lo.toString()
                                place = store.placeName
                            }
                        } else permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }, modifier = Modifier.fillMaxWidth()) { Text("GPS দিয়ে অবস্থান নিন") }
                    if (status.isNotEmpty()) Text(status, color = Mint, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun readGps(context: Context, store: TaqwaStore,
                    onFix: (Double, Double) -> Unit): String {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return try {
        val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        if (loc == null) {
            "GPS অবস্থান এখনো পাওয়া যায়নি; খোলা জায়গায় আবার চেষ্টা করুন বা হাতে বসান"
        } else {
            store.lat = loc.latitude; store.lon = loc.longitude
            store.placeName = "GPS অবস্থান"
            onFix(loc.latitude, loc.longitude)
            PrayerAlarmScheduler.scheduleAll(context)
            "GPS অবস্থান সংরক্ষিত হয়েছে"
        }
    } catch (e: SecurityException) {
        "অবস্থানের অনুমতি পাওয়া যায়নি"
    }
}
