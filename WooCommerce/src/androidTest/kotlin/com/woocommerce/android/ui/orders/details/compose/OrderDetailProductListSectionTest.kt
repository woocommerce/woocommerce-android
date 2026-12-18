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
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductsUiState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailProductListSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val clickedProducts = mutableListOf<Long>()
    private val addonsClicks = mutableListOf<Long>()
    private var markCompleteClicks = 0
    private var createLabelClicks = 0
    private var noticeClicks = 0
    private var menuCreateLabelClicks = 0

    @Test
    fun givenSectionRendered_whenTitleChecked_thenTitleIsDisplayed() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_LIST_TITLE).assertTextEquals(SECTION_TITLE)
    }

    @Test
    fun givenSimpleRow_whenRowClicked_thenProductCallbackReceivesItem() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.productClickable(SIMPLE_ID), useUnmergedTree = true)
            .performClick()

        assertThat(clickedProducts).containsExactly(SIMPLE_ID)
    }

    @Test
    fun givenSimpleRowWithAddons_whenAddonsClicked_thenAddonsCallbackReceivesItemId() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_ITEM_ADDONS, useUnmergedTree = true)
            .performClick()

        assertThat(addonsClicks).containsExactly(SIMPLE_ID)
    }

    @Test
    fun givenSimpleRow_whenRendered_thenAttributesAndSkuShown() {
        setProductList(state = productsState())

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PRODUCT_ITEM_ATTRIBUTES, useUnmergedTree = true)
            .onFirst()
            .assertTextEquals(ATTRIBUTES)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PRODUCT_ITEM_SKU, useUnmergedTree = true)
            .onFirst()
            .assertTextEquals(SKU)
    }

    @Test
    fun givenGroupedProduct_whenRendered_thenChildrenExpandedByDefault() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.productGroupChildren(GROUP_PARENT_ID), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.productChildRow(CHILD_ID), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_TOTAL, useUnmergedTree = true)
            .assertTextEquals(GROUP_TOTAL)
    }

    @Test
    fun givenExpandedGroup_whenToggled_thenCollapseActionOfferedThenChildrenHidden() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .performClick()

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.productChildRow(CHILD_ID), useUnmergedTree = true)
            .assertCountEquals(0)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
    }

    @Test
    fun givenCollapsedGroup_whenExpandActionPerformed_thenChildrenShownAgain() {
        setProductList(state = productsState())
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .performClick()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Expand)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.productChildRow(CHILD_ID), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    @Test
    fun givenGroupedParent_whenParentClicked_thenParentCallbackReceivesParentWithoutCollapsing() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.productClickable(GROUP_PARENT_ID), useUnmergedTree = true)
            .performClick()

        assertThat(clickedProducts).containsExactly(GROUP_PARENT_ID)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.productChildRow(CHILD_ID), useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun givenChildRow_whenClicked_thenProductCallbackReceivesChild() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.productChildRow(CHILD_ID), useUnmergedTree = true)
            .performClick()

        assertThat(clickedProducts).containsExactly(CHILD_ID)
    }

    @Test
    fun givenZeroTotalChild_whenRendered_thenChildTotalShown() {
        setProductList(state = productsState())

        composeTestRule.onNode(
            hasTestTag(OrderDetailTestTags.PRODUCT_ITEM_TOTAL) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.productChildRow(CHILD_ID))),
            useUnmergedTree = true,
        ).assertTextEquals(ZERO_TOTAL)
    }

    @Test
    fun givenProductMenuVisible_whenCreateLabelSelected_thenMenuCallbackInvoked() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_LIST_MENU).performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_LIST_MENU_CREATE_LABEL)
            .assertTextEquals(context.getString(R.string.orderdetail_products_recreate_shipping_label_menu))
            .performClick()

        assertThat(menuCreateLabelClicks).isEqualTo(1)
    }

    @Test
    fun givenFooterActions_whenClicked_thenMatchingCallbacksInvoked() {
        setProductList(state = productsState())

        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_LIST_CREATE_SHIPPING_LABEL)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_LIST_MARK_ORDER_COMPLETE)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag(OrderDetailTestTags.PRODUCT_LIST_SHIPPING_LABELS_NOTICE, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(createLabelClicks).isEqualTo(1)
        assertThat(markCompleteClicks).isEqualTo(1)
        assertThat(noticeClicks).isEqualTo(1)
    }

    @Test
    fun givenFooterActionsHidden_whenRendered_thenShippingButtonsNotShown() {
        setProductList(state = productsState(isCreateShippingLabelVisible = false, isMarkOrderCompleteVisible = false))

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PRODUCT_LIST_CREATE_SHIPPING_LABEL)
            .assertCountEquals(0)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PRODUCT_LIST_MARK_ORDER_COMPLETE)
            .assertCountEquals(0)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.PRODUCT_LIST_SHIPPING_LABELS_NOTICE)
            .assertCountEquals(0)
    }

    private fun setProductList(state: OrderDetailProductsUiState) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OrderDetailProductListSection(
                        state = state,
                        callbacks = OrderDetailProductListCallbacks(
                            onProductClicked = { clickedProducts.add(it.itemId) },
                            onViewAddonsClicked = { addonsClicks.add(it) },
                            onMarkOrderCompleteClicked = { markCompleteClicks++ },
                            onCreateShippingLabelClicked = { createLabelClicks++ },
                            onShippingLabelNoticeClicked = { noticeClicks++ },
                            onProductMenuCreateShippingLabelClicked = { menuCreateLabelClicks++ },
                        ),
                    )
                }
            }
        }
    }

    private fun productsState(
        isCreateShippingLabelVisible: Boolean = true,
        isMarkOrderCompleteVisible: Boolean = true,
    ) = OrderDetailProductsUiState(
        sectionTitle = SECTION_TITLE,
        items = listOf(
            OrderDetailProductRowUi.Simple(product(itemId = SIMPLE_ID, hasAddons = true)),
            OrderDetailProductRowUi.Grouped(
                parent = product(itemId = GROUP_PARENT_ID, name = "Bundle"),
                children = listOf(
                    product(itemId = CHILD_ID, name = "Bundle item", total = ZERO_TOTAL, isZeroTotal = true),
                ),
                formattedGroupTotal = GROUP_TOTAL,
            ),
        ),
        isMarkOrderCompleteVisible = isMarkOrderCompleteVisible,
        isCreateShippingLabelVisible = isCreateShippingLabelVisible,
        isProductMenuVisible = true,
    )

    private fun product(
        itemId: Long,
        name: String = "Blue Hoodie",
        total: String = "US$90.00",
        hasAddons: Boolean = false,
        isZeroTotal: Boolean = false,
    ) = OrderDetailProductItemUi(
        itemId = itemId,
        productId = itemId,
        variationId = 0L,
        isVariation = false,
        name = name,
        formattedTotal = total,
        quantityAndPriceText = "2 × US$45.00",
        skuText = SKU,
        attributesText = ATTRIBUTES,
        hasAddons = hasAddons,
        isZeroTotal = isZeroTotal,
        imageUrl = null,
    )

    private companion object {
        const val SECTION_TITLE = "Products"
        const val ATTRIBUTES = "Size: M"
        const val SKU = "SKU-1"
        const val ZERO_TOTAL = "US$0.00"
        const val SIMPLE_ID = 1L
        const val GROUP_PARENT_ID = 2L
        const val CHILD_ID = 3L
        const val GROUP_TOTAL = "US$180.00"
    }
}
