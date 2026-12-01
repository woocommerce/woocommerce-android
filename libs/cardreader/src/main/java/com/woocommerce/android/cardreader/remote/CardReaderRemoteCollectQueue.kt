package com.woocommerce.android.cardreader.remote

import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.describeWithCauses
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

internal class CardReaderRemoteCollectQueue(
    private val scope: CoroutineScope,
    private val logWrapper: LogWrapper,
) {
    private val oneCollectAtATime = Mutex()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val cancelBeforeCollect = ConcurrentHashMap.newKeySet<String>()

    @Volatile private var activeRequestId: String? = null

    private val stripeCancellationFailureHandler = CoroutineExceptionHandler { _, throwable ->
        logWrapper.e(TAG, "Stripe failed to cancel the collect: ${throwable.describeWithCauses()}")
    }

    fun enqueue(requestId: String, collect: suspend (() -> Boolean) -> Unit) {
        val job = scope.launch(stripeCancellationFailureHandler) {
            oneCollectAtATime.withLock {
                activeRequestId = requestId
                try {
                    collect { requestId in cancelBeforeCollect }
                } finally {
                    if (activeRequestId == requestId) activeRequestId = null
                    cancelBeforeCollect.remove(requestId)
                }
            }
        }
        jobs[requestId] = job
        job.invokeOnCompletion {
            jobs.remove(requestId, job)
            cancelBeforeCollect.remove(requestId)
        }
    }

    suspend fun cancelWaitingForInput(requestId: String, cancel: suspend () -> Boolean) {
        if (jobs[requestId]?.isActive != true) return
        cancelBeforeCollect.add(requestId)
        if (activeRequestId == requestId) cancel()
    }

    fun cancel(requestId: String) {
        jobs[requestId]?.cancel()
    }

    fun cancelAll() {
        jobs.values.forEach { it.cancel() }
    }

    private companion object {
        const val TAG = "CardReaderRemoteCollectQueue"
    }
}
