package com.woocommerce.android.ui.orders.creation

import android.os.Parcelable
import android.view.View
import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.distinctUntilChanged
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R
import com.woocommerce.android.R.string
import com.woocommerce.android.WooException
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.ADD_CUSTOM_AMOUNT_DONE_TAPPED
import com.woocommerce.android.analytics.AnalyticsEvent.ADD_CUSTOM_AMOUNT_NAME_ADDED
import com.woocommerce.android.analytics.AnalyticsEvent.ADD_CUSTOM_AMOUNT_PERCENTAGE_ADDED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_COUPON_ADD
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_COUPON_REMOVE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CREATE_BUTTON_TAPPED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CREATION_FAILED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CREATION_PRODUCT_BARCODE_SCANNING_TAPPED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CREATION_REMOVE_CUSTOM_AMOUNT_TAPPED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CREATION_SUCCESS
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CUSTOMER_ADD
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_CUSTOMER_DELETE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_FEE_ADD
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_FEE_REMOVE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_FEE_UPDATE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_NOTE_ADD
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_PRODUCT_ADD
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_PRODUCT_QUANTITY_CHANGE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_PRODUCT_REMOVE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_SHIPPING_METHOD_ADD
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_SHIPPING_METHOD_REMOVE
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_STATUS_CHANGE
import com.woocommerce.android.analytics.AnalyticsEvent.PRODUCT_SEARCH_VIA_SKU_FAILURE
import com.woocommerce.android.analytics.AnalyticsEvent.PRODUCT_SEARCH_VIA_SKU_SUCCESS
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_COUPONS_COUNT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_CUSTOM_AMOUNTS_COUNT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_CUSTOM_AMOUNT_TAX_STATUS
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_ERROR_CONTEXT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_ERROR_DESC
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_ERROR_TYPE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_EXPANDED
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_FLOW
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_FROM
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HAS_BUNDLE_CONFIGURATION
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HAS_CUSTOMER_DETAILS
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HAS_DIFFERENT_SHIPPING_DETAILS
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HAS_FEES
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HAS_SHIPPING_METHOD
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HORIZONTAL_SIZE_CLASS
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_ID
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_IS_GIFT_CARD_REMOVED
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_PARENT_ID
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_PRODUCT_ADDED_VIA
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_PRODUCT_COUNT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SCANNING_BARCODE_FORMAT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SCANNING_FAILURE_REASON
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SCANNING_SOURCE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SHIPPING_LINES_COUNT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SHIPPING_METHOD
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SOURCE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_STATUS
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_TO
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_TYPE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_USE_GIFT_CARD
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.OrderNoteType.CUSTOMER
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.PRODUCT_TYPES
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_CUSTOM_AMOUNT_TAX_STATUS_NONE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_CUSTOM_AMOUNT_TAX_STATUS_TAXABLE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_FLOW_CREATION
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_FLOW_EDITING
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_PRODUCT_CARD
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IsScreenInTwoPaneLayout
import com.woocommerce.android.analytics.deviceTypeToAnalyticsString
import com.woocommerce.android.extensions.isNotNullOrEmpty
import com.woocommerce.android.extensions.runWithContext
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.Address.Companion.EMPTY
import com.woocommerce.android.model.FeatureFeedbackSettings
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Order.OrderStatus
import com.woocommerce.android.model.Order.ShippingLine
import com.woocommerce.android.model.WooPlugin
import com.woocommerce.android.tracker.OrderDurationRecorder
import com.woocommerce.android.ui.barcodescanner.BarcodeScanningTracker
import com.woocommerce.android.ui.common.CurrencyCode
import com.woocommerce.android.ui.feedback.FeedbackRepository
import com.woocommerce.android.ui.orders.CustomAmountUIModel
import com.woocommerce.android.ui.orders.IsStoreCurrencyMatch
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewOrderStatusSelector
import com.woocommerce.android.ui.orders.creation.CreateUpdateOrder.OrderUpdateStatus
import com.woocommerce.android.ui.orders.creation.GoogleBarcodeFormatMapper.BarcodeFormat
import com.woocommerce.android.ui.orders.creation.configuration.ConfigurationType
import com.woocommerce.android.ui.orders.creation.configuration.ProductConfiguration
import com.woocommerce.android.ui.orders.creation.coupon.CouponLineDetails
import com.woocommerce.android.ui.orders.creation.coupon.CouponSection
import com.woocommerce.android.ui.orders.creation.coupon.edit.OrderCreateCouponDetailsViewModel
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.AddCustomer
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.AutoTaxRateSettingDetails
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.ChangeCustomer
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.CouponList
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.EditCoupon
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.EditCustomer
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.EditCustomerNote
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.EditFee
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.EditShipping
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.SelectItems
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.ShowCreatedOrder
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget.TaxRateSelector
import com.woocommerce.android.ui.orders.creation.product.discount.CurrencySymbolFinder
import com.woocommerce.android.ui.orders.creation.shipping.GetShippingMethodsWithOtherValue
import com.woocommerce.android.ui.orders.creation.shipping.ShippingLineSection
import com.woocommerce.android.ui.orders.creation.shipping.ShippingUpdateResult
import com.woocommerce.android.ui.orders.creation.shipping.getMethodIdOrDefault
import com.woocommerce.android.ui.orders.creation.shipping.toShippingLineDetails
import com.woocommerce.android.ui.orders.creation.taxes.GetAddressFromTaxRate
import com.woocommerce.android.ui.orders.creation.taxes.GetTaxRatesInfoDialogViewState
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting.BillingAddress
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting.ShippingAddress
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting.StoreAddress
import com.woocommerce.android.ui.orders.creation.taxes.rates.GetTaxRateLabel
import com.woocommerce.android.ui.orders.creation.taxes.rates.GetTaxRatePercentageValueText
import com.woocommerce.android.ui.orders.creation.taxes.rates.TaxRate
import com.woocommerce.android.ui.orders.creation.taxes.rates.setting.GetAutoTaxRateSetting
import com.woocommerce.android.ui.orders.creation.totals.OrderCreateEditTotalsHelper
import com.woocommerce.android.ui.orders.creation.totals.TotalsSectionsState
import com.woocommerce.android.ui.orders.creation.views.ProductAmountEvent
import com.woocommerce.android.ui.orders.customeraccount.ObserveCustomerAccountDescription
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentOrderFetchChecker
import com.woocommerce.android.ui.payments.customamounts.CustomAmountsFragment.Companion.CUSTOM_AMOUNT
import com.woocommerce.android.ui.payments.customamounts.CustomAmountsViewModel.CustomAmountType
import com.woocommerce.android.ui.products.GetUnsupportedParentRestriction
import com.woocommerce.android.ui.products.OrderCreationProductRestrictions
import com.woocommerce.android.ui.products.ParameterRepository
import com.woocommerce.android.ui.products.ProductRestriction
import com.woocommerce.android.ui.products.ProductType
import com.woocommerce.android.ui.products.inventory.FetchProductByIdentifier
import com.woocommerce.android.ui.products.selector.ProductSelectorViewModel.SelectedItem
import com.woocommerce.android.ui.products.selector.ProductSelectorViewModel.SelectedItem.Product
import com.woocommerce.android.ui.products.selector.variationIds
import com.woocommerce.android.ui.woopos.common.util.WooPosSurveysNotificationScheduler
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.viewmodel.LiveDataDelegate
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowDialog
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.combineWith
import com.woocommerce.android.viewmodel.getStateFlow
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.store.WooCommerceStore.WooPlugin.WOO_GIFT_CARDS
import org.wordpress.android.fluxc.utils.putIfNotNull
import java.math.BigDecimal
import java.util.Date
import javax.inject.Inject
import com.woocommerce.android.model.Product as ModelProduct

