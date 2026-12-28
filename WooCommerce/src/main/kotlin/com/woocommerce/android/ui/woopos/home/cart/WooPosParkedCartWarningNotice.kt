package com.woocommerce.android.ui.woopos.home.cart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosIconButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartWarning

private const val BACKGROUND_ALPHA = 0.16f

@Composable
fun WooPosParkedCartWarningNotice(
    warning: WooPosParkedCartWarning,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WooPosCornerRadius.Medium.value))
            .background(WooPosTheme.colors.alert.copy(alpha = BACKGROUND_ALPHA))
            .padding(
                start = WooPosSpacing.Medium.value,
                top = WooPosSpacing.Small.value,
                bottom = WooPosSpacing.Small.value
            )
            .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_warning_filled_24dp),
            contentDescription = null,
            tint = WooPosTheme.colors.alert,
            modifier = Modifier.size(WooPosIconSize.Small.value),
        )
        Column(modifier = Modifier.weight(1f)) {
            WooPosText(
                text = stringResource(warning.message),
                style = WooPosTypography.BodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        WooPosIconButton(
            icon = ImageVector.vectorResource(R.drawable.ic_close_24dp),
            contentDescription = stringResource(R.string.dismiss),
            onClick = onDismiss,
        )
    }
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
        Column(verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value)) {
            WooPosParkedCartWarning.entries.forEach { warning ->
                WooPosParkedCartWarningNotice(warning = warning, onDismiss = {})
            }
        }
    }
}
