package com.ronykhan.taqwa.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.GeomagneticField
import android.location.Geocoder
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ronykhan.taqwa.feature.BdDivision
import com.ronykhan.taqwa.feature.BdGeo
import com.ronykhan.taqwa.feature.BdVillages
import com.ronykhan.taqwa.feature.LocationPurpose
import com.ronykhan.taqwa.feature.PrayerAlarmScheduler
import com.ronykhan.taqwa.feature.PrayerTimes
import com.ronykhan.taqwa.feature.PreciseFix
import com.ronykhan.taqwa.feature.PreciseLocation
import com.ronykhan.taqwa.feature.PreciseLocationResult
import com.ronykhan.taqwa.feature.TaqwaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------- অবস্থান শিট

private data class GeoHit(
    val label: String,
    val sub: String,
    val lat: Double?,
    val lon: Double?,
    val division: String = "",
    val district: String = "",
    val upazila: String = "",
    val union: String = "",
    val village: String = ""
)

/**
 * অবস্থান বাছাই শিট (নিচ থেকে ওঠে): GPS (runtime অনুমতি, ব্যর্থতায় স্পষ্ট
 * বাংলা বার্তা) + বিভাগ→জেলা→উপজেলা→ইউনিয়ন→গ্রাম ধাপভিত্তিক ড্রপডাউন
 * (feature অংশের BdGeo/BdVillages) + দ্রুত খোঁজা।
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationSheet(
    store: TaqwaStore,
    onClose: () -> Unit,
    showMessage: (String) -> Unit
) {
    val palette = shellPalette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var status by remember { mutableStateOf("") }
    var gpsBusy by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    // BdGeo তালিকা (বড়) main thread-এ নয়: IO-তে parse হয়ে আসে।
    val divisions by produceState<List<BdDivision>>(emptyList()) {
        value = withContext(Dispatchers.IO) { BdGeo.divisions(context) }
    }
    var divisionName by remember { mutableStateOf(store.division) }
    var districtName by remember { mutableStateOf(store.district) }
    var upazilaName by remember { mutableStateOf(store.upazila) }
    var unionName by remember { mutableStateOf(store.union) }
    var village by remember { mutableStateOf(store.village) }
    val division = divisions.firstOrNull { it.name == divisionName }
    val district = division?.districts?.firstOrNull { it.name == districtName }
    val upazila = district?.upazilas?.firstOrNull { it.name == upazilaName }
    val union = upazila?.unions?.firstOrNull { it.name == unionName }

    fun applyHit(hit: GeoHit) {
        val lat = hit.lat
        val lon = hit.lon
        if (lat == null || lon == null) {
            status = "এই এলাকার সঠিক অবস্থান পাওয়া যায়নি। উপরের ধাপের বড় এলাকা বেছে নিন, " +
                "অথবা GPS ব্যবহার করুন।"
            return
        }
        store.lat = lat
        store.lon = lon
        store.division = hit.division
        store.district = hit.district
        store.upazila = hit.upazila
        store.union = hit.union
        store.village = hit.village
        store.placeName = hit.label
        store.gpsVerified = false
        if (hit.village.isNotBlank() && hit.union.isNotBlank()) {
            store.rememberVillage(hit.union, hit.village)
        }
        PrayerAlarmScheduler.scheduleAll(context)
        showMessage("অবস্থান সেট হয়েছে: ${hit.label}")
        onClose()
    }

    fun runGps() {
        if (gpsBusy) return
        gpsBusy = true
        status = "GPS দিয়ে নির্ভুল অবস্থান খোঁজা হচ্ছে…"
        scope.launch {
            // একমাত্র shared engine: একাধিক পাঠ, gate, live ±মিটার।
            val result = PreciseLocation.request(
                context, LocationPurpose.GENERAL
            ) { progress -> status = progress }
            gpsBusy = false
            when (result) {
                is PreciseLocationResult.Success -> {
                    val fix = result.fix
                    // পুরোনো এলাকার নাম মুছে fix বসে; geocode মিললেই
                    // hierarchy আবার বসবে, নইলে "GPS অবস্থান" থাকবে।
                    store.applyPreciseGpsFix(fix)
                    PrayerAlarmScheduler.scheduleAll(context)
                    val name = reverseGeocodeHierarchy(context, store, fix)
                    val accuracy = PreciseLocation.accuracyText(fix.accuracyMeters)
                    showMessage(
                        "GPS অবস্থান সেট হয়েছে ($accuracy)" +
                            (if (name.isNotBlank()) ": $name" else "।") +
                            (result.warningMessage?.let { " $it" } ?: "")
                    )
                    onClose()
                }
                is PreciseLocationResult.Failure -> status = result.message
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fine = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        when {
            fine -> runGps()
            coarse -> status = "শুধু আনুমানিক (Approximate) অবস্থানের অনুমতি " +
                "দেওয়া আছে, তাই নির্ভুল GPS অবস্থান স্থায়ী করা হয়নি। " +
                "করণীয়: ফোনের সেটিংসে তাকওয়া অ্যাপের Location অনুমতিতে " +
                "Precise বেছে নিন, তারপর আবার চেষ্টা করুন।"
            else -> status = "অবস্থানের অনুমতি দেওয়া হয়নি, তাই GPS চলবে না। " +
                "অনুমতি দিতে চাইলে আবার “GPS দিয়ে অবস্থান নিন” চাপুন, অথবা " +
                "নিচে এলাকা বেছে নিন।"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = palette.card,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                "📍 অবস্থান বেছে নিন",
                color = palette.ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "বর্তমান অবস্থান: ${locationShortName(store)}",
                color = palette.mut, fontSize = 13.5.sp
            )
            Spacer(Modifier.height(16.dp))

            PrimaryButton(
                text = if (gpsBusy) "অবস্থান খোঁজা হচ্ছে…" else "🛰️ GPS দিয়ে অবস্থান নিন",
                modifier = Modifier.fillMaxWidth()
            ) {
                val fineGranted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (fineGranted) runGps() else permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(status, color = palette.active, fontSize = 13.5.sp,
                    lineHeight = 20.sp)
                if (status.contains("GPS বন্ধ")) {
                    Spacer(Modifier.height(8.dp))
                    OutlineButton("ফোনের অবস্থান সেটিংস খুলুন") {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("দ্রুত খুঁজুন", color = palette.ink, fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("গ্রাম, ইউনিয়ন, উপজেলা বা জেলার নাম লিখুন") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (search.trim().length >= 2) {
                val hits by produceState<List<GeoHit>>(emptyList(), search) {
                    delay(250)
                    value = withContext(Dispatchers.IO) {
                        searchGeo(context, search.trim())
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (hits.isEmpty()) {
                    Text(
                        "কিছু পাওয়া যায়নি। বানান মিলিয়ে আবার লিখুন, অথবা নিচে ধাপে ধাপে বেছে নিন।",
                        color = palette.mut, fontSize = 13.5.sp, lineHeight = 20.sp
                    )
                } else {
                    hits.forEach { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { applyHit(hit) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(hit.label, color = palette.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.Bold)
                            if (hit.sub.isNotBlank()) {
                                Text(hit.sub, color = palette.mut, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("ধাপে ধাপে বেছে নিন", color = palette.ink, fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))

            GeoDropdown(
                label = "বিভাগ",
                value = divisionName,
                options = divisions.map { it.name },
                enabled = true
            ) { name ->
                divisionName = name
                districtName = ""; upazilaName = ""; unionName = ""; village = ""
            }
            Spacer(Modifier.height(10.dp))
            GeoDropdown(
                label = "জেলা",
                value = districtName,
                options = division?.districts?.map { it.name } ?: emptyList(),
                enabled = division != null
            ) { name ->
                districtName = name
                upazilaName = ""; unionName = ""; village = ""
            }
            Spacer(Modifier.height(10.dp))
            GeoDropdown(
                label = "উপজেলা / থানা",
                value = upazilaName,
                options = district?.upazilas?.map { it.name } ?: emptyList(),
                enabled = district != null
            ) { name ->
                upazilaName = name
                unionName = ""; village = ""
            }
            Spacer(Modifier.height(10.dp))
            GeoDropdown(
                label = "ইউনিয়ন / পৌরসভা",
                value = unionName,
                options = upazila?.unions?.map { it.name } ?: emptyList(),
                enabled = upazila != null
            ) { name ->
                unionName = name
                village = ""
            }

            if (union != null && division != null && district != null && upazila != null) {
                Spacer(Modifier.height(12.dp))
                // গ্রাম/মৌজা/এলাকা তালিকা ও সাজেশন main thread-এ নয়;
                // বাংলা/ইংরেজি দুই নামেই খোঁজা যায় (BdVillages)।
                val unionIndex = union.index
                val suggestions by produceState<List<String>>(
                    emptyList(), village, unionIndex, unionName
                ) {
                    value = withContext(Dispatchers.IO) {
                        BdVillages.suggestionsFor(
                            context, unionIndex,
                            store.savedVillages(unionName), village
                        )
                    }
                }
                suggestions.forEach { name ->
                    Text(
                        "🏡 $name",
                        color = palette.ink, fontSize = 14.5.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { village = name }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                text = "এই অবস্থান সেট করুন",
                modifier = Modifier.fillMaxWidth()
            ) {
                val div = division
                val dist = district
                val upa = upazila
                val uni = union
                when {
                    div == null -> status = "আগে বিভাগ বেছে নিন।"
                    else -> {
                        val lat = uni?.lat ?: upa?.lat ?: dist?.lat ?: div.lat
                        val lon = uni?.lon ?: upa?.lon ?: dist?.lon ?: div.lon
                        val label = listOf(
                            village.trim(), uni?.name ?: "", upa?.name ?: "",
                            dist?.name ?: ""
                        ).firstOrNull { it.isNotBlank() } ?: div.name
                        applyHit(
                            GeoHit(
                                label = label,
                                sub = "",
                                lat = lat, lon = lon,
                                division = div.name,
                                district = dist?.name ?: "",
                                upazila = upa?.name ?: "",
                                union = uni?.name ?: "",
                                village = village.trim()
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeoDropdown(
    label: String,
    value: String,
    options: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    val palette = shellPalette
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(if (enabled) palette.chip else palette.line.copy(alpha = 0.4f))
                .border(1.5.dp, palette.line, RoundedCornerShape(16.dp))
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = palette.mut, fontSize = 12.sp)
                Text(
                    value.ifBlank { "বেছে নিন" },
                    color = if (value.isBlank()) palette.mut else palette.ink,
                    fontSize = 15.5.sp, fontWeight = FontWeight.Bold
                )
            }
            Text("▾", color = palette.mut, fontSize = 18.sp)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

/**
 * দ্রুত খোঁজা: বিভাগ/জেলা/উপজেলা/সিটি কর্পোরেশন/ইউনিয়ন/পৌরসভা/থানা +
 * সব গ্রাম/মৌজা/পৌর এলাকা/সিটি এলাকা — বাংলা ও ইংরেজি, বানান-ভিন্নতা
 * সহ্য করে, একই নামে উপজেলা-জেলাসহ আলাদা (BdVillages.search, অফলাইন)।
 */
