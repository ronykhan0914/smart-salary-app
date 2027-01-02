package com.ronykhan.taqwa.feature

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.*

/**
 * নামাজের সময়ের অফলাইন হিসাব — বর্তমান অ্যাপের namaz-module.js-এর
 * nmOfflinePrayerTimings() সূত্র হুবহু Kotlin-এ রূপান্তরিত।
 * ডিফল্ট: method 1 (Karachi, ফজর/ইশা ১৮°), school 1 (হানাফি, আসর ছায়া ২ গুণ),
 * timezone Asia/Dhaka (UTC+6), offset প্রতিটি ওয়াক্তে −১৫..+১৫ মিনিট।
 * যাচাই (Python ও মূল JS দুটোতেই হুবহু): ঢাকা 23.8103,90.4125, 2026-12-25 →
 * ফজর 05:17, সূর্যোদয় 06:38, যোহর 11:59, আসর 15:42 (হানাফি) / 14:58 (শাফেয়ি),
 * মাগরিব 17:18, ইশা 18:39।
 */
data class PrayerTimings(
    val fajr: String, val sunrise: String, val dhuhr: String, val asr: String,
    val maghrib: String, val sunset: String, val isha: String
) {
    fun byId(id: String): String = when (id) {
        "fajr" -> fajr; "dhuhr" -> dhuhr; "asr" -> asr
        "maghrib" -> maghrib; "isha" -> isha; else -> ""
    }
    /** সেহরির সতর্কতামূলক শেষ সময়: ফজরের ৩ মিনিট আগে (বর্তমান অ্যাপের নিয়ম) */
    val sehriEnd: String get() = shift(fajr, -3)
    /** ইফতার: মাগরিবের ৩ মিনিট পরে (বর্তমান অ্যাপের নিয়ম) */
    val iftar: String get() = shift(maghrib, 3)

    companion object {
        fun shift(hhmm: String, deltaMin: Int): String {
            val p = hhmm.split(":"); if (p.size != 2) return hhmm
            val n = ((p[0].toInt() * 60 + p[1].toInt() + deltaMin) % 1440 + 1440) % 1440
            return "%02d:%02d".format(n / 60, n % 60)
        }
        fun minutes(hhmm: String): Int {
            val p = hhmm.split(":"); return if (p.size == 2) p[0].toInt() * 60 + p[1].toInt() else 0
        }
    }
}

object PrayerTimes {
    val PRAYERS = listOf(
        "fajr" to "ফজর", "dhuhr" to "যোহর", "asr" to "আসর",
        "maghrib" to "মাগরিব", "isha" to "এশা"
    )
    /** বর্তমান অ্যাপে থাকা হিসাব পদ্ধতির তালিকা (Aladhan method নম্বর) */
    val METHODS = listOf(
        1 to "করাচি (ফজর/ইশা ১৮°)", 3 to "মুসলিম ওয়ার্ল্ড লিগ (১৮°/১৭°)",
        2 to "ISNA (১৫°/১৫°)", 5 to "মিশর (১৯.৫°/১৭.৫°)",
        4 to "উম্মুল কুরা (১৮.৫°, ইশা +৯০ মিনিট)", 0 to "শিয়া ইসনা আশারি (১৬°/১৪°)"
    )

    private data class Cfg(val fajr: Double, val isha: Double = 0.0,
                           val ishaMinutes: Int = 0, val maghrib: Double = 0.0)
    // namaz-module.js-এর methods টেবিল হুবহু
    private val METHOD_CFG = mapOf(
        0 to Cfg(16.0, 14.0, maghrib = 4.0), 1 to Cfg(18.0, 18.0),
        2 to Cfg(15.0, 15.0), 3 to Cfg(18.0, 17.0),
        4 to Cfg(18.5, ishaMinutes = 90), 5 to Cfg(19.5, 17.5),
        7 to Cfg(17.7, 14.0, maghrib = 4.0), 8 to Cfg(19.5, ishaMinutes = 90),
        9 to Cfg(18.0, 17.5), 10 to Cfg(18.0, ishaMinutes = 90),
        11 to Cfg(20.0, 18.0), 12 to Cfg(12.0, 12.0), 13 to Cfg(18.0, 17.0),
        14 to Cfg(16.0, 15.0), 15 to Cfg(18.0, 18.5), 16 to Cfg(18.2, 18.2),
        17 to Cfg(16.0, 14.0, maghrib = 4.0)
    )

