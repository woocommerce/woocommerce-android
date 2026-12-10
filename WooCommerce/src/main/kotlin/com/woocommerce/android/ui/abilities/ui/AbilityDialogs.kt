package com.woocommerce.android.ui.abilities.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.woocommerce.android.R
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.ui.abilities.domain.FormField
import com.woocommerce.android.ui.compose.component.getText
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooLinearProgressIndicator
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun AbilityFormDialog(
    form: AbilityForm,
    isRunning: Boolean,
    onValueChanged: (key: String, value: String) -> Unit,
    onSubmitted: () -> Unit,
    onDismissed: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissed,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(text = form.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
            ) {
                if (isRunning) WooLinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                form.error?.let { Text(text = it.getText(), color = WooTheme.colors.error) }
                form.fields.forEach { field ->
                    key(field.key) {
                        FormFieldItem(
                            field = field,
                            value = form.values[field.key].orEmpty(),
                            isMissing = field.key in form.missing,
                            isEnabled = !isRunning,
                            onValueChanged = { onValueChanged(field.key, it) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmitted, enabled = !isRunning) { Text(text = form.title) }
        },
        dismissButton = {
            TextButton(onClick = onDismissed, enabled = !isRunning) { Text(text = stringResource(R.string.close)) }
        },
    )
}

@Composable
private fun FormFieldItem(
    field: FormField,
    value: String,
    isMissing: Boolean,
    isEnabled: Boolean,
    onValueChanged: (String) -> Unit,
) {
    val label = if (field.isRequired) field.label else stringResource(R.string.abilities_optional_field, field.label)
    when (field) {
        is FormField.Text -> {
            var text by rememberSaveable { mutableStateOf(value) }
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = if (field.maxLength == null) it else it.take(field.maxLength)
                    onValueChanged(text)
                },
                label = { Text(text = label) },
                singleLine = true,
                enabled = isEnabled,
                isError = isMissing,
                supportingText = requiredFieldText(isMissing),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        is FormField.Choice -> PickerField(
            label = label,
            text = field.options.firstOrNull { it.value == value }?.label.orEmpty(),
            icon = R.drawable.ic_arrow_drop_down,
            isMissing = isMissing,
            isEnabled = isEnabled,
        ) { dismiss ->
            ChoiceDialog(title = field.label, options = field.options, onDismissed = dismiss) {
                onValueChanged(it)
                dismiss()
            }
        }

        is FormField.Date -> {
            val date = value.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) }
            PickerField(
                label = label,
                text = date?.let { rememberFormattedDate(it) }.orEmpty(),
                icon = R.drawable.ic_calendar_16,
                isMissing = isMissing,
                isEnabled = isEnabled,
            ) { dismiss ->
                DateDialog(date = date, onDismissed = dismiss) {
                    onValueChanged(it.toString())
                    dismiss()
                }
            }
        }
    }
}

@Composable
private fun PickerField(
    label: String,
    text: String,
    icon: Int,
    isMissing: Boolean,
    isEnabled: Boolean,
    dialog: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val requiredText = stringResource(R.string.error_required_field)
    Box {
        OutlinedTextField(
            value = text,
            onValueChange = {},
            readOnly = true,
            label = { Text(text = label) },
            trailingIcon = { Icon(painter = painterResource(icon), contentDescription = null) },
            enabled = isEnabled,
            isError = isMissing,
            supportingText = requiredFieldText(isMissing),
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {},
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(enabled = isEnabled, role = Role.DropdownList) { isOpen = true }
                .semantics {
                    contentDescription = label
                    stateDescription = if (isMissing) requiredText else text
                }
        )
    }
    if (isOpen) dialog { isOpen = false }
}

private fun requiredFieldText(isMissing: Boolean): (@Composable () -> Unit)? =
    if (isMissing) ({ Text(text = stringResource(R.string.error_required_field)) }) else null

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<FormField.Option>,
    onDismissed: () -> Unit,
    onSelected: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(options, query) { options.filter { it.label.contains(query.trim(), ignoreCase = true) } }
    AlertDialog(
        onDismissRequest = onDismissed,
        title = { Text(text = title) },
        text = {
            Column {
                if (options.size > MAX_OPTIONS_WITHOUT_SEARCH) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(text = stringResource(R.string.search)) },
                        leadingIcon = {
                            Icon(painter = painterResource(R.drawable.ic_search_24dp), contentDescription = null)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                LazyColumn {
                    items(matches, key = { it.value }) { option ->
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = MIN_OPTION_HEIGHT)
                                .clickable(role = Role.Button) { onSelected(option.value) }
                                .padding(vertical = WooTheme.padding.padding3),
                        ) {
                            Text(
                                text = option.label,
                                color = WooTheme.colors.surface.onDefault,
                                style = WooTheme.text.bodyLarge.regular,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissed) { Text(text = stringResource(R.string.close)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(date: LocalDate?, onDismissed: () -> Unit, onSelected: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismissed,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let {
                        onSelected(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
            ) { Text(text = stringResource(R.string.dialog_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissed) { Text(text = stringResource(R.string.cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
internal fun AbilityConfirmationDialog(
    confirmation: AbilityConfirmation,
    onConfirmed: () -> Unit,
    onDismissed: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissed,
        title = { Text(text = confirmation.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space3)) {
                confirmation.itemTitle?.let { Text(text = it, style = WooTheme.text.bodyLarge.emphasized) }
                confirmation.description?.let { Text(text = it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirmed) {
                Text(text = confirmation.title, color = WooTheme.colors.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissed) { Text(text = stringResource(R.string.close)) }
        },
    )
}

private const val MAX_OPTIONS_WITHOUT_SEARCH = 10
private val MIN_OPTION_HEIGHT = 48.dp

@PreviewLightDark
@Composable
private fun AbilityFormDialogPreview() {
    WooDesignSystemThemeWithBackground {
        AbilityFormDialog(
            form = AbilityForm(
                title = "Add tracking",
                fields = listOf(
                    FormField.Choice("provider", "Carrier", isRequired = true, options = emptyList()),
                    FormField.Text("tracking_number", "Tracking number", isRequired = true),
                    FormField.Date("date_shipped", "Date shipped", isRequired = false),
                ),
                values = mapOf("date_shipped" to "2026-12-08"),
                missing = setOf("provider"),
                error = UiStringText("This tracking number was already added."),
            ),
            isRunning = false,
            onValueChanged = { _, _ -> },
            onSubmitted = {},
            onDismissed = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AbilityConfirmationDialogPreview() {
    WooDesignSystemThemeWithBackground {
        AbilityConfirmationDialog(
            confirmation = AbilityConfirmation(
                title = "Delete tracking",
                itemTitle = "1Z999AA10123456784",
                description = "The tracking number will be removed from the order.",
            ),
            onConfirmed = {},
            onDismissed = {},
        )
    }
}
