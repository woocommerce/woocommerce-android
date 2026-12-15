package com.woocommerce.android.ui.login

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.view.MenuItem
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withStarted
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.AppUrls
import com.woocommerce.android.AppUrls.LOGIN_WITH_EMAIL_WHAT_IS_WORDPRESS_COM_ACCOUNT
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_FLOW
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SOURCE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_URL
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_JETPACK_INSTALLATION_SOURCE_WEB
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_NO_WP_COM
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_WP_COM
import com.woocommerce.android.analytics.ExperimentTracker
import com.woocommerce.android.databinding.ActivityLoginBinding
import com.woocommerce.android.extensions.doOnApplyWindowInsets
import com.woocommerce.android.extensions.parcelable
import com.woocommerce.android.support.help.HelpActivity
import com.woocommerce.android.support.help.HelpOrigin
import com.woocommerce.android.support.requests.SupportRequestFormActivity
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.ageeligibility.AgeCheckTrigger
import com.woocommerce.android.ui.ageeligibility.AgeEligibilityChecker
import com.woocommerce.android.ui.ageeligibility.AgeRestrictionSupportLauncher
import com.woocommerce.android.ui.ageeligibility.AgeEligibilityDecision
import com.woocommerce.android.ui.ageeligibility.AgeVerificationRequiredDialogFragment
import com.woocommerce.android.ui.ageeligibility.dismissAgeVerificationRequiredDialog
import com.woocommerce.android.ui.ageeligibility.showAgeVerificationRequiredDialog
import com.woocommerce.android.ui.base.UIMessageResolver
import com.woocommerce.android.ui.login.LoginPrologueCarouselFragment.PrologueCarouselListener
import com.woocommerce.android.ui.login.LoginPrologueFragment.PrologueListener
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Click
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Flow
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Flow.LOGIN_SITE_ADDRESS
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Source
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Step.ENTER_SITE_ADDRESS
import com.woocommerce.android.ui.login.error.LoginNoWPcomAccountFoundDialogFragment
import com.woocommerce.android.ui.login.error.LoginNotWPDialogFragment
import com.woocommerce.android.ui.login.overrides.WooLoginEmailFragment
import com.woocommerce.android.ui.login.overrides.WooLoginEmailPasswordFragment
import com.woocommerce.android.ui.login.overrides.WooLoginSiteAddressFragment
import com.woocommerce.android.ui.login.qrlogin.QrLoginAvailability
import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import com.woocommerce.android.ui.login.qrlogin.QrLoginPayloadParser
import com.woocommerce.android.ui.login.qrlogin.QrLoginPrologueFragment
import com.woocommerce.android.ui.login.qrlogin.QrLoginScannerFragment
import com.woocommerce.android.ui.login.sessionreplace.SessionReplaceFragment
import com.woocommerce.android.ui.login.sessionreplace.toIncomingTarget
import com.woocommerce.android.ui.login.sitecredentials.LoginSiteCredentialsFragment
import com.woocommerce.android.ui.login.sitecredentials.applicationpassword.ApplicationPasswordTutorialFragment
import com.woocommerce.android.ui.login.storesuggestion.SuggestedStoreLogin
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.notifications.push.RegisterDevice
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.ui.woopos.root.WooPosActivity
import com.woocommerce.android.util.ActivityUtils
import com.woocommerce.android.util.BuildConfigWrapper
import com.woocommerce.android.util.ChromeCustomTabUtils
import com.woocommerce.android.util.ChromeCustomTabUtils.Height.Partial.ThreeQuarters
import com.woocommerce.android.util.UrlUtils
import com.woocommerce.android.util.WooLog
import dagger.android.AndroidInjector
import dagger.android.DispatchingAndroidInjector
import dagger.android.HasAndroidInjector
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode.MAIN
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.generated.SiteActionBuilder
import org.wordpress.android.fluxc.network.MemorizingTrustManager
import org.wordpress.android.fluxc.store.AccountStore.AuthEmailPayloadScheme.WOOCOMMERCE
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.SiteStore.ConnectSiteInfoPayload
import org.wordpress.android.fluxc.store.SiteStore.OnConnectSiteInfoChecked
import org.wordpress.android.fluxc.utils.extensions.slashJoin
import org.wordpress.android.login.AuthOptions
import org.wordpress.android.login.ConnectSiteInfoResult
import org.wordpress.android.login.GoogleFragment.GoogleListener
import org.wordpress.android.login.Login2FaFragment
import org.wordpress.android.login.LoginAnalyticsListener
import org.wordpress.android.login.LoginEmailFragment
import org.wordpress.android.login.LoginEmailPasswordFragment
import org.wordpress.android.login.LoginGoogleFragment
import org.wordpress.android.login.LoginListener
import org.wordpress.android.login.LoginMagicLinkRequestFragment
import org.wordpress.android.login.LoginMode
import org.wordpress.android.login.LoginSiteAddressFragment
import org.wordpress.android.login.LoginUsernamePasswordFragment
import org.wordpress.android.login.MagicLinkFallbackButton
import org.wordpress.android.util.ToastUtils
import javax.inject.Inject
import kotlin.text.RegexOption.IGNORE_CASE

@VisibleForTesting
internal sealed class LoginActivityActionDestination {
    data class ContinueWithWPComEmail(val email: String) : LoginActivityActionDestination()
    data class ShowSiteAddress(val siteAddress: String?) : LoginActivityActionDestination()
    object StartWPComEmailLogin : LoginActivityActionDestination()
}

@VisibleForTesting
internal fun resolveLoginActivityActionDestination(
    action: String?,
    email: String?,
    siteAddress: String?
): LoginActivityActionDestination? = when (action) {
    LoginActivity.LOGIN_WITH_SITE_ADDRESS_ACTION -> {
        LoginActivityActionDestination.ShowSiteAddress(siteAddress = siteAddress.takeUnless { it.isNullOrBlank() })
    }
    LoginActivity.LOGIN_WITH_WPCOM_EMAIL_ACTION -> {
        if (email.isNullOrBlank()) {
            LoginActivityActionDestination.StartWPComEmailLogin
        } else {
            LoginActivityActionDestination.ContinueWithWPComEmail(email)
        }
    }
    else -> null
}

@VisibleForTesting
internal enum class SiteCheckDestination { WPCOM_EMAIL, SITE_CREDENTIALS, EMPTY_SITE_ADDRESS }

@VisibleForTesting
internal fun resolveSiteCheckDestination(
    isSuggestedLogin: Boolean,
    logsInThroughWPCom: Boolean
): SiteCheckDestination = when {
    logsInThroughWPCom -> SiteCheckDestination.WPCOM_EMAIL
    isSuggestedLogin -> SiteCheckDestination.EMPTY_SITE_ADDRESS
    else -> SiteCheckDestination.SITE_CREDENTIALS
}

@VisibleForTesting
internal fun shouldShowSiteCredentialsFallback(
    shouldUseWPComAuth: Boolean?,
    isSuggestedLogin: Boolean
): Boolean = shouldUseWPComAuth == false && !isSuggestedLogin

