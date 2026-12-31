package com.woocommerce.android.ui.woopos.settings.details.security

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonSmall
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCard
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosEmptyScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButtonSmall
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOverflowMenu
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOverflowMenuItem
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosSwitch
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import com.woocommerce.android.ui.woopos.common.data.WOO_POS_SECURITY_DOC_URL
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosInactivityLockTimeout
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.settings.details.WooPosSettingsDetailsMenuItemInfo
import com.woocommerce.android.ui.woopos.settings.details.wooPosSettingsDetailScroll

@Composable
fun WooPosSettingsSecurityScreen(
    state: WooPosSettingsSecurityState,
    onLearnMore: () -> Unit,
    onSetUpPIN: (WooPosLocalRole) -> Unit,
    onProtectionTurnedOff: () -> Unit,
    onChangePIN: (WooPosLocalRole) -> Unit,
    onDeleteCashierPIN: () -> Unit,
    onBackgroundLockChanged: (Boolean) -> Unit,
    onAfterSaleLockChanged: (Boolean) -> Unit,
    onInactivityTimeoutChanged: (WooPosInactivityLockTimeout) -> Unit,
    isAppPinned: Boolean,
    onSetUpAppPinning: () -> Unit,
) {
    when (state) {
        WooPosSettingsSecurityState.Loading, WooPosSettingsSecurityState.Restricted -> Unit
        WooPosSettingsSecurityState.Off -> {
            val illustration = ImageVector.vectorResource(R.drawable.woopos_access_control)
            WooPosEmptyScreen(
                modifier = Modifier.fillMaxSize().padding(top = WooPosSpacing.Medium.value),
                title = stringResource(R.string.woopos_security_setup),
                message = setupDescription(onLearnMore),
                contentDescription = null,
                icon = illustration,
                iconSize = DpSize(illustration.defaultWidth, illustration.defaultHeight),
                actionLabel = stringResource(R.string.woopos_security_get_started),
                onActionClicked = { onSetUpPIN(WooPosLocalRole.ADMIN) },
            )
        }
        WooPosSettingsSecurityState.Unavailable -> CenteredContent {
            WooPosText(
                text = stringResource(R.string.woopos_lock_unavailable),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        is WooPosSettingsSecurityState.Protected -> SecurityCards(
            state,
            onLearnMore,
            onSetUpPIN,
            onProtectionTurnedOff,
            onChangePIN,
            onDeleteCashierPIN,
            lockSettings = {
                LockSettingsCard(
                    preferences = state.lockPreferences,
                    saveFailed = state.lockPreferencesSaveFailed,
                    onBackgroundLockChanged = onBackgroundLockChanged,
                    onAfterSaleLockChanged = onAfterSaleLockChanged,
                    onInactivityTimeoutChanged = onInactivityTimeoutChanged,
                )
            },
            isAppPinned = isAppPinned,
            onSetUpAppPinning = onSetUpAppPinning,
        )
    }
}

@Composable
private fun setupDescription(onLearnMore: () -> Unit): AnnotatedString =
    AnnotatedString.fromHtml(
        htmlString = stringResource(R.string.woopos_security_description_with_documentation, WOO_POS_SECURITY_DOC_URL),
        linkStyles = TextLinkStyles(
            style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
        ),
        linkInteractionListener = { onLearnMore() },
    )

@Composable
private fun CenteredContent(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = WooPosSpacing.Medium.value)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = WooPosSpacing.XXLarge.value, vertical = WooPosSpacing.Medium.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun SecurityCards(
    state: WooPosSettingsSecurityState.Protected,
    onLearnMore: () -> Unit,
    onSetUpPIN: (WooPosLocalRole) -> Unit,
    onProtectionTurnedOff: () -> Unit,
    onChangePIN: (WooPosLocalRole) -> Unit,
    onDeleteCashierPIN: () -> Unit,
    lockSettings: @Composable () -> Unit,
    isAppPinned: Boolean,
    onSetUpAppPinning: () -> Unit,
) {
    val changeAdminLabel = stringResource(R.string.woopos_security_change_admin_pin)
    val setUpCashierLabel = stringResource(R.string.woopos_security_set_up_cashier_pin)
    val setUpAppPinningLabel = stringResource(R.string.woopos_security_set_up_app_pinning)
    Column(
        modifier = Modifier
            .wooPosSettingsDetailScroll()
            .padding(horizontal = WooPosSpacing.Medium.value)
            .padding(bottom = WooPosSpacing.Medium.value),
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
    ) {
        SecurityCard(stringResource(R.string.woopos_security_pin_protection)) {
            val inset = WooPosSpacing.Small.value
            SecurityToggle(
                title = stringResource(R.string.woopos_security_enable_pin_protection),
                subtitle = stringResource(R.string.woopos_security_enable_pin_protection_detail),
                checked = true,
                onCheckedChange = { onProtectionTurnedOff() },
                contentPadding = PaddingValues(top = inset * 2, bottom = if (state.removalFailed) inset else inset * 2),
            )
            if (state.removalFailed) {
                WooPosText(
                    text = stringResource(R.string.woopos_security_save_failed),
                    style = WooPosTypography.BodySmall,
                    color = WooPosTheme.colors.onErrorLowest,
                    modifier = Modifier
                        .padding(horizontal = WooPosSpacing.Medium.value)
                        .padding(bottom = inset)
                        .background(WooPosTheme.colors.errorLowest, MaterialTheme.shapes.small)
                        .padding(inset)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            SecurityDivider()
            SecurityRow(
                title = stringResource(R.string.woopos_security_admin_pin),
                contentPadding = PaddingValues(vertical = inset),
                subtitle = stringResource(R.string.woopos_security_admin_pin_detail),
            ) {
                WooPosOutlinedButtonSmall(
                    modifier = Modifier.semantics { contentDescription = changeAdminLabel },
                    text = stringResource(R.string.woopos_security_change),
                    onClick = { onChangePIN(WooPosLocalRole.ADMIN) },
                )
            }
            SecurityDivider()
            SecurityRow(
                title = stringResource(R.string.woopos_security_cashier_pin),
                subtitle = stringResource(R.string.woopos_security_cashier_pin_detail),
            ) { stacked ->
                if (!state.hasCashierPIN) {
                    WooPosButtonSmall(
                        modifier = Modifier.semantics { contentDescription = setUpCashierLabel },
                        text = stringResource(R.string.woopos_security_set_up),
                        onClick = { onSetUpPIN(WooPosLocalRole.CASHIER) },
                    )
                } else {
                    CashierActions(stacked, { onChangePIN(WooPosLocalRole.CASHIER) }, onDeleteCashierPIN)
                }
            }
            SecurityDivider()
            WooPosText(
                text = stringResource(R.string.learn_more),
                style = WooPosTypography.BodyMedium,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onLearnMore)
                    .padding(WooPosSpacing.Medium.value),
            )
        }
        lockSettings()
        SecurityCard(stringResource(R.string.woopos_security_device_security)) {
            SecurityRow(
                title = stringResource(R.string.woopos_security_app_pinning),
                subtitle = stringResource(R.string.woopos_security_app_pinning_detail),
            ) {
                if (isAppPinned) {
                    ActiveBadge()
                } else {
                    WooPosButtonSmall(
                        modifier = Modifier.semantics { contentDescription = setUpAppPinningLabel },
                        text = stringResource(R.string.woopos_security_set_up),
                        onClick = onSetUpAppPinning,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveBadge() {
    Row(
        modifier = Modifier
            .background(WooPosTheme.colors.default, RoundedCornerShape(WooPosCornerRadius.Small.value))
            .padding(horizontal = WooPosSpacing.Small.value, vertical = WooPosSpacing.XSmall.value),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value),
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_security_app_pinning_active),
            style = WooPosTypography.Caption,
            color = WooPosTheme.colors.onDefault,
        )
        Icon(
            imageVector = WooPosIcons.Check,
            contentDescription = null,
            tint = WooPosTheme.colors.onDefault,
            modifier = Modifier.size(WooPosIconSize.XSmall.value),
        )
    }
}

@Composable
private fun SecurityCard(title: String, content: @Composable () -> Unit) {
    WooPosCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            WooPosText(
                text = title,
                style = WooPosTypography.BodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = WooPosSpacing.Medium.value)
                    .padding(top = WooPosSpacing.Medium.value)
                    .semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun SecurityDivider() {
    HorizontalDivider(modifier = Modifier.padding(horizontal = WooPosSpacing.Medium.value))
}

@Composable
private fun SecurityToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = WooPosSpacing.Small.value * 2),
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(contentPadding)
            .padding(horizontal = WooPosSpacing.Medium.value),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
    ) {
        SecurityRowText(title, subtitle, Modifier.weight(1f))
        WooPosSwitch(checked = checked)
    }
}

@Composable
private fun lastRowPadding(extra: Dp = WooPosSpacing.None.value) = PaddingValues(
    top = WooPosSpacing.Small.value + extra,
    bottom = WooPosSpacing.Medium.value + extra,
)

@Composable
private fun SecurityRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    contentPadding: PaddingValues = lastRowPadding(),
    action: @Composable (stacked: Boolean) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier.fillMaxWidth().padding(contentPadding).padding(horizontal = WooPosSpacing.Medium.value),
    ) {
        val stacked = maxWidth < ROW_MIN_WIDTH * fontScale
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value)) {
                SecurityRowText(title, subtitle)
                action(true)
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
            ) {
                SecurityRowText(title, subtitle, Modifier.weight(1f))
                action(false)
            }
        }
    }
}

