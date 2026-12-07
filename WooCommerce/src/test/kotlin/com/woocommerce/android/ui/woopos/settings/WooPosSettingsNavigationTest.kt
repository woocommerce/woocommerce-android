package com.woocommerce.android.ui.woopos.settings

import androidx.lifecycle.SavedStateHandle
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
        val payment = entry("paymentsuccess")
        val settings = entry(SETTINGS_ROUTE)
        whenever(controller.currentBackStackEntry).thenReturn(payment)
        whenever(controller.previousBackStackEntry).thenReturn(settings)

        // WHEN
        controller.closeSettingsOnLock()

        // THEN
        verify(controller, never()).popBackStack(SETTINGS_ROUTE, inclusive = true)
    }

    @Test
    fun `given ordinary Settings is open, when POS locks, then POS returns to the register`() {
        // GIVEN
        val settings = entry(SETTINGS_ROUTE)
        whenever(controller.currentBackStackEntry).thenReturn(settings)

        // WHEN
        controller.closeSettingsOnLock()

        // THEN
        verify(controller).popBackStack(SETTINGS_ROUTE, inclusive = true)
    }

    @Test
    fun `given Settings shows a dialog kept behind the lock, when POS locks, then Settings stays`() {
        // GIVEN
        val settings = entry(SETTINGS_ROUTE, keepsDialog = true)
        whenever(controller.currentBackStackEntry).thenReturn(settings)

        // WHEN
        controller.closeSettingsOnLock()

        // THEN
        verify(controller, never()).popBackStack(SETTINGS_ROUTE, inclusive = true)
    }

    @Test
    fun `given a page opened from Settings, when POS locks, then the page and Settings close together`() {
        // GIVEN
        val web = entry(WEBVIEW_DESTINATION)
        val settings = entry(SETTINGS_ROUTE)
        whenever(controller.currentBackStackEntry).thenReturn(web)
        whenever(controller.previousBackStackEntry).thenReturn(settings)

        // WHEN
        controller.closeSettingsOnLock()

        // THEN
        verify(controller).popBackStack(SETTINGS_ROUTE, inclusive = true)
    }

    private fun entry(route: String, keepsDialog: Boolean = false): NavBackStackEntry {
        val savedState = SavedStateHandle(mapOf(KEEP_BEHIND_LOCK_KEY to keepsDialog))
        val destination = mock<NavDestination> { on { this.route } doReturn route }
        return mock {
            on { this.destination } doReturn destination
            on { savedStateHandle } doReturn savedState
        }
    }
}
