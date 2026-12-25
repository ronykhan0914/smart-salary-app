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

    suspend fun changePassword(currentPassword: String, newPassword: String): ApiOkResponse {
        require(currentPassword.isNotBlank()) { "Current password is required." }
        require(newPassword.toByteArray(Charsets.UTF_8).size in 8..72) {
            "New password must be 8–72 UTF-8 bytes."
        }
        return api.changePassword(ChangePasswordRequest(currentPassword, newPassword)).requireBody()
    }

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

    suspend fun updateProfile(profile: JsonObject): ApiOkResponse {
        val allowed = setOf("email", "name", "ename", "desig", "employeeCode")
        require(profile.keySet().all { it in allowed }) { "Profile contains unsupported fields." }
        require(profile.keySet().containsAll(allowed)) { "Complete profile fields are required by the server." }
        val email = profile.get("email")?.asString?.trim().orEmpty()
        val employeeCode = profile.get("employeeCode")?.asString?.trim().orEmpty()
        require(email.length <= 254 && email.contains('@') && email.substringAfter('@').contains('.')) {
            "A valid email address is required."
        }
        require(employeeCode.length <= 80) { "Employee code must be at most 80 characters." }
        for (key in setOf("name", "ename", "desig", "employeeCode")) {
            val value = profile.get(key)
            require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                "Profile field $key must be text."
            }
            require(value.asString.length <= 160) { "Profile field $key is too long." }
        }
        return api.updateProfile(ProfilePatchRequest(profile)).requireBody()
    }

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
