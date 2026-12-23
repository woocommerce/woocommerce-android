package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailAttributionUiState
import com.woocommerce.android.ui.orders.details.OrderDetailContentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailCustomAmountUi
import com.woocommerce.android.ui.orders.details.OrderDetailCustomerUiState
import com.woocommerce.android.ui.orders.details.OrderDetailHeaderUiState
import com.woocommerce.android.ui.orders.details.OrderDetailNotesUiState
import com.woocommerce.android.ui.orders.details.OrderDetailPaidSummaryUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailScreenState
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState
import com.woocommerce.android.ui.orders.details.OrderDetailToolbarUiState
import com.woocommerce.android.ui.orders.details.OrderDetailUiState
import com.woocommerce.android.ui.orders.details.OrderDetailViewState
import com.woocommerce.android.util.PhoneContactOption
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val backDescription
        get() = context.getString(R.string.back)

    @Test
    fun givenContentState_whenRendered_thenContainerTagIsPresent() {
        setScreen(state = contentState())

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER).assertCountEquals(1)
    }

    @Test
    fun givenLoadingState_whenRendered_thenContainerTagIsAbsent() {
        setScreen(state = stateWith(OrderDetailScreenState.Loading))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER).assertCountEquals(0)
    }

    @Test
    fun givenEmptyState_whenRendered_thenContainerTagIsAbsent() {
        setScreen(state = stateWith(OrderDetailScreenState.Empty))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER).assertCountEquals(0)
    }

    @Test
    fun givenNoneState_whenRendered_thenNoOrderIsScrollableAndContainerIsAbsent() {
        setScreen(state = stateWith(OrderDetailScreenState.None))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.NO_ORDER).assert(hasScrollAction())
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER).assertCountEquals(0)
    }

    @Test
    fun givenPhoneLayout_whenRendered_thenBackNavigationIconIsShown() {
        setScreen(state = contentState(), showNavigationIcon = true)

        composeTestRule.onAllNodesWithContentDescription(backDescription).assertCountEquals(1)
    }

    @Test
    fun givenTwoPaneLayout_whenRendered_thenBackNavigationIconIsHidden() {
        setScreen(state = contentState(), showNavigationIcon = false)

        composeTestRule.onAllNodesWithContentDescription(backDescription).assertCountEquals(0)
    }

    @Test
    fun givenBackNavigationIcon_whenTapped_thenBackCallbackIsInvoked() {
        var backClicks = 0
        setScreen(
            state = contentState(),
            callbacks = screenCallbacks(onBackClicked = { backClicks++ }),
        )

        composeTestRule.onNodeWithContentDescription(backDescription).performClick()

        composeTestRule.runOnIdle { check(backClicks == 1) { "Expected one back click, got $backClicks" } }
    }

    @Test
    fun givenNoCustomAmounts_whenRendered_thenCustomAmountsSectionIsHidden() {
        setScreen(state = contentState(customAmounts = emptyList()))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOM_AMOUNTS_CARD).assertCountEquals(0)
    }

    @Test
    fun givenCustomAmounts_whenRendered_thenCustomAmountsSectionIsShown() {
        setScreen(
            state = contentState(
                customAmounts = listOf(
                    OrderDetailCustomAmountUi(
                        id = 1L,
                        name = "Gift wrap",
                        formattedTotal = "$3.00",
                    ),
                ),
            ),
        )

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOM_AMOUNTS_CARD).assertCountEquals(1)
    }

    @Test
    fun givenToolbarActions_whenTapped_thenEachCallbackIsRouted() {
        var editClicks = 0
        var previousClicks = 0
        var nextClicks = 0
        val state = contentState().copy(
            toolbar = OrderDetailToolbarUiState(
                title = "Order #1234",
                isEditEnabled = true,
                isOrderNavigationVisible = true,
                isPreviousOrderEnabled = true,
                isNextOrderEnabled = true,
            ),
        )
        setScreen(
            state = state,
            callbacks = screenCallbacks(
                onEditClicked = { editClicks++ },
                onPreviousOrderClicked = { previousClicks++ },
                onNextOrderClicked = { nextClicks++ },
            ),
        )

        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_PREVIOUS_ORDER).performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_NEXT_ORDER).performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_EDIT).performClick()

        composeTestRule.runOnIdle {
            check(previousClicks == 1) { "Expected one previous click, got $previousClicks" }
            check(nextClicks == 1) { "Expected one next click, got $nextClicks" }
            check(editClicks == 1) { "Expected one edit click, got $editClicks" }
        }
    }

    @Test
    fun givenPopulatedContent_whenScrolled_thenSectionsRenderInExpectedOrder() {
        setScreen(
            state = contentState(
                customAmounts = listOf(
                    OrderDetailCustomAmountUi(id = 1L, name = "Gift wrap", formattedTotal = "$3.00")
                ),
                shippingLines = listOf(
                    OrderDetailShippingLineUi(
                        id = 1L,
                        name = "Flat rate",
                        methodName = "Flat rate",
                        formattedTotal = "$5.00",
                    )
                ),
            ),
        )

        // Items in the content list, in order. Index is the LazyColumn item index.
        val expectedTags = listOf(
            OrderDetailTestTags.ORDER_STATUS_CARD,
            OrderDetailTestTags.CUSTOM_AMOUNTS_CARD,
            OrderDetailTestTags.CUSTOM_FIELDS_CARD,
            OrderDetailTestTags.SHIPPING_LINES_CARD,
            OrderDetailTestTags.PAYMENT_CARD,
            OrderDetailTestTags.CUSTOMER_CARD,
            OrderDetailTestTags.ATTRIBUTION_CARD,
            OrderDetailTestTags.ORDER_NOTES_CARD,
            OrderDetailTestTags.TRASH_CARD,
        )
        expectedTags.forEachIndexed { index, tag -> assertSectionAtIndex(index, tag, expectedTags) }
    }

    // performScrollToIndex clamps at the maximum scroll offset, so trailing items may not reach the top.
    // Instead of asserting the scrolled item is at the top, assert that it is displayed and that the
    // composed sections keep the expected vertical order.
    private fun assertSectionAtIndex(index: Int, tag: String, expectedTags: List<String>) {
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER).performScrollToIndex(index)
        composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
        val visibleTops = expectedTags.mapIndexedNotNull { sectionIndex, sectionTag ->
            composeTestRule
                .onAllNodesWithTag(sectionTag)
                .fetchSemanticsNodes()
                .firstOrNull { it.boundsInRoot.height > 0f }
                ?.let { sectionIndex to it.boundsInRoot.top }
        }
        check(visibleTops.any { it.first == index }) {
            "Expected $tag (index $index) to have positive visible bounds, saw $visibleTops"
        }
        visibleTops.zipWithNext().forEach { (above, below) ->
            check(above.second < below.second) {
                "Expected section ${above.first} (top=${above.second}) " +
                    "above section ${below.first} (top=${below.second})"
            }
        }
    }

    private fun setScreen(
        state: OrderDetailUiState,
        showNavigationIcon: Boolean = true,
        callbacks: OrderDetailScreenCallbacks = screenCallbacks(),
    ) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailScreen(
                    state = state,
                    showNavigationIcon = showNavigationIcon,
                    isViewCustomerOrdersVisible = false,
                    availablePhoneContactOptions = listOf(PhoneContactOption.CALL),
                    horizontalContentPadding = 0.dp,
                    callbacks = callbacks,
                )
            }
        }
    }

    private fun stateWith(screenState: OrderDetailScreenState) = OrderDetailUiState(
        toolbar = OrderDetailToolbarUiState(title = "Order #1234", isEditEnabled = true),
        screenState = screenState,
    )

    private fun contentState(
        customAmounts: List<OrderDetailCustomAmountUi> = emptyList(),
        shippingLines: List<OrderDetailShippingLineUi> = emptyList(),
    ) = stateWith(
        OrderDetailScreenState.Content(
            sections = OrderDetailContentUiState(
                header = OrderDetailHeaderUiState(
                    dateTimeSubtitle = "Dec 18, 2026 at 10:15",
                    billingName = "Alexandria Montgomery",
                    isPosOrder = false,
                ),
                orderStatus = OrderDetailStatusUiState(statusLabel = "Processing", statusKey = "processing"),
                isAiThankYouNoteVisible = false,
                products = null,
                customAmounts = customAmounts,
                shippingLines = shippingLines,
                refundedItems = null,
                wooShippingShipments = emptyList(),
                legacyShippingLabels = emptyList(),
                otherAdditionalCheckoutFields = emptyList(),
                payment = paymentUiState(),
                customer = customerUiState(),
                subscriptions = emptyList(),
                giftCards = emptyList(),
                shipmentTrackings = null,
                attribution = OrderDetailAttributionUiState(
                    originLabel = "Google",
                    sourceType = null,
                    campaign = null,
                    source = null,
                    medium = null,
                    deviceType = null,
                    sessionPageViews = null,
                ),
                orderNotes = OrderDetailNotesUiState(groups = emptyList()),
            ),
        ),
    )

    private fun screenCallbacks(
        onBackClicked: () -> Unit = {},
        onEditClicked: () -> Unit = {},
        onPreviousOrderClicked: () -> Unit = {},
        onNextOrderClicked: () -> Unit = {},
    ) = OrderDetailScreenCallbacks(
        toolbar = OrderDetailToolbarCallbacks(
            onBackClicked = onBackClicked,
            onPreviousOrderClicked = onPreviousOrderClicked,
            onNextOrderClicked = onNextOrderClicked,
            onEditClicked = onEditClicked,
        ),
        onRefreshRequested = {},
        onEditOrderStatusClicked = {},
        onAiThankYouNoteClicked = {},
        productList = OrderDetailProductListCallbacks(
            onProductClicked = {},
            onViewAddonsClicked = {},
            onMarkOrderCompleteClicked = {},
            onCreateShippingLabelClicked = {},
            onShippingLabelNoticeClicked = {},
            onProductMenuCreateShippingLabelClicked = {},
        ),
        onCustomFieldsClicked = {},
        onViewRefundedProductsClicked = {},
        wooShipping = wooShippingCallbacks(),
        legacyShippingLabels = legacyShippingCallbacks(),
        payment = OrderDetailPaymentCallbacks(
            onSeeReceiptClicked = {},
            onCollectPaymentClicked = {},
            onIssueRefundClicked = {},
            onPrintingInstructionsClicked = {},
        ),
        customer = customerCallbacks(),
        shipmentTracking = shipmentTrackingCallbacks(),
        onAddOrderNoteClicked = {},
        onTrashOrderClicked = {},
    )

    private fun paymentUiState() = OrderDetailPaymentUiState(
        showCoreBreakdown = true,
        formattedProductsTotal = "$40.00",
        formattedShippingTotal = "$5.00",
        formattedTaxesTotal = "$0.00",
        formattedTotal = "$45.00",
        discount = null,
        formattedFeesTotal = null,
        giftCardSummary = null,
        paidSummary = OrderDetailPaidSummaryUi.OnHold(message = "Awaiting payment"),
        refundSection = null,
        isIssueRefundVisible = false,
        isCollectPaymentVisible = false,
        receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Hidden,
    )

    private fun customerUiState() = OrderDetailCustomerUiState(
        billingAddress = "12 Rue de Rivoli, 75001 Paris",
        shippingAddress = "45 Market Street, San Francisco",
        isVirtualOrder = false,
        shippingMethodTitle = "Flat rate",
        formattedCustomerNote = null,
        email = "alexandria@example.com",
        phone = "+1 555 010 2030",
        billingCheckoutFields = emptyList(),
        shippingCheckoutFields = emptyList(),
        hasCustomerId = true,
    )

    private fun wooShippingCallbacks() = OrderDetailWooShippingCallbacks(
        onCreateShippingLabelClicked = {},
        onViewShippingLabelClicked = {},
        onRequestRefundClicked = {},
        onCopyTrackingNumber = {},
        onTrackShipment = {},
    )

    private fun legacyShippingCallbacks() = OrderDetailLegacyShippingLabelsCallbacks(
        onProductClicked = {},
        onPrintShippingLabelClicked = {},
        onRefundShippingLabelClicked = {},
        onPrintCustomsFormClicked = {},
        onCopyTrackingNumber = {},
        onTrackShipment = {},
    )

    private fun customerCallbacks() = OrderDetailCustomerCallbacks(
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

    private fun shipmentTrackingCallbacks() = OrderDetailShipmentTrackingCallbacks(
        onAddTrackingClicked = {},
        onCopyTrackingNumber = {},
        onTrackShipment = {},
        onDeleteTrackingClicked = {},
    )
}
