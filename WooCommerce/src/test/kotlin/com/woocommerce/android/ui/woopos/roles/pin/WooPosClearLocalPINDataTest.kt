package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosClearLocalPINDataTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()
    private val store: WooPosLocalPINStore = mock()
    private val rateLimiter: WooPosLocalRateLimiter = mock()
    private val settings: WooPosLockSettings = mock()
    private val clearLocalPINData = WooPosClearLocalPINData(store, rateLimiter, settings)

    @Test
    fun `given PIN cleanup fails, when clearing local data, then attempts and containment are preserved`() = runTest {
        // GIVEN
        whenever(store.clearAll(any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))
        whenever(rateLimiter.clearAllAttempts(any())).thenReturn(Result.success(Unit))

        // WHEN
        clearLocalPINData()

        // THEN
        inOrder(store, rateLimiter) {
            verify(store).clearAll(any())
            verify(rateLimiter, never()).clearAllAttempts(any())
        }
        verifyNoInteractions(settings)
    }

    @Test
    fun `given attempt cleanup fails, when clearing local data, then PIN cleanup still completes`() = runTest {
        // GIVEN
        whenever(store.clearAll(any())).thenReturn(Result.success(Unit))
        whenever(rateLimiter.clearAllAttempts(any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))

        // WHEN
        clearLocalPINData()

        // THEN
        verify(store).clearAll(any())
        verify(rateLimiter).clearAllAttempts(any())
        verify(settings).clear(any())
    }

    @Test
    fun `given suspended PIN cleanup, when the caller cancels, then both stores finish cleanup`() = runTest {
        // GIVEN
        val gate = CompletableDeferred<Unit>()
        whenever(store.clearAll(any())).doSuspendableAnswer {
            gate.await()
            Result.success(Unit)
        }
        whenever(rateLimiter.clearAllAttempts(any())).thenReturn(Result.success(Unit))
        val cleanup = launch { clearLocalPINData() }
        runCurrent()

        // WHEN
        cleanup.cancel()
        gate.complete(Unit)
        cleanup.join()

        // THEN
        assertThat(cleanup.isCancelled).isTrue()
        verify(rateLimiter).clearAllAttempts(any())
        verify(settings).clear(any())
    }
}
