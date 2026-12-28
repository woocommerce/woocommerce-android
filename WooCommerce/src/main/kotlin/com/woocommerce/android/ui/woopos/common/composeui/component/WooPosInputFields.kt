package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import com.woocommerce.android.ui.compose.component.NullableCurrencyTextFieldValueMapper
import com.woocommerce.android.ui.payments.changeduecalculator.CurrencyVisualTransformation
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T
import org.wordpress.android.fluxc.model.settings.CurrencyPosition
import org.wordpress.android.fluxc.model.settings.CurrencyPosition.LEFT
import java.math.BigDecimal
import kotlin.math.ceil

@Composable
fun WooPosMoneyInputField(
    value: BigDecimal?,
    onValueChange: (BigDecimal?) -> Unit,
    currencySymbol: String,
    currencyPosition: CurrencyPosition,
    decimalSeparator: String,
    numberOfDecimals: Int,
    textStyle: WooPosTypography = WooPosTypography.BodyLarge,
    textColor: Color,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    contentAlignment: Alignment = Alignment.CenterStart,
    preselectText: Boolean = false,
    fillWidth: Boolean = false,
) {
    val onUserActivity = LocalWooPosUserActivity.current
    val visualTransformation = remember(currencySymbol, currencyPosition) {
        CurrencyVisualTransformation(
            currencySymbol = currencySymbol,
            currencyPosition = currencyPosition
        )
    }

    val visualTransformationWithoutCurrency = remember(currencyPosition) {
        CurrencyVisualTransformation(
            currencySymbol = "",
            currencyPosition = currencyPosition
        )
    }

    val valueMapper = NullableCurrencyTextFieldValueMapper.create(
        decimalSeparator = decimalSeparator,
        numberOfDecimals = numberOfDecimals,
        keepTrailingZeros = true
    )

    var currentValue by remember {
        mutableStateOf(value)
    }
    var textFieldValue by rememberSaveable(
        value != currentValue,
        decimalSeparator,
        numberOfDecimals,
        stateSaver = TextFieldValue.Saver,
    ) {
        currentValue = value
        val printedValue = valueMapper.printValue(value)
        mutableStateOf(
            TextFieldValue(
                text = printedValue,
                selection = if (preselectText) TextRange(0, printedValue.length) else TextRange.Zero
            )
        )
    }

    var labelWidth by remember { mutableIntStateOf(0) }

    val placeholderText = remember(decimalSeparator, numberOfDecimals) {
        if (numberOfDecimals > 0) "0$decimalSeparator${"0".repeat(numberOfDecimals)}" else "0"
    }

    Box(
        modifier = modifier.background(WooPosTheme.colors.transparent),
        contentAlignment = contentAlignment,
    ) {
        val showLabel = textFieldValue.text.isEmpty()
        if (showLabel) {
            WooPosText(
                text = visualTransformation.filter(AnnotatedString(placeholderText)).text.toString(),
                style = textStyle,
                color = WooPosTheme.colors.onDisabledContainer,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.onGloballyPositioned { coordinates ->
                    labelWidth = coordinates.size.width
                }
            )
        }

        val density = LocalDensity.current

        val textFieldModifier = when {
            fillWidth -> Modifier.fillMaxWidth()
            showLabel -> Modifier.width(with(density) { labelWidth.toDp() + WooPosSpacing.XSmall.value })
            else -> Modifier.textWidthWithCursor(cursorSpace = WooPosSpacing.XSmall.value)
        }

        val textFieldColor = if (showLabel) {
            textColor.copy(alpha = 0.2f)
        } else {
            textColor
        }

        BasicTextField(
            value = textFieldValue,
            onValueChange = onValueChange@{ updatedValue ->
                onUserActivity()
                if (updatedValue.text == textFieldValue.text) {
                    textFieldValue = updatedValue
                    return@onValueChange
                }
                val transformedText = valueMapper.transformText(textFieldValue.text, updatedValue.text)
                runCatching { valueMapper.parseText(transformedText) }.onSuccess {
                    textFieldValue = TextFieldValue(
                        text = transformedText,
                        composition = updatedValue.composition,
                        selection = TextRange(
                            (updatedValue.selection.start + transformedText.length - updatedValue.text.length).coerceIn(
                                0,
                                transformedText.length
                            )
                        )
                    )

                    if (!valueMapper.equals(currentValue, it)) {
                        currentValue = it
                        onValueChange(it)
                    }
                }.onFailure {
                    WooLog.e(T.POS, "Failed to parse text: $transformedText", it)
                }
            },
            textStyle = textStyle.style.copy(color = textFieldColor),
            singleLine = true,
            keyboardActions = keyboardActions,
            keyboardOptions = keyboardOptions,
            visualTransformation = VisualTransformation {
                if (it.text.isEmpty()) {
                    visualTransformationWithoutCurrency.filter(it)
                } else {
                    visualTransformation.filter(it)
                }
            },
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
            modifier = textFieldModifier,
        )
    }
}

