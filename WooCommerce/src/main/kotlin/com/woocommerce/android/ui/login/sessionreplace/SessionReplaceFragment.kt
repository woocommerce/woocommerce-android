package com.woocommerce.android.ui.login.sessionreplace

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.woocommerce.android.ui.compose.legacyComposeView
import com.woocommerce.android.ui.login.UnifiedLoginTracker
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Flow
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class SessionReplaceFragment : Fragment() {
    interface Listener {
        fun onSessionReplacedForAppLogin(link: String)
        fun onSessionReplaceDismissed()
        fun onSessionReplaceHelpClicked()
    }

    private val viewModel: SessionReplaceViewModel by viewModels()

    @Inject
    lateinit var unifiedLoginTracker: UnifiedLoginTracker

    private var listener: Listener? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = legacyComposeView {
        SessionReplaceScreen(viewModel = viewModel)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                SessionReplaceViewModel.Event.SessionReplaced ->
                    arguments?.getString(ARG_APP_LOGIN_LINK)?.let { listener?.onSessionReplacedForAppLogin(it) }
                SessionReplaceViewModel.Event.Dismissed -> listener?.onSessionReplaceDismissed()
                SessionReplaceViewModel.Event.ShowHelp -> listener?.onSessionReplaceHelpClicked()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        unifiedLoginTracker.setFlowAndStep(Flow.LOGIN_QR, viewModel.currentAnalyticsStep())
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = context as? Listener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    companion object {
        const val TAG = "session-replace-fragment"
        private const val ARG_APP_LOGIN_LINK = "arg-session-replace-app-login-link"

        fun forAppLogin(rawLink: String, incomingTarget: String?): SessionReplaceFragment =
            SessionReplaceFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_APP_LOGIN_LINK, rawLink)
                    putString(SessionReplaceViewModel.ARG_INCOMING_TARGET, incomingTarget)
                }
            }
    }
}
