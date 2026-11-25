package com.woocommerce.android.ui.common.webview

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.woocommerce.android.extensions.navigateBackWithNotice
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.main.AppBarStatus
import com.woocommerce.android.ui.woopos.roles.lock.WooPosRestorePOS
import com.woocommerce.android.ui.woopos.root.WooPosActivity
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ExitWithResult
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * This fragments allows loading URLs inside a WebView with authentication handled automatically when possible.
 */
@AndroidEntryPoint
class AuthenticatedWebViewFragment : BaseFragment() {
    companion object {
        const val WEBVIEW_RESULT = "webview-result"
        const val WEBVIEW_DISMISSED = "webview-dismissed"
    }

    override val activityAppBarStatus: AppBarStatus
        get() = AppBarStatus.Hidden

    private val viewModel: AuthenticatedWebViewViewModel by viewModels()

    @Inject lateinit var restorePOS: WooPosRestorePOS

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val posSession = WooPosActivity.sessionStateFor(requireActivity())
        viewLifecycleOwner.lifecycleScope.launch {
            if (posSession == null && savedInstanceState != null && restorePOS()) return@launch
            (view as ComposeView).setContent {
                val posState = posSession?.collectAsState()?.value
                LegacyWooThemeWithBackground {
                    val permission = remember(posState) {
                        if (posSession == null) ({ true }) else WooPosActivity.webAuthenticationGuard(requireActivity())
                    }
                    AuthenticatedWebViewScreen(viewModel, posState, permission)
                }
            }
        }
        viewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is ExitWithResult<*> -> navigateBackWithNotice(WEBVIEW_RESULT)
                is Exit -> navigateBackWithNotice(WEBVIEW_DISMISSED)
            }
        }
    }
}
