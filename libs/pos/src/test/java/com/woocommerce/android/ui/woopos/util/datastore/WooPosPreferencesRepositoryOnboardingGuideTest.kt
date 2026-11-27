package com.woocommerce.android.ui.woopos.util.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import java.io.File

class WooPosPreferencesRepositoryOnboardingGuideTest {
    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private val site = SiteModel().apply { id = 1 }
    private val otherSite = SiteModel().apply { id = 2 }
    private val selectedSite: SelectedSite = mock()

    @Test
    fun `given nothing saved, when read, then the guide is not completed`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(site)
        val sut = WooPosPreferencesRepository(selectedSite, createDataStore(backgroundScope))

        // THEN
        assertThat(sut.hasCompletedOnboardingGuide()).isFalse()
    }

    @Test
    fun `given the guide was completed, when the datastore is reopened, then it is still completed`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(site)
        val file = temporaryFolder.newFolder().resolve("pos.preferences_pb")
        val firstSessionJob = Job()
        WooPosPreferencesRepository(selectedSite, createDataStore(CoroutineScope(firstSessionJob), file))
            .markOnboardingGuideCompleted()
        firstSessionJob.cancelAndJoin()

        // WHEN
        val sut = WooPosPreferencesRepository(selectedSite, createDataStore(backgroundScope, file))

        // THEN
        assertThat(sut.hasCompletedOnboardingGuide()).isTrue()
    }

    @Test
    fun `given the guide was completed for one store, when switching stores, then other store is not completed`() =
        runTest {
            // GIVEN
            whenever(selectedSite.getOrNull()).thenReturn(site)
            val sut = WooPosPreferencesRepository(selectedSite, createDataStore(backgroundScope))
            sut.markOnboardingGuideCompleted()

            // WHEN
            whenever(selectedSite.getOrNull()).thenReturn(otherSite)

            // THEN
            assertThat(sut.hasCompletedOnboardingGuide()).isFalse()
            whenever(selectedSite.getOrNull()).thenReturn(site)
            assertThat(sut.hasCompletedOnboardingGuide()).isTrue()
        }

    @Test
    fun `given no selected store, when marking completed, then nothing is stored`() = runTest {
        // GIVEN
        val sut = WooPosPreferencesRepository(selectedSite, createDataStore(backgroundScope))

        // WHEN
        sut.markOnboardingGuideCompleted()

        // THEN
        assertThat(sut.hasCompletedOnboardingGuide()).isFalse()
        whenever(selectedSite.getOrNull()).thenReturn(site)
        assertThat(sut.hasCompletedOnboardingGuide()).isFalse()
    }

    private fun createDataStore(
        scope: CoroutineScope,
        file: File = temporaryFolder.newFolder().resolve("pos.preferences_pb"),
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
}
