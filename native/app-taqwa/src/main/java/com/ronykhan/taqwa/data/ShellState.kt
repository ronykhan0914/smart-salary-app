package com.ronykhan.taqwa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** থিম পছন্দ — অনুমোদিত ডিজাইন অনুযায়ী লাইট / ডার্ক / সিস্টেম (ডিফল্ট সিস্টেম)। */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/**
 * খোলসের (শুরুর ইন্টারফেস, হোম, আমি) নিজস্ব অবস্থা — ফোনের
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

    var lastPhoneBackupAt by mutableStateOf(prefs.getLong("last_phone_backup_at", 0L))
        private set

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
    }

    /** [exportJson]-এর তথ্য ফেরত আনা; ভুল/অন্য অ্যাপের ফাইল হলে false। */
    fun importJson(json: JSONObject): Boolean {
        if (json.optString("app") != "taqwa" || json.optString("kind") != "shell") return false
        setUserName(json.optString("userName", userName))
        googleEmail = json.optString("googleEmail", googleEmail)
        prefs.edit().putString("google_email", googleEmail).apply()
        runCatching { ThemeMode.valueOf(json.optString("themeMode", "SYSTEM")) }
            .getOrNull()?.let { setThemeMode(it) }
        return true
    }

    /** সব খোলস-তথ্য মুছে প্রথমবারের অবস্থায় ফেরা (নামাজের হিসাব feature অংশে আলাদা)। */
    fun clearAll() {
        prefs.edit().clear().apply()
        onboarded = false
        themeMode = ThemeMode.SYSTEM
        userName = ""; userPhotoUri = ""; googleEmail = ""
        lastPhoneBackupAt = 0L
    }

    companion object {
        const val PREFS_NAME = "taqwa_shell"
    }
}
