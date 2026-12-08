package com.woocommerce.android.ui.woopos.root

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import com.woocommerce.android.R
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.LoginActivity
import com.woocommerce.android.ui.login.MagicLinkInterceptActivity
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderOnboardingActivity
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
import com.woocommerce.android.ui.woopos.common.composeui.modifier.gesturesOrButtonsNavigationPadding
import com.woocommerce.android.ui.woopos.home.items.coupons.creation.WooPosCouponCreationFacade
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.roles.lock.WooPosRestorePOS
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.isWooPosAppPinned
import com.woocommerce.android.ui.woopos.support.WooPosGetSupportFacade
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEntryPointKeeper
import com.woocommerce.android.ui.woopos.util.ext.lockWooPosOrientation
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.WooLog
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wordpress.android.util.ToastUtils
import java.lang.ref.WeakReference
import javax.inject.Inject

@AndroidEntryPoint
class WooPosActivity : AppCompatActivity(), WooPosEntryRules.Owner {
    @Inject
    lateinit var wooPosGetSupportFacade: WooPosGetSupportFacade

    @Inject
    lateinit var wooPosCouponCreationFacade: WooPosCouponCreationFacade

    @Inject
    lateinit var wooPosPeriodicSyncFacade: WooPosPeriodicSyncFacade

    @Inject
    lateinit var analyticsEntryPointKeeper: WooPosAnalyticsEntryPointKeeper

    @Inject lateinit var selectedSite: SelectedSite

    @Inject lateinit var featureFlags: FeatureFlagRepository

    @Inject lateinit var accessSessionProvider: Lazy<WooPosAccessSession>

    @Inject lateinit var autoLockProvider: Lazy<WooPosAutoLock>