@Composable
fun WooPosInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    modifier: Modifier = Modifier,
    textStyle: WooPosTypography = WooPosTypography.BodyLarge,
    textColor: Color,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    contentAlignment: Alignment = Alignment.CenterStart,
    labelMaxLines: Int = 1,
    fillWidth: Boolean = false,
    preselectText: Boolean = false,
) {
    val onUserActivity = LocalWooPosUserActivity.current
    var labelWidth by remember { mutableIntStateOf(0) }

    // Mirrors the String overload of BasicTextField, but lets the initial selection cover the whole text.
    var textFieldValueState by remember {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = if (preselectText) TextRange(0, value.length) else TextRange.Zero,
            )
        )
    }
    val textFieldValue = textFieldValueState.copy(text = value)
    SideEffect {
        if (textFieldValue.selection != textFieldValueState.selection ||
            textFieldValue.composition != textFieldValueState.composition
        ) {
            textFieldValueState = textFieldValue
        }
    }

    Box(
        modifier = modifier.background(WooPosTheme.colors.transparent),
        contentAlignment = contentAlignment,
    ) {
        if (value.isEmpty()) {
            WooPosText(
                text = label,
                style = textStyle,
                color = WooPosTheme.colors.onDisabledContainer,
                maxLines = labelMaxLines,
                softWrap = labelMaxLines > 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (contentAlignment == Alignment.Center) TextAlign.Center else null,
                onTextLayout = { layout -> labelWidth = layout.widestLineWidth() },
            )
        }

        val density = LocalDensity.current

        // that's workaround to keep cursor to the left from the label
        val textFieldModifier = when {
            fillWidth -> Modifier.fillMaxWidth()
            value.isEmpty() -> Modifier.width(with(density) { labelWidth.toDp() + WooPosSpacing.XSmall.value })
            else -> Modifier.textWidthWithCursor(cursorSpace = WooPosSpacing.XSmall.value)
        }
        BasicTextField(
            value = textFieldValue,
            onValueChange = { newValue ->
                onUserActivity()
                textFieldValueState = newValue
                if (value != newValue.text) onValueChange(newValue.text)
            },
            textStyle = textStyle.style.copy(color = textColor),
            singleLine = true,
            keyboardActions = keyboardActions,
            keyboardOptions = keyboardOptions,
            modifier = textFieldModifier,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
        )
    }
}

private fun Modifier.textWidthWithCursor(cursorSpace: Dp): Modifier = layout { measurable, constraints ->
    val textWidth = measurable.minIntrinsicWidth(constraints.maxHeight)
    val width = constraints.constrainWidth(textWidth + cursorSpace.roundToPx())
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

private fun TextLayoutResult.widestLineWidth(): Int =
    ceil((0 until lineCount).maxOf { line -> getLineRight(line) - getLineLeft(line) }).toInt()

@WooPosPreview
@Composable
fun WooPosMoneyInputFieldPreview() {
    WooPosTheme {
        Column(modifier = Modifier.padding(WooPosSpacing.Medium.value)) {
            WooPosMoneyInputField(
                value = null,
                onValueChange = {},
                currencySymbol = "$",
                currencyPosition = LEFT,
                decimalSeparator = ".",
                numberOfDecimals = 2,
                textColor = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

            WooPosMoneyInputField(
                value = BigDecimal.ZERO,
                onValueChange = {},
                currencySymbol = "$",
                currencyPosition = LEFT,
                decimalSeparator = ".",
                numberOfDecimals = 2,
                textColor = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

            WooPosMoneyInputField(
                value = BigDecimal.TEN,
                onValueChange = {},
                currencySymbol = "$",
                currencyPosition = LEFT,
                decimalSeparator = ".",
                numberOfDecimals = 2,
                textColor = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@WooPosPreview
@Composable
fun WooPosInputFieldPreview() {
    WooPosTheme {
        Column(
            modifier = Modifier
                .padding(WooPosSpacing.Medium.value)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosInputField(
                value = "longemail@gmail.com",
                onValueChange = {},
                contentAlignment = Alignment.Center,
                textColor = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

            WooPosInputField(
                value = "",
                onValueChange = {},
                label = "Label Label",
                textColor = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
