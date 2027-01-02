package com.ronykhan.taqwa.feature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * অবস্থান-তালিকার বিশুদ্ধ অংশের test: নাম পরিষ্কার, বানান-ভিন্নতা
 * স্বাভাবিকীকরণ, asset parse, খোঁজা (বাংলা/ইংরেজি/ভুল বানান/একই নাম)
 * ও GPS নিকটতম স্থান। আসল asset-এর সংখ্যা asset header/README-তে।
 */
class BdGeoTest {

    // ঢাকা বিভাগ > ঢাকা জেলা > সাভার উপজেলা > সাভার ইউনিয়ন / সাভার পৌরসভা
    // চট্টগ্রাম বিভাগ > কুমিল্লা জেলা > দেবিদ্বার উপজেলা > সুবিল ইউনিয়ন
    private val geoLines = listOf(
        "#BDGEO1 test",
        "D\t-1\tঢাকা\tDhaka\t1f17q\t5ds9u\t30",
        "Z\t0\tঢাকা জেলা\tDhaka District\t1f17q\t5ds9u\t26",
        "U\t0\tসাভার উপজেলা\tSavar Upazila\t1f0f4\t5ds2w\t72",
        "N\t0\tসাভার ইউনিয়ন\tSavar Union\t1f0f4\t5ds2w\t90\t0\t2",
        "P\t0\tসাভার পৌরসভা\tSavar Paurashava\t1f0f4\t5ds2w\t91\t0\t1",
        "D\t-1\tচট্টগ্রাম\tChattogram\t1eatq\t5ffeg\t20",
        "Z\t1\tকুমিল্লা জেলা\tCumilla District\t1eatq\t5ffeg\t19",
        "U\t1\tদেবিদ্বার উপজেলা\tDebidwar Upazila\t1eatq\t5ffeg\t27",
        "N\t1\tসুবিল ইউনিয়ন\tSubil Union\t1eatq\t5ffeg\t91\t0\t2",
        "P\t1\t\tGaurnadi Paurashava\t1eatq\t5ffeg\t40\t0\t0"
    )

    private val placeLines = listOf(
        "#BDPLACES1 test",
        // union 0 (সাভার ইউনিয়ন): গ্রাম + বাংলা-নামহীন মৌজা
        "V\t0\tরামনগর\tRamnagar\t1f0f4\t5ds2w",
        "M\t0\t\tBatikamara (Part)",
        // union 1 (সাভার পৌরসভা): পৌর এলাকা
        "A\t1\tগুলশান আবাসিক এলাকা\tGulshan Residential Area\t1ezua\t5drws",
        // union 2 (সুবিল): একই নামের গ্রাম অন্য জেলায় + সুবিল গ্রাম
        "V\t2\tরামনগর\tRamnagar\t1eatq\t5ffeg",
        "V\t2\tসুবিল\tSubil\t1eatq\t5ffeg"
    )

    @Test
    fun `display name strips generic suffix but keeps original fallback`() {
        assertEquals("কুমিল্লা", BdNameNorm.displayBn('Z', "কুমিল্লা জেলা", "Cumilla District"))
        assertEquals("দেবিদ্বার", BdNameNorm.displayBn('U', "দেবিদ্বার উপজেলা", "Debidwar Upazila"))
        assertEquals("সুবিল", BdNameNorm.displayBn('N', "সুবিল ইউনিয়ন", "Subil Union"))
        assertEquals("কয়া", BdNameNorm.displayBn('N', "১ নং কয়া ইউনিয়ন", "Kaya Union")
            .removePrefix("১ নং ").trim())
        // বাংলা নাম না থাকলে ইংরেজি নামই — অনুমানী নাম নয়
        assertEquals(
            "Gaurnadi Paurashava",
            BdNameNorm.displayBn('P', "", "Gaurnadi Paurashava")
        )
        assertEquals("সাভার পৌরসভা", BdNameNorm.displayBn('P', "সাভার পৌরসভা", "Savar Paurashava"))
    }

    @Test
    fun `normalize tolerates bengali and english spelling variants`() {
        assertEquals(
            BdNameNorm.normalize("নারায়ণগঞ্জ"),
            BdNameNorm.normalize("নারায়নগঞ্জ")
        )
        assertEquals(
            BdNameNorm.normalize("শিবগঞ্জ উপজেলা"),
            BdNameNorm.normalize("সিবগঞ্জ")
        )
        assertEquals(
            BdNameNorm.normalize("Cumilla District"),
            BdNameNorm.normalize("cumila")
        )
        assertEquals(
            BdNameNorm.normalize("Mohammadpur Union"),
            BdNameNorm.normalize("mohamadpur")
        )
        assertEquals("কযা", BdNameNorm.normalize("১ নং কয়া ইউনিয়ন"))
        // ওয়ার্ড খোঁজা: শুরুর শূন্য থাকা/না-থাকা দুটোতেই মিল
        assertEquals(
            BdNameNorm.normalize("ওয়ার্ড ০৩"),
            BdNameNorm.normalize("ওয়ার্ড ৩")
        )
        assertEquals(
            BdNameNorm.normalize("Ward 03"),
            BdNameNorm.normalize("ward 3")
        )
        assertTrue(
            BdNameNorm.normalize("ওয়ার্ড ০১ · পশ্চিম কালিবাড়ি")
                .contains(BdNameNorm.normalize("ওয়ার্ড ১"))
        )
    }

