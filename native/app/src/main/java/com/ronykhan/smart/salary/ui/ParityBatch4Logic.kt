package com.ronykhan.smart.salary.ui

import com.ronykhan.smart.salary.salary.MonthlyRecord

/**
 * Batch 4 parity-র pure যুক্তি (unit test চলে):
 * - release notice: মূল releaseNoticePending() হুবহু চাবি
 *   `smart_salary_update_ack_<APP_VERSION>`; নতুন সংস্করণে একবার।
 * - APK update: মূল isNewer() হুবহু (সংখ্যার অংশ তুলনা)।
 * - শীট আমদানি: মূল importSalarySheet() যাচাই হুবহু — header alias,
 *   সারি যাচাই, ডুপ্লিকেট মাসে পুরো আমদানি বাতিল, আগে থাকা মাস বাদ,
 *   নিশ্চিতকরণের আগে সারাংশ। কোনো তথ্য এখানে সংরক্ষিত হয় না।
 */
object ParityBatch4Logic {

    // ---------- release notice / update check ----------

    fun releaseAckKey(version: String): String =
        "smart_salary_update_ack_$version"

    /** ack মান "yes" না হলেই notice বাকি (মূল releaseNoticePending) */
    fun releaseNoticePending(ackValue: String?): Boolean = ackValue != "yes"

