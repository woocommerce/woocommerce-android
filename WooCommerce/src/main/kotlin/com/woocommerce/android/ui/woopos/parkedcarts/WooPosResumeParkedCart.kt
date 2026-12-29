package com.woocommerce.android.ui.woopos.parkedcarts

import kotlinx.coroutines.CancellationException
import javax.inject.Inject

sealed class ResumeError {
    data object UnsupportedSnapshot : ResumeError()
    data object AlreadyResumed : ResumeError()
    data object Failed : ResumeError()
}

class ResumeParkedCartException(val error: ResumeError) : Exception(error.toString())

/**
 * Resumes a saved cart in two steps, so the cart fills at once. [prepare] works only on this device. [finish] then
 * removes the cart from the store in the background, so it can't be resumed again.
 */
class WooPosResumeParkedCart @Inject constructor(
    private val repository: WooPosParkedCartsRepository,
    private val resolver: WooPosParkedCartResolver,
) {
    suspend fun prepare(cart: WooPosParkedCart): Result<WooPosResolvedParkedCart> {
        if (cart.id in repository.removingCartIds.value) return failure(ResumeError.Failed)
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
        return if (resolved == null) failure(ResumeError.UnsupportedSnapshot) else Result.success(resolved)
    }

    suspend fun finish(cartId: Long): Result<Unit> {
        repository.markRemoving(cartId)
        try {
            val stillParked = repository.checkStillParked(cartId).getOrNull()
                ?: return Result.failure(ResumeParkedCartException(ResumeError.Failed))
            if (!stillParked) {
                repository.onNoLongerParked()
                return Result.failure(ResumeParkedCartException(ResumeError.AlreadyResumed))
            }
            // Another device may resume or delete it between the check and the delete.
            return when (repository.delete(cartId).getOrNull()) {
                WooPosParkedCartsRepository.DeleteOutcome.DELETED -> Result.success(Unit)
                WooPosParkedCartsRepository.DeleteOutcome.NO_LONGER_PARKED ->
                    Result.failure(ResumeParkedCartException(ResumeError.AlreadyResumed))
                null -> Result.failure(ResumeParkedCartException(ResumeError.Failed))
            }
        } finally {
            repository.unmarkRemoving(cartId)
        }
    }

    private fun failure(error: ResumeError) = Result.failure<WooPosResolvedParkedCart>(ResumeParkedCartException(error))
}
