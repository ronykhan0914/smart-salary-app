package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

data class LoginRequest(val username: String, val password: String)

data class RegisterRequest(
    val username: String,
    val employeeCode: String,
    val password: String,
    val email: String?,
    val profile: JsonObject,
    val termsAccepted: Boolean = true
)

data class ApiUserDto(
    val id: Long,
    val username: String,
    val employeeCode: String,
    val profile: JsonObject?
)

data class AuthResponse(
    val token: String,
    val user: ApiUserDto,
    val recovered: Boolean? = null
)

data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

data class MeResponse(
    val id: Long,
    val username: String,
    @SerializedName("employee_code") val employeeCode: String,
    val profile: JsonObject?,
    val email: String?,
    @SerializedName("created_at") val createdAt: String?
)

data class ProfilePatchRequest(val profile: JsonObject)
data class ApiOkResponse(val ok: Boolean, val message: String? = null)

data class FullSyncRequest(val payload: JsonObject)
data class FullSyncResponse(val ok: Boolean, val updatedAt: String?)

data class RestoreResponse(
    val payload: JsonObject,
    @SerializedName("updated_at") val updatedAt: String?
)

data class SyncOperationDto(
    val operationId: String,
    val entity: String,
    val payload: JsonElement?
)

data class SyncOperationsRequest(val operations: List<SyncOperationDto>)

data class SyncStateDto(
    @SerializedName("storage_key") val storageKey: String,
    val payload: JsonElement?,
    val revision: Long,
    @SerializedName("updated_at") val updatedAt: String
)

data class SyncOperationsResponse(
    val ok: Boolean,
    val state: List<SyncStateDto>,
    val revision: Long,
    val updatedAt: String?
)

data class ApiErrorDto(val error: String?)
