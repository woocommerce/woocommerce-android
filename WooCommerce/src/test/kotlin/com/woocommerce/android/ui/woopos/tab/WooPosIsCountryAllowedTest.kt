package com.woocommerce.android.ui.woopos.tab

import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.WooCommerceStore

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosIsCountryAllowedTest {

    private val site = SiteModel().apply { id = 1 }
    private val selectedSite: SelectedSite = mock { on { getOrNull() } doReturn site }
    private val wooCommerceStore: WooCommerceStore = mock()

    private val sut = WooPosIsCountryAllowed(
        selectedSite = selectedSite,
        wooCommerceStore = wooCommerceStore,
    )

    @Test
    fun `given supported country, when invoked, then returns true`() = runTest {
        whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn("US")

        assertThat(sut()).isTrue
    }

    @Test
    fun `given POS-supported country, when invoked, then returns true for each supported country`() =
        runTest {
            listOf("US", "PR", "GB", "CA", "IE", "NL", "SG", "NZ", "FI", "LU", "AU").forEach { countryCode ->
                whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn(countryCode)

                assertThat(sut())
                    .describedAs("$countryCode should be allowed")
                    .isTrue
            }
        }

    @Test
    fun `given lowercase country code, when invoked, then matches case-insensitively`() = runTest {
        whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn("gb")

        assertThat(sut()).isTrue
    }

    @Test
    fun `given unsupported country, when invoked, then returns false`() = runTest {
        whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn("JP")

        assertThat(sut()).isFalse
    }

    @Test
    fun `given fiscalization-only country, when invoked, then returns false`() = runTest {
        listOf("AT", "BE", "FR", "IT", "DE", "PT", "ES").forEach { countryCode ->
            whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn(countryCode)

            assertThat(sut())
                .describedAs("$countryCode should not be allowed")
                .isFalse
        }
    }

    @Test
    fun `given no selected site, when invoked, then returns false`() = runTest {
        whenever(selectedSite.getOrNull()).thenReturn(null)

        assertThat(sut()).isFalse
    }

    @Test
    fun `given cached country code present, when invoked, then does not fetch general settings`() = runTest {
        whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn("CA")

        assertThat(sut()).isTrue
        verify(wooCommerceStore, never()).fetchSiteGeneralSettings(site)
    }

    @Test
    fun `given country code missing, when invoked, then fetches general settings and re-reads country`() = runTest {
        whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn(null, "CA")

        assertThat(sut()).isTrue
        verify(wooCommerceStore).fetchSiteGeneralSettings(site)
    }

    @Test
    fun `given country code missing even after fetch, when invoked, then returns false`() = runTest {
        whenever(wooCommerceStore.getStoreCountryCode(site)).thenReturn(null)

        assertThat(sut()).isFalse
        verify(wooCommerceStore).fetchSiteGeneralSettings(site)
    }
}
