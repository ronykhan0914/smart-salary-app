package com.ronykhan.smart.salary.ui

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.smart.salary.data.AppDatabase
import com.ronykhan.smart.salary.data.PrayerOptions
import com.ronykhan.smart.salary.data.PrayerRecord
import com.ronykhan.smart.salary.data.QadaRecord
import com.ronykhan.smart.salary.taqwa.Hijri
import com.ronykhan.smart.salary.taqwa.PrayerTimings
import com.ronykhan.smart.salary.taqwa.PrayerTimes
import com.ronykhan.smart.salary.taqwa.TaqwaCalendar
import com.ronykhan.smart.salary.taqwa.TaqwaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import androidx.core.content.FileProvider
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * তাকওয়া অংশ — মূল namaz-module.js হুবহু (লেখা, ক্রম, রঙ, নিয়ম)।
 * রঙ: গাঢ় সবুজ প্যানেল #102c20/#173d2b, টাইল গ্রেডিয়েন্ট
 * #155d40 → #0b3829 → #071f18, সোনালি #ffe47a/#ffd700, border #d9c477।
 * সংখ্যা সর্বত্র বাংলা অঙ্কে। নামাজের সময়ের যাচাইকৃত হিসাব (PrayerTimes) অপরিবর্তিত।
 */
internal val TGold = Color(0xFFFFE47A)
internal val TGoldDeep = Color(0xFFFFD700)
internal val TGoldSoft = Color(0xFFE8D38C)
internal val TBorder = Color(0xFFD9C477)
internal val TPanel = Color(0xFF102C20)
internal val TPanel2 = Color(0xFF173D2B)
internal val TBg = Color(0xFF071F18)
internal val TText = Color(0xFFF7FFF9)
internal val TMuted = Color(0xFFB7D5C1)

internal fun bn(v: Any): String = TaqwaCalendar.bn(v)

internal fun toast(context: Context, msg: String) =
    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

/** সাব-পেজের হেডার মূল header() হুবহু: ‹ পিছনে + TAQWA · DAILY WORSHIP + শিরোনাম। */
@Composable
internal fun TaqwaShell(title: String, onBack: () -> Unit,
                        content: LazyListScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B3829), TBg)))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onBack, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = TPanel, contentColor = Color(0xFFFFE28A)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD8B95D))) {
                Text("‹ পিছনে", fontWeight = FontWeight.Bold)
            }
            Column {
                Text("TAQWA · DAILY WORSHIP", color = TGoldSoft, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold)
                Text(title, color = TGold, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content)
    }
}

@Composable
internal fun GoldCard(modifier: Modifier = Modifier,
                      content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = TPanel),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth().border(1.dp, TBorder.copy(alpha = 0.55f),
            RoundedCornerShape(18.dp))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content)
    }
}

@Composable
internal fun GoldButton(text: String, modifier: Modifier = Modifier,
                        onClick: () -> Unit) {
    Button(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5DF98),
            contentColor = Color(0xFF1B2D22))) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun GoldOutlineButton(text: String, modifier: Modifier = Modifier,
                               onClick: () -> Unit) {
    OutlinedButton(onClick, modifier, shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color(0xFFF2D77C), contentColor = Color(0xFF182B20)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD1AD52))) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
internal fun ProgressRing(percent: Int, centerTop: String, centerBottom: String,
                          sizeDp: Int = 92) {
    Box(Modifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10f
            drawArc(color = Color(0xFF245B39), startAngle = -90f, sweepAngle = 360f,
                useCenter = false, topLeft = Offset(stroke, stroke),
                size = Size(size.width - stroke * 2, size.height - stroke * 2),
                style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color = TGoldDeep, startAngle = -90f,
                sweepAngle = 360f * percent.coerceIn(0, 100) / 100f,
                useCenter = false, topLeft = Offset(stroke, stroke),
                size = Size(size.width - stroke * 2, size.height - stroke * 2),
                style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTop, color = TText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(centerBottom, color = TGoldSoft, fontSize = 10.sp)
        }
    }
}

/** প্রতি সেকেন্ডে হালনাগাদ হওয়া বর্তমান সময় (Asia/Dhaka) — লাইভ কাউন্টডাউনের জন্য। */
@Composable
internal fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(TaqwaCalendar.now()) }
    LaunchedEffect(Unit) {
        while (true) { delay(1000); now = TaqwaCalendar.now() }
    }
    return now
}

internal fun countdownText(seconds: Long): String {
    val n = maxOf(0L, seconds)
    return "${bn("%02d".format(n / 3600))}:${bn("%02d".format(n % 3600 / 60))}:" +
        bn("%02d".format(n % 60))
}

/** মূল reportCounts() হুবহু গণনা। */
internal data class ReportCounts(
    val fard: Int = 0, val sunnah: Int = 0, val nafl: Int = 0, val jamaat: Int = 0,
    val mosqueJ: Int = 0, val mosqueA: Int = 0, val homeJ: Int = 0, val homeA: Int = 0,
    val otherJ: Int = 0, val otherA: Int = 0,
    val details: List<Pair<LocalDate, PrayerRecord>> = emptyList()
)

internal fun reportCounts(records: List<PrayerRecord>, from: LocalDate, to: LocalDate,
                          locationFilter: String = "all"): ReportCounts {
    val byDate = records.groupBy { it.date }
    var fard = 0; var sunnah = 0; var nafl = 0; var jamaat = 0
    var mosqueJ = 0; var mosqueA = 0; var homeJ = 0; var homeA = 0
    var otherJ = 0; var otherA = 0
    val details = mutableListOf<Pair<LocalDate, PrayerRecord>>()
    byDate.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        .filter { !it.isBefore(from) && !it.isAfter(to) }.sorted()
        .forEach { date ->
            val dayRecs = byDate[date.toString()].orEmpty()
            PrayerTimes.PRAYERS.forEach { (id, _) ->
                val x = dayRecs.firstOrNull { it.prayerId == id }
                    ?: PrayerRecord(date.toString(), id)
                val filtered = locationFilter != "all" &&
                    (if (locationFilter == "none") x.location.isNotBlank()
                     else x.location != locationFilter)
                if (!filtered) {
                    if (x.fard) fard++
                    if (x.sunnah) sunnah++
                    if (x.nafl) nafl++
                    if (x.fard && x.method == "jamaat") jamaat++
                    if (x.fard && x.location == "mosque" && x.method == "jamaat") mosqueJ++
                    if (x.fard && x.location == "mosque" && x.method == "alone") mosqueA++
                    if (x.fard && x.location == "home" && x.method == "jamaat") homeJ++
                    if (x.fard && x.location == "home" && x.method == "alone") homeA++
                    if (x.fard && x.location == "other" && x.method == "jamaat") otherJ++
                    if (x.fard && x.location == "other" && x.method == "alone") otherA++
                    details.add(date to x)
                }
            }
        }
    return ReportCounts(fard, sunnah, nafl, jamaat, mosqueJ, mosqueA,
        homeJ, homeA, otherJ, otherA, details)
}

