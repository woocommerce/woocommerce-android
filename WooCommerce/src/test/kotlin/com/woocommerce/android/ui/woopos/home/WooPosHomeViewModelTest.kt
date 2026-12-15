package com.woocommerce.android.ui.woopos.home

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.util.WooPosSoundHelper
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod
import com.woocommerce.android.ui.woopos.home.WooPosHomeUIEvent.SystemBackClicked
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel.ItemClickedData
import com.woocommerce.android.ui.woopos.home.items.customamount.WooPosCustomAmountFormState
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartSnapshot
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedParkedCart
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailure
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailureAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.BackToCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ExitConfirmed
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Rule
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import kotlin.test.Test

@ExperimentalCoroutinesApi
class WooPosHomeViewModelTest {
    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    @Rule
    @JvmField
    val rule = InstantTaskExecutorRule()

    private val childrenToParentEventReceiver: WooPosChildrenToParentEventReceiver = mock()
    private val parentToChildrenEventSender: WooPosParentToChildrenEventSender = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val soundHelper: WooPosSoundHelper = mock()
    private val autoLock: WooPosAutoLock = mock()
    private val preferencesRepository: WooPosPreferencesRepository = mock {
        on { isPaymentSuccessSoundEnabled } doReturn flowOf(true)
    }
    private val resourceProvider: ResourceProvider = mock {
        on { getString(R.string.woopos_parked_carts_cart_parked) } doReturn "Cart saved"
        on { getString(R.string.woopos_parked_carts_missing_coupons, "save10, vip") } doReturn
            "Some coupons are no longer available: save10, vip"
    }

