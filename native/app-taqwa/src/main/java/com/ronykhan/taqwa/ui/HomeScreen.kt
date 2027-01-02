package com.ronykhan.taqwa.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.taqwa.R
import com.ronykhan.taqwa.data.ShellState
import com.ronykhan.taqwa.feature.Hijri
import com.ronykhan.taqwa.feature.PrayerTimings
import com.ronykhan.taqwa.feature.PrayerTimes
import com.ronykhan.taqwa.feature.TaqwaCalendar
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.TemperatureLogic
import com.ronykhan.taqwa.feature.TemperatureRepository
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** মেন্যু টাইল — ক্রম ও নাম অনুমোদিত হোম ডেমো v6 হুবহু (১২ টাইল, ৩ বিভাগ)। */
data class MenuTile(val routeId: String, val label: String, val iconRes: Int)

val MENU_SECTIONS: List<Pair<String, List<MenuTile>>> = listOf(
    "নামাজ ও আমল" to listOf(
        MenuTile("namaz", "নামাজের হিসাব", R.drawable.ic_tile_namaz),
        MenuTile("amal", "দৈনিক আমল", R.drawable.ic_tile_amal),
        MenuTile("qada", "কাজা নামাজ", R.drawable.ic_tile_qada)
    ),
    "কুরআন ও শিক্ষা" to listOf(
        MenuTile("talim", "তালিম", R.drawable.ic_tile_talim),
        MenuTile("quran", "প্রতিদিনের কুরআন", R.drawable.ic_tile_quran),
        MenuTile("calendar", "ইসলামিক ক্যালেন্ডার", R.drawable.ic_tile_calendar)
    ),
    "আরও সুবিধা" to listOf(
        MenuTile("ramadan", "রমজান", R.drawable.ic_tile_ramadan),
        MenuTile("qibla", "কিবলা কম্পাস", R.drawable.ic_tile_qibla),
        MenuTile("mosque", "মসজিদে অবস্থান", R.drawable.ic_tile_mosque),
        MenuTile("report", "রিপোর্ট", R.drawable.ic_tile_report),
        MenuTile("alarm", "নামাজের অ্যালার্ম", R.drawable.ic_tile_alarm),
        MenuTile("settings", "সেটিংস", R.drawable.ic_tile_settings)
    )
)

/**
 * হোম — অনুমোদিত ডেমো v6 হুবহু: টপবার, হিজরি কার্ড, মসজিদ ছবির সান-কার্ডে
 * ৩০dp আসল সূর্য বাঁকে সচল, চলমান ওয়াক্তের অগ্রগতি-রেখা, খোঁজা, দুটি
 * মিনি-কার্ড, ব্যাকগ্রাউন্ড-বিহীন মেন্যু গ্রিড (১২ টাইল ক্রম অনুযায়ী)।
 * সময়/হিজরি/হিসাব feature অংশের আসল হিসাব থেকে (PrayerTimes/Hijri/Room)।
 */
