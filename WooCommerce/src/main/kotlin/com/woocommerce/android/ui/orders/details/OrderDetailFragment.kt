package com.woocommerce.android.ui.orders.details

import android.graphics.Color
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.hilt.navigation.fragment.hiltNavGraphViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.transition.TransitionManager
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.transition.MaterialContainerTransform
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_DETAIL_PRODUCT_TAPPED
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_ORDER_ID
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_START_PAYMENT_FLOW
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.databinding.FragmentOrderDetailBinding
import com.woocommerce.android.extensions.WindowSizeClass
import com.woocommerce.android.extensions.handleDialogNotice
import com.woocommerce.android.extensions.handleDialogResult
import com.woocommerce.android.extensions.handleNotice
import com.woocommerce.android.extensions.handleResult
import com.woocommerce.android.extensions.hide
import com.woocommerce.android.extensions.isTwoPanesShouldBeUsed
import com.woocommerce.android.extensions.navigateBackWithResult
import com.woocommerce.android.extensions.navigateSafely
import com.woocommerce.android.extensions.show
import com.woocommerce.android.extensions.takeIfNotEqualTo
import com.woocommerce.android.extensions.whenNotNullNorEmpty
import com.woocommerce.android.extensions.windowWidthSizeClass
import com.woocommerce.android.model.GiftCardSummary
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Order.OrderStatus
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.OrderShipmentTracking
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.base.UIMessageResolver
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.main.AppBarStatus
import com.woocommerce.android.ui.main.BottomNavigationPosition
import com.woocommerce.android.ui.main.MainNavigationRouter
import com.woocommerce.android.ui.orders.CustomAmountCard
import com.woocommerce.android.ui.orders.Header
import com.woocommerce.android.ui.orders.OrderNavigationTarget
import com.woocommerce.android.ui.orders.OrderNavigator
import com.woocommerce.android.ui.orders.OrderProductActionListener
import com.woocommerce.android.ui.orders.OrderStatusUpdateSource
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel.CommunicationEvent.OrdersEmptyNotified
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel.CommunicationEvent.OrdersLoaded
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel.CommunicationEvent.OrdersLoadingNotified
import com.woocommerce.android.ui.orders.creation.shipping.ShippingLineDetails
import com.woocommerce.android.ui.orders.details.adapter.OrderDetailShippingLabelsAdapter.OnShippingLabelClickListener
import com.woocommerce.android.ui.orders.details.editing.OrderEditingViewModel
import com.woocommerce.android.ui.orders.details.views.OrderDetailAdditionalCheckoutInfoView
import com.woocommerce.android.ui.orders.details.views.OrderDetailAttributionInfoView
import com.woocommerce.android.ui.orders.details.views.OrderDetailWooShippingShipmentListView
import com.woocommerce.android.ui.orders.fulfill.OrderFulfillViewModel
import com.woocommerce.android.ui.orders.list.OrderListFragment
import com.woocommerce.android.ui.orders.notes.AddOrderNoteFragment
import com.woocommerce.android.ui.orders.shippinglabels.PrintShippingLabelFragment
import com.woocommerce.android.ui.orders.shippinglabels.ShippingLabelRefundFragment
import com.woocommerce.android.ui.orders.tracking.AddOrderShipmentTrackingFragment
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShipmentUIModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.ui.orders.wooshippinglabels.refund.WooShippingLabelRefundFragment
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentDialogFragment
import com.woocommerce.android.ui.payments.refunds.RefundSummaryFragment
import com.woocommerce.android.ui.products.ProductImageLoader
import com.woocommerce.android.ui.shipping.InstallWCShippingViewModel
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUndoSnackbar
import com.woocommerce.android.widgets.SkeletonView
import com.woocommerce.android.widgets.WCEmptyView
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.model.OrderAttributionInfo
import org.wordpress.android.util.DisplayUtils
import javax.inject.Inject
import com.woocommerce.android.ui.compose.designsystem.R as DesignSystemR

