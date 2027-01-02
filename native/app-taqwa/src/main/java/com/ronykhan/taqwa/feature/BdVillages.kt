package com.ronykhan.taqwa.feature

import android.content.Context
import java.io.InputStream
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** একটি গ্রাম/মৌজা/পৌর এলাকা/সিটি এলাকা। */
data class BdPlace(
    val name: String,
    val nameEn: String,
    val kind: Char,
    val lat: Double?,
    val lon: Double?
)

/**
 * গ্রাম/মৌজা/পৌর এলাকা/সিটি এলাকার পূর্ণ তালিকা ও অফলাইন খোঁজা/GPS।
 *
 * ডেটা উৎস ও লাইসেন্স: BdGeo-র মন্তব্য দেখুন (Bangladesh Geo by Sharif
 * Uddin Jumman (Jummania), CC BY 4.0)। সংখ্যা (উৎস থেকে গোনা):
 * ৯০,০৪৯ গ্রাম (বাংলা নাম ৮৮,১৪৮; বাকি ১,৯০১টির শুধু ইংরেজি নাম),
 * ৬৩,২৩৮ মৌজা (বাংলা ৫৪,১৭৮; বাকি ৯,০৬০), ১০,৬৩৬ পৌর এলাকা
 * (বাংলা ৬,৩৪২; বাকি ৪,২৯৪), ৪,৫১৭ সিটি এলাকা (বাংলা ১,৬৫১;
 * বাকি ২,৮৬৬) — মোট ১,৬৮,৪৪০টি স্থান। বাংলা নাম না থাকলে ইংরেজি
 * নামই দেখানো হয়; অনুমানী নাম বসানো হয়নি।
 *
 * পৌর/সিটি এলাকার নামের আগে ওয়ার্ড বসানো আছে (উৎসের
 * municipality_areas/city_areas-এর ward ক্ষেত্র, BBS Census 2022
 * ভিত্তিক): ৩২৫ পৌরসভার সবকটিতে মোট ৩,০৫২টি ওয়ার্ডে ১০,৬৩৬টি
 * পৌর এলাকা, ১৩ সিটি কর্পোরেশনে ৪৮৭টি ওয়ার্ডে ৪,৫০৯টি সিটি
 * এলাকা ও ওয়ার্ড-নম্বরহীন ৮টি ক্যান্টনমেন্ট এলাকা। যেমন বাংলা
 * "ওয়ার্ড ০১ · পশ্চিম কালিবাড়ি", ইংরেজি "Ward 01 · Pashchim
 * Kalibari"; বাংলা নাম না থাকলে বাংলা ক্ষেত্রে শুধু "ওয়ার্ড ০১"
 * (তা বাংলা নাম হিসেবে গোনা হয় না) আর প্রদর্শনে ওয়ার্ডের সঙ্গে
 * ইংরেজি নাম দেখানো হয় (parsePlaceLine)।
 *
 * Asset bangladesh-places-1..4.txt (একটি যৌক্তিক ফাইলের ৪ খণ্ড,
 * পরপর জুড়লেই পূর্ণ তালিকা) ইউনিয়ন-স্তরের index অনুযায়ী সাজানো;
 * নির্দিষ্ট ইউনিয়নের তালিকা byte-offset ধরে শুধু সেই অংশ পড়ে আনা হয়।
 * পূর্ণ খোঁজা/GPS-এর index প্রথম প্রয়োজনে একবার তৈরি হয়ে cache থাকে;
 * অ্যাপ চালুর সময় কিছুই পড়া হয় না।
 */
object BdVillages {
    val ASSET_PARTS = listOf(
        "bangladesh-places-1.txt", "bangladesh-places-2.txt",
        "bangladesh-places-3.txt", "bangladesh-places-4.txt"
    )

    /** প্রতিটি খণ্ডের byte আকার (offset থেকে খণ্ড বের করতে)। */
    val ASSET_PART_SIZES = longArrayOf(2381364L, 2381415L, 2381395L, 2381549L)
    const val VILLAGE_COUNT = 90049
    const val MOUZA_COUNT = 63238
    const val MUNICIPALITY_AREA_COUNT = 10636
    const val CITY_AREA_COUNT = 4517
    const val TOTAL_PLACE_COUNT = 168440
    const val UNION_LEVEL_COUNT = BdGeo.UNION_LEVEL_COUNT

    @Volatile private var cachedIndex: PlaceIndex? = null

