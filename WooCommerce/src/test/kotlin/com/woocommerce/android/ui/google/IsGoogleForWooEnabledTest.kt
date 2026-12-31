package com.woocommerce.android.ui.google

import com.google.gson.Gson
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.WCSSRModelCachingFetcher
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCSSRModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult

@ExperimentalCoroutinesApi
class IsGoogleForWooEnabledTest : BaseUnitTest() {
    private val site: SiteModel = mock()
    private val selectedSite: SelectedSite = mock()
    private val googleRepository: GoogleRepository = mock()
    private val ssrFetcher: WCSSRModelCachingFetcher = mock()

    private val sut = IsGoogleForWooEnabled(selectedSite, googleRepository, ssrFetcher, Gson())

    @Test
    fun `given the Google for WooCommerce folder was renamed, when checking, then it is enabled`() = testBlocking {
        whenever(selectedSite.get()).thenReturn(site)
        whenever(ssrFetcher.load(site)).thenReturn(
            WooResult(
                model = WCSSRModel(
                    remoteSiteId = 1,
                    activePlugins = """[{"plugin":"renamed-folder/google-listings-and-ads.php","version":"2.8.0"}]"""
                )
            )
        )
        whenever(googleRepository.isGoogleAdsAccountConnected()).thenReturn(true)

        assertTrue(sut.invoke())
    }

    @Test
    fun `given Google for WooCommerce is not active, when checking, then it is not enabled`() = testBlocking {
        whenever(selectedSite.get()).thenReturn(site)
        whenever(ssrFetcher.load(site)).thenReturn(
            WooResult(
                model = WCSSRModel(
                    remoteSiteId = 1,
                    activePlugins = """[{"plugin":"other-plugin/other-plugin.php","version":"2.8.0"}]"""
                )
            )
        )

        assertFalse(sut.invoke())
        verify(googleRepository, never()).isGoogleAdsAccountConnected()
    }
}
