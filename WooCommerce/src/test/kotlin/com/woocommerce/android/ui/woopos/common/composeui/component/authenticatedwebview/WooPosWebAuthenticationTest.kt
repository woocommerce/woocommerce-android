package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import com.woocommerce.android.tools.SelectedSite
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
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosWebAuthenticationTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    private val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
    private val limiter = fixture.rateLimiter()
    private val site: SelectedSite = mock { on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 }) }
    private val flags: FeatureFlagRepository = mock { on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true) }
    private val session = WooPosAccessSession(flags, site, limiter, mock(), fixture.lockSettings)

    @Test
    fun `given a locked session, when a later Admin unlocks, then the old request stays refused`() = runTest {
        // GIVEN
        session.initialize()
        val canAuthenticate = session.webAuthenticationGuard()

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.webAuthenticationGuard()()).isTrue()
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given unprotected POS, when protection becomes active, then a delayed request loses its app credentials`() =
        runTest {
            // GIVEN
            val configuredPINs = fixture.pins
            fixture.pins = Result.success(emptyMap())
            session.initialize()
            val canAuthenticate = session.webAuthenticationGuard()
            assertThat(canAuthenticate()).isTrue()

            // WHEN
            fixture.pins = configuredPINs
            session.initialize()

            // THEN
            assertThat(session.isEnabled).isTrue()
            assertThat(canAuthenticate()).isFalse()
        }

    @Test
    fun `given a real unlocked session, when POS locks and unlocks, then its pending web request stays expired`() = runTest {
        // GIVEN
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
        session.initialize()
        session.unlock("1234")
        val canAuthenticate = session.webAuthenticationGuard()

        // WHEN
        whenever(site.getOrNull()).thenReturn(SiteModel().apply { id = 2 })

        // THEN
        assertThat(canAuthenticate()).isFalse()
    }

    @Test
    fun `given a Cashier web page, when POS relocks and unlocks as Cashier, then app sign in is refused and the scope changes`() =
        runTest {
            // GIVEN
            session.initialize()
            session.unlock("5678")
            val previous = session.webScope()

            // WHEN
            val canAuthenticate = session.webAuthenticationGuard()()
            session.lock()
            session.unlock("5678")

            // THEN
            assertThat(canAuthenticate).isFalse()
            assertThat(previous).isInstanceOf(WooPosWebScope.Protected::class.java)
            assertThat(session.webScope()).isInstanceOf(WooPosWebScope.Protected::class.java).isNotEqualTo(previous)
        }
}
