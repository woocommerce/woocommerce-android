package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutField
import com.woocommerce.android.ui.orders.details.OrderDetailCustomerUiState
import com.woocommerce.android.util.PhoneContactOption
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class OrderDetailCustomerAndCheckoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = RuntimeEnvironment.getApplication()

    private val billingExpandedChanges = mutableListOf<Boolean>()
    private var callClicks = 0
    private var messageClicks = 0

    @Test
    fun `given empty billing, when a billing address is added, then the panel stays expanded`() {
        val billingAddress = mutableStateOf("")
        setCustomer { customerState(billingAddress = billingAddress.value) }

        composeTestRule.runOnUiThread { billingAddress.value = BILLING }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_hide_billing))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `given collapsed billing, when toggled twice, then it expands and collapses and reports both changes`() {
        setCustomer { customerState() }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_TOGGLE, useUnmergedTree = true)
            .performScrollTo()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_TOGGLE, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .performSemanticsAction(SemanticsActions.Collapse)

        assertThat(billingExpandedChanges).containsExactly(true, false)
    }

    @Test
    fun `given checkout fields, when rendered, then they are outside the tappable address rows`() {
        setCustomer {
            customerState(
                billingCheckoutFields = listOf(AdditionalCheckoutField(label = "VAT number", value = VAT_NUMBER)),
                shippingCheckoutFields = listOf(AdditionalCheckoutField(label = "Gate code", value = GATE_CODE)),
            )
        }
        expandBilling()

        assertTextCountInside(VAT_NUMBER, OrderDetailTestTags.CUSTOMER_BILLING_CHECKOUT_FIELDS, count = 1)
        assertTextCountInside(VAT_NUMBER, OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS, count = 0)
        assertTextCountInside(GATE_CODE, OrderDetailTestTags.CUSTOMER_SHIPPING_CHECKOUT_FIELDS, count = 1)
        assertTextCountInside(GATE_CODE, OrderDetailTestTags.CUSTOMER_SHIPPING_ADDRESS, count = 0)
    }

    @Test
    fun `given call and message options, when the phone menu is opened, then only those are shown and call is routed`() {
        setCustomer { customerState() }
        expandBilling()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_PHONE_MENU, useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onAllNodesWithText(context.getString(R.string.orderdetail_message_customer_using_whatsapp))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_call_customer)).performClick()

        assertThat(callClicks).isEqualTo(1)
        assertThat(messageClicks).isZero()
    }

    private fun assertTextCountInside(text: String, ancestorTag: String, count: Int) {
        composeTestRule.onAllNodes(
            hasText(text, substring = true) and hasAnyAncestor(hasTestTag(ancestorTag)),
            useUnmergedTree = true,
        ).assertCountEquals(count)
    }

    private fun expandBilling() {
        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_TOGGLE, useUnmergedTree = true)
            .performScrollTo()
            .performClick()
    }

    private fun setCustomer(state: () -> OrderDetailCustomerUiState) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailCustomerSection(
                        state = state(),
                        isViewCustomerOrdersVisible = false,
                        availablePhoneContactOptions = listOf(PhoneContactOption.CALL, PhoneContactOption.SMS),
                        callbacks = OrderDetailCustomerCallbacks(
                            onEditCustomerNoteClicked = {},
                            onEditShippingAddressClicked = {},
                            onEditBillingAddressClicked = {},
                            onEmailClicked = {},
                            onCallClicked = { callClicks++ },
                            onMessageClicked = { messageClicks++ },
                            onWhatsAppClicked = {},
                            onTelegramClicked = {},
                            onBillingExpandedChanged = { billingExpandedChanges.add(it) },
                            onViewCustomerOrdersClicked = {},
                        ),
                    )
                }
            }
        }
    }

    private fun customerState(
        billingAddress: String = BILLING,
        billingCheckoutFields: List<AdditionalCheckoutField> = emptyList(),
        shippingCheckoutFields: List<AdditionalCheckoutField> = emptyList(),
    ) = OrderDetailCustomerUiState(
        billingAddress = billingAddress,
        shippingAddress = "45 Market Street, San Francisco",
        isVirtualOrder = false,
        shippingMethodTitle = null,
        formattedCustomerNote = null,
        email = "customer@example.com",
        phone = "+15550102030",
        billingCheckoutFields = billingCheckoutFields,
        shippingCheckoutFields = shippingCheckoutFields,
        hasCustomerId = true,
    )

    private companion object {
        const val BILLING = "12 Rue de Rivoli, Paris"
        const val VAT_NUMBER = "FR123"
        const val GATE_CODE = "4321"
    }
}