@HiltViewModel
@Suppress("LargeClass")
class OrderCreateEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val dispatchers: CoroutineDispatchers,
    private val orderDetailRepository: OrderDetailRepository,
    private val orderCreateEditRepository: OrderCreateEditRepository,
    private val orderCreationProductMapper: OrderCreationProductMapper,
    private val createOrderItem: CreateOrderItem,
    private val tracker: AnalyticsTrackerWrapper,
    private val barcodeScanningTracker: BarcodeScanningTracker,
    private val resourceProvider: ResourceProvider,
    private val productRestrictions: OrderCreationProductRestrictions,
    private val getUnsupportedParentRestriction: GetUnsupportedParentRestriction,
    private val getTaxRatesInfoDialogState: GetTaxRatesInfoDialogViewState,
    private val getAddressFromTaxRate: GetAddressFromTaxRate,
    private val getAutoTaxRateSetting: GetAutoTaxRateSetting,
    private val getTaxRatePercentageValueText: GetTaxRatePercentageValueText,
    private val getTaxRateLabel: GetTaxRateLabel,
    private val prefs: AppPrefs,
    private val adjustProductQuantity: AdjustProductQuantity,
    private val mapFeeLineToCustomAmountUiModel: MapFeeLineToCustomAmountUiModel,
    private val currencySymbolFinder: CurrencySymbolFinder,
    private val totalsHelper: OrderCreateEditTotalsHelper,
    private val feedbackRepository: FeedbackRepository,
    private val fetchProductByIdentifier: FetchProductByIdentifier,
    private val wooPosSurveysNotificationScheduler: WooPosSurveysNotificationScheduler,
    private val isCurrencyQueryParamSupported: IsCurrencyQueryParamSupported,
    private val isStoreCurrencyMatch: IsStoreCurrencyMatch,
    private val getDeletedOrderItems: GetDeletedOrderItems,
    private val orderFetchChecker: CardReaderPaymentOrderFetchChecker,
    observeCustomerAccountDescription: ObserveCustomerAccountDescription,
    dateUtils: DateUtils,
    autoSyncOrder: AutoSyncOrder,
    autoSyncPriceModifier: AutoSyncPriceModifier,
    parameterRepository: ParameterRepository,
    getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue
) : ScopedViewModel(savedState) {
    companion object {
        val EMPTY_BIG_DECIMAL = -Double.MAX_VALUE.toBigDecimal()
        const val MAX_PRODUCT_QUANTITY = 100_000

        /**
         * The store keeps the current account when the ID is missing, so removing it requires sending 0.
         */
        private const val REMOVED_CUSTOMER_ID = 0L
        private const val PARAMETERS_KEY = "parameters_key"
        private const val ORDER_CUSTOM_FEE_NAME = "order_custom_fee"
        const val DELAY_BEFORE_SHOWING_SHIPPING_FEEDBACK = 1000L
        const val DAYS_BEFORE_SHOWING_SHIPPING_FEEDBACK = 7
    }

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    @Suppress("OPT_IN_USAGE")
    val viewStateData = LiveDataDelegate(savedState, ViewState())
    private var viewState by viewStateData

    private val args: OrderCreateEditFormFragmentArgs by savedState.navArgs()
    val mode: Mode = args.mode

    private val flow = when (mode) {
        is Mode.Creation -> VALUE_FLOW_CREATION
        is Mode.Edit -> VALUE_FLOW_EDITING
    }

    private val pluginsInformation: MutableStateFlow<Map<String, WooPlugin>> =
        savedState.getStateFlow(
            scope = viewModelScope,
            initialValue = HashMap(),
            key = "plugins_information"
        )

    val isGiftCardExtensionEnabled
        get() = pluginsInformation.value[WOO_GIFT_CARDS.pluginName]
            ?.isOperational ?: false

    private val _giftCardToApply = savedState.getStateFlow(
        scope = viewModelScope,
        initialValue = "",
        key = "gift_card_to_apply"
    )

    private val _orderDraft = savedState.getStateFlow(
        viewModelScope,
        Order.getEmptyOrder(
            dateCreated = dateUtils.getCurrentDateInSiteTimeZone() ?: Date(),
            dateModified = dateUtils.getCurrentDateInSiteTimeZone() ?: Date()
        )
    )

    val orderDraft = _orderDraft
        .combine(_giftCardToApply) { order, giftCardToApply ->
            val appliedGiftCard = order.giftCards.firstOrNull()
            order.copy(
                selectedGiftCard = appliedGiftCard?.code ?: giftCardToApply,
                giftCardDiscountedAmount = appliedGiftCard?.used
            )
        }.asLiveData()

    val orderStatusData: LiveData<OrderStatus> = _orderDraft
        .map { it.status }
        .distinctUntilChanged()
        .map { status ->
            withContext(dispatchers.io) {
                orderDetailRepository.getOrderStatus(status.value)
            }
        }.asLiveData()

    /**
     * The customer account the order belongs to, or null when it's a guest order.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val customerAccountDescription: StateFlow<String?> = _orderDraft
        .map { order -> order.customer?.takeIf { it.hasAccount }?.customerId }
        .distinctUntilChanged()
        .flatMapLatest { customerId -> customerId?.let { observeCustomerAccountDescription(it) } ?: flowOf(null) }
        .toStateFlow(null)

    val totalsData: LiveData<TotalsSectionsState> =
        viewStateData.liveData.combineWith(
            _orderDraft.asLiveData(),
            _giftCardToApply.asLiveData()
        ) { viewState, order, giftCardToApply ->
            val appliedGiftCard = order!!.giftCards.firstOrNull()
            val displayedGiftCard = appliedGiftCard?.code ?: giftCardToApply
            totalsHelper.mapToPaymentTotalsState(
                order = order.copy(
                    selectedGiftCard = displayedGiftCard,
                    giftCardDiscountedAmount = appliedGiftCard?.used
                ),
                mode = mode,
                viewState = viewState!!,
                onGiftClicked = { onEditGiftCardButtonClicked(displayedGiftCard) },
                onTaxesLearnMore = { onTaxHelpButtonClicked() },
                onMainButtonClicked = { onTotalsSectionPrimaryButtonClicked() },
                onRecalculateButtonClicked = { onTotalsSectionRecalculateButtonClicked() },
                onExpandCollapseClicked = { onExpandCollapseTotalsClicked() },
                onHeightChanged = { onTotalsSectionHeightChanged(it) }
            )
        }

    val products: LiveData<List<OrderCreationProduct>> = _orderDraft
        .map { order -> order.items.filter { it.quantity > 0 } }
        .distinctUntilChanged()
        .map { items ->
            orderCreationProductMapper.toOrderProducts(items, _orderDraft.value.currency)
                .sortedBy { creationProduct -> creationProduct.item.productId }
        }
        .asLiveData()

    val selectedItems: StateFlow<List<SelectedItem>> =
        _orderDraft.map { order -> order.selectedItems() }.toStateFlow(emptyList())

    fun Order.selectedItems(): List<SelectedItem> = items.map { item ->
        if (item.isVariation) {
            SelectedItem.ProductVariation(item.productId, item.variationId)
        } else {
            Product(item.productId)
        }
    }

    private val _pendingSelectedItems: MutableStateFlow<List<SelectedItem>> = savedState.getStateFlow(
        viewModelScope,
        initialValue = emptyList(),
        key = "key_pending_selected_items"
    )
    val pendingSelectedItems: StateFlow<List<SelectedItem>> = _pendingSelectedItems

    val customAmounts: LiveData<List<CustomAmountUIModel>> = _orderDraft
        .map { order ->
            val currency = order.currency
            order.feesLines.map { feeLine ->
                mapFeeLineToCustomAmountUiModel(feeLine, currency)
            }
        }
        .asLiveData()

    val combinedProductAndCustomAmountsLiveData: MediatorLiveData<ViewState> = MediatorLiveData<ViewState>().apply {
        addSource(products) { products ->
            val customAmounts = customAmounts.value
            val isProductsEmpty = products?.isEmpty() == true
            viewState = viewState.copy(
                productsSectionState = ProductsSectionState(isEmpty = isProductsEmpty),
                customAmountSectionState = CustomAmountSectionState(customAmounts?.isEmpty() == true)
            )
        }

        addSource(customAmounts) { customAmounts ->
            val products = products.value
            val isCustomAmountsEmpty = customAmounts?.isEmpty() == true
            viewState = viewState.copy(
                productsSectionState = ProductsSectionState(isEmpty = products?.isEmpty() == true),
                customAmountSectionState = CustomAmountSectionState(isCustomAmountsEmpty)
            )
        }
    }

    private val _selectedCustomAmount = MutableLiveData<CustomAmountUIModel?>()
    val selectedCustomAmount: LiveData<CustomAmountUIModel?> = _selectedCustomAmount

    private val retryOrderDraftUpdateTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val syncStrategy =
        when (mode) {
            is Mode.Creation -> autoSyncPriceModifier
            is Mode.Edit -> autoSyncOrder
        }

    val currentDraft
        get() = _orderDraft.value

    private val orderCreationStatus = Order.Status.Custom(Order.Status.AUTO_DRAFT)

    private val giftCardWasEnabledAtLeastOnce: MutableStateFlow<Boolean> =
        savedState.getStateFlow(viewModelScope, false)

    val shippingLineSection = viewStateData.liveData
        .combineWith(
            orderDraft.map { it.shippingLines },
            getShippingMethodsWithOtherValue().asLiveData()
        ) { viewState, shippingLines, shippingMethods ->
            if (viewState == null || shippingLines == null || shippingMethods == null) return@combineWith null
            shippingLines.toShippingLineDetails(shippingMethods)?.let { shippingLineDetails ->
                ShippingLineSection(
                    shippingLines = shippingLineDetails,
                    isEnabled = viewState.isIdle && viewState.isEditable
                )
            }
        }.distinctUntilChanged()

    private val _couponLinesLiveData = MediatorLiveData(CouponSection(emptyList(), true))
    val couponLinesLiveData = _couponLinesLiveData.distinctUntilChanged()

    init {
        monitorPluginAvailabilityChanges()
        shouldDisplayShippingFeedback()

        _couponLinesLiveData.addSource(orderDraft) { newOrderDraft ->
            _couponLinesLiveData.value =
                _couponLinesLiveData.value
                    ?.copy(couponLines = newOrderDraft.couponLines.map { CouponLineDetails(it.code) })
        }

        _couponLinesLiveData.addSource(viewStateData.liveData) { newViewState ->
            _couponLinesLiveData.value = _couponLinesLiveData.value
                ?.copy(isEnabled = newViewState.isIdle && viewState.isEditable)
        }

        when (mode) {
            is Mode.Creation -> {
                launch {
                    val currencyCode = parameterRepository.getParameters(
                        PARAMETERS_KEY,
                        savedState
                    ).currencyCode.orEmpty()
                    _orderDraft.update { it.copy(currency = currencyCode) }
                    monitorOrderChanges()
                    // Presence of barcode indicates that this screen was called from the
                    // Order listing screen after scanning the barcode.
                    if (args.sku.isNotNullOrEmpty() && args.barcodeFormat != null) {
                        viewState = viewState.copy(isUpdatingOrderDraft = true)
                        fetchProductBySKU(
                            BarcodeOptions(sku = args.sku!!, barcodeFormat = args.barcodeFormat!!),
                            ScanningSource.ORDER_LIST
                        )
                    }
                    updateAutoTaxRateSettingState()
                    updateTaxRateSelectorButtonState()
                    getAutoTaxRateSetting()?.let {
                        onTaxRateSelected(it)
                    }
                }
            }

            is Mode.Edit -> {
                viewModelScope.launch {
                    val currencyMismatch = currencyMismatchBlockingEditing()
                    isEditingBlockedByCurrency = currencyMismatch != null
                    orderDetailRepository.getOrderById(mode.orderId)?.let { order ->
                        _orderDraft.value = order
                        viewState = viewState.copy(
                            isUpdatingOrderDraft = false,
                            showOrderUpdateSnackbar = false,
                            isEditable = order.isEditable && !isEditingBlockedByCurrency,
                            currencyMismatch = currencyMismatch
                        )
                        monitorOrderChanges()
                        updateCouponAndDiscountButtonsState(order)
                        updateAddShippingButtonVisibility(order)
                        updateAddGiftCardButtonVisibility(order)
                        updateTaxRateSelectorButtonState()
                        _pendingSelectedItems.value = _orderDraft.value.selectedItems()
                    }
                }
            }
        }
    }

    /**
     * Below the fix version the store prices any line item we add in its own currency, so editing an order in
     * another currency would silently corrupt its totals. See [IsCurrencyQueryParamSupported].
     */
    private suspend fun currencyMismatchBlockingEditing(): CurrencyMismatch? {
        val orderCurrency = args.orderCurrency ?: return null
        val currencyMatch = isStoreCurrencyMatch(orderCurrency)
        val storeCurrency = currencyMatch.storeCurrency
        if (currencyMatch.isMatch || storeCurrency == null || isCurrencyQueryParamSupported()) return null

        return CurrencyMismatch(orderCurrency = orderCurrency, storeCurrency = storeCurrency)
    }

    private var isEditingBlockedByCurrency = false

    private var _isFirstShippingLineChange = true

    private fun shouldDisplayShippingFeedback() {
        launch {
            if (_isFirstShippingLineChange && shouldDisplayShippingLinesFeedback()) {
                launch {
                    delay(DELAY_BEFORE_SHOWING_SHIPPING_FEEDBACK)
                    viewState = viewState.copy(
                        showShippingFeedback = true,
                        isTotalsExpanded = false
                    )
                    _isFirstShippingLineChange = false
                }
            }
        }
    }

    fun onDeviceConfigurationChanged(isTwoPane: Boolean) {
        val wasTwoPane = viewState.isTwoPaneLayout
        val enteredTwoPane = isTwoPane && !wasTwoPane

        if (viewState.isRecalculateNeeded && !isTwoPane) {
            // enforce items recalculation after switching to single pane mode from dual pane mode
            onProductsSelected(pendingSelectedItems.value)
            viewState = viewState.copy(isRecalculateNeeded = false)
        }
        if (enteredTwoPane) {
            // ensure that any items added in single pane mode are displayed in dual pane mode
            // in the product selector pane after switching to dual pane layout
            _pendingSelectedItems.value = _orderDraft.value.selectedItems()
        }
        viewState = viewState.copy(isTwoPaneLayout = isTwoPane)
    }

    fun selectCustomAmount(customAmount: CustomAmountUIModel) {
        _selectedCustomAmount.value = customAmount
    }

    fun clearSelectedCustomAmount() {
        _selectedCustomAmount.value = null
    }

    private suspend fun updateAutoTaxRateSettingState() {
        val rate = getAutoTaxRateSetting()
        viewState = if (rate != null) {
            viewState.copy(
                autoTaxRateSetting = AutoTaxRateSettingState(
                    isActive = true,
                    taxRateTitle = getTaxRateLabel(rate),
                    taxRateValue = getTaxRatePercentageValueText(rate)
                )
            )
        } else {
            viewState.copy(
                autoTaxRateSetting = AutoTaxRateSettingState(
                    isActive = false,
                )
            )
        }
    }

    private suspend fun updateTaxRateSelectorButtonState() {
        orderCreateEditRepository.fetchTaxBasedOnSetting().also {
            val isSetNewTaxRateButtonVisible: Boolean = when (it) {
                BillingAddress, ShippingAddress -> true
                else -> false
            } && !_orderDraft.value.isOrderPaid
            viewState = viewState.copy(
                taxBasedOnSettingLabel = it?.label ?: "",
                taxRateSelectorButtonState = viewState.taxRateSelectorButtonState.copy(
                    isShown = isSetNewTaxRateButtonVisible,
                    label = if (viewState.autoTaxRateSetting.isActive) {
                        resourceProvider.getString(string.order_creation_edit_tax_rate)
                    } else {
                        resourceProvider.getString(string.order_creation_set_tax_rate)
                    }
                )
            )
        }
    }

    private val TaxBasedOnSetting.label: String
        get() = when (this) {
            StoreAddress -> resourceProvider.getString(string.order_creation_tax_based_on_store_address)
            BillingAddress -> resourceProvider.getString(string.order_creation_tax_based_on_billing_address)
            ShippingAddress -> resourceProvider.getString(string.order_creation_tax_based_on_shipping_address)
        }

    private fun handleCouponEditResult(couponEditResult: OrderCreateCouponDetailsViewModel.CouponEditResult) {
        when (couponEditResult) {
            is OrderCreateCouponDetailsViewModel.CouponEditResult.RemoveCoupon -> {
                removeCoupon(couponEditResult.couponCode)
            }
        }
    }

    fun onCouponEditResult(couponEditResult: OrderCreateCouponDetailsViewModel.CouponEditResult) {
        handleCouponEditResult(couponEditResult)
    }

    private fun getAnalyticsPaneTypeName(isTwoPane: Boolean) =
        IsScreenInTwoPaneLayout(isTwoPane).deviceTypeToAnalyticsString

    fun onCustomerNoteEdited(newNote: String) {
        _orderDraft.value.let { order ->
            tracker.track(
                ORDER_NOTE_ADD,
                mapOf(
                    KEY_PARENT_ID to order.id,
                    KEY_STATUS to order.status,
                    KEY_TYPE to CUSTOMER,
                    KEY_FLOW to flow,
                    KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
                )
            )
        }
        _orderDraft.update { it.copy(customerNote = newNote) }
    }

    fun onIncreaseProductsQuantity(id: Long) {
        tracker.track(
            ORDER_PRODUCT_QUANTITY_CHANGE,
            mapOf(
                KEY_FLOW to flow,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
        _orderDraft.update { adjustProductQuantity(it, id, +1) }
    }

    fun onDecreaseProductsQuantity(id: Long) {
        _orderDraft.value.items
            .find { it.itemId == id }
            ?.let {
                if (it.quantity == 1F) {
                    tracker.track(
                        ORDER_PRODUCT_REMOVE,
                        mapOf(
                            KEY_FLOW to flow,
                            KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(
                                viewState.isTwoPaneLayout
                            )
                        )
                    )
                } else {
                    tracker.track(
                        ORDER_PRODUCT_QUANTITY_CHANGE,
                        mapOf(
                            KEY_FLOW to flow,
                            KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
                        )
                    )
                }
            }

        _orderDraft.update { adjustProductQuantity(it, id, -1) }
    }

    private fun onIncreaseProductsQuantity(product: OrderCreationProduct) {
        tracker.track(
            ORDER_PRODUCT_QUANTITY_CHANGE,
            mapOf(
                KEY_FLOW to flow,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
        _orderDraft.update { adjustProductQuantity(it, product, +1) }
    }

    private fun onDecreaseProductsQuantity(product: OrderCreationProduct) {
        if (product.item.quantity == 1F) {
            onRemoveProduct(product)
        } else {
            tracker.track(
                ORDER_PRODUCT_QUANTITY_CHANGE,
                mapOf(
                    KEY_FLOW to flow,
                    KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
                )
            )
            _orderDraft.update { adjustProductQuantity(it, product, -1) }
        }
    }

    fun onItemAmountChanged(product: OrderCreationProduct, amountChangeEvent: ProductAmountEvent) {
        when (amountChangeEvent) {
            ProductAmountEvent.Decrease -> onDecreaseProductsQuantity(product)
            ProductAmountEvent.Increase -> {
                if (product.item.quantity.toInt() < MAX_PRODUCT_QUANTITY) {
                    onIncreaseProductsQuantity(product)
                }
            }

            is ProductAmountEvent.Change -> {
                when (val newAmountInt = amountChangeEvent.newAmount.toIntOrNull()) {
                    null, 0 -> onRemoveProduct(product)
                    else -> {
                        tracker.track(
                            ORDER_PRODUCT_QUANTITY_CHANGE,
                            mapOf(
                                KEY_FLOW to flow,
                                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(
                                    viewState.isTwoPaneLayout
                                )
                            )
                        )
                        _orderDraft.update {
                            adjustProductQuantity(
                                it,
                                product,
                                newAmountInt - product.item.quantity.toInt()
                            )
                        }
                    }
                }
            }
        }
    }

    fun onOrderStatusChanged(status: Order.Status) {
        tracker.track(
            ORDER_STATUS_CHANGE,
            mapOf(
                KEY_ID to _orderDraft.value.id,
                KEY_FROM to _orderDraft.value.status.value,
                KEY_TO to status.value,
                KEY_FLOW to flow,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
            )
        )
        _orderDraft.update { it.copy(status = status) }
    }

    fun onRemoveProduct(item: OrderCreationProduct) = viewModelScope.launch {
        tracker.track(
            ORDER_PRODUCT_REMOVE,
            mapOf(
                KEY_FLOW to flow,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
            )
        )
        viewState = viewState.copy(isEditable = false)
        _orderDraft.update {
            it.removeItem(item)
        }
    }

    fun onProductExpanded(isExpanded: Boolean, product: OrderCreationProduct) {
        if (product.productInfo.isConfigurable && isExpanded) {
            tracker.track(
                AnalyticsEvent.ORDER_FORM_BUNDLE_PRODUCT_CONFIGURE_CTA_SHOWN,
                mapOf(
                    KEY_FLOW to flow,
                    KEY_SOURCE to VALUE_PRODUCT_CARD,
                    KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
                )
            )
        }
    }

    @Suppress("LongMethod", "ComplexMethod")
    fun onProductsSelected(
        selectedItems: Collection<SelectedItem>,
        source: ScanningSource? = null,
        addedVia: ProductAddedVia = ProductAddedVia.MANUALLY
    ) {
        viewState = viewState.copy(isUpdatingOrderDraft = true)

        val hasBundleConfiguration = selectedItems.any { item ->
            (item as? SelectedItem.ConfigurableProduct)
                ?.configuration?.configurationType == ConfigurationType.BUNDLE
        }
        source?.let {
            tracker.track(
                ORDER_PRODUCT_ADD,
                mapOf(
                    KEY_FLOW to flow,
                    KEY_PRODUCT_COUNT to selectedItems.size,
                    KEY_SCANNING_SOURCE to source.source,
                    KEY_PRODUCT_ADDED_VIA to addedVia.addedVia,
                    KEY_HAS_BUNDLE_CONFIGURATION to hasBundleConfiguration,
                    KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
                )
            )
        } ?: run {
            tracker.track(
                ORDER_PRODUCT_ADD,
                mapOf(
                    KEY_FLOW to flow,
                    KEY_PRODUCT_COUNT to selectedItems.size,
                    KEY_PRODUCT_ADDED_VIA to addedVia.addedVia,
                    KEY_HAS_BUNDLE_CONFIGURATION to hasBundleConfiguration,
                    KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
                )
            )
        }

        viewModelScope.launch {
            _orderDraft.value.items.apply {
                val productsToRemove = filter { item ->
                    item.parent == null &&
                        !item.isVariation &&
                        selectedItems.filterIsInstance<Product>().none { item.productId == it.id }
                }.mapNotNull { item ->
                    products.value?.find { product -> item.itemId == product.item.itemId }
                }
                productsToRemove.forEach { itemToRemove ->
                    _orderDraft.update { order -> order.removeItem(itemToRemove) }
                }

                val variationsToRemove = filter { item ->
                    item.isVariation && selectedItems.variationIds.none { item.variationId == it }
                }.mapNotNull { item ->
                    products.value?.find { product -> item.itemId == product.item.itemId }
                }

                variationsToRemove.forEach { itemToRemove ->
                    _orderDraft.update { order -> order.removeItem(itemToRemove) }
                }

                val itemsToAdd = selectedItems.filter { selectedItem ->
                    when (selectedItem) {
                        is SelectedItem.ProductVariation -> {
                            none { it.variationId == selectedItem.variationId }
                        }

                        is SelectedItem.ConfigurableProduct -> {
                            products.value?.none {
                                it.item.productId == selectedItem.id &&
                                    selectedItem.configuration == it.getConfiguration()
                            } ?: true
                        }

                        else -> {
                            none { it.parent == null && it.productId == selectedItem.id }
                        }
                    }
                }.map {
                    when (it) {
                        is SelectedItem.ProductVariation -> {
                            createOrderItem(it.productId, it.variationId)
                        }

                        is SelectedItem.ConfigurableProduct -> {
                            createOrderItem(
                                remoteProductId = it.productId,
                                productConfiguration = it.configuration
                            )
                        }

                        else -> {
                            createOrderItem(it.id)
                        }
                    }
                }

                viewState = viewState.copy(isUpdatingOrderDraft = false)

                _orderDraft.update { order -> order.updateItems(order.items + itemsToAdd) }
            }
        }
    }

    private fun updateCouponAndDiscountButtonsState(order: Order) {
        viewState = viewState.copy(
            isCouponButtonEnabled = order.hasProducts() && order.isEditable && order.doesNotContainManualDiscounts(),
            areDiscountButtonsEnabled = order.hasProducts() && order.isEditable && !order.containsCoupons()
        )
    }

    private fun Order.containsDiscounts(): Boolean = items.any { it.discount > BigDecimal.ZERO }
    private fun Order.containsCoupons(): Boolean = couponLines.isNotEmpty()
    private fun Order.doesNotContainManualDiscounts() = (!containsDiscounts() || containsCoupons())

    private fun updateAddShippingButtonVisibility(order: Order) {
        viewState = viewState.copy(isAddShippingButtonEnabled = order.hasProducts() && order.isEditable)
    }

    private fun updateAddGiftCardButtonVisibility(order: Order) {
        val hasGiftCard = order.giftCards.isNotEmpty() || _giftCardToApply.value.isNotEmpty()
        val shouldEnableAddGiftCardButton = order.hasProducts() &&
            order.isEditable &&
            !hasGiftCard

        viewState = viewState.copy(isAddGiftCardButtonEnabled = shouldEnableAddGiftCardButton)

        if (shouldEnableAddGiftCardButton) {
            giftCardWasEnabledAtLeastOnce.update { true }
        }
    }

    private fun Order.hasProducts() = items.any { it.quantity > 0 }

    private fun Order.hasCustomAmounts() = feesLines.isNotEmpty()

    fun onScanClicked() {
        trackBarcodeScanningTapped()
        triggerEvent(OpenBarcodeScanningFragment)
    }

    private fun trackBarcodeScanningTapped() {
        tracker.track(
            ORDER_CREATION_PRODUCT_BARCODE_SCANNING_TAPPED,
            mapOf(
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
    }

    fun onHardwareBarcodeScanned(status: CodeScannerStatus.Success) {
        if (viewState.isIdle && viewState.isEditable) {
            fetchProductBySKU(BarcodeOptions(sku = status.code, barcodeFormat = status.format))
        }
    }

    fun handleBarcodeScannedStatus(status: CodeScannerStatus) {
        when (status) {
            is CodeScannerStatus.Failure -> {
                barcodeScanningTracker.trackScanFailure(
                    source = ScanningSource.ORDER_CREATION,
                    type = status.type
                )
                sendAddingProductsViaScanningFailedEvent(
                    resourceProvider.getString(string.order_creation_barcode_scanning_scanning_failed)
                )
            }

            is CodeScannerStatus.Success -> {
                barcodeScanningTracker.trackSuccess(ScanningSource.ORDER_CREATION)
                fetchProductBySKU(
                    BarcodeOptions(
                        sku = status.code,
                        barcodeFormat = status.format
                    )
                )
            }

            CodeScannerStatus.NotFound -> {
                // do nothing
            }
        }
    }

    private fun fetchProductBySKU(
        barcodeOptions: BarcodeOptions,
        source: ScanningSource = ScanningSource.ORDER_CREATION,
    ) {
        val selectedItems = orderDraft.value?.items?.map { item ->
            if (item.isVariation) {
                SelectedItem.ProductVariation(item.productId, item.variationId)
            } else {
                Product(item.productId)
            }
        }.orEmpty()
        viewModelScope.launch {
            viewState = viewState.copy(isUpdatingOrderDraft = true)
            val result = fetchProductByIdentifier(barcodeOptions.sku, barcodeOptions.barcodeFormat)
            if (result.isSuccess) {
                val product = result.getOrNull()
                if (product != null) {
                    handleFetchProductBySKUSuccess(
                        product,
                        selectedItems,
                        source,
                        barcodeOptions
                    )
                } else {
                    handleFetchProductBySKUEmpty(barcodeOptions, source)
                }
            } else {
                handleFetchProductBySKUFailure(
                    source,
                    barcodeOptions,
                    "Product search via SKU API call failed"
                )
            }
            viewState = viewState.copy(isUpdatingOrderDraft = false)
        }
    }

    private suspend fun handleFetchProductBySKUSuccess(
        product: com.woocommerce.android.model.Product,
        selectedItems: List<SelectedItem>,
        source: ScanningSource,
        barcodeOptions: BarcodeOptions
    ) {
        viewState = viewState.copy(isUpdatingOrderDraft = false)
        addScannedProduct(product, selectedItems, source, barcodeOptions)
    }

    private fun handleFetchProductBySKUEmpty(
        barcodeOptions: BarcodeOptions,
        source: ScanningSource
    ) {
        handleFetchProductBySKUFailure(
            source,
            barcodeOptions,
            "Empty data response (no product found for the SKU)"
        )
    }

    private fun handleFetchProductBySKUFailure(
        source: ScanningSource,
        barcodeOptions: BarcodeOptions,
        message: String,
    ) {
        trackProductSearchViaSKUFailureEvent(
            source,
            barcodeOptions.barcodeFormat,
            message,
        )
        sendAddingProductsViaScanningFailedEvent(
            resourceProvider.getString(string.order_creation_barcode_scanning_unable_to_add_product, barcodeOptions.sku)
        )
    }

    @Suppress("LongMethod")
    private suspend fun addScannedProduct(
        product: ModelProduct,
        selectedItems: List<SelectedItem>,
        source: ScanningSource,
        barcodeOptions: BarcodeOptions
    ) {
        val barcodeFormat = barcodeOptions.barcodeFormat
        val restriction = productRestrictions.getRestriction(product) ?: when (product.parentId) {
            0L -> null
            else -> when (val parentResult = getUnsupportedParentRestriction(product)) {
                GetUnsupportedParentRestriction.Result.NotRestricted -> null
                is GetUnsupportedParentRestriction.Result.Restricted -> parentResult.restriction
                GetUnsupportedParentRestriction.Result.ParentUnavailable -> {
                    handleFetchProductBySKUFailure(source, barcodeOptions, "Parent of the scanned variation not loaded")
                    return
                }
            }
        }
        if (restriction != null) {
            handleRestrictedProduct(restriction, source, barcodeFormat)
        } else if (product.isVariable()) {
            handleVariableProduct(product, source, barcodeFormat, selectedItems)
        } else {
            when (val alreadySelectedItemId = getItemIdIfProductIsAlreadySelected(product)) {
                null -> onProductsSelected(
                    selectedItems = selectedItems + Product(productId = product.remoteId),
                    source = source,
                    addedVia = ProductAddedVia.SCANNING,
                )

                else -> onIncreaseProductsQuantity(alreadySelectedItemId)
            }
            trackProductSearchViaSKUSuccessEvent(source)
        }
    }

    private fun handleVariableProduct(
        product: com.woocommerce.android.model.Product,
        source: ScanningSource,
        barcodeFormat: BarcodeFormat,
        selectedItems: List<SelectedItem>
    ) {
        if (product.parentId == 0L) {
            sendAddingProductsViaScanningFailedEvent(
                message = resourceProvider.getString(
                    string.order_creation_barcode_scanning_unable_to_add_variable_product
                )
            )
            trackProductSearchViaSKUFailureEvent(
                source,
                barcodeFormat,
                "Instead of specific variations, user tried to add parent variable product."
            )
        } else {
            when (val alreadySelectedItemId = getItemIdIfVariableProductIsAlreadySelected(product)) {
                null -> onProductsSelected(
                    selectedItems = selectedItems +
                        SelectedItem.ProductVariation(
                            productId = product.parentId,
                            variationId = product.remoteId
                        ),
                    source = source,
                    addedVia = ProductAddedVia.SCANNING,
                )

                else -> onIncreaseProductsQuantity(alreadySelectedItemId)
            }
            trackProductSearchViaSKUSuccessEvent(source)
        }
    }

    private fun handleRestrictedProduct(
        restriction: ProductRestriction,
        source: ScanningSource,
        barcodeFormat: BarcodeFormat
    ) {
        sendAddingProductsViaScanningFailedEvent(
            message = resourceProvider.getString(restriction.scanningMessage)
        )
        trackProductSearchViaSKUFailureEvent(source, barcodeFormat, restriction.scanningTrackingReason)
    }

    private fun trackProductSearchViaSKUSuccessEvent(source: ScanningSource) {
        tracker.track(
            PRODUCT_SEARCH_VIA_SKU_SUCCESS,
            mapOf(
                KEY_SCANNING_SOURCE to source.source,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
    }

    private fun trackProductSearchViaSKUFailureEvent(
        source: ScanningSource,
        barcodeFormat: BarcodeFormat,
        message: String,
    ) {
        tracker.track(
            PRODUCT_SEARCH_VIA_SKU_FAILURE,
            mapOf(
                KEY_SCANNING_SOURCE to source.source,
                KEY_SCANNING_BARCODE_FORMAT to barcodeFormat.formatName,
                KEY_SCANNING_FAILURE_REASON to message,
            )
        )
    }

    private fun getItemIdIfVariableProductIsAlreadySelected(product: ModelProduct): Long? {
        return _orderDraft.value.items.firstOrNull { item ->
            item.variationId == product.remoteId
        }?.itemId
    }

    private fun getItemIdIfProductIsAlreadySelected(product: ModelProduct): Long? {
        return _orderDraft.value.items.firstOrNull { item ->
            item.productId == product.remoteId
        }?.itemId
    }

    private fun sendAddingProductsViaScanningFailedEvent(
        message: String
    ) {
        triggerEvent(
            OnAddingProductViaScanningFailed(message) {
                triggerEvent(OpenBarcodeScanningFragment)
            }
        )
    }

    private fun Order.removeItem(product: OrderCreationProduct) = adjustProductQuantity(
        this,
        product,
        -product.item.quantity.toInt()
    )

    /**
     * Sets the account of the picked customer and its addresses. The order keeps its own address where the customer
     * doesn't have one.
     */
    fun onCustomerSelected(customer: Order.Customer) {
        trackCustomerAdded()

        _orderDraft.update { order ->
            val separateShippingAddress = order.shippingAddress.takeIf {
                it != EMPTY && !it.isSameIgnoringEmail(order.billingAddress)
            }
            val billingAddress = customer.billingAddress.takeIf { it != EMPTY } ?: order.billingAddress
            order.copy(
                customer = customer.copy(
                    billingAddress = billingAddress,
                    shippingAddress = customer.shippingAddress.takeIf { it != EMPTY }
                        ?: separateShippingAddress
                        ?: billingAddress
                )
            )
        }
    }

    /**
     * Editing the addresses never changes the account, as an order can be sent to someone other than its customer.
     */
    fun onCustomerAddressesEdited(billingAddress: Address, shippingAddress: Address) {
        trackCustomerAdded()

        _orderDraft.update { order ->
            order.copy(
                customer = (order.customer ?: Order.Customer.EMPTY).copy(
                    billingAddress = billingAddress,
                    shippingAddress = shippingAddress.takeIf { it != EMPTY } ?: billingAddress
                )
            )
        }
    }

    private fun trackCustomerAdded() {
        val hasDifferentShippingDetails = _orderDraft.value.shippingAddress != _orderDraft.value.billingAddress
        tracker.track(
            ORDER_CUSTOMER_ADD,
            mapOf(
                KEY_FLOW to flow,
                KEY_HAS_DIFFERENT_SHIPPING_DETAILS to hasDifferentShippingDetails,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
    }

    fun onChangeCustomerAccountClicked() {
        triggerEvent(ChangeCustomer)
    }

    fun onRemoveCustomerAccountClicked() {
        _orderDraft.update { order ->
            order.copy(
                customer = Order.Customer(
                    customerId = REMOVED_CUSTOMER_ID,
                    billingAddress = order.billingAddress,
                    shippingAddress = order.shippingAddress
                )
            )
        }
    }

    fun onCustomerDeleted() {
        tracker.track(
            ORDER_CUSTOMER_DELETE,
            mapOf(KEY_FLOW to flow)
        )

        _orderDraft.update { order ->
            // An order that is already in the store needs an explicit ID to lose its account
            val customer = Order.Customer.EMPTY.copy(customerId = REMOVED_CUSTOMER_ID).takeIf { order.id != 0L }
            order.copy(customer = customer)
        }
    }

    private fun clearCustomerAddresses() {
        _orderDraft.update { order ->
            order.copy(
                customer = order.customer?.customerId?.let { Order.Customer.EMPTY.copy(customerId = it) }
            )
        }
    }

    fun onEditOrderStatusClicked(currentStatus: OrderStatus) {
        launch(dispatchers.io) {
            orderDetailRepository
                .getOrderStatusOptions().toTypedArray()
                .runWithContext(dispatchers.main) {
                    triggerEvent(
                        ViewOrderStatusSelector(
                            currentStatus = currentStatus.statusKey,
                            orderStatusList = it
                        )
                    )
                }
        }
    }

    fun onAddCustomerClicked() {
        triggerEvent(AddCustomer)
    }

    fun onEditCustomerClicked() {
        triggerEvent(EditCustomer)
    }

    fun onCustomerNoteClicked() {
        triggerEvent(EditCustomerNote)
    }

    fun onAddProductClicked() {
        val selectedItems = products.value?.map { product ->
            val configuration = product.getConfiguration()
            when {
                configuration != null -> {
                    SelectedItem.ConfigurableProduct(product.item.productId, configuration)
                }

                product.item.isVariation -> {
                    SelectedItem.ProductVariation(product.item.productId, product.item.variationId)
                }

                else -> {
                    Product(product.item.productId)
                }
            }
        }.orEmpty()
        launch {
            triggerEvent(
                SelectItems(
                    selectedItems,
                    args.mode,
                    args.orderCurrency?.takeIf { isCurrencyQueryParamSupported() }
                )
            )
        }
    }

    fun onRetryClicked() {
        retryOrderDraftUpdateTrigger.tryEmit(Unit)
    }

    fun onFeeButtonClicked() {
        val order = _orderDraft.value
        val currentFee = order.feesLines.firstOrNull()

        val currentFeeValue = currentFee?.total
        val currentFeeTotalValue = currentFee?.getTotalValue() ?: BigDecimal.ZERO

        val orderSubtotal = order.total - currentFeeTotalValue
        triggerEvent(EditFee(orderSubtotal, currentFeeValue))
    }

    fun onCouponButtonClicked() {
        if (_orderDraft.value.couponLines.isEmpty()) {
            triggerEvent(EditCoupon(mode))
        } else {
            triggerEvent(CouponList(mode, _orderDraft.value.couponLines))
        }
    }

    fun onAddCouponButtonClicked() {
        triggerEvent(OrderCreateEditNavigationTarget.AddCoupon)
    }

    private fun onEditGiftCardButtonClicked(currentGiftCard: String? = null) {
        triggerEvent(OrderCreateEditNavigationTarget.EditGiftCard(currentGiftCard.orEmpty()))
    }

    fun onAddGiftCardButtonClicked() {
        trackGiftCardCTAClicked()
        triggerEvent(OrderCreateEditNavigationTarget.AddGiftCard)
    }

    fun onGiftCardSelected(selectedGiftCard: String) {
        val giftCardWasRemoved = selectedGiftCard.isEmpty() && _giftCardToApply.value.isNotEmpty()
        trackGiftCardSet(giftCardWasRemoved)
        _giftCardToApply.update { selectedGiftCard }
    }

    /**
     * Once a sync completes, the applied gift card is reflected by the synced order's [Order.giftCards], so the pending
     * selection is cleared (it is only sent once). If the store did not redeem the card the merchant just entered — a
     * used or invalid card comes back with no applied gift cards — they are notified.
     */
    private fun reconcileGiftCardWithSyncedOrder(syncedOrder: Order) {
        val attemptedGiftCard = _giftCardToApply.value
        _giftCardToApply.update { "" }
        val appliedGiftCard = syncedOrder.giftCards.firstOrNull()?.code.orEmpty()
        if (attemptedGiftCard.isNotEmpty() && appliedGiftCard != attemptedGiftCard) {
            triggerEvent(ShowSnackbar(string.order_creation_gift_card_not_applied))
        }
    }

    fun onAddOrEditShippingClicked(itemId: Long? = null) {
        tracker.track(AnalyticsEvent.ORDER_ADD_SHIPPING_TAPPED)
        val shippingLine = itemId?.let { id -> currentDraft.shippingLines.firstOrNull { it.itemId == id } }
        triggerEvent(EditShipping(shippingLine, getCurrencySymbol()))
    }

    fun onCreateOrderClicked(order: Order, isTablet: Boolean = false) {
        when (mode) {
            is Mode.Creation -> {
                trackCreateOrderButtonClick(isTablet)
                createOrder(order) { createdOrder, _ ->
                    triggerEvent(ShowSnackbar(string.order_creation_success_snackbar))
                    triggerEvent(
                        ShowCreatedOrder(createdOrder.id, startPaymentFlow = false, isTablet = isTablet)
                    )
                }
            }

            is Mode.Edit -> {
                triggerEvent(Exit)
            }
        }
    }

    private fun shouldDisplayShippingLinesFeedback(): Boolean {
        val settings =
            feedbackRepository.getFeatureFeedbackSetting(FeatureFeedbackSettings.Feature.ORDER_SHIPPING_LINES)
        return settings.feedbackState == FeatureFeedbackSettings.FeedbackState.UNANSWERED ||
            settings.isFeedbackMoreThanDaysAgo(DAYS_BEFORE_SHOWING_SHIPPING_FEEDBACK)
    }

    fun onSendShippingFeedback() {
        launch {
            feedbackRepository.saveFeatureFeedback(
                FeatureFeedbackSettings.Feature.ORDER_SHIPPING_LINES,
                FeatureFeedbackSettings.FeedbackState.GIVEN
            )
            viewState = viewState.copy(showShippingFeedback = false)
            triggerEvent(ShippingLinesFeedback)
        }
    }
    fun onCloseShippingFeedback() {
        launch {
            feedbackRepository.saveFeatureFeedback(
                FeatureFeedbackSettings.Feature.ORDER_SHIPPING_LINES,
                FeatureFeedbackSettings.FeedbackState.DISMISSED
            )
            viewState = viewState.copy(showShippingFeedback = false)
        }
    }

    private fun onExpandCollapseTotalsClicked() {
        val newTotalsExpandedState = !viewState.isTotalsExpanded
        if (viewState.showShippingFeedback) {
            onCloseShippingFeedback()
        }
        viewState = viewState.copy(isTotalsExpanded = newTotalsExpandedState)
        tracker.track(
            AnalyticsEvent.ORDER_FORM_TOTALS_PANEL_TOGGLED,
            mapOf(
                KEY_FLOW to flow,
                KEY_EXPANDED to newTotalsExpandedState,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
            )
        )
    }

    private fun onTotalsSectionHeightChanged(newHeight: Int) {
        triggerEvent(OnTotalsSectionHeightChanged(newHeight))
    }

    private fun onTotalsSectionPrimaryButtonClicked() {
        when (mode) {
            is Mode.Creation -> {
                launch {
                    tracker.track(
                        AnalyticsEvent.PAYMENTS_FLOW_ORDER_COLLECT_PAYMENT_TAPPED,
                        buildPropsForOrderCreation()
                            .toMutableMap().apply {
                                put(KEY_FLOW, flow)
                                put(
                                    KEY_HORIZONTAL_SIZE_CLASS,
                                    getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
                                )
                            }
                    )
                }
                createOrder(currentDraft) { order, receivedAt ->
                    triggerEvent(ShowCreatedOrder(order.id, startPaymentFlow = true, orderReceivedAt = receivedAt))
                }
            }

            is Mode.Edit -> {
                triggerEvent(Exit)
            }
        }
    }

    fun onItemsSelectionChanged(selectedItems: List<SelectedItem>) {
        viewState =
            viewState.copy(isRecalculateNeeded = _orderDraft.value.selectedItems() != selectedItems)
        _pendingSelectedItems.value = selectedItems
    }

    private fun onTotalsSectionRecalculateButtonClicked() {
        triggerEvent(OnSelectedProductsSyncRequested)
        viewState = viewState.copy(isRecalculateNeeded = false)
    }

    private fun trackOrderCreationSuccess() {
        tracker.track(
            ORDER_CREATION_SUCCESS,
            mutableMapOf<String, Any>().also { mutableMap ->
                OrderDurationRecorder.millisecondsSinceOrderAddNew().getOrNull()?.let { timeElapsed ->
                    mutableMap[AnalyticsTracker.KEY_TIME_ELAPSED_SINCE_ADD_NEW_ORDER_IN_MILLIS] =
                        timeElapsed.toString()
                }
                mutableMap[KEY_COUPONS_COUNT] = orderDraft.value?.couponLines?.size ?: 0
                mutableMap[KEY_USE_GIFT_CARD] = orderDraft.value?.selectedGiftCard.isNotNullOrEmpty()
                mutableMap[KEY_SHIPPING_LINES_COUNT] = orderDraft.value?.shippingLines?.size ?: 0
            }
        )
    }

    private fun createOrder(order: Order, onSuccess: (order: Order, receivedAt: Long) -> Unit) {
        launch {
            viewState = viewState.copy(isProgressDialogShown = true)
            val giftCardToApply = _giftCardToApply.value
            orderCreateEditRepository.createOrUpdateOrder(
                order,
                source = OrderCreationSource.STORE_MANAGEMENT,
                giftCardToApply
            ).fold(
                onSuccess = {
                    val receivedAt = orderFetchChecker.elapsedRealtime()
                    trackOrderCreationSuccess()
                    wooPosSurveysNotificationScheduler.schedulePotentialUserSurveyNotification()
                    onSuccess(it, receivedAt)
                },
                onFailure = {
                    trackOrderCreationFailure(it)
                    viewState = viewState.copy(isProgressDialogShown = false)
                    triggerEvent(ShowSnackbar(string.order_creation_failure_snackbar))
                }
            )
        }
    }

    fun onBackButtonClicked() {
        when (mode) {
            is Mode.Creation -> {
                if (_orderDraft.value.isEmpty()) {
                    triggerEvent(Exit)
                } else {
                    triggerEvent(
                        ShowDialog.buildDiscardDialogEvent(
                            positiveBtnAction = { _, _ ->
                                val draft = _orderDraft.value
                                if (draft.id != 0L) {
                                    launch { orderCreateEditRepository.deleteDraftOrder(draft) }
                                }
                                triggerEvent(Exit)
                            }
                        )
                    )
                }
            }

            is Mode.Edit -> {
                triggerEvent(Exit)
            }
        }
    }

    /**
     * Monitor order changes, and update the remote draft to update price totals
     */
    @Suppress("LongMethod")
    private fun monitorOrderChanges() {
        viewModelScope.launch {
            var ignoreIfOrderJustUpdatedFromRemote = false
            val changes =
                if (mode is Mode.Edit) {
                    // Gift cards are only redeemed against a real order status, so sync them in edit mode only.
                    combine(_orderDraft, _giftCardToApply) { order, giftCardToApply ->
                        order.copy(selectedGiftCard = giftCardToApply)
                    }.drop(1)
                } else {
                    // When we are in the order creation flow, we need to keep the order status as auto-draft.
                    // In this way, when the draft of the created order needs to synchronize the price modifiers,
                    // the application does not send notifications or synchronize its status on other devices.
                    _orderDraft.map { order -> order.copy(status = orderCreationStatus) }
                }
                    .map {
                        sanitizeUnsyncedOrderItemsData(it)
                    }
                    .filter {
                        // We don't need to sync changes with the remote when the order we just received is from remote.
                        !ignoreIfOrderJustUpdatedFromRemote
                    }
            syncStrategy.syncOrderChanges(changes, retryOrderDraftUpdateTrigger)
                .collect { updateStatus ->
                    when (updateStatus) {
                        OrderUpdateStatus.PendingDebounce ->
                            viewState = viewState.copy(willUpdateOrderDraft = true, showOrderUpdateSnackbar = false)

                        OrderUpdateStatus.Ongoing ->
                            viewState = viewState.copy(
                                willUpdateOrderDraft = false,
                                isUpdatingOrderDraft = true,
                                showOrderUpdateSnackbar = false
                            )

                        is OrderUpdateStatus.Failed -> {
                            when {
                                updateStatus.isInvalidCouponFailure() -> {
                                    _orderDraft.update { currentDraft -> currentDraft.copy(couponLines = emptyList()) }
                                    triggerEvent(OnCouponRejectedByBackend)
                                }

                                updateStatus.isInvalidProductFailure() && mode is Mode.Creation ->
                                    removeDeletedNewItems()

                                else -> showOrderUpdateFailure()
                            }
                            trackOrderSyncFailed(updateStatus.throwable)
                        }

                        is OrderUpdateStatus.Succeeded -> {
                            viewState = viewState.copy(
                                isUpdatingOrderDraft = false,
                                showOrderUpdateSnackbar = false,
                                isEditable = isOrderEditable(updateStatus.order)
                            )
                            try {
                                ignoreIfOrderJustUpdatedFromRemote = true
                                _orderDraft.updateAndGet { currentDraft ->
                                    if (mode is Mode.Creation) {
                                        // Once the order is synced, revert the auto-draft status and keep
                                        // the user's selected one
                                        updateStatus.order.copy(status = currentDraft.status)
                                    } else {
                                        updateStatus.order
                                    }
                                }.also {
                                    if (mode is Mode.Edit) {
                                        reconcileGiftCardWithSyncedOrder(it)
                                    }
                                    updateCouponAndDiscountButtonsState(it)
                                    updateAddShippingButtonVisibility(it)
                                    updateAddGiftCardButtonVisibility(it)
                                }
                            } finally {
                                ignoreIfOrderJustUpdatedFromRemote = false
                            }
                        }
                    }
                }
        }
    }

    private fun monitorPluginAvailabilityChanges() {
        launch {
            pluginsInformation
                .onEach {
                    viewState = viewState.copy(
                        shouldDisplayAddGiftCardButton = it[WOO_GIFT_CARDS.pluginName]?.isOperational ?: false
                    )
                }.launchIn(viewModelScope)

            giftCardWasEnabledAtLeastOnce
                .filter { it && isGiftCardExtensionEnabled }
                .onEach { trackGiftCardCTAAvailable() }
                .launchIn(viewModelScope)

            pluginsInformation.update {
                orderCreateEditRepository.fetchOrderSupportedPlugins()
            }
        }
    }

    private fun sanitizeUnsyncedOrderItemsData(it: Order) = it.copy(
        items = it.items.map { item ->
            if (!item.isSynced()) {
                item.copy(
                    itemId = 0L,
                    subtotal = EMPTY_BIG_DECIMAL,
                    total = EMPTY_BIG_DECIMAL,
                )
            } else {
                item
            }
        }
    )

    private fun OrderUpdateStatus.Failed.isInvalidCouponFailure() =
        (this.throwable as? WooException)?.error?.type == WooErrorType.INVALID_COUPON

    private fun OrderUpdateStatus.Failed.isInvalidProductFailure() =
        (this.throwable as? WooException)?.error?.type == WooErrorType.INVALID_PRODUCT_ID

    private fun showOrderUpdateFailure() {
        viewState = viewState.copy(
            isUpdatingOrderDraft = false,
            showOrderUpdateSnackbar = true,
            isRecalculateNeeded = viewState.isTwoPaneLayout
        )
    }

    // The store rejects a new item whose product was deleted without saying which one,
    // and the user can't remove items that aren't synced yet, so find and remove them here.
    private suspend fun removeDeletedNewItems() {
        val deletedIds = getDeletedOrderItems(_orderDraft.value.items.filterNot { it.isSynced() })
            .map { it.uniqueId }
            .toSet()
        fun Order.Item.isDeletedNewItem() = !isSynced() && uniqueId in deletedIds

        val removedItems = _orderDraft.value.items.filter { it.isDeletedNewItem() }
        if (removedItems.isEmpty()) {
            showOrderUpdateFailure()
            return
        }

        viewState = viewState.copy(isUpdatingOrderDraft = false, isEditable = isOrderEditable(_orderDraft.value))
        _orderDraft.update { draft -> draft.updateItems(draft.items.filterNot { it.isDeletedNewItem() }) }
        _pendingSelectedItems.value = _orderDraft.value.selectedItems()
        val names = removedItems.joinToString { item ->
            item.attributesDescription.takeIf { it.isNotEmpty() }?.let { "${item.name} ($it)" } ?: item.name
        }
        triggerEvent(
            OnDeletedProductsRemoved(
                resourceProvider.getPluralString(
                    R.plurals.order_sync_deleted_products_removed,
                    removedItems.size,
                    names
                )
            )
        )
    }

    private fun isOrderEditable(order: Order) =
        (order.isEditable || mode is Mode.Creation) && !isEditingBlockedByCurrency

    private fun trackOrderCreationFailure(it: Throwable) {
        tracker.track(
            ORDER_CREATION_FAILED,
            mapOf(
                KEY_ERROR_CONTEXT to this::class.java.simpleName,
                KEY_ERROR_TYPE to (it as? WooException)?.error?.type?.name,
                KEY_ERROR_DESC to it.message,
                KEY_USE_GIFT_CARD to orderDraft.value?.selectedGiftCard.isNotNullOrEmpty(),
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
            )
        )
    }

    private fun trackCreateOrderButtonClick(isTablet: Boolean = false) {
        launch {
            tracker.track(
                ORDER_CREATE_BUTTON_TAPPED,
                buildPropsForOrderCreation(isTablet)
            )
        }
    }

    private fun trackOrderSyncFailed(throwable: Throwable) {
        tracker.track(
            stat = AnalyticsEvent.ORDER_SYNC_FAILED,
            properties = mapOf(
                KEY_FLOW to flow,
                KEY_USE_GIFT_CARD to orderDraft.value?.selectedGiftCard.isNotNullOrEmpty()
            ),
            errorContext = this::class.java.simpleName,
            errorType = (throwable as? WooException)?.error?.type?.name,
            errorDescription = (throwable as? WooException)?.error?.message
        )
    }

    fun onUpdatedShipping(shippingUpdateResult: ShippingUpdateResult) {
        _orderDraft.update { draft ->
            val shipping = when {
                shippingUpdateResult.id != null -> draft.shippingLines.map { shippingLine ->
                    if (shippingLine.itemId == shippingUpdateResult.id) {
                        shippingLine.copy(
                            methodId = shippingUpdateResult.getMethodIdOrDefault(),
                            total = shippingUpdateResult.amount,
                            methodTitle = shippingUpdateResult.name,
                            instanceId = shippingUpdateResult.instanceId
                        )
                    } else {
                        shippingLine
                    }
                }

                draft.shippingLines.isNotEmpty() -> draft.shippingLines.toMutableList().also {
                    it.add(shippingUpdateResult.toNewShippingLine())
                }

                else -> listOf(shippingUpdateResult.toNewShippingLine())
            }

            tracker.track(
                ORDER_SHIPPING_METHOD_ADD,
                buildMap {
                    put(KEY_FLOW, flow)
                    putIfNotNull(KEY_SHIPPING_METHOD to shippingUpdateResult.methodId)
                    put(KEY_SHIPPING_LINES_COUNT, shipping.size)
                }
            )

            draft.copy(shippingLines = shipping)
        }
        shouldDisplayShippingFeedback()
    }

    private fun ShippingUpdateResult.toNewShippingLine() = ShippingLine(
        methodId = getMethodIdOrDefault(),
        total = amount,
        methodTitle = name
    ).copy(instanceId = instanceId)

    fun onRemoveShipping(itemId: Long) {
        tracker.track(
            ORDER_SHIPPING_METHOD_REMOVE,
            mapOf(
                KEY_FLOW to flow,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
        _orderDraft.update { draft ->
            draft.copy(
                shippingLines = draft.shippingLines.map { shippingLine ->
                    if (itemId == shippingLine.itemId) {
                        // Setting methodId to null will remove the shipping line in core
                        shippingLine.copy(methodId = null)
                    } else {
                        shippingLine
                    }
                }
            )
        }
        shouldDisplayShippingFeedback()
    }

    fun onFeeEdited(feeValue: BigDecimal) {
        tracker.track(
            ORDER_FEE_ADD,
            mapOf(KEY_FLOW to flow)
        )

        _orderDraft.update { draft ->
            val fees: List<Order.FeeLine> = draft.feesLines.mapIndexed { index, feeLine ->
                if (index == 0) {
                    feeLine.copy(total = feeValue)
                } else {
                    feeLine
                }
            }.ifEmpty {
                listOf(
                    Order.FeeLine.EMPTY.copy(
                        name = ORDER_CUSTOM_FEE_NAME,
                        total = feeValue
                    )
                )
            }

            draft.copy(feesLines = fees)
        }
    }

    fun onCustomAmountUpsert(customAmountUIModel: CustomAmountUIModel) {
        viewState = viewState.copy(isEditable = false)
        _orderDraft.update { draft ->
            val existingFeeLine = draft.feesLines.find { it.id == customAmountUIModel.id }

            val feesList = if (existingFeeLine != null) {
                // If the FeeLine with the given ID exists, we update its values.
                tracker.track(
                    ORDER_FEE_UPDATE,
                    mapOf(
                        KEY_FLOW to flow,
                        KEY_CUSTOM_AMOUNT_TAX_STATUS to when (customAmountUIModel.taxStatus.isTaxable) {
                            true -> VALUE_CUSTOM_AMOUNT_TAX_STATUS_TAXABLE
                            false -> VALUE_CUSTOM_AMOUNT_TAX_STATUS_NONE
                        },
                        KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
                    )
                )
                updateCustomAmount(draft, customAmountUIModel)
            } else {
                // If no FeeLine with the given ID exists, we add a new one.
                tracker.track(
                    ORDER_FEE_ADD,
                    mapOf(
                        KEY_FLOW to flow,
                        KEY_CUSTOM_AMOUNT_TAX_STATUS to when (customAmountUIModel.taxStatus.isTaxable) {
                            true -> VALUE_CUSTOM_AMOUNT_TAX_STATUS_TAXABLE
                            false -> VALUE_CUSTOM_AMOUNT_TAX_STATUS_NONE
                        },
                        KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout),
                    )
                )
                addCustomAmount(draft, customAmountUIModel)
            }
            draft.copy(feesLines = feesList)
        }
        viewState = viewState.copy(isEditable = true)
        tracker.track(
            ADD_CUSTOM_AMOUNT_DONE_TAPPED,
            mapOf(KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout))
        )
        trackIfNameAdded(customAmountUIModel)
        trackIfPercentageBasedCustomAmount(customAmountUIModel)
    }

    private fun trackIfPercentageBasedCustomAmount(customAmountUIModel: CustomAmountUIModel) {
        when (customAmountUIModel.type) {
            CustomAmountType.PERCENTAGE_CUSTOM_AMOUNT -> {
                tracker.track(ADD_CUSTOM_AMOUNT_PERCENTAGE_ADDED)
            }

            CustomAmountType.FIXED_CUSTOM_AMOUNT -> {
                // no -op
            }
        }
    }

    private fun trackIfNameAdded(customAmountUIModel: CustomAmountUIModel) {
        if (customAmountUIModel.name.isNotEmpty() && customAmountUIModel.name != CUSTOM_AMOUNT) {
            tracker.track(ADD_CUSTOM_AMOUNT_NAME_ADDED)
        }
    }

    private fun addCustomAmount(
        draft: Order,
        customAmountUIModel: CustomAmountUIModel
    ) = draft.feesLines.toMutableList().apply {
        add(
            Order.FeeLine.EMPTY.copy(
                name = customAmountUIModel.name.ifEmpty { CUSTOM_AMOUNT },
                total = customAmountUIModel.amount,
                taxStatus = when (customAmountUIModel.taxStatus.isTaxable) {
                    true -> Order.FeeLine.FeeLineTaxStatus.TAXABLE
                    false -> Order.FeeLine.FeeLineTaxStatus.NONE
                }
            )
        )
    }

    private fun updateCustomAmount(
        draft: Order,
        customAmountUIModel: CustomAmountUIModel
    ) = draft.feesLines.map { feeLine ->
        if (feeLine.id == customAmountUIModel.id) {
            feeLine.copy(
                name = customAmountUIModel.name.ifEmpty { CUSTOM_AMOUNT },
                total = customAmountUIModel.amount,
                taxStatus = when (customAmountUIModel.taxStatus.isTaxable) {
                    true -> Order.FeeLine.FeeLineTaxStatus.TAXABLE
                    false -> Order.FeeLine.FeeLineTaxStatus.NONE
                }
            )
        } else {
            feeLine
        }
    }

    fun onCustomAmountRemoved(customAmountUIModel: CustomAmountUIModel) {
        viewState = viewState.copy(isEditable = false)
        _orderDraft.update { draft ->
            val feesList = draft.feesLines.map {
                if (customAmountUIModel.id == it.id) {
                    it.copy(name = null)
                } else {
                    it
                }
            }
            draft.copy(feesLines = feesList)
        }
        viewState = viewState.copy(isEditable = true)
        tracker.track(
            ORDER_CREATION_REMOVE_CUSTOM_AMOUNT_TAPPED,
            mapOf(KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout))
        )
    }

    fun onFeeRemoved() {
        tracker.track(
            ORDER_FEE_REMOVE,
            mapOf(
                KEY_FLOW to flow,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
        _orderDraft.update { draft ->
            draft.copy(
                feesLines = draft.feesLines.mapIndexed { index, feeLine ->
                    if (index == 0) {
                        feeLine.copy(name = null)
                    } else {
                        feeLine
                    }
                }
            )
        }
    }

    fun addCoupon(couponCode: String) {
        if (_orderDraft.value.couponLines.any { it.code == couponCode }) return
        _orderDraft.update { draft ->
            val couponLines = draft.couponLines
            draft.copy(couponLines = couponLines + Order.CouponLine(code = couponCode))
        }.also {
            trackCouponAdded()
        }
    }

    fun removeCoupon(couponCode: String) {
        trackCouponRemoved()
        _orderDraft.update { draft ->
            val updatedCouponLines = draft.couponLines.filter { it.code != couponCode }
            draft.copy(couponLines = updatedCouponLines)
        }
    }

    private fun trackCouponAdded() {
        tracker.track(ORDER_COUPON_ADD, mapOf(KEY_FLOW to flow))
    }

    private fun trackCouponRemoved() {
        tracker.track(ORDER_COUPON_REMOVE, mapOf(KEY_FLOW to flow))
    }

    fun onProductDiscountEditResult(modifiedProduct: OrderCreationProduct) {
        _orderDraft.value = _orderDraft.value.updateItem(modifiedProduct.item)
    }

    fun onTaxHelpButtonClicked() = launch {
        val state = getTaxRatesInfoDialogState(_orderDraft.value.taxLines)
        triggerEvent(OrderCreateEditNavigationTarget.TaxRatesInfoDialog(state))
        tracker.track(AnalyticsEvent.ORDER_TAXES_HELP_BUTTON_TAPPED)
    }

    fun onSetTaxRateClicked() = launch {
        val state = viewState.autoTaxRateSetting
        if (state.isActive) {
            triggerEvent(AutoTaxRateSettingDetails(state))
            tracker.track(AnalyticsEvent.TAX_RATE_AUTO_TAX_BOTTOM_SHEET_DISPLAYED)
        } else {
            triggerEvent(TaxRateSelector(getTaxRatesInfoDialogState(_orderDraft.value.taxLines)))
        }
        tracker.track(
            AnalyticsEvent.ORDER_CREATION_SET_NEW_TAX_RATE_TAPPED,
            mapOf(KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout))
        )
    }

    fun onTaxRateSelected(taxRate: TaxRate) = launch(Dispatchers.IO) {
        val taxBasedOnSetting = orderCreateEditRepository.getTaxBasedOnSetting()
        val baseAddress: Address = when (taxBasedOnSetting) {
            BillingAddress -> _orderDraft.value.billingAddress
            ShippingAddress -> _orderDraft.value.shippingAddress
            else -> EMPTY
        }
        val updatedAddress: Address = with(getAddressFromTaxRate) {
            baseAddress(taxRate)
        }
        withContext(Main) {
            _orderDraft.update { order ->
                when (taxBasedOnSetting) {
                    BillingAddress -> order.copy(
                        customer = order.customer?.copy(billingAddress = updatedAddress) ?: Order.Customer(
                            billingAddress = updatedAddress,
                            shippingAddress = EMPTY
                        )
                    )

                    ShippingAddress -> order.copy(
                        customer = order.customer?.copy(shippingAddress = updatedAddress) ?: Order.Customer(
                            billingAddress = EMPTY,
                            shippingAddress = updatedAddress
                        )
                    )

                    else -> order
                }
            }
            updateAutoTaxRateSettingState()
            updateTaxRateSelectorButtonState()
        }
    }

    fun onSetNewTaxRateClicked() = launch {
        triggerEvent(TaxRateSelector(getTaxRatesInfoDialogState(_orderDraft.value.taxLines)))
        tracker.track(
            AnalyticsEvent.TAX_RATE_AUTO_TAX_RATE_SET_NEW_RATE_FOR_ORDER_TAPPED,
            mapOf(
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
    }

    fun onStopUsingTaxRateClicked() = launch {
        prefs.disableAutoTaxRate()
        updateAutoTaxRateSettingState()
        updateTaxRateSelectorButtonState()
        clearCustomerAddresses()
        tracker.track(
            AnalyticsEvent.TAX_RATE_AUTO_TAX_RATE_CLEAR_ADDRESS_TAPPED,
            mapOf(
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
    }

    fun onDiscountButtonClicked(product: OrderCreationProduct) {
        triggerEvent(OrderCreateEditNavigationTarget.EditDiscount(product, _orderDraft.value.currency))
        val analyticsEvent = if (product.item.discount > BigDecimal.ZERO) {
            AnalyticsEvent.ORDER_PRODUCT_DISCOUNT_EDIT_BUTTON_TAPPED
        } else {
            AnalyticsEvent.ORDER_PRODUCT_DISCOUNT_ADD_BUTTON_TAPPED
        }
        tracker.track(
            analyticsEvent,
            mapOf(KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout))
        )
    }

    fun onEditConfiguration(product: OrderCreationProduct) {
        product.getConfiguration()?.let {
            if (product.productInfo.productType == ProductType.BUNDLE) {
                tracker.track(
                    AnalyticsEvent.ORDER_FORM_BUNDLE_PRODUCT_CONFIGURE_CTA_TAPPED,
                    mapOf(
                        KEY_FLOW to flow,
                        KEY_SOURCE to VALUE_PRODUCT_CARD
                    )
                )
            }
            triggerEvent(
                OrderCreateEditNavigationTarget.EditOrderCreationProductConfiguration(
                    productId = product.item.productId,
                    itemId = product.item.itemId,
                    configuration = it
                )
            )
        }
    }

    fun onConfigurationChanged(itemId: Long, productConfiguration: ProductConfiguration) {
        val product = products.value?.find { product -> product.item.itemId == itemId } ?: return
        _orderDraft.update { order ->
            val recreatedItem = product.item.copy(
                itemId = 0L,
                configuration = productConfiguration
            )
            val orderWithOutOldConfiguration = order.removeItem(product)
            orderWithOutOldConfiguration.copy(items = orderWithOutOldConfiguration.items + recreatedItem)
        }
    }

    fun onScreenScrolledVertically(scrollY: Int, oldScrollY: Int) {
        if (scrollY > oldScrollY && viewState.isTotalsExpanded) {
            viewState = viewState.copy(isTotalsExpanded = false)
        }
    }

    private fun orderContainsProductsOrCustomAmounts() =
        orderDraft.value?.hasProducts() == true || orderDraft.value?.hasCustomAmounts() == true

    fun getCurrencySymbol() = currencySymbolFinder.findCurrencySymbol(currentDraft.currency)

    private suspend fun buildPropsForOrderCreation(isTablet: Boolean = false): Map<String, Any> {
        val ids = products.value?.map { orderProduct -> orderProduct.item.productId }
        val productTypes = if (!ids.isNullOrEmpty()) orderDetailRepository.getUniqueProductTypes(ids) else null
        val productCount = products.value?.count() ?: 0
        return buildMap {
            put(KEY_HORIZONTAL_SIZE_CLASS, IsScreenInTwoPaneLayout(isTablet).deviceTypeToAnalyticsString)
            put(KEY_STATUS, _orderDraft.value.status)
            putIfNotNull(PRODUCT_TYPES to productTypes)
            put(KEY_PRODUCT_COUNT, productCount)
            put(KEY_HAS_CUSTOMER_DETAILS, _orderDraft.value.billingAddress.hasInfo())
            put(KEY_HAS_FEES, _orderDraft.value.feesLines.isNotEmpty())
            put(KEY_HAS_SHIPPING_METHOD, _orderDraft.value.shippingLines.isNotEmpty())
            if (_orderDraft.value.feesLines.isNotEmpty()) {
                put(KEY_CUSTOM_AMOUNTS_COUNT, _orderDraft.value.feesLines.size)
            }
        }
    }

    private fun trackGiftCardCTAAvailable() {
        tracker.track(
            AnalyticsEvent.ORDER_FORM_ADD_GIFT_CARD_CTA_SHOWN,
            mapOf(KEY_FLOW to flow)
        )
    }

    private fun trackGiftCardCTAClicked() {
        tracker.track(
            AnalyticsEvent.ORDER_FORM_ADD_GIFT_CARD_CTA_TAPPED,
            mapOf(KEY_FLOW to flow)
        )
    }

    private fun trackGiftCardSet(giftCardWasRemoved: Boolean) {
        tracker.track(
            AnalyticsEvent.ORDER_FORM_GIFT_CARD_SET,
            mapOf(
                KEY_FLOW to flow,
                KEY_IS_GIFT_CARD_REMOVED to giftCardWasRemoved,
                KEY_HORIZONTAL_SIZE_CLASS to getAnalyticsPaneTypeName(viewState.isTwoPaneLayout)
            )
        )
    }

    fun onCustomAmountTapped(customAmountUIModel: CustomAmountUIModel = CustomAmountUIModel.EMPTY) {
        val orderTotal = _orderDraft.value.total.toString()
        val currencyCode = _orderDraft.value.currency.let { CurrencyCode(it) }
        val isEditingExistingCustomAmount = customAmountUIModel != CustomAmountUIModel.EMPTY

        when {
            !isEditingExistingCustomAmount && orderContainsProductsOrCustomAmounts() -> {
                triggerEvent(ShowCustomAmountBottomSheet)
            }

            else -> {
                triggerEvent(
                    ShowCustomAmountDialog(
                        customAmountUIModel.copy(
                            type = CustomAmountType.FIXED_CUSTOM_AMOUNT,
                            currencyCode = currencyCode
                        ),
                        orderTotal = orderTotal
                    )
                )
            }
        }
    }

    fun onCustomAmountTypeSelected(type: CustomAmountType) {
        val selected = selectedCustomAmount.value ?: CustomAmountUIModel.EMPTY
        val currencyCode = _orderDraft.value.currency.let { CurrencyCode(it) }
        val orderTotal = _orderDraft.value.total.toString()

        triggerEvent(
            ShowCustomAmountDialog(
                customAmountUIModel = selected.copy(type = type, currencyCode = currencyCode),
                orderTotal = orderTotal
            )
        )
    }

    @Parcelize
    data class CurrencyMismatch(
        val orderCurrency: String,
        val storeCurrency: String
    ) : Parcelable

    @Parcelize
    data class ViewState(
        val isProgressDialogShown: Boolean = false,
        val willUpdateOrderDraft: Boolean = false,
        val isUpdatingOrderDraft: Boolean = false,
        val showOrderUpdateSnackbar: Boolean = false,
        val isCouponButtonEnabled: Boolean = false,
        val areDiscountButtonsEnabled: Boolean = false,
        val isAddShippingButtonEnabled: Boolean = false,
        val isAddGiftCardButtonEnabled: Boolean = false,
        val shouldDisplayAddGiftCardButton: Boolean = false,
        val isEditable: Boolean = true,
        val isTotalsExpanded: Boolean = false,
        val taxBasedOnSettingLabel: String = "",
        val autoTaxRateSetting: AutoTaxRateSettingState = AutoTaxRateSettingState(),
        val taxRateSelectorButtonState: TaxRateSelectorButtonState = TaxRateSelectorButtonState(),
        val productsSectionState: ProductsSectionState = ProductsSectionState(),
        val customAmountSectionState: CustomAmountSectionState = CustomAmountSectionState(),
        val isTwoPaneLayout: Boolean = false,
        val isRecalculateNeeded: Boolean = false,
        val showShippingFeedback: Boolean = false,
        val currencyMismatch: CurrencyMismatch? = null,
    ) : Parcelable {
        @IgnoredOnParcel
        val canCreateOrder: Boolean =
            !willUpdateOrderDraft && !isUpdatingOrderDraft && !showOrderUpdateSnackbar

        @IgnoredOnParcel
        val isCreateOrderButtonEnabled = when (isTwoPaneLayout) {
            false -> canCreateOrder
            else -> canCreateOrder && !isRecalculateNeeded
        }

        @IgnoredOnParcel
        val isIdle: Boolean = !isUpdatingOrderDraft && !willUpdateOrderDraft
    }

    @Parcelize
    data class ProductsSectionState(
        val isEmpty: Boolean = true,
    ) : Parcelable

    @Parcelize
    data class CustomAmountSectionState(
        val isEmpty: Boolean = true,
    ) : Parcelable

    @Parcelize
    data class AutoTaxRateSettingState(
        val isActive: Boolean = false,
        val taxRateTitle: String = "",
        val taxRateValue: String = "",
    ) : Parcelable

    @Parcelize
    data class TaxRateSelectorButtonState(
        val isShown: Boolean = false,
        val label: String = "",
    ) : Parcelable

    sealed class Mode : Parcelable {
        @Parcelize
        object Creation : Mode()

        @Parcelize
        data class Edit(val orderId: Long) : Mode()
    }
}

data class OnAddingProductViaScanningFailed(
    val message: String,
    val retry: View.OnClickListener,
) : Event()

object OpenBarcodeScanningFragment : Event()

data class VMKilledWhenScanningInProgress(
    @StringRes val message: Int
) : Event()

object OnCouponRejectedByBackend : Event() {
    @StringRes
    val message: Int = string.order_sync_coupon_removed
}

data class OnDeletedProductsRemoved(val message: String) : Event()

data class OnTotalsSectionHeightChanged(
    val newHeight: Int
) : Event()

data class ShowCustomAmountDialog(
    val customAmountUIModel: CustomAmountUIModel,
    val orderTotal: String
) : Event()

object ShowCustomAmountBottomSheet : Event()

object OnSelectedProductsSyncRequested : Event()

object ShippingLinesFeedback : Event()

@Parcelize
data class CustomAmountUIModel(
    val id: Long,
    val amount: BigDecimal,
    val name: String,
    val isLocked: Boolean = false
) : Parcelable

enum class ScanningSource(val source: String) {
    ORDER_CREATION("order_creation"),
    ORDER_LIST("order_list"),
    PRODUCT_LIST("product_list"),
    BARCODE_SCANNER("barcode_scanner"),
    SCAN_TO_UPDATE_INVENTORY("scan_to_update_inventory")
}

enum class ProductAddedVia(val addedVia: String) {
    MANUALLY("manually"),
    SCANNING("scanning")
}

data class BarcodeOptions(
    val sku: String,
    val barcodeFormat: BarcodeFormat,
    val shouldHandleCheckDigitOnFailure: Boolean = true
)

private fun ModelProduct.isVariable() =
    productType == ProductType.VARIABLE ||
        productType == ProductType.VARIABLE_SUBSCRIPTION ||
        productType == ProductType.VARIATION

fun Order.Item.isSynced() = this.itemId != Order.Item.EMPTY.itemId
