package com.woocommerce.android.ui.woopos.home.cart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosNotice
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosNoticeStyle
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartWarning

@Composable
fun WooPosParkedCartWarningNotice(
    warning: WooPosParkedCartWarning,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WooPosNotice(
        title = stringResource(warning.message),
        icon = ImageVector.vectorResource(R.drawable.ic_woo_pos_warning_banner),
        style = WooPosNoticeStyle.ALERT_LOWEST,
        onDismiss = onDismiss,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private val WooPosParkedCartWarning.message: Int
    get() = when (this) {
        WooPosParkedCartWarning.SAVE_FAILED -> R.string.woopos_parked_carts_warning_save_failed
        WooPosParkedCartWarning.ALREADY_RESUMED -> R.string.woopos_parked_carts_warning_already_resumed
        WooPosParkedCartWarning.NOT_REMOVED -> R.string.woopos_parked_carts_warning_not_removed
    }

@WooPosPreview
@Composable
fun WooPosParkedCartWarningNoticePreview() {
    WooPosTheme {
        Column(
            modifier = Modifier.padding(WooPosSpacing.Medium.value),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        ) {
            WooPosParkedCartWarning.entries.forEach { warning ->
                WooPosParkedCartWarningNotice(warning = warning, onDismiss = {})
            }
        }
    }
}