    private var viewModel: WooPosHomeViewModel? = null

    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
    }

    @Test
    fun `when order created, then pass event to cart`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(
                    ChildToParentEvent.OrderCreated(
                        WooPosOrderCreatedData(emptyList(), emptyList(), orderId = 1L, orderTotal = BigDecimal.ONE)
                    )
                )
            )

            // WHEN
            createViewModel()

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(
                argThat {
                    this is ParentToChildrenEvent.OrderCreated
                }
            )
        }

    @Test
    fun `when create coupon clicked, then pass event to children`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.CreateCouponClicked)
            )

            // WHEN
            createViewModel()

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(ParentToChildrenEvent.CreateCouponClicked)
        }

    @Test
    fun `given state checkout, when SystemBackClicked passed, then BackFromCheckoutToCartClicked event should be sent`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.CheckoutClicked(emptyList()))
            )
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(SystemBackClicked)

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Cart)
        }

    @Test
    fun `given state checkout, when PhoneBackFromCheckoutClicked passed, then back to Products with the cart closed`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.CheckoutClicked(emptyList()))
            )
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.PhoneBackFromCheckoutClicked)

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Products)
        }

    @Test
    fun `given state is Products, when PhoneBackFromCheckoutClicked passed, then state does not change`() = runTest {
        // GIVEN
        whenever(childrenToParentEventReceiver.events).thenReturn(MutableSharedFlow())
        val viewModel = createViewModel()
        val stateBefore = viewModel.state.value

        // WHEN
        viewModel.onUIEvent(WooPosHomeUIEvent.PhoneBackFromCheckoutClicked)

        // THEN
        assertThat(viewModel.state.value).isEqualTo(stateBefore)
    }

    @Test
    fun `given home can go back, when SystemBackClicked passed, then exit confirmation is shown`() = runTest {
        // GIVEN
        val eventsFlow = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(eventsFlow)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUIEvent(SystemBackClicked)

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.ExitConfirmationDialog)
    }

    @Test
    fun `given a receipt is shown, when SystemBackClicked, then starts a new order and notifies auto-lock`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CARD))
            )
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(SystemBackClicked)

            // THEN
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Products)
            verify(autoLock).onNewOrderStarted()
        }

    @Test
    fun `given a receipt is shown, when a new transaction starts, then notifies auto-lock once`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        events.emit(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH))

        // WHEN
        events.emit(ChildToParentEvent.OnNewTransactionStarted)
        events.emit(ChildToParentEvent.OnNewTransactionStarted)

        // THEN
        assertThat(viewModel.state.value.screenPositionState)
            .isEqualTo(WooPosHomeState.ScreenPositionState.Products)
        verify(autoLock).onNewOrderStarted()
    }

    @Test
    fun `given a delayed after-sale lock, when Back is repeated, then the receipt stays until one lock completes`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH))
            )
            val gate = CompletableDeferred<Unit>()
            whenever(autoLock.onNewOrderStarted()).doSuspendableAnswer { gate.await() }
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(SystemBackClicked)
            viewModel.onUIEvent(SystemBackClicked)

            // THEN
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
            gate.complete(Unit)
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Products)
            verify(autoLock).onNewOrderStarted()
        }

    @Test
    fun `given a receipt, when phone Back is repeated, then Products waits for one after-sale lock`() = runTest {
        whenever(childrenToParentEventReceiver.events).thenReturn(
            flowOf(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH))
        )
        val gate = CompletableDeferred<Unit>()
        whenever(autoLock.onNewOrderStarted()).doSuspendableAnswer { gate.await() }
        val viewModel = createViewModel()

        viewModel.onUIEvent(WooPosHomeUIEvent.PhoneBackFromCheckoutClicked)
        viewModel.onUIEvent(WooPosHomeUIEvent.PhoneBackFromCheckoutClicked)

        assertThat(viewModel.state.value.screenPositionState)
            .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
        gate.complete(Unit)
        assertThat(viewModel.state.value.screenPositionState)
            .isEqualTo(WooPosHomeState.ScreenPositionState.Products)
        verify(autoLock).onNewOrderStarted()
    }

    @Test
    fun `given a failed payment, when a new transaction starts, then does not notify after-sale auto-lock`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        events.emit(ChildToParentEvent.PaymentFailed)

        // WHEN
        events.emit(ChildToParentEvent.OnNewTransactionStarted)

        // THEN
        assertThat(viewModel.state.value.screenPositionState)
            .isEqualTo(WooPosHomeState.ScreenPositionState.Products)
        verify(autoLock, never()).onNewOrderStarted()
    }

    @Test
    fun `when OrderSuccessfullyPaid with EXTERNAL received, then event forwarded and sound played`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.EXTERNAL))
            )

            // WHEN
            val viewModel = createViewModel()

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(
                ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.EXTERNAL)
            )
            verify(soundHelper).playChaChing()
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
        }

    @Test
    fun `when OrderSuccessfullyPaid with SCAN_TO_PAY received, then totals go fullscreen and sound played`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.SCAN_TO_PAY))
            )

            // WHEN
            val viewModel = createViewModel()

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(
                ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.SCAN_TO_PAY)
            )
            verify(soundHelper).playChaChing()
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
        }

    @Test
    fun `given state is Checkout NotPaid, when ExitConfirmationDialogDismissed passed, then exit confirmation dialog should be dismissed`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.CheckoutClicked(emptyList()))
            )
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.ExitConfirmationDialogDismissed)

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
        }

    @Test
    fun `when ExitPos confirmed in exit confirmation dialog, then should track event`() =
        runTest {
            // GIVEN
            val eventsFlow = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(eventsFlow)
            val viewModel = createViewModel()

            // WHEN
            viewModel.onExitConfirmed()

            // THEN
            verify(analyticsTracker).track(ExitConfirmed)
        }

    @Test
    fun `given phone cart is open, when cart emptied, then products are shown`() = runTest {
        // GIVEN
        val eventsFlow = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(eventsFlow)
        val viewModel = createViewModel()
        viewModel.onUIEvent(WooPosHomeUIEvent.PhoneOpenCartClicked)

        // WHEN
        eventsFlow.emit(ChildToParentEvent.CartEmptied)

        // THEN
        assertThat(viewModel.state.value.screenPositionState).isEqualTo(WooPosHomeState.ScreenPositionState.Products)
    }

    @Test
    fun `when ExitPosClicked comes from the toolbar, then exit confirmation is shown`() =
        runTest {
            // GIVEN
            val eventsFlow = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(eventsFlow)
            val viewModel = createViewModel()

            // WHEN
            eventsFlow.emit(ChildToParentEvent.ExitPosClicked)

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.ExitConfirmationDialog)
        }

    @Test
    fun `given exit confirmation is visible, when Exit is pressed twice, then one exit confirmation is sent`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(MutableSharedFlow<ChildToParentEvent>())
            val viewModel = createViewModel()
            viewModel.onUIEvent(SystemBackClicked)

            viewModel.navigationEvent.test {
                // WHEN
                viewModel.onUIEvent(WooPosHomeUIEvent.ExitPosClicked)
                viewModel.onUIEvent(WooPosHomeUIEvent.ExitPosClicked)

                // THEN
                assertThat(awaitItem()).isEqualTo(ChildToParentEvent.NavigationEvent.ExitConfirmed)
                assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
                expectNoEvents()
            }
        }

    @Test
    fun `given home screen is at checkout, when go back to checkout clicked after failed payment, then should show cart with totals`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)

        val viewModel: WooPosHomeViewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1))))
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)

        // WHEN
        events.emit(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)

        // THEN
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)
    }

    @Test
    fun `given home screen is at checkout, when payment processing started, then should show full screen totals state`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)

        val viewModel: WooPosHomeViewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1))))
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)

        // WHEN
        events.emit(ChildToParentEvent.PaymentInProgress)

        // THEN
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.FullScreenTotals)
    }

    @Test
    fun `given home screen is at checkout, processing payment, when payment fails, then should show full screen totals state`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)

        val viewModel: WooPosHomeViewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1))))
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)
        events.emit(ChildToParentEvent.PaymentInProgress)
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.FullScreenTotals)

        // WHEN
        events.emit(ChildToParentEvent.PaymentFailed)

        // THEN
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.FullScreenTotals)
    }

    @Test
    fun `given home screen is at checkout, failed payment, when retry payment clicked, then should show cart with totals`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)

        val viewModel: WooPosHomeViewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1))))
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)
        events.emit(ChildToParentEvent.PaymentInProgress)
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.FullScreenTotals)
        events.emit(ChildToParentEvent.PaymentFailed)
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.FullScreenTotals)

        // WHEN
        events.emit(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)

        // THEN
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)
    }

    @Test
    fun `given state is Checkout, when OnPaymentCompletedViaCash event passed, then OrderSuccessfullyPaid event with CASH`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosHomeUIEvent.OnPaymentCompletedViaCash)

        // THEN
        verify(parentToChildrenEventSender).sendToChildren(
            ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CASH)
        )
        assertThat(viewModel.state.value.screenPositionState)
            .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
    }

    @Test
    fun `given OrderSuccessfullyPaid by cash, then play sound`() =
        runTest {
            // GIVEN
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.OnPaymentCompletedViaCash)

            // THEN
            verify(soundHelper).playChaChing()
        }

    @Test
    fun `given payment success sound disabled, when OrderSuccessfullyPaid by cash, then sound not played`() =
        runTest {
            // GIVEN
            whenever(preferencesRepository.isPaymentSuccessSoundEnabled).thenReturn(flowOf(false))
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.OnPaymentCompletedViaCash)

            // THEN
            verify(soundHelper, never()).playChaChing()
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
        }

    @Test
    fun `given payment success sound disabled, when OrderSuccessfullyPaid with CARD received, then sound not played`() =
        runTest {
            // GIVEN
            whenever(preferencesRepository.isPaymentSuccessSoundEnabled).thenReturn(flowOf(false))
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CARD))
            )

            // WHEN
            createViewModel()

            // THEN
            verify(parentToChildrenEventSender).sendToChildren(
                ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)
            )
            verify(soundHelper, never()).playChaChing()
        }

    @Test
    fun `given home at Checkout, when back pressed, should return to Cart`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)

        val viewModel: WooPosHomeViewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1))))
        assertThat(
            viewModel.state.value.screenPositionState
        ).isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)

        // WHEN
        viewModel.onUIEvent(SystemBackClicked)

        // THEN
        analyticsTracker.track(BackToCartTapped)
    }

    @Test
    fun `given home at Checkout, when opening orders, then checkout is cancelled`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1))))

        // WHEN
        viewModel.navigationEvent.test {
            events.emit(ChildToParentEvent.NavigationEvent.ToOrders)

            // THEN
            assertThat(awaitItem()).isEqualTo(ChildToParentEvent.NavigationEvent.ToOrders)
            verify(parentToChildrenEventSender).sendToChildren(
                ParentToChildrenEvent.BackFromCheckoutToCartClicked
            )
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Cart)
        }
    }

    @Test
    fun `given a receipt, when opening orders, then the receipt still requires after-sale lock on the next order`() =
        runTest {
            // GIVEN
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()
            events.emit(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH))

            // WHEN
            viewModel.navigationEvent.test {
                events.emit(ChildToParentEvent.NavigationEvent.ToOrders)

                // THEN
                assertThat(awaitItem()).isEqualTo(ChildToParentEvent.NavigationEvent.ToOrders)
                assertThat(viewModel.state.value.screenPositionState)
                    .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)
                verify(autoLock, never()).onNewOrderStarted()
            }
            verify(parentToChildrenEventSender, never()).sendToChildren(
                ParentToChildrenEvent.BackFromCheckoutToCartClicked
            )
            events.emit(ChildToParentEvent.OnNewTransactionStarted)
            verify(autoLock).onNewOrderStarted()
        }

    @Test
    fun `given home outside Checkout, when opening orders, then checkout is not cancelled`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()

        // WHEN
        viewModel.navigationEvent.test {
            events.emit(ChildToParentEvent.NavigationEvent.ToOrders)

            // THEN
            assertThat(awaitItem()).isEqualTo(ChildToParentEvent.NavigationEvent.ToOrders)
            verify(parentToChildrenEventSender, never()).sendToChildren(
                ParentToChildrenEvent.BackFromCheckoutToCartClicked
            )
        }
    }

    @Test
    fun `given Cart state with ScanningSetupDialog visible, when SystemBackClicked, then dialog should be dismissed`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        events.emit(ChildToParentEvent.SetupBarcodeScannerClicked)
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.ScanningSetupDialog)

        // WHEN
        viewModel.onUIEvent(SystemBackClicked)

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
    }

    @Test
    fun `given Cart state with ExitConfirmationDialog visible, when SystemBackClicked, then dialog should be dismissed`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        viewModel.onUIEvent(SystemBackClicked)
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.ExitConfirmationDialog)

        // WHEN
        viewModel.onUIEvent(SystemBackClicked)

        // THEN
        assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
    }

    @Test
    fun `when custom amount requested, then navigate to custom amount screen`() =
        runTest {
            // GIVEN
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()

            viewModel.navigationEvent.test {
                // WHEN
                events.emit(ChildToParentEvent.CustomAmountFormRequested())

                // THEN
                assertThat(awaitItem()).isEqualTo(
                    ChildToParentEvent.NavigationEvent.ToCustomAmount(WooPosCustomAmountFormState.Mode.Add)
                )
            }
        }

    @Test
    fun `when editing custom amount, then navigation carries edit fields`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        val item = WooPosCartItemViewState.CustomAmount(
            itemNumber = 42,
            amount = BigDecimal("12.34"),
            formattedAmount = "$12.34",
            name = "Service & support?",
            isTaxable = true,
        )

        viewModel.navigationEvent.test {
            // WHEN
            events.emit(ChildToParentEvent.CustomAmountFormRequested(editing = item))

            // THEN
            assertThat(awaitItem()).isEqualTo(
                ChildToParentEvent.NavigationEvent.ToCustomAmount(
                    WooPosCustomAmountFormState.Mode.Edit(
                        itemNumber = 42,
                        amount = BigDecimal("12.34"),
                        name = "Service & support?",
                        isTaxable = true,
                    )
                )
            )
        }
    }

    @Test
    fun `when receipt printer setup is requested, then the setup dialog is shown`() = runTest {
        // GIVEN
        whenever(childrenToParentEventReceiver.events).thenReturn(
            flowOf(ChildToParentEvent.ShowReceiptPrinterSetupDialog)
        )

        // WHEN
        val viewModel = createViewModel()

        // THEN
        assertThat(viewModel.state.value.dialogState)
            .isEqualTo(WooPosHomeState.DialogState.ReceiptPrinterSetupDialog)
    }

    @Test
    fun `given the receipt printer setup dialog is shown, when it is dismissed, then it is hidden and children are not told`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.ShowReceiptPrinterSetupDialog)
            )
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.DismissReceiptPrinterSetupDialog)

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
            verify(parentToChildrenEventSender, never())
                .sendToChildren(ParentToChildrenEvent.ReceiptPrinterConnected)
        }

    @Test
    fun `given the receipt printer setup dialog is shown, when a printer connects, then it is hidden and children are told`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(ChildToParentEvent.ShowReceiptPrinterSetupDialog)
            )
            val viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.ReceiptPrinterConnected)

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
            verify(parentToChildrenEventSender)
                .sendToChildren(ParentToChildrenEvent.ReceiptPrinterConnected)
        }

    @Test
    fun `given the success screen is shown, when a print failure is reported, then the failure dialog is shown`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(
                    ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH),
                    ChildToParentEvent.ShowPrintReceiptFailureDialog(WooPosPrintReceiptFailure.PaperEmpty),
                )
            )

            // WHEN
            val viewModel = createViewModel()

            // THEN
            assertThat(viewModel.state.value.dialogState)
                .isEqualTo(WooPosHomeState.DialogState.PrintReceiptFailureDialog(WooPosPrintReceiptFailure.PaperEmpty))
        }

    @Test
    fun `given a new order was started, when a print failure is reported, then the failure dialog is not shown`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(
                    ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH),
                    ChildToParentEvent.OnNewTransactionStarted,
                    ChildToParentEvent.ShowPrintReceiptFailureDialog(WooPosPrintReceiptFailure.PaperEmpty),
                )
            )

            // WHEN
            val viewModel = createViewModel()

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
        }

    @Test
    fun `given another dialog is open on the success screen, when a print failure is reported, then that dialog stays`() =
        runTest {
            // GIVEN
            whenever(childrenToParentEventReceiver.events).thenReturn(
                flowOf(
                    ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH),
                    ChildToParentEvent.ExitPosClicked,
                    ChildToParentEvent.ShowPrintReceiptFailureDialog(WooPosPrintReceiptFailure.PaperEmpty),
                )
            )

            // WHEN
            val viewModel = createViewModel()

            // THEN
            assertThat(viewModel.state.value.dialogState)
                .isEqualTo(WooPosHomeState.DialogState.ExitConfirmationDialog)
        }

    @Test
    fun `given the print failure dialog is shown, when it is dismissed, then it is hidden and children are not told`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithPrintFailureDialog()

            // WHEN
            viewModel.onUIEvent(WooPosHomeUIEvent.DismissPrintReceiptFailureDialog)

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
            verify(parentToChildrenEventSender, never())
                .sendToChildren(argThat { this is ParentToChildrenEvent.PrintReceiptFailureActionSelected })
        }

    @Test
    fun `given the print failure dialog is shown, when retry is selected, then it is hidden and children are told`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithPrintFailureDialog()

            // WHEN
            viewModel.onUIEvent(
                WooPosHomeUIEvent.PrintReceiptFailureActionSelected(WooPosPrintReceiptFailureAction.Retry)
            )

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
            verify(parentToChildrenEventSender).sendToChildren(
                ParentToChildrenEvent.PrintReceiptFailureActionSelected(WooPosPrintReceiptFailureAction.Retry)
            )
        }

    @Test
    fun `given the print failure dialog is shown, when email receipt is selected, then it is hidden and children are told`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelWithPrintFailureDialog()

            // WHEN
            viewModel.onUIEvent(
                WooPosHomeUIEvent.PrintReceiptFailureActionSelected(WooPosPrintReceiptFailureAction.EmailReceipt)
            )

            // THEN
            assertThat(viewModel.state.value.dialogState).isEqualTo(WooPosHomeState.DialogState.Hidden)
            verify(parentToChildrenEventSender).sendToChildren(
                ParentToChildrenEvent.PrintReceiptFailureActionSelected(WooPosPrintReceiptFailureAction.EmailReceipt)
            )
        }

    @Test
    fun `when child sends CartParked, then forwarded to children and toast shown`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()

        viewModel.toastEvent.test {
            // WHEN
            events.emit(ChildToParentEvent.CartParked)

            // THEN
            assertThat(awaitItem()).isEqualTo("Cart saved")
        }
        verify(parentToChildrenEventSender).sendToChildren(ParentToChildrenEvent.CartParked)
    }

    @Test
    fun `given phone cart is open, when cart parked, then products are shown`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        viewModel.onUIEvent(WooPosHomeUIEvent.PhoneOpenCartClicked)

        // WHEN
        events.emit(ChildToParentEvent.CartParked)

        // THEN
        assertThat(viewModel.state.value.screenPositionState).isEqualTo(WooPosHomeState.ScreenPositionState.Products)
    }

    @Test
    fun `given missing coupons, when ParkedCartResumed, then forwarded to children and toast lists the codes`() =
        runTest {
            // GIVEN
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()
            val cart = WooPosResolvedParkedCart(rows = emptyList(), missingCouponCodes = listOf("save10", "vip"))

            viewModel.toastEvent.test {
                // WHEN
                events.emit(ChildToParentEvent.ParkedCartResumed(cart))

                // THEN
                assertThat(awaitItem()).isEqualTo("Some coupons are no longer available: save10, vip")
            }
            verify(parentToChildrenEventSender).sendToChildren(ParentToChildrenEvent.ParkedCartResumed(cart))
        }

    @Test
    fun `given checkout is shown, when ParkedCartResumed, then the cart is shown`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        events.emit(ChildToParentEvent.CheckoutClicked(emptyList()))
        assertThat(viewModel.state.value.screenPositionState)
            .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.CartWithTotals)

        // WHEN
        events.emit(ChildToParentEvent.ParkedCartResumed(WooPosResolvedParkedCart(emptyList(), emptyList())))

        // THEN
        assertThat(viewModel.state.value.screenPositionState).isEqualTo(WooPosHomeState.ScreenPositionState.Cart)
    }

    @Test
    fun `given products are shown, when ParkedCartResumed, then the phone cart sheet is shown`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()

        // WHEN
        events.emit(ChildToParentEvent.ParkedCartResumed(WooPosResolvedParkedCart(emptyList(), emptyList())))

        // THEN
        assertThat(viewModel.state.value.screenPositionState).isEqualTo(WooPosHomeState.ScreenPositionState.Cart)
        assertThat(viewModel.state.value.isPhoneCartSheetVisible).isTrue()
    }

    @Test
    fun `given receipt is shown, when ParkedCartResumed, then the after-sale lock runs and the cart is shown`() =
        runTest {
            // GIVEN
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()
            events.emit(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH))
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Checkout.Receipt)

            // WHEN
            events.emit(ChildToParentEvent.ParkedCartResumed(WooPosResolvedParkedCart(emptyList(), emptyList())))

            // THEN
            assertThat(viewModel.state.value.screenPositionState)
                .isEqualTo(WooPosHomeState.ScreenPositionState.Cart)
            verify(autoLock).onNewOrderStarted()
        }

    @Test
    fun `given no missing coupons, when ParkedCartResumed, then no toast is shown`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()

        viewModel.toastEvent.test {
            // WHEN
            events.emit(
                ChildToParentEvent.ParkedCartResumed(
                    WooPosResolvedParkedCart(rows = emptyList(), missingCouponCodes = emptyList())
                )
            )

            // THEN
            expectNoEvents()
        }
    }

    @Test
    fun `given CartContentsChanged, when ToParkedCarts, then navigation carries that request`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()
        val request = WooPosParkCartRequest(
            items = listOf(ItemClickedData.Product.Simple(1L)),
            snapshot = WooPosParkedCartSnapshot(
                rows = listOf(WooPosParkedCartSnapshot.Row.Product(productId = 1L, name = "Shirt", quantity = 1))
            ),
            itemCount = 1,
            heldOrder = null,
            isCartEmpty = false,
            canPark = true,
        )
        events.emit(ChildToParentEvent.CartContentsChanged(request))

        viewModel.navigationEvent.test {
            // WHEN
            events.emit(ChildToParentEvent.NavigationEvent.ToParkedCarts())

            // THEN
            assertThat(awaitItem()).isEqualTo(ChildToParentEvent.NavigationEvent.ToParkedCarts(currentCart = request))
        }
    }

    @Test
    fun `given home at CartWithTotals, when ToParkedCarts, then checkout is cancelled before the list opens`() =
        runTest {
            // GIVEN
            val events = MutableSharedFlow<ChildToParentEvent>()
            whenever(childrenToParentEventReceiver.events).thenReturn(events)
            val viewModel = createViewModel()
            // The cart in checkout publishes a request that cannot be parked
            val checkoutRequest = parkCartRequest(canPark = false)
            events.emit(ChildToParentEvent.CartContentsChanged(checkoutRequest))
            events.emit(ChildToParentEvent.CheckoutClicked(listOf(ItemClickedData.Product.Simple(1L))))

            viewModel.navigationEvent.test {
                // WHEN
                events.emit(ChildToParentEvent.NavigationEvent.ToParkedCarts())

                // THEN
                assertThat(awaitItem()).isEqualTo(
                    ChildToParentEvent.NavigationEvent.ToParkedCarts(currentCart = checkoutRequest.copy(canPark = true))
                )
            }
            verify(parentToChildrenEventSender).sendToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
            assertThat(viewModel.state.value.screenPositionState).isEqualTo(WooPosHomeState.ScreenPositionState.Cart)
        }

    @Test
    fun `given home at Products, when ToParkedCarts, then checkout is not cancelled`() = runTest {
        // GIVEN
        val events = MutableSharedFlow<ChildToParentEvent>()
        whenever(childrenToParentEventReceiver.events).thenReturn(events)
        val viewModel = createViewModel()

        viewModel.navigationEvent.test {
            // WHEN
            events.emit(ChildToParentEvent.NavigationEvent.ToParkedCarts())

            // THEN
            assertThat(awaitItem()).isEqualTo(ChildToParentEvent.NavigationEvent.ToParkedCarts(currentCart = null))
        }
        verify(parentToChildrenEventSender, never()).sendToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
        assertThat(viewModel.state.value.screenPositionState).isEqualTo(WooPosHomeState.ScreenPositionState.Products)
    }

    private fun parkCartRequest(canPark: Boolean) = WooPosParkCartRequest(
        items = listOf(ItemClickedData.Product.Simple(1L)),
        snapshot = WooPosParkedCartSnapshot(
            rows = listOf(WooPosParkedCartSnapshot.Row.Product(productId = 1L, name = "Shirt", quantity = 1))
        ),
        itemCount = 1,
        heldOrder = null,
        isCartEmpty = false,
        canPark = canPark,
    )

    private fun createViewModelWithPrintFailureDialog(): WooPosHomeViewModel {
        whenever(childrenToParentEventReceiver.events).thenReturn(
            flowOf(
                ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CASH),
                ChildToParentEvent.ShowPrintReceiptFailureDialog(WooPosPrintReceiptFailure.PaperEmpty),
            )
        )
        return createViewModel()
    }

    private fun createViewModel(): WooPosHomeViewModel {
        return WooPosHomeViewModel(
            childrenToParentEventReceiver,
            parentToChildrenEventSender,
            analyticsTracker,
            soundHelper,
            preferencesRepository,
            autoLock,
            resourceProvider,
            SavedStateHandle()
        ).also { viewModel = it }
    }
}
