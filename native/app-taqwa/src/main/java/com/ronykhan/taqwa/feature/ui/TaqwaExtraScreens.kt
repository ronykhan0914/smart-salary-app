package com.ronykhan.taqwa.feature.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import com.ronykhan.taqwa.feature.BdDivision
import com.ronykhan.taqwa.feature.BdGeo
import com.ronykhan.taqwa.feature.BdVillages
import com.ronykhan.taqwa.feature.Hijri
import com.ronykhan.taqwa.feature.LocationPurpose
import com.ronykhan.taqwa.feature.MosqueMonitor
import com.ronykhan.taqwa.feature.PrayerAlarmScheduler
import com.ronykhan.taqwa.feature.PrayerTimings
import com.ronykhan.taqwa.feature.PreciseLocation
import com.ronykhan.taqwa.feature.PreciseLocationResult
import com.ronykhan.taqwa.feature.PrayerTimes
import com.ronykhan.taqwa.feature.TalimLibrary
import com.ronykhan.taqwa.feature.TaqwaCalendar
import com.ronykhan.taqwa.feature.TaqwaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * তাকওয়া বাকি স্ক্রিন — মূল namaz-module.js হুবহু:
 * location, timetable, warnings, alarm:<id>, prayer-settings,
 * prayer-calendar, prayer-qibla, prayer-nafl, mosques, goals, ramadan,
 * talim, quran, messages/settings/history।
 */

/**
 * GPS অবস্থান সংরক্ষণ — একমাত্র shared engine (PreciseLocation):
 * একাধিক পাঠ থেকে সেরা, gate (≤৫০ ভালো, ৫০–১০০ সতর্কতাসহ, >১০০
 * স্থায়ী নয়, অজানা নির্ভুলতা বাতিল), live ±মিটার [onProgress]-এ।
 * সফল হলে পুরোনো এলাকার নাম মুছে fix বসে, তারপর অফলাইন নিকটতম
 * গ্রাম/এলাকা (BdVillages.nearest, ২৫ কিমি-র মধ্যে হলে পূর্ণ পথসহ);
 * না পেলে Nominatim reverse geocode-এর নাম BdGeo hierarchy-র সঙ্গে
 * হুবহু মিললেই বসে — ভুল এলাকার নাম দেখায় না।
 * gpsTimestamp = fix-এর নিজের সময়।
 */
internal suspend fun saveGpsLocation(
    context: Context,
    store: TaqwaStore,
    onProgress: (String) -> Unit = {}
): String {
    val result = PreciseLocation.request(
        context, LocationPurpose.GENERAL, onProgress
    )
    val success = when (result) {
        is PreciseLocationResult.Failure -> return result.message
        is PreciseLocationResult.Success -> result
    }
    val fix = success.fix
    store.applyPreciseGpsFix(fix)
    PrayerAlarmScheduler.scheduleAll(context)
    val nearest = withContext(Dispatchers.IO) {
        BdVillages.nearest(context, fix.latitude, fix.longitude)
    }
    if (nearest != null &&
        (nearest.distanceKm ?: Double.MAX_VALUE) <= 25.0
    ) {
        store.country = "বাংলাদেশ"; store.countryCode = "BD"
        store.division = nearest.division
        store.district = nearest.district
        store.upazila = nearest.upazila
        store.union = nearest.union
        store.village = nearest.village
        store.placeName = nearest.name
    } else withContext(Dispatchers.IO) {
        try {
            val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2" +
                "&lat=${fix.latitude}&lon=${fix.longitude}&zoom=10&accept-language=bn"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 7000; conn.readTimeout = 7000
            conn.setRequestProperty("Accept-Language", "bn")
            conn.setRequestProperty("User-Agent", "TaqwaNative")
            if (conn.responseCode == 200) {
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val a = j.optJSONObject("address") ?: JSONObject()
                fun clean(name: String): String = name.trim()
                    .removeSuffix(" বিভাগ").removeSuffix(" জেলা")
                    .removeSuffix(" উপজেলা").removeSuffix(" Division")
                    .removeSuffix(" District").trim()
                val country = a.optString("country")
                if (country.contains("বাংলাদেশ") ||
                    country.contains("Bangladesh", true)
                ) {
                    store.country = "বাংলাদেশ"; store.countryCode = "BD"
                    val division = BdGeo.divisions(context).firstOrNull {
                        it.name == clean(a.optString("state",
                            a.optString("region")))
                    }
                    val district = division?.districts?.firstOrNull {
                        it.name == clean(a.optString("county",
                            a.optString("state_district")))
                    }
                    val upazila = district?.upazilas?.firstOrNull { upa ->
                        listOf("city_district", "town", "suburb", "municipality")
                            .any { key -> upa.name == clean(a.optString(key)) }
                    }
                    if (division != null) store.division = division.name
                    if (district != null) store.district = district.name
                    if (upazila != null) store.upazila = upazila.name
                    val village = clean(a.optString("village",
                        a.optString("neighbourhood", a.optString("hamlet"))))
                    if (upazila != null && village.isNotBlank() &&
                        village != upazila.name
                    ) {
                        store.village = village
                    }
                    val place = listOf(village, clean(a.optString("town")),
                        clean(a.optString("city")), district?.name ?: "")
                        .firstOrNull { it.isNotBlank() }
                    if (place != null) store.placeName = place
                } else if (country.isNotBlank()) {
                    store.country = country; store.countryCode = "OTHER"
                    val place = listOf(
                        a.optString("city"), a.optString("town"),
                        a.optString("state")
                    ).firstOrNull { it.isNotBlank() }
                    if (place != null) store.placeName = place
                }
            }
        } catch (e: Exception) { }
    }
    return "GPS অবস্থান স্থায়ীভাবে সংরক্ষিত: নির্ভুলতা " +
        PreciseLocation.accuracyText(fix.accuracyMeters) +
        (success.warningMessage?.let { " $it" } ?: "")
}

/** Precise অনুমতি না পেলে: শুধু Approximate থাকলে আলাদা স্পষ্ট বার্তা। */
internal fun coarseOrDeniedMessage(context: Context): String {
    val coarse = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return if (coarse)
        "শুধু আনুমানিক (Approximate) অবস্থানের অনুমতি দেওয়া আছে, তাই " +
            "নির্ভুল GPS অবস্থান স্থায়ী করা হয়নি। করণীয়: ফোনের সেটিংসে " +
            "তাকওয়া অ্যাপের Location অনুমতিতে Precise বেছে নিন, তারপর " +
            "আবার চেষ্টা করুন।"
    else
        "GPS-এর Precise Location অনুমতি দিন। করণীয়: আবার চেষ্টা করে " +
            "Precise (নির্ভুল) অবস্থানের অনুমতি দিন।"
}

