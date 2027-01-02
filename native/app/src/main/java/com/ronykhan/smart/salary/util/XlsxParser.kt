package com.ronykhan.smart.salary.util

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * .xlsx (Office Open XML) পড়ার ছোট, নির্ভরতাহীন parser।
 * কোনো বাড়তি লাইব্রেরি নয় — xlsx আসলে zip, ভিতরে XML।
 * Android ও JVM unit test দুই জায়গাতেই চলে (java.util.zip + javax.xml)।
 *
 * সমর্থিত: sharedStrings, inlineStr, str (formula ফল), সংখ্যা, boolean,
 * ফাঁকা cell (r="C2" attribute থেকে কলাম অবস্থান), প্রথম worksheet,
 * তারিখ-ফরম্যাট cell (styles.xml numFmt দেখে ISO তারিখ — মূল
 * SheetJS cellDates:true, raw:false-এর মতো)।
 * অসমর্থিত: .xls (পুরোনো binary ফরম্যাট), একাধিক sheet একসঙ্গে।
 *
 * Stage3Screens-এর CSV আমদানির সঙ্গে মিলিয়ে [salaryRows] একই কলাম ক্রম
 * দেয়: year, month, take_home_pay, provident_fund, ot_hours।
 */
object XlsxParser {
    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024
    private const val MAX_ROWS = 5000
    private const val MAX_COLS = 32

    data class SalaryRow(
        val year: Int, val month: Int, val takeHomePay: Double,
        val providentFund: Double = 0.0, val otHours: Double? = null
    )

    private val MONTHS_EN = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december")
    private val MONTHS_BN = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")

    /** xlsx কিনা — zip signature (PK\x03\x04) দেখে। .xls এতে ধরা পড়বে না। */
    fun isXlsx(head: ByteArray): Boolean =
        head.size >= 4 && head[0] == 'P'.code.toByte() &&
            head[1] == 'K'.code.toByte() && head[2].toInt() == 3 && head[3].toInt() == 4

