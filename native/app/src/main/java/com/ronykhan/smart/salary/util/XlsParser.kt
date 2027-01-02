package com.ronykhan.smart.salary.util

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * পুরোনো .xls (Excel 97-2003, BIFF8) পড়ার ছোট, নির্ভরতাহীন parser।
 * মূল অ্যাপে SheetJS .xlsx/.xls দুটোই পড়ে; Native-এ আগে .xls ছিল না।
 *
 * সমর্থিত: OLE2 compound file (FAT/miniFAT/directory), Workbook/Book
 * stream, প্রথম worksheet, SST (+CONTINUE), LABELSST, LABEL, NUMBER,
 * RK, MULRK, FORMULA-র সংরক্ষিত ফল (+STRING), BOOLERR,
 * FORMAT/XF দেখে তারিখ-ফরম্যাট cell ISO তারিখে (SheetJS-এর মতো)।
 * অসমর্থিত: BIFF5 ও আগের, এনক্রিপ্ট করা ফাইল।
 */
object XlsParser {
    private const val MAX_ROWS = 5000
    private const val MAX_COLS = 32
    private const val END_OF_CHAIN = -2 // 0xFFFFFFFE
    private val OLE_SIGNATURE = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte())

    /** .xls কিনা — OLE2 signature দেখে */
    fun isXls(head: ByteArray): Boolean =
        head.size >= 8 && OLE_SIGNATURE.indices.all { head[it] == OLE_SIGNATURE[it] }

    /** প্রথম worksheet-এর সারি (XlsxParser.parse-এর একই আকার) */
    fun parse(bytes: ByteArray): List<List<String>> {
        val workbook = oleStream(bytes, listOf("Workbook", "Book"))
            ?: throw IllegalArgumentException(
                ".xls ফাইলে Workbook পাওয়া যায়নি (BIFF8 নয়?)")
        return parseBiff(workbook)
    }

    // ---------- OLE2 compound file ----------

    private class Ole(val bytes: ByteArray) {
        val sectorSize: Int
        val miniSectorSize: Int
        val miniCutoff: Int
        val fat: IntArray
        val miniFat: IntArray
        val miniStream: ByteArray
        val entries: List<Entry>

        class Entry(val name: String, val type: Int,
                    val start: Int, val size: Long)

        init {
            require(bytes.size >= 512 && isXls(bytes)) { "OLE2 ফাইল নয়" }
            fun u16(off: Int) = (bytes[off].toInt() and 0xFF) or
                ((bytes[off + 1].toInt() and 0xFF) shl 8)
            fun i32(off: Int) = ByteBuffer.wrap(bytes, off, 4)
                .order(ByteOrder.LITTLE_ENDIAN).int
            sectorSize = 1 shl u16(30)
            miniSectorSize = 1 shl u16(32)
            miniCutoff = i32(56)
            // DIFAT: header-এর 109টি + chain
            val fatSectors = mutableListOf<Int>()
            for (i in 0 until 109) {
                val s = i32(76 + i * 4)
                if (s >= 0) fatSectors.add(s)
            }
            var difat = i32(68)
            var guard = 0
            while (difat >= 0 && guard++ < 10000) {
                val sec = sector(difat)
                val per = sectorSize / 4 - 1
                for (i in 0 until per) {
                    val s = ByteBuffer.wrap(sec, i * 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN).int
                    if (s >= 0) fatSectors.add(s)
                }
                difat = ByteBuffer.wrap(sec, per * 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN).int
            }
            fat = IntArray(fatSectors.size * (sectorSize / 4))
            fatSectors.forEachIndexed { idx, s ->
                ByteBuffer.wrap(sector(s)).order(ByteOrder.LITTLE_ENDIAN)
                    .asIntBuffer().get(fat, idx * (sectorSize / 4), sectorSize / 4)
            }
            fun chain(start: Int, table: IntArray, size: Int): ByteArray {
                val out = java.io.ByteArrayOutputStream()
                var cur = start; var steps = 0
                while (cur >= 0 && cur < table.size && steps++ < 100000) {
                    out.write(sector(cur))
                    cur = table[cur]
                }
                val all = out.toByteArray()
                return if (size in 0..all.size) all.copyOf(size) else all
            }
            // directory
            val dirBytes = chain(i32(48), fat, -1)
            val list = mutableListOf<Entry>()
            var off = 0
            while (off + 128 <= dirBytes.size) {
                val nameLen = (dirBytes[off + 64].toInt() and 0xFF) or
                    ((dirBytes[off + 65].toInt() and 0xFF) shl 8)
                if (nameLen >= 2) {
                    val name = String(dirBytes, off, nameLen - 2,
                        Charsets.UTF_16LE)
                    val type = dirBytes[off + 66].toInt() and 0xFF
                    val start = ByteBuffer.wrap(dirBytes, off + 116, 4)
                        .order(ByteOrder.LITTLE_ENDIAN).int
                    val size = ByteBuffer.wrap(dirBytes, off + 120, 8)
                        .order(ByteOrder.LITTLE_ENDIAN).long
                    list.add(Entry(name, type, start, size))
                }
                off += 128
            }
            entries = list
            val root = list.firstOrNull { it.type == 5 }
            miniStream = if (root == null) ByteArray(0)
                else chain(root.start, fat, root.size.toInt())
            // miniFAT
            val mf = mutableListOf<Int>()
            var cur = i32(60); guard = 0
            while (cur >= 0 && guard++ < 10000) {
                val sec = sector(cur)
                val buf = ByteBuffer.wrap(sec).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until sectorSize / 4) mf.add(buf.getInt(i * 4))
                cur = if (cur < fat.size) fat[cur] else END_OF_CHAIN
            }
            miniFat = mf.toIntArray()
        }

        fun sector(id: Int): ByteArray {
            val off = 512 + id * sectorSize
            require(off >= 0 && off < bytes.size) { "OLE sector সীমার বাইরে" }
            return bytes.copyOfRange(off, minOf(bytes.size, off + sectorSize))
        }

        fun stream(entry: Entry): ByteArray {
            if (entry.size >= miniCutoff) {
                val out = java.io.ByteArrayOutputStream()
                var cur = entry.start; var steps = 0
                while (cur >= 0 && cur < fat.size && steps++ < 100000) {
                    out.write(sector(cur)); cur = fat[cur]
                }
                val all = out.toByteArray()
                return all.copyOf(minOf(entry.size.toInt(), all.size))
            }
            val out = java.io.ByteArrayOutputStream()
            var cur = entry.start; var steps = 0
            while (cur >= 0 && cur < miniFat.size && steps++ < 100000) {
                val off = cur * miniSectorSize
                if (off < 0 || off >= miniStream.size) break
                out.write(miniStream, off,
                    minOf(miniSectorSize, miniStream.size - off))
                cur = miniFat[cur]
            }
            val all = out.toByteArray()
            return all.copyOf(minOf(entry.size.toInt(), all.size))
        }
    }

    private fun oleStream(bytes: ByteArray, names: List<String>): ByteArray? {
        val ole = Ole(bytes)
        val entry = ole.entries.firstOrNull {
            it.type == 2 && names.any { n -> it.name.equals(n, true) }
        } ?: return null
        return ole.stream(entry)
    }

    // ---------- BIFF8 ----------

    private fun parseBiff(wb: ByteArray): List<List<String>> {
        fun u16(off: Int) = (wb[off].toInt() and 0xFF) or
            ((wb[off + 1].toInt() and 0xFF) shl 8)
        fun i32(off: Int) = ByteBuffer.wrap(wb, off, 4)
            .order(ByteOrder.LITTLE_ENDIAN).int
        var sheetOffset = -1
        var sst: List<String> = emptyList()
        val customFormats = mutableMapOf<Int, String>()
        val xfFormatIds = mutableListOf<Int>()
        var pos = 0
        while (pos + 4 <= wb.size) {
            val id = u16(pos); val len = u16(pos + 2)
            val data = pos + 4
            if (data + len > wb.size) break
            when (id) {
                0x0085 -> if (sheetOffset < 0 && len >= 4) sheetOffset = i32(data)
                0x041E -> if (len >= 5) { // FORMAT: ifmt + XLUnicodeString
                    val ifmt = u16(data); val cch = u16(data + 2)
                    customFormats[ifmt] =
                        readUnicode(wb, data + 4, cch).first
                }
                0x00E0 -> if (len >= 4) // XF: ifnt, ifmt, ...
                    xfFormatIds.add(u16(data + 2))
                0x00FC -> { // SST + পরের CONTINUE গুলো
                    val segments = mutableListOf(wb.copyOfRange(data, data + len))
                    var next = data + len
                    while (next + 4 <= wb.size && u16(next) == 0x003C) {
                        val clen = u16(next + 2)
                        if (next + 4 + clen > wb.size) break
                        segments.add(wb.copyOfRange(next + 4, next + 4 + clen))
                        next += 4 + clen
                    }
                    sst = parseSst(segments)
                    pos = next; continue
                }
                0x000A -> if (sheetOffset >= 0 && pos >= sheetOffset) break
            }
            // globals শেষ হলে sheet substream-এ যাওয়া হয় নিচে আলাদাভাবে
            if (sheetOffset >= 0 && pos >= sheetOffset) break
            pos = data + len
        }
        if (sheetOffset < 0 || sheetOffset >= wb.size)
            throw IllegalArgumentException(".xls-এ worksheet পাওয়া যায়নি")

        val cells = sortedMapOf<Int, MutableMap<Int, String>>()
        fun numCell(value: Double, ixfe: Int): String {
            val fmtId = xfFormatIds.getOrElse(ixfe) { 0 }
            return if (ExcelDates.isDateFormat(fmtId, customFormats[fmtId]))
                ExcelDates.serialToIso(value) ?: numText(value)
            else numText(value)
        }
        fun put(row: Int, col: Int, value: String) {
            if (row in 0 until MAX_ROWS && col in 0 until MAX_COLS)
                cells.getOrPut(row) { mutableMapOf() }[col] = value
        }
        var pendingFormulaCell: Pair<Int, Int>? = null
        pos = sheetOffset
        while (pos + 4 <= wb.size) {
            val id = u16(pos); val len = u16(pos + 2); val d = pos + 4
            if (d + len > wb.size) break
            when (id) {
                0x000A -> break // EOF
                0x0203 -> if (len >= 14) put(u16(d), u16(d + 2),
                    numCell(ByteBuffer.wrap(wb, d + 6, 8)
                        .order(ByteOrder.LITTLE_ENDIAN).double, u16(d + 4)))
                0x027E -> if (len >= 10) put(u16(d), u16(d + 2),
                    numCell(rkValue(i32(d + 6)), u16(d + 4)))
                0x00BD -> if (len >= 6) { // MULRK
                    val row = u16(d); var col = u16(d + 2)
                    var p = d + 4
                    while (p + 6 <= d + len - 2) {
                        put(row, col++,
                            numCell(rkValue(i32(p + 2)), u16(p)))
                        p += 6
                    }
                }
                0x00FD -> if (len >= 10) put(u16(d), u16(d + 2),
                    sst.getOrElse(i32(d + 6)) { "" })
                0x0204 -> if (len >= 8) { // LABEL (BIFF8 XLUnicodeString)
                    val cch = u16(d + 6)
                    put(u16(d), u16(d + 2),
                        readUnicode(wb, d + 8, cch).first)
                }
                0x0006 -> if (len >= 14) { // FORMULA সংরক্ষিত ফল
                    val row = u16(d); val col = u16(d + 2)
                    val marker = (wb[d + 12].toInt() and 0xFF) == 0xFF &&
                        (wb[d + 13].toInt() and 0xFF) == 0xFF
                    if (marker) {
                        when (wb[d + 6].toInt() and 0xFF) {
                            0 -> pendingFormulaCell = row to col // STRING আসবে
                            1 -> put(row, col,
                                if (wb[d + 8].toInt() != 0) "true" else "false")
                            else -> put(row, col, "")
                        }
                    } else put(row, col, numCell(
                        ByteBuffer.wrap(wb, d + 6, 8)
                            .order(ByteOrder.LITTLE_ENDIAN).double, u16(d + 4)))
                }
                0x0207 -> { // STRING: আগের FORMULA-র লেখা ফল
                    val cell = pendingFormulaCell
                    if (cell != null && len >= 3) {
                        val cch = u16(d)
                        put(cell.first, cell.second,
                            readUnicode(wb, d + 2, cch).first)
                    }
                    pendingFormulaCell = null
                }
                0x0205 -> if (len >= 8) put(u16(d), u16(d + 2),
                    if (wb[d + 7].toInt() == 0)
                        if (wb[d + 6].toInt() != 0) "true" else "false" else "")
            }
            pos = d + len
        }
        if (cells.isEmpty()) return emptyList()
        val maxRow = cells.keys.max()
        return (0..maxRow).map { r ->
            val row = cells[r] ?: return@map emptyList<String>()
            val maxCol = row.keys.max()
            val list = (0..maxCol).map { row[it] ?: "" }.toMutableList()
            while (list.isNotEmpty() && list.last().isEmpty())
                list.removeAt(list.lastIndex)
            list
        }
    }

    private fun rkValue(rk: Int): Double {
        val divide100 = rk and 1 != 0
        val value = if (rk and 2 != 0) (rk shr 2).toDouble()
            else java.lang.Double.longBitsToDouble(
                (rk.toLong() and 0xFFFFFFFCL) shl 32)
        return if (divide100) value / 100.0 else value
    }

    private fun numText(v: Double): String =
        if (v.isFinite() && v == v.toLong().toDouble() &&
            kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()

    /** XLUnicodeString-এর অক্ষর অংশ (grbit byte থেকে); ফেরত লেখা ও পরের offset */
    private fun readUnicode(buf: ByteArray, off: Int, cch: Int): Pair<String, Int> {
        if (off >= buf.size) return "" to off
        val grbit = buf[off].toInt() and 0xFF
        val wide = grbit and 1 != 0
        val start = off + 1
        val byteLen = if (wide) cch * 2 else cch
        val end = minOf(buf.size, start + byteLen)
        val text = if (wide) String(buf, start, end - start, Charsets.UTF_16LE)
            else String(buf, start, end - start, Charsets.ISO_8859_1)
        return text to (start + byteLen)
    }

    /** SST: cstTotal, cstUnique, তারপর XLUnicodeRichExtendedString তালিকা */
    private fun parseSst(segments: List<ByteArray>): List<String> {
        val cur = SstCursor(segments)
        if (cur.remaining() < 8) return emptyList()
        cur.skip(4) // cstTotal
        val unique = cur.readInt().coerceIn(0, 100000)
        val out = ArrayList<String>(unique)
        repeat(unique) {
            if (cur.remaining() < 3) return out
            val cch = cur.readShort()
            val grbit = cur.readByte()
            val richRuns = if (grbit and 0x08 != 0) cur.readShort() else 0
            val extSize = if (grbit and 0x04 != 0) cur.readInt() else 0
            out.add(cur.readChars(cch, grbit and 1 != 0))
            cur.skip(richRuns * 4)
            cur.skip(extSize)
        }
        return out
    }

    /**
     * CONTINUE সীমানা পেরিয়ে পড়া: সাধারণ ক্ষেত্রে segment জোড়া লাগে;
     * অক্ষর পড়ার মাঝে সীমানা এলে পরের segment-এর প্রথম byte নতুন grbit।
     */
    private class SstCursor(private val segments: List<ByteArray>) {
        private var seg = 0
        private var pos = 0

        fun remaining(): Int {
            var total = 0
            for (i in seg until segments.size)
                total += segments[i].size - if (i == seg) pos else 0
            return total
        }

        private fun advance(): Boolean {
            while (seg < segments.size && pos >= segments[seg].size) {
                seg++; pos = 0
            }
            return seg < segments.size
        }

        fun readByte(): Int {
            if (!advance()) return 0
            return segments[seg][pos++].toInt() and 0xFF
        }

        fun readShort(): Int = readByte() or (readByte() shl 8)
        fun readInt(): Int = readByte() or (readByte() shl 8) or
            (readByte() shl 16) or (readByte() shl 24)

        fun skip(n: Int) { repeat(n) { readByte() } }

        fun readChars(cch: Int, wideStart: Boolean): String {
            var wide = wideStart
            val sb = StringBuilder(cch)
            var read = 0
            while (read < cch) {
                if (!advance()) break
                val available = segments[seg].size - pos
                val charBytes = if (wide) 2 else 1
                val take = minOf(cch - read, available / charBytes)
                if (take > 0) {
                    val byteLen = take * charBytes
                    sb.append(String(segments[seg], pos, byteLen,
                        if (wide) Charsets.UTF_16LE else Charsets.ISO_8859_1))
                    pos += byteLen; read += take
                }
                if (read < cch) {
                    // segment শেষ (বা বিজোড় byte বাকি): পরের segment-এর
                    // প্রথম byte নতুন compression flag
                    seg++; pos = 0
                    if (!advance()) break
                    wide = readByte() and 1 != 0
                }
            }
            return sb.toString()
        }
    }
}
