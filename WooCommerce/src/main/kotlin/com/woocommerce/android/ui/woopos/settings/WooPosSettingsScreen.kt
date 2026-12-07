package com.woocommerce.android.ui.woopos.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionDialog
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderUpdateDialog
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosToolbar
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosReceiptPrinterSetupDialog
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalDialog
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalViewModel
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.scanningsetup.WooPosScanningSetupDialog
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategoriesPaneScreen
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategoriesPaneScreenContent
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategory
import com.woocommerce.android.ui.woopos.settings.details.WooPosSettingsDetailPaneScreen
import com.woocommerce.android.ui.woopos.settings.details.localcatalog.WooPosSyncErrorDialog
import com.woocommerce.android.ui.woopos.settings.details.security.SECURITY_APPROVAL_VIEW_MODEL_KEY
import com.woocommerce.android.ui.woopos.settings.details.security.WooPosSettingsSecurityPINSetupDialog
import com.woocommerce.android.ui.woopos.settings.details.security.WooPosSettingsSecurityPINSetupState
import com.woocommerce.android.ui.woopos.settings.details.security.WooPosSettingsSecurityPINSetupViewModel
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideDialog
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide
import com.woocommerce.android.ui.woopos.settings.productinfo.WooPosSettingsProductInfoDialog
import com.woocommerce.android.ui.woopos.settings.productinfo.WooPosSettingsProductInfoDialogState
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.ReceiptPrinterSetupSource
import com.woocommerce.android.ui.woopos.util.ext.isWooPosPhoneLayout

@Composable
fun WooPosSettingsScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    onKeepBehindLockChanged: (Boolean) -> Unit = {},
) {
    val containerViewModel: WooPosSettingsViewModel = hiltViewModel()
    val state by containerViewModel.state.collectAsState()
    val approval: WooPosApprovalViewModel = hiltViewModel(key = SECURITY_APPROVAL_VIEW_MODEL_KEY)
    val approvalState by approval.state.collectAsState()

    LaunchedEffect(Unit) {
        containerViewModel.onSettingsOpened()
    }

    val backHandler = {
        containerViewModel.onSettingsClosed()
        onNavigationEvent(WooPosNavigationEvent.GoBack)
    }

    val keepBehindLock = state.dialogState.keepsSettingsBehindLock
    SideEffect { onKeepBehindLockChanged(keepBehindLock) }
    LaunchedEffect(containerViewModel) {
        containerViewModel.closeRequested.collect { backHandler() }
    }

    val isPhoneLayout = LocalContext.current.isWooPosPhoneLayout()

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().then(
                if (approvalState != null) Modifier.clearAndSetSemantics {} else Modifier,
            ),
        ) {
            if (isPhoneLayout) {
                WooPosSettingsPhoneContent(
                    state = state,
                    onBackClicked = backHandler,
                    onCategorySelected = containerViewModel::onCategorySelected,
                    onNavigate = containerViewModel::navigateToDetail,
                    onBack = containerViewModel::navigateBack,
                    onDismissDetail = containerViewModel::dismissDetail,
                    onShowProductInfoDialog = containerViewModel::showProductInfoDialog,
                    onShowPinSetupDialog = containerViewModel::showPinSetupDialog,
                    onShowAppPinningGuide = containerViewModel::showAppPinningGuide,
                    onShowAppPinningGuideSlide = containerViewModel::showAppPinningGuideSlide,
                    onShowScanningSetupDialog = containerViewModel::showScanningSetupDialog,
                    onRetrySync = containerViewModel::onRetrySyncFromDialogClicked,
                    onDismissDialog = containerViewModel::hideDialog,
                    onNavigationEvent = onNavigationEvent
                )
            } else {
                BackHandler { backHandler() }

                WooPosSettingsTabletContent(
                    state = state,
                    onBackClicked = backHandler,
                    onCategorySelected = containerViewModel::onCategorySelected,
                    onNavigate = containerViewModel::navigateToDetail,
                    onBack = containerViewModel::navigateBack,
                    onShowProductInfoDialog = containerViewModel::showProductInfoDialog,
                    onShowPinSetupDialog = containerViewModel::showPinSetupDialog,
                    onShowAppPinningGuide = containerViewModel::showAppPinningGuide,
                    onShowAppPinningGuideSlide = containerViewModel::showAppPinningGuideSlide,
                    onShowScanningSetupDialog = containerViewModel::showScanningSetupDialog,
                    onRetrySync = containerViewModel::onRetrySyncFromDialogClicked,
                    onDismissDialog = containerViewModel::hideDialog,
                    onNavigationEvent = onNavigationEvent
                )
            }
        }
        WooPosApprovalDialog(approvalState, approval::onUIEvent)
    }
}

