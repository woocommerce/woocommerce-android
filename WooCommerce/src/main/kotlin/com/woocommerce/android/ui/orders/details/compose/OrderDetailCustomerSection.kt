package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButtonEmphasis
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.Envelope
import com.woocommerce.android.ui.compose.designsystem.icons.Pen
import com.woocommerce.android.ui.compose.designsystem.icons.Plus
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutField
import com.woocommerce.android.ui.orders.details.OrderDetailCustomerUiState
import com.woocommerce.android.ui.orders.details.views.CheckoutFieldTemplatePart
import com.woocommerce.android.ui.orders.details.views.CheckoutFieldTemplateSlot
import com.woocommerce.android.ui.orders.details.views.checkoutFieldTemplateSlots
import com.woocommerce.android.util.PhoneContactOption
import com.woocommerce.android.util.stringRes

@Composable
internal fun OrderDetailCustomerSection(
    state: OrderDetailCustomerUiState,
    isViewCustomerOrdersVisible: Boolean,
    availablePhoneContactOptions: List<PhoneContactOption>,
    callbacks: OrderDetailCustomerCallbacks,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.CUSTOMER_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.orderdetail_customer_header),
                titleTag = OrderDetailTestTags.CUSTOMER_TITLE,
            )
        },
    ) {
        OrderDetailCustomerNoteBlock(
            note = state.formattedCustomerNote,
            onEditClicked = callbacks.onEditCustomerNoteClicked,
        )
        if (!state.isVirtualOrder) {
            OrderDetailCustomerShippingBlock(
                state = state,
                onEditShippingAddressClicked = callbacks.onEditShippingAddressClicked,
            )
        }
        OrderDetailCustomerBillingBlock(
            state = state,
            availablePhoneContactOptions = availablePhoneContactOptions,
            callbacks = callbacks,
        )
        if (state.hasCustomerId && isViewCustomerOrdersVisible) {
            WooOutlinedButton(
                text = stringResource(R.string.orderdetail_view_customer_orders),
                onClick = callbacks.onViewCustomerOrdersClicked,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
                    .testTag(OrderDetailTestTags.CUSTOMER_VIEW_ORDERS),
            )
        }
    }
}

@Composable
private fun OrderDetailCustomerNoteBlock(
    note: String?,
    onEditClicked: () -> Unit,
) {
    if (note != null) {
        OrderDetailFieldLabel(
            text = stringResource(R.string.orderdetail_customer_provided_note),
            tag = OrderDetailTestTags.CUSTOMER_NOTE_TITLE,
        )
    }
    Box(modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.CUSTOMER_NOTE)) {
        OrderDetailActionableFieldRow(
            text = note,
            emptyPrompt = stringResource(R.string.order_detail_add_customer_note),
            onClick = onEditClicked,
            maxLines = integerResource(R.integer.default_max_lines_read_more_textview),
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_NOTE_ROW),
        )
    }
}

@Composable
private fun OrderDetailCustomerShippingBlock(
    state: OrderDetailCustomerUiState,
    onEditShippingAddressClicked: () -> Unit,
) {
    val hasShippingDetails = state.shippingAddress.isNotEmpty() || state.shippingCheckoutFields.isNotEmpty()
    Column(modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.CUSTOMER_SHIPPING_SECTION)) {
        WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
        if (hasShippingDetails) {
            OrderDetailFieldLabel(
                text = stringResource(R.string.orderdetail_shipping_details),
                tag = OrderDetailTestTags.CUSTOMER_SHIPPING_LABEL,
            )
        }
        OrderDetailActionableFieldRow(
            text = state.shippingAddress.takeIf { it.isNotEmpty() },
            emptyPrompt = stringResource(R.string.order_detail_add_shipping_address),
            onClick = onEditShippingAddressClicked,
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_SHIPPING_ADDRESS),
        )
        OrderDetailCheckoutFieldsBlock(
            fields = state.shippingCheckoutFields,
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_SHIPPING_CHECKOUT_FIELDS),
        )
        state.shippingMethodTitle?.let { methodTitle ->
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
                    .testTag(OrderDetailTestTags.CUSTOMER_SHIPPING_METHOD)
                    .semantics(mergeDescendants = true) {},
            ) {
                Text(
                    text = stringResource(R.string.orderdetail_shipping_method),
                    style = WooTheme.text.bodySmall.regular,
                    color = WooTheme.colors.surface.onVariant,
                )
                Text(
                    text = methodTitle,
                    style = WooTheme.text.bodyLarge.regular,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
    }
}

