package com.woocommerce.android.ui.orders.details

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.hilt.navigation.fragment.hiltNavGraphViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.transition.MaterialContainerTransform
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_ORDER_ID
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_START_PAYMENT_FLOW
import com.woocommerce.android.extensions.WindowSizeClass
import com.woocommerce.android.extensions.handleDialogNotice
import com.woocommerce.android.extensions.handleDialogResult
import com.woocommerce.android.extensions.handleNotice
import com.woocommerce.android.extensions.handleResult
import com.woocommerce.android.extensions.isTwoPanesShouldBeUsed
import com.woocommerce.android.extensions.navigateBackWithResult
import com.woocommerce.android.extensions.windowWidthSizeClass
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.OrderShipmentTracking
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.base.UIMessageResolver
import com.woocommerce.android.ui.compose.composeView
import com.woocommerce.android.ui.main.AppBarStatus
import com.woocommerce.android.ui.main.BottomNavigationPosition
import com.woocommerce.android.ui.main.MainNavigationRouter
import com.woocommerce.android.ui.orders.OrderCustomerHelper
import com.woocommerce.android.ui.orders.OrderNavigationTarget
import com.woocommerce.android.ui.orders.OrderNavigator
import com.woocommerce.android.ui.orders.OrderShipmentTrackingHelper
import com.woocommerce.android.ui.orders.OrderStatusUpdateSource
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel.CommunicationEvent.OrdersEmptyNotified
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel.CommunicationEvent.OrdersLoaded
import com.woocommerce.android.ui.orders.OrdersCommunicationViewModel.CommunicationEvent.OrdersLoadingNotified
import com.woocommerce.android.ui.orders.details.compose.OrderDetailCustomerCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailLegacyShippingLabelsCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailPaymentCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailProductListCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailScreen
import com.woocommerce.android.ui.orders.details.compose.OrderDetailScreenCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailShipmentTrackingCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailToolbarCallbacks
import com.woocommerce.android.ui.orders.details.compose.OrderDetailWooShippingCallbacks
import com.woocommerce.android.ui.orders.details.editing.OrderEditingViewModel
import com.woocommerce.android.ui.orders.fulfill.OrderFulfillViewModel
import com.woocommerce.android.ui.orders.list.OrderListFragment
import com.woocommerce.android.ui.orders.notes.AddOrderNoteFragment
import com.woocommerce.android.ui.orders.shippinglabels.PrintShippingLabelFragment
import com.woocommerce.android.ui.orders.shippinglabels.ShippingLabelRefundFragment
import com.woocommerce.android.ui.orders.tracking.AddOrderShipmentTrackingFragment
import com.woocommerce.android.ui.orders.wooshippinglabels.refund.WooShippingLabelRefundFragment
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentDialogFragment
import com.woocommerce.android.ui.payments.refunds.RefundSummaryFragment
import com.woocommerce.android.util.ActivityUtils
import com.woocommerce.android.util.getAvailablePhoneContactOptions
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUndoSnackbar
import com.woocommerce.android.widgets.AppRatingDialog
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OrderDetailFragment : BaseFragment() {
    companion object {
        private const val MARGINS_FOR_TABLET: Float = 0.1F
    }

    private val viewModel: OrderDetailViewModel by viewModels()
    private val orderEditingViewModel by hiltNavGraphViewModels<OrderEditingViewModel>(R.id.nav_graph_orders)
    private val communicationViewModel: OrdersCommunicationViewModel by activityViewModels()

    @Inject
    lateinit var navigator: OrderNavigator

    @Inject
    lateinit var uiMessageResolver: UIMessageResolver

    private var undoSnackbar: Snackbar? = null

    private val navArgs: OrderDetailFragmentArgs by navArgs()

    private var isViewCustomerOrdersVisible by mutableStateOf(false)
    private var horizontalContentPadding by mutableStateOf(0.dp)

    private var screenTitle = ""
        set(value) {
            field = value
            updateActivityTitle()
        }

    override val activityAppBarStatus: AppBarStatus
        get() = AppBarStatus.Hidden

    private val screenCallbacks by lazy { createScreenCallbacks() }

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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = composeView {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val availablePhoneContactOptions = remember { requireContext().getAvailablePhoneContactOptions() }
        OrderDetailScreen(
            state = uiState,
            showNavigationIcon = !(requireContext().isTwoPanesShouldBeUsed && !navArgs.ignoreTwoPaneLayoutLogic),
            isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
            availablePhoneContactOptions = availablePhoneContactOptions,
            horizontalContentPadding = horizontalContentPadding,
            callbacks = screenCallbacks,
        )
    }.apply {
        id = R.id.orderDetail_root
        ViewCompat.setTransitionName(this, getString(R.string.order_card_detail_transition_name))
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

        if (isScreenLargerThanCompact) {
            view.post { startPostponedEnterTransition() }
        }

        horizontalContentPadding = computeHorizontalContentPadding()
        isViewCustomerOrdersVisible = shouldShowViewCustomerOrdersButton()

        setupObservers(viewModel)
        setupOrderEditingObservers(orderEditingViewModel)
        setupResultHandlers(viewModel)
        setupOrdersCommunicationObservers(communicationViewModel)
    }

    private fun isOrderListFragmentNotVisible() = parentFragment?.parentFragment !is OrderListFragment

    private fun computeHorizontalContentPadding(): Dp {
        if (!requireContext().isTwoPanesShouldBeUsed) return 0.dp
        return when (requireContext().windowWidthSizeClass) {
            WindowSizeClass.Medium -> (resources.getDimension(R.dimen.major_100) / resources.displayMetrics.density).dp
            WindowSizeClass.ExpandedAndBigger -> (resources.configuration.screenWidthDp * MARGINS_FOR_TABLET).dp
            WindowSizeClass.Compact -> 0.dp
        }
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
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState
                        .map { (it.screenState as? OrderDetailScreenState.Content)?.sections?.orderId }
                        .filterNotNull()
                        .distinctUntilChanged()
                        .collect { orderId ->
                            if (requireContext().isTwoPanesShouldBeUsed) {
                                orderEditingViewModel.setOrderId(orderId)
                            }
                        }
                }
                launch {
                    viewModel.uiState
                        .map { it.toolbar.title }
                        .distinctUntilChanged()
                        .collect { title ->
                            if (title != screenTitle) screenTitle = title
                        }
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
                is OrderDetailViewModel.CustomerAction -> handleCustomerAction(event)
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

    private fun handleCustomerAction(action: OrderDetailViewModel.CustomerAction) {
        val context = requireContext()
        when (action) {
            is OrderDetailViewModel.CustomerAction.EmailCustomer -> {
                OrderCustomerHelper.createEmail(context, action.order, action.email)
                AppRatingDialog.incrementInteractions()
            }

            is OrderDetailViewModel.CustomerAction.CallCustomer -> {
                OrderCustomerHelper.dialPhone(context, action.order, action.phone)
                AppRatingDialog.incrementInteractions()
            }

            is OrderDetailViewModel.CustomerAction.SmsCustomer -> {
                OrderCustomerHelper.sendSms(context, action.order, action.phone)
                AppRatingDialog.incrementInteractions()
            }

            is OrderDetailViewModel.CustomerAction.OpenWhatsApp -> {
                ActivityUtils.openWhatsApp(context, action.phone)
                AppRatingDialog.incrementInteractions()
            }

            is OrderDetailViewModel.CustomerAction.OpenTelegram -> {
                ActivityUtils.openTelegram(context, action.phone)
                AppRatingDialog.incrementInteractions()
            }

            is OrderDetailViewModel.CustomerAction.ViewCustomerOrders -> {
                communicationViewModel.applyCustomerFilter(action.customerId)
                if (!context.isTwoPanesShouldBeUsed) {
                    findNavController().popBackStack(R.id.orders, false)
                }
            }
        }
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

    private fun shouldShowViewCustomerOrdersButton(): Boolean {
        val orderListInBackstack =
            findNavController().previousBackStackEntry?.destination?.id == BottomNavigationPosition.ORDERS.id
        val isInDetailPane =
            requireContext().isTwoPanesShouldBeUsed && (parentFragment?.id == R.id.detailPaneContainer)
        return orderListInBackstack || isInDetailPane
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

    private fun onProductClicked(item: OrderDetailProductItemUi) {
        viewModel.onProductTapped()
        val router = activity as? MainNavigationRouter ?: return
        if (item.isVariation) {
            router.showProductVariationDetail(item.productId, item.variationId)
        } else {
            router.showProductDetail(item.productId)
        }
    }

    private fun createScreenCallbacks() = OrderDetailScreenCallbacks(
        toolbar = OrderDetailToolbarCallbacks(
            onBackClicked = {
                if (!findNavController().popBackStack(R.id.orders, false)) {
                    // in case the back stack is empty, indicating that the OrderDetailsFragment is shown in
                    // details pane of the OrderListFragment, we need to propagate back press to the parent fragment
                    // manually.
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            },
            onPreviousOrderClicked = viewModel::onPreviousOrderClicked,
            onNextOrderClicked = viewModel::onNextOrderClicked,
            onEditClicked = viewModel::onEditClicked,
        ),
        onRefreshRequested = viewModel::onRefreshRequested,
        onEditOrderStatusClicked = viewModel::onEditOrderStatusSelected,
        onAiThankYouNoteClicked = viewModel::onAIThankYouNoteButtonClicked,
        productList = OrderDetailProductListCallbacks(
            onProductClicked = ::onProductClicked,
            onViewAddonsClicked = viewModel::onViewOrderedAddonButtonTapped,
            onMarkOrderCompleteClicked = viewModel::onMarkOrderCompleteButtonTapped,
            onCreateShippingLabelClicked = { viewModel.onCreateShippingLabelButtonTapped() },
            onShippingLabelNoticeClicked = viewModel::onShippingLabelNoticeTapped,
            onProductMenuCreateShippingLabelClicked = { viewModel.onCreateShippingLabelButtonTapped() },
        ),
        onCustomFieldsClicked = viewModel::onCustomFieldsButtonClicked,
        onViewRefundedProductsClicked = viewModel::onViewRefundedProductsClicked,
        wooShipping = createWooShippingCallbacks(),
        legacyShippingLabels = createLegacyShippingLabelsCallbacks(),
        payment = OrderDetailPaymentCallbacks(
            onSeeReceiptClicked = viewModel::onSeeReceiptClicked,
            onCollectPaymentClicked = { viewModel.onCollectPaymentClicked(requireContext().isTwoPanesShouldBeUsed) },
            onIssueRefundClicked = viewModel::onIssueOrderRefundClicked,
            onPrintingInstructionsClicked = viewModel::onPrintingInstructionsClicked,
        ),
        customer = OrderDetailCustomerCallbacks(
            onEditCustomerNoteClicked = viewModel::onEditCustomerNoteClicked,
            onEditShippingAddressClicked = viewModel::onEditShippingAddressClicked,
            onEditBillingAddressClicked = viewModel::onEditBillingAddressClicked,
            onEmailClicked = viewModel::onEmailCustomerClicked,
            onCallClicked = viewModel::onCallCustomerClicked,
            onMessageClicked = viewModel::onMessageCustomerClicked,
            onWhatsAppClicked = viewModel::onWhatsAppCustomerClicked,
            onTelegramClicked = viewModel::onTelegramCustomerClicked,
            onBillingExpandedChanged = viewModel::onBillingExpandedChanged,
            onViewCustomerOrdersClicked = viewModel::onViewCustomerOrdersClicked,
        ),
        shipmentTracking = createShipmentTrackingCallbacks(),
        onAddOrderNoteClicked = viewModel::onAddOrderNoteClicked,
        onTrashOrderClicked = viewModel::onTrashOrderClicked,
    )

    private fun createWooShippingCallbacks() = OrderDetailWooShippingCallbacks(
        onCreateShippingLabelClicked = { viewModel.onCreateShippingLabelButtonTapped(it.toIntOrNull()) },
        onViewShippingLabelClicked = viewModel::onViewShippingLabelClicked,
        onRequestRefundClicked = viewModel::onRefundShippingLabelClick,
        onCopyTrackingNumber = { OrderShipmentTrackingHelper.copyTrackingNumber(requireContext(), it) },
        onTrackShipment = { OrderShipmentTrackingHelper.trackShipment(requireContext(), it) },
    )

    private fun createLegacyShippingLabelsCallbacks() = OrderDetailLegacyShippingLabelsCallbacks(
        onProductClicked = ::onProductClicked,
        onPrintShippingLabelClicked = viewModel::onPrintShippingLabelClicked,
        onRefundShippingLabelClicked = viewModel::onRefundShippingLabelClick,
        onPrintCustomsFormClicked = viewModel::onPrintCustomsFormClicked,
        onCopyTrackingNumber = {
            viewModel.onCopyTrackingNumberClicked()
            OrderShipmentTrackingHelper.copyTrackingNumber(requireContext(), it)
        },
        onTrackShipment = {
            viewModel.onTrackShipmentClicked()
            OrderShipmentTrackingHelper.trackShipment(requireContext(), it)
        },
    )

    private fun createShipmentTrackingCallbacks() = OrderDetailShipmentTrackingCallbacks(
        onAddTrackingClicked = viewModel::onAddShipmentTrackingClicked,
        onCopyTrackingNumber = {
            viewModel.onCopyTrackingNumberClicked()
            OrderShipmentTrackingHelper.copyTrackingNumber(requireContext(), it)
        },
        onTrackShipment = {
            viewModel.onTrackShipmentClicked()
            OrderShipmentTrackingHelper.trackShipment(requireContext(), it)
        },
        onDeleteTrackingClicked = {
            viewModel.onDeleteShipmentTrackingClicked(it)
            AppRatingDialog.incrementInteractions()
        },
    )

    data class CustomAmountUI(
        val name: String,
        val amount: CurrencyFormattedAmount,
        val shouldShowDivider: Boolean,
    )

    @JvmInline
    value class CurrencyFormattedAmount(val amount: String)
}
