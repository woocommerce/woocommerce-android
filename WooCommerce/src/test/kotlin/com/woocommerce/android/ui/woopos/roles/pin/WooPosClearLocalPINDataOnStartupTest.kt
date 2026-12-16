package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.ui.login.AccountRepository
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

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosClearLocalPINDataOnStartupTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()
    private val account: AccountRepository = mock()
    private val clear: WooPosClearLocalPINData = mock()

    @Test
    fun `given queued cleanup, when login wins, then authenticated data is preserved`() = runTest {
        // GIVEN
        WooPosClearLocalPINDataOnStartup({ account }, clear, backgroundScope)()

        // WHEN
        whenever(account.isUserLoggedIn()).thenReturn(true)
        runCurrent()

        // THEN
        verifyNoInteractions(clear)
    }

    @Test
    fun `given a pending clear, when login completes, then its storage commit is no longer allowed`() = runTest {
        // GIVEN
        WooPosClearLocalPINDataOnStartup({ account }, clear, backgroundScope)()
        verifyNoInteractions(clear)
        runCurrent()
        val commit = argumentCaptor<() -> Boolean>()
        verify(clear).invoke(commit.capture(), eq(false))
        assertThat(commit.firstValue()).isTrue()

        // WHEN
        whenever(account.isUserLoggedIn()).thenReturn(true)

        // THEN
        assertThat(commit.firstValue()).isFalse()
    }

    @Test
    fun `given logged out or unreadable authentication, when starting, then stale PIN data is cleared`() = runTest {
        listOf(Result.success(false), Result.failure<Boolean>(IllegalStateException())).forEach { result ->
            // GIVEN
            whenever(account.isUserLoggedIn()).thenAnswer { result.getOrThrow() }
            val clear: WooPosClearLocalPINData = mock()

            // WHEN
            WooPosClearLocalPINDataOnStartup({ account }, clear, backgroundScope)()
            runCurrent()

            // THEN
            verify(clear).invoke(any(), eq(false))
        }
    }
}
