package com.woocommerce.android.ui.woopos.cardreader.connection

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosCardReaderConnectionStateTest {
    @Test
    fun `given connecting failed, when checking the close button, then it is shown`() {
        // GIVEN
        val state = WooPosCardReaderConnectionState.ConnectingFailed(errorMessage = "Error", onRetryClicked = {})

        // WHEN
        val showCloseButton = state.showCloseButton

        // THEN
        assertThat(showCloseButton).isTrue()
    }

    @Test
    fun `given a required update in progress, when checking the close button, then it is hidden`() {
        // GIVEN
        val state = WooPosCardReaderConnectionState.UpdateRequired(progress = 0.5f, onCancelClicked = {})

        // WHEN
        val showCloseButton = state.showCloseButton

        // THEN
        assertThat(showCloseButton).isFalse()
    }
}
