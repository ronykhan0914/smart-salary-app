package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonNull
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncOutboxPolicyTest {
    @Test fun serverEntityAllowlistIsAccepted() {
        SyncOutboxPolicy.allowedEntities.forEach { entity ->
            val payload = if (entity == "photo" || entity == "idCard") null
                else JsonParser.parseString("{}")
            SyncOutboxPolicy.validate(9L, entity, payload)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownEntityIsRejected() {
        SyncOutboxPolicy.validate(9L, "passwords", JsonParser.parseString("{}"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun nullIsRejectedForBusinessEntities() {
        SyncOutboxPolicy.validate(9L, "day", null)
    }

    @Test(expected = IllegalArgumentException::class)
    fun explicitJsonNullIsRejectedForBusinessEntities() {
        SyncOutboxPolicy.validate(9L, "day", JsonNull.INSTANCE)
    }

    @Test(expected = IllegalArgumentException::class)
    fun numericPayloadIsRejectedLikeTheServer() {
        SyncOutboxPolicy.validate(9L, "day", JsonParser.parseString("12"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun booleanPayloadIsRejectedLikeTheServer() {
        SyncOutboxPolicy.validate(9L, "day", JsonParser.parseString("true"))
    }

    @Test fun stringPayloadIsAcceptedLikeTheServer() {
        SyncOutboxPolicy.validate(9L, "photo", JsonParser.parseString("\"image-reference\""))
    }

    @Test fun nullIsAllowedForPhotoAndIdCardDeletion() {
        SyncOutboxPolicy.validate(9L, "photo", JsonNull.INSTANCE)
        SyncOutboxPolicy.validate(9L, "idCard", JsonNull.INSTANCE)
    }

    @Test fun retryBackoffStartsAtThirtySecondsAndCapsAtSixHours() {
        assertEquals(30_000L, SyncOutboxPolicy.retryDelayMillis(0))
        assertEquals(60_000L, SyncOutboxPolicy.retryDelayMillis(1))
        assertEquals(6 * 60 * 60 * 1000L, SyncOutboxPolicy.retryDelayMillis(20))
    }
}
