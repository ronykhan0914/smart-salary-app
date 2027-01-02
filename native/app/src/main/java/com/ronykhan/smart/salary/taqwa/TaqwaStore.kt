package com.ronykhan.smart.salary.taqwa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * তাকওয়া সেটিংস ও তথ্য — মূল অ্যাপের namaz_location, ss_prayer05_calc_v1,
 * ss_prayer05_alarm_v1, store.goals, store.ramadanPlan, namaz_mosques,
 * ss_talim_history/read_state ও ss_daily_quran_archive-এর Native রূপ।
 * (Room-এ নতুন টেবিল যোগ করা যায়নি — AppDatabase অন্য ফাইলে; তাই
 * SharedPreferences-এ একই কাঠামোতে সংরক্ষণ।)
 * ডিফল্ট অবস্থান ঢাকা (ব্যবহারকারী GPS/তালিকা থেকে বদলাতে পারবেন)।
 */
class TaqwaStore(private val context: Context) {
    /** সক্রিয় account (Room রেকর্ড আলাদা রাখতে) */
    val activeAccount: String
        get() = context.getSharedPreferences(
            "smart_salary_profile", Context.MODE_PRIVATE)
            .getString("active_account", "") ?: ""

    /**
     * Account isolation (মূল namaz_location_<cur> / ss_prayer05_alarm_v1_<cur>
     * হুবহু ধারণা): সক্রিয় account অনুযায়ী আলাদা prefs ফাইল। account বদলালে
     * একই instance-ও নতুন account-এর ফাইল পড়ে (getter)। পুরোনো একক ফাইলের
     * তথ্য প্রথম সক্রিয় account-ই উত্তরাধিকার পায় (legacy claim), অন্য
     * account-এ তা ছড়ায় না।
     */
    private val prefs: android.content.SharedPreferences
        get() {
            val active = context.getSharedPreferences(
                "smart_salary_profile", Context.MODE_PRIVATE)
                .getString("active_account", "") ?: ""
            if (active.isBlank())
                return context.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)
            val file = "smart_salary_taqwa_" +
                active.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
            val scoped = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            claimLegacy(active, scoped)
            return scoped
        }

    private fun claimLegacy(active: String,
                            scoped: android.content.SharedPreferences) {
        synchronized(claimedAccounts) {
            if (active in claimedAccounts) return
            claimedAccounts.add(active)
            val profilePrefs = context.getSharedPreferences(
                "smart_salary_profile", Context.MODE_PRIVATE)
            if (profilePrefs.getString("taqwa_legacy_claimed_by", null) != null)
                return
            val legacy = context.getSharedPreferences(
                LEGACY_FILE, Context.MODE_PRIVATE)
            if (legacy.all.isEmpty() || scoped.all.isNotEmpty()) {
                profilePrefs.edit()
                    .putString("taqwa_legacy_claimed_by", active).apply()
                return
            }
            val editor = scoped.edit()
            for ((key, value) in legacy.all) {
                when (value) {
                    is String -> editor.putString(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Set<*> -> editor.putStringSet(key,
                        value.filterIsInstance<String>().toSet())
                }
            }
            editor.apply()
            profilePrefs.edit()
                .putString("taqwa_legacy_claimed_by", active).apply()
        }
    }

    companion object {
        private const val LEGACY_FILE = "smart_salary_taqwa"
        private val claimedAccounts = mutableSetOf<String>()

        /**
         * পুরোনো WebView-এর account-scoped তাকওয়া সেটিংস Native preference
         * schema-তে স্থানান্তর করে। মূল snapshot অক্ষত রেখে পরিচিত fields-ও
         * Native UI-তে ব্যবহারযোগ্য করে।
         */
        fun importLegacySnapshot(
            context: Context,
            username: String,
            settings: JSONObject,
            namaz: JSONObject,
            exportedAt: String
        ) {
            if (username.isBlank()) return
            val file = "smart_salary_taqwa_" +
                username.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
            val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            val location = settings.optJSONObject("location") ?: JSONObject()
            if (location.has("lat")) editor.putFloat("lat", location.optDouble("lat").toFloat())
            if (location.has("lon")) editor.putFloat("lon", location.optDouble("lon").toFloat())
            editor.putString("place", location.optString("place", "ঢাকা (ডিফল্ট)"))
                .putString("loc_countryCode", location.optString("countryCode", "BD"))
                .putString("loc_country", location.optString("country", "বাংলাদেশ"))
                .putString("loc_division", location.optString("division"))
                .putString("loc_district", location.optString("district"))
                .putString("loc_upazila", location.optString("upazila"))
                .putString("loc_union", location.optString("union"))
                .putString("loc_village", location.optString("village"))
                .putBoolean("loc_gpsVerified", location.optBoolean("gpsVerified", false))
                .putFloat("loc_gpsAccuracy", location.optDouble("gpsAccuracy", 0.0).toFloat())
                .putLong("loc_gpsTimestamp", location.optLong("gpsTimestamp", 0L))

            val calculation = settings.optJSONObject("calculation") ?: JSONObject()
            if (calculation.has("method")) editor.putInt("method", calculation.optInt("method", 1))
            if (calculation.has("school")) editor.putInt("school", calculation.optInt("school", 1))
            val offsets = calculation.optJSONObject("offsets")
            listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha").forEach { prayer ->
                if (offsets?.has(prayer) == true)
                    editor.putInt("offset_$prayer", offsets.optInt(prayer).coerceIn(-15, 15))
            }

            val alarms = settings.optJSONObject("alarms") ?: JSONObject()
            listOf("fajr", "dhuhr", "asr", "maghrib", "isha").forEach { prayer ->
                val alarm = alarms.optJSONObject(prayer) ?: return@forEach
                editor.putBoolean("alarm_$prayer", alarm.optBoolean("waqtEnabled", true))
                    .putBoolean("jamaat_on_$prayer", alarm.optBoolean("jamaatEnabled", false))
                    .putInt("alarm_delay_$prayer", alarm.optInt("delayAfter", 5).coerceIn(0, 15))
                    .putBoolean("alarm_manual_$prayer",
                        prayer != "dhuhr" && alarm.optBoolean("waqtManual", false))
                    .putString("alarm_time_$prayer", alarm.optString("waqtAlarmTime"))
                    .putString("jamaat_time_$prayer", alarm.optString("jamaatTime"))
            }

            settings.optJSONArray("mosques")?.let { editor.putString("mosques", it.toString()) }
            settings.optJSONObject("talimHistory")?.let {
                editor.putString("talim_history", it.toString())
            }
            settings.optJSONObject("talimReadState")?.let { readState ->
                val dates = readState.keys()
                while (dates.hasNext()) {
                    val date = dates.next()
                    editor.putBoolean("talim_read_$date", readState.optBoolean(date, false))
                }
            }
            settings.optJSONObject("quranArchive")?.let {
                editor.putString("quran_cache", it.toString())
            }

            val goals = namaz.optJSONObject("goals") ?: JSONObject()
            if (goals.has("quranMinutes")) editor.putInt("goal_quranMinutes", goals.optInt("quranMinutes", 20))
            if (goals.has("dhikrMinutes")) editor.putInt("goal_dhikrMinutes", goals.optInt("dhikrMinutes", 10))
            if (goals.has("charityTarget")) editor.putInt("goal_charityTarget", goals.optInt("charityTarget", 20))
            if (goals.has("weeklyTarget")) editor.putInt("goal_weeklyTarget", goals.optInt("weeklyTarget", 35))
            if (goals.has("carryForward")) editor.putInt("goal_carryForward", goals.optInt("carryForward", 0))
            if (goals.has("activeWeekStart")) editor.putString("goal_activeWeekStart", goals.optString("activeWeekStart"))
            goals.optJSONObject("daily")?.let { dailyGoals ->
                val dates = dailyGoals.keys()
                while (dates.hasNext()) {
                    val date = dates.next()
                    val row = dailyGoals.optJSONObject(date) ?: continue
                    listOf("quranDone", "dhikrDone", "charityDone").forEach { key ->
                        if (row.has(key)) editor.putInt(
                            "goal_done_\${date}_\${key.removeSuffix("Done")}",
                            row.optInt(key, 0).coerceIn(0, 1_000_000))
                    }
                }
            }

            val ramadan = namaz.optJSONObject("ramadanPlan") ?: JSONObject()
            ramadan.optJSONObject("days")?.let { ramadanDays ->
                val dates = ramadanDays.keys()
                while (dates.hasNext()) {
                    val date = dates.next()
                    val row = ramadanDays.optJSONObject(date) ?: continue
                    listOf("prayer", "quran", "fasting", "charity", "dua", "health").forEach { key ->
                        if (row.has(key)) editor.putBoolean("ramadan_\${date}_$key", row.optBoolean(key))
                    }
                }
            }
            val exportDate = exportedAt.take(10)
            if (exportDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                listOf("prayer", "quran", "fasting", "charity", "dua", "health").forEach { key ->
                    if (ramadan.has(key))
                        editor.putBoolean("ramadan_\${exportDate}_$key", ramadan.optBoolean(key))
                }
            }
            editor.putString("legacy_taqwa_snapshot",
                JSONObject().put("settings", settings).put("namaz", namaz).toString())
            check(editor.commit()) { "Legacy Taqwa data could not be restored for $username" }
        }

        /**
         * গ্রামের সাজেশন ছাঁকনি (মূল datalist আচরণ): লেখা অংশ মিললে
         * সাজেশন, হুবহু মিল বাদ, সর্বোচ্চ ৮টি। বিশুদ্ধ function — test হয়।
         */
        fun filterVillageSuggestions(names: List<String>,
                                     query: String): List<String> {
            val q = query.trim()
            val distinct = names.map { it.trim() }.filter { it.isNotEmpty() }
                .distinct()
            if (q.isEmpty()) return distinct.take(8)
            return distinct.filter { it != q && it.contains(q) }.take(8)
        }
    }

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
    var school: Int // 1 হানাফি, 0 শাফিঈ
        get() = prefs.getInt("school", 1)
        set(v) = prefs.edit().putInt("school", v).apply()

    fun offset(prayerKey: String): Int = prefs.getInt("offset_$prayerKey", 0)
    fun setOffset(prayerKey: String, value: Int) =
        prefs.edit().putInt("offset_$prayerKey", value.coerceIn(-15, 15)).apply()
    fun offsets(): Map<String, Int> = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
        .associateWith { offset(it) }

    fun timings(date: LocalDate): PrayerTimings =
        PrayerTimes.calculate(date, lat, lon, method, school, offsets())
    fun timingsToday(): PrayerTimings = timings(TaqwaCalendar.today())

    // ---------- অবস্থান (মূল namaz_location হুবহু ক্ষেত্র) ----------
    private fun str(key: String, def: String = ""): String =
        prefs.getString(key, def) ?: def
    private fun putStr(key: String, v: String) = prefs.edit().putString(key, v).apply()

    var countryCode: String
        get() = str("loc_countryCode", "BD"); set(v) = putStr("loc_countryCode", v)
    var country: String
        get() = str("loc_country", "বাংলাদেশ"); set(v) = putStr("loc_country", v)
    var division: String
        get() = str("loc_division"); set(v) = putStr("loc_division", v)
    var district: String
        get() = str("loc_district"); set(v) = putStr("loc_district", v)
    var upazila: String
        get() = str("loc_upazila"); set(v) = putStr("loc_upazila", v)
    var union: String
        get() = str("loc_union"); set(v) = putStr("loc_union", v)
    var village: String
        get() = str("loc_village"); set(v) = putStr("loc_village", v)

    /** ইউনিয়ন অনুযায়ী ব্যবহারকারীর সংরক্ষিত গ্রাম (আগের আচরণ)। */
    fun savedVillages(unionName: String): List<String> = try {
        val arr = JSONArray(prefs.getString(
            "village_history_" + unionName.trim(), "[]") ?: "[]")
        (0 until arr.length()).map { arr.optString(it) }
    } catch (e: Exception) { emptyList() }

    /**
     * গ্রামের নামের সাজেশন: মূল অ্যাপে datalist আসে bangladesh-geo.json-এর
     * selectedUnion.villages (৬৯,৭২৩টি) থেকে; Native-এ সেই পূর্ণ তালিকা
     * BdVillages asset-এ আছে। fullList দিলে মূল ক্রমে সাজেশন, সঙ্গে
     * সংরক্ষিত গ্রাম; না দিলে আগের সংরক্ষিত-মাত্র আচরণ।
     */
    fun villageSuggestions(unionName: String, query: String,
                           fullList: List<String> = emptyList()): List<String> {
        val saved = savedVillages(unionName) + listOf(village)
        return if (fullList.isEmpty()) filterVillageSuggestions(saved, query)
        else BdVillages.suggestions(fullList, saved, query)
    }

    fun rememberVillage(unionName: String, villageName: String) {
        val name = villageName.trim()
        if (name.isEmpty()) return
        val key = "village_history_" + unionName.trim()
        val saved = try {
            val arr = JSONArray(prefs.getString(key, "[]") ?: "[]")
            (0 until arr.length()).map { arr.optString(it) }
        } catch (e: Exception) { emptyList() }
        val updated = (listOf(name) + saved.filter { it != name }).take(30)
        prefs.edit().putString(key, JSONArray(updated).toString()).apply()
    }
    var gpsVerified: Boolean
        get() = prefs.getBoolean("loc_gpsVerified", false)
        set(v) = prefs.edit().putBoolean("loc_gpsVerified", v).apply()
    var gpsAccuracy: Double
        get() = prefs.getFloat("loc_gpsAccuracy", 0f).toDouble()
        set(v) = prefs.edit().putFloat("loc_gpsAccuracy", v.toFloat()).apply()
    var gpsTimestamp: Long
        get() = prefs.getLong("loc_gpsTimestamp", 0L)
        set(v) = prefs.edit().putLong("loc_gpsTimestamp", v).apply()

    /** মূল locationSummary() হুবহু। */
    fun locationSummary(): String = listOf(village, union, upazila, district)
        .firstOrNull { it.isNotBlank() }
        ?: if (gpsVerified) "GPS অবস্থান" else placeName

    // ---------- অ্যালার্ম (মূল ss_prayer05_alarm_v1 হুবহু, ওয়াক্তভিত্তিক) ----------
    fun alarmEnabled(prayerId: String): Boolean = prefs.getBoolean("alarm_$prayerId", true)
    fun setAlarmEnabled(prayerId: String, on: Boolean) =
        prefs.edit().putBoolean("alarm_$prayerId", on).apply()

    /** পুরোনো বৈশ্বিক ব্যবধান (আগের Native সংস্করণের সঙ্গে সামঞ্জস্য)। */
    var alarmDelayAfter: Int
        get() = prefs.getInt("alarm_delay", 5)
        set(v) = prefs.edit().putInt("alarm_delay", v).apply()

    fun alarmDelay(prayerId: String): Int =
        prefs.getInt("alarm_delay_$prayerId", alarmDelayAfter).coerceIn(0, 15)
    fun setAlarmDelay(prayerId: String, v: Int) =
        prefs.edit().putInt("alarm_delay_$prayerId", v.coerceIn(0, 15)).apply()
    fun alarmManual(prayerId: String): Boolean =
        prayerId != "dhuhr" && prefs.getBoolean("alarm_manual_$prayerId", false)
    fun setAlarmManual(prayerId: String, on: Boolean) =
        prefs.edit().putBoolean("alarm_manual_$prayerId", on).apply()
    fun alarmManualTime(prayerId: String): String = str("alarm_time_$prayerId")
    fun setAlarmManualTime(prayerId: String, v: String) = putStr("alarm_time_$prayerId", v)
    fun jamaatEnabled(prayerId: String): Boolean =
        prefs.getBoolean("jamaat_on_$prayerId", false)
    fun setJamaatEnabled(prayerId: String, on: Boolean) =
        prefs.edit().putBoolean("jamaat_on_$prayerId", on).apply()
    fun jamaatTime(prayerId: String): String = str("jamaat_time_$prayerId")
    fun setJamaatTime(prayerId: String, v: String) = putStr("jamaat_time_$prayerId", v)
    var alarmRingtoneUri: String
        get() = str("alarm_ringtone"); set(v) = putStr("alarm_ringtone", v)

    // ---------- লক্ষ্য (মূল store.goals হুবহু) ----------
    var goalQuranMinutes: Int
        get() = prefs.getInt("goal_quranMinutes", 20)
        set(v) = prefs.edit().putInt("goal_quranMinutes", v.coerceIn(0, 1440)).apply()
    var goalDhikrMinutes: Int
        get() = prefs.getInt("goal_dhikrMinutes", 10)
        set(v) = prefs.edit().putInt("goal_dhikrMinutes", v.coerceIn(0, 1440)).apply()
    var goalCharityTarget: Int
        get() = prefs.getInt("goal_charityTarget", 20)
        set(v) = prefs.edit().putInt("goal_charityTarget", v.coerceIn(0, 1000000)).apply()
    var goalWeeklyTarget: Int
        get() = prefs.getInt("goal_weeklyTarget", 35)
        set(v) = prefs.edit().putInt("goal_weeklyTarget", v.coerceIn(1, 35)).apply()
    var goalCarryForward: Int
        get() = prefs.getInt("goal_carryForward", 0)
        set(v) = prefs.edit().putInt("goal_carryForward", maxOf(0, v)).apply()
    var goalActiveWeekStart: String
        get() = str("goal_activeWeekStart"); set(v) = putStr("goal_activeWeekStart", v)

    fun goalDone(date: String, key: String): Int =
        prefs.getInt("goal_done_${date}_$key", 0)
    fun setGoalDone(date: String, key: String, v: Int) =
        prefs.edit().putInt("goal_done_${date}_$key", v.coerceIn(0, 1000000)).apply()

    // ---------- রমজান প্রস্তুতি (মূল store.ramadanPlan.days হুবহু) ----------
    fun ramadanItem(date: String, key: String): Boolean =
        prefs.getBoolean("ramadan_${date}_$key", false)
    fun setRamadanItem(date: String, key: String, on: Boolean) =
        prefs.edit().putBoolean("ramadan_${date}_$key", on).apply()

    // ---------- মসজিদ (মূল namaz_mosques হুবহু কাঠামো) ----------
    data class MosqueSession(val date: String, val enteredAt: Long,
                             val exitedAt: Long, val durationMs: Long)
    data class Mosque(
        val id: String, val name: String, val lat: Double, val lon: Double,
        val radius: Int, val enteredAt: Long?, val enterDate: String?,
        val sessions: List<MosqueSession>
    )

    fun mosques(): List<Mosque> = try {
        val arr = JSONArray(prefs.getString("mosques", "[]") ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val sArr = o.optJSONArray("sessions") ?: JSONArray()
            Mosque(
                id = o.optString("id"), name = o.optString("name"),
                lat = o.optDouble("lat"), lon = o.optDouble("lon"),
                radius = o.optInt("radius", 100),
                enteredAt = if (o.has("enteredAt") && !o.isNull("enteredAt"))
                    o.optLong("enteredAt") else null,
                enterDate = if (o.has("enterDate") && !o.isNull("enterDate"))
                    o.optString("enterDate") else null,
                sessions = (0 until sArr.length()).map { j ->
                    val s = sArr.getJSONObject(j)
                    MosqueSession(s.optString("date"), s.optLong("enteredAt"),
                        s.optLong("exitedAt"), s.optLong("durationMs"))
                }
            )
        }
    } catch (e: Exception) { emptyList() }

    fun saveMosques(list: List<Mosque>) {
        val arr = JSONArray()
        list.forEach { m ->
            val o = JSONObject()
                .put("id", m.id).put("name", m.name)
                .put("lat", m.lat).put("lon", m.lon).put("radius", m.radius)
            if (m.enteredAt != null) o.put("enteredAt", m.enteredAt)
            if (m.enterDate != null) o.put("enterDate", m.enterDate)
            val sArr = JSONArray()
            m.sessions.forEach { s ->
                sArr.put(JSONObject().put("date", s.date)
                    .put("enteredAt", s.enteredAt).put("exitedAt", s.exitedAt)
                    .put("durationMs", s.durationMs))
            }
            o.put("sessions", sArr); arr.put(o)
        }
        prefs.edit().putString("mosques", arr.toString()).apply()
    }

    var mosqueMonitoring: Boolean
        get() = prefs.getBoolean("mosque_monitoring", false)
        set(v) = prefs.edit().putBoolean("mosque_monitoring", v).apply()

    // ---------- তালিম (মূল ss_talim_history / read_state / font) ----------
    fun talimHistory(): MutableMap<String, String> = try {
        val o = JSONObject(prefs.getString("talim_history", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optString(it) }.toMutableMap()
    } catch (e: Exception) { mutableMapOf() }

    fun saveTalimHistory(map: Map<String, String>) {
        val o = JSONObject(); map.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("talim_history", o.toString()).apply()
    }

    fun talimRead(date: String): Boolean = prefs.getBoolean("talim_read_$date", false)
    fun setTalimRead(date: String) =
        prefs.edit().putBoolean("talim_read_$date", true).apply()

    /** মূল nmTalimStreak হুবহু। */
    fun talimStreak(): Int {
        var day = TaqwaCalendar.today(); var count = 0
        while (talimRead(day.toString())) { count++; day = day.minusDays(1) }
        return count
    }

    var talimFontSize: Int
        get() = prefs.getInt("talim_font", 20).coerceIn(17, 25)
        set(v) = prefs.edit().putInt("talim_font", v.coerceIn(17, 25)).apply()

    // ---------- প্রতিদিনের কুরআন (মূল ss_daily_quran_archive_v1) ----------
    data class QuranItem(
        val date: String, val arabic: String, val transliteration: String,
        val translation: String, val footnotes: String, val reference: String,
        val sourceName: String, val sourceUrl: String
    )

    fun quranCache(): Map<String, QuranItem> = try {
        val o = JSONObject(prefs.getString("quran_cache", "{}") ?: "{}")
        o.keys().asSequence().associateWith { key ->
            val it = o.getJSONObject(key)
            QuranItem(key, it.optString("arabic"), it.optString("transliteration"),
                it.optString("translation"), it.optString("footnotes"),
                it.optString("reference"), it.optString("source_name"),
                it.optString("source_url"))
        }
    } catch (e: Exception) { emptyMap() }

    /** সর্বোচ্চ ৪২০টি (মূল nmSaveQuranCache হুবহু)। */
    fun saveQuranCache(map: Map<String, QuranItem>) {
        val kept = map.entries.sortedBy { it.key }.takeLast(420)
        val o = JSONObject()
        kept.forEach { (key, it) ->
            o.put(key, JSONObject()
                .put("arabic", it.arabic).put("transliteration", it.transliteration)
                .put("translation", it.translation).put("footnotes", it.footnotes)
                .put("reference", it.reference).put("source_name", it.sourceName)
                .put("source_url", it.sourceUrl))
        }
        prefs.edit().putString("quran_cache", o.toString()).apply()
    }
}
