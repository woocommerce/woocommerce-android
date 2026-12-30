package com.woocommerce.android.ui.login

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class DisplayIdentifierTest {
    @Test
    fun `given bidi controls and line breaks, when isolating ltr, then strip unsafe characters before wrapping`() {
        val input = "user\u202E\u2069@example.com\r\nfake\u2028line"

        assertThat(input.isolateLtr()).isEqualTo("\u2066user@example.comfakeline\u2069")
    }
}