    /**
     * প্রথম worksheet-এর সব সারি; প্রতিটি সারি cell-এর লেখার তালিকা।
     * ফাঁকা মাঝের cell "" থাকে, শেষের ফাঁকা cell বাদ যায়।
     * ভুল/অসমর্থিত ফাইলে IllegalArgumentException।
     */
    fun parse(input: InputStream): List<List<String>> {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                if (name == "xl/sharedStrings.xml" || name == "xl/workbook.xml" ||
                    name == "xl/styles.xml" ||
                    name == "xl/_rels/workbook.xml.rels" ||
                    (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))) {
                    entries[name] = readCapped(zip)
                }
                entry = zip.nextEntry
            }
        }
        val sheetName = firstSheetPath(entries)
            ?: entries.keys.filter { it.startsWith("xl/worksheets/") }
                .sorted().firstOrNull()
            ?: throw IllegalArgumentException("xlsx ফাইলে worksheet পাওয়া যায়নি")
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }
            ?: emptyList()
        val dateStyles = entries["xl/styles.xml"]?.let { parseDateStyles(it) }
            ?: emptySet()
        return parseSheet(entries.getValue(sheetName), shared, dateStyles)
    }

    /**
     * বেতন শীটের সারি → SalaryRow। প্রথম সারি header হলে (বছর সংখ্যা নয়)
     * বাদ যায়। মাস সংখ্যা / ইংরেজি নাম / বাংলা নাম — তিনটাই চলে।
     * অবৈধ সারি বাদ যায় (CSV আমদানির আচরণের মতোই)।
     */
    fun salaryRows(rows: List<List<String>>): List<SalaryRow> {
        val out = ArrayList<SalaryRow>()
        for (cells in rows) {
            if (cells.size < 3) continue
            // header সারি (বছর সংখ্যা নয়) ও অবৈধ সারি বাদ
            val year = cells[0].trim().toDoubleOrNull()?.toInt() ?: continue
            val month = parseMonth(cells[1]) ?: continue
            val pay = cells[2].trim().replace(",", "").toDoubleOrNull() ?: continue
            if (year !in 1900..2200 || pay < 0) continue
            out.add(SalaryRow(
                year = year, month = month, takeHomePay = pay,
                providentFund = cells.getOrNull(3)?.trim()?.replace(",", "")
                    ?.toDoubleOrNull() ?: 0.0,
                otHours = cells.getOrNull(4)?.trim()?.toDoubleOrNull()))
        }
        return out
    }

    fun parseMonth(text: String): Int? {
        val t = text.trim()
        t.toDoubleOrNull()?.toInt()?.let { if (it in 1..12) return it }
        val lower = t.lowercase()
        MONTHS_EN.indexOfFirst { it.startsWith(lower) && lower.length >= 3 }
            .let { if (it >= 0) return it + 1 }
        MONTHS_BN.indexOfFirst { it.startsWith(t) && t.isNotEmpty() }
            .let { if (it >= 0) return it + 1 }
        return null
    }

    private fun readCapped(zip: ZipInputStream): ByteArray {
        val buf = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_ENTRY_BYTES)
                throw IllegalArgumentException("xlsx অংশ অস্বাভাবিক বড়")
        }
        return out.toByteArray()
    }

    private fun xml(bytes: ByteArray): Element {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        // XXE প্রতিরোধ: DOCTYPE/external entity বন্ধ
        runCatching { factory.setFeature(
            "http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature(
            "http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature(
            "http://xml.org/sax/features/external-parameter-entities", false) }
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder()
            .parse(ByteArrayInputStream(bytes)).documentElement
    }

    private fun children(el: Element, tag: String): List<Element> {
        val list = el.getElementsByTagName(tag)
        return (0 until list.length).map { list.item(it) as Element }
    }

    private fun firstSheetPath(entries: Map<String, ByteArray>): String? {
        val workbook = entries["xl/workbook.xml"] ?: return null
        val rels = entries["xl/_rels/workbook.xml.rels"] ?: return null
        val sheet = children(xml(workbook), "sheet").firstOrNull() ?: return null
        val rid = sheet.getAttribute("r:id").ifEmpty { sheet.getAttribute("id") }
        if (rid.isEmpty()) return null
        val rel = children(xml(rels), "Relationship")
            .firstOrNull { it.getAttribute("Id") == rid } ?: return null
        var target = rel.getAttribute("Target").replace('\\', '/')
        if (target.startsWith("/")) target = target.removePrefix("/")
        else if (!target.startsWith("xl/")) target = "xl/$target"
        return target.takeIf { entries.containsKey(it) }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> =
        children(xml(bytes), "si").map { si ->
            // rich text-এ একাধিক <t> থাকতে পারে; সব জোড়া দিতে হয়
            children(si, "t").joinToString("") { it.textContent ?: "" }
        }

    /** styles.xml: কোন cellXfs index তারিখ-ফরম্যাটের */
    private fun parseDateStyles(bytes: ByteArray): Set<Int> {
        val root = xml(bytes)
        val custom = mutableMapOf<Int, String>()
        children(root, "numFmt").forEach { el ->
            val id = el.getAttribute("numFmtId").toIntOrNull() ?: return@forEach
            custom[id] = el.getAttribute("formatCode")
        }
        val xfs = children(root, "cellXfs").firstOrNull() ?: return emptySet()
        val out = mutableSetOf<Int>()
        children(xfs, "xf").forEachIndexed { i, xf ->
            val fmtId = xf.getAttribute("numFmtId").toIntOrNull() ?: 0
            if (ExcelDates.isDateFormat(fmtId, custom[fmtId])) out.add(i)
        }
        return out
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>,
                           dateStyles: Set<Int> = emptySet()): List<List<String>> {
        val rows = ArrayList<List<String>>()
        for (row in children(xml(bytes), "row")) {
            if (rows.size >= MAX_ROWS) break
            val cells = ArrayList<String>()
            var nextCol = 0
            for (c in children(row, "c")) {
                val col = columnIndex(c.getAttribute("r")) ?: nextCol
                if (col >= MAX_COLS) continue
                while (cells.size <= col) cells.add("")
                cells[col] = cellValue(c, shared, dateStyles)
                nextCol = col + 1
            }
            while (cells.isNotEmpty() && cells.last().isEmpty())
                cells.removeAt(cells.lastIndex)
            rows.add(cells)
        }
        return rows
    }

    private fun cellValue(c: Element, shared: List<String>,
                          dateStyles: Set<Int> = emptySet()): String {
        val type = c.getAttribute("t")
        if (type == "inlineStr") {
            val isEl = children(c, "is").firstOrNull() ?: return ""
            return children(isEl, "t").joinToString("") { it.textContent ?: "" }
        }
        val v = children(c, "v").firstOrNull()?.textContent?.trim() ?: return ""
        return when (type) {
            "s" -> v.toIntOrNull()?.let { shared.getOrNull(it) } ?: ""
            "b" -> if (v == "1") "true" else "false"
            else -> {
                // তারিখ-ফরম্যাট সংখ্যা cell: Excel serial → ISO তারিখ
                val styleIdx = c.getAttribute("s").toIntOrNull()
                val serial = v.toDoubleOrNull()
                if (type.isEmpty() && styleIdx != null &&
                    styleIdx in dateStyles && serial != null)
                    ExcelDates.serialToIso(serial) ?: v
                else v // সংখ্যা ও str (formula-র সংরক্ষিত ফল)
            }
        }
    }

    /** "BC12" → 54 (0-ভিত্তিক); অক্ষর না থাকলে null। */
    private fun columnIndex(ref: String): Int? {
        var col = 0
        var seen = false
        for (ch in ref) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') {
                col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
                seen = true
            } else break
        }
        return if (seen) col - 1 else null
    }
}


/** Excel তারিখ serial/format চেনা (.xlsx/.xls দুই parser-এর জন্য) */
object ExcelDates {
    // ECMA built-in date/time numFmt id
    private val BUILTIN_DATE_IDS = (14..22).toSet() + (27..36).toSet() +
        setOf(45, 46, 47, 50, 57)

    fun isDateFormat(fmtId: Int, formatCode: String?): Boolean {
        if (fmtId in BUILTIN_DATE_IDS) return true
        val code = formatCode?.lowercase() ?: return false
        // উদ্ধৃত লেখা ও [রঙ]/[$মুদ্রা] অংশ বাদ দিয়ে তারিখ-চিহ্ন খোঁজা
        val cleaned = code.replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("\\[[^\\]]*\\]"), "")
        return cleaned.contains('y') || cleaned.contains('d') ||
            (cleaned.contains('m') &&
                (cleaned.contains('h') || cleaned.contains('s') ||
                    cleaned.contains('/') || cleaned.contains('-')))
    }

    /** Excel serial (1900 পদ্ধতি) → ISO তারিখ; অবৈধ হলে null */
    fun serialToIso(serial: Double): String? {
        if (!serial.isFinite() || serial < 1 || serial > 2958465) return null
        val days = serial.toLong()
        // 1899-12-30 ভিত্তি Excel-এর 1900 leap-year ভুলসহ মেলে
        val date = java.time.LocalDate.of(1899, 12, 30).plusDays(days)
        return date.toString()
    }
}