private fun searchGeo(context: Context, query: String): List<GeoHit> =
    BdVillages.search(context, query, limit = 12).map { hit ->
        GeoHit(
            label = hit.name, sub = hit.sub,
            lat = hit.lat, lon = hit.lon,
            division = hit.division, district = hit.district,
            upazila = hit.upazila, union = hit.union, village = hit.village
        )
    }

/**
 * GPS স্থানাঙ্ক থেকে এলাকার নাম + hierarchy: প্রথমে অফলাইন নিকটতম
 * গ্রাম/এলাকা (BdVillages.nearest, ২৫ কিমি-র মধ্যে হলে পূর্ণ পথসহ);
 * না পেলে Geocoder-এর নাম BdGeo তালিকার সঙ্গে হুবহু মিললেই
 * বিভাগ/জেলা/উপজেলা বসে। ফেরত: দেখানোর মতো তাজা নাম, না পেলে খালি।
 */
private suspend fun reverseGeocodeHierarchy(
    context: Context,
    store: TaqwaStore,
    fix: PreciseFix
): String = withContext(Dispatchers.IO) {
    val nearest = BdVillages.nearest(context, fix.latitude, fix.longitude)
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
        nearest.name
    } else runCatching {
        @Suppress("DEPRECATION")
        val addresses = Geocoder(context, Locale("bn", "BD"))
            .getFromLocation(fix.latitude, fix.longitude, 1)
        val a = addresses?.firstOrNull() ?: return@runCatching ""

        fun clean(name: String?): String = (name ?: "").trim()
            .removeSuffix(" বিভাগ").removeSuffix(" জেলা")
            .removeSuffix(" উপজেলা").removeSuffix(" Division")
            .removeSuffix(" District").trim()

        val countryCode = a.countryCode?.uppercase(Locale.US) ?: ""
        if (countryCode == "BD") {
            store.country = "বাংলাদেশ"; store.countryCode = "BD"
            val division = BdGeo.divisions(context).firstOrNull {
                it.name == clean(a.adminArea)
            }
            val district = division?.districts?.firstOrNull {
                it.name == clean(a.subAdminArea)
            }
            val upazila = district?.upazilas?.firstOrNull {
                it.name == clean(a.locality) || it.name == clean(a.subLocality)
            }
            if (division != null) store.division = division.name
            if (district != null) store.district = district.name
            if (upazila != null) store.upazila = upazila.name
            val locality = clean(a.locality)
            if (upazila != null && locality.isNotBlank() &&
                locality != upazila.name
            ) {
                store.village = locality
            }
        } else if (countryCode.isNotBlank()) {
            store.countryCode = "OTHER"
            store.country = a.countryName?.takeIf { it.isNotBlank() } ?: countryCode
        }
        val name = listOfNotNull(a.locality, a.subAdminArea, a.adminArea)
            .firstOrNull { it.isNotBlank() } ?: ""
        if (name.isNotBlank()) store.placeName = name
        name
    }.getOrDefault("")
}

