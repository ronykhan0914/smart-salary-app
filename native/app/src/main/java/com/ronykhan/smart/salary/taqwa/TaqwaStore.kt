package com.ronykhan.smart.salary.taqwa

import android.content.Context

/**
 * তাকওয়া সেটিংস — বর্তমান অ্যাপের ss_prayer05_calc_v1 ও namaz_location হুবহু ধাঁচে।
 * ডিফল্ট অবস্থান ঢাকা (ব্যবহারকারী GPS/হাতে বদলাতে পারবেন)।
 */
class TaqwaStore(context: Context) {
    private val prefs = context.getSharedPreferences("smart_salary_taqwa", Context.MODE_PRIVATE)

    var lat: Double
        get() = prefs.getFloat("lat", 23.8103f).toDouble()
        set(v) = prefs.edit().putFloat("lat", v.toFloat()).apply()
    var lon: Double
        get() = prefs.getFloat("lon", 90.4125f).toDouble()
        set(v) = prefs.edit().putFloat("lon", v.toFloat()).apply()
    var placeName: String
        get() = prefs.getString("place", "ঢাকা (ডিফল্ট)") ?: "ঢাকা (ডিফল্ট)"
        set(v) = prefs.edit().putString("place", v).apply()
    var method: Int
        get() = prefs.getInt("method", 1)
        set(v) = prefs.edit().putInt("method", v).apply()
    var school: Int // 1 হানাফি, 0 শাফেয়ি
        get() = prefs.getInt("school", 1)
        set(v) = prefs.edit().putInt("school", v).apply()

    fun offset(prayerKey: String): Int = prefs.getInt("offset_$prayerKey", 0)
    fun setOffset(prayerKey: String, value: Int) =
        prefs.edit().putInt("offset_$prayerKey", value.coerceIn(-15, 15)).apply()
    fun offsets(): Map<String, Int> = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
        .associateWith { offset(it) }

    // অ্যালার্ম: বর্তমান অ্যাপে ওয়াক্তের অ্যালার্ম ডিফল্ট চালু, ওয়াক্তের ৫ মিনিট পরে
    fun alarmEnabled(prayerId: String): Boolean = prefs.getBoolean("alarm_$prayerId", true)
    fun setAlarmEnabled(prayerId: String, on: Boolean) =
        prefs.edit().putBoolean("alarm_$prayerId", on).apply()
    var alarmDelayAfter: Int
        get() = prefs.getInt("alarm_delay", 5)
        set(v) = prefs.edit().putInt("alarm_delay", v).apply()

    fun timingsToday(): PrayerTimings = PrayerTimes.calculate(
        java.time.LocalDate.now(), lat, lon, method, school, offsets())
}
