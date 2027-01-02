package com.ronykhan.smart.salary.migration

import android.content.Context
import com.ronykhan.smart.salary.data.AppDatabase
import com.ronykhan.smart.salary.data.Profile
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.data.PrayerRecord
import com.ronykhan.smart.salary.data.QadaRecord
import com.ronykhan.smart.salary.sync.SyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One-time, same-package import from the existing Capacitor Smart Salary app. */
object MigrationImporter {
    private const val FORMAT = "smart-salary-native-migration"
    private const val PREFS = "smart_salary_native_migration"

    suspend fun importBeforeFirstNativeLaunch(
        context: Context, db: AppDatabase, profileStore: ProfileStore
    ): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val source = java.io.File(context.filesDir, "native-migration/snapshot.json")
        if (!source.isFile) return@withContext false
        val root = runCatching { JSONObject(source.readText(Charsets.UTF_8)) }
            .getOrElse { return@withContext false }
        if (root.optString("format") != FORMAT || root.optInt("version") != 1)
            return@withContext false
        val accounts = root.optJSONArray("accounts") ?: return@withContext false
        if (accounts.length() == 0 || accounts.length() > 50) return@withContext false

        val names = mutableListOf<String>()
        for (i in 0 until accounts.length()) {
            val item = accounts.optJSONObject(i) ?: continue
            val username = item.optString("user").trim()
            if (username.isBlank()) continue
            if (!prefs.edit().putString(accountKey(username), item.toString()).commit())
                return@withContext false
            names.add(username)
        }
        if (names.isEmpty()) return@withContext false
        val requested = root.optString("activeAccount").trim()
        val active = requested.takeIf { it in names } ?: names.first()
        prefs.edit().putString("imported_account_names", JSONArray(names).toString())
            .putString("active_imported_account", active).putBoolean("snapshot_indexed", true)
            .commit()
        importAccount(context, db, profileStore, active)
    }

    suspend fun importAccount(
        context: Context, db: AppDatabase, profileStore: ProfileStore, username: String
    ): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(accountKey(username), null) ?: return@withContext false
        val item = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext false
        if (item.optString("user") != username) return@withContext false

        // প্রতিবার account switch-এ সেই account-এর legacy salary data সক্রিয় Native SalaryStore-এ বসে।
        restoreLegacySalaryPayload(context, username, item)
        if (prefs.getBoolean(importedKey(username), false)) return@withContext true

        val p = item.optJSONObject("profile")
        if (p != null) {
            val earnings = p.optJSONObject("e") ?: JSONObject()
            fun str(key: String) = p.optString(key, "")
            fun num(key: String) = if (earnings.has(key) && !earnings.isNull(key)) earnings.optDouble(key, 0.0) else p.optDouble(key, 0.0)
            val profile = Profile(
                name = str("name"), ename = str("ename"), desig = str("desig"),
                employeeCode = str("employeeCode").ifEmpty { str("id") },
                email = str("email"), grade = str("grade").toIntOrNull() ?: 3,
                monthlyTotal = num("monthlyTotal").takeIf { it > 0 }
                    ?: num("salary").takeIf { it > 0 }
                    ?: (num("basic") + num("house") + num("medical") + num("travel") + num("food") + p.optDouble("adj", 0.0)).takeIf { it > 0 }
                    ?: 19200.0,
                shift = str("shift").ifEmpty { "General" }, username = username,
                company = str("company"), dept = str("dept"), doj = str("doj"),
                days = str("days"), present = str("present"), div = str("div"),
                sec = str("sec"), sub = str("sub"), unit = str("unit"),
                floor = str("floor"), line = str("line"),
                basic = num("basic"), house = num("house"), medical = num("medical"),
                travel = num("travel"), food = num("food"), adj = num("adj"),
                attB = num("attB"), shiftB = num("shiftB"), busDed = num("busDed"),
                fundDed = num("fundDed"), festivalBonus = num("festivalBonus"),
                festivalMonths = p.optJSONArray("festivalMonths")?.let { a ->
                    (0 until a.length()).joinToString(",") { a.optString(it) }
                } ?: str("festivalMonths")
            )
            profileStore.save(profile)
            profileStore.rememberAccount(profile)
            if (profileStore.activeAccount.isBlank()) profileStore.saveSession(username)
        }

        val dayArray = item.optJSONArray("day") ?: JSONArray()
        SyncManager.parseDayPayload(dayArray).forEach { record ->
            db.dailyRecordDao().upsert(record.copy(accountKey = username))
        }

        // Preserve every remaining legacy payload privately until its native UI mapping is verified.
        val safeName = username.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        val archive = context.getSharedPreferences("smart_salary_migration_archive_$safeName",
            Context.MODE_PRIVATE)
        val editor = archive.edit()
        listOf("rec", "leave", "fund", "calendarHolidays", "salarySettings",
            "slipTheme", "backgroundPattern", "idCard", "photo").forEach { key ->
            if (item.has(key) && !item.isNull(key)) editor.putString(key, item.opt(key).toString())
        }
        if (!editor.commit()) return@withContext false

        val namaz = item.optJSONObject("namaz")
        val prayerDays = namaz?.optJSONObject("days")
        if (prayerDays != null) {
            val dates = prayerDays.keys()
            while (dates.hasNext()) {
                val date = dates.next()
                val day = prayerDays.optJSONObject(date) ?: continue
                val prayers = day.optJSONObject("prayers") ?: continue
                val prayerIds = prayers.keys()
                while (prayerIds.hasNext()) {
                    val prayerId = prayerIds.next()
                    val prayer = prayers.optJSONObject(prayerId) ?: continue
                    db.prayerDao().upsert(PrayerRecord(
                        date = date, prayerId = prayerId,
                        sunnah = prayer.optBoolean("sunnah"), fard = prayer.optBoolean("fard"),
                        nafl = prayer.optBoolean("nafl"), location = prayer.optString("location"),
                        method = prayer.optString("method"), accountKey = username
                    ))
                }
            }
        }
        val qada = namaz?.optJSONArray("qada") ?: JSONArray()
        for (i in 0 until qada.length()) {
            val q = qada.optJSONObject(i) ?: continue
            db.prayerDao().addQada(QadaRecord(
                prayerId = q.optString("prayerId"), prayerName = q.optString("prayerName"),
                originalDate = q.optString("originalDate"),
                status = q.optString("status", "pending"),
                completed = q.optString("completed").takeIf { it.isNotBlank() }, accountKey = username
            ))
        }
        prefs.edit().putBoolean(importedKey(username), true).commit()
    }


    /** rec_/leave_/sal_ তথ্য Native SalaryStore-এ মেশায় এবং account অনুযায়ী snapshot রাখে। */
    private fun restoreLegacySalaryPayload(context: Context, username: String, item: JSONObject) {
        val safeName = username.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        val prefs = context.getSharedPreferences("smart_salary_salary", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        val settings = item.optJSONObject("salarySettings") ?: JSONObject()
        val earnings = settings.optJSONObject("e") ?: JSONObject()
        val structure = JSONObject()
            .put("basic", earnings.optDouble("basic", 0.0))
            .put("house", earnings.optDouble("house", 0.0))
            .put("medical", earnings.optDouble("medical", 0.0))
            .put("travel", earnings.optDouble("travel", 0.0))
            .put("food", earnings.optDouble("food", 0.0))
            .put("adj", settings.optDouble("adj", 0.0))
            .put("attB", settings.optDouble("attB", 0.0))
            .put("shiftB", settings.optDouble("shiftB", 0.0))
            .put("festivalBonus", settings.optDouble("festivalBonus", 0.0))
            .put("festivalMonths", settings.optString("festivalMonths", ""))
            .put("fundDed", settings.optDouble("fundDed", 0.0))
            .put("busDed", settings.optDouble("busDed", 0.0))
        settings.optJSONArray("nightTiffinRules")?.let { structure.put("nightTiffinRules", it) }
        editor.putString("legacy_snapshot_$safeName", item.toString())
        if (settings.length() > 0) editor.putString("structure", structure.toString())
        item.optJSONArray("rec")?.let { editor.putString("monthly_records", it.toString()) }
        item.optJSONArray("leave")?.let { editor.putString("leave_records", it.toString()) }
        item.optString("slipTheme").takeIf { it.isNotBlank() }?.let { editor.putString("slip_theme", it) }
        editor.commit()
    }

    private fun accountKey(username: String) =
        "account_payload_" + username.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
    private fun importedKey(username: String) =
        "account_imported_" + username.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
}
