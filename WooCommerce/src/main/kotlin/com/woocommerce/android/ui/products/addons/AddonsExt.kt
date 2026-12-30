package com.woocommerce.android.ui.products.addons

import com.woocommerce.android.model.Order
import org.wordpress.android.fluxc.domain.Addon
import org.wordpress.android.fluxc.domain.Addon.HasAdjustablePrice.Price.Adjusted
import org.wordpress.android.fluxc.domain.Addon.HasAdjustablePrice.Price.Adjusted.PriceType.*
import org.wordpress.android.fluxc.model.order.LineItem
import java.math.BigDecimal

private const val PERCENTAGE_BASED_PRICE_TYPE = "percentage_based"

fun Addon.HasAdjustablePrice.Price.Adjusted.handlePriceType(
    formatCurrencyForDisplay: (BigDecimal) -> String
) = when (priceType) {
    FlatFee -> this.toFormattedPrice(formatCurrencyForDisplay)
    PercentageBased -> "$value%"
    QuantityBased -> value
}

private fun Addon.HasAdjustablePrice.Price.Adjusted.toFormattedPrice(
    formatCurrencyForDisplay: (BigDecimal) -> String
) = value.toBigDecimalOrNull()
    ?.let { formatCurrencyForDisplay(it) }
    ?: value

/**
 * Before Product Add-Ons 6.4.0 the price is part of the name, like "Topping ($3.00)". From 6.9.0 it has its own field.
 * Orders placed with the versions in between don't record it.
 */
fun LineItem.AddOn.toOrderedAddon(): Addon {
    val nameAndPrice = Order.Item.Attribute(key = name, value = value)
    val recordedPrice = rawPrice
    val price = when {
        recordedPrice == null -> Adjusted(FlatFee, nameAndPrice.asAddonPrice)
        recordedPrice.toBigDecimalOrNull()?.signum() == 0 -> Adjusted(FlatFee, "")
        priceType == PERCENTAGE_BASED_PRICE_TYPE -> Adjusted(PercentageBased, recordedPrice)
        else -> Adjusted(FlatFee, recordedPrice)
    }

    return Addon.Checkbox(
        name = if (recordedPrice == null) nameAndPrice.addonName else name,
        titleFormat = Addon.TitleFormat.Label,
        description = null,
        required = false,
        position = 0,
        options = listOf(Addon.HasOptions.Option(price = price, label = value, image = ""))
    )
}
