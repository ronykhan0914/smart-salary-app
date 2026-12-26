package com.rony.khan.smart.salary.nativepreview.data.remote

import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.rony.khan.smart.salary.nativepreview.data.local.SyncOutboxDao
import com.rony.khan.smart.salary.nativepreview.data.local.SyncOutboxEntity
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageCipher
import kotlinx.coroutines.CancellationException
import java.util.UUID

class SyncOutboxRepository(
    private val dao: SyncOutboxDao,
    private val api: SmartSalaryApi,
    private val cipher: LegacyStorageCipher,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
    private val newOperationId: () -> String = { UUID.randomUUID().toString() }
) {
    suspend fun enqueue(accountId: Long, entity: String, payload: JsonElement?): String {
        SyncOutboxPolicy.validate(accountId, entity, payload)
        val now = nowEpochMillis()
        val operationId = newOperationId()
        val json = SmartSalaryApiClient.gson.toJson(payload ?: JsonNull.INSTANCE)
        val encrypted = cipher.encrypt(json)
        val inserted = dao.enqueue(
            SyncOutboxEntity(
                operationId = operationId,
                accountId = accountId,
                entity = entity,
                encryptedPayloadBase64 = encrypted.ciphertextBase64,
                payloadIvBase64 = encrypted.ivBase64,
                createdAtEpochMillis = now,
                nextAttemptAtEpochMillis = now
            )
        )
        check(inserted != -1L) { "Sync operation ID already exists." }
        return operationId
    }

    suspend fun flushPending(accountId: Long): Int {
        require(accountId > 0L) { "A valid server account ID is required." }
        val batch = dao.pending(accountId, nowEpochMillis(), SyncOutboxPolicy.MAX_BATCH_SIZE)
        if (batch.isEmpty()) return 0

        try {
            val operations = batch.map { row ->
                val parsed = JsonParser.parseString(cipher.decrypt(row.encryptedPayloadBase64, row.payloadIvBase64))
                SyncOperationDto(
                    operationId = row.operationId,
                    entity = row.entity,
                    payload = if (parsed.isJsonNull) null else parsed
                )
            }
            val response = api.submitSyncOperations(SyncOperationsRequest(operations))
            if (!response.isSuccessful) {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull()
                val message = runCatching {
                    raw?.let { SmartSalaryApiClient.gson.fromJson(it, ApiErrorDto::class.java)?.error }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "Sync failed (HTTP ${response.code()})."
                throw ApiCallException(response.code(), message)
            }
            val body = response.body()
                ?: throw ApiCallException(response.code(), "Sync server returned an empty response.")
            if (!body.ok) throw ApiCallException(response.code(), "Sync server did not confirm the operation batch.")

            dao.deleteCompleted(batch.map { it.operationId })
            return batch.size
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = (error.message ?: "Network sync failed").take(300)
            val failedAt = nowEpochMillis()
            batch.forEach { row ->
                val delay = SyncOutboxPolicy.retryDelayMillis(row.attemptCount)
                dao.markFailed(row.operationId, failedAt + delay, message)
            }
            throw error
        }
    }

    suspend fun pendingCount(accountId: Long): Int = dao.countForAccount(accountId)
}
