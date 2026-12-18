package com.woocommerce.android.ui.woopos.cardreader

import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus
import com.woocommerce.android.ui.payments.taptopay.isAvailable
import javax.inject.Inject

class WooPosIsTapToPayAvailable @Inject constructor(
    private val tapToPayAvailabilityStatus: TapToPayAvailabilityStatus,
) {
    suspend operator fun invoke(): Boolean = tapToPayAvailabilityStatus().isAvailable
}
