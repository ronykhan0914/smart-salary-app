package com.ronykhan.taqwa.feature

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * তাপমাত্রা — মালিকের নির্দেশ (2027-01-02): উইজেট ও মূল অ্যাপের হোমে
 * অবস্থান অনুযায়ী সঠিক তাপমাত্রা দেখাবে।
 *
 * উৎস: Open-Meteo (https://api.open-meteo.com, API key লাগে না),
 * `current=temperature_2m` (সেলসিয়াস)। অবস্থান সংরক্ষিত স্থানাঙ্ক
 * (TaqwaStore.lat/lon — GPS fix সংরক্ষিত থাকলে সেটাই, নইলে তালিকা
 * থেকে বাছাই করা জায়গা; ডিফল্ট ঢাকা)। শুধু স্থানাঙ্ক পাঠানো হয়,
 * ব্যক্তিগত তথ্য নয়। তথ্যের কৃতিত্ব: Open-Meteo, CC BY 4.0
 * (README-BN.md-তে উল্লেখ আছে)।
 *
 * হালনাগাদ: সর্বোচ্চ প্রতি ৩০ মিনিটে একবার (উইজেটের প্রতি মিনিটের
 * হালনাগাদে নয়) — ব্যাটারি/ডেটা হালকা। ব্যর্থ হলে আবার চেষ্টা
 * সর্বোচ্চ প্রতি ১৫ মিনিটে একবার।
 *
 * অফলাইন/ব্যর্থ: শেষ পাওয়া তাপমাত্রাই দেখায়, তবে ৩০ মিনিটের বেশি
 * পুরোনো হলে স্পষ্ট চিহ্নসহ ("৪৫ মিনিট আগের" / "৩ ঘণ্টা আগের" /
 * "২ দিন আগের")। কোনো তথ্যই না থাকলে বা সংরক্ষিত তাপমাত্রা অন্য
 * জায়গার হলে (অবস্থান বদলেছে) অনুমানী মান নয় — স্পষ্ট বার্তা
 * "তাপমাত্রা পাওয়া যায়নি"।
 *
 * সংরক্ষণ: SharedPreferences ("taqwa_temperature")-এ মান, পাওয়ার
 * সময় ও স্থানাঙ্ক। নতুন dependency নেই: HttpURLConnection +
 * বিশুদ্ধ-Kotlin JSON পাঠ (org.json Android stub বলে unit test-এ
 * চলত না, তাই নির্দিষ্ট আকারের উত্তরের জন্য যাচাইসহ পাঠ)।
 */
data class TemperatureReading(
    val celsius: Double,
    val fetchedAtMs: Long,
    val lat: Double,
    val lon: Double
)

object TemperatureLogic {

    /** অনলাইন হালনাগাদের ন্যূনতম ব্যবধান: ৩০ মিনিট। */
    const val REFRESH_INTERVAL_MS = 30L * 60L * 1000L

    /** ব্যর্থ চেষ্টার পর আবার চেষ্টার ন্যূনতম ব্যবধান: ১৫ মিনিট। */
    const val RETRY_INTERVAL_MS = 15L * 60L * 1000L

    /** এর বেশি স্থানাঙ্ক-পার্থক্য (~৫ কিমি) হলে পুরোনো মান অন্য জায়গার। */
    const val LOCATION_TOLERANCE_DEG = 0.05

    private const val BN_DIGITS = "০১২৩৪৫৬৭৮৯"

    fun bn(text: String): String =
        text.map { if (it in '0'..'9') BN_DIGITS[it - '0'] else it }
            .joinToString("")

    /** সংরক্ষিত মান এই অবস্থানের কি না। */
    fun isForLocation(reading: TemperatureReading, lat: Double, lon: Double): Boolean =
        abs(reading.lat - lat) <= LOCATION_TOLERANCE_DEG &&
            abs(reading.lon - lon) <= LOCATION_TOLERANCE_DEG

    /** এখন অনলাইনে হালনাগাদ দরকার কি না (৩০ মিনিটের ছন্দ)। */
    fun needsRefresh(
        reading: TemperatureReading?, nowMs: Long, lat: Double, lon: Double
    ): Boolean {
        if (reading == null) return true
        if (!isForLocation(reading, lat, lon)) return true
        val age = nowMs - reading.fetchedAtMs
        // ঘড়ি পেছনে গেলে (ভবিষ্যতের সময়) মান বিশ্বাসযোগ্য নয়।
        if (age < -5L * 60L * 1000L) return true
        return age >= REFRESH_INTERVAL_MS
    }

    /**
     * পুরোনো হলে স্পষ্ট চিহ্ন: ৩০ মিনিটের কম হলে খালি (তাজা),
     * নইলে "৪৫ মিনিট আগের" / "৩ ঘণ্টা আগের" / "২ দিন আগের"।
     */
    fun ageLabel(fetchedAtMs: Long, nowMs: Long): String {
        val ageMs = (nowMs - fetchedAtMs).coerceAtLeast(0L)
        if (ageMs < REFRESH_INTERVAL_MS) return ""
        val minutes = ageMs / 60_000L
        return when {
            minutes < 60L -> "${bn(minutes.toString())} মিনিট আগের"
            minutes < 24L * 60L -> "${bn((minutes / 60L).toString())} ঘণ্টা আগের"
            else -> "${bn((minutes / (24L * 60L)).toString())} দিন আগের"
        }
    }

    /** এক দশমিক পর্যন্ত বাংলা অঙ্কে, যেমন "২৪.৩" বা "-২.৫"। */
    fun formatCelsius(celsius: Double): String {
        val tenths = (celsius * 10.0).roundToInt()
        val sign = if (tenths < 0) "-" else ""
        val absTenths = abs(tenths)
        return bn("$sign${absTenths / 10}.${absTenths % 10}")
    }

    /**
     * উইজেট/হোমে দেখানোর লেখা। তথ্য না থাকলে বা অন্য জায়গার
     * পুরোনো মান হলে অনুমান নয় — স্পষ্ট বার্তা।
     */
    fun displayText(
        reading: TemperatureReading?, nowMs: Long, lat: Double, lon: Double
    ): String {
        if (reading == null || !isForLocation(reading, lat, lon)) {
            return "তাপমাত্রা পাওয়া যায়নি"
        }
        val base = "🌡 ${formatCelsius(reading.celsius)}°সে"
        val age = ageLabel(reading.fetchedAtMs, nowMs)
        return if (age.isEmpty()) base else "$base ($age)"
    }

    /**
     * Open-Meteo উত্তরের `current.temperature_2m` পাঠ। একক °C না
     * হলে, মান না থাকলে বা অবাস্তব (-৬০..৬০-এর বাইরে) হলে null —
     * ভুল/অনুমানী মান কখনো দেখানো হবে না।
     */
    fun parseOpenMeteo(json: String): Double? {
        // একক যাচাই: current_units-এ temperature_2m থাকলে °C হতেই হবে।
        val unit = Regex(
            "\"current_units\"\\s*:\\s*\\{[^}]*\"temperature_2m\"\\s*:\\s*\"([^\"]*)\""
        ).find(json)?.groupValues?.get(1)
        if (unit != null && unit != "°C") return null
        val match = Regex(
            "\"current\"\\s*:\\s*\\{[^}]*\"temperature_2m\"\\s*:\\s*" +
                "(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)"
        ).find(json) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        if (value < -60.0 || value > 60.0) return null
        return value
    }

    fun requestUrl(lat: Double, lon: Double): String = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.5f" +
            "&longitude=%.5f&current=temperature_2m" +
            "&temperature_unit=celsius&timezone=auto",
        lat, lon
    )
}