@Composable
private fun SecurityRowText(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    if (subtitle != null) {
        WooPosSettingsDetailsMenuItemInfo(
            modifier = modifier,
            title = title,
            subtitle = subtitle,
            subtitleColor = WooPosTheme.colors.secondaryText,
        )
    } else {
        WooPosText(title, style = WooPosTypography.BodyMedium, modifier = modifier)
    }
}

@Composable
private fun CashierActions(stacked: Boolean, onChange: () -> Unit, onDelete: () -> Unit) {
    val change = stringResource(R.string.woopos_security_change)
    val delete = stringResource(R.string.woopos_security_delete)
    val changeLabel = stringResource(R.string.woopos_security_change_cashier_pin)
    val deleteLabel = stringResource(R.string.woopos_security_delete_cashier_pin)
    val deleteColor = WooPosTheme.colors.onSurfaceError
    if (stacked) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value)) {
            WooPosOutlinedButtonSmall(
                modifier = Modifier.semantics { contentDescription = changeLabel },
                text = change,
                onClick = onChange,
            )
            WooPosOutlinedButtonSmall(
                modifier = Modifier.semantics { contentDescription = deleteLabel },
                text = delete,
                onClick = onDelete,
            )
        }
    } else {
        WooPosOverflowMenu(
            contentDescription = stringResource(R.string.woopos_security_cashier_pin_actions),
            items = listOf(
                WooPosOverflowMenuItem(
                    label = change,
                    contentDescription = changeLabel,
                    icon = R.drawable.ic_edit_filled_24dp,
                    onClick = onChange,
                ),
                WooPosOverflowMenuItem(
                    label = delete,
                    color = deleteColor,
                    contentDescription = deleteLabel,
                    icon = R.drawable.ic_delete_24dp,
                    onClick = onDelete,
                ),
            )
        )
    }
}