@Composable
internal fun SummaryTiles(c: ReportCounts) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("ফরজ আদায়" to c.fard, "সুন্নত" to c.sunnah,
            "নফল" to c.nafl, "জামাতে" to c.jamaat).forEach { (label, v) ->
            Card(colors = CardDefaults.cardColors(containerColor = TPanel2),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
                    .border(1.dp, TBorder.copy(alpha = 0.5f), RoundedCornerShape(14.dp))) {
                Column(Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(bn(v), color = TGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(label, color = TMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
internal fun SixGrid(c: ReportCounts) {
    val rows = listOf(
        "মসজিদ · জামাতে" to c.mosqueJ, "মসজিদ · একা" to c.mosqueA,
        "বাড়ি · জামাতে" to c.homeJ, "বাড়ি · একা" to c.homeA,
        "অন্য স্থান · জামাতে" to c.otherJ, "অন্য স্থান · একা" to c.otherA
    ).chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, v) ->
                    Card(colors = CardDefaults.cardColors(containerColor = TPanel2),
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                        Row(Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = TText, fontSize = 13.sp)
                            Text(bn(v), color = TGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** তারিখ বাছাই (মূল date input-এর Native রূপ)। */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatePickButton(label: String, date: LocalDate, maxToday: Boolean = false,
                            onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, color = TGoldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        OutlinedButton({ open = true }, Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFFF7F1DF), contentColor = Color(0xFF183326))) {
            Text(TaqwaCalendar.fmtDate(date), fontWeight = FontWeight.Bold)
        }
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC)
                .toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val picked = Instant.ofEpochMilli(ms)
                            .atZone(ZoneOffset.UTC).toLocalDate()
                        if (!maxToday || !picked.isAfter(TaqwaCalendar.today())) onPick(picked)
                    }
                    open = false
                }) { Text("ঠিক আছে") }
            },
            dismissButton = { TextButton({ open = false }) { Text("বাতিল") } }) {
            DatePicker(state)
        }
    }
}

/** ড্রপডাউন (মূল select-এর Native রূপ): লেবেল + বর্তমান মানের বাটন + মেনু। */
@Composable
internal fun <T> DropDown(label: String, options: List<Pair<T, String>>, selected: T,
                          onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, color = TGoldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton({ open = true }, Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = TPanel2, contentColor = TText),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, TBorder.copy(alpha = 0.6f))) {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(options.firstOrNull { it.first == selected }?.second ?: "নির্বাচন করুন")
                    Text("▾", color = TGold)
                }
            }
            DropdownMenu(open, { open = false }) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(text = { Text(text) },
                        onClick = { open = false; onSelect(value) })
                }
            }
        }
    }
}

