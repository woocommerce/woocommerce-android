package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonSmall
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCard
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosIconButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import kotlinx.coroutines.launch

@Composable
internal fun SwipeableParkedCartRow(
    row: WooPosParkedCartsState.Row,
    isEnabled: Boolean,
    isResuming: Boolean,
    isDeleting: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val swipeState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    // Swiping is unreachable with TalkBack, so the delete is also a custom accessibility action.
    val deleteLabel = stringResource(R.string.woopos_parked_carts_list_delete)
    SwipeToDismissBox(
        state = swipeState,
        enableDismissFromStartToEnd = false,
        gesturesEnabled = isEnabled,
        backgroundContent = {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_delete_filled_24dp),
                contentDescription = deleteLabel,
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.error, MaterialTheme.shapes.medium)
                    .wrapContentSize(Alignment.CenterEnd)
                    .padding(end = WooPosSpacing.Large.value),
            )
        },
        onDismiss = {
            if (it == SwipeToDismissBoxValue.EndToStart) onDelete()
            // The row goes away when the delete succeeds; on failure it has to come back.
            scope.launch { swipeState.reset() }
        },
    ) {
        ParkedCartRow(
            row = row,
            isEnabled = isEnabled,
            isResuming = isResuming,
            isDeleting = isDeleting,
            onClick = onClick,
            onDelete = onDelete,
            modifier = Modifier.semantics {
                if (isEnabled) {
                    customActions = listOf(
                        CustomAccessibilityAction(label = deleteLabel) {
                            onDelete()
                            true
                        }
                    )
                }
            },
        )
    }
}

@Composable
private fun ParkedCartRow(
    row: WooPosParkedCartsState.Row,
    isEnabled: Boolean,
    isResuming: Boolean,
    isDeleting: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    WooPosCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WooPosCornerRadius.Medium.value),
    ) {
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(end = WooPosSpacing.Medium.value),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        ) {
            // The same size as a cart item image, so a saved cart reads like the cart it restores.
            WooPosParkedCartImageGrid(
                imageUrls = row.imageUrls,
                modifier = Modifier
                    .padding(start = WooPosSpacing.XSmall.value)
                    .size(WooPosComponentSize.Medium.value),
            )
            if (isPhone) {
                // Phones put the actions under the text, so the title and subtitle keep the row's width.
                Column(modifier = Modifier.weight(1f)) {
                    ParkedCartDetails(row = row, isEnabled = isEnabled, onClick = onClick)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = WooPosSpacing.Medium.value, bottom = WooPosSpacing.Small.value),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ResumeButton(isEnabled = isEnabled, isResuming = isResuming, onClick = onClick)
                        Spacer(modifier = Modifier.weight(1f))
                        DeleteMenu(isEnabled = isEnabled, isDeleting = isDeleting, onDelete = onDelete)
                    }
                }
            } else {
                ParkedCartDetails(
                    row = row,
                    isEnabled = isEnabled,
                    onClick = onClick,
                    modifier = Modifier.weight(1f),
                )
                ResumeButton(isEnabled = isEnabled, isResuming = isResuming, onClick = onClick)
                DeleteMenu(isEnabled = isEnabled, isDeleting = isDeleting, onDelete = onDelete)
            }
        }
    }
}

// The whole text area resumes too, so the row keeps a large target.
@Composable
private fun ParkedCartDetails(
    row: WooPosParkedCartsState.Row,
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = isEnabled, onClick = onClick)
            .padding(WooPosSpacing.Medium.value),
    ) {
        WooPosText(
            text = row.title,
            style = WooPosTypography.BodyLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(WooPosSpacing.XSmall.value))
        WooPosText(
            text = row.subtitle,
            style = WooPosTypography.BodyMedium,
            color = WooPosTheme.colors.onSurfaceVariantHighest,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ResumeButton(isEnabled: Boolean, isResuming: Boolean, onClick: () -> Unit) {
    WooPosButtonSmall(
        text = stringResource(R.string.woopos_parked_carts_row_resume),
        state = when {
            isResuming -> WooPosButtonState.LOADING
            isEnabled -> WooPosButtonState.ENABLED
            else -> WooPosButtonState.DISABLED
        },
        onClick = onClick,
    )
}

// Delete sits behind a menu so that a single stray tap cannot remove a cart.
@Composable
private fun DeleteMenu(isEnabled: Boolean, isDeleting: Boolean, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val deleteLabel = stringResource(R.string.woopos_parked_carts_list_delete)
    Box(contentAlignment = Alignment.Center) {
        if (isDeleting) {
            DeletingIndicator()
        } else {
            WooPosIconButton(
                icon = ImageVector.vectorResource(R.drawable.ic_delete_24dp),
                contentDescription = deleteLabel,
                enabled = isEnabled && !expanded,
                onClick = { expanded = true },
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .reportWooPosUserActivity()
                .background(color = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            DropdownMenuItem(
                text = {
                    WooPosText(
                        text = deleteLabel,
                        style = WooPosTypography.BodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_delete_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(WooPosIconSize.Small.value),
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

// Takes the same space as the icon button it replaces, so the row does not move.
@Composable
private fun DeletingIndicator() {
    val deletingLabel = stringResource(R.string.woopos_parked_carts_row_deleting_content_description)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = deletingLabel
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = Alignment.Center,
    ) {
        WooPosCircularLoadingIndicator(modifier = Modifier.size(WooPosIconSize.Medium.value))
    }
}
