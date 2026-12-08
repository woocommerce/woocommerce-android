package com.woocommerce.android.ui.woopos.settings

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventReceiver
import com.woocommerce.android.ui.woopos.home.WooPosParentToChildrenEventSender
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole.ADMIN
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole.CASHIER
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategory
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.PIN_APP
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.SEARCH_SETTINGS
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.TURN_ON
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@ExperimentalCoroutinesApi
class WooPosSettingsViewModelTest {

    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    @Rule
    @JvmField
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val childToParentEventReceiver: WooPosChildrenToParentEventReceiver = mock()
    private val parentToChildEventSender: WooPosParentToChildrenEventSender = mock()
    private val featureFlagRepository: FeatureFlagRepository = mock {
        on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true)
    }
    private val site = MutableStateFlow<SiteModel?>(SiteModel().apply { id = 1 })
    private val selectedSite: SelectedSite = mock {
        on { observe() }.thenReturn(site)
        on { getOrNull() }.thenAnswer { site.value }
    }
    private val sessionState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unlocked(ADMIN))
    private val sessionCurrent = MutableStateFlow(true)
    private val accessSession: WooPosAccessSession = mock {
        on { state }.thenReturn(sessionState)
        on { canRetainProtectedState(any()) }.thenAnswer {
            sessionCurrent.value && (sessionState.value.isLocked || sessionState.value.allows(it.getArgument(0)))
        }
        on { approvalScopeChanges }.thenReturn(combine(sessionState, sessionCurrent) { _, _ -> Unit })
        on { allows(any()) }.thenAnswer { sessionCurrent.value && sessionState.value.allows(it.getArgument(0)) }
    }

    @Test
    fun `when ShowSyncErrorDialog event collected, then dialog state is shown`() = runTest {
        // GIVEN
        val errorMessage = "Network error"
        whenever(childToParentEventReceiver.events).thenReturn(
            flowOf(ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog(errorMessage))
        )

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value.dialogState)
            .isInstanceOf(WooPosSettingsDialogState.SyncErrorDialog::class.java)
        assertThat((viewModel.state.value.dialogState as WooPosSettingsDialogState.SyncErrorDialog).errorMessage)
            .isEqualTo(errorMessage)
    }

    @Test
    fun `when ShowReceiptPrinterSetupDialog event collected, then receipt printer setup dialog state is set`() =
        runTest {
            // GIVEN
            whenever(childToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.SettingsEvent.ShowReceiptPrinterSetupDialog)
            )

            // WHEN
            val viewModel = createViewModel()
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value.dialogState)
                .isEqualTo(WooPosSettingsDialogState.ReceiptPrinterSetupDialog)
        }

    @Test
    fun `given sync error dialog shown, when hideDialog called, then dialog is hidden`() = runTest {
        // GIVEN
        val errorMessage = "Network error"
        whenever(childToParentEventReceiver.events).thenReturn(
            flowOf(ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog(errorMessage))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.hideDialog()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given sync error dialog shown, when retrySyncFromDialog called, then dialog is hidden`() = runTest {
        // GIVEN
        val errorMessage = "Network error"
        whenever(childToParentEventReceiver.events).thenReturn(
            flowOf(ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog(errorMessage))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.onRetrySyncFromDialogClicked()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given sync error dialog shown, when retrySyncFromDialog called, then RetrySyncRequested event is sent`() = runTest {
        // GIVEN
        val errorMessage = "Network error"
        whenever(childToParentEventReceiver.events).thenReturn(
            flowOf(ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog(errorMessage))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.onRetrySyncFromDialogClicked()
        advanceUntilIdle()

        // THEN
        verify(parentToChildEventSender).sendToChildren(
            argThat {
                this is ParentToChildrenEvent.SettingsEvent.RetrySyncRequested
            }
        )
    }

    @Test
    fun `when default state is created, then dialog state is Hidden`() {
        // GIVEN & WHEN
        val initialState = WooPosSettingsState()

        // THEN
        assertThat(initialState.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given multiple error events, when received, then dialog state is updated for each`() = runTest {
        // GIVEN
        val eventsFlow = MutableSharedFlow<ChildToParentEvent>()
        whenever(childToParentEventReceiver.events).thenReturn(eventsFlow)

        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN & THEN
        eventsFlow.emit(ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog("Error 1"))
        advanceUntilIdle()
        assertThat(viewModel.state.value.dialogState)
            .isInstanceOf(WooPosSettingsDialogState.SyncErrorDialog::class.java)
        assertThat((viewModel.state.value.dialogState as WooPosSettingsDialogState.SyncErrorDialog).errorMessage)
            .isEqualTo("Error 1")

        viewModel.hideDialog()

        eventsFlow.emit(ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog("Error 2"))
        advanceUntilIdle()
        assertThat((viewModel.state.value.dialogState as WooPosSettingsDialogState.SyncErrorDialog).errorMessage)
            .isEqualTo("Error 2")
    }

    @Test
    fun `when category selected, then selectedCategory and currentDestination update to category root`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()

        // WHEN
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)

        // THEN
        assertThat(viewModel.state.value.selectedCategory).isEqualTo(WooPosSettingsCategory.HARDWARE)
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Hardware.Overview)
        assertThat(viewModel.state.value.canGoBack).isFalse()
    }

    @Test
    fun `when PAYMENTS category selected, then destination is Payments Overview and PaymentsTapped is tracked`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithNoEvents()

            // WHEN
            viewModel.onCategorySelected(WooPosSettingsCategory.PAYMENTS)

            // THEN
            assertThat(viewModel.state.value.selectedCategory).isEqualTo(WooPosSettingsCategory.PAYMENTS)
            assertThat(viewModel.state.value.currentDestination)
                .isEqualTo(WooPosSettingsDetailDestination.Payments.Overview)
            verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.PaymentsTapped)
        }

    @Test
    fun `when category selected, then showingDetail becomes true`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        assertThat(viewModel.state.value.showingDetail).isFalse()

        // WHEN
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)

        // THEN
        assertThat(viewModel.state.value.showingDetail).isTrue()
    }

    @Test
    fun `given showingDetail is true, when dismissDetail called, then showingDetail becomes false`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
        assertThat(viewModel.state.value.showingDetail).isTrue()

        // WHEN
        viewModel.dismissDetail()

        // THEN
        assertThat(viewModel.state.value.showingDetail).isFalse()
        assertThat(viewModel.state.value.selectedCategory).isEqualTo(WooPosSettingsCategory.HARDWARE)
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Hardware.Overview)
    }

    @Test
    fun `given hardware overview, when navigate to barcode scanners, then canGoBack is true`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)

        // WHEN
        viewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)

        // THEN
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)
        assertThat(viewModel.state.value.canGoBack).isTrue()
    }

    @Test
    fun `given barcode scanners, when navigateBack, then return to hardware overview`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
        viewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)

        // WHEN
        viewModel.navigateBack()

        // THEN
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Hardware.Overview)
        assertThat(viewModel.state.value.canGoBack).isFalse()
    }

    @Test
    fun `given category root destination, when navigateBack, then state is unchanged`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
        val stateBefore = viewModel.state.value

        // WHEN
        viewModel.navigateBack()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(stateBefore)
    }

    @Test
    fun `given multiple forward navigations, when navigateBack repeatedly, then return to root then no-op`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
        viewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)
        viewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.CardReaders)

        // WHEN — first back: child -> parent
        viewModel.navigateBack()
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Hardware.Overview)
        assertThat(viewModel.state.value.canGoBack).isFalse()

        // WHEN — second back at the root is a no-op (UI hides detail; VM state unchanged)
        viewModel.navigateBack()
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Hardware.Overview)
        assertThat(viewModel.state.value.canGoBack).isFalse()
    }

    @Test
    fun `given drilled into hardware barcode scanners, when STORE selected, then destination is Store Overview`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithNoEvents()
            viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
            viewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)

            // WHEN
            viewModel.onCategorySelected(WooPosSettingsCategory.STORE)

            // THEN
            assertThat(viewModel.state.value.selectedCategory).isEqualTo(WooPosSettingsCategory.STORE)
            assertThat(viewModel.state.value.currentDestination)
                .isEqualTo(WooPosSettingsDetailDestination.Store.Overview)
            assertThat(viewModel.state.value.canGoBack).isFalse()
        }

    @Test
    fun `given drilled into hardware barcode scanners, when HARDWARE selected again, then destination is Hardware Overview`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithNoEvents()
            viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
            viewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)

            // WHEN
            viewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)

            // THEN
            assertThat(viewModel.state.value.currentDestination)
                .isEqualTo(WooPosSettingsDetailDestination.Hardware.Overview)
            assertThat(viewModel.state.value.canGoBack).isFalse()
        }

    @Test
    fun `given drilled into barcode scanners, when ViewModel recreated with same SavedStateHandle, then state is restored`() =
        runTest {
            // GIVEN
            whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())
            val savedState = SavedStateHandle()
            val firstViewModel = createViewModel(savedState)
            advanceUntilIdle()
            firstViewModel.onCategorySelected(WooPosSettingsCategory.HARDWARE)
            firstViewModel.navigateToDetail(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)
            advanceUntilIdle()

            // WHEN — simulate process death by creating a new VM with the same SavedStateHandle
            val restoredViewModel = createViewModel(savedState)
            advanceUntilIdle()

            // THEN
            assertThat(restoredViewModel.state.value.selectedCategory).isEqualTo(WooPosSettingsCategory.HARDWARE)
            assertThat(restoredViewModel.state.value.currentDestination)
                .isEqualTo(WooPosSettingsDetailDestination.Hardware.BarcodeScanners)
            assertThat(restoredViewModel.state.value.canGoBack).isTrue()
            assertThat(restoredViewModel.state.value.showingDetail).isTrue()
        }

    @Test
    fun `given an approved Admin change, when Settings is recreated after process death, then the editor is closed`() =
        runTest {
            // GIVEN
            whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())
            val savedState = SavedStateHandle()
            val firstViewModel = createViewModel(savedState)
            firstViewModel.onCategorySelected(WooPosSettingsCategory.SECURITY)
            firstViewModel.showPinSetupDialog(WooPosLocalRole.ADMIN, changingPIN = true)
            advanceUntilIdle()

            // WHEN
            val restoredViewModel = createViewModel(savedState)
            advanceUntilIdle()

            // THEN
            assertThat(restoredViewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
            assertThat(restoredViewModel.state.value.currentDestination)
                .isEqualTo(WooPosSettingsDetailDestination.Security.Overview)
        }

    @Test
    fun `given Security was saved, when Roles is disabled on recreation, then Settings restores its default page`() =
        runTest {
            // GIVEN
            whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())
            val savedState = SavedStateHandle()
            createViewModel(savedState).onCategorySelected(WooPosSettingsCategory.SECURITY)
            advanceUntilIdle()
            whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)

            // WHEN
            val restored = createViewModel(savedState)
            advanceUntilIdle()

            // THEN
            assertThat(restored.state.value).isEqualTo(WooPosSettingsState())
        }

    @Test
    fun `given Security is requested on open, when Settings opens, then Security detail is shown`() = runTest {
        // GIVEN
        whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())

        // WHEN
        val viewModel = createViewModel(SavedStateHandle(mapOf(SETTINGS_CATEGORY_KEY to "SECURITY")))

        // THEN
        assertThat(viewModel.state.value.selectedCategory).isEqualTo(WooPosSettingsCategory.SECURITY)
        assertThat(viewModel.state.value.currentDestination)
            .isEqualTo(WooPosSettingsDetailDestination.Security.Overview)
        assertThat(viewModel.state.value.showingDetail).isTrue()
    }

    @Test
    fun `when the App Pinning guide is shown, then it starts on the first slide`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()

        // WHEN
        viewModel.showAppPinningGuide()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(guideOn(SEARCH_SETTINGS))
    }

    @Test
    fun `given the App Pinning guide, when another slide is shown, then the guide keeps that slide`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.showAppPinningGuide()

        // WHEN
        viewModel.showAppPinningGuideSlide(PIN_APP)

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(guideOn(PIN_APP))
    }

    @Test
    fun `given no App Pinning guide, when a slide is shown, then no guide opens`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()

        // WHEN
        viewModel.showAppPinningGuideSlide(TURN_ON)

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given the App Pinning guide, when it is closed, then the dialog is hidden`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.showAppPinningGuide()

        // WHEN
        viewModel.hideDialog()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given a Cashier session, when the App Pinning guide is requested, then no guide opens`() = runTest {
        // GIVEN
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        val viewModel = createViewModelWithNoEvents()
        viewModel.showPinSetupDialog(ADMIN, changingPIN = false)

        // WHEN
        viewModel.showAppPinningGuide()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given the guide on a later slide, when POS locks and an Admin unlocks, then the guide resumes there`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithNoEvents()
            viewModel.onCategorySelected(WooPosSettingsCategory.SECURITY)
            viewModel.showAppPinningGuide()
            viewModel.showAppPinningGuideSlide(TURN_ON)

            // WHEN
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
            advanceUntilIdle()
            sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(guideOn(TURN_ON))
            assertThat(viewModel.state.value.currentDestination)
                .isEqualTo(WooPosSettingsDetailDestination.Security.Overview)
            assertThat(viewModel.state.value.showingDetail).isTrue()
        }

    @Test
    fun `given the Security guide, when a Cashier unlocks, then Settings returns to an allowed destination`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.SECURITY)
        viewModel.showAppPinningGuide()
        viewModel.showAppPinningGuideSlide(TURN_ON)

        // WHEN
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
        advanceUntilIdle()
        val whileLocked = viewModel.state.value.dialogState
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        advanceUntilIdle()

        // THEN
        assertThat(whileLocked).isEqualTo(guideOn(TURN_ON))
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
        assertThat(viewModel.state.value.currentDestination).isEqualTo(WooPosSettingsDetailDestination.Store.Overview)
        assertThat(viewModel.state.value.showingDetail).isFalse()
    }

    @Test
    fun `given the guide kept behind the lock, when a Cashier unlocks, then Settings closes`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        var closeRequests = 0
        backgroundScope.launch { viewModel.closeRequested.collect { closeRequests++ } }
        viewModel.showAppPinningGuide()
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
        advanceUntilIdle()
        runCurrent()
        val whileLocked = closeRequests

        // WHEN
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        advanceUntilIdle()
        runCurrent()

        // THEN
        assertThat(whileLocked).isZero()
        assertThat(closeRequests).isEqualTo(1)
    }

    @Test
    fun `given the guide kept behind the lock, when an Admin unlocks, then Settings stays open`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        var closeRequests = 0
        backgroundScope.launch { viewModel.closeRequested.collect { closeRequests++ } }
        viewModel.showAppPinningGuide()
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
        advanceUntilIdle()

        // WHEN
        sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
        advanceUntilIdle()
        runCurrent()

        // THEN
        assertThat(closeRequests).isZero()
        assertThat(viewModel.state.value.dialogState).isEqualTo(guideOn(SEARCH_SETTINGS))
    }

    @Test
    fun `when Settings shows each dialog, then only reader and App Pinning dialogs keep Settings behind the lock`() {
        // GIVEN
        val kept = listOf(
            guideOn(SEARCH_SETTINGS),
            WooPosSettingsDialogState.CardReaderConnectionDialog,
            WooPosSettingsDialogState.CardReaderUpdateDialog,
        )
        val closed = listOf(
            WooPosSettingsDialogState.Hidden,
            WooPosSettingsDialogState.ProductsInfoDialog,
            WooPosSettingsDialogState.ScanningSetupDialog,
            WooPosSettingsDialogState.PinSetupDialog(ADMIN, changingPIN = false),
            WooPosSettingsDialogState.SyncErrorDialog("error"),
            WooPosSettingsDialogState.ReceiptPrinterSetupDialog,
        )

        // THEN
        assertThat(kept.map { it.keepsSettingsBehindLock }).containsOnly(true)
        assertThat(closed.map { it.keepsSettingsBehindLock }).containsOnly(false)
    }

    @Test
    fun `given a current locked guide, when the Settings ViewModel is recreated, then it keeps the slide`() =
        runTest {
            // GIVEN
            whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())
            val savedState = SavedStateHandle()
            createViewModel(savedState).apply {
                showAppPinningGuide()
                showAppPinningGuideSlide(PIN_APP)
            }
            advanceUntilIdle()
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)

            // WHEN
            val restored = createViewModel(savedState)
            advanceUntilIdle()

            // THEN
            assertThat(restored.state.value.dialogState).isEqualTo(guideOn(PIN_APP))
        }

    @Test
    fun `given a locked guide, when the store changes, then the old guide closes`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.showAppPinningGuide()
        viewModel.showAppPinningGuideSlide(TURN_ON)
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        advanceUntilIdle()

        // WHEN
        site.value = SiteModel().apply { id = 2 }
        advanceUntilIdle()
        sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given a guide, when the selected store is cleared for logout, then the guide closes`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.showAppPinningGuide()

        // WHEN
        site.value = null
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given no selected store, when opening the guide, then it stays closed`() = runTest {
        // GIVEN
        site.value = null
        val viewModel = createViewModelWithNoEvents()

        // WHEN
        viewModel.showAppPinningGuide()

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
    }

    @Test
    fun `given a locked guide, when logout invalidates authority before site clearing, then Settings resets`() = runTest {
        // GIVEN
        val viewModel = createViewModelWithNoEvents()
        viewModel.onCategorySelected(WooPosSettingsCategory.SECURITY)
        viewModel.showAppPinningGuide()
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        advanceUntilIdle()

        // WHEN
        sessionCurrent.value = false
        advanceUntilIdle()

        // THEN
        assertThat(site.value?.id).isEqualTo(1)
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosSettingsDialogState.Hidden)
        assertThat(viewModel.state.value.currentDestination).isEqualTo(WooPosSettingsDetailDestination.Store.Overview)
        assertThat(viewModel.state.value.showingDetail).isFalse()
    }

    @Test
    fun `given a saved guide, when Roles is disabled before Settings is recreated, then the guide is discarded`() =
        runTest {
            // GIVEN
            whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())
            val savedState = SavedStateHandle()
            createViewModel(savedState).showAppPinningGuide()
            advanceUntilIdle()
            whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)

            // WHEN
            val restored = createViewModel(savedState)
            advanceUntilIdle()

            // THEN
            assertThat(restored.state.value).isEqualTo(WooPosSettingsState())
        }

    private fun guideOn(slide: WooPosAppPinningGuideSlide) =
        WooPosSettingsDialogState.AppPinningGuideDialog(slide, siteId = 1)

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()): WooPosSettingsViewModel {
        return WooPosSettingsViewModel(
            analyticsTracker = analyticsTracker,
            childToParentEventReceiver = childToParentEventReceiver,
            parentToChildEventSender = parentToChildEventSender,
            accessSession = accessSession,
            selectedSite = selectedSite,
            savedState = savedState,
            featureFlagRepository = featureFlagRepository,
        )
    }

    private fun TestScope.createViewModelWithNoEvents(): WooPosSettingsViewModel {
        whenever(childToParentEventReceiver.events).thenReturn(emptyFlow())
        return createViewModel().also { advanceUntilIdle() }
    }
}