    /**
     * @param school 1 = হানাফি (আসর ছায়া ২ গুণ), 0 = শাফেয়ি (১ গুণ)
     * @param offsets ওয়াক্ত অনুযায়ী মিনিট সমন্বয় (−১৫..+১৫), sunrise/sunset-এ প্রযোজ্য নয়
     */
    fun calculate(date: LocalDate, lat: Double, lon: Double,
                  method: Int = 1, school: Int = 1,
                  offsets: Map<String, Int> = emptyMap()): PrayerTimings {
        require(abs(lat) <= 90 && abs(lon) <= 180) { "সঠিক অবস্থান প্রয়োজন" }
        val rad = Math.PI / 180; val deg = 180 / Math.PI; val tz = 6.0
        val year = date.year; val month = date.monthValue; val day = date.dayOfMonth
        val a = (14 - month) / 12; val yy = year + 4800 - a; val mm = month + 12 * a - 3
        val jdn = day + (153 * mm + 2) / 5 + 365 * yy + yy / 4 - yy / 100 + yy / 400 - 32045
        val jd = jdn - 0.5 + (12 - tz) / 24; val t = (jd - 2451545) / 36525
        val l0 = (280.46646 + 36000.76983 * t + 0.0003032 * t * t) % 360
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) % 360
        val e = 0.016708634 - 0.000042037 * t - 0.0000001267 * t * t
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m * rad) +
            (0.019993 - 0.000101 * t) * sin(2 * m * rad) + 0.000289 * sin(3 * m * rad)
        val trueLongitude = l0 + c; val omega = 125.04 - 1934.136 * t
        val lambda = trueLongitude - 0.00569 - 0.00478 * sin(omega * rad)
        val epsilon = 23.439291 - 0.0130042 * t + 0.00256 * cos(omega * rad)
        val declination = asin(sin(epsilon * rad) * sin(lambda * rad)) * deg
        val y = tan(epsilon * rad / 2).pow(2)
        val equation = 4 * deg * (y * sin(2 * l0 * rad) - 2 * e * sin(m * rad) +
            4 * e * y * sin(m * rad) * cos(2 * l0 * rad) -
            0.5 * y * y * sin(4 * l0 * rad) - 1.25 * e * e * sin(2 * m * rad))
        val noon = 12 + tz - lon / 15 - equation / 60
        fun hourAngle(altitude: Double): Double {
            val ratio = (sin(altitude * rad) - sin(lat * rad) * sin(declination * rad)) /
                (cos(lat * rad) * cos(declination * rad))
            return acos(ratio.coerceIn(-1.0, 1.0)) * deg / 15
        }
        val cfg = METHOD_CFG[method] ?: METHOD_CFG[1]!!
        val sunrise = noon - hourAngle(-0.833)
        val sunset = noon + hourAngle(-0.833)
        val maghrib = if (cfg.maghrib != 0.0) noon + hourAngle(-cfg.maghrib) else sunset
        val asrAltitude = atan(1 / ((if (school == 0) 1 else 2) +
            tan(abs(lat - declination) * rad))) * deg
        val asr = noon + hourAngle(asrAltitude)
        var ishaMinutes = cfg.ishaMinutes
        // উম্মুল কুরা: রমজানে ইশা মাগরিবের ১২০ মিনিট পরে (বর্তমান অ্যাপের নিয়ম)
        if (method == 4 && Hijri.fromGregorian(date).month == 9) ishaMinutes = 120
        val isha = if (ishaMinutes != 0) maghrib + ishaMinutes / 60.0
                   else noon + hourAngle(-cfg.isha)
        val fajr = noon - hourAngle(-cfg.fajr)
        fun format(value: Double, key: String): String {
            val delta = if (key == "Sunrise" || key == "Sunset") 0
                        else (offsets[key] ?: 0).coerceIn(-15, 15)
            val mins = ((value * 60).roundToInt() + delta) % 1440
            val n = (mins + 1440) % 1440
            return "%02d:%02d".format(n / 60, n % 60)
        }
        return PrayerTimings(
            fajr = format(fajr, "Fajr"), sunrise = format(sunrise, "Sunrise"),
            dhuhr = format(noon + 1.0 / 60, "Dhuhr"), asr = format(asr, "Asr"),
            maghrib = format(maghrib, "Maghrib"), sunset = format(sunset, "Sunset"),
            isha = format(isha, "Isha")
        )
    }

    /** কিবলার দিক (ডিগ্রি, উত্তর থেকে ঘড়ির কাঁটার দিকে) — nmQiblaBearing হুবহু।
     *  যাচাই: ঢাকা 277.57°, চট্টগ্রাম 279.26°। */
    fun qiblaBearing(lat: Double, lon: Double): Double {
        fun rad(x: Double) = x * Math.PI / 180
        val kaabaLat = rad(21.4225); val kaabaLon = rad(39.8262)
        val phi = rad(lat); val dl = kaabaLon - rad(lon)
        val deg = atan2(sin(dl), cos(phi) * tan(kaabaLat) - sin(phi) * cos(dl)) * 180 / Math.PI
        return (deg + 360) % 360
    }

    /** মক্কা (কাবা) পর্যন্ত সরলরেখার দূরত্ব কিলোমিটারে — haversine।
     *  যাচাই: ঢাকা থেকে প্রায় ৫,১৭২ কিমি। */
    fun makkahDistanceKm(lat: Double, lon: Double): Double {
        fun rad(x: Double) = x * Math.PI / 180
        val dLat = rad(21.4225 - lat)
        val dLon = rad(39.8262 - lon)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rad(lat)) * cos(rad(21.4225)) * sin(dLon / 2) * sin(dLon / 2)
        return 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
}

