package com.ronykhan.taqwa.feature

import android.content.Context
import java.util.Locale

/**
 * বাংলাদেশের পূর্ণ অবস্থান-তালিকা (বিভাগ → জেলা → উপজেলা/সিটি কর্পোরেশন →
 * ইউনিয়ন/পৌরসভা/সিটি থানা/বিশেষ এলাকা → গ্রাম/মৌজা/পৌর এলাকা/সিটি এলাকা)।
 *
 * ডেটা উৎস: "Bangladesh Geo by Sharif Uddin Jumman (Jummania)",
 * https://geo.jummania.com/ — ডেটা লাইসেন্স CC BY 4.0
 * (https://creativecommons.org/licenses/by/4.0/)।
 * অভিযোজন: ক্ষেত্র বাছাই, স্থানাঙ্ক ৫ দশমিক পর্যন্ত, সিটি এলাকা তাদের থানা
 * অনুযায়ী গোষ্ঠীভুক্ত, ইউনিয়ন/থানা-বিহীন মৌজা প্রমাণিত সংযোগ (গ্রাম/সিটি
 * এলাকার উল্লেখ) থাকলে সেই ইউনিয়ন/থানায় যুক্ত। নাম বদলানো হয়নি; বাংলা নাম
 * না থাকলে ইংরেজি নাম দেখানো হয়, অনুমানী বাংলা নাম বসানো হয়নি।
 * উৎস repo: jummania/Bangladesh-Geo, commit
 * bd650197d287dfe697e2e7312003fd60da4b9c5d। 2027-01-02: নবগঠিত
 * ইউনিয়নগুলোর (বাকই দক্ষিণ, হতেয়া রাজাবাড়ী, ভুরিয়া, ইন্দুরকানী সদর,
 * আহম্মদপুর, গোয়াইনঘাট সদর, ব্রাহ্মণডুরা) গ্রাম/মৌজা মাতৃ-ইউনিয়ন থেকে
 * সঠিক ইউনিয়নে সরানো হয়েছে এবং মধ্য জাফলং ও বিছনাকান্দি ইউনিয়নের
 * নোড যোগ হয়েছে (সরকারি ইউপি পোর্টাল/গেজেট-সংবাদ অনুযায়ী); কোনো
 * গ্রাম যোগ/বাদ হয়নি (মোট ৯০,০৪৯ অপরিবর্তিত), যাচাইহীন সীমান্তবর্তী
 * গ্রাম আগের জায়গাতেই আছে।
 *
 * সংখ্যা (উৎস থেকে গোনা): ৮ বিভাগ, ৬৪ জেলা, ৫০৩ উপজেলা,
 * ১৩ সিটি কর্পোরেশন, ৪,৫৮৪ ইউনিয়ন, ৩২৫ পৌরসভা, ১০৬ সিটি থানা-গোষ্ঠী,
 * ১২ বিশেষ এলাকা; গ্রাম/মৌজা/এলাকা BdVillages-এ (১,৬৮,৪৪০টি)।
 *
 * Asset দুটি: bangladesh-geo.txt (এই hierarchy, প্রয়োজনে একবার পড়া হয়)
 * ও bangladesh-places-1..4.txt (গ্রাম/মৌজা/এলাকা; BdVillages)। অ্যাপ চালুর
 * সময় কোনোটিই পড়া হয় না — অবস্থান বাছাই/খোঁজা/GPS-এর সময়ই লোড হয়।
 */
data class BdUnion(
    val name: String, val lat: Double?, val lon: Double?,
    val nameEn: String = "", val nameBnFull: String = "",
    val kind: Char = 'N', val index: Int = -1,
    val leafOffset: Long = 0L, val leafCount: Int = 0
)

data class BdUpazila(
    val name: String, val lat: Double?, val lon: Double?,
    val unions: List<BdUnion>,
    val nameEn: String = "", val nameBnFull: String = "",
    val kind: Char = 'U', val index: Int = -1
)

data class BdDistrict(
    val name: String, val lat: Double?, val lon: Double?,
    val upazilas: List<BdUpazila>,
    val nameEn: String = "", val nameBnFull: String = "", val index: Int = -1
)

