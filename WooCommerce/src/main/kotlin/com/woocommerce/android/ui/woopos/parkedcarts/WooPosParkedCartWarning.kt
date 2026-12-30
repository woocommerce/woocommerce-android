package com.woocommerce.android.ui.woopos.parkedcarts

/** A problem with a resume that the cashier must see before taking payment, so it stays until dismissed. */
enum class WooPosParkedCartWarning {
    SAVE_FAILED,
    ALREADY_RESUMED,
    NOT_REMOVED,
}
