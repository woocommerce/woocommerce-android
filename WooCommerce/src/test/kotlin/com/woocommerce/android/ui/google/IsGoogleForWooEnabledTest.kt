package com.woocommerce.android.ui.google

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.plugin.SitePluginModel
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.wp.site.SitePluginFixtures.createTestSitePlugin

@ExperimentalCoroutinesApi
class IsGoogleForWooEnabledTest : BaseUnitTest() {
    private val selectedSite: SelectedSite = mock()
    private val googleRepository: GoogleRepository = mock()
    private val wooCommerceStore: WooCommerceStore = mock()
    private val site: SiteModel = mock()

    private lateinit var sut: IsGoogleForWooEnabled

    @Before
    fun setUp() {
        whenever(selectedSite.get()).thenReturn(site)
        sut = IsGoogleForWooEnabled(selectedSite, googleRepository, wooCommerceStore)
    }

    private fun googleForWoo(version: String = "2.7.7", isActive: Boolean = true) = createTestSitePlugin(
        name = "google-listings-and-ads/google-listings-and-ads",
        version = version,
        isActive = isActive
    )

    @Test
    fun `given an active supported plugin, when invoked, then returns whether the Ads account is connected`() =
        testBlocking {
            whenever(wooCommerceStore.getSitePlugins(site)).thenReturn(listOf(googleForWoo()))

            whenever(googleRepository.isGoogleAdsAccountConnected()).thenReturn(true)
            assertThat(sut()).isTrue()

            whenever(googleRepository.isGoogleAdsAccountConnected()).thenReturn(false)
            assertThat(sut()).isFalse()
        }

    @Test
    fun `given no eligible plugin, when invoked, then returns false without checking the Ads account`() =
        testBlocking {
            val ineligible: List<List<SitePluginModel>> = listOf(
                emptyList(),
                listOf(googleForWoo(isActive = false)),
                listOf(googleForWoo(version = "2.7.6")),
                listOf(createTestSitePlugin(name = "woocommerce/woocommerce", version = "10.0.0"))
            )

            ineligible.forEach { plugins ->
                whenever(wooCommerceStore.getSitePlugins(site)).thenReturn(plugins)
                assertThat(sut()).describedAs(plugins.toString()).isFalse()
            }
            verify(googleRepository, never()).isGoogleAdsAccountConnected()
        }
}
