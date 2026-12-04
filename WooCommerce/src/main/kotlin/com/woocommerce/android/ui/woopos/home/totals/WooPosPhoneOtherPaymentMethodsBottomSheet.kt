package com.woocommerce.android.ui.woopos.home.totals

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBottomSheet
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.home.totals.WooPosOtherPaymentMethodRow.Availability

@Composable
internal fun WooPosPhoneOtherPaymentMethodsBottomSheet(
    isVisible: Boolean,
    rows: List<WooPosOtherPaymentMethodRow>,
    onMethodClicked: (WooPosPaymentMethod) -> Unit,
    onDismissRequest: () -> Unit,
) {
    WooPosBottomSheet(
        isVisible = isVisible,
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = WooPosSpacing.Large.value)
                .padding(bottom = WooPosSpacing.Medium.value),
        ) {
            WooPosText(
                modifier = Modifier
                    .padding(bottom = WooPosSpacing.Medium.value)
                    .semantics { heading() },
                text = stringResource(R.string.woopos_payment_method_other_methods_label),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { row ->
                    PaymentMethodRow(row = row, onClick = { onMethodClicked(row.method) })
                }
            }
        }
    }
}

@Composable
private fun PaymentMethodRow(
    row: WooPosOtherPaymentMethodRow,
    onClick: () -> Unit,
) {
    val isEnabled = row.availability == Availability.Enabled
    val disabledColor = WooPosTheme.colors.onSurfaceVariantLowest
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .padding(vertical = WooPosSpacing.Medium.value)
            .testTag(row.method.testTag()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
    ) {
        Box(modifier = Modifier.width(ICON_COLUMN_WIDTH), contentAlignment = Alignment.Center) {
            Icon(
                modifier = Modifier.size(WooPosIconSize.Small.value),
                painter = painterResource(row.method.iconRes()),
                contentDescription = null,
                tint = if (isEnabled) MaterialTheme.colorScheme.primary else disabledColor,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value)) {
            WooPosText(
                text = stringResource(row.method.labelRes()),
                style = WooPosTypography.BodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (isEnabled) MaterialTheme.colorScheme.onSurface else disabledColor,
            )
            WooPosText(
                text = stringResource(row.subtitleRes()),
                style = WooPosTypography.BodySmall,
                color = if (isEnabled) WooPosTheme.colors.onSurfaceVariantHighest else disabledColor,
            )
        }
    }
}

private val ICON_COLUMN_WIDTH = 28.dp

@DrawableRes
private fun WooPosPaymentMethod.iconRes(): Int = when (this) {
    WooPosPaymentMethod.TAP_TO_PAY -> R.drawable.ic_baseline_contactless
    WooPosPaymentMethod.CARD_READER -> R.drawable.ic_gridicons_credit_card
    WooPosPaymentMethod.SCAN_TO_PAY -> R.drawable.woopos_ic_qr_code
    WooPosPaymentMethod.MARK_ORDER_AS_PAID -> R.drawable.ic_check_circle_24dp
}

@StringRes
private fun WooPosOtherPaymentMethodRow.subtitleRes(): Int = when (method) {
    WooPosPaymentMethod.TAP_TO_PAY -> when (availability) {
        Availability.Enabled -> R.string.woopos_phone_other_payment_methods_tap_to_pay_subtitle
        Availability.AlreadySelected -> R.string.woopos_phone_other_payment_methods_tap_to_pay_selected_subtitle
    }
    WooPosPaymentMethod.CARD_READER -> when (availability) {
        Availability.Enabled -> R.string.woopos_phone_other_payment_methods_card_reader_subtitle
        Availability.AlreadySelected -> R.string.woopos_phone_other_payment_methods_card_reader_selected_subtitle
    }
    WooPosPaymentMethod.SCAN_TO_PAY -> R.string.woopos_phone_other_payment_methods_scan_to_pay_subtitle
    WooPosPaymentMethod.MARK_ORDER_AS_PAID -> R.string.woopos_phone_other_payment_methods_mark_as_paid_subtitle
}

@Composable
@WooPosPreview
fun WooPosPhoneOtherPaymentMethodsBottomSheetPreview() {
    WooPosTheme {
        WooPosPhoneOtherPaymentMethodsBottomSheet(
            isVisible = true,
            rows = listOf(
                WooPosOtherPaymentMethodRow(WooPosPaymentMethod.TAP_TO_PAY, Availability.AlreadySelected),
                WooPosOtherPaymentMethodRow(WooPosPaymentMethod.CARD_READER, Availability.Enabled),
                WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
                WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
            ),
            onMethodClicked = {},
            onDismissRequest = {},
        )
    }
}
