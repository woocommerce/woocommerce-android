package com.woocommerce.android.ui.woopos.home.totals

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieClipSpec
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBackButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreenButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosShimmerBox
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.adaptiveContentWidth
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.toAdaptiveComponentSize
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.Totals
import com.woocommerce.android.ui.woopos.home.totals.payment.failed.WooPosPaymentFailedScreen
import com.woocommerce.android.ui.woopos.home.totals.payment.inprogress.WooPosPaymentInProgressScreen
import com.woocommerce.android.ui.woopos.home.totals.payment.success.WooPosPaymentSuccessScreen
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptButtonState
import com.woocommerce.android.ui.woopos.util.WooPosTestTags
import com.woocommerce.android.util.WooPermissionUtils

@Composable
fun WooPosTotalsScreen(
    isLeaving: Boolean,
    modifier: Modifier = Modifier,
    viewModel: WooPosTotalsViewModel = hiltViewModel(),
    onPhoneBack: (() -> Unit)? = null,
) {
    val liveState = viewModel.state.collectAsState().value
    var state by remember { mutableStateOf(liveState) }
    if (!isLeaving) state = liveState
    val printReceiptButtonState by viewModel.printReceiptButtonState.collectAsState()
    val onUIEvent = rememberUpdatedState(viewModel::onUIEvent)
    val fineLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onUIEvent.value(WooPosTotalsUIEvent.OnFineLocationPermissionResult(granted))
    }

    LaunchedEffect(viewModel) {
        viewModel.screenEvents.collect { event ->
            when (event) {
                WooPosTotalsScreenEvent.RequestFineLocationPermission ->
                    WooPermissionUtils.requestCardReaderLocationPermission(fineLocationPermissionLauncher)
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onUIEvent.value(WooPosTotalsUIEvent.OnScreenResumed)
    }

    WooPosTotalsScreen(
        modifier = modifier,
        state = state,
        printReceiptButtonState = printReceiptButtonState,
        onUIEvent = viewModel::onUIEvent,
        onPhoneBack = onPhoneBack,
    )
}

@Composable
private fun WooPosTotalsScreen(
    modifier: Modifier = Modifier,
    state: WooPosTotalsViewState,
    printReceiptButtonState: WooPosPrintReceiptButtonState = WooPosPrintReceiptButtonState.Hidden,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    onPhoneBack: (() -> Unit)? = null,
) {
    Box(modifier = modifier) {
        StateChangeAnimated(visible = state is WooPosTotalsViewState.Checkout) {
            if (state is WooPosTotalsViewState.Checkout) {
                TotalsLoaded(
                    state = state,
                    onUIEvent = onUIEvent,
                    onPhoneBack = onPhoneBack,
                )
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.PaymentSuccess) {
            if (state is WooPosTotalsViewState.PaymentSuccess) {
                WooPosPaymentSuccessScreen(
                    state,
                    printReceiptButtonState = printReceiptButtonState,
                    onReceiptClicked = { onUIEvent(WooPosTotalsUIEvent.OnStartReceiptFlowClicked) },
                    onPrintReceiptClicked = { onUIEvent(WooPosTotalsUIEvent.OnPrintReceiptClicked) },
                    onNewTransactionClicked = { onUIEvent(WooPosTotalsUIEvent.OnNewTransactionClicked) },
                    onBackPressed = { onUIEvent(WooPosTotalsUIEvent.OnBackClicked) },
                )
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.Loading) {
            if (state is WooPosTotalsViewState.Loading) {
                TotalsLoading()
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.Error) {
            if (state is WooPosTotalsViewState.Error) {
                TotalsErrorScreen(
                    errorMessage = state.message,
                    onUIEvent = onUIEvent
                )
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.InvalidCouponError) {
            if (state is WooPosTotalsViewState.InvalidCouponError) {
                TotalsInvalidCouponsErrorScreen(
                    errorMessage = state.message,
                    errorReason = state.reason,
                    onUIEvent = onUIEvent
                )
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.ProductNotFoundError) {
            if (state is WooPosTotalsViewState.ProductNotFoundError) {
                TotalsProductNotFoundErrorScreen(
                    errorMessage = state.message,
                    errorReason = state.reason,
                    isRemoveProductSupported = state.isRemoveProductSupported,
                    onUIEvent = onUIEvent
                )
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.PaymentInProgress) {
            if (state is WooPosTotalsViewState.PaymentInProgress) {
                WooPosPaymentInProgressScreen(state, onUIEvent)
            }
        }

        StateChangeAnimated(visible = state is WooPosTotalsViewState.PaymentFailed) {
            if (state is WooPosTotalsViewState.PaymentFailed) {
                WooPosPaymentFailedScreen(
                    state = state,
                    onUIEvent = onUIEvent,
                )
            }
        }
    }
}

@Composable
private fun StateChangeAnimated(
    visible: Boolean,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        content = content
    )
}

@Composable
private fun TotalsLoaded(
    state: WooPosTotalsViewState.Checkout,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    onPhoneBack: (() -> Unit)? = null,
) {
    val scrollState = rememberScrollState()
    val showToolbarBottomShadow by remember {
        derivedStateOf { scrollState.canScrollBackward }
    }
    val showButtonsTopShadow by remember {
        derivedStateOf { scrollState.canScrollForward }
    }
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    val otherPaymentMethods = buildAllPaymentMethods(
        readerStatus = state.readerStatus,
        isTapToPayAvailable = state.isTapToPayAvailable,
        isScanToPayEnabled = state.isScanToPayEnabled,
        isMarkOrderAsPaidEnabled = state.isMarkOrderAsPaidEnabled,
    )
    val phoneOtherPaymentMethodRows = buildPhoneOtherPaymentMethodRows(state)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val checkoutHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (onPhoneBack != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WooPosBackButton(
                        modifier = Modifier.padding(start = WooPosSpacing.Small.value),
                        onClick = onPhoneBack,
                    )
                }
                ScrollEdgeShadow(visible = showToolbarBottomShadow, edge = ScrollEdge.Top)
            }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val minContentHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .heightIn(min = minContentHeight),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ReaderStatusContent(state = state, onUIEvent = onUIEvent)

                    AnimatedContent(
                        modifier = Modifier.fillMaxWidth(),
                        targetState = state.totals,
                        label = "totals_grid_animation",
                    ) { totalsVisible ->
                        if (totalsVisible is Totals.Visible) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = WooPosSpacing.XLarge.value,
                                        vertical = WooPosSpacing.Medium.value,
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                TotalsGrid(totalsVisible)
                            }
                        }
                    }
                }
            }

            if (isPhone) {
                PhoneCheckoutBottomBar(
                    state = state,
                    onUIEvent = onUIEvent,
                    showButtonsTopShadow = showButtonsTopShadow,
                    hasOtherPaymentMethods = phoneOtherPaymentMethodRows.isNotEmpty(),
                    maxHeight = checkoutHeight * PHONE_BUTTONS_MAX_HEIGHT_RATIO,
                )
            } else {
                CheckoutBottomBar(
                    state = state,
                    onUIEvent = onUIEvent,
                    showButtonsTopShadow = showButtonsTopShadow,
                    hasOtherPaymentMethods = otherPaymentMethods.isNotEmpty(),
                )
            }
        }
    }

    // Sibling of the Column so the phone fullscreen overlays the totals chrome
    // instead of laying out below the bottom bar.
    if (isPhone) {
        WooPosPhoneOtherPaymentMethodsBottomSheet(
            isVisible = state.isAllPaymentMethodsBottomSheetVisible,
            rows = phoneOtherPaymentMethodRows,
            onMethodClicked = { method ->
                onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(false))
                onUIEvent(method.toUIEvent())
            },
            onDismissRequest = { onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(false)) },
        )
    } else {
        WooPosAllPaymentMethodsBottomSheet(
            isVisible = state.isAllPaymentMethodsBottomSheetVisible,
            methods = otherPaymentMethods,
            onMethodClicked = { method ->
                onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(false))
                onUIEvent(method.toUIEvent())
            },
            onDismissRequest = { onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(false)) },
        )
    }
}

