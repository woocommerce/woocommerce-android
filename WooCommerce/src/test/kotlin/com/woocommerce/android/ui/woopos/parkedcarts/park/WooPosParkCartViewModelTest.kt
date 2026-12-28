package com.woocommerce.android.ui.woopos.parkedcarts.park

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import app.cash.turbine.test
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosHeldOrder
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartSnapshot
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosParkCartViewModelTest {
    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    @Rule
    @JvmField
    val instantTaskRule = InstantTaskExecutorRule()

    private val repository: WooPosParkedCartsRepository = mock()
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val formatPrice: WooPosFormatPrice = mock()
    private val resourceProvider: ResourceProvider = mock()

    private val request = WooPosParkCartRequest(
        items = emptyList(),
        snapshot = WooPosParkedCartSnapshot(
            rows = listOf(WooPosParkedCartSnapshot.Row.Product(productId = 1L, name = "Hat", quantity = 3))
        ),
        itemCount = 3,
        heldOrder = WooPosHeldOrder(id = 42L, total = BigDecimal("9.99")),
        isCartEmpty = false,
        canPark = true,
    )

    @Before
    fun setUp() = runTest {
        whenever(formatPrice(BigDecimal("9.99"))).thenReturn("$9.99")
        whenever(
            resourceProvider.getQuantityString(
                quantity = eq(3),
                default = eq(R.string.woopos_parked_carts_item_count_multiple),
                zero = eq(R.string.woopos_parked_carts_item_count_multiple),
                one = eq(R.string.woopos_parked_carts_item_count),
            )
        ).thenReturn("3 items")
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_park_error)).thenReturn("Park error")
    }

    @Test
    fun `when ParkClicked with name Sam, then park called with request and Sam, CartParked sent and GoBack`() = runTest {
        // GIVEN
        whenever(repository.park(request, "Sam")).thenReturn(Result.success(Unit))
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkCartUIEvent.NameChanged("Sam"))

        viewModel.navigationEvent.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)

            // THEN
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)
        }
        verify(repository).park(request, "Sam")
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CartParked)
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.CartParked)
    }

    @Test
    fun `given park fails, when ParkClicked, then errorMessage shown and isParking false and no CartParked`() = runTest {
        // GIVEN
        whenever(repository.park(any(), anyOrNull())).thenReturn(Result.failure(Exception("boom")))
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)

        // THEN
        val state = viewModel.state.value!!
        assertThat(state.errorMessage).isEqualTo("Park error")
        assertThat(state.isParking).isFalse()
        verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.CartParked)
        verify(analyticsTracker, never()).track(WooPosAnalyticsEvent.Event.CartParked)
    }

    @Test
    fun `given held order was paid, when ParkClicked, then the generic park error is shown`() = runTest {
        // GIVEN
        whenever(repository.park(any(), anyOrNull()))
            .thenReturn(Result.failure(WooPosParkedCartsRepository.HeldOrderPaidException()))
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)

        // THEN
        assertThat(viewModel.state.value!!.errorMessage).isEqualTo("Park error")
    }

    @Test
    fun `given parking in progress, when ParkClicked again, then park called once`() = runTest {
        // GIVEN
        val parkResult = CompletableDeferred<Result<Unit>>()
        whenever(repository.park(any(), anyOrNull())).doSuspendableAnswer { parkResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)
        assertThat(viewModel.state.value!!.isParking).isTrue()

        // WHEN
        viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)
        parkResult.complete(Result.failure(Exception("boom")))

        // THEN
        verify(repository, times(1)).park(any(), anyOrNull())
    }

    @Test
    fun `given parking in progress, when BackClicked, then GoBack is not sent`() = runTest {
        // GIVEN
        val parkResult = CompletableDeferred<Result<Unit>>()
        whenever(repository.park(any(), anyOrNull())).doSuspendableAnswer { parkResult.await() }
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)

        viewModel.navigationEvent.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkCartUIEvent.BackClicked)

            // THEN
            expectNoEvents()
        }
        parkResult.complete(Result.failure(Exception("boom")))
    }

    @Test
    fun `given park succeeded while nothing collected, when collecting, then GoBack is delivered`() = runTest {
        // GIVEN
        whenever(repository.park(any(), anyOrNull())).thenReturn(Result.success(Unit))
        val viewModel = createStartedViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)

        // THEN
        viewModel.navigationEvent.test {
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)
        }
    }

    @Test
    fun `given park succeeded, when BackClicked, then no second GoBack is sent and park is not repeated`() = runTest {
        // GIVEN
        whenever(repository.park(any(), anyOrNull())).thenReturn(Result.success(Unit))
        val viewModel = createStartedViewModel()

        viewModel.navigationEvent.test {
            viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)

            // WHEN
            viewModel.onUIEvent(WooPosParkCartUIEvent.BackClicked)
            viewModel.onUIEvent(WooPosParkCartUIEvent.ParkClicked)

            // THEN
            expectNoEvents()
        }
        verify(repository, times(1)).park(any(), anyOrNull())
    }

    @Test
    fun `when BackClicked, then GoBack is sent`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel()

        viewModel.navigationEvent.test {
            // WHEN
            viewModel.onUIEvent(WooPosParkCartUIEvent.BackClicked)

            // THEN
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)
        }
    }

    @Test
    fun `given request with 3 items and held order total 9_99, when started, then itemCountText 3 items and totalText formatted`() = runTest {
        // WHEN
        val viewModel = createStartedViewModel()

        // THEN
        val state = viewModel.state.value!!
        assertThat(state.itemCountText).isEqualTo("3 items")
        assertThat(state.totalText).isEqualTo("$9.99")
        assertThat(state.name).isEmpty()
        assertThat(state.isParking).isFalse()
        assertThat(state.errorMessage).isNull()
    }

    @Test
    fun `given no held order, when started, then totalText null`() = runTest {
        // WHEN
        val viewModel = createStartedViewModel(request.copy(heldOrder = null))

        // THEN
        assertThat(viewModel.state.value!!.totalText).isNull()
    }

    @Test
    fun `given already started, when started again, then the entered name is kept`() = runTest {
        // GIVEN
        val viewModel = createStartedViewModel()
        viewModel.onUIEvent(WooPosParkCartUIEvent.NameChanged("Sam"))

        // WHEN
        viewModel.start(request)

        // THEN
        assertThat(viewModel.state.value!!.name).isEqualTo("Sam")
    }

    private fun createStartedViewModel(parkRequest: WooPosParkCartRequest = request) =
        WooPosParkCartViewModel(
            repository = repository,
            childrenToParentEventSender = childrenToParentEventSender,
            analyticsTracker = analyticsTracker,
            formatPrice = formatPrice,
            resourceProvider = resourceProvider,
        ).apply { start(parkRequest) }
}