    @Test
    fun `parseGeo builds tree with paths and bn-missing fallback`() {
        val model = BdGeo.parseGeo(geoLines)
        assertEquals(2, model.divisions.size)
        assertEquals("ঢাকা", model.divisions[0].name)
        assertEquals("কুমিল্লা", model.divisions[1].districts[0].name)
        val subil = model.unionNodes[2]
        assertEquals("সুবিল", subil.name)
        val path = model.pathForUnion(2)!!
        assertEquals(
            listOf("চট্টগ্রাম", "কুমিল্লা", "দেবিদ্বার", "সুবিল"),
            path.map { it.name }
        )
        // বাংলা নামহীন পৌরসভা: ইংরেজি নাম
        assertEquals("Gaurnadi Paurashava", model.unionNodes[3].name)
        assertEquals(23.8103, model.divisionNodes[0].lat!!, 0.00001)
    }

    @Test
    fun `parsePlaceLine keeps english name when bengali missing`() {
        val mouza = BdVillages.parsePlaceLine("M\t0\t\tBatikamara (Part)")!!
        assertEquals("Batikamara (Part)", mouza.name)
        assertEquals('M', mouza.kind)
        assertEquals(null, mouza.lat)
        // ওয়ার্ডসহ পৌর এলাকা: বাংলা নাম থাকলে ওয়ার্ড + বাংলা নাম
        val wardBn = BdVillages.parsePlaceLine(
            "A\t0\tওয়ার্ড ০১ · পশ্চিম কালিবাড়ি\tWard 01 · Pashchim Kalibari"
        )!!
        assertEquals("ওয়ার্ড ০১ · পশ্চিম কালিবাড়ি", wardBn.name)
        // বাংলা নাম না থাকলে বাংলা ক্ষেত্রে শুধু ওয়ার্ড; প্রদর্শনে
        // ওয়ার্ডের সঙ্গে ইংরেজি নাম (এলাকা আলাদা করে চেনা যায়)
        val wardOnly = BdVillages.parsePlaceLine(
            "A\t0\tওয়ার্ড ০১\tWard 01 · Baithaghat (Part)"
        )!!
        assertEquals("ওয়ার্ড ০১ · Baithaghat (Part)", wardOnly.name)
        assertEquals("Ward 01 · Baithaghat (Part)", wardOnly.nameEn)
        val village = BdVillages.parsePlaceLine("V\t2\tসুবিল\tSubil\t1eatq\t5ffeg")!!
        assertEquals("সুবিল", village.name)
        assertEquals(23.4683, village.lat!!, 0.00001)
    }

    @Test
    fun `search finds bengali english typo and same-name places`() {
        val geo = BdGeo.parseGeo(geoLines)
        val index = BdVillages.PlaceIndex.parse(placeLines)

        val bn = BdVillages.searchIndex(
            geo, index, BdNameNorm.normalize("সুবিল"), 12
        )
        assertTrue(bn.any { it.name == "সুবিল" && it.district == "কুমিল্লা" })

        val en = BdVillages.searchIndex(
            geo, index, BdNameNorm.normalize("gulshan"), 12
        )
        assertTrue(en.any { it.name == "গুলশান আবাসিক এলাকা" })

        // ভুল বানান: কুমিলা -> কুমিল্লা (fuzzy)
        val typo = BdVillages.searchIndex(
            geo, index, BdNameNorm.normalize("কুমিলা"), 12
        )
        assertTrue(typo.any { it.name == "কুমিল্লা" })

        // একই নামের গ্রাম দুই জেলায় আলাদা ফলাফল, পথসহ
        val same = BdVillages.searchIndex(
            geo, index, BdNameNorm.normalize("রামনগর"), 12
        ).filter { it.name == "রামনগর" }
        assertEquals(2, same.size)
        assertEquals(
            setOf("ঢাকা", "কুমিল্লা"),
            same.map { it.district }.toSet()
        )
        assertTrue(same.all { it.sub.contains("গ্রাম") })
    }

    @Test
    fun `nearest returns closest place with path and distance`() {
        val geo = BdGeo.parseGeo(geoLines)
        val index = BdVillages.PlaceIndex.parse(placeLines)
        // গুলশান এলাকার স্থানাঙ্কের কাছ থেকে
        val hit = index.nearest(geo, 23.7925, 90.4078)!!
        assertEquals("গুলশান আবাসিক এলাকা", hit.name)
        assertEquals("ঢাকা", hit.district)
        assertEquals("সাভার পৌরসভা", hit.union)
        assertTrue((hit.distanceKm ?: 99.0) < 0.01)
        // কুমিল্লার কাছ থেকে সুবিল/রামনগর (একই স্থানাঙ্ক) — জেলা কুমিল্লা
        val hit2 = index.nearest(geo, 23.4683, 91.1788)!!
        assertEquals("কুমিল্লা", hit2.district)
    }

    @Test
    fun `haversine dhaka to cumilla about 85 km`() {
        val d = BdVillages.haversineKm(23.8103, 90.4125, 23.4683, 91.1788)
        assertEquals(85.0, d, 3.0)
    }
}
