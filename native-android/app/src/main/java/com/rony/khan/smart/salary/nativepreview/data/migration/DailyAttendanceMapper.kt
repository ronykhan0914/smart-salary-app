package com.rony.khan.smart.salary.nativepreview.data.migration

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class DailyAttendanceRecord(
    val accountKey: String,
    val date: String,
    val rowOrdinal: Int,
    val status: String,
    val shift: String,
    val overtimeLabel: String,
    val overtimeHours: Double,
    val tiffinAmount: Double,
    val nightAmount: Double,
    val rawJson: String
)

object DailyAttendanceMapper {
    fun map(entries: List<LegacyStorageValue>): List<DailyAttendanceRecord> {
        val output = mutableListOf<DailyAttendanceRecord>()
        entries.filter { it.key.startsWith("day_") }.forEach { storage ->
            val accountKey = storage.key.removePrefix("day_")
            require(accountKey.isNotBlank()) { "Daily attendance key has no account scope." }
            val array = JsonParser.parseString(storage.value).takeIf { it.isJsonArray }?.asJsonArray
                ?: throw IllegalArgumentException("Daily attendance storage must be a JSON array.")
            array.forEachIndexed { index, element ->
                require(element.isJsonObject) { "Daily attendance row must be a JSON object." }
                val row = element.asJsonObject
                val date = row.stringValue("d")
                require(DATE_PATTERN.matches(date)) { "Daily attendance row has an invalid date." }
                output += DailyAttendanceRecord(
                    accountKey = accountKey,
                    date = date,
                    rowOrdinal = index,
                    status = row.stringValue("st"),
                    shift = row.stringValue("sh"),
                    overtimeLabel = row.stringValue("ot"),
                    overtimeHours = row.numberValue("oh"),
                    tiffinAmount = row.numberValue("ti"),
                    nightAmount = row.numberValue("ni"),
                    rawJson = row.toString()
                )
            }
        }
        return output
    }

    private fun JsonObject.stringValue(key: String): String =
        get(key)?.takeUnless { it is JsonNull || it.isJsonNull }?.let {
            if (it.isJsonPrimitive && it.asJsonPrimitive.isString) it.asString else it.toString()
        }.orEmpty()

    private fun JsonObject.numberValue(key: String): Double =
        get(key)?.takeUnless { it.isJsonNull }?.let {
            runCatching { it.asDouble }.getOrDefault(0.0)
        }?.takeIf { it.isFinite() } ?: 0.0

    private val DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
}
