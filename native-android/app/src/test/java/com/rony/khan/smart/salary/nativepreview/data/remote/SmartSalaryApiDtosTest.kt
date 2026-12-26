package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSalaryApiDtosTest {
    @Test fun registrationIncludesMandatoryTermsAcceptanceAndProfile() {
        val request = RegisterRequest(
            username = "employee01",
            employeeCode = "E-001",
            password = "not-a-real-password",
            email = null,
            profile = JsonParser.parseString("""{"name":"Test Employee"}""").asJsonObject
        )
        val json = SmartSalaryApiClient.gson.toJson(request)
        val parsed = JsonParser.parseString(json).asJsonObject
        assertTrue(parsed.get("termsAccepted").asBoolean)
        assertTrue(parsed.get("profile").asJsonObject.has("name"))
        assertTrue(parsed.has("email"))
        assertTrue(parsed.get("email").isJsonNull)
    }

    @Test fun syncOperationPreservesExplicitNullForPhotoDeletion() {
        val request = SyncOperationsRequest(
            listOf(SyncOperationDto(
                operationId = "123e4567-e89b-42d3-a456-426614174000",
                entity = "photo",
                payload = null
            ))
        )
        val json = SmartSalaryApiClient.gson.toJson(request)
        val operation = JsonParser.parseString(json).asJsonObject
            .getAsJsonArray("operations")[0].asJsonObject
        assertEquals("photo", operation.get("entity").asString)
        assertTrue(operation.has("payload"))
        assertTrue(operation.get("payload").isJsonNull)
    }

    @Test fun meResponseMapsSnakeCaseServerFields() {
        val response = SmartSalaryApiClient.gson.fromJson(
            """{"id":7,"username":"employee01","employee_code":"E-001","profile":{},"email":"e@example.com","created_at":"2026-12-25T00:00:00Z"}""",
            MeResponse::class.java
        )
        assertEquals("E-001", response.employeeCode)
        assertEquals("2026-12-25T00:00:00Z", response.createdAt)
    }

    @Test fun syncStateMapsSnakeCaseEntityFields() {
        val response = SmartSalaryApiClient.gson.fromJson(
            """{"ok":true,"state":[{"storage_key":"day","payload":[],"revision":2,"updated_at":"2026-12-25T00:00:00Z"}],"revision":4,"updatedAt":"2026-12-25T00:00:00Z"}""",
            SyncOperationsResponse::class.java
        )
        assertEquals("day", response.state.single().storageKey)
        assertEquals(2L, response.state.single().revision)
        assertEquals(4L, response.revision)
    }
}
