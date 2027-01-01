package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.taqwa.BdGeo
import com.ronykhan.smart.salary.taqwa.BdVillages
import com.ronykhan.smart.salary.taqwa.Hijri
import com.ronykhan.smart.salary.taqwa.TaqwaCalendar
import com.ronykhan.smart.salary.ui.adminActivityLabel
import com.ronykhan.smart.salary.ui.adminParseNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** ব্যাচ C: অ্যাডমিন বাকি পেজের helper, গ্রামের পূর্ণ তালিকা, Hijri
 *  উম্মুল কুরা + বাংলাদেশি anchor। */
class BatchCTest {

    // ---------- Hijri: মূল অ্যাপের Intl islamic-umalqura হুবহু ----------

    @Test fun hijriOutsideAnchorMatchesUmmAlQura() {
        // anchor শেষের পরের দিন: মূল অ্যাপে ২ শাবান ১৪৪৮
        // (ট্যাবুলারে ১ শাবান হতো — ±১ দিন পার্থক্য ছিল)
        val h = Hijri.fromGregorian(LocalDate.of(2027, 1, 10))
        assertEquals(1448, h.year); assertEquals(8, h.month)
        assertEquals(2, h.day); assertFalse(h.moonSightingAnchored)
        // ১ রমজান ১৪৪৮ উম্মুল কুরা: ২০২৭-০২-০৮
        val r = Hijri.fromGregorian(LocalDate.of(2027, 2, 8))
        assertEquals(9, r.month); assertEquals(1, r.day)
        // ১ মুহাররম ১৪৪৮ উম্মুল কুরা: ২০২৬-০৬-১৬
        val n = Hijri.fromGregorian(LocalDate.of(2026, 6, 16))
        assertEquals(1448, n.year); assertEquals(1, n.month)
        assertEquals(1, n.day)
    }

    @Test fun hijriAnchorStillBangladeshi() {
        val h = Hijri.fromGregorian(LocalDate.of(2026, 12, 11))
        assertEquals(1, h.day); assertEquals(7, h.month)
        assertTrue(h.moonSightingAnchored)
        assertEquals("১ রজব ১৪৪৮ হিজরি · বাংলাদেশি চাঁদ-দেখা ঘোষণাভিত্তিক",
            TaqwaCalendar.hijriLabel(LocalDate.of(2026, 12, 11)))
        assertEquals("২ শাবান ১৪৪৮ হিজরি · গণনাভিত্তিক সম্ভাব্য তারিখ",
            TaqwaCalendar.hijriLabel(LocalDate.of(2027, 1, 10)))
    }

    @Test fun hijriToGregorianAnchorAndUmmAlQura() {
        // শবে মেরাজ ২৭ রজব: anchor অনুযায়ী ২০২৭-০১-০৬
        assertEquals(LocalDate.of(2027, 1, 6),
            TaqwaCalendar.gregorianFromHijri(1448, 7, 27))
        // ১ রমজান ১৪৪৮ উম্মুল কুরা
        assertEquals(LocalDate.of(2027, 2, 8),
            TaqwaCalendar.gregorianFromHijri(1448, 9, 1))
        // যাওয়া-আসা মিল (anchor-এর বাইরে)
        val date = LocalDate.of(2027, 5, 20)
        val h = Hijri.fromGregorian(date)
        assertEquals(date, Hijri.toGregorian(h.year, h.month, h.day))
    }

    // ---------- গ্রামের পূর্ণ তালিকা ----------

    @Test fun villageParseAndSuggestions() {
        assertEquals(listOf("Abdullapur", "Burirpar", "Subil"),
            BdVillages.parseLine("Abdullapur\tBurirpar\tSubil"))
        assertEquals(emptyList<String>(), BdVillages.parseLine(""))
        val lines = listOf("Abdullapur\tBurirpar", "Charpara\tCharbhadrasan")
        assertEquals(listOf("Charpara", "Charbhadrasan"),
            BdVillages.villagesAt(lines, 1))
        assertEquals(emptyList<String>(), BdVillages.villagesAt(lines, 9))
        // পূর্ণ তালিকার ক্রম আগে, সংরক্ষিত গ্রাম পরে; হুবহু মিল বাদ
        assertEquals(listOf("Charpara", "Charbhadrasan"),
            BdVillages.suggestions(
                listOf("Charpara", "Charbhadrasan"),
                listOf("নতুন চর"), "Char"))
        assertEquals(listOf("নতুন চর"),
            BdVillages.suggestions(listOf("Charpara"),
                listOf("নতুন চর"), "নতুন"))
        assertFalse(BdVillages.suggestions(
            listOf("Charpara"), emptyList(), "Charpara")
            .contains("Charpara"))
    }

    @Test fun bdGeoUnionIndexMatchesVillageAssetOrder() {
        // প্রথম ইউনিয়ন মূল geo ফাইলের ক্রমে
        assertEquals(0, BdGeo.unionIndex("চট্টগ্রাম", "কুমিল্লা",
            "দেবিদ্বার", "সুবিল"))
        assertEquals(-1, BdGeo.unionIndex("চট্টগ্রাম", "কুমিল্লা",
            "দেবিদ্বার", "নেই"))
        val unions = BdGeo.divisions.sumOf { div ->
            div.districts.sumOf { dist ->
                dist.upazilas.sumOf { it.unions.size } } }
        assertEquals(BdVillages.UNION_COUNT, unions)
    }

    @Test fun villageAssetHasFullList() {
        val candidates = listOf(
            "src/main/assets/bangladesh-villages.txt",
            "app/src/main/assets/bangladesh-villages.txt",
            "native/app/src/main/assets/bangladesh-villages.txt")
        val file = candidates.map { File(it) }.firstOrNull { it.exists() }
        assertTrue("village asset পাওয়া যায়নি", file != null)
        val lines = file!!.readLines(Charsets.UTF_8)
        assertEquals(BdVillages.UNION_COUNT, lines.size)
        assertEquals(BdVillages.VILLAGE_COUNT,
            lines.sumOf { BdVillages.parseLine(it).size })
        // প্রথম ইউনিয়ন (সুবিল) মূল তালিকার প্রথম গ্রাম
        assertEquals("Abdullapur", BdVillages.parseLine(lines[0]).first())
    }

    // ---------- অ্যাডমিন helper ----------

    @Test fun adminHelpers() {
        assertEquals(1500.0, adminParseNumber("১৫০০")!!, 0.0)
        assertEquals(0.5, adminParseNumber("0.50")!!, 0.0)
        assertEquals(null, adminParseNumber("abc"))
        assertEquals("নতুন Admin তৈরি", adminActivityLabel("admin_created"))
        assertEquals("নিজের Admin পাসওয়ার্ড পরিবর্তন",
            adminActivityLabel("admin_own_password_changed"))
        assertEquals("unknown_action", adminActivityLabel("unknown_action"))
    }
}
