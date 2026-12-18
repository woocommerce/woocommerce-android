package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosShouldReopenPOSTest {
    @get:Rule
    val coroutines = WooPosCoroutineTestRule()

    private val flags: FeatureFlagRepository = mock {
        on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true)
    }
    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 })
    }
    private val fixture = WooPosLocalRateLimiterTestFixture(coroutines.testDispatchers)
    private val settings = fixture.lockSettings
    private val restore = WooPosShouldReopenPOS(flags, selectedSite, settings, fixture.rateLimiter())

    @Test
    fun `given Roles is on and no active POS is saved, when deciding instantly, then POS may not reopen`() {
        // GIVEN
        whenever(flags.areRemoteFlagsLoaded).thenReturn(true)
        whenever(selectedSite.getSelectedSiteId()).thenReturn(1)
        whenever(settings.mayReopenPOS(1)).thenReturn(false)

        // WHEN
        val mayReopen = restore.mayReopen()

        // THEN
        assertThat(mayReopen).isFalse()
    }

    @Test
    fun `given flags are loading and POS may be active, when deciding instantly, then POS may reopen`() {
        // GIVEN
        whenever(flags.areRemoteFlagsLoaded).thenReturn(false)
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        whenever(selectedSite.getSelectedSiteId()).thenReturn(1)
        whenever(settings.mayReopenPOS(1)).thenReturn(true)

        // WHEN
        val mayReopen = restore.mayReopen()

        // THEN
        assertThat(mayReopen).isTrue()
    }

    @Test
    fun `given Roles is known off, when deciding instantly, then POS may not reopen`() {
        // GIVEN
        whenever(flags.areRemoteFlagsLoaded).thenReturn(true)
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)

        // WHEN
        val mayReopen = restore.mayReopen()

        // THEN
        assertThat(mayReopen).isFalse()
        verifyNoInteractions(settings)
    }

    @Test
    fun `given Roles is known off, when checking whether to reopen POS, then skip the site and storage reads`() =
        runTest {
            // GIVEN
            whenever(flags.areRemoteFlagsLoaded).thenReturn(true)
            whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)

            // WHEN
            val reopen = restore()

            // THEN
            assertThat(reopen).isFalse()
            verify(flags, never()).awaitRemoteFlagsLoaded()
            verifyNoInteractions(selectedSite, settings)
            assertThat(fixture.pinReads).isZero()
        }

    @Test
    fun `given flags are loading and no site is selected, when checking whether to reopen POS, then do not wait`() =
        runTest {
            // GIVEN
            whenever(flags.areRemoteFlagsLoaded).thenReturn(false)
            whenever(selectedSite.getOrNull()).thenReturn(null)

            // WHEN
            val reopen = restore()

            // THEN
            assertThat(reopen).isFalse()
            verify(flags, never()).awaitRemoteFlagsLoaded()
        }

    @Test
    fun `given flags are loading for a selected site, when Roles resolves on, then honor the saved POS mode`() =
        runTest {
            // GIVEN
            val flagsLoaded = CompletableDeferred<Unit>()
            whenever(flags.awaitRemoteFlagsLoaded()).doSuspendableAnswer { flagsLoaded.await() }
            whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
            whenever(settings.shouldReopenPOS(1)).thenReturn(true)

            // WHEN
            val reopen = async { restore() }
            runCurrent()
            assertThat(reopen.isCompleted).isFalse()
            whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(true)
            flagsLoaded.complete(Unit)

            // THEN
            assertThat(reopen.await()).isTrue()
        }

    @Test
    fun `given the store changes during admission, when the old read finishes, then the current store is checked`() =
        runTest {
            // GIVEN
            val read = CompletableDeferred<Unit>()
            whenever(settings.shouldReopenPOS(1)).doSuspendableAnswer {
                read.await()
                false
            }
            whenever(settings.shouldReopenPOS(2)).thenReturn(true)
            val result = async { restore() }
            runCurrent()

            // WHEN
            whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
            read.complete(Unit)

            // THEN
            assertThat(result.await()).isTrue()
            verify(settings).shouldReopenPOS(2)
        }

    @Test
    fun `given logout during admission, when the old read finishes, then login remains available`() = runTest {
        // GIVEN
        val read = CompletableDeferred<Unit>()
        whenever(settings.shouldReopenPOS(1)).doSuspendableAnswer {
            read.await()
            true
        }
        val result = async { restore() }
        runCurrent()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        read.complete(Unit)

        // THEN
        assertThat(result.await()).isFalse()
    }

    @Test
    fun `given a reopen marker but no PINs, when checking whether to reopen POS, then allow ordinary entry`() = runTest {
        // GIVEN
        whenever(settings.shouldReopenPOS(1)).thenReturn(true)
        fixture.pins = Result.success(emptyMap())

        // WHEN
        val reopen = restore()

        // THEN
        assertThat(reopen).isFalse()
    }

    @Test
    fun `given a reopen marker and unreadable PINs, when checking whether to reopen POS, then keep containment`() =
        runTest {
            // GIVEN
            whenever(settings.shouldReopenPOS(1)).thenReturn(true)
            fixture.pins = Result.failure(IllegalStateException())

            // WHEN
            val reopen = restore()

            // THEN
            assertThat(reopen).isTrue()
        }
}
