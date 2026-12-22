package com.woocommerce.android.ui.woopos.cardreader.connection

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.core.app.ActivityCompat
import androidx.core.app.ActivityOptionsCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderOnboardingActivity
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveredReader
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveryTransport
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderExplainerContent
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderHintStrip
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.LocalWooPosModalStyle
import com.woocommerce.android.ui.woopos.common.composeui.component.WOO_POS_MODAL_FIXED_HEIGHT
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosConnectionDialogContent
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogAction
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogActions
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFoundDeviceRow
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFoundDeviceRowLabel
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeight
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalSize
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosPhoneModalStyle
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosUpdateProgressIndicator
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.rememberWooPosBluetoothPermissionRequest
import com.woocommerce.android.util.ChromeCustomTabUtils
import com.woocommerce.android.util.WooPermissionUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.net.InetAddress

@Composable
fun WooPosCardReaderConnectionDialog(
    isVisible: Boolean,
    viewModel: WooPosCardReaderConnectionViewModel = hiltViewModel(),
    onDismiss: () -> Unit,
    onConnectionSuccess: () -> Unit,
) {
    WooPosCardReaderDialogInternal(
        isVisible = isVisible,
        viewModel = viewModel,
        phoneStyle = cardReaderConnectionPhoneStyle,
        onOpened = {},
        onShown = { it.startConnectionFlow() },
        onDismiss = onDismiss,
        onConnectionSuccess = onConnectionSuccess,
    )
}

internal val cardReaderConnectionPhoneStyle = WooPosPhoneModalStyle.FullScreen

@Composable
fun WooPosCardReaderUpdateDialog(
    isVisible: Boolean,
    viewModel: WooPosCardReaderConnectionViewModel = hiltViewModel(),
    onDismiss: () -> Unit,
    onUpdateComplete: () -> Unit,
) {
    WooPosCardReaderDialogInternal(
        isVisible = isVisible,
        viewModel = viewModel,
        phoneStyle = WooPosPhoneModalStyle.Dialog,
        onOpened = { it.startUpdateFlow() },
        onShown = {},
        onDismiss = onDismiss,
        onConnectionSuccess = onUpdateComplete,
    )
}

@Composable
private fun WooPosCardReaderDialogInternal(
    isVisible: Boolean,
    viewModel: WooPosCardReaderConnectionViewModel,
    phoneStyle: WooPosPhoneModalStyle,
    onOpened: (WooPosCardReaderConnectionViewModel) -> Unit,
    onShown: (WooPosCardReaderConnectionViewModel) -> Unit,
    onDismiss: () -> Unit,
    onConnectionSuccess: () -> Unit,
) {
    val connectionState by viewModel.state.collectAsState()
    val currentIsVisible by rememberUpdatedState(isVisible)
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val requestBluetoothPermission =
        rememberWooPosBluetoothPermissionRequest(viewModel::onBluetoothPermissionResult)

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            context as Activity,
            WooPermissionUtils.cardReaderLocationPermission()
        )
        viewModel.onLocationPermissionResult(granted, shouldShowRationale)
    }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldShowRationale = WooPermissionUtils.shouldShowLocalNetworkPermissionRationale(context as Activity)
        viewModel.onLocalNetworkPermissionResult(granted, shouldShowRationale)
    }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onLocationEnabled()
    }

    val bluetoothEnableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onBluetoothEnabled()
    }

    val onboardingLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onOnboardingCompleted()
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(isVisible) {
        if (isVisible) onOpened(viewModel)
    }

    LaunchedEffect(connectionState, isVisible) {
        if (isVisible && connectionState.isFlowCompleted) {
            delay(1500)
            viewModel.dismissDialog()
            onConnectionSuccess()
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (currentIsVisible) viewModel.onResume()
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.event.collect { event ->
                if (!currentIsVisible) return@collect
                when (event) {
                    WooPosCardReaderConnectionViewModel.Event.RequestBluetoothPermission -> {
                        requestBluetoothPermission()
                    }
                    WooPosCardReaderConnectionViewModel.Event.RequestEnableBluetooth -> {
                        @Suppress("DEPRECATION")
                        val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                        bluetoothEnableLauncher.launch(enableBtIntent)
                    }
                    WooPosCardReaderConnectionViewModel.Event.RequestLocationPermission -> {
                        WooPermissionUtils.requestCardReaderLocationPermission(locationPermissionLauncher)
                    }
                    WooPosCardReaderConnectionViewModel.Event.RequestLocalNetworkPermission -> {
                        WooPermissionUtils.requestLocalNetworkPermission(localNetworkPermissionLauncher)
                    }
                    WooPosCardReaderConnectionViewModel.Event.RequestEnableLocation -> {
                        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                        locationSettingsLauncher.launch(intent)
                    }
                    WooPosCardReaderConnectionViewModel.Event.Dismissed -> {
                        onDismiss()
                    }
                    is WooPosCardReaderConnectionViewModel.Event.NavigateToOnboarding -> {
                        val intent = WooPosCardReaderOnboardingActivity.buildIntent(
                            context,
                            event.onboardingState
                        )
                        val options = ActivityOptionsCompat.makeCustomAnimation(
                            context,
                            android.R.anim.fade_in,
                            android.R.anim.fade_out
                        )
                        onboardingLauncher.launch(intent, options)
                    }
                }
            }
        }
    }

    BackHandler(enabled = isVisible) {
        viewModel.onBackPressed()
    }

    WooPosCardReaderConnectionDialogContent(
        isVisible = isVisible,
        state = connectionState,
        phoneStyle = phoneStyle,
        onBackPressed = { viewModel.onBackPressed() },
        onDismiss = {
            viewModel.dismissDialog()
            onDismiss()
        },
        onHintClick = viewModel::onRemoteTapToPayHintClicked,
        onShown = { onShown(viewModel) },
        onExitFinished = viewModel::onDialogClosed,
    )
}