/**
 * অ্যালার্মের বিশুদ্ধ নিয়ম — মূল main 01d615e-এর namaz-module.js
 * (nmReadPrayer05Alarms/nmBuildPrayerAlarmConfig) ও
 * android-wrapper/setup-native-plugins.mjs PrayerAlarmScheduler হুবহু:
 * ওয়াক্তের অ্যালার্ম ডিফল্ট চালু, ব্যবধান ঠিক ওয়াক্তে/৫ (ডিফল্ট)/১০/১৫ মিনিট
 * পরে (0..15-এ সীমাবদ্ধ); নিজে সময় নির্ধারণ বৈধ HH:MM হলেই প্রযোজ্য;
 * যোহর নির্দিষ্ট — সাধারণ দিন ১২:৪৫, শুক্রবার (জুম্মা) ১২:৩০, manual নয়।
 */
object PrayerAlarmRules {
    /** মূল scheduler-এর নাম (ইশা; UI তালিকায় এশা) */
    val ALARM_NAMES = mapOf("fajr" to "ফজর", "dhuhr" to "যোহর", "asr" to "আসর",
        "maghrib" to "মাগরিব", "isha" to "ইশা")

    fun fixedDhuhrMinutes(date: LocalDate): Int =
        if (date.dayOfWeek == DayOfWeek.FRIDAY) 12 * 60 + 30 else 12 * 60 + 45

    fun isFriday(date: LocalDate): Boolean = date.dayOfWeek == DayOfWeek.FRIDAY

