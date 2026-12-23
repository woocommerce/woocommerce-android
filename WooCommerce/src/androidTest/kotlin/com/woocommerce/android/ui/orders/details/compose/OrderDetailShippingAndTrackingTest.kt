package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

@RunWith(AndroidJUnit4::class)
class OrderDetailShippingAndTrackingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val copiedNumbers = mutableListOf<String>()
    private val trackedLinks = mutableListOf<String>()
    private val viewLabelIds = mutableListOf<String>()
    private val createLabelIds = mutableListOf<String>()
    private val refundLabelIds = mutableListOf<Long>()
    private val printLabelIds = mutableListOf<Long>()
    private val customsFormLabelIds = mutableListOf<Long>()
    private val productClicks = mutableListOf<Long>()
    private val deletedNumbers = mutableListOf<String>()
    private var addTrackingClicks = 0

    @Test
    fun givenFirstOfThreeShipments_whenRendered_thenHeaderIsOneBased() {
        setWooShipping(listOf(wooShipment(localId = "a", position = 0, count = 3)))

        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_shipping_label_shipment_header, "1/3"))
            .assertIsDisplayed()
    }

    @Test
    fun givenPurchasedShipmentWithLabel_whenRefundRequested_thenCallbackReceivesLabelId() {
        setWooShipping(listOf(wooShipment(localId = "a", purchased = true, labelId = LABEL_ID)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingRefundMenu("a"), useUnmergedTree = true)
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_shipping_label_request_refund))
            .performClick()

        assertThat(refundLabelIds).containsExactly(LABEL_ID)
    }

    @Test
    fun givenShipmentWithTrackingNumber_whenCopySelected_thenCopyCallbackReceivesNumber() {
        setWooShipping(listOf(wooShipment(localId = "a", purchased = true, trackingNumber = TRACKING_NUMBER)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingTrackingMenu("a"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_copy_tracking_number))
            .performClick()

        assertThat(copiedNumbers).containsExactly(TRACKING_NUMBER)
    }

    @Test
    fun givenShipmentWithEmptyTrackingNumber_whenRendered_thenTrackingMenuHidden() {
        setWooShipping(listOf(wooShipment(localId = "a", purchased = true, trackingNumber = "")))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.wooShippingTrackingMenu("a"), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenShipmentWithTrackingLink_whenMenuOpened_thenTrackShipmentRouted() {
        setWooShipping(
            listOf(
                wooShipment(
                    localId = "a",
                    purchased = true,
                    trackingNumber = TRACKING_NUMBER,
                    trackingLink = TRACKING_LINK,
                ),
            ),
        )

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingTrackingMenu("a"), useUnmergedTree = true)
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_track_shipment)).performClick()

        assertThat(trackedLinks).containsExactly(TRACKING_LINK)
    }

    @Test
    fun givenShipmentWithoutTrackingLink_whenMenuOpened_thenTrackShipmentOmitted() {
        setWooShipping(listOf(wooShipment(localId = "a", purchased = true, trackingNumber = TRACKING_NUMBER)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingTrackingMenu("a"), useUnmergedTree = true)
            .performClick()

        composeTestRule.onAllNodesWithText(context.getString(R.string.orderdetail_track_shipment))
            .assertCountEquals(0)
    }

    @Test
    fun givenPurchasedShipment_whenViewLabelClicked_thenCallbackReceivesShipmentLocalId() {
        setWooShipping(listOf(wooShipment(localId = "a", purchased = true)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingViewLabel("a"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(viewLabelIds).containsExactly("a")
    }

    @Test
    fun givenUnpurchasedShipment_whenCreateLabelClicked_thenCallbackReceivesShipmentLocalId() {
        setWooShipping(listOf(wooShipment(localId = "b", purchased = false)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingCreateLabel("b"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(createLabelIds).containsExactly("b")
    }

    @Test
    fun givenRefundedShipment_whenRendered_thenRefundedBannerShown() {
        setWooShipping(listOf(wooShipment(localId = "c", purchased = true, refunded = true)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingRefundedBanner("c"), useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_shipping_label_refunded))
            .assertIsDisplayed()
    }

    @Test
    fun givenItemsRow_whenClicked_thenDialogShownAndDoneDismissesIt() {
        setWooShipping(listOf(wooShipment(localId = "a", purchased = false)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.wooShippingItemsRow("a"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG).assertIsDisplayed()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG_DONE).performClick()

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG).assertCountEquals(0)
    }

    @Test
    fun givenNoShipments_whenRendered_thenCardHidden() {
        setWooShipping(emptyList())

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.WOO_SHIPPING_CARD, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenUnpackagedProducts_whenRendered_thenProductsShownWithoutPrintOrToggleControls() {
        setLegacyLabels(listOf(unpackagedLabel()))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.LEGACY_UNPACKAGED_TITLE, useUnmergedTree = true)
            .assertTextEquals(UNPACKAGED_HEADER.uppercase())
        composeTestRule.onNodeWithTag(OrderDetailTestTags.unpackagedProductRow(PRODUCT_ID), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.orderdetail_shipping_label_print))
            .assertCountEquals(0)
        composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .assertCountEquals(0)
    }

    @Test
    fun givenUnpackagedProduct_whenClicked_thenProductCallbackReceivesItem() {
        setLegacyLabels(listOf(unpackagedLabel()))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.unpackagedProductRow(PRODUCT_ID), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(productClicks).containsExactly(PRODUCT_ID)
    }

    @Test
    fun givenActiveLabel_whenItemsToggled_thenProductNameScopedToRowShown() {
        setLegacyLabels(listOf(activeLabel()))

        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelItemsToggle(LABEL_ID),
            useUnmergedTree = true,
        )
            .performScrollTo()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performClick()

        composeTestRule.onNode(
            hasTestTag(OrderDetailTestTags.PRODUCT_ITEM_NAME) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.legacyShippingLabelProductRow(LABEL_ID, PRODUCT_ID))),
            useUnmergedTree = true,
        ).assertTextEquals(PRODUCT_NAME)
    }

    @Test
    fun givenActiveLabel_whenItemsCollapsed_thenProductRowsHidden() {
        setLegacyLabels(listOf(activeLabel()))

        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelItemsToggle(LABEL_ID),
            useUnmergedTree = true,
        )
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelItemsToggle(LABEL_ID),
            useUnmergedTree = true,
        )
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .performClick()

        composeTestRule.onAllNodesWithTag(
            OrderDetailTestTags.legacyShippingLabelProductRow(LABEL_ID, PRODUCT_ID),
            useUnmergedTree = true,
        ).assertCountEquals(0)
    }

    @Test
    fun givenActiveLabel_whenDetailsToggled_thenCarrierDetailsShown() {
        setLegacyLabels(listOf(activeLabel()))

        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelDetailsToggle(LABEL_ID),
            useUnmergedTree = true,
        )
            .performScrollTo()
            .performClick()

        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelDetailsPanel(LABEL_ID),
            useUnmergedTree = true,
        )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(CARRIER_INFO, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun givenActiveLabel_whenPrintClicked_thenPrintCallbackReceivesLabelId() {
        setLegacyLabels(listOf(activeLabel()))

        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelPrintButton(LABEL_ID),
            useUnmergedTree = true,
        )
            .performScrollTo()
            .performClick()

        assertThat(printLabelIds).containsExactly(LABEL_ID)
    }

    @Test
    fun givenActiveLabelWithCommercialInvoice_whenMenuOpened_thenRefundAndCustomsFormRouted() {
        setLegacyLabels(listOf(activeLabel(hasCommercialInvoice = true)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.legacyShippingLabelMenu(LABEL_ID), useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_shipping_label_print_customs_form))
            .performClick()
        assertThat(customsFormLabelIds).containsExactly(LABEL_ID)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.legacyShippingLabelMenu(LABEL_ID), useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_shipping_label_request_refund))
            .performClick()

        assertThat(refundLabelIds).containsExactly(LABEL_ID)
    }

    @Test
    fun givenActiveLabelWithoutCommercialInvoice_whenMenuOpened_thenCustomsFormOmitted() {
        setLegacyLabels(listOf(activeLabel(hasCommercialInvoice = false)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.legacyShippingLabelMenu(LABEL_ID), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        composeTestRule.onAllNodesWithText(context.getString(R.string.orderdetail_shipping_label_print_customs_form))
            .assertCountEquals(0)
    }

    @Test
    fun givenActiveLabel_whenTrackingCopyMenuSelected_thenCopyCallbackReceivesNumber() {
        setLegacyLabels(listOf(activeLabel()))

        composeTestRule.onNodeWithTag(
            OrderDetailTestTags.legacyShippingLabelTrackingMenu(LABEL_ID),
            useUnmergedTree = true,
        )
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_copy_tracking_number))
            .performClick()

        assertThat(copiedNumbers).containsExactly(TRACKING_NUMBER)
    }

    @Test
    fun givenRefundedLabel_whenRendered_thenPrintAndOverflowMenuHiddenAndRefundTextShown() {
        setLegacyLabels(listOf(activeLabel(trackingState = refundedTracking())))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.legacyShippingLabelPrintButton(LABEL_ID))
            .assertCountEquals(0)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.legacyShippingLabelMenu(LABEL_ID))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(REFUND_TITLE, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText(REFUND_SUBTITLE, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun givenShipmentTrackingItem_whenRendered_thenProviderNumberAndDateShown() {
        setShipmentTracking(listOf(trackingItem()))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.shipmentTrackingRow(TRACKING_ID), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(PROVIDER, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText(TRACKING_NUMBER, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText(DATE_SHIPPED, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun givenShipmentTrackingMenu_whenDeleteSelected_thenDeleteCallbackReceivesNumber() {
        setShipmentTracking(listOf(trackingItem(trackingLink = TRACKING_LINK)))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.shipmentTrackingMenu(TRACKING_ID), useUnmergedTree = true)
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_delete_tracking)).performClick()

        assertThat(deletedNumbers).containsExactly(TRACKING_NUMBER)
    }

    @Test
    fun givenShipmentTrackingWithoutLink_whenMenuOpened_thenTrackShipmentOmitted() {
        setShipmentTracking(listOf(trackingItem(trackingLink = "")))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.shipmentTrackingMenu(TRACKING_ID), useUnmergedTree = true)
            .performClick()

        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_copy_tracking_number))
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.orderdetail_track_shipment))
            .assertCountEquals(0)
    }

    @Test
    fun givenNoTrackingItems_whenRendered_thenHeaderAndAddButtonShown() {
        setShipmentTracking(emptyList())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.SHIPMENT_TRACKING_TITLE, useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.SHIPMENT_TRACKING_ADD, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(addTrackingClicks).isEqualTo(1)
    }

    private fun setWooShipping(shipments: List<OrderDetailWooShippingShipmentUi>) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailWooShippingSection(
                        shipments = shipments,
                        callbacks = OrderDetailWooShippingCallbacks(
                            onCreateShippingLabelClicked = { createLabelIds.add(it) },
                            onViewShippingLabelClicked = { viewLabelIds.add(it) },
                            onRequestRefundClicked = { refundLabelIds.add(it) },
                            onCopyTrackingNumber = { copiedNumbers.add(it) },
                            onTrackShipment = { trackedLinks.add(it) },
                        ),
                    )
                }
            }
        }
    }

    private fun setLegacyLabels(labels: List<OrderDetailShippingLabelUi>) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailLegacyShippingLabelsSection(
                        labels = labels,
                        callbacks = OrderDetailLegacyShippingLabelsCallbacks(
                            onProductClicked = { productClicks.add(it.itemId) },
                            onPrintShippingLabelClicked = { printLabelIds.add(it) },
                            onRefundShippingLabelClicked = { refundLabelIds.add(it) },
                            onPrintCustomsFormClicked = { customsFormLabelIds.add(it) },
                            onCopyTrackingNumber = { copiedNumbers.add(it) },
                            onTrackShipment = { trackedLinks.add(it) },
                        ),
                    )
                }
            }
        }
    }

    private fun setShipmentTracking(items: List<OrderDetailShipmentTrackingItemUi>) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailShipmentTrackingSection(
                        state = OrderDetailShipmentTrackingUiState(items = items),
                        callbacks = OrderDetailShipmentTrackingCallbacks(
                            onAddTrackingClicked = { addTrackingClicks++ },
                            onCopyTrackingNumber = { copiedNumbers.add(it) },
                            onTrackShipment = { trackedLinks.add(it) },
                            onDeleteTrackingClicked = { deletedNumbers.add(it) },
                        ),
                    )
                }
            }
        }
    }

    private fun wooShipment(
        localId: String,
        position: Int = 0,
        count: Int = 1,
        purchased: Boolean = false,
        refunded: Boolean = false,
        labelId: Long? = null,
        trackingNumber: String = "",
        trackingLink: String = "",
    ) = OrderDetailWooShippingShipmentUi(
        localId = localId,
        position = position,
        count = count,
        purchased = purchased,
        refunded = refunded,
        itemsCountText = ITEMS_COUNT,
        items = listOf(OrderDetailWooShippingItemUi(title = "Blue hoodie", quantity = "1", imageUrl = null)),
        labelId = labelId,
        trackingNumber = trackingNumber,
        trackingLink = trackingLink,
    )

    private fun unpackagedLabel() = OrderDetailShippingLabelUi.UnpackagedProducts(
        headerTitle = UNPACKAGED_HEADER,
        products = listOf(product(PRODUCT_ID)),
    )

    private fun activeLabel(
        hasCommercialInvoice: Boolean = false,
        trackingState: OrderDetailShippingLabelTrackingUi = activeTracking(),
    ) = OrderDetailShippingLabelUi.PurchasedLabel(
        labelId = LABEL_ID,
        packageTitle = PACKAGE_TITLE,
        itemsCountText = ITEMS_COUNT,
        products = listOf(product(PRODUCT_ID)),
        originAddress = "45 Market Street",
        destinationAddress = "12 Rue de Rivoli",
        packageName = "Medium box",
        carrierInfo = CARRIER_INFO,
        trackingState = trackingState,
        hasCommercialInvoice = hasCommercialInvoice,
    )

    private fun activeTracking() = OrderDetailShippingLabelTrackingUi.Active(
        trackingNumber = TRACKING_NUMBER,
        trackingLink = "",
    )

    private fun refundedTracking() = OrderDetailShippingLabelTrackingUi.Refunded(
        title = REFUND_TITLE,
        subtitle = REFUND_SUBTITLE,
    )

    private fun trackingItem(trackingLink: String = "") = OrderDetailShipmentTrackingItemUi(
        remoteTrackingId = TRACKING_ID,
        provider = PROVIDER,
        trackingNumber = TRACKING_NUMBER,
        formattedDateShipped = DATE_SHIPPED,
        trackingLink = trackingLink,
    )

    private fun product(itemId: Long) = OrderDetailProductItemUi(
        itemId = itemId,
        productId = itemId,
        variationId = 0L,
        isVariation = false,
        name = PRODUCT_NAME,
        formattedTotal = "US$45.00",
        quantityAndPriceText = "1 × US$45.00",
        skuText = null,
        attributesText = "",
        hasAddons = false,
        isZeroTotal = false,
        imageUrl = null,
    )

    private companion object {
        const val LABEL_ID = 7L
        const val PRODUCT_ID = 11L
        const val PRODUCT_NAME = "Blue hoodie"
        const val UNPACKAGED_HEADER = "Unpackaged products"
        const val PACKAGE_TITLE = "Package 1"
        const val ITEMS_COUNT = "2 items"
        const val CARRIER_INFO = "USPS Priority"
        const val REFUND_TITLE = "Refunded"
        const val REFUND_SUBTITLE = "Label refunded on Dec 18"
        const val TRACKING_ID = "tracking-1"
        const val TRACKING_NUMBER = "1Z999AA10123456784"
        const val TRACKING_LINK = "https://example.com/track/1Z999AA10123456784"
        const val PROVIDER = "UPS"
        const val DATE_SHIPPED = "Dec 18, 2026"
    }
}