@Composable
private fun WooPosCardReaderConnectionState.modalHeader(close: WooPosModalHeader.Action): WooPosModalHeader =
    when (this) {
        is WooPosCardReaderConnectionState.RemoteTapToPayExplainer ->
            WooPosModalHeader.Title(stringResource(R.string.woopos_remote_ttp_explainer_title))
        is WooPosCardReaderConnectionState.MultipleReadersFound ->
            WooPosModalHeader.Close(close, title = stringResource(R.string.woopos_card_reader_multiple_found_title))
        WooPosCardReaderConnectionState.Scanning,
        is WooPosCardReaderConnectionState.ScanningFailed,
        is WooPosCardReaderConnectionState.BluetoothDisabled,
        is WooPosCardReaderConnectionState.LocationDisabled,
        is WooPosCardReaderConnectionState.MissingLocationPermission,
        is WooPosCardReaderConnectionState.MissingLocalNetworkPermission,
        is WooPosCardReaderConnectionState.MissingBluetoothPermission,
        is WooPosCardReaderConnectionState.ReaderFound,
        WooPosCardReaderConnectionState.Connecting,
        is WooPosCardReaderConnectionState.ConnectingFailed,
        WooPosCardReaderConnectionState.ConnectingFailedBatteryLow,
        WooPosCardReaderConnectionState.InvalidMerchantAddress,
        WooPosCardReaderConnectionState.InvalidPostalCode,
        is WooPosCardReaderConnectionState.Connected,
        is WooPosCardReaderConnectionState.UpdateRequired,
        is WooPosCardReaderConnectionState.UpdateAvailable,
        WooPosCardReaderConnectionState.UpdateCompleted,
        is WooPosCardReaderConnectionState.UpdateFailed,
        is WooPosCardReaderConnectionState.UpdateFailedBatteryLow,
        is WooPosCardReaderConnectionState.OnboardingError -> when (showCloseButton) {
            true -> WooPosModalHeader.Close(close, title = null)
            false -> WooPosModalHeader.None
        }
    }

private val WooPosCardReaderConnectionState.isFlowCompleted: Boolean
    get() = this is WooPosCardReaderConnectionState.Connected ||
        this is WooPosCardReaderConnectionState.UpdateCompleted