    private val accessSession get() = accessSessionProvider.get()
    private var saleSiteId: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        var restoringFromLauncher = !hasInitializedSession && intent.getBooleanExtra(EXTRA_RESTORE_FROM_LAUNCHER, false)
        val splashScreen = if (restoringFromLauncher) installSplashScreen() else null
        // POS is session-based: cart, product cache, order cache, and data source selection
        // all live in in-memory singletons set up by the splash flow. On a config change
        // (theme, rotation, font scale) the process stays alive and the singletons survive,
        // so we preserve savedInstanceState and let Compose Navigation restore the back
        // stack to the screen the user was on. On process death the OS spawns a fresh
        // process with empty singletons; restoring the back stack to a non-splash route
        // would skip initialization and crash in WooPosProductsDataSource — so we discard
        // savedInstanceState to force a fresh splash. hasInitializedSession is process-
        // scoped: it's reset to false in a new process, true after the first onCreate.
        super.onCreate(if (hasInitializedSession) savedInstanceState else null)
        hasInitializedSession = true
        splashScreen?.setKeepOnScreenCondition { restoringFromLauncher }
        if (requiresStartupAdmission(featureFlags)) protectWindow(this, true)
        saleSiteId = selectedSite.getOrNull()?.id
        // The facade registers an Activity result before STARTED.
        lifecycle.addObserver(wooPosCouponCreationFacade)
        val blockStartupBack = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        }
        onBackPressedDispatcher.addCallback(this, blockStartupBack)
        lifecycleScope.launch {
            featureFlags.awaitRemoteFlagsLoaded()
            current = WeakReference(this@WooPosActivity)
            // Store Management below POS shares its task and must not be covered as a newer Activity.
            lastStarted = WeakReference(this@WooPosActivity)
            observeSession()
            WindowCompat.setDecorFitsSystemWindows(window, false)
            lockWooPosOrientation()
            lifecycle.addObserver(wooPosGetSupportFacade)
            lifecycleScope.launch {
                accessSession.state.first { !it.isLocked }
                lifecycle.addObserver(wooPosPeriodicSyncFacade)
            }
            setContent {
                CompositionLocalProvider(LocalWooPosUserActivity provides autoLockProvider.get()::onUserActivity) {
                    WooPosTheme {
                        WooPosRootScreen(
                            modifier = Modifier.gesturesOrButtonsNavigationPadding(),
                            onRestoredScreenPlaced = if (splashScreen != null) {
                                { restoringFromLauncher = false }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }

    private fun observeSession() {
        lifecycleScope.launch {
            selectedSite.observe().distinctUntilChangedBy { it?.id }.collect { site ->
                // Logout leaves no site; its own flow opens Login, so only a store switch closes POS here.
                if (site != null && site.id != saleSiteId) {
                    if (isTaskRoot) finishAndRemoveTask() else finish()
                }
            }
        }
        lifecycleScope.launch {
            accessSession.state.collect { state ->
                protectWindow(this@WooPosActivity, accessSession.isEnabled)
                if (state.isLocked) {
                    lastStarted?.get()?.takeIf { it !== this@WooPosActivity && it.taskId == taskId }
                        ?.let(::coverPresentation)
                } else {
                    restorePresentation()
                }
            }
        }
    }

    private fun coverPresentation(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val presentationFlag = if (activity is WooPosCardReaderOnboardingActivity) {
            coveredActivity = WeakReference(activity)
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        } else {
            activity.finish()
            Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        protectWindow(activity, true)
        startActivity(
            Intent(this, WooPosActivity::class.java)
                .addFlags(presentationFlag or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    private fun restorePresentation() {
        if (current?.get() !== this) return
        if (accessSession.approvalScope() == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val activity = coveredActivity?.get()?.takeIf { !it.isFinishing && !it.isDestroyed && it.taskId == taskId }
        coveredActivity = null
        if (activity != null) {
            startActivity(
                Intent().setComponent(activity.componentName)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        restorePresentation()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (current?.get() === this) autoLockProvider.get().onUserActivity()
    }

    override fun onPause() {
        super.onPause()
        endPosSessionIfFinishing()
    }

    override fun onDestroy() {
        if (current?.get() === this) {
            current = null
            if (isFinishing) coveredActivity = null
        }
        endPosSessionIfFinishing()
        super.onDestroy()
    }

    private fun endPosSessionIfFinishing() {
        if (isFinishing) analyticsEntryPointKeeper.onPosSessionEnded()
    }

    internal fun finishAuthorizedExit() {
        lifecycleScope.launch { exitPOS(returnToMain = true) }
    }

    override val isProtected get() = accessSession.isEnabled

    override fun canExit() = accessSession.allows(WooPosCapability.EXIT_POS)

    override suspend fun exit() = exitPOS(returnToMain = false)

    private suspend fun exitPOS(returnToMain: Boolean) = withContext(NonCancellable) {
        val pinned = isWooPosAppPinned(getSystemService(ActivityManager::class.java).lockTaskModeState)
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = isTaskRoot, pinned = pinned, returnToMain = returnToMain)
        if (exit == WooPosEntryRules.Exit.BLOCKED) {
            // A pinned task cannot lose its last Activity, so Store Management must not replace POS there.
            ToastUtils.showToast(this@WooPosActivity, R.string.woopos_exit_unpin_first)
            return@withContext false
        }
        if (!accessSession.end()) return@withContext false
        if (exit == WooPosEntryRules.Exit.FINISH_AND_OPEN_MAIN) {
            // A launcher intent would only bring this task forward, so Store Management is added to it directly.
            startActivity(Intent(this@WooPosActivity, MainActivity::class.java))
        }
        finish()
        true
    }

    private fun protectWindow(activity: Activity, protected: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.setRecentsScreenshotEnabled(!protected)
        } else if (protected) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    companion object {
        private const val EXTRA_RESTORE_FROM_LAUNCHER = "restore_pos_from_launcher"

        private var hasInitializedSession = false
        private var current: WeakReference<WooPosActivity>? = null
        private var coveredActivity: WeakReference<Activity>? = null

        private var lastStarted: WeakReference<Activity>? = null

        private fun activeSaleOwner(): WooPosActivity? = current?.get()?.takeIf {
            !it.isFinishing && it.saleSiteId != null && it.saleSiteId == it.selectedSite.getOrNull()?.id
        }

        internal fun requiresStartupAdmission(featureFlags: FeatureFlagRepository): Boolean =
            !featureFlags.areRemoteFlagsLoaded || featureFlags.isEnabled(FeatureFlag.WOO_POS_ROLES) ||
                activeSaleOwner()?.accessSession?.isEnabled == true

        internal fun sessionFor(activity: Activity): WooPosAccessSession? =
            activeSaleOwner()?.takeIf { it.taskId == activity.taskId }?.accessSession

        // POS shares the Store Management task, so an entry in that task only needs to leave.
        private fun showPOS(activity: Activity, fromLauncher: Boolean = false) {
            val owner = activeSaleOwner()
            if (owner != null && owner.taskId == activity.taskId) {
                activity.finish()
                return
            }
            try {
                activity.startActivity(
                    Intent(activity, WooPosActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                        .putExtra(EXTRA_RESTORE_FROM_LAUNCHER, fromLauncher)
                )
                activity.finish()
            } catch (e: ActivityNotFoundException) {
                showPOSRetry(activity, e)
            } catch (e: SecurityException) {
                showPOSRetry(activity, e)
            }
        }

        private fun showPOSRetry(activity: Activity, e: Exception) {
            WooLog.e(WooLog.T.POS, "Unable to open protected POS: ${e.javaClass.simpleName}")
            AlertDialog.Builder(activity)
                .setMessage(R.string.woopos_launch_retry_message)
                .setCancelable(false)
                .setPositiveButton(R.string.retry) { _, _ -> showPOS(activity) }
                .show()
        }

        fun containMainTask(activity: Activity, restorePOS: WooPosRestorePOS) {
            lastStarted = WeakReference(activity)
            if (activity is WooPosActivity || activity is WooPosEntryActivity || activity.isFinishing) return
            if (entryResolution(activity)?.value == true || !SelectedSite.hasSelectedSiteId(activity)) return
            if (containWithLiveOwner(activity)) return
            val lifecycleOwner = activity as? LifecycleOwner ?: return
            val removeCover = coverUntilStopped(activity)
            lifecycleOwner.lifecycleScope.launch {
                val reopenPOS = restorePOS()
                lifecycleOwner.lifecycle.withStarted {
                    if (activity.isFinishing || containWithLiveOwner(activity, removeCover)) return@withStarted
                    val readerNeedsOwner = activity is WooPosCardReaderOnboardingActivity && activity.needsPOSOwner &&
                        SelectedSite.hasSelectedSiteId(activity)
                    if (reopenPOS || readerNeedsOwner) {
                        showPOS(activity)
                    } else {
                        removeCover()
                    }
                }
            }
        }

        private fun containWithLiveOwner(activity: Activity, removeCover: (() -> Unit)? = null): Boolean {
            val owner = activeSaleOwner() ?: return false
            when {
                !owner.accessSession.isEnabled -> removeCover?.invoke()
                // Another app's task can host an Activity started without a new task.
                activity.taskId != owner.taskId -> {
                    if (removeCover == null) coverUntilStopped(activity)
                    showPOS(activity)
                }
                else -> {
                    owner.protectWindow(activity, true)
                    if (owner.accessSession.state.value.isLocked) {
                        owner.coverPresentation(activity)
                    } else {
                        removeCover?.invoke()
                    }
                }
            }
            return true
        }

        private fun entryResolution(activity: Activity) = when (activity) {
            is MainActivity -> activity.resolvingPOSLaunch
            is LoginActivity -> activity.resolvingPOSEntry
            is MagicLinkInterceptActivity -> activity.resolvingPOSEntry
            else -> null
        }

        internal suspend fun awaitStartupAdmission(activity: Activity, restorePOS: WooPosRestorePOS): Boolean {
            if (activity is WooPosActivity) {
                activity.featureFlags.awaitRemoteFlagsLoaded()
                activity.accessSession.state.first { !it.isLocked }
                return !activity.isFinishing
            }
            entryResolution(activity)?.first { !it }
            return !activity.isFinishing && !WooPosEntryRules.keepsPOS(activeSaleOwner(), restorePOS)
        }

        private fun coverUntilStopped(activity: Activity): () -> Unit {
            val lifecycleOwner = activity as? LifecycleOwner ?: return {}
            val decor = activity.window.decorView as? ViewGroup ?: return {}
            val cover = View(activity).apply {
                setBackgroundColor(Color.BLACK)
                isClickable = true
            }
            decor.addView(cover, ViewGroup.LayoutParams(-1, -1))
            val accessibility = decor.importantForAccessibility
            decor.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val observer = object : DefaultLifecycleObserver {
                fun remove() {
                    if (cover.parent !== decor) return
                    decor.removeView(cover)
                    decor.importantForAccessibility = accessibility
                    lifecycleOwner.lifecycle.removeObserver(this)
                }
                override fun onStop(owner: LifecycleOwner) = remove()
                override fun onDestroy(owner: LifecycleOwner) = remove()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            return observer::remove
        }

        internal suspend fun admitEntry(
            activity: Activity,
            restorePOS: WooPosRestorePOS,
            fromLauncher: Boolean = false,
        ): Boolean {
            val blocked = if (fromLauncher) {
                WooPosEntryRules.keepsPOS(activeSaleOwner(), restorePOS)
            } else {
                !WooPosEntryRules.canLeavePOS(activeSaleOwner(), restorePOS)
            }
            currentCoroutineContext().ensureActive()
            if (activity.isFinishing) return false
            if (!blocked) return true

            activity.setIntent(Intent(activity, activity.javaClass))
            showPOS(activity, fromLauncher)
            return false
        }
    }
}
