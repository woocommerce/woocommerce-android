package com.woocommerce.android.ui.woopos.home.items.coupons.creation

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.ui.woopos.common.data.WooPosGetCouponById
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import dagger.Lazy
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import java.lang.ref.WeakReference
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * A facade that integrates Coupons Creation flow into the POS.
 * This class manages the lifecycle of an `ActivityResultLauncher` and provides a suspending function
 * to launch the coupon creation activity and retrieve the resulting coupon ID or null if the flow was cancelled.
 *
 * Note: This class currently doesn't handle orientation changes and process death - considering POS is locked in
 * landscape and not receiving result of the newly created coupon isn't critical.
 */
@ActivityRetainedScoped
class WooPosCouponCreationFacade @Inject constructor(
    private val getCouponById: WooPosGetCouponById,
    private val sessionProvider: Lazy<WooPosAccessSession>,
    private val analyticsTracker: WooPosAnalyticsTracker,
) : DefaultLifecycleObserver {
    private var activityWR: WeakReference<AppCompatActivity>? = null

    private var couponCreationLauncher: ActivityResultLauncher<Intent>? = null
    private var cancellableContinuation: CancellableContinuation<Long?>? = null

    override fun onCreate(owner: LifecycleOwner) {
        activityWR = WeakReference(owner as AppCompatActivity)
        couponCreationLauncher = owner.registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            val couponId = extractCouponIdFromResult(result)
            cancellableContinuation?.resume(couponId)
            cancellableContinuation = null
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        cancellableContinuation?.resume(null)
        cancellableContinuation = null
        couponCreationLauncher?.unregister()
        couponCreationLauncher = null
        activityWR = null
    }

    @MainThread
    internal suspend fun createCoupon(): CreatedCoupon? {
        val session = sessionProvider.get()
        val scope = session.approvalScope()
        val canApply = { session.allows(WooPosCapability.APPLY_COUPONS, scope) }
        analyticsTracker.track(WooPosAnalyticsEvent.Event.CouponsCreateTapped)
        val activity = activityWR?.get()
        if (activity == null || !canApply()) return null

        val couponId = suspendCancellableCoroutine<Long?> { continuation ->
            cancellableContinuation = continuation
            launchCouponCreationActivity(activity)
        } ?: return null
        if (!canApply()) return null
        return getCouponById(couponId)?.let { CreatedCoupon(it, canApply) }
    }

    internal data class CreatedCoupon(val coupon: Coupon, val canApply: () -> Boolean)

    private fun launchCouponCreationActivity(
        activity: AppCompatActivity,
    ) {
        val intent = WooPosCouponCreationActivity.buildIntentForCouponCreation(activity).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        val options = ActivityOptionsCompat.makeCustomAnimation(
            activity,
            android.R.anim.fade_in,
            android.R.anim.fade_out
        )

        couponCreationLauncher!!.launch(intent, options)
    }

    private fun extractCouponIdFromResult(result: androidx.activity.result.ActivityResult): Long? {
        return if (result.resultCode == AppCompatActivity.RESULT_OK && result.data != null) {
            val id = result.data?.getLongExtra(
                WooPosCouponCreationActivity.WOO_POS_COUPON_CREATION_NEW_COUPON_ID,
                -1L
            )
            if (id != -1L) id else null
        } else {
            null
        }
    }
}
