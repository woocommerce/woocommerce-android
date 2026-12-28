package com.woocommerce.android.ui.woopos.parkedcarts

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.Date

class WooPosResumeParkedCartTest {
    private val repository: WooPosParkedCartsRepository = mock()
    private val resolver: WooPosParkedCartResolver = mock()
    private val useCase = WooPosResumeParkedCart(repository, resolver)

    private val snapshot = WooPosParkedCartSnapshot(rows = emptyList())
    private val resolved = WooPosResolvedParkedCart(rows = emptyList(), missingCouponCodes = listOf("X"))

    private fun cart(result: SnapshotResult) = WooPosParkedCart(
        id = 9L,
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
    fun `given unsupported version, when resuming, then UnsupportedSnapshot and no repository calls`() = runTest {
        val result = useCase(cart(SnapshotResult.UnsupportedVersion(2)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.UnsupportedSnapshot)
        verifyNoInteractions(repository)
        verifyNoInteractions(resolver)
    }

    @Test
    fun `given unresolvable snapshot, when resuming, then UnsupportedSnapshot and no repository calls`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(null)

        val result = useCase(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.UnsupportedSnapshot)
        verifyNoInteractions(repository)
    }

    @Test
    fun `given checkStillParked false, when resuming, then AlreadyResumed and no delete`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(resolved)
        whenever(repository.checkStillParked(9L)).thenReturn(Result.success(false))

        val result = useCase(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.AlreadyResumed)
        verify(repository, never()).delete(any())
    }

    @Test
    fun `given checkStillParked fails, when resuming, then Failed and no delete`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(resolved)
        whenever(repository.checkStillParked(9L)).thenReturn(Result.failure(Exception("boom")))

        val result = useCase(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
        verify(repository, never()).delete(any())
    }

    @Test
    fun `given delete fails, when resuming, then Failed`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(resolved)
        whenever(repository.checkStillParked(9L)).thenReturn(Result.success(true))
        whenever(repository.delete(9L)).thenReturn(Result.failure(Exception("boom")))

        val result = useCase(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
    }

    @Test
    fun `given success, when resuming, then delete called once and resolved cart returned`() = runTest {
        whenever(resolver.resolve(snapshot)).thenReturn(resolved)
        whenever(repository.checkStillParked(9L)).thenReturn(Result.success(true))
        whenever(repository.delete(9L)).thenReturn(Result.success(Unit))

        val result = useCase(cart(SnapshotResult.Success(snapshot)))

        assertThat(result.getOrNull()).isEqualTo(resolved)
        verify(repository).delete(9L)
    }

    @Test
    fun `given lookup throws, when resuming, then Failed and no repository calls`() = runTest {
        whenever(resolver.resolve(snapshot)).thenThrow(IllegalStateException("no source"))

        val result = useCase(cart(SnapshotResult.Success(snapshot)))

        assertThat(errorOf(result)).isEqualTo(ResumeError.Failed)
        verifyNoInteractions(repository)
    }

    @Test
    fun `given resolver is cancelled, when resuming, then rethrows and no repository calls`() = runTest {
        whenever(resolver.resolve(snapshot)).thenAnswer { throw CancellationException("cancelled") }

        val thrown = runCatching { useCase(cart(SnapshotResult.Success(snapshot))) }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(CancellationException::class.java)
        verifyNoInteractions(repository)
    }
}
