package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OrderDetailProductListSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `given a grouped product, when collapsed and expanded again, then its children hide and reappear`() {
        setGroupedProduct()
        val childRow = OrderDetailTestTags.productChildRow(CHILD_ID)
        composeTestRule.onNodeWithTag(childRow, useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Collapse)
        composeTestRule.onAllNodesWithTag(childRow, useUnmergedTree = true).assertCountEquals(0)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Expand)
        composeTestRule.onNodeWithTag(childRow, useUnmergedTree = true).assertIsDisplayed()
    }

    private fun setGroupedProduct() {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailProductListSection(
                        state = OrderDetailProductsUiState(
                            sectionTitle = "Products",
                            items = listOf(
                                OrderDetailProductRowUi.Grouped(
                                    parent = product(itemId = 1L),
                                    children = listOf(product(itemId = CHILD_ID)),
                                    formattedGroupTotal = "US$180.00",
                                ),
                            ),
                            isMarkOrderCompleteVisible = false,
                            isCreateShippingLabelVisible = false,
                            isProductMenuVisible = false,
                        ),
                        callbacks = OrderDetailProductListCallbacks(
                            onProductClicked = {},
                            onViewAddonsClicked = {},
                            onMarkOrderCompleteClicked = {},
                            onCreateShippingLabelClicked = {},
                            onShippingLabelNoticeClicked = {},
                            onProductMenuCreateShippingLabelClicked = {},
                        ),
                    )
                }
            }
        }
    }

    private fun product(itemId: Long) = OrderDetailProductItemUi(
        itemId = itemId,
        productId = itemId,
        variationId = 0L,
        isVariation = false,
        name = "Blue Hoodie",
        formattedTotal = "US$90.00",
        quantityAndPriceText = "2 × US$45.00",
        skuText = null,
        attributesText = "",
        hasAddons = false,
        isZeroTotal = false,
        imageUrl = null,
    )

    private companion object {
        const val CHILD_ID = 2L
    }
}
