package com.woocommerce.android.support.help

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class HelpAiSupportChatEntryPointTest {
    @Test
    fun `given no store is selected, when selecting launch mode, then pre-login is used`() {
        val shouldUsePreLoginLaunchMode = HelpAiSupportChatEntryPoint.shouldUsePreLoginLaunchMode(
            hasSelectedSite = false
        )

        assertThat(shouldUsePreLoginLaunchMode).isTrue()
    }

    @Test
    fun `given a store is selected, when selecting launch mode, then normal help mode is used`() {
        val shouldUsePreLoginLaunchMode = HelpAiSupportChatEntryPoint.shouldUsePreLoginLaunchMode(
            hasSelectedSite = true
        )

        assertThat(shouldUsePreLoginLaunchMode).isFalse()
    }
}
