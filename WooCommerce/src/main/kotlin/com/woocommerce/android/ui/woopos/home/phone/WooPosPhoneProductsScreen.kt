package com.woocommerce.android.ui.woopos.home.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBackgroundOverlay
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularIconButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosSearchInputState
import com.woocommerce.android.ui.woopos.common.composeui.component.toItemsUIEvent
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.home.items.WOO_POS_ITEMS_TOOLBAR_HEIGHT
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsContent
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsToolbar
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsToolbarViewState
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsToolbarViewState.SearchState
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsUIEvent
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.home.items.coupons.WooPosCouponsScreen
import com.woocommerce.android.ui.woopos.home.items.coupons.WooPosCouponsViewModel
import com.woocommerce.android.ui.woopos.home.items.coupons.search.WooPosCouponsSearchScreen
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsScreen
import com.woocommerce.android.ui.woopos.home.items.search.WooPosItemsSearchScreen
import com.woocommerce.android.ui.woopos.home.items.variations.WooPosVariationsScreen
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarState.Menu
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarViewModel
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosToolbarPopUpMenu
import com.woocommerce.android.ui.woopos.roles.approval.LocalWooPosRequestApproval

@Composable
fun WooPosPhoneProductsScreen(
    modifier: Modifier = Modifier,
    itemsViewModel: WooPosItemsViewModel = hiltViewModel(),
    toolbarViewModel: WooPosHomeFloatingToolbarViewModel = hiltViewModel(),
) {
    val itemsState by itemsViewModel.viewState.collectAsState()
    val toolbarState by toolbarViewModel.state.collectAsState()
    val requestApproval = LocalWooPosRequestApproval.current
    val canCreateCoupon = if (itemsState is WooPosItemsToolbarViewState.CouponList) {
        val couponsViewModel: WooPosCouponsViewModel = hiltViewModel()
        val couponsState by couponsViewModel.viewState.collectAsState()
        couponsState.canCreateCoupon
    } else {
        false
    }
    LaunchedEffect(canCreateCoupon) {
        toolbarViewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnOutsideOfToolbarMenuClicked)
    }

    WooPosPhoneProductsContent(
        modifier = modifier,
        itemsState = itemsState,
        menu = toolbarState.menu,
        onMenuClicked = {
            toolbarViewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked(canCreateCoupon))
        },
        onMenuDismissed = {
            toolbarViewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnOutsideOfToolbarMenuClicked)
        },
        onMenuItemClicked = { menuItem ->
            toolbarViewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(menuItem))
            if (menuItem == Menu.MenuItem.CreateCoupon && canCreateCoupon) {
                itemsViewModel.onUIEventWithApproval(WooPosItemsUIEvent.AddCouponIconClicked, requestApproval)
            }
        },
        onItemsUIEvent = { event -> itemsViewModel.onUIEventWithApproval(event, requestApproval) },
    )
}

@Composable
private fun WooPosPhoneProductsContent(
    itemsState: WooPosItemsToolbarViewState,
    menu: Menu,
    onMenuClicked: () -> Unit,
    onMenuDismissed: () -> Unit,
    onMenuItemClicked: (Menu.MenuItem) -> Unit,
    onItemsUIEvent: (WooPosItemsUIEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            WooPosItemsToolbar(
                modifier = Modifier.padding(end = WooPosSpacing.Medium.value),
                state = itemsState,
                onTabClicked = { onItemsUIEvent(WooPosItemsUIEvent.OnTabClicked(it)) },
                onSearchEvent = { onItemsUIEvent(it.toItemsUIEvent()) },
                onBackClicked = { onItemsUIEvent(WooPosItemsUIEvent.BackFromVariationsClicked) },
                onAddCouponEvent = { onItemsUIEvent(WooPosItemsUIEvent.AddCouponIconClicked) },
                trailingContent = if (itemsState.backNavigation) {
                    null
                } else {
                    { PhoneMenuButton(onMenuClicked) }
                },
                showAddCouponButton = false,
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))

            val productsListState = rememberLazyListState()
            val couponsListState = rememberLazyListState()
            WooPosItemsContent(
                state = itemsState,
                productsContent = {
                    WooPosProductsScreen(
                        modifier = Modifier.padding(horizontal = WooPosSpacing.Medium.value),
                        listState = productsListState,
                    )
                },
                couponsContent = {
                    WooPosCouponsScreen(
                        modifier = Modifier.padding(horizontal = WooPosSpacing.Medium.value),
                        listState = couponsListState,
                    )
                },
                productsSearchContent = { WooPosItemsSearchScreen() },
                couponsSearchContent = { WooPosCouponsSearchScreen() },
                variationsContent = { data ->
                    WooPosVariationsScreen(
                        modifier = Modifier.padding(horizontal = WooPosSpacing.Medium.value),
                        variableProductData = data,
                        onBackClicked = {
                            onItemsUIEvent(WooPosItemsUIEvent.BackFromVariationsClicked)
                        },
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }

        WooPosBackgroundOverlay(
            modifier = Modifier.fillMaxSize(),
            isVisible = menu is Menu.Visible,
            onClick = onMenuDismissed,
        )

        if (menu is Menu.Visible) {
            WooPosToolbarPopUpMenu(
                menuItems = menu.items,
                activeRole = menu.activeRole,
                onClick = onMenuItemClicked,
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

@Composable
private fun PhoneMenuButton(onClick: () -> Unit) {
    WooPosCircularIconButton(
        icon = ImageVector.vectorResource(R.drawable.ic_more_horiz_24dp),
        contentDescription = stringResource(R.string.woopos_menu_toolbar_content_description),
        onClick = onClick,
    )
}

@Composable
@WooPosPreview
fun WooPosPhoneProductsScreenPreview() {
    val tabs = listOf(
        WooPosItemsToolbarViewState.Tab.Products(
            name = "Products",
            highlightLevel = WooPosItemsToolbarViewState.Tab.HighlightLevel.Full,
        ),
        WooPosItemsToolbarViewState.Tab.Coupons(
            name = "Coupons",
            highlightLevel = WooPosItemsToolbarViewState.Tab.HighlightLevel.Normal,
        ),
    )
    WooPosTheme {
        WooPosPhoneProductsContent(
            itemsState = WooPosItemsToolbarViewState.ProductList(
                tabs = tabs,
                search = SearchState.Visible(WooPosSearchInputState.Closed),
            ),
            menu = Menu.Hidden,
            onMenuClicked = {},
            onMenuDismissed = {},
            onMenuItemClicked = {},
            onItemsUIEvent = {},
        )
    }
}