/** নামাজের স্থান নির্বাচন — মূল locationView() হুবহু। */
@Composable
internal fun LocationScreen(store: TaqwaStore, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf(store.countryCode) }
    var division by remember { mutableStateOf(store.division) }
    var district by remember { mutableStateOf(store.district) }
    var upazila by remember { mutableStateOf(store.upazila) }
    var union by remember { mutableStateOf(store.union) }
    var village by remember { mutableStateOf(store.village) }
    var otherCountry by remember { mutableStateOf(
        if (store.countryCode == "OTHER") store.country else "") }
    var latText by remember { mutableStateOf(store.lat.toString()) }
    var lonText by remember { mutableStateOf(store.lon.toString()) }
    // BdGeo তালিকা main thread-এ নয়: IO-তে parse হয়ে আসে।
    val divisions by produceState<List<BdDivision>>(emptyList()) {
        value = withContext(Dispatchers.IO) { BdGeo.divisions(context) }
    }
    val selDiv = divisions.firstOrNull { it.name == division }
    val selDist = selDiv?.districts?.firstOrNull { it.name == district }
    val selUpa = selDist?.upazilas?.firstOrNull { it.name == upazila }
    fun runGps() {
        status = "নির্ভুল GPS অবস্থান সংগ্রহ হচ্ছে…"
        scope.launch {
            status = saveGpsLocation(context, store) { progress ->
                status = progress
            }
            // স্ক্রিনের ধাপগুলো সংরক্ষিত অবস্থার সঙ্গে মেলানো (পুরোনো নাম নয়)
            countryCode = store.countryCode
            division = store.division; district = store.district
            upazila = store.upazila; union = store.union
            village = store.village
            latText = store.lat.toString(); lonText = store.lon.toString()
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runGps()
        else status = coarseOrDeniedMessage(context)
    }
    TaqwaShell("নামাজের স্থান নির্বাচন", back) {
        item {
            GoldCard {
                Text("📍 আপনার অবস্থান", color = TGold, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold)
                Text("GPS ব্যবহার করুন অথবা নিচের তালিকা থেকে স্থান নির্বাচন করুন।",
                    color = TMuted, fontSize = 13.sp)
                GoldButton("◎ GPS দিয়ে বর্তমান স্থান নিন") {
                    if (ContextCompat.checkSelfPermission(context,
                            Manifest.permission.ACCESS_FINE_LOCATION) ==
                        PackageManager.PERMISSION_GRANTED) {
                        runGps()
                    } else {
                        permissionLauncher.launch(
                            Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                }
                DropDown("দেশ", listOf("BD" to "বাংলাদেশ", "OTHER" to "অন্যান্য দেশ"),
                    countryCode) {
                    countryCode = it
                    division = ""; district = ""; upazila = ""; union = ""; village = ""
                }
                if (countryCode == "OTHER") {
                    OutlinedTextField(otherCountry, { otherCountry = it },
                        label = { Text("দেশের নাম") }, placeholder = { Text("দেশের নাম") },
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(latText, { latText = it },
                        label = { Text("অক্ষাংশ") }, placeholder = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(lonText, { lonText = it },
                        label = { Text("দ্রাঘিমাংশ") }, placeholder = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth())
                } else {
                    DropDown("বিভাগ",
                        listOf("" to "নির্বাচন করুন") +
                            divisions.map { it.name to it.name }, division) {
                        division = it; district = ""; upazila = ""; union = ""; village = ""
                    }
                    DropDown("জেলা",
                        listOf("" to "নির্বাচন করুন") +
                            (selDiv?.districts?.map { it.name to it.name } ?: emptyList()),
                        district) {
                        district = it; upazila = ""; union = ""; village = ""
                    }
                    DropDown("উপজেলা / থানা",
                        listOf("" to "নির্বাচন করুন") +
                            (selDist?.upazilas?.map { it.name to it.name } ?: emptyList()),
                        upazila) {
                        upazila = it; union = ""; village = ""
                    }
                    DropDown("ইউনিয়ন / পৌরসভা",
                        listOf("" to "নির্বাচন করুন") +
                            (selUpa?.unions?.map { it.name to it.name } ?: emptyList()),
                        union) {
                        union = it; village = ""
                    }
                    OutlinedTextField(village, { village = it },
                        label = { Text("গ্রাম / এলাকা") },
                        placeholder = { Text("গ্রাম, মহল্লা বা এলাকার নাম") },
                        modifier = Modifier.fillMaxWidth())
                    // নির্বাচিত ইউনিয়ন/পৌরসভার পূর্ণ গ্রাম/মৌজা/এলাকা
                    // তালিকা (BdVillages) থেকে সাজেশন, বাংলা/ইংরেজি
                    // দুই নামেই; সঙ্গে সংরক্ষিত গ্রাম। Asset পড়া ও
                    // সাজেশন ছাঁকনি main thread-এ নয়।
                    val villageSuggestions by produceState<List<String>>(
                        emptyList(), division, district, upazila, union, village
                    ) {
                        value = withContext(Dispatchers.IO) {
                            if (union.isBlank()) {
                                store.villageSuggestions(union, village)
                            } else {
                                BdVillages.suggestionsFor(
                                    context,
                                    BdGeo.unionIndex(
                                        context, division, district,
                                        upazila, union
                                    ),
                                    store.savedVillages(union) +
                                        listOf(store.village),
                                    village
                                )
                            }
                        }
                    }
                    villageSuggestions.forEach { suggestion ->
                        GoldOutlineButton(suggestion, Modifier.fillMaxWidth()) {
                            village = suggestion
                        }
                    }
                }
                GoldButton("এই অবস্থান সংরক্ষণ করুন") {
                    store.countryCode = countryCode
                    if (countryCode == "OTHER") {
                        val la = latText.toDoubleOrNull()
                        val lo = lonText.toDoubleOrNull()
                        if (la == null || lo == null ||
                            kotlin.math.abs(la) > 90 || kotlin.math.abs(lo) > 180) {
                            status = "সঠিক অক্ষাংশ/দ্রাঘিমাংশ দিন"
                            return@GoldButton
                        }
                        store.country = otherCountry.trim()
                        store.lat = la; store.lon = lo
                        store.clearLocationHierarchy()
                        store.gpsVerified = false
                        store.placeName = otherCountry.trim()
                            .ifBlank { "অন্যান্য দেশ" }
                    } else {
                        store.country = "বাংলাদেশ"
                        store.division = division; store.district = district
                        store.upazila = upazila; store.union = union
                        store.village = village.trim()
                        store.rememberVillage(union, village)
                        val selUnion = selUpa?.unions?.firstOrNull { it.name == union }
                        val coords = listOf(
                            selUnion?.lat to selUnion?.lon,
                            selUpa?.lat to selUpa?.lon,
                            selDist?.lat to selDist?.lon,
                            selDiv?.lat to selDiv?.lon
                        ).firstOrNull { it.first != null && it.second != null }
                        if (coords != null) {
                            store.lat = coords.first!!; store.lon = coords.second!!
                        }
                        store.gpsVerified = false
                        store.placeName = store.locationSummary()
                    }
                    PrayerAlarmScheduler.scheduleAll(context)
                    status = "অবস্থান সংরক্ষিত হয়েছে"
                    toast(context, "অবস্থান সংরক্ষিত হয়েছে")
                }
                Text("নির্বাচিত স্থান: ${store.locationSummary()}", color = TText,
                    fontWeight = FontWeight.Bold)
                Text("নামাজের সময় নির্বাচিত স্থান ও GPS স্থানাঙ্কের ভিত্তিতে গণনা হয়। " +
                    "ইউনিয়ন/গ্রাম পর্যায়ে স্থানাঙ্ক না থাকলে জেলা বা GPS স্থানাঙ্ক ব্যবহৃত হয়।",
                    color = TMuted, fontSize = 12.sp)
                if (status.isNotEmpty()) Text(status, color = TGold, fontSize = 13.sp)
            }
        }
    }
}

/** নামাজের সময়সূচী — মূল timetableView() হুবহু প্যানেল ক্রম। */
@Composable
internal fun TimetableScreen(store: TaqwaStore, go: (String) -> Unit, back: () -> Unit) {
    val today = TaqwaCalendar.today()
    val now = rememberNow()
    val timings = remember(store.lat, store.lon, store.method, store.school, today) {
        store.timings(today)
    }
    val tomorrow = remember(today) { store.timings(today.plusDays(1)) }
    val labels = TaqwaCalendar.labels(today)
    val hijriLabel = if (PrayerTimings.minutes(timings.maghrib) <=
        now.hour * 60 + now.minute)
        TaqwaCalendar.hijriLabel(today.plusDays(1)) else labels.hijri
    val windows = TaqwaCalendar.waqtWindows(timings, tomorrow.fajr)
    val seq = listOf(
        Triple("ফজর", "fajr", timings.fajr to timings.sunrise),
        Triple("যোহর", "dhuhr", timings.dhuhr to timings.asr),
        Triple("আসর", "asr", timings.asr to timings.maghrib),
        Triple("মাগরিব", "maghrib", timings.maghrib to timings.isha),
        Triple("ইশা", "isha", timings.isha to tomorrow.fajr)
    )
    val nowMins = now.hour * 60 + now.minute
    val activeIdx = seq.indexOfFirst { (_, _, range) ->
        val start = PrayerTimings.minutes(range.first)
        val end = PrayerTimings.minutes(range.second)
        if (end > start) nowMins in start until end else nowMins >= start
    }
    val nextIdx = seq.indexOfFirst {
        PrayerTimings.minutes(it.third.first) > nowMins
    }
    fun secondsUntil(hhmm: String, plusDay: Boolean = false): Long {
        val mins = PrayerTimings.minutes(hhmm)
        var target = today.atTime(mins / 60, mins % 60)
        if (plusDay || target.isBefore(now)) target = target.plusDays(1)
        return java.time.Duration.between(now, target).seconds
    }
    val nafl = TaqwaCalendar.naflTimes(timings)
    val forbidden = TaqwaCalendar.forbiddenTimes(timings)
    val qibla = PrayerTimes.qiblaBearing(store.lat, store.lon)
    TaqwaShell("নামাজের সময়সূচী", back) {
        item {
            GoldCard {
                Column(Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(labels.english, color = TText, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold)
                    Text(labels.bangla, color = TText, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text(hijriLabel, color = TText, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text(labels.season, color = TGoldSoft, fontSize = 13.sp)
                }
            }
        }
        if (TaqwaCalendar.isRamadanDate(today)) item {
            GoldCard {
                Text("রমজানের সাহরি ও ইফতারের সময়", color = TGoldDeep,
                    fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldCard(Modifier.weight(1f)) {
                        Text("🌅 সাহরি শেষ", color = TGoldSoft, fontSize = 12.sp)
                        Text(TaqwaCalendar.clock(timings.sehriEnd), color = TText,
                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    GoldCard(Modifier.weight(1f)) {
                        Text("🌇 ইফতার", color = TGoldSoft, fontSize = 12.sp)
                        Text(TaqwaCalendar.clock(timings.iftar), color = TText,
                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("অবস্থানভিত্তিক গণনা: ফজরের ৩ মিনিট আগে সাহরির সতর্কতামূলক শেষ সময়, " +
                    "সূর্যাস্তের ৩ মিনিট পরে ইফতার। জেলার ইসলামিক ফাউন্ডেশনের প্রকাশিত " +
                    "সময়সূচি অগ্রাধিকার পাবে।", color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("🕌 পাঁচ ওয়াক্তের নামাজ", color = TGoldDeep,
                            fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(store.locationSummary(), color = TGoldSoft, fontSize = 12.sp)
                    }
                    GoldOutlineButton("অবস্থান ›") { go("location") }
                }
                Text("প্রতিটি ওয়াক্তের বেল থেকে আলাদা এলার্ম পেজ খুলে ফোনের Default Clock-এ সময় সেট করুন।",
                    color = TMuted, fontSize = 12.sp)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF254F39)),
                    shape = RoundedCornerShape(15.dp),
                    modifier = Modifier.fillMaxWidth()
                        .border(1.dp, Color(0xFFB89B4D), RoundedCornerShape(15.dp))) {
                    Column(Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (activeIdx >= 0) {
                            val active = seq[activeIdx]
                            val next = seq[(activeIdx + 1) % seq.size]
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("বর্তমান ওয়াক্ত চলছে", color = TGoldSoft,
                                        fontSize = 11.sp)
                                    Text(active.first, color = TText, fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("ওয়াক্ত শেষ হতে বাকি", color = TGoldSoft,
                                        fontSize = 11.sp)
                                    Text(countdownText(secondsUntil(active.third.second,
                                        activeIdx == seq.lastIndex)),
                                        color = TGoldDeep, fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("পরবর্তী ${next.first} শুরু হবে",
                                    color = TGoldSoft, fontSize = 12.sp)
                                Text(countdownText(secondsUntil(active.third.second,
                                    activeIdx == seq.lastIndex)), color = TText,
                                    fontWeight = FontWeight.Bold)
                            }
                        } else if (nextIdx >= 0) {
                            val next = seq[nextIdx]
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("পরবর্তী ওয়াক্ত", color = TGoldSoft, fontSize = 11.sp)
                                    Text(next.first, color = TText, fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("ওয়াক্ত শুরু হতে বাকি", color = TGoldSoft,
                                        fontSize = 11.sp)
                                    Text(countdownText(secondsUntil(next.third.first)),
                                        color = TGoldDeep, fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                windows.forEachIndexed { i, (name, start, end) ->
                    val isCurrent = i == activeIdx
                    Card(colors = CardDefaults.cardColors(
                        containerColor = if (isCurrent) Color(0xFF31543C) else TPanel2),
                        shape = RoundedCornerShape(15.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp,
                            if (isCurrent) TGoldDeep else Color(0xFF557A60),
                            RoundedCornerShape(15.dp))) {
                        Row(Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(listOf("🌅", "☀️", "🌤️", "🌇", "🌙")[i], fontSize = 24.sp)
                            Text(name, color = TText, fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(56.dp))
                            Column(Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("শুরু", color = TGoldSoft, fontSize = 10.sp)
                                Text(start, color = TText, fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp)
                            }
                            Column(Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("শেষ", color = TGoldSoft, fontSize = 10.sp)
                                Text(end, color = TText, fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp)
                            }
                            Text("🔔", fontSize = 20.sp,
                                modifier = Modifier.clickable {
                                    go("alarm:${seq[i].second}")
                                }.padding(6.dp))
                        }
                    }
                }
                Text("প্রতিটি ওয়াক্তের সময় স্থানীয় অবস্থান, নির্বাচিত গণনা পদ্ধতি ও আসরের মাযহাব অনুযায়ী নির্ধারিত।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("🌙 নফল নামাজ", color = TGoldDeep, fontWeight = FontWeight.Bold)
                    Text("সময়ভিত্তিক", color = TGoldSoft, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("☾" to ("তাহাজ্জুদ" to nafl.tahajjud),
                        "☀" to ("ইশরাক" to nafl.ishraq),
                        "🌤" to ("চাশত" to nafl.chasht),
                        "🌇" to ("আওয়াবিন" to nafl.awwabin)).forEach { (icon, pair) ->
                        Card(colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF284A37)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                                .border(1.dp, Color(0xFF8E7843),
                                    RoundedCornerShape(14.dp))) {
                            Column(Modifier.padding(8.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(icon, fontSize = 20.sp)
                                Text(pair.first, color = TText, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold)
                                Text(pair.second, color = TGoldDeep, fontSize = 10.sp,
                                    textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                GoldOutlineButton("নফল সময়ের বিস্তারিত ›") { go("prayer-nafl") }
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("নামাজের নিষিদ্ধ সময়", color = TGoldDeep,
                        fontWeight = FontWeight.Bold)
                    GoldOutlineButton("⚠ সতর্কতা") { go("warnings") }
                }
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Triple("🌅", "সূর্যোদয়", forbidden.sunrise) to
                            Color(0xFFFFD45C),
                        Triple("☀", "ইস্তিওয়া", forbidden.zenith) to Color(0xFF79C9FF),
                        Triple("🌇", "সূর্যাস্ত", forbidden.sunset) to Color(0xFFFF9B91)
                    ).forEach { (triple, color) ->
                        Card(colors = CardDefaults.cardColors(containerColor = TPanel2),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                                .border(1.dp, color.copy(alpha = 0.6f),
                                    RoundedCornerShape(14.dp))) {
                            Column(Modifier.padding(8.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(triple.first, color = color, fontSize = 20.sp)
                                Text(triple.second, color = TText, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold)
                                Text(triple.third, color = color, fontSize = 10.sp,
                                    textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("🧭 কিবলা কম্পাস", color = TGoldDeep,
                        fontWeight = FontWeight.Bold)
                    Text("GPS ও সেন্সর", color = TGoldSoft, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompassDial(qibla, null, 130)
                    Column(Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("কিবলার দিক", color = TGoldSoft, fontSize = 11.sp)
                        Text("${bn(qibla.roundToInt())}°", color = TGoldDeep,
                            fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("ফোনের দিক", color = TGoldSoft, fontSize = 11.sp)
                        Text("--°", color = TText, fontSize = 18.sp)
                    }
                }
                GoldButton("কম্পাস চালু করুন") { go("prayer-qibla") }
                GoldOutlineButton("কিবলা কম্পাস খুলুন ›") { go("prayer-qibla") }
                Text("GPS অবস্থান ছাড়া কিবলার দিক নির্ণয় সম্ভব নয়।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("🕌 মসজিদ মোড", color = TText, fontWeight = FontWeight.Bold)
                        Text("মসজিদ এলাকায় স্বয়ংক্রিয় সাইলেন্ট", color = TGoldSoft,
                            fontSize = 12.sp)
                    }
                    GoldOutlineButton("মসজিদের অবস্থান ›") { go("mosques") }
                }
                Text("স্বয়ংক্রিয় সাইলেন্টের জন্য Android DND অনুমতি ও মসজিদ জিওফেন্স প্রয়োজন।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Text("সূর্যোদয় ও সূর্যাস্তের সময়", color = TGoldDeep,
                    fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldCard(Modifier.weight(1f)) {
                        Text("পরবর্তী সূর্যোদয়", color = TGoldSoft, fontSize = 12.sp)
                        Text(TaqwaCalendar.clock(
                            if (nowMins < PrayerTimings.minutes(timings.sunrise))
                                timings.sunrise else tomorrow.sunrise),
                            color = TText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    GoldCard(Modifier.weight(1f)) {
                        Text("পরবর্তী সূর্যাস্ত", color = TGoldSoft, fontSize = 12.sp)
                        Text(TaqwaCalendar.clock(
                            if (nowMins < PrayerTimings.minutes(timings.sunset))
                                timings.sunset else tomorrow.sunset),
                            color = TText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }
        }
        item {
            GoldCard {
                GoldOutlineButton("📍 অবস্থান পরিবর্তন") { go("location") }
                Text("${store.locationSummary()} · সময় ও অবস্থানের তথ্য যাচাই সম্পন্ন।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Text("নামাজ ব্যবস্থাপনা", color = TGoldDeep, fontWeight = FontWeight.Bold)
                GoldOutlineButton("⚙ নামাজ সময় ও হিসাব সেটিংস",
                    Modifier.fillMaxWidth()) { go("prayer-settings") }
                GoldOutlineButton("📅 মাসিক নামাজ ক্যালেন্ডার",
                    Modifier.fillMaxWidth()) { go("prayer-calendar") }
                GoldOutlineButton("⚠ সতর্কতা ও প্রমাণের উৎস",
                    Modifier.fillMaxWidth()) { go("warnings") }
            }
        }
    }
}

@Composable
internal fun CompassDial(qibla: Double, heading: Double?, sizeDp: Int) {
    val arrowDeg = if (heading == null) qibla else qibla - heading
    Box(Modifier.size(sizeDp.dp)
        .background(Brush.radialGradient(listOf(Color(0xFF1A4934), Color(0xFF0A281C))),
            CircleShape)
        .border(2.dp, TGoldSoft, CircleShape),
        contentAlignment = Alignment.Center) {
        Text("N", color = TGoldDeep, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val rad = Math.toRadians(arrowDeg - 90)
            val end = Offset(
                center.x + (size.minDimension / 2.6f) * cos(rad).toFloat(),
                center.y + (size.minDimension / 2.6f) * sin(rad).toFloat())
            drawLine(color = TGoldDeep, start = center, end = end, strokeWidth = 10f)
            drawCircle(color = TGold, radius = 12f, center = center)
        }
        Text("▲", color = TGoldDeep, fontSize = 20.sp,
            modifier = Modifier.offset(
                x = (cos(Math.toRadians(arrowDeg - 90)) * sizeDp / 3.2).dp,
                y = (sin(Math.toRadians(arrowDeg - 90)) * sizeDp / 3.2).dp))
    }
}

/** নিষিদ্ধ সময়ের সতর্কতা — মূল warningsView() হুবহু। */
@Composable
internal fun WarningsScreen(store: TaqwaStore, back: () -> Unit) {
    val context = LocalContext.current
    val timings = remember { store.timingsToday() }
    val forbidden = TaqwaCalendar.forbiddenTimes(timings)
    fun openUrl(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) { toast(context, "লিংক খোলা যায়নি") }
    }
    TaqwaShell("নিষিদ্ধ সময়ের সতর্কতা", back) {
        item {
            Text("PRAYER GUIDANCE", color = TGoldSoft, fontSize = 11.sp,
                fontWeight = FontWeight.Bold)
        }
        item {
            GoldCard {
                Text("⚠ গুরুত্বপূর্ণ ফিকহি সতর্কতা", color = TGoldDeep,
                    fontWeight = FontWeight.Bold)
                Text("নিষিদ্ধ সময়ের বিধান সব ধরনের নামাজের ক্ষেত্রে একই নয়। ফরজ, কাজা, " +
                    "জানাজা ও অন্যান্য নামাজের ক্ষেত্রে প্রযোজ্য বিধান ও ব্যতিক্রম মাযহাবভেদে " +
                    "ভিন্ন হতে পারে। নিচের তথ্য সাধারণ সতর্কতা; নির্দিষ্ট পরিস্থিতিতে " +
                    "নির্ভরযোগ্য আলেমের নির্দেশনা অনুসরণ করুন।",
                    color = TText, fontSize = 13.sp, lineHeight = 22.sp)
            }
        }
        item {
            GoldCard {
                Text("🌅 ১. সূর্যোদয়ের সময়", color = Color(0xFFFFD45C),
                    fontWeight = FontWeight.Bold)
                Text(forbidden.sunrise, color = TText, fontWeight = FontWeight.Bold)
                Text("সূর্য উদয়ের সময় নামাজ আদায় থেকে বিরত থাকার বিধান রয়েছে। সূর্য ওঠার " +
                    "পর নিষিদ্ধ সময় শেষ হওয়ার সীমা স্থানীয় সূর্যোদয় ও অনুসৃত ফিকহি " +
                    "নির্দেশনা অনুযায়ী নির্ধারিত হবে।",
                    color = TText, fontSize = 13.sp, lineHeight = 22.sp)
            }
        }
        item {
            GoldCard {
                Text("☀ ২. ইস্তিওয়ার সময়", color = Color(0xFF79C9FF),
                    fontWeight = FontWeight.Bold)
                Text(forbidden.zenith, color = TText, fontWeight = FontWeight.Bold)
                Text("সূর্য মধ্যাকাশে অবস্থানকালে নামাজ আদায় থেকে বিরত থাকার বিধান রয়েছে। " +
                    "সঠিক সীমা স্থানীয় সৌর-হিসাব ও যোহরের প্রকৃত সময়ের ভিত্তিতে নির্ধারণ " +
                    "করতে হবে।", color = TText, fontSize = 13.sp, lineHeight = 22.sp)
            }
        }
        item {
            GoldCard {
                Text("🌇 ৩. সূর্যাস্তের সময়", color = Color(0xFFFF9B91),
                    fontWeight = FontWeight.Bold)
                Text(forbidden.sunset, color = TText, fontWeight = FontWeight.Bold)
                Text("সূর্যাস্তের সময়ের বিধান বিশেষভাবে সংবেদনশীল। ফরজ, কাজা, জানাজা ও " +
                    "অন্যান্য নামাজের বিধান এক নয়। স্থানীয় সময় এবং অনুসৃত মাযহাব অনুযায়ী " +
                    "যাচাইকৃত নির্দেশনা অনুসরণ করুন।",
                    color = TText, fontSize = 13.sp, lineHeight = 22.sp)
            }
        }
        item {
            GoldCard {
                Text("সময়গুলো অবস্থানভিত্তিক গণনা। কোনো আনুমানিক সময়কে চূড়ান্ত শরয়ি " +
                    "সীমা হিসেবে দেখানো হবে না।", color = TGoldSoft, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Text("তথ্যসূত্র ও প্রমাণ", color = TGoldDeep, fontWeight = FontWeight.Bold)
                Text("১. সহিহ মুসলিম ৮৩১ — তিনটি নির্দিষ্ট সময়ে নামাজ আদায়ের নিষেধাজ্ঞা।",
                    color = TMuted, fontSize = 12.sp)
                Text("হাদিসের মূল পাঠ", color = Color(0xFFFFE47A), fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        openUrl("https://sunnah.com/muslim:831") })
                Text("২. সহিহ মুসলিম ৮২৬ — ফজরের পর সূর্যোদয় পর্যন্ত এবং আসরের পর " +
                    "সূর্যাস্ত পর্যন্ত নামাজের নিষেধ।", color = TMuted, fontSize = 12.sp)
                Text("হাদিসের মূল পাঠ", color = Color(0xFFFFE47A), fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        openUrl("https://sunnah.com/muslim:826") })
                Text("৩. সময়ের জ্যোতির্বৈজ্ঞানিক গণনা: Aladhan Prayer Times API। " +
                    "সৌর গণনার পদ্ধতি-রেফারেন্স: NOAA Solar Calculator " +
                    "(পদ্ধতিগত রেফারেন্স; একক কর্তৃত্বপূর্ণ ধর্মীয় উৎস নয়)।",
                    color = TMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Aladhan Prayer Times API", color = Color(0xFFFFE47A),
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            openUrl("https://aladhan.com/prayer-times-api") })
                    Text("NOAA Solar Calculator", color = Color(0xFFFFE47A),
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            openUrl("https://gml.noaa.gov/grad/solcalc/calcdetails.html") })
                }
            }
        }
    }
}

/** সময় বাছাই (মূল time input-এর Native রূপ), মান "HH:mm"। */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickButton(label: String, value: String, enabled: Boolean = true,
                            onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, color = TGoldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        OutlinedButton({ if (enabled) open = true }, Modifier.fillMaxWidth(),
            enabled = enabled, shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = TPanel2, contentColor = TText)) {
            Text(if (value.isBlank()) "সময় নির্বাচন করুন"
                 else TaqwaCalendar.clock(value), fontWeight = FontWeight.Bold)
        }
    }
    if (open) {
        val parts = value.split(":").mapNotNull { it.toIntOrNull() }
        val state = rememberTimePickerState(
            initialHour = parts.getOrElse(0) { 12 },
            initialMinute = parts.getOrElse(1) { 0 }, is24Hour = false)
        AlertDialog(onDismissRequest = { open = false },
            title = { Text(label) },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    onPick("%02d:%02d".format(state.hour, state.minute))
                    open = false
                }) { Text("ঠিক আছে") }
            },
            dismissButton = { TextButton({ open = false }) { Text("বাতিল") } })
    }
}

/** ওয়াক্তের এলার্ম সেটিংস — মূল prayerAlarmView() হুবহু। */
@Composable
internal fun AlarmScreen(store: TaqwaStore, prayerId: String, back: () -> Unit) {
    val context = LocalContext.current
    val prayer = PrayerTimes.PRAYERS.firstOrNull { it.first == prayerId }
    if (prayer == null) {
        TaqwaShell("তাকওয়া", back) {
            item { Text("নামাজের ওয়াক্ত পাওয়া যায়নি।", color = TText) }
        }
        return
    }
    var waqtEnabled by remember { mutableStateOf(store.alarmEnabled(prayerId)) }
    var manual by remember { mutableStateOf(store.alarmManual(prayerId)) }
    var manualTime by remember { mutableStateOf(store.alarmManualTime(prayerId)) }
    var delay by remember { mutableStateOf(store.alarmDelay(prayerId)) }
    var jamaatEnabled by remember { mutableStateOf(store.jamaatEnabled(prayerId)) }
    var jamaatTime by remember { mutableStateOf(store.jamaatTime(prayerId)) }
    var status by remember { mutableStateOf(
        "ফোনে নোটিফিকেশন ও Alarms & reminders অনুমতি সক্রিয় রাখুন।") }
    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.getParcelableExtra<Uri>(
            RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) {
            store.alarmRingtoneUri = uri.toString()
            status = "অ্যালার্ম রিংটোন নির্বাচিত হয়েছে"
        }
    }
    fun save() {
        store.setAlarmEnabled(prayerId, waqtEnabled)
        store.setAlarmManual(prayerId, manual)
        store.setAlarmManualTime(prayerId, manualTime)
        store.setAlarmDelay(prayerId, delay)
        store.setJamaatEnabled(prayerId, jamaatEnabled)
        store.setJamaatTime(prayerId, jamaatTime)
        PrayerAlarmScheduler.scheduleAll(context)
    }
    TaqwaShell("${prayer.second} এলার্ম সেটিংস", back) {
        item {
            GoldCard {
                Text("${prayer.second} · স্বয়ংক্রিয় অ্যালার্ম", color = TGold,
                    fontWeight = FontWeight.Bold)
                Text("ওয়াক্তের অ্যালার্ম স্বয়ংক্রিয়ভাবে গণনা হয়। জামাতের সময় Android-এর " +
                    "ঘড়ির সময়-নির্বাচক দিয়ে নির্ধারণ করুন।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Text("১. ওয়াক্তের অ্যালার্ম", color = TGold, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(waqtEnabled, { waqtEnabled = it })
                    Text("ওয়াক্তের অ্যালার্ম চালু", color = TText)
                }
                if (prayerId == "dhuhr") {
                    Text("নির্ধারিত যোহর / জুম্মার অ্যালার্ম", color = TGoldSoft,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton({}, Modifier.fillMaxWidth(), enabled = false) {
                        Text(if (TaqwaCalendar.today().dayOfWeek ==
                                java.time.DayOfWeek.FRIDAY)
                            "১২:৩০ PM" else "১২:৪৫ PM",
                            fontWeight = FontWeight.Bold)
                    }
                    Text("সাধারণ দিন ১২:৪৫ PM · শুক্রবার ১২:৩০ PM",
                        color = TMuted, fontSize = 12.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(manual, { manual = it })
                        Text("নিজে অ্যালার্মের সময় নির্ধারণ", color = TText)
                    }
                    TimePickButton("ওয়াক্তের অ্যালার্মের সময়", manualTime, manual) {
                        manualTime = it
                    }
                    DropDown("স্বয়ংক্রিয় অ্যালার্মের ব্যবধান", listOf(
                        0 to "ঠিক ওয়াক্তে", 5 to "৫ মিনিট পরে · ডিফল্ট",
                        10 to "১০ মিনিট পরে", 15 to "১৫ মিনিট পরে"), delay) {
                        delay = it; manual = false
                    }
                }
            }
        }
        item {
            GoldCard {
                Text("২. জামাতের অ্যালার্ম", color = TGold, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(jamaatEnabled, { jamaatEnabled = it })
                    Text("জামাতের অ্যালার্ম চালু", color = TText)
                }
                TimePickButton("মসজিদের জামাতের সময়", jamaatTime) { jamaatTime = it }
            }
        }
        item {
            GoldCard {
                GoldButton("অ্যালার্ম সংরক্ষণ ও চালু") {
                    save(); status = "অ্যালার্ম সংরক্ষণ ও চালু হয়েছে"
                    toast(context, "অ্যালার্ম সংরক্ষণ ও চালু হয়েছে")
                }
                GoldOutlineButton("ফোনের অ্যালার্ম রিংটোন নির্বাচন",
                    Modifier.fillMaxWidth()) {
                    try {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,
                                RingtoneManager.TYPE_ALARM)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,
                                "অ্যালার্ম রিংটোন নির্বাচন")
                        if (store.alarmRingtoneUri.isNotBlank()) {
                            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                Uri.parse(store.alarmRingtoneUri))
                        }
                        ringtoneLauncher.launch(intent)
                    } catch (e: Exception) {
                        status = "রিংটোন নির্বাচন খোলা যায়নি"
                    }
                }
                GoldOutlineButton("ফোনের Clock অ্যাপে সময় নিশ্চিত ও অ্যালার্ম যোগ",
                    Modifier.fillMaxWidth()) {
                    val timings = store.timingsToday()
                    val mins = when {
                        prayerId == "dhuhr" ->
                            if (TaqwaCalendar.today().dayOfWeek ==
                                java.time.DayOfWeek.FRIDAY) 12 * 60 + 30 else 12 * 60 + 45
                        manual && manualTime.isNotBlank() ->
                            PrayerTimings.minutes(manualTime)
                        else -> PrayerTimings.minutes(timings.byId(prayerId)) + delay
                    }
                    try {
                        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                            .putExtra(AlarmClock.EXTRA_HOUR, (mins / 60) % 24)
                            .putExtra(AlarmClock.EXTRA_MINUTES, mins % 60)
                            .putExtra(AlarmClock.EXTRA_MESSAGE,
                                "${prayer.second} নামাজের অ্যালার্ম")
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        status = "ফোনের Clock অ্যাপ খোলা যায়নি"
                    }
                }
                GoldOutlineButton("নির্ভুল সময়ে অ্যালার্মের অনুমতি",
                    Modifier.fillMaxWidth()) {
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            context.startActivity(Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + context.packageName)))
                            status = "Android-এর Alarms & reminders সেটিংস খুলেছে। " +
                                "অনুমতি দিয়ে অ্যাপে ফিরে অ্যালার্ম সংরক্ষণ চাপুন।"
                        } catch (e: Exception) {
                            status = "অনুমতি সেটিংস খোলা যায়নি"
                        }
                    } else {
                        status = "এই Android সংস্করণে আলাদা নির্ভুল অ্যালার্ম অনুমতি লাগে না।"
                    }
                }
                Text(status, color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldOutlineButton("‹ সময়সূচিতে ফিরে যান", Modifier.fillMaxWidth()) { back() }
        }
    }
}

/** নামাজ সময় ও হিসাব সেটিংস — মূল prayerSettingsView() হুবহু। */
@Composable
internal fun PrayerSettingsScreen(store: TaqwaStore, go: (String) -> Unit,
                                  back: () -> Unit) {
    val context = LocalContext.current
    var method by remember { mutableStateOf(store.method) }
    var school by remember { mutableStateOf(store.school) }
    val offsetKeys = listOf("Fajr" to "ফজর", "Dhuhr" to "যোহর", "Asr" to "আসর",
        "Maghrib" to "মাগরিব", "Isha" to "ইশা")
    val offsetTexts = remember {
        mutableStateMapOf<String, String>().apply {
            offsetKeys.forEach { (k, _) -> put(k, store.offset(k).toString()) }
        }
    }
    var status by remember { mutableStateOf(
        "বর্তমান গণনা Aladhan API ব্যবহার করে। অফলাইন হলে একই পদ্ধতি ও সেটিংসের " +
            "সর্বশেষ সংরক্ষিত সময় ব্যবহৃত হবে।") }
    TaqwaShell("নামাজ সময় ও হিসাব সেটিংস", back) {
        item {
            GoldCard {
                Text("সময় নির্ণয়ের পদ্ধতি", color = TGold, fontWeight = FontWeight.Bold)
                DropDown("গণনা পদ্ধতি", listOf(
                    1 to "Karachi University", 2 to "ISNA",
                    3 to "Muslim World League", 4 to "Umm al-Qura",
                    5 to "Egyptian General Authority", 8 to "Gulf Region",
                    10 to "Qatar"), method) { method = it }
                DropDown("আসরের মাজহাব", listOf(1 to "হানাফি", 0 to "শাফিঈ"),
                    school) { school = it }
                Text("ব্যক্তিগত সময় সমন্বয়", color = TGold, fontWeight = FontWeight.Bold)
                offsetKeys.forEach { (key, label) ->
                    OutlinedTextField(offsetTexts[key] ?: "0",
                        { offsetTexts[key] = it },
                        label = { Text("$label সময় সমন্বয় (মিনিট)") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth())
                }
                GoldButton("সেটিংস সংরক্ষণ ও সময় পুনর্গণনা") {
                    store.method = method; store.school = school
                    offsetKeys.forEach { (key, _) ->
                        val v = offsetTexts[key]?.toIntOrNull() ?: 0
                        store.setOffset(key, v.coerceIn(-15, 15))
                        offsetTexts[key] = store.offset(key).toString()
                    }
                    PrayerAlarmScheduler.scheduleAll(context)
                    status = "সেটিংস সংরক্ষিত হয়েছে। সময় পুনর্গণনা ও অ্যালার্ম হালনাগাদ হয়েছে।"
                    toast(context, "সেটিংস সংরক্ষিত হয়েছে")
                }
                Text(status, color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Text("তথ্য উৎস ও অগ্রাধিকার", color = TGold, fontWeight = FontWeight.Bold)
                Text("১. নির্বাচিত গণনা পদ্ধতি ও মাজহাব অনুযায়ী Aladhan API। " +
                    "২. একই সেটিংসের সর্বশেষ সংরক্ষিত অফলাইন সময়। ইসলামিক ফাউন্ডেশনের " +
                    "জেলা-নির্দিষ্ট প্রকাশিত সময়সূচির স্বয়ংক্রিয় যাচাই এই বিল্ডে সংযুক্ত " +
                    "নয়; তাই সরকারি উৎস হিসেবে দেখানো হচ্ছে না।",
                    color = TMuted, fontSize = 12.sp, lineHeight = 19.sp)
                GoldOutlineButton("অবস্থান ও GPS সেটিংস", Modifier.fillMaxWidth()) {
                    go("location")
                }
            }
        }
        item {
            GoldOutlineButton("সময়সূচিতে ফিরে যান", Modifier.fillMaxWidth()) { back() }
        }
    }
}

/** মাসিক নামাজের ক্যালেন্ডার — মূল prayerCalendarView() হুবহু। */
@Composable
internal fun PrayerCalendarScreen(store: TaqwaStore, back: () -> Unit) {
    val context = LocalContext.current
    var ym by remember { mutableStateOf(YearMonth.from(TaqwaCalendar.today())) }
    val rows = remember(ym, store.lat, store.lon, store.method, store.school) {
        (1..ym.lengthOfMonth()).map { day ->
            val date = ym.atDay(day)
            val t = store.timings(date)
            val h = Hijri.fromGregorian(date)
            Triple(day, "${bn(h.day)} ${h.monthName}",
                listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.sunset, t.isha)
                    .map { TaqwaCalendar.clock(it) })
        }
    }
    fun tableText(): String = buildString {
        appendLine("তারিখ | হিজরি | ফজর | সূর্যোদয় | যোহর | আসর | মাগরিব | সূর্যাস্ত | ইশা")
        rows.forEach { (day, hijri, times) ->
            appendLine("${bn(day)} | $hijri | ${times.joinToString(" | ")}")
        }
        appendLine("উৎস: Aladhan API · অবস্থানভিত্তিক গণনা")
    }
    TaqwaShell("মাসিক নামাজের ক্যালেন্ডার", back) {
        item {
            GoldCard {
                Text("মাসিক নামাজের সময়সূচি", color = TGold, fontWeight = FontWeight.Bold)
                Text("মাস নির্বাচন", color = TGoldSoft, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ ym = ym.minusMonths(1) }) { Text("‹") }
                    Text("${TaqwaCalendar.BN_MONTHS[ym.monthValue - 1]} ${bn(ym.year)}",
                        color = TText, fontWeight = FontWeight.Bold)
                    OutlinedButton({ ym = ym.plusMonths(1) }) { Text("›") }
                }
                Text("${bn(rows.size)} দিনের সময়সূচি প্রস্তুত। হিজরি তারিখ, সূর্যোদয় ও " +
                    "সূর্যাস্তসহ।", color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    Row(Modifier.width(760.dp)) {
                        listOf("তারিখ", "হিজরি", "ফজর", "সূর্যোদয়", "যোহর", "আসর",
                            "মাগরিব", "সূর্যাস্ত", "ইশা").forEach {
                            Text(it, color = TGold, fontWeight = FontWeight.Bold,
                                fontSize = 12.sp, modifier = Modifier.weight(1f))
                        }
                    }
                    rows.forEach { (day, hijri, times) ->
                        Row(Modifier.width(760.dp).padding(vertical = 3.dp)) {
                            Text(bn(day), color = TText, fontSize = 12.sp,
                                modifier = Modifier.weight(1f))
                            Text(hijri, color = TGoldSoft, fontSize = 11.sp,
                                modifier = Modifier.weight(1f))
                            times.forEach {
                                Text(it, color = TText, fontSize = 11.sp,
                                    modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                GoldButton("PDF / প্রিন্ট") {
                    printText(context, "মাসিক নামাজের সময়সূচি",
                        "${store.locationSummary()}\n" + tableText())
                }
                GoldOutlineButton("শেয়ার", Modifier.fillMaxWidth()) {
                    shareText(context, "মাসিক নামাজের সময়সূচি",
                        "মাসিক নামাজের সময়সূচি\n" + tableText())
                }
            }
        }
        item {
            GoldOutlineButton("সময়সূচিতে ফিরে যান", Modifier.fillMaxWidth()) { back() }
        }
    }
}

/** কিবলা কম্পাস — মূল prayerQiblaView() হুবহু। */
@Composable
internal fun QiblaScreen(store: TaqwaStore, go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lat by remember { mutableStateOf(store.lat) }
    var lon by remember { mutableStateOf(store.lon) }
    val qibla = PrayerTimes.qiblaBearing(lat, lon)
    var heading by remember { mutableStateOf<Double?>(null) }
    var status by remember { mutableStateOf(
        "সঠিক কিবলা নির্ণয়ে GPS অবস্থান ও ফোনের orientation sensor প্রয়োজন।") }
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
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) { }
        }
        if (sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sm.unregisterListener(listener) }
    }
    fun runGps() {
        status = "নির্ভুল GPS অবস্থান সংগ্রহ হচ্ছে…"
        scope.launch {
            status = saveGpsLocation(context, store) { progress ->
                status = progress
            }
            lat = store.lat; lon = store.lon
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runGps()
        else status = coarseOrDeniedMessage(context)
    }
    TaqwaShell("কিবলা কম্পাস", back) {
        item {
            GoldCard {
                Text("কিবলা কম্পাস", color = TGold, fontWeight = FontWeight.Bold)
                Column(Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    CompassDial(qibla, heading, 250)
                }
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldCard(Modifier.weight(1f)) {
                        Text("কিবলার দিক", color = TGoldSoft, fontSize = 12.sp)
                        Text("${bn(qibla.roundToInt())}°", color = TText,
                            fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    GoldCard(Modifier.weight(1f)) {
                        Text("ফোনের দিক", color = TGoldSoft, fontSize = 12.sp)
                        Text(if (heading == null) "--°"
                             else "${bn(heading!!.roundToInt())}°",
                            color = TText, fontSize = 22.sp,
                            fontWeight = FontWeight.Bold)
                    }
                }
                GoldButton("GPS ও কম্পাস চালু করুন") {
                    if (ContextCompat.checkSelfPermission(context,
                            Manifest.permission.ACCESS_FINE_LOCATION) ==
                        PackageManager.PERMISSION_GRANTED) {
                        runGps()
                    } else {
                        permissionLauncher.launch(
                            Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                }
                Text(status, color = TMuted, fontSize = 12.sp)
                GoldOutlineButton("অবস্থান/GPS সেটিংস", Modifier.fillMaxWidth()) {
                    go("location")
                }
            }
        }
    }
}

/** নফল নামাজের সময় — মূল prayerNaflView() হুবহু। */
@Composable
internal fun NaflScreen(store: TaqwaStore, go: (String) -> Unit, back: () -> Unit) {
    val timings = remember { store.timingsToday() }
    val nafl = TaqwaCalendar.naflTimes(timings)
    TaqwaShell("নফল নামাজের সময়", back) {
        item {
            GoldCard {
                Text("নফল নামাজের সময়", color = TGold, fontWeight = FontWeight.Bold)
                Text("সময়গুলো নির্বাচিত অবস্থান ও আজকের সূর্যোদয়, সূর্যাস্ত এবং নামাজের " +
                    "সময় থেকে হিসাব করা হয়। নিষিদ্ধ সময়ের সঙ্গে সংঘর্ষ হলে সতর্কতা " +
                    "অগ্রাধিকার পাবে।", color = TMuted, fontSize = 12.sp,
                    lineHeight = 19.sp)
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("☾" to ("তাহাজ্জুদ" to nafl.tahajjud),
                        "☀" to ("ইশরাক" to nafl.ishraq),
                        "🌤" to ("চাশত / দুহা" to nafl.chasht),
                        "🌇" to ("আওয়াবিন" to nafl.awwabin)).forEach { (icon, pair) ->
                        Card(colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF284A37)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                                .border(1.dp, Color(0xFF8E7843),
                                    RoundedCornerShape(14.dp))) {
                            Column(Modifier.padding(8.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(icon, fontSize = 20.sp)
                                Text(pair.first, color = TText, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center)
                                Text(pair.second, color = TGoldDeep, fontSize = 10.sp,
                                    textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                Text("সময় হালনাগাদ। উৎস: নির্বাচিত গণনা পদ্ধতি ও অবস্থান।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldOutlineButton("নিষিদ্ধ সময়ের সতর্কতা দেখুন", Modifier.fillMaxWidth()) {
                go("warnings")
            }
        }
    }
}

/** মসজিদে অবস্থান — মূল mosqueView() হুবহু (প্রবেশ/বাহির, জিওফেন্স, DND)। */
@Composable
internal fun MosquesScreen(store: TaqwaStore, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mosques by remember { mutableStateOf(store.mosques()) }
    var status by remember { mutableStateOf(
        "মসজিদের ভেতরে বা বাইরে দাঁড়িয়ে Precise GPS দিয়ে স্থানাঙ্ক নিন।") }
    var name by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf(store.lat.toString()) }
    var lonText by remember { mutableStateOf(store.lon.toString()) }
    var radiusText by remember { mutableStateOf("100") }
    var nearby by remember { mutableStateOf<List<Triple<String, Double, Double>>>(emptyList()) }
    var nearbyDist by remember { mutableStateOf<List<Double>>(emptyList()) }
    var monitoring by remember { mutableStateOf(store.mosqueMonitoring) }
    var confirmDelete by remember { mutableStateOf<TaqwaStore.Mosque?>(null) }
    val today = TaqwaCalendar.today()

    fun persist(list: List<TaqwaStore.Mosque>) {
        mosques = list; store.saveMosques(list)
    }
    fun setSilent(enabled: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (Build.VERSION.SDK_INT >= 23 && nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_NONE
                else NotificationManager.INTERRUPTION_FILTER_ALL)
        }
    }
    // দ্বৈত polling নেই: পর্যবেক্ষণ শুধু foreground service-এ চলে
    // (MosqueMonitorService — accuracy gate + hysteresis সহ)। স্ক্রিন
    // খোলা থাকলে service চালু আছে কি না নিশ্চিত করা হয় মাত্র।
    LaunchedEffect(monitoring) {
        if (monitoring) MosqueMonitor.start(context)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) status = coarseOrDeniedMessage(context)
    }
    TaqwaShell("তাকওয়া", back) {
        item {
            GoldCard {
                Text("মসজিদ অবস্থান ও সময়", color = TGold, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold)
                Text("ব্যাকগ্রাউন্ডে চালু রাখতে Android Settings → Apps → তাকওয়া → " +
                    "Permissions → Location থেকে Allow all the time ও Precise location " +
                    "দিন। Do Not Disturb access-ও অনুমোদন করুন। স্থায়ী GPS foreground " +
                    "service মসজিদে প্রবেশ/বাহির শনাক্ত করে; সেবাটি চালু থাকলে অ্যাপ বন্ধ " +
                    "থাকলেও পর্যবেক্ষণ চলে।",
                    color = TMuted, fontSize = 12.sp, lineHeight = 19.sp)
                GoldOutlineButton("Android Silent / DND অনুমতি দিন",
                    Modifier.fillMaxWidth()) {
                    try {
                        context.startActivity(Intent(
                            Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        status = "Android Do Not Disturb access দিন; তারপর অ্যাপে ফিরে " +
                            "GPS পর্যবেক্ষণ চালু রাখুন"
                    } catch (e: Exception) {
                        status = "DND সেটিংস খোলা যায়নি"
                    }
                }
                GoldButton("◎ GPS দিয়ে মসজিদের অবস্থান নিন") {
                    if (ContextCompat.checkSelfPermission(context,
                            Manifest.permission.ACCESS_FINE_LOCATION) !=
                        PackageManager.PERMISSION_GRANTED) {
                        permissionLauncher.launch(
                            Manifest.permission.ACCESS_FINE_LOCATION)
                        return@GoldButton
                    }
                    status = "নির্ভুল GPS অবস্থান সংগ্রহ হচ্ছে…"
                    scope.launch {
                        // মসজিদের স্থানাঙ্কে gate কঠোর: ≤±৩০ মিটার।
                        val result = PreciseLocation.request(
                            context, LocationPurpose.MOSQUE
                        ) { progress -> status = progress }
                        val fix = when (result) {
                            is PreciseLocationResult.Failure -> {
                                status = result.message
                                return@launch
                            }
                            is PreciseLocationResult.Success -> result.fix
                        }
                        store.applyPreciseGpsFix(fix)
                        PrayerAlarmScheduler.scheduleAll(context)
                        latText = fix.latitude.toString()
                        lonText = fix.longitude.toString()
                        val saved = mosques.minByOrNull {
                            TaqwaCalendar.distanceMeters(
                                fix.latitude, fix.longitude, it.lat, it.lon)
                        }
                        status = "GPS নির্ভুলতা " +
                            PreciseLocation.accuracyText(fix.accuracyMeters) +
                            "। কাছাকাছি মসজিদ খোঁজা হচ্ছে…"
                        val found = withContext(Dispatchers.IO) {
                            try {
                                val query = "[out:json][timeout:12];" +
                                    "(node(around:1800,${fix.latitude},${fix.longitude})" +
                                    "[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"];" +
                                    "way(around:1800,${fix.latitude},${fix.longitude})" +
                                    "[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"];" +
                                    "relation(around:1800,${fix.latitude},${fix.longitude})" +
                                    "[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"];" +
                                    "node(around:1800,${fix.latitude},${fix.longitude})" +
                                    "[\"building\"=\"mosque\"];" +
                                    "way(around:1800,${fix.latitude},${fix.longitude})" +
                                    "[\"building\"=\"mosque\"];" +
                                    ");out center tags 20;"
                                val conn = URL("https://overpass-api.de/api/interpreter?data=" +
                                    URLEncoder.encode(query, "UTF-8"))
                                    .openConnection() as HttpURLConnection
                                conn.connectTimeout = 14000; conn.readTimeout = 14000
                                conn.setRequestProperty("Accept", "application/json")
                                if (conn.responseCode != 200) return@withContext null
                                val data = JSONObject(
                                    conn.inputStream.bufferedReader().use { it.readText() })
                                val elements = data.optJSONArray("elements")
                                    ?: return@withContext emptyList()
                                (0 until elements.length()).mapNotNull { i ->
                                    val e = elements.getJSONObject(i)
                                    val tags = e.optJSONObject("tags") ?: JSONObject()
                                    val center = e.optJSONObject("center")
                                    val mLat = center?.optDouble("lat")
                                        ?: e.optDouble("lat")
                                    val mLon = center?.optDouble("lon")
                                        ?: e.optDouble("lon")
                                    if (mLat.isNaN() || mLon.isNaN()) null
                                    else Triple(
                                        tags.optString("name:bn",
                                            tags.optString("name",
                                                tags.optString("name:en",
                                                    "নামহীন মসজিদ"))),
                                        mLat, mLon) to TaqwaCalendar.distanceMeters(
                                            fix.latitude, fix.longitude, mLat, mLon)
                                }.sortedBy { it.second }.take(10)
                            } catch (e: Exception) { null }
                        }
                        if (found == null) {
                            nearby = emptyList(); nearbyDist = emptyList()
                            status = "GPS নির্ভুলতা " +
                                PreciseLocation.accuracyText(fix.accuracyMeters) + "। " +
                                "নিকটবর্তী তালিকা পাওয়া যায়নি।"
                        } else {
                            nearby = found.map { it.first }
                            nearbyDist = found.map { it.second }
                            status = "GPS নির্ভুলতা " +
                                PreciseLocation.accuracyText(fix.accuracyMeters) + "। " +
                                (if (saved != null && TaqwaCalendar.distanceMeters(
                                        fix.latitude, fix.longitude,
                                        saved.lat, saved.lon) <= 1000)
                                    "নিকটতম সংরক্ষিত মসজিদ: ${saved.name} · " +
                                        "${bn(TaqwaCalendar.distanceMeters(
                                            fix.latitude, fix.longitude,
                                            saved.lat, saved.lon).roundToInt())} মিটার। "
                                 else "") +
                                (if (found.isNotEmpty())
                                    "নিকটবর্তী ${bn(found.size)}টি মসজিদ পাওয়া গেছে।"
                                 else "নিকটবর্তী তালিকা পাওয়া যায়নি।")
                        }
                    }
                }
                Text(status, color = TMuted, fontSize = 12.sp)
                if (nearby.isEmpty()) {
                    Text("১.৮ কিমির মধ্যে OpenStreetMap-এ তালিকাভুক্ত মসজিদ পাওয়া যায়নি। " +
                        "স্থানাঙ্ক দিয়ে মসজিদ নিজে সংরক্ষণ করুন।",
                        color = TMuted, fontSize = 12.sp)
                }
                nearby.forEachIndexed { i, m ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.first, color = TText, fontWeight = FontWeight.Bold)
                            Text("দূরত্ব: ${bn(nearbyDist[i].roundToInt())} মিটার",
                                color = TMuted, fontSize = 12.sp)
                        }
                        GoldOutlineButton("এই মসজিদ নির্বাচন") {
                            name = m.first
                            latText = m.second.toString()
                            lonText = m.third.toString()
                            status = "নির্বাচিত মসজিদ: ${m.first} · " +
                                "${bn(nearbyDist[i].roundToInt())} মিটার দূরে। " +
                                "সংরক্ষণ চাপলে এটি আপনার মসজিদ তালিকায় যুক্ত হবে।"
                        }
                    }
                }
                OutlinedTextField(name, { name = it },
                    label = { Text("মসজিদের নাম") },
                    placeholder = { Text("মসজিদের নাম") },
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(latText, { latText = it },
                    label = { Text("Latitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(lonText, { lonText = it },
                    label = { Text("Longitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(radiusText, { radiusText = it },
                    label = { Text("Geofence radius (m)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                GoldButton("মসজিদ সংরক্ষণ") {
                    val la = latText.toDoubleOrNull(); val lo = lonText.toDoubleOrNull()
                    if (name.isBlank() || la == null || lo == null ||
                        kotlin.math.abs(la) > 90 || kotlin.math.abs(lo) > 180) {
                        toast(context, "মসজিদের নাম ও বৈধ GPS স্থানাঙ্ক দিন")
                    } else {
                        val radius = (radiusText.toIntOrNull() ?: 100).coerceIn(30, 1000)
                        persist(mosques + TaqwaStore.Mosque(
                            "m${System.currentTimeMillis()}", name.trim(),
                            la, lo, radius, null, null, emptyList()))
                        name = ""
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldOutlineButton("GPS পর্যবেক্ষণ চালু", Modifier.weight(1f)) {
                        if (ContextCompat.checkSelfPermission(context,
                                Manifest.permission.ACCESS_FINE_LOCATION) !=
                            PackageManager.PERMISSION_GRANTED) {
                            // অনুমতি ছাড়া পর্যবেক্ষণ চালু দেখানো হবে না।
                            permissionLauncher.launch(
                                Manifest.permission.ACCESS_FINE_LOCATION)
                            status = coarseOrDeniedMessage(context)
                            return@GoldOutlineButton
                        }
                        monitoring = true; store.mosqueMonitoring = true
                        status = if (MosqueMonitor.start(context))
                            "GPS পর্যবেক্ষণ চালু হয়েছে (foreground service)"
                        else "GPS পর্যবেক্ষণ চালু করা যায়নি। করণীয়: ফোনের " +
                            "Location চালু আছে কি না দেখে আবার চেষ্টা করুন।"
                    }
                    GoldOutlineButton("পর্যবেক্ষণ বন্ধ", Modifier.weight(1f)) {
                        monitoring = false; store.mosqueMonitoring = false
                        MosqueMonitor.stop(context)
                        setSilent(false)
                        status = "পর্যবেক্ষণ বন্ধ হয়েছে"
                    }
                }
                if (monitoring) {
                    Text("পর্যবেক্ষণ চলছে — মসজিদে প্রবেশ/বাহির স্বয়ংক্রিয়ভাবে রেকর্ড হবে।",
                        color = TGold, fontSize = 12.sp)
                }
            }
        }
        items(mosques) { m ->
            val todayMs = m.sessions.filter { it.date == today.toString() }
                .sumOf { it.durationMs }
            val monthMs = m.sessions
                .filter { it.date.startsWith(today.toString().take(7)) }
                .sumOf { it.durationMs }
            GoldCard {
                Text(m.name, color = TText, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp)
                Text("${"%.5f".format(m.lat)}, ${"%.5f".format(m.lon)} · " +
                    "জিওফেন্স ${bn(m.radius)} মিটার",
                    color = TMuted, fontSize = 12.sp)
                if (m.enteredAt != null) {
                    Text("ভেতরে আছেন · " + TaqwaCalendar.mosqueDuration(
                        System.currentTimeMillis() - m.enteredAt),
                        color = Color(0xFF5DE596), fontWeight = FontWeight.Bold)
                } else {
                    Text("বর্তমানে বাইরে", color = TMuted, fontSize = 12.sp)
                }
                Text("আজ মোট: ${TaqwaCalendar.mosqueDuration(todayMs)} · " +
                    "এই মাস: ${TaqwaCalendar.mosqueDuration(monthMs)}",
                    color = TText, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldOutlineButton("প্রবেশ রেকর্ড", Modifier.weight(1f)) {
                        if (m.enteredAt != null) {
                            toast(context, "এই মসজিদে প্রবেশ ইতিমধ্যে রেকর্ড আছে")
                        } else {
                            persist(mosques.map {
                                if (it.id == m.id) it.copy(
                                    enteredAt = System.currentTimeMillis(),
                                    enterDate = today.toString()) else it
                            })
                            setSilent(true)
                        }
                    }
                    GoldOutlineButton("বাহির রেকর্ড", Modifier.weight(1f)) {
                        if (m.enteredAt == null) {
                            toast(context, "প্রথমে প্রবেশ রেকর্ড করুন")
                        } else {
                            val nowMs = System.currentTimeMillis()
                            persist(mosques.map {
                                if (it.id == m.id) it.copy(
                                    enteredAt = null, enterDate = null,
                                    sessions = it.sessions +
                                        TaqwaStore.MosqueSession(
                                            m.enterDate ?: today.toString(),
                                            m.enteredAt, nowMs,
                                            maxOf(0L, nowMs - m.enteredAt)))
                                else it
                            })
                            setSilent(false)
                        }
                    }
                    GoldOutlineButton("মুছুন", Modifier.weight(1f)) {
                        confirmDelete = m
                    }
                }
            }
        }
    }
    confirmDelete?.let { m ->
        AlertDialog(onDismissRequest = { confirmDelete = null },
            title = { Text("নিশ্চিত করুন") },
            text = { Text("মসজিদ ও এর সংরক্ষিত সময়ের রেকর্ড মুছবেন?") },
            confirmButton = {
                TextButton(onClick = {
                    persist(mosques.filter { it.id != m.id })
                    confirmDelete = null
                }) { Text("মুছুন") }
            },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("বাতিল") } })
    }
}

/** লক্ষ্য নির্ধারণ — মূল featureView('goals') হুবহু। */
@Composable
internal fun GoalsScreen(db: TaqwaDatabase, store: TaqwaStore, selectedDate: LocalDate,
                         onDate: (LocalDate) -> Unit,
                         go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val records by db.prayerDao().all(store.activeAccount).collectAsState(initial = emptyList())
    val (weekFrom, weekTo) = TaqwaCalendar.goalWeekRange(selectedDate)
    // মূল goalWeekStats: সপ্তাহ বদলালে আগের সপ্তাহের অসম্পূর্ণ লক্ষ্য বহন হয়
    LaunchedEffect(weekFrom, records) {
        if (store.goalActiveWeekStart.isNotBlank() &&
            store.goalActiveWeekStart != weekFrom.toString()) {
            val priorFrom = weekFrom.minusDays(7)
            val priorTo = weekFrom.minusDays(1)
            val priorDone = reportCounts(records, priorFrom, priorTo).fard
            store.goalCarryForward = maxOf(0,
                store.goalWeeklyTarget + store.goalCarryForward - priorDone)
            store.goalActiveWeekStart = weekFrom.toString()
        } else if (store.goalActiveWeekStart.isBlank()) {
            store.goalActiveWeekStart = weekFrom.toString()
        }
    }
    val weekDone = reportCounts(records, weekFrom, weekTo).fard
    val weekTarget = store.goalWeeklyTarget + store.goalCarryForward
    val weekPct = if (weekTarget > 0)
        minOf(100, Math.round(weekDone.toFloat() / weekTarget * 100)) else 0
    val todayFard = records.count {
        it.date == selectedDate.toString() && it.fard
    }
    var refresh by remember { mutableStateOf(0) }
    @Composable
    fun goalEditor(icon: String, label: String, unit: String, target: Int,
                   done: Int, onTarget: (Int) -> Unit, onDone: (Int) -> Unit) {
        var targetText by remember(label, refresh) { mutableStateOf(target.toString()) }
        var doneText by remember(label, selectedDate, refresh) {
            mutableStateOf(done.toString())
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$icon $label", color = TText, fontWeight = FontWeight.Bold)
                Text(unit, color = TMuted, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(targetText, { targetText = it },
                    label = { Text("দৈনিক লক্ষ্য") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f))
                OutlinedTextField(doneText, { doneText = it },
                    label = { Text("আজকের অর্জন") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f))
            }
            GoldOutlineButton("সংরক্ষণ", Modifier.fillMaxWidth()) {
                onTarget(targetText.toIntOrNull() ?: 0)
                onDone(doneText.toIntOrNull() ?: 0)
                refresh++
                toast(context, "অগ্রগতি সংরক্ষিত হয়েছে")
            }
            val pct = if (target > 0) minOf(100, Math.round(done.toFloat() / target * 100))
                      else 0
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$icon $label", color = TMuted, fontSize = 12.sp)
                Text("${bn(done)} / ${bn(target)}", color = TGold,
                    fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            LinearProgressIndicator(progress = { pct / 100f },
                modifier = Modifier.fillMaxWidth().height(7.dp),
                color = TGoldDeep, trackColor = Color(0xFF245B39))
            Text("${bn(pct)}% সম্পন্ন", color = TMuted, fontSize = 11.sp)
        }
    }
    TaqwaShell("তাকওয়া", back) {
        item {
            GoldCard {
                Text("WEEKLY & DAILY WORSHIP GOALS", color = TGoldSoft, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold)
                Text("লক্ষ্য পূরণের অগ্রগতি", color = TGold, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${bn(weekPct)}%", color = TText, fontSize = 34.sp,
                        fontWeight = FontWeight.Bold)
                    Text("শুক্রবার ফজর থেকে বৃহস্পতিবার এশা", color = TMuted,
                        fontSize = 12.sp)
                }
                LinearProgressIndicator(progress = { weekPct / 100f },
                    modifier = Modifier.fillMaxWidth().height(9.dp),
                    color = TGoldDeep, trackColor = Color(0xFF245B39))
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${bn(weekDone)} / ${bn(weekTarget)}", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Text("সাপ্তাহিক ফরজ আদায়", color = TMuted, fontSize = 12.sp)
                }
                Text("${TaqwaCalendar.fmtDate(weekFrom)} — " +
                    TaqwaCalendar.fmtDate(weekTo), color = TGoldSoft, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("আজকের লক্ষ্য ও অর্জন", color = TGold,
                        fontWeight = FontWeight.Bold)
                }
                DatePickButton("তারিখ", selectedDate) { onDate(it) }
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("আজকের ফরজ আদায়", color = TText)
                    Text("${bn(todayFard)} / ৫", color = TGold,
                        fontWeight = FontWeight.Bold)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🕌 পাঁচ ওয়াক্ত ফরজ", color = TText,
                            fontWeight = FontWeight.Bold)
                        Text("মিনিট", color = TMuted, fontSize = 12.sp)
                    }
                    Text("দৈনিক নামাজের হিসাব থেকে স্বয়ংক্রিয়ভাবে গণনা হয়",
                        color = TMuted, fontSize = 12.sp)
                    val pct = minOf(100, Math.round(todayFard / 5f * 100))
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🕌 পাঁচ ওয়াক্ত ফরজ", color = TMuted, fontSize = 12.sp)
                        Text("${bn(todayFard)} / ${bn(5)}", color = TGold,
                            fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    LinearProgressIndicator(progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth().height(7.dp),
                        color = TGoldDeep, trackColor = Color(0xFF245B39))
                    Text("${bn(pct)}% সম্পন্ন", color = TMuted, fontSize = 11.sp)
                }
                HorizontalDivider(color = TBorder.copy(alpha = 0.3f))
                goalEditor("📖", "কুরআন তিলাওয়াত", "মিনিট", store.goalQuranMinutes,
                    store.goalDone(selectedDate.toString(), "quranDone"),
                    { store.goalQuranMinutes = it },
                    { store.setGoalDone(selectedDate.toString(), "quranDone", it) })
                HorizontalDivider(color = TBorder.copy(alpha = 0.3f))
                goalEditor("📿", "জিকির ও দোয়া", "মিনিট", store.goalDhikrMinutes,
                    store.goalDone(selectedDate.toString(), "dhikrDone"),
                    { store.goalDhikrMinutes = it },
                    { store.setGoalDone(selectedDate.toString(), "dhikrDone", it) })
                HorizontalDivider(color = TBorder.copy(alpha = 0.3f))
                goalEditor("🤲", "সদকা", "টাকা", store.goalCharityTarget,
                    store.goalDone(selectedDate.toString(), "charityDone"),
                    { store.goalCharityTarget = it },
                    { store.setGoalDone(selectedDate.toString(), "charityDone", it) })
            }
        }
        item {
            GoldCard {
                Text("সাপ্তাহিক লক্ষ্য সেটিংস", color = TGold, fontWeight = FontWeight.Bold)
                var weeklyText by remember(refresh) {
                    mutableStateOf(store.goalWeeklyTarget.toString())
                }
                OutlinedTextField(weeklyText, { weeklyText = it },
                    label = { Text("প্রতি সপ্তাহে ফরজ নামাজের লক্ষ্য") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                GoldOutlineButton("সংরক্ষণ", Modifier.fillMaxWidth()) {
                    store.goalWeeklyTarget = weeklyText.toIntOrNull() ?: 35
                    refresh++
                    toast(context, "অগ্রগতি সংরক্ষিত হয়েছে")
                }
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("আগের সপ্তাহ থেকে বহন", color = TText)
                    Text("${bn(store.goalCarryForward)} ওয়াক্ত", color = TGold,
                        fontWeight = FontWeight.Bold)
                }
                Text("সাপ্তাহিক হিসাব শুক্রবার ফজর থেকে পরবর্তী বৃহস্পতিবার এশা পর্যন্ত। " +
                    "অসম্পূর্ণ লক্ষ্য পরবর্তী সপ্তাহে যোগ হয়; দৈনিক ফরজের তথ্য থেকে " +
                    "অগ্রগতি গণনা হয়।", color = TMuted, fontSize = 12.sp,
                    lineHeight = 19.sp)
            }
        }
        item {
            GoldCard(Modifier.clickable { go("talim") }) {
                Text("📚 প্রতিদিনের তালিম", color = Color(0xFFFFDF86),
                    fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("নবী-রাসূল, সাহাবি, ইসলামের ঘটনা ও আমলের শিক্ষা · তারিখভিত্তিক পাঠ",
                    color = Color(0xFFE8F0E8), fontSize = 13.sp)
            }
        }
    }
}

/** রমজান প্রস্তুতি — মূল featureView('ramadan') হুবহু। */
@Composable
internal fun RamadanScreen(store: TaqwaStore, selectedDate: LocalDate,
                           onDate: (LocalDate) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val now = rememberNow()
    val today = TaqwaCalendar.today()
    val items = listOf(
        "prayer" to ("পাঁচ ওয়াক্ত নামাজ সময়মতো আদায়" to "🕌"),
        "quran" to ("প্রতিদিন কুরআন তিলাওয়াত" to "📖"),
        "fasting" to ("রোজা ও সাহরির প্রস্তুতি" to "🌙"),
        "charity" to ("সদকা ও যাকাতের পরিকল্পনা" to "🤲"),
        "dua" to ("দোয়া, ইস্তিগফার ও তারাবিহ" to "📿"),
        "health" to ("ঘুম, পানি ও স্বাস্থ্য পরিকল্পনা" to "💧")
    )
    var refresh by remember { mutableStateOf(0) }
    val done = items.count { store.ramadanItem(selectedDate.toString(), it.first) }
    val pct = Math.round(done.toFloat() / items.size * 100)
    val target = TaqwaCalendar.ramadanTarget(today)
    val daysLeft = maxOf(0L, target.toEpochDay() - today.toEpochDay())
    val parts = TaqwaCalendar.countdownParts(target, now)
    val history = (6 downTo 0).map { i ->
        val date = selectedDate.minusDays(i.toLong())
        date to items.count { store.ramadanItem(date.toString(), it.first) }
    }
    TaqwaShell("রমজান প্রস্তুতি", back) {
        item {
            GoldCard {
                Text("RAMADAN PLANNER · ১৪৪৮/১৪৪৯ হিজরি", color = TGoldSoft,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("রমজানের প্রস্তুতি", color = TGold, fontSize = 22.sp,
                    fontWeight = FontWeight.Bold)
                if (TaqwaCalendar.isRamadanDate(today)) {
                    Text("রমজান চলছে", color = TText, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold)
                } else {
                    Text("${bn(daysLeft)} দিন বাকি · সম্ভাব্য", color = TText,
                        fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("দিন", "ঘণ্টা", "মিনিট", "সেকেন্ড")
                            .forEachIndexed { i, label ->
                                Card(colors = CardDefaults.cardColors(
                                    containerColor = TPanel2),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                        .border(1.dp, Color(0xFF9B8142),
                                            RoundedCornerShape(12.dp))) {
                                    Column(Modifier.padding(8.dp).fillMaxWidth(),
                                        horizontalAlignment =
                                            Alignment.CenterHorizontally) {
                                        Text(bn(parts[i]), color = TText,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text(label, color = TGoldDeep, fontSize = 11.sp)
                                    }
                                }
                            }
                    }
                }
                Text("বাংলাদেশের চাঁদ দেখা ও জাতীয় ঘোষণার সঙ্গে শুরুর তারিখ মিলিয়ে নিন।",
                    color = TMuted, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProgressRing(pct, "${bn(pct)}%", "আজকের প্রস্তুতি", 84)
                }
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("দৈনিক প্রস্তুতির তালিকা", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Text("${bn(done)} / ${bn(items.size)}", color = TGold,
                        fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(progress = { pct / 100f },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = TGoldDeep, trackColor = Color(0xFF245B39))
                Text("${bn(pct)}% সম্পন্ন", color = TMuted, fontSize = 12.sp)
                DatePickButton("যে দিনের অগ্রগতি", selectedDate) { onDate(it) }
                items.forEach { (key, pair) ->
                    val checked = store.ramadanItem(selectedDate.toString(), key)
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            store.setRamadanItem(selectedDate.toString(), key, !checked)
                            refresh++
                            toast(context, "অগ্রগতি সংরক্ষিত হয়েছে")
                        }) {
                        Checkbox(checked, onCheckedChange = {
                            store.setRamadanItem(selectedDate.toString(), key, it)
                            refresh++
                            toast(context, "অগ্রগতি সংরক্ষিত হয়েছে")
                        })
                        Column(Modifier.weight(1f)) {
                            Text("${pair.second} ${pair.first}", color = TText,
                                fontWeight = FontWeight.Bold)
                            Text(if (checked) "প্রস্তুতি সম্পন্ন"
                                 else "এখনো সম্পন্ন হয়নি",
                                color = TMuted, fontSize = 12.sp)
                        }
                        Text(if (checked) "✓" else "›", color = TGold,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("গত সাত দিনের ধারাবাহিকতা", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Text("প্রতিদিনের সংরক্ষিত অগ্রগতি", color = TMuted, fontSize = 11.sp)
                }
                Row(Modifier.fillMaxWidth().height(110.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom) {
                    history.forEach { (date, count) ->
                        Column(Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom) {
                            Text(bn(date.dayOfMonth), color = TMuted, fontSize = 10.sp)
                            Box(Modifier.width(18.dp)
                                .height((8 + count * 11).dp)
                                .background(Brush.verticalGradient(listOf(
                                    TGoldDeep, Color(0xFF155D40))),
                                    RoundedCornerShape(6.dp)))
                            Text("${bn(count)}/৬", color = TGold, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {
            Text("প্রতিটি দিনের প্রস্তুতি আলাদাভাবে সংরক্ষিত থাকে। তারিখ পরিবর্তন করলে " +
                "সেই দিনের অগ্রগতি দেখা ও সম্পাদনা করা যায়।",
                color = TMuted, fontSize = 12.sp)
        }
    }
}

/** প্রতিদিনের তালিম — মূল talimView() হুবহু; পাঠ TALIM_LIBRARY থেকে হুবহু। */
@Composable
internal fun TalimScreen(store: TaqwaStore, selectedDate: LocalDate,
                         onDate: (LocalDate) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val today = TaqwaCalendar.today()
    val date = if (selectedDate.isAfter(today)) today else selectedDate
    var fontSize by remember { mutableStateOf(store.talimFontSize) }
    var refresh by remember { mutableStateOf(0) }
    val history = remember(date, refresh) { store.talimHistory() }
    val lesson = remember(date, refresh) {
        val item = TalimLibrary.itemForDate(date, history)
        store.saveTalimHistory(history)
        item
    }
    val archive = remember(refresh) {
        val h = store.talimHistory()
        val dates = sortedSetOf<LocalDate>(compareByDescending { it })
        h.keys.forEach { key ->
            runCatching { LocalDate.parse(key) }.getOrNull()
                ?.takeIf { !it.isAfter(today) }?.let { dates.add(it) }
        }
        for (n in 0 until 60) dates.add(today.minusDays(n.toLong()))
        val list = dates.map { d -> d to TalimLibrary.itemForDate(d, h) }
        store.saveTalimHistory(h)
        list
    }
    val read = store.talimRead(date.toString())
    val streak = store.talimStreak()
    val isQuran = lesson.reference.contains("আল-কুরআন")
    TaqwaShell("প্রতিদিনের তালিম", back) {
        item {
            GoldCard {
                Text("📚 প্রতিদিনের জ্ঞানচর্চা", color = Color(0xFFFFE29A),
                    fontWeight = FontWeight.Bold, fontSize = 16.sp)
                DatePickButton("পাঠের তারিখ", date, maxToday = true) { onDate(it) }
                Text("প্রতিদিন নতুন বিষয়। একই বিষয় অন্তত ৬০ দিন পর্যন্ত পুনরাবৃত্তি হয় না। " +
                    "আগের তারিখ নির্বাচন করে সম্পূর্ণ পাঠ আবার পড়ুন।",
                    color = TMuted, fontSize = 12.sp, lineHeight = 19.sp)
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("✦ ${lesson.category}", color = Color(0xFFFFE29A),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.border(1.dp, Color(0xFFD5B65F),
                            RoundedCornerShape(30.dp)).padding(
                            horizontal = 11.dp, vertical = 6.dp))
                    Text("📅 ${TaqwaCalendar.fmtDate(date)}",
                        color = Color(0xFFE5D8B5), fontSize = 12.sp)
                }
                Text("TAQWA · DAILY READING", color = Color(0xFFD5B65F),
                    fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(lesson.title, color = Color(0xFFFFF0BD), fontSize = 21.sp,
                    fontWeight = FontWeight.Bold, lineHeight = 32.sp)
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("🔥 ধারাবাহিক পাঠ: ${bn(streak)} দিন",
                        color = Color(0xFFFFE29A), fontSize = 12.sp,
                        fontWeight = FontWeight.Bold)
                    Button(onClick = {
                        store.setTalimRead(date.toString()); refresh++
                    }, shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (read) Color(0xFF1E6B49)
                                             else Color(0xFFF3DC8A),
                            contentColor = if (read) Color.White
                                           else Color(0xFF14251A))) {
                        Text(when {
                            read -> "✓ পাঠ সম্পন্ন"
                            date == today -> "আজকের পাঠ সম্পন্ন করুন"
                            else -> "এই পাঠ পড়েছি"
                        }, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = Color(0xFFD5B65F).copy(alpha = 0.4f))
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("📖 বিস্তারিত পাঠ", color = Color(0xFFFFE29A),
                        fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton({
                            fontSize = (fontSize - 1).coerceAtLeast(17)
                            store.talimFontSize = fontSize
                        }) { Text("A−") }
                        OutlinedButton({
                            fontSize = (fontSize + 1).coerceAtMost(25)
                            store.talimFontSize = fontSize
                        }) { Text("A+") }
                    }
                }
                Text(lesson.content, color = TText, fontSize = fontSize.sp,
                    lineHeight = (fontSize * 2).sp, textAlign = TextAlign.Justify)
                Card(colors = CardDefaults.cardColors(
                    containerColor = Color.White.copy(alpha = 0.04f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                        .border(1.dp, Color(0xFFD5B65F).copy(alpha = 0.35f),
                            RoundedCornerShape(14.dp))) {
                    Column(Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ঘটনার তাৎপর্য ও পাঠের ব্যাখ্যা",
                            color = Color(0xFFF3D991), fontWeight = FontWeight.Bold)
                        Text(TalimLibrary.interpretation(lesson),
                            color = Color(0xFFF4E9CC),
                            fontSize = maxOf(16, fontSize - 1).sp,
                            lineHeight = (maxOf(16, fontSize - 1) * 2).sp,
                            textAlign = TextAlign.Justify)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ঘটনার প্রেক্ষাপট ও প্রয়োজনীয় তথ্য",
                        color = Color(0xFFF3D991), fontWeight = FontWeight.Bold)
                    Text(lesson.context, color = Color(0xFFE7EDDF),
                        fontSize = maxOf(16, fontSize - 1).sp,
                        lineHeight = (maxOf(16, fontSize - 1) * 2).sp,
                        textAlign = TextAlign.Justify)
                }
                Card(colors = CardDefaults.cardColors(
                    containerColor = Color.White.copy(alpha = 0.03f)),
                    shape = RoundedCornerShape(15.dp),
                    modifier = Modifier.fillMaxWidth()
                        .border(1.dp, Color(0xFF7B986F).copy(alpha = 0.55f),
                            RoundedCornerShape(15.dp))) {
                    Column(Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("আমাদের শিক্ষা ও আমলের বার্তা",
                            color = Color(0xFFFFE29A), fontWeight = FontWeight.Bold)
                        Text(lesson.lesson, color = TText,
                            fontSize = maxOf(16, fontSize - 1).sp,
                            lineHeight = (maxOf(16, fontSize - 1) * 2).sp,
                            textAlign = TextAlign.Justify)
                    }
                }
                HorizontalDivider(color = Color(0xFFD5B65F).copy(alpha = 0.4f))
                Text("যাচাইযোগ্য সূত্র ও রেফারেন্স", color = Color(0xFFE9D69D),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (isQuran) lesson.reference.removePrefix("আল-কুরআন, ")
                     else lesson.reference,
                    color = TText, fontSize = 14.sp, lineHeight = 24.sp)
                if (!isQuran) {
                    Text(if (lesson.category.contains("আলেম"))
                        "জীবনীগ্রন্থে উল্লেখিত তথ্যের ভিত্তিতে সাজানো পাঠ; অনিশ্চিত কাহিনি এড়িয়ে চলা হয়েছে।"
                        else "বিশ্বস্ত হাদিস/ইতিহাস-সূত্রে উল্লেখিত ঘটনাংশকে ভিত্তি করে সাজানো পাঠ।",
                        color = Color(0xFFC7D5C7), fontSize = 12.sp)
                    GoldOutlineButton("মূল উৎস পড়ুন ↗") {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse(lesson.url)))
                        } catch (e: Exception) {
                            toast(context, "লিংক খোলা যায়নি")
                        }
                    }
                }
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("📜 তারিখভিত্তিক পাঠের আর্কাইভ", color = Color(0xFFFFE29A),
                        fontWeight = FontWeight.Bold)
                    Text("${bn(archive.size)}টি পাঠ", color = Color(0xFFE6D9B7),
                        fontSize = 12.sp)
                }
                Text("তারিখের পাঠ খুললে উপরের অংশে পূর্ণ বিবরণ, প্রেক্ষাপট, শিক্ষা ও " +
                    "সূত্র দেখা যায়।", color = TMuted, fontSize = 12.sp)
            }
        }
        items(archive) { (d, item) ->
            GoldCard(Modifier.clickable { onDate(d) }) {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("📅 ${TaqwaCalendar.fmtDate(d)} · ${item.category}",
                        color = Color(0xFFE5D18E), fontSize = 12.sp)
                    Text("পাঠ খুলুন ↗", color = Color(0xFFFFE29A), fontSize = 12.sp,
                        fontWeight = FontWeight.Bold)
                }
                Text(item.title, color = Color(0xFFFFF0BD),
                    fontWeight = FontWeight.Bold)
                Text(item.content.take(170) +
                    if (item.content.length > 170) "…" else "",
                    color = Color(0xFFDBE5DC), fontSize = 13.sp, lineHeight = 21.sp)
            }
        }
    }
}

/** প্রতিদিনের কুরআন — মূল quranView() হুবহু। */
@Composable
internal fun QuranScreen(store: TaqwaStore, selectedDate: LocalDate,
                         onDate: (LocalDate) -> Unit, back: () -> Unit) {
    val today = TaqwaCalendar.today()
    var cache by remember { mutableStateOf(store.quranCache()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        fetchQuranArchive(store)
        cache = store.quranCache()
        loaded = true
    }
    val item = cache[selectedDate.toString()] ?: cache[today.toString()]
        ?: cache.keys.maxOrNull()?.let { cache[it] }
    val entries = cache.keys.filter { it <= today.toString() }
        .sortedDescending().take(45)
    TaqwaShell("প্রতিদিনের কুরআন", back) {
        item {
            GoldCard {
                DatePickButton("আয়াতের তারিখ", selectedDate, maxToday = true) {
                    onDate(it)
                }
                Text("অনলাইন হলে দৈনিক আয়াত ও ৪৫ দিনের আর্কাইভ সংরক্ষিত হয়; " +
                    "অফলাইনে সংরক্ষিত পাঠ পড়া যায়।",
                    color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                when {
                    !loaded && item == null ->
                        Text("আয়াত লোড হচ্ছে…", color = TText)
                    item == null ->
                        Text("এই তারিখের আয়াত পাওয়া যায়নি।", color = TText)
                    else -> {
                        Text(item.arabic, color = Color(0xFFFFE5A3), fontSize = 26.sp,
                            lineHeight = 48.sp, textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth())
                        Text("আরবি উচ্চারণ (লাতিন অক্ষরে): " +
                            item.transliteration.ifBlank {
                                "উৎসে আলাদা উচ্চারণের তথ্য নেই" },
                            color = Color(0xFFE4D8B8), lineHeight = 24.sp)
                        Text(item.translation, color = TText, lineHeight = 28.sp)
                        if (item.footnotes.isNotBlank()) {
                            Text("অনুবাদের টীকা: ${item.footnotes}",
                                color = Color(0xFFE5D8B7), lineHeight = 24.sp)
                        }
                        Text(item.reference, color = Color(0xFFFFE08A),
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            GoldCard {
                Text("সংরক্ষিত আয়াতের তারিখসমূহ", color = Color(0xFFFFE29A),
                    fontWeight = FontWeight.Bold)
                if (entries.isEmpty()) {
                    Text("এখনো কোনো আয়াত অফলাইনে সংরক্ষিত নেই। ইন্টারনেট সংযোগ হলে " +
                        "৪৫ দিনের পাঠ সংরক্ষিত হবে।", color = TMuted, fontSize = 12.sp)
                }
            }
        }
        items(entries) { key ->
            GoldCard(Modifier.clickable {
                runCatching { LocalDate.parse(key) }.getOrNull()?.let(onDate)
            }) {
                Text("${TaqwaCalendar.fmtDate(key)} · " +
                    (cache[key]?.reference?.ifBlank { "কুরআনের আয়াত" }
                        ?: "কুরআনের আয়াত"), color = TText)
            }
        }
    }
}

/** গুরুত্বপূর্ণ বার্তা / নামাজ হিসাবের সেটিংস / নামাজের ইতিহাস — মূল featureView হুবহু। */
@Composable
internal fun FeaturePanelScreen(route: String, back: () -> Unit) {
    // মূল pages হুবহু: [শিরোনাম, বর্ণনা, প্যানেল শিরোনাম, সারি...]
    val page = when (route) {
        "messages" -> listOf("গুরুত্বপূর্ণ বার্তা", "নামাজ ও ইবাদত সম্পর্কে স্মরণ।",
            "আজকের স্মরণ", "ধৈর্য ও সালাতের মাধ্যমে সাহায্য প্রার্থনা করো।",
            "সূরা আল-বাকারা · ২:১৫৩")
        "history" -> listOf("নামাজের ইতিহাস", "আগের দিনের রেকর্ড ও রিপোর্ট দেখুন।",
            "রেকর্ড পর্যালোচনা",
            "দৈনিক, সাপ্তাহিক, মাসিক ও বার্ষিক রিপোর্ট ব্যবহার করুন.")
        else -> listOf("নামাজ হিসাবের সেটিংস",
            "আপনার নামাজের তথ্য বর্তমান অ্যাকাউন্টের সঙ্গে সংরক্ষিত।",
            "ডেটা সুরক্ষা", "পুরোনো নামাজের রেকর্ড অপরিবর্তিত রাখা হয়েছে.")
    }
    TaqwaShell("তাকওয়া", back) {
        item {
            GoldCard {
                Text("✦", color = TGold, fontSize = 28.sp)
                Text(page[2], color = TGold, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold)
                Text(page[1], color = TText, lineHeight = 24.sp)
                page.drop(3).forEach { row ->
                    Text("✧ $row", color = TGoldSoft, lineHeight = 24.sp)
                }
            }
        }
    }
}
