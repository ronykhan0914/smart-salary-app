package com.ronykhan.smart.salary.salary

/**
 * অফিস পে-স্লিপ নমুনার OCR লেআউটের বিশুদ্ধ logic — মূল
 * ssNormalizeOcrLine()/ssTemplateValueForLabel()/ssRenderOcrPayslip() হুবহু।
 *
 * ছবি থেকে লেখা পড়ে ML Kit (util/PayslipOcr.kt, bundled model,
 * অফলাইন)। সীমা: ML Kit-এ বাংলা script model নেই, মূল Tesseract.js
 * (ben+eng)-এর মতো বাংলা লেবেল পড়া যায় না — ইংরেজি লেবেল ও সংখ্যা
 * মিললে ক্ষেত্র ভরে, না মিললে হাতে বসাতে হয়।
 */
object OcrPayslipLayout {

    /** OCR লাইন পরিষ্কার: normalize, ফাঁকা বাদ, ক্রম রেখে সর্বোচ্চ ১২০ লাইন */
    fun cleanLines(lines: List<String>): List<String> =
        lines.map { normalizeLine(it) }.filter { it.isNotEmpty() }.take(120)

    /** ssNormalizeOcrLine() হুবহু */
    fun normalizeLine(text: String): String =
        text.replace(Regex("[|¦]"), "I").replace(Regex("[•·]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    /** পে-স্লিপের মানসমূহ (মূল ctx) — সবই প্রদর্শনের লেখা */
    data class Values(
        val name: String = "", val designation: String = "", val id: String = "",
        val period: String = "", val basic: String = "", val house: String = "",
        val medical: String = "", val travel: String = "", val tiffin: String = "",
        val food: String = "", val attendance: String = "", val ot: String = "",
        val night: String = "", val shift: String = "", val festival: String = "",
        val bonus: String = "", val fund: String = "",
        val governmentLeave: String = "", val otherLeave: String = "",
        val casualLeave: String = "", val compensatoryLeave: String = "",
        val earnedLeave: String = "", val unpaidLeave: String = "",
        val illnessLeave: String = "", val umrahLeave: String = "",
        val specialLeave: String = "", val absence: String = "",
        val deductions: String = "", val gross: String = "", val net: String = "",
        val company: String = ""
    )

    /** ssTemplateValueForLabel() হুবহু ক্রমে; না মিললে ফাঁকা */
    fun valueForLabel(label: String, v: Values): String {
        val t = label.lowercase()
        val map = listOf(
            Regex("name|নাম|employee|কর্মী") to v.name,
            Regex("designation|পদবি|পদ|design") to v.designation,
            Regex("id\\b|emp.?\\s*id|কার্ড|আইডি") to v.id,
            Regex("month|মাস|period|বেতনকাল") to v.period,
            Regex("basic|মূল বেতন|মজুরি") to v.basic,
            Regex("house|বাড়ি|বাড়ি|ভাড়া|ভাড়া") to v.house,
            Regex("medical|চিকিৎসা") to v.medical,
            Regex("transport|travel|যাতায়াত|যাতায়াত|বাস") to v.travel,
            Regex("tiffin|টিফিন") to v.tiffin,
            Regex("food|খাদ্য") to v.food,
            Regex("attendance|হাজিরা") to v.attendance,
            Regex("overtime|over time|ওভারটাইম|ওটি") to v.ot,
            Regex("night|নাইট") to v.night,
            Regex("shift|শিফট") to v.shift,
            Regex("festival|উৎসব") to v.festival,
            Regex("bonus|বোনাস") to v.bonus,
            Regex("fund|provident|ভবিষ্যৎ তহবিল") to v.fund,
            Regex("government holiday|সরকারি ছুটি") to v.governmentLeave,
            Regex("other leave|অন্যান্য ছুটি") to v.otherLeave,
            Regex("casual leave|নৈমিত্তিক ছুটি") to v.casualLeave,
            Regex("compensatory leave|কম্পেনসেটরি ছুটি") to v.compensatoryLeave,
            Regex("earned leave|অর্জিত ছুটি") to v.earnedLeave,
            Regex("unpaid leave|বিনা বেতন ছুটি") to v.unpaidLeave,
            Regex("sick leave|অসুস্থতা ছুটি") to v.illnessLeave,
            Regex("umrah|উমরাহ") to v.umrahLeave,
            Regex("special leave|স্পেশাল ছুটি") to v.specialLeave,
            Regex("absence|অনুপস্থিতি") to v.absence,
            Regex("deduct|কর্তন|কাট") to v.deductions,
            Regex("gross|মোট প্রদেয়|মোট প্রদেয়|মোট আয়") to v.gross,
            Regex("net|payable|নেট|প্রাপ্ত|হাতে") to v.net,
            Regex("company|প্রতিষ্ঠান|কোম্পানি|অফিস") to v.company
        )
        for ((re, value) in map) if (re.containsMatchIn(t) && value.isNotEmpty()) return value
        return ""
    }

    /**
     * OCR লাইনের ক্রম অনুযায়ী মেলা সারি; মূল ssRenderOcrPayslip()-এর মতো
     * ৪টির কম মিললে কাস্টম লেআউট দেখানো হয় না (ফাঁকা তালিকা)।
     */
    fun matchedRows(lines: List<String>, v: Values): List<Pair<String, String>> {
        val matched = lines.map { it to valueForLabel(it, v) }.filter { it.second.isNotEmpty() }
        return if (matched.size < 4) emptyList() else matched
    }
}
