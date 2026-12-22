package com.woocommerce.android.ui.woopos.splash

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreenButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosLoadingScreen
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.onboarding.WooPosOnboardingGuideScreen
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent

@Composable
fun WooPosSplashScreen(onNavigationEvent: (WooPosNavigationEvent) -> Unit) {
    val viewModel: WooPosSplashViewModel = hiltViewModel()
    val state = viewModel.state.collectAsState()

    BackHandler {
        viewModel.onExitPosClicked()
        onNavigationEvent(WooPosNavigationEvent.BackFromSplashClicked)
    }

    when (val currentState = state.value) {
        is WooPosSplashState.Loading -> {
            WooPosLoadingScreen()
        }
        is WooPosSplashState.OnboardingGuide -> {
            WooPosOnboardingGuideScreen(
                onStartPos = viewModel::onOnboardingGuideCompleted,
                onExitPos = { onNavigationEvent(WooPosNavigationEvent.BackFromSplashClicked) },
            )
        }
        is WooPosSplashState.Syncing,
        is WooPosSplashState.SyncPreparing,
        is WooPosSplashState.SyncProgress -> {
            val progressText = when (currentState) {
                is WooPosSplashState.SyncPreparing ->
                    stringResource(R.string.woopos_home_syncing_catalog_preparing)
                is WooPosSplashState.SyncProgress ->
                    stringResource(
                        R.string.woopos_home_syncing_catalog_progress,
                        currentState.processed,
                        currentState.total
                    )
                else -> null
            }

            SyncingCatalog(
                progressText = progressText,
                onExitPosClicked = {
                    viewModel.onExitPosClicked()
                    onNavigationEvent(WooPosNavigationEvent.BackFromSplashClicked)
                }
            )
        }
        is WooPosSplashState.SyncFailed -> {
            SyncFailed(
                isServerPermissionsError = currentState.isServerPermissionsError,
                onRetryClicked = { viewModel.onRetrySync() },
                onContinueWithBasicSyncClicked = { viewModel.onContinueWithBasicSyncClicked() },
                onExitPosClicked = {
                    onNavigationEvent(WooPosNavigationEvent.BackFromSplashClicked)
                }
            )
        }
        is WooPosSplashState.Loaded,
        is WooPosSplashState.NotEligible -> {
            WooPosSplashNavigationEffect(currentState, onNavigationEvent)
        }
    }
}

@Composable
internal fun WooPosSplashNavigationEffect(
    state: WooPosSplashState,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    LaunchedEffect(state) {
        when (state) {
            is WooPosSplashState.Loaded -> onNavigationEvent(WooPosNavigationEvent.OpenHomeFromSplash)
            is WooPosSplashState.NotEligible ->
                onNavigationEvent(WooPosNavigationEvent.OpenEligibilityScreenFromSplash(state.reason))
            is WooPosSplashState.Loading,
            is WooPosSplashState.OnboardingGuide,
            is WooPosSplashState.Syncing,
            is WooPosSplashState.SyncPreparing,
            is WooPosSplashState.SyncProgress,
            is WooPosSplashState.SyncFailed -> Unit
        }
    }
}

@Suppress("WooPosDesignSystemTextUsageRule")
@Composable
private fun SyncingCatalog(
    progressText: String? = null,
    onExitPosClicked: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosCircularLoadingIndicator(
                modifier = Modifier.size(WooPosComponentSize.XLarge.value)
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
            Text(
                text = stringResource(R.string.woopos_home_syncing_catalog_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
            )
            if (progressText != null) {
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = WooPosTheme.colors.onSurfaceVariantLowest,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = WooPosSpacing.Small.value),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = WooPosSpacing.XLarge.value),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TextButton(
                onClick = onExitPosClicked
            ) {
                Text(
                    text = stringResource(R.string.woopos_home_syncing_catalog_exit_button),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = TextDecoration.Underline
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = WooPosSpacing.XLarge.value),
            ) {
                Text(
                    text = stringResource(R.string.woopos_home_syncing_catalog_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = WooPosTheme.colors.onSurfaceVariantLowest,
                )
                Text(
                    text = stringResource(R.string.woopos_home_syncing_catalog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = WooPosTheme.colors.onSurfaceVariantLowest,
                    modifier = Modifier.padding(top = WooPosSpacing.XSmall.value),
                )
            }
        }
    }
}

@Composable
private fun SyncFailed(
    isServerPermissionsError: Boolean,
    onRetryClicked: () -> Unit,
    onContinueWithBasicSyncClicked: () -> Unit,
    onExitPosClicked: () -> Unit
) {
    val title = if (isServerPermissionsError) {
        R.string.woopos_home_sync_failed_blocked_title
    } else {
        R.string.woopos_home_sync_failed_title
    }
    val reason = if (isServerPermissionsError) {
        R.string.woopos_home_sync_failed_server_permissions_message
    } else {
        R.string.woopos_home_sync_failed_message
    }
    val exitButton = WooPosErrorScreenButtonState(
        text = stringResource(R.string.woopos_home_syncing_catalog_exit_button),
        click = onExitPosClicked
    )
    // A blocked catalog file is a permanent host issue, so retrying is pointless — offer to proceed
    // with basic sync instead. Every other failure can be transient, so it keeps the Retry action.
    val primaryButton = if (isServerPermissionsError) {
        WooPosErrorScreenButtonState(
            text = stringResource(R.string.woopos_home_sync_failed_blocked_continue_button),
            click = onContinueWithBasicSyncClicked
        )
    } else {
        WooPosErrorScreenButtonState(
            text = stringResource(R.string.woopos_home_sync_failed_retry_button),
            click = onRetryClicked
        )
    }
    WooPosErrorScreen(
        message = stringResource(title),
        reason = stringResource(reason),
        iconSize = WooPosStatusIconSize.Pane.value,
        primaryButton = primaryButton,
        secondaryButton = exitButton
    )
}

@Composable
@WooPosPreview
fun WooPosSplashScreenLoadingPreview() {
    WooPosTheme {
        WooPosLoadingScreen()
    }
}

@Composable
@WooPosPreview
fun WooPosSplashScreenSyncingPreview() {
    WooPosTheme {
        SyncingCatalog(
            progressText = "131 of 4512 items",
            onExitPosClicked = {}
        )
    }
}
