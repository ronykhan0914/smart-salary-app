package com.rony.khan.smart.salary.nativepreview.data.migration

import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class SalaryHistoryRecord(
    val accountKey: String,
    val year: Int,
    val month: Int,
    val recordType: String,
    val rowOrdinal: Int,
    val payAmount: Double?,
    val rawJson: String
)

object SalaryHistoryMapper {
    fun map(entries: List<LegacyStorageValue>): List<SalaryHistoryRecord> {
        val output = mutableListOf<SalaryHistoryRecord>()

        entries.filter { it.key.startsWith("rec_") }.forEach { storage ->
            val accountKey = storage.key.removePrefix("rec_")
            require(accountKey.isNotBlank()) { "Salary history key has no account scope." }
            val array = JsonParser.parseString(storage.value).takeIf { it.isJsonArray }?.asJsonArray
                ?: throw IllegalArgumentException("Saved salary history must be a JSON array.")
            array.forEachIndexed { index, element ->
                if (!element.isJsonObject) return@forEachIndexed
                val row = element.asJsonObject
                val year = row.intValue("y")
                val month = row.intValue("m")
                if (!validPeriod(year, month)) return@forEachIndexed
                output += SalaryHistoryRecord(
                    accountKey, year, month, "saved", index,
                    (row.numberOrNull("manualPay") ?: row.numberOrNull("pay")), row.toString()
                )
            }
        }

        entries.firstOrNull { it.key == "accts" }?.let { storage ->
            val accounts = JsonParser.parseString(storage.value).takeIf { it.isJsonObject }?.asJsonObject
                ?: throw IllegalArgumentException("Legacy account collection must be a JSON object.")
            accounts.entrySet().forEach { (accountKey, profileElement) ->
                if (!profileElement.isJsonObject) return@forEach
                val profile = profileElement.asJsonObject
                val history = profile.get("hist")?.takeIf { it.isJsonArray }?.asJsonArray
                history?.forEachIndexed { index, item ->
                    if (!item.isJsonArray || item.asJsonArray.size() < 3) return@forEachIndexed
                    val row = item.asJsonArray
                    val year = row[0].intOrZero()
                    val month = row[1].intOrZero()
                    if (!validPeriod(year, month)) return@forEachIndexed
                    output += SalaryHistoryRecord(
                        accountKey, year, month, "excel", index,
                        row[2].numberOrNull(), row.toString()
                    )
                }
                val detail = profile.get("detail")?.takeIf { it.isJsonObject }?.asJsonObject
                if (detail != null) {
                    val year = detail.intValue("y")
                    val month = detail.intValue("m")
                    if (validPeriod(year, month)) {
                        output += SalaryHistoryRecord(
                            accountKey, year, month, "slip", 0,
                            detail.numberOrNull("pay"), detail.toString()
                        )
                    }
                }
            }
        }
        return output
    }

    private fun validPeriod(year: Int, month: Int) = year in 1900..3000 && month in 1..12

    private fun JsonObject.intValue(key: String): Int = get(key)?.intOrZero() ?: 0

    private fun JsonElement.intOrZero(): Int =
        takeUnless { it is JsonNull || it.isJsonNull }?.let { runCatching { it.asInt }.getOrDefault(0) } ?: 0

    private fun JsonObject.numberOrNull(key: String): Double? =
        get(key)?.numberOrNull()

    private fun JsonElement.numberOrNull(): Double? =
        takeUnless { it.isJsonNull }?.let { runCatching { it.asDouble }.getOrNull() }?.takeIf { it.isFinite() }
}
