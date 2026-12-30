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
class WooPosStorePagesAccessTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    private val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
    private val site: SelectedSite = mock { on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 }) }
    private val flags: FeatureFlagRepository = mock { on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true) }
    private val session = WooPosAccessSession(flags, site, fixture.rateLimiter(), mock(), fixture.lockSettings)

    @Test
    fun `given POS without PINs, when a store page opens, then it is allowed`() = runTest {
        // GIVEN
        fixture.pins = Result.success(emptyMap())

        // WHEN
        session.initialize()

        // THEN
        assertThat(session.canOpenStorePages()).isTrue()
    }

    @Test
    fun `given a locked POS, when a store page opens, then it is blocked`() = runTest {
        // WHEN
        session.initialize()

        // THEN
        assertThat(session.canOpenStorePages()).isFalse()
    }

    @Test
    fun `given an unlocked Admin, when a store page opens, then it is allowed`() = runTest {
        // GIVEN
        session.initialize()

        // WHEN
        session.unlock(ADMIN_PIN)

        // THEN
        assertThat(session.canOpenStorePages()).isTrue()
    }

    @Test
    fun `given an unlocked Cashier, when a store page opens, then it is blocked`() = runTest {
        // GIVEN
        session.initialize()

        // WHEN
        session.unlock(CASHIER_PIN)

        // THEN
        assertThat(session.canOpenStorePages()).isFalse()
    }

    @Test
    fun `given an unlocked Admin, when POS locks, then store pages are blocked`() = runTest {
        // GIVEN
        session.initialize()
        session.unlock(ADMIN_PIN)

        // WHEN
        session.lock()

        // THEN
        assertThat(session.canOpenStorePages()).isFalse()
    }

    @Test
    fun `given an unlocked Admin, when the selected store changes, then store pages are blocked`() = runTest {
        // GIVEN
        session.initialize()
        session.unlock(ADMIN_PIN)

        // WHEN
        whenever(site.getOrNull()).thenReturn(SiteModel().apply { id = 2 })

        // THEN
        assertThat(session.canOpenStorePages()).isFalse()
    }

    private companion object {
        const val ADMIN_PIN = "1234"
        const val CASHIER_PIN = "5678"
    }
}
