package com.woocommerce.android.ui.woopos.parkedcarts

import kotlinx.coroutines.CancellationException
import javax.inject.Inject

sealed class ResumeError {
    data object UnsupportedSnapshot : ResumeError()
    data object AlreadyResumed : ResumeError()
    data object Failed : ResumeError()
}

class ResumeParkedCartException(val error: ResumeError) : Exception(error.toString())

class WooPosResumeParkedCart @Inject constructor(
    private val repository: WooPosParkedCartsRepository,
    private val resolver: WooPosParkedCartResolver,
) {
    suspend operator fun invoke(cart: WooPosParkedCart): Result<WooPosResolvedParkedCart> {
        val snapshot = (cart.snapshot as? SnapshotResult.Success)?.snapshot
        if (snapshot == null) return failure(ResumeError.UnsupportedSnapshot)
        val resolved = try {
            resolver.resolve(snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: IllegalStateException) {
            // The products data source throws when no catalog source is active, and the resolver when a lookup fails
            return failure(ResumeError.Failed)
        }
        if (resolved == null) return failure(ResumeError.UnsupportedSnapshot)

        val error = removeFromParkedCarts(cart.id)
        return if (error == null) Result.success(resolved) else failure(error)
    }

    private suspend fun removeFromParkedCarts(orderId: Long): ResumeError? {
        val stillParked = repository.checkStillParked(orderId).getOrNull() ?: return ResumeError.Failed
        if (!stillParked) return ResumeError.AlreadyResumed
        return if (repository.delete(orderId).isSuccess) null else ResumeError.Failed
    }

    private fun failure(error: ResumeError) = Result.failure<WooPosResolvedParkedCart>(ResumeParkedCartException(error))
}