    /** মূল manualValid হুবহু: ঠিক HH:MM, ঘণ্টা 00–23, মিনিট 00–59 */
    fun manualMinutes(manual: String): Int? {
        if (!Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(manual)) return null
        return PrayerTimings.minutes(manual)
    }

    fun waqtMinutes(prayerId: String, date: LocalDate, baseTime: String,
                    manual: Boolean, manualTime: String, delayAfter: Int): Int = when {
        prayerId == "dhuhr" -> fixedDhuhrMinutes(date)
        manual && manualMinutes(manualTime) != null -> manualMinutes(manualTime)!!
        else -> PrayerTimings.minutes(baseTime) + delayAfter.coerceIn(0, 15)
    }

    /** মূল channel: taqwa_prayer_alarm_channel_v1; কাস্টম রিংটোনে
     *  hash suffix (channel-এর sound বদলানো যায় না বলে নতুন channel) */
    fun channelId(ringtoneUri: String): String =
        if (ringtoneUri.isEmpty()) "taqwa_prayer_alarm_channel_v1"
        else "taqwa_prayer_alarm_channel_v1_" +
            Integer.toHexString(ringtoneUri.hashCode())

    fun title(prayerId: String, kind: String, date: LocalDate): String {
        val name = ALARM_NAMES[prayerId] ?: "নামাজ"
        return when {
            kind == "jamaat" -> "$name জামাত"
            prayerId == "dhuhr" && isFriday(date) -> "জুম্মা নামাজের অ্যালার্ম"
            else -> "$name নামাজের ওয়াক্ত"
        }
    }

    fun body(prayerId: String, kind: String, date: LocalDate): String {
        val name = ALARM_NAMES[prayerId] ?: "নামাজ"
        return when {
            kind == "jamaat" -> "$name নামাজের জামাতের সময় হয়েছে।"
            prayerId == "dhuhr" && isFriday(date) -> "জুম্মার নামাজের সময় হয়েছে।"
            else -> "$name নামাজের ওয়াক্ত শুরু হয়েছে।"
        }
    }
}

/** হিজরি তারিখ — মূল অ্যাপের calendarLabels() হুবহু: Intl
 *  islamic-umalqura (Umm al-Qura) গণনা, তার উপর বাংলাদেশি চাঁদ-দেখা
 *  anchor 2026-12-11 = ১ রজব ১৪৪৮ (৩০ দিন) প্রাধান্য পায়।
 *  Native-এ Umm al-Qura আসে java.time HijrahChronology থেকে (একই
 *  KACST তথ্য); আগে ট্যাবুলার গণনায় মূল অ্যাপের সঙ্গে প্রায় অর্ধেক
 *  দিনে ±১ দিন পার্থক্য হতো, এখন anchor-এর বাইরেও মূলের সঙ্গে মিল।
 *  বাংলাদেশে চাঁদ দেখা ঘোষণায় তবু ±১ দিন হতে পারে — তাই লেবেলে
 *  "গণনাভিত্তিক সম্ভাব্য তারিখ" থাকে (মূল অ্যাপের মতোই)।
 *  HijrahChronology না পেলে (পুরোনো Android) ট্যাবুলার fallback। */
