package com.woocommerce.android.ui.login

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class LoginMagicLinkRequestRecordingTest {
    @Test
    fun `given sent email matches submitted email, when checking recording, then recorded`() {
        assertThat(shouldRecordLoginMagicLinkRequest(sentEmail = EMAIL, submittedEmail = EMAIL)).isTrue()
        assertThat(
            shouldRecordLoginMagicLinkRequest(sentEmail = "  ${EMAIL.uppercase()} ", submittedEmail = " $EMAIL ")
        ).isTrue()
    }

    @Test
    fun `given missing, blank, or mismatched email, when checking recording, then not recorded`() {
        assertThat(shouldRecordLoginMagicLinkRequest(sentEmail = EMAIL, submittedEmail = null)).isFalse()
        assertThat(shouldRecordLoginMagicLinkRequest(sentEmail = EMAIL, submittedEmail = "   ")).isFalse()
        assertThat(shouldRecordLoginMagicLinkRequest(sentEmail = " ", submittedEmail = " ")).isFalse()
        assertThat(shouldRecordLoginMagicLinkRequest(sentEmail = OTHER_EMAIL, submittedEmail = EMAIL)).isFalse()
    }

    private companion object {
        const val EMAIL = "merchant@example.com"
        const val OTHER_EMAIL = "other@example.com"
    }
}
