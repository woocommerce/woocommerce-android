package com.woocommerce.android.cardreader.remote

import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.internal.CardReaderBaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.suspendCancellableCoroutine
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

@ExperimentalCoroutinesApi
class CardReaderRemoteCollectQueueTest : CardReaderBaseUnitTest() {
    private val logWrapper: LogWrapper = mock()

    @Test
    fun `given queued B, when B locks, then A processing is not cancelled and B stops before collection`() = testBlocking {
        val queue = CardReaderRemoteCollectQueue(this, logWrapper)
        val releaseA = CompletableDeferred<Unit>()
        var bCancelled = false
        var cancelledSDK = false
        queue.enqueue("A") { releaseA.await() }
        queue.enqueue("B") { cancelled -> bCancelled = cancelled() }

        queue.cancelWaitingForInput("B") {
            cancelledSDK = true
            true
        }
        releaseA.complete(Unit)

        assertThat(cancelledSDK).isFalse()
        assertThat(bCancelled).isTrue()
    }

    @Test
    fun `given processing A, when lock cancel is refused, then the original task keeps its result`() = testBlocking {
        val queue = CardReaderRemoteCollectQueue(this, logWrapper)
        val processed = CompletableDeferred<Unit>()
        var completed = false
        var sdkCancelRequests = 0
        queue.enqueue("A") {
            processed.await()
            completed = true
        }

        queue.cancelWaitingForInput("A") {
            sdkCancelRequests++
            false
        }
        processed.complete(Unit)

        assertThat(sdkCancelRequests).isEqualTo(1)
        assertThat(completed).isTrue()
    }

    @Test
    fun `given A runs and queued B is cancelled, when C is enqueued, then C waits for A`() = testBlocking {
        // GIVEN
        val queue = CardReaderRemoteCollectQueue(this, logWrapper)
        val started = mutableListOf<String>()
        queue.enqueue("A") {
            started += "A"
            awaitCancellation()
        }
        queue.enqueue("B") { started += "B" }
        queue.cancel("B")

        // WHEN
        queue.enqueue("C") { started += "C" }

        // THEN
        assertThat(started).containsExactly("A")
        queue.cancel("A")
        assertThat(started).containsExactly("A", "C")
    }

    @Test
    fun `given Stripe throws from its cancellation handler, when collect is cancelled, then failure is logged`() =
        testBlocking {
            // GIVEN
            val queue = CardReaderRemoteCollectQueue(this, logWrapper)
            queue.enqueue("A") {
                suspendCancellableCoroutine<Unit> { continuation ->
                    continuation.invokeOnCancellation { error("Cancellation race") }
                }
            }

            // WHEN
            queue.cancel("A")

            // THEN
            verify(logWrapper).e(any(), any())
        }
}
