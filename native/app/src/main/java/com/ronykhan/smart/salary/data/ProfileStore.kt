package com.ronykhan.smart.salary.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * প্রোফাইল/সেটিংস: SharedPreferences (নতুন dependency ছাড়া হালকা)।
 * ক্ষেত্রগুলো মূল অ্যাপের profileView (১৭টি) + বেতন কাঠামো (১০টি) হুবহু।
 * লগইন টোকেন: AndroidKeyStore AES-GCM দিয়ে এনক্রিপ্ট করে রাখা হয়।
 * অফলাইন লগইন: মূল অ্যাপের মতো PBKDF2-HMAC-SHA256 hash (পাসওয়ার্ড রাখা হয় না)।
 * পুনরুদ্ধার: মূল অ্যাপের rq_<key> {q,h,hc} SHA-256 hash + lock_<key> lockout।
 */
data class Profile(
    val name: String = "", val ename: String = "", val desig: String = "",
    val employeeCode: String = "", val email: String = "",
    val grade: Int = 3, val monthlyTotal: Double = GRADE_TOTALS[3] ?: 19200.0,
    val shift: String = "General", val username: String = "",
    val company: String = "", val dept: String = "", val doj: String = "",
    val days: String = "", val present: String = "", val div: String = "",
    val sec: String = "", val sub: String = "", val unit: String = "",
    val floor: String = "", val line: String = "",
    val basic: Double = 0.0, val house: Double = 0.0, val medical: Double = 0.0,
    val travel: Double = 0.0, val food: Double = 0.0, val adj: Double = 0.0,
    val attB: Double = 0.0, val shiftB: Double = 0.0,
    val busDed: Double = 0.0, val fundDed: Double = 0.0,
    val festivalBonus: Double = 0.0, val festivalMonths: String = ""
) {
    /** বেতন কাঠামোর যোগফল (মূল ratesOf: basic+house+medical+travel+food+adj) */
    val structureTotal: Double get() = basic + house + medical + travel + food + adj

    companion object {
        val GRADE_TOTALS = mapOf(1 to 21500.0, 2 to 20000.0, 3 to 19200.0, 4 to 17000.0, 5 to 9875.0)
    }
}

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("smart_salary_profile", Context.MODE_PRIVATE)

    fun load(): Profile = Profile(
        name = s("name"), ename = s("ename"), desig = s("desig"),
        employeeCode = s("employeeCode"), email = s("email"),
        grade = prefs.getInt("grade", 3),
        monthlyTotal = prefs.getFloat("monthlyTotal", 19200f).toDouble(),
        shift = prefs.getString("shift", "General") ?: "General",
        username = s("username"),
        company = s("company"), dept = s("dept"), doj = s("doj"),
        days = s("days"), present = s("present"), div = s("div"),
        sec = s("sec"), sub = s("sub"), unit = s("unit"),
        floor = s("floor"), line = s("line"),
        basic = d("basic"), house = d("house"), medical = d("medical"),
        travel = d("travel"), food = d("food"), adj = d("adj"),
        attB = d("attB"), shiftB = d("shiftB"), busDed = d("busDed"),
        fundDed = d("fundDed"), festivalBonus = d("festivalBonus"),
        festivalMonths = s("festivalMonths")
    )

    private fun s(k: String) = prefs.getString(k, "") ?: ""
    private fun d(k: String) = prefs.getFloat(k, 0f).toDouble()

    fun save(p: Profile) = prefs.edit()
        .putString("name", p.name).putString("ename", p.ename).putString("desig", p.desig)
        .putString("employeeCode", p.employeeCode).putString("email", p.email)
        .putInt("grade", p.grade).putFloat("monthlyTotal", p.monthlyTotal.toFloat())
        .putString("shift", p.shift).putString("username", p.username)
        .putString("company", p.company).putString("dept", p.dept).putString("doj", p.doj)
        .putString("days", p.days).putString("present", p.present).putString("div", p.div)
        .putString("sec", p.sec).putString("sub", p.sub).putString("unit", p.unit)
        .putString("floor", p.floor).putString("line", p.line)
        .putFloat("basic", p.basic.toFloat()).putFloat("house", p.house.toFloat())
        .putFloat("medical", p.medical.toFloat()).putFloat("travel", p.travel.toFloat())
        .putFloat("food", p.food.toFloat()).putFloat("adj", p.adj.toFloat())
        .putFloat("attB", p.attB.toFloat()).putFloat("shiftB", p.shiftB.toFloat())
        .putFloat("busDed", p.busDed.toFloat()).putFloat("fundDed", p.fundDed.toFloat())
        .putFloat("festivalBonus", p.festivalBonus.toFloat())
        .putString("festivalMonths", p.festivalMonths).apply()

    /** সার্ভার profile JSON (মূল accts profile আকার) → স্থানীয় Profile-এ মিশিয়ে সংরক্ষণ */
    fun saveFromServerJson(prof: JSONObject, username: String, employeeCode: String): Profile {
        val cur = load()
        val e = prof.optJSONObject("e") ?: JSONObject()
        fun str(k: String, old: String) = prof.optString(k, "").ifEmpty { old }
        fun num(o: JSONObject, k: String, old: Double) =
            if (o.has(k) && !o.isNull(k)) o.optDouble(k, old) else old
        fun intStr(k: String, old: String) =
            prof.opt(k)?.toString()?.takeIf { it != "0" && it != "null" && it.isNotEmpty() } ?: old
        val merged = cur.copy(
            name = str("name", cur.name), ename = str("ename", cur.ename),
            email = str("email", cur.email),
            employeeCode = employeeCode.ifEmpty { str("id", cur.employeeCode) },
            desig = str("desig", cur.desig), company = str("company", cur.company),
            dept = str("dept", cur.dept),
            grade = prof.optString("grade", "").toIntOrNull() ?: cur.grade,
            doj = str("doj", cur.doj), days = intStr("days", cur.days),
            present = intStr("present", cur.present),
            div = str("div", cur.div), sec = str("sec", cur.sec), sub = str("sub", cur.sub),
            unit = str("unit", cur.unit), floor = str("floor", cur.floor),
            line = str("line", cur.line), username = username.ifEmpty { cur.username },
            basic = num(e, "basic", cur.basic), house = num(e, "house", cur.house),
            medical = num(e, "medical", cur.medical), travel = num(e, "travel", cur.travel),
            food = num(e, "food", cur.food), adj = num(prof, "adj", cur.adj),
            attB = num(prof, "attB", cur.attB), shiftB = num(prof, "shiftB", cur.shiftB),
            busDed = num(prof, "busDed", cur.busDed), fundDed = num(prof, "fundDed", cur.fundDed),
            festivalBonus = num(prof, "festivalBonus", cur.festivalBonus),
            festivalMonths = prof.optJSONArray("festivalMonths")?.let { arr ->
                (0 until arr.length()).joinToString(",") { arr.optInt(it).toString() }
            } ?: cur.festivalMonths
        )
        val total = merged.structureTotal
        val out = if (total > 0) merged.copy(monthlyTotal = total) else merged
        save(out)
        rememberAccount(out)
        return out
    }

    /** মূল অ্যাপের profile JSON আকার (পাসওয়ার্ড ছাড়া) — ব্যাকআপ/সিঙ্কের জন্য */
    fun profileJson(p: Profile = load()): JSONObject = JSONObject()
        .put("name", p.name).put("ename", p.ename).put("email", p.email)
        .put("id", p.employeeCode).put("desig", p.desig).put("company", p.company)
        .put("dept", p.dept).put("grade", p.grade).put("doj", p.doj)
        .put("days", p.days.toIntOrNull() ?: 0).put("present", p.present.toIntOrNull() ?: 0)
        .put("div", p.div).put("sec", p.sec).put("sub", p.sub).put("unit", p.unit)
        .put("floor", p.floor).put("line", p.line)
        .put("salaryTotal", p.monthlyTotal).put("pfRate", 7).put("pfDed", p.fundDed)
        .put("otRate", if (p.basic > 0) p.basic / 208 * 2 else 0.0)
        .put("e", JSONObject().put("basic", p.basic).put("house", p.house)
            .put("medical", p.medical).put("travel", p.travel).put("food", p.food))
        .put("adj", p.adj).put("attB", p.attB).put("shiftB", p.shiftB)
        .put("festivalBonus", p.festivalBonus)
        .put("festivalMonths", JSONArray(p.festivalMonths.split(",")
            .mapNotNull { it.trim().toIntOrNull() }))
        .put("busDed", p.busDed).put("fundDed", p.fundDed).put("hist", JSONArray())

    // ===== সেটিংস =====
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
    var lastBackupAt: String
        get() = prefs.getString("bk_at", "") ?: ""
        set(v) = prefs.edit().putString("bk_at", v).apply()
    var backgroundPattern: String
        get() = prefs.getString("ss_background_pattern", "emerald") ?: "emerald"
        set(v) = prefs.edit().putString("ss_background_pattern", v).apply()
    var backgroundDesign: String
        get() = prefs.getString("ss-bg-design", "emerald") ?: "emerald"
        set(v) = prefs.edit().putString("ss-bg-design", v).apply()
    var photoUri: String
        get() = prefs.getString("photo_uri", "") ?: ""
        set(v) = prefs.edit().putString("photo_uri", v).apply()
    var idCardUri: String
        get() = prefs.getString("idcard_uri", "") ?: ""
        set(v) = prefs.edit().putString("idcard_uri", v).apply()
    var pendingRestoreDaysJson: String
        get() = prefs.getString("pending_restore_days", "") ?: ""
        set(v) = prefs.edit().putString("pending_restore_days", v).apply()

    // ===== একাধিক হিসাব (মূল একাউন্ট পরিচালনা শিট) =====
    fun knownAccounts(): List<JSONObject> = try {
        val arr = JSONArray(prefs.getString("known_accounts", "[]"))
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    } catch (e: Exception) { emptyList() }

    fun rememberAccount(p: Profile) {
        if (p.username.isBlank()) return
        val old = knownAccounts().firstOrNull {
            it.optString("username").equals(p.username, ignoreCase = true)
        } ?: JSONObject()
        val entry = JSONObject(old.toString())
            .put("username", p.username).put("name", p.name)
            .put("desig", p.desig).put("employeeCode", p.employeeCode)
            .put("profile", profileJson(p))
        // Token is already AES-GCM encrypted with Android Keystore. Cache ciphertext only;
        // never store the password or plaintext bearer token in known_accounts.
        val iv = prefs.getString("token_iv", null)
        val enc = prefs.getString("token_enc", null)
        if (!iv.isNullOrBlank() && !enc.isNullOrBlank()) {
            entry.put("token_iv", iv).put("token_enc", enc)
                .put("sess_exp", prefs.getLong("sess_exp", 0L))
        }
        val list = knownAccounts().filter {
            !it.optString("username").equals(p.username, ignoreCase = true)
        } + entry
        prefs.edit().putString("known_accounts", JSONArray(list).toString()).apply()
    }

    /** বর্তমান অ্যাকাউন্টের encrypted session ও profile snapshot স্থানীয় তালিকায় রাখে। */
    fun rememberCurrentAccountSession() {
        val current = load()
        if (current.username.isNotBlank()) rememberAccount(current)
    }

    /** সফল authentication-এর পরেই profile context বদলায়; failed login পুরোনো profile অক্ষত রাখে। */
    fun prepareLogin(username: String) {
        val target = username.trim().lowercase()
        if (load().username.isNotBlank() && !load().username.equals(target, ignoreCase = true))
            clearProfileFields()
        prefs.edit().putString("username", target).apply()
    }

    fun restoreAccountProfile(username: String): Boolean {
        val entry = knownAccounts().firstOrNull {
            it.optString("username").equals(username, ignoreCase = true)
        } ?: return false
        val profile = entry.optJSONObject("profile") ?: return false
        clearProfileFields()
        saveFromServerJson(profile, username, entry.optString("employeeCode"))
        return true
    }

    fun clearCachedAccountSession(username: String) {
        val list = knownAccounts().map { entry ->
            if (entry.optString("username").equals(username, ignoreCase = true)) {
                val copy = JSONObject(entry.toString())
                copy.remove("token_iv"); copy.remove("token_enc"); copy.remove("sess_exp")
                copy
            } else entry
        }
        prefs.edit().putString("known_accounts", JSONArray(list).toString()).apply()
    }

    private fun clearProfileFields() {
        prefs.edit().remove("name").remove("ename").remove("desig")
            .remove("employeeCode").remove("email").remove("grade").remove("monthlyTotal")
            .remove("shift").remove("username").remove("company").remove("dept").remove("doj")
            .remove("days").remove("present").remove("div").remove("sec").remove("sub")
            .remove("unit").remove("floor").remove("line").remove("basic").remove("house")
            .remove("medical").remove("travel").remove("food").remove("adj").remove("attB")
            .remove("shiftB").remove("busDed").remove("fundDed").remove("festivalBonus")
            .remove("festivalMonths").apply()
    }

    /** আগে এই ফোনে লগইন করা অ্যাকাউন্টে পাসওয়ার্ড ছাড়াই encrypted session দিয়ে ফেরে। */
    fun activateAccount(username: String): Boolean {
        val entry = knownAccounts().firstOrNull {
            it.optString("username").equals(username, ignoreCase = true)
        } ?: return false
        val expiry = entry.optLong("sess_exp", 0L)
        if (expiry <= System.currentTimeMillis()) return false
        val iv = entry.optString("token_iv")
        val enc = entry.optString("token_enc")
        val profile = entry.optJSONObject("profile") ?: return false
        if (iv.isBlank() || enc.isBlank()) return false
        prefs.edit().putString("token_iv", iv).putString("token_enc", enc)
            .putLong("sess_exp", expiry).apply()
        if (token().isNullOrBlank()) {
            clearToken()
            return false
        }
        clearProfileFields()
        saveFromServerJson(profile, username, entry.optString("employeeCode"))
        return true
    }

    fun forgetAccount(username: String) {
        val list = knownAccounts().filter { it.optString("username") != username }
        prefs.edit().putString("known_accounts", JSONArray(list).toString()).apply()
    }

    // ===== সিঙ্কের মোছা দিন =====
    fun pendingDeletedDays(): Set<String> =
        prefs.getStringSet("deleted_days", emptySet()) ?: emptySet()
    fun addDeletedDay(date: String) =
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() + date).apply()
    fun removeDeletedDay(date: String) =
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() - date).apply()
    fun clearDeletedDays(sent: Set<String>) =
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() - sent).apply()

    // ===== টোকেন ও সেশন (মূল sess: মনে রাখুন = ৩০ দিন) =====
    fun saveToken(token: String, rememberDays: Int = 30) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val enc = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("token_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("token_enc", Base64.encodeToString(enc, Base64.NO_WRAP))
            .putLong("sess_exp", System.currentTimeMillis() + rememberDays * 24L * 3600_000)
            .apply()
    }

    fun token(): String? {
        val exp = prefs.getLong("sess_exp", 0L)
        if (exp in 1 until System.currentTimeMillis()) return null
        return try {
            val iv = Base64.decode(prefs.getString("token_iv", null), Base64.NO_WRAP)
            val enc = Base64.decode(prefs.getString("token_enc", null), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(enc), Charsets.UTF_8)
        } catch (e: Exception) { null }
    }

    fun clearToken() = prefs.edit().remove("token_iv").remove("token_enc")
        .remove("sess_exp").apply()
    val isLoggedIn: Boolean get() = token() != null

    // ===== অফলাইন লগইন credential (মূল offline_credential_<key>) =====
    fun saveOfflineCredential(username: String, password: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(password, salt, OFFLINE_ITERATIONS)
        prefs.edit()
            .putString("offline_user", username.lowercase())
            .putString("offline_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("offline_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt("offline_iter", OFFLINE_ITERATIONS).apply()
    }

    fun verifyOfflineLogin(username: String, password: String): Boolean = try {
        if (prefs.getString("offline_user", "") != username.lowercase()) false
        else {
            val salt = Base64.decode(prefs.getString("offline_salt", null), Base64.NO_WRAP)
            val expected = Base64.decode(prefs.getString("offline_hash", null), Base64.NO_WRAP)
            val actual = pbkdf2(password, salt, prefs.getInt("offline_iter", OFFLINE_ITERATIONS))
            MessageDigest.isEqual(expected, actual)
        }
    } catch (e: Exception) { false }

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, 256)).encoded

    // ===== পাসওয়ার্ড পুনরুদ্ধার (মূল rq_<key> ও lock_<key>) =====
    fun saveRecovery(question: String, answer: String, code: String) {
        prefs.edit().putString("rq_q", question)
            .putString("rq_h", sha256(answer.trim().lowercase()))
            .putString("rq_hc", sha256(normCode(code))).apply()
    }

    val recoveryQuestion: String? get() = prefs.getString("rq_q", null)

    fun verifyRecovery(input: String): Boolean {
        val h = prefs.getString("rq_h", null); val hc = prefs.getString("rq_hc", null)
        return (h != null && sha256(input.trim().lowercase()) == h) ||
            (hc != null && sha256(normCode(input)) == hc)
    }

    fun recoveryLockMinutesLeft(): Int {
        val until = prefs.getLong("lock_until", 0L)
        val left = until - System.currentTimeMillis()
        return if (left > 0) kotlin.math.ceil(left / 60000.0).toInt() else 0
    }

    fun recoveryFailedAttempt(): Boolean {
        val n = prefs.getInt("lock_n", 0) + 1
        return if (n >= 5) {
            prefs.edit().putInt("lock_n", 0)
                .putLong("lock_until", System.currentTimeMillis() + 10 * 60000).apply()
            true
        } else {
            prefs.edit().putInt("lock_n", n).putLong("lock_until", 0).apply()
            false
        }
    }

    fun recoveryResetLock() = prefs.edit().putInt("lock_n", 0).putLong("lock_until", 0).apply()

    companion object {
        const val OFFLINE_ITERATIONS = 210000
        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        fun normCode(t: String) = t.uppercase().replace(Regex("[^A-Z0-9]"), "")
        fun genRecoveryCode(): String {
            val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
            val rnd = SecureRandom()
            val raw = (1..12).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
            return raw.chunked(4).joinToString("-")
        }
    }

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
