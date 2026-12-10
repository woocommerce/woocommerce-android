package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionDialog
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBackButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCustomAmountTileAvatar
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosItemImage
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosShimmerBox
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosShimmerText
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosSuccessCheckmark
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.toAdaptiveComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.toAdaptiveIconSize
import com.woocommerce.android.ui.woopos.common.composeui.modifier.gesturesOrButtonsNavigationPadding
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState
import com.woocommerce.android.ui.woopos.home.totals.payment.inprogress.WooPosPaymentInProgressScreen
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import kotlinx.coroutines.delay
import java.math.BigDecimal

private const val REFUND_FADE_IN_DELAY_MS = 200
private const val REFUND_FADE_IN_DURATION_MS = 250

private fun <S> AnimatedContentTransitionScope<S>.refundFadeTransition(): ContentTransform =
    fadeIn(
        animationSpec = tween(
            durationMillis = REFUND_FADE_IN_DURATION_MS,
            delayMillis = REFUND_FADE_IN_DELAY_MS,
            easing = FastOutSlowInEasing
        )
    ) togetherWith fadeOut(
        animationSpec = tween(
            durationMillis = 200,
            easing = FastOutSlowInEasing
        )
    ) using null

@Composable
private fun rememberTapGuardedButtonState(): State<WooPosButtonState> {
    val buttonState = remember { mutableStateOf<WooPosButtonState>(WooPosButtonState.DISABLED) }
    LaunchedEffect(Unit) {
        delay((REFUND_FADE_IN_DELAY_MS + REFUND_FADE_IN_DURATION_MS).toLong())
        buttonState.value = WooPosButtonState.ENABLED
    }
    return buttonState
}

private fun WooPosRefundState.toModalState(): WooPosRefundState? {
    return when (this) {
        is WooPosRefundState.Content -> takeIf {
            step != WooPosRefundState.Content.RefundStep.SelectItems
        }
        is WooPosRefundState.Error -> takeIf {
            errorType == WooPosRefundState.Error.ErrorType.Processing
        }
        is WooPosRefundState.RefundSuccess -> this
        is WooPosRefundState.Loading,
        is WooPosRefundState.NoRefundableItems -> null
    }
}

private fun WooPosRefundState.toSelectionLayerState(
    lastSelectionContent: WooPosRefundState.Content?
): WooPosRefundState {
    return when (this) {
        is WooPosRefundState.Content -> asSelectionStep()
        is WooPosRefundState.Error -> if (errorType == WooPosRefundState.Error.ErrorType.Loading) {
            this
        } else {
            lastSelectionContent ?: WooPosRefundState.Loading
        }
        is WooPosRefundState.RefundSuccess -> lastSelectionContent ?: WooPosRefundState.Loading
        is WooPosRefundState.Loading,
        is WooPosRefundState.NoRefundableItems -> this
    }
}

private fun WooPosRefundState.Content.asSelectionStep(): WooPosRefundState.Content {
    return copy(step = WooPosRefundState.Content.RefundStep.SelectItems)
}

private fun WooPosRefundState.hasPendingChanges(): Boolean {
    val content = this as? WooPosRefundState.Content ?: return false
    val allItemIds = content.refundableItems.map { it.uniqueId }.toSet()
    return content.refundReason.isNotBlank() || content.selectedItemIds != allItemIds
}

private enum class RefundHeaderNavigationIcon {
    Back,
    Close,
    None
}

