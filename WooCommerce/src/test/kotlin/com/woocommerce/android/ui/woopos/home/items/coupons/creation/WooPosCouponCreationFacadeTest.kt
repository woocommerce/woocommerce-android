package com.woocommerce.android.ui.woopos.home.items.coupons.creation

import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.appcompat.app.AppCompatActivity
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import dagger.Lazy
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class WooPosCouponCreationFacadeTest {
    @Test
    fun `given the operator changes while tracking creation, when creation continues, then the editor stays closed`() =
        runTest {
            // GIVEN
            val activity = mock<AppCompatActivity>()
            val launcher = mock<ActivityResultLauncher<Intent>>()
            whenever(activity.registerForActivityResult(any<ActivityResultContract<Intent, ActivityResult>>(), any()))
                .thenReturn(launcher)
            val session = mock<WooPosAccessSession>()
            val scope = WooPosAccessSession.ApprovalScope(siteId = 1, generation = 1)
            var current = true
            whenever(session.approvalScope()).thenAnswer { scope.takeIf { current } }
            whenever(session.allows(WooPosCapability.APPLY_COUPONS, scope)).thenAnswer { current }
            val analytics = mock<WooPosAnalyticsTracker>()
            whenever(analytics.track(WooPosAnalyticsEvent.Event.CouponsCreateTapped)).doSuspendableAnswer {
                current = false
            }
            val sut = WooPosCouponCreationFacade(mock(), Lazy { session }, analytics)
            sut.onCreate(activity)

            // WHEN
            val result = sut.createCoupon()

            // THEN
            assertThat(result).isNull()
            verify(analytics).track(WooPosAnalyticsEvent.Event.CouponsCreateTapped)
            verify(session).allows(WooPosCapability.APPLY_COUPONS, scope)
            verifyNoInteractions(launcher)
        }
}
