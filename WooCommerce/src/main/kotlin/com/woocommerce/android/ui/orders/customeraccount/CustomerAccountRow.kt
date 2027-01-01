package com.woocommerce.android.ui.orders.customeraccount

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.WCTextButton
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground

/**
 * @param accountDescription the account the order belongs to, or null when it's a guest order.
 * @param onChangeClicked null when the account can't be changed from the screen.
 */
@Composable
fun CustomerAccountRow(
    accountDescription: String?,
    onRemoveClicked: () -> Unit,
    modifier: Modifier = Modifier,
    onChangeClicked: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .semantics(mergeDescendants = true) {}
        ) {
            Text(
                text = stringResource(R.string.order_customer_account),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = accountDescription ?: stringResource(R.string.orderdetail_customer_name_default),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        onChangeClicked?.let {
            CustomerAccountButton(
                text = stringResource(R.string.order_customer_account_change),
                accessibilityLabel = stringResource(R.string.order_customer_account_change_content_description),
                onClick = it,
            )
        }
        if (accountDescription != null) {
            CustomerAccountButton(
                text = stringResource(R.string.remove),
                accessibilityLabel = stringResource(R.string.order_customer_account_remove_content_description),
                onClick = onRemoveClicked,
            )
        }
    }
}

@Composable
private fun CustomerAccountButton(
    text: String,
    accessibilityLabel: String,
    onClick: () -> Unit,
) {
    WCTextButton(
        onClick = onClick,
        text = text,
        allCaps = false,
        modifier = Modifier.semantics { contentDescription = accessibilityLabel }
    )
}

@LightDarkThemePreviews
@Composable
private fun CustomerAccountRowPreview() {
    LegacyWooThemeWithBackground {
        Column {
            CustomerAccountRow(
                accountDescription = "George Costanza\ngeorge@example.com",
                onChangeClicked = {},
                onRemoveClicked = {},
            )
            CustomerAccountRow(
                accountDescription = "Customer #25",
                onRemoveClicked = {},
            )
            CustomerAccountRow(
                accountDescription = null,
                onChangeClicked = {},
                onRemoveClicked = {},
            )
        }
    }
}
