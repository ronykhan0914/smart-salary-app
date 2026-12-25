package com.ronykhan.smart.salary.taqwa

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil

/**
 * তাকওয়া তারিখ/সময় সহায়ক — মূল namaz-module.js-এর bn(), fmtDate(),
 * calendarLabels(), bangladeshSeason(), ramadanCountdown(), isRamadanDate(),
 * islamicEventsForYear() ও nmUpdatePrayerInfo()-এর নফল/নিষিদ্ধ সময় হুবহু।
 * সংখ্যা সর্বত্র বাংলা অঙ্কে। হিজরি গণনা ট্যাবুলার (মূল অ্যাপে উম্মুল কুরা);
 * বাংলাদেশি anchor (২০২৬-১২-১১ = ১ রজব ১৪৪৮, ৩০ দিন) মূলের মতোই।
 */
object TaqwaCalendar {
    val DHAKA: ZoneId = ZoneId.of("Asia/Dhaka")

    fun today(): LocalDate = LocalDate.now(DHAKA)
    fun now(): LocalDateTime = LocalDateTime.now(DHAKA)

    private val BN_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    /** মূল bn(): বাংলা অঙ্ক (হাজার বিভাজকসহ নয় — তারিখ/গণনায় বিভাজক মূলেও নেই
     *  বললেই চলে; এখানে সরল অঙ্ক-রূপান্তর, যাতে বছর ২০২৬ থাকে)। */
    fun bn(value: Any): String = value.toString().map { c ->
        if (c in '0'..'9') BN_DIGITS[c - '0'] else c
    }.joinToString("")

    val BN_MONTHS = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")

    /** মূল fmtDate() হুবহু: "২৫ ডিসেম্বর ২০২৬" */
    fun fmtDate(date: LocalDate): String =
        "${bn(date.dayOfMonth)} ${BN_MONTHS[date.monthValue - 1]} ${bn(date.year)}"

    fun fmtDate(iso: String): String = try {
        fmtDate(LocalDate.parse(iso))
    } catch (e: Exception) { iso }

    private val EN_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** মূল calendarLabels().english: en-GB "25 Dec 2026" */
    fun englishDate(date: LocalDate): String =
        "%02d %s %d".format(date.dayOfMonth, EN_MONTHS[date.monthValue - 1], date.year)

    /** মূল bangladeshSeason() হুবহু। */
    fun season(date: LocalDate): String {
        val m = date.monthValue; val d = date.dayOfMonth
        return when {
            (m == 4 && d >= 14) || m == 5 || (m == 6 && d <= 14) -> "গ্রীষ্মকাল"
            (m == 6 && d >= 15) || m == 7 || (m == 8 && d <= 15) -> "বর্ষাকাল"
            (m == 8 && d >= 16) || m == 9 || (m == 10 && d <= 15) -> "শরৎকাল"
            (m == 10 && d >= 16) || m == 11 || (m == 12 && d <= 14) -> "হেমন্তকাল"
            (m == 12 && d >= 15) || m == 1 || (m == 2 && d <= 12) -> "শীতকাল"
            else -> "বসন্তকাল"
        }
    }

    private val BANGLA_MONTHS = listOf("বৈশাখ", "জ্যৈষ্ঠ", "আষাঢ়", "শ্রাবণ", "ভাদ্র",
        "আশ্বিন", "কার্তিক", "অগ্রহায়ণ", "পৌষ", "মাঘ", "ফাল্গুন", "চৈত্র")