@Composable
private fun PhoneCheckoutBottomBar(
    state: WooPosTotalsViewState.Checkout,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    showButtonsTopShadow: Boolean,
    hasOtherPaymentMethods: Boolean,
    maxHeight: Dp,
) {
    when (val buttons = buildPhoneCheckoutButtons(state)) {
        WooPosPhoneCheckoutButtons.Hidden -> Spacer(modifier = Modifier.navigationBarsPadding())
        WooPosPhoneCheckoutButtons.CardPaymentsUnavailable -> CheckoutBottomBar(
            state = state,
            onUIEvent = onUIEvent,
            showButtonsTopShadow = showButtonsTopShadow,
            hasOtherPaymentMethods = hasOtherPaymentMethods,
        )
        else -> PhonePaymentButtons(
            buttons = buttons,
            onUIEvent = onUIEvent,
            showTopShadow = showButtonsTopShadow,
            maxHeight = maxHeight,
        )
    }
}

@Composable
private fun PhonePaymentButtons(
    buttons: WooPosPhoneCheckoutButtons,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    showTopShadow: Boolean,
    maxHeight: Dp,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ScrollEdgeShadow(visible = showTopShadow, edge = ScrollEdge.Bottom)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(WooPosSpacing.Large.value),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
        ) {
            when (buttons) {
                WooPosPhoneCheckoutButtons.TapToPayFirst -> {
                    PhonePayWithTapToPayButton(WooPosButtonState.ENABLED, onUIEvent)
                    PhoneCashButton(WooPosButtonState.ENABLED, PhoneButtonStyle.Outlined, onUIEvent)
                    PhoneOtherPaymentMethodsButton(WooPosButtonState.ENABLED, onUIEvent)
                }
                WooPosPhoneCheckoutButtons.TapToPayStarting -> {
                    PhonePayWithTapToPayButton(WooPosButtonState.LOADING, onUIEvent)
                    PhoneCashButton(WooPosButtonState.DISABLED, PhoneButtonStyle.Outlined, onUIEvent)
                    PhoneOtherPaymentMethodsButton(WooPosButtonState.DISABLED, onUIEvent)
                }
                is WooPosPhoneCheckoutButtons.CashAndOther -> {
                    val state = buttons.buttonsState.toButtonState()
                    PhoneCashButton(state, PhoneButtonStyle.Outlined, onUIEvent)
                    PhoneOtherPaymentMethodsButton(state, onUIEvent)
                }
                WooPosPhoneCheckoutButtons.CardReaderFirst -> {
                    PhoneCardReaderButton(R.string.woopos_phone_connect_card_reader_button_label, onUIEvent)
                    PhoneCashButton(WooPosButtonState.ENABLED, PhoneButtonStyle.Outlined, onUIEvent)
                    PhoneOtherPaymentMethodsButton(WooPosButtonState.ENABLED, onUIEvent)
                }
                WooPosPhoneCheckoutButtons.CardReaderAndCash -> {
                    PhoneCardReaderButton(R.string.woopos_payment_method_card_reader_label, onUIEvent)
                    PhoneCashButton(WooPosButtonState.ENABLED, PhoneButtonStyle.Outlined, onUIEvent)
                }
                WooPosPhoneCheckoutButtons.CashOnly ->
                    PhoneCashButton(WooPosButtonState.ENABLED, PhoneButtonStyle.Filled, onUIEvent)
                WooPosPhoneCheckoutButtons.CardPaymentsUnavailable,
                WooPosPhoneCheckoutButtons.Hidden -> Unit
            }
        }
    }
}

