package com.woocommerce.android.ui.common.webview

import android.content.Context
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.navigation.NavController
import androidx.navigation.NavDirections
import androidx.navigation.fragment.findNavController
import com.woocommerce.android.NavGraphMainDirections
import com.woocommerce.android.NavGraphPaymentFlowDirections
import com.woocommerce.android.NavGraphSettingsDirections
import com.woocommerce.android.R
import com.woocommerce.android.extensions.findNavController
import com.woocommerce.android.ui.common.webview.AuthenticatedWebViewHost.Route
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.util.ChromeCustomTabUtils
import com.woocommerce.android.util.UiHelpers
import com.woocommerce.android.viewmodel.MultiLiveEvent
import javax.inject.Inject

class AuthenticatedWebViewLauncher @Inject constructor(
    private val fragment: Fragment,
    private val canAutoAuthenticateInWebView: CanAutoAuthenticateInWebView,
) {
    private val context: Context
        get() = fragment.requireContext()

    fun showAuthenticatedWebView(event: MultiLiveEvent.Event.LaunchUrlInAuthenticatedWebView) {
        val route = (fragment.requireActivity() as? AuthenticatedWebViewHost)?.webViewRoute
        if (route == Route.Blocked) return
        val navController = findNavController()

        if (route == Route.InApp || canAutoAuthenticateInWebView(event.url) || !event.fallbackToChromeTab) {
            val screenTitle = event.screenTitle?.let { UiHelpers.getTextOfUiString(context, it) }
            val action = navController.getAction(event.url, screenTitle, event.storeUrlToShare)
            navController.navigate(action)
        } else {
            ChromeCustomTabUtils.launchUrl(context, event.url)
            if (fragment is DialogFragment) {
                // To align with the regular fragment behavior, we dismiss the dialog after launching the CCT.
                fragment.dismiss()
            }
        }
    }

    private fun findNavController(): NavController {
        return when (fragment.activity) {
            // In MainActivity, given the dual-pane layout, we need to explicitly get the main nav controller.
            is MainActivity -> fragment.findNavController(R.id.nav_host_fragment_main)
            else -> fragment.findNavController()
        }
    }

    private fun NavController.getAction(
        url: String,
        screenTitle: String?,
        storeUrlToShare: String?
    ): NavDirections {
        return when (graph.id) {
            R.id.nav_graph_main -> {
                NavGraphMainDirections
                    .actionGlobalAuthenticatedWebViewFragment(
                        urlToLoad = url,
                        title = screenTitle,
                        storeUrlToShare = storeUrlToShare
                    )
            }

            R.id.nav_graph_settings -> {
                NavGraphSettingsDirections
                    .actionGlobalAuthenticatedWebViewFragment(
                        urlToLoad = url,
                        title = screenTitle,
                        storeUrlToShare = storeUrlToShare
                    )
            }

            R.id.nav_graph_payment_flow -> {
                NavGraphPaymentFlowDirections
                    .actionGlobalAuthenticatedWebViewFragment(
                        urlToLoad = url,
                        title = screenTitle,
                        storeUrlToShare = storeUrlToShare
                    )
            }

            else -> error("Unsupported navigation graph for authenticated web view.")
        }
    }
}
