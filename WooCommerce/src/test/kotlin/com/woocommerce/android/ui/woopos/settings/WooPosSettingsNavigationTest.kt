package com.woocommerce.android.ui.woopos.settings

import androidx.navigation.NavController
import androidx.navigation.NavDestination
import com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.WEBVIEW_DESTINATION
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class WooPosSettingsNavigationTest {
    private val controller: NavController = mock()

    @Test
    fun `given Settings is open, when POS locks, then Settings stays`() {
        // GIVEN
        val settings = destination(SETTINGS_ROUTE)
        whenever(controller.currentDestination).thenReturn(settings)

        // WHEN
        controller.closeWebPageOnLock()

        // THEN
        verify(controller, never()).popBackStack()
    }

    @Test
    fun `given a web page opened from Settings, when POS locks, then the web page closes`() {
        // GIVEN
        val web = destination(WEBVIEW_DESTINATION)
        whenever(controller.currentDestination).thenReturn(web)

        // WHEN
        controller.closeWebPageOnLock()

        // THEN
        verify(controller).popBackStack()
    }

    private fun destination(route: String): NavDestination = mock { on { this.route } doReturn route }
}
