package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailAttributionUiState
import com.woocommerce.android.ui.orders.details.OrderDetailCustomAmountUi
import com.woocommerce.android.ui.orders.details.OrderDetailGiftCardUi
import com.woocommerce.android.ui.orders.details.OrderDetailNoteGroupUi
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailNoteUi
import com.woocommerce.android.ui.orders.details.OrderDetailNotesUiState
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailSubscriptionUi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailSecondaryAndNotesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private var addNoteClicks = 0
    private var customFieldsClicks = 0
    private var aiThankYouClicks = 0
    private var trashClicks = 0

    @Test
    fun givenNoCustomAmounts_whenRendered_thenCardHidden() {
        setSecondary { OrderDetailCustomAmountsSection(items = emptyList()) }

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.CUSTOM_AMOUNTS_CARD, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenCustomAmounts_whenRendered_thenNameAndTotalShown() {
        setSecondary {
            OrderDetailCustomAmountsSection(
                items = listOf(OrderDetailCustomAmountUi(id = 1L, name = GIFT_WRAP, formattedTotal = TOTAL)),
            )
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.customAmountRow(1L), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(GIFT_WRAP, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText(TOTAL, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun givenShippingLines_whenRendered_thenMethodNameAndTotalShown() {
        setSecondary {
            OrderDetailShippingLinesSection(
                items = listOf(
                    OrderDetailShippingLineUi(
                        id = 2L,
                        name = EXPRESS,
                        methodName = FLAT_RATE,
                        formattedTotal = TOTAL,
                    ),
                ),
            )
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.shippingLineRow(2L), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(FLAT_RATE, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNode(
            hasText(TOTAL) and hasAnyAncestor(hasTestTag(OrderDetailTestTags.shippingLineRow(2L))),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun givenSubscription_whenRendered_thenStatusBadgeAndDatesShown() {
        setSecondary {
            OrderDetailSubscriptionsSection(
                items = listOf(
                    OrderDetailSubscriptionUi(
                        id = 3L,
                        title = SUBSCRIPTION_TITLE,
                        status = Subscription.Status.Active,
                        formattedStartDate = START_DATE,
                        formattedEndDate = END_DATE,
                        formattedTotalWithPeriod = TOTAL,
                    ),
                ),
            )
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.subscriptionRow(3L), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.subscription_status_active), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(DATE_RANGE, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun givenGiftCards_whenRendered_thenCodeAndUsedAmountShown() {
        setSecondary {
            OrderDetailGiftCardsSection(
                items = listOf(OrderDetailGiftCardUi(code = GIFT_CODE, formattedUsedAmount = TOTAL)),
            )
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.giftCardRow(GIFT_CODE), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNode(
            hasText(GIFT_CODE) and hasAnyAncestor(hasTestTag(OrderDetailTestTags.giftCardRow(GIFT_CODE))),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasText(TOTAL) and hasAnyAncestor(hasTestTag(OrderDetailTestTags.giftCardRow(GIFT_CODE))),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun givenAttributionWithoutDetails_whenRendered_thenOriginShownAndToggleHidden() {
        setSecondary {
            OrderDetailAttributionSection(
                state = OrderDetailAttributionUiState(
                    originLabel = ORIGIN,
                    sourceType = null,
                    campaign = null,
                    source = null,
                    medium = null,
                    deviceType = null,
                    sessionPageViews = null,
                ),
            )
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_ORIGIN, useUnmergedTree = true)
            .assertTextEquals(ORIGIN)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ATTRIBUTION_TOGGLE, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenAttributionWithDetails_whenToggled_thenAllDetailRowsExpandAndCollapse() {
        setSecondary { OrderDetailAttributionSection(state = attributionWithDetails()) }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_TOGGLE, useUnmergedTree = true)
            .performScrollTo()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performClick()

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_SOURCE_TYPE, useUnmergedTree = true)
            .assertTextEquals(SOURCE_TYPE)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_CAMPAIGN, useUnmergedTree = true)
            .assertTextEquals(CAMPAIGN)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_SOURCE, useUnmergedTree = true)
            .assertTextEquals(SOURCE)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_MEDIUM, useUnmergedTree = true)
            .assertTextEquals(MEDIUM)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_DEVICE_TYPE, useUnmergedTree = true)
            .assertTextEquals(DEVICE_TYPE)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_PAGE_VIEWS, useUnmergedTree = true)
            .assertTextEquals(PAGE_VIEWS)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_TOGGLE, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .performScrollTo()
            .performClick()

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ATTRIBUTION_SOURCE_TYPE, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenOrderNotesAddRow_whenClicked_thenAddNoteCallbackInvoked() {
        setSecondary { OrderDetailNotesSection(state = notesState(), onAddOrderNoteClicked = { addNoteClicks++ }) }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ORDER_NOTES_ADD, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(addNoteClicks).isEqualTo(1)
    }

    @Test
    fun givenOrderNotes_whenRendered_thenNoteBodyIsChildOfNotesListContainer() {
        setSecondary { OrderDetailNotesSection(state = notesState(), onAddOrderNoteClicked = {}) }

        composeTestRule.onNode(
            hasText(NOTE_BODY, substring = true) and hasAnyAncestor(hasTestTag(OrderDetailTestTags.ORDER_NOTES_LIST)),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun givenOrderNoteWithHtmlLink_whenRendered_thenLinkTextShownInNote() {
        setSecondary { OrderDetailNotesSection(state = notesState(), onAddOrderNoteClicked = {}) }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.orderNoteRow(NOTE_ID), useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNode(
            hasText(LINK_TEXT, substring = true) and
                hasAnyAncestor(hasTestTag(OrderDetailTestTags.orderNoteRow(NOTE_ID))),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun givenCustomFieldsCard_whenClicked_thenCustomFieldsCallbackInvoked() {
        setSecondary { OrderDetailCustomFieldsCard(onCustomFieldsClicked = { customFieldsClicks++ }) }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.CUSTOM_FIELDS_BUTTON, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(customFieldsClicks).isEqualTo(1)
    }

    @Test
    fun givenAiThankYouCard_whenClicked_thenAiCallbackInvoked() {
        setSecondary { OrderDetailAiThankYouCard(onAiThankYouNoteClicked = { aiThankYouClicks++ }) }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.AI_THANK_YOU_BUTTON, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(aiThankYouClicks).isEqualTo(1)
    }

    @Test
    fun givenTrashCard_whenClicked_thenTrashCallbackInvoked() {
        setSecondary { OrderDetailTrashCard(onTrashClicked = { trashClicks++ }) }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.TRASH_BUTTON, useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertThat(trashClicks).isEqualTo(1)
    }

    private fun setSecondary(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    content()
                }
            }
        }
    }

    private fun attributionWithDetails() = OrderDetailAttributionUiState(
        originLabel = ORIGIN,
        sourceType = SOURCE_TYPE,
        campaign = CAMPAIGN,
        source = SOURCE,
        medium = MEDIUM,
        deviceType = DEVICE_TYPE,
        sessionPageViews = PAGE_VIEWS,
    )

    private fun notesState() = OrderDetailNotesUiState(
        groups = listOf(
            OrderDetailNoteGroupUi(
                dateHeader = DATE_HEADER,
                notes = listOf(
                    OrderDetailNoteUi(
                        id = NOTE_ID,
                        header = NOTE_HEADER,
                        noteHtml = "<p>$NOTE_BODY <a href=\"https://example.com\">$LINK_TEXT</a></p>",
                        type = OrderDetailNoteType.Customer,
                    ),
                ),
            ),
        ),
    )

    private companion object {
        const val GIFT_WRAP = "Gift wrapping"
        const val EXPRESS = "Express shipping"
        const val FLAT_RATE = "Flat rate"
        const val TOTAL = "US$12.00"
        const val SUBSCRIPTION_TITLE = "Subscription #3"
        const val START_DATE = "Jan 3, 2026"
        const val END_DATE = "\u00A0- Jan 3, 2027"
        const val DATE_RANGE = "Jan 3, 2026\u00A0- Jan 3, 2027"
        const val GIFT_CODE = "GIFT-2026"
        const val ORIGIN = "Google Organic Search"
        const val SOURCE_TYPE = "Organic"
        const val CAMPAIGN = "Holiday"
        const val SOURCE = "google"
        const val MEDIUM = "organic"
        const val DEVICE_TYPE = "Mobile"
        const val PAGE_VIEWS = "4"
        const val DATE_HEADER = "Dec 18, 2026"
        const val NOTE_HEADER = "Customer note · 10:42 AM"
        const val NOTE_BODY = "Please gift wrap the order"
        const val LINK_TEXT = "shipping guide"
        const val NOTE_ID = 1L
    }
}
