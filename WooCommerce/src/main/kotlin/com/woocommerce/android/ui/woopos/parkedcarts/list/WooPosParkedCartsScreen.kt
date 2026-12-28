package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogAction
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogActions
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosEmptyScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreenButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosLazyColumn
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosLoadingScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeight
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalSize
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosToolbar
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent

@Composable
fun WooPosParkedCartsScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    viewModel: WooPosParkedCartsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.start() }
    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { onNavigationEvent(it) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.message.collect { snackbarHostState.showSnackbar(it) }
    }
    val state by viewModel.state.collectAsState()
    val dialog by viewModel.dialog.collectAsState()
    val deleteDialog by viewModel.deleteDialog.collectAsState()

    BackHandler { viewModel.onUIEvent(WooPosParkedCartsUIEvent.BackClicked) }
    WooPosParkedCartsScreen(
        state = state,
        dialog = dialog,
        deleteDialog = deleteDialog,
        snackbarHostState = snackbarHostState,
        onUIEvent = viewModel::onUIEvent,
    )
}

@Composable
private fun WooPosParkedCartsScreen(
    state: WooPosParkedCartsState,
    dialog: ResumeDialog?,
    deleteDialog: DeleteDialog?,
    snackbarHostState: SnackbarHostState,
    onUIEvent: (WooPosParkedCartsUIEvent) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            WooPosToolbar(
                titleText = stringResource(R.string.woopos_parked_carts_list_title),
                onBackClicked = { onUIEvent(WooPosParkedCartsUIEvent.BackClicked) },
            )
            when (state) {
                WooPosParkedCartsState.Loading -> WooPosLoadingScreen()
                WooPosParkedCartsState.Empty -> WooPosEmptyScreen(
                    modifier = Modifier.fillMaxSize(),
                    title = stringResource(R.string.woopos_parked_carts_list_empty_title),
                    message = stringResource(R.string.woopos_parked_carts_list_empty_subtitle),
                    contentDescription = null,
                )
                is WooPosParkedCartsState.Error -> WooPosErrorScreen(
                    message = stringResource(R.string.woopos_parked_carts_list_load_error),
                    reason = state.message,
                    iconSize = WooPosComponentSize.Small.value,
                    primaryButton = WooPosErrorScreenButtonState(
                        text = stringResource(R.string.retry),
                        click = { onUIEvent(WooPosParkedCartsUIEvent.RetryClicked) },
                    ),
                )
                is WooPosParkedCartsState.Content -> ParkedCartsList(state, onUIEvent)
            }
        }

        ResumeDialogs(dialog = dialog, onUIEvent = onUIEvent)
        DeleteConfirmationDialog(dialog = deleteDialog, onUIEvent = onUIEvent)

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = WooPosSpacing.Medium.value)
        )
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
private fun ParkedCartsList(
    state: WooPosParkedCartsState.Content,
    onUIEvent: (WooPosParkedCartsUIEvent) -> Unit,
) {
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = { onUIEvent(WooPosParkedCartsUIEvent.PullToRefresh) },
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(state = pullRefreshState, enabled = state.resumingCartId == null)
    ) {
        WooPosLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(WooPosSpacing.Medium.value),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        ) {
            items(state.rows, key = { it.id }) { row ->
                WooPosParkedCartRow(
                    row = row,
                    isEnabled = state.resumingCartId == null && row.id !in state.deletingCartIds,
                    isResuming = state.resumingCartId == row.id,
                    onClick = { onUIEvent(WooPosParkedCartsUIEvent.RowClicked(row.id)) },
                    onDelete = { onUIEvent(WooPosParkedCartsUIEvent.DeleteClicked(row.id)) },
                )
            }
        }
        PullRefreshIndicator(
            modifier = Modifier.align(Alignment.TopCenter),
            refreshing = state.isRefreshing,
            state = pullRefreshState,
        )
    }
}

