package com.woocommerce.android.ui.woopos.common.data

import com.woocommerce.android.WooException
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
    /**
     * Returns success with null when the coupon does not exist, and a failure when the lookup fails.
     */
    suspend operator fun invoke(code: String): Result<Coupon?> = withContext(IO) {
        val result = store.getCouponByCode(site.get(), code)
        if (result.isError) {
            Result.failure(WooException(result.error))
        } else {
            Result.success(result.model?.toAppModel())
        }
    }
}
