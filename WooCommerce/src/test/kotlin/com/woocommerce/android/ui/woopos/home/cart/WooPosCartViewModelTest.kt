package com.woocommerce.android.ui.woopos.home.cart

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.model.ProductVariation
import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector
import com.woocommerce.android.ui.products.ProductTestUtils
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatus
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.common.data.WooPosGetCouponById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetVariationById
import com.woocommerce.android.ui.woopos.common.data.WooPosVariation
import com.woocommerce.android.ui.woopos.common.data.WooPosVariationMapper
import com.woocommerce.android.ui.woopos.common.data.models.WooPosProductModel
import com.woocommerce.android.ui.woopos.common.data.searchbyidentifier.WooPosSearchByIdentifier
import com.woocommerce.android.ui.woopos.common.data.searchbyidentifier.WooPosSearchByIdentifierResult
import com.woocommerce.android.ui.woopos.common.data.toWooPosVariation
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.common.util.WooPosSoundHelper
import com.woocommerce.android.ui.woopos.featureflags.WooPosParkedCartsEnabled
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.home.WooPosOrderCreatedData
import com.woocommerce.android.ui.woopos.home.WooPosParentToChildrenEventReceiver
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState.Coupon.CouponValidationState
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosCurrentCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosHeldOrder
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartWarning
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedCartRow
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedParkedCart
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.WooPosGetCachedStoreCurrency
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.BackToCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CheckoutTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ClearCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.InteractionWithCustomerStarted
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTrackingDataKeeper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosBarcodeEventTracker
import com.woocommerce.android.ui.woopos.util.format.WooPosCouponsFormatter
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.ui.woopos.util.generateWooPosProduct
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import kotlin.test.Test

