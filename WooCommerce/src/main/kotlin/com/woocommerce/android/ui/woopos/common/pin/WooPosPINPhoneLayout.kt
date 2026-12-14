package com.woocommerce.android.ui.woopos.common.pin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing

internal val PIN_PHONE_COMPACT_BODY_HEIGHT = 380.dp

@Composable
internal fun WooPosPINPhoneLayout(
    header: @Composable () -> Unit,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (maxHeight < PIN_PHONE_COMPACT_BODY_HEIGHT) {
            // A short window has no height to spare for the header, so a wide one puts it beside the keypad.
            if (maxWidth >= maxHeight * 2) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { header() }
                    BoxWithConstraints(
                        modifier = Modifier.weight(2f).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                        content = content,
                    )
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.heightIn(max = WooPosIconSize.XLarge.value).verticalScroll(rememberScrollState())) {
                        header()
                    }
                    BoxWithConstraints(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = WooPosIconSize.XLarge.value),
                        contentAlignment = Alignment.Center,
                        content = content,
                    )
                }
            }
            return@BoxWithConstraints
        }
        Column(
            Modifier.fillMaxSize().padding(
                horizontal = WooPosSpacing.XLarge.value,
                vertical = WooPosSpacing.Medium.value,
            ),
        ) {
            header()
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}
