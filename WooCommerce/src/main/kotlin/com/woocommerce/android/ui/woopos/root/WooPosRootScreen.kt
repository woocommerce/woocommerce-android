package com.woocommerce.android.ui.woopos.root

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.woocommerce.android.ui.login.LoginActivity
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWindow
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosExitConfirmationDialog
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.home.LocalWooPosHomeBarcodeInputBlocked
import com.woocommerce.android.ui.woopos.home.WooPosHomeState
import com.woocommerce.android.ui.woopos.home.WooPosHomeUIEvent
import com.woocommerce.android.ui.woopos.home.WooPosHomeViewModel
import com.woocommerce.android.ui.woopos.orders.details.refund.REFUND_REASON_ROUTE
import com.woocommerce.android.ui.woopos.roles.approval.LocalWooPosRequestApproval
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalDialog
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalViewModel
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminderDialog
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminderViewModel
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenDialog
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenUIEvent
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenViewModel
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.root.navigation.WooPosRootHost
import com.woocommerce.android.ui.woopos.root.navigation.handleNavigationEvent
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategory
import com.woocommerce.android.ui.woopos.settings.closeWebPageOnLock
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.isWooPosAppPinned
import com.woocommerce.android.ui.woopos.settings.navigateToSettingsScreen
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.SecurityOpenSource
import org.wordpress.android.login.LoginMode

val LocalWooPosLocked = compositionLocalOf { false }

