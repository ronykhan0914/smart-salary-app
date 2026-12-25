package com.rony.khan.smart.salary.nativepreview.data.remote

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

class SyncOutboxWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val dependencies = NativeApiDependencies(applicationContext)
        val accountId = dependencies.tokenStore.activeUserId() ?: return Result.success()

        return try {
            repeat(MAX_BATCHES_PER_RUN) {
                if (dependencies.syncOutboxRepository.flushPending(accountId) == 0) {
                    return Result.success()
                }
            }
            if (dependencies.syncOutboxRepository.pendingCount(accountId) > 0) Result.retry()
            else Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ApiCallException) {
            when {
                error.statusCode == 401 || error.statusCode == 403 -> Result.success()
                error.statusCode == 408 || error.statusCode == 429 || error.statusCode >= 500 -> Result.retry()
                else -> Result.failure()
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private companion object {
        const val MAX_BATCHES_PER_RUN = 4
    }
}
