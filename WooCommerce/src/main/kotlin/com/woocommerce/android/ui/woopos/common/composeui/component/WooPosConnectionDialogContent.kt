package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing

@Composable
fun WooPosConnectionDialogContent(
    modifier: Modifier = Modifier,
    visual: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    hint: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    if (LocalWooPosModalStyle.current is WooPosPhoneModalStyle.FullScreen) {
        Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (visual != null) {
                    visual()
                    Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
                }
                content()
                hint()
            }
            actions()
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = WooPosModalActionsAtBottomArrangement,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (visual != null) {
                    visual()
                    Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
                }
                content()
                hint()
            }
            Column(modifier = Modifier.fillMaxWidth()) { actions() }
        }
    }
}