@Composable
fun HomeScreen(
    state: ShellState,
    store: TaqwaStore,
    db: TaqwaDatabase,
    onTile: (String) -> Unit,
    onAvatar: () -> Unit,
    onLocation: () -> Unit
) {
    val palette = shellPalette
    var now by remember { mutableStateOf(TaqwaCalendar.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = TaqwaCalendar.now()
        }
    }
    val today = now.toLocalDate()
    // অবস্থান/পদ্ধতি বদলালে সময় আবার হিসাব (store-এর মান পড়লেই recompose-এ ধরা পড়ে না,
    // তাই now বদলানোর সঙ্গে সঙ্গে নতুন মান পড়া হয়)
    val timings = remember(today, now.minute, store.lat, store.lon, store.method, store.school) {
        store.timings(today)
    }
    val tomorrowTimings = remember(today, store.lat, store.lon) {
        store.timings(today.plusDays(1))
    }
    val records by db.prayerDao().day(today.toString(), store.activeAccount)
        .collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll(store.activeAccount)
        .collectAsState(initial = emptyList())

    val nowMins = now.hour * 60 + now.minute + now.second / 60f
    val waqts = PrayerTimes.PRAYERS.map { (id, name) ->
        Triple(id, name, PrayerTimings.minutes(timings.byId(id)))
    }
    // চলমান ও পরের ওয়াক্ত (এশা পার হলে পরের দিনের ফজর)
    val currentIdx = waqts.indexOfLast { it.third <= nowMins }
    val currentName: String
    val currentStart: Int
    val nextName: String
    val nextStart: Int
    if (currentIdx >= 0) {
        currentName = waqts[currentIdx].second
        currentStart = waqts[currentIdx].third
        if (currentIdx < waqts.lastIndex) {
            nextName = waqts[currentIdx + 1].second
            nextStart = waqts[currentIdx + 1].third
        } else {
            nextName = "ফজর"
            nextStart = PrayerTimings.minutes(tomorrowTimings.fajr) + 1440
        }
    } else {
        currentName = "এশা"
        currentStart = PrayerTimings.minutes(
            store.timings(today.minusDays(1)).isha
        ) - 1440
        nextName = "ফজর"
        nextStart = waqts[0].third
    }
    val waqtProgress = if (nextStart > currentStart) {
        ((nowMins - currentStart) / (nextStart - currentStart)).coerceIn(0f, 1f)
    } else 0f
    val remainingMins = (nextStart - nowMins).toInt().coerceAtLeast(0)

    val sunriseMins = PrayerTimings.minutes(timings.sunrise)
    val sunsetMins = PrayerTimings.minutes(timings.sunset)
    val sunFrac = if (sunsetMins > sunriseMins) {
        ((nowMins - sunriseMins) / (sunsetMins - sunriseMins)).coerceIn(0f, 1f)
    } else 0.5f
    val sunDim = nowMins < sunriseMins - 20 || nowMins > sunsetMins + 20

    val fardDone = records.count { it.fard }
    val amalPercent = (fardDone * 100 / 5)
    val qadaPending = qada.count { it.status != "done" }
    val qadaDone = qada.count { it.status == "done" }

    // তাপমাত্রা (মালিকের নির্দেশ 2027-01-02): সংরক্ষিত অবস্থানে
    // Open-Meteo থেকে সর্বোচ্চ প্রতি ৩০ মিনিটে হালনাগাদ; অফলাইনে
    // শেষ মান পুরোনো চিহ্নসহ, তথ্য না থাকলে স্পষ্ট বার্তা। উইজেটের
    // সঙ্গে একই সংরক্ষণ (TemperatureRepository)।
    val context = LocalContext.current
    var temperature by remember {
        mutableStateOf(TemperatureRepository.load(context))
    }
    LaunchedEffect(store.lat, store.lon, today, now.hour, now.minute >= 30) {
        temperature = withContext(Dispatchers.IO) {
            TemperatureRepository.refreshIfNeeded(context, store.lat, store.lon)
        }
    }

    var search by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
    ) {
        // ---- টপবার ----
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            UserAvatar(
                name = state.userName,
                photoUri = state.userPhotoUri,
                size = 48.dp,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onAvatar() }
            )
            // তারিখ pill -> ইসলামিক ক্যালেন্ডার
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.linearGradient(listOf(palette.card, palette.chip)))
                    .border(1.5.dp, palette.gold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable { onTile("calendar") }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📅", fontSize = 15.sp)
                Spacer(Modifier.width(6.dp))
                Text(
                    bnMonthDay(today),
                    color = palette.ink,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.weight(1f))
            // অবস্থান pill -> অবস্থান বাছাই শিট
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.linearGradient(listOf(palette.card, palette.chip)))
                    .border(1.5.dp, palette.gold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable { onLocation() }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📍", fontSize = 15.sp)
                Spacer(Modifier.width(4.dp))
                Text(
                    locationShortName(store) + " ▾",
                    color = palette.active,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        // ---- হিজরি কার্ড ----
        val hijri = remember(today) { Hijri.fromGregorian(today) }
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF043D2C), Color(0xFF047857), Color(0xFF0A9D6C))
                    )
                )
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(Color(0x59F3D97B), Color.Transparent),
                            center = Offset(size.width * 0.85f, -size.height * 0.2f),
                            radius = size.width * 0.55f
                        )
                    )
                }
                .border(1.5.dp, Color(0x8CF3D97B), RoundedCornerShape(22.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${bnNum(hijri.day)} ${hijri.monthName} ${bnNum(hijri.year)} হি. " +
                    "${ARABIC_WEEKDAYS[today.dayOfWeek]} ☾",
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${BN_WEEKDAYS[today.dayOfWeek]}, ${bnMonthDay(today)} " +
                    "${bnNum(today.year)} • ${TaqwaCalendar.season(today)} • অফলাইনে চলছে" +
                    " • " + TemperatureLogic.displayText(
                        temperature, System.currentTimeMillis(),
                        store.lat, store.lon),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "✦ ✦ ✦",
                color = Color(0xB3F3D97B),
                fontSize = 9.sp,
                letterSpacing = 8.sp
            )
        }

        Spacer(Modifier.height(12.dp))

        // ---- সান-কার্ড ----
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .border(2.dp, palette.gold.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().height(196.dp)
            ) {
                val w = maxWidth
                val h = maxHeight
                Image(
                    painter = painterResource(R.drawable.mosque_bg),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color(0x8C042F24),
                            0.42f to Color(0x0D042F24),
                            0.88f to Color(0xB8032018)
                        )
                    )
                )
                // বাঁকানো ড্যাশ লাইন (ডেমোর SVG path অনুযায়ী)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sx = size.width / 358f
                    val sy = size.height / 196f
                    drawArc(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0x40F3D97B), Color(0xFFFFE9A8), Color(0x40F3D97B)
                            )
                        ),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(26f * sx, 30f * sy),
                        size = Size(306f * sx, 276f * sy),
                        style = Stroke(
                            width = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(1.dp.toPx(), 7.dp.toPx()), 0f
                            )
                        )
                    )
                }
                // সূর্য — ৩০dp আসল ছবি, বাঁকের উপর সচল
                val angle = PI * (1f - sunFrac)
                val sunX = w / 2 + (w / 2 - 26.dp) * cos(angle).toFloat()
                val sunY = (h - 28.dp) - (h - 58.dp) * sin(angle).toFloat()
                Image(
                    painter = painterResource(R.drawable.nasa_sun),
                    contentDescription = "সূর্য",
                    modifier = Modifier
                        .offset(x = sunX - 15.dp, y = sunY - 15.dp)
                        .size(30.dp)
                        .alpha(if (sunDim) 0.35f else 1f)
                        .shadow(12.dp, CircleShape, ambientColor = Color(0xFFFFC440),
                            spotColor = Color(0xFFFFA028))
                        .clip(CircleShape)
                        .border(2.dp, Color(0xFFFFF3C4), CircleShape),
                    contentScale = ContentScale.Crop
                )
                // বর্তমান সময়
                Text(
                    text = "☀ ${bnNowClock(now)}",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.6f),
                            offset = Offset(0f, 2f), blurRadius = 8f
                        )
                    ),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
                // চলমান / পরের ওয়াক্ত
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 34.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "$currentName ${bnClockMinutes(currentStart)}",
                            color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("চলমান ওয়াক্ত", color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "$nextName ${bnClockMinutes(nextStart)} 🔔",
                            color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("পরের ওয়াক্ত", color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp)
                    }
                }
                // সূর্যোদয় / সূর্যাস্ত chip
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SunChip("🌅 সূর্যোদয় ${bnClock(timings.sunrise)}")
                    SunChip("🌇 সূর্যাস্ত ${bnClock(timings.sunset)}")
                }
            }

            // চলমান ওয়াক্তের অগ্রগতি
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xE0032018), Color(0xFF043D2C))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(currentName, color = Color.White, fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${bnClockMinutes(currentStart)} – ${bnClockMinutes(nextStart)}",
                        color = Color(0xFFF3D97B), fontSize = 13.5.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                ) {
                    val transition = rememberInfiniteTransition(label = "shine")
                    // মান composition-এ না পড়ে layout phase-এ: প্রতি
                    // frame-এ recomposition নয়, দৃশ্য হুবহু একই।
                    val shine = transition.animateFloat(
                        initialValue = 1.8f, targetValue = -0.8f,
                        animationSpec = infiniteRepeatable(
                            tween(2200, easing = LinearEasing), RepeatMode.Restart
                        ), label = "shineX"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(waqtProgress.coerceAtLeast(0.02f))
                            .height(12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF059669), Color(0xFF34D399),
                                        Color(0xFFF3D97B)
                                    )
                                )
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.35f)
                                .height(12.dp)
                                .offset {
                                    IntOffset((shine.value * 120).dp.roundToPx(), 0)
                                }
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.45f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pulseTransition = rememberInfiniteTransition(label = "pulse")
                    val pulse = pulseTransition.animateFloat(
                        initialValue = 1f, targetValue = 0.35f,
                        animationSpec = infiniteRepeatable(
                            tween(700, easing = LinearEasing), RepeatMode.Reverse
                        ), label = "pulseAlpha"
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .graphicsLayer { alpha = pulse.value }
                                .clip(CircleShape)
                                .background(Color(0xFF34D399))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("চলমান", color = Color.White, fontSize = 12.5.sp)
                    }
                    Text(
                        remainingText(remainingMins),
                        color = Color.White, fontSize = 12.5.sp
                    )
                }
            }
        }

        // ---- খোঁজা ----
        Row(
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(palette.card)
                .border(1.5.dp, palette.line, RoundedCornerShape(999.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🔍  ", fontSize = 14.5.sp)
            Box(modifier = Modifier.weight(1f)) {
                if (search.isEmpty()) {
                    Text(
                        "খুঁজুন — নামাজ, আমল, তালিম…",
                        color = palette.mut, fontSize = 14.5.sp
                    )
                }
                BasicTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.ink, fontSize = 14.5.sp),
                    cursorBrush = SolidColor(palette.em2),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (search.isNotEmpty()) {
                Text(
                    "✕", color = palette.mut, fontSize = 15.sp,
                    modifier = Modifier.clickable { search = "" }.padding(4.dp)
                )
            }
        }
        if (search.isNotBlank()) {
            val results = MENU_SECTIONS.flatMap { it.second }
                .filter { it.label.contains(search.trim()) }
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.card)
                    .border(1.5.dp, palette.line, RoundedCornerShape(20.dp))
                    .padding(8.dp)
            ) {
                if (results.isEmpty()) {
                    Text(
                        "কিছু পাওয়া যায়নি। অন্য শব্দ দিয়ে খুঁজুন।",
                        color = palette.mut, fontSize = 14.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                } else {
                    results.forEach { tile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { search = ""; onTile(tile.routeId) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(tile.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(tile.label, color = palette.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // ---- দুটি মিনি-কার্ড ----
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MiniCard(
                modifier = Modifier.weight(1f),
                title = "আজকের অগ্রগতি",
                big = "${bnNum(amalPercent)}%",
                sub = "${bnNum(fardDone)}/${bnNum(5)} ফরজ আদায়",
                fraction = fardDone / 5f
            ) { onTile("amal") }
            MiniCard(
                modifier = Modifier.weight(1f),
                title = "কাজা বাকি",
                big = "${bnNum(qadaPending)}টি",
                sub = "ফরজ ওয়াক্ত",
                fraction = if (qada.isEmpty()) 0f
                else qadaDone.toFloat() / qada.size
            ) { onTile("qada") }
        }

        // ---- মেন্যু (v2 ডিজাইন: পেছনে কার্ড/বাক্স নেই) ----
        Column(
            modifier = Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .background(palette.card)
                .drawBehind {
                    drawLine(
                        color = palette.line,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                .padding(bottom = 14.dp)
        ) {
            MENU_SECTIONS.forEach { (section, tiles) ->
                Text(
                    section,
                    color = palette.ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp)
                )
                tiles.chunked(3).forEach { rowTiles ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        rowTiles.forEach { tile ->
                            MenuTileView(tile, Modifier.weight(1f)) { onTile(tile.routeId) }
                        }
                        repeat(3 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SunChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x8C032018))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniCard(
    modifier: Modifier = Modifier,
    title: String,
    big: String,
    sub: String,
    fraction: Float,
    onClick: () -> Unit
) {
    val palette = shellPalette
    Column(
        modifier = modifier
            .shadow(6.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(palette.card, palette.chip)))
            .border(1.5.dp, palette.gold.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Text(title, color = palette.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(big, color = palette.active, fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold)
        Text(sub, color = palette.mut, fontSize = 12.5.sp)
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.chip)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF10B981), Color(0xFFD4AF37))
                        )
                    )
            )
        }
    }
}

@Composable
private fun MenuTileView(tile: MenuTile, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = shellPalette
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(tile.iconRes),
            contentDescription = tile.label,
            modifier = Modifier.size(74.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            tile.label,
            color = palette.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )
    }
}

/** অবস্থান pill-এর ছোট নাম: গ্রাম/ইউনিয়ন/উপজেলা/জেলা যেটা আছে, নইলে সংরক্ষিত নাম। */
fun locationShortName(store: TaqwaStore): String {
    val parts = listOf(store.village, store.union, store.upazila, store.district)
        .map { it.trim() }.filter { it.isNotEmpty() }
    return parts.firstOrNull() ?: store.placeName.substringBefore(" (").trim()
        .ifEmpty { "ঢাকা" }
}

private fun remainingText(mins: Int): String = when {
    mins <= 0 -> "এখনই শেষ হচ্ছে"
    mins < 60 -> "${bnNum(mins)} মিনিট বাকি"
    else -> "${bnNum(mins / 60)} ঘণ্টা ${bnNum(mins % 60)} মিনিট বাকি"
}
