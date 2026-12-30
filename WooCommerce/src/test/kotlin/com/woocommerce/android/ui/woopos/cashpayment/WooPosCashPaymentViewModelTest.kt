package com.woocommerce.android.ui.woopos.cashpayment

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.woocommerce.android.R
import com.woocommerce.android.cardreader.internal.payments.PaymentUtils
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CashCollectPaymentSuccess
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CashPaymentFailed
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CashPaymentTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTrackingDataKeeper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosElapsedTime
import com.woocommerce.android.ui.woopos.util.analytics.WooPosPaymentSuccessProperties
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.check
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.settings.CurrencyPosition
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosCashPaymentViewModelTest {
    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    @Rule
    @JvmField
    val rule = InstantTaskExecutorRule()

    private val selectedSite: SelectedSite = mock { on { get() }.thenReturn(SiteModel()) }
    private val wooStore: WooCommerceStore = mock { on { getStoreCountryCode(any()) }.thenReturn("US") }
    private val paymentSuccessProperties = WooPosPaymentSuccessProperties(PaymentUtils(mock()), selectedSite, wooStore)
    private val autoLock = WooPosAutoLock(mock(), mock(), mock(), mock())
    private val repository: WooPosCashPaymentRepository = mock()
    private val priceFormat: WooPosFormatPrice = mock()
    private val resourceProvider: ResourceProvider = mock()
    private val tracker: WooPosAnalyticsTracker = mock()
    private val timingClock = mock<WooPosElapsedTime>()
    private val trackerData = WooPosAnalyticsTrackingDataKeeper(timingClock)

    private lateinit var viewModel: WooPosCashPaymentViewModel

    @Before
    fun setUp() = runTest {
        val orderId = 123L
        val mockOrder = Order.getEmptyOrder(Date(), Date()).copy(
            id = orderId,
            total = BigDecimal("100.00"),
            currency = "EUR",
        )

        whenever(repository.getOrderById(orderId)).thenReturn(mockOrder)
        whenever(repository.getCurrencySymbol()).thenReturn("$")
        whenever(repository.getCurrencySymbolPosition()).thenReturn(CurrencyPosition.LEFT)
        whenever(repository.getDecimalSeparator()).thenReturn(".")
        whenever(repository.getNumberOfDecimals()).thenReturn(2)
        whenever(resourceProvider.getString(R.string.woopos_cash_payment_total, "100.00"))
            .thenReturn("Total: $100.00")
        whenever(priceFormat(BigDecimal("100.00"))).thenReturn("100.00")

        whenever(resourceProvider.getString(R.string.woopos_complete_cash_order_button))
            .thenReturn("Complete Order")
        whenever(resourceProvider.getString(R.string.woopos_cash_payment_change_due, "20.00"))
            .thenReturn("Change Due: $20.00")

        val savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId))

        viewModel = WooPosCashPaymentViewModel(
            repository = repository,
            autoLock = autoLock,
            priceFormat = priceFormat,
            paymentSuccessProperties = paymentSuccessProperties,
            resourceProvider = resourceProvider,
            analyticsTracker = tracker,
            analyticsData = trackerData,
            savedState = savedStateHandle,
        )
    }

    @Test
    fun `given cash payment is pending, when it succeeds, then exit is blocked until the response`() = runTest {
        val result = CompletableDeferred<Result<Unit>>()
        whenever(repository.completeOrder(any(), any())).doSuspendableAnswer { result.await() }

        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)
        runCurrent()
        assertThat(autoLock.blocksExit.value).isTrue()

        result.complete(Result.success(Unit))
        advanceUntilIdle()
        assertThat(autoLock.blocksExit.value).isFalse()
    }

    @Test
    fun `given delayed country lookup, when cash succeeds, then timing includes metadata lookup`() = runTest {
        // GIVEN
        trackerData.startCheckoutTiming("remote")
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.success(Unit))
        val country = CompletableDeferred<String?>()
        whenever(wooStore.getStoreCountryCode(any())).doSuspendableAnswer { country.await() }
        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)
        runCurrent()
        whenever(timingClock.milliseconds()).thenReturn(120L)
        trackerData.paymentConfirmed()
        whenever(timingClock.milliseconds()).thenReturn(350L)
        country.complete("US")
        advanceUntilIdle()
        // THEN
        val success = argumentCaptor<CashCollectPaymentSuccess>()
        verify(tracker).track(success.capture())
        assertThat(success.firstValue.properties)
            .containsEntry("pos_time_since_checkout_started_ms", 350L)
            .containsEntry("sync_strategy", "remote")
            .doesNotContainKey("pos_time_since_payment_confirmed_ms")
        assertThat(trackerData.cardPaymentTiming())
            .containsEntry("pos_time_since_checkout_started_ms", 350L)
            .containsEntry("pos_time_since_payment_confirmed_ms", 230L)
    }

    @Test
    fun `given order exists, when ViewModel initializes, then state is Collecting`() = runTest {
        // WHEN
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isInstanceOf(WooPosCashPaymentState.Collecting::class.java)
        val collectingState = state as WooPosCashPaymentState.Collecting
        assertThat(collectingState.total).isEqualTo(BigDecimal("100.00"))
        assertThat(collectingState.totalText).isEqualTo("Total: $100.00")
        assertThat(collectingState.currencySymbol).isEqualTo("$")
        assertThat(collectingState.currencyPosition).isEqualTo(CurrencyPosition.LEFT)
        assertThat(collectingState.decimalSeparator).isEqualTo(".")
        assertThat(collectingState.numberOfDecimals).isEqualTo(2)
    }

    @Test
    fun `when ViewModel initializes, then entered amount prefilled with total value and button is enabled`() = runTest {
        // WHEN
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isInstanceOf(WooPosCashPaymentState.Collecting::class.java)
        val collectingState = state as WooPosCashPaymentState.Collecting
        assertThat(collectingState.enteredAmount).isEqualTo(BigDecimal("100.00"))
        assertThat(collectingState.button.status).isEqualTo(WooPosCashPaymentState.Collecting.Button.Status.ENABLED)
    }

    @Test
    fun `given valid amount,when onUIEvent AmountChanged , then button is enabled and changeDue is updated`() = runTest {
        // GIVEN
        val enteredAmount = BigDecimal("120.00")
        val changeDue = BigDecimal("20.00")
        whenever(resourceProvider.getString(R.string.woopos_cash_payment_change_due, "20.00"))
            .thenReturn("Change Due: $20.00")
        whenever(priceFormat(changeDue)).thenReturn("20.00")

        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.AmountChanged(enteredAmount))
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isInstanceOf(WooPosCashPaymentState.Collecting::class.java)
        val collectingState = state as WooPosCashPaymentState.Collecting
        assertThat(collectingState.enteredAmount).isEqualTo(enteredAmount)
        assertThat(collectingState.changeDueText).isEqualTo("Change Due: $20.00")
        assertThat(collectingState.changeDue).isEqualTo(changeDue)
        assertThat(collectingState.button.status).isEqualTo(WooPosCashPaymentState.Collecting.Button.Status.ENABLED)
    }

    @Test
    fun `given invalid amount less than total, when onUIEvent AmountChanged, then button is disabled`() = runTest {
        // GIVEN
        val enteredAmount = BigDecimal("30.00")

        // WHEN
        viewModel.onUIEvent(
            WooPosCashPaymentUIEvent.AmountChanged(enteredAmount)
        )
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isInstanceOf(WooPosCashPaymentState.Collecting::class.java)
        val collectingState = state as WooPosCashPaymentState.Collecting
        assertThat(collectingState.enteredAmount).isEqualTo(enteredAmount)
        assertThat(collectingState.changeDueText).isEqualTo("")
        assertThat(collectingState.changeDue).isNull()
        assertThat(collectingState.button.status).isEqualTo(WooPosCashPaymentState.Collecting.Button.Status.DISABLED)
    }

    @Test
    fun `given changeDue is set, when onUIEvent CompleteOrderClicked, then changeDue is passed to completeOrder`() = runTest {
        // GIVEN
        val enteredAmount = BigDecimal("120.00")
        val changeDue = BigDecimal("20.00")
        whenever(resourceProvider.getString(R.string.woopos_cash_payment_change_due, "20.00"))
            .thenReturn("Change Due: $20.00")
        whenever(priceFormat(changeDue)).thenReturn("20.00")
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.success(Unit))

        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.AmountChanged(enteredAmount))
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isEqualTo(WooPosCashPaymentState.Complete)
        verify(repository).completeOrder(any(), eq(changeDue.toString()))
    }

    @Test
    fun `given repository completes order successfully, when onUIEvent CompleteOrderClicked, then state is Complete`() = runTest {
        // GIVEN
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.success(Unit))

        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isEqualTo(WooPosCashPaymentState.Complete)
        verify(repository).completeOrder(any(), any())
    }

    @Test
    fun `given order missing after successful completion, when complete clicked, then success is tracked and home opens`() =
        runTest {
            // GIVEN
            whenever(repository.completeOrder(123L, "null")).thenReturn(Result.success(Unit))
            whenever(repository.getOrderById(123L)).thenReturn(null)

            viewModel.navigationEvent.test {
                // WHEN
                viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)

                // THEN
                assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.OpenHomeFromCashPaymentAfterSuccessfulPayment)
                assertThat(viewModel.state.value).isEqualTo(WooPosCashPaymentState.Complete)
            }
            verify(tracker).track(
                check { event ->
                    assertThat(event).isInstanceOf(CashCollectPaymentSuccess::class.java)
                    val properties: Map<String, *> = (event as CashCollectPaymentSuccess).properties
                    assertThat(properties["payment_method_type"]).isEqualTo("cash")
                    assertThat(properties["plugin_slug"]).isEqualTo("cod")
                    assertThat(properties).doesNotContainKeys("amount_normalized", "currency", "order_id")
                }
            )
        }

    @Test
    fun `given repository fails to complete order, when onUIEvent CompleteOrderClicked, then error message is set and button is enabled`() = runTest {
        // GIVEN
        val errorMessage = givenRepoFailsToCompleteOrder()

        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isInstanceOf(WooPosCashPaymentState.Collecting::class.java)
        val collectingState = state as WooPosCashPaymentState.Collecting
        assertThat(collectingState.errorMessage).isEqualTo(errorMessage)
        assertThat(collectingState.button.status).isEqualTo(WooPosCashPaymentState.Collecting.Button.Status.ENABLED)
        verify(repository).completeOrder(any(), any())
    }

    @Test
    fun `given repository fails to complete order, when onUIEvent CompleteOrderClicked, then event is tracked`() = runTest {
        // GIVEN
        givenRepoFailsToCompleteOrder()

        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)

        // THEN
        verify(tracker).track(CashPaymentFailed)
    }

    @Test
    fun `when Complete button tapped, then should track event`() = runTest {
        // GIVEN
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.success(Unit))

        // WHEN
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)

        // THEN
        verify(tracker).track(CashPaymentTapped)
    }

    @Test
    fun `given excess cash tendered, when state is Complete, then tracks gross order total`() = runTest {
        // GIVEN
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.success(Unit))

        // WHEN
        whenever(priceFormat(BigDecimal("20.00"))).thenReturn("20.00")
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.AmountChanged(BigDecimal("120.00")))
        viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)
        val state = viewModel.state.first()

        // THEN
        assertThat(state).isEqualTo(WooPosCashPaymentState.Complete)
        verify(tracker).track(
            check { event ->
                assertThat(event).isInstanceOf(CashCollectPaymentSuccess::class.java)
                val properties: Map<String, *> = (event as CashCollectPaymentSuccess).properties
                assertThat(properties["amount_normalized"]).isEqualTo(10000L)
                assertThat(properties["country"]).isEqualTo("US")
                assertThat(properties["currency"]).isEqualTo("EUR")
                assertThat(properties["order_id"]).isEqualTo(123L)
            }
        )
    }

    @Test
    fun `given source is CHECKOUT, when order completed successfully, then navigation event is OpenHomeFromCashPaymentAfterSuccessfulPayment`() = runTest {
        // GIVEN
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.success(Unit))

        // WHEN & THEN
        viewModel.navigationEvent.test {
            viewModel.onUIEvent(WooPosCashPaymentUIEvent.CompleteOrderClicked)

            val event = awaitItem()
            assertThat(event).isEqualTo(WooPosNavigationEvent.OpenHomeFromCashPaymentAfterSuccessfulPayment)
        }
    }

    @Test
    fun `given source is CHECKOUT, when onBackClicked, then GoBack emitted`() = runTest {
        // WHEN & THEN
        viewModel.navigationEvent.test {
            viewModel.onBackClicked()

            val event = awaitItem()
            assertThat(event).isEqualTo(WooPosNavigationEvent.GoBack)
        }
    }

    private suspend fun givenRepoFailsToCompleteOrder(): String {
        val errorMessage = "Something went wrong"
        whenever(repository.completeOrder(any(), any())).thenReturn(Result.failure(Exception()))
        whenever(resourceProvider.getString(R.string.woopos_cash_payment_error_message))
            .thenReturn(errorMessage)
        return errorMessage
    }
}
