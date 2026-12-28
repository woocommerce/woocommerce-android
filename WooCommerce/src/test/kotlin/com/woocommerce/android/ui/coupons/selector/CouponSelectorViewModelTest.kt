package com.woocommerce.android.ui.coupons.selector

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.AppConstants
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.coupons.CouponListHandler
import com.woocommerce.android.ui.coupons.CouponListItem
import com.woocommerce.android.util.CouponUtils
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.advanceTimeAndRun
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ExitWithResult
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.store.WooCommerceStore

@ExperimentalCoroutinesApi
class CouponSelectorViewModelTest : BaseUnitTest() {
    private val wooCommerceStore: WooCommerceStore = mock()
    private val selectedSite: SelectedSite = mock()
    private val couponsStateFlow = MutableStateFlow(emptyList<Coupon>())
    private val couponListHandler: CouponListHandler = mock {
        on { couponsFlow } doReturn couponsStateFlow
    }
    private val currencyFormatter: CurrencyFormatter = mock()
    private val resourceProvider: ResourceProvider = mock()
    private val couponUtils = CouponUtils(
        currencyFormatter = currencyFormatter,
        resourceProvider = resourceProvider
    )
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()

    private lateinit var viewModel: CouponSelectorViewModel

    suspend fun setup(
        savedState: SavedStateHandle = SavedStateHandle(),
        prepareMocks: suspend () -> Unit = {},
    ) {
        prepareMocks()
        viewModel = CouponSelectorViewModel(
            couponListHandler = couponListHandler,
            wooCommerceStore = wooCommerceStore,
            selectedSite = selectedSite,
            couponUtils = couponUtils,
            analyticsTrackerWrapper = analyticsTrackerWrapper,
            savedState = savedState
        )
    }

    @Test
    fun `when screen is loaded, then fetch coupons`() = testBlocking {
        // WHEN
        setup {
            whenever(couponListHandler.fetchCoupons(forceRefresh = true)).doSuspendableAnswer {
                delay(1L)
                return@doSuspendableAnswer Result.success(false)
            }
        }

        val fetchingState = viewModel.couponSelectorState.captureValues().last()

        // THEN

        verify(couponListHandler).fetchCoupons(forceRefresh = true)
        assertThat(fetchingState.loadingState).isEqualTo(LoadingState.Loading)
    }

    @Test
    fun `when load more is requested, then load next page`() = testBlocking {
        setup()

        // WHEN
        viewModel.onLoadMore()

        // THEN

        verify(couponListHandler).loadMore()
    }

    @Test
    fun `when list is swiped down, then force refresh coupon lists`() = testBlocking {
        setup()
        clearInvocations(couponListHandler)

        // WHEN
        viewModel.onRefresh()

        // THEN
        verify(couponListHandler).fetchCoupons(forceRefresh = true)
    }

    @Test
    fun `when fetching coupons fails, then show an error`() = testBlocking {
        // WHEN
        setup {
            whenever(couponListHandler.fetchCoupons(forceRefresh = true)).thenReturn(Result.failure(Exception()))
        }

        val event = viewModel.event.captureValues().filterIsInstance<ShowSnackbar>().last()

        // THEN
        assertThat(event.message).isEqualTo(R.string.coupon_list_loading_failed)
    }

    @Test
    fun `when loading next page fails, then show an error`() = testBlocking {
        // WHEN
        setup {
            whenever(couponListHandler.loadMore()).thenReturn(Result.failure(Exception()))
        }
        viewModel.onLoadMore()
        advanceUntilIdle()
        val event = viewModel.event.captureValues().filterIsInstance<ShowSnackbar>().last()

        // THEN
        assertThat(event.message).isEqualTo(R.string.coupon_list_loading_failed)
    }

    @Test
    fun `when refreshing fails, then show an error`() = testBlocking {
        // WHEN
        setup {
            whenever(couponListHandler.fetchCoupons(forceRefresh = true)).thenReturn(Result.failure(Exception()))
        }

        viewModel.onRefresh()
        advanceUntilIdle()
        val event = viewModel.event.captureValues().filterIsInstance<ShowSnackbar>().last()

        // THEN
        assertThat(event.message).isEqualTo(R.string.coupon_list_loading_failed)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun `given non-empty coupon list, when a coupon is tapped, then screen returns with a correct result`() =
        testBlocking {
            // GIVEN
            setup()
            val coupon = CouponListItem(1, "Coupon", "10", true)
            var event: ExitWithResult<String>? = null
            viewModel.event.observeForever {
                event = it as? ExitWithResult<String>
            }

            // WHEN
            viewModel.onCouponClicked(coupon)

            // THEN
            assertThat(event).isInstanceOf(ExitWithResult::class.java)
            val couponCode = (event as ExitWithResult<String>).data
            assertThat(couponCode).isEqualTo(coupon.code)
        }

    @Test
    fun `given coupon list empty, when user click on Go to Coupons List, then event is tracked`() = testBlocking {
        // GIVEN
        setup {
            whenever(couponListHandler.couponsFlow).thenReturn(couponsStateFlow)
        }

        // WHEN
        viewModel.onEmptyScreenButtonClicked()

        // THEN
        verify(analyticsTrackerWrapper).track(AnalyticsEvent.ORDER_GO_TO_COUPON_BUTTON_TAPPED)
    }

    @Test
    fun `given no search, when the typing delay has not passed, then the search is not fetched`() = testBlocking {
        // GIVEN
        setup()

        // WHEN
        viewModel.onSearchQueryChanged("SUMMER")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS - 1)

        // THEN
        verify(couponListHandler, never()).fetchCoupons(searchQuery = "SUMMER", forceRefresh = true)
    }