data class BdDivision(
    val name: String, val lat: Double?, val lon: Double?,
    val districts: List<BdDistrict>,
    val nameEn: String = "", val nameBnFull: String = "", val index: Int = -1
)

/** খোঁজা/GPS থেকে পাওয়া একটি স্থান, পূর্ণ পথসহ। */
data class BdPlaceHit(
    val name: String,
    val nameEn: String,
    val kind: Char,
    val lat: Double?,
    val lon: Double?,
    val division: String = "",
    val district: String = "",
    val upazila: String = "",
    val union: String = "",
    val village: String = "",
    val sub: String = "",
    val distanceKm: Double? = null
) {
    /** ধরনের বাংলা নাম (UI-তে পথের সঙ্গে দেখানোর জন্য)। */
    val kindLabelBn: String
        get() = when (kind) {
            'D' -> "বিভাগ"; 'Z' -> "জেলা"; 'U' -> "উপজেলা"
            'C' -> "সিটি কর্পোরেশন"; 'N' -> "ইউনিয়ন"; 'P' -> "পৌরসভা"
            'T' -> "থানা"; 'S' -> "বিশেষ এলাকা"; 'V' -> "গ্রাম"
            'M' -> "মৌজা"; 'A' -> "পৌর এলাকা"; 'Y' -> "সিটি এলাকা"
            else -> "এলাকা"
        }
}

/**
 * নামের স্বাভাবিকীকরণ ও প্রদর্শন-নাম পরিষ্কার — খোঁজায় বাংলা/ইংরেজি দুটোই,
 * বানান-ভিন্নতা সহ্য করে (য়/য, ড়/ড, শ/ষ/স, ণ/ন, জ/য, ঈ/ই, ঊ/উ;
 * ইংরেজিতে ph/f, bh/v/b, z/j, ee/i, oo/u, দ্বিত্ব ব্যঞ্জন ইত্যাদি)।
 * বিশুদ্ধ function — unit test হয়।
 */
internal object BdNameNorm {

    private val suffixBn = listOf(
        "সিটি কর্পোরেশন", "ইউনিয়ন পরিষদ", "ইউনিয়ন পরিষদ", "ইউনিয়ন",
        "ইউনিয়ন", "উপজেলা", "পৌরসভা", "জেলা", "থানা", "পরিষদ", "নং"
    )
    private val suffixEn = listOf(
        "city corporation", "union", "upazila", "district",
        "paurashava", "thana", "parshad"
    )

    /** প্রদর্শন-নাম: সাধারণ প্রত্যয় (জেলা/উপজেলা/ইউনিয়ন) বাদ, মূল নাম অক্ষত। */
    fun displayBn(kind: Char, bnFull: String, enFull: String): String {
        val bn = bnFull.trim()
        if (bn.isEmpty()) return enFull.trim()
        var s = bn
        when (kind) {
            'Z' -> s = s.removeSuffix("জেলা").trim()
            'U' -> {
                if (s.startsWith("উপজেলা ")) s = s.removePrefix("উপজেলা ").trim()
                s = s.substringBefore(',').trim()
                s = s.removeSuffix("উপজেলা").trim()
            }
            'N' -> {
                s = s.substringBefore(',').trim()
                for (suf in listOf(
                    "ইউনিয়ন পরিষদ", "ইউনিয়ন পরিষদ", "ইউনিয়ন", "ইউনিয়ন",
                    "ইউনিযন", "ইউিনয়ন", "ইউনয়ন", "ই্‌উনিয়ন", "ইউনিয়",
                    "ইউনিয়নের"
                )) {
                    if (s.endsWith(suf)) { s = s.removeSuffix(suf).trim(); break }
                }
                s = s.removeSuffix("।").trim()
            }
        }
        return s.ifEmpty { bn }
    }

    fun displayEn(kind: Char, enFull: String): String {
        var s = enFull.trim()
        when (kind) {
            'Z' -> s = s.removeSuffix(" District").trim()
            'U' -> s = s.removeSuffix(" Upazila").trim()
            'N' -> s = s.removeSuffix(" Union").trim()
        }
        return s.ifEmpty { enFull.trim() }
    }

