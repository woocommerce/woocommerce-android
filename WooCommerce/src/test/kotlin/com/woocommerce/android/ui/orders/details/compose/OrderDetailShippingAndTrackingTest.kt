package com.woocommerce.android.ui.orders.details.compose

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailShipmentTrackingItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailShipmentTrackingUiState
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelTrackingUi
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelUi
import com.woocommerce.android.ui.orders.details.OrderDetailWooShippingItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailWooShippingShipmentUi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class OrderDetailShippingAndTrackingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val trackedLinks = mutableListOf<String>()
    private val customsFormLabelIds = mutableListOf<Long>()

    @Test
    fun `given shipments with and without a tracking link, when menus open, then only the link one can be tracked`() {
        setWooShipping(wooShipment(localId = "a", trackingLink = TRACKING_LINK), wooShipment(localId = "b"))

        openMenu(OrderDetailTestTags.wooShippingTrackingMenu("a"))
        menuItem(R.string.orderdetail_track_shipment).performClick()
        assertThat(trackedLinks).containsExactly(TRACKING_LINK)

        openMenu(OrderDetailTestTags.wooShippingTrackingMenu("b"))
        menuItem(R.string.orderdetail_copy_tracking_number).assertIsDisplayed()
        assertMenuItemAbsent(R.string.orderdetail_track_shipment)
    }

    @Test
    fun `given trackings with and without a link, when menus open, then only the link one can be tracked`() {
        setTrackings(trackingItem(id = "a", trackingLink = TRACKING_LINK), trackingItem(id = "b"))

        openMenu(OrderDetailTestTags.shipmentTrackingMenu("a"))
        menuItem(R.string.orderdetail_track_shipment).performClick()
        assertThat(trackedLinks).containsExactly(TRACKING_LINK)

        openMenu(OrderDetailTestTags.shipmentTrackingMenu("b"))
        menuItem(R.string.orderdetail_copy_tracking_number).assertIsDisplayed()
        assertMenuItemAbsent(R.string.orderdetail_track_shipment)
    }

    @Test
    fun `given a tracking, when its row is clicked, then its menu opens`() {
        setTrackings(trackingItem(id = "a"))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.shipmentTrackingRow("a")).performClick()

        menuItem(R.string.orderdetail_delete_tracking).assertIsDisplayed()
    }

    @Test
    fun `given labels with and without an invoice, when menus open, then only the invoice one has a customs form`() {
        setLegacyLabels(
            legacyLabel(labelId = 1L, hasCommercialInvoice = true),
            legacyLabel(labelId = 2L, hasCommercialInvoice = false),
        )

        openMenu(OrderDetailTestTags.legacyShippingLabelMenu(1L))
        menuItem(R.string.orderdetail_shipping_label_print_customs_form).performClick()
        assertThat(customsFormLabelIds).containsExactly(1L)

        openMenu(OrderDetailTestTags.legacyShippingLabelMenu(2L))
        menuItem(R.string.orderdetail_shipping_label_request_refund).assertIsDisplayed()
        assertMenuItemAbsent(R.string.orderdetail_shipping_label_print_customs_form)
    }

    @Test
    fun `given a shipment, when the items row is clicked, then the items dialog opens and Done dismisses it`() {
        setWooShipping(wooShipment(localId = "a"))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingItemsRow("a"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG).assertIsDisplayed()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG_DONE).performClick()
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG).assertCountEquals(0)
    }

    @Test
    fun `given a legacy label, when its items are toggled, then the product rows show and hide`() {
        setLegacyLabels(legacyLabel(labelId = 1L))

        assertTogglesContent(
            toggleTag = OrderDetailTestTags.legacyShippingLabelItemsToggle(1L),
            contentTag = OrderDetailTestTags.legacyShippingLabelProductRow(1L, PRODUCT_ID),
        )
    }

    @Test
    fun `given a legacy label, when its shipping details are toggled, then the details panel shows and hides`() {
        setLegacyLabels(legacyLabel(labelId = 1L))

        assertTogglesContent(
            toggleTag = OrderDetailTestTags.legacyShippingLabelDetailsToggle(1L),
            contentTag = OrderDetailTestTags.legacyShippingLabelDetailsPanel(1L),
        )
    }

    private fun assertTogglesContent(toggleTag: String, contentTag: String) {
        composeTestRule.onAllNodesWithTag(contentTag, useUnmergedTree = true).assertCountEquals(0)

        composeTestRule.onNodeWithTag(toggleTag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Expand)
        composeTestRule.onAllNodesWithTag(contentTag, useUnmergedTree = true).assertCountEquals(1)

        composeTestRule.onNodeWithTag(toggleTag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Collapse)
        composeTestRule.onAllNodesWithTag(contentTag, useUnmergedTree = true).assertCountEquals(0)
    }

    private fun openMenu(tag: String) {
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().performClick()
    }

    private fun menuItem(@StringRes text: Int) = composeTestRule.onNodeWithText(string(text))

    private fun assertMenuItemAbsent(@StringRes text: Int) {
        composeTestRule.onAllNodesWithText(string(text)).assertCountEquals(0)
    }

    private fun string(@StringRes id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun setWooShipping(vararg shipments: OrderDetailWooShippingShipmentUi) = setSection {
        OrderDetailWooShippingSection(
            shipments = shipments.toList(),
            callbacks = OrderDetailWooShippingCallbacks(
                onCreateShippingLabelClicked = {},
                onViewShippingLabelClicked = {},
                onRequestRefundClicked = {},
                onCopyTrackingNumber = {},
                onTrackShipment = { trackedLinks.add(it) },
            ),
        )
    }

    private fun setLegacyLabels(vararg labels: OrderDetailShippingLabelUi) = setSection {
        OrderDetailLegacyShippingLabelsSection(
            labels = labels.toList(),
            callbacks = OrderDetailLegacyShippingLabelsCallbacks(
                onProductClicked = {},
                onPrintShippingLabelClicked = {},
                onRefundShippingLabelClicked = {},
                onPrintCustomsFormClicked = { customsFormLabelIds.add(it) },
                onCopyTrackingNumber = {},
                onTrackShipment = {},
            ),
        )
    }

    private fun setSection(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    content()
                }
            }
        }
    }

    private fun setTrackings(vararg items: OrderDetailShipmentTrackingItemUi) {
        setSection {
            OrderDetailShipmentTrackingSection(
                state = OrderDetailShipmentTrackingUiState(items = items.toList()),
                callbacks = OrderDetailShipmentTrackingCallbacks(
                    onAddTrackingClicked = {},
                    onCopyTrackingNumber = {},
                    onTrackShipment = { trackedLinks.add(it) },
                    onDeleteTrackingClicked = {},
                ),
            )
        }
    }

    private fun wooShipment(localId: String, trackingLink: String = "") = OrderDetailWooShippingShipmentUi(
        localId = localId,
        position = 0,
        count = 1,
        purchased = true,
        refunded = false,
        itemsCountText = "1 item",
        items = listOf(OrderDetailWooShippingItemUi(title = "Blue hoodie", quantity = "1", imageUrl = null)),
        labelId = null,
        trackingNumber = TRACKING_NUMBER,
        trackingLink = trackingLink,
    )

    private fun trackingItem(id: String, trackingLink: String = "") = OrderDetailShipmentTrackingItemUi(
        remoteTrackingId = id,
        provider = "UPS",
        trackingNumber = TRACKING_NUMBER,
        formattedDateShipped = "Dec 18, 2026",
        trackingLink = trackingLink,
    )

    private fun legacyLabel(labelId: Long, hasCommercialInvoice: Boolean = false) =
        OrderDetailShippingLabelUi.PurchasedLabel(
            labelId = labelId,
            packageTitle = "Package $labelId",
            itemsCountText = "1 item",
            products = listOf(product()),
            originAddress = "45 Market Street",
            destinationAddress = "12 Rue de Rivoli",
            packageName = "Medium box",
            carrierInfo = "USPS Priority",
            trackingState = OrderDetailShippingLabelTrackingUi.Active(
                trackingNumber = TRACKING_NUMBER,
                trackingLink = "",
            ),
            hasCommercialInvoice = hasCommercialInvoice,
        )

    private fun product() = OrderDetailProductItemUi(
        itemId = PRODUCT_ID,
        productId = PRODUCT_ID,
        variationId = 0L,
        isVariation = false,
        name = "Blue hoodie",
        formattedTotal = "US$45.00",
        quantityAndPriceText = "1 × US$45.00",
        skuText = null,
        attributesText = "",
        hasAddons = false,
        isZeroTotal = false,
        imageUrl = null,
    )

    private companion object {
        const val PRODUCT_ID = 11L
        const val TRACKING_NUMBER = "1Z999AA10123456784"
        const val TRACKING_LINK = "https://example.com/track/1Z999AA10123456784"
    }
}
