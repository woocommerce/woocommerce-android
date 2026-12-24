package com.woocommerce.android.ui.woopos.home.toolbar

import com.woocommerce.android.R
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.connection.event.BatteryStatus
import com.woocommerce.android.cardreader.connection.event.CardReaderBatteryStatus
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionController
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionControllerFactory
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveredReader
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderSession
import com.woocommerce.android.ui.woopos.featureflags.WooPosParkedCartsEnabled
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.home.items.coupons.WooPosCouponCreationAvailability
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarState.BatteryState
import com.woocommerce.android.ui.woopos.home.toolbar.WooPosHomeFloatingToolbarState.Menu.MenuItem
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.WooPosNetworkStatus
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ExitTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ParkedCartsMenuItemTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.InetAddress

@ExperimentalCoroutinesApi
class WooPosHomeFloatingToolbarViewModelTest {
    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    private val cardReaderFacade: WooPosCardReaderFacade = mock {
        on { readerStatus }.thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        on { batteryStatus }.thenReturn(flowOf(CardReaderBatteryStatus.Unknown))
    }
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender = mock()
    private val networkStatus: WooPosNetworkStatus = mock()
    private val resourceProvider: ResourceProvider = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val accessState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unprotected)
    private val accessSession: WooPosAccessSession = mock { on { state }.thenReturn(accessState) }
    private val isPaymentInProgress = MutableStateFlow(false)
    private val autoLock: WooPosAutoLock = mock { on { isPaymentInProgress }.thenReturn(isPaymentInProgress) }
    private val menuAvailability = WooPosMenuAvailability()
    private val controller: WooPosCardReaderConnectionController = mock()
    private val controllerFactory: WooPosCardReaderConnectionControllerFactory = mock {
        on { create(any()) }.thenReturn(controller)
    }
    private val couponCreationAvailability = WooPosCouponCreationAvailability()
    private val createCouponClicked =
        WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(WooPosHomeFloatingToolbarState.Menu.MenuItem.CreateCoupon)
    private val remoteReaderSession: WooPosRemoteReaderSession = mock {
        on { state }.thenReturn(MutableStateFlow(WooPosRemoteReaderSession.State.Idle))
    }
    private val parkedCartsEnabled: WooPosParkedCartsEnabled = mock {
        on { invoke() }.thenReturn(false)
    }
    private val parkedCount = MutableStateFlow<Int?>(null)
    private val parkedCartsRepository: WooPosParkedCartsRepository = mock {
        on { parkedCount }.thenReturn(parkedCount)
    }

    @Test
    fun `given card reader status is NotConnected, when initialized, then state should be NotConnected`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        val viewModel = createViewModel()

        // THEN
        assertThat(viewModel.state.value.cardReaderStatus)
            .isEqualTo(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.NotConnected)
    }

    @Test
    fun `given card reader status is Connected, when initialized, then state should be Connected`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        val viewModel = createViewModel()

        // THEN
        assertThat(viewModel.state.value.cardReaderStatus)
            .isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
    }

    @Test
    fun `given card reader status is Connecting, when initialized, then state should be NotConnected`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connecting))
        val viewModel = createViewModel()

        // THEN
        assertThat(viewModel.state.value.cardReaderStatus)
            .isEqualTo(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.NotConnected)
    }

    @Test
    fun `given lock flag disabled, when menu opens, then only Orders Settings and Exit are shown`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(false)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        assertThat(viewModel.state.value.menu)
            .isEqualTo(
                WooPosHomeFloatingToolbarState.Menu.Visible(
                    WooPosHomeFloatingToolbarState.Menu.Kind.TABLET,
                    listOf(
                        WooPosHomeFloatingToolbarState.Menu.MenuItem.Orders,
                        WooPosHomeFloatingToolbarState.Menu.MenuItem.Settings,
                        WooPosHomeFloatingToolbarState.Menu.MenuItem.Exit,
                    ),
                    activeRole = null,
                )
            )
    }

    @Test
    fun `when OnOutsideOfToolbarMenuClicked passed and menu is visible, then menu should be hidden`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnOutsideOfToolbarMenuClicked)

        // THEN
        assertThat(viewModel.state.value.menu)
            .isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `when ConnectToAReaderClicked passed, then show connection dialog event should be sent`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        whenever(networkStatus.isConnected()).thenReturn(true)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked)

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ShowCardReaderConnectionDialog)
    }

    @Test
    fun `when MenuItemClicked with ExitPosClicked, then ExitPosClicked event should be sent`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val menuItem = WooPosHomeFloatingToolbarState.Menu.MenuItem.Exit

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(menuItem))

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ExitPosClicked)
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `given card reader status is Connected, when OnCardReaderStatusClicked, then disconnect from reader should be called`() =
        runTest {
            // GIVEN
            whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked)

            // THEN
            verify(controller).disconnect()
        }

    @Test
    fun `given card reader status is NotConnected, when OnCardReaderStatusClicked, then show connection dialog event should be sent`() =
        runTest {
            // GIVEN
            whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            whenever(networkStatus.isConnected()).thenReturn(true)
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked)

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ShowCardReaderConnectionDialog)
        }

    @Test
    fun `given there is no internet, when trying to connect card reader, then trigger proper event`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(false)
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        whenever(resourceProvider.getString(R.string.woopos_no_internet_message)).thenReturn("No internet")

        // WHEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked)

        // THEN
        verify(childrenToParentEventSender).sendToParent(
            ChildToParentEvent.ToastMessageDisplayed(
                message = "No internet"
            )
        )
    }

    @Test
    fun `given there is no internet, when trying to connect card reader, then show connection dialog event is not sent`() =
        runTest {
            // GIVEN
            whenever(networkStatus.isConnected()).thenReturn(false)
            whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            whenever(resourceProvider.getString(R.string.woopos_no_internet_message)).thenReturn("No internet")

            // WHEN
            val viewModel = createViewModel()
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked)

            // THEN
            verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.ShowCardReaderConnectionDialog)
        }

    @Test
    fun `when Exit menu item is clicked, then should track analytics event`() = runTest {
        val viewModel = createViewModel()
        val menuItem = WooPosHomeFloatingToolbarState.Menu.MenuItem.Exit
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(menuItem))

        verify(analyticsTracker).track(ExitTapped)
    }

    @Test
    fun `when Settings MenuItemClicked, then ToSettings navigation event should be sent`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val menuItem = WooPosHomeFloatingToolbarState.Menu.MenuItem.Settings

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(menuItem))

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.NavigationEvent.ToSettings)
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `when Orders MenuItemClicked, then ToOrders navigation event should be sent`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val menuItem = WooPosHomeFloatingToolbarState.Menu.MenuItem.Orders

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(menuItem))

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.NavigationEvent.ToOrders)
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `given card payment is capturing, when menu button clicked, then menu stays closed until capture ends`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        menuAvailability.onAwaitingPaymentResultChanged(isAwaitingResult = true)

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        assertThat(viewModel.state.value.isMenuEnabled).isFalse()
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)

        // WHEN
        menuAvailability.onAwaitingPaymentResultChanged(isAwaitingResult = false)
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        assertThat(viewModel.state.value.isMenuEnabled).isTrue()
        assertThat(viewModel.state.value.menu).isInstanceOf(WooPosHomeFloatingToolbarState.Menu.Visible::class.java)
    }

    @Test
    fun `given menu is open, when card payment capture starts, then menu closes`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        menuAvailability.onAwaitingPaymentResultChanged(isAwaitingResult = true)

        // THEN
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `given card payment is capturing, when Orders clicked in a menu still on screen, then Orders does not open`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)
        menuAvailability.onAwaitingPaymentResultChanged(isAwaitingResult = true)

        // WHEN
        viewModel.onUiEvent(
            WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(WooPosHomeFloatingToolbarState.Menu.MenuItem.Orders)
        )

        // THEN
        verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.NavigationEvent.ToOrders)
    }

    @Test
    fun `given card reader status is Reconnecting, when initialized, then state should be Reconnecting`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Reconnecting))
        val viewModel = createViewModel()

        // THEN
        assertThat(viewModel.state.value.cardReaderStatus)
            .isEqualTo(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Reconnecting)
    }

    @Test
    fun `given card reader status is Reconnecting, when OnCardReaderStatusClicked, then cancelReconnection should be called`() =
        runTest {
            // GIVEN
            whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Reconnecting))
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnCardReaderStatusClicked)

            // THEN
            verify(cardReaderFacade).cancelReconnection()
        }

    @Test
    fun `given connected with nominal battery, when initialized, then battery state should be NOMINAL`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        whenever(cardReaderFacade.batteryStatus).thenReturn(
            flowOf(CardReaderBatteryStatus.StatusChanged(0.8f, BatteryStatus.NOMINAL, false))
        )

        // WHEN
        val viewModel = createViewModel()

        // THEN
        val status = viewModel.state.value.cardReaderStatus
        assertThat(status).isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
        assertThat((status as WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected).batteryState)
            .isEqualTo(BatteryState.NOMINAL)
    }

    @Test
    fun `given connected with low battery, when initialized, then battery state should be LOW`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        whenever(cardReaderFacade.batteryStatus).thenReturn(
            flowOf(CardReaderBatteryStatus.StatusChanged(0.2f, BatteryStatus.LOW, false))
        )

        // WHEN
        val viewModel = createViewModel()

        // THEN
        val status = viewModel.state.value.cardReaderStatus
        assertThat(status).isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
        assertThat((status as WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected).batteryState)
            .isEqualTo(BatteryState.LOW)
    }

    @Test
    fun `given connected with critical battery, when initialized, then battery state should be CRITICAL`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        whenever(cardReaderFacade.batteryStatus).thenReturn(
            flowOf(CardReaderBatteryStatus.StatusChanged(0.05f, BatteryStatus.CRITICAL, false))
        )

        // WHEN
        val viewModel = createViewModel()

        // THEN
        val status = viewModel.state.value.cardReaderStatus
        assertThat(status).isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
        assertThat((status as WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected).batteryState)
            .isEqualTo(BatteryState.CRITICAL)
    }

    @Test
    fun `given connected with battery warning, when initialized, then battery state should be LOW`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        whenever(cardReaderFacade.batteryStatus).thenReturn(flowOf(CardReaderBatteryStatus.Warning))

        // WHEN
        val viewModel = createViewModel()

        // THEN
        val status = viewModel.state.value.cardReaderStatus
        assertThat(status).isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
        assertThat((status as WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected).batteryState)
            .isEqualTo(BatteryState.LOW)
    }

    @Test
    fun `given connected with unknown battery, when initialized, then battery state should be NOMINAL`() = runTest {
        // GIVEN
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        whenever(cardReaderFacade.batteryStatus).thenReturn(flowOf(CardReaderBatteryStatus.Unknown))

        // WHEN
        val viewModel = createViewModel()

        // THEN
        val status = viewModel.state.value.cardReaderStatus
        assertThat(status).isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
        assertThat((status as WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected).batteryState)
            .isEqualTo(BatteryState.NOMINAL)
    }

    @Test
    fun `given remote session is Connected, when initialized, then state should be Connected`() = runTest {
        // GIVEN
        val phone = WooPosDiscoveredReader.Phone(
            serviceName = "woopos-remote-test",
            deviceId = "test-device-id",
            name = "Andrey's phone",
            host = InetAddress.getByName("127.0.0.1"),
            port = 0,
            fingerprintBase64 = "fp",
            siteHash = "site-hash",
            siteUrlHash = null,
        )
        whenever(remoteReaderSession.state).thenReturn(
            MutableStateFlow(WooPosRemoteReaderSession.State.Connected(phone, readerSerial = "serial"))
        )

        // WHEN
        val viewModel = createViewModel()

        // THEN
        assertThat(viewModel.state.value.cardReaderStatus)
            .isInstanceOf(WooPosHomeFloatingToolbarState.WooPosCardReaderStatus.Connected::class.java)
    }

    @Test
    fun `given lock flag enabled, when menu reopens, then Lock POS appears once directly before Exit POS`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(true)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnOutsideOfToolbarMenuClicked)
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items.map { it.title }).containsExactly(
            R.string.woopos_orders_title,
            R.string.woopos_settings_title,
            R.string.woopos_lock_pos,
            R.string.woopos_exit_confirmation_title,
        )
    }

    @Test
    fun `given a payment in progress, when menu opens, then Lock POS is disabled`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(true)
        isPaymentInProgress.value = true
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items).contains(WooPosHomeFloatingToolbarState.Menu.MenuItem.Lock(enabled = false))
    }

    @Test
    fun `given an open protected menu, when payment activity changes, then stale lock controls close`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(true)
        val viewModel = createViewModel()

        for (paying in listOf(true, false)) {
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)
            assertThat(viewModel.state.value.menu).isInstanceOf(WooPosHomeFloatingToolbarState.Menu.Visible::class.java)

            // WHEN
            isPaymentInProgress.value = paying

            // THEN
            assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
        }
    }

    @Test
    fun `given Roles off and an open menu, when payment activity changes, then the menu stays open`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        isPaymentInProgress.value = true

        // THEN
        assertThat(viewModel.state.value.menu).isInstanceOf(WooPosHomeFloatingToolbarState.Menu.Visible::class.java)
    }

    @Test
    fun `given a Cashier unlock, when menu opens, then it shows the Cashier role`() = runTest {
        // GIVEN
        accessState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.activeRole).isEqualTo(WooPosLocalRole.CASHIER)
    }

    @Test
    fun `given an open menu, when POS locks, then the menu closes so its role cannot go stale`() = runTest {
        // GIVEN
        accessState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)

        // THEN
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `given an Admin unlock, when menu opens, then it shows the Admin role`() = runTest {
        // GIVEN
        accessState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
    }

    @Test
    fun `when Lock POS clicked, then session locks and menu closes without navigation`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(true)
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        viewModel.onUiEvent(
            WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(
                WooPosHomeFloatingToolbarState.Menu.MenuItem.Lock(enabled = true)
            )
        )

        // THEN
        verify(autoLock).lockManually()
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
        verify(childrenToParentEventSender, never()).sendToParent(any())
    }

    @Test
    fun `given coupon creation not allowed, when phone menu opens, then Settings Orders and Exit are shown`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(false)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.kind).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Kind.PHONE)
        assertThat(menu.items).containsExactly(
            WooPosHomeFloatingToolbarState.Menu.MenuItem.Settings,
            WooPosHomeFloatingToolbarState.Menu.MenuItem.Orders,
            WooPosHomeFloatingToolbarState.Menu.MenuItem.Exit,
        )
    }

    @Test
    fun `given coupon creation allowed, when phone menu opens, then Create coupon is the first item`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(false)
        allowCouponCreation()
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items).containsExactly(
            WooPosHomeFloatingToolbarState.Menu.MenuItem.CreateCoupon,
            WooPosHomeFloatingToolbarState.Menu.MenuItem.Settings,
            WooPosHomeFloatingToolbarState.Menu.MenuItem.Orders,
            WooPosHomeFloatingToolbarState.Menu.MenuItem.Exit,
        )
    }

    @Test
    fun `given lock flag enabled and a payment in progress, when phone menu opens, then disabled Lock is before Exit`() =
        runTest {
            // GIVEN
            whenever(accessSession.isEnabled).thenReturn(true)
            isPaymentInProgress.value = true
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

            // THEN
            val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
            assertThat(menu.items).containsExactly(
                WooPosHomeFloatingToolbarState.Menu.MenuItem.Settings,
                WooPosHomeFloatingToolbarState.Menu.MenuItem.Orders,
                WooPosHomeFloatingToolbarState.Menu.MenuItem.Lock(enabled = false),
                WooPosHomeFloatingToolbarState.Menu.MenuItem.Exit,
            )
        }

    @Test
    fun `given coupon creation allowed, when Create coupon clicked, then menu closes and parent is asked to create coupon`() =
        runTest {
            // GIVEN
            allowCouponCreation()
            val viewModel = createViewModel()
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

            // WHEN
            viewModel.onUiEvent(
                WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(
                    WooPosHomeFloatingToolbarState.Menu.MenuItem.CreateCoupon
                )
            )

            // THEN
            assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CreateCouponClicked)
        }

    @Test
    fun `given coupon creation not allowed, when Create coupon clicked, then no event is sent to parent`() = runTest {
        // GIVEN
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(
            WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(WooPosHomeFloatingToolbarState.Menu.MenuItem.CreateCoupon)
        )

        // THEN
        verify(childrenToParentEventSender, never()).sendToParent(any())
    }

    @Test
    fun `when Create coupon clicked, then menu closes and approval is requested before creating`() = runTest {
        // GIVEN
        allowCouponCreation()
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)
        var requestedAction: WooPosApprovalAction? = null

        // WHEN
        viewModel.onUiEvent(createCouponClicked) { action, _ -> requestedAction = action }

        // THEN
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
        assertThat(requestedAction).isEqualTo(WooPosApprovalAction.CreateCoupon)
        verify(childrenToParentEventSender, never()).sendToParent(any())
    }

    @Test
    fun `given approval requested for Create coupon, when approved, then parent is asked to create coupon`() =
        runTest {
            // GIVEN
            allowCouponCreation()
            val viewModel = createViewModel()
            lateinit var onApproved: () -> Unit
            viewModel.onUiEvent(createCouponClicked) { _, onApprovedCallback -> onApproved = onApprovedCallback }

            // WHEN
            onApproved()

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CreateCouponClicked)
        }

    @Test
    fun `given approval requested for Create coupon, when coupons tab is left before approval, then no event is sent`() =
        runTest {
            // GIVEN
            allowCouponCreation()
            val viewModel = createViewModel()
            lateinit var onApproved: () -> Unit
            viewModel.onUiEvent(createCouponClicked) { _, onApprovedCallback -> onApproved = onApprovedCallback }
            couponCreationAvailability.onCouponsTabSelectionChanged(isSelected = false)

            // WHEN
            onApproved()

            // THEN
            verify(childrenToParentEventSender, never()).sendToParent(any())
        }

    @Test
    fun `when another menu item clicked, then approval is not requested`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        var approvalRequested = false

        // WHEN
        viewModel.onUiEvent(
            WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(WooPosHomeFloatingToolbarState.Menu.MenuItem.Settings)
        ) { _, _ -> approvalRequested = true }

        // THEN
        assertThat(approvalRequested).isFalse()
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.NavigationEvent.ToSettings)
    }

    @Test
    fun `given phone menu is open, when coupon creation becomes available, then menu closes`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

        // WHEN
        allowCouponCreation()

        // THEN
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `given phone menu is open with Create coupon, when coupons tab is left, then menu closes`() = runTest {
        // GIVEN
        allowCouponCreation()
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

        // WHEN
        couponCreationAvailability.onCouponsTabSelectionChanged(isSelected = false)

        // THEN
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    @Test
    fun `given tablet menu is open and coupon creation available, when coupons tab is left, then menu stays open`() =
        runTest {
            // GIVEN
            allowCouponCreation()
            val viewModel = createViewModel()
            viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

            // WHEN
            couponCreationAvailability.onCouponsTabSelectionChanged(isSelected = false)

            // THEN
            assertThat(viewModel.state.value.menu)
                .isInstanceOf(WooPosHomeFloatingToolbarState.Menu.Visible::class.java)
        }

    @Test
    fun `given tablet menu is open, when coupon creation becomes available, then menu stays open`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        allowCouponCreation()

        // THEN
        assertThat(viewModel.state.value.menu).isInstanceOf(WooPosHomeFloatingToolbarState.Menu.Visible::class.java)
    }

    @Test
    fun `given enabled and count 2, when menu opens, then Parked carts (2) follows Orders`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(false)
        whenever(parkedCartsEnabled()).thenReturn(true)
        parkedCount.value = 2
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items).containsExactly(
            MenuItem.Orders,
            MenuItem.ParkedCarts(count = 2),
            MenuItem.Settings,
            MenuItem.Exit,
        )
    }

    @Test
    fun `given enabled and count 2, when phone menu opens, then Parked carts follows Orders`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(false)
        whenever(parkedCartsEnabled()).thenReturn(true)
        parkedCount.value = 2
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnPhoneMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items).containsExactly(
            MenuItem.Settings,
            MenuItem.Orders,
            MenuItem.ParkedCarts(count = 2),
            MenuItem.Exit,
        )
    }

    @Test
    fun `given disabled, when menu opens, then no ParkedCarts item`() = runTest {
        // GIVEN
        whenever(parkedCartsEnabled()).thenReturn(false)
        parkedCount.value = 2
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items.filterIsInstance<MenuItem.ParkedCarts>()).isEmpty()
    }

    @Test
    fun `given menu is open, when parked count changes, then the item shows the new count`() = runTest {
        // GIVEN
        whenever(parkedCartsEnabled()).thenReturn(true)
        val viewModel = createViewModel()
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.OnToolbarMenuClicked)

        // WHEN
        parkedCount.value = 3

        // THEN
        val menu = viewModel.state.value.menu as WooPosHomeFloatingToolbarState.Menu.Visible
        assertThat(menu.items).contains(MenuItem.ParkedCarts(count = 3))
    }

    @Test
    fun `when ParkedCarts clicked, then tracks the tap and sends ToParkedCarts`() = runTest {
        // GIVEN
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUiEvent(WooPosHomeFloatingToolbarUIEvent.MenuItemClicked(MenuItem.ParkedCarts(count = 1)))

        // THEN
        verify(analyticsTracker).track(ParkedCartsMenuItemTapped)
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.NavigationEvent.ToParkedCarts)
        assertThat(viewModel.state.value.menu).isEqualTo(WooPosHomeFloatingToolbarState.Menu.Hidden)
    }

    private fun createViewModel() = WooPosHomeFloatingToolbarViewModel(
        cardReaderFacade,
        childrenToParentEventSender,
        networkStatus,
        resourceProvider,
        analyticsTracker,
        WooPosEffectiveReaderStatusProvider(cardReaderFacade, remoteReaderSession),
        controllerFactory,
        accessSession,
        autoLock,
        menuAvailability,
        couponCreationAvailability,
        parkedCartsEnabled,
        parkedCartsRepository,
    )

    private fun WooPosHomeFloatingToolbarViewModel.onUiEvent(event: WooPosHomeFloatingToolbarUIEvent) =
        onUiEvent(event) { _, onApproved -> onApproved() }

    private fun allowCouponCreation() {
        couponCreationAvailability.onCouponsTabSelectionChanged(isSelected = true)
        couponCreationAvailability.onCouponsListReadinessChanged(isReady = true)
    }
}
