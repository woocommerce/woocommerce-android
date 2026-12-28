package com.woocommerce.android.ui.woopos.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionDialog
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderUpdateDialog
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosListDetailLayout
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosListDetailMode
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosListDetailPane
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosToolbar
import com.woocommerce.android.ui.woopos.common.composeui.component.wooPosListDetailMode
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.rememberRetained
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

@Composable
fun WooPosSettingsScreen(onNavigationEvent: (WooPosNavigationEvent) -> Unit) {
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

    val listDetailMode = wooPosListDetailMode(state.visiblePane)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().then(
                if (approvalState != null) Modifier.clearAndSetSemantics {} else Modifier,
            ),
        ) {
            if (listDetailMode is WooPosListDetailMode.DualPane) {
                BackHandler { backHandler() }
            }

            WooPosSettingsContent(
                state = state,
                listDetailMode = listDetailMode,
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
        }
        WooPosApprovalDialog(approvalState, approval::onUIEvent)
    }
}

@Composable
private fun WooPosSettingsContent(
    state: WooPosSettingsState,
    listDetailMode: WooPosListDetailMode,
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
    val isSinglePane = listDetailMode is WooPosListDetailMode.SinglePane
    val handleDetailBack: () -> Unit = if (isSinglePane) {
        { if (state.canGoBack) onBack() else onDismissDetail() }
    } else {
        onBack
    }

    if (listDetailMode is WooPosListDetailMode.SinglePane) {
        BackHandler {
            when (listDetailMode.visiblePane) {
                WooPosListDetailPane.List -> onBackClicked()
                WooPosListDetailPane.Detail -> handleDetailBack()
            }
        }
    }

    WooPosListDetailLayout(
        mode = listDetailMode,
        modifier = Modifier.hiddenBehindSecurityModal(state.dialogState),
        list = {
            Column(modifier = Modifier.fillMaxSize()) {
                WooPosToolbar(
                    titleText = stringResource(R.string.woopos_settings_title),
                    onBackClicked = onBackClicked,
                )

                WooPosSettingsCategoriesPaneScreen(
                    selectedCategory = state.selectedCategory,
                    onCategorySelected = onCategorySelected,
                    showSelection = !isSinglePane,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = categoriesBottomPadding(listDetailMode))
                )
            }
        },
        detail = {
            WooPosSettingsDetailPaneScreen(
                state = state,
                onNavigate = onNavigate,
                onBack = handleDetailBack,
                onShowProductInfoDialog = onShowProductInfoDialog,
                onShowPinSetupDialog = onShowPinSetupDialog,
                onShowAppPinningGuide = onShowAppPinningGuide,
                onShowScanningSetupDialog = onShowScanningSetupDialog,
                onNavigationEvent = onNavigationEvent,
                listDetailMode = listDetailMode,
                modifier = Modifier.fillMaxSize(),
            )
        },
    )

    SettingsDialogs(
        dialogState = state.dialogState,
        onShowAppPinningGuide = onShowAppPinningGuide,
        onShowAppPinningGuideSlide = onShowAppPinningGuideSlide,
        onRetrySync = onRetrySync,
        onDismissDialog = onDismissDialog,
    )
}

@Composable
private fun categoriesBottomPadding(mode: WooPosListDetailMode): Dp =
    when (mode) {
        is WooPosListDetailMode.SinglePane -> WooPosSpacing.Medium.value
        WooPosListDetailMode.DualPane -> WooPosSpacing.None.value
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

    val shownSyncError = rememberRetained(dialogState as? WooPosSettingsDialogState.SyncErrorDialog)
    WooPosSyncErrorDialog(
        isVisible = dialogState is WooPosSettingsDialogState.SyncErrorDialog,
        isServerPermissionsError = shownSyncError?.isServerPermissionsError == true,
        onRetry = onRetrySync,
        onDismissRequest = onDismissDialog
    )

    WooPosCardReaderConnectionDialog(
        isVisible = dialogState is WooPosSettingsDialogState.CardReaderConnectionDialog,
        onDismiss = onDismissDialog,
        onConnectionSuccess = onDismissDialog
    )

    WooPosCardReaderUpdateDialog(
        isVisible = dialogState is WooPosSettingsDialogState.CardReaderUpdateDialog,
        onDismiss = onDismissDialog,
        onUpdateComplete = onDismissDialog
    )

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

@Composable
private fun PreviewSettingsList(state: WooPosSettingsState, mode: WooPosListDetailMode) {
    Column(modifier = Modifier.fillMaxSize()) {
        WooPosToolbar(
            titleText = stringResource(R.string.woopos_settings_title),
            onBackClicked = {},
        )

        WooPosSettingsCategoriesPaneScreenContent(
            scrollableCategories = previewScrollableCategories,
            fixedCategories = previewFixedCategories,
            selectedCategory = state.selectedCategory,
            onCategorySelected = {},
            showSelection = mode is WooPosListDetailMode.DualPane,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = categoriesBottomPadding(mode))
        )
    }
}

@Composable
private fun PreviewSettingsDetail(state: WooPosSettingsState, onBackClicked: (() -> Unit)?) {
    Column(modifier = Modifier.fillMaxSize()) {
        WooPosToolbar(
            modifier = Modifier
                .padding(
                    top = WooPosSpacing.None.value,
                    start = WooPosSpacing.Medium.value,
                    end = WooPosSpacing.Medium.value,
                ),
            titleText = stringResource(state.currentDestination.titleRes),
            onBackClicked = onBackClicked,
            titleStyle = WooPosTypography.Heading,
            titleFontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.size(WooPosSpacing.Medium.value))

        Box(modifier = Modifier.fillMaxSize())
    }
}

@WooPosPreview
@Composable
fun WooPosSettingsScreenPreview() {
    val state = WooPosSettingsState()
    WooPosTheme {
        val mode = WooPosListDetailMode.DualPane
        WooPosListDetailLayout(
            mode = mode,
            list = { PreviewSettingsList(state = state, mode = mode) },
            detail = { PreviewSettingsDetail(state = state, onBackClicked = null) },
        )
    }
}

@WooPosPreview
@Composable
fun WooPosSettingsPhoneScreenPreview() {
    val state = WooPosSettingsState()
    WooPosTheme {
        val mode = WooPosListDetailMode.SinglePane(state.visiblePane)
        WooPosListDetailLayout(
            mode = mode,
            list = { PreviewSettingsList(state = state, mode = mode) },
            detail = { PreviewSettingsDetail(state = state, onBackClicked = {}) },
        )
    }
}

@WooPosPreview
@Composable
fun WooPosSettingsPhoneDetailScreenPreview() {
    val state = WooPosSettingsState(
        selectedCategory = WooPosSettingsCategory.HARDWARE,
        currentDestination = WooPosSettingsDetailDestination.Hardware.Overview,
        showingDetail = true,
    )
    WooPosTheme {
        val mode = WooPosListDetailMode.SinglePane(state.visiblePane)
        WooPosListDetailLayout(
            mode = mode,
            list = { PreviewSettingsList(state = state, mode = mode) },
            detail = { PreviewSettingsDetail(state = state, onBackClicked = {}) },
        )
    }
}
