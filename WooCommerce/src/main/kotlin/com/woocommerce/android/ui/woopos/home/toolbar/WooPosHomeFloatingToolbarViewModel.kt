package com.woocommerce.android.ui.woopos.home.toolbar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.cardreader.connection.event.BatteryStatus
import com.woocommerce.android.cardreader.connection.event.CardReaderBatteryStatus
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatus
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionController
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionControllerFactory
import com.woocommerce.android.ui.woopos.featureflags.WooPosParkedCartsEnabled
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.home.items.coupons.WooPosCouponCreationAvailability
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarState.Menu
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent.MenuItemClicked
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent.OnOutsideOfToolbarMenuClicked
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.util.WooPosNetworkStatus
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ExitTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.GoToOrdersTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ParkedCartsMenuItemTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.viewmodel.ResourceProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WooPosHomeFloatingToolbarViewModel @Inject constructor(
    private val cardReaderFacade: WooPosCardReaderFacade,
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender,
    private val networkStatus: WooPosNetworkStatus,
    private val resourceProvider: ResourceProvider,
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val effectiveReaderStatusProvider: WooPosEffectiveReaderStatusProvider,
    controllerFactory: WooPosCardReaderConnectionControllerFactory,
    private val accessSession: WooPosAccessSession,
    private val autoLock: WooPosAutoLock,
    private val menuAvailability: WooPosMenuAvailability,
    couponCreationAvailability: WooPosCouponCreationAvailability,
    private val isParkedCartsEnabled: WooPosParkedCartsEnabled,
    private val parkedCartsRepository: WooPosParkedCartsRepository,
) : ViewModel() {

    private val controller: WooPosCardReaderConnectionController by lazy {
        controllerFactory.create(viewModelScope)
    }

    private val _state = MutableStateFlow(
        WooPosHomeFloatingToolbarState(
            cardReaderStatus = WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.NotConnected,
            menu = WooPosHomeFloatingToolbarState.Menu.Hidden,
        )
    )
    val state: StateFlow<WooPosHomeFloatingToolbarState> = _state

    private val canCreateCoupon: StateFlow<Boolean> = couponCreationAvailability.isAvailable
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // The menu is built synchronously when opened, so the suspend check runs once up front.
    private var showsParkedCarts = false

    init {
        viewModelScope.launch {
            showsParkedCarts = isParkedCartsEnabled()
            parkedCartsRepository.parkedCount.collect { refreshVisibleMenuItems() }
        }
        viewModelScope.launch { accessSession.state.collect { hideMenu() } }
        viewModelScope.launch { canCreateCoupon.collect { hidePhoneMenuIfItemsChanged() } }
        viewModelScope.launch {
            autoLock.isPaymentInProgress.collect {
                if (accessSession.isEnabled) hideMenu()
            }
        }
        viewModelScope.launch {
            menuAvailability.isMenuEnabled.collect { isEnabled ->
                _state.value = _state.value.copy(isMenuEnabled = isEnabled)
                if (!isEnabled) hideMenu()
            }
        }
        viewModelScope.launch {
            effectiveReaderStatusProvider.flow
                .flatMapLatest { effective ->
                    when (effective) {
                        WooPosEffectiveReaderStatus.RemoteConnected -> flowOf(
                            WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected(
                                batteryState = WooPosHomeFloatingToolbarState.BatteryState.NOMINAL
                            )
                        )
                        WooPosEffectiveReaderStatus.BluetoothConnected ->
                            cardReaderFacade.batteryStatus
                                .map { batteryStatus ->
                                    WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected(
                                        batteryState = mapBatteryState(batteryStatus)
                                    )
                                }
                        WooPosEffectiveReaderStatus.Reconnecting -> flowOf(
                            WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Reconnecting
                        )
                        WooPosEffectiveReaderStatus.Connecting,
                        WooPosEffectiveReaderStatus.Disconnected -> flowOf(
                            WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.NotConnected
                        )
                    }
                }
                .collect { cardReaderStatus ->
                    _state.value = _state.value.copy(cardReaderStatus = cardReaderStatus)
                }
        }
    }

    internal fun onUiEvent(
        event: WooPosHomeFloatingToolbarUIEvent,
        requestApproval: (WooPosApprovalAction, () -> Unit) -> Unit,
    ) {
        val currentState = _state.value
        if (currentState.menu is WooPosHomeFloatingToolbarState.Menu.Visible && event !is MenuItemClicked) {
            hideMenu()
            return
        }

        when (event) {
            is OnToolbarMenuClicked -> showMenu(Menu.Kind.TABLET)

            OnPhoneMenuClicked -> showMenu(Menu.Kind.PHONE)

            OnCardReaderStatusClicked -> handleOnCardReaderStatusClicked()

            is MenuItemClicked -> handleMenuItemClicked(event, requestApproval)

            is OnOutsideOfToolbarMenuClicked -> {
                // Do nothing as the menu is hidden already, but we need to pass the event here anyway
            }
        }
    }

    private fun handleMenuItemClicked(
        event: MenuItemClicked,
        requestApproval: (WooPosApprovalAction, () -> Unit) -> Unit,
    ) {
        hideMenu()
        if (!menuAvailability.isMenuEnabled.value) return

        when (event.menuItem) {
            is Menu.MenuItem.Lock -> viewModelScope.launch { autoLock.lockManually() }

            Menu.MenuItem.Orders -> {
                viewModelScope.launch {
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.NavigationEvent.ToOrders)
                    analyticsTracker.track(GoToOrdersTapped)
                }
            }

            is Menu.MenuItem.ParkedCarts -> {
                viewModelScope.launch {
                    analyticsTracker.track(ParkedCartsMenuItemTapped)
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.NavigationEvent.ToParkedCarts)
                }
            }

            Menu.MenuItem.Settings -> {
                viewModelScope.launch {
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.NavigationEvent.ToSettings)
                }
            }

            Menu.MenuItem.Exit ->
                viewModelScope.launch {
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.ExitPosClicked)
                    analyticsTracker.track(ExitTapped)
                }

            Menu.MenuItem.CreateCoupon -> requestApproval(WooPosApprovalAction.CreateCoupon) {
                if (canCreateCoupon.value) {
                    viewModelScope.launch {
                        childrenToParentEventSender.sendToParent(ChildToParentEvent.CreateCouponClicked)
                    }
                }
            }
        }
    }

    private fun showMenu(kind: Menu.Kind) {
        if (!menuAvailability.isMenuEnabled.value) return
        _state.value = _state.value.copy(
            menu = Menu.Visible(
                kind = kind,
                items = when (kind) {
                    Menu.Kind.TABLET -> tabletMenuItems()
                    Menu.Kind.PHONE -> phoneMenuItems()
                },
                activeRole = accessSession.state.value.activeRole,
            )
        )
    }

    private fun hidePhoneMenuIfItemsChanged() {
        val menu = _state.value.menu
        if (menu is Menu.Visible && menu.kind == Menu.Kind.PHONE && menu.items != phoneMenuItems()) hideMenu()
    }

    private fun refreshVisibleMenuItems() {
        val menu = _state.value.menu as? Menu.Visible ?: return
        val items = when (menu.kind) {
            Menu.Kind.TABLET -> tabletMenuItems()
            Menu.Kind.PHONE -> phoneMenuItems()
        }
        _state.value = _state.value.copy(menu = menu.copy(items = items))
    }

    private fun hideMenu() {
        _state.value = _state.value.copy(menu = WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    private fun handleOnCardReaderStatusClicked() {
        when (_state.value.cardReaderStatus) {
            is WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected -> {
                viewModelScope.launch {
                    controller.disconnect()
                }
            }

            WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.NotConnected -> {
                if (!networkStatus.isConnected()) {
                    viewModelScope.launch {
                        childrenToParentEventSender.sendToParent(
                            ChildToParentEvent.ToastMessageDisplayed(
                                message = resourceProvider.getString(R.string.woopos_no_internet_message)
                            )
                        )
                    }
                } else {
                    viewModelScope.launch {
                        childrenToParentEventSender.sendToParent(ChildToParentEvent.ShowCardReaderConnectionDialog)
                    }
                }
            }

            WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Reconnecting -> {
                cardReaderFacade.cancelReconnection()
            }
        }
    }

    private fun mapBatteryState(status: CardReaderBatteryStatus): WooPosHomeFloatingToolbarState.BatteryState {
        return when (status) {
            is CardReaderBatteryStatus.StatusChanged -> when (status.batteryStatus) {
                BatteryStatus.CRITICAL -> WooPosHomeFloatingToolbarState.BatteryState.CRITICAL
                BatteryStatus.LOW -> WooPosHomeFloatingToolbarState.BatteryState.LOW
                BatteryStatus.NOMINAL, BatteryStatus.UNKNOWN -> WooPosHomeFloatingToolbarState.BatteryState.NOMINAL
            }
            CardReaderBatteryStatus.Warning -> WooPosHomeFloatingToolbarState.BatteryState.LOW
            CardReaderBatteryStatus.Unknown -> WooPosHomeFloatingToolbarState.BatteryState.NOMINAL
        }
    }

    private fun tabletMenuItems(): List<Menu.MenuItem> = buildList {
        add(Menu.MenuItem.Orders)
        parkedCartsMenuItem()?.let { add(it) }
        add(Menu.MenuItem.Settings)
        lockMenuItem()?.let { add(it) }
        add(Menu.MenuItem.Exit)
    }

    private fun phoneMenuItems(): List<Menu.MenuItem> = buildList {
        if (canCreateCoupon.value) add(Menu.MenuItem.CreateCoupon)
        add(Menu.MenuItem.Settings)
        add(Menu.MenuItem.Orders)
        parkedCartsMenuItem()?.let { add(it) }
        lockMenuItem()?.let { add(it) }
        add(Menu.MenuItem.Exit)
    }

    private fun parkedCartsMenuItem(): Menu.MenuItem.ParkedCarts? =
        if (showsParkedCarts) Menu.MenuItem.ParkedCarts(count = parkedCartsRepository.parkedCount.value) else null

    private fun lockMenuItem(): Menu.MenuItem.Lock? =
        if (accessSession.isEnabled) Menu.MenuItem.Lock(enabled = !autoLock.isPaymentInProgress.value) else null
}