@Composable
private fun WooPosSettingsPhoneContent(
    state: WooPosSettingsState,
    onBackClicked: () -> Unit,
    onCategorySelected: (WooPosSettingsCategory) -> Unit,
    onNavigate: (WooPosSettingsDetailDestination) -> Unit,
    onBack: () -> Unit,
    onDismissDetail: () -> Unit,
    onShowProductInfoDialog: () -> Unit,
    onShowPinSetupDialog: (WooPosLocalRole, Boolean) -> Unit,
    onShowAppPinningGuide: () -> Unit,
    onShowAppPinningGuideSlide: (WooPosAppPinningGuideSlide) -> Unit,
    onShowScanningSetupDialog: () -> Unit,
    onRetrySync: () -> Unit,
    onDismissDialog: () -> Unit,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    val handleDetailBack: () -> Unit = {
        if (state.canGoBack) onBack() else onDismissDetail()
    }

    BackHandler {
        if (state.showingDetail) handleDetailBack() else onBackClicked()
    }

    AnimatedContent(
        targetState = state.showingDetail,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "settings_phone_transition",
        modifier = Modifier.hiddenBehindSecurityModal(state.dialogState),
    ) { showingDetail ->
        if (!showingDetail) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceBright)
            ) {
                WooPosToolbar(
                    titleText = stringResource(R.string.woopos_settings_title),
                    onBackClicked = onBackClicked,
                )

                WooPosSettingsCategoriesPaneScreen(
                    selectedCategory = state.selectedCategory,
                    onCategorySelected = onCategorySelected,
                    showSelection = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = WooPosSpacing.Medium.value)
                )
            }
        } else {
            WooPosSettingsDetailPaneScreen(
                state = state,
                onNavigate = onNavigate,
                onBack = handleDetailBack,
                onShowProductInfoDialog = onShowProductInfoDialog,
                onShowPinSetupDialog = onShowPinSetupDialog,
                onShowAppPinningGuide = onShowAppPinningGuide,
                onShowScanningSetupDialog = onShowScanningSetupDialog,
                onNavigationEvent = onNavigationEvent,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface),
                showBackOnRoot = true,
                registerBackHandler = false,
            )
        }
    }

    SettingsDialogs(
        dialogState = state.dialogState,
        onShowAppPinningGuide = onShowAppPinningGuide,
        onShowAppPinningGuideSlide = onShowAppPinningGuideSlide,
        onRetrySync = onRetrySync,
        onDismissDialog = onDismissDialog,
    )
}