@Composable
private fun OrderDetailCustomerBillingBlock(
    state: OrderDetailCustomerUiState,
    availablePhoneContactOptions: List<PhoneContactOption>,
    callbacks: OrderDetailCustomerCallbacks,
) {
    val showBillingToggle = state.billingAddress.isNotEmpty()
    var isBillingExpanded by rememberSaveable { mutableStateOf(!showBillingToggle) }
    LaunchedEffect(showBillingToggle) {
        if (!showBillingToggle) {
            isBillingExpanded = true
        }
    }
    val isBillingPanelVisible = isBillingExpanded || !showBillingToggle

    if (isBillingPanelVisible) {
        OrderDetailCustomerBillingPanel(
            state = state,
            availablePhoneContactOptions = availablePhoneContactOptions,
            callbacks = callbacks,
        )
    }
    if (showBillingToggle) {
        WooDivider()
        OrderDetailExpandToggleRow(
            label = stringResource(
                if (isBillingExpanded) R.string.orderdetail_hide_billing else R.string.orderdetail_show_billing,
            ),
            isExpanded = isBillingExpanded,
            onToggle = {
                val next = !isBillingExpanded
                isBillingExpanded = next
                callbacks.onBillingExpandedChanged(next)
            },
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_BILLING_TOGGLE),
        )
    }
}

@Composable
private fun OrderDetailCustomerBillingPanel(
    state: OrderDetailCustomerUiState,
    availablePhoneContactOptions: List<PhoneContactOption>,
    callbacks: OrderDetailCustomerCallbacks,
) {
    val hasBillingDetails = state.billingAddress.isNotEmpty() || state.billingCheckoutFields.isNotEmpty()
    Column(modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.CUSTOMER_BILLING_PANEL)) {
        WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
        if (hasBillingDetails) {
            OrderDetailFieldLabel(
                text = stringResource(R.string.orderdetail_billing_details),
                tag = OrderDetailTestTags.CUSTOMER_BILLING_LABEL,
            )
        }
        OrderDetailActionableFieldRow(
            text = state.billingAddress.takeIf { it.isNotEmpty() },
            emptyPrompt = stringResource(R.string.order_detail_add_billing_address),
            onClick = callbacks.onEditBillingAddressClicked,
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_BILLING_ADDRESS),
        )
        OrderDetailCheckoutFieldsBlock(
            fields = state.billingCheckoutFields,
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_BILLING_CHECKOUT_FIELDS),
        )
        state.phone?.let { phone ->
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            OrderDetailCustomerPhoneRow(
                phone = phone,
                options = availablePhoneContactOptions,
                callbacks = callbacks,
            )
        }
        if (state.email.isNotEmpty()) {
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            OrderDetailCustomerEmailRow(
                email = state.email,
                onEmailClicked = callbacks.onEmailClicked,
            )
        }
    }
}

@Composable
private fun OrderDetailCustomerPhoneRow(
    phone: String,
    options: List<PhoneContactOption>,
    callbacks: OrderDetailCustomerCallbacks,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding7,
                end = if (options.isNotEmpty()) trailingIconButtonEndPadding else WooTheme.padding.padding7,
                top = WooTheme.spacing.space3,
                bottom = WooTheme.spacing.space3,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = phone,
                style = WooTheme.text.bodyLarge.regular,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_PHONE),
            )
        }
        if (options.isNotEmpty()) {
            WooOverflowMenu(
                trigger = { onOpen ->
                    WooIconButton(
                        imageVector = WooIcons.Regular.Ellipsis,
                        contentDescription = stringResource(R.string.orderdetail_call_or_message_contentdesc),
                        onClick = onOpen,
                        modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_PHONE_MENU),
                        emphasis = WooIconButtonEmphasis.Primary,
                    )
                },
            ) { dismiss ->
                options.forEach { option ->
                    val onOptionClicked = contactOptionClick(option, callbacks)
                    WooOverflowMenuItem(
                        text = stringResource(option.stringRes),
                        onClick = {
                            dismiss()
                            onOptionClicked()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderDetailCustomerEmailRow(
    email: String,
    onEmailClicked: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding7,
                end = trailingIconButtonEndPadding,
                top = WooTheme.spacing.space3,
                bottom = WooTheme.spacing.space3,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = email,
                style = WooTheme.text.bodyLarge.regular,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_EMAIL),
            )
        }
        WooIconButton(
            imageVector = WooIcons.Regular.Envelope,
            contentDescription = stringResource(R.string.orderdetail_email_contentdesc),
            onClick = onEmailClicked,
            modifier = Modifier.testTag(OrderDetailTestTags.CUSTOMER_EMAIL_BUTTON),
            emphasis = WooIconButtonEmphasis.Primary,
        )
    }
}

