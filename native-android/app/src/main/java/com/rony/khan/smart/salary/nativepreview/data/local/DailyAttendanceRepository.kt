package com.rony.khan.smart.salary.nativepreview.data.local

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageCipher
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageSnapshotPolicy
import java.time.LocalDate

data class NativeAttendanceRecord(
    val date: String,
    val status: String,
    val shift: String,
    val overtimeLabel: String = "",
    val overtimeHours: Double = 0.0,
    val tiffinAmount: Double = 0.0,
    val nightAmount: Double = 0.0,
    val rowOrdinal: Int? = null,
    val rawJson: String? = null
)

/**
 * Account-scoped daily attendance persistence. Raw source fields are encrypted
 * before Room writes; reads verify the plaintext digest before exposing data.
 */
class DailyAttendanceRepository(
    private val dao: DailyAttendanceDao,
    private val cipher: LegacyStorageCipher,
    private val gson: Gson = Gson(),
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun save(accountKey: String, record: NativeAttendanceRecord): NativeAttendanceRecord {
        require(accountKey.isNotBlank()) { "অ্যাকাউন্ট শনাক্ত করা যায়নি।" }
        val parsedDate = runCatching { LocalDate.parse(record.date) }.getOrNull()
            ?: throw IllegalArgumentException("তারিখ YYYY-MM-DD ফরম্যাটে দিন।")
        require(record.status.isNotBlank()) { "উপস্থিতির অবস্থা নির্বাচন করুন।" }
        require(record.shift in ALLOWED_SHIFTS) { "শিফটের মান সঠিক নয়।" }
        require(listOf(record.overtimeHours, record.tiffinAmount, record.nightAmount).all { it.isFinite() }) {
            "ওভারটাইম ও ভাতার মান সঠিক নয়।"
        }
        require(record.overtimeHours >= 0.0 && record.tiffinAmount >= 0.0 && record.nightAmount >= 0.0) {
            "ওভারটাইম ও ভাতার মান ঋণাত্মক হতে পারে না।"
        }

        val ordinal = record.rowOrdinal ?: dao.nextRowOrdinal(accountKey, parsedDate.toString())
        require(ordinal >= 0) { "রেকর্ড নম্বর সঠিক নয়।" }
        val raw = record.rawJson ?: JsonObject().apply {
            addProperty("d", parsedDate.toString())
            addProperty("st", record.status)
            addProperty("sh", record.shift)
            addProperty("ot", record.overtimeLabel)
            addProperty("oh", record.overtimeHours)
            addProperty("ti", record.tiffinAmount)
            addProperty("ni", record.nightAmount)
        }.toString()
        val encrypted = cipher.encrypt(raw)
        dao.upsert(
            DailyAttendanceEntity(
                accountKey = accountKey,
                date = parsedDate.toString(),
                rowOrdinal = ordinal,
                status = record.status,
                shift = record.shift,
                overtimeLabel = record.overtimeLabel,
                overtimeHours = record.overtimeHours,
                tiffinAmount = record.tiffinAmount,
                nightAmount = record.nightAmount,
                encryptedRawJson = encrypted.ciphertextBase64,
                rawJsonIv = encrypted.ivBase64,
                sourceSha256 = LegacyStorageSnapshotPolicy.sha256(raw),
                importedAtEpochMillis = nowEpochMillis()
            )
        )
        return record.copy(date = parsedDate.toString(), rowOrdinal = ordinal, rawJson = raw)
    }

    suspend fun readDate(accountKey: String, date: String): List<NativeAttendanceRecord> {
        require(accountKey.isNotBlank()) { "অ্যাকাউন্ট শনাক্ত করা যায়নি।" }
        val normalizedDate = runCatching { LocalDate.parse(date).toString() }.getOrNull()
            ?: throw IllegalArgumentException("তারিখ YYYY-MM-DD ফরম্যাটে দিন।")
        return dao.readDate(accountKey, normalizedDate).map { row ->
            val raw = cipher.decrypt(row.encryptedRawJson, row.rawJsonIv)
            check(LegacyStorageSnapshotPolicy.sha256(raw) == row.sourceSha256) {
                "হাজিরার সংরক্ষিত তথ্য যাচাই হয়নি।"
            }
            NativeAttendanceRecord(
                date = row.date,
                status = row.status,
                shift = row.shift,
                overtimeLabel = row.overtimeLabel,
                overtimeHours = row.overtimeHours,
                tiffinAmount = row.tiffinAmount,
                nightAmount = row.nightAmount,
                rowOrdinal = row.rowOrdinal,
                rawJson = raw
            )
        }
    }

    suspend fun delete(accountKey: String, date: String, rowOrdinal: Int) {
        require(accountKey.isNotBlank()) { "অ্যাকাউন্ট শনাক্ত করা যায়নি।" }
        val normalizedDate = runCatching { LocalDate.parse(date).toString() }.getOrNull()
            ?: throw IllegalArgumentException("তারিখ YYYY-MM-DD ফরম্যাটে দিন।")
        require(rowOrdinal >= 0) { "রেকর্ড নম্বর সঠিক নয়।" }
        dao.deleteRow(accountKey, normalizedDate, rowOrdinal)
    }

    private companion object {
        val ALLOWED_SHIFTS = setOf("General", "A", "B")
    }
}
