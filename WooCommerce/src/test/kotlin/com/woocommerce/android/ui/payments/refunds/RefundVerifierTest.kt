package com.woocommerce.android.ui.payments.refunds

import com.woocommerce.android.WooException
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.refunds.WCRefundModel
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCRefundStore
import java.math.BigDecimal
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class RefundVerifierTest : BaseUnitTest() {
    private val selectedSite: SelectedSite = mock { on { get() } doReturn SiteModel() }
    private val refundStore: WCRefundStore = mock()
    private val verifier = RefundVerifier(selectedSite, refundStore)

    @Test
    fun `given order has refunds, when fetching refund ids, then ids from the store are returned`() = testBlocking {
        givenRefunds(refund(1L, "10.00"), refund(2L, "5.00"))

        assertThat(verifier.fetchRefundIds(ORDER_ID).getOrNull()).containsExactly(1L, 2L)
    }

    @Test
    fun `given store returns an error, when fetching or checking refunds, then failure is returned`() = testBlocking {
        val error = WooError(WooErrorType.TIMEOUT, BaseRequest.GenericErrorType.TIMEOUT)
        whenever(refundStore.fetchAllRefunds(any(), eq(ORDER_ID), any(), any())).thenReturn(WooResult(error))

        assertThat(verifier.fetchRefundIds(ORDER_ID).exceptionOrNull()).isInstanceOf(WooException::class.java)
        assertThat(verifier.findNewRefund(ORDER_ID, emptyList(), BigDecimal.TEN).isFailure).isTrue()
    }

    @Test
    fun `given new refund with the same amount, when checking, then it is found regardless of scale`() = testBlocking {
        givenRefunds(refund(2L, "10.00"), refund(1L, "10.00"))

        val result = verifier.findNewRefund(ORDER_ID, listOf(1L), BigDecimal("10"))

        assertThat(result.getOrThrow()?.id).isEqualTo(2L)
    }

    @Test
    fun `given only a known refund has the same amount, when checking, then nothing is found`() = testBlocking {
        givenRefunds(refund(1L, "10.00"))

        val result = verifier.findNewRefund(ORDER_ID, listOf(1L), BigDecimal("10"))

        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrNull()).isNull()
    }

    @Test
    fun `given new refund with another amount, when checking, then nothing is found`() = testBlocking {
        givenRefunds(refund(2L, "9.99"))

        val result = verifier.findNewRefund(ORDER_ID, emptyList(), BigDecimal("10"))

        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrNull()).isNull()
    }

    @Test
    fun `given amount has more decimals than the store keeps, when checking, then rounded refund is found`() =
        testBlocking {
            givenRefunds(refund(2L, "3.33"))

            val result = verifier.findNewRefund(ORDER_ID, emptyList(), BigDecimal("3.33333333"))

            assertThat(result.getOrThrow()?.id).isEqualTo(2L)
        }

    private suspend fun givenRefunds(vararg refunds: WCRefundModel) {
        whenever(refundStore.fetchAllRefunds(any(), eq(ORDER_ID), any(), any())).thenReturn(WooResult(refunds.toList()))
    }

    private fun refund(id: Long, amount: String) = WCRefundModel(
        id = id,
        dateCreated = Date(),
        amount = BigDecimal(amount),
        reason = "",
        automaticGatewayRefund = false,
        items = emptyList(),
        shippingLineItems = emptyList(),
        feeLineItems = emptyList()
    )

    private companion object {
        const val ORDER_ID = 1L
    }
}
