package com.rony.khan.smart.salary.nativepreview.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT

interface SmartSalaryApi {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<ApiOkResponse>

    @GET("api/me")
    suspend fun me(): Response<MeResponse>

    @PATCH("api/profile")
    suspend fun updateProfile(@Body request: ProfilePatchRequest): Response<ApiOkResponse>

    @PUT("api/sync")
    suspend fun replaceFullSyncPayload(@Body request: FullSyncRequest): Response<FullSyncResponse>

    @GET("api/restore")
    suspend fun restoreFullPayload(): Response<RestoreResponse>

    @POST("api/sync/operations")
    suspend fun submitSyncOperations(@Body request: SyncOperationsRequest): Response<SyncOperationsResponse>

    @GET("api/sync/operations")
    suspend fun getSyncOperationsState(): Response<SyncOperationsResponse>
}
