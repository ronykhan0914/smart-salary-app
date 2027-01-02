package com.ronykhan.taqwa.widget

import com.ronykhan.taqwa.feature.PrayerTimings
import com.ronykhan.taqwa.feature.TaqwaCalendar
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.ceil

/**
 * হোম স্ক্রিন উইজেটের বিশুদ্ধ হিসাব (Android-নির্ভর নয়, unit test করা যায়)।
 *
 * ওয়াক্তের পরিসর বিদ্যমান অ্যাপের নিয়মেই (TaqwaCalendar.waqtWindows):
 * ফজর সূর্যোদয় পর্যন্ত, যোহর আসর পর্যন্ত, আসর মাগরিব পর্যন্ত,
 * মাগরিব এশা পর্যন্ত, এশা পরদিনের ফজর পর্যন্ত। সূর্যোদয়–যোহরের
 * মাঝের সময়ে কোনো ওয়াক্ত চলমান নয় — তখন পরের ওয়াক্ত (যোহর)
 * শুরু হতে বাকি সময় দেখানো হয়। ফজরের আগে আগের রাতের এশা চলমান।
 */
data class WidgetWaqt(
    val id: String,
    val name: String,
    /** শুরু "HH:mm" */
    val start: String,
    /** শেষ "HH:mm" (এশার ক্ষেত্রে পরদিনের ফজর) */
    val end: String
)

data class WidgetSnapshot(
    val waqts: List<WidgetWaqt>,
    /** চলমান ওয়াক্তের id; সূর্যোদয়–যোহরের ফাঁকে ও ফজরের আগে null
     *  (আজকের তালিকার সারি হাইলাইট করা হয় না)। */
    val currentId: String?,
    /** যেমন "আসর চলমান · শেষ হতে বাকি ১ ঘণ্টা ২৩ মিনিট" */
    val headline: String,
    val remainingMinutes: Int
)

object TaqwaWidgetLogic {

    fun waqts(today: PrayerTimings, tomorrowFajr: String): List<WidgetWaqt> = listOf(
        WidgetWaqt("fajr", "ফজর", today.fajr, today.sunrise),
        WidgetWaqt("dhuhr", "যোহর", today.dhuhr, today.asr),
        WidgetWaqt("asr", "আসর", today.asr, today.maghrib),
        WidgetWaqt("maghrib", "মাগরিব", today.maghrib, today.isha),
        WidgetWaqt("isha", "এশা", today.isha, tomorrowFajr)
    )

    fun snapshot(
        today: PrayerTimings,
        tomorrowFajr: String,
        now: LocalDateTime
    ): WidgetSnapshot {
        val list = waqts(today, tomorrowFajr)
        val nowMin = now.hour * 60 + now.minute
        val fajr = PrayerTimings.minutes(today.fajr)
        val sunrise = PrayerTimings.minutes(today.sunrise)
        val dhuhr = PrayerTimings.minutes(today.dhuhr)
        val asr = PrayerTimings.minutes(today.asr)
        val maghrib = PrayerTimings.minutes(today.maghrib)
        val isha = PrayerTimings.minutes(today.isha)
        val tomorrowFajrMin = PrayerTimings.minutes(tomorrowFajr) + 1440

        // বাকি মিনিট ঊর্ধ্বমুখী পূর্ণসংখ্যা, যাতে "০ মিনিট" না দেখায়।
        fun remainingTo(targetMin: Int): Int {
            val secondsLeft = targetMin * 60 - (nowMin * 60 + now.second)
            return maxOf(1, ceil(secondsLeft / 60.0).toInt())
        }

        return when {
            nowMin < fajr -> {
                val r = remainingTo(fajr)
                WidgetSnapshot(list, null,
                    "এশা চলমান · ফজর শুরু হতে বাকি ${formatRemaining(r)}", r)
            }
            nowMin < sunrise -> current(list, "fajr", "ফজর", remainingTo(sunrise))
            nowMin < dhuhr -> {
                val r = remainingTo(dhuhr)
                WidgetSnapshot(list, null,
                    "যোহর শুরু হতে বাকি ${formatRemaining(r)}", r)
            }
            nowMin < asr -> current(list, "dhuhr", "যোহর", remainingTo(asr))
            nowMin < maghrib -> current(list, "asr", "আসর", remainingTo(maghrib))
            nowMin < isha -> current(list, "maghrib", "মাগরিব", remainingTo(isha))
            else -> current(list, "isha", "এশা", remainingTo(tomorrowFajrMin))
        }
    }

    private fun current(
        list: List<WidgetWaqt>, id: String, name: String, remaining: Int
    ) = WidgetSnapshot(list, id,
        "$name চলমান · শেষ হতে বাকি ${formatRemaining(remaining)}", remaining)

    /** বাংলা অঙ্কে বাকি সময়: "২ ঘণ্টা ১৫ মিনিট" / "২ ঘণ্টা" / "৪৫ মিনিট"। */
    fun formatRemaining(minutes: Int): String {
        val total = maxOf(1, minutes)
        val h = total / 60
        val m = total % 60
        return when {
            h > 0 && m > 0 -> "${TaqwaCalendar.bn(h)} ঘণ্টা ${TaqwaCalendar.bn(m)} মিনিট"
            h > 0 -> "${TaqwaCalendar.bn(h)} ঘণ্টা"
            else -> "${TaqwaCalendar.bn(m)} মিনিট"
        }
    }

    /**
     * পরের মিনিট-সীমানা (+১ সেকেন্ড বাফার) পর্যন্ত মিলিসেকেন্ড।
     * উইজেট প্রতি মিনিটে এই ছন্দে হালনাগাদ হয়, তাই বাকি সময় ও
     * ওয়াক্ত বদল দুটোই মিনিটের মধ্যে ধরা পড়ে।
     */
    fun millisUntilNextMinute(now: LocalDateTime): Long {
        val intoMinute = now.second * 1000L + now.nano / 1_000_000L
        return (60_000L - intoMinute) + 1_000L
    }

    /** সপ্তাহের বার বাংলায় (সোমবার…রবিবার)। */
    fun weekdayBn(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "সোমবার"; 2 -> "মঙ্গলবার"; 3 -> "বুধবার"; 4 -> "বৃহস্পতিবার"
        5 -> "শুক্রবার"; 6 -> "শনিবার"; else -> "রবিবার"
    }

    /** দিনের দৈর্ঘ্য (সূর্যোদয় থেকে সূর্যাস্ত), বাংলা অঙ্কে। */
    fun dayLength(sunrise: String, sunset: String): String {
        val mins = PrayerTimings.minutes(sunset) - PrayerTimings.minutes(sunrise)
        return formatRemaining(maxOf(1, mins))
    }
}
