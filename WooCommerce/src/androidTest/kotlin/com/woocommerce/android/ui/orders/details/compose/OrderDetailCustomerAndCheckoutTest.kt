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
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutField
import com.woocommerce.android.ui.orders.details.OrderDetailCustomerUiState
import com.woocommerce.android.util.PhoneContactOption
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailCustomerAndCheckoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val billingExpandedChanges = mutableListOf<Boolean>()
    private var noteClicks = 0
    private var shippingEditClicks = 0
    private var billingEditClicks = 0
    private var emailClicks = 0
    private var callClicks = 0
    private var messageClicks = 0
    private var viewOrdersClicks = 0

    @Test
    fun givenCustomerNote_whenRendered_thenNoteTextIsChildOfCustomerNoteContainer() {
        setCustomer(customerState())

        composeTestRule.onNode(
            hasText(NOTE) and hasAnyAncestor(hasTestTag(OrderDetailTestTags.CUSTOMER_NOTE)),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun givenCustomerNote_whenRowClicked_thenEditNoteCallbackInvoked() {
        setCustomer(customerState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_NOTE_ROW, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(noteClicks).isEqualTo(1)
    }

    @Test
    fun givenEmptyCustomerNote_whenRendered_thenAddPromptShownWithoutTitle() {
        setCustomer(customerState(formattedCustomerNote = null))

        composeTestRule.onNodeWithText(context.getString(R.string.order_detail_add_customer_note))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOMER_NOTE_TITLE, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenVirtualOrder_whenRendered_thenShippingSectionHidden() {
        setCustomer(customerState(isVirtualOrder = true, billingAddress = ""))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOMER_SHIPPING_SECTION, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenVirtualOrderWithBillingAddress_whenRendered_thenBillingCollapsedWithShowToggle() {
        setCustomer(customerState(isVirtualOrder = true))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS, useUnmergedTree = true)
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_show_billing))
            .assertIsDisplayed()
    }

    @Test
    fun givenEmptyBillingAddress_whenRendered_thenBillingExpandedWithoutToggle() {
        setCustomer(customerState(billingAddress = ""))

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS, useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOMER_BILLING_TOGGLE, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenEmptyBilling_whenBillingAddressAdded_thenPanelStaysExpandedAndToggleShowsHide() {
        val billingAddress = mutableStateOf("")
        setCustomer(content = { customerState(billingAddress = billingAddress.value) })

        composeTestRule.runOnUiThread {
            billingAddress.value = BILLING
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.orderdetail_hide_billing))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun givenBillingToggle_whenToggled_thenExpandAndCollapseSemanticsAndCallbacksFire() {
        setCustomer(customerState())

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
    fun givenCheckoutFields_whenRendered_thenFieldsShownOutsideAddressRows() {
        setCustomer(
            customerState(
                billingCheckoutFields = listOf(AdditionalCheckoutField(label = "VAT number", value = "FR123")),
                shippingCheckoutFields = listOf(AdditionalCheckoutField(label = "Gate code", value = "4321")),
            ),
        )
        expandBilling()

        composeTestRule.onNode(
            hasText("FR123", substring = true) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.CUSTOMER_BILLING_CHECKOUT_FIELDS)),
            useUnmergedTree = true,
        ).performScrollTo().assertIsDisplayed()
        composeTestRule.onNode(
            hasText("4321", substring = true) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.CUSTOMER_SHIPPING_CHECKOUT_FIELDS)),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeTestRule.onAllNodes(
            hasText("FR123", substring = true) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS)),
            useUnmergedTree = true,
        ).assertCountEquals(0)
        composeTestRule.onAllNodes(
            hasText("4321", substring = true) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.CUSTOMER_SHIPPING_ADDRESS)),
            useUnmergedTree = true,
        ).assertCountEquals(0)
    }

    @Test
    fun givenAddressRows_whenClicked_thenEditCallbacksInvoked() {
        setCustomer(customerState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_SHIPPING_ADDRESS, useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        expandBilling()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(shippingEditClicks).isEqualTo(1)
        assertThat(billingEditClicks).isEqualTo(1)
    }

    @Test
    fun givenPhoneMenu_whenOpened_thenOnlyAvailableOptionsShownAndRouted() {
        setCustomer(
            state = customerState(),
            phoneOptions = listOf(PhoneContactOption.CALL, PhoneContactOption.SMS),
        )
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

    @Test
    fun givenEmailButton_whenClicked_thenEmailCallbackInvoked() {
        setCustomer(customerState())
        expandBilling()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_EMAIL_BUTTON, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(emailClicks).isEqualTo(1)
    }

    @Test
    fun givenCustomerWithId_whenViewOrdersVisible_thenButtonShownAndRouted() {
        setCustomer(customerState(hasCustomerId = true), isViewCustomerOrdersVisible = true)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_VIEW_ORDERS, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(viewOrdersClicks).isEqualTo(1)
    }

    @Test
    fun givenViewOrdersNotVisible_whenRendered_thenButtonHidden() {
        setCustomer(customerState(hasCustomerId = true), isViewCustomerOrdersVisible = false)

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOMER_VIEW_ORDERS, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenAdditionalCheckoutFields_whenEmpty_thenSectionHidden() {
        setAdditionalCheckoutInfo(fields = emptyList())

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ADDITIONAL_CHECKOUT_CARD, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenAdditionalCheckoutFields_whenPopulated_thenAllLabelValuePairsShown() {
        setAdditionalCheckoutInfo(
            fields = listOf(
                AdditionalCheckoutField(label = "Delivery date", value = "Dec 24"),
                AdditionalCheckoutField(label = "Gift message", value = "Happy holidays"),
            ),
        )

        composeTestRule.onNodeWithTag(OrderDetailTestTags.additionalCheckoutRow(0), useUnmergedTree = true)
            .assertTextEquals("Dec 24")
        composeTestRule.onNodeWithTag(OrderDetailTestTags.additionalCheckoutRow(1), useUnmergedTree = true)
            .assertTextEquals("Happy holidays")
        composeTestRule.onNodeWithText("Delivery date").assert(hasText("Dec 24"))
        composeTestRule.onNodeWithText("Gift message").assert(hasText("Happy holidays"))
    }

    private fun setCustomer(
        state: OrderDetailCustomerUiState,
        isViewCustomerOrdersVisible: Boolean = true,
        phoneOptions: List<PhoneContactOption> = listOf(PhoneContactOption.CALL, PhoneContactOption.SMS),
    ) = setCustomer(
        content = { state },
        isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
        phoneOptions = phoneOptions,
    )

    private fun setCustomer(
        content: () -> OrderDetailCustomerUiState,
        isViewCustomerOrdersVisible: Boolean = true,
        phoneOptions: List<PhoneContactOption> = listOf(PhoneContactOption.CALL, PhoneContactOption.SMS),
    ) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailCustomerSection(
                        state = content(),
                        isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
                        availablePhoneContactOptions = phoneOptions,
                        callbacks = OrderDetailCustomerCallbacks(
                            onEditCustomerNoteClicked = { noteClicks++ },
                            onEditShippingAddressClicked = { shippingEditClicks++ },
                            onEditBillingAddressClicked = { billingEditClicks++ },
                            onEmailClicked = { emailClicks++ },
                            onCallClicked = { callClicks++ },
                            onMessageClicked = { messageClicks++ },
                            onWhatsAppClicked = {},
                            onTelegramClicked = {},
                            onBillingExpandedChanged = { billingExpandedChanges.add(it) },
                            onViewCustomerOrdersClicked = { viewOrdersClicks++ },
                        ),
                    )
                }
            }
        }
    }

    private fun expandBilling() {
        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOMER_BILLING_TOGGLE, useUnmergedTree = true)
            .performScrollTo()
            .performClick()
    }

    private fun setAdditionalCheckoutInfo(fields: List<AdditionalCheckoutField>) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailAdditionalCheckoutInfoSection(fields = fields)
                }
            }
        }
    }

    private fun customerState(
        billingAddress: String = BILLING,
        isVirtualOrder: Boolean = false,
        formattedCustomerNote: String? = NOTE,
        billingCheckoutFields: List<AdditionalCheckoutField> = emptyList(),
        shippingCheckoutFields: List<AdditionalCheckoutField> = emptyList(),
        hasCustomerId: Boolean = true,
    ) = OrderDetailCustomerUiState(
        billingAddress = billingAddress,
        shippingAddress = SHIPPING,
        isVirtualOrder = isVirtualOrder,
        shippingMethodTitle = null,
        formattedCustomerNote = formattedCustomerNote,
        email = EMAIL,
        phone = PHONE,
        billingCheckoutFields = billingCheckoutFields,
        shippingCheckoutFields = shippingCheckoutFields,
        hasCustomerId = hasCustomerId,
    )

    private companion object {
        const val NOTE = "Leave at the front desk"
        const val BILLING = "12 Rue de Rivoli, Paris"
        const val SHIPPING = "45 Market Street, San Francisco"
        const val EMAIL = "customer@example.com"
        const val PHONE = "+15550102030"
    }
}