// TODO Extract logic out of LoginActivity to reduce size
@Suppress("SameParameterValue", "LargeClass")
@AndroidEntryPoint
class LoginActivity :
    AppCompatActivity(),
    HasAndroidInjector,
    DynamicEdgeToEdgeActivity,
    LoginListener,
    GoogleListener,
    PrologueListener,
    PrologueCarouselListener,
    LoginNoJetpackListener,
    LoginEmailHelpDialogFragment.Listener,
    WooLoginEmailFragment.Listener,
    LoginSiteCredentialsFragment.Listener,
    QrLoginPrologueFragment.Listener,
    QrLoginScannerFragment.Listener,
    SessionReplaceFragment.Listener,
    AgeVerificationRequiredDialogFragment.Listener {
    companion object {
        private const val FORGOT_PASSWORD_URL_SUFFIX = "wp-login.php?action=lostpassword"
        private const val JETPACK_CONNECT_URL = "https://wordpress.com/jetpack/connect"
        private const val JETPACK_CONNECTED_REDIRECT_URL = "woocommerce://jetpack-connected"
        private const val APPLICATION_PASSWORD_LOGIN_ZENDESK_TAG = "application_password_login_error"
        private val PROTOCOL_REGEX = Regex("^(http[s]?://)", IGNORE_CASE)

        private const val KEY_UNIFIED_TRACKER_SOURCE = "KEY_UNIFIED_TRACKER_SOURCE"
        private const val KEY_UNIFIED_TRACKER_FLOW = "KEY_UNIFIED_TRACKER_FLOW"
        private const val KEY_CONNECT_SITE_INFO = "KEY_CONNECT_SITE_INFO"
        private const val KEY_LOGIN_INITIALIZED = "KEY_LOGIN_INITIALIZED"

        const val LOGIN_WITH_SITE_ADDRESS_ACTION = "login_with_site_address"
        const val LOGIN_WITH_WPCOM_EMAIL_ACTION = "login_with_wpcom_email"
        const val SITE_ADDRESS_PARAMETER = "siteAddress"
        const val EMAIL_PARAMETER = "email"

        const val SITE_URL_PARAMETER = "siteUrl"
        const val WP_COM_EMAIL_PARAMETER = "wpcomEmail"
        const val APP_LOGIN_AUTHORITY = "app-login"
        const val QR_LOGIN_AUTHORITY = "qr-login"
        const val USERNAME_PARAMETER = "username"
    }

    @Inject
    internal lateinit var androidInjector: DispatchingAndroidInjector<Any>

    @Inject
    internal lateinit var loginAnalyticsListener: LoginAnalyticsListener

    @Inject
    internal lateinit var unifiedLoginTracker: UnifiedLoginTracker

    @Inject
    internal lateinit var urlUtils: UrlUtils

    @Inject
    internal lateinit var experimentTracker: ExperimentTracker

    @Inject
    internal lateinit var appPrefsWrapper: AppPrefsWrapper

    @Inject
    internal lateinit var dispatcher: Dispatcher

    @Inject
    internal lateinit var uiMessageResolver: UIMessageResolver

    @Inject
    internal lateinit var ageEligibilityChecker: AgeEligibilityChecker

    @Inject
    internal lateinit var ageRestrictionSupportLauncher: AgeRestrictionSupportLauncher

    @Inject
    internal lateinit var registerDevice: RegisterDevice

    @Inject
    internal lateinit var qrLoginAvailability: QrLoginAvailability

    @Inject
    internal lateinit var qrLoginPayloadParser: QrLoginPayloadParser

    @Inject
    internal lateinit var accountRepository: AccountRepository

    @Inject
    internal lateinit var buildConfigWrapper: BuildConfigWrapper

    @Inject
    internal lateinit var suggestedStoreLogin: SuggestedStoreLogin

    @Inject
    lateinit var shouldReopenPOS: WooPosShouldReopenPOS

    private var loginMode: LoginMode? = null
    private lateinit var binding: ActivityLoginBinding
    private var ageRestrictionDialog: AlertDialog? = null

    private var connectSiteInfo: ConnectSiteInfo? = null
    private var pendingSiteAddressWasNormalizedToHttps = false
    private var restoredInitializedLogin = false

    override fun androidInjector(): AndroidInjector<Any> = androidInjector

    private val _resolvingPOSEntry = MutableStateFlow(true)
    internal val resolvingPOSEntry = _resolvingPOSEntry.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ChromeCustomTabUtils.registerForPartialTabUsage(this)
        restoredInitializedLogin = savedInstanceState?.getBoolean(KEY_LOGIN_INITIALIZED) == true
        if (!SelectedSite.hasSelectedSiteId(this)) {
            initializeLogin(savedInstanceState)
            _resolvingPOSEntry.value = false
            return
        }
        lifecycleScope.launch {
            if (!WooPosActivity.admitEntry(this@LoginActivity, shouldReopenPOS)) return@launch
            val initializedState = savedInstanceState?.takeIf { restoredInitializedLogin }
            initializeLogin(initializedState)
            if (initializedState != null) setFragmentsMaxLifecycle(Lifecycle.State.RESUMED)
            _resolvingPOSEntry.value = false
        }
        if (savedInstanceState != null && resolvingPOSEntry.value) setFragmentsMaxLifecycle(Lifecycle.State.CREATED)
    }

    private fun initializeLogin(savedInstanceState: Bundle?) {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleBackPress()
                }
            }
        )

        dispatcher.register(this)

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyDefaultWindowInsets()

        when {
            intent?.action == LOGIN_WITH_SITE_ADDRESS_ACTION || intent?.action == LOGIN_WITH_WPCOM_EMAIL_ACTION -> {
                handleLoginActivityAction(requireNotNull(intent))
            }

            savedInstanceState == null &&
                intent?.action == Intent.ACTION_VIEW &&
                intent.data?.authority == APP_LOGIN_AUTHORITY -> {
                handleAppLoginUri(requireNotNull(intent.data))
                setIntent(Intent())
            }

            savedInstanceState == null &&
                intent?.action == Intent.ACTION_VIEW &&
                intent.data?.authority == QR_LOGIN_AUTHORITY -> {
                handleQrLoginEntry()
                // Replace the activity intent so a process restart from recents cannot replay
                // the single-use token. Mutating fields on the in-memory Intent is not enough —
                // Android restores getIntent() from the originally launched intent on cold start.
                setIntent(Intent())
            }

            hasJetpackConnectedIntent() -> {
                AnalyticsTracker.track(
                    stat = AnalyticsEvent.LOGIN_JETPACK_SETUP_COMPLETED,
                    properties = mapOf(KEY_SOURCE to VALUE_JETPACK_INSTALLATION_SOURCE_WEB)
                )
                startLoginViaWPCom()
            }

            savedInstanceState == null -> showFreshLoginPrologue()
        }

        if (savedInstanceState == null) {
            unifiedLoginTracker.clearSupportDetails()
        } else {
            unifiedLoginTracker.setSource(
                savedInstanceState.getString(KEY_UNIFIED_TRACKER_SOURCE, Source.DEFAULT.value)
            )
            unifiedLoginTracker.setFlow(savedInstanceState.getString(KEY_UNIFIED_TRACKER_FLOW))
            connectSiteInfo = savedInstanceState.parcelable(KEY_CONNECT_SITE_INFO)
        }

        keepTrackOfAgeEligibility()
    }

    private fun setFragmentsMaxLifecycle(state: Lifecycle.State) {
        supportFragmentManager.beginTransaction().apply {
            supportFragmentManager.fragments.forEach { setMaxLifecycle(it, state) }
        }.commitNowAllowingStateLoss()
    }

    private fun handleLoginActivityAction(intent: Intent) {
        when (
            val destination = resolveLoginActivityActionDestination(
                action = intent.action,
                email = intent.extras?.getString(EMAIL_PARAMETER),
                siteAddress = intent.extras?.getString(SITE_ADDRESS_PARAMETER)
            )
        ) {
            is LoginActivityActionDestination.ContinueWithWPComEmail -> {
                gotWpcomEmail(destination.email, verifyEmail = true, null)
            }

            is LoginActivityActionDestination.ShowSiteAddress -> {
                disableDynamicEdgeToEdge()
                loginViaSiteAddress(prefilledSiteUrl = destination.siteAddress)
            }

            LoginActivityActionDestination.StartWPComEmailLogin -> {
                startLoginViaWPCom()
            }

            null -> Unit
        }
    }

    private fun applyDefaultWindowInsets() {
        enableEdgeToEdge()

        // Add system bar insets to the fragment's root
        binding.snackRoot.doOnApplyWindowInsets(
            insetsMask = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime(),
            consumeInsets = true
        ) { insets ->
            binding.snackRoot.updatePadding(insets.left, insets.top, insets.right, insets.bottom)
        }
    }

    private fun handleBackPress() {
        AnalyticsTracker.trackBackPressed(this)
        if (supportFragmentManager.backStackEntryCount == 1) {
            finish()
        } else {
            supportFragmentManager.popBackStack()
        }
    }

    override fun onResume() {
        super.onResume()
        AnalyticsTracker.trackViewShown(this)
    }

    override fun onDestroy() {
        super.onDestroy()

        if (::binding.isInitialized) dispatcher.unregister(this)
        if (isFinishing) unifiedLoginTracker.clearSupportDetails()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)

        outState.putBoolean(KEY_LOGIN_INITIALIZED, ::binding.isInitialized || restoredInitializedLogin)
        outState.putString(KEY_UNIFIED_TRACKER_SOURCE, unifiedLoginTracker.getSource().value)
        outState.putParcelable(KEY_CONNECT_SITE_INFO, connectSiteInfo)
        unifiedLoginTracker.getFlow()?.value?.let {
            outState.putString(KEY_UNIFIED_TRACKER_FLOW, it)
        }
    }

    private fun showFreshLoginPrologue() {
        loginAnalyticsListener.trackLoginAccessed()
        suggestedStoreLogin.end()
        showPrologue()
    }

    private fun showPrologue() {
        if (!appPrefsWrapper.hasOnboardingCarouselBeenDisplayed()) {
            showPrologueCarouselFragment()
        } else {
            showPrologueFragment()
        }
    }

    private fun showQrLoginPrologueFragment() {
        val existing = supportFragmentManager.findFragmentByTag(QrLoginPrologueFragment.TAG)
            as? QrLoginPrologueFragment
        changeFragment(existing ?: QrLoginPrologueFragment(), true, QrLoginPrologueFragment.TAG)
    }

    override fun onQrLoginScanClicked() {
        changeFragment(QrLoginScannerFragment(), true, QrLoginScannerFragment.TAG)
    }

    override fun onQrLoginFallbackClicked() {
        unifiedLoginTracker.trackClick(Click.LOGIN_QR_FALLBACK)
        disableDynamicEdgeToEdge()
        loginViaSiteAddress()
    }

    override fun onQrLoginCompleted(localSiteId: Int) {
        loggedInViaUsernamePassword(arrayListOf(localSiteId))
    }

    override fun onQrLoginSiteUrlPrefill(siteUrl: String) {
        suggestedStoreLogin.end()
        disableDynamicEdgeToEdge()
        loginViaSiteAddress(prefilledSiteUrl = siteUrl)
    }

    override fun onQrLoginAppLoginCredentials(siteUrl: String, username: String) {
        disableDynamicEdgeToEdge()
        showAppLoginSiteCredentials(siteUrl = siteUrl, username = username)
    }

    override fun onQrLoginAppLoginWpComEmail(siteUrl: String, wpComEmail: String) {
        disableDynamicEdgeToEdge()
        showAppLoginWpComEmail(siteUrl = siteUrl, wpComEmail = wpComEmail)
    }

    override fun onSessionReplacedForAppLogin(link: String) {
        startActivity(
            Intent(this, LoginActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = link.toUri()
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        )
        finish()
    }

    override fun onSessionReplaceDismissed() {
        handleBackPress()
    }

    override fun onSessionReplaceHelpClicked() {
        viewHelpAndSupport(HelpOrigin.LOGIN_WITH_QR_CODE)
    }

    override fun onQrLoginHelpClicked() {
        viewHelpAndSupport(HelpOrigin.LOGIN_WITH_QR_CODE)
    }

    override fun onQrLoginDismissed() {
        handleBackPress()
    }

    private fun hasJetpackConnectedIntent(): Boolean {
        val action = intent.action
        val uri = intent.data

        return Intent.ACTION_VIEW == action && uri.toString() == JETPACK_CONNECTED_REDIRECT_URL
    }

    private fun changeFragment(
        fragment: Fragment,
        shouldAddToBackStack: Boolean,
        tag: String,
        animate: Boolean = true
    ) {
        val fragmentTransaction = supportFragmentManager.beginTransaction()
        if (animate) {
            fragmentTransaction.setCustomAnimations(
                R.anim.default_enter_anim,
                R.anim.default_exit_anim,
                R.anim.default_pop_enter_anim,
                R.anim.default_pop_exit_anim
            )
        }
        fragmentTransaction.replace(R.id.fragment_container, fragment, tag)
        if (shouldAddToBackStack) {
            fragmentTransaction.addToBackStack(tag)
            fragmentTransaction.setPrimaryNavigationFragment(fragment)
        }
        fragmentTransaction.commitAllowingStateLoss()
    }

    /**
     * The normal layout for the login library will include social login but
     * there is an alternative layout used specifically for logging in using the
     * site address flow. This layout includes an option to sign in with site
     * credentials.
     *
     * @param siteCredsLayout If true, use the layout that includes the option to log
     * in with site credentials.
     */
    private fun getLoginEmailFragment(siteCredsLayout: Boolean): LoginEmailFragment? {
        val fragment = if (siteCredsLayout) {
            supportFragmentManager.findFragmentByTag(LoginEmailFragment.TAG_SITE_CREDS_LAYOUT)
        } else {
            supportFragmentManager.findFragmentByTag(LoginEmailFragment.TAG)
        }
        return if (fragment == null) null else fragment as LoginEmailFragment
    }

    private fun getPrologueFragment(): LoginPrologueFragment? =
        supportFragmentManager.findFragmentByTag(LoginPrologueFragment.TAG) as? LoginPrologueFragment

    private fun getLoginViaSiteAddressFragment(): LoginSiteAddressFragment? =
        supportFragmentManager.findFragmentByTag(LoginSiteAddressFragment.TAG) as? WooLoginSiteAddressFragment

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }

        return false
    }

    override fun getLoginMode(): LoginMode {
        if (loginMode != null) {
            // returned the cached value
            return loginMode as LoginMode
        }

        // compute and cache the Login mode
        loginMode = LoginMode.fromIntent(intent)

        return loginMode as LoginMode
    }

    override fun startOver() {
        suggestedStoreLogin.end()
        // Clear logged in url from AppPrefs
        appPrefsWrapper.removeLoginSiteAddress()
        // Pop all the fragments from the backstack until we get to the Prologue fragment
        supportFragmentManager.popBackStack(LoginPrologueFragment.TAG, 0)
    }

    override fun onPrimaryButtonClicked() {
        if (qrLoginAvailability.isAvailable()) {
            // The QR login prologue is itself an edge-to-edge screen, so keep edge-to-edge enabled
            // through the transition. Disabling it here would re-apply the system bar insets to the
            // shared root while the prologue is still visible, briefly shifting the content and
            // flashing the white window background before the QR prologue re-enables edge-to-edge.
            unifiedLoginTracker.trackClick(Click.LOGIN_WITH_QR)
            showQrLoginPrologueFragment()
        } else {
            // The site address login screen is not edge-to-edge, so restore the default window insets.
            disableDynamicEdgeToEdge()
            unifiedLoginTracker.trackClick(Click.LOGIN_WITH_SITE_ADDRESS)
            loginViaSiteAddress()
        }
    }

    override fun onSecondaryButtonClicked() {
        unifiedLoginTracker.trackClick(Click.CONTINUE_WITH_WORDPRESS_COM)
        disableDynamicEdgeToEdge()
        startLoginViaWPCom()
    }

    override fun enableDynamicEdgeToEdge(forceDarkStatusBar: Boolean) {
        if (forceDarkStatusBar) {
            enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        } else {
            enableEdgeToEdge()
        }

        // Remove system bar insets from the fragment's root
        ViewCompat.setOnApplyWindowInsetsListener(binding.snackRoot, null)
        binding.snackRoot.updatePadding(0, 0, 0, 0)
    }

    override fun disableDynamicEdgeToEdge() {
        // re-apply default insets
        applyDefaultWindowInsets()
        binding.fragmentContainer.requestLayout()
    }

    override fun onNewToWooButtonClicked() {
        ChromeCustomTabUtils.launchUrl(this, AppUrls.HOSTING_OPTIONS_DOC)
    }

    private fun showMainActivityAndFinish() {
        experimentTracker.log(ExperimentTracker.LOGIN_SUCCESSFUL_EVENT)
        registerDevice.kickoff(RegisterDevice.Trigger.LOGIN_SUCCESS)

        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
        startActivity(intent)
        setResult(Activity.RESULT_OK)
        finish()
    }

    private fun startLoginViaWPCom() {
        suggestedStoreLogin.end()
        // Clean previously saved site address, e.g: if merchants return from a store address flow.
        appPrefsWrapper.removeLoginSiteAddress()
        startLoginViaWPComEmailScreen()
    }

    private fun startLoginViaWPComEmailScreen() {
        unifiedLoginTracker.setFlow(Flow.WORDPRESS_COM.value)
        showEmailLoginScreen()
    }

    override fun gotWpcomEmail(email: String?, verifyEmail: Boolean, authOptions: AuthOptions?) {
        val isMagicLinkEnabled =
            getLoginMode() != LoginMode.WPCOM_LOGIN_DEEPLINK && getLoginMode() != LoginMode.SHARE_INTENT
        email?.let { appPrefsWrapper.setLoginEmail(it) }
        clearCachedSites()

        if (authOptions != null) {
            if (authOptions.isPasswordless && !buildConfigWrapper.isSupportSession) {
                showMagicLinkRequestScreen(
                    email = email,
                    verifyEmail = verifyEmail,
                    fallbackButton = MagicLinkFallbackButton.None,
                    forceRequestAtStart = true
                )
            } else {
                showEmailPasswordScreen(email, verifyEmail)
            }
        } else {
            if (isMagicLinkEnabled) {
                showMagicLinkRequestScreen(
                    email = email,
                    verifyEmail = verifyEmail,
                    fallbackButton = MagicLinkFallbackButton.Password,
                    forceRequestAtStart = false
                )
            } else {
                showEmailPasswordScreen(email, verifyEmail)
            }
        }
    }

    private fun showEmailPasswordScreen(email: String?, verifyEmail: Boolean) {
        val wooLoginEmailPasswordFragment = WooLoginEmailPasswordFragment
            .newInstance(
                emailAddress = email,
                verifyMagicLinkEmail = verifyEmail
            )
        changeFragment(wooLoginEmailPasswordFragment, true, LoginEmailPasswordFragment.TAG)
    }

    private fun showMagicLinkRequestScreen(
        email: String?,
        verifyEmail: Boolean,
        fallbackButton: MagicLinkFallbackButton,
        forceRequestAtStart: Boolean
    ) {
        val scheme = WOOCOMMERCE
        val loginMagicLinkRequestFragment = LoginMagicLinkRequestFragment
            .newInstance(
                email,
                scheme,
                false,
                null,
                verifyEmail,
                fallbackButton,
                forceRequestAtStart
            )
        changeFragment(loginMagicLinkRequestFragment, true, LoginMagicLinkRequestFragment.TAG, false)
    }

    override fun loginViaSiteAddress() {
        suggestedStoreLogin.end()
        loginViaSiteAddress(prefilledSiteUrl = null)
    }

    private fun loginViaSiteAddress(prefilledSiteUrl: String?) {
        unifiedLoginTracker.setFlowAndStep(LOGIN_SITE_ADDRESS, ENTER_SITE_ADDRESS)
        val loginSiteAddressFragment = getLoginViaSiteAddressFragment()
            ?: WooLoginSiteAddressFragment.newInstance(prefilledSiteUrl)
        changeFragment(loginSiteAddressFragment, true, LoginSiteAddressFragment.TAG)
    }

    private fun showPrologueCarouselFragment() {
        val fragment = LoginPrologueCarouselFragment.newInstance()
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment, LoginPrologueCarouselFragment.TAG)
            .addToBackStack(LoginPrologueCarouselFragment.TAG)
            .commitAllowingStateLoss()
    }

    private fun showPrologueFragment() = lifecycleScope.launch {
        withStarted { // suspend until the fragment is started
            val prologueFragment = getPrologueFragment() ?: LoginPrologueFragment()
            changeFragment(prologueFragment, true, LoginPrologueFragment.TAG)
        }
    }

    override fun loginViaSocialAccount(
        email: String?,
        idToken: String?,
        service: String?,
        isPasswordRequired: Boolean
    ) {
        val loginEmailPasswordFragment = WooLoginEmailPasswordFragment.newInstance(
            emailAddress = email,
            idToken = idToken,
            service = service,
            isSocialLogin = isPasswordRequired
        )
        changeFragment(loginEmailPasswordFragment, true, LoginEmailPasswordFragment.TAG)
    }

    override fun loggedInViaSocialAccount(oldSitesIds: ArrayList<Int>, doLoginUpdate: Boolean) {
        loginAnalyticsListener.trackLoginSocialSuccess()
        showMainActivityAndFinish()
    }

    override fun loginViaWpcomUsernameInstead() {
        val loginUsernamePasswordFragment = LoginUsernamePasswordFragment.newInstance(
            "wordpress.com",
            "wordpress.com",
            null,
            null,
            true
        )
        changeFragment(loginUsernamePasswordFragment, true, LoginUsernamePasswordFragment.TAG)
    }

    override fun showMagicLinkSentScreen(email: String?, fallbackButton: MagicLinkFallbackButton) {
        val loginMagicLinkSentFragment = LoginMagicLinkSentImprovedFragment.newInstance(email, fallbackButton)
        changeFragment(loginMagicLinkSentFragment, true, LoginMagicLinkSentImprovedFragment.TAG, false)
    }

    override fun openEmailClient(isLogin: Boolean) {
        if (ActivityUtils.isEmailClientAvailable(this)) {
            loginAnalyticsListener.trackLoginMagicLinkOpenEmailClientClicked()
            ActivityUtils.openEmailClient(this)
        } else {
            ToastUtils.showToast(this, R.string.login_email_client_not_found)
        }
    }

    override fun usePasswordInstead(email: String?) {
        loginAnalyticsListener.trackLoginMagicLinkExited()
        val loginEmailPasswordFragment = WooLoginEmailPasswordFragment.newInstance(email)
        changeFragment(loginEmailPasswordFragment, true, LoginEmailPasswordFragment.TAG)
    }

    override fun forgotPassword(url: String) {
        loginAnalyticsListener.trackLoginForgotPasswordClicked()
        ChromeCustomTabUtils.launchUrl(this, url.slashJoin(FORGOT_PASSWORD_URL_SUFFIX))
    }

    override fun needs2fa(
        email: String?,
        password: String?,
        userId: String?,
        webauthnNonce: String?,
        nonceAuthenticator: String?,
        nonceBackup: String?,
        noncePush: String?,
        supportedAuthTypes: MutableList<String>?
    ) {
        loginAnalyticsListener.trackLogin2faNeeded()
        val login2FaFragment = Login2FaFragment.newInstance(
            email,
            password,
            userId,
            webauthnNonce,
            nonceAuthenticator,
            nonceBackup,
            noncePush,
            supportedAuthTypes
        )
        changeFragment(login2FaFragment, true, Login2FaFragment.TAG)
    }

    override fun needs2faSocial(
        email: String?,
        userId: String?,
        nonceAuthenticator: String?,
        nonceBackup: String?,
        nonceSms: String?,
        nonceWebauthn: String?,
        supportedAuthTypes: MutableList<String>?
    ) {
        loginAnalyticsListener.trackLoginSocial2faNeeded()
        val login2FaFragment = Login2FaFragment.newInstanceSocial(
            email,
            userId,
            nonceAuthenticator,
            nonceBackup,
            nonceSms,
            nonceWebauthn,
            supportedAuthTypes
        )
        changeFragment(login2FaFragment, true, Login2FaFragment.TAG)
    }

    override fun needs2faSocialConnect(
        email: String?,
        password: String?,
        idToken: String?,
        service: String?,
        supportedAuthTypes: List<String>
    ) {
        loginAnalyticsListener.trackLoginSocial2faNeeded()
        val login2FaFragment = Login2FaFragment.newInstanceSocialConnect(
            email,
            password,
            idToken,
            service,
            supportedAuthTypes
        )
        changeFragment(login2FaFragment, true, Login2FaFragment.TAG)
    }

    override fun loggedInViaPassword(oldSitesIds: ArrayList<Int>) {
        showMainActivityAndFinish()
    }

    override fun alreadyLoggedInWpcom(oldSitesIds: ArrayList<Int>) {
        ToastUtils.showToast(this, R.string.already_logged_in_wpcom, ToastUtils.Duration.LONG)
        showMainActivityAndFinish()
    }

    override fun gotWpcomSiteInfo(siteAddress: String?) {
        // Save site address to app prefs so it's available to MainActivity regardless of how the user
        // logs into the app.
        siteAddress?.let { appPrefsWrapper.setLoginSiteAddress(it) }
        showEmailLoginScreen(siteAddress)
    }

    override fun gotConnectSiteInfo(result: ConnectSiteInfoResult) {
        val isSuggestedLogin = suggestedStoreLogin.onAddressSubmitted(result.url)
        if (isSuggestedLogin) {
            val finalUrl = result.urlAfterRedirects ?: result.url
            if (suggestedStoreLogin.followRedirect(submittedUrl = result.url, finalUrl = finalUrl)) {
                AnalyticsTracker.track(AnalyticsEvent.LOGIN_STORE_SUGGESTION_HOST_CHANGED)
                (getLoginViaSiteAddressFragment() as? WooLoginSiteAddressFragment)?.showRedirectedSiteAddress(
                    siteAddress = finalUrl,
                    message = getString(R.string.login_store_suggestion_redirected),
                )
                return
            }
        }

        val destination = resolveSiteCheckDestination(
            isSuggestedLogin = isSuggestedLogin,
            logsInThroughWPCom = result.hasJetpack || connectSiteInfo?.shouldUseWPComAuth == true
        )
        if (destination == SiteCheckDestination.EMPTY_SITE_ADDRESS) {
            returnToEmptySiteAddressScreen()
            return
        }

        // If the redirect url is available, use that as the preferred url. Pass this url to the other fragments
        // with the protocol since it is needed for initiating forgot password flow etc in the login process.
        val inputSiteAddress = urlUtils.sanitiseUrl(result.urlAfterRedirects ?: result.url)

        // Save site address to app prefs so it's available to MainActivity regardless of how the user
        // logs into the app. Strip the protocol from this url string prior to saving to AppPrefs since it's
        // not needed and may cause issues when attempting to match the url to the authenticated account later
        // in the login process.
        val siteAddressClean = inputSiteAddress.replaceFirst(PROTOCOL_REGEX, "")
        appPrefsWrapper.setLoginSiteAddress(siteAddressClean)
        pendingSiteAddressWasNormalizedToHttps = result.wasUrlNormalizedToHttps
        if (destination == SiteCheckDestination.WPCOM_EMAIL) {
            showEmailLoginScreen(null)
        } else {
            appPrefsWrapper.isSiteWPComSuspended = result.isWPComSuspended
            if (result.isWPComSuspended) {
                AnalyticsTracker.track(
                    stat = AnalyticsEvent.BLACK_FLAGGED_WEBSITE_DETECTED,
                    properties = mapOf("event" to "login")
                )
            }
            loginViaSiteCredentials(inputSiteAddress)
        }
    }

    private fun returnToEmptySiteAddressScreen() {
        suggestedStoreLogin.end()
        appPrefsWrapper.removeLoginSiteAddress()
        (getLoginViaSiteAddressFragment() as? WooLoginSiteAddressFragment)?.clearSiteAddressWithMessage(
            getString(R.string.login_store_suggestion_unavailable)
        )
    }

    /**
     * Method called when Login with Site credentials link is clicked in the [LoginEmailFragment]
     * This method is called instead of [LoginListener.gotXmlRpcEndpoint] since calling that method overrides
     * the already saved [inputSiteAddress] without the protocol, with the same site address but with
     * the protocol. This may cause issues when attempting to match the url to the authenticated account later
     * in the login process.
     */
    override fun loginViaSiteCredentials(inputSiteAddress: String?) {
        // hide the keyboard
        org.wordpress.android.util.ActivityUtils.hideKeyboard(this)

        inputSiteAddress?.let { appPrefsWrapper.setLoginSiteAddress(it.replaceFirst(PROTOCOL_REGEX, "")) }

        unifiedLoginTracker.trackClick(Click.LOGIN_WITH_SITE_CREDS)

        clearCachedSites()
        showUsernamePasswordScreen(inputSiteAddress, null, null, null)
    }

    override fun gotXmlRpcEndpoint(inputSiteAddress: String?, endpointAddress: String?) {
        // Save site address to app prefs so it's available to MainActivity regardless of how the user
        // logs into the app.
        inputSiteAddress?.let { appPrefsWrapper.setLoginSiteAddress(it) }

        showUsernamePasswordScreen(inputSiteAddress, endpointAddress, null, null)
    }

    override fun handleSslCertificateError(
        memorizingTrustManager: MemorizingTrustManager?,
        callback: LoginListener.SelfSignedSSLCallback?
    ) {
        WooLog.e(WooLog.T.LOGIN, "Self-signed SSL certificate detected - can't proceed with the login.")
        // TODO: Support self-signed SSL sites and show dialog (only needed when XML-RPC support is added)
    }

    private fun viewHelpAndSupport(origin: HelpOrigin, extraTags: ArrayList<String>? = null) {
        val flow = unifiedLoginTracker.getFlow()
        val step = unifiedLoginTracker.previousStepBeforeHelpStep

        startActivity(HelpActivity.createIntent(this, origin, extraTags, flow?.value, step?.value))
    }

    override fun helpSiteAddress(url: String?) {
        url?.takeIf { it.isNotBlank() }?.let { unifiedLoginTracker.onSiteAddressEntered(it) }
        viewHelpAndSupport(HelpOrigin.LOGIN_SITE_ADDRESS)
    }

    override fun helpFindingSiteAddress(username: String?, siteStore: SiteStore?) {
        unifiedLoginTracker.trackClick(Click.HELP_FINDING_SITE_ADDRESS)
        startActivity(
            SupportRequestFormActivity.createIntent(
                context = this,
                origin = HelpOrigin.LOGIN_SITE_ADDRESS,
                extraTags = ArrayList()
            )
        )
    }

    // TODO This can be modified to also receive the URL the user entered, so we can make that the primary store
    override fun loggedInViaUsernamePassword(oldSitesIds: ArrayList<Int>) {
        showMainActivityAndFinish()
    }

    override fun helpEmailScreen(email: String?) {
        viewHelpAndSupport(HelpOrigin.LOGIN_EMAIL)
    }

    override fun helpSocialEmailScreen(email: String?) {
        viewHelpAndSupport(HelpOrigin.LOGIN_SOCIAL)
    }

    @Suppress("DEPRECATION")
    override fun addGoogleLoginFragment(isSignupFromLoginEnabled: Boolean) {
        val fragmentManager = supportFragmentManager
        val fragmentTransaction = fragmentManager.beginTransaction()
        val loginGoogleFragment = LoginGoogleFragment().apply {
            retainInstance = true
        }
        fragmentTransaction.add(loginGoogleFragment, LoginGoogleFragment.TAG)
        fragmentTransaction.commitAllowingStateLoss()
    }

    override fun helpMagicLinkRequest(email: String?) {
        viewHelpAndSupport(HelpOrigin.LOGIN_MAGIC_LINK)
    }

    override fun helpMagicLinkSent(email: String?) {
        viewHelpAndSupport(HelpOrigin.LOGIN_MAGIC_LINK)
    }

    override fun helpEmailPasswordScreen(email: String?) {
        viewHelpAndSupport(HelpOrigin.LOGIN_EMAIL_PASSWORD)
    }

    override fun help2FaScreen(email: String?) {
        viewHelpAndSupport(HelpOrigin.LOGIN_2FA)
    }

    override fun startPostLoginServices() {
        // TODO Start future NotificationsUpdateService
    }

    override fun helpUsernamePassword(url: String?, username: String?, isWpcom: Boolean) {
        val extraSupportTags = if (!isWpcom) {
            arrayListOf(APPLICATION_PASSWORD_LOGIN_ZENDESK_TAG)
        } else {
            null
        }
        viewHelpAndSupport(HelpOrigin.LOGIN_USERNAME_PASSWORD, extraTags = extraSupportTags)
    }

    // SmartLock

    override fun saveCredentialsInSmartLock(
        username: String?,
        password: String?,
        displayName: String,
        profilePicture: Uri?
    ) {
        // TODO: Hook for smartlock, if using
    }

    // Signup

    override fun helpSignupEmailScreen(email: String?) {
        viewHelpAndSupport(HelpOrigin.SIGNUP_EMAIL)
    }

    override fun helpSignupMagicLinkScreen(email: String?) {
        viewHelpAndSupport(HelpOrigin.SIGNUP_MAGIC_LINK)
    }

    override fun showSignupMagicLink(email: String?) {
        // TODO: Signup
    }

    override fun onTermsOfServiceClicked() {
        ChromeCustomTabUtils.launchUrl(this, urlUtils.tosUrlWithLocale, ThreeQuarters)
    }

    //  -- END: LoginListener implementation methods

    //  -- BEGIN: GoogleListener implementation methods

    override fun onGoogleEmailSelected(email: String?) {
        (supportFragmentManager.findFragmentByTag(LoginEmailFragment.TAG) as? LoginEmailFragment)?.setGoogleEmail(email)
    }

    override fun onGoogleLoginFinished() {
        (supportFragmentManager.findFragmentByTag(LoginEmailFragment.TAG) as? LoginEmailFragment)?.finishLogin()
    }

    override fun onGoogleSignupError(msg: String?) {
        msg?.let {
            uiMessageResolver.showSnack(it)
        }
    }

    //  -- END: GoogleListener implementation methods

    override fun showJetpackInstructions() {
        ChromeCustomTabUtils.launchUrl(this, AppUrls.JETPACK_INSTRUCTIONS)
    }

    override fun showJetpackTroubleshootingTips() {
        ChromeCustomTabUtils.launchUrl(this, AppUrls.JETPACK_TROUBLESHOOTING)
    }

    override fun showWhatIsJetpackDialog() {
        LoginWhatIsJetpackDialogFragment().show(supportFragmentManager, LoginWhatIsJetpackDialogFragment.TAG)
    }

    override fun showHelpFindingConnectedEmail() {
        AnalyticsTracker.track(AnalyticsEvent.LOGIN_BY_EMAIL_HELP_FINDING_CONNECTED_EMAIL_LINK_TAPPED)
        unifiedLoginTracker.trackClick(Click.HELP_FINDING_CONNECTED_EMAIL)

        LoginEmailHelpDialogFragment.newInstance(this)
            .show(supportFragmentManager, LoginEmailHelpDialogFragment.TAG)
    }

    override fun onEmailNeedMoreHelpClicked() {
        startActivity(HelpActivity.createIntent(this, HelpOrigin.LOGIN_CONNECTED_EMAIL_HELP, null))
    }

    override fun showEmailLoginScreen(siteAddress: String?) {
        if (siteAddress != null) {
            // Show the layout that includes the option to login with site credentials.
            val loginEmailFragment = getLoginEmailFragment(
                siteCredsLayout = true
            ) ?: LoginEmailFragment.newInstance(siteAddress, true)
            changeFragment(loginEmailFragment as Fragment, true, LoginEmailFragment.TAG_SITE_CREDS_LAYOUT)
        } else {
            val isSuggestedLogin = appPrefsWrapper.getLoginSiteAddress()
                ?.let { suggestedStoreLogin.isActiveFor(it) } == true
            val loginEmailFragment = getLoginEmailFragment(
                siteCredsLayout = false
            ) ?: WooLoginEmailFragment.newInstance(
                showSiteCredentialsFallback = shouldShowSiteCredentialsFallback(
                    shouldUseWPComAuth = connectSiteInfo?.shouldUseWPComAuth,
                    isSuggestedLogin = isSuggestedLogin
                )
            )
            changeFragment(loginEmailFragment as Fragment, true, LoginEmailFragment.TAG)
        }
    }

    override fun showUsernamePasswordScreen(
        siteAddress: String?,
        endpointAddress: String?,
        inputUsername: String?,
        inputPassword: String?
    ) = changeFragment(
        fragment = LoginSiteCredentialsFragment.newInstance(
            siteAddress = requireNotNull(siteAddress),
            isJetpackConnected = connectSiteInfo?.isJetpackConnected ?: false,
            username = inputUsername,
            password = inputPassword,
            wasUrlNormalizedToHttps = pendingSiteAddressWasNormalizedToHttps ||
                siteAddress.startsWith("http://", ignoreCase = true),
        ),
        shouldAddToBackStack = true,
        tag = LoginSiteCredentialsFragment.TAG
    ).also { pendingSiteAddressWasNormalizedToHttps = false }

    override fun onApplicationPasswordHelpRequired(
        verifiedLoginUrl: String?,
        applicationPasswordAuthorizationUrl: String,
        errorMessage: String
    ) {
        changeFragment(
            fragment = ApplicationPasswordTutorialFragment.newInstance(
                verifiedLoginUrl = verifiedLoginUrl,
                applicationPasswordAuthorizationUrl = applicationPasswordAuthorizationUrl,
                errorMessage = errorMessage
            ),
            shouldAddToBackStack = true,
            tag = ApplicationPasswordTutorialFragment.TAG
        )
    }

    override fun startJetpackInstall(siteAddress: String?) {
        siteAddress?.let {
            val url = "$JETPACK_CONNECT_URL?url=$it&mobile_redirect=$JETPACK_CONNECTED_REDIRECT_URL&from=mobile"
            ChromeCustomTabUtils.launchUrl(this, url)
        }
    }

    override fun gotUnregisteredEmail(email: String?) {
        // Show the 'No WordPress.com account found' screen
        LoginNoWPcomAccountFoundDialogFragment().show(LoginNoWPcomAccountFoundDialogFragment.TAG)
    }

    override fun gotUnregisteredSocialAccount(
        email: String?,
        displayName: String?,
        idToken: String?,
        photoUrl: String?,
        service: String?
    ) {
        TODO("Not yet implemented")
    }

    override fun helpSignupConfirmationScreen(email: String?) {
        TODO("Not yet implemented")
    }

    override fun showSignupSocial(
        email: String?,
        displayName: String?,
        idToken: String?,
        photoUrl: String?,
        service: String?
    ) {
        TODO("Not yet implemented")
    }

    override fun useMagicLinkInstead(
        email: String?,
        verifyEmail: Boolean,
        requestAtStart: Boolean,
        fallbackButton: MagicLinkFallbackButton
    ) = showMagicLinkRequestScreen(
        email = email,
        verifyEmail = verifyEmail,
        fallbackButton = fallbackButton,
        forceRequestAtStart = requestAtStart
    )

    /**
     * Allows for special handling of errors that come up during the login by address: check site address.
     */
    override fun handleSiteAddressError(siteInfo: ConnectSiteInfoPayload) {
        org.wordpress.android.util.ActivityUtils.hideKeyboard(this)
        unifiedLoginTracker.onSiteAddressEntered(siteInfo.url)
        if (siteInfo.error?.wpApiDiscovery?.wpApiBaseUrl != null) {
            val destination = resolveSiteCheckDestination(
                isSuggestedLogin = suggestedStoreLogin.onAddressSubmitted(siteInfo.url),
                logsInThroughWPCom = false
            )
            if (destination == SiteCheckDestination.EMPTY_SITE_ADDRESS) {
                returnToEmptySiteAddressScreen()
            } else {
                pendingSiteAddressWasNormalizedToHttps = siteInfo.wasUrlNormalizedToHttps
                LoginSiteInfoFallbackDialogFragment.newInstance(siteInfo.url)
                    .show(LoginSiteInfoFallbackDialogFragment.TAG)
            }
        } else if (!siteInfo.isWordPress) {
            // show the "not WordPress error" screen
            LoginNotWPDialogFragment().show(LoginNotWPDialogFragment.TAG)
        } else {
            // Just in case we use this method for a different scenario in the future
            TODO("Handle a new error scenario")
        }
    }

    override fun onWhatIsWordPressLinkClicked() {
        ChromeCustomTabUtils.launchUrl(this, LOGIN_WITH_EMAIL_WHAT_IS_WORDPRESS_COM_ACCOUNT)
        unifiedLoginTracker.trackClick(Click.WHAT_IS_WORDPRESS_COM)
    }

    override fun onLoginWithSiteCredentialsFallbackClicked() {
        loginViaSiteCredentials(appPrefsWrapper.getLoginSiteAddress())
    }

    override fun onCarouselFinished() {
        showPrologueFragment()
    }

    override fun isStoreSuggestionAllowed() = getLoginMode() == LoginMode.WOO_LOGIN_MODE

    override fun onStoreSuggestionAccepted(siteUrl: String, host: String) {
        if (!isStoreSuggestionAllowed()) return
        appPrefsWrapper.setOnboardingCarouselDisplayed(true)
        disableDynamicEdgeToEdge()
        loginViaSiteAddress(prefilledSiteUrl = siteUrl)
        suggestedStoreLogin.start(host)
    }

    @SuppressWarnings("unused")
    @Subscribe(threadMode = MAIN)
    fun onFetchedConnectSiteInfo(event: OnConnectSiteInfoChecked) {
        connectSiteInfo = if (event.isError) {
            null
        } else {
            event.info.let {
                ConnectSiteInfo(
                    isWPCom = it.isWPCom,
                    isJetpackConnected = it.isJetpackConnected,
                    isJetpackActive = it.isJetpackActive
                )
            }
        }
    }

    private fun clearCachedSites() {
        // Clear all sites from the DB to avoid any conflicts with the new login
        // Sometimes, the same website could be fetched from different APIs (WPCom or WPApi), and if cached twice
        // during successive login attempts, it leads to some issues later
        dispatcher.dispatch(SiteActionBuilder.newRemoveAllSitesAction())
    }

    private fun handleQrLoginEntry() {
        when {
            qrLoginAvailability.isAvailableForDeepLink() -> intent.data?.let { uri -> handleQrLoginUri(uri) }
            accountRepository.isUserLoggedIn() -> finish()
            else -> showFreshLoginPrologue()
        }
    }

    private fun handleQrLoginUri(uri: Uri) {
        unifiedLoginTracker.setFlow(Flow.LOGIN_QR.value)
        changeFragment(QrLoginScannerFragment.forDeepLink(uri.toString()), true, QrLoginScannerFragment.TAG)
    }

    private fun handleAppLoginUri(uri: Uri) {
        if (accountRepository.isUserLoggedIn()) {
            val payload = qrLoginPayloadParser.parse(uri.toString()) as? QrLoginPayload.AppLogin
            if (payload == null) {
                AnalyticsTracker.track(
                    stat = AnalyticsEvent.LOGIN_MALFORMED_APP_LOGIN_LINK,
                    properties = mapOf(KEY_URL to uri.toString())
                )
                ToastUtils.showToast(this, R.string.login_app_login_malformed_link)
                finish()
            } else {
                changeFragment(
                    SessionReplaceFragment.forAppLogin(
                        rawLink = uri.toString(),
                        incomingTarget = payload.toIncomingTarget(),
                    ),
                    shouldAddToBackStack = true,
                    tag = SessionReplaceFragment.TAG,
                )
            }
            return
        }
        unifiedLoginTracker.setFlow(Flow.LOGIN_QR.value)
        val siteUrl = uri.getQueryParameter(SITE_URL_PARAMETER) ?: ""
        val wpComEmail = uri.getQueryParameter(WP_COM_EMAIL_PARAMETER) ?: ""
        val username = uri.getQueryParameter(USERNAME_PARAMETER) ?: ""
        when {
            siteUrl.isNotEmpty() && wpComEmail.isNotEmpty() -> {
                trackAppLoginSuccess(flow = VALUE_WP_COM)
                showAppLoginWpComEmail(siteUrl = siteUrl, wpComEmail = wpComEmail)
            }

            siteUrl.isNotEmpty() && username.isNotEmpty() -> {
                trackAppLoginSuccess(flow = VALUE_NO_WP_COM)
                showAppLoginSiteCredentials(siteUrl = siteUrl, username = username)
            }

            else -> {
                AnalyticsTracker.track(
                    stat = AnalyticsEvent.LOGIN_MALFORMED_APP_LOGIN_LINK,
                    properties = mapOf(KEY_URL to uri.toString())
                )
                ToastUtils.showToast(this, R.string.login_app_login_malformed_link)
                showPrologue()
            }
        }
    }

    private fun trackAppLoginSuccess(flow: String) {
        AnalyticsTracker.track(
            stat = AnalyticsEvent.LOGIN_APP_LOGIN_LINK_SUCCESS,
            properties = mapOf(KEY_FLOW to flow)
        )
    }

    /**
     * Shared UI entry point for the self-hosted `app-login` flow — used by both the OS-deeplink
     * handler ([handleAppLoginUri]) and the in-app QR scanner ([onQrLoginAppLoginCredentials]).
     * Each caller owns its own analytics event with the correct `source` value, so we keep
     * tracking out of this helper.
     */
    private fun showAppLoginSiteCredentials(siteUrl: String, username: String) {
        showUsernamePasswordScreen(
            siteAddress = siteUrl,
            inputUsername = username,
            endpointAddress = null,
            inputPassword = null
        )
    }

    /**
     * Shared UI entry point for the WP.com `app-login` flow — symmetric to
     * [showAppLoginSiteCredentials]. Each caller owns its own analytics event.
     */
    private fun showAppLoginWpComEmail(siteUrl: String, wpComEmail: String) {
        gotWpcomSiteInfo(siteUrl)
        showEmailPasswordScreen(email = wpComEmail, verifyEmail = false)
    }

    private fun keepTrackOfAgeEligibility() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ageEligibilityChecker.ageEligibilityState.collect { ageEligibilityState ->
                    when (ageEligibilityState.decision) {
                        AgeEligibilityDecision.Allowed -> {
                            dismissAgeVerificationRequiredDialog()
                            dismissAgeRestrictionDialog()
                        }
                        AgeEligibilityDecision.VerificationRequired -> {
                            dismissAgeRestrictionDialog()
                            showAgeVerificationRequiredDialog()
                        }
                        is AgeEligibilityDecision.Restricted -> {
                            dismissAgeVerificationRequiredDialog()
                            showAgeRestrictionDialog(ageEligibilityState)
                        }
                    }
                }
            }
        }
    }

    private fun showAgeRestrictionDialog(state: AgeEligibilityChecker.AgeEligibilityState) {
        ageRestrictionDialog?.takeIf { it.isShowing }?.let { dialog ->
            dialog.setMessage(getString(state.ageRestrictedMessage))
            return
        }

        ageRestrictionDialog = AlertDialog.Builder(this)
            .setTitle(state.ageRestrictedTitle)
            .setMessage(state.ageRestrictedMessage)
            .setCancelable(false)
            .setPositiveButton(R.string.dialog_ok) { _, _ -> finishAffinity() }
            .setNegativeButton(R.string.support_contact) { _, _ ->
                AnalyticsTracker.track(stat = AnalyticsEvent.ACCOUNT_AGE_RESTRICTION_CONTACT_SUPPORT_TAPPED)
                ageRestrictionSupportLauncher.open(this)
            }
            .create()
            .also {
                it.show()
                AnalyticsTracker.track(stat = AnalyticsEvent.ACCOUNT_AGE_RESTRICTION_DIALOG_SHOWN)
            }
    }

    private fun dismissAgeRestrictionDialog() {
        ageRestrictionDialog?.dismiss()
        ageRestrictionDialog = null
    }

    override fun onAgeVerificationPlayStoreOpened() {
        ageEligibilityChecker.onPlayStoreOpenedForVerification()
    }

    override fun onAgeVerificationRetryRequested() {
        lifecycleScope.launch {
            ageEligibilityChecker.checkAge(this@LoginActivity, AgeCheckTrigger.MANUAL_RETRY)
        }
    }

    /**
     * Show a DialogFragment using the current Fragment's childFragmentManager.
     * This is useful to make sure the dialog's lifecycle is linked to the Fragment that invokes it and that it would
     * be dismissed when we navigate to another Fragment.
     */
    private fun DialogFragment.show(tag: String) {
        val currentFragment = supportFragmentManager.findFragmentById(R.id.fragment_container)!!

        show(currentFragment.childFragmentManager, tag)
    }

    @VisibleForTesting
    @Parcelize
    internal data class ConnectSiteInfo(
        val isWPCom: Boolean,
        val isJetpackConnected: Boolean,
        val isJetpackActive: Boolean
    ) : Parcelable {
        val shouldUseWPComAuth: Boolean
            get() = isWPCom
    }
}