// ------------------------------------------------------------- কিবলা কম্পাস

/**
 * কিবলা কম্পাস — ফোনের সেন্সর (rotation vector, না থাকলে accelerometer +
 * magnetometer)। সেন্সর না থাকলে স্পষ্ট বার্তা; কিবলা ডিগ্রি feature হিসাব থেকে।
 */
@Composable
fun QiblaScreen(
    store: TaqwaStore,
    onBack: () -> Unit,
    onLocation: () -> Unit
) {
    val palette = shellPalette
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    var sensorMissing by remember { mutableStateOf(false) }
    var sensorName by remember { mutableStateOf("") }
    // সেন্সরের নির্ভুলতা (SensorManager.SENSOR_STATUS_*); -1 = এখনো জানা নেই
    var sensorAccuracy by remember { mutableStateOf(-1) }

    DisposableEffect(Unit) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (manager == null) {
            sensorMissing = true
            return@DisposableEffect onDispose {}
        }
        val rotation = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (rotation == null && (accel == null || magnet == null)) {
            sensorMissing = true
            return@DisposableEffect onDispose {}
        }
        sensorName = if (rotation != null) "rotation vector" else "accelerometer + magnetometer"

        var gravity: FloatArray? = null
        var geomagnetic: FloatArray? = null
        var smoothed: Float? = null

        // চৌম্বক উত্তর থেকে প্রকৃত উত্তরে সংশোধন (অবস্থান জানা থাকলে)
        val declination = runCatching {
            GeomagneticField(
                store.lat.toFloat(), store.lon.toFloat(), 0f,
                System.currentTimeMillis()
            ).declination
        }.getOrDefault(0f)

        fun publish(azimuthDeg: Float) {
            val normalized =
                ((azimuthDeg + declination) % 360f + 360f) % 360f
            val prev = smoothed
            smoothed = if (prev == null) {
                normalized
            } else {
                var diff = normalized - prev
                if (diff > 180f) diff -= 360f
                if (diff < -180f) diff += 360f
                ((prev + diff * 0.18f) % 360f + 360f) % 360f
            }
            heading = smoothed
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        val matrix = FloatArray(9)
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        val orientation = FloatArray(3)
                        SensorManager.getOrientation(matrix, orientation)
                        publish(Math.toDegrees(orientation[0].toDouble()).toFloat())
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        gravity = lowPass(event.values, gravity)
                        computeFromAccelMag()
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        geomagnetic = lowPass(event.values, geomagnetic)
                        computeFromAccelMag()
                    }
                }
            }

            private fun computeFromAccelMag() {
                val g = gravity ?: return
                val m = geomagnetic ?: return
                val matrix = FloatArray(9)
                val inclination = FloatArray(9)
                if (SensorManager.getRotationMatrix(matrix, inclination, g, m)) {
                    val orientation = FloatArray(3)
                    SensorManager.getOrientation(matrix, orientation)
                    publish(Math.toDegrees(orientation[0].toDouble()).toFloat())
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                sensorAccuracy = accuracy
            }
        }

        if (rotation != null) {
            manager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
        } else {
            manager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            manager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager.unregisterListener(listener) }
    }

    val qibla = remember(store.lat, store.lon) {
        PrayerTimes.qiblaBearing(store.lat, store.lon)
    }
    val makkahKm = remember(store.lat, store.lon) {
        PrayerTimes.makkahDistanceKm(store.lat, store.lon)
    }
    val head = heading
    val needleAngle = if (head != null) (qibla - head).toFloat() else 0f
    val aligned = head != null && angularDiff(qibla.toFloat(), head) <= 5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.card)
                    .border(1.5.dp, palette.line, CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text("←", color = palette.ink, fontSize = 19.sp,
                    fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Text("🧭 কিবলা কম্পাস", color = palette.ink, fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold)
        }

        Text(
            "অবস্থান: ${locationShortName(store)}",
            color = palette.mut, fontSize = 14.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "কিবলার দিক: ${bnNum(qibla.toInt())}° (উত্তর থেকে, ${cardinalBn(qibla.toFloat())})",
            color = palette.active, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "মক্কার দূরত্ব: প্রায় ${bnNum(makkahKm.toInt())} কিলোমিটার",
            color = palette.mut, fontSize = 14.sp
        )
        Spacer(Modifier.height(20.dp))

        if (sensorMissing) {
            ShellCard {
                Text(
                    "এই ফোনে কম্পাস সেন্সর নেই (rotation vector-ও নেই, accelerometer + magnetometer-ও নেই), তাই ঘূর্ণায়মান কম্পাস চলবে না।",
                    color = palette.ink, fontSize = 15.sp, lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "আপনার এলাকা থেকে কিবলা উত্তর দিক থেকে ${bnNum(qibla.toInt())}° " +
                        "ঘড়ির কাঁটার দিকে। অন্য কম্পাস দিয়ে উত্তর বের করে সেই অনুযায়ী ঘুরুন।",
                    color = palette.mut, fontSize = 14.sp, lineHeight = 21.sp
                )
            }
        } else {
            // কম্পাস ডায়াল
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF0B4A34), Color(0xFF06301F))
                        )
                    )
                    .border(
                        if (aligned) 3.dp else 2.dp,
                        if (aligned) Color(0xFF34D399) else palette.gold,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val radius = size.minDimension / 2 - 18.dp.toPx()
                    for (deg in 0 until 360 step 5) {
                        val rad = Math.toRadians((deg - 90).toDouble())
                        val inner = radius - when {
                            deg % 90 == 0 -> 18.dp.toPx()
                            deg % 30 == 0 -> 12.dp.toPx()
                            else -> 7.dp.toPx()
                        }
                        drawLine(
                            color = if (deg % 90 == 0) Color(0xFFF3D97B)
                                else Color.White.copy(alpha = 0.45f),
                            start = Offset(
                                center.x + (inner * cos(rad)).toFloat(),
                                center.y + (inner * sin(rad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (radius * cos(rad)).toFloat(),
                                center.y + (radius * sin(rad)).toFloat()
                            ),
                            strokeWidth = if (deg % 90 == 0) 3.dp.toPx() else 1.2.dp.toPx()
                        )
                    }
                }
                // দিকের অক্ষর (ফোন ঘুরলে সরে): উ/পূ/দ/প
                if (head != null) {
                    listOf(
                        "উ" to 0f, "পূ" to 90f, "দ" to 180f, "প" to 270f
                    ).forEach { (label, deg) ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .rotate(deg - head),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Text(
                                label,
                                color = if (label == "উ") Color(0xFFFDA4AF)
                                    else Color(0xFFF3D97B),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .rotate(head - deg)
                                    .padding(top = 24.dp)
                            )
                        }
                    }
                }
                // কিবলা সূচক
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(needleAngle),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(34.dp))
                    Text("🕋", fontSize = 30.sp)
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(74.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(palette.gold, palette.em2)
                                )
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(palette.em2)
                        .border(2.5.dp, palette.gold, CircleShape)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                when {
                    head == null -> "কম্পাস চালু হচ্ছে… ফোনটি সমতল ধরে রাখুন।"
                    aligned -> "আলহামদুলিল্লাহ, আপনি কিবলার দিকে মুখ করে আছেন।"
                    else -> "ফোনটি ধীরে ঘোরান — কাবার চিহ্ন উপরে এলে সেটাই কিবলার দিক।"
                },
                color = if (aligned) palette.active else palette.ink,
                fontSize = 15.5.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp)
            )
            if (head != null) {
                Spacer(Modifier.height(6.dp))
                val turn = ((qibla.toFloat() - head + 540f) % 360f) - 180f
                Text(
                    "ফোনের দিক: ${bnNum(head.toInt())}° (${cardinalBn(head)})" +
                        if (aligned) ""
                        else if (turn > 0) " · আরও ${bnNum(turn.toInt())}° ডানে ঘুরুন"
                        else " · আরও ${bnNum((-turn).toInt())}° বাঁয়ে ঘুরুন",
                    color = palette.mut, fontSize = 13.5.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when (sensorAccuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH ->
                            "কম্পাসের নির্ভুলতা: উচ্চ"
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM ->
                            "কম্পাসের নির্ভুলতা: মাঝারি"
                        SensorManager.SENSOR_STATUS_ACCURACY_LOW,
                        SensorManager.SENSOR_STATUS_UNRELIABLE ->
                            "কম্পাসের নির্ভুলতা: কম — ক্যালিব্রেশন দরকার"
                        else -> "কম্পাসের নির্ভুলতা যাচাই হচ্ছে…"
                    },
                    color = if (sensorAccuracy in 0..1) Color(0xFFB45309)
                        else palette.mut,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                if (sensorAccuracy in 0..1) {
                    Spacer(Modifier.height(8.dp))
                    ShellCard {
                        Text(
                            "ক্যালিব্রেশন: ফোনটি হাতে নিয়ে ৮-আকৃতিতে কয়েকবার " +
                                "নাড়ান, তারপর সমতল ধরে আবার দেখুন। লোহা, চুম্বক, " +
                                "স্পিকার ও বৈদ্যুতিক তারের কাছে দিক ভুল হতে পারে।",
                            color = palette.ink, fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "সঠিক দিকের জন্য ফোনটি ৮-আকৃতিতে নাড়িয়ে কম্পাস ঠিক করে নিন; " +
                    "লোহা/চুম্বকের কাছে দিক ভুল হতে পারে।",
                color = palette.mut, fontSize = 12.5.sp, lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            if (sensorName.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("সেন্সর: $sensorName", color = palette.mut, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(20.dp))
        OutlineButton("📍 অবস্থান বদলান") { onLocation() }
    }
}

private fun lowPass(input: FloatArray, output: FloatArray?): FloatArray {
    if (output == null) return input.clone()
    for (i in input.indices) {
        output[i] = output[i] + 0.12f * (input[i] - output[i])
    }
    return output
}

private fun angularDiff(a: Float, b: Float): Float {
    var diff = (a - b) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return kotlin.math.abs(diff)
}

/** ডিগ্রি থেকে বাংলা দিকের নাম। */
private fun cardinalBn(deg: Float): String {
    val names = listOf(
        "উত্তর", "উত্তর-পূর্ব", "পূর্ব", "দক্ষিণ-পূর্ব",
        "দক্ষিণ", "দক্ষিণ-পশ্চিম", "পশ্চিম", "উত্তর-পশ্চিম"
    )
    val idx = (((deg % 360f) + 360f) % 360f / 45f + 0.5f).toInt() % 8
    return names[idx]
}