private enum class PhoneButtonStyle { Filled, Outlined }

private fun WooPosTotalsViewState.PaymentButtonsState.toButtonState(): WooPosButtonState = when (this) {
    WooPosTotalsViewState.PaymentButtonsState.Enabled -> WooPosButtonState.ENABLED
    WooPosTotalsViewState.PaymentButtonsState.Disabled -> WooPosButtonState.DISABLED
}

@Composable
private fun PhonePayWithTapToPayButton(state: WooPosButtonState, onUIEvent: (WooPosTotalsUIEvent) -> Unit) {
    WooPosButton(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(WooPosTestTags.TAP_TO_PAY_PROMOTED_BUTTON),
        text = stringResource(R.string.woopos_phone_tap_to_pay_pay_button_label),
        state = state,
        onClick = { onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked) },
    )
}

@Composable
private fun PhoneCardReaderButton(@StringRes labelRes: Int, onUIEvent: (WooPosTotalsUIEvent) -> Unit) {
    WooPosButton(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(WooPosTestTags.CARD_READER_PAYMENT_BUTTON),
        text = stringResource(labelRes),
        onClick = { onUIEvent(WooPosTotalsUIEvent.ConnectReaderClicked) },
    )
}

@Composable
private fun PhoneCashButton(
    state: WooPosButtonState,
    style: PhoneButtonStyle,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
) {
    val modifier = Modifier
        .fillMaxWidth()
        .testTag(WooPosTestTags.CASH_PAYMENT_BUTTON)
    val text = stringResource(R.string.woopos_payment_take_cash_payment_label)
    val onClick = { onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked) }
    when (style) {
        PhoneButtonStyle.Filled -> WooPosButton(modifier = modifier, text = text, state = state, onClick = onClick)
        PhoneButtonStyle.Outlined ->
            WooPosOutlinedButton(modifier = modifier, text = text, state = state, onClick = onClick)
    }
}