/** ছাপার জন্য টেক্সট PDF — লম্বা লাইন কেটে না ফেলে মোড়ানো (wrap) হয়। */
internal fun printText(context: Context, title: String, body: String) {
    val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    pm.print(title, object : PrintDocumentAdapter() {
        private var doc: PdfDocument? = null
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes,
                              signal: CancellationSignal?,
                              callback: LayoutResultCallback, extras: Bundle?) {
            val paint = Paint().apply { textSize = 11f }
            val titlePaint = Paint().apply { textSize = 16f; isFakeBoldText = true }
            val maxW = 515f
            val wrapped = mutableListOf<String>()
            body.lines().forEach { line ->
                var rest = line
                if (rest.isEmpty()) wrapped.add("")
                while (rest.isNotEmpty()) {
                    val n = paint.breakText(rest, true, maxW, null)
                    if (n <= 0) break
                    wrapped.add(rest.substring(0, n)); rest = rest.substring(n)
                }
            }
            val perPage = 45
            val pages = maxOf(1, (wrapped.size + perPage - 1) / perPage)
            doc = PdfDocument()
            for (p in 0 until pages) {
                val page = doc!!.startPage(
                    PdfDocument.PageInfo.Builder(595, 842, p + 1).create())
                val canvas = page.canvas
                var y = 48f
                if (p == 0) { canvas.drawText(title, 40f, y, titlePaint); y += 28f }
                wrapped.drop(p * perPage).take(perPage).forEach { line ->
                    canvas.drawText(line, 40f, y, paint); y += 16f
                }
                canvas.drawText("পৃষ্ঠা ${p + 1} / $pages", 40f, 812f, paint)
                doc!!.finishPage(page)
            }
            callback.onLayoutFinished(
                PrintDocumentInfo.Builder("$title.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pages).build(), true)
        }
        override fun onWrite(pages: Array<out PageRange>,
                             destination: ParcelFileDescriptor,
                             signal: CancellationSignal?,
                             callback: WriteResultCallback) {
            try {
                FileOutputStream(destination.fileDescriptor).use { doc?.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally { doc?.close() }
        }
    }, null)
}

/** সাজানো টেবিল PDF/প্রিন্ট — মূল printReport-এর HTML টেবিলের Native রূপ:
 *  শিরোনাম, সারাংশ, রঙিন header সারি, পর্যায়ক্রমিক সারি, পৃষ্ঠা নম্বর। */
internal fun printReportTable(context: Context, title: String, subtitle: String,
                              summary: String, headers: List<String>,
                              rows: List<List<String>>) {
    val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    pm.print(title, object : PrintDocumentAdapter() {
        private var doc: PdfDocument? = null
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes,
                              signal: CancellationSignal?,
                              callback: LayoutResultCallback, extras: Bundle?) {
            val widths = listOf(96f, 64f, 54f, 54f, 54f, 88f, 113f)
            val rowH = 20f; val top = 150f; val bottom = 790f
            val perPage = maxOf(1, ((bottom - top) / rowH).toInt())
            val pages = maxOf(1, (rows.size + perPage - 1) / perPage)
            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true
                color = 0xFF0B3D24.toInt() }
            val subPaint = Paint().apply { textSize = 12f; color = 0xFF333333.toInt() }
            val headPaint = Paint().apply { textSize = 10.5f; isFakeBoldText = true
                color = 0xFFFFFFFF.toInt() }
            val cellPaint = Paint().apply { textSize = 10.5f; color = 0xFF111111.toInt() }
            val headBg = Paint().apply { color = 0xFF0E6B3A.toInt() }
            val altBg = Paint().apply { color = 0xFFEAF5EE.toInt() }
            val linePaint = Paint().apply { color = 0xFFB9D2C2.toInt(); strokeWidth = 0.7f }
            doc = PdfDocument()
            for (p in 0 until pages) {
                val page = doc!!.startPage(
                    PdfDocument.PageInfo.Builder(595, 842, p + 1).create())
                val c = page.canvas
                c.drawText("Smart Salary — $title", 36f, 52f, titlePaint)
                c.drawText(subtitle, 36f, 74f, subPaint)
                c.drawText(summary, 36f, 94f, subPaint)
                var y = top - rowH
                c.drawRect(36f, y, 559f, y + rowH, headBg)
                var x = 36f
                headers.forEachIndexed { i, h ->
                    c.drawText(h, x + 4f, y + 14f, headPaint); x += widths[i]
                }
                y += rowH
                rows.drop(p * perPage).take(perPage).forEachIndexed { ri, row ->
                    if (ri % 2 == 1) c.drawRect(36f, y, 559f, y + rowH, altBg)
                    x = 36f
                    row.forEachIndexed { i, v ->
                        var t = v
                        while (t.isNotEmpty() &&
                            cellPaint.measureText(t) > widths[i] - 8f) t = t.dropLast(1)
                        c.drawText(t, x + 4f, y + 14f, cellPaint); x += widths[i]
                    }
                    c.drawLine(36f, y + rowH, 559f, y + rowH, linePaint)
                    y += rowH
                }
                if (rows.isEmpty())
                    c.drawText("এই সময়সীমায় কোনো হিসাব নেই", 36f, y + 16f, subPaint)
                c.drawText("© আব্দুর রহিম খান · পৃষ্ঠা ${p + 1} / $pages",
                    36f, 812f, subPaint)
                doc!!.finishPage(page)
            }
            callback.onLayoutFinished(
                PrintDocumentInfo.Builder("$title.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pages).build(), true)
        }
        override fun onWrite(pages: Array<out PageRange>,
                             destination: ParcelFileDescriptor,
                             signal: CancellationSignal?,
                             callback: WriteResultCallback) {
            try {
                FileOutputStream(destination.fileDescriptor).use { doc?.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally { doc?.close() }
        }
    }, null)
}

internal fun shareText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

/** আসল .csv ফাইল তৈরি করে share — মূল exportCsv Blob download-এর Native
 *  রূপ (BOMসহ, text/csv, FileProvider)। ব্যর্থ হলে text share fallback। */
internal fun shareCsvFile(context: Context, fileName: String, csv: String) {
    try {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(csv, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, fileName))
    } catch (e: Exception) {
        shareText(context, fileName, csv)
    }
}

/** প্রতিদিনের কুরআন আর্কাইভ আনা (মূল nmLoadQuranArchive: /api/daily/quran/archive/45)। */
internal suspend fun fetchQuranArchive(store: TaqwaStore): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val conn = URL("https://smart-salary-app.onrender.com/api/daily/quran/archive/45")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 12000; conn.readTimeout = 12000
            if (conn.responseCode != 200) return@withContext false
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val items = JSONObject(text).optJSONArray("items") ?: return@withContext false
            val cache = store.quranCache().toMutableMap()
            for (i in 0 until items.length()) {
                val o = items.getJSONObject(i)
                val key = o.optString("content_date").take(10)
                if (key.isNotBlank()) {
                    cache[key] = TaqwaStore.QuranItem(
                        key, o.optString("arabic"), o.optString("transliteration"),
                        o.optString("translation"), o.optString("footnotes"),
                        o.optString("reference"), o.optString("source_name"),
                        o.optString("source_url"))
                }
            }
            store.saveQuranCache(cache)
            true
        } catch (e: Exception) { false }
    }

/**
 * তাকওয়া রাউটার — মূল viewHtml() হুবহু route তালিকা:
 * home, daily, prayer:<id>, qada, summary, reports, weekly/monthly/yearly,
 * calendar, location, timetable, warnings, alarm:<id>, prayer-settings,
 * prayer-calendar, prayer-qibla, prayer-nafl, mosques, goals, ramadan,
 * talim, quran, messages, settings, history।
 */
@Composable
fun TaqwaScreen(db: AppDatabase, store: TaqwaStore, onBack: () -> Unit) {
    val stack = remember { mutableStateListOf("home") }
    var selectedDate by remember { mutableStateOf(TaqwaCalendar.today()) }
    val route = stack.last()
    fun go(r: String) { if (r != route) stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onBack() }
    when {
        route == "daily" -> DailyPrayerScreen(db, store.activeAccount, selectedDate,
            { selectedDate = it }, ::go, ::back)
        route.startsWith("prayer:") -> PrayerDetailScreen(db, store.activeAccount,
            route.removePrefix("prayer:"), selectedDate, ::go, ::back)
        route == "qada" -> QadaScreen(db, store.activeAccount, ::back)
        route == "summary" -> SummaryScreen(db, store.activeAccount, selectedDate, ::go, ::back)
        route == "reports" -> ReportsScreen(::go, ::back)
        route in listOf("weekly", "monthly", "yearly") -> ReportScreen(db, store.activeAccount, route,
            selectedDate, { selectedDate = it }, ::back)
        route == "calendar" -> IslamicCalendarScreen(db, store.activeAccount, selectedDate,
            { selectedDate = it; go("daily") }, ::back)
        route == "location" -> LocationScreen(store, ::back)
        route == "timetable" -> TimetableScreen(store, ::go, ::back)
        route == "warnings" -> WarningsScreen(store, ::back)
        route.startsWith("alarm:") -> AlarmScreen(store,
            route.removePrefix("alarm:"), ::back)
        route == "prayer-settings" -> PrayerSettingsScreen(store, ::go, ::back)
        route == "prayer-calendar" -> PrayerCalendarScreen(store, ::back)
        route == "prayer-qibla" -> QiblaScreen(store, ::go, ::back)
        route == "prayer-nafl" -> NaflScreen(store, ::go, ::back)
        route == "mosques" -> MosquesScreen(store, ::back)
        route == "goals" -> GoalsScreen(db, store, selectedDate,
            { selectedDate = it }, ::go, ::back)
        route == "ramadan" -> RamadanScreen(store, selectedDate,
            { selectedDate = it }, ::back)
        route == "talim" -> TalimScreen(store, selectedDate,
            { selectedDate = it }, ::back)
        route == "quran" -> QuranScreen(store, selectedDate,
            { selectedDate = it }, ::back)
        route in listOf("messages", "settings", "history") ->
            FeaturePanelScreen(route, ::back)
        else -> TaqwaHomeScreen(db, store, selectedDate, ::go, onBack)
    }
}

/** তাকওয়া হোম — মূল mainView() হুবহু ক্রম ও লেখা। */
@Composable
private fun TaqwaHomeScreen(db: AppDatabase, store: TaqwaStore,
                            selectedDate: LocalDate,
                            go: (String) -> Unit, onBack: () -> Unit) {
    val today = TaqwaCalendar.today()
    val now = rememberNow()
    val timings = remember(store.lat, store.lon, store.method, store.school, today) {
        store.timings(today)
    }
    val tomorrow = remember(today) { store.timings(today.plusDays(1)) }
    val labels = TaqwaCalendar.labels(selectedDate)
    val records by db.prayerDao().day(selectedDate.toString(), store.activeAccount)
        .collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll(store.activeAccount).collectAsState(initial = emptyList())
    val pending = qada.count { it.status != "done" }
    val fard = records.count { it.fard }
    val jamaat = records.count { it.fard && it.method == "jamaat" }
    val percent = Math.round(fard / 5f * 100)
    var ayah by remember { mutableStateOf<TaqwaStore.QuranItem?>(null) }
    var ayahOffline by remember { mutableStateOf(false) }
    var ayahLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val online = fetchQuranArchive(store)
        val cache = store.quranCache()
        ayah = cache[today.toString()] ?: cache.keys.maxOrNull()?.let { cache[it] }
        ayahOffline = !online
        ayahLoaded = true
    }
    val menu = listOf(
        Triple("দৈনিক নামাজের হিসাব", "পাঁচ ওয়াক্তের পৃথক হিসাব", "🕌") to "daily",
        Triple("কাজা নামাজ", "বকেয়া ফরজের হিসাব", "⏰") to "qada",
        Triple("রিপোর্ট", "আদায় ও অগ্রগতির পরিসংখ্যান", "📊") to "summary",
        Triple("ইসলামিক ক্যালেন্ডার", "বাংলা ও হিজরি তারিখ", "📅") to "calendar",
        Triple("নামাজের স্থান বিশ্লেষণ", "অবস্থানভিত্তিক হিসাব", "📍") to "location",
        Triple("লক্ষ্য নির্ধারণ", "ইবাদতের লক্ষ্য", "🎯") to "goals",
        Triple("রমজান", "রমজানের পরিকল্পনা", "🌙") to "ramadan",
        Triple("নামাজের সময়সূচী", "পাঁচ ওয়াক্তের লাইভ সময়", "🕰️") to "timetable",
        Triple("মসজিদে অবস্থান", "প্রবেশ ও বাহিরের সময়", "🕌") to "mosques"
    )
    val nextPrayer = run {
        val nowMins = now.hour * 60 + now.minute
        val upcoming = PrayerTimes.PRAYERS.firstOrNull {
            PrayerTimings.minutes(timings.byId(it.first)) > nowMins
        }
        if (upcoming != null) {
            val target = today.atTime(
                PrayerTimings.minutes(timings.byId(upcoming.first)) / 60,
                PrayerTimings.minutes(timings.byId(upcoming.first)) % 60)
            Triple(upcoming.second, TaqwaCalendar.clock(timings.byId(upcoming.first)),
                java.time.Duration.between(now, target).seconds)
        } else {
            val target = today.plusDays(1).atTime(
                PrayerTimings.minutes(tomorrow.fajr) / 60,
                PrayerTimings.minutes(tomorrow.fajr) % 60)
            Triple("ফজর", TaqwaCalendar.clock(tomorrow.fajr),
                java.time.Duration.between(now, target).seconds)
        }
    }
    val ramadanParts = TaqwaCalendar.countdownParts(
        TaqwaCalendar.ramadanTarget(today), now)
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B3829), TBg)))
            .padding(14.dp)
    ) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedButton(onBack, shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = TPanel, contentColor = Color(0xFFFFE28A)),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, Color(0xFFD8B95D))) {
                    Text("‹ বেতন হিসাব", fontWeight = FontWeight.Bold)
                }
            }
            item {
                // মসজিদ অলংকরণ (মিনার-গম্বুজ-মিনার, ☾)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.Bottom) {
                    Text("▮", color = TGoldSoft, fontSize = 30.sp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("☾", color = TGold, fontSize = 22.sp)
                        Text("◠", color = TGoldSoft, fontSize = 44.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Text("▮", color = TGoldSoft, fontSize = 30.sp)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("TAQWA · DAILY WORSHIP", color = TGoldSoft, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold)
                        Text("তাকওয়া", color = TGold, fontSize = 34.sp,
                            fontWeight = FontWeight.Bold)
                        Text("আল্লাহর সন্তুষ্টিই আমাদের লক্ষ্য", color = TMuted, fontSize = 14.sp)
                    }
                    Text("☪", color = TGold, fontSize = 34.sp)
                }
            }
            item {
                GoldCard(Modifier.clickable { go("location") }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("📍 ${store.locationSummary()}", color = TText,
                            fontWeight = FontWeight.Bold)
                        Text("স্থান পরিবর্তন", color = TGoldSoft, fontSize = 12.sp)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldCard(Modifier.weight(1.25f)) {
                        Text("🗓️ আজকের তারিখ", color = TGold, fontWeight = FontWeight.Bold,
                            fontSize = 13.sp)
                        Text(labels.english, color = TText, fontSize = 12.sp)
                        Text(labels.bangla, color = TText, fontSize = 12.sp)
                        Text(labels.hijri, color = TText, fontSize = 12.sp)
                        Text(labels.season, color = TGoldSoft, fontSize = 12.sp)
                    }
                    GoldCard(Modifier.weight(1f)) {
                        Text("আজকের অগ্রগতি", color = TGoldSoft, fontSize = 11.sp)
                        ProgressRing(percent, "${bn(percent)}%", "ফরজ আদায়", 76)
                        Text("${bn(fard)}/৫", color = TText, fontWeight = FontWeight.Bold)
                    }
                    GoldCard(Modifier.weight(0.85f).clickable { go("qada") }) {
                        Text("⏰", fontSize = 20.sp)
                        Text("কাজা বাকি", color = TText, fontWeight = FontWeight.Bold,
                            fontSize = 13.sp)
                        Text(bn(pending), color = TGold, fontSize = 24.sp,
                            fontWeight = FontWeight.Bold)
                        Text("ফরজ ওয়াক্ত", color = TMuted, fontSize = 11.sp)
                    }
                }
            }
            item {
                GoldCard {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("📖 প্রতিদিনের কুরআনের আয়াত", color = TGold,
                            fontWeight = FontWeight.Bold)
                        GoldOutlineButton("আর্কাইভ ›") { go("quran") }
                    }
                    when {
                        !ayahLoaded -> Text("আজকের আয়াত লোড হচ্ছে…",
                            color = Color(0xFFE9DFC0))
                        ayah == null -> Text(
                            "এই দিনের আয়াত এখনো পাওয়া যায়নি। ইন্টারনেট সংযোগ পেলে আবার চেষ্টা করুন।",
                            color = Color(0xFFE9DFC0))
                        else -> {
                            Text(if (ayahOffline) "অফলাইনে সংরক্ষিত বাংলা অর্থ"
                                 else "আজকের আয়াতের বাংলা অর্থ",
                                color = TGoldSoft, fontSize = 12.sp)
                            Text(ayah!!.translation, color = TText, lineHeight = 24.sp)
                            Text(ayah!!.reference, color = Color(0xFFFFE08A),
                                fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
            items(menu.chunked(3)) { row ->
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (tile, route) ->
                        Card(shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            modifier = Modifier.weight(1f)
                                .background(Brush.verticalGradient(listOf(
                                    Color(0xFF155D40), Color(0xFF0B3829),
                                    Color(0xFF071F18))), RoundedCornerShape(16.dp))
                                .border(1.dp, TBorder.copy(alpha = 0.7f),
                                    RoundedCornerShape(16.dp))
                                .clickable { go(route) }) {
                            Column(Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tile.third, fontSize = 26.sp)
                                Text(tile.first, color = TText, fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp, textAlign = TextAlign.Center)
                                Text(tile.second, color = TGoldSoft, fontSize = 10.sp,
                                    textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            item {
                GoldCard {
                    Text("▤ আমার নামাজের বিস্তারিত রিপোর্ট", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("আজ" to "summary", "এই সপ্তাহ" to "weekly",
                            "এই মাস" to "monthly", "এই বছর" to "yearly")
                            .forEachIndexed { i, (label, route) ->
                                if (i == 0) Button({ go(route) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFF2D77C),
                                        contentColor = Color(0xFF182B20))) {
                                    Text(label, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold)
                                } else OutlinedButton({ go(route) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = TText)) {
                                    Text(label, fontSize = 12.sp)
                                }
                            }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ProgressRing(percent, "${bn(percent)}%", "ফরজ আদায়", 84)
                        Column(Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("🕌 জামায়াতে ${bn(jamaat)} ওয়াক্ত", color = TText)
                            Text("⌂ ঘরে/একাকী ${bn(maxOf(0, fard - jamaat))} ওয়াক্ত",
                                color = TText)
                            Text("♙ অন্যান্য ০ ওয়াক্ত", color = TText)
                            HorizontalDivider(color = TBorder.copy(alpha = 0.4f))
                            Text("মোট ফরজ ৫ ওয়াক্ত", color = TGold,
                                fontWeight = FontWeight.Bold)
                        }
                        GoldCard(Modifier.width(104.dp).clickable { go("qada") }) {
                            Text("সপ্তাহের বকেয়া", color = TText, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold)
                            Text(bn(pending), color = TGold, fontSize = 22.sp,
                                fontWeight = FontWeight.Bold)
                            Text("আদায় করুন ▶", color = TGoldSoft, fontSize = 11.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("নামাজ আদায়ের পরিসংখ্যান", color = TMuted, fontSize = 12.sp)
                        Text("${bn(percent)}%", color = TGold, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(progress = { percent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = TGoldDeep, trackColor = Color(0xFF245B39))
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("আদায় ${bn(fard)}", color = TMuted, fontSize = 12.sp)
                        Text("বাকি ${bn(5 - fard)}", color = TMuted, fontSize = 12.sp)
                        Text("মোট ৫", color = TMuted, fontSize = 12.sp)
                    }
                }
            }
            item {
                GoldCard {
                    Text("💡 আজকের জন্য গুরুত্বপূর্ণ বার্তা", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Text("⚠️ নিয়মিত নামাজ আদায় করুন। প্রতিটি ওয়াক্তের হিসাব রাখুন।",
                        color = TText)
                    GoldOutlineButton("বিস্তারিত →") { go("messages") }
                }
            }
            item {
                GoldCard {
                    Text("🌙 রমজান কাউন্টডাউন ১৪৪৮ হিজরি", color = TGold,
                        fontWeight = FontWeight.Bold)
                    if (TaqwaCalendar.isRamadanDate(today)) {
                        Text("রমজান চলছে", color = TText, fontWeight = FontWeight.Bold)
                    } else {
                        Text("সম্ভাব্য রমজান শুরু: ৯ ফেব্রুয়ারি ২০২৭ · চাঁদ দেখা সাপেক্ষে",
                            color = TMuted, fontSize = 13.sp)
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
                                            Text(bn(ramadanParts[i]), color = TText,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold)
                                            Text(label, color = TGoldDeep, fontSize = 11.sp)
                                        }
                                    }
                                }
                        }
                    }
                }
            }
            item {
                GoldCard {
                    Text("🌅 সূর্যোদয় ও সূর্যাস্তের সময়", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🌄 সূর্যোদয়", color = TText)
                        Text(TaqwaCalendar.clock(timings.sunrise), color = TGold,
                            fontWeight = FontWeight.Bold)
                        Text("🌇 সূর্যাস্ত", color = TText)
                        Text(TaqwaCalendar.clock(timings.sunset), color = TGold,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                GoldCard {
                    Text("🕰️ পরবর্তী নামাজ", color = TGold, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(nextPrayer.first, color = TText, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold)
                        Text(nextPrayer.second, color = TGold, fontSize = 20.sp,
                            fontWeight = FontWeight.Bold)
                        Text(countdownText(nextPrayer.third), color = TMuted)
                    }
                    GoldOutlineButton("নামাজের সময়সূচী →") { go("timetable") }
                }
            }
            item {
                GoldButton("📍 অবস্থান নির্বাচন") { go("location") }
            }
        }
    }
}

/** দৈনিক নামাজের হিসাব — মূল dailyView() হুবহু। */
@Composable
private fun DailyPrayerScreen(db: AppDatabase, account: String, selectedDate: LocalDate,
                              onDate: (LocalDate) -> Unit,
                              go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val records by db.prayerDao().day(selectedDate.toString(), account)
        .collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll(account).collectAsState(initial = emptyList())
    val pending = qada.count { it.status != "done" }
    val fard = records.count { it.fard }
    val scope = rememberCoroutineScope()
    var confirmAll by remember { mutableStateOf(false) }
    fun rec(id: String) = records.firstOrNull { it.prayerId == id }
        ?: PrayerRecord(selectedDate.toString(), id)
    TaqwaShell("দৈনিক নামাজের হিসাব", back) {
        if (pending > 0) item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF4A3410)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
                    .border(1.dp, TGoldDeep, RoundedCornerShape(14.dp))
                    .clickable { go("qada") }) {
                Text("⚠ বাকি কাজা নামাজ ${bn(pending)}টি — আদায় সম্পন্ন না হওয়া পর্যন্ত স্মরণবার্তা",
                    color = TGold, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(14.dp))
            }
        }
        item { DatePickButton("তারিখ নির্বাচন", selectedDate) { onDate(it) } }
        item {
            GoldButton("✓ আলহামদুলিল্লাহ, আজ পাঁচ ওয়াক্তই জামাতে আদায় করেছি") {
                confirmAll = true
            }
            Spacer(Modifier.height(6.dp))
            Text("একবার নির্বাচন করলে পাঁচ ওয়াক্তের ফরজ ও জামাতে আদায়ের তথ্য পূরণ হবে। " +
                "সুন্নত ও নফলের ঘর আলাদা থাকবে। কোনো ওয়াক্ত বাদ গেলে এই বোতাম ব্যবহার " +
                "না করে নিচে ওয়াক্তভিত্তিক তথ্য দিন।",
                color = TMuted, fontSize = 12.sp, lineHeight = 18.sp)
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ফরজ আদায়", color = TText, fontWeight = FontWeight.Bold)
                    Text("${bn(fard)} / ৫", color = TGold, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(progress = { fard / 5f },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = TGoldDeep, trackColor = Color(0xFF245B39))
            }
        }
        items(PrayerTimes.PRAYERS) { (id, name) ->
            val x = rec(id)
            val locLabel = PrayerOptions.LOCATIONS.firstOrNull { it.first == x.location }?.second
            val methodLabel = PrayerOptions.METHODS.firstOrNull { it.first == x.method }?.second
            GoldCard(Modifier.clickable { go("prayer:$id") }) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(46.dp)
                        .background(Brush.verticalGradient(listOf(
                            Color(0xFF155D40), Color(0xFF0B3829))), CircleShape)
                        .border(1.dp, TBorder, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(name.take(1), color = TGold, fontSize = 20.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, color = TText, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold)
                        Text("সুন্নত ${if (x.sunnah) "✓" else "—"} · " +
                            "ফরজ ${if (x.fard) "✓" else "—"} · " +
                            "নফল ${if (x.nafl) "✓" else "—"}",
                            color = TMuted, fontSize = 12.sp)
                        Text(if (locLabel != null) "$locLabel · ${methodLabel ?: ""}"
                             else "স্থান/পদ্ধতি নির্বাচন হয়নি",
                            color = TGoldSoft, fontSize = 12.sp)
                    }
                    Text("${if (x.fard) "আদায়" else "বিস্তারিত"} ›", color = TGold,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (confirmAll) {
        AlertDialog(onDismissRequest = { confirmAll = false },
            title = { Text("নিশ্চিত করুন") },
            text = { Text("আজকের পাঁচ ওয়াক্তের ফরজ জামাতে আদায় হয়েছে হিসেবে চিহ্নিত হবে। " +
                "আগে থেকে দেওয়া সুন্নত, নফল ও নামাজের স্থান অপরিবর্তিত থাকবে। নিশ্চিত?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmAll = false
                    scope.launch {
                        PrayerTimes.PRAYERS.forEach { (id, _) ->
                            db.prayerDao().upsert(
                                rec(id).copy(accountKey = account, fard = true, method = "jamaat"))
                        }
                    }
                    toast(context, "পাঁচ ওয়াক্তের জামাতের তথ্য পূরণ হয়েছে")
                }) { Text("নিশ্চিত") }
            },
            dismissButton = {
                TextButton({ confirmAll = false }) { Text("বাতিল") }
            })
    }
}

/** ওয়াক্তের বিস্তারিত — মূল prayerView() হুবহু। */
@Composable
private fun PrayerDetailScreen(db: AppDatabase, account: String, prayerId: String,
                               selectedDate: LocalDate,
                               go: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val prayer = PrayerTimes.PRAYERS.firstOrNull { it.first == prayerId }
    if (prayer == null) {
        TaqwaShell("তাকওয়া", back) {
            item { Text("নামাজের ওয়াক্ত পাওয়া যায়নি।", color = TText) }
        }
        return
    }
    val records by db.prayerDao().day(selectedDate.toString(), account)
        .collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll(account).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val x = records.firstOrNull { it.prayerId == prayerId }
        ?: PrayerRecord(accountKey = account, date = selectedDate.toString(), prayerId = prayerId)
    fun save(r: PrayerRecord) { scope.launch { db.prayerDao().upsert(r.copy(accountKey = account)) } }
    TaqwaShell("${prayer.second} নামাজ", back) {
        item {
            Text("${TaqwaCalendar.fmtDate(selectedDate)} · ${prayer.second}",
                color = TGoldSoft, fontWeight = FontWeight.Bold)
        }
        item {
            GoldCard {
                Text("নামাজের অংশ", color = TGold, fontWeight = FontWeight.Bold)
                listOf(
                    Triple("সুন্নত", "সুন্নত নামাজ আদায়", x.sunnah),
                    Triple("ফরজ", "ফরজ নামাজ আদায়", x.fard),
                    Triple("নফল", "নফল নামাজ আদায়", x.nafl)
                ).forEach { (label, sub, checked) ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            save(when (label) {
                                "সুন্নত" -> x.copy(sunnah = !x.sunnah)
                                "ফরজ" -> x.copy(fard = !x.fard)
                                else -> x.copy(nafl = !x.nafl)
                            })
                        }) {
                        Checkbox(checked, onCheckedChange = {
                            save(when (label) {
                                "সুন্নত" -> x.copy(sunnah = it)
                                "ফরজ" -> x.copy(fard = it)
                                else -> x.copy(nafl = it)
                            })
                        })
                        Column {
                            Text(label, color = TText, fontWeight = FontWeight.Bold)
                            Text(sub, color = TMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        item {
            GoldCard {
                Text("নামাজের স্থান", color = TGold, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrayerOptions.LOCATIONS.forEach { (key, label) ->
                        FilterChip(x.location == key,
                            { save(x.copy(location = key)) }, { Text(label) })
                    }
                }
                Text("আদায়ের পদ্ধতি", color = TGold, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrayerOptions.METHODS.forEach { (key, label) ->
                        FilterChip(x.method == key,
                            { save(x.copy(method = key)) }, { Text(label) })
                    }
                }
            }
        }
        item {
            GoldButton("＋ এই ওয়াক্তের ফরজ কাজা হিসেবে যোগ করুন") {
                when {
                    x.fard -> toast(context,
                        "এই ওয়াক্তের ফরজ আদায় হিসেবে চিহ্নিত আছে। কাজা যোগ করতে আগে ফরজের টিকটি সংশোধন করুন।")
                    qada.any { it.status != "done" &&
                        it.originalDate == selectedDate.toString() &&
                        it.prayerId == prayerId } ->
                        toast(context, "এই ওয়াক্তের কাজা আগে থেকেই তালিকায় আছে")
                    else -> {
                        scope.launch {
                            db.prayerDao().addQada(QadaRecord(
                                prayerId = prayerId, prayerName = prayer.second,
                                originalDate = selectedDate.toString(), accountKey = account))
                        }
                        toast(context, "${prayer.second}-এর কাজা তালিকায় যুক্ত হয়েছে")
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldOutlineButton("← দৈনিক হিসাবে ফিরুন", Modifier.weight(1f)) { back() }
                val nextId = PrayerTimes.PRAYERS[
                    (PrayerTimes.PRAYERS.indexOfFirst { it.first == prayerId } + 1) %
                        PrayerTimes.PRAYERS.size].first
                GoldOutlineButton("পরের ওয়াক্ত →", Modifier.weight(1f)) {
                    go("prayer:$nextId")
                }
            }
        }
    }
}

/** কাজা নামাজ — মূল qadaView() হুবহু। */
@Composable
private fun QadaScreen(db: AppDatabase, account: String, back: () -> Unit) {
    val all by db.prayerDao().qadaAll(account).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val pending = all.filter { it.status != "done" }
    val done = all.filter { it.status == "done" }
        .sortedByDescending { it.completed ?: "" }
    var confirm by remember { mutableStateOf<QadaRecord?>(null) }
    TaqwaShell("কাজা নামাজ", back) {
        item {
            GoldCard {
                Text("বাকি কাজা নামাজ · ${bn(pending.size)}", color = TGold,
                    fontWeight = FontWeight.Bold)
                if (pending.isEmpty()) {
                    Text("কোনো বাকি কাজা সংরক্ষিত নেই। ওয়াক্তের বিস্তারিত পৃষ্ঠা থেকে কাজা যোগ করা যায়।",
                        color = TMuted, fontSize = 13.sp)
                }
                pending.forEach { q ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(q.prayerName, color = TText,
                                fontWeight = FontWeight.Bold)
                            Text("মূল তারিখ: ${TaqwaCalendar.fmtDate(q.originalDate)}",
                                color = TMuted, fontSize = 12.sp)
                        }
                        GoldOutlineButton("কাজা আদায় করেছি") { confirm = q }
                    }
                }
            }
        }
        item {
            GoldCard {
                Text("আদায়কৃত কাজার ইতিহাস · ${bn(done.size)}", color = TGold,
                    fontWeight = FontWeight.Bold)
                if (done.isEmpty()) {
                    Text("এখনো কোনো কাজা আদায়ের তথ্য নেই।",
                        color = TMuted, fontSize = 13.sp)
                }
                done.take(100).forEach { q ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(q.prayerName, color = TText,
                                fontWeight = FontWeight.Bold)
                            Text("মূল তারিখ: ${TaqwaCalendar.fmtDate(q.originalDate)}",
                                color = TMuted, fontSize = 12.sp)
                            q.completed?.let {
                                Text("আদায়ের তারিখ: ${TaqwaCalendar.fmtDate(it)}",
                                    color = TMuted, fontSize = 12.sp)
                            }
                        }
                        Text("আদায় হয়েছে", color = Color(0xFF5DE596),
                            fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    confirm?.let { q ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text("নিশ্চিত করুন") },
            text = { Text("${q.prayerName}-এর কাজা আদায় সম্পন্ন হিসেবে সংরক্ষণ করবেন?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        db.prayerDao().completeQada(q.id,
                            TaqwaCalendar.today().toString(), account)
                    }
                    confirm = null
                }) { Text("নিশ্চিত") }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("বাতিল") } })
    }
}

/** সার্বিক সারাংশ — মূল summaryView() হুবহু। */
@Composable
private fun SummaryScreen(db: AppDatabase, account: String, selectedDate: LocalDate,
                          go: (String) -> Unit, back: () -> Unit) {
    val records by db.prayerDao().all(account).collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll(account).collectAsState(initial = emptyList())
    val dates = records.map { it.date }.distinct().sorted()
    val from = dates.firstOrNull()?.let { LocalDate.parse(it) } ?: selectedDate
    val to = dates.lastOrNull()?.let { LocalDate.parse(it) } ?: selectedDate
    val c = reportCounts(records, from, to)
    TaqwaShell("সার্বিক সারাংশ", back) {
        item {
            Text("সংরক্ষিত তথ্যের সময়সীমা: ${TaqwaCalendar.fmtDate(from)} — " +
                TaqwaCalendar.fmtDate(to), color = TGoldSoft,
                fontWeight = FontWeight.Bold)
        }
        item { SummaryTiles(c) }
        item {
            GoldCard {
                Text("নামাজের স্থান ও পদ্ধতি অনুযায়ী", color = TGold,
                    fontWeight = FontWeight.Bold)
                SixGrid(c)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldCard(Modifier.weight(1f)) {
                    Text("বাকি কাজা", color = TMuted, fontSize = 12.sp)
                    Text(bn(qada.count { it.status != "done" }), color = TGold,
                        fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                GoldCard(Modifier.weight(1f)) {
                    Text("মোট হিসাবের দিন", color = TMuted, fontSize = 12.sp)
                    Text(bn(dates.size), color = TGold, fontSize = 22.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
        item { GoldButton("বিস্তারিত রিপোর্ট দেখুন") { go("reports") } }
    }
}

/** তথ্য ও রিপোর্ট — মূল reportsView() হুবহু। */
@Composable
private fun ReportsScreen(go: (String) -> Unit, back: () -> Unit) {
    TaqwaShell("তথ্য ও রিপোর্ট", back) {
        items(listOf(
            Triple("সাপ্তাহিক রিপোর্ট", "প্রতিদিন ও ওয়াক্তভিত্তিক", "▦") to "weekly",
            Triple("মাসিক রিপোর্ট", "মাস নির্বাচন করে হিসাব", "▤") to "monthly",
            Triple("বার্ষিক রিপোর্ট", "বছরভিত্তিক পূর্ণ বিবরণ", "▥") to "yearly"
        )) { (card, route) ->
            GoldCard(Modifier.clickable { go(route) }) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(card.third, color = TGold, fontSize = 28.sp)
                    Column(Modifier.weight(1f)) {
                        Text(card.first, color = TText, fontWeight = FontWeight.Bold,
                            fontSize = 17.sp)
                        Text(card.second, color = TMuted, fontSize = 12.sp)
                    }
                    Text("›", color = TGold, fontSize = 22.sp)
                }
            }
        }
        item {
            Text("প্রতিটি রিপোর্টে ছয়টি স্থান/পদ্ধতি বিভাগ, ফরজ-সুন্নত-নফলের সংখ্যা " +
                "এবং বাকি কাজার তথ্য থাকে।", color = TMuted, fontSize = 12.sp)
        }
    }
}

/** সাপ্তাহিক/মাসিক/বার্ষিক রিপোর্ট — মূল reportView() হুবহু। */
@Composable
private fun ReportScreen(db: AppDatabase, account: String, kind: String, selectedDate: LocalDate,
                         onDate: (LocalDate) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val records by db.prayerDao().all(account).collectAsState(initial = emptyList())
    val qada by db.prayerDao().qadaAll(account).collectAsState(initial = emptyList())
    var reportMonth by remember { mutableStateOf(YearMonth.from(selectedDate)) }
    var reportYear by remember { mutableStateOf(selectedDate.year) }
    var locationFilter by remember { mutableStateOf("all") }
    val (from, to, label) = when (kind) {
        "weekly" -> {
            val (f, t) = TaqwaCalendar.weekRangeMonSun(selectedDate)
            Triple(f, t, "${TaqwaCalendar.fmtDate(f)} — ${TaqwaCalendar.fmtDate(t)}")
        }
        "monthly" -> Triple(reportMonth.atDay(1), reportMonth.atEndOfMonth(),
            "${TaqwaCalendar.BN_MONTHS[reportMonth.monthValue - 1]} ${bn(reportMonth.year)}")
        else -> Triple(LocalDate.of(reportYear, 1, 1), LocalDate.of(reportYear, 12, 31),
            bn(reportYear))
    }
    val c = reportCounts(records, from, to, locationFilter)
    val title = when (kind) {
        "weekly" -> "সাপ্তাহিক রিপোর্ট"; "monthly" -> "মাসিক রিপোর্ট"
        else -> "বার্ষিক রিপোর্ট"
    }
    fun csvText(): String {
        val rows = mutableListOf(listOf("তারিখ", "ওয়াক্ত", "সুন্নত", "ফরজ", "নফল",
            "স্থান", "পদ্ধতি"))
        c.details.forEach { (date, x) ->
            rows.add(listOf(date.toString(),
                PrayerTimes.PRAYERS.first { it.first == x.prayerId }.second,
                if (x.sunnah) "আদায়" else "বাকি", if (x.fard) "আদায়" else "বাকি",
                if (x.nafl) "আদায়" else "বাকি",
                PrayerOptions.LOCATIONS.firstOrNull { it.first == x.location }?.second ?: "",
                PrayerOptions.METHODS.firstOrNull { it.first == x.method }?.second ?: ""))
        }
        return "﻿" + rows.joinToString("\r\n") { row ->
            row.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" }
        }
    }
    TaqwaShell(title, back) {
        item {
            GoldCard {
                when (kind) {
                    "weekly" -> DatePickButton("সপ্তাহের তারিখ", selectedDate) { onDate(it) }
                    "monthly" -> {
                        Text("মাস", color = TGoldSoft, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton({ reportMonth = reportMonth.minusMonths(1) }) {
                                Text("‹")
                            }
                            Text("${TaqwaCalendar.BN_MONTHS[reportMonth.monthValue - 1]} " +
                                bn(reportMonth.year), color = TText,
                                fontWeight = FontWeight.Bold)
                            OutlinedButton({ reportMonth = reportMonth.plusMonths(1) }) {
                                Text("›")
                            }
                        }
                    }
                    else -> {
                        Text("বছর", color = TGoldSoft, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton({
                                reportYear = (reportYear - 1).coerceAtLeast(2000)
                            }) { Text("‹") }
                            Text(bn(reportYear), color = TText,
                                fontWeight = FontWeight.Bold)
                            OutlinedButton({
                                reportYear = (reportYear + 1).coerceAtMost(2100)
                            }) { Text("›") }
                        }
                    }
                }
                DropDown("নামাজের স্থান", listOf(
                    "all" to "সব স্থান", "mosque" to "মসজিদ", "home" to "বাড়ি",
                    "other" to "অন্য স্থান", "none" to "স্থান দেওয়া হয়নি"),
                    locationFilter) { locationFilter = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldOutlineButton("CSV ডাউনলোড", Modifier.weight(1f)) {
                        shareCsvFile(context, "namaz-report-$kind-$from.csv", csvText())
                    }
                    GoldOutlineButton("PDF / প্রিন্ট", Modifier.weight(1f)) {
                        val rows = c.details.map { (date, x) ->
                            listOf(TaqwaCalendar.fmtDate(date),
                                PrayerTimes.PRAYERS.first { it.first == x.prayerId }.second,
                                if (x.fard) "✓ আদায়" else "— বাকি",
                                if (x.sunnah) "✓ আদায়" else "— বাকি",
                                if (x.nafl) "✓ আদায়" else "— বাকি",
                                PrayerOptions.LOCATIONS.firstOrNull {
                                    it.first == x.location }?.second ?: "",
                                PrayerOptions.METHODS.firstOrNull {
                                    it.first == x.method }?.second ?: "")
                        }
                        printReportTable(context, title, label,
                            "ফরজ আদায় ${bn(c.fard)} · সুন্নত ${bn(c.sunnah)} · " +
                                "নফল ${bn(c.nafl)} · জামাতে ${bn(c.jamaat)}",
                            listOf("তারিখ", "ওয়াক্ত", "ফরজ", "সুন্নত", "নফল",
                                "স্থান", "পদ্ধতি"), rows)
                    }
                }
            }
        }
        item { Text(label, color = TGoldSoft, fontWeight = FontWeight.Bold) }
        item { SummaryTiles(c) }
        item { SixGrid(c) }
        item {
            GoldCard {
                Text("প্রতিদিন ও ওয়াক্তের বিস্তারিত", color = TGold,
                    fontWeight = FontWeight.Bold)
                if (c.details.isEmpty()) {
                    Text("এই সময়সীমায় কোনো হিসাব নেই", color = TMuted)
                } else {
                    Column(Modifier.horizontalScroll(rememberScrollState())) {
                        Row(Modifier.width(560.dp)) {
                            listOf("তারিখ", "ওয়াক্ত", "ফরজ", "সুন্নত", "নফল",
                                "স্থান", "পদ্ধতি").forEach {
                                Text(it, color = TGold, fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                            }
                        }
                        c.details.forEach { (date, x) ->
                            Row(Modifier.width(560.dp).padding(vertical = 3.dp)) {
                                Text(TaqwaCalendar.fmtDate(date), color = TText,
                                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(PrayerTimes.PRAYERS
                                    .first { it.first == x.prayerId }.second,
                                    color = TText, fontSize = 12.sp,
                                    modifier = Modifier.weight(1f))
                                Text(if (x.fard) "✓" else "—", color = TText,
                                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(if (x.sunnah) "✓" else "—", color = TText,
                                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(if (x.nafl) "✓" else "—", color = TText,
                                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(PrayerOptions.LOCATIONS
                                    .firstOrNull { it.first == x.location }?.second ?: "—",
                                    color = TText, fontSize = 12.sp,
                                    modifier = Modifier.weight(1f))
                                Text(PrayerOptions.METHODS
                                    .firstOrNull { it.first == x.method }?.second ?: "—",
                                    color = TText, fontSize = 12.sp,
                                    modifier = Modifier.weight(1f))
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
                    Text("বাকি কাজা", color = TMuted)
                    Text(bn(qada.count { it.status != "done" }), color = TGold,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** ইসলামিক ক্যালেন্ডার — মূল calendarView() হুবহু (১৭ ইভেন্ট)। */
@Composable
private fun IslamicCalendarScreen(db: AppDatabase, account: String, selectedDate: LocalDate,
                                  onPick: (LocalDate) -> Unit, back: () -> Unit) {
    var ym by remember { mutableStateOf(YearMonth.from(selectedDate)) }
    val records by db.prayerDao().all(account).collectAsState(initial = emptyList())
    val fardByDate = records.filter { it.fard }.groupBy { it.date }
        .mapValues { it.value.size }
    val labels = TaqwaCalendar.labels(selectedDate)
    val events = remember(ym.year) { TaqwaCalendar.islamicEventsForYear(ym.year) }
    TaqwaShell("তাকওয়া", back) {
        item {
            GoldCard {
                Text("ISLAMIC CALENDAR · ${bn(ym.year)}", color = TGoldSoft,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(labels.hijri, color = TGold, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold)
                Text("${labels.bangla} · ${labels.english}", color = TText)
                Text("বাংলাদেশে চূড়ান্ত চাঁদ-নির্ভর দিবস জাতীয় চাঁদ দেখা কমিটির " +
                    "ঘোষণার সঙ্গে মিলিয়ে নিন।", color = TMuted, fontSize = 12.sp)
            }
        }
        item {
            GoldCard {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("মাসভিত্তিক ক্যালেন্ডার", color = TGold,
                        fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton({ ym = ym.minusMonths(1) }) { Text("‹") }
                        Text(" ${TaqwaCalendar.BN_MONTHS[ym.monthValue - 1]} ${bn(ym.year)} ",
                            color = TText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton({ ym = ym.plusMonths(1) }) { Text("›") }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ", "শুক্র", "শনি")
                        .forEach {
                            Text(it, color = TGoldSoft, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f))
                        }
                }
                val first = ym.atDay(1)
                val offset = first.dayOfWeek.value % 7 // রবি=০
                val cells = List(offset) { null } +
                    (1..ym.lengthOfMonth()).map { ym.atDay(it) }
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val h = Hijri.fromGregorian(date)
                                val fard = fardByDate[date.toString()] ?: 0
                                Card(shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (date == selectedDate)
                                            Color(0xFF245B39) else TPanel2),
                                    modifier = Modifier.weight(1f)
                                        .border(1.dp,
                                            if (date == selectedDate) TGoldDeep
                                            else TBorder.copy(alpha = 0.3f),
                                            RoundedCornerShape(10.dp))
                                        .clickable { onPick(date) }) {
                                    Column(Modifier.padding(vertical = 6.dp)
                                        .fillMaxWidth(),
                                        horizontalAlignment =
                                            Alignment.CenterHorizontally) {
                                        Text(bn(date.dayOfMonth), color = TText,
                                            fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("${bn(h.day)}/${bn(h.month)}",
                                            color = TGoldSoft, fontSize = 9.sp)
                                        Text(if (fard > 0) "${bn(fard)}/৫" else " ",
                                            color = Color(0xFF5DE596), fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            GoldCard {
                Text("ইসলামী গুরুত্বপূর্ণ তারিখ · ${bn(ym.year)}", color = TGold,
                    fontWeight = FontWeight.Bold)
                Text("হিজরি উম্মুল কুরা গণনাভিত্তিক সম্ভাব্য গ্রেগরিয়ান তারিখ। " +
                    "স্থানীয় চাঁদ দেখা অনুযায়ী এক দিন পার্থক্য হতে পারে।",
                    color = TMuted, fontSize = 12.sp)
                if (events.isEmpty()) {
                    Text("এই বছরে প্রদর্শনের মতো তারিখ পাওয়া যায়নি।", color = TMuted)
                }
                events.forEach { e ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(e.icon, fontSize = 20.sp)
                        Column {
                            Text(e.title, color = TText, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp)
                            Text("${e.hijri} · ${TaqwaCalendar.fmtDate(e.date)}",
                                color = TMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
