package com.woocommerce.android.ui.products

import com.woocommerce.android.R
import com.woocommerce.android.model.UiString
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.model.UiString.UiStringText
import org.apache.commons.text.StringEscapeUtils
import org.wordpress.android.fluxc.store.WCProductStore
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType.DUPLICATE_SKU
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType.INVALID_GLOBAL_UNIQUE_ID
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType.INVALID_MIN_MAX_QUANTITY

/**
 * Returns a user-friendly message for the errors the app can explain, or null when a generic error should be shown.
 *
 * The server's text is only used for [INVALID_MIN_MAX_QUANTITY]: the Min/Max Quantities plugin sends a translated
 * message that names the exact rule that was broken, which the error code alone doesn't tell.
 */
val WCProductStore.ProductError.userFacingMessage: UiString?
    get() = when (type) {
        DUPLICATE_SKU -> UiStringRes(R.string.product_inventory_update_sku_error)
        INVALID_GLOBAL_UNIQUE_ID -> UiStringRes(R.string.product_detail_invalid_global_unique_id_error)
        INVALID_MIN_MAX_QUANTITY ->
            message.takeIf { it.isNotBlank() }
                ?.let { UiStringText(StringEscapeUtils.unescapeHtml4(it)) }
                ?: UiStringRes(R.string.product_detail_invalid_min_max_quantity_error)
        else -> null
    }