@Composable
internal fun OrderDetailAdditionalCheckoutInfoSection(
    fields: List<AdditionalCheckoutField>,
    modifier: Modifier = Modifier,
) {
    if (fields.isEmpty()) return
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.ADDITIONAL_CHECKOUT_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_detail_additional_checkout_info_header).uppercase(),
                titleTag = OrderDetailTestTags.ADDITIONAL_CHECKOUT_TITLE,
            )
        },
    ) {
        fields.forEachIndexed { index, field ->
            OrderDetailKeyValueRow(
                label = field.label,
                value = field.value,
                valueTag = OrderDetailTestTags.additionalCheckoutRow(index),
                valueColor = WooTheme.colors.surface.onVariant,
            )
        }
    }
}

@Composable
private fun OrderDetailFieldLabel(
    text: String,
    tag: String,
) {
    Text(
        text = text,
        style = WooTheme.text.bodySmall.regular,
        color = WooTheme.colors.surface.onVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding7,
                end = WooTheme.padding.padding7,
                top = WooTheme.spacing.space3,
            )
            .testTag(tag),
    )
}

@Composable
private fun OrderDetailActionableFieldRow(
    text: String?,
    emptyPrompt: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (text != null) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.edit),
                    onClick = onClick,
                )
                .padding(
                    start = WooTheme.padding.padding7,
                    end = WooTheme.padding.padding7,
                    bottom = WooTheme.spacing.space3,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = text,
                style = WooTheme.text.bodyLarge.regular,
                color = WooTheme.colors.surface.onDefault,
                maxLines = maxLines,
                overflow = if (maxLines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
            Icon(
                imageVector = WooIcons.Regular.Pen,
                contentDescription = null,
                tint = WooTheme.colors.primary,
                modifier = Modifier.size(WooTheme.iconSize.size18),
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = WooIcons.Regular.Plus,
                contentDescription = null,
                tint = WooTheme.colors.primary,
                modifier = Modifier.size(WooTheme.iconSize.size18),
            )
            Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
            Text(
                text = emptyPrompt,
                style = WooTheme.text.labelLarge.emphasized,
                color = WooTheme.colors.primary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun OrderDetailCheckoutFieldsBlock(
    fields: List<AdditionalCheckoutField>,
    modifier: Modifier = Modifier,
) {
    if (fields.isEmpty()) return
    val template = stringResource(R.string.order_detail_additional_checkout_field)
    val slots = checkoutFieldTemplateSlots(template)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding7,
                end = WooTheme.padding.padding7,
                top = WooTheme.spacing.space2,
                bottom = WooTheme.spacing.space3,
            ),
        verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space1),
    ) {
        fields.forEach { field ->
            Text(
                text = field.toFormattedLine(template, slots),
                style = WooTheme.text.bodyMedium.regular,
                color = WooTheme.colors.surface.onDefault,
            )
        }
    }
}

private fun AdditionalCheckoutField.toFormattedLine(
    template: String,
    slots: List<CheckoutFieldTemplateSlot>?,
): AnnotatedString = buildAnnotatedString {
    if (slots == null) {
        appendBoldLabel(label)
        append(" ")
        append(value)
    } else {
        var cursor = 0
        slots.sortedBy { it.start }.forEach { slot ->
            append(template.substring(cursor, slot.start))
            when (slot.part) {
                CheckoutFieldTemplatePart.LABEL -> appendBoldLabel(label)
                CheckoutFieldTemplatePart.VALUE -> append(value)
            }
            cursor = slot.end
        }
        append(template.substring(cursor))
    }
}

private fun AnnotatedString.Builder.appendBoldLabel(text: String) {
    withStyle(BOLD_LABEL_STYLE) { append(text) }
}

private fun contactOptionClick(
    option: PhoneContactOption,
    callbacks: OrderDetailCustomerCallbacks,
): () -> Unit = when (option) {
    PhoneContactOption.CALL -> callbacks.onCallClicked
    PhoneContactOption.SMS -> callbacks.onMessageClicked
    PhoneContactOption.WHATSAPP -> callbacks.onWhatsAppClicked
    PhoneContactOption.TELEGRAM -> callbacks.onTelegramClicked
}

private val BOLD_LABEL_STYLE = SpanStyle(fontWeight = FontWeight.Bold)