@Suppress("CyclomaticComplexMethod")
@Composable
fun WooPosCardReaderConnectionDialogContent(
    isVisible: Boolean,
    state: WooPosCardReaderConnectionState,
    phoneStyle: WooPosPhoneModalStyle,
    onBackPressed: () -> Unit,
    onDismiss: () -> Unit,
    onHintClick: () -> Unit = {},
    onShown: () -> Unit = {},
    onExitFinished: () -> Unit = {},
) {
    WooPosDialogWrapper(
        size = WooPosModalSize.Medium,
        height = WooPosModalHeight.Fixed,
        keepBehindLock = true,
        isVisible = isVisible,
        dialogBackgroundContentDescription = stringResource(
            R.string.woopos_card_reader_connection_dialog_background_content_description
        ),
        phoneStyle = phoneStyle,
        header = state.modalHeader(WooPosModalHeader.Action(onDismiss)),
        onDismissRequest = onBackPressed,
    ) {
        val currentOnShown by rememberUpdatedState(onShown)
        val currentOnExitFinished by rememberUpdatedState(onExitFinished)
        val currentIsVisible by rememberUpdatedState(isVisible)
        LaunchedEffect(Unit) {
            snapshotFlow { transition.currentState == EnterExitState.Visible }.first { it }
            currentOnShown()
        }
        DisposableEffect(Unit) {
            onDispose { if (!currentIsVisible) currentOnExitFinished() }
        }
        val isFullScreen = LocalWooPosModalStyle.current is WooPosPhoneModalStyle.FullScreen
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                fadeIn(animationSpec = tween(300)) togetherWith
                    fadeOut(animationSpec = tween(300)) using
                    SizeTransform(clip = false)
            },
            contentKey = { it::class },
            label = "CardReaderConnectionStateTransition",
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        ) { currentState ->
            when (currentState) {
                is WooPosCardReaderConnectionState.RemoteTapToPayExplainer -> {
                    WooPosRemoteReaderExplainerContent(
                        onDismiss = currentState.onDismissClicked,
                        onAllowLocalNetworkClicked = currentState.onAllowLocalNetworkClicked,
                    )
                }
                is WooPosCardReaderConnectionState.Scanning -> {
                    ScanningContent(
                        onHintClick = onHintClick,
                    )
                }
                is WooPosCardReaderConnectionState.ReaderFound -> {
                    ReaderFoundContent(
                        readerName = currentState.reader.name,
                        fingerprintSuffix = currentState.reader.fingerprintSuffix,
                        onConnectClicked = currentState.reader.onConnectClicked,
                        onKeepSearchingClicked = currentState.onKeepSearchingClicked,
                        bluetoothUnavailable = currentState.bluetoothUnavailable,
                    )
                }
                is WooPosCardReaderConnectionState.MultipleReadersFound -> {
                    MultipleReadersFoundContent(
                        readers = currentState.readers,
                        bluetoothUnavailable = currentState.bluetoothUnavailable,
                    )
                }
                is WooPosCardReaderConnectionState.Connecting -> {
                    ConnectingContent()
                }
                is WooPosCardReaderConnectionState.Connected -> {
                    ConnectedContent(readerName = currentState.readerName)
                }
                is WooPosCardReaderConnectionState.ScanningFailed -> {
                    ErrorContent(
                        title = stringResource(R.string.woopos_card_reader_scanning_failed_title),
                        message = currentState.errorMessage,
                        actions = {
                            ErrorPrimaryAction(
                                text = stringResource(R.string.woopos_card_reader_retry_button),
                                onClick = currentState.onRetryClicked,
                            )
                        },
                    )
                }
                is WooPosCardReaderConnectionState.ConnectingFailed -> {
                    ErrorContent(
                        title = stringResource(R.string.woopos_card_reader_connecting_failed_title),
                        message = currentState.errorMessage,
                        actions = {
                            ErrorPrimaryAction(
                                text = stringResource(R.string.woopos_card_reader_retry_button),
                                onClick = currentState.onRetryClicked,
                            )
                        },
                    )
                }
                WooPosCardReaderConnectionState.ConnectingFailedBatteryLow -> {
                    BatteryLowErrorContent()
                }
                is WooPosCardReaderConnectionState.BluetoothDisabled -> {
                    BluetoothDisabledContent(
                        onEnableBluetoothClicked = currentState.onEnableBluetoothClicked,
                        onHintClick = onHintClick,
                    )
                }
                is WooPosCardReaderConnectionState.LocationDisabled -> {
                    LocationDisabledContent(
                        onEnableLocationClicked = currentState.onEnableLocationClicked,
                        onHintClick = onHintClick,
                    )
                }
                is WooPosCardReaderConnectionState.MissingLocationPermission -> {
                    MissingPermissionContent(
                        title = stringResource(R.string.woopos_card_reader_location_permission_title),
                        message = stringResource(R.string.woopos_card_reader_location_permission_message),
                        onRequestPermissionClicked = currentState.onRequestPermissionClicked,
                        onHintClick = onHintClick,
                    )
                }
                is WooPosCardReaderConnectionState.MissingLocalNetworkPermission -> {
                    MissingPermissionContent(
                        title = stringResource(R.string.woopos_card_reader_local_network_permission_title),
                        message = stringResource(R.string.woopos_card_reader_local_network_permission_message),
                        onRequestPermissionClicked = currentState.onRequestPermissionClicked,
                        onHintClick = onHintClick,
                    )
                }
                is WooPosCardReaderConnectionState.MissingBluetoothPermission -> {
                    MissingPermissionContent(
                        title = stringResource(R.string.woopos_card_reader_bluetooth_permission_title),
                        message = stringResource(R.string.woopos_card_reader_bluetooth_permission_message),
                        onRequestPermissionClicked = currentState.onRequestPermissionClicked,
                        onHintClick = onHintClick,
                    )
                }
                WooPosCardReaderConnectionState.InvalidMerchantAddress -> {
                    ErrorContent(
                        title = stringResource(R.string.woopos_card_reader_invalid_address_title),
                        message = stringResource(R.string.woopos_card_reader_invalid_address_message),
                        actions = {},
                    )
                }
                WooPosCardReaderConnectionState.InvalidPostalCode -> {
                    ErrorContent(
                        title = stringResource(R.string.woopos_card_reader_invalid_postal_code_title),
                        message = stringResource(R.string.woopos_card_reader_invalid_postal_code_message),
                        actions = {},
                    )
                }
                is WooPosCardReaderConnectionState.UpdateRequired -> {
                    UpdateRequiredContent(
                        progress = currentState.progress,
                        onCancelClicked = currentState.onCancelClicked,
                    )
                }
                is WooPosCardReaderConnectionState.UpdateAvailable -> {
                    UpdateOptionalContent(
                        progress = currentState.progress,
                        onCancelClicked = currentState.onCancelClicked,
                    )
                }
                is WooPosCardReaderConnectionState.UpdateCompleted -> {
                    UpdateCompletedContent()
                }
                is WooPosCardReaderConnectionState.UpdateFailed -> {
                    ErrorContent(
                        title = stringResource(R.string.woopos_card_reader_update_failed_title),
                        message = currentState.errorMessage,
                        actions = {
                            ErrorPrimaryAction(
                                text = stringResource(R.string.woopos_card_reader_retry_button),
                                onClick = currentState.onRetryClicked,
                            )
                        },
                    )
                }
                is WooPosCardReaderConnectionState.UpdateFailedBatteryLow -> {
                    UpdateBatteryLowErrorContent(currentBatteryLevel = currentState.currentBatteryLevel)
                }
                is WooPosCardReaderConnectionState.OnboardingError -> {
                    ErrorContent(
                        title = currentState.title,
                        message = currentState.message,
                        actions = {
                            currentState.primaryButton?.let { button ->
                                ErrorPrimaryAction(text = button.label, onClick = button.onClick)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CardReaderDialogContent(
    title: String,
    icon: ImageVector,
    actions: @Composable () -> Unit = {},
    hint: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    WooPosConnectionDialogContent(
        title = title,
        visual = {
            Image(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(WooPosComponentSize.XLarge.value),
            )
        },
        actions = actions,
        hint = hint,
        content = content,
    )
}

@Composable
private fun ScanningContent(
    onHintClick: () -> Unit,
) {
    CardReaderDialogContent(
        title = stringResource(R.string.woopos_card_reader_scanning_title),
        icon = WooPosIcons.CardReaderScanning,
        hint = { WooPosRemoteReaderHintStrip(onClick = onHintClick) },
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_scanning_instruction),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
    }
}

@Composable
private fun ReaderFoundContent(
    readerName: String,
    fingerprintSuffix: String?,
    onConnectClicked: () -> Unit,
    onKeepSearchingClicked: () -> Unit,
    bluetoothUnavailable: WooPosCardReaderConnectionState.BluetoothUnavailable?,
) {
    val title = if (fingerprintSuffix != null) {
        stringResource(R.string.woopos_card_reader_found_title, "$readerName · $fingerprintSuffix")
    } else {
        stringResource(R.string.woopos_card_reader_found_title, readerName)
    }
    CardReaderDialogContent(
        title = title,
        icon = WooPosIcons.CardReaderFound,
        actions = {
            WooPosDialogActions(
                primaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_card_reader_connect_button),
                    onClick = onConnectClicked,
                ),
                secondaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_card_reader_keep_searching_button),
                    onClick = onKeepSearchingClicked,
                ),
            )
        },
        hint = {
            BluetoothUnavailableStrip(bluetoothUnavailable)
        },
        content = {},
    )
}

@Composable
private fun BluetoothUnavailableStrip(
    bluetoothUnavailable: WooPosCardReaderConnectionState.BluetoothUnavailable?,
) {
    if (bluetoothUnavailable == null) return

    val label = when (bluetoothUnavailable.requirement) {
        WooPosCardReaderConnectionState.BluetoothRequirement.Unmet.MissingBluetoothPermission ->
            R.string.woopos_card_reader_bluetooth_unavailable_permission
        WooPosCardReaderConnectionState.BluetoothRequirement.Unmet.BluetoothOff ->
            R.string.woopos_card_reader_bluetooth_unavailable_off
        WooPosCardReaderConnectionState.BluetoothRequirement.Unmet.MissingLocationPermission ->
            R.string.woopos_card_reader_bluetooth_unavailable_location_permission
        WooPosCardReaderConnectionState.BluetoothRequirement.Unmet.LocationOff ->
            R.string.woopos_card_reader_bluetooth_unavailable_location_off
    }

    Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))

    WooPosText(
        text = stringResource(label),
        style = WooPosTypography.BodyMedium,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = bluetoothUnavailable.onFixClicked)
            .padding(
                horizontal = WooPosSpacing.Large.value,
                vertical = WooPosSpacing.Small.value,
            ),
    )
}

