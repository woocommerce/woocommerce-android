package com.woocommerce.android.e2e.screens.orders

import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.woocommerce.android.R
import com.woocommerce.android.e2e.helpers.util.ComposeUiAutomator
import com.woocommerce.android.e2e.helpers.util.OrderData
import com.woocommerce.android.e2e.helpers.util.Screen
import com.woocommerce.android.e2e.helpers.util.allText
import com.woocommerce.android.ui.orders.details.compose.OrderDetailTestTags
import com.woocommerce.android.ui.orders.list.OrderListTestTags

class SingleOrderScreen : Screen(R.id.orderDetail_root) {
    private val device = UiDevice.getInstance(getInstrumentation())
    private val composeUi = ComposeUiAutomator()

    fun goBackToOrdersScreen(): OrderListScreen {
        if (
            device.findObject(By.res(OrderListTestTags.SCREEN)) == null &&
            isElementDisplayed(R.id.orderDetail_root)
        ) {
            pressBack()
        }

        return OrderListScreen()
    }

    fun assertOrderStatus(orderStatus: String): SingleOrderScreen {
        composeUi.waitFor(
            selector = By.res(OrderDetailTestTags.ORDER_STATUS_TAGS).text(orderStatus),
            description = "order status '$orderStatus'",
        )
        return this
    }

    fun assertCustomerName(customerName: String): SingleOrderScreen {
        composeUi.waitFor(
            selector = By.res(OrderDetailTestTags.ORDER_STATUS_HEADER).text(customerName),
            description = "customer name '$customerName'",
        )
        return this
    }

    fun assertOrderId(orderId: Int): SingleOrderScreen {
        // The toolbar title is set after the order loads, so wait for the title text itself
        // rather than for the content list, which can render before the title is updated.
        composeUi.waitFor(
            selector = By.res(OrderDetailTestTags.TOOLBAR).hasDescendant(By.text("Order #$orderId")),
            description = "toolbar title 'Order #$orderId'",
        )
        return this
    }

    fun assertCustomerNote(customerNote: String): SingleOrderScreen {
        composeUi.scrollTextIntoView(OrderDetailTestTags.ORDER_DETAIL_CONTAINER, customerNote)
        check(customerNote in composeUi.waitForTag(OrderDetailTestTags.CUSTOMER_NOTE).allText().joinToString("\n")) {
            "Expected customer note '$customerNote' in the customer section"
        }
        return this
    }

    fun assertPayments(order: OrderData): SingleOrderScreen {
        with(order) {
            if (productsTotalRaw.isNotBlank()) {
                assertPaymentRow(OrderDetailTestTags.PAYMENT_PRODUCTS_TOTAL, productsTotalAmount)
            }

            if (shippingRaw.isNotBlank()) {
                assertPaymentRow(OrderDetailTestTags.PAYMENT_SHIPPING_TOTAL, shippingAmount)
            }

            if (feeRaw.isNotBlank()) {
                assertPaymentRow(OrderDetailTestTags.PAYMENT_FEES_TOTAL, feeAmount)
            }

            if (taxesRaw.isNotBlank()) {
                assertPaymentRow(OrderDetailTestTags.PAYMENT_TAXES_TOTAL, taxesAmount)
            }
        }

        assertPaymentRow(OrderDetailTestTags.PAYMENT_TOTAL, order.total)
        return this
    }

    fun assertSingleOrderScreenWithProduct(order: OrderData): SingleOrderScreen {
        composeUi.waitForTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER)
        assertOrderId(order.id)

        composeUi.waitFor(
            selector = By.res(OrderDetailTestTags.PRODUCT_ITEM_NAME).text(order.productName),
            description = "product '${order.productName}'",
        )

        assertOrderStatus(order.status)
        assertCustomerName(order.customerName)
        assertPayments(order)
        assertCustomerNote(order.customerNote)
        return this
    }

    fun tapOnCollectPayment(): PaymentSelectionScreen {
        composeUi.scrollTextIntoView(
            OrderDetailTestTags.ORDER_DETAIL_CONTAINER,
            getTranslatedString(R.string.orderdetail_collect_payment_button),
        )
        composeUi.waitForTag(OrderDetailTestTags.PAYMENT_COLLECT_PAYMENT).click()
        return PaymentSelectionScreen()
    }

    // Each payment row is scrolled into view by its own tag before it is asserted, because the payment
    // section is taller than the screen and a single scroll to the total does not reveal every row.
    // Scrolling by text could match a product row with the same currency amount above the fold.
    private fun assertPaymentRow(rowTag: String, expectedText: String) {
        composeUi.scrollTagIntoView(OrderDetailTestTags.ORDER_DETAIL_CONTAINER, rowTag)
        composeUi.waitFor(
            selector = By.res(rowTag).text(expectedText),
            description = "payment row '$rowTag' with '$expectedText'",
        )
    }
}
