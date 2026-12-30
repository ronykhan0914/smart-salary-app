package com.ronykhan.smart.salary.salary

import android.content.Context
import android.util.Base64
import com.ronykhan.smart.salary.data.ProfileStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * বেতন-অংশের স্থায়ী সংরক্ষণ (SharedPreferences + JSON, নতুন dependency ছাড়া)।
 * মূল অ্যাপের localStorage চাবিগুলোর Native রূপ:
 * sal_ (কাঠামো), rec_ (মাসিক রেকর্ড), leave_ (ছুটি),
 * calendar_holidays_ (সরকারি/অন্যান্য ছুটি), slip_theme_ (পে স্লিপ ডিজাইন)।
 */
class SalaryStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        val username = ProfileStore(appContext).load().username.trim().lowercase()
        val suffix = if (username.isBlank()) "default" else
            Base64.encodeToString(username.toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val target = appContext.getSharedPreferences("smart_salary_salary_$suffix", Context.MODE_PRIVATE)
        val legacy = appContext.getSharedPreferences("smart_salary_salary", Context.MODE_PRIVATE)
        if (username.isNotBlank() && target.all.isEmpty() && legacy.all.isNotEmpty()) {
            val editor = target.edit()
            legacy.all.forEach { (key, value) ->
                when (value) {
                    is String -> editor.putString(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            editor.apply()
            legacy.edit().clear().apply()
        }
        target
    }
    private val rulePrefs = appContext.getSharedPreferences("smart_salary_night_tiffin", Context.MODE_PRIVATE)

    private fun nightRuleKey(): String {
        val username = ProfileStore(appContext).load().username.trim().lowercase()
        val encoded = Base64.encodeToString(username.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "rules_${if (encoded.isBlank()) "default" else encoded}"
    }

    fun loadNightTiffinRules(): List<NightTiffinRule> {
        val key = nightRuleKey()
        if (!rulePrefs.contains(key)) return defaultNightTiffinRules()
        return runCatching {
            val arr = JSONArray(rulePrefs.getString(key, "[]"))
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                NightTiffinRule(
                    shift = o.optString("shift"),
                    bill = o.optString("bill"),
                    condition = o.optString("condition"),
                    hours = o.optDouble("hours"),
                    maxHours = o.optDouble("maxHours", o.optDouble("hours")),
                    amount = o.optDouble("amount"),
                    note = o.optString("note")
                )
            }.filter { it.shift in setOf("A", "B", "General") &&
                it.bill in setOf("tiffin", "night") && it.hours >= 0 &&
                it.maxHours >= it.hours && it.amount >= 0 &&
                it.condition in setOf("eq", "min", "gt", "range") }
        }.getOrDefault(defaultNightTiffinRules())
    }

    fun saveNightTiffinRules(rules: List<NightTiffinRule>) {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(JSONObject().put("shift", r.shift).put("bill", r.bill)
                .put("condition", r.condition).put("hours", r.hours)
                .put("maxHours", r.maxHours).put("amount", r.amount)
                .put("note", r.note))
        }
        rulePrefs.edit().putString(nightRuleKey(), arr.toString()).apply()
    }

    // ----- বেতন কাঠামো -----
    private fun structureKey(): String {
        val username = ProfileStore(appContext).load().username.trim().lowercase()
        val encoded = Base64.encodeToString(username.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "structure_${if (encoded.isBlank()) "default" else encoded}"
    }

    fun loadStructure(): SalaryStructureData? {
        val key = structureKey()
        val raw = prefs.getString(key, null) ?: run {
            val legacy = prefs.getString("structure", null)
            if (!legacy.isNullOrBlank() && key != "structure_default") {
                prefs.edit().putString(key, legacy).remove("structure").apply()
            }
            legacy
        } ?: return null
        return runCatching {
            val o = JSONObject(raw)
            SalaryStructureData(
                basic = o.optDouble("basic"), house = o.optDouble("house"),
                medical = o.optDouble("medical"), travel = o.optDouble("travel"),
                food = o.optDouble("food"), adj = o.optDouble("adj"),
                attB = o.optDouble("attB"), shiftB = o.optDouble("shiftB"),
                festivalBonus = o.optDouble("festivalBonus"),
                festivalMonths = o.optString("festivalMonths"),
                fundDed = o.optDouble("fundDed"), busDed = o.optDouble("busDed")
            )
        }.getOrNull()
    }

    /** সংরক্ষিত কাঠামো থাকলে তা-ই, না থাকলে প্রোফাইলের মোট বেতন থেকে বিভাজন */
    fun structureOrDefault(monthlyTotal: Double): SalaryStructureData =
        loadStructure() ?: SalaryStructureData.fromTotal(monthlyTotal)

    fun saveStructure(s: SalaryStructureData) {
        val o = JSONObject()
            .put("basic", s.basic).put("house", s.house).put("medical", s.medical)
            .put("travel", s.travel).put("food", s.food).put("adj", s.adj)
            .put("attB", s.attB).put("shiftB", s.shiftB)
            .put("festivalBonus", s.festivalBonus).put("festivalMonths", s.festivalMonths)
            .put("fundDed", s.fundDed).put("busDed", s.busDed)
        prefs.edit().putString(structureKey(), o.toString()).apply()
    }

    fun resetStructure() = prefs.edit().remove(structureKey()).apply()

    // ----- সংরক্ষিত মাসিক বেতন রেকর্ড -----
    fun loadMonthly(): List<MonthlyRecord> {
        val raw = prefs.getString("monthly_records", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                MonthlyRecord(
                    y = o.optInt("y"), m = o.optInt("m"),
                    pay = o.optDouble("pay"), fund = o.optDouble("fund"),
                    oh = if (o.has("oh") && !o.isNull("oh")) o.optDouble("oh") else null,
                    otRate = if (o.has("otRate") && !o.isNull("otRate")) o.optDouble("otRate") else null,
                    sal = o.optDouble("sal"), bonus = o.optDouble("bonus"),
                    shift = o.optDouble("shift"), festival = o.optDouble("festival"),
                    tn = o.optDouble("tn"), ot = o.optDouble("ot"),
                    transport = o.optDouble("transport"),
                    tAuto = o.optBoolean("tAuto", true),
                    manualFields = o.optBoolean("manualFields", false),
                    arrears = o.optDouble("arrears"), adjustment = o.optDouble("adjustment"),
                    maternityAdjustment = o.optDouble("maternityAdjustment"),
                    relativeDed = o.optDouble("relativeDed"), loan = o.optDouble("loan"),
                    qs = o.optDouble("qs"), qsDed = o.optDouble("qsDed"),
                    advance = o.optDouble("advance"), absenceDed = o.optDouble("absenceDed"),
                    incomeTax = o.optDouble("incomeTax"), stamp = o.optDouble("stamp"),
                    unpaidDed = o.optDouble("unpaidDed"),
                    manualPay = if (o.has("manualPay") && !o.isNull("manualPay"))
                        o.optDouble("manualPay") else null
                )
            }.filter { it.y > 0 && it.m in 1..12 }
                .sortedWith(compareBy({ it.y }, { it.m }))
        }.getOrDefault(emptyList())
    }

    fun saveMonthly(list: List<MonthlyRecord>) {
        val arr = JSONArray()
        list.forEach { r ->
            val o = JSONObject()
                .put("y", r.y).put("m", r.m).put("pay", r.pay).put("fund", r.fund)
                .put("sal", r.sal).put("bonus", r.bonus).put("shift", r.shift)
                .put("festival", r.festival).put("tn", r.tn).put("ot", r.ot)
                .put("transport", r.transport).put("tAuto", r.tAuto)
                .put("manualFields", r.manualFields).put("arrears", r.arrears)
                .put("adjustment", r.adjustment)
                .put("maternityAdjustment", r.maternityAdjustment)
                .put("relativeDed", r.relativeDed).put("loan", r.loan)
                .put("qs", r.qs).put("qsDed", r.qsDed).put("advance", r.advance)
                .put("absenceDed", r.absenceDed).put("incomeTax", r.incomeTax)
                .put("stamp", r.stamp).put("unpaidDed", r.unpaidDed)
            r.oh?.let { o.put("oh", it) }
            r.otRate?.let { o.put("otRate", it) }
            r.manualPay?.let { o.put("manualPay", it) }
            arr.put(o)
        }
        prefs.edit().putString("monthly_records", arr.toString()).apply()
    }

    fun upsertMonthly(r: MonthlyRecord): List<MonthlyRecord> {
        val next = loadMonthly().filterNot { it.y == r.y && it.m == r.m } + r
        val sorted = next.sortedWith(compareBy({ it.y }, { it.m }))
        saveMonthly(sorted); return sorted
    }

    fun deleteMonthly(y: Int, m: Int): List<MonthlyRecord> {
        val next = loadMonthly().filterNot { it.y == y && it.m == m }
        saveMonthly(next); return next
    }

    // ----- ছুটির রেকর্ড -----
    fun loadLeave(): List<LeaveRecord> {
        val raw = prefs.getString("leave_records", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val dates = o.optJSONArray("dates") ?: JSONArray()
                LeaveRecord(
                    id = o.optString("id"), serial = o.optInt("serial"),
                    type = o.optString("type"),
                    dates = (0 until dates.length()).map { dates.optString(it) },
                    reason = o.optString("reason")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveLeave(list: List<LeaveRecord>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().put("id", r.id).put("serial", r.serial)
                .put("type", r.type).put("dates", JSONArray(r.dates))
                .put("reason", r.reason))
        }
        prefs.edit().putString("leave_records", arr.toString()).apply()
    }

    // ----- সরকারি / অন্যান্য ছুটির ক্যালেন্ডার -----
    fun loadHolidays(): Pair<Set<String>, Set<String>> {
        fun read(key: String): Set<String> {
            val raw = prefs.getString(key, null) ?: return emptySet()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.optString(it) }.toSet()
            }.getOrDefault(emptySet())
        }
        return read("official_holidays") to read("other_holidays")
    }

    fun saveHolidays(official: Set<String>, other: Set<String>) {
        prefs.edit()
            .putString("official_holidays", JSONArray(official.sorted()).toString())
            .putString("other_holidays", JSONArray(other.sorted()).toString())
            .apply()
    }

    // ----- পে স্লিপ ডিজাইন -----
    var slipTheme: String
        get() = prefs.getString("slip_theme", "emerald") ?: "emerald"
        set(v) = prefs.edit().putString("slip_theme", v).apply()
}
