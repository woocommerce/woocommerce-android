package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosRestorePOSTest {
    private val flags: FeatureFlagRepository = mock {
        on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true)
    }
    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 })
    }
    private val settings: WooPosLockSettings = mock()
    private val restore = WooPosRestorePOS(flags, selectedSite, settings)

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
}
