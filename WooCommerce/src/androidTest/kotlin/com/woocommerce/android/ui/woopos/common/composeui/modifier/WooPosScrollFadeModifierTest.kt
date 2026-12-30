package com.woocommerce.android.ui.woopos.common.composeui.modifier

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosScrollFadeModifierTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun onlyTheEdgeWithMoreContentFades() {
        // GIVEN
        val scrollState = ScrollState(initial = 0)
        composeTestRule.setContent {
            Box(Modifier.testTag(TAG).size(WooPosComponentSize.Medium.value).background(Color.White)) {
                Box(Modifier.verticalScrollFade(scrollState, fadeHeight = 40.dp).verticalScroll(scrollState)) {
                    Box(Modifier.fillMaxWidth().height(WooPosComponentSize.XXLarge.value).background(Color.Black))
                }
            }
        }

        // THEN
        assertThat(edgeBrightness()).satisfies({ (top, bottom) ->
            assertThat(top).isLessThan(0.1f)
            assertThat(bottom).isGreaterThan(0.9f)
        })

        // WHEN
        composeTestRule.runOnIdle { runBlocking { scrollState.scrollTo(scrollState.maxValue) } }

        // THEN
        assertThat(edgeBrightness()).satisfies({ (top, bottom) ->
            assertThat(top).isGreaterThan(0.9f)
            assertThat(bottom).isLessThan(0.1f)
        })
    }

    private fun edgeBrightness(): Pair<Float, Float> {
        val pixels = composeTestRule.onNodeWithTag(TAG).captureToImage().toPixelMap()
        val x = pixels.width / 2
        return pixels[x, 1].red to pixels[x, pixels.height - 2].red
    }

    private companion object {
        const val TAG = "container"
    }
}