    // ------------------------------------------------------------ ইউনিয়নের তালিকা

    /**
     * একটি ইউনিয়ন/পৌরসভা/থানা/বিশেষ এলাকার সব গ্রাম/মৌজা/এলাকা
     * (গ্রাম আগে, তারপর মৌজা/এলাকা; asset-এর ক্রমে)। শুধু ওই অংশটুকু
     * পড়া হয়, পুরো ফাইল নয়।
     */
    fun placesFor(context: Context, unionIndex: Int): List<BdPlace> {
        val node = BdGeo.model(context).unionNodes.getOrNull(unionIndex)
            ?: return emptyList()
        if (node.leafCount <= 0) return emptyList()
        return try {
            val out = ArrayList<BdPlace>(node.leafCount)
            var part = 0
            var partStart = 0L
            while (part < ASSET_PARTS.size &&
                node.leafOffset >= partStart + ASSET_PART_SIZES[part]
            ) {
                partStart += ASSET_PART_SIZES[part]
                part++
            }
            var skip = node.leafOffset - partStart
            while (out.size < node.leafCount && part < ASSET_PARTS.size) {
                context.assets.open(ASSET_PARTS[part]).use { input ->
                    if (skip > 0) skipFully(input, skip)
                    val reader = input.bufferedReader(Charsets.UTF_8)
                    while (out.size < node.leafCount) {
                        val line = reader.readLine() ?: break
                        parsePlaceLine(line)?.let { out.add(it) }
                    }
                }
                part++
                skip = 0L
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** প্রদর্শন-নামের তালিকা (বাংলা থাকলে বাংলা, নইলে ইংরেজি; অনন্য)। */
    fun villagesFor(context: Context, unionIndex: Int): List<String> =
        placesFor(context, unionIndex).map { it.name }.distinct()

    private fun skipFully(input: InputStream, bytes: Long) {
        var remaining = bytes
        val buffer = ByteArray(8192)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val read = input.read(
                    buffer, 0,
                    minOf(buffer.size.toLong(), remaining).toInt()
                )
                if (read < 0) return
                remaining -= read
            }
        }
    }

    /** asset-এর একটি লাইন — বিশুদ্ধ, unit test হয়। */
    internal fun parsePlaceLine(line: String): BdPlace? {
        if (line.isBlank() || line.startsWith("#")) return null
        val p = line.split('\t')
        if (p.size < 4 || p[0].isEmpty()) return null
        val bn = p.getOrNull(2)?.trim().orEmpty()
        val en = p.getOrNull(3)?.trim().orEmpty()
        if (bn.isEmpty() && en.isEmpty()) return null
        // বাংলা নামহীন পৌর/সিটি এলাকা: বাংলা ক্ষেত্রে শুধু ওয়ার্ড
        // ("ওয়ার্ড ০১"/"ক্যান্টনমেন্ট") — প্রদর্শনে ওয়ার্ড + ইংরেজি নাম,
        // যাতে একই ওয়ার্ডের এলাকাগুলো আলাদা করে চেনা যায়।
        val wardOnly = bn == "ক্যান্টনমেন্ট" ||
            Regex("^ওয়ার্ড [০-৯]+( \\(.*\\))?$").matches(bn)
        val display = when {
            bn.isEmpty() -> en
            wardOnly && en.contains(" · ") ->
                bn + " · " + en.substringAfter(" · ")
            else -> bn
        }
        return BdPlace(
            name = display,
            nameEn = en,
            kind = p[0][0],
            lat = BdGeo.parseCoord(p.getOrNull(4)),
            lon = BdGeo.parseCoord(p.getOrNull(5))
        )
    }

    // ------------------------------------------------------------ সাজেশন

    /**
     * সাজেশন: তালিকার নাম (বাংলা/ইংরেজি বানান-ভিন্নতা সহ্য করে অংশ-মিল),
     * তারপর ব্যবহারকারীর সংরক্ষিত গ্রাম যা তালিকায় নেই। হুবহু মিল বাদ,
     * সর্বোচ্চ ৮টি (আগের আচরণ)।
     */
    fun suggestions(
        fullList: List<String>, saved: List<String>, query: String
    ): List<String> {
        val q = query.trim()
        val all = (fullList + saved).map { it.trim() }
            .filter { it.isNotEmpty() }.distinct()
        if (q.isEmpty()) return all.take(8)
        val nq = BdNameNorm.normalize(q)
        return all.filter {
            it != q && (it.contains(q) ||
                (nq.isNotEmpty() && BdNameNorm.normalize(it).contains(nq)))
        }.take(8)
    }

    /**
     * ইউনিয়নের তালিকা থেকে সাজেশন — বাংলা বা ইংরেজি নামে খুঁজলেও
     * প্রদর্শন-নাম (বাংলা থাকলে বাংলা) আসে।
     */
    fun suggestionsFor(
        context: Context, unionIndex: Int,
        saved: List<String>, query: String
    ): List<String> {
        val q = query.trim()
        val places = placesFor(context, unionIndex)
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        if (q.isEmpty()) {
            for (place in places) {
                if (seen.add(place.name)) out.add(place.name)
                if (out.size >= 8) return out
            }
            return out
        }
        val nq = BdNameNorm.normalize(q)
        for (place in places) {
            if (place.name == q) continue
            val hit = place.name.contains(q) || place.nameEn.contains(q, true) ||
                (nq.isNotEmpty() && (BdNameNorm.normalize(place.name).contains(nq) ||
                    BdNameNorm.normalize(place.nameEn).contains(nq)))
            if (hit && seen.add(place.name)) {
                out.add(place.name)
                if (out.size >= 8) return out
            }
        }
        for (name in saved) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed == q) continue
            if ((trimmed.contains(q) ||
                    (nq.isNotEmpty() &&
                        BdNameNorm.normalize(trimmed).contains(nq))) &&
                seen.add(trimmed)
            ) {
                out.add(trimmed)
                if (out.size >= 8) break
            }
        }
        return out
    }

    // ------------------------------------------------------------ পূর্ণ খোঁজা

    /**
     * সারা দেশে খোঁজা: বিভাগ/জেলা/উপজেলা/সিটি কর্পোরেশন/ইউনিয়ন/
     * পৌরসভা/থানা + সব গ্রাম/মৌজা/এলাকা। বাংলা ও ইংরেজি দুটোতেই,
     * বানান-ভিন্নতা সহ্য করে; একই নামের স্থান উপজেলা-জেলাসহ আলাদা
     * ফলাফলে আসে। ক্রম: হুবহু মিল, শুরুতে মিল, শব্দের শুরুতে মিল,
     * অংশ-মিল; যথেষ্ট ফল না পেলে কাছাকাছি বানান (edit distance ≤ ২)।
     * প্রথমবার index তৈরি হয় (IO thread-এ ডাকতে হবে)।
     */
    fun search(context: Context, query: String, limit: Int = 12): List<BdPlaceHit> {
        val q = BdNameNorm.normalize(query)
        if (q.length < 2 || limit <= 0) return emptyList()
        val geo = BdGeo.model(context)
        val index = loadIndex(context, geo)
        return searchIndex(geo, index, q, limit)
    }

    internal fun searchIndex(
        geo: BdGeoModel, index: PlaceIndex, q: String, limit: Int
    ): List<BdPlaceHit> {
        // Triple(score, priority, hit)
        val scored = ArrayList<Triple<Int, Int, BdPlaceHit>>()
        fun addNode(node: BdGeoNode, priority: Int) {
            val s = matchScore(q, node.normBn, node.normEn)
            if (s < 99) scored.add(Triple(s, priority, nodeHit(geo, node)))
        }
        geo.divisionNodes.forEach { addNode(it, 0) }
        geo.districtNodes.forEach { addNode(it, 1) }
        geo.upazilaNodes.forEach { addNode(it, 2) }
        geo.unionNodes.forEach { addNode(it, 3) }

        val seenLeaf = HashSet<String>()
        for (i in 0 until index.size) {
            val s = matchScore(q, index.normBn[i], index.normEn[i])
            if (s >= 99) continue
            val key = (index.normBn[i].ifEmpty { index.normEn[i] }) +
                "|" + index.parent[i]
            if (!seenLeaf.add(key)) continue
            scored.add(Triple(s, 4, index.hitAt(geo, i)))
        }
        scored.sortWith(compareBy({ it.first }, { it.second }, { it.third.name.length }))

        if (scored.size < limit && q.length >= 3) {
            // কাছাকাছি বানান: একই প্রথম বর্ণ ও দৈর্ঘ্য কাছাকাছি হলেই যাচাই
            val fuzzy = ArrayList<Triple<Int, Int, BdPlaceHit>>()
            fun fuzzyNode(node: BdGeoNode, priority: Int) {
                val d = fuzzyDistance(q, node.normBn, node.normEn)
                if (d <= 2) fuzzy.add(Triple(d, priority, nodeHit(geo, node)))
            }
            geo.divisionNodes.forEach { fuzzyNode(it, 0) }
            geo.districtNodes.forEach { fuzzyNode(it, 1) }
            geo.upazilaNodes.forEach { fuzzyNode(it, 2) }
            geo.unionNodes.forEach { fuzzyNode(it, 3) }
            val seenFuzzyLeaf = HashSet<String>()
            for (i in 0 until index.size) {
                val d = fuzzyDistance(q, index.normBn[i], index.normEn[i])
                if (d > 2) continue
                val key = (index.normBn[i].ifEmpty { index.normEn[i] }) +
                    "|" + index.parent[i]
                if (!seenFuzzyLeaf.add(key)) continue
                fuzzy.add(Triple(d, 4, index.hitAt(geo, i)))
            }
            val existing = scored.map {
                it.third.name + "|" + it.third.union + "|" +
                    it.third.upazila + "|" + it.third.district
            }.toHashSet()
            fuzzy.sortWith(compareBy({ it.first }, { it.second }))
            for ((_, priority, hit) in fuzzy) {
                if (scored.size >= limit) break
                val key = hit.name + "|" + hit.union + "|" + hit.upazila +
                    "|" + hit.district
                if (existing.add(key)) scored.add(Triple(5, priority, hit))
            }
        }
        return scored.take(limit).map { it.third }
    }

    private fun matchScore(q: String, normBn: String, normEn: String): Int {
        var best = 99
        for (n in arrayOf(normBn, normEn)) {
            if (n.isEmpty()) continue
            val s = when {
                n == q -> 0
                n.startsWith(q) -> 1
                n.contains(" $q") -> 2
                n.contains(q) -> 3
                n.replace(" ", "").contains(q.replace(" ", "")) -> 4
                else -> 99
            }
            if (s < best) best = s
            if (best == 0) break
        }
        return best
    }

    private fun fuzzyDistance(q: String, normBn: String, normEn: String): Int {
        var best = 99
        for (n in arrayOf(normBn, normEn)) {
            if (n.isEmpty() || n[0] != q[0]) continue
            if (kotlin.math.abs(n.length - q.length) > 2) continue
            val d = BdNameNorm.editDistance(q, n, 2)
            if (d < best) best = d
        }
        return best
    }

    private fun nodeHit(geo: BdGeoModel, node: BdGeoNode): BdPlaceHit {
        val path: List<BdGeoNode> = when (node.kind) {
            'D' -> listOf(node)
            'Z' -> listOfNotNull(
                geo.divisionNodes.getOrNull(node.parent), node
            )
            'U', 'C' -> geo.pathForUpazila(node.index) ?: listOf(node)
            else -> geo.pathForUnion(node.index) ?: listOf(node)
        }
        val div = path.getOrNull(0)
        val dist = path.getOrNull(1)
        val upa = path.getOrNull(2)
        val uni = path.getOrNull(3)
        val lat = node.lat ?: uni?.lat ?: upa?.lat ?: dist?.lat ?: div?.lat
        val lon = node.lon ?: uni?.lon ?: upa?.lon ?: dist?.lon ?: div?.lon
        val subParts = when (node.kind) {
            'D' -> listOf("বিভাগ")
            'Z' -> listOf(div?.name.orEmpty())
            'U', 'C' -> listOf(dist?.name.orEmpty(), div?.name.orEmpty())
            else -> listOf(upa?.name.orEmpty(), dist?.name.orEmpty())
        }.filter { it.isNotBlank() }
        return BdPlaceHit(
            name = node.name, nameEn = node.nameEn, kind = node.kind,
            lat = lat, lon = lon,
            division = div?.name.orEmpty(),
            district = dist?.name.orEmpty(),
            upazila = upa?.name.orEmpty(),
            union = uni?.name.orEmpty(),
            sub = (subParts + nodeHitKindLabel(node.kind))
                .filter { it.isNotBlank() }.joinToString(", ")
        )
    }

    private fun nodeHitKindLabel(kind: Char): String = when (kind) {
        'D' -> ""; 'Z' -> "জেলা"; 'U' -> "উপজেলা"; 'C' -> "সিটি কর্পোরেশন"
        'N' -> "ইউনিয়ন"; 'P' -> "পৌরসভা"; 'T' -> "থানা"; 'S' -> "বিশেষ এলাকা"
        else -> ""
    }

    // ------------------------------------------------------------ GPS নিকটতম

    /**
     * GPS স্থানাঙ্ক থেকে নিকটতম গ্রাম/এলাকা — সম্পূর্ণ অফলাইন
     * (স্থানাঙ্ক-থাকা ১,০২,০৭০টি স্থানের grid index)। মৌজার স্থানাঙ্ক
     * উৎসে নেই, তাই মৌজা এই ফলাফলে আসে না। না পেলে null।
     * IO thread-এ ডাকতে হবে (প্রথমবার index তৈরি হয়)।
     */
    fun nearest(context: Context, lat: Double, lon: Double): BdPlaceHit? {
        val geo = BdGeo.model(context)
        val index = loadIndex(context, geo)
        return index.nearest(geo, lat, lon)
    }

    internal fun haversineKm(
        lat1: Double, lon1: Double, lat2: Double, lon2: Double
    ): Double {
        val r = 6371.0088
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    // ------------------------------------------------------------ index

    private fun loadIndex(context: Context, geo: BdGeoModel): PlaceIndex {
        cachedIndex?.let { return it }
        synchronized(this) {
            cachedIndex?.let { return it }
            val loaded = try {
                val lines = ArrayList<String>(TOTAL_PLACE_COUNT + 2)
                for (part in ASSET_PARTS) {
                    context.assets.open(part).bufferedReader(Charsets.UTF_8)
                        .use { lines.addAll(it.readLines()) }
                }
                PlaceIndex.parse(lines)
            } catch (e: Exception) {
                PlaceIndex.parse(emptyList())
            }
            cachedIndex = loaded
            return loaded
        }
    }

    /**
     * সব স্থানের সংকুচিত index: সমান্তরাল array (নাম, স্বাভাবিক নাম,
     * ধরন, পিতা, স্থানাঙ্ক) + ০.০৫° grid। পিতা: ইউনিয়ন-স্তরের index
     * (>= 0) অথবা উপজেলা-স্তরের জন্য -1-index।
     */
    internal class PlaceIndex private constructor(
        val size: Int,
        val names: Array<String>,
        val namesEn: Array<String>,
        val normBn: Array<String>,
        val normEn: Array<String>,
        val kinds: CharArray,
        val parent: IntArray,
        val lats: FloatArray,
        val lons: FloatArray,
        private val grid: Map<Long, IntArray>
    ) {
        fun hitAt(geo: BdGeoModel, i: Int, distanceKm: Double? = null): BdPlaceHit {
            val p = parent[i]
            val path = if (p >= 0) geo.pathForUnion(p)
            else geo.pathForUpazila(-1 - p)
            val div = path?.getOrNull(0)
            val dist = path?.getOrNull(1)
            val upa = path?.getOrNull(2)
            val uni = path?.getOrNull(3)
            val ownLat = if (lats[i].isNaN()) null else lats[i].toDouble()
            val ownLon = if (lons[i].isNaN()) null else lons[i].toDouble()
            val kindLabel = when (kinds[i]) {
                'V' -> "গ্রাম"; 'M' -> "মৌজা"; 'A' -> "পৌর এলাকা"
                'Y' -> "সিটি এলাকা"; else -> "এলাকা"
            }
            val sub = listOf(
                uni?.name.orEmpty(), upa?.name.orEmpty(),
                dist?.name.orEmpty(), kindLabel
            ).filter { it.isNotBlank() }.joinToString(", ")
            return BdPlaceHit(
                name = names[i], nameEn = namesEn[i], kind = kinds[i],
                lat = ownLat ?: uni?.lat ?: upa?.lat ?: dist?.lat ?: div?.lat,
                lon = ownLon ?: uni?.lon ?: upa?.lon ?: dist?.lon ?: div?.lon,
                division = div?.name.orEmpty(),
                district = dist?.name.orEmpty(),
                upazila = upa?.name.orEmpty(),
                union = uni?.name.orEmpty(),
                village = names[i],
                sub = sub,
                distanceKm = distanceKm
            )
        }

        fun nearest(geo: BdGeoModel, lat: Double, lon: Double): BdPlaceHit? {
            if (size == 0) return null
            val cellLat = floor(lat / CELL).toInt()
            val cellLon = floor(lon / CELL).toInt()
            var bestIndex = -1
            var bestKm = Double.MAX_VALUE
            var ring = 0
            while (ring <= MAX_RING) {
                for (dx in -ring..ring) {
                    for (dy in -ring..ring) {
                        if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != ring) {
                            continue
                        }
                        val bucket = grid[cellKey(cellLat + dx, cellLon + dy)]
                            ?: continue
                        for (i in bucket) {
                            val d = haversineKm(
                                lat, lon, lats[i].toDouble(), lons[i].toDouble()
                            )
                            if (d < bestKm) { bestKm = d; bestIndex = i }
                        }
                    }
                }
                // অনাবিষ্কৃত cell অন্তত ring*CELL ডিগ্রি দূরে (~৯৫ কিমি/ডিগ্রি
                // রক্ষণশীল হিসাব); তার চেয়ে কাছে পেয়ে গেলে থামা যায়।
                if (bestIndex >= 0 && ring * CELL * 95.0 > bestKm) break
                ring++
            }
            if (bestIndex < 0) {
                // grid-এ পাওয়া যায়নি (দেশের বাইরে?) — সরাসরি পুরো তালিকা
                for (i in 0 until size) {
                    if (lats[i].isNaN()) continue
                    val d = haversineKm(
                        lat, lon, lats[i].toDouble(), lons[i].toDouble()
                    )
                    if (d < bestKm) { bestKm = d; bestIndex = i }
                }
            }
            if (bestIndex < 0) return null
            return hitAt(geo, bestIndex, bestKm)
        }

        companion object {
            private const val CELL = 0.05
            private const val MAX_RING = 40

            private fun cellKey(cellLat: Int, cellLon: Int): Long =
                (cellLat.toLong() shl 32) or (cellLon.toLong() and 0xFFFFFFFFL)

            fun parse(lines: List<String>): PlaceIndex {
                val names = ArrayList<String>()
                val namesEn = ArrayList<String>()
                val kinds = ArrayList<Char>()
                val parents = ArrayList<Int>()
                val latList = ArrayList<Float>()
                val lonList = ArrayList<Float>()
                for (line in lines) {
                    if (line.isBlank() || line.startsWith("#")) continue
                    val p = line.split('\t')
                    if (p.size < 4 || p[0].isEmpty()) continue
                    val bn = p.getOrNull(2)?.trim().orEmpty()
                    val en = p.getOrNull(3)?.trim().orEmpty()
                    if (bn.isEmpty() && en.isEmpty()) continue
                    val parentRaw = p.getOrNull(1)?.trim().orEmpty()
                    val parent = if (parentRaw.startsWith("p")) {
                        val upa = parentRaw.drop(1).toIntOrNull() ?: continue
                        -1 - upa
                    } else {
                        parentRaw.toIntOrNull() ?: continue
                    }
                    names.add(bn.ifEmpty { en })
                    namesEn.add(en)
                    kinds.add(p[0][0])
                    parents.add(parent)
                    latList.add(
                        BdGeo.parseCoord(p.getOrNull(4))?.toFloat()
                            ?: Float.NaN
                    )
                    lonList.add(
                        BdGeo.parseCoord(p.getOrNull(5))?.toFloat()
                            ?: Float.NaN
                    )
                }
                val n = names.size
                val lats = FloatArray(n) { latList[it] }
                val lons = FloatArray(n) { lonList[it] }
                val gridLists = HashMap<Long, ArrayList<Int>>()
                for (i in 0 until n) {
                    if (lats[i].isNaN() || lons[i].isNaN()) continue
                    val key = cellKey(
                        floor(lats[i].toDouble() / CELL).toInt(),
                        floor(lons[i].toDouble() / CELL).toInt()
                    )
                    gridLists.getOrPut(key) { ArrayList() }.add(i)
                }
                return PlaceIndex(
                    size = n,
                    names = names.toTypedArray(),
                    namesEn = namesEn.toTypedArray(),
                    normBn = Array(n) {
                        if (names[it] == namesEn[it]) ""
                        else BdNameNorm.normalize(names[it])
                    },
                    normEn = Array(n) { BdNameNorm.normalize(namesEn[it]) },
                    kinds = CharArray(n) { kinds[it] },
                    parent = IntArray(n) { parents[it] },
                    lats = lats,
                    lons = lons,
                    grid = gridLists.mapValues { (_, v) ->
                        IntArray(v.size) { v[it] }
                    }
                )
            }
        }
    }
}
