package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailPaidSummaryUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentAdjustmentUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundSectionUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundsUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailRefundedShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailRefundsCardUiState
import com.woocommerce.android.ui.orders.details.OrderDetailViewState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailPaymentAndRefundsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private var seeReceiptClicks = 0
    private var collectPaymentClicks = 0
    private var issueRefundClicks = 0
    private var printingClicks = 0
    private var refundedProductsClicks = 0

    @Test
    fun givenRefundsWithProductsAndShipping_whenRendered_thenShippingLineMergedAndCountClickable() {
        setRefundsCard(
            state = refundsCard(
                refundedProductsText = "2 products refunded",
                shippingLines = listOf(OrderDetailRefundedShippingLineUi("Flat rate", "-US$12.00")),
            ),
        )

        composeTestRule.onNodeWithTag(OrderDetailTestTags.refundedShippingRow(0))
            .assertTextContains("Flat rate", substring = true)
            .assertTextContains("-US$12.00", substring = true)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.REFUNDS_COUNT).performClick()

        assertThat(refundedProductsClicks).isEqualTo(1)
    }

    @Test
    fun givenRefundsWithoutProductsCount_whenRendered_thenCountRowHidden() {
        setRefundsCard(state = refundsCard(refundedProductsText = null, shippingLines = emptyList()))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.REFUNDS_COUNT).assertCountEquals(0)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.REFUNDS_CARD).assertIsDisplayed()
    }

    @Test
    fun givenPaidOrder_whenRendered_thenTotalsAndPaidRowShown() {
        setPaymentSection(state = paymentState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_TOTAL, useUnmergedTree = true)
            .assertTextEquals(TOTAL)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_PAID, useUnmergedTree = true)
            .assertTextEquals(TOTAL)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_MESSAGE, useUnmergedTree = true)
            .assertTextEquals(PAID_MESSAGE)
    }

    @Test
    fun givenFeesAndGiftCards_whenRendered_thenCustomAmountsAndGiftCardRowsShown() {
        setPaymentSection(
            state = paymentState(
                formattedFeesTotal = FEES,
                giftCardSummary = OrderDetailPaymentAdjustmentUi(
                    formattedTotal = GIFT_CARDS,
                    itemsText = GIFT_CARD_CODE,
                ),
            ),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.custom_amounts), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_FEES_TOTAL, useUnmergedTree = true)
            .assertTextEquals(FEES)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_GIFT_CARD_TOTAL, useUnmergedTree = true)
            .assertTextEquals(GIFT_CARDS)
        composeTestRule.onNodeWithText(GIFT_CARD_CODE, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun givenZeroTotalOrderWithDiscount_whenRendered_thenCoreBreakdownHiddenAndDiscountShown() {
        setPaymentSection(
            state = paymentState(
                showCoreBreakdown = false,
                discount = OrderDetailPaymentAdjustmentUi(formattedTotal = "-US$5.00", itemsText = "SAVE5"),
                formattedTotal = "US$0.00",
            ),
        )

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PAYMENT_PRODUCTS_TOTAL, useUnmergedTree = true)
            .assertCountEquals(0)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_DISCOUNT_TOTAL, useUnmergedTree = true)
            .assertTextEquals("-US$5.00")
    }

    @Test
    fun givenItemizedRefunds_whenRendered_thenRefundRowMergedAndNetShown() {
        setPaymentSection(
            state = paymentState(
                refundSection = OrderDetailPaymentRefundSectionUi(
                    formattedNewTotal = NET_TOTAL,
                    refunds = OrderDetailPaymentRefundsUi.Items(
                        rows = listOf(
                            OrderDetailPaymentRefundRowUi(
                                id = REFUND_ID,
                                title = "Refund",
                                formattedAmount = "-US$20.00",
                                subtitle = "Store manager",
                            ),
                        ),
                    ),
                ),
            ),
        )

        composeTestRule.onNodeWithTag(OrderDetailTestTags.refundRow(REFUND_ID))
            .assertTextContains("-US$20.00", substring = true)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_NEW_TOTAL, useUnmergedTree = true)
            .assertTextEquals(NET_TOTAL)
    }

    @Test
    fun givenTotalOnlyRefunds_whenRendered_thenBoldRefundTotalShown() {
        setPaymentSection(
            state = paymentState(
                refundSection = OrderDetailPaymentRefundSectionUi(
                    formattedNewTotal = NET_TOTAL,
                    refunds = OrderDetailPaymentRefundsUi.TotalOnly(formattedRefundTotal = "-US$20.00"),
                ),
            ),
        )

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_REFUND_TOTAL, useUnmergedTree = true)
            .assertTextEquals("-US$20.00")
    }

    @Test
    fun givenUnpaidOnHoldOrder_whenCollectPaymentVisible_thenCollectClickInvoked() {
        setPaymentSection(
            state = paymentState(
                paidSummary = OrderDetailPaidSummaryUi.OnHold(message = "Awaiting payment"),
                isCollectPaymentVisible = true,
                isIssueRefundVisible = false,
            ),
        )

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PAYMENT_PAID, useUnmergedTree = true)
            .assertCountEquals(0)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PAYMENT_ISSUE_REFUND).assertCountEquals(0)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_COLLECT_PAYMENT)
            .performScrollTo()
            .performClick()

        assertThat(collectPaymentClicks).isEqualTo(1)
    }

    @Test
    fun givenIssueRefundVisible_whenClicked_thenIssueRefundCallbackInvoked() {
        setPaymentSection(state = paymentState(isIssueRefundVisible = true))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_ISSUE_REFUND)
            .performScrollTo()
            .performClick()

        assertThat(issueRefundClicks).isEqualTo(1)
    }

    @Test
    fun givenReceiptVisible_whenClicked_thenSeeReceiptCallbackInvoked() {
        setPaymentSection(state = paymentState(receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Visible))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT)
            .performScrollTo()
            .performClick()

        assertThat(seeReceiptClicks).isEqualTo(1)
    }

    @Test
    fun givenReceiptLoading_whenRendered_thenReceiptDisabledWithProgressIndicator() {
        composeTestRule.mainClock.autoAdvance = false
        setPaymentSection(state = paymentState(receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Loading))
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT, useUnmergedTree = true)
            .assertIsNotEnabled()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT_PROGRESS, useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun givenReceiptHidden_whenRendered_thenReceiptNotShown() {
        setPaymentSection(state = paymentState(receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Hidden))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenPrintingInstructions_whenClicked_thenPrintingCallbackInvoked() {
        setPaymentSection(state = paymentState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PAYMENT_PRINTING_INSTRUCTIONS, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(printingClicks).isEqualTo(1)
    }

    private fun setRefundsCard(state: OrderDetailRefundsCardUiState) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailRefundsCard(
                    state = state,
                    onViewRefundedProductsClicked = { refundedProductsClicks++ },
                )
            }
        }
    }

    private fun setPaymentSection(state: OrderDetailPaymentUiState) {
        composeTestRule.setContent {
            PaymentHarness(state = state)
        }
    }

    @Composable
    private fun PaymentHarness(state: OrderDetailPaymentUiState) {
        WooDesignSystemThemeWithBackground {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OrderDetailPaymentSection(
                    state = state,
                    callbacks = OrderDetailPaymentCallbacks(
                        onSeeReceiptClicked = { seeReceiptClicks++ },
                        onCollectPaymentClicked = { collectPaymentClicks++ },
                        onIssueRefundClicked = { issueRefundClicks++ },
                        onPrintingInstructionsClicked = { printingClicks++ },
                    ),
                )
            }
        }
    }

    private fun refundsCard(
        refundedProductsText: String?,
        shippingLines: List<OrderDetailRefundedShippingLineUi>,
    ) = OrderDetailRefundsCardUiState(
        title = "Refunds",
        refundedProductsText = refundedProductsText,
        refundedShippingLines = shippingLines,
    )

    private fun paymentState(
        showCoreBreakdown: Boolean = true,
        discount: OrderDetailPaymentAdjustmentUi? = null,
        formattedFeesTotal: String? = null,
        giftCardSummary: OrderDetailPaymentAdjustmentUi? = null,
        formattedTotal: String = TOTAL,
        paidSummary: OrderDetailPaidSummaryUi = OrderDetailPaidSummaryUi.Paid(
            formattedPaidAmount = TOTAL,
            message = PAID_MESSAGE,
        ),
        refundSection: OrderDetailPaymentRefundSectionUi? = null,
        isIssueRefundVisible: Boolean = false,
        isCollectPaymentVisible: Boolean = false,
        receiptButtonStatus: OrderDetailViewState.ReceiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Hidden,
    ) = OrderDetailPaymentUiState(
        showCoreBreakdown = showCoreBreakdown,
        formattedProductsTotal = "US$100.00",
        formattedShippingTotal = "US$10.00",
        formattedTaxesTotal = "US$5.00",
        formattedTotal = formattedTotal,
        discount = discount,
        formattedFeesTotal = formattedFeesTotal,
        giftCardSummary = giftCardSummary,
        paidSummary = paidSummary,
        refundSection = refundSection,
        isIssueRefundVisible = isIssueRefundVisible,
        isCollectPaymentVisible = isCollectPaymentVisible,
        receiptButtonStatus = receiptButtonStatus,
    )

    private companion object {
        const val TOTAL = "US$115.00"
        const val NET_TOTAL = "US$95.00"
        const val PAID_MESSAGE = "Paid with card ending in 4242"
        const val FEES = "US$3.00"
        const val GIFT_CARDS = "-US$8.00"
        const val GIFT_CARD_CODE = "GIFT-CODE-1"
        const val REFUND_ID = 7L
    }
}
