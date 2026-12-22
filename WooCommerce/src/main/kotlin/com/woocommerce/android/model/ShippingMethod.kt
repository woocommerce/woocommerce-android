package com.woocommerce.android.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.model.WCShippingMethod
import java.math.BigDecimal

@Parcelize
data class ShippingMethod(
    val id: String,
    val title: String,
    val instanceId: String? = null,
    val cost: BigDecimal? = null
) : Parcelable

fun WCShippingMethod.toAppModel(): ShippingMethod {
    return ShippingMethod(id = this.id, title = this.title)
}
