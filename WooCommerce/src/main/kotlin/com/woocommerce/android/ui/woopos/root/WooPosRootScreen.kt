package com.woocommerce.android.ui.woopos.root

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.home.WooPosHomeViewModel
import com.woocommerce.android.ui.woopos.roles.approval.LocalWooPosRequestApproval
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalDialog
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalViewModel
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenDialog
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenUIEvent
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenViewModel
import com.woocommerce.android.ui.woopos.root.navigation.WooPosRootHost
import com.woocommerce.android.ui.woopos.root.navigation.handleNavigationEvent
import com.woocommerce.android.ui.woopos.settings.closeSettingsOnLock

@Composable
fun WooPosRootScreen(
    modifier: Modifier = Modifier,
    lockViewModel: WooPosLockScreenViewModel = hiltViewModel(),
) {
    val lockState by lockViewModel.state.collectAsState()
    val hasOpenedPOS = rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_START, ProcessLifecycleOwner.get()) { lockViewModel.onAppForegrounded() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, ProcessLifecycleOwner.get()) { lockViewModel.onAppBackgrounded() }

    WooPosRootScreen(state = lockState, onUIEvent = lockViewModel::onUIEvent, modifier = modifier) {
        if (hasOpenedPOS.value || !lockState.isLocked) {
            SideEffect { hasOpenedPOS.value = true }
            WooPosContent(isLocked = { lockViewModel.state.value.isLocked })
        }
    }
}

@Composable
private fun WooPosContent(
    isLocked: () -> Boolean,
    approvalViewModel: WooPosApprovalViewModel = hiltViewModel(),
) {
    val rootController = rememberNavController()
    val activity = LocalActivity.current as WooPosActivity
    val homeViewModel: WooPosHomeViewModel = hiltViewModel()
    val approvalState by approvalViewModel.state.collectAsState()
    val locked = LocalWooPosLocked.current

    LaunchedEffect(locked) { if (locked) rootController.closeSettingsOnLock() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { approvalViewModel.dismiss() }
    DisposableEffect(rootController, approvalViewModel) {
        val listener = NavController.OnDestinationChangedListener { _, _, _ -> approvalViewModel.dismiss() }
        rootController.addOnDestinationChangedListener(listener)
        onDispose {
            rootController.removeOnDestinationChangedListener(listener)
            approvalViewModel.dismiss()
        }
    }

    // Gate the default Activity finish when no destination handles Back.
    BackHandler {
        approvalViewModel.requestApproval(WooPosApprovalAction.Exit) {
            activity.finishAuthorizedExit(returnToMain = true)
        }
    }
    CompositionLocalProvider(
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
                                activity.finishAuthorizedExit(returnToMain = true)
                            }
                        },
                        onExit = { activity.finishAuthorizedExit(returnToMain = true) },
                    )
                }
            }
        )
    }
    if (!locked) {
        WooPosApprovalDialog(approvalState, approvalViewModel::onUIEvent)
    }
}

@Composable
internal fun WooPosRootScreen(
    state: WooPosLockScreenState,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.surface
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
                // The Activity must stay opaque while Android recreates the separate lock dialog on rotation.
                if (state.isLocked) drawRect(background) else drawContent()
            }
    ) {
        CompositionLocalProvider(LocalWooPosLocked provides state.isLocked) { content() }
    }
    WooPosLockScreenDialog(state = state, onUIEvent = onUIEvent)
}

@WooPosPreview
@Composable
fun PreviewWooPosRootScreen() {
    WooPosTheme { WooPosRootScreen() }
}
