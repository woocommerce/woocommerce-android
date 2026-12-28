package com.woocommerce.android.ui.woopos.orders.details.refund

import app.cash.turbine.test
import com.woocommerce.android.R
import com.woocommerce.android.model.PaymentGateway
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.OrderTestUtils
import com.woocommerce.android.ui.payments.cardreader.payment.InteracRefundFlowError
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentController
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentEvent
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState.CardReaderInteracRefundState
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState.CardReaderPaymentState
import com.woocommerce.android.ui.payments.refunds.PaymentChargeRepository
import com.woocommerce.android.ui.woopos.home.totals.WooPosCardReaderPaymentControllerFactory
import com.woocommerce.android.ui.woopos.orders.WooPosLoadPaymentGateway
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.util.UiStringParser
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.refunds.ComputedRefundLineItem
import org.wordpress.android.fluxc.model.refunds.RefundRequestItem
import org.wordpress.android.fluxc.model.refunds.WCRefundModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCRefundStore
import java.math.BigDecimal
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosRefundSubmissionProcessorTest {
    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val refundStore: WCRefundStore = mock()
    private val selectedSite: SelectedSite = mock()
    private val paymentChargeRepository: PaymentChargeRepository = mock()
    private val loadPaymentGateway: WooPosLoadPaymentGateway = mock()
    private val cardReaderPaymentControllerFactory: WooPosCardReaderPaymentControllerFactory = mock()
    private val resourceProvider: ResourceProvider = mock()
    private val uiStringParser: UiStringParser = mock()
    private val unrecordedRefunds: WooPosUnrecordedRefunds = mock()

    private val site = SiteModel().apply { id = 1 }
    private val refundAmount = BigDecimal("22.00")
    private val refundItems = listOf(
        RefundRequestItem(
            itemId = 1L,
            quantity = 1,
            refundTotal = BigDecimal("20.00"),
            refundTax = emptyList()
        )
    )
    private val order = OrderTestUtils.generateTestOrder(orderId = 123L).copy(
        chargeId = "ch_123",
        currency = "CAD"
    )
    private val request = WooPosRefundSubmissionRequest(
        order = order,
        refundAmount = refundAmount,
        refundReason = "Customer request",
        refundItems = refundItems
    )
    private val refundModel = WCRefundModel(
        id = 1L,
        dateCreated = Date(),
        amount = refundAmount,
        reason = "",
        automaticGatewayRefund = false,
        items = emptyList(),
        shippingLineItems = emptyList(),
        feeLineItems = emptyList()
    )

    private lateinit var processor: WooPosRefundSubmissionProcessor

    private val sessionState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unprotected)
    private val accessSession: WooPosAccessSession = mock { on { state }.thenReturn(sessionState) }

    @Before
    fun setUp() = runTest {
        whenever(selectedSite.get()).thenReturn(site)
        whenever(resourceProvider.getString(R.string.error_generic)).thenReturn("Something went wrong")
        whenever(resourceProvider.getString(R.string.woopos_refund_error_gateway_not_found))
            .thenReturn("Unable to process refund.")
        whenever(loadPaymentGateway.invoke(any())).thenReturn(
            Result.success(
                PaymentGateway(
                    title = "WooPayments",
                    description = "",
                    isEnabled = true,
                    methodTitle = "WooPayments",
                    methodDescription = "",
                    supportsRefunds = true
                )
            )
        )
        whenever(
            refundStore.createItemsRefund(
                site = any(),
                orderId = any(),
                amount = any(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
        ).thenReturn(WooResult(refundModel))

        processor = WooPosRefundSubmissionProcessor(
            refundStore = refundStore,
            selectedSite = selectedSite,
            paymentChargeRepository = paymentChargeRepository,
            loadPaymentGateway = loadPaymentGateway,
            cardReaderPaymentControllerFactory = cardReaderPaymentControllerFactory,
            resourceProvider = resourceProvider,
            uiStringParser = uiStringParser,
            autoLock = mock<WooPosAutoLock>(),
            accessSession = accessSession,
            unrecordedRefunds = unrecordedRefunds,
        )
    }

    @Test
    fun `given card present refund, when submitted, then backend refund is created directly`() = runTest {
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "visa",
                cardLast4 = "1234",
                paymentMethodType = CARD_PRESENT
            )
        )

        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
            awaitComplete()
        }

        verify(unrecordedRefunds, never()).save(any())
        verify(cardReaderPaymentControllerFactory, never()).createRefund(any(), any(), any())
        verify(refundStore).createItemsRefund(
            site = eq(site),
            orderId = eq(order.id),
            amount = eq(refundAmount),
            reason = eq("Customer request"),
            restockItems = eq(true),
            autoRefund = eq(true),
            items = eq(refundItems)
        )
    }

    @Test
    fun `given server line items, when submitted, then computed refund is created and classic v3 not called`() =
        runTest {
            // GIVEN
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "visa",
                    cardLast4 = "1234",
                    paymentMethodType = CARD_PRESENT
                )
            )
            val serverLineItems = listOf(ComputedRefundLineItem.quantityBased(lineItemId = 1L, quantity = 1))
            whenever(
                refundStore.createComputedItemsRefund(
                    site = eq(site),
                    orderId = eq(order.id),
                    reason = eq("Customer request"),
                    autoRefund = eq(true),
                    restockItems = eq(true),
                    amount = anyOrNull(),
                    items = eq(serverLineItems),
                )
            ).thenReturn(WooResult(refundModel))

            // WHEN
            processor.submit(request.copy(serverLineItems = serverLineItems)).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
                awaitComplete()
            }

            // THEN — restocking is requested explicitly and the confirmed total is pinned via the
            // amount override, so a server-side recomputation drifting above it fails the create
            // before the gateway moves any money.
            verify(refundStore).createComputedItemsRefund(
                site = eq(site),
                orderId = eq(order.id),
                reason = eq("Customer request"),
                autoRefund = eq(true),
                restockItems = eq(true),
                amount = eq(refundAmount),
                items = eq(serverLineItems),
            )
            verify(refundStore, never()).createItemsRefund(
                site = any(),
                orderId = any(),
                amount = any(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
        }

    @Test
    fun `given payment gateway does not support refunds, when submitted, then backend refund is created manually`() =
        runTest {
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "visa",
                    cardLast4 = "1234",
                    paymentMethodType = CARD_PRESENT
                )
            )
            whenever(loadPaymentGateway.invoke(any())).thenReturn(
                Result.success(
                    PaymentGateway(
                        title = "Manual gateway",
                        description = "",
                        isEnabled = true,
                        methodTitle = "Manual gateway",
                        methodDescription = "",
                        supportsRefunds = false
                    )
                )
            )

            processor.submit(request).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
                awaitComplete()
            }

            verify(refundStore).createItemsRefund(
                site = eq(site),
                orderId = eq(order.id),
                amount = eq(refundAmount),
                reason = eq("Customer request"),
                restockItems = eq(true),
                autoRefund = eq(false),
                items = eq(refundItems)
            )
        }

    @Test
    fun `given charge metadata lookup fails, when submitted, then failure is emitted`() = runTest {
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Error
        )

        processor.submit(request).test {
            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Something went wrong")
            assertThat(failure.retryBackendNotificationOnly).isFalse()
            assertThat(failure.canRetry).isTrue()
            awaitComplete()
        }

        verify(cardReaderPaymentControllerFactory, never()).createRefund(any(), any(), any())
        verify(refundStore, never()).createItemsRefund(any(), any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `given card refund has no charge id, when submitted, then backend refund is created`() = runTest {
        val requestWithoutChargeId = request.copy(
            order = order.copy(chargeId = null, paymentMethod = "woocommerce_payments")
        )

        processor.submit(requestWithoutChargeId).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
            awaitComplete()
        }

        verify(paymentChargeRepository, never()).fetchCardDataUsedForOrderPayment(any())
        verify(cardReaderPaymentControllerFactory, never()).createRefund(any(), any(), any())
        verify(refundStore).createItemsRefund(
            site = eq(site),
            orderId = eq(order.id),
            amount = eq(refundAmount),
            reason = eq("Customer request"),
            restockItems = eq(true),
            autoRefund = eq(true),
            items = eq(refundItems)
        )
    }

    @Test
    fun `given selected site lookup fails during normal refund, when submitted, then failure is emitted`() = runTest {
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "visa",
                cardLast4 = "1234",
                paymentMethodType = CARD_PRESENT
            )
        )
        whenever(selectedSite.get()).thenThrow(IllegalStateException("missing site"))

        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)
            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Something went wrong")
            assertThat(failure.retryBackendNotificationOnly).isFalse()
            assertThat(failure.canRetry).isTrue()
            awaitComplete()
        }
    }

    @Test
    fun `given submission is cancelled, when submitted, then cancellation is rethrown`() = runTest {
        val cancellation = CancellationException("cancelled")
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "visa",
                cardLast4 = "1234",
                paymentMethodType = CARD_PRESENT
            )
        )
        whenever(selectedSite.get()).thenThrow(cancellation)

        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)
            assertThat(awaitError())
                .isInstanceOf(CancellationException::class.java)
                .hasMessage("cancelled")
        }
    }

    @Test
    fun `given an interac refund, when POS locks during payment lookup, then backend is notified once on success`() = runTest {
        val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
            CardReaderInteracRefundState.LoadingData {}
        )
        val controller = mockController(paymentState)
        val lookupStarted = CompletableDeferred<Unit>()
        val resumeLookup = CompletableDeferred<Unit>()
        whenever { paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123") }.doSuspendableAnswer {
            lookupStarted.complete(Unit)
            resumeLookup.await()
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "interac",
                cardLast4 = "1234",
                paymentMethodType = INTERAC_PRESENT
            )
        }
        whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
            .thenReturn(controller)

        processor.submit(request).test {
            lookupStarted.await()
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
            resumeLookup.complete(Unit)
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

            paymentState.value = CardReaderInteracRefundState.CollectingInteracRefund("$22.00", {})
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.WaitingForCard())

            paymentState.value = CardReaderInteracRefundState.ProcessingInteracRefund("$22.00")
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.ProcessingReaderRefund)

            paymentState.value = CardReaderInteracRefundState.InteracRefundSuccessful("$22.00")
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
            awaitComplete()
        }

        verify(controller).start()
        verify(loadPaymentGateway, never()).invoke(any())
        val inOrder = inOrder(unrecordedRefunds, refundStore)
        inOrder.verify(unrecordedRefunds).save(request)
        inOrder.verify(refundStore).createItemsRefund(
            site = eq(site),
            orderId = eq(request.orderId),
            amount = eq(refundAmount),
            reason = eq("Customer request"),
            restockItems = eq(true),
            autoRefund = eq(true),
            items = eq(refundItems)
        )
        inOrder.verify(unrecordedRefunds).remove(request.orderId)
    }

    @Test
    fun `given interac refund with server line items, when reader succeeds, then computed refund is created`() =
        runTest {
            // GIVEN — an Interac order refunded through the reader on a store that supports
            // server-computed totals. The reader reverses the money, then the backend records it.
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderInteracRefundState.LoadingData {}
            )
            val controller = mockController(paymentState)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "interac",
                    cardLast4 = "1234",
                    paymentMethodType = INTERAC_PRESENT
                )
            )
            whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
                .thenReturn(controller)
            val serverLineItems = listOf(ComputedRefundLineItem.quantityBased(lineItemId = 1L, quantity = 1))
            whenever(
                refundStore.createComputedItemsRefund(
                    site = eq(site),
                    orderId = eq(order.id),
                    reason = eq("Customer request"),
                    autoRefund = eq(true),
                    restockItems = eq(true),
                    amount = anyOrNull(),
                    items = eq(serverLineItems),
                )
            ).thenReturn(WooResult(refundModel))

            // WHEN
            processor.submit(request.copy(serverLineItems = serverLineItems)).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

                paymentState.value = CardReaderInteracRefundState.InteracRefundSuccessful("$22.00")
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
                awaitComplete()
            }

            // THEN — the store links the reader's refund to the order, which WooPayments finds by
            // its exact amount.
            verify(refundStore).createComputedItemsRefund(
                site = eq(site),
                orderId = eq(order.id),
                reason = eq("Customer request"),
                autoRefund = eq(true),
                restockItems = eq(true),
                amount = eq(refundAmount),
                items = eq(serverLineItems),
            )
            verify(refundStore, never()).createItemsRefund(
                site = any(),
                orderId = any(),
                amount = any(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
        }

    @Test
    fun `given backend-only retry with server line items, when submitted, then the refunded amount is sent`() =
        runTest {
            // GIVEN — the card was already reversed in a previous attempt; only the backend
            // record is being retried.
            val serverLineItems = listOf(ComputedRefundLineItem.quantityBased(lineItemId = 1L, quantity = 1))
            whenever(
                refundStore.createComputedItemsRefund(
                    site = eq(site),
                    orderId = eq(order.id),
                    reason = eq("Customer request"),
                    autoRefund = eq(true),
                    restockItems = eq(true),
                    amount = anyOrNull(),
                    items = eq(serverLineItems),
                )
            ).thenReturn(WooResult(refundModel))

            // WHEN
            processor.submit(
                request.copy(serverLineItems = serverLineItems, cardRefundAlreadySucceeded = true)
            ).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
                awaitComplete()
            }

            // THEN
            verify(refundStore).createComputedItemsRefund(
                site = eq(site),
                orderId = eq(order.id),
                reason = eq("Customer request"),
                autoRefund = eq(true),
                restockItems = eq(true),
                amount = eq(refundAmount),
                items = eq(serverLineItems),
            )
        }

    @Test
    fun `given server line items, when the computed create fails, then the failure is surfaced`() = runTest {
        // GIVEN
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "visa",
                cardLast4 = "1234",
                paymentMethodType = CARD_PRESENT
            )
        )
        val serverLineItems = listOf(ComputedRefundLineItem.quantityBased(lineItemId = 1L, quantity = 1))
        whenever(
            refundStore.createComputedItemsRefund(
                site = any(),
                orderId = any(),
                reason = any(),
                autoRefund = any(),
                restockItems = any(),
                amount = anyOrNull(),
                items = any(),
            )
        ).thenReturn(
            WooResult(
                error = WooError(
                    type = WooErrorType.GENERIC_ERROR,
                    original = GenericErrorType.UNKNOWN,
                    message = "Refund of 12.00 for order 42 is not allowed by gateway wc_stripe",
                    apiErrorCode = "some_unmapped_code"
                )
            )
        )

        // WHEN
        processor.submit(request.copy(serverLineItems = serverLineItems)).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Processing)

            // THEN — the failure reaches the cashier as the generic message, not the store's own
            // technical wording.
            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Something went wrong")
            awaitComplete()
        }
    }

    @Test
    fun `given interac refund controller starts with payment loading state, when submitted, then state is ignored`() =
        runTest {
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.LoadingData {}
            )
            val controller = mockController(paymentState)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "interac",
                    cardLast4 = "1234",
                    paymentMethodType = INTERAC_PRESENT
                )
            )
            whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
                .thenReturn(controller)

            processor.submit(request).test {
                advanceUntilIdle()
                expectNoEvents()

                paymentState.value = CardReaderInteracRefundState.LoadingData {}
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

                paymentState.value = CardReaderInteracRefundState.InteracRefundSuccessful("$22.00")
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
                awaitComplete()
            }
        }

    @Test
    fun `given backend notification fails after interac success, when refund is submitted, then failure is backend retry only`() = runTest {
        // GIVEN
        val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
            CardReaderInteracRefundState.LoadingData {}
        )
        val controller = mockController(paymentState)
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "interac",
                cardLast4 = "1234",
                paymentMethodType = INTERAC_PRESENT
            )
        )
        whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
            .thenReturn(controller)
        whenever(
            refundStore.createItemsRefund(
                site = any(),
                orderId = any(),
                amount = any(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
        ).thenReturn(
            WooResult(
                error = WooError(
                    type = WooErrorType.GENERIC_ERROR,
                    original = GenericErrorType.UNKNOWN,
                    message = "Backend failed"
                )
            )
        )

        // WHEN
        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

            paymentState.value = CardReaderInteracRefundState.InteracRefundSuccessful("$22.00")
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)

            // THEN
            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Something went wrong")
            assertThat(failure.retryBackendNotificationOnly).isTrue()
            assertThat(failure.canRetry).isFalse()
            awaitComplete()
        }

        verify(loadPaymentGateway, never()).invoke(any())
        verify(unrecordedRefunds).save(request)
        verify(unrecordedRefunds, never()).remove(any())
    }

    @Test
    fun `given backend-only notification request, when submitted, then card reader is not started`() = runTest {
        val retryRequest = request.copy(cardRefundAlreadySucceeded = true)

        processor.submit(retryRequest).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.Success)
            awaitComplete()
        }

        verify(cardReaderPaymentControllerFactory, never()).createRefund(any(), any(), any())
        verify(paymentChargeRepository, never()).fetchCardDataUsedForOrderPayment(any())
        verify(loadPaymentGateway, never()).invoke(any())
        verify(refundStore).createItemsRefund(
            site = eq(site),
            orderId = eq(order.id),
            amount = eq(refundAmount),
            reason = eq("Customer request"),
            restockItems = eq(true),
            autoRefund = eq(true),
            items = eq(refundItems)
        )
    }

    @Test
    fun `given backend-only notification throws, when submitted, then backend retry failure is emitted`() = runTest {
        val retryRequest = request.copy(cardRefundAlreadySucceeded = true)
        whenever(selectedSite.get()).thenThrow(IllegalStateException("missing site"))

        processor.submit(retryRequest).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)

            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Something went wrong")
            assertThat(failure.retryBackendNotificationOnly).isTrue()
            assertThat(failure.canRetry).isFalse()
            awaitComplete()
        }

        verify(cardReaderPaymentControllerFactory, never()).createRefund(any(), any(), any())
        verify(paymentChargeRepository, never()).fetchCardDataUsedForOrderPayment(any())
        verify(loadPaymentGateway, never()).invoke(any())
    }

    @Test
    fun `given mapped refund error, when backend refund fails, then failure carries the specific message`() = runTest {
        whenever(resourceProvider.getString(R.string.woopos_refund_error_order_not_refundable))
            .thenReturn("This order can't be refunded")
        val serverLineItems = listOf(ComputedRefundLineItem.quantityBased(lineItemId = 1L, quantity = 1))
        whenever(
            refundStore.createComputedItemsRefund(
                site = any(),
                orderId = any(),
                reason = any(),
                autoRefund = any(),
                restockItems = any(),
                amount = anyOrNull(),
                items = any(),
            )
        ).thenReturn(
            WooResult(
                error = WooError(
                    type = WooErrorType.GENERIC_ERROR,
                    original = GenericErrorType.UNKNOWN,
                    message = "Order is not refundable.",
                    apiErrorCode = "woocommerce_rest_order_not_refundable"
                )
            )
        )
        val retryRequest = request.copy(cardRefundAlreadySucceeded = true, serverLineItems = serverLineItems)

        processor.submit(retryRequest).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)

            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("This order can't be refunded")
            awaitComplete()
        }
    }

    @Test
    fun `given unmapped error without message, when backend refund fails, then failure carries generic message`() =
        runTest {
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = any(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    error = WooError(
                        type = WooErrorType.GENERIC_ERROR,
                        original = GenericErrorType.UNKNOWN
                    )
                )
            )
            val retryRequest = request.copy(cardRefundAlreadySucceeded = true)

            processor.submit(retryRequest).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.NotifyingStore)

                val failure = awaitItem() as WooPosRefundSubmissionState.Failure
                assertThat(failure.message).isEqualTo("Something went wrong")
                awaitComplete()
            }
        }

    @Test
    fun `given interac reader failure, when submitted, then failure can retry card refund`() = runTest {
        val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
            CardReaderInteracRefundState.LoadingData {}
        )
        val controller = mockController(paymentState)
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "interac",
                cardLast4 = "1234",
                paymentMethodType = INTERAC_PRESENT
            )
        )
        whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
            .thenReturn(controller)
        whenever(uiStringParser.asString(InteracRefundFlowError.Generic.message)).thenReturn("Reader failed")

        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

            paymentState.value = CardReaderInteracRefundState.InteracRefundFailure.Cancelable(
                amountWithCurrencyLabel = "$22.00",
                errorType = InteracRefundFlowError.Generic,
                onRetry = {},
                onCancel = {},
            )

            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Reader failed")
            assertThat(failure.retryBackendNotificationOnly).isFalse()
            assertThat(failure.canRetry).isTrue()
            awaitComplete()
        }

        verify(refundStore, never()).createItemsRefund(any(), any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `given Roles is on, when the reader cannot read the card, then the refund can be retried`() = runTest {
        // GIVEN
        whenever(accessSession.isEnabled).thenReturn(true)
        val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
            CardReaderInteracRefundState.LoadingData {}
        )
        val controller = mockController(paymentState)
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success("interac", "1234", INTERAC_PRESENT)
        )
        whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
            .thenReturn(controller)
        whenever(uiStringParser.asString(InteracRefundFlowError.CardNotRead.message)).thenReturn("Reader failed")

        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

            // WHEN
            paymentState.value = CardReaderInteracRefundState.InteracRefundFailure.Cancelable(
                amountWithCurrencyLabel = "$22.00",
                errorType = InteracRefundFlowError.CardNotRead,
                onRetry = {},
                onCancel = {},
            )

            // THEN
            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.outcomeUnconfirmed).isFalse()
            assertThat(failure.canRetry).isTrue()
            awaitComplete()
        }
    }

    @Test
    fun `given a Stripe decline with unknown reason, when Roles is on, then the refund is confirmed declined`() = runTest {
        val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
            CardReaderInteracRefundState.LoadingData {}
        )
        val controller = mockController(paymentState)
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "interac",
                cardLast4 = "1234",
                paymentMethodType = INTERAC_PRESENT
            )
        )
        whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
            .thenReturn(controller)
        whenever(accessSession.isEnabled).thenReturn(true)
        whenever(uiStringParser.asString(InteracRefundFlowError.Unknown.message)).thenReturn("Refund declined")

        processor.submit(request).test {
            assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)

            paymentState.value = CardReaderInteracRefundState.InteracRefundFailure.Cancelable(
                amountWithCurrencyLabel = "$22.00",
                errorType = InteracRefundFlowError.Unknown,
                onRetry = null,
                onCancel = {},
            )

            val failure = awaitItem() as WooPosRefundSubmissionState.Failure
            assertThat(failure.message).isEqualTo("Refund declined")
            assertThat(failure.outcomeUnconfirmed).isFalse()
            assertThat(failure.retryBackendNotificationOnly).isFalse()
            assertThat(failure.canRetry).isFalse()
            awaitComplete()
        }

        verify(refundStore, never()).createItemsRefund(any(), any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `given controller exit arrives without error, when submitted, then non retryable failure is emitted`() =
        runTest {
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.LoadingData {}
            )
            val controller = mockController(
                paymentState = paymentState,
                eventFlow = flowOf(CardReaderPaymentEvent.Exit)
            )
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "interac",
                    cardLast4 = "1234",
                    paymentMethodType = INTERAC_PRESENT
                )
            )
            whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
                .thenReturn(controller)

            processor.submit(request).test {
                advanceUntilIdle()
                val failure = awaitItem() as WooPosRefundSubmissionState.Failure
                assertThat(failure.message).isEqualTo("Something went wrong")
                assertThat(failure.canRetry).isFalse()
                awaitComplete()
            }
        }

    @Test
    fun `given controller exit arrives before reader not connected error, when submitted, then reader connection is required`() =
        runTest {
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.LoadingData {}
            )
            val controller = mockController(
                paymentState = paymentState,
                eventFlow = flowOf(
                    CardReaderPaymentEvent.Exit,
                    CardReaderPaymentEvent.ShowErrorMessage(R.string.card_reader_payment_reader_not_connected)
                )
            )
            whenever(
                resourceProvider.getString(R.string.card_reader_payment_reader_not_connected)
            ).thenReturn("Please make sure that the card reader is connected.")
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "interac",
                    cardLast4 = "1234",
                    paymentMethodType = INTERAC_PRESENT
                )
            )
            whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
                .thenReturn(controller)

            processor.submit(request).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.ReaderConnectionRequired)
                awaitComplete()
            }
        }

    @Test
    fun `given reader is not connected for interac refund, when submitted, then reader connection is required`() =
        runTest {
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.LoadingData {}
            )
            val controller = mockController(
                paymentState = paymentState,
                eventFlow = flowOf(
                    CardReaderPaymentEvent.ShowErrorMessage(R.string.card_reader_payment_reader_not_connected),
                    CardReaderPaymentEvent.Exit
                )
            )
            whenever(
                resourceProvider.getString(R.string.card_reader_payment_reader_not_connected)
            ).thenReturn("Please make sure that the card reader is connected.")
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "interac",
                    cardLast4 = "1234",
                    paymentMethodType = INTERAC_PRESENT
                )
            )
            whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
                .thenReturn(controller)

            processor.submit(request).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.ReaderConnectionRequired)
                awaitComplete()
            }
        }

    @Test
    fun `given controller stop fails during cancellation, when collection is cancelled, then it does not crash`() =
        runTest {
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderInteracRefundState.LoadingData {}
            )
            val controller = mockController(paymentState)
            doThrow(RuntimeException("Cannot cancel this operation while it is waiting for a network response"))
                .whenever(controller)
                .stop()
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("ch_123")).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "interac",
                    cardLast4 = "1234",
                    paymentMethodType = INTERAC_PRESENT
                )
            )
            whenever(cardReaderPaymentControllerFactory.createRefund(any(), any(), any()))
                .thenReturn(controller)

            processor.submit(request).test {
                assertThat(awaitItem()).isEqualTo(WooPosRefundSubmissionState.PreparingReader)
                cancelAndIgnoreRemainingEvents()
            }

            verify(controller).stop()
        }

    private fun mockController(
        paymentState: MutableStateFlow<CardReaderPaymentOrRefundState>,
        eventFlow: Flow<CardReaderPaymentEvent> = MutableSharedFlow()
    ): CardReaderPaymentController {
        return mock {
            on { this.paymentState }.thenReturn(paymentState)
            on { event }.thenReturn(eventFlow)
        }
    }

    private companion object {
        private const val INTERAC_PRESENT = "interac_present"
        private const val CARD_PRESENT = "card_present"
    }
}
