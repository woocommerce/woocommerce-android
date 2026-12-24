package com.woocommerce.android.ui.woopos.root

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import androidx.lifecycle.withStarted
import com.woocommerce.android.R
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.login.LoginActivity
import com.woocommerce.android.ui.login.MagicLinkInterceptActivity
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderOnboardingActivity
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
import com.woocommerce.android.ui.woopos.common.composeui.modifier.gesturesOrButtonsNavigationPadding
import com.woocommerce.android.ui.woopos.home.items.coupons.creation.WooPosCouponCreationFacade
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalViewModel
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.isWooPosAppPinned
import com.woocommerce.android.ui.woopos.support.WooPosGetSupportFacade
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEntryPointKeeper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.ext.lockWooPosOrientation
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.WooLog
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wordpress.android.util.ToastUtils
import java.lang.ref.WeakReference
import java.util.WeakHashMap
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

    @Inject lateinit var accountRepository: AccountRepository

    @Inject lateinit var featureFlags: FeatureFlagRepository

    @Inject lateinit var shouldReopenPOS: WooPosShouldReopenPOS

    @Inject lateinit var accessSessionProvider: Lazy<WooPosAccessSession>

    @Inject lateinit var autoLockProvider: Lazy<WooPosAutoLock>

    private val accessSession get() = accessSessionProvider.get()
    private val approval by viewModels<WooPosApprovalViewModel>()
    private var coveredByActivity = false
    internal val pendingEntry = WooPosEntryRules.PendingEntry(this)
    private var saleSiteId: Int? = null
    private var startOrder = 0L
    internal val lockTransition by lazy {
        WooPosLockTransition(window) {
            activeSaleOwner() === this && lifecycle.currentState == Lifecycle.State.RESUMED &&
                accessSession.isSessionCurrent
        }
    }

    @Inject
    lateinit var rolesAnalytics: WooPosRolesAnalyticsTracker

    override fun onCreate(savedInstanceState: Bundle?) {
        var restoringFromLauncher = !hasInitializedSession &&
            (savedInstanceState != null || intent.getBooleanExtra(EXTRA_RESTORE_FROM_LAUNCHER, false))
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
        if (!accountRepository.isUserLoggedIn()) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
            finish()
            return
        }
        startOrder = savedInstanceState?.takeIf { hasInitializedSession }?.getLong(STATE_START_ORDER) ?: ++startCount
        hasInitializedSession = true
        splashScreen?.setKeepOnScreenCondition { restoringFromLauncher }
        if (requiresStartupAdmission(shouldReopenPOS)) protectWindow(this, true)
        saleSiteId = selectedSite.getOrNull()?.id
        lifecycle.addObserver(wooPosCouponCreationFacade)
        onBackPressedDispatcher.addCallback(this) {}
        lifecycleScope.launch {
            featureFlags.awaitRemoteFlagsLoaded()
            current?.get()?.lockTransition?.cancel()
            current = WeakReference(this@WooPosActivity)
            observeSession()
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.RESUMED) { rolesAnalytics.observeDeviceSecurity() }
            }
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
                            onRestoredScreenPlaced = { restoringFromLauncher = false }.takeIf { splashScreen != null },
                        )
                    }
                }
            }
        }
    }

    private fun observeSession() {
        lifecycleScope.launch {
            selectedSite.observe().distinctUntilChangedBy { it?.id }.collect { site ->
                if (site?.id != saleSiteId) lockTransition.cancel()
                if (site != null && site.id != saleSiteId) {
                    if (isTaskRoot) finishAndRemoveTask() else finish()
                }
            }
        }
        lifecycleScope.launch {
            autoLockProvider.get().blocksExit.collect { blocked ->
                if (blocked) {
                    pendingEntry.dismiss()
                    if (approval.state.value?.action == WooPosApprovalAction.Exit) approval.dismiss()
                }
            }
        }
        lifecycleScope.launch {
            accessSession.state.collect { state ->
                protectWindow(this@WooPosActivity, isProtected)
                window.decorView.importantForAccessibility = if (state.isLocked) {
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                } else {
                    View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                }
                lockTransition.onSessionChanged(state)
                if (state.isLocked) {
                    pendingEntry.dismiss()
                    started.filter { (activity, order) -> order > startOrder && activity.taskId == taskId }
                        .keys.forEach(::coverPresentation)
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

    private val blocksSaleInput: Boolean
        get() = current?.get() === this && accessSession.state.value.isLocked

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = blocksSaleInput || super.dispatchTouchEvent(event)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = blocksSaleInput || super.dispatchKeyEvent(event)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) lockTransition.onSaleFocusLost()
    }

    override fun onPause() {
        lockTransition.cancel()
        super.onPause()
        endPosSessionIfFinishing()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_START_ORDER, startOrder)
    }

    override fun onDestroy() {
        pendingEntry.dismiss()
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

    internal fun finishAuthorizedExit(target: WooPosEntryRules.PendingEntry.Request? = null) {
        lifecycleScope.launch {
            // A link can't close POS while a payment is unconfirmed, but the cashier can choose to leave.
            val autoLock = autoLockProvider.get()
            val isBlocked = if (target == null) autoLock.isPaymentInProgress.value else autoLock.blocksExit.value
            val exited = !isBlocked && exitPOS(returnToMain = target == null)
            if (target?.resumeReceiver != null) {
                target.resumeReceiver.invoke(exited)
            } else if (exited && target != null) {
                launchEntry(this@WooPosActivity) { startActivity(target.intent) }
            }
        }
    }

    override val isProtected get() = accessSession.isEnabled

    override val isPaymentInProgress get() = autoLockProvider.get().blocksExit.value

    override fun canRequestExit() = activeSaleOwner() === this && !accessSession.state.value.isLocked

    private suspend fun exitPOS(returnToMain: Boolean) = withContext(NonCancellable) {
        val pinned = isWooPosAppPinned(getSystemService(ActivityManager::class.java).lockTaskModeState)
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = isTaskRoot, pinned = pinned, returnToMain = returnToMain)
        if (exit == WooPosEntryRules.Exit.BLOCKED) {
            ToastUtils.showToast(this@WooPosActivity, R.string.woopos_exit_unpin_first)
            return@withContext false
        }
        if (!accessSession.end()) return@withContext false
        if (exit == WooPosEntryRules.Exit.FINISH_AND_OPEN_MAIN) {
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
        private const val STATE_START_ORDER = "pos_start_order"

        private var hasInitializedSession = false
        private var current: WeakReference<WooPosActivity>? = null
        private var coveredActivity: WeakReference<Activity>? = null

        private val started = WeakHashMap<Activity, Long>()
        private var startCount = 0L

        private fun activeSaleOwner(): WooPosActivity? = current?.get()?.takeIf {
            !it.isFinishing && it.saleSiteId != null && it.saleSiteId == it.selectedSite.getOrNull()?.id
        }

        internal fun requiresStartupAdmission(shouldReopenPOS: WooPosShouldReopenPOS): Boolean =
            activeSaleOwner()?.isProtected == true || shouldReopenPOS.mayReopen()

        internal fun sessionFor(activity: Activity): WooPosAccessSession? =
            activeSaleOwner()?.takeIf { it.taskId == activity.taskId }?.accessSession

        internal fun onTaskActivityResumed(activity: Activity) {
            val owner = activeSaleOwner() ?: return
            if (activity.taskId != owner.taskId || activity.isFinishing) return
            if (entryResolution(activity)?.value == true) return
            owner.coveredByActivity = activity !== owner
            if (owner.coveredByActivity) owner.pendingEntry.dismiss()
        }

        private fun launchEntry(activity: Activity, launch: () -> Unit): Boolean {
            try {
                launch()
                return true
            } catch (e: ActivityNotFoundException) {
                WooLog.e(WooLog.T.POS, "Entry activity unavailable")
            } catch (e: SecurityException) {
                WooLog.e(WooLog.T.POS, "Entry launch denied")
            }
            ToastUtils.showToast(activity, R.string.error_generic)
            return false
        }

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
                showPOSRetry(activity, fromLauncher, e)
            } catch (e: SecurityException) {
                showPOSRetry(activity, fromLauncher, e)
            }
        }

        private fun showPOSRetry(activity: Activity, fromLauncher: Boolean, e: Exception) {
            activeSaleOwner()?.pendingEntry?.dismiss()
            WooLog.e(WooLog.T.POS, "Unable to open protected POS: ${e.javaClass.simpleName}")
            AlertDialog.Builder(activity)
                .setMessage(R.string.woopos_launch_retry_message)
                .setCancelable(false)
                .setPositiveButton(R.string.retry) { _, _ -> showPOS(activity, fromLauncher) }
                .show()
        }

        fun containMainTask(activity: Activity, shouldReopenPOS: WooPosShouldReopenPOS) {
            if (activity is WooPosActivity || activity is WooPosEntryActivity || activity.isFinishing) return
            started[activity] = ++startCount
            if (entryResolution(activity)?.value == true) return
            if (!SelectedSite.hasSelectedSiteId(activity) || containWithLiveOwner(activity)) return
            val lifecycleOwner = activity as? LifecycleOwner ?: return
            val removeCover = coverUntilStopped(activity)
            lifecycleOwner.lifecycleScope.launch {
                val keepPOS = WooPosEntryRules.keepsPOS(activeSaleOwner(), shouldReopenPOS)
                lifecycleOwner.lifecycle.withStarted {
                    if (activity.isFinishing || containWithLiveOwner(activity, removeCover)) return@withStarted
                    val readerNeedsOwner = activity is WooPosCardReaderOnboardingActivity && activity.needsPOSOwner &&
                        SelectedSite.hasSelectedSiteId(activity)
                    if (keepPOS || readerNeedsOwner) {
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
                !owner.isProtected -> removeCover?.invoke()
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

        internal suspend fun awaitStartupAdmission(
            activity: Activity,
            shouldReopenPOS: WooPosShouldReopenPOS,
        ): Boolean {
            if (activity is WooPosActivity) {
                activity.featureFlags.awaitRemoteFlagsLoaded()
                activity.accessSession.state.first { !it.isLocked }
                return !activity.isFinishing
            }
            entryResolution(activity)?.first { !it }
            return !activity.isFinishing && !WooPosEntryRules.keepsPOS(activeSaleOwner(), shouldReopenPOS)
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

        internal fun isImageShare(intent: Intent): Boolean =
            intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE

        // Keep the receiver's temporary URI permissions alive. Continue in the original MainActivity.
        private suspend fun awaitImageShare(activity: MainActivity, owner: WooPosActivity, target: Intent): Boolean {
            val decision = CompletableDeferred<Boolean>()
            if (!owner.pendingEntry.request(target, decision::complete)) {
                activity.finish()
                return false
            }
            val sameTask = activity.taskId == owner.taskId
            try {
                val shown = launchEntry(activity) {
                    if (sameTask) {
                        activity.startActivity(
                            Intent(activity, WooPosActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        )
                    } else {
                        owner.moveToFront()
                    }
                }
                val approved = shown && decision.await()
                if (approved && (sameTask || launchEntry(activity) { activity.moveToFront() })) {
                    return activity.lifecycle.withResumed { !activity.isFinishing }
                }
                activity.finish()
                return false
            } finally {
                if (!decision.isCompleted) owner.pendingEntry.dismiss()
            }
        }

        private fun Activity.moveToFront() {
            val tasks = getSystemService(ActivityManager::class.java).appTasks

            @Suppress("DEPRECATION")
            val task = tasks.firstOrNull { it.taskInfo?.id == taskId } ?: throw ActivityNotFoundException()
            task.moveToFront()
        }

        internal suspend fun admitEntry(
            activity: Activity,
            shouldReopenPOS: WooPosShouldReopenPOS,
            fromLauncher: Boolean = false,
        ): Boolean {
            val owner = activeSaleOwner()
            val entry = WooPosEntryRules.entry(owner, shouldReopenPOS, fromLauncher)
            currentCoroutineContext().ensureActive()
            if (activity.isFinishing) return false
            if (entry == WooPosEntryRules.Entry.ADMIT) return true
            if (entry == WooPosEntryRules.Entry.CONFIRM && owner != null) {
                return requestExit(activity, owner)
            }
            activity.setIntent(Intent(activity, activity.javaClass))
            showPOS(activity, fromLauncher)
            return false
        }

        private suspend fun requestExit(activity: Activity, owner: WooPosActivity): Boolean {
            if (owner.coveredByActivity) {
                activity.finish()
                return false
            }
            if (activity is MainActivity && isImageShare(activity.intent)) {
                return awaitImageShare(activity, owner, activity.intent)
            }
            owner.pendingEntry.request(Intent(activity.intent).setComponent(activity.componentName))
            activity.setIntent(Intent(activity, activity.javaClass))
            showPOS(activity)
            return false
        }
    }
}
