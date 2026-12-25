package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonElement

object SyncOutboxPolicy {
    const val MAX_BATCH_SIZE = 12
    const val BASE_RETRY_DELAY_MILLIS = 30_000L
    const val MAX_RETRY_DELAY_MILLIS = 6 * 60 * 60 * 1000L

    val allowedEntities = setOf(
        "rec", "day", "leave", "fund", "calendarHolidays",
        "namaz", "profile", "idCard", "photo"
    )

    fun validate(accountId: Long, entity: String, payload: JsonElement?) {
        require(accountId > 0L) { "A valid server account ID is required." }
        require(entity in allowedEntities) { "Unsupported sync entity." }
        require(payload != null || entity == "idCard" || entity == "photo") {
            "Only ID-card and photo entities may be deleted with a null payload."
        }
        require(payload == null || payload.isJsonObject || payload.isJsonArray || payload.isJsonPrimitive) {
            "Sync payload must be a JSON value."
        }
    }

    fun retryDelayMillis(previousAttemptCount: Int): Long {
        val exponent = previousAttemptCount.coerceIn(0, 20)
        val multiplier = 1L shl exponent
        return (BASE_RETRY_DELAY_MILLIS * multiplier).coerceAtMost(MAX_RETRY_DELAY_MILLIS)
    }
}
