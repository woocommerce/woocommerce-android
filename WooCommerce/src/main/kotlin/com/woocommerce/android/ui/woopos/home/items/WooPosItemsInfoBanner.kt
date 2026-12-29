package com.woocommerce.android.ui.woopos.home.items

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosNotice
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme

@Composable
fun WooPosItemsInfoBanner(
    visible: Boolean,
    title: String,
    message: String,
    dismissContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 180)) +
            scaleIn(animationSpec = tween(durationMillis = 180))
    ) {
        WooPosNotice(
            title = title,
            message = message,
            icon = ImageVector.vectorResource(R.drawable.ic_woo_pos_info_banner),
            onDismiss = onDismiss,
            dismissContentDescription = dismissContentDescription,
            modifier = modifier.padding(horizontal = WooPosSpacing.Medium.value),
        )
    }
}

@Composable
@WooPosPreview
fun WooPosItemsInfoBannerPreview() {
    WooPosTheme {
        WooPosItemsInfoBanner(
            visible = true,
            title = "Heads up",
            message = "This is an informational banner shown at the top of the items list.",
            dismissContentDescription = "Dismiss",
            onDismiss = {}
        )
    }
}
