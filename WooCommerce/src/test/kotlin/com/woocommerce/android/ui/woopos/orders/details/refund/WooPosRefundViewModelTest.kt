package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Refund
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.OrderTestUtils
import com.woocommerce.android.ui.payments.refunds.ResolveRefundFlow
import com.woocommerce.android.ui.payments.refunds.ServerRefundAvailabilityCache
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.common.data.WooPosRetrieveOrderRefunds
import com.woocommerce.android.ui.woopos.orders.WooPosGetPaymentMethod
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersCoordinator
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersDataSource
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.RefundFlow
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.RefundPreconditionReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.GetWooCorePluginCachedVersion
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.refunds.RefundRequestItem
import org.wordpress.android.fluxc.model.refunds.WCRefundPreview
import org.wordpress.android.fluxc.model.settings.CurrencyPosition
import org.wordpress.android.fluxc.model.settings.Settings
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import java.util.Date

/** The store version these tests report; availability verdicts are recorded against it. */
private const val MIN_VERSION = ResolveRefundFlow.MIN_WC_VERSION_FOR_SERVER_REFUNDS
private const val REFUND_SENT_ORDER_UPDATE_FAILED_MESSAGE = "The refund was sent to the customer."

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosRefundViewModelTest {

    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val ordersDataSource: WooPosOrdersDataSource = mock()
    private val retrieveOrderRefunds: WooPosRetrieveOrderRefunds = mock()
    private val getRefundableItems: WooPosGetRefundableItems = mock()
    private val getRefundItemImageUrls: WooPosGetRefundItemImageUrls = mock()
    private val groupRefundItems: WooPosGroupRefundItems = mock()
    private val buildRefundLineItems = WooPosBuildRefundLineItems()
    private val refundPreview: WooPosRefundPreview = mock()
    private val serverRefundAvailabilityCache = ServerRefundAvailabilityCache()
    private val getWooCoreVersion: GetWooCorePluginCachedVersion = mock()
    private val calculateRefundSubtotal = WooPosCalculateRefundSubtotal()
    private val calculateRefundTax = WooPosCalculateRefundTax()
    private val resourceProvider: ResourceProvider = mock()
    private val currencyFormatter: CurrencyFormatter = mock()
    private val selectedSite: SelectedSite = mock()
    private val wooCommerceStore: WooCommerceStore = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val loadPaymentMethod: WooPosGetPaymentMethod = mock()
    private val refundSubmissionProcessor: WooPosRefundSubmissionProcessor = mock()
    private val unrecordedRefunds: WooPosUnrecordedRefunds = mock()
    private val cardReaderFacade: WooPosCardReaderFacade = mock()
    private val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())

    private val testOrderId = 123L
    private val testOrder = OrderTestUtils.generateTestOrder(orderId = testOrderId).copy(
        number = "456",
        currency = "USD",
        items = listOf(
            Order.Item(
                itemId = 1L,
                productId = 10L,
                name = "Test Product",
                price = BigDecimal("20.00"),
                sku = "TEST-SKU",
                quantity = 2f,
                subtotal = BigDecimal("40.00"),
                subtotalTax = BigDecimal("4.00"),
                totalTax = BigDecimal("4.00"),
                total = BigDecimal("40.00"),
                variationId = 0,
                attributesList = emptyList(),
                taxes = listOf(
                    Order.LineTaxEntry(rateId = 1L, taxAmount = BigDecimal("4.00"))
                )
            )
        )
    )

    private val testRefundableItem = WooPosRefundableItem(
        orderItemId = 1L,
        productId = 10L,
        variationId = 0,
        name = "Test Product",
        unitPrice = BigDecimal("20.00"),
        unitTax = BigDecimal("2.00"),
        formattedUnitPrice = "$20.00",
        formattedUnitTax = "$2.00",
        rowIndex = 0
    )

    private lateinit var viewModel: WooPosRefundViewModel

    private val testSite = SiteModel().apply { id = 1 }

    @Before
    fun setUp() = runTest {
        // Default to a version that supports server refunds; version-gating tests override this.
        // An unknown (null) version fails closed to the local flow.
        whenever(getWooCoreVersion.invoke()).thenReturn(ResolveRefundFlow.MIN_WC_VERSION_FOR_SERVER_REFUNDS)
        val testSettings = Settings(
            currencyCode = "USD",
            currencyPosition = CurrencyPosition.LEFT,
            currencyThousandSeparator = ",",
            currencyDecimalSeparator = ".",
            currencyDecimalNumber = 2,
            countryCode = "US",
            stateCode = "CA",
            address = "",
            address2 = "",
            city = "",
            postalCode = "",
            couponsEnabled = true
        )

        whenever(resourceProvider.getString(R.string.error_generic)).thenReturn("An error occurred")
        whenever(resourceProvider.getString(R.string.woopos_refund_error_store_not_updated))
            .thenReturn("The card was refunded, but your store wasn't updated.")
        whenever(selectedSite.get()).thenReturn(testSite)
        whenever(wooCommerceStore.getSiteSettings(testSite)).thenReturn(testSettings)
        whenever(currencyFormatter.formatCurrency(any<BigDecimal>(), any<String>(), any<Boolean>())).thenReturn("$0.00")
        whenever(wooCommerceStore.fetchSiteGeneralSettings(testSite)).thenReturn(WooResult(testSettings))
        whenever(wooCommerceStore.fetchSiteSettingsTaxRoundAtSubtotal(testSite)).thenReturn(WooResult(false))
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)

        whenever(getRefundItemImageUrls.invoke(any())).thenReturn(emptyMap())
        whenever(loadPaymentMethod.invoke(any())).thenReturn(Result.success("Manual refund"))
        // Default to the local flow so existing assertions exercise the local-calculation path;
        // server-flow tests override this.
        whenever(refundPreview.invoke(any(), any())).thenReturn(WooPosRefundPreview.Result.FallbackToLocal)
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flowOf(
                WooPosRefundSubmissionState.Processing,
                WooPosRefundSubmissionState.Success
            )
        )
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) {
            viewModel.viewModelScope.cancel()
            coroutineTestRule.testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    private val coordinator = WooPosOrdersCoordinator()
    private val sessionState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unprotected)
    private val accessSession: WooPosAccessSession = mock {
        on { state }.thenReturn(sessionState)
        on { allows(WooPosCapability.ISSUE_REFUNDS) }.thenReturn(true)
    }

    private fun createViewModel(): WooPosRefundViewModel {
        return WooPosRefundViewModel(
            orderId = testOrderId,
            ordersDataSource = ordersDataSource,
            retrieveOrderRefunds = retrieveOrderRefunds,
            getRefundableItems = getRefundableItems,
            getRefundItemImageUrls = getRefundItemImageUrls,
            groupRefundItems = groupRefundItems,
            buildRefundLineItems = buildRefundLineItems,
            refundPreview = refundPreview,
            resolveRefundFlow = ResolveRefundFlow(
                selectedSite = selectedSite,
                availabilityCache = serverRefundAvailabilityCache,
                getWooCoreVersion = getWooCoreVersion,
            ),
            serverRefundAvailabilityCache = serverRefundAvailabilityCache,
            calculateRefundSubtotal = calculateRefundSubtotal,
            calculateRefundTax = calculateRefundTax,
            resourceProvider = resourceProvider,
            currencyFormatter = currencyFormatter,
            selectedSite = selectedSite,
            wooCommerceStore = wooCommerceStore,
            getPaymentMethod = loadPaymentMethod,
            buildRefundContent = WooPosBuildRefundContent(currencyFormatter),
            mapRefundFailure = WooPosMapRefundFailure(resourceProvider),
            refundSubmissionProcessor = refundSubmissionProcessor,
            analyticsTracker = analyticsTracker,
            cardReaderFacade = cardReaderFacade,
            coordinator = coordinator,
            accessSession = accessSession,
            unrecordedRefunds = unrecordedRefunds,
        )
    }

    /**
     * Helper to create a WooPosRefundableItem with default values.
     * Note: Items with the same orderItemId but different rowIndex represent
     * expanded units from an order item with quantity > 1.
     */
    private fun refundPreview(
        subtotal: String,
        tax: String,
        total: String,
        maxRefundable: String,
    ) = WCRefundPreview(
        subtotal = BigDecimal(subtotal),
        tax = BigDecimal(tax),
        total = BigDecimal(total),
        maxRefundable = BigDecimal(maxRefundable),
        breakdown = WCRefundPreview.Breakdown(
            products = emptyPreviewSection(),
            shipping = emptyPreviewSection(),
            fees = emptyPreviewSection(),
        ),
    )

    private fun emptyPreviewSection() = WCRefundPreview.Section(
        items = emptyList(),
        subtotal = BigDecimal.ZERO,
        tax = BigDecimal.ZERO,
        total = BigDecimal.ZERO,
    )

    private fun createRefundableItem(
        orderItemId: Long,
        productId: Long = 10L,
        variationId: Long = 0,
        name: String = "Product $orderItemId",
        unitPrice: BigDecimal,
        unitTax: BigDecimal,
        rowIndex: Int = 0
    ) = WooPosRefundableItem(
        orderItemId = orderItemId,
        productId = productId,
        variationId = variationId,
        name = name,
        unitPrice = unitPrice,
        unitTax = unitTax,
        formattedUnitPrice = "$$unitPrice",
        formattedUnitTax = "$$unitTax",
        rowIndex = rowIndex
    )
    private fun createOrderItem(
        itemId: Long,
        productId: Long = 10L,
        name: String = "Product $itemId",
        price: BigDecimal,
        quantity: Float = 1f,
        tax: BigDecimal
    ) = Order.Item(
        itemId = itemId,
        productId = productId,
        name = name,
        price = price,
        sku = "SKU-$itemId",
        quantity = quantity,
        subtotal = price * quantity.toBigDecimal(),
        subtotalTax = tax * quantity.toBigDecimal(),
        totalTax = tax * quantity.toBigDecimal(),
        total = price * quantity.toBigDecimal(),
        variationId = 0,
        attributesList = emptyList(),
        taxes = listOf(Order.LineTaxEntry(rateId = 1L, taxAmount = tax * quantity.toBigDecimal()))
    )

    @Test
    fun `given viewmodel created, when order fetch fails, then state transitions from Loading to Error`() = runTest {
        // GIVEN
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.failure(Exception()))

        // WHEN
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // THEN
        val state = viewModel.state.value
        assertThat(state).isInstanceOf(WooPosRefundState.Error::class.java)
    }

    @Test
    fun `given order fetch succeeds with refundable items, when init, then state is Content with correct data`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(
                testRefundableItem.copy(rowIndex = 0),
                testRefundableItem.copy(rowIndex = 1)
            )
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            // WHEN
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosRefundState.Content::class.java)

            val contentState = state as WooPosRefundState.Content
            assertThat(contentState.orderId).isEqualTo(testOrderId)
            assertThat(contentState.orderNumber).isEqualTo("#456")
            assertThat(contentState.currency).isEqualTo("USD")
            assertThat(contentState.refundableItems).hasSize(2)
            assertThat(contentState.itemsCount).isEqualTo(2)
            assertThat(contentState.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            // Totals are not computed on the selection step; they are resolved on Continue.
            assertThat(contentState.subtotal).isEqualByComparingTo(BigDecimal.ZERO)
            assertThat(contentState.taxes).isEqualByComparingTo(BigDecimal.ZERO)
            assertThat(contentState.total).isEqualByComparingTo(BigDecimal.ZERO)
        }

    @Test
    fun `given server refunds unavailable, when continue clicked, then settings fetched and totals calculated locally`() =
        runTest {
            // GIVEN — server refunds are known unavailable for the site, so the local path is used.
            serverRefundAvailabilityCache.markUnavailable(testSite.localId().value, MIN_VERSION)
            val refundableItems = listOf(
                testRefundableItem.copy(rowIndex = 0),
                testRefundableItem.copy(rowIndex = 1)
            )
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // THEN — settings were fetched lazily and the totals computed locally. The eligibility
            // decision lives only in WooPosRefundPreview now, so it is consulted and reports the
            // fallback; that it does not reach the network for an unavailable store is asserted in
            // WooPosRefundPreviewTest rather than duplicated here.
            verify(wooCommerceStore).fetchSiteSettingsTaxRoundAtSubtotal(testSite)
            verify(refundPreview).invoke(any(), any())
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
            assertThat(content.subtotal).isEqualByComparingTo(BigDecimal("40.00"))
            assertThat(content.taxes).isEqualByComparingTo(BigDecimal("4.00"))
            assertThat(content.total).isEqualByComparingTo(BigDecimal("44.00"))
        }

    @Test
    fun `given another local store lacks server refunds, when continue clicked, then this store still probes`() = runTest {
        // GIVEN — a DIFFERENT local site is known to lack server refunds. The cache is keyed by local site id, so
        // that verdict must not bleed into testSite (local id 1) — important for self-hosted/WPAPI
        // stores that all share remote siteId 0.
        val otherLocalSiteId = testSite.localId().value + 1
        serverRefundAvailabilityCache.markUnavailable(otherLocalSiteId, MIN_VERSION)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundPreview.invoke(any(), any())).thenReturn(
            WooPosRefundPreview.Result.ServerCalculated(
                refundPreview(subtotal = "55.00", tax = "5.00", total = "60.00", maxRefundable = "60.00")
            )
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
        advanceUntilIdle()

        // THEN — testSite's availability is still unknown, so it probes rather than skipping to local totals.
        verify(refundPreview).invoke(any(), any())
    }

    @Test
    fun `given server refunds available, when continue clicked, then store settings are not fetched`() = runTest {
        // GIVEN
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundPreview.invoke(any(), any())).thenReturn(
            WooPosRefundPreview.Result.ServerCalculated(
                refundPreview(subtotal = "55.00", tax = "5.00", total = "60.00", maxRefundable = "60.00")
            )
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
        advanceUntilIdle()

        // THEN — no redundant settings calls when the server provides the totals.
        verify(wooCommerceStore, never()).fetchSiteSettingsTaxRoundAtSubtotal(any())
        verify(wooCommerceStore, never()).fetchSiteGeneralSettings(any())
    }

    @Test
    fun `given server refunds available, when continue clicked, then review shows server-calculated totals`() = runTest {
        // GIVEN
        val refundableItems = listOf(testRefundableItem.copy(rowIndex = 0), testRefundableItem.copy(rowIndex = 1))
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
        whenever(refundPreview.invoke(any(), any())).thenReturn(
            WooPosRefundPreview.Result.ServerCalculated(
                refundPreview(subtotal = "55.00", tax = "5.00", total = "60.00", maxRefundable = "60.00")
            )
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
        advanceUntilIdle()

        // THEN
        val content = viewModel.state.value as WooPosRefundState.Content
        assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
        assertThat(content.subtotal).isEqualByComparingTo(BigDecimal("55.00"))
        assertThat(content.taxes).isEqualByComparingTo(BigDecimal("5.00"))
        assertThat(content.total).isEqualByComparingTo(BigDecimal("60.00"))
        assertThat(content.isPreviewLoading).isFalse()
        assertThat(content.previewFailure).isNull()
    }

    @Test
    fun `given preview is not triggered, when items toggled, then preview is not called`() = runTest {
        // GIVEN
        val refundableItems = listOf(testRefundableItem.copy(rowIndex = 0), testRefundableItem.copy(rowIndex = 1))
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(refundableItems.first().uniqueId))
        advanceUntilIdle()

        // THEN
        verify(refundPreview, never()).invoke(any(), any())
    }

    @Test
    fun `given preview errors, when continue clicked, then content marks preview failed and stays on select`() =
        runTest {
            // GIVEN
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundPreview.invoke(any(), any())).thenReturn(WooPosRefundPreview.Result.Error())
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // THEN — no mapped code, so the copy is generic and the failure stays retryable.
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            assertThat(content.isPreviewLoading).isFalse()
            val previewFailure = checkNotNull(content.previewFailure)
            assertThat(previewFailure.message).isNull()
            assertThat(previewFailure.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given no connection, when continue clicked, then offline message is shown with retry`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_refund_preview_offline_error))
            .thenReturn("Check your internet connection")
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundPreview.invoke(any(), any())).thenReturn(WooPosRefundPreview.Result.NetworkError)
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
        advanceUntilIdle()

        // THEN
        val content = viewModel.state.value as WooPosRefundState.Content
        assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
        assertThat(content.isPreviewLoading).isFalse()
        val previewFailure = checkNotNull(content.previewFailure)
        assertThat(previewFailure.message).isEqualTo("Check your internet connection")
        assertThat(previewFailure.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
    }

    @Test
    fun `given preview fails with mapped error, when continue clicked, then specific message is surfaced`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_refund_error_quantity_exceeds_refundable))
                .thenReturn("The selected quantity is more than what's left to refund")
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.Error(WooPosRefundApiError.QuantityExceedsRefundable)
            )
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // THEN — the user stays on the selection step and is offered a reload, not a retry.
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            assertThat(content.isPreviewLoading).isFalse()
            val previewFailure = checkNotNull(content.previewFailure)
            assertThat(previewFailure.message)
                .isEqualTo("The selected quantity is more than what's left to refund")
            assertThat(previewFailure.recovery).isEqualTo(WooPosRefundState.Recovery.RefreshItems)
        }

    @Test
    fun `given mapped preview error shown, when selection toggled, then message is cleared`() =
        runTest {
            // GIVEN — a mapped preview error is currently displayed.
            val refundableItems = listOf(testRefundableItem.copy(rowIndex = 0), testRefundableItem.copy(rowIndex = 1))
            whenever(resourceProvider.getString(R.string.woopos_refund_error_item_already_refunded))
                .thenReturn("This item has already been fully refunded")
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.Error(WooPosRefundApiError.LineItemAlreadyRefunded)
            )
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            assertThat((viewModel.state.value as WooPosRefundState.Content).previewFailure?.message)
                .isEqualTo("This item has already been fully refunded")

            // WHEN — the cashier changes the selection, invalidating the shown error.
            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(refundableItems.first().uniqueId))
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.previewFailure).isNull()
        }

    @Test
    fun `given preview succeeded, when refund confirmed, then processor receives server line items`() =
        runTest {
            // GIVEN — server refunds are available, so the preview returns server-calculated totals.
            serverRefundAvailabilityCache.markAvailable(testSite.localId().value, MIN_VERSION)
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.ServerCalculated(
                    refundPreview(subtotal = "20.00", tax = "2.00", total = "22.00", maxRefundable = "22.00")
                )
            )
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN — Continue fetches the server preview, then the refund is confirmed.
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN — the submission carries the server line items and no locally-grouped items.
            verify(refundSubmissionProcessor).submit(
                argThat {
                    val lineItem = serverLineItems?.singleOrNull()
                    orderId == testOrderId &&
                        refundItems.isEmpty() &&
                        lineItem?.lineItemId == 1L &&
                        lineItem.quantity == 1 &&
                        refundAmount.compareTo(BigDecimal("22.00")) == 0
                }
            )
            // Local grouping must not run on the server-computed path.
            verify(groupRefundItems, never()).invoke(any(), any(), any())
        }

    @Test
    fun `given store eligible but no successful preview, when refund confirmed, then the classic request is sent`() =
        runTest {
            // GIVEN — an eligible store (flag on, supported version) whose preview reported the
            // local fallback, so nothing ever confirmed `compute_totals` support. This is the deny
            // side of the create gate: sending a computed create here would silently drop the
            // parameter on a store that does not understand it and book a zero-amount refund.
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(refundPreview.invoke(any(), any())).thenReturn(WooPosRefundPreview.Result.FallbackToLocal)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN — no server line items, and the items come from local grouping instead.
            verify(refundSubmissionProcessor).submit(
                argThat { orderId == testOrderId && serverLineItems == null }
            )
            verify(groupRefundItems).invoke(any(), any(), any())
        }

    @Test
    fun `given preview loading, when selection toggled, then loading is cleared and stale preview dropped`() =
        runTest {
            // GIVEN — server refunds are available; the preview is held open to simulate a request in flight.
            serverRefundAvailabilityCache.markAvailable(testSite.localId().value, MIN_VERSION)
            val refundableItems = listOf(testRefundableItem.copy(rowIndex = 0), testRefundableItem.copy(rowIndex = 1))
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            val previewGate = CompletableDeferred<WooPosRefundPreview.Result>()
            whenever(refundPreview.invoke(any(), any())).doSuspendableAnswer { previewGate.await() }
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN — Continue starts the preview (now suspended), then the selection changes.
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            assertThat((viewModel.state.value as WooPosRefundState.Content).isPreviewLoading).isTrue()
            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(refundableItems.first().uniqueId))
            // Releasing the gate now would feed a stale result; the cancelled preview must ignore it.
            previewGate.complete(
                WooPosRefundPreview.Result.ServerCalculated(
                    refundPreview(subtotal = "20.00", tax = "2.00", total = "22.00", maxRefundable = "22.00")
                )
            )
            advanceUntilIdle()

            // THEN — the loading flag is cleared and the stale preview did not advance the flow.
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.isPreviewLoading).isFalse()
            assertThat(content.previewFailure).isNull()
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
        }

    @Test
    fun `given order fetch fails, when init, then state is Error`() = runTest {
        // GIVEN
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(
            Result.failure(Exception("Network error"))
        )

        // WHEN
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // THEN
        val state = viewModel.state.value
        assertThat(state).isInstanceOf(WooPosRefundState.Error::class.java)
        assertThat((state as WooPosRefundState.Error).message).isEqualTo("An error occurred")
    }

    @Test
    fun `given order fetch succeeds but no refundable items, when init, then state is NoRefundableItems`() =
        runTest {
            // GIVEN
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(emptyList())

            // WHEN
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(WooPosRefundState.NoRefundableItems)
        }

    @Test
    fun `given order fetch succeeds and refunds fetch fails, when init, then doesn't allow refund`() = runTest {
        // GIVEN
        val refundableItems = listOf(testRefundableItem)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(
            Result.failure(Exception("Refunds fetch failed"))
        )
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

        // WHEN
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // THEN
        val state = viewModel.state.value
        assertThat(state).isInstanceOf(WooPosRefundState.Error::class.java)
    }

    @Test
    fun `given order with refunds, when init, then builds content state with refundable items`() = runTest {
        // GIVEN
        val refunds = listOf(
            Refund(
                id = 1L,
                amount = BigDecimal("20.00"),
                dateCreated = Date(),
                reason = "Customer request",
                automaticGatewayRefund = true,
                items = listOf(
                    Refund.Item(
                        id = 1L,
                        productId = 10L,
                        variationId = 0,
                        quantity = 1,
                        name = "Test Product",
                        subtotal = BigDecimal("20.00"),
                        total = BigDecimal("20.00"),
                        totalTax = BigDecimal("2.00"),
                        price = BigDecimal("20.00"),
                        orderItemId = 1L
                    )
                ),
                shippingLines = emptyList(),
                feeLines = emptyList()
            )
        )
        val refundableItems = listOf(testRefundableItem)

        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(refunds))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

        // WHEN
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        // THEN
        val state = viewModel.state.value
        assertThat(state).isInstanceOf(WooPosRefundState.Content::class.java)
        assertThat((state as WooPosRefundState.Content).refundableItems).hasSize(1)
    }

    @Test
    @Suppress("LongMethod")
    fun `given multiple refundable items, when init, then calculates subtotal, taxes, and total correctly`() =
        runTest {
            // GIVEN
            val orderWithMultipleItems = testOrder.copy(
                items = listOf(
                    Order.Item(
                        itemId = 1L,
                        productId = 10L,
                        name = "Product 1",
                        price = BigDecimal("10.00"),
                        sku = "PROD-1",
                        quantity = 2f,
                        subtotal = BigDecimal("20.00"),
                        subtotalTax = BigDecimal("2.00"),
                        totalTax = BigDecimal("2.00"),
                        total = BigDecimal("20.00"),
                        variationId = 0,
                        attributesList = emptyList(),
                        taxes = listOf(
                            Order.LineTaxEntry(rateId = 1L, taxAmount = BigDecimal("2.00"))
                        )
                    ),
                    Order.Item(
                        itemId = 2L,
                        productId = 20L,
                        name = "Product 2",
                        price = BigDecimal("15.50"),
                        sku = "PROD-2",
                        quantity = 1f,
                        subtotal = BigDecimal("15.50"),
                        subtotalTax = BigDecimal("1.55"),
                        totalTax = BigDecimal("1.55"),
                        total = BigDecimal("15.50"),
                        variationId = 0,
                        attributesList = emptyList(),
                        taxes = listOf(
                            Order.LineTaxEntry(rateId = 1L, taxAmount = BigDecimal("1.55"))
                        )
                    )
                )
            )

            val refundableItems = listOf(
                // Two units of the same order item (orderItemId=1, quantity=2)
                createRefundableItem(
                    orderItemId = 1L,
                    productId = 10L,
                    name = "Product 1",
                    unitPrice = BigDecimal("10.00"),
                    unitTax = BigDecimal("1.00"),
                    rowIndex = 0
                ),
                createRefundableItem(
                    orderItemId = 1L,
                    productId = 10L,
                    name = "Product 1",
                    unitPrice = BigDecimal("10.00"),
                    unitTax = BigDecimal("1.00"),
                    rowIndex = 1
                ),
                // One unit of a different order item (orderItemId=2, quantity=1)
                createRefundableItem(
                    orderItemId = 2L,
                    productId = 20L,
                    name = "Product 2",
                    unitPrice = BigDecimal("15.50"),
                    unitTax = BigDecimal("1.55"),
                    rowIndex = 0
                )
            )

            // Server refunds unavailable so totals are calculated locally on Continue.
            serverRefundAvailabilityCache.markUnavailable(testSite.localId().value, MIN_VERSION)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithMultipleItems))
            whenever(
                retrieveOrderRefunds.invoke(eq(orderWithMultipleItems), any())
            ).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            // WHEN
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value as WooPosRefundState.Content
            assertThat(
                state.subtotal
            ).isEqualByComparingTo(BigDecimal("35.50")) // 10 + 10 + 15.50
            assertThat(state.taxes).isEqualByComparingTo(BigDecimal("3.55")) // 1 + 1 + 1.55
            assertThat(state.total).isEqualByComparingTo(BigDecimal("39.05")) // 35.50 + 3.55
        }

    @Test
    fun `given content state at SelectItems step, when ContinueToReviewClicked event, then step changes to ReviewRefund`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
        }

    @Test
    fun `given no items selected, when ContinueToReviewClicked event, then step remains at SelectItems`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)

            val stateBeforeContinue = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateBeforeContinue.selectedItemIds).isEmpty()
            assertThat(stateBeforeContinue.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)

            // THEN
            val stateAfterContinue = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateAfterContinue.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            assertThat(stateAfterContinue.selectedItemIds).isEmpty()
        }

    @Test
    fun `given content state, when OnRefundReasonChanged event, then refundReason is updated`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.refundReason).isEmpty()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged("Customer bought wrong item"))

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.refundReason).isEqualTo("Customer bought wrong item")
        }

    @Test
    fun `given content state with refund reason, when navigating between steps, then refundReason is preserved`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged("Customer changed mind"))

            val reviewState = viewModel.state.value as WooPosRefundState.Content
            assertThat(reviewState.refundReason).isEqualTo("Customer changed mind")

            // WHEN - Navigate back to SelectItems
            viewModel.onUIEvent(WooPosRefundUIEvent.BackToSelectItemsClicked)

            // THEN - Reason is preserved
            val selectItemsState = viewModel.state.value as WooPosRefundState.Content
            assertThat(selectItemsState.refundReason).isEqualTo("Customer changed mind")
            assertThat(selectItemsState.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)

            // WHEN - Navigate forward to ReviewRefund again
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)

            // THEN - Reason is still preserved
            val reviewStateAgain = viewModel.state.value as WooPosRefundState.Content
            assertThat(reviewStateAgain.refundReason).isEqualTo("Customer changed mind")
            assertThat(reviewStateAgain.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
        }

    @Test
    fun `given content state at ReviewRefund step, when BackToSelectItemsClicked event, then step changes to SelectItems`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            val reviewState = viewModel.state.value as WooPosRefundState.Content
            assertThat(reviewState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.BackToSelectItemsClicked)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
        }

    @Test
    fun `given content state at ReviewRefund step, when RefundFlowDismissed event, then the step stays on screen`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            val reviewState = viewModel.state.value as WooPosRefundState.Content
            assertThat(reviewState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(reviewState)
        }

    @Test
    fun `given content state at SelectItems step, when RefundFlowDismissed event, then the step stays on screen`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)

            // THEN
            assertThat(viewModel.state.value).isEqualTo(initialState)
        }

    @Test
    fun `given non-content state, when onUIEvent called, then state remains unchanged`() = runTest {
        // GIVEN
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(
            Result.failure(Exception("Network error"))
        )

        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        val errorState = viewModel.state.value
        assertThat(errorState).isInstanceOf(WooPosRefundState.Error::class.java)

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)

        // THEN
        assertThat(viewModel.state.value).isEqualTo(errorState)
    }

    @Test
    fun `given content state at ReviewRefund step, when ContinueToConfirmRefundClicked event, then step changes to ConfirmRefund`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            val reviewState = viewModel.state.value as WooPosRefundState.Content
            assertThat(reviewState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ConfirmRefund)
        }

    @Test
    fun `given content state at ReviewRefund step, when OnRefundConfirmed event, then no refund is submitted`() =
        runTest {
            // GIVEN
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor, never()).submit(any())
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
        }

    @Test
    fun `given content state at ConfirmRefund step, when ConfirmationDismissed event, then step changes to ReviewRefund`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            val confirmState = viewModel.state.value as WooPosRefundState.Content
            assertThat(confirmState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ConfirmRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ConfirmationDismissed)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
        }

    @Test
    fun `given content state at ConfirmRefund step, when RefundFlowDismissed event, then the step stays on screen`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            val confirmState = viewModel.state.value as WooPosRefundState.Content
            assertThat(confirmState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ConfirmRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(confirmState)
        }

    @Test
    fun `given valid refund request, when refund confirmed, then state transitions through Processing to RefundSuccess`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val finalState = viewModel.state.value
            assertThat(finalState).isInstanceOf(WooPosRefundState.RefundSuccess::class.java)

            val successState = finalState as WooPosRefundState.RefundSuccess
            assertThat(successState.orderId).isEqualTo(testOrderId)
            assertThat(successState.orderNumber).isEqualTo("#456")
        }

    @Test
    fun `given a submitted refund, when Cashier unlocks, then the original result survives and retry needs approval`() =
        runTest {
            val completion = CompletableDeferred<WooPosRefundSubmissionState>()
            val approval = WooPosAccessSession.ApprovalScope(1, 0)
            sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
            whenever(accessSession.approvalScope()).thenReturn(approval)
            whenever(accessSession.isEnabled).thenReturn(true)
            coordinator.approveRefund(testOrderId, accessSession)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flow {
                    emit(WooPosRefundSubmissionState.WaitingForCard())
                    emit(completion.await())
                }
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
            whenever(accessSession.approvalScope()).thenReturn(null)
            assertThat(viewModel.onDismissRequest()).isFalse()

            sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER)
            whenever(accessSession.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
            whenever(accessSession.allows(WooPosCapability.ISSUE_REFUNDS)).thenReturn(false)
            assertThat(viewModel.onDismissRequest()).isFalse()
            viewModel.onUIEvent(WooPosRefundUIEvent.BackFromReaderClicked)

            completion.complete(WooPosRefundSubmissionState.Success)
            advanceUntilIdle()

            assertThat((viewModel.state.value as WooPosRefundState.RefundSuccess).orderId).isEqualTo(testOrderId)
            assertThat(viewModel.onDismissRequest()).isTrue()
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
            advanceUntilIdle()
            verify(refundSubmissionProcessor).submit(argThat { orderId == testOrderId })
        }

    @Test
    fun `given Cashier unlocks during a refund, when an error appears, then it can be dismissed immediately`() = runTest {
        // GIVEN
        val completion = CompletableDeferred<WooPosRefundSubmissionState>()
        val finishTracking = CompletableDeferred<Unit>()
        sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
        whenever(accessSession.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 0))
        whenever(accessSession.isEnabled).thenReturn(true)
        coordinator.approveRefund(testOrderId, accessSession)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flow {
                emit(WooPosRefundSubmissionState.WaitingForCard())
                emit(completion.await())
            }
        )
        whenever(analyticsTracker.track(any())).doSuspendableAnswer {
            if (it.getArgument<Any>(0) is WooPosAnalyticsEvent.Event.RefundProcessingFailed) finishTracking.await()
        }
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()

        // WHEN
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER)
        whenever(accessSession.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
        whenever(accessSession.allows(WooPosCapability.ISSUE_REFUNDS)).thenReturn(false)
        completion.complete(WooPosRefundSubmissionState.Failure("Reader failed"))
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.Error::class.java)
        assertThat(viewModel.onDismissRequest()).isTrue()
        finishTracking.complete(Unit)
    }

    @Test
    fun `given a failed refund still finishing, when Retry is tapped twice, then one new attempt starts`() = runTest {
        // GIVEN
        val finishTracking = CompletableDeferred<Unit>()
        whenever(analyticsTracker.track(any())).doSuspendableAnswer {
            if (it.getArgument<Any>(0) is WooPosAnalyticsEvent.Event.RefundProcessingFailed) finishTracking.await()
        }
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundSubmissionProcessor.submit(any()))
            .thenReturn(flowOf(WooPosRefundSubmissionState.Failure("Reader failed", canRetry = true)))
            .thenReturn(flowOf(WooPosRefundSubmissionState.Success))
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
        viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
        advanceUntilIdle()

        // THEN
        verify(refundSubmissionProcessor).submit(any())
        finishTracking.complete(Unit)
        advanceUntilIdle()
        verify(refundSubmissionProcessor, times(2)).submit(argThat { orderId == testOrderId })
        assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.RefundSuccess::class.java)
    }

    @Test
    fun `given an uncertain refund, when reopening its order, then retry is unavailable`() = runTest {
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flowOf(WooPosRefundSubmissionState.Failure("Check order", outcomeUnconfirmed = true))
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
        viewModel.viewModelScope.cancel()
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        val error = viewModel.state.value as WooPosRefundState.Error
        assertThat(error.recovery).isEqualTo(WooPosRefundState.Recovery.None)
    }

    @Test
    fun `given interac refund requires reader connection, when reader connects, then refund resumes`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(WooPosRefundSubmissionState.ReaderConnectionRequired),
                flowOf(
                    WooPosRefundSubmissionState.PreparingReader,
                    WooPosRefundSubmissionState.Success
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            val waitingState = viewModel.state.value as WooPosRefundState.Content
            assertThat(waitingState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReaderDisconnected)

            readerStatus.value = CardReaderStatus.Connected(mock())
            advanceUntilIdle()

            verify(refundSubmissionProcessor, times(2)).submit(any())
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.RefundSuccess::class.java)
        }

    @Test
    fun `given a refund waiting for a reader, when the same order is approved after a lock, then reconnect does not submit it`() =
        runTest {
            sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
            whenever(accessSession.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 0))
            coordinator.approveRefund(testOrderId, accessSession)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(WooPosRefundSubmissionState.ReaderConnectionRequired),
                flowOf(WooPosRefundSubmissionState.Success)
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()
            assertThat((viewModel.state.value as WooPosRefundState.Content).step)
                .isEqualTo(WooPosRefundState.Content.RefundStep.ReaderDisconnected)

            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
            whenever(accessSession.approvalScope()).thenReturn(null)
            sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER)
            whenever(accessSession.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
            coordinator.approveRefund(testOrderId, accessSession)
            readerStatus.value = CardReaderStatus.Connected(mock())
            advanceUntilIdle()

            verify(refundSubmissionProcessor).submit(any())
        }

    @Test
    fun `given interac refund requires reader connection, when going back, then pending refund is cleared`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(WooPosRefundSubmissionState.ReaderConnectionRequired)
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            val disconnectedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(disconnectedState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReaderDisconnected)

            viewModel.onUIEvent(WooPosRefundUIEvent.BackFromReaderClicked)
            readerStatus.value = CardReaderStatus.Connected(mock())
            advanceUntilIdle()

            val reviewState = viewModel.state.value as WooPosRefundState.Content
            assertThat(reviewState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)
            verify(refundSubmissionProcessor, times(1)).submit(any())
        }

    @Test
    fun `given reader asks to remove card, when dismiss requested, then dismissal is blocked`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.WaitingForCard(
                        cardReaderHint = R.string.card_reader_payment_remove_card_prompt,
                        isDismissBlocked = true,
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            val state = viewModel.state.value as WooPosRefundState.Content
            assertThat(state.step).isEqualTo(
                WooPosRefundState.Content.RefundStep.ReadyForRefund(
                    cardReaderHint = R.string.card_reader_payment_remove_card_prompt,
                    isDismissBlocked = true,
                )
            )
            assertThat(viewModel.onDismissRequest()).isFalse()
        }

    @Test
    fun `given valid refund request without reason, when refund confirmed, then processor receives empty reason`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN — Continue resolves the totals (locally, via the legacy flow) before confirming.
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor).submit(
                argThat {
                    orderId == testOrderId &&
                        refundAmount.compareTo(BigDecimal("22.00")) == 0 &&
                        refundReason == "" &&
                        refundItems == groupedItems
                }
            )
        }

    @Test
    fun `given valid refund request with reason, when refund confirmed, then processor receives provided reason`() =
        runTest {
            // GIVEN
            val testReason = "Customer bought wrong item"
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged(testReason))
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor).submit(
                argThat {
                    orderId == testOrderId &&
                        refundAmount.compareTo(BigDecimal("22.00")) == 0 &&
                        refundReason == testReason &&
                        refundItems == groupedItems
                }
            )
        }

    @Test
    fun `given already processing refund, when refund confirmed again, then duplicate request is ignored`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed) // duplicate request
            advanceUntilIdle()

            // THEN - verify only called once despite two events
            verify(refundSubmissionProcessor).submit(any())
        }

    @Test
    fun `given content state not at Processing step, when dismiss requested, then dismissal is allowed`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)

            // WHEN
            val canDismiss = viewModel.onDismissRequest()

            // THEN
            assertThat(canDismiss).isTrue()
        }

    @Test
    fun `given all items selected initially, when item deselected, then selectedItemIds and count updated`() =
        runTest {
            // GIVEN
            val orderWithTwoItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(itemId = 2L, productId = 20L, price = BigDecimal("20.00"), tax = BigDecimal("2.00"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithTwoItems))
            whenever(retrieveOrderRefunds.invoke(eq(orderWithTwoItems), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.selectedItemIds).containsExactlyInAnyOrder(item1.uniqueId, item2.uniqueId)
            assertThat(initialState.itemsCount).isEqualTo(2)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item1.uniqueId))

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.selectedItemIds).containsExactly(item2.uniqueId)
            assertThat(updatedState.itemsCount).isEqualTo(1)
            assertThat(updatedState.allItemsSelected).isFalse()
        }

    @Test
    fun `given item not selected, when item selected, then selectedItemIds and count updated`() =
        runTest {
            // GIVEN
            val orderWithTwoItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(itemId = 2L, productId = 20L, price = BigDecimal("20.00"), tax = BigDecimal("2.00"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithTwoItems))
            whenever(retrieveOrderRefunds.invoke(eq(orderWithTwoItems), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item1.uniqueId))

            val stateBeforeSelect = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateBeforeSelect.selectedItemIds).containsExactly(item2.uniqueId)
            assertThat(stateBeforeSelect.itemsCount).isEqualTo(1)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item1.uniqueId))

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.selectedItemIds).containsExactlyInAnyOrder(item1.uniqueId, item2.uniqueId)
            assertThat(updatedState.itemsCount).isEqualTo(2)
            assertThat(updatedState.allItemsSelected).isTrue()
        }

    @Test
    fun `given all items selected, when select all toggled, then all items deselected and totals become zero`() =
        runTest {
            // GIVEN
            val orderWithTwoItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(itemId = 2L, productId = 20L, price = BigDecimal("20.00"), tax = BigDecimal("2.00"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithTwoItems))
            whenever(retrieveOrderRefunds.invoke(eq(orderWithTwoItems), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.selectedItemIds).hasSize(2)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.selectedItemIds).isEmpty()
            assertThat(updatedState.itemsCount).isEqualTo(0)
            assertThat(updatedState.subtotal).isEqualByComparingTo(BigDecimal("0.00"))
            assertThat(updatedState.taxes).isEqualByComparingTo(BigDecimal("0.00"))
            assertThat(updatedState.total).isEqualByComparingTo(BigDecimal("0.00"))
        }

    @Test
    fun `given no items selected, when select all toggled, then all items selected`() =
        runTest {
            // GIVEN
            val orderWithTwoItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(itemId = 2L, productId = 20L, price = BigDecimal("20.00"), tax = BigDecimal("2.00"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithTwoItems))
            whenever(retrieveOrderRefunds.invoke(eq(orderWithTwoItems), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)

            val stateBeforeToggle = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateBeforeToggle.selectedItemIds).isEmpty()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.selectedItemIds).containsExactlyInAnyOrder(item1.uniqueId, item2.uniqueId)
            assertThat(updatedState.itemsCount).isEqualTo(2)
            assertThat(updatedState.allItemsSelected).isTrue()
        }

    @Test
    fun `given some items selected, when select all toggled, then all items selected`() =
        runTest {
            // GIVEN
            val orderWithThreeItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(
                        itemId = 2L,
                        productId = 20L,
                        price = BigDecimal("20.00"),
                        tax = BigDecimal("2.00")
                    ),
                    createOrderItem(itemId = 3L, productId = 30L, price = BigDecimal("15.00"), tax = BigDecimal("1.50"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val item3 = createRefundableItem(
                orderItemId = 3L,
                productId = 30L,
                unitPrice = BigDecimal("15.00"),
                unitTax = BigDecimal("1.50"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2, item3)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithThreeItems))
            whenever(
                retrieveOrderRefunds.invoke(eq(orderWithThreeItems), any())
            ).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item2.uniqueId))

            val stateBeforeToggle = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateBeforeToggle.selectedItemIds).containsExactlyInAnyOrder(item1.uniqueId, item3.uniqueId)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.selectedItemIds).containsExactlyInAnyOrder(
                item1.uniqueId,
                item2.uniqueId,
                item3.uniqueId
            )
        }

    @Test
    fun `given at ConfirmRefund step, when select all toggled, then step is preserved`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(
                createRefundableItem(
                    orderItemId = 1L,
                    unitPrice = BigDecimal("10.00"),
                    unitTax = BigDecimal("1.00"),
                    rowIndex = 0
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)

            val stateBeforeToggle = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateBeforeToggle.step).isEqualTo(WooPosRefundState.Content.RefundStep.ConfirmRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ConfirmRefund)
        }

    @Test
    fun `given multiple items with same orderItemId but different rowIndex, when one deselected, then only that unit deselected`() =
        runTest {
            // GIVEN
            val orderWithThreeUnits = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        quantity = 3f,
                        tax = BigDecimal("1.00")
                    )
                )
            )

            val item1Unit1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item1Unit2 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 1
            )
            val item1Unit3 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 2
            )
            val refundableItems = listOf(item1Unit1, item1Unit2, item1Unit3)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithThreeUnits))
            whenever(
                retrieveOrderRefunds.invoke(eq(orderWithThreeUnits), any())
            ).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            val initialState = viewModel.state.value as WooPosRefundState.Content
            assertThat(initialState.selectedItemIds).hasSize(3)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item1Unit2.uniqueId))

            // THEN
            val updatedState = viewModel.state.value as WooPosRefundState.Content
            assertThat(updatedState.selectedItemIds).containsExactlyInAnyOrder(
                item1Unit1.uniqueId,
                item1Unit3.uniqueId
            )
            assertThat(updatedState.itemsCount).isEqualTo(2)
        }

    @Suppress("LongMethod")
    @Test
    fun `given partial selection of items, when refund confirmed, then only selected items are refunded`() =
        runTest {
            // GIVEN
            val orderWithThreeItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(
                        itemId = 2L,
                        productId = 20L,
                        price = BigDecimal("20.00"),
                        tax = BigDecimal("2.00")
                    ),
                    createOrderItem(itemId = 3L, productId = 30L, price = BigDecimal("15.00"), tax = BigDecimal("1.50"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val item3 = createRefundableItem(
                orderItemId = 3L,
                productId = 30L,
                unitPrice = BigDecimal("15.00"),
                unitTax = BigDecimal("1.50"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2, item3)
            val selectedItems = listOf(item1, item3)

            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("10.00"),
                    refundTax = emptyList()
                ),
                RefundRequestItem(
                    itemId = 3L,
                    quantity = 1,
                    refundTotal = BigDecimal("15.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithThreeItems))
            whenever(
                retrieveOrderRefunds.invoke(eq(orderWithThreeItems), any())
            ).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(
                groupRefundItems.invoke(eq(selectedItems), eq(orderWithThreeItems), any())
            ).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item2.uniqueId))

            val stateBeforeConfirm = viewModel.state.value as WooPosRefundState.Content
            assertThat(stateBeforeConfirm.selectedItemIds).containsExactlyInAnyOrder(item1.uniqueId, item3.uniqueId)

            // WHEN — Continue resolves the totals (locally, via the legacy flow) before confirming.
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(groupRefundItems).invoke(eq(selectedItems), eq(orderWithThreeItems), any())
            verify(refundSubmissionProcessor).submit(
                argThat {
                    orderId == testOrderId &&
                        refundAmount.compareTo(BigDecimal("27.50")) == 0 &&
                        refundReason == "" &&
                        refundItems == groupedItems
                }
            )
        }

    @Test
    fun `given content state created, when init completes, then refund flow started event tracked`() = runTest {
        val refundableItems = listOf(testRefundableItem)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()

        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.RefundFlowStarted)
    }

    @Test
    fun `given all items selected, when select all toggled to deselect, then refund select all tapped event tracked with deselected action`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat { this is WooPosAnalyticsEvent.Event.RefundSelectAllTapped && action == "deselected" }
            )
        }

    @Test
    fun `given no items selected, when select all toggled to select, then refund select all tapped event tracked with selected action`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.SelectAllToggled)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat { this is WooPosAnalyticsEvent.Event.RefundSelectAllTapped && action == "selected" }
            )
        }

    @Test
    fun `given all items selected, when refund confirmed, then refund confirm tapped event tracked with full refund type and no reason`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat {
                    this is WooPosAnalyticsEvent.Event.RefundConfirmTapped &&
                        refundType == "full" && !hasReason
                }
            )
        }

    @Test
    @Suppress("LongMethod")
    fun `given partial refund with reason, when confirmed, then tracks event`() =
        runTest {
            val orderWithTwoItems = testOrder.copy(
                items = listOf(
                    createOrderItem(
                        itemId = 1L,
                        productId = 10L,
                        price = BigDecimal("10.00"),
                        tax = BigDecimal("1.00")
                    ),
                    createOrderItem(itemId = 2L, productId = 20L, price = BigDecimal("20.00"), tax = BigDecimal("2.00"))
                )
            )

            val item1 = createRefundableItem(
                orderItemId = 1L,
                productId = 10L,
                unitPrice = BigDecimal("10.00"),
                unitTax = BigDecimal("1.00"),
                rowIndex = 0
            )
            val item2 = createRefundableItem(
                orderItemId = 2L,
                productId = 20L,
                unitPrice = BigDecimal("20.00"),
                unitTax = BigDecimal("2.00"),
                rowIndex = 0
            )
            val refundableItems = listOf(item1, item2)
            val selectedItems = listOf(item1)

            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("10.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithTwoItems))
            whenever(retrieveOrderRefunds.invoke(eq(orderWithTwoItems), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(selectedItems), eq(orderWithTwoItems), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(item2.uniqueId))
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged("Customer request"))
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat {
                    this is WooPosAnalyticsEvent.Event.RefundConfirmTapped &&
                        refundType == "partial" && hasReason
                }
            )
        }

    @Test
    fun `given refund confirmed, when processing starts, then refund processing started event tracked`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.RefundProcessingStarted(RefundFlow.LOCAL))
        }

    @Test
    fun `given refund processing succeeds, when API call completes, then refund processing success event tracked`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.RefundProcessingSuccess(RefundFlow.LOCAL))
        }

    @Test
    fun `given refund processing fails, when API call completes, then refund processing failed event tracked`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Processing,
                    WooPosRefundSubmissionState.Failure("Refund failed")
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingFailed(
                    refundFlow = RefundFlow.LOCAL,
                    apiErrorCode = null,
                )
            )
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given server-computed refund succeeds, when API call completes, then events report the server flow`() =
        runTest {
            // GIVEN
            serverRefundAvailabilityCache.markAvailable(testSite.localId().value, MIN_VERSION)
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.ServerCalculated(
                    refundPreview(subtotal = "20.00", tax = "2.00", total = "22.00", maxRefundable = "22.00")
                )
            )
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingStarted(RefundFlow.SERVER_COMPUTED)
            )
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingSuccess(RefundFlow.SERVER_COMPUTED)
            )
        }

    @Test
    fun `given server-computed refund is rejected, when API call completes, then the failure reports the server flow`() =
        runTest {
            // GIVEN
            serverRefundAvailabilityCache.markAvailable(testSite.localId().value, MIN_VERSION)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.ServerCalculated(
                    refundPreview(subtotal = "20.00", tax = "2.00", total = "22.00", maxRefundable = "22.00")
                )
            )
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "Something went wrong",
                        apiErrorCode = "woocommerce_rest_gateway_refund_rejected",
                    )
                )
            )
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN rejection rates stay comparable between the two flows
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingFailed(
                    refundFlow = RefundFlow.SERVER_COMPUTED,
                    apiErrorCode = "woocommerce_rest_gateway_refund_rejected",
                )
            )
        }

    @Test
    fun `given a server-computed refund awaits the reader, when availability flips, then success reports the sent flow`() =
        runTest {
            // GIVEN
            serverRefundAvailabilityCache.markAvailable(testSite.localId().value, MIN_VERSION)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.ServerCalculated(
                    refundPreview(subtotal = "20.00", tax = "2.00", total = "22.00", maxRefundable = "22.00")
                )
            )
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(WooPosRefundSubmissionState.ReaderConnectionRequired),
                flowOf(WooPosRefundSubmissionState.Success)
            )
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            val waitingState = viewModel.state.value as WooPosRefundState.Content
            assertThat(waitingState.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReaderDisconnected)

            // WHEN the verdict flips while the cashier connects the reader
            serverRefundAvailabilityCache.markUnavailable(testSite.localId().value, MIN_VERSION)
            readerStatus.value = CardReaderStatus.Connected(mock())
            advanceUntilIdle()

            // THEN the flow reported is the one the stored request was built on, not the current verdict
            verify(refundSubmissionProcessor, times(2)).submit(any())
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingSuccess(RefundFlow.SERVER_COMPUTED)
            )
        }

    @Test
    fun `given server totals but no currency settings, when refund is confirmed, then a precondition failure is tracked`() =
        runTest {
            // GIVEN a server-computed preview, so the local currency settings were never fetched
            serverRefundAvailabilityCache.markAvailable(testSite.localId().value, MIN_VERSION)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.ServerCalculated(
                    refundPreview(subtotal = "20.00", tax = "2.00", total = "22.00", maxRefundable = "22.00")
                )
            )
            whenever(wooCommerceStore.getSiteSettings(testSite)).thenReturn(null)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // WHEN the verdict flips, so submission falls back to a local request it cannot build
            serverRefundAvailabilityCache.markUnavailable(testSite.localId().value, MIN_VERSION)
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN the started event has a terminal event to pair with
            verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.RefundProcessingStarted(RefundFlow.LOCAL))
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingPreconditionFailed(
                    refundFlow = RefundFlow.LOCAL,
                    reason = RefundPreconditionReason.CURRENCY_SETTINGS_UNAVAILABLE,
                )
            )
            verify(refundSubmissionProcessor, never()).submit(any())
        }

    @Test
    fun `given backend notification fails after terminal refund succeeds, when API call completes, then error is not retryable`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.ProcessingReaderRefund,
                    WooPosRefundSubmissionState.NotifyingStore,
                    WooPosRefundSubmissionState.Failure(
                        message = "Backend failed",
                        retryBackendNotificationOnly = true,
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.message).isEqualTo("The card was refunded, but your store wasn't updated.")
            assertThat(errorState.errorType).isEqualTo(WooPosRefundState.Error.ErrorType.StoreNotUpdated)
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given the card was refunded, when the store rejects with a mapped code, then only the store update can be retried`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.ProcessingReaderRefund,
                    WooPosRefundSubmissionState.NotifyingStore,
                    WooPosRefundSubmissionState.Failure(
                        message = "One of the selected items has already been fully refunded.",
                        retryBackendNotificationOnly = true,
                        apiErrorCode = "woocommerce_rest_line_item_already_refunded",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.errorType).isEqualTo(WooPosRefundState.Error.ErrorType.StoreNotUpdated)
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given the card was refunded, when the store reports the order is not refundable, then the cashier is told the store was not updated`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.ProcessingReaderRefund,
                    WooPosRefundSubmissionState.NotifyingStore,
                    WooPosRefundSubmissionState.Failure(
                        message = "This order can no longer be refunded.",
                        retryBackendNotificationOnly = true,
                        apiErrorCode = "woocommerce_rest_order_not_refundable",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.message).isEqualTo("The card was refunded, but your store wasn't updated.")
            assertThat(errorState.errorType).isEqualTo(WooPosRefundState.Error.ErrorType.StoreNotUpdated)
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given the store refunded the payment but failed to update the order, when refunding, then only back to order is offered`() =
        runTest {
            // GIVEN
            givenRefundSentOrderUpdateFailed()
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.title)
                .isEqualTo(R.string.woopos_refund_error_refund_sent_order_update_failed_title)
            assertThat(errorState.message).isEqualTo(REFUND_SENT_ORDER_UPDATE_FAILED_MESSAGE)
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.None)
        }

    @Test
    fun `given a refund processing error is shown, when the refund flow opens again, then the error stays`() =
        runTest {
            // GIVEN
            givenRefundSentOrderUpdateFailed()
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()
            val errorState = viewModel.state.value

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(errorState)
        }

    private suspend fun givenRefundSentOrderUpdateFailed() {
        val refundableItems = listOf(testRefundableItem)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
        whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(
            listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )
        )
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flowOf(
                WooPosRefundSubmissionState.Processing,
                WooPosRefundSubmissionState.Failure(
                    message = REFUND_SENT_ORDER_UPDATE_FAILED_MESSAGE,
                    apiErrorCode = "woocommerce_refund_post_payment_error",
                )
            )
        )
    }

    @Test
    fun `given the card was refunded, when the failure claims to be retryable, then only the store update can be retried`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.ProcessingReaderRefund,
                    WooPosRefundSubmissionState.NotifyingStore,
                    WooPosRefundSubmissionState.Failure(
                        message = "Backend failed",
                        retryBackendNotificationOnly = true,
                        canRetry = true,
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.errorType).isEqualTo(WooPosRefundState.Error.ErrorType.StoreNotUpdated)
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given the store returns an error code, when the refund fails, then the code is tracked`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "Something went wrong",
                        apiErrorCode = "woocommerce_rest_gateway_refund_rejected",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.RefundProcessingFailed(
                    refundFlow = RefundFlow.LOCAL,
                    apiErrorCode = "woocommerce_rest_gateway_refund_rejected",
                )
            )
        }

    @Test
    fun `given refund rejected with a mapped error code, when it fails, then error offers an item reload`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "Already refunded",
                        apiErrorCode = "woocommerce_rest_line_item_already_refunded",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.RefreshItems)
        }

    @Test
    fun `given refund fails with an unmapped error code, when it fails, then error stays retryable`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "Timeout",
                        apiErrorCode = "woocommerce_rest_invalid_line_item",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val errorState = viewModel.state.value as WooPosRefundState.Error
            assertThat(errorState.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given refund rejected as order not refundable, when it fails, then the terminal state is shown`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "This order can't be refunded.",
                        apiErrorCode = "woocommerce_rest_order_not_refundable",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(WooPosRefundState.NoRefundableItems)
        }

    @Test
    fun `given preview rejected as order not refundable, when continue clicked, then the terminal state is shown`() =
        runTest {
            // GIVEN
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.Error(WooPosRefundApiError.OrderNotRefundable)
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(WooPosRefundState.NoRefundableItems)
        }

    @Test
    fun `given a rejection offering a reload, when items are refreshed, then the selection is cleared`() =
        runTest {
            // GIVEN
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 2,
                    refundTotal = BigDecimal("40.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            // The store refunded one of the two units, so the reload returns a shorter list.
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "One of the selected items has already been fully refunded.",
                        apiErrorCode = "woocommerce_rest_line_item_already_refunded",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            assertThat(content.refundableItems).isEqualTo(listOf(firstUnit))
            assertThat(content.selectedItemIds).isEmpty()
            assertThat(content.itemsCount).isEqualTo(0)
            assertThat(content.previewFailure).isNull()
            verify(analyticsTracker, times(1)).track(WooPosAnalyticsEvent.Event.RefundFlowStarted)
        }

    @Test
    fun `given the whole selection was refunded elsewhere, when items are refreshed, then nothing is selected`() =
        runTest {
            // GIVEN
            val selectedUnit = testRefundableItem.copy(rowIndex = 0)
            val otherItem = testRefundableItem.copy(orderItemId = 2L, name = "Other product", rowIndex = 0)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(selectedUnit), listOf(otherItem))
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "One of the selected items has already been fully refunded.",
                        apiErrorCode = "woocommerce_rest_line_item_already_refunded",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.refundableItems).isEqualTo(listOf(otherItem))
            assertThat(content.selectedItemIds).isEmpty()
            assertThat(content.itemsCount).isEqualTo(0)
            assertThat(content.allItemsSelected).isFalse()
        }

    @Test
    fun `given nothing refundable is left, when items are refreshed, then the terminal state is shown`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems, emptyList())
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "The selected quantity is more than what's left to refund.",
                        apiErrorCode = "woocommerce_rest_quantity_exceeds_refundable",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            assertThat(viewModel.state.value).isEqualTo(WooPosRefundState.NoRefundableItems)
        }

    @Test
    fun `given a rejected preview offering a reload, when items are refreshed, then the reloaded items are shown`() =
        runTest {
            // GIVEN
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.Error(WooPosRefundApiError.QuantityExceedsRefundable)
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            assertThat(content.refundableItems).isEqualTo(listOf(firstUnit))
            assertThat(content.previewFailure).isNull()
        }

    @Test
    fun `given the reloaded list is unchanged, when items are refreshed, then the selection is cleared`() =
        runTest {
            // GIVEN — an order-level rejection, so the reloaded list is the same as before.
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 2,
                    refundTotal = BigDecimal("40.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(firstUnit, secondUnit))
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "The refund amount is more than what's left to refund.",
                        apiErrorCode = "woocommerce_rest_refund_exceeds_remaining",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.refundableItems).isEqualTo(listOf(firstUnit, secondUnit))
            assertThat(content.selectedItemIds).isEmpty()
            assertThat(content.allItemsSelected).isFalse()
        }

    @Test
    fun `given the reload failed, when load is retried, then the selection is cleared and one flow start is tracked`() =
        runTest {
            // GIVEN
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 2,
                    refundTotal = BigDecimal("40.00"),
                    refundTax = emptyList()
                )
            )

            // The reload fails, the retry that follows it succeeds.
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(
                Result.success(testOrder),
                Result.failure(Exception("Failed to refresh order")),
                Result.success(testOrder),
            )
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "The selected quantity is more than what's left to refund.",
                        apiErrorCode = "woocommerce_rest_quantity_exceeds_refundable",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.Error::class.java)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryLoadRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.refundableItems).isEqualTo(listOf(firstUnit))
            assertThat(content.selectedItemIds).isEmpty()
            verify(analyticsTracker, times(1)).track(WooPosAnalyticsEvent.Event.RefundFlowStarted)
        }

    @Test
    fun `given the reload after a create rejection failed, when load is retried, then the refund reason is kept`() =
        runTest {
            // GIVEN
            val testReason = "Damaged box"
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 2,
                    refundTotal = BigDecimal("40.00"),
                    refundTax = emptyList()
                )
            )

            // The reload fails, the retry that follows it succeeds.
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(
                Result.success(testOrder),
                Result.failure(Exception("Failed to refresh order")),
                Result.success(testOrder),
            )
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "The selected quantity is more than what's left to refund.",
                        apiErrorCode = "woocommerce_rest_quantity_exceeds_refundable",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged(testReason))
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.Error::class.java)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryLoadRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.refundReason).isEqualTo(testReason)
            assertThat(content.selectedItemIds).isEmpty()
        }

    @Test
    fun `given the reload after a preview rejection failed, when load is retried, then the refund reason is kept`() =
        runTest {
            // GIVEN — the rejection comes from the preview, so no refund was submitted yet.
            val testReason = "Damaged box"
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)

            // The reload fails, the retry that follows it succeeds.
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(
                Result.success(testOrder),
                Result.failure(Exception("Failed to refresh order")),
                Result.success(testOrder),
            )
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.Error(WooPosRefundApiError.QuantityExceedsRefundable)
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged(testReason))
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.Error::class.java)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryLoadRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.refundReason).isEqualTo(testReason)
            assertThat(content.selectedItemIds).isEmpty()
        }

    @Test
    fun `given the flow was dismissed, when more events arrive, then no refund is sent and the abort is tracked once`() =
        runTest {
            // GIVEN
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor, never()).submit(any())
            verify(analyticsTracker).track(argThat { this is WooPosAnalyticsEvent.Event.RefundFlowAborted })
        }

    @Test
    fun `given a retry waits for the previous attempt, when the flow is dismissed, then the retry is not sent`() =
        runTest {
            // GIVEN
            val finishTracking = CompletableDeferred<Unit>()
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            whenever(refundSubmissionProcessor.submit(any()))
                .thenReturn(flowOf(WooPosRefundSubmissionState.Failure("Declined")))
            whenever(analyticsTracker.track(any())).doSuspendableAnswer {
                if (it.getArgument<Any>(0) is WooPosAnalyticsEvent.Event.RefundProcessingFailed) finishTracking.await()
            }
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
            runCurrent()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            finishTracking.complete(Unit)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor).submit(any())
        }

    @Test
    fun `given an approved refund, when POS locks before it is submitted, then the refund retires`() = runTest {
        // GIVEN
        val changes = protectSession()
        coordinator.approveRefund(testOrderId, accessSession)
        viewModel = createViewModel()
        val retirement = launch { viewModel.awaitRetirement() }
        runCurrent()
        assertThat(retirement.isCompleted).isFalse()

        // WHEN
        whenever(accessSession.approvalScope()).thenReturn(null)
        changes.emit(Unit)
        runCurrent()

        // THEN
        assertThat(retirement.isCompleted).isTrue()
        assertThat(coordinator.approvedRefund).isNull()
    }

    @Test
    fun `given a submitted refund, when POS locks, then the refund does not retire`() = runTest {
        // GIVEN
        val changes = protectSession()
        coordinator.approveRefund(testOrderId, accessSession)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flow {
                emit(WooPosRefundSubmissionState.Processing)
                awaitCancellation()
            }
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        val retirement = launch { viewModel.awaitRetirement() }
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()

        // WHEN
        whenever(accessSession.approvalScope()).thenReturn(null)
        changes.emit(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(retirement.isCompleted).isFalse()
        retirement.cancel()
    }

    @Test
    fun `given a protected session, when the refund is restored without an approval, then it retires`() = runTest {
        // GIVEN
        protectSession()
        viewModel = createViewModel()

        // WHEN
        val retirement = launch { viewModel.awaitRetirement() }
        runCurrent()

        // THEN
        assertThat(retirement.isCompleted).isTrue()
    }

    @Test
    fun `given PIN protection is off, when the refund is restored, then it does not retire`() = runTest {
        // GIVEN
        whenever(accessSession.approvalScopeChanges).thenReturn(flowOf(Unit))
        viewModel = createViewModel()

        // WHEN
        val retirement = launch { viewModel.awaitRetirement() }
        runCurrent()

        // THEN
        assertThat(retirement.isCompleted).isFalse()
        retirement.cancel()
    }

    @Test
    fun `given the same order was approved again, when the old refund is dismissed, then the new approval stays`() =
        runTest {
            // GIVEN
            protectSession()
            coordinator.approveRefund(testOrderId, accessSession)
            viewModel = createViewModel()
            coordinator.approveRefund(testOrderId, accessSession)
            val newApproval = coordinator.approvedRefund

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)

            // THEN
            assertThat(newApproval).isNotNull()
            assertThat(coordinator.approvedRefund).isSameAs(newApproval)
        }

    @Test
    fun `given the same order was approved again, when the old refund is confirmed, then it is not sent`() = runTest {
        // GIVEN
        protectSession()
        coordinator.approveRefund(testOrderId, accessSession)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        coordinator.approveRefund(testOrderId, accessSession)

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()

        // THEN
        verify(refundSubmissionProcessor, never()).submit(any())
    }

    @Test
    fun `given the review step, when a late item tap arrives from the selection step, then the selection is kept`() =
        runTest {
            // GIVEN
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()
            val review = viewModel.state.value as WooPosRefundState.Content
            assertThat(review.step).isEqualTo(WooPosRefundState.Content.RefundStep.ReviewRefund)

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ItemSelectionToggled(testRefundableItem.uniqueId))

            // THEN
            assertThat(viewModel.state.value).isEqualTo(review)
        }

    @Test
    fun `given a reader is required, when the closing dialog is dismissed, then the reader step stays`() = runTest {
        // GIVEN
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flowOf(WooPosRefundSubmissionState.ReaderConnectionRequired)
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ConfirmationDismissed)

        // THEN
        assertThat((viewModel.state.value as WooPosRefundState.Content).step)
            .isEqualTo(WooPosRefundState.Content.RefundStep.ReaderDisconnected)
    }

    @Test
    fun `given a refund is processing, when the dialog is dismissed, then it still can not be dismissed`() = runTest {
        // GIVEN
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
        whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
        whenever(refundSubmissionProcessor.submit(any())).thenReturn(
            flow {
                emit(WooPosRefundSubmissionState.Processing)
                awaitCancellation()
            }
        )
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
        viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
        advanceUntilIdle()

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.ConfirmationDismissed)

        // THEN
        assertThat((viewModel.state.value as WooPosRefundState.Content).step)
            .isEqualTo(WooPosRefundState.Content.RefundStep.Processing)
        assertThat(viewModel.onDismissRequest()).isFalse()
    }

    private suspend fun protectSession(): MutableSharedFlow<Unit> {
        sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
        whenever(accessSession.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 0))
        val changes = MutableSharedFlow<Unit>(replay = 1)
        changes.emit(Unit)
        whenever(accessSession.approvalScopeChanges).thenReturn(changes)
        return changes
    }

    @Test
    fun `given a create rejection offering a reload, when items are refreshed, then the refund reason is kept`() =
        runTest {
            // GIVEN
            val testReason = "Damaged box"
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 2,
                    refundTotal = BigDecimal("40.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            // The store refunded one of the two units, so the reload returns a shorter list.
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(groupRefundItems.invoke(any(), eq(testOrder), any())).thenReturn(groupedItems)
            whenever(refundSubmissionProcessor.submit(any())).thenReturn(
                flowOf(
                    WooPosRefundSubmissionState.Failure(
                        message = "The selected quantity is more than what's left to refund.",
                        apiErrorCode = "woocommerce_rest_quantity_exceeds_refundable",
                    )
                )
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged(testReason))
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.refundReason).isEqualTo(testReason)

            // The reason also reaches the store on the refund that follows the reload.
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()
            verify(refundSubmissionProcessor, times(2)).submit(argThat { refundReason == testReason })
        }

    @Test
    fun `given a preview rejection offering a reload, when items are refreshed, then the refund reason is kept`() =
        runTest {
            // GIVEN
            val testReason = "Damaged box"
            val firstUnit = testRefundableItem.copy(rowIndex = 0)
            val secondUnit = testRefundableItem.copy(rowIndex = 1)

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any()))
                .thenReturn(listOf(firstUnit, secondUnit), listOf(firstUnit))
            whenever(refundPreview.invoke(any(), any())).thenReturn(
                WooPosRefundPreview.Result.Error(WooPosRefundApiError.QuantityExceedsRefundable)
            )

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundReasonChanged(testReason))
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefreshRefundableItems)
            advanceUntilIdle()

            // THEN
            val content = viewModel.state.value as WooPosRefundState.Content
            assertThat(content.step).isEqualTo(WooPosRefundState.Content.RefundStep.SelectItems)
            assertThat(content.refundReason).isEqualTo(testReason)
        }

    @Test
    fun `given at select items step, when dialog dismissed, then refund flow aborted event tracked with select items step`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat {
                    this is WooPosAnalyticsEvent.Event.RefundFlowAborted && refundStep == "select_items"
                }
            )
        }

    @Test
    fun `given at review refund step, when dialog dismissed, then refund flow aborted event tracked with review refund step`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat {
                    this is WooPosAnalyticsEvent.Event.RefundFlowAborted && refundStep == "review_refund"
                }
            )
        }

    @Test
    fun `given at confirm refund step, when dialog dismissed, then refund flow aborted event tracked with confirm refund step`() =
        runTest {
            val refundableItems = listOf(testRefundableItem)
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToReviewClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowDismissed)
            advanceUntilIdle()

            verify(analyticsTracker).track(
                argThat {
                    this is WooPosAnalyticsEvent.Event.RefundFlowAborted && refundStep == "confirm_refund"
                }
            )
        }

    @Test
    fun `given order with billing email, when refund succeeds, then receiptSentMessage is set`() =
        runTest {
            // GIVEN
            val orderWithEmail = testOrder.copy(
                customer = Order.Customer(
                    billingAddress = Address.EMPTY.copy(email = "customer@example.com"),
                    shippingAddress = Address.EMPTY
                )
            )
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithEmail))
            whenever(retrieveOrderRefunds.invoke(eq(orderWithEmail), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(orderWithEmail), any())).thenReturn(groupedItems)
            whenever(
                resourceProvider.getString(R.string.woopos_receipt_sent_to_customer, "customer@example.com")
            ).thenReturn("A receipt has been sent to customer@example.com.")

            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value as WooPosRefundState.RefundSuccess
            assertThat(state.receiptSentMessage).isEqualTo("A receipt has been sent to customer@example.com.")
        }

    @Test
    fun `given order without billing email, when refund succeeds, then receiptSentMessage is null`() =
        runTest {
            // GIVEN
            val refundableItems = listOf(testRefundableItem)
            val groupedItems = listOf(
                RefundRequestItem(
                    itemId = 1L,
                    quantity = 1,
                    refundTotal = BigDecimal("20.00"),
                    refundTax = emptyList()
                )
            )

            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(testOrder))
            whenever(retrieveOrderRefunds.invoke(eq(testOrder), any())).thenReturn(Result.success(emptyList()))
            whenever(getRefundableItems.invoke(any(), any())).thenReturn(refundableItems)
            whenever(groupRefundItems.invoke(eq(refundableItems), eq(testOrder), any())).thenReturn(groupedItems)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.ContinueToConfirmRefundClicked)
            viewModel.onUIEvent(WooPosRefundUIEvent.OnRefundConfirmed)
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value as WooPosRefundState.RefundSuccess
            assertThat(state.receiptSentMessage).isNull()
        }

    private val unrecordedRefund = WooPosUnrecordedRefund(
        amount = BigDecimal("20.00"),
        reason = "Damaged box",
        items = listOf(
            RefundRequestItem(
                itemId = 1L,
                quantity = 1,
                refundTotal = BigDecimal("20.00"),
                refundTax = emptyList()
            )
        ),
        serverLineItems = null,
        refundTotalBefore = BigDecimal("5.00"),
    )
    private val orderWithoutTheRefund = testOrder.copy(refundTotal = BigDecimal("5.00"))
    private val orderWithTheRefund = testOrder.copy(refundTotal = BigDecimal("25.00"))

    private suspend fun givenUnrecordedRefund(orderOnStore: Order) {
        whenever(unrecordedRefunds.get(testOrderId)).thenReturn(unrecordedRefund)
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderOnStore))
        whenever(retrieveOrderRefunds.invoke(any(), any())).thenReturn(Result.success(emptyList()))
        whenever(getRefundableItems.invoke(any(), any())).thenReturn(listOf(testRefundableItem))
    }

    @Test
    fun `given the store has not recorded a card refund, when the order is opened again, then only the store update is offered`() =
        runTest {
            // GIVEN
            givenUnrecordedRefund(orderWithoutTheRefund)
            viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value as WooPosRefundState.Error
            assertThat(state.errorType).isEqualTo(WooPosRefundState.Error.ErrorType.StoreNotUpdated)
            assertThat(state.recovery).isEqualTo(WooPosRefundState.Recovery.Retry)
        }

    @Test
    fun `given the store has not recorded a card refund, when retried, then only the saved refund is sent to the store`() =
        runTest {
            // GIVEN
            givenUnrecordedRefund(orderWithoutTheRefund)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor).submit(
                WooPosRefundSubmissionRequest(
                    order = orderWithoutTheRefund,
                    refundAmount = unrecordedRefund.amount,
                    refundReason = unrecordedRefund.reason,
                    refundItems = unrecordedRefund.items,
                    cardRefundAlreadySucceeded = true,
                )
            )
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.RefundSuccess::class.java)
        }

    @Test
    fun `given the store recorded the refund meanwhile, when retried, then it succeeds without a second store update`() =
        runTest {
            // GIVEN
            givenUnrecordedRefund(orderWithoutTheRefund)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.success(orderWithTheRefund))

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor, never()).submit(any())
            verify(unrecordedRefunds).remove(testOrderId)
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.RefundSuccess::class.java)
        }

    @Test
    fun `given the order can not be loaded, when the store update is retried, then the same error stays`() = runTest {
        // GIVEN
        givenUnrecordedRefund(orderWithoutTheRefund)
        viewModel = createViewModel()
        viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
        advanceUntilIdle()
        val error = viewModel.state.value
        whenever(ordersDataSource.refreshOrderById(testOrderId)).thenReturn(Result.failure(Exception()))

        // WHEN
        viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
        advanceUntilIdle()

        // THEN
        verify(refundSubmissionProcessor, never()).submit(any())
        assertThat(viewModel.state.value).isEqualTo(error)
    }

    @Test
    fun `given the store recorded the refund meanwhile, when the order is opened again, then the refund is shown as done`() =
        runTest {
            // GIVEN
            givenUnrecordedRefund(orderWithTheRefund)
            viewModel = createViewModel()

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()

            // THEN
            verify(unrecordedRefunds).remove(testOrderId)
            verify(refundSubmissionProcessor, never()).submit(any())
            assertThat(viewModel.state.value).isInstanceOf(WooPosRefundState.RefundSuccess::class.java)
        }

    @Test
    fun `given POS locks while the order is checked, when the store update is retried, then the same error stays`() =
        runTest {
            // GIVEN
            protectSession()
            coordinator.approveRefund(testOrderId, accessSession)
            givenUnrecordedRefund(orderWithoutTheRefund)
            viewModel = createViewModel()
            viewModel.onUIEvent(WooPosRefundUIEvent.RefundFlowOpened)
            advanceUntilIdle()
            val error = viewModel.state.value
            whenever(ordersDataSource.refreshOrderById(testOrderId)).doSuspendableAnswer {
                whenever(accessSession.approvalScope()).thenReturn(null)
                Result.success(orderWithoutTheRefund)
            }

            // WHEN
            viewModel.onUIEvent(WooPosRefundUIEvent.RetryCreateRefund)
            advanceUntilIdle()

            // THEN
            verify(refundSubmissionProcessor, never()).submit(any())
            assertThat(viewModel.state.value).isEqualTo(error)
        }
}
