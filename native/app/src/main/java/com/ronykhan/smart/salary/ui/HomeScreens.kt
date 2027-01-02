package com.ronykhan.smart.salary.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ronykhan.smart.salary.R
import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.Profile
import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.util.SplashAudio
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.min

/*
 * হোম ও শুরু (splash) — মূল অ্যাপের index.html homeView() ও splash হুবহু:
 * লেখা, ক্রম, রঙ, টাইল, হিসাব (earned/otH/wageSum/otSum/tnSum/worked/left)
 * এবং bn()/tk() বাংলা সংখ্যা। Route নাম বিদ্যমানগুলোর সঙ্গে সামঞ্জস্যপূর্ণ:
 * input, hub (বেতন ব্যবস্থাপনা), leave, report, backup, settings, admin,
 * guide, taqwa, profile, calculator (বেতন হিসাব), payslip।
 */

/* ================= Splash / পরিচিতি স্ক্রিন =================
 * বর্তমান মূল ওয়েব (index.html ss-emerald-halo-final-controller) হুবহু:
 * ক্রম ছবি → বিসমিল্লাহ (ln2) → সালাম (ln1) → tagline (ln3) →
 * সম্পাদক ক্রেডিট; প্রবেশ বাটন নেই (enterButton.remove()), পুরো
 * স্ক্রিনে ট্যাপ = প্রবেশ, অডিও শেষ/fallback-এ auto প্রবেশ।
 * আকার clamp: ছবি clamp(108px,19vh,158px) সর্বোচ্চ 34vw; উচ্চতা
 * ≤650-এ clamp(82px,15vh,116px), ≤500-এ 62px; লেখাও একই ধাপে ছোট।
 * ছোট উচ্চতা/বড় ফন্টে কাটা না পড়তে scroll-ও আছে। সংস্করণ
 * নিচের ডান কোণে chip (মূল #splashVersion), "ভার্সন X"। */
