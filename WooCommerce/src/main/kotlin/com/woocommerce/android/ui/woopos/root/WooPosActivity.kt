package com.woocommerce.android.ui.woopos.root

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.woocommerce.android.WooCommerce
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.LoginActivity
import com.woocommerce.android.ui.login.MagicLinkInterceptActivity
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderOnboardingActivity
import com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.webAuthenticationGuard
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.modifier.gesturesOrButtonsNavigationPadding
import com.woocommerce.android.ui.woopos.home.items.coupons.creation.WooPosCouponCreationFacade
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenViewModel
import com.woocommerce.android.ui.woopos.roles.lock.WooPosRestorePOS
import com.woocommerce.android.ui.woopos.support.WooPosGetSupportFacade
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEntryPointKeeper
import com.woocommerce.android.ui.woopos.util.ext.lockWooPosOrientation
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.parcelable
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import javax.inject.Inject

@AndroidEntryPoint
class WooPosActivity : AppCompatActivity() {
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

    @Inject lateinit var restorePOS: WooPosRestorePOS

    @Inject lateinit var productsDataSource: WooPosProductsDataSource

    @Inject lateinit var accessSessionProvider: Lazy<WooPosAccessSession>
    private val accessSession get() = accessSessionProvider.get()
    private var saleSiteId: Int? = null
    private var paymentActivityVisible = false
    private var observingVisibility = false
    private var coveredPresentation: ComponentName? = null
    private val paymentVisibility = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.hasExtra(WooCommerce.POS_RESTORE_PRESENTATION)) {
                confirmPresentationReturn(intent)
                return
            }
            paymentActivityVisible = intent.getBooleanExtra(WooCommerce.POS_PAYMENT_VISIBLE, false) &&
                hasVisiblePaymentActivity()
            if (paymentActivityVisible) {
                lockViewModel.onForeground()
                showLockAboveActivities()
            } else if (visibleActivities.isEmpty()) lockViewModel.onBackground()
        }
    }

    private val lockViewModel: WooPosLockScreenViewModel by viewModels()
    private val visibleActivities = mutableSetOf<Activity>()
    private val appVisibility = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity.taskId == taskId) {
                protectWindow(activity, accessSession.isEnabled)
                if (activity is WooPosCardReaderOnboardingActivity) retainPresentation(activity)
            }
            if (visibleActivities.isEmpty()) lockViewModel.onForeground()
            visibleActivities.add(activity)
            showLockAboveActivities()
            if (activity === this@WooPosActivity) restoreCoveredPresentation()
            if (activity !== this@WooPosActivity) {
                activity.window.callback?.let { original ->
                    activity.window.callback = InteractionCallback(original, lockViewModel::onUserInteraction)
                }
            }
        }
        override fun onActivityStopped(activity: Activity) {
            restoreWindowCallback(activity)
            visibleActivities.remove(activity)
            val background = visibleActivities.isEmpty() && !hasVisiblePaymentActivity()
            if (background && !activity.isChangingConfigurations) {
                lockViewModel.onBackground()
            }
        }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) {
            restoreWindowCallback(activity)
            visibleActivities.remove(activity)
        }
    }

    private fun hasVisiblePaymentActivity(): Boolean {
        val manager = getSystemService(ActivityManager::class.java)
        val paymentProcess = "$packageName:${WooCommerce.TAP_TO_PAY_STRIPE_PROCESS_NAME_SUFFIX}"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
            return manager.runningAppProcesses?.any {
                it.processName == paymentProcess &&
                    it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
            } == true
        }
        return manager.appTasks.any {
            it.taskInfo?.let { info ->
                val top = info.topActivity
                info.taskId == taskId && info.isVisible && top?.packageName == packageName &&
                    packageManager.getActivityInfo(top, 0).processName == paymentProcess
            } == true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedSale = savedSaleState(savedInstanceState)
        coveredPresentation = savedSale?.let {
            BundleCompat.getParcelable(it, COVERED_PRESENTATION, ComponentName::class.java)
        }?.takeIf { initializedProcess }
        super.onCreate(savedSale)
        protectWindow(this, true)
        saleSiteId = selectedSite.getOrNull()?.id
        onBackPressedDispatcher.addCallback(this) { }
        lifecycle.addObserver(wooPosCouponCreationFacade)
        lifecycleScope.launch {
            initializePOS(savedInstanceState, savedSale)
        }
    }

    private fun savedSaleState(savedInstanceState: Bundle?): Bundle? {
        val discardSavedSale = intent.getBooleanExtra(DISCARD_SAVED_SALE, false)
        intent.removeExtra(DISCARD_SAVED_SALE)
        return savedInstanceState?.takeIf {
            !discardSavedSale && it.getInt(SALE_SITE_ID) == SelectedSite.getSelectedSiteId(this) &&
                SelectedSite.hasSelectedSiteId(this)
        }
    }

    private suspend fun initializePOS(savedInstanceState: Bundle?, savedSale: Bundle?) {
        featureFlags.awaitRemoteFlagsLoaded()
        current = WeakReference(this)
        protectWindow(this, accessSession.isEnabled)
        val rolesEnabled = featureFlags.isEnabled(FeatureFlag.WOO_POS_ROLES)
        if (rolesEnabled && !isTaskRoot && savedSale == null) {
            startActivity(createIntent(this@WooPosActivity, true))
            finish()
            return
        }
        val staleSavedSite = savedInstanceState?.containsKey(SALE_SITE_ID) == true &&
            savedInstanceState.getInt(SALE_SITE_ID) != saleSiteId
        if (staleSavedSite || (savedSale?.getBoolean(EXIT_IN_PROGRESS) == true && !restorePOS())) {
            finishRestoredExit()
            return
        }
        val legacyRestore = !rolesEnabled && !initializedProcess
        val invalidSale = savedSale?.getInt(SALE_SITE_ID) != saleSiteId || legacyRestore
        if (savedSale != null && invalidSale) {
            intent.putExtra(DISCARD_SAVED_SALE, true)
            recreate()
            return
        }
        initializedProcess = true
        val prepareSavedSale = savedSale != null && productsDataSource.getCurrentSyncStrategyOrNull() == null
        observeVisibility()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        lockWooPosOrientation()

        lifecycle.addObserver(wooPosGetSupportFacade)
        lifecycle.addObserver(wooPosPeriodicSyncFacade)

        observeSelectedSite()

        setContent {
            WooPosTheme {
                WooPosRootScreen(
                    modifier = Modifier.gesturesOrButtonsNavigationPadding(),
                    lockViewModel = lockViewModel,
                    prepareSavedSale = prepareSavedSale,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        saleSiteId?.let { outState.putInt(SALE_SITE_ID, it) }
        outState.putBoolean(EXIT_IN_PROGRESS, observingVisibility && lockViewModel.isExitInProgress)
        outState.putParcelable(COVERED_PRESENTATION, coveredPresentation)
        super.onSaveInstanceState(outState)
    }

    private fun observeSelectedSite() {
        lifecycleScope.launch {
            selectedSite.observe().distinctUntilChangedBy { it?.id }.collect { site ->
                if (site?.id != saleSiteId) finish()
            }
        }
    }

    private fun observeVisibility() {
        application.registerActivityLifecycleCallbacks(appVisibility)
        observingVisibility = true
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            visibleActivities.add(this)
            lockViewModel.onForeground()
        }
        ContextCompat.registerReceiver(
            this,
            paymentVisibility,
            IntentFilter(WooCommerce.POS_PAYMENT_VISIBILITY_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleScope.launch {
            accessSession.state.distinctUntilChangedBy {
                it.isLocked to (it != WooPosAccessSessionState.Unprotected)
            }.collect {
                protectWindow(this@WooPosActivity, accessSession.isEnabled)
                visibleActivities.filter { it.taskId == taskId }.forEach { activity ->
                    protectWindow(activity, accessSession.isEnabled)
                }
                showLockAboveActivities()
                restoreCoveredPresentation()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(LAUNCHER_ENTRY, false)) {
            intent.removeExtra(LAUNCHER_ENTRY)
            lifecycleScope.launch {
                featureFlags.awaitRemoteFlagsLoaded()
                lockViewModel.onLauncherEntry()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (observingVisibility && paymentActivityVisible && !hasVisiblePaymentActivity()) {
            paymentActivityVisible = false
            lockViewModel.onBackground()
            lockViewModel.onForeground()
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        if (observingVisibility) restoreCoveredPresentation()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (observingVisibility) lockViewModel.onUserInteraction()
    }

    override fun onPause() {
        super.onPause()
        endPosSessionIfFinishing()
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        endPosSessionIfFinishing()
        if (observingVisibility) {
            visibleActivities.forEach(::restoreWindowCallback)
            application.unregisterActivityLifecycleCallbacks(appVisibility)
            unregisterReceiver(paymentVisibility)
        }
        if (isFinishing) protectMainTaskRecents(this, false)
        super.onDestroy()
    }

    private fun endPosSessionIfFinishing() {
        if (isFinishing) analyticsEntryPointKeeper.onPosSessionEnded()
    }

    private fun finishRestoredExit() {
        if (isTaskRoot) {
            startActivity(packageManager.getLaunchIntentForPackage(packageName))
        }
        finish()
    }

    private fun protectWindow(activity: Activity, protected: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.setRecentsScreenshotEnabled(!protected)
        } else if (protected) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else if (activity === this) {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (activity === this) protectMainTaskRecents(this, protected)
    }

    private fun preservePresentation(): Boolean {
        val top = getSystemService(ActivityManager::class.java).appTasks
            .firstOrNull { task ->
                val info = task.taskInfo ?: return@firstOrNull false

                @Suppress("DEPRECATION")
                val id = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId else info.id
                id == taskId
            }
            ?.taskInfo?.topActivity
        val reader = retainedPresentation?.get()?.takeIf {
            it.taskId == taskId && it is WooPosCardReaderOnboardingActivity && !it.isFinishing && !it.isDestroyed
        }
        val preserve = top != null && top.className != javaClass.name &&
            (reader?.componentName == top || accessSession.isPaymentPending || hasVisiblePaymentActivity())
        if (preserve) coveredPresentation = top
        return preserve
    }

    private fun showLockAboveActivities() {
        if (!accessSession.state.value.isLocked) return
        val paymentVisible = hasVisiblePaymentActivity()
        val presentations = visibleActivities.filter { it !== this && it.taskId == taskId }
        if (presentations.isEmpty() && !paymentVisible) return
        val presentationFlag = if (preservePresentation()) {
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        } else {
            Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(
            Intent(this, WooPosActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or presentationFlag)
        )
    }

    private fun restoreCoveredPresentation() {
        val scope = accessSession.approvalScope() ?: return
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        val target = coveredPresentation ?: return
        val reply = object : ResultReceiver(Handler(Looper.getMainLooper())) {
            override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                val currentSession = current?.get() === this@WooPosActivity &&
                    scope == accessSession.approvalScope() && accessSession.allows(WooPosCapability.PROCESS_SALES)
                val currentPresentation = coveredPresentation == target
                if (!currentSession || !currentPresentation ||
                    !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                ) {
                    return
                }
                coveredPresentation = null
                startActivity(
                    Intent().setComponent(target)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        }
        sendBroadcast(
            Intent(WooCommerce.POS_PAYMENT_VISIBILITY_ACTION).setPackage(packageName)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(WooCommerce.POS_RESTORE_PRESENTATION, target)
                .putExtra(WooCommerce.POS_PRESENTATION_TASK, taskId)
                .putExtra(WooCommerce.POS_PRESENTATION_REPLY, reply)
        )
    }

    internal fun finishAuthorizedExit(returnToMain: Boolean) {
        val retireTask = accessSession.isEnabled && !accessSession.isPaymentPending
        if (returnToMain && (retireTask || isTaskRoot)) {
            packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
        }
        if (retireTask) finishAndRemoveTask() else finish()
    }

    private suspend fun releaseForExternalEntry(): Boolean {
        val owner = lockViewModel
        return owner.releaseForExternalEntry {
            current?.get()?.takeIf { it.lockViewModel === owner }?.let { activity ->
                current = null
                activity.finishAuthorizedExit(returnToMain = false)
            }
        }
    }

    private fun restoreWindowCallback(activity: Activity) {
        (activity.window.callback as? InteractionCallback)?.let { activity.window.callback = it.original }
    }

    private class InteractionCallback(
        val original: Window.Callback,
        private val onInteraction: () -> Unit,
    ) : Window.Callback by original {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            onInteraction()
            return original.dispatchTouchEvent(event)
        }
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            onInteraction()
            return original.dispatchKeyEvent(event)
        }
    }

    companion object {
        private var current: WeakReference<WooPosActivity>? = null
        private var retainedPresentation: WeakReference<Activity>? = null

        internal fun retainPresentation(activity: Activity) {
            retainedPresentation = WeakReference(activity)
        }

        internal fun confirmPresentationReturn(intent: Intent) {
            val target = intent.parcelable<ComponentName>(WooCommerce.POS_RESTORE_PRESENTATION) ?: return
            val reply = intent.parcelable<ResultReceiver>(WooCommerce.POS_PRESENTATION_REPLY) ?: return
            val activity = retainedPresentation?.get()?.takeIf {
                it.componentName == target && it.taskId == intent.getIntExtra(WooCommerce.POS_PRESENTATION_TASK, -1) &&
                    !it.isFinishing && !it.isDestroyed
            } ?: return
            reply.send(0, null)
        }

        private fun activeSaleOwner(): WooPosActivity? = current?.get()?.takeIf {
            !it.isFinishing && it.saleSiteId != null && it.saleSiteId == it.selectedSite.getOrNull()?.id
        }

        internal fun webAuthenticationGuard(activity: Activity): () -> Boolean {
            val owner = activeSaleOwner()?.takeIf { it.taskId == activity.taskId } ?: return { false }
            val session = owner.accessSession
            val permission = session.webAuthenticationGuard()
            return { activeSaleOwner()?.accessSession === session && permission() }
        }

        internal fun sessionStateFor(activity: Activity): StateFlow<WooPosAccessSessionState>? =
            activeSaleOwner()
                ?.takeIf { it.taskId == activity.taskId }
                ?.accessSession?.state

        internal fun protectMainTaskRecents(context: Context, hide: Boolean) {
            context.getSystemService(ActivityManager::class.java).appTasks.forEach { task ->
                if (task.taskInfo?.baseActivity?.className == MainActivity::class.java.name) {
                    task.setExcludeFromRecents(hide)
                }
            }
        }

        fun showPOS(activity: Activity) {
            val owner = activeSaleOwner()
            val task = activity.getSystemService(ActivityManager::class.java).appTasks.firstOrNull {
                val info = it.taskInfo ?: return@firstOrNull false

                @Suppress("DEPRECATION")
                val id = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId else info.id
                id == owner?.taskId
            }
            if (task != null) task.moveToFront() else activity.startActivity(createIntent(activity, true))
        }

        fun createIntent(context: Context, separateTask: Boolean): Intent =
            Intent(context, WooPosActivity::class.java).apply {
                if (separateTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }

        fun markLauncherEntry(intent: Intent): Intent = intent.putExtra(LAUNCHER_ENTRY, true).addFlags(
            if (activeSaleOwner()?.preservePresentation() == true) {
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            } else {
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        )

        fun containMainTask(activity: Activity) {
            val decidingEntry = when (activity) {
                is MainActivity -> activity.resolvingPOSLaunch
                is LoginActivity -> activity.resolvingPOSEntry
                is MagicLinkInterceptActivity -> activity.resolvingPOSEntry
                else -> false
            }
            if (decidingEntry || activity.isFinishing) return
            val owner = activeSaleOwner() ?: return
            if (owner.accessSession.isEnabled && activity.taskId != owner.taskId) {
                coverUntilStopped(activity)
                showPOS(activity)
            }
        }

        fun containRestoredActivity(activity: Activity, savedInstanceState: Bundle?, restorePOS: WooPosRestorePOS) {
            if (savedInstanceState == null) return
            when (activity) {
                is WooPosActivity, is MainActivity, is LoginActivity, is MagicLinkInterceptActivity -> return
            }
            if (activeSaleOwner() != null || !SelectedSite.hasSelectedSiteId(activity)) {
                return
            }
            val lifecycleOwner = activity as? androidx.lifecycle.LifecycleOwner ?: return
            val removeCover = coverUntilStopped(activity)
            lifecycleOwner.lifecycleScope.launch {
                if (restorePOS()) {
                    activity.startActivity(createIntent(activity, true))
                    activity.finish()
                } else {
                    removeCover()
                }
            }
        }

        private fun coverUntilStopped(activity: Activity): () -> Unit {
            val lifecycleOwner = activity as? LifecycleOwner ?: return {}
            val decor = activity.window.decorView as? ViewGroup ?: return {}
            val cover = View(activity).apply {
                setBackgroundColor(Color.BLACK)
                isClickable = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }
            decor.addView(cover, ViewGroup.LayoutParams(-1, -1))
            val accessibility = decor.importantForAccessibility
            decor.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val observer = object : DefaultLifecycleObserver {
                fun remove() {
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

        suspend fun canNavigateOutsidePOS(restorePOS: WooPosRestorePOS): Boolean {
            val owner = activeSaleOwner() ?: return !restorePOS()
            val allowed = owner.releaseForExternalEntry()
            return when {
                allowed -> true
                owner.isFinishing || owner.saleSiteId != owner.selectedSite.getOrNull()?.id -> !restorePOS()
                else -> false
            }
        }

        private var initializedProcess = false
        private const val SALE_SITE_ID = "pos_sale_site_id"
        private const val DISCARD_SAVED_SALE = "discard_pos_saved_sale"
        private const val EXIT_IN_PROGRESS = "pos_exit_in_progress"
        private const val LAUNCHER_ENTRY = "pos_launcher_entry"
        private const val COVERED_PRESENTATION = "pos_covered_presentation"
    }
}