@ExperimentalCoroutinesApi
class WooPosCartViewModelTest {
    @Rule
    @JvmField
    val rule = InstantTaskExecutorRule()

    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    private val childrenToParentEventSender: WooPosChildrenToParentEventSender = mock()
    private val parentToChildrenMutableSharedFlow = MutableSharedFlow<ParentToChildrenEvent>()
    private val soundHelper: WooPosSoundHelper = mock()
    private val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
        on { events }.thenReturn(parentToChildrenMutableSharedFlow)
    }

    private val mockedEventForTracking: WooPosAnalyticsEvent.Event.ItemAddedToCart =
        WooPosAnalyticsEvent.Event.ItemAddedToCart(
            item = WooPosItemsViewModel.ItemClickedData.Product.Simple(1L),
            source = WooPosAnalyticsEventConstant.ItemsListSource.PRODUCT,
            sourceType = WooPosAnalyticsEventConstant.ItemsListSourceType.LIST,
        )
    private val getProductById: WooPosGetProductById = mock()
    private val getCouponById: WooPosGetCouponById = mock {
        on { invoke(any()) }.thenReturn(
            Coupon(
                1L,
                "coupon_code",
                productIds = emptyList(),
                categoryIds = emptyList(),
                restrictions = Coupon.CouponRestrictions(
                    excludedProductIds = emptyList(),
                    excludedCategoryIds = emptyList(),
                    restrictedEmails = emptyList()
                )
            )
        )
    }
    private val formatCouponSummary: WooPosCouponsFormatter = mock {
        on { formatSummary(any(), any()) }
            .thenReturn("100% off everything")
    }

    private val getCachedStoreCurrency: WooPosGetCachedStoreCurrency = mock {
        on { invoke() }.thenReturn("USD")
    }

    private val getVariationsById: WooPosGetVariationById = mock()
    private val resourceProvider: ResourceProvider = mock {
        on {
            getQuantityString(
                quantity = eq(1),
                default = eq(R.string.woopos_items_in_cart_multiple),
                zero = eq(R.string.woopos_items_in_cart_multiple),
                one = eq(R.string.woopos_items_in_cart),
            )
        }.thenReturn("Item in cart: 1")
    }
    private val formatPrice: WooPosFormatPrice = mock {
        on { invoke(eq(BigDecimal("10.0"))) }.thenReturn("10.0$")
    }

    private val analyticsTracker: WooPosAnalyticsTracker = mock()

    private val variationMapper: WooPosVariationMapper = mock {
        on { fromProductVariation(any()) } doAnswer { invocation ->
            val productVariation = invocation.arguments[0] as ProductVariation
            WooPosVariation(
                remoteVariationId = productVariation.remoteVariationId,
                remoteProductId = productVariation.remoteProductId,
                globalUniqueId = productVariation.globalUniqueId,
                type = WooPosVariation.WooPosVariationType.VARIATION,
                price = productVariation.price,
                image = productVariation.image?.let { WooPosVariation.WooPosVariationImage(it.source) },
                attributes = productVariation.attributes.map {
                    WooPosVariation.WooPosVariationAttribute(
                        id = it.id,
                        name = it.name,
                        option = it.option
                    )
                },
                isVisible = productVariation.isVisible,
                isDownloadable = productVariation.isDownloadable
            )
        }
    }

    private val savedState: SavedStateHandle = SavedStateHandle()
    private val trackerData = WooPosAnalyticsTrackingDataKeeper(mock())
    private val cartItemsUpdater: WooPosCartItemsUpdater = mock()
    private val customAmountCartHandler: WooPosCustomAmountCartHandler = WooPosCustomAmountCartHandler()
    private val searchByIdentifier: WooPosSearchByIdentifier = mock()
    private val wooPosLogWrapper: WooPosLogWrapper = mock()
    private val barcodeEventTracker: WooPosBarcodeEventTracker = mock()
    private val readerStatus = MutableStateFlow(WooPosEffectiveReaderStatus.Disconnected)
    private val effectiveReaderStatusProvider: WooPosEffectiveReaderStatusProvider = mock {
        on { flow } doReturn readerStatus
    }
    private val parkedCartsEnabled: WooPosParkedCartsEnabled = mock {
        on { invoke() } doReturn false
    }
    private val currentCart = WooPosCurrentCart()

    @Test
    fun `given empty cart, when no item is added, then no customer interaction starts`() = runTest {
        // WHEN
        val sut = createSut()
        sut.state.captureValues()

        // THEN
        assertThat(trackerData.interactionWithCustomerStartedTimestamp).isNull()
        assertThat(trackerData.readerConnectedAtCheckout).isNull()
    }

    @Test
    fun `given reader connected while the cart was empty, when the first item is added, then reader is connected at checkout`() =
        runTest {
            // GIVEN
            val sut = createSut()
            sut.state.captureValues()
            readerStatus.value = WooPosEffectiveReaderStatus.BluetoothConnected

            // WHEN
            addProductToEmptyCart()

            // THEN
            assertThat(trackerData.interactionWithCustomerStartedTimestamp).isNotNull()
            assertThat(trackerData.readerConnectedAtCheckout).isTrue()
            assertThat(trackerData.millisecondsWaitingForReaderConnection).isNull()
        }

    @Test
    fun `given no reader when the first item is added, when reader connects, then connection waiting is recorded`() =
        runTest {
            // GIVEN
            val sut = createSut()
            sut.state.captureValues()
            addProductToEmptyCart()

            // WHEN
            readerStatus.value = WooPosEffectiveReaderStatus.BluetoothConnected

            // THEN
            assertThat(trackerData.readerConnectedAtCheckout).isFalse()
            assertThat(trackerData.millisecondsWaitingForReaderConnection).isNotNull()
        }

    @Test
    fun `given data from the previous sale, when the first item is added, then the interaction starts fresh`() = runTest {
        // GIVEN
        val sut = createSut()
        sut.state.captureValues()
        trackerData.orderSyncSuccessTimestamp = 1L
        trackerData.checkoutButtonTapsCount = 3

        // WHEN
        addProductToEmptyCart()

        // THEN
        assertThat(trackerData.interactionWithCustomerStartedTimestamp).isNotNull()
        assertThat(trackerData.orderSyncSuccessTimestamp).isNull()
        assertThat(trackerData.checkoutButtonTapsCount).isZero()
    }

    @Test
    fun `given an item in the cart, when another item is added, then the interaction does not restart`() = runTest {
        // GIVEN
        val sut = createSut()
        sut.state.captureValues()
        addProductToEmptyCart(productId = 23L)
        trackerData.orderSyncSuccessTimestamp = 5L

        // WHEN
        addProductToEmptyCart(productId = 24L)

        // THEN
        assertThat(trackerData.orderSyncSuccessTimestamp).isEqualTo(5L)
    }

    @Test
    fun `given a slow item lookup, when the cart is cleared before the item lands, then a new interaction starts`() =
        runTest {
            // GIVEN
            val sut = createSut()
            sut.state.captureValues()
            addProductToEmptyCart(productId = 23L)
            trackerData.orderSyncSuccessTimestamp = 5L
            val slowProduct = generateWooPosProduct(productId = 24L)
            whenever(getProductById(eq(slowProduct.remoteId))).doSuspendableAnswer {
                delay(1_000)
                slowProduct
            }
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = slowProduct.remoteId),
                    eventForTracking = mockedEventForTracking
                )
            )

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)
            advanceUntilIdle()

            // THEN
            assertThat(sut.state.value?.body).isInstanceOf(WooPosCartState.Body.WithItems::class.java)
            assertThat(trackerData.orderSyncSuccessTimestamp).isNull()
            assertThat(trackerData.interactionWithCustomerStartedTimestamp).isNotNull()
        }

    @Test
    fun `given cart with a product, when clear all clicked, then parent is told the cart is empty`() = runTest {
        // GIVEN
        val sut = createSut()
        sut.state.captureValues()
        addProductToEmptyCart()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)
        advanceUntilIdle()

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CartEmptied)
    }

    @Test
    fun `given order response still pending, when the cart is cleared, then the response does not bring items back`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()
            addProductToEmptyCart()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            whenever(cartItemsUpdater(any(), any(), any())).doSuspendableAnswer {
                delay(1_000)
                WooPosCartItemsUpdater.CartItemsUpdaterResult(
                    updatedItems = emptyList(),
                    productsChanged = false,
                    couponsChanged = false,
                )
            }
            simulateOrderCreated(wholeCartCouponDiscountApplied = false)

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.BackClicked)
            sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().body).isEqualTo(WooPosCartState.Body.Empty)
        }

    @Test
    fun `given order response with product changes still pending, when the cart is cleared, then the product list is refreshed`() =
        runTest {
            // GIVEN
            val sut = createSut()
            sut.state.captureValues()
            addProductToEmptyCart()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            whenever(cartItemsUpdater(any(), any(), any())).doSuspendableAnswer {
                delay(1_000)
                WooPosCartItemsUpdater.CartItemsUpdaterResult(
                    updatedItems = emptyList(),
                    productsChanged = true,
                    couponsChanged = false,
                )
            }
            simulateOrderCreated(wholeCartCouponDiscountApplied = false)

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.BackClicked)
            sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)
            advanceUntilIdle()

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.RefreshProductList)
        }

    private suspend fun addProductToEmptyCart(productId: Long = 23L) {
        val product = generateWooPosProduct(productId = productId)
        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = product.remoteId),
                eventForTracking = mockedEventForTracking
            )
        )
    }

    @Test
    fun `given empty cart, when product clicked in product selector, then should add product to cart`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // THEN
        val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(1)
        assertThat((itemsInCart.first() as WooPosCartItemViewState.Product.Simple).id).isEqualTo(product.remoteId)
    }

    @Test
    fun `given empty cart, when variation clicked, then should add variation to cart`() = runTest {
        // GIVEN
        val variation = ProductTestUtils.generateProductVariation(
            productId = 23L,
            variationId = 24L,
            amount = "10.0"
        ).toWooPosVariation(variationMapper)
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(
            getVariationsById(eq(variation.remoteProductId), eq(variation.remoteVariationId))
        ).thenReturn(variation)
        whenever(getProductById(any())).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Variation(
                    id = variation.remoteVariationId,
                    productId = variation.remoteProductId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // THEN
        val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(1)
        assertThat((itemsInCart.first() as WooPosCartItemViewState.Product.Variation).variationId)
            .isEqualTo(variation.remoteVariationId)
    }

    @Test
    fun `given empty cart, when coupon clicked, then should add coupon to cart`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        simulateCouponClicked()

        // THEN
        val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(1)
    }

    @Test
    fun `given a coupon no longer exists, when the cart receives it, then the cart remains empty`() = runTest {
        // GIVEN
        whenever(getCouponById(1L)).thenReturn(null)
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        simulateCouponClicked()
        advanceUntilIdle()

        // THEN
        assertThat(states.last().body).isEqualTo(WooPosCartState.Body.Empty)
    }

    @Test
    fun `given product in cart, when product remove button clicked in cart, then should remove product from cart`() =
        runTest {
            // GIVEN
            val product = generateWooPosProduct(
                productId = 23L,
                productName = "title",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )

            val parentToChildrenMutableSharedFlow = MutableSharedFlow<ParentToChildrenEvent>()
            whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenMutableSharedFlow)
            whenever(getProductById(eq(product.remoteId))).thenReturn(product)
            val sut = createSut()
            val states = sut.state.captureValues()

            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(
                        id = product.remoteId
                    ),
                    eventForTracking = mockedEventForTracking
                )
            )

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.ItemRemovedFromCart(
                    WooPosCartItemViewState.Product.Simple(
                        itemNumber = 1,
                        id = product.remoteId,
                        name = product.name,
                        price = "10.0$",
                        imageUrl = product.firstImageUrl,
                        description = null,
                    )
                )
            )

            // THEN
            val itemsInCartAfterRemoveClicked =
                (states.last().body as? WooPosCartState.Body.WithItems)?.itemsInCart ?: emptyList()
            assertThat(itemsInCartAfterRemoveClicked).isEmpty()
        }

    @Test
    fun `given coupon in cart, when coupon remove button clicked in cart, then should remove coupon from cart`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateCouponClicked()

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.ItemRemovedFromCart(
                    WooPosCartItemViewState.Coupon(
                        id = 1L,
                        itemNumber = 1,
                        name = "coupon_code",
                        summary = "100% off everything",
                        validationState = CouponValidationState.Unknown,
                    )
                )
            )

            // THEN
            val itemsInCartAfterRemoveClicked =
                (states.last().body as? WooPosCartState.Body.WithItems)?.itemsInCart ?: emptyList()
            assertThat(itemsInCartAfterRemoveClicked).isEmpty()
        }

    @Test
    fun `given items in cart, when item remove button clicked in cart, then should track event`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()

        val item = WooPosCartItemViewState.Product.Simple(
            itemNumber = 1,
            id = product.remoteId,
            name = product.name,
            price = "10.0$",
            imageUrl = product.firstImageUrl,
            description = null,
        )

        val itemClickedData = WooPosItemsViewModel.ItemClickedData.Product.Simple(
            id = item.id
        )
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemClickedData,
                eventForTracking = WooPosAnalyticsEvent.Event.ItemAddedToCart(
                    item = itemClickedData,
                    source = WooPosAnalyticsEventConstant.ItemsListSource.PRODUCT,
                    sourceType = WooPosAnalyticsEventConstant.ItemsListSourceType.LIST,
                )
            )
        )

        // WHEN

        sut.onUIEvent(
            WooPosCartUIEvent.ItemRemovedFromCart(item = item)
        )

        // THEN
        verify(analyticsTracker).track(
            eq(
                WooPosAnalyticsEvent.Event.ItemRemovedFromCart(
                    source = WooPosAnalyticsEventConstant.CartSource.CART,
                    item = item
                )
            )
        )
    }

    @Test
    fun `given items in cart, when checkout tapped, then should track event`() = runTest {
        // GIVEN
        val (sut, states) = createSutWithItemsInCart()
        assertThat(states.last().body).isInstanceOf(WooPosCartState.Body.WithItems::class.java)
        simulateCouponClicked()

        // WHEN
        clearInvocations(analyticsTracker)
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        advanceUntilIdle()

        // THEN
        verify(analyticsTracker).track(CheckoutTapped(productsInCart = 1, couponsInCart = 1))
    }

    @Test
    fun `when back button tapped, then should track event`() = runTest {
        // GIVEN
        val (sut, states) = createSutWithItemsInCart()
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        assertThat(states.last().cartStatus).isEqualTo(WooPosCartStatus.CHECKOUT)

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)

        // THEN
        verify(analyticsTracker).track(BackToCartTapped)
    }

    @Test
    fun `given empty cart in_progress, when vm created, then toolbar state should contain shopping cart empty itemsCart and no clear all button`() =
        runTest {
            // WHEN
            val sut = createSut()
            val states = sut.state.captureValues()

            // THEN
            val toolbar = states.last().toolbar
            assertThat(toolbar.backIconVisible).isFalse()
            assertThat(toolbar.itemsCount).isNull()
            assertThat(toolbar.isClearAllButtonVisible).isFalse()
        }

    @Test
    fun `given non empty cart in_progress, when vm created, then toolbar state should contain shopping cart itemsCart title and no clear all`() =
        runTest {
            // GIVEN
            val product = generateWooPosProduct(
                productId = 23L,
                productName = "title",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )

            val parentToChildrenMutableSharedFlow = MutableSharedFlow<ParentToChildrenEvent>()
            whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenMutableSharedFlow)
            whenever(getProductById(eq(product.remoteId))).thenReturn(product)

            // WHEN
            val sut = createSut()
            val states = sut.state.captureValues()

            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(
                        id = product.remoteId
                    ),
                    eventForTracking = mockedEventForTracking
                )
            )

            // THEN
            val toolbar = states.last().toolbar
            assertThat(toolbar.backIconVisible).isFalse()
            assertThat(toolbar.itemsCount).isEqualTo("Item in cart: 1")
            assertThat(toolbar.isClearAllButtonVisible).isTrue()
        }

    @Test
    fun `given non empty cart checkout, when vm created, then toolbar state should contain back icon itemsCart title and no clear all`() =
        runTest {
            // GIVEN
            val (sut, states) = createSutWithItemsInCart()

            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

            // THEN
            val toolbar = states.last().toolbar
            assertThat(toolbar.backIconVisible).isTrue()
            assertThat(toolbar.itemsCount).isEqualTo("Item in cart: 1")
            assertThat(toolbar.isClearAllButtonVisible).isFalse()
        }

    @Suppress("LongMethod")
    @Test
    fun `given non empty cart in process, when 2 items added and the first removed and third item added, then third will have item number 2`() =
        runTest {
            // GIVEN
            val product1 = generateWooPosProduct(
                productId = 1L,
                productName = "title",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )
            val product2 = generateWooPosProduct(
                productId = 2L,
                productName = "title",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )
            val product3 = generateWooPosProduct(
                productId = 3L,
                productName = "title",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )

            val parentToChildrenMutableSharedFlow = MutableSharedFlow<ParentToChildrenEvent>()
            whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenMutableSharedFlow)
            whenever(getProductById(eq(product1.remoteId))).thenReturn(product1)
            whenever(getProductById(eq(product2.remoteId))).thenReturn(product2)
            whenever(getProductById(eq(product3.remoteId))).thenReturn(product3)

            val sut = createSut()
            val states = sut.state.captureValues()

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(
                        id = product1.remoteId
                    ),
                    eventForTracking = mockedEventForTracking
                )
            )
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(
                        id = product2.remoteId
                    ),
                    eventForTracking = mockedEventForTracking
                )
            )

            sut.onUIEvent(
                WooPosCartUIEvent.ItemRemovedFromCart(
                    WooPosCartItemViewState.Product.Simple(
                        itemNumber = 1,
                        id = product1.remoteId,
                        name = product1.name,
                        price = "10.0$",
                        imageUrl = product1.firstImageUrl,
                        description = null,
                    )
                )
            )

            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(
                        id = product3.remoteId
                    ),
                    eventForTracking = mockedEventForTracking
                )
            )

            // THEN
            val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(itemsInCart).hasSize(2)
            assertThat(itemsInCart[0].itemNumber).isEqualTo(3)
            assertThat(itemsInCart[1].itemNumber).isEqualTo(2)
        }

    @Test
    fun `given empty cart, when created, then state should be empty`() = runTest {
        // WHEN
        val sut = createSut()
        val states = sut.state.captureValues()

        // THEN
        assertThat(states).hasSize(1)
        assertThat(states.last().body).isInstanceOf(WooPosCartState.Body.Empty::class.java)
        assertThat(states.last().cartStatus).isEqualTo(WooPosCartStatus.EMPTY)
    }

    @Test
    fun `given empty cart, when product tapped, then should track start of customer interaction event`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        createSut()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // THEN
        verify(analyticsTracker).track(InteractionWithCustomerStarted)
    }

    @Test
    fun `given empty cart, when coupon tapped, then should track start of customer interaction event`() = runTest {
        // GIVEN
        createSut()

        // WHEN
        simulateCouponClicked()

        // THEN
        verify(analyticsTracker).track(InteractionWithCustomerStarted)
    }

    @Test
    fun `given non-empty cart, when all items removed, then state should be empty`() = runTest {
        // GIVEN
        val (sut, states) = createSutWithItemsInCart()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)

        // THEN
        assertThat(states).hasSizeGreaterThan(1)
        val finalState = states.last()
        assertThat(finalState.body).isInstanceOf(WooPosCartState.Body.Empty::class.java)
        assertThat(finalState.cartStatus).isEqualTo(WooPosCartStatus.EMPTY)
    }

    @Test
    fun `given non-empty cart, when all items removed, then should track event`() = runTest {
        // GIVEN
        val (sut, _) = createSutWithItemsInCart()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)

        // THEN
        verify(analyticsTracker).track(ClearCartTapped)
    }

    @Test
    fun `given non-empty cart, when all items removed individually, then state should be empty`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()

        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.ItemRemovedFromCart(
                WooPosCartItemViewState.Product.Simple(
                    itemNumber = 1,
                    id = product.remoteId,
                    name = product.name,
                    price = "10.0$",
                    imageUrl = product.firstImageUrl,
                    description = null,
                )
            )
        )

        // THEN
        assertThat(states).hasSizeGreaterThan(1)
        val finalState = states.last()
        assertThat(finalState.body).isInstanceOf(WooPosCartState.Body.Empty::class.java)
        assertThat(finalState.cartStatus).isEqualTo(WooPosCartStatus.EMPTY)
    }

    @Test
    fun `given non-empty cart, when vm initialized and all items removed, then toolbar state should reflect empty cart`() =
        runTest {
            // GIVEN
            val (sut, states) = createSutWithItemsInCart()

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)

            // THEN
            val toolbar = states.last().toolbar
            assertThat(toolbar.backIconVisible).isFalse()
            assertThat(toolbar.itemsCount).isNull()
            assertThat(toolbar.isClearAllButtonVisible).isFalse()
        }

    @Test
    fun `when item added to cart, then should track analytics event`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // THEN
        verify(analyticsTracker).track(mockedEventForTracking)
    }

    @Test
    fun `given cart has coupons, when coupons validation fails, then coupons validation state is INVALID`() = runTest {
        // GIVEN
        val parentToChildrenEventsMutableFlow = MutableSharedFlow<ParentToChildrenEvent>()
        whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenEventsMutableFlow)
        val sut = createSut()
        val states = sut.state.captureValues()
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Coupon(id = 1L, couponCode = ""),
                eventForTracking = mockedEventForTracking,
            )
        )
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

        // WHEN
        parentToChildrenEventsMutableFlow.emit(ParentToChildrenEvent.CouponsValidationFailed)

        // THEN
        val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(1)
        assertThat((itemsInCart.first() as WooPosCartItemViewState.Coupon).validationState)
            .isEqualTo(CouponValidationState.Invalid)
    }

    @Test
    fun `when remove coupons event received, then should remove all coupons from cart`() = runTest {
        // GIVEN
        val parentToChildrenEventsMutableFlow = MutableSharedFlow<ParentToChildrenEvent>()
        whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenEventsMutableFlow)
        val sut = createSut()
        val states = sut.state.captureValues()
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Coupon(id = 1L, couponCode = ""),
                eventForTracking = mockedEventForTracking
            )
        )
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Coupon(id = 2L, couponCode = ""),
                eventForTracking = mockedEventForTracking
            )
        )

        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )
        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Product.Simple(id = product.remoteId),
                eventForTracking = mockedEventForTracking
            )
        )
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

        assertThat((states.last().body as WooPosCartState.Body.WithItems).itemsInCart).hasSize(3)

        // WHEN
        parentToChildrenEventsMutableFlow.emit(ParentToChildrenEvent.RemoveCouponsClicked)

        // THEN
        val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(finalItemsInCart).hasSize(1)
        assertThat(finalItemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Product.Simple::class.java)

        verify(childrenToParentEventSender).sendToParent(any<ChildToParentEvent.CouponsRemoved>())
    }

    @Test
    fun `when remove coupons event received, then emits coupons removed event`() = runTest {
        // GIVEN
        val parentToChildrenEventsMutableFlow = MutableSharedFlow<ParentToChildrenEvent>()
        whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenEventsMutableFlow)
        createSut()
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Coupon(id = 2L, couponCode = ""),
                eventForTracking = mockedEventForTracking
            )
        )

        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )
        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Product.Simple(id = product.remoteId),
                eventForTracking = mockedEventForTracking
            )
        )

        // WHEN
        parentToChildrenEventsMutableFlow.emit(ParentToChildrenEvent.RemoveCouponsClicked)

        // THEN
        verify(childrenToParentEventSender).sendToParent(any<ChildToParentEvent.CouponsRemoved>())
    }

    @Test
    fun `when back from checkout to cart, then coupon validation states should be reset to UNKNOWN`() = runTest {
        // GIVEN
        val parentToChildrenEventsMutableFlow = MutableSharedFlow<ParentToChildrenEvent>()
        whenever(parentToChildrenEventReceiver.events).thenReturn(parentToChildrenEventsMutableFlow)
        val sut = createSut()
        val states = sut.state.captureValues()
        parentToChildrenEventsMutableFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Coupon(id = 1L, couponCode = ""),
                eventForTracking = mockedEventForTracking
            )
        )
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

        // WHEN
        parentToChildrenEventsMutableFlow.emit(ParentToChildrenEvent.BackFromCheckoutToCartClicked)

        // THEN
        val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(finalItemsInCart).hasSize(1)
        assertThat((finalItemsInCart.first() as WooPosCartItemViewState.Coupon).validationState)
            .isEqualTo(CouponValidationState.Unknown)
    }

    @Test
    fun `given empty cart, then button should not be visible`() = runTest {
        // WHEN
        val sut = createSut()
        val states = sut.state.captureValues()

        // THEN
        val state = states.last()
        assertThat(state.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Invisible)
    }

    @Test
    fun `given empty, when coupon added to cart, then checkout button should not be visible`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        simulateCouponClicked()

        // THEN
        val finalState = states.last()
        assertThat(finalState.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Invisible)
    }

    @Test
    fun `given empty cart, when product added to cart, then checkout button should be visible`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )
        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // THEN
        val finalState = states.last()
        assertThat(finalState.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Enabled)
    }

    @Test
    fun `given empty cart, when coupon and product added to cart, then checkout button should be visible`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        simulateCouponClicked()

        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // THEN
        val finalState = states.last()
        assertThat(finalState.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Enabled)
    }

    @Test
    fun `given cart with products and coupon, when products removed, then checkout button disappears`() = runTest {
        // GIVEN
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()
        simulateCouponClicked()
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )

        // WHEN
        val productToRemove = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            .filterIsInstance<WooPosCartItemViewState.Product.Simple>().first()
        sut.onUIEvent(WooPosCartUIEvent.ItemRemovedFromCart(productToRemove))

        // THEN
        val finalState = states.last()
        assertThat(finalState.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Invisible)
    }

    @Test
    fun `given cart with products, when navigated to checkout, then checkout button not visible`() = runTest {
        // GIVEN
        val (sut, states) = createSutWithItemsInCart()
        assertThat(states.last().checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Enabled)

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

        // THEN
        val finalState = states.last()
        assertThat(finalState.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Invisible)
    }

    @Test
    fun `given CHECKOUT status with products, when back clicked, then checkout button visible`() = runTest {
        // GIVEN
        val (sut, states) = createSutWithItemsInCart()
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        assertThat(states.last().checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Invisible)

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)

        // THEN
        val finalState = states.last()
        assertThat(finalState.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Enabled)
    }

    @Test
    fun `given cart with products, when coupon added, then coupon added to the beginning`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()
        simulateProductClicked(23L)

        // WHEN
        simulateCouponClicked()

        // THEN
        val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(2)
        assertThat(itemsInCart[0]).isInstanceOf(WooPosCartItemViewState.Coupon::class.java)
        assertThat(itemsInCart[1]).isInstanceOf(WooPosCartItemViewState.Product.Simple::class.java)
    }

    @Test
    fun `given cart with coupons, when new coupon added, then new coupon added to the beginning`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateCouponClicked(couponId = 1L)

            // WHEN
            simulateCouponClicked(couponId = 2L)

            // THEN
            val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(itemsInCart).hasSize(2)
            assertThat(itemsInCart[0]).isInstanceOf(WooPosCartItemViewState.Coupon::class.java)
            assertThat(itemsInCart[1]).isInstanceOf(WooPosCartItemViewState.Coupon::class.java)
            assertThat((itemsInCart[0] as WooPosCartItemViewState.Coupon).id).isEqualTo(2L)
            assertThat((itemsInCart[1] as WooPosCartItemViewState.Coupon).id).isEqualTo(1L)
        }

    @Test
    fun `given cart with coupons and products, when new product added, then added after coupons before products`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateCouponClicked()
            simulateProductClicked(999L)

            // WHEN
            simulateProductClicked(1L)

            // THEN
            val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(itemsInCart).hasSize(3)
            assertThat(itemsInCart[0]).isInstanceOf(WooPosCartItemViewState.Coupon::class.java)
            assertThat(itemsInCart[1]).isInstanceOf(WooPosCartItemViewState.Product.Simple::class.java)
            assertThat(itemsInCart[2]).isInstanceOf(WooPosCartItemViewState.Product.Simple::class.java)
            assertThat((itemsInCart[1] as WooPosCartItemViewState.Product.Simple).id).isEqualTo(1L)
            assertThat((itemsInCart[2] as WooPosCartItemViewState.Product.Simple).id).isEqualTo(999L)
        }

    @Test
    fun `given coupon in cart, when same coupon clicked again, then coupon not duplicated`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()

        simulateCouponClicked(couponId = 1L)

        // WHEN
        simulateCouponClicked(couponId = 1L)

        // THEN
        val itemsAfterSecondAdd = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsAfterSecondAdd).hasSize(1)
        assertThat(itemsAfterSecondAdd[0]).isInstanceOf(WooPosCartItemViewState.Coupon::class.java)
        assertThat((itemsAfterSecondAdd[0] as WooPosCartItemViewState.Coupon).id).isEqualTo(1L)
    }

    @Test
    fun `given empty cart, when barcode scanned, then loading item is added to cart`() = runTest {
        // GIVEN
        whenever(
            searchByIdentifier(any())
        ).doSuspendableAnswer {
            delay(1)
            WooPosSearchByIdentifierResult.Success(
                generateWooPosProduct(
                    amount = "10.0"
                )
            )
        }
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.OnBarcodeEvent(
                BarcodeInputDetector.BarcodeResult.Success(
                    barcode = "123456789",
                    scanDurationMs = 100L
                )
            )
        )

        // THEN
        val itemsInCart = (states[1].body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(1)
        assertThat(itemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Loading::class.java)
        assertThat((itemsInCart.first() as WooPosCartItemViewState.Loading).name).isEqualTo("123456789")
    }

    @Test
    fun `when barcode scanned, then item added to cart event tracked`() = runTest {
        // GIVEN
        whenever(
            searchByIdentifier(any())
        ).doSuspendableAnswer {
            delay(1)
            WooPosSearchByIdentifierResult.Success(
                generateWooPosProduct(
                    amount = "10.0"
                )
            )
        }
        val sut = createSut()

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.OnBarcodeEvent(
                BarcodeInputDetector.BarcodeResult.Success(
                    barcode = "123456789",
                    scanDurationMs = 100L
                )
            )
        )

        // THEN
        verify(analyticsTracker).track(
            eq(
                WooPosAnalyticsEvent.Event.ItemAddedToCart(
                    item = WooPosCartItemViewState.Loading(1, "123456789")
                )
            )
        )
    }

    @Test
    fun `given empty cart, when barcode scanned and product found, then loading item is replaced with product`() =
        runTest {
            // GIVEN
            val product = generateWooPosProduct(
                productId = 23L,
                productName = "Scanned Product",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )

            whenever(searchByIdentifier(eq("123456789"))).thenReturn(
                WooPosSearchByIdentifierResult.Success(product)
            )

            val sut = createSut()
            val states = sut.state.captureValues()

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.OnBarcodeEvent(
                    BarcodeInputDetector.BarcodeResult.Success(
                        barcode = "123456789",
                        scanDurationMs = 100L
                    )
                )
            )
            advanceUntilIdle()

            // THEN
            val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(finalItemsInCart).hasSize(1)
            assertThat(finalItemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Product.Simple::class.java)
            val productItem = finalItemsInCart.first() as WooPosCartItemViewState.Product.Simple
            assertThat(productItem.id).isEqualTo(product.remoteId)
            assertThat(productItem.name).isEqualTo(product.name)
        }

    @Test
    fun `when barcode scanned and product found, then track item added to cart event`() =
        runTest {
            // GIVEN
            val product = generateWooPosProduct(
                productId = 23L,
                productName = "Scanned Product",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )

            whenever(searchByIdentifier(eq("123456789"))).thenReturn(
                WooPosSearchByIdentifierResult.Success(product)
            )

            val sut = createSut()

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.OnBarcodeEvent(
                    BarcodeInputDetector.BarcodeResult.Success(
                        barcode = "123456789",
                        scanDurationMs = 100L
                    )
                )
            )
            advanceUntilIdle()

            // THEN
            verify(analyticsTracker).track(
                eq(
                    WooPosAnalyticsEvent.Event.ItemAddedToCart(
                        item = WooPosCartItemViewState.Product.Simple(
                            itemNumber = 1,
                            id = product.remoteId,
                            name = product.name,
                            price = "$10.0",
                            imageUrl = product.firstImageUrl,
                            description = product.description,
                        )
                    )
                )
            )
        }

    @Test
    fun `given empty cart, when barcode scanned and product not found, then loading item is replaced with error`() =
        runTest {
            // GIVEN
            val errorMessage = "Product not found"
            whenever(resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_product_not_found))
                .thenReturn(errorMessage)

            whenever(searchByIdentifier(eq("123456789"))).thenReturn(
                WooPosSearchByIdentifierResult.Failure(WooPosSearchByIdentifierResult.Error.NotFound)
            )

            val sut = createSut()
            val states = sut.state.captureValues()

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.OnBarcodeEvent(
                    BarcodeInputDetector.BarcodeResult.Success(
                        barcode = "123456789",
                        scanDurationMs = 100L
                    )
                )
            )
            advanceUntilIdle()

            // THEN
            val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(finalItemsInCart).hasSize(1)
            assertThat(finalItemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Error::class.java)
            val errorItem = finalItemsInCart.first() as WooPosCartItemViewState.Error
            assertThat(errorItem.name).isEqualTo("123456789")
            assertThat(errorItem.message).isEqualTo(errorMessage)
        }

    @Test
    fun `given barcode scanned, when error occurs, then failure sound played`() =
        runTest {
            // GIVEN
            val errorMessage = "Unknown error"
            whenever(resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_product_not_found))
                .thenReturn(errorMessage)

            whenever(searchByIdentifier(eq("123456789"))).thenReturn(
                WooPosSearchByIdentifierResult.Failure(WooPosSearchByIdentifierResult.Error.UnknownError(""))
            )

            val sut = createSut()

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.OnBarcodeEvent(
                    BarcodeInputDetector.BarcodeResult.Success(
                        barcode = "123456789",
                        scanDurationMs = 100L
                    )
                )
            )
            advanceUntilIdle()

            // THEN
            verify(soundHelper).playBarcodeScanFailure()
        }

    @Test
    fun `given cart with items, when barcode scanned and product found, then product is added to existing items`() =
        runTest {
            // GIVEN
            val existingProduct = generateWooPosProduct(
                productId = 23L,
                productName = "Existing Product",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
            )

            val scannedProduct = generateWooPosProduct(
                productId = 42L,
                productName = "Scanned Product",
                amount = "10.0",
                images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url2", name = "", alt = ""))
            )

            whenever(getProductById(eq(existingProduct.remoteId))).thenReturn(existingProduct)
            whenever(searchByIdentifier(eq("123456789"))).thenReturn(
                WooPosSearchByIdentifierResult.Success(scannedProduct)
            )

            val sut = createSut()
            val states = sut.state.captureValues()

            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = existingProduct.remoteId),
                    eventForTracking = mockedEventForTracking
                )
            )

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.OnBarcodeEvent(
                    BarcodeInputDetector.BarcodeResult.Success(
                        barcode = "123456789",
                        scanDurationMs = 100L
                    )
                )
            )
            advanceUntilIdle()

            // THEN
            val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(finalItemsInCart).hasSize(2)

            val scannedItem = finalItemsInCart[0] as WooPosCartItemViewState.Product.Simple
            assertThat(scannedItem.id).isEqualTo(scannedProduct.remoteId)

            val existingItem = finalItemsInCart[1] as WooPosCartItemViewState.Product.Simple
            assertThat(existingItem.id).isEqualTo(existingProduct.remoteId)
        }

    @Test
    fun `given cart with items, when barcode scan fails with network error, then error message is correct`() = runTest {
        // GIVEN
        val errorMessage = "Network error occurred"
        whenever(resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_network_error))
            .thenReturn(errorMessage)

        whenever(searchByIdentifier(eq("123456789"))).thenReturn(
            WooPosSearchByIdentifierResult.Failure(WooPosSearchByIdentifierResult.Error.NetworkError)
        )

        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.OnBarcodeEvent(
                BarcodeInputDetector.BarcodeResult.Success(
                    barcode = "123456789",
                    scanDurationMs = 100L
                )
            )
        )
        advanceUntilIdle()

        // THEN
        val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(finalItemsInCart).hasSize(1)
        val errorItem = finalItemsInCart.first() as WooPosCartItemViewState.Error
        assertThat(errorItem.message).isEqualTo(errorMessage)
    }

    @Test
    fun `when barcode scan fails, then item added to cart tracked`() = runTest {
        // GIVEN
        val errorMessage = "Network error occurred"
        whenever(resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_network_error))
            .thenReturn(errorMessage)

        whenever(searchByIdentifier(eq("123456789"))).thenReturn(
            WooPosSearchByIdentifierResult.Failure(WooPosSearchByIdentifierResult.Error.NetworkError)
        )

        val sut = createSut()

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.OnBarcodeEvent(
                BarcodeInputDetector.BarcodeResult.Success(
                    barcode = "123456789",
                    scanDurationMs = 100L
                )
            )
        )
        advanceUntilIdle()

        // THEN
        verify(analyticsTracker).track(
            eq(
                WooPosAnalyticsEvent.Event.ItemAddedToCart(
                    item = WooPosCartItemViewState.Error(
                        itemNumber = 1,
                        name = "123456789",
                        message = "Network error occurred",
                    )
                )
            )
        )
    }

    @Test
    fun `given barcode scanned, when variation found, then variation added to cart`() = runTest {
        // GIVEN
        val productId = 100L
        val variationId = 200L
        val variation = ProductTestUtils.generateProductVariation(
            productId = productId,
            variationId = variationId,
            amount = "45.0"
        ).toWooPosVariation(variationMapper)

        val product = generateWooPosProduct(
            productId = productId,
            productName = "Red Hoodie",
            amount = "45.0"
        )

        whenever(searchByIdentifier(eq("VAR123456"))).thenReturn(
            WooPosSearchByIdentifierResult.VariationSuccess(variation, product)
        )
        whenever(formatPrice(eq(BigDecimal("45.0")))).thenReturn("45.0$")
        whenever(getProductById(eq(productId))).thenReturn(product)

        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.OnBarcodeEvent(
                BarcodeInputDetector.BarcodeResult.Success(
                    barcode = "VAR123456",
                    scanDurationMs = 100L
                )
            )
        )
        advanceUntilIdle()

        // THEN
        val itemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(itemsInCart).hasSize(1)
        assertThat(itemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Product.Variation::class.java)
        val variationItem = itemsInCart.first() as WooPosCartItemViewState.Product.Variation
        assertThat(variationItem.variationId).isEqualTo(variationId)
        assertThat(variationItem.name).isEqualTo("Red Hoodie")
    }

    @Test
    fun `when remove products event received, then removes specified products from cart`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()

        simulateProductClicked(23L)
        simulateProductClicked(24L)
        simulateVariationClicked(productId = 100L, variationId = 101L)
        simulateVariationClicked(productId = 100L, variationId = 102L)
        simulateCouponClicked()

        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        assertThat(getItemsInCart(states)).hasSize(5)

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.RemoveProductsClicked(listOf(24L))
        )

        // THEN
        val finalItems = getItemsInCart(states)
        assertThat(finalItems).hasSize(4)

        val remainingProductIds = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Simple>()
            .map { it.id }
        assertThat(remainingProductIds).containsExactly(23L)
        verify(childrenToParentEventSender).sendToParent(any<ChildToParentEvent.ProductsRemoved>())
    }

    @Test
    fun `given variation in cart, when MissingVariationEvent, then unknown label present`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateVariationClicked(productId = 100L, variationId = 101L)
            simulateVariationClicked(productId = 100L, variationId = 102L)
            simulateProductClicked(23L)

            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.MissingVariationEvent(variationId = 101L)
            )

            // THEN
            val finalItems = getItemsInCart(states)
            assertThat(finalItems).hasSize(3)

            val variation101 = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .find { it.variationId == 101L }
            assertThat(variation101?.productDoesNotExist).isTrue()

            val variation102 = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .find { it.variationId == 102L }
            assertThat(variation102?.productDoesNotExist).isFalse()

            val simpleProduct = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Simple>()
                .find { it.id == 23L }
            assertThat(simpleProduct?.productDoesNotExist).isFalse()
        }

    @Test
    fun `when RemoveProductsClicked with variationId, then removes variation`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateProductClicked(23L)
            simulateVariationClicked(productId = 100L, variationId = 101L)
            simulateVariationClicked(productId = 100L, variationId = 102L)

            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            assertThat(getItemsInCart(states)).hasSize(3)

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.RemoveProductsClicked(listOf(101L))
            )

            // THEN
            val finalItems = getItemsInCart(states)
            assertThat(finalItems).hasSize(2)

            val remainingVariationIds = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .map { it.variationId }
            assertThat(remainingVariationIds).containsExactly(102L)

            val remainingProductIds = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Simple>()
                .map { it.id }
            assertThat(remainingProductIds).containsExactly(23L)

            verify(childrenToParentEventSender).sendToParent(any<ChildToParentEvent.ProductsRemoved>())
        }

    @Test
    fun `when RemoveProductsClicked with mixed types, then removes both types`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateProductClicked(23L)
            simulateProductClicked(24L)
            simulateVariationClicked(productId = 100L, variationId = 101L)
            simulateVariationClicked(productId = 100L, variationId = 102L)

            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            assertThat(getItemsInCart(states)).hasSize(4)

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.RemoveProductsClicked(listOf(23L, 102L))
            )

            // THEN
            val finalItems = getItemsInCart(states)
            assertThat(finalItems).hasSize(2)

            val remainingVariationIds = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .map { it.variationId }
            assertThat(remainingVariationIds).containsExactly(101L)

            val remainingProductIds = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Simple>()
                .map { it.id }
            assertThat(remainingProductIds).containsExactly(24L)

            verify(childrenToParentEventSender).sendToParent(any<ChildToParentEvent.ProductsRemoved>())
        }

    @Test
    fun `given cart with variations only, when RemoveAll, then clears and sends event`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateVariationClicked(productId = 100L, variationId = 101L)
            simulateVariationClicked(productId = 100L, variationId = 102L)
            simulateVariationClicked(productId = 200L, variationId = 201L)

            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            assertThat(getItemsInCart(states)).hasSize(3)

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.RemoveProductsClicked(listOf(101L, 102L, 201L))
            )

            // THEN
            val finalItems = getItemsInCart(states)
            assertThat(finalItems).hasSize(0)

            verify(childrenToParentEventSender).sendToParent(any<ChildToParentEvent.ProductsRemoved>())
        }

    @Test
    fun `given multiple variations in cart, when MissingVariationEvent, then only target marked`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateVariationClicked(productId = 100L, variationId = 101L)
            simulateVariationClicked(productId = 100L, variationId = 102L)
            simulateVariationClicked(productId = 200L, variationId = 201L)

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.MissingVariationEvent(variationId = 102L)
            )

            // THEN
            val finalItems = getItemsInCart(states)
            assertThat(finalItems).hasSize(3)

            val variation101 = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .find { it.variationId == 101L }
            assertThat(variation101?.productDoesNotExist).isFalse()

            val variation102 = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .find { it.variationId == 102L }
            assertThat(variation102?.productDoesNotExist).isTrue()

            val variation201 = finalItems.filterIsInstance<WooPosCartItemViewState.Product.Variation>()
                .find { it.variationId == 201L }
            assertThat(variation201?.productDoesNotExist).isFalse()
        }

    @Test
    fun `given cart without target variation, when MissingVariationEvent, then no changes`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()

            simulateProductClicked(23L)
            simulateVariationClicked(productId = 100L, variationId = 101L)

            val stateBeforeEvent = states.last()

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.MissingVariationEvent(variationId = 999L) // Non-existing variation
            )

            // THEN
            val stateAfterEvent = states.last()
            assertThat(stateAfterEvent).isEqualTo(stateBeforeEvent)
        }

    private suspend fun createSutWithItemsInCart(): Pair<WooPosCartViewModel, List<WooPosCartState>> {
        val product = generateWooPosProduct(
            productId = 23L,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)
        val sut = createSut()
        val states = sut.state.captureValues()
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = product.remoteId
                ),
                eventForTracking = mockedEventForTracking
            )
        )
        return Pair(sut, states)
    }

    private suspend fun simulateCouponClicked(couponId: Long = 1L) {
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                itemData = WooPosItemsViewModel.ItemClickedData.Coupon(id = couponId, couponCode = ""),
                eventForTracking = mockedEventForTracking
            ),
        )
    }

    private suspend fun simulateProductClicked(productId: Long = 1L) {
        val product = generateWooPosProduct(
            productId = productId,
            productName = "title",
            amount = "10.0",
            images = listOf(WooPosProductModel.WooPosProductImage(1L, url = "url", name = "", alt = ""))
        )

        whenever(getProductById(eq(product.remoteId))).thenReturn(product)

        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(
                    id = productId
                ),
                eventForTracking = mockedEventForTracking
            )
        )
    }

    private suspend fun simulateVariationClicked(productId: Long, variationId: Long) {
        val variation = ProductTestUtils.generateProductVariation(
            productId = productId,
            variationId = variationId,
            amount = "10.0"
        ).toWooPosVariation(variationMapper)

        val parentProduct = generateWooPosProduct(
            productId = productId,
            productName = "Parent product",
            amount = "10.0"
        )

        whenever(getProductById(eq(productId))).thenReturn(parentProduct)
        whenever(getVariationsById(eq(productId), eq(variationId))).thenReturn(variation)

        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ItemClickedInItemsList(
                WooPosItemsViewModel.ItemClickedData.Product.Variation(
                    id = variationId,
                    productId = productId
                ),
                eventForTracking = mockedEventForTracking
            )
        )
    }

    private fun getItemsInCart(states: List<WooPosCartState>): List<WooPosCartItemViewState> {
        return (states.last().body as? WooPosCartState.Body.WithItems)?.itemsInCart ?: emptyList()
    }

    private fun createSut(): WooPosCartViewModel {
        return WooPosCartViewModel(
            childrenToParentEventSender,
            parentToChildrenEventReceiver,
            getProductById,
            getCouponById,
            formatCouponSummary,
            getVariationsById,
            resourceProvider,
            formatPrice,
            analyticsTracker,
            trackerData,
            cartItemsUpdater,
            customAmountCartHandler,
            getCachedStoreCurrency,
            searchByIdentifier,
            wooPosLogWrapper,
            soundHelper,
            barcodeEventTracker,
            variationMapper,
            effectiveReaderStatusProvider,
            parkedCartsEnabled,
            currentCart,
            savedState,
        )
    }

    @Test
    fun `given barcode too short, when scanned, then error item added to cart with correct message`() = runTest {
        // GIVEN
        val shortBarcode = "12345"
        val errorMessage = "Scanned barcode is too short"
        whenever(resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_too_short))
            .thenReturn(errorMessage)

        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        sut.onUIEvent(
            WooPosCartUIEvent.OnBarcodeEvent(
                BarcodeInputDetector.BarcodeResult.Error(
                    barcode = shortBarcode,
                    scanDurationMs = 100L,
                    failureReason = BarcodeInputDetector.FailureReason.TOO_SHORT
                )
            )
        )
        advanceUntilIdle()

        // THEN
        val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(finalItemsInCart).hasSize(1)
        assertThat(finalItemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Error::class.java)
        val errorItem = finalItemsInCart.first() as WooPosCartItemViewState.Error
        assertThat(errorItem.name).isEqualTo(shortBarcode)
        assertThat(errorItem.message).isEqualTo(errorMessage)
        verify(soundHelper).playBarcodeScanFailure()
    }

    @Test
    fun `given barcode without terminator, when scanned, then error item added to cart with correct message`() =
        runTest {
            // GIVEN
            val barcodeWithoutTerminator = "1234567890"
            val errorMessage = "Scanner did not send end-of-line character"
            whenever(resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_no_terminator))
                .thenReturn(errorMessage)

            val sut = createSut()
            val states = sut.state.captureValues()

            // WHEN
            sut.onUIEvent(
                WooPosCartUIEvent.OnBarcodeEvent(
                    BarcodeInputDetector.BarcodeResult.Error(
                        barcode = barcodeWithoutTerminator,
                        scanDurationMs = 100L,
                        failureReason = BarcodeInputDetector.FailureReason.NO_TERMINATOR
                    )
                )
            )
            advanceUntilIdle()

            // THEN
            val finalItemsInCart = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(finalItemsInCart).hasSize(1)
            assertThat(finalItemsInCart.first()).isInstanceOf(WooPosCartItemViewState.Error::class.java)
            val errorItem = finalItemsInCart.first() as WooPosCartItemViewState.Error
            assertThat(errorItem.name).isEqualTo(barcodeWithoutTerminator)
            assertThat(errorItem.message).isEqualTo(errorMessage)
            verify(soundHelper).playBarcodeScanFailure()
        }

    @Test
    fun `given empty cart, when CustomAmountSubmitted received, then row is added`() = runTest {
        // GIVEN
        whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.CustomAmountSubmitted(
                name = "Service",
                amount = BigDecimal("7.50"),
                isTaxable = true,
                editingItemNumber = null,
            )
        )
        advanceUntilIdle()

        // THEN
        val items = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        assertThat(items).hasSize(1)
        val customAmount = items.first() as WooPosCartItemViewState.CustomAmount
        assertThat(customAmount.name).isEqualTo("Service")
        assertThat(customAmount.amount).isEqualByComparingTo(BigDecimal("7.50"))
        assertThat(customAmount.formattedAmount).isEqualTo("$7.50")
        assertThat(customAmount.isTaxable).isTrue()
    }

    @Test
    fun `given empty cart, when first custom amount is submitted, then new transaction lifecycle starts`() = runTest {
        // GIVEN
        whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
        val sut = createSut()
        sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.CustomAmountSubmitted(
                name = "Service",
                amount = BigDecimal("7.50"),
                isTaxable = false,
                editingItemNumber = null,
            )
        )
        advanceUntilIdle()

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.OnNewTransactionStarted)
        verify(analyticsTracker).track(InteractionWithCustomerStarted)
    }

    @Test
    fun `given existing custom amount, when CustomAmountSubmitted with editingItemNumber, then row is updated in place`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("1.00"))).thenReturn("$1.00")
            whenever(formatPrice(BigDecimal("2.50"))).thenReturn("$2.50")
            val sut = createSut()
            val states = sut.state.captureValues()
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.CustomAmountSubmitted(
                    name = "Original",
                    amount = BigDecimal("1.00"),
                    isTaxable = false,
                    editingItemNumber = null,
                )
            )
            advanceUntilIdle()
            val originalItemNumber = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first().itemNumber

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.CustomAmountSubmitted(
                    name = "Updated",
                    amount = BigDecimal("2.50"),
                    isTaxable = true,
                    editingItemNumber = originalItemNumber,
                )
            )
            advanceUntilIdle()

            // THEN
            val items = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            assertThat(items).hasSize(1)
            val updated = items.first() as WooPosCartItemViewState.CustomAmount
            assertThat(updated.itemNumber).isEqualTo(originalItemNumber)
            assertThat(updated.name).isEqualTo("Updated")
            assertThat(updated.amount).isEqualByComparingTo(BigDecimal("2.50"))
            assertThat(updated.isTaxable).isTrue()
        }

    @Test
    fun `given custom amount in cart, when EditCustomAmountClicked, then form request event is sent`() = runTest {
        // GIVEN
        whenever(formatPrice(BigDecimal("4.00"))).thenReturn("$4.00")
        val sut = createSut()
        sut.state.captureValues()
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.CustomAmountSubmitted(
                name = "Tip",
                amount = BigDecimal("4.00"),
                isTaxable = false,
                editingItemNumber = null,
            )
        )
        advanceUntilIdle()
        val customAmountItem = WooPosCartItemViewState.CustomAmount(
            itemNumber = 1,
            name = "Tip",
            amount = BigDecimal("4.00"),
            formattedAmount = "$4.00",
            isTaxable = false,
        )

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.EditCustomAmountClicked(customAmountItem))
        advanceUntilIdle()

        // THEN
        verify(childrenToParentEventSender).sendToParent(
            ChildToParentEvent.CustomAmountFormRequested(editing = customAmountItem)
        )
    }

    @Test
    fun `given coupon and custom amount in cart, when checkout clicked, then note is not visible until order created`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            val sut = createSut()
            val states = sut.state.captureValues()
            simulateCouponClicked()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isFalse()
        }

    @Test
    fun `given checkout with coupon and custom amount, when order created with whole-cart coupon discount, then note is visible`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            stubCartItemsUpdater()
            val sut = createSut()
            val states = sut.state.captureValues()
            simulateCouponClicked()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()

            // WHEN
            simulateOrderCreated(wholeCartCouponDiscountApplied = true)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isTrue()
        }

    @Test
    fun `given checkout with coupon and custom amount, when order created without coupon discount, then note is not visible`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            stubCartItemsUpdater()
            val sut = createSut()
            val states = sut.state.captureValues()
            simulateCouponClicked()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()

            // WHEN
            simulateOrderCreated(wholeCartCouponDiscountApplied = false)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isFalse()
        }

    @Test
    fun `given coupon and custom amount in cart, when cart is editable, then discount not applied note is not visible`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            val sut = createSut()
            val states = sut.state.captureValues()

            // WHEN
            simulateCouponClicked()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isFalse()
        }

    @Test
    fun `given custom amount without coupon in cart, when order created with whole-cart coupon discount, then note is not visible`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            stubCartItemsUpdater()
            val sut = createSut()
            val states = sut.state.captureValues()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()

            // WHEN
            simulateOrderCreated(wholeCartCouponDiscountApplied = true)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isFalse()
        }

    @Test
    fun `given discount not applied note visible, when back from checkout to cart, then note is not visible`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            stubCartItemsUpdater()
            val sut = createSut()
            val states = sut.state.captureValues()
            simulateCouponClicked()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()
            simulateOrderCreated(wholeCartCouponDiscountApplied = true)
            advanceUntilIdle()
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isTrue()

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.BackClicked)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isFalse()
        }

    @Test
    fun `given order response arriving after back to cart, when checkout clicked again, then stale note is not visible`() =
        runTest {
            // GIVEN
            whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
            stubCartItemsUpdater()
            val sut = createSut()
            val states = sut.state.captureValues()
            simulateCouponClicked()
            simulateCustomAmountSubmitted()
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.BackClicked)
            advanceUntilIdle()
            simulateOrderCreated(wholeCartCouponDiscountApplied = true)
            advanceUntilIdle()

            // WHEN
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()

            // THEN
            assertThat(states.last().isCustomAmountDiscountNotAppliedNoteVisible).isFalse()
        }

    @Test
    fun `given checkout, when order created with discounted line item, then discounted flag is stored`() =
        runTest {
            // GIVEN
            val product = generateWooPosProduct(productId = 23L, productName = "title", amount = "10.0")
            whenever(getProductById(eq(product.remoteId))).thenReturn(product)
            val sut = createSut()
            val states = sut.state.captureValues()
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = product.remoteId),
                    eventForTracking = mockedEventForTracking
                )
            )
            advanceUntilIdle()
            val itemInCart = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first() as WooPosCartItemViewState.Product.Simple
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()
            whenever(cartItemsUpdater(any(), any(), any())).thenReturn(
                WooPosCartItemsUpdater.CartItemsUpdaterResult(
                    updatedItems = listOf(itemInCart.copy(discounted = true)),
                    productsChanged = false,
                    couponsChanged = false,
                    discountsChanged = true,
                )
            )

            // WHEN
            simulateOrderCreated(wholeCartCouponDiscountApplied = false)
            advanceUntilIdle()

            // THEN
            val storedItem = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first() as WooPosCartItemViewState.Product.Simple
            assertThat(storedItem.discounted).isTrue()
        }

    @Test
    fun `given order response arriving after back to cart, when stored, then discounted flag is cleared`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_cart_changes_in_the_cart)).thenReturn("changed")
            val product = generateWooPosProduct(productId = 23L, productName = "title", amount = "10.0")
            whenever(getProductById(eq(product.remoteId))).thenReturn(product)
            val sut = createSut()
            val states = sut.state.captureValues()
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = product.remoteId),
                    eventForTracking = mockedEventForTracking
                )
            )
            advanceUntilIdle()
            val itemInCart = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first() as WooPosCartItemViewState.Product.Simple
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()
            sut.onUIEvent(WooPosCartUIEvent.BackClicked)
            advanceUntilIdle()
            whenever(cartItemsUpdater(any(), any(), any())).thenReturn(
                WooPosCartItemsUpdater.CartItemsUpdaterResult(
                    updatedItems = listOf(itemInCart.copy(name = "new name", discounted = true)),
                    productsChanged = true,
                    couponsChanged = false,
                    discountsChanged = true,
                )
            )

            // WHEN
            simulateOrderCreated(wholeCartCouponDiscountApplied = false)
            advanceUntilIdle()

            // THEN
            val storedItem = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first() as WooPosCartItemViewState.Product.Simple
            assertThat(storedItem.name).isEqualTo("new name")
            assertThat(storedItem.discounted).isFalse()
        }

    @Test
    fun `given discounted item stored at checkout, when back from checkout to cart, then discounted flag is cleared`() =
        runTest {
            // GIVEN
            val product = generateWooPosProduct(productId = 23L, productName = "title", amount = "10.0")
            whenever(getProductById(eq(product.remoteId))).thenReturn(product)
            val sut = createSut()
            val states = sut.state.captureValues()
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ItemClickedInItemsList(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = product.remoteId),
                    eventForTracking = mockedEventForTracking
                )
            )
            advanceUntilIdle()
            val itemInCart = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first() as WooPosCartItemViewState.Product.Simple
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()
            whenever(cartItemsUpdater(any(), any(), any())).thenReturn(
                WooPosCartItemsUpdater.CartItemsUpdaterResult(
                    updatedItems = listOf(itemInCart.copy(discounted = true)),
                    productsChanged = false,
                    couponsChanged = false,
                    discountsChanged = true,
                )
            )
            simulateOrderCreated(wholeCartCouponDiscountApplied = false)
            advanceUntilIdle()

            // WHEN
            parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
            advanceUntilIdle()

            // THEN
            val storedItem = (states.last().body as WooPosCartState.Body.WithItems)
                .itemsInCart.first() as WooPosCartItemViewState.Product.Simple
            assertThat(storedItem.discounted).isFalse()
        }

    @Test
    fun `when OrderCreated with id 55 and total 9_99, then heldOrder is set`() = runTest {
        // GIVEN
        stubCartItemsUpdater()
        val sut = createSut()
        val states = sut.state.captureValues()
        addProductToEmptyCart()
        advanceUntilIdle()
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

        // WHEN
        simulateOrderCreated(wholeCartCouponDiscountApplied = false, orderId = 55L, orderTotal = BigDecimal("9.99"))
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isEqualTo(WooPosHeldOrder(id = 55L, total = BigDecimal("9.99")))
    }

    @Test
    fun `given heldOrder, when an item is added, then heldOrder is null`() = runTest {
        // GIVEN
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)

        // WHEN
        addProductToEmptyCart(productId = 24L)
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given heldOrder, when an item is removed, then heldOrder is null`() = runTest {
        // GIVEN
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)
        val item = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart.first()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ItemRemovedFromCart(item))
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given heldOrder, when clear all clicked, then heldOrder is null`() = runTest {
        // GIVEN
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given heldOrder, when back clicked, then heldOrder is kept`() = runTest {
        // GIVEN
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isEqualTo(WooPosHeldOrder(id = 55L, total = BigDecimal("9.99")))
    }

    @Test
    fun `given heldOrder, when order successfully paid, then heldOrder is null`() = runTest {
        // GIVEN
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.OrderSuccessfullyPaid(ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod.CARD)
        )
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given user left checkout, when OrderCreated arrives, then heldOrder is not set`() = runTest {
        // GIVEN
        stubCartItemsUpdater()
        val sut = createSut()
        val states = sut.state.captureValues()
        addProductToEmptyCart()
        advanceUntilIdle()
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)

        // WHEN
        simulateOrderCreated(wholeCartCouponDiscountApplied = false, orderId = 55L, orderTotal = BigDecimal("9.99"))
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given heldOrder, when a custom amount is edited, then heldOrder is null`() = runTest {
        // GIVEN
        whenever(formatPrice(BigDecimal("7.50"))).thenReturn("$7.50")
        whenever(formatPrice(BigDecimal("8.00"))).thenReturn("$8.00")
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()
        simulateCustomAmountSubmitted()
        advanceUntilIdle()
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        simulateOrderCreated(wholeCartCouponDiscountApplied = false, orderId = 56L, orderTotal = BigDecimal("17.50"))
        advanceUntilIdle()
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)
        val customAmount = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
            .filterIsInstance<WooPosCartItemViewState.CustomAmount>().single()
        assertThat(states.last().heldOrder).isNotNull()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.CustomAmountSubmitted(
                name = "Service",
                amount = BigDecimal("8.00"),
                isTaxable = false,
                editingItemNumber = customAmount.itemNumber,
            )
        )
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given heldOrder and user left checkout, when OrderCreated changes products, then heldOrder is null`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_cart_changes_in_the_cart)).thenReturn("Cart changed")
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()
        sut.onUIEvent(WooPosCartUIEvent.BackClicked)
        val items = (states.last().body as WooPosCartState.Body.WithItems).itemsInCart
        val changedItems = items.map { (it as WooPosCartItemViewState.Product.Simple).copy(price = "$2.00") }
        whenever(cartItemsUpdater(any(), any(), any())).thenReturn(
            WooPosCartItemsUpdater.CartItemsUpdaterResult(
                updatedItems = changedItems,
                productsChanged = true,
                couponsChanged = false,
            )
        )

        // WHEN
        simulateOrderCreated(wholeCartCouponDiscountApplied = false, orderId = 57L, orderTotal = BigDecimal("2.00"))
        advanceUntilIdle()

        // THEN
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given parking enabled, when a product is in cart, then park button visible`() = runTest {
        // GIVEN
        whenever(parkedCartsEnabled()).thenReturn(true)

        // WHEN
        val (_, states) = createSutWithItemsInCart()

        // THEN
        assertThat(states.last().toolbar.isParkButtonVisible).isTrue()
    }

    @Test
    fun `given parking disabled, when a product is in cart, then park button hidden`() = runTest {
        // WHEN
        val (_, states) = createSutWithItemsInCart()

        // THEN
        assertThat(states.last().toolbar.isParkButtonVisible).isFalse()
    }

    @Test
    fun `given a product in cart, when cart moves to CHECKOUT, then park button hidden`() = runTest {
        // GIVEN
        whenever(parkedCartsEnabled()).thenReturn(true)
        val (sut, states) = createSutWithItemsInCart()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)

        // THEN
        assertThat(states.last().cartStatus).isEqualTo(WooPosCartStatus.CHECKOUT)
        assertThat(states.last().toolbar.isParkButtonVisible).isFalse()
    }

    @Test
    fun `when ParkClicked, then ToParkCart sent with the cart's request and ParkCartTapped tracked`() = runTest {
        // GIVEN
        whenever(parkedCartsEnabled()).thenReturn(true)
        val (sut, _) = createSutWithItemsInCart()

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ParkClicked)

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.ParkCartTapped)
        verify(childrenToParentEventSender).sendToParent(
            argThat {
                this is ChildToParentEvent.NavigationEvent.ToParkCart &&
                    request.canPark &&
                    request.itemCount == 1 &&
                    request.items == listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 23L))
            }
        )
    }

    @Test
    fun `given parking enabled, when a product is added, then current cart holds the cart's request`() = runTest {
        // GIVEN
        whenever(parkedCartsEnabled()).thenReturn(true)

        // WHEN
        createSutWithItemsInCart()

        // THEN
        val request = currentCart.request.value
        assertThat(request?.canPark).isTrue()
        assertThat(request?.items).containsExactly(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 23L))
    }

    @Test
    fun `given parking disabled, when a product is added, then current cart is unknown`() = runTest {
        // WHEN
        createSutWithItemsInCart()

        // THEN
        assertThat(currentCart.request.value).isNull()
    }

    @Test
    fun `given parking enabled and checkout, when back from checkout, then current cart can be parked again`() =
        runTest {
            // GIVEN
            whenever(parkedCartsEnabled()).thenReturn(true)
            val (sut, _) = createSutWithItemsInCart()
            sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
            advanceUntilIdle()
            assertThat(currentCart.request.value?.canPark).isFalse()

            // WHEN
            parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
            advanceUntilIdle()

            // THEN
            assertThat(currentCart.request.value?.canPark).isTrue()
        }

    @Test
    fun `when CartParked received, then cart is empty and heldOrder is null`() = runTest {
        // GIVEN
        val sut = createSutWithHeldOrder()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.CartParked)

        // THEN
        assertThat(states.last().body).isEqualTo(WooPosCartState.Body.Empty)
        assertThat(states.last().heldOrder).isNull()
    }

    @Test
    fun `given a cart with items, when saving before resume starts, then the cart can't be used or checked out`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()
            addProductToEmptyCart()

            // WHEN
            parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = true))

            // THEN
            val state = states.last()
            assertThat(state.isSavingBeforeResume).isTrue()
            assertThat(state.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Invisible)
            assertThat(state.areItemsRemovable).isFalse()
            assertThat(state.toolbar.isClearAllButtonVisible).isFalse()
            assertThat(state.toolbar.isParkButtonVisible).isFalse()
        }

    @Test
    fun `given saving before resume, when taps and products arrive, then the cart ignores them`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()
        addProductToEmptyCart(productId = 23L)
        parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = true))

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        addProductToEmptyCart(productId = 24L)

        // THEN
        assertThat(getItemsInCart(states)).hasSize(1)
        verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.CartEmptied)
        verify(
            childrenToParentEventSender,
            never()
        ).sendToParent(argThat { this is ChildToParentEvent.CheckoutClicked })
    }

    @Test
    fun `given saving before resume, when the save fails, then the cart is usable again with the same items`() =
        runTest {
            // GIVEN
            val sut = createSut()
            val states = sut.state.captureValues()
            addProductToEmptyCart()
            val itemsBefore = getItemsInCart(states)
            parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = true))

            // WHEN
            parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = false))
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ParkedCartWarningShown(WooPosParkedCartWarning.SAVE_FAILED)
            )

            // THEN
            val state = states.last()
            assertThat(state.isSavingBeforeResume).isFalse()
            assertThat(state.checkoutButtonState).isEqualTo(WooPosCartState.CheckoutButtonState.Enabled)
            assertThat(state.parkedCartWarning).isEqualTo(WooPosParkedCartWarning.SAVE_FAILED)
            assertThat(getItemsInCart(states)).isEqualTo(itemsBefore)
        }

    @Test
    fun `given saving before resume, when the saved cart arrives, then the cart is usable`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()
        addProductToEmptyCart()
        parentToChildrenMutableSharedFlow.emit(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = true))

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ParkedCartResumed(WooPosResolvedParkedCart(emptyList(), emptyList()))
        )

        // THEN
        assertThat(states.last().isSavingBeforeResume).isFalse()
    }

    @Test
    fun `given the saving state was restored after process death, when the cart starts, then it is usable`() =
        runTest {
            // GIVEN
            savedState["cartViewState"] = WooPosCartState(isSavingBeforeResume = true)

            // WHEN
            val sut = createSut()
            val states = sut.state.captureValues()

            // THEN
            assertThat(states.last().isSavingBeforeResume).isFalse()
        }

    @Test
    fun `when a parked cart warning arrives, then it shows until dismissed`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ParkedCartWarningShown(WooPosParkedCartWarning.ALREADY_RESUMED)
        )
        assertThat(states.last().parkedCartWarning).isEqualTo(WooPosParkedCartWarning.ALREADY_RESUMED)

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ParkedCartWarningDismissed)

        // THEN
        assertThat(states.last().parkedCartWarning).isNull()
    }

    @Test
    fun `given a warning, when the order is paid, then the new cart has no warning`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()
        addProductToEmptyCart()
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ParkedCartWarningShown(WooPosParkedCartWarning.NOT_REMOVED)
        )

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.OrderSuccessfullyPaid(ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod.CASH)
        )

        // THEN
        assertThat(states.last().parkedCartWarning).isNull()
    }

    @Test
    fun `given a warning, when the cart is cleared, then the warning goes`() = runTest {
        // GIVEN
        val sut = createSut()
        val states = sut.state.captureValues()
        addProductToEmptyCart()
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ParkedCartWarningShown(WooPosParkedCartWarning.NOT_REMOVED)
        )

        // WHEN
        sut.onUIEvent(WooPosCartUIEvent.ClearAllClicked)

        // THEN
        assertThat(states.last().parkedCartWarning).isNull()
    }

    @Test
    fun `when ParkedCartResumed with product qty 2, unavailable item and coupon, then body has 2 product rows, 1 error row with No longer available and 1 coupon row`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_parked_carts_item_unavailable))
                .thenReturn("No longer available")
            val product = generateWooPosProduct(productId = 23L, productName = "Shirt", amount = "10.0")
            val coupon = Coupon(
                7L,
                "save10",
                productIds = emptyList(),
                categoryIds = emptyList(),
                restrictions = Coupon.CouponRestrictions(
                    excludedProductIds = emptyList(),
                    excludedCategoryIds = emptyList(),
                    restrictedEmails = emptyList()
                )
            )
            val sut = createSut()
            val states = sut.state.captureValues()

            // WHEN
            parentToChildrenMutableSharedFlow.emit(
                ParentToChildrenEvent.ParkedCartResumed(
                    WooPosResolvedParkedCart(
                        rows = listOf(
                            WooPosResolvedCartRow.Product(product, quantity = 2),
                            WooPosResolvedCartRow.Unavailable(name = "Gone", quantity = 1),
                            WooPosResolvedCartRow.Coupon(coupon),
                        ),
                        missingCouponCodes = emptyList(),
                    )
                )
            )

            // THEN
            val items = getItemsInCart(states)
            assertThat(items.filterIsInstance<WooPosCartItemViewState.Product.Simple>())
                .hasSize(2)
                .allMatch { it.id == 23L && it.name == "Shirt" && it.price == "10.0$" }
            assertThat(items.filterIsInstance<WooPosCartItemViewState.Error>().single())
                .matches { it.name == "Gone" && it.message == "No longer available" }
            assertThat(items.filterIsInstance<WooPosCartItemViewState.Coupon>().single())
                .matches { it.id == 7L && it.name == "save10" && it.summary == "100% off everything" }
            assertThat(items).hasSize(4)
            assertThat(items.first()).isInstanceOf(WooPosCartItemViewState.Coupon::class.java)
            assertThat(items.map { it.itemNumber }.toSet()).hasSize(4)
            assertThat(trackerData.interactionWithCustomerStartedTimestamp).isNotNull()
        }

    @Test
    fun `when ParkedCartResumed with a custom amount, then body has a custom amount row`() = runTest {
        // GIVEN
        whenever(formatPrice(BigDecimal("12.50"))).thenReturn("12.50$")
        val sut = createSut()
        val states = sut.state.captureValues()

        // WHEN
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.ParkedCartResumed(
                WooPosResolvedParkedCart(
                    rows = listOf(
                        WooPosResolvedCartRow.CustomAmount(name = "Tip", amount = BigDecimal("12.50"), isTaxable = true)
                    ),
                    missingCouponCodes = emptyList(),
                )
            )
        )

        // THEN
        assertThat(getItemsInCart(states).single()).isEqualTo(
            WooPosCartItemViewState.CustomAmount(
                itemNumber = 1,
                name = "Tip",
                amount = BigDecimal("12.50"),
                formattedAmount = "12.50$",
                isTaxable = true,
            )
        )
    }

    private suspend fun TestScope.createSutWithHeldOrder(): WooPosCartViewModel {
        stubCartItemsUpdater()
        val sut = createSut()
        addProductToEmptyCart()
        advanceUntilIdle()
        sut.onUIEvent(WooPosCartUIEvent.CheckoutClicked)
        simulateOrderCreated(wholeCartCouponDiscountApplied = false, orderId = 55L, orderTotal = BigDecimal("9.99"))
        advanceUntilIdle()
        return sut
    }

    private suspend fun simulateCustomAmountSubmitted() {
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.CustomAmountSubmitted(
                name = "Service",
                amount = BigDecimal("7.50"),
                isTaxable = false,
                editingItemNumber = null,
            )
        )
    }

    private suspend fun simulateOrderCreated(
        wholeCartCouponDiscountApplied: Boolean,
        orderId: Long = 1L,
        orderTotal: BigDecimal = BigDecimal.ONE,
    ) {
        parentToChildrenMutableSharedFlow.emit(
            ParentToChildrenEvent.OrderCreated(
                WooPosOrderCreatedData(
                    updatedProducts = emptyList(),
                    updatedCoupons = emptyList(),
                    wholeCartCouponDiscountApplied = wholeCartCouponDiscountApplied,
                    orderId = orderId,
                    orderTotal = orderTotal,
                )
            )
        )
    }

    private suspend fun stubCartItemsUpdater() {
        whenever(cartItemsUpdater(any(), any(), any())).thenReturn(
            WooPosCartItemsUpdater.CartItemsUpdaterResult(
                updatedItems = emptyList(),
                productsChanged = false,
                couponsChanged = false,
            )
        )
    }
}