@Composable
fun SplashScreen(onEnter: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf(false) }
    val enterOnce = {
        if (!entered) {
            entered = true
            onEnter()
        }
    }
    LaunchedEffect(Unit) { shown = true }
    // মূল অ্যাপের splash অডিও শেষ হলেই স্বয়ংক্রিয়ভাবে পরের স্ক্রিনে যায়।
    // অডিও ফাইল/প্লেয়ার অনুপলব্ধ হলে ৬ সেকেন্ড পর নিজে থেকে এগোয়।
    val player = remember { SplashAudio.play(context, enterOnce) }
    LaunchedEffect(player) {
        if (player == null) {
            delay(6_000)
            enterOnce()
        }
    }
    DisposableEffect(Unit) { onDispose { SplashAudio.stop(player) } }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(900), label = "splashFade"
    )
    val version = remember {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().homeRadialBackground().alpha(alpha)
            // মূলের মতো পুরো স্ক্রিনে ট্যাপ করলেই প্রবেশ (বাটন নেই)
            .clickable { enterOnce() }
            .semantics { contentDescription = "প্রবেশ করতে স্ক্রিনে ট্যাপ করুন" }
    ) {
        val h = maxHeight
        val w = maxWidth
        // মূল clamp ধাপ: ≤500 / ≤650 / স্বাভাবিক
        val portrait = ParityUiLogic.splashPortraitDp(h.value, w.value).dp
        val ln2Size = when {
            h <= 500.dp -> 15.sp
            h <= 650.dp -> (w.value * 0.06f).coerceIn(23f, 32f).sp
            else -> (w.value * 0.072f).coerceIn(27f, 39f).sp
        }
        val ln1Size = when {
            h <= 500.dp -> 11.sp
            h <= 650.dp -> (w.value * 0.04f).coerceIn(14f, 19f).sp
            else -> (w.value * 0.048f).coerceIn(17f, 24f).sp
        }
        val ln3Size = when {
            h <= 500.dp -> 12.sp
            h <= 650.dp -> (w.value * 0.048f).coerceIn(18f, 25f).sp
            else -> (w.value * 0.058f).coerceIn(22f, 31f).sp
        }
        val ownerSize = when {
            h <= 500.dp -> 14.sp
            h <= 650.dp -> (w.value * 0.054f).coerceIn(21f, 28f).sp
            else -> (w.value * 0.062f).coerceIn(24f, 33f).sp
        }
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = h)
                .padding(horizontal = 18.dp, vertical = 18.dp)
                .padding(bottom = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                (h * 0.0155f).coerceIn(7.dp, 15.dp), Alignment.CenterVertically)
        ) {
            // ১. মূল পরিচিতি ছবি (index.html splash-portrait, গোল)
            Image(
                painter = painterResource(R.drawable.splash_portrait),
                contentDescription = "মূল পরিচিতি ছবি",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(portrait).clip(CircleShape)
                    .border(2.dp, Color(0xFF78D6A0), CircleShape)
            )
            // ২. বিসমিল্লাহ (ln2)
            Text(
                "বিসমিল্লাহির রাহমানির রাহিম",
                color = Color(0xFFB9F2CE), fontFamily = SerifBn,
                fontWeight = FontWeight.ExtraBold,
                fontSize = ln2Size, lineHeight = ln2Size * 1.5f,
                textAlign = TextAlign.Center
            )
            // ৩. সালাম (ln1)
            Text(
                "আসসালামু আলাইকুম ওয়ারাহমাতুল্লাহি ওয়াবারাকাতুহু",
                color = Color(0xFFF0FFF4), fontFamily = SerifBn,
                fontWeight = FontWeight.ExtraBold,
                fontSize = ln1Size, lineHeight = ln1Size * 1.5f,
                textAlign = TextAlign.Center
            )
            // ৪. tagline (ln3)
            Text(
                "আপনার বেতনের হিসাব, সহজে ও নিরাপদে",
                color = Color(0xFFE4F8EA), fontFamily = SerifBn,
                fontWeight = FontWeight.Bold,
                fontSize = ln3Size, lineHeight = ln3Size * 1.5f,
                textAlign = TextAlign.Center
            )
            // ৫. সম্পাদক ক্রেডিট (ownerCredit)
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("সম্পাদক", color = Color(0xFFB9D9C2),
                    fontSize = if (h <= 500.dp) 11.sp else 17.sp)
                Text(
                    "আব্দুর রহিম খান (রনি)",
                    color = Color(0xFFF0DBA8), fontFamily = SerifBn,
                    fontWeight = FontWeight.Bold,
                    fontSize = ownerSize, lineHeight = ownerSize * 1.4f,
                    textAlign = TextAlign.Center
                )
            }
        }
        if (version.isNotEmpty()) {
            Text(
                "ভার্সন $version",
                color = Color(0xFFD9EDDF), fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0B1A13).copy(alpha = 0.93f))
                    .border(1.dp, Color(0xFF64A47B).copy(alpha = 0.53f),
                        RoundedCornerShape(24.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .semantics { contentDescription = "অ্যাপের সংস্করণ $version" }
            )
        }
    }
}

/* ================= হোম ================= */

private data class HomeTile(val title: String, val route: String)

// মূল ৮ টাইল হুবহু ক্রমে (homeView-এর home-menu-grid)। আইকন মূল ওয়েব
// অ্যাপের outline SVG হুবহু (index.html home-menu-tile, stroke 1.7,
// round cap/join, 27px) — Native-এ বদলে দেওয়া Material filled আইকন
// রনির সংশোধনে (2027-01-02) সরিয়ে মূল আইকন ফিরিয়ে দেওয়া হলো।
private val HOME_TILES = listOf(
    HomeTile("দৈনিক ইনপুট", "input"),
    HomeTile("বেতন ব্যবস্থাপনা", "hub"),
    HomeTile("ছুটির হিসাব", "leave"),
    HomeTile("রিপোর্ট", "report"),
    HomeTile("ব্যাকআপ", "backup"),
    HomeTile("সেটিংস", "settings"),
    HomeTile("অ্যাডমিন প্যানেল", "admin"),
    HomeTile("অ্যাপ ব্যবহার নির্দেশিকা", "guide")
)