@Composable
private fun ResumeDialogs(
    dialog: ResumeDialog?,
    onUIEvent: (WooPosParkedCartsUIEvent) -> Unit,
) {
    val dismiss = { onUIEvent(WooPosParkedCartsUIEvent.DialogDismissed) }
    // Keeps the closing dialog's content while it animates out.
    val shownDialog = remember { mutableStateOf(dialog) }
    if (dialog != null) shownDialog.value = dialog
    WooPosDialogWrapper(
        isVisible = dialog != null,
        dialogBackgroundContentDescription = stringResource(
            R.string.woopos_dialog_exit_confirmation_background_content_description
        ),
        size = WooPosModalSize.Medium,
        height = WooPosModalHeight.Hug,
        header = WooPosModalHeader.Close(WooPosModalHeader.Action(dismiss), title = null),
        onDismissRequest = dismiss,
    ) {
        val isParkFirst = shownDialog.value is ResumeDialog.ParkFirst
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosText(
                text = stringResource(
                    if (isParkFirst) {
                        R.string.woopos_parked_carts_park_first_title
                    } else {
                        R.string.woopos_parked_carts_replace_title
                    }
                ),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
            WooPosText(
                text = stringResource(
                    if (isParkFirst) {
                        R.string.woopos_parked_carts_park_first_message
                    } else {
                        R.string.woopos_parked_carts_replace_message
                    }
                ),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XXXLarge.value))
            if (isParkFirst) {
                WooPosButton(
                    text = stringResource(R.string.woopos_parked_carts_park_and_resume_button),
                    onClick = { onUIEvent(WooPosParkedCartsUIEvent.ParkAndResumeClicked) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
                WooPosOutlinedButton(
                    text = stringResource(R.string.woopos_parked_carts_replace_button),
                    onClick = { onUIEvent(WooPosParkedCartsUIEvent.ReplaceClicked) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                WooPosButton(
                    text = stringResource(R.string.woopos_parked_carts_replace_button),
                    onClick = { onUIEvent(WooPosParkedCartsUIEvent.ReplaceClicked) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
                WooPosOutlinedButton(
                    text = stringResource(R.string.woopos_parked_carts_cancel_button),
                    onClick = dismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DeleteConfirmationDialog(
    dialog: DeleteDialog?,
    onUIEvent: (WooPosParkedCartsUIEvent) -> Unit,
) {
    val isDeleting = dialog?.isDeleting == true
    val dismiss = { onUIEvent(WooPosParkedCartsUIEvent.DeleteDismissed) }
    WooPosDialogWrapper(
        isVisible = dialog != null,
        dialogBackgroundContentDescription = stringResource(
            R.string.woopos_dialog_exit_confirmation_background_content_description
        ),
        size = WooPosModalSize.Medium,
        height = WooPosModalHeight.Hug,
        header = WooPosModalHeader.Close(
            WooPosModalHeader.Action(onClick = dismiss, enabled = !isDeleting),
            title = null,
        ),
        onDismissRequest = dismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosText(
                text = stringResource(R.string.woopos_parked_carts_delete_dialog_title),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
            WooPosText(
                text = stringResource(R.string.woopos_parked_carts_delete_dialog_message),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XXXLarge.value))
            WooPosDialogActions(
                primaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_parked_carts_list_delete),
                    onClick = { onUIEvent(WooPosParkedCartsUIEvent.DeleteConfirmed) },
                ),
                secondaryAction = WooPosDialogAction(
                    text = stringResource(R.string.woopos_parked_carts_cancel_button),
                    onClick = dismiss,
                ),
                isLoading = isDeleting,
            )
        }
    }
}

private val previewRows = listOf(
    WooPosParkedCartsState.Row(
        id = 1L,
        title = "Sam, blue jacket",
        total = "$24.00",
        itemNames = "Apples, Jam",
        countAndAge = "3 items · 5 min. ago",
        imageUrls = listOf(null, null, null),
    ),
    WooPosParkedCartsState.Row(
        id = 2L,
        title = "Apples, Jam +2 more",
        total = "$12.50",
        itemNames = null,
        countAndAge = "4 items · 1 hr. ago",
        imageUrls = listOf(null, null, null, null),
    ),
    WooPosParkedCartsState.Row(
        id = 3L,
        title = "Saved cart",
        total = "$0.00",
        itemNames = null,
        countAndAge = "0 items · Yesterday",
    ),
)

@Composable
private fun ParkedCartsPreview(
    state: WooPosParkedCartsState,
    dialog: ResumeDialog? = null,
    deleteDialog: DeleteDialog? = null,
) {
    WooPosTheme {
        WooPosParkedCartsScreen(
            state = state,
            dialog = dialog,
            deleteDialog = deleteDialog,
            snackbarHostState = remember { SnackbarHostState() },
            onUIEvent = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosParkedCartsContentPreview() {
    ParkedCartsPreview(WooPosParkedCartsState.Content(previewRows, isRefreshing = false, resumingCartId = null))
}

@WooPosPreview
@Composable
fun WooPosParkedCartsResumingPreview() {
    ParkedCartsPreview(WooPosParkedCartsState.Content(previewRows, isRefreshing = false, resumingCartId = 2L))
}

@WooPosPreview
@Composable
fun WooPosParkedCartsDeleteDialogPreview() {
    ParkedCartsPreview(
        state = WooPosParkedCartsState.Content(previewRows, isRefreshing = false, resumingCartId = null),
        deleteDialog = DeleteDialog(cartId = 2L),
    )
}

@WooPosPreview
@Composable
fun WooPosParkedCartsDeletingPreview() {
    ParkedCartsPreview(
        state = WooPosParkedCartsState.Content(
            previewRows,
            isRefreshing = false,
            resumingCartId = null,
            deletingCartIds = setOf(2L),
        ),
        deleteDialog = DeleteDialog(cartId = 2L, isDeleting = true),
    )
}

@WooPosPreview
@Composable
fun WooPosParkedCartsEmptyPreview() {
    ParkedCartsPreview(WooPosParkedCartsState.Empty)
}

@WooPosPreview
@Composable
fun WooPosParkedCartsErrorPreview() {
    ParkedCartsPreview(WooPosParkedCartsState.Error("Please check your connection and try again."))
}

@WooPosPreview
@Composable
fun WooPosParkedCartsParkFirstDialogPreview() {
    ParkedCartsPreview(
        state = WooPosParkedCartsState.Content(previewRows, isRefreshing = false, resumingCartId = null),
        dialog = ResumeDialog.ParkFirst(cartId = 1L),
    )
}
