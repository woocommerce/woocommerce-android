package com.woocommerce.android.ui.woopos.parkedcarts.list

sealed class WooPosParkedCartsState {
    data object Loading : WooPosParkedCartsState()
    data class Error(val message: String) : WooPosParkedCartsState()
    data object Empty : WooPosParkedCartsState()
    data class Content(
        val rows: List<Row>,
        val isRefreshing: Boolean,
        /** Rows being deleted here, or whose resume is still being finished on the store. */
        val deletingCartIds: Set<Long> = emptySet(),
    ) : WooPosParkedCartsState()

    data class Row(
        val id: Long,
        val title: String,
        val total: String,
        /** The item names, for a named cart only: an unnamed cart already shows them as its title. */
        val itemNames: String?,
        /** The item count and how long ago the cart was saved, e.g. "3 items · 25 min. ago". */
        val countAndAge: String,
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

data class DeleteDialog(val cartId: Long, val isDeleting: Boolean = false)

sealed class WooPosParkedCartsUIEvent {
    data class RowClicked(val cartId: Long) : WooPosParkedCartsUIEvent()
    data class DeleteClicked(val cartId: Long) : WooPosParkedCartsUIEvent()
    data object DeleteConfirmed : WooPosParkedCartsUIEvent()
    data object DeleteDismissed : WooPosParkedCartsUIEvent()
    data object PullToRefresh : WooPosParkedCartsUIEvent()
    data object RetryClicked : WooPosParkedCartsUIEvent()
    data object ParkAndResumeClicked : WooPosParkedCartsUIEvent()
    data object ReplaceClicked : WooPosParkedCartsUIEvent()
    data object DialogDismissed : WooPosParkedCartsUIEvent()
    data object BackClicked : WooPosParkedCartsUIEvent()
}