@Composable
@Suppress("CyclomaticComplexMethod")
fun WooPosIssueRefundScreen(
    orderId: Long,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    modifier: Modifier = Modifier,
    refundReasonUpdate: String? = null,
    disablePartialRefund: Boolean = false,
    onDismissed: () -> Unit,
    viewModelKey: String = "WooPosRefundViewModel:$orderId",
    dismissRequestToken: Int = 0,
    onPendingChangesChanged: (Boolean) -> Unit = {},
    onDismissRequestRejected: () -> Unit = {},
) {
    val viewModel: WooPosRefundViewModel =
        hiltViewModel<WooPosRefundViewModel, WooPosRefundViewModel.Factory>(
            key = viewModelKey
        ) { factory ->
            factory.create(orderId)
        }

    LaunchedEffect(viewModel) {
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
    }

    refundReasonUpdate?.let { reason ->
        LaunchedEffect(reason) {
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged(reason))
        }
    }

    val handleDismiss = {
        val dismissed = viewModel.onDismissRequest()
        if (dismissed) {
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            onDismissed()
        }
        dismissed
    }

    var lastDismissRequestToken by rememberSaveable(viewModelKey) { mutableIntStateOf(0) }
    LaunchedEffect(dismissRequestToken) {
        if (dismissRequestToken != lastDismissRequestToken && dismissRequestToken > 0) {
            if (handleDismiss()) {
                lastDismissRequestToken = dismissRequestToken
            } else {
                onDismissRequestRejected()
            }
        }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()

    val hasPendingChanges = state.hasPendingChanges()
    LaunchedEffect(hasPendingChanges) {
        onPendingChangesChanged(hasPendingChanges)
    }

    var lastSelectionContent by remember { mutableStateOf<WooPosRefundState.Content?>(null) }

    LaunchedEffect(state) {
        val contentState = state as? WooPosRefundState.Content
        if (contentState != null) {
            lastSelectionContent = contentState.asSelectionStep()
        }
    }

    val selectionState = state.toSelectionLayerState(lastSelectionContent)
    val locked = LocalWooPosLocked.current
    val modalState = when (val modal = state.toModalState()) {
        is WooPosRefundState.Error -> if (viewModel.canSubmitRefund()) {
            modal
        } else {
            modal.copy(recovery = WooPosRefundState.Recovery.None)
        }
        else -> modal
    }
    val modalDismissBlocked = !viewModel.onDismissRequest()

    val handleModalBack: () -> Unit = back@{
        when (val currentState = state) {
            is WooPosRefundState.Content -> when (currentState.step) {
                WooPosRefundState.Content.RefundStep.SelectItems ->
                    handleDismiss()
                WooPosRefundState.Content.RefundStep.ReviewRefund ->
                    viewModel.onUIEvent(WooPosRefundUIEvent.BackToSelectItemsClicked)
                WooPosRefundState.Content.RefundStep.ConfirmRefund ->
                    viewModel.onUIEvent(WooPosRefundUIEvent.BackToReviewClicked)
                WooPosRefundState.Content.RefundStep.PreparingReader,
                WooPosRefundState.Content.RefundStep.ReaderDisconnected,
                is WooPosRefundState.Content.RefundStep.ReadyForRefund -> {
                    if (!viewModel.onDismissRequest()) return@back
                    if (!viewModel.canSubmitRefund()) {
                        handleDismiss()
                        return@back
                    }
                    viewModel.onUIEvent(WooPosRefundUIEvent.CancelRefund)
                    viewModel.onUIEvent(WooPosRefundUIEvent.BackToConfirmRefundClicked)
                }
                WooPosRefundState.Content.RefundStep.Processing,
                WooPosRefundState.Content.RefundStep.ProcessingRefund,
                WooPosRefundState.Content.RefundStep.NotifyingStore -> Unit
            }
            is WooPosRefundState.Error,
            is WooPosRefundState.RefundSuccess ->
                handleDismiss()
            is WooPosRefundState.Loading,
            is WooPosRefundState.NoRefundableItems ->
                handleDismiss()
        }
    }

    BackHandler(enabled = !locked) {
        if (modalState != null) {
            handleModalBack()
        } else {
            handleDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        RefundSelectionLayer(
            state = selectionState,
            onDismiss = { handleDismiss() },
            onEvent = viewModel::onUIEvent,
            onNavigationEvent = onNavigationEvent,
            disablePartialRefund = disablePartialRefund,
            modifier = Modifier.statusBarsPadding(),
        )
    }

    if (!locked && modalState != null) {
        Dialog(
            onDismissRequest = {
                if (!modalDismissBlocked) {
                    handleModalBack()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = !modalDismissBlocked,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false,
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .reportWooPosUserActivity()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                MatchDialogSystemBarsAppearanceToTheme()
                RefundModalLayer(
                    state = modalState,
                    orderId = orderId,
                    onDismiss = { handleDismiss() },
                    onModalBack = handleModalBack,
                    onCancelRefundFlow = { handleDismiss() },
                    closeButtonEnabled = !modalDismissBlocked,
                    onEvent = viewModel::onUIEvent,
                    onNavigationEvent = onNavigationEvent,
                    contentInsetsModifier = Modifier
                        .statusBarsPadding()
                        .gesturesOrButtonsNavigationPadding(),
                    disablePartialRefund = disablePartialRefund,
                )
            }
        }
    }
}

/**
 * The refund modal steps render in a separate [Dialog] window, which does not inherit the host
 * Activity's system-bar appearance. Without this the status and navigation bar icons keep their
 * default light-content color and become hard to read against the light surface. Match them to the
 * current theme so they look identical to the "Select items" step rendered in the Activity window.
 */
@Composable
private fun MatchDialogSystemBarsAppearanceToTheme() {
    val view = LocalView.current
    val useLightAppearance = !isSystemInDarkTheme()
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    if (dialogWindow != null) {
        SideEffect {
            val controller = WindowCompat.getInsetsController(dialogWindow, view)
            controller.isAppearanceLightStatusBars = useLightAppearance
            controller.isAppearanceLightNavigationBars = useLightAppearance
        }
    }
}

@Composable
private fun RefundCardReaderConnectionDialog(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    onConnectionSuccess: () -> Unit,
) {
    WooPosCardReaderConnectionDialog(
        isVisible = isVisible,
        onDismiss = onDismiss,
        onConnectionSuccess = onConnectionSuccess,
    )
}

@Composable
private fun RefundSelectionLayer(
    state: WooPosRefundState,
    onDismiss: () -> Unit,
    onEvent: (WooPosRefundUIEvent) -> Unit,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    modifier: Modifier = Modifier,
    disablePartialRefund: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        RefundScreenHeader(
            title = resolveToolbarTitle(state),
            onNavigationIconClicked = onDismiss,
            closeButtonEnabled = true,
            navigationIcon = RefundHeaderNavigationIcon.Back,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = WooPosSpacing.Medium.value,
                    end = WooPosSpacing.Medium.value,
                    bottom = WooPosSpacing.XLarge.value,
                ),
        ) {
            AnimatedContent(
                targetState = state,
                contentKey = { it::class },
                modifier = Modifier.weight(1f),
                transitionSpec = { refundFadeTransition() },
                label = "refund_selection_state_transition",
            ) { animatedState ->
                when (animatedState) {
                    is WooPosRefundState.Loading -> SelectItemsContent(
                        state = animatedState,
                        onEvent = {},
                    )
                    is WooPosRefundState.Content -> SelectItemsContent(
                        state = animatedState,
                        onEvent = onEvent,
                        disableItemSelection = disablePartialRefund,
                    )
                    is WooPosRefundState.Error -> ErrorContent(animatedState)
                    is WooPosRefundState.NoRefundableItems -> NoItemsContent()
                    is WooPosRefundState.RefundSuccess -> Unit
                }
            }

            RefundScreenButtons(
                state = state,
                onDismiss = onDismiss,
                onCancelRefundFlow = onDismiss,
                onEvent = onEvent,
                onConnectReaderClicked = {},
                onNavigationEvent = onNavigationEvent,
            )
        }
    }
}