@Composable
private fun PhoneOtherPaymentMethodsButton(state: WooPosButtonState, onUIEvent: (WooPosTotalsUIEvent) -> Unit) {
    WooPosOutlinedButton(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(WooPosTestTags.OTHER_PAYMENT_METHODS_BUTTON),
        text = stringResource(R.string.woopos_payment_method_other_methods_label),
        state = state,
        onClick = { onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(true)) },
    )
}

@Composable
internal fun CheckoutBottomBar(
    state: WooPosTotalsViewState.Checkout,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    showButtonsTopShadow: Boolean = false,
    hasOtherPaymentMethods: Boolean = false,
) {
    if (state.isCardPaymentEnabledForCountry) {
        CheckoutPaymentButtons(
            onUIEvent = onUIEvent,
            buttonsState = state.paymentButtonsState,
            showTopShadow = showButtonsTopShadow,
            hasOtherPaymentMethods = hasOtherPaymentMethods,
        )
    } else {
        NoCardCheckoutPaymentButtons(
            onUIEvent = onUIEvent,
            buttonsState = state.paymentButtonsState,
            hasOtherPaymentMethods = hasOtherPaymentMethods,
        )
    }
}

@Composable
private fun CheckoutPaymentButtons(
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    buttonsState: WooPosTotalsViewState.PaymentButtonsState,
    showTopShadow: Boolean,
    hasOtherPaymentMethods: Boolean,
) {
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    val outerPaddingModifier = if (isPhone) {
        Modifier.padding(WooPosSpacing.Large.value)
    } else {
        Modifier.padding(horizontal = WooPosSpacing.XLarge.value)
    }
    val buttonState = when (buttonsState) {
        WooPosTotalsViewState.PaymentButtonsState.Enabled -> WooPosButtonState.ENABLED
        WooPosTotalsViewState.PaymentButtonsState.Disabled -> WooPosButtonState.DISABLED
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        ScrollEdgeShadow(visible = showTopShadow, edge = ScrollEdge.Bottom)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(outerPaddingModifier)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
        ) {
            WooPosOutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(WooPosTestTags.CASH_PAYMENT_BUTTON),
                text = stringResource(R.string.woopos_payment_take_cash_payment_label),
                state = buttonState,
                onClick = { onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked) },
            )
            if (hasOtherPaymentMethods) {
                WooPosOutlinedButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(WooPosTestTags.OTHER_PAYMENT_METHODS_BUTTON),
                    text = stringResource(R.string.woopos_payment_method_other_methods_label),
                    state = buttonState,
                    onClick = { onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(true)) },
                )
            }
        }
    }
}

private enum class ScrollEdge { Top, Bottom }

private const val PHONE_BUTTONS_MAX_HEIGHT_RATIO = 0.5f
private val PHONE_TAP_TO_PAY_HERO_ICON_SIZE = 96.dp

private val SCROLL_EDGE_SHADOW_HEIGHT = 1.dp
private const val SCROLL_EDGE_SHADOW_ALPHA = 0.12f

@Composable
private fun ScrollEdgeShadow(
    visible: Boolean,
    edge: ScrollEdge,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        val shadowColor = Color.Black.copy(alpha = SCROLL_EDGE_SHADOW_ALPHA)
        val gradientColors = when (edge) {
            ScrollEdge.Top -> listOf(shadowColor, Color.Transparent)
            ScrollEdge.Bottom -> listOf(Color.Transparent, shadowColor)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SCROLL_EDGE_SHADOW_HEIGHT)
                .background(Brush.verticalGradient(colors = gradientColors)),
        )
    }
}

