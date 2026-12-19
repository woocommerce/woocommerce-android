package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.icons.Pen
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons

@Composable
internal fun OrderDetailCustomFieldsCard(
    onCustomFieldsClicked: () -> Unit,
    modifier: Modifier = Modifier,
    isStandalone: Boolean = false,
) {
    OrderDetailSectionCard(modifier = modifier.testTag(OrderDetailTestTags.CUSTOM_FIELDS_CARD)) {
        WooOutlinedButton(
            text = stringResource(R.string.orderdetail_custom_fields),
            onClick = onCustomFieldsClicked,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = WooTheme.padding.padding7,
                    end = WooTheme.padding.padding7,
                    top = if (isStandalone) WooTheme.spacing.space4 else WooTheme.spacing.space2,
                    bottom = WooTheme.spacing.space4,
                )
                .testTag(OrderDetailTestTags.CUSTOM_FIELDS_BUTTON),
            leadingIcon = {
                Icon(imageVector = WooIcons.Regular.Pen, contentDescription = null)
            },
        )
    }
}

@Composable
internal fun OrderDetailAiThankYouCard(
    onAiThankYouNoteClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(modifier = modifier.testTag(OrderDetailTestTags.AI_THANK_YOU_CARD)) {
        WooOutlinedButton(
            text = stringResource(R.string.orderdetail_ai_create_thank_you_note_button),
            onClick = onAiThankYouNoteClicked,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = WooTheme.padding.padding7,
                    end = WooTheme.padding.padding7,
                    top = 0.dp,
                    bottom = WooTheme.spacing.space4,
                )
                .testTag(OrderDetailTestTags.AI_THANK_YOU_BUTTON),
        )
    }
}

@Composable
internal fun OrderDetailTrashCard(
    onTrashClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier
            .padding(top = WooTheme.spacing.space3)
            .testTag(OrderDetailTestTags.TRASH_CARD),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onTrashClicked)
                .testTag(OrderDetailTestTags.TRASH_BUTTON),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.order_detail_move_to_trash),
                style = WooTheme.text.labelLarge.emphasized,
                color = WooTheme.colors.error,
                modifier = Modifier.padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3),
            )
        }
    }
}
