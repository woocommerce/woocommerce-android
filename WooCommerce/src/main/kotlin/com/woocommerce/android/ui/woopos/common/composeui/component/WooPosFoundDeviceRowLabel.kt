package com.woocommerce.android.ui.woopos.common.composeui.component

sealed interface WooPosFoundDeviceRowLabel {
    data class MergedChildren(val iconContentDescription: String) : WooPosFoundDeviceRowLabel

    data class WholeRow(val contentDescription: String) : WooPosFoundDeviceRowLabel
}