@Composable
private fun MultipleReadersFoundContent(
    readers: List<WooPosCardReaderConnectionState.FoundReader>,
    bluetoothUnavailable: WooPosCardReaderConnectionState.BluetoothUnavailable?,
) {
    val sizeModifier = when (LocalWooPosModalStyle.current) {
        WooPosPhoneModalStyle.FullScreen -> Modifier.fillMaxSize()
        WooPosPhoneModalStyle.BottomSheet -> Modifier.fillMaxWidth()
        WooPosPhoneModalStyle.Dialog -> Modifier.fillMaxWidth().height(fixedModalContentHeight())
    }
    Column(
        modifier = sizeModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_multiple_found_description),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            readers.forEach { reader ->
                FoundReaderRow(
                    reader = reader,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
            }
        }

        Row(
            modifier = Modifier
                .height(WooPosComponentSize.Small.value),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            WooPosCircularLoadingIndicator(
                modifier = Modifier.size(WooPosIconSize.Small.value)
            )
        }

        BluetoothUnavailableStrip(bluetoothUnavailable)
    }
}

@Composable
private fun fixedModalContentHeight(): Dp {
    val headerHeight = WooPosIconSize.XLarge.value + WooPosSpacing.Large.value
    return WOO_POS_MODAL_FIXED_HEIGHT - WooPosSpacing.XLarge.value * 2 - headerHeight
}

