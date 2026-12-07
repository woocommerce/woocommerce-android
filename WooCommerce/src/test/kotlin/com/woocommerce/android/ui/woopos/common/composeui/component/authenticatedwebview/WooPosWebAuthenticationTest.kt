package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiterTestFixture
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosWebAuthenticationTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    private val session: WooPosAccessSession = mock {
        on { allows(any(), anyOrNull()) }.thenCallRealMethod()
    }

    @Test
    fun `given an unlocked Admin, when web authentication starts, then app sign in can be reused`() {
        // GIVEN
        whenever(session.isEnabled).thenReturn(true)
        whenever(session.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
        whenever(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).thenReturn(true)

        // WHEN
        val canAuthenticate = session.webAuthenticationGuard()

        // THEN
        assertThat(canAuthenticate()).isTrue()
    }

    @Test
    fun `given a Cashier without store settings access, when a web page opens, then app sign in is refused`() {
        // GIVEN
        whenever(session.isEnabled).thenReturn(true)
        whenever(session.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
        whenever(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).thenReturn(false)

        // THEN
        assertThat(session.webAuthenticationGuard()()).isFalse()
    }

    @Test
    fun `given an old Admin request, when a new operator unlocks, then the old request cannot inherit authority`() {
        // GIVEN
        whenever(session.isEnabled).thenReturn(true)
        whenever(session.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
        whenever(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).thenReturn(true)
        val canAuthenticate = session.webAuthenticationGuard()

        // WHEN
        whenever(session.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 2))

        // THEN
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given a locked or retired session, when a later Admin unlocks, then the old request stays refused`() {
        // GIVEN
        whenever(session.isEnabled).thenReturn(true)
        val canAuthenticate = session.webAuthenticationGuard()

        // WHEN
        whenever(session.approvalScope()).thenReturn(WooPosAccessSession.ApprovalScope(1, 2))
        whenever(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).thenReturn(true)

        // THEN
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given unprotected POS, when protection becomes active, then a delayed request loses its app credentials`() {
        // GIVEN
        whenever(session.isEnabled).thenReturn(false)
        whenever(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).thenReturn(true)
        val canAuthenticate = session.webAuthenticationGuard()
        assertThat(canAuthenticate()).isTrue()

        // WHEN
        whenever(session.isEnabled).thenReturn(true)

        // THEN
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given a real unlocked session, when POS locks and unlocks, then its pending web request stays expired`() = runTest {
        // GIVEN
        val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
        val session = session(fixture, mock { on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 }) })
        session.initialize()
        session.unlock("1234")
        val canAuthenticate = session.webAuthenticationGuard()
        assertThat(canAuthenticate()).isTrue()

        // WHEN
        session.lock()
        assertThat(canAuthenticate()).isFalse()
        session.unlock("1234")

        // THEN
        assertThat(session.webAuthenticationGuard()()).isTrue()
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given an authenticated web request, when logout occurs without a UI update, then authority is revoked`() = runTest {
        // GIVEN
        val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
        val limiter = fixture.rateLimiter()
        val site: SelectedSite = mock { on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 }) }
        val flags: FeatureFlagRepository = mock { on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true) }
        val session = WooPosAccessSession(
            flags,
            site,
            limiter,
            fixture.recovery,
            fixture.lockSettings,
        )
        session.initialize()
        session.unlock("1234")
        val canAuthenticate = session.webAuthenticationGuard()
        val visibleState = session.state.value

        // WHEN
        limiter.onLogout()

        // THEN
        assertThat(session.state.value).isEqualTo(visibleState)
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given an authenticated web request, when the selected store changes, then authority is revoked`() = runTest {
        // GIVEN
        val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
        val site: SelectedSite = mock { on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 }) }
        val session = session(fixture, site)
        session.initialize()
        session.unlock("1234")
        val canAuthenticate = session.webAuthenticationGuard()

        // WHEN
        whenever(site.getOrNull()).thenReturn(SiteModel().apply { id = 2 })

        // THEN
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given a Cashier web page, when POS locks and unlocks as Cashier, then the page scope changes`() = runTest {
        // GIVEN
        val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
        val session = session(fixture, mock { on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 }) })
        session.initialize()
        session.unlock("5678")
        val previous = session.webScope()

        // WHEN
        session.lock()
        session.unlock("5678")

        // THEN
        assertThat(previous).isInstanceOf(WooPosWebScope.Protected::class.java)
        assertThat(session.webScope()).isInstanceOf(WooPosWebScope.Protected::class.java).isNotEqualTo(previous)
    }

    private fun session(fixture: WooPosLocalRateLimiterTestFixture, site: SelectedSite): WooPosAccessSession {
        val flags: FeatureFlagRepository = mock { on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true) }
        return WooPosAccessSession(
            flags,
            site,
            fixture.rateLimiter(),
            fixture.recovery,
            fixture.lockSettings,
        )
    }
}
