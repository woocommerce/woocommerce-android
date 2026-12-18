package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme

data class WooPosDialogAction(
    val text: String,
    val onClick: () -> Unit,
    val contentDescription: String? = null,
)

@Composable
fun WooPosDialogActions(
    modifier: Modifier = Modifier,
    primaryAction: WooPosDialogAction,
    secondaryAction: WooPosDialogAction? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
    ) {
        WooPosButton(
            modifier = Modifier.fillMaxWidth(),
            text = primaryAction.text,
            contentDescription = primaryAction.contentDescription,
            onClick = primaryAction.onClick,
        )
        secondaryAction?.let { action ->
            WooPosOutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                text = action.text,
                contentDescription = action.contentDescription,
                onClick = action.onClick,
            )
        }
    }
}

@WooPosPreview
@Composable
fun WooPosDialogActionsPreview() {
    WooPosTheme {
        WooPosDialogActions(
            primaryAction = WooPosDialogAction(text = "Try again", onClick = {}),
            secondaryAction = WooPosDialogAction(text = "Cancel", onClick = {}),
        )
    }
}