@Composable
private fun FoundReaderRow(
    reader: WooPosCardReaderConnectionState.FoundReader,
    modifier: Modifier = Modifier,
) {
    val (iconRes, iconContentDescription) = when (reader.transport) {
        WooPosDiscoveryTransport.Bluetooth ->
            R.drawable.ic_bluetooth_24dp to
                stringResource(R.string.woopos_card_reader_bluetooth_icon_content_description)
        WooPosDiscoveryTransport.WifiLan ->
            R.drawable.ic_smartphone_24dp to
                stringResource(R.string.woopos_card_reader_phone_icon_content_description)
    }
    WooPosFoundDeviceRow(
        name = reader.name,
        suffix = reader.fingerprintSuffix,
        icon = painterResource(iconRes),
        label = WooPosFoundDeviceRowLabel.MergedChildren(iconContentDescription),
        onClick = reader.onConnectClicked,
        modifier = modifier,
    )
}

@Composable
private fun ConnectingContent() {
    CardReaderDialogContent(
        title = stringResource(R.string.woopos_card_reader_connecting_title),
        icon = WooPosIcons.CardReaderConnecting,
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_connecting_message),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
    }
}

@Composable
private fun ConnectedContent(readerName: String) {
    CardReaderDialogContent(
        title = stringResource(R.string.woopos_card_reader_connected_title),
        icon = WooPosIcons.CardReaderSuccess,
    ) {
        WooPosText(
            text = readerName,
            style = WooPosTypography.BodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
    }
}

@Composable
private fun ErrorContent(
    title: String,
    message: String,
    actions: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary

    CardReaderDialogContent(
        title = title,
        icon = WooPosIcons.CardReaderError,
        actions = actions,
    ) {
        val annotatedMessage = buildAnnotatedStringWithLinks(
            text = message,
            linkColor = linkColor,
            onLinkClick = { url ->
                ChromeCustomTabUtils.launchUrl(context, url)
            }
        )

        WooPosText(
            text = annotatedMessage,
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BatteryLowErrorContent() {
    ErrorContent(
        title = stringResource(R.string.woopos_card_reader_battery_low_title),
        message = stringResource(R.string.woopos_card_reader_battery_low_message),
        actions = {},
    )
}

@Composable
private fun ErrorPrimaryAction(text: String, onClick: () -> Unit) {
    Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

    WooPosDialogActions(primaryAction = WooPosDialogAction(text = text, onClick = onClick))
}

@Composable
private fun BluetoothDisabledContent(
    onEnableBluetoothClicked: () -> Unit,
    onHintClick: () -> Unit,
) {
    CardReaderDialogContent(
        title = stringResource(R.string.woopos_card_reader_bluetooth_disabled_title),
        icon = WooPosIcons.BluetoothSettings,
        actions = {
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosDialogActions(
                primaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_card_reader_enable_bluetooth_button),
                    onClick = onEnableBluetoothClicked,
                ),
            )
        },
        hint = {
            WooPosRemoteReaderHintStrip(
                onClick = onHintClick,
                modifier = Modifier.padding(top = WooPosSpacing.Small.value),
            )
        },
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_bluetooth_disabled_message),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LocationDisabledContent(
    onEnableLocationClicked: () -> Unit,
    onHintClick: () -> Unit,
) {
    CardReaderDialogContent(
        title = stringResource(R.string.woopos_card_reader_location_disabled_title),
        icon = WooPosIcons.BluetoothSettings,
        actions = {
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosDialogActions(
                primaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_card_reader_enable_location_button),
                    onClick = onEnableLocationClicked,
                ),
            )
        },
        hint = {
            WooPosRemoteReaderHintStrip(
                onClick = onHintClick,
                modifier = Modifier.padding(top = WooPosSpacing.Small.value),
            )
        },
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_location_disabled_message),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MissingPermissionContent(
    title: String,
    message: String,
    onRequestPermissionClicked: () -> Unit,
    onHintClick: () -> Unit,
) {
    CardReaderDialogContent(
        title = title,
        icon = WooPosIcons.BluetoothSettings,
        actions = {
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosDialogActions(
                primaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_card_reader_grant_permission_button),
                    onClick = onRequestPermissionClicked,
                ),
            )
        },
        hint = {
            WooPosRemoteReaderHintStrip(
                onClick = onHintClick,
                modifier = Modifier.padding(top = WooPosSpacing.Small.value),
            )
        },
    ) {
        WooPosText(
            text = message,
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun UpdateRequiredContent(
    progress: Float,
    onCancelClicked: () -> Unit,
) {
    WooPosConnectionDialogContent(
        title = stringResource(R.string.woopos_card_reader_updating_title),
        visual = {
            WooPosUpdateProgressIndicator(
                progress = progress,
                isComplete = false,
                modifier = Modifier.size(WooPosComponentSize.Large.value)
            )
        },
        actions = {
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosOutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.woopos_card_reader_cancel_anyway_button),
                onClick = onCancelClicked,
            )
        },
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_update_progress, (progress * 100).toInt()),
            style = WooPosTypography.BodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        WooPosText(
            text = stringResource(R.string.woopos_card_reader_update_required_message),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun UpdateOptionalContent(
    progress: Float,
    onCancelClicked: () -> Unit,
) {
    WooPosConnectionDialogContent(
        title = stringResource(R.string.woopos_card_reader_updating_optional_title),
        visual = {
            WooPosUpdateProgressIndicator(
                progress = progress,
                isComplete = false,
                modifier = Modifier.size(WooPosComponentSize.Large.value)
            )
        },
        actions = {
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))

            WooPosOutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.woopos_card_reader_cancel_button),
                onClick = onCancelClicked,
            )
        },
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_update_progress, (progress * 100).toInt()),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        WooPosText(
            text = stringResource(R.string.woopos_card_reader_update_optional_message),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun UpdateCompletedContent() {
    WooPosConnectionDialogContent(
        title = stringResource(R.string.woopos_card_reader_update_completed_title),
        visual = {
            WooPosUpdateProgressIndicator(
                progress = 1f,
                isComplete = true,
                modifier = Modifier.size(WooPosComponentSize.XLarge.value)
            )
        },
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_card_reader_update_progress, 100),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun UpdateBatteryLowErrorContent(currentBatteryLevel: Float?) {
    val batteryMessage = if (currentBatteryLevel != null) {
        stringResource(
            R.string.woopos_card_reader_update_battery_low_message_with_level,
            (currentBatteryLevel * 100).toInt()
        )
    } else {
        stringResource(R.string.woopos_card_reader_update_battery_low_message)
    }

    ErrorContent(
        title = stringResource(R.string.woopos_card_reader_update_failed_title),
        message = batteryMessage,
        actions = {},
    )
}

@Composable
private fun buildAnnotatedStringWithLinks(
    text: String,
    linkColor: Color,
    onLinkClick: (String) -> Unit,
) = buildAnnotatedString {
    val urlMatcher = Patterns.WEB_URL.matcher(text)
    var lastEnd = 0

    while (urlMatcher.find()) {
        val urlStart = urlMatcher.start()
        val urlEnd = urlMatcher.end()
        val url = text.substring(urlStart, urlEnd)

        append(text.substring(lastEnd, urlStart))

        val linkAnnotation = LinkAnnotation.Url(url) {
            onLinkClick(url)
        }
        withStyle(
            style = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline
            )
        ) {
            withLink(linkAnnotation) {
                append(url)
            }
        }

        lastEnd = urlEnd
    }

    if (lastEnd < text.length) {
        append(text.substring(lastEnd))
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogScanningPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.Scanning,
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogConnectedPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.Connected(readerName = "STRM261380012691"),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogReaderFoundPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.ReaderFound(
                reader = btReader("STRM261380012691"),
                onKeepSearchingClicked = {},
                bluetoothUnavailable = null,
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogMultipleReadersPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MultipleReadersFound(
                readers = listOf(
                    btReader("STRM261380012691"),
                    btReader("STRM261380012692"),
                    phoneReader("Andrey's Pixel 7", "AB4F"),
                ),
                onCancelClicked = {},
                bluetoothUnavailable = null,
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogPhonesOnlyPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MultipleReadersFound(
                readers = listOf(
                    phoneReader("Andrey's Pixel 7", "AB4F"),
                    phoneReader("Sales floor phone", "3C21"),
                ),
                onCancelClicked = {},
                bluetoothUnavailable = null,
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogMixedReadersPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MultipleReadersFound(
                readers = listOf(
                    btReader("STRM261380012691"),
                    phoneReader("Andrey's Pixel 7", "AB4F"),
                ),
                onCancelClicked = {},
                bluetoothUnavailable = null,
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogPhonesOnlyBluetoothOffPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MultipleReadersFound(
                readers = listOf(
                    phoneReader("Andrey's Pixel 7", "AB4F"),
                    phoneReader("Sales floor phone", "3C21"),
                ),
                onCancelClicked = {},
                bluetoothUnavailable = WooPosCardReaderConnectionState.BluetoothUnavailable(
                    requirement = WooPosCardReaderConnectionState.BluetoothRequirement.Unmet.BluetoothOff,
                    onFixClicked = {},
                ),
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

private fun btReader(id: String) = WooPosCardReaderConnectionState.FoundReader(
    id = id,
    name = id,
    transport = WooPosDiscoveryTransport.Bluetooth,
    fingerprintSuffix = null,
    onConnectClicked = {},
)

private fun phoneReader(name: String, suffix: String) = WooPosCardReaderConnectionState.FoundReader(
    id = "phone-$suffix",
    name = name,
    transport = WooPosDiscoveryTransport.WifiLan,
    fingerprintSuffix = suffix,
    onConnectClicked = {},
)

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogConnectingPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.Connecting,
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogConnectingFailedPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.ConnectingFailed(
                errorMessage = "The reader has a critically low battery. Please charge the reader before use.",
                onRetryClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogBatteryLowPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.ConnectingFailedBatteryLow,
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogBluetoothDisabledPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.BluetoothDisabled(
                onEnableBluetoothClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogLocationDisabledPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.LocationDisabled(
                onEnableLocationClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogMissingBluetoothPermissionPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MissingBluetoothPermission(
                onRequestPermissionClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogMissingLocalNetworkPermissionPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MissingLocalNetworkPermission(
                phone = WooPosDiscoveredReader.Phone(
                    serviceName = "woopos-remote-1a2b",
                    deviceId = "device-id",
                    name = "Pixel 9",
                    host = InetAddress.getLoopbackAddress(),
                    port = 8443,
                    fingerprintBase64 = "AAAA",
                    siteHash = "site-hash",
                    siteUrlHash = null,
                ),
                onRequestPermissionClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogMissingLocationPermissionPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.MissingLocationPermission(
                onRequestPermissionClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogUpdateRequiredPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.UpdateRequired(
                progress = 0.45f,
                onCancelClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogUpdateAvailablePreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = WooPosPhoneModalStyle.Dialog,
            state = WooPosCardReaderConnectionState.UpdateAvailable(
                progress = 0.45f,
                onCancelClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogUpdateCompletedPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.UpdateCompleted,
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogUpdateFailedPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.UpdateFailed(
                errorMessage = "Software update failed. Please try again.",
                onRetryClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogScanningFailedPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.ScanningFailed(
                errorMessage = "Could not find any card readers. Please try again.",
                onRetryClicked = {},
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogInvalidAddressPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.InvalidMerchantAddress,
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogInvalidPostalCodePreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.InvalidPostalCode,
            onBackPressed = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosCardReaderConnectionDialogOnboardingErrorPreview() {
    WooPosTheme {
        WooPosCardReaderConnectionDialogContent(
            isVisible = true,
            phoneStyle = cardReaderConnectionPhoneStyle,
            state = WooPosCardReaderConnectionState.OnboardingError(
                title = "Your account has pending requirements",
                message = "There are pending requirements in your account." +
                    " Please complete those requirements to keep accepting In-Person Payments.",
                primaryButton = WooPosCardReaderConnectionState.OnboardingError.PrimaryButton(
                    label = "Skip",
                    onClick = {},
                ),
            ),
            onBackPressed = {},
            onDismiss = {},
        )
    }
}
