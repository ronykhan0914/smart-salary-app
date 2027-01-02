package com.ronykhan.taqwa.feature.ui

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * মূল অ্যাপের (index.html) সংখ্যা ফরম্যাট হুবহু:
 *   const bn = n => Number(n).toLocaleString('bn-BD', {maximumFractionDigits: 2});
 *   const tk = n => '৳' + bn(n);
 *   const bnYear = y => String(...).replace(/[0-9]/g, d => '০১২৩৪৫৬৭৮৯'[d]);
 *
 * অর্থাৎ: বাংলা অঙ্ক, bn-BD (লাখ-ভিত্তিক) হাজার-বিভাজক, সর্বোচ্চ ২ দশমিক
 * (অপ্রয়োজনীয় শূন্য বাদ), টাকার আগে ৳ উপসর্গ (পরে ফাঁক নেই)।
 *
 * নোট: top-level `tk(Double)` এখানে রাখা যায়নি, কারণ Stage3Screens.kt-তে
 * আগের ইংরেজি-সংখ্যার `fun tk(v: Double)` এখনো আছে — একই প্যাকেজে দুটি
 * হলে redeclaration compile error হবে। তাই টাকার ফরম্যাট [BnFormat.tk]।
 * ওই পুরোনো tk সরিয়ে এই ফাইলেরটায় বদলালে সব স্ক্রিনে বাংলা সংখ্যা আসবে।
 */
object BnFormat {
    private const val DIGITS = "০১২৩৪৫৬৭৮৯"

    /** যেকোনো লেখার ইংরেজি অঙ্ক বাংলা অঙ্কে বদলায়। */
    fun digits(text: String): String =
        text.map { if (it in '0'..'9') DIGITS[it - '0'] else it }.joinToString("")

    /** bn(): bn-BD locale, সর্বোচ্চ ২ দশমিক। */
    fun bn(n: Number): String {
        if (n is Double && (n.isNaN() || n.isInfinite())) return digits(n.toString())
        val value = BigDecimal(n.toString()).setScale(2, RoundingMode.HALF_UP)
        val negative = value.signum() < 0
        val plain = value.abs().toPlainString()
        val intPart = plain.substringBefore('.')
        var fracPart = plain.substringAfter('.', "").trimEnd('0')
        if (fracPart.isNotEmpty()) fracPart = ".$fracPart"
        val grouped = groupIndian(intPart)
        return digits((if (negative) "-" else "") + grouped + fracPart)
    }

    /** tk(): '৳' + bn(n) — মূল অ্যাপ হুবহু। */
    fun tk(n: Number): String = "৳" + bn(n)

    /** bnYear(): বছর শুধু অঙ্ক বদলে (বিভাজক ছাড়া), যেমন ২০২৬। */
    fun bnYear(year: Int): String = digits(year.toString())

    /** bn-BD গ্রুপিং: শেষ ৩ অঙ্ক, তারপর প্রতি ২ অঙ্কে কমা (লাখ/কোটি)। */
    private fun groupIndian(intPart: String): String {
        if (intPart.length <= 3) return intPart
        val last3 = intPart.takeLast(3)
        var rest = intPart.dropLast(3)
        val parts = mutableListOf<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return (parts + last3).joinToString(",")
    }
}

/** মূল bn() — top-level, যাতে সব স্ক্রিন সরাসরি bn(x) লিখতে পারে। */
fun bn(n: Number): String = BnFormat.bn(n)

/** মূল bnYear() — top-level। */
fun bnYear(year: Int): String = BnFormat.bnYear(year)
