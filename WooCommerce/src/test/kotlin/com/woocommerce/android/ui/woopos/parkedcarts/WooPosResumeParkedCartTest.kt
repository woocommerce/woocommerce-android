package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository.DeleteOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Date

class WooPosResumeParkedCartTest {
    private val removingCartIds = MutableStateFlow<Set<Long>>(emptySet())
    private val repository: WooPosParkedCartsRepository = mock {
        on { removingCartIds } doReturn removingCartIds
    }
    private val resolver: WooPosParkedCartResolver = mock()
    private val useCase = WooPosResumeParkedCart(repository, resolver)

    private val snapshot = WooPosParkedCartSnapshot(rows = emptyList())
    private val resolved = WooPosResolvedParkedCart(rows = emptyList(), missingCouponCodes = listOf("X"))

    @Before
    fun setUp() {
        doAnswer { removingCartIds.value += it.getArgument<Long>(0) }.whenever(repository).markRemoving(any())
        doAnswer { removingCartIds.value -= it.getArgument<Long>(0) }.whenever(repository).unmarkRemoving(any())
    }

    private fun cart(result: SnapshotResult) = WooPosParkedCart(
        id = CART_ID,
        name = null,
        parkedAt = Date(),
        total = "1",
        currency = "USD",
        itemNames = emptyList(),
        itemCount = 0,
        snapshot = result
    )

    private fun errorOf(result: Result<*>) = (result.exceptionOrNull() as ResumeParkedCartException).error

    @Test
    fun `given a resolvable snapshot, when prepare, then the resolved cart and no network calls`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(resolved)

        val result = useCase.prepare(cart(SnapshotResult.Success(snapshot)))

        assertThat(result.getOrNull()).isEqualTo(resolved)
        verify(repository, never()).checkStillParked(any())
        verify(repository, never()).delete(any())
    }

    @Test
    fun `given missing coupons, when prepare, then they are kept in the resolved cart`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(resolved)

        val result = useCase.prepare(cart(SnapshotResult.Success(snapshot)))

        assertThat(result.getOrThrow().missingCouponCodes).containsExactly("X")
    }

    @Test
    fun `given unsupported version, when prepare, then UnsupportedSnapshot and the resolver is not called`() =
        runTest {
            val result = useCase.prepare(cart(SnapshotResult.UnsupportedVersion(2)))

            assertThat(errorOf(result)).isEqualTo(ResumeError.UnsupportedSnapshot)
            verify(resolver, never()).resolve(any())
        }

    @Test
    fun `given unresolvable snapshot, when prepare, then UnsupportedSnapshot`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(null)

        val result = useCase.prepare(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.UnsupportedSnapshot)
    }

    @Test
    fun `given lookup throws, when prepare, then Failed`() = runTest {
        whenever(resolver.resolve(snapshot)).thenThrow(IllegalStateException("no source"))

        val result = useCase.prepare(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
    }

    @Test
    fun `given resolver is cancelled, when prepare, then rethrows`() = runTest {
        whenever(resolver.resolve(snapshot)).thenAnswer { throw CancellationException("cancelled") }

        val thrown = runCatching { useCase.prepare(cart(SnapshotResult.Success(snapshot))) }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(CancellationException::class.java)
    }

    @Test
    fun `given the cart is being removed, when prepare, then Failed and the resolver is not called`() = runTest {
        removingCartIds.value = setOf(CART_ID)

        val result = useCase.prepare(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
        verify(resolver, never()).resolve(any())
    }

    @Test
    fun `given still parked, when finish, then deleted and the cart is marked removing only while it runs`() =
        runTest {
            whenever(repository.checkStillParked(CART_ID)).thenReturn(Result.success(true))
            whenever(repository.delete(CART_ID)).thenReturn(Result.success(DeleteOutcome.DELETED))

            val result = useCase.finish(CART_ID)

            assertThat(result.isSuccess).isTrue()
            inOrder(repository) {
                verify(repository).markRemoving(CART_ID)
                verify(repository).checkStillParked(CART_ID)
                verify(repository).delete(CART_ID)
                verify(repository).unmarkRemoving(CART_ID)
            }
            assertThat(removingCartIds.value).isEmpty()
        }

    @Test
    fun `given the order is gone, when finish, then AlreadyResumed, no delete and the count refreshed`() = runTest {
        whenever(repository.checkStillParked(CART_ID)).thenReturn(Result.success(false))

        val result = useCase.finish(CART_ID)

        assertThat(errorOf(result)).isEqualTo(ResumeError.AlreadyResumed)
        verify(repository, never()).delete(any())
        verify(repository).onNoLongerParked()
        assertThat(removingCartIds.value).isEmpty()
    }

    @Test
    fun `given the check fails, when finish, then Failed and nothing deleted`() = runTest {
        whenever(repository.checkStillParked(CART_ID)).thenReturn(Result.failure(Exception("offline")))

        val result = useCase.finish(CART_ID)

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
        verify(repository, never()).delete(any())
        assertThat(removingCartIds.value).isEmpty()
    }

    @Test
    fun `given the delete fails, when finish, then Failed and the cart is no longer marked removing`() = runTest {
        whenever(repository.checkStillParked(CART_ID)).thenReturn(Result.success(true))
        whenever(repository.delete(CART_ID)).thenReturn(Result.failure(Exception("boom")))

        val result = useCase.finish(CART_ID)

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
        assertThat(removingCartIds.value).isEmpty()
    }

    @Test
    fun `given the order goes between the check and the delete, when finish, then AlreadyResumed`() = runTest {
        whenever(repository.checkStillParked(CART_ID)).thenReturn(Result.success(true))
        whenever(repository.delete(CART_ID)).thenReturn(Result.success(DeleteOutcome.NO_LONGER_PARKED))

        val result = useCase.finish(CART_ID)

        assertThat(errorOf(result)).isEqualTo(ResumeError.AlreadyResumed)
        assertThat(removingCartIds.value).isEmpty()
    }

    private companion object {
        const val CART_ID = 9L
    }
}
