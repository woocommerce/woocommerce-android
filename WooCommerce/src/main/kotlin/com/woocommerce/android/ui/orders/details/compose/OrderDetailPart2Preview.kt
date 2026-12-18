package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutField
import com.woocommerce.android.ui.orders.details.OrderDetailAttributionUiState
import com.woocommerce.android.ui.orders.details.OrderDetailCustomAmountUi
import com.woocommerce.android.ui.orders.details.OrderDetailCustomerUiState
import com.woocommerce.android.ui.orders.details.OrderDetailGiftCardUi
import com.woocommerce.android.ui.orders.details.OrderDetailNoteGroupUi
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailNoteUi
import com.woocommerce.android.ui.orders.details.OrderDetailNotesUiState
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailShipmentTrackingItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailShipmentTrackingUiState
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelTrackingUi
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelUi
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailSubscriptionUi
import com.woocommerce.android.ui.orders.details.OrderDetailWooShippingItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailWooShippingShipmentUi
import com.woocommerce.android.util.PhoneContactOption

@Suppress("UnusedPrivateMember")
@PreviewLightDark
@Preview(name = "RTL", locale = "ar")
@Preview(name = "Large font", fontScale = 2f)
@Composable
private fun OrderDetailPart2CustomerAndShippingPreview() {
    WooDesignSystemThemeWithBackground {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space3),
        ) {
            OrderDetailCustomerSection(
                state = OrderDetailCustomerUiState(
                    billingAddress = "Alexandria Montgomery, 12 Rue de Rivoli, 75001 Paris, France",
                    shippingAddress = "Alexandria Montgomery, 45 Market Street, San Francisco, CA 94105",
                    isVirtualOrder = false,
                    shippingMethodTitle = "International Priority Mail Express Flat Rate",
                    formattedCustomerNote = "Please leave the parcel with the concierge.",
                    email = "alexandria@example.com",
                    phone = "+1 555 010 2030",
                    billingCheckoutFields = listOf(AdditionalCheckoutField(label = "VAT number", value = "FR123")),
                    shippingCheckoutFields = emptyList(),
                    hasCustomerId = true,
                ),
                isViewCustomerOrdersVisible = true,
                availablePhoneContactOptions = listOf(
                    PhoneContactOption.CALL,
                    PhoneContactOption.SMS,
                    PhoneContactOption.WHATSAPP,
                ),
                callbacks = previewCustomerCallbacks(),
            )
            OrderDetailAdditionalCheckoutInfoSection(
                fields = listOf(AdditionalCheckoutField(label = "Delivery date", value = "Dec 24, 2026")),
            )
            OrderDetailWooShippingSection(
                shipments = listOf(
                    previewWooShipment(localId = "a", position = 0, purchased = true, trackingNumber = "1Z999AA1"),
                    previewWooShipment(localId = "b", position = 1, purchased = false),
                    previewWooShipment(localId = "c", position = 2, purchased = true, refunded = true),
                ),
                callbacks = previewWooShippingCallbacks(),
            )
            OrderDetailLegacyShippingLabelsSection(
                labels = listOf(
                    OrderDetailShippingLabelUi.UnpackagedProducts(
                        headerTitle = "Unpackaged products",
                        products = listOf(previewPart2Product(itemId = 10L, name = "Ceramic mug")),
                    ),
                    OrderDetailShippingLabelUi.PurchasedLabel(
                        labelId = 7L,
                        packageTitle = "Package 1",
                        itemsCountText = "2 items",
                        products = listOf(previewPart2Product(itemId = 11L, name = "Blue hoodie")),
                        originAddress = "45 Market Street, San Francisco",
                        destinationAddress = "12 Rue de Rivoli, Paris",
                        packageName = "Medium box",
                        carrierInfo = "USPS Priority",
                        trackingState = OrderDetailShippingLabelTrackingUi.Active(
                            trackingNumber = "9400111899223",
                            trackingLink = "https://tools.usps.com/go/TrackConfirmAction",
                        ),
                        hasCommercialInvoice = true,
                    ),
                ),
                callbacks = previewLegacyShippingCallbacks(),
            )
            OrderDetailShipmentTrackingSection(
                state = OrderDetailShipmentTrackingUiState(
                    items = listOf(
                        OrderDetailShipmentTrackingItemUi(
                            remoteTrackingId = "t1",
                            provider = "UPS",
                            trackingNumber = "1Z12345E0205271688",
                            formattedDateShipped = "Dec 18, 2026",
                            trackingLink = "",
                        ),
                    ),
                ),
                callbacks = previewShipmentTrackingCallbacks(),
            )
        }
    }
}

