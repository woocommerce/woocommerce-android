package com.woocommerce.android.ui.woopos.common.data

import com.woocommerce.android.WooException
import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.LocalOrRemoteId.RemoteId
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.persistence.entity.CouponEntity
import org.wordpress.android.fluxc.persistence.entity.CouponWithEmails
import org.wordpress.android.fluxc.store.CouponStore

class WooPosGetCouponByCodeTest {
    private val siteModel = SiteModel()
    private val store: CouponStore = mock()
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn siteModel
    }

    private val sut = WooPosGetCouponByCode(store, selectedSite)

    @Test
    fun `given coupon exists, when invoked, then returns it`() = runTest {
        // GIVEN
        val entity = CouponEntity(id = RemoteId(7L), localSiteId = LocalId(0), code = CODE)
        whenever(store.getCouponByCode(siteModel, CODE)).thenReturn(WooResult(CouponWithEmails(entity, emptyList())))

        // WHEN
        val result = sut(CODE)

        // THEN
        assertThat(result.getOrNull()?.id).isEqualTo(7L)
        assertThat(result.getOrNull()?.code).isEqualTo(CODE)
    }

    @Test
    fun `given coupon does not exist, when invoked, then succeeds with null`() = runTest {
        // GIVEN
        val notFound: CouponWithEmails? = null
        whenever(store.getCouponByCode(siteModel, CODE)).thenReturn(WooResult(notFound))

        // WHEN
        val result = sut(CODE)

        // THEN
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrNull()).isNull()
    }

    @Test
    fun `given lookup fails, when invoked, then returns failure`() = runTest {
        // GIVEN
        val error = WooError(WooErrorType.GENERIC_ERROR, GenericErrorType.NETWORK_ERROR)
        whenever(store.getCouponByCode(siteModel, CODE)).thenReturn(WooResult(error))

        // WHEN
        val result = sut(CODE)

        // THEN
        assertThat(result.exceptionOrNull()).isInstanceOf(WooException::class.java)
    }

    private companion object {
        const val CODE = "save10"
    }
}