@Composable
private fun NoCardCheckoutPaymentButtons(
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
    buttonsState: WooPosTotalsViewState.PaymentButtonsState,
    hasOtherPaymentMethods: Boolean,
) {
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    val outerPaddingModifier = if (isPhone) {
        Modifier.padding(WooPosSpacing.Large.value)
    } else {
        Modifier.padding(horizontal = WooPosSpacing.XLarge.value)
    }
    val buttonState = when (buttonsState) {
        WooPosTotalsViewState.PaymentButtonsState.Enabled -> WooPosButtonState.ENABLED
        WooPosTotalsViewState.PaymentButtonsState.Disabled -> WooPosButtonState.DISABLED
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(outerPaddingModifier)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
    ) {
        WooPosButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(WooPosTestTags.CASH_PAYMENT_BUTTON),
            text = stringResource(R.string.woopos_payment_take_cash_payment_label),
            state = buttonState,
            onClick = { onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked) },
        )
        if (hasOtherPaymentMethods) {
            WooPosOutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(WooPosTestTags.OTHER_PAYMENT_METHODS_BUTTON),
                text = stringResource(R.string.woopos_payment_method_other_methods_label),
                state = buttonState,
                onClick = { onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(true)) },
            )
        }
    }
}

private fun WooPosPaymentMethod.toUIEvent(): WooPosTotalsUIEvent = when (this) {
    WooPosPaymentMethod.CARD_READER -> WooPosTotalsUIEvent.ConnectReaderClicked
    WooPosPaymentMethod.TAP_TO_PAY -> WooPosTotalsUIEvent.OnTapToPayClicked
    WooPosPaymentMethod.SCAN_TO_PAY -> WooPosTotalsUIEvent.OnScanToPayClicked
    WooPosPaymentMethod.MARK_ORDER_AS_PAID -> WooPosTotalsUIEvent.OnMarkOrderAsPaidClicked
}

@Composable
private fun TapToPayConnecting() {
    WooPosCircularLoadingIndicator(modifier = Modifier.size(WooPosComponentSize.XLarge.value))
}

@Composable
private fun PreparingReader(title: String, subtitle: String) {
    WooPosCircularLoadingIndicator(modifier = Modifier.size(WooPosComponentSize.XLarge.value))
    Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
    WooPosText(
        text = title,
        style = WooPosTypography.BodyLarge,
        color = WooPosTheme.colors.onSurfaceVariantHighest,
    )
    Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
    WooPosText(
        text = subtitle,
        style = WooPosTypography.BodyLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = WooPosSpacing.XLarge.value)
    )
}

@Composable
private fun ReaderReadyForPayment(readerStatus: WooPosTotalsViewState.ReaderStatus.ReadyForPayment) {
    val tapCardAnimation by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.woopos_card_ilustration))
    LottieAnimation(
        modifier = Modifier.size(WooPosComponentSize.XXLarge.value),
        composition = tapCardAnimation,
        clipSpec = LottieClipSpec.Markers("reader_awaiting_start", "reader_awaiting_end"),
        iterations = LottieConstants.IterateForever,
    )
    Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
    WooPosText(
        text = readerStatus.title,
        style = WooPosTypography.BodyLarge,
        color = WooPosTheme.colors.onSurfaceVariantHighest,
    )
    Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
    WooPosText(
        text = readerStatus.subtitle,
        style = WooPosTypography.BodyLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = WooPosSpacing.XLarge.value)
    )
}

@Composable
private fun ReaderStatusContent(
    state: WooPosTotalsViewState.Checkout,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
) {
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (val readerStatus = state.readerStatus) {
            is WooPosTotalsViewState.ReaderStatus.Disconnected -> if (isPhone) {
                when {
                    state.tapToPayProgress == WooPosTotalsViewState.TapToPayProgress.SdkActive ->
                        TapToPayConnecting()

                    state.isPhoneTapToPayHeroVisible() -> PhoneTapToPayHero()
                    else -> PhoneReaderDisconnected(status = readerStatus)
                }
            } else {
                when {
                    state.tapToPayProgress == WooPosTotalsViewState.TapToPayProgress.Preparing ->
                        PreparingReader(
                            title = stringResource(R.string.woopos_tap_to_pay_preparing_title),
                            subtitle = stringResource(R.string.woopos_tap_to_pay_preparing_subtitle),
                        )

                    state.tapToPayProgress == WooPosTotalsViewState.TapToPayProgress.SdkActive ->
                        TapToPayConnecting()

                    state.isTapToPayAvailable -> TapToPayPromoted(onUIEvent = onUIEvent)
                    else -> ReaderDisconnected(status = readerStatus, onUIEvent = onUIEvent)
                }
            }
            is WooPosTotalsViewState.ReaderStatus.Preparing -> {
                PreparingReader(title = readerStatus.title, subtitle = readerStatus.subtitle)
            }
            is WooPosTotalsViewState.ReaderStatus.CheckingOrder -> {
                PreparingReader(title = readerStatus.title, subtitle = readerStatus.subtitle)
            }
            is WooPosTotalsViewState.ReaderStatus.ReadyForPayment -> {
                ReaderReadyForPayment(readerStatus)
            }
            WooPosTotalsViewState.ReaderStatus.Unavailable -> Unit
        }
    }
}