/** মূল SVG path (viewBox 24) হুবহু আঁকা হোম মেনু আইকন। */
@Composable
private fun OriginalHomeIcon(route: String) {
    Canvas(Modifier.size(27.dp)) {
        val scale = size.minDimension / 24f
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            val stroke = Stroke(width = 1.7f, cap = StrokeCap.Round,
                join = StrokeJoin.Round)
            fun path(block: Path.() -> Unit) {
                drawPath(Path().apply(block), TileIconGreen, style = stroke)
            }
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(TileIconGreen, Offset(x1, y1), Offset(x2, y2),
                    strokeWidth = 1.7f, cap = StrokeCap.Round)
            fun rrect(x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(TileIconGreen, Offset(x, y), Size(w, h),
                    CornerRadius(2f, 2f), style = stroke)
            when (route) {
                "input" -> { // rect 4,5,16,15 + M8 3v4m8-4v4M4 10h16m-11 4h3
                    rrect(4f, 5f, 16f, 15f)
                    line(8f, 3f, 8f, 7f); line(16f, 3f, 16f, 7f)
                    line(4f, 10f, 20f, 10f); line(9f, 14f, 12f, 14f)
                }
                "hub" -> { // rect 3,6,18,13 + M3 10h18m-13 5h4
                    rrect(3f, 6f, 18f, 13f)
                    line(3f, 10f, 21f, 10f); line(8f, 15f, 12f, 15f)
                }
                "leave" -> { // rect 4,5,16,15 + ক্যালেন্ডার + টিক চিহ্ন
                    rrect(4f, 5f, 16f, 15f)
                    line(8f, 3f, 8f, 7f); line(16f, 3f, 16f, 7f)
                    line(4f, 10f, 20f, 10f)
                    path { moveTo(19f, 15f); lineTo(21f, 17f); lineTo(24f, 14f) }
                }
                "report" -> { // M4 20V5m0 15h17M8 16v-4m5 4V8m5 8V4
                    line(4f, 20f, 4f, 5f); line(4f, 20f, 21f, 20f)
                    line(8f, 16f, 8f, 12f); line(13f, 16f, 13f, 8f)
                    line(18f, 16f, 18f, 4f)
                }
                "backup" -> { // মেঘ + নিচের তীর (মূল cloud path)
                    path {
                        moveTo(4f, 16.5f)
                        cubicTo(2.4f, 13f, 3f, 9.4f, 5.5f, 8f)
                        cubicTo(8f, 3.6f, 16f, 4.4f, 18.1f, 9.2f)
                        cubicTo(20.6f, 11f, 20.8f, 14.4f, 19f, 16.5f)
                        lineTo(14f, 16.5f)
                    }
                    line(12f, 9.5f, 12f, 20.5f)
                    path { moveTo(8f, 16.5f); lineTo(12f, 20.5f); lineTo(16f, 16.5f) }
                }
                "settings" -> { // গিয়ার বহুভুজ + মাঝের বৃত্ত r3
                    val pts = listOf(
                        12f to 3f, 13.5f to 4f, 15.5f to 3.9f, 16.5f to 5.7f,
                        18.3f to 6.5f, 18.4f to 8.5f, 19.6f to 10f, 18.9f to 11.8f,
                        19.6f to 13.6f, 18.4f to 15.1f, 18.3f to 17.1f,
                        16.5f to 17.9f, 15.5f to 19.7f, 13.5f to 19.6f,
                        12f to 21f, 10.5f to 20f, 8.5f to 20.1f, 7.5f to 18.3f,
                        5.7f to 17.5f, 5.6f to 15.5f, 4.4f to 14f, 5.1f to 12.2f,
                        4.4f to 10.4f, 5.6f to 8.9f, 5.7f to 6.9f, 7.5f to 6.1f,
                        8.5f to 4.3f, 10.5f to 4.4f)
                    path {
                        moveTo(pts[0].first, pts[0].second)
                        pts.drop(1).forEach { lineTo(it.first, it.second) }
                        close()
                    }
                    drawCircle(TileIconGreen, radius = 3f,
                        center = Offset(12f, 12f), style = stroke)
                }
                "admin" -> { // ঢাল + টিক (M12 3 20 6v5c0 5-3.5 8-8 10…)
                    path {
                        moveTo(12f, 3f); lineTo(20f, 6f); lineTo(20f, 11f)
                        cubicTo(20f, 16f, 16.5f, 19f, 12f, 21f)
                        cubicTo(7.5f, 19f, 4f, 16f, 4f, 11f)
                        lineTo(4f, 6f); close()
                    }
                    path { moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15f, 10f) }
                }
                else -> { // guide: বই (M5 4.5A3.5…H20v16H8.5…V4.5Z) + লাইন
                    path {
                        moveTo(5f, 4.5f)
                        quadraticBezierTo(5f, 4f, 8.5f, 4f)
                        lineTo(20f, 4f); lineTo(20f, 20f); lineTo(8.5f, 20f)
                        quadraticBezierTo(5f, 20f, 5f, 21f)
                        close()
                    }
                    line(5f, 5f, 5f, 21f)
                    line(9f, 9f, 16f, 9f); line(9f, 13f, 16f, 13f)
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    profile: Profile,
    records: List<DailyRecord>,
    monthlyTotal: Double,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val ym = YearMonth.now()
    val dim = ym.lengthOfMonth()
    val td = today.dayOfMonth

    // মূল homeView-এর হিসাব হুবহু: সংরক্ষিত কাঠামো + ssMonthMoney/ssForecast
    val store = remember { SalaryStore(context) }
    val salaryStructure = remember(monthlyTotal) { store.structureOrDefault(monthlyTotal) }
    val holidays = remember { store.loadHolidays() }
    val monthRecord = remember {
        store.loadMonthly().firstOrNull { it.y == ym.year && it.m == ym.monthValue }
    }
    val sal = salaryStructure.total
    val perDay = salaryStructure.perDay
    val rate = salaryStructure.otRate
    val calcs = records.map { r ->
        val day = r.date.takeLast(2).toIntOrNull() ?: 0
        day to SalaryLogic.dayResult(r, salaryStructure)
    }
    val moneyUptoToday = SalaryLogic.monthMoney(
        records, ym, salaryStructure, monthRecord,
        holidays.first, holidays.second, uptoDay = td)
    val forecast = SalaryLogic.forecast(
        records, ym, salaryStructure, monthRecord, holidays.first, holidays.second)
    // সম্পূর্ণ মাসে reconciled net, নইলে আজ পর্যন্ত অর্জিত (homeView override)
    val earned = if (forecast.isComplete)
        SalaryLogic.monthMoney(records, ym, salaryStructure, monthRecord,
            holidays.first, holidays.second).net
    else moneyUptoToday.net
    val otH = records.sumOf {
        com.ronykhan.smart.salary.salary.SalaryCalculator
            .effectiveOtHours(it.status, it.overtimeHours) }
    val wageSum = calcs.sumOf { it.second.wage }
    val otSum = calcs.sumOf { it.second.ot }
    val tnSum = calcs.sumOf { it.second.tiffin + it.second.night }
    val worked = SalaryLogic.dutySummary(records, salaryStructure).workDays
    val left = dim - td
    val byDay = calcs.toMap()
    val dailyVals = (1..dim).map { byDay[it]?.total ?: 0.0 }

    // প্রোফাইল ছবি: মূল setPhoto() হুবহু — 160px-এ ছোট করে JPEG সংরক্ষণ
    val photoFile = remember { File(context.filesDir, "profile_photo.jpg") }
    var photo by remember {
        mutableStateOf(
            if (photoFile.exists()) BitmapFactory.decodeFile(photoFile.absolutePath) else null
        )
    }
    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: return@runCatching
                val scale = 160f / max(bmp.width, bmp.height)
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(
                    bmp, max(1, (bmp.width * scale).toInt()),
                    max(1, (bmp.height * scale).toInt()), true
                ) else bmp
                FileOutputStream(photoFile).use {
                    scaled.compress(Bitmap.CompressFormat.JPEG, 80, it)
                }
                photo = scaled
            }
        }
    }

    // live summary অবস্থা LazyColumn-এর বাইরে (scroll-এ item সরে গেলেও থাকে)
    var salaryHidden by remember { mutableStateOf(false) }
    val enteredDays = records.map { it.date }.distinct().size
    val dutyProgress = if (dim > 0)
        minOf(100, Math.round(enteredDays * 100.0 / dim).toInt()) else 0
    val workingDays = SalaryLogic.workCalendar(
        records, ym, holidays.first, holidays.second).workingDays
    val remainingDays = maxOf(0, dim - enteredDays)
    val otTotal = records.sumOf { it.overtimeHours }

    // LazyColumn: সব কার্ড একসঙ্গে compose নয় (ছোট ফোনে গতি, audit 7.3);
    // টাইল কলাম WindowSizeClass অনুযায়ী (audit 7.2)।
    BoxWithConstraints(Modifier.fillMaxSize().appBackground()) {
    val tileColumns = adaptiveGridColumns(maxWidth, maxHeight)
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      item {
        /* ১. পরিচিতি কার্ড — পুরো কার্ডে চাপ দিলে প্রোফাইল */
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF14281C), Color(0xFF10271A), Color(0xFF0D1912))
                    )
                )
                .border(1.dp, Color(0xFF6EE7A0).copy(alpha = 0.48f), RoundedCornerShape(24.dp))
                .clickable { onNavigate("profile") }
                .semantics { contentDescription = "প্রোফাইল খুলুন" }
                .padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Text(
                "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                color = ArabicGreen, fontFamily = SerifBn, fontWeight = FontWeight.Bold,
                fontSize = 21.sp, lineHeight = 36.sp, textAlign = TextAlign.Center
            )
            Text(
                "বিসমিল্লাহির রাহমানির রাহিম",
                color = BismillahGreen, fontFamily = SerifBn, fontWeight = FontWeight.Bold,
                fontSize = 17.sp, lineHeight = 28.sp, textAlign = TextAlign.Center
            )
            Box(
                Modifier.fillMaxWidth(0.82f).height(1.dp).background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFF6EE7A0).copy(alpha = 0.62f),
                            Color.Transparent
                        )
                    )
                )
            )
            Text(
                "আসসালামুআলাইকুম ওয়ারাহমাতুল্লাহি ওয়াবারাকাতুহ",
                color = SalamGreen, fontFamily = SerifBn, fontWeight = FontWeight.Bold,
                fontSize = 19.sp, lineHeight = 34.sp, textAlign = TextAlign.Center
            )
            // গোল প্রোফাইল ছবি ৯২px, সোনালি/সবুজ বলয়
            Box(
                Modifier.size(100.dp).clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF96EEBB), Color(0xFF2C804F)))
                    )
                    .border(2.dp, Color(0xFF5CD990), CircleShape)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = photo
                if (bmp != null) {
                    Image(
                        bmp.asImageBitmap(), contentDescription = "প্রোফাইল ছবি",
                        Modifier.size(92.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    val letter = profile.ename.firstOrNull()?.uppercase()
                        ?: profile.name.firstOrNull()?.toString() ?: "স"
                    Text(
                        letter, color = Color(0xFF081E11),
                        fontSize = 32.sp, fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Text(
                profile.name.ifBlank { "আপনার নাম" },
                style = TextStyle(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFCBF6DD), NameGreenMid, Color(0xFFC6F6DA))
                    ),
                    fontFamily = SerifBn, fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp, lineHeight = 42.sp, textAlign = TextAlign.Center
                )
            )
            Text(
                "${profile.desig.ifBlank { "পদবি" }} · ID ${profile.employeeCode.ifBlank { "—" }}",
                color = Color(0xFF8BC8A4), fontSize = 13.sp
            )
            Text(
                "প্রোফাইল ও ব্যক্তিগত তথ্য দেখতে স্পর্শ করুন →",
                color = Color(0xFF6EB58C), fontSize = 12.sp
            )
            // আমার চাকরির বয়স: দিন / মাস / বছর বাক্স (মূল tenureBoxesHTML ক্রম)
            val tenure = jobTenureParts(profile.doj, today)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("আমার চাকরির বয়স", color = Color(0xFFA5F0C1),
                    fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(tenure.first to "দিন", tenure.second to "মাস",
                        tenure.third to "বছর").forEach { (value, label) ->
                        Column(Modifier.weight(1f)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Brush.linearGradient(listOf(
                                Color(0xFF6EE7A0).copy(alpha = 0.13f),
                                Color.White.copy(alpha = 0.025f))))
                            .border(1.dp, Color(0xFF6EE7A0).copy(alpha = 0.30f),
                                RoundedCornerShape(15.dp))
                            .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(bn(value), color = Color(0xFFA7F3C4),
                                fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            Text(label, color = TextMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

      }
      item {
        /* ২. প্রোফাইল ছবি পরিবর্তন (ডানদিকে) */
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                "📷 প্রোফাইল ছবি পরিবর্তন",
                color = TextMuted, fontSize = 13.sp,
                modifier = Modifier.clickable { pickPhoto.launch("image/*") }
                    .semantics { contentDescription = "প্রোফাইল ছবি পরিবর্তন" }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

      }
      item {
        /* চলতি মাসের live summary (মূল home-live-summary ক্রম):
           অর্জিত + চোখে লুকানো, duty %, ৩ দিন-বাক্স, OT কার্ড */
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(
                Color(0xFF173E28), Color(0xFF102519), Color(0xFF0B1B11))))
            .border(1.dp, Color(0xFF68EF9D).copy(alpha = 0.42f),
                RoundedCornerShape(20.dp))
            .padding(17.dp)) {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("আজ পর্যন্ত মোট অর্জিত বেতন", color = Color(0xFFC8F5D8),
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (salaryHidden) "◉" else "👁",
                    color = Color(0xFFC8F5D8), fontSize = 18.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { salaryHidden = !salaryHidden }
                        .semantics {
                            contentDescription =
                                if (salaryHidden) "বেতন দেখান" else "বেতন লুকান"
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp))
            }
            Text(if (salaryHidden) "••••••" else BnFormat.tk(earned),
                color = Color(0xFFA7F3C4), fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold)
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("সম্পন্ন ডিউটির হিসাব", color = Color(0xFFA4CBB1),
                    fontSize = 11.sp)
                Text("${bn(dutyProgress)}%", color = Color(0xFFA4CBB1),
                    fontSize = 11.sp)
            }
            Spacer(Modifier.height(7.dp))
            Box(Modifier.fillMaxWidth().height(7.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Color.White.copy(alpha = 0.12f))) {
                Box(Modifier.fillMaxWidth(dutyProgress / 100f).fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(Brush.horizontalGradient(listOf(
                        Color(0xFF38C978), Color(0xFFB0F5C9)))))
            }
        }
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(dim to "মাসের মোট দিন", workingDays to "মোট কার্যদিবস",
                remainingDays to "অবশিষ্ট দিন").forEach { (value, label) ->
                Column(Modifier.weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(
                        Color(0xFF35D076).copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.025f))))
                    .border(1.dp, Color(0xFF68EF9D).copy(alpha = 0.22f),
                        RoundedCornerShape(16.dp))
                    .padding(vertical = 13.dp, horizontal = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(bn(value), color = Color(0xFFA7F3C4),
                        fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(label, color = TextMuted, fontSize = 11.sp,
                        textAlign = TextAlign.Center)
                }
            }
        }
        Row(Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(
                Color(0xFF35D076).copy(alpha = 0.11f),
                Color.White.copy(alpha = 0.025f))))
            .border(1.dp, Color(0xFF68EF9D).copy(alpha = 0.22f),
                RoundedCornerShape(16.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("এখন পর্যন্ত মোট ওভারটাইম", color = TextMuted,
                    fontSize = 12.sp)
                Text("${bn(otTotal)} ঘণ্টা", color = Color(0xFFA7F3C4),
                    fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text("⏱", fontSize = 22.sp,
                modifier = Modifier.semantics {
                    contentDescription = "ওভারটাইম" })
        }
        }
      }
      item {
        /* মাসিক সম্ভাব্য বেতন: রনির নির্দেশে শুধু বেতনের টাকাটাই,
           বিস্তারিত (ভাঙন/progress/বর্ণনা) নয় */
        HomeCard {
            Text("ইনশাআল্লাহ, চলতি মাসে সম্ভাব্য বেতন", color = TextMain,
                fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(BnFormat.tk(forecast.total), color = Mint,
                fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics {
                    contentDescription =
                        "সম্ভাব্য বেতন ${BnFormat.tk(forecast.total)}"
                })
        }
      }
      item {
        /* ৩. প্রধান মেন্যু — ৮ টাইল */
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                "প্রধান মেন্যু", color = HeadingGreen,
                fontSize = 18.sp, fontWeight = FontWeight.ExtraBold
            )
            Text("আপনার প্রয়োজনীয় বিভাগ", color = TextMuted, fontSize = 12.sp)
        }
      }
      items(HOME_TILES.chunked(tileColumns)) { rowTiles ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowTiles.forEach { tile ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 116.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF1B3526), Color(0xFF112218),
                                        Color(0xFF0D1A12)
                                    )
                                )
                            )
                            .border(
                                1.dp, Color(0xFF52AD78).copy(alpha = 0.38f),
                                RoundedCornerShape(19.dp)
                            )
                            .clickable { onNavigate(tile.route) }
                            .padding(horizontal = 9.dp, vertical = 15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
                                .background(Color(0xFF5DE596).copy(alpha = 0.16f))
                                .border(
                                    1.dp, Color(0xFF5DE596).copy(alpha = 0.42f),
                                    RoundedCornerShape(15.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            OriginalHomeIcon(tile.route)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            tile.title, color = Color(0xFFF8FBF9),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(tileColumns - rowTiles.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
      item {
        /* ৪. তাকওয়া লঞ্চ কার্ড */
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF155D40), Color(0xFF0B3829), Color(0xFF071F18))
                    )
                )
                .border(1.dp, Color(0xFFD9C477).copy(alpha = 0.65f), RoundedCornerShape(19.dp))
                .clickable { onNavigate("taqwa") }
                .semantics { contentDescription = "তাকওয়া" }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("☾", color = Color(0xFFFFE47A), fontSize = 34.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    "তাকওয়া", color = Color(0xFFFFE47A),
                    fontFamily = SerifBn, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "নামাজ, আমল, তালিম ও দৈনিক ইবাদতের হিসাব",
                    color = TextMuted, fontSize = 13.sp
                )
            }
        }

      }
      item {
        /* ৫. Admin Support (WhatsApp) */
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF100F0A), Color(0xFF251B0B), Color(0xFF090B08))
                    )
                )
                .border(1.dp, Color(0xFFA98135), RoundedCornerShape(18.dp))
                .padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("SMART SALARY SUPPORT", color = Gold, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold)
                Text(
                    "Admin Support", color = GoldLight,
                    fontSize = 19.sp, fontWeight = FontWeight.ExtraBold
                )
                Text("সরাসরি WhatsApp-এ যোগাযোগ করুন", color = TextMuted, fontSize = 13.sp)
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(GoldLight, Gold)))
                    .clickable {
                        // মূল openAdminSupport(): https://wa.me/8801705560914
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://wa.me/8801705560914")
                                )
                            )
                        }
                    }
                    .semantics {
                        contentDescription = "WhatsApp Support"
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    "WhatsApp Support ↗", color = Color(0xFF241A05),
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold
                )
            }
        }

      }
      item {
        /* দৈনিক মোট টাকা (মূল home-daily-summary, Admin-এর পরে) */
        HomeCard {
            Text("দৈনিক মোট টাকা", color = TextMain,
                fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            SalaryRow("আজ পর্যন্ত মোট আয়",
                BnFormat.tk(records.filter {
                    (it.date.takeLast(2).toIntOrNull() ?: 99) <= td
                }.sumOf { SalaryLogic.dayResult(it, salaryStructure).total }),
                TextMain)
            if (records.isEmpty())
                Text("এ মাসে এখনো কোনো ডিউটি এন্ট্রি নেই।", color = TextMuted)
            records.sortedBy { it.date }.forEach { r ->
                val d = r.date.takeLast(2).toIntOrNull() ?: 0
                SalaryRow("${bn(d)} ${BN_MONTHS[ym.monthValue - 1]}",
                    BnFormat.tk(SalaryLogic.dayResult(r, salaryStructure).total),
                    TextMain)
            }
        }

      }
      item {
        /* ১১. ফুটার — দুই লাইন */
        Column(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "© আব্দুর রহিম খান", color = TextMuted,
                fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Text(
                "SMART SALARY · PREMIUM EDITION", color = TextMuted, fontSize = 10.sp
            )
        }
      }
    }
    }
}