    /** মূল versionParts()/isNewer(): dot-অংশ ধরে তুলনা
     *  ("v1.0.2654-build2654" → [1,0,2654]; build অংশ আলাদা নয়) */
    fun isNewerVersion(latest: String, installed: String): Boolean {
        fun parts(v: String): List<Int> = v.trim().trimStart('v', 'V')
            .split('.').map { seg ->
                seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(latest); val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x > y) return true
            if (x < y) return false
        }
        return false
    }

    /** মূল showUpdate(): Smart-Salary.apk asset থাকলেই আপডেট দেখায় */
    fun updateAvailable(
        tag: String, assetNames: List<String>, installedVersion: String
    ): Boolean = tag.isNotBlank() && "Smart-Salary.apk" in assetNames &&
        isNewerVersion(tag, installedVersion)

    // ---------- শীট আমদানি যাচাই (importSalarySheet হুবহু) ----------

    data class ImportRow(
        val year: Int, val month: Int, val pay: Double,
        val fund: Double = 0.0, val otHours: Double? = null
    )

    sealed class ImportCheck {
        data class Error(val message: String) : ImportCheck()
        data class Ready(
            val parsed: List<ImportRow>, val fresh: List<ImportRow>,
            val duplicates: Int, val years: List<Int>, val totalPay: Double
        ) : ImportCheck() {
            /** মূল confirm() বার্তা হুবহু */
            fun confirmMessage(): String =
                "শীট যাচাই সম্পন্ন।\n\n" +
                    "মোট বৈধ সারি: ${parsed.size}\n" +
                    "নতুন মাস যোগ হবে: ${fresh.size}\n" +
                    "আগে থাকা মাস বাদ: $duplicates\n" +
                    "আমদানিকৃত হাতে প্রাপ্ত মোট: ৳${"%,.0f".format(totalPay)}\n" +
                    "বছর: ${years.joinToString(", ")}\n\n" +
                    "নতুন মাসগুলো যোগ করবেন? আগের তথ্য অপরিবর্তিত থাকবে।"
        }
    }

    private val MONTHS_EN = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december")
    private val MONTHS_BN = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")

    /** মূল sheetMonth() হুবহু */
    fun sheetMonth(v: String?): Int {
        val z = (v ?: "").trim().lowercase()
        val n = z.toDoubleOrNull()
        if (n != null && n == n.toInt().toDouble() && n.toInt() in 1..12)
            return n.toInt()
        // তারিখ-ফরম্যাট ছাড়া Excel serial মাস-কলামে এলে মাস বের করা
        if (n != null && n == n.toLong().toDouble() && n in 20000.0..100000.0) {
            val iso = com.ronykhan.smart.salary.util.ExcelDates
                .serialToIso(n)
            if (iso != null) return iso.substring(5, 7).toInt()
        }
        var i = MONTHS_EN.indexOfFirst { z == it || z.startsWith(it.take(3)) }
        if (i < 0) i = MONTHS_BN.indexOfFirst { z == it || z.startsWith(it.take(3)) }
        if (i >= 0) return i + 1
        val d = Regex("(?:^|[-/ .])(0?[1-9]|1[0-2])(?:$|[-/ .])").find(z)
        return d?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    /** মূল sheetHeaderKey() হুবহু */
    fun sheetHeaderKey(v: String?): String =
        (v ?: "").replace("\uFEFF", "")
            .replace(Regex("[\u200B-\u200D\uFEFF]"), "")
            .trim().lowercase()
            .replace(Regex("[\\s_\\-()৳.,:;]+"), "")

    /** মূল parseSalaryNumber(): বাংলা অঙ্ক, ৳, কমা, ফাঁকা বাদ */
    fun parseSalaryNumber(v: String?): Double {
        val bn = "০১২৩৪৫৬৭৮৯"
        val s = (v ?: "").trim()
            .map { c -> val i = bn.indexOf(c); if (i >= 0) '0' + i else c }
            .joinToString("")
            .replace(Regex("[৳,\\s]"), "")
        if (s.isEmpty()) return 0.0
        return s.toDoubleOrNull() ?: Double.NaN
    }

    /** মূল parseCsvRows(): delimiter অনুমান + quoted cell */
    fun parseCsvRows(text: String): List<List<String>> {
        val first = text.split(Regex("\\r?\\n"), limit = 2).firstOrNull() ?: ""
        val delim = when {
            first.count { it == ';' } > first.count { it == ',' } -> ';'
            first.count { it == '\t' } > first.count { it == ',' } -> '\t'
            else -> ','
        }
        val out = mutableListOf<List<String>>()
        var row = mutableListOf<String>(); var cell = StringBuilder()
        var quoted = false; var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    if (quoted && i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"'); i++
                    } else quoted = !quoted
                }
                ch == delim && !quoted -> { row.add(cell.toString()); cell = StringBuilder() }
                (ch == '\n' || ch == '\r') && !quoted -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row.add(cell.toString()); cell = StringBuilder()
                    if (row.any { it.trim().isNotEmpty() }) out.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        row.add(cell.toString())
        if (row.any { it.trim().isNotEmpty() }) out.add(row)
        return out
    }

    private val ALIASES = mapOf(
        "y" to listOf("year", "বছর", "সাল"),
        "m" to listOf("month", "মাস"),
        "pay" to listOf("takehomepay", "receivedsalary", "salaryreceived",
            "pay", "netpay", "প্রাপ্তবেতন", "হাতেপ্রাপ্তবেতন", "হাতেপ্রাপ্তটাকা",
            "হাতেপাওয়াটাকা", "হাতেপাওয়াটাকা", "মোটবেতন"),
        "fund" to listOf("providentfund", "fund", "pf", "তহবিল",
            "ভবিষ্যৎতহবিল", "তহবিলকর্তন"),
        "oh" to listOf("othours", "overtimehours", "ot", "ওভারটাইমঘণ্টা",
            "ওভারটাইমঘন্টা", "ওটিঘণ্টা", "ওটিঘন্টা")
    )

    /**
     * header-সহ সারি যাচাই (মূল importSalarySheet-এর যাচাই অংশ হুবহু)।
     * existing = আগে সংরক্ষিত মাসের চাবি "y-m"।
     */
    fun checkSheetRows(
        rows: List<List<String>>, existing: Set<String>
    ): ImportCheck {
        if (rows.size < 2) return ImportCheck.Error("শীটে কোনো ডাটা নেই")
        val headers = rows[0].map { it.replace("\uFEFF", "").trim() }
        val normalized = headers.withIndex()
            .associate { sheetHeaderKey(it.value) to it.index }
        fun find(key: String): Int? {
            for (alias in ALIASES[key].orEmpty()) {
                val idx = normalized[sheetHeaderKey(alias)]
                if (idx != null) return idx
            }
            return null
        }
        val ky = find("y"); val km = find("m"); val kp = find("pay")
        val kf = find("fund"); val ko = find("oh")
        if (ky == null || km == null || kp == null) return ImportCheck.Error(
            "বছর, মাস ও হাতে প্রাপ্ত বেতন—এই তিনটি কলাম আবশ্যক। " +
                "নমুনা শীট ডাউনলোড করে কলামের নাম মিলিয়ে নিন।")
        val parsed = mutableListOf<ImportRow>()
        val errors = mutableListOf<Int>()
        rows.drop(1).forEachIndexed { i, cells ->
            if (cells.all { it.trim().isEmpty() }) return@forEachIndexed
            fun cell(idx: Int?) = idx?.let { cells.getOrNull(it) } ?: ""
            val y = parseSalaryNumber(cell(ky))
            val m = sheetMonth(cell(km))
            val pay = parseSalaryNumber(cell(kp))
            val fund = if (kf != null) parseSalaryNumber(cell(kf)) else 0.0
            val oh = if (ko != null) parseSalaryNumber(cell(ko)) else 0.0
            if (y.isNaN() || y != y.toInt().toDouble() || y < 2000 || y > 2100 ||
                m == 0 || !pay.isFinite() || pay < 0 ||
                !fund.isFinite() || fund < 0 || !oh.isFinite() || oh < 0) {
                errors.add(i + 2); return@forEachIndexed
            }
            parsed.add(ImportRow(y.toInt(), m, pay, fund,
                if (oh == 0.0) null else oh))
        }
        if (errors.isNotEmpty()) return ImportCheck.Error(
            "শীটের ${errors.take(8).joinToString(", ")} নম্বর সারিতে ভুল বা " +
                "অসম্পূর্ণ তথ্য আছে। কোনো তথ্য আমদানি করা হয়নি।")
        val seen = mutableSetOf<String>()
        for (x in parsed) {
            val key = "${x.year}-${x.month}"
            if (!seen.add(key)) return ImportCheck.Error(
                "একই বছর ও মাসের একাধিক সারি আছে ($key)। " +
                    "ডুপ্লিকেট সারি ঠিক করে আবার দিন।")
        }
        val fresh = parsed.filter { "${it.year}-${it.month}" !in existing }
        if (fresh.isEmpty()) return ImportCheck.Error(
            "নতুন কোনো মাস পাওয়া যায়নি। সব মাস আগেই সংরক্ষিত আছে।")
        return ImportCheck.Ready(
            parsed = parsed, fresh = fresh,
            duplicates = parsed.size - fresh.size,
            years = fresh.map { it.year }.distinct().sorted(),
            totalPay = fresh.sumOf { it.pay })
    }

    /** যাচাই পাস করা সারি → MonthlyRecord (মূল src:'sheet-import', manualPay) */
    fun toRecord(r: ImportRow): MonthlyRecord = MonthlyRecord(
        y = r.year, m = r.month, pay = r.pay, fund = r.fund,
        oh = r.otHours, manualFields = true,
        manualPay = r.pay, src = "sheet-import",
        hasBonus = false, hasFestival = false)

    /** মূল downloadSalaryImportTemplate() হুবহু */
    const val TEMPLATE_CSV =
        "year,month,take_home_pay,provident_fund,ot_hours\n" +
            "2024,January,25000,1500,12\n2024,February,26000,1500,14\n"
    const val TEMPLATE_NAME = "Smart-Salary-Import-Template.csv"
}
