package com.woocommerce.android.ui.woopos.parkedcarts

import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * The cart's latest save request, for screens outside the cart that need to know what it holds, such as the saved
 * carts list. Only the cart writes it. Null means the contents are unknown: parking is off, or the cart is not alive.
 */
@ActivityRetainedScoped
class WooPosCurrentCart @Inject constructor() {
    private val _request = MutableStateFlow<WooPosParkCartRequest?>(null)
    val request: StateFlow<WooPosParkCartRequest?> = _request.asStateFlow()

    fun update(request: WooPosParkCartRequest?) {
        _request.value = request
    }
}
