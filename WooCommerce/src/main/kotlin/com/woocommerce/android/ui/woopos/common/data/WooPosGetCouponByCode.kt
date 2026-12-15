package com.woocommerce.android.ui.woopos.common.data

import com.woocommerce.android.model.Coupon
import com.woocommerce.android.model.toAppModel
import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.store.CouponStore
import javax.inject.Inject

class WooPosGetCouponByCode @Inject constructor(
    private val store: CouponStore,
    private val site: SelectedSite,
) {
    suspend operator fun invoke(code: String): Coupon? = withContext(IO) {
        store.getCouponByCode(site.get(), code)?.toAppModel()
    }
}