@Suppress("LargeClass")
@AndroidEntryPoint
class OrderDetailFragment :
    BaseFragment(R.layout.fragment_order_detail),
    OrderProductActionListener {
    companion object {
        val TAG: String = OrderDetailFragment::class.java.simpleName
        private const val MARGINS_FOR_TABLET: Float = 0.1F
    }

    private val viewModel: OrderDetailViewModel by viewModels()
    private val orderEditingViewModel by hiltNavGraphViewModels<OrderEditingViewModel>(R.id.nav_graph_orders)
    private val communicationViewModel: OrdersCommunicationViewModel by activityViewModels()

    @Inject
    lateinit var navigator: OrderNavigator

    @Inject
    lateinit var currencyFormatter: CurrencyFormatter

    @Inject
    lateinit var uiMessageResolver: UIMessageResolver

    @Inject
    lateinit var productImageLoaderFactory: ProductImageLoader.Factory

    @Inject
    lateinit var dateUtils: DateUtils

    @Inject
    lateinit var cardReaderManager: CardReaderManager

    private var _binding: FragmentOrderDetailBinding? = null
    private val binding get() = _binding!!

    private val skeletonView = SkeletonView()
    private var undoSnackbar: Snackbar? = null

    private val navArgs: OrderDetailFragmentArgs by navArgs()

    private var screenTitle = ""
        set(value) {
            field = value
            updateActivityTitle()
        }

    override val activityAppBarStatus: AppBarStatus
        get() = AppBarStatus.Hidden

    override fun onResume() {
        super.onResume()
        AnalyticsTracker.trackViewShown(this)
    }

    override fun onStop() {
        undoSnackbar?.dismiss()
        if (!requireActivity().isChangingConfigurations) viewModel.onScreenStopped()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transitionDuration = resources.getInteger(R.integer.default_fragment_transition).toLong()
        val backgroundColor = ContextCompat.getColor(requireContext(), R.color.default_window_background)
        sharedElementEnterTransition = MaterialContainerTransform().apply {
            drawingViewId = R.id.snack_root
            duration = transitionDuration
            scrimColor = Color.TRANSPARENT
            startContainerColor = backgroundColor
            endContainerColor = backgroundColor
        }
    }

    override fun getFragmentTitle() = screenTitle

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val isScreenLargerThanCompact = requireContext().isTwoPanesShouldBeUsed
        if (isScreenLargerThanCompact) {
            // Postpone the transition until the view is ready. We need to do this on tablets to avoid a flicker
            // when navigating to order detail/list. For instance - While collecting payment during order creation
            // we navigate from order creation to order detail screen. If we don't postpone the transition, we would
            // see a flicker of empty order detail screen before the order detail is loaded.
            postponeEnterTransition()
        }
        super.onViewCreated(view, savedInstanceState)

        /**
         * In tablet split view, when the app window is initially narrow,
         * the order detail occupies the full screen as a single pane.
         * Below code takes care of transition handling:
         * if the app window is then expanded in the split view,
         * the layout should adapt from the single-pane full-screen mode to a two-pane layout,
         * ensuring a seamless user experience across varying app window sizes.
         *
         * This code identifies scenarios where the device is a tablet and the order detail currently
         * occupies the entire window (typical in a transition from single-pane to two-pane layout).
         * It then navigates up to the order list screen, which is responsible for managing the two-pane
         * layout effectively.
         *
         * The code also determines if the Order Detail screen is invoked following order creation
         * during the payment collection process. If this is the case, it navigates to the
         * Select Payment screen on both phone and tablet devices.
         */
        if (!navArgs.ignoreTwoPaneLayoutLogic) {
            if (isOrderListFragmentNotVisible() && isScreenLargerThanCompact && !navArgs.startPaymentFlow) {
                navigateBackWithResult(KEY_ORDER_ID, navArgs.orderId)
                return
            } else if (isOrderListFragmentNotVisible() && isScreenLargerThanCompact && navArgs.startPaymentFlow) {
                navigateBackWithResult(KEY_START_PAYMENT_FLOW, navArgs.orderId to navArgs.orderReceivedAt)
                return
            }
        }

        if (navArgs.startPaymentFlow) {
            communicationViewModel.notifyOrdersLoaded()
        }

        _binding = FragmentOrderDetailBinding.bind(view)
        if (isScreenLargerThanCompact) {
            view.post { startPostponedEnterTransition() }
        }

        setMarginsIfTablet()
        setupToolbar()

        setupObservers(viewModel)
        setupOrderEditingObservers(orderEditingViewModel)
        setupResultHandlers(viewModel)
        setupOrdersCommunicationObservers(communicationViewModel)

        binding.orderDetailOrderStatus.initView {
            viewModel.onEditOrderStatusSelected()
        }
        binding.orderRefreshLayout.apply {
            scrollUpChild = binding.scrollView
            setOnRefreshListener { viewModel.onRefreshRequested() }
        }
        binding.customFieldsCard.customFieldsButton.setOnClickListener {
            viewModel.onCustomFieldsButtonClicked()
        }
        binding.orderDetailsAICard.aiThankYouNoteButton.setOnClickListener {
            viewModel.onAIThankYouNoteButtonClicked()
        }
        binding.orderDetailTrash.setOnClickListener {
            viewModel.onTrashOrderClicked()
        }

        binding.orderDetailCustomerInfo.viewCustomerOrdersListener = { order -> onViewCustomerOrdersClicked(order) }

        ViewCompat.setTransitionName(
            binding.scrollView,
            getString(R.string.order_card_detail_transition_name)
        )
    }

    private fun isOrderListFragmentNotVisible() = parentFragment?.parentFragment !is OrderListFragment

    private fun setMarginsIfTablet() {
        val windowWidth = DisplayUtils.getWindowPixelWidth(requireContext())
        val layoutParams = binding.orderDetailContainer.layoutParams as FrameLayout.LayoutParams
        when (requireContext().isTwoPanesShouldBeUsed) {
            true -> {
                val marginHorizontal = getMarginHorizontal(windowWidth)
                layoutParams.setMargins(
                    marginHorizontal,
                    layoutParams.topMargin,
                    marginHorizontal,
                    layoutParams.bottomMargin
                )
            }

            false -> return
        }
        binding.orderDetailContainer.layoutParams = layoutParams
    }

    private fun getMarginHorizontal(windowWidth: Int): Int = when (requireContext().windowWidthSizeClass) {
        WindowSizeClass.Medium -> resources.getDimension(R.dimen.major_100).toInt()
        WindowSizeClass.ExpandedAndBigger -> (windowWidth * MARGINS_FOR_TABLET).toInt()
        WindowSizeClass.Compact -> 0
    }

    private fun setupToolbar() {
        binding.toolbar.title = screenTitle
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            onMenuItemSelected(menuItem)
        }
        // Set up the toolbar menu
        binding.toolbar.inflateMenu(R.menu.menu_order_detail)
        setupToolbarMenu(binding.toolbar.menu)
    }

    private fun setupToolbarMenu(menu: Menu) {
        onPrepareMenu(menu)
        if (requireContext().isTwoPanesShouldBeUsed && !navArgs.ignoreTwoPaneLayoutLogic) {
            binding.toolbar.navigationIcon = null
        } else {
            binding.toolbar.navigationIcon = AppCompatResources.getDrawable(
                requireActivity(),
                DesignSystemR.drawable.woo_ds_ic_regular_arrow_left_24dp
            )
            binding.toolbar.setNavigationOnClickListener {
                if (!findNavController().popBackStack(R.id.orders, false)) {
                    // in case the back stack is empty, indicating that the OrderDetailsFragment is shown in details pane
                    // of the OrderListFragment, we need to propagate back press to the parent fragment manually.
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        val menuEditOrder = menu.findItem(R.id.menu_edit_order)
        menuEditOrder.isVisible = true
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    fun onPrepareMenu(menu: Menu) {
        menu.findItem(R.id.menu_edit_order)?.let {
            it.isEnabled = viewModel.hasOrder()
        }

        menu.findItem(R.id.menu_arrow_up)?.let {
            it.isVisible = viewModel.orderNavigationIsEnabled()

            if (it.isVisible) {
                it.isEnabled = viewModel.previousOrderNavigationIsEnabled()
            }
        }

        menu.findItem(R.id.menu_arrow_down)?.let {
            it.isVisible = viewModel.orderNavigationIsEnabled()

            if (it.isVisible) {
                it.isEnabled = viewModel.nextOrderNavigationIsEnabled()
            }
        }
    }

    private fun onMenuItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.menu_edit_order -> {
                viewModel.onEditClicked()
                true
            }

            R.id.menu_arrow_up -> {
                viewModel.onPreviousOrderClicked()
                true
            }

            R.id.menu_arrow_down -> {
                viewModel.onNextOrderClicked()
                true
            }

            else -> {
                false
            }
        }
    }

    override fun openOrderProductDetail(remoteProductId: Long) {
        AnalyticsTracker.track(ORDER_DETAIL_PRODUCT_TAPPED)
        (activity as? MainNavigationRouter)?.showProductDetail(remoteProductId)
    }

    override fun openOrderProductVariationDetail(remoteProductId: Long, remoteVariationId: Long) {
        AnalyticsTracker.track(ORDER_DETAIL_PRODUCT_TAPPED)
        (activity as? MainNavigationRouter)?.showProductVariationDetail(remoteProductId, remoteVariationId)
    }

    private fun setupOrdersCommunicationObservers(ordersCommunicationViewModel: OrdersCommunicationViewModel) {
        ordersCommunicationViewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is OrdersEmptyNotified -> {
                    viewModel.showEmptyView()
                }

                is OrdersLoadingNotified -> {
                    viewModel.showLoadingView()
                }

                is OrdersLoaded -> {
                    viewModel.onOrdersLoaded()
                }

                else -> event.isHandled = false
            }
        }
    }

    private fun setupObservers(viewModel: OrderDetailViewModel) {
        viewModel.viewStateData.observe(viewLifecycleOwner) { old, new ->
            new.orderInfo?.takeIfNotEqualTo(old?.orderInfo) {
                showOrderDetail(it.order!!, it.isVirtualOrder, it.receiptButtonStatus)
                if (requireContext().isTwoPanesShouldBeUsed) {
                    orderEditingViewModel.setOrderId(it.order.id)
                }
                onPrepareMenu(binding.toolbar.menu)
            }
            new.orderStatus?.takeIfNotEqualTo(old?.orderStatus) { showOrderStatus(it) }
            new.isMarkOrderCompleteButtonVisible?.takeIfNotEqualTo(old?.isMarkOrderCompleteButtonVisible) {
                showMarkOrderCompleteButton(it)
            }
            new.isCreateShippingLabelButtonVisible?.takeIfNotEqualTo(old?.isCreateShippingLabelButtonVisible) {
                showShippingLabelButton(it)
            }
            new.isProductListMenuVisible?.takeIfNotEqualTo(old?.isProductListMenuVisible) {
                showProductListMenuButton(it)
            }
            new.isProductListVisible?.takeIfNotEqualTo(old?.isProductListVisible) {
                binding.orderDetailProductList.isVisible = it
            }
            new.toolbarTitle.takeIfNotEqualTo(old?.toolbarTitle) {
                screenTitle = it
                binding.toolbar.title = it
            }
            new.isOrderDetailSkeletonShown?.takeIfNotEqualTo(old?.isOrderDetailSkeletonShown) { showSkeleton(it) }
            new.isShipmentTrackingAvailable?.takeIfNotEqualTo(old?.isShipmentTrackingAvailable) {
                showAddShipmentTracking(it)
            }
            new.isRefreshing?.takeIfNotEqualTo(old?.isRefreshing) {
                binding.orderRefreshLayout.isRefreshing = it
            }
            new.wcShippingBannerVisible?.takeIfNotEqualTo(old?.wcShippingBannerVisible) {
                showInstallWcShippingBanner(it, new.isWcShippingBannerEnabled)
            }
            new.isAIThankYouNoteButtonShown.takeIfNotEqualTo(old?.isAIThankYouNoteButtonShown) {
                binding.orderDetailsAICard.isVisible = it
            }
            new.isOrderDetailEmpty.takeIfNotEqualTo(old?.isOrderDetailEmpty) { showEmptyView(it) }
        }

        viewModel.orderNotes.observe(viewLifecycleOwner) {
            showOrderNotes(it)
        }
        viewModel.orderRefunds.observe(viewLifecycleOwner) {
            lifecycleScope.launch {
                showOrderRefunds(it, viewModel.awaitOrder())
            }
        }
        viewModel.productList.observe(viewLifecycleOwner) {
            lifecycleScope.launch {
                showOrderProducts(it, viewModel.awaitOrder().currency)
            }
        }
        showCustomAmounts(viewModel.feeLineList)
        viewModel.shipmentTrackings.observe(viewLifecycleOwner) {
            showShipmentTrackings(it)
        }
        viewModel.wooShippingShipments.observe(viewLifecycleOwner) {
            updateWooShippingShipments(it)
        }
        viewModel.shippingLabels.observe(viewLifecycleOwner) {
            lifecycleScope.launch {
                showShippingLabels(it, viewModel.awaitOrder().currency)
            }
        }
        viewModel.subscriptions.observe(viewLifecycleOwner) {
            showSubscriptions(it)
        }
        showShippingLines(viewModel.shippingLineList)

        setupOrderAttributionInfoCard(viewModel.orderAttributionInfo)
        setupAdditionalCheckoutInfoCard(viewModel.additionalCheckoutFields)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.additionalCheckoutFields.collect {
                    binding.orderDetailCustomerInfo.updateAdditionalCheckoutFields(
                        billing = it?.billing.orEmpty(),
                        shipping = it?.shipping.orEmpty()
                    )
                }
            }
        }

        viewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is ShowSnackbar -> {
                    if (event.args.isNotEmpty()) {
                        uiMessageResolver.getSnack(event.message, *event.args).show()
                    } else {
                        uiMessageResolver.showSnack(event.message)
                    }
                }

                is ShowUndoSnackbar -> {
                    displayUndoSnackbar(event.message, event.undoAction, event.dismissAction)
                }

                is OrderNavigationTarget -> navigator.navigate(this, event)
                is InstallWCShippingViewModel.InstallWcShipping -> navigateToInstallWcShippingFlow()
                is OrderDetailViewModel.TrashOrder -> {
                    if (findNavController().previousBackStackEntry != null) {
                        findNavController().popBackStack()
                    }

                    communicationViewModel.trashOrder(event.orderId)
                }

                is MultiLiveEvent.Event.ShowDialog -> event.showDialog()
                else -> event.isHandled = false
            }
        }
        viewModel.start()
    }

    private fun showShippingLines(shippingLineList: LiveData<List<ShippingLineDetails>>) {
        binding.orderDetailShippingLines.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val orderCurrency = remember { mutableStateOf<String>("") }
                LaunchedEffect(Unit) {
                    orderCurrency.value = viewModel.awaitOrder().currency
                }

                shippingLineList.observeAsState().value?.let { shippingLines ->
                    LegacyWooThemeWithBackground {
                        ShippingLineSection(
                            shippingLineDetails = shippingLines,
                            formatCurrency = { amount ->
                                currencyFormatter.formatCurrency(
                                    amount,
                                    currencyCode = orderCurrency.value
                                )
                            },
                            modifier = Modifier.padding(bottom = 1.dp)
                        )
                    }
                }
            }
        }
    }

    private fun showSubscriptions(subscriptions: List<Subscription>) {
        binding.orderDetailSubscriptionList.run {
            updateSubscriptionList(
                subscriptions = subscriptions,
                currencyFormatter = currencyFormatter
            )

            // Animate visibility only when necessary
            if (subscriptions.isEmpty() && visibility == View.GONE) return

            TransitionManager.endTransitions(binding.orderDetailContainer)
            TransitionManager.beginDelayedTransition(binding.orderDetailContainer)
            visibility = if (subscriptions.isNotEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun showGiftCards(giftCardSummaries: List<GiftCardSummary>, currencyCode: String) {
        binding.orderDetailGiftCardList.run {
            updateGiftCardList(
                giftCards = giftCardSummaries,
                currencyFormatter = currencyFormatter,
                currencyCode = currencyCode
            )

            // Animate visibility only when necessary
            if (giftCardSummaries.isEmpty() && visibility == View.GONE) return@run

            TransitionManager.endTransitions(binding.orderDetailContainer)
            TransitionManager.beginDelayedTransition(binding.orderDetailContainer)

            visibility = if (giftCardSummaries.isNotEmpty()) View.VISIBLE else View.GONE
        }
        binding.orderDetailPaymentInfo.updateGiftCardSection(
            giftCardSummaries = giftCardSummaries,
            formatCurrencyForDisplay = currencyFormatter.buildBigDecimalFormatter(currencyCode)
        )
    }

    private fun setupOrderAttributionInfoCard(orderAttributionInfo: LiveData<OrderAttributionInfo>) {
        binding.orderDetailOrderAttributionInfo.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                orderAttributionInfo.observeAsState().value?.let {
                    LegacyWooThemeWithBackground {
                        OrderDetailAttributionInfoView(attributionInfo = it)
                    }
                }
            }
        }
    }

    private fun setupAdditionalCheckoutInfoCard(additionalCheckoutFields: StateFlow<AdditionalCheckoutFields?>) {
        binding.orderDetailAdditionalCheckoutInfo.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                additionalCheckoutFields.collectAsState().value?.let {
                    LegacyWooThemeWithBackground {
                        OrderDetailAdditionalCheckoutInfoView(fields = it.other)
                    }
                }
            }
        }
    }

    private fun navigateToInstallWcShippingFlow() {
        findNavController().navigateSafely(
            OrderDetailFragmentDirections.actionOrderDetailFragmentToInstallWcShippingFlow()
        )
    }

    private fun showInstallWcShippingBanner(isVisible: Boolean, isWcShippingBannerEnabled: Boolean) {
        val banner = binding.orderDetailInstallWcShippingBanner
        banner.isVisible = isVisible && isWcShippingBannerEnabled
        banner.setClickListeners(
            onInstallWcShipping = { viewModel.onGetWcShippingClicked() },
            onDismiss = { viewModel.onWcShippingBannerDismissed() }
        )
    }

    private fun setupOrderEditingObservers(orderEditingViewModel: OrderEditingViewModel) {
        orderEditingViewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is OrderEditingViewModel.OrderEdited -> viewModel.onOrderEdited()
                is OrderEditingViewModel.OrderEditFailed -> viewModel.onOrderEditFailed(event.message)
            }
        }
    }

    private fun setupResultHandlers(viewModel: OrderDetailViewModel) {
        handleDialogResult<OrderStatusUpdateSource>(
            key = OrderStatusSelectorDialog.KEY_ORDER_STATUS_RESULT,
            entryId = R.id.orderDetailFragment
        ) { updateSource ->
            viewModel.onOrderStatusChanged(updateSource)
        }
        handleResult<OrderNote>(AddOrderNoteFragment.KEY_ADD_NOTE_RESULT) {
            viewModel.onNewOrderNoteAdded(it)
        }
        handleResult<Long>(WooShippingLabelRefundFragment.KEY_REFUND_SHIPPING_LABEL_RESULT) {
            viewModel.onShippingLabelRefunded()
        }
        handleResult<Boolean>(ShippingLabelRefundFragment.KEY_REFUND_SHIPPING_LABEL_RESULT) {
            viewModel.onShippingLabelRefunded()
        }
        handleResult<OrderShipmentTracking>(AddOrderShipmentTrackingFragment.KEY_ADD_SHIPMENT_TRACKING_RESULT) {
            viewModel.onNewShipmentTrackingAdded(it)
        }
        handleResult<OrderStatusUpdateSource>(OrderFulfillViewModel.KEY_ORDER_FULFILL_RESULT) { updateSource ->
            viewModel.onOrderStatusChanged(updateSource)
        }
        handleResult<Boolean>(OrderFulfillViewModel.KEY_REFRESH_SHIPMENT_TRACKING_RESULT) {
            viewModel.refreshShipmentTracking()
        }
        handleDialogNotice(
            key = CardReaderPaymentDialogFragment.KEY_CARD_PAYMENT_RESULT,
            entryId = R.id.orderDetailFragment
        ) {
            viewModel.onCardReaderPaymentCompleted()
        }
        handleNotice(RefundSummaryFragment.REFUND_ORDER_NOTICE_KEY) {
            viewModel.onOrderItemRefunded()
        }
        handleNotice(PrintShippingLabelFragment.KEY_LABEL_PURCHASED) {
            viewModel.onShippingLabelsPurchased()
        }
    }

    private fun showOrderDetail(
        order: Order,
        isVirtualOrder: Boolean,
        receiptButtonStatus: OrderDetailViewState.ReceiptButtonStatus
    ) {
        binding.orderDetailOrderStatus.updateOrder(order)
        binding.orderDetailCustomerInfo.updateCustomerInfo(
            order = order,
            isVirtualOrder = isVirtualOrder,
            isReadOnly = false,
            viewOrdersButtonVissible = shouldShowViewCustomerOrdersButton()
        )
        binding.orderDetailPaymentInfo.updatePaymentInfo(
            order = order,
            receiptButtonStatus = receiptButtonStatus,
            formatCurrencyForDisplay = currencyFormatter.buildBigDecimalFormatter(order.currency),
            onIssueRefundClickListener = { viewModel.onIssueOrderRefundClicked() },
            onSeeReceiptClickListener = {
                viewModel.onSeeReceiptClicked()
            },
            onCollectPaymentClickListener = {
                viewModel.onCollectPaymentClicked(requireContext().isTwoPanesShouldBeUsed)
            },
            onPrintingInstructionsClickListener = {
                viewModel.onPrintingInstructionsClicked()
            }
        )
        showGiftCards(order.giftCards, order.currency)
    }

    private fun shouldShowViewCustomerOrdersButton(): Boolean {
        val orderListInBackstack =
            findNavController().previousBackStackEntry?.destination?.id == BottomNavigationPosition.ORDERS.id
        val isInDetailPane =
            requireContext().isTwoPanesShouldBeUsed && (parentFragment?.id == R.id.detailPaneContainer)
        return orderListInBackstack || isInDetailPane
    }

    private fun showOrderStatus(orderStatus: OrderStatus) {
        binding.orderDetailOrderStatus.updateStatus(orderStatus)
    }

    private fun showMarkOrderCompleteButton(isVisible: Boolean) {
        binding.orderDetailProductList.showMarkOrderCompleteButton(
            isVisible,
            viewModel::onMarkOrderCompleteButtonTapped
        )
    }

    private fun showShippingLabelButton(isVisible: Boolean) {
        binding.orderDetailProductList.showCreateShippingLabelButton(
            isVisible,
            viewModel::onCreateShippingLabelButtonTapped,
            viewModel::onShippingLabelNoticeTapped
        )
    }

    private fun showProductListMenuButton(isVisible: Boolean) {
        binding.orderDetailProductList.showProductListMenuButton(isVisible)
    }

    private fun showSkeleton(show: Boolean) {
        when (show) {
            true -> skeletonView.show(binding.orderDetailContainer, R.layout.skeleton_order_detail, delayed = true)
            false -> skeletonView.hide()
        }
    }

    private fun showOrderNotes(orderNotes: List<OrderNote>) {
        binding.orderDetailNoteList.updateOrderNotesView(orderNotes) {
            viewModel.onAddOrderNoteClicked()
        }
    }

    private fun showOrderRefunds(state: OrderDetailViewState.RefundsState, order: Order) {
        val formatCurrency = currencyFormatter.buildBigDecimalFormatter(order.currency)

        // display the refunds count in the refunds section
        binding.orderDetailRefundsInfo.updateRefunds(state, formatCurrency) {
            viewModel.onViewRefundedProductsClicked()
        }

        // display refunds list in the payment info section, if available
        state.refunds.whenNotNullNorEmpty {
            binding.orderDetailPaymentInfo.showRefunds(order, it, formatCurrency)
        }.otherwise {
            binding.orderDetailPaymentInfo.showRefundTotal(
                show = order.isRefundAvailable,
                refundTotal = order.refundTotal,
                formatCurrencyForDisplay = formatCurrency
            )
        }
    }

    private fun showOrderProducts(products: List<OrderProduct>, currency: String) {
        products.whenNotNullNorEmpty {
            with(binding.orderDetailProductList) {
                updateProductItemsList(
                    orderProductItems = products,
                    productImageLoaderFactory = productImageLoaderFactory,
                    formatCurrencyForDisplay = currencyFormatter.buildBigDecimalFormatter(currency),
                    productClickListener = this@OrderDetailFragment,
                    onProductMenuItemClicked = viewModel::onCreateShippingLabelButtonTapped,
                    onViewAddonsClick = viewModel::onViewOrderedAddonButtonTapped
                )
            }
        }.otherwise { binding.orderDetailProductList.hide() }
    }

    private fun showCustomAmounts(feeLine: LiveData<List<Order.FeeLine>>) {
        binding.orderDetailCustomAmount.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val feeLineState = feeLine.observeAsState(emptyList())
                val currency = produceState<String?>(initialValue = null) {
                    value = viewModel.awaitOrder().currency
                }.value
                if (feeLineState.value.isEmpty().not()) {
                    LegacyWooThemeWithBackground {
                        Column(
                            modifier = Modifier.padding(bottom = 1.dp)
                        ) {
                            Header(text = stringResource(id = R.string.order_detail_custom_amounts_header))
                            feeLineState.value.forEachIndexed { index, feeLine ->
                                CustomAmountCard(
                                    CustomAmountUI(
                                        name = feeLine.name ?: "",
                                        amount = currency?.let {
                                            CurrencyFormattedAmount(
                                                currencyFormatter.formatCurrency(
                                                    feeLine.total,
                                                    currencyCode = currency
                                                )
                                            )
                                        } ?: run {
                                            CurrencyFormattedAmount(
                                                currencyFormatter.formatCurrency(feeLine.total)
                                            )
                                        },
                                        shouldShowDivider = index < feeLineState.value.size - 1,
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showAddShipmentTracking(show: Boolean) {
        with(binding.orderDetailShipmentList) {
            isVisible = show
            showAddTrackingButton(show) { viewModel.onAddShipmentTrackingClicked() }
        }
    }

    private fun showShipmentTrackings(
        shipmentTrackings: List<OrderShipmentTracking>
    ) {
        binding.orderDetailShipmentList.updateShipmentTrackingList(
            shipmentTrackings = shipmentTrackings,
            dateUtils = dateUtils,
            onDeleteShipmentTrackingClicked = {
                viewModel.onDeleteShipmentTrackingClicked(it)
            }
        )
    }

    private fun updateWooShippingShipments(
        shipments: List<ShipmentUIModel>
    ) {
        with(binding.orderDetailWooShippingShipmentList) {
            isVisible = shipments.isNotEmpty()
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                LegacyWooThemeWithBackground {
                    OrderDetailWooShippingShipmentListView(
                        shipments = shipments,
                        onCreateShippingLabelClicked = viewModel::onCreateShippingLabelButtonTapped,
                        onViewShippingLabelClicked = viewModel::onViewShippingLabelClicked,
                        onRequestRefundClicked = viewModel::onRefundShippingLabelClick
                    )
                }
            }
        }
    }

    private fun showShippingLabels(
        shippingLabels: List<ShippingLabelModel>,
        currency: String
    ) {
        shippingLabels.whenNotNullNorEmpty {
            with(binding.orderDetailShippingLabelList) {
                show()
                updateShippingLabels(
                    shippingLabels = shippingLabels,
                    productImageLoaderFactory = productImageLoaderFactory,
                    formatCurrencyForDisplay = currencyFormatter.buildBigDecimalFormatter(currency),
                    productClickListener = this@OrderDetailFragment,
                    shippingLabelClickListener = object : OnShippingLabelClickListener {
                        override fun onRefundRequested(shippingLabel: ShippingLabelModel) {
                            viewModel.onRefundShippingLabelClick(shippingLabel.labelId)
                        }

                        override fun onPrintShippingLabelClicked(shippingLabel: ShippingLabelModel) {
                            viewModel.onPrintShippingLabelClicked(shippingLabel.labelId)
                        }

                        override fun onPrintCustomsFormClicked(shippingLabel: ShippingLabelModel) {
                            viewModel.onPrintCustomsFormClicked(shippingLabel)
                        }

                        override fun onViewShippingLabelClicked(shippingLabel: ShippingLabelModel) {
                            viewModel.onViewShippingLabelClicked(shippingLabel)
                        }
                    }
                )
            }
        }.otherwise {
            binding.orderDetailShippingLabelList.hide()
        }
    }

    private fun displayUndoSnackbar(
        message: String,
        actionListener: View.OnClickListener,
        dismissCallback: Snackbar.Callback
    ) {
        undoSnackbar = uiMessageResolver.getUndoSnack(
            message = message,
            actionListener = actionListener
        ).also {
            it.addCallback(dismissCallback)
            it.show()
        }
    }

    private fun onViewCustomerOrdersClicked(order: Order) {
        val customerId = order.customer?.customerId?.takeIf { it > 0 } ?: return

        communicationViewModel.applyCustomerFilter(customerId)
        if (!requireContext().isTwoPanesShouldBeUsed) {
            findNavController().popBackStack(R.id.orders, false)
        }
    }

    private fun showEmptyView(show: Boolean) {
        if (show) {
            binding.orderDetailContainer.visibility = View.GONE
            binding.emptyView.show(WCEmptyView.EmptyViewType.ORDER_DETAILS)
        } else {
            binding.emptyView.hide()
        }
    }

    data class CustomAmountUI(
        val name: String,
        val amount: CurrencyFormattedAmount,
        val shouldShowDivider: Boolean,
    )

    @JvmInline
    value class CurrencyFormattedAmount(val amount: String)
}