@Composable
private fun RefundModalLayer(
    state: WooPosRefundState,
    orderId: Long,
    onDismiss: () -> Unit,
    onModalBack: () -> Unit,
    onCancelRefundFlow: () -> Unit,
    closeButtonEnabled: Boolean,
    onEvent: (WooPosRefundUIEvent) -> Unit,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    modifier: Modifier = Modifier,
    contentInsetsModifier: Modifier = Modifier,
    disablePartialRefund: Boolean = false,
) {
    val readerRefundProcessingState = (state as? WooPosRefundState.Content)
        ?.takeIf {
            it.step == WooPosRefundState.Content.RefundStep.ProcessingRefund ||
                it.step == WooPosRefundState.Content.RefundStep.NotifyingStore
        }

    if (readerRefundProcessingState != null) {
        RefundPaymentInProgressContent(
            state = readerRefundProcessingState,
            modifier = modifier,
        )
        return
    }

    var showCardReaderConnectionDialog by remember { mutableStateOf(false) }
    val handleConnectReaderClicked = {
        showCardReaderConnectionDialog = true
        onEvent(WooPosRefundUIEvent.ConnectReaderClicked)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .then(contentInsetsModifier)
        ) {
            val navigationIcon = state.modalNavigationIcon()
            // Only the review step shows its title in the toolbar (to mirror the selection step);
            // the other modal steps render their own heading inside the content.
            val modalTitle = (state as? WooPosRefundState.Content)
                ?.takeIf { it.step == WooPosRefundState.Content.RefundStep.ReviewRefund }
                ?.let { resolveToolbarTitle(it) }
            RefundScreenHeader(
                title = modalTitle,
                onNavigationIconClicked = when (navigationIcon) {
                    RefundHeaderNavigationIcon.Back -> onModalBack
                    RefundHeaderNavigationIcon.Close -> onCancelRefundFlow
                    RefundHeaderNavigationIcon.None -> ({})
                },
                closeButtonEnabled = closeButtonEnabled,
                navigationIcon = navigationIcon,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = WooPosSpacing.Small.value,
                        end = WooPosSpacing.Small.value,
                        bottom = WooPosSpacing.XLarge.value,
                    ),
            ) {
                AnimatedContent(
                    targetState = state,
                    contentKey = { it::class },
                    modifier = Modifier.weight(1f),
                    transitionSpec = { refundFadeTransition() },
                    label = "refund_modal_state_transition",
                ) { animatedState ->
                    when (animatedState) {
                        is WooPosRefundState.Content -> ContentStateHandler(
                            state = animatedState,
                            orderId = orderId,
                            onNavigationEvent = onNavigationEvent,
                            onEvent = onEvent,
                            disablePartialRefund = disablePartialRefund,
                        )
                        is WooPosRefundState.Error -> ErrorContent(
                            errorState = animatedState,
                            modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value),
                        )
                        is WooPosRefundState.RefundSuccess -> RefundSuccessContent(
                            state = animatedState,
                            modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value),
                        )
                        is WooPosRefundState.Loading,
                        is WooPosRefundState.NoRefundableItems -> Unit
                    }
                }

                RefundScreenButtons(
                    state = state,
                    onDismiss = onDismiss,
                    onCancelRefundFlow = onCancelRefundFlow,
                    cancelButtonEnabled = closeButtonEnabled,
                    onEvent = onEvent,
                    onConnectReaderClicked = handleConnectReaderClicked,
                    onNavigationEvent = onNavigationEvent,
                    modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value),
                )
            }
        }

        RefundCardReaderConnectionDialog(
            isVisible = showCardReaderConnectionDialog,
            onDismiss = { showCardReaderConnectionDialog = false },
            onConnectionSuccess = {
                showCardReaderConnectionDialog = false
                onEvent(WooPosRefundUIEvent.ConnectReaderClicked)
            }
        )
    }
}

@Composable
private fun RefundPaymentInProgressContent(
    state: WooPosRefundState.Content,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        WooPosPaymentInProgressScreen(
            state = WooPosTotalsViewState.PaymentInProgress(
                title = stringResource(R.string.woopos_refund_reader_processing_title),
                subtitle = state.formattedTotal,
            ),
            onUIEvent = {}
        )
    }
}

@Composable
private fun resolveToolbarTitle(state: WooPosRefundState): String? {
    return when (state) {
        is WooPosRefundState.Loading ->
            stringResource(R.string.woopos_orders_select_items_to_refund)
        is WooPosRefundState.Content -> when (state.step) {
            WooPosRefundState.Content.RefundStep.SelectItems ->
                stringResource(R.string.woopos_orders_select_items_to_refund)
            WooPosRefundState.Content.RefundStep.ReviewRefund ->
                stringResource(R.string.woopos_orders_review_refund)
            WooPosRefundState.Content.RefundStep.ConfirmRefund,
            WooPosRefundState.Content.RefundStep.Processing ->
                stringResource(R.string.woopos_orders_confirm_refund_title, state.formattedTotal)
            WooPosRefundState.Content.RefundStep.PreparingReader,
            WooPosRefundState.Content.RefundStep.ReaderDisconnected,
            is WooPosRefundState.Content.RefundStep.ReadyForRefund,
            WooPosRefundState.Content.RefundStep.ProcessingRefund,
            WooPosRefundState.Content.RefundStep.NotifyingStore -> null
        }
        is WooPosRefundState.Error,
        is WooPosRefundState.NoRefundableItems,
        is WooPosRefundState.RefundSuccess -> null
    }
}

private fun WooPosRefundState.modalNavigationIcon(): RefundHeaderNavigationIcon {
    return when (this) {
        is WooPosRefundState.Content -> when (step) {
            WooPosRefundState.Content.RefundStep.ReviewRefund,
            WooPosRefundState.Content.RefundStep.ConfirmRefund,
            WooPosRefundState.Content.RefundStep.PreparingReader,
            WooPosRefundState.Content.RefundStep.ReaderDisconnected,
            is WooPosRefundState.Content.RefundStep.ReadyForRefund ->
                if (step.isNonCancelable()) {
                    RefundHeaderNavigationIcon.None
                } else {
                    RefundHeaderNavigationIcon.Back
                }
            WooPosRefundState.Content.RefundStep.SelectItems,
            WooPosRefundState.Content.RefundStep.Processing,
            WooPosRefundState.Content.RefundStep.ProcessingRefund,
            WooPosRefundState.Content.RefundStep.NotifyingStore -> RefundHeaderNavigationIcon.None
        }
        is WooPosRefundState.Error,
        is WooPosRefundState.RefundSuccess -> RefundHeaderNavigationIcon.Close
        is WooPosRefundState.Loading,
        is WooPosRefundState.NoRefundableItems -> RefundHeaderNavigationIcon.None
    }
}