    /** মূল calendarLabels().bangla হুবহু (১৪ এপ্রিল বছর শুরু)। */
    fun banglaDate(date: LocalDate): String {
        val gy = date.year; val gm = date.monthValue; val gd = date.dayOfMonth
        val falgunYear = if (gm > 4 || (gm == 4 && gd >= 14)) gy + 1 else gy
        val leap = (falgunYear % 4 == 0 && falgunYear % 100 != 0) || falgunYear % 400 == 0
        val start = LocalDate.of(gy, 4, 14)
        var by = gy - 593; var base = start
        if (date.isBefore(start)) { by = gy - 594; base = LocalDate.of(gy - 1, 4, 14) }
        var dayNo = (date.toEpochDay() - base.toEpochDay()).toInt()
        val lens = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, if (leap) 30 else 29, 30)
        var mi = 0
        while (mi < 11 && dayNo >= lens[mi]) { dayNo -= lens[mi]; mi++ }
        return "${bn(dayNo + 1)} ${BANGLA_MONTHS[mi]} ${bn(by)}"
    }

    /** মূল calendarLabels().hijri: anchor-এর ৩০ দিন বাংলাদেশি ঘোষণাভিত্তিক,
     *  নইলে গণনাভিত্তিক সম্ভাব্য তারিখ। */
    fun hijriLabel(date: LocalDate): String {
        val anchor = LocalDate.of(2026, 12, 11)
        if (!date.isBefore(anchor) && date.isBefore(anchor.plusDays(30))) {
            val day = (date.toEpochDay() - anchor.toEpochDay()).toInt() + 1
            return "${bn(day)} রজব ১৪৪৮ হিজরি · বাংলাদেশি চাঁদ-দেখা ঘোষণাভিত্তিক"
        }
        val h = Hijri.fromGregorian(date)
        return "${bn(h.day)} ${h.monthName} ${bn(h.year)} হিজরি · গণনাভিত্তিক সম্ভাব্য তারিখ"
    }

    data class Labels(val english: String, val bangla: String,
                      val hijri: String, val season: String)

    fun labels(date: LocalDate): Labels =
        Labels(englishDate(date), banglaDate(date), hijriLabel(date), season(date))

    /** হিজরি (ট্যাবুলার) -> গ্রেগরিয়ান; Hijri.fromGregorian-এর বিপরীত। */
    fun gregorianFromHijri(year: Int, month: Int, day: Int): LocalDate {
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

    data class IslamicEvent(val date: LocalDate, val hijri: String,
                            val title: String, val icon: String)

    /** মূল islamicEventsForYear() হুবহু ১৭টি ঘটনা, একই ক্রমে। */
    fun islamicEventsForYear(year: Int): List<IslamicEvent> {
        val events = listOf(
            Triple(1, 1, "ইসলামী নববর্ষ") to "🌙",
            Triple(1, 10, "আশুরা") to "🕋",
            Triple(3, 12, "ঈদে মিলাদুন্নবী · প্রচলিত তারিখ") to "🌹",
            Triple(7, 27, "শবে মেরাজ") to "✨",
            Triple(8, 15, "শবে বরাত") to "🌙",
            Triple(9, 1, "রমজানের প্রথম দিন · চাঁদ দেখা সাপেক্ষে") to "🌙",
            Triple(9, 17, "বদর দিবস") to "🕌",
            Triple(9, 21, "রমজানের শেষ দশক শুরু") to "🤲",
            Triple(9, 27, "লাইলাতুল কদর · সম্ভাব্য রাত") to "✨",
            Triple(10, 1, "ঈদুল ফিতর · চাঁদ দেখা সাপেক্ষে") to "🎉",
            Triple(10, 2, "ঈদুল ফিতরের দ্বিতীয় দিন") to "🎉",
            Triple(12, 8, "হজের দিন শুরু") to "🕋",
            Triple(12, 9, "আরাফার দিন") to "🕋",
            Triple(12, 10, "ঈদুল আজহা · চাঁদ দেখা সাপেক্ষে") to "🐑",
            Triple(12, 11, "আইয়ামে তাশরিক · প্রথম দিন") to "🕋",
            Triple(12, 12, "আইয়ামে তাশরিক · দ্বিতীয় দিন") to "🕋",
            Triple(12, 13, "আইয়ামে তাশরিক · তৃতীয় দিন") to "🕋"
        )
        val out = mutableListOf<IslamicEvent>()
        val hijriYearApprox = Hijri.fromGregorian(LocalDate.of(year, 7, 1)).year
        for (hy in (hijriYearApprox - 1)..(hijriYearApprox + 1)) {
            for ((e, icon) in events) {
                val date = gregorianFromHijri(hy, e.first, e.second)
                if (date.year == year) {
                    out.add(IslamicEvent(date,
                        "${bn(e.second)} ${Hijri.MONTHS[e.first - 1]}", e.third, icon))
                }
            }
        }
        return out.sortedBy { it.date }
    }

    /** মূল isRamadanDate() হুবহু। */
    fun isRamadanDate(date: LocalDate): Boolean {
        if (!date.isBefore(LocalDate.of(2027, 2, 9)) &&
            !date.isAfter(LocalDate.of(2027, 3, 10))) return true
        if (date == LocalDate.of(2027, 2, 8)) return false
        return Hijri.fromGregorian(date).month == 9
    }

    /** মূল ramadanCountdown()-এর লক্ষ্য তারিখ: ১৪৪৮-এর প্রকাশিত ৯ ফেব্রুয়ারি ২০২৭,
     *  নইলে পরবর্তী ১ রমজান (গণনাভিত্তিক)। */
    fun ramadanTarget(today: LocalDate = today()): LocalDate {
        if (!today.isBefore(LocalDate.of(2026, 12, 19)) &&
            !today.isAfter(LocalDate.of(2027, 2, 9))) return LocalDate.of(2027, 2, 9)
        val hy = Hijri.fromGregorian(today).year
        for (y in hy..(hy + 2)) {
            val first = gregorianFromHijri(y, 9, 1)
            if (!first.isBefore(today)) return first
        }
        return gregorianFromHijri(hy + 2, 9, 1)
    }

    /** কাউন্টডাউন অংশ: দিন, ঘণ্টা, মিনিট, সেকেন্ড (মূল updateRamadanClock)। */
    fun countdownParts(target: LocalDate, now: LocalDateTime = now()): LongArray {
        val seconds = maxOf(0L,
            Duration.between(now, target.atStartOfDay()).seconds)
        return longArrayOf(seconds / 86400, (seconds % 86400) / 3600,
            (seconds % 3600) / 60, seconds % 60)
    }

    /** "HH:mm" -> বাংলা ১২-ঘণ্টা: "৫:১৭ AM" (মূল nmClockTime-এর রূপ, বাংলা অঙ্কে)। */
    fun clock(hhmm: String, deltaMin: Int = 0): String {
        val mins = PrayerTimings.minutes(PrayerTimings.shift(hhmm, deltaMin))
        val h24 = mins / 60; val m = mins % 60
        val suffix = if (h24 < 12) "AM" else "PM"
        val h12 = when { h24 == 0 -> 12; h24 > 12 -> h24 - 12; else -> h24 }
        return "${bn(h12)}:${bn("%02d".format(m))} $suffix"
    }

    /** মূল nmUpdatePrayerInfo-এর ওয়াক্ত শুরু–শেষ। */
    fun waqtWindows(t: PrayerTimings, tomorrowFajr: String): List<Triple<String, String, String>> =
        listOf(
            Triple("ফজর", clock(t.fajr), clock(t.sunrise)),
            Triple("যোহর", clock(t.dhuhr), clock(t.asr)),
            Triple("আসর", clock(t.asr), clock(t.maghrib)),
            Triple("মাগরিব", clock(t.maghrib), clock(t.isha)),
            Triple("ইশা", clock(t.isha), clock(tomorrowFajr))
        )

    data class NaflTimes(val tahajjud: String, val ishraq: String,
                         val chasht: String, val awwabin: String)

    /** মূল nmUpdatePrayerInfo-এর নফল সময় হুবহু। */
    fun naflTimes(t: PrayerTimings): NaflTimes = NaflTimes(
        tahajjud = "${clock(t.fajr, -90)} – ${clock(t.fajr, -15)}",
        ishraq = "${clock(t.sunrise, 15)} থেকে",
        chasht = "${clock(t.sunrise, 15)} – ${clock(t.dhuhr, -10)}",
        awwabin = "${clock(t.maghrib, 10)} – ${clock(t.isha)}"
    )

    data class ForbiddenTimes(val sunrise: String, val zenith: String, val sunset: String)

    /** মূল nmUpdatePrayerInfo-এর নিষিদ্ধ সময় হুবহু। */
    fun forbiddenTimes(t: PrayerTimings): ForbiddenTimes = ForbiddenTimes(
        sunrise = "${clock(t.sunrise)} – ${clock(t.sunrise, 15)}",
        zenith = "${clock(t.dhuhr, -10)} – ${clock(t.dhuhr)}",
        sunset = "${clock(t.maghrib)} · সূর্যাস্তের মুহূর্ত"
    )

    /** সাপ্তাহিক রিপোর্টের সপ্তাহ: সোম–রবি (মূল weekRange)। */
    fun weekRangeMonSun(date: LocalDate): Pair<LocalDate, LocalDate> {
        val offset = (date.dayOfWeek.value + 6) % 7 // সোম=০
        val from = date.minusDays(offset.toLong())
        return from to from.plusDays(6)
    }

    /** লক্ষ্যের সপ্তাহ: শুক্রবার–বৃহস্পতিবার (মূল goalWeekRange)। */
    fun goalWeekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        // JS getDay: রবি=০..শনি=৬; offset=(getDay-5+7)%7
        val jsDay = date.dayOfWeek.value % 7
        val offset = (jsDay - 5 + 7) % 7
        val from = date.minusDays(offset.toLong())
        return from to from.plusDays(6)
    }

    /** মসজিদে অবস্থানের সময়কাল: মূল mosqueDuration হুবহু। */
    fun mosqueDuration(ms: Long): String {
        val n = maxOf(0L, ms / 60000)
        return "${bn(n / 60)} ঘণ্টা ${bn(n % 60)} মিনিট"
    }

    /** মূল mosqueDistanceMeters (haversine) হুবহু। */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        fun rad(x: Double) = x * Math.PI / 180
        val dl = rad(lat2 - lat1); val dn = rad(lon2 - lon1)
        val q = Math.pow(Math.sin(dl / 2), 2.0) +
            Math.cos(rad(lat1)) * Math.cos(rad(lat2)) * Math.pow(Math.sin(dn / 2), 2.0)
        return r * 2 * Math.atan2(Math.sqrt(q), Math.sqrt(maxOf(0.0, 1 - q)))
    }
}
