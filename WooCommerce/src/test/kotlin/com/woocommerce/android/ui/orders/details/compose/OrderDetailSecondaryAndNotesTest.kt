package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.LinkAnnotation
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailAttributionUiState
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineContentUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineEntryUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineGroupUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineUiState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OrderDetailSecondaryAndNotesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `given attribution details, when expanded and collapsed, then the detail rows show and hide`() {
        setSection {
            OrderDetailAttributionSection(
                state = OrderDetailAttributionUiState(
                    originLabel = "Google Organic Search",
                    sourceType = SOURCE_TYPE,
                    campaign = null,
                    source = null,
                    medium = null,
                    deviceType = null,
                    sessionPageViews = null,
                ),
            )
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_TOGGLE, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Expand)
        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_SOURCE_TYPE, useUnmergedTree = true)
            .assertTextEquals(SOURCE_TYPE)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.ATTRIBUTION_TOGGLE, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Collapse)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.ATTRIBUTION_SOURCE_TYPE, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun `given a note with an HTML link, when rendered, then the markup becomes text with a working link`() {
        setSection { OrderDetailTimelineSection(state = noteWithLink(LINK_URL), onAddOrderNoteClicked = {}) }

        val text = composeTestRule.onNode(
            hasText(LINK_TEXT, substring = true) and hasAnyAncestor(hasTestTag(OrderDetailTestTags.ORDER_NOTES_LIST)),
            useUnmergedTree = true,
        ).fetchSemanticsNode().config[SemanticsProperties.Text].single()

        assertThat(text.text.trim()).isEqualTo("$NOTE_BODY $LINK_TEXT")
        assertThat(text.getLinkAnnotations(0, text.length).map { (it.item as LinkAnnotation.Url).url })
            .containsExactly(LINK_URL)
    }

    @Test
    fun `given a note linking to an app or a file, when rendered, then the link is plain text`() {
        val links = listOf("woocommerce://magic-login?token=1", "file:///sdcard/file.txt")
        setSection {
            links.forEach {
                OrderDetailTimelineSection(
                    state = noteWithLink(it),
                    onAddOrderNoteClicked = {},
                )
            }
        }

        val texts = composeTestRule.onAllNodes(hasText(LINK_TEXT, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single() }

        assertThat(texts).hasSize(links.size)
        assertThat(texts).allMatch { it.getLinkAnnotations(0, it.length).isEmpty() }
    }

    private fun setSection(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    content()
                }
            }
        }
    }

    private fun noteWithLink(url: String) = OrderDetailTimelineUiState(
        groups = listOf(
            OrderDetailTimelineGroupUi(
                dateHeader = "Dec 18, 2026",
                entries = listOf(
                    OrderDetailTimelineEntryUi(
                        content = OrderDetailTimelineContentUi.Note(
                            type = OrderDetailNoteType.Customer,
                            html = "<p>$NOTE_BODY <a href=\"$url\">$LINK_TEXT</a></p>",
                        ),
                        caption = "10:42 AM",
                    ),
                ),
            ),
        ),
    )

    private companion object {
        const val SOURCE_TYPE = "Organic"
        const val NOTE_BODY = "Please gift wrap the order"
        const val LINK_TEXT = "shipping guide"
        const val LINK_URL = "https://example.com"
    }
}
