package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailHeaderUiState
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailStatusSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun givenPosOrder_whenRendered_thenSubtitleAndPosTagShown() {
        setStatusSection(isPosOrder = true)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_SUBTITLE).assertTextEquals(DATE_TIME)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_POS_TAG)
            .assertTextEquals(context.getString(R.string.pos_badge))
    }

    @Test
    fun givenBillingName_whenRendered_thenNameIsHeading() {
        setStatusSection()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_HEADER)
            .assertTextEquals(BILLING_NAME)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun givenStatus_whenRendered_thenContainerAnnouncesStatusAsClickableStop() {
        setStatusSection()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_CONTAINER)
            .assertHasClickAction()
            .assertContentDescriptionEquals(statusDescription)
    }

    @Test
    fun givenStatus_whenRendered_thenBadgeCarriesLabelAndSpokenDescription() {
        setStatusSection()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_TAGS, useUnmergedTree = true)
            .assertTextEquals(STATUS_LABEL)
            .assertContentDescriptionEquals(statusDescription)
    }

    @Test
    fun givenStatus_whenContainerClicked_thenEditCallbackInvoked() {
        var editClicks = 0
        setStatusSection(onEditOrderStatusClicked = { editClicks++ })

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_CONTAINER).performClick()

        assertThat(editClicks).isEqualTo(1)
    }

    @Test
    fun givenNoStatus_whenRendered_thenStatusContainerHidden() {
        setStatusSection(status = null)

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ORDER_STATUS_CONTAINER).assertCountEquals(0)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_STATUS_CARD).assertIsDisplayed()
    }

    private val statusDescription
        get() = context.getString(R.string.orderstatus_contentDesc_withStatus, STATUS_LABEL)

    private fun setStatusSection(
        isPosOrder: Boolean = false,
        status: OrderDetailStatusUiState? = OrderDetailStatusUiState(
            statusLabel = STATUS_LABEL,
            statusKey = "processing",
        ),
        onEditOrderStatusClicked: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailStatusSection(
                    header = OrderDetailHeaderUiState(
                        dateTimeSubtitle = DATE_TIME,
                        billingName = BILLING_NAME,
                        isPosOrder = isPosOrder,
                    ),
                    status = status,
                    onEditOrderStatusClicked = onEditOrderStatusClicked,
                )
            }
        }
    }

    private companion object {
        const val DATE_TIME = "Mar 3, 2026 at 10:42 AM"
        const val BILLING_NAME = "Alexandria Montgomery"
        const val STATUS_LABEL = "Processing"
    }
}