data class Hijri(val year: Int, val month: Int, val day: Int,
                 val moonSightingAnchored: Boolean = false) {
    val monthName: String get() = MONTHS[month - 1]
    val isRamadan: Boolean get() = month == 9
    override fun toString() = if (moonSightingAnchored)
        "$day $monthName $year হিজরি · বাংলাদেশি চাঁদ-দেখা ঘোষণাভিত্তিক"
    else "$day $monthName $year হিজরি (গণনাভিত্তিক সম্ভাব্য তারিখ)"
    companion object {
        val MONTHS = listOf("মুহাররম","সফর","রবিউল আউয়াল","রবিউস সানি","জমাদিউল আউয়াল",
            "জমাদিউস সানি","রজব","শাবান","রমজান","শাওয়াল","জিলকদ","জিলহজ")

        /** বাংলাদেশি anchor: 2026-12-11 = ১ রজব ১৪৪৮, ৩০ দিন। */
        val ANCHOR_START: LocalDate = LocalDate.of(2026, 12, 11)
        const val ANCHOR_YEAR = 1448
        const val ANCHOR_MONTH = 7
        const val ANCHOR_DAYS = 30

        fun fromGregorian(date: LocalDate): Hijri {
            val anchorDay = java.time.temporal.ChronoUnit.DAYS
                .between(ANCHOR_START, date).toInt()
            if (anchorDay in 0 until ANCHOR_DAYS)
                return Hijri(ANCHOR_YEAR, ANCHOR_MONTH, anchorDay + 1,
                    moonSightingAnchored = true)
            return ummAlQura(date) ?: tabular(date)
        }

        /** Umm al-Qura (মূল Intl islamic-umalqura-র সমতুল্য)। */
        private fun ummAlQura(date: LocalDate): Hijri? = try {
            val h = java.time.chrono.HijrahChronology.INSTANCE.date(date)
            Hijri(h.get(java.time.temporal.ChronoField.YEAR),
                h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR),
                h.get(java.time.temporal.ChronoField.DAY_OF_MONTH))
        } catch (e: Throwable) {
            null
        }

        /** হিজরি -> গ্রেগরিয়ান: anchor মাসে বাংলাদেশি তারিখ, নইলে
         *  Umm al-Qura (মূল islamicEventsForYear-এর মতো), fallback ট্যাবুলার। */
        fun toGregorian(year: Int, month: Int, day: Int): LocalDate {
            if (year == ANCHOR_YEAR && month == ANCHOR_MONTH &&
                day in 1..ANCHOR_DAYS)
                return ANCHOR_START.plusDays((day - 1).toLong())
            try {
                val h = java.time.chrono.HijrahChronology.INSTANCE
                    .date(year, month, day)
                return LocalDate.from(h)
            } catch (e: Throwable) {
                // নিচে ট্যাবুলার fallback
            }
            return tabularToGregorian(year, month, day)
        }

        private fun tabular(date: LocalDate): Hijri {
            val a = (14 - date.monthValue) / 12
            val yy = date.year + 4800 - a; val mm = date.monthValue + 12 * a - 3
            val jdn = date.dayOfMonth + (153 * mm + 2) / 5 + 365 * yy +
                yy / 4 - yy / 100 + yy / 400 - 32045
            val days = jdn - 1948440 // ১ মুহাররম ১ হিজরি
            val year = (30 * days + 10646) / 10631
            val yearStart = (year - 1) * 354 + (3 + 11 * year) / 30
            val doy = days - yearStart
            val month = minOf(12, (2 * doy) / 59 + 1)
            val monthStart = ceil(29.5 * (month - 1)).toInt()
            return Hijri(year, month, doy - monthStart + 1)
        }

        private fun tabularToGregorian(year: Int, month: Int, day: Int): LocalDate {
            val days = (year - 1) * 354 + (3 + 11 * year) / 30 +
                ceil(29.5 * (month - 1)).toInt() + (day - 1)
            val jdn = days + 1948440
            // JDN -> গ্রেগরিয়ান (Fliegel-Van Flandern)
            val l = jdn + 68569
            val n = 4 * l / 146097
            val l2 = l - (146097 * n + 3) / 4
            val i = 4000 * (l2 + 1) / 1461001
            val l3 = l2 - 1461 * i / 4 + 31
            val j = 80 * l3 / 2447
            val d = l3 - 2447 * j / 80
            val l4 = j / 11
            val m = j + 2 - 12 * l4
            val y = 100 * (n - 49) + i + l4
            return LocalDate.of(y, m, d)
        }
    }
}
