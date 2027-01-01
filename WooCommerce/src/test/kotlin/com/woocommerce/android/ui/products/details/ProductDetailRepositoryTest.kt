package com.woocommerce.android.ui.products.details

import com.woocommerce.android.WooException
import com.woocommerce.android.model.ProductAggregate
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.products.ProductTestUtils
import com.woocommerce.android.ui.products.details.ProductDetailRepository.AddProductResult
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import org.json.JSONObject
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.action.WCProductAction
import org.wordpress.android.fluxc.annotations.action.Action
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType.NETWORK_ERROR
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType.API_ERROR
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType.INVALID_RESPONSE
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCGlobalAttributeStore
import org.wordpress.android.fluxc.store.WCProductStore
import org.wordpress.android.fluxc.store.WCProductStore.FetchSingleProductPayload
import org.wordpress.android.fluxc.store.WCProductStore.OnProductChanged
import org.wordpress.android.fluxc.store.WCProductStore.OnProductCreated
import org.wordpress.android.fluxc.store.WCProductStore.ProductError
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType
import org.wordpress.android.fluxc.store.WCProductStore.UpdateProductPayload
import org.wordpress.android.fluxc.store.WCTaxStore
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType.INVALID_RESPONSE as INVALID_RESPONSE_ORIGINAL

@OptIn(ExperimentalCoroutinesApi::class)
class ProductDetailRepositoryTest : BaseUnitTest() {
    private val site = SiteModel()
    private val productStore: WCProductStore = mock()
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn site
    }
    private val dispatcher: Dispatcher = mock()
    private val sut = ProductDetailRepository(
        dispatcher = dispatcher,
        productStore = productStore,
        globalAttributeStore = mock<WCGlobalAttributeStore>(),
        selectedSite = selectedSite,
        taxStore = mock<WCTaxStore>()
    )

    @Test
    fun `given product store duplication succeeds, when duplicating product, then return successful ID`() = testBlocking {
        // GIVEN
        givenProductStoreReturns(WooResult(DUPLICATED_PRODUCT_ID))

        // WHEN
        val result = sut.duplicateProduct(SOURCE_PRODUCT_ID)

        // THEN
        assertThat(result).isEqualTo(Result.success(DUPLICATED_PRODUCT_ID))
    }

    @Test
    fun `given product store duplication fails, when duplicating product, then preserve exact error in failure`() =
        testBlocking {
            // GIVEN
            val expectedError = WooError(
                type = API_ERROR,
                original = NETWORK_ERROR,
                message = "Unable to duplicate product",
                apiErrorCode = "woocommerce_rest_product_invalid_id",
                errorData = mock<JSONObject>()
            )
            givenProductStoreReturns(WooResult(expectedError))

            // WHEN
            val result = sut.duplicateProduct(SOURCE_PRODUCT_ID)

            // THEN
            assertThat(result.exceptionOrNull()).isInstanceOf(WooException::class.java)
            assertThat((result.exceptionOrNull() as WooException).error).isEqualTo(expectedError)
        }

    @Test
    fun `given product store duplication returns no model or error, when duplicating product, then return invalid response failure`() =
        testBlocking {
            // GIVEN
            givenProductStoreReturns(WooResult())

            // WHEN
            val result = sut.duplicateProduct(SOURCE_PRODUCT_ID)

            // THEN
            assertThat(result.exceptionOrNull()).isInstanceOf(WooException::class.java)
            val error = (result.exceptionOrNull() as WooException).error
            assertThat(error.type).isEqualTo(INVALID_RESPONSE)
            assertThat(error.original).isEqualTo(INVALID_RESPONSE_ORIGINAL)
        }

    @Test
    fun `given the store creates the product, when adding a product, then return its remote id`() = testBlocking {
        // GIVEN
        givenStoreRespondsToAddProduct(OnProductCreated(remoteProductId = NEW_PRODUCT_ID))

        // WHEN
        val result = sut.addProduct(ProductTestUtils.generateProduct(productId = 0L))

        // THEN
        assertThat(result).isEqualTo(AddProductResult.Success(NEW_PRODUCT_ID))
    }

    @Test
    fun `given the store rejects the product, when adding a product, then return the store error`() = testBlocking {
        // GIVEN
        val storeError = ProductError(type = ProductErrorType.INVALID_GLOBAL_UNIQUE_ID, message = "Duplicated GTIN")
        givenStoreRespondsToAddProduct(OnProductCreated().apply { error = storeError })

        // WHEN
        val result = sut.addProduct(ProductTestUtils.generateProduct(productId = 0L))

        // THEN
        assertThat(result).isEqualTo(AddProductResult.Failure(storeError))
    }

    @Test
    fun `given the store never responds, when adding a product, then return a failure without a store error`() =
        testBlocking {
            // WHEN
            val result = sut.addProduct(ProductTestUtils.generateProduct(productId = 0L))

            // THEN
            assertThat(result).isEqualTo(AddProductResult.Failure(error = null))
        }

    @Test
    fun `given a store is passed, when fetching product, then fetch and read it from that store`() = testBlocking {
        val otherSite = SiteModel().apply { id = OTHER_SITE_ID }
        val payload = argumentCaptor<FetchSingleProductPayload>()
        whenever(productStore.fetchSingleProduct(payload.capture())).thenReturn(OnProductChanged())

        sut.fetchAndGetProduct(otherSite, PRODUCT_ID)

        assertThat(payload.firstValue.site).isEqualTo(otherSite)
        verify(productStore).getProduct(otherSite, PRODUCT_ID)
    }

    @Test
    fun `given a store is passed, when updating product, then read the cached product and send it to that store`() =
        testBlocking {
            val otherSite = SiteModel().apply { id = OTHER_SITE_ID }
            val aggregate = ProductAggregate(ProductTestUtils.generateProduct(PRODUCT_ID), null)

            val job = launch { sut.updateProduct(otherSite, aggregate) }

            verify(productStore).getProduct(otherSite, PRODUCT_ID)
            val action = argumentCaptor<Action<*>>()
            verify(dispatcher).dispatch(action.capture())
            assertThat((action.firstValue.payload as UpdateProductPayload).site).isEqualTo(otherSite)
            job.cancel()
        }

    private fun givenStoreRespondsToAddProduct(event: OnProductCreated) {
        event.causeOfChange = WCProductAction.ADDED_PRODUCT
        doAnswer { sut.onProductCreated(event) }.whenever(dispatcher).dispatch(any<Action<*>>())
    }

    private suspend fun givenProductStoreReturns(result: WooResult<Long>) {
        whenever(productStore.duplicateProduct(site, SOURCE_PRODUCT_ID)).thenReturn(result)
    }

    private companion object {
        const val SOURCE_PRODUCT_ID = 42L
        const val DUPLICATED_PRODUCT_ID = 84L
        const val NEW_PRODUCT_ID = 126L
        const val PRODUCT_ID = 5L
        const val OTHER_SITE_ID = 2
    }
}