@Composable
private fun ReaderDisconnected(
    modifier: Modifier = Modifier,
    status: WooPosTotalsViewState.ReaderStatus.Disconnected,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
) {
    Column(
        modifier = modifier.padding(WooPosSpacing.XLarge.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            modifier = Modifier.size(140.dp.toAdaptiveComponentSize()),
            imageVector = WooPosIcons.CardReaderNotConnected,
            contentDescription = stringResource(id = R.string.woopos_reader_not_connected_description),
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
        WooPosText(
            text = status.title,
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
        WooPosText(
            text = status.subtitle,
            style = WooPosTypography.BodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = WooPosSpacing.XLarge.value),
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
        WooPosButton(
            text = status.actionButtonLabel,
            onClick = { onUIEvent(WooPosTotalsUIEvent.ConnectReaderClicked) },
            modifier = Modifier
                .adaptiveContentWidth()
                .testTag(WooPosTestTags.CARD_READER_PAYMENT_BUTTON)
        )
    }
}

@Composable
private fun PhoneTapToPayHero() {
    Column(
        modifier = Modifier.padding(WooPosSpacing.Medium.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Large.value),
    ) {
        Icon(
            modifier = Modifier.size(PHONE_TAP_TO_PAY_HERO_ICON_SIZE),
            painter = painterResource(id = R.drawable.woopos_ic_contactless_filled),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        ) {
            WooPosText(
                modifier = Modifier.semantics { heading() },
                text = stringResource(R.string.woopos_phone_tap_to_pay_hero_title),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            WooPosText(
                text = stringResource(R.string.woopos_tap_to_pay_promoted_subtitle),
                style = WooPosTypography.BodyLarge,
                color = WooPosTheme.colors.onSurfaceVariantHighest,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PhoneReaderDisconnected(status: WooPosTotalsViewState.ReaderStatus.Disconnected) {
    Column(
        modifier = Modifier.padding(horizontal = WooPosSpacing.XXLarge.value),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            modifier = Modifier.size(140.dp.toAdaptiveComponentSize()),
            imageVector = WooPosIcons.CardReaderNotConnected,
            contentDescription = stringResource(id = R.string.woopos_reader_not_connected_description),
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
        WooPosText(
            modifier = Modifier.semantics { heading() },
            text = status.title,
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
        WooPosText(
            text = stringResource(R.string.woopos_phone_reader_not_connected_subtitle),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TapToPayPromoted(
    modifier: Modifier = Modifier,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit,
) {
    Column(
        modifier = modifier.padding(WooPosSpacing.XLarge.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Image(
            modifier = Modifier.size(140.dp.toAdaptiveComponentSize()),
            painter = painterResource(id = R.drawable.img_tap_to_pay_summary),
            contentDescription = stringResource(id = R.string.woopos_tap_to_pay_promoted_image_description),
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
        WooPosText(
            text = stringResource(R.string.woopos_tap_to_pay_promoted_title),
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
        WooPosText(
            text = stringResource(R.string.woopos_tap_to_pay_promoted_subtitle),
            style = WooPosTypography.BodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = WooPosSpacing.XLarge.value),
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
        WooPosButton(
            text = stringResource(R.string.woopos_tap_to_pay_promoted_cta_button_label),
            onClick = { onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked) },
            modifier = Modifier
                .adaptiveContentWidth()
                .testTag(WooPosTestTags.TAP_TO_PAY_PROMOTED_BUTTON)
        )
    }
}

@Composable
private fun TotalsGrid(totals: Totals.Visible) {
    Column(
        modifier = Modifier
            .padding(WooPosSpacing.Large.value)
            .adaptiveContentWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TotalsGridRow(
            textOne = stringResource(R.string.woopos_payment_subtotal_label),
            textTwo = totals.orderSubtotalText,
            colorOne = WooPosTheme.colors.onSurfaceVariantHighest
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        totals.orderCustomAmountsText?.let {
            TotalsGridRow(
                textOne = stringResource(R.string.woopos_payment_custom_amounts_label),
                textTwo = it,
                colorOne = WooPosTheme.colors.onSurfaceVariantHighest,
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
        }

        totals.orderDiscountText?.let {
            TotalsGridRow(
                textOne = stringResource(R.string.woopos_payment_discount_label),
                textTwo = totals.orderDiscountText,
                colorOne = WooPosTheme.colors.onSurfaceVariantHighest,
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
        }

        TotalsGridRow(
            textOne = stringResource(R.string.woopos_payment_tax_label),
            textTwo = totals.orderTaxText,
            colorOne = WooPosTheme.colors.onSurfaceVariantHighest
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        TotalsGridRow(
            textOne = stringResource(R.string.woopos_payment_total_label),
            textTwo = totals.orderTotalText,
            styleOne = WooPosTypography.Heading,
            fontWeightOne = FontWeight.Bold,
            styleTwo = WooPosTypography.Heading,
            fontWeightTwo = FontWeight.Bold,
        )
    }
}

@Composable
private fun TotalsGridRow(
    textOne: String,
    textTwo: String,
    styleOne: WooPosTypography = WooPosTypography.BodyLarge,
    fontWeightOne: FontWeight = FontWeight.Normal,
    colorOne: Color = Color.Unspecified,
    styleTwo: WooPosTypography = WooPosTypography.BodyLarge,
    fontWeightTwo: FontWeight = FontWeight.Normal,
    colorTwo: Color = Color.Unspecified,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        WooPosText(
            text = textOne,
            style = styleOne,
            fontWeight = fontWeightOne,
            color = colorOne,
        )
        WooPosText(
            text = textTwo,
            style = styleTwo,
            fontWeight = fontWeightTwo,
            color = colorTwo,
        )
    }
}

@Composable
private fun TotalsLoading() {
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WooPosSpacing.XLarge.value),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            WooPosShimmerBox(
                modifier = Modifier
                    .height(24.dp.toAdaptiveComponentSize())
                    .adaptiveContentWidth()
                    .clip(RoundedCornerShape(WooPosCornerRadius.Small.value))
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosShimmerBox(
                modifier = Modifier
                    .height(24.dp.toAdaptiveComponentSize())
                    .adaptiveContentWidth()
                    .clip(RoundedCornerShape(WooPosCornerRadius.Small.value))
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosShimmerBox(
                modifier = Modifier
                    .height(40.dp.toAdaptiveComponentSize())
                    .adaptiveContentWidth()
                    .clip(RoundedCornerShape(WooPosCornerRadius.Small.value))
            )
        }
        Spacer(
            modifier = Modifier
                .height(if (isPhone) WooPosSpacing.Large.value else WooPosSpacing.None.value)
                .navigationBarsPadding()
        )
    }
}

@Composable
private fun TotalsErrorScreen(
    errorMessage: String,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit
) {
    WooPosErrorScreen(
        message = stringResource(R.string.woopos_totals_main_error_label),
        reason = errorMessage,
        primaryButton = WooPosErrorScreenButtonState(
            text = stringResource(R.string.retry),
            click = { onUIEvent(WooPosTotalsUIEvent.RetryOrderCreationClicked) }
        )
    )
}

@Composable
private fun TotalsInvalidCouponsErrorScreen(
    errorMessage: String,
    errorReason: String,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit
) {
    return WooPosErrorScreen(
        message = errorMessage,
        reason = HtmlCompat.fromHtml(errorReason, HtmlCompat.FROM_HTML_MODE_COMPACT).toString(),
        primaryButton = WooPosErrorScreenButtonState(
            text = stringResource(R.string.woopos_totals_coupons_validation_failed_edit_order),
            click = { onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedCouponValidation) }
        ),
        secondaryButton = WooPosErrorScreenButtonState(
            text = stringResource(R.string.woopos_totals_coupons_validation_failed_remove_coupons),
            click = { onUIEvent(WooPosTotalsUIEvent.OnRemoveCouponsClicked) }
        )
    )
}

@Composable
private fun TotalsProductNotFoundErrorScreen(
    errorMessage: String,
    errorReason: String,
    isRemoveProductSupported: Boolean,
    onUIEvent: (WooPosTotalsUIEvent) -> Unit
) {
    return WooPosErrorScreen(
        message = errorMessage,
        reason = errorReason,
        primaryButton = WooPosErrorScreenButtonState(
            text = stringResource(R.string.woopos_totals_product_not_found_edit_order),
            click = { onUIEvent(WooPosTotalsUIEvent.GoBackToOrderEditAfterProductNotFound) }
        ),
        secondaryButton = if (isRemoveProductSupported) {
            WooPosErrorScreenButtonState(
                text = stringResource(R.string.woopos_totals_product_not_found_remove_products),
                click = { onUIEvent(WooPosTotalsUIEvent.OnRemoveProductsClicked) }
            )
        } else {
            null
        }
    )
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPreview(modifier: Modifier = Modifier) {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$420.00",
                    orderTotalText = "$462.00",
                    orderTaxText = "$42.00",
                    orderDiscountText = "$20.00",
                    orderCustomAmountsText = "$12.50",
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.ReadyForPayment(
                    title = "Ready for payment",
                    subtitle = "Tap, swipe or insert card, Tap, swipe or insert card, Tap, swipe or insert card"
                ),
            ),
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPhoneBackPreview(modifier: Modifier = Modifier) {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$420.00",
                    orderTotalText = "$462.00",
                    orderTaxText = "$42.00",
                    orderDiscountText = "$20.00",
                    orderCustomAmountsText = null,
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.ReadyForPayment(
                    title = "Ready for payment",
                    subtitle = "Tap, swipe or insert card",
                ),
            ),
            onUIEvent = {},
            onPhoneBack = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPreviewReaderNotConnected(modifier: Modifier = Modifier) {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$420.00",
                    orderTotalText = "$462.00",
                    orderTaxText = "$42.00",
                    orderDiscountText = "$20.00",
                    orderCustomAmountsText = null,
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.Disconnected(
                    title = "Reader not connected",
                    subtitle = "To process this payment, please connect your reader.",
                    actionButtonLabel = "Connect to a reader",
                ),
            ),
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPreviewWithTapToPayPromoted() {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = Modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$420.00",
                    orderTotalText = "$462.00",
                    orderTaxText = "$42.00",
                    orderDiscountText = "$20.00",
                    orderCustomAmountsText = null,
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.Disconnected(
                    title = "Reader not connected",
                    subtitle = "To process this payment, please connect your reader.",
                    actionButtonLabel = "Connect to a reader",
                ),
                isTapToPayAvailable = true,
            ),
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPreviewWithCashPaymentAvailable() {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = Modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$420.00",
                    orderTotalText = "$462.00",
                    orderTaxText = "$42.00",
                    orderDiscountText = null,
                    orderCustomAmountsText = null,
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.Disconnected(
                    title = "Reader not connected",
                    subtitle = "To process this payment, please connect your reader.",
                    actionButtonLabel = "Connect to a reader",
                ),
            ),
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPreviewNoCardPaymentSupported() {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = Modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$10.50",
                    orderTotalText = "$12.00",
                    orderTaxText = "$1.50",
                    orderDiscountText = null,
                    orderCustomAmountsText = null,
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.Unavailable,
                isCardPaymentEnabledForCountry = false,
            ),
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenPreviewForFreeOrders() {
    WooPosTheme {
        WooPosTotalsScreen(
            modifier = Modifier,
            state = WooPosTotalsViewState.Checkout(
                selectedCardRail = WooPosTotalsViewState.CardPaymentRail.TapToPay,
                totals = Totals.Visible(
                    orderSubtotalText = "$420.00",
                    orderTotalText = "$462.00",
                    orderTaxText = "$42.00",
                    orderDiscountText = "$20.00",
                    orderCustomAmountsText = null,
                ),
                readerStatus = WooPosTotalsViewState.ReaderStatus.Unavailable,
            ),
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun TotalsCouponValidationFailedPreview() {
    WooPosTheme {
        TotalsInvalidCouponsErrorScreen(
            errorMessage = "Invalid coupons",
            errorReason = "Coupon '10OFF' is not valid for this order",
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsScreenLoadingPreview() {
    WooPosTheme {
        WooPosTotalsScreen(
            state = WooPosTotalsViewState.Loading,
            onUIEvent = {},
        )
    }
}

@Composable
@WooPosPreview
fun WooPosTotalsErrorScreenPreview() {
    WooPosTheme {
        TotalsErrorScreen(
            errorMessage = "An error occurred. Please try again.",
            onUIEvent = {}
        )
    }
}

@Composable
@WooPosPreview
fun PreparingReaderPReview() {
    WooPosTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PreparingReader(
                title = "Getting ready",
                subtitle = "Preparing reader for payment",
            )
        }
    }
}
