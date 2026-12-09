package com.woocommerce.android.ui.woopos.settings

import androidx.navigation.NavBackStackEntry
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
    fun `given a payment result is open, when POS locks, then the payment result stays`() {
        // GIVEN
        val payment = destination("paymentsuccess")
        val settings = entry(SETTINGS_ROUTE)
        whenever(controller.currentDestination).thenReturn(payment)
        whenever(controller.previousBackStackEntry).thenReturn(settings)

        // WHEN
        controller.closeSettingsWebPageOnLock()

        // THEN
        verify(controller, never()).popBackStack()
    }

    @Test
    fun `given Settings is open, when POS locks, then Settings stays`() {
        // GIVEN
        val settings = destination(SETTINGS_ROUTE)
        whenever(controller.currentDestination).thenReturn(settings)

        // WHEN
        controller.closeSettingsWebPageOnLock()

        // THEN
        verify(controller, never()).popBackStack()
    }

    @Test
    fun `given a web page opened from Settings, when POS locks, then only the web page closes`() {
        // GIVEN
        val web = destination(WEBVIEW_DESTINATION)
        val settings = entry(SETTINGS_ROUTE)
        whenever(controller.currentDestination).thenReturn(web)
        whenever(controller.previousBackStackEntry).thenReturn(settings)

        // WHEN
        controller.closeSettingsWebPageOnLock()

        // THEN
        verify(controller).popBackStack()
    }

    @Test
    fun `given a web page outside Settings, when POS locks, then the Settings rule leaves it alone`() {
        // GIVEN
        val web = destination(WEBVIEW_DESTINATION)
        val home = entry("home")
        whenever(controller.currentDestination).thenReturn(web)
        whenever(controller.previousBackStackEntry).thenReturn(home)

        // WHEN
        controller.closeSettingsWebPageOnLock()

        // THEN
        verify(controller, never()).popBackStack()
    }

    private fun entry(route: String): NavBackStackEntry {
        val destination = destination(route)
        return mock { on { this.destination } doReturn destination }
    }

    private fun destination(route: String): NavDestination = mock { on { this.route } doReturn route }
}