@Composable
private fun RefundScreenHeader(
    title: String?,
    onNavigationIconClicked: () -> Unit,
    modifier: Modifier = Modifier,
    closeButtonEnabled: Boolean = true,
    navigationIcon: RefundHeaderNavigationIcon = RefundHeaderNavigationIcon.Close,
) {
    val closeContentDescription = stringResource(R.string.close)
    val backContentDescription = stringResource(R.string.back)
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(WooPosComponentSize.XSmall.value),
    ) {
        when (navigationIcon) {
            RefundHeaderNavigationIcon.Back -> {
                WooPosBackButton(
                    contentDescription = backContentDescription,
                    onClick = onNavigationIconClicked,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = WooPosSpacing.Small.value)
                )
            }
            RefundHeaderNavigationIcon.Close -> {
                IconButton(
                    onClick = onNavigationIconClicked,
                    enabled = closeButtonEnabled,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = WooPosSpacing.Small.value)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_close_24dp),
                        contentDescription = closeContentDescription,
                        modifier = Modifier.size(WooPosIconSize.Large.value),
                    )
                }
            }
            RefundHeaderNavigationIcon.None -> Unit
        }

        if (title != null) {
            WooPosText(
                text = title,
                style = if (isPhone) WooPosTypography.BodyLarge else WooPosTypography.Heading,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = if (isPhone) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = WooPosComponentSize.XSmall.value)
            )
        }
    }
}

