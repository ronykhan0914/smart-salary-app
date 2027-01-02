package com.ronykhan.smart.salary.ui

import java.time.LocalDate

/**
 * Batch 3 বিশুদ্ধ হিসাব (Android/Compose নির্ভরতা ছাড়া, unit test-যোগ্য):
 * চাকরির বয়স, ব্যাকগ্রাউন্ড pattern/design যাচাই, PDF পৃষ্ঠা ভাগ।
 */

/** আমার চাকরির বয়স (মূল jobTenureParts হুবহু): পূর্ণ বছর → পূর্ণ মাস →
 *  অবশিষ্ট দিন, মাসের শেষ দিনে clamp। ফেরত (দিন, মাস, বছর)। */
fun jobTenureParts(doj: String, today: LocalDate = LocalDate.now()):
        Triple<Int, Int, Int> {
    val start = runCatching { LocalDate.parse(doj.trim()) }.getOrNull()
        ?: return Triple(0, 0, 0)
    if (start.isAfter(today)) return Triple(0, 0, 0)
    fun addMonths(count: Long): LocalDate {
        val target = start.plusMonths(count)
        val last = target.lengthOfMonth()
        return target.withDayOfMonth(minOf(start.dayOfMonth, last))
    }
    var years = 0
    while (!addMonths((years + 1) * 12L).isAfter(today)) years++
    var months = 0
    while (!addMonths(years * 12L + months + 1).isAfter(today)) months++
    val anchor = addMonths(years * 12L + months)
    val days = (today.toEpochDay() - anchor.toEpochDay()).toInt().coerceAtLeast(0)
    return Triple(days, months, years)
}

val BG_PATTERNS = listOf("emerald", "gold", "night", "arch")
val BG_DESIGNS = listOf("emerald", "gold", "night", "teal", "violet")

fun validBgPattern(v: String): String = if (v in BG_PATTERNS) v else "emerald"
fun validBgDesign(v: String): String = if (v in BG_DESIGNS) v else "emerald"

/** PDF লেখা পৃষ্ঠা অনুযায়ী ভাগ */
fun paginateLines(lines: List<String>, linesPerPage: Int): List<List<String>> {
    require(linesPerPage > 0)
    if (lines.isEmpty()) return listOf(emptyList())
    return lines.chunked(linesPerPage)
}
