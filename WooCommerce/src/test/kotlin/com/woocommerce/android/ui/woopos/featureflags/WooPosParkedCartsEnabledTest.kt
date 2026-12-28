package com.woocommerce.android.ui.woopos.featureflags

import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource.SyncStrategy
import com.woocommerce.android.ui.woopos.localcatalog.WooPosIsLocalCatalogSupported
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class WooPosParkedCartsEnabledTest {
    private val featureFlagRepository: FeatureFlagRepository = mock()
    private val isLocalCatalogSupported: WooPosIsLocalCatalogSupported = mock()
    private val productsDataSource: WooPosProductsDataSource = mock()

    private val sut = WooPosParkedCartsEnabled(featureFlagRepository, isLocalCatalogSupported, productsDataSource)

    @Test
    fun `given flag off, when invoked, then returns false without checking the local catalog`() = runTest {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_PARKED_CARTS)).thenReturn(false)
        whenever(productsDataSource.getCurrentSyncStrategyOrNull()).thenReturn(SyncStrategy.LOCAL_CATALOG_FILE)

        // WHEN
        val result = sut()

        // THEN
        assertThat(result).isFalse()
        verify(isLocalCatalogSupported, never()).invoke()
    }

    @Test
    fun `given flag on and local catalog not supported, when invoked, then returns false`() = runTest {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_PARKED_CARTS)).thenReturn(true)
        whenever(productsDataSource.getCurrentSyncStrategyOrNull()).thenReturn(SyncStrategy.LOCAL_CATALOG_FILE)
        whenever(isLocalCatalogSupported()).thenReturn(false)

        // WHEN & THEN
        assertThat(sut()).isFalse()
    }

    @Test
    fun `given local catalog supported but session fell back to remote, when invoked, then returns false`() = runTest {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_PARKED_CARTS)).thenReturn(true)
        whenever(isLocalCatalogSupported()).thenReturn(true)
        whenever(productsDataSource.getCurrentSyncStrategyOrNull()).thenReturn(SyncStrategy.REMOTE)

        // WHEN & THEN
        assertThat(sut()).isFalse()
    }

    @Test
    fun `given products source not selected yet, when invoked, then returns false`() = runTest {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_PARKED_CARTS)).thenReturn(true)
        whenever(isLocalCatalogSupported()).thenReturn(true)
        whenever(productsDataSource.getCurrentSyncStrategyOrNull()).thenReturn(null)

        // WHEN & THEN
        assertThat(sut()).isFalse()
    }

    @Test
    fun `given flag on, local catalog supported and active, when invoked, then returns true`() = runTest {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_PARKED_CARTS)).thenReturn(true)
        whenever(isLocalCatalogSupported()).thenReturn(true)
        whenever(productsDataSource.getCurrentSyncStrategyOrNull()).thenReturn(SyncStrategy.LOCAL_CATALOG_FILE)

        // WHEN & THEN
        assertThat(sut()).isTrue()
    }
}