@Composable
private fun RefundScreenButtons(
    state: WooPosRefundState,
    onDismiss: () -> Unit,
    onCancelRefundFlow: () -> Unit,
    cancelButtonEnabled: Boolean = true,
    onEvent: (WooPosRefundUIEvent) -> Unit,
    onConnectReaderClicked: () -> Unit,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value)
    ) {
        when (state) {
            is WooPosRefundState.Loading -> ContinueToReviewButton(
                state = WooPosButtonState.DISABLED,
                onClick = {},
            )
            is WooPosRefundState.Content -> RefundContentStepButtons(
                state = state,
                onCancelRefundFlow = onCancelRefundFlow,
                cancelButtonEnabled = cancelButtonEnabled,
                onEvent = onEvent,
                onConnectReaderClicked = onConnectReaderClicked,
            )
            is WooPosRefundState.Error -> RefundErrorButtons(
                state = state,
                onDismiss = onDismiss,
                onCancelRefundFlow = onCancelRefundFlow,
                onEvent = onEvent,
            )
            is WooPosRefundState.NoRefundableItems -> {
                WooPosButton(
                    text = stringResource(R.string.close),
                    onClick = { onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            is WooPosRefundState.RefundSuccess -> RefundSuccessButtons(
                state = state,
                onDismiss = onDismiss,
                onNavigationEvent = onNavigationEvent,
            )
        }
    }
}

@Composable
private fun RefundContentStepButtons(
    state: WooPosRefundState.Content,
    onCancelRefundFlow: () -> Unit,
    cancelButtonEnabled: Boolean,
    onEvent: (WooPosRefundUIEvent) -> Unit,
    onConnectReaderClicked: () -> Unit,
) {
    when (state.step) {
        WooPosRefundState.Content.RefundStep.SelectItems -> SelectItemsStepButtons(state = state, onEvent = onEvent)
        WooPosRefundState.Content.RefundStep.ReviewRefund -> {
            // Back navigation is provided by the toolbar up button (see modalNavigationIcon).
            WooPosButton(
                text = stringResource(R.string.continue_button),
                onClick = {
                    onEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        WooPosRefundState.Content.RefundStep.ConfirmRefund -> {
            val buttonState by rememberTapGuardedButtonState()
            WooPosButton(
                text = stringResource(R.string.woopos_orders_yes_proceed),
                onClick = { onEvent(WooPosRefundUIEvent.OnRefundConfirmed) },
                state = buttonState,
                modifier = Modifier.fillMaxWidth()
            )
            WooPosOutlinedButton(
                text = stringResource(R.string.cancel),
                onClick = onCancelRefundFlow,
                state = buttonState,
                modifier = Modifier.fillMaxWidth()
            )
        }
        WooPosRefundState.Content.RefundStep.Processing -> {
            WooPosButton(
                text = stringResource(R.string.woopos_orders_yes_proceed),
                onClick = {},
                state = WooPosButtonState.LOADING,
                modifier = Modifier.fillMaxWidth()
            )
            WooPosOutlinedButton(
                text = stringResource(R.string.cancel),
                onClick = {},
                state = WooPosButtonState.DISABLED,
                modifier = Modifier.fillMaxWidth()
            )
        }
        WooPosRefundState.Content.RefundStep.PreparingReader,
        is WooPosRefundState.Content.RefundStep.ReadyForRefund -> {
            if (cancelButtonEnabled) {
                WooPosOutlinedButton(
                    text = stringResource(R.string.cancel),
                    onClick = onCancelRefundFlow,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        WooPosRefundState.Content.RefundStep.ReaderDisconnected -> {
            WooPosButton(
                text = stringResource(R.string.woopos_refund_reader_not_connected_cta_button_label),
                onClick = onConnectReaderClicked,
                modifier = Modifier.fillMaxWidth()
            )
            WooPosOutlinedButton(
                text = stringResource(R.string.cancel),
                onClick = onCancelRefundFlow,
                modifier = Modifier.fillMaxWidth()
            )
        }
        WooPosRefundState.Content.RefundStep.ProcessingRefund,
        WooPosRefundState.Content.RefundStep.NotifyingStore -> {
            val buttonText = if (state.step == WooPosRefundState.Content.RefundStep.ProcessingRefund) {
                stringResource(R.string.woopos_refund_reader_processing_title)
            } else {
                stringResource(R.string.woopos_refund_notifying_store_title)
            }
            WooPosButton(
                text = buttonText,
                onClick = {},
                state = WooPosButtonState.LOADING,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SelectItemsStepButtons(
    state: WooPosRefundState.Content,
    onEvent: (WooPosRefundUIEvent) -> Unit,
) {
    val previewFailure = state.previewFailure
    if (previewFailure != null) {
        WooPosText(
            text = previewFailure.message ?: stringResource(R.string.woopos_refund_preview_error),
            style = WooPosTypography.BodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.fillMaxWidth()
        )
        when (previewFailure.recovery) {
            WooPosRefundState.Recovery.Retry -> WooPosOutlinedButton(
                text = stringResource(R.string.retry),
                onClick = { onEvent(WooPosRefundUIEvent.RetryPreview) },
                modifier = Modifier.fillMaxWidth()
            )

            WooPosRefundState.Recovery.RefreshItems -> WooPosOutlinedButton(
                text = stringResource(R.string.woopos_refund_review_remaining_items_button),
                onClick = { onEvent(WooPosRefundUIEvent.RefreshRefundableItems) },
                modifier = Modifier.fillMaxWidth()
            )

            WooPosRefundState.Recovery.None -> Unit
        }
    }

    ContinueToReviewButton(
        state = continueToReviewButtonState(state),
        onClick = { onEvent(WooPosRefundUIEvent.ContinueToReviewClicked) },
    )
}

@Composable
private fun RefundErrorButtons(
    state: WooPosRefundState.Error,
    onDismiss: () -> Unit,
    onCancelRefundFlow: () -> Unit,
    onEvent: (WooPosRefundUIEvent) -> Unit,
) {
    when (state.recovery) {
        WooPosRefundState.Recovery.Retry -> {
            WooPosButton(
                text = stringResource(R.string.retry),
                onClick = {
                    onEvent(
                        when (state.errorType) {
                            WooPosRefundState.Error.ErrorType.Loading ->
                                WooPosRefundUIEvent.RetryLoadRefundableItems
                            WooPosRefundState.Error.ErrorType.Processing ->
                                WooPosRefundUIEvent.RetryCreateRefund
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            WooPosOutlinedButton(
                text = stringResource(R.string.cancel),
                onClick = onCancelRefundFlow,
                modifier = Modifier.fillMaxWidth()
            )
        }

        WooPosRefundState.Recovery.RefreshItems -> {
            WooPosButton(
                text = stringResource(R.string.woopos_refund_review_remaining_items_button),
                onClick = { onEvent(WooPosRefundUIEvent.RefreshRefundableItems) },
                modifier = Modifier.fillMaxWidth()
            )
            WooPosOutlinedButton(
                text = stringResource(R.string.woopos_refund_back_to_order_button),
                onClick = { onDismiss() },
                modifier = Modifier.fillMaxWidth()
            )
        }

        WooPosRefundState.Recovery.None -> {
            WooPosButton(
                text = stringResource(R.string.woopos_refund_back_to_order_button),
                onClick = { onDismiss() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun RefundSuccessButtons(
    state: WooPosRefundState.RefundSuccess,
    onDismiss: () -> Unit,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
) {
    WooPosButton(
        text = stringResource(R.string.done),
        onClick = { onDismiss() },
        modifier = Modifier.fillMaxWidth()
    )
    WooPosOutlinedButton(
        text = stringResource(R.string.woopos_receipt_button),
        onClick = {
            onNavigationEvent(
                WooPosNavigationEvent.OpenEmailReceipt(
                    orderId = state.orderId,
                    receiptAlreadySent = state.receiptSentMessage != null,
                )
            )
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ContinueToReviewButton(
    state: WooPosButtonState,
    onClick: () -> Unit,
) {
    WooPosButton(
        text = stringResource(R.string.continue_button),
        onClick = onClick,
        state = state,
        modifier = Modifier.fillMaxWidth()
    )
}

private fun continueToReviewButtonState(state: WooPosRefundState.Content): WooPosButtonState = when {
    state.isPreviewLoading -> WooPosButtonState.LOADING
    state.selectedItemIds.isEmpty() || state.previewFailure != null -> WooPosButtonState.DISABLED
    else -> WooPosButtonState.ENABLED
}

@Composable
private fun ContentStateHandler(
    state: WooPosRefundState.Content,
    orderId: Long,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    onEvent: (WooPosRefundUIEvent) -> Unit,
    modifier: Modifier = Modifier,
    disablePartialRefund: Boolean = false,
) {
    AnimatedContent(
        modifier = modifier,
        targetState = state.step,
        contentKey = { step ->
            when (step) {
                WooPosRefundState.Content.RefundStep.ConfirmRefund,
                WooPosRefundState.Content.RefundStep.Processing -> "confirm"
                WooPosRefundState.Content.RefundStep.PreparingReader -> "reader_preparing"
                WooPosRefundState.Content.RefundStep.ReaderDisconnected -> "reader_disconnected"
                is WooPosRefundState.Content.RefundStep.ReadyForRefund -> "reader_ready"
                WooPosRefundState.Content.RefundStep.ProcessingRefund -> "reader_processing"
                WooPosRefundState.Content.RefundStep.NotifyingStore -> "notifying_store"
                else -> step
            }
        },
        transitionSpec = { refundFadeTransition() },
        label = "refund_step_transition",
    ) { step ->
        when (step) {
            WooPosRefundState.Content.RefundStep.SelectItems -> {
                SelectItemsContent(
                    state = state,
                    onEvent = onEvent,
                    modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value),
                    disableItemSelection = disablePartialRefund,
                )
            }

            WooPosRefundState.Content.RefundStep.ReviewRefund -> {
                ReviewRefundContent(
                    state = state,
                    onEditReason = {
                        onNavigationEvent(
                            WooPosNavigationEvent.OpenRefundReason(
                                orderId = orderId,
                                initialReason = state.refundReason
                            )
                        )
                    }
                )
            }

            WooPosRefundState.Content.RefundStep.ConfirmRefund,
            WooPosRefundState.Content.RefundStep.Processing -> {
                ConfirmRefundContent(state = state, modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value))
            }

            WooPosRefundState.Content.RefundStep.ReaderDisconnected -> {
                RefundReaderDisconnectedContent(modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value))
            }

            WooPosRefundState.Content.RefundStep.PreparingReader,
            is WooPosRefundState.Content.RefundStep.ReadyForRefund,
            WooPosRefundState.Content.RefundStep.ProcessingRefund,
            WooPosRefundState.Content.RefundStep.NotifyingStore -> {
                RefundReaderContent(state = state, modifier = Modifier.padding(horizontal = WooPosSpacing.Small.value))
            }
        }
    }
}

@Composable
private fun ShimmerItemRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = WooPosSpacing.XSmall.value),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WooPosShimmerBox(
            modifier = Modifier
                .size(24.dp.toAdaptiveIconSize())
                .clip(RoundedCornerShape(WooPosCornerRadius.Small.value))
        )
        Spacer(modifier = Modifier.size(WooPosSpacing.Large.value))
        WooPosShimmerBox(
            modifier = Modifier
                .size(56.dp.toAdaptiveIconSize())
                .clip(RoundedCornerShape(WooPosCornerRadius.Small.value))
        )
        Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value)
        ) {
            WooPosShimmerText(
                text = "Product item name placeholder",
                style = WooPosTypography.BodyLarge.style,
                fontWeight = FontWeight.Bold,
            )
            WooPosShimmerText(
                text = "$18.00",
                style = WooPosTypography.BodyMedium.style,
            )
        }
    }
}

@Composable
private fun ErrorContent(
    errorState: WooPosRefundState.Error,
    modifier: Modifier = Modifier,
) {
    val title = when (errorState.errorType) {
        WooPosRefundState.Error.ErrorType.Loading ->
            stringResource(R.string.woopos_refund_loading_error_title)
        WooPosRefundState.Error.ErrorType.Processing ->
            stringResource(R.string.woopos_refund_creating_error_title)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                modifier = Modifier.size(WooPosStatusIconSize.FullScreen.value),
                imageVector = com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons.ErrorX,
                contentDescription = stringResource(id = R.string.woopos_error_icon_content_description),
                tint = WooPosTheme.colors.unspecified,
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))

            WooPosText(
                text = title,
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

            WooPosText(
                text = errorState.message.ifBlank {
                    stringResource(R.string.woopos_refund_error_subtitle)
                },
                style = WooPosTypography.BodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun NoItemsContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_orders_no_items_available_for_refund),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RefundSuccessContent(
    state: WooPosRefundState.RefundSuccess,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WooPosSuccessCheckmark(
            contentDescription = stringResource(R.string.woopos_orders_refund_complete),
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.XXXLarge.value))

        WooPosText(
            text = stringResource(R.string.woopos_orders_refund_complete),
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))

        WooPosText(
            text = stringResource(
                R.string.woopos_orders_refund_success_message,
                state.refundedAmount,
                state.paymentMethod
            ),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        if (state.receiptSentMessage != null) {
            Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))

            WooPosText(
                text = state.receiptSentMessage,
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SelectItemsContent(
    state: WooPosRefundState,
    onEvent: (WooPosRefundUIEvent) -> Unit,
    modifier: Modifier = Modifier,
    disableItemSelection: Boolean = false,
) {
    val contentState = state as? WooPosRefundState.Content
    val isLoading = state is WooPosRefundState.Loading

    Column(modifier = modifier.fillMaxSize()) {
        if (!isLoading) {
            ItemsHeaderRow(
                allItemsSelected = contentState?.allItemsSelected ?: false,
                selectedCount = contentState?.selectedItemIds?.size ?: 0,
                onSelectAllToggled = { onEvent(WooPosRefundUIEvent.SelectAllToggled) },
                enabled = !disableItemSelection,
            )
            Divider()
        }

        if (isLoading) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = WooPosSpacing.Medium.value),
                verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
            ) {
                repeat(4) { index ->
                    ShimmerItemRow()
                    if (index < 3) {
                        Divider()
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .padding(vertical = WooPosSpacing.Medium.value),
                verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value)
            ) {
                itemsIndexed(contentState?.refundableItems ?: emptyList()) { index, item ->
                    RefundableItemRow(
                        item = item,
                        isSelected = item.uniqueId in (contentState?.selectedItemIds ?: emptySet()),
                        onItemClick = { onEvent(WooPosRefundUIEvent.ItemSelectionToggled(item.uniqueId)) },
                        enabled = !disableItemSelection,
                    )
                    if (index < (contentState?.refundableItems?.lastIndex ?: 0)) {
                        Divider()
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemsHeaderRow(
    allItemsSelected: Boolean,
    selectedCount: Int,
    onSelectAllToggled: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val selectAllContentDescription = stringResource(R.string.order_refunds_items_select_all)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = WooPosSpacing.Medium.value)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSelectAllToggled
                    )
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = allItemsSelected,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier
                .size(WooPosIconSize.Medium.value)
                .semantics {
                    contentDescription = selectAllContentDescription
                },
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                checkmarkColor = MaterialTheme.colorScheme.onPrimary
            )
        )
        Spacer(modifier = Modifier.width(WooPosSpacing.Large.value))
        val selectAllLabel = @Composable {
            WooPosText(
                text = stringResource(R.string.woopos_orders_select_all_items),
                style = WooPosTypography.Caption,
                fontWeight = FontWeight.Bold,
                color = WooPosTheme.colors.onSurfaceVariantHighest
            )
        }
        val selectedCountLabel = @Composable {
            WooPosText(
                text = stringResource(R.string.woopos_orders_items_selected_count, selectedCount),
                style = WooPosTypography.Caption,
                fontWeight = FontWeight.Normal,
                color = WooPosTheme.colors.onSurfaceVariantLowest
            )
        }
        if (currentWooPosBreakpoint() == WooPosBreakpoint.Phone) {
            Column {
                selectAllLabel()
                selectedCountLabel()
            }
        } else {
            Row {
                selectAllLabel()
                Spacer(modifier = Modifier.width(WooPosSpacing.XSmall.value))
                selectedCountLabel()
            }
        }
    }
}

@Composable
private fun RefundableItemRow(
    item: WooPosRefundableItem,
    isSelected: Boolean,
    onItemClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = WooPosSpacing.XSmall.value)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onItemClick
                    )
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onItemClick() },
            enabled = enabled,
            modifier = Modifier
                .size(WooPosIconSize.Medium.value)
                .semantics {
                    contentDescription = item.name
                },
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                checkmarkColor = MaterialTheme.colorScheme.onPrimary
            )
        )
        Spacer(modifier = Modifier.size(WooPosSpacing.Large.value))

        if (item.isLumpSum) {
            WooPosCustomAmountTileAvatar(name = item.name)
        } else {
            WooPosItemImage(
                modifier = Modifier
                    .size(WooPosComponentSize.XSmall.value)
                    .clip(RoundedCornerShape(WooPosCornerRadius.Small.value)),
                imageUrl = null,
                placeholderIcon = ImageVector.vectorResource(R.drawable.ic_inventory_2_24dp),
                placeholderIconSize = WooPosIconSize.Small.value
            )
        }
        Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

        Column(
            modifier = Modifier.weight(1f),
        ) {
            WooPosText(
                text = item.name,
                style = WooPosTypography.BodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            WooPosText(
                text = item.formattedUnitPrice,
                style = WooPosTypography.BodyMedium,
                color = WooPosTheme.colors.onSurfaceVariantHighest
            )
        }
    }
}

@Composable
private fun ReviewRefundContent(
    state: WooPosRefundState.Content,
    onEditReason: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowModifier = Modifier.padding(horizontal = WooPosSpacing.Small.value)
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value)
        ) {
            ReviewSummaryRow(
                label = pluralStringResource(
                    R.plurals.woopos_orders_items_subtotal_count_plural,
                    state.itemsCount,
                    state.itemsCount
                ),
                value = state.formattedSubtotal,
                isTotal = false,
                modifier = rowModifier,
            )
            ReviewSummaryRow(
                label = stringResource(R.string.taxes),
                value = state.formattedTaxes,
                isTotal = false,
                modifier = rowModifier,
            )

            Divider(modifier = rowModifier)

            Column(
                modifier = rowModifier,
                verticalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value)
            ) {
                ReviewSummaryRow(
                    label = stringResource(R.string.woopos_orders_refund_total),
                    value = state.formattedTotal,
                    isTotal = true
                )
                WooPosText(
                    text = stringResource(R.string.woopos_orders_via_payment_method, state.paymentMethod),
                    style = WooPosTypography.BodyMedium,
                    fontWeight = FontWeight.Normal,
                    color = WooPosTheme.colors.onSurfaceVariantHighest
                )
            }

            Divider(modifier = rowModifier)

            val editReasonText = stringResource(R.string.woopos_orders_edit_reason)
            Column(
                verticalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WooPosCornerRadius.Medium.value))
                    .clickable(onClick = onEditReason)
                    .padding(horizontal = WooPosSpacing.Small.value, vertical = WooPosSpacing.Medium.value)
                    .semantics {
                        contentDescription = editReasonText
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WooPosText(
                        text = stringResource(R.string.woopos_orders_refund_reason),
                        style = WooPosTypography.BodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    WooPosText(
                        text = editReasonText,
                        style = WooPosTypography.BodyMedium,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (state.refundReason.isNotBlank()) {
                    WooPosText(
                        text = state.refundReason,
                        style = WooPosTypography.BodyMedium,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = WooPosTheme.colors.onSurfaceVariantHighest
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewSummaryRow(
    label: String,
    value: String,
    isTotal: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        WooPosText(
            text = label,
            style = if (isTotal) WooPosTypography.BodyLarge else WooPosTypography.BodyMedium,
            fontWeight = if (isTotal) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
        WooPosText(
            text = value,
            style = if (isTotal) WooPosTypography.BodyLarge else WooPosTypography.BodyMedium,
            fontWeight = if (isTotal) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun Divider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        color = WooPosTheme.colors.outlineVariant,
        thickness = 0.25.dp
    )
}

@Composable
private fun ConfirmRefundContent(
    state: WooPosRefundState.Content,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_orders_confirm_refund_title, state.formattedTotal),
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))

        WooPosText(
            text = stringResource(
                R.string.woopos_orders_confirm_refund_message,
                state.formattedTotal,
                state.paymentMethod
            ),
            style = WooPosTypography.BodyLarge,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RefundReaderContent(
    state: WooPosRefundState.Content,
    modifier: Modifier = Modifier,
) {
    val (title, subtitle) = when (val step = state.step) {
        WooPosRefundState.Content.RefundStep.PreparingReader ->
            stringResource(R.string.woopos_refund_reader_preparing_title) to
                stringResource(R.string.woopos_refund_reader_preparing_subtitle)
        is WooPosRefundState.Content.RefundStep.ReadyForRefund -> {
            val subtitle = step.cardReaderHint
                ?.let { stringResource(it) }
                ?: stringResource(R.string.woopos_refund_reader_ready_subtitle)
            stringResource(R.string.woopos_refund_reader_ready_title) to subtitle
        }
        WooPosRefundState.Content.RefundStep.ProcessingRefund ->
            stringResource(R.string.woopos_refund_reader_processing_title) to state.formattedTotal
        WooPosRefundState.Content.RefundStep.NotifyingStore ->
            stringResource(R.string.woopos_refund_notifying_store_title) to
                stringResource(R.string.woopos_refund_notifying_store_subtitle)
        WooPosRefundState.Content.RefundStep.SelectItems,
        WooPosRefundState.Content.RefundStep.ReviewRefund,
        WooPosRefundState.Content.RefundStep.ConfirmRefund,
        WooPosRefundState.Content.RefundStep.ReaderDisconnected,
        WooPosRefundState.Content.RefundStep.Processing -> return
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        WooPosCircularLoadingIndicator(modifier = Modifier.size(WooPosComponentSize.XLarge.value))

        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))

        WooPosText(
            text = title,
            style = WooPosTypography.BodyLarge,
            color = WooPosTheme.colors.onSurfaceVariantHighest,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        WooPosText(
            text = subtitle,
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RefundReaderDisconnectedContent(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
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
            text = stringResource(R.string.woopos_refund_reader_not_connected_title),
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        WooPosText(
            text = stringResource(R.string.woopos_refund_reader_not_connected_subtitle),
            style = WooPosTypography.BodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@WooPosPreview
@Composable
fun SelectItemsContentPreview() {
    val sampleItems = listOf(
        WooPosRefundableItem(
            orderItemId = 1,
            productId = 100,
            variationId = 0,
            name = "Cup",
            unitPrice = BigDecimal("18.00"),
            unitTax = BigDecimal("1.80"),
            formattedUnitPrice = "$18.00",
            formattedUnitTax = "$1.80",
            rowIndex = 0
        ),
        WooPosRefundableItem(
            orderItemId = 2,
            productId = 200,
            variationId = 0,
            name = "Coffee Storage Container",
            unitPrice = BigDecimal("30.00"),
            unitTax = BigDecimal("3.00"),
            formattedUnitPrice = "$30.00",
            formattedUnitTax = "$3.00",
            rowIndex = 0
        ),
        WooPosRefundableItem(
            orderItemId = 3,
            productId = 300,
            variationId = 0,
            name = "Enamel Mug",
            unitPrice = BigDecimal("8.50"),
            unitTax = BigDecimal("0.85"),
            formattedUnitPrice = "$8.50",
            formattedUnitTax = "$0.85",
            rowIndex = 0
        )
    )

    val state = WooPosRefundState.Content(
        orderId = 123,
        orderNumber = "#123",
        currency = "USD",
        refundableItems = sampleItems,
        selectedItemIds = sampleItems.map { it.uniqueId }.toSet(),
        allItemsSelected = true,
        itemsCount = 3,
        subtotal = BigDecimal("57.00"),
        taxes = BigDecimal("5.65"),
        total = BigDecimal("62.65"),
        formattedSubtotal = "$57.00",
        formattedTaxes = "$5.65",
        formattedTotal = "$62.65",
        paymentMethod = "payment card ••••1456",
        step = WooPosRefundState.Content.RefundStep.SelectItems
    )

    WooPosTheme {
        SelectItemsContent(
            state = state,
            onEvent = {},
        )
    }
}

@WooPosPreview
@Composable
fun ReviewRefundContentPreview() {
    val sampleItems = listOf(
        WooPosRefundableItem(
            orderItemId = 1,
            productId = 100,
            variationId = 0,
            name = "Cup",
            unitPrice = BigDecimal("18.00"),
            unitTax = BigDecimal("1.80"),
            formattedUnitPrice = "$18.00",
            formattedUnitTax = "$1.80",
            rowIndex = 0
        ),
        WooPosRefundableItem(
            orderItemId = 2,
            productId = 200,
            variationId = 0,
            name = "Coffee Storage Container",
            unitPrice = BigDecimal("30.00"),
            unitTax = BigDecimal("3.00"),
            formattedUnitPrice = "$30.00",
            formattedUnitTax = "$3.00",
            rowIndex = 0
        ),
        WooPosRefundableItem(
            orderItemId = 3,
            productId = 300,
            variationId = 0,
            name = "Enamel Mug",
            unitPrice = BigDecimal("8.50"),
            unitTax = BigDecimal("0.85"),
            formattedUnitPrice = "$8.50",
            formattedUnitTax = "$0.85",
            rowIndex = 0
        )
    )

    val state = WooPosRefundState.Content(
        orderId = 123,
        orderNumber = "#123",
        currency = "USD",
        refundableItems = sampleItems,
        selectedItemIds = sampleItems.map { it.uniqueId }.toSet(),
        allItemsSelected = true,
        itemsCount = 3,
        subtotal = BigDecimal("57.00"),
        taxes = BigDecimal("5.65"),
        total = BigDecimal("62.65"),
        formattedSubtotal = "$57.00",
        formattedTaxes = "$5.65",
        formattedTotal = "$62.65",
        paymentMethod = "payment card ••••1456",
        step = WooPosRefundState.Content.RefundStep.ReviewRefund
    )

    WooPosTheme {
        ReviewRefundContent(
            state = state,
            onEditReason = {}
        )
    }
}

@WooPosPreview
@Composable
fun ConfirmRefundContentPreview() {
    val sampleItems = listOf(
        WooPosRefundableItem(
            orderItemId = 1,
            productId = 100,
            variationId = 0,
            name = "Cup",
            unitPrice = BigDecimal("18.00"),
            unitTax = BigDecimal("1.80"),
            formattedUnitPrice = "$18.00",
            formattedUnitTax = "$1.80",
            rowIndex = 0
        ),
        WooPosRefundableItem(
            orderItemId = 2,
            productId = 200,
            variationId = 0,
            name = "Coffee Storage Container",
            unitPrice = BigDecimal("30.00"),
            unitTax = BigDecimal("3.00"),
            formattedUnitPrice = "$30.00",
            formattedUnitTax = "$3.00",
            rowIndex = 0
        ),
        WooPosRefundableItem(
            orderItemId = 3,
            productId = 300,
            variationId = 0,
            name = "Enamel Mug",
            unitPrice = BigDecimal("8.50"),
            unitTax = BigDecimal("0.85"),
            formattedUnitPrice = "$8.50",
            formattedUnitTax = "$0.85",
            rowIndex = 0
        )
    )

    val state = WooPosRefundState.Content(
        orderId = 123,
        orderNumber = "#123",
        currency = "USD",
        refundableItems = sampleItems,
        selectedItemIds = sampleItems.map { it.uniqueId }.toSet(),
        allItemsSelected = true,
        itemsCount = 3,
        subtotal = BigDecimal("57.00"),
        taxes = BigDecimal("5.65"),
        total = BigDecimal("62.65"),
        formattedSubtotal = "$57.00",
        formattedTaxes = "$5.65",
        formattedTotal = "$62.65",
        paymentMethod = "payment card ••••1456",
        step = WooPosRefundState.Content.RefundStep.ConfirmRefund
    )

    WooPosTheme {
        ConfirmRefundContent(
            state = state,
        )
    }
}

@WooPosPreview
@Composable
fun RefundSuccessContentPreview() {
    val state = WooPosRefundState.RefundSuccess(
        orderId = 123,
        orderNumber = "#123",
        refundedAmount = "$62.65",
        paymentMethod = "payment card ••••1456"
    )

    WooPosTheme {
        RefundSuccessContent(
            state = state,
        )
    }
}
