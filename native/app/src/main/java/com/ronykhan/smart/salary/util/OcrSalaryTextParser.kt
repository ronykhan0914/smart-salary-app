package com.ronykhan.smart.salary.util

/**
 * অফিস পে-স্লিপ ছবির OCR লেখা থেকে বেতন কাঠামোর মান বের করা।
 *
 * এটি শুধু লেখা-বিশ্লেষণ অংশ (pure Kotlin, unit test চলে)। ছবি থেকে লেখা
 * পড়ার ইঞ্জিন (ML Kit Text Recognition) এখনো যোগ হয়নি — সেটির জন্য
 * app/build.gradle.kts-এ dependency ও SalaryStructureScreen-এ wiring লাগবে
 * (দুটোই এই worker-এর অনুমোদিত সীমার বাইরে)।
 *
 * বাংলা ও ইংরেজি দুই ধরনের লেবেলই খোঁজা হয়; বাংলা অঙ্ক ইংরেজিতে বদলে
 * সংখ্যা পড়া হয়। যা পাওয়া যাবে না তা null — ভুল মান বসানো হয় না।
 */
object OcrSalaryTextParser {
    data class Fields(
        val basic: Double? = null, val houseRent: Double? = null,
        val medical: Double? = null, val travel: Double? = null,
        val food: Double? = null, val gross: Double? = null,
        val netPayable: Double? = null
    ) {
        val foundCount: Int
            get() = listOf(basic, houseRent, medical, travel, food, gross,
                netPayable).count { it != null }
    }

    private val LABELS: List<Pair<String, List<String>>> = listOf(
        "basic" to listOf("basic", "মূল বেতন", "মূল মজুরি", "মূল মজুরী"),
        "houseRent" to listOf("house rent", "বাড়ি ভাড়া", "বাসা ভাড়া"),
        "medical" to listOf("medical", "চিকিৎসা"),
        "travel" to listOf("travel", "conveyance", "transport",
            "যাতায়াত", "পরিবহন"),
        "food" to listOf("food", "খাদ্য", "খাবার"),
        "gross" to listOf("gross", "মোট বেতন", "সর্বমোট বেতন", "মোট প্রাপ্য"),
        "netPayable" to listOf("net payable", "net pay", "নেট প্রদেয়",
            "হাতে প্রাপ্ত", "প্রদেয়")
    )

    private val NUMBER = Regex("""\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?""")

    fun parse(text: String): Fields {
        val found = HashMap<String, Double>()
        for (rawLine in text.lines()) {
            val line = toEnglishDigits(rawLine).trim()
            if (line.isEmpty()) continue
            val lower = line.lowercase()
            for ((field, labels) in LABELS) {
                if (found.containsKey(field)) continue
                val label = labels.firstOrNull { lower.contains(it) } ?: continue
                // লেবেলের পরের অংশে প্রথম সংখ্যাটাই ওই ক্ষেত্রের মান
                val after = line.substring(
                    lower.indexOf(label) + label.length)
                val value = NUMBER.find(after)?.value
                    ?.replace(",", "")?.toDoubleOrNull()
                if (value != null && value > 0) found[field] = value
            }
        }
        return Fields(
            basic = found["basic"], houseRent = found["houseRent"],
            medical = found["medical"], travel = found["travel"],
            food = found["food"], gross = found["gross"],
            netPayable = found["netPayable"])
    }

    fun toEnglishDigits(text: String): String {
        val bn = "০১২৩৪৫৬৭৮৯"
        return buildString(text.length) {
            for (ch in text) {
                val i = bn.indexOf(ch)
                append(if (i >= 0) '0' + i else ch)
            }
        }
    }
}