/**
 * তাপমাত্রার সংরক্ষণ ও অনলাইন হালনাগাদ। [refreshIfNeeded] blocking —
 * সবসময় background thread / IO dispatcher থেকে ডাকতে হবে।
 */
object TemperatureRepository {

    private const val PREFS_NAME = "taqwa_temperature"
    private const val KEY_CELSIUS_BITS = "celsius_bits"
    private const val KEY_FETCHED_AT = "fetched_at_ms"
    private const val KEY_LAT_BITS = "lat_bits"
    private const val KEY_LON_BITS = "lon_bits"
    private const val KEY_LAST_ATTEMPT_AT = "last_attempt_at_ms"
    private const val KEY_ATTEMPT_LAT_BITS = "attempt_lat_bits"
    private const val KEY_ATTEMPT_LON_BITS = "attempt_lon_bits"

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** শেষ সংরক্ষিত তাপমাত্রা (মান, সময়, স্থানাঙ্কসহ), না থাকলে null। */
    fun load(context: Context): TemperatureReading? {
        val p = prefs(context)
        if (!p.contains(KEY_CELSIUS_BITS) || !p.contains(KEY_FETCHED_AT)) return null
        return TemperatureReading(
            celsius = Double.fromBits(p.getLong(KEY_CELSIUS_BITS, 0L)),
            fetchedAtMs = p.getLong(KEY_FETCHED_AT, 0L),
            lat = Double.fromBits(p.getLong(KEY_LAT_BITS, 0L)),
            lon = Double.fromBits(p.getLong(KEY_LON_BITS, 0L))
        )
    }

