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

    @Test
    fun `given update failed because of low battery, when checking the close button, then it is shown`() {
        // GIVEN
        val state = WooPosCardReaderConnectionState.UpdateFailedBatteryLow(currentBatteryLevel = 0.1f)

        // WHEN
        val showCloseButton = state.showCloseButton

        // THEN
        assertThat(showCloseButton).isTrue()
    }

    @Test
    fun `given connecting failed because of low battery, when checking the close button, then it is shown`() {
        // GIVEN
        val state = WooPosCardReaderConnectionState.ConnectingFailedBatteryLow

        // WHEN
        val showCloseButton = state.showCloseButton

        // THEN
        assertThat(showCloseButton).isTrue()
    }
}
