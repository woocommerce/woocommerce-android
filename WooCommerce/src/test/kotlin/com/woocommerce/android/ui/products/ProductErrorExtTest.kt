package com.woocommerce.android.ui.products

import com.woocommerce.android.R
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.store.WCProductStore.ProductError
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType

class ProductErrorExtTest {
    @Test
    fun `given a duplicate SKU error, when mapping it, then the SKU message is returned`() {
        assertThat(ProductError(ProductErrorType.DUPLICATE_SKU, "raw").userFacingMessage)
            .isEqualTo(R.string.product_inventory_update_sku_error)
    }

    @Test
    fun `given a duplicate GTIN error, when mapping it, then the GTIN message is returned`() {
        assertThat(ProductError(ProductErrorType.INVALID_GLOBAL_UNIQUE_ID, "raw").userFacingMessage)
            .isEqualTo(R.string.product_detail_invalid_global_unique_id_error)
    }

    @Test
    fun `given a min-max quantity error, when mapping it, then the quantity message is returned`() {
        assertThat(ProductError(ProductErrorType.INVALID_MIN_MAX_QUANTITY, "raw").userFacingMessage)
            .isEqualTo(R.string.product_detail_invalid_min_max_quantity_error)
    }

    @Test
    fun `given an unmapped error with a server message, when mapping it, then no message is returned`() {
        ProductErrorType.entries
            .filterNot {
                it in setOf(
                    ProductErrorType.DUPLICATE_SKU,
                    ProductErrorType.INVALID_GLOBAL_UNIQUE_ID,
                    ProductErrorType.INVALID_MIN_MAX_QUANTITY
                )
            }
            .forEach { type -> assertThat(ProductError(type, "Raw server text").userFacingMessage).isNull() }
    }
}
