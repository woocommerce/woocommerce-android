package com.woocommerce.android.ui.woopos.home.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBackgroundOverlay
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.home.items.WOO_POS_ITEMS_TOOLBAR_HEIGHT
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarState.Menu
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarViewModel
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosToolbarPopUpMenu
import com.woocommerce.android.ui.woopos.roles.approval.LocalWooPosRequestApproval

@Composable
internal fun WooPosPhoneProductsMenu(
    modifier: Modifier = Modifier,
    toolbarViewModel: WooPosHomeFloatingToolbarViewModel = hiltViewModel(),
) {
    val toolbarState by toolbarViewModel.state.collectAsState()
    val requestApproval = LocalWooPosRequestApproval.current

    WooPosPhoneProductsMenu(
        menu = toolbarState.menu,
        onDismissed = {
            toolbarViewModel.onUiEvent(
                WooPosHomeFloatingToolbarUIEvent.OnOutsideOfToolbarMenuClicked,
                requestApproval,
            )
        },
        onItemClicked = { menuItem ->
            toolbarViewModel.onUiEvent(
                WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(menuItem),
                requestApproval,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun WooPosPhoneProductsMenu(
    menu: Menu,
    onDismissed: () -> Unit,
    onItemClicked: (Menu.MenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        WooPosBackgroundOverlay(
            modifier = Modifier.fillMaxSize(),
            isVisible = menu is Menu.Visible,
            onClick = onDismissed,
        )

        if (menu is Menu.Visible) {
            WooPosToolbarPopUpMenu(
                menuItems = menu.items,
                activeRole = menu.activeRole,
                onClick = onItemClicked,
                onDismiss = onDismissed,
                modifier = Modifier
                    .statusBarsPadding()
                    .align(Alignment.TopEnd)
                    .padding(
                        end = WooPosSpacing.Medium.value,
                        top = WOO_POS_ITEMS_TOOLBAR_HEIGHT,
                    )
            )
        }
    }
}
