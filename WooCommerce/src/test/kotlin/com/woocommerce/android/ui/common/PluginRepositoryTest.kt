package com.woocommerce.android.ui.common

import com.woocommerce.android.FakeDispatcher
import com.woocommerce.android.model.WooPlugin
import com.woocommerce.android.ui.common.PluginRepository.PluginStatus.PluginActivated
import com.woocommerce.android.ui.common.PluginRepository.PluginStatus.PluginInstallFailed
import com.woocommerce.android.ui.common.PluginRepository.PluginStatus.PluginInstalled
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.action.PluginAction
import org.wordpress.android.fluxc.annotations.action.Action
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.PluginStore.ConfigureSitePluginPayload
import org.wordpress.android.fluxc.store.PluginStore.FetchSitePluginError
import org.wordpress.android.fluxc.store.PluginStore.FetchSitePluginErrorType
import org.wordpress.android.fluxc.store.PluginStore.FetchedSitePluginPayload
import org.wordpress.android.fluxc.store.PluginStore.OnSitePluginConfigured
import org.wordpress.android.fluxc.store.PluginStore.OnSitePluginFetched
import org.wordpress.android.fluxc.store.PluginStore.OnSitePluginInstalled
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.store.WooCommerceStore.WooPlugin.WOO_PAYMENTS
import org.wordpress.android.fluxc.wp.site.SitePluginFixtures.createTestSitePlugin

@OptIn(ExperimentalCoroutinesApi::class)
class PluginRepositoryTest : BaseUnitTest() {
    private val dispatcher = spy(FakeDispatcher())
    private val wooCommerceStore: WooCommerceStore = mock()
    private val repository = PluginRepository(dispatcher, mock(), wooCommerceStore)
    private val site = SiteModel()

    @Test
    fun `given an inactive copy in a renamed folder, when installing, then activate it by its real path`() =
        testBlocking {
            val renamedCopy = createTestSitePlugin(name = RENAMED_NAME, isActive = false)
            givenResponse(PluginAction.FETCH_SITE_PLUGIN, OnSitePluginFetched(FetchedSitePluginPayload(renamedCopy)))
            givenResponse(PluginAction.CONFIGURE_SITE_PLUGIN, OnSitePluginConfigured(site, RENAMED_NAME, SLUG))

            val statuses = repository.installPlugin(site, SLUG, WOO_PAYMENTS.pluginName).toList()

            assertThat(statuses).containsExactly(PluginInstalled(SLUG), PluginActivated(RENAMED_NAME))
            val actions = dispatchedActions()
            assertThat(actions.map { it.type })
                .containsExactly(PluginAction.FETCH_SITE_PLUGIN, PluginAction.CONFIGURE_SITE_PLUGIN)
            assertThat((actions.last().payload as ConfigureSitePluginPayload).pluginName).isEqualTo(RENAMED_NAME)
        }

    @Test
    fun `given the plugin is not installed, when installing, then install it`() = testBlocking {
        givenResponse(PluginAction.FETCH_SITE_PLUGIN, OnSitePluginFetched(FetchedSitePluginPayload(null)))
        givenResponse(
            PluginAction.INSTALL_SITE_PLUGIN,
            OnSitePluginInstalled(site, SLUG),
            OnSitePluginConfigured(site, WOO_PAYMENTS.pluginName, SLUG)
        )

        val statuses = repository.installPlugin(site, SLUG, WOO_PAYMENTS.pluginName).toList()

        assertThat(statuses).containsExactly(PluginInstalled(SLUG), PluginActivated(WOO_PAYMENTS.pluginName))
        assertThat(dispatchedActions().map { it.type })
            .containsExactly(PluginAction.FETCH_SITE_PLUGIN, PluginAction.INSTALL_SITE_PLUGIN)
    }

    @Test
    fun `given the plugin lookup fails, when installing, then retry and fail without installing`() = testBlocking {
        val error = FetchSitePluginError(FetchSitePluginErrorType.UNAUTHORIZED, "Not allowed").apply { errorCode = 403 }
        val payload = FetchedSitePluginPayload(WOO_PAYMENTS.pluginName, error)
        givenResponse(PluginAction.FETCH_SITE_PLUGIN, OnSitePluginFetched(payload).apply { this.error = error })

        val statuses = repository.installPlugin(site, SLUG, WOO_PAYMENTS.pluginName).toList()

        assertThat(statuses).containsExactly(PluginInstallFailed("Not allowed", "UNAUTHORIZED", 403))
        assertThat(dispatchedActions().map { it.type }).hasSize(3).containsOnly(PluginAction.FETCH_SITE_PLUGIN)
    }

    @Test
    fun `given a renamed folder, when getting the plugins info, then the plugin is found by its default name`() =
        testBlocking {
            whenever(wooCommerceStore.getSitePlugins(site, listOf(WOO_PAYMENTS)))
                .thenReturn(mapOf(WOO_PAYMENTS to createTestSitePlugin(name = RENAMED_NAME, version = "9.3.0")))

            val result = repository.getPluginsInfo(site, listOf(WOO_PAYMENTS))

            assertThat(result[WOO_PAYMENTS.pluginName])
                .isEqualTo(WooPlugin(isInstalled = true, isActive = true, version = "9.3.0"))
        }

    private fun CoroutineScope.givenResponse(action: PluginAction, vararg events: Any) {
        dispatcher.registerActionHandler(action) {
            launch {
                delay(1)
                events.forEach { emitChange(it) }
            }
        }
    }

    private fun dispatchedActions(): List<Action<*>> = argumentCaptor<Action<*>> {
        verify(dispatcher, atLeastOnce()).dispatch(capture())
    }.allValues

    private companion object {
        const val SLUG = "woocommerce-payments"
        const val RENAMED_NAME = "woocommerce-payments-renamed/woocommerce-payments"
    }
}
