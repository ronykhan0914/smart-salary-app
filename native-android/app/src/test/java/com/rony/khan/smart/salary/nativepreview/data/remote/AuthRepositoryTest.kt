package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class AuthRepositoryTest {
    private class FakeTokenStore : SessionTokenStore {
        var savedUserId: Long? = null
        var savedToken: String? = null
        var cleared = false
        override fun currentToken(): String? = savedToken
        override fun save(userId: Long, token: String) {
            savedUserId = userId
            savedToken = token
        }
        override fun clearActiveSession() {
            cleared = true
            savedUserId = null
            savedToken = null
        }
    }

    private class FakeApi : SmartSalaryApi {
        var receivedLogin: LoginRequest? = null
        var loginResponse: Response<AuthResponse> = Response.success(
            AuthResponse("test-jwt", ApiUserDto(42L, "employee01", "E-42", JsonObject()))
        )
        var registerResponse: Response<AuthResponse> = loginResponse
        var receivedProfile: ProfilePatchRequest? = null
        var receivedPasswordChange: ChangePasswordRequest? = null
        var meResponse: Response<MeResponse> =
            Response.success(MeResponse(42L, "employee01", "E-42", JsonObject(), null, null))
        override suspend fun login(request: LoginRequest): Response<AuthResponse> {
            receivedLogin = request
            return loginResponse
        }
        override suspend fun register(request: RegisterRequest): Response<AuthResponse> = registerResponse
        override suspend fun changePassword(request: ChangePasswordRequest): Response<ApiOkResponse> {
            receivedPasswordChange = request
            return Response.success(ApiOkResponse(true))
        }
        override suspend fun me(): Response<MeResponse> = meResponse
        override suspend fun updateProfile(request: ProfilePatchRequest): Response<ApiOkResponse> {
            receivedProfile = request
            return Response.success(ApiOkResponse(true))
        }
        override suspend fun replaceFullSyncPayload(request: FullSyncRequest): Response<FullSyncResponse> =
            Response.success(FullSyncResponse(true, null))
        override suspend fun restoreFullPayload(): Response<RestoreResponse> =
            Response.success(RestoreResponse(JsonObject(), null))
        override suspend fun submitSyncOperations(request: SyncOperationsRequest): Response<SyncOperationsResponse> =
            Response.success(SyncOperationsResponse(true, emptyList(), 0L, null))
        override suspend fun getSyncOperationsState(): Response<SyncOperationsResponse> =
            Response.success(SyncOperationsResponse(true, emptyList(), 0L, null))
    }

    @Test fun successfulLoginPersistsServerTokenAndNormalizesUsername() = runBlocking {
        val api = FakeApi()
        val tokens = FakeTokenStore()
        val result = AuthRepository(api, tokens).login(" Employee01 ", "password")

        assertEquals("employee01", api.receivedLogin?.username)
        assertEquals(42L, tokens.savedUserId)
        assertEquals("test-jwt", tokens.savedToken)
        assertEquals(42L, result.user.id)
    }

    @Test fun unauthorizedLoginDoesNotPersistToken() = runBlocking {
        val api = FakeApi().apply {
            loginResponse = Response.error(
                401,
                """{"error":"invalid credentials"}""".toResponseBody("application/json".toMediaType())
            )
        }
        val tokens = FakeTokenStore()
        val error = runCatching { AuthRepository(api, tokens).login("employee01", "wrong") }.exceptionOrNull()

        assertTrue(error is ApiCallException)
        assertEquals(401, (error as ApiCallException).statusCode)
        assertFalse(tokens.savedToken != null)
    }

    @Test fun restoreSessionReturnsServerUserWhenTokenExists() = runBlocking {
        val tokens = FakeTokenStore().apply { savedToken = "valid-token"; savedUserId = 42L }
        val user = AuthRepository(FakeApi(), tokens).restoreSession()
        assertEquals("employee01", user?.username)
        assertFalse(tokens.cleared)
    }

    @Test fun restoreSessionClearsExpiredUnauthorizedToken() = runBlocking {
        val api = FakeApi().apply {
            meResponse = Response.error(
                401,
                """{"error":"expired token"}""".toResponseBody("application/json".toMediaType())
            )
        }
        val tokens = FakeTokenStore().apply { savedToken = "expired-token"; savedUserId = 42L }
        val user = AuthRepository(api, tokens).restoreSession()
        assertEquals(null, user)
        assertTrue(tokens.cleared)
    }

    @Test fun restoreSessionDoesNotEraseTokenOnServerFailure() = runBlocking {
        val api = FakeApi().apply {
            meResponse = Response.error(
                503,
                """{"error":"temporarily unavailable"}""".toResponseBody("application/json".toMediaType())
            )
        }
        val tokens = FakeTokenStore().apply { savedToken = "valid-token"; savedUserId = 42L }
        val error = runCatching { AuthRepository(api, tokens).restoreSession() }.exceptionOrNull()
        assertTrue(error is ApiCallException)
        assertEquals("valid-token", tokens.savedToken)
        assertFalse(tokens.cleared)
    }

    @Test fun profileUpdateSendsOnlyTheServerAllowlistedCompleteProfile() = runBlocking {
        val api = FakeApi()
        val profile = JsonObject().apply {
            addProperty("email", "employee@example.com")
            addProperty("name", "Employee Name")
            addProperty("ename", "Employee")
            addProperty("desig", "Operator")
            addProperty("employeeCode", "E-42")
        }
        AuthRepository(api, FakeTokenStore()).updateProfile(profile)
        assertEquals("E-42", api.receivedProfile?.profile?.get("employeeCode")?.asString)
    }

    @Test fun profileUpdateRejectsPartialProfileBecauseServerRequiresEmail() = runBlocking {
        val api = FakeApi()
        val profile = JsonObject().apply { addProperty("name", "Employee Name") }
        val error = runCatching { AuthRepository(api, FakeTokenStore()).updateProfile(profile) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(null, api.receivedProfile)
    }

    @Test fun passwordChangeRejectsInvalidUtf8LengthBeforeNetworkCall() = runBlocking {
        val api = FakeApi()
        val error = runCatching {
            AuthRepository(api, FakeTokenStore()).changePassword("old-password", "short")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(null, api.receivedPasswordChange)
    }

    @Test fun registrationRequiresTermsBeforeCallingServer() = runBlocking {
        val api = FakeApi()
        val tokens = FakeTokenStore()
        val request = RegisterRequest(
            username = "employee01",
            employeeCode = "E-42",
            password = "password",
            email = null,
            profile = JsonObject(),
            termsAccepted = false
        )
        val error = runCatching { AuthRepository(api, tokens).register(request) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(null, tokens.savedToken)
    }

    @Test fun registrationRetryRecoveryPersistsReturnedToken() = runBlocking {
        val api = FakeApi().apply {
            registerResponse = Response.success(
                AuthResponse("recovered-jwt", ApiUserDto(42L, "employee01", "E-42", JsonObject()), recovered = true)
            )
        }
        val tokens = FakeTokenStore()
        val result = AuthRepository(api, tokens).register(
            RegisterRequest("employee01", "E-42", "password", null, JsonObject(), true)
        )
        assertTrue(result.recovered == true)
        assertEquals("recovered-jwt", tokens.savedToken)
    }
}
