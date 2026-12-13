package com.woocommerce.android.ui.login

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.given
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.login.LoginAnalyticsListener

class MagicLinkInterceptRepositoryTest {
    private val dispatcher: Dispatcher = mock()
    private val accountStore: AccountStore = mock()
    private val wooCommerceStore: WooCommerceStore = mock()
    private val loginAnalyticsListener: LoginAnalyticsListener = mock()

    private val repository = MagicLinkInterceptRepository(
        dispatcher = dispatcher,
        accountStore = accountStore,
        wooCommerceStore = wooCommerceStore,
        loginAnalyticsListener = loginAnalyticsListener
    )

    @Test
    fun `given no stored token, when checking link token, then return false`() {
        given(accountStore.hasAccessToken()).willReturn(false)

        val result = repository.isStoredWpComToken("")

        assertThat(result).isFalse()
        verify(accountStore, never()).accessToken
    }

    @Test
    fun `given stored token matches link token, when checking, then return true`() {
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.accessToken).willReturn("token")

        val result = repository.isStoredWpComToken("token")

        assertThat(result).isTrue()
    }

    @Test
    fun `given stored token differs from link token, when checking, then return false`() {
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.accessToken).willReturn("stored-token")

        val result = repository.isStoredWpComToken("link-token")

        assertThat(result).isFalse()
    }
}