    @Test
    fun `given no search, when the typing delay passes, then the search is fetched and becomes active`() = testBlocking {
        // GIVEN
        setup()
        val states = viewModel.couponSelectorState.captureValues()

        // WHEN
        viewModel.onSearchQueryChanged("SUMMER")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)

        // THEN
        verify(couponListHandler).fetchCoupons(searchQuery = "SUMMER", forceRefresh = true)
        assertThat(states.last().searchQuery).isEqualTo("SUMMER")
        assertThat(states.last().isSearchActive).isTrue()
    }

    @Test
    fun `given a search is being typed, when the query changes quickly, then only the last query is fetched`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            viewModel.onSearchQueryChanged("S")
            advanceTimeAndRun(100L)
            viewModel.onSearchQueryChanged("SU")
            advanceTimeAndRun(100L)
            viewModel.onSearchQueryChanged("SUM")
            advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)

            // THEN
            verify(couponListHandler).fetchCoupons(searchQuery = "SUM", forceRefresh = true)
            verify(couponListHandler, never()).fetchCoupons(searchQuery = "S", forceRefresh = true)
            verify(couponListHandler, never()).fetchCoupons(searchQuery = "SU", forceRefresh = true)
        }

    @Test
    fun `given a search is in flight, when the query changes, then the superseded search does not show an error`() =
        testBlocking {
            // GIVEN
            setup {
                whenever(couponListHandler.fetchCoupons(searchQuery = "SUM", forceRefresh = true)).doSuspendableAnswer {
                    delay(200L)
                    Result.failure(Exception())
                }
                whenever(
                    couponListHandler.fetchCoupons(searchQuery = "SUMMER", forceRefresh = true)
                ).doSuspendableAnswer {
                    delay(200L)
                    Result.success(false)
                }
            }
            val states = viewModel.couponSelectorState.captureValues()
            val events = viewModel.event.captureValues()
            viewModel.onSearchQueryChanged("SUM")
            advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)

            // WHEN
            viewModel.onSearchQueryChanged("SUMMER")
            advanceTimeAndRun(350L)

            // THEN
            assertThat(states.last().loadingState).isEqualTo(LoadingState.Loading)
            assertThat(events).isEmpty()

            advanceUntilIdle()
            verify(couponListHandler).fetchCoupons(searchQuery = "SUMMER", forceRefresh = true)
            assertThat(events).isEmpty()
        }

    @Test
    fun `given a load more is in flight, when load more is requested again, then the next page is not requested twice`() =
        testBlocking {
            // GIVEN
            setup {
                whenever(couponListHandler.loadMore()).doSuspendableAnswer {
                    delay(1000L)
                    Result.success(true)
                }
            }
            viewModel.onLoadMore()

            // WHEN
            viewModel.onLoadMore()
            advanceTimeAndRun(1000L)

            // THEN
            verify(couponListHandler, times(1)).loadMore()
        }

    @Test
    fun `given no search, when only whitespace is typed, then no search is fetched and search is not active`() =
        testBlocking {
            // GIVEN
            setup()
            val states = viewModel.couponSelectorState.captureValues()
            clearInvocations(couponListHandler)

            // WHEN
            viewModel.onSearchQueryChanged("   ")
            advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)

            // THEN
            verifyNoInteractions(couponListHandler)
            assertThat(states.last().isSearchActive).isFalse()
        }

    @Test
    fun `given a search, when a trailing space is typed, then the search is not fetched again`() = testBlocking {
        // GIVEN
        setup()
        viewModel.onSearchQueryChanged("SALE")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)
        clearInvocations(couponListHandler)

        // WHEN
        viewModel.onSearchQueryChanged("SALE ")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)

        // THEN
        verifyNoInteractions(couponListHandler)
    }

    @Test
    fun `given an active search, when the query is cleared, then all coupons are fetched immediately`() = testBlocking {
        // GIVEN
        setup()
        viewModel.onSearchQueryChanged("SALE")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)
        clearInvocations(couponListHandler)

        // WHEN
        viewModel.onSearchQueryChanged("")

        // THEN
        verify(couponListHandler).fetchCoupons(searchQuery = null, forceRefresh = true)
    }

    @Test
    fun `given a search is pending, when the keyboard search is tapped, then the search is fetched immediately`() =
        testBlocking {
            // GIVEN
            setup()
            viewModel.onSearchQueryChanged("SUM")
            advanceTimeAndRun(100L)

            // WHEN
            viewModel.onSearchSubmitted()

            // THEN
            verify(couponListHandler).fetchCoupons(searchQuery = "SUM", forceRefresh = true)

            advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)
            verify(couponListHandler, times(1)).fetchCoupons(searchQuery = "SUM", forceRefresh = true)

            // WHEN
            viewModel.onSearchSubmitted()

            // THEN
            verify(couponListHandler, times(2)).fetchCoupons(searchQuery = "SUM", forceRefresh = true)
        }

    @Test
    fun `given an active search, when the list is pulled to refresh, then the search is refreshed and errors shown`() =
        testBlocking {
            // GIVEN
            setup()
            viewModel.onSearchQueryChanged("SALE")
            advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)
            whenever(couponListHandler.fetchCoupons(searchQuery = "SALE", forceRefresh = true))
                .thenReturn(Result.failure(Exception()))
            val events = viewModel.event.captureValues()

            // WHEN
            viewModel.onRefresh()
            advanceUntilIdle()

            // THEN
            verify(couponListHandler, times(2)).fetchCoupons(searchQuery = "SALE", forceRefresh = true)
            assertThat(events).containsExactly(ShowSnackbar(R.string.coupon_list_search_failed))
        }

    @Test
    fun `given an active search, when load more is requested, then the next page is loaded and errors shown`() =
        testBlocking {
            // GIVEN
            setup()
            viewModel.onSearchQueryChanged("SALE")
            advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)
            whenever(couponListHandler.loadMore()).thenReturn(Result.failure(Exception()))
            val events = viewModel.event.captureValues()

            // WHEN
            viewModel.onLoadMore()
            advanceUntilIdle()

            // THEN
            verify(couponListHandler).loadMore()
            assertThat(events).containsExactly(ShowSnackbar(R.string.coupon_list_search_failed))
        }

    @Test
    fun `given a fetch is in flight, when load more is requested, then it waits for the fetch to finish`() =
        testBlocking {
            // GIVEN
            setup {
                whenever(couponListHandler.fetchCoupons(forceRefresh = true)).doSuspendableAnswer {
                    delay(1000L)
                    Result.success(true)
                }
            }

            // WHEN
            viewModel.onLoadMore()

            // THEN
            verify(couponListHandler, never()).loadMore()

            advanceTimeAndRun(1000L)
            verify(couponListHandler).loadMore()
        }

    @Test
    fun `given clearing search fails, when load more is requested, then load more is skipped`() = testBlocking {
        // GIVEN
        setup()
        viewModel.onSearchQueryChanged("SALE")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)
        whenever(couponListHandler.fetchCoupons(searchQuery = null, forceRefresh = true))
            .thenReturn(Result.failure(Exception()))
        viewModel.onSearchQueryChanged("")

        // WHEN
        viewModel.onLoadMore()

        // THEN
        verify(couponListHandler, never()).loadMore()

        // WHEN
        whenever(couponListHandler.fetchCoupons(searchQuery = null, forceRefresh = true))
            .thenReturn(Result.success(true))
        viewModel.onRefresh()
        viewModel.onLoadMore()

        // THEN
        verify(couponListHandler).loadMore()
    }

    @Test
    fun `given a search, when the search fails, then show a search error`() = testBlocking {
        // GIVEN
        setup {
            whenever(couponListHandler.fetchCoupons(searchQuery = "SUMMER", forceRefresh = true))
                .thenReturn(Result.failure(Exception()))
        }
        val events = viewModel.event.captureValues()

        // WHEN
        viewModel.onSearchQueryChanged("SUMMER")
        advanceTimeAndRun(AppConstants.SEARCH_TYPING_DELAY_MS)

        // THEN
        assertThat(events).containsExactly(ShowSnackbar(R.string.coupon_list_search_failed))
    }

    @Test
    fun `given a saved search query, when the screen is restored, then only the filtered coupons are fetched`() =
        testBlocking {
            // GIVEN
            val savedState = SavedStateHandle(mapOf(CouponSelectorViewModel.KEY_SEARCH_QUERY to "SUMMER"))

            // WHEN
            setup(savedState = savedState)
            val states = viewModel.couponSelectorState.captureValues()

            // THEN
            verify(couponListHandler).fetchCoupons(searchQuery = "SUMMER", forceRefresh = true)
            verify(couponListHandler, never()).fetchCoupons(searchQuery = null, forceRefresh = true)
            assertThat(states.last().searchQuery).isEqualTo("SUMMER")
            assertThat(states.last().isSearchActive).isTrue()
        }
}
