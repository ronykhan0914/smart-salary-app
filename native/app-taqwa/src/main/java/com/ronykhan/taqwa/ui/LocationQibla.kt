package com.ronykhan.taqwa.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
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
import com.ronykhan.taqwa.feature.BdGeo
import com.ronykhan.taqwa.feature.BdVillages
import com.ronykhan.taqwa.feature.PrayerTimes
import com.ronykhan.taqwa.feature.TaqwaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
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

    val divisions = remember { BdGeo.divisions }
    var division by remember {
        mutableStateOf(divisions.firstOrNull { it.name == store.division })
    }
    var district by remember {
        mutableStateOf(division?.districts?.firstOrNull { it.name == store.district })
    }
    var upazila by remember {
        mutableStateOf(district?.upazilas?.firstOrNull { it.name == store.upazila })
    }
    var union by remember {
        mutableStateOf(upazila?.unions?.firstOrNull { it.name == store.union })
    }
    var village by remember { mutableStateOf(store.village) }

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
        showMessage("অবস্থান সেট হয়েছে: ${hit.label}")
        onClose()
    }

    fun runGps() {
        if (gpsBusy) return
        gpsBusy = true
        status = "GPS দিয়ে অবস্থান খোঁজা হচ্ছে…"
        scope.launch {
            val result = fetchGpsLocation(context)
            gpsBusy = false
            when (result) {
                is GpsResult.Success -> {
                    val loc = result.location
                    store.lat = loc.latitude
                    store.lon = loc.longitude
                    store.gpsVerified = true
                    store.gpsAccuracy = if (loc.hasAccuracy()) loc.accuracy.toDouble() else 0.0
                    store.gpsTimestamp = System.currentTimeMillis()
                    val name = reverseGeocodeName(context, loc)
                    if (name.isNotBlank()) store.placeName = name
                    showMessage(
                        "GPS অবস্থান সেট হয়েছে" +
                            if (name.isNotBlank()) ": $name" else "।"
                    )
                    onClose()
                }
                is GpsResult.Failure -> status = result.message
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            runGps()
        } else {
            status = "অবস্থানের অনুমতি দেওয়া হয়নি, তাই GPS চলবে না। অনুমতি দিতে চাইলে " +
                "আবার “GPS দিয়ে অবস্থান নিন” চাপুন, অথবা নিচে এলাকা বেছে নিন।"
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
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                if (granted) runGps() else permissionLauncher.launch(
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
                value = division?.name ?: "",
                options = divisions.map { it.name },
                enabled = true
            ) { name ->
                division = divisions.firstOrNull { it.name == name }
                district = null; upazila = null; union = null; village = ""
            }
            Spacer(Modifier.height(10.dp))
            GeoDropdown(
                label = "জেলা",
                value = district?.name ?: "",
                options = division?.districts?.map { it.name } ?: emptyList(),
                enabled = division != null
            ) { name ->
                district = division?.districts?.firstOrNull { it.name == name }
                upazila = null; union = null; village = ""
            }
            Spacer(Modifier.height(10.dp))
            GeoDropdown(
                label = "উপজেলা / থানা",
                value = upazila?.name ?: "",
                options = district?.upazilas?.map { it.name } ?: emptyList(),
                enabled = district != null
            ) { name ->
                upazila = district?.upazilas?.firstOrNull { it.name == name }
                union = null; village = ""
            }
            Spacer(Modifier.height(10.dp))
            GeoDropdown(
                label = "ইউনিয়ন / পৌরসভা",
                value = union?.name ?: "",
                options = upazila?.unions?.map { it.name } ?: emptyList(),
                enabled = upazila != null
            ) { name ->
                union = upazila?.unions?.firstOrNull { it.name == name }
                village = ""
            }

            if (union != null && division != null && district != null && upazila != null) {
                Spacer(Modifier.height(12.dp))
                val unionIndex = remember(division, district, upazila, union) {
                    BdGeo.unionIndex(
                        division!!.name, district!!.name, upazila!!.name, union!!.name
                    )
                }
                val allVillages = remember(unionIndex) {
                    if (unionIndex >= 0) BdVillages.villagesFor(context, unionIndex)
                    else emptyList()
                }
                OutlinedTextField(
                    value = village,
                    onValueChange = { village = it },
                    label = { Text("গ্রাম (লিখুন বা নিচে থেকে বেছে নিন)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val suggestions = remember(village, allVillages) {
                    BdVillages.suggestions(
                        allVillages,
                        store.savedVillages(union!!.name),
                        village
                    )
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

/** দ্রুত খোঁজা: বিভাগ/জেলা/উপজেলা/ইউনিয়ন + গ্রাম (BdGeo/BdVillages)। */
private fun searchGeo(context: Context, query: String): List<GeoHit> {
    val hits = mutableListOf<GeoHit>()
    for (div in BdGeo.divisions) {
        if (div.name.contains(query)) {
            hits.add(GeoHit(div.name, "বিভাগ", div.lat, div.lon, division = div.name))
        }
        for (dist in div.districts) {
            if (dist.name.contains(query)) {
                hits.add(
                    GeoHit(
                        dist.name, "${div.name} বিভাগ", dist.lat ?: div.lat,
                        dist.lon ?: div.lon, division = div.name, district = dist.name
                    )
                )
            }
            for (upa in dist.upazilas) {
                if (upa.name.contains(query)) {
                    hits.add(
                        GeoHit(
                            upa.name, "${dist.name}, ${div.name}",
                            upa.lat ?: dist.lat ?: div.lat,
                            upa.lon ?: dist.lon ?: div.lon,
                            division = div.name, district = dist.name, upazila = upa.name
                        )
                    )
                }
                for (uni in upa.unions) {
                    if (uni.name.contains(query)) {
                        hits.add(
                            GeoHit(
                                uni.name, "${upa.name}, ${dist.name}",
                                uni.lat ?: upa.lat ?: dist.lat ?: div.lat,
                                uni.lon ?: upa.lon ?: dist.lon ?: div.lon,
                                division = div.name, district = dist.name,
                                upazila = upa.name, union = uni.name
                            )
                        )
                    }
                }
            }
        }
        if (hits.size >= 12) return hits.take(12)
    }
    if (hits.size < 12) {
        // গ্রাম খোঁজা: ইউনিয়নের ক্রম ধরে লাইন পড়া
        val lines = BdVillages.loadLines(context)
        var index = 0
        outer@ for (div in BdGeo.divisions) {
            for (dist in div.districts) {
                for (upa in dist.upazilas) {
                    for (uni in upa.unions) {
                        val villages = BdVillages.villagesAt(lines, index)
                        for (v in villages) {
                            if (v.contains(query)) {
                                hits.add(
                                    GeoHit(
                                        v, "${uni.name}, ${upa.name}, ${dist.name}",
                                        uni.lat ?: upa.lat ?: dist.lat ?: div.lat,
                                        uni.lon ?: upa.lon ?: dist.lon ?: div.lon,
                                        division = div.name, district = dist.name,
                                        upazila = upa.name, union = uni.name, village = v
                                    )
                                )
                                if (hits.size >= 12) break@outer
                            }
                        }
                        index++
                    }
                }
            }
        }
    }
    return hits.take(12)
}

private sealed class GpsResult {
    data class Success(val location: Location) : GpsResult()
    data class Failure(val message: String) : GpsResult()
}

/** একবারের GPS অবস্থান; ব্যর্থতায় স্পষ্ট বাংলা কারণ। */
private suspend fun fetchGpsLocation(context: Context): GpsResult {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return GpsResult.Failure("এই ফোনে অবস্থান সেবা পাওয়া যায়নি। নিচে এলাকা বেছে নিন।")
    val gpsOn = runCatching {
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }.getOrDefault(false)
    val networkOn = runCatching {
        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)
    if (!gpsOn && !networkOn) {
        return GpsResult.Failure(
            "ফোনের GPS বন্ধ আছে। অবস্থান সেটিংস থেকে চালু করে আবার চেষ্টা করুন, " +
                "অথবা নিচে এলাকা বেছে নিন।"
        )
    }
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER
    ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

    // সাম্প্রতিক জানা অবস্থান থাকলে সেটাই (দ্রুত)
    for (provider in providers) {
        val last = runCatching {
            @Suppress("MissingPermission")
            manager.getLastKnownLocation(provider)
        }.getOrNull()
        if (last != null &&
            System.currentTimeMillis() - last.time < 5 * 60 * 1000
        ) {
            return GpsResult.Success(last)
        }
    }

    val location = withTimeoutOrNull(20_000) {
        suspendCancellableCoroutine<Location?> { cont ->
            val listener = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    if (cont.isActive) cont.resume(loc)
                }
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            try {
                for (provider in providers) {
                    @Suppress("MissingPermission")
                    manager.requestLocationUpdates(provider, 0L, 0f, listener)
                }
            } catch (e: SecurityException) {
                if (cont.isActive) cont.resume(null)
            }
            cont.invokeOnCancellation {
                runCatching { manager.removeUpdates(listener) }
            }
        }
    }
    return if (location != null) {
        GpsResult.Success(location)
    } else {
        GpsResult.Failure(
            "GPS অবস্থান পাওয়া যায়নি। খোলা জায়গায় গিয়ে আবার চেষ্টা করুন, " +
                "অথবা নিচে এলাকা বেছে নিন।"
        )
    }
}

/** GPS স্থানাঙ্ক থেকে এলাকার নাম (পাওয়া গেলে); না পেলে খালি। */
private suspend fun reverseGeocodeName(context: Context, loc: Location): String =
    withContext(Dispatchers.IO) {
        runCatching {
            @Suppress("DEPRECATION")
            val addresses = Geocoder(context, Locale("bn", "BD"))
                .getFromLocation(loc.latitude, loc.longitude, 1)
            val a = addresses?.firstOrNull() ?: return@runCatching ""
            listOfNotNull(a.locality, a.subAdminArea, a.adminArea)
                .firstOrNull { it.isNotBlank() } ?: ""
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

        fun publish(azimuthDeg: Float) {
            val normalized = ((azimuthDeg % 360f) + 360f) % 360f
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

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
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
            "কিবলার দিক: ${bnNum(qibla.toInt())}° (উত্তর থেকে)",
            color = palette.active, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(20.dp))

        if (sensorMissing) {
            ShellCard {
                Text(
                    "এই ফোনে কম্পাস সেন্সর পাওয়া যায়নি, তাই ঘূর্ণায়মান কম্পাস চলবে না।",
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
                        Brush.radialGradient(listOf(palette.card, palette.chip))
                    )
                    .border(2.dp, palette.gold.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val radius = size.minDimension / 2 - 18.dp.toPx()
                    for (deg in 0 until 360 step 15) {
                        val rad = Math.toRadians((deg - 90).toDouble())
                        val inner = radius - if (deg % 90 == 0) 16.dp.toPx() else 9.dp.toPx()
                        drawLine(
                            color = palette.mut.copy(alpha = 0.55f),
                            start = Offset(
                                center.x + (inner * cos(rad)).toFloat(),
                                center.y + (inner * sin(rad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (radius * cos(rad)).toFloat(),
                                center.y + (radius * sin(rad)).toFloat()
                            ),
                            strokeWidth = if (deg % 90 == 0) 2.5.dp.toPx() else 1.5.dp.toPx()
                        )
                    }
                }
                // উত্তর চিহ্ন (ফোন ঘুরলে সরে)
                if (head != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .rotate(-head),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            "উ",
                            color = Color(0xFFE11D48), fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(top = 26.dp)
                        )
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
                Text(
                    "ফোনের দিক: ${bnNum(head.toInt())}°",
                    color = palette.mut, fontSize = 13.5.sp
                )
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
