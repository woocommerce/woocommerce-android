package com.woocommerce.android.ui.coupons.selector

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import com.woocommerce.android.AppConstants
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.coupons.CouponListHandler
import com.woocommerce.android.ui.coupons.CouponListItem
import com.woocommerce.android.ui.coupons.toUiModel
import com.woocommerce.android.util.CouponUtils
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.store.WooCommerceStore
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class CouponSelectorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val wooCommerceStore: WooCommerceStore,
    private val selectedSite: SelectedSite,
    private val couponListHandler: CouponListHandler,
    private val couponUtils: CouponUtils,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
) : ScopedViewModel(savedState) {

    private val currencyCode = async { wooCommerceStore.getSiteSettings(selectedSite.get())?.currencyCode }

    private val loadingState = MutableStateFlow(LoadingState.Idle)
    private val searchQuery = savedState.getStateFlow(this, "", key = KEY_SEARCH_QUERY)
    private var fetchJob: Job? = null
    private var loadMoreJob: Job? = null

    val couponSelectorState = combine(
        flow = couponListHandler.couponsFlow
            .map { coupons -> coupons.map { it.toUiModel(couponUtils, currencyCode.await()) } },
        flow2 = loadingState.withIndex()
            .debounce {
                if (it.index != 0 && it.value == LoadingState.Idle) {
                    // When resetting to Idle, wait a bit to make sure the coupons list has been fetched from DB
                    LOADING_STATE_DELAY
                } else {
                    0L
                }
            }
            .map { it.value },
        flow3 = searchQuery,
    ) { coupons, loadingState, searchQuery ->
        CouponSelectorState(
            loadingState = loadingState,
            coupons = coupons,
            searchQuery = searchQuery,
        )
    }.asLiveData()

    init {
        fetchCoupons(LoadingState.Loading)
    }

    fun onCouponClicked(coupon: CouponListItem) {
        triggerEvent(MultiLiveEvent.Event.ExitWithResult(coupon.code))
    }

    fun onSearchQueryChanged(query: String) {
        val isSameSearch = query.trim() == searchQuery.value.trim()
        searchQuery.value = query
        if (!isSameSearch) {
            fetchCoupons(
                state = LoadingState.Loading,
                delayMs = if (query.isBlank()) 0L else AppConstants.SEARCH_TYPING_DELAY_MS,
            )
        }
    }

    fun onSearchSubmitted() {
        fetchCoupons(LoadingState.Loading)
    }

    fun onLoadMore() {
        if (loadMoreJob?.isActive == true) return
        loadMoreJob = launch {
            fetchJob?.join()
            loadingState.value = LoadingState.Appending
            couponListHandler
                .loadMore()
                .onFailure {
                    triggerEvent(
                        MultiLiveEvent.Event.ShowSnackbar(
                            if (searchQuery.value.isNotBlank()) {
                                R.string.coupon_list_search_failed
                            } else {
                                R.string.coupon_list_loading_failed
                            }
                        )
                    )
                }
            loadingState.value = LoadingState.Idle
        }
    }

    fun onRefresh() = fetchCoupons(LoadingState.Refreshing)

    fun onEmptyScreenButtonClicked() {
        triggerEvent(NavigateToCouponList)
        analyticsTrackerWrapper.track(AnalyticsEvent.ORDER_GO_TO_COUPON_BUTTON_TAPPED)
    }

    private fun fetchCoupons(state: LoadingState, delayMs: Long = 0L) {
        loadMoreJob?.cancel()
        fetchJob?.cancel()
        fetchJob = launch {
            loadingState.value = state
            if (delayMs > 0L) delay(delayMs)
            val query = searchQuery.value.trim().takeIf { it.isNotEmpty() }
            couponListHandler.fetchCoupons(searchQuery = query, forceRefresh = true)
                .onFailure {
                    triggerEvent(
                        MultiLiveEvent.Event.ShowSnackbar(
                            if (query != null) {
                                R.string.coupon_list_search_failed
                            } else {
                                R.string.coupon_list_loading_failed
                            }
                        )
                    )
                }
            loadingState.value = LoadingState.Idle
        }
    }

    companion object {
        private const val LOADING_STATE_DELAY = 100L
        internal const val KEY_SEARCH_QUERY = "search_query"
    }
}

data class CouponSelectorState(
    val loadingState: LoadingState = LoadingState.Idle,
    val coupons: List<CouponListItem> = emptyList(),
    val searchQuery: String = "",
) {
    val isSearchActive: Boolean get() = searchQuery.isNotBlank()
}

enum class LoadingState {
    Idle, Loading, Refreshing, Appending
}

object NavigateToCouponList : MultiLiveEvent.Event()
