package com.woocommerce.android.ui.woopos.parkedcarts.list

sealed class WooPosParkedCartsState {
    data object Loading : WooPosParkedCartsState()
    data class Error(val message: String) : WooPosParkedCartsState()
    data object Empty : WooPosParkedCartsState()
    data class Content(
        val rows: List<Row>,
        val isRefreshing: Boolean,
        val resumingCartId: Long?,
        val deletingCartIds: Set<Long> = emptySet(),
    ) : WooPosParkedCartsState()

    data class Row(
        val id: Long,
        val title: String,
        val subtitle: String,
        /** Up to four tiles for the image grid; null shows the product placeholder. */
        val imageUrls: List<String?> = PLACEHOLDER_ONLY,
    ) {
        companion object {
            val PLACEHOLDER_ONLY: List<String?> = listOf(null)
        }
    }
}

sealed class ResumeDialog {
    abstract val cartId: Long

    data class ParkFirst(override val cartId: Long) : ResumeDialog()
    data class Replace(override val cartId: Long) : ResumeDialog()
}

sealed class WooPosParkedCartsUIEvent {
    data class RowClicked(val cartId: Long) : WooPosParkedCartsUIEvent()
    data class DeleteClicked(val cartId: Long) : WooPosParkedCartsUIEvent()
    data object PullToRefresh : WooPosParkedCartsUIEvent()
    data object RetryClicked : WooPosParkedCartsUIEvent()
    data object ParkAndResumeClicked : WooPosParkedCartsUIEvent()
    data object ReplaceClicked : WooPosParkedCartsUIEvent()
    data object DialogDismissed : WooPosParkedCartsUIEvent()
    data object BackClicked : WooPosParkedCartsUIEvent()
}
