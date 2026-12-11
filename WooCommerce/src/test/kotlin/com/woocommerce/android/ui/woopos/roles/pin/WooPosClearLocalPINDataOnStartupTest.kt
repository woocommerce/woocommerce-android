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
        verifyNoInteractions(clear)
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
    fun `given stored authentication, when starting, then PIN data is preserved`() = runTest {
        // GIVEN
        val cachedSite = SiteModel().apply { origin = SiteModel.ORIGIN_WPAPI }
        val directSite = SiteModel().apply {
            origin = SiteModel.ORIGIN_WPAPI
            username = "test-user"
            password = "test-password"
        }
        listOf(
            Triple(true, null, Result.failure<Boolean>(IllegalStateException())),
            Triple(false, cachedSite, Result.success(true)),
            Triple(false, directSite, Result.failure<Boolean>(IllegalStateException())),
        ).forEach { (hasToken, selected, applicationPassword) ->
            val account: AccountStore = mock { on { hasAccessToken() }.thenReturn(hasToken) }
            val site: SelectedSite = mock { on { getOrNull() }.thenReturn(selected) }
            val credentials: ApplicationPasswordsStore = mock {
                on { hasCredentials(any()) }.thenAnswer { applicationPassword.getOrThrow() }
            }
            val clear: WooPosClearLocalPINData = mock()

            // WHEN
            WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
            runCurrent()

            // THEN
            verifyNoInteractions(clear)
        }
    }

    @Test
    fun `given missing or unreadable credentials, when starting, then stale PIN data is cleared`() = runTest {
        listOf(Result.success(false), Result.failure<Boolean>(IllegalStateException())).forEach { result ->
            // GIVEN
            val selected = SiteModel().apply { origin = SiteModel.ORIGIN_WPAPI }
            whenever(site.getOrNull()).thenReturn(selected)
            whenever(credentials.hasCredentials(selected)).thenAnswer { result.getOrThrow() }
            val clear: WooPosClearLocalPINData = mock()

            // WHEN
            WooPosClearLocalPINDataOnStartup(account, site, credentials, clear, backgroundScope)()
            runCurrent()

            // THEN
            verify(clear).invoke(any(), eq(false))
        }
    }
}