    /**
     * দরকার হলে (৩০ মিনিট পার / অবস্থান বদল / তথ্য নেই) Open-Meteo
     * থেকে হালনাগাদ করে সংরক্ষণ করে; নইলে বা ব্যর্থ হলে সংরক্ষিত
     * মানই ফেরত দেয়। ব্যর্থ চেষ্টা ১৫ মিনিটের আগে আবার নয়
     * (অবস্থান বদলালে সঙ্গে সঙ্গে চেষ্টা হয়)।
     */
    fun refreshIfNeeded(
        context: Context, lat: Double, lon: Double,
        nowMs: Long = System.currentTimeMillis()
    ): TemperatureReading? {
        val current = load(context)
        if (!TemperatureLogic.needsRefresh(current, nowMs, lat, lon)) return current
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return current

        val p = prefs(context)
        val lastAttempt = p.getLong(KEY_LAST_ATTEMPT_AT, 0L)
        val attemptMoved = p.contains(KEY_ATTEMPT_LAT_BITS) && (
            abs(Double.fromBits(p.getLong(KEY_ATTEMPT_LAT_BITS, 0L)) - lat) >
                TemperatureLogic.LOCATION_TOLERANCE_DEG ||
                abs(Double.fromBits(p.getLong(KEY_ATTEMPT_LON_BITS, 0L)) - lon) >
                TemperatureLogic.LOCATION_TOLERANCE_DEG
            )
        if (!attemptMoved && lastAttempt > 0L &&
            nowMs - lastAttempt < TemperatureLogic.RETRY_INTERVAL_MS
        ) {
            return current
        }
        p.edit()
            .putLong(KEY_LAST_ATTEMPT_AT, nowMs)
            .putLong(KEY_ATTEMPT_LAT_BITS, lat.toBits())
            .putLong(KEY_ATTEMPT_LON_BITS, lon.toBits())
            .apply()

        val celsius = fetchCelsius(lat, lon) ?: return current
        val reading = TemperatureReading(celsius, nowMs, lat, lon)
        p.edit()
            .putLong(KEY_CELSIUS_BITS, celsius.toBits())
            .putLong(KEY_FETCHED_AT, nowMs)
            .putLong(KEY_LAT_BITS, lat.toBits())
            .putLong(KEY_LON_BITS, lon.toBits())
            .apply()
        return reading
    }

    /** Open-Meteo থেকে বর্তমান তাপমাত্রা; যেকোনো ব্যর্থতায় null। */
    private fun fetchCelsius(lat: Double, lon: Double): Double? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(TemperatureLogic.requestUrl(lat, lon))
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Taqwa Android (com.ronykhan.taqwa)")
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            TemperatureLogic.parseOpenMeteo(body)
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