@Composable
private fun HomeCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Card, Color(0xFF07180E))))
            .border(1.dp, Line.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun GlanceTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Text(label, color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun SalaryRow(label: String, value: String, valueColor: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextMuted, fontSize = 14.sp)
        Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LegendRow(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("■", color = color, fontSize = 13.sp)
        Spacer(Modifier.width(6.dp))
        Text(text, color = TextMain, fontSize = 13.sp)
    }
}

/** মূল donut(): r=45, stroke-width=18, -90° থেকে শুরু। */
@Composable
private fun DonutChart(parts: List<Pair<Double, Color>>) {
    val total = parts.sumOf { it.first }.let { if (it == 0.0) 1.0 else it }
    Canvas(Modifier.size(140.dp)) {
        val stroke = 18.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        var start = -90f
        parts.forEach { (value, color) ->
            val sweep = (value / total * 360.0).toFloat()
            if (sweep > 0f) {
                drawArc(
                    color = color, startAngle = start, sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset), size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt)
                )
            }
            start += sweep
        }
    }
}

/** মূল bar(): উচ্চতা 170, গ্রেডিয়েন্ট #5be494→#78e9a7, প্রতি ৫ দিনে লেবেল। */
@Composable
private fun DailyBarChart(vals: List<Double>) {
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val mx = max(vals.maxOrNull() ?: 1.0, 1.0)
        val gap = size.width / vals.size
        val bw = min(36.dp.toPx(), gap * 0.6f)
        val chartH = size.height - 50.dp.toPx()
        val baseline = size.height - 24.dp.toPx()
        val brush = Brush.verticalGradient(
            listOf(Color(0xFF5BE494), Color(0xFF78E9A7))
        )
        val paint = Paint().apply {
            color = android.graphics.Color.parseColor("#8B8B9E")
            textSize = 9.sp.toPx()
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        vals.forEachIndexed { i, v ->
            val h = (v / mx * chartH).toFloat()
            val x = i * gap + (gap - bw) / 2
            if (h > 0f) {
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x, baseline - h),
                    size = Size(bw, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
            val day = i + 1
            if (day % 5 == 1) {
                drawContext.canvas.nativeCanvas.drawText(
                    bn(day), x + bw / 2, size.height - 8.dp.toPx(), paint
                )
            }
        }
    }
}
