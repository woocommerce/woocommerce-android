package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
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
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosShouldReopenPOSTest {
    @get:Rule
    val coroutines = WooPosCoroutineTestRule()

    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 })
    }
    private val fixture = WooPosLocalRateLimiterTestFixture(coroutines.testDispatchers)
    private val settings = fixture.lockSettings
    private val restore = WooPosShouldReopenPOS(selectedSite, settings, fixture.rateLimiter())

    @Test
    fun `given no active POS is saved, when deciding instantly, then POS may not reopen`() {
        // GIVEN
        whenever(selectedSite.getSelectedSiteId()).thenReturn(1)
        whenever(settings.mayReopenPOS(1)).thenReturn(false)

        // WHEN
        val mayReopen = restore.mayReopen()

        // THEN
        assertThat(mayReopen).isFalse()
    }

    @Test
    fun `given POS may be active, when deciding instantly, then PIN admission must run regardless of flags`() {
        // GIVEN
        whenever(selectedSite.getSelectedSiteId()).thenReturn(1)
        whenever(settings.mayReopenPOS(1)).thenReturn(true)

        // WHEN
        val mayReopen = restore.mayReopen()

        // THEN
        assertThat(mayReopen).isTrue()
    }

    @Test
    fun `given no selected site, when checking whether to reopen POS, then login remains available`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(null)

        // WHEN
        val reopen = restore()

        // THEN
        assertThat(reopen).isFalse()
        verifyNoInteractions(settings)
    }

    @Test
    fun `given a reopen marker and PINs, when checking whether to reopen POS, then containment is kept`() = runTest {
        // GIVEN
        whenever(settings.shouldReopenPOS(1)).thenReturn(true)

        // WHEN
        val reopen = restore()

        // THEN
        assertThat(reopen).isTrue()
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
