package com.woocommerce.android.ui.login

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavDeepLinkBuilder
import com.woocommerce.android.R
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.CancelMagicLink
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.ContinueJetpackActivation
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.IgnoreMagicLink
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.OpenLogin
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.OpenSitePicker
import com.woocommerce.android.ui.login.jetpack.dispatcher.JetpackActivationDispatcherFragmentArgs
import com.woocommerce.android.ui.login.wpcom.WPComLoginMagicLinkHandlerFragmentArgs
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.ui.woopos.root.WooPosActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.wordpress.android.login.LoginAnalyticsListener
import org.wordpress.android.login.LoginMode
import org.wordpress.android.util.ToastUtils
import javax.inject.Inject

@AndroidEntryPoint
class MagicLinkInterceptActivity : AppCompatActivity() {
    companion object {
        private const val TOKEN_PARAMETER = "token"
        private const val FLOW_PARAMETER = "flow"
        private const val KEY_LINK_ADMITTED = "key_link_admitted"
    }

    @Inject
    lateinit var loginAnalyticsListener: LoginAnalyticsListener

    @Inject
    lateinit var shouldReopenPOS: WooPosShouldReopenPOS

    private val viewModel: MagicLinkInterceptViewModel by viewModels()
    private var restoredLinkAdmitted = false

    private val _resolvingPOSEntry = MutableStateFlow(true)
    internal val resolvingPOSEntry = _resolvingPOSEntry.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restoredLinkAdmitted = savedInstanceState?.getBoolean(KEY_LINK_ADMITTED) == true
        if (!SelectedSite.hasSelectedSiteId(this)) {
            initializeMagicLink(savedInstanceState)
            _resolvingPOSEntry.value = false
            return
        }
        lifecycleScope.launch {
            if (!WooPosActivity.admitEntry(this@MagicLinkInterceptActivity, shouldReopenPOS)) return@launch
            initializeMagicLink(savedInstanceState)
            _resolvingPOSEntry.value = false
        }
    }

    private fun initializeMagicLink(savedInstanceState: Bundle?) {
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            loginAnalyticsListener.trackLoginMagicLinkOpened()
        }

        setContent {
            LegacyWooThemeWithBackground {
                MagicLinkInterceptScreen(viewModel = viewModel)
            }
        }

        // Keep this flag in Activity state; Hilt seeds SavedStateHandle from launch intent extras.
        initializeViewModel(wasLinkAdmittedBeforeRestart = restoredLinkAdmitted)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_LINK_ADMITTED, viewModel.isLinkAdmitted || restoredLinkAdmitted)
    }

    private fun initializeViewModel(wasLinkAdmittedBeforeRestart: Boolean) {
        setupObservers()

        val authToken = intent.data?.getQueryParameter(TOKEN_PARAMETER)
        val flow = intent.data?.getQueryParameter(FLOW_PARAMETER)?.let {
            MagicLinkFlow.fromString(it)
        }

        if (authToken.isNullOrBlank()) {
            leaveWithoutChanges()
            return
        }

        viewModel.handleMagicLink(
            authToken = authToken,
            flow = flow,
            wasLinkAdmittedBeforeRestart = wasLinkAdmittedBeforeRestart
        )
    }

    private fun setupObservers() {
        viewModel.event.observe(this) { event ->
            when (event) {
                OpenSitePicker -> openMainActivity()
                CancelMagicLink -> finish()
                is IgnoreMagicLink -> {
                    ToastUtils.showToast(this, event.message, ToastUtils.Duration.LONG)
                    leaveWithoutChanges()
                }
                is OpenLogin -> {
                    event.message?.let { ToastUtils.showToast(this, it, ToastUtils.Duration.LONG) }
                    showLoginScreen()
                }
                is ContinueJetpackActivation -> continueJetpackActivation(event)
            }
        }
    }

    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun leaveWithoutChanges() {
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun showLoginScreen() {
        val intent = Intent(this, LoginActivity::class.java)
        LoginMode.WOO_LOGIN_MODE.putInto(intent)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun continueJetpackActivation(event: ContinueJetpackActivation) {
        NavDeepLinkBuilder(this)
            .setComponentName(MainActivity::class.java)
            .setGraph(R.navigation.nav_graph_main)
            .addDestination(
                R.id.jetpackActivationDispatcherFragment,
                JetpackActivationDispatcherFragmentArgs(
                    jetpackStatus = event.jetpackStatus,
                    siteUrl = event.siteUrl
                ).toBundle()
            )
            .addDestination(
                R.id.wPComLoginMagicLinkHandlerFragment,
                WPComLoginMagicLinkHandlerFragmentArgs(
                    jetpackStatus = event.jetpackStatus
                ).toBundle()
            )
            .createPendingIntent()
            .send()

        finish()
    }
}
