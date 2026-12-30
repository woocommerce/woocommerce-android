package com.woocommerce.android.ui.woopos.home.items.coupons

import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosCouponCreationAvailability @Inject constructor() {
    private val isCouponsTabSelected = MutableStateFlow(false)
    private val isCouponsListReady = MutableStateFlow(false)

    val isAvailable: Flow<Boolean> = combine(isCouponsTabSelected, isCouponsListReady) { tabSelected, listReady ->
        tabSelected && listReady
    }.distinctUntilChanged()

    fun onCouponsTabSelectionChanged(isSelected: Boolean) {
        isCouponsTabSelected.value = isSelected
    }

    fun onCouponsListReadinessChanged(isReady: Boolean) {
        isCouponsListReady.value = isReady
    }
}