@Suppress("UnusedPrivateMember")
@PreviewLightDark
@Preview(name = "RTL", locale = "ar")
@Preview(name = "Large font", fontScale = 2f)
@Composable
private fun OrderDetailPart2SecondaryAndNotesPreview() {
    WooDesignSystemThemeWithBackground {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space3),
        ) {
            OrderDetailAiThankYouCard(onAiThankYouNoteClicked = {})
            OrderDetailCustomFieldsCard(onCustomFieldsClicked = {})
            OrderDetailCustomAmountsSection(
                items = listOf(
                    OrderDetailCustomAmountUi(id = 1L, name = "Gift wrapping", formattedTotal = "US$5.00"),
                ),
            )
            OrderDetailShippingLinesSection(
                items = listOf(
                    OrderDetailShippingLineUi(
                        id = 2L,
                        name = "Express shipping",
                        methodName = "Flat rate",
                        formattedTotal = "US$12.00",
                    ),
                ),
            )
            OrderDetailSubscriptionsSection(
                items = listOf(
                    OrderDetailSubscriptionUi(
                        id = 3L,
                        title = "Subscription #3",
                        status = Subscription.Status.Active,
                        formattedStartDate = "Jan 3, 2026",
                        formattedEndDate = "\u00A0- Jan 3, 2027",
                        formattedTotalWithPeriod = "US$30.00 / month",
                    ),
                ),
            )
            OrderDetailGiftCardsSection(
                items = listOf(OrderDetailGiftCardUi(code = "GIFT-2026", formattedUsedAmount = "-US$10.00")),
            )
            OrderDetailAttributionSection(
                state = OrderDetailAttributionUiState(
                    originLabel = "Google Organic Search",
                    sourceType = "Organic",
                    campaign = "Holiday",
                    source = "google",
                    medium = "organic",
                    deviceType = "Mobile",
                    sessionPageViews = "4",
                ),
            )
            OrderDetailNotesSection(
                state = OrderDetailNotesUiState(
                    groups = listOf(
                        OrderDetailNoteGroupUi(
                            dateHeader = "Dec 18, 2026",
                            notes = listOf(
                                OrderDetailNoteUi(
                                    id = 1L,
                                    header = "Customer note · 10:42 AM",
                                    noteHtml = "<p>Gift wrap. See <a href=\"https://example.com\">guide</a>.</p>",
                                    type = OrderDetailNoteType.Customer,
                                ),
                                OrderDetailNoteUi(
                                    id = 2L,
                                    header = "System · 10:40 AM",
                                    noteHtml = "Order status changed to processing.",
                                    type = OrderDetailNoteType.System,
                                ),
                                OrderDetailNoteUi(
                                    id = 3L,
                                    header = "Private note · 10:30 AM",
                                    noteHtml = "Check stock before packing.",
                                    type = OrderDetailNoteType.Private,
                                ),
                            ),
                        ),
                    ),
                ),
                onAddOrderNoteClicked = {},
            )
            OrderDetailTrashCard(onTrashClicked = {})
        }
    }
}

private fun previewPart2Product(
    itemId: Long,
    name: String,
) = OrderDetailProductItemUi(
    itemId = itemId,
    productId = itemId,
    variationId = 0L,
    isVariation = false,
    name = name,
    formattedTotal = "US$45.00",
    quantityAndPriceText = "1 × US$45.00",
    skuText = "SKU-$itemId",
    attributesText = "Size: M",
    hasAddons = false,
    isZeroTotal = false,
    imageUrl = null,
)

private fun previewWooShipment(
    localId: String,
    position: Int,
    purchased: Boolean,
    refunded: Boolean = false,
    trackingNumber: String = "",
) = OrderDetailWooShippingShipmentUi(
    localId = localId,
    position = position,
    count = 3,
    purchased = purchased,
    refunded = refunded,
    itemsCountText = "2 items",
    items = listOf(
        OrderDetailWooShippingItemUi(title = "Blue hoodie", quantity = "1", imageUrl = null),
        OrderDetailWooShippingItemUi(title = "Ceramic mug", quantity = "1", imageUrl = null),
    ),
    labelId = if (purchased) 5L else null,
    trackingNumber = trackingNumber,
    trackingLink = "",
)

private fun previewCustomerCallbacks() = OrderDetailCustomerCallbacks(
    onEditCustomerNoteClicked = {},
    onEditShippingAddressClicked = {},
    onEditBillingAddressClicked = {},
    onEmailClicked = {},
    onCallClicked = {},
    onMessageClicked = {},
    onWhatsAppClicked = {},
    onTelegramClicked = {},
    onBillingExpandedChanged = {},
    onViewCustomerOrdersClicked = {},
)

private fun previewWooShippingCallbacks() = OrderDetailWooShippingCallbacks(
    onCreateShippingLabelClicked = {},
    onViewShippingLabelClicked = {},
    onRequestRefundClicked = {},
    onCopyTrackingNumber = {},
    onTrackShipment = {},
)

private fun previewLegacyShippingCallbacks() = OrderDetailLegacyShippingLabelsCallbacks(
    onProductClicked = {},
    onPrintShippingLabelClicked = {},
    onRefundShippingLabelClicked = {},
    onPrintCustomsFormClicked = {},
    onCopyTrackingNumber = {},
    onTrackShipment = {},
)

private fun previewShipmentTrackingCallbacks() = OrderDetailShipmentTrackingCallbacks(
    onAddTrackingClicked = {},
    onCopyTrackingNumber = {},
    onTrackShipment = {},
    onDeleteTrackingClicked = {},
)
