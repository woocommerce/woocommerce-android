package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsStore
import org.wordpress.android.fluxc.store.AccountStore

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosClearLocalPINDataOnStartupTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()
    private val account: AccountStore = mock()
    private val site: SelectedSite = mock()
    private val credentials: ApplicationPasswordsStore = mock()
    private val clear: WooPosClearLocalPINData = mock()

    @Test
    fun `given logged-out startup, when starting, then cleanup runs in the background without invalidating sessions`() = runTest {
        // WHEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        verifyNoInteractions(clear)
        runCurrent()

        // THEN
        verify(clear).invoke(any(), eq(false))
    }

    @Test
    fun `given queued cleanup, when login wins, then authenticated data is preserved`() = runTest {
        // GIVEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()

        // WHEN
        whenever(account.hasAccessToken()).thenReturn(true)
        runCurrent()

        // THEN
        verifyNoInteractions(clear)
    }

    @Test
    fun `given a pending clear, when login completes, then its storage commit is no longer allowed`() = runTest {
        // GIVEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        runCurrent()
        val commit = argumentCaptor<() -> Boolean>()
        verify(clear).invoke(commit.capture(), eq(false))
        assertThat(commit.firstValue()).isTrue()

        // WHEN
        whenever(account.hasAccessToken()).thenReturn(true)

        // THEN
        assertThat(commit.firstValue()).isFalse()
    }

    @Test
    fun `given WPCom authentication, when starting, then PIN data is preserved`() = runTest {
        // GIVEN
        whenever(account.hasAccessToken()).thenReturn(true)

        // WHEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        runCurrent()

        // THEN
        verifyNoInteractions(clear, site, credentials)
    }

    @Test
    fun `given application password authentication, when starting, then PIN data is preserved`() = runTest {
        // GIVEN
        val selected = SiteModel().apply { origin = SiteModel.ORIGIN_WPAPI }
        whenever(site.getOrNull()).thenReturn(selected)
        whenever(credentials.hasCredentials(selected)).thenReturn(true)

        // WHEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        runCurrent()

        // THEN
        verifyNoInteractions(clear)
    }

    @Test
    fun `given saved site credentials during password regeneration, when starting, then PIN data is preserved`() = runTest {
        // GIVEN
        whenever(site.getOrNull()).thenReturn(
            SiteModel().apply {
                origin = SiteModel.ORIGIN_WPAPI
                username = "test-user"
                password = "test-password"
            }
        )

        // WHEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        runCurrent()

        // THEN
        verifyNoInteractions(clear, credentials)
    }

    @Test
    fun `given a selected site without credentials, when starting, then stale PIN data is cleared`() = runTest {
        // GIVEN
        whenever(site.getOrNull()).thenReturn(SiteModel().apply { origin = SiteModel.ORIGIN_WPAPI })

        // WHEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        runCurrent()

        // THEN
        verify(clear).invoke(any(), eq(false))
    }

    @Test
    fun `given credential read failure, when starting, then startup is treated as unauthenticated`() = runTest {
        // GIVEN
        val selected = SiteModel().apply { origin = SiteModel.ORIGIN_WPAPI }
        whenever(site.getOrNull()).thenReturn(selected)
        whenever(credentials.hasCredentials(selected)).thenThrow(IllegalStateException())

        // WHEN
        WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
        runCurrent()

        // THEN
        verify(clear).invoke(any(), eq(false))
    }
}
