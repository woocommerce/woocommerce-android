package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme

@Composable
fun WooPosSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = WooPosTheme.colors.outline,
            uncheckedBorderColor = WooPosTheme.colors.outline,
        ),
    )
}

@WooPosPreview
@Composable
fun WooPosSwitchPreview() {
    WooPosTheme {
        WooPosCard(modifier = Modifier.padding(WooPosSpacing.Medium.value)) {
            Column(
                modifier = Modifier.padding(WooPosSpacing.Medium.value),
                verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
            ) {
                listOf(true, false).forEach { enabled ->
                    Row(horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value)) {
                        WooPosSwitch(checked = true, enabled = enabled)
                        WooPosSwitch(checked = false, enabled = enabled)
                    }
                }
            }
        }
    }
}
