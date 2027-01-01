package com.woocommerce.android.ui.jetpack

import com.woocommerce.android.ui.jetpack.FetchJetpackStatus.JetpackStatusFetchResponse
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.jetpack.JetpackConnectionData
import org.wordpress.android.fluxc.model.jetpack.JetpackUser
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.JetpackStore
import org.wordpress.android.fluxc.store.JetpackStore.JetpackResult
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.wp.site.SitePluginFixtures.createTestSitePlugin

@ExperimentalCoroutinesApi
class FetchJetpackStatusTest : BaseUnitTest() {
    private val site: SiteModel = mock()
    private val jetpackStore: JetpackStore = mock()
    private val wooCommerceStore: WooCommerceStore = mock()

    private val sut = FetchJetpackStatus(jetpackStore, wooCommerceStore)

    @Test
    fun `given the Jetpack folder was renamed and it is active, when fetching status, then Jetpack is installed`() =
        testBlocking {
            givenJetpackConnectionData()
            whenever(wooCommerceStore.fetchSitePlugins(site)).thenReturn(
                WooResult(listOf(createTestSitePlugin(name = "jetpack-old/jetpack", isActive = true)))
            )

            val result = sut.invoke(site, useApplicationPasswords = false).getOrThrow()

            assertThat((result as JetpackStatusFetchResponse.Success).status.isJetpackInstalled).isTrue
        }

    @Test
    fun `given Jetpack is not listed in the plugins, when fetching status, then Jetpack is not installed`() =
        testBlocking {
            givenJetpackConnectionData()
            whenever(wooCommerceStore.fetchSitePlugins(site)).thenReturn(
                WooResult(listOf(createTestSitePlugin(name = "other-plugin/other-plugin", isActive = true)))
            )

            val result = sut.invoke(site, useApplicationPasswords = false).getOrThrow()

            assertThat((result as JetpackStatusFetchResponse.Success).status.isJetpackInstalled).isFalse
        }

    private suspend fun givenJetpackConnectionData() {
        whenever(jetpackStore.fetchJetpackConnectionData(site, false)).thenReturn(
            JetpackResult(
                JetpackConnectionData(
                    currentUser = JetpackUser(
                        isConnected = false,
                        isMaster = false,
                        username = "",
                        wpcomId = 0L,
                        wpcomUsername = "",
                        wpcomEmail = ""
                    ),
                    blogId = null,
                    isSiteRegistered = true,
                    connectionOwner = null
                )
            )
        )
    }
}