@Composable
private fun WooPosSettingsTabletContent(
    state: WooPosSettingsState,
    onBackClicked: () -> Unit,
    onCategorySelected: (WooPosSettingsCategory) -> Unit,
    onNavigate: (WooPosSettingsDetailDestination) -> Unit,
    onBack: () -> Unit,
    onShowProductInfoDialog: () -> Unit,
    onShowPinSetupDialog: (WooPosLocalRole, Boolean) -> Unit,
    onShowAppPinningGuide: () -> Unit,
    onShowAppPinningGuideSlide: (WooPosAppPinningGuideSlide) -> Unit,
    onShowScanningSetupDialog: () -> Unit,
    onRetrySync: () -> Unit,
    onDismissDialog: () -> Unit,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .hiddenBehindSecurityModal(state.dialogState)
    ) {
        Column(
            modifier = Modifier
                .weight(0.3f)
                .background(MaterialTheme.colorScheme.surfaceBright)
        ) {
            WooPosToolbar(
                titleText = stringResource(R.string.woopos_settings_title),
                onBackClicked = onBackClicked,
            )

            WooPosSettingsCategoriesPaneScreen(
                selectedCategory = state.selectedCategory,
                onCategorySelected = onCategorySelected,
                modifier = Modifier.fillMaxSize()
            )
        }

        WooPosSettingsDetailPaneScreen(
            state = state,
            onNavigate = onNavigate,
            onBack = onBack,
            onShowProductInfoDialog = onShowProductInfoDialog,
            onShowPinSetupDialog = onShowPinSetupDialog,
            onShowAppPinningGuide = onShowAppPinningGuide,
            onShowScanningSetupDialog = onShowScanningSetupDialog,
            onNavigationEvent = onNavigationEvent,
            modifier = Modifier
                .weight(0.7f)
                .background(MaterialTheme.colorScheme.surface)
        )
    }

    SettingsDialogs(
        dialogState = state.dialogState,
        onShowAppPinningGuide = onShowAppPinningGuide,
        onShowAppPinningGuideSlide = onShowAppPinningGuideSlide,
        onRetrySync = onRetrySync,
        onDismissDialog = onDismissDialog,
    )
}

/**
 * PIN setup and the App Pinning guide draw over Settings in the same window, so accessibility services must not
 * reach Settings behind them.
 */
private fun Modifier.hiddenBehindSecurityModal(dialogState: WooPosSettingsDialogState): Modifier =
    if (dialogState is WooPosSettingsDialogState.PinSetupDialog ||
        dialogState is WooPosSettingsDialogState.AppPinningGuideDialog
    ) {
        clearAndSetSemantics {}
    } else {
        this
    }

@Composable
private fun SettingsDialogs(
    dialogState: WooPosSettingsDialogState,
    onShowAppPinningGuide: () -> Unit,
    onShowAppPinningGuideSlide: (WooPosAppPinningGuideSlide) -> Unit,
    onRetrySync: () -> Unit,
    onDismissDialog: () -> Unit,
) {
    WooPosSettingsProductInfoDialog(
        state = WooPosSettingsProductInfoDialogState,
        isVisible = dialogState is WooPosSettingsDialogState.ProductsInfoDialog,
        onDismissRequest = onDismissDialog
    )

    val pinSetup: WooPosSettingsSecurityPINSetupViewModel = hiltViewModel()
    val pinSetupState by pinSetup.state.collectAsState()
    val editor = dialogState as? WooPosSettingsDialogState.PinSetupDialog
    val pinSetupRole = editor?.role
    LaunchedEffect(editor) {
        if (editor == null) pinSetup.reset()
    }
    val isPinSetupVisible = pinSetupRole != null &&
        (pinSetupState.role == pinSetupRole || pinSetupState == WooPosSettingsSecurityPINSetupState.AccessUnavailable)
    WooPosSettingsSecurityPINSetupDialog(
        state = pinSetupState,
        isVisible = isPinSetupVisible,
        onUIEvent = pinSetup::onUIEvent,
        onClose = onDismissDialog,
        onSetUpAppPinning = onShowAppPinningGuide,
    )

    WooPosAppPinningGuideDialog(
        slide = (dialogState as? WooPosSettingsDialogState.AppPinningGuideDialog)?.slide,
        onSlideChange = onShowAppPinningGuideSlide,
        onDismissRequest = onDismissDialog,
    )

    WooPosScanningSetupDialog(
        isVisible = dialogState is WooPosSettingsDialogState.ScanningSetupDialog,
        onDismissRequest = onDismissDialog
    )

    WooPosSyncErrorDialog(
        isVisible = dialogState is WooPosSettingsDialogState.SyncErrorDialog,
        isServerPermissionsError =
        (dialogState as? WooPosSettingsDialogState.SyncErrorDialog)?.isServerPermissionsError == true,
        onRetry = onRetrySync,
        onDismissRequest = onDismissDialog
    )

    if (dialogState is WooPosSettingsDialogState.CardReaderConnectionDialog) {
        WooPosCardReaderConnectionDialog(
            onDismiss = onDismissDialog,
            onConnectionSuccess = onDismissDialog
        )
    }

    if (dialogState is WooPosSettingsDialogState.CardReaderUpdateDialog) {
        WooPosCardReaderUpdateDialog(
            onDismiss = onDismissDialog,
            onUpdateComplete = onDismissDialog
        )
    }

    if (dialogState is WooPosSettingsDialogState.ReceiptPrinterSetupDialog) {
        WooPosReceiptPrinterSetupDialog(
            source = ReceiptPrinterSetupSource.SETTINGS,
            onDismiss = onDismissDialog,
            onConnectionSuccess = onDismissDialog
        )
    }
}

