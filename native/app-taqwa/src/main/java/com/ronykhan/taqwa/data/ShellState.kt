package com.ronykhan.taqwa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.time.LocalDate

/** থিম পছন্দ — অনুমোদিত ডিজাইন অনুযায়ী লাইট / ডার্ক / সিস্টেম (ডিফল্ট সিস্টেম)। */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/**
 * খোলসের (শুরুর ইন্টারফেস, হোম, লক্ষ্য, আমি) নিজস্ব অবস্থা — ফোনের
 * SharedPreferences-এ থাকে, অফলাইনে চলে। নামাজের হিসাব/অবস্থান/অ্যালার্মের
 * তথ্য feature অংশের TaqwaStore/Room-এ থাকে, এখানে নয়।
 * এখানে মাজহাব সেটিংস নেই (মালিকের নির্দেশ); সম্পাদকের পরিচয়ও নেই
 * (সম্পাদক শুধু শুরুর ইন্টারফেসে)।
 */
class ShellState(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** প্রথমবারের সম্মতি/লগইন প্যানেল পার হয়েছে কি না। */
    var onboarded by mutableStateOf(prefs.getBoolean("onboarded", false))
        private set

    var themeMode by mutableStateOf(
        runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM") }
            .getOrDefault(ThemeMode.SYSTEM)
    )
        private set

    /** ব্যবহারকারীর নিজের নাম ও ছবি (সম্পাদকের নয়)। */
    var userName by mutableStateOf(prefs.getString("user_name", "") ?: "")
        private set
    var userPhotoUri by mutableStateOf(prefs.getString("user_photo_uri", "") ?: "")
        private set
    var googleEmail by mutableStateOf(prefs.getString("google_email", "") ?: "")
        private set

    var notifications by mutableStateOf(prefs.getBoolean("notifications", true))
        private set
    var dailyQuran by mutableStateOf(prefs.getBoolean("daily_quran", true))
        private set
    var dailyHadith by mutableStateOf(prefs.getBoolean("daily_hadith", true))
        private set
    var alarmSound by mutableStateOf(prefs.getBoolean("alarm_sound", true))
        private set
    var vibration by mutableStateOf(prefs.getBoolean("vibration", true))
        private set
    var offlineMode by mutableStateOf(prefs.getBoolean("offline_mode", true))
        private set
    var autoBackup by mutableStateOf(prefs.getBoolean("auto_backup", false))
        private set

    /** লেখার আকার ৯০–১২০%। */
    var fontScalePercent by mutableStateOf(prefs.getInt("font_scale", 100).coerceIn(90, 120))
        private set

    /** ভাষা পছন্দ: bn / en / ar (ইন্টারফেসের ভাষা বদল এখনো বাকি — ঘাটতি তালিকায়)। */
    var language by mutableStateOf(prefs.getString("language", "bn") ?: "bn")
        private set

    var lastPhoneBackupAt by mutableStateOf(prefs.getLong("last_phone_backup_at", 0L))
        private set

    // ---- লক্ষ্য পেজ (আজকের গণনা; তারিখ বদলালে নতুন দিন) ----
    private val todayKey: String get() = LocalDate.now().toString()

    var goalNamaz by mutableStateOf(goalToday("namaz"))
        private set
    var goalZikir by mutableStateOf(goalToday("zikir"))
        private set
    var goalQuranPages by mutableStateOf(goalToday("quran_pages"))
        private set
    var goalDurud by mutableStateOf(goalToday("durud"))
        private set

    private fun goalToday(key: String): Int =
        if (prefs.getString("goal_date", "") == todayKey) prefs.getInt("goal_$key", 0) else 0

    fun setGoal(key: String, value: Int) {
        val v = value.coerceAtLeast(0)
        prefs.edit().putString("goal_date", todayKey).putInt("goal_$key", v).apply()
        when (key) {
            "namaz" -> goalNamaz = v
            "zikir" -> goalZikir = v
            "quran_pages" -> goalQuranPages = v
            "durud" -> goalDurud = v
        }
        // সাপ্তাহিক চার্টের জন্য আজকের শতাংশ রেখে দেওয়া
        prefs.edit().putInt("goal_hist_$todayKey", goalPercent()).apply()
    }

    /** আজকের লক্ষ্যের সামগ্রিক শতাংশ (৪ লক্ষ্যের গড়, প্রতিটি সর্বোচ্চ ১০০%)। */
    fun goalPercent(): Int {
        fun part(done: Int, target: Int) = (done.toFloat() / target).coerceIn(0f, 1f)
        val avg = (part(goalNamaz, 5) + part(goalZikir, 100) +
            part(goalQuranPages, 4) + part(goalDurud, 50)) / 4f
        return (avg * 100).toInt()
    }

    /** শেষ ৭ দিনের শতাংশ (আজসহ), পুরোনো থেকে নতুন। */
    fun weeklyGoalPercents(): List<Int> {
        val today = LocalDate.now()
        return (6 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            if (back == 0) goalPercent()
            else prefs.getInt("goal_hist_$date", 0).coerceIn(0, 100)
        }
    }

    fun markOnboarded() {
        onboarded = true
        prefs.edit().putBoolean("onboarded", true).apply()
    }

    fun setThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setUserName(name: String) {
        userName = name
        prefs.edit().putString("user_name", name).apply()
    }

    fun setUserPhotoUri(uri: String) {
        userPhotoUri = uri
        prefs.edit().putString("user_photo_uri", uri).apply()
    }

    fun setGoogleAccount(name: String, email: String, photoUri: String) {
        googleEmail = email
        prefs.edit().putString("google_email", email).apply()
        if (name.isNotBlank() && userName.isBlank()) setUserName(name)
        if (photoUri.isNotBlank() && userPhotoUri.isBlank()) setUserPhotoUri(photoUri)
    }

    fun setNotifications(v: Boolean) = saveBool("notifications", v) { notifications = v }
    fun setDailyQuran(v: Boolean) = saveBool("daily_quran", v) { dailyQuran = v }
    fun setDailyHadith(v: Boolean) = saveBool("daily_hadith", v) { dailyHadith = v }
    fun setAlarmSound(v: Boolean) = saveBool("alarm_sound", v) { alarmSound = v }
    fun setVibration(v: Boolean) = saveBool("vibration", v) { vibration = v }
    fun setOfflineMode(v: Boolean) = saveBool("offline_mode", v) { offlineMode = v }
    fun setAutoBackup(v: Boolean) = saveBool("auto_backup", v) { autoBackup = v }

    private inline fun saveBool(key: String, v: Boolean, update: () -> Unit) {
        update()
        prefs.edit().putBoolean(key, v).apply()
    }

    fun setFontScalePercent(v: Int) {
        fontScalePercent = v.coerceIn(90, 120)
        prefs.edit().putInt("font_scale", fontScalePercent).apply()
    }

    fun setLanguage(v: String) {
        language = v
        prefs.edit().putString("language", v).apply()
    }

    fun markPhoneBackupNow() {
        lastPhoneBackupAt = System.currentTimeMillis()
        prefs.edit().putLong("last_phone_backup_at", lastPhoneBackupAt).apply()
    }

    /** খোলসের তথ্য JSON (ফোনে ব্যাকআপের খোলস-অংশ; নামাজের হিসাব feature ব্যাকআপে)। */
    fun exportJson(): JSONObject = JSONObject().apply {
        put("app", "taqwa")
        put("kind", "shell")
        put("version", 1)
        put("userName", userName)
        put("googleEmail", googleEmail)
        put("themeMode", themeMode.name)
        put("notifications", notifications)
        put("dailyQuran", dailyQuran)
        put("dailyHadith", dailyHadith)
        put("alarmSound", alarmSound)
        put("vibration", vibration)
        put("offlineMode", offlineMode)
        put("autoBackup", autoBackup)
        put("fontScalePercent", fontScalePercent)
        put("language", language)
        put("goalDate", prefs.getString("goal_date", "") ?: "")
        put("goalNamaz", goalNamaz)
        put("goalZikir", goalZikir)
        put("goalQuranPages", goalQuranPages)
        put("goalDurud", goalDurud)
    }

    /** [exportJson]-এর তথ্য ফেরত আনা; ভুল/অন্য অ্যাপের ফাইল হলে false। */
    fun importJson(json: JSONObject): Boolean {
        if (json.optString("app") != "taqwa" || json.optString("kind") != "shell") return false
        setUserName(json.optString("userName", userName))
        googleEmail = json.optString("googleEmail", googleEmail)
        prefs.edit().putString("google_email", googleEmail).apply()
        runCatching { ThemeMode.valueOf(json.optString("themeMode", "SYSTEM")) }
            .getOrNull()?.let { setThemeMode(it) }
        setNotifications(json.optBoolean("notifications", notifications))
        setDailyQuran(json.optBoolean("dailyQuran", dailyQuran))
        setDailyHadith(json.optBoolean("dailyHadith", dailyHadith))
        setAlarmSound(json.optBoolean("alarm_sound", alarmSound))
        setVibration(json.optBoolean("vibration", vibration))
        setOfflineMode(json.optBoolean("offline_mode", offlineMode))
        setAutoBackup(json.optBoolean("auto_backup", autoBackup))
        setFontScalePercent(json.optInt("fontScalePercent", fontScalePercent))
        setLanguage(json.optString("language", language))
        prefs.edit().putString("goal_date", json.optString("goalDate", "")).apply()
        goalNamaz = goalToday("namaz"); goalZikir = goalToday("zikir")
        goalQuranPages = goalToday("quran_pages"); goalDurud = goalToday("durud")
        if (json.optString("goalDate") == todayKey) {
            setGoal("namaz", json.optInt("goalNamaz", 0))
            setGoal("zikir", json.optInt("goalZikir", 0))
            setGoal("quran_pages", json.optInt("goalQuranPages", 0))
            setGoal("durud", json.optInt("goalDurud", 0))
        }
        return true
    }

    /** সব খোলস-তথ্য মুছে প্রথমবারের অবস্থায় ফেরা (নামাজের হিসাব feature অংশে আলাদা)। */
    fun clearAll() {
        prefs.edit().clear().apply()
        onboarded = false
        themeMode = ThemeMode.SYSTEM
        userName = ""; userPhotoUri = ""; googleEmail = ""
        notifications = true; dailyQuran = true; dailyHadith = true
        alarmSound = true; vibration = true; offlineMode = true; autoBackup = false
        fontScalePercent = 100; language = "bn"; lastPhoneBackupAt = 0L
        goalNamaz = 0; goalZikir = 0; goalQuranPages = 0; goalDurud = 0
    }

    companion object {
        const val PREFS_NAME = "taqwa_shell"
    }
}
