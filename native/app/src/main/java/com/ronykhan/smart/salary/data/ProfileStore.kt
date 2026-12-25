package com.ronykhan.smart.salary.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * প্রোফাইল/সেটিংস: SharedPreferences (নতুন dependency ছাড়া হালকা)।
 * লগইন টোকেন: AndroidKeyStore AES-GCM দিয়ে এনক্রিপ্ট করে রাখা হয় —
 * EncryptedSharedPreferences/DataStore dependency লাগে না, কম দামের ফোনে হালকা।
 * কোনো পাসওয়ার্ড কখনো সংরক্ষণ করা হয় না।
 */
data class Profile(
    val name: String = "", val ename: String = "", val desig: String = "",
    val employeeCode: String = "", val email: String = "",
    val grade: Int = 3, val monthlyTotal: Double = GRADE_TOTALS[3] ?: 19200.0,
    val shift: String = "General", val username: String = ""
) {
    companion object {
        // বর্তমান অ্যাপের DEFAULT_SALARY_CALC.grades হুবহু
        val GRADE_TOTALS = mapOf(1 to 21500.0, 2 to 20000.0, 3 to 19200.0, 4 to 17000.0, 5 to 9875.0)
    }
}

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("smart_salary_profile", Context.MODE_PRIVATE)

    fun load(): Profile = Profile(
        name = prefs.getString("name", "") ?: "",
        ename = prefs.getString("ename", "") ?: "",
        desig = prefs.getString("desig", "") ?: "",
        employeeCode = prefs.getString("employeeCode", "") ?: "",
        email = prefs.getString("email", "") ?: "",
        grade = prefs.getInt("grade", 3),
        monthlyTotal = prefs.getFloat("monthlyTotal", 19200f).toDouble(),
        shift = prefs.getString("shift", "General") ?: "General",
        username = prefs.getString("username", "") ?: ""
    )

    fun save(p: Profile) = prefs.edit()
        .putString("name", p.name).putString("ename", p.ename).putString("desig", p.desig)
        .putString("employeeCode", p.employeeCode).putString("email", p.email)
        .putInt("grade", p.grade).putFloat("monthlyTotal", p.monthlyTotal.toFloat())
        .putString("shift", p.shift).putString("username", p.username).apply()

    // সেটিংস
    var theme: String
        get() = prefs.getString("theme", "emerald") ?: "emerald"
        set(v) = prefs.edit().putString("theme", v).apply()
    var quranNotif: Boolean
        get() = prefs.getBoolean("quranNotif", true)
        set(v) = prefs.edit().putBoolean("quranNotif", v).apply()
    var hadithNotif: Boolean
        get() = prefs.getBoolean("hadithNotif", true)
        set(v) = prefs.edit().putBoolean("hadithNotif", v).apply()
    var lastSyncAt: String
        get() = prefs.getString("lastSyncAt", "") ?: ""
        set(v) = prefs.edit().putString("lastSyncAt", v).apply()

    // সিঙ্কের জন্য মোছা দিনের তালিকা (deletedKeys): সিঙ্ক সফল হলে সরিয়ে ফেলা হয়,
    // যাতে মোছা রেকর্ড সার্ভার/অন্য ডিভাইস থেকে ফিরে না আসে।
    fun pendingDeletedDays(): Set<String> =
        prefs.getStringSet("deleted_days", emptySet()) ?: emptySet()
    fun addDeletedDay(date: String) =
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() + date).apply()
    fun removeDeletedDay(date: String) =
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() - date).apply()
    fun clearDeletedDays(sent: Set<String>) =
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() - sent).apply()

    // টোকেন (KeyStore-এনক্রিপ্টেড)
    fun saveToken(token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val enc = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("token_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("token_enc", Base64.encodeToString(enc, Base64.NO_WRAP))
            .apply()
    }

    fun token(): String? = try {
        val iv = Base64.decode(prefs.getString("token_iv", null), Base64.NO_WRAP)
        val enc = Base64.decode(prefs.getString("token_enc", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(enc), Charsets.UTF_8)
    } catch (e: Exception) { null }

    fun clearToken() = prefs.edit().remove("token_iv").remove("token_enc").apply()
    val isLoggedIn: Boolean get() = token() != null

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry("ss_token_key", null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder("ss_token_key",
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }
}