private val previewScrollableCategories = listOf(
    WooPosSettingsCategory.STORE,
    WooPosSettingsCategory.HARDWARE,
    WooPosSettingsCategory.PAYMENTS,
    WooPosSettingsCategory.LOCAL_CATALOG,
)

private val previewFixedCategories = listOf(WooPosSettingsCategory.HELP)

@WooPosPreview
@Composable
fun WooPosSettingsScreenPreview() {
    val state = WooPosSettingsState()
    WooPosTheme {
        Row(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .weight(0.3f)
                    .background(MaterialTheme.colorScheme.surfaceBright)
            ) {
                WooPosToolbar(
                    titleText = stringResource(R.string.woopos_settings_title),
                    onBackClicked = {},
                )

                WooPosSettingsCategoriesPaneScreenContent(
                    scrollableCategories = previewScrollableCategories,
                    fixedCategories = previewFixedCategories,
                    selectedCategory = state.selectedCategory,
                    onCategorySelected = {},
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .weight(0.7f)
                    .background(MaterialTheme.colorScheme.surface)
                    .fillMaxSize()
            ) {
                WooPosToolbar(
                    modifier = Modifier
                        .padding(
                            top = WooPosSpacing.None.value,
                            start = WooPosSpacing.Medium.value,
                            end = WooPosSpacing.Medium.value,
                        ),
                    titleText = stringResource(state.currentDestination.titleRes),
                    onBackClicked = null,
                    titleStyle = WooPosTypography.Heading,
                    titleFontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

                Box(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@WooPosPreview
@Composable
fun WooPosSettingsPhoneScreenPreview() {
    val state = WooPosSettingsState()
    WooPosTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceBright)
        ) {
            WooPosToolbar(
                titleText = stringResource(R.string.woopos_settings_title),
                onBackClicked = {},
            )

            WooPosSettingsCategoriesPaneScreenContent(
                scrollableCategories = previewScrollableCategories,
                fixedCategories = previewFixedCategories,
                selectedCategory = state.selectedCategory,
                onCategorySelected = {},
                showSelection = false,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = WooPosSpacing.Medium.value),
            )
        }
    }
}

@WooPosPreview
@Composable
fun WooPosSettingsPhoneDetailScreenPreview() {
    val state = WooPosSettingsState(
        selectedCategory = WooPosSettingsCategory.HARDWARE,
        currentDestination = WooPosSettingsDetailDestination.Hardware.Overview,
    )
    WooPosTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            WooPosToolbar(
                modifier = Modifier
                    .padding(
                        top = WooPosSpacing.None.value,
                        start = WooPosSpacing.Medium.value,
                        end = WooPosSpacing.Medium.value,
                    ),
                titleText = stringResource(state.currentDestination.titleRes),
                onBackClicked = {},
                titleStyle = WooPosTypography.Heading,
                titleFontWeight = FontWeight.Bold,
            )

            Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

            Box(modifier = Modifier.fillMaxSize())
        }
    }
}
