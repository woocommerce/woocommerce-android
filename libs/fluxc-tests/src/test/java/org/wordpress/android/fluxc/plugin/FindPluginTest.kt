package org.wordpress.android.fluxc.plugin

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.model.plugin.findPlugin
import org.wordpress.android.fluxc.wp.site.SitePluginFixtures.createTestSitePlugin

class FindPluginTest {
    @Test
    fun `given the plugin folder was renamed, when finding the plugin, then return the renamed copy`() {
        val renamedCopy = createTestSitePlugin(name = RENAMED_PATH, isActive = false)

        val result = listOf(renamedCopy).findPlugin(DEFAULT_PATH)

        assertThat(result).isEqualTo(renamedCopy)
    }

    @Test
    fun `given two copies, when finding the plugin, then return the active copy`() {
        val defaultCopy = createTestSitePlugin(name = DEFAULT_PATH, isActive = false)
        val activeRenamedCopy = createTestSitePlugin(name = RENAMED_PATH, isActive = true)

        val result = listOf(defaultCopy, activeRenamedCopy).findPlugin(DEFAULT_PATH)

        assertThat(result).isEqualTo(activeRenamedCopy)
    }

    @Test
    fun `given two inactive copies, when finding the plugin, then return the copy in the default folder`() {
        val renamedCopy = createTestSitePlugin(name = RENAMED_PATH, isActive = false)
        val defaultCopy = createTestSitePlugin(name = DEFAULT_PATH, isActive = false)

        val result = listOf(renamedCopy, defaultCopy).findPlugin(DEFAULT_PATH)

        assertThat(result).isEqualTo(defaultCopy)
    }

    @Test
    fun `given a plugin with a similar file name, when finding the plugin, then return null`() {
        val similarPlugin = createTestSitePlugin(name = "woocommerce-gift-cards-pro/woocommerce-gift-cards-pro")

        val result = listOf(similarPlugin).findPlugin(DEFAULT_PATH)

        assertThat(result).isNull()
    }

    private companion object {
        const val DEFAULT_PATH = "woocommerce-gift-cards/woocommerce-gift-cards"
        const val RENAMED_PATH = "woocommerce-gift-cards-old/woocommerce-gift-cards"
    }
}