    /**
     * খোঁজা/মেলানোর চাবি: ছোট হাতের, বিরামচিহ্ন বাদ, বানান-ভিন্নতা এক করা,
     * শেষের সাধারণ প্রত্যয় (ইউনিয়ন/উপজেলা/জেলা/union/upazila…) বাদ,
     * শুরুর নম্বর (১ নং…) বাদ।
     */
    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        var s = raw.trim().lowercase(Locale.ROOT)
        s = s.replace("য়", "য").replace("ড়", "ড").replace("ঢ়", "ঢ")
        val sb = StringBuilder(s.length)
        var lastSpace = true
        for (ch in s) {
            if (ch == 'ঁ' || ch == 'ঃ' || ch == '\u200C' || ch == '\u200D') continue
            val c = when (ch) {
                'ঈ' -> 'ই'; 'ঊ' -> 'উ'; 'শ', 'ষ' -> 'স'; 'ণ' -> 'ন'
                'জ' -> 'য'; 'ং' -> 'ঙ'
                '০' -> '0'; '১' -> '1'; '২' -> '2'; '৩' -> '3'; '৪' -> '4'
                '৫' -> '5'; '৬' -> '6'; '৭' -> '7'; '৮' -> '8'; '৯' -> '9'
                'ৎ' -> 'ত'
                else -> ch
            }
            if (c.isLetterOrDigit()) {
                sb.append(c); lastSpace = false
            } else if (!lastSpace) {
                sb.append(' '); lastSpace = true
            }
        }
        s = sb.toString().trim()
        // সংখ্যার শুরুর শূন্য বাদ ("ওয়ার্ড ০৩"/"Ward 03" খুঁজতে
        // "ওয়ার্ড ৩"/"ward 3" লিখলেও মিলবে)
        if (s.any { it.isDigit() }) {
            s = s.split(' ').joinToString(" ") { tok ->
                if (tok.isNotEmpty() && tok.all { it.isDigit() }) {
                    tok.trimStart('0').ifEmpty { "0" }
                } else tok
            }
        }
        if (s.any { it in 'a'..'z' }) {
            s = s.replace("ph", "f").replace("bh", "v")
                .replace('v', 'b').replace('z', 'j')
                .replace("chh", "ch").replace("ee", "i")
                .replace("oo", "u").replace("aa", "a")
            // দ্বিত্ব ব্যঞ্জন এক করা (cumilla/comilla জাতীয় ভিন্নতা সহ্য)
            val out = StringBuilder(s.length)
            var prev = ' '
            for (c in s) {
                if (c == prev && c in "bcdfghjklmnpqrstwx") continue
                out.append(c); prev = c
            }
            s = out.toString()
        }
        for (n in suffixBnNorm) {
            if (s.length > n.length && s.endsWith(" $n")) {
                s = s.dropLast(n.length + 1).trim(); break
            }
        }
        for (suf in suffixEn) {
            if (s.length > suf.length && s.endsWith(" $suf")) {
                s = s.dropLast(suf.length + 1).trim(); break
            }
        }
        // শুরুর নম্বর বাদ ("১ নং কয়া" -> "কয়া"; নং আগেই প্রত্যয়ে বাদ নয়,
        // কারণ তা মাঝখানে থাকে — তাই আলাদা করে)
        val parts = s.split(' ')
        if (parts.size > 1 && parts[0].all { it.isDigit() }) {
            s = parts.drop(1).joinToString(" ")
            val nong = nongNorm
            if (s == nong) s = ""
            else if (s.startsWith("$nong ")) s = s.removePrefix("$nong ").trim()
        }
        return s
    }

    private val suffixBnNorm: List<String> by lazy { suffixBn.map { normalizeSuffix(it) } }
    private val nongNorm: String by lazy { normalizeSuffix("নং") }

    private fun normalizeSuffix(suf: String): String {
        var s = suf.replace("য়", "য").replace("ড়", "ড").replace("ঢ়", "ঢ")
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                'ঈ' -> sb.append('ই'); 'ঊ' -> sb.append('উ')
                'শ', 'ষ' -> sb.append('স'); 'ণ' -> sb.append('ন')
                'জ' -> sb.append('য'); 'ং' -> sb.append('ঙ')
                'ঁ', 'ঃ' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** সীমাবদ্ধ Levenshtein দূরত্ব; limit ছাড়ালে limit+1। */
    fun editDistance(a: String, b: String, limit: Int = 2): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > limit) return limit + 1
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }
}

