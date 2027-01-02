package com.ronykhan.taqwa.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronykhan.taqwa.feature.PrayerTimings
import com.ronykhan.taqwa.feature.TaqwaCalendar
import com.ronykhan.taqwa.feature.ui.BnFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** ইংরেজি অঙ্ক বাংলা অঙ্কে (সব সংখ্যা বাংলা অঙ্কে দেখানোর নিয়ম)। */
fun bnDigits(text: String): String = BnFormat.digits(text)

fun bnNum(value: Int): String = BnFormat.digits(value.toString())

/** "HH:mm" -> বাংলা অঙ্কে ১২-ঘণ্টা সময়, যেমন ০৫:১৭। */
fun bnClock(hhmm: String): String {
    val mins = PrayerTimings.minutes(hhmm)
    return bnClockMinutes(mins)
}

fun bnClockMinutes(totalMinutes: Int): String {
    val m = ((totalMinutes % 1440) + 1440) % 1440
    var h = m / 60
    val min = m % 60
    h = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return bnDigits("%02d:%02d".format(h, min))
}

/** দিনের ভাগ: সকাল / দুপুর / বিকাল / রাত। */
fun dayPart(hour24: Int): String = when (hour24) {
    in 5..11 -> "সকাল"
    in 12..15 -> "দুপুর"
    in 16..18 -> "বিকাল"
    else -> "রাত"
}

fun bnNowClock(now: LocalDateTime): String =
    bnClockMinutes(now.hour * 60 + now.minute) + " " + dayPart(now.hour)

val BN_WEEKDAYS = mapOf(
    DayOfWeek.SATURDAY to "শনিবার",
    DayOfWeek.SUNDAY to "রবিবার",
    DayOfWeek.MONDAY to "সোমবার",
    DayOfWeek.TUESDAY to "মঙ্গলবার",
    DayOfWeek.WEDNESDAY to "বুধবার",
    DayOfWeek.THURSDAY to "বৃহস্পতিবার",
    DayOfWeek.FRIDAY to "শুক্রবার"
)

/** হিজরি কার্ডে আরবি দিনের নাম। */
val ARABIC_WEEKDAYS = mapOf(
    DayOfWeek.SATURDAY to "ইয়াওমুস সাবত",
    DayOfWeek.SUNDAY to "ইয়াওমুল আহাদ",
    DayOfWeek.MONDAY to "ইয়াওমুল ইসনাইন",
    DayOfWeek.TUESDAY to "ইয়াওমুস সালাসা",
    DayOfWeek.WEDNESDAY to "ইয়াওমুল আরবিআ",
    DayOfWeek.THURSDAY to "ইয়াওমুল খামিস",
    DayOfWeek.FRIDAY to "ইয়াওমুল জুমুআ"
)

/** টপবারের তারিখ pill: "জানুয়ারি ০২"। */
fun bnMonthDay(date: LocalDate): String =
    TaqwaCalendar.BN_MONTHS[date.monthValue - 1] + " " +
        bnDigits("%02d".format(date.dayOfMonth))

/** সংস্করণ বাংলা অঙ্কে: "1.0.1" -> "১.০.১"। */
fun bnVersion(versionName: String): String = bnDigits(versionName)

/**
 * ব্যবহারকারীর avatar: নিজের ছবি থাকলে গোল ছবি, না থাকলে emerald gradient-এর
 * উপর নামের প্রথম অক্ষর (অনুমোদিত ডিজাইন হুবহু)। ছবি URI থেকে পড়া হয়;
 * পড়া না গেলে অক্ষরই দেখায় (ভাঙা ছবি নয়)।
 */
@Composable
fun UserAvatar(
    name: String,
    photoUri: String,
    size: Dp,
    borderWidth: Dp = 2.5.dp,
    modifier: Modifier = Modifier
) {
    val palette = shellPalette
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null, photoUri
    ) {
        value = if (photoUri.isBlank()) null else withContext(Dispatchers.IO) {
            runCatching {
                // বড় ছবি পুরো decode নয়: আগে bounds, তারপর inSampleSize
                // দিয়ে সর্বোচ্চ ২৫৬px — কম মেমরি, স্লো ফোনেও হ্যাং নয়।
                val uri = Uri.parse(photoUri)
                val bounds = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, bounds)
                }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 256) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, options)
                        ?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF059669), Color(0xFF064E3B)))
            )
            .border(borderWidth, palette.gold, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "প্রোফাইল ছবি",
                modifier = Modifier.size(size).clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            val letter = name.trim().firstOrNull()?.toString() ?: "ত"
            Text(
                text = letter,
                color = Color.White,
                fontSize = (size.value * 0.44f).sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
