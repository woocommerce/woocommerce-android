package com.woocommerce.android.ui.moremenu.viewstore

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.woocommerce.android.ui.base.BaseFragment
import com.woocommerce.android.ui.common.webview.WebViewAuthenticator
import com.woocommerce.android.ui.compose.legacyComposeView
import com.woocommerce.android.ui.main.AppBarStatus
import com.woocommerce.android.util.ActivityUtils
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import dagger.hilt.android.AndroidEntryPoint
import org.wordpress.android.fluxc.network.UserAgent
import javax.inject.Inject

@AndroidEntryPoint
class ViewStoreFragment : BaseFragment() {
    override val activityAppBarStatus: AppBarStatus
        get() = AppBarStatus.Hidden

    private val viewModel: ViewStoreViewModel by viewModels()

    @Inject
    lateinit var authenticator: WebViewAuthenticator

    @Inject
    lateinit var userAgent: UserAgent

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return legacyComposeView {
            ViewStoreScreen(
                viewState = viewModel.viewState,
                authenticator = authenticator,
                userAgent = userAgent,
                onShareClick = viewModel::onShareClicked,
                onClose = viewModel::onClose,
            )
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is ViewStoreViewModel.ShareStoreUrl -> ActivityUtils.shareStoreUrl(requireActivity(), event.url)
                is Exit -> findNavController().popBackStack()
            }
        }
    }
}
