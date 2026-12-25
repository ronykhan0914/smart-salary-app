package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonObject
import retrofit2.Response
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ApiCallException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

class AuthRepository(
    private val api: SmartSalaryApi,
    private val tokenStore: SessionTokenStore,
    private val onSessionReady: () -> Unit = {}
) {
    suspend fun login(username: String, password: String): AuthResponse {
        val response = api.login(LoginRequest(username.trim().lowercase(Locale.ROOT), password))
        val auth = response.requireBody()
        persistSession(auth)
        return auth
    }

    suspend fun register(request: RegisterRequest): AuthResponse {
        require(request.termsAccepted) { "Terms acceptance is required before registration." }
        val response = api.register(request.copy(username = request.username.trim().lowercase(Locale.ROOT)))
        val auth = response.requireBody()
        persistSession(auth)
        return auth
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): ApiOkResponse =
        api.changePassword(ChangePasswordRequest(currentPassword, newPassword)).requireBody()

    suspend fun currentUser(): MeResponse = api.me().requireBody()

    suspend fun restoreSession(): MeResponse? {
        if (tokenStore.currentToken().isNullOrBlank()) return null
        return try {
            currentUser()
        } catch (failure: ApiCallException) {
            if (failure.statusCode == 401 || failure.statusCode == 403) {
                withContext(Dispatchers.IO) { tokenStore.clearActiveSession() }
                null
            } else {
                throw failure
            }
        }
    }

    suspend fun updateProfile(profile: JsonObject): ApiOkResponse =
        api.updateProfile(ProfilePatchRequest(profile)).requireBody()

    suspend fun logout() = withContext(Dispatchers.IO) {
        tokenStore.clearActiveSession()
    }

    private suspend fun persistSession(response: AuthResponse) = withContext(Dispatchers.IO) {
        require(response.token.isNotBlank()) { "Authentication response did not include a token." }
        require(response.user.id > 0L) { "Authentication response did not include a valid server user ID." }
        tokenStore.save(response.user.id, response.token)
        onSessionReady()
    }

    private inline fun <reified T> Response<T>.requireBody(): T {
        if (!isSuccessful) {
            val raw = runCatching { errorBody()?.string() }.getOrNull()
            val message = runCatching {
                raw?.let { SmartSalaryApiClient.gson.fromJson(it, ApiErrorDto::class.java)?.error }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Server request failed (HTTP ${code()})."
            throw ApiCallException(code(), message)
        }
        return body() ?: throw ApiCallException(code(), "Server returned an empty response.")
    }
}
