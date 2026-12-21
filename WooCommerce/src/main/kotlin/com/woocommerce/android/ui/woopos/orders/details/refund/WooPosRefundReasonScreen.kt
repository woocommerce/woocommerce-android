package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosInputField
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeaderRow
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent

@Composable
@Suppress("UnusedParameter")
fun WooPosRefundReasonScreen(
    orderId: Long,
    initialReason: String,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    var refundReason by remember { mutableStateOf(initialReason) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val onBackClicked = { onNavigationEvent(WooPosNavigationEvent.GoBack) }
    BackHandler { onBackClicked() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        WooPosModalHeaderRow(
            header = WooPosModalHeader.Back(
                back = WooPosModalHeader.Action(onClick = onBackClicked),
                title = stringResource(R.string.woopos_orders_refund_reason),
            ),
            modifier = Modifier
                .statusBarsPadding()
                .padding(WooPosSpacing.Small.value),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(1f))

            WooPosInputField(
                value = refundReason,
                onValueChange = { refundReason = it },
                label = stringResource(R.string.woopos_orders_refund_reason_placeholder),
                contentAlignment = Alignment.Center,
                textStyle = WooPosTypography.BodyLarge,
                textColor = MaterialTheme.colorScheme.onSurface,
                labelMaxLines = 2,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .padding(horizontal = WooPosSpacing.Medium.value)
            )

            Spacer(modifier = Modifier.weight(1f))

            WooPosButton(
                text = stringResource(
                    if (refundReason.isBlank()) {
                        R.string.woopos_orders_refund_reason_add
                    } else {
                        R.string.woopos_orders_refund_reason_save
                    }
                ),
                onClick = {
                    onNavigationEvent(
                        WooPosNavigationEvent.GoBackWithResult(
                            key = REFUND_REASON_RESULT_KEY,
                            value = refundReason
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(WooPosSpacing.Medium.value)
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
        }
    }
}