@Composable
private fun LockSettingsCard(
    preferences: WooPosLockPreferences,
    saveFailed: Boolean,
    onBackgroundLockChanged: (Boolean) -> Unit,
    onAfterSaleLockChanged: (Boolean) -> Unit,
    onInactivityTimeoutChanged: (WooPosInactivityLockTimeout) -> Unit,
) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val inactivityTimeout = preferences.inactivityTimeout
    SecurityCard(stringResource(R.string.woopos_security_lock_settings)) {
        val inset = WooPosSpacing.Small.value
        if (saveFailed) {
            WooPosText(
                text = stringResource(R.string.woopos_security_lock_settings_save_failed),
                modifier = Modifier
                    .padding(horizontal = WooPosSpacing.Medium.value)
                    .padding(top = inset),
                style = WooPosTypography.BodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        SecurityToggle(
            stringResource(R.string.woopos_security_lock_on_background),
            preferences.locksInBackground,
            onBackgroundLockChanged,
            contentPadding = PaddingValues(top = if (saveFailed) inset else inset * 2, bottom = inset * 2),
        )
        SecurityDivider()
        SecurityToggle(
            stringResource(R.string.woopos_security_lock_after_sale),
            preferences.locksAfterSale,
            onAfterSaleLockChanged,
        )
        SecurityDivider()
        val selectionLabel = stringResource(
            R.string.woopos_security_lock_after_selection,
            inactivityLabel(inactivityTimeout),
        )
        SecurityRow(
            title = stringResource(R.string.woopos_security_lock_after),
            modifier = Modifier.clickable(
                role = Role.Button,
                onClickLabel = selectionLabel,
                onClick = { pickerOpen = true },
            ),
            contentPadding = lastRowPadding(extra = inset),
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.XSmall.value),
                ) {
                    WooPosText(
                        inactivityLabel(inactivityTimeout),
                        style = WooPosTypography.BodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_drop_down),
                        contentDescription = null,
                        modifier = Modifier.size(WooPosIconSize.XSmall.value),
                    )
                }
                DropdownMenu(
                    modifier = Modifier
                        .reportWooPosUserActivity()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    expanded = pickerOpen,
                    onDismissRequest = { pickerOpen = false },
                ) {
                    WooPosInactivityLockTimeout.entries.forEach { timeout ->
                        DropdownMenuItem(
                            modifier = Modifier.semantics { selected = timeout == inactivityTimeout },
                            text = { WooPosText(inactivityLabel(timeout), style = WooPosTypography.BodyMedium) },
                            onClick = {
                                onInactivityTimeoutChanged(timeout)
                                pickerOpen = false
                            },
                            trailingIcon = if (timeout == inactivityTimeout) {
                                {
                                    Icon(
                                        imageVector = WooPosIcons.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(WooPosIconSize.XSmall.value),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun inactivityLabel(timeout: WooPosInactivityLockTimeout): String = when (timeout) {
    WooPosInactivityLockTimeout.NEVER -> stringResource(R.string.woopos_security_never)
    else -> pluralStringResource(R.plurals.woopos_security_minutes, timeout.minutes, timeout.minutes)
}

@WooPosPreview
@Composable
fun WooPosSettingsSecurityScreenPreview() {
    SecurityScreenPreview(WooPosSettingsSecurityState.Off)
}

@WooPosPreview
@Composable
fun WooPosSettingsSecurityScreenProtectedPreview() {
    SecurityScreenPreview(
        WooPosSettingsSecurityState.Protected(
            hasCashierPIN = false,
            removalFailed = false,
            lockPreferences = WooPosLockPreferences(),
        )
    )
}

@WooPosPreview
@Composable
fun WooPosSettingsSecurityScreenCashierSetPreview() {
    SecurityScreenPreview(
        WooPosSettingsSecurityState.Protected(
            hasCashierPIN = true,
            removalFailed = true,
            lockPreferences = WooPosLockPreferences(),
        ),
        isAppPinned = true,
    )
}

@Composable
private fun SecurityScreenPreview(state: WooPosSettingsSecurityState, isAppPinned: Boolean = false) {
    WooPosTheme {
        WooPosSettingsSecurityScreen(
            state,
            onLearnMore = {},
            onSetUpPIN = {},
            onProtectionTurnedOff = {},
            onChangePIN = {},
            onDeleteCashierPIN = {},
            onBackgroundLockChanged = {},
            onAfterSaleLockChanged = {},
            onInactivityTimeoutChanged = {},
            isAppPinned = isAppPinned,
            onSetUpAppPinning = {},
        )
    }
}

private val ROW_MIN_WIDTH = 300.dp