@Composable
fun WooPosRootScreen(
    modifier: Modifier = Modifier,
    lockViewModel: WooPosLockScreenViewModel = hiltViewModel(),
    onRestoredScreenPlaced: (() -> Unit)? = null,
) {
    val lockState by lockViewModel.state.collectAsState()
    val activity = LocalActivity.current
    LaunchedEffect(lockViewModel) {
        lockViewModel.signedOut.collect { activity?.openLogin() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START, ProcessLifecycleOwner.get()) { lockViewModel.onAppForegrounded() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, ProcessLifecycleOwner.get()) { lockViewModel.onAppBackgrounded() }

    var awaitingRestoredScreen by remember { mutableStateOf(onRestoredScreenPlaced != null) }
    val pinStateLoading = lockState.status == WooPosPINEntryStatus.Initializing ||
        lockState.status == WooPosPINEntryStatus.Checking
    if (awaitingRestoredScreen && pinStateLoading) return
    val readyModifier = if (awaitingRestoredScreen) {
        Modifier.onGloballyPositioned {
            awaitingRestoredScreen = false
            onRestoredScreenPlaced?.invoke()
        }
    } else {
        Modifier
    }

    WooPosRootScreen(
        state = lockState,
        onUIEvent = lockViewModel::onUIEvent,
        modifier = if (lockState.isLocked) modifier else modifier.then(readyModifier),
        lockModifier = if (lockState.isLocked) readyModifier else Modifier,
        animateLockIntro = !awaitingRestoredScreen,
    ) {
        WooPosContent(isLocked = { lockViewModel.state.value.isLocked })
    }
}

@Composable
private fun WooPosContent(
    isLocked: () -> Boolean,
    approvalViewModel: WooPosApprovalViewModel = hiltViewModel(),
    pinResetReminderViewModel: WooPosPINResetReminderViewModel = hiltViewModel(),
) {
    val rootController = rememberNavController()
    val activity = LocalActivity.current as WooPosActivity
    val homeViewModel: WooPosHomeViewModel = hiltViewModel()
    val approvalState by approvalViewModel.state.collectAsState()
    val locked = LocalWooPosLocked.current
    val hasPendingEntry = activity.pendingEntry.target != null

    LaunchedEffect(locked) {
        if (locked) {
            rootController.closeWebPageOnLock()
            if (rootController.currentDestination?.route == REFUND_REASON_ROUTE) rootController.popBackStack()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { approvalViewModel.dismiss() }
    DisposableEffect(rootController, approvalViewModel) {
        val listener = NavController.OnDestinationChangedListener { _, _, _ -> approvalViewModel.dismiss() }
        rootController.addOnDestinationChangedListener(listener)
        onDispose {
            rootController.removeOnDestinationChangedListener(listener)
            approvalViewModel.dismiss()
        }
    }

    BackHandler {
        approvalViewModel.requestApproval(WooPosApprovalAction.Exit, activity::finishAuthorizedExit)
    }
    WooPosRootPINResetReminder(
        rootController = rootController,
        homeViewModel = homeViewModel,
        viewModel = pinResetReminderViewModel,
        hasBlockingDialog = approvalState != null || hasPendingEntry,
    ) { isReminderVisible ->
        CompositionLocalProvider(
            LocalWooPosHomeBarcodeInputBlocked provides (isReminderVisible || hasPendingEntry || approvalState != null),
            LocalWooPosRequestApproval provides { action, perform ->
                approvalViewModel.requestApproval(action, perform)
            },
        ) {
            WooPosRootHost(
                modifier = Modifier.fillMaxSize(),
                rootController = rootController,
                homeViewModel = homeViewModel,
                onNavigationEvent = { event ->
                    rootController.handleNavigationEvent(event, isLocked = isLocked()) { exit ->
                        approvalViewModel.requestExit(
                            event = exit,
                            onExitFromHome = {
                                if (!activity.isFinishing) {
                                    homeViewModel.onExitConfirmed()
                                    activity.finishAuthorizedExit()
                                }
                            },
                            onExit = activity::finishAuthorizedExit,
                        )
                    }
                }
            )
            WooPosRootExitConfirmation(activity, homeViewModel, approvalViewModel::requestApproval)
        }
        if (!locked) {
            WooPosApprovalDialog(approvalState, approvalViewModel::onUIEvent)
        }
    }
}

@Composable
private fun WooPosRootExitConfirmation(
    activity: WooPosActivity,
    homeViewModel: WooPosHomeViewModel,
    requestApproval: (WooPosApprovalAction, () -> Unit, () -> Unit) -> Unit,
) {
    val homeState by homeViewModel.state.collectAsState()
    val fromHome = homeState.dialogState == WooPosHomeState.DialogState.ExitConfirmationDialog
    val pending = activity.pendingEntry
    val dismissHome = {
        if (fromHome) homeViewModel.onUIEvent(WooPosHomeUIEvent.ExitConfirmationDialogDismissed)
    }
    if (!fromHome && pending.target == null) return
    val dismiss = {
        pending.dismiss()
        dismissHome()
    }
    WooPosDialogWindow(onDismissRequest = dismiss) {
        WooPosExitConfirmationDialog(
            isVisible = true,
            title = stringResource(id = WooPosHomeState.DialogState.ExitConfirmationDialog.title),
            message = stringResource(id = WooPosHomeState.DialogState.ExitConfirmationDialog.message),
            dismissButtonText = stringResource(id = WooPosHomeState.DialogState.ExitConfirmationDialog.confirmButton),
            onDismissRequest = dismiss,
            onExit = {
                if (pending.target != null) {
                    dismissHome()
                    pending.confirm(requestApproval) { target ->
                        homeViewModel.onExitConfirmed()
                        activity.finishAuthorizedExit(target)
                    }
                } else if (fromHome) {
                    homeViewModel.onUIEvent(WooPosHomeUIEvent.ExitPosClicked)
                }
            }
        )
    }
}

@Composable
internal fun WooPosRootScreen(
    state: WooPosLockScreenState,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
    modifier: Modifier = Modifier,
    lockModifier: Modifier = Modifier,
    animateLockIntro: Boolean = true,
    content: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.surfaceBright
    val protection = if (state.isLocked) {
        Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
    } else {
        Modifier
    }
    Box(
        modifier.fillMaxSize()
            .then(protection)
            .onPreviewKeyEvent { state.isLocked }
            .drawWithContent {
                drawContent()
                if (state.isLocked) drawRect(background)
            }
    ) {
        CompositionLocalProvider(LocalWooPosLocked provides state.isLocked) { content() }
    }
    WooPosLockScreenDialog(
        state = state,
        modifier = lockModifier,
        animateIntro = animateLockIntro,
        onUIEvent = onUIEvent,
    )
}

@Composable
private fun WooPosRootPINResetReminder(
    rootController: NavHostController,
    homeViewModel: WooPosHomeViewModel,
    viewModel: WooPosPINResetReminderViewModel,
    hasBlockingDialog: Boolean,
    content: @Composable (isReminderVisible: Boolean) -> Unit,
) {
    val entry by rootController.currentBackStackEntryAsState()
    val lifecycleState = entry?.lifecycle?.currentStateFlow?.collectAsState()?.value
    val homeState by homeViewModel.state.collectAsState()
    val presentation by viewModel.state.collectAsState()
    val host = WooPosPINResetReminderViewModel.Host(
        isWindowFocused = LocalWindowInfo.current.isWindowFocused,
        isHomeResumed = entry?.destination?.route == HOME_ROUTE && lifecycleState == Lifecycle.State.RESUMED,
        isShowingProducts = homeState.screenPositionState == WooPosHomeState.ScreenPositionState.Products,
        hasOpenDialog = hasBlockingDialog || homeState.dialogState != WooPosHomeState.DialogState.Hidden,
    )
    SideEffect { viewModel.onHostChanged(host) }
    val isVisible = host.canPresent && presentation.isVisible
    content(isVisible)
    WooPosPINResetReminderDialog(
        isVisible = isVisible,
        onShown = viewModel::onShown,
        onDismissRequest = { viewModel.acknowledge() },
        onConfirm = {
            if (viewModel.acknowledge()) {
                rootController.navigateToSettingsScreen(
                    WooPosSettingsCategory.SECURITY,
                    SecurityOpenSource.RECOVERY_REMINDER
                )
            }
        },
    )
}

private fun Activity.openLogin() {
    if (isWooPosAppPinned(getSystemService(ActivityManager::class.java)?.lockTaskModeState)) {
        // Android blocks clearing a pinned task. MainActivity can route to login in the existing task.
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
        return
    }
    startActivity(
        Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            LoginMode.WOO_LOGIN_MODE.putInto(this)
        }
    )
    finish()
}

@WooPosPreview
@Composable
fun PreviewWooPosRootScreen() {
    WooPosTheme { WooPosRootScreen() }
}
