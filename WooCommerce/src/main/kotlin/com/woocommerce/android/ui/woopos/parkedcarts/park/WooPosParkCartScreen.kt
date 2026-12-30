package com.woocommerce.android.ui.woopos.parkedcarts.park

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFullScreenInputLayout
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosInputField
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.component.rememberAutoFocusRequester
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent

@Composable
fun WooPosParkCartScreen(
    request: WooPosParkCartRequest,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    viewModel: WooPosParkCartViewModel = hiltViewModel(),
) {
    LaunchedEffect(request) { viewModel.start(request) }
    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { onNavigationEvent(it) }
    }
    val state by viewModel.state.collectAsState()

    state?.let {
        WooPosParkCartScreen(
            state = it,
            onNameChanged = { name -> viewModel.onUIEvent(WooPosParkCartUIEvent.NameChanged(name)) },
            onParkClicked = { viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked) },
            onBackClicked = { viewModel.onUIEvent(WooPosParkCartUIEvent.BackClicked) },
        )
    }
}

@Composable
private fun WooPosParkCartScreen(
    state: WooPosParkCartState,
    onNameChanged: (String) -> Unit,
    onParkClicked: () -> Unit,
    onBackClicked: () -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val park = {
        keyboardController?.hide()
        onParkClicked()
    }
    WooPosFullScreenInputLayout(
        titleText = stringResource(R.string.woopos_parked_carts_park_title),
        onBackClicked = onBackClicked,
        centerContent = {
            ParkCartContent(
                state = state,
                onNameChanged = onNameChanged,
                onDone = park,
            )
        },
        buttonText = stringResource(R.string.woopos_parked_carts_park_button),
        buttonState = if (state.isParking) WooPosButtonState.LOADING else WooPosButtonState.ENABLED,
        onButtonClicked = park,
    )
}

@Composable
private fun ParkCartContent(
    state: WooPosParkCartState,
    onNameChanged: (String) -> Unit,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooPosSpacing.Medium.value),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WooPosInputField(
            value = state.name,
            onValueChange = onNameChanged,
            label = stringResource(R.string.woopos_parked_carts_park_name_label),
            modifier = Modifier.focusRequester(rememberAutoFocusRequester()),
            textStyle = WooPosTypography.Heading,
            textColor = MaterialTheme.colorScheme.onSurface,
            contentAlignment = Alignment.Center,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )

        state.errorMessage?.let { error ->
            Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
            WooPosText(
                text = error,
                style = WooPosTypography.BodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

        WooPosText(
            text = stringResource(R.string.woopos_parked_carts_park_note),
            style = WooPosTypography.BodyMedium,
            color = WooPosTheme.colors.onSurfaceVariantHighest,
            textAlign = TextAlign.Center,
        )
    }
}

@WooPosPreview
@Composable
fun WooPosParkCartScreenPreview() {
    WooPosTheme {
        WooPosParkCartScreen(
            state = WooPosParkCartState(
                name = "",
                isParking = false,
                errorMessage = null,
            ),
            onNameChanged = {},
            onParkClicked = {},
            onBackClicked = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosParkCartScreenErrorPreview() {
    WooPosTheme {
        WooPosParkCartScreen(
            state = WooPosParkCartState(
                name = "Sam",
                isParking = false,
                errorMessage = "Couldn't save this cart. Check your connection and try again.",
            ),
            onNameChanged = {},
            onParkClicked = {},
            onBackClicked = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosParkCartScreenParkingPreview() {
    WooPosTheme {
        WooPosParkCartScreen(
            state = WooPosParkCartState(
                name = "Sam, blue jacket",
                isParking = true,
                errorMessage = null,
            ),
            onNameChanged = {},
            onParkClicked = {},
            onBackClicked = {},
        )
    }
}
