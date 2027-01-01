package com.woocommerce.android.ui.sitepicker

import com.woocommerce.android.ui.sitepicker.SitePickerRepository.FetchSiteInfoException
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.SiteStore.ConnectSiteConnectionPayload
import org.wordpress.android.fluxc.store.SiteStore.SiteError
import org.wordpress.android.fluxc.store.SiteStore.SiteErrorType
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.util.AppLog

@OptIn(ExperimentalCoroutinesApi::class)
class SitePickerRepositoryTest : BaseUnitTest() {
    private val siteStore: SiteStore = mock()
    private val wooCommerceStore: WooCommerceStore = mock()

    private val sut = SitePickerRepository(
        siteStore = siteStore,
        wooCommerceStore = wooCommerceStore,
    )

    @Before
    fun setUp() = testBlocking {
        whenever(siteStore.fetchConnectSiteConnectionSync(SITE_URL))
            .thenReturn(ConnectSiteConnectionPayload(SITE_URL, isJetpackConnected = true))
    }

    @Test
    fun `given connected site, when fetchIsJetpackConnected, then returns true`() = testBlocking {
        // WHEN
        val result = sut.fetchIsJetpackConnected(SITE_URL)

        // THEN
        assertThat(result.getOrNull()).isTrue()
    }

    @Test
    fun `given not connected site, when fetchIsJetpackConnected, then returns false`() = testBlocking {
        // GIVEN
        whenever(siteStore.fetchConnectSiteConnectionSync(SITE_URL))
            .thenReturn(ConnectSiteConnectionPayload(SITE_URL, isJetpackConnected = false))

        // WHEN
        val result = sut.fetchIsJetpackConnected(SITE_URL)

        // THEN
        assertThat(result.getOrNull()).isFalse()
    }

    @Test
    fun `given error payload, when fetchIsJetpackConnected, then returns FetchSiteInfoException`() = testBlocking {
        // GIVEN
        whenever(siteStore.fetchConnectSiteConnectionSync(SITE_URL))
            .thenReturn(ConnectSiteConnectionPayload(SITE_URL, SiteError(SiteErrorType.INVALID_SITE, ERROR_MESSAGE)))

        // WHEN
        val result = Mockito.mockStatic(AppLog::class.java).use {
            sut.fetchIsJetpackConnected(SITE_URL)
        }

        // THEN
        val exception = result.exceptionOrNull()
        assertThat(exception).isInstanceOf(FetchSiteInfoException::class.java)
        assertThat((exception as FetchSiteInfoException).type).isEqualTo(SiteErrorType.INVALID_SITE)
        assertThat(exception.message).isEqualTo(ERROR_MESSAGE)
    }

    private companion object {
        const val SITE_URL = "https://shop.store.com"
        const val ERROR_MESSAGE = "error"
    }
}
