package com.woocommerce.android.ui.products

import androidx.annotation.StringRes
import com.woocommerce.android.R
import org.wordpress.android.fluxc.store.WCProductStore
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType.DUPLICATE_SKU
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType.INVALID_GLOBAL_UNIQUE_ID
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType.INVALID_MIN_MAX_QUANTITY

/**
 * Returns a user-friendly message for the errors the app can explain, or null when a generic error should be shown.
 * The server's own error text is never shown to the user.
 */
@get:StringRes
val WCProductStore.ProductError.userFacingMessage: Int?
    get() = when (type) {
        DUPLICATE_SKU -> R.string.product_inventory_update_sku_error
        INVALID_GLOBAL_UNIQUE_ID -> R.string.product_detail_invalid_global_unique_id_error
        INVALID_MIN_MAX_QUANTITY -> R.string.product_detail_invalid_min_max_quantity_error
        else -> null
    }
