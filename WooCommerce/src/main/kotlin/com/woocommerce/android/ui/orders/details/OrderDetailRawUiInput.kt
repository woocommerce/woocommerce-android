package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.model.Order
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.OrderShipmentTracking
import com.woocommerce.android.model.Refund
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShipmentUIModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import org.wordpress.android.fluxc.model.OrderAttributionInfo

data class OrderDetailRawUiInput(
    val viewState: OrderDetailViewState = OrderDetailViewState(),
    val orderNotes: List<OrderNote> = emptyList(),
    val orderRefunds: List<Refund> = emptyList(),
    val productList: List<OrderProduct> = emptyList(),
    val addonProductItemIds: Set<Long> = emptySet(),
    val feeLines: List<Order.FeeLine> = emptyList(),
    val shipmentTrackings: List<OrderShipmentTracking> = emptyList(),
    val wooShippingShipments: List<ShipmentUIModel> = emptyList(),
    val wooShippingLabels: List<ShippingLabelModel> = emptyList(),
    val shippingLabels: List<ShippingLabelModel> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val orderAttributionInfo: OrderAttributionInfo? = null,
    val isOrderNavigationVisible: Boolean = false,
    val isPreviousOrderEnabled: Boolean = false,
    val isNextOrderEnabled: Boolean = false,
)