/** hierarchy-র একটি নোড (সমতল তালিকায়, পথ বের করার জন্য)। */
internal data class BdGeoNode(
    val kind: Char,
    val parent: Int,
    val name: String,
    val nameEn: String,
    val nameBnFull: String,
    val nameEnFull: String,
    val lat: Double?,
    val lon: Double?,
    val bbsCode: String,
    val index: Int,
    val leafOffset: Long = 0L,
    val leafCount: Int = 0
) {
    val normBn: String = BdNameNorm.normalize(nameBnFull)
    val normEn: String = BdNameNorm.normalize(nameEnFull)
}

internal class BdGeoModel(
    val divisions: List<BdDivision>,
    val divisionNodes: List<BdGeoNode>,
    val districtNodes: List<BdGeoNode>,
    val upazilaNodes: List<BdGeoNode>,
    val unionNodes: List<BdGeoNode>
) {
    /** ইউনিয়ন-স্তরের নোড থেকে (বিভাগ, জেলা, উপজেলা-স্তর, ইউনিয়ন-স্তর)। */
    fun pathForUnion(unionIndex: Int): List<BdGeoNode>? {
        val uni = unionNodes.getOrNull(unionIndex) ?: return null
        val upa = upazilaNodes.getOrNull(uni.parent) ?: return null
        val dist = districtNodes.getOrNull(upa.parent) ?: return null
        val div = divisionNodes.getOrNull(dist.parent) ?: return null
        return listOf(div, dist, upa, uni)
    }

    /** উপজেলা-স্তরের নোড থেকে (বিভাগ, জেলা, উপজেলা-স্তর)। */
    fun pathForUpazila(upazilaIndex: Int): List<BdGeoNode>? {
        val upa = upazilaNodes.getOrNull(upazilaIndex) ?: return null
        val dist = districtNodes.getOrNull(upa.parent) ?: return null
        val div = divisionNodes.getOrNull(dist.parent) ?: return null
        return listOf(div, dist, upa)
    }
}

object BdGeo {
    const val ASSET = "bangladesh-geo.txt"
    const val DIVISION_COUNT = 8
    const val DISTRICT_COUNT = 64
    const val UPAZILA_COUNT = 503
    const val CITY_CORPORATION_COUNT = 13
    const val UNION_COUNT = 4584
    const val MUNICIPALITY_COUNT = 325
    const val CITY_THANA_COUNT = 106
    const val SPECIAL_UNIT_COUNT = 12
    const val UNION_LEVEL_COUNT = 5027

    /** ডেটা কৃতিত্ব (CC BY 4.0) — README ও শর্তাবলিতেও আছে। */
    const val DATA_CREDIT =
        "Bangladesh Geo by Sharif Uddin Jumman (Jummania), " +
            "https://geo.jummania.com/, licensed under CC BY 4.0"

    @Volatile private var cached: BdGeoModel? = null

