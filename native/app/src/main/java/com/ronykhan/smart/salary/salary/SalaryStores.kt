package com.ronykhan.smart.salary.salary

import android.content.Context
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
    companion object {
        /**
         * পুরোনো WebView calendar_holidays_<account> JSON-কে Native-এর
         * official_holidays / other_holidays date-set-এ রূপান্তর করে।
         * একই তারিখ দুই তালিকায় থাকলে সরকারি ছুটি অগ্রাধিকার পায়।
         */
        fun parseLegacyCalendarHolidays(
            data: Map<String, Map<String, List<String>>>
        ): Pair<Set<String>, Set<String>> {
            val official = linkedSetOf<String>()
            val other = linkedSetOf<String>()
            data.forEach { (month, row) ->
                if (!month.matches(Regex("\\d{4}-\\d{2}"))) return@forEach
                fun collect(type: String, target: MutableSet<String>) {
                    row[type].orEmpty().forEach { raw ->
                        val date = raw.trim()
                        if (date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                            date.startsWith("$month-")) target.add(date)
                    }
                }
                collect("official", official)
                collect("other", other)
            }
            other.removeAll(official)
            return official.toSortedSet() to other.toSortedSet()
        }
    }
    private val prefs = context.getSharedPreferences("smart_salary_salary", Context.MODE_PRIVATE)

    /**
     * Account-scoped চাবি (মূল sal_<account>/rec_<account>… হুবহু ধারণা):
     * সক্রিয় account থাকলে "<key>@<account>", না থাকলে পুরোনো global চাবি।
     * নিরাপদ migration: পুরোনো global তথ্য প্রথম যে account দাবি করবে
     * শুধু তার scoped চাবিতে কপি হবে (legacy_migrated_to চিহ্ন), মূল
     * global কপি মোছা হয় না — দ্বিতীয় account পুরোনো তথ্য পাবে না,
     * আর migration ব্যর্থ হলেও পুরোনো তথ্য অক্ষত থাকে।
     */
    private fun account(): String = runCatching {
        appContext.getSharedPreferences("smart_salary_profile", Context.MODE_PRIVATE)
            .getString("active_account", "")?.trim().orEmpty()
    }.getOrDefault("")

    fun scopedKey(base: String, account: String = account()): String =
        if (account.isBlank()) base else "$base@$account"

    private fun key(base: String): String {
        val acct = account()
        if (acct.isBlank()) return base
        val scoped = scopedKey(base, acct)
        if (!prefs.contains(scoped) && prefs.contains(base)) {
            val claimedBy = prefs.getString("legacy_migrated_to", null)
            if (claimedBy == null || claimedBy == acct) {
                val legacy = prefs.getString(base, null)
                if (legacy != null) prefs.edit()
                    .putString(scoped, legacy)
                    .putString("legacy_migrated_to", acct).apply()
            }
        }
        return scoped
    }

    /** পরীক্ষা/রিপোর্টের জন্য: এই মুহূর্তে কোন account-এর তথ্য চলছে */
    fun activeAccountKey(): String = account()

    // ----- বেতন কাঠামো -----
    fun loadStructure(): SalaryStructureData? {
        val raw = prefs.getString(key("structure"), null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            SalaryStructureData(
                basic = o.optDouble("basic"), house = o.optDouble("house"),
                medical = o.optDouble("medical"), travel = o.optDouble("travel"),
                food = o.optDouble("food"), adj = o.optDouble("adj"),
                attB = o.optDouble("attB"), shiftB = o.optDouble("shiftB"),
                festivalBonus = o.optDouble("festivalBonus"),
                festivalMonths = o.optString("festivalMonths"),
                fundDed = o.optDouble("fundDed"), busDed = o.optDouble("busDed"),
                arrears = o.optDouble("arrears"),
                relativeDed = o.optDouble("relativeDed"), loan = o.optDouble("loan"),
                qsDed = o.optDouble("qsDed"),
                maternityAdjustment = o.optDouble("maternityAdjustment"),
                advance = o.optDouble("advance"),
                incomeTax = o.optDouble("incomeTax"), stamp = o.optDouble("stamp"),
                unpaidDed = o.optDouble("unpaidDed"),
                extraComponents = run {
                    val extra = o.optJSONObject("extraComponents")
                    val legacyE = o.optJSONObject("e")
                    when {
                        extra != null -> extra.keys().asSequence()
                            .associateWith { extra.optDouble(it) }
                        legacyE != null -> legacyE.keys().asSequence()
                            .filter { it !in setOf("basic", "house",
                                "medical", "travel", "food") }
                            .associateWith { legacyE.optDouble(it) }
                        else -> emptyMap()
                    }
                },
                nightTiffinRules = o.optJSONArray("nightTiffinRules")?.let { arr ->
                    (0 until arr.length()).map { i ->
                        val r = arr.getJSONObject(i)
                        SalaryCalculator.NightTiffinRule(
                            shift = r.optString("shift"), bill = r.optString("bill"),
                            op = r.optString("op"), hours = r.optDouble("hours"),
                            maxHours = r.optDouble("maxHours", r.optDouble("hours")),
                            amount = r.optDouble("amount"), extra = r.optString("extra"))
                    }
                }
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
            .put("arrears", s.arrears).put("relativeDed", s.relativeDed)
            .put("loan", s.loan).put("qsDed", s.qsDed)
            .put("maternityAdjustment", s.maternityAdjustment)
            .put("advance", s.advance).put("incomeTax", s.incomeTax)
            .put("stamp", s.stamp).put("unpaidDed", s.unpaidDed)
            .put("extraComponents", JSONObject(s.extraComponents))
        s.nightTiffinRules?.let { rules ->
            val arr = JSONArray()
            rules.forEach { r ->
                arr.put(JSONObject().put("shift", r.shift).put("bill", r.bill)
                    .put("op", r.op).put("hours", r.hours).put("maxHours", r.maxHours)
                    .put("amount", r.amount).put("extra", r.extra))
            }
            o.put("nightTiffinRules", arr)
        }
        prefs.edit().putString(key("structure"), o.toString()).apply()
    }

    fun resetStructure() = prefs.edit().remove(key("structure")).apply()

    /** স্থানীয় মাসিক বেতন রেকর্ডের JSON snapshot — সার্ভার অফলাইন হলেও ব্যাকআপে যায়। */
    fun exportMonthlyJson(): JSONArray = runCatching {
        JSONArray(prefs.getString(key("monthly_records"), "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    /** স্থানীয় ছুটির রেকর্ডের JSON snapshot। */
    fun exportLeaveJson(): JSONArray = runCatching {
        JSONArray(prefs.getString(key("leave_records"), "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    /** যাচাইকৃত ব্যাকআপ থেকে মাসিক রেকর্ড restore; malformed data হলে কিছুই বদলায় না। */
    fun restoreMonthlyJson(raw: String) {
        val arr = JSONArray(raw)
        require(arr.length() <= 20000) { "বেতন রেকর্ডের সংখ্যা সীমা অতিক্রম করেছে" }
        // মূল applyBk যাচাই: শুধু rec array ও প্রতিটি সারি object;
        // y/m অবৈধ সারি সংরক্ষিত থাকে, recs()/loadMonthly তা বাদ দেয়।
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)
                ?: throw IllegalArgumentException("বেতন-তথ্যের গঠন সঠিক নয়")
        }
        prefs.edit().putString(key("monthly_records"), arr.toString()).apply()
    }

    /** যাচাইকৃত ব্যাকআপ থেকে ছুটির রেকর্ড restore; malformed data হলে কিছুই বদলায় না। */
    fun restoreLeaveJson(raw: String) {
        val arr = JSONArray(raw)
        require(arr.length() <= 20000) { "ছুটির রেকর্ডের সংখ্যা সীমা অতিক্রম করেছে" }
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)
                ?: throw IllegalArgumentException("ছুটির রেকর্ডের গঠন সঠিক নয়")
        }
        prefs.edit().putString(key("leave_records"), arr.toString()).apply()
    }

    // ----- সংরক্ষিত মাসিক বেতন রেকর্ড -----
    fun loadMonthly(): List<MonthlyRecord> {
        val raw = prefs.getString(key("monthly_records"), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                parseMonthlyRecord(arr.getJSONObject(i))
            }.filter { it.y > 0 && it.m in 1..12 }
                .sortedWith(compareBy({ it.y }, { it.m }))
        }.getOrDefault(emptyList())
    }

    /** একটি মাসিক রেকর্ড JSON → MonthlyRecord (সব ক্ষেত্র, undefined-সহ) */
    fun parseMonthlyRecord(o: JSONObject): MonthlyRecord =
                MonthlyRecord(
                    y = o.optInt("y"), m = o.optInt("m"),
                    pay = o.optDouble("pay"),
                    fund = when {
                        o.has("fund") && !o.isNull("fund") -> o.optDouble("fund")
                        o.has("futureFundDeduction") ->
                            o.optDouble("futureFundDeduction")
                        else -> o.optDouble("fundDeposit")
                    },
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
                    manualPay = if (o.has("manualPay") && !o.isNull("manualPay") &&
                        o.opt("manualPay") is Number)
                        o.optDouble("manualPay") else null,
                    manualPayTrue = o.optBoolean("manualPay", false),
                    compactHistory = o.optBoolean("compactHistory", false),
                    e = o.optJSONObject("e")?.let { eo ->
                        eo.keys().asSequence()
                            .associateWith { eo.optDouble(it) }
                    } ?: emptyMap(),
                    finalizedAt = o.optString("finalizedAt").ifEmpty { null },
                    hasBonus = o.has("bonus") && !o.isNull("bonus"),
                    hasPay = o.has("pay") && !o.isNull("pay"),
                    hasAdjustment = o.has("adjustment") && !o.isNull("adjustment"),
                    hasFund = listOf("fund", "futureFundDeduction", "fundDeposit")
                        .any { o.has(it) && !o.isNull(it) },
                    hasTransport = o.has("transport") && !o.isNull("transport"),
                    hasOt = o.has("ot") && !o.isNull("ot"),
                    autoFinalized = o.optBoolean("autoFinalized", false),
                    ti = o.optDouble("ti"), ni = o.optDouble("ni"),
                    add = o.optDouble("add"), ded = o.optDouble("ded"),
                    adj = if (o.has("adj") && !o.isNull("adj")) o.optDouble("adj") else null,
                    v = o.optInt("v"),
                    calcVersion = o.optInt("calcVersion"),
                    hasFestival = o.has("festival") && !o.isNull("festival"),
                    src = o.optString("src").ifEmpty { null },
                    leaveDays = if (o.has("leaveDays") && !o.isNull("leaveDays"))
                        o.optInt("leaveDays") else null,
                    dutyDays = if (o.has("dutyDays") && !o.isNull("dutyDays"))
                        o.optInt("dutyDays") else null,
                    updatedAt = o.optLong("_ssUpdatedAt")
                )

    fun saveMonthly(list: List<MonthlyRecord>) {
        // সিঙ্ক timestamp (PR #112): বদলে যাওয়া সারিতে _ssUpdatedAt=এখন,
        // অপরিবর্তিত সারির পুরোনো timestamp অক্ষত।
        val previous = loadMonthly().associateBy { it.y to it.m }
        val now = System.currentTimeMillis()
        val stamped = list.map { r ->
            val old = previous[r.y to r.m]
            when {
                old == null -> if (r.updatedAt > 0) r else r.copy(updatedAt = now)
                old.copy(updatedAt = r.updatedAt) == r ->
                    r.copy(updatedAt = old.updatedAt)
                else -> r.copy(updatedAt = now)
            }
        }
        val arr = JSONArray()
        stamped.forEach { r ->
            val o = JSONObject()
                .put("y", r.y).put("m", r.m)
                .put("sal", r.sal).put("shift", r.shift)
                .put("tn", r.tn)
                .put("tAuto", r.tAuto)
                .put("manualFields", r.manualFields).put("arrears", r.arrears)
            // undefined ক্ষেত্র undefined-ই থাকে (calcR/monthMoney শর্তের জন্য)
            if (r.hasPay) o.put("pay", r.pay)
            if (r.hasFund) o.put("fund", r.fund)
            if (r.hasBonus) o.put("bonus", r.bonus)
            if (r.hasOt) o.put("ot", r.ot)
            if (r.hasTransport) o.put("transport", r.transport)
            if (r.hasAdjustment) o.put("adjustment", r.adjustment)
            if (r.hasFestival) o.put("festival", r.festival)
            r.src?.let { o.put("src", it) }
            r.leaveDays?.let { o.put("leaveDays", it) }
            r.dutyDays?.let { o.put("dutyDays", it) }
            if (r.compactHistory) o.put("compactHistory", true)
            if (r.e.isNotEmpty()) o.put("e", JSONObject(r.e))
            r.finalizedAt?.let { o.put("finalizedAt", it) }
            o
                .put("maternityAdjustment", r.maternityAdjustment)
                .put("relativeDed", r.relativeDed).put("loan", r.loan)
                .put("qs", r.qs).put("qsDed", r.qsDed).put("advance", r.advance)
                .put("absenceDed", r.absenceDed).put("incomeTax", r.incomeTax)
                .put("stamp", r.stamp).put("unpaidDed", r.unpaidDed)
                .put("autoFinalized", r.autoFinalized)
                .put("ti", r.ti).put("ni", r.ni).put("add", r.add).put("ded", r.ded)
                .put("v", r.v).put("calcVersion", r.calcVersion)
                .put("_ssUpdatedAt", r.updatedAt)
            r.oh?.let { o.put("oh", it) }
            r.otRate?.let { o.put("otRate", it) }
            if (r.manualPayTrue) o.put("manualPay", true)
            else r.manualPay?.let { o.put("manualPay", it) }
            r.adj?.let { o.put("adj", it) }
            arr.put(o)
        }
        prefs.edit().putString(key("monthly_records"), arr.toString()).apply()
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
        val raw = prefs.getString(key("leave_records"), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val dates = o.optJSONArray("dates") ?: JSONArray()
                LeaveRecord(
                    id = o.optString("id"), serial = o.optInt("serial"),
                    type = o.optString("type"),
                    dates = (0 until dates.length()).map { dates.optString(it) },
                    reason = o.optString("reason"),
                    updatedAt = o.optLong("_ssUpdatedAt")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveLeave(list: List<LeaveRecord>) {
        // সিঙ্ক timestamp (PR #112): বদলে যাওয়া সারিতে _ssUpdatedAt=এখন
        val previous = loadLeave().associateBy { it.id }
        val now = System.currentTimeMillis()
        val stamped = list.map { r ->
            val old = previous[r.id]
            when {
                old == null -> if (r.updatedAt > 0) r else r.copy(updatedAt = now)
                old.copy(updatedAt = r.updatedAt) == r ->
                    r.copy(updatedAt = old.updatedAt)
                else -> r.copy(updatedAt = now)
            }
        }
        val arr = JSONArray()
        stamped.forEach { r ->
            arr.put(JSONObject().put("id", r.id).put("serial", r.serial)
                .put("type", r.type).put("dates", JSONArray(r.dates))
                .put("reason", r.reason).put("_ssUpdatedAt", r.updatedAt))
        }
        prefs.edit().putString(key("leave_records"), arr.toString()).apply()
    }

    // ----- সরকারি / অন্যান্য ছুটির ক্যালেন্ডার -----
    fun loadHolidays(): Pair<Set<String>, Set<String>> {
        fun read(k: String): Set<String> {
            val raw = prefs.getString(key(k), null) ?: return emptySet()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.optString(it) }.toSet()
            }.getOrDefault(emptySet())
        }
        return read("official_holidays") to read("other_holidays")
    }

    fun saveHolidays(official: Set<String>, other: Set<String>) {
        prefs.edit()
            .putString(key("official_holidays"), JSONArray(official.sorted()).toString())
            .putString(key("other_holidays"), JSONArray(other.sorted()).toString())
            .apply()
    }

    /** calendarHolidays entity (মূল calendar_holidays_<account> আকার):
     *  {"2027-01":{"official":[...],"other":[...]}} */
    fun exportCalendarHolidaysJson(): JSONObject {
        val (official, other) = loadHolidays()
        val out = JSONObject()
        fun add(dates: Set<String>, type: String) {
            dates.sorted().forEach { d ->
                if (d.length != 10) return@forEach
                val month = d.substring(0, 7)
                val row = out.optJSONObject(month) ?: JSONObject()
                    .put("official", JSONArray()).put("other", JSONArray())
                row.optJSONArray(type)?.put(d)
                out.put(month, row)
            }
        }
        add(official, "official"); add(other, "other")
        return out
    }

    /** calendarHolidays restore/merge প্রয়োগ; malformed হলে বদলায় না */
    fun restoreCalendarHolidaysJson(raw: String) {
        val obj = JSONObject(raw)
        val data = mutableMapOf<String, Map<String, List<String>>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val month = keys.next()
            val row = obj.optJSONObject(month) ?: continue
            fun list(type: String): List<String> {
                val arr = row.optJSONArray(type) ?: return emptyList()
                return (0 until arr.length()).map { arr.optString(it) }
            }
            data[month] = mapOf("official" to list("official"),
                "other" to list("other"))
        }
        val (official, other) = parseLegacyCalendarHolidays(data)
        saveHolidays(official, other)
    }

    // ----- fund entity (মূল fund_hist_<account>) -----
    fun exportFundJson(): JSONObject = runCatching {
        JSONObject(prefs.getString(key("fund_hist"), "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    fun restoreFundJson(raw: String) {
        // মূল applyBk: fund object বা array দুটোই বৈধ
        val parsed: Any = try { JSONObject(raw) } catch (e: Exception) {
            JSONArray(raw) }
        prefs.edit().putString(key("fund_hist"), parsed.toString()).apply()
    }

    /** legacy fund_hist: {বছর: [১২ মাসের তহবিল]} আকারে পড়া */
    fun fundHistMap(): Map<Int, List<Double>> {
        val obj = exportFundJson()
        val out = mutableMapOf<Int, List<Double>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val year = k.toIntOrNull() ?: continue
            val arr = obj.optJSONArray(k) ?: continue
            out[year] = (0 until arr.length()).map { arr.optDouble(it) }
        }
        return out
    }

    /**
     * JSON ইতিহাস আমদানির fund মেশানো (মূল importHistoryFile হুবহু):
     * আগের মান ০/না থাকলে ও নতুন মান থাকলেই বসে।
     */
    fun mergeFundHistJson(incoming: JSONObject) {
        val all = exportFundJson()
        val years = incoming.keys()
        while (years.hasNext()) {
            val y = years.next()
            val vals = incoming.optJSONArray(y) ?: continue
            val dest = all.optJSONArray(y) ?: JSONArray()
            while (dest.length() < 12) dest.put(0)
            for (i in 0 until vals.length()) {
                val v = vals.optDouble(i)
                if (v != 0.0 && dest.optDouble(i) == 0.0) dest.put(i, v)
            }
            all.put(y, dest)
        }
        prefs.edit().putString(key("fund_hist"), all.toString()).apply()
    }

    /**
     * সার্ভার/backup profile JSON থেকে বেতন কাঠামো (মূল getU মিশ্রণ):
     * profile-এর e/adj/বোনাস/কর্তনই কাঠামো; nightTiffinRules দিলে তা,
     * না দিলে বর্তমান নিয়ম অক্ষত। profile-এ কাঠামোর কোনো চিহ্ন না
     * থাকলে null (বর্তমান কাঠামো বদলাবে না)।
     */
    fun structureFromProfileJson(
        prof: JSONObject,
        rules: List<SalaryCalculator.NightTiffinRule>? = null
    ): SalaryStructureData? {
        val e = prof.optJSONObject("e")
        val hasStructure = e != null || prof.has("adj") || prof.has("attB") ||
            prof.has("fundDed") || prof.has("busDed")
        if (!hasStructure) return null
        val cur = loadStructure()
        fun num(o: JSONObject?, k: String, old: Double) =
            if (o != null && o.has(k) && !o.isNull(k)) o.optDouble(k, old) else old
        val extra = e?.keys()?.asSequence()
            ?.filter { it !in setOf("basic", "house", "medical", "travel", "food") }
            ?.associateWith { e.optDouble(it) }
            ?: cur?.extraComponents ?: emptyMap()
        val months = when {
            prof.optJSONArray("festivalMonths") != null ->
                prof.optJSONArray("festivalMonths")!!.let { arr ->
                    (0 until arr.length()).joinToString(",") {
                        arr.optInt(it).toString() } }
            prof.has("festivalMonths") && !prof.isNull("festivalMonths") ->
                prof.optString("festivalMonths")
            else -> cur?.festivalMonths ?: ""
        }
        return SalaryStructureData(
            basic = num(e, "basic", cur?.basic ?: 0.0),
            house = num(e, "house", cur?.house ?: 0.0),
            medical = num(e, "medical", cur?.medical ?: 0.0),
            travel = num(e, "travel", cur?.travel ?: 0.0),
            food = num(e, "food", cur?.food ?: 0.0),
            adj = num(prof, "adj", cur?.adj ?: 0.0),
            attB = num(prof, "attB", cur?.attB ?: 0.0),
            shiftB = num(prof, "shiftB", cur?.shiftB ?: 0.0),
            festivalBonus = num(prof, "festivalBonus", cur?.festivalBonus ?: 0.0),
            festivalMonths = months,
            fundDed = when {
                prof.has("fundDed") && !prof.isNull("fundDed") ->
                    prof.optDouble("fundDed")
                prof.has("pfDed") -> prof.optDouble("pfDed")
                else -> cur?.fundDed ?: 0.0
            },
            busDed = num(prof, "busDed", cur?.busDed ?: 0.0),
            arrears = num(prof, "arrears", cur?.arrears ?: 0.0),
            relativeDed = num(prof, "relativeDed", cur?.relativeDed ?: 0.0),
            loan = num(prof, "loan", cur?.loan ?: 0.0),
            qsDed = num(prof, "qsDed", cur?.qsDed ?: 0.0),
            maternityAdjustment = num(prof, "maternityAdjustment",
                cur?.maternityAdjustment ?: 0.0),
            advance = num(prof, "advance", cur?.advance ?: 0.0),
            incomeTax = num(prof, "incomeTax", cur?.incomeTax ?: 0.0),
            stamp = num(prof, "stamp", cur?.stamp ?: 0.0),
            unpaidDed = num(prof, "unpaidDed", cur?.unpaidDed ?: 0.0),
            extraComponents = extra,
            nightTiffinRules = rules ?: cur?.nightTiffinRules)
    }

    /** profile এলে কাঠামোও হালনাগাদ (restore/লগইন — মূল getU-এর মতো) */
    fun applyProfileStructure(
        prof: JSONObject,
        rules: List<SalaryCalculator.NightTiffinRule>? = null
    ) {
        structureFromProfileJson(prof, rules)?.let { saveStructure(it) }
            ?: rules?.let { r ->
                val current = loadStructure()
                    ?: SalaryStructureData.fromTotal(0.0)
                saveStructure(current.copy(nightTiffinRules = r))
            }
    }

    // ----- পে স্লিপ ডিজাইন -----
    var slipTheme: String
        get() = prefs.getString(key("slip_theme"), "emerald") ?: "emerald"
        set(v) = prefs.edit().putString(key("slip_theme"), v).apply()
}