    internal fun model(context: Context): BdGeoModel {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val loaded = try {
                context.assets.open(ASSET).bufferedReader(Charsets.UTF_8)
                    .use { parseGeo(it.readLines()) }
            } catch (e: Exception) {
                parseGeo(emptyList())
            }
            cached = loaded
            return loaded
        }
    }

    /** বিভাগ→জেলা→উপজেলা→ইউনিয়ন গাছ (প্রথমবার asset পড়ে cache)। */
    fun divisions(context: Context): List<BdDivision> = model(context).divisions

    /**
     * নাম থেকে ইউনিয়ন-স্তরের index (BdVillages-এর গ্রাম/এলাকা তালিকার
     * চাবি); বানান-ভিন্নতা ও প্রত্যয় সহ্য করে মেলায়, না মিললে -1।
     * আগের সংরক্ষিত নাম (যেমন "কুমিল্লা", "সুবিল") মেলানোর জন্যও এটি।
     */
    fun unionIndex(
        context: Context, division: String, district: String,
        upazila: String, union: String
    ): Int {
        if (union.isBlank()) return -1
        val m = model(context)
        val qDiv = BdNameNorm.normalize(division)
        val qDist = BdNameNorm.normalize(district)
        val qUpa = BdNameNorm.normalize(upazila)
        val qUni = BdNameNorm.normalize(union)
        var fallback = -1
        for (uni in m.unionNodes) {
            if (uni.normBn != qUni && uni.normEn != qUni) continue
            val path = m.pathForUnion(uni.index) ?: continue
            val divOk = qDiv.isEmpty() || path[0].normBn == qDiv || path[0].normEn == qDiv
            val distOk = qDist.isEmpty() || path[1].normBn == qDist || path[1].normEn == qDist
            val upaOk = qUpa.isEmpty() || path[2].normBn == qUpa || path[2].normEn == qUpa
            if (divOk && distOk && upaOk) return uni.index
            if (fallback < 0 && distOk && upaOk) fallback = uni.index
        }
        return fallback
    }

    /** asset লাইন থেকে মডেল — বিশুদ্ধ, unit test হয়। */
    internal fun parseGeo(lines: List<String>): BdGeoModel {
        val divs = mutableListOf<BdGeoNode>()
        val dists = mutableListOf<BdGeoNode>()
        val upas = mutableListOf<BdGeoNode>()
        val unis = mutableListOf<BdGeoNode>()
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 4 || p[0].isEmpty()) continue
            val kind = p[0][0]
            val parent = p.getOrNull(1)?.toIntOrNull() ?: -1
            val bnFull = p.getOrNull(2)?.trim().orEmpty()
            val enFull = p.getOrNull(3)?.trim().orEmpty()
            val lat = parseCoord(p.getOrNull(4))
            val lon = parseCoord(p.getOrNull(5))
            val bbs = p.getOrNull(6)?.trim().orEmpty()
            val name = BdNameNorm.displayBn(kind, bnFull, enFull)
            val nameEn = BdNameNorm.displayEn(kind, enFull)
            when (kind) {
                'D' -> divs.add(
                    BdGeoNode(kind, parent, name, nameEn, bnFull, enFull,
                        lat, lon, bbs, divs.size)
                )
                'Z' -> dists.add(
                    BdGeoNode(kind, parent, name, nameEn, bnFull, enFull,
                        lat, lon, bbs, dists.size)
                )
                'U', 'C' -> upas.add(
                    BdGeoNode(kind, parent, name, nameEn, bnFull, enFull,
                        lat, lon, bbs, upas.size)
                )
                'N', 'P', 'T', 'S' -> unis.add(
                    BdGeoNode(
                        kind, parent, name, nameEn, bnFull, enFull,
                        lat, lon, bbs, unis.size,
                        leafOffset = p.getOrNull(7)?.toLongOrNull() ?: 0L,
                        leafCount = p.getOrNull(8)?.toIntOrNull() ?: 0
                    )
                )
            }
        }
        val tree = divs.map { div ->
            BdDivision(
                div.name, div.lat, div.lon,
                dists.filter { it.parent == div.index }.map { dist ->
                    BdDistrict(
                        dist.name, dist.lat, dist.lon,
                        upas.filter { it.parent == dist.index }.map { upa ->
                            BdUpazila(
                                upa.name, upa.lat, upa.lon,
                                unis.filter { it.parent == upa.index }.map { uni ->
                                    BdUnion(
                                        uni.name, uni.lat, uni.lon,
                                        uni.nameEn, uni.nameBnFull, uni.kind,
                                        uni.index, uni.leafOffset, uni.leafCount
                                    )
                                },
                                upa.nameEn, upa.nameBnFull, upa.kind, upa.index
                            )
                        },
                        dist.nameEn, dist.nameBnFull, dist.index
                    )
                },
                div.nameEn, div.nameBnFull, div.index
            )
        }
        return BdGeoModel(tree, divs, dists, upas, unis)
    }

    /** base36 microdegree -> degree; ফাঁকা/ভুল হলে null। */
    internal fun parseCoord(raw: String?): Double? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        return s.toIntOrNull(36)?.div(100000.0)
    }
}
